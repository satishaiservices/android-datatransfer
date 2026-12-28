package `in`.satishyadav.setulan.data.session

import android.content.Context
import android.net.Uri
import android.os.Build
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.PartData
import io.ktor.http.content.forEachPart
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.createApplicationPlugin
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.cio.CIOApplicationEngine
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.plugins.origin
import io.ktor.server.request.receiveMultipart
import io.ktor.server.request.receiveText
import io.ktor.server.response.header
import io.ktor.server.response.respondOutputStream
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readAvailable
import `in`.satishyadav.setulan.data.model.ActiveTransfer
import `in`.satishyadav.setulan.data.model.AllowedFileCategory
import `in`.satishyadav.setulan.data.model.SharedItem
import `in`.satishyadav.setulan.data.model.ThemePalette
import `in`.satishyadav.setulan.util.FileAllowList
import `in`.satishyadav.setulan.util.PairAttemptStatus
import `in`.satishyadav.setulan.util.PairRateLimiter
import `in`.satishyadav.setulan.util.SafStreamHelper
import `in`.satishyadav.setulan.util.SecurityUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.util.UUID

interface ServerCallbacks {
    fun getPin(): String
    fun getSharedItemsMap(): Map<String, SharedItem>
    fun getThemePalette(): ThemePalette
    fun isDarkTheme(): Boolean
    fun getRemainingAutoOffSeconds(): Int
    fun validateToken(token: String?): Boolean
    fun registerToken(token: String)
    fun revokeToken(token: String?)
    fun touchActivity()
    fun onOutgoingTransferDelta(delta: Int)
    fun onIncomingTransferStarted(transfer: ActiveTransfer)
    fun onIncomingTransferUpdated(transfer: ActiveTransfer)
    fun onIncomingTransferFinished(transferId: String)
    fun isTransferCancelled(transferId: String): Boolean
    fun onReceivedFilesChanged()
}

/**
 * Embedded Ktor Server CIO implementing:
 * - OWASP-aligned security headers & brute-force PIN pairing guard (5 fails -> 30s lock)
 * - In-memory UUID allow-list (never exposes raw paths or URIs)
 * - Zero-RAM-buffering 64 KB streaming downloads with HTTP Range (206 Partial Content)
 * - Safe SAF subfolder browsing & on-the-fly streaming ZipOutputStream folder downloads
 * - Zero-RAM-buffering multipart uploads streamed straight to MediaStore.Downloads/SetuLAN/
 * - Self-contained Two-Tab Web Portal matching the active SetuLAN theme
 */
class LocalServerManager(
    private val context: Context,
    private val callbacks: ServerCallbacks
) {
    private val appContext = context.applicationContext
    private val rateLimiter = PairRateLimiter(maxFailures = 5, lockoutDurationMs = 30_000L)
    private var server: EmbeddedServer<CIOApplicationEngine, CIOApplicationEngine.Configuration>? = null

    suspend fun start(port: Int): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            stopInternal()
            rateLimiter.resetAll()

            val securityHeadersPlugin = createApplicationPlugin(name = "SetuLanSecurityHeaders") {
                onCall { call ->
                    call.response.header("X-Frame-Options", "DENY")
                    call.response.header("X-Content-Type-Options", "nosniff")
                    call.response.header("Referrer-Policy", "no-referrer")
                    call.response.header(
                        "Content-Security-Policy",
                        "default-src 'self'; style-src 'self' 'unsafe-inline'; script-src 'self' 'unsafe-inline'; img-src 'self' data:; connect-src 'self'; frame-ancestors 'none'; base-uri 'self'; form-action 'self'"
                    )
                }
            }

            val instance = embeddedServer(CIO, port = port, host = "0.0.0.0") {
                // OWASP security headers on EVERY HTTP response
                install(securityHeadersPlugin)

                routing {
                    // Self-contained Two-Tab Web Portal (zero external dependencies)
                    get("/") {
                        call.response.header(HttpHeaders.CacheControl, "no-store")
                        call.respondText(
                            text = WebPortalHtml.render(
                                palette = callbacks.getThemePalette(),
                                isDark = callbacks.isDarkTheme()
                            ),
                            contentType = ContentType.Text.Html.withParameter("charset", "utf-8")
                        )
                    }

                    get("/api/health") {
                        call.response.header(HttpHeaders.CacheControl, "no-store")
                        call.respondText(
                            text = """{"app":"SetuLAN","status":"active","version":"1.0.0"}""",
                            contentType = ContentType.Application.Json
                        )
                    }

                    // PIN pairing with 5-attempt / 30-second brute-force lockout
                    post("/api/pair") {
                        call.response.header(HttpHeaders.CacheControl, "no-store")
                        val clientKey = call.request.origin.remoteAddress.ifBlank { "unknown" }

                        when (val status = rateLimiter.checkAllowed(clientKey)) {
                            is PairAttemptStatus.Locked -> {
                                call.response.header("Retry-After", status.retryAfterSeconds.toString())
                                call.respondText(
                                    text = """{"error":"locked","message":"Too many failed attempts. Try again in ${status.retryAfterSeconds}s.","retryAfterSeconds":${status.retryAfterSeconds}}""",
                                    contentType = ContentType.Application.Json,
                                    status = HttpStatusCode.TooManyRequests
                                )
                                return@post
                            }

                            PairAttemptStatus.Allowed -> Unit
                        }

                        val body = runCatching { call.receiveText() }.getOrDefault("")
                        val providedPin = Regex(""""pin"\s*:\s*"(\d{4})"""").find(body)?.groupValues?.get(1)
                            ?: call.request.headers["X-SetuLAN-PIN"]
                            ?: ""

                        val expectedPin = callbacks.getPin()
                        if (expectedPin.isBlank() || !SecurityUtils.constantTimeEquals(expectedPin, providedPin)) {
                            val outcome = rateLimiter.recordFailure(clientKey)
                            if (outcome.isNowLocked) {
                                call.response.header("Retry-After", outcome.retryAfterSeconds.toString())
                                call.respondText(
                                    text = """{"error":"locked","message":"Too many failed attempts. Pairing locked for ${outcome.retryAfterSeconds}s.","retryAfterSeconds":${outcome.retryAfterSeconds}}""",
                                    contentType = ContentType.Application.Json,
                                    status = HttpStatusCode.TooManyRequests
                                )
                            } else {
                                call.respondText(
                                    text = """{"error":"invalid_pin","message":"Invalid 4-digit PIN.","attemptsRemaining":${outcome.attemptsRemaining}}""",
                                    contentType = ContentType.Application.Json,
                                    status = HttpStatusCode.Unauthorized
                                )
                            }
                            return@post
                        }

                        rateLimiter.recordSuccess(clientKey)
                        val token = SecurityUtils.generateSessionToken()
                        callbacks.registerToken(token)
                        callbacks.touchActivity()

                        val deviceName = SecurityUtils.escapeJson(Build.MODEL.ifBlank { "Android" })
                        val remaining = callbacks.getRemainingAutoOffSeconds()
                        call.respondText(
                            text = """{"token":"$token","expiresInSeconds":$remaining,"device":"$deviceName"}""",
                            contentType = ContentType.Application.Json
                        )
                    }

                    post("/api/logout") {
                        call.response.header(HttpHeaders.CacheControl, "no-store")
                        val token = extractToken(call)
                        callbacks.revokeToken(token)
                        call.respondText(
                            text = """{"status":"logged_out"}""",
                            contentType = ContentType.Application.Json
                        )
                    }

                    post("/api/heartbeat") {
                        call.response.header(HttpHeaders.CacheControl, "no-store")
                        if (!requireAuth(call)) return@post
                        callbacks.touchActivity()
                        val remaining = callbacks.getRemainingAutoOffSeconds()
                        call.respondText(
                            text = """{"status":"alive","remainingSeconds":$remaining}""",
                            contentType = ContentType.Application.Json
                        )
                    }

                    // List explicitly allow-listed UUID items (ZERO raw URIs or filesystem paths)
                    get("/api/files") {
                        call.response.header(HttpHeaders.CacheControl, "no-store")
                        if (!requireAuth(call)) return@get
                        callbacks.touchActivity()

                        val itemsJson = callbacks.getSharedItemsMap().values.joinToString(",") { item ->
                            val safeName = SecurityUtils.escapeJson(item.displayName)
                            val safeCategory = SecurityUtils.escapeJson(item.category.label)
                            """{"id":"${item.id}","name":"$safeName","size":${item.sizeBytes},"category":"$safeCategory","isDirectory":${item.isDirectory}}"""
                        }
                        call.respondText(
                            text = """{"files":[$itemsJson]}""",
                            contentType = ContentType.Application.Json
                        )
                    }

                    // Browse inside an explicitly shared SAF folder (strictly locked to that root)
                    get("/api/browse/{folderId}") {
                        call.response.header(HttpHeaders.CacheControl, "no-store")
                        if (!requireAuth(call)) return@get
                        callbacks.touchActivity()

                        val folderId = call.parameters["folderId"] ?: ""
                        val sharedItem = callbacks.getSharedItemsMap()[folderId]
                        if (sharedItem == null || !sharedItem.isDirectory) {
                            call.respondText(
                                text = """{"error":"not_found","message":"Shared folder not found."}""",
                                contentType = ContentType.Application.Json,
                                status = HttpStatusCode.NotFound
                            )
                            return@get
                        }

                        val safeSegments = SecurityUtils.sanitizeRelativeSubPath(call.request.queryParameters["sub"])
                        if (safeSegments == null) {
                            call.respondText(
                                text = """{"error":"invalid_path","message":"Invalid subfolder path."}""",
                                contentType = ContentType.Application.Json,
                                status = HttpStatusCode.BadRequest
                            )
                            return@get
                        }

                        val targetDir = withContext(Dispatchers.IO) {
                            SafStreamHelper.resolveSafeDocument(appContext, sharedItem.uri, safeSegments)
                        }
                        if (targetDir == null || !targetDir.isDirectory) {
                            call.respondText(
                                text = """{"error":"not_found","message":"Subfolder not found."}""",
                                contentType = ContentType.Application.Json,
                                status = HttpStatusCode.NotFound
                            )
                            return@get
                        }

                        val children = withContext(Dispatchers.IO) {
                            runCatching { targetDir.listFiles() }.getOrDefault(emptyArray())
                                .sortedWith(compareByDescending<androidx.documentfile.provider.DocumentFile> { it.isDirectory }
                                    .thenBy { (it.name ?: "").lowercase() })
                        }

                        val normalizedSub = safeSegments.joinToString("/")
                        val itemsJson = children.mapNotNull { child ->
                            val rawName = child.name ?: return@mapNotNull null
                            val category = FileAllowList.resolveCategory(
                                mimeType = child.type,
                                fileName = rawName,
                                isDirectory = child.isDirectory
                            ) ?: return@mapNotNull null
                            val childSub = if (normalizedSub.isEmpty()) rawName else "$normalizedSub/$rawName"
                            val safeName = SecurityUtils.escapeJson(rawName)
                            val safeSub = SecurityUtils.escapeJson(childSub)
                            val safeCat = SecurityUtils.escapeJson(category.label)
                            val size = if (child.isFile) child.length().coerceAtLeast(0L) else 0L
                            val pseudoId = SecurityUtils.escapeJson(rawName)
                            """{"id":"$pseudoId","name":"$safeName","size":$size,"category":"$safeCat","isDirectory":${child.isDirectory},"subPath":"$safeSub"}"""
                        }.joinToString(",")

                        val folderNameJson = SecurityUtils.escapeJson(sharedItem.displayName)
                        val subJson = SecurityUtils.escapeJson(normalizedSub)
                        call.respondText(
                            text = """{"folderId":"${sharedItem.id}","folderName":"$folderNameJson","subPath":"$subJson","items":[$itemsJson]}""",
                            contentType = ContentType.Application.Json
                        )
                    }

                    // Stream single file or nested file inside a shared folder (64 KB buffer + HTTP Range)
                    get("/api/download/{id}") {
                        if (!requireAuth(call)) return@get
                        callbacks.touchActivity()

                        val id = call.parameters["id"] ?: ""
                        val sharedItem = callbacks.getSharedItemsMap()[id]
                        if (sharedItem == null) {
                            call.respondText(
                                text = """{"error":"not_found","message":"Shared file not found."}""",
                                contentType = ContentType.Application.Json,
                                status = HttpStatusCode.NotFound
                            )
                            return@get
                        }

                        val targetUri: Uri
                        val targetName: String
                        val targetMime: String
                        val totalSize: Long

                        if (sharedItem.isDirectory) {
                            val safeSegments = SecurityUtils.sanitizeRelativeSubPath(call.request.queryParameters["sub"])
                            if (safeSegments.isNullOrEmpty()) {
                                call.respondText(
                                    text = """{"error":"bad_request","message":"Use download-folder endpoint for folders."}""",
                                    contentType = ContentType.Application.Json,
                                    status = HttpStatusCode.BadRequest
                                )
                                return@get
                            }
                            val doc = withContext(Dispatchers.IO) {
                                SafStreamHelper.resolveSafeDocument(appContext, sharedItem.uri, safeSegments)
                            }
                            if (doc == null || !doc.isFile) {
                                call.respondText(
                                    text = """{"error":"not_found","message":"File not found inside shared folder."}""",
                                    contentType = ContentType.Application.Json,
                                    status = HttpStatusCode.NotFound
                                )
                                return@get
                            }
                            targetUri = doc.uri
                            targetName = doc.name ?: safeSegments.last()
                            targetMime = doc.type ?: "application/octet-stream"
                            totalSize = doc.length().coerceAtLeast(0L)
                        } else {
                            targetUri = sharedItem.uri
                            targetName = sharedItem.displayName
                            targetMime = sharedItem.mimeType
                            totalSize = sharedItem.sizeBytes
                        }

                        val rangeHeader = call.request.headers[HttpHeaders.Range]
                        val parsedRange = SafStreamHelper.parseByteRange(rangeHeader, totalSize)
                        if (parsedRange != null && parsedRange.start < 0L) {
                            call.response.header(HttpHeaders.ContentRange, "bytes */$totalSize")
                            call.respondText(
                                text = """{"error":"range_not_satisfiable"}""",
                                contentType = ContentType.Application.Json,
                                status = HttpStatusCode.RequestedRangeNotSatisfiable
                            )
                            return@get
                        }

                        val start = parsedRange?.start ?: 0L
                        val lengthToSend = parsedRange?.contentLength ?: totalSize
                        val responseStatus = if (parsedRange != null) HttpStatusCode.PartialContent else HttpStatusCode.OK

                        call.response.header(HttpHeaders.AcceptRanges, "bytes")
                        call.response.header(
                            HttpHeaders.ContentDisposition,
                            SecurityUtils.contentDispositionAttachment(targetName)
                        )
                        if (totalSize > 0L) {
                            call.response.header(HttpHeaders.ContentLength, lengthToSend.toString())
                        }
                        if (parsedRange != null) {
                            call.response.header(
                                HttpHeaders.ContentRange,
                                "bytes ${parsedRange.start}-${parsedRange.endInclusive}/$totalSize"
                            )
                        }

                        val contentType = runCatching { ContentType.parse(targetMime) }
                            .getOrDefault(ContentType.Application.OctetStream)

                        callbacks.onOutgoingTransferDelta(+1)
                        try {
                            call.respondOutputStream(contentType = contentType, status = responseStatus) {
                                withContext(Dispatchers.IO) {
                                    val input = appContext.contentResolver.openInputStream(targetUri)
                                        ?: error("Unable to open shared file stream.")
                                    input.use { stream ->
                                        SafStreamHelper.streamInputRange(
                                            input = stream,
                                            output = this@respondOutputStream,
                                            startOffset = start,
                                            lengthToCopy = if (totalSize > 0L) lengthToSend else Long.MAX_VALUE,
                                            onChunk = { callbacks.touchActivity() }
                                        )
                                    }
                                }
                            }
                        } finally {
                            callbacks.onOutgoingTransferDelta(-1)
                        }
                    }

                    // Stream whole shared folder (or safe subfolder) ON-THE-FLY via ZipOutputStream (no temp zip!)
                    get("/api/download-folder/{folderId}") {
                        if (!requireAuth(call)) return@get
                        callbacks.touchActivity()

                        val folderId = call.parameters["folderId"] ?: ""
                        val sharedItem = callbacks.getSharedItemsMap()[folderId]
                        if (sharedItem == null || !sharedItem.isDirectory) {
                            call.respondText(
                                text = """{"error":"not_found","message":"Shared folder not found."}""",
                                contentType = ContentType.Application.Json,
                                status = HttpStatusCode.NotFound
                            )
                            return@get
                        }

                        val safeSegments = SecurityUtils.sanitizeRelativeSubPath(call.request.queryParameters["sub"])
                        if (safeSegments == null) {
                            call.respondText(
                                text = """{"error":"invalid_path","message":"Invalid subfolder path."}""",
                                contentType = ContentType.Application.Json,
                                status = HttpStatusCode.BadRequest
                            )
                            return@get
                        }

                        val targetFolder = withContext(Dispatchers.IO) {
                            SafStreamHelper.resolveSafeDocument(appContext, sharedItem.uri, safeSegments)
                        }
                        if (targetFolder == null || !targetFolder.isDirectory) {
                            call.respondText(
                                text = """{"error":"not_found","message":"Folder not found."}""",
                                contentType = ContentType.Application.Json,
                                status = HttpStatusCode.NotFound
                            )
                            return@get
                        }

                        val zipName = SecurityUtils.sanitizeFileName(
                            (targetFolder.name ?: sharedItem.displayName) + ".zip",
                            fallback = "SetuLAN_Folder.zip"
                        )
                        call.response.header(
                            HttpHeaders.ContentDisposition,
                            SecurityUtils.contentDispositionAttachment(zipName)
                        )

                        callbacks.onOutgoingTransferDelta(+1)
                        try {
                            call.respondOutputStream(
                                contentType = ContentType.Application.Zip,
                                status = HttpStatusCode.OK
                            ) {
                                withContext(Dispatchers.IO) {
                                    SafStreamHelper.streamFolderAsZip(
                                        context = appContext,
                                        rootFolder = targetFolder,
                                        output = this@respondOutputStream,
                                        onChunk = { callbacks.touchActivity() }
                                    )
                                }
                            }
                        } finally {
                            callbacks.onOutgoingTransferDelta(-1)
                        }
                    }

                    // Stream multipart uploads straight into MediaStore.Downloads/SetuLAN/ (zero RAM buffering)
                    post("/api/upload") {
                        call.response.header(HttpHeaders.CacheControl, "no-store")
                        if (!requireAuth(call)) return@post
                        callbacks.touchActivity()

                        val multipart = call.receiveMultipart(formFieldLimit = MAX_UPLOAD_BYTES)
                        var uploadedCount = 0
                        var rejectedCount = 0
                        var declaredTotalBytes = call.request.headers[HttpHeaders.ContentLength]?.toLongOrNull() ?: 0L
                        val senderLabel = call.request.origin.remoteAddress.ifBlank { "LAN Peer" }

                        multipart.forEachPart { part ->
                            try {
                                when (part) {
                                    is PartData.FormItem -> {
                                        if (part.name == "totalSize") {
                                            part.value.toLongOrNull()?.takeIf { it > 0L }?.let {
                                                declaredTotalBytes = it
                                            }
                                        }
                                    }

                                    is PartData.FileItem -> {
                                        val sanitizedName = SecurityUtils.sanitizeFileName(
                                            part.originalFileName,
                                            fallback = "upload_${System.currentTimeMillis()}"
                                        )
                                        val contentTypeHeader = part.contentType?.toString()
                                        val allowedCategory = FileAllowList.resolveCategory(
                                            mimeType = contentTypeHeader,
                                            fileName = sanitizedName,
                                            isDirectory = false
                                        )

                                        if (allowedCategory == null || allowedCategory == AllowedFileCategory.FOLDER) {
                                            rejectedCount++
                                            return@forEachPart
                                        }

                                        val mime = contentTypeHeader ?: defaultMimeFor(allowedCategory)
                                        val transferId = UUID.randomUUID().toString()
                                        val pendingUri = withContext(Dispatchers.IO) {
                                            SafStreamHelper.createPendingDownloadEntry(appContext, sanitizedName, mime)
                                        } ?: return@forEachPart

                                        var bytesWritten = 0L
                                        var succeeded = false
                                        val startTimeMs = System.currentTimeMillis()
                                        var lastUiUpdateMs = 0L

                                        callbacks.onIncomingTransferStarted(
                                            ActiveTransfer(
                                                id = transferId,
                                                fileName = sanitizedName,
                                                bytesTransferred = 0L,
                                                totalBytes = declaredTotalBytes,
                                                speedMbPerSec = 0.0,
                                                senderName = senderLabel,
                                                isIncoming = true
                                            )
                                        )

                                        try {
                                            withContext(Dispatchers.IO) {
                                                val channel: ByteReadChannel = part.provider()
                                                val out = appContext.contentResolver.openOutputStream(pendingUri)
                                                    ?: error("Unable to open Downloads/SetuLAN/ output stream.")
                                                out.use { outputStream ->
                                                    val buffer = ByteArray(SafStreamHelper.STREAM_BUFFER_SIZE)
                                                    while (!channel.isClosedForRead) {
                                                        currentCoroutineContext().ensureActive()
                                                        if (callbacks.isTransferCancelled(transferId)) {
                                                            error("Transfer cancelled by user.")
                                                        }
                                                        val read = channel.readAvailable(buffer, 0, buffer.size)
                                                        if (read == -1) break
                                                        if (read > 0) {
                                                            outputStream.write(buffer, 0, read)
                                                            bytesWritten += read
                                                            callbacks.touchActivity()

                                                            val now = System.currentTimeMillis()
                                                            if (now - lastUiUpdateMs >= 150L) {
                                                                lastUiUpdateMs = now
                                                                val elapsedSec = ((now - startTimeMs).coerceAtLeast(100L)) / 1000.0
                                                                val speedMb = (bytesWritten / (1024.0 * 1024.0)) / elapsedSec
                                                                callbacks.onIncomingTransferUpdated(
                                                                    ActiveTransfer(
                                                                        id = transferId,
                                                                        fileName = sanitizedName,
                                                                        bytesTransferred = bytesWritten,
                                                                        totalBytes = maxOf(declaredTotalBytes, bytesWritten),
                                                                        speedMbPerSec = speedMb,
                                                                        senderName = senderLabel,
                                                                        isIncoming = true
                                                                    )
                                                                )
                                                            }
                                                        }
                                                    }
                                                    outputStream.flush()
                                                }
                                            }
                                            withContext(Dispatchers.IO) {
                                                SafStreamHelper.finalizePendingDownloadEntry(appContext, pendingUri)
                                            }
                                            succeeded = true
                                            uploadedCount++
                                            callbacks.onReceivedFilesChanged()
                                        } finally {
                                            if (!succeeded) {
                                                withContext(Dispatchers.IO) {
                                                    SafStreamHelper.deletePendingDownloadEntry(appContext, pendingUri)
                                                }
                                            }
                                            callbacks.onIncomingTransferFinished(transferId)
                                        }
                                    }

                                    else -> Unit
                                }
                            } finally {
                                part.dispose()
                            }
                        }

                        when {
                            uploadedCount > 0 -> {
                                val note = if (rejectedCount > 0) {
                                    "Uploaded $uploadedCount file(s); skipped $rejectedCount disallowed file(s)."
                                } else {
                                    "Uploaded $uploadedCount file(s) to Downloads/SetuLAN/."
                                }
                                call.respondText(
                                    text = """{"uploaded":$uploadedCount,"rejected":$rejectedCount,"message":"${SecurityUtils.escapeJson(note)}"}""",
                                    contentType = ContentType.Application.Json
                                )
                            }

                            rejectedCount > 0 -> {
                                call.respondText(
                                    text = """{"error":"unsupported_type","message":"Only Photos, Videos, PDF, APK, ZIP, and .txt files are allowed."}""",
                                    contentType = ContentType.Application.Json,
                                    status = HttpStatusCode.UnsupportedMediaType
                                )
                            }

                            else -> {
                                call.respondText(
                                    text = """{"error":"no_files","message":"No valid files received."}""",
                                    contentType = ContentType.Application.Json,
                                    status = HttpStatusCode.BadRequest
                                )
                            }
                        }
                    }
                }
            }

            instance.start(wait = false)
            server = instance
        }
    }

    fun resetRateLimiter() {
        rateLimiter.resetAll()
    }

    suspend fun stop() = withContext(Dispatchers.IO) {
        stopInternal()
    }

    private fun stopInternal() {
        rateLimiter.resetAll()
        runCatching {
            server?.stop(gracePeriodMillis = 100, timeoutMillis = 400)
        }
        server = null
    }

    private suspend fun requireAuth(call: ApplicationCall): Boolean {
        val token = extractToken(call)
        if (!callbacks.validateToken(token)) {
            call.respondText(
                text = """{"error":"unauthorized","message":"Session expired or invalid token. Please enter the 4-digit PIN again."}""",
                contentType = ContentType.Application.Json,
                status = HttpStatusCode.Unauthorized
            )
            return false
        }
        return true
    }

    private fun extractToken(call: ApplicationCall): String? {
        val auth = call.request.headers[HttpHeaders.Authorization]
        if (!auth.isNullOrBlank() && auth.startsWith("Bearer ", ignoreCase = true)) {
            return auth.substringAfter(' ').trim()
        }
        return call.request.headers["X-SetuLAN-Token"]
            ?: call.request.queryParameters["token"]
    }

    private fun defaultMimeFor(category: AllowedFileCategory): String = when (category) {
        AllowedFileCategory.PHOTO -> "image/*"
        AllowedFileCategory.VIDEO -> "video/*"
        AllowedFileCategory.PDF -> "application/pdf"
        AllowedFileCategory.APK -> "application/vnd.android.package-archive"
        AllowedFileCategory.ZIP -> "application/zip"
        AllowedFileCategory.TEXT -> "text/plain"
        AllowedFileCategory.FOLDER -> "application/zip"
    }

    companion object {
        // 100 GiB safety ceiling so multi-GB video/archive uploads never hit Ktor 3's 50 MiB default cap
        private const val MAX_UPLOAD_BYTES = 100L * 1024L * 1024L * 1024L
    }
}

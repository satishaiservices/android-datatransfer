package `in`.satishyadav.setulan.data.session

import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.documentfile.provider.DocumentFile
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.OutputStream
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

private data class DownloadTarget(
    val uri: Uri,
    val name: String,
    val mimeType: String,
    val totalSize: Long
)

private data class UploadStats(
    var uploadedCount: Int = 0,
    var rejectedCount: Int = 0,
    var declaredTotalBytes: Long = 0L
)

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
    context: Context,
    private val callbacks: ServerCallbacks
) {
    private val appContext = context.applicationContext
    private val rateLimiter = PairRateLimiter(maxFailures = 5, lockoutDurationMs = 30_000L)
    private var server: EmbeddedServer<CIOApplicationEngine, CIOApplicationEngine.Configuration>? = null

    suspend fun start(port: Int): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            stopInternal()
            rateLimiter.resetAll()

            val instance = embeddedServer(CIO, port = port, host = "0.0.0.0") {
                install(buildSecurityHeadersPlugin())
                routing {
                    get("/") { handlePortal(call) }
                    get("/api/health") { handleHealth(call) }
                    post("/api/pair") { handlePair(call) }
                    post("/api/logout") { handleLogout(call) }
                    post("/api/heartbeat") { handleHeartbeat(call) }
                    get("/api/files") { handleListFiles(call) }
                    get("/api/browse/{folderId}") { handleBrowse(call) }
                    get("/api/download/{id}") { handleDownload(call) }
                    get("/api/download-folder/{folderId}") { handleDownloadFolder(call) }
                    post("/api/upload") { handleUpload(call) }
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

    private fun buildSecurityHeadersPlugin() = createApplicationPlugin(name = "SetuLanSecurityHeaders") {
        onCall { call ->
            call.response.header("X-Frame-Options", "DENY")
            call.response.header("X-Content-Type-Options", "nosniff")
            call.response.header("Referrer-Policy", "no-referrer")
            call.response.header("Content-Security-Policy", STRICT_CSP)
        }
    }

    private suspend fun handlePortal(call: ApplicationCall) {
        call.response.header(HttpHeaders.CacheControl, "no-store")
        call.respondText(
            text = WebPortalHtml.render(
                palette = callbacks.getThemePalette(),
                isDark = callbacks.isDarkTheme()
            ),
            contentType = ContentType.Text.Html.withParameter("charset", "utf-8")
        )
    }

    private suspend fun handleHealth(call: ApplicationCall) {
        call.response.header(HttpHeaders.CacheControl, "no-store")
        respondJson(call, """{"app":"SetuLAN","status":"active","version":"1.0.0"}""")
    }

    private suspend fun handlePair(call: ApplicationCall) {
        call.response.header(HttpHeaders.CacheControl, "no-store")
        val clientKey = call.request.origin.remoteAddress.ifBlank { "unknown" }

        val lockStatus = rateLimiter.checkAllowed(clientKey)
        if (lockStatus is PairAttemptStatus.Locked) {
            respondLocked(call, lockStatus.retryAfterSeconds, "Try again in ${lockStatus.retryAfterSeconds}s.")
            return
        }

        val body = runCatching { call.receiveText() }.getOrDefault("")
        val providedPin = PIN_REGEX.find(body)?.groupValues?.get(1)
            ?: call.request.headers["X-SetuLAN-PIN"]
            ?: ""

        val expectedPin = callbacks.getPin()
        if (expectedPin.isBlank() || !SecurityUtils.constantTimeEquals(expectedPin, providedPin)) {
            handlePairFailure(call, clientKey)
            return
        }

        rateLimiter.recordSuccess(clientKey)
        val token = SecurityUtils.generateSessionToken()
        callbacks.registerToken(token)
        callbacks.touchActivity()

        val deviceName = SecurityUtils.escapeJson(Build.MODEL.ifBlank { "Android" })
        val remaining = callbacks.getRemainingAutoOffSeconds()
        respondJson(call, """{"token":"$token","expiresInSeconds":$remaining,"device":"$deviceName"}""")
    }

    private suspend fun handlePairFailure(call: ApplicationCall, clientKey: String) {
        val outcome = rateLimiter.recordFailure(clientKey)
        if (outcome.isNowLocked) {
            respondLocked(
                call,
                outcome.retryAfterSeconds,
                "Pairing locked for ${outcome.retryAfterSeconds}s."
            )
        } else {
            val left = outcome.attemptsRemaining
            respondJson(
                call,
                """{"error":"invalid_pin","message":"Invalid 4-digit PIN.","attemptsRemaining":$left}""",
                HttpStatusCode.Unauthorized
            )
        }
    }

    private suspend fun respondLocked(call: ApplicationCall, retryAfterSec: Int, detail: String) {
        call.response.header("Retry-After", retryAfterSec.toString())
        val msg = SecurityUtils.escapeJson("Too many failed attempts. $detail")
        respondJson(
            call,
            """{"error":"locked","message":"$msg","retryAfterSeconds":$retryAfterSec}""",
            HttpStatusCode.TooManyRequests
        )
    }

    private suspend fun handleLogout(call: ApplicationCall) {
        call.response.header(HttpHeaders.CacheControl, "no-store")
        callbacks.revokeToken(extractToken(call))
        respondJson(call, """{"status":"logged_out"}""")
    }

    private suspend fun handleHeartbeat(call: ApplicationCall) {
        call.response.header(HttpHeaders.CacheControl, "no-store")
        if (!requireAuth(call)) return
        callbacks.touchActivity()
        val remaining = callbacks.getRemainingAutoOffSeconds()
        respondJson(call, """{"status":"alive","remainingSeconds":$remaining}""")
    }

    private suspend fun handleListFiles(call: ApplicationCall) {
        call.response.header(HttpHeaders.CacheControl, "no-store")
        if (!requireAuth(call)) return
        callbacks.touchActivity()

        val itemsJson = callbacks.getSharedItemsMap().values.joinToString(",") { item ->
            val safeName = SecurityUtils.escapeJson(item.displayName)
            val safeCategory = SecurityUtils.escapeJson(item.category.label)
            val size = item.sizeBytes
            val isDir = item.isDirectory
            """{"id":"${item.id}","name":"$safeName","size":$size,"category":"$safeCategory","isDirectory":$isDir}"""
        }
        respondJson(call, """{"files":[$itemsJson]}""")
    }

    private suspend fun handleBrowse(call: ApplicationCall) {
        call.response.header(HttpHeaders.CacheControl, "no-store")
        if (!requireAuth(call)) return
        callbacks.touchActivity()

        val folderId = call.parameters["folderId"].orEmpty()
        val sharedItem = callbacks.getSharedItemsMap()[folderId]?.takeIf { it.isDirectory }
        if (sharedItem == null) {
            respondJson(call, """{"error":"not_found","message":"Shared folder not found."}""", HttpStatusCode.NotFound)
            return
        }

        val safeSegments = SecurityUtils.sanitizeRelativeSubPath(call.request.queryParameters["sub"])
        if (safeSegments == null) {
            respondJson(
                call,
                """{"error":"invalid_path","message":"Invalid subfolder path."}""",
                HttpStatusCode.BadRequest
            )
            return
        }

        val targetDir = withContext(Dispatchers.IO) {
            SafStreamHelper.resolveSafeDocument(appContext, sharedItem.uri, safeSegments)
        }
        if (targetDir == null || !targetDir.isDirectory) {
            respondJson(call, """{"error":"not_found","message":"Subfolder not found."}""", HttpStatusCode.NotFound)
            return
        }

        val normalizedSub = safeSegments.joinToString("/")
        val itemsJson = listBrowseItemsJson(targetDir, normalizedSub)
        val folderNameJson = SecurityUtils.escapeJson(sharedItem.displayName)
        val subJson = SecurityUtils.escapeJson(normalizedSub)
        respondJson(
            call,
            """{"folderId":"${sharedItem.id}","folderName":"$folderNameJson","subPath":"$subJson","items":[$itemsJson]}"""
        )
    }

    private suspend fun listBrowseItemsJson(targetDir: DocumentFile, normalizedSub: String): String {
        val children = withContext(Dispatchers.IO) {
            runCatching { targetDir.listFiles() }.getOrDefault(emptyArray())
                .sortedWith(compareByDescending<DocumentFile> { it.isDirectory }
                    .thenBy { (it.name ?: "").lowercase() })
        }

        return children.mapNotNull { child ->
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
            val isDir = child.isDirectory
            """{"id":"$safeName","name":"$safeName","size":$size,"category":"$safeCat","isDirectory":$isDir,"subPath":"$safeSub"}"""
        }.joinToString(",")
    }

    private suspend fun handleDownload(call: ApplicationCall) {
        if (!requireAuth(call)) return
        callbacks.touchActivity()

        val id = call.parameters["id"].orEmpty()
        val sharedItem = callbacks.getSharedItemsMap()[id]
        if (sharedItem == null) {
            respondJson(call, """{"error":"not_found","message":"Shared file not found."}""", HttpStatusCode.NotFound)
            return
        }

        val target = resolveDownloadTarget(call, sharedItem) ?: return
        val totalSize = target.totalSize
        val parsedRange = SafStreamHelper.parseByteRange(call.request.headers[HttpHeaders.Range], totalSize)
        if (parsedRange != null && parsedRange.start < 0L) {
            call.response.header(HttpHeaders.ContentRange, "bytes */$totalSize")
            respondJson(call, """{"error":"range_not_satisfiable"}""", HttpStatusCode.RequestedRangeNotSatisfiable)
            return
        }

        val start = parsedRange?.start ?: 0L
        val lengthToSend = parsedRange?.contentLength ?: totalSize
        val status = if (parsedRange != null) HttpStatusCode.PartialContent else HttpStatusCode.OK

        call.response.header(HttpHeaders.AcceptRanges, "bytes")
        call.response.header(
            HttpHeaders.ContentDisposition,
            SecurityUtils.contentDispositionAttachment(target.name)
        )
        if (totalSize > 0L) call.response.header(HttpHeaders.ContentLength, lengthToSend.toString())
        if (parsedRange != null) {
            call.response.header(HttpHeaders.ContentRange, "bytes ${parsedRange.start}-${parsedRange.endInclusive}/$totalSize")
        }

        val contentType = runCatching { ContentType.parse(target.mimeType) }
            .getOrDefault(ContentType.Application.OctetStream)

        callbacks.onOutgoingTransferDelta(+1)
        try {
            call.respondOutputStream(contentType = contentType, status = status) {
                withContext(Dispatchers.IO) {
                    val input = appContext.contentResolver.openInputStream(target.uri)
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

    private suspend fun resolveDownloadTarget(call: ApplicationCall, sharedItem: SharedItem): DownloadTarget? {
        if (!sharedItem.isDirectory) {
            return DownloadTarget(sharedItem.uri, sharedItem.displayName, sharedItem.mimeType, sharedItem.sizeBytes)
        }

        val safeSegments = SecurityUtils.sanitizeRelativeSubPath(call.request.queryParameters["sub"])
        if (safeSegments.isNullOrEmpty()) {
            respondJson(
                call,
                """{"error":"bad_request","message":"Use download-folder endpoint for folders."}""",
                HttpStatusCode.BadRequest
            )
            return null
        }

        val doc = withContext(Dispatchers.IO) {
            SafStreamHelper.resolveSafeDocument(appContext, sharedItem.uri, safeSegments)
        }
        if (doc == null || !doc.isFile) {
            respondJson(
                call,
                """{"error":"not_found","message":"File not found inside shared folder."}""",
                HttpStatusCode.NotFound
            )
            return null
        }

        return DownloadTarget(
            uri = doc.uri,
            name = doc.name ?: safeSegments.last(),
            mimeType = doc.type ?: "application/octet-stream",
            totalSize = doc.length().coerceAtLeast(0L)
        )
    }

    private suspend fun handleDownloadFolder(call: ApplicationCall) {
        if (!requireAuth(call)) return
        callbacks.touchActivity()

        val folderId = call.parameters["folderId"].orEmpty()
        val sharedItem = callbacks.getSharedItemsMap()[folderId]?.takeIf { it.isDirectory }
        if (sharedItem == null) {
            respondJson(call, """{"error":"not_found","message":"Shared folder not found."}""", HttpStatusCode.NotFound)
            return
        }

        val safeSegments = SecurityUtils.sanitizeRelativeSubPath(call.request.queryParameters["sub"])
        if (safeSegments == null) {
            respondJson(
                call,
                """{"error":"invalid_path","message":"Invalid subfolder path."}""",
                HttpStatusCode.BadRequest
            )
            return
        }

        val targetFolder = withContext(Dispatchers.IO) {
            SafStreamHelper.resolveSafeDocument(appContext, sharedItem.uri, safeSegments)
        }
        if (targetFolder == null || !targetFolder.isDirectory) {
            respondJson(call, """{"error":"not_found","message":"Folder not found."}""", HttpStatusCode.NotFound)
            return
        }

        val zipName = SecurityUtils.sanitizeFileName(
            (targetFolder.name ?: sharedItem.displayName) + ".zip",
            fallback = "SetuLAN_Folder.zip"
        )
        call.response.header(HttpHeaders.ContentDisposition, SecurityUtils.contentDispositionAttachment(zipName))

        callbacks.onOutgoingTransferDelta(+1)
        try {
            call.respondOutputStream(contentType = ContentType.Application.Zip, status = HttpStatusCode.OK) {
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

    private suspend fun handleUpload(call: ApplicationCall) {
        call.response.header(HttpHeaders.CacheControl, "no-store")
        if (!requireAuth(call)) return
        callbacks.touchActivity()

        val stats = UploadStats(
            declaredTotalBytes = call.request.headers[HttpHeaders.ContentLength]?.toLongOrNull() ?: 0L
        )
        val senderLabel = call.request.origin.remoteAddress.ifBlank { "LAN Peer" }
        val multipart = call.receiveMultipart(formFieldLimit = MAX_UPLOAD_BYTES)

        multipart.forEachPart { part ->
            try {
                when (part) {
                    is PartData.FormItem -> {
                        if (part.name == "totalSize") {
                            part.value.toLongOrNull()?.takeIf { it > 0L }?.let { stats.declaredTotalBytes = it }
                        }
                    }

                    is PartData.FileItem -> processUploadedFilePart(part, stats, senderLabel)
                    else -> Unit
                }
            } finally {
                part.dispose()
            }
        }

        respondUploadSummary(call, stats)
    }

    private suspend fun processUploadedFilePart(
        part: PartData.FileItem,
        stats: UploadStats,
        senderLabel: String
    ) {
        val sanitizedName = SecurityUtils.sanitizeFileName(
            part.originalFileName,
            fallback = "upload_${System.currentTimeMillis()}"
        )
        val contentTypeHeader = part.contentType?.toString()
        val allowedCategory = FileAllowList.resolveCategory(contentTypeHeader, sanitizedName, isDirectory = false)
        if (allowedCategory == null || allowedCategory == AllowedFileCategory.FOLDER) {
            stats.rejectedCount++
            return
        }

        val mime = contentTypeHeader ?: defaultMimeFor(allowedCategory)
        val transferId = UUID.randomUUID().toString()
        val pendingUri = withContext(Dispatchers.IO) {
            SafStreamHelper.createPendingDownloadEntry(appContext, sanitizedName, mime)
        } ?: return

        val succeeded = streamPartToMediaStore(part, pendingUri, transferId, sanitizedName, senderLabel, stats)
        if (succeeded) {
            withContext(Dispatchers.IO) { SafStreamHelper.finalizePendingDownloadEntry(appContext, pendingUri) }
            stats.uploadedCount++
            callbacks.onReceivedFilesChanged()
        } else {
            withContext(Dispatchers.IO) { SafStreamHelper.deletePendingDownloadEntry(appContext, pendingUri) }
        }
        callbacks.onIncomingTransferFinished(transferId)
    }

    private suspend fun streamPartToMediaStore(
        part: PartData.FileItem,
        pendingUri: Uri,
        transferId: String,
        sanitizedName: String,
        senderLabel: String,
        stats: UploadStats
    ): Boolean {
        callbacks.onIncomingTransferStarted(
            ActiveTransfer(transferId, sanitizedName, 0L, stats.declaredTotalBytes, 0.0, senderLabel, true)
        )

        return try {
            withContext(Dispatchers.IO) {
                val out = appContext.contentResolver.openOutputStream(pendingUri)
                    ?: error("Unable to open Downloads/SetuLAN/ output stream.")
                out.use { outputStream ->
                    copyChannelToStream(
                        channel = part.provider(),
                        outputStream = outputStream,
                        transferId = transferId,
                        sanitizedName = sanitizedName,
                        senderLabel = senderLabel,
                        declaredTotalBytes = stats.declaredTotalBytes
                    )
                }
            }
            true
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun copyChannelToStream(
        channel: ByteReadChannel,
        outputStream: OutputStream,
        transferId: String,
        sanitizedName: String,
        senderLabel: String,
        declaredTotalBytes: Long
    ) {
        val startTimeMs = System.currentTimeMillis()
        var lastUiUpdateMs = 0L
        var bytesWritten = 0L
        val buffer = ByteArray(SafStreamHelper.STREAM_BUFFER_SIZE)

        while (!channel.isClosedForRead) {
            currentCoroutineContext().ensureActive()
            if (callbacks.isTransferCancelled(transferId)) error("Transfer cancelled by user.")
            val read = channel.readAvailable(buffer, 0, buffer.size)
            if (read == -1) break
            if (read > 0) {
                outputStream.write(buffer, 0, read)
                bytesWritten += read
                callbacks.touchActivity()

                val now = System.currentTimeMillis()
                if (now - lastUiUpdateMs >= UI_THROTTLE_MS) {
                    lastUiUpdateMs = now
                    val elapsedSec = ((now - startTimeMs).coerceAtLeast(100L)) / 1000.0
                    val speedMb = (bytesWritten / BYTES_PER_MB) / elapsedSec
                    val total = maxOf(declaredTotalBytes, bytesWritten)
                    callbacks.onIncomingTransferUpdated(
                        ActiveTransfer(transferId, sanitizedName, bytesWritten, total, speedMb, senderLabel, true)
                    )
                }
            }
        }
        outputStream.flush()
    }

    private suspend fun respondUploadSummary(call: ApplicationCall, stats: UploadStats) {
        when {
            stats.uploadedCount > 0 -> {
                val note = if (stats.rejectedCount > 0) {
                    "Uploaded ${stats.uploadedCount} file(s); skipped ${stats.rejectedCount} disallowed file(s)."
                } else {
                    "Uploaded ${stats.uploadedCount} file(s) to Downloads/SetuLAN/."
                }
                val escaped = SecurityUtils.escapeJson(note)
                val up = stats.uploadedCount
                val rej = stats.rejectedCount
                respondJson(call, """{"uploaded":$up,"rejected":$rej,"message":"$escaped"}""")
            }

            stats.rejectedCount > 0 -> {
                val msg = "Only Photos, Videos, PDF, APK, ZIP, and .txt files are allowed."
                respondJson(
                    call,
                    """{"error":"unsupported_type","message":"$msg"}""",
                    HttpStatusCode.UnsupportedMediaType
                )
            }

            else -> {
                respondJson(call, """{"error":"no_files","message":"No valid files received."}""", HttpStatusCode.BadRequest)
            }
        }
    }

    private suspend fun respondJson(
        call: ApplicationCall,
        json: String,
        status: HttpStatusCode = HttpStatusCode.OK
    ) {
        call.respondText(text = json, contentType = ContentType.Application.Json, status = status)
    }

    private suspend fun requireAuth(call: ApplicationCall): Boolean {
        if (!callbacks.validateToken(extractToken(call))) {
            val msg = "Session expired or invalid token. Please enter the 4-digit PIN again."
            respondJson(call, """{"error":"unauthorized","message":"$msg"}""", HttpStatusCode.Unauthorized)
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
        private const val UI_THROTTLE_MS = 150L
        private const val BYTES_PER_MB = 1024.0 * 1024.0
        private val PIN_REGEX = Regex(""""pin"\s*:\s*"(\d{4})"""")
        private const val STRICT_CSP =
            "default-src 'self'; style-src 'self' 'unsafe-inline'; script-src 'self' 'unsafe-inline'; " +
                "img-src 'self' data:; connect-src 'self'; frame-ancestors 'none'; base-uri 'self'; form-action 'self'"
    }
}

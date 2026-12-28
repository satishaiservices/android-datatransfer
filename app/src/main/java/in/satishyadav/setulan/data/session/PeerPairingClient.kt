package `in`.satishyadav.setulan.data.session

import android.content.Context
import `in`.satishyadav.setulan.data.model.NearbyDevice
import `in`.satishyadav.setulan.data.model.RemoteSharedFile
import `in`.satishyadav.setulan.util.SafStreamHelper
import `in`.satishyadav.setulan.util.SecurityUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

sealed interface PairResult {
    data class Success(val token: String, val expiresInSeconds: Int) : PairResult
    data class Locked(val retryAfterSeconds: Int, val message: String) : PairResult
    data class Error(val message: String) : PairResult
}

/**
 * Pure JDK HttpURLConnection LAN client for Android ↔ Android pairing and
 * zero-RAM-buffering file downloads (works completely offline on local Wi-Fi).
 */
class PeerPairingClient(private val context: Context) {

    private val appContext = context.applicationContext

    suspend fun pairWithDevice(device: NearbyDevice, pin: String): PairResult = withContext(Dispatchers.IO) {
        val endpoint = URL("http://${device.host}:${device.port}/api/pair")
        val conn = (endpoint.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 5_000
            readTimeout = 6_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
        }
        try {
            val payload = """{"pin":"${pin.filter { it.isDigit() }.take(4)}"}"""
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            val body = readBody(conn, isError = code >= 400)
            val json = runCatching { JSONObject(body) }.getOrNull()

            when {
                code in 200..299 -> {
                    val token = json?.optString("token").orEmpty()
                    if (token.isBlank()) {
                        PairResult.Error("Peer returned an empty session token.")
                    } else {
                        PairResult.Success(
                            token = token,
                            expiresInSeconds = json?.optInt("expiresInSeconds", 300) ?: 300
                        )
                    }
                }

                code == 429 -> {
                    val retrySec = json?.optInt("retryAfterSeconds", 30) ?: 30
                    PairResult.Locked(
                        retryAfterSeconds = retrySec,
                        message = json?.optString("message").takeUnless { it.isNullOrBlank() }
                            ?: "Too many failed attempts. Locked for ${retrySec}s."
                    )
                }

                code == 401 -> {
                    val remaining = json?.optInt("attemptsRemaining", -1) ?: -1
                    val suffix = if (remaining >= 0) " ($remaining attempt(s) left)" else ""
                    PairResult.Error("Invalid 4-digit PIN$suffix.")
                }

                else -> PairResult.Error(
                    json?.optString("message").takeUnless { it.isNullOrBlank() }
                        ?: "Pairing failed (HTTP $code)."
                )
            }
        } catch (e: Exception) {
            val detail = e.message?.takeIf { it.isNotBlank() } ?: "check Wi-Fi connection"
            PairResult.Error("Cannot reach ${device.name} ($detail). Confirm both devices are on the same Wi-Fi.")
        } finally {
            conn.disconnect()
        }
    }

    suspend fun fetchRemoteFiles(device: NearbyDevice, token: String): Result<List<RemoteSharedFile>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val endpoint = URL("http://${device.host}:${device.port}/api/files")
                val conn = (endpoint.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 5_000
                    readTimeout = 8_000
                    setRequestProperty("Authorization", "Bearer $token")
                }
                try {
                    val code = conn.responseCode
                    val body = readBody(conn, isError = code >= 400)
                    if (code == 401) error("Session expired or PIN changed. Pair again.")
                    if (code !in 200..299) error("Unable to fetch shared files (HTTP $code).")

                    val root = JSONObject(body)
                    val array = root.optJSONArray("files") ?: return@runCatching emptyList()
                    buildList {
                        for (i in 0 until array.length()) {
                            val obj = array.getJSONObject(i)
                            add(
                                RemoteSharedFile(
                                    id = obj.getString("id"),
                                    name = obj.optString("name", "Shared item"),
                                    sizeBytes = obj.optLong("size", 0L),
                                    category = obj.optString("category", "File"),
                                    isDirectory = obj.optBoolean("isDirectory", false)
                                )
                            )
                        }
                    }
                } finally {
                    conn.disconnect()
                }
            }
        }

    suspend fun downloadRemoteFileToDownloads(
        device: NearbyDevice,
        token: String,
        remoteFile: RemoteSharedFile,
        onProgress: (bytesRead: Long, totalBytes: Long, speedMbPerSec: Double) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        val isFolder = remoteFile.isDirectory
        val urlPath = if (isFolder) {
            "/api/download-folder/${remoteFile.id}"
        } else {
            "/api/download/${remoteFile.id}"
        }
        val targetName = SecurityUtils.sanitizeFileName(
            if (isFolder) "${remoteFile.name}.zip" else remoteFile.name
        )
        val mime = if (isFolder) "application/zip" else "application/octet-stream"
        val pendingUri = SafStreamHelper.createPendingDownloadEntry(appContext, targetName, mime)
            ?: return@withContext Result.failure(IllegalStateException("Unable to create file in Downloads/SetuLAN/."))

        val conn = (URL("http://${device.host}:${device.port}$urlPath").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 6_000
            readTimeout = 30_000
            setRequestProperty("Authorization", "Bearer $token")
        }

        var succeeded = false
        try {
            val code = conn.responseCode
            if (code == 401) error("Session expired. Please pair again.")
            if (code !in 200..299) error("Download failed (HTTP $code).")

            val totalBytes = conn.contentLengthLong.takeIf { it > 0L } ?: remoteFile.sizeBytes
            val buffer = ByteArray(SafStreamHelper.STREAM_BUFFER_SIZE)
            var bytesReadTotal = 0L
            val startedAt = System.currentTimeMillis()
            var lastReportMs = 0L

            conn.inputStream.use { input ->
                val out = appContext.contentResolver.openOutputStream(pendingUri)
                    ?: error("Unable to open Downloads/SetuLAN/ stream.")
                out.use { output ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        bytesReadTotal += read

                        val now = System.currentTimeMillis()
                        if (now - lastReportMs >= 150L) {
                            lastReportMs = now
                            val elapsedSec = ((now - startedAt).coerceAtLeast(100L)) / 1000.0
                            val speedMb = (bytesReadTotal / (1024.0 * 1024.0)) / elapsedSec
                            onProgress(bytesReadTotal, maxOf(totalBytes, bytesReadTotal), speedMb)
                        }
                    }
                    output.flush()
                }
            }

            SafStreamHelper.finalizePendingDownloadEntry(appContext, pendingUri)
            succeeded = true
            Result.success(targetName)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            conn.disconnect()
            if (!succeeded) {
                SafStreamHelper.deletePendingDownloadEntry(appContext, pendingUri)
            }
        }
    }

    private fun readBody(conn: HttpURLConnection, isError: Boolean): String {
        val stream = if (isError) conn.errorStream else conn.inputStream
        if (stream == null) return ""
        return BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
    }
}

package `in`.satishyadav.setulan.util

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ByteRange(
    val start: Long,
    val endInclusive: Long
) {
    val contentLength: Long get() = (endInclusive - start) + 1L
}

object SafStreamHelper {

    const val STREAM_BUFFER_SIZE = 64 * 1024 // Fixed 64 KB buffer — zero full-file RAM buffering
    private const val MAX_FOLDER_DEPTH = 16

    /**
     * Resolves a DocumentFile strictly inside `rootTreeUri` by walking validated child segments.
     * Never follows arbitrary paths or escapes the explicitly shared SAF root.
     */
    fun resolveSafeDocument(
        context: Context,
        rootTreeUri: Uri,
        safeSubSegments: List<String>
    ): DocumentFile? {
        var current: DocumentFile = DocumentFile.fromTreeUri(context, rootTreeUri) ?: return null
        for (segment in safeSubSegments) {
            if (!current.isDirectory) return null
            current = current.findFile(segment) ?: return null
        }
        return current
    }

    /**
     * Parses a standard single HTTP `Range: bytes=...` header.
     * Returns null when the header is missing/unsupported, or `-1..-1` sentinel via Result failure on unsatisfiable.
     */
    fun parseByteRange(rangeHeader: String?, totalSize: Long): ByteRange? {
        if (rangeHeader.isNullOrBlank() || totalSize <= 0L) return null
        val trimmed = rangeHeader.trim()
        if (!trimmed.startsWith("bytes=", ignoreCase = true)) return null
        val spec = trimmed.substringAfter('=').substringBefore(',').trim()
        val dash = spec.indexOf('-')
        if (dash < 0) return null

        val startPart = spec.substring(0, dash).trim()
        val endPart = spec.substring(dash + 1).trim()

        return when {
            startPart.isEmpty() && endPart.isNotEmpty() -> {
                val suffixLength = endPart.toLongOrNull() ?: return null
                if (suffixLength <= 0L) return null
                val start = (totalSize - suffixLength).coerceAtLeast(0L)
                ByteRange(start = start, endInclusive = totalSize - 1L)
            }
            startPart.isNotEmpty() -> {
                val start = startPart.toLongOrNull() ?: return null
                val end = if (endPart.isEmpty()) {
                    totalSize - 1L
                } else {
                    (endPart.toLongOrNull() ?: return null).coerceAtMost(totalSize - 1L)
                }
                if (start < 0L || start >= totalSize || start > end) {
                    ByteRange(start = -1L, endInclusive = -1L) // Unsatisfiable marker
                } else {
                    ByteRange(start = start, endInclusive = end)
                }
            }
            else -> null
        }
    }

    /**
     * Streams a byte range from an InputStream directly to an OutputStream using a fixed 64 KB buffer.
     * Invokes [onChunk] on every chunk so the session inactivity timer and active transfer state update live.
     */
    suspend fun streamInputRange(
        input: InputStream,
        output: OutputStream,
        startOffset: Long,
        lengthToCopy: Long,
        onChunk: (bytesRead: Int) -> Unit
    ) {
        skipFully(input, startOffset)

        val buffer = ByteArray(STREAM_BUFFER_SIZE)
        var remaining = lengthToCopy
        while (remaining > 0L) {
            currentCoroutineContext().ensureActive()
            val maxRead = minOf(buffer.size.toLong(), remaining).toInt()
            val read = input.read(buffer, 0, maxRead)
            if (read == -1) break
            output.write(buffer, 0, read)
            remaining -= read
            onChunk(read)
        }
        output.flush()
    }

    /**
     * Streams a whole SAF folder on-the-fly directly into [ZipOutputStream] with ZERO temp zip files on disk.
     */
    suspend fun streamFolderAsZip(
        context: Context,
        rootFolder: DocumentFile,
        output: OutputStream,
        onChunk: (bytesRead: Int) -> Unit
    ) {
        val rootName = SecurityUtils.sanitizeZipEntryName(rootFolder.name ?: "SetuLAN_Folder")
        val buffer = ByteArray(STREAM_BUFFER_SIZE)
        val zipOut = ZipOutputStream(output)
        zipOut.setLevel(Deflater.DEFAULT_COMPRESSION)

        try {
            writeDirectoryToZip(
                context = context,
                directory = rootFolder,
                prefixPath = rootName,
                zipOut = zipOut,
                buffer = buffer,
                depth = 0,
                onChunk = onChunk
            )
            zipOut.finish()
            zipOut.flush()
        } finally {
            // Do not close underlying HTTP OutputStream twice if caller manages it; flush completed entries.
            runCatching { zipOut.close() }
        }
    }

    private suspend fun writeDirectoryToZip(
        context: Context,
        directory: DocumentFile,
        prefixPath: String,
        zipOut: ZipOutputStream,
        buffer: ByteArray,
        depth: Int,
        onChunk: (bytesRead: Int) -> Unit
    ) {
        if (depth > MAX_FOLDER_DEPTH) return
        val children = runCatching { directory.listFiles() }.getOrDefault(emptyArray())

        if (children.isEmpty()) {
            val dirEntry = ZipEntry("$prefixPath/")
            zipOut.putNextEntry(dirEntry)
            zipOut.closeEntry()
            return
        }

        for (child in children) {
            currentCoroutineContext().ensureActive()
            val childName = SecurityUtils.sanitizeZipEntryName(child.name ?: continue)
            val entryPath = "$prefixPath/$childName"

            if (child.isDirectory) {
                writeDirectoryToZip(
                    context = context,
                    directory = child,
                    prefixPath = entryPath,
                    zipOut = zipOut,
                    buffer = buffer,
                    depth = depth + 1,
                    onChunk = onChunk
                )
            } else if (child.isFile) {
                val inputStream = runCatching {
                    context.contentResolver.openInputStream(child.uri)
                }.getOrNull() ?: continue

                inputStream.use { input ->
                    val entry = ZipEntry(entryPath).apply {
                        val modified = child.lastModified()
                        if (modified > 0L) time = modified
                    }
                    zipOut.putNextEntry(entry)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        zipOut.write(buffer, 0, read)
                        onChunk(read)
                    }
                    zipOut.closeEntry()
                }
            }
        }
    }

    /**
     * Creates a pending MediaStore.Downloads entry strictly under `Downloads/SetuLAN/`.
     */
    fun createPendingDownloadEntry(
        context: Context,
        sanitizedFileName: String,
        mimeType: String
    ): Uri? {
        val resolver = context.contentResolver
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, sanitizedFileName)
            put(MediaStore.Downloads.MIME_TYPE, mimeType.ifBlank { "application/octet-stream" })
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/SetuLAN/")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        return runCatching { resolver.insert(collection, values) }.getOrNull()
    }

    fun finalizePendingDownloadEntry(context: Context, uri: Uri) {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.IS_PENDING, 0)
        }
        runCatching { context.contentResolver.update(uri, values, null, null) }
    }

    fun deletePendingDownloadEntry(context: Context, uri: Uri) {
        runCatching { context.contentResolver.delete(uri, null, null) }
    }

    private suspend fun skipFully(input: InputStream, bytesToSkip: Long) {
        var remaining = bytesToSkip
        val discard = ByteArray(minOf(STREAM_BUFFER_SIZE.toLong(), remaining.coerceAtLeast(1L)).toInt())
        while (remaining > 0L) {
            currentCoroutineContext().ensureActive()
            val skipped = input.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                val read = input.read(discard, 0, minOf(discard.size.toLong(), remaining).toInt())
                if (read == -1) break
                remaining -= read
            }
        }
    }
}

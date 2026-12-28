package `in`.satishyadav.setulan.util

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.documentfile.provider.DocumentFile
import `in`.satishyadav.setulan.data.model.AllowedFileCategory
import `in`.satishyadav.setulan.data.model.SharedItem
import java.util.Locale

object FileAllowList {

    /**
     * MIME types passed to ActivityResultContracts.OpenMultipleDocuments.
     */
    val pickerMimeTypes: Array<String> = arrayOf(
        "image/*",
        "video/*",
        "application/pdf",
        "application/zip",
        "application/x-zip-compressed",
        "application/vnd.android.package-archive",
        "text/plain"
    )

    private val allowedImageExtensions = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp", "avif")
    private val allowedVideoExtensions = setOf("mp4", "mkv", "mov", "avi", "webm", "3gp", "m4v")

    fun resolveCategory(mimeType: String?, fileName: String?, isDirectory: Boolean = false): AllowedFileCategory? {
        if (isDirectory) return AllowedFileCategory.FOLDER

        val normalizedMime = mimeType?.lowercase(Locale.US)?.trim().orEmpty()
        val ext = fileName?.substringAfterLast('.', "")?.lowercase(Locale.US)?.trim().orEmpty()

        return when {
            normalizedMime.startsWith("image/") || ext in allowedImageExtensions -> AllowedFileCategory.PHOTO
            normalizedMime.startsWith("video/") || ext in allowedVideoExtensions -> AllowedFileCategory.VIDEO
            normalizedMime == "application/pdf" || ext == "pdf" -> AllowedFileCategory.PDF
            normalizedMime == "application/vnd.android.package-archive" || ext == "apk" -> AllowedFileCategory.APK
            normalizedMime == "application/zip" ||
                normalizedMime == "application/x-zip-compressed" ||
                ext == "zip" -> AllowedFileCategory.ZIP
            ext == "txt" -> AllowedFileCategory.TEXT
            normalizedMime == "text/plain" && (ext.isEmpty() || ext == "txt") -> AllowedFileCategory.TEXT
            else -> null
        }
    }

    fun inspectDocumentUri(context: Context, uri: Uri, hintMimeType: String? = null): SharedItem? {
        val resolver = context.contentResolver
        val (displayName, sizeBytes) = queryDisplayNameAndSize(resolver, uri)
        val rawMime = resolver.getType(uri)
            ?: hintMimeType
            ?: guessMimeFromName(displayName)
        val safeName = displayName.ifBlank { "shared_file" }
        val category = resolveCategory(rawMime, safeName, isDirectory = false) ?: return null

        return SharedItem(
            uri = uri,
            displayName = safeName,
            mimeType = rawMime ?: defaultMimeFor(category),
            sizeBytes = sizeBytes,
            category = category,
            isDirectory = false
        )
    }

    fun inspectTreeUri(context: Context, treeUri: Uri): SharedItem? {
        val treeDoc = DocumentFile.fromTreeUri(context, treeUri) ?: return null
        val name = treeDoc.name?.takeIf { it.isNotBlank() } ?: "Shared Folder"
        val children = runCatching { treeDoc.listFiles() }.getOrDefault(emptyArray())
        val totalSize = children.sumOf { if (it.isFile) it.length().coerceAtLeast(0L) else 0L }

        return SharedItem(
            uri = treeUri,
            displayName = name,
            mimeType = "vnd.android.document/directory",
            sizeBytes = totalSize,
            category = AllowedFileCategory.FOLDER,
            isDirectory = true,
            itemCount = children.size
        )
    }

    private fun queryDisplayNameAndSize(resolver: ContentResolver, uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: ""
        var size = 0L

        if (uri.scheme == ContentResolver.SCHEME_CONTENT) {
            runCatching {
                resolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                            name = cursor.getString(nameIdx)
                        }
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            size = cursor.getLong(sizeIdx).coerceAtLeast(0L)
                        }
                    }
                }
            }
        }

        return name to size
    }

    private fun guessMimeFromName(fileName: String): String? {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        if (ext.isEmpty()) return null
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
    }

    private fun defaultMimeFor(category: AllowedFileCategory): String = when (category) {
        AllowedFileCategory.PHOTO -> "image/*"
        AllowedFileCategory.VIDEO -> "video/*"
        AllowedFileCategory.PDF -> "application/pdf"
        AllowedFileCategory.APK -> "application/vnd.android.package-archive"
        AllowedFileCategory.ZIP -> "application/zip"
        AllowedFileCategory.TEXT -> "text/plain"
        AllowedFileCategory.FOLDER -> "vnd.android.document/directory"
    }
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unitIndex = 0
    while (value >= 1024.0 && unitIndex < units.lastIndex) {
        value /= 1024.0
        unitIndex++
    }
    return if (unitIndex == 0) {
        "${bytes} B"
    } else {
        String.format(Locale.US, "%.1f %s", value, units[unitIndex])
    }
}

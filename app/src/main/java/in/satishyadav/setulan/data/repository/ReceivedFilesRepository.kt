package `in`.satishyadav.setulan.data.repository

import android.content.ContentUris
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import `in`.satishyadav.setulan.data.model.AllowedFileCategory
import `in`.satishyadav.setulan.data.model.ReceivedFile
import `in`.satishyadav.setulan.util.FileAllowList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ReceivedFilesRepository(private val context: Context) {

    suspend fun loadReceivedFiles(): List<ReceivedFile> = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val targetPrefix = "${Environment.DIRECTORY_DOWNLOADS}/SetuLAN"

        val projection = arrayOf(
            MediaStore.Downloads._ID,
            MediaStore.Downloads.DISPLAY_NAME,
            MediaStore.Downloads.MIME_TYPE,
            MediaStore.Downloads.SIZE,
            MediaStore.Downloads.RELATIVE_PATH,
            MediaStore.Downloads.DATE_MODIFIED
        )

        val selection = "${MediaStore.Downloads.RELATIVE_PATH} LIKE ?"
        val selectionArgs = arrayOf("$targetPrefix%")
        val sortOrder = "${MediaStore.Downloads.DATE_MODIFIED} DESC"

        val results = mutableListOf<ReceivedFile>()
        runCatching {
            resolver.query(collection, projection, selection, selectionArgs, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads.DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads.MIME_TYPE)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads.SIZE)
                val pathCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads.RELATIVE_PATH)
                val modifiedCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads.DATE_MODIFIED)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol) ?: continue
                    val mime = cursor.getString(mimeCol) ?: "application/octet-stream"
                    val size = cursor.getLong(sizeCol).coerceAtLeast(0L)
                    val relPath = cursor.getString(pathCol) ?: "$targetPrefix/"
                    val modifiedSeconds = cursor.getLong(modifiedCol)

                    val category = FileAllowList.resolveCategory(mime, name)
                        ?: AllowedFileCategory.TEXT

                    results += ReceivedFile(
                        id = id.toString(),
                        uri = ContentUris.withAppendedId(collection, id),
                        displayName = name,
                        mimeType = mime,
                        sizeBytes = size,
                        category = category,
                        relativePath = relPath,
                        receivedAtMillis = modifiedSeconds * 1000L
                    )
                }
            }
        }
        results
    }
}

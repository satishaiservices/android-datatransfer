package `in`.satishyadav.setulan.data.repository

import android.content.ContentUris
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.edit
import `in`.satishyadav.setulan.data.model.AllowedFileCategory
import `in`.satishyadav.setulan.data.model.ReceivedFile
import `in`.satishyadav.setulan.util.FileAllowList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ReceivedFilesRepository(private val context: Context) {

    private val historyPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    suspend fun loadReceivedFiles(): List<ReceivedFile> = withContext(Dispatchers.IO) {
        val clearedBeforeMs = historyPrefs.getLong(KEY_CLEARED_BEFORE_MS, 0L)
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
                    readCursorRow(
                        cursor = cursor,
                        collection = collection,
                        targetPrefix = targetPrefix,
                        clearedBeforeMs = clearedBeforeMs,
                        idCol = idCol,
                        nameCol = nameCol,
                        mimeCol = mimeCol,
                        sizeCol = sizeCol,
                        pathCol = pathCol,
                        modifiedCol = modifiedCol
                    )?.let(results::add)
                }
            }
        }
        results
    }

    @Suppress("LongParameterList")
    private fun readCursorRow(
        cursor: android.database.Cursor,
        collection: android.net.Uri,
        targetPrefix: String,
        clearedBeforeMs: Long,
        idCol: Int,
        nameCol: Int,
        mimeCol: Int,
        sizeCol: Int,
        pathCol: Int,
        modifiedCol: Int
    ): ReceivedFile? {
        val modifiedMillis = cursor.getLong(modifiedCol) * 1000L
        val name = cursor.getString(nameCol) ?: return null
        if (modifiedMillis <= clearedBeforeMs) return null

        val id = cursor.getLong(idCol)
        val mime = cursor.getString(mimeCol) ?: "application/octet-stream"
        val size = cursor.getLong(sizeCol).coerceAtLeast(0L)
        val relPath = cursor.getString(pathCol) ?: "$targetPrefix/"
        val category = FileAllowList.resolveCategory(mime, name) ?: AllowedFileCategory.TEXT

        return ReceivedFile(
            id = id.toString(),
            uri = ContentUris.withAppendedId(collection, id),
            displayName = name,
            mimeType = mime,
            sizeBytes = size,
            category = category,
            relativePath = relPath,
            receivedAtMillis = modifiedMillis
        )
    }

    /**
     * Hides currently visible entries from the Received Files list WITHOUT deleting files on disk.
     * Any new files arriving after this timestamp remain visible.
     */
    fun clearHistoryListOnly() {
        historyPrefs.edit {
            putLong(KEY_CLEARED_BEFORE_MS, System.currentTimeMillis())
        }
    }

    /**
     * Deletes a single file from Downloads/SetuLAN/ via MediaStore.
     */
    suspend fun deleteFile(file: ReceivedFile): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.delete(file.uri, null, null) > 0
        }.getOrDefault(false)
    }

    /**
     * Deletes all provided files from Downloads/SetuLAN/ via MediaStore and returns deleted count.
     */
    suspend fun deleteFiles(files: List<ReceivedFile>): Int = withContext(Dispatchers.IO) {
        var deleted = 0
        for (file in files) {
            val ok = runCatching {
                context.contentResolver.delete(file.uri, null, null) > 0
            }.getOrDefault(false)
            if (ok) deleted++
        }
        deleted
    }

    private companion object {
        const val PREFS_NAME = "setulan_history_prefs"
        const val KEY_CLEARED_BEFORE_MS = "cleared_before_ms"
    }
}

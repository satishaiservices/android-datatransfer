package `in`.satishyadav.setulan

import `in`.satishyadav.setulan.data.model.AllowedFileCategory
import `in`.satishyadav.setulan.util.FileAllowList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FileTypeFilterTest {

    @Test
    fun allowedCategoriesPassStrictAllowList() {
        assertEquals(AllowedFileCategory.PHOTO, FileAllowList.resolveCategory("image/jpeg", "photo.jpg"))
        assertEquals(AllowedFileCategory.PHOTO, FileAllowList.resolveCategory("image/png", "shot.png"))
        assertEquals(AllowedFileCategory.PHOTO, FileAllowList.resolveCategory(null, "clip.heic"))

        assertEquals(AllowedFileCategory.VIDEO, FileAllowList.resolveCategory("video/mp4", "movie.mp4"))
        assertEquals(AllowedFileCategory.VIDEO, FileAllowList.resolveCategory(null, "demo.mkv"))

        assertEquals(AllowedFileCategory.PDF, FileAllowList.resolveCategory("application/pdf", "resume.pdf"))
        assertEquals(AllowedFileCategory.PDF, FileAllowList.resolveCategory(null, "spec.PDF"))

        assertEquals(
            AllowedFileCategory.APK,
            FileAllowList.resolveCategory("application/vnd.android.package-archive", "app.apk")
        )
        assertEquals(AllowedFileCategory.APK, FileAllowList.resolveCategory(null, "setulan.apk"))

        assertEquals(AllowedFileCategory.ZIP, FileAllowList.resolveCategory("application/zip", "bundle.zip"))
        assertEquals(AllowedFileCategory.ZIP, FileAllowList.resolveCategory("application/x-zip-compressed", "a.zip"))

        assertEquals(AllowedFileCategory.TEXT, FileAllowList.resolveCategory("text/plain", "notes.txt"))
        assertEquals(AllowedFileCategory.TEXT, FileAllowList.resolveCategory(null, "readme.TXT"))

        assertEquals(
            AllowedFileCategory.FOLDER,
            FileAllowList.resolveCategory("vnd.android.document/directory", "Vacation", isDirectory = true)
        )
    }

    @Test
    fun disallowedFileTypesAreRejected() {
        val rejectedCases = listOf(
            "application/x-msdownload" to "installer.exe",
            "application/x-sh" to "deploy.sh",
            "application/x-bat" to "run.bat",
            "text/html" to "index.html",
            "text/javascript" to "app.js",
            "application/json" to "config.json",
            "text/csv" to "export.csv",
            "application/x-sqlite3" to "secrets.db",
            "application/octet-stream" to "binary.bin",
            // MIME-spoofed dangerous extensions claiming text/plain must still be rejected
            "text/plain" to "payload.sh",
            "text/plain" to "evil.html",
            "text/plain" to "keys.pem",
            null to "script.py"
        )

        for ((mime, name) in rejectedCases) {
            assertNull(
                "Expected rejected file for mime=$mime, name=$name",
                FileAllowList.resolveCategory(mime, name, isDirectory = false)
            )
        }
    }
}

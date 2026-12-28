package `in`.satishyadav.setulan

import `in`.satishyadav.setulan.util.SecurityUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PathSecurityTest {

    private val maliciousPayloads = listOf(
        "../secret.txt",
        "../../etc/passwd",
        "..\\..\\Windows\\System32\\cmd.exe",
        "%2e%2e%2fsecret.txt",
        "%2E%2E%2F%2E%2E%2Fetc/passwd",
        "%252e%252e%252fdouble.txt",
        "photos/../../secret.pdf",
        "valid\u0000.txt",
        "valid%00.jpg",
        "/Android/data/in.satishyadav.setulan/files/token.txt",
        "/etc/passwd",
        "C:\\Users\\Admin\\Desktop\\keys.txt",
        "nested\\folder\\file.txt",
        "..",
        "."
    )

    @Test
    fun folderBrowsingGuardRejectsAllTraversalAndAbsolutePayloads() {
        for (payload in maliciousPayloads) {
            assertNull(
                "Expected sanitizeRelativeSubPath to reject payload: $payload",
                SecurityUtils.sanitizeRelativeSubPath(payload)
            )
            assertTrue(
                "Expected isUnsafePathPayload=true for payload: $payload",
                SecurityUtils.isUnsafePathPayload(payload)
            )
        }
    }

    @Test
    fun folderBrowsingGuardAllowsValidNestedSubfolders() {
        assertEquals(emptyList<String>(), SecurityUtils.sanitizeRelativeSubPath(null))
        assertEquals(emptyList<String>(), SecurityUtils.sanitizeRelativeSubPath(""))
        assertEquals(listOf("Photos"), SecurityUtils.sanitizeRelativeSubPath("Photos"))
        assertEquals(
            listOf("Trip2026", "Day 1", "Raw"),
            SecurityUtils.sanitizeRelativeSubPath("Trip2026/Day 1/Raw")
        )
        assertFalse(SecurityUtils.isUnsafePathPayload("Trip2026/Day 1/Raw"))
    }

    @Test
    fun fileNameSanitizerNeutralizesTraversalNullBytesAndSeparators() {
        for (payload in maliciousPayloads) {
            val sanitized = SecurityUtils.sanitizeFileName(payload)
            assertNotNull(sanitized)
            assertTrue("Sanitized name must not be blank for $payload", sanitized.isNotBlank())
            assertFalse("Must not contain '..': $sanitized", sanitized.contains(".."))
            assertFalse("Must not contain '/': $sanitized", sanitized.contains('/'))
            assertFalse("Must not contain '\\\\': $sanitized", sanitized.contains('\\'))
            assertFalse("Must not contain null byte: $sanitized", sanitized.contains('\u0000'))
            assertFalse("Must not start with '/': $sanitized", sanitized.startsWith('/'))
        }

        assertEquals("received_file", SecurityUtils.sanitizeFileName(".."))
        assertEquals("received_file", SecurityUtils.sanitizeFileName("../.."))
        assertEquals("secret.txt", SecurityUtils.sanitizeFileName("%2e%2e%2fsecret.txt"))
        assertEquals("token.txt", SecurityUtils.sanitizeFileName("/Android/data/pkg/token.txt"))
        assertEquals("vacation photo.jpg", SecurityUtils.sanitizeFileName("  vacation photo.jpg  "))
    }

    @Test
    fun zipEntrySanitizerPreventsZipSlip() {
        val cleaned = SecurityUtils.sanitizeZipEntryName("../../evil\\entry.txt")
        assertFalse(cleaned.contains(".."))
        assertFalse(cleaned.contains('/'))
        assertFalse(cleaned.contains('\\'))
        assertEquals("entry.txt", cleaned)
    }
}

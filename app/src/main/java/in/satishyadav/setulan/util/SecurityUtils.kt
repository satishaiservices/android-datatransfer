package `in`.satishyadav.setulan.util

import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

object SecurityUtils {

    private val secureRandom = SecureRandom()
    private val windowsReservedChars = Regex("""[<>:"/\\|?*]""")
    private val controlChars = Regex("""[\u0000-\u001F\u007F]""")
    private val multiSpace = Regex("""\s+""")
    private val encodedTraversalPattern = Regex("""(?i)%2e|%2f|%5c|%00""")
    private val absoluteUnixOrDrivePattern = Regex("""^(?:/|[a-zA-Z]:)""")

    fun generatePin(): String = "%04d".format(secureRandom.nextInt(10_000))

    /**
     * Generates a cryptographically strong 256-bit URL-safe session token kept strictly in memory.
     */
    fun generateSessionToken(): String {
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    /**
     * Constant-time string comparison to avoid timing side-channels on PIN or token checks.
     */
    fun constantTimeEquals(expected: String, actual: String): Boolean {
        if (expected.isEmpty() || actual.isEmpty()) return false
        return MessageDigest.isEqual(
            expected.toByteArray(Charsets.UTF_8),
            actual.toByteArray(Charsets.UTF_8)
        )
    }

    /**
     * Iteratively URL-decodes input (up to 2 passes) so double-encoded payloads like
     * `%252e%252e%252f` or `%2e%2e%2f` are caught reliably.
     */
    private fun decodeForInspection(raw: String): String {
        var current = raw
        repeat(2) {
            val decoded = runCatching {
                URLDecoder.decode(current.replace("+", "%2B"), Charsets.UTF_8.name())
            }.getOrDefault(current)
            if (decoded == current) return current
            current = decoded
        }
        return current
    }

    /**
     * Strips path traversal sequences (`../`, `..\`, `%2e%2e%2f`), absolute path prefixes
     * (`/Android/data/`, `C:\`), path separators, null bytes, control characters, and
     * OS-reserved filename characters.
     */
    fun sanitizeFileName(raw: String?, fallback: String = "received_file"): String {
        if (raw.isNullOrBlank()) return fallback

        val decoded = decodeForInspection(raw)
        var cleaned = decoded
            .replace(controlChars, "")
            .replace("\u0000", "")
            .replace("\\", "/")

        // Strip trailing slashes and isolate only the basename after the last separator
        cleaned = cleaned.trimEnd('/').substringAfterLast('/')

        // Reject pure traversal markers or strings that still encode traversal bytes
        if (cleaned.isBlank() || cleaned == "." || cleaned == "..") return fallback
        cleaned = cleaned
            .replace(encodedTraversalPattern, "")
            .replace("..", "")
            .replace(windowsReservedChars, "_")
            .replace(multiSpace, " ")
            .trim()
            .trimStart('.')
            .trimEnd('.', ' ')

        if (cleaned.isBlank()) return fallback

        if (cleaned.length > 180) {
            val dotIndex = cleaned.lastIndexOf('.')
            cleaned = if (dotIndex in (cleaned.length - 12)..(cleaned.length - 2)) {
                val ext = cleaned.substring(dotIndex)
                cleaned.take(180 - ext.length) + ext
            } else {
                cleaned.take(180)
            }
        }
        return cleaned.ifBlank { fallback }
    }

    /**
     * Returns true when [raw] contains any traversal, null-byte, encoded-separator,
     * backslash, or absolute-path indicator.
     */
    fun isUnsafePathPayload(raw: String): Boolean {
        val decoded = decodeForInspection(raw)
        val loweredRaw = raw.lowercase(Locale.US)
        val loweredDecoded = decoded.lowercase(Locale.US)

        return raw.contains('\u0000') ||
            decoded.contains('\u0000') ||
            raw.contains('\\') ||
            decoded.contains('\\') ||
            controlChars.containsMatchIn(raw) ||
            controlChars.containsMatchIn(decoded) ||
            encodedTraversalPattern.containsMatchIn(loweredRaw) ||
            absoluteUnixOrDrivePattern.containsMatchIn(raw.trimStart()) ||
            absoluteUnixOrDrivePattern.containsMatchIn(decoded.trimStart()) ||
            loweredDecoded.contains("..") ||
            loweredRaw.contains("..")
    }

    /**
     * Validates a user-supplied subfolder query parameter (`sub`) into safe single path segments
     * guaranteed not to traverse outside the shared SAF root folder.
     *
     * Returns null if any payload contains traversal attempts (`../`, `..\\`, `%2e%2e%2f`),
     * null bytes, control chars, backslashes, or absolute paths (`/Android/data/`).
     */
    fun sanitizeRelativeSubPath(raw: String?): List<String>? {
        if (raw.isNullOrBlank()) return emptyList()
        if (isUnsafePathPayload(raw)) return null

        val parts = raw.split('/')
        val safeSegments = mutableListOf<String>()
        for (segment in parts) {
            if (segment.isEmpty() || segment == "." || segment == ".." || segment.contains("..")) {
                return null
            }
            safeSegments += segment
        }
        return safeSegments
    }

    /**
     * Safely sanitizes a single zip entry relative path (prevents Zip-Slip attacks).
     */
    fun sanitizeZipEntryName(rawSegment: String): String {
        val clean = sanitizeFileName(rawSegment, fallback = "item")
        return clean.replace("/", "_").replace("\\", "_")
    }

    fun escapeJson(value: String): String = buildString(value.length + 8) {
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        append("\\u%04x".format(ch.code))
                    } else {
                        append(ch)
                    }
                }
            }
        }
    }

    fun contentDispositionAttachment(fileName: String): String {
        val safe = sanitizeFileName(fileName)
        val asciiFallback = safe.map { if (it.code in 0x20..0x7E && it != '"' && it != ';') it else '_' }
            .joinToString("")
        val utf8Encoded = URLEncoder.encode(safe, Charsets.UTF_8.name())
            .replace("+", "%20")
        return "attachment; filename=\"$asciiFallback\"; filename*=UTF-8''$utf8Encoded"
    }
}

sealed interface PairAttemptStatus {
    data object Allowed : PairAttemptStatus
    data class Locked(val retryAfterSeconds: Int) : PairAttemptStatus
}

data class PairFailureOutcome(
    val isNowLocked: Boolean,
    val attemptsRemaining: Int,
    val retryAfterSeconds: Int
)

/**
 * Brute-force guard on POST /api/pair:
 * 5 consecutive failed PIN attempts lock pairing for 30 seconds per client key.
 */
class PairRateLimiter(
    private val maxFailures: Int = 5,
    private val lockoutDurationMs: Long = 30_000L
) {
    private data class AttemptRecord(
        var failures: Int = 0,
        var lockedUntilMillis: Long = 0L
    )

    private val records = ConcurrentHashMap<String, AttemptRecord>()

    fun checkAllowed(clientKey: String, nowMs: Long = System.currentTimeMillis()): PairAttemptStatus {
        val record = records[clientKey] ?: return PairAttemptStatus.Allowed
        synchronized(record) {
            if (record.lockedUntilMillis > nowMs) {
                val remainingMs = record.lockedUntilMillis - nowMs
                val retryAfterSec = ((remainingMs + 999L) / 1000L).toInt().coerceAtLeast(1)
                return PairAttemptStatus.Locked(retryAfterSec)
            }
            if (record.lockedUntilMillis in 1..nowMs) {
                record.failures = 0
                record.lockedUntilMillis = 0L
            }
            return PairAttemptStatus.Allowed
        }
    }

    fun recordFailure(clientKey: String, nowMs: Long = System.currentTimeMillis()): PairFailureOutcome {
        val record = records.computeIfAbsent(clientKey) { AttemptRecord() }
        synchronized(record) {
            if (record.lockedUntilMillis in 1..nowMs) {
                record.failures = 0
                record.lockedUntilMillis = 0L
            }
            record.failures++
            return if (record.failures >= maxFailures) {
                record.lockedUntilMillis = nowMs + lockoutDurationMs
                record.failures = 0
                PairFailureOutcome(
                    isNowLocked = true,
                    attemptsRemaining = 0,
                    retryAfterSeconds = (lockoutDurationMs / 1000L).toInt()
                )
            } else {
                PairFailureOutcome(
                    isNowLocked = false,
                    attemptsRemaining = (maxFailures - record.failures).coerceAtLeast(0),
                    retryAfterSeconds = 0
                )
            }
        }
    }

    fun recordSuccess(clientKey: String) {
        records.remove(clientKey)
    }

    fun resetAll() {
        records.clear()
    }
}

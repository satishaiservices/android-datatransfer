package `in`.satishyadav.setulan.util

/**
 * Pure JVM inactivity auto-off tracker (strict 5-minute default timeout).
 * Automatically resets/pauses while bytes are actively streaming.
 */
class InactivityTracker(
    private val timeoutMillis: Long = DEFAULT_TIMEOUT_MILLIS,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    @Volatile
    private var lastActivityTimestampMs: Long = clockMs()

    fun markActivity() {
        lastActivityTimestampMs = clockMs()
    }

    fun lastActivityMs(): Long = lastActivityTimestampMs

    fun remainingSeconds(hasActiveTransfers: Boolean): Int {
        if (hasActiveTransfers) {
            lastActivityTimestampMs = clockMs()
            return (timeoutMillis / 1000L).toInt()
        }
        val elapsedMs = (clockMs() - lastActivityTimestampMs).coerceAtLeast(0L)
        val remainingMs = (timeoutMillis - elapsedMs).coerceAtLeast(0L)
        return ((remainingMs + 999L) / 1000L).toInt()
            .coerceIn(0, (timeoutMillis / 1000L).toInt())
    }

    fun isExpired(hasActiveTransfers: Boolean): Boolean {
        if (hasActiveTransfers) {
            lastActivityTimestampMs = clockMs()
            return false
        }
        return (clockMs() - lastActivityTimestampMs) >= timeoutMillis
    }

    companion object {
        const val DEFAULT_TIMEOUT_MILLIS = 5L * 60L * 1000L // 5 minutes
    }
}

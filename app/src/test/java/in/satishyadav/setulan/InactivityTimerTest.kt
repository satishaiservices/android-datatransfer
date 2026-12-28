package `in`.satishyadav.setulan

import `in`.satishyadav.setulan.util.InactivityTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InactivityTimerTest {

    @Test
    fun expiresStrictlyAfterFiveMinutesOfZeroActivity() {
        var fakeNow = 1_000_000L
        val tracker = InactivityTracker(
            timeoutMillis = InactivityTracker.DEFAULT_TIMEOUT_MILLIS,
            clockMs = { fakeNow }
        )

        assertEquals(300, tracker.remainingSeconds(hasActiveTransfers = false))
        assertFalse(tracker.isExpired(hasActiveTransfers = false))

        // 4 minutes 59 seconds elapsed — still active
        fakeNow += 299_000L
        assertEquals(1, tracker.remainingSeconds(hasActiveTransfers = false))
        assertFalse(tracker.isExpired(hasActiveTransfers = false))

        // Exactly 5 minutes elapsed — expired
        fakeNow += 1_000L
        assertEquals(0, tracker.remainingSeconds(hasActiveTransfers = false))
        assertTrue(tracker.isExpired(hasActiveTransfers = false))
    }

    @Test
    fun markActivityResetsFiveMinuteCountdown() {
        var fakeNow = 500_000L
        val tracker = InactivityTracker(clockMs = { fakeNow })

        fakeNow += 240_000L // 4 minutes idle
        assertEquals(60, tracker.remainingSeconds(hasActiveTransfers = false))

        // Simulate HTTP request / heartbeat / chunk streamed
        tracker.markActivity()
        assertEquals(300, tracker.remainingSeconds(hasActiveTransfers = false))

        fakeNow += 240_000L // another 4 minutes idle after activity
        assertFalse(tracker.isExpired(hasActiveTransfers = false))
        assertEquals(60, tracker.remainingSeconds(hasActiveTransfers = false))
    }

    @Test
    fun pausesAndResetsWhileBytesAreActivelyStreaming() {
        var fakeNow = 2_000_000L
        val tracker = InactivityTracker(clockMs = { fakeNow })

        // Simulate 25-minute multi-GB file transfer
        repeat(25) {
            fakeNow += 60_000L
            assertFalse("Must never expire mid-transfer", tracker.isExpired(hasActiveTransfers = true))
            assertEquals(300, tracker.remainingSeconds(hasActiveTransfers = true))
        }

        // Transfer finishes: fresh 5-minute idle window starts from last streamed chunk
        fakeNow += 299_000L
        assertFalse(tracker.isExpired(hasActiveTransfers = false))

        fakeNow += 1_000L
        assertTrue(tracker.isExpired(hasActiveTransfers = false))
    }
}

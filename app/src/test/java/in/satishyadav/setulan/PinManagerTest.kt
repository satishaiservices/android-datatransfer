package `in`.satishyadav.setulan

import `in`.satishyadav.setulan.util.PinPairDecision
import `in`.satishyadav.setulan.util.PinSessionManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinManagerTest {

    @Test
    fun generatesValidFourDigitPinAndRefreshesCleanly() {
        val manager = PinSessionManager()
        val firstPin = manager.startOrEnsurePin()
        assertTrue("PIN must be exactly 4 digits", firstPin.matches(Regex("""^\d{4}$""")))

        // Calling startOrEnsurePin again preserves the active session PIN
        assertEquals(firstPin, manager.startOrEnsurePin())

        // Verify refreshPin always produces a valid 4-digit PIN and revokes prior tokens
        val pairResult = manager.attemptPair("192.168.1.20", firstPin)
        assertTrue(pairResult is PinPairDecision.Success)
        val oldToken = (pairResult as PinPairDecision.Success).token
        assertTrue(manager.validateToken(oldToken))

        val refreshed = manager.refreshPin()
        assertTrue("Refreshed PIN must be 4 digits", refreshed.matches(Regex("""^\d{4}$""")))
        assertFalse("Old session token must be revoked on PIN refresh", manager.validateToken(oldToken))
    }

    @Test
    fun validAndInvalidPairingBehavior() {
        val manager = PinSessionManager()
        val validPin = manager.startOrEnsurePin()
        val wrongPin = if (validPin == "0000") "1111" else "0000"

        val invalid = manager.attemptPair("client-a", wrongPin)
        assertTrue(invalid is PinPairDecision.InvalidPin)
        assertEquals(4, (invalid as PinPairDecision.InvalidPin).attemptsRemaining)

        val success = manager.attemptPair("client-a", validPin)
        assertTrue(success is PinPairDecision.Success)
        val token = (success as PinPairDecision.Success).token
        assertTrue(token.length >= 32)
        assertTrue(manager.validateToken(token))
        assertFalse(manager.validateToken("forged-token"))
    }

    @Test
    fun fiveFailedAttemptsLockPairingForThirtySeconds() {
        var fakeNow = 100_000L
        val manager = PinSessionManager(
            maxFailures = 5,
            lockoutDurationMs = 30_000L,
            clockMs = { fakeNow }
        )
        val validPin = manager.startOrEnsurePin()
        val wrongPin = if (validPin == "9999") "8888" else "9999"

        for (attempt in 1..4) {
            val res = manager.attemptPair("192.168.1.50", wrongPin)
            assertTrue("Attempt $attempt should return InvalidPin", res is PinPairDecision.InvalidPin)
            assertEquals(5 - attempt, (res as PinPairDecision.InvalidPin).attemptsRemaining)
        }

        // 5th failed attempt triggers 30-second lockout
        val locked = manager.attemptPair("192.168.1.50", wrongPin)
        assertTrue(locked is PinPairDecision.Locked)
        assertEquals(30, (locked as PinPairDecision.Locked).retryAfterSeconds)

        // Even the CORRECT PIN is rejected while locked
        fakeNow += 10_000L
        val stillLocked = manager.attemptPair("192.168.1.50", validPin)
        assertTrue(stillLocked is PinPairDecision.Locked)
        assertEquals(20, (stillLocked as PinPairDecision.Locked).retryAfterSeconds)

        // After full 30s passes, pairing unlocks and accepts valid PIN
        fakeNow += 20_001L
        val unlocked = manager.attemptPair("192.168.1.50", validPin)
        assertTrue(unlocked is PinPairDecision.Success)
    }

    @Test
    fun stopSessionImmediatelyClearsPinAndRevokesTokens() {
        val manager = PinSessionManager()
        val pin = manager.startOrEnsurePin()
        val success = manager.attemptPair("client-x", pin) as PinPairDecision.Success
        val token = success.token

        assertTrue(manager.validateToken(token))
        assertEquals(1, manager.activeTokenCount())

        manager.clearSession()

        assertEquals("", manager.currentPin)
        assertFalse(manager.validateToken(token))
        assertEquals(0, manager.activeTokenCount())
        assertNotEquals(PinPairDecision.Success(token), manager.attemptPair("client-x", pin))
    }
}

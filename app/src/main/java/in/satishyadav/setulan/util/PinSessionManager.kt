package `in`.satishyadav.setulan.util

import java.util.concurrent.ConcurrentHashMap

sealed interface PinPairDecision {
    data class Success(val token: String) : PinPairDecision
    data class InvalidPin(val attemptsRemaining: Int) : PinPairDecision
    data class Locked(val retryAfterSeconds: Int) : PinPairDecision
}

/**
 * Pure JVM PIN & session-token manager (no Android dependencies) powering both
 * [in.satishyadav.setulan.data.session.SessionController] and unit tests.
 */
class PinSessionManager(
    private val maxFailures: Int = 5,
    private val lockoutDurationMs: Long = 30_000L,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val rateLimiter = PairRateLimiter(
        maxFailures = maxFailures,
        lockoutDurationMs = lockoutDurationMs
    )
    private val activeTokens = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    var currentPin: String = ""
        private set

    fun startOrEnsurePin(): String {
        if (currentPin.isBlank()) {
            currentPin = SecurityUtils.generatePin()
        }
        return currentPin
    }

    fun refreshPin(): String {
        currentPin = SecurityUtils.generatePin()
        activeTokens.clear()
        rateLimiter.resetAll()
        return currentPin
    }

    fun attemptPair(clientKey: String, candidatePin: String): PinPairDecision {
        val now = clockMs()
        when (val status = rateLimiter.checkAllowed(clientKey, now)) {
            is PairAttemptStatus.Locked -> return PinPairDecision.Locked(status.retryAfterSeconds)
            PairAttemptStatus.Allowed -> Unit
        }

        if (currentPin.isBlank() || !SecurityUtils.constantTimeEquals(currentPin, candidatePin)) {
            val outcome = rateLimiter.recordFailure(clientKey, now)
            return if (outcome.isNowLocked) {
                PinPairDecision.Locked(outcome.retryAfterSeconds)
            } else {
                PinPairDecision.InvalidPin(outcome.attemptsRemaining)
            }
        }

        rateLimiter.recordSuccess(clientKey)
        val token = SecurityUtils.generateSessionToken()
        activeTokens.add(token)
        return PinPairDecision.Success(token)
    }

    fun registerExternalToken(token: String) {
        activeTokens.add(token)
    }

    fun validateToken(token: String?): Boolean {
        if (token.isNullOrBlank()) return false
        return activeTokens.any { SecurityUtils.constantTimeEquals(it, token) }
    }

    fun revokeToken(token: String?) {
        if (!token.isNullOrBlank()) activeTokens.remove(token)
    }

    fun activeTokenCount(): Int = activeTokens.size

    fun resetRateLimiter() {
        rateLimiter.resetAll()
    }

    /**
     * Immediately clears the active 4-digit PIN, revokes all session tokens,
     * and resets brute-force counters (called on Stop Session).
     */
    fun clearSession() {
        currentPin = ""
        activeTokens.clear()
        rateLimiter.resetAll()
    }
}

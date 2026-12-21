package space.altavox.domain.v2

import java.security.MessageDigest
import java.security.SecureRandom

data class ScopedApiKeyRecord(
    val keyId: String,
    val businessId: String,
    val keyPrefix: String,
    val keySha256Hex: String,
    val scopes: Set<String>,
    val expiresEpochMs: Long?,
    val revoked: Boolean = false
)

data class ApiKeyAuthResult(
    val allowed: Boolean,
    val reason: String
)

data class RateLimitDecision(
    val allowed: Boolean,
    val remainingRequests: Int,
    val retryAfterSeconds: Long
)

data class WebhookRetryPlan(
    val nextAttemptNumber: Int,
    val sendToDeadLetter: Boolean,
    val delaySeconds: Long
)

/**
 * Phase 13: Universal API & Developer Ecosystem governance engine.
 * Never persists plaintext API keys — stores prefix + SHA-256 hash only.
 */
object DeveloperEcosystemEngine {

    private val random = SecureRandom()

    fun sha256Hex(raw: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(raw.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    fun issueScopedApiKey(
        keyId: String,
        businessId: String,
        scopes: Set<String>,
        expiresEpochMs: Long? = null
    ): Pair<String, ScopedApiKeyRecord> {
        require(businessId.isNotBlank()) { "businessId is required" }
        require(scopes.isNotEmpty()) { "At least one scope is required" }
        val bytes = ByteArray(24)
        random.nextBytes(bytes)
        val secretPart = bytes.joinToString("") { "%02x".format(it) }
        val rawKey = "upos_live_$secretPart"
        val record = ScopedApiKeyRecord(
            keyId = keyId,
            businessId = businessId,
            keyPrefix = rawKey.take(16),
            keySha256Hex = sha256Hex(rawKey),
            scopes = scopes.map { it.trim().uppercase() }.toSet(),
            expiresEpochMs = expiresEpochMs,
            revoked = false
        )
        return rawKey to record
    }

    fun authorizeRequest(
        presentedRawKey: String,
        storedRecord: ScopedApiKeyRecord,
        targetBusinessId: String,
        requiredScope: String,
        nowEpochMs: Long = System.currentTimeMillis()
    ): ApiKeyAuthResult {
        if (storedRecord.revoked) return ApiKeyAuthResult(false, "API key revoked.")
        if (storedRecord.businessId != targetBusinessId) return ApiKeyAuthResult(false, "Tenant mismatch.")
        if (storedRecord.expiresEpochMs != null && nowEpochMs > storedRecord.expiresEpochMs) {
            return ApiKeyAuthResult(false, "API key expired.")
        }
        val presentedHash = sha256Hex(presentedRawKey.trim())
        if (!MessageDigest.isEqual(presentedHash.toByteArray(), storedRecord.keySha256Hex.toByteArray())) {
            return ApiKeyAuthResult(false, "Invalid API key signature.")
        }
        if (requiredScope.trim().uppercase() !in storedRecord.scopes) {
            return ApiKeyAuthResult(false, "Missing required scope: $requiredScope")
        }
        return ApiKeyAuthResult(true, "Authorized")
    }

    fun evaluateRateLimit(
        recentRequestTimestampsMs: List<Long>,
        maxRequestsPerWindow: Int,
        windowMs: Long = 60_000L,
        nowEpochMs: Long = System.currentTimeMillis()
    ): RateLimitDecision {
        val safeMax = maxRequestsPerWindow.coerceAtLeast(1)
        val cutoff = nowEpochMs - windowMs
        val inWindow = recentRequestTimestampsMs.filter { it >= cutoff }
        return if (inWindow.size < safeMax) {
            RateLimitDecision(true, safeMax - inWindow.size - 1, 0L)
        } else {
            val oldest = inWindow.minOrNull() ?: nowEpochMs
            val retrySec = (((oldest + windowMs) - nowEpochMs).coerceAtLeast(1_000L) / 1_000L)
            RateLimitDecision(false, 0, retrySec)
        }
    }

    fun planWebhookRetry(
        currentAttempts: Int,
        maxAttempts: Int = 5
    ): WebhookRetryPlan {
        val next = currentAttempts.coerceAtLeast(0) + 1
        return if (next > maxAttempts.coerceAtLeast(1)) {
            WebhookRetryPlan(nextAttemptNumber = next, sendToDeadLetter = true, delaySeconds = 0L)
        } else {
            val delay = (15L shl (next - 1).coerceAtMost(6)) // 15s, 30s, 60s, 120s, 240s, 480s...
            WebhookRetryPlan(nextAttemptNumber = next, sendToDeadLetter = false, delaySeconds = delay)
        }
    }
}

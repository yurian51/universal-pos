package space.altavox.domain.automation

import java.security.MessageDigest
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.abs

/**
 * Security utilities for n8n integration:
 * - Sensitive PII / credential / card-data redaction before logging or dispatching
 * - HMAC-SHA256 webhook request signing and constant-time verification
 * - Replay protection via timestamp skew window & nonce cache
 * - Per-tenant sliding-window rate limiting
 * - TLS / URL enforcement
 */
object AutomationSecurity {
    private val sensitiveKeys = setOf(
        "password", "passcode", "pin", "cvv", "cvc", "cardnumber", "pan", "track2",
        "apikey", "api_key", "secret", "token", "access_token", "refresh_token",
        "authorization", "webhooksecret", "store_password", "key_password"
    )
    private val partialMaskKeys = setOf("phone", "email", "tin", "tinnumber", "accountnumber")

    fun redactPayload(payload: Map<String, String>): Map<String, String> {
        val out = linkedMapOf<String, String>()
        payload.forEach { (rawKey, rawVal) ->
            val keyLower = rawKey.trim().lowercase()
            out[rawKey] = when {
                sensitiveKeys.any { keyLower.contains(it) } -> "[REDACTED]"
                partialMaskKeys.any { keyLower.contains(it) } -> maskValue(rawVal)
                else -> rawVal
            }
        }
        return out
    }

    fun maskValue(value: String): String {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return ""
        val atIdx = trimmed.indexOf('@')
        if (atIdx > 1) {
            val domain = trimmed.substring(atIdx)
            return "${trimmed.first()}***$domain"
        }
        if (trimmed.length <= 4) return "****"
        return "${trimmed.take(2)}***${trimmed.takeLast(2)}"
    }

    fun validateEndpointUrl(url: String, allowInsecureLocalHttp: Boolean): Result<String> {
        val trimmed = url.trim().trimEnd('/')
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("n8n URL is required"))
        }
        val lower = trimmed.lowercase()
        val isHttps = lower.startsWith("https://")
        val isLocalHttp = lower.startsWith("http://localhost") ||
            lower.startsWith("http://127.0.0.1") ||
            lower.startsWith("http://10.0.2.2")
        if (!isHttps && !(allowInsecureLocalHttp && isLocalHttp)) {
            return Result.failure(
                IllegalArgumentException("TLS (https://) is required for n8n endpoints in production")
            )
        }
        return Result.success(trimmed)
    }
}

object WebhookSignatureVerifier {
    private const val HMAC_ALG = "HmacSHA256"
    private const val MAX_SKEW_MS = 300_000L // 5-minute replay window

    private val seenNonces: MutableSet<String> =
        Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())

    fun signPayload(
        secret: String,
        timestampEpochSec: Long,
        nonce: String,
        body: String
    ): String {
        require(secret.isNotBlank()) { "Webhook signing secret must not be blank" }
        val canonical = "$timestampEpochSec.$nonce.$body"
        val mac = Mac.getInstance(HMAC_ALG)
        mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), HMAC_ALG))
        val digest = mac.doFinal(canonical.toByteArray(Charsets.UTF_8))
        return "sha256=" + digest.joinToString("") { "%02x".format(it) }
    }

    fun verifySignedRequest(
        secret: String,
        signatureHeader: String,
        timestampHeader: String,
        nonceHeader: String,
        body: String,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Result<Unit> {
        if (secret.isBlank()) {
            return Result.failure(SecurityException("Webhook verification secret is not configured"))
        }
        val tsSec = timestampHeader.trim().toLongOrNull()
            ?: return Result.failure(SecurityException("Missing or invalid X-UPOS-Timestamp header"))
        val nonce = nonceHeader.trim()
        if (nonce.length < 8) {
            return Result.failure(SecurityException("Missing or weak X-UPOS-Nonce header"))
        }
        val ageMs = abs(nowEpochMs - tsSec * 1000L)
        if (ageMs > MAX_SKEW_MS) {
            return Result.failure(SecurityException("Webhook timestamp outside 300s replay window"))
        }
        val expected = signPayload(secret, tsSec, nonce, body)
        val providedBytes = signatureHeader.trim().toByteArray(Charsets.UTF_8)
        val expectedBytes = expected.toByteArray(Charsets.UTF_8)
        if (!MessageDigest.isEqual(providedBytes, expectedBytes)) {
            return Result.failure(SecurityException("Invalid HMAC-SHA256 webhook signature"))
        }
        if (!seenNonces.add("$tsSec:$nonce")) {
            return Result.failure(SecurityException("Replay detected: webhook nonce already processed"))
        }
        return Result.success(Unit)
    }

    fun clearNoncesForTest() {
        seenNonces.clear()
    }
}

class AutomationRateLimiter(
    private val maxRequestsPerWindow: Int = 60,
    private val windowMs: Long = 60_000L
) {
    private val buckets = ConcurrentHashMap<String, ArrayDeque<Long>>()

    @Synchronized
    fun tryAcquire(tenantKey: String, nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        val queue = buckets.getOrPut(tenantKey) { ArrayDeque() }
        val cutoff = nowEpochMs - windowMs
        while (queue.isNotEmpty() && queue.first() < cutoff) {
            queue.removeFirst()
        }
        if (queue.size >= maxRequestsPerWindow) {
            return false
        }
        queue.addLast(nowEpochMs)
        return true
    }

    @Synchronized
    fun currentCount(tenantKey: String, nowEpochMs: Long = System.currentTimeMillis()): Int {
        val queue = buckets[tenantKey] ?: return 0
        val cutoff = nowEpochMs - windowMs
        while (queue.isNotEmpty() && queue.first() < cutoff) {
            queue.removeFirst()
        }
        return queue.size
    }
}

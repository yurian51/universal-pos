package space.altavox.domain.security

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Salted PBKDF2-HMAC-SHA256 codec for Manager Override PINs.
 * Supports verifying legacy plaintext PINs while ensuring newly saved PINs
 * are stored as `"v2$<saltHex>$<hashHex>"` instead of plaintext.
 */
object ManagerPinCodec {
    private const val VERSION_PREFIX = "v2$"
    private const val PBKDF2_ITERATIONS = 100_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private val HEX_REGEX = Regex("^[0-9a-f]+$")
    private val secureRandom = SecureRandom()

    fun isHashed(stored: String): Boolean {
        val trimmed = stored.trim()
        if (!trimmed.startsWith(VERSION_PREFIX)) return false
        val parts = trimmed.removePrefix(VERSION_PREFIX).split('$')
        return parts.size == 2 &&
            parts[0].length == SALT_BYTES * 2 &&
            parts[1].length == (KEY_LENGTH_BITS / 8) * 2 &&
            HEX_REGEX.matches(parts[0]) &&
            HEX_REGEX.matches(parts[1])
    }

    fun hashPin(pin: String): String {
        val cleanPin = pin.trim().ifBlank { "1234" }
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val digest = derivePbkdf2(cleanPin, salt)
        return "$VERSION_PREFIX${salt.toHex()}$${digest.toHex()}"
    }

    fun ensureHashed(storedOrPlaintext: String): String {
        val trimmed = storedOrPlaintext.trim()
        return when {
            isHashed(trimmed) -> trimmed
            trimmed.isBlank() -> hashPin("1234")
            else -> hashPin(trimmed.take(12))
        }
    }

    fun verifyPin(stored: String, candidate: String): Boolean {
        val cleanCandidate = candidate.trim()
        if (cleanCandidate.isEmpty()) return false
        val cleanStored = stored.trim()
        if (isHashed(cleanStored)) {
            val parts = cleanStored.removePrefix(VERSION_PREFIX).split('$')
            val salt = hexToBytes(parts[0])
            val expectedDigest = hexToBytes(parts[1])
            val candidateDigest = derivePbkdf2(cleanCandidate, salt)
            return MessageDigest.isEqual(expectedDigest, candidateDigest)
        }
        val legacyExpected = cleanStored.ifBlank { "1234" }
        return MessageDigest.isEqual(
            legacyExpected.toByteArray(Charsets.UTF_8),
            cleanCandidate.toByteArray(Charsets.UTF_8)
        )
    }

    private fun derivePbkdf2(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun hexToBytes(hex: String): ByteArray =
        ByteArray(hex.length / 2) { i ->
            hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
}

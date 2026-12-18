package space.altavox.data.security

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Portable, password-protected backup envelope.
 *
 * Unlike AndroidKeystoreVault, this archive can be decrypted on another device
 * when the owner supplies the recovery password. The password is never stored.
 * The caller is responsible for obtaining a consistent database snapshot before
 * calling [seal], and for staging/validating a restore before replacing live data.
 */
object PortableBackupArchive {
    private const val MAGIC = 0x55504F53 // "UPOS"
    private const val FORMAT_VERSION = 1
    private const val KDF_ITERATIONS = 310_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val MAX_PAYLOAD_BYTES = 256 * 1024 * 1024
    private const val MAX_BUSINESS_ID_CHARS = 160

    data class RestoredPayload(
        val businessId: String,
        val schemaVersion: Int,
        val createdAtEpochMs: Long,
        val payload: ByteArray
    )

    data class ArchiveVerificationResult(
        val businessId: String,
        val schemaVersion: Int,
        val createdAtEpochMs: Long,
        val payloadByteCount: Int,
        val archiveSha256Hex: String,
        val payloadSha256Hex: String
    )

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }

    /** Stable pseudonymous account scope; the raw Firebase UID is never written to the archive. */
    fun ownerScopeId(ownerUid: String): String {
        require(ownerUid.isNotBlank()) { "An authenticated account is required for portable backups." }
        val digest = MessageDigest.getInstance("SHA-256").digest(ownerUid.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
        return "USER_SCOPE_$hex"
    }

    fun seal(
        businessId: String,
        schemaVersion: Int,
        payload: ByteArray,
        password: CharArray,
        createdAtEpochMs: Long = System.currentTimeMillis()
    ): ByteArray {
        require(businessId.isNotBlank() && businessId.length <= MAX_BUSINESS_ID_CHARS)
        require(schemaVersion > 0)
        require(payload.isNotEmpty() && payload.size <= MAX_PAYLOAD_BYTES)
        require(password.size >= 12 && password.any { !it.isWhitespace() }) { "Backup password must contain at least 12 non-whitespace characters." }
        require(createdAtEpochMs > 0L)

        val salt = ByteArray(SALT_BYTES).also(SecureRandom()::nextBytes)
        val iv = ByteArray(IV_BYTES).also(SecureRandom()::nextBytes)
        val aad = associatedData(businessId, schemaVersion, createdAtEpochMs)
        val key = deriveKey(password, salt)
        val ciphertext = try {
            Cipher.getInstance("AES/GCM/NoPadding").run {
                init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
                updateAAD(aad)
                doFinal(payload)
            }
        } finally {
            key.encoded?.fill(0)
        }

        return ByteArrayOutputStream().use { bytes ->
            DataOutputStream(bytes).use { out ->
                out.writeInt(MAGIC)
                out.writeInt(FORMAT_VERSION)
                out.writeUTF(businessId)
                out.writeInt(schemaVersion)
                out.writeLong(createdAtEpochMs)
                out.writeInt(KDF_ITERATIONS)
                out.writeInt(salt.size)
                out.write(salt)
                out.writeInt(iv.size)
                out.write(iv)
                out.writeInt(ciphertext.size)
                out.write(ciphertext)
            }
            bytes.toByteArray()
        }
    }

    fun verifyArchive(
        archive: ByteArray,
        expectedBusinessId: String,
        supportedSchemaVersion: Int,
        password: CharArray
    ): ArchiveVerificationResult {
        val restored = open(
            archive = archive,
            expectedBusinessId = expectedBusinessId,
            supportedSchemaVersion = supportedSchemaVersion,
            password = password
        )
        val archiveDigest = sha256Hex(archive)
        val payloadDigest = sha256Hex(restored.payload)
        restored.payload.fill(0)
        return ArchiveVerificationResult(
            businessId = restored.businessId,
            schemaVersion = restored.schemaVersion,
            createdAtEpochMs = restored.createdAtEpochMs,
            payloadByteCount = archive.size,
            archiveSha256Hex = archiveDigest,
            payloadSha256Hex = payloadDigest
        )
    }

    fun open(
        archive: ByteArray,
        expectedBusinessId: String,
        supportedSchemaVersion: Int,
        password: CharArray
    ): RestoredPayload {
        require(archive.isNotEmpty() && archive.size <= MAX_PAYLOAD_BYTES + 4096)
        require(expectedBusinessId.isNotBlank())
        require(supportedSchemaVersion > 0)
        require(password.size >= 12 && password.any { !it.isWhitespace() }) { "Backup password must contain at least 12 non-whitespace characters." }

        val envelope = DataInputStream(ByteArrayInputStream(archive))
        require(envelope.readInt() == MAGIC) { "Not a Universal POS backup archive." }
        require(envelope.readInt() == FORMAT_VERSION) { "Unsupported backup archive version." }
        val businessId = envelope.readUTF()
        require(businessId == expectedBusinessId) { "Backup belongs to a different business." }
        val schemaVersion = envelope.readInt()
        require(schemaVersion in 1..supportedSchemaVersion) { "Backup database schema is not supported." }
        val createdAt = envelope.readLong()
        require(createdAt > 0L) { "Backup timestamp is invalid." }
        val iterations = envelope.readInt()
        require(iterations == KDF_ITERATIONS) { "Unsupported backup key-derivation parameters." }
        val saltSize = envelope.readInt()
        require(saltSize == SALT_BYTES) { "Invalid backup salt." }
        val salt = ByteArray(saltSize).also(envelope::readFully)
        val ivSize = envelope.readInt()
        require(ivSize == IV_BYTES) { "Invalid backup nonce." }
        val iv = ByteArray(ivSize).also(envelope::readFully)
        val ciphertextSize = envelope.readInt()
        require(ciphertextSize in 17..(MAX_PAYLOAD_BYTES + 16))
        require(ciphertextSize == envelope.available()) { "Backup archive has trailing or truncated data." }
        val ciphertext = ByteArray(ciphertextSize).also(envelope::readFully)

        val key = deriveKey(password, salt)
        val plaintext = try {
            Cipher.getInstance("AES/GCM/NoPadding").run {
                init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
                updateAAD(associatedData(businessId, schemaVersion, createdAt))
                doFinal(ciphertext)
            }
        } catch (error: AEADBadTagException) {
            throw SecurityException("Backup password is incorrect or archive integrity check failed.", error)
        } finally {
            key.encoded?.fill(0)
        }
        require(plaintext.isNotEmpty() && plaintext.size <= MAX_PAYLOAD_BYTES)
        return RestoredPayload(businessId, schemaVersion, createdAt, plaintext)
    }

    private fun deriveKey(password: CharArray, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, KDF_ITERATIONS, KEY_BITS)
        return try {
            val raw = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec).encoded
            try {
                SecretKeySpec(raw, "AES")
            } finally {
                raw.fill(0)
            }
        } finally {
            spec.clearPassword()
        }
    }

    private fun associatedData(businessId: String, schemaVersion: Int, createdAtEpochMs: Long): ByteArray =
        "$MAGIC|$FORMAT_VERSION|$businessId|$schemaVersion|$createdAtEpochMs"
            .toByteArray(Charsets.UTF_8)
}

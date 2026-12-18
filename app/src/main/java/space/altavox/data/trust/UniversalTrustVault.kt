package space.altavox.data.trust

import android.content.Context
import android.net.Uri
import android.util.Base64
import space.altavox.data.security.AndroidKeystoreVault
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

sealed interface VaultStoreResult {
    data class Success(
        val encryptedFilePath: String,
        val mimeType: String,
        val fileSizeBytes: Long,
        val sha256Hex: String
    ) : VaultStoreResult

    data class Rejected(val code: String, val reason: String) : VaultStoreResult
}

object UniversalTrustVault {
    const val MAX_DOCUMENT_BYTES: Long = 5L * 1024L * 1024L // 5 MiB strict limit
    private const val MAGIC_HEADER = "UTV1"
    private const val AES_GCM = "AES/GCM/NoPadding"
    private const val TAG_BITS = 128

    val ALLOWED_MIME_TYPES: Set<String> = setOf(
        "image/jpeg",
        "image/png",
        "image/webp",
        "application/pdf"
    )

    fun detectMimeTypeFromMagicBytes(bytes: ByteArray): String? {
        if (bytes.size < 4) return null
        // JPEG: FF D8 FF
        if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()) {
            return "image/jpeg"
        }
        // PNG: 89 50 4E 47
        if (bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() && bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()) {
            return "image/png"
        }
        // WEBP: RIFF....WEBP
        if (bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
        ) {
            return "image/webp"
        }
        // PDF: %PDF
        if (bytes[0] == '%'.code.toByte() && bytes[1] == 'P'.code.toByte() &&
            bytes[2] == 'D'.code.toByte() && bytes[3] == 'F'.code.toByte()
        ) {
            return "application/pdf"
        }
        return null
    }

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }

    fun hashIdentifier(raw: String): String {
        val normalized = raw.trim().replace(Regex("[\\s-]"), "").uppercase()
        if (normalized.isBlank()) return ""
        return sha256Hex("UT_ID_V1:$normalized".toByteArray(Charsets.UTF_8))
    }

    fun maskIdentifier(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ""
        if (trimmed.length <= 4) return "****"
        val prefix = trimmed.take(4)
        val suffix = trimmed.takeLast(2)
        return "$prefix****$suffix"
    }

    fun encryptDocumentBytes(
        vaultRootDir: File,
        businessId: String,
        documentId: String,
        rawBytes: ByteArray,
        declaredMimeType: String? = null
    ): VaultStoreResult {
        val safeBiz = businessId.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val safeDoc = documentId.replace(Regex("[^A-Za-z0-9_-]"), "_")
        if (safeBiz.isBlank() || safeDoc.isBlank()) {
            return VaultStoreResult.Rejected("INVALID_ID", "Invalid business or document identifier.")
        }
        if (rawBytes.isEmpty()) {
            return VaultStoreResult.Rejected("EMPTY_FILE", "Selected document is empty.")
        }
        if (rawBytes.size.toLong() > MAX_DOCUMENT_BYTES) {
            return VaultStoreResult.Rejected(
                "FILE_TOO_LARGE",
                "Document exceeds 5 MiB limit (${rawBytes.size / 1024} KiB)."
            )
        }
        val detectedMime = detectMimeTypeFromMagicBytes(rawBytes)
            ?: return VaultStoreResult.Rejected(
                "UNSUPPORTED_FORMAT",
                "File content failed magic-byte validation. Only JPEG, PNG, WebP, or PDF documents are accepted."
            )
        if (detectedMime !in ALLOWED_MIME_TYPES) {
            return VaultStoreResult.Rejected("DISALLOWED_MIME", "Unsupported document MIME type: $detectedMime")
        }
        if (!declaredMimeType.isNullOrBlank() && declaredMimeType != detectedMime) {
            // Allow generic octet-stream only if magic bytes verified above, otherwise reject spoofing
            if (declaredMimeType != "application/octet-stream") {
                return VaultStoreResult.Rejected(
                    "MIME_MISMATCH",
                    "Declared type ($declaredMimeType) did not match verified file content ($detectedMime)."
                )
            }
        }

        val sha = sha256Hex(rawBytes)
        val bizDir = File(vaultRootDir, safeBiz).apply { mkdirs() }
        val outFile = File(bizDir, "$safeDoc.enc")

        val encryptedPayload = sealBytes(rawBytes)
        outFile.writeBytes(encryptedPayload)

        return VaultStoreResult.Success(
            encryptedFilePath = outFile.absolutePath,
            mimeType = detectedMime,
            fileSizeBytes = rawBytes.size.toLong(),
            sha256Hex = sha
        )
    }

    fun storeUriInVault(
        context: Context,
        businessId: String,
        documentId: String,
        uri: Uri
    ): VaultStoreResult {
        val resolver = context.contentResolver
        val declaredMime = resolver.getType(uri)
        val bytes = runCatching {
            resolver.openInputStream(uri)?.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_DOCUMENT_BYTES) {
                        return VaultStoreResult.Rejected("FILE_TOO_LARGE", "Document exceeds 5 MiB size limit.")
                    }
                    out.write(buf, 0, read)
                }
                out.toByteArray()
            }
        }.getOrNull() ?: return VaultStoreResult.Rejected("READ_FAILED", "Unable to read selected document.")

        val vaultRoot = File(context.filesDir, "universal_trust_vault")
        return encryptDocumentBytes(vaultRoot, businessId, documentId, bytes, declaredMime)
    }

    fun sealBytes(plaintext: ByteArray): ByteArray {
        val dek = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.ENCRYPT_MODE, dek, GCMParameterSpec(TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plaintext)

        val wrappedDekBytes = AndroidKeystoreVault
            .encrypt(Base64.encodeToString(dek.encoded, Base64.NO_WRAP))
            .toByteArray(Charsets.UTF_8)

        val out = ByteArrayOutputStream(8 + wrappedDekBytes.size + 12 + ciphertext.size)
        out.write(MAGIC_HEADER.toByteArray(Charsets.US_ASCII))
        out.write((wrappedDekBytes.size ushr 8) and 0xFF)
        out.write(wrappedDekBytes.size and 0xFF)
        out.write(wrappedDekBytes)
        out.write(iv)
        out.write(ciphertext)
        return out.toByteArray()
    }

    fun unsealBytes(sealed: ByteArray): ByteArray {
        require(sealed.size > 18) { "Corrupted encrypted vault file." }
        val header = String(sealed, 0, 4, Charsets.US_ASCII)
        require(header == MAGIC_HEADER) { "Unsupported vault file format." }
        val wrappedLen = ((sealed[4].toInt() and 0xFF) shl 8) or (sealed[5].toInt() and 0xFF)
        val dekStart = 6
        val ivStart = dekStart + wrappedLen
        val cipherStart = ivStart + 12
        require(cipherStart < sealed.size) { "Truncated encrypted vault file." }

        val wrappedDekStr = String(sealed, dekStart, wrappedLen, Charsets.UTF_8)
        val dekRaw = Base64.decode(AndroidKeystoreVault.decrypt(wrappedDekStr), Base64.NO_WRAP)
        val dek = SecretKeySpec(dekRaw, "AES")
        val iv = sealed.copyOfRange(ivStart, cipherStart)
        val ciphertext = sealed.copyOfRange(cipherStart, sealed.size)

        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.DECRYPT_MODE, dek, GCMParameterSpec(TAG_BITS, iv))
        return cipher.doFinal(ciphertext)
    }

    fun readEncryptedFile(path: String): Result<ByteArray> = runCatching {
        val file = File(path)
        require(file.exists() && file.isFile) { "Encrypted document file not found locally." }
        unsealBytes(file.readBytes())
    }

    fun secureDeleteEncryptedFile(path: String): Boolean = runCatching {
        if (path.isBlank()) return@runCatching false
        val file = File(path)
        if (!file.exists()) return@runCatching false
        val size = file.length().coerceAtMost(MAX_DOCUMENT_BYTES).toInt()
        if (size > 0) {
            file.writeBytes(ByteArray(size))
        }
        file.delete()
    }.getOrDefault(false)
}

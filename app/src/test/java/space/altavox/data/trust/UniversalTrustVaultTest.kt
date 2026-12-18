package space.altavox.data.trust

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UniversalTrustVaultTest {

    @Test
    fun encryptDocumentBytes_enforcesMagicBytesSizeLimitAndRoundTripDecryption() {
        val tempDir = Files.createTempDirectory("trust_vault_test_").toFile()
        try {
            val validPng = byteArrayOf(
                0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
                0x00, 0x01, 0x02, 0x03, 0x04
            )
            val result = UniversalTrustVault.encryptDocumentBytes(
                vaultRootDir = tempDir,
                businessId = "biz-test",
                documentId = "doc-1",
                rawBytes = validPng,
                declaredMimeType = "image/png"
            )
            assertTrue(result is VaultStoreResult.Success)
            val success = result as VaultStoreResult.Success
            assertEquals("image/png", success.mimeType)
            assertEquals(validPng.size.toLong(), success.fileSizeBytes)
            assertEquals(UniversalTrustVault.sha256Hex(validPng), success.sha256Hex)

            val encryptedBytes = File(success.encryptedFilePath).readBytes()
            assertFalse(encryptedBytes.contentEquals(validPng))
            val decrypted = UniversalTrustVault.readEncryptedFile(success.encryptedFilePath).getOrThrow()
            assertArrayEquals(validPng, decrypted)

            assertTrue(UniversalTrustVault.secureDeleteEncryptedFile(success.encryptedFilePath))
            assertFalse(File(success.encryptedFilePath).exists())

            // Reject executable / invalid file disguised as image/jpeg
            val executableSpoof = "MZ-NOT-AN-IMAGE".toByteArray(Charsets.UTF_8)
            val rejectedFormat = UniversalTrustVault.encryptDocumentBytes(
                vaultRootDir = tempDir,
                businessId = "biz-test",
                documentId = "doc-bad",
                rawBytes = executableSpoof,
                declaredMimeType = "image/jpeg"
            )
            assertTrue(rejectedFormat is VaultStoreResult.Rejected)
            assertEquals("UNSUPPORTED_FORMAT", (rejectedFormat as VaultStoreResult.Rejected).code)

            // Reject declared MIME spoofing (PNG magic bytes claiming application/pdf)
            val rejectedSpoof = UniversalTrustVault.encryptDocumentBytes(
                vaultRootDir = tempDir,
                businessId = "biz-test",
                documentId = "doc-spoof",
                rawBytes = validPng,
                declaredMimeType = "application/pdf"
            )
            assertTrue(rejectedSpoof is VaultStoreResult.Rejected)
            assertEquals("MIME_MISMATCH", (rejectedSpoof as VaultStoreResult.Rejected).code)

            // Reject files strictly over 5 MiB limit
            val oversized = ByteArray((UniversalTrustVault.MAX_DOCUMENT_BYTES + 1L).toInt()).also {
                it[0] = '%'.code.toByte()
                it[1] = 'P'.code.toByte()
                it[2] = 'D'.code.toByte()
                it[3] = 'F'.code.toByte()
            }
            val rejectedSize = UniversalTrustVault.encryptDocumentBytes(
                vaultRootDir = tempDir,
                businessId = "biz-test",
                documentId = "doc-big",
                rawBytes = oversized,
                declaredMimeType = "application/pdf"
            )
            assertTrue(rejectedSize is VaultStoreResult.Rejected)
            assertEquals("FILE_TOO_LARGE", (rejectedSize as VaultStoreResult.Rejected).code)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun identifierMaskingAndHashing_normalizesFormattingAndHidesPii() {
        val masked = UniversalTrustVault.maskIdentifier("19920514-12345-00001-12")
        assertEquals("1992****12", masked)
        assertFalse(masked.contains("12345"))

        val h1 = UniversalTrustVault.hashIdentifier("19920514-12345-00001-12")
        val h2 = UniversalTrustVault.hashIdentifier(" 19920514 12345 00001 12 ")
        assertEquals(h1, h2)
        assertNotEquals(h1, UniversalTrustVault.hashIdentifier("19920514-12345-00001-13"))
    }
}

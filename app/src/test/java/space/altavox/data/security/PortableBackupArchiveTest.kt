package space.altavox.data.security

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PortableBackupArchiveTest {
    private val password = "Correct-Horse-42!".toCharArray()
    private val payload = ByteArray(4096) { index -> (index % 251).toByte() }

    @Test
    fun ownerScopeIsStablePseudonymousAndAccountSpecific() {
        val first = PortableBackupArchive.ownerScopeId("firebase-user-1")
        assertEquals(first, PortableBackupArchive.ownerScopeId("firebase-user-1"))
        assertNotEquals(first, PortableBackupArchive.ownerScopeId("firebase-user-2"))
        org.junit.Assert.assertFalse(first.contains("firebase-user-1"))
    }

    @Test
    fun roundTrip_preservesPayloadAndBusinessMetadata() {
        val archive = PortableBackupArchive.seal(
            businessId = "business_tz_001",
            schemaVersion = 6,
            payload = payload,
            password = password,
            createdAtEpochMs = 1_800_000_000_000L
        )

        val restored = PortableBackupArchive.open(
            archive = archive,
            expectedBusinessId = "business_tz_001",
            supportedSchemaVersion = 6,
            password = password
        )

        assertEquals("business_tz_001", restored.businessId)
        assertEquals(6, restored.schemaVersion)
        assertEquals(1_800_000_000_000L, restored.createdAtEpochMs)
        assertArrayEquals(payload, restored.payload)
    }

    @Test
    fun archiveCannotBeOpenedWithWrongPassword() {
        val archive = PortableBackupArchive.seal("biz", 6, payload, password)
        assertThrows(SecurityException::class.java) {
            PortableBackupArchive.open(archive, "biz", 6, "Wrong-password-42!".toCharArray())
        }
    }

    @Test
    fun archiveCannotBeRestoredIntoAnotherBusiness() {
        val archive = PortableBackupArchive.seal("business-A", 6, payload, password)
        assertThrows(IllegalArgumentException::class.java) {
            PortableBackupArchive.open(archive, "business-B", 6, password)
        }
    }

    @Test
    fun newerSchemaIsRejectedBeforeDecryption() {
        val archive = PortableBackupArchive.seal("biz", 7, payload, password)
        assertThrows(IllegalArgumentException::class.java) {
            PortableBackupArchive.open(archive, "biz", 6, password)
        }
    }

    @Test
    fun modifiedCiphertextFailsAuthentication() {
        val archive = PortableBackupArchive.seal("biz", 6, payload, password)
        archive[archive.lastIndex] = (archive.last().toInt() xor 0x01).toByte()
        assertThrows(SecurityException::class.java) {
            PortableBackupArchive.open(archive, "biz", 6, password)
        }
    }

    @Test
    fun invalidPasswordAndPayloadAreRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            PortableBackupArchive.seal("biz", 6, payload, "short".toCharArray())
        }
        assertThrows(IllegalArgumentException::class.java) {
            PortableBackupArchive.seal("biz", 6, byteArrayOf(), password)
        }
    }

    @Test
    fun invalidArchiveMagicIsRejected() {
        val archive = PortableBackupArchive.seal("biz", 6, payload, password)
        archive[0] = 0
        assertThrows(IllegalArgumentException::class.java) {
            PortableBackupArchive.open(archive, "biz", 6, password)
        }
    }

    @Test
    fun verifyArchive_confirmsIntegrityAndReturnsDeterministicChecksums() {
        val archive = PortableBackupArchive.seal(
            businessId = "business_tz_001",
            schemaVersion = 6,
            payload = payload,
            password = password,
            createdAtEpochMs = 1_800_000_000_000L
        )
        val result = PortableBackupArchive.verifyArchive(
            archive = archive,
            expectedBusinessId = "business_tz_001",
            supportedSchemaVersion = 6,
            password = password
        )
        assertEquals("business_tz_001", result.businessId)
        assertEquals(6, result.schemaVersion)
        assertEquals(64, result.archiveSha256Hex.length)
        assertEquals(64, result.payloadSha256Hex.length)

        archive[archive.lastIndex] = (archive.last().toInt() xor 0xFF).toByte()
        assertThrows(SecurityException::class.java) {
            PortableBackupArchive.verifyArchive(archive, "business_tz_001", 6, password)
        }
    }
}

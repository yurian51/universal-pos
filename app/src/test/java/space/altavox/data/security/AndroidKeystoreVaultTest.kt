package space.altavox.data.security

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AndroidKeystoreVaultTest {
    @Test
    fun backupEnvelopeAuthenticatesAccountScopeAndBusinessName() {
        val ownerScope = PortableBackupArchive.ownerScopeId("firebase-user-a")
        val envelope = AndroidKeystoreVault.sealBackupEnvelope(
            businessId = ownerScope,
            businessName = "Main workspace",
            jsonPayload = "encrypted-room-payload"
        )

        assertEquals(
            "encrypted-room-payload",
            AndroidKeystoreVault.unsealBackupEnvelope(envelope).getOrThrow()
        )

        val changedOwner = JSONObject(envelope).put(
            "businessId",
            PortableBackupArchive.ownerScopeId("firebase-user-b")
        ).toString()
        assertTrue(AndroidKeystoreVault.unsealBackupEnvelope(changedOwner).isFailure)

        val changedName = JSONObject(envelope).put("businessName", "Other workspace").toString()
        assertTrue(AndroidKeystoreVault.unsealBackupEnvelope(changedName).isFailure)

        val missingChecksum = JSONObject(envelope).put("plaintextSha256", "").toString()
        assertTrue(AndroidKeystoreVault.unsealBackupEnvelope(missingChecksum).isFailure)

        val changedChecksum = JSONObject(envelope).put("plaintextSha256", "0".repeat(64)).toString()
        assertTrue(AndroidKeystoreVault.unsealBackupEnvelope(changedChecksum).isFailure)
    }

    @Test
    fun backupEnvelopeRejectsLegacyUnauthenticatedMetadataFormat() {
        val legacy = JSONObject().apply {
            put("format", "UNIVERSAL_POS_ENCRYPTED_BACKUP_V1")
            put("businessId", PortableBackupArchive.ownerScopeId("firebase-user-a"))
            put("ciphertextEnvelope", "v1|legacy")
        }.toString()

        assertTrue(AndroidKeystoreVault.unsealBackupEnvelope(legacy).isFailure)
    }
}

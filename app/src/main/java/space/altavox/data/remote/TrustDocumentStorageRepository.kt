package space.altavox.data.remote

import android.content.Context
import android.net.Uri
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest
import java.util.UUID

data class TrustDocumentUploadResult(
    val storagePath: String,
    val contentType: String,
    val sha256Hex: String,
    val uploadedByUid: String,
    val sizeBytes: Long,
    val uploadedAtEpochMs: Long
)

/**
 * Uploads private KYC/KYB source documents without generating public download URLs.
 * Documents are immutable after upload; retention/deletion is controlled by backend policy.
 */
class TrustDocumentStorageRepository(
    @ApplicationContext private val context: Context,
    private val auth: FirebaseAuth,
    private val db: FirebaseFirestore,
    private val storage: FirebaseStorage
) {
    companion object {
        private const val MAX_DOCUMENT_BYTES = 10L * 1024L * 1024L
        private val SAFE_BUSINESS_ID = Regex("^[A-Za-z0-9_-]{1,128}$")
    }

    suspend fun uploadKycDocument(
        businessId: String,
        uri: Uri
    ): TrustDocumentUploadResult {
        val uid = requireUid()
        validateBusinessId(businessId)
        return upload(
            uid = uid,
            businessId = businessId,
            uri = uri,
            path = { fileName -> "users/$uid/businesses/$businessId/trust/kyc/$uid/$fileName" }
        )
    }

    suspend fun uploadKybDocument(
        businessId: String,
        uri: Uri
    ): TrustDocumentUploadResult {
        val uid = requireUid()
        validateBusinessId(businessId)
        val business = db.collection("businesses").document(businessId).get().await()
        require(business.exists() && business.getString("ownerId") == uid) {
            "Only the registered business owner may upload KYB documents."
        }
        return upload(
            uid = uid,
            businessId = businessId,
            uri = uri,
            path = { fileName -> "users/$uid/businesses/$businessId/trust/kyb/$fileName" }
        )
    }

    private suspend fun upload(
        uid: String,
        businessId: String,
        uri: Uri,
        path: (String) -> String
    ): TrustDocumentUploadResult {
        val contentType = context.contentResolver.getType(uri)
            ?.lowercase()
            ?.takeIf { it in setOf("image/jpeg", "image/png", "application/pdf") }
            ?: throw IllegalArgumentException("Choose a JPEG, PNG or PDF document.")

        val extension = when (contentType) {
            "image/jpeg" -> "jpg"
            "image/png" -> "png"
            "application/pdf" -> "pdf"
            else -> error("Unsupported document type.")
        }

        val (checksum, sizeBytes) = calculateSha256(uri)
        require(sizeBytes in 1..MAX_DOCUMENT_BYTES) {
            "Document must be between 1 byte and 10 MB."
        }

        val fileName = "${UUID.randomUUID()}.$extension"
        val storagePath = path(fileName)
        val metadata = StorageMetadata.Builder()
            .setContentType(contentType)
            .setCustomMetadata("sha256", checksum)
            .setCustomMetadata("uploadedByUid", uid)
            .setCustomMetadata("businessId", businessId)
            .setCustomMetadata("purpose", if ("/kyc/" in storagePath) "KYC" else "KYB")
            .build()

        storage.reference.child(storagePath).putFile(uri, metadata).await()

        return TrustDocumentUploadResult(
            storagePath = storagePath,
            contentType = contentType,
            sha256Hex = checksum,
            uploadedByUid = uid,
            sizeBytes = sizeBytes,
            uploadedAtEpochMs = System.currentTimeMillis()
        )
    }

    private fun calculateSha256(uri: Uri): Pair<String, Long> {
        val digest = MessageDigest.getInstance("SHA-256")
        var totalBytes = 0L
        val buffer = ByteArray(8 * 1024)
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalArgumentException("Unable to open the selected document.")

        input.use { stream ->
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                if (count == 0) continue
                totalBytes += count
                require(totalBytes <= MAX_DOCUMENT_BYTES) {
                    "Document exceeds the 10 MB upload limit."
                }
                digest.update(buffer, 0, count)
            }
        }

        val checksum = digest.digest().joinToString("") { byte ->
            "%02x".format(byte.toInt() and 0xff)
        }
        return checksum to totalBytes
    }

    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Authentication required.")

    private fun validateBusinessId(businessId: String) {
        require(SAFE_BUSINESS_ID.matches(businessId)) { "Invalid business scope." }
    }
}

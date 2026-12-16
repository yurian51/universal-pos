package space.altavox.data.catalog

import android.net.Uri
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.StorageMetadata
import com.google.firebase.storage.StorageReference
import kotlinx.coroutines.suspendCancellableCoroutine
import space.altavox.domain.catalog.CatalogImageDiagnostic
import space.altavox.domain.catalog.CatalogImageDiagnosticException
import space.altavox.domain.catalog.CatalogImageErrorCode
import space.altavox.domain.catalog.CatalogImageStoragePath
import java.io.File
import java.io.IOException
import kotlin.coroutines.resume

data class UploadedStorageObject(
    val bucket: String,
    val storagePath: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val contentType: String
)

interface CatalogImageStorageGateway {
    fun expectedBucket(): String

    suspend fun uploadStagedImage(
        stagedFile: File,
        objectPath: String,
        mimeType: String,
        onProgress: (Float) -> Unit = {}
    ): Result<UploadedStorageObject>

    suspend fun verifyObjectExists(storagePathOrUrl: String): Result<Boolean>

    suspend fun deleteObjectIfOwned(
        storagePathOrUrl: String,
        currentUid: String
    ): Result<Unit>
}

class FirebaseCatalogImageStorageGateway(
    private val firebaseAppProvider: () -> FirebaseApp? = { runCatching { FirebaseApp.getInstance() }.getOrNull() }
) : CatalogImageStorageGateway {

    override fun expectedBucket(): String =
        firebaseAppProvider()?.options?.storageBucket?.trim().orEmpty()

    private fun resolveStorageInstance(): Result<Pair<FirebaseStorage, String>> {
        val app = firebaseAppProvider()
            ?: return Result.failure(
                CatalogImageDiagnosticException(
                    CatalogImageDiagnostic(
                        errorCode = CatalogImageErrorCode.STORAGE_BUCKET_MISMATCH,
                        userMessage = "Firebase app is not initialized for Storage uploads.",
                        stage = "storage_init",
                        retryable = false
                    )
                )
            )
        val bucket = app.options.storageBucket?.trim().orEmpty()
        if (bucket.isBlank()) {
            return Result.failure(
                CatalogImageDiagnosticException(
                    CatalogImageDiagnostic(
                        errorCode = CatalogImageErrorCode.STORAGE_BUCKET_MISMATCH,
                        userMessage = "Firebase Storage bucket is missing from configuration.",
                        stage = "storage_init",
                        retryable = false
                    )
                )
            )
        }
        val storage = FirebaseStorage.getInstance(app, "gs://$bucket")
        return Result.success(storage to bucket)
    }

    override suspend fun uploadStagedImage(
        stagedFile: File,
        objectPath: String,
        mimeType: String,
        onProgress: (Float) -> Unit
    ): Result<UploadedStorageObject> {
        if (!stagedFile.exists() || !stagedFile.isFile || stagedFile.length() <= 0L) {
            return Result.failure(
                CatalogImageDiagnosticException(
                    CatalogImageDiagnostic(
                        errorCode = CatalogImageErrorCode.IMAGE_SOURCE_UNREADABLE,
                        userMessage = "Staged local image is missing or empty. Please select the image again.",
                        stage = "upload_preflight",
                        objectPath = objectPath,
                        retryable = false
                    )
                )
            )
        }
        if (stagedFile.length() > CatalogImageStoragePath.MAX_UPLOAD_BYTES) {
            return Result.failure(
                CatalogImageDiagnosticException(
                    CatalogImageDiagnostic(
                        errorCode = CatalogImageErrorCode.IMAGE_TOO_LARGE,
                        userMessage = "Staged image exceeds the 2 MB limit.",
                        stage = "upload_preflight",
                        objectPath = objectPath,
                        retryable = false
                    )
                )
            )
        }
        val cleanPath = CatalogImageStoragePath.normalizeRelativePath(objectPath)
        if (!CatalogImageStoragePath.isManagedCatalogPath(cleanPath)) {
            return Result.failure(
                CatalogImageDiagnosticException(
                    CatalogImageDiagnostic(
                        errorCode = CatalogImageErrorCode.IMAGE_METADATA_INCONSISTENT,
                        userMessage = "Invalid catalog storage object path.",
                        stage = "upload_preflight",
                        objectPath = cleanPath,
                        retryable = false
                    )
                )
            )
        }

        val (storage, bucket) = resolveStorageInstance().getOrElse { return Result.failure(it) }
        val storageRef = storage.reference.child(cleanPath)

        return suspendCancellableCoroutine { continuation ->
            fun finishFailure(stage: String, error: Throwable) {
                val diag = mapStorageThrowable(
                    error = error,
                    stage = stage,
                    bucket = bucket,
                    objectPath = cleanPath
                )
                Log.w(TAG, "Catalog upload failed: ${diag.formatSanitizedLogMessage()}")
                if (continuation.isActive) {
                    continuation.resume(Result.failure(CatalogImageDiagnosticException(diag, error)))
                }
            }

            val metadata = StorageMetadata.Builder()
                .setContentType(mimeType)
                .build()
            val uploadTask = storageRef.putFile(Uri.fromFile(stagedFile), metadata)
            continuation.invokeOnCancellation { uploadTask.cancel() }

            uploadTask.addOnProgressListener { taskSnapshot ->
                val total = taskSnapshot.totalByteCount
                if (total > 0L) {
                    onProgress((taskSnapshot.bytesTransferred.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                }
            }.addOnSuccessListener { snapshot ->
                val uploadedPath = snapshot.metadata?.path?.let(CatalogImageStoragePath::normalizeRelativePath)
                if (uploadedPath != null && uploadedPath != cleanPath) {
                    finishFailure(
                        "upload_path_verify",
                        IllegalStateException("Upload snapshot path '$uploadedPath' did not match '$cleanPath'.")
                    )
                    return@addOnSuccessListener
                }
                // Verify object metadata & downloadable token URL before confirming upload success.
                storageRef.metadata
                    .addOnSuccessListener { verifiedMeta ->
                        val verifiedPath = CatalogImageStoragePath.normalizeRelativePath(verifiedMeta.path)
                        if (verifiedPath != cleanPath) {
                            finishFailure(
                                "metadata_verify",
                                IllegalStateException("Verified path '$verifiedPath' did not match '$cleanPath'.")
                            )
                            return@addOnSuccessListener
                        }
                        storageRef.downloadUrl
                            .addOnSuccessListener { uri ->
                                val urlString = uri.toString()
                                val mismatch = CatalogImageStoragePath.validateRemoteUrlConsistency(urlString, bucket)
                                if (mismatch != null) {
                                    Log.w(TAG, "Bucket mismatch after upload: ${mismatch.formatSanitizedLogMessage()}")
                                    if (continuation.isActive) {
                                        continuation.resume(Result.failure(CatalogImageDiagnosticException(mismatch)))
                                    }
                                    return@addOnSuccessListener
                                }
                                onProgress(1f)
                                if (continuation.isActive) {
                                    continuation.resume(
                                        Result.success(
                                            UploadedStorageObject(
                                                bucket = bucket,
                                                storagePath = cleanPath,
                                                downloadUrl = urlString,
                                                sizeBytes = verifiedMeta.sizeBytes.takeIf { it > 0L } ?: stagedFile.length(),
                                                contentType = verifiedMeta.contentType ?: mimeType
                                            )
                                        )
                                    )
                                }
                            }
                            .addOnFailureListener { err -> finishFailure("download_url", err) }
                    }
                    .addOnFailureListener { err -> finishFailure("metadata_lookup", err) }
            }.addOnFailureListener { err ->
                finishFailure("upload_put_file", err)
            }.addOnCanceledListener {
                val diag = CatalogImageDiagnostic(
                    errorCode = CatalogImageErrorCode.IMAGE_UPLOAD_CANCELLED,
                    userMessage = "Catalog image upload was cancelled.",
                    stage = "upload_cancelled",
                    bucket = bucket,
                    objectPath = cleanPath,
                    retryable = true
                )
                if (continuation.isActive) {
                    continuation.resume(Result.failure(CatalogImageDiagnosticException(diag)))
                }
            }
        }
    }

    override suspend fun verifyObjectExists(storagePathOrUrl: String): Result<Boolean> {
        val trimmed = storagePathOrUrl.trim()
        if (trimmed.isBlank() || trimmed.startsWith("data:image/", ignoreCase = true)) {
            return Result.success(true)
        }
        val (storage, expectedBucket) = resolveStorageInstance().getOrElse { return Result.failure(it) }
        val targetRef: StorageReference = try {
            if (trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("gs://", ignoreCase = true)) {
                val urlBucket = CatalogImageStoragePath.extractBucketFromStorageUrl(trimmed)
                if (!urlBucket.isNullOrBlank() && !urlBucket.equals(expectedBucket, ignoreCase = true)) {
                    return Result.failure(
                        CatalogImageDiagnosticException(
                            CatalogImageDiagnostic(
                                errorCode = CatalogImageErrorCode.STORAGE_BUCKET_MISMATCH,
                                userMessage = "Remote image bucket '$urlBucket' does not match configured '$expectedBucket'.",
                                stage = "remote_verify",
                                bucket = urlBucket,
                                objectPath = CatalogImageStoragePath.extractStoragePathFromUrl(trimmed).orEmpty(),
                                retryable = false
                            )
                        )
                    )
                }
                if (trimmed.startsWith("https://firebasestorage.googleapis.com/", ignoreCase = true) ||
                    trimmed.startsWith("gs://", ignoreCase = true)
                ) {
                    storage.getReferenceFromUrl(trimmed)
                } else {
                    return Result.success(true)
                }
            } else {
                storage.reference.child(CatalogImageStoragePath.normalizeRelativePath(trimmed))
            }
        } catch (err: Exception) {
            return Result.failure(
                CatalogImageDiagnosticException(
                    mapStorageThrowable(err, "remote_verify_ref", expectedBucket, trimmed),
                    err
                )
            )
        }

        return suspendCancellableCoroutine { continuation ->
            targetRef.metadata
                .addOnSuccessListener {
                    if (continuation.isActive) continuation.resume(Result.success(true))
                }
                .addOnFailureListener { err ->
                    val diag = mapStorageThrowable(
                        error = err,
                        stage = "remote_verify_metadata",
                        bucket = targetRef.bucket,
                        objectPath = CatalogImageStoragePath.normalizeRelativePath(targetRef.path)
                    )
                    if (diag.errorCode == CatalogImageErrorCode.STORAGE_OBJECT_NOT_FOUND) {
                        if (continuation.isActive) continuation.resume(Result.success(false))
                    } else {
                        if (continuation.isActive) {
                            continuation.resume(Result.failure(CatalogImageDiagnosticException(diag, err)))
                        }
                    }
                }
        }
    }

    override suspend fun deleteObjectIfOwned(
        storagePathOrUrl: String,
        currentUid: String
    ): Result<Unit> {
        val objectPath = CatalogImageStoragePath.extractStoragePathFromUrl(storagePathOrUrl)
            ?: CatalogImageStoragePath.normalizeRelativePath(storagePathOrUrl)
                .takeIf { CatalogImageStoragePath.isManagedCatalogPath(it) }
            ?: return Result.success(Unit)

        val ownerUid = CatalogImageStoragePath.extractOwnerUid(objectPath)
        if (ownerUid == null || ownerUid != currentUid.trim()) {
            // Do not attempt to delete objects created under another member's UID or unmanaged paths.
            return Result.success(Unit)
        }

        val (storage, expectedBucket) = resolveStorageInstance().getOrElse { return Result.failure(it) }
        val ref = storage.reference.child(objectPath)
        return suspendCancellableCoroutine { continuation ->
            ref.delete()
                .addOnSuccessListener {
                    if (continuation.isActive) continuation.resume(Result.success(Unit))
                }
                .addOnFailureListener { err ->
                    val diag = mapStorageThrowable(
                        error = err,
                        stage = "delete_orphan",
                        bucket = expectedBucket,
                        objectPath = objectPath
                    )
                    if (diag.errorCode == CatalogImageErrorCode.STORAGE_OBJECT_NOT_FOUND) {
                        // Idempotent cleanup: object is already absent.
                        if (continuation.isActive) continuation.resume(Result.success(Unit))
                    } else {
                        Log.w(TAG, "Orphan cleanup failed: ${diag.formatSanitizedLogMessage()}")
                        if (continuation.isActive) {
                            continuation.resume(Result.failure(CatalogImageDiagnosticException(diag, err)))
                        }
                    }
                }
        }
    }

    companion object {
        private const val TAG = "CatalogImageStorage"

        fun mapStorageThrowable(
            error: Throwable,
            stage: String,
            bucket: String,
            objectPath: String
        ): CatalogImageDiagnostic {
            val chain = generateSequence(error) { it.cause }.toList()
            val existingDiag = chain.filterIsInstance<CatalogImageDiagnosticException>().firstOrNull()
            if (existingDiag != null) return existingDiag.diagnostic

            val storageEx = chain.filterIsInstance<StorageException>().firstOrNull()
            val message = error.message.orEmpty()
            val lower = message.lowercase()
            val isNetworkFailure = chain.any { it is IOException } ||
                lower.contains("network") ||
                lower.contains("timeout") ||
                lower.contains("unable to resolve host") ||
                lower.contains("failed to connect")

            if (storageEx != null) {
                val fbCode = storageEx.errorCode
                val httpCode = storageEx.httpResultCode.takeIf { it > 0 }
                return when (fbCode) {
                    StorageException.ERROR_BUCKET_NOT_FOUND,
                    StorageException.ERROR_PROJECT_NOT_FOUND -> CatalogImageDiagnostic(
                        errorCode = CatalogImageErrorCode.STORAGE_BUCKET_MISMATCH,
                        userMessage = "Firebase Storage bucket '$bucket' is not configured or unavailable.",
                        stage = stage,
                        bucket = bucket,
                        objectPath = objectPath,
                        httpStatusCode = httpCode,
                        firebaseErrorCode = fbCode,
                        retryable = false
                    )
                    StorageException.ERROR_OBJECT_NOT_FOUND -> CatalogImageDiagnostic(
                        errorCode = CatalogImageErrorCode.STORAGE_OBJECT_NOT_FOUND,
                        userMessage = "Storage object was not found at '$objectPath' (bucket '$bucket'). Confirm Firebase Storage is enabled and rules allow access.",
                        stage = stage,
                        bucket = bucket,
                        objectPath = objectPath,
                        httpStatusCode = httpCode ?: 404,
                        firebaseErrorCode = fbCode,
                        retryable = false
                    )
                    StorageException.ERROR_NOT_AUTHENTICATED,
                    StorageException.ERROR_NOT_AUTHORIZED -> CatalogImageDiagnostic(
                        errorCode = CatalogImageErrorCode.STORAGE_PERMISSION_DENIED,
                        userMessage = "Storage permission denied. Sign in with your verified Google account and check Storage security rules.",
                        stage = stage,
                        bucket = bucket,
                        objectPath = objectPath,
                        httpStatusCode = httpCode ?: 403,
                        firebaseErrorCode = fbCode,
                        retryable = false
                    )
                    StorageException.ERROR_CANCELED -> CatalogImageDiagnostic(
                        errorCode = CatalogImageErrorCode.IMAGE_UPLOAD_CANCELLED,
                        userMessage = "Catalog image upload was cancelled.",
                        stage = stage,
                        bucket = bucket,
                        objectPath = objectPath,
                        httpStatusCode = httpCode,
                        firebaseErrorCode = fbCode,
                        retryable = true
                    )
                    StorageException.ERROR_QUOTA_EXCEEDED -> CatalogImageDiagnostic(
                        errorCode = CatalogImageErrorCode.IMAGE_UPLOAD_FAILED,
                        userMessage = "Firebase Storage quota exceeded. Please check project storage quota.",
                        stage = stage,
                        bucket = bucket,
                        objectPath = objectPath,
                        httpStatusCode = httpCode,
                        firebaseErrorCode = fbCode,
                        retryable = false
                    )
                    StorageException.ERROR_RETRY_LIMIT_EXCEEDED -> CatalogImageDiagnostic(
                        errorCode = CatalogImageErrorCode.IMAGE_UPLOAD_FAILED,
                        userMessage = "Network timeout uploading catalog image. Saved locally and ready to retry.",
                        stage = stage,
                        bucket = bucket,
                        objectPath = objectPath,
                        httpStatusCode = httpCode,
                        firebaseErrorCode = fbCode,
                        retryable = true
                    )
                    else -> CatalogImageDiagnostic(
                        errorCode = if (httpCode == 404) CatalogImageErrorCode.STORAGE_OBJECT_NOT_FOUND
                        else if (httpCode == 401 || httpCode == 403) CatalogImageErrorCode.STORAGE_PERMISSION_DENIED
                        else CatalogImageErrorCode.IMAGE_UPLOAD_FAILED,
                        userMessage = when (httpCode) {
                            404 -> "Storage object was not found at '$objectPath' (bucket '$bucket')."
                            401, 403 -> "Storage permission denied for '$objectPath'."
                            else -> "Catalog image upload failed${if (isNetworkFailure) " due to connection loss" else ""}. You can retry or keep it queued."
                        },
                        stage = stage,
                        bucket = bucket,
                        objectPath = objectPath,
                        httpStatusCode = httpCode,
                        firebaseErrorCode = fbCode,
                        retryable = isNetworkFailure || httpCode in listOf(408, 429, 500, 502, 503, 504) || fbCode == StorageException.ERROR_UNKNOWN
                    )
                }
            }

            return when {
                lower.contains("object does not exist") || lower.contains("404") -> CatalogImageDiagnostic(
                    errorCode = CatalogImageErrorCode.STORAGE_OBJECT_NOT_FOUND,
                    userMessage = "Storage object was not found at '$objectPath' (bucket '$bucket').",
                    stage = stage,
                    bucket = bucket,
                    objectPath = objectPath,
                    httpStatusCode = 404,
                    retryable = false
                )
                lower.contains("permission") || lower.contains("unauthorized") || lower.contains("403") -> CatalogImageDiagnostic(
                    errorCode = CatalogImageErrorCode.STORAGE_PERMISSION_DENIED,
                    userMessage = "Storage permission denied. Sign in again or verify Storage rules.",
                    stage = stage,
                    bucket = bucket,
                    objectPath = objectPath,
                    httpStatusCode = 403,
                    retryable = false
                )
                lower.contains("bucket") -> CatalogImageDiagnostic(
                    errorCode = CatalogImageErrorCode.STORAGE_BUCKET_MISMATCH,
                    userMessage = "Storage bucket '$bucket' could not be reached.",
                    stage = stage,
                    bucket = bucket,
                    objectPath = objectPath,
                    retryable = false
                )
                else -> CatalogImageDiagnostic(
                    errorCode = CatalogImageErrorCode.IMAGE_UPLOAD_FAILED,
                    userMessage = if (isNetworkFailure) {
                        "No reliable connection for catalog image upload. Image staged locally for sync."
                    } else {
                        "Catalog image upload failed: ${error.localizedMessage ?: error.javaClass.simpleName}"
                    },
                    stage = stage,
                    bucket = bucket,
                    objectPath = objectPath,
                    retryable = isNetworkFailure
                )
            }
        }
    }
}

package space.altavox.domain.catalog

import android.net.Uri
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/**
 * Structured error codes for every failure mode across image selection, staging,
 * Firebase Storage transport, bucket/rules configuration, and catalog persistence.
 */
enum class CatalogImageErrorCode {
    IMAGE_URI_PERMISSION_DENIED,
    IMAGE_SOURCE_UNREADABLE,
    IMAGE_FORMAT_UNSUPPORTED,
    IMAGE_TOO_LARGE,
    STORAGE_OBJECT_NOT_FOUND,
    STORAGE_PERMISSION_DENIED,
    STORAGE_BUCKET_MISMATCH,
    IMAGE_UPLOAD_CANCELLED,
    IMAGE_UPLOAD_FAILED,
    PRODUCT_SAVE_FAILED,
    IMAGE_METADATA_INCONSISTENT
}

enum class CatalogImageSyncStatus {
    NONE,
    SYNCED,
    PENDING_UPLOAD,
    UPLOADING,
    FAILED,
    MISSING_REMOTE;

    companion object {
        fun fromStored(raw: String?): CatalogImageSyncStatus {
            val normalized = raw?.trim()?.uppercase().orEmpty()
            return entries.firstOrNull { it.name == normalized } ?: NONE
        }
    }
}

/**
 * Non-sensitive diagnostic context safe for logs and UI error details.
 * Never holds auth tokens, credentials, signed URLs with query tokens, or raw binary payloads.
 */
data class CatalogImageDiagnostic(
    val errorCode: CatalogImageErrorCode,
    val userMessage: String,
    val stage: String,
    val bucket: String = "",
    val objectPath: String = "",
    val httpStatusCode: Int? = null,
    val firebaseErrorCode: Int? = null,
    val retryable: Boolean = false
) {
    fun formatSanitizedLogMessage(): String = buildString {
        append("code=").append(errorCode.name)
        append(" stage=").append(stage)
        if (bucket.isNotBlank()) append(" bucket=").append(bucket)
        if (objectPath.isNotBlank()) append(" path=").append(objectPath)
        if (httpStatusCode != null) append(" http=").append(httpStatusCode)
        if (firebaseErrorCode != null) append(" fbCode=").append(firebaseErrorCode)
        append(" retryable=").append(retryable)
    }
}

class CatalogImageDiagnosticException(
    val diagnostic: CatalogImageDiagnostic,
    cause: Throwable? = null
) : IllegalStateException(
    diagnostic.userMessage,
    cause
) {
    val errorCode: CatalogImageErrorCode get() = diagnostic.errorCode
}

data class StagedCatalogImage(
    val imageId: String,
    val stagedFilePath: String,
    val mimeType: String,
    val extension: String,
    val byteSize: Long,
    val widthPx: Int,
    val heightPx: Int,
    val contentSha256: String,
    val createdEpochMs: Long = System.currentTimeMillis()
)

sealed interface ProductImageState {
    data object NoImage : ProductImageState

    data class ExistingImage(
        val imageUrl: String,
        val storagePath: String = "",
        val updatedEpochMs: Long = 0L,
        val isMissingRemote: Boolean = false,
        val diagnostic: CatalogImageDiagnostic? = null
    ) : ProductImageState

    data class NewImageSelected(
        val stagedImage: StagedCatalogImage,
        val uploadStatus: CatalogImageSyncStatus = CatalogImageSyncStatus.PENDING_UPLOAD,
        val uploadProgress: Float? = null,
        val diagnostic: CatalogImageDiagnostic? = null
    ) : ProductImageState

    data class ImageRemoved(
        val previousImageUrl: String = "",
        val previousStoragePath: String = ""
    ) : ProductImageState
}

sealed interface CatalogImageSaveOutcome {
    data class SavedSynced(
        val productId: String,
        val imageUrl: String,
        val storagePath: String
    ) : CatalogImageSaveOutcome

    data class SavedPendingUpload(
        val productId: String,
        val diagnostic: CatalogImageDiagnostic? = null
    ) : CatalogImageSaveOutcome

    data class SavedWithoutImage(
        val productId: String
    ) : CatalogImageSaveOutcome
}

object CatalogImageStoragePath {
    const val MAX_UPLOAD_BYTES: Long = 2_097_152L // 2 MiB strict storage.rules ceiling
    const val MAX_IMAGE_SOURCE_BYTES: Long = 32L * 1024L * 1024L // 32 MiB raw input guard
    const val MAX_CATALOG_DIMENSION_PX: Int = 1280
    const val MAX_DATA_URI_CHARS: Int = 120_000
    const val MAX_STORAGE_PATH_CHARS: Int = 512

    private val SAFE_ID_REGEX = Regex("^[A-Za-z0-9_-]{1,128}$")
    private val SAFE_FILE_REGEX = Regex("^[A-Za-z0-9_-]{1,128}\\.(jpg|png)$")
    private val CANONICAL_PATH_REGEX = Regex(
        "^users/([A-Za-z0-9_-]{1,128})/businesses/([A-Za-z0-9_-]{1,128})/catalog/([A-Za-z0-9_-]{1,128})/([A-Za-z0-9_-]{1,128}\\.(jpg|png))$"
    )
    private val LEGACY_PATH_REGEX = Regex(
        "^users/([A-Za-z0-9_-]{1,128})/businesses/([A-Za-z0-9_-]{1,128})/catalog/([A-Za-z0-9_-]{1,128}\\.(jpg|png))$"
    )

    fun normalizeRelativePath(rawPath: String): String =
        rawPath.trim().trimStart('/').replace(Regex("/{2,}"), "/")

    fun canonicalPath(
        uid: String,
        businessId: String,
        productId: String,
        imageId: String,
        extension: String
    ): String {
        val cleanUid = uid.trim()
        val cleanBiz = businessId.trim()
        val cleanProduct = productId.trim()
        val cleanImage = imageId.trim()
        val cleanExt = extension.trim().lowercase()
        require(SAFE_ID_REGEX.matches(cleanUid)) { "Invalid authenticated user ID for catalog image path." }
        require(SAFE_ID_REGEX.matches(cleanBiz)) { "Invalid business ID for catalog image path." }
        require(SAFE_ID_REGEX.matches(cleanProduct)) { "Invalid product ID for catalog image path." }
        require(SAFE_ID_REGEX.matches(cleanImage)) { "Invalid image ID for catalog image path." }
        require(cleanExt == "jpg" || cleanExt == "png") { "Unsupported catalog image extension: $cleanExt" }
        return "users/$cleanUid/businesses/$cleanBiz/catalog/$cleanProduct/$cleanImage.$cleanExt"
    }

    fun isManagedCatalogPath(rawPath: String): Boolean {
        val normalized = normalizeRelativePath(rawPath)
        return CANONICAL_PATH_REGEX.matches(normalized) || LEGACY_PATH_REGEX.matches(normalized)
    }

    fun isCanonicalCatalogPath(rawPath: String): Boolean {
        val normalized = normalizeRelativePath(rawPath)
        return CANONICAL_PATH_REGEX.matches(normalized)
    }

    fun extractOwnerUid(rawPath: String): String? {
        val normalized = normalizeRelativePath(rawPath)
        return CANONICAL_PATH_REGEX.matchEntire(normalized)?.groupValues?.getOrNull(1)
            ?: LEGACY_PATH_REGEX.matchEntire(normalized)?.groupValues?.getOrNull(1)
    }

    fun extractBusinessId(rawPath: String): String? {
        val normalized = normalizeRelativePath(rawPath)
        return CANONICAL_PATH_REGEX.matchEntire(normalized)?.groupValues?.getOrNull(2)
            ?: LEGACY_PATH_REGEX.matchEntire(normalized)?.groupValues?.getOrNull(2)
    }

    fun extractBucketFromStorageUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return null
        if (trimmed.startsWith("gs://", ignoreCase = true)) {
            val remainder = trimmed.substring(5)
            return remainder.substringBefore('/').trim().ifBlank { null }
        }
        val parsed = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return null
        if (!parsed.host.equals("firebasestorage.googleapis.com", ignoreCase = true)) return null
        val segments = parsed.pathSegments
        // /v0/b/<bucket>/o/<encodedObjectPath>
        val bIndex = segments.indexOf("b")
        return if (bIndex >= 0 && bIndex + 1 < segments.size) {
            segments[bIndex + 1].trim().ifBlank { null }
        } else null
    }

    fun extractStoragePathFromUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank() || trimmed.startsWith("data:", ignoreCase = true)) return null
        if (trimmed.startsWith("gs://", ignoreCase = true)) {
            val remainder = trimmed.substring(5)
            val slashIdx = remainder.indexOf('/')
            if (slashIdx <= 0 || slashIdx == remainder.lastIndex) return null
            val path = normalizeRelativePath(remainder.substring(slashIdx + 1))
            return path.takeIf { isManagedCatalogPath(it) }
        }
        if (isManagedCatalogPath(trimmed)) {
            return normalizeRelativePath(trimmed)
        }
        val parsed = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return null
        if (!parsed.host.equals("firebasestorage.googleapis.com", ignoreCase = true)) return null
        val rawPath = parsed.encodedPath ?: return null
        val marker = "/o/"
        val markerIdx = rawPath.indexOf(marker)
        if (markerIdx < 0) return null
        val encodedObject = rawPath.substring(markerIdx + marker.length)
        if (encodedObject.isBlank()) return null
        val decoded = runCatching {
            URLDecoder.decode(encodedObject, StandardCharsets.UTF_8.name())
        }.getOrNull() ?: return null
        val normalized = normalizeRelativePath(decoded)
        return normalized.ifBlank { null }
    }

    /**
     * Checks whether a persisted Firebase Storage download URL targets the expected bucket
     * and points to a safe, non-traversal catalog path (if it is a Firebase Storage URL).
     */
    fun validateRemoteUrlConsistency(
        rawUrl: String,
        expectedBucket: String?
    ): CatalogImageDiagnostic? {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank() || trimmed.startsWith("data:image/", ignoreCase = true)) return null
        val urlBucket = extractBucketFromStorageUrl(trimmed) ?: return null
        if (!expectedBucket.isNullOrBlank() && !urlBucket.equals(expectedBucket.trim(), ignoreCase = true)) {
            return CatalogImageDiagnostic(
                errorCode = CatalogImageErrorCode.STORAGE_BUCKET_MISMATCH,
                userMessage = "Product image points to storage bucket '$urlBucket' instead of '$expectedBucket'.",
                stage = "url_validation",
                bucket = urlBucket,
                objectPath = extractStoragePathFromUrl(trimmed).orEmpty(),
                retryable = false
            )
        }
        return null
    }
}

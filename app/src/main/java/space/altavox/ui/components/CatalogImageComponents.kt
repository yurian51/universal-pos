package space.altavox.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.util.Base64
import coil.Coil
import coil.annotation.ExperimentalCoilApi
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import com.google.firebase.storage.StorageException
import space.altavox.data.catalog.CatalogImageProcessor
import space.altavox.domain.catalog.CatalogImageDiagnostic
import space.altavox.domain.catalog.CatalogImageDiagnosticException
import space.altavox.domain.catalog.CatalogImageErrorCode
import space.altavox.domain.catalog.CatalogImageStoragePath
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

object CatalogImageUtils {
    const val MAX_CATALOG_IMAGE_URL_CHARS = CatalogImageStoragePath.MAX_DATA_URI_CHARS
    private const val MAX_CATALOG_DIMENSION_PX = 480
    private val KNOWN_THUMBNAIL_BUCKETS = listOf("", "_t280x220", "_t320x220", "_t360x240", "_t640x360")

    fun resolveCatalogImageModel(
        rawUrl: String,
        localStagedFilePath: String = ""
    ): Any? {
        val stagedPath = localStagedFilePath.trim()
        if (stagedPath.isNotBlank()) {
            val stagedFile = File(stagedPath)
            if (stagedFile.exists() && stagedFile.isFile && stagedFile.length() > 0L) {
                return stagedFile
            }
        }
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return null
        if (trimmed.startsWith("data:image/", ignoreCase = true)) {
            val markerIdx = trimmed.indexOf(";base64,", ignoreCase = true)
            if (markerIdx > 0) {
                val payload = trimmed.substring(markerIdx + ";base64,".length)
                return runCatching {
                    Base64.decode(payload, Base64.DEFAULT)
                }.getOrNull()?.takeIf { it.isNotEmpty() }
            }
        }
        return trimmed
    }

    /**
     * Resolves an image model for Compose UI lists without decoding Base64 on the main thread.
     * Inline `data:image/...;base64,...` URIs return a lightweight [InlineCatalogImageModel]
     * whose content-based cache key lets Coil hit MemoryCache without touching Base64.
     */
    fun resolveCatalogImageSource(
        rawUrl: String,
        localStagedFilePath: String = ""
    ): Any? {
        val stagedPath = localStagedFilePath.trim()
        if (stagedPath.isNotBlank()) {
            val stagedFile = File(stagedPath)
            if (stagedFile.exists() && stagedFile.isFile && stagedFile.length() > 0L) {
                return stagedFile
            }
        }
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return null
        if (trimmed.startsWith("data:image/", ignoreCase = true) &&
            trimmed.contains(";base64,", ignoreCase = true)
        ) {
            return InlineCatalogImageModel(
                cacheKey = "inline_${stableContentHash64Hex(trimmed)}",
                dataUri = trimmed
            )
        }
        return trimmed
    }

    internal fun modelFingerprint(model: Any): String = when (model) {
        is InlineCatalogImageModel -> model.cacheKey
        is ByteArray -> "b_${model.size}_${model.contentHashCode()}"
        is File -> "local_${model.name}_${model.lastModified()}"
        is String -> "u_${stableContentHash64Hex(model)}"
        else -> "o_${model.hashCode()}"
    }

    /**
     * Builds a Coil [ImageRequest] with deterministic content-based cache keys and optional
     * thumbnail dimensions + RGB_565 decoding so cards do not decode full-resolution bitmaps.
     */
    fun buildCatalogImageRequest(
        context: Context,
        model: Any?,
        productId: String,
        updatedEpochMs: Long,
        bypassCache: Boolean = false,
        targetWidthPx: Int = 0,
        targetHeightPx: Int = 0,
        preferRgb565: Boolean = false
    ): ImageRequest? {
        if (model == null) return null
        val versionSuffix = when {
            model is File -> "local_${model.name}_${model.lastModified()}"
            updatedEpochMs > 0L -> "v_${updatedEpochMs}_${modelFingerprint(model)}"
            else -> "h_${modelFingerprint(model)}"
        }
        val baseKey = "catalog_${productId.ifBlank { "draft" }}_$versionSuffix"
        val sized = targetWidthPx > 0 && targetHeightPx > 0
        val memoryKey = if (sized) "${baseKey}_t${targetWidthPx}x${targetHeightPx}" else baseKey
        val diskKey = when {
            model is String && model.startsWith("https://", ignoreCase = true) -> baseKey
            model is InlineCatalogImageModel -> baseKey
            else -> null
        }

        val builder = ImageRequest.Builder(context)
            .data(model)
            .crossfade(if (sized) 90 else 150)
            .memoryCacheKey(memoryKey)
            .diskCacheKey(diskKey)
            .memoryCachePolicy(if (bypassCache) CachePolicy.WRITE_ONLY else CachePolicy.ENABLED)
            .diskCachePolicy(if (bypassCache) CachePolicy.WRITE_ONLY else CachePolicy.ENABLED)

        if (sized) {
            builder
                .size(targetWidthPx, targetHeightPx)
                .precision(Precision.INEXACT)
        }
        if (preferRgb565) {
            builder
                .allowRgb565(true)
                .bitmapConfig(Bitmap.Config.RGB_565)
        }
        return builder.build()
    }

    @OptIn(ExperimentalCoilApi::class)
    fun evictCatalogImageCache(
        context: Context,
        productId: String,
        rawUrl: String = "",
        updatedEpochMs: Long = 0L
    ) {
        runCatching {
            val imageLoader = Coil.imageLoader(context.applicationContext)
            val prefix = "catalog_${productId.ifBlank { "draft" }}"
            val fingerprints = buildList {
                if (rawUrl.isNotBlank()) {
                    add("u_${stableContentHash64Hex(rawUrl)}")
                    if (rawUrl.startsWith("data:image/", ignoreCase = true)) {
                        add("inline_${stableContentHash64Hex(rawUrl)}")
                    }
                    add(rawUrl.hashCode().toString())
                }
            }
            for (fp in fingerprints) {
                val baseKey = "${prefix}_v_${updatedEpochMs}_$fp"
                val hashKey = "${prefix}_h_$fp"
                for (suffix in KNOWN_THUMBNAIL_BUCKETS) {
                    imageLoader.memoryCache?.remove(coil.memory.MemoryCache.Key("$baseKey$suffix"))
                    imageLoader.memoryCache?.remove(coil.memory.MemoryCache.Key("$hashKey$suffix"))
                }
                imageLoader.diskCache?.remove(baseKey)
                imageLoader.diskCache?.remove(hashKey)
            }
            if (rawUrl.isNotBlank()) {
                imageLoader.memoryCache?.remove(coil.memory.MemoryCache.Key(rawUrl))
                imageLoader.diskCache?.remove(rawUrl)
            }
        }
    }

    /**
     * Classifies whether a Storage failure represents an unprovisioned/unreachable Storage
     * backend or transient outage vs input/auth programmer error. Retained for callers that
     * inspect Storage exception chains cleanly without swallowing silent corruption.
     */
    fun isStorageUnavailableFallback(error: Throwable): Boolean {
        val chain = generateSequence(error) { it.cause }.toList()
        val diag = chain.filterIsInstance<CatalogImageDiagnosticException>().firstOrNull()
        if (diag != null) {
            return diag.errorCode in setOf(
                CatalogImageErrorCode.STORAGE_OBJECT_NOT_FOUND,
                CatalogImageErrorCode.STORAGE_BUCKET_MISMATCH,
                CatalogImageErrorCode.STORAGE_PERMISSION_DENIED,
                CatalogImageErrorCode.IMAGE_UPLOAD_FAILED
            )
        }
        val storageEx = chain.filterIsInstance<StorageException>().firstOrNull()
        if (storageEx != null) {
            return when (storageEx.errorCode) {
                StorageException.ERROR_OBJECT_NOT_FOUND,
                StorageException.ERROR_BUCKET_NOT_FOUND,
                StorageException.ERROR_PROJECT_NOT_FOUND,
                StorageException.ERROR_QUOTA_EXCEEDED,
                StorageException.ERROR_NOT_AUTHENTICATED,
                StorageException.ERROR_NOT_AUTHORIZED,
                StorageException.ERROR_RETRY_LIMIT_EXCEEDED,
                StorageException.ERROR_UNKNOWN -> true
                else -> storageEx.httpResultCode in listOf(403, 404, 412, 500, 502, 503)
            }
        }
        return chain.any { cause ->
            val msg = cause.message.orEmpty().lowercase()
            msg.contains("object does not exist") ||
                msg.contains("bucket") ||
                msg.contains("not found") ||
                msg.contains("404") ||
                msg.contains("permission") ||
                msg.contains("unauthorized")
        }
    }

    fun isRemoteObjectMissingError(error: Throwable?): Boolean {
        if (error == null) return false
        val chain = generateSequence(error) { it.cause }.toList()
        val diag = chain.filterIsInstance<CatalogImageDiagnosticException>().firstOrNull()
        if (diag?.errorCode == CatalogImageErrorCode.STORAGE_OBJECT_NOT_FOUND) return true
        val storageEx = chain.filterIsInstance<StorageException>().firstOrNull()
        if (storageEx != null && (storageEx.errorCode == StorageException.ERROR_OBJECT_NOT_FOUND || storageEx.httpResultCode == 404)) {
            return true
        }
        return chain.any { cause ->
            val msg = cause.message.orEmpty().lowercase()
            msg.contains("object does not exist") || msg.contains("http 404") || msg.contains("status 404")
        }
    }

    /**
     * Reads [uri] once into an isolated app-private temp file, validates headers, applies EXIF
     * orientation, and produces a compact inline data URI when inline fallback is explicitly used.
     */
    fun encodeCompactCatalogDataUri(context: Context, uri: Uri): Result<String> = runCatching {
        val tempDir = File(context.applicationContext.cacheDir, "catalog_inline_tmp").apply { mkdirs() }
        val tempFile = File(tempDir, "inline_${UUID.randomUUID()}.tmp")
        try {
            CatalogImageProcessor.copyUriToTempFile(context.applicationContext, uri, tempFile)
            CatalogImageProcessor.inspectImageBytes(tempFile)
            CatalogImageProcessor.encodeCompactDataUriFromStagedFile(tempFile)
        } finally {
            tempFile.delete()
        }
    }

    internal fun encodeScaledCatalogBitmap(source: Bitmap): String {
        val longest = max(source.width, source.height).coerceAtLeast(1)
        val baseScale = (MAX_CATALOG_DIMENSION_PX.toFloat() / longest.toFloat()).coerceAtMost(1f)
        val dimensionScales = listOf(baseScale, baseScale * 0.78f, baseScale * 0.58f, baseScale * 0.42f)

        for (scale in dimensionScales) {
            val targetW = (source.width * scale).roundToInt().coerceAtLeast(1)
            val targetH = (source.height * scale).roundToInt().coerceAtLeast(1)
            val resized = if (targetW == source.width && targetH == source.height) {
                source
            } else {
                Bitmap.createScaledBitmap(source, targetW, targetH, true)
            }
            val composited = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
            try {
                val canvas = Canvas(composited)
                canvas.drawColor(Color.WHITE)
                canvas.drawBitmap(resized, 0f, 0f, null)

                for (quality in listOf(84, 74, 62, 50, 38)) {
                    val out = ByteArrayOutputStream()
                    composited.compress(Bitmap.CompressFormat.JPEG, quality, out)
                    val encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                    val dataUri = "data:image/jpeg;base64,$encoded"
                    if (dataUri.length <= MAX_CATALOG_IMAGE_URL_CHARS) {
                        return dataUri
                    }
                }
            } finally {
                if (resized !== source) resized.recycle()
                composited.recycle()
            }
        }
        throw CatalogImageDiagnosticException(
            CatalogImageDiagnostic(
                errorCode = CatalogImageErrorCode.IMAGE_TOO_LARGE,
                userMessage = "Catalog image could not be compressed within the storage size limit.",
                stage = "inline_bitmap_encode",
                retryable = false
            )
        )
    }
}

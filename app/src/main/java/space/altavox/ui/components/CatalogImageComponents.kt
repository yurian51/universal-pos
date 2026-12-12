package space.altavox.ui.components

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Base64
import com.google.firebase.storage.StorageException
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

object CatalogImageUtils {
    const val MAX_CATALOG_IMAGE_URL_CHARS = 120_000
    private const val MAX_CATALOG_DIMENSION_PX = 480

    fun resolveCatalogImageModel(rawUrl: String): Any? {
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

    fun isStorageUnavailableFallback(error: Throwable): Boolean {
        val chain = generateSequence(error) { it.cause }.toList()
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

    fun encodeCompactCatalogDataUri(context: Context, uri: Uri): Result<String> = runCatching {
        val resolver = context.contentResolver
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        } ?: error("Unable to read selected image")

        val rawW = boundsOpts.outWidth
        val rawH = boundsOpts.outHeight
        val decoded: Bitmap = if (rawW > 0 && rawH > 0) {
            var sampleSize = 1
            while ((rawW / sampleSize) > MAX_CATALOG_DIMENSION_PX * 2 ||
                (rawH / sampleSize) > MAX_CATALOG_DIMENSION_PX * 2
            ) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: decodeWithImageDecoderFallback(resolver, uri)
                ?: error("Failed to decode selected image")
        } else {
            decodeWithImageDecoderFallback(resolver, uri)
                ?: error("Selected file is not a supported image")
        }

        try {
            encodeScaledCatalogBitmap(decoded)
        } finally {
            decoded.recycle()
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
        error("Catalog image could not be compressed within the storage size limit.")
    }

    private fun decodeWithImageDecoderFallback(
        resolver: ContentResolver,
        uri: Uri
    ): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        return runCatching {
            val source = ImageDecoder.createSource(resolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val w = info.size.width.coerceAtLeast(1)
                val h = info.size.height.coerceAtLeast(1)
                val longest = max(w, h)
                if (longest > MAX_CATALOG_DIMENSION_PX * 2) {
                    val ratio = (MAX_CATALOG_DIMENSION_PX * 2).toFloat() / longest.toFloat()
                    decoder.setTargetSize(
                        (w * ratio).roundToInt().coerceAtLeast(1),
                        (h * ratio).roundToInt().coerceAtLeast(1)
                    )
                }
            }
        }.getOrNull()
    }
}

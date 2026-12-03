package space.altavox.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.util.Base64
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

object BusinessLogoUtils {
    const val MAX_LOGO_DIMENSION_PX = 640
    const val MAX_LOGO_BASE64_LENGTH = 960_000

    /**
     * Reads a picked gallery/photo URI (via Android Photo Picker - zero storage permissions),
     * scales cleanly within [MAX_LOGO_DIMENSION_PX] x [MAX_LOGO_DIMENSION_PX], and encodes up to
     * ~960 KB Base64 (safe within Firestore's 1 MiB document ceiling) for sharp circular display.
     */
    fun processPickedLogoBase64(context: Context, uri: Uri): Result<String> = runCatching {
        val resolver = context.contentResolver
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsStream = resolver.openInputStream(uri) ?: error("Unable to read selected image")
        boundsStream.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }

        val rawW = boundsOpts.outWidth
        val rawH = boundsOpts.outHeight

        val decoded: Bitmap = if (rawW > 0 && rawH > 0) {
            var sampleSize = 1
            while ((rawW / sampleSize) > MAX_LOGO_DIMENSION_PX * 2 || (rawH / sampleSize) > MAX_LOGO_DIMENSION_PX * 2) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decodeStream = resolver.openInputStream(uri) ?: error("Unable to read selected image")
            decodeStream.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: decodeWithImageDecoderFallback(resolver, uri)
                ?: error("Failed to decode selected image")
        } else {
            decodeWithImageDecoderFallback(resolver, uri)
                ?: error("Selected file is not a valid image")
        }

        try {
            encodeScaledBitmap(decoded)
        } finally {
            decoded.recycle()
        }
    }

    private fun decodeWithImageDecoderFallback(
        resolver: android.content.ContentResolver,
        uri: Uri
    ): Bitmap? {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.P) return null
        return runCatching {
            val source = android.graphics.ImageDecoder.createSource(resolver, uri)
            android.graphics.ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                val w = info.size.width.coerceAtLeast(1)
                val h = info.size.height.coerceAtLeast(1)
                val longest = max(w, h)
                if (longest > MAX_LOGO_DIMENSION_PX * 2) {
                    val ratio = (MAX_LOGO_DIMENSION_PX * 2).toFloat() / longest.toFloat()
                    decoder.setTargetSize(
                        (w * ratio).roundToInt().coerceAtLeast(1),
                        (h * ratio).roundToInt().coerceAtLeast(1)
                    )
                }
            }
        }.getOrNull()
    }

    internal fun encodeScaledBitmap(source: Bitmap): String {
        val longest = max(source.width, source.height).coerceAtLeast(1)
        val baseScale = (MAX_LOGO_DIMENSION_PX.toFloat() / longest.toFloat()).coerceAtMost(1f)
        val dimensionScales = listOf(baseScale, baseScale * 0.75f, baseScale * 0.55f)

        for (stepIdx in dimensionScales.indices) {
            val scale = dimensionScales[stepIdx]
            val targetW = (source.width * scale).roundToInt().coerceAtLeast(1)
            val targetH = (source.height * scale).roundToInt().coerceAtLeast(1)

            val resized = if (targetW == source.width && targetH == source.height) {
                source
            } else {
                Bitmap.createScaledBitmap(source, targetW, targetH, true)
            }

            // Composite onto clean white background so transparent PNGs stay legible in dark & light themes
            val composited = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
            try {
                val canvas = Canvas(composited)
                canvas.drawColor(Color.WHITE)
                canvas.drawBitmap(resized, 0f, 0f, null)

                if (stepIdx == 0) {
                    val pngOut = ByteArrayOutputStream()
                    composited.compress(Bitmap.CompressFormat.PNG, 100, pngOut)
                    val pngB64 = Base64.encodeToString(pngOut.toByteArray(), Base64.NO_WRAP)
                    if (pngB64.length <= MAX_LOGO_BASE64_LENGTH) {
                        return pngB64
                    }
                }

                for (quality in listOf(95, 88, 78, 66, 52, 40)) {
                    val jpgOut = ByteArrayOutputStream()
                    composited.compress(Bitmap.CompressFormat.JPEG, quality, jpgOut)
                    val jpgB64 = Base64.encodeToString(jpgOut.toByteArray(), Base64.NO_WRAP)
                    if (jpgB64.length <= MAX_LOGO_BASE64_LENGTH) {
                        return jpgB64
                    }
                }
            } finally {
                if (resized !== source) resized.recycle()
                composited.recycle()
            }
        }
        error("Logo image is too large to fit within the 1 MB storage limit")
    }

    fun decodeImageBitmap(logoBase64: String): ImageBitmap? {
        if (logoBase64.isBlank()) return null
        return runCatching {
            val bytes = Base64.decode(logoBase64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
    }

    fun trustedStorageImageUrl(rawUrl: String): String = runCatching {
        val uri = Uri.parse(rawUrl.trim())
        rawUrl.trim().takeIf {
            uri.scheme.equals("https", ignoreCase = true) &&
                uri.host.equals("firebasestorage.googleapis.com", ignoreCase = true)
        }.orEmpty()
    }.getOrDefault("")

    fun resolveReceiptQrSizeDp(setting: String): Dp = when (setting.uppercase()) {
        "SMALL" -> 56.dp
        "STANDARD" -> 84.dp
        else -> 68.dp // COMPACT default — neat, balanced, scannable without dominating receipt
    }
}

@Composable
fun BusinessLogoBadge(
    logoBase64: String,
    businessName: String,
    sizeDp: Dp = 36.dp,
    @Suppress("UNUSED_PARAMETER") cornerRadius: Dp = 8.dp,
    modifier: Modifier = Modifier,
    logoUrl: String = ""
) {
    val imageBitmap by androidx.compose.runtime.produceState<ImageBitmap?>(
        initialValue = null,
        logoBase64
    ) {
        value = if (logoBase64.isBlank()) {
            null
        } else {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                BusinessLogoUtils.decodeImageBitmap(logoBase64)
            }
        }
    }
    val trustedUrl = remember(logoUrl) { BusinessLogoUtils.trustedStorageImageUrl(logoUrl) }
    val remotePainter = rememberAsyncImagePainter(model = trustedUrl)
    val remoteImageReady = trustedUrl.isNotBlank() && remotePainter.state is AsyncImagePainter.State.Success
    val decodedBitmap = imageBitmap

    if (decodedBitmap != null || remoteImageReady) {
        Surface(
            modifier = modifier
                .size(sizeDp)
                .clip(CircleShape),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
        ) {
            if (decodedBitmap != null) {
                Image(
                    bitmap = decodedBitmap,
                    contentDescription = "$businessName logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(CircleShape)
                )
            } else {
                Image(
                    painter = remotePainter,
                    contentDescription = "$businessName logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(CircleShape)
                )
            }
        }
    } else {
        val initials = businessName
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifBlank { "UP" }
        Box(
            modifier = modifier
                .size(sizeDp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initials,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontWeight = FontWeight.Bold,
                fontSize = (sizeDp.value * 0.36f).coerceIn(10f, 24f).sp
            )
        }
    }
}

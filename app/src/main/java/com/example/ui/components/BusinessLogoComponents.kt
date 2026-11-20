package com.example.ui.components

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

object BusinessLogoUtils {
    const val MAX_LOGO_DIMENSION_PX = 160
    const val MAX_LOGO_BASE64_LENGTH = 48_000

    /**
     * Reads a picked gallery/photo URI (via Android Photo Picker - zero storage permissions),
     * downscales cleanly to fit within [MAX_LOGO_DIMENSION_PX] x [MAX_LOGO_DIMENSION_PX],
     * and encodes a compact crisp Base64 string safe for Firestore & HTML/Compose receipts.
     */
    fun processPickedLogoBase64(context: Context, uri: Uri): Result<String> = runCatching {
        val resolver = context.contentResolver
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        } ?: error("Unable to read selected image")

        val rawW = boundsOpts.outWidth
        val rawH = boundsOpts.outHeight
        require(rawW > 0 && rawH > 0) { "Selected file is not a valid image" }

        var sampleSize = 1
        while ((rawW / sampleSize) > MAX_LOGO_DIMENSION_PX * 2 || (rawH / sampleSize) > MAX_LOGO_DIMENSION_PX * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: error("Failed to decode logo bitmap")

        try {
            encodeScaledBitmap(decoded)
        } finally {
            decoded.recycle()
        }
    }

    internal fun encodeScaledBitmap(source: Bitmap): String {
        val longest = max(source.width, source.height).coerceAtLeast(1)
        val scale = (MAX_LOGO_DIMENSION_PX.toFloat() / longest.toFloat()).coerceAtMost(1f)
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

            // Try compact PNG first, fall back to tuned JPEG if needed
            val pngOut = ByteArrayOutputStream()
            composited.compress(Bitmap.CompressFormat.PNG, 100, pngOut)
            val pngB64 = Base64.encodeToString(pngOut.toByteArray(), Base64.NO_WRAP)
            if (pngB64.length <= MAX_LOGO_BASE64_LENGTH) {
                return pngB64
            }

            for (quality in listOf(90, 78, 65, 50)) {
                val jpgOut = ByteArrayOutputStream()
                composited.compress(Bitmap.CompressFormat.JPEG, quality, jpgOut)
                val jpgB64 = Base64.encodeToString(jpgOut.toByteArray(), Base64.NO_WRAP)
                if (jpgB64.length <= MAX_LOGO_BASE64_LENGTH) {
                    return jpgB64
                }
            }
            error("Logo image is too complex to fit within receipt storage limits")
        } finally {
            if (resized !== source) resized.recycle()
            composited.recycle()
        }
    }

    fun decodeImageBitmap(logoBase64: String): ImageBitmap? {
        if (logoBase64.isBlank()) return null
        return runCatching {
            val bytes = Base64.decode(logoBase64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
    }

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
    cornerRadius: Dp = 8.dp,
    modifier: Modifier = Modifier
) {
    val imageBitmap = remember(logoBase64) {
        BusinessLogoUtils.decodeImageBitmap(logoBase64)
    }
    if (imageBitmap != null) {
        Surface(
            modifier = modifier.size(sizeDp),
            shape = RoundedCornerShape(cornerRadius),
            color = androidx.compose.ui.graphics.Color.White,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        ) {
            Image(
                bitmap = imageBitmap,
                contentDescription = "$businessName logo",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(2.dp)
                    .clip(RoundedCornerShape((cornerRadius - 2.dp).coerceAtLeast(2.dp)))
            )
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
                .clip(RoundedCornerShape(cornerRadius))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initials,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontWeight = FontWeight.Bold,
                fontSize = (sizeDp.value * 0.36f).coerceIn(10f, 22f).sp
            )
        }
    }
}

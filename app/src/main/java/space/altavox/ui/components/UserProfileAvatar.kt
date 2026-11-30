package space.altavox.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val MAX_PROFILE_PHOTO_BYTES = 786_432L
private const val PROFILE_PHOTO_CACHE_KILOBYTES = 8 * 1024
private const val MAX_PROFILE_PHOTO_DIMENSION_PX = 512
private val PROFILE_PHOTO_FILE_NAME = Regex("""avatar-[A-Za-z0-9_-]{1,80}\.(jpg|png)""")
private val profilePhotoCache = object : LruCache<String, Bitmap>(PROFILE_PHOTO_CACHE_KILOBYTES) {
    override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
}

private fun decodeProfilePhoto(bytes: ByteArray): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sampleSize = 1
    while (maxOf(bounds.outWidth / sampleSize, bounds.outHeight / sampleSize) > MAX_PROFILE_PHOTO_DIMENSION_PX) {
        sampleSize *= 2
    }
    return BitmapFactory.decodeByteArray(
        bytes,
        0,
        bytes.size,
        BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
    )
}

@Composable
fun UserProfileAvatar(
    userId: String,
    photoPath: String,
    displayName: String,
    sizeDp: Dp = 36.dp,
    contentDescription: String = "Profile photo for $displayName",
    modifier: Modifier = Modifier
) {
    val safePhotoPath = remember(userId, photoPath) {
        val prefix = "users/$userId/profile/"
        photoPath.takeIf {
            userId.isNotBlank() &&
                it.startsWith(prefix) &&
                it.removePrefix(prefix).matches(PROFILE_PHOTO_FILE_NAME)
        }.orEmpty()
    }
    val context = LocalContext.current
    var photoBitmap by remember(safePhotoPath) {
        mutableStateOf(profilePhotoCache.get(safePhotoPath)?.asImageBitmap())
    }

    LaunchedEffect(safePhotoPath) {
        if (safePhotoPath.isBlank()) return@LaunchedEffect

        profilePhotoCache.get(safePhotoPath)?.let { cachedBitmap ->
            photoBitmap = cachedBitmap.asImageBitmap()
            return@LaunchedEffect
        }

        val localBitmap = withContext(Dispatchers.IO) {
            runCatching {
                val localFile = File(context.applicationContext.filesDir, safePhotoPath)
                if (localFile.exists() && localFile.length() in 1L..MAX_PROFILE_PHOTO_BYTES) {
                    decodeProfilePhoto(localFile.readBytes())
                } else {
                    null
                }
            }.getOrNull()
        }
        if (localBitmap != null) {
            profilePhotoCache.put(safePhotoPath, localBitmap)
            photoBitmap = localBitmap.asImageBitmap()
        } else {
            photoBitmap = null
        }
    }

    val initials = displayName
        .trim()
        .split(Regex("\\s+"))
        .filter(String::isNotBlank)
        .take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }
        .ifBlank { "UP" }

    Surface(
        modifier = modifier
            .size(sizeDp)
            .clip(CircleShape)
            .semantics { this.contentDescription = contentDescription },
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    ) {
        if (photoBitmap != null) {
            Image(
                bitmap = photoBitmap!!,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape)
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initials,
                    modifier = Modifier.padding(2.dp),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontWeight = FontWeight.Bold,
                    fontSize = (sizeDp.value * 0.34f).coerceIn(10f, 24f).sp,
                    maxLines = 1
                )
            }
        }
    }
}

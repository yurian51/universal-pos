package com.example.ui.components

import android.graphics.BitmapFactory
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val MAX_PROFILE_PHOTO_BYTES = 786_432L
private val PROFILE_PHOTO_FILE_NAME = Regex("""avatar-[A-Za-z0-9_-]{1,80}\.(jpg|png)""")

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
    var photoBitmap by remember(safePhotoPath) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(safePhotoPath) {
        photoBitmap = null
        if (safePhotoPath.isBlank()) return@LaunchedEffect

        try {
            val bytes = FirebaseStorage.getInstance().reference
                .child(safePhotoPath)
                .getBytes(MAX_PROFILE_PHOTO_BYTES)
                .await()
            photoBitmap = withContext(Dispatchers.IO) {
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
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

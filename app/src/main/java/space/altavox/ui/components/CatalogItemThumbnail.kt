package space.altavox.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import space.altavox.ui.theme.LocalPosColors

/**
 * Matches [CatalogImageUtils] known thumbnail cache buckets so grid and list views
 * share the exact same decoded memory cache entries.
 */
@Composable
fun rememberCatalogThumbSizePx(): Pair<Int, Int> {
    val density = LocalDensity.current.density
    return remember(density) {
        if (density >= 2.5f) 360 to 240 else 280 to 220
    }
}

/**
 * Reusable catalog image thumbnail for both Grid cards and List rows across POS and Inventory.
 * Gracefully falls back to a clean product/service icon when no image is set or loading fails.
 */
@Composable
fun CatalogItemThumbnail(
    productId: String,
    name: String,
    imageUrl: String,
    imageUpdatedEpochMs: Long,
    isService: Boolean,
    localStagedFilePath: String = "",
    thumbWidthPx: Int = 280,
    thumbHeightPx: Int = 220,
    shape: Shape = RoundedCornerShape(10.dp),
    iconSize: Dp = 22.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val posColors = LocalPosColors.current
    val imageModel = remember(imageUrl, localStagedFilePath) {
        CatalogImageUtils.resolveCatalogImageSource(
            rawUrl = imageUrl,
            localStagedFilePath = localStagedFilePath
        )
    }
    val imageRequest = remember(context, imageModel, productId, imageUpdatedEpochMs, thumbWidthPx, thumbHeightPx) {
        CatalogImageUtils.buildCatalogImageRequest(
            context = context,
            model = imageModel,
            productId = productId,
            updatedEpochMs = imageUpdatedEpochMs,
            targetWidthPx = thumbWidthPx,
            targetHeightPx = thumbHeightPx,
            preferRgb565 = true
        )
    }
    val painter = rememberAsyncImagePainter(model = imageRequest)
    val painterState = painter.state
    val showImage = imageRequest != null && painterState !is AsyncImagePainter.State.Error

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(shape)
            .background(
                if (!showImage && isService) posColors.successContainer
                else MaterialTheme.colorScheme.surfaceVariant
            )
    ) {
        if (showImage) {
            Image(
                painter = painter,
                contentDescription = if (isService) "$name service image" else "$name product image",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = if (isService) Icons.Filled.AutoAwesome else Icons.Filled.Storefront,
                contentDescription = if (isService) "Service image unavailable" else "Product image unavailable",
                tint = if (isService) posColors.success else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

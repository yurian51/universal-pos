package space.altavox.ui.components

import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import space.altavox.R
import space.altavox.domain.model.AppBrand
import space.altavox.ui.theme.BrandDeepGreen
import space.altavox.ui.theme.BrandDeepNavy
import space.altavox.ui.theme.BrandEmerald
import space.altavox.ui.theme.BrandGold
import space.altavox.ui.theme.BrandWhite
import space.altavox.ui.theme.MontserratFamily
import space.altavox.ui.theme.PoppinsFamily

/** Visual variants of the official Universal POS emblem. */
enum class BrandMarkStyle {
    /** Full-color 3D emblem for hero splash, loading, and showcase surfaces. */
    THREE_D,

    /** Crisp flat geometric vector for headers, navigation, and lightweight UI. */
    FLAT,

    /** Single-color silhouette for tinting, notifications, watermarks, and print. */
    MONOCHROME
}

@Composable
fun UniversalPosLogoMark(
    modifier: Modifier = Modifier,
    style: BrandMarkStyle = BrandMarkStyle.FLAT,
    size: Dp = 44.dp,
    tint: Color? = null,
    contentDescription: String? = stringResource(id = R.string.universal_pos_logo_desc)
) {
    when (style) {
        BrandMarkStyle.THREE_D -> Image(
            painter = painterResource(id = R.drawable.img_universal_pos_emblem_3d),
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = modifier.size(size)
        )

        BrandMarkStyle.FLAT -> Image(
            painter = painterResource(id = R.drawable.ic_universal_pos_flat),
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = modifier.size(size)
        )

        BrandMarkStyle.MONOCHROME -> Image(
            painter = painterResource(id = R.drawable.ic_universal_pos_monochrome),
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            colorFilter = ColorFilter.tint(tint ?: LocalContentColor.current),
            modifier = modifier.size(size)
        )
    }
}

@Composable
fun UniversalPosWordmark(
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 28.sp,
    onDark: Boolean = true,
    showUnderline: Boolean = true,
    showTagline: Boolean = false,
    isSwahili: Boolean = false
) {
    val primaryTextColor = if (onDark) BrandWhite else BrandDeepNavy
    val taglineColor = if (onDark) BrandWhite.copy(alpha = 0.84f) else MaterialTheme.colorScheme.onSurfaceVariant
    val pillRadius = (fontSize.value * 0.28f).dp
    val pillHPad = (fontSize.value * 0.34f).dp
    val pillVPad = (fontSize.value * 0.08f).dp

    Column(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = AppBrand.APP_NAME
        },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = stringResource(id = R.string.universal_pos_wordmark_universal),
                fontFamily = MontserratFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = fontSize,
                letterSpacing = (-0.4).sp,
                color = primaryTextColor
            )
            Spacer(modifier = Modifier.width((fontSize.value * 0.24f).dp))
            Surface(
                color = BrandGold,
                shape = RoundedCornerShape(pillRadius)
            ) {
                Text(
                    text = stringResource(id = R.string.universal_pos_wordmark_pos),
                    fontFamily = MontserratFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = (fontSize.value * 0.84f).sp,
                    letterSpacing = 0.8.sp,
                    color = BrandDeepNavy,
                    modifier = Modifier.padding(horizontal = pillHPad, vertical = pillVPad)
                )
            }
        }
        if (showUnderline) {
            Spacer(modifier = Modifier.height(6.dp))
            Canvas(
                modifier = Modifier
                    .width((fontSize.value * 7.4f).dp)
                    .height(8.dp)
            ) {
                val path = Path().apply {
                    moveTo(0f, size.height)
                    quadraticTo(size.width / 2f, -size.height * 0.2f, size.width, size.height)
                    quadraticTo(size.width / 2f, size.height * 0.45f, 0f, size.height)
                    close()
                }
                drawPath(path = path, color = BrandEmerald)
            }
        }
        if (showTagline) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = stringResource(
                    id = if (isSwahili) R.string.universal_pos_tagline_sw else R.string.universal_pos_tagline
                ),
                fontFamily = PoppinsFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 10.sp,
                letterSpacing = 1.4.sp,
                textAlign = TextAlign.Center,
                color = taglineColor
            )
        }
    }
}

@Composable
fun UniversalPosSplashBackdrop(
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(BrandDeepGreen)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_universal_pos_splash_bg),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}

/**
 * Branded Jetpack Compose startup screen displayed only while real initialization
 * or session restoration runs. Static artwork is strictly separated from the
 * programmatic loading animation, with zero artificial delay or fake progress.
 */
@Composable
fun UniversalPosLaunchSplash(
    isSwahili: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val reduceMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
    val transition = rememberInfiniteTransition(label = "universal_pos_splash")
    val sweepRotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 2200, easing = LinearEasing)),
        label = "splash_ring_rotation"
    )

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        UniversalPosSplashBackdrop()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 400.dp)
                .safeDrawingPadding()
                .padding(horizontal = 32.dp, vertical = 24.dp)
                .testTag("launch_loading_content"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier.size(188.dp),
                contentAlignment = Alignment.Center
            ) {
                if (!reduceMotion) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = 2.5.dp.toPx()
                        val inset = stroke / 2f
                        drawArc(
                            color = BrandGold.copy(alpha = 0.35f),
                            startAngle = sweepRotation,
                            sweepAngle = 72f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = Size(size.width - stroke, size.height - stroke),
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                    }
                }
                UniversalPosLogoMark(
                    style = BrandMarkStyle.THREE_D,
                    size = 168.dp,
                    modifier = Modifier.testTag("splash_brand_logo")
                )
            }
            Spacer(modifier = Modifier.height(20.dp))
            UniversalPosWordmark(
                fontSize = 30.sp,
                onDark = true,
                showUnderline = true,
                showTagline = true,
                isSwahili = isSwahili
            )
            Spacer(modifier = Modifier.height(36.dp))
            CircularProgressIndicator(
                modifier = Modifier
                    .size(28.dp)
                    .testTag("launch_loading_indicator"),
                color = BrandEmerald,
                trackColor = BrandWhite.copy(alpha = 0.16f),
                strokeWidth = 2.8.dp
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = stringResource(
                    id = if (isSwahili) R.string.universal_pos_preparing_session_sw
                    else R.string.universal_pos_preparing_session
                ),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = BrandWhite,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(
                    id = if (isSwahili) R.string.universal_pos_checking_config_sw
                    else R.string.universal_pos_checking_config
                ),
                style = MaterialTheme.typography.bodySmall,
                color = BrandWhite.copy(alpha = 0.72f),
                textAlign = TextAlign.Center
            )
        }
    }
}

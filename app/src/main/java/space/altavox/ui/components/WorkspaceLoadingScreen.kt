package space.altavox.ui.components

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import space.altavox.ui.theme.BrandDeepGreen
import space.altavox.ui.theme.BrandEmerald
import space.altavox.ui.theme.BrandGold
import space.altavox.ui.theme.LocalPosColors
import kotlin.math.cos
import kotlin.math.sin

private enum class LoadingStepState { COMPLETE, ACTIVE, WAITING }

private data class LoadingStep(val label: String, val state: LoadingStepState)

@Composable
fun WorkspaceLoadingScreen(
    isSwahili: Boolean,
    isSavingSetup: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val reduceMotion = remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val title = when {
        isSwahili && isSavingSetup -> "Tunatunza mipangilio yako"
        isSwahili -> "Tunaandaa biashara yako"
        isSavingSetup -> "Saving your business setup"
        else -> "Preparing your workspace"
    }
    val description = when {
        isSwahili && isSavingSetup -> "Tunathibitisha taarifa na kusawazisha mipangilio salama."
        isSwahili -> "Tunakagua akaunti na kupakia taarifa za biashara yako."
        isSavingSetup -> "Validating details and syncing your business settings securely."
        else -> "Checking your account and loading your business details."
    }
    val stepLabels = listOf(
        if (isSwahili) "Akaunti yako" else "Your account",
        if (isSwahili) "Wasifu wa biashara" else "Business profile",
        if (isSwahili) "Mipangilio ya msingi" else "Essential settings"
    )
    val activeIndex = if (isSavingSetup) 1 else 0
    val steps = stepLabels.mapIndexed { index, label ->
        LoadingStep(
            label = label,
            state = when {
                index < activeIndex -> LoadingStepState.COMPLETE
                index == activeIndex -> LoadingStepState.ACTIVE
                else -> LoadingStepState.WAITING
            }
        )
    }

    val transition = rememberInfiniteTransition(label = "workspace_loading")
    val orbit by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 1800, easing = LinearEasing)),
        label = "workspace_loading_orbit"
    )
    val activePulse by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "workspace_loading_active"
    )
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            reveal.snapTo(1f)
        } else {
            reveal.animateTo(1f, tween(durationMillis = 480, easing = FastOutSlowInEasing))
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .safeDrawingPadding()
            .padding(24.dp)
            .testTag(if (isSavingSetup) "setup_syncing_screen" else "workspace_loading_screen"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .graphicsLayer {
                    alpha = reveal.value
                    translationY = (1f - reveal.value) * 12.dp.toPx()
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            LoadingBrandMark(rotation = if (reduceMotion) 0f else orbit)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "UNIVERSAL POS · WORKSPACE",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    color = colors.primary
                )
                Text(
                    text = title,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
            LoadingProgressSegments(
                steps = steps,
                activeAlpha = if (reduceMotion) 1f else activePulse
            )
            LoadingStepList(steps = steps, isSwahili = isSwahili)
        }
    }
}

@Composable
private fun LoadingBrandMark(rotation: Float) {
    val colors = MaterialTheme.colorScheme
    Box(modifier = Modifier.size(120.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 4.dp.toPx()
            val radius = (size.minDimension - strokeWidth) / 2f
            val arcSweep = 96f
            val dotAngle = Math.toRadians((rotation + arcSweep).toDouble())
            drawCircle(
                color = colors.primary.copy(alpha = 0.14f),
                radius = radius,
                style = Stroke(width = strokeWidth)
            )
            drawArc(
                color = BrandEmerald,
                startAngle = rotation,
                sweepAngle = arcSweep,
                useCenter = false,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = Size(radius * 2f, radius * 2f),
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            drawCircle(
                color = BrandGold,
                radius = 5.dp.toPx(),
                center = Offset(
                    x = center.x + (cos(dotAngle) * radius).toFloat(),
                    y = center.y + (sin(dotAngle) * radius).toFloat()
                )
            )
        }
        Surface(
            modifier = Modifier.size(84.dp),
            shape = CircleShape,
            color = BrandDeepGreen,
            shadowElevation = 4.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                UniversalPosLogoMark(
                    style = BrandMarkStyle.THREE_D,
                    size = 82.dp,
                    modifier = Modifier.testTag("workspace_loading_brand_logo")
                )
            }
        }
    }
}

@Composable
private fun LoadingProgressSegments(steps: List<LoadingStep>, activeAlpha: Float) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        steps.forEach { step ->
            val segmentColor = when (step.state) {
                LoadingStepState.COMPLETE -> colors.primary
                LoadingStepState.ACTIVE -> colors.primary.copy(alpha = activeAlpha)
                LoadingStepState.WAITING -> colors.outline
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(segmentColor)
            )
        }
    }
}

@Composable
private fun LoadingStepList(steps: List<LoadingStep>, isSwahili: Boolean) {
    val colors = MaterialTheme.colorScheme
    val posColors = LocalPosColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        steps.forEachIndexed { index, step ->
            if (index > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(colors.outline)
                )
            }
            val (stateLabel, stateColor) = when (step.state) {
                LoadingStepState.COMPLETE -> (if (isSwahili) "Imekamilika" else "Complete") to posColors.success
                LoadingStepState.ACTIVE -> (if (isSwahili) "Inaendelea" else "In progress") to colors.primary
                LoadingStepState.WAITING -> (if (isSwahili) "Inasubiri" else "Waiting") to colors.onSurfaceVariant
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = step.label,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (step.state == LoadingStepState.WAITING) colors.onSurfaceVariant else colors.onSurface
                )
                Text(
                    text = stateLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = stateColor
                )
            }
        }
    }
}

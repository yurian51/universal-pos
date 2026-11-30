package space.altavox.ui.auth

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun AuthProgressIndicator(
    modifier: Modifier = Modifier,
    tint: Color,
    contentDescription: String
) {
    val transition = rememberInfiniteTransition(label = "auth-identity-scan")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_100, easing = LinearEasing)
        ),
        label = "auth-identity-orbit"
    )

    Box(
        modifier = modifier.semantics {
            this.contentDescription = contentDescription
            progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
        },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val diameter = size.minDimension
            val strokeWidth = diameter * 0.105f
            val ringDiameter = diameter * 0.76f
            val ringTopLeft = Offset(
                (size.width - ringDiameter) / 2f,
                (size.height - ringDiameter) / 2f
            )
            drawCircle(
                color = tint.copy(alpha = 0.24f),
                radius = ringDiameter / 2f,
                style = Stroke(width = strokeWidth)
            )
            drawArc(
                color = tint,
                startAngle = rotation,
                sweepAngle = 104f,
                useCenter = false,
                topLeft = ringTopLeft,
                size = Size(ringDiameter, ringDiameter),
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            val dotAngle = (rotation + 104f) * PI / 180f
            val radius = ringDiameter / 2f
            drawCircle(
                color = tint,
                radius = strokeWidth * 0.82f,
                center = Offset(
                    x = size.width / 2f + cos(dotAngle).toFloat() * radius,
                    y = size.height / 2f + sin(dotAngle).toFloat() * radius
                )
            )
            drawCircle(
                color = tint,
                radius = strokeWidth * 0.62f,
                center = Offset(size.width / 2f, size.height / 2f)
            )
        }
    }
}

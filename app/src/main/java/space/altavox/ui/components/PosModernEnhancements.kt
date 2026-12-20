package space.altavox.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.altavox.ui.theme.LocalPosColors

data class SegmentedOption(
    val label: String,
    val testTag: String,
    val icon: ImageVector? = null
)

/**
 * Compact Material 3 pill segmented toggle with smooth color transitions,
 * subtle haptic tap feedback, and full 48dp minimum touch targets.
 */
@Composable
fun AnimatedSegmentedToggle(
    options: List<SegmentedOption>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val posColors = LocalPosColors.current
    val haptic = LocalHapticFeedback.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, posColors.border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            options.forEachIndexed { index, option ->
                val selected = index == selectedIndex
                val bg by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    animationSpec = tween(durationMillis = 180),
                    label = "seg_bg_$index"
                )
                val fg by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(durationMillis = 180),
                    label = "seg_fg_$index"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(bg)
                        .selectable(
                            selected = selected,
                            role = Role.Tab,
                            onClick = {
                                if (!selected) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelect(index)
                                }
                            }
                        )
                        .testTag(option.testTag)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (option.icon != null) {
                            Icon(
                                imageVector = option.icon,
                                contentDescription = null,
                                tint = fg,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                            color = fg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Accessible privacy toggle for hiding/showing monetary KPIs on customer-facing counters.
 */
@Composable
fun PrivacyBalanceToggleButton(
    hidden: Boolean,
    isSw: Boolean,
    onToggle: () -> Unit,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    tag: String = "dashboard_privacy_toggle_button"
) {
    val haptic = LocalHapticFeedback.current
    IconButton(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onToggle()
        },
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag(tag),
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = containerColor,
            contentColor = contentColor
        )
    ) {
        Icon(
            imageVector = if (hidden) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
            contentDescription = when {
                hidden && isSw -> "Onyesha kiasi cha fedha"
                hidden -> "Show financial amounts"
                isSw -> "Ficha kiasi cha fedha"
                else -> "Hide financial amounts"
            },
            modifier = Modifier.size(20.dp)
        )
    }
}

/**
 * Reusable 48dp accessible clear ('X') button for search fields.
 */
@Composable
fun ClearSearchIconButton(
    query: String,
    isSw: Boolean,
    onClear: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    if (query.isEmpty()) return
    val haptic = LocalHapticFeedback.current
    IconButton(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClear()
        },
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag(tag)
    ) {
        Icon(
            imageVector = Icons.Filled.Close,
            contentDescription = if (isSw) "Futa utafutaji" else "Clear search",
            modifier = Modifier.size(18.dp)
        )
    }
}

/**
 * Returns a [State] holding a draw-layer scale factor that plays a smooth, restrained
 * directional pulse whenever checkout items are added or removed:
 * - Scales briefly up to [increasePeak] when the total or item count increases.
 * - Scales briefly down to [decreaseDip] when the total or item count decreases.
 * - Springs smoothly back to `1f` without animating on initial composition.
 *
 * Read [State.value] strictly inside `Modifier.graphicsLayer { ... }` so animation
 * ticks never trigger recomposition or text re-layout.
 */
@Composable
fun rememberCheckoutTotalScaleState(
    totalMinor: Long,
    itemCount: Int = 0,
    unitsKey: String = "",
    increasePeak: Float = 1.10f,
    decreaseDip: Float = 0.92f
): State<Float> {
    val scale = remember { Animatable(1f) }
    var previousTotal by remember { mutableLongStateOf(totalMinor) }
    var previousCount by remember { mutableIntStateOf(itemCount) }
    var previousUnits by remember { mutableStateOf(unitsKey) }

    LaunchedEffect(totalMinor, itemCount, unitsKey) {
        val totalChanged = totalMinor != previousTotal
        val countChanged = itemCount != previousCount
        val unitsChanged = unitsKey != previousUnits
        if (!totalChanged && !countChanged && !unitsChanged) return@LaunchedEffect

        val increased = when {
            totalChanged -> totalMinor > previousTotal
            countChanged -> itemCount > previousCount
            else -> {
                val curr = unitsKey.toBigDecimalOrNull()
                val prev = previousUnits.toBigDecimalOrNull()
                if (curr != null && prev != null) curr >= prev else true
            }
        }
        previousTotal = totalMinor
        previousCount = itemCount
        previousUnits = unitsKey

        scale.animateTo(
            targetValue = if (increased) increasePeak else decreaseDip,
            animationSpec = tween(durationMillis = 80, easing = FastOutSlowInEasing)
        )
        scale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium
            )
        )
    }

    return scale.asState()
}

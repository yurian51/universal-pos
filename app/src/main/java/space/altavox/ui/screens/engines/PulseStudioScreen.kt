package space.altavox.ui.screens.engines

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import space.altavox.data.security.PosLocalPreferences
import space.altavox.data.security.PosPreferencesStore
import space.altavox.domain.engines.BusinessPulseEngine
import space.altavox.domain.engines.PulseHeatmapCell
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.ui.PosUiState
import space.altavox.ui.components.PosPageHeader
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors
import kotlin.math.roundToInt

@Composable
fun RadialGoalArcGauge(
    progress: Float,
    title: String,
    currentFormatted: String,
    goalFormatted: String,
    accentStart: Color,
    accentEnd: Color,
    modifier: Modifier = Modifier
) {
    val posColors = LocalPosColors.current
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 220f),
        label = "goal_arc_progress"
    )
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val pct = (progress * 100f).roundToInt().coerceAtLeast(0)

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, posColors.border),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier.size(118.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeW = 12.dp.toPx()
                    val pad = strokeW / 2f
                    val arcSize = Size(size.width - strokeW, size.height - strokeW)
                    drawArc(
                        color = trackColor,
                        startAngle = 140f,
                        sweepAngle = 260f,
                        useCenter = false,
                        topLeft = Offset(pad, pad),
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                    if (animatedProgress > 0f) {
                        drawArc(
                            brush = Brush.sweepGradient(listOf(accentStart, accentEnd, accentStart)),
                            startAngle = 140f,
                            sweepAngle = 260f * animatedProgress,
                            useCenter = false,
                            topLeft = Offset(pad, pad),
                            size = arcSize,
                            style = Stroke(width = strokeW, cap = StrokeCap.Round)
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "$pct%",
                        style = MaterialTheme.typography.titleLarge,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.ExtraBold,
                        color = accentStart
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.mutedText
                    )
                }
            }
            Text(
                text = currentFormatted,
                style = MaterialTheme.typography.labelLarge,
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "/ $goalFormatted",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = JetBrainsMonoFamily,
                color = posColors.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PulseStudioScreen(
    state: PosUiState,
    prefs: PosLocalPreferences = PosLocalPreferences(),
    prefsStore: PosPreferencesStore? = null,
    onNavigateToPos: () -> Unit = {}
) {
    val posColors = LocalPosColors.current
    val isSw = state.language == "sw"
    val currency = state.activeBusiness?.currency ?: "TZS"
    val tz = state.activeBusiness?.timezone ?: "Africa/Dar_es_Salaam"
    val scope = rememberCoroutineScope()

    val pulse = remember(
        state.sales,
        state.expenses,
        state.products,
        state.dashboard.todaySalesMinor,
        state.dashboard.monthSalesMinor,
        prefs.dailyRevenueGoalMinor,
        prefs.monthlyRevenueGoalMinor,
        tz
    ) {
        BusinessPulseEngine.compute(
            sales = state.sales,
            expenses = state.expenses,
            products = state.products,
            todaySalesMinor = state.dashboard.todaySalesMinor,
            monthSalesMinor = state.dashboard.monthSalesMinor,
            dailyGoalOverrideMinor = prefs.dailyRevenueGoalMinor,
            monthlyGoalOverrideMinor = prefs.monthlyRevenueGoalMinor,
            timezoneId = tz
        )
    }

    var showEditGoalsDialog by remember { mutableStateOf(false) }
    var selectedCell by remember(pulse.peakCell) { mutableStateOf<PulseHeatmapCell?>(pulse.peakCell) }

    val dayLabels = if (isSw) listOf("Jtt", "Jnn", "Jtn", "Alh", "Ijm", "Jms", "Jpl")
    else listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    val slotLabels = if (isSw) listOf("Asubuhi", "Mchana", "Alasiri", "Jioni")
    else listOf("Morning", "Midday", "Afternoon", "Evening")
    val slotHours = listOf("06–11", "11–15", "15–19", "19–06")

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("pulse_studio_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            PosPageHeader(
                title = if (isSw) "Studio ya Mdundo wa Biashara" else "Business Pulse Studio",
                subtitle = if (isSw) {
                    "Malengo ya mauzo, ramani ya saa za kazi, na kiwango cha faida"
                } else {
                    "Live revenue goals, weekly sales rhythm heatmap & margin velocity"
                },
                actions = {
                    OutlinedButton(
                        onClick = { showEditGoalsDialog = true },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("pulse_edit_goals_button")
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isSw) "Malengo" else "Set Goals")
                    }
                }
            )
        }

        // 1. Radial Goal Arc Gauges
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                RadialGoalArcGauge(
                    progress = pulse.dailyProgress,
                    title = if (isSw) "Lengo la Leo" else "Daily Goal",
                    currentFormatted = MoneyFormatter.format(pulse.todaySalesMinor, currency),
                    goalFormatted = MoneyFormatter.format(pulse.dailyGoalMinor, currency),
                    accentStart = MaterialTheme.colorScheme.primary,
                    accentEnd = posColors.success,
                    modifier = Modifier.weight(1f).testTag("pulse_daily_gauge")
                )
                RadialGoalArcGauge(
                    progress = pulse.monthlyProgress,
                    title = if (isSw) "Lengo la Mwezi" else "Monthly Goal",
                    currentFormatted = MoneyFormatter.format(pulse.monthSalesMinor, currency),
                    goalFormatted = MoneyFormatter.format(pulse.monthlyGoalMinor, currency),
                    accentStart = posColors.accentBlue,
                    accentEnd = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f).testTag("pulse_monthly_gauge")
                )
            }
        }

        // Goal Pace Callout Banner
        item {
            val hitDaily = pulse.remainingDailyMinor <= 0L
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (hitDaily) posColors.successContainer else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                border = BorderStroke(
                    1.dp,
                    if (hitDaily) posColors.success.copy(alpha = 0.3f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (hitDaily) posColors.success.copy(alpha = 0.16f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (hitDaily) Icons.Filled.LocalFireDepartment else Icons.Filled.Flag,
                                contentDescription = null,
                                tint = if (hitDaily) posColors.success else MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (hitDaily) {
                                if (isSw) "Lengo la leo limefikiwa!" else "Today's target achieved!"
                            } else {
                                if (isSw) {
                                    "Bado ${MoneyFormatter.format(pulse.remainingDailyMinor, currency)} kufikia lengo la leo"
                                } else {
                                    "${MoneyFormatter.format(pulse.remainingDailyMinor, currency)} remaining to hit today's goal"
                                }
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isSw) {
                                "Baki ya lengo la mwezi: ${MoneyFormatter.format(pulse.remainingMonthlyMinor, currency)}"
                            } else {
                                "Monthly remaining: ${MoneyFormatter.format(pulse.remainingMonthlyMinor, currency)}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily,
                            color = posColors.mutedText
                        )
                    }
                    TextButton(onClick = onNavigateToPos) {
                        Text(if (isSw) "Uza" else "POS")
                    }
                }
            }
        }

        // 2. Interactive 7x4 Weekly Sales Rhythm Heatmap
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, posColors.border),
                modifier = Modifier.fillMaxWidth().testTag("pulse_heatmap_card")
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = if (isSw) "Ramani ya Kasi ya Wiki (7×4)" else "Weekly Sales Rhythm Heatmap",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isSw) "Gusa kisanduku kuona mauzo ya siku na zamu" else "Tap any window to inspect day × shift revenue",
                                style = MaterialTheme.typography.bodySmall,
                                color = posColors.mutedText
                            )
                        }
                        Icon(Icons.Filled.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }

                    // Column headers (Days)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Spacer(Modifier.width(56.dp))
                        dayLabels.forEach { day ->
                            Text(
                                text = day,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = posColors.mutedText,
                                modifier = Modifier.weight(1f),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }

                    // 4 shift rows x 7 days
                    for (slotIdx in 0 until 4) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.width(56.dp)) {
                                Text(
                                    text = slotLabels[slotIdx],
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = slotHours[slotIdx],
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.mutedText,
                                    maxLines = 1
                                )
                            }
                            for (dayIdx in 0 until 7) {
                                val cell = pulse.heatmapCells.firstOrNull { it.dayIndex == dayIdx && it.slotIndex == slotIdx }
                                val intensity = cell?.intensity ?: 0f
                                val isSelected = selectedCell?.dayIndex == dayIdx && selectedCell?.slotIndex == slotIdx
                                val cellBg = when {
                                    intensity <= 0f -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                    intensity < 0.3f -> posColors.success.copy(alpha = 0.22f)
                                    intensity < 0.65f -> posColors.success.copy(alpha = 0.52f)
                                    else -> posColors.success.copy(alpha = 0.88f)
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(cellBg)
                                        .then(
                                            if (isSelected) {
                                                Modifier.background(Color.Transparent)
                                            } else Modifier
                                        )
                                        .clickable { if (cell != null) selectedCell = cell }
                                        .testTag("pulse_cell_${dayIdx}_$slotIdx"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Surface(
                                            modifier = Modifier.fillMaxSize(),
                                            shape = RoundedCornerShape(8.dp),
                                            color = Color.Transparent,
                                            border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                                        ) {}
                                    }
                                    if ((cell?.txCount ?: 0) > 0) {
                                        Text(
                                            text = "${cell?.txCount}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = JetBrainsMonoFamily,
                                            fontWeight = FontWeight.Bold,
                                            color = if (intensity >= 0.65f) Color.White else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = selectedCell != null, enter = fadeIn(tween(180))) {
                        selectedCell?.let { sc ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                modifier = Modifier.fillMaxWidth().testTag("pulse_selected_cell_detail")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${dayLabels[sc.dayIndex]} · ${slotLabels[sc.slotIndex]} (${slotHours[sc.slotIndex]})",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${MoneyFormatter.format(sc.revenueMinor, currency)} · ${sc.txCount} orders",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = JetBrainsMonoFamily,
                                        color = posColors.accentBlue
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Monthly Break-Even Velocity Card
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, posColors.border),
                modifier = Modifier.fillMaxWidth().testTag("pulse_breakeven_card")
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = if (isSw) "Kasi ya Break-Even (Mwezi Huu)" else "Monthly Break-Even Velocity",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (pulse.isBreakEvenReached) {
                                    if (isSw) "Faida ghafi imeshafunika matumizi ya mwezi" else "Gross profit has covered month-to-date expenses"
                                } else {
                                    if (isSw) "Inafuatilia faida ghafi dhidi ya matumizi" else "Gross profit vs operating expenses this month"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = posColors.mutedText
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (pulse.isBreakEvenReached) posColors.successContainer else posColors.warningContainer
                        ) {
                            Text(
                                text = "${(pulse.breakEvenRatio * 100f).roundToInt()}%",
                                style = MaterialTheme.typography.labelLarge,
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                color = if (pulse.isBreakEvenReached) posColors.success else posColors.warning,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    LinearProgressIndicator(
                        progress = { pulse.breakEvenRatio.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                        color = if (pulse.isBreakEvenReached) posColors.success else MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text(if (isSw) "Faida Ghafi" else "Gross Profit", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                            Text(MoneyFormatter.format(pulse.monthGrossProfitMinor, currency), style = MaterialTheme.typography.labelLarge, fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, color = posColors.success)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(if (isSw) "Matumizi ya Mwezi" else "Month Expenses", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                            Text(MoneyFormatter.format(pulse.monthExpensesMinor, currency), style = MaterialTheme.typography.labelLarge, fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, color = posColors.warning)
                        }
                    }
                }
            }
        }

        // 4. SKU Unit Margin Champions & Low-Margin Alerts
        if (pulse.topMarginProducts.isNotEmpty() || pulse.lowMarginProducts.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, posColors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.AutoMirrored.Filled.TrendingUp, contentDescription = null, tint = posColors.success)
                            Text(
                                text = if (isSw) "Afya ya Faida kwa Bidhaa" else "SKU Margin Champions & Alerts",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        pulse.topMarginProducts.forEach { item ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(item.product.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Surface(shape = RoundedCornerShape(6.dp), color = posColors.successContainer) {
                                    Text(
                                        text = "+${item.marginPct.roundToInt()}% (${MoneyFormatter.format(item.marginMinor, currency)})",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = posColors.success,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                        pulse.lowMarginProducts.forEach { item ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(item.product.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Surface(shape = RoundedCornerShape(6.dp), color = posColors.dangerContainer) {
                                    Text(
                                        text = "${item.marginPct.roundToInt()}% margin",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = posColors.danger,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditGoalsDialog) {
        var dailyInput by remember {
            mutableStateOf(MoneyFormatter.minorToPlainInput(pulse.dailyGoalMinor, currency))
        }
        var monthlyInput by remember {
            mutableStateOf(MoneyFormatter.minorToPlainInput(pulse.monthlyGoalMinor, currency))
        }
        AlertDialog(
            onDismissRequest = { showEditGoalsDialog = false },
            title = { Text(if (isSw) "Weka Malengo ya Mauzo" else "Set Sales Targets", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = dailyInput,
                        onValueChange = { dailyInput = it },
                        label = { Text(if (isSw) "Lengo la Kila Siku ($currency)" else "Daily Revenue Target ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("pulse_daily_goal_input")
                    )
                    OutlinedTextField(
                        value = monthlyInput,
                        onValueChange = { monthlyInput = it },
                        label = { Text(if (isSw) "Lengo la Mwezi ($currency)" else "Monthly Revenue Target ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("pulse_monthly_goal_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val dMinor = MoneyFormatter.parseInputToMinor(dailyInput, currency)
                        val mMinor = MoneyFormatter.parseInputToMinor(monthlyInput, currency)
                        scope.launch {
                            prefsStore?.setRevenueGoals(dMinor, mMinor)
                        }
                        showEditGoalsDialog = false
                    },
                    modifier = Modifier.testTag("pulse_save_goals_button")
                ) {
                    Text(if (isSw) "Hifadhi" else "Save Targets")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditGoalsDialog = false }) {
                    Text(if (isSw) "Ghairi" else "Cancel")
                }
            }
        )
    }
}

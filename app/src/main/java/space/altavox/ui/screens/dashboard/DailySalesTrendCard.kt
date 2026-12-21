package space.altavox.ui.screens.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.roundToInt
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.ui.DailyChartPoint
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

private enum class TrendMetricMode(val labelEn: String, val labelSw: String) {
    REVENUE("Revenue", "Mapato"),
    PROFIT("Gross Profit", "Faida Ghafi"),
    ORDERS("Orders", "Oda")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DailySalesTrend30DayCard(
    thirtyDayPoints: List<DailyChartPoint>,
    sevenDayPoints: List<DailyChartPoint>,
    currency: String,
    isSw: Boolean
) {
    val posColors = LocalPosColors.current
    var windowDays by remember { mutableIntStateOf(30) }
    var metricMode by remember { mutableStateOf(TrendMetricMode.REVENUE) }
    val activePoints = remember(windowDays, thirtyDayPoints, sevenDayPoints) {
        if (windowDays == 7 && sevenDayPoints.isNotEmpty()) sevenDayPoints else thirtyDayPoints
    }
    var selectedIdx by remember(activePoints.size, windowDays) {
        mutableStateOf(activePoints.lastIndex.takeIf { it >= 0 })
    }

    val valueFor: (DailyChartPoint) -> Long = { pt ->
        when (metricMode) {
            TrendMetricMode.REVENUE -> pt.salesMinor
            TrendMetricMode.PROFIT -> pt.profitMinor.coerceAtLeast(0L)
            TrendMetricMode.ORDERS -> pt.txCount.toLong()
        }
    }

    val totalVal = remember(activePoints, metricMode) { activePoints.sumOf(valueFor) }
    val avgVal = remember(totalVal, activePoints.size) {
        if (activePoints.isEmpty()) 0L else totalVal / activePoints.size
    }
    val peakPoint = remember(activePoints, metricMode) { activePoints.maxByOrNull(valueFor) }
    val growthPct = remember(activePoints, metricMode) {
        if (activePoints.size < 4) null else {
            val mid = activePoints.size / 2
            val firstHalf = activePoints.take(mid).sumOf(valueFor)
            val secondHalf = activePoints.drop(mid).sumOf(valueFor)
            if (firstHalf <= 0L) {
                if (secondHalf > 0L) 100.0 else 0.0
            } else {
                ((secondHalf - firstHalf).toDouble() / firstHalf.toDouble()) * 100.0
            }
        }
    }

    fun formatMetric(v: Long): String = when (metricMode) {
        TrendMetricMode.ORDERS -> "$v"
        TrendMetricMode.REVENUE, TrendMetricMode.PROFIT -> MoneyFormatter.format(v, currency)
    }

    val primaryColor = when (metricMode) {
        TrendMetricMode.REVENUE -> MaterialTheme.colorScheme.primary
        TrendMetricMode.PROFIT -> posColors.success
        TrendMetricMode.ORDERS -> posColors.accentBlue
    }
    val avgLineColor = MaterialTheme.colorScheme.tertiary
    val gridColor = posColors.border

    Card(
        modifier = Modifier.fillMaxWidth().testTag("dashboard_30d_trend_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, posColors.border)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionHeading(
                    title = if (isSw) "Mwenendo wa Mauzo (${windowDays}d)" else "Daily Sales Trend (${windowDays}d)",
                    subtitle = if (isSw) "Mapato ya kila siku na wastani wa siku 7" else "Daily revenue pattern & 7-day moving average"
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = windowDays == 30,
                        onClick = { windowDays = 30 },
                        label = { Text("30D") },
                        modifier = Modifier.testTag("trend_window_30d")
                    )
                    FilterChip(
                        selected = windowDays == 7,
                        onClick = { windowDays = 7 },
                        label = { Text("7D") },
                        modifier = Modifier.testTag("trend_window_7d")
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TrendMetricMode.entries.forEach { mode ->
                    FilterChip(
                        selected = metricMode == mode,
                        onClick = { metricMode = mode },
                        label = { Text(if (isSw) mode.labelSw else mode.labelEn) },
                        modifier = Modifier.testTag("trend_metric_${mode.name.lowercase()}")
                    )
                }
            }

            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val cols = if (maxWidth >= 560.dp) 4 else 2
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    maxItemsInEachRow = cols
                ) {
                    TrendMiniKpi(
                        label = "${windowDays}d Total",
                        value = formatMetric(totalVal),
                        modifier = Modifier.weight(1f)
                    )
                    TrendMiniKpi(
                        label = "Daily Avg",
                        value = formatMetric(avgVal),
                        modifier = Modifier.weight(1f)
                    )
                    TrendMiniKpi(
                        label = "Peak (${peakPoint?.label ?: "-"})",
                        value = formatMetric(peakPoint?.let(valueFor) ?: 0L),
                        modifier = Modifier.weight(1f)
                    )
                    val growthText = when {
                        growthPct == null -> "—"
                        growthPct >= 0 -> "+${growthPct.roundToInt()}%"
                        else -> "${growthPct.roundToInt()}%"
                    }
                    TrendMiniKpi(
                        label = if (windowDays == 30) "15d Momentum" else "Mid-Week Trend",
                        value = growthText,
                        valueColor = if ((growthPct ?: 0.0) >= 0.0) posColors.success else posColors.danger,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (activePoints.isEmpty()) {
                Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                    Text(
                        if (isSw) "Hakuna data ya mauzo bado" else "No recorded sales activity for this window",
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                }
            } else {
                val selectedPoint = selectedIdx?.let { activePoints.getOrNull(it) } ?: activePoints.lastOrNull()
                selectedPoint?.let { sp ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth().testTag("dashboard_30d_selected_day_banner")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = sp.fullDateLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${MoneyFormatter.format(sp.salesMinor, currency)} • Profit ${MoneyFormatter.format(sp.profitMinor, currency)} • ${sp.txCount} orders",
                                style = MaterialTheme.typography.labelSmall,
                                color = posColors.accentBlue,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                val values = activePoints.map(valueFor)
                val movingAvg = remember(values) {
                    values.indices.map { i ->
                        val start = (i - 6).coerceAtLeast(0)
                        val slice = values.subList(start, i + 1)
                        slice.average().toFloat()
                    }
                }
                val maxVal = max(1L, values.maxOrNull() ?: 1L).toFloat()

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp)
                        .testTag("dashboard_30d_canvas")
                        .pointerInput(activePoints.size) {
                            detectTapGestures { offset ->
                                if (activePoints.isNotEmpty() && size.width > 0) {
                                    val idx = ((offset.x / size.width.toFloat()) * activePoints.size)
                                        .toInt()
                                        .coerceIn(0, activePoints.lastIndex)
                                    selectedIdx = idx
                                }
                            }
                        }
                        .pointerInput(activePoints.size) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                if (activePoints.isNotEmpty() && size.width > 0) {
                                    val idx = ((change.position.x / size.width.toFloat()) * activePoints.size)
                                        .toInt()
                                        .coerceIn(0, activePoints.lastIndex)
                                    selectedIdx = idx
                                }
                            }
                        }
                ) {
                    val topPad = 14f
                    val bottomPad = 8f
                    val plotH = (size.height - topPad - bottomPad).coerceAtLeast(24f)
                    val baseY = size.height - bottomPad
                    val groupW = size.width / activePoints.size.toFloat()
                    val barW = (groupW * 0.56f).coerceIn(3f, 22f)

                    val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    listOf(0.25f, 0.5f, 0.75f, 1.0f).forEach { frac ->
                        val y = baseY - plotH * frac
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1f,
                            pathEffect = dash
                        )
                    }

                    values.forEachIndexed { idx, v ->
                        val centerX = idx * groupW + groupW / 2f
                        val barH = ((v.toFloat() / maxVal) * plotH).coerceAtLeast(if (v > 0) 4f else 2f)
                        val isSelected = idx == selectedIdx
                        drawRoundRect(
                            color = if (isSelected) primaryColor else primaryColor.copy(alpha = 0.42f),
                            topLeft = Offset(centerX - barW / 2f, baseY - barH),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(4f, 4f)
                        )
                    }

                    if (movingAvg.size >= 2) {
                        val linePath = Path()
                        val areaPath = Path()
                        val pts = movingAvg.mapIndexed { idx, avg ->
                            val x = idx * groupW + groupW / 2f
                            val y = baseY - (avg / maxVal) * plotH
                            Offset(x, y)
                        }
                        linePath.moveTo(pts.first().x, pts.first().y)
                        areaPath.moveTo(pts.first().x, baseY)
                        areaPath.lineTo(pts.first().x, pts.first().y)

                        for (i in 0 until pts.lastIndex) {
                            val p0 = pts[i]
                            val p1 = pts[i + 1]
                            val midX = (p0.x + p1.x) / 2f
                            linePath.cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                            areaPath.cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                        }
                        areaPath.lineTo(pts.last().x, baseY)
                        areaPath.close()

                        drawPath(
                            path = areaPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(avgLineColor.copy(alpha = 0.22f), Color.Transparent),
                                startY = topPad,
                                endY = baseY
                            )
                        )
                        drawPath(
                            path = linePath,
                            color = avgLineColor,
                            style = Stroke(width = 3.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }
                }

                val labelIndices = remember(activePoints.size) {
                    if (activePoints.size <= 7) {
                        activePoints.indices.toList()
                    } else {
                        val step = (activePoints.size - 1) / 3f
                        (0..3).map { (it * step).roundToInt().coerceIn(0, activePoints.lastIndex) }.distinct()
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    labelIndices.forEach { idx ->
                        Text(
                            text = activePoints[idx].label,
                            style = MaterialTheme.typography.labelSmall,
                            color = posColors.mutedText,
                            maxLines = 1
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    LegendDot(primaryColor.copy(alpha = 0.75f), "Daily ${if (isSw) metricMode.labelSw else metricMode.labelEn}")
                    LegendDot(avgLineColor, "7d Moving Avg")
                }
            }
        }
    }
}

@Composable
private fun TrendMiniKpi(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    val posColors = LocalPosColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
        border = BorderStroke(1.dp, posColors.border.copy(alpha = 0.65f))
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, style = MaterialTheme.typography.labelLarge, fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, color = valueColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

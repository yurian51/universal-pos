package space.altavox.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.ui.DashboardMetrics
import space.altavox.ui.theme.LocalPosColors
import kotlin.math.roundToInt

private fun formatHour(hour: Int): String = "%02d:00".format(hour)

@Composable
private fun InsightCardShell(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val posColors = LocalPosColors.current
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, posColors.border)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
            }
            content()
        }
    }
}

@Composable
fun WhatsNewCard(isSw: Boolean, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val posColors = LocalPosColors.current
    val features = if (isSw) {
        listOf(
            "Mauzo ya leo dhidi ya jana na wastani wa kikapu",
            "Saa za kilele za mauzo na mchanganyiko wa malipo",
            "Wateja bora wa mwezi na madeni yaliyochelewa",
            "Wiki hii dhidi ya wiki iliyopita",
            "Bidhaa zisizouzika na mtaji uliokwama",
            "Mapendekezo ya kiotomatiki kutoka kwa data yako"
        )
    } else {
        listOf(
            "Today vs yesterday sales and average basket",
            "Peak sales hours and payment method mix",
            "Top customers of the month and overdue credit",
            "This week vs last week sales comparison",
            "Slow-moving stock and tied-up capital",
            "Smart, automatic recommendations from your data"
        )
    }
    Surface(
        modifier = modifier.fillMaxWidth().testTag("dashboard_whats_new_card"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                Column(Modifier.weight(1f)) {
                    Text(
                        if (isSw) "Mpya katika v1.1.0" else "New in v1.1.0",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        if (isSw) "Dashibodi imeboreshwa kwa maarifa zaidi" else "Your dashboard now delivers deeper insight",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("dashboard_whats_new_dismiss")) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = if (isSw) "Funga" else "Dismiss",
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
            features.forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                    Box(
                        Modifier
                            .padding(top = 7.dp)
                            .size(6.dp)
                            .background(posColors.success, RoundedCornerShape(50))
                    )
                    Text(
                        line,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }
    }
}

@Composable
fun TodayVsYesterdayCard(metrics: DashboardMetrics, currency: String, isSw: Boolean, modifier: Modifier = Modifier) {
    val posColors = LocalPosColors.current
    val today = metrics.todaySalesMinor
    val yesterday = metrics.yesterdaySalesMinor
    val deltaPct: Double? = when {
        yesterday > 0L -> (today - yesterday).toDouble() / yesterday.toDouble() * 100.0
        today > 0L -> null
        else -> 0.0
    }
    val isUp = (deltaPct ?: 100.0) >= 0.0
    val maxValue = maxOf(today, yesterday, 1L).toFloat()

    InsightCardShell(
        title = if (isSw) "Leo dhidi ya Jana" else "Today vs Yesterday",
        subtitle = if (isSw) "Linganisha kasi ya mauzo ya siku mbili" else "Compare the pace of the last two days",
        modifier = modifier.testTag("dashboard_today_vs_yesterday_card")
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    MoneyFormatter.format(today, currency),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (isSw) "${metrics.todayTransactionCount} miamala leo" else "${metrics.todayTransactionCount} sales today",
                    style = MaterialTheme.typography.labelSmall,
                    color = posColors.mutedText
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isUp) posColors.successContainer else posColors.dangerContainer
            ) {
                Text(
                    text = when {
                        deltaPct == null -> if (isSw) "Mpya" else "New"
                        else -> "${if (deltaPct >= 0) "+" else ""}${deltaPct.roundToInt()}%"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (isUp) posColors.success else posColors.danger,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ComparisonBar(
                label = if (isSw) "Leo" else "Today",
                value = MoneyFormatter.format(today, currency),
                fraction = today / maxValue,
                color = MaterialTheme.colorScheme.primary
            )
            ComparisonBar(
                label = if (isSw) "Jana" else "Yesterday",
                value = MoneyFormatter.format(yesterday, currency),
                fraction = yesterday / maxValue,
                color = posColors.mutedText
            )
        }
        HorizontalDivider(color = posColors.border)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MiniStat(
                label = if (isSw) "Wastani wa kikapu" else "Average basket",
                value = MoneyFormatter.format(metrics.todayAverageBasketMinor, currency),
                modifier = Modifier.weight(1f)
            )
            MiniStat(
                label = if (isSw) "Miamala ya jana" else "Yesterday sales",
                value = "${metrics.yesterdayTransactionCount}",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ComparisonBar(label: String, value: String, fraction: Float, color: androidx.compose.ui.graphics.Color) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
            Text(value, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        }
        LinearProgressIndicator(
            progress = { fraction.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(8.dp),
            color = color,
            trackColor = LocalPosColors.current.border.copy(alpha = 0.5f)
        )
    }
}

@Composable
private fun MiniStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = LocalPosColors.current.mutedText)
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun PeakHoursCard(metrics: DashboardMetrics, currency: String, isSw: Boolean, modifier: Modifier = Modifier) {
    val posColors = LocalPosColors.current
    val hourly = metrics.hourlySalesToday
    val maxHour = (hourly.maxOrNull() ?: 0L).coerceAtLeast(1L)
    val peakHour = metrics.peakHourToday.takeIf { it in hourly.indices }
    val hourlySalesDescription = buildString {
        append(if (isSw) "Mauzo kwa saa." else "Sales by hour.")
        val salesByHour = hourly.mapIndexedNotNull { hour, amount ->
            amount.takeIf { it > 0L }?.let { "${formatHour(hour)}: ${MoneyFormatter.format(it, currency)}" }
        }
        if (salesByHour.isEmpty()) {
            append(if (isSw) " Hakuna mauzo yaliyorekodiwa." else " No sales recorded.")
        } else {
            append(" ")
            append(salesByHour.joinToString(separator = ". "))
            if (peakHour != null) {
                append(if (isSw) ". Saa yenye mauzo mengi: " else ". Peak hour: ")
                append(formatHour(peakHour))
            }
        }
    }

    InsightCardShell(
        title = if (isSw) "Saa za Kilele Leo" else "Today's Peak Hours",
        subtitle = when {
            peakHour != null -> if (isSw) {
                "Saa yenye mauzo mengi: ${formatHour(peakHour)} (${MoneyFormatter.format(hourly[peakHour], currency)})"
            } else {
                "Busiest hour: ${formatHour(peakHour)} (${MoneyFormatter.format(hourly[peakHour], currency)})"
            }
            hourly.any { it > 0L } -> if (isSw) "Mauzo yapo; saa ya kilele haipatikani" else "Sales recorded; peak hour unavailable"
            else -> if (isSw) "Hakuna mauzo yaliyorekodiwa leo" else "No sales recorded yet today"
        },
        modifier = modifier.testTag("dashboard_peak_hours_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp)
                .semantics { contentDescription = hourlySalesDescription }
                .testTag("dashboard_peak_hours_chart"),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            hourly.forEachIndexed { hour, amount ->
                val isPeak = hour == peakHour
                val fraction = (amount.toFloat() / maxHour.toFloat()).coerceIn(0f, 1f)
                Box(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(if (amount > 0L) (6f + 78f * fraction).dp else 3.dp)
                            .background(
                                when {
                                    isPeak -> posColors.success
                                    amount > 0L -> MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                                    else -> posColors.border
                                },
                                RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)
                            )
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("00", "06", "12", "18", "23").forEach {
                Text(it, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
            }
        }
    }
}

@Composable
fun PaymentMixCard(metrics: DashboardMetrics, isSw: Boolean, modifier: Modifier = Modifier) {
    val posColors = LocalPosColors.current
    val mix = metrics.paymentMixThisMonth.take(5)
    val total = mix.sumOf { it.second }.coerceAtLeast(1)

    InsightCardShell(
        title = if (isSw) "Njia za Malipo" else "Payment Method Mix",
        subtitle = if (isSw) "Miamala ya mwezi huu kwa njia ya malipo" else "This month's sales by payment method",
        modifier = modifier.testTag("dashboard_payment_mix_card")
    ) {
        if (mix.isEmpty()) {
            Text(
                if (isSw) "Malipo yatakayorekodiwa yataonekana hapa." else "Recorded payments will appear here.",
                style = MaterialTheme.typography.bodySmall,
                color = posColors.mutedText
            )
        } else {
            mix.forEach { (method, count) ->
                val fraction = count.toFloat() / total.toFloat()
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(method, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("$count", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                        Spacer(Modifier.width(2.dp))
                        Text("${(fraction * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    }
                    LinearProgressIndicator(
                        progress = { fraction.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(6.dp),
                        color = posColors.accentBlue,
                        trackColor = posColors.border.copy(alpha = 0.5f)
                    )
                }
            }
        }
    }
}

@Composable
fun TopCustomersCard(metrics: DashboardMetrics, currency: String, isSw: Boolean, modifier: Modifier = Modifier) {
    val posColors = LocalPosColors.current
    val customers = metrics.topCustomersThisMonth
    val maxValue = (customers.maxOfOrNull { it.second } ?: 0L).coerceAtLeast(1L)

    InsightCardShell(
        title = if (isSw) "Wateja Bora wa Mwezi" else "Top Customers This Month",
        subtitle = if (isSw) "Wateja wenye ununuzi mkubwa zaidi" else "Highest spending customers",
        modifier = modifier.testTag("dashboard_top_customers_card")
    ) {
        if (customers.isEmpty()) {
            Text(
                if (isSw) "Chagua mteja wakati wa mauzo ili kuona orodha hii." else "Select a customer at checkout to build this list.",
                style = MaterialTheme.typography.bodySmall,
                color = posColors.mutedText
            )
        } else {
            customers.forEachIndexed { index, (name, amount) ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(28.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("${index + 1}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        LinearProgressIndicator(
                            progress = { (amount.toFloat() / maxValue.toFloat()).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(4.dp),
                            color = posColors.success,
                            trackColor = posColors.border.copy(alpha = 0.5f)
                        )
                    }
                    Text(MoneyFormatter.format(amount, currency), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun WeekOverWeekCard(metrics: DashboardMetrics, currency: String, isSw: Boolean, modifier: Modifier = Modifier) {
    val posColors = LocalPosColors.current
    val thisWeek = metrics.thisWeekSalesMinor
    val prevWeek = metrics.prevWeekSalesMinor
    val deltaPct: Double? = when {
        prevWeek > 0L -> (thisWeek - prevWeek).toDouble() / prevWeek.toDouble() * 100.0
        thisWeek > 0L -> null
        else -> 0.0
    }
    val isUp = (deltaPct ?: 100.0) >= 0.0
    val maxValue = maxOf(thisWeek, prevWeek, 1L).toFloat()

    InsightCardShell(
        title = if (isSw) "Wiki Hii dhidi ya Wiki Iliyopita" else "This Week vs Last Week",
        subtitle = if (isSw) "Siku 7 za mwisho dhidi ya siku 7 zilizotangulia" else "Last 7 days against the 7 days before",
        modifier = modifier.testTag("dashboard_week_over_week_card")
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
                Text(
                    MoneyFormatter.format(thisWeek, currency),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (isSw) "${metrics.thisWeekTransactionCount} miamala wiki hii" else "${metrics.thisWeekTransactionCount} sales this week",
                    style = MaterialTheme.typography.labelSmall,
                    color = posColors.mutedText
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isUp) posColors.successContainer else posColors.dangerContainer
            ) {
                Text(
                    text = when {
                        deltaPct == null -> if (isSw) "Mpya" else "New"
                        else -> "${if (deltaPct >= 0) "+" else ""}${deltaPct.roundToInt()}%"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (isUp) posColors.success else posColors.danger,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ComparisonBar(
                label = if (isSw) "Wiki hii" else "This week",
                value = MoneyFormatter.format(thisWeek, currency),
                fraction = thisWeek / maxValue,
                color = MaterialTheme.colorScheme.primary
            )
            ComparisonBar(
                label = if (isSw) "Wiki iliyopita" else "Last week",
                value = MoneyFormatter.format(prevWeek, currency),
                fraction = prevWeek / maxValue,
                color = posColors.mutedText
            )
        }
    }
}

@Composable
fun SlowMovingStockCard(metrics: DashboardMetrics, currency: String, isSw: Boolean, modifier: Modifier = Modifier) {
    val posColors = LocalPosColors.current
    val items = metrics.slowMovingProducts

    InsightCardShell(
        title = if (isSw) "Bidhaa Zisizouzika" else "Slow-Moving Stock",
        subtitle = if (isSw) "Hazijauzwa kwa siku 30 zilizopita" else "No sales in the last 30 days",
        modifier = modifier.testTag("dashboard_slow_moving_card")
    ) {
        if (items.isEmpty()) {
            Text(
                if (isSw) "Hakuna bidhaa zilizokwama stoo. Mzunguko wa mauzo ni mzuri."
                else "No stock is sitting idle. Your inventory is turning over well.",
                style = MaterialTheme.typography.bodySmall,
                color = posColors.mutedText
            )
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
                    Text(
                        MoneyFormatter.format(metrics.slowMovingValueMinor, currency),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = posColors.warning,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        if (isSw) "Mtaji uliokwama kwenye bidhaa ${metrics.slowMovingCount}" else "Capital tied up in ${metrics.slowMovingCount} product(s)",
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.mutedText
                    )
                }
            }
            HorizontalDivider(color = posColors.border)
            items.forEach { product ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(product.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (isSw) "Stoo: ${product.stockQty}" else "In stock: ${product.stockQty}",
                            style = MaterialTheme.typography.labelSmall,
                            color = posColors.mutedText
                        )
                    }
                    Text(
                        MoneyFormatter.format(product.stockQty * product.purchasePriceMinor, currency),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            if (metrics.slowMovingCount > items.size) {
                Text(
                    if (isSw) "na bidhaa ${metrics.slowMovingCount - items.size} nyingine" else "and ${metrics.slowMovingCount - items.size} more",
                    style = MaterialTheme.typography.labelSmall,
                    color = posColors.mutedText
                )
            }
        }
    }
}

@Composable
fun SmartInsightsCard(metrics: DashboardMetrics, currency: String, isSw: Boolean, modifier: Modifier = Modifier) {
    val posColors = LocalPosColors.current
    val insights = buildList {
        if (metrics.overdueCreditSalesCount > 0) {
            add(
                if (isSw) "Mauzo ya mkopo ${metrics.overdueCreditSalesCount} yamepita tarehe ya malipo. Wakumbushe wateja."
                else "${metrics.overdueCreditSalesCount} credit sale(s) are past their due date. Send reminders to those customers."
            )
        }
        if (metrics.outOfStockProducts.isNotEmpty()) {
            add(
                if (isSw) "Bidhaa ${metrics.outOfStockProducts.size} zimeisha stoo. Agiza upya ili usipoteze mauzo."
                else "${metrics.outOfStockProducts.size} product(s) are out of stock. Reorder to avoid lost sales."
            )
        } else if (metrics.lowStockProducts.isNotEmpty()) {
            add(
                if (isSw) "Bidhaa ${metrics.lowStockProducts.size} zinakaribia kuisha. Panga manunuzi mapema."
                else "${metrics.lowStockProducts.size} product(s) are running low. Plan a purchase soon."
            )
        }
        if (metrics.slowMovingCount > 0) {
            add(
                if (isSw) "Bidhaa ${metrics.slowMovingCount} hazijauzwa kwa siku 30. Fikiria punguzo ili kufungua mtaji."
                else "${metrics.slowMovingCount} product(s) haven't sold in 30 days. Consider a discount to free up cash."
            )
        }
        if (metrics.prevWeekSalesMinor > 0L && metrics.thisWeekSalesMinor < metrics.prevWeekSalesMinor * 0.8) {
            add(
                if (isSw) "Mauzo ya wiki hii yameshuka zaidi ya 20% ukilinganisha na wiki iliyopita."
                else "This week's sales are down more than 20% from last week."
            )
        }
        if (metrics.yesterdaySalesMinor > 0L && metrics.todaySalesMinor > metrics.yesterdaySalesMinor) {
            add(if (isSw) "Mauzo ya leo yamepita jana. Endelea na kasi hii." else "Today is already ahead of yesterday. Keep the momentum.")
        }
        if (metrics.peakHourToday >= 0) {
            add(
                if (isSw) "Saa ${formatHour(metrics.peakHourToday)} ndiyo yenye wateja wengi leo. Hakikisha wafanyakazi wa kutosha."
                else "${formatHour(metrics.peakHourToday)} is your busiest hour today. Make sure the counter is well staffed."
            )
        }
        if (metrics.monthExpensesTotalMinor > 0L && metrics.monthSalesMinor > 0L) {
            val ratio = metrics.monthExpensesTotalMinor.toDouble() / metrics.monthSalesMinor.toDouble() * 100.0
            if (ratio >= 60.0) {
                add(
                    if (isSw) "Matumizi ni ${ratio.roundToInt()}% ya mauzo ya mwezi huu. Pitia gharama kubwa."
                    else "Expenses are ${ratio.roundToInt()}% of this month's sales. Review the largest categories."
                )
            }
        }
        if (metrics.receivablesMinor > metrics.monthSalesMinor && metrics.receivablesMinor > 0L) {
            add(
                if (isSw) "Madeni ya wateja ni makubwa kuliko mauzo ya mwezi. Kusanya malipo."
                else "Customer receivables exceed this month's sales. Prioritise collections."
            )
        }
        if (isEmpty()) {
            add(if (isSw) "Biashara iko katika hali nzuri. Hakuna tahadhari kwa sasa." else "Everything looks healthy. No alerts right now.")
        }
    }

    InsightCardShell(
        title = if (isSw) "Mapendekezo Mahiri" else "Smart Insights",
        subtitle = if (isSw) "Yanatokana na data ya biashara yako" else "Generated from your live business data",
        modifier = modifier.testTag("dashboard_smart_insights_card")
    ) {
        insights.take(5).forEachIndexed { index, line ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                Icon(
                    Icons.Filled.Lightbulb,
                    contentDescription = null,
                    tint = posColors.warning,
                    modifier = Modifier.size(18.dp).padding(top = 1.dp)
                )
                Text(line, style = MaterialTheme.typography.bodySmall)
            }
            if (index != insights.take(5).lastIndex) HorizontalDivider(color = posColors.border)
        }
    }
}

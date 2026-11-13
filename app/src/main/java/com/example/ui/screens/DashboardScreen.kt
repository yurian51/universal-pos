package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.finance.MoneyFormatter
import com.example.domain.model.Sale
import com.example.ui.DailyChartPoint
import com.example.ui.PosUiState
import com.example.ui.theme.LocalPosColors
import kotlin.math.max

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    state: PosUiState,
    hasInternet: Boolean = false,
    onNavigateToPos: () -> Unit,
    onNavigateToInventory: () -> Unit,
    onViewReceipt: (Sale) -> Unit
) {
    val currency = state.activeBusiness?.currency ?: "TZS"
    val metrics = state.dashboard
    val strings = state.strings
    val posColors = LocalPosColors.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("BUSINESS OVERVIEW", style = MaterialTheme.typography.labelSmall, color = posColors.accentBlue, fontWeight = FontWeight.Bold)
                        Text(
                            state.activeBusiness?.name ?: "Universal POS",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${state.activeBranch?.name ?: "All branches"}  ·  ${state.activeBusiness?.timezone?.takeIf { it.isNotBlank() } ?: "Local business time"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = posColors.mutedText
                        )
                    }
                    Button(onClick = onNavigateToPos, modifier = Modifier.testTag("dashboard_open_pos_button")) {
                        Icon(Icons.Filled.PointOfSale, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(7.dp))
                        Text(strings.pos)
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(13.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, posColors.border)
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val offline = state.isOfflineMode || !hasInternet
                        Surface(shape = RoundedCornerShape(50), color = if (offline) posColors.warningContainer else posColors.successContainer, modifier = Modifier.size(9.dp)) {}
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                when {
                                    state.isOfflineMode -> "Offline terminal mode enabled"
                                    !hasInternet -> "No validated internet connection"
                                    else -> "Internet connection available"
                                },
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                when {
                                    state.isOfflineMode -> "Local sales are queued for synchronization"
                                    !hasInternet -> "Use available offline workflows; sync will resume when online"
                                    else -> "Cloud access may still depend on service availability"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = posColors.mutedText
                            )
                        }
                        Text(
                            when {
                                state.isOfflineMode -> "OFFLINE MODE"
                                !hasInternet -> "NO INTERNET"
                                else -> "INTERNET AVAILABLE"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (offline) posColors.warning else posColors.success,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeading("Performance snapshot", "Business totals from recorded activity")
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val columns = when {
                        maxWidth >= 1100.dp -> 4
                        maxWidth >= 620.dp -> 3
                        else -> 2
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        maxItemsInEachRow = columns
                    ) {
                        KpiCard(strings.todaySales, MoneyFormatter.format(metrics.todaySalesMinor, currency), Icons.AutoMirrored.Filled.TrendingUp, posColors.success, Modifier.weight(1f))
                        KpiCard(strings.monthSales, MoneyFormatter.format(metrics.monthSalesMinor, currency), Icons.Filled.AttachMoney, posColors.accentBlue, Modifier.weight(1f))
                        KpiCard(strings.grossProfit, MoneyFormatter.format(metrics.grossProfitMinor, currency), Icons.AutoMirrored.Filled.TrendingUp, posColors.success, Modifier.weight(1f))
                        KpiCard(strings.netProfit, MoneyFormatter.format(metrics.netProfitMinor, currency), Icons.Filled.Storefront, if (metrics.netProfitMinor >= 0) posColors.success else posColors.danger, Modifier.weight(1f))
                        KpiCard(strings.expenses, MoneyFormatter.format(metrics.totalExpensesMinor, currency), Icons.AutoMirrored.Filled.TrendingDown, posColors.warning, Modifier.weight(1f))
                        KpiCard(strings.transactions, metrics.transactionCount.toString(), Icons.AutoMirrored.Filled.ReceiptLong, MaterialTheme.colorScheme.tertiary, Modifier.weight(1f))
                        KpiCard(strings.inventoryValuation, MoneyFormatter.format(metrics.inventoryValuationMinor, currency), Icons.Filled.Inventory2, MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
                        KpiCard(strings.lowStockAlerts, "${metrics.lowStockProducts.size} low · ${metrics.outOfStockProducts.size} out", Icons.Filled.WarningAmber, if (metrics.outOfStockProducts.isNotEmpty()) posColors.danger else posColors.warning, Modifier.weight(1f))
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = androidx.compose.foundation.BorderStroke(1.dp, posColors.border)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHeading("Sales activity", "Recorded sales and gross profit · last 7 days")
                    SalesTrendBarChart(metrics.sevenDayTrend, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        LegendDot(MaterialTheme.colorScheme.primary, "Sales")
                        LegendDot(MaterialTheme.colorScheme.secondary, "Gross profit")
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = androidx.compose.foundation.BorderStroke(1.dp, posColors.border)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        SectionHeading(strings.lowStockAlerts, "Items that need attention")
                        OutlinedButton(onClick = onNavigateToInventory) { Text("View stock") }
                    }
                    val alerts = (metrics.outOfStockProducts + metrics.lowStockProducts).take(6)
                    if (alerts.isEmpty()) {
                        EmptyState("Stock levels look healthy", "No products are currently below their configured minimum.")
                    } else {
                        alerts.forEachIndexed { index, prod ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Surface(shape = RoundedCornerShape(10.dp), color = if (prod.stockQty <= 0) posColors.dangerContainer else posColors.warningContainer, modifier = Modifier.size(38.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Filled.Inventory2, contentDescription = null, tint = if (prod.stockQty <= 0) posColors.danger else posColors.warning)
                                    }
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(prod.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text("SKU ${prod.sku}  ·  Minimum ${prod.minStockLevel}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("${prod.stockQty} ${prod.unit}", style = MaterialTheme.typography.labelLarge, color = if (prod.stockQty <= 0) posColors.danger else posColors.warning)
                                    Text(if (prod.stockQty <= 0) "OUT OF STOCK" else "LOW STOCK", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                }
                            }
                            if (index != alerts.lastIndex) HorizontalDivider(color = posColors.border)
                        }
                    }
                }
            }
        }

        item {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val columns = if (maxWidth >= 720.dp) 2 else 1
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    maxItemsInEachRow = columns
                ) {
                    DataListCard(
                        title = "Best-selling products",
                        subtitle = "Ranked by recorded sales",
                        modifier = Modifier.weight(1f),
                        empty = "Complete sales to see product rankings."
                    ) {
                        if (metrics.topProducts.isEmpty()) EmptyState("No product rankings yet", "Recorded sales will build this list.")
                        metrics.topProducts.take(5).forEach { product ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${product.name} · ${product.qtySold}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(MoneyFormatter.format(product.revenueMinor, currency), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    DataListCard(
                        title = "Branch performance",
                        subtitle = "Sales by active branch",
                        modifier = Modifier.weight(1f),
                        empty = "Branch activity will appear when recorded."
                    ) {
                        if (metrics.branchPerformance.isEmpty()) EmptyState("No branch activity yet", "Recorded branch sales will appear here.")
                        metrics.branchPerformance.take(5).forEach { branch ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${branch.branchName} · ${branch.txCount}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(MoneyFormatter.format(branch.salesMinor, currency), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = androidx.compose.foundation.BorderStroke(1.dp, posColors.border)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeading("Recent transactions", "Latest completed activity")
                    val recent = state.sales.take(6)
                    if (recent.isEmpty()) {
                        EmptyState("No transactions yet", "Completed sales will appear here.")
                    } else {
                        recent.forEachIndexed { index, sale ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.size(38.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, tint = posColors.accentBlue)
                                    }
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(sale.receiptNumber, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text("${sale.customerName}  ·  ${sale.paymentSummary}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(MoneyFormatter.format(sale.totalMinor, currency), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                    androidx.compose.material3.TextButton(onClick = { onViewReceipt(sale) }) { Text("Receipt") }
                                }
                            }
                            if (index != recent.lastIndex) HorizontalDivider(color = posColors.border)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeading(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = LocalPosColors.current.mutedText)
    }
}

@Composable
private fun KpiCard(title: String, value: String, icon: ImageVector, accent: Color, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, LocalPosColors.current.border)
    ) {
        Column(Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(title, style = MaterialTheme.typography.bodySmall, color = LocalPosColors.current.mutedText, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Surface(shape = RoundedCornerShape(9.dp), color = accent.copy(alpha = 0.11f), modifier = Modifier.size(32.dp)) {
                    Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(17.dp)) }
                }
            }
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun DataListCard(title: String, subtitle: String, modifier: Modifier, empty: String, content: @Composable () -> Unit) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, LocalPosColors.current.border)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionHeading(title, subtitle)
            content()
        }
    }
}

@Composable
private fun EmptyState(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = LocalPosColors.current.mutedText)
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(shape = RoundedCornerShape(50), color = color, modifier = Modifier.size(8.dp)) {}
        Text(label, style = MaterialTheme.typography.labelSmall, color = LocalPosColors.current.mutedText)
    }
}

@Composable
private fun SalesTrendBarChart(points: List<DailyChartPoint>, salesColor: Color, profitColor: Color) {
    if (points.isEmpty()) {
        Box(Modifier.fillMaxWidth().height(128.dp), contentAlignment = Alignment.Center) {
            Text("No recorded chart data yet", style = MaterialTheme.typography.bodySmall, color = LocalPosColors.current.mutedText)
        }
        return
    }
    val maxVal = max(1L, points.maxOf { max(it.salesMinor, it.profitMinor) })
    Column {
        Canvas(Modifier.fillMaxWidth().height(132.dp)) {
            val groupWidth = size.width / points.size.toFloat()
            val barWidth = (groupWidth * 0.25f).coerceAtLeast(7f)
            points.forEachIndexed { index, point ->
                val centerX = index * groupWidth + groupWidth / 2f
                val salesHeight = (point.salesMinor.toFloat() / maxVal.toFloat()) * (size.height - 12f)
                val profitHeight = (point.profitMinor.coerceAtLeast(0L).toFloat() / maxVal.toFloat()) * (size.height - 12f)
                drawRoundRect(salesColor, Offset(centerX - barWidth - 2f, size.height - salesHeight), Size(barWidth, salesHeight.coerceAtLeast(3f)), CornerRadius(5f, 5f))
                drawRoundRect(profitColor, Offset(centerX + 2f, size.height - profitHeight), Size(barWidth, profitHeight.coerceAtLeast(3f)), CornerRadius(5f, 5f))
            }
        }
        Spacer(Modifier.height(5.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
            points.forEach { Text(it.label, style = MaterialTheme.typography.labelSmall, color = LocalPosColors.current.mutedText) }
        }
    }
}

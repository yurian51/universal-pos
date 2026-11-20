package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
    onNavigateToPos: () -> Unit,
    onNavigateToInventory: () -> Unit,
    onViewReceipt: (Sale) -> Unit,
    onOpenQrScanner: () -> Unit = {}
) {
    val currency = state.activeBusiness?.currency ?: "TZS"
    val metrics = state.dashboard
    val strings = state.strings
    val posColors = LocalPosColors.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.activeBusiness?.name ?: "Universal POS",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${state.activeBranch?.name ?: "All Branches"} • ${state.activeBusiness?.timezone ?: "Africa/Dar_es_Salaam"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalButton(
                        onClick = onOpenQrScanner,
                        modifier = Modifier.testTag("dashboard_scan_qr_button")
                    ) {
                        Icon(Icons.Filled.QrCodeScanner, contentDescription = "Scan QR or barcode", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Scan QR")
                    }
                    Button(
                        onClick = onNavigateToPos,
                        modifier = Modifier.testTag("dashboard_open_pos_button")
                    ) {
                        Icon(Icons.Filled.PointOfSale, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(strings.pos)
                    }
                }
            }
        }

        item {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                maxItemsInEachRow = 3
            ) {
                KpiCard(
                    title = strings.todaySales,
                    value = MoneyFormatter.format(metrics.todaySalesMinor, currency),
                    icon = Icons.AutoMirrored.Filled.TrendingUp,
                    accent = posColors.success,
                    modifier = Modifier.weight(1f, fill = true)
                )
                KpiCard(
                    title = strings.monthSales,
                    value = MoneyFormatter.format(metrics.monthSalesMinor, currency),
                    icon = Icons.Filled.AttachMoney,
                    accent = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f, fill = true)
                )
                KpiCard(
                    title = strings.grossProfit,
                    value = MoneyFormatter.format(metrics.grossProfitMinor, currency),
                    icon = Icons.AutoMirrored.Filled.TrendingUp,
                    accent = posColors.success,
                    modifier = Modifier.weight(1f, fill = true)
                )
                KpiCard(
                    title = strings.netProfit,
                    value = MoneyFormatter.format(metrics.netProfitMinor, currency),
                    icon = Icons.Filled.Store,
                    accent = if (metrics.netProfitMinor >= 0) posColors.success else posColors.danger,
                    modifier = Modifier.weight(1f, fill = true)
                )
                KpiCard(
                    title = strings.expenses,
                    value = MoneyFormatter.format(metrics.totalExpensesMinor, currency),
                    icon = Icons.AutoMirrored.Filled.TrendingDown,
                    accent = posColors.warning,
                    modifier = Modifier.weight(1f, fill = true)
                )
                KpiCard(
                    title = strings.transactions,
                    value = metrics.transactionCount.toString(),
                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f, fill = true)
                )
                KpiCard(
                    title = strings.inventoryValuation,
                    value = MoneyFormatter.format(metrics.inventoryValuationMinor, currency),
                    icon = Icons.Filled.Inventory,
                    accent = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f, fill = true)
                )
                KpiCard(
                    title = strings.lowStockAlerts,
                    value = "${metrics.lowStockProducts.size} low / ${metrics.outOfStockProducts.size} out",
                    icon = Icons.Filled.WarningAmber,
                    accent = if (metrics.outOfStockProducts.isNotEmpty()) posColors.danger else posColors.warning,
                    modifier = Modifier.weight(1f, fill = true)
                )
            }
        }

        // 7-Day Sales Performance Chart
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "7-Day Sales & Gross Profit",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(12.dp))
                    SalesTrendBarChart(
                        points = metrics.sevenDayTrend,
                        salesColor = MaterialTheme.colorScheme.primary,
                        profitColor = MaterialTheme.colorScheme.secondary
                    )
                }
            }
        }

        // Stock Alerts & Best Selling Products
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${strings.lowStockAlerts} & ${strings.outOfStock}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Button(onClick = onNavigateToInventory) {
                            Text("Manage Stock")
                        }
                    }
                    val alerts = (metrics.outOfStockProducts + metrics.lowStockProducts).take(6)
                    if (alerts.isEmpty()) {
                        Text(
                            text = "All active SKUs are above minimum stock levels.",
                            style = MaterialTheme.typography.bodySmall,
                            color = posColors.mutedText
                        )
                    } else {
                        alerts.forEach { prod ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(prod.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text("SKU: ${prod.sku} • Min: ${prod.minStockLevel}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                }
                                Surface(
                                    color = if (prod.stockQty <= 0) posColors.dangerContainer else posColors.warningContainer,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = "${prod.stockQty} ${prod.unit}",
                                        color = if (prod.stockQty <= 0) posColors.danger else posColors.warning,
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            HorizontalDivider(color = posColors.border)
                        }
                    }
                }
            }
        }

        // Best Selling Products & Branch Performance
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Best-Selling Products", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        if (metrics.topProducts.isEmpty()) {
                            Text("Complete POS sales to rank top products.", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                        } else {
                            metrics.topProducts.forEach { tp ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${tp.name} (${tp.qtySold})", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                    Text(MoneyFormatter.format(tp.revenueMinor, currency), style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }

                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Branch Performance", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        metrics.branchPerformance.forEach { bp ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${bp.branchName} (${bp.txCount})", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                Text(MoneyFormatter.format(bp.salesMinor, currency), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }

        // Recent Transactions
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Recent Transactions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    val recent = state.sales.take(6)
                    if (recent.isEmpty()) {
                        Text("No completed transactions yet.", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                    } else {
                        recent.forEach { sale ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${sale.receiptNumber} • ${sale.customerName}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text("${sale.paymentSummary} • ${sale.status} • ${sale.syncStatus}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(MoneyFormatter.format(sale.totalMinor, currency), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    androidx.compose.material3.TextButton(onClick = { onViewReceipt(sale) }) {
                                        Text("Receipt")
                                    }
                                }
                            }
                            HorizontalDivider(color = posColors.border)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiCard(
    title: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Text(title, style = MaterialTheme.typography.bodySmall, color = LocalPosColors.current.mutedText)
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun SalesTrendBarChart(
    points: List<DailyChartPoint>,
    salesColor: Color,
    profitColor: Color
) {
    if (points.isEmpty()) {
        Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
            Text("No chart data yet", style = MaterialTheme.typography.bodySmall)
        }
        return
    }
    val maxVal = max(1L, points.maxOf { max(it.salesMinor, it.profitMinor) })
    Column {
        Canvas(modifier = Modifier.fillMaxWidth().height(130.dp)) {
            val groupWidth = size.width / points.size.toFloat()
            val barWidth = (groupWidth * 0.28f).coerceAtLeast(8f)
            points.forEachIndexed { idx, pt ->
                val centerX = idx * groupWidth + groupWidth / 2f
                val salesH = (pt.salesMinor.toFloat() / maxVal.toFloat()) * (size.height - 16f)
                val profitH = (pt.profitMinor.coerceAtLeast(0L).toFloat() / maxVal.toFloat()) * (size.height - 16f)
                drawRoundRect(
                    color = salesColor,
                    topLeft = Offset(centerX - barWidth - 2f, size.height - salesH),
                    size = Size(barWidth, salesH.coerceAtLeast(4f)),
                    cornerRadius = CornerRadius(4f, 4f)
                )
                drawRoundRect(
                    color = profitColor,
                    topLeft = Offset(centerX + 2f, size.height - profitH),
                    size = Size(barWidth, profitH.coerceAtLeast(4f)),
                    cornerRadius = CornerRadius(4f, 4f)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
            points.forEach {
                Text(it.label, style = MaterialTheme.typography.labelSmall, color = LocalPosColors.current.mutedText)
            }
        }
    }
}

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
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.example.ui.VyaparUiState
import com.example.ui.theme.LocalPosColors
import kotlin.math.max

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    state: PosUiState,
    vyaparState: VyaparUiState = VyaparUiState(),
    hasInternet: Boolean = false,
    onNavigateToPos: () -> Unit,
    onNavigateToInventory: () -> Unit,
    onViewReceipt: (Sale) -> Unit,
    onOpenQrScanner: () -> Unit = {},
    onNavigateRoute: (String) -> Unit = {}
) {
    val currency = state.activeBusiness?.currency ?: "TZS"
    val metrics = state.dashboard
    val strings = state.strings
    val posColors = LocalPosColors.current
    var showAllKpis by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = state.activeBusiness?.name ?: "Universal POS",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = "${state.activeBranch?.name ?: "Main Branch"} · $currency",
                            style = MaterialTheme.typography.labelSmall,
                            color = posColors.mutedText,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalIconButton(
                        onClick = onOpenQrScanner,
                        modifier = Modifier.testTag("dashboard_scan_qr_button")
                    ) {
                        Icon(Icons.Filled.QrCodeScanner, contentDescription = "Scan QR or barcode", modifier = Modifier.size(20.dp))
                    }
                    Button(
                        onClick = onNavigateToPos,
                        modifier = Modifier.testTag("dashboard_open_pos_button")
                    ) {
                        Icon(Icons.Filled.PointOfSale, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.pos)
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionHeading("Performance snapshot", "Key business totals")
                    TextButton(
                        onClick = { showAllKpis = !showAllKpis },
                        modifier = Modifier.testTag("toggle_more_kpis_button")
                    ) {
                        Text(if (showAllKpis) "Fewer KPIs" else "More KPIs")
                    }
                }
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
                        KpiCard(strings.netProfit, MoneyFormatter.format(metrics.netProfitMinor, currency), Icons.Filled.Storefront, if (metrics.netProfitMinor >= 0) posColors.success else posColors.danger, Modifier.weight(1f))
                        KpiCard(strings.monthSales, MoneyFormatter.format(metrics.monthSalesMinor, currency), Icons.Filled.AttachMoney, posColors.accentBlue, Modifier.weight(1f))
                        KpiCard(strings.lowStockAlerts, "${metrics.lowStockProducts.size} low · ${metrics.outOfStockProducts.size} out", Icons.Filled.WarningAmber, if (metrics.outOfStockProducts.isNotEmpty()) posColors.danger else posColors.warning, Modifier.weight(1f))
                        if (showAllKpis) {
                            KpiCard(strings.grossProfit, MoneyFormatter.format(metrics.grossProfitMinor, currency), Icons.AutoMirrored.Filled.TrendingUp, posColors.success, Modifier.weight(1f))
                            KpiCard(strings.expenses, MoneyFormatter.format(metrics.totalExpensesMinor, currency), Icons.AutoMirrored.Filled.TrendingDown, posColors.warning, Modifier.weight(1f))
                            KpiCard(strings.transactions, metrics.transactionCount.toString(), Icons.AutoMirrored.Filled.ReceiptLong, MaterialTheme.colorScheme.tertiary, Modifier.weight(1f))
                            KpiCard(strings.inventoryValuation, MoneyFormatter.format(metrics.inventoryValuationMinor, currency), Icons.Filled.Inventory2, MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        item {
            val receivablesDue = state.customers.sumOf { it.outstandingBalanceMinor }
            val payablesDue = state.suppliers.sumOf { it.outstandingBalanceMinor }
            val pendingCheques = vyaparState.chequeEntries.count { it.status == "PENDING" }
            val pendingOrders = vyaparState.storeOrders.count { it.status in setOf("NEW", "CONFIRMED", "PACKING") }
            val isSw = state.language == "sw"
            Card(
                modifier = Modifier.fillMaxWidth().testTag("dashboard_business_pulse_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = androidx.compose.foundation.BorderStroke(1.dp, posColors.border)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeading(
                        if (isSw) "Ufuatiliaji wa Biashara & Moduli" else "Business Pulse & Quick Modules",
                        if (isSw) "Madeni, hundi, oda za mtandaoni na muundo wa ankara" else "Receivables, payables, pending cheques, online orders & invoice themes"
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(shape = RoundedCornerShape(10.dp), color = posColors.successContainer) {
                            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(if (isSw) "Madeni ya Wateja" else "To Collect", style = MaterialTheme.typography.labelSmall, color = posColors.success)
                                Text(MoneyFormatter.format(receivablesDue, currency), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = posColors.success)
                            }
                        }
                        Surface(shape = RoundedCornerShape(10.dp), color = posColors.warningContainer) {
                            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(if (isSw) "Madeni ya Wasambazaji" else "To Pay", style = MaterialTheme.typography.labelSmall, color = posColors.warning)
                                Text(MoneyFormatter.format(payablesDue, currency), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = posColors.warning)
                            }
                        }
                        Surface(shape = RoundedCornerShape(10.dp), color = posColors.accentBlueContainer) {
                            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(if (isSw) "Hundi & Oda" else "Cheques · Orders", style = MaterialTheme.typography.labelSmall, color = posColors.accentBlue)
                                Text("$pendingCheques cheques · $pendingOrders online", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = posColors.accentBlue)
                            }
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilledTonalButton(
                            onClick = { onNavigateRoute("DOCUMENTS") },
                            modifier = Modifier.testTag("dashboard_quick_docs")
                        ) {
                            Text(if (isSw) "Oda & Ankara" else "Bills & Orders")
                        }
                        FilledTonalButton(
                            onClick = { onNavigateRoute("ONLINE_STORE") },
                            modifier = Modifier.testTag("dashboard_quick_store")
                        ) {
                            Text(if (isSw) "Duka la Mtandaoni" else "Online Store")
                        }
                        OutlinedButton(
                            onClick = { onNavigateRoute("INVOICE_TEMPLATES") },
                            modifier = Modifier.testTag("dashboard_quick_templates")
                        ) {
                            Text(if (isSw) "Muundo wa Ankara" else "Invoice Themes")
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

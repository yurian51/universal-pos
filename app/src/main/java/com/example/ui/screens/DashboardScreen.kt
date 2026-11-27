package com.example.ui.screens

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
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.finance.MoneyFormatter
import com.example.domain.model.Sale
import com.example.ui.DailyChartPoint
import com.example.ui.PosUiState
import com.example.ui.BusinessSuiteUiState
import com.example.ui.components.BusinessLogoBadge
import com.example.ui.theme.LocalPosColors
import kotlin.math.max
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    state: PosUiState,
    suiteState: BusinessSuiteUiState = BusinessSuiteUiState(),
    hasInternet: Boolean = false,
    onNavigateToPos: () -> Unit,
    onNavigateToInventory: () -> Unit,
    onViewReceipt: (Sale) -> Unit,
    onOpenQrScanner: () -> Unit = {},
    onNavigateRoute: (String) -> Unit = {},
    onRefreshDashboard: () -> Unit = {}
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
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.primary,
                tonalElevation = 2.dp
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val bizLogo = state.activeBusiness?.logoBase64.orEmpty()
                        val bizLogoUrl = state.activeBusiness?.logoUrl.orEmpty()
                        if (bizLogo.isNotBlank() || bizLogoUrl.isNotBlank()) {
                            BusinessLogoBadge(
                                logoBase64 = bizLogo,
                                businessName = state.activeBusiness?.name ?: "Universal POS",
                                logoUrl = bizLogoUrl,
                                sizeDp = 46.dp
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = state.activeBusiness?.name ?: "Universal POS",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${state.activeBranch?.name ?: "Main Branch"} · $currency",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.82f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalIconButton(
                                onClick = onRefreshDashboard,
                                enabled = !state.isDashboardRefreshing,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("dashboard_refresh_firestore_button"),
                                colors = androidx.compose.material3.IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f),
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                    disabledContentColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.6f)
                                )
                            ) {
                                if (state.isDashboardRefreshing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Icon(
                                        Icons.Filled.Sync,
                                        contentDescription = "Refresh dashboard from Firestore",
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            FilledTonalIconButton(
                                onClick = onOpenQrScanner,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("dashboard_scan_qr_button"),
                                colors = androidx.compose.material3.IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f),
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Icon(
                                    Icons.Filled.QrCodeScanner,
                                    contentDescription = "Scan QR or barcode",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Button(
                                onClick = onNavigateToPos,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("dashboard_open_pos_button"),
                                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.onPrimary,
                                    contentColor = MaterialTheme.colorScheme.primary
                                )
                            ) {
                                Icon(Icons.Filled.PointOfSale, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.pos)
                            }
                        }
                    }
                }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_core_overview_grid"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionHeading("Performance snapshot", "Daily sales, total transactions & stock health")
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
                    val totalLowStockCount = metrics.lowStockProducts.size + metrics.outOfStockProducts.size
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        maxItemsInEachRow = columns
                    ) {
                        KpiCard(
                            title = strings.todaySales,
                            value = MoneyFormatter.format(metrics.todaySalesMinor, currency),
                            icon = Icons.AutoMirrored.Filled.TrendingUp,
                            accent = posColors.success,
                            modifier = Modifier.weight(1f).testTag("dashboard_kpi_daily_sales")
                        )
                        KpiCard(
                            title = strings.transactions,
                            value = "${metrics.transactionCount} (${metrics.todayTransactionCount} today)",
                            icon = Icons.AutoMirrored.Filled.ReceiptLong,
                            accent = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.weight(1f).testTag("dashboard_kpi_total_transactions")
                        )
                        KpiCard(
                            title = strings.lowStockAlerts,
                            value = "$totalLowStockCount (${metrics.lowStockProducts.size} low · ${metrics.outOfStockProducts.size} out)",
                            icon = Icons.Filled.WarningAmber,
                            accent = if (metrics.outOfStockProducts.isNotEmpty()) posColors.danger else posColors.warning,
                            modifier = Modifier.weight(1f).testTag("dashboard_kpi_low_stock_alerts")
                        )
                        KpiCard(
                            title = strings.netProfit,
                            value = MoneyFormatter.format(metrics.netProfitMinor, currency),
                            icon = Icons.Filled.Storefront,
                            accent = if (metrics.netProfitMinor >= 0) posColors.success else posColors.danger,
                            modifier = Modifier.weight(1f)
                        )
                        if (showAllKpis) {
                            KpiCard(strings.monthSales, MoneyFormatter.format(metrics.monthSalesMinor, currency), Icons.Filled.AttachMoney, posColors.accentBlue, Modifier.weight(1f))
                            KpiCard(strings.grossProfit, MoneyFormatter.format(metrics.grossProfitMinor, currency), Icons.AutoMirrored.Filled.TrendingUp, posColors.success, Modifier.weight(1f))
                            KpiCard(strings.expenses, MoneyFormatter.format(metrics.totalExpensesMinor, currency), Icons.AutoMirrored.Filled.TrendingDown, posColors.warning, Modifier.weight(1f))
                            KpiCard(strings.inventoryValuation, MoneyFormatter.format(metrics.inventoryValuationMinor, currency), Icons.Filled.Inventory2, MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        item {
            val receivablesDue = metrics.receivablesMinor
            val payablesDue = metrics.payablesMinor
            val isSw = state.language == "sw"
            val momSign = if (metrics.momGrowthPercent >= 0.0) "+" else ""
            val momText = if (metrics.prevMonthSalesMinor == 0L && metrics.monthSalesMinor == 0L) {
                ""
            } else {
                "$momSign${metrics.momGrowthPercent.roundToInt()}% MoM"
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Card(
                        onClick = { onNavigateRoute("CRM_SUPPLY") },
                        modifier = Modifier.weight(1f).testTag("dashboard_you_will_get_card"),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = posColors.successContainer.copy(alpha = 0.72f)),
                        border = BorderStroke(1.dp, posColors.success.copy(alpha = 0.25f))
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(if (isSw) "Utapokea (Madeni)" else "You'll Get", style = MaterialTheme.typography.labelMedium, color = posColors.success, fontWeight = FontWeight.SemiBold)
                            Text(MoneyFormatter.format(receivablesDue, currency), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = posColors.success, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (isSw) "Kutoka kwa wateja" else "Customer receivables", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                        }
                    }
                    Card(
                        onClick = { onNavigateRoute("CRM_SUPPLY") },
                        modifier = Modifier.weight(1f).testTag("dashboard_you_will_give_card"),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = posColors.warningContainer.copy(alpha = 0.72f)),
                        border = BorderStroke(1.dp, posColors.warning.copy(alpha = 0.25f))
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(if (isSw) "Utalipa (Madeni)" else "You'll Give", style = MaterialTheme.typography.labelMedium, color = posColors.warning, fontWeight = FontWeight.SemiBold)
                            Text(MoneyFormatter.format(payablesDue, currency), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = posColors.warning, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (isSw) "Kwa wasambazaji" else "Supplier payables", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                        }
                    }
                }

                // Current month sales + MoM growth comparison banner
                Card(
                    modifier = Modifier.fillMaxWidth().testTag("dashboard_month_sales_overview_card"),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, posColors.border)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(if (isSw) "Mauzo ya Mwezi Huu" else "Sales Overview (This Month)", style = MaterialTheme.typography.labelMedium, color = posColors.mutedText)
                            Text(MoneyFormatter.format(metrics.monthSalesMinor, currency), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text("Prev month: ${MoneyFormatter.format(metrics.prevMonthSalesMinor, currency)}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (metrics.momGrowthPercent >= 0.0) posColors.successContainer else posColors.dangerContainer
                        ) {
                            Text(
                                text = momText,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (metrics.momGrowthPercent >= 0.0) posColors.success else posColors.danger,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        item {
            val isSw = state.language == "sw"
            val totalExp = metrics.monthExpensesTotalMinor
            Card(
                modifier = Modifier.fillMaxWidth().testTag("dashboard_month_expenses_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, posColors.border)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        SectionHeading(
                            if (isSw) "Matumizi ya Mwezi Huu" else "Expenses This Month",
                            if (isSw) "Mgawanyo kwa makundi" else "Category breakdown"
                        )
                        Text(MoneyFormatter.format(totalExp, currency), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = posColors.warning)
                    }
                    if (metrics.monthExpensesByCategory.isEmpty()) {
                        EmptyState(if (isSw) "Hakuna matumizi mwezi huu" else "No expenses recorded this month", "Expenses entered will summarize by category here.")
                    } else {
                        metrics.monthExpensesByCategory.take(5).forEach { (cat, amt) ->
                            val frac = if (totalExp > 0L) (amt.toFloat() / totalExp.toFloat()).coerceIn(0f, 1f) else 0f
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(cat, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                    Text(MoneyFormatter.format(amt, currency), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                }
                                androidx.compose.material3.LinearProgressIndicator(
                                    progress = { frac },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                    TextButton(
                        onClick = { onNavigateRoute("FINANCE:EXPENSES") },
                        modifier = Modifier.testTag("dashboard_open_expenses_button")
                    ) {
                        Text(if (isSw) "Fungua matumizi" else "Manage expenses")
                    }
                }
            }
        }

        item {
            val isSw = state.language == "sw"
            Card(
                modifier = Modifier.fillMaxWidth().testTag("dashboard_most_used_reports_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, posColors.border)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeading(
                        if (isSw) "Ripoti Zinazotumika Zaidi" else "Most Used Reports",
                        if (isSw) "Fungua muhtasari wa fedha moja kwa moja" else "Quick jump to Sales, Purchases, Balance Sheet & P&L"
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { onNavigateRoute("REPORTS:SALE_SUMMARY") },
                            modifier = Modifier.testTag("dashboard_report_sales")
                        ) { Text(if (isSw) "Ripoti ya Mauzo" else "Sales Report") }
                        FilledTonalButton(
                            onClick = { onNavigateRoute("REPORTS:PURCHASE_SUMMARY") },
                            modifier = Modifier.testTag("dashboard_report_purchases")
                        ) { Text(if (isSw) "Ripoti ya Manunuzi" else "Purchase Report") }
                        FilledTonalButton(
                            onClick = { onNavigateRoute("REPORTS:BALANCE_SHEET") },
                            modifier = Modifier.testTag("dashboard_report_balance_sheet")
                        ) { Text(if (isSw) "Mizania" else "Balance Sheet") }
                        FilledTonalButton(
                            onClick = { onNavigateRoute("REPORTS:PROFIT_AND_LOSS") },
                            modifier = Modifier.testTag("dashboard_report_pnl")
                        ) { Text(if (isSw) "Faida na Hasara" else "Profit & Loss") }
                    }
                }
            }
        }

        item {
            val pendingCheques = suiteState.chequeEntries.count { it.status == "PENDING" }
            val pendingOrders = suiteState.storeOrders.count { it.status in setOf("NEW", "CONFIRMED", "PACKING") }
            val isSw = state.language == "sw"
            Card(
                modifier = Modifier.fillMaxWidth().testTag("dashboard_business_pulse_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = androidx.compose.foundation.BorderStroke(1.dp, posColors.border)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeading(
                        if (isSw) "Moduli za Haraka" else "Business Pulse & Quick Modules",
                        "$pendingCheques pending cheques · $pendingOrders online orders"
                    )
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
                        FilledTonalButton(
                            onClick = { onNavigateRoute("SERVICE_ORDERS") },
                            modifier = Modifier.testTag("dashboard_quick_service_orders")
                        ) {
                            Text(if (isSw) "Oda za huduma" else "Service Orders")
                        }
                        FilledTonalButton(
                            onClick = { onNavigateToPos() },
                            modifier = Modifier.testTag("dashboard_quick_new_sale")
                        ) {
                            Text(if (isSw) "Mauzo mapya" else "New sale")
                        }
                    }
                }
            }
        }

        item {
            DailySalesTrend30DayCard(
                thirtyDayPoints = metrics.thirtyDayTrend.ifEmpty { metrics.sevenDayTrend },
                sevenDayPoints = metrics.sevenDayTrend,
                currency = currency,
                isSw = state.language == "sw"
            )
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
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, LocalPosColors.current.border)
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(title, style = MaterialTheme.typography.bodySmall, color = LocalPosColors.current.mutedText, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Surface(shape = RoundedCornerShape(12.dp), color = accent.copy(alpha = 0.11f), modifier = Modifier.size(36.dp)) {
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

private enum class TrendMetricMode(val labelEn: String, val labelSw: String) {
    REVENUE("Revenue", "Mapato"),
    PROFIT("Gross Profit", "Faida Ghafi"),
    ORDERS("Orders", "Oda")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DailySalesTrend30DayCard(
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

            // 30d / 7d summary KPIs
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

            // Interactive Canvas: daily bars + 7-day moving average smooth line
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

                    // Subtle horizontal dashed gridlines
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

                    // Daily bars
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

                    // 7-day moving average smooth curve + gradient fill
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

                // Sparse X-axis labels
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
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = valueColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}


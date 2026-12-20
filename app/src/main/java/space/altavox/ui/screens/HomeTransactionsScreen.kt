package space.altavox.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.altavox.data.security.PosLocalPreferences
import space.altavox.data.security.PosPreferencesStore
import space.altavox.domain.finance.HomeTxDateRange
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Expense
import space.altavox.domain.model.PurchaseOrder
import space.altavox.domain.model.Sale
import space.altavox.domain.model.Supplier
import space.altavox.ui.BusinessSuiteUiState
import space.altavox.ui.PosUiState
import space.altavox.ui.PosViewModel
import space.altavox.ui.components.PurchaseReceiptConfirmationDialog
import space.altavox.ui.export.InvoiceShareFormat
import space.altavox.ui.export.ReceiptAndExportHelper
import space.altavox.ui.export.UniversalInvoiceTemplateStyle
import space.altavox.ui.hardware.rememberSeamlessReceiptPrinter
import space.altavox.domain.finance.DashboardDisplayHelper
import space.altavox.ui.components.PrivacyBalanceToggleButton
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import java.text.SimpleDateFormat
import java.time.ZoneId
import java.util.Date
import java.util.Locale

private enum class HomeTxFilter(val label: String) {
    ALL("All"),
    SALE("Sales"),
    PURCHASE("Purchases"),
    EXPENSE("Expenses"),
    OVERDUE("Overdue")
}

internal enum class HomeTxPaymentFilter(val label: String) {
    ALL("Any payment"),
    PAID("Paid"),
    PARTIAL("Partial"),
    UNPAID("Unpaid")
}

internal fun saleMatchesPaymentFilter(sale: Sale, balanceDueMinor: Long, filter: HomeTxPaymentFilter): Boolean = when (filter) {
    HomeTxPaymentFilter.ALL -> true
    HomeTxPaymentFilter.PAID -> !sale.status.equals("VOIDED", true) && balanceDueMinor <= 0L
    HomeTxPaymentFilter.PARTIAL -> !sale.status.equals("VOIDED", true) && balanceDueMinor > 0L && sale.paidMinor > 0L
    HomeTxPaymentFilter.UNPAID -> !sale.status.equals("VOIDED", true) && balanceDueMinor > 0L && sale.paidMinor <= 0L
}

internal fun purchaseMatchesPaymentFilter(purchase: PurchaseOrder, filter: HomeTxPaymentFilter): Boolean = when (filter) {
    HomeTxPaymentFilter.ALL -> true
    HomeTxPaymentFilter.PAID -> purchase.balanceMinor <= 0L
    HomeTxPaymentFilter.PARTIAL -> purchase.balanceMinor > 0L && purchase.balanceMinor < purchase.totalCostMinor
    HomeTxPaymentFilter.UNPAID -> purchase.balanceMinor > 0L && purchase.balanceMinor >= purchase.totalCostMinor
}

private sealed class UnifiedTxRow(val sortSeconds: Long) {
    data class SaleRow(val sale: Sale, val balanceDueMinor: Long, val isOverdue: Boolean) :
        UnifiedTxRow(sale.createdAt?.seconds ?: 0L)

    data class PurchaseRow(val po: PurchaseOrder, val isOverdue: Boolean) :
        UnifiedTxRow(po.createdAt?.seconds ?: 0L)

    data class ExpenseRow(val expense: Expense) :
        UnifiedTxRow(expense.createdAt?.seconds ?: 0L)
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun HomeTransactionsScreen(
    state: PosUiState,
    suiteState: BusinessSuiteUiState,
    viewModel: PosViewModel,
    onNavigateToPos: () -> Unit,
    onNavigateRoute: (String) -> Unit,
    prefs: PosLocalPreferences = PosLocalPreferences(),
    prefsStore: PosPreferencesStore? = null
) {
    val context = LocalContext.current
    val posColors = LocalPosColors.current
    val biz = state.activeBusiness
    val currency = biz?.currency ?: "TZS"
    val tz = biz?.timezone ?: "Africa/Dar_es_Salaam"
    val dateFormat = biz?.dateFormat ?: "DD/MM/YYYY"
    val timeFormat = biz?.timeFormat ?: "24H"
    val todayIso = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    var actionSaleTarget by remember { mutableStateOf<Sale?>(null) }
    var actionExpenseTarget by remember { mutableStateOf<Expense?>(null) }
    val printerController = rememberSeamlessReceiptPrinter(
        preferredPrinterAddress = prefs.preferredPrinterAddress,
        preferredPrinterName = prefs.preferredPrinterName,
        prefsStore = prefsStore
    )

    val haptic = LocalHapticFeedback.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var dateRange by remember { mutableStateOf(HomeTxDateRange.ALL) }
    var typeFilter by remember { mutableStateOf(HomeTxFilter.ALL) }
    var paymentFilter by remember { mutableStateOf(HomeTxPaymentFilter.ALL) }
    var showAddTxMenu by remember { mutableStateOf(false) }
    var showExpenseDialog by remember { mutableStateOf(false) }
    var paymentPromptSale by remember { mutableStateOf<Sale?>(null) }
    var paymentPromptPurchase by remember { mutableStateOf<PurchaseOrder?>(null) }
    var refundPromptSale by remember { mutableStateOf<Sale?>(null) }

    val unifiedRows = remember(state.sales, state.purchases, state.expenses, todayIso) {
        val saleRows = state.sales.map { s ->
            val unpaid = (s.totalMinor - s.paidMinor).coerceAtLeast(s.dueAmountMinor).coerceAtLeast(0L)
            val overdue = s.status != "VOIDED" && s.dueDateIso.isNotBlank() && s.dueDateIso < todayIso && unpaid > 0L
            UnifiedTxRow.SaleRow(s, unpaid, overdue)
        }
        val poRows = state.purchases.map { po ->
            val overdue = po.dueDateIso.isNotBlank() && po.dueDateIso < todayIso && po.balanceMinor > 0L
            UnifiedTxRow.PurchaseRow(po, overdue)
        }
        val expRows = state.expenses.map { UnifiedTxRow.ExpenseRow(it) }
        (saleRows + poRows + expRows).sortedByDescending { it.sortSeconds }
    }

    val zoneId = remember(tz) { runCatching { ZoneId.of(tz) }.getOrElse { ZoneId.systemDefault() } }
    val dateScopedRows = remember(unifiedRows, dateRange, zoneId) {
        if (dateRange == HomeTxDateRange.ALL) unifiedRows
        else {
            val nowMs = System.currentTimeMillis()
            unifiedRows.filter { dateRange.matches(it.sortSeconds, nowMs, zoneId) }
        }
    }

    val reportableSales = remember(dateScopedRows) {
        dateScopedRows.mapNotNull { (it as? UnifiedTxRow.SaleRow)?.sale }
            .filterNot { it.status.equals("VOIDED", ignoreCase = true) }
    }
    val scopedExpenses = remember(dateScopedRows) {
        dateScopedRows.mapNotNull { (it as? UnifiedTxRow.ExpenseRow)?.expense }
    }
    val grossSalesMinor = remember(reportableSales) { reportableSales.sumOf { it.totalMinor.coerceAtLeast(0L) } }
    val expensesMinor = remember(scopedExpenses) { scopedExpenses.sumOf { it.amountMinor.coerceAtLeast(0L) } }
    val netCashMinor = grossSalesMinor - expensesMinor
    val receivableMinor = remember(reportableSales) {
        reportableSales.sumOf { (it.totalMinor - it.paidMinor).coerceAtLeast(it.dueAmountMinor).coerceAtLeast(0L) }
    }
    val receivableCount = remember(reportableSales) {
        reportableSales.count { (it.totalMinor - it.paidMinor).coerceAtLeast(it.dueAmountMinor) > 0L }
    }

    val filteredRows = remember(dateScopedRows, searchQuery, typeFilter, paymentFilter, currency) {
        val q = searchQuery.trim()
        dateScopedRows.filter { row ->
            val matchesType = when (typeFilter) {
                HomeTxFilter.ALL -> true
                HomeTxFilter.SALE -> row is UnifiedTxRow.SaleRow
                HomeTxFilter.PURCHASE -> row is UnifiedTxRow.PurchaseRow
                HomeTxFilter.EXPENSE -> row is UnifiedTxRow.ExpenseRow
                HomeTxFilter.OVERDUE -> (row is UnifiedTxRow.SaleRow && row.isOverdue) ||
                    (row is UnifiedTxRow.PurchaseRow && row.isOverdue)
            }
            if (!matchesType) return@filter false

            val matchesPayment = when (row) {
                is UnifiedTxRow.SaleRow -> saleMatchesPaymentFilter(row.sale, row.balanceDueMinor, paymentFilter)
                is UnifiedTxRow.PurchaseRow -> purchaseMatchesPaymentFilter(row.po, paymentFilter)
                is UnifiedTxRow.ExpenseRow -> paymentFilter == HomeTxPaymentFilter.ALL
            }
            if (!matchesPayment) return@filter false
            if (q.isBlank()) return@filter true
            when (row) {
                is UnifiedTxRow.SaleRow -> {
                    val s = row.sale
                    s.id.contains(q, true) || s.receiptNumber.contains(q, true) ||
                        s.customerName.contains(q, true) || s.customerPhone.contains(q, true) ||
                        s.cashierName.contains(q, true) || s.paymentSummary.contains(q, true) ||
                        s.status.contains(q, true) || s.syncStatus.contains(q, true) ||
                        s.totalMinor.toString().contains(q, true) ||
                        MoneyFormatter.format(s.totalMinor, currency).contains(q, true)
                }
                is UnifiedTxRow.PurchaseRow -> {
                    val p = row.po
                    p.id.contains(q, true) || p.poNumber.contains(q, true) ||
                        p.supplierName.contains(q, true) || p.invoiceNumber.contains(q, true) ||
                        p.status.contains(q, true) || p.totalCostMinor.toString().contains(q, true) ||
                        MoneyFormatter.format(p.totalCostMinor, currency).contains(q, true)
                }
                is UnifiedTxRow.ExpenseRow -> {
                    val e = row.expense
                    e.id.contains(q, true) || e.title.contains(q, true) ||
                        e.category.contains(q, true) || e.firmName.contains(q, true) ||
                        e.expenseNumber.contains(q, true) || e.paymentMethod.contains(q, true) ||
                        e.amountMinor.toString().contains(q, true) ||
                        MoneyFormatter.format(e.amountMinor, currency).contains(q, true)
                }
            }
        }
    }

    val sw = state.language == "sw"
    val scope = rememberCoroutineScope()
    var localHideOverride by remember(prefs.hideFinancialAmounts) { mutableStateOf<Boolean?>(null) }
    val hideAmounts = localHideOverride ?: prefs.hideFinancialAmounts
    fun displayMoney(amountMinor: Long): String =
        DashboardDisplayHelper.maskIfHidden(MoneyFormatter.format(amountMinor, currency), hideAmounts)

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
            SecondaryTabRow(selectedTabIndex = selectedTab, modifier = Modifier.weight(1f)) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedTab = 0
                    },
                    text = { Text(if (sw) "Miamala" else "Transaction Details") },
                    modifier = Modifier.testTag("home_tab_transactions")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedTab = 1
                    },
                    text = { Text(if (sw) "Wateja & Wauzaji" else "Party Details") },
                    modifier = Modifier.testTag("home_tab_parties")
                )
            }
            PrivacyBalanceToggleButton(
                hidden = hideAmounts,
                isSw = sw,
                onToggle = {
                    val next = !hideAmounts
                    localHideOverride = next
                    if (prefsStore != null) {
                        scope.launch { prefsStore.setHideFinancialAmounts(next) }
                    }
                },
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                tag = "home_privacy_toggle_button",
                modifier = Modifier.padding(end = 6.dp)
            )
            }

            // Quick Links Bar
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    QuickActionTile(
                        label = if (sw) "Ongeza Muamala" else "Add Transaction",
                        icon = Icons.Filled.Add,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        tag = "home_quick_add_tx"
                    ) { showAddTxMenu = true }
                }
                item {
                    QuickActionTile(
                        label = if (sw) "Ripoti ya Mauzo" else "Sale Report",
                        icon = Icons.Filled.Assessment,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        tag = "home_quick_sale_report"
                    ) { onNavigateRoute("REPORTS") }
                }
                item {
                    QuickActionTile(
                        label = if (sw) "Mipangilio" else "Settings",
                        icon = Icons.Filled.Settings,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        tag = "home_quick_tx_settings"
                    ) { onNavigateRoute("SETTINGS") }
                }
                item {
                    QuickActionTile(
                        label = if (sw) "Onyesha Yote" else "Show All",
                        icon = Icons.Filled.ViewList,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        tag = "home_quick_show_all"
                    ) {
                        selectedTab = 0
                        dateRange = HomeTxDateRange.ALL
                        typeFilter = HomeTxFilter.ALL
                        paymentFilter = HomeTxPaymentFilter.ALL
                        searchQuery = ""
                    }
                }
            }

            AnimatedContent(
                targetState = selectedTab,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(100)) },
                label = "home_tab_content"
            ) { currentTab ->
            if (currentTab == 0) {
                Column(modifier = Modifier.fillMaxSize()) {
                // Live, data-derived financial pulse. No demo or synthetic figures.
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        TransactionMetricCard(
                            label = if (sw) "Mauzo ghafi" else "Gross sales",
                            value = displayMoney(grossSalesMinor),
                            detail = if (sw) "ankara ${reportableSales.size}" else "${reportableSales.size} invoices",
                            accent = posColors.success,
                            modifier = Modifier.width(156.dp).testTag("home_metric_gross_sales")
                        )
                    }
                    item {
                        TransactionMetricCard(
                            label = if (sw) "Matumizi" else "Expenses",
                            value = displayMoney(expensesMinor),
                            detail = if (sw) "kumbukumbu ${scopedExpenses.size}" else "${scopedExpenses.size} entries",
                            accent = posColors.warning,
                            modifier = Modifier.width(156.dp).testTag("home_metric_expenses")
                        )
                    }
                    item {
                        TransactionMetricCard(
                            label = if (sw) "Salio halisi" else "Net cash",
                            value = displayMoney(netCashMinor),
                            detail = if (netCashMinor >= 0L) (if (sw) "Ziada" else "Surplus") else (if (sw) "Nakisi" else "Deficit"),
                            accent = if (netCashMinor >= 0L) posColors.success else posColors.danger,
                            modifier = Modifier.width(156.dp).testTag("home_metric_net_cash")
                        )
                    }
                    item {
                        TransactionMetricCard(
                            label = if (sw) "Madeni (wateja)" else "Receivable",
                            value = displayMoney(receivableMinor),
                            detail = if (sw) "${receivableCount} wazi" else "$receivableCount open",
                            accent = posColors.accentBlue,
                            modifier = Modifier.width(156.dp).testTag("home_metric_receivables")
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = if (searchQuery.isNotEmpty()) {
                            {
                                IconButton(
                                    onClick = { searchQuery = "" },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("home_tx_search_clear")
                                ) {
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = if (sw) "Futa utafutaji" else "Clear search"
                                    )
                                }
                            }
                        } else null,
                        placeholder = {
                            Text(
                                if (sw) "Tafuta namba ya risiti, mteja, muuzaji au kategoria"
                                else "Search invoice #, party, category or firm"
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("home_tx_search_input"),
                        shape = RoundedCornerShape(16.dp),
                        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = posColors.accentBlue,
                            unfocusedBorderColor = posColors.border
                        )
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(HomeTxDateRange.entries) { range ->
                            FilterChip(
                                selected = dateRange == range,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    dateRange = range
                                },
                                label = { Text(range.label(sw)) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("home_date_filter_${range.name.lowercase()}")
                            )
                        }
                    }
                    val filterCounts = remember(dateScopedRows) {
                        var salesCount = 0
                        var purchaseCount = 0
                        var expenseCount = 0
                        var overdueCount = 0
                        dateScopedRows.forEach { row ->
                            when (row) {
                                is UnifiedTxRow.SaleRow -> {
                                    salesCount++
                                    if (row.isOverdue) overdueCount++
                                }
                                is UnifiedTxRow.PurchaseRow -> {
                                    purchaseCount++
                                    if (row.isOverdue) overdueCount++
                                }
                                is UnifiedTxRow.ExpenseRow -> expenseCount++
                            }
                        }
                        mapOf(
                            HomeTxFilter.ALL to dateScopedRows.size,
                            HomeTxFilter.SALE to salesCount,
                            HomeTxFilter.PURCHASE to purchaseCount,
                            HomeTxFilter.EXPENSE to expenseCount,
                            HomeTxFilter.OVERDUE to overdueCount
                        )
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(HomeTxFilter.entries) { f ->
                            val chipCount = filterCounts[f] ?: 0
                            val chipLabel = if (sw) {
                                when (f) {
                                    HomeTxFilter.ALL -> "Zote"
                                    HomeTxFilter.SALE -> "Mauzo"
                                    HomeTxFilter.PURCHASE -> "Manunuzi"
                                    HomeTxFilter.EXPENSE -> "Matumizi"
                                    HomeTxFilter.OVERDUE -> "Yaliyopitwa"
                                }
                            } else f.label
                            FilterChip(
                                selected = typeFilter == f,
                                onClick = { typeFilter = f },
                                label = { Text("$chipLabel ($chipCount)") },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("home_filter_${f.name.lowercase()}")
                            )
                        }
                    }
                    val paymentCounts = remember(dateScopedRows) {
                        val payableRows = dateScopedRows.filter {
                            it !is UnifiedTxRow.ExpenseRow &&
                                !(it is UnifiedTxRow.SaleRow && it.sale.status.equals("VOIDED", ignoreCase = true))
                        }
                        mapOf(
                            HomeTxPaymentFilter.ALL to payableRows.size,
                            HomeTxPaymentFilter.PAID to payableRows.count {
                                when (it) {
                                    is UnifiedTxRow.SaleRow -> saleMatchesPaymentFilter(it.sale, it.balanceDueMinor, HomeTxPaymentFilter.PAID)
                                    is UnifiedTxRow.PurchaseRow -> purchaseMatchesPaymentFilter(it.po, HomeTxPaymentFilter.PAID)
                                    is UnifiedTxRow.ExpenseRow -> false
                                }
                            },
                            HomeTxPaymentFilter.PARTIAL to payableRows.count {
                                when (it) {
                                    is UnifiedTxRow.SaleRow -> saleMatchesPaymentFilter(it.sale, it.balanceDueMinor, HomeTxPaymentFilter.PARTIAL)
                                    is UnifiedTxRow.PurchaseRow -> purchaseMatchesPaymentFilter(it.po, HomeTxPaymentFilter.PARTIAL)
                                    is UnifiedTxRow.ExpenseRow -> false
                                }
                            },
                            HomeTxPaymentFilter.UNPAID to payableRows.count {
                                when (it) {
                                    is UnifiedTxRow.SaleRow -> saleMatchesPaymentFilter(it.sale, it.balanceDueMinor, HomeTxPaymentFilter.UNPAID)
                                    is UnifiedTxRow.PurchaseRow -> purchaseMatchesPaymentFilter(it.po, HomeTxPaymentFilter.UNPAID)
                                    is UnifiedTxRow.ExpenseRow -> false
                                }
                            }
                        )
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(HomeTxPaymentFilter.entries) { f ->
                            val payLabel = if (sw) {
                                when (f) {
                                    HomeTxPaymentFilter.ALL -> "Malipo yote"
                                    HomeTxPaymentFilter.PAID -> "Yamelipwa"
                                    HomeTxPaymentFilter.PARTIAL -> "Sehemu"
                                    HomeTxPaymentFilter.UNPAID -> "Hayajalipwa"
                                }
                            } else f.label
                            FilterChip(
                                selected = paymentFilter == f,
                                onClick = { paymentFilter = f },
                                label = { Text("$payLabel (${paymentCounts[f] ?: 0})") },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("home_payment_filter_${f.name.lowercase()}")
                            )
                        }
                    }
                }

                PullToRefreshBox(
                    isRefreshing = state.isDashboardRefreshing,
                    onRefresh = { viewModel.refreshDashboardFromFirestore() },
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (state.incomingInvitations.isNotEmpty()) {
                        item(key = "incoming_staff_invitations_card") {
                            val sw = state.language == "sw"
                            Card(
                                modifier = Modifier.fillMaxWidth().testTag("home_incoming_invitations_card"),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = if (sw) {
                                            "Mialiko ya Biashara (${state.incomingInvitations.size})"
                                        } else {
                                            "Pending Workspace Invitations (${state.incomingInvitations.size})"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    state.incomingInvitations.forEach { inv ->
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(1.dp, posColors.border),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Text(inv.businessName.ifBlank { inv.businessId }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                                    Text(
                                                        if (sw) "Nafasi: ${inv.role} · Kutoka kwa ${inv.invitedByName}" else "Role: ${inv.role} · Invited by ${inv.invitedByName}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = posColors.mutedText
                                                    )
                                                }
                                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    OutlinedButton(
                                                        onClick = { viewModel.declineIncomingInvitation(inv) },
                                                        modifier = Modifier.testTag("decline_invite_${inv.id}")
                                                    ) {
                                                        Text(if (sw) "Kataa" else "Decline")
                                                    }
                                                    Button(
                                                        onClick = { viewModel.acceptIncomingInvitation(inv) },
                                                        modifier = Modifier.testTag("accept_invite_${inv.id}")
                                                    ) {
                                                        Text(if (sw) "Kubali" else "Accept")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (filteredRows.isEmpty()) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, posColors.border)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(22.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.AutoMirrored.Filled.ReceiptLong,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                    }
                                    Text("No matching transactions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        "Tap Add New Sale below or Add Transaction above to record an invoice, purchase, expense, or payment.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = posColors.mutedText,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                    )
                                }
                            }
                        }
                    } else {
                        items(filteredRows) { row ->
                            when (row) {
                                is UnifiedTxRow.SaleRow -> SaleTransactionCard(
                                    sale = row.sale,
                                    balanceDueMinor = row.balanceDueMinor,
                                    isOverdue = row.isOverdue,
                                    currency = currency,
                                    timezone = tz,
                                    dateFormat = dateFormat,
                                    timeFormat = timeFormat,
                                    onViewReceipt = { viewModel.showReceiptPreview(row.sale) },
                                    onPrint = {
                                        if (biz != null) {
                                            printerController.printSale(
                                                business = biz,
                                                branch = state.activeBranch,
                                                sale = row.sale,
                                                fallbackStyle = UniversalInvoiceTemplateStyle.fromCode(biz.invoiceTemplateStyle),
                                                isA4Fallback = true
                                            )
                                        }
                                    },
                                    defaultTemplateCode = biz?.invoiceTemplateStyle.orEmpty(),
                                    isSwahili = state.language == "sw",
                                    onShareInvoice = { format, templateStyle ->
                                        if (biz != null) {
                                            ReceiptAndExportHelper.shareInvoiceFile(
                                                context = context,
                                                business = biz,
                                                branch = state.activeBranch,
                                                sale = row.sale,
                                                format = format,
                                                templateStyle = templateStyle,
                                                customer = state.customers.firstOrNull { it.id == row.sale.customerId },
                                                bankAccounts = suiteState.bankAccounts,
                                                onResult = { result ->
                                                    result.onFailure {
                                                        viewModel.notify("Invoice sharing failed: ${it.message ?: "Unknown error"}")
                                                    }
                                                }
                                            )
                                        }
                                    },
                                    onRefund = { refundPromptSale = row.sale },
                                    onRecordPayment = { paymentPromptSale = row.sale },
                                    onOpenActionCenter = { actionSaleTarget = row.sale }
                                )
                                is UnifiedTxRow.PurchaseRow -> PurchaseTransactionCard(
                                    po = row.po,
                                    isOverdue = row.isOverdue,
                                    currency = currency,
                                    isSwahili = state.language == "sw",
                                    timezone = tz,
                                    dateFormat = dateFormat,
                                    timeFormat = timeFormat,
                                    onShare = {
                                        val msg = "${biz?.name ?: "Universal POS"} Purchase ${row.po.poNumber}\nSupplier: ${row.po.supplierName}\nTotal: ${MoneyFormatter.format(row.po.totalCostMinor, currency)}\nBalance: ${MoneyFormatter.format(row.po.balanceMinor, currency)}"
                                        ReceiptAndExportHelper.shareWhatsAppOrReminder(context, "", "Purchase ${row.po.poNumber}", msg)
                                    },
                                    onReceiveStock = { viewModel.receivePendingPurchase(row.po) },
                                    onRecordPaymentOut = { paymentPromptPurchase = row.po }
                                )
                                is UnifiedTxRow.ExpenseRow -> ExpenseTransactionCard(
                                    expense = row.expense,
                                    currency = currency,
                                    timezone = tz,
                                    dateFormat = dateFormat,
                                    timeFormat = timeFormat,
                                    onShare = {
                                        val num = row.expense.expenseNumber.ifBlank { row.expense.id.take(8) }
                                        val msg = "${biz?.name ?: "Universal POS"} Expense $num\n${row.expense.title} (${row.expense.category})\nAmount: ${MoneyFormatter.format(row.expense.amountMinor, currency)}"
                                        ReceiptAndExportHelper.shareWhatsAppOrReminder(context, "", "Expense $num", msg)
                                    },
                                    onOpenActionCenter = { actionExpenseTarget = row.expense }
                                )
                            }
                        }
                    }
                }
                }
                }
            } else {
                HomePartyDetailsTab(
                    customers = state.customers,
                    suppliers = state.suppliers,
                    currency = currency,
                    searchQuery = searchQuery,
                    onSearchChange = { searchQuery = it },
                    onOpenPartiesModule = { onNavigateRoute("CRM_SUPPLY") },
                    onRecordPaymentIn = { customer, amt ->
                        viewModel.suite.recordPartyPayment(
                            direction = "IN",
                            partyType = "CUSTOMER",
                            partyId = customer.id,
                            partyName = customer.name,
                            amountMinor = amt,
                            method = "CASH",
                            notes = "Quick collection from Home"
                        )
                    }
                )
            }
            }
        }

        ExtendedFloatingActionButton(
            onClick = onNavigateToPos,
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text("Add New Sale", fontWeight = FontWeight.SemiBold) },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(16.dp)
                .testTag("home_fab_add_new_sale")
        )
    }

    actionSaleTarget?.let { target ->
        val receiptNo = target.receiptNumber.ifBlank { target.id.take(8) }
        val snap = org.json.JSONObject().apply {
            put("id", target.id)
            put("receiptNumber", receiptNo)
            put("customerName", target.customerName)
            put("totalMinor", target.totalMinor)
            put("paidMinor", target.paidMinor)
            put("dueAmountMinor", target.dueAmountMinor)
            put("status", target.status)
            put("paymentSummary", target.paymentSummary)
            put("cashierName", target.cashierName)
            put("itemCount", target.items.size)
        }.toString()
        space.altavox.ui.screens.actions.GenericRecordActionSheetHost(
            recordType = space.altavox.domain.actions.ActionRecordType.SALE,
            recordId = target.id,
            title = "Sale #$receiptNo",
            subtitle = "${target.customerName.ifBlank { "Walk-in" }} • ${MoneyFormatter.format(target.totalMinor, currency)}",
            snapshotJson = snap,
            shareSummaryText = "Sale #$receiptNo\nCustomer: ${target.customerName.ifBlank { "Walk-in" }}\nTotal: ${MoneyFormatter.format(target.totalMinor, currency)}\nStatus: ${target.status}",
            state = state,
            isSw = state.language == "sw",
            onNotify = viewModel::notify,
            onDismiss = { actionSaleTarget = null }
        )
    }

    actionExpenseTarget?.let { target ->
        val expNo = target.expenseNumber.ifBlank { target.id.take(8) }
        val snap = org.json.JSONObject().apply {
            put("id", target.id)
            put("expenseNumber", expNo)
            put("title", target.title)
            put("firmName", target.firmName)
            put("category", target.category)
            put("amountMinor", target.amountMinor)
            put("paymentMethod", target.paymentMethod)
            put("expenseDateIso", target.expenseDateIso)
        }.toString()
        space.altavox.ui.screens.actions.GenericRecordActionSheetHost(
            recordType = space.altavox.domain.actions.ActionRecordType.EXPENSE,
            recordId = target.id,
            title = "Expense #$expNo",
            subtitle = "${target.title} • ${MoneyFormatter.format(target.amountMinor, currency)}",
            snapshotJson = snap,
            shareSummaryText = "Expense #$expNo\n${target.title} (${target.category})\nAmount: ${MoneyFormatter.format(target.amountMinor, currency)}",
            state = state,
            isSw = state.language == "sw",
            onNotify = viewModel::notify,
            onDismiss = { actionExpenseTarget = null }
        )
    }

    if (showAddTxMenu) {
        AlertDialog(
            onDismissRequest = { showAddTxMenu = false },
            title = { Text("Create Transaction") },
            text = {
            Column(modifier = Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { showAddTxMenu = false; onNavigateToPos() },
                        modifier = Modifier.fillMaxWidth().testTag("home_add_tx_sale")
                    ) {
                        Icon(Icons.Filled.PointOfSale, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Sale Invoice")
                    }
                    OutlinedButton(
                        onClick = { showAddTxMenu = false; onNavigateRoute("DOCUMENTS") },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Estimate / Sale Order / Pro-forma")
                    }
                    OutlinedButton(
                        onClick = { showAddTxMenu = false; onNavigateRoute("CRM_SUPPLY") },
                        modifier = Modifier.fillMaxWidth().testTag("home_add_tx_purchase")
                    ) {
                        Icon(Icons.Filled.ShoppingCart, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Purchase Bill / Order")
                    }
                    OutlinedButton(
                        onClick = { showAddTxMenu = false; showExpenseDialog = true },
                        modifier = Modifier.fillMaxWidth().testTag("home_add_tx_expense")
                    ) {
                        Icon(Icons.Filled.Payments, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Business Expense")
                    }
                OutlinedButton(
                    onClick = { showAddTxMenu = false; onNavigateRoute("FINANCE:PAYMENT_IN") },
                    modifier = Modifier.fillMaxWidth().testTag("home_add_tx_payment_in")
                ) {
                    Icon(Icons.Filled.Payments, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(state.strings.paymentIn)
                }
                OutlinedButton(
                    onClick = { showAddTxMenu = false; onNavigateRoute("FINANCE:PAYMENT_OUT") },
                    modifier = Modifier.fillMaxWidth().testTag("home_add_tx_payment_out")
                ) {
                    Icon(Icons.Filled.Payments, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(state.strings.paymentOut)
                }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddTxMenu = false }) { Text("Close") }
            }
        )
    }

    if (showExpenseDialog) {
        ExpenseEntryDialog(
            strings = state.strings,
            currency = currency,
            expensePrefix = biz?.prefixFor("EXPENSE") ?: "EXP",
            categories = biz?.expenseCategories.orEmpty(),
            existingCount = state.expenses.size,
            onAddCategory = { viewModel.addExpenseCategory(it) },
            onDismiss = { showExpenseDialog = false },
            onSubmit = { title, category, amountMinor, method, notes, expNo, dateIso, timeLabel, firm, taxEn, taxMinor, items ->
                viewModel.recordExpense(
                    title = title,
                    category = category,
                    amountMinor = amountMinor,
                    method = method,
                    notes = notes,
                    expenseNumber = expNo,
                    expenseDateIso = dateIso,
                    expenseTimeLabel = timeLabel,
                    firmName = firm,
                    taxEnabled = taxEn,
                    taxMinor = taxMinor,
                    billedItems = items
                )
                showExpenseDialog = false
            }
        )
    }

    refundPromptSale?.let { targetSale ->
        RefundDialog(
            sale = targetSale,
            currency = currency,
            onDismiss = { refundPromptSale = null },
            onConfirm = { amt, reason, isExchange, restoreStock, lines ->
                viewModel.processRefund(targetSale, amt, reason, isExchange, restoreStock, lines)
                refundPromptSale = null
            }
        )
    }

    paymentPromptSale?.let { sale ->
        QuickPartyAmountDialog(
            title = "Payment-In • ${sale.receiptNumber}",
            partyName = sale.customerName.ifBlank { "Customer" },
            defaultMinor = (sale.totalMinor - sale.paidMinor).coerceAtLeast(sale.dueAmountMinor),
            currency = currency,
            onDismiss = { paymentPromptSale = null },
            onConfirm = { amt, method ->
                val targetCust = state.customers.firstOrNull { it.id == sale.customerId }
                if (targetCust != null) {
                    viewModel.suite.recordPartyPayment(
                        direction = "IN",
                        partyType = "CUSTOMER",
                        partyId = targetCust.id,
                        partyName = targetCust.name,
                        amountMinor = amt,
                        method = method,
                        linkedPurchaseId = sale.id,
                        notes = "Invoice ${sale.receiptNumber}",
                        invoiceAllocations = listOf(
                            mapOf(
                                "docId" to sale.id,
                                "receiptNumber" to sale.receiptNumber,
                                "allocatedMinor" to amt
                            )
                        )
                    )
                }
                paymentPromptSale = null
            }
        )
    }

    paymentPromptPurchase?.let { po ->
        QuickPartyAmountDialog(
            title = "Payment-Out • ${po.poNumber}",
            partyName = po.supplierName,
            defaultMinor = po.balanceMinor,
            currency = currency,
            onDismiss = { paymentPromptPurchase = null },
            onConfirm = { amt, method ->
                viewModel.suite.recordPartyPayment(
                    direction = "OUT",
                    partyType = "SUPPLIER",
                    partyId = po.supplierId,
                    partyName = po.supplierName,
                    amountMinor = amt,
                    method = method,
                    linkedPurchaseId = po.id,
                    notes = "PO ${po.poNumber}"
                )
                paymentPromptPurchase = null
            }
        )
    }
}

@Composable
private fun TransactionMetricCard(
    label: String,
    value: String,
    detail: String,
    modifier: Modifier = Modifier,
    accent: Color? = null
) {
    val borderColor = accent?.copy(alpha = 0.28f) ?: LocalPosColors.current.border
    val containerColor = accent?.copy(alpha = 0.08f) ?: MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.62f)
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = accent ?: LocalPosColors.current.mutedText,
                fontWeight = if (accent != null) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1
            )
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(detail, style = MaterialTheme.typography.labelSmall, color = LocalPosColors.current.mutedText, maxLines = 1)
        }
    }
}

@Composable
private fun QuickActionTile(
    label: String,
    icon: ImageVector,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        modifier = Modifier.testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = label, tint = contentColor, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = contentColor)
        }
    }
}

@Composable
private fun TxTypeBadge(label: String, bg: androidx.compose.ui.graphics.Color, fg: androidx.compose.ui.graphics.Color) {
    Surface(shape = RoundedCornerShape(6.dp), color = bg) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SaleTransactionCard(
    sale: Sale,
    balanceDueMinor: Long,
    isOverdue: Boolean,
    currency: String,
    timezone: String,
    dateFormat: String,
    timeFormat: String,
    onViewReceipt: () -> Unit,
    onPrint: () -> Unit,
    defaultTemplateCode: String,
    isSwahili: Boolean,
    onShareInvoice: (InvoiceShareFormat, UniversalInvoiceTemplateStyle) -> Unit,
    onRefund: () -> Unit,
    onRecordPayment: () -> Unit,
    onOpenActionCenter: () -> Unit
) {
    val posColors = LocalPosColors.current
    var showMore by remember { mutableStateOf(false) }
    var showShareFormats by remember { mutableStateOf(false) }
    val defaultTemplateStyle = remember(defaultTemplateCode) {
        UniversalInvoiceTemplateStyle.fromCode(defaultTemplateCode)
    }
    var selectedTemplateStyle by remember(sale.id, defaultTemplateCode) {
        mutableStateOf(defaultTemplateStyle)
    }

    Card(
        modifier = Modifier.fillMaxWidth().testTag("home_sale_card_${sale.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, if (isOverdue) posColors.danger.copy(alpha = 0.45f) else posColors.border)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        sale.customerName.ifBlank { "Walk-in Customer" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${sale.receiptNumber} · ${MoneyFormatter.formatTimestamp(sale.createdAt, timezone, dateFormat, timeFormat)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.mutedText
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    val isVoided = sale.status.equals("VOIDED", ignoreCase = true)
                    TxTypeBadge(
                        label = if (isVoided) "VOIDED" else if (isOverdue) "OVERDUE" else "SALE",
                        bg = if (isVoided) posColors.border else if (isOverdue) posColors.dangerContainer else posColors.successContainer,
                        fg = if (isVoided) posColors.mutedText else if (isOverdue) posColors.danger else posColors.success
                    )
                    val paymentLabel = when {
                        balanceDueMinor <= 0L -> "PAID"
                        sale.paidMinor > 0L -> "PARTIAL"
                        else -> "UNPAID"
                    }
                    val paymentColor = when (paymentLabel) {
                        "PAID" -> posColors.success
                        "PARTIAL" -> posColors.warning
                        else -> posColors.danger
                    }
                    TxTypeBadge(label = paymentLabel, bg = paymentColor.copy(alpha = 0.13f), fg = paymentColor)
                }
            }
            if (sale.dueDateIso.isNotBlank()) {
                Text("Due Date: ${sale.dueDateIso}", style = MaterialTheme.typography.labelSmall, color = if (isOverdue) posColors.danger else posColors.mutedText)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("Total", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                    Text(MoneyFormatter.format(sale.totalMinor, currency), style = MaterialTheme.typography.titleMedium, fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Balance Due", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                    Text(
                        MoneyFormatter.format(balanceDueMinor, currency),
                        style = MaterialTheme.typography.titleSmall,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        color = if (balanceDueMinor > 0L) posColors.danger else posColors.success
                    )
                }
            }
            HorizontalDivider(color = posColors.border)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(sale.paymentSummary.ifBlank { sale.status }, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${sale.items.size} item${if (sale.items.size == 1) "" else "s"}${sale.cashierName.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onPrint) { Icon(Icons.Filled.Print, contentDescription = "Print invoice") }
                    Box {
                        IconButton(onClick = { showMore = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "More options") }
                        DropdownMenu(expanded = showMore, onDismissRequest = { showMore = false }) {
                            DropdownMenuItem(
                                text = { Text("Share receipt") },
                                onClick = {
                                    showMore = false
                                    selectedTemplateStyle = defaultTemplateStyle
                                    showShareFormats = true
                                }
                            )
                            DropdownMenuItem(text = { Text("View Receipt / PDF") }, onClick = { showMore = false; onViewReceipt() })
                            if (balanceDueMinor > 0L && sale.customerId.isNotBlank()) {
                                DropdownMenuItem(text = { Text("Record Payment-In") }, onClick = { showMore = false; onRecordPayment() })
                            }
                            DropdownMenuItem(text = { Text("Return / Credit Note") }, onClick = { showMore = false; onRefund() })
                            DropdownMenuItem(
                                text = { Text(if (isSwahili) "Kituo cha Vitendo & Historia" else "Action Center & Audit") },
                                onClick = { showMore = false; onOpenActionCenter() }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showShareFormats) {
        AlertDialog(
            onDismissRequest = { showShareFormats = false },
            title = { Text(if (isSwahili) "Chagua template ya risiti" else "Choose receipt template") },
            text = {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 440.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(if (isSwahili) "Chagua muonekano wa risiti kwanza" else "Choose the receipt layout first")
                    Text(
                        if (isSwahili) "Gusa muundo wa kuona chini, kisha chagua PDF, PNG au JPG." else "Tap a visual layout below, then choose PDF, PNG or JPG.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalPosColors.current.mutedText
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        UniversalInvoiceTemplateStyle.entries.forEach { style ->
                            TemplateWireframeCard(
                                style = style,
                                selected = selectedTemplateStyle == style,
                                accentColor = MaterialTheme.colorScheme.primary,
                                isSw = isSwahili,
                                onClick = { selectedTemplateStyle = style },
                            )
                        }
                    }
                    Text(if (isSwahili) "Aina ya faili" else "File format", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    InvoiceShareFormat.entries.forEach { format ->
                        OutlinedButton(
                            onClick = {
                                showShareFormats = false
                                onShareInvoice(format, selectedTemplateStyle)
                            },
                            modifier = Modifier.fillMaxWidth().testTag("share_invoice_${format.extension}")
                        ) {
                            Text(when (format) {
                                InvoiceShareFormat.PNG -> "PNG • Image"
                                InvoiceShareFormat.JPG -> "JPG • Image"
                                InvoiceShareFormat.PDF -> "PDF • Document"
                            })
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showShareFormats = false }) { Text(if (isSwahili) "Ghairi" else "Cancel") }
            }
        )
    }
}

@Composable
private fun PurchaseTransactionCard(
    po: PurchaseOrder,
    isOverdue: Boolean,
    currency: String,
    isSwahili: Boolean,
    timezone: String,
    dateFormat: String,
    timeFormat: String,
    onShare: () -> Unit,
    onReceiveStock: () -> Unit,
    onRecordPaymentOut: () -> Unit
) {
    val posColors = LocalPosColors.current
    var showMore by remember { mutableStateOf(false) }
    var showReceiveConfirmation by remember(po.id) { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth().testTag("home_po_card_${po.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, if (isOverdue) posColors.danger.copy(alpha = 0.45f) else posColors.border)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(po.supplierName.ifBlank { "Supplier" }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("${po.poNumber} · ${MoneyFormatter.formatTimestamp(po.createdAt, timezone, dateFormat, timeFormat)}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                }
                TxTypeBadge(
                    label = if (isOverdue) "OVERDUE" else "PURCHASE",
                    bg = if (isOverdue) posColors.dangerContainer else posColors.accentBlueContainer,
                    fg = if (isOverdue) posColors.danger else posColors.accentBlue
                )
            }
            if (po.dueDateIso.isNotBlank()) {
                Text("Due Date: ${po.dueDateIso}", style = MaterialTheme.typography.labelSmall, color = if (isOverdue) posColors.danger else posColors.mutedText)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("Total", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                    Text(MoneyFormatter.format(po.totalCostMinor, currency), style = MaterialTheme.typography.titleMedium, fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Payable Balance", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                    Text(
                        MoneyFormatter.format(po.balanceMinor, currency),
                        style = MaterialTheme.typography.titleSmall,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        color = if (po.balanceMinor > 0L) posColors.warning else posColors.success
                    )
                }
            }
            HorizontalDivider(color = posColors.border)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Status: ${po.status}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                Row {
                    IconButton(onClick = onShare) { Icon(Icons.Filled.Share, contentDescription = "Share purchase") }
                    Box {
                        IconButton(onClick = { showMore = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "More purchase actions") }
                        DropdownMenu(expanded = showMore, onDismissRequest = { showMore = false }) {
                            if (po.status != "RECEIVED" && po.status != "CANCELLED") {
                                DropdownMenuItem(
                                    text = { Text("Receive Goods (GRN)") },
                                    onClick = { showMore = false; showReceiveConfirmation = true }
                                )
                            }
                            if (po.balanceMinor > 0L) {
                                DropdownMenuItem(text = { Text("Record Payment-Out") }, onClick = { showMore = false; onRecordPaymentOut() })
                            }
                        }
                    }
                }
            }
        }
    }

    if (showReceiveConfirmation) {
        PurchaseReceiptConfirmationDialog(
            purchase = po,
            currency = currency,
            isSwahili = isSwahili,
            onDismiss = { showReceiveConfirmation = false },
            onConfirm = {
                showReceiveConfirmation = false
                onReceiveStock()
            }
        )
    }
}

@Composable
private fun ExpenseTransactionCard(
    expense: Expense,
    currency: String,
    timezone: String,
    dateFormat: String,
    timeFormat: String,
    onShare: () -> Unit,
    onOpenActionCenter: () -> Unit
) {
    val posColors = LocalPosColors.current
    val number = expense.expenseNumber.ifBlank { expense.id.take(8).uppercase() }
    val dateText = expense.expenseDateIso.ifBlank { MoneyFormatter.formatTimestamp(expense.createdAt, timezone, dateFormat, timeFormat) }
    Card(
        modifier = Modifier.fillMaxWidth().testTag("home_expense_card_${expense.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, posColors.border)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(expense.firmName.ifBlank { expense.title }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("$number · ${expense.category} · $dateText", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                }
                TxTypeBadge("EXPENSE", posColors.warningContainer, posColors.warning)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(expense.title, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                Text(MoneyFormatter.format(expense.amountMinor, currency), style = MaterialTheme.typography.titleMedium, fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("${expense.paymentMethod}${if (expense.taxEnabled) " · Tax Incl." else ""}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onShare) { Icon(Icons.Filled.Share, contentDescription = "Share expense") }
                    IconButton(
                        onClick = onOpenActionCenter,
                        modifier = Modifier.testTag("expense_action_center_${expense.id}")
                    ) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "Open expense action center")
                    }
                }
            }
        }
    }
}

@Composable
private fun HomePartyDetailsTab(
    customers: List<Customer>,
    suppliers: List<Supplier>,
    currency: String,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onOpenPartiesModule: () -> Unit,
    onRecordPaymentIn: (Customer, Long) -> Unit
) {
    val posColors = LocalPosColors.current
    val q = searchQuery.trim()
    val filteredCustomers = remember(customers, q) {
        customers.filter { q.isBlank() || it.name.contains(q, true) || it.phone.contains(q, true) }
    }
    val filteredSuppliers = remember(suppliers, q) {
        suppliers.filter { q.isBlank() || it.name.contains(q, true) || it.phone.contains(q, true) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    placeholder = { Text("Search customer or supplier") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(onClick = onOpenPartiesModule, modifier = Modifier.testTag("home_open_parties_button")) {
                    Text("Manage")
                }
            }
        }
        item {
            Text("Customers (${filteredCustomers.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
        items(filteredCustomers.take(25)) { cust ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, posColors.border)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(cust.name, fontWeight = FontWeight.SemiBold)
                        Text("${cust.phone.ifBlank { "No phone" }} · ${cust.priceTier}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            MoneyFormatter.format(cust.outstandingBalanceMinor, currency),
                            fontWeight = FontWeight.Bold,
                            color = if (cust.outstandingBalanceMinor > 0L) posColors.success else MaterialTheme.colorScheme.onSurface
                        )
                        if (cust.outstandingBalanceMinor > 0L) {
                            TextButton(onClick = { onRecordPaymentIn(cust, cust.outstandingBalanceMinor) }) {
                                Text("Collect")
                            }
                        }
                    }
                }
            }
        }
        item {
            Spacer(Modifier.height(4.dp))
            Text("Suppliers (${filteredSuppliers.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
        items(filteredSuppliers.take(25)) { sup ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, posColors.border)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(sup.name, fontWeight = FontWeight.SemiBold)
                        Text(sup.phone.ifBlank { "No phone" }, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                    }
                    Text(
                        MoneyFormatter.format(sup.outstandingBalanceMinor, currency),
                        fontWeight = FontWeight.Bold,
                        color = if (sup.outstandingBalanceMinor > 0L) posColors.warning else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickPartyAmountDialog(
    title: String,
    partyName: String,
    defaultMinor: Long,
    currency: String,
    onDismiss: () -> Unit,
    onConfirm: (Long, String) -> Unit
) {
    var amtInput by remember { mutableStateOf(if (defaultMinor > 0L) MoneyFormatter.minorToPlainInput(defaultMinor, currency) else "") }
    var method by remember { mutableStateOf("CASH") }
    val parsed = MoneyFormatter.parseInputToMinor(amtInput, currency)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Party: $partyName", style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = amtInput,
                    onValueChange = { amtInput = it },
                    label = { Text("Amount ($currency)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("CASH", "BANK_TRANSFER", "MPESA").forEach { m ->
                        FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m.replace('_', ' ')) })
                    }
                }
            }
        },
        confirmButton = {
            Button(enabled = parsed > 0L, onClick = { onConfirm(parsed, method) }) { Text("Post Payment") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

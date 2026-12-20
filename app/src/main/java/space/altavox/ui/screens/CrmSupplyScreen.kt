package space.altavox.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AssignmentReturn
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import space.altavox.domain.finance.CatalogAndPartySortHelper
import space.altavox.domain.finance.CustomerDebtEngine
import space.altavox.domain.finance.CustomerFilterOption
import space.altavox.domain.finance.CustomerSortOption
import space.altavox.domain.finance.DashboardDisplayHelper
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.finance.PhoneDialHelper
import space.altavox.domain.model.Customer
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.PurchaseOrder
import space.altavox.domain.model.Supplier
import space.altavox.domain.reports.UniversalReportBuilder
import space.altavox.ui.PosUiState
import space.altavox.ui.PosViewModel
import space.altavox.ui.components.ClearSearchIconButton
import space.altavox.ui.components.ContactPhonePickerIconButton
import space.altavox.ui.components.PrivacyBalanceToggleButton
import space.altavox.ui.components.PurchaseReceiptConfirmationDialog
import space.altavox.ui.components.PosPageHeader
import space.altavox.ui.components.PosStatusBadge
import space.altavox.ui.export.ExcelWorkbookEngine
import space.altavox.ui.export.ReceiptAndExportHelper
import space.altavox.ui.theme.LocalPosColors

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun CrmSupplyScreen(
    state: PosUiState,
    viewModel: PosViewModel,
    hideAmounts: Boolean = false,
    onToggleHideAmounts: ((Boolean) -> Unit)? = null
) {
    val suiteState by viewModel.suite.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var search by remember { mutableStateOf("") }
    var showCustomerDialog by remember { mutableStateOf(false) }
    var editingCustomer by remember { mutableStateOf<Customer?>(null) }
    var deleteCustomerTarget by remember { mutableStateOf<Customer?>(null) }
    var creditPayTarget by remember { mutableStateOf<Customer?>(null) }
    var statementTarget by remember { mutableStateOf<Customer?>(null) }
    var ledgerTarget by remember { mutableStateOf<Customer?>(null) }

    var showSupplierDialog by remember { mutableStateOf(false) }
    var editingSupplier by remember { mutableStateOf<Supplier?>(null) }
    var deleteSupplierTarget by remember { mutableStateOf<Supplier?>(null) }
    var supplierPayTarget by remember { mutableStateOf<Supplier?>(null) }
    var supplierStatementTarget by remember { mutableStateOf<Supplier?>(null) }

    var showPoDialog by remember { mutableStateOf(false) }
    var purchaseSupplierTarget by remember { mutableStateOf<Supplier?>(null) }
    var receivePurchaseTarget by remember { mutableStateOf<PurchaseOrder?>(null) }
    var returnPurchaseTarget by remember { mutableStateOf<PurchaseOrder?>(null) }
    var showRemindersDialog by remember { mutableStateOf(false) }
    var showPartyTransferDialog by remember { mutableStateOf(false) }
    var actionCustomerTarget by remember { mutableStateOf<Customer?>(null) }
    var actionSupplierTarget by remember { mutableStateOf<Supplier?>(null) }

    val currency = state.activeBusiness?.currency ?: "TZS"
    val tz = state.activeBusiness?.timezone ?: "Africa/Dar_es_Salaam"
    val posColors = LocalPosColors.current
    val isSwahili = state.language == "sw"
    val haptic = LocalHapticFeedback.current
    var customerFilter by remember { mutableStateOf(CustomerFilterOption.ALL) }
    var customerSort by remember { mutableStateOf<CustomerSortOption?>(null) }
    var localHideOverride by remember(hideAmounts) { mutableStateOf<Boolean?>(null) }
    val amountsHidden = localHideOverride ?: hideAmounts
    fun displayMoney(amountMinor: Long): String =
        DashboardDisplayHelper.maskIfHidden(MoneyFormatter.format(amountMinor, currency), amountsHidden)

    val partiesExcelLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(ExcelWorkbookEngine.MIME_XLSX)
    ) { uri ->
        if (uri != null) {
            val sheets = ExcelWorkbookEngine.buildPartiesWorkbook(
                business = state.activeBusiness,
                customers = state.customers,
                suppliers = state.suppliers,
                vouchers = suiteState.partyPayments
            )
            ExcelWorkbookEngine.writeWorkbookToUri(context, uri, sheets, business = state.activeBusiness)
                .onSuccess { viewModel.notify("Parties & vouchers exported (.xlsx)") }
                .onFailure { viewModel.notify("Excel export failed: ${it.message}") }
        }
    }

    val partiesCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            val (title, headers, rows) = when (selectedTab) {
                1 -> Triple(
                    "Suppliers Register",
                    listOf("Name", "Phone", "Email", "Address", "Payable Minor"),
                    state.suppliers.map { listOf(it.name, it.phone, it.email, it.address, it.outstandingBalanceMinor.toString()) }
                )
                2 -> Triple(
                    "Purchase Orders",
                    listOf("PO#", "Supplier", "Status", "Total Minor", "Paid Minor"),
                    state.purchases.map { listOf(it.poNumber, it.supplierName, it.status, it.totalCostMinor.toString(), it.paidAmountMinor.toString()) }
                )
                else -> Triple(
                    "Customers Register",
                    listOf("Name", "Phone", "Email", "Price Tier", "Receivable Minor"),
                    state.customers.map { listOf(it.name, it.phone, it.email, it.priceTier, it.outstandingBalanceMinor.toString()) }
                )
            }
            val csv = ReceiptAndExportHelper.buildGenericCsv(title = title, headers = headers, rows = rows)
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
                    ?: error("Unable to open output stream")
            }.onSuccess { viewModel.notify("$title exported (.csv)") }
                .onFailure { viewModel.notify("CSV export failed: ${it.message}") }
        }
    }

    val partiesPdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            val bizName = state.activeBusiness?.name ?: "Universal POS"
            val bizMeta = "Currency: $currency"
            val (title, headers, rows) = when (selectedTab) {
                1 -> Triple(
                    "Suppliers Ledger Summary",
                    listOf("Supplier", "Phone", "Payable ($currency)"),
                    state.suppliers.map { listOf(it.name, it.phone.ifBlank { "-" }, MoneyFormatter.format(it.outstandingBalanceMinor, currency)) }
                )
                2 -> Triple(
                    "Purchase Orders Register",
                    listOf("PO#", "Supplier", "Status", "Total ($currency)"),
                    state.purchases.map { listOf(it.poNumber, it.supplierName, it.status, MoneyFormatter.format(it.totalCostMinor, currency)) }
                )
                else -> Triple(
                    "Customers Receivable Summary",
                    listOf("Customer", "Phone", "Receivable ($currency)"),
                    state.customers.map { listOf(it.name, it.phone.ifBlank { "-" }, MoneyFormatter.format(it.outstandingBalanceMinor, currency)) }
                )
            }
            ReceiptAndExportHelper.writeTabularReportPdfToUri(
                context = context,
                uri = uri,
                businessName = bizName,
                businessMeta = bizMeta,
                title = title,
                subtitle = "${rows.size} records",
                kpis = listOf("Records" to rows.size.toString()),
                headers = headers,
                rows = rows,
                rightAlignedColumns = setOf(headers.lastIndex),
                business = state.activeBusiness
            ).onSuccess { viewModel.notify("$title exported (.pdf)") }
                .onFailure { viewModel.notify("PDF export failed: ${it.message}") }
        }
    }

    val importPartiesLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
            if (selectedTab == 1) {
                val parsed = ExcelWorkbookEngine.parseSuppliersFromSpreadsheetBytes(bytes)
                if (parsed.isNotEmpty()) {
                    viewModel.importSuppliers(parsed)
                    viewModel.notify("Imported ${parsed.size} suppliers")
                } else {
                    viewModel.notify("No valid supplier rows found in file")
                }
            } else {
                val parsed = ExcelWorkbookEngine.parseCustomersFromSpreadsheetBytes(bytes)
                if (parsed.isNotEmpty()) {
                    viewModel.importCustomers(parsed)
                    viewModel.notify("Imported ${parsed.size} customers")
                } else {
                    viewModel.notify("No valid customer rows found in file")
                }
            }
        }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    when (selectedTab) {
                        0 -> { editingCustomer = null; showCustomerDialog = true }
                        1 -> { editingSupplier = null; showSupplierDialog = true }
                        else -> { purchaseSupplierTarget = null; showPoDialog = true }
                    }
                },
                modifier = Modifier.testTag("crm_supply_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Create new record")
            }
        }
    ) { pad ->
        Column(
            modifier = Modifier.fillMaxSize().padding(pad).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PosPageHeader(
                title = state.strings.contacts,
                subtitle = if (isSwahili) "${state.customers.size} wateja • ${state.suppliers.size} wasambazaji" else "${state.customers.size} customers • ${state.suppliers.size} suppliers"
            ) {
                OutlinedButton(
                    onClick = { partiesExcelLauncher.launch("universal_pos_parties_ledger.xlsx") },
                    modifier = Modifier.testTag("crm_export_xlsx_button")
                ) {
                    Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("XLSX")
                }
                OutlinedButton(
                    onClick = { partiesCsvLauncher.launch("universal_pos_parties.csv") },
                    modifier = Modifier.testTag("crm_export_csv_button")
                ) {
                    Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("CSV")
                }
                OutlinedButton(
                    onClick = { partiesPdfLauncher.launch("universal_pos_parties.pdf") },
                    modifier = Modifier.testTag("crm_export_pdf_button")
                ) {
                    Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("PDF")
                }
                if (selectedTab in 0..1) {
                    OutlinedButton(
                        onClick = { importPartiesLauncher.launch(ExcelWorkbookEngine.SPREADSHEET_IMPORT_MIMES) },
                        modifier = Modifier.testTag("crm_import_spreadsheet_button")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isSwahili) "Ingiza" else "Import")
                    }
                }
            }
            val debtorCount = remember(state.customers) {
                state.customers.count { it.outstandingBalanceMinor > 0L || it.isDisputed || it.status == "ON_HOLD" }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SecondaryScrollableTabRow(
                    selectedTabIndex = selectedTab,
                    edgePadding = 0.dp,
                    modifier = Modifier.weight(1f)
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); selectedTab = 0 },
                        text = { Text("${state.strings.customers} (${state.customers.size})", maxLines = 1) },
                        modifier = Modifier.testTag("crm_tab_customers")
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); selectedTab = 1 },
                        text = { Text("${state.strings.suppliers} (${state.suppliers.size})", maxLines = 1) },
                        modifier = Modifier.testTag("crm_tab_suppliers")
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); selectedTab = 2 },
                        text = { Text("${state.strings.purchases} (${state.purchases.size})", maxLines = 1) },
                        modifier = Modifier.testTag("crm_tab_purchases")
                    )
                    Tab(
                        selected = selectedTab == 3,
                        onClick = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); selectedTab = 3 },
                        text = { Text(if (isSwahili) "Madeni ($debtorCount)" else "Debts ($debtorCount)", maxLines = 1) },
                        modifier = Modifier.testTag("crm_tab_debts")
                    )
                }
                PrivacyBalanceToggleButton(
                    hidden = amountsHidden,
                    isSw = isSwahili,
                    onToggle = {
                        val next = !amountsHidden
                        localHideOverride = next
                        onToggleHideAmounts?.invoke(next)
                    },
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    tag = "crm_privacy_toggle_button"
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text(if (isSwahili) "Tafuta jina, simu, PO#..." else "Search name, phone, PO#...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        ClearSearchIconButton(
                            query = search,
                            isSw = isSwahili,
                            onClear = { search = "" },
                            tag = "crm_search_clear_button"
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
                if (selectedTab in 0..1 && (state.customers.isNotEmpty() || state.suppliers.isNotEmpty())) {
                    OutlinedButton(
                        onClick = { showPartyTransferDialog = true },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("open_party_transfer_button")
                    ) {
                        Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isSwahili) "Hamisha" else "Transfer")
                    }
                }
                if (selectedTab == 0) {
                    OutlinedButton(
                        onClick = { showRemindersDialog = true },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("open_reminders_button")
                    ) {
                        Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(state.strings.reminders)
                    }
                }
            }

            PullToRefreshBox(
                isRefreshing = state.isDashboardRefreshing,
                onRefresh = { viewModel.refreshDashboardFromFirestore() },
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
            AnimatedContent(
                targetState = selectedTab,
                modifier = Modifier.fillMaxSize(),
                transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(100)) },
                label = "crm_tab_content"
            ) { activeTab ->
            when (activeTab) {
                0 -> {
                    val filterCounts = remember(state.customers) {
                        CatalogAndPartySortHelper.countCustomersByFilter(state.customers)
                    }
                    val filtered = remember(state.customers, search, customerFilter, customerSort) {
                        val searchMatched = state.customers.filter {
                            search.isBlank() || it.name.contains(search, true) || it.phone.contains(search, true)
                        }
                        val activeSort = customerSort
                        if (activeSort != null) {
                            CatalogAndPartySortHelper.filterAndSortCustomers(searchMatched, customerFilter, activeSort)
                        } else if (customerFilter == CustomerFilterOption.ALL) {
                            searchMatched
                        } else {
                            searchMatched.filter { CatalogAndPartySortHelper.matchesCustomerFilter(it, customerFilter) }
                        }
                    }
                    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CustomerFilterOption.entries.forEach { opt ->
                                val count = filterCounts[opt] ?: 0
                                FilterChip(
                                    selected = customerFilter == opt,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        customerFilter = opt
                                    },
                                    label = { Text("${opt.label(isSwahili)} ($count)", style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("crm_customer_filter_${opt.name.lowercase()}")
                                )
                            }
                            Text(
                                text = "·",
                                style = MaterialTheme.typography.labelMedium,
                                color = posColors.mutedText
                            )
                            CustomerSortOption.entries.forEach { sortOpt ->
                                val selected = customerSort == sortOpt
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        customerSort = if (selected) null else sortOpt
                                    },
                                    label = { Text(sortOpt.label(isSwahili), style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("crm_customer_sort_${sortOpt.name.lowercase()}")
                                )
                            }
                        }
                    val customerIntel = remember(state.customers, state.sales, suiteState.partyPayments, suiteState.promisesToPay) {
                        space.altavox.domain.finance.CustomerIntelligenceEngine.analyze(
                            customers = state.customers,
                            sales = state.sales,
                            partyPayments = suiteState.partyPayments,
                            promises = suiteState.promisesToPay
                        )
                    }
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (state.customers.isNotEmpty()) {
                            item(key = "crm_customer_intelligence_strip") {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.fillMaxWidth().testTag("crm_customer_intelligence_strip")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            if (isSwahili) "VIP: ${customerIntel.vipCount} • Wanaorudia: ${customerIntel.repeatBuyersCount}"
                                            else "VIP: ${customerIntel.vipCount} • Repeat: ${customerIntel.repeatBuyersCount}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            if (isSwahili) "Hatarini/Kimya: ${customerIntel.atRiskOrDormantCount}"
                                            else "At-Risk/Dormant: ${customerIntel.atRiskOrDormantCount}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (customerIntel.atRiskOrDormantCount > 0) posColors.warning else posColors.mutedText
                                        )
                                    }
                                }
                            }
                        }
                        if (filtered.isEmpty()) {
                            item(key = "crm_customers_empty") {
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            if (isSwahili) "Hakuna mteja anayelingana" else "No matching customers",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        if (search.isNotBlank() || customerFilter != CustomerFilterOption.ALL) {
                                            OutlinedButton(
                                                onClick = { search = ""; customerFilter = CustomerFilterOption.ALL },
                                                modifier = Modifier.minimumInteractiveComponentSize().testTag("crm_clear_customer_filters_button")
                                            ) {
                                                Text(if (isSwahili) "Safisha vichujio" else "Clear filters")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        items(filtered, key = { it.id }) { cust ->
                            val ageing = remember(cust, state.sales) {
                                UniversalReportBuilder.computeCustomerAgeing(cust, state.sales)
                            }
                            val intelProfile = customerIntel.profilesByCustomerId[cust.id]
                            val dialNumber = remember(cust.phone) { PhoneDialHelper.sanitizeForDialer(cust.phone) }
                            Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(cust.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                            val phoneLabel = cust.phone.ifBlank { if (isSwahili) "Hakuna simu" else "No phone" }
                                            val tierSuffix = if (isSwahili) "" else " pricing"
                                            Text("$phoneLabel • ${cust.category} • ${cust.priceTier}$tierSuffix", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                        }
                                        Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                                            Text("${cust.loyaltyPoints} pts", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                        }
                                    }
                                    if (intelProfile != null) {
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = if (isSwahili) {
                                                    "${intelProfile.segment.labelSw} • Oda ${intelProfile.totalOrders}"
                                                } else {
                                                    "${intelProfile.segment.labelEn} • ${intelProfile.totalOrders} orders"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = posColors.accentBlue
                                            )
                                            val scoreText = intelProfile.reliabilityScore?.let {
                                                if (isSwahili) "Uaminifu: $it/100" else "Reliability: $it/100"
                                            } ?: if (isSwahili) "Hakuna historia ya mkopo" else "No credit history"
                                            val scoreColor = when {
                                                intelProfile.reliabilityScore == null -> posColors.mutedText
                                                intelProfile.reliabilityScore >= 80 -> posColors.success
                                                intelProfile.reliabilityScore >= 55 -> posColors.warning
                                                else -> posColors.danger
                                            }
                                            Text(scoreText, style = MaterialTheme.typography.labelSmall, color = scoreColor, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(
                                            (if (isSwahili) "Manunuzi: " else "Spent: ") + displayMoney(cust.totalSpentMinor),
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        Text(
                                            text = (if (isSwahili) "Deni: " else "Credit Due: ") + "${displayMoney(cust.outstandingBalanceMinor)} / ${displayMoney(cust.creditLimitMinor)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (cust.outstandingBalanceMinor > 0) posColors.warning else posColors.mutedText
                                        )
                                    }
                                    if (cust.creditLimitMinor > 0L) {
                                        val ratio = (cust.outstandingBalanceMinor.toFloat() / cust.creditLimitMinor.toFloat()).coerceIn(0f, 1f)
                                        val pct = ((cust.outstandingBalanceMinor.toDouble() / cust.creditLimitMinor.toDouble()) * 100.0).toInt()
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            LinearProgressIndicator(
                                                progress = { ratio },
                                                color = if (pct >= 90) posColors.danger else if (pct >= 70) posColors.warning else posColors.accentBlue,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                            Text(
                                                text = if (isSwahili) "Kikomo kilichotumika: $pct%" else "Credit limit utilized: $pct%",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (pct >= 90) posColors.danger else posColors.mutedText
                                            )
                                        }
                                    }
                                    if (cust.outstandingBalanceMinor > 0L) {
                                        Text(
                                            text = (if (isSwahili) "Umri wa deni: " else "Ageing: ") + "0-30d ${displayMoney(ageing.days0To30Minor)} | 31-60d ${displayMoney(ageing.days31To60Minor)} | 61+d ${displayMoney(ageing.days61To90Minor + ageing.days90PlusMinor)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (ageing.days61To90Minor + ageing.days90PlusMinor > 0L) posColors.danger else posColors.warning
                                        )
                                    }
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        IconButton(onClick = { editingCustomer = cust; showCustomerDialog = true }) {
                                            Icon(Icons.Filled.Edit, contentDescription = if (isSwahili) "Hariri mteja" else "Edit customer")
                                        }
                                        IconButton(onClick = { deleteCustomerTarget = cust }) {
                                            Icon(Icons.Filled.Delete, contentDescription = if (isSwahili) "Futa mteja" else "Delete customer", tint = posColors.danger)
                                        }
                                        if (dialNumber.isNotEmpty()) {
                                            IconButton(
                                                onClick = {
                                                    runCatching {
                                                        context.startActivity(
                                                            Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", dialNumber, null))
                                                        )
                                                    }.onFailure {
                                                        viewModel.notify(if (isSwahili) "Haiwezi kufungua kipiga simu." else "Unable to open phone dialer.")
                                                    }
                                                },
                                                modifier = Modifier.minimumInteractiveComponentSize().testTag("crm_call_customer_${cust.id}")
                                            ) {
                                                Icon(
                                                    Icons.Filled.Call,
                                                    contentDescription = if (isSwahili) "Piga simu ${cust.name}" else "Call ${cust.name}",
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    val biz = state.activeBusiness
                                                    val message = if (cust.outstandingBalanceMinor > 0L && biz != null) {
                                                        CustomerDebtEngine.renderReminderMessage(
                                                            business = biz,
                                                            customer = cust,
                                                            amountDueMinor = cust.outstandingBalanceMinor,
                                                            dueDateIso = "",
                                                            invoiceRef = "",
                                                            isSwahili = isSwahili
                                                        )
                                                    } else if (isSwahili) {
                                                        "Habari ${cust.name}, asante kwa kufanya biashara na ${biz?.name ?: "Universal POS"}."
                                                    } else {
                                                        "Hello ${cust.name}, thank you for doing business with ${biz?.name ?: "Universal POS"}."
                                                    }
                                                    ReceiptAndExportHelper.shareWhatsAppOrReminder(
                                                        context = context,
                                                        phone = dialNumber,
                                                        subject = if (isSwahili) "Ujumbe - ${cust.name}" else "Message - ${cust.name}",
                                                        message = message
                                                    )
                                                },
                                                modifier = Modifier.minimumInteractiveComponentSize().testTag("crm_remind_customer_${cust.id}")
                                            ) {
                                                Icon(
                                                    Icons.Filled.Share,
                                                    contentDescription = if (isSwahili) "Tuma ujumbe WhatsApp kwa ${cust.name}" else "Send WhatsApp message to ${cust.name}",
                                                    tint = posColors.success
                                                )
                                            }
                                        }
                                        OutlinedButton(onClick = { statementTarget = cust }) {
                                            Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(if (isSwahili) "Taarifa" else "Statement")
                                        }
                                        OutlinedButton(
                                            onClick = { ledgerTarget = cust },
                                            modifier = Modifier.testTag("open_customer_ledger_${cust.id}")
                                        ) {
                                            Text(if (isSwahili) "Daftari" else "Ledger")
                                        }
                                        if (cust.outstandingBalanceMinor > 0L) {
                                            Button(onClick = { creditPayTarget = cust }) {
                                                Icon(Icons.Filled.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(state.strings.paymentIn)
                                            }
                                        }
                                        IconButton(
                                            onClick = { actionCustomerTarget = cust },
                                            modifier = Modifier.minimumInteractiveComponentSize().testTag("customer_action_center_${cust.id}")
                                        ) {
                                            Icon(Icons.Filled.MoreVert, contentDescription = "Open customer action center")
                                        }
                                    }
                                }
                            }
                        }
                    }
                    }
                }
                1 -> {
                    val filtered = state.suppliers.filter {
                        search.isBlank() || it.name.contains(search, true) || it.contactPerson.contains(search, true) || it.phone.contains(search, true)
                    }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filtered, key = { it.id }) { sup ->
                            val supplierOrders = remember(sup.id, state.purchases) {
                                state.purchases.filter { it.supplierId == sup.id }
                                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
                            }
                            val suppliedProducts = remember(supplierOrders) {
                                supplierOrders.flatMap { order ->
                                    order.items.mapNotNull { item ->
                                        (item["productName"] as? String)?.takeIf { it.isNotBlank() }
                                    }
                                }.distinct().take(4)
                            }
                            val ageing = remember(sup, state.purchases) {
                                UniversalReportBuilder.computeSupplierAgeing(sup, state.purchases)
                            }
                            Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(sup.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                            Text("${sup.contactPerson.ifBlank { "Contact N/A" }} • ${sup.phone}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                        }
                                        Row {
                                            IconButton(onClick = { editingSupplier = sup; showSupplierDialog = true }) {
                                                Icon(Icons.Filled.Edit, contentDescription = "Edit supplier")
                                            }
                                            IconButton(onClick = { deleteSupplierTarget = sup }) {
                                                Icon(Icons.Filled.Delete, contentDescription = "Delete supplier", tint = posColors.danger)
                                            }
                                            IconButton(
                                                onClick = { actionSupplierTarget = sup },
                                                modifier = Modifier.minimumInteractiveComponentSize().testTag("supplier_action_center_${sup.id}")
                                            ) {
                                                Icon(Icons.Filled.MoreVert, contentDescription = "Open supplier action center")
                                            }
                                        }
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(
                                            (if (isSwahili) "Ununuzi: " else "Purchased: ") + displayMoney(sup.totalPurchasedMinor),
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        Text(
                                            text = (if (isSwahili) "Tunadaiwa: " else "Payable: ") + displayMoney(sup.outstandingBalanceMinor),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (sup.outstandingBalanceMinor > 0) posColors.danger else posColors.mutedText
                                        )
                                    }
                                    Text(
                                        if (isSwahili) "Oda ${supplierOrders.size} • Oda ya mwisho ${supplierOrders.firstOrNull()?.poNumber ?: "—"}"
                                        else "${supplierOrders.size} purchase orders • Latest ${supplierOrders.firstOrNull()?.poNumber ?: "—"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = posColors.mutedText
                                    )
                                    if (suppliedProducts.isNotEmpty()) {
                                        Text(
                                            (if (isSwahili) "Bidhaa zilizowahi kununuliwa: " else "Previously supplied: ") + suppliedProducts.joinToString(" • "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = posColors.accentBlue,
                                            maxLines = 2
                                        )
                                    }
                                    if (sup.outstandingBalanceMinor > 0L) {
                                        Text(
                                            text = (if (isSwahili) "Umri wa deni: " else "Ageing: ") + "0-30d ${displayMoney(ageing.days0To30Minor)} | 31+d ${displayMoney(ageing.days31To60Minor + ageing.days61To90Minor + ageing.days90PlusMinor)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = posColors.warning
                                        )
                                    }
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
                                            OutlinedButton(
                                                onClick = { purchaseSupplierTarget = sup; selectedTab = 2; showPoDialog = true },
                                                modifier = Modifier.testTag("create_supplier_purchase_${sup.id}")
                                            ) {
                                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(if (isSwahili) "Oda mpya" else "New PO")
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = { supplierStatementTarget = sup },
                                            modifier = Modifier.testTag("supplier_statement_${sup.id}")
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(if (isSwahili) "Taarifa" else "Statement")
                                        }
                                        if (sup.outstandingBalanceMinor > 0L) {
                                            Button(
                                                onClick = { supplierPayTarget = sup },
                                                modifier = Modifier.testTag("pay_supplier_${sup.id}")
                                            ) {
                                                Icon(Icons.Filled.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(state.strings.paymentOut)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    val filtered = state.purchases.filter {
                        search.isBlank() || it.poNumber.contains(search, true) || it.supplierName.contains(search, true)
                    }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filtered, key = { it.id }) { po ->
                            Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text("${po.poNumber} • ${po.supplierName}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                            Text("Invoice: ${po.invoiceNumber.ifBlank { "Pending" }} • ${po.items.size} items • ${MoneyFormatter.formatTimestamp(po.createdAt, tz)}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            if (po.qcStatus.isNotBlank() && po.qcStatus != "PENDING") {
                                                PosStatusBadge(
                                                    label = "QC ${po.qcStatus}",
                                                    foreground = when (po.qcStatus) {
                                                        "PASSED" -> posColors.success
                                                        "FAILED" -> posColors.danger
                                                        else -> posColors.warning
                                                    },
                                                    container = when (po.qcStatus) {
                                                        "PASSED" -> posColors.successContainer
                                                        "FAILED" -> MaterialTheme.colorScheme.errorContainer
                                                        else -> posColors.warningContainer
                                                    }
                                                )
                                            }
                                            PosStatusBadge(
                                                label = po.status,
                                                foreground = when (po.status) {
                                                    "RECEIVED" -> posColors.success
                                                    "REQUESTED" -> posColors.accentBlue
                                                    else -> posColors.warning
                                                },
                                                container = when (po.status) {
                                                    "RECEIVED" -> posColors.successContainer
                                                    "REQUESTED" -> MaterialTheme.colorScheme.primaryContainer
                                                    else -> posColors.warningContainer
                                                }
                                            )
                                        }
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("Total: ${MoneyFormatter.format(po.totalCostMinor, currency)} • Paid: ${MoneyFormatter.format(po.paidAmountMinor, currency)}", style = MaterialTheme.typography.bodySmall)
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            if (po.status == "REQUESTED") {
                                                Button(
                                                    onClick = { viewModel.suite.approvePurchaseOrder(po) },
                                                    modifier = Modifier.testTag("approve_po_${po.id}")
                                                ) {
                                                    Text(if (isSwahili) "Idhinisha PR" else "Approve PR")
                                                }
                                            } else if (po.status != "RECEIVED" && po.status != "CANCELLED" && po.status != "RETURNED") {
                                                Button(
                                                    onClick = { receivePurchaseTarget = po },
                                                    modifier = Modifier.testTag("receive_grn_${po.id}")
                                                ) {
                                                    Text("Receive GRN")
                                                }
                                            } else if (po.status == "RECEIVED") {
                                                OutlinedButton(
                                                    onClick = { returnPurchaseTarget = po },
                                                    modifier = Modifier.testTag("debit_note_${po.poNumber}")
                                                ) {
                                                    Icon(Icons.AutoMirrored.Filled.AssignmentReturn, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(state.strings.debitNotes)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (suiteState.purchaseReturns.isNotEmpty()) {
                            item {
                                Text(
                                    text = "${state.strings.debitNotes} (${suiteState.purchaseReturns.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(top = 8.dp)
                                )
                            }
                            items(suiteState.purchaseReturns, key = { it.id }) { dn ->
                                Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text("${dn.returnNumber} • ${dn.supplierName}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                            Text("PO: ${dn.poNumber} • ${dn.reason}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                        }
                                        Text(MoneyFormatter.format(dn.totalAmountMinor, currency), fontWeight = FontWeight.Bold, color = posColors.accentBlue)
                                    }
                                }
                            }
                        }
                    }
                }
                else -> {
                    CustomerDebtCommandPanel(
                        business = state.activeBusiness,
                        customers = state.customers,
                        sales = state.sales,
                        partyPayments = suiteState.partyPayments,
                        promisesToPay = suiteState.promisesToPay,
                        offlineDebtPayments = suiteState.offlineDebtPayments,
                        searchQuery = search,
                        currency = currency,
                        tz = tz,
                        isSwahili = isSwahili,
                        canRecordPayment = state.hasPermission(PosPermission.RECORD_DEBT_PAYMENTS) ||
                            state.hasPermission(PosPermission.ACCESS_FINANCIALS) ||
                            state.hasPermission(PosPermission.CREATE_SALES),
                        onCollectPayment = { cust -> creditPayTarget = cust },
                        onOpenLedger = { cust -> ledgerTarget = cust },
                        onLogFollowUp = { followUp -> viewModel.suite.logDebtFollowUp(followUp) },
                        onSyncOfflineQueue = { viewModel.syncOfflineQueueNow() },
                        onSendCloudSms = { cust, phone, msg, saleId ->
                            viewModel.sendCloudDebtReminderSms(cust, phone, msg, saleId)
                        }
                    )
                }
            }
            }
            }
        }
    }

    if (showCustomerDialog) {
        CustomerEditorDialog(
            existing = editingCustomer,
            existingCustomers = state.customers,
            currency = currency,
            isSwahili = isSwahili,
            canManageCreditLimits = state.hasPermission(PosPermission.MANAGE_CREDIT_LIMITS) ||
                state.hasPermission(PosPermission.MANAGE_SETTINGS),
            onDismiss = { showCustomerDialog = false },
            onSave = { cust, forceCreate ->
                viewModel.saveCustomer(cust, forceCreate = forceCreate)
                showCustomerDialog = false
            }
        )
    }

    deleteCustomerTarget?.let { cust ->
        AlertDialog(
            onDismissRequest = { deleteCustomerTarget = null },
            title = { Text("Delete Customer?") },
            text = { Text("Delete ${cust.name} from your customer directory? Existing historical receipts remain intact.") },
            confirmButton = {
                Button(onClick = {
                    viewModel.deleteCustomer(cust.id)
                    deleteCustomerTarget = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleteCustomerTarget = null }) { Text("Cancel") } }
        )
    }

    creditPayTarget?.let { cust ->
        PartyPaymentDialog(
            direction = "IN",
            partyName = cust.name,
            outstandingMinor = cust.outstandingBalanceMinor,
            currency = currency,
            bankAccounts = suiteState.bankAccounts,
            isSwahili = isSwahili,
            openSales = state.sales.filter {
                it.customerId == cust.id && CustomerDebtEngine.saleUnpaidMinor(it) > 0L
            },
            onDismiss = { creditPayTarget = null },
            onConfirmWithAllocations = { amt, method, bankId, ref, notes, allocations ->
                viewModel.suite.recordPartyPayment(
                    direction = "IN",
                    partyType = "CUSTOMER",
                    partyId = cust.id,
                    partyName = cust.name,
                    amountMinor = amt,
                    method = method,
                    bankAccountId = bankId,
                    referenceNo = ref,
                    notes = notes,
                    invoiceAllocations = allocations
                )
                creditPayTarget = null
            }
        )
    }

    supplierPayTarget?.let { sup ->
        PartyPaymentDialog(
            direction = "OUT",
            partyName = sup.name,
            outstandingMinor = sup.outstandingBalanceMinor,
            currency = currency,
            bankAccounts = suiteState.bankAccounts,
            isSwahili = isSwahili,
            openPurchases = state.purchases.filter { it.supplierId == sup.id && it.balanceMinor > 0L },
            onDismiss = { supplierPayTarget = null },
            onConfirmWithAllocations = { amt, method, bankId, ref, notes, allocations ->
                viewModel.suite.recordPartyPayment(
                    direction = "OUT",
                    partyType = "SUPPLIER",
                    partyId = sup.id,
                    partyName = sup.name,
                    amountMinor = amt,
                    method = method,
                    bankAccountId = bankId,
                    referenceNo = ref,
                    notes = notes,
                    invoiceAllocations = allocations
                )
                supplierPayTarget = null
            }
        )
    }

    actionCustomerTarget?.let { target ->
        val snap = org.json.JSONObject().apply {
            put("id", target.id)
            put("name", target.name)
            put("phone", target.phone)
            put("creditLimitMinor", target.creditLimitMinor)
            put("outstandingBalanceMinor", target.outstandingBalanceMinor)
            put("totalSpentMinor", target.totalSpentMinor)
        }.toString()
        space.altavox.ui.screens.actions.GenericRecordActionSheetHost(
            recordType = space.altavox.domain.actions.ActionRecordType.CUSTOMER,
            recordId = target.id,
            title = target.name,
            subtitle = "${target.phone.ifBlank { "No phone" }} • Due: ${displayMoney(target.outstandingBalanceMinor)}",
            snapshotJson = snap,
            shareSummaryText = "Customer: ${target.name}\nPhone: ${target.phone}\nOutstanding: ${MoneyFormatter.format(target.outstandingBalanceMinor, currency)}\nCredit Limit: ${MoneyFormatter.format(target.creditLimitMinor, currency)}",
            state = state,
            isSw = isSwahili,
            onEdit = { editingCustomer = target; showCustomerDialog = true },
            onNotify = viewModel::notify,
            onDismiss = { actionCustomerTarget = null }
        )
    }

    actionSupplierTarget?.let { target ->
        val snap = org.json.JSONObject().apply {
            put("id", target.id)
            put("name", target.name)
            put("contactPerson", target.contactPerson)
            put("phone", target.phone)
            put("outstandingBalanceMinor", target.outstandingBalanceMinor)
            put("totalPurchasedMinor", target.totalPurchasedMinor)
        }.toString()
        space.altavox.ui.screens.actions.GenericRecordActionSheetHost(
            recordType = space.altavox.domain.actions.ActionRecordType.SUPPLIER,
            recordId = target.id,
            title = target.name,
            subtitle = "${target.phone.ifBlank { "No phone" }} • Payable: ${displayMoney(target.outstandingBalanceMinor)}",
            snapshotJson = snap,
            shareSummaryText = "Supplier: ${target.name}\nContact: ${target.contactPerson}\nPhone: ${target.phone}\nPayable: ${MoneyFormatter.format(target.outstandingBalanceMinor, currency)}",
            state = state,
            isSw = isSwahili,
            onEdit = { editingSupplier = target; showSupplierDialog = true },
            onNotify = viewModel::notify,
            onDismiss = { actionSupplierTarget = null }
        )
    }

    statementTarget?.let { cust ->
        CustomerStatementDialog(
            customer = cust,
            sales = state.sales,
            partyPayments = suiteState.partyPayments,
            products = state.products,
            partyItemRates = suiteState.partyItemRates,
            businessId = state.activeBusiness?.id ?: "",
            businessName = state.activeBusiness?.name ?: "Universal POS",
            currency = currency,
            tz = tz,
            isSwahili = isSwahili,
            onSaveRate = { viewModel.suite.savePartyItemRate(it) },
            onDeleteRate = { viewModel.suite.deletePartyItemRate(it) },
            onDismiss = { statementTarget = null }
        )
    }

    ledgerTarget?.let { targetCust ->
        val freshCust = state.customers.firstOrNull { it.id == targetCust.id } ?: targetCust
        CustomerDebtLedgerDialog(
            business = state.activeBusiness,
            customer = freshCust,
            sales = state.sales,
            partyPayments = suiteState.partyPayments,
            promisesToPay = suiteState.promisesToPay,
            debtFollowUps = suiteState.debtFollowUps,
            debtReminders = suiteState.debtReminders,
            currency = currency,
            tz = tz,
            isSwahili = isSwahili,
            canRecordPayment = state.hasPermission(PosPermission.RECORD_DEBT_PAYMENTS) ||
                state.hasPermission(PosPermission.ACCESS_FINANCIALS) ||
                state.hasPermission(PosPermission.CREATE_SALES),
            canReversePayment = state.hasPermission(PosPermission.REVERSE_PAYMENTS) ||
                state.hasPermission(PosPermission.ACCESS_FINANCIALS) ||
                state.hasPermission(PosPermission.MANAGE_ACCOUNTING),
            canManageRecovery = state.hasPermission(PosPermission.MANAGE_DEBT_RECOVERY) ||
                state.hasPermission(PosPermission.MANAGE_CREDIT_LIMITS) ||
                state.hasPermission(PosPermission.MANAGE_SETTINGS),
            canExport = state.hasPermission(PosPermission.EXPORT_DEBT_STATEMENTS) ||
                state.hasPermission(PosPermission.VIEW_REPORTS) ||
                state.hasPermission(PosPermission.ACCESS_FINANCIALS),
            onCollectPayment = { creditPayTarget = freshCust },
            onReversePayment = { payment, reason -> viewModel.suite.reversePartyPayment(payment, reason) },
            onSavePromise = { promise -> viewModel.suite.savePromiseToPay(promise) },
            onSaveReminder = { reminder -> viewModel.suite.saveDebtReminder(reminder) },
            onUpdateRecovery = { stage, status, disputed, notes ->
                viewModel.updateCustomerRecoveryState(
                    customerId = freshCust.id,
                    recoveryStage = stage,
                    status = status,
                    isDisputed = disputed,
                    notes = notes
                )
            },
            onLogFollowUp = { followUp -> viewModel.suite.logDebtFollowUp(followUp) },
            onNotify = { viewModel.notify(it) },
            onDismiss = { ledgerTarget = null },
            hideAmounts = amountsHidden,
            onSendCloudSms = { cust, phone, msg, saleId ->
                viewModel.sendCloudDebtReminderSms(cust, phone, msg, saleId)
            }
        )
    }

    supplierStatementTarget?.let { sup ->
        SupplierStatementDialog(
            supplier = sup,
            purchases = state.purchases,
            partyPayments = suiteState.partyPayments,
            purchaseReturns = suiteState.purchaseReturns,
            products = state.products,
            partyItemRates = suiteState.partyItemRates,
            businessId = state.activeBusiness?.id ?: "",
            businessName = state.activeBusiness?.name ?: "Universal POS",
            currency = currency,
            tz = tz,
            isSwahili = isSwahili,
            onSaveRate = { viewModel.suite.savePartyItemRate(it) },
            onDeleteRate = { viewModel.suite.deletePartyItemRate(it) },
            onDismiss = { supplierStatementTarget = null }
        )
    }

    if (showSupplierDialog) {
        SupplierEditorDialog(
            existing = editingSupplier,
            currency = currency,
            isSwahili = isSwahili,
            onDismiss = { showSupplierDialog = false },
            onSave = { viewModel.saveSupplier(it); showSupplierDialog = false }
        )
    }

    deleteSupplierTarget?.let { sup ->
        AlertDialog(
            onDismissRequest = { deleteSupplierTarget = null },
            title = { Text("Delete Supplier?") },
            text = { Text("Delete ${sup.name} from your suppliers list? Existing PO records remain intact.") },
            confirmButton = {
                Button(onClick = {
                    viewModel.deleteSupplier(sup.id)
                    deleteSupplierTarget = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleteSupplierTarget = null }) { Text("Cancel") } }
        )
    }

    if (showPartyTransferDialog) {
        PartyTransferDialog(
            customers = state.customers,
            suppliers = state.suppliers,
            recentTransfers = suiteState.partyTransfers,
            currency = currency,
            onDismiss = { showPartyTransferDialog = false },
            onSubmit = { fromType, fromId, fromName, toType, toId, toName, amt, notes ->
                viewModel.suite.recordPartyTransfer(
                    fromPartyType = fromType,
                    fromPartyId = fromId,
                    fromPartyName = fromName,
                    toPartyType = toType,
                    toPartyId = toId,
                    toPartyName = toName,
                    amountMinor = amt,
                    notes = notes
                )
                showPartyTransferDialog = false
            }
        )
    }

    if (showPoDialog) {
        MultiItemPurchaseOrderDialog(
            suppliers = state.suppliers,
            products = state.products,
            currency = currency,
            isSwahili = isSwahili,
            initialSupplier = purchaseSupplierTarget,
            onDismiss = { showPoDialog = false; purchaseSupplierTarget = null },
            onCreate = { sup, lines, paid, inv, notes, receiveNow ->
                viewModel.suite.createMultiItemPurchase(sup, lines, paid, inv, notes, receiveNow)
                showPoDialog = false
                purchaseSupplierTarget = null
            },
            onCreateWithStage = { sup, lines, paid, inv, notes, receiveNow, stage ->
                viewModel.suite.createMultiItemPurchase(sup, lines, paid, inv, notes, receiveNow, initialStatus = stage)
                showPoDialog = false
                purchaseSupplierTarget = null
            }
        )
    }

    receivePurchaseTarget?.let { po ->
        PurchaseReceiptConfirmationDialog(
            purchase = po,
            currency = currency,
            isSwahili = isSwahili,
            onDismiss = { receivePurchaseTarget = null },
            onConfirm = {
                viewModel.receivePendingPurchase(po)
                receivePurchaseTarget = null
            },
            onConfirmPartial = { receiveLines, qcStatus, qcNotes ->
                viewModel.suite.receivePurchasePartial(po, receiveLines, qcStatus, qcNotes)
                receivePurchaseTarget = null
            }
        )
    }

    returnPurchaseTarget?.let { po ->
        PurchaseReturnDialog(
            purchase = po,
            suppliers = state.suppliers,
            products = state.products,
            currency = currency,
            isSwahili = isSwahili,
            onDismiss = { returnPurchaseTarget = null },
            onSubmit = { sup, pid, pname, qty, unitCost, cashRefund, reason ->
                viewModel.suite.createPurchaseReturn(
                    purchaseId = po.id,
                    poNumber = po.poNumber,
                    supplier = sup,
                    productId = pid,
                    productName = pname,
                    returnQty = qty,
                    unitCostMinor = unitCost,
                    refundReceivedMinor = cashRefund,
                    reason = reason
                )
                returnPurchaseTarget = null
            }
        )
    }

    if (showRemindersDialog) {
        BulkPaymentRemindersDialog(
            customers = state.customers,
            sales = state.sales,
            businessName = state.activeBusiness?.name ?: "Universal POS",
            currency = currency,
            isSwahili = isSwahili,
            timezone = tz,
            onDismiss = { showRemindersDialog = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomerEditorDialog(
    existing: Customer?,
    existingCustomers: List<Customer>,
    currency: String,
    isSwahili: Boolean,
    canManageCreditLimits: Boolean,
    onDismiss: () -> Unit,
    onSave: (Customer, forceCreate: Boolean) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var phone by remember { mutableStateOf(existing?.phone ?: "") }
    var secondaryPhone by remember { mutableStateOf(existing?.secondaryPhone ?: "") }
    var email by remember { mutableStateOf(existing?.email ?: "") }
    var address by remember { mutableStateOf(existing?.address ?: "") }
    var gstinOrTin by remember { mutableStateOf(existing?.gstinOrTin ?: "") }
    var category by remember { mutableStateOf(existing?.category ?: "Retail") }
    var customerType by remember { mutableStateOf(existing?.customerType?.ifBlank { "RETAIL" } ?: "RETAIL") }
    var priceTier by remember { mutableStateOf(existing?.priceTier ?: "RETAIL") }
    var creditEligible by remember { mutableStateOf(existing?.creditEligible ?: true) }
    var status by remember { mutableStateOf(existing?.status?.ifBlank { "ACTIVE" } ?: "ACTIVE") }
    var preferredContact by remember { mutableStateOf(existing?.preferredContactMethod?.ifBlank { "WHATSAPP" } ?: "WHATSAPP") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var openingBalance by remember { mutableStateOf(existing?.openingBalanceMinor?.takeIf { it != 0L }?.let { MoneyFormatter.minorToPlainInput(it, currency) } ?: "") }
    var creditLimit by remember { mutableStateOf(existing?.creditLimitMinor?.takeIf { it > 0L }?.let { MoneyFormatter.minorToPlainInput(it, currency) } ?: "") }
    var allowSharedPhone by remember { mutableStateOf(false) }

    val phoneMatches = remember(phone, existingCustomers, existing?.id) {
        CustomerDebtEngine.findPhoneConflicts(phone, existingCustomers, excludeCustomerId = existing?.id)
    }
    val (normPhone, displayPhone) = remember(phone) { CustomerDebtEngine.normalizeAndFormatPhone(phone) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Customer" else "Edit Customer") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Customer Name*") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("customer_name_input"))
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.take(40); allowSharedPhone = false },
                    label = { Text(if (isSwahili) "Simu 1 (+255 / 07...)" else "Phone 1 (+255 / 07...)") },
                    trailingIcon = {
                        ContactPhonePickerIconButton(
                            isSwahili = isSwahili,
                            tag = "customer_phone_book_button",
                            onContactPicked = { picked ->
                                phone = picked.phone.take(40)
                                allowSharedPhone = false
                                if (name.isBlank() && picked.displayName.isNotBlank()) {
                                    name = picked.displayName.take(120)
                                }
                            }
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("customer_phone_input")
                )
                OutlinedTextField(
                    value = secondaryPhone,
                    onValueChange = { secondaryPhone = it.take(40) },
                    label = { Text(if (isSwahili) "Simu 2 / Namba ya Malipo (SIM)" else "Phone 2 / Payment SIM") },
                    trailingIcon = {
                        ContactPhonePickerIconButton(
                            isSwahili = isSwahili,
                            tag = "customer_phone2_book_button",
                            onContactPicked = { picked ->
                                secondaryPhone = picked.phone.take(40)
                            }
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("customer_secondary_phone_input")
                )
                if (normPhone.isNotBlank() && displayPhone != phone.trim()) {
                    Text(
                        "Normalized TZ: $displayPhone",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (phoneMatches.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                "Shared phone found: ${phoneMatches.joinToString(", ") { it.customer.name }}.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    if (isSwahili) "Ruhusu namba ya pamoja" else "Allow shared family/business phone",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                androidx.compose.material3.Switch(
                                    checked = allowSharedPhone,
                                    onCheckedChange = { allowSharedPhone = it },
                                    modifier = Modifier.testTag("customer_allow_shared_phone")
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Billing Address") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = gstinOrTin, onValueChange = { gstinOrTin = it }, label = { Text("TIN / VAT Number") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Customer Type", style = MaterialTheme.typography.labelSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("RETAIL", "WHOLESALE", "CORPORATE", "VIP", "REGULAR").forEach { t ->
                        FilterChip(selected = customerType == t, onClick = { customerType = t }, label = { Text(t, style = MaterialTheme.typography.labelSmall) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = priceTier == "RETAIL", onClick = { priceTier = "RETAIL" }, label = { Text("Retail Tier") })
                    FilterChip(selected = priceTier == "WHOLESALE", onClick = { priceTier = "WHOLESALE" }, label = { Text("Wholesale Tier") })
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (isSwahili) "Anastahili Mkopo" else "Credit Eligible", style = MaterialTheme.typography.bodySmall)
                    androidx.compose.material3.Switch(
                        enabled = canManageCreditLimits,
                        checked = creditEligible,
                        onCheckedChange = { creditEligible = it },
                        modifier = Modifier.testTag("customer_credit_eligible_switch")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = openingBalance,
                        onValueChange = { openingBalance = it },
                        enabled = existing == null,
                        label = { Text("Opening Bal ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = creditLimit,
                        onValueChange = { creditLimit = it },
                        enabled = canManageCreditLimits,
                        label = { Text("Credit Limit ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("customer_credit_limit_input")
                    )
                }
                Text("Account Status & Preferred Contact", style = MaterialTheme.typography.labelSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("ACTIVE", "ON_HOLD", "SUSPENDED").forEach { st ->
                        FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st, style = MaterialTheme.typography.labelSmall) })
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("WHATSAPP", "SMS", "CALL", "IN_PERSON").forEach { ch ->
                        FilterChip(selected = preferredContact == ch, onClick = { preferredContact = ch }, label = { Text(ch, style = MaterialTheme.typography.labelSmall) })
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(if (isSwahili) "Maelezo ya Mteja" else "Notes") },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    if (isSwahili) {
                        "Deni la mwanzo ni kiasi ambacho mteja alikua anadaiwa kabla ya kutumia mfumo. Linahesabiwa ndani ya kikomo cha mkopo."
                    } else {
                        "Opening debt is what the customer owed before using the system. It counts toward the credit limit."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            val blockedByUnconfirmedSharedPhone = phoneMatches.isNotEmpty() && !allowSharedPhone
            Button(
                enabled = name.isNotBlank() && !blockedByUnconfirmedSharedPhone,
                onClick = {
                    val openingMinor = MoneyFormatter.parseInputToMinor(openingBalance, currency)
                    val formattedPhone = if (normPhone.isNotBlank()) "+$normPhone" else phone.trim()
                    val (secNorm, _) = CustomerDebtEngine.normalizeAndFormatPhone(secondaryPhone)
                    val formattedSec = if (secNorm.isNotBlank()) "+$secNorm" else secondaryPhone.trim()
                    onSave(
                        (existing ?: Customer()).copy(
                            name = name.trim(),
                            phone = formattedPhone,
                            normalizedPhone = normPhone,
                            secondaryPhone = formattedSec,
                            email = email.trim(),
                            address = address.trim(),
                            gstinOrTin = gstinOrTin.trim(),
                            category = category.trim().ifBlank { "Retail" },
                            customerType = customerType,
                            priceTier = priceTier,
                            creditEligible = creditEligible,
                            status = status,
                            preferredContactMethod = preferredContact,
                            notes = notes.trim(),
                            openingBalanceMinor = existing?.openingBalanceMinor ?: openingMinor,
                            outstandingBalanceMinor = existing?.outstandingBalanceMinor ?: openingMinor,
                            creditLimitMinor = MoneyFormatter.parseInputToMinor(creditLimit, currency)
                        ),
                        allowSharedPhone
                    )
                },
                modifier = Modifier.testTag("save_customer_button")
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun SupplierEditorDialog(
    existing: Supplier?,
    currency: String,
    isSwahili: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (Supplier) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var contact by remember { mutableStateOf(existing?.contactPerson ?: "") }
    var phone by remember { mutableStateOf(existing?.phone ?: "") }
    var secondaryPhone by remember { mutableStateOf(existing?.secondaryPhone ?: "") }
    var email by remember { mutableStateOf(existing?.email ?: "") }
    var address by remember { mutableStateOf(existing?.address ?: "") }
    var gstinOrTin by remember { mutableStateOf(existing?.gstinOrTin ?: "") }
    var openingBalance by remember { mutableStateOf(existing?.openingBalanceMinor?.takeIf { it != 0L }?.let { MoneyFormatter.minorToPlainInput(it, currency) } ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Supplier" else "Edit Supplier") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Supplier Name*") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = contact, onValueChange = { contact = it }, label = { Text("Contact Person") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.take(40) },
                    label = { Text(if (isSwahili) "Simu 1" else "Phone 1") },
                    trailingIcon = {
                        ContactPhonePickerIconButton(
                            isSwahili = isSwahili,
                            tag = "supplier_phone_book_button",
                            onContactPicked = { picked ->
                                phone = picked.phone.take(40)
                                if (name.isBlank() && picked.displayName.isNotBlank()) {
                                    name = picked.displayName.take(120)
                                } else if (contact.isBlank() && picked.displayName.isNotBlank()) {
                                    contact = picked.displayName.take(120)
                                }
                            }
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("supplier_phone_input")
                )
                OutlinedTextField(
                    value = secondaryPhone,
                    onValueChange = { secondaryPhone = it.take(40) },
                    label = { Text(if (isSwahili) "Simu 2" else "Phone 2") },
                    trailingIcon = {
                        ContactPhonePickerIconButton(
                            isSwahili = isSwahili,
                            tag = "supplier_phone2_book_button",
                            onContactPicked = { picked ->
                                secondaryPhone = picked.phone.take(40)
                            }
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("supplier_secondary_phone_input")
                )
                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Address") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = gstinOrTin, onValueChange = { gstinOrTin = it }, label = { Text("TIN / VAT Number") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = openingBalance,
                    onValueChange = { openingBalance = it },
                    enabled = existing == null,
                    label = { Text("Opening Payable ($currency)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(enabled = name.isNotBlank(), onClick = {
                val openingMinor = MoneyFormatter.parseInputToMinor(openingBalance, currency)
                onSave((existing ?: Supplier()).copy(
                    name = name.trim(),
                    contactPerson = contact.trim(),
                    phone = phone.trim(),
                    secondaryPhone = secondaryPhone.trim(),
                    email = email.trim(),
                    address = address.trim(),
                    gstinOrTin = gstinOrTin.trim(),
                    openingBalanceMinor = existing?.openingBalanceMinor ?: openingMinor,
                    outstandingBalanceMinor = existing?.outstandingBalanceMinor ?: openingMinor
                ))
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

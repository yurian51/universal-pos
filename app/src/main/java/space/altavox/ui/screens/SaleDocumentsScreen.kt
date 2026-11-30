package space.altavox.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AssignmentReturn
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.Customer
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.Product
import space.altavox.domain.model.ReturnLineItem
import space.altavox.domain.model.Sale
import space.altavox.domain.model.SaleDocument
import space.altavox.ui.PosUiState
import space.altavox.ui.PosViewModel
import space.altavox.ui.BusinessSuiteUiState
import space.altavox.ui.components.PosPageHeader
import space.altavox.ui.components.PosStatusBadge
import space.altavox.ui.export.ExcelWorkbookEngine
import space.altavox.ui.export.ReceiptAndExportHelper
import space.altavox.ui.export.UniversalReportExportHelper
import space.altavox.ui.theme.LocalPosColors

@Composable
fun SaleDocumentsScreen(
    state: PosUiState,
    suiteState: BusinessSuiteUiState,
    viewModel: PosViewModel,
    onNavigateToPos: () -> Unit,
    onOpenInvoiceTemplates: () -> Unit = {}
) {
    val isSw = state.language == "sw"
    val currency = state.activeBusiness?.currency ?: "TZS"
    val tz = state.activeBusiness?.timezone ?: "Africa/Dar_es_Salaam"
    val dateFormat = state.activeBusiness?.dateFormat ?: "DD/MM/YYYY"
    val timeFormat = state.activeBusiness?.timeFormat ?: "24H"
    val posColors = LocalPosColors.current
    val context = LocalContext.current

    var selectedTab by remember { mutableIntStateOf(0) }
    var createDocType by remember { mutableStateOf<String?>(null) }
    var saleForCreditNote by remember { mutableStateOf<Sale?>(null) }
    var showPickSaleForCredit by remember { mutableStateOf(false) }

    val docsExcelLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(ExcelWorkbookEngine.MIME_XLSX)
    ) { uri ->
        if (uri != null) {
            val returnedPos = state.purchases.filter { it.status == "RETURNED" }
            val sheets = ExcelWorkbookEngine.buildBillingDocsWorkbook(
                business = state.activeBusiness,
                sales = state.sales,
                docs = suiteState.saleDocuments,
                refunds = state.refunds,
                returnedPos = returnedPos
            )
            ExcelWorkbookEngine.writeWorkbookToUri(context, uri, sheets, business = state.activeBusiness)
                .onSuccess { viewModel.notify("Billing & Sale Documents exported (.xlsx)") }
                .onFailure { viewModel.notify("Excel export failed: ${it.message}") }
        }
    }

    val docsCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            val rows = suiteState.saleDocuments.map {
                listOf(it.docNumber, it.docType, it.customerName, it.status, it.totalMinor.toString(), it.dueDateIso)
            }
            val csv = ReceiptAndExportHelper.buildGenericCsv(
                title = "Sales Documents & Billing",
                headers = listOf("Doc#", "Type", "Customer", "Status", "Total Minor", "Due Date"),
                rows = rows
            )
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
                    ?: error("Unable to open output stream")
            }.onSuccess { viewModel.notify("Sale documents exported (.csv)") }
                .onFailure { viewModel.notify("CSV export failed: ${it.message}") }
        }
    }

    val docsPdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            val rows = suiteState.saleDocuments.map {
                listOf(it.docNumber, it.docType, it.customerName, it.status, MoneyFormatter.format(it.totalMinor, currency))
            }
            ReceiptAndExportHelper.writeTabularReportPdfToUri(
                context = context,
                uri = uri,
                businessName = state.activeBusiness?.name ?: "Universal POS",
                businessMeta = "Currency: $currency",
                title = "Sales Documents & Billing Register",
                subtitle = "${rows.size} documents",
                kpis = listOf("Documents" to rows.size.toString()),
                headers = listOf("Doc#", "Type", "Customer", "Status", "Amount ($currency)"),
                rows = rows,
                rightAlignedColumns = setOf(4),
                business = state.activeBusiness
            ).onSuccess { viewModel.notify("Sale documents exported (.pdf)") }
                .onFailure { viewModel.notify("PDF export failed: ${it.message}") }
        }
    }

    val tabs = remember(isSw) {
        if (isSw) {
            listOf("Oda za Mauzo", "Makadirio / Awali", "Delivery Challan", "Ankara Endelevu", "Hati za Marejesho")
        } else {
            listOf("Sale Orders", "Estimates / Pro-forma", "Delivery Challans", "Recurring", "Credit Notes")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        PosPageHeader(
            title = if (isSw) "Nyaraka za Mauzo & Oda" else "Sales Documents & Billing",
            subtitle = if (isSw) {
                "Oda za mauzo, makadirio, delivery challan, ankara endelevu, na credit notes"
            } else {
                "Manage Sale Orders, Pro-forma Invoices, Delivery Challans, Recurring Bills & Credit Notes"
            }
        ) {
            OutlinedButton(
                onClick = onOpenInvoiceTemplates,
                modifier = Modifier.testTag("sale_docs_templates_button")
            ) {
                Icon(Icons.Filled.Palette, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (isSw) "Muundo" else "Themes")
            }
            OutlinedButton(
                onClick = { docsExcelLauncher.launch("universal_pos_billing_docs.xlsx") },
                modifier = Modifier.testTag("sale_docs_export_xlsx_button")
            ) {
                Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("XLSX")
            }
            OutlinedButton(
                onClick = { docsCsvLauncher.launch("universal_pos_billing_docs.csv") },
                modifier = Modifier.testTag("sale_docs_export_csv_button")
            ) {
                Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("CSV")
            }
            OutlinedButton(
                onClick = { docsPdfLauncher.launch("universal_pos_billing_docs.pdf") },
                modifier = Modifier.testTag("sale_docs_export_pdf_button")
            ) {
                Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("PDF")
            }
            PosStatusBadge(
                label = "${suiteState.saleDocuments.size + state.quotations.size} docs",
                foreground = posColors.accentBlue,
                container = posColors.accentBlueContainer
            )
            if (state.hasPermission(PosPermission.CREATE_SALES)) {
                val targetType = when (selectedTab) {
                    0 -> "SALE_ORDER"
                    1 -> "PROFORMA"
                    2 -> "DELIVERY_CHALLAN"
                    3 -> "RECURRING_INVOICE"
                    else -> "SALE_ORDER"
                }
                Button(
                    onClick = {
                        if (selectedTab == 4) {
                            showPickSaleForCredit = true
                        } else {
                            createDocType = targetType
                        }
                    },
                    modifier = Modifier.testTag("new_sale_doc_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        when {
                            selectedTab == 4 && isSw -> "Credit Note Mpya"
                            selectedTab == 4 -> "New Credit Note"
                            isSw -> "Unda Waraka"
                            else -> "New Document"
                        }
                    )
                }
            }
        }

        if (state.cartItems.isNotEmpty() && selectedTab in 0..3) {
            Card(
                colors = CardDefaults.cardColors(containerColor = posColors.accentBlueContainer),
                shape = RoundedCornerShape(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isSw) {
                            "Kikapu cha POS kina bidhaa ${state.cartItems.size} (${MoneyFormatter.format(state.cartTotals.totalMinor, currency)})"
                        } else {
                            "POS Cart has ${state.cartItems.size} items (${MoneyFormatter.format(state.cartTotals.totalMinor, currency)})"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalButton(
                        onClick = {
                            val type = when (selectedTab) {
                                1 -> "PROFORMA"
                                2 -> "DELIVERY_CHALLAN"
                                3 -> "RECURRING_INVOICE"
                                else -> "SALE_ORDER"
                            }
                            viewModel.suite.saveSaleDocument(
                                SaleDocument(
                                    docType = type,
                                    branchId = state.activeBranch?.id.orEmpty(),
                                    customerId = state.selectedCustomer?.id.orEmpty(),
                                    customerName = state.selectedCustomer?.name ?: "Walk-in Customer",
                                    customerPhone = state.selectedCustomer?.phone.orEmpty(),
                                    status = "OPEN",
                                    subtotalMinor = state.cartTotals.subtotalMinor,
                                    discountMinor = state.cartTotals.totalDiscountMinor,
                                    taxMinor = state.cartTotals.taxMinor,
                                    totalMinor = state.cartTotals.totalMinor,
                                    recurrenceDays = if (type == "RECURRING_INVOICE") 30L else 0L,
                                    items = state.cartItems.map { ci ->
                                        mapOf(
                                            "productId" to ci.productId,
                                            "name" to ci.name,
                                            "sku" to ci.sku,
                                            "qty" to ci.qty,
                                            "unitPriceMinor" to ci.unitPriceMinor,
                                            "unitCostMinor" to ci.unitCostMinor,
                                            "lineDiscountMinor" to ci.lineDiscountMinor,
                                            "taxRateBps" to ci.taxRateBps,
                                            "netLineMinor" to ci.netLineMinor
                                        )
                                    },
                                    notes = "Saved from POS Cart"
                                )
                            )
                        },
                        modifier = Modifier.testTag("save_cart_as_doc_button")
                    ) {
                        Text(if (isSw) "Hifadhi kutoka Kikapu" else "Save from Cart")
                    }
                }
            }
        }

        ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 0.dp) {
            tabs.forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(label) },
                    modifier = Modifier.testTag("sale_doc_tab_$idx")
                )
            }
        }

        when (selectedTab) {
            0, 2, 3 -> {
                val targetType = when (selectedTab) {
                    0 -> "SALE_ORDER"
                    2 -> "DELIVERY_CHALLAN"
                    else -> "RECURRING_INVOICE"
                }
                val docs = suiteState.saleDocuments.filter { it.docType == targetType }
                if (docs.isEmpty()) {
                    EmptyDocsCard(
                        icon = when (targetType) {
                            "DELIVERY_CHALLAN" -> Icons.Filled.LocalShipping
                            "RECURRING_INVOICE" -> Icons.Filled.Repeat
                            else -> Icons.Filled.ShoppingBag
                        },
                        message = if (isSw) "Hakuna nyaraka za aina hii bado." else "No documents in this category yet."
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(docs, key = { it.id }) { doc ->
                            SaleDocumentCard(
                                doc = doc,
                                state = state,
                                isSw = isSw,
                                onConvertToSale = {
                                    viewModel.loadSaleDocumentToCart(doc)
                                    onNavigateToPos()
                                },
                                onMarkDelivered = {
                                    viewModel.suite.updateSaleDocumentStatus(doc.id, "DELIVERED")
                                },
                                onCancel = {
                                    viewModel.suite.updateSaleDocumentStatus(doc.id, "CANCELLED")
                                },
                                onShare = {
                                    val biz = state.activeBusiness ?: return@SaleDocumentCard
                                    ReceiptAndExportHelper.shareWhatsAppOrReminder(
                                        context,
                                        doc.customerPhone,
                                        doc.docNumber,
                                        ReceiptAndExportHelper.buildSaleDocumentText(biz, doc)
                                    )
                                },
                                onPrint = {
                                    val biz = state.activeBusiness ?: return@SaleDocumentCard
                                    val customer = state.customers.firstOrNull { it.id == doc.customerId }
                                    UniversalReportExportHelper.printSaleDocumentHtml(
                                        context = context,
                                        business = biz,
                                        branch = state.activeBranch,
                                        document = doc,
                                        customer = customer,
                                        bankAccounts = suiteState.bankAccounts
                                    )
                                },
                                onNextCycle = {
                                    viewModel.suite.saveSaleDocument(
                                        doc.copy(
                                            id = "",
                                            docNumber = "",
                                            status = "OPEN",
                                            notes = "Next recurring cycle from ${doc.docNumber}"
                                        )
                                    )
                                }
                            )
                        }
                    }
                }
            }

            1 -> {
                val proformas = suiteState.saleDocuments.filter { it.docType == "PROFORMA" }
                val quotations = state.quotations
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    if (proformas.isEmpty() && quotations.isEmpty()) {
                        item {
                            EmptyDocsCard(
                                icon = Icons.Filled.Description,
                                message = if (isSw) "Hakuna makadirio au ankara awali bado." else "No estimates or pro-forma invoices yet."
                            )
                        }
                    } else {
                        items(proformas, key = { it.id }) { doc ->
                            SaleDocumentCard(
                                doc = doc,
                                state = state,
                                isSw = isSw,
                                onConvertToSale = {
                                    viewModel.loadSaleDocumentToCart(doc)
                                    onNavigateToPos()
                                },
                                onMarkDelivered = {},
                                onCancel = { viewModel.suite.updateSaleDocumentStatus(doc.id, "CANCELLED") },
                                onShare = {
                                    val biz = state.activeBusiness ?: return@SaleDocumentCard
                                    ReceiptAndExportHelper.shareWhatsAppOrReminder(
                                        context,
                                        doc.customerPhone,
                                        doc.docNumber,
                                        ReceiptAndExportHelper.buildSaleDocumentText(biz, doc)
                                    )
                                },
                                onPrint = {
                                    val biz = state.activeBusiness ?: return@SaleDocumentCard
                                    val customer = state.customers.firstOrNull { it.id == doc.customerId }
                                    UniversalReportExportHelper.printSaleDocumentHtml(
                                        context = context,
                                        business = biz,
                                        branch = state.activeBranch,
                                        document = doc,
                                        customer = customer,
                                        bankAccounts = suiteState.bankAccounts
                                    )
                                }
                            )
                        }
                        items(quotations, key = { it.id }) { q ->
                            Card(shape = RoundedCornerShape(12.dp)) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(q.receiptNumber, fontWeight = FontWeight.Bold)
                                            Text("${q.customerName} • ${MoneyFormatter.formatTimestamp(q.createdAt, tz, dateFormat, timeFormat)}", style = MaterialTheme.typography.bodySmall)
                                        }
                                        PosStatusBadge("ESTIMATE", posColors.accentBlue, posColors.accentBlueContainer)
                                    }
                                    Text(
                                        text = "${q.items.size} items • ${MoneyFormatter.format(q.totalMinor, currency)}",
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilledTonalButton(
                                            onClick = {
                                                viewModel.convertQuotationToCart(q)
                                                onNavigateToPos()
                                            },
                                            modifier = Modifier.testTag("convert_quote_${q.id}")
                                        ) {
                                            Icon(Icons.Filled.PointOfSale, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(state.strings.convertToSale)
                                        }
                                        OutlinedButton(onClick = { viewModel.showReceiptPreview(q) }) {
                                            Text(if (isSw) "Angalia" else "Preview")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            4 -> {
                if (state.refunds.isEmpty()) {
                    EmptyDocsCard(
                        icon = Icons.Filled.AssignmentReturn,
                        message = if (isSw) "Hakuna hati za marejesho (Credit Notes) bado." else "No Credit Notes / Sales Returns recorded yet."
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(state.refunds, key = { it.id }) { ref ->
                            Card(shape = RoundedCornerShape(12.dp)) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "CN • ${ref.receiptNumber}",
                                            fontWeight = FontWeight.Bold
                                        )
                                        PosStatusBadge(
                                            label = if (ref.isExchange) "EXCHANGE" else "CREDIT NOTE",
                                            foreground = posColors.warning,
                                            container = posColors.warningContainer
                                        )
                                    }
                                    Text(
                                        text = "${MoneyFormatter.format(ref.amountMinor, currency)} • ${MoneyFormatter.formatTimestamp(ref.createdAt, tz, dateFormat, timeFormat)}",
                                        fontWeight = FontWeight.SemiBold,
                                        color = posColors.danger
                                    )
                                    Text(
                                        text = "${if (isSw) "Sababu" else "Reason"}: ${ref.reason}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    if (ref.returnedItems.isNotEmpty()) {
                                        val summary = ref.returnedItems.joinToString { m ->
                                            val n = m["name"] as? String ?: "Item"
                                            val q = (m["returnedQty"] as? Number)?.toLong() ?: 0L
                                            val d = m["disposition"] as? String ?: "SELLABLE"
                                            "$q x $n ($d)"
                                        }
                                        Text(
                                            text = summary,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = posColors.mutedText
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    createDocType?.let { docType ->
        NewSaleDocumentDialog(
            docType = docType,
            state = state,
            onDismiss = { createDocType = null },
            onSave = { doc ->
                viewModel.suite.saveSaleDocument(doc)
                createDocType = null
            }
        )
    }

    if (showPickSaleForCredit) {
        val eligibleSales = state.sales.filter {
            it.status in setOf("COMPLETED", "PARTIALLY_REFUNDED") && it.refundedMinor < it.totalMinor
        }
        AlertDialog(
            onDismissRequest = { showPickSaleForCredit = false },
            title = { Text(if (isSw) "Chagua Ankara ya Kurejesha" else "Select Invoice for Credit Note") },
            text = {
                if (eligibleSales.isEmpty()) {
                    Text(if (isSw) "Hakuna mauzo yanayoweza kurejeshwa." else "No refundable completed sales available.")
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(eligibleSales, key = { it.id }) { s ->
                            Surface(
                                onClick = {
                                    showPickSaleForCredit = false
                                    saleForCreditNote = s
                                },
                                shape = RoundedCornerShape(8.dp),
                                tonalElevation = 2.dp
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text(s.receiptNumber, fontWeight = FontWeight.Bold)
                                        Text(s.customerName.ifBlank { "Walk-in" }, style = MaterialTheme.typography.bodySmall)
                                    }
                                    Text(MoneyFormatter.format(s.totalMinor - s.refundedMinor, currency), fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPickSaleForCredit = false }) { Text("Close") }
            }
        )
    }

    saleForCreditNote?.let { targetSale ->
        RefundDialog(
            sale = targetSale,
            currency = currency,
            onDismiss = { saleForCreditNote = null },
            onConfirm = { amt: Long, reason: String, isEx: Boolean, restore: Boolean, lines: List<ReturnLineItem> ->
                viewModel.processRefund(targetSale, amt, reason, isEx, restore, lines)
                saleForCreditNote = null
            }
        )
    }
}

@Composable
private fun EmptyDocsCard(icon: androidx.compose.ui.graphics.vector.ImageVector, message: String) {
    Card(shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
            Text(message, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun SaleDocumentCard(
    doc: SaleDocument,
    state: PosUiState,
    isSw: Boolean,
    onConvertToSale: () -> Unit,
    onMarkDelivered: () -> Unit,
    onCancel: () -> Unit,
    onShare: () -> Unit,
    onPrint: () -> Unit,
    onNextCycle: (() -> Unit)? = null
) {
    val posColors = LocalPosColors.current
    val currency = state.activeBusiness?.currency ?: "TZS"
    val (statusColor, statusBg) = when (doc.status) {
        "CONVERTED" -> posColors.success to posColors.successContainer
        "DELIVERED" -> posColors.accentBlue to posColors.accentBlueContainer
        "CANCELLED" -> posColors.danger to posColors.dangerContainer
        else -> posColors.warning to posColors.warningContainer
    }
    Card(shape = RoundedCornerShape(12.dp)) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("${doc.docNumber} • ${doc.customerName}", fontWeight = FontWeight.Bold)
                    val meta = buildList {
                        if (doc.dueDateIso.isNotBlank()) add("Due: ${doc.dueDateIso}")
                        if (doc.recurrenceDays > 0L) add("Every ${doc.recurrenceDays}d")
                        if (doc.shippingAddress.isNotBlank()) add(doc.shippingAddress)
                        if (doc.driverName.isNotBlank()) add("Driver: ${doc.driverName}")
                    }.joinToString(" • ")
                    if (meta.isNotBlank()) {
                        Text(meta, style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                    }
                }
                PosStatusBadge(doc.status, statusColor, statusBg)
            }
            Text(
                text = "${doc.items.size} items • ${MoneyFormatter.format(doc.totalMinor, currency)}" +
                    if (doc.advancePaidMinor > 0L) " (Adv: ${MoneyFormatter.format(doc.advancePaidMinor, currency)})" else "",
                fontWeight = FontWeight.SemiBold
            )
            if (doc.notes.isNotBlank()) {
                Text(doc.notes, style = MaterialTheme.typography.bodySmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (doc.status in setOf("OPEN", "DELIVERED")) {
                    FilledTonalButton(
                        onClick = onConvertToSale,
                        modifier = Modifier.testTag("convert_doc_${doc.id}")
                    ) {
                        Icon(Icons.Filled.PointOfSale, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(state.strings.convertToSale)
                    }
                }
                if (doc.docType == "DELIVERY_CHALLAN" && doc.status == "OPEN") {
                    OutlinedButton(onClick = onMarkDelivered) {
                        Text(if (isSw) "Imefikishwa" else "Delivered")
                    }
                }
                if (doc.docType == "RECURRING_INVOICE" && onNextCycle != null) {
                    OutlinedButton(
                        onClick = onNextCycle,
                        modifier = Modifier.testTag("next_cycle_doc_${doc.id}")
                    ) {
                        Icon(Icons.Filled.Repeat, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isSw) "Mzunguko Mpya" else "Next Cycle")
                    }
                }
                IconButton(onClick = onShare) {
                    Icon(Icons.Filled.Share, contentDescription = "Share document")
                }
                IconButton(onClick = onPrint) {
                    Icon(Icons.Filled.Print, contentDescription = "Print document")
                }
                if (doc.status == "OPEN") {
                    TextButton(onClick = onCancel) {
                        Text(if (isSw) "Ghairi" else "Cancel", color = posColors.danger)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewSaleDocumentDialog(
    docType: String,
    state: PosUiState,
    onDismiss: () -> Unit,
    onSave: (SaleDocument) -> Unit
) {
    val isSw = state.language == "sw"
    val currency = state.activeBusiness?.currency ?: "TZS"
    var selectedCustomer by remember { mutableStateOf<Customer?>(state.customers.firstOrNull()) }
    var custExpanded by remember { mutableStateOf(false) }
    var selectedProduct by remember { mutableStateOf<Product?>(state.products.firstOrNull()) }
    var prodExpanded by remember { mutableStateOf(false) }
    var qtyText by remember { mutableStateOf("1") }
    val lines = remember { mutableStateListOf<Triple<Product, Long, Long>>() }

    var shippingAddress by remember { mutableStateOf("") }
    var driverName by remember { mutableStateOf("") }
    var vehicleNumber by remember { mutableStateOf("") }
    var dueDateIso by remember { mutableStateOf("") }
    var advanceText by remember { mutableStateOf("") }
    var recurrenceDaysText by remember { mutableStateOf(if (docType == "RECURRING_INVOICE") "30" else "0") }
    var notes by remember { mutableStateOf("") }

    val subtotalMinor = lines.sumOf { (p, q, pr) -> q * pr }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                when (docType) {
                    "SALE_ORDER" -> if (isSw) "Oda Mpya ya Mauzo" else "New Sale Order"
                    "PROFORMA" -> if (isSw) "Ankara Awali Mpya" else "New Pro-forma Invoice"
                    "DELIVERY_CHALLAN" -> if (isSw) "Delivery Challan Mpya" else "New Delivery Challan"
                    else -> if (isSw) "Ankara Endelevu Mpya" else "New Recurring Invoice"
                }
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExposedDropdownMenuBox(expanded = custExpanded, onExpandedChange = { custExpanded = it }) {
                    OutlinedTextField(
                        value = selectedCustomer?.name ?: "Walk-in Customer",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(state.strings.customers) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(custExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor()
                    )
                    ExposedDropdownMenu(expanded = custExpanded, onDismissRequest = { custExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text("Walk-in Customer") },
                            onClick = { selectedCustomer = null; custExpanded = false }
                        )
                        state.customers.forEach { c ->
                            DropdownMenuItem(
                                text = { Text("${c.name} (${c.phone})") },
                                onClick = { selectedCustomer = c; custExpanded = false }
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    ExposedDropdownMenuBox(
                        expanded = prodExpanded,
                        onExpandedChange = { prodExpanded = it },
                        modifier = Modifier.weight(1.7f)
                    ) {
                        OutlinedTextField(
                            value = selectedProduct?.name ?: "Pick Product",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Product") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(prodExpanded) },
                            modifier = Modifier.fillMaxWidth().menuAnchor()
                        )
                        ExposedDropdownMenu(expanded = prodExpanded, onDismissRequest = { prodExpanded = false }) {
                            state.products.forEach { p ->
                                DropdownMenuItem(
                                    text = { Text("${p.name} (${MoneyFormatter.format(p.sellingPriceMinor, currency)})") },
                                    onClick = { selectedProduct = p; prodExpanded = false }
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Qty") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(0.7f)
                    )
                    FilledTonalButton(
                        onClick = {
                            val p = selectedProduct ?: return@FilledTonalButton
                            val q = (qtyText.toLongOrNull() ?: 1L).coerceAtLeast(1L)
                            lines.add(Triple(p, q, p.sellingPriceMinor))
                        }
                    ) { Text("+") }
                }

                if (lines.isNotEmpty()) {
                    HorizontalDivider()
                    lines.forEachIndexed { i, (p, q, price) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${i + 1}. ${p.name} x $q", style = MaterialTheme.typography.bodySmall)
                            Text(MoneyFormatter.format(q * price, currency), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Text(
                        text = "Subtotal: ${MoneyFormatter.format(subtotalMinor, currency)}",
                        fontWeight = FontWeight.Bold
                    )
                }

                if (docType == "DELIVERY_CHALLAN" || docType == "SALE_ORDER") {
                    OutlinedTextField(
                        value = shippingAddress,
                        onValueChange = { shippingAddress = it },
                        label = { Text(if (isSw) "Anwani ya Uwasilishaji" else "Shipping / Delivery Address") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = dueDateIso,
                        onValueChange = { dueDateIso = it },
                        label = { Text("Due / Delivery Date (YYYY-MM-DD)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (docType == "DELIVERY_CHALLAN") {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = driverName,
                            onValueChange = { driverName = it },
                            label = { Text("Driver") },
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = vehicleNumber,
                            onValueChange = { vehicleNumber = it },
                            label = { Text("Vehicle #") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                if (docType == "SALE_ORDER") {
                    OutlinedTextField(
                        value = advanceText,
                        onValueChange = { advanceText = it },
                        label = { Text("Advance Paid ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (docType == "RECURRING_INVOICE") {
                    OutlinedTextField(
                        value = recurrenceDaysText,
                        onValueChange = { recurrenceDaysText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Repeat Every N Days (e.g., 30)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(if (isSw) "Maelezo" else "Notes") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = lines.isNotEmpty(),
                onClick = {
                    val advMinor = MoneyFormatter.parseInputToMinor(advanceText, currency)
                    val itemMaps = lines.map { (p, q, pr) ->
                        mapOf(
                            "productId" to p.id,
                            "name" to p.name,
                            "sku" to p.sku,
                            "qty" to q,
                            "unitPriceMinor" to pr,
                            "unitCostMinor" to p.purchasePriceMinor,
                            "lineDiscountMinor" to 0L,
                            "taxRateBps" to p.taxRateBps,
                            "netLineMinor" to (q * pr)
                        )
                    }
                    onSave(
                        SaleDocument(
                            docType = docType,
                            branchId = state.activeBranch?.id.orEmpty(),
                            customerId = selectedCustomer?.id.orEmpty(),
                            customerName = selectedCustomer?.name ?: "Walk-in Customer",
                            customerPhone = selectedCustomer?.phone.orEmpty(),
                            shippingAddress = shippingAddress.trim(),
                            driverName = driverName.trim(),
                            vehicleNumber = vehicleNumber.trim(),
                            dueDateIso = dueDateIso.trim(),
                            recurrenceDays = recurrenceDaysText.toLongOrNull() ?: 0L,
                            status = "OPEN",
                            subtotalMinor = subtotalMinor,
                            discountMinor = 0L,
                            taxMinor = 0L,
                            totalMinor = subtotalMinor,
                            advancePaidMinor = advMinor,
                            items = itemMaps,
                            notes = notes.trim()
                        )
                    )
                },
                modifier = Modifier.testTag("confirm_save_sale_doc")
            ) {
                Text(if (isSw) "Hifadhi" else "Save Document")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

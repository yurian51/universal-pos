package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Discount
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.finance.MoneyFormatter
import com.example.domain.finance.PosCalculator
import com.example.domain.model.DiningTable
import com.example.domain.model.PosPermission
import com.example.domain.model.Product
import com.example.domain.model.Sale
import com.example.ui.PosUiState
import com.example.ui.PosViewModel
import com.example.ui.hardware.BarcodeScannerDialog
import com.example.ui.hardware.rememberCameraPermissionForScanner
import com.example.ui.theme.LocalPosColors
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll

@Composable
fun PosTerminalScreen(
    state: PosUiState,
    viewModel: PosViewModel,
    onOpenScanCheckout: () -> Unit = {}
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var showCheckoutDialog by remember { mutableStateOf(false) }
    var showCustomerDialog by remember { mutableStateOf(false) }
    var showDiscountDialog by remember { mutableStateOf(false) }
    var showParkedDialog by remember { mutableStateOf(false) }
    var showQuotationsDialog by remember { mutableStateOf(false) }
    var showTablesDialog by remember { mutableStateOf(false) }
    var showSalesHistoryDialog by remember { mutableStateOf(false) }
    var showInvoiceOptionsDialog by remember { mutableStateOf(false) }
    var showCameraScanner by remember { mutableStateOf(false) }
    var showReceiptScanner by remember { mutableStateOf(false) }
    var scannerCartFeedback by remember { mutableStateOf<String?>(null) }
    var scannerCartError by remember { mutableStateOf(false) }
    var refundTargetSale by remember { mutableStateOf<Sale?>(null) }
    val localProducts by viewModel.localProducts.collectAsStateWithLifecycle()
    val launchBarcodeScanner = rememberCameraPermissionForScanner(
        onLaunchScanner = {
            scannerCartFeedback = null
            scannerCartError = false
            showCameraScanner = true
        }
    )
    val launchReceiptScanner = rememberCameraPermissionForScanner(
        onLaunchScanner = { showReceiptScanner = true }
    )

    val searchFocus = remember { FocusRequester() }
    val currency = state.activeBusiness?.currency ?: "TZS"
    val branchId = state.activeBranch?.id
    val pharmacyEnabled = state.activeBusiness?.enablePharmacyModule == true
    val restaurantEnabled = state.activeBusiness?.enableRestaurantModule == true

    val branchProducts = remember(state.products, branchId) {
        state.products.filter { branchId == null || it.branchId == branchId || it.branchId.isBlank() }
    }
    val categories = remember(branchProducts) {
        listOf("All") + branchProducts.map { it.category }.distinct().sorted()
    }
    val filteredProducts = remember(branchProducts, searchQuery, selectedCategory) {
        branchProducts.filter { p ->
            val catMatch = selectedCategory == "All" || p.category == selectedCategory
            val qMatch = searchQuery.isBlank() ||
                p.name.contains(searchQuery, true) ||
                p.sku.contains(searchQuery, true) ||
                p.barcode.contains(searchQuery, true)
            catMatch && qMatch
        }
    }

    val canViewSales = state.hasPermission(PosPermission.VIEW_SALES)
    val canCreateSales = state.hasPermission(PosPermission.CREATE_SALES)
    val canApplyDiscounts = state.hasPermission(PosPermission.APPLY_DISCOUNTS)
    val canEditTransactions = state.hasPermission(PosPermission.EDIT_TRANSACTIONS)

    if (!canViewSales && !canCreateSales) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("POS Register Restricted", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Your assigned role (${state.activeMember?.role ?: "Guest"}) does not include VIEW_SALES or CREATE_SALES permissions.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalPosColors.current.mutedText
                    )
                }
            }
        }
        return
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    when (event.key) {
                        Key.F1 -> { searchFocus.requestFocus(); true }
                        Key.F2 -> { if (canCreateSales) showCustomerDialog = true; true }
                        Key.F3 -> { if (canApplyDiscounts) showDiscountDialog = true; true }
                        Key.F4 -> { if (canCreateSales && state.cartItems.isNotEmpty()) showCheckoutDialog = true; true }
                        Key.F8 -> { if (canCreateSales && state.cartItems.isNotEmpty()) viewModel.holdCurrentSale("Parked at POS"); true }
                        Key.Escape -> {
                            showCheckoutDialog = false
                            showCustomerDialog = false
                            showDiscountDialog = false
                            showParkedDialog = false
                            showQuotationsDialog = false
                            showTablesDialog = false
                            showSalesHistoryDialog = false
                            refundTargetSale = null
                            true
                        }
                        else -> false
                    }
                } else false
            }
    ) {
        val isWide = maxWidth >= 780.dp
        if (isWide) {
            Row(modifier = Modifier.fillMaxSize().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CatalogPane(
                    modifier = Modifier.weight(0.58f).fillMaxHeight(),
                    searchQuery = searchQuery,
                    onSearchChange = { searchQuery = it },
                    onScanSubmit = {
                        if (viewModel.scanBarcodeOrSku(searchQuery)) searchQuery = ""
                    },
                    categories = categories,
                    selectedCategory = selectedCategory,
                    onCategorySelect = { selectedCategory = it },
                    products = filteredProducts,
                    currency = currency,
                    useWholesale = state.selectedCustomer?.priceTier == "WHOLESALE",
                    pharmacyEnabled = pharmacyEnabled,
                    searchHint = state.strings.searchProductsHint,
                    searchFocus = searchFocus,
                    onOpenCameraScanner = launchBarcodeScanner,
                    onOpenScanCheckout = onOpenScanCheckout,
                    onProductTap = { viewModel.addProductToCart(it) }
                )
                CartPane(
                    modifier = Modifier.weight(0.42f).fillMaxHeight(),
                    state = state,
                    viewModel = viewModel,
                    restaurantEnabled = restaurantEnabled,
                    onOpenCustomer = { showCustomerDialog = true },
                    onOpenDiscount = { showDiscountDialog = true },
                    onOpenParked = { showParkedDialog = true },
                    onOpenQuotations = { showQuotationsDialog = true },
                    onOpenTables = { showTablesDialog = true },
                    onOpenHistory = { showSalesHistoryDialog = true },
                    onOpenInvoiceOptions = { showInvoiceOptionsDialog = true },
                    onCheckout = { showCheckoutDialog = true }
                )
            }
        } else {
            Column(modifier = Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CatalogPane(
                    modifier = Modifier.weight(0.52f).fillMaxWidth(),
                    searchQuery = searchQuery,
                    onSearchChange = { searchQuery = it },
                    onScanSubmit = {
                        if (viewModel.scanBarcodeOrSku(searchQuery)) searchQuery = ""
                    },
                    categories = categories,
                    selectedCategory = selectedCategory,
                    onCategorySelect = { selectedCategory = it },
                    products = filteredProducts,
                    currency = currency,
                    useWholesale = state.selectedCustomer?.priceTier == "WHOLESALE",
                    pharmacyEnabled = pharmacyEnabled,
                    searchHint = state.strings.searchProductsHint,
                    searchFocus = searchFocus,
                    onOpenCameraScanner = launchBarcodeScanner,
                    onOpenScanCheckout = onOpenScanCheckout,
                    onProductTap = { viewModel.addProductToCart(it) }
                )
                CartPane(
                    modifier = Modifier.weight(0.48f).fillMaxWidth(),
                    state = state,
                    viewModel = viewModel,
                    restaurantEnabled = restaurantEnabled,
                    onOpenCustomer = { showCustomerDialog = true },
                    onOpenDiscount = { showDiscountDialog = true },
                    onOpenParked = { showParkedDialog = true },
                    onOpenQuotations = { showQuotationsDialog = true },
                    onOpenTables = { showTablesDialog = true },
                    onOpenHistory = { showSalesHistoryDialog = true },
                    onOpenInvoiceOptions = { showInvoiceOptionsDialog = true },
                    onCheckout = { showCheckoutDialog = true }
                )
            }
        }
    }

    if (showCheckoutDialog) {
        CheckoutDialog(
            currency = currency,
            totalMinor = state.cartTotals.totalMinor,
            isOfflineMode = state.isOfflineMode,
            hasCustomer = state.selectedCustomer != null,
            requiresPrescription = pharmacyEnabled && state.cartItems.any { it.requiresPrescription },
            tableNames = if (restaurantEnabled) state.diningTables.map { it.name } else emptyList(),
            selectedCustomer = state.selectedCustomer,
            loyaltyPointsRedeemed = state.loyaltyPointsRedeemed,
            currentCartDiscountMinor = state.cartDiscountMinor,
            onRedeemLoyaltyPoints = { pts, newDiscMinor ->
                viewModel.setLoyaltyPointsRedeemed(pts)
                viewModel.applyCartDiscount(newDiscMinor, state.cartDiscountPercent)
            },
            onApplyPromoDiscount = { discMinor, discPct, _ ->
                viewModel.applyCartDiscount(discMinor, discPct)
            },
            onDismiss = { showCheckoutDialog = false },
            onConfirmSaleSaveOnly = { payments, note, rxRef, tableName ->
                viewModel.submitSale(payments, note, rxRef, tableName, openReceipt = false)
                showCheckoutDialog = false
            },
            onConfirmSale = { payments, note, rxRef, tableName ->
                viewModel.submitSale(payments, note, rxRef, tableName, openReceipt = true)
                showCheckoutDialog = false
            }
        )
    }

    if (showCustomerDialog) {
        CustomerPickerDialog(
            customers = state.customers,
            onSelect = {
                viewModel.selectCustomer(it)
                showCustomerDialog = false
            },
            onDismiss = { showCustomerDialog = false }
        )
    }

    if (showDiscountDialog) {
        var discAmt by remember { mutableStateOf("") }
        var discPct by remember { mutableStateOf(state.cartDiscountPercent.toString()) }
        AlertDialog(
            onDismissRequest = { showDiscountDialog = false },
            title = { Text("Cart Discount (F3)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = discPct,
                        onValueChange = { discPct = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Discount % (0-100)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = discAmt,
                        onValueChange = { discAmt = it },
                        label = { Text("Fixed Discount ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.applyCartDiscount(
                        MoneyFormatter.parseInputToMinor(discAmt, currency),
                        discPct.toIntOrNull() ?: 0
                    )
                    showDiscountDialog = false
                }) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = { showDiscountDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showParkedDialog) {
        AlertDialog(
            onDismissRequest = { showParkedDialog = false },
            title = { Text("Parked / Held Sales (${state.parkedCarts.size})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.parkedCarts.isEmpty()) {
                        Text("No parked transactions.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        state.parkedCarts.forEach { parked ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(parked.customerName, fontWeight = FontWeight.SemiBold)
                                        Text(parked.note.ifBlank { "Held cart" }, style = MaterialTheme.typography.labelSmall)
                                    }
                                    if (canCreateSales) {
                                        TextButton(onClick = {
                                            viewModel.resumeParkedCart(parked)
                                            showParkedDialog = false
                                        }) { Text("Resume") }
                                    }
                                    if (canEditTransactions) {
                                        IconButton(onClick = { viewModel.deleteParkedCart(parked.localId) }) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Cancel parked sale")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showParkedDialog = false }) { Text("Close") } }
        )
    }

    if (showQuotationsDialog) {
        QuotationsDialog(
            quotations = state.quotations,
            currency = currency,
            canSaveCurrent = state.cartItems.isNotEmpty(),
            onSaveCurrentAsQuote = { note ->
                viewModel.saveAsQuotation(note)
                showQuotationsDialog = false
            },
            onConvertToSale = { quote ->
                viewModel.convertQuotationToCart(quote)
                showQuotationsDialog = false
            },
            onDismiss = { showQuotationsDialog = false }
        )
    }

    if (showTablesDialog && restaurantEnabled) {
        TablesAndKdsDialog(
            tables = state.diningTables,
            onSaveTable = { viewModel.saveDiningTable(it) },
            onDismiss = { showTablesDialog = false }
        )
    }

    if (showSalesHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showSalesHistoryDialog = false },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Sales History & Refunds", modifier = Modifier.weight(1f))
                    OutlinedButton(
                        onClick = launchReceiptScanner,
                        modifier = Modifier.testTag("history_scan_receipt_qr_button")
                    ) {
                        Icon(Icons.Filled.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Scan QR")
                    }
                }
            },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.sales.take(25), key = { it.id }) { sale ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("${sale.receiptNumber} • ${MoneyFormatter.format(sale.totalMinor, currency)}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                                    Text("${sale.customerName} • ${sale.status}", style = MaterialTheme.typography.labelSmall)
                                }
                                TextButton(onClick = { viewModel.showReceiptPreview(sale) }) { Text("Receipt (QR)") }
                                if (PosCalculator.maxRefundableAmount(sale.totalMinor, sale.refundedMinor) > 0L &&
                                    state.hasPermission(PosPermission.PROCESS_REFUNDS)
                                ) {
                                    TextButton(onClick = {
                                        showSalesHistoryDialog = false
                                        refundTargetSale = sale
                                    }) { Text("Refund") }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSalesHistoryDialog = false }) { Text("Close") } }
        )
    }

    refundTargetSale?.let { target ->
        RefundDialog(
            sale = target,
            currency = currency,
            onDismiss = { refundTargetSale = null },
            onConfirm = { amt, reason, isExchange, restore, lines ->
                viewModel.processRefund(target, amt, reason, isExchange, restore, lines)
                refundTargetSale = null
            }
        )
    }

    if (showCameraScanner) {
        val totalCartUnits = state.cartItems.sumOf { it.qty }.toInt()
        val totalCartFormatted = MoneyFormatter.format(state.cartTotals.totalMinor, currency)
        fun processPosBarcodeScan(rawCode: String, keepOpen: Boolean) {
            val matchedCloud = viewModel.findProductByScannedCode(rawCode)
            val matchedRoom = if (matchedCloud == null) viewModel.findLocalProductByScannedCode(rawCode) else null
            val added = viewModel.scanBarcodeOrSku(rawCode)
            if (added) {
                val label = matchedCloud?.name ?: matchedRoom?.name ?: rawCode
                scannerCartFeedback = "Added $label to cart"
                scannerCartError = false
                if (!keepOpen) {
                    showCameraScanner = false
                }
            } else {
                val parsed = com.example.domain.engines.ScannedCodeParser.parse(rawCode)
                val lookup = parsed.primaryLookupCode.ifBlank { rawCode.trim() }
                scannerCartFeedback = "No catalog match for '$lookup'"
                scannerCartError = true
                searchQuery = lookup
                if (!keepOpen) {
                    showCameraScanner = false
                }
            }
        }
        BarcodeScannerDialog(
            title = "Scan Product / Receipt QR",
            products = branchProducts,
            localProducts = localProducts,
            sales = state.sales,
            currency = currency,
            allowContinuousMode = true,
            initialContinuousMode = true,
            cartItemCount = totalCartUnits,
            cartTotalFormatted = totalCartFormatted,
            lastCartFeedback = scannerCartFeedback,
            lastFeedbackIsError = scannerCartError,
            onBarcodeDetected = { code -> processPosBarcodeScan(code, keepOpen = false) },
            onScanResult = { result ->
                processPosBarcodeScan(result.rawValue, keepOpen = result.isContinuousScan)
            },
            onDismiss = { showCameraScanner = false }
        )
    }

    if (showReceiptScanner) {
        BarcodeScannerDialog(
            title = "Scan Receipt QR Code",
            sales = state.sales,
            currency = currency,
            allowContinuousMode = false,
            onBarcodeDetected = { code ->
                showReceiptScanner = false
                if (viewModel.scanBarcodeOrSku(code)) {
                    showSalesHistoryDialog = false
                }
            },
            onScanResult = { result ->
                showReceiptScanner = false
                if (viewModel.scanBarcodeOrSku(result.rawValue)) {
                    showSalesHistoryDialog = false
                }
            },
            onDismiss = { showReceiptScanner = false }
        )
    }

    if (showInvoiceOptionsDialog) {
        InvoiceOptionsDialog(
            state = state,
            currency = currency,
            onDismiss = { showInvoiceOptionsDialog = false },
            onApply = { taxOn, prefix, dueDate, chargeLabel, chargeMinor, roundStep ->
                viewModel.setTaxEnabled(taxOn)
                viewModel.setInvoicePrefixOverride(prefix)
                viewModel.setDueDateIso(dueDate)
                viewModel.setAdditionalCharges(chargeLabel, chargeMinor)
                viewModel.setRoundOffStep(roundStep)
                showInvoiceOptionsDialog = false
            }
        )
    }
}

@Composable
private fun CatalogPane(
    modifier: Modifier,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onScanSubmit: () -> Unit,
    categories: List<String>,
    selectedCategory: String,
    onCategorySelect: (String) -> Unit,
    products: List<Product>,
    currency: String,
    useWholesale: Boolean,
    pharmacyEnabled: Boolean,
    searchHint: String,
    searchFocus: FocusRequester,
    onOpenCameraScanner: () -> Unit,
    onOpenScanCheckout: () -> Unit,
    onProductTap: (Product) -> Unit
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(11.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("PRODUCT CATALOG", style = MaterialTheme.typography.labelSmall, color = LocalPosColors.current.accentBlue, fontWeight = FontWeight.Bold)
            Text("Find an item and add it to the sale", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text(searchHint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search") },
                trailingIcon = {
                    Row {
                        IconButton(onClick = onOpenCameraScanner, modifier = Modifier.testTag("pos_camera_scan_button")) {
                            Icon(Icons.Filled.CameraAlt, contentDescription = "Scan barcode with camera")
                        }
                        IconButton(onClick = onScanSubmit) {
                            Icon(Icons.Filled.QrCodeScanner, contentDescription = "Submit barcode or SKU")
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onScanSubmit() }),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(searchFocus)
                    .testTag("pos_search_input")
            )
            androidx.compose.material3.FilledTonalButton(
                onClick = onOpenScanCheckout,
                modifier = Modifier
                    .height(52.dp)
                    .testTag("pos_open_scan_checkout_button")
            ) {
                Icon(Icons.Filled.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Scan & Sell", maxLines = 1)
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(categories) { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { onCategorySelect(cat) },
                    label = { Text(cat) }
                )
            }
        }

        if (products.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxSize(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("No products available in this branch", style = MaterialTheme.typography.titleMedium)
                    Text("Add products or import a CSV catalog from Inventory.", style = MaterialTheme.typography.bodySmall, color = LocalPosColors.current.mutedText)
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 155.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(products, key = { it.id }) { prod ->
                    val price = if (useWholesale && prod.wholesalePriceMinor > 0L) prod.wholesalePriceMinor else prod.sellingPriceMinor
                    Card(
                        onClick = { onProductTap(prod) },
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = androidx.compose.foundation.BorderStroke(1.dp, LocalPosColors.current.border),
                        modifier = Modifier.testTag("pos_product_card_${prod.sku}")
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(prod.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text("SKU: ${prod.sku}", style = MaterialTheme.typography.labelSmall, color = LocalPosColors.current.mutedText)
                            if (pharmacyEnabled && (prod.requiresPrescription || prod.isQuarantined)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (prod.requiresPrescription) {
                                        Text(
                                            text = "Rx",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    if (prod.isQuarantined) {
                                        Text(
                                            text = "QUARANTINED",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LocalPosColors.current.danger,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = MoneyFormatter.format(price, currency),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "${prod.stockQty} ${prod.unit}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (prod.stockQty <= prod.minStockLevel) LocalPosColors.current.warning else LocalPosColors.current.mutedText
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CartPane(
    modifier: Modifier,
    state: PosUiState,
    viewModel: PosViewModel,
    restaurantEnabled: Boolean,
    onOpenCustomer: () -> Unit,
    onOpenDiscount: () -> Unit,
    onOpenParked: () -> Unit,
    onOpenQuotations: () -> Unit,
    onOpenTables: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenInvoiceOptions: () -> Unit,
    onCheckout: () -> Unit
) {
    val currency = state.activeBusiness?.currency ?: "TZS"
    val posColors = LocalPosColors.current
    val activePrefix = state.invoicePrefixOverride.ifBlank { state.activeBusiness?.prefixFor("SALE") ?: "INV" }

    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, posColors.border)
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(state.strings.cart, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("CURRENT ORDER", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                    }
                    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primaryContainer) {
                        Text("${state.cartItems.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp))
                    }
                }
                Row {
                    if (restaurantEnabled) {
                        IconButton(
                            onClick = onOpenTables,
                            modifier = Modifier.testTag("pos_tables_kds_button")
                        ) {
                            Icon(Icons.Filled.Restaurant, contentDescription = "Dining Tables & KDS")
                        }
                    }
                    IconButton(
                        onClick = onOpenQuotations,
                        modifier = Modifier.testTag("pos_quotations_button")
                    ) {
                        Icon(Icons.Filled.Description, contentDescription = "Quotations")
                    }
                    IconButton(onClick = onOpenCustomer) {
                        Icon(Icons.Filled.Person, contentDescription = "Select Customer (F2)")
                    }
                    if (state.hasPermission(PosPermission.APPLY_DISCOUNTS)) {
                        IconButton(onClick = onOpenDiscount) {
                            Icon(Icons.Filled.Discount, contentDescription = "Discount (F3)")
                        }
                    }
                    IconButton(onClick = onOpenParked) {
                        Icon(Icons.Filled.Restore, contentDescription = "Parked Sales")
                    }
                    if (state.hasPermission(PosPermission.VIEW_SALES)) {
                        IconButton(onClick = onOpenHistory) {
                            Icon(Icons.Filled.Receipt, contentDescription = "Sales & Refunds")
                        }
                    }
                    IconButton(
                        onClick = onOpenInvoiceOptions,
                        modifier = Modifier.testTag("pos_invoice_options_button")
                    ) {
                        Icon(Icons.Filled.Tune, contentDescription = "Invoice tax, charges & round-off options")
                    }
                }
            }

            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item {
                    FilterChip(
                        selected = state.taxEnabled,
                        onClick = { viewModel.setTaxEnabled(!state.taxEnabled) },
                        label = { Text(if (state.taxEnabled) "Tax: ON" else "No Tax", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("pos_tax_toggle_chip")
                    )
                }
                item {
                    FilterChip(
                        selected = false,
                        onClick = onOpenInvoiceOptions,
                        label = {
                            val chg = if (state.selectedAdditionalChargeMinor > 0L) " · +${MoneyFormatter.format(state.selectedAdditionalChargeMinor, currency)}" else ""
                            val due = if (state.selectedDueDateIso.isNotBlank()) " · Due ${state.selectedDueDateIso}" else ""
                            Text("#$activePrefix$chg$due", style = MaterialTheme.typography.labelSmall)
                        },
                        modifier = Modifier.testTag("pos_invoice_meta_chip")
                    )
                }
            }

            if (state.selectedCustomer != null) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
                ) {
                    Text(
                        text = "${state.selectedCustomer.name} (${state.selectedCustomer.priceTier})",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            HorizontalDivider(color = posColors.border)

            if (state.cartItems.isEmpty()) {
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(state.strings.emptyCart, style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    items(state.cartItems, key = { it.productId }) { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(item.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val activeUnitLabel = if (item.isSecondaryUnit && item.secondaryUnitName.isNotBlank()) item.secondaryUnitName else item.unit
                                Text("${MoneyFormatter.format(item.unitPriceMinor, currency)} x ${item.qty} $activeUnitLabel", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                if (item.secondaryUnitName.isNotBlank() && item.unitConversionFactor > 1L) {
                                    TextButton(
                                        onClick = { viewModel.toggleCartItemUnit(item.productId) },
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                                    ) {
                                        Text(
                                            "Unit: $activeUnitLabel ⇄ (${item.unitConversionFactor} ${item.secondaryUnitName}/${item.unit})",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { viewModel.updateCartQuantity(item.productId, -1) }) {
                                    Icon(Icons.Filled.Remove, contentDescription = "Decrease qty", modifier = Modifier.size(18.dp))
                                }
                                Text("${item.qty}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                IconButton(onClick = { viewModel.updateCartQuantity(item.productId, 1) }) {
                                    Icon(Icons.Filled.Add, contentDescription = "Increase qty", modifier = Modifier.size(18.dp))
                                }
                            }
                            Text(
                                text = MoneyFormatter.format(item.netLineMinor, currency),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        HorizontalDivider(color = posColors.border)
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(state.strings.subtotal, style = MaterialTheme.typography.bodySmall)
                    Text(MoneyFormatter.format(state.cartTotals.subtotalMinor, currency), style = MaterialTheme.typography.labelMedium)
                }
                if (state.cartTotals.totalDiscountMinor > 0L) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(state.strings.discount, style = MaterialTheme.typography.bodySmall, color = posColors.warning)
                        Text("-${MoneyFormatter.format(state.cartTotals.totalDiscountMinor, currency)}", style = MaterialTheme.typography.labelMedium, color = posColors.warning)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(state.strings.taxVat, style = MaterialTheme.typography.bodySmall)
                    Text(MoneyFormatter.format(state.cartTotals.taxMinor, currency), style = MaterialTheme.typography.labelMedium)
                }
                if (state.cartTotals.additionalChargeMinor > 0L) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(state.cartTotals.additionalChargeLabel.ifBlank { "Extra Charge" }, style = MaterialTheme.typography.bodySmall)
                        Text("+${MoneyFormatter.format(state.cartTotals.additionalChargeMinor, currency)}", style = MaterialTheme.typography.labelMedium)
                    }
                }
                if (state.cartTotals.roundOffMinor != 0L) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Round-off", style = MaterialTheme.typography.bodySmall)
                        val sign = if (state.cartTotals.roundOffMinor > 0L) "+" else "-"
                        Text("$sign${MoneyFormatter.format(kotlin.math.abs(state.cartTotals.roundOffMinor), currency)}", style = MaterialTheme.typography.labelMedium)
                    }
                }
                Text(
                    text = if (!state.taxEnabled) "Tax disabled for this invoice"
                    else if (state.activeBusiness?.taxInclusivePricing == true) "Tax included in selling prices"
                    else "Tax added on top of selling prices",
                    style = MaterialTheme.typography.labelSmall,
                    color = posColors.mutedText
                )
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(state.strings.total, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(MoneyFormatter.format(state.cartTotals.totalMinor, currency), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            val canCreateSales = state.hasPermission(PosPermission.CREATE_SALES)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    enabled = canCreateSales && state.cartItems.isNotEmpty(),
                    onClick = { viewModel.holdCurrentSale("Parked at register") },
                    modifier = Modifier.weight(0.38f)
                ) {
                    Icon(Icons.Filled.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(state.strings.holdSale, maxLines = 1)
                }
                Button(
                    enabled = canCreateSales && state.cartItems.isNotEmpty(),
                    onClick = onCheckout,
                    modifier = Modifier.weight(0.62f).testTag("pos_checkout_button")
                ) {
                    Text(state.strings.checkout, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun QuotationsDialog(
    quotations: List<Sale>,
    currency: String,
    canSaveCurrent: Boolean,
    onSaveCurrentAsQuote: (String) -> Unit,
    onConvertToSale: (Sale) -> Unit,
    onDismiss: () -> Unit
) {
    var quoteNote by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quotations (${quotations.size})") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (canSaveCurrent) {
                    OutlinedTextField(
                        value = quoteNote,
                        onValueChange = { quoteNote = it },
                        label = { Text("Quote Note / Validity") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { onSaveCurrentAsQuote(quoteNote.trim()) },
                        modifier = Modifier.fillMaxWidth().testTag("save_quotation_button")
                    ) {
                        Text("Save Current Cart as Quotation")
                    }
                    HorizontalDivider()
                }
                if (quotations.isEmpty()) {
                    Text("No open quotations.", style = MaterialTheme.typography.bodySmall)
                } else {
                    quotations.forEach { quote ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("${quote.receiptNumber} • ${MoneyFormatter.format(quote.totalMinor, currency)}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                                    Text(quote.customerName, style = MaterialTheme.typography.labelSmall)
                                }
                                TextButton(onClick = { onConvertToSale(quote) }) {
                                    Text("Convert to Sale")
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TablesAndKdsDialog(
    tables: List<DiningTable>,
    onSaveTable: (DiningTable) -> Unit,
    onDismiss: () -> Unit
) {
    var newName by remember { mutableStateOf("") }
    var newSeats by remember { mutableStateOf("4") }
    val posColors = LocalPosColors.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Dining Tables & KDS (${tables.size})") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Table Name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = newSeats,
                        onValueChange = { newSeats = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Seats") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.width(80.dp)
                    )
                }
                Button(
                    enabled = newName.trim().isNotEmpty(),
                    onClick = {
                        onSaveTable(
                            DiningTable(
                                name = newName.trim(),
                                seats = (newSeats.toLongOrNull() ?: 4L).coerceIn(1L, 40L),
                                status = "AVAILABLE",
                                kitchenStatus = "SERVED"
                            )
                        )
                        newName = ""
                    },
                    modifier = Modifier.fillMaxWidth().testTag("add_dining_table_button")
                ) {
                    Text("Add Dining Table")
                }

                HorizontalDivider()
                if (tables.isEmpty()) {
                    Text("No dining tables configured yet.", style = MaterialTheme.typography.bodySmall)
                } else {
                    tables.forEach { tbl ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${tbl.name} (${tbl.seats} seats)", fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = "${tbl.status} • KDS: ${tbl.kitchenStatus}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (tbl.kitchenStatus == "READY") posColors.success else MaterialTheme.colorScheme.primary
                                    )
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("AVAILABLE", "OCCUPIED", "RESERVED").forEach { st ->
                                        FilterChip(
                                            selected = tbl.status == st,
                                            onClick = { onSaveTable(tbl.copy(status = st)) },
                                            label = { Text(st, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                    val nextKds = when (tbl.kitchenStatus) {
                                        "QUEUED" -> "PREPARING"
                                        "PREPARING" -> "READY"
                                        "READY" -> "SERVED"
                                        else -> "QUEUED"
                                    }
                                    OutlinedButton(onClick = { onSaveTable(tbl.copy(kitchenStatus = nextKds)) }) {
                                        Text("KDS -> $nextKds", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InvoiceOptionsDialog(
    state: PosUiState,
    currency: String,
    onDismiss: () -> Unit,
    onApply: (
        taxEnabled: Boolean,
        prefixOverride: String,
        dueDateIso: String,
        chargeLabel: String,
        chargeMinor: Long,
        roundOffStepMinor: Long?
    ) -> Unit
) {
    var taxEnabled by remember { mutableStateOf(state.taxEnabled) }
    var prefix by remember { mutableStateOf(state.invoicePrefixOverride.ifBlank { state.activeBusiness?.prefixFor("SALE") ?: "INV" }) }
    var dueDate by remember { mutableStateOf(state.selectedDueDateIso) }
    var chargeLabel by remember { mutableStateOf(state.selectedAdditionalChargeLabel.ifBlank { "Delivery / Packaging" }) }
    var chargeAmountInput by remember {
        mutableStateOf(
            if (state.selectedAdditionalChargeMinor > 0L) {
                MoneyFormatter.minorToPlainInput(state.selectedAdditionalChargeMinor, currency)
            } else ""
        )
    }
    var roundStep by remember {
        mutableStateOf(state.selectedRoundOffStepMinor ?: state.activeBusiness?.roundOffStepMinor ?: 0L)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Invoice Billing Options") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Apply Tax on Invoice", style = MaterialTheme.typography.bodyMedium)
                    androidx.compose.material3.Switch(
                        checked = taxEnabled,
                        onCheckedChange = { taxEnabled = it },
                        modifier = Modifier.testTag("invoice_opt_tax_switch")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = prefix,
                        onValueChange = { prefix = it.uppercase().take(10) },
                        label = { Text("Invoice Prefix") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("invoice_opt_prefix_input")
                    )
                    OutlinedTextField(
                        value = dueDate,
                        onValueChange = { dueDate = it },
                        label = { Text("Due Date (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier.weight(1.3f).testTag("invoice_opt_due_date_input")
                    )
                }
                OutlinedTextField(
                    value = chargeLabel,
                    onValueChange = { chargeLabel = it },
                    label = { Text("Additional Charge Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = chargeAmountInput,
                    onValueChange = { chargeAmountInput = it },
                    label = { Text("Additional Charge Amount ($currency)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("invoice_opt_charge_input")
                )
                Text("Round-Off Step", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0L to "Off", 1L to "1", 10L to "10", 50L to "50", 100L to "100").forEach { (step, label) ->
                        FilterChip(
                            selected = roundStep == step,
                            onClick = { roundStep = step },
                            label = { Text(label) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val chgMinor = MoneyFormatter.parseInputToMinor(chargeAmountInput, currency)
                    onApply(taxEnabled, prefix.trim(), dueDate.trim(), chargeLabel.trim(), chgMinor, roundStep)
                },
                modifier = Modifier.testTag("invoice_opt_apply_button")
            ) { Text("Apply") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}


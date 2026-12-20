package space.altavox.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import space.altavox.data.security.PosLocalPreferences
import space.altavox.data.security.PosPreferencesStore
import space.altavox.domain.engines.BasketIntelligenceEngine
import space.altavox.domain.engines.ScannedCodeParser
import space.altavox.domain.finance.CartItem
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.inventory.CatalogSearchIndex
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.Product
import space.altavox.domain.model.RolePermissionMatrix
import space.altavox.domain.model.Sale
import space.altavox.ui.PosUiState
import space.altavox.ui.PosViewModel
import space.altavox.ui.components.AnimatedSegmentedToggle
import space.altavox.ui.components.LiveTillDrawerPill
import space.altavox.ui.components.ManagerPinOverrideDialog
import space.altavox.ui.components.PosPriceOverrideKeypadDialog
import space.altavox.ui.components.PosQuantityKeypadDialog
import space.altavox.ui.components.PosTillDrawerSheet
import space.altavox.ui.components.SegmentedOption
import space.altavox.ui.components.ZeroPriceQuickSetDialog
import space.altavox.ui.hardware.BarcodeScannerDialog
import space.altavox.ui.hardware.ReceiptPrinterStatusPill
import space.altavox.ui.hardware.ReceiptPrinterUtilityDialog
import space.altavox.ui.hardware.rememberCameraPermissionForScanner
import space.altavox.ui.hardware.rememberSeamlessReceiptPrinter
import space.altavox.ui.theme.BrandDeepNavy
import space.altavox.ui.theme.BrandEmerald
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

@Composable
fun PosTerminalScreen(
    state: PosUiState,
    viewModel: PosViewModel,
    onOpenScanCheckout: () -> Unit = {},
    onOpenInventoryItem: (Product) -> Unit = {},
    prefs: PosLocalPreferences = PosLocalPreferences(),
    prefsStore: PosPreferencesStore? = null
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var compactTab by remember { mutableIntStateOf(0) } // 0 = Catalog, 1 = Cart
    var showCheckoutDialog by remember { mutableStateOf(false) }
    var showCustomerDialog by remember { mutableStateOf(false) }
    var showBillDiscountDialog by remember { mutableStateOf(false) }
    var showHoldDialog by remember { mutableStateOf(false) }
    var showParkedDialog by remember { mutableStateOf(false) }
    var showQuotationsDialog by remember { mutableStateOf(false) }
    var showTablesDialog by remember { mutableStateOf(false) }
    var showSalesHistoryDialog by remember { mutableStateOf(false) }
    var showInvoiceOptionsDialog by remember { mutableStateOf(false) }
    var showPrinterUtilityDialog by remember { mutableStateOf(false) }
    var showTillDrawerSheet by remember { mutableStateOf(false) }
    var showCameraScanner by remember { mutableStateOf(false) }
    var showReceiptScanner by remember { mutableStateOf(false) }
    var scannerCartFeedback by remember { mutableStateOf<String?>(null) }
    var scannerCartError by remember { mutableStateOf(false) }
    var refundTargetSale by remember { mutableStateOf<Sale?>(null) }

    val printerController = rememberSeamlessReceiptPrinter(
        preferredPrinterAddress = prefs.preferredPrinterAddress,
        preferredPrinterName = prefs.preferredPrinterName,
        prefsStore = prefsStore
    )

    // Line-item interactive dialogs
    var qtyEditTarget by remember { mutableStateOf<CartItem?>(null) }
    var priceEditTarget by remember { mutableStateOf<CartItem?>(null) }
    var pendingPriceOverrideValue by remember { mutableStateOf<Long?>(null) }
    var lineDiscountTarget by remember { mutableStateOf<CartItem?>(null) }
    var removeConfirmTarget by remember { mutableStateOf<CartItem?>(null) }
    var pendingZeroPriceMinor by remember { mutableStateOf<Long?>(null) }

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
    val posScope = rememberCoroutineScope()
    var localListViewOverride by remember(prefs.posCatalogListView) { mutableStateOf<Boolean?>(null) }
    val catalogIsListView = localListViewOverride ?: prefs.posCatalogListView
    val onToggleCatalogListView: (Boolean) -> Unit = { next ->
        localListViewOverride = next
        if (prefsStore != null) {
            posScope.launch { prefsStore.setPosCatalogListView(next) }
        }
    }
    val posColors = LocalPosColors.current
    val currency = state.activeBusiness?.currency?.ifBlank { "TZS" } ?: "TZS"
    val branchId = state.activeBranch?.id
    val pharmacyEnabled = state.activeBusiness?.enablePharmacyModule == true
    val restaurantEnabled = state.activeBusiness?.enableRestaurantModule == true
    val allowNegativeStock = state.activeBusiness?.allowNegativeStock == true
    val qtyDecimalPlaces = (state.activeBusiness?.quantityDecimalPlaces ?: 2L).toInt().coerceIn(0, 4)

    val branchProducts = remember(state.products, branchId) {
        state.products.filter { branchId == null || it.branchId == branchId || it.branchId.isBlank() }
    }
    val branchWarehouses = remember(state.warehouses, branchId) {
        state.warehouses.filter { branchId == null || it.branchId == branchId }
    }
    val warehouseNames = remember(branchWarehouses) { branchWarehouses.associate { it.id to it.name } }
    val defaultWarehouseName = remember(branchWarehouses) { (branchWarehouses.firstOrNull { it.isDefault } ?: branchWarehouses.firstOrNull())?.name }
    val haptic = LocalHapticFeedback.current
    val categories = remember(branchProducts) {
        listOf("All") + branchProducts.map { it.category }.distinct().sorted()
    }
    val categoryCounts = remember(branchProducts) {
        buildMap {
            put("All", branchProducts.size)
            branchProducts.groupingBy { it.category }.eachCount().forEach { (cat, count) ->
                put(cat, count)
            }
        }
    }
    val cartQtyByProductId = remember(state.cartItems) {
        state.cartItems.groupBy { it.productId }.mapValues { (_, items) ->
            items.sumOf { it.qty.coerceAtLeast(1L) }
        }
    }
    var debouncedSearchQuery by remember { mutableStateOf("") }
    LaunchedEffect(searchQuery) {
        if (searchQuery.isEmpty()) {
            debouncedSearchQuery = ""
        } else {
            delay(75L)
            debouncedSearchQuery = searchQuery
        }
    }
    val catalogSearchIndex = remember(branchProducts) {
        CatalogSearchIndex.fromProducts(branchProducts)
    }
    val filteredProducts = remember(catalogSearchIndex, debouncedSearchQuery, selectedCategory) {
        catalogSearchIndex.filter(debouncedSearchQuery, selectedCategory)
    }
    val isSw = state.language == "sw"
    val basketSuggestions = remember(state.cartItems, branchProducts, state.sales) {
        BasketIntelligenceEngine.suggestCompanions(
            cartItems = state.cartItems,
            branchProducts = branchProducts,
            sales = state.sales,
            limit = 5
        )
    }

    val canViewSales = state.hasPermission(PosPermission.VIEW_SALES)
    val canCreateSales = state.hasPermission(PosPermission.CREATE_SALES)
    val canApplyDiscounts = state.hasPermission(PosPermission.APPLY_DISCOUNTS)
    val canEditPosPrice = state.hasPermission(PosPermission.EDIT_POS_PRICE)
    val canEditTransactions = state.hasPermission(PosPermission.EDIT_TRANSACTIONS)
    val canReopenHeldBill = state.hasPermission(PosPermission.REOPEN_HELD_BILL) || canEditTransactions || canCreateSales
    val maxDiscountCap = RolePermissionMatrix.maxDiscountPctFor(
        member = state.activeMember,
        business = state.activeBusiness,
        actorUid = state.userProfile?.userId ?: ""
    )

    if (!canViewSales && !canCreateSales) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("POS Register Restricted", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Your assigned role (${state.activeMember?.role ?: "Guest"}) does not include VIEW_SALES or CREATE_SALES permissions.",
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                }
            }
        }
        return
    }

    val onRequestRemoveLine: (CartItem) -> Unit = { line ->
        if (line.effectiveLineDiscountMinor > 0L) {
            removeConfirmTarget = line
        } else {
            viewModel.removeProductFromCart(line.lineId)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    when (event.key) {
                        Key.F1 -> {
                            compactTab = 0
                            searchFocus.requestFocus()
                            true
                        }
                        Key.F2 -> { if (canCreateSales) showCustomerDialog = true; true }
                        Key.F3 -> { if (state.cartItems.isNotEmpty()) showBillDiscountDialog = true; true }
                        Key.F4 -> { if (canCreateSales && state.cartItems.isNotEmpty()) showCheckoutDialog = true; true }
                        Key.F8 -> { if (canCreateSales && state.cartItems.isNotEmpty()) showHoldDialog = true; true }
                        Key.Escape -> {
                            showCheckoutDialog = false
                            showCustomerDialog = false
                            showBillDiscountDialog = false
                            showHoldDialog = false
                            showParkedDialog = false
                            showQuotationsDialog = false
                            showTablesDialog = false
                            showSalesHistoryDialog = false
                            refundTargetSale = null
                            qtyEditTarget = null
                            priceEditTarget = null
                            lineDiscountTarget = null
                            removeConfirmTarget = null
                            true
                        }
                        else -> false
                    }
                } else false
            }
    ) {
        val isWide = maxWidth >= 680.dp
        if (isWide) {
            Row(modifier = Modifier.fillMaxSize().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CatalogPane(
                    modifier = Modifier.weight(0.55f).fillMaxHeight(),
                    searchQuery = searchQuery,
                    onSearchChange = { searchQuery = it },
                    onScanSubmit = {
                        if (viewModel.scanBarcodeOrSku(searchQuery)) searchQuery = ""
                    },
                    categories = categories,
                    selectedCategory = selectedCategory,
                    onCategorySelect = { selectedCategory = it },
                    onClearFilters = {
                        searchQuery = ""
                        selectedCategory = "All"
                    },
                    products = filteredProducts,
                    pendingImagePathsByProductId = state.pendingImagePathsByProductId,
                    basketSuggestions = basketSuggestions,
                    isSw = isSw,
                    warehouseNames = warehouseNames,
                    defaultWarehouseName = defaultWarehouseName,
                    currency = currency,
                    useWholesale = state.selectedCustomer?.priceTier == "WHOLESALE",
                    pharmacyEnabled = pharmacyEnabled,
                    searchHint = state.strings.searchProductsHint,
                    searchFocus = searchFocus,
                    onOpenCameraScanner = launchBarcodeScanner,
                    onOpenScanCheckout = onOpenScanCheckout,
                    onProductTap = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.addProductToCart(it)
                    },
                    cartQtyByProductId = cartQtyByProductId,
                    categoryCounts = categoryCounts,
                    isListView = catalogIsListView,
                    onToggleListView = onToggleCatalogListView
                )
                CartPane(
                    modifier = Modifier.weight(0.45f).fillMaxHeight(),
                    state = state,
                    viewModel = viewModel,
                    printerController = printerController,
                    restaurantEnabled = restaurantEnabled,
                    allowNegativeStock = allowNegativeStock,
                    qtyDecimalPlaces = qtyDecimalPlaces,
                    onOpenCustomer = { showCustomerDialog = true },
                    onOpenDiscount = { showBillDiscountDialog = true },
                    onOpenParked = { showParkedDialog = true },
                    onOpenQuotations = { showQuotationsDialog = true },
                    onOpenTables = { showTablesDialog = true },
                    onOpenHistory = { showSalesHistoryDialog = true },
                    onOpenInvoiceOptions = { showInvoiceOptionsDialog = true },
                    onOpenPrinterUtility = { showPrinterUtilityDialog = true },
                    onOpenTillDrawer = { showTillDrawerSheet = true },
                    onOpenHoldPrompt = { showHoldDialog = true },
                    onScanOrSearch = launchBarcodeScanner,
                    onEditQty = { qtyEditTarget = it },
                    onEditPrice = { priceEditTarget = it },
                    onLineDiscount = { lineDiscountTarget = it },
                    onRemoveLine = onRequestRemoveLine,
                    onCheckout = { showCheckoutDialog = true }
                )
            }
        } else {
            // 360dp Compact Phone Layout: animated Catalog/Cart switcher + live till pill + sticky fast Pay bar
            Column(modifier = Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AnimatedSegmentedToggle(
                        options = listOf(
                            SegmentedOption(
                                label = if (isSw) "Katalogi" else "Catalog",
                                testTag = "pos_compact_tab_catalog",
                                icon = Icons.Filled.Storefront
                            ),
                            SegmentedOption(
                                label = if (isSw) "Kikapu (${state.cartItems.size})" else "Cart (${state.cartItems.size})",
                                testTag = "pos_compact_tab_cart",
                                icon = Icons.Filled.ShoppingCart
                            )
                        ),
                        selectedIndex = compactTab,
                        onSelect = { compactTab = it },
                        modifier = Modifier.weight(1f)
                    )
                    LiveTillDrawerPill(
                        openSession = state.openCashSession,
                        currency = currency,
                        isSw = isSw,
                        onClick = { showTillDrawerSheet = true }
                    )
                    ReceiptPrinterStatusPill(
                        controller = printerController,
                        onClick = { showPrinterUtilityDialog = true }
                    )
                }

                AnimatedContent(
                    targetState = compactTab,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(100)) },
                    label = "pos_compact_pane"
                ) { activeTab ->
                    if (activeTab == 0) {
                        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            CatalogPane(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                searchQuery = searchQuery,
                                onSearchChange = { searchQuery = it },
                                onScanSubmit = {
                                    if (viewModel.scanBarcodeOrSku(searchQuery)) searchQuery = ""
                                },
                                categories = categories,
                                selectedCategory = selectedCategory,
                                onCategorySelect = { selectedCategory = it },
                                onClearFilters = {
                                    searchQuery = ""
                                    selectedCategory = "All"
                                },
                                products = filteredProducts,
                                pendingImagePathsByProductId = state.pendingImagePathsByProductId,
                                basketSuggestions = basketSuggestions,
                                isSw = isSw,
                                warehouseNames = warehouseNames,
                                defaultWarehouseName = defaultWarehouseName,
                                currency = currency,
                                useWholesale = state.selectedCustomer?.priceTier == "WHOLESALE",
                                pharmacyEnabled = pharmacyEnabled,
                                searchHint = state.strings.searchProductsHint,
                                searchFocus = searchFocus,
                                onOpenCameraScanner = launchBarcodeScanner,
                                onOpenScanCheckout = onOpenScanCheckout,
                                onProductTap = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.addProductToCart(it)
                                },
                                cartQtyByProductId = cartQtyByProductId,
                                categoryCounts = categoryCounts,
                                isListView = catalogIsListView,
                                onToggleListView = onToggleCatalogListView
                            )
                            AnimatedVisibility(
                                visible = state.cartItems.isNotEmpty(),
                                enter = slideInVertically { it / 2 } + fadeIn(tween(160)),
                                exit = slideOutVertically { it / 2 } + fadeOut(tween(120))
                            ) {
                                val totalUnits = remember(state.cartItems) { state.cartItems.sumOf { it.qty.coerceAtLeast(1L) } }
                                Surface(
                                    color = MaterialTheme.colorScheme.primary,
                                    shape = RoundedCornerShape(18.dp),
                                    border = BorderStroke(1.dp, BrandEmerald.copy(alpha = 0.35f)),
                                    shadowElevation = 6.dp,
                                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().testTag("pos_compact_sticky_bar")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(
                                            Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    compactTab = 1
                                                }
                                                .padding(end = 6.dp, top = 2.dp, bottom = 2.dp)
                                        ) {
                                            Text(
                                                text = if (isSw) {
                                                    "$totalUnits · ${MoneyFormatter.format(state.cartTotals.totalMinor, currency)}"
                                                } else {
                                                    "$totalUnits unit(s) • ${MoneyFormatter.format(state.cartTotals.totalMinor, currency)}"
                                                },
                                                style = MaterialTheme.typography.titleSmall,
                                                fontFamily = JetBrainsMonoFamily,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = when {
                                                    state.isOfflineMode && isSw -> "Foleni ya Nje ya Mtandao (${state.activeBusiness?.offlineConflictPolicy ?: "RECONCILE"})"
                                                    state.isOfflineMode -> "Offline Queue (${state.activeBusiness?.offlineConflictPolicy ?: "RECONCILE"})"
                                                    isSw -> "Gusa Lipa au fungua Kikapu"
                                                    else -> "Tap Pay or open Cart"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.84f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            OutlinedButton(
                                                onClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    compactTab = 1
                                                },
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.45f)),
                                                colors = ButtonDefaults.outlinedButtonColors(
                                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                                ),
                                                modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_compact_view_cart_btn")
                                            ) { Text(if (isSw) "Kikapu" else "Cart") }
                                            Button(
                                                enabled = canCreateSales,
                                                onClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    showCheckoutDialog = true
                                                },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = BrandEmerald,
                                                    contentColor = BrandDeepNavy
                                                ),
                                                modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_compact_pay_btn")
                                            ) { Text(if (isSw) "Lipa" else "Pay", fontWeight = FontWeight.Bold) }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        CartPane(
                            modifier = Modifier.fillMaxSize(),
                            state = state,
                            viewModel = viewModel,
                            printerController = printerController,
                            restaurantEnabled = restaurantEnabled,
                            allowNegativeStock = allowNegativeStock,
                            qtyDecimalPlaces = qtyDecimalPlaces,
                            isCompact = true,
                            onOpenCustomer = { showCustomerDialog = true },
                            onOpenDiscount = { showBillDiscountDialog = true },
                            onOpenParked = { showParkedDialog = true },
                            onOpenQuotations = { showQuotationsDialog = true },
                            onOpenTables = { showTablesDialog = true },
                            onOpenHistory = { showSalesHistoryDialog = true },
                            onOpenInvoiceOptions = { showInvoiceOptionsDialog = true },
                            onOpenPrinterUtility = { showPrinterUtilityDialog = true },
                            onOpenTillDrawer = { showTillDrawerSheet = true },
                            onOpenHoldPrompt = { showHoldDialog = true },
                            onBrowseCatalog = { compactTab = 0 },
                            onScanOrSearch = {
                                compactTab = 0
                                launchBarcodeScanner()
                            },
                            onEditQty = { qtyEditTarget = it },
                            onEditPrice = { priceEditTarget = it },
                            onLineDiscount = { lineDiscountTarget = it },
                            onRemoveLine = onRequestRemoveLine,
                            onCheckout = { showCheckoutDialog = true }
                        )
                    }
                }
            }
        }
    }

    // Zero-Price Block Dialog ("Set selling price first" + link to Item)
    state.zeroPriceEditProduct?.let { zeroProd ->
        ZeroPriceQuickSetDialog(
            product = zeroProd,
            currency = currency,
            canEditPriceDirectly = state.hasPermission(PosPermission.MANAGE_INVENTORY) || canEditPosPrice,
            onOpenInventory = {
                viewModel.clearZeroPriceEditPrompt()
                onOpenInventoryItem(zeroProd)
            },
            onRequestManagerPin = { minor -> pendingZeroPriceMinor = minor },
            onSaveAndAdd = { minor ->
                viewModel.quickUpdateProductSellingPriceAndAdd(zeroProd, minor, pinOverrideAuthorized = false)
            },
            onDismiss = { viewModel.clearZeroPriceEditPrompt() }
        )
    }

    if (pendingZeroPriceMinor != null && state.zeroPriceEditProduct != null) {
        val targetProd = state.zeroPriceEditProduct!!
        val targetPrice = pendingZeroPriceMinor!!
        ManagerPinOverrideDialog(
            reason = "Authorize setting initial price for ${targetProd.name}",
            onVerifyPin = viewModel::verifyManagerPin,
            onApproved = {
                pendingZeroPriceMinor = null
                viewModel.quickUpdateProductSellingPriceAndAdd(targetProd, targetPrice, pinOverrideAuthorized = true)
            },
            onDismiss = { pendingZeroPriceMinor = null }
        )
    }

    qtyEditTarget?.let { target ->
        PosQuantityKeypadDialog(
            itemName = target.name,
            unitLabel = if (target.isSecondaryUnit && target.secondaryUnitName.isNotBlank()) target.secondaryUnitName else target.unit,
            initialQty = target.effectiveQty,
            decimalPlaces = qtyDecimalPlaces,
            availableStock = target.availableStock,
            isService = target.isService,
            allowNegativeStock = allowNegativeStock,
            onDismiss = { qtyEditTarget = null },
            onConfirm = { qtyBd ->
                viewModel.setCartQuantity(target.lineId, qtyBd)
                qtyEditTarget = null
            }
        )
    }

    priceEditTarget?.let { target ->
        PosPriceOverrideKeypadDialog(
            itemName = target.name,
            currency = currency,
            currentPriceMinor = target.unitPriceMinor,
            onDismiss = { priceEditTarget = null },
            onConfirm = { newMinor ->
                if (canEditPosPrice) {
                    viewModel.overrideCartItemPrice(target.lineId, newMinor, pinOverrideAuthorized = false)
                    priceEditTarget = null
                } else {
                    pendingPriceOverrideValue = newMinor
                }
            }
        )
    }

    if (pendingPriceOverrideValue != null && priceEditTarget != null) {
        val target = priceEditTarget!!
        val newPrice = pendingPriceOverrideValue!!
        ManagerPinOverrideDialog(
            reason = "Authorize POS price edit for ${target.name}",
            onVerifyPin = viewModel::verifyManagerPin,
            onApproved = {
                pendingPriceOverrideValue = null
                priceEditTarget = null
                viewModel.overrideCartItemPrice(target.lineId, newPrice, pinOverrideAuthorized = true, authorizedBy = "Manager PIN")
            },
            onDismiss = { pendingPriceOverrideValue = null }
        )
    }

    lineDiscountTarget?.let { target ->
        PosDiscountDialog(
            title = "Line Discount: ${target.name}",
            currency = currency,
            maxAllowedPct = maxDiscountCap,
            hasApplyDiscountPermission = canApplyDiscounts,
            baseSubtotalMinor = target.grossLineMinor,
            initialDiscountMinor = target.lineDiscountMinor,
            initialDiscountPercent = target.lineDiscountPercent,
            onVerifyManagerPin = viewModel::verifyManagerPin,
            onApply = { discMinor, discPct, pinAuth ->
                viewModel.applyLineDiscount(
                    lineIdOrProductId = target.lineId,
                    discountMinor = discMinor,
                    discountPercent = discPct,
                    pinOverrideAuthorized = pinAuth
                )
                lineDiscountTarget = null
            },
            onDismiss = { lineDiscountTarget = null }
        )
    }

    if (showBillDiscountDialog) {
        val afterLinesMinor = state.cartItems.sumOf { it.netLineMinor }
        PosDiscountDialog(
            title = "Bill Discount (F3)",
            currency = currency,
            maxAllowedPct = maxDiscountCap,
            hasApplyDiscountPermission = canApplyDiscounts,
            baseSubtotalMinor = afterLinesMinor,
            initialDiscountMinor = state.cartDiscountMinor,
            initialDiscountPercent = state.cartDiscountPercent,
            onVerifyManagerPin = viewModel::verifyManagerPin,
            onApply = { discMinor, discPct, pinAuth ->
                viewModel.applyCartDiscount(
                    discountMinor = discMinor,
                    discountPercent = discPct,
                    pinOverrideAuthorized = pinAuth
                )
                showBillDiscountDialog = false
            },
            onDismiss = { showBillDiscountDialog = false }
        )
    }

    removeConfirmTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { removeConfirmTarget = null },
            title = { Text("Remove discounted item?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Removing ${target.name} will discard its ${MoneyFormatter.format(target.effectiveLineDiscountMinor, currency)} line discount.",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.removeProductFromCart(target.lineId)
                        removeConfirmTarget = null
                    },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("confirm_remove_discounted_line")
                ) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { removeConfirmTarget = null }, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Text("Keep Item")
                }
            }
        )
    }

    if (showHoldDialog) {
        HoldBillNameDialog(
            defaultLabel = state.selectedCustomer?.name ?: "Counter Hold",
            reserveStock = state.activeBusiness?.reserveStockForParkedBills == true,
            onConfirmHold = { label ->
                viewModel.holdCurrentSale(label)
                showHoldDialog = false
            },
            onDismiss = { showHoldDialog = false }
        )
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
            customers = state.customers,
            onRecognizedCustomer = viewModel::selectRecognizedCustomer,
            onLookupRepeatVisitCoupon = viewModel::lookupRepeatVisitCoupon,
            onApplyRepeatVisitCouponDiscount = viewModel::applyRepeatVisitCouponDiscount,
            loyaltyPointsRedeemed = state.loyaltyPointsRedeemed,
            currentCartDiscountMinor = state.cartDiscountMinor,
            currentCartDiscountPercent = state.cartDiscountPercent,
            discountBaseMinor = (state.cartTotals.subtotalMinor - state.cartTotals.lineDiscountsMinor).coerceAtLeast(0L),
            promoCodes = state.activeBusiness?.promoCodes ?: space.altavox.domain.model.BusinessPromoDefaults.codes,
            businessTimeZone = state.activeBusiness?.timezone ?: "UTC",
            loyaltyPointValueMinor = state.activeBusiness?.loyaltyPointValueMinor ?: 100L,
            effectiveDiscountMinor = state.cartTotals.cartDiscountMinor,
            isSwahili = state.language == "sw",
            onApplyManualDiscount = { discMinor, discPct, pinAuth -> viewModel.applyCartDiscount(discMinor, discPct, pinOverrideAuthorized = pinAuth, authorizedBy = if (pinAuth) "Manager PIN" else "") },
            onRedeemLoyaltyPoints = { pts, newDiscMinor ->
                viewModel.applyLoyaltyDiscount(pts, newDiscMinor)
            },
            onApplyPromoDiscount = { discMinor, discPct, code ->
                viewModel.applyPromoDiscount(discMinor, discPct, code)
            },
            onDismiss = { showCheckoutDialog = false },
            onConfirmSaleSaveOnly = { payments, note, rxRef, tableName ->
                viewModel.submitSale(payments, note, rxRef, tableName, openReceipt = false)
                showCheckoutDialog = false
            },
            onConfirmSaleSaveOnlyWithCustomer = { payments, note, rxRef, tableName, customerName, customerPhone, consent ->
                viewModel.submitSale(
                    payments, note, rxRef, tableName, openReceipt = false,
                    walkInCustomerName = customerName, walkInCustomerPhone = customerPhone, marketingConsent = consent
                )
                showCheckoutDialog = false
            },
            onConfirmSale = { payments, note, rxRef, tableName ->
                viewModel.submitSale(payments, note, rxRef, tableName, openReceipt = true)
                showCheckoutDialog = false
            },
            onConfirmSaleWithCustomer = { payments, note, rxRef, tableName, customerName, customerPhone, consent ->
                viewModel.submitSale(
                    payments, note, rxRef, tableName, openReceipt = true,
                    walkInCustomerName = customerName, walkInCustomerPhone = customerPhone, marketingConsent = consent
                )
                showCheckoutDialog = false
            },
            requireMobileMoneyRef = state.activeBusiness?.requireMobileMoneyRef == true,
            hasApplyCreditPermission = state.hasPermission(PosPermission.APPLY_CREDIT),
            defaultDueDateIso = state.selectedDueDateIso,
            defaultCreditTermsDays = (state.activeBusiness?.defaultCreditTermsDays ?: 14L).toInt(),
            onDueDateChanged = viewModel::setDueDateIso,
            onConfirmSaleWithCreditMeta = { payments, note, rxRef, tableName, customerName, customerPhone, consent, reminderEpochMs, allowSharedPhone, openReceipt ->
                viewModel.submitSale(
                    payments = payments,
                    notes = note,
                    prescriptionRef = rxRef,
                    tableName = tableName,
                    openReceipt = openReceipt,
                    walkInCustomerName = customerName,
                    walkInCustomerPhone = customerPhone,
                    marketingConsent = consent,
                    reminderAtEpochMs = reminderEpochMs,
                    allowSeparateProfileOnSharedPhone = allowSharedPhone
                )
                showCheckoutDialog = false
            },
            customerSales = state.sales,
            onVerifyManagerPin = viewModel::verifyManagerPin
        )
    }

    if (showCustomerDialog) {
        CustomerPickerDialog(
            customers = state.customers,
            onSelect = {
                viewModel.selectCustomer(it)
                showCustomerDialog = false
            },
            onDismiss = { showCustomerDialog = false },
            isSwahili = state.language == "sw"
        )
    }

    if (showParkedDialog) {
        ParkedBillsDialog(
            parkedCarts = state.parkedCarts,
            currency = currency,
            timezone = state.activeBusiness?.timezone ?: "Africa/Dar_es_Salaam",
            dateFormat = state.activeBusiness?.dateFormat ?: "DD/MM/YYYY",
            staleHours = state.activeBusiness?.parkedBillStaleHours ?: 4L,
            reserveStockSetting = state.activeBusiness?.reserveStockForParkedBills == true,
            canResume = canReopenHeldBill,
            canDelete = canReopenHeldBill,
            onResume = { parked ->
                viewModel.resumeParkedCart(parked)
                showParkedDialog = false
                compactTab = 1
            },
            onDelete = { localId -> viewModel.deleteParkedCart(localId) },
            onDismiss = { showParkedDialog = false }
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
        SalesHistoryAndVoidDialog(
            state = state,
            currency = currency,
            onScanReceiptQr = launchReceiptScanner,
            onOpenReceipt = { viewModel.showReceiptPreview(it) },
            onStartRefund = {
                showSalesHistoryDialog = false
                refundTargetSale = it
            },
            onVoidSale = { sale, reason ->
                viewModel.voidSale(sale, reason)
            },
            onDismiss = { showSalesHistoryDialog = false }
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
                if (!keepOpen) showCameraScanner = false
            } else {
                val parsed = ScannedCodeParser.parse(rawCode)
                val lookup = parsed.primaryLookupCode.ifBlank { rawCode.trim() }
                scannerCartFeedback = "No catalog match for '$lookup'"
                scannerCartError = true
                searchQuery = lookup
                if (!keepOpen) showCameraScanner = false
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
            onScanResult = { result -> processPosBarcodeScan(result.rawValue, keepOpen = result.isContinuousScan) },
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
                if (viewModel.scanBarcodeOrSku(code)) showSalesHistoryDialog = false
            },
            onScanResult = { result ->
                showReceiptScanner = false
                if (viewModel.scanBarcodeOrSku(result.rawValue)) showSalesHistoryDialog = false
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

    if (showPrinterUtilityDialog) {
        ReceiptPrinterUtilityDialog(
            controller = printerController,
            business = state.activeBusiness,
            onDismiss = { showPrinterUtilityDialog = false }
        )
    }

    if (showTillDrawerSheet) {
        PosTillDrawerSheet(
            openSession = state.openCashSession,
            currency = currency,
            isSw = isSw,
            canAccessFinancials = state.hasPermission(PosPermission.ACCESS_FINANCIALS),
            onOpenDrawer = { terminalName, openingMinor ->
                viewModel.openCashDrawer(terminalName, openingMinor)
            },
            onCashInOut = { session, isCashIn, amountMinor ->
                viewModel.cashInOut(session, isCashIn, amountMinor)
            },
            onCloseDrawer = { session, actualMinor ->
                viewModel.closeCashDrawer(session, actualMinor)
            },
            onDismiss = { showTillDrawerSheet = false }
        )
    }
}

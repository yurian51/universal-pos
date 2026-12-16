package space.altavox.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Discount
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import space.altavox.domain.engines.BasketIntelligenceEngine
import space.altavox.domain.engines.BasketSuggestion
import space.altavox.domain.engines.ScannedCodeParser
import space.altavox.domain.finance.CartItem
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.inventory.CatalogSearchIndex
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.Product
import space.altavox.domain.model.RolePermissionMatrix
import space.altavox.domain.model.Sale
import space.altavox.ui.components.AnimatedSegmentedToggle
import space.altavox.ui.components.SegmentedOption
import space.altavox.ui.theme.BrandDeepNavy
import space.altavox.ui.theme.BrandEmerald
import space.altavox.ui.PosUiState
import space.altavox.ui.PosViewModel
import space.altavox.data.security.PosLocalPreferences
import space.altavox.data.security.PosPreferencesStore
import space.altavox.ui.components.LiveTillDrawerPill
import space.altavox.ui.components.ManagerPinOverrideDialog
import space.altavox.ui.components.PosPriceOverrideKeypadDialog
import space.altavox.ui.components.PosQuantityKeypadDialog
import space.altavox.ui.components.PosTillDrawerSheet
import space.altavox.ui.components.ZeroPriceQuickSetDialog
import space.altavox.ui.hardware.BarcodeScannerDialog
import space.altavox.ui.hardware.ReceiptPrinterStatusPill
import space.altavox.ui.hardware.ReceiptPrinterUtilityDialog
import space.altavox.ui.hardware.SeamlessReceiptPrinterController
import space.altavox.ui.hardware.rememberCameraPermissionForScanner
import space.altavox.ui.hardware.rememberSeamlessReceiptPrinter
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors
import java.math.BigDecimal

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
                    categoryCounts = categoryCounts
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
                                categoryCounts = categoryCounts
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
                                    modifier = Modifier.fillMaxWidth().testTag("pos_compact_sticky_bar")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f).padding(end = 6.dp)) {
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
                                                colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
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
                                                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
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

@Composable
internal fun CatalogPane(
    modifier: Modifier,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onScanSubmit: () -> Unit,
    categories: List<String>,
    selectedCategory: String,
    onCategorySelect: (String) -> Unit,
    onClearFilters: () -> Unit,
    products: List<Product>,
    pendingImagePathsByProductId: Map<String, String> = emptyMap(),
    basketSuggestions: List<BasketSuggestion>,
    isSw: Boolean,
    warehouseNames: Map<String, String>,
    defaultWarehouseName: String?,
    currency: String,
    useWholesale: Boolean,
    pharmacyEnabled: Boolean,
    searchHint: String,
    searchFocus: FocusRequester,
    onOpenCameraScanner: () -> Unit,
    onOpenScanCheckout: () -> Unit,
    onProductTap: (Product) -> Unit,
    cartQtyByProductId: Map<String, Long> = emptyMap(),
    categoryCounts: Map<String, Int> = emptyMap()
) {
    val posColors = LocalPosColors.current
    val haptic = LocalHapticFeedback.current
    var categoryMenuExpanded by remember { mutableStateOf(false) }
    var isListView by remember { mutableStateOf(false) }
    var inStockOnly by remember { mutableStateOf(false) }
    val displayedProducts = remember(products, inStockOnly) {
        if (!inStockOnly) products else products.filter { it.isService || it.stockQty > 0L }
    }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    if (isSw) "Katalogi ya bidhaa" else "Product catalog",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (isSw) "${displayedProducts.size} bidhaa · gusa kuongeza" else "${displayedProducts.size} items · tap to add",
                    style = MaterialTheme.typography.labelSmall,
                    color = posColors.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    isListView = !isListView
                },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("pos_catalog_view_toggle")
            ) {
                Icon(
                    imageVector = if (isListView) Icons.Filled.GridView else Icons.AutoMirrored.Filled.ViewList,
                    contentDescription = when {
                        isListView && isSw -> "Onyesha kama gridi"
                        isListView -> "Switch to grid view"
                        isSw -> "Onyesha kama orodha"
                        else -> "Switch to list view"
                    },
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Box {
                OutlinedButton(
                    onClick = { categoryMenuExpanded = true },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .widthIn(max = 148.dp)
                        .heightIn(min = 48.dp)
                        .testTag("pos_category_dropdown"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        if (selectedCategory == "All" && isSw) "Zote" else selectedCategory,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(Icons.Filled.Tune, contentDescription = "Choose product category", modifier = Modifier.size(16.dp))
                }
                DropdownMenu(
                    expanded = categoryMenuExpanded,
                    onDismissRequest = { categoryMenuExpanded = false }
                ) {
                    categories.forEach { category ->
                        DropdownMenuItem(
                            text = { Text(if (category == "All" && isSw) "Zote" else category) },
                            onClick = {
                                onCategorySelect(category)
                                categoryMenuExpanded = false
                            }
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text(searchHint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search catalog") },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { onSearchChange("") },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_search_clear_button")
                            ) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = if (isSw) "Futa utafutaji" else "Clear search"
                                )
                            }
                        }
                        IconButton(
                            onClick = onOpenCameraScanner,
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_camera_scan_button")
                        ) {
                            Icon(Icons.Filled.CameraAlt, contentDescription = "Scan barcode with camera")
                        }
                        IconButton(
                            onClick = onScanSubmit,
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_submit_scan_button")
                        ) {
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
                    .testTag("pos_search_input"),
                shape = RoundedCornerShape(16.dp),
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = posColors.accentBlue,
                    unfocusedBorderColor = posColors.border
                )
            )
            FilledTonalButton(
                onClick = onOpenScanCheckout,
                modifier = Modifier
                    .height(52.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("pos_open_scan_checkout_button")
            ) {
                Icon(Icons.Filled.QrCodeScanner, contentDescription = "Open Scan and Sell", modifier = Modifier.size(18.dp))
            }
        }

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item(key = "instock_filter") {
                FilterChip(
                    selected = inStockOnly,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        inStockOnly = !inStockOnly
                    },
                    label = {
                        Text(
                            if (isSw) "Zilizopo tu" else "In stock",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_filter_instock_chip")
                )
            }
            if (categories.size > 1) {
                items(categories, key = { "cat_$it" }) { category ->
                    val count = categoryCounts[category]
                    val baseLabel = if (category == "All" && isSw) "Zote" else category
                    val label = if (count != null) "$baseLabel ($count)" else baseLabel
                    FilterChip(
                        selected = selectedCategory == category,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onCategorySelect(category)
                        },
                        label = {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("pos_category_chip_${category.lowercase().replace(Regex("[^a-z0-9]+"), "_")}")
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = basketSuggestions.isNotEmpty(),
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            val hasCoPurchase = basketSuggestions.any { it.isCoPurchase }
            Column(
                modifier = Modifier.fillMaxWidth().testTag("pos_smart_companion_bar"),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = when {
                            hasCoPurchase && isSw -> "Huuzwa pamoja mara nyingi"
                            hasCoPurchase -> "Frequently bought together"
                            isSw -> "Bidhaa zinazotoka haraka"
                            else -> "Fast movers in this branch"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(basketSuggestions, key = { it.product.id }) { suggestion ->
                        val sPrice = if (useWholesale && suggestion.product.wholesalePriceMinor > 0L) {
                            suggestion.product.wholesalePriceMinor
                        } else {
                            suggestion.product.sellingPriceMinor
                        }
                        Surface(
                            onClick = { onProductTap(suggestion.product) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (suggestion.isCoPurchase) {
                                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (suggestion.isCoPurchase) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                                } else {
                                    posColors.border
                                }
                            ),
                            modifier = Modifier.testTag("pos_companion_chip_${suggestion.product.sku}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "+ ${suggestion.product.name}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 140.dp)
                                )
                                Text(
                                    text = MoneyFormatter.format(sPrice, currency),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFamily,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f)
                                ) {
                                    Text(
                                        text = suggestion.badgeText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = posColors.mutedText,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (displayedProducts.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, posColors.border)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                        modifier = Modifier.size(60.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (searchQuery.isNotBlank()) Icons.Filled.Search else Icons.Filled.Storefront,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        when {
                            searchQuery.isNotBlank() && isSw -> "Hakuna bidhaa zinazolingana na ‘${searchQuery.trim()}’"
                            searchQuery.isNotBlank() -> "No catalog items match ‘${searchQuery.trim()}’"
                            inStockOnly && isSw -> "Hakuna bidhaa zilizopo stoo hapa"
                            inStockOnly -> "No in-stock items match this filter"
                            selectedCategory != "All" && isSw -> "Hakuna bidhaa katika $selectedCategory"
                            selectedCategory != "All" -> "No items in $selectedCategory"
                            isSw -> "Hakuna bidhaa katika tawi hili"
                            else -> "No catalog items in this branch"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (isSw) "Jaribu utafutaji au kategoria nyingine, au ongeza stoo."
                        else "Try another search or category, or add stock in Inventory.",
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                    if (searchQuery.isNotBlank() || selectedCategory != "All" || inStockOnly) {
                        Spacer(Modifier.height(8.dp))
                        TextButton(
                            onClick = {
                                inStockOnly = false
                                onClearFilters()
                            },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_clear_catalog_filters_button")
                        ) {
                            Text(if (isSw) "Ondoa vichujio vyote" else "Clear search and filters")
                        }
                    }
                }
            }
        } else if (isListView) {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(bottom = 8.dp),
                modifier = Modifier.fillMaxSize().testTag("pos_catalog_list_view")
            ) {
                items(
                    items = displayedProducts,
                    key = { it.id },
                    contentType = { if (it.isService) "service_row" else "product_row" }
                ) { prod ->
                    val price = if (useWholesale && prod.wholesalePriceMinor > 0L) prod.wholesalePriceMinor else prod.sellingPriceMinor
                    val formattedPrice = remember(price, currency) { MoneyFormatter.format(price, currency) }
                    val isZeroPrice = price <= 0L
                    val isLowOrOut = !prod.isService && prod.stockQty <= prod.minStockLevel
                    val isOut = !prod.isService && prod.stockQty <= 0L
                    val inCartQty = cartQtyByProductId[prod.id] ?: 0L
                    Card(
                        onClick = { onProductTap(prod) },
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (inCartQty > 0L) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                            else MaterialTheme.colorScheme.surface
                        ),
                        border = BorderStroke(
                            width = if (inCartQty > 0L) 1.5.dp else 1.dp,
                            color = when {
                                inCartQty > 0L -> MaterialTheme.colorScheme.primary
                                isZeroPrice -> posColors.warning
                                else -> posColors.border
                            }
                        ),
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("pos_product_card_${prod.sku}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (prod.isService) posColors.successContainer else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (prod.isService) Icons.Filled.AutoAwesome else Icons.Filled.Storefront,
                                        contentDescription = null,
                                        tint = if (prod.isService) posColors.success else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    prod.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    if (prod.isService) {
                                        "${if (isSw) "HUDUMA" else "SERVICE"} · ${prod.unit}"
                                    } else {
                                        "SKU: ${prod.sku} · ${prod.stockQty} ${prod.unit}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFamily,
                                    color = when {
                                        prod.isService -> posColors.success
                                        isOut -> posColors.danger
                                        isLowOrOut -> posColors.warning
                                        else -> posColors.mutedText
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    formattedPrice,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (inCartQty > 0L) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = BrandEmerald,
                                        modifier = Modifier.testTag("pos_product_in_cart_badge_${prod.sku}")
                                    ) {
                                        Text(
                                            text = "×$inCartQty",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = JetBrainsMonoFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = BrandDeepNavy,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val density = LocalDensity.current
            val (thumbWidthPx, thumbHeightPx) = remember(density.density) {
                if (density.density >= 2.5f) 360 to 240 else 280 to 220
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 152.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(
                    items = displayedProducts,
                    key = { it.id },
                    contentType = { if (it.isService) "service_card" else "product_card" }
                ) { prod ->
                    val price = if (useWholesale && prod.wholesalePriceMinor > 0L) prod.wholesalePriceMinor else prod.sellingPriceMinor
                    val formattedPrice = remember(price, currency) { MoneyFormatter.format(price, currency) }
                    val isZeroPrice = price <= 0L
                    val isLowOrOut = !prod.isService && prod.stockQty <= prod.minStockLevel
                    val isOut = !prod.isService && prod.stockQty <= 0L
                    val inCartQty = cartQtyByProductId[prod.id] ?: 0L
                    Card(
                        onClick = { onProductTap(prod) },
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = if (inCartQty > 0L) 3.dp else 1.dp),
                        border = BorderStroke(
                            width = if (inCartQty > 0L) 2.dp else 1.dp,
                            color = when {
                                inCartQty > 0L -> MaterialTheme.colorScheme.primary
                                isZeroPrice -> posColors.warning
                                else -> posColors.border
                            }
                        ),
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_product_card_${prod.sku}")
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            val context = LocalContext.current
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(112.dp)
                                    .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .testTag("pos_catalog_image_${prod.sku}")
                            ) {
                                val stagedPath = pendingImagePathsByProductId[prod.id].orEmpty()
                                val imageModel = remember(prod.imageUrl, stagedPath) {
                                    space.altavox.ui.components.CatalogImageUtils.resolveCatalogImageSource(
                                        rawUrl = prod.imageUrl,
                                        localStagedFilePath = stagedPath
                                    )
                                }
                                val imageRequest = remember(context, imageModel, prod.id, prod.imageUpdatedEpochMs, thumbWidthPx, thumbHeightPx) {
                                    space.altavox.ui.components.CatalogImageUtils.buildCatalogImageRequest(
                                        context = context,
                                        model = imageModel,
                                        productId = prod.id,
                                        updatedEpochMs = prod.imageUpdatedEpochMs,
                                        targetWidthPx = thumbWidthPx,
                                        targetHeightPx = thumbHeightPx,
                                        preferRgb565 = true
                                    )
                                }
                                val painter = rememberAsyncImagePainter(model = imageRequest)
                                val painterState = painter.state
                                if (imageRequest != null && painterState !is AsyncImagePainter.State.Error) {
                                    Image(
                                        painter = painter,
                                        contentDescription = if (prod.isService) "${prod.name} service image" else "${prod.name} product image",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (prod.isService) Icons.Filled.AutoAwesome else Icons.Filled.Storefront,
                                            contentDescription = if (prod.isService) "Service image unavailable" else "Product image unavailable",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                            modifier = Modifier.size(42.dp)
                                        )
                                    }
                                }
                                Box(
                                    Modifier.fillMaxSize().background(
                                        Brush.verticalGradient(
                                            listOf(Color.Black.copy(alpha = 0.03f), Color.Black.copy(alpha = 0.72f))
                                        )
                                    )
                                )
                                Surface(
                                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                                    shape = RoundedCornerShape(7.dp),
                                    color = if (prod.isService) posColors.successContainer.copy(alpha = 0.96f)
                                    else MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                                ) {
                                    Text(
                                        text = when {
                                            prod.isService && isSw -> "HUDUMA"
                                            prod.isService -> "SERVICE"
                                            isSw -> "BIDHAA"
                                            else -> "PRODUCT"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (prod.isService) posColors.success else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                if (inCartQty > 0L) {
                                    Surface(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(8.dp)
                                            .testTag("pos_product_in_cart_badge_${prod.sku}"),
                                        shape = RoundedCornerShape(999.dp),
                                        color = BrandEmerald,
                                        shadowElevation = 2.dp
                                    ) {
                                        Text(
                                            text = "×$inCartQty",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = JetBrainsMonoFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = BrandDeepNavy,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        prod.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        formattedPrice,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    if (prod.isService) "SERVICE • ${prod.unit}" else "SKU: ${prod.sku}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFamily,
                                    color = if (prod.isService) posColors.success else posColors.mutedText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = when {
                                        prod.isService -> posColors.successContainer
                                        isOut -> posColors.dangerContainer
                                        isLowOrOut -> posColors.warningContainer
                                        else -> posColors.successContainer
                                    }
                                ) {
                                    Text(
                                        text = if (prod.isService) "SVC" else "${prod.stockQty} ${prod.unit}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = when {
                                            prod.isService -> posColors.success
                                            isOut -> posColors.danger
                                            isLowOrOut -> posColors.warning
                                            else -> posColors.success
                                        },
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            if (!prod.isService) {
                                val warehouseName = warehouseNames[prod.warehouseId]
                                    ?: if (prod.warehouseId.isBlank()) defaultWarehouseName else null
                                if (!warehouseName.isNullOrBlank()) {
                                    Text(
                                        (if (isSw) "Ghala: " else "Warehouse: ") + warehouseName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = posColors.accentBlue,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (prod.isService && prod.description.isNotBlank()) {
                                Text(prod.description, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            if (pharmacyEnabled && (prod.requiresPrescription || prod.isQuarantined)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (prod.requiresPrescription) {
                                        Text("Rx", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                    }
                                    if (prod.isQuarantined) {
                                        Text(if (isSw) "KARANTINI" else "QUARANTINED", style = MaterialTheme.typography.labelSmall, color = posColors.danger, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            if (prod.isService) {
                                Text(if (isSw) "Ada ya huduma" else "Service charge", style = MaterialTheme.typography.labelSmall, color = posColors.success)
                            } else {
                                Text(
                                    text = if (isSw) "${prod.stockQty} ${prod.unit} zipo" else "${prod.stockQty} ${prod.unit} available",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (prod.stockQty <= prod.minStockLevel) posColors.warning else posColors.mutedText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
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

@Composable
private fun CartPane(
    modifier: Modifier,
    state: PosUiState,
    viewModel: PosViewModel,
    printerController: SeamlessReceiptPrinterController,
    restaurantEnabled: Boolean,
    allowNegativeStock: Boolean,
    qtyDecimalPlaces: Int,
    onOpenCustomer: () -> Unit,
    onOpenDiscount: () -> Unit,
    onOpenParked: () -> Unit,
    onOpenQuotations: () -> Unit,
    onOpenTables: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenInvoiceOptions: () -> Unit,
    onOpenPrinterUtility: () -> Unit,
    onOpenTillDrawer: () -> Unit,
    onOpenHoldPrompt: () -> Unit,
    onScanOrSearch: () -> Unit,
    onEditQty: (CartItem) -> Unit,
    onEditPrice: (CartItem) -> Unit,
    onLineDiscount: (CartItem) -> Unit,
    onRemoveLine: (CartItem) -> Unit,
    onCheckout: () -> Unit
) {
    val currency = state.activeBusiness?.currency?.ifBlank { "TZS" } ?: "TZS"
    val posColors = LocalPosColors.current
    val activePrefix = state.invoicePrefixOverride.ifBlank { state.activeBusiness?.prefixFor("SALE") ?: "INV" }
    val activeRoundStep = state.selectedRoundOffStepMinor ?: state.activeBusiness?.roundOffStepMinor ?: 0L
    val totalUnitsQty = state.cartItems.fold(BigDecimal.ZERO) { acc, item -> acc.add(item.effectiveQty) }

    Card(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, posColors.border)
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(state.strings.cart, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primaryContainer) {
                        Text(
                            text = "${state.cartItems.size}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (restaurantEnabled) {
                        item {
                            IconButton(
                                onClick = onOpenTables,
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_tables_kds_button")
                            ) {
                                Icon(Icons.Filled.Restaurant, contentDescription = "Dining Tables & KDS")
                            }
                        }
                    }
                    item {
                        IconButton(
                            onClick = onOpenQuotations,
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_quotations_button")
                        ) {
                            Icon(Icons.Filled.Description, contentDescription = "Quotations")
                        }
                    }
                    item {
                        IconButton(onClick = onOpenCustomer, modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_customer_button")) {
                            Icon(Icons.Filled.Person, contentDescription = "Select Customer (F2)")
                        }
                    }
                    item {
                        IconButton(
                            enabled = state.cartItems.isNotEmpty(),
                            onClick = onOpenDiscount,
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_discount_button")
                        ) {
                            Icon(Icons.Filled.Discount, contentDescription = "Bill Discount (F3)")
                        }
                    }
                    item {
                        IconButton(onClick = onOpenParked, modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_parked_button")) {
                            Icon(Icons.Filled.Restore, contentDescription = "Parked Bills (${state.parkedCarts.size})")
                        }
                    }
                    if (state.hasPermission(PosPermission.VIEW_SALES)) {
                        item {
                            IconButton(onClick = onOpenHistory, modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_history_button")) {
                                Icon(Icons.Filled.Receipt, contentDescription = "Sales History & Void")
                            }
                        }
                    }
                    item {
                        IconButton(
                            onClick = onOpenInvoiceOptions,
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_invoice_options_button")
                        ) {
                            Icon(Icons.Filled.Tune, contentDescription = "Invoice tax, charges & round-off options")
                        }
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
                        label = {
                            val taxLabel = when {
                                !state.taxEnabled -> "Tax Off"
                                state.activeBusiness?.taxInclusivePricing == true -> "VAT Included"
                                else -> "VAT Added"
                            }
                            Text(taxLabel, style = MaterialTheme.typography.labelSmall)
                        },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_tax_toggle_chip")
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
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_invoice_meta_chip")
                    )
                }
                item {
                    LiveTillDrawerPill(
                        openSession = state.openCashSession,
                        currency = currency,
                        isSw = state.language == "sw",
                        onClick = onOpenTillDrawer
                    )
                }
                item {
                    ReceiptPrinterStatusPill(
                        controller = printerController,
                        onClick = onOpenPrinterUtility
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
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.size(64.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.ShoppingCart,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Scan a barcode or search catalog to begin a sale.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = posColors.mutedText,
                        modifier = Modifier.testTag("pos_empty_cart_instruction")
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = onScanOrSearch,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_empty_scan_search_button")
                    ) {
                        Icon(Icons.Filled.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Scan or search item")
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    items(state.cartItems, key = { it.lineId }) { item ->
                        CartLineCard(
                            item = item,
                            currency = currency,
                            qtyDecimalPlaces = qtyDecimalPlaces,
                            allowNegativeStock = allowNegativeStock,
                            onInc = { viewModel.updateCartQuantity(item.lineId, 1) },
                            onDec = { viewModel.updateCartQuantity(item.lineId, -1) },
                            onToggleUnit = { viewModel.toggleCartItemUnit(item.lineId) },
                            onEditQty = { onEditQty(item) },
                            onEditPrice = { onEditPrice(item) },
                            onEditDiscount = { onLineDiscount(item) },
                            onDuplicate = { viewModel.duplicateCartLine(item.lineId) },
                            onRemove = { onRemoveLine(item) }
                        )
                    }
                }
            }

            // Sticky Running Count, Live Margin Telemetry, Subtotal, Discount, Tax, Charges, Explicit Round-off, and Grand Total
            HorizontalDivider(color = posColors.border)
            Spacer(Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (state.cartItems.isNotEmpty() &&
                    (state.hasPermission(PosPermission.ACCESS_FINANCIALS) || state.hasPermission(PosPermission.APPLY_DISCOUNTS))
                ) {
                    val estCostMinor = state.cartItems.sumOf { line ->
                        if (line.isService) 0L else (line.effectiveStockUnitsForDeduction * line.unitCostMinor)
                    }
                    val netExclTaxMinor = (state.cartTotals.totalMinor - state.cartTotals.taxMinor).coerceAtLeast(0L)
                    val estProfitMinor = netExclTaxMinor - estCostMinor
                    val marginPct = if (netExclTaxMinor > 0L) {
                        ((estProfitMinor.toDouble() / netExclTaxMinor.toDouble()) * 100.0).toInt()
                    } else 0
                    val isNegative = estProfitMinor < 0L
                    val isLowMargin = marginPct in 0..14 && estCostMinor > 0L
                    val marginFg = when {
                        isNegative -> posColors.danger
                        isLowMargin -> posColors.warning
                        else -> posColors.success
                    }
                    val marginBg = when {
                        isNegative -> posColors.dangerContainer
                        isLowMargin -> posColors.warningContainer
                        else -> posColors.successContainer.copy(alpha = 0.72f)
                    }
                    Surface(
                        color = marginBg,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth().testTag("pos_cart_margin_guard_pill")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = when {
                                    isNegative -> if (state.language == "sw") "Tahadhari: Hasara!" else "Loss Alert!"
                                    isLowMargin -> if (state.language == "sw") "Faida Ndogo ($marginPct%)" else "Thin Margin ($marginPct%)"
                                    else -> if (state.language == "sw") "Faida ya Kikapu ($marginPct%)" else "Cart Margin ($marginPct%)"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = marginFg
                            )
                            Text(
                                text = (if (estProfitMinor >= 0L) "+" else "-") +
                                    MoneyFormatter.format(kotlin.math.abs(estProfitMinor), currency),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.ExtraBold,
                                color = marginFg
                            )
                        }
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth().testTag("pos_sticky_subtotal_bar")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${state.cartItems.size} items (${MoneyFormatter.formatQuantity(totalUnitsQty, qtyDecimalPlaces)} units)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${state.strings.subtotal}: ${MoneyFormatter.format(state.cartTotals.subtotalMinor, currency)}",
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (state.cartTotals.lineDiscountsMinor > 0L) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Item Discounts", style = MaterialTheme.typography.bodySmall, color = posColors.warning)
                        Text("-${MoneyFormatter.format(state.cartTotals.lineDiscountsMinor, currency)}", style = MaterialTheme.typography.labelMedium, fontFamily = JetBrainsMonoFamily, color = posColors.warning)
                    }
                }
                if (state.cartTotals.cartDiscountMinor > 0L) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        val billLabel = buildString {
                            append("Bill Discount")
                            if (state.cartDiscountPercent > 0) append(" (${state.cartDiscountPercent}%)")
                            if (state.discountAppliedBy.isNotBlank()) append(" · ${state.discountAppliedBy}")
                        }
                        Text(billLabel, style = MaterialTheme.typography.bodySmall, color = posColors.warning)
                        Text("-${MoneyFormatter.format(state.cartTotals.cartDiscountMinor, currency)}", style = MaterialTheme.typography.labelMedium, fontFamily = JetBrainsMonoFamily, color = posColors.warning)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    val taxLabel = if (!state.taxEnabled) "Tax (Off)" else if (state.activeBusiness?.taxInclusivePricing == true) "Tax (Included)" else "Tax / VAT"
                    Text(taxLabel, style = MaterialTheme.typography.bodySmall)
                    Text(MoneyFormatter.format(state.cartTotals.taxMinor, currency), style = MaterialTheme.typography.labelMedium, fontFamily = JetBrainsMonoFamily)
                }
                if (state.cartTotals.additionalChargeMinor > 0L) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(state.cartTotals.additionalChargeLabel.ifBlank { "Charges" }, style = MaterialTheme.typography.bodySmall)
                        Text("+${MoneyFormatter.format(state.cartTotals.additionalChargeMinor, currency)}", style = MaterialTheme.typography.labelMedium, fontFamily = JetBrainsMonoFamily)
                    }
                }
                if (state.cartTotals.roundOffMinor != 0L || activeRoundStep > 1L) {
                    Row(
                        modifier = Modifier.fillMaxWidth().testTag("pos_round_off_row"),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Round off", style = MaterialTheme.typography.bodySmall)
                        val r = state.cartTotals.roundOffMinor
                        val formattedRound = when {
                            r > 0L -> "+${MoneyFormatter.format(r, currency)}"
                            r < 0L -> "-${MoneyFormatter.format(-r, currency)}"
                            else -> MoneyFormatter.format(0L, currency)
                        }
                        Text(formattedRound, style = MaterialTheme.typography.labelMedium, fontFamily = JetBrainsMonoFamily)
                    }
                }

                Surface(
                    color = Color.Transparent,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primaryContainer,
                                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.78f)
                                    )
                                )
                            )
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = state.strings.total,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = MoneyFormatter.format(state.cartTotals.totalMinor, currency),
                            style = MaterialTheme.typography.headlineSmall,
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.testTag("pos_grand_total")
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            val canCreateSales = state.hasPermission(PosPermission.CREATE_SALES)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    enabled = canCreateSales && state.cartItems.isNotEmpty(),
                    onClick = onOpenHoldPrompt,
                    modifier = Modifier.weight(0.38f).minimumInteractiveComponentSize().testTag("pos_hold_button")
                ) {
                    Icon(Icons.Filled.Pause, contentDescription = "Hold bill", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(state.strings.holdSale, maxLines = 1)
                }
                Button(
                    enabled = canCreateSales && state.cartItems.isNotEmpty(),
                    onClick = onCheckout,
                    modifier = Modifier.weight(0.62f).minimumInteractiveComponentSize().testTag("pos_checkout_button")
                ) {
                    Text("Pay", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CartLineCard(
    item: CartItem,
    currency: String,
    qtyDecimalPlaces: Int,
    allowNegativeStock: Boolean,
    onInc: () -> Unit,
    onDec: () -> Unit,
    onToggleUnit: () -> Unit,
    onEditQty: () -> Unit,
    onEditPrice: () -> Unit,
    onEditDiscount: () -> Unit,
    onDuplicate: () -> Unit,
    onRemove: () -> Unit
) {
    val posColors = LocalPosColors.current
    var showMenu by remember { mutableStateOf(false) }
    val activeUnitLabel = if (item.isSecondaryUnit && item.secondaryUnitName.isNotBlank()) item.secondaryUnitName else item.unit
    val qtyFormatted = MoneyFormatter.formatQuantity(item.effectiveQty, qtyDecimalPlaces)
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.EndToStart -> onRemove()
                SwipeToDismissBoxValue.StartToEnd -> showMenu = true
                SwipeToDismissBoxValue.Settled -> Unit
            }
            false
        }
    )

    SwipeToDismissBox(
        state = dismissState,
        backgroundContent = { Box(Modifier.fillMaxSize()) }
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, posColors.border),
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = onEditQty,
                    onLongClick = { showMenu = true }
                )
                .testTag("cart_line_${item.productId}")
        ) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(item.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val codeMeta = buildString {
                            if (item.sku.isNotBlank()) append("SKU: ${item.sku}")
                            if (item.barcode.isNotBlank()) {
                                if (isNotEmpty()) append(" • ")
                                append(item.barcode)
                            }
                        }
                        if (codeMeta.isNotBlank()) {
                            Text(codeMeta, fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                        }
                    }
                    Box {
                        IconButton(
                            onClick = { showMenu = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .semantics { contentDescription = "Line actions for ${item.name}" }
                                .testTag("cart_line_menu_${item.productId}")
                        ) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Item actions")
                        }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            DropdownMenuItem(text = { Text("Edit Quantity") }, onClick = { showMenu = false; onEditQty() })
                            DropdownMenuItem(text = { Text("Edit Unit Price") }, onClick = { showMenu = false; onEditPrice() })
                            DropdownMenuItem(text = { Text("Line Discount") }, onClick = { showMenu = false; onEditDiscount() })
                            DropdownMenuItem(text = { Text("Duplicate Line") }, onClick = { showMenu = false; onDuplicate() })
                            DropdownMenuItem(
                                text = { Text("Remove Line", color = posColors.danger) },
                                onClick = { showMenu = false; onRemove() }
                            )
                        }
                    }
                }

                // Price + Discount + Line Tax info row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${MoneyFormatter.format(item.unitPriceMinor, currency)} / $activeUnitLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.mutedText
                    )
                    if (item.isPriceOverridden && item.originalUnitPriceMinor != item.unitPriceMinor) {
                        Text(
                            text = MoneyFormatter.format(item.originalUnitPriceMinor, currency),
                            style = MaterialTheme.typography.labelSmall.copy(textDecoration = TextDecoration.LineThrough),
                            color = posColors.mutedText
                        )
                    }
                    if (item.taxEnabled && item.lineTaxMinor > 0L) {
                        Text(
                            text = "Tax ${MoneyFormatter.format(item.lineTaxMinor, currency)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = posColors.accentBlue
                        )
                    }
                }

                if (item.effectiveLineDiscountMinor > 0L) {
                    Text(
                        text = buildString {
                            append("Line Disc ")
                            if (item.lineDiscountPercent > 0) append("${item.lineDiscountPercent}% ")
                            append("· Saved ${MoneyFormatter.format(item.effectiveLineDiscountMinor, currency)}")
                            if (item.discountAppliedBy.isNotBlank()) append(" (${item.discountAppliedBy})")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.success,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("cart_line_discount_${item.productId}")
                    )
                }

                if (!item.isService && allowNegativeStock && item.effectiveStockUnitsForDeduction > item.availableStock) {
                    Text(
                        text = "Exceeds stock (${item.availableStock} ${item.unit} available)",
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.warning
                    )
                }

                if (item.secondaryUnitName.isNotBlank() && item.unitConversionFactor > 1L) {
                    TextButton(
                        onClick = onToggleUnit,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                    ) {
                        Text("Unit: $activeUnitLabel ⇄ (${item.unitConversionFactor} ${item.secondaryUnitName}/${item.unit})", style = MaterialTheme.typography.labelSmall)
                    }
                }

                // 48dp Qty Controls + Line Total
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        IconButton(
                            onClick = onDec,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .semantics { contentDescription = "Decrease quantity for ${item.name}" }
                                .testTag("cart_qty_dec_${item.productId}")
                        ) {
                            Icon(Icons.Filled.Remove, contentDescription = "Decrease quantity", modifier = Modifier.size(18.dp))
                        }
                        Surface(
                            onClick = onEditQty,
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .semantics { contentDescription = "Type quantity for ${item.name}" }
                                .testTag("cart_qty_val_${item.productId}")
                        ) {
                            Text(
                                text = qtyFormatted,
                                fontFamily = JetBrainsMonoFamily,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                        IconButton(
                            onClick = onInc,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .semantics { contentDescription = "Increase quantity for ${item.name}" }
                                .testTag("cart_qty_inc_${item.productId}")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Increase quantity", modifier = Modifier.size(18.dp))
                        }
                    }

                    Text(
                        text = MoneyFormatter.format(item.netLineMinor, currency),
                        style = MaterialTheme.typography.titleSmall,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("cart_line_total_${item.productId}")
                    )
                }
            }
        }
    }
}

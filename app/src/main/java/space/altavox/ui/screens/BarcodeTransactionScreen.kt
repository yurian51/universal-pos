package space.altavox.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import space.altavox.R
import space.altavox.domain.engines.ScannedCodeParser
import space.altavox.domain.finance.CartItem
import space.altavox.domain.finance.DashboardDisplayHelper
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.ui.PosUiState
import space.altavox.ui.PosViewModel
import space.altavox.ui.components.PrivacyBalanceToggleButton
import space.altavox.ui.components.rememberCheckoutTotalScaleState
import space.altavox.ui.hardware.BarcodeScanResult
import space.altavox.ui.hardware.ProductBarcodeScannerView
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

@Composable
fun BarcodeTransactionScreen(
    state: PosUiState,
    viewModel: PosViewModel,
    onOpenFullPos: () -> Unit = {},
    hideAmounts: Boolean = false,
    onToggleHideAmounts: ((Boolean) -> Unit)? = null
) {
    val isSw = state.language == "sw"
    val haptic = LocalHapticFeedback.current
    val localProducts by viewModel.localProducts.collectAsStateWithLifecycle()
    val currency = state.activeBusiness?.currency ?: "TZS"
    val branchId = state.activeBranch?.id
    val branchProducts = remember(state.products, branchId) {
        state.products.filter { branchId == null || it.branchId == branchId || it.branchId.isBlank() }
    }

    var localHideOverride by remember(hideAmounts) { mutableStateOf<Boolean?>(null) }
    val effectiveHide = localHideOverride ?: hideAmounts
    val toggleHide: () -> Unit = {
        val next = !effectiveHide
        localHideOverride = next
        onToggleHideAmounts?.invoke(next)
    }

    var showCheckoutDialog by remember { mutableStateOf(false) }
    var showClearCartConfirm by remember { mutableStateOf(false) }
    var lastAddedBanner by remember { mutableStateOf<String?>(null) }
    var unmatchedScanCode by remember { mutableStateOf<String?>(null) }

    fun handleScanAndAdd(rawCode: String) {
        val added = viewModel.scanBarcodeOrSku(rawCode)
        if (added) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            val cloudMatch = viewModel.findProductByScannedCode(rawCode)
            val roomMatch = if (cloudMatch == null) viewModel.findLocalProductByScannedCode(rawCode) else null
            val displayName = cloudMatch?.name ?: roomMatch?.name ?: rawCode
            lastAddedBanner = if (isSw) "Imeongezwa: $displayName" else "Added $displayName to transaction"
            unmatchedScanCode = null
        } else {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            val parsed = ScannedCodeParser.parse(rawCode)
            unmatchedScanCode = parsed.primaryLookupCode.ifBlank { rawCode.trim() }
        }
    }

    fun handleScanResult(result: BarcodeScanResult) {
        val matchedCloud = result.matchedProduct
        val matchedRoom = result.matchedLocalProduct
        when {
            matchedCloud != null -> {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.addProductToCart(matchedCloud)
                lastAddedBanner = if (isSw) "Imeongezwa: ${matchedCloud.name}" else "Added ${matchedCloud.name} to transaction"
                unmatchedScanCode = null
            }
            matchedRoom != null -> {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.addLocalRoomProductToCart(matchedRoom)
                lastAddedBanner = if (isSw) "Imeongezwa: ${matchedRoom.name}" else "Added ${matchedRoom.name} to transaction"
                unmatchedScanCode = null
            }
            else -> handleScanAndAdd(result.rawValue)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .testTag("barcode_transaction_screen")
    ) {
        val isWide = maxWidth >= 800.dp

        if (isWide) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ScannerPane(
                    modifier = Modifier
                        .weight(0.48f)
                        .fillMaxHeight(),
                    branchProducts = branchProducts,
                    localProducts = localProducts,
                    sales = state.sales,
                    currency = currency,
                    isSw = isSw,
                    lastAddedBanner = lastAddedBanner,
                    unmatchedScanCode = unmatchedScanCode,
                    onScanResult = ::handleScanResult,
                    onManualSubmit = ::handleScanAndAdd,
                    onDismissUnmatched = { unmatchedScanCode = null },
                    onQuickAddRoomProduct = { name, sku, barcode, priceText, stock ->
                        viewModel.quickSaveRoomProductAndAddToCart(
                            name = name,
                            sku = sku,
                            barcode = barcode,
                            priceText = priceText,
                            stockQty = stock
                        )
                        lastAddedBanner = if (isSw) "Imehifadhiwa & kuongezwa: $name" else "Saved $name to Room & added to transaction"
                        unmatchedScanCode = null
                    },
                    onOpenFullPos = onOpenFullPos
                )
                TransactionCartPane(
                    modifier = Modifier
                        .weight(0.52f)
                        .fillMaxHeight(),
                    state = state,
                    currency = currency,
                    isSw = isSw,
                    hideAmounts = effectiveHide,
                    onToggleHideAmounts = toggleHide,
                    onIncrement = { viewModel.updateCartQuantity(it.productId, 1L) },
                    onDecrement = { viewModel.updateCartQuantity(it.productId, -1L) },
                    onRemove = { viewModel.removeProductFromCart(it.productId) },
                    onClearCart = { showClearCartConfirm = true },
                    onCheckout = { showCheckoutDialog = true }
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ScannerPane(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.54f),
                    branchProducts = branchProducts,
                    localProducts = localProducts,
                    sales = state.sales,
                    currency = currency,
                    isSw = isSw,
                    lastAddedBanner = lastAddedBanner,
                    unmatchedScanCode = unmatchedScanCode,
                    onScanResult = ::handleScanResult,
                    onManualSubmit = ::handleScanAndAdd,
                    onDismissUnmatched = { unmatchedScanCode = null },
                    onQuickAddRoomProduct = { name, sku, barcode, priceText, stock ->
                        viewModel.quickSaveRoomProductAndAddToCart(
                            name = name,
                            sku = sku,
                            barcode = barcode,
                            priceText = priceText,
                            stockQty = stock
                        )
                        lastAddedBanner = if (isSw) "Imehifadhiwa & kuongezwa: $name" else "Saved $name to Room & added to transaction"
                        unmatchedScanCode = null
                    },
                    onOpenFullPos = onOpenFullPos
                )
                TransactionCartPane(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.46f),
                    state = state,
                    currency = currency,
                    isSw = isSw,
                    hideAmounts = effectiveHide,
                    onToggleHideAmounts = toggleHide,
                    onIncrement = { viewModel.updateCartQuantity(it.productId, 1L) },
                    onDecrement = { viewModel.updateCartQuantity(it.productId, -1L) },
                    onRemove = { viewModel.removeProductFromCart(it.productId) },
                    onClearCart = { showClearCartConfirm = true },
                    onCheckout = { showCheckoutDialog = true }
                )
            }
        }
    }

    if (showClearCartConfirm) {
        val count = state.cartItems.sumOf { it.qty }
        AlertDialog(
            onDismissRequest = { showClearCartConfirm = false },
            title = { Text(if (isSw) "Futa kikapu?" else "Clear transaction cart?") },
            text = {
                Text(
                    if (isSw) "Bidhaa $count zitaondolewa kwenye muamala huu wa sasa."
                    else "Remove all $count item(s) from the active transaction?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearCart()
                        lastAddedBanner = null
                        showClearCartConfirm = false
                    },
                    modifier = Modifier.testTag("scan_checkout_clear_confirm_button")
                ) {
                    Text(if (isSw) "Futa Kikapu" else "Clear Cart")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearCartConfirm = false },
                    modifier = Modifier.testTag("scan_checkout_clear_cancel_button")
                ) {
                    Text(if (isSw) "Ghairi" else "Cancel")
                }
            }
        )
    }

    if (showCheckoutDialog) {
        val pharmacyEnabled = state.activeBusiness?.enablePharmacyModule == true
        val restaurantEnabled = state.activeBusiness?.enableRestaurantModule == true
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
            customerSales = state.sales,
            onApplyManualDiscount = { discMinor, discPct, pinAuth -> viewModel.applyCartDiscount(discMinor, discPct, pinOverrideAuthorized = pinAuth, authorizedBy = if (pinAuth) "Manager PIN" else "") },
            onRedeemLoyaltyPoints = { pts, newDiscMinor ->
                viewModel.applyLoyaltyDiscount(pts, newDiscMinor)
            },
            onApplyPromoDiscount = { discMinor, discPct, code ->
                viewModel.applyPromoDiscount(discMinor, discPct, code)
            },
            onDismiss = { showCheckoutDialog = false },
            onConfirmSale = { payments, note, rxRef, tableName ->
                viewModel.submitSale(payments, note, rxRef, tableName)
                showCheckoutDialog = false
                lastAddedBanner = null
            },
            onConfirmSaleWithCustomer = { payments, note, rxRef, tableName, customerName, customerPhone, consent ->
                viewModel.submitSale(
                    payments, note, rxRef, tableName,
                    walkInCustomerName = customerName, walkInCustomerPhone = customerPhone, marketingConsent = consent
                )
                showCheckoutDialog = false
                lastAddedBanner = null
            },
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
                lastAddedBanner = null
            }
        )
    }
}

@Composable
private fun ScannerPane(
    modifier: Modifier,
    branchProducts: List<space.altavox.domain.model.Product>,
    localProducts: List<space.altavox.data.local.Product>,
    sales: List<space.altavox.domain.model.Sale>,
    currency: String,
    isSw: Boolean,
    lastAddedBanner: String?,
    unmatchedScanCode: String?,
    onScanResult: (BarcodeScanResult) -> Unit,
    onManualSubmit: (String) -> Unit,
    onDismissUnmatched: () -> Unit,
    onQuickAddRoomProduct: (name: String, sku: String, barcode: String, priceText: String, stock: Int) -> Unit,
    onOpenFullPos: () -> Unit
) {
    val posColors = LocalPosColors.current
    var showQuickAddDialog by remember(unmatchedScanCode) { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, posColors.border),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = posColors.accentBlueContainer
                    ) {
                        Icon(
                            imageVector = Icons.Filled.QrCodeScanner,
                            contentDescription = null,
                            tint = posColors.accentBlue,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.scan_checkout_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.scan_checkout_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = posColors.mutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                OutlinedButton(
                    onClick = onOpenFullPos,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("scan_checkout_open_pos_button")
                ) {
                    Icon(Icons.Filled.PointOfSale, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isSw) "Gridi POS" else "POS Grid", maxLines = 1)
                }
            }

            AnimatedVisibility(visible = !lastAddedBanner.isNullOrBlank()) {
                lastAddedBanner?.let { msg ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = posColors.successContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("scan_checkout_added_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = posColors.success, modifier = Modifier.size(18.dp))
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.labelMedium,
                                color = posColors.success,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(visible = !unmatchedScanCode.isNullOrBlank()) {
                unmatchedScanCode?.let { code ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = posColors.warningContainer,
                        border = BorderStroke(1.dp, posColors.warning.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("scan_checkout_unmatched_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isSw) "Barkodi '$code' haipo kwenye orodha" else "Barcode '$code' not in catalog",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = posColors.warning,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (isSw) "Iongeze kwenye stoo ya kifaa na uiunganishe na muamala huu." else "Add it to Room inventory and attach to this transaction.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.mutedText
                                )
                            }
                            TextButton(
                                onClick = { showQuickAddDialog = true },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("scan_checkout_quick_add_button")
                            ) {
                                Text(if (isSw) "Ongeza Haraka" else "Quick Add")
                            }
                        }
                    }
                }
            }

            ProductBarcodeScannerView(
                products = branchProducts,
                localProducts = localProducts,
                sales = sales,
                currency = currency,
                allowContinuousMode = true,
                initialContinuousMode = true,
                autoRequestPermission = false,
                onBarcodeScanned = onScanResult,
                onManualSubmit = onManualSubmit,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showQuickAddDialog && unmatchedScanCode != null) {
        val parsed = remember(unmatchedScanCode) { ScannedCodeParser.parse(unmatchedScanCode) }
        var name by remember { mutableStateOf(parsed.name) }
        var sku by remember { mutableStateOf(parsed.sku.ifBlank { unmatchedScanCode.takeLast(8).uppercase() }) }
        var priceText by remember { mutableStateOf(parsed.priceText) }
        var stockText by remember { mutableStateOf((parsed.stockQty ?: 10L).toString()) }

        AlertDialog(
            onDismissRequest = {
                showQuickAddDialog = false
                onDismissUnmatched()
            },
            title = { Text(if (isSw) "Ongeza Bidhaa Iliyoskaniwa" else "Quick Add Scanned Product") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${if (isSw) "Barkodi" else "Barcode"}: $unmatchedScanCode",
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = JetBrainsMonoFamily,
                        color = posColors.accentBlue
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(if (isSw) "Jina la Bidhaa" else "Product Name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_add_product_name")
                    )
                    OutlinedTextField(
                        value = sku,
                        onValueChange = { sku = it },
                        label = { Text("SKU") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_add_product_sku")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = priceText,
                            onValueChange = { priceText = it },
                            label = { Text("${if (isSw) "Bei" else "Price"} ($currency)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_add_product_price")
                        )
                        OutlinedTextField(
                            value = stockText,
                            onValueChange = { stockText = it.filter { ch -> ch.isDigit() } },
                            label = { Text(if (isSw) "Idadi Stoo" else "Stock Qty") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(0.8f)
                                .testTag("quick_add_product_stock")
                        )
                    }
                }
            },
            confirmButton = {
                val valid = name.isNotBlank() &&
                    (priceText.toDoubleOrNull() ?: -1.0) >= 0.0 &&
                    (stockText.toIntOrNull() ?: 0) > 0
                Button(
                    enabled = valid,
                    onClick = {
                        onQuickAddRoomProduct(
                            name,
                            sku,
                            unmatchedScanCode,
                            priceText,
                            stockText.toIntOrNull() ?: 1
                        )
                        showQuickAddDialog = false
                    },
                    modifier = Modifier.testTag("quick_add_save_and_add_button")
                ) {
                    Text(if (isSw) "Hifadhi & Ongeza" else "Save & Add to Sale")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showQuickAddDialog = false
                        onDismissUnmatched()
                    }
                ) {
                    Text(if (isSw) "Ghairi" else "Cancel")
                }
            }
        )
    }
}

@Composable
private fun TransactionCartPane(
    modifier: Modifier,
    state: PosUiState,
    currency: String,
    isSw: Boolean,
    hideAmounts: Boolean,
    onToggleHideAmounts: () -> Unit,
    onIncrement: (CartItem) -> Unit,
    onDecrement: (CartItem) -> Unit,
    onRemove: (CartItem) -> Unit,
    onClearCart: () -> Unit,
    onCheckout: () -> Unit
) {
    val posColors = LocalPosColors.current
    val itemCount = state.cartItems.sumOf { it.qty }
    fun displayMoney(amountMinor: Long): String =
        DashboardDisplayHelper.maskIfHidden(MoneyFormatter.format(amountMinor, currency), hideAmounts)

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, posColors.border),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ShoppingCart,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (isSw) "Muamala ($itemCount)" else "Active Transaction ($itemCount)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PrivacyBalanceToggleButton(
                        hidden = hideAmounts,
                        isSw = isSw,
                        onToggle = onToggleHideAmounts,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        tag = "scan_checkout_privacy_toggle_button"
                    )
                    if (state.cartItems.isNotEmpty()) {
                        TextButton(
                            onClick = onClearCart,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("scan_checkout_clear_button")
                        ) {
                            Text(if (isSw) "Futa" else "Clear", color = posColors.danger)
                        }
                    }
                }
            }

            HorizontalDivider()

            if (state.cartItems.isEmpty()) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(16.dp)
                        .testTag("scan_checkout_empty_cart"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.AddShoppingCart,
                        contentDescription = null,
                        tint = posColors.mutedText,
                        modifier = Modifier.size(40.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (isSw) "Kikapu ni Kitupu" else "Transaction Cart Empty",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.scan_checkout_empty_cart),
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("scan_checkout_cart_list"),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(state.cartItems, key = { it.productId }) { item ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("scan_checkout_cart_item_${item.sku.ifBlank { item.productId }}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${item.sku} • ${displayMoney(item.unitPriceMinor)} x ${item.qty}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = posColors.mutedText
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { onDecrement(item) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Filled.Remove, contentDescription = "Decrease ${item.name} quantity")
                                    }
                                    Text(
                                        text = "${item.qty}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    IconButton(
                                        onClick = { onIncrement(item) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Filled.Add, contentDescription = "Increase ${item.name} quantity")
                                    }
                                    IconButton(
                                        onClick = { onRemove(item) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = "Remove ${item.name}",
                                            tint = posColors.danger
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (isSw) "Jumla Ndogo" else "Subtotal", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                    Text(displayMoney(state.cartTotals.subtotalMinor), style = MaterialTheme.typography.bodySmall)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (isSw) "Kodi / VAT" else "Tax / VAT", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                    Text(displayMoney(state.cartTotals.taxMinor), style = MaterialTheme.typography.bodySmall)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    val scanTotalUnits = remember(state.cartItems) {
                        state.cartItems.sumOf { it.qty.coerceAtLeast(1L) }.toString()
                    }
                    val scanTotalScale = rememberCheckoutTotalScaleState(
                        totalMinor = state.cartTotals.totalMinor,
                        itemCount = state.cartItems.size,
                        unitsKey = scanTotalUnits
                    )
                    val scanTotalPivotX = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 0f else 1f
                    Text(if (isSw) "Jumla ya Kulipa" else "Total Due", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = displayMoney(state.cartTotals.totalMinor),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .graphicsLayer {
                                val s = scanTotalScale.value
                                scaleX = s
                                scaleY = s
                                transformOrigin = TransformOrigin(scanTotalPivotX, 0.5f)
                            }
                            .testTag("scan_checkout_total")
                    )
                }
            }

            Button(
                onClick = onCheckout,
                enabled = state.cartItems.isNotEmpty(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("scan_checkout_pay_button")
            ) {
                Text(
                    text = if (state.cartItems.isEmpty()) {
                        if (isSw) "Skani Bidhaa Kulipia" else "Scan Items to Checkout"
                    } else {
                        "${if (isSw) "Lipia" else "Checkout"} • ${displayMoney(state.cartTotals.totalMinor)}"
                    },
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

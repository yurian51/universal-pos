package space.altavox.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Discount
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.altavox.domain.finance.CartItem
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.PosPermission
import space.altavox.ui.PosUiState
import space.altavox.ui.PosViewModel
import space.altavox.ui.components.LiveTillDrawerPill
import space.altavox.ui.hardware.ReceiptPrinterStatusPill
import space.altavox.ui.hardware.SeamlessReceiptPrinterController
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors
import java.math.BigDecimal

@Composable
internal fun CartPane(
    modifier: Modifier,
    state: PosUiState,
    viewModel: PosViewModel,
    printerController: SeamlessReceiptPrinterController,
    restaurantEnabled: Boolean,
    allowNegativeStock: Boolean,
    qtyDecimalPlaces: Int,
    isCompact: Boolean = false,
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
    onBrowseCatalog: () -> Unit = {},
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
    val totalUnitsQty = remember(state.cartItems) {
        state.cartItems.fold(BigDecimal.ZERO) { acc, item -> acc.add(item.effectiveQty) }
    }
    val cartIsSw = state.language == "sw"
    val cartHaptic = LocalHapticFeedback.current
    var showClearCartConfirm by remember { mutableStateOf(false) }

    if (showClearCartConfirm) {
        AlertDialog(
            onDismissRequest = { showClearCartConfirm = false },
            title = { Text(if (cartIsSw) "Futa kikapu chote?" else "Clear entire cart?") },
            text = {
                Text(
                    if (cartIsSw) {
                        "Bidhaa zote (${state.cartItems.size}) zitaondolewa kwenye kikapu hiki. Unaweza kuendelea?"
                    } else {
                        "All ${state.cartItems.size} item(s) will be removed from the current cart."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        cartHaptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.clearCart()
                        viewModel.notify(if (cartIsSw) "Kikapu kimesafishwa." else "Cart cleared.")
                        showClearCartConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = posColors.danger),
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_clear_cart_confirm_button")
                ) {
                    Text(if (cartIsSw) "Futa" else "Clear")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showClearCartConfirm = false },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_clear_cart_cancel_button")
                ) {
                    Text(if (cartIsSw) "Ghairi" else "Cancel")
                }
            }
        )
    }

    Card(
        modifier = modifier,
        shape = RoundedCornerShape(if (isCompact) 18.dp else 22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, posColors.border)
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = if (isCompact) 10.dp else 14.dp, vertical = if (isCompact) 8.dp else 14.dp)) {
            if (isCompact) {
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
                        Text(
                            text = state.strings.cart,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primaryContainer) {
                            Text(
                                text = "${state.cartItems.size} · ${MoneyFormatter.formatQuantity(totalUnitsQty, qtyDecimalPlaces)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onBrowseCatalog,
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_cart_add_more_button")
                        ) {
                            Icon(
                                Icons.Filled.Add,
                                contentDescription = if (cartIsSw) "Ongeza bidhaa" else "Add item",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (state.cartItems.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    cartHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showClearCartConfirm = true
                                },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_clear_cart_button")
                            ) {
                                Icon(
                                    Icons.Filled.DeleteSweep,
                                    contentDescription = if (cartIsSw) "Futa kikapu" else "Clear cart",
                                    tint = posColors.danger
                                )
                            }
                        }
                    }
                }

                LazyRow(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item {
                        FilterChip(
                            selected = state.selectedCustomer != null,
                            onClick = onOpenCustomer,
                            leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = {
                                Text(
                                    text = state.selectedCustomer?.name?.take(14) ?: if (cartIsSw) "Mteja" else "Customer",
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_customer_button")
                        )
                    }
                    item {
                        FilterChip(
                            selected = state.cartTotals.cartDiscountMinor > 0L,
                            enabled = state.cartItems.isNotEmpty(),
                            onClick = onOpenDiscount,
                            leadingIcon = { Icon(Icons.Filled.Discount, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = {
                                Text(
                                    text = if (state.cartDiscountPercent > 0) "${state.cartDiscountPercent}%"
                                    else if (cartIsSw) "Punguzo" else "Discount",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_discount_button")
                        )
                    }
                    item {
                        FilterChip(
                            selected = state.taxEnabled,
                            onClick = { viewModel.setTaxEnabled(!state.taxEnabled) },
                            label = {
                                val taxLabel = when {
                                    !state.taxEnabled -> if (cartIsSw) "Bila Kodi" else "Tax Off"
                                    state.activeBusiness?.taxInclusivePricing == true -> if (cartIsSw) "VAT Ndani" else "VAT Incl."
                                    else -> "VAT"
                                }
                                Text(taxLabel, style = MaterialTheme.typography.labelSmall)
                            },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_tax_toggle_chip")
                        )
                    }
                    item {
                        FilterChip(
                            selected = state.parkedCarts.isNotEmpty(),
                            onClick = onOpenParked,
                            leadingIcon = { Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = {
                                val countSuffix = if (state.parkedCarts.isNotEmpty()) " (${state.parkedCarts.size})" else ""
                                Text((if (cartIsSw) "Zilizoshikiliwa" else "Parked") + countSuffix, style = MaterialTheme.typography.labelSmall)
                            },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_parked_button")
                        )
                    }
                    if (state.hasPermission(PosPermission.VIEW_SALES)) {
                        item {
                            FilterChip(
                                selected = false,
                                onClick = onOpenHistory,
                                leadingIcon = { Icon(Icons.Filled.Receipt, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text(if (cartIsSw) "Historia" else "History", style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_history_button")
                            )
                        }
                    }
                    item {
                        FilterChip(
                            selected = false,
                            onClick = onOpenQuotations,
                            leadingIcon = { Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(if (cartIsSw) "Nukuu" else "Quotes", style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_quotations_button")
                        )
                    }
                    if (restaurantEnabled) {
                        item {
                            FilterChip(
                                selected = false,
                                onClick = onOpenTables,
                                leadingIcon = { Icon(Icons.Filled.Restaurant, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text(if (cartIsSw) "Meza" else "Tables", style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_tables_kds_button")
                            )
                        }
                    }
                    item {
                        FilterChip(
                            selected = state.selectedAdditionalChargeMinor > 0L || state.selectedDueDateIso.isNotBlank(),
                            onClick = onOpenInvoiceOptions,
                            leadingIcon = { Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = {
                                val chg = if (state.selectedAdditionalChargeMinor > 0L) " · +${MoneyFormatter.format(state.selectedAdditionalChargeMinor, currency)}" else ""
                                Text("#$activePrefix$chg", style = MaterialTheme.typography.labelSmall)
                            },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_invoice_meta_chip")
                        )
                    }
                }
            } else {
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
                                    Icon(Icons.Filled.Restaurant, contentDescription = if (cartIsSw) "Meza & Jikoni" else "Dining Tables & KDS")
                                }
                            }
                        }
                        item {
                            IconButton(
                                onClick = onOpenQuotations,
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_quotations_button")
                            ) {
                                Icon(Icons.Filled.Description, contentDescription = if (cartIsSw) "Nukuu" else "Quotations")
                            }
                        }
                        item {
                            IconButton(onClick = onOpenCustomer, modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_customer_button")) {
                                Icon(Icons.Filled.Person, contentDescription = if (cartIsSw) "Chagua Mteja (F2)" else "Select Customer (F2)")
                            }
                        }
                        item {
                            IconButton(
                                enabled = state.cartItems.isNotEmpty(),
                                onClick = onOpenDiscount,
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_discount_button")
                            ) {
                                Icon(Icons.Filled.Discount, contentDescription = if (cartIsSw) "Punguzo la Bili (F3)" else "Bill Discount (F3)")
                            }
                        }
                        item {
                            IconButton(onClick = onOpenParked, modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_parked_button")) {
                                Icon(Icons.Filled.Restore, contentDescription = if (cartIsSw) "Bili Zilizoshikiliwa (${state.parkedCarts.size})" else "Parked Bills (${state.parkedCarts.size})")
                            }
                        }
                        if (state.hasPermission(PosPermission.VIEW_SALES)) {
                            item {
                                IconButton(onClick = onOpenHistory, modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_history_button")) {
                                    Icon(Icons.Filled.Receipt, contentDescription = if (cartIsSw) "Historia ya Mauzo" else "Sales History & Void")
                                }
                            }
                        }
                        if (state.cartItems.isNotEmpty()) {
                            item {
                                IconButton(
                                    onClick = {
                                        cartHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        showClearCartConfirm = true
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_clear_cart_button")
                                ) {
                                    Icon(
                                        Icons.Filled.DeleteSweep,
                                        contentDescription = if (cartIsSw) "Futa kikapu" else "Clear cart",
                                        tint = posColors.danger
                                    )
                                }
                            }
                        }
                        item {
                            IconButton(
                                onClick = onOpenInvoiceOptions,
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_invoice_options_button")
                            ) {
                                Icon(Icons.Filled.Tune, contentDescription = if (cartIsSw) "Chaguo za kodi na ankara" else "Invoice tax, charges & round-off options")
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
                                    !state.taxEnabled -> if (cartIsSw) "Bila Kodi" else "Tax Off"
                                    state.activeBusiness?.taxInclusivePricing == true -> if (cartIsSw) "VAT Imejumuishwa" else "VAT Included"
                                    else -> if (cartIsSw) "VAT Imeongezwa" else "VAT Added"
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
                                val due = if (state.selectedDueDateIso.isNotBlank()) " · ${if (cartIsSw) "Mwisho" else "Due"} ${state.selectedDueDateIso}" else ""
                                Text("#$activePrefix$chg$due", style = MaterialTheme.typography.labelSmall)
                            },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_invoice_meta_chip")
                        )
                    }
                    item {
                        LiveTillDrawerPill(
                            openSession = state.openCashSession,
                            currency = currency,
                            isSw = cartIsSw,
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
            }

            if (state.selectedCustomer != null) {
                val cust = state.selectedCustomer
                Surface(
                    onClick = onOpenCustomer,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp).testTag("pos_cart_customer_banner")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f).padding(vertical = 8.dp)
                        ) {
                            Icon(
                                Icons.Filled.Person,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = "${cust.name} · ${cust.priceTier}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { viewModel.selectCustomer(null) },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_cart_clear_customer_button")
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = if (cartIsSw) "Ondoa mteja" else "Remove customer",
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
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
                        text = if (cartIsSw) {
                            "Kikapu hakina bidhaa. Skani barkodi au chagua kutoka katalogi."
                        } else {
                            "Scan a barcode or pick items from the catalog to begin a sale."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = posColors.mutedText,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("pos_empty_cart_instruction")
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onScanOrSearch,
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_empty_scan_search_button")
                        ) {
                            Icon(Icons.Filled.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (cartIsSw) "Skani barkodi" else "Scan or search item")
                        }
                        if (isCompact) {
                            OutlinedButton(
                                onClick = onBrowseCatalog,
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("pos_empty_browse_catalog_button")
                            ) {
                                Icon(Icons.Filled.Storefront, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (cartIsSw) "Katalogi" else "Catalog")
                            }
                        }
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
                            isSw = cartIsSw,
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

            val showMarginGuard = state.cartItems.isNotEmpty() &&
                (state.hasPermission(PosPermission.ACCESS_FINANCIALS) || state.hasPermission(PosPermission.APPLY_DISCOUNTS))
            val estCostMinor = remember(state.cartItems, showMarginGuard) {
                if (!showMarginGuard) 0L else state.cartItems.sumOf { line ->
                    if (line.isService) 0L else (line.effectiveStockUnitsForDeduction * line.unitCostMinor)
                }
            }
            CartSummaryFooter(
                isCompact = isCompact,
                isSw = cartIsSw,
                currency = currency,
                itemCount = state.cartItems.size,
                totalUnitsFormatted = MoneyFormatter.formatQuantity(totalUnitsQty, qtyDecimalPlaces),
                subtotalLabel = state.strings.subtotal,
                totalLabel = state.strings.total,
                holdLabel = state.strings.holdSale,
                subtotalMinor = state.cartTotals.subtotalMinor,
                lineDiscountsMinor = state.cartTotals.lineDiscountsMinor,
                cartDiscountMinor = state.cartTotals.cartDiscountMinor,
                cartDiscountPercent = state.cartDiscountPercent,
                discountAppliedBy = state.discountAppliedBy,
                taxEnabled = state.taxEnabled,
                taxInclusivePricing = state.activeBusiness?.taxInclusivePricing == true,
                taxMinor = state.cartTotals.taxMinor,
                additionalChargeLabel = state.cartTotals.additionalChargeLabel,
                additionalChargeMinor = state.cartTotals.additionalChargeMinor,
                roundOffMinor = state.cartTotals.roundOffMinor,
                activeRoundStep = activeRoundStep,
                totalMinor = state.cartTotals.totalMinor,
                showMarginGuard = showMarginGuard,
                estimatedCostMinor = estCostMinor,
                canCreateSales = state.hasPermission(PosPermission.CREATE_SALES),
                hasItems = state.cartItems.isNotEmpty(),
                onHold = onOpenHoldPrompt,
                onCheckout = onCheckout
            )
        }
    }
}

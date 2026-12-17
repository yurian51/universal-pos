package space.altavox.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import space.altavox.domain.finance.DashboardDisplayHelper
import space.altavox.domain.finance.DocumentAndOrderFilterHelper
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.finance.PhoneDialHelper
import space.altavox.domain.finance.StoreOrderStatusFilter
import space.altavox.domain.model.AppBrand
import space.altavox.domain.model.Product
import space.altavox.domain.model.StoreOrder
import space.altavox.ui.PosUiState
import space.altavox.ui.PosViewModel
import space.altavox.ui.BusinessSuiteUiState
import space.altavox.ui.components.ClearSearchIconButton
import space.altavox.ui.components.ContactPhonePickerIconButton
import space.altavox.ui.components.PosPageHeader
import space.altavox.ui.components.PosStatusBadge
import space.altavox.ui.components.PrivacyBalanceToggleButton
import space.altavox.ui.export.ReceiptAndExportHelper
import space.altavox.ui.screens.engines.QrMatrixCanvas
import space.altavox.ui.theme.LocalPosColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnlineStoreScreen(
    state: PosUiState,
    suiteState: BusinessSuiteUiState,
    viewModel: PosViewModel,
    onNavigateToPos: () -> Unit,
    hideAmounts: Boolean = false,
    onToggleHideAmounts: ((Boolean) -> Unit)? = null
) {
    val isSw = state.language == "sw"
    val biz = state.activeBusiness
    val currency = biz?.currency ?: "TZS"
    val posColors = LocalPosColors.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    var localHideOverride by remember(hideAmounts) { mutableStateOf<Boolean?>(null) }
    val effectiveHide = localHideOverride ?: hideAmounts
    fun maskMoney(minor: Long): String = DashboardDisplayHelper.maskIfHidden(MoneyFormatter.format(minor, currency), effectiveHide)

    var showNewOrderDialog by remember { mutableStateOf(false) }
    var catalogInStockOnly by remember { mutableStateOf(true) }
    var orderSearchQuery by remember { mutableStateOf("") }
    var orderStatusFilter by remember { mutableStateOf(StoreOrderStatusFilter.ALL) }

    val catalogProducts = remember(state.products, catalogInStockOnly) {
        if (catalogInStockOnly) state.products.filter { it.stockQty > 0L && !it.isQuarantined }
        else state.products.filter { !it.isQuarantined }
    }
    val storefrontPayload = remember(biz?.id, biz?.name, catalogProducts.size) {
        "UPOS|STORE|${biz?.id ?: ""}|${biz?.name ?: "Store"}|SKU:${catalogProducts.size}|${AppBrand.OFFICIAL_WEBSITE}"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        PosPageHeader(
            title = if (isSw) "Duka la Mtandaoni & Katalogi" else "Online Store & Digital Catalog",
            subtitle = if (isSw) {
                "Shiriki orodha ya bidhaa na bei kwa WhatsApp na pokea oda za wateja"
            } else {
                "Share your live product catalog via WhatsApp/QR & fulfil customer delivery or pickup orders"
            }
        ) {
            PrivacyBalanceToggleButton(
                hidden = effectiveHide,
                isSw = isSw,
                onToggle = {
                    val next = !effectiveHide
                    localHideOverride = next
                    onToggleHideAmounts?.invoke(next)
                },
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                tag = "online_store_privacy_toggle_button"
            )
            PosStatusBadge(
                label = "${suiteState.storeOrders.count { it.status !in setOf("CONVERTED", "CANCELLED") }} ${if (isSw) "wazi" else "open"}",
                foreground = posColors.success,
                container = posColors.successContainer
            )
            Button(
                onClick = { showNewOrderDialog = true },
                modifier = Modifier.testTag("new_store_order_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isSw) "Oda Mpya" else "New Store Order")
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
            shape = RoundedCornerShape(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                QrMatrixCanvas(
                    content = storefrontPayload,
                    sizeDp = 96.dp,
                    showBrandLogo = biz?.showLogoOnQr == true,
                    logoBase64 = biz?.logoBase64.orEmpty()
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "${biz?.name ?: "My Store"} — ${if (isSw) "Katalogi ya Dijitali" else "Digital Catalog"}",
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${catalogProducts.size} ${if (isSw) "bidhaa zinazopatikana" else "active items ready to share"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (isSw) "Zilizopo stoo pekee" else "In-stock only", style = MaterialTheme.typography.labelSmall)
                        Switch(checked = catalogInStockOnly, onCheckedChange = { catalogInStockOnly = it })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = {
                                val text = buildString {
                                    appendLine("*${biz?.name?.uppercase() ?: "STORE"} — PRODUCT CATALOG*")
                                    if (!biz?.phone.isNullOrBlank()) appendLine("Order Tel/WhatsApp: ${biz?.phone}")
                                    appendLine("--------------------------------")
                                    catalogProducts.take(40).forEachIndexed { idx, p ->
                                        appendLine("${idx + 1}. ${p.name} (${p.unit}) — ${MoneyFormatter.format(p.sellingPriceMinor, currency)}")
                                    }
                                    appendLine("--------------------------------")
                                    appendLine("Reply with item names & quantities to order!")
                                }
                                ReceiptAndExportHelper.shareTextViaIntent(context, "${biz?.name ?: "Store"} Catalog", text)
                            },
                            modifier = Modifier.testTag("share_catalog_button")
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isSw) "Shiriki Katalogi" else "Share Catalog")
                        }
                    }
                }
            }
        }

        val orderCounts = remember(suiteState.storeOrders, orderSearchQuery) {
            DocumentAndOrderFilterHelper.countStoreOrdersByStatus(suiteState.storeOrders, orderSearchQuery)
        }
        val visibleOrders = remember(suiteState.storeOrders, orderSearchQuery, orderStatusFilter) {
            DocumentAndOrderFilterHelper.filterStoreOrders(suiteState.storeOrders, orderSearchQuery, orderStatusFilter)
        }
        val hasActiveFilters = orderSearchQuery.isNotBlank() || orderStatusFilter != StoreOrderStatusFilter.ALL

        if (suiteState.storeOrders.isNotEmpty()) {
            OutlinedTextField(
                value = orderSearchQuery,
                onValueChange = { orderSearchQuery = it },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    ClearSearchIconButton(
                        query = orderSearchQuery,
                        isSw = isSw,
                        onClear = { orderSearchQuery = "" },
                        tag = "online_store_search_clear_button"
                    )
                },
                placeholder = {
                    Text(if (isSw) "Tafuta oda, mteja, simu au anwani" else "Search order #, customer, phone or address")
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("online_store_search_input")
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StoreOrderStatusFilter.entries.forEach { option ->
                    val count = orderCounts[option] ?: 0
                    FilterChip(
                        selected = orderStatusFilter == option,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            orderStatusFilter = if (orderStatusFilter == option && option != StoreOrderStatusFilter.ALL) {
                                StoreOrderStatusFilter.ALL
                            } else {
                                option
                            }
                        },
                        label = { Text("${option.label(isSw)} ($count)") },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("online_store_filter_${option.name.lowercase()}")
                    )
                }
            }
        }

        PullToRefreshBox(
            isRefreshing = state.isDashboardRefreshing,
            onRefresh = { viewModel.refreshDashboardFromFirestore() },
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) {
        if (suiteState.storeOrders.isEmpty()) {
            Card(shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Storefront, contentDescription = null, modifier = Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = if (isSw) "Hakuna oda za mtandaoni bado. Shiriki katalogi yako kuanza!" else "No online orders yet. Share your catalog or record an incoming WhatsApp/store order.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        } else if (visibleOrders.isEmpty() && hasActiveFilters) {
            Card(shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(32.dp), tint = posColors.mutedText)
                    Text(
                        text = if (isSw) "Hakuna oda zinazolingana na vichujio." else "No orders match the current filters.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedButton(
                        onClick = { orderSearchQuery = ""; orderStatusFilter = StoreOrderStatusFilter.ALL },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("online_store_clear_filters_button")
                    ) {
                        Text(if (isSw) "Safisha vichujio" else "Clear filters")
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(visibleOrders, key = { it.id }) { order ->
                    val (color, bg) = when (order.status) {
                        "CONVERTED", "DELIVERED" -> posColors.success to posColors.successContainer
                        "CANCELLED" -> posColors.danger to posColors.dangerContainer
                        "DISPATCHED", "PACKED", "CONFIRMED" -> posColors.accentBlue to posColors.accentBlueContainer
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
                                    Text("${order.orderNumber} • ${order.customerName}", fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "${order.fulfilmentType} • ${order.customerPhone} ${if (order.deliveryAddress.isNotBlank()) "• ${order.deliveryAddress}" else ""}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = posColors.mutedText
                                    )
                                }
                                PosStatusBadge(order.status, color, bg)
                            }
                            Text(
                                text = "${order.items.size} ${if (isSw) "bidhaa" else "items"} • ${maskMoney(order.totalMinor)}",
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                when (order.status) {
                                    "NEW" -> FilledTonalButton(onClick = { viewModel.suite.updateStoreOrderStatus(order.id, "CONFIRMED") }) {
                                        Text(if (isSw) "Thibitisha" else "Confirm")
                                    }
                                    "CONFIRMED" -> FilledTonalButton(onClick = { viewModel.suite.updateStoreOrderStatus(order.id, "PACKED") }) {
                                        Text(if (isSw) "Fungasha" else "Pack")
                                    }
                                    "PACKED" -> FilledTonalButton(onClick = { viewModel.suite.updateStoreOrderStatus(order.id, "DISPATCHED") }) {
                                        Text(if (isSw) "Tuma" else "Dispatch")
                                    }
                                    "DISPATCHED" -> FilledTonalButton(onClick = { viewModel.suite.updateStoreOrderStatus(order.id, "DELIVERED") }) {
                                        Text(if (isSw) "Imefika" else "Delivered")
                                    }
                                }
                                if (order.status !in setOf("CONVERTED", "CANCELLED")) {
                                    Button(
                                        onClick = {
                                            viewModel.loadStoreOrderToCart(order)
                                            onNavigateToPos()
                                        },
                                        modifier = Modifier.testTag("convert_store_order_${order.id}")
                                    ) {
                                        Icon(Icons.Filled.PointOfSale, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (isSw) "Maliza POS" else "Bill in POS")
                                    }
                                }
                                val dialNumber = remember(order.customerPhone) {
                                    PhoneDialHelper.sanitizeForDialer(order.customerPhone)
                                }
                                if (dialNumber.isNotEmpty()) {
                                    IconButton(
                                        onClick = {
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", dialNumber, null)))
                                            }.onFailure {
                                                viewModel.notify(if (isSw) "Haiwezekani kufungua simu" else "No phone dialer available")
                                            }
                                        },
                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("online_store_call_${order.id}")
                                    ) {
                                        Icon(
                                            Icons.Filled.Call,
                                            contentDescription = if (isSw) "Piga simu kwa ${order.customerName}" else "Call ${order.customerName}",
                                            tint = posColors.success,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                OutlinedButton(onClick = {
                                    ReceiptAndExportHelper.shareWhatsAppOrReminder(
                                        context,
                                        order.customerPhone,
                                        order.orderNumber,
                                        "Order ${order.orderNumber} (${order.status}) from ${biz?.name}: Total ${MoneyFormatter.format(order.totalMinor, currency)}"
                                    )
                                }) {
                                    Icon(Icons.Filled.Share, contentDescription = if (isSw) "Shiriki oda" else "Share order", modifier = Modifier.size(15.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }

    if (showNewOrderDialog) {
        NewStoreOrderDialog(
            state = state,
            onDismiss = { showNewOrderDialog = false },
            onSave = { order ->
                viewModel.suite.saveStoreOrder(order)
                showNewOrderDialog = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewStoreOrderDialog(
    state: PosUiState,
    onDismiss: () -> Unit,
    onSave: (StoreOrder) -> Unit
) {
    val isSw = state.language == "sw"
    val currency = state.activeBusiness?.currency ?: "TZS"
    var customerName by remember { mutableStateOf("") }
    var customerPhone by remember { mutableStateOf("") }
    var deliveryAddress by remember { mutableStateOf("") }
    var fulfilmentType by remember { mutableStateOf("DELIVERY") }
    var paymentNote by remember { mutableStateOf("Pay on Delivery / M-Pesa") }

    var selectedProduct by remember { mutableStateOf<Product?>(state.products.firstOrNull()) }
    var prodExpanded by remember { mutableStateOf(false) }
    var qtyText by remember { mutableStateOf("1") }
    val lines = remember { mutableStateListOf<Pair<Product, Long>>() }
    val totalMinor = lines.sumOf { (p, q) -> p.sellingPriceMinor * q }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isSw) "Oda Mpya ya Mtandaoni" else "New Online Store Order") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = customerName,
                    onValueChange = { customerName = it },
                    label = { Text(if (isSw) "Jina la Mteja *" else "Customer Name *") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = customerPhone,
                    onValueChange = { customerPhone = it.take(40) },
                    label = { Text(if (isSw) "Simu / WhatsApp (andika au chagua)" else "Phone / WhatsApp (type or pick)") },
                    trailingIcon = {
                        ContactPhonePickerIconButton(
                            isSwahili = isSw,
                            tag = "online_store_phone_book_button",
                            onContactPicked = { picked ->
                                customerPhone = picked.phone.take(40)
                                if (customerName.isBlank() && picked.displayName.isNotBlank()) {
                                    customerName = picked.displayName.take(120)
                                }
                            }
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("online_store_customer_phone_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("DELIVERY", "PICKUP").forEach { mode ->
                        val active = fulfilmentType == mode
                        FilledTonalButton(onClick = { fulfilmentType = mode }) {
                            Text(if (active) "* $mode" else mode)
                        }
                    }
                }
                if (fulfilmentType == "DELIVERY") {
                    OutlinedTextField(
                        value = deliveryAddress,
                        onValueChange = { deliveryAddress = it },
                        label = { Text(if (isSw) "Anwani" else "Delivery Address") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    ExposedDropdownMenuBox(
                        expanded = prodExpanded,
                        onExpandedChange = { prodExpanded = it },
                        modifier = Modifier.weight(1.7f)
                    ) {
                        OutlinedTextField(
                            value = selectedProduct?.name ?: "Product",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Item") },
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
                            lines.add(p to q)
                        }
                    ) { Text("+") }
                }
                if (lines.isNotEmpty()) {
                    HorizontalDivider()
                    lines.forEach { (p, q) ->
                        Text("${p.name} x $q = ${MoneyFormatter.format(p.sellingPriceMinor * q, currency)}", style = MaterialTheme.typography.bodySmall)
                    }
                    Text("Total: ${MoneyFormatter.format(totalMinor, currency)}", fontWeight = FontWeight.Bold)
                }
                OutlinedTextField(
                    value = paymentNote,
                    onValueChange = { paymentNote = it },
                    label = { Text("Payment Note") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = customerName.isNotBlank() && lines.isNotEmpty(),
                onClick = {
                    onSave(
                        StoreOrder(
                            branchId = state.activeBranch?.id.orEmpty(),
                            customerName = customerName.trim(),
                            customerPhone = customerPhone.trim(),
                            deliveryAddress = deliveryAddress.trim(),
                            fulfilmentType = fulfilmentType,
                            totalMinor = totalMinor,
                            paymentNote = paymentNote.trim(),
                            items = lines.map { (p, q) ->
                                mapOf(
                                    "productId" to p.id,
                                    "name" to p.name,
                                    "sku" to p.sku,
                                    "qty" to q,
                                    "unitPriceMinor" to p.sellingPriceMinor
                                )
                            }
                        )
                    )
                },
                modifier = Modifier.testTag("confirm_save_store_order")
            ) {
                Text(if (isSw) "Unda Oda" else "Create Order")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

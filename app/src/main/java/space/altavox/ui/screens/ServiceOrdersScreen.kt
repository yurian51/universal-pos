package space.altavox.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import space.altavox.ui.omnia.UniversalActionMenuButton
import space.altavox.ui.omnia.toOmniaRef
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import space.altavox.data.local.PaperProductEntity
import space.altavox.data.local.ServiceOrderEntity
import space.altavox.domain.finance.DashboardDisplayHelper
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.finance.PhoneDialHelper
import space.altavox.domain.model.Product
import space.altavox.domain.paper.PaperCalculationEngine
import space.altavox.domain.paper.PrintSides
import space.altavox.ui.components.ClearSearchIconButton
import space.altavox.ui.components.ContactPhonePickerIconButton
import space.altavox.ui.components.PrivacyBalanceToggleButton
import space.altavox.ui.theme.LocalPosColors

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ServiceOrdersScreen(
    services: List<Product>,
    orders: List<ServiceOrderEntity>,
    currency: String,
    onCreateOrder: (
        String, String, String, String, String, Long, String, String, String,
        String, String, Long, Long, String, String, String, String, String, Long, Long
    ) -> Unit,
    onUpdateStatus: (ServiceOrderEntity, String, String) -> Unit,
    onOpenServiceCatalog: () -> Unit = {},
    paperProducts: List<PaperProductEntity> = emptyList(),
    onRecordOrderPaper: (ServiceOrderEntity, String, Long, Long?) -> Unit = { _, _, _, _ -> },
    onOpenPaperManagement: () -> Unit = {},
    onChargeInPos: (ServiceOrderEntity) -> Unit = {},
    isSwahili: Boolean = false,
    hideAmounts: Boolean = false,
    onToggleHideAmounts: ((Boolean) -> Unit)? = null
) {
    val context = LocalContext.current
    var localHideOverride by remember(hideAmounts) { mutableStateOf<Boolean?>(null) }
    val effectiveHide = localHideOverride ?: hideAmounts
    fun displayMoney(amountMinor: Long): String =
        DashboardDisplayHelper.maskIfHidden(MoneyFormatter.format(amountMinor, currency), effectiveHide)
    var selectedService by remember(services) { mutableStateOf(services.firstOrNull()) }
    var serviceMenu by remember { mutableStateOf(false) }
    var unitMenu by remember { mutableStateOf(false) }
    var customer by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var quantity by remember { mutableStateOf("1") }
    var unit by remember { mutableStateOf("Job") }
    var paperSize by remember { mutableStateOf("A4") }
    var paperType by remember { mutableStateOf("80gsm") }
    var sides by remember { mutableStateOf("Single-sided") }
    var colour by remember { mutableStateOf("Black & White") }
    var pages by remember { mutableStateOf("1") }
    var copies by remember { mutableStateOf("1") }
    var finishing by remember { mutableStateOf("") }
    var dueDate by remember { mutableStateOf("") }
    var eventDate by remember { mutableStateOf("") }
    var designNotes by remember { mutableStateOf("") }
    var instructions by remember { mutableStateOf("") }
    var quote by remember { mutableStateOf("") }
    var deposit by remember { mutableStateOf("0") }
    var orderSearchQuery by remember { mutableStateOf("") }
    var orderStatusFilter by remember { mutableStateOf("ALL") }
    var pendingPaperOrder by remember { mutableStateOf<ServiceOrderEntity?>(null) }
    val posColors = LocalPosColors.current
    val showPrintSpecifications = selectedService?.let { requiresPrintSpecifications(it.category) } == true
    val parsedQuantity = quantity.toLongOrNull()
    val quotedAmountMinor = MoneyFormatter.parseInputToMinor(quote, currency)
    val depositAmountMinor = MoneyFormatter.parseInputToMinor(deposit, currency)
    val canSaveOrder = selectedService != null && isValidServiceOrderDraft(
        customerName = customer,
        quantity = parsedQuantity,
        quoteMinor = quotedAmountMinor,
        depositMinor = depositAmountMinor
    )
    val visibleOrders = remember(orders, orderSearchQuery, orderStatusFilter) {
        filterServiceOrders(orders, orderSearchQuery, orderStatusFilter)
    }
    val orderStatusOptions = listOf(
        "ALL" to if (isSwahili) "Zote" else "All",
        "ACTIVE" to if (isSwahili) "Zinazoendelea" else "Active",
        "READY" to if (isSwahili) "Tayari" else "Ready",
        "DELIVERED" to if (isSwahili) "Zimekabidhiwa" else "Delivered",
        "CANCELLED" to if (isSwahili) "Zimeghairiwa" else "Cancelled"
    )
    val unitOptions = remember(selectedService) {
        (listOfNotNull(selectedService?.unit?.takeIf { it.isNotBlank() }) +
            listOf("Job", "Page", "Copy", "Sheet", "Ream", "Book", "Poster", "Binding", "Hour", "Piece"))
            .distinct()
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (isSwahili) "Oda za Huduma" else "Service Orders",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.weight(1f)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                PrivacyBalanceToggleButton(
                    hidden = effectiveHide,
                    isSw = isSwahili,
                    onToggle = {
                        val next = !effectiveHide
                        localHideOverride = next
                        onToggleHideAmounts?.invoke(next)
                    },
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    tag = "service_orders_privacy_toggle_button"
                )
                OutlinedButton(
                    onClick = onOpenPaperManagement,
                    modifier = Modifier.testTag("service_orders_open_paper_button")
                ) {
                    Text(if (isSwahili) "Karatasi & Rimu" else "Paper & Reams")
                }
            }
        }
        Text(
            if (isSwahili) "Pokea oda za huduma, kadiria bei za wateja na fuatilia kazi hadi kukabidhiwa."
            else "Receive service requests, quote customers and track work through delivery.",
            style = MaterialTheme.typography.bodyMedium
        )
        if (services.isEmpty()) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (isSwahili) "Hakuna huduma kwenye orodha bado" else "No service catalogue items yet",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        if (isSwahili) "Ongeza huduma za uchapishaji, fotokopi, binding, lamination au steshenari kwenye Bidhaa ili kukadiria na kufuatilia oda."
                        else "Add printing, photocopying, binding, lamination, or custom stationery services in Items to quote and track orders.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedButton(
                        onClick = onOpenServiceCatalog,
                        modifier = Modifier.testTag("service_orders_open_catalog_button")
                    ) {
                        Text(if (isSwahili) "Fungua Orodha ya Huduma" else "Open Service Catalog")
                    }
                }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (isSwahili) "Oda mpya ya huduma" else "New service order", style = MaterialTheme.typography.titleMedium)
                ExposedDropdownMenuBox(expanded = serviceMenu, onExpandedChange = { serviceMenu = it }) {
                    OutlinedTextField(
                        value = selectedService?.name.orEmpty(),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(if (isSwahili) "Huduma kutoka orodha" else "Service catalogue item") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = serviceMenu) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable, true)
                    )
                    ExposedDropdownMenu(expanded = serviceMenu, onDismissRequest = { serviceMenu = false }) {
                        services.forEach { service ->
                            DropdownMenuItem(text = { Text(service.name) }, onClick = {
                                selectedService = service
                                unit = service.unit.ifBlank { "Job" }
                                serviceMenu = false
                            })
                        }
                    }
                }
                OutlinedTextField(
                    value = customer,
                    onValueChange = { customer = it.take(120) },
                    label = { Text(if (isSwahili) "Jina la mteja" else "Customer name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.take(40) },
                    label = { Text(if (isSwahili) "Simu (andika au chagua)" else "Phone (type or pick)") },
                    trailingIcon = {
                        ContactPhonePickerIconButton(
                            isSwahili = isSwahili,
                            tag = "service_order_phone_book_button",
                            onContactPicked = { picked ->
                                phone = picked.phone.take(40)
                                if (customer.isBlank() && picked.displayName.isNotBlank()) {
                                    customer = picked.displayName.take(120)
                                }
                            }
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("service_order_phone_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(quantity, { quantity = it.filter(Char::isDigit) }, label = { Text(if (isSwahili) "Idadi" else "Quantity") }, modifier = Modifier.weight(1f))
                    Box(modifier = Modifier.weight(1f)) {
                        ExposedDropdownMenuBox(expanded = unitMenu, onExpandedChange = { unitMenu = it }) {
                            OutlinedTextField(
                                value = unit,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text(if (isSwahili) "Kipimo" else "Unit") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = unitMenu) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable, true)
                                    .testTag("service_order_unit_dropdown")
                            )
                            ExposedDropdownMenu(expanded = unitMenu, onDismissRequest = { unitMenu = false }) {
                                unitOptions.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(option) },
                                        onClick = {
                                            unit = option
                                            unitMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                if (showPrintSpecifications) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(paperSize, { paperSize = it }, label = { Text("Size (A4/A3/custom)") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(paperType, { paperType = it }, label = { Text("Paper / material") }, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(sides, { sides = it }, label = { Text("Print sides") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(colour, { colour = it }, label = { Text("Colour mode") }, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(pages, { pages = it.filter(Char::isDigit) }, label = { Text("Pages") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(copies, { copies = it.filter(Char::isDigit) }, label = { Text("Copies") }, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(finishing, { finishing = it }, label = { Text("Finishing (binding, lamination, cutting...)") }, modifier = Modifier.fillMaxWidth())
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(dueDate, { dueDate = it }, label = { Text("Due date YYYY-MM-DD") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(eventDate, { eventDate = it }, label = { Text("Appointment / event date (optional)") }, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(designNotes, { designNotes = it }, label = { Text("Work details / specifications") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(instructions, { instructions = it }, label = { Text("Customer instructions") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        quote,
                        { quote = it },
                        label = { Text(if (isSwahili) "Bei iliyokadiriwa ($currency)" else "Quoted amount ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        deposit,
                        { deposit = it },
                        label = { Text(if (isSwahili) "Amana / Malipo ya awali ($currency)" else "Deposit ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                if (quotedAmountMinor > 0L && depositAmountMinor <= quotedAmountMinor) {
                    val remainingOrderMinor = (quotedAmountMinor - depositAmountMinor).coerceAtLeast(0L)
                    Text(
                        text = if (isSwahili) {
                            "Baki (deni la oda): ${MoneyFormatter.format(remainingOrderMinor, currency)}"
                        } else {
                            "Remaining balance: ${MoneyFormatter.format(remainingOrderMinor, currency)}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (remainingOrderMinor > 0L) LocalPosColors.current.warning else LocalPosColors.current.success,
                        modifier = Modifier.testTag("service_order_remaining_balance")
                    )
                }
                if (quote.isNotBlank() && quotedAmountMinor <= 0L) {
                    Text(
                        if (isSwahili) "Ingiza makadirio ya bei yanayozidi sifuri." else "Enter a quote greater than zero.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (depositAmountMinor > quotedAmountMinor) {
                    Text(
                        if (isSwahili) "Amana haiwezi kuzidi bei iliyokadiriwa." else "Deposit cannot be greater than the quote.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Button(
                    enabled = canSaveOrder,
                    onClick = {
                        val service = selectedService ?: return@Button
                        onCreateOrder(
                            service.id, service.name, service.category, customer.trim(), phone.trim(),
                            parsedQuantity ?: return@Button, unit, paperSize, paperType, sides, colour,
                            pages.toLongOrNull() ?: 0L, copies.toLongOrNull() ?: 1L, finishing.trim(),
                            dueDate.trim(), eventDate.trim(), designNotes.trim(), instructions.trim(),
                            quotedAmountMinor,
                            depositAmountMinor
                        )
                        customer = ""
                        phone = ""
                        quantity = "1"
                        unit = service.unit.ifBlank { "Job" }
                        paperSize = "A4"
                        paperType = "80gsm"
                        sides = "Single-sided"
                        colour = "Black & White"
                        pages = "1"
                        copies = "1"
                        finishing = ""
                        dueDate = ""
                        eventDate = ""
                        designNotes = ""
                        instructions = ""
                        quote = ""
                        deposit = "0"
                    },
                    modifier = Modifier.fillMaxWidth().testTag("service_order_save_button")
                ) { Text(if (isSwahili) "Hifadhi oda ya huduma nje ya mtandao" else "Save service order offline") }
            }
        }
        Text(
            if (isSwahili) "Foleni ya huduma (${visibleOrders.size} kati ya ${orders.size})"
            else "Service queue (${visibleOrders.size} of ${orders.size})",
            style = MaterialTheme.typography.titleLarge
        )
        OutlinedTextField(
            value = orderSearchQuery,
            onValueChange = { orderSearchQuery = it },
            label = { Text(if (isSwahili) "Tafuta oda, huduma, mteja au simu" else "Search order, service, customer or phone") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                ClearSearchIconButton(
                    query = orderSearchQuery,
                    isSw = isSwahili,
                    onClear = { orderSearchQuery = "" },
                    tag = "service_order_search_clear_button"
                )
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("service_order_search_input")
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            orderStatusOptions.forEach { (key, label) ->
                FilterChip(
                    selected = orderStatusFilter == key,
                    onClick = { orderStatusFilter = key },
                    label = { Text(label) },
                    modifier = Modifier.testTag("service_order_filter_$key")
                )
            }
        }
        if (orders.isEmpty()) {
            Text(if (isSwahili) "Hakuna oda za huduma bado." else "No service orders yet.")
        } else if (visibleOrders.isEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    if (isSwahili) "Hakuna oda zinazolingana na vichujio hivi." else "No service orders match these filters.",
                    style = MaterialTheme.typography.bodyMedium
                )
                TextButton(
                    onClick = {
                        orderSearchQuery = ""
                        orderStatusFilter = "ALL"
                    },
                    modifier = Modifier.testTag("service_order_clear_filters_button")
                ) { Text(if (isSwahili) "Futa utafutaji na vichujio" else "Clear search and filters") }
            }
        }
        visibleOrders.forEach { order ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    val printOrder = requiresPrintSpecifications(order.serviceCategory)
                    val (statusBg, statusFg) = when (order.status) {
                        "DELIVERED" -> posColors.successContainer to posColors.success
                        "READY" -> posColors.accentBlueContainer to posColors.accentBlue
                        "CANCELLED" -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
                        else -> posColors.warningContainer to posColors.warning
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${order.orderNumber} • ${order.serviceName}",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(color = statusBg, shape = RoundedCornerShape(999.dp)) {
                            Text(
                                text = serviceStatusLabel(order.status, printOrder),
                                color = statusFg,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        UniversalActionMenuButton(record = order.toOmniaRef(currency))
                    }
                    val dialablePhone = PhoneDialHelper.sanitizeForDialer(order.customerPhone)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${order.customerName} • ${order.customerPhone}", modifier = Modifier.weight(1f))
                        if (dialablePhone.isNotBlank()) {
                            IconButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", dialablePhone, null))
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("service_order_call_${order.id}")
                            ) {
                                Icon(
                                    Icons.Filled.Call,
                                    contentDescription = if (isSwahili) "Piga simu mteja" else "Call customer",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    Text(
                        if (printOrder) {
                            "${order.quantity} ${order.unit} • ${order.paperSize} • ${order.colourMode}"
                        } else {
                            "${order.quantity} ${order.unit} • ${order.serviceCategory}"
                        }
                    )
                    Text(
                        "${if (isSwahili) "Tarehe ya mwisho" else "Due"}: ${order.dueDateIso.ifBlank { if (isSwahili) "Haijawekwa" else "Not set" }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                    Text(
                        "${if (isSwahili) "Makadirio" else "Quote"}: ${displayMoney(order.quotedAmountMinor)} • " +
                            "${if (isSwahili) "Amana" else "Deposit"}: ${displayMoney(order.depositAmountMinor)} • " +
                            "${if (isSwahili) "Salio" else "Balance"}: ${displayMoney(order.balanceAmountMinor)}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    val next = when (order.status) {
                        "RECEIVED" -> "DESIGN"
                        "DESIGN" -> "APPROVED"
                        "APPROVED" -> "IN_PRODUCTION"
                        "IN_PRODUCTION" -> "READY"
                        "READY" -> "DELIVERED"
                        else -> null
                    }
                    val payableMinor = (order.balanceAmountMinor.takeIf { it > 0L } ?: order.quotedAmountMinor)
                        .coerceAtLeast(0L)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (next != null) Button(onClick = { onUpdateStatus(order, next, "") }) {
                            Text("${if (isSwahili) "Hamisha kwenda" else "Move to"} ${serviceStatusLabel(next, printOrder)}")
                        }
                        if (!order.status.equals("CANCELLED", ignoreCase = true) && payableMinor > 0L) {
                            OutlinedButton(
                                onClick = { onChargeInPos(order) },
                                modifier = Modifier.testTag("service_order_pos_${order.id}")
                            ) {
                                Text(if (isSwahili) "Lipa POS" else "Pay in POS")
                            }
                        }
                        if (printOrder && paperProducts.isNotEmpty() && !order.status.equals("CANCELLED", ignoreCase = true)) {
                            OutlinedButton(
                                onClick = { pendingPaperOrder = order },
                                modifier = Modifier.testTag("service_order_deduct_paper_${order.id}")
                            ) {
                                Text(if (isSwahili) "Punguza Karatasi" else "Deduct Paper")
                            }
                        }
                        if (order.status !in listOf("DELIVERED", "CANCELLED")) {
                            TextButton(onClick = { onUpdateStatus(order, "CANCELLED", "Cancelled by operator") }) {
                                Text(if (isSwahili) "Ghairi" else "Cancel")
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }

    pendingPaperOrder?.let { order ->
        ServiceOrderPaperDeductionDialog(
            order = order,
            paperProducts = paperProducts,
            onDismiss = { pendingPaperOrder = null },
            onConfirm = { productId, wastedSheets, confirmedSheets ->
                onRecordOrderPaper(order, productId, wastedSheets, confirmedSheets)
                pendingPaperOrder = null
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ServiceOrderPaperDeductionDialog(
    order: ServiceOrderEntity,
    paperProducts: List<PaperProductEntity>,
    onDismiss: () -> Unit,
    onConfirm: (productId: String, wastedSheets: Long, confirmedSheets: Long?) -> Unit
) {
    val activePaperProducts = remember(paperProducts) { paperProducts.filter { it.isActive }.ifEmpty { paperProducts } }
    var selectedPaper by remember(order.id, activePaperProducts) {
        mutableStateOf(suggestPaperProductForServiceOrder(order, activePaperProducts))
    }
    var paperDropdownExpanded by remember { mutableStateOf(false) }
    var wastedText by remember(order.id) { mutableStateOf("0") }
    var confirmedText by remember(order.id) { mutableStateOf("") }

    val parsedWasted = wastedText.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
    val parsedConfirmed = confirmedText.trim().takeIf { it.isNotEmpty() }?.toLongOrNull()
    val estimatedSheets = remember(order, parsedWasted) {
        estimateServiceOrderSheets(order, parsedWasted)
    }
    val isConfirmedValid = confirmedText.isBlank() || (parsedConfirmed != null && parsedConfirmed > 0L)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Deduct Paper • ${order.orderNumber}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "${order.serviceName} (${order.pageCount.coerceAtLeast(1L)} pg × ${order.copyCount.coerceAtLeast(1L)} copies • ${order.printSides})",
                    style = MaterialTheme.typography.bodySmall
                )
                ExposedDropdownMenuBox(
                    expanded = paperDropdownExpanded,
                    onExpandedChange = { paperDropdownExpanded = it }
                ) {
                    OutlinedTextField(
                        value = selectedPaper?.let { "${it.name} (${it.paperSize} ${it.gsmWeight}gsm)" }.orEmpty(),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Paper Stock Item") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = paperDropdownExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable, true).testTag("service_order_paper_product_dropdown")
                    )
                    ExposedDropdownMenu(
                        expanded = paperDropdownExpanded,
                        onDismissRequest = { paperDropdownExpanded = false }
                    ) {
                        activePaperProducts.forEach { product ->
                            DropdownMenuItem(
                                text = { Text("${product.name} (${product.paperSize} ${product.gsmWeight}gsm)") },
                                onClick = {
                                    selectedPaper = product
                                    paperDropdownExpanded = false
                                }
                            )
                        }
                    }
                }
                Text(
                    text = "Estimated physical sheets: $estimatedSheets",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.testTag("service_order_paper_estimate")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = wastedText,
                        onValueChange = { wastedText = it.filter(Char::isDigit) },
                        label = { Text("Spoiled / Waste") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f).testTag("service_order_paper_wasted_input")
                    )
                    OutlinedTextField(
                        value = confirmedText,
                        onValueChange = { confirmedText = it.filter(Char::isDigit) },
                        label = { Text("Override Total (Opt.)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f).testTag("service_order_paper_confirmed_input")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = selectedPaper != null && isConfirmedValid,
                onClick = {
                    val chosen = selectedPaper ?: return@Button
                    onConfirm(chosen.id, parsedWasted, parsedConfirmed)
                },
                modifier = Modifier.testTag("service_order_paper_confirm_button")
            ) {
                Text("Confirm Deduction")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

private fun requiresPrintSpecifications(category: String): Boolean {
    val normalizedCategory = category.lowercase()
    return listOf("print", "photocopy", "binding", "finishing", "photography", "ncr", "registers")
        .any { normalizedCategory.contains(it) }
}

private fun serviceStatusLabel(status: String, printRelated: Boolean): String = when (status) {
    "RECEIVED" -> "Received"
    "DESIGN" -> if (printRelated) "Design" else "Assessment"
    "APPROVED" -> "Approved"
    "IN_PRODUCTION" -> if (printRelated) "In production" else "In progress"
    "READY" -> if (printRelated) "Ready for collection" else "Ready"
    "DELIVERED" -> if (printRelated) "Delivered" else "Completed"
    "CANCELLED" -> "Cancelled"
    else -> status.replace('_', ' ')
}

internal fun isValidServiceOrderDraft(
    customerName: String,
    quantity: Long?,
    quoteMinor: Long,
    depositMinor: Long
): Boolean = customerName.isNotBlank() &&
    (quantity ?: 0L) > 0L &&
    quoteMinor > 0L &&
    depositMinor >= 0L &&
    depositMinor <= quoteMinor

internal fun filterServiceOrders(
    orders: List<ServiceOrderEntity>,
    query: String,
    statusFilter: String
): List<ServiceOrderEntity> {
    val normalizedQuery = query.trim()
    return orders.filter { order ->
        val status = order.status.uppercase()
        val matchesStatus = when (statusFilter.uppercase()) {
            "ACTIVE" -> status !in setOf("READY", "DELIVERED", "CANCELLED")
            "READY" -> status == "READY"
            "DELIVERED" -> status == "DELIVERED"
            "CANCELLED" -> status == "CANCELLED"
            else -> true
        }
        val matchesQuery = normalizedQuery.isBlank() || sequenceOf(
            order.orderNumber,
            order.serviceName,
            order.customerName,
            order.customerPhone
        ).any { it.contains(normalizedQuery, ignoreCase = true) }
        matchesStatus && matchesQuery
    }
}

internal fun suggestPaperProductForServiceOrder(
    order: ServiceOrderEntity,
    paperProducts: List<PaperProductEntity>
): PaperProductEntity? {
    val candidates = paperProducts.filter { it.isActive }.ifEmpty { paperProducts }
    if (candidates.isEmpty()) return null
    val sizeQuery = order.paperSize.trim()
    val typeQuery = order.paperType.trim().lowercase()
    return candidates.firstOrNull {
        it.paperSize.equals(sizeQuery, ignoreCase = true) &&
            typeQuery.isNotBlank() &&
            ("${it.paperType} ${it.gsmWeight}gsm ${it.name}".lowercase().contains(typeQuery))
    } ?: candidates.firstOrNull {
        it.paperSize.equals(sizeQuery, ignoreCase = true)
    } ?: candidates.first()
}

internal fun estimateServiceOrderSheets(
    order: ServiceOrderEntity,
    wastedSheets: Long = 0L
): Long = PaperCalculationEngine.calculatePhysicalSheets(
    originalPages = order.pageCount.coerceAtLeast(1L),
    copyCount = order.copyCount.coerceAtLeast(1L),
    printSides = PrintSides.fromRaw(order.printSides),
    pagesPerSheet = 1,
    wastedSheets = wastedSheets.coerceAtLeast(0L)
).actualSheetsConsumed


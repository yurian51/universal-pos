package space.altavox.ui.screens.paper

import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.UUID
import space.altavox.data.local.PaperProductEntity
import space.altavox.data.local.ServiceOrderEntity
import space.altavox.domain.finance.DashboardDisplayHelper
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.Product
import space.altavox.domain.paper.PaperConsumptionType
import space.altavox.domain.paper.PrintSides
import space.altavox.domain.paper.StationeryJobType
import space.altavox.domain.paper.StationeryQuoteInput
import space.altavox.domain.paper.StationeryStudioEngine
import space.altavox.domain.paper.UniqueStationeryServicePreset
import space.altavox.ui.PosUiState
import space.altavox.ui.components.PrivacyBalanceToggleButton
import space.altavox.ui.theme.LocalPosColors

@Composable
private fun CostBreakdownRow(
    label: String,
    amount: String,
    emphasized: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = if (emphasized) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
            fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.weight(1f)
        )
        Text(
            amount,
            style = if (emphasized) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
            fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Normal
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StationeryHubScreen(
    posState: PosUiState,
    serviceOrders: List<ServiceOrderEntity>,
    paperViewModel: PaperViewModel = hiltViewModel(),
    onSaveServicePreset: (Product) -> Unit,
    onCreateServiceOrder: (
        String, String, String, String, String, Long, String, String, String,
        String, String, Long, Long, String, String, String, String, String, Long, Long
    ) -> Unit,
    onAddKitToCart: (List<Pair<Product, Long>>) -> Unit,
    onSettleServiceOrderInPos: (ServiceOrderEntity) -> Unit = {},
    onNotify: (String) -> Unit,
    onNavigateRoute: (String) -> Unit,
    hideAmounts: Boolean = false,
    onToggleHideAmounts: ((Boolean) -> Unit)? = null
) {
    val businessId = posState.activeBusiness?.id.orEmpty()
    val branchId = posState.activeBranch?.id?.ifBlank { "main" } ?: "main"
    val currency = posState.activeBusiness?.currency?.ifBlank { "TZS" } ?: "TZS"
    val isSwahili = posState.language == "sw"
    val haptic = LocalHapticFeedback.current
    var localHideOverride by remember(hideAmounts) { mutableStateOf<Boolean?>(null) }
    val effectiveHide = localHideOverride ?: hideAmounts
    fun displayMoney(amountMinor: Long): String =
        DashboardDisplayHelper.maskIfHidden(MoneyFormatter.format(amountMinor, currency), effectiveHide)

    LaunchedEffect(businessId) {
        if (businessId.isNotBlank()) paperViewModel.bindBusiness(businessId)
    }

    val paperState by paperViewModel.uiState.collectAsStateWithLifecycle()
    val posColors = LocalPosColors.current
    var selectedTab by remember { mutableIntStateOf(0) }
    val activePaperProducts = remember(paperState.products) {
        paperState.products.filter { it.isActive }
    }
    var selectedPaperId by remember(activePaperProducts) {
        mutableStateOf(
            StationeryStudioEngine.selectDefaultPaperProduct(activePaperProducts, paperState.lots)?.id.orEmpty()
        )
    }
    val selectedPaperProduct = remember(activePaperProducts, selectedPaperId) {
        activePaperProducts.firstOrNull { it.id == selectedPaperId } ?: activePaperProducts.firstOrNull()
    }

    val tabTitles = if (isSwahili) {
        listOf("Kadiria Bei", "Binding & NCR", "Vifurushi", "Huduma Kipekee", "Studio")
    } else {
        listOf("Smart Quoter", "Binding & NCR", "Kits & Bundles", "Unique Services", "Studio Links")
    }

    val catalogServices = remember(posState.products) {
        posState.products.filter { it.isService && it.isActive }
    }
    fun resolveServiceProductId(fallbackSku: String, category: String): String {
        val exact = catalogServices.firstOrNull { it.sku.equals(fallbackSku, ignoreCase = true) }
        if (exact != null) return exact.id
        val byCat = catalogServices.firstOrNull { it.category.equals(category, ignoreCase = true) }
        return byCat?.id ?: catalogServices.firstOrNull()?.id ?: fallbackSku
    }

    fun dispatchServiceOrder(
        serviceProductId: String,
        serviceName: String,
        serviceCategory: String,
        customerName: String,
        customerPhone: String,
        quantity: Long,
        unit: String,
        paperSize: String,
        paperType: String,
        printSides: String,
        colourMode: String,
        pageCount: Long,
        copyCount: Long,
        finishing: String,
        designNotes: String,
        customerInstructions: String,
        quotedAmountMinor: Long
    ) {
        onCreateServiceOrder(
            resolveServiceProductId(serviceProductId, serviceCategory),
            serviceName,
            serviceCategory,
            customerName,
            customerPhone,
            quantity,
            unit,
            paperSize,
            paperType,
            printSides,
            colourMode,
            pageCount,
            copyCount,
            finishing,
            "",
            "",
            designNotes,
            customerInstructions,
            quotedAmountMinor,
            0L
        )
    }

    val openOrdersCount = remember(serviceOrders) {
        serviceOrders.count { it.status !in setOf("DELIVERED", "CANCELLED") }
    }
    val settleableOrders = remember(serviceOrders) {
        serviceOrders
            .filter {
                !it.status.equals("CANCELLED", ignoreCase = true) &&
                    !it.status.equals("DELIVERED", ignoreCase = true) &&
                    (it.balanceAmountMinor.takeIf { b -> b > 0L } ?: it.quotedAmountMinor) > 0L
            }
            .take(3)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, posColors.border)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text(
                            text = if (isSwahili) "Kituo cha Stationary & Secretarial" else "Stationery & Print Studio",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = if (isSwahili) {
                                "Makadirio ya faida halisi, vijitabu, namba za NCR, vifurushi & huduma za kipekee"
                            } else {
                                "Live margin quoting, booklet imposition, NCR serials, school kits & signature services"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = posColors.mutedText
                        )
                    }
                }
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
                        tag = "stationery_privacy_toggle_button"
                    )
                    OutlinedButton(
                        onClick = { onNavigateRoute("PAPER_MANAGEMENT") },
                        modifier = Modifier.testTag("stationery_header_paper_button")
                    ) {
                        Text("${paperState.metrics.totalRemainingSheets} sh")
                    }
                }
            }
        }

        paperState.feedbackMessage?.let { msg ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = if (paperState.isErrorFeedback) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(msg, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = paperViewModel::clearFeedback) {
                        Text(if (isSwahili) "Funga" else "Dismiss")
                    }
                }
            }
        }

        if (settleableOrders.isNotEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth().testTag("stationery_active_queue_card"),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, posColors.border)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isSwahili) "Foleni ya Kazi Tayari Kulipiwa ($openOrdersCount)" else "Active Job Queue ($openOrdersCount open)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(onClick = { onNavigateRoute("SERVICE_ORDERS") }) {
                            Text(if (isSwahili) "Zote" else "View All")
                        }
                    }
                    settleableOrders.forEach { order ->
                        val dueMinor = (order.balanceAmountMinor.takeIf { it > 0L } ?: order.quotedAmountMinor)
                            .coerceAtLeast(0L)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = "${order.orderNumber} • ${order.customerName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${order.serviceName} · ${displayMoney(dueMinor)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.mutedText
                                )
                            }
                            OutlinedButton(
                                onClick = { onSettleServiceOrderInPos(order) },
                                modifier = Modifier.testTag("stationery_settle_order_${order.id}")
                            ) {
                                Text(if (isSwahili) "Lipa POS" else "Settle in POS")
                            }
                        }
                    }
                }
            }
        }

        SecondaryScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 0.dp) {
            tabTitles.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = {
                        if (selectedTab != idx) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedTab = idx
                    },
                    text = { Text(title, maxLines = 1) },
                    modifier = Modifier.testTag("stationery_tab_$idx")
                )
            }
        }

        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(100)) },
            label = "stationery_hub_tab"
        ) { activeTab ->
        when (activeTab) {
            0 -> StationerySmartQuoterTab(
                posState = posState,
                paperState = paperState,
                paperViewModel = paperViewModel,
                activePaperProducts = activePaperProducts,
                selectedPaperProduct = selectedPaperProduct,
                onSelectPaperId = { selectedPaperId = it },
                currency = currency,
                isSwahili = isSwahili,
                onCreateServiceOrder = ::dispatchServiceOrder,
                onNotify = onNotify,
                onOpenPaperManagement = { onNavigateRoute("PAPER_MANAGEMENT") }
            )
            1 -> StationeryBindingAndNcrTab(
                posState = posState,
                paperState = paperState,
                paperViewModel = paperViewModel,
                selectedPaperProduct = selectedPaperProduct,
                currency = currency,
                isSwahili = isSwahili,
                onCreateServiceOrder = ::dispatchServiceOrder
            )
            2 -> StationeryKitsAndBundlesTab(
                posState = posState,
                currency = currency,
                isSwahili = isSwahili,
                onAddMatchedKitToCart = onAddKitToCart,
                onOpenInventory = { onNavigateRoute("INVENTORY") }
            )
            3 -> StationeryUniqueServicesTab(
                posState = posState,
                currency = currency,
                isSwahili = isSwahili,
                onAddPresetToCatalog = { preset: UniqueStationeryServicePreset, sellingPriceMinor: Long ->
                    if (businessId.isBlank()) return@StationeryUniqueServicesTab
                    val product = Product(
                        id = "",
                        businessId = businessId,
                        branchId = branchId,
                        itemType = "SERVICE",
                        name = if (isSwahili) preset.nameSw else preset.nameEn,
                        description = if (isSwahili) preset.descriptionSw else preset.descriptionEn,
                        sku = preset.skuCode,
                        category = preset.category,
                        unit = preset.unit,
                        sellingPriceMinor = sellingPriceMinor,
                        taxRateBps = 0L,
                        isActive = true
                    )
                    onSaveServicePreset(product)
                    onNotify(
                        if (isSwahili) {
                            "Imeongezwa kwenye huduma: ${preset.nameSw}"
                        } else {
                            "Added service to catalog: ${preset.nameEn}"
                        }
                    )
                },
                onNavigateRoute = onNavigateRoute
            )
            else -> StationeryConnectedStudiosTab(
                isSwahili = isSwahili,
                activeReamProductsCount = activePaperProducts.size,
                remainingSheets = paperState.metrics.totalRemainingSheets,
                openServiceOrdersCount = openOrdersCount,
                onNavigateRoute = onNavigateRoute
            )
        }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun StationerySmartQuoterTab(
    posState: PosUiState,
    paperState: PaperWorkspaceUiState,
    paperViewModel: PaperViewModel,
    activePaperProducts: List<PaperProductEntity>,
    selectedPaperProduct: PaperProductEntity?,
    onSelectPaperId: (String) -> Unit,
    currency: String,
    isSwahili: Boolean,
    onCreateServiceOrder: (
        String, String, String, String, String, Long, String, String, String,
        String, String, Long, Long, String, String, String, Long
    ) -> Unit,
    onNotify: (String) -> Unit,
    onOpenPaperManagement: () -> Unit
) {
    val context = LocalContext.current
    val posColors = LocalPosColors.current
    val businessId = posState.activeBusiness?.id.orEmpty()
    val branchId = posState.activeBranch?.id?.ifBlank { "main" } ?: "main"
    val actorUid = posState.userProfile?.userId.orEmpty()
    val actorName = posState.userProfile?.displayName?.ifBlank { "Operator" } ?: "Operator"
    val canOperatePaper = posState.hasPermission(PosPermission.PAPER_CONSUMPTION_RECORD)
    val canViewCosts = posState.hasPermission(PosPermission.PAPER_COST_VIEW)
    // Stable across retries/recomposition; rotate only after a successful quick-job stock deduction.
    var quickConsumptionKey by remember { mutableStateOf(UUID.randomUUID().toString()) }

    var jobType by remember { mutableStateOf(StationeryJobType.PHOTOCOPY) }
    var paperMenuExpanded by remember { mutableStateOf(false) }
    var pagesInput by remember { mutableStateOf("20") }
    var copiesInput by remember { mutableStateOf("10") }
    var printSides by remember { mutableStateOf(PrintSides.DOUBLE) }
    var wastedInput by remember { mutableStateOf("0") }
    var rateInput by remember { mutableStateOf("") }
    var finishingCostInput by remember { mutableStateOf("0") }
    var consumablesCostInput by remember { mutableStateOf("0") }
    var machineCostInput by remember { mutableStateOf("0") }
    var labourCostInput by remember { mutableStateOf("0") }
    var applyVolumeTier by remember { mutableStateOf(true) }
    var customerName by remember { mutableStateOf("") }

    val selectedLots = remember(paperState.lots, selectedPaperProduct?.id) {
        if (selectedPaperProduct == null) emptyList()
        else paperState.lots.filter { it.productId == selectedPaperProduct.id }
    }

    val quote = remember(
        jobType,
        pagesInput,
        copiesInput,
        printSides,
        wastedInput,
        rateInput,
        finishingCostInput,
        consumablesCostInput,
        machineCostInput,
        labourCostInput,
        applyVolumeTier,
        selectedLots,
        currency
    ) {
        StationeryStudioEngine.quoteStationeryJob(
            input = StationeryQuoteInput(
                jobType = jobType,
                originalPages = pagesInput.toLongOrNull()?.coerceAtLeast(1L) ?: 1L,
                copyCount = copiesInput.toLongOrNull()?.coerceAtLeast(1L) ?: 1L,
                printSides = printSides,
                pagesPerSheet = if (jobType == StationeryJobType.NCR_SERIAL_BOOK) 2 else 1,
                wastedSheets = wastedInput.toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
                finishingUnitCostMinor = MoneyFormatter.parseInputToMinor(finishingCostInput, currency),
                chargePerImpressionOrUnitMinor = MoneyFormatter.parseInputToMinor(rateInput, currency),
                consumablesCostPerBillableUnitMinor = MoneyFormatter.parseInputToMinor(consumablesCostInput, currency),
                machineCostPerBillableUnitMinor = MoneyFormatter.parseInputToMinor(machineCostInput, currency),
                labourCostPerJobMinor = MoneyFormatter.parseInputToMinor(labourCostInput, currency),
                applyVolumeDiscount = applyVolumeTier
            ),
            paperLots = selectedLots
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, posColors.border)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (isSwahili) {
                        "Kikokotoo cha Kazi & Faida Halisi (FIFO Lot Margin)"
                    } else {
                        "Smart Job Quoter & FIFO Lot Margin Estimator"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StationeryJobType.entries.forEach { type ->
                        FilterChip(
                            selected = jobType == type,
                            onClick = { jobType = type },
                            label = { Text(if (isSwahili) type.titleSw else type.titleEn) },
                            modifier = Modifier.testTag("stationery_jobtype_${type.name}")
                        )
                    }
                }

                if (jobType.isPrintConsuming) {
                    if (activePaperProducts.isEmpty()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (isSwahili) {
                                        "Bado hujaongeza rimu/karatasi kwenye Leja ya Karatasi."
                                    } else {
                                        "No paper SKUs in your Paper Ledger yet. Add a paper stock item to enable live FIFO cost & deduction."
                                    },
                                    style = MaterialTheme.typography.bodySmall
                                )
                                OutlinedButton(onClick = onOpenPaperManagement) {
                                    Text(if (isSwahili) "Fungua Leja ya Karatasi" else "Set Up Paper Stock")
                                }
                            }
                        }
                    } else {
                        ExposedDropdownMenuBox(
                            expanded = paperMenuExpanded,
                            onExpandedChange = { paperMenuExpanded = !paperMenuExpanded }
                        ) {
                            OutlinedTextField(
                                value = selectedPaperProduct?.let { "${it.name} (${it.paperSize} • ${it.gsmWeight}gsm)" }.orEmpty(),
                                onValueChange = {},
                                readOnly = true,
                                label = { Text(if (isSwahili) "Karatasi / Rimu ya Kutumia" else "Paper Stock / Ream") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(paperMenuExpanded) },
                                modifier = Modifier.fillMaxWidth().menuAnchor().testTag("stationery_quoter_paper_dropdown")
                            )
                            ExposedDropdownMenu(
                                expanded = paperMenuExpanded,
                                onDismissRequest = { paperMenuExpanded = false }
                            ) {
                                activePaperProducts.forEach { prod ->
                                    DropdownMenuItem(
                                        text = { Text("${prod.name} (${prod.paperSize} ${prod.gsmWeight}gsm)") },
                                        onClick = {
                                            onSelectPaperId(prod.id)
                                            paperMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = pagesInput,
                        onValueChange = { pagesInput = it.filter(Char::isDigit).take(5) },
                        label = {
                            Text(
                                when {
                                    jobType == StationeryJobType.NCR_SERIAL_BOOK -> if (isSwahili) "Seti/Kitabu" else "Sets/Book"
                                    else -> if (isSwahili) "Kurasa Asili" else "Original Pages"
                                }
                            )
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("stationery_quoter_pages_input")
                    )
                    OutlinedTextField(
                        value = copiesInput,
                        onValueChange = { copiesInput = it.filter(Char::isDigit).take(5) },
                        label = { Text(if (isSwahili) "Nakala / Idadi" else "Copies / Qty") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("stationery_quoter_copies_input")
                    )
                }

                if (jobType.isPrintConsuming && jobType != StationeryJobType.NCR_SERIAL_BOOK) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PrintSides.entries.forEach { side ->
                            FilterChip(
                                selected = printSides == side,
                                onClick = { printSides = side },
                                label = { Text(side.label) }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = rateInput,
                        onValueChange = { rateInput = it },
                        label = {
                            Text(if (isSwahili) "Bei / ${jobType.defaultUnit} ($currency)" else "Rate / ${jobType.defaultUnit} ($currency)")
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("stationery_quoter_rate_input")
                    )
                    OutlinedTextField(
                        value = finishingCostInput,
                        onValueChange = { finishingCostInput = it },
                        label = { Text(if (isSwahili) "Gharama ya Finishing ($currency)" else "Finishing Cost ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = consumablesCostInput,
                        onValueChange = { consumablesCostInput = it },
                        label = { Text(if (isSwahili) "Toner/Ink kwa unit ($currency)" else "Ink/Toner per unit ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("stationery_quoter_consumables_cost")
                    )
                    OutlinedTextField(
                        value = machineCostInput,
                        onValueChange = { machineCostInput = it },
                        label = { Text(if (isSwahili) "Mashine/Umeme kwa unit ($currency)" else "Machine/Electricity per unit ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("stationery_quoter_machine_cost")
                    )
                }

                OutlinedTextField(
                    value = labourCostInput,
                    onValueChange = { labourCostInput = it },
                    label = { Text(if (isSwahili) "Gharama ya kazi kwa job ($currency)" else "Labour cost per job ($currency)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("stationery_quoter_labour_cost")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = wastedInput,
                        onValueChange = { wastedInput = it.filter(Char::isDigit).take(4) },
                        label = { Text(if (isSwahili) "Zilizoharibika" else "Spoiled Sheets") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            if (isSwahili) "Punguzo la Wingi" else "Volume Tier",
                            style = MaterialTheme.typography.labelMedium
                        )
                        Switch(checked = applyVolumeTier, onCheckedChange = { applyVolumeTier = it })
                    }
                }
            }
        }

        // Quote Breakdown Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, posColors.border)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (isSwahili) "Muhtasari wa Makadirio" else "Quote & Profit Breakdown",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (isSwahili) "Karatasi zinazohitajika" else "Physical sheets required")
                    Text("${quote.totalPhysicalSheets} sh (${quote.availablePaperSheets} avail)", fontWeight = FontWeight.SemiBold)
                }
                if (quote.insufficientStockWarning) {
                    Text(
                        text = if (isSwahili) {
                            "Onyo: Karatasi zilizopo stoo (${quote.availablePaperSheets}) ni chache kuliko ${quote.totalPhysicalSheets}."
                        } else {
                            "Warning: Available stock (${quote.availablePaperSheets} sheets) is lower than required (${quote.totalPhysicalSheets})."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.danger
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (isSwahili) "Daraja la Wingi" else "Pricing tier")
                    Text(if (isSwahili) quote.discountTier.labelSw else quote.discountTier.labelEn)
                }
                if (quote.discountMinor > 0L) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(if (isSwahili) "Punguzo la wingi" else "Volume discount")
                        Text("-${MoneyFormatter.format(quote.discountMinor, currency)}", color = posColors.success)
                    }
                }
                HorizontalDivider(color = posColors.border)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        if (isSwahili) "Bei ya Mteja (Net Quote)" else "Customer Quote (Net)",
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        MoneyFormatter.format(quote.netQuotedMinor, currency),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (canViewCosts) {
                    CostBreakdownRow(
                        label = if (isSwahili) "Karatasi (FIFO)" else "Paper (FIFO)",
                        amount = MoneyFormatter.format(quote.estimatedPaperCostMinor, currency)
                    )
                    CostBreakdownRow(
                        label = if (isSwahili) "Finishing" else "Finishing",
                        amount = MoneyFormatter.format(quote.totalFinishingCostMinor, currency)
                    )
                    CostBreakdownRow(
                        label = if (isSwahili) "Toner/Ink & consumables" else "Ink/Toner & consumables",
                        amount = MoneyFormatter.format(quote.estimatedConsumablesCostMinor, currency)
                    )
                    CostBreakdownRow(
                        label = if (isSwahili) "Mashine & umeme" else "Machine & electricity",
                        amount = MoneyFormatter.format(quote.estimatedMachineCostMinor, currency)
                    )
                    CostBreakdownRow(
                        label = if (isSwahili) "Kazi (Labour)" else "Labour",
                        amount = MoneyFormatter.format(quote.estimatedLabourCostMinor, currency)
                    )
                    HorizontalDivider(color = posColors.border)
                    CostBreakdownRow(
                        label = if (isSwahili) "Jumla ya gharama za moja kwa moja" else "Total modeled direct costs",
                        amount = MoneyFormatter.format(quote.totalCostMinor, currency),
                        emphasized = true
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text(if (isSwahili) "Mchango unaokadiriwa" else "Estimated contribution")
                            Text(
                                if (isSwahili) "Baada ya gharama zilizoingizwa, kabla ya gharama zisizokadiriwa" else "After entered direct costs; excludes costs not modeled",
                                style = MaterialTheme.typography.labelSmall,
                                color = posColors.mutedText
                            )
                        }
                        Text(
                            "${MoneyFormatter.format(quote.estimatedProfitMinor, currency)} (${quote.marginPct}%)",
                            fontWeight = FontWeight.Bold,
                            color = if (quote.estimatedProfitMinor >= 0L) posColors.success else posColors.danger
                        )
                    }
                }

                OutlinedTextField(
                    value = customerName,
                    onValueChange = { customerName = it },
                    label = { Text(if (isSwahili) "Jina la Mteja (kwa Oda)" else "Customer Name (for Order)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("stationery_quoter_customer_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            onCreateServiceOrder(
                                "STN-QUOTE-${jobType.name}",
                                if (isSwahili) jobType.titleSw else jobType.titleEn,
                                jobType.category,
                                customerName,
                                "",
                                copiesInput.toLongOrNull()?.coerceAtLeast(1L) ?: 1L,
                                jobType.defaultUnit,
                                selectedPaperProduct?.paperSize ?: "A4",
                                selectedPaperProduct?.let { "${it.gsmWeight}gsm" } ?: "80gsm",
                                if (printSides == PrintSides.DOUBLE) "Double-sided" else "Single-sided",
                                if (jobType == StationeryJobType.COLOUR_PRINT) "Colour" else "Black & White",
                                pagesInput.toLongOrNull()?.coerceAtLeast(1L) ?: 1L,
                                copiesInput.toLongOrNull()?.coerceAtLeast(1L) ?: 1L,
                                quote.discountTier.labelEn,
                                "Quoted from Stationery Studio (${quote.totalPhysicalSheets} physical sheets)",
                                "",
                                quote.netQuotedMinor
                            )
                        },
                        enabled = customerName.isNotBlank() && quote.netQuotedMinor > 0L,
                        modifier = Modifier.weight(1f).testTag("stationery_quoter_save_order_button")
                    ) {
                        Text(if (isSwahili) "Hifadhi Oda" else "Save Job Order")
                    }

                    if (jobType.isPrintConsuming && selectedPaperProduct != null) {
                        OutlinedButton(
                            onClick = {
                                val cType = if (jobType == StationeryJobType.PHOTOCOPY) {
                                    PaperConsumptionType.CUSTOMER_PHOTOCOPY
                                } else {
                                    PaperConsumptionType.CUSTOMER_PRINTING
                                }
                                paperViewModel.recordConsumption(
                                    businessId = businessId,
                                    branchId = branchId,
                                    productId = selectedPaperProduct.id,
                                    consumptionType = cType,
                                    originalPages = pagesInput.toLongOrNull()?.coerceAtLeast(1L) ?: 1L,
                                    copyCount = copiesInput.toLongOrNull()?.coerceAtLeast(1L) ?: 1L,
                                    printSides = printSides,
                                    pagesPerSheet = if (jobType == StationeryJobType.NCR_SERIAL_BOOK) 2 else 1,
                                    wastedSheets = wastedInput.toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
                                    operatorConfirmedActualSheets = quote.totalPhysicalSheets,
                                    revenueMinor = quote.netQuotedMinor,
                                    allocationStrategy = null,
                                    specificLotId = "",
                                    customerName = customerName,
                                    notes = "${jobType.titleEn} quick job from Stationery Studio",
                                    actorUid = actorUid,
                                    actorName = actorName,
                                    jobNumberInput = "STNQ-${quickConsumptionKey.take(8).uppercase()}",
                                    idempotencyKey = "STN_QUICK_${quickConsumptionKey}",
                                    onSuccess = { quickConsumptionKey = UUID.randomUUID().toString() }
                                )
                            },
                            enabled = canOperatePaper && !paperState.isBusy && !quote.insufficientStockWarning && quote.totalPhysicalSheets > 0L,
                            modifier = Modifier.testTag("stationery_quoter_deduct_paper_button")
                        ) {
                            Text(if (isSwahili) "Kata Karatasi" else "Deduct Paper")
                        }
                    }
                }
                OutlinedButton(
                    onClick = {
                        val extraSpec = selectedPaperProduct?.let { "${it.paperSize} · ${it.gsmWeight}gsm" }.orEmpty()
                        val slipText = StationeryStudioEngine.formatCustomerQuoteSlip(
                            businessName = posState.activeBusiness?.name.orEmpty(),
                            customerName = customerName,
                            quote = quote,
                            currency = currency,
                            isSwahili = isSwahili,
                            extraSpecLine = extraSpec
                        )
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Stationery Quote")
                            putExtra(Intent.EXTRA_TEXT, slipText)
                        }
                        runCatching {
                            context.startActivity(
                                Intent.createChooser(
                                    sendIntent,
                                    if (isSwahili) "Shiriki Makadirio" else "Share Customer Quote"
                                )
                            )
                        }.onFailure {
                            onNotify(
                                if (isSwahili) "Hakuna programu ya kushiriki makadirio kwenye kifaa hiki." else "No share app available on this device."
                            )
                        }
                    },
                    enabled = quote.netQuotedMinor > 0L,
                    modifier = Modifier.fillMaxWidth().testTag("stationery_quoter_share_quote_button")
                ) {
                    Text(if (isSwahili) "Shiriki Makadirio (WhatsApp / SMS)" else "Share Customer Quote")
                }
            }
        }
    }
}

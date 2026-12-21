package space.altavox.ui.screens.v4p1

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.Loyalty
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.TableRestaurant
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import space.altavox.domain.model.Business
import space.altavox.domain.model.IndustryCapability
import space.altavox.domain.model.IndustryCapabilityResolver
import space.altavox.domain.model.Product
import space.altavox.domain.model.Sale
import space.altavox.domain.operations.AbcVelocityClass
import space.altavox.domain.operations.AbcVelocityEngine
import space.altavox.domain.operations.CasePricingConfig
import space.altavox.domain.operations.CaseUnitPricingEngine
import space.altavox.domain.operations.CutLengthEngine
import space.altavox.domain.operations.CutLengthRequest
import space.altavox.domain.operations.FloorTable
import space.altavox.domain.operations.FloorTableEngine
import space.altavox.domain.operations.KitchenTicketItem
import space.altavox.domain.operations.LoyaltyLedgerEngine
import space.altavox.domain.operations.PrepStation
import space.altavox.domain.operations.ProductVelocityInput
import space.altavox.domain.operations.TableStatus
import space.altavox.domain.operations.TmdaDispenseRecord
import space.altavox.domain.operations.TmdaRegisterExporter
import space.altavox.domain.procurement.InvoiceOcrToPoMapper
import space.altavox.domain.procurement.PoCatalogCandidate
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors
import java.math.BigDecimal

private enum class VerticalToolMode(val labelEn: String, val labelSw: String) {
    ABC("ABC Velocity", "Mwendokasi ABC"),
    OCR_PO("OCR → PO", "OCR → PO"),
    CUT_AND_CASE("Cut & Pack", "Vipande & Kreti"),
    TABLES("Tables / KDS", "Meza / Jiko"),
    TMDA("TMDA CSV", "TMDA CSV"),
    LOYALTY("Loyalty", "Pointi"),
    DSD_BILLING("DSD & Billing", "DSD & Tier"),
    APPOINTMENTS("Appointments", "Miadi"),
    MED_SYNC("Med Sync", "Dawa Sync"),
    SCALE_EAN13("Scale EAN-13", "Mizani EAN-13"),
    BINS_MATRIX("Bins & IMEI", "Ghala & IMEI"),
    BOM_DEBIT("BOM & Return", "BOM & Rejesho"),
    FRANCHISE_HR_KIOSK("HQ / HR / Kiosk", "HQ / HR / Kiosk")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VerticalOperationsV4Tab(
    business: Business?,
    products: List<Product>,
    sales: List<Sale>,
    isSw: Boolean,
    onNotify: (String) -> Unit
) {
    val activeCapabilities = remember(business) { IndustryCapabilityResolver.resolveForBusiness(business) }
    var selectedTool by remember { mutableStateOf(VerticalToolMode.ABC) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("vertical_operations_v4_tab"),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VerticalToolMode.entries.forEach { tool ->
                    FilterChip(
                        selected = selectedTool == tool,
                        onClick = { selectedTool = tool },
                        label = { Text(if (isSw) tool.labelSw else tool.labelEn, maxLines = 1) },
                        modifier = Modifier.testTag("vertical_tool_chip_${tool.name.lowercase()}")
                    )
                }
            }
        }

        item {
            when (selectedTool) {
                VerticalToolMode.ABC -> AbcVelocityToolCard(products = products, sales = sales, isSw = isSw)
                VerticalToolMode.OCR_PO -> InvoiceOcrToolCard(products = products, isSw = isSw)
                VerticalToolMode.CUT_AND_CASE -> CutAndCaseToolCard(
                    hasCutCap = IndustryCapability.CUT_LENGTH_UNITS in activeCapabilities,
                    hasBulkCap = IndustryCapability.BULK_PRICING in activeCapabilities,
                    isSw = isSw
                )
                VerticalToolMode.TABLES -> FloorTablesToolCard(
                    hasTableCap = IndustryCapability.TABLES_AND_KDS in activeCapabilities,
                    isSw = isSw,
                    onNotify = onNotify
                )
                VerticalToolMode.TMDA -> TmdaExportToolCard(
                    products = products,
                    sales = sales,
                    hasRxCap = IndustryCapability.PRESCRIPTION_WORKFLOW in activeCapabilities,
                    isSw = isSw,
                    onNotify = onNotify
                )
                VerticalToolMode.LOYALTY -> LoyaltyCalculatorCard(isSw = isSw)
                VerticalToolMode.DSD_BILLING -> DsdAndBillingToolCard(isSw = isSw)
                VerticalToolMode.APPOINTMENTS -> AppointmentsToolCard(isSw = isSw, onNotify = onNotify)
                VerticalToolMode.MED_SYNC -> MedSyncToolCard(isSw = isSw)
                VerticalToolMode.SCALE_EAN13 -> ScaleBarcodeToolCard(isSw = isSw)
                VerticalToolMode.BINS_MATRIX -> WarehouseAndCatalogToolCard(isSw = isSw)
                VerticalToolMode.BOM_DEBIT -> ManufacturingAndDebitNoteCard(isSw = isSw)
                VerticalToolMode.FRANCHISE_HR_KIOSK -> FranchisePayrollKioskCard(isSw = isSw)
            }
        }
    }
}

@Composable
private fun AbcVelocityToolCard(products: List<Product>, sales: List<Sale>, isSw: Boolean) {
    val posColors = LocalPosColors.current
    val velocityResults = remember(products, sales) {
        val revenueById = mutableMapOf<String, Long>()
        val unitsById = mutableMapOf<String, Int>()
        for (sale in sales) {
            if (sale.status == "CANCELLED" || sale.status == "REFUNDED") continue
            for (item in sale.items) {
                val productId = item["productId"]?.toString()?.takeIf { it.isNotBlank() } ?: continue
                val qty = (item["quantity"] as? Number)?.toInt() ?: (item["qty"] as? Number)?.toInt() ?: 0
                val lineMinor = (item["lineTotalMinor"] as? Number)?.toLong()
                    ?: (item["totalMinor"] as? Number)?.toLong()
                    ?: (((item["unitPriceMinor"] as? Number)?.toLong() ?: 0L) * qty.toLong())
                revenueById[productId] = (revenueById[productId] ?: 0L) + lineMinor.coerceAtLeast(0L)
                unitsById[productId] = (unitsById[productId] ?: 0) + qty.coerceAtLeast(0)
            }
        }
        val inputs = products.mapNotNull { p ->
            val rev = revenueById[p.id] ?: 0L
            val qty = unitsById[p.id] ?: 0
            if (rev == 0L && qty == 0) return@mapNotNull null
            ProductVelocityInput(
                productId = p.id,
                sku = p.sku.ifBlank { p.id.take(8) },
                name = p.name,
                periodRevenueMinor = rev,
                periodUnitsSold = qty,
                currentStockQty = p.stockQty.toInt(),
                periodDays = 30,
                leadTimeDays = 5
            )
        }
        AbcVelocityEngine.analyze(inputs)
    }

    OpsSectionCard(
        title = if (isSw) "Uchambuzi wa ABC & Mapendekezo ya Kuagiza" else "ABC Inventory Velocity & Reorder Drafts",
        subtitle = if (isSw) "Inakokotoa kutoka kwenye mauzo halisi ya biashara yako (siku 30)." else "Derived strictly from recorded business sales (30-day window).",
        icon = { Icon(Icons.Filled.Insights, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        testTag = "abc_velocity_tool_card"
    ) {
        if (velocityResults.isEmpty()) {
            Text(
                if (isSw) "Hakuna mauzo yenye bidhaa yaliyorekodiwa bado. Rekodi mauzo halisi kisha rudi hapa."
                else "No product-linked sales recorded yet. Complete real sales to generate Pareto A/B/C velocity and reorder drafts.",
                style = MaterialTheme.typography.bodyMedium,
                color = posColors.mutedText
            )
        } else {
            velocityResults.take(20).forEach { r ->
                val badgeColor = when (r.abcClass) {
                    AbcVelocityClass.A -> MaterialTheme.colorScheme.primary
                    AbcVelocityClass.B -> MaterialTheme.colorScheme.secondary
                    AbcVelocityClass.C -> MaterialTheme.colorScheme.outline
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("${r.name} (${r.sku})", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            if (r.needsReorder) "ROP ${r.reorderPointUnits} • Suggest order +${r.recommendedOrderQty}"
                            else "Share ${r.revenueSharePercent}% • ROP ${r.reorderPointUnits}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (r.needsReorder) MaterialTheme.colorScheme.error else posColors.mutedText,
                            fontFamily = JetBrainsMonoFamily
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = badgeColor.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f))
                    ) {
                        Text(
                            r.abcClass.name,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = badgeColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InvoiceOcrToolCard(products: List<Product>, isSw: Boolean) {
    val posColors = LocalPosColors.current
    var rawText by remember { mutableStateOf("") }
    val candidates = remember(products) {
        products.map { PoCatalogCandidate(it.id, it.sku, it.name, it.purchasePriceMinor) }
    }
    val draft = remember(rawText, candidates) {
        if (rawText.isBlank()) null else InvoiceOcrToPoMapper.mapToDraft(rawText, candidates)
    }

    OpsSectionCard(
        title = if (isSw) "OCR ya Ankara → Draft ya PO (UNQ-03)" else "Invoice OCR Text → PO Draft (UNQ-03)",
        subtitle = if (isSw) "Inahitaji ukaguzi wa mtu kabla ya kuhifadhi mzigo." else "Matches against your live SKU catalog; human review always required.",
        icon = { Icon(Icons.Filled.DocumentScanner, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        testTag = "ocr_po_tool_card"
    ) {
        OutlinedTextField(
            value = rawText,
            onValueChange = { rawText = it },
            label = { Text(if (isSw) "Bandika maandishi ya OCR ya ankara" else "Paste ML Kit OCR invoice text") },
            placeholder = { Text("Supplier Ltd\nINV-001\nA4 Paper 5 x 12500 62500\nTotal: 62500") },
            minLines = 4,
            maxLines = 8,
            modifier = Modifier.fillMaxWidth().testTag("ocr_po_raw_input")
        )
        draft?.let { d ->
            Text(
                "Supplier: ${d.supplierName.ifBlank { "—" }} • Inv: ${d.invoiceNumber.ifBlank { "—" }} • Date: ${d.invoiceDateIso.ifBlank { "—" }}",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = JetBrainsMonoFamily
            )
            Text(
                "Lines: ${d.lines.size} • Subtotal: ${d.computedSubtotalMinor} • Grand Total: ${d.parsedGrandTotalMinor ?: "—"} • Match: ${d.totalsMatch}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = if (d.totalsMatch) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                fontFamily = JetBrainsMonoFamily
            )
            d.reviewReasons.forEach { reason ->
                Text("• $reason", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CutAndCaseToolCard(hasCutCap: Boolean, hasBulkCap: Boolean, isSw: Boolean) {
    val posColors = LocalPosColors.current
    var stockMm by remember { mutableStateOf("6000") }
    var stockCost by remember { mutableStateOf("30000") }
    var cutMm by remember { mutableStateOf("1500") }
    var cutQty by remember { mutableStateOf("3") }
    var kerfMm by remember { mutableStateOf("3") }

    var caseUnits by remember { mutableStateOf("24") }
    var singlePrice by remember { mutableStateOf("1500") }
    var casePrice by remember { mutableStateOf("32000") }
    var buyQty by remember { mutableStateOf("50") }

    val cutResult = remember(stockMm, stockCost, cutMm, cutQty, kerfMm) {
        runCatching {
            CutLengthEngine.calculateCutAllocation(
                CutLengthRequest(
                    sourceStockLengthMm = stockMm.toLong(),
                    sourceCostMinor = stockCost.toLong(),
                    requestedCutLengthMm = cutMm.toLong(),
                    quantity = cutQty.toInt(),
                    bladeKerfMm = kerfMm.toLong()
                )
            )
        }.getOrNull()
    }
    val packResult = remember(caseUnits, singlePrice, casePrice, buyQty) {
        runCatching {
            CaseUnitPricingEngine.calculateOptimalMix(
                totalUnits = buyQty.toInt(),
                config = CasePricingConfig(caseUnits.toInt(), singlePrice.toLong(), casePrice.toLong())
            )
        }.getOrNull()
    }

    OpsSectionCard(
        title = if (isSw) "Vipande (UNQ-06) & Bei za Kreti (UNQ-05)" else "Cut-Length (UNQ-06) & Case Pricing (UNQ-05)",
        subtitle = if (hasCutCap || hasBulkCap) "Enabled for active business profile" else "Calculator preview (enable HARDWARE or WHOLESALE profile)",
        icon = { Icon(Icons.Filled.Straighten, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        testTag = "cut_and_case_tool_card"
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            NumField("Stock mm", stockMm, { stockMm = it }, Modifier.fillMaxWidth(0.47f))
            NumField("Cost (minor)", stockCost, { stockCost = it }, Modifier.fillMaxWidth(0.47f))
            NumField("Cut mm", cutMm, { cutMm = it }, Modifier.fillMaxWidth(0.30f))
            NumField("Qty", cutQty, { cutQty = it }, Modifier.fillMaxWidth(0.30f))
            NumField("Kerf mm", kerfMm, { kerfMm = it }, Modifier.fillMaxWidth(0.30f))
        }
        cutResult?.let {
            Text(
                "Pieces: ${it.piecesRequired} • Offcut: ${it.remainingOffcutMm}mm • Allocated Cost: ${it.allocatedCostMinor} • Offcut Value: ${it.offcutValueMinor}",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = JetBrainsMonoFamily,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Text(
            if (isSw) "Kikokotoo cha Kreti vs Kimoja" else "Case vs Single Unit Mixed Pricing",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = posColors.mutedText
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            NumField("Units/Case", caseUnits, { caseUnits = it }, Modifier.fillMaxWidth(0.47f))
            NumField("Total Qty", buyQty, { buyQty = it }, Modifier.fillMaxWidth(0.47f))
            NumField("Single Price", singlePrice, { singlePrice = it }, Modifier.fillMaxWidth(0.47f))
            NumField("Case Price", casePrice, { casePrice = it }, Modifier.fillMaxWidth(0.47f))
        }
        packResult?.let {
            Text(
                "${it.fullCases} case(s) + ${it.looseUnits} loose • Total: ${it.grandTotalMinor} • Savings: ${it.savingsVsSingleMinor}",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = JetBrainsMonoFamily,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun FloorTablesToolCard(hasTableCap: Boolean, isSw: Boolean, onNotify: (String) -> Unit) {
    var table by remember { mutableStateOf(FloorTable("t1", "Table 1", "Main Hall", 4)) }
    var stationStep by remember { mutableIntStateOf(0) }
    val sampleRouting = remember(stationStep) {
        FloorTableEngine.routeKitchenTickets(
            tableId = table.tableId,
            saleId = table.activeSaleId ?: "draft_order",
            items = listOf(
                KitchenTicketItem("i1", "Grilled Item", 1, PrepStation.GRILL),
                KitchenTicketItem("i2", "Beverage", 2, PrepStation.BAR)
            )
        )
    }

    OpsSectionCard(
        title = if (isSw) "Meza & Njia ya Jikoni (Local Preview)" else "Floor Tables & Station Routing (Local Preview)",
        subtitle = if (hasTableCap) "Local state preview — LAN/WebSocket KDS sync not yet provisioned" else "Enable RESTAURANT/HOSPITALITY profile for full floor workflow",
        icon = { Icon(Icons.Filled.TableRestaurant, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        testTag = "floor_tables_tool_card"
    ) {
        Text(
            "${table.label} (${table.zone}) — Status: ${table.status.name}",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            fontFamily = JetBrainsMonoFamily
        )
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                TableStatus.OCCUPIED,
                TableStatus.ORDER_SENT,
                TableStatus.BILL_REQUESTED,
                TableStatus.CLEANING,
                TableStatus.AVAILABLE
            ).forEach { target ->
                OutlinedButton(
                    onClick = {
                        FloorTableEngine.transition(table, target, if (target == TableStatus.OCCUPIED) "preview_order" else table.activeSaleId)
                            .onSuccess { table = it; stationStep++ }
                            .onFailure { onNotify(it.message ?: "Invalid transition") }
                    },
                    modifier = Modifier.testTag("table_transition_${target.name.lowercase()}")
                ) {
                    Text(target.name.replace('_', ' '))
                }
            }
        }
        Text(
            "Routed Stations: ${sampleRouting.joinToString { "${it.station.name} (${it.items.size})" }}",
            style = MaterialTheme.typography.bodySmall,
            fontFamily = JetBrainsMonoFamily
        )
    }
}

@Composable
private fun TmdaExportToolCard(
    products: List<Product>,
    sales: List<Sale>,
    hasRxCap: Boolean,
    isSw: Boolean,
    onNotify: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val rxRecords = remember(products, sales) {
        val byId = products.associateBy { it.id }
        sales.filter { it.prescriptionRef.isNotBlank() && it.status != "CANCELLED" }.flatMap { sale ->
            sale.items.mapNotNull { item ->
                val p = byId[item["productId"]?.toString().orEmpty()] ?: return@mapNotNull null
                if (!p.requiresPrescription) return@mapNotNull null
                TmdaDispenseRecord(
                    dateIso = sale.transactionTimeLabel.ifBlank { "—" },
                    prescriptionRef = sale.prescriptionRef,
                    productName = p.name,
                    batchNumber = p.batchNumber,
                    expiryDateIso = p.expiryDateIso,
                    quantityDispensed = (item["quantity"] as? Number)?.toInt() ?: 1,
                    patientName = sale.customerName.ifBlank { "Walk-in" },
                    prescriberName = sale.notes.take(60),
                    pharmacistUid = sale.cashierUid
                )
            }
        }
    }
    val csvPreview = remember(rxRecords) { TmdaRegisterExporter.exportCsv(rxRecords) }

    OpsSectionCard(
        title = if (isSw) "Rejesta ya Dawa za TMDA (CSV)" else "Pharmacy TMDA Controlled Register (CSV)",
        subtitle = if (hasRxCap) "Formula-injection-safe RFC-4180 CSV from real prescription sales" else "Enable PHARMACY profile to record controlled prescriptions",
        icon = { Icon(Icons.Filled.LocalHospital, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        testTag = "tmda_export_tool_card"
    ) {
        Text(
            "Controlled dispensing records found: ${rxRecords.size}",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium
        )
        Button(
            onClick = {
                clipboard.setText(AnnotatedString(csvPreview))
                onNotify(if (isSw) "CSV imenakiliwa (${rxRecords.size} rekodi)." else "TMDA CSV copied (${rxRecords.size} rows).")
            },
            modifier = Modifier.testTag("tmda_copy_csv_button")
        ) {
            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
            Text(if (isSw) "Nakili CSV" else "Copy CSV")
        }
    }
}

@Composable
private fun LoyaltyCalculatorCard(isSw: Boolean) {
    var spendInput by remember { mutableStateOf("25000") }
    var minorPerPoint by remember { mutableStateOf("1000") }
    val earned = remember(spendInput, minorPerPoint) {
        LoyaltyLedgerEngine.calculateEarnPoints(
            spendInput.toLongOrNull() ?: 0L,
            minorPerPoint.toLongOrNull() ?: 1_000L
        )
    }

    OpsSectionCard(
        title = if (isSw) "Kikokotoo cha Pointi za Uaminifu" else "Loyalty Points Integer Ledger Calculator",
        subtitle = if (isSw) "Hesabu za integer pekee; server ledger sync inasubiri awamu ya cloud." else "Integer-only earn formula; server-backed ledger sync pending cloud phase.",
        icon = { Icon(Icons.Filled.Loyalty, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        testTag = "loyalty_calculator_card"
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumField("Net Spend (minor)", spendInput, { spendInput = it }, Modifier.weight(1f))
            NumField("Spend per 1 pt", minorPerPoint, { minorPerPoint = it }, Modifier.weight(1f))
        }
        Text(
            if (isSw) "Pointi zinazopatikana: $earned" else "Points earned: $earned",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            fontFamily = JetBrainsMonoFamily,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun OpsSectionCard(
    title: String,
    subtitle: String,
    icon: @Composable () -> Unit,
    testTag: String,
    content: @Composable () -> Unit
) {
    val posColors = LocalPosColors.current
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth().testTag(testTag)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                icon()
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                }
            }
            content()
        }
    }
}

@Composable
private fun NumField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = { next -> if (next.all(Char::isDigit)) onValueChange(next) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier
    )
}

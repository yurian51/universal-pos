package space.altavox.ui.screens.paper

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import space.altavox.data.local.PaperLotEntity
import space.altavox.data.local.PaperProductEntity
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.paper.DEFAULT_SHEETS_PER_REAM
import space.altavox.domain.paper.PaperCalculationEngine
import space.altavox.domain.paper.PaperLotStatus
import space.altavox.domain.paper.PaperStockAccounting
import space.altavox.domain.paper.PaperStockPurpose
import space.altavox.ui.theme.LocalPosColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PaperInventoryAndLotsTab(
    uiState: PaperWorkspaceUiState,
    currency: String,
    canPurchase: Boolean,
    canViewCosts: Boolean,
    onOpenNewProductDialog: () -> Unit,
    onOpenPurchaseDialog: (PaperProductEntity?) -> Unit,
    onOpenLotDetails: (PaperLotEntity) -> Unit
) {
    val posColors = LocalPosColors.current
    var search by remember { mutableStateOf("") }
    var lotFilter by remember { mutableStateOf("ACTIVE") }
    var purposeFilter by remember { mutableStateOf<PaperStockPurpose?>(null) }
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy HH:mm", Locale.US) }

    val filteredProducts = remember(uiState.products, search) {
        val q = search.trim()
        uiState.products.filter {
            q.isBlank() ||
                it.name.contains(q, ignoreCase = true) ||
                it.paperSize.contains(q, ignoreCase = true) ||
                it.sku.contains(q, ignoreCase = true)
        }
    }

    val filteredLots = remember(uiState.lots, lotFilter, purposeFilter, search) {
        val q = search.trim()
        uiState.lots.filter { lot ->
            val matchesStatus = when (lotFilter) {
                "ACTIVE" -> lot.remainingSheets > 0L && lot.status in setOf(PaperLotStatus.AVAILABLE.name, PaperLotStatus.IN_USE.name)
                "EXHAUSTED" -> lot.status == PaperLotStatus.EXHAUSTED.name || lot.remainingSheets == 0L
                else -> true
            }
            val matchesPurpose = purposeFilter == null || PaperStockPurpose.fromRaw(lot.stockPurpose) == purposeFilter
            val matchesQuery = q.isBlank() ||
                lot.lotNumber.contains(q, ignoreCase = true) ||
                lot.supplierName.contains(q, ignoreCase = true)
            matchesStatus && matchesPurpose && matchesQuery
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (canPurchase) {
                Button(
                    onClick = { onOpenPurchaseDialog(uiState.products.firstOrNull()) },
                    enabled = uiState.products.isNotEmpty(),
                    modifier = Modifier.weight(1f).testTag("paper_record_purchase_button")
                ) {
                    Text("+ Purchase Reams")
                }
                OutlinedButton(
                    onClick = onOpenNewProductDialog,
                    modifier = Modifier.weight(1f).testTag("paper_add_product_button")
                ) {
                    Text("+ Paper Product")
                }
            }
        }

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            label = { Text("Search paper product, size, SKU or lot #") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("paper_inventory_search_input")
        )

        Text("Paper Products (${filteredProducts.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        if (filteredProducts.isEmpty()) {
            Text("No paper products match your search.", color = posColors.mutedText, style = MaterialTheme.typography.bodySmall)
        } else {
            filteredProducts.forEach { product ->
                val pLots = uiState.lots.filter { it.productId == product.id }
                val remaining = pLots.sumOf { it.remainingSheets }
                val purchased = pLots.sumOf { it.purchasedSheets }
                val exhaustedCount = pLots.count { it.status == PaperLotStatus.EXHAUSTED.name || it.remainingSheets == 0L }
                val isLow = remaining <= product.reorderThresholdSheets

                Card(
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, if (isLow) posColors.warning else posColors.border),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth().testTag("paper_product_card_${product.id}")
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(product.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "${product.paperSize} • ${product.gsmWeight}gsm • ${product.paperType} • ${product.sheetsPerReam} sheets/ream",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = posColors.mutedText
                                )
                            }
                            Surface(
                                color = if (remaining <= 0L) posColors.dangerContainer else if (isLow) posColors.warningContainer else posColors.successContainer,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    if (remaining <= 0L) "Out of Stock" else if (isLow) "Low Stock" else "In Stock",
                                    color = if (remaining <= 0L) posColors.danger else if (isLow) posColors.warning else posColors.success,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        val exactQty = PaperStockAccounting.quantity(remaining.coerceAtLeast(0L), product.sheetsPerReam)
                        Text(
                            "Remaining: ${exactQty.label} • Purchased: $purchased sheets",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${pLots.size} lot(s) ($exhaustedCount exhausted)",
                                style = MaterialTheme.typography.labelMedium,
                                color = posColors.mutedText
                            )
                            if (canPurchase) {
                                OutlinedButton(
                                    onClick = { onOpenPurchaseDialog(product) },
                                    modifier = Modifier.testTag("paper_product_buy_${product.id}")
                                ) {
                                    Text("Restock")
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(4.dp))
        Text("Ream / Paper Lots (${filteredLots.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("ACTIVE" to "Active Lots", "EXHAUSTED" to "Exhausted Reams History", "ALL" to "All Lots").forEach { (key, label) ->
                FilterChip(
                    selected = lotFilter == key,
                    onClick = { lotFilter = key },
                    label = { Text(label) },
                    modifier = Modifier.testTag("paper_lot_filter_$key")
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = purposeFilter == null,
                onClick = { purposeFilter = null },
                label = { Text("All Purposes") },
                modifier = Modifier.testTag("paper_purpose_filter_ALL")
            )
            PaperStockPurpose.entries.forEach { purpose ->
                FilterChip(
                    selected = purposeFilter == purpose,
                    onClick = { purposeFilter = purpose },
                    label = { Text(purpose.label) },
                    modifier = Modifier.testTag("paper_purpose_filter_${purpose.name}")
                )
            }
        }

        if (filteredLots.isEmpty()) {
            Text("No paper lots in this filter.", color = posColors.mutedText, style = MaterialTheme.typography.bodySmall)
        } else {
            val productMap = uiState.products.associateBy { it.id }
            filteredLots.forEach { lot ->
                val productObj = productMap[lot.productId]
                val productName = productObj?.name ?: "Paper"
                val lotSheetsPerReam = productObj?.sheetsPerReam ?: DEFAULT_SHEETS_PER_REAM
                val lotQty = PaperStockAccounting.quantity(lot.remainingSheets.coerceAtLeast(0L), lotSheetsPerReam)
                val lotPurpose = PaperStockPurpose.fromRaw(lot.stockPurpose)
                val utilPct = PaperCalculationEngine.percentageInt(lot.purchasedSheets - lot.remainingSheets, lot.purchasedSheets)
                val unitCost = PaperCalculationEngine.informationalUnitCostMinor(lot.totalCostMinor, lot.purchasedSheets)
                val statusColor = when (PaperLotStatus.fromRaw(lot.status)) {
                    PaperLotStatus.AVAILABLE -> posColors.success
                    PaperLotStatus.IN_USE -> posColors.accentBlue
                    PaperLotStatus.EXHAUSTED -> posColors.danger
                    PaperLotStatus.ARCHIVED -> posColors.mutedText
                }
                val (purposeBg, purposeFg) = when (lotPurpose) {
                    PaperStockPurpose.BUSINESS_OPERATION -> posColors.accentBlueContainer to posColors.accentBlue
                    PaperStockPurpose.SALE_STOCK -> posColors.successContainer to posColors.success
                    PaperStockPurpose.MIXED -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                    PaperStockPurpose.LEGACY_UNCLASSIFIED -> posColors.warningContainer to posColors.warning
                }

                Card(
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, posColors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenLotDetails(lot) }
                        .testTag("paper_lot_card_${lot.id}")
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text("${lot.lotNumber} • $productName", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    "Supplier: ${lot.supplierName} • ${dateFmt.format(Date(lot.purchaseDateEpochMs))}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = posColors.mutedText
                                )
                            }
                            Text(lot.status, color = statusColor, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Surface(color = purposeBg, shape = RoundedCornerShape(8.dp)) {
                                Text(
                                    lotPurpose.label,
                                    color = purposeFg,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            Text(
                                lotQty.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = posColors.mutedText
                            )
                        }

                        LinearProgressIndicator(
                            progress = { if (lot.purchasedSheets > 0L) (lot.remainingSheets.toFloat() / lot.purchasedSheets.toFloat()).coerceIn(0f, 1f) else 0f },
                            modifier = Modifier.fillMaxWidth().height(6.dp)
                        )

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                "${lot.remainingSheets} / ${lot.purchasedSheets} sheets left ($utilPct% used)",
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (canViewCosts) {
                                Text(
                                    "Cost ${MoneyFormatter.format(lot.totalCostMinor, currency)} (~${MoneyFormatter.format(unitCost, currency)}/sh)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = posColors.mutedText
                                )
                            }
                        }

                        lot.exhaustedEpochMs?.let { exhaustedAt ->
                            Text(
                                "Exhausted on ${dateFmt.format(Date(exhaustedAt))} • Consumed: ${lot.consumedSheets} • Wasted: ${lot.wastedSheets}",
                                style = MaterialTheme.typography.labelSmall,
                                color = posColors.danger
                            )
                        }
                    }
                }
            }
        }
    }
}

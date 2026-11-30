package space.altavox.ui.screens.engines

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import space.altavox.ui.components.PosPageHeader
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.Product
import space.altavox.ui.EngineUiState
import space.altavox.ui.EngineViewModelDelegate
import space.altavox.ui.PosUiState
import space.altavox.ui.PosViewModel
import space.altavox.ui.theme.LocalPosColors

@Composable
fun OperationsHubScreen(
    posState: PosUiState,
    engineState: EngineUiState,
    viewModel: PosViewModel,
    engineDelegate: EngineViewModelDelegate
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showCreateBom by remember { mutableStateOf(false) }
    val currency = posState.activeBusiness?.currency ?: "TZS"
    val posColors = LocalPosColors.current

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PosPageHeader(
            title = if (posState.language == "sw") "Uendeshaji na Ugavi" else "Operations & Supply",
            subtitle = if (posState.language == "sw") "Ujazaji upya, uhamishaji wa stoo na uzalishaji" else "Replenishment, stock rebalancing and production"
        )
        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text(if (posState.language == "sw") "Jaza stoo" else "Restock") }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text(if (posState.language == "sw") "Hamisha" else "Transfers") }
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text(if (posState.language == "sw") "Uzalishaji" else "Production") }
            )
        }

        when (selectedTab) {
            0 -> ReplenishmentPlannerPanel(
                posState = posState,
                onCreateDraft = { recommendation ->
                    val supplier = posState.suppliers.firstOrNull { it.id == recommendation.recommendedSupplierId }
                        ?: posState.suppliers.firstOrNull()
                    val product = posState.products.firstOrNull { it.id == recommendation.productId }
                    if (supplier != null && product != null) {
                        viewModel.createPurchaseOrder(
                            supplier = supplier,
                            product = product,
                            qty = recommendation.suggestedOrderQty,
                            unitCostMinor = recommendation.estimatedUnitCostMinor,
                            paidMinor = 0L,
                            invoiceNumber = "AUTO-${recommendation.sku.take(6)}",
                            receiveImmediately = false
                        )
                    }
                }
            )
            1 -> {
                if (engineState.transferSuggestions.isEmpty()) {
                    Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Text(
                            "No cross-branch surplus/deficit rebalancing transfers suggested right now.",
                            modifier = Modifier.padding(20.dp),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(engineState.transferSuggestions, key = { "${it.fromProductId}_${it.toProductId}" }) { tr ->
                            Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("${tr.productName} (${tr.sku})", fontWeight = FontWeight.Bold)
                                    Text("Transfer ${tr.suggestedTransferQty} units: ${tr.fromBranchName} (${tr.fromAvailableQty}) -> ${tr.toBranchName} (${tr.toCurrentQty})", style = MaterialTheme.typography.bodySmall)
                                    val srcProd = posState.products.firstOrNull { it.id == tr.fromProductId }
                                    if (srcProd != null && posState.hasPermission(PosPermission.MANAGE_INVENTORY)) {
                                        OutlinedButton(onClick = {
                                            viewModel.transferStock(srcProd, tr.toBranchId, tr.suggestedTransferQty, "Autonomous rebalancing")
                                        }) { Text("Execute Branch Transfer") }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            else -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Manufacturing BOMs & Production", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (posState.hasPermission(PosPermission.MANAGE_PRODUCTION) && posState.products.size >= 2) {
                        Button(onClick = { showCreateBom = true }, modifier = Modifier.testTag("create_bom_button")) { Text("+ BOM") }
                    }
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(engineState.boms, key = { it.id }) { bom ->
                        Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(bom.finishedProductName, fontWeight = FontWeight.Bold)
                                    Text("Yield: ${bom.outputQtyPerBatch} units/batch • Est Unit Cost ${MoneyFormatter.format(bom.unitProductionCostMinor, currency)}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                }
                                if (posState.hasPermission(PosPermission.MANAGE_PRODUCTION)) {
                                    Button(onClick = { engineDelegate.runProductionOrder(bom, 1L) }) { Text("Produce 1 Batch") }
                                }
                            }
                        }
                    }
                    if (engineState.productionOrders.isNotEmpty()) {
                        item { Text("Recent Production Orders", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold) }
                        items(engineState.productionOrders, key = { it.id }) { ord ->
                            Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                                Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${ord.orderNumber} • ${ord.finishedProductName}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                    Text("+${ord.producedQty} (${ord.status})", style = MaterialTheme.typography.labelSmall, color = posColors.success)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateBom && posState.products.size >= 2) {
        var finishedProduct by remember { mutableStateOf<Product>(posState.products.first()) }
        var componentProduct by remember { mutableStateOf<Product>(posState.products.last()) }
        var compQtyStr by remember { mutableStateOf("2") }
        var batchYieldStr by remember { mutableStateOf("10") }
        var notes by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showCreateBom = false },
            title = { Text("Define Bill of Materials (BOM)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Finished Good: ${finishedProduct.name}", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        posState.products.take(3).forEach { p ->
                            FilterChip(selected = finishedProduct.id == p.id, onClick = { finishedProduct = p }, label = { Text(p.name.take(12)) })
                        }
                    }
                    Text("Raw Component: ${componentProduct.name}", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        posState.products.filter { it.id != finishedProduct.id }.take(3).forEach { p ->
                            FilterChip(selected = componentProduct.id == p.id, onClick = { componentProduct = p }, label = { Text(p.name.take(12)) })
                        }
                    }
                    OutlinedTextField(value = compQtyStr, onValueChange = { compQtyStr = it }, label = { Text("Component Qty / Batch") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                    OutlinedTextField(value = batchYieldStr, onValueChange = { batchYieldStr = it }, label = { Text("Output Yield Units / Batch") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Recipe / Production Notes") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    engineDelegate.saveBom(
                        finishedProduct = finishedProduct,
                        componentProduct = componentProduct,
                        componentQty = (compQtyStr.toLongOrNull() ?: 1L).coerceAtLeast(1L),
                        outputQtyPerBatch = (batchYieldStr.toLongOrNull() ?: 1L).coerceAtLeast(1L),
                        notes = notes
                    )
                    showCreateBom = false
                }) { Text("Save BOM") }
            },
            dismissButton = { TextButton(onClick = { showCreateBom = false }) { Text("Cancel") } }
        )
    }
}

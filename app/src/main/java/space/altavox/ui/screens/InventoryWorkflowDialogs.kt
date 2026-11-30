package space.altavox.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import space.altavox.domain.model.InventoryStocktakeLine
import space.altavox.domain.model.Product
import space.altavox.domain.model.Warehouse
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InventoryStocktakeDialog(
    products: List<Product>,
    warehouses: List<Warehouse>,
    branchId: String,
    isSwahili: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (scheduledDateIso: String, warehouseId: String, reason: String, lines: List<InventoryStocktakeLine>) -> Unit
) {
    val branchWarehouses = remember(warehouses, branchId) { warehouses.filter { it.branchId == branchId } }
    val defaultWarehouseId = remember(branchWarehouses) {
        (branchWarehouses.firstOrNull { it.isDefault } ?: branchWarehouses.firstOrNull())?.id.orEmpty()
    }
    var scheduledDate by remember { mutableStateOf(LocalDate.now().toString()) }
    var selectedWarehouseId by remember(branchWarehouses) { mutableStateOf("ALL") }
    var reason by remember { mutableStateOf("") }
    val counts = remember(products) {
        mutableStateMapOf<String, String>().apply { products.take(200).forEach { put(it.id, it.stockQty.toString()) } }
    }
    val scopedProducts = remember(products, selectedWarehouseId, defaultWarehouseId) {
        products.filter {
            selectedWarehouseId == "ALL" || it.warehouseId == selectedWarehouseId ||
                (it.warehouseId.isBlank() && selectedWarehouseId == defaultWarehouseId)
        }.take(200)
    }
    val parsedDate = runCatching { LocalDate.parse(scheduledDate.trim()) }.getOrNull()
    val completeCounts = scopedProducts.all { counts[it.id]?.toLongOrNull() != null }
    val lines = scopedProducts.mapNotNull { product ->
        counts[product.id]?.toLongOrNull()?.let { InventoryStocktakeLine(product.id, product.name, product.stockQty, it) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isSwahili) "Panga hesabu ya stoo" else "Schedule a stocktake") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    if (isSwahili) "Hesabu itahifadhiwa kwanza kwa ukaguzi; salio halitabadilika hadi idhini itolewe."
                    else "The count is saved for review first; stock stays unchanged until it is approved.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = scheduledDate,
                    onValueChange = { scheduledDate = it.take(10) },
                    label = { Text(if (isSwahili) "Tarehe ya hesabu (YYYY-MM-DD)" else "Stocktake date (YYYY-MM-DD)") },
                    supportingText = { Text(if (isSwahili) "Idhini itawezekana kuanzia tarehe hii." else "Approval is available on or after this date.") },
                    isError = parsedDate == null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("stocktake_date_input")
                )
                if (branchWarehouses.isNotEmpty()) {
                    Text(if (isSwahili) "Ghala" else "Warehouse", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = selectedWarehouseId == "ALL",
                            onClick = { selectedWarehouseId = "ALL" },
                            label = { Text(if (isSwahili) "Maghala yote" else "All warehouses") }
                        )
                        branchWarehouses.forEach { warehouse ->
                            FilterChip(
                                selected = selectedWarehouseId == warehouse.id,
                                onClick = { selectedWarehouseId = warehouse.id },
                                label = { Text(warehouse.name) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it.take(240) },
                    label = { Text(if (isSwahili) "Sababu ya hesabu" else "Stocktake reason") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("stocktake_reason_input")
                )
                HorizontalDivider()
                Text(
                    if (isSwahili) "Ingiza hesabu halisi (${scopedProducts.size} bidhaa)" else "Enter counted quantities (${scopedProducts.size} products)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                scopedProducts.forEach { product ->
                    val current = counts[product.id]?.toLongOrNull()
                    val difference = current?.minus(product.stockQty)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(product.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                            Text(
                                text = if (isSwahili) "Rekodi: ${product.stockQty} • Tofauti: ${difference?.let { if (it > 0) "+$it" else it.toString() } ?: "—"}"
                                else "Book: ${product.stockQty} • Variance: ${difference?.let { if (it > 0) "+$it" else it.toString() } ?: "—"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedTextField(
                            value = counts[product.id].orEmpty(),
                            onValueChange = { counts[product.id] = it.filter(Char::isDigit) },
                            label = { Text(if (isSwahili) "Hesabu" else "Count") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.width(112.dp).testTag("stocktake_count_${product.id}")
                        )
                    }
                }
                if (products.size > 200) {
                    Text(
                        if (isSwahili) "Hesabu inaruhusu bidhaa 200 kwa kila kikao; tumia kichujio cha ghala au fanya hesabu nyingine." else "A stocktake supports up to 200 items. Filter by warehouse or create another session.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = parsedDate != null && reason.trim().length >= 2 && lines.isNotEmpty() && completeCounts,
                onClick = {
                    onSubmit(scheduledDate.trim(), selectedWarehouseId.takeIf { it != "ALL" }.orEmpty(), reason.trim(), lines)
                },
                modifier = Modifier.testTag("submit_stocktake_button")
            ) { Text(if (isSwahili) "Wasilisha kwa idhini" else "Submit for approval") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (isSwahili) "Ghairi" else "Cancel") } }
    )
}

@Composable
fun WarehouseManagementDialog(
    warehouses: List<Warehouse>,
    branchId: String,
    isSwahili: Boolean,
    onDismiss: () -> Unit,
    onSave: (warehouseId: String?, name: String, location: String, makeDefault: Boolean) -> Unit
) {
    val branchWarehouses = remember(warehouses, branchId) { warehouses.filter { it.branchId == branchId } }
    var editing by remember { mutableStateOf<Warehouse?>(null) }
    var name by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var makeDefault by remember { mutableStateOf(branchWarehouses.none { it.isDefault }) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isSwahili) "Maghala ya tawi" else "Branch warehouses") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (branchWarehouses.isEmpty()) {
                    Text(if (isSwahili) "Bado hakuna ghala. Ongeza ghala la kwanza." else "No warehouse exists yet. Add the first one.", style = MaterialTheme.typography.bodySmall)
                } else {
                    branchWarehouses.forEach { warehouse ->
                        Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(warehouse.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        listOfNotNull(warehouse.location.takeIf { it.isNotBlank() }, if (warehouse.isDefault) if (isSwahili) "Chaguomsingi" else "Default" else null).joinToString(" • ").ifBlank { "—" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        editing = warehouse
                                        name = warehouse.name
                                        location = warehouse.location
                                        makeDefault = warehouse.isDefault
                                    },
                                    modifier = Modifier.testTag("edit_warehouse_${warehouse.id}")
                                ) { Icon(Icons.Filled.Edit, contentDescription = if (isSwahili) "Hariri ${warehouse.name}" else "Edit ${warehouse.name}") }
                            }
                        }
                    }
                }
                HorizontalDivider()
                Text(if (editing == null) if (isSwahili) "Ongeza ghala" else "Add warehouse" else if (isSwahili) "Hariri ghala" else "Edit warehouse", style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(100) },
                    label = { Text(if (isSwahili) "Jina la ghala" else "Warehouse name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("warehouse_name_input")
                )
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it.take(200) },
                    label = { Text(if (isSwahili) "Mahali / maelezo" else "Location / details") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("warehouse_location_input")
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = makeDefault, onCheckedChange = { makeDefault = it })
                    Text(if (isSwahili) "Ghala chaguomsingi la tawi" else "Default warehouse for this branch", style = MaterialTheme.typography.bodySmall)
                }
                if (editing != null) {
                    TextButton(onClick = { editing = null; name = ""; location = ""; makeDefault = branchWarehouses.none { it.isDefault } }) {
                        Text(if (isSwahili) "Ghairi uhariri" else "Stop editing")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.trim().length >= 2,
                onClick = { onSave(editing?.id, name.trim(), location.trim(), makeDefault) },
                modifier = Modifier.testTag("save_warehouse_button")
            ) { Text(if (editing == null) if (isSwahili) "Hifadhi ghala" else "Save warehouse" else if (isSwahili) "Sasisha ghala" else "Update warehouse") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (isSwahili) "Funga" else "Close") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WarehouseTransferDialog(
    product: Product,
    warehouses: List<Warehouse>,
    isSwahili: Boolean,
    onDismiss: () -> Unit,
    onTransfer: (targetWarehouseId: String, quantity: Long, reason: String) -> Unit
) {
    val branchWarehouses = remember(warehouses, product.branchId) { warehouses.filter { it.branchId == product.branchId } }
    val sourceWarehouseId = remember(branchWarehouses, product.warehouseId) {
        product.warehouseId.ifBlank { branchWarehouses.firstOrNull { it.isDefault }?.id.orEmpty() }
    }
    val sourceWarehouseExists = branchWarehouses.any { it.id == sourceWarehouseId }
    val destinations = remember(branchWarehouses, sourceWarehouseId, sourceWarehouseExists) {
        if (sourceWarehouseExists) branchWarehouses.filter { it.id != sourceWarehouseId } else emptyList()
    }
    var targetWarehouseId by remember(destinations) { mutableStateOf(destinations.firstOrNull()?.id.orEmpty()) }
    var quantity by remember { mutableStateOf("1") }
    var reason by remember { mutableStateOf("") }
    val sourceName = branchWarehouses.firstOrNull { it.id == sourceWarehouseId }?.name
        ?: if (product.warehouseId.isBlank()) (if (isSwahili) "Bila ghala" else "Unassigned") else product.warehouseId
    val parsedQuantity = quantity.toLongOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isSwahili) "Hamisha stoku ya ${product.name}" else "Transfer ${product.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("$sourceName • ${product.stockQty} ${product.unit}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (destinations.isEmpty()) {
                    val message = if (!sourceWarehouseExists) {
                        if (isSwahili) "Chagua ghala la chanzo kwenye bidhaa kwanza." else "Assign this product to a source warehouse first."
                    } else {
                        if (isSwahili) "Ongeza ghala jingine katika tawi hili kwanza." else "Create another warehouse in this branch first."
                    }
                    Text(message, color = MaterialTheme.colorScheme.error)
                } else {
                    Text(if (isSwahili) "Ghala la kupokea" else "Destination warehouse", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        destinations.forEach { warehouse ->
                            FilterChip(
                                selected = targetWarehouseId == warehouse.id,
                                onClick = { targetWarehouseId = warehouse.id },
                                label = { Text(warehouse.name) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = quantity,
                        onValueChange = { quantity = it.filter(Char::isDigit) },
                        label = { Text(if (isSwahili) "Idadi ya kuhamisha" else "Quantity to transfer") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("warehouse_transfer_quantity")
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it.take(240) },
                        label = { Text(if (isSwahili) "Sababu ya uhamisho" else "Transfer reason") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("warehouse_transfer_reason")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = targetWarehouseId.isNotBlank() && parsedQuantity != null && parsedQuantity in 1..product.stockQty && reason.trim().length >= 2,
                onClick = { onTransfer(targetWarehouseId, parsedQuantity ?: 0L, reason.trim()) },
                modifier = Modifier.testTag("confirm_warehouse_transfer")
            ) { Text(if (isSwahili) "Hamisha" else "Transfer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (isSwahili) "Ghairi" else "Cancel") } }
    )
}

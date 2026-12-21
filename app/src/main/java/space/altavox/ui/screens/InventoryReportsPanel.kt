package space.altavox.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import space.altavox.domain.finance.DashboardDisplayHelper
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.inventory.InventoryIntelligenceEngine
import space.altavox.domain.model.Branch
import space.altavox.domain.model.InventoryStocktake
import space.altavox.domain.model.Product
import space.altavox.domain.model.PurchaseOrder
import space.altavox.domain.model.RefundRecord
import space.altavox.domain.model.Sale
import space.altavox.domain.model.StockMovement
import space.altavox.domain.model.Warehouse
import space.altavox.ui.components.PosStatusBadge
import space.altavox.ui.theme.LocalPosColors
import java.time.LocalDate

@Composable
fun InventoryValuationPanel(
    products: List<Product>,
    warehouses: List<Warehouse>,
    branches: List<Branch>,
    currency: String,
    isSwahili: Boolean,
    hideAmounts: Boolean = false,
    sales: List<Sale> = emptyList(),
    refunds: List<RefundRecord> = emptyList(),
    purchases: List<PurchaseOrder> = emptyList(),
    stockMovements: List<StockMovement> = emptyList()
) {
    val posColors = LocalPosColors.current
    fun displayMoney(amountMinor: Long): String =
        DashboardDisplayHelper.maskIfHidden(MoneyFormatter.format(amountMinor, currency), hideAmounts)
    val activeProducts = remember(products) { products.filter { it.isActive && !it.isService && it.stockQty > 0L } }
    val invIntel = remember(products, sales, refunds, purchases, stockMovements) {
        InventoryIntelligenceEngine.analyze(
            products = products,
            sales = sales,
            refunds = refunds,
            purchases = purchases,
            stockMovements = stockMovements
        )
    }
    val defaultWarehouseNameByBranch = remember(warehouses) {
        warehouses.groupBy { it.branchId }.mapValues { (_, rows) ->
            (rows.firstOrNull { it.isDefault } ?: rows.firstOrNull())?.name
        }
    }
    val warehouseNames = remember(warehouses) { warehouses.associate { it.id to it.name } }
    val branchNames = remember(branches) { branches.associate { it.id to it.name } }
    val valueOf: (Product) -> Long = { product ->
        runCatching { Math.multiplyExact(product.stockQty.coerceAtLeast(0L), product.purchasePriceMinor.coerceAtLeast(0L)) }
            .getOrDefault(Long.MAX_VALUE)
    }
    val totalValue = remember(activeProducts) {
        activeProducts.fold(0L) { total, product ->
            val value = valueOf(product)
            if (Long.MAX_VALUE - total < value) Long.MAX_VALUE else total + value
        }
    }
    val totalUnits = remember(activeProducts) {
        activeProducts.fold(0L) { total, product ->
            val qty = product.stockQty.coerceAtLeast(0L)
            if (Long.MAX_VALUE - total < qty) Long.MAX_VALUE else total + qty
        }
    }
    val missingCostCount = remember(activeProducts) { activeProducts.count { it.purchasePriceMinor <= 0L } }
    val byWarehouse = remember(activeProducts, warehouses, branches, isSwahili) {
        activeProducts.groupBy { product ->
            val warehouseName = warehouseNames[product.warehouseId]
                ?: if (product.warehouseId.isBlank()) defaultWarehouseNameByBranch[product.branchId] ?: (if (isSwahili) "Haijapangiwa" else "Unassigned")
                else if (isSwahili) "Ghala lisilojulikana" else "Unknown warehouse"
            val branchName = branchNames[product.branchId]
            if (branchName.isNullOrBlank()) warehouseName else "$branchName • $warehouseName"
        }.mapValues { (_, rows) ->
            rows.fold(0L) { sum, product ->
                val value = valueOf(product)
                if (Long.MAX_VALUE - sum < value) Long.MAX_VALUE else sum + value
            }
        }.toList().sortedByDescending { it.second }
    }
    val byCategory = remember(activeProducts) {
        activeProducts.groupBy { it.category.ifBlank { if (isSwahili) "Bila kundi" else "Uncategorized" } }
            .mapValues { (_, rows) ->
                rows.fold(0L) { sum, product ->
                    val value = valueOf(product)
                    if (Long.MAX_VALUE - sum < value) Long.MAX_VALUE else sum + value
                }
            }.toList().sortedByDescending { it.second }
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        ) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(if (isSwahili) "Thamani ya stoku" else "Inventory value", style = MaterialTheme.typography.labelLarge)
                Text(displayMoney(totalValue), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    if (isSwahili) "Bidhaa ${activeProducts.size} • Vipande $totalUnits • Gharama ya kununua" else "${activeProducts.size} SKUs • $totalUnits units • At purchase cost",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                if (missingCostCount > 0) {
                    Text(
                        if (isSwahili) "Bidhaa $missingCostCount hazina gharama ya kununua; thamani yake imehesabiwa kama 0." else "$missingCostCount stocked items have no purchase cost; their value is shown as 0.",
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.warning
                    )
                }
            }
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item(key = "inventory_intelligence_summary") {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth().testTag("inventory_intelligence_card")
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            if (isSwahili) "Akili ya Stoo (Dead / Overstock / Expiry)" else "Inventory Intelligence",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = posColors.warningContainer,
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(Modifier.padding(8.dp)) {
                                    Text(
                                        if (isSwahili) "Dead Stock (90d+)" else "Dead Stock (90d+)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = posColors.warning
                                    )
                                    Text(
                                        "${invIntel.deadStockSkus.size} SKUs • ${displayMoney(invIntel.deadStockCapitalLockedMinor)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(Modifier.padding(8.dp)) {
                                    Text(
                                        if (isSwahili) "Overstock (>90d)" else "Overstock (>90d)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = posColors.mutedText
                                    )
                                    Text(
                                        "${invIntel.overstockSkus.size} SKUs • ${displayMoney(invIntel.overstockCapitalMinor)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        if (invIntel.expiringSoonCount > 0 || invIntel.expiredCount > 0) {
                            Text(
                                if (isSwahili) "Muda wa matumizi: ${invIntel.expiringSoonCount} zinakaribia, ${invIntel.expiredCount} zimeisha"
                                else "Expiry watch: ${invIntel.expiringSoonCount} expiring <=30d, ${invIntel.expiredCount} expired",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (invIntel.expiredCount > 0) posColors.danger else posColors.warning
                            )
                        }
                    }
                }
            }
            if (invIntel.supplierCostVariances.isNotEmpty()) {
                item(key = "supplier_cost_variance_title") {
                    Text(
                        if (isSwahili) "Tofauti ya Bei za Wasambazaji" else "Supplier PO Cost Variance",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                items(invIntel.supplierCostVariances.take(5), key = { "var-${it.productId}" }) { item ->
                    ValueBreakdownRow(
                        label = "${item.productName} • Best: ${item.bestSupplierName} (${displayMoney(item.bestUnitCostMinor)})",
                        value = "+${String.format(java.util.Locale.US, "%.0f", item.variancePct)}%"
                    )
                }
            }
            if (invIntel.adjustmentDiscrepancies.isNotEmpty()) {
                item(key = "adjustment_discrepancy_title") {
                    Text(
                        if (isSwahili) "Upungufu wa Marekebisho ya Stoo" else "Stock Adjustment Discrepancies",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                items(invIntel.adjustmentDiscrepancies.take(5), key = { "disc-${it.productId}" }) { item ->
                    ValueBreakdownRow(
                        label = "${item.productName} (${item.adjustmentCount}x, ${item.netDiscrepancyUnits} units)",
                        value = displayMoney(item.estimatedCostImpactMinor)
                    )
                }
            }
            item(key = "valuation_by_warehouse_title") {
                Text(if (isSwahili) "Thamani kwa ghala" else "Value by warehouse", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
            if (byWarehouse.isEmpty()) {
                item(key = "valuation_empty") {
                    Text(if (isSwahili) "Hakuna stoku yenye gharama ya kununua." else "No stocked products with purchase cost to value.", color = posColors.mutedText, style = MaterialTheme.typography.bodySmall)
                }
            }
            items(byWarehouse, key = { "warehouse-${it.first}" }) { (warehouse, value) ->
                ValueBreakdownRow(label = warehouse, value = displayMoney(value))
            }
            item(key = "valuation_by_category_title") {
                Text(
                    if (isSwahili) "Thamani kwa kundi" else "Value by category",
                    modifier = Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
            items(byCategory, key = { "category-${it.first}" }) { (category, value) ->
                ValueBreakdownRow(label = category, value = displayMoney(value))
            }
        }
    }
}

@Composable
private fun ValueBreakdownRow(label: String, value: String) {
    Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            Text(value, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun InventoryStocktakeQueue(
    stocktakes: List<InventoryStocktake>,
    warehouses: List<Warehouse>,
    isSwahili: Boolean,
    canManage: Boolean,
    onSchedule: () -> Unit,
    onApprove: (String) -> Unit
) {
    val warehouseNames = remember(warehouses) { warehouses.associate { it.id to it.name } }
    val today = LocalDate.now()
    val ordered = remember(stocktakes) {
        stocktakes.sortedWith(compareBy<InventoryStocktake> { it.status == "APPROVED" }.thenByDescending { it.scheduledDateIso })
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (isSwahili) "Hesabu zilizopangwa na zilizosubiri" else "Scheduled and pending counts", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(if (isSwahili) "Mabadiliko ya stoku hutokea baada ya idhini." else "Stock changes only after approval.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (canManage) {
                OutlinedButton(onClick = onSchedule, modifier = Modifier.testTag("stocktake_schedule_button")) {
                    Text(if (isSwahili) "Panga" else "Schedule")
                }
            }
        }
        if (ordered.isEmpty()) {
            Card {
                Text(
                    if (isSwahili) "Hakuna hesabu zilizopangwa. Anzisha stocktake mpya ili kurekodi idadi halisi na kuiwasilisha kwa idhini."
                    else "No stocktakes yet. Start a count to record physical quantities and submit the variance for approval.",
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        } else {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ordered, key = { it.id }) { session ->
                    val varianceLines = session.lines.count { it.expectedQty != it.countedQty }
                    val netVariance = session.lines.sumOf { it.countedQty - it.expectedQty }
                    val warehouseName = warehouseNames[session.warehouseId]
                        ?: if (session.warehouseId.isBlank()) if (isSwahili) "Maghala yote" else "All warehouses" else session.warehouseId
                    val due = runCatching { !LocalDate.parse(session.scheduledDateIso).isAfter(today) }.getOrDefault(false)
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(session.scheduledDateIso, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text("$warehouseName • ${session.lines.size} ${if (isSwahili) "bidhaa" else "items"}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                PosStatusBadge(
                                    label = if (session.status == "APPROVED") if (isSwahili) "IMEIDHINISHWA" else "APPROVED" else if (due) if (isSwahili) "INASUBIRI IDHINI" else "PENDING" else if (isSwahili) "IMEPANGWA" else "SCHEDULED",
                                    foreground = if (session.status == "APPROVED") LocalPosColors.current.success else LocalPosColors.current.warning,
                                    container = if (session.status == "APPROVED") LocalPosColors.current.successContainer else LocalPosColors.current.warningContainer
                                )
                            }
                            Text(session.reason, style = MaterialTheme.typography.bodySmall)
                            Text(
                                if (isSwahili) "Tofauti: bidhaa $varianceLines • Jumla ya mabadiliko ${if (netVariance > 0) "+$netVariance" else netVariance} • Imeandaliwa na ${session.createdByName.ifBlank { "—" }}"
                                else "Variance: $varianceLines items • Net change ${if (netVariance > 0) "+$netVariance" else netVariance} • Submitted by ${session.createdByName.ifBlank { "—" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            session.lines.filter { it.expectedQty != it.countedQty }.take(4).forEach { line ->
                                Text(
                                    "${line.productName}: ${line.expectedQty} → ${line.countedQty}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (line.countedQty < line.expectedQty) LocalPosColors.current.danger else LocalPosColors.current.success
                                )
                            }
                            if (session.status == "APPROVED") {
                                Text(
                                    (if (isSwahili) "Imeidhinishwa na " else "Approved by ") + session.approvedByName.ifBlank { "—" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LocalPosColors.current.success
                                )
                            } else if (canManage && due) {
                                Button(
                                    onClick = { onApprove(session.id) },
                                    modifier = Modifier.fillMaxWidth().testTag("approve_stocktake_${session.id}")
                                ) { Text(if (isSwahili) "Idhinisha na sahihisha stoku" else "Approve and reconcile stock") }
                            }
                        }
                    }
                }
            }
        }
    }
}

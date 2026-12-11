package space.altavox.ui.screens.paper

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.paper.DEFAULT_SHEETS_PER_REAM
import space.altavox.domain.paper.OfficeUsageCategory
import space.altavox.domain.paper.PaperLotStatus
import space.altavox.domain.paper.PaperStockAccounting
import space.altavox.domain.paper.PaperStockPurpose
import space.altavox.ui.theme.LocalPosColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PaperOfficeUsageTab(
    uiState: PaperWorkspaceUiState,
    businessId: String,
    branchId: String,
    actorUid: String,
    actorName: String,
    currency: String,
    canCreateOfficeUsage: Boolean,
    canApproveOfficeUsage: Boolean,
    canViewCosts: Boolean,
    viewModel: PaperViewModel
) {
    val posColors = LocalPosColors.current
    val activeProducts = remember(uiState.products) { uiState.products.filter { it.isActive } }
    var selectedProduct by remember(activeProducts) { mutableStateOf(activeProducts.firstOrNull()) }
    var productExpanded by remember { mutableStateOf(false) }

    var selectedLotId by remember(selectedProduct?.id) { mutableStateOf("") }
    var lotExpanded by remember { mutableStateOf(false) }

    var category by remember { mutableStateOf(OfficeUsageCategory.INTERNAL_OFFICE_PRINTING) }
    var categoryExpanded by remember { mutableStateOf(false) }

    var sheetsText by remember { mutableStateOf("25") }
    var department by remember { mutableStateOf("Administration") }
    var reason by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("ALL") }
    val dateFmt = remember { SimpleDateFormat("dd MMM HH:mm", Locale.US) }

    val openLotsForProduct = remember(uiState.lots, selectedProduct?.id) {
        val pid = selectedProduct?.id ?: return@remember emptyList()
        uiState.lots.filter {
            it.productId == pid &&
                it.remainingSheets > 0L &&
                it.status in setOf(PaperLotStatus.AVAILABLE.name, PaperLotStatus.IN_USE.name)
        }
    }
    val selectedLot = remember(openLotsForProduct, selectedLotId) {
        openLotsForProduct.firstOrNull { it.id == selectedLotId }
    }
    val totalAvailableSheets = remember(openLotsForProduct) {
        openLotsForProduct.sumOf { it.remainingSheets }
    }
    val sheetsPerReam = selectedProduct?.sheetsPerReam ?: DEFAULT_SHEETS_PER_REAM
    val availabilityDisplay = remember(totalAvailableSheets, sheetsPerReam) {
        PaperStockAccounting.quantity(totalAvailableSheets.coerceAtLeast(0L), sheetsPerReam.coerceAtLeast(1))
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Internal Office Paper Consumption", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Surface(color = posColors.accentBlueContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
            Text(
                "Zero Revenue Guarantee: Internal office usage reduces physical sheet inventory and posts an internal paper expense, never inflating photocopy or printing customer revenue.",
                color = posColors.accentBlue,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(10.dp)
            )
        }

        if (!canCreateOfficeUsage) {
            Surface(color = posColors.warningContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                Text("Your role does not allow recording office paper usage.", color = posColors.warning, modifier = Modifier.padding(12.dp))
            }
        } else if (activeProducts.isEmpty()) {
            Text("No paper products available yet.", color = posColors.mutedText)
        } else {
            Card(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, posColors.border), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExposedDropdownMenuBox(expanded = productExpanded, onExpandedChange = { productExpanded = it }) {
                        OutlinedTextField(
                            value = selectedProduct?.name.orEmpty(),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Paper Product") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = productExpanded) },
                            modifier = Modifier.fillMaxWidth().menuAnchor().testTag("office_paper_product_dropdown")
                        )
                        ExposedDropdownMenu(expanded = productExpanded, onDismissRequest = { productExpanded = false }) {
                            activeProducts.forEach { prod ->
                                DropdownMenuItem(
                                    text = { Text("${prod.name} (${prod.paperSize} ${prod.gsmWeight}gsm)") },
                                    onClick = {
                                        selectedProduct = prod
                                        selectedLotId = ""
                                        productExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    Surface(
                        color = if (totalAvailableSheets > 0L) MaterialTheme.colorScheme.surfaceVariant else posColors.warningContainer,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth().testTag("office_paper_stock_summary")
                    ) {
                        Text(
                            text = if (totalAvailableSheets > 0L) {
                                "Available stock: ${availabilityDisplay.label} across ${openLotsForProduct.size} open lot(s)"
                            } else {
                                "No open paper lots remaining for ${selectedProduct?.name ?: "selected product"}."
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (totalAvailableSheets > 0L) posColors.mutedText else posColors.warning,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }

                    if (openLotsForProduct.isNotEmpty()) {
                        val lotDisplay = selectedLot?.let {
                            "${it.lotNumber} (${it.remainingSheets} sh • ${PaperStockPurpose.fromRaw(it.stockPurpose).label})"
                        } ?: "Auto (Workspace Allocation Policy)"
                        ExposedDropdownMenuBox(expanded = lotExpanded, onExpandedChange = { lotExpanded = it }) {
                            OutlinedTextField(
                                value = lotDisplay,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Source Lot") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = lotExpanded) },
                                modifier = Modifier.fillMaxWidth().menuAnchor().testTag("office_paper_lot_dropdown")
                            )
                            ExposedDropdownMenu(expanded = lotExpanded, onDismissRequest = { lotExpanded = false }) {
                                DropdownMenuItem(
                                    text = { Text("Auto (Workspace Allocation Policy)") },
                                    onClick = {
                                        selectedLotId = ""
                                        lotExpanded = false
                                    }
                                )
                                openLotsForProduct.forEach { lot ->
                                    val purpose = PaperStockPurpose.fromRaw(lot.stockPurpose)
                                    DropdownMenuItem(
                                        text = { Text("${lot.lotNumber} • ${lot.remainingSheets} sheets • ${purpose.label}") },
                                        onClick = {
                                            selectedLotId = lot.id
                                            lotExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        if (selectedLot != null && PaperStockPurpose.fromRaw(selectedLot.stockPurpose) == PaperStockPurpose.SALE_STOCK) {
                            Surface(
                                color = posColors.warningContainer,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth().testTag("office_paper_sale_stock_warning")
                            ) {
                                Text(
                                    "Warning: Lot ${selectedLot.lotNumber} is marked For Sale. Consider selecting an Internal Business Use lot instead.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = posColors.warning,
                                    modifier = Modifier.padding(9.dp)
                                )
                            }
                        }
                    }

                    ExposedDropdownMenuBox(expanded = categoryExpanded, onExpandedChange = { categoryExpanded = it }) {
                        OutlinedTextField(
                            value = category.label,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Usage Category") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                            modifier = Modifier.fillMaxWidth().menuAnchor().testTag("office_paper_category_dropdown")
                        )
                        ExposedDropdownMenu(expanded = categoryExpanded, onDismissRequest = { categoryExpanded = false }) {
                            OfficeUsageCategory.entries.forEach { cat ->
                                DropdownMenuItem(
                                    text = { Text(cat.label) },
                                    onClick = {
                                        category = cat
                                        categoryExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = sheetsText,
                            onValueChange = { sheetsText = it.filter(Char::isDigit) },
                            label = { Text("Sheets Used") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f).testTag("office_paper_sheets_input")
                        )
                        OutlinedTextField(
                            value = department,
                            onValueChange = { department = it },
                            label = { Text("Department") },
                            modifier = Modifier.weight(1f).testTag("office_paper_department_input")
                        )
                    }

                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Reason (Required)") },
                        modifier = Modifier.fillMaxWidth().testTag("office_paper_reason_input")
                    )

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Notes (Optional)") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    val parsedSheets = sheetsText.toLongOrNull() ?: 0L
                    val lotLimit = selectedLot?.remainingSheets ?: totalAvailableSheets
                    val exceedsAvailable = parsedSheets > 0L && parsedSheets > lotLimit
                    if (exceedsAvailable) {
                        Text(
                            text = if (selectedLot != null) {
                                "Requested $parsedSheets sheets exceeds lot ${selectedLot.lotNumber} ($lotLimit sheets available)."
                            } else {
                                "Requested $parsedSheets sheets exceeds available stock ($lotLimit sheets)."
                            },
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.testTag("office_paper_insufficient_stock_error")
                        )
                    }

                    Button(
                        enabled = !uiState.isBusy && selectedProduct != null && parsedSheets > 0L && !exceedsAvailable && reason.isNotBlank(),
                        onClick = {
                            val prod = selectedProduct ?: return@Button
                            viewModel.recordOfficeUsage(
                                businessId = businessId,
                                branchId = branchId,
                                productId = prod.id,
                                sheetsUsed = parsedSheets,
                                category = category,
                                department = department,
                                employeeUid = actorUid,
                                employeeName = actorName,
                                reason = reason,
                                notes = notes,
                                specificLotId = selectedLotId,
                                canApproveDirectly = canApproveOfficeUsage
                            ) {
                                reason = ""
                                notes = ""
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("office_paper_submit_button")
                    ) {
                        Text("Log Internal Office Usage")
                    }
                }
            }
        }

        val filteredUsages = remember(uiState.officeUsages, statusFilter) {
            when (statusFilter) {
                "PENDING_APPROVAL" -> uiState.officeUsages.filter { it.approvalStatus == "PENDING_APPROVAL" }
                "APPROVED" -> uiState.officeUsages.filter { it.approvalStatus == "APPROVED" }
                else -> uiState.officeUsages
            }
        }

        Text("Office Consumption Log (${filteredUsages.size} of ${uiState.officeUsages.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("ALL" to "All", "PENDING_APPROVAL" to "Pending", "APPROVED" to "Approved").forEach { (key, label) ->
                FilterChip(
                    selected = statusFilter == key,
                    onClick = { statusFilter = key },
                    label = { Text(label) },
                    modifier = Modifier.testTag("office_usage_filter_$key")
                )
            }
        }

        val productMap = uiState.products.associateBy { it.id }
        if (filteredUsages.isEmpty()) {
            Text(
                if (uiState.officeUsages.isEmpty()) "No internal office usage logged yet." else "No office usage entries match this filter.",
                color = posColors.mutedText,
                style = MaterialTheme.typography.bodySmall
            )
        } else {
            filteredUsages.take(40).forEach { entry ->
                Card(shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, posColors.border), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${OfficeUsageCategory.fromRaw(entry.category).label} • ${entry.department}", fontWeight = FontWeight.Bold)
                            Text(
                                entry.approvalStatus,
                                color = if (entry.approvalStatus == "APPROVED") posColors.success else posColors.warning,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        Text(
                            "${productMap[entry.productId]?.name ?: "Paper"} • ${entry.sheetsUsed} sheets • ${entry.employeeName} • ${dateFmt.format(Date(entry.usageEpochMs))}",
                            style = MaterialTheme.typography.bodySmall,
                            color = posColors.mutedText
                        )
                        Text("Reason: ${entry.reason}", style = MaterialTheme.typography.bodySmall)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                if (canViewCosts) "Internal Cost: ${MoneyFormatter.format(entry.costMinor, currency)} • Rev: 0" else "Zero Customer Revenue",
                                style = MaterialTheme.typography.labelSmall,
                                color = posColors.mutedText
                            )
                            if (entry.approvalStatus == "PENDING_APPROVAL" && canApproveOfficeUsage) {
                                OutlinedButton(
                                    onClick = { viewModel.approveOfficeUsage(businessId, branchId, entry.id, actorUid, actorName) },
                                    modifier = Modifier.testTag("office_paper_approve_${entry.id}")
                                ) {
                                    Text("Approve")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}


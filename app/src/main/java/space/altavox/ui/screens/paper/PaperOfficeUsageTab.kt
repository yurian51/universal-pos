package space.altavox.ui.screens.paper

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import space.altavox.domain.paper.OfficeUsageCategory
import space.altavox.ui.theme.LocalPosColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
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

    var category by remember { mutableStateOf(OfficeUsageCategory.INTERNAL_OFFICE_PRINTING) }
    var categoryExpanded by remember { mutableStateOf(false) }

    var sheetsText by remember { mutableStateOf("25") }
    var department by remember { mutableStateOf("Administration") }
    var reason by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    val dateFmt = remember { SimpleDateFormat("dd MMM HH:mm", Locale.US) }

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
                                        productExpanded = false
                                    }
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
                    Button(
                        enabled = !uiState.isBusy && selectedProduct != null && parsedSheets > 0L && reason.isNotBlank(),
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
                                specificLotId = "",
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

        Text("Office Consumption Log (${uiState.officeUsages.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        val productMap = uiState.products.associateBy { it.id }
        if (uiState.officeUsages.isEmpty()) {
            Text("No internal office usage logged yet.", color = posColors.mutedText, style = MaterialTheme.typography.bodySmall)
        } else {
            uiState.officeUsages.take(40).forEach { entry ->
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

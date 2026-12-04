package space.altavox.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.GrnReceiveLineInput
import space.altavox.domain.model.PurchaseOrder

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PurchaseReceiptConfirmationDialog(
    purchase: PurchaseOrder,
    currency: String,
    isSwahili: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    onConfirmPartial: ((receiveLines: List<GrnReceiveLineInput>, qcStatus: String, qcNotes: String) -> Unit)? = null
) {
    val qtyInputs = remember(purchase.id) {
        mutableStateMapOf<String, String>().apply {
            purchase.items.forEach { item ->
                val pid = item["productId"] as? String ?: return@forEach
                val ordered = (item["orderedQty"] as? Number)?.toLong() ?: 0L
                val received = (item["receivedQty"] as? Number)?.toLong() ?: 0L
                val rem = (ordered - received).coerceAtLeast(0L)
                put(pid, rem.toString())
            }
        }
    }
    var qcStatus by remember(purchase.id) { mutableStateOf("PASSED") }
    var qcNotes by remember(purchase.id) { mutableStateOf("") }

    val receiveInputs = purchase.items.mapNotNull { item ->
        val pid = item["productId"] as? String ?: return@mapNotNull null
        val ordered = (item["orderedQty"] as? Number)?.toLong() ?: 0L
        val received = (item["receivedQty"] as? Number)?.toLong() ?: 0L
        val rem = (ordered - received).coerceAtLeast(0L)
        val nowQty = (qtyInputs[pid]?.toLongOrNull() ?: 0L).coerceIn(0L, rem)
        GrnReceiveLineInput(productId = pid, receiveNowQty = nowQty)
    }

    AlertDialog(
        modifier = Modifier.testTag("purchase_receive_confirmation_dialog"),
        onDismissRequest = onDismiss,
        title = {
            Text(if (isSwahili) "Upokeaji wa Mzigo & Ukaguzi (GRN)" else "Goods Receipt & QC Inspection")
        },
        text = {
            Column(
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("${purchase.poNumber} · ${purchase.supplierName}", fontWeight = FontWeight.Bold)
                Text(
                    if (isSwahili) {
                        "Mistari ${purchase.items.size} · Jumla ${MoneyFormatter.format(purchase.totalCostMinor, currency)}"
                    } else {
                        "${purchase.items.size} line items · Total ${MoneyFormatter.format(purchase.totalCostMinor, currency)}"
                    },
                    style = MaterialTheme.typography.bodySmall
                )
                if (onConfirmPartial != null) {
                    Text(
                        if (isSwahili) "Hali ya Ukaguzi (QC)" else "Quality Control Inspection",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("PASSED" to "QC Passed", "HOLD" to "Hold / Partial", "FAILED" to "QC Failed").forEach { (code, label) ->
                            FilterChip(
                                selected = qcStatus == code,
                                onClick = { qcStatus = code },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("grn_qc_chip_${code.lowercase()}")
                            )
                        }
                    }
                    OutlinedTextField(
                        value = qcNotes,
                        onValueChange = { qcNotes = it },
                        label = { Text(if (isSwahili) "Maelezo ya QC (hiari)" else "QC notes / batch condition") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("grn_qc_notes_input")
                    )
                    HorizontalDivider()
                    purchase.items.forEach { item ->
                        val pid = item["productId"] as? String ?: return@forEach
                        val pname = item["productName"] as? String ?: "Item"
                        val ordered = (item["orderedQty"] as? Number)?.toLong() ?: 0L
                        val received = (item["receivedQty"] as? Number)?.toLong() ?: 0L
                        val rem = (ordered - received).coerceAtLeast(0L)
                        if (rem > 0L) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(pname, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            if (isSwahili) "Imeagizwa: $ordered · Baki: $rem" else "Ordered: $ordered · Remaining: $rem",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                    OutlinedTextField(
                                        value = qtyInputs[pid] ?: rem.toString(),
                                        onValueChange = { v -> qtyInputs[pid] = v.filter { it.isDigit() } },
                                        label = { Text(if (isSwahili) "Pokea" else "Recv") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        enabled = qcStatus != "FAILED",
                                        modifier = Modifier.width(96.dp).testTag("grn_qty_input_$pid")
                                    )
                                }
                            }
                        }
                    }
                    if (qcStatus == "FAILED") {
                        Text(
                            if (isSwahili) "QC imefeli: hakuna mzigo utakaoingizwa stooni." else "QC Failed: stock will be blocked from entering sellable inventory.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else {
                    Text(
                        if (isSwahili) {
                            "Hatua hii itaongeza kiasi kilichobaki kwenye oda stooni, itaweka oda kuwa imepokelewa na kusasisha salio la msambazaji."
                        } else {
                            "This will add the remaining quantities on this order to inventory, mark it as received, and update the supplier balance."
                        }
                    )
                }
            }
        },
        confirmButton = {
            val hasValidQty = qcStatus == "FAILED" || receiveInputs.any { it.receiveNowQty > 0L }
            TextButton(
                enabled = onConfirmPartial == null || hasValidQty,
                onClick = {
                    if (onConfirmPartial != null) {
                        onConfirmPartial(receiveInputs, qcStatus, qcNotes.trim())
                    } else {
                        onConfirm()
                    }
                },
                modifier = Modifier.testTag("confirm_purchase_receipt_button")
            ) {
                Text(
                    if (qcStatus == "FAILED") (if (isSwahili) "Hifadhi QC Imefeli" else "Log QC Failure")
                    else (if (isSwahili) "Pokea mzigo" else "Confirm GRN")
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_purchase_receipt_button")
            ) {
                Text(if (isSwahili) "Ghairi" else "Cancel")
            }
        }
    )
}

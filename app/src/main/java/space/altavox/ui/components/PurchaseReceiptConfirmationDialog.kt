package space.altavox.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.PurchaseOrder

@Composable
fun PurchaseReceiptConfirmationDialog(
    purchase: PurchaseOrder,
    currency: String,
    isSwahili: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        modifier = Modifier.testTag("purchase_receive_confirmation_dialog"),
        onDismissRequest = onDismiss,
        title = {
            Text(if (isSwahili) "Thibitisha upokeaji wa mzigo" else "Confirm goods receipt")
        },
        text = {
            Column(
                modifier = Modifier.widthIn(max = 360.dp).padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    if (isSwahili) {
                        "Hatua hii itaongeza kiasi kilichobaki kwenye oda stooni, itaweka oda kuwa imepokelewa na kusasisha salio la msambazaji. Hakikisha mzigo umepokelewa kabla ya kuendelea."
                    } else {
                        "This will add the remaining quantities on this order to inventory, mark it as received, and update the supplier balance. Confirm the delivery before continuing."
                    }
                )
                Text("${purchase.poNumber} · ${purchase.supplierName}")
                Text(
                    if (isSwahili) {
                        "Mistari ${purchase.items.size} · Jumla ${MoneyFormatter.format(purchase.totalCostMinor, currency)}"
                    } else {
                        "${purchase.items.size} line items · Total ${MoneyFormatter.format(purchase.totalCostMinor, currency)}"
                    }
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier.testTag("confirm_purchase_receipt_button")
            ) {
                Text(if (isSwahili) "Pokea mzigo" else "Receive goods")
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

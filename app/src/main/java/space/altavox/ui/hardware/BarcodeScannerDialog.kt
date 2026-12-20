package space.altavox.ui.hardware

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import space.altavox.domain.model.Product
import space.altavox.domain.model.Sale
import space.altavox.ui.components.rememberCheckoutTotalScaleState
import space.altavox.ui.theme.LocalPosColors

/**
 * Responsive Material 3 dialog hosting [ProductBarcodeScannerView] for POS checkout
 * and inventory barcode entry, with live cart count and feedback in multi-scan sessions.
 */
@Composable
fun BarcodeScannerDialog(
    onBarcodeDetected: (String) -> Unit,
    onDismiss: () -> Unit,
    title: String = "Scan Product Barcode / QR",
    products: List<Product> = emptyList(),
    localProducts: List<space.altavox.data.local.Product> = emptyList(),
    sales: List<Sale> = emptyList(),
    currency: String = "TZS",
    allowContinuousMode: Boolean = false,
    initialContinuousMode: Boolean = false,
    cartItemCount: Int = 0,
    cartTotalFormatted: String? = null,
    lastCartFeedback: String? = null,
    lastFeedbackIsError: Boolean = false,
    onScanResult: ((BarcodeScanResult) -> Unit)? = null
) {
    val posColors = LocalPosColors.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .widthIn(max = 560.dp)
                .heightIn(max = 720.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.QrCodeScanner,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("close_barcode_scanner_button")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Close scanner")
                    }
                }

                if (!lastCartFeedback.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (lastFeedbackIsError) posColors.warningContainer else posColors.successContainer,
                        border = BorderStroke(
                            1.dp,
                            if (lastFeedbackIsError) posColors.warning.copy(alpha = 0.4f) else posColors.success.copy(alpha = 0.4f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("scanner_dialog_cart_feedback")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (lastFeedbackIsError) Icons.Filled.WarningAmber else Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = if (lastFeedbackIsError) posColors.warning else posColors.success,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = lastCartFeedback,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (lastFeedbackIsError) posColors.warning else posColors.success,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                ) {
                    ProductBarcodeScannerView(
                        products = products,
                        localProducts = localProducts,
                        sales = sales,
                        currency = currency,
                        allowContinuousMode = allowContinuousMode,
                        initialContinuousMode = initialContinuousMode,
                        onBarcodeScanned = { result ->
                            if (onScanResult != null) {
                                onScanResult(result)
                            } else {
                                onBarcodeDetected(result.rawValue)
                            }
                        }
                    )
                }

                if (cartItemCount > 0 || allowContinuousMode) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("scanner_dialog_cart_summary")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ShoppingCart,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column {
                                    Text(
                                        text = if (cartItemCount == 1) "1 item in cart" else "$cartItemCount items in cart",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (!cartTotalFormatted.isNullOrBlank()) {
                                        val scannerTotalScale = rememberCheckoutTotalScaleState(
                                            totalMinor = cartItemCount.toLong(),
                                            itemCount = cartItemCount,
                                            unitsKey = cartTotalFormatted,
                                            increasePeak = 1.08f,
                                            decreaseDip = 0.94f
                                        )
                                        val scannerPivotX = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1f else 0f
                                        Text(
                                            text = "Total: $cartTotalFormatted",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = posColors.mutedText,
                                            modifier = Modifier.graphicsLayer {
                                                val s = scannerTotalScale.value
                                                scaleX = s
                                                scaleY = s
                                                transformOrigin = TransformOrigin(scannerPivotX, 0.5f)
                                            }
                                        )
                                    }
                                }
                            }
                            Button(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("scanner_done_cart_button")
                            ) {
                                Spacer(Modifier.width(2.dp))
                                Text(if (cartItemCount > 0) "Done ($cartItemCount)" else "Done")
                            }
                        }
                    }
                }
            }
        }
    }
}

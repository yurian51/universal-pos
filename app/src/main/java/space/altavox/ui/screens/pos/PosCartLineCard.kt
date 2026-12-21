package space.altavox.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Discount
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.altavox.domain.finance.CartItem
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun CartLineCard(
    item: CartItem,
    currency: String,
    qtyDecimalPlaces: Int,
    allowNegativeStock: Boolean,
    isSw: Boolean = false,
    onInc: () -> Unit,
    onDec: () -> Unit,
    onToggleUnit: () -> Unit,
    onEditQty: () -> Unit,
    onEditPrice: () -> Unit,
    onEditDiscount: () -> Unit,
    onDuplicate: () -> Unit,
    onRemove: () -> Unit
) {
    val posColors = LocalPosColors.current
    val haptic = LocalHapticFeedback.current
    var showMenu by remember { mutableStateOf(false) }
    val activeUnitLabel = if (item.isSecondaryUnit && item.secondaryUnitName.isNotBlank()) item.secondaryUnitName else item.unit
    val qtyFormatted = MoneyFormatter.formatQuantity(item.effectiveQty, qtyDecimalPlaces)
    val isSingleWholeUnit = item.fractionalQty == null && item.qty <= 1L
    val exceedsStock = !item.isService && allowNegativeStock && item.effectiveStockUnitsForDeduction > item.availableStock
    val depletesStock = !item.isService && !exceedsStock && item.availableStock > 0L && item.effectiveStockUnitsForDeduction >= item.availableStock

    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.EndToStart -> {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onRemove()
                }
                SwipeToDismissBoxValue.StartToEnd -> {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    showMenu = true
                }
                SwipeToDismissBoxValue.Settled -> Unit
            }
            false
        }
    )

    SwipeToDismissBox(
        state = dismissState,
        backgroundContent = {
            val direction = dismissState.dismissDirection
            val bgColor = when (direction) {
                SwipeToDismissBoxValue.EndToStart -> posColors.dangerContainer
                SwipeToDismissBoxValue.StartToEnd -> MaterialTheme.colorScheme.primaryContainer
                else -> Color.Transparent
            }
            val align = when (direction) {
                SwipeToDismissBoxValue.EndToStart -> Alignment.CenterEnd
                else -> Alignment.CenterStart
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(14.dp))
                    .background(bgColor)
                    .padding(horizontal = 18.dp),
                contentAlignment = align
            ) {
                when (direction) {
                    SwipeToDismissBoxValue.EndToStart -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            if (isSw) "Ondoa" else "Remove",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = posColors.danger
                        )
                        Icon(Icons.Filled.Delete, contentDescription = null, tint = posColors.danger)
                    }
                    SwipeToDismissBoxValue.StartToEnd -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Filled.MoreVert, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(
                            if (isSw) "Chaguo" else "Options",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    else -> Unit
                }
            }
        }
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                width = 1.dp,
                color = if (exceedsStock) posColors.warning.copy(alpha = 0.65f) else posColors.border
            ),
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = onEditQty,
                    onLongClick = { showMenu = true }
                )
                .testTag("cart_line_${item.productId}")
        ) {
            Column(
                modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(1f).padding(end = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = item.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "${MoneyFormatter.format(item.unitPriceMinor, currency)} / $activeUnitLabel",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFamily,
                                color = posColors.mutedText
                            )
                            if (item.isPriceOverridden && item.originalUnitPriceMinor != item.unitPriceMinor) {
                                Text(
                                    text = MoneyFormatter.format(item.originalUnitPriceMinor, currency),
                                    style = MaterialTheme.typography.labelSmall.copy(textDecoration = TextDecoration.LineThrough),
                                    color = posColors.mutedText
                                )
                            }
                            if (item.taxEnabled && item.lineTaxMinor > 0L) {
                                Text(
                                    text = "${if (isSw) "Kodi" else "Tax"} ${MoneyFormatter.format(item.lineTaxMinor, currency)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.accentBlue
                                )
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = MoneyFormatter.format(item.netLineMinor, currency),
                            style = MaterialTheme.typography.titleSmall,
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            modifier = Modifier.testTag("cart_line_total_${item.productId}")
                        )
                        Box {
                            IconButton(
                                onClick = { showMenu = true },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .semantics {
                                        contentDescription = if (isSw) "Chaguo za ${item.name}" else "Line actions for ${item.name}"
                                    }
                                    .testTag("cart_line_menu_${item.productId}")
                            ) {
                                Icon(Icons.Filled.MoreVert, contentDescription = null, modifier = Modifier.size(20.dp))
                            }
                            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text(if (isSw) "Hariri Idadi" else "Edit Quantity") },
                                    onClick = { showMenu = false; onEditQty() }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isSw) "Hariri Bei" else "Edit Unit Price") },
                                    onClick = { showMenu = false; onEditPrice() }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isSw) "Punguzo la Bidhaa" else "Line Discount") },
                                    onClick = { showMenu = false; onEditDiscount() }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isSw) "Nakili Mstari" else "Duplicate Line") },
                                    onClick = { showMenu = false; onDuplicate() }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isSw) "Ondoa Bidhaa" else "Remove Line", color = posColors.danger) },
                                    onClick = { showMenu = false; onRemove() }
                                )
                            }
                        }
                    }
                }

                if (item.effectiveLineDiscountMinor > 0L) {
                    Surface(
                        color = posColors.successContainer.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.testTag("cart_line_discount_${item.productId}")
                    ) {
                        Text(
                            text = buildString {
                                append(if (isSw) "Punguzo " else "Disc ")
                                if (item.lineDiscountPercent > 0) append("${item.lineDiscountPercent}% ")
                                append("· -${MoneyFormatter.format(item.effectiveLineDiscountMinor, currency)}")
                                if (item.discountAppliedBy.isNotBlank()) append(" (${item.discountAppliedBy})")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = posColors.success,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                if (exceedsStock || depletesStock) {
                    Surface(
                        color = posColors.warningContainer.copy(alpha = 0.75f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Warning, contentDescription = null, modifier = Modifier.size(13.dp), tint = posColors.warning)
                            Text(
                                text = when {
                                    exceedsStock && isSw -> "Inazidi stoo (${item.availableStock} ${item.unit} zipo)"
                                    exceedsStock -> "Exceeds stock (${item.availableStock} ${item.unit} available)"
                                    isSw -> "Itamaliza stoo yote (${item.availableStock} ${item.unit})"
                                    else -> "Uses all remaining stock (${item.availableStock} ${item.unit})"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = posColors.warning,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                if (item.secondaryUnitName.isNotBlank() && item.unitConversionFactor > 1L) {
                    Surface(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleUnit()
                        },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("cart_line_unit_toggle_${item.productId}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                            Text(
                                text = "${if (isSw) "Kipimo" else "Unit"}: $activeUnitLabel (${item.unitConversionFactor} ${item.secondaryUnitName}/${item.unit})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(end = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, posColors.border.copy(alpha = 0.7f))
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onDec()
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .semantics {
                                        contentDescription = if (isSw) "Punguza idadi ya ${item.name}" else "Decrease quantity for ${item.name}"
                                    }
                                    .testTag("cart_qty_dec_${item.productId}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Remove,
                                    contentDescription = null,
                                    tint = if (isSingleWholeUnit) posColors.danger.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Surface(
                                onClick = onEditQty,
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .semantics {
                                        contentDescription = if (isSw) "Andika idadi ya ${item.name}" else "Type quantity for ${item.name}"
                                    }
                                    .testTag("cart_qty_val_${item.productId}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = qtyFormatted,
                                        fontFamily = JetBrainsMonoFamily,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onInc()
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .semantics {
                                        contentDescription = if (isSw) "Ongeza idadi ya ${item.name}" else "Increase quantity for ${item.name}"
                                    }
                                    .testTag("cart_qty_inc_${item.productId}")
                            ) {
                                Icon(
                                    Icons.Filled.Add,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onEditDiscount,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("cart_line_quick_discount_${item.productId}")
                        ) {
                            Icon(
                                Icons.Filled.Discount,
                                contentDescription = if (isSw) "Weka punguzo" else "Line discount",
                                tint = if (item.effectiveLineDiscountMinor > 0L) posColors.success else posColors.mutedText,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onRemove()
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("cart_line_remove_${item.productId}")
                        ) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = if (isSw) "Ondoa ${item.name}" else "Remove ${item.name}",
                                tint = posColors.danger,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

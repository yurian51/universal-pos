package space.altavox.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors
import kotlin.math.abs

@Composable
internal fun CartSummaryFooter(
    isCompact: Boolean,
    isSw: Boolean,
    currency: String,
    itemCount: Int,
    totalUnitsFormatted: String,
    subtotalLabel: String,
    totalLabel: String,
    holdLabel: String,
    subtotalMinor: Long,
    lineDiscountsMinor: Long,
    cartDiscountMinor: Long,
    cartDiscountPercent: Int,
    discountAppliedBy: String,
    taxEnabled: Boolean,
    taxInclusivePricing: Boolean,
    taxMinor: Long,
    additionalChargeLabel: String,
    additionalChargeMinor: Long,
    roundOffMinor: Long,
    activeRoundStep: Long,
    totalMinor: Long,
    showMarginGuard: Boolean,
    estimatedCostMinor: Long,
    canCreateSales: Boolean,
    hasItems: Boolean,
    onHold: () -> Unit,
    onCheckout: () -> Unit
) {
    val posColors = LocalPosColors.current
    val haptic = LocalHapticFeedback.current
    var breakdownExpanded by remember(isCompact) { mutableStateOf(!isCompact) }
    val hasBreakdownExtras = lineDiscountsMinor > 0L || cartDiscountMinor > 0L ||
        taxMinor > 0L || additionalChargeMinor > 0L || roundOffMinor != 0L || activeRoundStep > 1L

    Column(
        modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(if (isCompact) 5.dp else 6.dp)
    ) {
        HorizontalDivider(color = posColors.border)

        if (showMarginGuard && (!isCompact || breakdownExpanded || (totalMinor - taxMinor) - estimatedCostMinor < 0L)) {
            val netExclTaxMinor = (totalMinor - taxMinor).coerceAtLeast(0L)
            val estProfitMinor = netExclTaxMinor - estimatedCostMinor
            val marginPct = if (netExclTaxMinor > 0L) {
                ((estProfitMinor.toDouble() / netExclTaxMinor.toDouble()) * 100.0).toInt()
            } else 0
            val isNegative = estProfitMinor < 0L
            val isLowMargin = marginPct in 0..14 && estimatedCostMinor > 0L
            val marginFg = when {
                isNegative -> posColors.danger
                isLowMargin -> posColors.warning
                else -> posColors.success
            }
            val marginBg = when {
                isNegative -> posColors.dangerContainer
                isLowMargin -> posColors.warningContainer
                else -> posColors.successContainer.copy(alpha = 0.72f)
            }
            Surface(
                color = marginBg,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth().testTag("pos_cart_margin_guard_pill")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when {
                            isNegative -> if (isSw) "Tahadhari: Hasara!" else "Loss Alert!"
                            isLowMargin -> if (isSw) "Faida Ndogo ($marginPct%)" else "Thin Margin ($marginPct%)"
                            else -> if (isSw) "Faida ya Kikapu ($marginPct%)" else "Cart Margin ($marginPct%)"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = marginFg
                    )
                    Text(
                        text = (if (estProfitMinor >= 0L) "+" else "-") +
                            MoneyFormatter.format(abs(estProfitMinor), currency),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.ExtraBold,
                        color = marginFg
                    )
                }
            }
        }

        Surface(
            onClick = { if (isCompact) breakdownExpanded = !breakdownExpanded },
            enabled = isCompact,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .then(if (isCompact) Modifier.minimumInteractiveComponentSize() else Modifier)
                .testTag("pos_sticky_subtotal_bar")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = if (isSw) {
                            "$itemCount bidhaa ($totalUnitsFormatted)"
                        } else {
                            "$itemCount items ($totalUnitsFormatted units)"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isCompact && (hasBreakdownExtras || showMarginGuard)) {
                        Icon(
                            imageVector = if (breakdownExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = if (breakdownExpanded) {
                                if (isSw) "Ficha maelezo" else "Hide breakdown"
                            } else {
                                if (isSw) "Onyesha maelezo" else "Show breakdown"
                            },
                            modifier = Modifier.size(18.dp).testTag("pos_cart_breakdown_toggle"),
                            tint = posColors.mutedText
                        )
                    }
                }
                Text(
                    text = "$subtotalLabel: ${MoneyFormatter.format(subtotalMinor, currency)}",
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }

        AnimatedVisibility(
            visible = breakdownExpanded,
            enter = expandVertically(tween(150)) + fadeIn(tween(120)),
            exit = shrinkVertically(tween(120)) + fadeOut(tween(100))
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (lineDiscountsMinor > 0L) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(if (isSw) "Punguzo la Bidhaa" else "Item Discounts", style = MaterialTheme.typography.bodySmall, color = posColors.warning)
                        Text("-${MoneyFormatter.format(lineDiscountsMinor, currency)}", style = MaterialTheme.typography.labelMedium, fontFamily = JetBrainsMonoFamily, color = posColors.warning)
                    }
                }
                if (cartDiscountMinor > 0L) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        val billLabel = buildString {
                            append(if (isSw) "Punguzo la Bili" else "Bill Discount")
                            if (cartDiscountPercent > 0) append(" ($cartDiscountPercent%)")
                            if (discountAppliedBy.isNotBlank()) append(" · $discountAppliedBy")
                        }
                        Text(billLabel, style = MaterialTheme.typography.bodySmall, color = posColors.warning)
                        Text("-${MoneyFormatter.format(cartDiscountMinor, currency)}", style = MaterialTheme.typography.labelMedium, fontFamily = JetBrainsMonoFamily, color = posColors.warning)
                    }
                }
                if (!isCompact || taxEnabled || taxMinor > 0L) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        val taxLabel = when {
                            !taxEnabled -> if (isSw) "Kodi (Bila)" else "Tax (Off)"
                            taxInclusivePricing -> if (isSw) "Kodi (Imejumuishwa)" else "Tax (Included)"
                            else -> if (isSw) "Kodi / VAT" else "Tax / VAT"
                        }
                        Text(taxLabel, style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                        Text(MoneyFormatter.format(taxMinor, currency), style = MaterialTheme.typography.labelMedium, fontFamily = JetBrainsMonoFamily)
                    }
                }
                if (additionalChargeMinor > 0L) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(additionalChargeLabel.ifBlank { if (isSw) "Tozo za Ziada" else "Charges" }, style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                        Text("+${MoneyFormatter.format(additionalChargeMinor, currency)}", style = MaterialTheme.typography.labelMedium, fontFamily = JetBrainsMonoFamily)
                    }
                }
                if (roundOffMinor != 0L || activeRoundStep > 1L) {
                    Row(
                        modifier = Modifier.fillMaxWidth().testTag("pos_round_off_row"),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(if (isSw) "Kukadiria" else "Round off", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                        val formattedRound = when {
                            roundOffMinor > 0L -> "+${MoneyFormatter.format(roundOffMinor, currency)}"
                            roundOffMinor < 0L -> "-${MoneyFormatter.format(-roundOffMinor, currency)}"
                            else -> MoneyFormatter.format(0L, currency)
                        }
                        Text(formattedRound, style = MaterialTheme.typography.labelMedium, fontFamily = JetBrainsMonoFamily)
                    }
                }
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = if (isCompact) 9.dp else 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = totalLabel,
                    style = if (isCompact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = MoneyFormatter.format(totalMinor, currency),
                    style = if (isCompact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("pos_grand_total")
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                enabled = canCreateSales && hasItems,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onHold()
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(if (isCompact) 0.34f else 0.38f)
                    .heightIn(min = 50.dp)
                    .testTag("pos_hold_button")
            ) {
                Icon(Icons.Filled.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(holdLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Button(
                enabled = canCreateSales && hasItems,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onCheckout()
                },
                shape = RoundedCornerShape(12.dp),
                colors = if (isCompact) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    ButtonDefaults.buttonColors()
                },
                modifier = Modifier
                    .weight(if (isCompact) 0.66f else 0.62f)
                    .heightIn(min = 50.dp)
                    .testTag("pos_checkout_button")
            ) {
                Text(
                    text = if (isSw) "Lipa" else "Pay",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}

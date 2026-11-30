package space.altavox.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.CashSession
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors
import kotlin.math.abs

@Composable
fun LiveTillDrawerPill(
    openSession: CashSession?,
    currency: String,
    isSw: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val posColors = LocalPosColors.current
    val isOpen = openSession != null
    val bg by animateColorAsState(
        targetValue = if (isOpen) posColors.successContainer else posColors.warningContainer,
        animationSpec = tween(220),
        label = "till_pill_bg"
    )
    val fg = if (isOpen) posColors.success else posColors.warning

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.28f)),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag("pos_till_drawer_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(fg, CircleShape)
            )
            Text(
                text = if (openSession != null) {
                    (if (isSw) "Droo: " else "Till: ") + MoneyFormatter.format(openSession.expectedClosingMinor, currency)
                } else {
                    if (isSw) "Fungua Droo" else "Open Till"
                },
                style = MaterialTheme.typography.labelSmall,
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PosTillDrawerSheet(
    openSession: CashSession?,
    currency: String,
    isSw: Boolean,
    canAccessFinancials: Boolean,
    onOpenDrawer: (terminalName: String, openingBalanceMinor: Long) -> Unit,
    onCashInOut: (session: CashSession, isCashIn: Boolean, amountMinor: Long) -> Unit,
    onCloseDrawer: (session: CashSession, actualClosingMinor: Long) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val posColors = LocalPosColors.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("pos_till_drawer_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (openSession != null) posColors.successContainer else posColors.warningContainer,
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (openSession != null) Icons.Filled.PointOfSale else Icons.Filled.LockOpen,
                                contentDescription = null,
                                tint = if (openSession != null) posColors.success else posColors.warning
                            )
                        }
                    }
                    Column {
                        Text(
                            text = if (isSw) "Droo ya Fedha & Zamu" else "Shift Till & Cash Register",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (openSession != null) {
                                "${openSession.terminalName} · ${openSession.cashierName.ifBlank { "Cashier" }}"
                            } else {
                                if (isSw) "Hakuna zamu iliyofunguliwa sasa" else "No active till session"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = posColors.mutedText
                        )
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(if (isSw) "Funga" else "Done")
                }
            }

            if (!canAccessFinancials) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = posColors.warningContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isSw) {
                            "Jukumu lako halina ruhusa ya ACCESS_FINANCIALS kufungua au kufunga droo."
                        } else {
                            "Your role does not include ACCESS_FINANCIALS permission to open or close the till."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.warning,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else if (openSession == null) {
                var terminalName by remember { mutableStateOf("POS-01") }
                var floatInput by remember { mutableStateOf("") }
                val presets = remember(currency) {
                    val isLargeScale = currency.uppercase() in setOf("TZS", "KES", "UGX", "RWF", "JPY", "KRW")
                    if (isLargeScale) listOf(0L, 50_000L, 100_000L, 250_000L)
                    else listOf(0L, 50L, 100L, 200L)
                }

                OutlinedTextField(
                    value = terminalName,
                    onValueChange = { terminalName = it },
                    label = { Text(if (isSw) "Jina la Kituo" else "Terminal Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )

                OutlinedTextField(
                    value = floatInput,
                    onValueChange = { floatInput = it },
                    label = { Text(if (isSw) "Salio la Kuanzia ($currency)" else "Opening Float ($currency)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("till_opening_float_input"),
                    shape = RoundedCornerShape(14.dp)
                )

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    presets.forEach { major ->
                        val minor = MoneyFormatter.parseInputToMinor(major.toString(), currency)
                        FilterChip(
                            selected = MoneyFormatter.parseInputToMinor(floatInput, currency) == minor && floatInput.isNotBlank(),
                            onClick = { floatInput = if (major == 0L) "0" else major.toString() },
                            label = {
                                Text(
                                    MoneyFormatter.format(minor, currency),
                                    fontFamily = JetBrainsMonoFamily,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                    }
                }

                Button(
                    onClick = {
                        val openingMinor = MoneyFormatter.parseInputToMinor(floatInput.ifBlank { "0" }, currency)
                        onOpenDrawer(terminalName.ifBlank { "POS-01" }, openingMinor)
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("till_open_submit_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Filled.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (isSw) "Fungua Zamu & Droo" else "Open Shift & Start Till", fontWeight = FontWeight.Bold)
                }
            } else {
                // Live shift summary card
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                    border = BorderStroke(1.dp, posColors.border)
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TillMetricRow(if (isSw) "Salio la Kuanzia" else "Opening Float", MoneyFormatter.format(openSession.openingBalanceMinor, currency))
                        TillMetricRow(if (isSw) "+ Mauzo ya Taslimu" else "+ Cash Sales", MoneyFormatter.format(openSession.cashSalesMinor, currency), posColors.success)
                        if (openSession.cashInMinor > 0L) {
                            TillMetricRow(if (isSw) "+ Fedha Zilizowekwa" else "+ Cash Drops In", MoneyFormatter.format(openSession.cashInMinor, currency), posColors.accentBlue)
                        }
                        if (openSession.cashOutMinor > 0L) {
                            TillMetricRow(if (isSw) "- Fedha Zilizotolewa" else "- Cash Paid Out", "-${MoneyFormatter.format(openSession.cashOutMinor, currency)}", posColors.warning)
                        }
                        HorizontalDivider(color = posColors.border)
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                if (isSw) "Taslimu Inayotarajiwa" else "Expected Cash in Drawer",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                MoneyFormatter.format(openSession.expectedClosingMinor, currency),
                                style = MaterialTheme.typography.titleMedium,
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                // Quick Cash In / Cash Out panel
                var cashFlowTab by remember { mutableIntStateOf(0) } // 0 = Cash In, 1 = Cash Out
                var cashFlowAmount by remember { mutableStateOf("") }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, posColors.border)
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            if (isSw) "Marekebisho ya Haraka (Cash In / Out)" else "Quick Cash Drop / Payout",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = cashFlowTab == 0,
                                onClick = { cashFlowTab = 0 },
                                leadingIcon = { Icon(Icons.Filled.ArrowDownward, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text(if (isSw) "Weka Fedha" else "Cash In") },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = cashFlowTab == 1,
                                onClick = { cashFlowTab = 1 },
                                leadingIcon = { Icon(Icons.Filled.ArrowUpward, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text(if (isSw) "Toa Fedha" else "Cash Out") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = cashFlowAmount,
                                onValueChange = { cashFlowAmount = it },
                                label = { Text(if (isSw) "Kiasi ($currency)" else "Amount ($currency)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            val parsedFlow = MoneyFormatter.parseInputToMinor(cashFlowAmount, currency)
                            FilledTonalButton(
                                enabled = parsedFlow > 0L,
                                onClick = {
                                    onCashInOut(openSession, cashFlowTab == 0, parsedFlow)
                                    cashFlowAmount = ""
                                },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("till_cash_inout_submit")
                            ) {
                                Text(if (isSw) "Rekodi" else "Record")
                            }
                        }
                    }
                }

                // Interactive Denomination Counter for Guided Shift Closeout
                val denomNotes = remember(currency) {
                    val isLargeScale = currency.uppercase() in setOf("TZS", "KES", "UGX", "RWF", "JPY", "KRW")
                    if (isLargeScale) listOf(10_000L, 5_000L, 2_000L, 1_000L, 500L, 200L, 100L)
                    else listOf(100L, 50L, 20L, 10L, 5L, 1L)
                }
                val counts = remember(openSession.id, currency) { mutableStateMapOf<Long, Int>() }
                val countedTotalMinor = denomNotes.sumOf { major ->
                    val qty = counts[major] ?: 0
                    MoneyFormatter.parseInputToMinor(major.toString(), currency) * qty
                }
                val varianceMinor = countedTotalMinor - openSession.expectedClosingMinor

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, posColors.border)
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    if (isSw) "Kihesabu Noti (Funga Zamu)" else "Denomination Counter (Closeout)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    if (isSw) "Gusa + au - kuhesabu fedha halisi" else "Tap + / - to tally physical cash",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.mutedText
                                )
                            }
                            if (countedTotalMinor > 0L) {
                                TextButton(onClick = { counts.clear() }) {
                                    Text(if (isSw) "Futa" else "Reset")
                                }
                            }
                        }

                        denomNotes.forEach { major ->
                            val qty = counts[major] ?: 0
                            val unitMinor = MoneyFormatter.parseInputToMinor(major.toString(), currency)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = MoneyFormatter.format(unitMinor, currency),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    IconButton(
                                        onClick = { if (qty > 0) counts[major] = qty - 1 },
                                        enabled = qty > 0,
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Filled.Remove, contentDescription = "Decrease $major note", modifier = Modifier.size(16.dp))
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant
                                    ) {
                                        Text(
                                            text = "$qty",
                                            fontFamily = JetBrainsMonoFamily,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { counts[major] = qty + 1 },
                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("till_denom_inc_$major")
                                    ) {
                                        Icon(Icons.Filled.Add, contentDescription = "Increase $major note", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = posColors.border)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(if (isSw) "Fedha Zilizohesabiwa" else "Counted Total", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                Text(
                                    MoneyFormatter.format(countedTotalMinor, currency),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            val varColor = when {
                                varianceMinor == 0L -> posColors.success
                                varianceMinor > 0L -> posColors.accentBlue
                                else -> posColors.danger
                            }
                            val varBg = when {
                                varianceMinor == 0L -> posColors.successContainer
                                varianceMinor > 0L -> posColors.accentBlueContainer
                                else -> posColors.dangerContainer
                            }
                            val varText = when {
                                varianceMinor == 0L -> if (isSw) "Sawa (0)" else "Balanced"
                                varianceMinor > 0L -> "+${MoneyFormatter.format(varianceMinor, currency)}"
                                else -> "-${MoneyFormatter.format(abs(varianceMinor), currency)}"
                            }
                            Surface(shape = RoundedCornerShape(10.dp), color = varBg) {
                                Text(
                                    text = varText,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = varColor,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }

                        Button(
                            onClick = {
                                val actual = if (countedTotalMinor > 0L) countedTotalMinor else openSession.expectedClosingMinor
                                onCloseDrawer(openSession, actual)
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(vertical = 12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("till_close_submit_button")
                        ) {
                            Text(
                                text = if (countedTotalMinor > 0L) {
                                    if (isSw) "Sawazisha & Funga Droo" else "Reconcile & Close Drawer"
                                } else {
                                    if (isSw) "Funga Kwa Kiasi Kinachotarajiwa" else "Close at Expected Cash"
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun TillMetricRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = LocalPosColors.current.mutedText)
        Text(
            value,
            style = MaterialTheme.typography.labelLarge,
            fontFamily = JetBrainsMonoFamily,
            fontWeight = FontWeight.Bold,
            color = valueColor
        )
    }
}

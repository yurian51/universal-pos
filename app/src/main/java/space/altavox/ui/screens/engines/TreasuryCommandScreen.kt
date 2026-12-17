package space.altavox.ui.screens.engines

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.altavox.domain.engines.TreasuryAndRunwayEngine
import space.altavox.domain.finance.CreditStatus
import space.altavox.domain.finance.DashboardDisplayHelper
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.Customer
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.Product
import space.altavox.ui.BusinessSuiteUiState
import space.altavox.ui.PosUiState
import space.altavox.ui.components.PosPageHeader
import space.altavox.ui.components.PrivacyBalanceToggleButton
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TreasuryCommandScreen(
    state: PosUiState,
    suiteState: BusinessSuiteUiState,
    onCollectCustomerPayment: (customer: Customer, amountMinor: Long, method: String, notes: String) -> Unit,
    onAddDeadStockToPos: (Product) -> Unit,
    onNavigateRoute: (String) -> Unit,
    hideAmounts: Boolean = false,
    onToggleHideAmounts: ((Boolean) -> Unit)? = null
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val posColors = LocalPosColors.current
    val isSw = state.language == "sw"
    val currency = state.activeBusiness?.currency ?: "TZS"
    val tz = state.activeBusiness?.timezone ?: "Africa/Dar_es_Salaam"
    var localHideOverride by remember(hideAmounts) { mutableStateOf<Boolean?>(null) }
    val effectiveHide = localHideOverride ?: hideAmounts
    fun displayMoney(amountMinor: Long): String =
        DashboardDisplayHelper.maskIfHidden(MoneyFormatter.format(amountMinor, currency), effectiveHide)

    if (!state.hasPermission(PosPermission.ACCESS_FINANCIALS) && !state.hasPermission(PosPermission.VIEW_REPORTS)) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(if (isSw) "Ruhusa Inahitajika" else "Access Restricted", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                if (isSw) "Ruhusa ya ACCESS_FINANCIALS au VIEW_REPORTS inahitajika." else "ACCESS_FINANCIALS or VIEW_REPORTS permission is required.",
                color = posColors.mutedText
            )
        }
        return
    }

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Cashflow & Collections, 1 = VAT & Audit Proof
    var collectOverdueSlider by remember { mutableFloatStateOf(30f) }
    var liquidateStockSlider by remember { mutableFloatStateOf(0f) }
    var collectTargetCustomer by remember { mutableStateOf<Customer?>(null) }

    val snapshot = remember(
        state.products,
        state.sales,
        state.purchases,
        state.expenses,
        state.customers,
        state.suppliers,
        suiteState.bankAccounts,
        suiteState.chequeEntries,
        suiteState.loanAccounts,
        state.payments,
        state.openCashSession,
        state.trialBalance,
        state.balanceSheet,
        collectOverdueSlider,
        liquidateStockSlider,
        tz
    ) {
        TreasuryAndRunwayEngine.compute(
            products = state.products,
            sales = state.sales,
            purchases = state.purchases,
            expenses = state.expenses,
            customers = state.customers,
            suppliers = state.suppliers,
            bankAccounts = suiteState.bankAccounts,
            cheques = suiteState.chequeEntries,
            loans = suiteState.loanAccounts,
            payments = state.payments,
            openCashSession = state.openCashSession,
            trialBalance = state.trialBalance,
            balanceSheet = state.balanceSheet,
            collectOverduePct = collectOverdueSlider.roundToInt(),
            liquidateDeadStockPct = liquidateStockSlider.roundToInt(),
            timezoneId = tz
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("treasury_command_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            PosPageHeader(
                title = if (isSw) "Hazina, Mzunguko wa Fedha & Kodi" else "Treasury Runway & Tax Audit",
                subtitle = if (isSw) {
                    "Utabiri wa siku 30, mtaji uliolala stoo, ukusanyaji madeni na uthibitisho wa Double-Entry"
                } else {
                    "30-day cashflow runway, dead-stock recovery, priority collections & VAT/double-entry integrity"
                },
                actions = {
                    PrivacyBalanceToggleButton(
                        hidden = effectiveHide,
                        isSw = isSw,
                        onToggle = {
                            val next = !effectiveHide
                            localHideOverride = next
                            onToggleHideAmounts?.invoke(next)
                        },
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        tag = "treasury_privacy_toggle_button"
                    )
                }
            )
        }

        // Hero Liquid Pool + Runway Banner
        item {
            val isSurplus = snapshot.runwayDays >= 999
            val heroGradient = Brush.linearGradient(
                listOf(
                    MaterialTheme.colorScheme.primaryContainer,
                    MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.8f)
                )
            )
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color.Transparent,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth().testTag("treasury_hero_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(heroGradient)
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = if (isSw) "Fedha Taslimu & Benki (Liquid Pool)" else "Live Liquid Cash & Bank Pool",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = displayMoney(snapshot.liquidPoolMinor),
                                style = MaterialTheme.typography.headlineMedium,
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSurplus) posColors.successContainer else posColors.warningContainer
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = if (isSurplus) "30d+" else "${snapshot.runwayDays}d",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (isSurplus) posColors.success else posColors.warning
                                )
                                Text(
                                    text = if (isSw) "Runway" else "Runway",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSurplus) posColors.success else posColors.warning
                                )
                            }
                        }
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LiquidityMiniChip(
                            label = if (isSw) "Droo" else "Drawer",
                            value = displayMoney(snapshot.cashOnHandMinor)
                        )
                        LiquidityMiniChip(
                            label = if (isSw) "Benki" else "Bank",
                            value = displayMoney(snapshot.bankBalanceMinor)
                        )
                        LiquidityMiniChip(
                            label = if (isSw) "Madai (AR)" else "Receivables",
                            value = displayMoney(snapshot.totalReceivablesMinor)
                        )
                        LiquidityMiniChip(
                            label = if (isSw) "Madeni (AP)" else "Payables",
                            value = displayMoney(snapshot.totalPayablesMinor)
                        )
                    }
                }
            }
        }

        // Mode switcher tabs
        item {
            SecondaryTabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surface,
                modifier = Modifier.clip(RoundedCornerShape(14.dp))
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = {
                        if (selectedTab != 0) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedTab = 0
                    },
                    text = {
                        Text(
                            if (isSw) "Mzunguko & Madeni" else "Cashflow & Recovery",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    modifier = Modifier.testTag("treasury_tab_cashflow")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = {
                        if (selectedTab != 1) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedTab = 1
                    },
                    text = {
                        Text(
                            if (isSw) "Kodi (VAT) & Ukaguzi" else "Tax & Double-Entry Audit",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    modifier = Modifier.testTag("treasury_tab_audit")
                )
            }
        }

        if (selectedTab == 0) {
            // 30-Day Interactive Cashflow Simulator & Trajectory Curve
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, posColors.border),
                    modifier = Modifier.fillMaxWidth().testTag("treasury_runway_chart_card")
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    if (isSw) "Mwenendo wa Fedha Siku 30" else "30-Day Liquidity Trajectory",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    if (isSw) {
                                        "Mauzo/siku: ${displayMoney(snapshot.trailing30DayDailySalesMinor)} · Matumizi/siku: ${displayMoney(snapshot.trailing30DayDailyBurnMinor)}"
                                    } else {
                                        "Avg sales/day: ${displayMoney(snapshot.trailing30DayDailySalesMinor)} · Burn/day: ${displayMoney(snapshot.trailing30DayDailyBurnMinor)}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.mutedText
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(if (isSw) "Siku ya 30" else "Day-30 Est.", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                Text(
                                    displayMoney(snapshot.projectedEndBalanceMinor),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (snapshot.projectedEndBalanceMinor >= 0L) posColors.success else posColors.danger
                                )
                            }
                        }

                        LiquidityTrajectoryChart(
                            seriesMinor = snapshot.projected30DaySeriesMinor,
                            positiveColor = posColors.success,
                            warningColor = posColors.danger,
                            gridColor = posColors.border,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                                .padding(top = 4.dp)
                        )

                        // Interactive What-If Recovery Sliders
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(
                                        if (isSw) "Jaribu: Kusanya madeni yaliyochelewa" else "What-If: Collect Overdue Receivables",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        "${collectOverdueSlider.roundToInt()}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontFamily = JetBrainsMonoFamily,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Slider(
                                    value = collectOverdueSlider,
                                    onValueChange = { collectOverdueSlider = it },
                                    valueRange = 0f..100f,
                                    modifier = Modifier.testTag("treasury_collect_slider")
                                )

                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(
                                        if (isSw) "Jaribu: Uza stoo iliyolala (Dead Stock)" else "What-If: Liquidate Slow/Dead Stock",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        "${liquidateStockSlider.roundToInt()}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontFamily = JetBrainsMonoFamily,
                                        color = MaterialTheme.colorScheme.tertiary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Slider(
                                    value = liquidateStockSlider,
                                    onValueChange = { liquidateStockSlider = it },
                                    valueRange = 0f..50f,
                                    modifier = Modifier.testTag("treasury_deadstock_slider")
                                )
                            }
                        }
                    }
                }
            }

            // 4-Bucket Cashflow Waterfall
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, posColors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            if (isSw) "Mgawanyo wa Madai & Malipo (Siku 30)" else "Receivables vs Payables Waterfall",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        snapshot.horizonBuckets.forEach { bucket ->
                            val label = when (bucket.key) {
                                "OVERDUE" -> if (isSw) "Yamechelewa" else "Overdue"
                                "0_7D" -> if (isSw) "Siku 0–7" else "Next 0–7 Days"
                                "8_14D" -> if (isSw) "Siku 8–14" else "Days 8–14"
                                else -> if (isSw) "Siku 15–30" else "Days 15–30"
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(0.32f))
                                Text(
                                    if (effectiveHide) displayMoney(bucket.inflowMinor) else "+${displayMoney(bucket.inflowMinor)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFamily,
                                    color = posColors.success,
                                    modifier = Modifier.weight(0.34f)
                                )
                                Text(
                                    if (effectiveHide) displayMoney(bucket.outflowMinor) else "-${displayMoney(bucket.outflowMinor)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFamily,
                                    color = posColors.warning,
                                    modifier = Modifier.weight(0.34f)
                                )
                            }
                            HorizontalDivider(color = posColors.border.copy(alpha = 0.5f))
                        }
                    }
                }
            }

            // Priority Customer Collections Queue (Vyapar-Killer)
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, posColors.border),
                    modifier = Modifier.fillMaxWidth().testTag("treasury_collections_card")
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    if (isSw) "Kipaumbele cha Ukusanyaji Madeni" else "Priority Collections Queue",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    if (isSw) "Kusanya papo hapo au tuma kikumbusho WhatsApp/SMS" else "Collect cash in 1 tap or send instant payment reminder",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.mutedText
                                )
                            }
                            TextButton(onClick = { onNavigateRoute("CRM_SUPPLY") }) {
                                Text(if (isSw) "Wote" else "View All")
                            }
                        }

                        if (snapshot.collectionQueue.isEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = posColors.successContainer.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = posColors.success)
                                    Text(
                                        if (isSw) "Hakuna madeni ya wateja yanayosubiri sasa." else "Zero overdue customer balances — collections are clean.",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        } else {
                            snapshot.collectionQueue.take(6).forEach { entry ->
                                val c = entry.customer
                                val statusColor = when (entry.creditPosition.status) {
                                    CreditStatus.OVER_LIMIT -> posColors.danger
                                    CreditStatus.NEAR_LIMIT -> posColors.warning
                                    else -> posColors.accentBlue
                                }
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.25f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(c.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                val meta = buildString {
                                                    if (c.phone.isNotBlank()) append(c.phone)
                                                    if (entry.oldestOverdueDays > 0L) {
                                                        if (isNotEmpty()) append(" · ")
                                                        append(if (isSw) "${entry.oldestOverdueDays}d imechelewa" else "${entry.oldestOverdueDays}d overdue")
                                                    }
                                                    if (entry.creditPosition.status == CreditStatus.OVER_LIMIT) {
                                                        if (isNotEmpty()) append(" · ")
                                                        append(if (isSw) "Kikomo kimevuka" else "Over credit limit")
                                                    }
                                                }
                                                if (meta.isNotBlank()) {
                                                    Text(meta, style = MaterialTheme.typography.labelSmall, color = statusColor)
                                                }
                                            }
                                            Text(
                                                displayMoney(c.outstandingBalanceMinor),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontFamily = JetBrainsMonoFamily,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = statusColor
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = { collectTargetCustomer = c },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("treasury_collect_${c.id}"),
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Icon(Icons.Filled.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text(if (isSw) "Kusanya" else "Collect")
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    val bizName = state.activeBusiness?.name ?: "Universal POS"
                                                    val msg = if (isSw) {
                                                        "Habari ${c.name}, huu ni ukumbusho wa kirafiki kutoka $bizName kuhusu salio lako la ${MoneyFormatter.format(c.outstandingBalanceMinor, currency)}. Asante kwa kuendelea kufanya biashara nasi."
                                                    } else {
                                                        "Hello ${c.name}, friendly payment reminder from $bizName for your outstanding balance of ${MoneyFormatter.format(c.outstandingBalanceMinor, currency)}. Thank you for your business!"
                                                    }
                                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                        type = "text/plain"
                                                        putExtra(Intent.EXTRA_TEXT, msg)
                                                    }
                                                    context.startActivity(Intent.createChooser(shareIntent, if (isSw) "Tuma Kikumbusho" else "Send Reminder"))
                                                },
                                                modifier = Modifier.minimumInteractiveComponentSize(),
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(if (isSw) "Kumbusha" else "Remind")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Dead Stock Locked Capital Scanner
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, posColors.border),
                    modifier = Modifier.fillMaxWidth().testTag("treasury_deadstock_card")
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    if (isSw) "Mtaji Uliolala Stoo (Siku 30)" else "Dead Stock Capital Locked (30d)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    if (isSw) {
                                        "Bidhaa zenye stoo bila mauzo ndani ya siku 30 zilizopita"
                                    } else {
                                        "Stocked items with 0 units sold in the last 30 days"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.mutedText
                                )
                            }
                            Surface(shape = RoundedCornerShape(10.dp), color = posColors.warningContainer) {
                                Text(
                                    displayMoney(snapshot.totalDeadStockCapitalMinor),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = posColors.warning,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        if (snapshot.deadStockItems.isEmpty()) {
                            Text(
                                if (isSw) "Vizuri! Hakuna bidhaa iliyolala bila mauzo siku 30." else "Healthy turnover — no idle stocked items over the last 30 days.",
                                style = MaterialTheme.typography.bodySmall,
                                color = posColors.success
                            )
                        } else {
                            snapshot.deadStockItems.take(5).forEach { dead ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(dead.product.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${dead.product.stockQty} ${dead.product.unit} · " + (if (isSw) "Mtaji: " else "Cost locked: ") + displayMoney(dead.lockedCapitalMinor),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = JetBrainsMonoFamily,
                                            color = posColors.mutedText
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { onAddDeadStockToPos(dead.product) },
                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("treasury_sell_dead_${dead.product.sku}")
                                    ) {
                                        Icon(Icons.Filled.AddShoppingCart, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (isSw) "Uza POS" else "Move")
                                    }
                                }
                                HorizontalDivider(color = posColors.border.copy(alpha = 0.4f))
                            }
                        }
                    }
                }
            }
        } else {
            // TAB 1: VAT Liability Estimator & Double-Entry Integrity Proof (TallyPrime-Killer)
            val audit = snapshot.taxAndAudit
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, posColors.border),
                    modifier = Modifier.fillMaxWidth().testTag("treasury_vat_card")
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            if (isSw) "Hesabu ya Kodi / VAT Return" else "VAT Output vs Input Summary",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        AuditMetricRow(
                            if (isSw) "Kodi ya Mauzo (Output VAT)" else "Output VAT Collected (Sales)",
                            displayMoney(audit.outputVatMinor),
                            posColors.warning
                        )
                        AuditMetricRow(
                            if (isSw) "Kodi ya Manunuzi & Matumizi (Input VAT)" else "Input VAT Claimable (Purchases & Expenses)",
                            displayMoney(audit.inputVatMinor),
                            posColors.accentBlue
                        )
                        HorizontalDivider(color = posColors.border)
                        val isPayable = audit.netVatPayableMinor >= 0L
                        AuditMetricRow(
                            if (isPayable) {
                                if (isSw) "VAT Inayopaswa Kulipwa" else "Net VAT Payable"
                            } else {
                                if (isSw) "Salio la Kodi (Credit)" else "Net VAT Input Credit"
                            },
                            displayMoney(abs(audit.netVatPayableMinor)),
                            if (isPayable) posColors.danger else posColors.success,
                            bold = true
                        )
                        TextButton(onClick = { onNavigateRoute("REPORTS:VAT_TAX_SUMMARY") }) {
                            Icon(Icons.Filled.Assessment, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isSw) "Fungua Ripoti Kamili ya VAT" else "Open Full VAT Return Report")
                        }
                    }
                }
            }

            item {
                val balanced = audit.isTrialBalanced && audit.balanceSheet.isBalanced
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, (if (balanced) posColors.success else posColors.danger).copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth().testTag("treasury_double_entry_card")
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(
                                    imageVector = if (balanced) Icons.Filled.CheckCircle else Icons.Filled.WarningAmber,
                                    contentDescription = null,
                                    tint = if (balanced) posColors.success else posColors.danger
                                )
                                Text(
                                    if (isSw) "Uthibitisho wa Double-Entry (Tally)" else "Double-Entry Ledger Integrity",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (balanced) posColors.successContainer else posColors.dangerContainer
                            ) {
                                Text(
                                    text = if (balanced) (if (isSw) "SAWA" else "BALANCED") else (if (isSw) "TOFAUTI" else "VARIANCE"),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (balanced) posColors.success else posColors.danger,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        AuditMetricRow(
                            if (isSw) "Jumla ya Debits (Trial Balance)" else "Total Debits (Trial Balance)",
                            displayMoney(audit.totalDebitsMinor)
                        )
                        AuditMetricRow(
                            if (isSw) "Jumla ya Credits (Trial Balance)" else "Total Credits (Trial Balance)",
                            displayMoney(audit.totalCreditsMinor)
                        )
                        HorizontalDivider(color = posColors.border)
                        AuditMetricRow(
                            if (isSw) "Jumla ya Mali (Assets)" else "Balance Sheet Assets",
                            displayMoney(audit.balanceSheet.totalAssetsMinor)
                        )
                        AuditMetricRow(
                            if (isSw) "Madeni + Mtaji (Liabilities & Equity)" else "Liabilities + Retained Equity",
                            displayMoney(audit.balanceSheet.totalLiabilitiesAndEquityMinor)
                        )
                        AuditMetricRow(
                            if (isSw) "Malipo Yasiyopatanishwa" else "Unreconciled Payments",
                            "${audit.pendingClearingPaymentsCount} (${displayMoney(audit.pendingClearingAmountMinor)})",
                            if (audit.pendingClearingPaymentsCount > 0) posColors.warning else posColors.success
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onNavigateRoute("REPORTS:TRIAL_BALANCE") },
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                            ) {
                                Text(if (isSw) "Trial Balance" else "Trial Balance", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { onNavigateRoute("REPORTS:BALANCE_SHEET") },
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                            ) {
                                Text(if (isSw) "Mizania" else "Balance Sheet", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }

    collectTargetCustomer?.let { target ->
        QuickCollectCustomerDialog(
            customer = target,
            currency = currency,
            isSw = isSw,
            onDismiss = { collectTargetCustomer = null },
            onSubmit = { amountMinor, method, notes ->
                onCollectCustomerPayment(target, amountMinor, method, notes)
                collectTargetCustomer = null
            }
        )
    }
}

@Composable
private fun LiquidityTrajectoryChart(
    seriesMinor: List<Long>,
    positiveColor: Color,
    warningColor: Color,
    gridColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        if (seriesMinor.size < 2) return@Canvas
        val minVal = minOf(0L, seriesMinor.minOrNull() ?: 0L).toFloat()
        val maxVal = maxOf(1L, seriesMinor.maxOrNull() ?: 1L).toFloat()
        val span = (maxVal - minVal).coerceAtLeast(1f)

        fun yFor(value: Float): Float {
            val norm = (value - minVal) / span
            return size.height * (1f - norm)
        }

        // Zero danger threshold dashed line
        val zeroY = yFor(0f)
        drawLine(
            color = warningColor.copy(alpha = 0.55f),
            start = Offset(0f, zeroY),
            end = Offset(size.width, zeroY),
            strokeWidth = 1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
        )

        // Subtle horizontal grid lines
        listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
            val y = size.height * frac
            drawLine(color = gridColor.copy(alpha = 0.4f), start = Offset(0f, y), end = Offset(size.width, y), strokeWidth = 1.dp.toPx())
        }

        val stepX = size.width / (seriesMinor.size - 1).coerceAtLeast(1).toFloat()
        val linePath = Path()
        val fillPath = Path()
        seriesMinor.forEachIndexed { idx, value ->
            val x = idx * stepX
            val y = yFor(value.toFloat())
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(size.width, size.height)
        fillPath.close()

        val endColor = if ((seriesMinor.lastOrNull() ?: 0L) >= 0L) positiveColor else warningColor
        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                listOf(endColor.copy(alpha = 0.28f), endColor.copy(alpha = 0.02f))
            )
        )
        drawPath(
            path = linePath,
            color = endColor,
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Start and end marker dots
        drawCircle(color = endColor, radius = 4.5.dp.toPx(), center = Offset(0f, yFor(seriesMinor.first().toFloat())))
        drawCircle(color = endColor, radius = 5.5.dp.toPx(), center = Offset(size.width, yFor(seriesMinor.last().toFloat())))
    }
}

@Composable
private fun LiquidityMiniChip(label: String, value: String) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.labelMedium, fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun AuditMetricRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    bold: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        Text(
            value,
            style = MaterialTheme.typography.labelLarge,
            fontFamily = JetBrainsMonoFamily,
            fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = valueColor
        )
    }
}

@Composable
private fun QuickCollectCustomerDialog(
    customer: Customer,
    currency: String,
    isSw: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (amountMinor: Long, method: String, notes: String) -> Unit
) {
    var amountStr by remember(customer.id) {
        mutableStateOf(MoneyFormatter.minorToPlainInput(customer.outstandingBalanceMinor, currency))
    }
    var method by remember { mutableStateOf("CASH") }
    var notes by remember { mutableStateOf("Collection from Treasury Command") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (isSw) "Kusanya Malipo: ${customer.name}" else "Collect Payment: ${customer.name}",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    (if (isSw) "Salio la sasa: " else "Current balance: ") +
                        MoneyFormatter.format(customer.outstandingBalanceMinor, currency),
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it },
                    label = { Text(if (isSw) "Kiasi ($currency)" else "Amount ($currency)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("treasury_collect_amount_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("CASH", "MOBILE_MONEY", "BANK").forEach { m ->
                        FilterChip(
                            selected = method == m,
                            onClick = { method = m },
                            label = { Text(m.replace('_', ' '), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(if (isSw) "Maelezo" else "Reference / Note") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val amtMinor = MoneyFormatter.parseInputToMinor(amountStr, currency)
            Button(
                enabled = amtMinor > 0L,
                onClick = { onSubmit(amtMinor, method, notes.trim()) },
                modifier = Modifier.testTag("treasury_collect_confirm_button")
            ) {
                Text(if (isSw) "Rekodi Malipo" else "Post Receipt")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isSw) "Ghairi" else "Cancel") }
        }
    )
}

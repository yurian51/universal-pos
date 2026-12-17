package space.altavox.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.altavox.domain.finance.DashboardDisplayHelper
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.finance.MpesaBusinessEngine
import space.altavox.domain.model.BankAccount
import space.altavox.domain.model.BusinessVaultGoal
import space.altavox.domain.model.PosPermission
import space.altavox.ui.BusinessSuiteUiState
import space.altavox.ui.PosUiState
import space.altavox.ui.PosViewModel
import space.altavox.ui.components.ClearSearchIconButton
import space.altavox.ui.components.PosPageHeader
import space.altavox.ui.components.PosStatusBadge
import space.altavox.ui.components.PrivacyBalanceToggleButton
import space.altavox.ui.screens.engines.QrMatrixCanvas
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors
import java.util.Calendar
import java.util.TimeZone

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun MpesaBusinessHubScreen(
    state: PosUiState,
    suiteState: BusinessSuiteUiState,
    viewModel: PosViewModel,
    onNavigateRoute: (String) -> Unit,
    hideAmounts: Boolean = false,
    onToggleHideAmounts: ((Boolean) -> Unit)? = null
) {
    val sw = state.language == "sw"
    val posColors = LocalPosColors.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current
    val biz = state.activeBusiness
    val currency = biz?.currency ?: "TZS"
    var localHideOverride by remember(hideAmounts) { mutableStateOf<Boolean?>(null) }
    val effectiveHide = localHideOverride ?: hideAmounts
    fun maskMoney(minor: Long): String = DashboardDisplayHelper.maskIfHidden(MoneyFormatter.format(minor, currency), effectiveHide)

    var selectedTab by remember { mutableIntStateOf(0) }
    var qrAmountInput by remember { mutableStateOf("") }
    var smsInput by remember { mutableStateOf("") }

    var showEditLipaDialog by remember { mutableStateOf(false) }
    var showCreateVaultDialog by remember { mutableStateOf(false) }
    var prefillVaultCategory by remember { mutableStateOf("TAX_RESERVE") }
    var prefillVaultTargetMinor by remember { mutableStateOf(0L) }
    var vaultActionGoal by remember { mutableStateOf<Pair<BusinessVaultGoal, Boolean>?>(null) } // goal, isWithdraw
    var showContraDialog by remember { mutableStateOf(false) }
    var showAddFloatAccountDialog by remember { mutableStateOf(false) }

    val todayStartEpochSec = remember(biz?.timezone) {
        val tz = runCatching { TimeZone.getTimeZone(biz?.timezone?.ifBlank { "Africa/Dar_es_Salaam" }) }
            .getOrDefault(TimeZone.getDefault())
        Calendar.getInstance(tz).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis / 1000L
    }

    val hubSummary = remember(
        state.payments,
        suiteState.bankAccounts,
        state.sales,
        suiteState.vaultGoals,
        todayStartEpochSec
    ) {
        MpesaBusinessEngine.summarizeHub(
            payments = state.payments,
            bankAccounts = suiteState.bankAccounts,
            sales = state.sales,
            vaultGoals = suiteState.vaultGoals,
            todayStartEpochSec = todayStartEpochSec
        )
    }

    val parsedSms = remember(smsInput, currency) {
        MpesaBusinessEngine.parseConfirmationSms(smsInput, currency)
    }
    val matchedPendingPayments = remember(parsedSms, state.payments) {
        if (parsedSms != null) {
            MpesaBusinessEngine.matchPendingPayments(parsedSms, state.payments)
        } else {
            state.payments.filter {
                it.status == "PENDING_VERIFICATION" || it.status == "RECONCILIATION_REQUIRED"
            }
        }
    }

    val canEditSettings = state.hasPermission(PosPermission.MANAGE_SETTINGS)
    val canReconcileOrFinance = state.hasPermission(PosPermission.ACCESS_FINANCIALS) ||
        state.hasPermission(PosPermission.MANAGE_ACCOUNTING)

    val qrAmountMinor = MoneyFormatter.parseInputToMinor(qrAmountInput, currency)
    val lipaQrPayload = remember(biz, qrAmountMinor) {
        MpesaBusinessEngine.buildLipaQrPayload(biz, qrAmountMinor)
    }

    fun launchDialer(ussdCode: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse(MpesaBusinessEngine.buildDialerUriString(ussdCode)))
            context.startActivity(intent)
        }.onFailure {
            viewModel.notify(if (sw) "Haiwezekani kufungua simu kwa USSD" else "No phone dialer available")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("mpesa_business_hub_screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PosPageHeader(
            title = if (sw) "Kituo cha M-Pesa Biashara" else "M-Pesa Merchant Hub",
            subtitle = if (sw) {
                "Lipa Namba QR, Uhakiki wa SMS, Kibubu cha Kodi/Kodi ya Nyumba & Wakala Float"
            } else {
                "Lipa Namba QR, SMS Reconciler, Business Vaults (Tax/Rent) & Float Contra"
            },
            actions = {
                PrivacyBalanceToggleButton(
                    hidden = effectiveHide,
                    isSw = sw,
                    onToggle = {
                        val next = !effectiveHide
                        localHideOverride = next
                        onToggleHideAmounts?.invoke(next)
                    },
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    tag = "mpesa_privacy_toggle_button"
                )
                if (canEditSettings && biz != null) {
                    FilledTonalButton(
                        onClick = { showEditLipaDialog = true },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("edit_lipa_settings_button")
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (sw) "Lipa Namba" else "Lipa Setup")
                    }
                }
            }
        )

        SecondaryScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 0.dp) {
            Tab(
                selected = selectedTab == 0,
                onClick = {
                    if (selectedTab != 0) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    selectedTab = 0
                },
                modifier = Modifier.testTag("mpesa_tab_collect"),
                text = { Text(if (sw) "Pokea & QR" else "Collect & QR") }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = {
                    if (selectedTab != 1) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    selectedTab = 1
                },
                modifier = Modifier.testTag("mpesa_tab_reconcile"),
                text = {
                    val pendingLabel = if (hubSummary.pendingReconciliationCount > 0) " (${hubSummary.pendingReconciliationCount})" else ""
                    Text((if (sw) "Hakiki SMS" else "SMS Reconcile") + pendingLabel)
                }
            )
            Tab(
                selected = selectedTab == 2,
                onClick = {
                    if (selectedTab != 2) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    selectedTab = 2
                },
                modifier = Modifier.testTag("mpesa_tab_vaults"),
                text = { Text(if (sw) "Kibubu (Vault)" else "PesaLock Vaults") }
            )
            Tab(
                selected = selectedTab == 3,
                onClick = {
                    if (selectedTab != 3) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    selectedTab = 3
                },
                modifier = Modifier.testTag("mpesa_tab_float"),
                text = { Text(if (sw) "Float & USSD" else "Float & USSD") }
            )
        }

        PullToRefreshBox(
            isRefreshing = state.isDashboardRefreshing,
            onRefresh = { viewModel.refreshDashboardFromFirestore() },
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Quick Actions Strip (always handy across tabs)
            item {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    maxItemsInEachRow = 3
                ) {
                    MpesaQuickActionTile(
                        title = if (sw) "Onyesha QR" else "Lipa QR",
                        icon = Icons.Filled.QrCode2,
                        accent = posColors.success,
                        container = posColors.successContainer,
                        onClick = { selectedTab = 0 },
                        tag = "mpesa_quick_qr",
                        modifier = Modifier.weight(1f)
                    )
                    MpesaQuickActionTile(
                        title = if (sw) "Hakiki SMS" else "Verify SMS",
                        icon = Icons.Filled.Sms,
                        accent = posColors.accentBlue,
                        container = posColors.accentBlueContainer,
                        onClick = { selectedTab = 1 },
                        tag = "mpesa_quick_sms",
                        modifier = Modifier.weight(1f)
                    )
                    MpesaQuickActionTile(
                        title = if (sw) "Kibubu" else "Lockbox",
                        icon = Icons.Filled.Savings,
                        accent = MaterialTheme.colorScheme.primary,
                        container = MaterialTheme.colorScheme.primaryContainer,
                        onClick = { selectedTab = 2 },
                        tag = "mpesa_quick_vault",
                        modifier = Modifier.weight(1f)
                    )
                    MpesaQuickActionTile(
                        title = if (sw) "Hamisha Float" else "Float <-> Cash",
                        icon = Icons.Filled.SwapHoriz,
                        accent = posColors.warning,
                        container = posColors.warningContainer,
                        onClick = {
                            if (suiteState.bankAccounts.isNotEmpty()) showContraDialog = true
                            else selectedTab = 3
                        },
                        tag = "mpesa_quick_contra",
                        modifier = Modifier.weight(1f)
                    )
                    MpesaQuickActionTile(
                        title = if (sw) "Lipa Msambazaji" else "Pay Supplier",
                        icon = Icons.AutoMirrored.Filled.Send,
                        accent = MaterialTheme.colorScheme.tertiary,
                        container = MaterialTheme.colorScheme.tertiaryContainer,
                        onClick = { onNavigateRoute("FINANCE:PAYMENT_OUT") },
                        tag = "mpesa_quick_pay_supplier",
                        modifier = Modifier.weight(1f)
                    )
                    MpesaQuickActionTile(
                        title = if (sw) "Piga *150*00#" else "USSD *150*00#",
                        icon = Icons.Filled.Dialpad,
                        accent = posColors.success,
                        container = MaterialTheme.colorScheme.surfaceVariant,
                        onClick = { launchDialer("*150*00#") },
                        tag = "mpesa_quick_ussd",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            when (selectedTab) {
                0 -> {
                    // Merchant Counter Lipa Namba & QR Card
                    item {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            border = BorderStroke(1.dp, posColors.success.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth().testTag("mpesa_lipa_counter_card")
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(
                                        Brush.linearGradient(
                                            listOf(
                                                posColors.successContainer,
                                                MaterialTheme.colorScheme.surface
                                            )
                                        )
                                    )
                                    .padding(18.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            PosStatusBadge(
                                                label = biz?.lipaNetwork ?: "MPESA",
                                                foreground = posColors.success,
                                                container = MaterialTheme.colorScheme.surface
                                            )
                                            Spacer(Modifier.height(6.dp))
                                            Text(
                                                text = biz?.lipaNumber?.takeIf { it.isNotBlank() }
                                                    ?: if (sw) "Weka Lipa Namba" else "Set Merchant Lipa Namba",
                                                style = MaterialTheme.typography.headlineSmall,
                                                fontFamily = JetBrainsMonoFamily,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                            Text(
                                                text = biz?.lipaAccountName?.ifBlank { biz.name } ?: (biz?.name ?: "Business Account"),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (!biz?.paybillNumber.isNullOrBlank()) {
                                                Text(
                                                    text = "Paybill: ${biz?.paybillNumber}" +
                                                        if (biz?.paybillAccount?.isNotBlank() == true) " • Acc: ${biz.paybillAccount}" else "",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontFamily = JetBrainsMonoFamily,
                                                    color = posColors.mutedText
                                                )
                                            }
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(1.dp, posColors.border),
                                            modifier = Modifier.padding(start = 10.dp)
                                        ) {
                                            Box(Modifier.padding(8.dp)) {
                                                QrMatrixCanvas(content = lipaQrPayload, sizeDp = 112.dp)
                                            }
                                        }
                                    }

                                    OutlinedTextField(
                                        value = qrAmountInput,
                                        onValueChange = { qrAmountInput = it.filter { ch -> ch.isDigit() || ch == '.' } },
                                        label = { Text(if (sw) "Kiasi kwenye QR (hiari, $currency)" else "Optional QR request amount ($currency)") },
                                        trailingIcon = {
                                            ClearSearchIconButton(qrAmountInput, sw, { qrAmountInput = "" }, "mpesa_qr_amount_clear")
                                        },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.fillMaxWidth().testTag("mpesa_qr_amount_input")
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                val copyVal = biz?.lipaNumber?.takeIf { it.isNotBlank() }
                                                    ?: biz?.paybillNumber.orEmpty()
                                                if (copyVal.isNotBlank()) {
                                                    clipboard.setText(AnnotatedString(copyVal))
                                                    viewModel.notify(if (sw) "Namba imenakiliwa: $copyVal" else "Copied number: $copyVal")
                                                } else {
                                                    showEditLipaDialog = true
                                                }
                                            },
                                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("copy_lipa_number_button")
                                        ) {
                                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(if (sw) "Nakili Namba" else "Copy Lipa")
                                        }
                                        Button(
                                            onClick = { onNavigateRoute("POS") },
                                            colors = ButtonDefaults.buttonColors(containerColor = posColors.success),
                                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("mpesa_open_pos_checkout")
                                        ) {
                                            Icon(Icons.Filled.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(if (sw) "Fungua POS" else "Open POS")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Live Mobile Money Collections Summary
                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            HubMetricTile(
                                title = if (sw) "Leo (Imethibitishwa)" else "Today Confirmed",
                                value = maskMoney(hubSummary.todayConfirmedMinor),
                                accent = posColors.success,
                                modifier = Modifier.weight(1f)
                            )
                            HubMetricTile(
                                title = if (sw) "Inasubiri Uhakiki" else "Pending Verify",
                                value = maskMoney(hubSummary.pendingReconciliationMinor),
                                accent = if (hubSummary.pendingReconciliationCount > 0) posColors.warning else posColors.mutedText,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    if (hubSummary.methodBreakdowns.isEmpty()) {
                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            ) {
                                Text(
                                    text = if (sw) {
                                        "Bado hakuna malipo ya simu yaliyorekodiwa. Chagua M-Pesa, Mixx, Airtel au HaloPesa kwenye POS Checkout."
                                    } else {
                                        "No mobile-money collections recorded yet. Select M-Pesa, Mixx, Airtel, or HaloPesa during POS checkout."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = posColors.mutedText,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        items(hubSummary.methodBreakdowns, key = { it.methodCode }) { row ->
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, posColors.border),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(row.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = if (sw) {
                                                "${row.confirmedCount} zilizothibitishwa • ${row.pendingCount} zinasubiri"
                                            } else {
                                                "${row.confirmedCount} confirmed • ${row.pendingCount} pending"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = posColors.mutedText
                                        )
                                    }
                                    Text(
                                        text = maskMoney(row.confirmedTotalMinor),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = posColors.success
                                    )
                                }
                            }
                        }
                    }
                }

                1 -> {
                    // SMS Confirmation Parser & Payment Reconciler
                    item {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, posColors.border),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    if (sw) "Bandika Ujumbe wa Uthibitisho (SMS)" else "Paste M-Pesa / Mobile Money Confirmation SMS",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    if (sw) {
                                        "Mfumo utatambua Namba ya Muamala (Ref) na kiasi, kisha kukusaidia kuhakiki malipo yanayosubiri kwa mikono."
                                    } else {
                                        "Extracts the transaction code and amount, then surfaces matching pending POS payments for manual verification."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = posColors.mutedText
                                )
                                OutlinedTextField(
                                    value = smsInput,
                                    onValueChange = { smsInput = it.take(500) },
                                    label = { Text(if (sw) "Mfano: SJK48F91AB Confirmed. Tsh25,000.00..." else "e.g. SJK48F91AB Confirmed. Tsh25,000.00 received from...") },
                                    trailingIcon = {
                                        ClearSearchIconButton(smsInput, sw, { smsInput = "" }, "mpesa_sms_clear")
                                    },
                                    minLines = 3,
                                    maxLines = 5,
                                    modifier = Modifier.fillMaxWidth().testTag("mpesa_sms_paste_input")
                                )
                                if (parsedSms != null) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = posColors.successContainer.copy(alpha = 0.7f),
                                        border = BorderStroke(1.dp, posColors.success.copy(alpha = 0.35f))
                                    ) {
                                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(
                                                "Ref: ${parsedSms.referenceCode.ifBlank { "—" }} • ${parsedSms.operator.displayName}",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontFamily = JetBrainsMonoFamily,
                                                fontWeight = FontWeight.Bold,
                                                color = posColors.success
                                            )
                                            if (parsedSms.amountMinor > 0L) {
                                                Text(
                                                    (if (sw) "Kiasi: " else "Amount: ") + maskMoney(parsedSms.amountMinor),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontFamily = JetBrainsMonoFamily
                                                )
                                            }
                                            if (parsedSms.senderInfo.isNotBlank()) {
                                                Text(
                                                    (if (sw) "Mtumaji: " else "Sender: ") + parsedSms.senderInfo,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = posColors.mutedText
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (matchedPendingPayments.isEmpty()) {
                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = posColors.successContainer.copy(alpha = 0.45f))
                            ) {
                                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = posColors.success)
                                    Text(
                                        if (sw) "Hakuna malipo ya simu yanayosubiri uhakiki." else "No pending mobile-money payments require reconciliation.",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    } else {
                        items(matchedPendingPayments, key = { it.id }) { pay ->
                            val isExactRefMatch = parsedSms?.referenceCode?.isNotBlank() == true &&
                                pay.providerTxId.equals(parsedSms.referenceCode, ignoreCase = true)
                            val isAmountMatch = parsedSms != null && parsedSms.amountMinor == pay.amountMinor
                            val suggestedRef = parsedSms?.referenceCode?.takeIf { it.isNotBlank() } ?: pay.providerTxId

                            Card(
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (isExactRefMatch || isAmountMatch) posColors.success else posColors.warning.copy(alpha = 0.5f)
                                ),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("${pay.method} • ${maskMoney(pay.amountMinor)}", style = MaterialTheme.typography.titleSmall, fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold)
                                        PosStatusBadge(
                                            label = if (isExactRefMatch) "REF MATCH" else if (isAmountMatch) "AMOUNT MATCH" else pay.status,
                                            foreground = if (isExactRefMatch || isAmountMatch) posColors.success else posColors.warning,
                                            container = if (isExactRefMatch || isAmountMatch) posColors.successContainer else posColors.warningContainer
                                        )
                                    }
                                    if (pay.providerTxId.isNotBlank()) {
                                        Text("Recorded Ref: ${pay.providerTxId}", style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFamily, color = posColors.mutedText)
                                    }
                                    if (canReconcileOrFinance) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(
                                                onClick = { viewModel.reconcilePayment(pay, "FAILED", suggestedRef.ifBlank { "FAILED" }) },
                                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                                            ) {
                                                Text(if (sw) "Kataa" else "Mark Failed", color = posColors.danger)
                                            }
                                            Button(
                                                enabled = suggestedRef.isNotBlank(),
                                                onClick = { viewModel.reconcilePayment(pay, "CONFIRMED", suggestedRef) },
                                                colors = ButtonDefaults.buttonColors(containerColor = posColors.success),
                                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("confirm_sms_reconcile_${pay.id}")
                                            ) {
                                                Text(if (sw) "Thibitisha" else "Verify & Confirm")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    // PesaLock Business Vaults (Tax Reserve, Restock, Rent Lockbox)
                    item {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f))
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    if (sw) "Akiba ya Kodi ya TRA (VAT Reserve)" else "Automated TRA VAT & Tax Reserve Insight",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    if (sw) {
                                        "Kodi iliyokusanywa: ${maskMoney(hubSummary.taxCollectedMinor)} • Imehifadhiwa kwenye kibubu: ${maskMoney(hubSummary.taxVaultSavedMinor)}"
                                    } else {
                                        "VAT collected on sales: ${maskMoney(hubSummary.taxCollectedMinor)} • Reserved in Tax Vaults: ${maskMoney(hubSummary.taxVaultSavedMinor)}"
                                    },
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (canReconcileOrFinance) {
                                        Button(
                                            onClick = {
                                                prefillVaultCategory = "TAX_RESERVE"
                                                prefillVaultTargetMinor = hubSummary.taxCollectedMinor.coerceAtLeast(100_000L)
                                                showCreateVaultDialog = true
                                            },
                                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("create_vault_goal_button")
                                        ) {
                                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(if (sw) "Kibubu Kipya" else "New Vault Goal")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (suiteState.vaultGoals.isEmpty()) {
                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            ) {
                                Text(
                                    text = if (sw) {
                                        "Tenga fedha za kodi ya TRA, kodi ya pango, au mzigo mpya wa stoo kwenye kibubu maalum cha biashara."
                                    } else {
                                        "Ring-fence funds for TRA VAT, shop rent, supplier restocking, or staff payroll just like M-Pesa Lockbox."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = posColors.mutedText,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        items(suiteState.vaultGoals, key = { it.id }) { goal ->
                            val progress = if (goal.targetAmountMinor > 0L) {
                                (goal.savedAmountMinor.toFloat() / goal.targetAmountMinor.toFloat()).coerceIn(0f, 1f)
                            } else 1f
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, posColors.border),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                modifier = Modifier.testTag("vault_goal_card_${goal.id}")
                            ) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                if (goal.lockedUntilGoal && goal.status == "ACTIVE") {
                                                    Icon(Icons.Filled.Lock, contentDescription = "Locked until target reached", tint = posColors.warning, modifier = Modifier.size(16.dp))
                                                }
                                                Text(goal.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            }
                                            Text(
                                                "${goal.category} • ${(progress * 100).toInt()}%" +
                                                    if (goal.unlockDateIso.isNotBlank()) " • Unlock ${goal.unlockDateIso}" else "",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = posColors.mutedText
                                            )
                                        }
                                        PosStatusBadge(
                                            label = goal.status,
                                            foreground = if (goal.status == "COMPLETED") posColors.success else posColors.accentBlue,
                                            container = if (goal.status == "COMPLETED") posColors.successContainer else posColors.accentBlueContainer
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { progress },
                                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                                    )
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(
                                            maskMoney(goal.savedAmountMinor),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontFamily = JetBrainsMonoFamily,
                                            fontWeight = FontWeight.Bold,
                                            color = posColors.success
                                        )
                                        Text(
                                            "/ ${maskMoney(goal.targetAmountMinor)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontFamily = JetBrainsMonoFamily,
                                            color = posColors.mutedText
                                        )
                                    }
                                    if (canReconcileOrFinance) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(
                                                enabled = goal.savedAmountMinor > 0L,
                                                onClick = { vaultActionGoal = goal to true },
                                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                                            ) {
                                                Text(if (sw) "Toa Fedha" else "Withdraw")
                                            }
                                            Button(
                                                onClick = { vaultActionGoal = goal to false },
                                                colors = ButtonDefaults.buttonColors(containerColor = posColors.success),
                                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("deposit_vault_${goal.id}")
                                            ) {
                                                Text(if (sw) "Weka Akiba" else "Deposit")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                3 -> {
                    // Wakala / Mobile Float & USSD Dialer
                    item {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, posColors.border),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column {
                                        Text(
                                            if (sw) "Salio la Wakala / Mobile Float" else "Mobile Money Float & Till Balance",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            maskMoney(hubSummary.totalFloatBalanceMinor),
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontFamily = JetBrainsMonoFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = posColors.success
                                        )
                                    }
                                    Icon(Icons.Filled.AccountBalanceWallet, contentDescription = null, tint = posColors.success, modifier = Modifier.size(32.dp))
                                }

                                val floatTarget = biz?.mobileMoneyFloatTargetMinor ?: 0L
                                if (floatTarget > 0L) {
                                    val floatRatio = (hubSummary.totalFloatBalanceMinor.toFloat() / floatTarget.toFloat()).coerceIn(0f, 1f)
                                    LinearProgressIndicator(
                                        progress = { floatRatio },
                                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                                    )
                                    Text(
                                        (if (sw) "Lengo la Float: " else "Float Target: ") +
                                            maskMoney(floatTarget) +
                                            " (${(floatRatio * 100).toInt()}%)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = posColors.mutedText
                                    )
                                }

                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (canReconcileOrFinance) {
                                        OutlinedButton(
                                            onClick = { showAddFloatAccountDialog = true },
                                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("add_mpesa_float_account_button")
                                        ) {
                                            Text(if (sw) "+ Akaunti ya Float" else "+ Add Float Till")
                                        }
                                        Button(
                                            enabled = suiteState.bankAccounts.isNotEmpty(),
                                            onClick = { showContraDialog = true },
                                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("open_float_contra_button")
                                        ) {
                                            Text(if (sw) "Cash <-> Float" else "Cash <-> Float")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    items(hubSummary.floatAccounts, key = { it.id }) { acc ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, posColors.border),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(acc.accountName.ifBlank { acc.bankName }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text("${acc.bankName} • ${acc.accountNumber}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                }
                                Text(
                                    maskMoney(acc.balanceMinor),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    item {
                        Text(
                            if (sw) "Njia za Haraka za USSD (Hufungua Kipiga Simu)" else "Quick Operator USSD Dialer (Opens System Dialer)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    items(MpesaBusinessEngine.DEFAULT_USSD_SHORTCUTS, key = { it.id }) { shortcut ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, posColors.border),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { launchDialer(shortcut.ussdCode) }
                                .testTag("ussd_shortcut_${shortcut.id}")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(shortcut.networkName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(if (sw) shortcut.descriptionSw else shortcut.descriptionEn, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = posColors.successContainer
                                ) {
                                    Text(
                                        text = shortcut.ussdCode,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = posColors.success,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }

    if (showEditLipaDialog && biz != null) {
        EditLipaSettingsDialog(
            business = biz,
            currency = currency,
            isSw = sw,
            onDismiss = { showEditLipaDialog = false },
            onSave = { updated ->
                viewModel.updateBusinessSettings(updated)
                showEditLipaDialog = false
            }
        )
    }

    if (showCreateVaultDialog) {
        CreateVaultGoalDialog(
            currency = currency,
            isSw = sw,
            defaultCategory = prefillVaultCategory,
            defaultTargetMinor = prefillVaultTargetMinor,
            onDismiss = { showCreateVaultDialog = false },
            onSave = { goal ->
                viewModel.suite.saveVaultGoal(goal)
                showCreateVaultDialog = false
            }
        )
    }

    vaultActionGoal?.let { (goal, isWithdraw) ->
        VaultBalanceActionDialog(
            goal = goal,
            isWithdraw = isWithdraw,
            currency = currency,
            isSw = sw,
            onDismiss = { vaultActionGoal = null },
            onSubmit = { amountMinor, method, forceUnlock ->
                if (isWithdraw) {
                    viewModel.suite.withdrawFromVaultGoal(goal.id, amountMinor, method, forceUnlock)
                } else {
                    viewModel.suite.depositToVaultGoal(goal.id, amountMinor, method)
                }
                vaultActionGoal = null
            }
        )
    }

    if (showContraDialog && suiteState.bankAccounts.isNotEmpty()) {
        MpesaContraTransferDialog(
            accounts = suiteState.bankAccounts,
            currency = currency,
            isSw = sw,
            onDismiss = { showContraDialog = false },
            onTransfer = { acc, fromCashToBank, amountMinor ->
                viewModel.suite.recordContraTransfer(acc, fromCashToBank, amountMinor)
                showContraDialog = false
            }
        )
    }

    if (showAddFloatAccountDialog) {
        AddFloatTillAccountDialog(
            currency = currency,
            isSw = sw,
            onDismiss = { showAddFloatAccountDialog = false },
            onSave = { account: BankAccount ->
                viewModel.suite.saveBankAccount(account)
                showAddFloatAccountDialog = false
            }
        )
    }
}

@Composable
private fun MpesaQuickActionTile(
    title: String,
    icon: ImageVector,
    accent: androidx.compose.ui.graphics.Color,
    container: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = container.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
        modifier = modifier.minimumInteractiveComponentSize().testTag(tag)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = title, tint = accent, modifier = Modifier.size(20.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HubMetricTile(
    title: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    val posColors = LocalPosColors.current
    Card(
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, posColors.border),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

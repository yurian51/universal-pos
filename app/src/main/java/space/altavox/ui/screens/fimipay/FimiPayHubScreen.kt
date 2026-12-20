package space.altavox.ui.screens.fimipay

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import space.altavox.data.local.FimiPayTransactionEntity
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.finance.fimipay.FimiPayAnalyticsEngine
import space.altavox.domain.finance.fimipay.FimiPayCapabilityMatrix
import space.altavox.domain.finance.fimipay.FimiPayTransactionStatus
import space.altavox.domain.model.PosPermission
import space.altavox.ui.PosUiState
import space.altavox.ui.components.UniversalActionItem
import space.altavox.ui.components.UniversalActionMenu
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FimiPayHubScreen(
    posState: PosUiState,
    initialTab: Int = 0,
    onConsumeInitialTab: () -> Unit = {},
    viewModel: FimiPayViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val businessId = posState.activeBusiness?.id.orEmpty()
    val branchId = posState.activeBranch?.id ?: "main"
    val currency = uiState.config?.defaultCurrency ?: posState.activeBusiness?.currency ?: "TZS"
    val actorUid = posState.activeMember?.userId.orEmpty().ifBlank { "unknown" }
    val actorRole = posState.activeMember?.role?.ifBlank { "CASHIER" } ?: "CASHIER"
    val isSwahili = posState.language == "sw"

    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 4)) }
    var inspectingTx by remember { mutableStateOf<FimiPayTransactionEntity?>(null) }
    var txSearchQuery by remember { mutableStateOf("") }
    var txStatusFilter by remember { mutableStateOf("ALL") }
    val clipboard = LocalClipboardManager.current

    val analytics = remember(uiState.transactions, uiState.settlements) {
        FimiPayAnalyticsEngine.compute(uiState.transactions, uiState.settlements)
    }

    val filteredTransactions = remember(uiState.transactions, txSearchQuery, txStatusFilter) {
        val q = txSearchQuery.trim()
        uiState.transactions.filter { tx ->
            val st = FimiPayTransactionStatus.fromWire(tx.status)
            val statusOk = when (txStatusFilter) {
                "SUCCEEDED" -> st == FimiPayTransactionStatus.SUCCEEDED
                "PENDING" -> st == FimiPayTransactionStatus.DRAFT || st.needsPolling
                "REVIEW" -> st == FimiPayTransactionStatus.REQUIRES_REVIEW
                "FAILED" -> st in setOf(
                    FimiPayTransactionStatus.FAILED,
                    FimiPayTransactionStatus.CANCELLED,
                    FimiPayTransactionStatus.EXPIRED
                )
                "REFUNDED" -> st in setOf(
                    FimiPayTransactionStatus.PARTIALLY_REFUNDED,
                    FimiPayTransactionStatus.REFUNDED
                )
                else -> true
            }
            val queryOk = q.isBlank() ||
                tx.internalReference.contains(q, ignoreCase = true) ||
                tx.providerReference.contains(q, ignoreCase = true) ||
                tx.customerName.contains(q, ignoreCase = true) ||
                tx.channel.contains(q, ignoreCase = true)
            statusOk && queryOk
        }
    }

    LaunchedEffect(businessId) {
        if (businessId.isNotBlank()) viewModel.bindBusiness(businessId)
    }
    LaunchedEffect(initialTab) {
        if (initialTab != 0) onConsumeInitialTab()
    }

    val tabs = if (isSwahili) {
        listOf("Muhtasari", "Miamala", "Malipo Mapya", "Ulinganisho", "Mipangilio")
    } else {
        listOf("Overview", "Transactions", "New Payment", "Reconcile", "Settings")
    }
    val canInitiate = posState.hasPermission(PosPermission.FIMIPAY_INITIATE_PAYMENT)
    val canVerify = posState.hasPermission(PosPermission.FIMIPAY_VERIFY_TRANSACTION)
    val canRefund = posState.hasPermission(PosPermission.FIMIPAY_APPROVE_REFUND)
    val canSettlements = posState.hasPermission(PosPermission.FIMIPAY_MANAGE_SETTLEMENTS)
    val canExport = posState.hasPermission(PosPermission.FIMIPAY_EXPORT_AUDIT)
    val canSettings = posState.hasPermission(PosPermission.FIMIPAY_MANAGE_SETTINGS)

    Column(modifier = Modifier.fillMaxSize()) {
        SecondaryScrollableTabRow(selectedTabIndex = selectedTab) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(title) },
                    modifier = Modifier.testTag("fimipay_tab_$idx")
                )
            }
        }
        if (uiState.isBusy) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        uiState.statusMessage?.let { msg ->
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    IconButton(onClick = viewModel::clearBanner) {
                        Icon(Icons.Filled.Close, contentDescription = "Dismiss message")
                    }
                }
            }
        }
        uiState.errorMessage?.let { msg ->
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(msg, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    IconButton(onClick = viewModel::clearBanner) {
                        Icon(Icons.Filled.Close, contentDescription = "Dismiss error")
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (selectedTab) {
                0 -> {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.Payments, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text("FimiPay Payment Gateway", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            Text(
                                "Mode: ${(uiState.config?.environment ?: "sandbox").uppercase()}  •  Status: ${if (uiState.config?.enabled == true) "Enabled" else "Not Enabled"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = LocalPosColors.current.mutedText
                            )
                            Text(
                                "Verified Collected: ${MoneyFormatter.format(uiState.summary.collectedMinor, currency)}",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Clearing Balance (1022): ${MoneyFormatter.format(uiState.summary.clearingBalanceMinor, currency)}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SummaryMiniCard(if (isSwahili) "Imefanikiwa" else "Succeeded", uiState.summary.succeededCount.toString(), Modifier.weight(1f))
                        SummaryMiniCard(if (isSwahili) "Inasubiri" else "Pending", uiState.summary.pendingCount.toString(), Modifier.weight(1f))
                        SummaryMiniCard(if (isSwahili) "Ukaguzi" else "Review", uiState.summary.reviewCount.toString(), Modifier.weight(1f))
                        SummaryMiniCard(if (isSwahili) "Imeshindwa" else "Failed", uiState.summary.failedCount.toString(), Modifier.weight(1f))
                    }

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SummaryMiniCard(if (isSwahili) "Mafanikio" else "Success Rate", "${analytics.successRatePercent}%", Modifier.weight(1f))
                        SummaryMiniCard(if (isSwahili) "Ada" else "Fees", MoneyFormatter.format(analytics.totalFeesMinor, currency), Modifier.weight(1f))
                        SummaryMiniCard(if (isSwahili) "Halisi" else "Net", MoneyFormatter.format(analytics.netCollectedMinor, currency), Modifier.weight(1f))
                    }

                    if (analytics.channelStats.isNotEmpty()) {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    if (isSwahili) "Utendaji kwa Njia ya Malipo" else "Channel Performance",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                analytics.channelStats.forEach { stat ->
                                    val share = if (analytics.totalCollectedMinor > 0L) {
                                        stat.collectedMinor.toFloat() / analytics.totalCollectedMinor.toFloat()
                                    } else {
                                        stat.totalCount.toFloat() / analytics.totalTransactions.coerceAtLeast(1).toFloat()
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("${stat.displayLabel} (${stat.totalCount})", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                            Text(
                                                "${MoneyFormatter.format(stat.collectedMinor, currency)} • ${stat.successRatePercent}%",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = JetBrainsMonoFamily
                                            )
                                        }
                                        LinearProgressIndicator(
                                            progress = { share.coerceIn(0f, 1f) },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (canExport) {
                            OutlinedButton(onClick = viewModel::exportCsv, modifier = Modifier.weight(1f).testTag("fimipay_export_csv_button")) {
                                Icon(Icons.Filled.Download, contentDescription = "Export CSV")
                                Spacer(Modifier.width(4.dp))
                                Text(if (isSwahili) "Hamisha CSV" else "Export CSV")
                            }
                        }
                        Button(onClick = viewModel::verifyAuditChain, modifier = Modifier.weight(1f).testTag("fimipay_verify_audit_button")) {
                            Icon(Icons.Filled.VerifiedUser, contentDescription = "Verify audit chain")
                            Spacer(Modifier.width(4.dp))
                            Text(if (isSwahili) "Kagua Audit" else "Verify Audit")
                        }
                    }
                    uiState.auditCheckResult?.let { check ->
                        Text(check.summary, style = MaterialTheme.typography.labelSmall, color = if (check.isValid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                    }
                }

                1 -> {
                    OutlinedTextField(
                        value = txSearchQuery,
                        onValueChange = { txSearchQuery = it },
                        label = {
                            Text(if (isSwahili) "Tafuta reference, mteja au njia..." else "Search reference, customer, or channel...")
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("fimipay_tx_search")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "ALL" to (if (isSwahili) "Zote" else "All"),
                            "SUCCEEDED" to (if (isSwahili) "Imefanikiwa" else "Succeeded"),
                            "PENDING" to (if (isSwahili) "Inasubiri" else "Pending"),
                            "REVIEW" to (if (isSwahili) "Ukaguzi" else "Review"),
                            "FAILED" to (if (isSwahili) "Imeshindwa" else "Failed"),
                            "REFUNDED" to (if (isSwahili) "Imerejeshwa" else "Refunded")
                        ).forEach { (key, label) ->
                            FilterChip(
                                selected = txStatusFilter == key,
                                onClick = { txStatusFilter = key },
                                label = { Text(label) },
                                modifier = Modifier.testTag("fimipay_tx_filter_${key.lowercase()}")
                            )
                        }
                    }

                    if (filteredTransactions.isEmpty()) {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                Modifier.fillMaxWidth().padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Filled.Payments, contentDescription = null, modifier = Modifier.size(32.dp), tint = LocalPosColors.current.mutedText)
                                Text(
                                    if (uiState.transactions.isEmpty()) {
                                        if (isSwahili) "Hakuna miamala ya FimiPay bado" else "No FimiPay transactions recorded yet"
                                    } else {
                                        if (isSwahili) "Hakuna muamala unaolingana na kichujio hiki" else "No transactions match your current filter"
                                    },
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    if (isSwahili) {
                                        "Miamala hurekodiwa kutokana na maombi halisi pekee — hakuna data ya bandia."
                                    } else {
                                        "Transactions are recorded strictly from real initiation attempts — zero simulated or fake data."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LocalPosColors.current.mutedText
                                )
                                if (uiState.transactions.isEmpty() && canInitiate) {
                                    Button(onClick = { selectedTab = 2 }, modifier = Modifier.testTag("fimipay_empty_new_payment_button")) {
                                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (isSwahili) "Anzisha Malipo" else "New Payment")
                                    }
                                } else if (txSearchQuery.isNotBlank() || txStatusFilter != "ALL") {
                                    TextButton(onClick = { txSearchQuery = ""; txStatusFilter = "ALL" }) {
                                        Text(if (isSwahili) "Ondoa Vichujio" else "Clear Filters")
                                    }
                                }
                            }
                        }
                    } else {
                        filteredTransactions.forEach { tx ->
                            val st = FimiPayTransactionStatus.fromWire(tx.status)
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { inspectingTx = tx }
                                    .testTag("fimipay_tx_row_${tx.id}")
                            ) {
                                Row(
                                    Modifier.padding(14.dp).fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(tx.internalReference, fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                        Text("${tx.channel} • ${tx.purpose}", style = MaterialTheme.typography.bodySmall, color = LocalPosColors.current.mutedText)
                                        if (tx.customerName.isNotBlank()) {
                                            Text(tx.customerName, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(MoneyFormatter.format(tx.amountMinor, tx.currency), fontWeight = FontWeight.Bold)
                                            FimiPayStatusBadge(st)
                                        }
                                        val txActions = buildList {
                                            add(
                                                UniversalActionItem(
                                                    id = "details",
                                                    label = if (isSwahili) "Angalia Maelezo" else "View Details",
                                                    icon = Icons.Filled.Visibility,
                                                    onClick = { inspectingTx = tx }
                                                )
                                            )
                                            add(
                                                UniversalActionItem(
                                                    id = "copy_ref",
                                                    label = if (isSwahili) "Nakili Reference" else "Copy Reference",
                                                    icon = Icons.Filled.ContentCopy,
                                                    onClick = { clipboard.setText(AnnotatedString(tx.internalReference)) }
                                                )
                                            )
                                            if (tx.checkoutUrl.isNotBlank()) {
                                                add(
                                                    UniversalActionItem(
                                                        id = "copy_link",
                                                        label = if (isSwahili) "Nakili Kiungo cha Malipo" else "Copy Payment Link",
                                                        icon = Icons.Filled.Share,
                                                        onClick = { clipboard.setText(AnnotatedString(tx.checkoutUrl)) }
                                                    )
                                                )
                                            }
                                            if (canVerify && st.needsPolling) {
                                                add(
                                                    UniversalActionItem(
                                                        id = "verify",
                                                        label = if (isSwahili) "Thibitisha Hali" else "Verify Status",
                                                        icon = Icons.Filled.Refresh,
                                                        enabled = !uiState.isBusy,
                                                        dividerBefore = true,
                                                        onClick = { viewModel.verifyTransaction(tx.id, actorUid, actorRole) }
                                                    )
                                                )
                                            }
                                            if (canRefund && st.isRefundable) {
                                                add(
                                                    UniversalActionItem(
                                                        id = "refund",
                                                        label = if (isSwahili) "Omba Urejesho" else "Request Refund",
                                                        icon = Icons.Filled.Payments,
                                                        isDestructive = true,
                                                        dividerBefore = true,
                                                        onClick = { inspectingTx = tx }
                                                    )
                                                )
                                            }
                                        }
                                        UniversalActionMenu(
                                            actions = txActions,
                                            contentDescription = if (isSwahili) "Vitendo vya muamala" else "Transaction actions",
                                            testTag = "fimipay_tx_menu_${tx.id}",
                                            isSwahili = isSwahili
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    val cfg = uiState.config
                    FimiPayNewPaymentPanel(
                        currency = currency,
                        isBusy = uiState.isBusy,
                        canInitiate = canInitiate,
                        isSwahili = isSwahili,
                        gatewayEnabled = cfg?.enabled ?: false,
                        capabilities = cfg?.let {
                            FimiPayCapabilityMatrix(
                                mobileMoneyPushEnabled = it.mobileMoneyPushEnabled,
                                hostedCheckoutEnabled = it.hostedCheckoutEnabled,
                                paymentLinksEnabled = it.paymentLinksEnabled,
                                bankTransferEnabled = it.bankTransferEnabled,
                                cardEnabled = it.cardEnabled,
                                refundEnabled = it.refundEnabled,
                                payoutEnabled = it.payoutEnabled,
                                settlementReportingEnabled = it.settlementReportingEnabled
                            )
                        },
                        onInitiate = { purpose, channel, amountMinor, phone, customerName, description, saleId ->
                            viewModel.initiatePayment(
                                branchId = branchId,
                                purpose = purpose,
                                channel = channel,
                                amountMinor = amountMinor,
                                currency = currency,
                                customerPhone = phone,
                                customerName = customerName,
                                description = description,
                                saleId = saleId,
                                actorUid = actorUid,
                                actorRole = actorRole
                            ) { tx ->
                                if (tx != null) selectedTab = 1
                            }
                        }
                    )
                }

                3 -> {
                    FimiPayReconciliationPanel(
                        uiState = uiState,
                        currency = currency,
                        canManageSettlements = canSettlements,
                        isSwahili = isSwahili,
                        onRecordSettlement = { ref, gross, fees, bankHint ->
                            viewModel.recordSettlement(ref, gross, fees, currency, bankHint, actorUid, actorRole)
                        }
                    )
                }

                4 -> {
                    FimiPaySettingsAndSpecPanel(
                        uiState = uiState,
                        defaultCurrency = currency,
                        canManageSettings = canSettings,
                        onSaveConfig = { enabled, env, url, name, cur, caps, sec, whSec ->
                            viewModel.saveConfig(enabled, env, url, name, cur, caps, sec, whSec, actorUid, actorRole)
                        },
                        onTestConnection = { viewModel.testConnection(actorUid, actorRole) }
                    )
                }
            }
        }
    }

    inspectingTx?.let { tx ->
        FimiPayTransactionDetailsDialog(
            tx = tx,
            canVerify = canVerify,
            canRefund = canRefund,
            isSwahili = isSwahili,
            onVerify = {
                viewModel.verifyTransaction(tx.id, actorUid, actorRole)
                inspectingTx = null
            },
            onRequestManualRefund = { amountMinor, reason, evidenceRef ->
                viewModel.submitManualRefund(tx.id, amountMinor, reason, evidenceRef, approveNow = true, actorUid = actorUid, actorRole = actorRole)
            },
            onDismiss = { inspectingTx = null }
        )
    }

    uiState.exportedCsv?.let { csv ->
        val clipboard = LocalClipboardManager.current
        val context = LocalContext.current
        AlertDialog(
            onDismissRequest = viewModel::clearExportedCsv,
            title = { Text(if (isSwahili) "Hamisha CSV ya FimiPay" else "FimiPay CSV Export") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            csv.take(1500),
                            fontFamily = JetBrainsMonoFamily,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { clipboard.setText(AnnotatedString(csv)) },
                            modifier = Modifier.testTag("fimipay_csv_copy_button")
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Copy CSV", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isSwahili) "Nakili" else "Copy")
                        }
                        Button(
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/csv"
                                    putExtra(Intent.EXTRA_SUBJECT, "FimiPay Transactions Export")
                                    putExtra(Intent.EXTRA_TEXT, csv)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, if (isSwahili) "Shiriki CSV" else "Share CSV"))
                            },
                            modifier = Modifier.testTag("fimipay_csv_share_button")
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = "Share CSV", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isSwahili) "Shiriki" else "Share")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::clearExportedCsv) {
                    Text(if (isSwahili) "Funga" else "Close")
                }
            }
        )
    }
}

@Composable
private fun SummaryMiniCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = modifier
    ) {
        Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = LocalPosColors.current.mutedText)
        }
    }
}

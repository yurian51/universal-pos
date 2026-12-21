package space.altavox.ui.screens.sms

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import space.altavox.data.sms.UpesiSmsGatewayClient
import space.altavox.domain.model.PosPermission
import space.altavox.domain.sms.SmsCategory
import space.altavox.ui.PosUiState
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmsCenterScreen(
    posState: PosUiState,
    initialTab: Int = 0,
    onConsumeInitialTab: () -> Unit = {},
    viewModel: SmsViewModel = hiltViewModel()
) {
    val biz = posState.activeBusiness
    val branch = posState.activeBranch
    val businessId = biz?.id.orEmpty()
    val isSwahili = posState.language == "sw"
    val posColors = LocalPosColors.current

    val canViewSms = posState.hasPermission(PosPermission.USE_COMMAND_CENTER) ||
        posState.hasPermission(PosPermission.MANAGE_SETTINGS)
    val canSendSms = posState.hasPermission(PosPermission.USE_COMMAND_CENTER) ||
        posState.hasPermission(PosPermission.MANAGE_SETTINGS)
    val canSendBulk = posState.hasPermission(PosPermission.MANAGE_SETTINGS)
    val canManageTemplates = posState.hasPermission(PosPermission.MANAGE_SETTINGS)
    val canManageSettings = posState.hasPermission(PosPermission.MANAGE_SETTINGS)

    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 5)) }
    val smsState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(businessId) {
        if (businessId.isNotBlank()) {
            viewModel.bindBusiness(businessId)
        }
    }
    LaunchedEffect(initialTab) {
        if (initialTab in 0..5) {
            selectedTab = initialTab
            onConsumeInitialTab()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Filled.Sms,
                                contentDescription = "UPESI SMS Center",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    Column {
                        Text(
                            if (isSwahili) "Kituo cha SMS (UPESI)" else "UPESI SMS Command Center",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        val cfg = smsState.config
                        val modeLabel = if (cfg?.backendBaseUrl?.let { UpesiSmsGatewayClient.isDirectUpesiUrl(it) } == true) {
                            "Direct"
                        } else {
                            "Cloud Run"
                        }
                        val statusBadge = when {
                            cfg?.sendingPaused == true -> "Sending Paused (503) • $modeLabel"
                            cfg?.connected == true -> "Connected ($modeLabel) • ${cfg.defaultSenderId.ifBlank { "Default Sender" }}"
                            else -> if (isSwahili) "Haijaunganishwa — Foleni ya Offline iko tayari" else "Not Connected — Offline Queue Ready"
                        }
                        Text(
                            statusBadge,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (cfg?.connected == true && !cfg.sendingPaused) posColors.success else posColors.mutedText
                        )
                    }
                }
                if (smsState.analytics.queuedOrRetryCount > 0) {
                    OutlinedButton(
                        enabled = !smsState.isBusy && businessId.isNotBlank(),
                        onClick = { viewModel.drainQueueNow(businessId) },
                        modifier = Modifier.testTag("sms_header_drain_button")
                    ) {
                        Icon(Icons.Filled.Sync, contentDescription = "Sync SMS queue", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("${smsState.analytics.queuedOrRetryCount}")
                    }
                }
            }
        }

        if (smsState.isBusy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        smsState.statusMessage?.let { msg ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = posColors.success.copy(alpha = 0.12f),
                modifier = Modifier.fillMaxWidth().testTag("sms_status_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = posColors.success, modifier = Modifier.size(18.dp))
                        Text(msg, style = MaterialTheme.typography.bodySmall, color = posColors.success)
                    }
                    IconButton(onClick = { viewModel.clearBanners() }) {
                        Icon(Icons.Filled.Close, contentDescription = "Dismiss status")
                    }
                }
            }
        }

        smsState.errorMessage?.let { err ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = posColors.danger.copy(alpha = 0.12f),
                modifier = Modifier.fillMaxWidth().testTag("sms_error_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = posColors.danger, modifier = Modifier.size(18.dp))
                        Text(err, style = MaterialTheme.typography.bodySmall, color = posColors.danger)
                    }
                    IconButton(onClick = { viewModel.clearBanners() }) {
                        Icon(Icons.Filled.Close, contentDescription = "Dismiss error")
                    }
                }
            }
        }

        if (!canViewSms || biz == null) {
            SmsPermissionNoticeCard(
                message = if (biz == null) {
                    if (isSwahili) "Chagua biashara kwanza." else "Select an active business workspace first."
                } else {
                    if (isSwahili) "Huna ruhusa ya kufungua Kituo cha SMS (SMS_VIEW)." else "Missing SMS_VIEW permission for this role."
                }
            )
            return@Column
        }

        val tabs = if (isSwahili) {
            listOf("Muhtasari", "Tuma SMS", "SMS kwa Wengi", "Historia", "Templeti & Kanuni", "Unganisha UPESI")
        } else {
            listOf("Overview", "Send SMS", "Bulk SMS", "History & Failed", "Templates & Rules", "Connect UPESI")
        }

        SecondaryScrollableTabRow(
            selectedTabIndex = selectedTab,
            edgePadding = 0.dp,
            modifier = Modifier.fillMaxWidth().testTag("sms_center_tabs")
        ) {
            tabs.forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    modifier = Modifier.testTag("sms_tab_$idx"),
                    text = { Text(label) }
                )
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (selectedTab) {
                0 -> SmsOverviewDashboardTab(
                    businessId = businessId,
                    isSwahili = isSwahili,
                    canSendSms = canSendSms,
                    canManageSettings = canManageSettings,
                    state = smsState,
                    onRefreshBalance = { viewModel.refreshBalanceAndSenders(businessId) },
                    onDrainQueue = { viewModel.drainQueueNow(businessId) },
                    onGoToTab = { selectedTab = it }
                )
                1 -> SmsSingleComposePanel(
                    businessName = biz.name,
                    businessSupportPhone = biz.phone.ifBlank { biz.secondaryPhone },
                    currency = biz.currency,
                    customers = posState.customers,
                    isSwahili = isSwahili,
                    canSendSms = canSendSms,
                    state = smsState,
                    onSendSingle = { phone, msg, cat, senderId, tplCode, custId, custName, messageLanguage ->
                        viewModel.sendSingleSms(
                            businessId = businessId,
                            branchId = branch?.id.orEmpty(),
                            rawPhone = phone,
                            message = msg,
                            category = cat,
                            senderId = senderId,
                            templateCode = tplCode,
                            customerId = custId,
                            customerName = custName,
                            messageLanguage = messageLanguage,
                            businessSupportPhone = biz.phone.ifBlank { biz.secondaryPhone },
                            queuedByUid = posState.userProfile?.userId.orEmpty(),
                            queuedByName = posState.userProfile?.displayName.orEmpty()
                        )
                    },
                    sales = posState.sales,
                    businessTimezone = biz.timezone
                )
                2 -> SmsBulkComposePanel(
                    businessName = biz.name,
                    businessSupportPhone = biz.phone.ifBlank { biz.secondaryPhone },
                    currency = biz.currency,
                    customers = posState.customers,
                    isSwahili = isSwahili,
                    canSendBulk = canSendBulk,
                    state = smsState,
                    onSendBulk = { senderId, templateBodySw, templateBodyEn, messageLanguageMode, targets ->
                        viewModel.sendBulkCampaign(
                            businessId = businessId,
                            branchId = branch?.id.orEmpty(),
                            senderId = senderId,
                            templateBody = templateBodySw,
                            templateBodyEn = templateBodyEn,
                            messageLanguageMode = messageLanguageMode,
                            targets = targets,
                            queuedByUid = posState.userProfile?.userId.orEmpty(),
                            queuedByName = posState.userProfile?.displayName.orEmpty(),
                            businessName = biz.name,
                            currency = biz.currency,
                            businessSupportPhone = biz.phone.ifBlank { biz.secondaryPhone }
                        )
                    },
                    sales = posState.sales,
                    businessTimezone = biz.timezone
                )
                3 -> SmsHistoryPanel(
                    businessId = businessId,
                    timezone = biz.timezone,
                    isSwahili = isSwahili,
                    canSendSms = canSendSms,
                    state = smsState,
                    onDrainQueue = { viewModel.drainQueueNow(businessId) },
                    onRetrySameReference = { viewModel.retryPreservingReference(it) },
                    onResendNewReference = { localId ->
                        viewModel.resendWithNewReference(
                            localId = localId,
                            actorUid = posState.userProfile?.userId.orEmpty(),
                            actorName = posState.userProfile?.displayName.orEmpty()
                        )
                    },
                    onRefreshStatus = { viewModel.refreshMessageStatus(it) }
                )
                4 -> SmsTemplatesAndAutomationPanel(
                    businessId = businessId,
                    actorUid = posState.userProfile?.userId.orEmpty(),
                    isSwahili = isSwahili,
                    canManageTemplates = canManageTemplates,
                    canManageSettings = canManageSettings,
                    state = smsState,
                    onSaveTemplate = { viewModel.saveTemplate(it) },
                    onDeleteTemplate = { viewModel.deleteCustomTemplate(it, businessId) },
                    onRestoreDefaults = { viewModel.restoreDefaultTemplates(businessId) },
                    onSaveAutomationRule = { viewModel.saveAutomationRule(it) }
                )
                5 -> SmsConnectSettingsPanel(
                    businessId = businessId,
                    businessName = biz.name,
                    timezone = biz.timezone,
                    isSwahili = isSwahili,
                    canManageSettings = canManageSettings,
                    canSendSms = canSendSms,
                    state = smsState,
                    onConnect = { url, apiKey, platformManaged, sender ->
                        viewModel.connectUpesi(businessId, url, apiKey, platformManaged, sender)
                    },
                    onSaveSettings = { url, sender, qEnabled, qStart, qEnd ->
                        viewModel.saveGatewaySettings(businessId, url, sender, qEnabled, qStart, qEnd)
                    },
                    onRefreshBalanceAndSenders = { viewModel.refreshBalanceAndSenders(businessId) },
                    onDisconnect = { viewModel.disconnectUpesi(businessId) },
                    onSendTestSms = { phone, msg, senderId ->
                        viewModel.sendSingleSms(
                            businessId = businessId,
                            branchId = branch?.id.orEmpty(),
                            rawPhone = phone,
                            message = msg,
                            category = SmsCategory.CUSTOM,
                            senderId = senderId,
                            messageLanguage = "sw",
                            businessSupportPhone = biz.phone.ifBlank { biz.secondaryPhone },
                            queuedByUid = posState.userProfile?.userId.orEmpty(),
                            queuedByName = posState.userProfile?.displayName.orEmpty()
                        )
                    },
                    onSendOtp = { phone ->
                        viewModel.sendOtp(businessId, phone, biz.name.ifBlank { "Universal POS" })
                    },
                    onVerifyOtp = { otpId, code ->
                        viewModel.verifyOtp(businessId, otpId, code)
                    },
                    onResetOtp = { viewModel.clearOtpState() }
                )
            }
        }
    }
}

@Composable
private fun SmsOverviewDashboardTab(
    businessId: String,
    isSwahili: Boolean,
    canSendSms: Boolean,
    canManageSettings: Boolean,
    state: SmsCenterUiState,
    onRefreshBalance: () -> Unit,
    onDrainQueue: () -> Unit,
    onGoToTab: (Int) -> Unit
) {
    val posColors = LocalPosColors.current
    val analytics = state.analytics
    val cfg = state.config

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (cfg?.connected != true) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (isSwahili) "Unganisha UPESI SMS Kwanza" else "Connect UPESI SMS",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (isSwahili) {
                            "Bandika API key yako ya UPESI SMS (Direct au Cloud Run) ili kuanza kutuma risiti na vikumbusho vya madeni."
                        } else {
                            "Connect directly with your UPESI API key (encrypted in Android Keystore) or via your Cloud Run gateway to dispatch live receipts, OTPs, and debt reminders."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                    if (canManageSettings) {
                        Button(
                            onClick = { onGoToTab(5) },
                            modifier = Modifier.testTag("sms_overview_connect_cta")
                        ) {
                            Text(if (isSwahili) "Fungua Mipangilio ya UPESI" else "Open Connect UPESI")
                        }
                    }
                }
            }
        }

        // Metrics from real Room SMS database records only
        val deliveryRate = if (analytics.totalMessages > 0) (analytics.deliveredCount * 100) / analytics.totalMessages else 0
        val failureRate = if (analytics.totalMessages > 0) (analytics.failedCount * 100) / analytics.totalMessages else 0
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SmsMetricCard(
                title = if (isSwahili) "Salio la UPESI" else "UPESI Credits",
                value = cfg?.cachedBalanceCredits?.let { "%.0f".format(it) } ?: "—",
                modifier = Modifier.weight(1f)
            )
            SmsMetricCard(
                title = if (isSwahili) "Zilizofika (%)" else "Delivered (%)",
                value = "${analytics.deliveredCount} ($deliveryRate%)",
                modifier = Modifier.weight(1f)
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SmsMetricCard(
                title = if (isSwahili) "Zimetumwa / Jumla" else "Sent / Total",
                value = "${analytics.sentCount} / ${analytics.totalMessages}",
                modifier = Modifier.weight(1f)
            )
            SmsMetricCard(
                title = if (isSwahili) "Foleni / Zimeshindwa" else "Queued / Failed",
                value = "${analytics.queuedOrRetryCount} / ${analytics.failedCount} ($failureRate%)",
                modifier = Modifier.weight(1f)
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SmsMetricCard(
                title = if (isSwahili) "Krediti Zilizotumika" else "Credits Consumed",
                value = analytics.totalCreditsUsed.toString(),
                modifier = Modifier.weight(1f)
            )
            SmsMetricCard(
                title = if (isSwahili) "Hali Haijulikani" else "Unknown Status",
                value = analytics.unknownCount.toString(),
                modifier = Modifier.weight(1f)
            )
        }

        if (analytics.byCategory.isNotEmpty()) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (isSwahili) "Mgawanyo kwa Aina ya Ujumbe" else "Distribution by Category",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    analytics.byCategory.entries.sortedByDescending { it.value }.forEach { (catCode, count) ->
                        val cat = SmsCategory.fromCode(catCode)
                        val share = if (analytics.totalMessages > 0) count.toFloat() / analytics.totalMessages else 0f
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(if (isSwahili) cat.labelSw else cat.labelEn, style = MaterialTheme.typography.bodySmall)
                                Text(
                                    "$count (${(share * 100).toInt()}%)",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.SemiBold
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

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (isSwahili) "Vitendo vya Haraka" else "Quick Actions",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = canSendSms,
                        onClick = { onGoToTab(1) },
                        modifier = Modifier.weight(1f).testTag("sms_quick_compose_button")
                    ) {
                        Icon(Icons.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isSwahili) "Tuma SMS" else "Compose")
                    }
                    OutlinedButton(
                        enabled = !state.isBusy && (cfg?.connected == true || cfg?.backendBaseUrl?.isNotBlank() == true),
                        onClick = onRefreshBalance,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isSwahili) "Salio" else "Balance")
                    }
                }
                if (analytics.queuedOrRetryCount > 0) {
                    OutlinedButton(
                        enabled = !state.isBusy && businessId.isNotBlank(),
                        onClick = onDrainQueue,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isSwahili) "Tuma Foleni ya Offline Sasa" else "Drain Offline SMS Queue Now")
                    }
                }
            }
        }
    }
}

@Composable
private fun SmsMetricCard(
    title: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val posColors = LocalPosColors.current
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
            Text(
                value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                fontFamily = JetBrainsMonoFamily
            )
        }
    }
}

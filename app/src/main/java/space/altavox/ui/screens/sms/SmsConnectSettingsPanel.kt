package space.altavox.ui.screens.sms

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import space.altavox.data.sms.UpesiSmsGatewayClient
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.settings.CloudReadinessDiagnostics
import space.altavox.domain.sms.SmsPartsCalculator
import space.altavox.ui.components.ContactPhonePickerIconButton
import space.altavox.ui.screens.CloudChecklistRow
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SmsConnectSettingsPanel(
    businessId: String,
    businessName: String,
    timezone: String,
    isSwahili: Boolean,
    canManageSettings: Boolean,
    canSendSms: Boolean,
    state: SmsCenterUiState,
    onConnect: (backendUrl: String, apiKeyInput: String?, usePlatformManaged: Boolean, defaultSenderId: String?) -> Unit,
    onSaveSettings: (backendUrl: String, defaultSenderId: String?, quietHoursEnabled: Boolean?, quietStart: Int?, quietEnd: Int?) -> Unit,
    onRefreshBalanceAndSenders: () -> Unit,
    onDisconnect: () -> Unit,
    onSendTestSms: (phone: String, message: String, senderId: String) -> Unit,
    onSendOtp: (phone: String) -> Unit = {},
    onVerifyOtp: (otpId: String, code: String) -> Unit = { _, _ -> },
    onResetOtp: () -> Unit = {}
) {
    val posColors = LocalPosColors.current
    val cfg = state.config
    val initialDirectMode = remember(cfg?.businessId, cfg?.backendBaseUrl) {
        val raw = cfg?.backendBaseUrl.orEmpty()
        raw.isBlank() || UpesiSmsGatewayClient.isDirectUpesiUrl(raw)
    }
    var useDirectUpesi by remember(cfg?.businessId, cfg?.backendBaseUrl) {
        mutableStateOf(initialDirectMode)
    }
    var backendUrlInput by remember(cfg?.businessId, cfg?.backendBaseUrl) {
        val saved = cfg?.backendBaseUrl.orEmpty()
        mutableStateOf(
            if (saved.isBlank() || UpesiSmsGatewayClient.isDirectUpesiUrl(saved)) {
                UpesiSmsGatewayClient.DIRECT_UPESI_DISPLAY_URL
            } else {
                saved
            }
        )
    }
    var apiKeyInput by remember { mutableStateOf("") }
    var showApiKey by remember { mutableStateOf(false) }
    var usePlatformKey by remember(cfg?.businessId, cfg?.usePlatformManagedKey) {
        mutableStateOf(cfg?.usePlatformManagedKey ?: false)
    }
    var defaultSenderInput by remember(cfg?.businessId, cfg?.defaultSenderId) {
        mutableStateOf(cfg?.defaultSenderId.orEmpty())
    }
    var testPhoneInput by remember { mutableStateOf("") }
    var testMessageInput by remember(businessName) {
        mutableStateOf("Hello from ${businessName.ifBlank { "Universal POS" }} via UPESI SMS.")
    }
    var otpPhoneInput by remember { mutableStateOf("") }
    var otpCodeInput by remember { mutableStateOf("") }
    var showDisconnectDialog by remember { mutableStateOf(false) }
    var showSetupChecklist by remember(cfg?.connected) { mutableStateOf(cfg?.connected != true) }

    val effectiveBackendUrl = if (useDirectUpesi) {
        UpesiSmsGatewayClient.DIRECT_UPESI_DISPLAY_URL
    } else {
        backendUrlInput.trim()
    }
    val effectivePlatformKey = !useDirectUpesi && usePlatformKey

    val readinessReport = remember(
        cfg?.backendBaseUrl,
        effectiveBackendUrl,
        cfg?.connected,
        cfg?.sendingPaused,
        cfg?.usePlatformManagedKey,
        cfg?.defaultSenderId,
        state.analytics.queuedOrRetryCount
    ) {
        CloudReadinessDiagnostics.evaluate(
            firebaseConfigured = true,
            localDatabaseReady = true,
            localDatabaseFileExists = true,
            smsBackendUrl = cfg?.backendBaseUrl?.takeIf { it.isNotBlank() } ?: effectiveBackendUrl,
            smsConnected = cfg?.connected == true,
            smsSendingPaused = cfg?.sendingPaused == true,
            smsUsePlatformManagedKey = cfg?.usePlatformManagedKey == true,
            smsDefaultSenderId = cfg?.defaultSenderId.orEmpty(),
            queuedSmsCount = state.analytics.queuedOrRetryCount
        )
    }

    val availableSenders = remember(state.senderIds, cfg?.senderIdsJson) {
        val fromRemote = state.senderIds.map { it.senderId }
        if (fromRemote.isNotEmpty()) fromRemote else parseSenderIdsJson(cfg?.senderIdsJson.orEmpty())
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Security Banner
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.CloudDone,
                    contentDescription = "Server-side SMS Security",
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        if (useDirectUpesi) {
                            if (isSwahili) "UPESI SMS Moja kwa Moja (Keystore)" else "Direct UPESI SMS API (Keystore Vault)"
                        } else {
                            if (isSwahili) "Uunganishaji Salama wa UPESI SMS" else "Secure UPESI SMS Cloud Run Gateway"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (useDirectUpesi) {
                            if (isSwahili) {
                                "API key inasimbwa fiche kwenye kifaa hiki kwa Android Keystore (AES-256-GCM) na kutumwa kupitia HTTPS moja kwa moja kwenda upesisms.com/v1."
                            } else {
                                "Your UPESI key is encrypted locally via Android Keystore (AES-256-GCM) and sent only over HTTPS to upesisms.com/v1. Never share keys in chat."
                            }
                        } else {
                            if (isSwahili) {
                                "API key huhifadhiwa kwa usimbaji fiche (AES-256-GCM) kwenye seva ya Cloud Run pekee. Haihifadhiwi kwenye simu."
                            } else {
                                "API keys are encrypted server-side (AES-256-GCM) on Cloud Run. Raw keys are never stored on this device or in Firestore client docs."
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                }
            }
        }

        // Guided 3-step Checklist (collapsible to keep UI clean once connected)
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth().testTag("sms_cloud_run_checklist_card")
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (useDirectUpesi) {
                            if (isSwahili) "Mwongozo wa UPESI Direct (Hatua 3)" else "UPESI Direct Setup Checklist"
                        } else {
                            if (isSwahili) "Mwongozo wa Cloud Run (Hatua 3)" else "Cloud Run Setup Checklist"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(
                        onClick = { showSetupChecklist = !showSetupChecklist },
                        modifier = Modifier.testTag("sms_checklist_toggle_button")
                    ) {
                        Text(
                            if (showSetupChecklist) {
                                if (isSwahili) "Ficha" else "Hide"
                            } else {
                                if (isSwahili) "Onyesha" else "Show"
                            }
                        )
                    }
                }
                if (showSetupChecklist) {
                    readinessReport.cloudRunSmsChecklist.forEach { step ->
                        CloudChecklistRow(item = step, isSwahili = isSwahili)
                    }
                }
            }
        }

        // Balance & Health Summary Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (isSwahili) "Hali ya Muunganisho & Salio" else "Gateway Health & Credits",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        val statusText = when {
                            cfg?.sendingPaused == true -> "UPESI Sending Paused (503) — Queued Safe"
                            cfg?.connected == true -> "Connected (${cfg.accountName.ifBlank { "UPESI Account" }})"
                            else -> "Not Connected"
                        }
                        Text(
                            statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = when {
                                cfg?.sendingPaused == true -> posColors.warning
                                cfg?.connected == true -> posColors.success
                                else -> posColors.mutedText
                            },
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    OutlinedButton(
                        enabled = !state.isBusy && (cfg?.connected == true || cfg?.backendBaseUrl?.isNotBlank() == true),
                        onClick = onRefreshBalanceAndSenders,
                        modifier = Modifier.testTag("sms_refresh_balance_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh balance", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isSwahili) "Onyesha Upya" else "Refresh")
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("SMS Credits", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                        Text(
                            text = cfg?.cachedBalanceCredits?.let { "%.0f".format(it) } ?: "Not fetched",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            fontFamily = JetBrainsMonoFamily,
                            modifier = Modifier.testTag("sms_balance_value")
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text("Saved Key", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                        Text(
                            text = cfg?.maskedApiKey?.ifBlank { if (usePlatformKey) "Platform Managed" else "None" } ?: "None",
                            style = MaterialTheme.typography.bodyMedium,
                            fontFamily = JetBrainsMonoFamily
                        )
                    }
                }

                if ((cfg?.lastBalanceCheckedEpochMs ?: 0L) > 0L) {
                    Text(
                        "Last verified: ${MoneyFormatter.formatEpochMillis(cfg!!.lastBalanceCheckedEpochMs, timezone.ifBlank { "Africa/Dar_es_Salaam" }, "DD/MM/YYYY")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.mutedText
                    )
                }

                if (cfg?.lastError?.isNotBlank() == true) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = posColors.warning.copy(alpha = 0.12f)
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Warning, contentDescription = null, tint = posColors.warning, modifier = Modifier.size(18.dp))
                            Text(cfg.lastError, style = MaterialTheme.typography.bodySmall, color = posColors.warning)
                        }
                    }
                }
            }
        }

        // Connect Form
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (isSwahili) "Unganisha UPESI SMS" else "Connect UPESI SMS",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = useDirectUpesi,
                        onClick = {
                            if (canManageSettings && !state.isBusy) {
                                useDirectUpesi = true
                                usePlatformKey = false
                            }
                        },
                        label = { Text(if (isSwahili) "Direct UPESI API" else "Direct UPESI API") },
                        modifier = Modifier.testTag("sms_mode_direct_chip")
                    )
                    FilterChip(
                        selected = !useDirectUpesi,
                        onClick = {
                            if (canManageSettings && !state.isBusy) {
                                useDirectUpesi = false
                                if (UpesiSmsGatewayClient.isDirectUpesiUrl(backendUrlInput)) {
                                    backendUrlInput = ""
                                }
                            }
                        },
                        label = { Text(if (isSwahili) "Cloud Run Gateway" else "Cloud Run Gateway") },
                        modifier = Modifier.testTag("sms_mode_cloud_run_chip")
                    )
                }

                if (useDirectUpesi) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth().testTag("sms_direct_endpoint_card")
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                if (isSwahili) "Anuani ya UPESI API (Imefungwa HTTPS)" else "UPESI Direct Endpoint (HTTPS Enforced)",
                                style = MaterialTheme.typography.labelSmall,
                                color = posColors.mutedText
                            )
                            Text(
                                UpesiSmsGatewayClient.DIRECT_UPESI_DISPLAY_URL,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = JetBrainsMonoFamily
                            )
                        }
                    }
                } else {
                    OutlinedTextField(
                        enabled = canManageSettings && !state.isBusy,
                        value = backendUrlInput,
                        onValueChange = { backendUrlInput = it },
                        label = { Text("Cloud Run SMS Gateway URL") },
                        placeholder = { Text("https://universal-pos-sms-prod-xxxx.a.run.app") },
                        supportingText = { Text("HTTPS endpoint of your deployed Cloud Run UPESI SMS gateway.") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("sms_backend_url_input")
                    )

                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (isSwahili) "Tumia Ufunguo wa Jukwaa" else "Use Platform-Managed UPESI Account",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                if (isSwahili) "Ruhusu seva kutumia siri ya Cloud Run kama huna API key yako" else "Route via platform Secret Manager key when no own key is entered",
                                style = MaterialTheme.typography.labelSmall,
                                color = posColors.mutedText
                            )
                        }
                        Switch(
                            enabled = canManageSettings && !state.isBusy,
                            checked = usePlatformKey,
                            onCheckedChange = { usePlatformKey = it },
                            modifier = Modifier.testTag("sms_platform_key_switch")
                        )
                    }
                }

                if (!effectivePlatformKey) {
                    OutlinedTextField(
                        enabled = canManageSettings && !state.isBusy,
                        value = apiKeyInput,
                        onValueChange = { apiKeyInput = it },
                        label = {
                            Text(
                                if (cfg?.maskedApiKey?.isNotBlank() == true) {
                                    "Replace UPESI API Key (${cfg.maskedApiKey})"
                                } else {
                                    "UPESI API Key (usms_live_...)"
                                }
                            )
                        },
                        supportingText = {
                            Text(
                                if (useDirectUpesi) {
                                    if (isSwahili) "Bandika ufunguo kutoka upesisms.com -> API keys. Huthibitishwa na /v1/me."
                                    else "Paste from upesisms.com -> API & developers -> API keys. Verified live against /v1/me."
                                } else {
                                    if (isSwahili) "Huthibitishwa na kuhifadhiwa kwenye seva ya Cloud Run pekee."
                                    else "Verified and encrypted server-side on Cloud Run."
                                }
                            )
                        },
                        visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(
                                onClick = { showApiKey = !showApiKey },
                                modifier = Modifier.testTag("sms_api_key_visibility_toggle")
                            ) {
                                Icon(
                                    imageVector = if (showApiKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (showApiKey) "Hide API key" else "Show API key"
                                )
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("sms_api_key_input")
                    )
                }

                OutlinedTextField(
                    enabled = canManageSettings && !state.isBusy,
                    value = defaultSenderInput,
                    onValueChange = { defaultSenderInput = it.take(11) },
                    label = { Text("Default Sender ID (1-11 chars)") },
                    placeholder = { Text("UNIVERSAL") },
                    isError = defaultSenderInput.isNotBlank() && !SmsPartsCalculator.isValidSenderId(defaultSenderInput),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("sms_default_sender_input")
                )

                if (availableSenders.isNotEmpty()) {
                    Text("Approved UPESI Sender IDs", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        availableSenders.forEach { sid ->
                            FilterChip(
                                selected = defaultSenderInput == sid,
                                onClick = { if (canManageSettings) defaultSenderInput = sid },
                                label = { Text(sid) }
                            )
                        }
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = canManageSettings && !state.isBusy && effectiveBackendUrl.isNotBlank(),
                        onClick = {
                            onConnect(
                                effectiveBackendUrl,
                                apiKeyInput.takeIf { it.isNotBlank() },
                                effectivePlatformKey,
                                defaultSenderInput.takeIf { it.isNotBlank() }
                            )
                            apiKeyInput = ""
                        },
                        modifier = Modifier.weight(1f).testTag("sms_connect_save_button")
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isSwahili) "Hifadhi na Thibitisha" else "Save & Verify Live")
                    }

                    if (cfg?.connected == true) {
                        OutlinedButton(
                            enabled = canManageSettings && !state.isBusy,
                            onClick = {
                                onSaveSettings(
                                    effectiveBackendUrl,
                                    defaultSenderInput.takeIf { it.isNotBlank() },
                                    null,
                                    null,
                                    null
                                )
                            },
                            modifier = Modifier.testTag("sms_save_sender_button")
                        ) {
                            Text(if (isSwahili) "Sasisha Sender" else "Save Sender")
                        }
                    }
                }

                if (cfg?.connected == true && canManageSettings) {
                    OutlinedButton(
                        enabled = !state.isBusy,
                        onClick = { showDisconnectDialog = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = posColors.danger),
                        modifier = Modifier.fillMaxWidth().testTag("sms_disconnect_button")
                    ) {
                        Icon(Icons.Filled.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isSwahili) "Tenganisha UPESI SMS" else "Disconnect UPESI SMS")
                    }
                }
            }
        }

        // Live Test SMS Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        ) {
            val normalizedTest = SmsPartsCalculator.normalizeTanzaniaPhone(testPhoneInput)
            val testMetrics = SmsPartsCalculator.calculate(testMessageInput)
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (isSwahili) "Tuma SMS ya Majaribio" else "Send Test SMS",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    enabled = canSendSms && !state.isBusy,
                    value = testPhoneInput,
                    onValueChange = { testPhoneInput = it },
                    label = { Text("Recipient Phone (07XXXXXXXX / 255...)") },
                    trailingIcon = {
                        ContactPhonePickerIconButton(
                            isSwahili = isSwahili,
                            onContactPicked = { picked -> testPhoneInput = picked.phone },
                            tag = "sms_test_phone_picker_button"
                        )
                    },
                    supportingText = {
                        if (testPhoneInput.isNotBlank()) {
                            Text(
                                text = normalizedTest?.let { "Normalized: $it" } ?: "Invalid Tanzania format",
                                color = if (normalizedTest != null) posColors.success else posColors.danger
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("sms_test_phone_input")
                )
                OutlinedTextField(
                    enabled = canSendSms && !state.isBusy,
                    value = testMessageInput,
                    onValueChange = { testMessageInput = it },
                    label = { Text("Test Message (${testMetrics.partsCount}/5 parts • ${testMetrics.encoding.name})") },
                    modifier = Modifier.fillMaxWidth().testTag("sms_test_message_input")
                )
                Button(
                    enabled = canSendSms && !state.isBusy && normalizedTest != null && testMetrics.isValid,
                    onClick = {
                        onSendTestSms(
                            normalizedTest!!,
                            testMessageInput,
                            defaultSenderInput.ifBlank { availableSenders.firstOrNull().orEmpty() }
                        )
                    },
                    modifier = Modifier.fillMaxWidth().testTag("sms_send_test_button")
                ) {
                    Icon(Icons.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isSwahili) "Tuma Jaribio Sasa" else "Send Live Test SMS")
                }
            }
        }

        // UPESI OTP Verification Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        ) {
            val normalizedOtp = SmsPartsCalculator.normalizeTanzaniaPhone(otpPhoneInput)
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (isSwahili) "Uthibitisho wa OTP (UPESI)" else "UPESI OTP Verification",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (state.activeOtpId.isNotBlank()) {
                        TextButton(onClick = {
                            otpCodeInput = ""
                            onResetOtp()
                        }) {
                            Text(if (isSwahili) "Weka Upya" else "Reset")
                        }
                    }
                }
                OutlinedTextField(
                    enabled = canSendSms && !state.isBusy,
                    value = otpPhoneInput,
                    onValueChange = { otpPhoneInput = it },
                    label = { Text(if (isSwahili) "Namba ya Simu ya OTP (07XX / 255...)" else "OTP Phone Number (07XX / 255...)") },
                    trailingIcon = {
                        ContactPhonePickerIconButton(
                            isSwahili = isSwahili,
                            onContactPicked = { picked -> otpPhoneInput = picked.phone },
                            tag = "sms_otp_phone_picker_button"
                        )
                    },
                    supportingText = {
                        if (otpPhoneInput.isNotBlank()) {
                            Text(
                                text = normalizedOtp?.let { "Normalized: $it" } ?: "Invalid Tanzania format",
                                color = if (normalizedOtp != null) posColors.success else posColors.danger
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("sms_otp_phone_input")
                )
                Button(
                    enabled = canSendSms && !state.isBusy && cfg?.connected == true && normalizedOtp != null,
                    onClick = { onSendOtp(normalizedOtp!!) },
                    modifier = Modifier.fillMaxWidth().testTag("sms_otp_send_button")
                ) {
                    Text(if (isSwahili) "Tuma Namba ya OTP" else "Send OTP Code")
                }

                if (state.activeOtpId.isNotBlank()) {
                    Text(
                        if (isSwahili) {
                            "OTP imetumwa kwenda ${state.activeOtpPhone} (inaisha ndani ya sek ${state.activeOtpExpiresInSec})."
                        } else {
                            "OTP sent to ${state.activeOtpPhone} (expires in ${state.activeOtpExpiresInSec}s)."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                    OutlinedTextField(
                        enabled = canSendSms && !state.isBusy && !state.otpVerified,
                        value = otpCodeInput,
                        onValueChange = { otpCodeInput = it.filter(Char::isDigit).take(8) },
                        label = { Text(if (isSwahili) "Weka Koodi ya OTP" else "Enter OTP Code") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("sms_otp_code_input")
                    )
                    if (!state.otpVerified) {
                        OutlinedButton(
                            enabled = canSendSms && !state.isBusy && otpCodeInput.length >= 4,
                            onClick = { onVerifyOtp(state.activeOtpId, otpCodeInput) },
                            modifier = Modifier.fillMaxWidth().testTag("sms_otp_verify_button")
                        ) {
                            Text(if (isSwahili) "Thibitisha OTP" else "Verify OTP")
                        }
                    } else {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.testTag("sms_otp_verified_label")
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = "OTP verified", tint = posColors.success, modifier = Modifier.size(18.dp))
                            Text(
                                if (isSwahili) "Namba imethibitishwa kwa OTP!" else "Phone verified via UPESI OTP!",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = posColors.success
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDisconnectDialog) {
        AlertDialog(
            onDismissRequest = { showDisconnectDialog = false },
            title = { Text(if (isSwahili) "Tenganisha UPESI SMS?" else "Disconnect UPESI SMS?") },
            text = {
                Text(
                    if (cfg?.backendBaseUrl?.let { UpesiSmsGatewayClient.isDirectUpesiUrl(it) } == true || useDirectUpesi) {
                        if (isSwahili) {
                            "Ufunguo wa API uliosimbwa utafutwa kutoka kwenye Android Keystore ya kifaa hiki. Historia ya ujumbe itabaki salama."
                        } else {
                            "The encrypted UPESI API key will be wiped from this device's Android Keystore. Existing SMS audit history stays preserved."
                        }
                    } else {
                        if (isSwahili) {
                            "Ufunguo wa API uliosimbwa utafutwa kutoka kwenye seva. Historia ya ujumbe itabaki salama."
                        } else {
                            "The encrypted UPESI API key will be removed from the backend vault. Existing SMS audit history stays preserved."
                        }
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDisconnectDialog = false
                        onDisconnect()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = posColors.danger)
                ) { Text(if (isSwahili) "Ondoa" else "Disconnect") }
            },
            dismissButton = {
                TextButton(onClick = { showDisconnectDialog = false }) {
                    Text(if (isSwahili) "Ghairi" else "Cancel")
                }
            }
        )
    }
}

internal fun parseSenderIdsJson(rawJson: String): List<String> {
    if (rawJson.isBlank()) return emptyList()
    return runCatching {
        val arr = org.json.JSONArray(rawJson)
        buildList {
            for (i in 0 until arr.length()) {
                val s = arr.optString(i)
                if (s.isNotBlank()) add(s)
            }
        }
    }.getOrDefault(emptyList())
}

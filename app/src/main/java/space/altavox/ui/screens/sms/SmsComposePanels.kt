package space.altavox.ui.screens.sms

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import space.altavox.data.sms.BulkSmsTarget
import java.time.ZoneId
import space.altavox.domain.finance.CustomerDebtEngine
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Sale
import space.altavox.domain.sms.SmsCategory
import space.altavox.domain.sms.SmsEncodingType
import space.altavox.domain.sms.SmsIntelligenceEngine
import space.altavox.domain.sms.SmsPartsCalculator
import space.altavox.domain.sms.SmsRecipientParser
import space.altavox.domain.sms.SmsTemplateEngine
import space.altavox.domain.sms.SmsMessageFooter
import space.altavox.domain.sms.SmsMessageLanguage
import space.altavox.domain.sms.SmsMessageLanguageResolver
import space.altavox.ui.components.ContactPhonePickerIconButton
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SmsSingleComposePanel(
    businessName: String,
    businessSupportPhone: String = "",
    currency: String,
    customers: List<Customer>,
    isSwahili: Boolean,
    canSendSms: Boolean,
    state: SmsCenterUiState,
    onSendSingle: (
        rawPhone: String,
        message: String,
        category: SmsCategory,
        senderId: String,
        templateCode: String,
        customerId: String,
        customerName: String,
        messageLanguage: String
    ) -> Unit,
    sales: List<Sale> = emptyList(),
    businessTimezone: String = "Africa/Dar_es_Salaam"
) {
    val posColors = LocalPosColors.current
    val cfg = state.config
    var selectedCustomer by remember { mutableStateOf<Customer?>(null) }
    var customerFilter by remember { mutableStateOf("") }
    var phoneInput by remember { mutableStateOf("") }
    var messageInput by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(SmsCategory.CUSTOM) }
    var selectedTemplateCode by remember { mutableStateOf("") }
    var messageLanguageMode by remember { mutableStateOf("AUTO") }
    var senderIdInput by remember(cfg?.defaultSenderId, state.senderIds) {
        mutableStateOf(
            cfg?.defaultSenderId?.takeIf { it.isNotBlank() }
                ?: state.senderIds.firstOrNull()?.senderId
                ?: parseSenderIdsJson(cfg?.senderIdsJson.orEmpty()).firstOrNull().orEmpty()
        )
    }
    var showConfirmDialog by remember { mutableStateOf(false) }

    fun buildMessageVariables(customer: Customer?, language: SmsMessageLanguage): Map<String, String> {
        if (customer == null) {
            return mapOf(
                "business_name" to businessName.ifBlank { "Universal POS" },
                "business_support_phone" to businessSupportPhone,
                "support_contact" to businessSupportPhone,
                "currency" to currency
            )
        }
        val zone = runCatching { ZoneId.of(businessTimezone) }
            .getOrDefault(ZoneId.of("Africa/Dar_es_Salaam"))
        return CustomerDebtEngine.buildSmsMessageVariables(
            customer = customer,
            sales = sales,
            businessName = businessName,
            currency = currency,
            supportPhone = businessSupportPhone,
            languageOverride = language.code,
            zoneId = zone
        ).toMutableMap().apply {
            this["due_date"] = this["due_date"]?.let { SmsTemplateEngine.formatFullDate(it, language) }.orEmpty()
        }
    }

    val availableSenders = remember(state.senderIds, cfg?.senderIdsJson) {
        val remote = state.senderIds.map { it.senderId }
        if (remote.isNotEmpty()) remote else parseSenderIdsJson(cfg?.senderIdsJson.orEmpty())
    }
    val matchingCustomers = remember(customers, customerFilter) {
        val q = customerFilter.trim()
        customers.filter { cust ->
            cust.phone.isNotBlank() && (
                q.isBlank() ||
                    cust.name.contains(q, ignoreCase = true) ||
                    cust.phone.contains(q, ignoreCase = true)
                )
        }.take(8)
    }
    val normalizedPhone = remember(phoneInput) { SmsPartsCalculator.normalizeTanzaniaPhone(phoneInput) }
    val resolvedMessageLanguage = SmsMessageLanguageResolver.resolve(
        manualOverride = messageLanguageMode.takeIf { it != "AUTO" },
        customerPreference = selectedCustomer?.preferredMessageLanguage
    )
    val messageWithSupportFooter = remember(messageInput, selectedCategory, businessSupportPhone, resolvedMessageLanguage) {
        SmsMessageFooter.appendIfRequired(
            message = messageInput,
            category = selectedCategory,
            businessSupportPhone = businessSupportPhone,
            language = resolvedMessageLanguage
        )
    }
    val finalMessage = messageWithSupportFooter.orEmpty()
    val metrics = remember(finalMessage) { SmsPartsCalculator.calculate(finalMessage) }
    val unresolvedVars = remember(finalMessage) { SmsTemplateEngine.extractUnresolvedPlaceholders(finalMessage) }
    val intelligence = remember(finalMessage, normalizedPhone, state.records) {
        SmsIntelligenceEngine.analyze(
            message = finalMessage,
            normalizedPhone = normalizedPhone,
            recentRecords = state.records
        )
    }
    val canSubmit = canSendSms && !state.isBusy && normalizedPhone != null &&
        messageWithSupportFooter != null && metrics.isValid && unresolvedVars.isEmpty() && !intelligence.hasBlockingRisk

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!canSendSms) {
            SmsPermissionNoticeCard(
                message = if (isSwahili) {
                    "Huna ruhusa ya kutuma SMS (SMS_SEND)."
                } else {
                    "Your role does not have permission to send SMS (SMS_SEND)."
                }
            )
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (isSwahili) "Chagua Mteja au Weka Namba" else "Recipient Selection (Tanzania E.164)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    enabled = canSendSms && !state.isBusy,
                    value = customerFilter,
                    onValueChange = { customerFilter = it },
                    label = { Text(if (isSwahili) "Tafuta mteja aliye na namba" else "Search customer with phone") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("sms_customer_search_input")
                )
                if (matchingCustomers.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        matchingCustomers.forEach { cust ->
                            val isSelected = selectedCustomer?.id == cust.id
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedCustomer = if (isSelected) null else cust
                                    if (!isSelected) {
                                        phoneInput = cust.phone
                                        val tpl = state.templates.firstOrNull { it.code == selectedTemplateCode }
                                        if (tpl != null) {
                                            val language = SmsMessageLanguageResolver.resolve(
                                                manualOverride = messageLanguageMode.takeIf { it != "AUTO" },
                                                customerPreference = cust.preferredMessageLanguage
                                            )
                                            val vars = buildMessageVariables(cust, language)
                                            val effectiveTemplate = if (
                                                tpl.code == "DEBT_REMINDER" && (vars["debt_count"]?.toIntOrNull() ?: 0) > 1
                                            ) state.templates.firstOrNull { it.code == "DEBT_SUMMARY" } ?: tpl else tpl
                                            selectedTemplateCode = effectiveTemplate.code
                                            selectedCategory = SmsCategory.fromCode(effectiveTemplate.category)
                                            messageInput = SmsTemplateEngine.render(
                                                if (language.code == "sw") effectiveTemplate.bodySw else effectiveTemplate.bodyEn,
                                                vars
                                            )
                                        }
                                    }
                                },
                                label = {
                                    Text(
                                        if (cust.outstandingBalanceMinor > 0L) {
                                            "${cust.name} (${MoneyFormatter.format(cust.outstandingBalanceMinor, currency)})"
                                        } else {
                                            cust.name
                                        }
                                    )
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    enabled = canSendSms && !state.isBusy,
                    value = phoneInput,
                    onValueChange = { phoneInput = it },
                    label = { Text(if (isSwahili) "Namba ya Simu (07XX / +255...)" else "Phone Number (07XX / 06XX / +255...)") },
                    trailingIcon = {
                        ContactPhonePickerIconButton(
                            isSwahili = isSwahili,
                            onContactPicked = { picked -> phoneInput = picked.phone },
                            tag = "sms_single_phone_picker_button"
                        )
                    },
                    isError = phoneInput.isNotBlank() && normalizedPhone == null,
                    supportingText = {
                        if (phoneInput.isNotBlank()) {
                            Text(
                                text = normalizedPhone?.let {
                                    if (isSwahili) "Namba halali: $it" else "Normalized: $it"
                                } ?: if (isSwahili) {
                                    "Weka namba sahihi ya Tanzania (mf. 0712345678 au 255712345678)"
                                } else {
                                    "Enter a valid Tanzania number (e.g. 0712345678 or 255712345678)"
                                },
                                color = if (normalizedPhone != null) posColors.success else posColors.danger
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("sms_single_phone_input")
                )
            }
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (isSwahili) "Jaza kutoka Templeti" else "Quick Template Autofill",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(if (isSwahili) "Lugha ya ujumbe (haibadilishi lugha ya App)" else "Message language (does not change App language)", style = MaterialTheme.typography.labelSmall)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = messageLanguageMode == "AUTO",
                        onClick = {
                            messageLanguageMode = "AUTO"
                            val tpl = state.templates.firstOrNull { it.code == selectedTemplateCode }
                            if (tpl != null) {
                                val language = SmsMessageLanguageResolver.resolve(customerPreference = selectedCustomer?.preferredMessageLanguage)
                                val vars = buildMessageVariables(selectedCustomer, language)
                                messageInput = SmsTemplateEngine.render(if (language.code == "sw") tpl.bodySw else tpl.bodyEn, vars)
                            }
                        },
                        label = { Text(if (isSwahili) "Lugha ya mteja" else "Customer language") }
                    )
                    FilterChip(
                        selected = messageLanguageMode == "sw",
                        onClick = {
                            messageLanguageMode = "sw"
                            val tpl = state.templates.firstOrNull { it.code == selectedTemplateCode }
                            if (tpl != null) {
                                val vars = buildMessageVariables(selectedCustomer, SmsMessageLanguage.SWAHILI)
                                messageInput = SmsTemplateEngine.render(tpl.bodySw, vars)
                            }
                        },
                        label = { Text("Kiswahili") }
                    )
                    FilterChip(
                        selected = messageLanguageMode == "en",
                        onClick = {
                            messageLanguageMode = "en"
                            val tpl = state.templates.firstOrNull { it.code == selectedTemplateCode }
                            if (tpl != null) {
                                val vars = buildMessageVariables(selectedCustomer, SmsMessageLanguage.ENGLISH)
                                messageInput = SmsTemplateEngine.render(tpl.bodyEn, vars)
                            }
                        },
                        label = { Text("English") }
                    )
                }
                val usableTemplates = remember(state.templates) {
                    state.templates.filter { it.isActive && it.code != "OTP" }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    usableTemplates.forEach { tpl ->
                        FilterChip(
                            selected = selectedTemplateCode == tpl.code,
                            onClick = {
                                selectedTemplateCode = tpl.code
                                selectedCategory = SmsCategory.fromCode(tpl.category)
                                val cust = selectedCustomer
                                val language = SmsMessageLanguageResolver.resolve(
                                    manualOverride = messageLanguageMode.takeIf { it != "AUTO" },
                                    customerPreference = cust?.preferredMessageLanguage
                                )
                                val vars = buildMessageVariables(cust, language)
                                val effectiveTemplate = if (
                                    tpl.code == "DEBT_REMINDER" && (vars["debt_count"]?.toIntOrNull() ?: 0) > 1
                                ) state.templates.firstOrNull { it.code == "DEBT_SUMMARY" } ?: tpl else tpl
                                selectedTemplateCode = effectiveTemplate.code
                                selectedCategory = SmsCategory.fromCode(effectiveTemplate.category)
                                val rawBody = if (language.code == "sw") effectiveTemplate.bodySw else effectiveTemplate.bodyEn
                                messageInput = SmsTemplateEngine.render(rawBody, vars)
                            },
                            label = { Text(if (isSwahili) tpl.titleSw else tpl.titleEn) }
                        )
                    }
                }

                Text(
                    if (isSwahili) "Aina ya Ujumbe" else "Category",
                    style = MaterialTheme.typography.labelSmall,
                    color = posColors.mutedText
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        SmsCategory.CUSTOM,
                        SmsCategory.DEBT_REMINDER,
                        SmsCategory.PAYMENT_CONFIRMATION,
                        SmsCategory.INVOICE_NOTIFICATION,
                        SmsCategory.WELCOME
                    ).forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(if (isSwahili) cat.labelSw else cat.labelEn) }
                        )
                    }
                }

                if (availableSenders.isNotEmpty()) {
                    Text(
                        if (isSwahili) "Jina la Mtumaji (Sender ID)" else "Sender ID",
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.mutedText
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        availableSenders.forEach { sid ->
                            FilterChip(
                                selected = senderIdInput == sid,
                                onClick = { senderIdInput = sid },
                                label = { Text(sid) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    enabled = canSendSms && !state.isBusy,
                    value = messageInput,
                    onValueChange = { messageInput = it },
                    minLines = 4,
                    maxLines = 8,
                    label = { Text(if (isSwahili) "Ujumbe wa SMS" else "SMS Message Body") },
                    supportingText = { if (unresolvedVars.isNotEmpty()) Text((if (isSwahili) "Jaza vigezo vilivyobaki: " else "Resolve missing variables: ") + unresolvedVars.joinToString(", ")) },
                    isError = messageInput.isNotEmpty() && !metrics.isValid,
                    modifier = Modifier.fillMaxWidth().testTag("sms_single_message_input")
                )

                SmsPartsMeterCard(metrics = metrics, isSwahili = isSwahili)

                if (messageInput.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (intelligence.hasBlockingRisk) {
                            posColors.danger.copy(alpha = 0.12f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        },
                        modifier = Modifier.fillMaxWidth().testTag("sms_intelligence_guard_card")
                    ) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isSwahili) {
                                        "Lugha: ${intelligence.detectedLanguage.labelSw}"
                                    } else {
                                        "Language: ${intelligence.detectedLanguage.labelEn}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (intelligence.suggestedCategory != selectedCategory && intelligence.suggestedCategory != SmsCategory.CUSTOM) {
                                    TextButton(
                                        onClick = { selectedCategory = intelligence.suggestedCategory },
                                        modifier = Modifier.testTag("sms_apply_suggested_category")
                                    ) {
                                        val catLabel = if (isSwahili) intelligence.suggestedCategory.labelSw else intelligence.suggestedCategory.labelEn
                                        Text(if (isSwahili) "Tumia: $catLabel" else "Use: $catLabel", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                            intelligence.sensitiveFindings.forEach { finding ->
                                Text(
                                    text = if (isSwahili) finding.labelSw else finding.labelEn,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.danger,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            intelligence.duplicateWarning?.let { dup ->
                                Text(
                                    text = if (isSwahili) {
                                        "Tahadhari: Ujumbe sawa ulitumwa kwa namba hii dakika ${dup.minutesAgo} zilizopita (Ref: ${dup.matchingReference})."
                                    } else {
                                        "Duplicate alert: Identical SMS sent to this number ${dup.minutesAgo}m ago (Ref: ${dup.matchingReference})."
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.warning,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                if (messageWithSupportFooter == null && selectedCategory.requiresSupportFooter) {
                    Text(
                        if (isSwahili) "Weka namba sahihi ya msaada kwenye taarifa za biashara kabla ya kutuma ujumbe huu."
                        else "Set a valid business support number in business settings before sending this message.",
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.danger
                    )
                }

                if (unresolvedVars.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = posColors.warning.copy(alpha = 0.14f)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Warning, contentDescription = null, tint = posColors.warning, modifier = Modifier.size(18.dp))
                            Text(
                                if (isSwahili) {
                                    "Kuna alama ambazo hazijajazwa: ${unresolvedVars.joinToString(", ")}"
                                } else {
                                    "Unresolved template placeholders: ${unresolvedVars.joinToString(", ")}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = posColors.warning
                            )
                        }
                    }
                }

                Button(
                    enabled = canSubmit,
                    onClick = { showConfirmDialog = true },
                    modifier = Modifier.fillMaxWidth().testTag("sms_single_send_button")
                ) {
                    Icon(Icons.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (isSwahili) {
                            "Tuma SMS (${metrics.partsCount} sehemu)"
                        } else {
                            "Queue & Send SMS (${metrics.partsCount} part${if (metrics.partsCount == 1) "" else "s"})"
                        }
                    )
                }
            }
        }
    }

    if (showConfirmDialog && normalizedPhone != null) {
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            title = { Text(if (isSwahili) "Thibitisha Kutuma SMS" else "Confirm SMS Dispatch") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${if (isSwahili) "Kwenda" else "To"}: $normalizedPhone")
                    if (senderIdInput.isNotBlank()) {
                        Text("Sender ID: $senderIdInput")
                    }
                    Text("${metrics.partsCount} part(s) • ${metrics.encoding.name} • ${metrics.length} chars")
                    if (unresolvedVars.isNotEmpty()) {
                        Text(
                            if (isSwahili) {
                                "Kutuma kumesimamishwa hadi taarifa hizi zijazwe: ${unresolvedVars.joinToString(", ")}."
                            } else {
                                "Sending is blocked until these values are resolved: ${unresolvedVars.joinToString(", ")}."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = posColors.warning
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            finalMessage,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmDialog = false
                        onSendSingle(
                            normalizedPhone,
                            finalMessage,
                            selectedCategory,
                            senderIdInput,
                            selectedTemplateCode,
                            selectedCustomer?.id.orEmpty(),
                            selectedCustomer?.name.orEmpty(),
                            resolvedMessageLanguage.code
                        )
                    },
                    modifier = Modifier.testTag("sms_confirm_single_send")
                ) {
                    Text(if (isSwahili) "Tuma Sasa" else "Send Now")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) {
                    Text(if (isSwahili) "Ghairi" else "Cancel")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SmsBulkComposePanel(
    businessName: String,
    businessSupportPhone: String = "",
    currency: String,
    customers: List<Customer>,
    isSwahili: Boolean,
    canSendBulk: Boolean,
    state: SmsCenterUiState,
    onSendBulk: (
        senderId: String,
        templateBodySw: String,
        templateBodyEn: String,
        messageLanguageMode: String,
        targets: List<BulkSmsTarget>
    ) -> Unit,
    sales: List<Sale> = emptyList(),
    businessTimezone: String = "Africa/Dar_es_Salaam"
) {
    val posColors = LocalPosColors.current
    val cfg = state.config
    var audienceMode by remember { mutableStateOf("DEBTORS") } // ALL, DEBTORS, CREDIT_HOLD, VIP
    var searchQuery by remember { mutableStateOf("") }
    var excludedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pastedRecipientsRaw by remember { mutableStateOf("") }
    var messageTemplateSw by remember(businessName) {
        mutableStateOf("Habari {customer_name}, asante kwa kufanya biashara na ${businessName.ifBlank { "Universal POS" }}.")
    }
    var messageTemplateEn by remember(businessName) {
        mutableStateOf("Hello {customer_name}, thank you for shopping with ${businessName.ifBlank { "Universal POS" }}.")
    }
    var messageLanguageMode by remember { mutableStateOf("AUTO") }
    var templateEditorLanguage by remember { mutableStateOf("sw") }
    var selectedBulkTemplateCode by remember { mutableStateOf("") }
    val messageTemplate = if (templateEditorLanguage == "sw") messageTemplateSw else messageTemplateEn
    var senderIdInput by remember(cfg?.defaultSenderId, state.senderIds) {
        mutableStateOf(
            cfg?.defaultSenderId?.takeIf { it.isNotBlank() }
                ?: state.senderIds.firstOrNull()?.senderId
                ?: parseSenderIdsJson(cfg?.senderIdsJson.orEmpty()).firstOrNull().orEmpty()
        )
    }
    var showBulkConfirmDialog by remember { mutableStateOf(false) }

    val availableSenders = remember(state.senderIds, cfg?.senderIdsJson) {
        val remote = state.senderIds.map { it.senderId }
        if (remote.isNotEmpty()) remote else parseSenderIdsJson(cfg?.senderIdsJson.orEmpty())
    }
    val businessZone = remember(businessTimezone) {
        runCatching { ZoneId.of(businessTimezone) }.getOrDefault(ZoneId.of("Africa/Dar_es_Salaam"))
    }

    fun buildCustomerVariables(customer: Customer): Map<String, String> =
        CustomerDebtEngine.buildSmsMessageVariables(
            customer = customer,
            sales = sales,
            businessName = businessName,
            currency = currency,
            supportPhone = businessSupportPhone,
            zoneId = businessZone
        )

    val pastedParseResult = remember(pastedRecipientsRaw) {
        SmsRecipientParser.parseAndDeduplicate(pastedRecipientsRaw)
    }

    val eligibleCustomers = remember(customers, audienceMode, searchQuery) {
        if (audienceMode == "PASTE") return@remember emptyList()
        val q = searchQuery.trim()
        customers.filter { cust ->
            val phoneOk = SmsPartsCalculator.normalizeTanzaniaPhone(cust.phone) != null
            val audienceOk = when (audienceMode) {
                "DEBTORS" -> cust.outstandingBalanceMinor > 0L
                "CREDIT_HOLD" -> cust.status == "ON_HOLD" || cust.recoveryStage == "CREDIT_HOLD"
                "VIP" -> cust.customerType == "VIP" || cust.customerType == "WHOLESALE"
                else -> true
            }
            val queryOk = q.isBlank() || cust.name.contains(q, ignoreCase = true) || cust.phone.contains(q, ignoreCase = true)
            phoneOk && audienceOk && queryOk
        }
    }

    val selectedTargets = remember(audienceMode, eligibleCustomers, excludedIds, pastedParseResult, currency, businessName, businessSupportPhone, businessTimezone, sales, isSwahili) {
        if (audienceMode == "PASTE") {
            pastedParseResult.validRecipients.mapIndexed { idx, rec ->
                BulkSmsTarget(
                    customerId = "paste_${idx}_${rec.phoneNormalized}",
                    customerName = rec.displayName,
                    rawPhone = rec.phoneNormalized,
                    preferredMessageLanguage = "sw",
                    variables = mapOf(
                        "customer_name" to rec.displayName,
                        "business_name" to businessName.ifBlank { "Universal POS" },
                        "business_support_phone" to businessSupportPhone,
                        "support_contact" to businessSupportPhone,
                        "currency" to currency
                    )
                )
            }
        } else {
            val seenPhones = mutableSetOf<String>()
            eligibleCustomers.filter { it.id !in excludedIds }.mapNotNull { cust ->
                val e164 = SmsPartsCalculator.normalizeTanzaniaPhone(cust.phone) ?: return@mapNotNull null
                if (!seenPhones.add(e164)) return@mapNotNull null
                BulkSmsTarget(
                    customerId = cust.id,
                    customerName = cust.name,
                    rawPhone = e164,
                    preferredMessageLanguage = cust.preferredMessageLanguage,
                    variables = buildCustomerVariables(cust)
                )
            }
        }
    }

    LaunchedEffect(selectedBulkTemplateCode, selectedTargets, state.templates) {
        val hasMultipleDebts = selectedTargets.any { (it.variables["debt_count"]?.toIntOrNull() ?: 0) > 1 }
        if (selectedBulkTemplateCode == "DEBT_REMINDER" && hasMultipleDebts) {
            val summaryTemplate = state.templates.firstOrNull { it.code == "DEBT_SUMMARY" && it.isActive }
            if (summaryTemplate != null) {
                selectedBulkTemplateCode = summaryTemplate.code
                messageTemplateSw = summaryTemplate.bodySw
                messageTemplateEn = summaryTemplate.bodyEn
            }
        }
    }

    val sampleLanguage = SmsMessageLanguageResolver.resolve(
        manualOverride = messageLanguageMode.takeIf { it != "AUTO" },
        customerPreference = selectedTargets.firstOrNull()?.preferredMessageLanguage
    )
    val sampleBody = if (sampleLanguage.code == "sw") messageTemplateSw else messageTemplateEn
    val sampleRendered = remember(selectedTargets, sampleBody, businessName, currency, sampleLanguage) {
        val vars = (selectedTargets.firstOrNull()?.variables ?: mapOf(
            "customer_name" to "Asha",
            "business_name" to businessName.ifBlank { "Universal POS" },
            "business_support_phone" to businessSupportPhone,
            "support_contact" to businessSupportPhone,
            "currency" to currency,
            "amount" to "0",
            "balance" to "0"
        )).toMutableMap().apply {
            val localizedDebtDetails = if (sampleLanguage.code == "sw") this["debt_details_sw"] else this["debt_details_en"]
            if (!localizedDebtDetails.isNullOrBlank()) this["debt_details"] = localizedDebtDetails
            this["due_date"] = this["due_date"]?.let { SmsTemplateEngine.formatFullDate(it, sampleLanguage) }.orEmpty()
        }
        val rendered = SmsTemplateEngine.render(sampleBody, vars)
        SmsMessageFooter.appendIfRequired(
            message = rendered,
            category = SmsCategory.BULK_CAMPAIGN,
            businessSupportPhone = businessSupportPhone,
            language = sampleLanguage
        ).orEmpty()
    }
    val sampleUnresolved = remember(sampleRendered) { SmsTemplateEngine.extractUnresolvedPlaceholders(sampleRendered) }
    val sampleMetrics = remember(sampleRendered) { SmsPartsCalculator.calculate(sampleRendered) }
    val targetPreviews = remember(selectedTargets, messageTemplateSw, messageTemplateEn, messageLanguageMode) {
        selectedTargets.map { target ->
            val language = SmsMessageLanguageResolver.resolve(
                manualOverride = messageLanguageMode.takeIf { it != "AUTO" },
                customerPreference = target.preferredMessageLanguage
            )
            val body = if (language.code == "sw") messageTemplateSw else messageTemplateEn
            val vars = target.variables.toMutableMap().apply {
                val localizedDebtDetails = if (language.code == "sw") this["debt_details_sw"] else this["debt_details_en"]
                if (!localizedDebtDetails.isNullOrBlank()) this["debt_details"] = localizedDebtDetails
                this["due_date"] = this["due_date"]?.let { SmsTemplateEngine.formatFullDate(it, language) }.orEmpty()
            }
            val renderedTemplate = SmsTemplateEngine.render(body, vars)
            val rendered = SmsMessageFooter.appendIfRequired(
                message = renderedTemplate,
                category = SmsCategory.BULK_CAMPAIGN,
                businessSupportPhone = businessSupportPhone,
                language = language
            ).orEmpty()
            val unresolved = SmsTemplateEngine.extractUnresolvedPlaceholders(rendered).toMutableList().apply {
                if (rendered.isBlank() && businessSupportPhone.isBlank()) add("business_support_phone")
            }
            val metrics = SmsPartsCalculator.calculate(rendered)
            unresolved to metrics
        }
    }
    val invalidTargetCount = targetPreviews.count { it.first.isNotEmpty() || !it.second.isValid }
    val estimatedParts = targetPreviews.sumOf { it.second.partsCount.coerceAtLeast(1) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!canSendBulk) {
            SmsPermissionNoticeCard(
                message = if (isSwahili) {
                    "Huna ruhusa ya kutuma SMS kwa wengi (SMS_SEND_BULK)."
                } else {
                    "Your role does not have Bulk SMS permission (SMS_SEND_BULK)."
                }
            )
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.People, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        if (isSwahili) "Kundi la Wapokeaji" else "Bulk Audience Filter",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "DEBTORS" to (if (isSwahili) "Wenye Madeni" else "Debtors"),
                        "ALL" to (if (isSwahili) "Wateja Wote" else "All Valid Phones"),
                        "VIP" to "VIP / Wholesale",
                        "CREDIT_HOLD" to "Credit Hold",
                        "PASTE" to (if (isSwahili) "Bandika CSV/Namba" else "Paste CSV / Numbers")
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = audienceMode == key,
                            onClick = { audienceMode = key },
                            label = { Text(label) },
                            modifier = Modifier.testTag("sms_bulk_mode_${key.lowercase()}")
                        )
                    }
                }

                if (audienceMode == "PASTE") {
                    OutlinedTextField(
                        value = pastedRecipientsRaw,
                        onValueChange = { pastedRecipientsRaw = it },
                        label = {
                            Text(if (isSwahili) "Bandika CSV (Jina, 0712345678) au namba kwa mistari" else "Paste CSV (Name, 0712345678) or numbers per line")
                        },
                        minLines = 4,
                        modifier = Modifier.fillMaxWidth().testTag("sms_bulk_paste_input")
                    )
                    if (pastedRecipientsRaw.isNotBlank()) {
                        Text(
                            text = if (isSwahili) {
                                "Halali: ${pastedParseResult.validRecipients.size} • Zilizojirudia (zimeondolewa): ${pastedParseResult.duplicateCount} • Batili: ${pastedParseResult.invalidEntries.size}"
                            } else {
                                "Valid: ${pastedParseResult.validRecipients.size} • Duplicates removed: ${pastedParseResult.duplicateCount} • Invalid: ${pastedParseResult.invalidEntries.size}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (pastedParseResult.invalidEntries.isEmpty()) posColors.success else posColors.warning
                        )
                        if (pastedParseResult.invalidEntries.isNotEmpty()) {
                            Text(
                                text = (if (isSwahili) "Batili: " else "Invalid rows: ") + pastedParseResult.invalidEntries.take(5).joinToString(", "),
                                style = MaterialTheme.typography.labelSmall,
                                color = posColors.danger
                            )
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text(if (isSwahili) "Chuja orodha ya wateja" else "Filter recipient list") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("sms_bulk_filter_input")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (isSwahili) {
                            "${selectedTargets.size} wapokeaji wenye namba sahihi"
                        } else {
                            "${selectedTargets.size} unique verified recipient(s)"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = posColors.success,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    if (eligibleCustomers.isNotEmpty()) {
                        TextButton(
                            onClick = { excludedIds = emptySet() },
                            modifier = Modifier.testTag("sms_bulk_select_all")
                        ) {
                            Text(if (isSwahili) "Chagua Wote" else "Select All")
                        }
                        TextButton(
                            onClick = { excludedIds = eligibleCustomers.map { it.id }.toSet() },
                            modifier = Modifier.testTag("sms_bulk_clear_all")
                        ) {
                            Text(if (isSwahili) "Ondoa Wote" else "Clear")
                        }
                    }
                }

                eligibleCustomers.take(12).forEach { cust ->
                    val included = cust.id !in excludedIds
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = included,
                                onCheckedChange = { checked ->
                                    excludedIds = if (checked) excludedIds - cust.id else excludedIds + cust.id
                                }
                            )
                            Column {
                                Text(cust.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                Text(
                                    cust.phone,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFamily,
                                    color = posColors.mutedText
                                )
                            }
                        }
                        if (cust.outstandingBalanceMinor > 0L) {
                            Text(
                                MoneyFormatter.format(cust.outstandingBalanceMinor, currency),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFamily,
                                color = posColors.warning
                            )
                        }
                    }
                }
                if (eligibleCustomers.size > 12) {
                    Text(
                        if (isSwahili) {
                            "+ wateja wengine ${eligibleCustomers.size - 12} wamejumuishwa"
                        } else {
                            "+ ${eligibleCustomers.size - 12} additional customer(s) included"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.mutedText
                    )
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
                    if (isSwahili) "Ujumbe wa Kampeni ({customer_name}, {balance})" else "Campaign Message ({customer_name}, {balance})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(if (isSwahili) "Lugha ya kutuma" else "Delivery language", style = MaterialTheme.typography.labelSmall)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(selected = messageLanguageMode == "AUTO", onClick = { messageLanguageMode = "AUTO" }, label = { Text(if (isSwahili) "Lugha ya kila mteja" else "Each customer's language") })
                    FilterChip(selected = messageLanguageMode == "sw", onClick = { messageLanguageMode = "sw" }, label = { Text("Kiswahili") })
                    FilterChip(selected = messageLanguageMode == "en", onClick = { messageLanguageMode = "en" }, label = { Text("English") })
                }
                Text(if (isSwahili) "Lugha ya kuhariri templeti" else "Template language to edit", style = MaterialTheme.typography.labelSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = templateEditorLanguage == "sw", onClick = { templateEditorLanguage = "sw" }, label = { Text("Kiswahili") })
                    FilterChip(selected = templateEditorLanguage == "en", onClick = { templateEditorLanguage = "en" }, label = { Text("English") })
                }
                val bulkTemplates = remember(state.templates) {
                    state.templates.filter { it.isActive && it.code != "OTP" }
                }
                if (bulkTemplates.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        bulkTemplates.forEach { tpl ->
                            FilterChip(
                                selected = selectedBulkTemplateCode == tpl.code,
                                onClick = {
                                    val hasMultipleDebts = selectedTargets.any { (it.variables["debt_count"]?.toIntOrNull() ?: 0) > 1 }
                                    val effectiveTemplate = if (tpl.code == "DEBT_REMINDER" && hasMultipleDebts) {
                                        state.templates.firstOrNull { it.code == "DEBT_SUMMARY" && it.isActive } ?: tpl
                                    } else tpl
                                    selectedBulkTemplateCode = effectiveTemplate.code
                                    messageTemplateSw = effectiveTemplate.bodySw
                                    messageTemplateEn = effectiveTemplate.bodyEn
                                },
                                label = { Text(if (isSwahili) tpl.titleSw else tpl.titleEn) },
                                modifier = Modifier.testTag("sms_bulk_tpl_${tpl.code.lowercase()}")
                            )
                        }
                    }
                }
                if (availableSenders.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        availableSenders.forEach { sid ->
                            FilterChip(
                                selected = senderIdInput == sid,
                                onClick = { senderIdInput = sid },
                                label = { Text(sid) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    enabled = canSendBulk && !state.isBusy,
                    value = messageTemplate,
                    onValueChange = { if (templateEditorLanguage == "sw") messageTemplateSw = it else messageTemplateEn = it },
                    minLines = 4,
                    maxLines = 8,
                    label = { Text(if (isSwahili) "Muundo wa SMS ya Wengi" else "Bulk Message Template") },
                    supportingText = { Text("Variables: {customer_name}, {business_name}, {currency}, {remaining_balance}, {due_date}, {debt_age_days}, {days_overdue}") },
                    modifier = Modifier.fillMaxWidth().testTag("sms_bulk_message_input")
                )

                Text(
                    if (isSwahili) "Mfano wa ujumbe:" else "Personalized preview:",
                    style = MaterialTheme.typography.labelSmall,
                    color = posColors.mutedText
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(sampleRendered, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                }

                SmsPartsMeterCard(metrics = sampleMetrics, isSwahili = isSwahili)
                Text(
                    if (isSwahili) "Makadirio ya jumla: $estimatedParts sehemu za SMS kwa wapokeaji ${selectedTargets.size}." else "Estimated total: $estimatedParts SMS parts for ${selectedTargets.size} recipients.",
                    style = MaterialTheme.typography.labelSmall,
                    color = posColors.mutedText
                )
                if (invalidTargetCount > 0) {
                    Text(
                        if (isSwahili) "Kuna wapokeaji $invalidTargetCount wenye taarifa za template ambazo hazijakamilika. Kamilisha taarifa kabla ya kutuma." else "$invalidTargetCount recipients have unresolved template values or messages over the provider limit. Complete the data before sending.",
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.warning
                    )
                }

                Button(
                    enabled = canSendBulk && !state.isBusy && selectedTargets.isNotEmpty() && invalidTargetCount == 0 && sampleMetrics.isValid,
                    onClick = { showBulkConfirmDialog = true },
                    modifier = Modifier.fillMaxWidth().testTag("sms_bulk_send_button")
                ) {
                    Icon(Icons.Filled.Campaign, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (isSwahili) {
                            "Tuma kwa Wapokeaji ${selectedTargets.size} (~$estimatedParts sehemu)"
                        } else {
                            "Send Bulk to ${selectedTargets.size} Recipient(s) (~$estimatedParts parts)"
                        }
                    )
                }
            }
        }
    }

    if (showBulkConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showBulkConfirmDialog = false },
            title = { Text(if (isSwahili) "Thibitisha Kampeni ya SMS" else "Confirm Bulk SMS Dispatch") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Recipients: ${selectedTargets.size}")
                    Text("Estimated SMS parts: ~$estimatedParts")
                    if (cfg?.cachedBalanceCredits != null && cfg.cachedBalanceCredits < estimatedParts) {
                        Text(
                            "Warning: Cached balance (${"%.0f".format(cfg.cachedBalanceCredits)}) may be lower than estimated parts.",
                            color = posColors.warning,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (businessSupportPhone.isBlank()) {
                    Text(
                        if (isSwahili) "Namba ya msaada ya biashara haijawekwa. Ujumbe wa wateja utazuiwa."
                        else "Business support number is missing. Customer-facing messages will be blocked.",
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.danger
                    )
                }
                if (sampleUnresolved.isNotEmpty()) {
                        Text(
                            if (isSwahili) {
                                "Tahadhari: Alama ambazo hazijajazwa: ${sampleUnresolved.joinToString(", ")}"
                            } else {
                                "Warning: Unfilled placeholders in campaign: ${sampleUnresolved.joinToString(", ")}"
                            },
                            color = posColors.warning,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Text(
                        if (isSwahili) {
                            "Kila ujumbe utapewa namba ya kipekee ya ufuatiliaji (idempotency reference)."
                        } else {
                            "Each message is queued with a unique idempotency reference for safe offline retry."
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showBulkConfirmDialog = false
                        onSendBulk(senderIdInput, messageTemplateSw, messageTemplateEn, messageLanguageMode, selectedTargets)
                    },
                    modifier = Modifier.testTag("sms_confirm_bulk_send")
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isSwahili) "Thibitisha & Tuma" else "Confirm Dispatch")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBulkConfirmDialog = false }) {
                    Text(if (isSwahili) "Ghairi" else "Cancel")
                }
            }
        )
    }
}

@Composable
internal fun SmsPartsMeterCard(
    metrics: space.altavox.domain.sms.SmsPartsMetrics,
    isSwahili: Boolean
) {
    val posColors = LocalPosColors.current
    val progress = (metrics.partsCount / 5f).coerceIn(0f, 1f)
    val accent = when {
        !metrics.isValid && metrics.length > 0 -> posColors.danger
        metrics.partsCount >= 4 -> posColors.warning
        else -> MaterialTheme.colorScheme.primary
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth().testTag("sms_parts_meter")
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = "${if (metrics.encoding == SmsEncodingType.UNICODE) "Unicode" else "GSM-7"} • ${metrics.length}/${metrics.maxCharacters} chars",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFamily
                )
                Text(
                    text = if (isSwahili) {
                        "${metrics.partsCount}/5 sehemu • zimebaki ${metrics.remainingInCurrentPart}"
                    } else {
                        "${metrics.partsCount}/5 parts • ${metrics.remainingInCurrentPart} left in part"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    fontWeight = FontWeight.SemiBold
                )
            }
            LinearProgressIndicator(
                progress = { progress },
                color = accent,
                modifier = Modifier.fillMaxWidth()
            )
            if (metrics.rejectionReason.isNotBlank() && metrics.length > 0) {
                Text(metrics.rejectionReason, style = MaterialTheme.typography.labelSmall, color = posColors.danger)
            }
        }
    }
}

@Composable
internal fun SmsPermissionNoticeCard(message: String) {
    val posColors = LocalPosColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = posColors.warning.copy(alpha = 0.12f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Warning, contentDescription = null, tint = posColors.warning, modifier = Modifier.size(18.dp))
            Text(message, style = MaterialTheme.typography.bodySmall, color = posColors.warning)
        }
    }
}

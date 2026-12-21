package space.altavox.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.LocalDate
import java.time.ZoneId
import space.altavox.domain.finance.CustomerDebtEngine
import space.altavox.domain.finance.DashboardDisplayHelper
import space.altavox.domain.finance.DebtRecoveryStage
import space.altavox.domain.finance.DebtTimelineEntryType
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.Business
import space.altavox.domain.model.Customer
import space.altavox.domain.model.DebtFollowUpAction
import space.altavox.domain.model.DebtReminder
import space.altavox.domain.model.PartyPayment
import space.altavox.domain.model.PromiseToPay
import space.altavox.domain.model.Sale
import space.altavox.ui.components.PosStatusBadge
import space.altavox.ui.export.ReceiptAndExportHelper
import space.altavox.ui.theme.LocalPosColors

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun CustomerDebtLedgerDialog(
    business: Business?,
    customer: Customer,
    sales: List<Sale>,
    partyPayments: List<PartyPayment>,
    promisesToPay: List<PromiseToPay>,
    debtFollowUps: List<DebtFollowUpAction>,
    debtReminders: List<DebtReminder>,
    currency: String,
    tz: String,
    isSwahili: Boolean,
    canRecordPayment: Boolean,
    canReversePayment: Boolean,
    canManageRecovery: Boolean,
    canExport: Boolean,
    onCollectPayment: () -> Unit,
    onReversePayment: (PartyPayment, String) -> Unit,
    onSavePromise: (PromiseToPay) -> Unit,
    onSaveReminder: (DebtReminder) -> Unit,
    onUpdateRecovery: (recoveryStage: String, status: String?, isDisputed: Boolean?, notes: String?) -> Unit,
    onLogFollowUp: (DebtFollowUpAction) -> Unit,
    onNotify: (String) -> Unit,
    onDismiss: () -> Unit,
    hideAmounts: Boolean = false,
    onSendCloudSms: ((Customer, String, String, String) -> Unit)? = null
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val posColors = LocalPosColors.current
    fun displayMoney(amountMinor: Long): String =
        DashboardDisplayHelper.maskIfHidden(MoneyFormatter.format(amountMinor, currency), hideAmounts)
    val zoneId = remember(tz) { runCatching { ZoneId.of(tz) }.getOrElse { ZoneId.systemDefault() } }
    val today = remember(zoneId) { LocalDate.now(zoneId) }

    var activeTab by remember { mutableIntStateOf(0) }
    var reminderLangSw by remember { mutableStateOf(isSwahili) }
    var reverseTarget by remember { mutableStateOf<PartyPayment?>(null) }
    var reverseReason by remember { mutableStateOf("") }

    var promiseAmtInput by remember(customer.id) {
        mutableStateOf(
            customer.outstandingBalanceMinor.takeIf { it > 0L }?.let { MoneyFormatter.minorToPlainInput(it, currency) }.orEmpty()
        )
    }
    var promiseDateIso by remember(customer.id, today) { mutableStateOf(today.plusDays(7).toString()) }
    var promiseNote by remember { mutableStateOf("") }

    var selectedStage by remember(customer.id, customer.recoveryStage) {
        mutableStateOf(DebtRecoveryStage.fromRaw(customer.recoveryStage))
    }
    var selectedStatus by remember(customer.id, customer.status) { mutableStateOf(customer.status.ifBlank { "ACTIVE" }) }
    var isDisputed by remember(customer.id, customer.isDisputed) { mutableStateOf(customer.isDisputed) }
    var recoveryNote by remember(customer.id, customer.notes) { mutableStateOf(customer.notes) }

    val summary = remember(customer, sales, partyPayments, promisesToPay, today) {
        CustomerDebtEngine.summarizeCustomerDebt(customer, sales, partyPayments, promisesToPay, today)
    }
    val timeline = remember(customer, sales, partyPayments, promisesToPay, debtFollowUps, zoneId) {
        CustomerDebtEngine.buildCustomerTimeline(customer, sales, partyPayments, promisesToPay, debtFollowUps, zoneId).reversed()
    }
    val custPaymentsById = remember(partyPayments, customer.id) {
        partyPayments.filter { it.partyId == customer.id && it.direction == "IN" }.associateBy { "pay_${it.id}" }
    }
    val custReminders = remember(debtReminders, customer.id) {
        debtReminders.filter { it.customerId == customer.id }
    }
    val custPromises = remember(promisesToPay, customer.id) {
        promisesToPay.filter { it.customerId == customer.id }
    }
    val custFollowUps = remember(debtFollowUps, customer.id) {
        debtFollowUps.filter { it.customerId == customer.id }
    }

    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            val headers = listOf("Date", "Type", "Reference", "Description", "Debit ($currency)", "Credit ($currency)", "Running Bal ($currency)")
            val rows = timeline.reversed().map { entry ->
                listOf(
                    entry.dateIso,
                    entry.type.name,
                    entry.reference,
                    entry.description,
                    MoneyFormatter.format(entry.debitMinor, currency),
                    MoneyFormatter.format(entry.creditMinor, currency),
                    MoneyFormatter.format(entry.runningBalanceMinor, currency)
                )
            }
            val csv = ReceiptAndExportHelper.buildGenericCsv("${customer.name} Debt Statement", headers, rows)
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
                    ?: error("Unable to open CSV stream")
            }.onSuccess { onNotify("Customer statement exported (.csv)") }
                .onFailure { onNotify("CSV export failed: ${it.message}") }
        }
    }

    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) {
            val headers = listOf("Date", "Ref", "Particulars", "Debit", "Credit", "Balance")
            val rows = timeline.reversed().map { entry ->
                listOf(
                    entry.dateIso,
                    entry.reference,
                    entry.description.take(40),
                    if (entry.debitMinor > 0L) MoneyFormatter.format(entry.debitMinor, currency) else "-",
                    if (entry.creditMinor > 0L) MoneyFormatter.format(entry.creditMinor, currency) else "-",
                    MoneyFormatter.format(entry.runningBalanceMinor, currency)
                )
            }
            ReceiptAndExportHelper.writeTabularReportPdfToUri(
                context = context,
                uri = uri,
                businessName = business?.name ?: "Universal POS",
                businessMeta = "Customer: ${customer.name} ${if (customer.phone.isNotBlank()) "(${customer.phone})" else ""}",
                title = "Customer Debt Statement",
                subtitle = "${customer.name} • Balance: ${MoneyFormatter.format(summary.authoritativeOutstandingMinor, currency)}",
                kpis = listOf(
                    "Outstanding" to MoneyFormatter.format(summary.authoritativeOutstandingMinor, currency),
                    "Overdue" to MoneyFormatter.format(summary.overdueMinor, currency),
                    "Open Invoices" to summary.openInvoices.size.toString()
                ),
                headers = headers,
                rows = rows,
                rightAlignedColumns = setOf(3, 4, 5),
                business = business
            ).onSuccess { onNotify("Customer statement exported (.pdf)") }
                .onFailure { onNotify("PDF export failed: ${it.message}") }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.95f).heightIn(max = 760.dp).testTag("customer_debt_ledger_dialog"),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.background
        ) {
            Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(customer.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            listOfNotNull(
                                customer.phone.takeIf { it.isNotBlank() },
                                customer.secondaryPhone.takeIf { it.isNotBlank() },
                                customer.customerType
                            ).joinToString(" • ").ifBlank { if (isSwahili) "Akaunti ya Mteja" else "Customer Account" },
                            style = MaterialTheme.typography.labelSmall,
                            color = posColors.mutedText
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (canRecordPayment && summary.authoritativeOutstandingMinor > 0L) {
                            Button(
                                onClick = onCollectPayment,
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("ledger_collect_button")
                            ) {
                                Icon(Icons.Filled.Payments, contentDescription = "Collect payment", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (isSwahili) "Pokea" else "Collect")
                            }
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize().testTag("ledger_close_button")) {
                            Icon(Icons.Filled.Close, contentDescription = "Close debt ledger")
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, posColors.border)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(if (isSwahili) "Salio la Deni" else "Balance Due", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                            Text(
                                displayMoney(summary.authoritativeOutstandingMinor),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (summary.overdueMinor > 0L) posColors.danger else posColors.warning
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(if (isSwahili) "Yamechelewa" else "Overdue", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                            Text(
                                displayMoney(summary.overdueMinor),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (summary.overdueMinor > 0L) posColors.danger else posColors.success
                            )
                        }
                        if (canExport) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                OutlinedButton(
                                    onClick = { pdfLauncher.launch("${customer.name.replace(" ", "_")}_statement.pdf") },
                                    modifier = Modifier.testTag("ledger_export_pdf")
                                ) {
                                    Icon(Icons.Filled.Upload, contentDescription = "Export PDF statement", modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(2.dp))
                                    Text("PDF", style = MaterialTheme.typography.labelSmall)
                                }
                                OutlinedButton(
                                    onClick = { csvLauncher.launch("${customer.name.replace(" ", "_")}_statement.csv") },
                                    modifier = Modifier.testTag("ledger_export_csv")
                                ) {
                                    Text("CSV", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }

                SecondaryTabRow(selectedTabIndex = activeTab) {
                    Tab(
                        selected = activeTab == 0,
                        onClick = {
                            if (activeTab != 0) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            activeTab = 0
                        },
                        text = { Text(if (isSwahili) "Miamala (${timeline.size})" else "Statement (${timeline.size})") },
                        modifier = Modifier.testTag("ledger_tab_statement")
                    )
                    Tab(
                        selected = activeTab == 1,
                        onClick = {
                            if (activeTab != 1) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            activeTab = 1
                        },
                        text = { Text(if (isSwahili) "Ankara (${summary.openInvoices.size})" else "Invoices (${summary.openInvoices.size})") },
                        modifier = Modifier.testTag("ledger_tab_invoices")
                    )
                    Tab(
                        selected = activeTab == 2,
                        onClick = {
                            if (activeTab != 2) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            activeTab = 2
                        },
                        text = { Text(if (isSwahili) "Ahadi & Ufuatiliaji" else "Promises & Recovery") },
                        modifier = Modifier.testTag("ledger_tab_recovery")
                    )
                }

                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when (activeTab) {
                        0 -> {
                            if (timeline.isEmpty()) {
                                Text(
                                    if (isSwahili) "Hakuna miamala ya mkopo bado." else "No credit ledger entries recorded yet.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = posColors.mutedText
                                )
                            } else {
                                timeline.forEach { entry ->
                                    val matchingPayment = custPaymentsById[entry.id]
                                    val canShowReverse = canReversePayment &&
                                        entry.type == DebtTimelineEntryType.PAYMENT &&
                                        !entry.isReversed &&
                                        matchingPayment != null &&
                                        !matchingPayment.isReversalEntry &&
                                        !matchingPayment.status.equals("REVERSED", ignoreCase = true)

                                    Card(
                                        shape = RoundedCornerShape(10.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text("${entry.dateIso} • ${entry.reference}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                                Text(entry.description, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                            }
                                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                if (entry.debitMinor > 0L) {
                                                    Text(
                                                        if (hideAmounts) displayMoney(entry.debitMinor) else "+${displayMoney(entry.debitMinor)}",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = posColors.danger,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                } else if (entry.creditMinor > 0L) {
                                                    Text(
                                                        if (hideAmounts) displayMoney(entry.creditMinor) else "-${displayMoney(entry.creditMinor)}",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = posColors.success,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                                Text(
                                                    "${if (isSwahili) "Salio" else "Bal"}: ${displayMoney(entry.runningBalanceMinor)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = posColors.mutedText
                                                )
                                                if (canShowReverse && matchingPayment != null) {
                                                    TextButton(
                                                        onClick = {
                                                            reverseReason = ""
                                                            reverseTarget = matchingPayment
                                                        },
                                                        modifier = Modifier.testTag("reverse_payment_${matchingPayment.id}")
                                                    ) {
                                                        Icon(Icons.Filled.Undo, contentDescription = "Reverse payment", modifier = Modifier.size(14.dp), tint = posColors.danger)
                                                        Spacer(Modifier.width(4.dp))
                                                        Text(if (isSwahili) "Batilisha" else "Reverse", color = posColors.danger, style = MaterialTheme.typography.labelSmall)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        1 -> {
                            if (summary.openInvoices.isEmpty()) {
                                Text(
                                    if (isSwahili) "Hakuna ankara zinazodaiwa." else "No open unpaid invoices.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = posColors.mutedText
                                )
                            } else {
                                summary.openInvoices.forEach { inv ->
                                    val s = inv.sale
                                    Card(
                                        shape = RoundedCornerShape(10.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                    ) {
                                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                                Text(s.receiptNumber.ifBlank { s.id.take(8) }, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                                PosStatusBadge(
                                                    label = "${s.paymentStatus} • ${if (isSwahili) inv.bucket.swahiliLabel else inv.bucket.label}",
                                                    foreground = if (inv.isOverdue) posColors.danger else posColors.warning,
                                                    container = if (inv.isOverdue) MaterialTheme.colorScheme.errorContainer else posColors.warningContainer
                                                )
                                            }
                                            Text(
                                                "${if (isSwahili) "Jumla" else "Total"}: ${displayMoney(s.totalMinor)} • " +
                                                    "${if (isSwahili) "Limelipwa" else "Paid"}: ${displayMoney(inv.paidMinor)} • " +
                                                    "${if (isSwahili) "Baki" else "Due"}: ${displayMoney(inv.unpaidMinor)}",
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                            if (s.dueDateIso.isNotBlank()) {
                                                val overdueSuffix = inv.daysOverdue?.takeIf { it > 0 }?.let { days ->
                                                    if (isSwahili) " (siku $days zimepita)" else " ($days days overdue)"
                                                }.orEmpty()
                                                Text(
                                                    "${if (isSwahili) "Tarehe ya mwisho" else "Due date"}: ${s.dueDateIso.take(10)}$overdueSuffix",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (inv.isOverdue) posColors.danger else posColors.mutedText
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        else -> {
                            val normalizedPhone = customer.normalizedPhone.ifBlank {
                                CustomerDebtEngine.normalizeAndFormatPhone(customer.phone).first
                            }
                            val dialNumber = if (normalizedPhone.isNotBlank()) "+$normalizedPhone" else customer.phone.trim()
                            val primaryInv = summary.openInvoices.firstOrNull()
                            val renderedReminder = CustomerDebtEngine.renderReminderMessage(
                                business = business,
                                customer = customer,
                                amountDueMinor = summary.authoritativeOutstandingMinor,
                                dueDateIso = primaryInv?.sale?.dueDateIso.orEmpty(),
                                invoiceRef = primaryInv?.sale?.receiptNumber.orEmpty(),
                                isSwahili = reminderLangSw
                            )

                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(if (isSwahili) "Tuma Kikumbusho" else "Send Smart Reminder", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            FilterChip(selected = !reminderLangSw, onClick = { reminderLangSw = false }, label = { Text("EN") })
                                            FilterChip(selected = reminderLangSw, onClick = { reminderLangSw = true }, label = { Text("SW") })
                                        }
                                    }
                                    Text(renderedReminder, style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        if (dialNumber.isNotBlank()) {
                                            OutlinedButton(onClick = {
                                                runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$dialNumber"))) }
                                                onLogFollowUp(
                                                    DebtFollowUpAction(
                                                        businessId = business?.id.orEmpty(),
                                                        customerId = customer.id,
                                                        customerName = customer.name,
                                                        channel = "CALL",
                                                        outcome = "REMINDER_SENT",
                                                        note = "Dialed $dialNumber",
                                                        actionEpochMs = System.currentTimeMillis()
                                                    )
                                                )
                                            }) {
                                                Icon(Icons.Filled.Call, contentDescription = "Call customer", modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Call")
                                            }
                                            OutlinedButton(onClick = {
                                                val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$dialNumber")).apply {
                                                    putExtra("sms_body", renderedReminder)
                                                }
                                                runCatching { context.startActivity(intent) }
                                                onLogFollowUp(
                                                    DebtFollowUpAction(
                                                        businessId = business?.id.orEmpty(),
                                                        customerId = customer.id,
                                                        customerName = customer.name,
                                                        channel = "SMS",
                                                        outcome = "REMINDER_SENT",
                                                        messagePreview = renderedReminder,
                                                        actionEpochMs = System.currentTimeMillis()
                                                    )
                                                )
                                            }) {
                                                Icon(Icons.Filled.Sms, contentDescription = "SMS customer", modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("SMS")
                                            }
                                            if (onSendCloudSms != null) {
                                                OutlinedButton(
                                                    onClick = {
                                                        onSendCloudSms(customer, dialNumber, renderedReminder, "")
                                                    },
                                                    modifier = Modifier.testTag("ledger_upesi_sms_button")
                                                ) {
                                                    Icon(Icons.Filled.Sms, contentDescription = "Send via UPESI SMS", modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("UPESI SMS")
                                                }
                                            }
                                        }
                                        OutlinedButton(onClick = {
                                            ReceiptAndExportHelper.shareWhatsAppOrReminder(context, dialNumber, "Payment Reminder", renderedReminder)
                                            onLogFollowUp(
                                                DebtFollowUpAction(
                                                    businessId = business?.id.orEmpty(),
                                                    customerId = customer.id,
                                                    customerName = customer.name,
                                                    channel = "WHATSAPP",
                                                    outcome = "REMINDER_SENT",
                                                    messagePreview = renderedReminder,
                                                    actionEpochMs = System.currentTimeMillis()
                                                )
                                            )
                                        }) {
                                            Icon(Icons.Filled.Share, contentDescription = "WhatsApp reminder", modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("WhatsApp")
                                        }
                                        if (summary.authoritativeOutstandingMinor > 0L) {
                                            OutlinedButton(onClick = {
                                                onSaveReminder(
                                                    DebtReminder(
                                                        businessId = business?.id.orEmpty(),
                                                        customerId = customer.id,
                                                        customerName = customer.name,
                                                        customerPhone = customer.phone,
                                                        saleId = primaryInv?.sale?.id.orEmpty(),
                                                        receiptNumber = primaryInv?.sale?.receiptNumber.orEmpty(),
                                                        title = "Collect ${MoneyFormatter.format(summary.authoritativeOutstandingMinor, currency)}",
                                                        message = renderedReminder,
                                                        channel = "PUSH",
                                                        scheduledEpochMs = System.currentTimeMillis() + 86_400_000L,
                                                        dueDateIso = primaryInv?.sale?.dueDateIso.orEmpty(),
                                                        amountDueMinor = summary.authoritativeOutstandingMinor,
                                                        status = "SCHEDULED"
                                                    )
                                                )
                                            }) {
                                                Icon(Icons.Filled.NotificationsActive, contentDescription = "Schedule reminder", modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(if (isSwahili) "Panga Kesho" else "Remind Tomorrow")
                                            }
                                        }
                                    }
                                    if (custReminders.isNotEmpty()) {
                                        Text("${custReminders.size} reminder(s) scheduled/logged", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                    }
                                }
                            }

                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(if (isSwahili) "Ahadi ya Kulipa (Promise to Pay)" else "Record Promise-to-Pay", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = promiseAmtInput,
                                            onValueChange = { promiseAmtInput = it },
                                            label = { Text("Amount ($currency)") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true,
                                            modifier = Modifier.weight(1f).testTag("promise_amount_input")
                                        )
                                        OutlinedTextField(
                                            value = promiseDateIso,
                                            onValueChange = { promiseDateIso = it },
                                            label = { Text("Promised Date (YYYY-MM-DD)") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f).testTag("promise_date_input")
                                        )
                                    }
                                    OutlinedTextField(
                                        value = promiseNote,
                                        onValueChange = { promiseNote = it },
                                        label = { Text(if (isSwahili) "Maelezo ya ahadi" else "Promise note") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Button(
                                        enabled = MoneyFormatter.parseInputToMinor(promiseAmtInput, currency) > 0L && promiseDateIso.trim().length >= 10,
                                        onClick = {
                                            val amt = MoneyFormatter.parseInputToMinor(promiseAmtInput, currency)
                                            onSavePromise(
                                                PromiseToPay(
                                                    businessId = business?.id.orEmpty(),
                                                    customerId = customer.id,
                                                    customerName = customer.name,
                                                    saleId = primaryInv?.sale?.id.orEmpty(),
                                                    receiptNumber = primaryInv?.sale?.receiptNumber.orEmpty(),
                                                    promisedAmountMinor = amt,
                                                    promisedDateIso = promiseDateIso.trim().take(10),
                                                    status = "OPEN",
                                                    note = promiseNote.trim()
                                                )
                                            )
                                            promiseNote = ""
                                        },
                                        modifier = Modifier.testTag("save_promise_button")
                                    ) {
                                        Text(if (isSwahili) "Hifadhi Ahadi" else "Save Promise")
                                    }
                                    custPromises.forEach { p ->
                                        val eval = CustomerDebtEngine.evaluatePromiseStatus(p, today)
                                        Text(
                                            "${p.promisedDateIso} • ${MoneyFormatter.format(p.promisedAmountMinor, currency)} • ${eval.name}" +
                                                if (p.note.isNotBlank()) " (${p.note})" else "",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (eval.name == "MISSED") posColors.danger else posColors.mutedText
                                        )
                                    }
                                }
                            }

                            if (canManageRecovery) {
                                Card(
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(if (isSwahili) "Hatua ya Ukusanyaji na Hali" else "Recovery Stage & Account Status", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            DebtRecoveryStage.entries.forEach { st ->
                                                FilterChip(
                                                    selected = selectedStage == st,
                                                    onClick = { selectedStage = st },
                                                    label = { Text(if (isSwahili) st.swahiliLabel else st.label, style = MaterialTheme.typography.labelSmall) }
                                                )
                                            }
                                        }
                                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            listOf("ACTIVE", "ON_HOLD", "SUSPENDED").forEach { st ->
                                                FilterChip(
                                                    selected = selectedStatus == st,
                                                    onClick = { selectedStatus = st },
                                                    label = { Text(st) }
                                                )
                                            }
                                        }
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Text(if (isSwahili) "Weka alama ya mgogoro (Disputed)" else "Flag account as Disputed", style = MaterialTheme.typography.bodySmall)
                                            Switch(checked = isDisputed, onCheckedChange = { isDisputed = it })
                                        }
                                        OutlinedTextField(
                                            value = recoveryNote,
                                            onValueChange = { recoveryNote = it },
                                            label = { Text(if (isSwahili) "Maelezo ya akaunti" else "Recovery / account notes") },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Button(
                                            onClick = { onUpdateRecovery(selectedStage.name, selectedStatus, isDisputed, recoveryNote.trim()) },
                                            modifier = Modifier.testTag("save_recovery_state_button")
                                        ) {
                                            Text(if (isSwahili) "Sasisha Hali" else "Update Recovery State")
                                        }
                                    }
                                }
                            }

                            if (custFollowUps.isNotEmpty()) {
                                HorizontalDivider()
                                Text(if (isSwahili) "Historia ya Ufuatiliaji" else "Follow-up Log", style = MaterialTheme.typography.labelLarge)
                                custFollowUps.take(10).forEach { f ->
                                    Text(
                                        "${f.channel} • ${f.outcome}: ${f.note.ifBlank { f.messagePreview.take(60) }}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = posColors.mutedText
                                    )
                                }
                            }
                        }
                    }
                }
            }
            reverseTarget?.let { targetPay ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.5f))
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = if (isSwahili) "Batilisha Malipo ${targetPay.receiptNumber}?" else "Reverse Payment ${targetPay.receiptNumber}?",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isSwahili) "Rekodi haitafutwa. Salio la deni la mteja litarudishwa na ingizo la marekebisho litaandikwa."
                                else "Financial audit history is immutable. A compensating reversal voucher will restore the customer debt and reverse the ledger entry.",
                                style = MaterialTheme.typography.bodySmall
                            )
                            OutlinedTextField(
                                value = reverseReason,
                                onValueChange = { reverseReason = it },
                                label = { Text(if (isSwahili) "Sababu (angalau herufi 3)*" else "Reversal Reason (min 3 chars)*") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("reverse_payment_reason_input")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                            ) {
                                TextButton(onClick = { reverseTarget = null }) {
                                    Text(if (isSwahili) "Ghairi" else "Cancel")
                                }
                                Button(
                                    enabled = reverseReason.trim().length >= 3,
                                    onClick = {
                                        onReversePayment(targetPay, reverseReason.trim())
                                        reverseTarget = null
                                    },
                                    modifier = Modifier.testTag("confirm_reverse_payment_button")
                                ) {
                                    Text(if (isSwahili) "Batilisha Malipo" else "Confirm Reversal")
                                }
                            }
                        }
                    }
                }
            }
            }
        }
    }
}

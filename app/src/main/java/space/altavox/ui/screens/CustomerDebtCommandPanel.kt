package space.altavox.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import space.altavox.ui.omnia.UniversalActionMenuButton
import space.altavox.ui.omnia.toOmniaRef
import java.time.ZoneId
import space.altavox.data.local.OfflineDebtPaymentQueueEntity
import space.altavox.domain.finance.CustomerDebtEngine
import space.altavox.domain.finance.DebtAgingBucket
import space.altavox.domain.finance.DebtRecoveryStage
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.Business
import space.altavox.domain.model.Customer
import space.altavox.domain.model.DebtFollowUpAction
import space.altavox.domain.model.PartyPayment
import space.altavox.domain.model.PromiseToPay
import space.altavox.domain.model.Sale
import space.altavox.ui.components.PosStatusBadge
import space.altavox.ui.export.ReceiptAndExportHelper
import space.altavox.ui.theme.LocalPosColors

private enum class DebtPortfolioFilter(val labelEn: String, val labelSw: String) {
    ALL("All Debtors", "Wote"),
    OVERDUE("Overdue", "Yamechelewa"),
    DUE_TODAY("Due Today", "Leo"),
    HIGH_PRIORITY("High Priority", "Kipaumbele"),
    MISSED_PROMISES("Missed Promises", "Ahadi Zilizovunjwa"),
    DISPUTED("Disputed", "Yenye Mgogoro"),
    ON_HOLD("On Hold", "Yamesimamishwa")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomerDebtCommandPanel(
    business: Business?,
    customers: List<Customer>,
    sales: List<Sale>,
    partyPayments: List<PartyPayment>,
    promisesToPay: List<PromiseToPay>,
    offlineDebtPayments: List<OfflineDebtPaymentQueueEntity>,
    searchQuery: String,
    currency: String,
    tz: String,
    isSwahili: Boolean,
    canRecordPayment: Boolean,
    onCollectPayment: (Customer) -> Unit,
    onOpenLedger: (Customer) -> Unit,
    onLogFollowUp: (DebtFollowUpAction) -> Unit,
    onSyncOfflineQueue: () -> Unit,
    onSendCloudSms: ((Customer, String, String, String) -> Unit)? = null
) {
    val context = LocalContext.current
    val posColors = LocalPosColors.current
    val zoneId = remember(tz) { runCatching { ZoneId.of(tz) }.getOrElse { ZoneId.systemDefault() } }
    val today = remember(zoneId) { LocalDate.now(zoneId) }

    var portfolioFilter by remember { mutableStateOf(DebtPortfolioFilter.ALL) }
    var selectedBucket by remember { mutableStateOf<DebtAgingBucket?>(null) }

    val portfolioKpis = remember(customers, sales, partyPayments, promisesToPay, today, zoneId) {
        CustomerDebtEngine.summarizePortfolio(
            customers = customers,
            sales = sales,
            payments = partyPayments,
            promises = promisesToPay,
            today = today,
            zoneId = zoneId
        )
    }

    val summaries = remember(customers, sales, partyPayments, promisesToPay, today) {
        customers
            .map { CustomerDebtEngine.summarizeCustomerDebt(it, sales, partyPayments, promisesToPay, today) }
            .filter {
                it.authoritativeOutstandingMinor > 0L ||
                    it.customer.isDisputed ||
                    it.customer.status.equals("ON_HOLD", ignoreCase = true) ||
                    it.activePromises.isNotEmpty()
            }
            .sortedWith(
                compareByDescending<space.altavox.domain.finance.CustomerDebtSummary> { it.priorityScore }
                    .thenByDescending { it.overdueMinor }
                    .thenByDescending { it.authoritativeOutstandingMinor }
            )
    }

    val filteredSummaries = remember(summaries, searchQuery, portfolioFilter, selectedBucket) {
        val q = searchQuery.trim()
        summaries.filter { s ->
            val c = s.customer
            val matchesSearch = q.isBlank() ||
                c.name.contains(q, ignoreCase = true) ||
                c.phone.contains(q, ignoreCase = true) ||
                c.secondaryPhone.contains(q, ignoreCase = true)
            val matchesPortfolio = when (portfolioFilter) {
                DebtPortfolioFilter.ALL -> true
                DebtPortfolioFilter.OVERDUE -> s.overdueMinor > 0L
                DebtPortfolioFilter.DUE_TODAY -> s.dueTodayMinor > 0L
                DebtPortfolioFilter.HIGH_PRIORITY -> s.priorityTier == "HIGH_PRIORITY"
                DebtPortfolioFilter.MISSED_PROMISES -> s.missedPromiseCount > 0
                DebtPortfolioFilter.DISPUTED -> c.isDisputed
                DebtPortfolioFilter.ON_HOLD -> c.status.equals("ON_HOLD", ignoreCase = true) || c.status.equals("SUSPENDED", ignoreCase = true)
            }
            val matchesBucket = selectedBucket == null || (s.agingBreakdown[selectedBucket] ?: 0L) > 0L
            matchesSearch && matchesPortfolio && matchesBucket
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("debt_command_panel"),
        contentPadding = PaddingValues(bottom = 84.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (offlineDebtPayments.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = posColors.warningContainer,
                    border = BorderStroke(1.dp, posColors.warning.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth().testTag("offline_debt_queue_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (isSwahili) "${offlineDebtPayments.size} malipo ya mkopo yanasubiri mtandao"
                                else "${offlineDebtPayments.size} offline debt payment(s) queued",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = posColors.warning
                            )
                            Text(
                                MoneyFormatter.format(offlineDebtPayments.sumOf { it.amountMinor }, currency),
                                style = MaterialTheme.typography.bodySmall,
                                color = posColors.warning
                            )
                        }
                        Button(
                            onClick = onSyncOfflineQueue,
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("sync_offline_debt_queue_button")
                        ) {
                            Icon(Icons.Filled.CloudUpload, contentDescription = "Sync pending debt payments", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isSwahili) "Sawazisha" else "Sync")
                        }
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DebtKpiCard(
                        title = if (isSwahili) "Madeni Yote" else "Total Receivable",
                        value = MoneyFormatter.format(portfolioKpis.totalReceivableMinor, currency),
                        subtitle = "${portfolioKpis.activeDebtorCount} " + if (isSwahili) "wadaiwa" else "active accounts",
                        accent = posColors.accentBlue,
                        modifier = Modifier.weight(1f).testTag("kpi_total_receivable")
                    )
                    DebtKpiCard(
                        title = if (isSwahili) "Yaliyochelewa" else "Overdue",
                        value = MoneyFormatter.format(portfolioKpis.overdueMinor, currency),
                        subtitle = "${portfolioKpis.overdueCustomerCount} " + if (isSwahili) "wamechelewa" else "overdue accounts",
                        accent = if (portfolioKpis.overdueMinor > 0L) posColors.danger else posColors.success,
                        modifier = Modifier.weight(1f).testTag("kpi_overdue_receivable")
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DebtKpiCard(
                        title = if (isSwahili) "Yanakwisha Leo" else "Due Today",
                        value = MoneyFormatter.format(portfolioKpis.dueTodayMinor, currency),
                        subtitle = "${portfolioKpis.dueTodayCount} " + if (isSwahili) "akaunti leo" else "due today",
                        accent = if (portfolioKpis.dueTodayMinor > 0L) posColors.warning else posColors.mutedText,
                        modifier = Modifier.weight(1f).testTag("kpi_due_today")
                    )
                    DebtKpiCard(
                        title = if (isSwahili) "Ukusanyaji Mwezi Huu" else "Collection Rate",
                        value = "${portfolioKpis.collectionRatePct}%",
                        subtitle = "${MoneyFormatter.format(portfolioKpis.collectedThisMonthMinor, currency)} • ${portfolioKpis.missedPromiseCount} " +
                            if (isSwahili) "ahadi zimepita" else "missed PTP",
                        accent = posColors.success,
                        modifier = Modifier.weight(1f).testTag("kpi_collection_rate")
                    )
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DebtPortfolioFilter.entries.forEach { f ->
                        FilterChip(
                            selected = portfolioFilter == f,
                            onClick = { portfolioFilter = f },
                            label = { Text(if (isSwahili) f.labelSw else f.labelEn) },
                            modifier = Modifier.testTag("debt_filter_${f.name.lowercase()}")
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedBucket == null,
                        onClick = { selectedBucket = null },
                        label = { Text(if (isSwahili) "Muda Wote" else "All Aging") },
                        modifier = Modifier.testTag("aging_chip_all")
                    )
                    DebtAgingBucket.entries.forEach { bucket ->
                        val amt = portfolioKpis.agingBreakdown[bucket] ?: 0L
                        FilterChip(
                            selected = selectedBucket == bucket,
                            onClick = { selectedBucket = if (selectedBucket == bucket) null else bucket },
                            label = {
                                Text(
                                    "${if (isSwahili) bucket.swahiliLabel else bucket.label}: ${MoneyFormatter.format(amt, currency)}",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            modifier = Modifier.testTag("aging_chip_${bucket.name.lowercase()}")
                        )
                    }
                }
            }
        }

        if (filteredSummaries.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            if (isSwahili) "Hakuna akaunti za madeni zinazolingana na kichujio hiki."
                            else "No customer debt accounts match the active filter.",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        } else {
            items(filteredSummaries, key = { it.customer.id }) { summary ->
                val cust = summary.customer
                val stage = DebtRecoveryStage.fromRaw(cust.recoveryStage.ifBlank { summary.suggestedStage.name })
                val normalizedE164 = cust.normalizedPhone.ifBlank {
                    CustomerDebtEngine.normalizeAndFormatPhone(cust.phone).first
                }
                val dialNumber = if (normalizedE164.isNotBlank()) "+$normalizedE164" else cust.phone.trim()
                val primaryInvoice = summary.openInvoices.firstOrNull()
                val reminderText = remember(business?.id, cust.id, summary.authoritativeOutstandingMinor, primaryInvoice?.sale?.id, isSwahili) {
                    CustomerDebtEngine.renderReminderMessage(
                        business = business,
                        customer = cust,
                        amountDueMinor = summary.authoritativeOutstandingMinor,
                        dueDateIso = primaryInvoice?.sale?.dueDateIso.orEmpty(),
                        invoiceRef = primaryInvoice?.sale?.receiptNumber.orEmpty(),
                        isSwahili = isSwahili
                    )
                }

                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth().testTag("debtor_card_${cust.id}")
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(cust.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    listOfNotNull(
                                        cust.phone.takeIf { it.isNotBlank() },
                                        cust.customerType.ifBlank { null },
                                        if (summary.openInvoices.isNotEmpty()) "${summary.openInvoices.size} open inv" else null
                                    ).joinToString(" • ").ifBlank { "Walk-in / No phone" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.mutedText
                                )
                            }
                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    MoneyFormatter.format(summary.authoritativeOutstandingMinor, currency),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (summary.overdueMinor > 0L) posColors.danger else posColors.warning
                                )
                                PosStatusBadge(
                                    label = if (isSwahili) stage.swahiliLabel else stage.label,
                                    foreground = when {
                                        cust.isDisputed || cust.status == "ON_HOLD" -> posColors.danger
                                        summary.overdueMinor > 0L -> posColors.warning
                                        else -> posColors.accentBlue
                                    },
                                    container = when {
                                        cust.isDisputed || cust.status == "ON_HOLD" -> MaterialTheme.colorScheme.errorContainer
                                        summary.overdueMinor > 0L -> posColors.warningContainer
                                        else -> MaterialTheme.colorScheme.primaryContainer
                                    }
                                )
                            }
                            UniversalActionMenuButton(
                                record = cust.toOmniaRef(
                                    currency = currency,
                                    asDebtor = true,
                                    authoritativeBalanceMinor = summary.authoritativeOutstandingMinor
                                )
                            )
                        }

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            if (summary.overdueMinor > 0L) {
                                Text(
                                    if (isSwahili) "Imechelewa ${summary.maxDaysOverdue} siku (${MoneyFormatter.format(summary.overdueMinor, currency)})"
                                    else "Overdue ${summary.maxDaysOverdue}d (${MoneyFormatter.format(summary.overdueMinor, currency)})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.danger,
                                    fontWeight = FontWeight.SemiBold
                                )
                            } else if (summary.dueTodayMinor > 0L) {
                                Text(
                                    if (isSwahili) "Inatakiwa leo: ${MoneyFormatter.format(summary.dueTodayMinor, currency)}"
                                    else "Due today: ${MoneyFormatter.format(summary.dueTodayMinor, currency)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.warning,
                                    fontWeight = FontWeight.SemiBold
                                )
                            } else {
                                Text(
                                    if (isSwahili) "Ndani ya muda wa makubaliano" else "Within credit terms",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.mutedText
                                )
                            }
                            val lastPayDate = if (cust.lastPaymentEpochMs > 0L) {
                                Instant.ofEpochMilli(cust.lastPaymentEpochMs).atZone(zoneId).toLocalDate().toString()
                            } else "-"
                            Text(
                                (if (isSwahili) "Malipo ya mwisho: " else "Last pay: ") + lastPayDate,
                                style = MaterialTheme.typography.labelSmall,
                                color = posColors.mutedText
                            )
                        }

                        if (summary.missedPromiseCount > 0 || cust.isDisputed || cust.status != "ACTIVE") {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Warning, contentDescription = "Account alert", tint = posColors.danger, modifier = Modifier.size(15.dp))
                                val flags = buildList {
                                    if (summary.missedPromiseCount > 0) add("${summary.missedPromiseCount} missed promise(s)")
                                    if (cust.isDisputed) add("DISPUTED")
                                    if (!cust.status.equals("ACTIVE", ignoreCase = true)) add(cust.status)
                                }.joinToString(" • ")
                                Text(flags, style = MaterialTheme.typography.labelSmall, color = posColors.danger)
                            }
                        }

                        if (cust.creditLimitMinor > 0L) {
                            val ratio = (summary.authoritativeOutstandingMinor.toFloat() / cust.creditLimitMinor.toFloat()).coerceIn(0f, 1f)
                            LinearProgressIndicator(
                                progress = { ratio },
                                color = if (ratio >= 0.9f) posColors.danger else if (ratio >= 0.7f) posColors.warning else posColors.accentBlue,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (canRecordPayment && summary.authoritativeOutstandingMinor > 0L) {
                                Button(
                                    onClick = { onCollectPayment(cust) },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("debtor_collect_${cust.id}")
                                ) {
                                    Icon(Icons.Filled.Payments, contentDescription = "Collect debt payment", modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (isSwahili) "Pokea" else "Collect")
                                }
                            }
                            OutlinedButton(
                                onClick = { onOpenLedger(cust) },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("debtor_ledger_${cust.id}")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = "Open customer ledger", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (isSwahili) "Daftari" else "Ledger")
                            }
                            if (dialNumber.isNotBlank()) {
                                TextButton(
                                    onClick = {
                                        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$dialNumber"))
                                        runCatching { context.startActivity(intent) }
                                        onLogFollowUp(
                                            DebtFollowUpAction(
                                                businessId = business?.id.orEmpty(),
                                                customerId = cust.id,
                                                customerName = cust.name,
                                                saleId = primaryInvoice?.sale?.id.orEmpty(),
                                                channel = "CALL",
                                                outcome = "REMINDER_SENT",
                                                note = "Dialed $dialNumber",
                                                actionEpochMs = System.currentTimeMillis()
                                            )
                                        )
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("debtor_call_${cust.id}")
                                ) {
                                    Icon(Icons.Filled.Call, contentDescription = "Dial customer", modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (isSwahili) "Piga" else "Call")
                                }
                                TextButton(
                                    onClick = {
                                        val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$dialNumber")).apply {
                                            putExtra("sms_body", reminderText)
                                        }
                                        runCatching { context.startActivity(smsIntent) }
                                        onLogFollowUp(
                                            DebtFollowUpAction(
                                                businessId = business?.id.orEmpty(),
                                                customerId = cust.id,
                                                customerName = cust.name,
                                                saleId = primaryInvoice?.sale?.id.orEmpty(),
                                                channel = "SMS",
                                                outcome = "REMINDER_SENT",
                                                messagePreview = reminderText,
                                                note = "Opened SMS composer",
                                                actionEpochMs = System.currentTimeMillis()
                                            )
                                        )
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("debtor_sms_${cust.id}")
                                ) {
                                    Icon(Icons.Filled.Sms, contentDescription = "Send SMS reminder", modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("SMS")
                                }
                                if (onSendCloudSms != null) {
                                    TextButton(
                                        onClick = {
                                            onSendCloudSms(
                                                cust,
                                                dialNumber,
                                                reminderText,
                                                primaryInvoice?.sale?.id.orEmpty()
                                            )
                                        },
                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("debtor_upesi_sms_${cust.id}")
                                    ) {
                                        Icon(Icons.Filled.CloudUpload, contentDescription = "Send UPESI Cloud SMS", modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (isSwahili) "UPESI SMS" else "UPESI SMS")
                                    }
                                }
                            }
                            TextButton(
                                onClick = {
                                    ReceiptAndExportHelper.shareWhatsAppOrReminder(
                                        context = context,
                                        phone = dialNumber,
                                        subject = "Payment Reminder — ${business?.name ?: "Universal POS"}",
                                        message = reminderText
                                    )
                                    onLogFollowUp(
                                        DebtFollowUpAction(
                                            businessId = business?.id.orEmpty(),
                                            customerId = cust.id,
                                            customerName = cust.name,
                                            saleId = primaryInvoice?.sale?.id.orEmpty(),
                                            channel = "WHATSAPP",
                                            outcome = "REMINDER_SENT",
                                            messagePreview = reminderText,
                                            note = "Shared WhatsApp / messenger reminder",
                                            actionEpochMs = System.currentTimeMillis()
                                        )
                                    )
                                },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("debtor_whatsapp_${cust.id}")
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = "Send WhatsApp reminder", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("WhatsApp")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DebtKpiCard(
    title: String,
    value: String,
    subtitle: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = LocalPosColors.current.mutedText)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = accent)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = LocalPosColors.current.mutedText)
        }
    }
}

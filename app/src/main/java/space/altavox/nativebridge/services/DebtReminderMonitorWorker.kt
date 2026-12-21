package space.altavox.nativebridge.services

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import space.altavox.MainActivity
import space.altavox.R
import space.altavox.data.local.AppDatabase
import space.altavox.domain.finance.CreditControlEngine
import space.altavox.domain.finance.CustomerDebtEngine
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.finance.PromiseEvaluationStatus
import space.altavox.domain.model.Business
import space.altavox.domain.model.Customer
import space.altavox.domain.model.DebtReminder
import space.altavox.domain.model.PromiseToPay
import space.altavox.domain.model.Sale
import space.altavox.domain.sms.SmsMessageLanguage
import space.altavox.domain.sms.SmsMessageLanguageResolver
import space.altavox.domain.sms.SmsTemplateEngine

data class DebtReminderDigest(
    val overdueInvoiceCount: Int,
    val dueTodayInvoiceCount: Int,
    val missedPromiseCount: Int,
    val dueReminderCount: Int,
    val totalOverdueMinor: Long,
    val lines: List<String>
) {
    val totalAlerts: Int
        get() = overdueInvoiceCount + dueTodayInvoiceCount + missedPromiseCount + dueReminderCount
}

object DebtReminderEvaluator {
    fun buildDigest(
        sales: List<Sale>,
        promises: List<PromiseToPay>,
        reminders: List<DebtReminder>,
        currency: String,
        today: LocalDate = LocalDate.now(),
        nowEpochMs: Long = System.currentTimeMillis()
    ): DebtReminderDigest {
        val openCreditSales = sales.filter { CustomerDebtEngine.saleUnpaidMinor(it) > 0L }
        val datedOpenSales = openCreditSales.filter { SmsTemplateEngine.isValidDateInput(it.dueDateIso) }
        val overdue = datedOpenSales.filter { (CreditControlEngine.daysOverdue(it.dueDateIso, today) ?: 0L) > 0L }
        val dueToday = datedOpenSales.filter { CreditControlEngine.daysOverdue(it.dueDateIso, today) == 0L }
        val missedPromises = promises.filter {
            CustomerDebtEngine.evaluatePromiseStatus(it, today) == PromiseEvaluationStatus.MISSED
        }
        val dueReminders = reminders.filter { r ->
            (r.status == "SCHEDULED" && r.scheduledEpochMs <= nowEpochMs) ||
                (r.status == "SNOOZED" && r.snoozedUntilEpochMs in 1L..nowEpochMs)
        }

        val lines = buildList {
            dueReminders.take(2).forEach { r ->
                add("Reminder: ${r.customerName} — ${MoneyFormatter.format(r.amountDueMinor, currency)}")
            }
            missedPromises.take(2).forEach { p ->
                add("Missed promise: ${p.customerName} (${MoneyFormatter.format(p.promisedAmountMinor, currency)}, ${p.promisedDateIso})")
            }
            overdue.take(2).forEach { s ->
                val days = CreditControlEngine.daysOverdue(s.dueDateIso, today) ?: 0L
                val bal = CustomerDebtEngine.saleUnpaidMinor(s)
                add("Overdue ${days}d: ${s.customerName.ifBlank { s.receiptNumber }} — ${MoneyFormatter.format(bal, currency)}")
            }
            dueToday.take(2).forEach { s ->
                val bal = CustomerDebtEngine.saleUnpaidMinor(s)
                add("Due today: ${s.customerName.ifBlank { s.receiptNumber }} — ${MoneyFormatter.format(bal, currency)}")
            }
        }

        return DebtReminderDigest(
            overdueInvoiceCount = overdue.size,
            dueTodayInvoiceCount = dueToday.size,
            missedPromiseCount = missedPromises.size,
            dueReminderCount = dueReminders.size,
            totalOverdueMinor = overdue.sumOf { CustomerDebtEngine.saleUnpaidMinor(it) },
            lines = lines
        )
    }
}

data class CombinedDebtReminderLine(
    val saleId: String,
    val balanceMinor: Long,
    val daysOverdue: Long,
    val debtAgeDays: Long?,
    val detail: String
)

object CombinedDebtReminderComposer {
    fun buildVariables(
        businessName: String,
        supportPhone: String,
        customer: Customer?,
        customerId: String,
        reminders: List<DebtReminder>,
        sales: List<Sale>,
        currency: String,
        today: LocalDate,
        businessZone: ZoneId
    ): Map<String, String>? {
        if (reminders.isEmpty()) return null
        val language = SmsMessageLanguageResolver.resolve(
            customerPreference = customer?.preferredMessageLanguage,
            defaultLanguage = "sw"
        )
        val remindersBySale = reminders.associateBy { it.saleId }
        val customerSales = if (customerId.isNotBlank()) {
            sales.filter { it.customerId == customerId && CustomerDebtEngine.saleUnpaidMinor(it) > 0L }
        } else {
            reminders.mapNotNull { remindersBySale[it.saleId]?.let { reminder -> sales.firstOrNull { sale -> sale.id == reminder.saleId } } }
                .distinctBy { it.id }
                .filter { CustomerDebtEngine.saleUnpaidMinor(it) > 0L }
        }
        val lines = customerSales.mapNotNull { sale ->
            val balance = CustomerDebtEngine.saleUnpaidMinor(sale)
            if (balance <= 0L) return@mapNotNull null
            val reminder = remindersBySale[sale.id]
            val dueDateIso = sale.dueDateIso.ifBlank { reminder?.dueDateIso.orEmpty() }
            val dueDateLabel = when {
                dueDateIso.isBlank() -> if (language == SmsMessageLanguage.SWAHILI) "tarehe haijawekwa" else "due date not set"
                !SmsTemplateEngine.isValidDateInput(dueDateIso) -> if (language == SmsMessageLanguage.SWAHILI) "tarehe haijathibitishwa" else "due date unverified"
                else -> SmsTemplateEngine.formatFullDate(dueDateIso, language)
            }
            val overdue = if (!SmsTemplateEngine.isValidDateInput(dueDateIso)) 0L
                else CreditControlEngine.daysOverdue(dueDateIso, today)?.coerceAtLeast(0L) ?: 0L
            val createdDate = sale.createdAt?.toDate()?.toInstant()?.atZone(businessZone)?.toLocalDate()
            val ageDays = createdDate?.let { ChronoUnit.DAYS.between(it, today).coerceAtLeast(0L) }
            val reference = sale.receiptNumber.ifBlank { reminder?.receiptNumber?.ifBlank { sale.id } ?: sale.id }
            val amount = MoneyFormatter.formatAmountOnly(balance, currency)
            val detail = if (language == SmsMessageLanguage.SWAHILI) {
                val ageText = ageDays?.let { "umri siku $it" } ?: "umri haujathibitishwa"
                val overdueText = if (SmsTemplateEngine.isValidDateInput(dueDateIso)) "kuchelewa siku $overdue" else "hali ya kuchelewa haijathibitishwa"
                "$reference: $currency $amount, $ageText, $overdueText, mwisho $dueDateLabel"
            } else {
                val ageText = ageDays?.let { "age $it days" } ?: "age unavailable"
                val overdueText = if (SmsTemplateEngine.isValidDateInput(dueDateIso)) "overdue $overdue days" else "overdue status unverified"
                "$reference: $currency $amount, $ageText, $overdueText, due $dueDateLabel"
            }
            CombinedDebtReminderLine(
                saleId = sale.id,
                balanceMinor = balance,
                daysOverdue = overdue,
                debtAgeDays = ageDays,
                detail = detail
            )
        }
        if (lines.isEmpty() || customer == null) return null
        val firstReminder = reminders.first()
        val customerName = customer.name.ifBlank { firstReminder.customerName }
        val resolvedSupportPhone = supportPhone.trim()
        val totalOutstanding = lines.sumOf { it.balanceMinor }
        // Never send a partial/incorrect debt total when the customer's aggregate balance
        // does not reconcile with the open sale ledger loaded by this worker.
        if (customer.outstandingBalanceMinor < 0L || totalOutstanding != customer.outstandingBalanceMinor) return null
        if (customer != null && customer.outstandingBalanceMinor.coerceAtLeast(0L) != totalOutstanding) return null
        val overdueCount = lines.count { it.daysOverdue > 0L }
        val maxDebtAge = lines.mapNotNull { it.debtAgeDays }.maxOrNull()
        val maxDaysOverdue = lines.maxOfOrNull { it.daysOverdue } ?: 0L
        return mapOf(
            "business_name" to businessName.ifBlank { "Universal POS" },
            "customer_name" to customerName.ifBlank { if (language == SmsMessageLanguage.SWAHILI) "Mteja" else "Customer" },
            "currency" to currency,
            "debt_count" to lines.size.toString(),
            "total_outstanding_balance" to MoneyFormatter.formatAmountOnly(totalOutstanding, currency),
            "overdue_debt_count" to overdueCount.toString(),
            "debt_details" to lines.joinToString("; ") { it.detail },
            "debt_age_days" to maxDebtAge?.toString().orEmpty(),
            "days_overdue" to maxDaysOverdue.toString(),
            "business_support_phone" to resolvedSupportPhone,
            "support_contact" to resolvedSupportPhone
        )
    }
}

class DebtReminderMonitorWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val businessId = inputData.getString(KEY_BUSINESS_ID).orEmpty().trim()
        val businessName = inputData.getString(KEY_BUSINESS_NAME).orEmpty().trim()
        val currency = inputData.getString(KEY_CURRENCY).orEmpty().ifBlank { "TZS" }
        val notificationsEnabled = inputData.getBoolean(KEY_NOTIFICATIONS_ENABLED, true)
        val smsRemindersEnabled = inputData.getBoolean(KEY_SMS_REMINDERS_ENABLED, true)
        val lockScreenMasked = inputData.getBoolean(KEY_LOCK_SCREEN_MASKED, true)
        val quietStartHour = inputData.getInt(KEY_QUIET_START_HOUR, 21)
        val quietEndHour = inputData.getInt(KEY_QUIET_END_HOUR, 7)

        if (businessId.isEmpty() || (!notificationsEnabled && !smsRemindersEnabled)) {
            return Result.success(workDataOf(KEY_ALERT_COUNT to 0))
        }

        return try {
            val uid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull().orEmpty()
            val dbRoom = AppDatabase.getInstance(applicationContext)
            var business: Business? = null
            var customers = emptyList<Customer>()
            var sales = emptyList<Sale>()
            var promises = emptyList<PromiseToPay>()
            var reminders = emptyList<DebtReminder>()

            if (uid.isNotBlank()) {
                val databaseId = applicationContext.getString(R.string.firestore_database_id)
                val fs = FirebaseFirestore.getInstance(databaseId)
                val bizRef = fs.collection("businesses").document(businessId)
                business = runCatching {
                    bizRef.get().await().toObject(Business::class.java)
                }.getOrNull()
                customers = runCatching {
                    bizRef.collection("customers")
                        .whereArrayContains("memberUids", uid)
                        .get()
                        .await()
                        .documents
                        .mapNotNull { it.toObject(Customer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                }.getOrDefault(emptyList())

                sales = runCatching {
                    bizRef.collection("sales")
                        .whereArrayContains("memberUids", uid)
                        .get()
                        .await()
                        .documents
                        .mapNotNull { it.toObject(Sale::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                }.getOrDefault(emptyList())

                promises = runCatching {
                    bizRef.collection("promises_to_pay")
                        .whereArrayContains("memberUids", uid)
                        .get()
                        .await()
                        .documents
                        .mapNotNull { it.toObject(PromiseToPay::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                }.getOrDefault(emptyList())

                reminders = runCatching {
                    bizRef.collection("debt_reminders")
                        .whereArrayContains("memberUids", uid)
                        .get()
                        .await()
                        .documents
                        .mapNotNull { it.toObject(DebtReminder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                }.getOrDefault(emptyList())
            }

            if (reminders.isEmpty()) {
                reminders = dbRoom.debtReminderDao().getActiveReminders(businessId).map {
                    DebtReminder(
                        id = it.id,
                        businessId = it.businessId,
                        customerId = it.customerId,
                        customerName = it.customerName,
                        customerPhone = it.customerPhone,
                        saleId = it.saleId,
                        receiptNumber = it.receiptNumber,
                        title = it.title,
                        message = it.message,
                        channel = it.channel,
                        scheduledEpochMs = it.scheduledEpochMs,
                        dueDateIso = it.dueDateIso,
                        amountDueMinor = it.amountDueMinor,
                        status = it.status,
                        snoozedUntilEpochMs = it.snoozedUntilEpochMs
                    )
                }
            }

            val businessZone = runCatching {
                ZoneId.of(business?.timezone?.ifBlank { "Africa/Dar_es_Salaam" } ?: "Africa/Dar_es_Salaam")
            }.getOrDefault(ZoneId.of("Africa/Dar_es_Salaam"))
            val today = LocalDate.now(businessZone)
            val currentHour = LocalTime.now(businessZone).hour
            if (CustomerDebtEngine.isInsideQuietHours(currentHour, quietStartHour, quietEndHour)) {
                return Result.success(
                    workDataOf(
                        KEY_ALERT_COUNT to 0,
                        KEY_RESULT_MESSAGE to "Skipped inside business quiet hours ($quietStartHour:00-$quietEndHour:00)"
                    )
                )
            }
            val digest = DebtReminderEvaluator.buildDigest(
                sales = sales,
                promises = promises,
                reminders = reminders,
                currency = currency,
                today = today
            )
            if (digest.totalAlerts > 0) {
                if (notificationsEnabled) {
                    postDebtReminderNotification(businessId, businessName, currency, digest, lockScreenMasked)
                }
                val smsRepo = if (smsRemindersEnabled) {
                    runCatching { space.altavox.data.sms.SmsRepository.createStandalone(applicationContext) }.getOrNull()
                } else null
                if (smsRepo != null) {
                    val nowMs = System.currentTimeMillis()
                    val dueReminders = reminders.filter {
                        it.customerPhone.isNotBlank() &&
                            ((it.status == "SCHEDULED" && it.scheduledEpochMs <= nowMs) ||
                                (it.status == "SNOOZED" && it.snoozedUntilEpochMs in 1L..nowMs))
                    }
                    val customersById = customers.associateBy { it.id }
                    dueReminders.groupBy { it.customerId.ifBlank { it.customerPhone } }
                        .values
                        .take(10)
                        .forEach { customerReminders ->
                            runCatching {
                                val first = customerReminders.first()
                                val customer = customersById[first.customerId]
                                val phone = customer?.phone?.ifBlank { first.customerPhone } ?: first.customerPhone
                                val supportPhone = business?.phone?.ifBlank { business?.secondaryPhone.orEmpty() }.orEmpty()
                                val variables = CombinedDebtReminderComposer.buildVariables(
                                    businessName = business?.name?.ifBlank { businessName } ?: businessName,
                                    supportPhone = supportPhone,
                                    customer = customer,
                                    customerId = first.customerId,
                                    reminders = customerReminders,
                                    sales = sales,
                                    currency = currency,
                                    today = today,
                                    businessZone = businessZone
                                ) ?: return@runCatching
                                val saleIds = sales.filter {
                                    it.customerId == first.customerId && CustomerDebtEngine.saleUnpaidMinor(it) > 0L
                                }.map { it.id }.filter { it.isNotBlank() }.distinct().sorted()
                                val fingerprint = UUID.nameUUIDFromBytes(saleIds.joinToString("|").toByteArray()).toString()
                                smsRepo.dispatchAutomatedEventIfEligible(
                                    businessId = businessId,
                                    branchId = sales.firstOrNull { it.id in saleIds }?.branchId.orEmpty(),
                                    category = space.altavox.domain.sms.SmsCategory.DEBT_REMINDER,
                                    rawPhone = phone,
                                    customerId = first.customerId,
                                    customerName = customer?.name?.ifBlank { first.customerName } ?: first.customerName,
                                    sourceEntityType = "COMBINED_DEBT_REMINDER",
                                    sourceEntityId = "combined_${first.customerId}_$fingerprint",
                                    variables = variables,
                                    isSwahili = true,
                                    customerLanguage = customer?.preferredMessageLanguage,
                                    businessSupportPhone = supportPhone,
                                    respectQuietHours = true
                                )
                            }
                        }
                }
            }
            Result.success(
                workDataOf(
                    KEY_BUSINESS_ID to businessId,
                    KEY_ALERT_COUNT to digest.totalAlerts,
                    KEY_RESULT_MESSAGE to "Debt reminders evaluated: ${digest.totalAlerts} active items"
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (ex: Exception) {
            if (runAttemptCount < 3) Result.retry()
            else Result.failure(workDataOf(KEY_RESULT_MESSAGE to (ex.localizedMessage ?: "Debt check failed")))
        }
    }

    private fun postDebtReminderNotification(
        businessId: String,
        businessName: String,
        currency: String,
        digest: DebtReminderDigest,
        lockScreenMasked: Boolean
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        ensureNotificationChannel(applicationContext)

        val openIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(InventoryThresholdMonitorWorker.EXTRA_TARGET_DESTINATION, "CRM_DEBTS")
            putExtra(InventoryThresholdMonitorWorker.EXTRA_BUSINESS_ID, businessId)
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            notificationIdFor(businessId),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = buildString {
            if (businessName.isNotBlank()) append("$businessName: ")
            append("${digest.totalAlerts} Receivable Reminder")
            if (digest.totalAlerts != 1) append("s")
        }
        val summary = "Overdue: ${digest.overdueInvoiceCount} (${MoneyFormatter.format(digest.totalOverdueMinor, currency)}) • " +
            "Due today: ${digest.dueTodayInvoiceCount} • Missed promises: ${digest.missedPromiseCount}"

        val publicFallback: Notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Customer Debt Follow-ups Due")
            .setContentText("Unlock to view ${digest.totalAlerts} pending receivable follow-ups.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        val style = NotificationCompat.InboxStyle().setBigContentTitle(title)
        digest.lines.forEach { style.addLine(it) }

        val builder = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(summary)
            .setStyle(style)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        if (lockScreenMasked) {
            builder.setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            builder.setPublicVersion(publicFallback)
        } else {
            builder.setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        }

        runCatching {
            NotificationManagerCompat.from(applicationContext)
                .notify(notificationIdFor(businessId), builder.build())
        }
    }

    companion object {
        const val CHANNEL_ID = "debt_collection_reminders"
        const val CHANNEL_NAME = "Customer Debt Reminders"
        const val KEY_BUSINESS_ID = "business_id"
        const val KEY_BUSINESS_NAME = "business_name"
        const val KEY_CURRENCY = "currency"
        const val KEY_NOTIFICATIONS_ENABLED = "notifications_enabled"
        const val KEY_SMS_REMINDERS_ENABLED = "sms_reminders_enabled"
        const val KEY_LOCK_SCREEN_MASKED = "lock_screen_masked"
        const val KEY_QUIET_START_HOUR = "quiet_start_hour"
        const val KEY_QUIET_END_HOUR = "quiet_end_hour"
        const val KEY_ALERT_COUNT = "alert_count"
        const val KEY_RESULT_MESSAGE = "result_message"

        fun notificationIdFor(businessId: String): Int =
            ("debt_reminders_$businessId".hashCode() and 0x7FFFFFFF).coerceAtLeast(2001)

        fun ensureNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    ?: return
                if (mgr.getNotificationChannel(CHANNEL_ID) == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        CHANNEL_NAME,
                        NotificationManager.IMPORTANCE_DEFAULT
                    ).apply {
                        description = "Scheduled reminders for due customer credit invoices and promises to pay."
                    }
                    mgr.createNotificationChannel(channel)
                }
            }
        }
    }
}

@Singleton
class DebtReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val workManager: WorkManager
        get() = WorkManager.getInstance(context.applicationContext)

    fun schedulePeriodicReminders(
        businessId: String,
        businessName: String,
        currency: String,
        notificationsEnabled: Boolean,
        lockScreenMasked: Boolean,
        quietStartHour: Int,
        quietEndHour: Int,
        intervalHours: Long = 6L,
        smsRemindersEnabled: Boolean = true
    ) {
        if (businessId.isBlank()) return
        if (!notificationsEnabled && !smsRemindersEnabled) {
            cancel(businessId)
            return
        }
        val request = PeriodicWorkRequestBuilder<DebtReminderMonitorWorker>(
            intervalHours.coerceAtLeast(1L),
            TimeUnit.HOURS
        )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1L, TimeUnit.MINUTES)
            .setInputData(
                workDataOf(
                    DebtReminderMonitorWorker.KEY_BUSINESS_ID to businessId,
                    DebtReminderMonitorWorker.KEY_BUSINESS_NAME to businessName,
                    DebtReminderMonitorWorker.KEY_CURRENCY to currency,
                    DebtReminderMonitorWorker.KEY_NOTIFICATIONS_ENABLED to notificationsEnabled,
                    DebtReminderMonitorWorker.KEY_SMS_REMINDERS_ENABLED to smsRemindersEnabled,
                    DebtReminderMonitorWorker.KEY_LOCK_SCREEN_MASKED to lockScreenMasked,
                    DebtReminderMonitorWorker.KEY_QUIET_START_HOUR to quietStartHour,
                    DebtReminderMonitorWorker.KEY_QUIET_END_HOUR to quietEndHour
                )
            )
            .addTag(tagFor(businessId))
            .build()

        workManager.enqueueUniquePeriodicWork(
            periodicWorkName(businessId),
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun triggerImmediateCheck(
        businessId: String,
        businessName: String,
        currency: String,
        lockScreenMasked: Boolean = true,
        quietStartHour: Int = 21,
        quietEndHour: Int = 7,
        notificationsEnabled: Boolean = true,
        smsRemindersEnabled: Boolean = true
    ) {
        if (businessId.isBlank() || (!notificationsEnabled && !smsRemindersEnabled)) return
        val request = OneTimeWorkRequestBuilder<DebtReminderMonitorWorker>()
            .setInputData(
                workDataOf(
                    DebtReminderMonitorWorker.KEY_BUSINESS_ID to businessId,
                    DebtReminderMonitorWorker.KEY_BUSINESS_NAME to businessName,
                    DebtReminderMonitorWorker.KEY_CURRENCY to currency,
                    DebtReminderMonitorWorker.KEY_NOTIFICATIONS_ENABLED to notificationsEnabled,
                    DebtReminderMonitorWorker.KEY_SMS_REMINDERS_ENABLED to smsRemindersEnabled,
                    DebtReminderMonitorWorker.KEY_LOCK_SCREEN_MASKED to lockScreenMasked,
                    DebtReminderMonitorWorker.KEY_QUIET_START_HOUR to quietStartHour,
                    DebtReminderMonitorWorker.KEY_QUIET_END_HOUR to quietEndHour
                )
            )
            .addTag(tagFor(businessId))
            .build()
        workManager.enqueueUniqueWork(immediateWorkName(businessId), ExistingWorkPolicy.REPLACE, request)
    }

    fun cancel(businessId: String) {
        if (businessId.isBlank()) return
        workManager.cancelUniqueWork(periodicWorkName(businessId))
        workManager.cancelUniqueWork(immediateWorkName(businessId))
    }

    private fun periodicWorkName(businessId: String) = "universal_pos_periodic_debt_reminders_$businessId"
    private fun immediateWorkName(businessId: String) = "universal_pos_immediate_debt_reminders_$businessId"
    private fun tagFor(businessId: String) = "universal_pos_debt_reminders_$businessId"
}

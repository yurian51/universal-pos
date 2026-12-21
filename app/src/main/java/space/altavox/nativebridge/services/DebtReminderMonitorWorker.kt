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
import space.altavox.domain.model.DebtReminder
import space.altavox.domain.model.PromiseToPay
import space.altavox.domain.model.Sale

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
        val overdue = openCreditSales.filter { (CreditControlEngine.daysOverdue(it.dueDateIso, today) ?: 0L) > 0L }
        val dueToday = openCreditSales.filter { CreditControlEngine.daysOverdue(it.dueDateIso, today) == 0L }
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

class DebtReminderMonitorWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val businessId = inputData.getString(KEY_BUSINESS_ID).orEmpty().trim()
        val businessName = inputData.getString(KEY_BUSINESS_NAME).orEmpty().trim()
        val currency = inputData.getString(KEY_CURRENCY).orEmpty().ifBlank { "TZS" }
        val notificationsEnabled = inputData.getBoolean(KEY_NOTIFICATIONS_ENABLED, true)
        val lockScreenMasked = inputData.getBoolean(KEY_LOCK_SCREEN_MASKED, true)
        val quietStartHour = inputData.getInt(KEY_QUIET_START_HOUR, 21)
        val quietEndHour = inputData.getInt(KEY_QUIET_END_HOUR, 7)

        if (!notificationsEnabled || businessId.isEmpty()) {
            return Result.success(workDataOf(KEY_ALERT_COUNT to 0))
        }

        val currentHour = LocalTime.now().hour
        if (CustomerDebtEngine.isInsideQuietHours(currentHour, quietStartHour, quietEndHour)) {
            return Result.success(
                workDataOf(
                    KEY_ALERT_COUNT to 0,
                    KEY_RESULT_MESSAGE to "Skipped inside quiet hours ($quietStartHour:00-$quietEndHour:00)"
                )
            )
        }

        return try {
            val uid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull().orEmpty()
            val dbRoom = AppDatabase.getInstance(applicationContext)
            var sales = emptyList<Sale>()
            var promises = emptyList<PromiseToPay>()
            var reminders = emptyList<DebtReminder>()

            if (uid.isNotBlank()) {
                val databaseId = applicationContext.getString(R.string.firestore_database_id)
                val fs = FirebaseFirestore.getInstance(databaseId)
                val bizRef = fs.collection("businesses").document(businessId)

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

            val digest = DebtReminderEvaluator.buildDigest(sales, promises, reminders, currency)
            if (digest.totalAlerts > 0) {
                postDebtReminderNotification(businessId, businessName, currency, digest, lockScreenMasked)
                val smsRepo = runCatching { space.altavox.data.sms.SmsRepository.createStandalone(applicationContext) }.getOrNull()
                if (smsRepo != null) {
                    val nowMs = System.currentTimeMillis()
                    val dueReminders = reminders.filter {
                        it.customerPhone.isNotBlank() &&
                            ((it.status == "SCHEDULED" && it.scheduledEpochMs <= nowMs) ||
                                (it.status == "SNOOZED" && it.snoozedUntilEpochMs in 1L..nowMs))
                    }.take(10)
                    dueReminders.forEach { reminder ->
                        runCatching {
                            smsRepo.dispatchAutomatedEventIfEligible(
                                businessId = businessId,
                                branchId = "",
                                category = space.altavox.domain.sms.SmsCategory.DEBT_REMINDER,
                                rawPhone = reminder.customerPhone,
                                customerId = reminder.customerId,
                                customerName = reminder.customerName,
                                sourceEntityType = "DEBT_REMINDER",
                                sourceEntityId = reminder.id.ifBlank { reminder.saleId.ifBlank { reminder.customerId } },
                                variables = mapOf(
                                    "business_name" to businessName.ifBlank { "Universal POS" },
                                    "customer_name" to reminder.customerName.ifBlank { "Customer" },
                                    "currency" to currency,
                                    "amount" to MoneyFormatter.formatAmountOnly(reminder.amountDueMinor, currency),
                                    "due_date" to reminder.dueDateIso.ifBlank { "Today" },
                                    "reference" to reminder.receiptNumber.ifBlank { reminder.saleId }
                                ),
                                isSwahili = false,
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
        intervalHours: Long = 6L
    ) {
        if (businessId.isBlank()) return
        if (!notificationsEnabled) {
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
                    DebtReminderMonitorWorker.KEY_NOTIFICATIONS_ENABLED to true,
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
        quietEndHour: Int = 7
    ) {
        if (businessId.isBlank()) return
        val request = OneTimeWorkRequestBuilder<DebtReminderMonitorWorker>()
            .setInputData(
                workDataOf(
                    DebtReminderMonitorWorker.KEY_BUSINESS_ID to businessId,
                    DebtReminderMonitorWorker.KEY_BUSINESS_NAME to businessName,
                    DebtReminderMonitorWorker.KEY_CURRENCY to currency,
                    DebtReminderMonitorWorker.KEY_NOTIFICATIONS_ENABLED to true,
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

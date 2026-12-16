package space.altavox.nativebridge.services

import android.Manifest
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
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import space.altavox.MainActivity
import space.altavox.R
import space.altavox.domain.model.Product
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class InventoryThresholdBreach(
    val productId: String,
    val name: String,
    val sku: String,
    val stockQty: Long,
    val effectiveThreshold: Long,
    val isOutOfStock: Boolean
)

object InventoryAlertEvaluator {

    fun findThresholdBreaches(
        products: List<Product>,
        customThresholdOverride: Long = 0L
    ): List<InventoryThresholdBreach> {
        return products.asSequence()
            .filter { it.isActive && !it.isService }
            .mapNotNull { product ->
                val threshold = if (customThresholdOverride > 0L) {
                    customThresholdOverride
                } else {
                    product.minStockLevel.coerceAtLeast(0L)
                }
                if (product.stockQty <= threshold) {
                    InventoryThresholdBreach(
                        productId = product.id,
                        name = product.name.ifBlank { product.sku.ifBlank { "Unnamed SKU" } },
                        sku = product.sku,
                        stockQty = product.stockQty,
                        effectiveThreshold = threshold,
                        isOutOfStock = product.stockQty <= 0L
                    )
                } else {
                    null
                }
            }
            .sortedWith(
                compareByDescending<InventoryThresholdBreach> { it.isOutOfStock }
                    .thenBy { it.stockQty - it.effectiveThreshold }
                    .thenBy { it.name.lowercase() }
            )
            .toList()
    }

    fun buildNotificationContent(
        businessName: String,
        breaches: List<InventoryThresholdBreach>
    ): Pair<String, String> {
        val outCount = breaches.count { it.isOutOfStock }
        val lowCount = breaches.size - outCount
        val title = when {
            outCount > 0 && lowCount > 0 ->
                "${breaches.size} Stock Alerts ($outCount Out, $lowCount Low)"
            outCount > 0 ->
                "$outCount Out-of-Stock SKU(s) Need Restock"
            else ->
                "$lowCount Low-Stock Item(s) Below Threshold"
        }
        val lead = breaches.take(2).joinToString(", ") {
            "${it.name} (${it.stockQty}/${it.effectiveThreshold})"
        }
        val extra = if (breaches.size > 2) " +${breaches.size - 2} more" else ""
        val prefix = businessName.takeIf { it.isNotBlank() }?.let { "$it: " } ?: ""
        return title to "$prefix$lead$extra"
    }
}

/**
 * WorkManager [CoroutineWorker] that monitors live Firestore product stock levels in
 * `businesses/{businessId}/products` and triggers high-priority local notifications when
 * items fall at or below their configured reorder threshold.
 */
class InventoryThresholdMonitorWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val businessId = inputData.getString(KEY_BUSINESS_ID).orEmpty().trim()
        val businessName = inputData.getString(KEY_BUSINESS_NAME).orEmpty().trim()
        val thresholdOverride = inputData.getLong(KEY_THRESHOLD_OVERRIDE, 0L)
        val notificationsEnabled = inputData.getBoolean(KEY_NOTIFICATIONS_ENABLED, true)

        if (!notificationsEnabled || businessId.isEmpty()) {
            return Result.success(
                workDataOf(
                    KEY_BREACH_COUNT to 0,
                    KEY_RESULT_MESSAGE to "Inventory monitor skipped (disabled or no business)"
                )
            )
        }

        val uid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull().orEmpty()
        if (uid.isBlank()) {
            return Result.success(
                workDataOf(
                    KEY_BREACH_COUNT to 0,
                    KEY_RESULT_MESSAGE to "Inventory monitor waiting for authenticated session"
                )
            )
        }

        return try {
            val databaseId = applicationContext.getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(databaseId)
            val snap = db.collection("businesses")
                .document(businessId)
                .collection("products")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()

            val products = snap.documents.mapNotNull { doc ->
                doc.toObject(Product::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            val breaches = InventoryAlertEvaluator.findThresholdBreaches(products, thresholdOverride)
            if (breaches.isNotEmpty()) {
                postLowStockNotification(businessId, businessName, breaches)
            }
            Result.success(
                workDataOf(
                    KEY_BUSINESS_ID to businessId,
                    KEY_BREACH_COUNT to breaches.size,
                    KEY_RESULT_MESSAGE to "Checked ${products.size} Firestore SKUs: ${breaches.size} below threshold"
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (ex: Exception) {
            if (runAttemptCount < 3) {
                Result.retry()
            } else {
                Result.failure(
                    workDataOf(KEY_RESULT_MESSAGE to (ex.localizedMessage ?: "Inventory check failed"))
                )
            }
        }
    }

    private fun postLowStockNotification(
        businessId: String,
        businessName: String,
        breaches: List<InventoryThresholdBreach>
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        ensureNotificationChannel(applicationContext)
        val (title, summary) = InventoryAlertEvaluator.buildNotificationContent(businessName, breaches)

        val openIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TARGET_DESTINATION, "INVENTORY")
            putExtra(EXTRA_BUSINESS_ID, businessId)
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            notificationIdFor(businessId),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val inboxStyle = NotificationCompat.InboxStyle()
            .setBigContentTitle(title)
        breaches.take(6).forEach { breach ->
            val tag = if (breach.isOutOfStock) "OUT" else "LOW"
            val skuText = breach.sku.takeIf { it.isNotBlank() }?.let { " [$it]" } ?: ""
            inboxStyle.addLine("$tag: ${breach.name}$skuText — ${breach.stockQty} left (min ${breach.effectiveThreshold})")
        }
        if (breaches.size > 6) {
            inboxStyle.setSummaryText("+${breaches.size - 6} more SKUs below threshold")
        }

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_universal_pos_monochrome)
            .setContentTitle(title)
            .setContentText(summary)
            .setStyle(inboxStyle)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(applicationContext)
                .notify(notificationIdFor(businessId), notification)
        }
    }

    companion object {
        const val CHANNEL_ID = "low_stock_alerts"
        const val CHANNEL_NAME = "Low Stock Alerts"
        const val KEY_BUSINESS_ID = "business_id"
        const val KEY_BUSINESS_NAME = "business_name"
        const val KEY_THRESHOLD_OVERRIDE = "threshold_override"
        const val KEY_NOTIFICATIONS_ENABLED = "notifications_enabled"
        const val KEY_BREACH_COUNT = "breach_count"
        const val KEY_RESULT_MESSAGE = "result_message"
        const val EXTRA_TARGET_DESTINATION = "target_destination"
        const val EXTRA_BUSINESS_ID = "business_id"

        fun notificationIdFor(businessId: String): Int =
            ("low_stock_$businessId".hashCode() and 0x7FFFFFFF).coerceAtLeast(1001)

        fun ensureNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    ?: return
                val existing = mgr.getNotificationChannel(CHANNEL_ID)
                if (existing == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        CHANNEL_NAME,
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply {
                        description = "Alerts when Firestore product stock falls at or below reorder threshold."
                    }
                    mgr.createNotificationChannel(channel)
                }
            }
        }
    }
}

@Singleton
class InventoryMonitorScheduler @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val workManager: WorkManager
        get() = WorkManager.getInstance(context.applicationContext)

    fun schedulePeriodicMonitor(
        businessId: String,
        businessName: String = "",
        thresholdOverride: Long = 0L,
        intervalMinutes: Long = 15L
    ) {
        if (businessId.isBlank()) return
        val repeatInterval = intervalMinutes.coerceAtLeast(15L)
        val request = PeriodicWorkRequestBuilder<InventoryThresholdMonitorWorker>(
            repeatInterval,
            TimeUnit.MINUTES
        )
            .setConstraints(networkConstraints())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30L, TimeUnit.SECONDS)
            .setInputData(
                workDataOf(
                    InventoryThresholdMonitorWorker.KEY_BUSINESS_ID to businessId,
                    InventoryThresholdMonitorWorker.KEY_BUSINESS_NAME to businessName,
                    InventoryThresholdMonitorWorker.KEY_THRESHOLD_OVERRIDE to thresholdOverride,
                    InventoryThresholdMonitorWorker.KEY_NOTIFICATIONS_ENABLED to true
                )
            )
            .addTag(monitorTagFor(businessId))
            .build()

        workManager.enqueueUniquePeriodicWork(
            periodicWorkName(businessId),
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun triggerImmediateCheck(
        businessId: String,
        businessName: String = "",
        thresholdOverride: Long = 0L
    ) {
        if (businessId.isBlank()) return
        val request = OneTimeWorkRequestBuilder<InventoryThresholdMonitorWorker>()
            .setConstraints(networkConstraints())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15L, TimeUnit.SECONDS)
            .setInputData(
                workDataOf(
                    InventoryThresholdMonitorWorker.KEY_BUSINESS_ID to businessId,
                    InventoryThresholdMonitorWorker.KEY_BUSINESS_NAME to businessName,
                    InventoryThresholdMonitorWorker.KEY_THRESHOLD_OVERRIDE to thresholdOverride,
                    InventoryThresholdMonitorWorker.KEY_NOTIFICATIONS_ENABLED to true
                )
            )
            .addTag(monitorTagFor(businessId))
            .build()

        workManager.enqueueUniqueWork(
            immediateWorkName(businessId),
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun cancelMonitor(businessId: String) {
        if (businessId.isBlank()) return
        workManager.cancelUniqueWork(periodicWorkName(businessId))
        workManager.cancelUniqueWork(immediateWorkName(businessId))
    }

    fun observeMonitorWork(businessId: String): Flow<List<WorkInfo>> =
        workManager.getWorkInfosByTagFlow(monitorTagFor(businessId))

    internal fun periodicWorkName(businessId: String): String =
        "universal_pos_periodic_inventory_monitor_$businessId"

    internal fun immediateWorkName(businessId: String): String =
        "universal_pos_immediate_inventory_monitor_$businessId"

    internal fun monitorTagFor(businessId: String): String =
        "universal_pos_inventory_monitor_$businessId"

    private fun networkConstraints(): Constraints =
        Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
}

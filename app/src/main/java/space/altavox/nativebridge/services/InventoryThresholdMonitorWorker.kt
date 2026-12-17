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
import space.altavox.data.local.AppDatabase
import space.altavox.data.local.CachedProductEntity
import space.altavox.domain.model.Product
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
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

    const val DEFAULT_COOLDOWN_MS: Long = 6L * 60L * 60L * 1000L // 6 hours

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

    /**
     * Produces a deterministic fingerprint capturing the exact set of breached products,
     * their stock quantities, and thresholds so repeat alerts can be suppressed until
     * stock worsens, a new product breaches, or the cooldown elapses.
     */
    fun computeBreachFingerprint(breaches: List<InventoryThresholdBreach>): String {
        if (breaches.isEmpty()) return ""
        return breaches
            .sortedBy { it.productId }
            .joinToString("|") { "${it.productId}:${it.stockQty}:${it.effectiveThreshold}" }
    }

    /**
     * Returns true when a notification should be posted for [breaches].
     * Always suppresses when [breaches] is empty. Escalates immediately when a new product
     * enters low stock, drops to out-of-stock, or falls further than before; otherwise
     * respects [cooldownMs] unless [force] is true.
     */
    fun shouldNotifyBreaches(
        breaches: List<InventoryThresholdBreach>,
        lastFingerprint: String,
        lastNotifiedEpochMs: Long,
        nowEpochMs: Long,
        cooldownMs: Long = DEFAULT_COOLDOWN_MS,
        force: Boolean = false
    ): Boolean {
        if (breaches.isEmpty()) return false
        if (force) return true
        if (lastFingerprint.isBlank() || lastNotifiedEpochMs <= 0L) return true

        val previousQtyByProduct = mutableMapOf<String, Long>()
        lastFingerprint.split("|").forEach { entry ->
            val parts = entry.split(":")
            if (parts.size >= 2) {
                val id = parts[0]
                val qty = parts[1].toLongOrNull()
                if (id.isNotBlank() && qty != null) {
                    previousQtyByProduct[id] = qty
                }
            }
        }

        val hasNewOrWorsened = breaches.any { breach ->
            val prevQty = previousQtyByProduct[breach.productId]
            prevQty == null ||
                (breach.isOutOfStock && prevQty > 0L) ||
                breach.stockQty < prevQty
        }
        if (hasNewOrWorsened) return true

        val elapsed = (nowEpochMs - lastNotifiedEpochMs).coerceAtLeast(0L)
        return elapsed >= cooldownMs.coerceAtLeast(0L)
    }

    fun buildNotificationContent(
        businessName: String,
        breaches: List<InventoryThresholdBreach>,
        isSwahili: Boolean = false
    ): Pair<String, String> {
        val outCount = breaches.count { it.isOutOfStock }
        val lowCount = breaches.size - outCount
        val title = if (isSwahili) {
            when {
                outCount > 0 && lowCount > 0 ->
                    "Tahadhari ${breaches.size} za Stoo ($outCount Zimeisha, $lowCount Chini)"
                outCount > 0 ->
                    "Bidhaa $outCount Zimeisha Stoo"
                else ->
                    "Bidhaa $lowCount Zinakaribia Kuisha Stoo"
            }
        } else {
            when {
                outCount > 0 && lowCount > 0 ->
                    "${breaches.size} Stock Alerts ($outCount Out, $lowCount Low)"
                outCount > 0 ->
                    "$outCount Out-of-Stock SKU(s) Need Restock"
                else ->
                    "$lowCount Low-Stock Item(s) Below Threshold"
            }
        }
        val lead = breaches.take(2).joinToString(", ") {
            "${it.name} (${it.stockQty}/${it.effectiveThreshold})"
        }
        val extra = if (breaches.size > 2) {
            if (isSwahili) " +${breaches.size - 2} zaidi" else " +${breaches.size - 2} more"
        } else {
            ""
        }
        val prefix = businessName.takeIf { it.isNotBlank() }?.let { "$it: " } ?: ""
        return title to "$prefix$lead$extra"
    }
}

private fun CachedProductEntity.toAlertProduct(): Product = Product(
    id = id,
    businessId = businessId,
    branchId = branchId,
    name = name,
    sku = sku,
    itemType = itemType,
    stockQty = stockQty,
    minStockLevel = minStockLevel,
    isActive = isActive
)

/**
 * WorkManager [CoroutineWorker] that monitors product stock levels in
 * `businesses/{businessId}/products` (with offline Room cache fallback when offline or
 * unreachable) and triggers local notifications when items fall at or below their
 * configured reorder threshold, with deduplication to avoid repeat alert fatigue.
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
        val language = inputData.getString(KEY_LANGUAGE).orEmpty().ifBlank { "en" }
        val forceNotify = inputData.getBoolean(KEY_FORCE_NOTIFY, false)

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
            val remoteProducts = fetchRemoteProducts(businessId, uid)
            val (products, sourceLabel) = if (remoteProducts != null) {
                remoteProducts to "Firestore"
            } else {
                val cached = loadCachedProducts(businessId)
                cached to "offline cache"
            }

            if (remoteProducts == null && products.isEmpty() && runAttemptCount < 2) {
                return Result.retry()
            }

            val breaches = evaluateAndNotifyLocal(
                context = applicationContext,
                businessId = businessId,
                businessName = businessName,
                products = products,
                thresholdOverride = thresholdOverride,
                language = language,
                force = forceNotify
            )
            Result.success(
                workDataOf(
                    KEY_BUSINESS_ID to businessId,
                    KEY_BREACH_COUNT to breaches.size,
                    KEY_RESULT_MESSAGE to "Checked ${products.size} $sourceLabel SKUs: ${breaches.size} below threshold"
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

    private suspend fun fetchRemoteProducts(businessId: String, uid: String): List<Product>? {
        return try {
            withTimeoutOrNull(12_000L) {
                val databaseId = applicationContext.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val snap = db.collection("businesses")
                    .document(businessId)
                    .collection("products")
                    .whereArrayContains("memberUids", uid)
                    .get()
                    .await()
                snap.documents.mapNotNull { doc ->
                    doc.toObject(Product::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun loadCachedProducts(businessId: String): List<Product> {
        return runCatching {
            AppDatabase.getInstance(applicationContext)
                .productCacheDao()
                .observeProducts(businessId)
                .first()
                .map { it.toAlertProduct() }
        }.getOrDefault(emptyList())
    }

    companion object {
        const val CHANNEL_ID = "low_stock_alerts"
        const val CHANNEL_NAME = "Low Stock Alerts"
        const val KEY_BUSINESS_ID = "business_id"
        const val KEY_BUSINESS_NAME = "business_name"
        const val KEY_THRESHOLD_OVERRIDE = "threshold_override"
        const val KEY_NOTIFICATIONS_ENABLED = "notifications_enabled"
        const val KEY_LANGUAGE = "language"
        const val KEY_FORCE_NOTIFY = "force_notify"
        const val KEY_BREACH_COUNT = "breach_count"
        const val KEY_RESULT_MESSAGE = "result_message"
        const val EXTRA_TARGET_DESTINATION = "target_destination"
        const val EXTRA_BUSINESS_ID = "business_id"
        const val EXTRA_INVENTORY_FILTER = "inventory_filter"
        private const val ALERT_STATE_PREFS = "universal_pos_low_stock_alert_state"

        fun notificationIdFor(businessId: String): Int =
            ("low_stock_$businessId".hashCode() and 0x7FFFFFFF).coerceAtLeast(1001)

        fun ensureNotificationChannel(context: Context, isSwahili: Boolean = false) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    ?: return
                val existing = mgr.getNotificationChannel(CHANNEL_ID)
                if (existing == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        if (isSwahili) "Tahadhari za Stoo Chini" else CHANNEL_NAME,
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply {
                        description = if (isSwahili) {
                            "Arifa wakati idadi ya bidhaa stoo inapofikia au kushuka chini ya kiwango cha chini."
                        } else {
                            "Alerts when product stock falls at or below reorder threshold."
                        }
                    }
                    mgr.createNotificationChannel(channel)
                }
            }
        }

        /**
         * Evaluates [products] synchronously/offline for low-stock threshold breaches and posts
         * a localized notification when warranted by deduplication rules (or immediately when [force] is true).
         * Clears any stale notification and saved alert state when all products are healthy.
         */
        fun evaluateAndNotifyLocal(
            context: Context,
            businessId: String,
            businessName: String,
            products: List<Product>,
            thresholdOverride: Long = 0L,
            language: String = "en",
            force: Boolean = false,
            nowEpochMs: Long = System.currentTimeMillis()
        ): List<InventoryThresholdBreach> {
            val appCtx = context.applicationContext
            val breaches = InventoryAlertEvaluator.findThresholdBreaches(products, thresholdOverride)
            if (businessId.isBlank()) return breaches

            val prefs = appCtx.getSharedPreferences(ALERT_STATE_PREFS, Context.MODE_PRIVATE)
            val fpKey = "fp_$businessId"
            val tsKey = "ts_$businessId"

            if (breaches.isEmpty()) {
                prefs.edit().remove(fpKey).remove(tsKey).apply()
                runCatching {
                    NotificationManagerCompat.from(appCtx).cancel(notificationIdFor(businessId))
                }
                return breaches
            }

            val lastFp = prefs.getString(fpKey, "").orEmpty()
            val lastTs = prefs.getLong(tsKey, 0L)
            val shouldNotify = InventoryAlertEvaluator.shouldNotifyBreaches(
                breaches = breaches,
                lastFingerprint = lastFp,
                lastNotifiedEpochMs = lastTs,
                nowEpochMs = nowEpochMs,
                force = force
            )
            if (shouldNotify) {
                val posted = postLowStockNotification(
                    context = appCtx,
                    businessId = businessId,
                    businessName = businessName,
                    breaches = breaches,
                    isSwahili = language.equals("sw", ignoreCase = true)
                )
                if (posted) {
                    prefs.edit()
                        .putString(fpKey, InventoryAlertEvaluator.computeBreachFingerprint(breaches))
                        .putLong(tsKey, nowEpochMs)
                        .apply()
                }
            }
            return breaches
        }

        fun clearAlertState(context: Context, businessId: String) {
            if (businessId.isBlank()) return
            val appCtx = context.applicationContext
            appCtx.getSharedPreferences(ALERT_STATE_PREFS, Context.MODE_PRIVATE)
                .edit()
                .remove("fp_$businessId")
                .remove("ts_$businessId")
                .apply()
            runCatching {
                NotificationManagerCompat.from(appCtx).cancel(notificationIdFor(businessId))
            }
        }

        internal fun postLowStockNotification(
            context: Context,
            businessId: String,
            businessName: String,
            breaches: List<InventoryThresholdBreach>,
            isSwahili: Boolean = false
        ): Boolean {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return false
            }

            ensureNotificationChannel(context, isSwahili)
            val (title, summary) = InventoryAlertEvaluator.buildNotificationContent(
                businessName = businessName,
                breaches = breaches,
                isSwahili = isSwahili
            )

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_TARGET_DESTINATION, "INVENTORY")
                putExtra(EXTRA_INVENTORY_FILTER, "LOW")
                putExtra(EXTRA_BUSINESS_ID, businessId)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                notificationIdFor(businessId),
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val inboxStyle = NotificationCompat.InboxStyle()
                .setBigContentTitle(title)
            breaches.take(6).forEach { breach ->
                val tag = if (isSwahili) {
                    if (breach.isOutOfStock) "IMEISHA" else "CHINI"
                } else {
                    if (breach.isOutOfStock) "OUT" else "LOW"
                }
                val skuText = breach.sku.takeIf { it.isNotBlank() }?.let { " [$it]" } ?: ""
                val line = if (isSwahili) {
                    "$tag: ${breach.name}$skuText — zimebaki ${breach.stockQty} (kiwango ${breach.effectiveThreshold})"
                } else {
                    "$tag: ${breach.name}$skuText — ${breach.stockQty} left (min ${breach.effectiveThreshold})"
                }
                inboxStyle.addLine(line)
            }
            if (breaches.size > 6) {
                inboxStyle.setSummaryText(
                    if (isSwahili) "+${breaches.size - 6} bidhaa nyingine zinahitaji kujazwa"
                    else "+${breaches.size - 6} more SKUs below threshold"
                )
            }

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_universal_pos_monochrome)
                .setContentTitle(title)
                .setContentText(summary)
                .setStyle(inboxStyle)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            return runCatching {
                NotificationManagerCompat.from(context)
                    .notify(notificationIdFor(businessId), notification)
                true
            }.getOrDefault(false)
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
        intervalMinutes: Long = 15L,
        language: String = "en"
    ) {
        if (businessId.isBlank()) return
        val repeatInterval = intervalMinutes.coerceAtLeast(15L)
        val request = PeriodicWorkRequestBuilder<InventoryThresholdMonitorWorker>(
            repeatInterval,
            TimeUnit.MINUTES
        )
            .setConstraints(monitorConstraints())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30L, TimeUnit.SECONDS)
            .setInputData(
                workDataOf(
                    InventoryThresholdMonitorWorker.KEY_BUSINESS_ID to businessId,
                    InventoryThresholdMonitorWorker.KEY_BUSINESS_NAME to businessName,
                    InventoryThresholdMonitorWorker.KEY_THRESHOLD_OVERRIDE to thresholdOverride,
                    InventoryThresholdMonitorWorker.KEY_NOTIFICATIONS_ENABLED to true,
                    InventoryThresholdMonitorWorker.KEY_LANGUAGE to language.ifBlank { "en" }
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
        thresholdOverride: Long = 0L,
        language: String = "en",
        forceNotify: Boolean = false
    ) {
        if (businessId.isBlank()) return
        val request = OneTimeWorkRequestBuilder<InventoryThresholdMonitorWorker>()
            .setConstraints(monitorConstraints())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15L, TimeUnit.SECONDS)
            .setInputData(
                workDataOf(
                    InventoryThresholdMonitorWorker.KEY_BUSINESS_ID to businessId,
                    InventoryThresholdMonitorWorker.KEY_BUSINESS_NAME to businessName,
                    InventoryThresholdMonitorWorker.KEY_THRESHOLD_OVERRIDE to thresholdOverride,
                    InventoryThresholdMonitorWorker.KEY_NOTIFICATIONS_ENABLED to true,
                    InventoryThresholdMonitorWorker.KEY_LANGUAGE to language.ifBlank { "en" },
                    InventoryThresholdMonitorWorker.KEY_FORCE_NOTIFY to forceNotify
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

    // Offline-first: do not require connectivity; worker uses Firestore when online and Room cache when offline.
    private fun monitorConstraints(): Constraints =
        Constraints.Builder()
            .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
            .build()
}

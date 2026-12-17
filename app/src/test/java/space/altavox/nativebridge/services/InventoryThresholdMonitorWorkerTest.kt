package space.altavox.nativebridge.services

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import space.altavox.domain.model.Product
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class InventoryThresholdMonitorWorkerTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val config = Configuration.Builder()
            .setMinimumLoggingLevel(android.util.Log.DEBUG)
            .build()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, config)
    }

    @Test
    fun `evaluator detects stock breaches and ignores inactive SKUs and services`() {
        val products = listOf(
            Product(id = "p1", name = "Cooking Oil 5L", sku = "OIL-5L", stockQty = 0L, minStockLevel = 5L, isActive = true),
            Product(id = "p2", name = "Basmati Rice 2kg", sku = "RIC-2K", stockQty = 4L, minStockLevel = 5L, isActive = true),
            Product(id = "p3", name = "Sugar 1kg", sku = "SUG-1K", stockQty = 12L, minStockLevel = 5L, isActive = true),
            Product(id = "p4", name = "Discontinued Soda", sku = "OLD-1", stockQty = 0L, minStockLevel = 5L, isActive = false),
            Product(id = "p5", itemType = "SERVICE", name = "Passport Photo", sku = "SRV-PHOTO", stockQty = 0L, minStockLevel = 5L, isActive = true)
        )

        val breaches = InventoryAlertEvaluator.findThresholdBreaches(products)
        assertEquals(2, breaches.size)
        assertFalse(breaches.any { it.productId == "p5" })
        assertEquals("p1", breaches[0].productId)
        assertTrue(breaches[0].isOutOfStock)
        assertEquals("p2", breaches[1].productId)
        assertFalse(breaches[1].isOutOfStock)

        val (title, body) = InventoryAlertEvaluator.buildNotificationContent("Karibu Mart", breaches)
        assertTrue(title.contains("2 Stock Alerts"))
        assertTrue(body.contains("Karibu Mart"))
        assertTrue(body.contains("Cooking Oil 5L"))
    }

    @Test
    fun `evaluator honors custom global threshold override when greater than zero`() {
        val products = listOf(
            Product(id = "p1", name = "Milk 1L", sku = "MLK-1L", stockQty = 8L, minStockLevel = 3L, isActive = true),
            Product(id = "p2", name = "Bread", sku = "BRD-1", stockQty = 15L, minStockLevel = 3L, isActive = true)
        )

        assertTrue(InventoryAlertEvaluator.findThresholdBreaches(products, customThresholdOverride = 0L).isEmpty())
        val customBreaches = InventoryAlertEvaluator.findThresholdBreaches(products, customThresholdOverride = 10L)
        assertEquals(1, customBreaches.size)
        assertEquals("p1", customBreaches[0].productId)
        assertEquals(10L, customBreaches[0].effectiveThreshold)
    }

    @Test
    fun `scheduler enqueues and cancels unique periodic and immediate WorkManager tasks`() {
        val scheduler = InventoryMonitorScheduler(context)
        val wm = WorkManager.getInstance(context)

        scheduler.schedulePeriodicMonitor("biz_123", "Karibu Enterprise", thresholdOverride = 5L)
        val periodicInfos = wm.getWorkInfosForUniqueWork(scheduler.periodicWorkName("biz_123")).get()
        assertEquals(1, periodicInfos.size)
        assertTrue(
            "Expected ENQUEUED or RUNNING, was ${periodicInfos[0].state}",
            periodicInfos[0].state in setOf(WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING)
        )

        scheduler.triggerImmediateCheck("biz_123", "Karibu Enterprise", thresholdOverride = 5L)
        val immediateInfos = wm.getWorkInfosForUniqueWork(scheduler.immediateWorkName("biz_123")).get()
        assertEquals(1, immediateInfos.size)

        scheduler.cancelMonitor("biz_123")
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        val cancelled = wm.getWorkInfosForUniqueWork(scheduler.periodicWorkName("biz_123")).get()
        assertEquals(WorkInfo.State.CANCELLED, cancelled[0].state)
    }

    @Test
    fun `notification channel low_stock_alerts is registered with high importance`() {
        InventoryThresholdMonitorWorker.ensureNotificationChannel(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = mgr.getNotificationChannel(InventoryThresholdMonitorWorker.CHANNEL_ID)
            assertNotNull(ch)
            assertEquals(NotificationManager.IMPORTANCE_HIGH, ch.importance)
        }
    }

    @Test
    fun `shouldNotifyBreaches deduplicates within cooldown and escalates on new or worse stock`() {
        val t0 = 1_700_000_000_000L
        val cooldown = InventoryAlertEvaluator.DEFAULT_COOLDOWN_MS
        val initial = listOf(
            InventoryThresholdBreach("p1", "Sugar", "SUG-1", stockQty = 4L, effectiveThreshold = 5L, isOutOfStock = false)
        )
        val fp = InventoryAlertEvaluator.computeBreachFingerprint(initial)

        // Empty suppresses even when forced
        assertFalse(InventoryAlertEvaluator.shouldNotifyBreaches(emptyList(), "", 0L, t0, force = true))
        // First run notifies
        assertTrue(InventoryAlertEvaluator.shouldNotifyBreaches(initial, "", 0L, t0))
        // Unchanged within cooldown suppresses
        assertFalse(InventoryAlertEvaluator.shouldNotifyBreaches(initial, fp, t0, t0 + cooldown - 1_000L))
        // Forced bypasses cooldown
        assertTrue(InventoryAlertEvaluator.shouldNotifyBreaches(initial, fp, t0, t0 + 1_000L, force = true))
        // After cooldown notifies again
        assertTrue(InventoryAlertEvaluator.shouldNotifyBreaches(initial, fp, t0, t0 + cooldown))
        // Lower quantity escalates immediately
        val lower = listOf(
            InventoryThresholdBreach("p1", "Sugar", "SUG-1", stockQty = 2L, effectiveThreshold = 5L, isOutOfStock = false)
        )
        assertTrue(InventoryAlertEvaluator.shouldNotifyBreaches(lower, fp, t0, t0 + 5_000L))
        // Drop to out-of-stock escalates immediately
        val out = listOf(
            InventoryThresholdBreach("p1", "Sugar", "SUG-1", stockQty = 0L, effectiveThreshold = 5L, isOutOfStock = true)
        )
        assertTrue(InventoryAlertEvaluator.shouldNotifyBreaches(out, fp, t0, t0 + 5_000L))
        // New breaching product escalates immediately
        val added = initial + InventoryThresholdBreach("p2", "Salt", "SLT-1", stockQty = 3L, effectiveThreshold = 5L, isOutOfStock = false)
        assertTrue(InventoryAlertEvaluator.shouldNotifyBreaches(added, fp, t0, t0 + 5_000L))
    }

    @Test
    fun `buildNotificationContent localizes mixed out-only and low-only alerts into Swahili`() {
        val outItem = InventoryThresholdBreach("p1", "Mafuta", "OIL-1", 0L, 5L, true)
        val lowItem = InventoryThresholdBreach("p2", "Mchele", "RIC-1", 3L, 5L, false)

        val (mixedTitle, mixedBody) = InventoryAlertEvaluator.buildNotificationContent("Duka Letu", listOf(outItem, lowItem), isSwahili = true)
        assertTrue(mixedTitle.contains("Tahadhari 2"))
        assertTrue(mixedTitle.contains("Zimeisha"))
        assertTrue(mixedTitle.contains("Chini"))
        assertTrue(mixedBody.contains("Duka Letu"))

        val (outTitle, _) = InventoryAlertEvaluator.buildNotificationContent("Duka Letu", listOf(outItem), isSwahili = true)
        assertTrue(outTitle.contains("Zimeisha Stoo"))

        val (lowTitle, _) = InventoryAlertEvaluator.buildNotificationContent("Duka Letu", listOf(lowItem), isSwahili = true)
        assertTrue(lowTitle.contains("Zinakaribia Kuisha Stoo"))
    }

    @Test
    fun `scheduled periodic monitor uses offline-first NetworkType NOT_REQUIRED`() {
        val scheduler = InventoryMonitorScheduler(context)
        val wm = WorkManager.getInstance(context)

        scheduler.schedulePeriodicMonitor("biz_offline", "Karibu", language = "sw")
        val info = wm.getWorkInfosForUniqueWork(scheduler.periodicWorkName("biz_offline")).get().single()
        assertEquals(NetworkType.NOT_REQUIRED, info.constraints.requiredNetworkType)
        scheduler.cancelMonitor("biz_offline")
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `evaluateAndNotifyLocal posts once deduplicates escalates sets deep link and cancels when healthy`() {
        val app = context.applicationContext as Application
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowMgr = Shadows.shadowOf(mgr)
        val bizId = "biz_local_alert"
        InventoryThresholdMonitorWorker.clearAlertState(context, bizId)
        mgr.cancelAll()

        val t0 = 1_700_000_000_000L
        val lowProducts = listOf(
            Product(id = "p1", name = "A4 Ream", sku = "A4-1", stockQty = 3L, minStockLevel = 5L, isActive = true)
        )

        InventoryThresholdMonitorWorker.evaluateAndNotifyLocal(
            context = context,
            businessId = bizId,
            businessName = "Karibu",
            products = lowProducts,
            language = "sw",
            nowEpochMs = t0
        )
        assertEquals(1, shadowMgr.allNotifications.size)
        val posted = shadowMgr.allNotifications.single()
        val savedIntent = Shadows.shadowOf(posted.contentIntent).savedIntent
        assertEquals("INVENTORY", savedIntent.getStringExtra(InventoryThresholdMonitorWorker.EXTRA_TARGET_DESTINATION))
        assertEquals("LOW", savedIntent.getStringExtra(InventoryThresholdMonitorWorker.EXTRA_INVENTORY_FILTER))

        // Clear shadow without clearing prefs; unchanged breach inside cooldown must NOT re-post
        mgr.cancelAll()
        InventoryThresholdMonitorWorker.evaluateAndNotifyLocal(
            context = context,
            businessId = bizId,
            businessName = "Karibu",
            products = lowProducts,
            language = "sw",
            nowEpochMs = t0 + 60_000L
        )
        assertEquals(0, shadowMgr.allNotifications.size)

        // Lower qty escalates immediately
        val worseProducts = listOf(
            Product(id = "p1", name = "A4 Ream", sku = "A4-1", stockQty = 0L, minStockLevel = 5L, isActive = true)
        )
        InventoryThresholdMonitorWorker.evaluateAndNotifyLocal(
            context = context,
            businessId = bizId,
            businessName = "Karibu",
            products = worseProducts,
            language = "sw",
            nowEpochMs = t0 + 120_000L
        )
        assertEquals(1, shadowMgr.allNotifications.size)

        // Restocked -> cancels existing notification
        val healthy = listOf(
            Product(id = "p1", name = "A4 Ream", sku = "A4-1", stockQty = 20L, minStockLevel = 5L, isActive = true)
        )
        InventoryThresholdMonitorWorker.evaluateAndNotifyLocal(
            context = context,
            businessId = bizId,
            businessName = "Karibu",
            products = healthy,
            language = "sw",
            nowEpochMs = t0 + 180_000L
        )
        assertEquals(0, shadowMgr.allNotifications.size)
    }
}

package space.altavox.nativebridge.services

import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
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
        assertEquals(WorkInfo.State.ENQUEUED, periodicInfos[0].state)

        scheduler.triggerImmediateCheck("biz_123", "Karibu Enterprise", thresholdOverride = 5L)
        val immediateInfos = wm.getWorkInfosForUniqueWork(scheduler.immediateWorkName("biz_123")).get()
        assertEquals(1, immediateInfos.size)

        scheduler.cancelMonitor("biz_123")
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
}

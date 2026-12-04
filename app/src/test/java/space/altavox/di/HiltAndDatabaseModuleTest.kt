package space.altavox.di

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import androidx.work.workDataOf
import space.altavox.Hilt_MainActivity
import space.altavox.Hilt_UniversalPosApplication
import space.altavox.MainActivity
import space.altavox.UniversalPosApplication
import space.altavox.data.local.AppDatabase
import space.altavox.data.local.Product
import space.altavox.nativebridge.services.PosSyncWorker
import dagger.hilt.internal.GeneratedComponentManagerHolder
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HiltAndDatabaseModuleTest {

    @Test
    fun `application and main activity declare Hilt annotations and manifest registration`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals(
            UniversalPosApplication::class.java.name,
            context.applicationInfo.className
        )
        assertTrue(context is UniversalPosApplication)
        assertTrue(Application::class.java.isAssignableFrom(UniversalPosApplication::class.java))
        assertTrue(Hilt_UniversalPosApplication::class.java.isAssignableFrom(UniversalPosApplication::class.java))
        assertTrue(GeneratedComponentManagerHolder::class.java.isAssignableFrom(UniversalPosApplication::class.java))
        assertTrue(Hilt_MainActivity::class.java.isAssignableFrom(MainActivity::class.java))
        assertTrue(GeneratedComponentManagerHolder::class.java.isAssignableFrom(MainActivity::class.java))
    }

    @Test
    fun `database module provides singleton Room AppDatabase DAOs and wires hybrid native engine`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db1 = DatabaseModule.provideAppDatabase(context)
        val db2 = DatabaseModule.provideAppDatabase(context)
        assertSame(db1, db2)

        val productDao = DatabaseModule.provideProductDao(db1)
        val queueDao = DatabaseModule.provideOfflineSaleQueueDao(db1)
        assertNotNull(DatabaseModule.provideProductCacheDao(db1))
        assertNotNull(DatabaseModule.provideCustomerCacheDao(db1))
        assertNotNull(DatabaseModule.provideParkedCartDao(db1))
        assertNotNull(DatabaseModule.provideOutboxEventDao(db1))
        assertNotNull(DatabaseModule.provideSimulationScenarioDao(db1))
        assertNotNull(DatabaseModule.provideLocalProductRepository(productDao))
        assertNotNull(DatabaseModule.provideProductRepository(productDao))
        assertNotNull(NativeBridgeModule.provideBackgroundSyncService(context))

        val engine = NativeBridgeModule.provideUniversalPosNativeEngine(context, queueDao)
        assertNotNull(NativeBridgeModule.providePrinterBridge(engine))
        assertNotNull(NativeBridgeModule.provideScannerBridge(engine))
        assertNotNull(NativeBridgeModule.provideCashDrawerBridge(engine))
        assertNotNull(NativeBridgeModule.provideNfcBridge(engine))
        assertNotNull(NativeBridgeModule.providePaymentTerminalBridge(engine))
        assertNotNull(NativeBridgeModule.provideDeviceManagementBridge(engine))
        assertNotNull(NativeBridgeModule.provideBiometricBridge(engine))
        assertNotNull(NativeBridgeModule.provideBackgroundServiceBridge(engine))
        assertNotNull(NativeBridgeModule.provideNativeStorageBridge(engine))
        engine.release()
    }

    @Test
    fun `product repository supports insert lookup by id or sku update and delete`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val memDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = DatabaseModule.provideProductRepository(memDb.productDao())
            val insertedId = repo.insert(
                Product(
                    name = "Thermal Paper Roll 80mm",
                    sku = "SKU-TP-80",
                    price = 3500.0,
                    barcode = "6201009998881",
                    stockQuantity = 24,
                    minStockLevel = 5
                )
            ).toInt()
            val byId = repo.getById(insertedId)
            val bySku = repo.findBySku("SKU-TP-80")
            assertNotNull(byId)
            assertEquals("Thermal Paper Roll 80mm", bySku?.name)

            repo.adjustStock(insertedId, -4)
            assertEquals(20, repo.getById(insertedId)?.stockQuantity)

            repo.deleteById(insertedId)
            assertNull(repo.getById(insertedId))
        } finally {
            memDb.close()
        }
    }

    @Test
    fun `background sync service enqueues WorkManager periodic and one-time work cleanly`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val config = Configuration.Builder().build()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, config)
        val syncService = NativeBridgeModule.provideBackgroundSyncService(context)

        syncService.schedulePeriodicSync(businessId = "biz-sync-1", intervalMinutes = 15L)
        syncService.triggerImmediateSync(businessId = "biz-sync-1")

        val infos = WorkManager.getInstance(context)
            .getWorkInfosByTag(syncService.syncTagFor("biz-sync-1"))
            .get()
        assertEquals(2, infos.size)
        assertTrue(infos.any { it.state == WorkInfo.State.ENQUEUED })

        val worker = TestListenableWorkerBuilder<PosSyncWorker>(context)
            .setInputData(workDataOf(PosSyncWorker.KEY_BUSINESS_ID to "biz-sync-1"))
            .build()
        val workerResult = worker.doWork()
        assertTrue(workerResult is ListenableWorker.Result.Success)
    }

    @Test
    fun `firebase functions initializes with NoOpInstanceIdRegistrar without eager legacy iid`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val app = com.google.firebase.FirebaseApp.getApps(context).firstOrNull()
            ?: com.google.firebase.FirebaseApp.initializeApp(
                context,
                com.google.firebase.FirebaseOptions.Builder()
                    .setApplicationId("1:754456491575:android:38e2a0915e85a90a85b1b2")
                    .setApiKey("AIzaSyTestKeyForUnitTestOnly000000000000")
                    .setProjectId("space-altavox-universalp-c28ef")
                    .build()
            )
        assertNotNull(app)
        val iidInternal = app.get(com.google.firebase.iid.internal.FirebaseInstanceIdInternal::class.java)
        assertNotNull(iidInternal)
        assertNull(iidInternal.token)
        assertNotNull(com.google.firebase.functions.FirebaseFunctions.getInstance(app, "us-central1"))
    }
}

package space.altavox.ui

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import space.altavox.R
import space.altavox.data.export.FirestoreDataExportService
import space.altavox.data.local.AppDatabase
import space.altavox.data.local.PaperRepository
import space.altavox.data.local.PosDatabase
import space.altavox.data.remote.PosRepository
import space.altavox.ui.screens.paper.PaperViewModel

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PosViewModelCrashRegressionTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var appContext: Context
    private lateinit var posDb: PosDatabase
    private lateinit var appDb: AppDatabase

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        appContext = ApplicationProvider.getApplicationContext()
        if (FirebaseApp.getApps(appContext).isEmpty()) {
            FirebaseApp.initializeApp(appContext)
        }
        posDb = Room.inMemoryDatabaseBuilder(appContext, PosDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor(Runnable::run)
            .setTransactionExecutor(Runnable::run)
            .build()
        appDb = Room.inMemoryDatabaseBuilder(appContext, AppDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor(Runnable::run)
            .setTransactionExecutor(Runnable::run)
            .build()
    }

    @After
    fun tearDown() {
        appDb.close()
        posDb.close()
        Dispatchers.resetMain()
    }

    @Test
    fun posViewModel_initializesAfterSignInWithoutNullPointerCrash() = runTest(testDispatcher) {
        val dbId = appContext.getString(R.string.firestore_database_id)
        val firestore = FirebaseFirestore.getInstance(dbId)
        val auth = Firebase.auth
        val repository = PosRepository(
            db = firestore,
            localDb = posDb,
            auth = auth,
            appContext = appContext
        )
        val paperRepository = PaperRepository(
            appDatabase = appDb,
            paperDao = appDb.paperDao(),
            offlineExpenseQueueDao = appDb.offlineExpenseQueueDao(),
            outboxEventDao = appDb.outboxEventDao()
        )
        val exportService = FirestoreDataExportService(db = firestore, auth = auth)

        val viewModel = PosViewModel(
            repository = repository,
            productDao = posDb.productDao(),
            serviceOrderDao = appDb.serviceOrderDao(),
            paperRepository = paperRepository,
            firestoreExportService = exportService,
            appContext = appContext,
            currentUserId = "test_uid_123",
            userDisplayName = "Test Merchant",
            userEmail = "merchant@example.com"
        )

        assertNotNull(viewModel.engines)
        assertNotNull(viewModel.erp)
        assertNotNull(viewModel.suite)

        val collectorJob = launch { viewModel.uiState.collect {} }
        val localProductsJob = launch { viewModel.localProducts.collect {} }
        val serviceOrdersJob = launch { viewModel.serviceOrders.collect {} }

        val initialState = viewModel.uiState.first()
        assertNotNull(initialState)
        assertEquals(emptyList<Any>(), viewModel.localProducts.first())
        assertEquals(emptyList<Any>(), viewModel.serviceOrders.first())

        collectorJob.cancel()
        localProductsJob.cancel()
        serviceOrdersJob.cancel()
    }

    @Test
    fun paperViewModel_observesPaperStreamsCleanly() = runTest(testDispatcher) {
        val paperRepository = PaperRepository(
            appDatabase = appDb,
            paperDao = appDb.paperDao(),
            offlineExpenseQueueDao = appDb.offlineExpenseQueueDao(),
            outboxEventDao = appDb.outboxEventDao()
        )
        val paperViewModel = PaperViewModel(paperRepository)
        val collectorJob = launch { paperViewModel.uiState.collect {} }

        paperViewModel.bindBusiness("biz_regression")
        val state = paperViewModel.uiState.first { it.businessId == "biz_regression" }
        assertEquals("biz_regression", state.businessId)
        assertTrue(state.products.isEmpty())

        collectorJob.cancel()
    }

    @Test
    fun appDatabase_upgradesLegacyV1DatabaseCleanlyWithFallback() {
        val dbName = "universal_pos_v1_upgrade_test.db"
        appContext.deleteDatabase(dbName)
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(appContext)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS legacy_temp (id TEXT PRIMARY KEY NOT NULL)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase.close()
        helper.close()

        val upgraded = Room.databaseBuilder(appContext, AppDatabase::class.java, dbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .fallbackToDestructiveMigrationFrom(1)
            .allowMainThreadQueries()
            .build()
        try {
            val rows = upgraded.serviceOrderDao().observeForBusiness("biz_1")
            assertNotNull(rows)
            assertTrue(upgraded.openHelper.writableDatabase.isOpen)
        } finally {
            upgraded.close()
            appContext.deleteDatabase(dbName)
        }
    }
}

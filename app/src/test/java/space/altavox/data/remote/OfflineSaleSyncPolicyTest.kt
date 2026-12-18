package space.altavox.data.remote

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import coil.request.Options
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import space.altavox.BuildConfig
import space.altavox.data.automation.AutomationConfigStore
import space.altavox.data.automation.N8nAutomationRepository
import space.altavox.data.local.APP_DATABASE_VERSION
import space.altavox.data.local.AppDatabase
import space.altavox.di.DatabaseModule
import space.altavox.domain.automation.N8nDeploymentMode
import space.altavox.domain.automation.N8nWebhookEnvironment
import space.altavox.domain.catalog.CatalogImageStoragePath
import space.altavox.domain.finance.PaymentGatewayRegistry
import space.altavox.domain.finance.PaymentProviderConfig
import space.altavox.domain.finance.PaymentProviderType
import space.altavox.domain.model.BusinessMember
import space.altavox.domain.model.PosRole
import space.altavox.ui.components.InlineCatalogImageFetcher
import space.altavox.ui.components.InlineCatalogImageModel
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OfflineSaleSyncPolicyTest {

    @Before
    fun setUp() {
        PaymentGatewayRegistry.resetCallbacksForTest()
    }

    @After
    fun tearDown() {
        PaymentGatewayRegistry.resetCallbacksForTest()
    }

    @Test
    fun policyRoutesCreditAuthStockAndUnverifiedPaymentsToReconciliation() {
        val reviewMessages = listOf(
            "Customer credit limit exceeded (50000 > 30000).",
            "Customer is not eligible for credit. Manager PIN override required.",
            "Customer credit account is SUSPENDED. Manager PIN override required.",
            "Permission denied: EDIT_POS_PRICE or Manager PIN override required.",
            "Discount exceeds your role limit (10%). Manager PIN override is required.",
            "Insufficient stock for Sugar 1Kg",
            "Awaiting payment verification from gateway"
        )
        reviewMessages.forEach { message ->
            assertTrue(
                "Expected reconciliation for: $message",
                OfflineSaleSyncPolicy.requiresReconciliation(message, hasUnverifiedExternalPayment = false)
            )
        }
        assertTrue(
            OfflineSaleSyncPolicy.requiresReconciliation(
                "Temporary timeout",
                hasUnverifiedExternalPayment = true
            )
        )
        assertFalse(
            OfflineSaleSyncPolicy.requiresReconciliation(
                "UNAVAILABLE: Unable to resolve host",
                hasUnverifiedExternalPayment = false
            )
        )
    }

    @Test
    fun receiptSequencerHandlesPaddedUnpaddedMixedPrefixesAndLocalFloor() {
        assertEquals("INV-", OfflineSaleReceiptSequencer.prefixLowerBound("INV"))
        assertEquals("INV.", OfflineSaleReceiptSequencer.prefixUpperBound("INV"))
        assertTrue("INV-000001" >= OfflineSaleReceiptSequencer.prefixLowerBound("INV"))
        assertTrue("INV-999999" < OfflineSaleReceiptSequencer.prefixUpperBound("INV"))
        assertFalse("INVOICE-000001" < OfflineSaleReceiptSequencer.prefixUpperBound("INV"))

        assertEquals(
            1L,
            OfflineSaleReceiptSequencer.computeNextSequence(emptyList(), "INV")
        )
        assertEquals(
            43L,
            OfflineSaleReceiptSequencer.computeNextSequence(
                listOf("INV-000009", "INV-42", "INV-000010", "OFF-999999", "RCP-500", "INV-abc", "INV--5"),
                prefix = "INV"
            )
        )
        assertEquals(
            101L,
            OfflineSaleReceiptSequencer.computeNextSequence(
                listOf("INV-000012"),
                prefix = "INV",
                localFloor = 100L
            )
        )
    }

    @Test
    fun automationConfigPersistsAcrossRepositoryRestartWithoutPlaintextSecrets() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val orgId = "org_persist_${System.nanoTime()}"
        val owner = BusinessMember(
            id = "m_owner",
            businessId = orgId,
            userId = "uid_owner",
            displayName = "Owner",
            role = PosRole.BUSINESS_OWNER.name
        )
        val apiKey = "super-secret-n8n-api-key-9988"
        val webhookSecret = "super-secret-n8n-webhook-7766"
        val mpesaSecret = "super-secret-mpesa-callback-5544"
        try {
            val first = N8nAutomationRepository(
                context = context,
                outboxEventDao = db.outboxEventDao(),
                processedPaymentCallbackDao = db.processedPaymentCallbackDao()
            )
            first.configureAndSaveConnection(
                actor = owner,
                orgId = orgId,
                mode = N8nDeploymentMode.N8N_CLOUD,
                baseUrl = "https://automation.example.com",
                allowInsecureLocalHttp = false,
                webhookEnvironment = N8nWebhookEnvironment.TEST,
                apiKey = apiKey,
                webhookSecret = webhookSecret,
                maxRetries = 7,
                retentionDays = 45
            ).getOrThrow()
            first.onboardCountry(owner, orgId, "br_main", "KE").getOrThrow()
            first.savePaymentProviderConfig(
                actor = owner,
                orgId = orgId,
                config = PaymentProviderConfig(
                    provider = PaymentProviderType.MPESA_DARAJA,
                    organizationId = orgId,
                    environment = "PRODUCTION",
                    endpointBaseUrl = "https://payments.example.com",
                    merchantShortCode = "174379",
                    isEnabled = true
                ),
                webhookSecret = mpesaSecret
            ).getOrThrow()

            val configFile = AutomationConfigStore(context).configFile(orgId)
            assertTrue("Expected persisted config file at ${configFile.path}", configFile.isFile)
            assertTrue(AutomationConfigStore.isConfigFileName(configFile.name))
            assertTrue(AutomationConfigStore.isConfigFileName("${configFile.name}.tmp"))
            val rawJson = configFile.readText(Charsets.UTF_8)
            assertFalse("API key must not appear in config JSON", rawJson.contains(apiKey))
            assertFalse("Webhook secret must not appear in config JSON", rawJson.contains(webhookSecret))
            assertFalse("Payment secret must not appear in config JSON", rawJson.contains(mpesaSecret))

            val restarted = N8nAutomationRepository(
                context = context,
                outboxEventDao = db.outboxEventDao(),
                processedPaymentCallbackDao = db.processedPaymentCallbackDao()
            )
            val restoredConn = restarted.getConnectionConfig(orgId)
            assertEquals("https://automation.example.com", restoredConn.baseUrl)
            assertEquals(N8nDeploymentMode.N8N_CLOUD, restoredConn.mode)
            assertEquals(N8nWebhookEnvironment.TEST, restoredConn.webhookEnvironment)
            assertEquals(7, restoredConn.maxRetries)
            assertEquals(45, restoredConn.executionRetentionDays)
            assertTrue(restoredConn.hasEncryptedApiKey)
            assertTrue(restoredConn.hasEncryptedWebhookSecret)

            assertEquals("KE", restarted.getCountryProfile(orgId).countryCode)
            val restoredMpesa = restarted.getPaymentConfigs(orgId)
                .first { it.provider == PaymentProviderType.MPESA_DARAJA }
            assertEquals("PRODUCTION", restoredMpesa.environment)
            assertEquals("https://payments.example.com", restoredMpesa.endpointBaseUrl)
            assertEquals("174379", restoredMpesa.merchantShortCode)
            assertTrue(restoredMpesa.isEnabled)
            assertTrue(restoredMpesa.hasEncryptedCredentials)
        } finally {
            db.close()
        }
    }

    @Test
    fun databaseModuleEagerlyBindsPersistentPaymentCallbackStore() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        DatabaseModule.provideAppDatabase(context)

        val uniqueTx = "TX-EAGER-${System.nanoTime()}"
        assertTrue(PaymentGatewayRegistry.acceptCallbackOnce(uniqueTx, organizationId = "org_1", provider = "MPESA"))

        // Simulate clearing in-memory registry state and re-providing AppDatabase without N8nAutomationRepository.
        PaymentGatewayRegistry.resetCallbacksForTest()
        DatabaseModule.provideAppDatabase(context)

        assertFalse(PaymentGatewayRegistry.acceptCallbackOnce(uniqueTx, organizationId = "org_1", provider = "MPESA"))
        assertTrue(PaymentGatewayRegistry.acceptCallbackOnce(uniqueTx, organizationId = "org_2", provider = "MPESA"))
    }

    @Test
    fun inlineCatalogImageFetcherRejectsOversizedDataUri() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val oversized = "data:image/jpeg;base64," + "A".repeat(CatalogImageStoragePath.MAX_DATA_URI_CHARS + 16)
        val fetcher = InlineCatalogImageFetcher(
            data = InlineCatalogImageModel(cacheKey = "oversized", dataUri = oversized),
            options = Options(context)
        )
        assertNull(fetcher.fetch())
    }

    @Test
    fun roomSchemaSnapshotIsExportedForCurrentVersion() {
        assertEquals(27, APP_DATABASE_VERSION)
        assertTrue("Expected versionCode >= 4", BuildConfig.VERSION_CODE >= 4)
        val semver = BuildConfig.VERSION_NAME.substringBefore('-').split('.').mapNotNull(String::toIntOrNull)
        assertTrue(
            "Expected versionName >= 1.2.1, got ${BuildConfig.VERSION_NAME}",
            semver.size >= 2 && (
                semver[0] > 1 ||
                    (semver[0] == 1 && (semver[1] > 2 || (semver[1] == 2 && (semver.getOrNull(2) ?: 0) >= 1)))
                )
        )
        val schemaRoot = listOf(File("schemas"), File("app/schemas")).firstOrNull { it.isDirectory }
        assertTrue("Expected Room schemas directory to be exported by KSP", schemaRoot != null)
        val schemaFile = File(
            schemaRoot!!,
            "space.altavox.data.local.AppDatabase/$APP_DATABASE_VERSION.json"
        )
        assertTrue(
            "Expected exported Room schema at ${schemaFile.path}",
            schemaFile.isFile && schemaFile.length() > 1_000L
        )
    }
}

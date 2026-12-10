package space.altavox.automation

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.testing.WorkManagerTestInitHelper
import space.altavox.data.automation.LocalEventBus
import space.altavox.data.automation.N8nAuthScheme
import space.altavox.data.automation.N8nClientException
import space.altavox.data.automation.N8nClientManager
import space.altavox.data.local.AppDatabase
import space.altavox.data.local.OfflineSyncStates
import space.altavox.data.security.PosPreferencesStore
import space.altavox.domain.automation.AutomationEventTypes
import space.altavox.domain.automation.N8nConnectionConfig
import space.altavox.domain.automation.N8nWebhookEnvironment
import space.altavox.domain.automation.PosDomainEvent
import space.altavox.domain.model.Branch
import space.altavox.domain.model.Business
import space.altavox.domain.model.Sale
import space.altavox.nativebridge.services.BackgroundSyncService
import space.altavox.ui.components.BusinessLogoUtils
import space.altavox.ui.export.ReceiptAndExportHelper
import space.altavox.ui.hardware.ThermalPrinterManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsEventBusAndReceiptRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var capturedRequests: MutableList<Request>
    private var nextCode: Int = 200
    private var nextBody: String = """{"data":[]}"""

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder().build()
        )
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        capturedRequests = mutableListOf()
        nextCode = 200
        nextBody = """{"data":[]}"""
    }

    @After
    fun teardown() {
        db.close()
    }

    private fun testOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(
            Interceptor { chain ->
                val req = chain.request()
                capturedRequests += req
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(nextCode)
                    .message("Mock")
                    .body(nextBody.toResponseBody("application/json".toMediaType()))
                    .build()
            }
        )
        .build()

    @Test
    fun `general preferences can switch between explicit and system theme`() = runTest {
        val store = PosPreferencesStore(context)
        store.setDarkTheme(true)
        assertEquals(true, store.preferencesFlow.first().darkTheme)

        store.setDarkTheme(false)
        assertEquals(false, store.preferencesFlow.first().darkTheme)

        store.useSystemTheme()
        assertEquals(null, store.preferencesFlow.first().darkTheme)
    }

    @Test
    fun `okhttp n8n client manager sends pat headers enforces tls and maps typed errors`() = runTest {
        val mgr = N8nClientManager(testOkHttpClient())
        val cfg = N8nConnectionConfig(
            organizationId = "org_ok",
            baseUrl = "https://n8n.altavox.example",
            allowInsecureLocalHttp = false,
            webhookEnvironment = N8nWebhookEnvironment.PRODUCTION
        )

        nextCode = 200
        nextBody = """{"data":[{"id":"wf_10","name":"UPOS Sale Alert","active":true,"nodes":[{"name":"Trigger"}],"versionId":"v3"}]}"""
        val verifyRes = mgr.verifyConnection(cfg, "pat_secret_123", N8nAuthScheme.DUAL_KEY_AND_PAT)
        assertTrue(verifyRes.isSuccess)
        val req = capturedRequests.last()
        assertEquals("Bearer pat_secret_123", req.header("Authorization"))
        assertEquals("pat_secret_123", req.header("X-N8N-API-KEY"))
        assertEquals("org_ok", req.header("X-UPOS-Organization-Id"))

        val listRes = mgr.listWorkflows(cfg, "pat_secret_123", N8nAuthScheme.PERSONAL_ACCESS_TOKEN_BEARER)
        assertTrue(listRes.isSuccess)
        assertEquals(1, listRes.getOrThrow().size)
        assertEquals("wf_10", listRes.getOrThrow().first().id)

        // Insecure http remote rejected cleanly
        val tlsFail = mgr.verifyConnection(cfg.copy(baseUrl = "http://remote.n8n.example"), "pat")
        assertTrue(tlsFail.exceptionOrNull() is N8nClientException.SecurityViolation)

        // 401 -> AuthenticationFailed
        nextCode = 401
        nextBody = """{"message":"Invalid token"}"""
        val authFail = mgr.listWorkflows(cfg, "bad_pat")
        assertTrue(authFail.exceptionOrNull() is N8nClientException.AuthenticationFailed)

        // 429 -> RateLimited
        nextCode = 429
        nextBody = """{"message":"Too many requests"}"""
        val rateFail = mgr.executeWorkflow(cfg, "pat", "wf_10")
        assertTrue(rateFail.exceptionOrNull() is N8nClientException.RateLimited)
    }

    @Test
    fun `local event bus persists to room outbox retries on outage and acks when connectivity restores`() = runTest {
        val mgr = N8nClientManager(testOkHttpClient())
        val bus = LocalEventBus(
            eventDao = db.eventDao(),
            backgroundSyncService = BackgroundSyncService(context),
            clientManager = mgr
        )
        val evt = PosDomainEvent(
            eventType = AutomationEventTypes.SALE_COMPLETED,
            organizationId = "org_bus",
            branchId = "br_1",
            correlationId = "corr_bus_1",
            idempotencyKey = "idem_bus_1",
            entityType = "SALE",
            entityId = "sale_bus_1",
            minimalPayload = mapOf("receiptNumber" to "RCP-BUS-1", "totalMinor" to "15000")
        )

        val published = bus.publish(evt, webhookSlug = "upos-sale-completed", triggerWorkManager = true)
        assertTrue(published.isSuccess)
        assertTrue(bus.publish(evt, webhookSlug = "upos-sale-completed", triggerWorkManager = false).isFailure)

        val stored = db.eventDao().findById(evt.eventId, "org_bus")
        assertNotNull(stored)
        assertEquals(OfflineSyncStates.QUEUED, stored?.status)

        val cfg = N8nConnectionConfig(
            organizationId = "org_bus",
            baseUrl = "https://n8n.altavox.example",
            allowInsecureLocalHttp = false,
            webhookEnvironment = N8nWebhookEnvironment.PRODUCTION,
            maxRetries = 2
        )

        // Attempt 1 fails -> FAILED_RETRYABLE
        nextCode = 503
        nextBody = "Unavailable"
        val r1 = bus.drainPendingToN8n("org_bus", cfg, "whsec_bus")
        assertEquals(1, r1.retriedCount)
        assertEquals(OfflineSyncStates.FAILED_RETRYABLE, db.eventDao().findById(evt.eventId, "org_bus")?.status)

        // Connectivity restored -> 200 ACKED
        nextCode = 200
        nextBody = """{"received":true}"""
        val r2 = bus.drainPendingToN8n("org_bus", cfg, "whsec_bus", nowEpochMs = System.currentTimeMillis() + 60_000L)
        assertEquals(1, r2.deliveredCount)
        assertEquals("ACKED", db.eventDao().findById(evt.eventId, "org_bus")?.status)
        assertTrue(db.eventDao().getRetryableAndQueued("org_bus").isEmpty())
    }

    @Test
    fun `local event bus recovers interrupted uploads before retrying`() = runTest {
        val bus = LocalEventBus(
            eventDao = db.eventDao(),
            backgroundSyncService = BackgroundSyncService(context),
            clientManager = N8nClientManager(testOkHttpClient())
        )
        val event = PosDomainEvent(
            eventType = AutomationEventTypes.SALE_COMPLETED,
            organizationId = "org_recovery",
            branchId = "br_1",
            correlationId = "corr_recovery_1",
            idempotencyKey = "idem_recovery_1",
            entityType = "SALE",
            entityId = "sale_recovery_1",
            minimalPayload = mapOf("receiptNumber" to "RCP-RECOVERY-1")
        )
        assertTrue(bus.publish(event, webhookSlug = "upos-sale-completed", triggerWorkManager = false).isSuccess)
        db.eventDao().markUploading(event.eventId, "org_recovery")
        assertEquals("UPLOADING", db.eventDao().findById(event.eventId, "org_recovery")?.status)

        val result = bus.drainPendingToN8n(
            orgId = "org_recovery",
            config = N8nConnectionConfig(
                organizationId = "org_recovery",
                baseUrl = "https://n8n.altavox.example",
                allowInsecureLocalHttp = false,
                webhookEnvironment = N8nWebhookEnvironment.PRODUCTION
            ),
            webhookSecret = "whsec_recovery",
            nowEpochMs = System.currentTimeMillis() + 60_000L
        )

        assertEquals(1, result.deliveredCount)
        assertEquals("ACKED", db.eventDao().findById(event.eventId, "org_recovery")?.status)
    }

    @Test
    fun `business logo scales compactly within firestore cap and receipt respects compact qr layout`() {
        val oversized = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888)
        val encoded = BusinessLogoUtils.encodeScaledBitmap(oversized)
        oversized.recycle()

        assertTrue(encoded.isNotBlank())
        assertTrue(BusinessLogoUtils.MAX_LOGO_BASE64_LENGTH >= 900_000)
        assertTrue(encoded.length <= BusinessLogoUtils.MAX_LOGO_BASE64_LENGTH)
        val decoded = BusinessLogoUtils.decodeImageBitmap(encoded)
        assertNotNull(decoded)
        assertTrue((decoded?.width ?: 999) <= BusinessLogoUtils.MAX_LOGO_DIMENSION_PX)
        assertTrue((decoded?.height ?: 999) <= BusinessLogoUtils.MAX_LOGO_DIMENSION_PX)

        assertEquals(56f, BusinessLogoUtils.resolveReceiptQrSizeDp("SMALL").value)
        assertEquals(68f, BusinessLogoUtils.resolveReceiptQrSizeDp("COMPACT").value)
        assertEquals(84f, BusinessLogoUtils.resolveReceiptQrSizeDp("STANDARD").value)

        val biz = Business(
            id = "biz_1",
            name = "Simba Mart",
            currency = "TZS",
            logoBase64 = encoded,
            receiptHeaderNote = "Quality Goods Every Day",
            receiptFooter = "Asante kwa kufika!",
            showLogoOnReceipt = true,
            showQrOnReceipt = true,
            receiptQrSize = "COMPACT"
        )
        val branch = Branch(id = "br_1", name = "Posta Branch")
        val sale = Sale(
            id = "sale_9",
            businessId = "biz_1",
            branchId = "br_1",
            receiptNumber = "RCP-909",
            idempotencyKey = "idem_909",
            cashierName = "Amina",
            totalMinor = 25000L,
            paidMinor = 25000L,
            paymentSummary = "Cash"
        )

        val html = ReceiptAndExportHelper.buildReceiptHtml(biz, branch, sale, isA4Invoice = false)
        assertTrue(html.contains("data:image/"))
        assertTrue(html.contains("width:42px;height:42px"))
        assertTrue(html.contains("object-fit:cover"))
        assertTrue(html.contains("border-radius:50%"))
        assertTrue(html.contains("Quality Goods Every Day"))
        assertTrue(html.contains("""class="qr-row""""))

        val htmlHiddenQr = ReceiptAndExportHelper.buildReceiptHtml(
            biz.copy(showLogoOnReceipt = false, showQrOnReceipt = false),
            branch,
            sale,
            isA4Invoice = false
        )
        assertFalse(htmlHiddenQr.contains("data:image/"))
        assertFalse(htmlHiddenQr.contains("""class="qr-row""""))

        val escBytesWithQr = ThermalPrinterManager.buildEscPosBytes(biz, branch, sale)
        val escBytesNoQr = ThermalPrinterManager.buildEscPosBytes(biz.copy(showQrOnReceipt = false), branch, sale)
        assertTrue(escBytesWithQr.size > escBytesNoQr.size)
    }

    @Test
    fun `text sharing keeps a general app chooser and adds a prefilled WhatsApp option`() {
        val chooser = ReceiptAndExportHelper.createMultiChannelTextShareIntent(
            phone = "+255 754 123 456",
            subject = "Invoice RCP-909",
            text = "Please pay TZS 25,000"
        )

        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        val shareIntent = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        assertEquals(Intent.ACTION_SEND, shareIntent?.action)
        assertEquals("text/plain", shareIntent?.type)
        assertEquals("Please pay TZS 25,000", shareIntent?.getStringExtra(Intent.EXTRA_TEXT))

        val initialIntents = chooser.getParcelableArrayExtra(Intent.EXTRA_INITIAL_INTENTS)
            .orEmpty()
            .filterIsInstance<Intent>()
        val whatsappIntent = initialIntents.single()
        assertEquals(Intent.ACTION_VIEW, whatsappIntent.action)
        assertEquals("255754123456", whatsappIntent.data?.pathSegments?.last())
        assertEquals("Please pay TZS 25,000", whatsappIntent.data?.getQueryParameter("text"))
    }

    @Test
    fun `text sharing without an international phone still allows any compatible app`() {
        val chooser = ReceiptAndExportHelper.createMultiChannelTextShareIntent(
            phone = "0754 123 456",
            subject = "Business update",
            text = "We are open today"
        )

        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        assertTrue(chooser.getParcelableArrayExtra(Intent.EXTRA_INITIAL_INTENTS).isNullOrEmpty())
    }

    @Test
    fun `local account wipe clears room tables preferences store and encrypted n8n vaults`() = runTest {
        val evt = PosDomainEvent(
            eventType = AutomationEventTypes.SALE_COMPLETED,
            organizationId = "org_wipe",
            correlationId = "corr_wipe",
            idempotencyKey = "idem_wipe",
            entityType = "SALE",
            entityId = "sale_wipe"
        )
        val bus = LocalEventBus(db.eventDao(), BackgroundSyncService(context), N8nClientManager(testOkHttpClient()))
        bus.publish(evt, "upos-sale-completed", triggerWorkManager = false).getOrThrow()
        assertNotNull(db.eventDao().findById(evt.eventId, "org_wipe"))

        val prefsStore = PosPreferencesStore(context)
        prefsStore.setPreferredPrinter("AA:BB:CC:DD:EE:FF", "Star TSP")
        val vaultFile = File(context.filesDir, "n8n_vault_org_wipe.enc").apply { writeText("v1|sealed") }

        db.clearAllTables()
        prefsStore.clearAll()
        vaultFile.delete()

        assertEquals(null, db.eventDao().findById(evt.eventId, "org_wipe"))
        assertEquals("", prefsStore.preferencesFlow.first().preferredPrinterAddress)
        assertFalse(vaultFile.exists())
    }
}

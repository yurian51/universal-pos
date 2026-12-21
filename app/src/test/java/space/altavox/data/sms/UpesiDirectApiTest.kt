package space.altavox.data.sms

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import space.altavox.data.local.AppDatabase
import space.altavox.data.security.PosPreferencesStore
import space.altavox.domain.sms.SmsCategory
import space.altavox.domain.sms.SmsDeliveryStatus
import space.altavox.ui.screens.SettingsSection
import space.altavox.ui.screens.searchSettingsSections

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpesiDirectApiTest {

    private data class RecordedRequest(
        val method: String,
        val path: String,
        val rawQuery: String,
        val authHeader: String,
        val body: String
    )

    private data class StubResponse(
        val status: Int,
        val body: String,
        val headers: Map<String, String> = emptyMap()
    )

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var prefsStore: PosPreferencesStore
    private lateinit var vault: UpesiSmsKeyVault
    private lateinit var server: HttpServer
    private lateinit var directBaseUrl: String
    private lateinit var gatewayClient: UpesiSmsGatewayClient
    private lateinit var repository: SmsRepository
    private val requests = CopyOnWriteArrayList<RecordedRequest>()
    private val responses = ConcurrentLinkedQueue<StubResponse>()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefsStore = PosPreferencesStore(context)
        vault = UpesiSmsKeyVault(context)
        requests.clear()
        responses.clear()

        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/") { exchange ->
                val bodyText = exchange.requestBody.use { it.readBytes().toString(Charsets.UTF_8) }
                requests.add(
                    RecordedRequest(
                        method = exchange.requestMethod,
                        path = exchange.requestURI.path,
                        rawQuery = exchange.requestURI.rawQuery.orEmpty(),
                        authHeader = exchange.requestHeaders.getFirst("Authorization").orEmpty(),
                        body = bodyText
                    )
                )
                val next = responses.poll()
                    ?: StubResponse(500, """{"success":false,"error":{"code":"no_stub","message":"Missing stub"}}""")
                val bytes = next.body.toByteArray(Charsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
                next.headers.forEach { (k, v) -> exchange.responseHeaders.add(k, v) }
                exchange.sendResponseHeaders(next.status, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            start()
        }
        directBaseUrl = "http://127.0.0.1:${server.address.port}"
        gatewayClient = UpesiSmsGatewayClient.createStandalone(
            okHttpClient = OkHttpClient(),
            firebaseAuth = null,
            allowInsecureLocalhost = true,
            directApiKeyProvider = { bizId -> vault.getApiKey(bizId) },
            forceDirectUpesiMode = true
        )
        repository = SmsRepository(
            smsDao = db.smsDao(),
            gatewayClient = gatewayClient,
            prefsStore = prefsStore,
            keyVault = vault
        )
    }

    @After
    fun tearDown() {
        runCatching { vault.deleteApiKey("biz-test") }
        runCatching { server.stop(0) }
        runCatching { db.close() }
    }

    @Test
    fun normalizesUpesiUrlsAndRejectsPlainHttpForUpesiHost() {
        assertEquals(
            "https://upesisms.com",
            UpesiSmsGatewayClient.normalizeUpesiBaseUrl("https://upesisms.com/v1")
        )
        assertEquals(
            "https://upesisms.com",
            UpesiSmsGatewayClient.normalizeUpesiBaseUrl("https://upesisms.com/v1/sms/send")
        )
        assertTrue(UpesiSmsGatewayClient.isDirectUpesiUrl("https://upesisms.com/v1"))
        assertFalse(UpesiSmsGatewayClient.isDirectUpesiUrl("https://my-gateway.a.run.app"))

        val prodClient = UpesiSmsGatewayClient.createStandalone(
            okHttpClient = OkHttpClient(),
            firebaseAuth = null,
            allowInsecureLocalhost = false
        )
        val insecureResult = prodClient.validateBackendUrl("http://upesisms.com/v1")
        assertTrue(insecureResult.isFailure)
        val validResult = prodClient.validateBackendUrl("https://upesisms.com/v1")
        assertTrue(validResult.isSuccess)
        assertEquals("https://upesisms.com", validResult.getOrNull())
    }

    @Test
    fun connectsViaMeRejects401AndStoresKeyEncryptedOnlyInVault() = runBlocking {
        val fakeSecret = "usms_test_placeholder_alpha_1234"
        // First attempt returns 401 -> key MUST NOT be persisted in vault
        responses.add(
            StubResponse(
                401,
                """{"success":false,"error":{"code":"invalid_token","message":"Invalid API key"}}"""
            )
        )
        val failed = repository.connectBusiness(
            businessId = "biz-test",
            backendBaseUrl = directBaseUrl,
            apiKeyInput = fakeSecret,
            usePlatformManagedKey = false,
            defaultSenderId = "ALTA"
        )
        assertTrue(failed is GatewayResult.Failure)
        assertNull(vault.getApiKey("biz-test"))

        // Second attempt succeeds via /v1/me -> key encrypted in vault, never stored raw in Room
        responses.add(
            StubResponse(
                200,
                """{"success":true,"data":{"account_id":"CN-9001","account":"Test Shop","credits":125,"sender_ids":[{"sender_id":"ALTA","status":"approved"}]}}"""
            )
        )
        val ok = repository.connectBusiness(
            businessId = "biz-test",
            backendBaseUrl = directBaseUrl,
            apiKeyInput = fakeSecret,
            usePlatformManagedKey = false,
            defaultSenderId = "ALTA"
        )
        assertTrue(ok is GatewayResult.Success)
        assertEquals(fakeSecret, vault.getApiKey("biz-test"))

        val storedCfg = db.smsDao().getConfig("biz-test")
        assertNotNull(storedCfg)
        assertTrue(storedCfg!!.connected)
        assertEquals("Test Shop", storedCfg.accountName)
        assertEquals(125.0, storedCfg.cachedBalanceCredits ?: -1.0, 0.01)
        assertFalse(storedCfg.maskedApiKey.contains("alpha_1234"))
        assertFalse(storedCfg.toString().contains(fakeSecret))

        val rawPrefs = context.getSharedPreferences("upesi_sms_vault_v1", Context.MODE_PRIVATE).all.toString()
        assertFalse(rawPrefs.contains(fakeSecret))
    }

    @Test
    fun sendsSingleBulkAndBatchStatusWithLiteralCommasAndStatusMapping() = runBlocking {
        seedConnectedBusiness()

        // Single send
        responses.add(
            StubResponse(
                200,
                """{"success":true,"messages":[{"message_id":"msg_001","status":"queued","parts":1,"credits":1}],"balance_after":99}"""
            )
        )
        val single = repository.enqueueAndAttemptSend(
            businessId = "biz-test",
            branchId = "br-1",
            rawPhone = "0754123456",
            message = "Habari, karibu!",
            category = SmsCategory.CUSTOM,
            businessSupportPhone = "0712345678",
            senderId = "ALTA"
        ).getOrThrow()
        assertEquals("msg_001", single.record.providerMessageId)
        assertEquals(SmsDeliveryStatus.QUEUED.code, single.record.status)
        assertEquals("Bearer usms_test_placeholder_live_9876", requests.last().authHeader)

        // Bulk send with partial per-item failure (sending_paused -> AWAITING_RETRY)
        responses.add(
            StubResponse(
                200,
                """{"success":true,"batch_id":"batch_77","results":[
                    {"success":true,"message_id":"msg_002","status":"ENROUTE","parts":1,"credits":1,"balance_after":98},
                    {"success":false,"error":{"code":"sending_paused","message":"Paused temporarily"}}
                ]}"""
            )
        )
        val bulk = repository.sendBulkCampaign(
            businessId = "biz-test",
            branchId = "br-1",
            senderId = "ALTA",
            templateBody = "Habari {customer_name}",
            targets = listOf(
                BulkSmsTarget(rawPhone = "0712000001", customerId = "c1", customerName = "Amina"),
                BulkSmsTarget(rawPhone = "0712000002", customerId = "c2", customerName = "Juma")
            ),
            queuedByUid = "u1",
            queuedByName = "Owner",
            businessName = "Test Shop",
            currency = "TZS",
            businessSupportPhone = "0712345678"
        ).getOrThrow()
        assertEquals(2, bulk.queuedCount)
        assertEquals(1, bulk.sentCount)
        val afterBulk = db.smsDao().observeRecords("biz-test").first()
        val recAmina = afterBulk.first { it.customerId == "c1" }
        val recJuma = afterBulk.first { it.customerId == "c2" }
        assertEquals(SmsDeliveryStatus.SENT.code, recAmina.status)
        assertEquals(SmsDeliveryStatus.AWAITING_RETRY.code, recJuma.status)
        assertTrue(recJuma.nextAttemptEpochMs > recJuma.createdEpochMs)

        // refreshBalance preserves sendingPaused when paused previously
        val cfgPaused = db.smsDao().getConfig("biz-test")!!.copy(
            sendingPaused = true,
            lastError = "UPESI Sending Paused (503)"
        )
        db.smsDao().upsertConfig(cfgPaused)
        responses.add(
            StubResponse(
                200,
                """{"success":true,"data":{"account_id":"CN-9001","account":"Test Shop","credits":98,"sender_ids":["ALTA"]}}"""
            )
        )
        val balRes = repository.refreshBalance("biz-test")
        assertTrue(balRes is GatewayResult.Success)
        val afterBal = db.smsDao().getConfig("biz-test")!!
        assertTrue(afterBal.sendingPaused)
        assertTrue(afterBal.lastError.contains("Paused"))

        // Batch status refresh preserves literal comma in query string & maps DELIVRD / REJECTD
        responses.add(
            StubResponse(
                200,
                """{"success":true,"messages":[
                    {"message_id":"msg_001","status":"DELIVRD"},
                    {"message_id":"msg_002","status":"REJECTD"}
                ]}"""
            )
        )
        val refreshed = repository.refreshPendingDeliveryStatuses("biz-test")
        assertEquals(2, refreshed)
        val statusReq = requests.last { it.path == "/v1/sms/status" }
        assertTrue(statusReq.rawQuery.contains(","))
        assertFalse(statusReq.rawQuery.contains("%2C"))

        val allRecords = db.smsDao().observeRecords("biz-test").first()
        assertEquals("DELIVERED", allRecords.first { it.providerMessageId == "msg_001" }.status)
        assertEquals("REJECTED", allRecords.first { it.providerMessageId == "msg_002" }.status)
    }

    @Test
    fun handlesOtpServerRequestIdDisconnectAndSettingsSearch() = runBlocking {
        seedConnectedBusiness()

        // OTP send + verify
        responses.add(StubResponse(200, """{"success":true,"data":{"otp_id":"otp_42","expires_in":300}}"""))
        val sentOtp = repository.sendOtp("biz-test", "0754111222", "Test Shop")
        assertTrue(sentOtp is GatewayResult.Success)
        assertEquals("otp_42", (sentOtp as GatewayResult.Success).data.first)

        responses.add(StubResponse(200, """{"success":true,"data":{"valid":true}}"""))
        val verified = repository.verifyOtp("biz-test", "otp_42", "123456")
        assertTrue(verified is GatewayResult.Success)
        assertTrue((verified as GatewayResult.Success).data)

        // 500 error includes X-Request-Id header
        responses.add(
            StubResponse(
                500,
                """{"success":false,"error":{"code":"server_error","message":"Internal error"}}""",
                headers = mapOf("X-Request-Id" to "req-xyz-789")
            )
        )
        val serverErr = gatewayClient.sendSingleSms(
            baseUrl = directBaseUrl,
            businessId = "biz-test",
            branchId = "br-1",
            actorName = "Owner",
            to = "255754111222",
            message = "Test",
            senderId = "ALTA",
            reference = "ref-500",
            category = "CUSTOM",
            messageType = "TRANSACTIONAL"
        )
        assertTrue(serverErr is GatewayResult.Failure)
        assertTrue((serverErr as GatewayResult.Failure).message.contains("req-xyz-789"))

        // Disconnect wipes vault without HTTP call in direct mode
        val countBeforeDisconnect = requests.size
        val disc = repository.disconnectBusiness("biz-test")
        assertTrue(disc is GatewayResult.Success)
        assertEquals(countBeforeDisconnect, requests.size)
        assertNull(vault.getApiKey("biz-test"))

        // Settings search matches SMS and UPESI to INTEGRATIONS
        assertTrue(searchSettingsSections("sms").contains(SettingsSection.INTEGRATIONS))
        assertTrue(searchSettingsSections("upesi").contains(SettingsSection.INTEGRATIONS))
    }

    private suspend fun seedConnectedBusiness() {
        val fakeKey = "usms_test_placeholder_live_9876"
        responses.add(
            StubResponse(
                200,
                """{"success":true,"data":{"account_id":"CN-9001","account":"Test Shop","credits":100,"sender_ids":["ALTA"]}}"""
            )
        )
        val res = repository.connectBusiness(
            businessId = "biz-test",
            backendBaseUrl = directBaseUrl,
            apiKeyInput = fakeKey,
            usePlatformManagedKey = false,
            defaultSenderId = "ALTA"
        )
        assertTrue(res is GatewayResult.Success)
    }
}

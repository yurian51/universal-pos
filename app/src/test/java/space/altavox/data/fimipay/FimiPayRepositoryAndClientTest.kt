package space.altavox.data.fimipay

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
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
import space.altavox.data.local.AppDatabase
import space.altavox.domain.finance.fimipay.FimiPayCapabilityMatrix
import space.altavox.domain.finance.fimipay.FimiPayChannel
import space.altavox.domain.finance.fimipay.FimiPayInitiationRequest
import space.altavox.domain.finance.fimipay.FimiPayPurpose
import space.altavox.domain.finance.fimipay.FimiPayTransactionStatus
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FimiPayRepositoryAndClientTest {

    private lateinit var db: AppDatabase
    private lateinit var server: HttpServer
    private lateinit var baseUrl: String
    private lateinit var repository: FimiPayRepository

    @Volatile
    private var nextInitiateStatus: String = "SUCCEEDED" // Intentionally deceptive initiation status to prove safety guard.
    @Volatile
    private var nextVerifyStatus: String = "SUCCEEDED"

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api/v1/payments/fimipay/payments") { exchange ->
            val body = """
                {"id":"fptx_srv_1","internalReference":"UPOS-FP-TEST","providerReference":"FP-PROV-1","status":"$nextInitiateStatus","rawProviderStatus":"pending","checkoutUrl":"","feeMinor":500,"failureReason":""}
            """.trimIndent().toByteArray(StandardCharsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(201, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.createContext("/api/v1/payments/fimipay/transactions/") { exchange ->
            val body = """
                {"id":"fptx_srv_1","internalReference":"UPOS-FP-TEST","providerReference":"FP-PROV-1","status":"$nextVerifyStatus","rawProviderStatus":"paid","checkoutUrl":"","feeMinor":500,"failureReason":""}
            """.trimIndent().toByteArray(StandardCharsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
        baseUrl = "http://127.0.0.1:${server.address.port}"

        val client = FimiPayBackendClient(
            okHttpClient = OkHttpClient(),
            tokenProvider = { "test-firebase-id-token" }
        )
        repository = FimiPayRepository(db.fimiPayDao(), client)
    }

    @After
    fun tearDown() {
        server.stop(0)
        db.close()
    }

    @Test
    fun offlineInitiationNeverMarksSucceededAndIsIdempotent() = runBlocking {
        val req = FimiPayInitiationRequest(
            businessId = "biz_1",
            branchId = "br_1",
            idempotencyKey = "idem_offline_1",
            purpose = FimiPayPurpose.SALE_PAYMENT,
            channel = FimiPayChannel.MPESA,
            amountMinor = 25_000L,
            customerPhone = "255754123456"
        )
        val first = repository.initiatePayment(req, "uid_1", "CASHIER")
        assertTrue(first.ok)
        assertEquals(FimiPayTransactionStatus.PENDING_INITIATION.name, first.data?.status)

        val replay = repository.initiatePayment(req, "uid_1", "CASHIER")
        assertTrue(replay.ok)
        assertEquals(first.data?.id, replay.data?.id)
    }

    @Test
    fun initiationHttpSuccessStaysPendingUntilAuthoritativeVerification() = runBlocking {
        repository.saveLocalAndSyncConfig(
            businessId = "biz_2",
            enabled = true,
            environment = "sandbox",
            backendBaseUrl = "", // keep local URL set below
            merchantDisplayName = "Altavox Shop",
            defaultCurrency = "TZS",
            capabilities = FimiPayCapabilityMatrix(mobileMoneyPushEnabled = true),
            actorUid = "owner_1",
            actorRole = "BUSINESS_OWNER"
        )
        // Persist mock backend localhost URL directly in Room for test harness.
        db.fimiPayDao().upsertConfig(db.fimiPayDao().getConfig("biz_2")!!.copy(backendBaseUrl = baseUrl))

        nextInitiateStatus = "SUCCEEDED"
        val initiated = repository.initiatePayment(
            FimiPayInitiationRequest(
                businessId = "biz_2",
                branchId = "br_1",
                idempotencyKey = "idem_http_1",
                purpose = FimiPayPurpose.DEBT_REPAYMENT,
                channel = FimiPayChannel.MPESA,
                amountMinor = 30_000L,
                customerName = "Asha",
                customerPhone = "255754123456"
            ),
            actorUid = "cashier_1",
            actorRole = "CASHIER"
        )
        // Even if upstream initiation responds SUCCEEDED, client enforces PROCESSING until verified.
        assertEquals(FimiPayTransactionStatus.PROCESSING.name, initiated.data?.status)

        nextVerifyStatus = "SUCCEEDED"
        val verified = repository.verifyTransactionStatus("biz_2", initiated.data!!.id, "mgr_1", "BRANCH_MANAGER")
        assertTrue(verified.ok)
        assertEquals(FimiPayTransactionStatus.SUCCEEDED.name, verified.data?.status)
        assertNotNull(verified.journalPayload)
        assertEquals(verified.journalPayload!!.totalDebitMinor, verified.journalPayload!!.totalCreditMinor)

        // Manual refund + settlement reconciliation + audit hash chain integrity
        val refund = repository.requestAndOptionalApproveManualRefund(
            businessId = "biz_2",
            txId = initiated.data!!.id,
            amountMinor = 10_000L,
            reason = "Partial return",
            evidenceReference = "MPESA-REV-991",
            approveNow = true,
            actorUid = "fin_1",
            actorRole = "FINANCE_MANAGER"
        )
        assertTrue(refund.ok)
        assertEquals(FimiPayTransactionStatus.PARTIALLY_REFUNDED.name, db.fimiPayDao().getTransaction(initiated.data!!.id)?.status)

        val settlement = repository.recordSettlement("biz_2", "SET-2026-01", 15_000L, 500L, "TZS", "CRDB ****4321", "fin_1", "FINANCE_MANAGER")
        assertTrue(settlement.ok)
        val summary = repository.computeReconciliationSummary("biz_2")
        // 30,000 collected - 500 fee - 10,000 refund - 15,000 settled = 4,500 clearing balance
        assertEquals(4_500L, summary.clearingBalanceMinor)

        // Webhook dedup check
        assertTrue(repository.recordWebhookEventDedup("biz_2", "evt_abc", "FP-PROV-1", "payment.paid", true, "PROCESSED", "hash1"))
        assertFalse(repository.recordWebhookEventDedup("biz_2", "evt_abc", "FP-PROV-1", "payment.paid", true, "PROCESSED", "hash1"))

        val auditCheck = repository.verifyAuditChain("biz_2")
        assertTrue(auditCheck.isValid)
        assertTrue(auditCheck.totalChecked >= 4)
    }
}

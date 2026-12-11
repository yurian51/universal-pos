package space.altavox.automation

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.workDataOf
import space.altavox.data.automation.N8nApiClient
import space.altavox.data.automation.N8nAutomationRepository
import space.altavox.data.automation.N8nHttpResponse
import space.altavox.data.automation.N8nHttpTransport
import space.altavox.data.local.AppDatabase
import space.altavox.domain.automation.AutomationEventTypes
import space.altavox.domain.automation.AutomationRateLimiter
import space.altavox.domain.automation.N8nApprovalRequest
import space.altavox.domain.automation.N8nDeploymentMode
import space.altavox.domain.automation.N8nWebhookEnvironment
import space.altavox.domain.automation.N8nWorkflowTemplateCatalog
import space.altavox.domain.automation.PosDomainEvent
import space.altavox.domain.model.BusinessMember
import space.altavox.domain.model.PosLocalization
import space.altavox.domain.model.PosRole
import space.altavox.nativebridge.services.PosSyncWorker
import space.altavox.ui.automation.AutomationSection
import space.altavox.ui.automation.AutomationViewModel
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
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

private class RecordingMockN8nTransport : N8nHttpTransport {
    data class CapturedRequest(
        val method: String,
        val url: String,
        val headers: Map<String, String>,
        val body: String?
    )

    val requests = mutableListOf<CapturedRequest>()
    var handler: (method: String, url: String, headers: Map<String, String>, body: String?) -> N8nHttpResponse =
        { _, _, _, _ -> N8nHttpResponse(200, """{"data":[]}""") }

    override suspend fun request(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: String?,
        timeoutMs: Int
    ): N8nHttpResponse {
        requests += CapturedRequest(method, url, headers, body)
        return handler(method, url, headers, body)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AutomationIntegrationRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var transport: RecordingMockN8nTransport
    private lateinit var repo: N8nAutomationRepository

    private val ownerOrgA = BusinessMember(
        id = "m_owner_a",
        businessId = "org_a",
        userId = "uid_owner_a",
        displayName = "Owner A",
        role = PosRole.BUSINESS_OWNER.name
    )

    private val cashierOrgA = BusinessMember(
        id = "m_cashier_a",
        businessId = "org_a",
        userId = "uid_cashier_a",
        displayName = "Cashier A",
        role = PosRole.CASHIER.name
    )

    private val ownerOrgB = BusinessMember(
        id = "m_owner_b",
        businessId = "org_b",
        userId = "uid_owner_b",
        displayName = "Owner B",
        role = PosRole.BUSINESS_OWNER.name
    )

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        transport = RecordingMockN8nTransport()
        repo = N8nAutomationRepository(
            context = context,
            outboxEventDao = db.outboxEventDao(),
            apiClient = N8nApiClient(transport),
            rateLimiter = AutomationRateLimiter(maxRequestsPerWindow = 500)
        )
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `all 23 catalog workflow templates export valid n8n json and import cleanly`() = runTest {
        val all = N8nWorkflowTemplateCatalog.allTemplates
        assertTrue(all.size >= 20)
        assertEquals(23, all.size)

        transport.handler = { method, url, _, body ->
            when {
                method == "POST" && url.endsWith("/api/v1/workflows") -> {
                    val obj = JSONObject(body!!)
                    obj.put("id", "wf_${obj.optJSONObject("meta")?.optString("uposTemplateCode") ?: "x"}")
                    obj.put("versionId", "v1")
                    N8nHttpResponse(201, obj.toString())
                }
                else -> N8nHttpResponse(200, """{"data":[]}""")
            }
        }

        repo.configureAndSaveConnection(
            actor = ownerOrgA,
            orgId = "org_a",
            mode = N8nDeploymentMode.SELF_HOSTED,
            baseUrl = "https://n8n.altavox.example",
            allowInsecureLocalHttp = false,
            webhookEnvironment = N8nWebhookEnvironment.PRODUCTION,
            apiKey = "n8n_api_test_key",
            webhookSecret = "whsec_test_123456"
        ).getOrThrow()

        all.forEach { spec ->
            val validated = N8nApiClient(transport).validateWorkflowJsonForImport(spec.workflowJson)
            assertTrue("Template ${spec.code} failed JSON validation", validated.isSuccess)
            val imported = repo.importWorkflowJson(ownerOrgA, "org_a", spec.workflowJson)
            assertTrue("Template ${spec.code} failed import", imported.isSuccess)
        }
        assertEquals(23, repo.getWorkflows("org_a").size)
        assertEquals(23, repo.getVersions("org_a").size)
    }

    @Test
    fun `deploying same template repeatedly or across tenants generates strictly unique workflow names`() = runTest {
        val postedBodies = mutableListOf<JSONObject>()
        var seq = 1
        transport.handler = { method, url, _, body ->
            when {
                method == "POST" && url.endsWith("/api/v1/workflows") -> {
                    val obj = JSONObject(body!!)
                    postedBodies.add(obj)
                    obj.put("id", "wf_${seq++}")
                    obj.put("versionId", "v1")
                    N8nHttpResponse(201, obj.toString())
                }
                else -> N8nHttpResponse(200, """{"data":[]}""")
            }
        }

        repo.configureAndSaveConnection(
            actor = ownerOrgA,
            orgId = "org_a",
            mode = N8nDeploymentMode.SELF_HOSTED,
            baseUrl = "https://n8n.altavox.example",
            allowInsecureLocalHttp = false,
            webhookEnvironment = N8nWebhookEnvironment.PRODUCTION,
            apiKey = "n8n_api_test_key",
            webhookSecret = "whsec_test_123456"
        ).getOrThrow()

        repo.configureAndSaveConnection(
            actor = ownerOrgB,
            orgId = "org_b",
            mode = N8nDeploymentMode.SELF_HOSTED,
            baseUrl = "https://n8n.altavox.example",
            allowInsecureLocalHttp = false,
            webhookEnvironment = N8nWebhookEnvironment.PRODUCTION,
            apiKey = "n8n_api_test_key_b",
            webhookSecret = "whsec_test_b"
        ).getOrThrow()

        val spec = N8nWorkflowTemplateCatalog.allTemplates.first()
        val firstA = repo.importWorkflowJson(ownerOrgA, "org_a", spec.workflowJson).getOrThrow()
        val secondA = repo.importWorkflowJson(ownerOrgA, "org_a", spec.workflowJson).getOrThrow()
        val firstB = repo.importWorkflowJson(ownerOrgB, "org_b", spec.workflowJson, customWorkflowName = "Custom Flow").getOrThrow()

        val names = setOf(firstA.name, secondA.name, firstB.name)
        assertEquals(3, names.size)
        assertTrue(firstA.name.contains("org_a"))
        assertTrue(firstB.name.startsWith("Custom Flow [org_b-"))
        assertEquals(3, postedBodies.size)
        assertEquals(names, postedBodies.map { it.getString("name") }.toSet())
    }

    @Test
    fun `offline queued sales use a dedicated non-completed workflow event`() {
        val template = N8nWorkflowTemplateCatalog.allTemplates.first {
            it.eventType == AutomationEventTypes.SALE_QUEUED_OFFLINE
        }

        assertTrue(template.workflowJson.contains("upos-sale-queued-offline"))
        assertTrue(template.workflowJson.contains("sale.queued_offline"))
        assertTrue(template.workflowJson.contains("reconciliationRequired"))
    }

    @Test
    fun `n8n connection test handles reachable auth success and failure responses`() = runTest {
        repo.configureAndSaveConnection(
            actor = ownerOrgA,
            orgId = "org_a",
            mode = N8nDeploymentMode.N8N_CLOUD,
            baseUrl = "https://altavox.app.n8n.cloud",
            allowInsecureLocalHttp = false,
            webhookEnvironment = N8nWebhookEnvironment.PRODUCTION,
            apiKey = "cloud_api_key",
            webhookSecret = "whsec_cloud_1"
        ).getOrThrow()

        // Failure case (401 Unauthorized)
        transport.handler = { _, _, _, _ -> N8nHttpResponse(401, """{"message":"Unauthorized"}""", "n8n HTTP 401: Unauthorized") }
        val failRes = repo.testConnectionAndSync(ownerOrgA, "org_a")
        assertTrue(failRes.isFailure)
        assertFalse(repo.getConnectionConfig("org_a").isConnected)

        // Success case with real workflow & execution data
        transport.handler = { _, url, _, _ ->
            when {
                url.contains("/api/v1/workflows") -> N8nHttpResponse(
                    200,
                    """{"data":[{"id":"wf_1","name":"UPOS-01 Sale Sync","active":true,"nodes":[{"name":"Sale Webhook","type":"n8n-nodes-base.webhook"}],"tags":[{"name":"sale.completed"}]}]}"""
                )
                url.contains("/api/v1/executions") -> N8nHttpResponse(
                    200,
                    """{"data":[{"id":"ex_1","workflowId":"wf_1","finished":true,"status":"success","mode":"webhook","startedAt":"2026-11-19T10:00:00Z","stoppedAt":"2026-11-19T10:00:01Z"}]}"""
                )
                else -> N8nHttpResponse(200, "{}")
            }
        }
        val okRes = repo.testConnectionAndSync(ownerOrgA, "org_a")
        assertTrue(okRes.isSuccess)
        assertTrue(repo.getConnectionConfig("org_a").isConnected)
        assertEquals(1, repo.getWorkflows("org_a").size)
        assertEquals(1, repo.getExecutions("org_a").size)
    }

    @Test
    fun `test vs production webhook routing and signed domain event envelope dispatch`() = runTest {
        transport.handler = { _, _, _, _ -> N8nHttpResponse(200, """{"accepted":true}""") }

        // Test webhook environment
        repo.configureAndSaveConnection(
            actor = ownerOrgA,
            orgId = "org_a",
            mode = N8nDeploymentMode.SELF_HOSTED,
            baseUrl = "http://localhost:5678",
            allowInsecureLocalHttp = true,
            webhookEnvironment = N8nWebhookEnvironment.TEST,
            apiKey = "local_key",
            webhookSecret = "local_wh_secret"
        ).getOrThrow()

        val evt = PosDomainEvent(
            eventType = AutomationEventTypes.SALE_COMPLETED,
            organizationId = "org_a",
            branchId = "br_main",
            correlationId = "corr_sale_100",
            idempotencyKey = "idem_sale_100",
            entityType = "SALE",
            entityId = "sale_100",
            minimalPayload = mapOf("receiptNumber" to "RCP-100", "apiKey" to "MUST_NOT_LEAK", "phone" to "+255712000111")
        )
        assertTrue(repo.enqueueDomainEvent(evt).isSuccess)
        // Duplicate correlationId rejected cleanly
        assertTrue(repo.enqueueDomainEvent(evt).isFailure)

        val deniedFlush = repo.flushOutbox(cashierOrgA, "org_a", isOffline = false)
        assertTrue(deniedFlush.isFailure)
        val crossTenantFlush = repo.flushOutbox(ownerOrgB, "org_a", isOffline = false)
        assertTrue(crossTenantFlush.isFailure)
        assertTrue(transport.requests.isEmpty())

        val testFlush = repo.flushOutbox(ownerOrgA, "org_a", isOffline = false).getOrThrow()
        assertEquals(1, testFlush.deliveredCount)
        val capturedTestReq = transport.requests.last()
        assertEquals("http://localhost:5678/webhook-test/upos-sale-completed", capturedTestReq.url)
        assertTrue(capturedTestReq.headers["X-UPOS-Signature-256"]?.startsWith("sha256=") == true)
        assertFalse(capturedTestReq.body.orEmpty().contains("MUST_NOT_LEAK"))
        assertTrue(capturedTestReq.body.orEmpty().contains("[REDACTED]"))

        // Switch to Production webhook environment
        repo.configureAndSaveConnection(
            actor = ownerOrgA,
            orgId = "org_a",
            mode = N8nDeploymentMode.SELF_HOSTED,
            baseUrl = "https://n8n.altavox.example",
            allowInsecureLocalHttp = false,
            webhookEnvironment = N8nWebhookEnvironment.PRODUCTION,
            apiKey = "prod_key",
            webhookSecret = "prod_wh_secret"
        ).getOrThrow()

        val evt2 = PosDomainEvent(
            eventType = AutomationEventTypes.INVOICE_GENERATED,
            organizationId = "org_a",
            branchId = "br_main",
            correlationId = "corr_inv_101",
            idempotencyKey = "idem_inv_101",
            entityType = "INVOICE",
            entityId = "inv_101"
        )
        assertTrue(repo.enqueueDomainEvent(evt2).isSuccess)
        val prodFlush = repo.flushOutbox(ownerOrgA, "org_a", isOffline = false).getOrThrow()
        assertEquals(1, prodFlush.deliveredCount)
        assertEquals("https://n8n.altavox.example/webhook/upos-invoice-generate", transport.requests.last().url)
    }

    @Test
    fun `offline queuing retries dead letter quarantine and manual replay preserve autonomy`() = runTest {
        repo.configureAndSaveConnection(
            actor = ownerOrgA,
            orgId = "org_a",
            mode = N8nDeploymentMode.SELF_HOSTED,
            baseUrl = "https://n8n.altavox.example",
            allowInsecureLocalHttp = false,
            webhookEnvironment = N8nWebhookEnvironment.PRODUCTION,
            apiKey = "k",
            webhookSecret = "sec",
            maxRetries = 2
        ).getOrThrow()

        val evt = PosDomainEvent(
            eventType = AutomationEventTypes.SALE_COMPLETED,
            organizationId = "org_a",
            correlationId = "corr_dlq_1",
            idempotencyKey = "idem_dlq_1",
            entityType = "SALE",
            entityId = "sale_dlq_1"
        )
        repo.enqueueDomainEvent(evt).getOrThrow()

        // Offline mode skips dispatch without dropping queued events
        val offlineFlush = repo.flushOutbox(ownerOrgA, "org_a", isOffline = true).getOrThrow()
        assertEquals(0, offlineFlush.deliveredCount)
        assertEquals(1, offlineFlush.skippedOfflineOrRateLimit)

        // Retry 1 fails -> FAILED_RETRYABLE
        transport.handler = { _, _, _, _ -> N8nHttpResponse(503, "", "Service Unavailable") }
        val r1 = repo.flushOutbox(ownerOrgA, "org_a", isOffline = false).getOrThrow()
        assertEquals(1, r1.retriedCount)
        assertEquals(0, r1.deadLetteredCount)

        // Retry 2 reaches maxRetries=2 -> DEAD_LETTER
        val r2 = repo.flushOutbox(ownerOrgA, "org_a", isOffline = false).getOrThrow()
        assertEquals(1, r2.deadLetteredCount)
        val dead = db.outboxEventDao().getDeadLetterEvents("org_a")
        assertEquals(1, dead.size)

        // Cross-tenant manual replay denied
        assertTrue(repo.replayDeadLetterEvent(ownerOrgB, "org_a", evt.eventId).isFailure)
        // Cashier manual replay denied
        assertTrue(repo.replayDeadLetterEvent(cashierOrgA, "org_a", evt.eventId).isFailure)

        // Owner replays & recovers once n8n comes back online
        assertTrue(repo.replayDeadLetterEvent(ownerOrgA, "org_a", evt.eventId).isSuccess)
        transport.handler = { _, _, _, _ -> N8nHttpResponse(200, """{"ok":true}""") }
        val recovered = repo.flushOutbox(ownerOrgA, "org_a", isOffline = false).getOrThrow()
        assertEquals(1, recovered.deliveredCount)
        assertEquals(0, db.outboxEventDao().getPendingEvents("org_a").size)
    }

    @Test
    fun `localization pipeline scan ai review block approve and pack publish reflect at runtime`() = runTest {
        val gap = repo.scanLocalizationGaps("org_a", "es")
        assertTrue(gap.missingKeys.isNotEmpty())
        assertTrue(repo.getTranslationTasks("org_a").isNotEmpty())

        // AI suggestion blocked from publishing until approved (default policy)
        val aiTask = repo.submitTranslationSuggestion(
            orgId = "org_a",
            targetLocale = "es",
            key = "nav.dashboard",
            proposedText = "Panel Principal",
            aiGenerated = true,
            actorUid = "n8n_ai"
        )
        val blockedPack = repo.publishLanguagePack(ownerOrgA, "org_a", "es", "Español")
        assertTrue(blockedPack.isFailure)

        // Cashier denied approving translation
        assertTrue(repo.reviewTranslationTask(cashierOrgA, "org_a", aiTask.id, approve = true).isFailure)

        // Human owner approves and publishes -> PosLocalization reflects updated string immediately
        assertTrue(repo.reviewTranslationTask(ownerOrgA, "org_a", aiTask.id, approve = true, note = "Verified").isSuccess)
        val published = repo.publishLanguagePack(ownerOrgA, "org_a", "es", "Español").getOrThrow()
        assertEquals(1, published.version)
        assertEquals("Panel Principal", PosLocalization.forLanguage("es").dashboard)
    }

    @Test
    fun `multi tenant isolation and rbac prevent unauthorized workflow and approval execution`() = runTest {
        repo.submitApprovalRequest(
            N8nApprovalRequest(
                id = "apr_1",
                organizationId = "org_a",
                branchId = "br_1",
                category = "REFUND",
                entityId = "sale_9",
                summary = "Refund 50000",
                requestedByUid = "uid_cashier_a",
                requestedByName = "Cashier A"
            )
        )
        assertTrue(repo.decideApproval(ownerOrgB, "org_a", "apr_1", approve = true).isFailure)
        assertTrue(repo.decideApproval(cashierOrgA, "org_a", "apr_1", approve = true).isFailure)
        assertTrue(repo.decideApproval(ownerOrgA, "org_a", "apr_1", approve = true, note = "Approved").isSuccess)
        assertTrue(repo.onboardCountry(cashierOrgA, "org_a", "br_1", "KE").isFailure)
        assertEquals("KES", repo.onboardCountry(ownerOrgA, "org_a", "br_1", "KE").getOrThrow().currencyCode)
    }

    @Test
    fun `high volume batch of 120 events flushes reliably and viewmodel reflects real analytics`() = runTest {
        transport.handler = { _, _, _, _ -> N8nHttpResponse(200, """{"ok":true}""") }
        repo.configureAndSaveConnection(
            actor = ownerOrgA,
            orgId = "org_a",
            mode = N8nDeploymentMode.SELF_HOSTED,
            baseUrl = "https://n8n.altavox.example",
            allowInsecureLocalHttp = false,
            webhookEnvironment = N8nWebhookEnvironment.PRODUCTION,
            apiKey = "batch_key",
            webhookSecret = "batch_sec"
        ).getOrThrow()

        for (i in 1..120) {
            repo.enqueueDomainEvent(
                PosDomainEvent(
                    eventType = AutomationEventTypes.SALE_COMPLETED,
                    organizationId = "org_a",
                    correlationId = "batch_corr_$i",
                    idempotencyKey = "batch_idem_$i",
                    entityType = "SALE",
                    entityId = "sale_$i"
                )
            ).getOrThrow()
        }

        val res = repo.flushOutbox(ownerOrgA, "org_a", isOffline = false).getOrThrow()
        assertEquals(120, res.deliveredCount)

        val vm = AutomationViewModel(repo)
        vm.bindTenant("org_a", "br_1", db.outboxEventDao().getPendingEvents("org_a"))
        vm.selectSection(AutomationSection.ANALYTICS)
        assertEquals(AutomationSection.ANALYTICS, vm.uiState.value.activeSection)
        // Real data only: no fake execution numbers fabricated when n8n hasn't reported executions
        assertEquals(0, vm.uiState.value.analytics.totalExecutions)
        assertNotNull(vm.uiState.value.templates)
        assertEquals(23, vm.uiState.value.templates.size)
    }

    @Test
    fun `workmanager pos sync worker validates missing business id and executes cleanly`() = runTest {
        val failingWorker = TestListenableWorkerBuilder<PosSyncWorker>(context)
            .setInputData(workDataOf())
            .build()
        val failRes = failingWorker.doWork()
        assertEquals(ListenableWorker.Result.failure().javaClass, failRes.javaClass)

        val okWorker = TestListenableWorkerBuilder<PosSyncWorker>(context)
            .setInputData(workDataOf(PosSyncWorker.KEY_BUSINESS_ID to "org_worker_test"))
            .build()
        val okRes = okWorker.doWork()
        assertTrue(okRes is ListenableWorker.Result.Success)
        val outData = (okRes as ListenableWorker.Result.Success).outputData
        assertEquals("org_worker_test", outData.getString(PosSyncWorker.KEY_BUSINESS_ID))
        assertEquals(0, outData.getInt(PosSyncWorker.KEY_PENDING_SALES_COUNT, -1))
        assertEquals(0, outData.getInt(PosSyncWorker.KEY_PENDING_OUTBOX_COUNT, -1))
        assertEquals(0, outData.getInt(PosSyncWorker.KEY_SYNCED_SALES_COUNT, -1))
        assertEquals(0, outData.getInt(PosSyncWorker.KEY_SYNCED_EXPENSES_COUNT, -1))
    }
}

package space.altavox.data.omnia

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import space.altavox.data.local.AppDatabase
import space.altavox.domain.model.BusinessMember
import space.altavox.domain.model.PosRole
import space.altavox.domain.omnia.OmniaActionContext
import space.altavox.domain.omnia.OmniaActionPolicyConfig
import space.altavox.domain.omnia.OmniaConfirmationPolicy
import space.altavox.domain.omnia.OmniaEntityType
import space.altavox.domain.omnia.OmniaIds
import space.altavox.domain.omnia.OmniaRecordRef
import space.altavox.domain.omnia.OmniaRiskLevel

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OmniaRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var repo: OmniaRepository

    private val requester = OmniaActionContext(
        businessId = "biz-1",
        branchId = "br-1",
        actorUid = "u-cashier",
        actorName = "Cashier A",
        actorRoleRaw = PosRole.CASHIER.name,
        member = BusinessMember(userId = "u-cashier", role = PosRole.CASHIER.name)
    )

    private val owner = OmniaActionContext(
        businessId = "biz-1",
        branchId = "br-1",
        actorUid = "u-owner",
        actorName = "Owner B",
        actorRoleRaw = PosRole.BUSINESS_OWNER.name,
        isOwner = true,
        member = BusinessMember(userId = "u-owner", role = PosRole.BUSINESS_OWNER.name)
    )

    private val sampleProduct = OmniaRecordRef(
        entityType = OmniaEntityType.PRODUCT,
        entityId = "p-1",
        title = "A4 Ream",
        referenceCode = "SKU-A4",
        status = "ACTIVE",
        amountMinor = 15_000L
    )

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = OmniaRepository(db.omniaDao(), context)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun beginExecutionIsIdempotentAndHashChainDetectsTampering() = runBlocking {
        val (first, createdFirst) = repo.beginExecution(
            context = owner,
            actionId = OmniaIds.PRODUCT_QUICK_EDIT,
            record = sampleProduct,
            riskLevel = OmniaRiskLevel.LOW,
            idempotencyKey = "idem-1",
            reason = "Price update " + "x".repeat(600),
            nowEpochMs = 1_000L
        )
        val (duplicate, createdDup) = repo.beginExecution(
            context = owner,
            actionId = OmniaIds.PRODUCT_QUICK_EDIT,
            record = sampleProduct,
            riskLevel = OmniaRiskLevel.LOW,
            idempotencyKey = "idem-1",
            reason = "Different",
            nowEpochMs = 2_000L
        )
        assertTrue(createdFirst)
        assertFalse(createdDup)
        assertEquals(first.id, duplicate.id)

        repo.beginExecution(
            context = owner,
            actionId = OmniaIds.PRODUCT_ARCHIVE,
            record = sampleProduct,
            riskLevel = OmniaRiskLevel.HIGH,
            idempotencyKey = "idem-2",
            reason = "Discontinued",
            nowEpochMs = 3_000L
        )

        val valid = repo.verifyExecutionChain("biz-1")
        assertTrue("Expected valid chain even with >500-char reason: ${valid.summary}", valid.isValid)
        assertEquals(2, valid.totalChecked)

        // Tamper directly with the stored reason via SQL.
        db.openHelper.writableDatabase.execSQL(
            "UPDATE omnia_action_executions SET reason = 'Tampered' WHERE id = '${first.id}'"
        )
        val tampered = repo.verifyExecutionChain("biz-1")
        assertFalse("Hash chain must detect SQL tampering", tampered.isValid)
    }

    @Test
    fun approvalLifecycleEnforcesMakerCheckerAndSingleResolution() = runBlocking {
        val (exec, _) = repo.beginExecution(
            context = requester,
            actionId = OmniaIds.SALE_VOID,
            record = OmniaRecordRef(OmniaEntityType.SALE, "s-1", "INV-1"),
            riskLevel = OmniaRiskLevel.CRITICAL,
            idempotencyKey = "idem-appr-1"
        )
        val req = repo.createApprovalRequest(
            context = requester,
            executionId = exec.id,
            actionId = OmniaIds.SALE_VOID,
            actionLabel = "Void Sale",
            record = OmniaRecordRef(OmniaEntityType.SALE, "s-1", "INV-1"),
            riskLevel = OmniaRiskLevel.CRITICAL,
            reason = "Duplicate charge"
        )

        // Self-approval blocked.
        val selfResult = repo.decideApproval(req.id, approve = true, reviewerContext = requester, comment = "ok")
        assertTrue(selfResult.isFailure)

        // Unrelated cashier cannot reject another user's request.
        val otherCashier = requester.copy(actorUid = "u-cashier-2")
        val otherReject = repo.decideApproval(req.id, approve = false, reviewerContext = otherCashier, comment = "no")
        assertTrue(otherReject.isFailure)

        // Cross-tenant reviewer blocked.
        val otherTenantOwner = owner.copy(businessId = "biz-other")
        val crossTenant = repo.decideApproval(req.id, approve = true, reviewerContext = otherTenantOwner, comment = "ok")
        assertTrue(crossTenant.isFailure)

        // Owner approves successfully.
        val approved = repo.decideApproval(req.id, approve = true, reviewerContext = owner, comment = "Verified")
        assertTrue(approved.isSuccess)
        assertEquals(OmniaRepository.APPROVAL_APPROVED, approved.getOrThrow().status)

        // Second decision rejected.
        val second = repo.decideApproval(req.id, approve = false, reviewerContext = owner, comment = "Changed mind")
        assertTrue(second.isFailure)
    }

    @Test
    fun annotationsPoliciesAndCsvExportWorkCorrectly() = runBlocking {
        repo.updateAnnotation("biz-1", sampleProduct) { cur ->
            cur.copy(isPinned = true, isFlagged = true, flagReason = "Check cost", tags = listOf("paper", "paper", "vip"))
        }
        val annMap = repo.observeAnnotationsMap("biz-1").first()
        val stored = annMap.getValue(sampleProduct.compositeKey)
        assertTrue(stored.isPinned)
        assertTrue(stored.isFlagged)
        assertEquals(listOf("paper", "vip"), stored.tags)

        repo.savePolicy(
            "biz-1",
            OmniaActionPolicyConfig(
                actionId = OmniaIds.PRODUCT_ARCHIVE,
                requireApproval = true,
                requireConfirmationOverride = OmniaConfirmationPolicy.DOUBLE_CONFIRM,
                maxBulkItems = 999
            ),
            actorUid = "u-owner"
        )
        val policies = repo.observePolicies("biz-1").first()
        val savedPolicy = policies.getValue(OmniaIds.PRODUCT_ARCHIVE)
        assertTrue(savedPolicy.requireApproval)
        assertEquals(OmniaConfirmationPolicy.DOUBLE_CONFIRM, savedPolicy.requireConfirmationOverride)
        assertEquals(OmniaActionPolicyConfig.ABSOLUTE_MAX_BULK_ITEMS, savedPolicy.maxBulkItems)

        repo.resetPolicies("biz-1")
        assertTrue(repo.observePolicies("biz-1").first().isEmpty())

        val malicious = sampleProduct.copy(title = "=HYPERLINK(\"http://evil\")", fields = mapOf("note" to "+cmd"))
        val csv = OmniaRepository.buildRecordsCsv(listOf(malicious))
        assertTrue(csv.contains("\"'=HYPERLINK(\"\"http://evil\"\")\""))
        assertTrue(csv.contains("\"'+cmd\""))
    }
}

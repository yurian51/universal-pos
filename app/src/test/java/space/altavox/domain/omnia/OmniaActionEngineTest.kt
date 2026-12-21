package space.altavox.domain.omnia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import space.altavox.domain.model.BusinessMember
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.PosRole
import space.altavox.domain.model.StockTransferStatus

class OmniaActionEngineTest {

    private fun ownerContext(
        uid: String = "owner-1",
        policies: Map<String, OmniaActionPolicyConfig> = emptyMap(),
        annotation: OmniaRecordAnnotation? = null,
        hasInternet: Boolean = true,
        duplicateHintCount: Int = 0
    ) = OmniaActionContext(
        businessId = "biz-1",
        branchId = "br-1",
        actorUid = uid,
        actorName = "Owner",
        actorRoleRaw = PosRole.BUSINESS_OWNER.name,
        isOwner = true,
        member = BusinessMember(userId = uid, role = PosRole.BUSINESS_OWNER.name),
        hasInternet = hasInternet,
        policyOverrides = policies,
        annotation = annotation,
        duplicateHintCount = duplicateHintCount
    )

    private fun memberContext(
        uid: String,
        role: PosRole,
        annotation: OmniaRecordAnnotation? = null,
        policies: Map<String, OmniaActionPolicyConfig> = emptyMap(),
        isPlatformAdmin: Boolean = false
    ) = OmniaActionContext(
        businessId = "biz-1",
        branchId = "br-1",
        actorUid = uid,
        actorName = role.name,
        actorRoleRaw = role.name,
        isOwner = false,
        isPlatformAdmin = isPlatformAdmin,
        member = BusinessMember(userId = uid, role = role.name),
        annotation = annotation,
        policyOverrides = policies
    )

    @Test
    fun registryRegistersDefaultModulesWithUniqueNonBlankIdsAndSupportsSearch() {
        val registry = OmniaActionRegistry()
        assertTrue("Expected default modules registered", registry.moduleIds().size >= 8)
        assertTrue("Expected default actions registered", registry.count() >= 30)

        val all = registry.allActions()
        val ids = all.map { it.actionId }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ids.all { it.isNotBlank() })
        assertTrue(all.all { it.entityTypes.isNotEmpty() })

        val productActions = registry.actionsFor(OmniaEntityType.PRODUCT)
        assertTrue(productActions.any { it.actionId == OmniaIds.PRODUCT_QUICK_EDIT })
        assertTrue(productActions.any { it.actionId == OmniaIds.PRODUCT_ARCHIVE })
        assertTrue(registry.search("csv", OmniaEntityType.PRODUCT).any { it.actionId == OmniaIds.EXPORT_CSV })

        val custom = OmniaActionRegistry.createEmpty()
        assertEquals(0, custom.count())
        var ran = 0
        custom.registerModule("custom.mod") {
            ran++
            register(
                OmniaActionDefinition(
                    actionId = "custom.ping",
                    moduleId = "custom.mod",
                    entityTypes = setOf(OmniaEntityType.PRODUCT),
                    category = OmniaActionCategory.SYSTEM_UTILITIES,
                    labelEn = "Ping",
                    labelSw = "Ping",
                    icon = OmniaActionIcon.SYNC
                )
            )
        }
        custom.registerModule("custom.mod") { ran++ }
        assertEquals("Duplicate module registration must be ignored", 1, ran)
        assertNotNull(custom.findById("custom.ping"))
    }

    @Test
    fun rbacEnforcesRolePermissionsAndLegacyPlatformSuperAdminFailsClosed() {
        val registry = OmniaActionRegistry()
        val archiveDef = requireNotNull(registry.findById(OmniaIds.PRODUCT_ARCHIVE))
        val voidDef = requireNotNull(registry.findById(OmniaIds.SALE_VOID))

        val product = OmniaRecordRef(OmniaEntityType.PRODUCT, "p1", "A4 Ream", isActive = true)
        val sale = OmniaRecordRef(OmniaEntityType.SALE, "s1", "INV-1", status = "COMPLETED", isFinalized = true)

        val cashier = memberContext("u-cashier", PosRole.CASHIER)
        val cashierArchive = requireNotNull(OmniaActionPolicyEvaluator.evaluate(archiveDef, product, cashier))
        assertFalse(cashierArchive.enabled)
        assertTrue(cashierArchive.disabledReason.isNotBlank())

        val cashierVoid = requireNotNull(OmniaActionPolicyEvaluator.evaluate(voidDef, sale, cashier))
        assertFalse(cashierVoid.enabled)

        val ownerArchive = requireNotNull(OmniaActionPolicyEvaluator.evaluate(archiveDef, product, ownerContext()))
        assertTrue(ownerArchive.enabled)

        @Suppress("DEPRECATION")
        val legacySuper = memberContext("u-legacy", PosRole.PLATFORM_SUPER_ADMIN, isPlatformAdmin = false)
        val legacyArchive = requireNotNull(OmniaActionPolicyEvaluator.evaluate(archiveDef, product, legacySuper))
        assertFalse("Legacy PLATFORM_SUPER_ADMIN without admin claim must fail closed", legacyArchive.enabled)
        assertFalse(OmniaActionPolicyEvaluator.hasPermission(legacySuper, PosPermission.MANAGE_SETTINGS))

        val realPlatformAdmin = memberContext("u-admin", PosRole.CASHIER, isPlatformAdmin = true)
        assertTrue(OmniaActionPolicyEvaluator.hasPermission(realPlatformAdmin, PosPermission.MANAGE_SETTINGS))
    }

    @Test
    fun finalizedFinancialRecordsRejectOrdinaryEditAndHardDeleteEvenForOwner() {
        val editDef = OmniaActionDefinition(
            actionId = "test.edit_fin",
            moduleId = "test",
            entityTypes = setOf(OmniaEntityType.SALE, OmniaEntityType.PAYMENT, OmniaEntityType.EXPENSE),
            category = OmniaActionCategory.EDIT_MODIFY,
            labelEn = "Edit",
            labelSw = "Hariri",
            icon = OmniaActionIcon.EDIT,
            isMutating = true,
            isOrdinaryEdit = true
        )
        val deleteDef = OmniaActionDefinition(
            actionId = "test.del_fin",
            moduleId = "test",
            entityTypes = setOf(OmniaEntityType.SALE, OmniaEntityType.PAYMENT, OmniaEntityType.EXPENSE),
            category = OmniaActionCategory.DELETE_LIFECYCLE,
            labelEn = "Delete",
            labelSw = "Futa",
            icon = OmniaActionIcon.DELETE,
            isMutating = true,
            isDestructive = true,
            isHardDelete = true
        )
        val owner = ownerContext()
        val finalizedRecords = listOf(
            OmniaRecordRef(OmniaEntityType.SALE, "s1", "INV-1", status = "COMPLETED", isFinalized = true),
            OmniaRecordRef(OmniaEntityType.PAYMENT, "pay1", "PAY-1", status = "CONFIRMED", isFinalized = true),
            OmniaRecordRef(OmniaEntityType.EXPENSE, "e1", "Rent", status = "RECORDED", isFinalized = true)
        )
        finalizedRecords.forEach { rec ->
            assertFalse(requireNotNull(OmniaActionPolicyEvaluator.evaluate(editDef, rec, owner)).enabled)
            assertFalse(requireNotNull(OmniaActionPolicyEvaluator.evaluate(deleteDef, rec, owner)).enabled)
        }

        val draftSale = OmniaRecordRef(OmniaEntityType.SALE, "s-draft", "DR-1", status = "DRAFT", isFinalized = false)
        assertTrue(requireNotNull(OmniaActionPolicyEvaluator.evaluate(editDef, draftSale, owner)).enabled)
    }

    @Test
    fun lockedRecordBlocksMutationsAndOnlyLockOwnerOrAdminCanUnlock() {
        val registry = OmniaActionRegistry()
        val quickEdit = requireNotNull(registry.findById(OmniaIds.PRODUCT_QUICK_EDIT))
        val unlock = requireNotNull(registry.findById(OmniaIds.UNLOCK_RECORD))
        val inspect = requireNotNull(registry.findById(OmniaIds.INSPECT_RECORD))
        val product = OmniaRecordRef(OmniaEntityType.PRODUCT, "p1", "Pen")
        val lock = OmniaRecordAnnotation(
            entityType = OmniaEntityType.PRODUCT,
            entityId = "p1",
            isLocked = true,
            lockedByUid = "u-inv-1",
            lockedByName = "Alice"
        )

        val ownerLocked = ownerContext(annotation = lock)
        assertFalse(requireNotNull(OmniaActionPolicyEvaluator.evaluate(quickEdit, product, ownerLocked)).enabled)
        assertTrue(requireNotNull(OmniaActionPolicyEvaluator.evaluate(inspect, product, ownerLocked)).enabled)
        assertTrue(requireNotNull(OmniaActionPolicyEvaluator.evaluate(unlock, product, ownerLocked)).enabled)

        val lockOwner = memberContext("u-inv-1", PosRole.INVENTORY_MANAGER, annotation = lock)
        assertTrue(requireNotNull(OmniaActionPolicyEvaluator.evaluate(unlock, product, lockOwner)).enabled)

        val otherCashier = memberContext("u-cash-2", PosRole.CASHIER, annotation = lock)
        assertFalse(requireNotNull(OmniaActionPolicyEvaluator.evaluate(unlock, product, otherCashier)).enabled)
    }

    @Test
    fun adminPolicyCannotWeakenSecurityInvariantsOrConfirmationAndTriggersApprovalThreshold() {
        val registry = OmniaActionRegistry()
        val inspect = requireNotNull(registry.findById(OmniaIds.INSPECT_RECORD))
        val history = requireNotNull(registry.findById(OmniaIds.VIEW_HISTORY))
        val unlock = requireNotNull(registry.findById(OmniaIds.UNLOCK_RECORD))
        val archive = requireNotNull(registry.findById(OmniaIds.PRODUCT_ARCHIVE))
        val duplicate = requireNotNull(registry.findById(OmniaIds.PRODUCT_DUPLICATE))
        val product = OmniaRecordRef(OmniaEntityType.PRODUCT, "p1", "Printer", amountMinor = 250_000L, isActive = true)
        val lock = OmniaRecordAnnotation(OmniaEntityType.PRODUCT, "p1", isLocked = true, lockedByUid = "owner-1")

        val policies = mapOf(
            OmniaIds.INSPECT_RECORD to OmniaActionPolicyConfig(OmniaIds.INSPECT_RECORD, enabled = false),
            OmniaIds.VIEW_HISTORY to OmniaActionPolicyConfig(OmniaIds.VIEW_HISTORY, enabled = false),
            OmniaIds.UNLOCK_RECORD to OmniaActionPolicyConfig(OmniaIds.UNLOCK_RECORD, enabled = false),
            OmniaIds.PRODUCT_DUPLICATE to OmniaActionPolicyConfig(OmniaIds.PRODUCT_DUPLICATE, enabled = false),
            OmniaIds.PRODUCT_ARCHIVE to OmniaActionPolicyConfig(
                actionId = OmniaIds.PRODUCT_ARCHIVE,
                requireConfirmationOverride = OmniaConfirmationPolicy.NONE,
                approvalThresholdMinor = 100_000L,
                maxBulkItems = 500
            )
        )
        val owner = ownerContext(policies = policies, annotation = null)
        assertNotNull("Protected inspect cannot be disabled", OmniaActionPolicyEvaluator.evaluate(inspect, product, owner))
        assertNotNull("Protected history cannot be disabled", OmniaActionPolicyEvaluator.evaluate(history, product, owner))
        assertNotNull(
            "Protected unlock cannot be disabled",
            OmniaActionPolicyEvaluator.evaluate(unlock, product, ownerContext(policies = policies, annotation = lock))
        )
        assertNull("Non-protected duplicate may be disabled", OmniaActionPolicyEvaluator.evaluate(duplicate, product, owner))

        val resolvedArchive = requireNotNull(OmniaActionPolicyEvaluator.evaluate(archive, product, owner))
        assertTrue(resolvedArchive.effectiveConfirmation.severity >= archive.confirmationPolicy.severity)
        assertTrue(resolvedArchive.requiresApproval)
        assertEquals(
            OmniaActionPolicyConfig.ABSOLUTE_MAX_BULK_ITEMS,
            OmniaActionPolicyEvaluator.effectiveBulkLimit(policies[OmniaIds.PRODUCT_ARCHIVE])
        )
        assertEquals(1, OmniaActionPolicyEvaluator.effectiveBulkLimit(OmniaActionPolicyConfig("x", maxBulkItems = 0)))

        // Policy cannot bypass RBAC for a cashier.
        val cashier = memberContext("u-cash", PosRole.CASHIER, policies = policies)
        assertFalse(requireNotNull(OmniaActionPolicyEvaluator.evaluate(archive, product, cashier)).enabled)

        // Maker-checker denies self-approval by default.
        assertFalse(OmniaActionPolicyEvaluator.canApproveRequest("owner-1", owner, allowSelfApproval = false))
        assertTrue(OmniaActionPolicyEvaluator.canApproveRequest("owner-1", owner, allowSelfApproval = true))
        assertTrue(OmniaActionPolicyEvaluator.canApproveRequest("cashier-1", owner, allowSelfApproval = false))
        assertFalse(OmniaActionPolicyEvaluator.canApproveRequest("cashier-1", cashier, allowSelfApproval = false))
    }

    @Test
    fun twelveStateLifecycleTransitionsMatchRules() {
        assertTrue(OmniaActionPolicyEvaluator.canTransition(OmniaActionState.CREATED, OmniaActionState.VALIDATING))
        assertTrue(OmniaActionPolicyEvaluator.canTransition(OmniaActionState.VALIDATING, OmniaActionState.AWAITING_APPROVAL))
        assertTrue(OmniaActionPolicyEvaluator.canTransition(OmniaActionState.AWAITING_APPROVAL, OmniaActionState.EXECUTING))
        assertTrue(OmniaActionPolicyEvaluator.canTransition(OmniaActionState.EXECUTING, OmniaActionState.COMPLETED))
        assertTrue(OmniaActionPolicyEvaluator.canTransition(OmniaActionState.EXECUTING, OmniaActionState.REQUIRES_RETRY))
        assertTrue(OmniaActionPolicyEvaluator.canTransition(OmniaActionState.COMPLETED, OmniaActionState.REVERSED))

        assertFalse(OmniaActionPolicyEvaluator.canTransition(OmniaActionState.CREATED, OmniaActionState.COMPLETED))
        assertFalse(OmniaActionPolicyEvaluator.canTransition(OmniaActionState.CANCELLED, OmniaActionState.EXECUTING))
        assertFalse(OmniaActionPolicyEvaluator.canTransition(OmniaActionState.REVERSED, OmniaActionState.READY))
    }

    @Test
    fun contextualAdvisorProducesDeterministicRecommendations() {
        val ctx = ownerContext()
        val outOfStock = OmniaRecordRef(
            OmniaEntityType.PRODUCT, "p1", "Ink",
            numericHints = mapOf("stockQty" to 0L, "minStockLevel" to 5L)
        )
        assertTrue(OmniaContextualAdvisor.recommend(outOfStock, ctx).any { it.actionId == OmniaIds.PRODUCT_ADJUST_STOCK })
        assertTrue(OmniaContextualAdvisor.recommend(outOfStock, ctx).any { it.actionId == OmniaIds.PRODUCT_TRANSFER_STOCK })

        val archived = OmniaRecordRef(OmniaEntityType.PRODUCT, "p2", "Old", isActive = false)
        assertEquals(OmniaIds.PRODUCT_RESTORE, OmniaContextualAdvisor.recommend(archived, ctx).first().actionId)

        val debtor = OmniaRecordRef(OmniaEntityType.DEBTOR, "c1", "Juma", amountMinor = 50_000L)
        val debtorRecs = OmniaContextualAdvisor.recommend(debtor, ownerContext(duplicateHintCount = 2))
        assertTrue(debtorRecs.any { it.actionId == OmniaIds.CUSTOMER_RECORD_PAYMENT })
        assertTrue(debtorRecs.any { it.actionId == OmniaIds.INSPECT_RECORD })

        val offlineSale = OmniaRecordRef(OmniaEntityType.OFFLINE_SALE, "off1", "OFF-1", status = "PENDING")
        assertEquals(OmniaIds.OFFLINE_RETRY_SYNC, OmniaContextualAdvisor.recommend(offlineSale, ctx).first().actionId)

        val openPo = OmniaRecordRef(OmniaEntityType.PURCHASE_ORDER, "po1", "PO-1", status = "APPROVED")
        assertEquals(OmniaIds.PO_RECEIVE_GOODS, OmniaContextualAdvisor.recommend(openPo, ctx).first().actionId)

        val inTransit = OmniaRecordRef(OmniaEntityType.STOCK_TRANSFER, "tr1", "TR-1", status = StockTransferStatus.IN_TRANSIT)
        assertEquals(OmniaIds.TRANSFER_RECEIVE, OmniaContextualAdvisor.recommend(inTransit, ctx).first().actionId)
    }

    @Test
    fun versionDiffEngineRoundTripsJsonComputesDiffsAndNeutralizesCsvFormulas() {
        val before = mapOf(
            "name" to "Paper \"A4\"\nLine2",
            "path" to "C:\\docs\\a",
            "removed" to "old"
        )
        val json = OmniaVersionDiffEngine.toFlatJsonObject(before)
        val parsed = OmniaVersionDiffEngine.parseFlatJsonObject(json)
        assertEquals(before, parsed)

        val after = mapOf(
            "name" to "Paper A4 Updated",
            "path" to "C:\\docs\\a",
            "added" to "new"
        )
        val diff = OmniaVersionDiffEngine.diffJson(1, json, 2, OmniaVersionDiffEngine.toFlatJsonObject(after))
        assertEquals(OmniaFieldDiffType.ADDED, diff.changes.first { it.field == "added" }.type)
        assertEquals(OmniaFieldDiffType.REMOVED, diff.changes.first { it.field == "removed" }.type)
        assertEquals(OmniaFieldDiffType.CHANGED, diff.changes.first { it.field == "name" }.type)
        assertFalse(diff.changes.any { it.field == "path" })

        assertEquals("\"'=CMD()\"", OmniaVersionDiffEngine.escapeCsvCell("=CMD()"))
        assertEquals("\"'+1\"", OmniaVersionDiffEngine.escapeCsvCell("+1"))
        assertEquals("\"'-2\"", OmniaVersionDiffEngine.escapeCsvCell("-2"))
        assertEquals("\"'@SUM(A1:A2)\"", OmniaVersionDiffEngine.escapeCsvCell("@SUM(A1:A2)"))
        assertEquals("\"Normal \"\"text\"\"\"", OmniaVersionDiffEngine.escapeCsvCell("Normal \"text\""))
    }
}

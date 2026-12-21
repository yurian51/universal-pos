package space.altavox.domain.omnia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import space.altavox.domain.model.PosPermission

class UniversalActionRegistryTest {

    private fun ownerContext(isSwahili: Boolean = false, locked: Boolean = false) = OmniaActionContext(
        businessId = "biz_1",
        branchId = "br_1",
        actorUid = "uid_owner",
        actorName = "Owner",
        isOwner = true,
        language = if (isSwahili) "sw" else "en",
        annotation = if (locked) {
            OmniaRecordAnnotation(OmniaEntityType.PRODUCT, "p1", isLocked = true, lockedByUid = "uid_owner")
        } else {
            null
        }
    )

    private fun sampleDef(
        id: String = "custom.sample",
        moduleId: String = "custom",
        entities: Set<OmniaEntityType> = setOf(OmniaEntityType.PRODUCT),
        category: OmniaActionCategory = OmniaActionCategory.EDIT_MODIFY,
        perms: Set<PosPermission> = setOf(PosPermission.MANAGE_INVENTORY)
    ) = OmniaActionDefinition(
        actionId = id,
        moduleId = moduleId,
        entityTypes = entities,
        category = category,
        labelEn = "Sample Action",
        labelSw = "Kitendo cha Mfano",
        icon = OmniaActionIcon.EDIT,
        requiredPermissions = perms
    )

    @Test
    fun defaultRegistryLoadsValidUniqueActionsAcrossAllModules() {
        val registry = UniversalActionRegistry()
        assertTrue("Expected default actions to be loaded", registry.count() >= 50)
        assertEquals(emptyList<String>(), registry.validateIntegrity())
        val ids = registry.allActions().map { it.actionId }
        assertEquals("Action IDs must be unique", ids.size, ids.toSet().size)
        assertTrue(registry.contains(UniversalActionId(OmniaIds.INSPECT_RECORD)))
        assertNotNull(registry.findById(UniversalActionId(OmniaIds.PRODUCT_QUICK_EDIT)))
        assertTrue(registry.moduleIds().containsAll(setOf("universal", "inventory", "sales", "crm", "supply", "admin")))
    }

    @Test
    fun duplicateRegistrationRejectedByDefaultAndAllowedWithReplace() {
        val registry = UniversalActionRegistry.createEmpty()
        assertEquals(0, registry.count())
        registry.register(sampleDef(id = "custom.one"))
        val thrown = runCatching { registry.register(sampleDef(id = "custom.one")) }.exceptionOrNull()
        assertTrue(thrown is IllegalArgumentException)

        registry.registerOrReplace(sampleDef(id = "custom.one", moduleId = "updated_mod"))
        assertEquals("updated_mod", registry.findById("custom.one")?.moduleId)
        assertEquals(1, registry.count())
    }

    @Test
    fun malformedIdAndEmptyTargetsAreRejected() {
        val registry = UniversalActionRegistry.createEmpty()
        assertTrue(runCatching { registry.register(sampleDef(id = "InvalidId")) }.isFailure)
        assertTrue(runCatching { registry.register(sampleDef(id = "single")) }.isFailure)
        assertTrue(runCatching { registry.register(sampleDef(entities = emptySet())) }.isFailure)
        assertTrue(runCatching { registry.register(sampleDef(moduleId = "  ")) }.isFailure)
    }

    @Test
    fun queriesByCategoryModuleEntityAndPermissionReturnExactMatches() {
        val registry = UniversalActionRegistry()
        val inventoryActions = registry.actionsByModule("inventory")
        assertTrue(inventoryActions.any { it.actionId == OmniaIds.PRODUCT_ADJUST_STOCK })
        assertTrue(inventoryActions.none { it.actionId == OmniaIds.SALE_VOID })

        val refundPermActions = registry.actionsRequiringPermission(PosPermission.PROCESS_REFUNDS)
        assertTrue(refundPermActions.any { it.actionId == OmniaIds.SALE_REFUND })

        val lifecycle = registry.actionsByCategory(OmniaActionCategory.DELETE_LIFECYCLE)
        assertTrue(lifecycle.any { it.actionId == OmniaIds.PRODUCT_ARCHIVE })
    }

    @Test
    fun declarativePreconditionsEvaluateCorrectly() {
        val ctx = ownerContext()
        val active = OmniaRecordRef(OmniaEntityType.PRODUCT, "p1", "Sugar", isActive = true)
        val inactive = active.copy(isActive = false)
        assertEquals(OmniaAvailability.Available, OmniaActionPrecondition.RequiresActive.evaluate(active, ctx))
        assertEquals(OmniaAvailability.Hidden, OmniaActionPrecondition.RequiresActive.evaluate(inactive, ctx))
        assertEquals(OmniaAvailability.Available, OmniaActionPrecondition.RequiresInactive.evaluate(inactive, ctx))

        assertEquals(OmniaAvailability.Available, OmniaActionPrecondition.RequiresUnlocked.evaluate(active, ctx))
        assertEquals(OmniaAvailability.Hidden, OmniaActionPrecondition.RequiresLocked.evaluate(active, ctx))
        val lockedCtx = ownerContext(locked = true)
        assertEquals(OmniaAvailability.Hidden, OmniaActionPrecondition.RequiresUnlocked.evaluate(active, lockedCtx))
        assertEquals(OmniaAvailability.Available, OmniaActionPrecondition.RequiresLocked.evaluate(active, lockedCtx))

        val sale = OmniaRecordRef(
            OmniaEntityType.SALE,
            "s1",
            "RCP-1",
            status = "pending",
            numericHints = mapOf("balanceDueMinor" to 5000L),
            fields = mapOf("approvedBy" to "")
        )
        assertEquals(OmniaAvailability.Available, OmniaActionPrecondition.StatusIn(setOf("PENDING")).evaluate(sale, ctx))
        assertEquals(OmniaAvailability.Hidden, OmniaActionPrecondition.StatusNotIn(setOf("PENDING")).evaluate(sale, ctx))
        assertEquals(OmniaAvailability.Available, OmniaActionPrecondition.NumericHintPositive("balanceDueMinor").evaluate(sale, ctx))
        assertEquals(OmniaAvailability.Available, OmniaActionPrecondition.FieldBlank("approvedBy").evaluate(sale, ctx))

        val withSecondary = OmniaRecordRef(OmniaEntityType.CUSTOMER, "c1", "Asha", secondaryPhone = "0712000000", amountMinor = 1000L)
        assertEquals(OmniaAvailability.Available, OmniaActionPrecondition.HasPhone(includeSecondary = true).evaluate(withSecondary, ctx))
        assertEquals(OmniaAvailability.Hidden, OmniaActionPrecondition.HasPhone(includeSecondary = false).evaluate(withSecondary, ctx))
        assertEquals(OmniaAvailability.Available, OmniaActionPrecondition.AmountPositive.evaluate(withSecondary, ctx))
        val zeroCheck = OmniaActionPrecondition.AmountZero("Pay first", "Lipa kwanza").evaluate(withSecondary, ownerContext(isSwahili = true))
        assertEquals(OmniaAvailability.Disabled("Lipa kwanza"), zeroCheck)

        val selfEmp = OmniaRecordRef(OmniaEntityType.EMPLOYEE, "e1", "Owner", ownerUid = "uid_owner")
        val selfCheck = OmniaActionPrecondition.NotSelf("No self", "Hapana").evaluate(selfEmp, ctx)
        assertEquals(OmniaAvailability.Disabled("No self"), selfCheck)
    }

    @Test
    fun resolveForHidesRestoreOnActiveProductAndDisablesSelfEmployeeRemoval() {
        val registry = UniversalActionRegistry()
        val activeProduct = OmniaRecordRef(OmniaEntityType.PRODUCT, "p1", "Flour", isActive = true)
        val resolved = registry.resolveFor(activeProduct, ownerContext())
        assertTrue(resolved.any { it.definition.actionId == OmniaIds.PRODUCT_ARCHIVE && it.enabled })
        assertNull(resolved.find { it.definition.actionId == OmniaIds.PRODUCT_RESTORE })

        val selfEmp = OmniaRecordRef(OmniaEntityType.EMPLOYEE, "e1", "Owner", ownerUid = "uid_owner")
        val empResolved = registry.resolveFor(selfEmp, ownerContext())
        val deleteSelf = empResolved.find { it.definition.actionId == OmniaIds.EMPLOYEE_DELETE }
        assertNotNull(deleteSelf)
        assertFalse(deleteSelf!!.enabled)
        assertTrue(deleteSelf.disabledReason.contains("own account", ignoreCase = true))
    }
}

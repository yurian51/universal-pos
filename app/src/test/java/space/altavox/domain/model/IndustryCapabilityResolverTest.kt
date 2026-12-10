package space.altavox.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IndustryCapabilityResolverTest {
    @Test
    fun emptyProfileFallsBackToRetailAndCommonCore() {
        val resolved = IndustryCapabilityResolver.resolve(emptySet())
        assertTrue(resolved.contains(IndustryCapability.CORE_POS))
        assertTrue(resolved.contains(IndustryCapability.INVENTORY))
        assertTrue(resolved.contains(IndustryCapability.BARCODE_CHECKOUT))
        assertFalse(resolved.contains(IndustryCapability.PAPER_REAM_TRACKING))
    }

    @Test
    fun everyIndustryProfileReceivesCommonCoreAndItsSpecialization() {
        IndustryProfile.entries.forEach { profile ->
            val resolved = IndustryCapabilityResolver.capabilitiesFor(profile)
            assertTrue("$profile must include core POS", resolved.contains(IndustryCapability.CORE_POS))
            assertTrue("$profile must include inventory", resolved.contains(IndustryCapability.INVENTORY))
            assertTrue("$profile must have specialized capability", resolved.size > 6)
        }
    }

    @Test
    fun multiProfileBusinessGetsUnionWithoutUnrelatedProfiles() {
        val resolved = IndustryCapabilityResolver.resolve(setOf(IndustryProfile.STATIONERY, IndustryProfile.PHARMACY))
        assertTrue(resolved.contains(IndustryCapability.PAPER_REAM_TRACKING))
        assertTrue(resolved.contains(IndustryCapability.PRESCRIPTION_WORKFLOW))
        assertTrue(resolved.contains(IndustryCapability.EXPIRY_FEFO))
        assertFalse(resolved.contains(IndustryCapability.TABLES_AND_KDS))
    }

    @Test
    fun resolverIsDeterministicAndDoesNotGrantRolePermissions() {
        val profiles = setOf(IndustryProfile.FASHION, IndustryProfile.ELECTRONICS)
        assertEquals(IndustryCapabilityResolver.resolve(profiles), IndustryCapabilityResolver.resolve(profiles))
        assertFalse(IndustryCapabilityResolver.resolve(profiles).contains(IndustryCapability.PRESCRIPTION_WORKFLOW))
    }

    @Test
    fun stationeryAndServicesGetsPaperAndProductionServicesCapabilities() {
        assertTrue(IndustryCapabilityResolver.supports(setOf(IndustryProfile.STATIONERY_AND_SERVICES), IndustryCapability.PAPER_REAM_TRACKING))
        assertTrue(IndustryCapabilityResolver.supports(setOf(IndustryProfile.STATIONERY_AND_SERVICES), IndustryCapability.PRINT_COPY_JOBS))
        assertTrue(IndustryCapabilityResolver.supports(setOf(IndustryProfile.STATIONERY_AND_SERVICES), IndustryCapability.BINDING_FINISHING))
    }
}

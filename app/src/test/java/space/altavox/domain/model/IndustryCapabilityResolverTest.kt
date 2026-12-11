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

    @Test
    fun stationeryCatalogIncludesExplicitTypingPrintingRatesAndCombinedPerPageTotal() {
        val services = BusinessServiceCatalog.forProfiles(
            setOf(IndustryProfile.STATIONERY, IndustryProfile.STATIONERY_AND_SERVICES)
        ).associateBy { it.name }

        val typing = services.getValue("Typing (per page)")
        val printing = services.getValue("Printing (per page)")
        val combined = services.getValue("Typing + Printing (per page)")

        assertEquals("Page", typing.unit)
        assertEquals(500L, typing.defaultSellingPriceTzs)
        assertEquals(500L, printing.defaultSellingPriceTzs)
        assertEquals(1_000L, combined.defaultSellingPriceTzs)
        assertTrue(combined.description.contains("TZS 500 typing + TZS 500 printing = TZS 1,000"))
    }

    @Test
    fun stationeryServicesCatalogCoversCoreCounterAndFinishingWorkflows() {
        val names = BusinessServiceCatalog.forProfiles(
            setOf(IndustryProfile.STATIONERY, IndustryProfile.STATIONERY_AND_SERVICES)
        ).map { it.name }.toSet()
        listOf(
            "Photocopying", "Typing (per page)", "Printing (per page)",
            "Typing + Printing (per page)", "Black & White Printing", "Colour Printing",
            "Document Scanning", "Document Binding", "Lamination",
            "Spiral / Comb Binding", "CV & Resume Preparation",
            "Letter & Application Writing", "Internet & Computer Use",
            "PDF Conversion & Compression", "Graphic Design & Layout",
            "Business Cards & Flyers", "Passport / Visa Photo",
            "NCR Serial Numbered Book Printing", "Academic Project & Research Makeover",
            "TRA / BRELA / NIDA / HESLB Portal Filing"
        ).forEach { assertTrue("Missing stationery preset: $it", it in names) }
    }

    @Test
    fun businessLevelCapabilityResolutionBridgesProfilesAndLegacyFlags() {
        val stationeryBiz = Business(
            id = "b_stat",
            name = "Kibo Stationery & Print",
            businessType = "Stationery & Print Services"
        )
        assertTrue(IndustryCapabilityResolver.supports(stationeryBiz, IndustryCapability.PAPER_REAM_TRACKING))
        assertTrue(IndustryCapabilityResolver.supports(stationeryBiz, IndustryCapability.PRINT_COPY_JOBS))
        assertFalse(IndustryCapabilityResolver.supports(stationeryBiz, IndustryCapability.TABLES_AND_KDS))

        val retailFallback = IndustryCapabilityResolver.resolveForBusiness(null)
        assertTrue(IndustryCapability.BARCODE_CHECKOUT in retailFallback)
        assertFalse(IndustryCapability.PRINT_COPY_JOBS in retailFallback)
    }
}

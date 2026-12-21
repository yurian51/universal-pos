package space.altavox.domain.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import space.altavox.domain.model.IndustryCapability
import space.altavox.domain.model.IndustryCapabilityResolver
import space.altavox.domain.model.IndustryProfile

class MasterFeatureSpecCatalogTest {

    @Test
    fun `all 22 domains are represented with unique IDs and non-blank core metadata`() {
        val entries = MasterFeatureSpecCatalog.entries
        assertTrue("Expected substantial catalog entries", entries.size >= 85)

        val ids = entries.map { it.id }
        assertEquals("Feature IDs must be unique", ids.size, ids.toSet().size)

        val coveredDomains = entries.map { it.domain }.toSet()
        assertEquals(
            "Every SpecDomain (DOM-01..DOM-22) must be represented",
            SpecDomain.entries.toSet(),
            coveredDomains
        )
        assertEquals(22, coveredDomains.size)

        entries.forEach { entry ->
            assertTrue("Blank id", entry.id.isNotBlank())
            assertTrue("Blank titleEn for ${entry.id}", entry.titleEn.isNotBlank())
            assertTrue("Blank titleSw for ${entry.id}", entry.titleSw.isNotBlank())
            assertTrue("Blank submodule for ${entry.id}", entry.submodule.isNotBlank())
            assertTrue("Blank permissionKey for ${entry.id}", entry.permissionKey.isNotBlank())
            assertTrue("Blank offlineSupport for ${entry.id}", entry.offlineSupport.isNotBlank())
            assertTrue("Blank securityNote for ${entry.id}", entry.securityNote.isNotBlank())
            if (entry.repoStatus == FeatureRepoStatus.PROVIDER_REQUIRED) {
                assertTrue(
                    "PROVIDER_REQUIRED entry ${entry.id} must specify externalDependency",
                    entry.externalDependency.isNotBlank() && entry.externalDependency != "None"
                )
            }
        }
    }

    @Test
    fun `summary counts match exact entry totals and status filters`() {
        val summary = MasterFeatureSpecCatalog.summarize()
        assertEquals(MasterFeatureSpecCatalog.entries.size, summary.total)
        assertEquals(
            summary.total,
            summary.implemented + summary.partial + summary.providerRequired + summary.planned
        )
        assertEquals(
            summary.total,
            summary.byClassification.values.sum()
        )
        assertEquals(
            summary.tanzaniaPriorityCount,
            MasterFeatureSpecCatalog.filter(tanzaniaPriorityOnly = true).size
        )
        assertEquals(
            summary.providerRequired,
            MasterFeatureSpecCatalog.filter(repoStatus = FeatureRepoStatus.PROVIDER_REQUIRED).size
        )
    }

    @Test
    fun `external Tanzania providers are honestly flagged as PROVIDER_REQUIRED or PLANNED`() {
        val tra = MasterFeatureSpecCatalog.entries.first { it.id == "PAY-003" }
        assertEquals(FeatureRepoStatus.PROVIDER_REQUIRED, tra.repoStatus)
        assertTrue(tra.isTanzaniaPriority)

        val smsReseller = MasterFeatureSpecCatalog.entries.first { it.id == "MSG-003" }
        assertEquals(FeatureRepoStatus.PLANNED, smsReseller.repoStatus)
        assertTrue(smsReseller.externalDependency.contains("TCRA"))
        assertTrue(smsReseller.externalDependency.contains("UpesiSMS"))

        val mobileMoney = MasterFeatureSpecCatalog.entries.first { it.id == "PAY-002" }
        assertEquals(FeatureRepoStatus.PROVIDER_REQUIRED, mobileMoney.repoStatus)
    }

    @Test
    fun `industry capability gating hides stationery features for pure restaurant profile`() {
        val restaurantCaps = IndustryCapabilityResolver.resolve(setOf(IndustryProfile.RESTAURANT))
        val paperEntry = MasterFeatureSpecCatalog.entries.first { it.id == "STN-001" }
        val kdsEntry = MasterFeatureSpecCatalog.entries.first { it.id == "RST-002" }
        assertEquals(IndustryCapability.PAPER_REAM_TRACKING, paperEntry.industryCapability)
        assertFalse(MasterFeatureSpecCatalog.isActiveForCapabilities(paperEntry, restaurantCaps))
        assertTrue(MasterFeatureSpecCatalog.isActiveForCapabilities(kdsEntry, restaurantCaps))
    }
}

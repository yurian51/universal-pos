package space.altavox.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BusinessServiceCatalogTest {
    @Test
    fun everyIndustryProfileHasRelevantServiceSuggestions() {
        assertEquals(IndustryProfile.entries.toSet(), BusinessServiceCatalog.supportedProfiles())

        IndustryProfile.entries.forEach { profile ->
            val suggestions = BusinessServiceCatalog.forProfiles(setOf(profile))
            assertTrue("$profile should have service suggestions", suggestions.size >= 4)
            assertTrue("$profile should have unique service names", suggestions.map { it.name }.distinct().size == suggestions.size)
            assertTrue("$profile should have complete service details", suggestions.all {
                it.name.isNotBlank() && it.category.isNotBlank() && it.unit.isNotBlank() && it.description.isNotBlank()
            })
        }
    }

    @Test
    fun combinedBusinessProfilesReceiveCombinedRelevantServices() {
        val combined = BusinessServiceCatalog.forProfiles(setOf(IndustryProfile.RESTAURANT, IndustryProfile.FASHION))
        assertTrue(combined.any { it.name == "Restaurant Catering" })
        assertTrue(combined.any { it.name == "Clothing Alterations" })
        assertTrue(combined.none { it.name == "Device Repair" })
    }

    @Test
    fun unknownProfilesProduceNoSuggestions() {
        assertTrue(BusinessServiceCatalog.forProfiles(emptySet()).isEmpty())
    }
}

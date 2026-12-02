package space.altavox.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BusinessCategoryCatalogTest {
    @Test
    fun categoriesAreUniqueAndFitBusinessField() {
        val choices = BusinessCategoryCatalog.choices
        assertEquals(choices.size, choices.map { it.value.lowercase() }.distinct().size)
        assertTrue(choices.all { it.value.isNotBlank() && it.value.length <= 80 && it.swahili.isNotBlank() })
    }

    @Test
    fun searchWorksInBothLanguagesAndAllowsNoMatches() {
        assertTrue(BusinessCategoryCatalog.search("  MOBILE MONEY ").any { it.value == "Mobile Money Agency" })
        assertTrue(BusinessCategoryCatalog.search("mifugo").any { it.value == "Livestock & Veterinary Services" })
        assertTrue(BusinessCategoryCatalog.search("no matching category").isEmpty())
        assertEquals(BusinessCategoryCatalog.choices, BusinessCategoryCatalog.search("  "))
    }
}

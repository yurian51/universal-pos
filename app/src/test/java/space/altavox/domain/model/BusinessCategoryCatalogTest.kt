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
    fun all68BusinessCategoriesHaveSpecificServiceUnits() {
        assertEquals(68, BusinessCategoryCatalog.choices.count { it.value != "Other" })
        BusinessCategoryCatalog.choices.filter { it.value != "Other" }.forEach { category ->
            val units = BusinessCategoryCatalog.supportedUnits(category.value)
            assertTrue("${category.value} must have service units", units.isNotEmpty())
            assertTrue("${category.value} units must be unique", units.distinct().size == units.size)
        }
    }

    @Test
    fun medicalAndStationeryCategoriesUseSeparateUnits() {
        val pharmacyUnits = BusinessCategoryCatalog.supportedUnits("Pharmacy & Medical")
        val stationeryUnits = BusinessCategoryCatalog.supportedUnits("Printing & Photocopying")
        assertTrue(pharmacyUnits.contains("Prescription") || pharmacyUnits.contains("Visit"))
        assertTrue(stationeryUnits.contains("Page") || stationeryUnits.contains("Copy") || stationeryUnits.contains("Print"))
    }

    @Test
    fun searchWorksInBothLanguagesAndAllowsNoMatches() {
        assertTrue(BusinessCategoryCatalog.search("  MOBILE MONEY ").any { it.value == "Mobile Money Agency" })
        assertTrue(BusinessCategoryCatalog.search("mifugo").any { it.value == "Livestock & Veterinary Services" })
        assertTrue(BusinessCategoryCatalog.search("no matching category").isEmpty())
        assertEquals(BusinessCategoryCatalog.choices, BusinessCategoryCatalog.search("  "))
    }
}

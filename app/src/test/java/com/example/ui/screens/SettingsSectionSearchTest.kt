package com.example.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSectionSearchTest {
    @Test
    fun blankQueryReturnsOnlyKnownSettingsDestinations() {
        assertEquals(
            listOf(0, 1, 2, 3, 4, 5, 6, 7),
            searchSettingsSections("").map { it.tabIndex }
        )
    }

    @Test
    fun taxSearchRoutesToBusinessSettings() {
        assertEquals(
            listOf(SettingsSection.BUSINESS),
            searchSettingsSections("tax")
        )
    }

    @Test
    fun swahiliBranchSearchRoutesToBranches() {
        assertEquals(
            listOf(SettingsSection.BRANCHES),
            searchSettingsSections("matawi")
        )
    }

    @Test
    fun printerSearchRoutesToSecurityAndDevices() {
        assertTrue(searchSettingsSections("printer").contains(SettingsSection.SECURITY_DEVICES))
    }

    @Test
    fun invoiceTemplateSearchRoutesToTemplateDesigner() {
        assertEquals(listOf(SettingsSection.INVOICE_TEMPLATES), searchSettingsSections("invoice template"))
    }

    @Test
    fun providerSearchRoutesToIntegrations() {
        assertEquals(listOf(SettingsSection.INTEGRATIONS), searchSettingsSections("provider"))
    }

    @Test
    fun unknownSearchDoesNotInventDestinations() {
        assertTrue(searchSettingsSections("quantum settings").isEmpty())
    }
}

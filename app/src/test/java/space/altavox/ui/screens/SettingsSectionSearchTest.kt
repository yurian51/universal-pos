package space.altavox.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSectionSearchTest {
    @Test
    fun blankQueryReturnsOnlyKnownSettingsDestinations() {
        assertEquals(
            listOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 13),
            searchSettingsSections("").map { it.tabIndex }
        )
    }

    @Test
    fun overviewSearchRoutesToCommandCenter() {
        assertEquals(listOf(SettingsSection.OVERVIEW), searchSettingsSections("muhtasari"))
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
    fun languageAndAppearanceSearchRouteToGeneralPreferences() {
        assertEquals(listOf(SettingsSection.GENERAL), searchSettingsSections("language"))
        assertEquals(listOf(SettingsSection.GENERAL), searchSettingsSections("theme"))
        assertEquals(listOf(SettingsSection.GENERAL), searchSettingsSections("muonekano"))
    }

    @Test
    fun unknownSearchDoesNotInventDestinations() {
        assertTrue(searchSettingsSections("quantum settings").isEmpty())
    }
    @Test
    fun swahiliBusinessProfileSearchRoutesToBusinessOs() {
        assertEquals(listOf(SettingsSection.BUSINESS), searchSettingsSections("kodi"))
        assertEquals(listOf(SettingsSection.BUSINESS), searchSettingsSections("nembo"))
    }

    @Test
    fun swahiliPeopleSearchRoutesToPeopleAndAccess() {
        assertEquals(listOf(SettingsSection.PEOPLE), searchSettingsSections("mtumiaji"))
        assertEquals(listOf(SettingsSection.PEOPLE), searchSettingsSections("ruhusa"))
    }

    @Test
    fun swahiliBackupAndPrinterSearchRoutesToSecurity() {
        assertEquals(listOf(SettingsSection.SECURITY_DEVICES), searchSettingsSections("nakala"))
        assertEquals(listOf(SettingsSection.SECURITY_DEVICES), searchSettingsSections("printa"))
    }

    @Test
    fun swahiliPaymentSearchRoutesToIntegrations() {
        assertEquals(listOf(SettingsSection.INTEGRATIONS), searchSettingsSections("malipo"))
    }

    @Test
    fun accountDeletionSearchRoutesToSecurity() {
        assertEquals(listOf(SettingsSection.SECURITY_DEVICES), searchSettingsSections("account deletion"))
    }

    @Test
    fun businessModuleSearchRoutesToBusinessOs() {
        assertEquals(listOf(SettingsSection.BUSINESS), searchSettingsSections("restaurant module"))
    }

}

    @Test
    fun subscriptionAndLicenseSearchRoutesToSubscriptionSettings() {
        assertEquals(listOf(SettingsSection.SUBSCRIPTION), searchSettingsSections("subscription"))
        assertEquals(listOf(SettingsSection.SUBSCRIPTION), searchSettingsSections("leseni"))
        assertEquals(listOf(SettingsSection.SUBSCRIPTION), searchSettingsSections("kifurushi"))
    }

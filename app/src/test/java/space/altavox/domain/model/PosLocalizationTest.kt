package space.altavox.domain.model

import space.altavox.domain.i18n.GlobalLocalizationEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PosLocalizationTest {
    @Test
    fun englishAndSwahiliCoreCatalogsCoverAllGovernedKeys() {
        assertTrue(PosLocalization.englishTranslationEntries.size >= 60)
        assertEquals(PosLocalization.englishTranslationEntries.keys, PosLocalization.swahiliTranslationEntries.keys)
        assertEquals(
            100.0,
            GlobalLocalizationEngine.detectGaps(
                organizationId = "test",
                targetLocale = "sw",
                currentEntries = GlobalLocalizationEngine.baselineSwahiliEntries
            ).completionPct,
            0.0
        )
    }

    @Test
    fun localePackOverridesCoreLabelsAndFallsBackForMissingKeys() {
        PosLocalization.registerApprovedPack("fr-CA", mapOf("nav.dashboard" to "Tableau de bord"))
        try {
            val strings = PosLocalization.forLanguage("fr-CA")
            assertEquals("Tableau de bord", strings.dashboard)
            assertEquals(PosLocalization.english.pos, strings.pos)
        } finally {
            PosLocalization.unregisterPack("fr-CA")
        }
    }

    @Test
    fun approvedPacksTakePrecedenceOverDeviceMachineTranslations() {
        PosLocalization.registerDeviceTranslationPack("fr", mapOf("nav.dashboard" to "Tableau automatique"))
        PosLocalization.registerApprovedPack("fr", mapOf("nav.dashboard" to "Tableau validé"))
        try {
            assertEquals("Tableau validé", PosLocalization.forLanguage("fr").dashboard)
        } finally {
            PosLocalization.unregisterPack("fr")
        }
    }

    @Test
    fun expenseEntryLabelsAreAvailableInSwahiliAndLocalePacks() {
        assertEquals("Rekodi Gharama za Biashara", PosLocalization.forLanguage("sw").expenseEntryTitle)
        assertEquals("Hifadhi Gharama", PosLocalization.forLanguage("sw").saveExpense)

        PosLocalization.registerApprovedPack(
            "fr-CA",
            mapOf("expense.entry_title" to "Enregistrer une dépense", "expense.save" to "Enregistrer la dépense")
        )
        try {
            val strings = PosLocalization.forLanguage("fr-CA")
            assertEquals("Enregistrer une dépense", strings.expenseEntryTitle)
            assertEquals("Enregistrer la dépense", strings.saveExpense)
            assertEquals(PosLocalization.english.expenseDate, strings.expenseDate)
        } finally {
            PosLocalization.unregisterPack("fr-CA")
        }
    }

    @Test
    fun localeTagsAreNormalizedToBcp47() {
        assertEquals("pt-br", PosLocalization.normalizeLocale("pt_BR"))
    }
}

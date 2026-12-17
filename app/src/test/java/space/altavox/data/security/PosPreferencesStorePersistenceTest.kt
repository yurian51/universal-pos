package space.altavox.data.security

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PosPreferencesStorePersistenceTest {

    private lateinit var context: Context

    @Before
    fun setup() = runTest {
        context = ApplicationProvider.getApplicationContext()
        PosPreferencesStore(context).clearAll()
    }

    @Test
    fun uiPreferences_persistAcrossStoreInstancesAndClearOnReset() = runTest {
        val writer = PosPreferencesStore(context)
        val initial = writer.preferencesFlow.first()
        assertFalse(initial.hideFinancialAmounts)
        assertFalse(initial.posCatalogListView)
        assertTrue(initial.recentMenuRoutes.isEmpty())

        writer.setHideFinancialAmounts(true)
        writer.setPosCatalogListView(true)
        listOf("INVENTORY", "FINANCE", "REPORTS", "MENU", "invalid route!", "FINANCE", "CRM_SUPPLY").forEach {
            writer.recordRecentMenuRoute(it)
        }

        // Read back through a fresh store instance backed by the same DataStore.
        val reader = PosPreferencesStore(context)
        val restored = reader.preferencesFlow.first()
        assertTrue(restored.hideFinancialAmounts)
        assertTrue(restored.posCatalogListView)
        assertEquals(listOf("CRM_SUPPLY", "FINANCE", "REPORTS", "INVENTORY"), restored.recentMenuRoutes)

        reader.clearAll()
        val afterClear = PosPreferencesStore(context).preferencesFlow.first()
        assertFalse(afterClear.hideFinancialAmounts)
        assertFalse(afterClear.posCatalogListView)
        assertTrue(afterClear.recentMenuRoutes.isEmpty())
    }
}

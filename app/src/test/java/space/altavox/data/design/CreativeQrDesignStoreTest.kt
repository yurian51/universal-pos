package space.altavox.data.design

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import space.altavox.domain.engines.CreativeQrDesign
import space.altavox.domain.engines.CreativeQrModuleStyle
import space.altavox.domain.engines.CreativeStudioMode
import space.altavox.domain.engines.UniversalCreativeStudioEngine

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CreativeQrDesignStoreTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        CreativeQrDesignStore.clearCacheForTests()
        context.getSharedPreferences("universal_creative_studio_biz-a", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("universal_creative_studio_biz-b", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @After
    fun tearDown() {
        CreativeQrDesignStore.clearCacheForTests()
    }

    @Test
    fun savePersistsToLegacyPrefsUpdatesObserverAndIsolatesTenants() {
        val flowA = CreativeQrDesignStore.observe(context, "biz-a")
        val flowB = CreativeQrDesignStore.observe(context, "biz-b")
        assertFalse(flowA.value.isCustomized)
        assertNull(CreativeQrDesignStore.activeDesignOrNull(context, "biz-a"))

        val aurora = requireNotNull(UniversalCreativeStudioEngine.designFor("aurora"))
        CreativeQrDesignStore.save(context, "biz-a", aurora, CreativeStudioMode.ADVANCED)

        assertTrue(flowA.value.isCustomized)
        assertEquals("aurora", flowA.value.design.templateId)
        assertEquals(CreativeStudioMode.ADVANCED, flowA.value.mode)
        assertEquals("aurora", CreativeQrDesignStore.activeDesignOrNull(context, "biz-a")?.templateId)

        // Tenant B remains untouched
        assertFalse(flowB.value.isCustomized)
        assertNull(CreativeQrDesignStore.activeDesignOrNull(context, "biz-b"))

        // Legacy SharedPreferences key compatibility
        val rawPrefs = context.getSharedPreferences("universal_creative_studio_biz-a", Context.MODE_PRIVATE)
        assertEquals("aurora", rawPrefs.getString("template_id", null))
        assertEquals("ADVANCED", rawPrefs.getString("mode", null))

        // Survives in-memory cache reset
        CreativeQrDesignStore.clearCacheForTests()
        val reloaded = CreativeQrDesignStore.loadFromDisk(context, "biz-a")
        assertTrue(reloaded.isCustomized)
        assertEquals("aurora", reloaded.design.templateId)
        assertEquals(CreativeQrModuleStyle.ROUNDED, reloaded.design.moduleStyle)

        // Reset reverts to default
        CreativeQrDesignStore.reset(context, "biz-a")
        assertFalse(CreativeQrDesignStore.current(context, "biz-a").isCustomized)
        assertNull(CreativeQrDesignStore.activeDesignOrNull(context, "biz-a"))
    }

    @Test
    fun saveRejectsLowContrastDesign() {
        val invalid = CreativeQrDesign(
            templateId = "classic_mono",
            foregroundStart = "#EEEEEE",
            foregroundEnd = "#FFFFFF",
            background = "#FFFFFF",
            moduleStyle = CreativeQrModuleStyle.SQUARE
        )
        assertThrows(IllegalArgumentException::class.java) {
            CreativeQrDesignStore.save(context, "biz-a", invalid, CreativeStudioMode.ADVANCED)
        }
        assertFalse(CreativeQrDesignStore.current(context, "biz-a").isCustomized)
    }

    @Test
    fun renderBitmapSupportsAllModuleStylesAndRejectsBlankPayload() {
        assertNull(CreativeQrDesignStore.renderBitmap("", null))
        CreativeQrModuleStyle.entries.forEach { style ->
            val design = CreativeQrDesign(
                templateId = "classic_mono",
                foregroundStart = "#0B3D2E",
                foregroundEnd = "#1D4ED8",
                background = "#FFFFFF",
                moduleStyle = style
            )
            val bmp = CreativeQrDesignStore.renderBitmap("UPOS|BUSINESS|biz-a", design, cellPx = 4)
            assertNotNull("Expected bitmap for style $style", bmp)
            assertEquals(bmp!!.width, bmp.height)
            assertTrue(bmp.width > 50)
        }
    }
}

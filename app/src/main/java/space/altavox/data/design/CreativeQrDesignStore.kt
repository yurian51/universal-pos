package space.altavox.data.design

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import space.altavox.domain.engines.CommerceIdentityEngine
import space.altavox.domain.engines.CreativeQrDesign
import space.altavox.domain.engines.CreativeQrModuleStyle
import space.altavox.domain.engines.CreativeStudioMode
import space.altavox.domain.engines.UniversalCreativeStudioEngine
import space.altavox.ui.theme.BrandThemeEngine

data class SavedCreativeQrState(
    val design: CreativeQrDesign,
    val mode: CreativeStudioMode = CreativeStudioMode.SIMPLE,
    val isCustomized: Boolean = false
)

/**
 * Reactive, tenant-scoped store for QR identity designs saved in Universal Creative Studio.
 *
 * Uses the exact legacy SharedPreferences file name (`universal_creative_studio_<tenantId>`)
 * and keys so previously saved QR designs remain intact and propagate immediately across the app.
 */
object CreativeQrDesignStore {

    private const val PREFS_PREFIX = "universal_creative_studio_"
    private const val DEFAULT_TEMPLATE_ID = "classic_mono"
    private const val KEY_TEMPLATE_ID = "template_id"
    private const val KEY_MODE = "mode"
    private const val KEY_FG_START = "foreground_start"
    private const val KEY_FG_END = "foreground_end"
    private const val KEY_BG = "background"
    private const val KEY_MODULE_STYLE = "module_style"

    private val flows = ConcurrentHashMap<String, MutableStateFlow<SavedCreativeQrState>>()

    private fun normalizedTenant(tenantId: String): String = tenantId.trim().ifBlank { "unassigned" }

    private fun prefsFor(context: Context, tenantId: String) =
        context.applicationContext.getSharedPreferences(
            "$PREFS_PREFIX${normalizedTenant(tenantId)}",
            Context.MODE_PRIVATE
        )

    fun defaultDesign(): CreativeQrDesign =
        UniversalCreativeStudioEngine.designFor(DEFAULT_TEMPLATE_ID)
            ?: CreativeQrDesign(
                templateId = DEFAULT_TEMPLATE_ID,
                foregroundStart = "#111827",
                foregroundEnd = "#111827",
                background = "#FFFFFF",
                moduleStyle = CreativeQrModuleStyle.SQUARE
            )

    fun loadFromDisk(context: Context, tenantId: String): SavedCreativeQrState {
        val prefs = prefsFor(context, tenantId)
        val hasSaved = prefs.contains(KEY_TEMPLATE_ID) || prefs.contains(KEY_FG_START)
        val templateId = prefs.getString(KEY_TEMPLATE_ID, DEFAULT_TEMPLATE_ID) ?: DEFAULT_TEMPLATE_ID
        val base = UniversalCreativeStudioEngine.designFor(templateId) ?: defaultDesign()
        val mode = runCatching {
            CreativeStudioMode.valueOf(prefs.getString(KEY_MODE, CreativeStudioMode.SIMPLE.name) ?: CreativeStudioMode.SIMPLE.name)
        }.getOrDefault(CreativeStudioMode.SIMPLE)
        val fgStart = prefs.getString(KEY_FG_START, base.foregroundStart) ?: base.foregroundStart
        val fgEnd = prefs.getString(KEY_FG_END, base.foregroundEnd) ?: base.foregroundEnd
        val bg = prefs.getString(KEY_BG, base.background) ?: base.background
        val moduleStyle = runCatching {
            CreativeQrModuleStyle.valueOf(prefs.getString(KEY_MODULE_STYLE, base.moduleStyle.name) ?: base.moduleStyle.name)
        }.getOrDefault(base.moduleStyle)
        val candidate = CreativeQrDesign(
            templateId = base.templateId,
            foregroundStart = fgStart,
            foregroundEnd = fgEnd,
            background = bg,
            moduleStyle = moduleStyle
        )
        val safeDesign = if (UniversalCreativeStudioEngine.validate(candidate).isEmpty()) candidate else defaultDesign()
        return SavedCreativeQrState(
            design = safeDesign,
            mode = mode,
            isCustomized = hasSaved && UniversalCreativeStudioEngine.validate(candidate).isEmpty()
        )
    }

    fun observe(context: Context, tenantId: String): StateFlow<SavedCreativeQrState> {
        val key = normalizedTenant(tenantId)
        return flows.computeIfAbsent(key) {
            MutableStateFlow(loadFromDisk(context, key))
        }.asStateFlow()
    }

    fun current(context: Context, tenantId: String): SavedCreativeQrState =
        observe(context, tenantId).value

    /**
     * Returns the saved custom design for [tenantId], or `null` if the business has not customized it yet.
     */
    fun activeDesignOrNull(context: Context, tenantId: String): CreativeQrDesign? {
        if (tenantId.isBlank()) return null
        val state = current(context, tenantId)
        return if (state.isCustomized) state.design else null
    }

    fun save(
        context: Context,
        tenantId: String,
        design: CreativeQrDesign,
        mode: CreativeStudioMode
    ) {
        val errors = UniversalCreativeStudioEngine.validate(design)
        require(errors.isEmpty()) { errors.joinToString("; ") }
        val key = normalizedTenant(tenantId)
        val normalizedDesign = design.copy(
            foregroundStart = BrandThemeEngine.normalizeHex(design.foregroundStart, "#111827"),
            foregroundEnd = BrandThemeEngine.normalizeHex(design.foregroundEnd, "#111827"),
            background = BrandThemeEngine.normalizeHex(design.background, "#FFFFFF")
        )
        prefsFor(context, key).edit()
            .putString(KEY_TEMPLATE_ID, normalizedDesign.templateId)
            .putString(KEY_MODE, mode.name)
            .putString(KEY_FG_START, normalizedDesign.foregroundStart)
            .putString(KEY_FG_END, normalizedDesign.foregroundEnd)
            .putString(KEY_BG, normalizedDesign.background)
            .putString(KEY_MODULE_STYLE, normalizedDesign.moduleStyle.name)
            .apply()
        val updated = SavedCreativeQrState(
            design = normalizedDesign,
            mode = mode,
            isCustomized = true
        )
        flows.computeIfAbsent(key) { MutableStateFlow(updated) }.value = updated
    }

    fun reset(context: Context, tenantId: String) {
        val key = normalizedTenant(tenantId)
        prefsFor(context, key).edit().clear().apply()
        val fallback = SavedCreativeQrState(
            design = defaultDesign(),
            mode = CreativeStudioMode.SIMPLE,
            isCustomized = false
        )
        flows.computeIfAbsent(key) { MutableStateFlow(fallback) }.value = fallback
    }

    fun isFinderModule(row: Int, col: Int, size: Int): Boolean =
        (row < 8 && col < 8) || (row < 8 && col >= size - 8) || (row >= size - 8 && col < 8)

    fun drawQrMatrix(
        canvas: Canvas,
        matrix: Array<BooleanArray>,
        design: CreativeQrDesign?,
        left: Float,
        top: Float,
        boxSize: Float,
        pad: Float
    ) {
        val n = matrix.size
        if (n <= 0) return
        val bgArgb = BrandThemeEngine.parseHexToArgb(design?.background, "#FFFFFF")
        val startArgb = BrandThemeEngine.parseHexToArgb(design?.foregroundStart, "#111827")
        val endArgb = BrandThemeEngine.parseHexToArgb(design?.foregroundEnd, "#111827")
        val style = design?.moduleStyle ?: CreativeQrModuleStyle.SQUARE

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgArgb }
        canvas.drawRect(left, top, left + boxSize, top + boxSize, bgPaint)

        val cell = (boxSize - pad * 2f) / n.toFloat()
        val fgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val denom = (n * 2f).coerceAtLeast(1f)
        for (r in 0 until n) {
            val row = matrix[r]
            for (c in row.indices) {
                if (!row[c]) continue
                val t = (r + c) / denom
                val finder = isFinderModule(r, c, n)
                fgPaint.color = if (finder || startArgb == endArgb) startArgb else BrandThemeEngine.mixRgb(startArgb, endArgb, t)
                val x0 = left + pad + c * cell
                val y0 = top + pad + r * cell
                when {
                    finder || style == CreativeQrModuleStyle.SQUARE ->
                        canvas.drawRect(x0, y0, x0 + cell + 0.35f, y0 + cell + 0.35f, fgPaint)
                    style == CreativeQrModuleStyle.ROUNDED ->
                        canvas.drawRoundRect(x0, y0, x0 + cell, y0 + cell, cell * 0.28f, cell * 0.28f, fgPaint)
                    else ->
                        canvas.drawCircle(x0 + cell / 2f, y0 + cell / 2f, cell * 0.38f, fgPaint)
                }
            }
        }
    }

    fun renderBitmap(
        payload: String,
        design: CreativeQrDesign?,
        cellPx: Int = 10
    ): Bitmap? {
        if (payload.isBlank()) return null
        return runCatching {
            val matrix = CommerceIdentityEngine.encodeQrMatrix(payload)
            val quiet = (design?.quietZoneModules ?: 4).coerceIn(4, 12)
            val total = matrix.size + quiet * 2
            val dim = total * cellPx
            Bitmap.createBitmap(dim, dim, Bitmap.Config.ARGB_8888).also { bitmap ->
                val canvas = Canvas(bitmap)
                drawQrMatrix(
                    canvas = canvas,
                    matrix = matrix,
                    design = design,
                    left = 0f,
                    top = 0f,
                    boxSize = dim.toFloat(),
                    pad = (quiet * cellPx).toFloat()
                )
            }
        }.getOrNull()
    }

    internal fun clearCacheForTests() {
        flows.clear()
    }
}

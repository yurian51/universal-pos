package space.altavox.ui.screens.engines

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import space.altavox.domain.engines.CreativeQrDesign
import space.altavox.domain.engines.CreativeQrModuleStyle
import space.altavox.domain.engines.CreativeStudioMode
import space.altavox.domain.engines.UniversalCreativeStudioEngine
import space.altavox.ui.PosUiState

@Composable
fun UniversalCreativeStudioScreen(state: PosUiState) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val tenantId = state.activeBusiness?.id.orEmpty()
    val businessName = state.activeBusiness?.name ?: "Business"
    val isSwahili = state.language == "sw"
    fun tr(sw: String, en: String): String = if (isSwahili) sw else en
    val prefs = remember(tenantId) {
        context.getSharedPreferences("universal_creative_studio_${tenantId.ifBlank { "unassigned" }}", android.content.Context.MODE_PRIVATE)
    }
    var selectedTemplateId by remember(tenantId) { mutableStateOf("classic_mono") }
    var mode by remember(tenantId) { mutableStateOf(CreativeStudioMode.SIMPLE) }
    var foregroundStart by remember(tenantId) { mutableStateOf("#111827") }
    var foregroundEnd by remember(tenantId) { mutableStateOf("#111827") }
    var background by remember(tenantId) { mutableStateOf("#FFFFFF") }
    var moduleStyle by remember(tenantId) { mutableStateOf(CreativeQrModuleStyle.SQUARE) }
    var payload by remember(tenantId) { mutableStateOf("UPOS|BUSINESS|$tenantId") }
    var saved by remember(tenantId) { mutableStateOf(false) }

    LaunchedEffect(tenantId) {
        selectedTemplateId = prefs.getString("template_id", "classic_mono") ?: "classic_mono"
        mode = runCatching { CreativeStudioMode.valueOf(prefs.getString("mode", "SIMPLE") ?: "SIMPLE") }.getOrDefault(CreativeStudioMode.SIMPLE)
        val base = UniversalCreativeStudioEngine.designFor(selectedTemplateId)
        foregroundStart = prefs.getString("foreground_start", base?.foregroundStart ?: "#111827") ?: "#111827"
        foregroundEnd = prefs.getString("foreground_end", base?.foregroundEnd ?: "#111827") ?: "#111827"
        background = prefs.getString("background", base?.background ?: "#FFFFFF") ?: "#FFFFFF"
        moduleStyle = runCatching { CreativeQrModuleStyle.valueOf(prefs.getString("module_style", base?.moduleStyle?.name ?: "SQUARE") ?: "SQUARE") }.getOrDefault(base?.moduleStyle ?: CreativeQrModuleStyle.SQUARE)
        payload = "UPOS|BUSINESS|$tenantId"
        saved = false
    }

    val design = CreativeQrDesign(
        templateId = selectedTemplateId,
        foregroundStart = foregroundStart,
        foregroundEnd = foregroundEnd,
        background = background,
        moduleStyle = moduleStyle
    )
    val validation = UniversalCreativeStudioEngine.validate(design)
    val qrBitmap = remember(payload, design, validation) {
        if (payload.isBlank() || validation.isNotEmpty()) null else runCatching {
            val matrix = space.altavox.domain.engines.CommerceIdentityEngine.encodeQrMatrix(payload)
            val quiet = design.quietZoneModules
            val cell = 10
            val total = matrix.size + quiet * 2
            val bitmap = Bitmap.createBitmap(total * cell, total * cell, Bitmap.Config.ARGB_8888)
            val canvas = AndroidCanvas(bitmap)
            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.parseColor(design.background) }
            canvas.drawRect(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat(), bg)
            val start = android.graphics.Color.parseColor(design.foregroundStart)
            val end = android.graphics.Color.parseColor(design.foregroundEnd)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            for (r in matrix.indices) for (c in matrix[r].indices) if (matrix[r][c]) {
                val x = (c + quiet) * cell
                val y = (r + quiet) * cell
                val t = (r.toFloat() + c.toFloat()) / (matrix.size * 2f).coerceAtLeast(1f)
                val color = android.graphics.Color.rgb(
                    (android.graphics.Color.red(start) * (1f - t) + android.graphics.Color.red(end) * t).toInt(),
                    (android.graphics.Color.green(start) * (1f - t) + android.graphics.Color.green(end) * t).toInt(),
                    (android.graphics.Color.blue(start) * (1f - t) + android.graphics.Color.blue(end) * t).toInt()
                )
                paint.color = color
                val finder = (r < 8 && c < 8) || (r < 8 && c >= matrix.size - 8) || (r >= matrix.size - 8 && c < 8)
                val left = x.toFloat()
                val top = y.toFloat()
                val right = left + cell
                val bottom = top + cell
                when {
                    finder || design.moduleStyle == CreativeQrModuleStyle.SQUARE ->
                        canvas.drawRect(left, top, right, bottom, paint)
                    design.moduleStyle == CreativeQrModuleStyle.ROUNDED ->
                        canvas.drawRoundRect(left, top, right, bottom, cell * 0.28f, cell * 0.28f, paint)
                    else -> canvas.drawCircle(left + cell / 2f, top + cell / 2f, cell * 0.38f, paint)
                }
            }
            bitmap
        }.getOrNull()
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(tr("Universal Creative Studio", "Universal Creative Studio"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(tr("Miundo ya QR ya utambulisho wa $businessName", "QR identity designs for $businessName"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(tr("Chagua muundo, uangazie kisha uhifadhi kwa biashara hii.", "Choose a look, preview it, then save it for this business."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (qrBitmap != null) {
                    Image(bitmap = qrBitmap.asImageBitmap(), contentDescription = "QR preview", modifier = Modifier.size(216.dp).background(Color.White, RoundedCornerShape(12.dp)).padding(8.dp))
                } else {
                    Box(Modifier.size(216.dp).background(Color.White, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                        Text(tr("Mwonekano wa QR haupatikani", "QR preview unavailable"), color = Color.DarkGray)
                    }
                }
                Text(businessName, fontWeight = FontWeight.SemiBold)
                Text(tr("Mwonekano wa QR moja kwa moja", "Live QR preview"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("1. Chagua kiwango cha uhariri", "1. Choose your editing level"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CreativeStudioMode.entries.forEach { option ->
                    FilterChip(selected = mode == option, onClick = { mode = option; saved = false }, label = { Text(when (option) { CreativeStudioMode.SIMPLE -> tr("Rahisi", "Simple"); CreativeStudioMode.ADVANCED -> tr("Juu", "Advanced"); CreativeStudioMode.PROFESSIONAL -> tr("Kitaalamu", "Professional") }) })
                }
            }
            Text(
                when (mode) {
                    CreativeStudioMode.SIMPLE -> tr("Rahisi: chagua muundo uliopo kisha uhifadhi.", "Simple: choose a ready-made design and save.")
                    CreativeStudioMode.ADVANCED -> tr("Juu: badilisha rangi na umbo la nukta za QR.", "Advanced: adjust colors and QR module shape.")
                    CreativeStudioMode.PROFESSIONAL -> tr("Kitaalamu: rekebisha rangi na maudhui ya QR.", "Professional: fine-tune colors and the QR content payload.")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        HorizontalDivider()
        Text(tr("2. Mkusanyiko wa miundo", "2. Design collection"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        UniversalCreativeStudioEngine.templates.groupBy { it.category }.forEach { (category, templates) ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(category.name.lowercase().replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                templates.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        pair.forEach { template ->
                            val chosen = selectedTemplateId == template.id
                            Card(
                                modifier = Modifier.weight(1f).clickable {
                                    selectedTemplateId = template.id
                                    foregroundStart = template.foregroundStart
                                    foregroundEnd = template.foregroundEnd
                                    background = template.background
                                    moduleStyle = template.moduleStyle
                                    saved = false
                                },
                                colors = CardDefaults.cardColors(containerColor = if (chosen) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer)
                            ) {
                                Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                        Text(template.name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                        if (chosen) androidx.compose.material3.Icon(Icons.Default.Check, contentDescription = "Selected")
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        listOf(template.foregroundStart, template.foregroundEnd, template.background).forEach { color ->
                                            Box(Modifier.size(22.dp).background(runCatching { Color(android.graphics.Color.parseColor(color)) }.getOrDefault(Color.Gray), CircleShape))
                                        }
                                    }
                                    Text(template.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        if (mode != CreativeStudioMode.SIMPLE) {
            HorizontalDivider()
            Text(tr("3. Badilisha rangi", "3. Customize colors"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(foregroundStart, { foregroundStart = it.uppercase(); saved = false }, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Rangi ya mwanzo (HEX)", "Start color (HEX)")) }, singleLine = true)
            OutlinedTextField(foregroundEnd, { foregroundEnd = it.uppercase(); saved = false }, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Rangi ya mwisho (HEX)", "End color (HEX)")) }, singleLine = true)
            OutlinedTextField(background, { background = it.uppercase(); saved = false }, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Rangi ya mandharinyuma (HEX)", "Background color (HEX)")) }, singleLine = true)
            Text(tr("Umbo la nukta za QR", "QR module shape"), style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CreativeQrModuleStyle.entries.forEach { shape ->
                    FilterChip(selected = moduleStyle == shape, onClick = { moduleStyle = shape; saved = false }, label = { Text(shape.name.lowercase().replaceFirstChar { it.uppercase() }) })
                }
            }
        }
        if (mode == CreativeStudioMode.PROFESSIONAL) {
            OutlinedTextField(payload, { payload = it }, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Maudhui ya QR", "QR content")) }, minLines = 2)
            Text(tr("Epuka kuweka taarifa binafsi za mteja moja kwa moja ndani ya QR. Tumia rejea fupi inayofungua ukurasa salama wa uthibitisho.", "Avoid putting private customer details directly inside a QR code. Prefer a short reference that opens a protected verification page."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (validation.isNotEmpty()) {
            Text(validation.joinToString(" • "), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        Button(
            onClick = {
                prefs.edit()
                    .putString("template_id", selectedTemplateId)
                    .putString("mode", mode.name)
                    .putString("foreground_start", foregroundStart)
                    .putString("foreground_end", foregroundEnd)
                    .putString("background", background)
                    .putString("module_style", moduleStyle.name)
                    .apply()
                saved = true
            },
            enabled = tenantId.isNotBlank() && validation.isEmpty(),
            modifier = Modifier.fillMaxWidth()
        ) {
            androidx.compose.material3.Icon(if (saved) Icons.Default.Check else Icons.Default.Save, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(if (saved) tr("Imehifadhiwa kwa biashara hii", "Saved for this business") else tr("Hifadhi muundo wa biashara hii", "Save this business design"))
        }
        if (mode == CreativeStudioMode.PROFESSIONAL && validation.isEmpty() && payload.isNotBlank()) {
            TextButton(onClick = {
                val svg = runCatching { UniversalCreativeStudioEngine.renderQrSvg(payload, design) }.getOrDefault("")
                if (svg.isNotBlank()) clipboard.setText(androidx.compose.ui.text.AnnotatedString(svg))
            }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(tr("Nakili QR kama SVG", "Copy QR as SVG"))
            }
        }
        TextButton(onClick = { clipboard.setText(androidx.compose.ui.text.AnnotatedString(payload)) }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            androidx.compose.material3.Icon(Icons.Default.ContentCopy, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text(tr("Nakili maudhui ya QR", "Copy QR content"))
        }
        if (tenantId.isBlank()) Text(tr("Chagua biashara kabla ya kuhifadhi muundo wake.", "Select a business before saving its design."), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        Text(tr("Imehifadhiwa kwenye kifaa hiki. Usawazishaji wa wingu na uhamishaji vitaongezwa katika hatua zinazofuata.", "Saved locally on this device. Cloud sync and export are separate integration steps."), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

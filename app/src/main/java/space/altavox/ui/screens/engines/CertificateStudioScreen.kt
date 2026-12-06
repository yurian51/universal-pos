package space.altavox.ui.screens.engines

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import space.altavox.domain.engines.CreativeCertificateRecord
import space.altavox.domain.engines.UniversalCreativeStudioEngine
import space.altavox.ui.PosUiState
import space.altavox.ui.components.BusinessLogoUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class CertificateTheme(val id: String, val label: String, val start: Color, val end: Color, val accent: Color, val ink: Color)

@Composable
fun CertificateStudioScreen(state: PosUiState) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val tenantId = state.activeBusiness?.id.orEmpty()
    val businessName = state.activeBusiness?.name ?: "Business"
    val sw = state.language == "sw"
    fun tr(swText: String, enText: String) = if (sw) swText else enText
    val prefs = remember(tenantId) {
        context.getSharedPreferences("upos_certificate_studio_${tenantId.ifBlank { "unassigned" }}", android.content.Context.MODE_PRIVATE)
    }
    val themes = listOf(
        CertificateTheme("royal_gold", "Royal Gold", Color(0xFF17120B), Color(0xFF3B2A12), Color(0xFFF6C86A), Color(0xFFFFF4D6)),
        CertificateTheme("midnight", "Midnight", Color(0xFF101827), Color(0xFF243B63), Color(0xFF9CC7FF), Color(0xFFF4F8FF)),
        CertificateTheme("emerald", "Emerald", Color(0xFF062B25), Color(0xFF12634F), Color(0xFF9DE4C4), Color(0xFFE9FFF5)),
        CertificateTheme("ivory", "Ivory Classic", Color(0xFFF8F1DF), Color(0xFFE8D8B8), Color(0xFF9A6B25), Color(0xFF34291B)),
        CertificateTheme("obsidian", "Obsidian", Color(0xFF090B10), Color(0xFF252A35), Color(0xFFFFC857), Color(0xFFFFF8E8))
    )
    var themeId by remember(tenantId) { mutableStateOf("royal_gold") }
    var certificateId by remember(tenantId) { mutableStateOf("") }
    var recipient by remember(tenantId) { mutableStateOf("") }
    var certificateTitle by remember(tenantId) { mutableStateOf("Certificate of Achievement") }
    var issuedDate by remember(tenantId) { mutableStateOf(SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())) }
    var expiryDate by remember(tenantId) { mutableStateOf("") }
    var verificationPayload by remember(tenantId) { mutableStateOf("") }
    var saved by remember(tenantId) { mutableStateOf(false) }
    var exportError by remember(tenantId) { mutableStateOf("") }
    val theme = themes.firstOrNull { it.id == themeId } ?: themes.first()
    LaunchedEffect(tenantId) {
        themeId = prefs.getString("theme_id", "royal_gold") ?: "royal_gold"
        certificateId = prefs.getString("certificate_id", "") ?: ""
        recipient = prefs.getString("recipient", "") ?: ""
        certificateTitle = prefs.getString("title", "Certificate of Achievement") ?: "Certificate of Achievement"
        issuedDate = prefs.getString("issued_date", SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())) ?: ""
        expiryDate = prefs.getString("expiry_date", "") ?: ""
        verificationPayload = ""
        saved = false
    }
    val biz = state.activeBusiness
    val showSignature = biz?.showSignatureOnInvoice == true
    val signatureLabel = biz?.invoiceSignatureLabel?.takeIf { it.isNotBlank() } ?: "Authorized Signatory"
    val signatureBitmap = remember(biz?.signatureBase64, showSignature) {
        if (!showSignature) null
        else BusinessLogoUtils.decodeAndroidSignatureBitmap(biz?.signatureBase64.orEmpty(), autoTrimWhitespace = true)
    }
    val qrBitmap = remember(verificationPayload) {
        if (verificationPayload.isBlank()) null else runCatching {
            val matrix = space.altavox.domain.engines.CommerceIdentityEngine.encodeQrMatrix(verificationPayload)
            val quiet = 4
            val cell = 6
            val total = matrix.size + quiet * 2
            Bitmap.createBitmap(total * cell, total * cell, Bitmap.Config.ARGB_8888).also { bitmap ->
                val canvas = AndroidCanvas(bitmap)
                canvas.drawColor(android.graphics.Color.WHITE)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.BLACK }
                for (r in matrix.indices) for (c in matrix[r].indices) if (matrix[r][c]) {
                    val left = ((c + quiet) * cell).toFloat()
                    val top = ((r + quiet) * cell).toFloat()
                    canvas.drawRect(left, top, left + cell, top + cell, paint)
                }
            }
        }.getOrNull()
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(tr("Certificate Studio", "Certificate Studio"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(tr("Tengeneza vyeti vya biashara hii kwa muundo unaochagua.", "Create certificates for this business using a design you choose."), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("Muonekano wa cheti", "Certificate preview"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = theme.start
                ) {
                    Column(
                        modifier = Modifier.background(Brush.linearGradient(listOf(theme.start, theme.end))).padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("✦  ${businessName.uppercase()}  ✦", color = theme.accent, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        Text(tr("CHETI CHA UTHIBITISHO", "CERTIFICATE OF RECOGNITION"), color = theme.accent, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                        HorizontalDivider(color = theme.accent.copy(alpha = 0.6f))
                        Text(tr("Hiki kinatolewa kwa", "This is proudly presented to"), color = theme.ink.copy(alpha = 0.82f), style = MaterialTheme.typography.bodySmall)
                        Text(recipient.ifBlank { tr("Jina la mpokeaji", "Recipient name") }, color = theme.ink, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        Text(certificateTitle, color = theme.ink, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                        Text(tr("Tarehe ya kutolewa: ", "Issued: ") + issuedDate, color = theme.ink.copy(alpha = 0.8f), style = MaterialTheme.typography.labelSmall)
                        if (certificateId.isNotBlank()) Text("ID: $certificateId", color = theme.accent, style = MaterialTheme.typography.labelSmall)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (qrBitmap != null) {
                                Image(
                                    qrBitmap.asImageBitmap(),
                                    contentDescription = "Certificate verification QR",
                                    modifier = Modifier.size(76.dp).background(Color.White, RoundedCornerShape(6.dp)).padding(4.dp)
                                )
                            }
                            if (showSignature) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (signatureBitmap != null) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = Color.White,
                                            modifier = Modifier.width(126.dp).height(44.dp)
                                        ) {
                                            Image(
                                                bitmap = signatureBitmap.asImageBitmap(),
                                                contentDescription = "Authorized certificate signature",
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier.fillMaxSize().padding(4.dp)
                                            )
                                        }
                                    }
                                    HorizontalDivider(modifier = Modifier.width(120.dp), color = theme.accent.copy(alpha = 0.7f))
                                    Text(signatureLabel, color = theme.ink, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                                }
                            }
                        }
                        Text(tr("Thibitisha uhalali kwa kutumia QR", "Scan to verify this certificate"), color = theme.accent, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                    }
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("1. Chagua mandhari", "1. Choose a theme"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            themes.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    pair.forEach { item ->
                        FilterChip(selected = themeId == item.id, onClick = { themeId = item.id; saved = false }, label = { Text(item.label) })
                    }
                }
            }
        }
        HorizontalDivider()
        Text(tr("2. Taarifa za cheti", "2. Certificate details"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        OutlinedTextField(certificateId, { certificateId = it; saved = false; verificationPayload = "" }, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Namba ya cheti", "Certificate ID")) }, singleLine = true)
        OutlinedTextField(recipient, { recipient = it; saved = false; verificationPayload = "" }, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Jina la mpokeaji", "Recipient name")) }, singleLine = true)
        OutlinedTextField(certificateTitle, { certificateTitle = it; saved = false; verificationPayload = "" }, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Aina / kichwa cha cheti", "Certificate title")) }, singleLine = true)
        OutlinedTextField(issuedDate, { issuedDate = it; saved = false; verificationPayload = "" }, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Tarehe ya kutolewa (YYYY-MM-DD)", "Issue date (YYYY-MM-DD)")) }, singleLine = true)
        OutlinedTextField(expiryDate, { expiryDate = it; saved = false; verificationPayload = "" }, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Tarehe ya mwisho (hiari)", "Expiry date (optional)")) }, singleLine = true)
        Button(
            onClick = {
                val record = CreativeCertificateRecord(
                    certificateId = certificateId.trim(),
                    issuerBusinessId = tenantId,
                    subjectLabel = recipient.trim(),
                    title = certificateTitle.trim(),
                    issuedAtIso = issuedDate.trim(),
                    expiresAtIso = expiryDate.trim()
                )
                verificationPayload = runCatching { UniversalCreativeStudioEngine.buildCertificatePayload(record) }.getOrDefault("")
                if (verificationPayload.isNotBlank()) {
                    prefs.edit().putString("theme_id", themeId).putString("certificate_id", certificateId.trim())
                        .putString("recipient", recipient.trim()).putString("title", certificateTitle.trim())
                        .putString("issued_date", issuedDate.trim()).putString("expiry_date", expiryDate.trim()).apply()
                    saved = true
                }
            },
            enabled = tenantId.isNotBlank() && certificateId.isNotBlank() && recipient.isNotBlank() && certificateTitle.isNotBlank() && issuedDate.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) {
            androidx.compose.material3.Icon(if (saved) Icons.Default.CheckCircle else Icons.Default.ContentCopy, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(if (saved) tr("Rejea imezalishwa", "Reference generated") else tr("Tengeneza QR ya uthibitisho", "Generate verification QR"))
        }
        if (verificationPayload.isNotBlank()) {
            Text(tr("Rejea ya uthibitisho imehifadhiwa kwenye kifaa hiki kwa biashara hii.", "Verification reference saved locally for this business."), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { clipboard.setText(AnnotatedString(verificationPayload)) }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                androidx.compose.material3.Icon(Icons.Default.ContentCopy, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(tr("Nakili rejea", "Copy reference"))
            }
            Button(
                onClick = {
                    exportError = runCatching {
                        val folder = File(context.cacheDir, "shared_invoices").apply { mkdirs() }
                        val safeId = certificateId.replace(Regex("[^A-Za-z0-9._-]"), "_")
                        val output = File(folder, "Certificate-${safeId}.pdf")
                        val document = PdfDocument()
                        try {
                            val page = document.startPage(PdfDocument.PageInfo.Builder(842, 595, 1).create())
                            val canvas = page.canvas
                            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                shader = LinearGradient(0f, 0f, 842f, 595f, theme.start.toArgb(), theme.end.toArgb(), Shader.TileMode.CLAMP)
                            }
                            canvas.drawRect(0f, 0f, 842f, 595f, bg)
                            val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.accent.toArgb(); style = Paint.Style.STROKE; strokeWidth = 3f }
                            canvas.drawRoundRect(24f, 24f, 818f, 571f, 18f, 18f, frame)
                            frame.strokeWidth = 1f
                            canvas.drawRoundRect(38f, 38f, 804f, 557f, 12f, 12f, frame)
                            fun centered(text: String, y: Float, size: Float, color: Int, bold: Boolean = false) {
                                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                    this.color = color
                                    textSize = size
                                    textAlign = Paint.Align.CENTER
                                    typeface = Typeface.create(if (bold) "serif" else "sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
                                }
                                canvas.drawText(text.take(100), 421f, y, paint)
                            }
                            centered(businessName.uppercase(), 100f, 22f, theme.accent.toArgb(), true)
                            centered("CERTIFICATE OF RECOGNITION", 142f, 13f, theme.ink.toArgb(), true)
                            val rule = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.accent.toArgb(); strokeWidth = 1.5f }
                            canvas.drawLine(150f, 164f, 692f, 164f, rule)
                            centered("This certificate is proudly presented to", 205f, 15f, theme.ink.copy(alpha = 0.85f).toArgb())
                            centered(recipient, 260f, if (recipient.length > 28) 26f else 34f, theme.ink.toArgb(), true)
                            centered(certificateTitle, 310f, if (certificateTitle.length > 36) 17f else 22f, theme.accent.toArgb(), true)
                            centered("Issued: $issuedDate", 360f, 13f, theme.ink.toArgb())
                            if (expiryDate.isNotBlank()) centered("Valid until: $expiryDate", 382f, 12f, theme.ink.toArgb())
                            centered("Certificate ID: $certificateId", 414f, 12f, theme.accent.toArgb(), true)
                            if (qrBitmap != null) {
                                val qrPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                                val qrLeft = if (showSignature) 210 else 370
                                canvas.drawBitmap(qrBitmap, null, android.graphics.Rect(qrLeft, 430, qrLeft + 102, 532), qrPaint)
                            }
                            if (showSignature) {
                                val sigCenterX = if (qrBitmap != null) 620f else 421f
                                if (signatureBitmap != null) {
                                    val maxW = 148f
                                    val maxH = 44f
                                    val scale = minOf(maxW / signatureBitmap.width.coerceAtLeast(1), maxH / signatureBitmap.height.coerceAtLeast(1))
                                    val drawW = signatureBitmap.width * scale
                                    val drawH = signatureBitmap.height * scale
                                    val cardRect = android.graphics.RectF(sigCenterX - 80f, 438f, sigCenterX + 80f, 492f)
                                    val whiteBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
                                    canvas.drawRoundRect(cardRect, 8f, 8f, whiteBg)
                                    val dstRect = android.graphics.RectF(
                                        sigCenterX - drawW / 2f,
                                        465f - drawH / 2f,
                                        sigCenterX + drawW / 2f,
                                        465f + drawH / 2f
                                    )
                                    canvas.drawBitmap(signatureBitmap, null, dstRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                                }
                                canvas.drawLine(sigCenterX - 84f, 502f, sigCenterX + 84f, 502f, rule)
                                val sigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                    color = theme.ink.toArgb()
                                    textSize = 11f
                                    textAlign = Paint.Align.CENTER
                                }
                                canvas.drawText(signatureLabel.take(32), sigCenterX, 518f, sigPaint)
                            }
                            centered("Scan to verify • Reference: $verificationPayload", 548f, 8f, theme.ink.toArgb())
                            document.finishPage(page)
                            FileOutputStream(output).use { document.writeTo(it) }
                        } finally {
                            document.close()
                        }
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", output)
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "application/pdf"
                            putExtra(Intent.EXTRA_SUBJECT, "Certificate $certificateId")
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(send, tr("Shiriki cheti cha PDF", "Share certificate PDF")))
                        ""
                    }.exceptionOrNull()?.let { it.message ?: tr("Imeshindwa kutengeneza PDF", "PDF export failed") } ?: ""
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                androidx.compose.material3.Icon(Icons.Default.Share, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(tr("Hamisha / shiriki cheti PDF", "Export / share certificate PDF"))
            }
            if (exportError.isNotBlank()) Text(exportError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = {
                val shareText = listOf("Certificate: $certificateId", "Issuer: $businessName", "Verification reference: $verificationPayload").joinToString("\n")
                val intent = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_SUBJECT, "Certificate $certificateId"); putExtra(Intent.EXTRA_TEXT, shareText) }
                context.startActivity(Intent.createChooser(intent, tr("Shiriki rejea ya cheti", "Share certificate reference")))
            }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                androidx.compose.material3.Icon(Icons.Default.Share, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(tr("Shiriki rejea ya uthibitisho", "Share verification reference"))
            }
        }
        Text(tr("Kumbuka: QR ina rejea tu. Uthibitishaji wa kweli mtandaoni unahitaji rekodi iliyosainiwa na seva; hash ya kifaa pekee si uthibitisho wa uhalali.", "Note: the QR contains a reference only. Trusted online verification requires an issuer-authenticated server record; a device-generated hash alone is not proof of authenticity."), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (tenantId.isBlank()) Text(tr("Chagua biashara kabla ya kutengeneza cheti.", "Select a business before creating a certificate."), color = MaterialTheme.colorScheme.error)
    }
}

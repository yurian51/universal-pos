package space.altavox.ui.screens.engines

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import space.altavox.domain.engines.CreativeCertificateRecord
import space.altavox.domain.engines.UniversalCreativeStudioEngine
import space.altavox.ui.PosUiState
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
                        if (qrBitmap != null) Image(qrBitmap.asImageBitmap(), contentDescription = "Certificate verification QR", modifier = Modifier.size(76.dp).background(Color.White, RoundedCornerShape(6.dp)).padding(4.dp))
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

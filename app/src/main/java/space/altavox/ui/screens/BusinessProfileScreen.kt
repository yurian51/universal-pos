package space.altavox.ui.screens

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import space.altavox.domain.engines.BusinessDnaEngine
import space.altavox.domain.model.Business
import space.altavox.ui.PosUiState
import space.altavox.ui.components.BusinessLogoBadge
import space.altavox.ui.components.BusinessLogoUtils
import space.altavox.ui.export.ReceiptAndExportHelper
import space.altavox.ui.theme.LocalPosColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BusinessProfileScreen(
    state: PosUiState,
    onSaveBusiness: (Business, (Result<Unit>) -> Unit) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val posColors = LocalPosColors.current
    val biz = state.activeBusiness ?: Business(name = "Universal POS")

    var name by remember(biz.id) { mutableStateOf(biz.name) }
    var businessType by remember(biz.id) { mutableStateOf(biz.businessType.ifBlank { "Trading" }) }
    var businessCategory by remember(biz.id) { mutableStateOf(biz.businessCategory.ifBlank { "General Trading" }) }
    var tinNumber by remember(biz.id) { mutableStateOf(biz.tinNumber) }
    var vatNumber by remember(biz.id) { mutableStateOf(biz.vatNumber) }
    var phone by remember(biz.id) { mutableStateOf(biz.phone) }
    var secondaryPhone by remember(biz.id) { mutableStateOf(biz.secondaryPhone) }
    var email by remember(biz.id) { mutableStateOf(biz.email) }
    var address by remember(biz.id) { mutableStateOf(biz.address) }
    var pincode by remember(biz.id) { mutableStateOf(biz.pincode) }
    var description by remember(biz.id) { mutableStateOf(biz.description) }
    var logoBase64 by remember(biz.id, biz.logoBase64) { mutableStateOf(biz.logoBase64) }
    var logoUrl by remember(biz.id, biz.logoUrl) { mutableStateOf(biz.logoUrl) }
    var signatureBase64 by remember(biz.id, biz.signatureBase64) { mutableStateOf(biz.signatureBase64) }
    var signatureUrl by remember(biz.id, biz.signatureUrl) { mutableStateOf(biz.signatureUrl) }
    var showSignatureOnInvoice by remember(biz.id) { mutableStateOf(biz.showSignatureOnInvoice) }
    var showTypeOnInvoice by remember(biz.id) { mutableStateOf(biz.showBusinessTypeOnInvoice) }
    var showCategoryOnInvoice by remember(biz.id) { mutableStateOf(biz.showBusinessCategoryOnInvoice) }
    var showDrawSignaturePad by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var saveStatusMessage by remember { mutableStateOf<String?>(null) }

    val matchedProfile = BusinessDnaEngine.findMatchingProfile(businessType)
    val updatedProfiles = if (matchedProfile != null) {
        (biz.industryProfiles + matchedProfile.name).distinct()
    } else {
        biz.industryProfiles
    }
    val draftBiz = biz.copy(
        name = name.trim(),
        businessType = businessType,
        industryProfiles = updatedProfiles,
        businessCategory = businessCategory.trim(),
        tinNumber = tinNumber.trim(),
        vatNumber = vatNumber.trim(),
        phone = phone.trim(),
        secondaryPhone = secondaryPhone.trim(),
        email = email.trim(),
        address = address.trim(),
        pincode = pincode.trim(),
        description = description.trim(),
        logoBase64 = logoBase64,
        logoUrl = logoUrl,
        signatureBase64 = signatureBase64,
        signatureUrl = signatureUrl,
        showSignatureOnInvoice = showSignatureOnInvoice,
        showBusinessTypeOnInvoice = showTypeOnInvoice,
        showBusinessCategoryOnInvoice = showCategoryOnInvoice
    )
    val completionPct = draftBiz.profileCompletionPercent()

    val logoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    BusinessLogoUtils.processPickedLogoBase64(context, uri)
                }
                res.onSuccess {
                    logoBase64 = it
                    statusMessage = "Logo selected — tap Save Profile to apply."
                }.onFailure {
                    statusMessage = it.message ?: "Failed to read logo"
                }
            }
        }
    }

    val signaturePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    BusinessLogoUtils.processPickedSignatureBase64(context, uri)
                }
                res.onSuccess {
                    signatureBase64 = it
                    signatureUrl = ""
                    statusMessage = "Signature cropped & fitted — tap Save Profile to apply."
                }.onFailure {
                    statusMessage = it.message ?: "Failed to read signature image"
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("business_profile_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("business_profile_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Column {
                        Text("Business Profile", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("Brand identity, tax registration & digital signature", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                    }
                }
                IconButton(
                    onClick = {
                        val card = buildString {
                            appendLine(draftBiz.name.ifBlank { "Universal POS Business" })
                            if (draftBiz.businessCategory.isNotBlank()) appendLine("${draftBiz.businessType} · ${draftBiz.businessCategory}")
                            if (draftBiz.phone.isNotBlank()) appendLine("Tel: ${draftBiz.phone}")
                            if (draftBiz.email.isNotBlank()) appendLine("Email: ${draftBiz.email}")
                            if (draftBiz.address.isNotBlank()) appendLine("${draftBiz.address} ${draftBiz.pincode}".trim())
                            if (draftBiz.tinNumber.isNotBlank()) appendLine("TIN: ${draftBiz.tinNumber}")
                        }
                        ReceiptAndExportHelper.shareWhatsAppOrReminder(context, "", "Business Card - ${draftBiz.name}", card)
                    }
                ) {
                    Icon(Icons.Filled.Share, contentDescription = "Share business card")
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, posColors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Profile Completion", fontWeight = FontWeight.SemiBold)
                        Text("$completionPct%", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.testTag("profile_completion_percent"))
                    }
                    LinearProgressIndicator(
                        progress = { (completionPct / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "Complete logo, TIN, phones, email, address & signature for verified A4 invoices.",
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.mutedText
                    )
                }
            }
        }

        statusMessage?.let { msg ->
            item {
                Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                    Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                }
            }
        }

        item {
            Card(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, posColors.border), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BusinessLogoBadge(logoBase64 = logoBase64, businessName = name.ifBlank { "Universal POS" }, sizeDp = 56.dp, cornerRadius = 12.dp, logoUrl = logoUrl)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Business Logo", fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                enabled = !isSaving,
                                onClick = { logoPicker.launch(arrayOf("image/*")) },
                                modifier = Modifier.testTag("profile_pick_logo_button")
                            ) {
                                Icon(Icons.Filled.PhotoLibrary, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text(if (logoBase64.isBlank() && logoUrl.isBlank()) "Upload" else "Change")
                            }
                            if (logoBase64.isNotBlank() || logoUrl.isNotBlank()) {
                                OutlinedButton(enabled = !isSaving, onClick = { logoBase64 = ""; logoUrl = "" }) { Text("Remove") }
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, posColors.border), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Business Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("profile_name_input"))
                    Text("Business Type", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Trading", "Service", "Stationery & Services", "Manufacturing", "Retail", "Wholesale").forEach { t ->
                            FilterChip(selected = businessType.equals(t, true), onClick = { businessType = t }, label = { Text(t) })
                        }
                    }
                    BusinessCategoryField(value = businessCategory, onValueChange = { businessCategory = it }, isSwahili = state.language == "sw")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = tinNumber, onValueChange = { tinNumber = it }, label = { Text("TIN / Tax ID") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = vatNumber, onValueChange = { vatNumber = it }, label = { Text("VAT / VRN") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            label = { Text("Primary Phone") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = secondaryPhone,
                            onValueChange = { secondaryPhone = it },
                            label = { Text("Secondary Phone") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Business Email") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Address") }, modifier = Modifier.weight(1.5f))
                        OutlinedTextField(value = pincode, onValueChange = { pincode = it }, label = { Text("Pincode / Postal") }, singleLine = true, modifier = Modifier.weight(0.8f))
                    }
                    OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Business Description / Tagline") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
                }
            }
        }

        item {
            Card(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, posColors.border), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Digital Signature & Invoice Visibility", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    val sigBitmap = remember(signatureBase64) {
                        BusinessLogoUtils.decodeSignatureBitmap(signatureBase64, autoTrimWhitespace = true)
                    }
                    val trustedSignatureUrl = remember(signatureUrl) {
                        BusinessLogoUtils.trustedStorageImageUrl(signatureUrl)
                    }
                    val signaturePainter = rememberAsyncImagePainter(model = trustedSignatureUrl)
                    val remoteSignatureReady = trustedSignatureUrl.isNotBlank() &&
                        signaturePainter.state is AsyncImagePainter.State.Success
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, posColors.border),
                        modifier = Modifier.fillMaxWidth().height(128.dp).testTag("profile_signature_preview")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (sigBitmap != null) {
                                Image(bitmap = sigBitmap, contentDescription = "Digital signature", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(6.dp))
                            } else if (remoteSignatureReady) {
                                Image(painter = signaturePainter, contentDescription = "Digital signature", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(6.dp))
                            } else {
                                Text(
                                    if (signatureBase64.isBlank() && signatureUrl.isBlank()) "No digital signature configured" else "Signature image unavailable",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.Gray
                                )
                            }
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(enabled = !isSaving, onClick = { showDrawSignaturePad = true }, modifier = Modifier.testTag("profile_draw_signature_button")) {
                            Icon(Icons.Filled.Brush, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text(if (signatureBase64.isBlank() && signatureUrl.isBlank()) "Draw Signature" else "Redraw")
                        }
                        OutlinedButton(
                            enabled = !isSaving,
                            onClick = { signaturePicker.launch(arrayOf("image/*")) },
                            modifier = Modifier.testTag("profile_upload_signature_button")
                        ) {
                            Icon(Icons.Filled.PhotoLibrary, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Upload Image")
                        }
                        if (signatureBase64.isNotBlank() || signatureUrl.isNotBlank()) {
                            OutlinedButton(enabled = !isSaving, onClick = { signatureBase64 = ""; signatureUrl = "" }, modifier = Modifier.testTag("profile_remove_signature_button")) {
                                Icon(Icons.Filled.Delete, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Remove")
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Show signature on invoices")
                        Switch(checked = showSignatureOnInvoice, onCheckedChange = { showSignatureOnInvoice = it })
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Show business type on invoices")
                        Switch(checked = showTypeOnInvoice, onCheckedChange = { showTypeOnInvoice = it })
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Show business category on invoices")
                        Switch(checked = showCategoryOnInvoice, onCheckedChange = { showCategoryOnInvoice = it })
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    enabled = name.trim().isNotBlank() && !isSaving,
                    onClick = {
                        isSaving = true
                        saveStatusMessage = "Saving business profile..."
                        try {
                            onSaveBusiness(draftBiz) { result ->
                                isSaving = false
                                saveStatusMessage = result.fold(
                                    onSuccess = { "Business profile saved ($completionPct% complete)" },
                                    onFailure = { it.localizedMessage ?: "Failed to save business profile" }
                                )
                            }
                        } catch (error: Exception) {
                            isSaving = false
                            saveStatusMessage = error.localizedMessage ?: "Failed to save business profile"
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("save_business_profile_button")
                ) {
                    Text(if (isSaving) "Saving..." else "Save Business Profile")
                }
                saveStatusMessage?.let { message ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(message, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                    }
                }
            }
        }
    }

    if (showDrawSignaturePad) {
        DrawSignaturePadDialog(
            onDismiss = { showDrawSignaturePad = false },
            onSaveSignatureBase64 = { encoded ->
                signatureBase64 = encoded
                signatureUrl = ""
                showDrawSignaturePad = false
                statusMessage = "Signature drawn — tap Save Profile to apply."
            }
        )
    }
}

@Composable
private fun DrawSignaturePadDialog(
    onDismiss: () -> Unit,
    onSaveSignatureBase64: (String) -> Unit
) {
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    var currentStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var canvasSize by remember { mutableStateOf(IntSize(900, 520)) }
    val density = LocalDensity.current
    val strokePx = remember(density) { with(density) { 3.2.dp.toPx().coerceIn(5f, 12f) } }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .testTag("signature_pad_fullscreen"),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("signature_pad_close_button")
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Close signature pad")
                        }
                        Column {
                            Text(
                                "Draw Authorized Signature",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Draw freely across the canvas — margins fit automatically.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            enabled = strokes.isNotEmpty(),
                            onClick = {
                                if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex)
                            },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("signature_pad_undo_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo last stroke")
                            Spacer(Modifier.width(4.dp))
                            Text("Undo")
                        }
                        TextButton(
                            enabled = strokes.isNotEmpty() || currentStroke.isNotEmpty(),
                            onClick = {
                                strokes.clear()
                                currentStroke = emptyList()
                            },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("signature_pad_clear_button")
                        ) {
                            Text("Clear")
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.White)
                                .testTag("signature_pad_canvas")
                                .onSizeChanged { canvasSize = it }
                                .pointerInput(Unit) {
                                    detectDragGestures(
                                        onDragStart = { start -> currentStroke = listOf(start) },
                                        onDrag = { change, _ ->
                                            change.consume()
                                            currentStroke = currentStroke + change.position
                                        },
                                        onDragEnd = {
                                            if (currentStroke.size >= 2) strokes.add(currentStroke)
                                            currentStroke = emptyList()
                                        },
                                        onDragCancel = {
                                            if (currentStroke.size >= 2) strokes.add(currentStroke)
                                            currentStroke = emptyList()
                                        }
                                    )
                                }
                        ) {
                            val guideY = size.height * 0.72f
                            drawLine(
                                color = Color(0xFFE2E8F0),
                                start = Offset(size.width * 0.06f, guideY),
                                end = Offset(size.width * 0.94f, guideY),
                                strokeWidth = 2f
                            )
                            val allStrokes = if (currentStroke.isEmpty()) strokes.toList() else strokes + listOf(currentStroke)
                            allStrokes.forEach { pts ->
                                if (pts.size >= 2) {
                                    val p = Path().apply {
                                        moveTo(pts.first().x, pts.first().y)
                                        for (i in 1 until pts.size - 1) {
                                            val midX = (pts[i].x + pts[i + 1].x) / 2f
                                            val midY = (pts[i].y + pts[i + 1].y) / 2f
                                            quadraticTo(pts[i].x, pts[i].y, midX, midY)
                                        }
                                        lineTo(pts.last().x, pts.last().y)
                                    }
                                    drawPath(
                                        path = p,
                                        color = Color(0xFF0F172A),
                                        style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                    )
                                }
                            }
                        }
                        if (strokes.isEmpty() && currentStroke.isEmpty()) {
                            Text(
                                text = "Sign here (draw across the white area)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFF94A3B8),
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("signature_pad_cancel_button")
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        enabled = strokes.isNotEmpty(),
                        onClick = {
                            val w = canvasSize.width.coerceAtLeast(320)
                            val h = canvasSize.height.coerceAtLeast(180)
                            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            val c = android.graphics.Canvas(bmp)
                            c.drawColor(android.graphics.Color.WHITE)
                            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = android.graphics.Color.rgb(15, 23, 42)
                                style = Paint.Style.STROKE
                                strokeWidth = strokePx.coerceAtLeast(6f)
                                strokeCap = Paint.Cap.ROUND
                                strokeJoin = Paint.Join.ROUND
                            }
                            strokes.forEach { pts ->
                                if (pts.size >= 2) {
                                    val ap = AndroidPath().apply {
                                        moveTo(pts.first().x, pts.first().y)
                                        for (i in 1 until pts.size - 1) {
                                            val midX = (pts[i].x + pts[i + 1].x) / 2f
                                            val midY = (pts[i].y + pts[i + 1].y) / 2f
                                            quadTo(pts[i].x, pts[i].y, midX, midY)
                                        }
                                        lineTo(pts.last().x, pts.last().y)
                                    }
                                    c.drawPath(ap, paint)
                                }
                            }
                            val b64 = BusinessLogoUtils.encodeSignatureBitmap(bmp)
                            bmp.recycle()
                            onSaveSignatureBase64(b64)
                        },
                        modifier = Modifier
                            .weight(1.4f)
                            .minimumInteractiveComponentSize()
                            .testTag("signature_pad_save_button")
                    ) {
                        Text("Use Signature")
                    }
                }
            }
        }
    }
}

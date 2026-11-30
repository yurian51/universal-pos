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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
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
                    BusinessLogoUtils.processPickedLogoBase64(context, uri)
                }
                res.onSuccess {
                    signatureBase64 = it
                    statusMessage = "Signature uploaded — tap Save Profile to apply."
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
                    OutlinedTextField(value = businessCategory, onValueChange = { businessCategory = it }, label = { Text("Business Category") }, singleLine = true, modifier = Modifier.fillMaxWidth())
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
                    val sigBitmap = remember(signatureBase64) { BusinessLogoUtils.decodeImageBitmap(signatureBase64) }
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
                        modifier = Modifier.fillMaxWidth().height(92.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (sigBitmap != null) {
                                Image(bitmap = sigBitmap, contentDescription = "Digital signature", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(8.dp))
                            } else if (remoteSignatureReady) {
                                Image(painter = signaturePainter, contentDescription = "Digital signature", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(8.dp))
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
    var canvasSize by remember { mutableStateOf(IntSize(600, 220)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Draw Authorized Signature") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Sign inside the white box below:", style = MaterialTheme.typography.bodySmall)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth().height(170.dp)
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.White)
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
                                    }
                                )
                            }
                    ) {
                        val allStrokes = if (currentStroke.isEmpty()) strokes.toList() else strokes + listOf(currentStroke)
                        allStrokes.forEach { pts ->
                            if (pts.size >= 2) {
                                val p = Path().apply {
                                    moveTo(pts.first().x, pts.first().y)
                                    pts.drop(1).forEach { lineTo(it.x, it.y) }
                                }
                                drawPath(
                                    path = p,
                                    color = Color(0xFF0F172A),
                                    style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = {
                    strokes.clear()
                    currentStroke = emptyList()
                }) { Text("Clear") }
                Button(
                    enabled = strokes.isNotEmpty(),
                    onClick = {
                        val w = canvasSize.width.coerceAtLeast(160)
                        val h = canvasSize.height.coerceAtLeast(80)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        val c = android.graphics.Canvas(bmp)
                        c.drawColor(android.graphics.Color.WHITE)
                        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = android.graphics.Color.rgb(15, 23, 42)
                            style = Paint.Style.STROKE
                            strokeWidth = 6f
                            strokeCap = Paint.Cap.ROUND
                            strokeJoin = Paint.Join.ROUND
                        }
                        strokes.forEach { pts ->
                            if (pts.size >= 2) {
                                val ap = AndroidPath().apply {
                                    moveTo(pts.first().x, pts.first().y)
                                    pts.drop(1).forEach { lineTo(it.x, it.y) }
                                }
                                c.drawPath(ap, paint)
                            }
                        }
                        val b64 = BusinessLogoUtils.encodeScaledBitmap(bmp)
                        bmp.recycle()
                        onSaveSignatureBase64(b64)
                    }
                ) { Text("Use Signature") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

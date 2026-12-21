package space.altavox.ui.screens.engines

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import space.altavox.domain.engines.CommerceIdentityEngine
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.Product
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.QrVerificationResult
import space.altavox.domain.model.Sale
import space.altavox.domain.model.VoiceActionType
import space.altavox.ui.EngineUiState
import space.altavox.ui.EngineViewModelDelegate
import space.altavox.ui.PosUiState
import space.altavox.ui.PosViewModel
import space.altavox.ui.hardware.BarcodeScannerDialog
import space.altavox.ui.hardware.rememberCameraPermissionForScanner
import space.altavox.ui.components.BusinessLogoUtils
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

@Composable
fun QrMatrixCanvas(
    content: String,
    modifier: Modifier = Modifier,
    sizeDp: Dp = 156.dp,
    showBrandLogo: Boolean = false,
    logoBase64: String = ""
) {
    val matrix = remember(content) { CommerceIdentityEngine.encodeQrMatrix(content) }
    val logoBitmap = remember(showBrandLogo, logoBase64) {
        if (showBrandLogo) BusinessLogoUtils.decodeImageBitmap(logoBase64) else null
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.White,
        border = BorderStroke(1.dp, LocalPosColors.current.border),
        modifier = modifier.size(sizeDp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                val n = matrix.size
                if (n <= 0) return@Canvas
                val cellW = size.width / n.toFloat()
                val cellH = size.height / n.toFloat()
                for (r in 0 until n) {
                    for (c in 0 until n) {
                        if (matrix[r][c]) {
                            drawRect(
                                color = Color.Black,
                                topLeft = Offset(c * cellW, r * cellH),
                                size = Size(cellW + 0.5f, cellH + 0.5f)
                            )
                        }
                    }
                }
            }
            if (logoBitmap != null) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = Color.White,
                    modifier = Modifier.size(sizeDp * 0.19f)
                ) {
                    Image(
                        bitmap = logoBitmap,
                        contentDescription = "Business logo in QR code",
                        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(2.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun VoiceCommerceDialog(
    posState: PosUiState,
    engineState: EngineUiState,
    viewModel: PosViewModel,
    onNavigateRoute: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val posColors = LocalPosColors.current
    val engineDelegate = viewModel.engines
    var commandInput by remember { mutableStateOf(engineState.voiceTranscript) }
    var voiceLang by remember { mutableStateOf(if (posState.language == "sw") "sw-TZ" else "en-US") }
    var isListening by remember { mutableStateOf(false) }
    var speechError by remember { mutableStateOf<String?>(null) }

    val speechRecognizer = remember {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            SpeechRecognizer.createSpeechRecognizer(context)
        } else null
    }

    DisposableEffect(speechRecognizer) {
        speechRecognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { isListening = true; speechError = null }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { isListening = false }
            override fun onError(error: Int) {
                isListening = false
                speechError = "Speech recognition unavailable or silent (code $error). Type or tap a sample phrase below."
            }
            override fun onResults(results: Bundle?) {
                isListening = false
                val heard = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (heard.isNotBlank()) {
                    commandInput = heard
                    engineDelegate.interpretVoiceCommand(heard)
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        onDispose {
            speechRecognizer?.destroy()
        }
    }

    fun startSpeechCapture() {
        if (speechRecognizer == null) {
            speechError = "Device speech service not present; use the command text field below."
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, voiceLang)
        }
        try {
            speechRecognizer.startListening(intent)
        } catch (_: SecurityException) {
            speechError = "Microphone permission is required for live audio capture."
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startSpeechCapture()
        else speechError = "Microphone permission denied; type voice commands below instead."
    }

    val intentPreview = engineState.voiceIntent
    val currency = posState.activeBusiness?.currency ?: "TZS"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Mic, contentDescription = null, tint = posColors.accentBlue)
                Text("Smart Voice Commerce (SW / EN)")
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(selected = voiceLang == "sw-TZ", onClick = { voiceLang = "sw-TZ" }, label = { Text("Kiswahili") })
                    FilterChip(selected = voiceLang == "en-US", onClick = { voiceLang = "en-US" }, label = { Text("English") })
                    Spacer(Modifier.weight(1f))
                    OutlinedButton(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                            if (granted) startSpeechCapture() else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        modifier = Modifier.testTag("voice_mic_listen_button")
                    ) {
                        Icon(Icons.Filled.Mic, contentDescription = "Start voice capture", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isListening) "Listening..." else "Speak")
                    }
                }

                OutlinedTextField(
                    value = commandInput,
                    onValueChange = { commandInput = it },
                    label = { Text("Voice Transcript or Command") },
                    placeholder = { Text("e.g. Ongeza soda tano na maji matatu") },
                    modifier = Modifier.fillMaxWidth().testTag("voice_command_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = false,
                        onClick = {
                            commandInput = "Ongeza soda tano, maji matatu"
                            engineDelegate.interpretVoiceCommand(commandInput)
                        },
                        label = { Text("Swahili Cart", maxLines = 1) }
                    )
                    FilterChip(
                        selected = false,
                        onClick = {
                            commandInput = "Fungua ripoti"
                            engineDelegate.interpretVoiceCommand(commandInput)
                        },
                        label = { Text("Fungua ripoti", maxLines = 1) }
                    )
                }

                if (!speechError.isNullOrBlank()) {
                    Text(speechError!!, style = MaterialTheme.typography.labelSmall, color = posColors.warning)
                }

                Button(
                    enabled = commandInput.isNotBlank() && !engineState.isVoiceAiProcessing,
                    onClick = { engineDelegate.interpretVoiceCommand(commandInput) },
                    modifier = Modifier.fillMaxWidth().testTag("voice_parse_button")
                ) {
                    if (engineState.isVoiceAiProcessing) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("Preview Parsed Command")
                }

                if (intentPreview != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = posColors.accentBlueContainer.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, posColors.accentBlue),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Preview (${intentPreview.detectedLanguage.uppercase()} • ${intentPreview.actionType.name})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = posColors.accentBlue
                            )
                            Text(intentPreview.humanReadableSummary, style = MaterialTheme.typography.bodySmall)
                            intentPreview.parsedLines.forEach { line ->
                                val statusTag = if (line.matchedProductId != null) {
                                    "${line.quantity}x ${line.matchedProductName} (${MoneyFormatter.format(line.unitPriceMinor, currency)})"
                                } else {
                                    "Unmatched: ${line.rawPhrase}"
                                }
                                Text("• $statusTag", style = MaterialTheme.typography.labelSmall)
                            }
                            intentPreview.warnings.forEach { w ->
                                Text("! $w", style = MaterialTheme.typography.labelSmall, color = posColors.warning)
                            }
                            Text(
                                text = "Safe Mode: Requires your confirmation before mutating cart or navigating.",
                                style = MaterialTheme.typography.labelSmall,
                                color = posColors.mutedText
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = intentPreview != null && intentPreview.actionType != VoiceActionType.UNKNOWN,
                modifier = Modifier.testTag("voice_confirm_apply_button"),
                onClick = {
                    val parsed = intentPreview ?: return@Button
                    when (parsed.actionType) {
                        VoiceActionType.ADD_TO_CART -> {
                            parsed.parsedLines.filter { it.matchedProductId != null }.forEach { line ->
                                val prod = posState.products.firstOrNull { it.id == line.matchedProductId }
                                if (prod != null) viewModel.addProductQtyToCart(prod, line.quantity)
                            }
                            onNavigateRoute("POS")
                        }
                        VoiceActionType.REMOVE_FROM_CART -> {
                            parsed.parsedLines.filter { it.matchedProductId != null }.forEach { line ->
                                line.matchedProductId?.let { viewModel.removeProductFromCart(it) }
                            }
                            onNavigateRoute("POS")
                        }
                        VoiceActionType.SELECT_CUSTOMER -> {
                            parsed.matchedCustomerId?.let { viewModel.selectCustomerById(it) }
                            onNavigateRoute("POS")
                        }
                        VoiceActionType.QUERY_BI -> {
                            engineDelegate.askBiQuestion(parsed.queryPrompt ?: parsed.rawText)
                            onNavigateRoute("INTELLIGENCE")
                        }
                        VoiceActionType.NAVIGATE_SCREEN -> {
                            parsed.targetScreenRoute?.let { onNavigateRoute(it) }
                        }
                        VoiceActionType.QUERY_STOCK -> {
                            viewModel.notify(parsed.humanReadableSummary)
                        }
                        VoiceActionType.UNKNOWN -> {}
                    }
                    engineDelegate.clearVoiceIntent()
                    onDismiss()
                }
            ) { Text("Confirm & Apply") }
        },
        dismissButton = {
            TextButton(onClick = {
                engineDelegate.clearVoiceIntent()
                onDismiss()
            }) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IdentityHubScreen(
    posState: PosUiState,
    engineState: EngineUiState,
    engineDelegate: EngineViewModelDelegate,
    onOpenReceipt: (Sale) -> Unit = {}
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var lookupInput by remember { mutableStateOf("") }
    var verifyResult by remember { mutableStateOf<QrVerificationResult?>(null) }
    var showWarrantyDialog by remember { mutableStateOf(false) }
    var showIdentityScanner by remember { mutableStateOf(false) }

    val sw = posState.language == "sw"
    val haptic = LocalHapticFeedback.current
    val posColors = LocalPosColors.current
    val currency = posState.activeBusiness?.currency ?: "TZS"
    val latestSale = posState.sales.firstOrNull()
    val launchIdentityScanner = rememberCameraPermissionForScanner(
        onLaunchScanner = { showIdentityScanner = true }
    )

    fun runVerify(payload: String) {
        lookupInput = payload
        verifyResult = CommerceIdentityEngine.verifyPayload(
            rawPayload = payload,
            sales = posState.sales,
            products = posState.products,
            warranties = engineState.warranties,
            currency = currency
        )
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SecondaryTabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = {
                    if (selectedTab != 0) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    selectedTab = 0
                },
                text = { Text(if (sw) "Uhakiki wa QR" else "QR Verification") }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = {
                    if (selectedTab != 1) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    selectedTab = 1
                },
                text = { Text(if (sw) "Dhamana (${engineState.warranties.size})" else "Warranties (${engineState.warranties.size})") }
            )
        }

        if (selectedTab == 0) {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, posColors.border)
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.QrCode2, contentDescription = null, tint = posColors.accentBlue)
                                    Text("Universal Commerce Identity (SHA-256 & QR)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = launchIdentityScanner,
                                    modifier = Modifier.testTag("identity_scan_qr_button")
                                ) {
                                    Icon(Icons.Filled.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Scan QR")
                                }
                            }
                            Text(
                                text = "Scan or enter receipt QR codes, product barcodes, SKUs, serial numbers, or UPI codes to verify and load data.",
                                style = MaterialTheme.typography.bodySmall,
                                color = posColors.mutedText
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = lookupInput,
                                    onValueChange = { lookupInput = it },
                                    label = { Text("Enter Receipt #, SKU, Serial, UPI, or QR Payload") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("identity_lookup_input")
                                )
                                Button(
                                    enabled = lookupInput.isNotBlank(),
                                    onClick = { runVerify(lookupInput) },
                                    modifier = Modifier.testTag("identity_verify_button")
                                ) { Text("Verify") }
                            }
                            if (latestSale != null) {
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        val p = CommerceIdentityEngine.buildReceiptVerificationPayload(latestSale, currency)
                                        runVerify(p)
                                    },
                                    label = { Text("Sample Verify Latest Receipt (${latestSale.receiptNumber})") }
                                )
                            }
                        }
                    }
                }

                verifyResult?.let { res ->
                    item {
                        val matchedSaleForPreview = if (res.entityType == "RECEIPT") {
                            posState.sales.firstOrNull {
                                it.id == res.entityId ||
                                    it.receiptNumber.equals(res.publicFields["Receipt #"], ignoreCase = true)
                            }
                        } else null

                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (res.valid) posColors.successContainer.copy(alpha = 0.45f) else posColors.dangerContainer.copy(alpha = 0.45f)
                            ),
                            border = BorderStroke(1.dp, if (res.valid) posColors.success else posColors.danger)
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = if (res.valid) posColors.success else posColors.danger)
                                    Text(
                                        text = if (res.valid) "AUTHENTIC • ${res.entityType}" else "UNVERIFIED",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(res.summary, style = MaterialTheme.typography.bodySmall)
                                if (res.upiCode.isNotBlank()) {
                                    Text("UPI: ${res.upiCode} • SHA-256[${res.hashPreview}]", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall)
                                }
                                res.publicFields.forEach { (k, v) ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(k, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                        Text(v, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                if (matchedSaleForPreview != null) {
                                    Spacer(Modifier.size(4.dp))
                                    Button(
                                        onClick = { onOpenReceipt(matchedSaleForPreview) },
                                        modifier = Modifier.testTag("identity_open_receipt_button")
                                    ) {
                                        Icon(Icons.Filled.Receipt, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Open Full Receipt & QR")
                                    }
                                }
                            }
                        }
                    }
                }

                if (latestSale != null) {
                    item {
                        val qrPayload = CommerceIdentityEngine.buildReceiptVerificationPayload(latestSale, currency)
                        Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                QrMatrixCanvas(content = qrPayload, sizeDp = 80.dp)
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Latest Receipt QR Badge", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                                    Text(latestSale.receiptNumber, fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelMedium)
                                    Text(qrPayload, fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                    TextButton(onClick = { onOpenReceipt(latestSale) }) {
                                        Text("Preview / Print Receipt")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Digital Warranty Certificates", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Button(onClick = { showWarrantyDialog = true }, modifier = Modifier.testTag("issue_warranty_button")) {
                    Icon(Icons.Filled.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Issue Warranty")
                }
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(engineState.warranties, key = { it.id }) { w ->
                    Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${w.productName} (${w.status})", fontWeight = FontWeight.SemiBold)
                                Text(w.upiCode, fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall, color = posColors.accentBlue)
                            }
                            Text("Serial: ${w.serialNumber.ifBlank { "N/A" }} • Receipt: ${w.receiptNumber} • ${w.warrantyMonths}m", style = MaterialTheme.typography.bodySmall)
                            Text("Customer: ${w.customerName.ifBlank { "Walk-in" }} • Hash: ${w.verificationHash.take(16)}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                        }
                    }
                }
            }
        }
    }

    if (showWarrantyDialog) {
        var selectedProd by remember { mutableStateOf<Product?>(posState.products.firstOrNull()) }
        var receiptNum by remember { mutableStateOf(posState.sales.firstOrNull()?.receiptNumber ?: "") }
        var serialNum by remember { mutableStateOf("") }
        var customerName by remember { mutableStateOf(posState.sales.firstOrNull()?.customerName ?: "Walk-in Customer") }
        var monthsStr by remember { mutableStateOf((selectedProd?.warrantyMonths?.takeIf { it > 0L } ?: 12L).toString()) }

        AlertDialog(
            onDismissRequest = { showWarrantyDialog = false },
            title = { Text("Issue Digital Warranty") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Product: ${selectedProd?.name ?: "None available"}", style = MaterialTheme.typography.labelMedium)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        posState.products.take(4).forEach { p ->
                            FilterChip(
                                selected = selectedProd?.id == p.id,
                                onClick = {
                                    selectedProd = p
                                    if (p.warrantyMonths > 0L) monthsStr = p.warrantyMonths.toString()
                                },
                                label = { Text(p.name.take(10), maxLines = 1) }
                            )
                        }
                    }
                    OutlinedTextField(value = receiptNum, onValueChange = { receiptNum = it }, label = { Text("Receipt #") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = serialNum, onValueChange = { serialNum = it }, label = { Text("IMEI / Serial Number*") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = customerName, onValueChange = { customerName = it }, label = { Text("Customer Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = monthsStr, onValueChange = { monthsStr = it.filter { ch -> ch.isDigit() } }, label = { Text("Warranty Months") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    enabled = selectedProd != null && serialNum.isNotBlank(),
                    onClick = {
                        val prod = selectedProd ?: return@Button
                        val saleId = posState.sales.firstOrNull { it.receiptNumber == receiptNum }?.id ?: ""
                        engineDelegate.issueWarranty(
                            product = prod,
                            receiptNumber = receiptNum.trim(),
                            saleId = saleId,
                            customerName = customerName.trim(),
                            serialNumber = serialNum.trim(),
                            months = monthsStr.toLongOrNull()?.coerceAtLeast(1L) ?: 12L
                        )
                        showWarrantyDialog = false
                    }
                ) { Text("Issue") }
            },
            dismissButton = {
                TextButton(onClick = { showWarrantyDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showIdentityScanner) {
        BarcodeScannerDialog(
            title = "Scan Receipt / Product QR",
            products = posState.products,
            sales = posState.sales,
            currency = currency,
            onBarcodeDetected = { raw ->
                showIdentityScanner = false
                runVerify(raw)
            },
            onScanResult = { result ->
                showIdentityScanner = false
                runVerify(result.rawValue)
            },
            onDismiss = { showIdentityScanner = false }
        )
    }
}

internal fun PosUiState.canAccessCommandRoute(route: String): Boolean {
    val base = route.substringBefore(':').uppercase()
    return when (base) {
        "PLATFORM_ADMIN" -> isPlatformAdmin
        "POS", "SCAN_CHECKOUT", "BARCODE_CHECKOUT" -> hasPermission(PosPermission.CREATE_SALES)
        "FINANCE" -> hasPermission(PosPermission.ACCESS_FINANCIALS)
        "TREASURY" -> hasPermission(PosPermission.ACCESS_FINANCIALS) || hasPermission(PosPermission.VIEW_REPORTS)
        "REPORTS" -> hasPermission(PosPermission.VIEW_REPORTS)
        "PULSE_STUDIO", "INTELLIGENCE" -> hasPermission(PosPermission.VIEW_INTELLIGENCE)
        "DIGITAL_TWIN" -> hasPermission(PosPermission.RUN_SIMULATIONS) || hasPermission(PosPermission.VIEW_INTELLIGENCE)
        "PROFIT_PROTECTION" ->
            hasPermission(PosPermission.MANAGE_RISK_ALERTS) || hasPermission(PosPermission.VIEW_INTELLIGENCE)
        "CRM_SUPPLY" ->
            hasPermission(PosPermission.VIEW_SALES) ||
                hasPermission(PosPermission.ACCESS_FINANCIALS) ||
                hasPermission(PosPermission.MANAGE_INVENTORY)
        "INVENTORY", "ITEMS" -> hasPermission(PosPermission.MANAGE_INVENTORY)
        "SETTINGS" -> hasPermission(PosPermission.MANAGE_SETTINGS)
        "HR_PAYROLL" ->
            hasPermission(PosPermission.MANAGE_EMPLOYEES) ||
                hasPermission(PosPermission.MANAGE_ACCOUNTING) ||
                hasPermission(PosPermission.ACCESS_FINANCIALS) ||
                hasPermission(PosPermission.MANAGE_SETTINGS)
        "FIXED_ASSETS" ->
            hasPermission(PosPermission.MANAGE_INVENTORY) ||
                hasPermission(PosPermission.MANAGE_ACCOUNTING) ||
                hasPermission(PosPermission.MANAGE_SETTINGS)
        "FLEET_PROJECTS", "OPERATIONS_HUB" ->
            hasPermission(PosPermission.MANAGE_PRODUCTION) ||
                hasPermission(PosPermission.MANAGE_INVENTORY) ||
                hasPermission(PosPermission.MANAGE_SETTINGS)
        "AUTOMATION" -> hasPermission(PosPermission.MANAGE_MARKETPLACE)
        "COMMAND_CENTER" -> hasPermission(PosPermission.USE_COMMAND_CENTER)
        "QHSE_CENTER" -> hasPermission(PosPermission.VIEW_QHSE) ||
            hasPermission(PosPermission.REPORT_QHSE) ||
            hasPermission(PosPermission.MANAGE_QHSE)
        "UNIVERSAL_TRUST", "TRUST", "KYC", "KYB", "COMPLIANCE" ->
            hasPermission(PosPermission.TRUST_VIEW) ||
                hasPermission(PosPermission.TRUST_SUBMIT_KYC) ||
                hasPermission(PosPermission.TRUST_SUBMIT_KYB)
        "OMNIA_ACTION_CENTER", "ACTION_CENTER", "OMNIA" ->
            isPlatformAdmin ||
                hasPermission(PosPermission.VIEW_SALES) ||
                hasPermission(PosPermission.CREATE_SALES) ||
                hasPermission(PosPermission.MANAGE_INVENTORY) ||
                hasPermission(PosPermission.ACCESS_FINANCIALS) ||
                hasPermission(PosPermission.MANAGE_SETTINGS)
        "SMS_CENTER", "SMS", "UPESI_SMS", "UPESI" ->
            hasPermission(PosPermission.SMS_VIEW) ||
                hasPermission(PosPermission.SMS_SEND) ||
                hasPermission(PosPermission.SMS_MANAGE_SETTINGS)
        "FIMIPAY_HUB", "FIMIPAY", "PAYMENTS:FIMIPAY" ->
            hasPermission(PosPermission.FIMIPAY_VIEW) ||
                hasPermission(PosPermission.FIMIPAY_INITIATE_PAYMENT) ||
                hasPermission(PosPermission.FIMIPAY_MANAGE_SETTINGS)
        else -> false
    }
}

internal fun PosUiState.canSearchProducts(): Boolean =
    hasPermission(PosPermission.CREATE_SALES)

internal fun PosUiState.canSearchSales(): Boolean =
    hasPermission(PosPermission.VIEW_SALES)

internal fun PosUiState.canSearchCustomers(): Boolean =
    hasPermission(PosPermission.VIEW_SALES) || hasPermission(PosPermission.ACCESS_FINANCIALS)

internal fun PosUiState.canSearchSuppliers(): Boolean =
    hasPermission(PosPermission.ACCESS_FINANCIALS) || hasPermission(PosPermission.MANAGE_INVENTORY)

internal fun PosUiState.canSearchRiskAlerts(): Boolean =
    hasPermission(PosPermission.VIEW_INTELLIGENCE) || hasPermission(PosPermission.MANAGE_RISK_ALERTS)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GlobalCommandSearchDialog(
    posState: PosUiState,
    engineState: EngineUiState,
    onJumpToRoute: (String) -> Unit,
    onAddProductToCart: (Product) -> Unit,
    onOpenScanner: () -> Unit = {},
    onShowReceipt: (Sale) -> Unit = {},
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val posColors = LocalPosColors.current
    val currency = posState.activeBusiness?.currency ?: "TZS"
    val isSw = posState.language == "sw"
    val canCreateSales = posState.canSearchProducts()
    val canViewSales = posState.canSearchSales()
    val canViewFinancials = posState.hasPermission(PosPermission.ACCESS_FINANCIALS)
    val canViewCustomers = posState.canSearchCustomers()
    val canViewSuppliers = posState.canSearchSuppliers()
    val canViewRiskAlerts = posState.canSearchRiskAlerts()

    val quickCommands = remember(isSw, posState.isPlatformAdmin) {
        buildList {
            if (posState.isPlatformAdmin) {
                add(Triple(if (isSw) "Utawala Mkuu (Admin)" else "Admin Console", "PLATFORM_ADMIN", true))
            }
            add(Triple(if (isSw) "POS Mauzo" else "POS (F8)", "POS", true))
            add(Triple(if (isSw) "Moduli & Mipangilio" else "Modules & Settings", "SETTINGS:MODULES", true))
            add(Triple(if (isSw) "Hazina 30d" else "Treasury 30d", "TREASURY", true))
            add(Triple(if (isSw) "Malengo 7×4" else "Pulse Studio", "PULSE_STUDIO", true))
            add(Triple(if (isSw) "Mishahara & HR" else "HR & Payroll", "HR_PAYROLL", false))
            add(Triple(if (isSw) "Mali za Kudumu" else "Fixed Assets", "FIXED_ASSETS", false))
            add(Triple(if (isSw) "Magari & Miradi" else "Fleet & Projects", "FLEET_PROJECTS", false))
            add(Triple(if (isSw) "Uzalishaji & QC" else "BOM & QC Hub", "OPERATIONS_HUB", false))
            add(Triple(if (isSw) "Matumizi" else "Expenses (F7)", "FINANCE:EXPENSES", false))
            add(Triple(if (isSw) "Pande/Madeni" else "Parties (F6)", "CRM_SUPPLY", false))
            add(Triple(if (isSw) "Kitabu cha Siku" else "Day Book", "REPORTS:DAY_BOOK", false))
            add(Triple(if (isSw) "Faida/Hasara" else "P&L", "REPORTS:PROFIT_AND_LOSS", false))
            add(Triple(if (isSw) "Mizania" else "Balance Sheet", "REPORTS:BALANCE_SHEET", false))
            add(Triple(if (isSw) "Trial Balance" else "Trial Balance", "REPORTS:TRIAL_BALANCE", false))
            add(Triple(if (isSw) "VAT Return" else "VAT Return", "REPORTS:VAT_TAX_SUMMARY", false))
            add(Triple(if (isSw) "Madeni Bili" else "Bills Due", "REPORTS:BILLS_OUTSTANDING", false))
            add(Triple(if (isSw) "Stoo" else "Stock Summary", "REPORTS:STOCK_VALUATION", false))
            add(Triple(if (isSw) "Universal Trust KYC/KYB" else "Universal Trust (KYC/KYB)", "UNIVERSAL_TRUST", false))
            add(Triple(if (isSw) "Kituo cha Vitendo (Omnia)" else "Action Center (Omnia)", "OMNIA_ACTION_CENTER", false))
            add(Triple(if (isSw) "Kituo cha SMS (UPESI)" else "UPESI SMS Center", "SMS_CENTER", false))
            add(Triple(if (isSw) "FimiPay Malipo" else "FimiPay Gateway", "FIMIPAY_HUB", false))
        }
    }

    val accessibleCommands = quickCommands.filter { posState.canAccessCommandRoute(it.second) }
    val matchedCommands = if (query.isBlank()) {
        accessibleCommands.take(8)
    } else {
        accessibleCommands.filter { it.first.contains(query, true) || it.second.contains(query, true) }
    }
    val matchedProducts = if (canCreateSales) posState.products.filter {
        query.isBlank() || it.name.contains(query, true) || it.sku.contains(query, true) || it.barcode.contains(query, true)
    }.take(4) else emptyList()
    val matchedSales = if (canViewSales) posState.sales.filter {
        query.isBlank() || it.receiptNumber.contains(query, true) || it.customerName.contains(query, true)
    }.take(4) else emptyList()
    val matchedCustomers = if (canViewCustomers) posState.customers.filter {
        query.isBlank() || it.name.contains(query, true) || it.phone.contains(query, true)
    }.take(4) else emptyList()
    val matchedSuppliers = if (canViewSuppliers) posState.suppliers.filter {
        query.isNotBlank() && (it.name.contains(query, true) || it.phone.contains(query, true))
    }.take(3) else emptyList()
    val matchedAlerts = if (canViewRiskAlerts) engineState.evaluatedRiskAlerts.filter {
        query.isBlank() || it.title.contains(query, true) || it.explanation.contains(query, true)
    }.take(3) else emptyList()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Search, contentDescription = null, tint = posColors.accentBlue)
                    Text(if (isSw) "Nenda Popote (Go To)" else "Go-To Command Palette")
                }
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenScanner()
                    },
                    modifier = Modifier.testTag("global_search_scan_button")
                ) {
                    Icon(Icons.Filled.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isSw) "Skena QR" else "Scan QR")
                }
            }
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = {
                        Text(
                            if (isSw) "Tafuta bidhaa, risiti, wateja, VAT, P&L..." else "Jump to Day Book, VAT, products, receipts, parties..."
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("global_search_input")
                )
                if (matchedCommands.isNotEmpty()) {
                    Text(
                        if (isSw) "Njia za Haraka & Ripoti" else "Instant Jump & Reports",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        matchedCommands.forEach { (label, route, highlighted) ->
                            FilterChip(
                                selected = highlighted,
                                onClick = { onJumpToRoute(route); onDismiss() },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
                if (matchedProducts.isNotEmpty()) {
                    Text(if (isSw) "Bidhaa (+ POS)" else "Products (Tap to add to POS)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    matchedProducts.forEach { p ->
                        Surface(
                            onClick = { onAddProductToCart(p); onJumpToRoute("POS"); onDismiss() },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${p.name} (${p.sku})", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                Text(MoneyFormatter.format(p.sellingPriceMinor, currency), style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                if (matchedSales.isNotEmpty()) {
                    Text(if (isSw) "Risiti (Bonyeza kuona)" else "Receipts (Tap to preview)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    matchedSales.forEach { s ->
                        Surface(
                            onClick = {
                                onShowReceipt(s)
                                onDismiss()
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${s.receiptNumber} • ${s.customerName.ifBlank { "Walk-in" }}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                Text(MoneyFormatter.format(s.totalMinor, currency), style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                if (matchedCustomers.isNotEmpty()) {
                    Text(if (isSw) "Wateja" else "Customers", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    matchedCustomers.forEach { c ->
                        Surface(
                            onClick = {
                                onJumpToRoute(
                                    if (canViewFinancials && c.outstandingBalanceMinor > 0L) "TREASURY" else "CRM_SUPPLY"
                                )
                                onDismiss()
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${c.name} ${if (c.phone.isNotBlank()) "(${c.phone})" else ""}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                if (canViewFinancials) {
                                    Text(
                                        if (c.outstandingBalanceMinor > 0L) MoneyFormatter.format(c.outstandingBalanceMinor, currency) else "OK",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = JetBrainsMonoFamily,
                                        color = if (c.outstandingBalanceMinor > 0L) posColors.warning else posColors.success,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
                if (matchedSuppliers.isNotEmpty()) {
                    Text(if (isSw) "Wasambazaji" else "Suppliers", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    matchedSuppliers.forEach { sup ->
                        Surface(
                            onClick = { onJumpToRoute("CRM_SUPPLY"); onDismiss() },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(sup.name, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                if (canViewFinancials) {
                                    Text(MoneyFormatter.format(sup.outstandingBalanceMinor, currency), style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFamily)
                                }
                            }
                        }
                    }
                }
                if (matchedAlerts.isNotEmpty()) {
                    Text(if (isSw) "Tahadhari za Hatari" else "Risk Alerts", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = posColors.warning)
                    matchedAlerts.forEach { a ->
                        Surface(
                            onClick = { onJumpToRoute("PROFIT_PROTECTION"); onDismiss() },
                            shape = RoundedCornerShape(8.dp),
                            color = posColors.warningContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("${a.severity}: ${a.title}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(8.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(if (isSw) "Funga" else "Close") }
        }
    )
}

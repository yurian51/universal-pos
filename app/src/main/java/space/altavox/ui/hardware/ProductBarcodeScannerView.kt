package space.altavox.ui.hardware

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import space.altavox.domain.engines.ParsedScannedCode
import space.altavox.domain.engines.ScannedCodeKind
import space.altavox.domain.engines.ScannedCodeParser
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.Product
import space.altavox.domain.model.Sale
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

data class BarcodeScanResult(
    val rawValue: String,
    val formatLabel: String,
    val matchedProduct: Product? = null,
    val matchedLocalProduct: space.altavox.data.local.Product? = null,
    val matchedSale: Sale? = null,
    val parsedCode: ParsedScannedCode = ScannedCodeParser.parse(rawValue),
    val isContinuousScan: Boolean = false
)

internal fun resolveBarcodeScanResult(
    rawValue: String,
    formatLabel: String,
    products: List<Product>,
    localProducts: List<space.altavox.data.local.Product> = emptyList(),
    sales: List<Sale> = emptyList(),
    isContinuousScan: Boolean = false
): BarcodeScanResult {
    val parsed = ScannedCodeParser.parse(rawValue)
    val lookupBarcode = parsed.barcode.ifBlank { rawValue }
    val lookupSku = parsed.sku.ifBlank { lookupBarcode }
    val matchedProduct = products.firstOrNull { p ->
        p.barcode.equals(rawValue, ignoreCase = true) ||
            p.sku.equals(rawValue, ignoreCase = true) ||
            (lookupBarcode.isNotBlank() && (p.barcode.equals(lookupBarcode, ignoreCase = true) || p.sku.equals(lookupBarcode, ignoreCase = true))) ||
            (lookupSku.isNotBlank() && (p.sku.equals(lookupSku, ignoreCase = true) || p.barcode.equals(lookupSku, ignoreCase = true))) ||
            (parsed.serialNumber.isNotBlank() && p.serialNumber.equals(parsed.serialNumber, ignoreCase = true))
    }
    val matchedLocal = localProducts.firstOrNull { lp ->
        lp.barcode.equals(rawValue, ignoreCase = true) ||
            (lp.sku.isNotBlank() && lp.sku.equals(rawValue, ignoreCase = true)) ||
            (lookupBarcode.isNotBlank() && (lp.barcode.equals(lookupBarcode, ignoreCase = true) || lp.sku.equals(lookupBarcode, ignoreCase = true))) ||
            (lookupSku.isNotBlank() && (lp.barcode.equals(lookupSku, ignoreCase = true) || lp.sku.equals(lookupSku, ignoreCase = true)))
    }
    val matchedSale = if (parsed.kind == ScannedCodeKind.RECEIPT_QR) {
        val recNo = parsed.receiptNumber
        sales.firstOrNull { s ->
            (recNo.isNotBlank() && (s.receiptNumber.equals(recNo, ignoreCase = true) || s.id == recNo)) ||
                s.receiptNumber.equals(rawValue, ignoreCase = true)
        }
    } else {
        null
    }
    return BarcodeScanResult(
        rawValue = rawValue,
        formatLabel = formatLabel,
        matchedProduct = matchedProduct,
        matchedLocalProduct = matchedLocal,
        matchedSale = matchedSale,
        parsedCode = parsed,
        isContinuousScan = isContinuousScan
    )
}

/**
 * Reusable Jetpack Compose view powered by CameraX and Google ML Kit Barcode Scanning.
 * Supports retail product barcodes (EAN-13, EAN-8, UPC-A, UPC-E, Code 128, Code 39, ITF, etc.)
 * and 2D codes (QR, Data Matrix, PDF417, Aztec), torch control, tap-to-focus, continuous mode,
 * live catalog matching, and a manual/USB-wedge fallback input.
 */
@OptIn(ExperimentalGetImage::class)
@Composable
fun ProductBarcodeScannerView(
    modifier: Modifier = Modifier,
    products: List<Product> = emptyList(),
    localProducts: List<space.altavox.data.local.Product> = emptyList(),
    sales: List<Sale> = emptyList(),
    currency: String = "TZS",
    allowContinuousMode: Boolean = false,
    initialContinuousMode: Boolean = false,
    autoRequestPermission: Boolean = false,
    onBarcodeScanned: (BarcodeScanResult) -> Unit,
    onManualSubmit: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val isInspectionMode = LocalInspectionMode.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val posColors = LocalPosColors.current
    val latestOnScanned by rememberUpdatedState(onBarcodeScanned)
    val latestProducts by rememberUpdatedState(products)
    val latestLocalProducts by rememberUpdatedState(localProducts)
    val latestSales by rememberUpdatedState(sales)

    var hasCameraPermission by remember {
        mutableStateOf(hasCameraPermission(context))
    }
    var continuousMode by remember(initialContinuousMode) { mutableStateOf(initialContinuousMode) }
    var torchEnabled by remember { mutableStateOf(false) }
    var hasFlashUnit by remember { mutableStateOf(false) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var scannerError by remember { mutableStateOf<String?>(null) }
    var manualCode by remember { mutableStateOf("") }
    var lastScanResult by remember { mutableStateOf<BarcodeScanResult?>(null) }
    var lastScanElapsedMs by remember { mutableLongStateOf(0L) }
    var lastScannedRaw by remember { mutableStateOf("") }

    val singleScanConsumed = remember { AtomicBoolean(false) }
    val continuousModeState by rememberUpdatedState(continuousMode)

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(autoRequestPermission) {
        if (autoRequestPermission && !hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val scannerOptions = remember {
        BarcodeScannerOptions.Builder()
            .setBarcodeFormats(
                Barcode.FORMAT_EAN_13,
                Barcode.FORMAT_EAN_8,
                Barcode.FORMAT_UPC_A,
                Barcode.FORMAT_UPC_E,
                Barcode.FORMAT_CODE_128,
                Barcode.FORMAT_CODE_39,
                Barcode.FORMAT_CODE_93,
                Barcode.FORMAT_CODABAR,
                Barcode.FORMAT_ITF,
                Barcode.FORMAT_QR_CODE,
                Barcode.FORMAT_DATA_MATRIX,
                Barcode.FORMAT_AZTEC,
                Barcode.FORMAT_PDF417
            )
            .build()
    }
    val barcodeScanner = remember(scannerOptions) { runCatching { BarcodeScanning.getClient(scannerOptions) }.getOrNull() }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val scanner = barcodeScanner
            if (scanner == null) {
                scannerError = "Barcode scanner engine is unavailable; use manual code entry."
            } else {
                analysisExecutor.execute {
                    val tempFile = java.io.File(context.applicationContext.cacheDir, "scan_${System.nanoTime()}.tmp")
                    var decoded: android.graphics.Bitmap? = null
                    var upright: android.graphics.Bitmap? = null
                    try {
                        space.altavox.data.catalog.CatalogImageProcessor.copyUriToTempFile(context.applicationContext, uri, tempFile)
                        space.altavox.data.catalog.CatalogImageProcessor.inspectImageBytes(tempFile)
                        val exif = space.altavox.data.catalog.CatalogImageProcessor.readExifOrientation(tempFile)
                        decoded = space.altavox.data.catalog.CatalogImageProcessor.decodeSampledBitmap(tempFile, 1600)
                            ?: throw IllegalStateException("Selected image could not be decoded.")
                        upright = space.altavox.data.catalog.CatalogImageProcessor.applyExifOrientation(decoded, exif)
                        val inputImage = InputImage.fromBitmap(upright, 0)
                        scanner.process(inputImage)
                            .addOnSuccessListener(mainExecutor) { barcodes ->
                                val detected = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }
                                val raw = detected?.rawValue?.trim().orEmpty()
                                if (raw.isNotEmpty()) {
                                    scannerError = null
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    val scanResult = resolveBarcodeScanResult(
                                        rawValue = raw,
                                        formatLabel = barcodeFormatLabel(detected?.format ?: Barcode.FORMAT_UNKNOWN),
                                        products = latestProducts,
                                        localProducts = latestLocalProducts,
                                        sales = latestSales,
                                        isContinuousScan = continuousModeState
                                    )
                                    lastScanResult = scanResult
                                    latestOnScanned(scanResult)
                                } else {
                                    scannerError = "No QR code or barcode detected in selected image."
                                }
                            }
                            .addOnFailureListener(mainExecutor) { err ->
                                scannerError = err.localizedMessage ?: "Failed to decode image QR/barcode."
                            }
                            .addOnCompleteListener {
                                if (upright != null && upright !== decoded && !upright.isRecycled) upright.recycle()
                                if (decoded != null && !decoded.isRecycled) decoded.recycle()
                                tempFile.delete()
                            }
                    } catch (err: Exception) {
                        if (upright != null && upright !== decoded && !upright.isRecycled) upright.recycle()
                        if (decoded != null && !decoded.isRecycled) decoded.recycle()
                        tempFile.delete()
                        mainExecutor.execute {
                            scannerError = err.localizedMessage ?: "Unable to read selected image."
                        }
                    }
                }
            }
        }
    }

    DisposableEffect(lifecycleOwner, boundCamera) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                torchEnabled = false
                runCatching { boundCamera?.cameraControl?.enableTorch(false) }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(barcodeScanner, analysisExecutor) {
        onDispose {
            runCatching { cameraProvider?.unbindAll() }
            runCatching { barcodeScanner?.close() }
            analysisExecutor.shutdown()
        }
    }

    LaunchedEffect(torchEnabled, boundCamera) {
        if (hasFlashUnit) {
            runCatching { boundCamera?.cameraControl?.enableTorch(torchEnabled) }
        }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isInspectionMode) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "CameraX Barcode Preview (Live on device)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else if (hasCameraPermission) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(270.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black)
                    .pointerInput(boundCamera, previewViewRef) {
                        detectTapGestures { offset ->
                            val pv = previewViewRef ?: return@detectTapGestures
                            val cam = boundCamera ?: return@detectTapGestures
                            val point = pv.meteringPointFactory.createPoint(offset.x, offset.y)
                            val action = FocusMeteringAction.Builder(
                                point,
                                FocusMeteringAction.FLAG_AF
                            ).build()
                            runCatching { cam.cameraControl.startFocusAndMetering(action) }
                        }
                    }
                    .testTag("mlkit_barcode_camera_preview")
            ) {
                AndroidView(
                    factory = { ctx ->
                        val previewView = PreviewView(ctx).apply {
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                        }
                        previewViewRef = previewView
                        previewView.post {
                            val providerFuture = ProcessCameraProvider.getInstance(ctx)
                            providerFuture.addListener({
                                runCatching {
                                    val provider = providerFuture.get()
                                    cameraProvider = provider
                                    val preview = Preview.Builder().build().also {
                                        it.surfaceProvider = previewView.surfaceProvider
                                    }
                                    val analysis = ImageAnalysis.Builder()
                                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                        .build()
                                    analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                                        val mediaImage = imageProxy.image
                                        if (mediaImage == null) {
                                            imageProxy.close()
                                            return@setAnalyzer
                                        }
                                        if (!continuousModeState && singleScanConsumed.get()) {
                                            imageProxy.close()
                                            return@setAnalyzer
                                        }
                                        val scanner = barcodeScanner
                                        if (scanner == null) {
                                            imageProxy.close()
                                            return@setAnalyzer
                                        }
                                        val input = InputImage.fromMediaImage(
                                            mediaImage,
                                            imageProxy.imageInfo.rotationDegrees
                                        )
                                        scanner.process(input)
                                            .addOnSuccessListener(mainExecutor) { barcodes ->
                                                val barcode = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }
                                                val raw = barcode?.rawValue?.trim().orEmpty()
                                                if (raw.isNotEmpty()) {
                                                    val now = SystemClock.elapsedRealtime()
                                                    val isDuplicateCooldown =
                                                        raw == lastScannedRaw && (now - lastScanElapsedMs) < 1000L
                                                    if (continuousModeState) {
                                                        if (!isDuplicateCooldown) {
                                                            lastScannedRaw = raw
                                                            lastScanElapsedMs = now
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            val scanResult = resolveBarcodeScanResult(
                                                                rawValue = raw,
                                                                formatLabel = barcodeFormatLabel(barcode?.format ?: Barcode.FORMAT_UNKNOWN),
                                                                products = latestProducts,
                                                                localProducts = latestLocalProducts,
                                                                sales = latestSales,
                                                                isContinuousScan = true
                                                            )
                                                            lastScanResult = scanResult
                                                            latestOnScanned(scanResult)
                                                        }
                                                    } else if (singleScanConsumed.compareAndSet(false, true)) {
                                                        lastScannedRaw = raw
                                                        lastScanElapsedMs = now
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        val scanResult = resolveBarcodeScanResult(
                                                            rawValue = raw,
                                                            formatLabel = barcodeFormatLabel(barcode?.format ?: Barcode.FORMAT_UNKNOWN),
                                                            products = latestProducts,
                                                            localProducts = latestLocalProducts,
                                                            sales = latestSales,
                                                            isContinuousScan = false
                                                        )
                                                        lastScanResult = scanResult
                                                        latestOnScanned(scanResult)
                                                    }
                                                }
                                            }
                                            .addOnFailureListener(mainExecutor) { err ->
                                                scannerError = err.localizedMessage ?: "Barcode detection error."
                                            }
                                            .addOnCompleteListener {
                                                imageProxy.close()
                                            }
                                    }

                                    val cameraSelector = when {
                                        provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
                                        provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
                                        else -> throw IllegalStateException("No camera hardware available on this device.")
                                    }
                                    provider.unbindAll()
                                    val camera = provider.bindToLifecycle(
                                        lifecycleOwner,
                                        cameraSelector,
                                        preview,
                                        analysis
                                    )
                                    boundCamera = camera
                                    hasFlashUnit = camera.cameraInfo.hasFlashUnit()
                                    scannerError = null
                                }.onFailure { err ->
                                    scannerError = err.localizedMessage
                                        ?: "Camera initialization unavailable on this device."
                                }
                            }, mainExecutor)
                        }
                        previewView
                    },
                    modifier = Modifier.fillMaxSize()
                )

                ScannerReticleOverlay(
                    isDetected = lastScanResult != null,
                    accentColor = posColors.accentBlue,
                    successColor = posColors.success,
                    modifier = Modifier.fillMaxSize()
                )

                // Top status & torch controls
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.Black.copy(alpha = 0.62f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.QrCodeScanner,
                                contentDescription = null,
                                tint = posColors.accentBlue,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (continuousMode) "ML Kit • Multi-Scan" else "ML Kit Barcode",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    if (hasFlashUnit) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.62f)
                        ) {
                            IconButton(
                                onClick = { torchEnabled = !torchEnabled },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("scanner_torch_button")
                            ) {
                                Icon(
                                    imageVector = if (torchEnabled) Icons.Filled.FlashOn else Icons.Filled.FlashOff,
                                    contentDescription = if (torchEnabled) "Turn off flashlight" else "Turn on flashlight",
                                    tint = if (torchEnabled) posColors.warning else Color.White
                                )
                            }
                        }
                    }
                }

                // Bottom guidance pill
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp)
                ) {
                    Text(
                        text = "Align barcode inside frame • Tap preview to focus",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.92f),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }
        } else {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.Start
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CameraAlt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Camera Access Required",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = "Grant camera permission to scan EAN, UPC, Code 128, and QR product barcodes with ML Kit, or enter a barcode manually below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("grant_camera_permission_button")
                    ) {
                        Text("Grant Camera Permission")
                    }
                }
            }
        }

        if (allowContinuousMode && hasCameraPermission) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (continuousMode) {
                        "Continuous scan adds each product without closing"
                    } else {
                        "Single scan closes automatically on detection"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = posColors.mutedText,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                FilterChip(
                    selected = continuousMode,
                    onClick = {
                        continuousMode = !continuousMode
                        singleScanConsumed.set(false)
                    },
                    label = { Text("Multi-Scan") },
                    modifier = Modifier.testTag("scanner_continuous_toggle")
                )
            }
        }

        // Action row: Pick QR/Barcode image from gallery (zero-permission Photo Picker)
        OutlinedButton(
            onClick = {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("scanner_pick_image_button")
        ) {
            Icon(
                imageVector = Icons.Filled.PhotoLibrary,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text("Scan QR / Barcode from Image")
        }

        AnimatedVisibility(
            visible = lastScanResult != null,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            lastScanResult?.let { result ->
                val isMatch = result.matchedProduct != null || result.matchedLocalProduct != null || result.matchedSale != null
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isMatch) posColors.successContainer else posColors.accentBlueContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("scanner_last_result_card")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = when {
                                result.matchedSale != null -> Icons.Filled.Receipt
                                isMatch -> Icons.Filled.CheckCircle
                                else -> Icons.Filled.Inventory2
                            },
                            contentDescription = null,
                            tint = if (isMatch) posColors.success else posColors.accentBlue
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = result.rawValue,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f)
                                ) {
                                    Text(
                                        text = result.formatLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            if (result.matchedProduct != null) {
                                val p = result.matchedProduct
                                Text(
                                    text = "${p.name} • ${MoneyFormatter.format(p.sellingPriceMinor, currency)} • Stock: ${p.stockQty}",
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else if (result.matchedSale != null) {
                                val s = result.matchedSale
                                Text(
                                    text = "Receipt ${s.receiptNumber} • ${MoneyFormatter.format(s.totalMinor, currency)} (${s.status})",
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else if (result.matchedLocalProduct != null) {
                                val lp = result.matchedLocalProduct
                                Text(
                                    text = "${lp.name} • ${String.format("%.2f", lp.price)} • Stock: ${lp.stockQuantity}",
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else {
                                Text(
                                    text = result.parsedCode.summaryLabel.ifBlank { "Code captured" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = posColors.mutedText,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        scannerError?.let { err ->
            Surface(
                color = posColors.dangerContainer,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = posColors.danger,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = manualCode,
                onValueChange = { rawInput ->
                    if (rawInput.contains('\n') || rawInput.contains('\r')) {
                        val trimmed = rawInput.replace("\r", "").replace("\n", "").trim()
                        if (trimmed.isNotEmpty()) {
                            if (onManualSubmit != null) {
                                onManualSubmit(trimmed)
                            } else {
                                val scanResult = resolveBarcodeScanResult(
                                    rawValue = trimmed,
                                    formatLabel = "HID_WEDGE",
                                    products = latestProducts,
                                    localProducts = latestLocalProducts,
                                    sales = latestSales,
                                    isContinuousScan = continuousModeState
                                )
                                lastScanResult = scanResult
                                latestOnScanned(scanResult)
                            }
                        }
                        manualCode = ""
                    } else {
                        manualCode = rawInput
                    }
                },
                label = { Text("Or enter / USB-scan barcode") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = {
                        val trimmed = manualCode.trim()
                        if (trimmed.isNotEmpty()) {
                            if (onManualSubmit != null) {
                                onManualSubmit(trimmed)
                            } else {
                                val scanResult = resolveBarcodeScanResult(
                                    rawValue = trimmed,
                                    formatLabel = "MANUAL",
                                    products = latestProducts,
                                    localProducts = latestLocalProducts,
                                    sales = latestSales,
                                    isContinuousScan = continuousModeState
                                )
                                lastScanResult = scanResult
                                latestOnScanned(scanResult)
                            }
                            manualCode = ""
                        }
                    }
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("manual_barcode_dialog_input")
            )
            Button(
                enabled = manualCode.isNotBlank(),
                onClick = {
                    val trimmed = manualCode.trim()
                    if (trimmed.isNotEmpty()) {
                        if (onManualSubmit != null) {
                            onManualSubmit(trimmed)
                        } else {
                            val scanResult = resolveBarcodeScanResult(
                                rawValue = trimmed,
                                formatLabel = "MANUAL",
                                products = latestProducts,
                                localProducts = latestLocalProducts,
                                sales = latestSales,
                                isContinuousScan = continuousModeState
                            )
                            lastScanResult = scanResult
                            latestOnScanned(scanResult)
                        }
                        manualCode = ""
                    }
                },
                modifier = Modifier
                    .height(52.dp)
                    .testTag("use_manual_barcode_button")
            ) {
                Text("Use")
            }
        }
    }
}

@Composable
private fun ScannerReticleOverlay(
    isDetected: Boolean,
    accentColor: Color,
    successColor: Color,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "barcode_scan_line")
    val sweepProgress by infiniteTransition.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scan_line_y"
    )
    val bracketColor = if (isDetected) successColor else accentColor

    Canvas(
        modifier = modifier.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    ) {
        val frameWidth = size.width * 0.78f
        val frameHeight = size.height * 0.50f
        val left = (size.width - frameWidth) / 2f
        val top = (size.height - frameHeight) / 2f
        val right = left + frameWidth
        val bottom = top + frameHeight
        val cornerRadius = 18.dp.toPx()

        // Dimmed surround
        drawRect(color = Color.Black.copy(alpha = 0.45f))

        // Clear viewfinder cutout
        drawRoundRect(
            color = Color.Transparent,
            topLeft = Offset(left, top),
            size = Size(frameWidth, frameHeight),
            cornerRadius = CornerRadius(cornerRadius, cornerRadius),
            blendMode = BlendMode.Clear
        )

        // Subtle inner border
        drawRoundRect(
            color = Color.White.copy(alpha = 0.25f),
            topLeft = Offset(left, top),
            size = Size(frameWidth, frameHeight),
            cornerRadius = CornerRadius(cornerRadius, cornerRadius),
            style = Stroke(width = 1.dp.toPx())
        )

        // Corner brackets
        val bracketLen = 24.dp.toPx()
        val strokeWidth = 3.5.dp.toPx()

        // Top-left
        drawLine(bracketColor, Offset(left, top + bracketLen), Offset(left, top), strokeWidth, StrokeCap.Round)
        drawLine(bracketColor, Offset(left, top), Offset(left + bracketLen, top), strokeWidth, StrokeCap.Round)
        // Top-right
        drawLine(bracketColor, Offset(right - bracketLen, top), Offset(right, top), strokeWidth, StrokeCap.Round)
        drawLine(bracketColor, Offset(right, top), Offset(right, top + bracketLen), strokeWidth, StrokeCap.Round)
        // Bottom-left
        drawLine(bracketColor, Offset(left, bottom - bracketLen), Offset(left, bottom), strokeWidth, StrokeCap.Round)
        drawLine(bracketColor, Offset(left, bottom), Offset(left + bracketLen, bottom), strokeWidth, StrokeCap.Round)
        // Bottom-right
        drawLine(bracketColor, Offset(right - bracketLen, bottom), Offset(right, bottom), strokeWidth, StrokeCap.Round)
        drawLine(bracketColor, Offset(right, bottom - bracketLen), Offset(right, bottom), strokeWidth, StrokeCap.Round)

        // Animated laser line
        val laserY = top + (frameHeight * sweepProgress)
        drawLine(
            color = bracketColor.copy(alpha = 0.85f),
            start = Offset(left + 12.dp.toPx(), laserY),
            end = Offset(right - 12.dp.toPx(), laserY),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

fun barcodeFormatLabel(format: Int): String = when (format) {
    Barcode.FORMAT_EAN_13 -> "EAN-13"
    Barcode.FORMAT_EAN_8 -> "EAN-8"
    Barcode.FORMAT_UPC_A -> "UPC-A"
    Barcode.FORMAT_UPC_E -> "UPC-E"
    Barcode.FORMAT_CODE_128 -> "Code 128"
    Barcode.FORMAT_CODE_39 -> "Code 39"
    Barcode.FORMAT_CODE_93 -> "Code 93"
    Barcode.FORMAT_CODABAR -> "Codabar"
    Barcode.FORMAT_ITF -> "ITF"
    Barcode.FORMAT_QR_CODE -> "QR Code"
    Barcode.FORMAT_DATA_MATRIX -> "Data Matrix"
    Barcode.FORMAT_AZTEC -> "Aztec"
    Barcode.FORMAT_PDF417 -> "PDF417"
    else -> "Barcode"
}

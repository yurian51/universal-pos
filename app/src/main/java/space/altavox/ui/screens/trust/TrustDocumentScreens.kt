package space.altavox.ui.screens.trust

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import space.altavox.domain.trust.TrustCaseType
import space.altavox.domain.trust.TrustDocumentCategory
import space.altavox.domain.trust.TrustDocumentType
import space.altavox.domain.trust.TrustVerificationStatus
import space.altavox.ui.PosUiState
import space.altavox.ui.theme.LocalPosColors
import java.io.File
import java.util.UUID

@Composable
fun IdentityDocumentScreen(
    posState: PosUiState,
    trustState: UniversalTrustUiState,
    onOpenCapture: () -> Unit
) {
    val isSw = posState.language == "sw"
    val posColors = LocalPosColors.current

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("identity_document_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (isSw) "Kabati Salama la Nyaraka (Encrypted Vault)" else "Encrypted Document Vault",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (isSw) "Kila faili imesimbwa kwa AES-256-GCM na kufungwa na SHA-256."
                        else "Every file is magic-byte validated, hashed (SHA-256), and encrypted locally with AES-256-GCM.",
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                }
                Button(
                    onClick = onOpenCapture,
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("id_docs_add_button")
                ) {
                    Text(if (isSw) "+ Pakia" else "+ Upload")
                }
            }
        }

        if (trustState.identityDocuments.isEmpty() && trustState.businessDocuments.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (isSw) "Hakuna nyaraka zilizopakiwa bado." else "No encrypted identity or business documents attached yet.",
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                }
            }
        }

        items(trustState.identityDocuments, key = { it.id }) { doc ->
            val st = TrustVerificationStatus.fromCode(doc.status)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, posColors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.Lock, contentDescription = "Encrypted", tint = posColors.success, modifier = Modifier.padding(end = 2.dp))
                            Text("KYC · ${doc.documentType}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                        }
                        TrustStatusBadge(status = st, isSw = isSw)
                    }
                    Text(
                        "ID: ${doc.documentNumberMasked.ifBlank { "—" }} • ${doc.mimeType} • ${doc.fileSizeBytes / 1024} KiB",
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.mutedText
                    )
                    Text(
                        "SHA-256: ${doc.fileSha256.take(14)}... • Expiry: ${doc.expiryDateIso.ifBlank { "None" }} • ${doc.syncState}",
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.mutedText
                    )
                    if (doc.ocrMismatchCount > 0) {
                        Text(
                            "${doc.ocrMismatchCount} OCR mismatch warning(s) flagged for human review.",
                            style = MaterialTheme.typography.labelSmall,
                            color = posColors.warning
                        )
                    }
                }
            }
        }

        items(trustState.businessDocuments, key = { it.id }) { doc ->
            val st = TrustVerificationStatus.fromCode(doc.status)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, posColors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.Lock, contentDescription = "Encrypted", tint = posColors.success)
                            Text("KYB · ${doc.documentType}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                        }
                        TrustStatusBadge(status = st, isSw = isSw)
                    }
                    Text(
                        "Ref: ${doc.documentNumberMasked.ifBlank { "—" }} • ${doc.mimeType} • ${doc.fileSizeBytes / 1024} KiB",
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.mutedText
                    )
                    Text(
                        "SHA-256: ${doc.fileSha256.take(14)}... • Expiry: ${doc.expiryDateIso.ifBlank { "None" }} • ${doc.syncState}",
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.mutedText
                    )
                }
            }
        }
    }
}

@Composable
fun DocumentCaptureScreen(
    posState: PosUiState,
    trustState: UniversalTrustUiState,
    onAttachDocument: (
        caseId: String,
        caseType: TrustCaseType,
        profileId: String,
        documentType: TrustDocumentType,
        docNum: String,
        expiryIso: String,
        authority: String,
        uri: Uri,
        runOcr: Boolean,
        biometricConsentConfirmed: Boolean
    ) -> Unit
) {
    val isSw = posState.language == "sw"
    val posColors = LocalPosColors.current
    val context = LocalContext.current

    val allCaseOptions = remember(trustState.kycCases, trustState.kybCases) {
        buildList {
            trustState.kycCases.forEach { add(Triple(it.id, TrustCaseType.KYC, it.individualProfileId to "KYC: ${it.subjectDisplayName}")) }
            trustState.kybCases.forEach { add(Triple(it.id, TrustCaseType.KYB, it.businessProfileId to "KYB: ${it.businessDisplayName}")) }
        }
    }
    var selectedIdx by remember(allCaseOptions, trustState.selectedCaseId) {
        val matchIdx = allCaseOptions.indexOfFirst { it.first == trustState.selectedCaseId }.coerceAtLeast(0)
        mutableStateOf(matchIdx)
    }

    var docType by remember { mutableStateOf(TrustDocumentType.NATIONAL_ID) }
    var docNumber by remember { mutableStateOf("") }
    var expiryIso by remember { mutableStateOf("") }
    var authority by remember { mutableStateOf("NIDA / TZ") }
    var runOcr by remember { mutableStateOf(true) }
    var bioConsentConfirmed by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    fun submitPickedUri(uri: Uri) {
        val chosen = allCaseOptions.getOrNull(selectedIdx) ?: return
        onAttachDocument(
            chosen.first,
            chosen.second,
            chosen.third.first,
            docType,
            docNumber,
            expiryIso,
            authority,
            uri,
            runOcr,
            bioConsentConfirmed
        )
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) submitPickedUri(uri)
    }

    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) submitPickedUri(uri)
    }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = pendingCameraUri
        if (ok && uri != null) submitPickedUri(uri)
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            val tmpDir = File(context.cacheDir, "trust_cam").apply { mkdirs() }
            val photoFile = File(tmpDir, "cap-${UUID.randomUUID().toString().take(8)}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("document_capture_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                if (isSw) "Pakia Nyaraka & Uchambuzi wa OCR" else "Document Capture & Assisted OCR",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                if (isSw) "OCR inasaidia kusoma maandishi tu — haithibitishi utambulisho moja kwa moja."
                else "On-device ML Kit OCR assists manual review only; it NEVER auto-verifies a case.",
                style = MaterialTheme.typography.bodySmall,
                color = posColors.warning
            )
        }

        if (allCaseOptions.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = posColors.warningContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (isSw) "Tengeneza kesi ya KYC au KYB kwanza kabla ya kupakia nyaraka."
                        else "Create a KYC or KYB case first before uploading documents.",
                        modifier = Modifier.padding(14.dp),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            return@LazyColumn
        }

        item {
            Text(if (isSw) "Chagua Kesi" else "Select Target Case", style = MaterialTheme.typography.labelMedium)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                allCaseOptions.forEachIndexed { idx, opt ->
                    FilterChip(
                        selected = selectedIdx == idx,
                        onClick = { selectedIdx = idx },
                        label = { Text(opt.third.second, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    )
                }
            }
        }

        item {
            Text(if (isSw) "Aina ya Hati" else "Document Type", style = MaterialTheme.typography.labelMedium)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TrustDocumentType.entries.forEach { dt ->
                    FilterChip(
                        selected = docType == dt,
                        onClick = { docType = dt },
                        label = { Text(dt.label(isSw), style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    )
                }
            }
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = docNumber,
                    onValueChange = { docNumber = it },
                    label = { Text(if (isSw) "Namba ya Hati" else "Document Number") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                OutlinedTextField(
                    value = expiryIso,
                    onValueChange = { expiryIso = it },
                    label = { Text("Expiry (YYYY-MM-DD)") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
            }
        }

        item {
            OutlinedTextField(
                value = authority,
                onValueChange = { authority = it },
                label = { Text(if (isSw) "Mamlaka / Nchi" else "Issuing Authority / Country") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        }

        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    if (isSw) "Tumia ML Kit OCR ya Kifaa" else "Run On-Device ML Kit OCR",
                    style = MaterialTheme.typography.bodySmall
                )
                Switch(
                    checked = runOcr,
                    onCheckedChange = { runOcr = it },
                    modifier = Modifier.minimumInteractiveComponentSize()
                )
            }
        }

        if (docType.category == TrustDocumentCategory.SELFIE_LIVENESS) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = posColors.warningContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = bioConsentConfirmed,
                            onCheckedChange = { bioConsentConfirmed = it },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        )
                        Text(
                            if (isSw) "Nathibitisha ridhaa ya wazi ya mpigwa picha ya uso (inafutika ndani ya siku 30)."
                            else "Confirm explicit biometric consent for selfie capture (30-day minimized retention).",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                            PackageManager.PERMISSION_GRANTED
                        if (granted) {
                            val tmpDir = File(context.cacheDir, "trust_cam").apply { mkdirs() }
                            val photoFile = File(tmpDir, "cap-${UUID.randomUUID().toString().take(8)}.jpg")
                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
                            pendingCameraUri = uri
                            cameraLauncher.launch(uri)
                        } else {
                            cameraPermLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                    enabled = !trustState.isBusy,
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("trust_capture_camera_btn")
                ) {
                    Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                    Text(if (isSw) "Kamera" else "Camera")
                }
                OutlinedButton(
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    enabled = !trustState.isBusy,
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("trust_pick_photo_btn")
                ) {
                    Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                    Text(if (isSw) "Picha" else "Photo")
                }
                OutlinedButton(
                    onClick = { pdfPicker.launch(arrayOf("application/pdf", "image/*")) },
                    enabled = !trustState.isBusy,
                    modifier = Modifier.weight(0.9f).minimumInteractiveComponentSize()
                ) {
                    Text("PDF")
                }
            }
        }

        trustState.latestOcrResult?.let { ocr ->
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = posColors.accentBlueContainer,
                    border = BorderStroke(1.dp, posColors.accentBlue.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "OCR Assisted Preview (Confidence ${(ocr.confidenceScore * 100).toInt()}% • Grants Verification: ${ocr.grantsVerification})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (ocr.extractedNidaNumber.isNotBlank()) Text("Detected NIDA: ${ocr.extractedNidaNumber}", style = MaterialTheme.typography.bodySmall)
                        if (ocr.extractedTinNumber.isNotBlank()) Text("Detected TIN: ${ocr.extractedTinNumber}", style = MaterialTheme.typography.bodySmall)
                        if (ocr.extractedRegistrationNumber.isNotBlank()) Text("Detected Reg No: ${ocr.extractedRegistrationNumber}", style = MaterialTheme.typography.bodySmall)
                        if (ocr.extractedExpiryDateIso.isNotBlank()) Text("Detected Expiry: ${ocr.extractedExpiryDateIso}", style = MaterialTheme.typography.bodySmall)
                        ocr.qualityWarnings.forEach { Text("Warning: $it", style = MaterialTheme.typography.labelSmall, color = posColors.warning) }
                        ocr.fieldMismatches.forEach { Text("Mismatch: $it", style = MaterialTheme.typography.labelSmall, color = posColors.danger) }
                    }
                }
            }
        }
    }
}

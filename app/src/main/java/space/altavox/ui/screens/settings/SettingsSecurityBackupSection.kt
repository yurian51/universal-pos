package space.altavox.ui.screens.settings

import android.Manifest
import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import space.altavox.data.backup.BackupEntityModule
import space.altavox.data.backup.DatabaseSnapshotExporter
import space.altavox.data.backup.DeviceBackupRestoreManager
import space.altavox.data.backup.DeviceOperationalBackupScheduler
import space.altavox.data.backup.EntityWorkspaceBackupEngine
import space.altavox.data.backup.WorkspaceBackupPreview
import space.altavox.data.local.AppDatabase
import space.altavox.data.security.AndroidKeystoreVault
import space.altavox.data.security.PortableBackupArchive
import space.altavox.data.security.PosLocalPreferences
import space.altavox.data.security.PosPreferencesStore
import space.altavox.domain.model.PosPermission
import space.altavox.ui.BusinessSuiteUiState
import space.altavox.ui.PosUiState
import space.altavox.ui.PosViewModel
import space.altavox.ui.auth.reauthenticateWithGoogle
import space.altavox.ui.auth.signOutUser
import space.altavox.ui.components.PosStatusBadge
import space.altavox.ui.components.UserProfileAvatar
import space.altavox.ui.export.ExcelWorkbookEngine
import space.altavox.ui.hardware.ReceiptPrinterStatusPill
import space.altavox.ui.hardware.ReceiptPrinterUtilityDialog
import space.altavox.ui.hardware.ThermalPrinterDevice
import space.altavox.ui.hardware.ThermalPrinterManager
import space.altavox.ui.hardware.rememberSeamlessReceiptPrinter
import space.altavox.ui.screens.RegisteredDevicesCard
import space.altavox.ui.screens.SelectiveBackupExportDialog
import space.altavox.ui.screens.WorkspaceRestoreDiffDialog
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SecurityPrinterBackupTab(
    state: PosUiState,
    suiteState: BusinessSuiteUiState,
    viewModel: PosViewModel,
    prefs: PosLocalPreferences,
    prefsStore: PosPreferencesStore?,
    onOpenAbout: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val posColors = LocalPosColors.current
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var discoveredPrinters by remember { mutableStateOf(ThermalPrinterManager.listAvailablePrinters(context)) }
    val printerController = rememberSeamlessReceiptPrinter(
        preferredPrinterAddress = prefs.preferredPrinterAddress,
        preferredPrinterName = prefs.preferredPrinterName,
        prefsStore = prefsStore
    )
    var showPrinterUtilityDialog by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    var backupRetentionCount by remember { mutableIntStateOf(7) }
    var showPortableBackupDialog by remember { mutableStateOf(false) }
    var portableBackupMode by remember { mutableStateOf("EXPORT") }
    var portableBackupPassword by remember { mutableStateOf("") }
    var exportMenuExpanded by remember { mutableStateOf(false) }
    var importMenuExpanded by remember { mutableStateOf(false) }
    var showSelectiveExportDialog by remember { mutableStateOf(false) }
    var pendingExportModules by remember { mutableStateOf(BackupEntityModule.entries.toSet()) }
    var restorePreview by remember { mutableStateOf<WorkspaceBackupPreview?>(null) }
    var pendingDbPreview by remember { mutableStateOf<DeviceBackupRestoreManager.DatabaseRestorePreview?>(null) }
    var pendingDbStageAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val backupHealth = remember(statusText) { DeviceBackupRestoreManager.getBackupHealthSnapshot(context) }

    val manualJsonBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                statusText = "Building SHA-256 verified JSON workspace snapshot..."
                runCatching {
                    withContext(Dispatchers.IO) {
                        val jsonPayload = EntityWorkspaceBackupEngine.buildSnapshotJson(
                            business = state.activeBusiness,
                            selectedModules = pendingExportModules,
                            products = state.products,
                            customers = state.customers,
                            suppliers = state.suppliers,
                            expenses = state.expenses,
                            bankAccounts = suiteState.bankAccounts
                        )
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(jsonPayload.toByteArray(Charsets.UTF_8))
                            out.flush()
                        } ?: error("Unable to open selected JSON destination.")
                    }
                }.onSuccess {
                    val summary = "Exported JSON snapshot (${pendingExportModules.joinToString { it.key }})."
                    viewModel.logBackupExport("JSON_SNAPSHOT", summary)
                    statusText = summary
                }.onFailure { err ->
                    statusText = "JSON export failed: ${err.message}"
                }
            }
        }
    }

    val restoreJsonBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                statusText = "Verifying backup SHA-256 checksum & calculating entity diff..."
                val previewResult = withContext(Dispatchers.IO) {
                    runCatching {
                        val rawJson = context.contentResolver.openInputStream(uri)
                            ?.bufferedReader(Charsets.UTF_8)
                            ?.use { it.readText() }
                            ?: error("Unable to read backup file.")
                        EntityWorkspaceBackupEngine.parseAndPreviewDiff(
                            rawJson = rawJson,
                            existingProducts = state.products,
                            existingCustomers = state.customers,
                            existingSuppliers = state.suppliers,
                            existingExpenses = state.expenses,
                            existingBanks = suiteState.bankAccounts
                        ).getOrThrow()
                    }
                }
                previewResult.onSuccess { preview ->
                    restorePreview = preview
                    statusText = if (preview.checksumVerified) {
                        "SHA-256 verified. Review entity diff before applying."
                    } else {
                        "Legacy backup loaded. Review entity diff before applying."
                    }
                }.onFailure { err ->
                    statusText = "Restore verification failed: ${err.message}"
                }
            }
        }
    }

    val exportItemsXlsxLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ExcelWorkbookEngine.MIME_XLSX)
    ) { uri ->
        if (uri != null) {
            val sheets = ExcelWorkbookEngine.buildProductsWorkbook(state.activeBusiness, state.products)
            ExcelWorkbookEngine.writeWorkbookToUri(context, uri, sheets)
                .onSuccess { statusText = "Items exported to Excel (.xlsx)." }
                .onFailure { statusText = "Items Excel export failed: ${it.message}" }
        }
    }

    val importItemsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Unable to open spreadsheet")
                ExcelWorkbookEngine.parseProductsFromSpreadsheetBytes(bytes, state.activeBranch?.id.orEmpty())
            }.onSuccess { parsed ->
                if (parsed.isEmpty()) {
                    statusText = "No valid product rows found in selected file."
                } else {
                    viewModel.importProducts(parsed)
                    statusText = "Imported ${parsed.size} product rows from spreadsheet."
                }
            }.onFailure { err ->
                statusText = "Item import failed: ${err.message}"
            }
        }
    }

    val exportPartiesXlsxLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ExcelWorkbookEngine.MIME_XLSX)
    ) { uri ->
        if (uri != null) {
            val sheets = ExcelWorkbookEngine.buildPartiesWorkbook(
                state.activeBusiness,
                state.customers,
                state.suppliers,
                suiteState.partyPayments
            )
            ExcelWorkbookEngine.writeWorkbookToUri(context, uri, sheets)
                .onSuccess { statusText = "Parties exported to Excel (.xlsx)." }
                .onFailure { statusText = "Parties Excel export failed: ${it.message}" }
        }
    }

    val importPartiesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Unable to open spreadsheet")
                val table = ExcelWorkbookEngine.parseSpreadsheetBytes(bytes)
                val header = table.firstOrNull()?.joinToString(" ").orEmpty().lowercase()
                if (header.contains("supplier") || header.contains("vendor") || header.contains("contactperson")) {
                    val parsed = ExcelWorkbookEngine.parseSuppliersFromSpreadsheetBytes(bytes)
                    viewModel.importSuppliers(parsed)
                    "${parsed.size} suppliers"
                } else {
                    val parsed = ExcelWorkbookEngine.parseCustomersFromSpreadsheetBytes(bytes)
                    viewModel.importCustomers(parsed)
                    "${parsed.size} customers"
                }
            }.onSuccess { summary ->
                statusText = "Imported $summary from spreadsheet."
            }.onFailure { err ->
                statusText = "Party import failed: ${err.message}"
            }
        }
    }

    val btLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            discoveredPrinters = ThermalPrinterManager.listAvailablePrinters(context)
            statusText = "Found ${discoveredPrinters.size} paired Bluetooth/USB printer(s)."
        } else {
            statusText = "Bluetooth permission denied."
        }
    }

    val encryptedBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                statusText = "Creating an encrypted device database snapshot..."
                runCatching {
                    withContext(Dispatchers.IO) {
                        check(AndroidKeystoreVault.isAndroidKeystoreKeyActive()) {
                            "Persistent Android Keystore is unavailable; refusing an export encrypted with an ephemeral test key."
                        }
                        val tempDirectory = File(context.cacheDir, "upos-backup-export")
                        check(tempDirectory.isDirectory || tempDirectory.mkdirs()) {
                            "Unable to create private export staging directory."
                        }
                        val snapshot = File.createTempFile("upos-snapshot-", ".db", tempDirectory)
                        check(snapshot.delete()) { "Unable to prepare the temporary snapshot destination." }
                        try {
                            check(AndroidKeystoreVault.isKeyHardwareBacked()) {
                                "A hardware-backed Android Keystore is required for a recoverable device backup."
                            }
                            DatabaseSnapshotExporter.export(
                                database = AppDatabase.getInstance(context).openHelper.writableDatabase,
                                destination = snapshot,
                                privateStorageRoot = context.cacheDir
                            )
                            check(snapshot.length() <= 128L * 1024L * 1024L) {
                                "Device database exceeds the supported 128 MiB backup limit."
                            }
                            val ownerUid = Firebase.auth.currentUser?.uid ?: error("Sign in before exporting a device backup.")
                            val payload = Base64.encodeToString(snapshot.readBytes(), Base64.NO_WRAP)
                            val sealed = AndroidKeystoreVault.sealBackupEnvelope(
                                businessId = PortableBackupArchive.ownerScopeId(ownerUid),
                                businessName = "This device - local operational data",
                                jsonPayload = payload
                            )
                            val verified = DeviceBackupRestoreManager.verifySameDeviceEnvelope(context, sealed, ownerUid).getOrThrow()
                            context.contentResolver.openOutputStream(uri)?.use {
                                it.write(sealed.toByteArray(Charsets.UTF_8))
                                it.flush()
                            } ?: error("Unable to open the selected backup destination.")
                            verified
                        } finally {
                            snapshot.delete()
                        }
                    }
                }.onSuccess { verified ->
                    statusText = "Encrypted local Room database backup exported & verified (v${verified.schemaVersion}, SHA ${verified.sha256Short}). Device-bound; Firestore/cloud business records are not included."
                }.onFailure { error ->
                    statusText = "Device backup export failed: ${error.message}"
                }
            }
        }
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                statusText = "Inspecting backup integrity, schema version & contents..."
                runCatching {
                    withContext(Dispatchers.IO) {
                        val envelope = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                            ?: error("Unable to read the selected backup.")
                        val ownerUid = Firebase.auth.currentUser?.uid ?: error("Sign in to the account that created this backup.")
                        val preview = DeviceBackupRestoreManager.previewSameDeviceEnvelope(context, envelope, ownerUid).getOrThrow()
                        Triple(preview, envelope, ownerUid)
                    }
                }.onSuccess { (preview, envelope, ownerUid) ->
                    pendingDbPreview = preview
                    pendingDbStageAction = {
                        scope.launch {
                            runCatching {
                                withContext(Dispatchers.IO) {
                                    DeviceBackupRestoreManager.stageRestore(context, envelope, ownerUid).getOrThrow()
                                }
                            }.onSuccess {
                                statusText = "Backup validated and staged. Close and reopen Universal POS to apply it. Current data remains untouched until the next app start."
                            }.onFailure { error ->
                                statusText = "Restore staging failed: ${error.message}"
                            }
                        }
                    }
                    statusText = "Backup verified (v${preview.schemaVersion}). Confirm restore preview to stage."
                }.onFailure { error ->
                    statusText = "Restore validation failed: ${error.message}"
                }
            }
        }
    }

    val portableExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val password = portableBackupPassword.toCharArray()
                portableBackupPassword = ""
                statusText = "Creating and verifying portable password-protected database archive..."
                runCatching {
                    withContext(Dispatchers.IO) {
                        val tempDirectory = File(context.cacheDir, "upos-portable-export")
                        check(tempDirectory.isDirectory || tempDirectory.mkdirs())
                        val snapshot = File.createTempFile("upos-portable-", ".db", tempDirectory)
                        check(snapshot.delete()) { "Unable to prepare the portable snapshot destination." }
                        try {
                            DatabaseSnapshotExporter.export(
                                database = AppDatabase.getInstance(context).openHelper.writableDatabase,
                                destination = snapshot,
                                privateStorageRoot = context.cacheDir
                            )
                            check(snapshot.length() in 1..(128L * 1024L * 1024L)) {
                                "Database exceeds the supported 128 MiB portable backup limit."
                            }
                            val ownerUid = Firebase.auth.currentUser?.uid ?: error("Sign in before creating a portable backup.")
                            val archive = PortableBackupArchive.seal(
                                businessId = PortableBackupArchive.ownerScopeId(ownerUid),
                                schemaVersion = DeviceBackupRestoreManager.EXPECTED_SCHEMA_VERSION,
                                payload = snapshot.readBytes(),
                                password = password
                            )
                            val verified = DeviceBackupRestoreManager.verifyPortableBackupArchive(context, archive, password, ownerUid).getOrThrow()
                            context.contentResolver.openOutputStream(uri)?.use {
                                it.write(archive)
                                it.flush()
                            } ?: error("Unable to open the selected portable backup destination.")
                            verified
                        } finally {
                            snapshot.delete()
                        }
                    }
                }.onSuccess { verified ->
                    statusText = "Portable backup exported & verified (v${verified.schemaVersion}, SHA ${verified.sha256Short}). Keep the password safe; compatible devices can restore this archive."
                }.onFailure { error ->
                    statusText = "Portable backup export failed: ${error.message}"
                }
                password.fill('\u0000')
            }
        } else {
            portableBackupPassword = ""
        }
    }

    val portableRestoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val password = portableBackupPassword.toCharArray()
                portableBackupPassword = ""
                statusText = "Authenticating portable backup and validating database..."
                runCatching {
                    withContext(Dispatchers.IO) {
                        val archive = context.contentResolver.openInputStream(uri)?.use { input ->
                            val output = ByteArrayOutputStream()
                            val buffer = ByteArray(8 * 1024)
                            var totalBytes = 0
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                totalBytes += count
                                require(totalBytes <= 128 * 1024 * 1024 + 4096) {
                                    "Portable backup exceeds the supported size limit."
                                }
                                output.write(buffer, 0, count)
                            }
                            require(totalBytes > 0) { "Portable backup file is empty." }
                            output.toByteArray()
                        } ?: error("Unable to read the selected portable backup.")
                        val ownerUid = Firebase.auth.currentUser?.uid
                            ?: error("Sign in to the same account that created this portable backup.")
                        DeviceBackupRestoreManager.stagePortableRestore(context, archive, password, ownerUid).getOrThrow()
                    }
                }.onSuccess {
                    statusText = "Portable backup authenticated and staged. Close and reopen Universal POS to apply it."
                }.onFailure { error ->
                    statusText = "Portable restore failed: ${error.message}"
                }
                password.fill('\u0000')
            }
        } else {
            portableBackupPassword = ""
        }
    }

    val cardBorder = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

    val profileUser = state.userProfile
    val profileUserId = profileUser?.userId?.ifBlank { Firebase.auth.currentUser?.uid.orEmpty() }
        ?: Firebase.auth.currentUser?.uid.orEmpty()
    val profileDisplayName = profileUser?.displayName?.ifBlank { Firebase.auth.currentUser?.displayName.orEmpty() }
        ?.ifBlank { if (state.language == "sw") "Mtumiaji" else "User" }
        ?: if (state.language == "sw") "Mtumiaji" else "User"

    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        statusText?.let { message ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Text(
                    message,
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }

        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = cardBorder
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (state.language == "sw") "Picha ya akaunti" else "Account photo",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    UserProfileAvatar(
                        userId = profileUserId,
                        photoPath = "",
                        displayName = profileDisplayName,
                        sizeDp = 72.dp,
                        contentDescription = if (state.language == "sw") "Picha ya wasifu ya $profileDisplayName" else "$profileDisplayName profile photo"
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(profileDisplayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            if (state.language == "sw") "Picha binafsi hutoka kwenye akaunti yako iliyoingia (Google au OAuth). Picha ya biashara huwekwa chini ya Nembo ya Biashara." else "Your personal photo syncs from your active sign-in provider. Business photo is set under Business Logo.",
                            style = MaterialTheme.typography.bodySmall,
                            color = posColors.mutedText
                        )
                    }
                }
            }
        }

        val currentFirebaseUser = Firebase.auth.currentUser
        val googleLinked = currentFirebaseUser?.providerData
            ?.any { it.providerId == GoogleAuthProvider.PROVIDER_ID } == true
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = cardBorder,
            modifier = Modifier.testTag("connected_providers_card")
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = posColors.accentBlue)
                    Text(
                        if (state.language == "sw") "Njia ya Kuingia" else "Sign-In Method",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    if (state.language == "sw") {
                        "Biashara hii inatumia Google Sign-In pekee kwa usalama wa akaunti na hifadhi ya wingu."
                    } else {
                        "Workspace access uses Google Sign-In exclusively for verified account security and cloud sync."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = posColors.mutedText
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Google Sign-In", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = if (googleLinked) {
                                currentFirebaseUser?.email?.takeIf { it.isNotBlank() }
                                    ?: if (state.language == "sw") "Imeunganishwa" else "Connected"
                            } else {
                                if (state.language == "sw") "Haijaunganishwa" else "Not connected"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (googleLinked) posColors.success else posColors.mutedText
                        )
                    }
                    PosStatusBadge(
                        label = if (googleLinked) {
                            if (state.language == "sw") "HAI" else "ACTIVE"
                        } else {
                            if (state.language == "sw") "ZIMA" else "INACTIVE"
                        },
                        foreground = if (googleLinked) posColors.success else posColors.mutedText,
                        container = if (googleLinked) posColors.successContainer else MaterialTheme.colorScheme.surfaceVariant
                    )
                }
            }
        }

        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = cardBorder
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = null, tint = posColors.accentBlue)
                        Text("Thermal Printer (Bluetooth & USB ESC/POS)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    ReceiptPrinterStatusPill(
                        controller = printerController,
                        onClick = { showPrinterUtilityDialog = true }
                    )
                }
                Text(
                    text = "Active Printer: ${prefs.preferredPrinterName.ifBlank { "Auto-detect / System Print" }}",
                    style = MaterialTheme.typography.bodySmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            if (!ThermalPrinterManager.hasBluetoothPermission(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                btLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                            } else {
                                discoveredPrinters = ThermalPrinterManager.listAvailablePrinters(context)
                                printerController.refreshPrinters(requestBtIfMissing = false)
                                statusText = "Found ${discoveredPrinters.size} paired Bluetooth/USB printer(s)."
                            }
                        }
                    ) {
                        Text("Scan Printers")
                    }
                    FilledTonalButton(
                        onClick = { showPrinterUtilityDialog = true }
                    ) {
                        Text("Printer Utility")
                    }
                }
                if (discoveredPrinters.isEmpty()) {
                    Text("No paired ESC/POS printers found yet. Pair in Android Bluetooth settings or connect USB printer.", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                } else {
                    discoveredPrinters.forEach { dev: ThermalPrinterDevice ->
                        FilterChip(
                            selected = prefs.preferredPrinterAddress == dev.id,
                            onClick = {
                                scope.launch {
                                    prefsStore?.setPreferredPrinter(dev.id, dev.name)
                                    statusText = "Selected ${dev.name} (${dev.transport})"
                                }
                            },
                            label = { Text("${dev.name} (${dev.transport})") }
                        )
                    }
                }
            }
        }
        if (showPrinterUtilityDialog) {
            ReceiptPrinterUtilityDialog(
                controller = printerController,
                business = state.activeBusiness,
                onDismiss = { showPrinterUtilityDialog = false }
            )
        }

        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = cardBorder
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.Security, contentDescription = null, tint = posColors.success)
                    Text("Android Keystore, Session & Device Backup", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                Text(
                    text = AndroidKeystoreVault.getKeystoreStatusSummary(),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = JetBrainsMonoFamily
                )
                Text(
                    text = "Device Session ID: ${prefs.deviceSessionId.ifBlank { "Initializing..." }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = posColors.mutedText
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = when (backupHealth.integrityStatus) {
                        "HEALTHY" -> posColors.successContainer
                        "STAGED_RESTORE_PENDING" -> posColors.warningContainer
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    modifier = Modifier.fillMaxWidth().testTag("backup_health_status_card")
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = when (backupHealth.integrityStatus) {
                                "STAGED_RESTORE_PENDING" -> if (state.language == "sw") "Hali ya Backup: Kurejesha kunasubiri app kuwashwa upya" else "Backup Health: Restore staged (reopen app to apply)"
                                "HEALTHY" -> if (state.language == "sw") "Hali ya Backup: Salama (${backupHealth.scheduledCount} snapshots)" else "Backup Health: Healthy (${backupHealth.scheduledCount} local snapshot(s))"
                                else -> if (state.language == "sw") "Hali ya Backup: Hakuna snapshot bado" else "Backup Health: No scheduled snapshots yet"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        backupHealth.latestBackupEpochMs?.let { latestMs ->
                            val dateStr = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(java.util.Date(latestMs))
                            Text(
                                text = "Latest: $dateStr (${backupHealth.latestBackupSizeBytes / 1024} KB)" + if (backupHealth.hasRollbackAvailable) " • Rollback guard active" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = posColors.mutedText
                            )
                        }
                    }
                }
                Text("Automatic backup retention", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(7, 14, 30).forEach { count ->
                        FilterChip(
                            selected = backupRetentionCount == count,
                            onClick = { backupRetentionCount = count },
                            label = { Text("$count snapshots") }
                        )
                    }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val nextId = prefsStore?.rotateDeviceSessionId().orEmpty()
                                if (nextId.isNotBlank()) {
                                    viewModel.updateDeviceSessionId(nextId)
                                }
                                statusText = "Rotated terminal session key: $nextId"
                            }
                        }
                    ) { Text("Rotate Session") }
                    Button(
                        onClick = {
                            runCatching { DeviceOperationalBackupScheduler.schedule(context, retentionCount = backupRetentionCount) }
                                .onSuccess { statusText = "Daily encrypted device backup scheduled with $backupRetentionCount retained snapshots. Local Room data only; same-device restore scope." }
                                .onFailure { statusText = "Could not schedule device backup: ${it.message}" }
                        }
                    ) { Text("Enable Daily Backup") }
                    OutlinedButton(
                        onClick = {
                            runCatching { DeviceOperationalBackupScheduler.cancel(context) }
                                .onSuccess { statusText = "Scheduled device backup cancelled." }
                                .onFailure { statusText = "Could not cancel backup: ${it.message}" }
                        }
                    ) { Text("Stop") }
                    OutlinedButton(
                        onClick = {
                            encryptedBackupLauncher.launch("universal_pos_device_backup.json")
                        }
                    ) { Text("Export Backup") }
                    OutlinedButton(
                        onClick = {
                            restoreBackupLauncher.launch(arrayOf("application/json", "application/octet-stream", "text/plain"))
                        }
                    ) { Text("Restore Backup") }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                statusText = "Inspecting the latest scheduled device snapshot..."
                                runCatching {
                                    withContext(Dispatchers.IO) {
                                        val ownerUid = Firebase.auth.currentUser?.uid ?: error("Sign in to the account that created this backup.")
                                        DeviceBackupRestoreManager.previewLatestScheduledBackup(context, ownerUid).getOrThrow() to ownerUid
                                    }
                                }.onSuccess { (preview, ownerUid) ->
                                    pendingDbPreview = preview
                                    pendingDbStageAction = {
                                        scope.launch {
                                            withContext(Dispatchers.IO) {
                                                DeviceBackupRestoreManager.stageLatestScheduledBackup(context, ownerUid)
                                            }.onSuccess {
                                                statusText = "Latest scheduled snapshot validated and staged. Close and reopen the app to apply it."
                                            }.onFailure { error ->
                                                statusText = "Scheduled restore failed: ${error.message}"
                                            }
                                        }
                                    }
                                    statusText = "Latest snapshot verified (v${preview.schemaVersion}). Confirm restore preview."
                                }.onFailure { error ->
                                    statusText = "Scheduled backup preview failed: ${error.message}"
                                }
                            }
                        }
                    ) { Text("Restore Latest Scheduled") }
                    OutlinedButton(
                        onClick = {
                            portableBackupMode = "EXPORT"
                            portableBackupPassword = ""
                            showPortableBackupDialog = true
                        }
                    ) {
                        Text(
                            if (state.language == "sw") "Backup salama kwenda Google Drive"
                            else "Encrypted Backup to Google Drive"
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            portableBackupMode = "RESTORE"
                            portableBackupPassword = ""
                            showPortableBackupDialog = true
                        }
                    ) { Text("Portable Restore") }
                }
            }
        }

        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = cardBorder
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Data Import & Export", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    "Export a readable JSON workspace snapshot or import/export Items and Parties via Excel (.xlsx / .csv).",
                    style = MaterialTheme.typography.bodySmall,
                    color = posColors.mutedText
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        FilledTonalButton(
                            onClick = { exportMenuExpanded = true },
                            modifier = Modifier.fillMaxWidth().testTag("manual_export_menu_button")
                        ) {
                            Text("Export")
                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null)
                        }
                        DropdownMenu(
                            expanded = exportMenuExpanded,
                            onDismissRequest = { exportMenuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("JSON workspace backup (Selective)") },
                                onClick = {
                                    exportMenuExpanded = false
                                    showSelectiveExportDialog = true
                                },
                                modifier = Modifier.testTag("export_manual_json_backup_button")
                            )
                            DropdownMenuItem(
                                text = { Text("Items (.xlsx)") },
                                onClick = {
                                    exportMenuExpanded = false
                                    exportItemsXlsxLauncher.launch("universal_pos_items_${System.currentTimeMillis()}.xlsx")
                                },
                                modifier = Modifier.testTag("settings_export_items_xlsx_button")
                            )
                            DropdownMenuItem(
                                text = { Text("Parties (.xlsx)") },
                                onClick = {
                                    exportMenuExpanded = false
                                    exportPartiesXlsxLauncher.launch("universal_pos_parties_${System.currentTimeMillis()}.xlsx")
                                },
                                modifier = Modifier.testTag("settings_export_parties_xlsx_button")
                            )
                        }
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        OutlinedButton(
                            onClick = { importMenuExpanded = true },
                            modifier = Modifier.fillMaxWidth().testTag("manual_import_menu_button")
                        ) {
                            Text("Import")
                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null)
                        }
                        DropdownMenu(
                            expanded = importMenuExpanded,
                            onDismissRequest = { importMenuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("JSON workspace restore (Diff)") },
                                onClick = {
                                    importMenuExpanded = false
                                    restoreJsonBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                },
                                modifier = Modifier.testTag("settings_restore_json_backup_button")
                            )
                            DropdownMenuItem(
                                text = { Text("Items (.xlsx / .csv)") },
                                onClick = {
                                    importMenuExpanded = false
                                    importItemsLauncher.launch(ExcelWorkbookEngine.SPREADSHEET_IMPORT_MIMES)
                                },
                                modifier = Modifier.testTag("settings_import_items_button")
                            )
                            DropdownMenuItem(
                                text = { Text("Parties (.xlsx / .csv)") },
                                onClick = {
                                    importMenuExpanded = false
                                    importPartiesLauncher.launch(ExcelWorkbookEngine.SPREADSHEET_IMPORT_MIMES)
                                },
                                modifier = Modifier.testTag("settings_import_parties_button")
                            )
                        }
                    }
                }
            }
        }

        val pendingSyncCount = state.offlineQueue.count {
            it.syncStatus in setOf("PENDING", "FAILED", "QUEUED", "FAILED_RETRYABLE", "UPLOADING")
        }
        val conflictSyncCount = state.offlineQueue.count {
            it.syncStatus in setOf("CONFLICT", "CONFLICT_REQUIRES_REVIEW", "RECONCILIATION_REQUIRED")
        }
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = cardBorder
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = posColors.accentBlue)
                    Text("Current Device Sync", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                Text(
                    if (state.isOfflineMode) "OFFLINE — operations remain on this device until connectivity returns."
                    else "ONLINE MODE SELECTED — network connectivity is checked when synchronization runs.",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.isOfflineMode) posColors.warning else posColors.mutedText
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsMetricCard("Pending", pendingSyncCount.toString(), "Local queue", Modifier.weight(1f))
                    SettingsMetricCard("Conflicts", conflictSyncCount.toString(), "Needs review", Modifier.weight(1f))
                }
                Text(
                    "Terminal: ${prefs.deviceSessionId.ifBlank { "Session not initialized" }}",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFamily,
                    color = posColors.mutedText
                )
                OutlinedButton(
                    enabled = !state.isOfflineMode && pendingSyncCount > 0,
                    onClick = {
                        viewModel.syncOfflineQueueNow()
                        statusText = "Sync requested. Check the queue and reconciliation results before treating items as synchronized."
                    },
                    modifier = Modifier.fillMaxWidth().testTag("settings_sync_now")
                ) { Text("Synchronize Pending Operations") }
            }
        }

        RegisteredDevicesCard(
            devices = suiteState.registeredDevices,
            currentDeviceSessionId = prefs.deviceSessionId,
            canManageDevices = state.hasPermission(PosPermission.MANAGE_EMPLOYEES) || state.hasPermission(PosPermission.MANAGE_SETTINGS),
            language = state.language,
            onRevokeDevice = { devId, reason -> viewModel.revokeDevice(devId, reason) },
            onRestoreDevice = { devId -> viewModel.restoreDevice(devId) }
        )

        HybridBridgeDiagnosticsCard(
            queuedOfflineCount = state.offlineQueue.size
        )

        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.24f)),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f))
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Text(
                        text = "Account Security & Permanent Deletion",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Text(
                    text = "Permanently deletes your Firebase Auth account, owned businesses & subcollections, local Room SQLite database, WorkManager sync jobs, and encrypted Keystore n8n vaults. Protected by mandatory secondary authentication.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = { showDeleteAccountDialog = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth().testTag("open_delete_account_dialog_button")
                ) {
                    Icon(Icons.Filled.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Delete Account Permanently...")
                }
            }
        }

        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = cardBorder
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = posColors.accentBlue)
                    Text("Developer & Application Information", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                HorizontalDivider()
                OutlinedButton(onClick = onOpenAbout, modifier = Modifier.fillMaxWidth().testTag("settings_open_about_button")) {
                    Text("Open Full About & Licensing Page")
                }
            }
        }
    }

    if (showPortableBackupDialog) {
        AlertDialog(
            onDismissRequest = {
                showPortableBackupDialog = false
                portableBackupPassword = ""
            },
            title = {
                Text(
                    if (portableBackupMode == "EXPORT") {
                        if (state.language == "sw") "Tengeneza Backup Salama"
                        else "Create Encrypted Backup"
                    } else {
                        if (state.language == "sw") "Rejesha Portable Backup"
                        else "Restore Portable Backup"
                    }
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (portableBackupMode == "EXPORT") {
                            if (state.language == "sw") {
                                "Hii huunda nakala iliyosimbwa ya database ya biashara. Tumia password yenye angalau herufi 12; haijahifadhiwa na haiwezi kurejeshwa ukisahau. Baada ya kuendelea, chagua Google Drive kwenye file picker. Hii ni backup ya mkono, si sync ya moja kwa moja."
                            } else {
                                "This creates an encrypted snapshot of the business database. Use a password with at least 12 characters; it is never stored and cannot be recovered if lost. Choose Google Drive in the next file picker to save it. This is a manual backup, not automatic sync."
                            }
                        } else {
                            if (state.language == "sw") {
                                "Chagua archive ya .upos kutoka Google Drive au eneo lingine, kisha tumia password ileile uliyoweka wakati wa kuitengeneza."
                            } else {
                                "Choose the .upos archive from Google Drive or another location, then enter the same password used to create it."
                            }
                        }
                    )
                    OutlinedTextField(
                        value = portableBackupPassword,
                        onValueChange = { portableBackupPassword = it.take(128) },
                        label = { Text("Backup password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth().testTag("portable_backup_password")
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = portableBackupPassword.length >= 12,
                    onClick = {
                        showPortableBackupDialog = false
                        if (portableBackupMode == "EXPORT") {
                            portableExportLauncher.launch("universal_pos_portable_backup.upos")
                        } else {
                            portableRestoreLauncher.launch(arrayOf("application/octet-stream", "application/x-universal-pos-backup", "*/*"))
                        }
                    }
                ) {
                    Text(
                        if (portableBackupMode == "EXPORT") {
                            if (state.language == "sw") "Chagua eneo la kuhifadhi"
                            else "Choose Save Location"
                        } else {
                            if (state.language == "sw") "Chagua Archive"
                            else "Choose Archive"
                        }
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showPortableBackupDialog = false
                    portableBackupPassword = ""
                }) { Text("Cancel") }
            }
        )
    }

    if (showSelectiveExportDialog) {
        SelectiveBackupExportDialog(
            isSwahili = state.language == "sw",
            productCount = state.products.size,
            customerCount = state.customers.size,
            supplierCount = state.suppliers.size,
            expenseCount = state.expenses.size,
            bankCount = suiteState.bankAccounts.size,
            onDismiss = { showSelectiveExportDialog = false },
            onConfirm = { chosen ->
                pendingExportModules = chosen
                showSelectiveExportDialog = false
                manualJsonBackupLauncher.launch("universal_pos_workspace_${System.currentTimeMillis()}.json")
            }
        )
    }

    pendingDbPreview?.let { dbPreview ->
        AlertDialog(
            onDismissRequest = {
                pendingDbPreview = null
                pendingDbStageAction = null
            },
            title = { Text(if (state.language == "sw") "Hakiki Kabla ya Kurejesha" else "Verify Backup Before Restoring") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Schema v${dbPreview.schemaVersion} • ${dbPreview.payloadBytes / 1024} KB • SHA ${dbPreview.sha256Short}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Text("Cached Products: ${dbPreview.productsCount}", style = MaterialTheme.typography.bodySmall)
                    Text("Cached Customers: ${dbPreview.customersCount}", style = MaterialTheme.typography.bodySmall)
                    Text("Queued Offline Sales: ${dbPreview.offlineSalesPendingCount}", style = MaterialTheme.typography.bodySmall)
                    Text("Paper SKUs: ${dbPreview.paperProductsCount} • Trust Cases: ${dbPreview.trustCasesCount}", style = MaterialTheme.typography.bodySmall)
                    Text(
                        text = if (dbPreview.isCompatible) {
                            "SQLite integrity check passed. Staging replaces your local database on the next app restart (with rollback protection)."
                        } else {
                            "Warning: Schema version v${dbPreview.schemaVersion} is outside the supported restore range."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (dbPreview.isCompatible) posColors.success else posColors.danger
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = dbPreview.isCompatible,
                    onClick = {
                        val action = pendingDbStageAction
                        pendingDbPreview = null
                        pendingDbStageAction = null
                        action?.invoke()
                    },
                    modifier = Modifier.testTag("confirm_stage_db_restore_button")
                ) {
                    Text(if (state.language == "sw") "Andaa Kurejesha" else "Stage Restore")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    pendingDbPreview = null
                    pendingDbStageAction = null
                }) { Text(if (state.language == "sw") "Ghairi" else "Cancel") }
            }
        )
    }

    restorePreview?.let { activePreview ->
        WorkspaceRestoreDiffDialog(
            preview = activePreview,
            currentBusinessId = state.activeBusiness?.id.orEmpty(),
            isSwahili = state.language == "sw",
            onDismiss = { restorePreview = null },
            onConfirmRestore = { chosenModules ->
                restorePreview = null
                statusText = "Applying selective workspace restore..."
                viewModel.restoreWorkspaceBackup(activePreview, chosenModules) { res ->
                    res.onSuccess { msg -> statusText = msg }
                        .onFailure { err -> statusText = "Restore failed: ${err.message}" }
                }
            }
        )
    }

    if (showDeleteAccountDialog) {
        DeleteAccountSecurityDialog(
            state = state,
            credentialManager = credentialManager,
            onDismiss = { showDeleteAccountDialog = false },
            onDeleteConfirmed = { onResetReauth ->
                viewModel.deleteUserAccount(
                    onDeleted = {
                        showDeleteAccountDialog = false
                        signOutUser(credentialManager = credentialManager, scope = scope)
                    },
                    onRequiresRecentAuth = { msg ->
                        onResetReauth(msg)
                    },
                    onError = { msg ->
                        statusText = msg
                    }
                )
            }
        )
    }
}

@Composable
private fun DeleteAccountSecurityDialog(
    state: PosUiState,
    credentialManager: CredentialManager,
    onDismiss: () -> Unit,
    onDeleteConfirmed: (onResetReauth: (String) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val posColors = LocalPosColors.current
    val user = Firebase.auth.currentUser
    val userEmail = user?.email ?: state.userProfile?.email.orEmpty()
    val hasGoogleProvider = remember(user) {
        user?.providerData?.any { it.providerId == GoogleAuthProvider.PROVIDER_ID } == true
    }

    var secondaryVerified by remember(hasGoogleProvider) { mutableStateOf(false) }
    var deviceLockVerified by remember { mutableStateOf(false) }
    var impactChecked by remember { mutableStateOf(false) }
    var phraseInput by remember { mutableStateOf("") }
    var authError by remember { mutableStateOf<String?>(null) }
    var isProcessing by remember { mutableStateOf(false) }

    val keyguardManager = remember(context) {
        context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
    }
    val deviceSecure = remember(keyguardManager) { keyguardManager?.isDeviceSecure == true }

    @Suppress("DEPRECATION")
    val deviceLockLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            deviceLockVerified = true
            authError = null
        } else {
            authError = "Device screen-lock verification was cancelled."
        }
    }

    val uid = user?.uid ?: state.userProfile?.userId.orEmpty()
    val ownedCount = state.businesses.count { it.ownerId == uid }
    val sharedCount = (state.businesses.size - ownedCount).coerceAtLeast(0)
    val canDelete = secondaryVerified &&
        (!deviceSecure || deviceLockVerified) &&
        impactChecked &&
        phraseInput.trim() == "DELETE MY ACCOUNT" &&
        !isProcessing

    AlertDialog(
        onDismissRequest = { if (!isProcessing) onDismiss() },
        icon = {
            Icon(Icons.Filled.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.error)
        },
        title = {
            Text("High-Security Account Erasure", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Account: ${userEmail.ifBlank { uid }}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "Cascading impact: $ownedCount owned workspace(s) + subcollections, $sharedCount shared membership(s), local Room SQLite DB, and AndroidKeystore vaults.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                Text("Step 1: Secondary Authentication (Required)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                if (secondaryVerified) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = posColors.success, modifier = Modifier.size(18.dp))
                        Text("Firebase account identity re-verified.", style = MaterialTheme.typography.bodySmall, color = posColors.success, fontWeight = FontWeight.SemiBold)
                    }
                } else if (hasGoogleProvider) {
                    OutlinedButton(
                        enabled = !isProcessing,
                        onClick = {
                            isProcessing = true
                            authError = null
                            reauthenticateWithGoogle(
                                context = context,
                                credentialManager = credentialManager,
                                scope = scope,
                                onReauthSuccess = {
                                    isProcessing = false
                                    secondaryVerified = true
                                },
                                onReauthError = { msg ->
                                    isProcessing = false
                                    authError = msg
                                }
                            )
                        },
                        modifier = Modifier.fillMaxWidth().testTag("verify_google_reauth_button")
                    ) {
                        Icon(Icons.Filled.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Re-Verify with Google Sign-In")
                    }
                }

                if (deviceSecure) {
                    Text("Step 1B: Device Biometric / PIN Lock", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    if (deviceLockVerified) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = posColors.success, modifier = Modifier.size(18.dp))
                            Text("Hardware device lock confirmed.", style = MaterialTheme.typography.bodySmall, color = posColors.success, fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                @Suppress("DEPRECATION")
                                val intent = keyguardManager?.createConfirmDeviceCredentialIntent(
                                    "Confirm Account Deletion",
                                    "Authenticate with fingerprint, face, or device PIN to authorize permanent data erasure."
                                )
                                if (intent != null) {
                                    deviceLockLauncher.launch(intent)
                                } else {
                                    deviceLockVerified = true
                                }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("verify_device_lock_button")
                        ) {
                            Text("Verify Biometric / Device Lock")
                        }
                    }
                }

                HorizontalDivider()
                Text("Step 2: Irreversible Action Confirmation", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { impactChecked = !impactChecked }
                ) {
                    Checkbox(
                        checked = impactChecked,
                        onCheckedChange = { impactChecked = it },
                        modifier = Modifier.testTag("delete_account_impact_checkbox")
                    )
                    Text(
                        "I confirm that all Firestore workspaces, Room data, and encryption keys should be permanently erased.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                OutlinedTextField(
                    value = phraseInput,
                    onValueChange = { phraseInput = it },
                    label = { Text("Type DELETE MY ACCOUNT to unlock") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("delete_account_phrase_input")
                )

                authError?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                }
                if (isProcessing) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Processing security verification / erasure...", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = canDelete,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.testTag("confirm_delete_account_button"),
                onClick = {
                    isProcessing = true
                    authError = null
                    onDeleteConfirmed { reason ->
                        isProcessing = false
                        secondaryVerified = false
                        authError = reason
                    }
                }
            ) {
                Text("Permanently Delete Account")
            }
        },
        dismissButton = {
            TextButton(enabled = !isProcessing, onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun HybridBridgeDiagnosticsCard(queuedOfflineCount: Int) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val posColors = LocalPosColors.current
    val coordinator = remember { space.altavox.nativebridge.pigeon.BridgeOperationCoordinator() }
    val deviceBridge = remember(context) {
        space.altavox.nativebridge.services.AndroidDeviceManagementBridge(context.applicationContext, coordinator)
    }
    val scannerBridge = remember(context) {
        space.altavox.nativebridge.hardware.AndroidScannerBridge(context.applicationContext, coordinator)
    }
    val nfcBridge = remember(context) {
        space.altavox.nativebridge.hardware.AndroidNfcBridge(context.applicationContext, coordinator)
    }
    val bioBridge = remember(context) {
        space.altavox.nativebridge.hardware.AndroidBiometricBridge(context.applicationContext, coordinator)
    }
    var diagSummary by remember {
        mutableStateOf<String?>(null)
    }

    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Hybrid Kotlin Engine & Pigeon Bridges (${space.altavox.nativebridge.pigeon.PigeonChannelNames.allChannels.size} Channels)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Printers • Scanner • Cash Drawer • NFC • Payment Terminal • Device • Biometrics • Background Sync ($queuedOfflineCount queued) • Encrypted Vault",
                style = MaterialTheme.typography.labelSmall,
                color = posColors.mutedText
            )
            OutlinedButton(
                onClick = {
                    scope.launch {
                        val dev = deviceBridge.getDiagnostics(
                            space.altavox.nativebridge.pigeon.DeviceDiagnosticsRequest(operationId = "ui-diag-dev")
                        )
                        val scan = scannerBridge.getCapabilities(
                            space.altavox.nativebridge.pigeon.ScannerCapabilityRequest(operationId = "ui-diag-scan")
                        )
                        val nfc = nfcBridge.getCapabilities(
                            space.altavox.nativebridge.pigeon.NfcCapabilityRequest(operationId = "ui-diag-nfc")
                        )
                        val bio = bioBridge.checkCapabilities(
                            space.altavox.nativebridge.pigeon.BiometricCapabilityRequest(operationId = "ui-diag-bio")
                        )
                        diagSummary = buildString {
                            appendLine("${dev.deviceModel} • ${dev.osVersion}")
                            appendLine("Network: ${if (dev.connectivity.online) "ONLINE" else "OFFLINE"} (${dev.connectivity.transport})")
                            appendLine("Camera: ${scan.cameraAvailable} (Perm=${scan.cameraPermissionGranted}) • USB HID: ${scan.usbHidScannerAttached}")
                            appendLine("NFC: HW=${nfc.hardwarePresent}, Enabled=${nfc.nfcEnabled} • Bio/Lock: ${bio.biometricHardwareAvailable}/${bio.deviceSecureLockEnabled}")
                            append("Keystore: ${dev.capabilities.keystoreSupported} • Battery: ${dev.batteryPercent}%")
                        }
                    }
                },
                modifier = Modifier.testTag("run_bridge_diagnostics_button")
            ) {
                Text("Run Hardware & Bridge Diagnostics")
            }
            diagSummary?.let { summary ->
                Text(
                    text = summary,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFamily,
                    modifier = Modifier.testTag("bridge_diagnostics_output")
                )
            }
        }
    }
}

package space.altavox.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.Looper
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
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import space.altavox.ui.omnia.UniversalActionMenuButton
import space.altavox.ui.omnia.toOmniaRef
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sms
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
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
import space.altavox.domain.engines.BusinessDnaEngine
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.AppBrand
import space.altavox.domain.model.Branch
import space.altavox.domain.model.Business
import space.altavox.domain.model.BusinessDefaults
import space.altavox.domain.model.BusinessMember
import space.altavox.domain.model.CoreRolePreset
import space.altavox.domain.model.CustomRoleTemplate
import space.altavox.domain.model.IndustryProfile
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.PosRole
import space.altavox.domain.model.RolePermissionMatrix
import space.altavox.domain.model.TaxGroup
import space.altavox.domain.model.TaxRate
import space.altavox.domain.model.Warehouse
import space.altavox.domain.settings.AuditRecordFilter
import space.altavox.domain.settings.InvoiceTemplateDefinition
import space.altavox.domain.settings.IntegrationConnection
import space.altavox.domain.settings.IntegrationStatus
import space.altavox.domain.settings.LocationAccuracyEngine
import space.altavox.domain.settings.AuditRecordView
import space.altavox.domain.settings.exportAuditRecordsCsv
import space.altavox.domain.settings.filterAuditRecords
import space.altavox.domain.settings.isSupportedCurrencyCode
import space.altavox.domain.settings.isSupportedSeparatorPair
import space.altavox.domain.settings.isSupportedTimeZoneId
import space.altavox.domain.settings.parseAuditDateBounds
import space.altavox.domain.settings.parseLongInRange
import space.altavox.domain.settings.parseTaxRateBasisPoints
import space.altavox.domain.settings.resolveIntegrationStatusAfterEdit
import space.altavox.ui.BusinessSuiteUiState
import space.altavox.ui.PosUiState
import space.altavox.ui.PosViewModel
import space.altavox.ui.auth.reauthenticateWithGoogle
import space.altavox.ui.auth.signOutUser
import space.altavox.domain.model.UserDirectoryEntry
import space.altavox.ui.components.BusinessLogoBadge
import space.altavox.ui.components.BusinessLogoUtils
import space.altavox.ui.components.PosStatusBadge
import space.altavox.ui.components.UserProfileAvatar
import space.altavox.ui.export.ExcelWorkbookEngine
import space.altavox.ui.export.INVOICE_ACCENT_PRESETS
import space.altavox.ui.export.UniversalInvoiceTemplateStyle
import space.altavox.ui.hardware.ReceiptPrinterStatusPill
import space.altavox.ui.hardware.ReceiptPrinterUtilityDialog
import space.altavox.ui.hardware.ThermalPrinterDevice
import space.altavox.ui.hardware.ThermalPrinterManager
import space.altavox.ui.hardware.rememberSeamlessReceiptPrinter
import space.altavox.ui.screens.engines.QrMatrixCanvas
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: PosUiState,
    viewModel: PosViewModel,
    suiteState: BusinessSuiteUiState = BusinessSuiteUiState(),
    prefs: PosLocalPreferences = PosLocalPreferences(),
    prefsStore: PosPreferencesStore? = null,
    onOpenAbout: () -> Unit = {},
    onOpenInvoiceTemplates: () -> Unit = {},
    onOpenCreativeStudio: () -> Unit = {},
    onOpenCertificateStudio: () -> Unit = {},
    onOpenBusinessProfile: () -> Unit = {},
    onOpenSmsCenter: () -> Unit = {},
    onOpenFimiPayHub: () -> Unit = {},
    initialSection: Int = 0
) {
    var selectedTab by remember(initialSection) { mutableIntStateOf(initialSection.coerceIn(0, 13)) }
    var settingsSearch by remember { mutableStateOf("") }
    var auditSearch by remember { mutableStateOf("") }
    var auditActionFilter by remember { mutableStateOf("ALL") }
    var auditActorFilter by remember { mutableStateOf("") }
    var auditFromDate by remember { mutableStateOf("") }
    var auditToDate by remember { mutableStateOf("") }
    var showAddBranch by remember { mutableStateOf(false) }
    var editingBranch by remember { mutableStateOf<Branch?>(null) }
    var showWarehouseDialog by remember { mutableStateOf(false) }
    var editingWarehouse by remember { mutableStateOf<Warehouse?>(null) }
    var showInvoiceTemplateDialog by remember { mutableStateOf(false) }
    var editingInvoiceTemplate by remember { mutableStateOf<InvoiceTemplateDefinition?>(null) }
    var templateToDelete by remember { mutableStateOf<InvoiceTemplateDefinition?>(null) }
    var showIntegrationDialog by remember { mutableStateOf(false) }
    var editingIntegration by remember { mutableStateOf<IntegrationConnection?>(null) }
    var integrationToDelete by remember { mutableStateOf<IntegrationConnection?>(null) }
    var showCreateBusiness by remember { mutableStateOf(false) }
    var showStaffDialog by remember { mutableStateOf(false) }
    var editingStaff by remember { mutableStateOf<BusinessMember?>(null) }
    var staffToDelete by remember { mutableStateOf<BusinessMember?>(null) }
    var showInviteDialog by remember { mutableStateOf(false) }
    var showRoleTemplateDialog by remember { mutableStateOf(false) }
    var editingRoleTemplate by remember { mutableStateOf<CustomRoleTemplate?>(null) }
    var roleTemplateToDelete by remember { mutableStateOf<CustomRoleTemplate?>(null) }

    val isSwahili = state.language == "sw"
    val posColors = LocalPosColors.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val auditExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            val bounds = parseAuditDateBounds(
                auditFromDate,
                auditToDate,
                state.activeBusiness?.timezone ?: "Africa/Dar_es_Salaam"
            ).getOrNull()
            val filtered = filterAuditRecords(
                state.auditLogs.map { AuditRecordView(it.id, it.action, it.entityType, it.details, it.actorName, it.actorRole, it.createdAt?.toDate()?.time ?: 0L, it.actorUid) },
                AuditRecordFilter(
                    query = auditSearch,
                    action = auditActionFilter,
                    actor = auditActorFilter,
                    fromEpochMs = bounds?.fromEpochMs,
                    toEpochMs = bounds?.toEpochMs
                )
            )
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { output ->
                    output.write(exportAuditRecordsCsv(filtered).toByteArray(Charsets.UTF_8))
                } ?: error("Unable to open selected destination")
            }.onSuccess { viewModel.notify("Audit records exported") }
             .onFailure { viewModel.notify("Audit export failed: ${it.message ?: "Unknown error"}") }
        }
    }
    val auditExcelLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExcelWorkbookEngine.MIME_XLSX)) { uri ->
        if (uri != null) {
            val bounds = parseAuditDateBounds(
                auditFromDate,
                auditToDate,
                state.activeBusiness?.timezone ?: "Africa/Dar_es_Salaam"
            ).getOrNull()
            val filtered = filterAuditRecords(
                state.auditLogs.map { AuditRecordView(it.id, it.action, it.entityType, it.details, it.actorName, it.actorRole, it.createdAt?.toDate()?.time ?: 0L, it.actorUid) },
                AuditRecordFilter(
                    query = auditSearch,
                    action = auditActionFilter,
                    actor = auditActorFilter,
                    fromEpochMs = bounds?.fromEpochMs,
                    toEpochMs = bounds?.toEpochMs
                )
            )
            val sheets = ExcelWorkbookEngine.buildAuditLogsWorkbook(
                records = filtered,
                tz = state.activeBusiness?.timezone ?: "Africa/Dar_es_Salaam",
                dateFormat = state.activeBusiness?.dateFormat ?: "DD/MM/YYYY"
            )
            ExcelWorkbookEngine.writeWorkbookToUri(context, uri, sheets, business = state.activeBusiness)
                .onSuccess { viewModel.notify("Audit logs exported to Excel (.xlsx)") }
                .onFailure { viewModel.notify("Audit Excel failed: ${it.message}") }
        }
    }
    val tz = state.activeBusiness?.timezone?.takeIf { it.isNotBlank() } ?: TimeZone.getDefault().id

    val settingsTabTitles = if (state.language == "sw") listOf(
        "Muhtasari", "Biashara", "Matawi", "Watumiaji", "Ukaguzi", "Usalama", "Ankara", "Miunganisho", "Mipangilio ya Jumla", "Recycle Bin", "Kufunga Mwaka", "Uhakiki wa Data", "Tally XML Export", "Muundo na Utambulisho"
    ) else listOf(
        "Overview", "Business OS", state.strings.branches, "People & Access",
        "Audit Trail", "Security & Devices", "Invoice Templates", "Integrations", "General Preferences", "Recycle Bin", "Financial Year Close", "Data Verification", "Tally XML Export", "Design & Identity"
    )
    val settingsTabDescriptions = listOf(
        if (state.language == "sw") "Muhtasari wa biashara, timu na shughuli zako." else "A clear snapshot of your workspace and activity.",
        if (state.language == "sw") "Wasifu, kodi, muonekano na mipangilio ya risiti." else "Business identity, tax, branding and receipt preferences.",
        if (state.language == "sw") "Panga matawi na maeneo ya kuhifadhi bidhaa." else "Organize branches and warehouse locations.",
        if (state.language == "sw") "Dhibiti watumiaji, majukumu na ruhusa." else "Manage team members, roles and permissions.",
        if (state.language == "sw") "Fuatilia mabadiliko na matukio ya mfumo." else "Review important changes and workspace activity.",
        if (state.language == "sw") "Linda akaunti na kagua vifaa vilivyounganishwa." else "Protect access and review connected device capabilities.",
        if (state.language == "sw") "Sanidi muonekano wa ankara na nyaraka." else "Configure invoice layouts and document presentation.",
        if (state.language == "sw") "Simamia miunganisho ya huduma za nje." else "Manage connections to external services.",
        if (state.language == "sw") "Sanidi lugha, mandhari na mapendeleo ya matumizi." else "Set your app language, appearance and everyday preferences.",
        if (state.language == "sw") "Rejesha bidhaa zilizowekwa kwenye kumbukumbu ya muda." else "Review and restore archived products without losing their audit history.",
        if (state.language == "sw") "Kagua hesabu na mizania kabla ya kufunga mwaka wa fedha." else "Review journals and financial statements before year-end close.",
        if (state.language == "sw") "Tafuta makosa ya taarifa kwenye bidhaa, miamala na daftari kuu." else "Find integrity issues across inventory, transactions and the ledger.",
        if (state.language == "sw") "Hamisha journal vouchers kwenda Tally kwa faili la XML." else "Export journal vouchers to a Tally-compatible XML file.",
        if (state.language == "sw") "Fungua templeti za ankara, QR, vyeti na kadi ya biashara." else "Open invoice layouts, QR identity, certificates and your business card."
    )

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f))
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val activeBusiness = state.activeBusiness
                val businessName = activeBusiness?.name
                    ?: if (state.language == "sw") "Hakuna biashara iliyochaguliwa" else "No business selected"
                BusinessLogoBadge(
                    logoBase64 = activeBusiness?.logoBase64.orEmpty(),
                    businessName = businessName,
                    sizeDp = 48.dp,
                    logoUrl = activeBusiness?.logoUrl.orEmpty()
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(state.strings.settings, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        businessName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        OutlinedTextField(
            value = settingsSearch,
            onValueChange = { settingsSearch = it },
            modifier = Modifier.fillMaxWidth().testTag("settings_global_search"),
            singleLine = true,
            label = { Text(if (state.language == "sw") "Tafuta mipangilio" else "Search settings") },
            placeholder = { Text(if (state.language == "sw") "Biashara, kodi, matawi, vyeti, kadi ya biashara..." else "Business, tax, branches, certificates, business card...") },
            leadingIcon = {
                Icon(Icons.Filled.Search, contentDescription = null)
            },
            trailingIcon = {
                if (settingsSearch.isNotBlank()) {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            settingsSearch = ""
                        },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("settings_search_clear")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = if (state.language == "sw") "Futa utafutaji" else "Clear search")
                    }
                }
            }
        )
        if (settingsSearch.isNotBlank()) {
            val matches = searchSettingsSections(settingsSearch)
            if (matches.isEmpty()) {
                Text(
                    if (state.language == "sw") "Hakuna sehemu iliyopatikana." else "No matching settings sections.",
                    style = MaterialTheme.typography.bodySmall,
                    color = posColors.mutedText,
                    modifier = Modifier.testTag("settings_search_empty")
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    matches.forEach { section ->
                        FilterChip(
                            selected = selectedTab == section.tabIndex,
                            onClick = { selectedTab = section.tabIndex },
                            label = { Text(
                                if (state.language == "sw") when (section) {
                                    SettingsSection.BUSINESS -> "Biashara"
                                    SettingsSection.BRANCHES -> "Matawi na maghala"
                                    SettingsSection.PEOPLE -> "Watumiaji na ruhusa"
                                    SettingsSection.AUDIT -> "Rekodi za ukaguzi"
                                    SettingsSection.SECURITY_DEVICES -> "Usalama na vifaa"
                                    SettingsSection.INVOICE_TEMPLATES -> "Templeti za ankara"
                                    SettingsSection.INTEGRATIONS -> "Miunganisho"
                                    SettingsSection.GENERAL -> "Mipangilio ya Jumla"
                                    SettingsSection.OVERVIEW -> "Muhtasari"
                                    SettingsSection.RECYCLE_BIN -> "Recycle Bin"
                                    SettingsSection.FINANCIAL_YEAR_CLOSE -> "Kufunga Mwaka"
                                    SettingsSection.DATA_VERIFICATION -> "Uhakiki wa Data"
                                    SettingsSection.TALLY_XML_EXPORT -> "Tally XML Export"
                                    SettingsSection.DESIGN_IDENTITY -> "Muundo na Utambulisho"
                                } else section.title
                            ) },
                            modifier = Modifier.testTag("settings_search_result_${section.name.lowercase()}")
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth().testTag("settings_section_dropdown"),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                if (state.language == "sw") "SEHEMU" else "SECTIONS",
                style = MaterialTheme.typography.labelSmall,
                color = posColors.mutedText,
                fontWeight = FontWeight.Bold
            )
            SecondaryScrollableTabRow(
                selectedTabIndex = selectedTab,
                modifier = Modifier.fillMaxWidth().testTag("settings_section_tabs"),
                edgePadding = 0.dp,
                divider = { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)) }
            ) {
                settingsTabTitles.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = {
                            if (selectedTab != index) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedTab = index
                        },
                        modifier = Modifier.testTag("settings_tab_${index}"),
                        text = {
                            Text(
                                text = title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }
            Text(
                text = settingsTabDescriptions[selectedTab.coerceIn(0, settingsTabDescriptions.lastIndex)],
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 2.dp)
            )
        }

        // Keep the workspace identity, search and section tabs compact above this
        // bounded content viewport. Each section's vertical list now receives the
        // remaining screen height instead of competing with the entire page.
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
        when (selectedTab) {
            0 -> {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.62f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                    ) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                if (isSwahili) "UNIVERSAL POS / KITUO CHA UDHIBITI" else "UNIVERSAL POS / CONTROL PLANE",
                                style = MaterialTheme.typography.labelSmall,
                                color = posColors.accentBlue,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                if (state.language == "sw") "Kituo cha Udhibiti wa Biashara" else "Business Command Center",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                state.activeBusiness?.name ?: if (state.language == "sw") "Hakuna biashara iliyochaguliwa" else "No active business selected",
                                style = MaterialTheme.typography.titleMedium,
                                color = posColors.mutedText
                            )
                            Text(
                                if (state.language == "sw") "Dhibiti biashara, timu, matawi, vifaa na usalama kutoka sehemu moja." else "Manage your workspace, people, branches, devices and security from one control surface.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SettingsMetricCard(if (state.language == "sw") "Biashara" else "Businesses", state.businesses.size.toString(), if (state.language == "sw") "Biashara zilizopakiwa" else "Loaded workspaces", Modifier.weight(1f))
                        SettingsMetricCard(if (state.language == "sw") "Matawi" else "Branches", state.branches.size.toString(), if (state.language == "sw") "Biashara ya sasa" else "Current workspace", Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SettingsMetricCard(if (state.language == "sw") "Wafanyakazi" else "Team members", state.members.size.toString(), if (state.language == "sw") "Ufikiaji wa biashara" else "Workspace access", Modifier.weight(1f))
                        SettingsMetricCard(if (state.language == "sw") "Matukio" else "Audit events", state.auditLogs.size.toString(), if (state.language == "sw") "Rekodi zilizopakiwa" else "Loaded activity records", Modifier.weight(1f))
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(if (state.language == "sw") "Ufikiaji wa haraka" else "Quick access", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                if (state.language == "sw") "Fungua eneo la mipangilio. Idadi hizi zinatokana na taarifa zilizopakiwa kwenye POS, si takwimu za kubuni." else "Open a real settings area. Counts above come from the currently loaded POS state; they are not simulated health scores.",
                                style = MaterialTheme.typography.bodySmall,
                                color = posColors.mutedText
                            )
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(selected = false, onClick = { selectedTab = 1 }, label = { Text(if (state.language == "sw") "Wasifu na kodi" else "Business profile & tax") }, modifier = Modifier.testTag("settings_quick_business"))
                                FilterChip(selected = false, onClick = { selectedTab = 2 }, label = { Text(if (state.language == "sw") "Matawi na maghala" else "Branches & warehouses") }, modifier = Modifier.testTag("settings_quick_branches"))
                                FilterChip(selected = false, onClick = { selectedTab = 3 }, label = { Text(if (state.language == "sw") "Wafanyakazi na ruhusa" else "Staff & permissions") }, modifier = Modifier.testTag("settings_quick_people"))
                                FilterChip(selected = false, onClick = { selectedTab = 4 }, label = { Text(if (state.language == "sw") "Rekodi za ukaguzi" else "Audit trail") }, modifier = Modifier.testTag("settings_quick_audit"))
                                FilterChip(selected = false, onClick = { selectedTab = 5 }, label = { Text(if (state.language == "sw") "Usalama na vifaa" else "Security & devices") }, modifier = Modifier.testTag("settings_quick_security"))
                                FilterChip(selected = false, onClick = { selectedTab = 6 }, label = { Text(if (state.language == "sw") "Templeti za ankara" else "Invoice templates") }, modifier = Modifier.testTag("settings_quick_templates"))
                                FilterChip(selected = false, onClick = { selectedTab = 7 }, label = { Text(if (state.language == "sw") "Miunganisho" else "Integrations") }, modifier = Modifier.testTag("settings_quick_integrations"))
                                FilterChip(selected = false, onClick = { selectedTab = 8 }, label = { Text(if (state.language == "sw") "Mipangilio ya jumla" else "General preferences") }, modifier = Modifier.testTag("settings_quick_general"))
                                FilterChip(selected = false, onClick = { selectedTab = 13 }, label = { Text(if (state.language == "sw") "Muundo na utambulisho" else "Design & identity") }, modifier = Modifier.testTag("settings_quick_design"))
                            }
                        }
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(if (state.language == "sw") "Muhtasari wa biashara" else "Workspace snapshot", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(if (state.language == "sw") "Foleni ya nje ya mtandao: ${state.offlineQueue.size} kazi zinazosubiri" else "Offline queue: ${state.offlineQueue.size} pending item(s)", style = MaterialTheme.typography.bodySmall)
                            Text(if (state.language == "sw") "Bidhaa: ${state.products.size} • Mauzo: ${state.sales.size} • Wateja: ${state.customers.size}" else "Products: ${state.products.size} • Sales: ${state.sales.size} • Customers: ${state.customers.size}", style = MaterialTheme.typography.bodySmall)
                            Text(if (state.language == "sw") "Muhtasari unaonyesha taarifa zilizopo kwenye kifaa hiki kwa sasa." else "Snapshot reflects data currently loaded on this device.", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                        }
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    ) {
                        val overviewScope = rememberCoroutineScope()
                        val isSw = state.language == "sw"
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(if (isSw) "Muonekano na Lugha" else "Appearance & Language", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = prefs.darkTheme == null,
                                    onClick = { overviewScope.launch { prefsStore?.useSystemTheme() } },
                                    label = { Text(if (isSw) "Mfumo" else "System") },
                                    modifier = Modifier.testTag("overview_theme_system")
                                )
                                FilterChip(
                                    selected = prefs.darkTheme == false,
                                    onClick = { overviewScope.launch { prefsStore?.setDarkTheme(false) } },
                                    label = { Text(if (isSw) "Mwanga" else "Light") },
                                    modifier = Modifier.testTag("overview_theme_light")
                                )
                                FilterChip(
                                    selected = prefs.darkTheme == true,
                                    onClick = { overviewScope.launch { prefsStore?.setDarkTheme(true) } },
                                    label = { Text(if (isSw) "Giza" else "Dark") },
                                    modifier = Modifier.testTag("overview_theme_dark")
                                )
                                FilterChip(
                                    selected = state.language == "en",
                                    onClick = { if (state.language != "en") viewModel.switchLanguage("en") },
                                    label = { Text("English") },
                                    modifier = Modifier.testTag("overview_lang_en")
                                )
                                FilterChip(
                                    selected = state.language == "sw",
                                    onClick = { if (state.language != "sw") viewModel.switchLanguage("sw") },
                                    label = { Text("Kiswahili") },
                                    modifier = Modifier.testTag("overview_lang_sw")
                                )
                            }
                        }
                    }
                }
            }
            1 -> {
                val biz = state.activeBusiness
                if (biz != null) {
                    BusinessSettingsEditor(
                        biz = biz,
                        allBusinesses = state.businesses,
                        suiteState = suiteState,
                        canManageSettings = state.hasPermission(PosPermission.MANAGE_SETTINGS),
                        isSw = state.language == "sw",
                        onSwitchBusiness = { viewModel.switchBusiness(it) },
                        onOpenCreateBusiness = { showCreateBusiness = true },
                        onSaveTaxRate = { viewModel.suite.saveTaxRate(it) },
                        onDeleteTaxRate = { viewModel.suite.deleteTaxRate(it) },
                        onSaveTaxGroup = { viewModel.suite.saveTaxGroup(it) },
                        onDeleteTaxGroup = { viewModel.suite.deleteTaxGroup(it) },
                        onSave = { updated, onResult -> viewModel.updateBusinessSettings(updated, onResult) }
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SettingsEmptyState(
                            title = if (state.language == "sw") "Hakuna biashara iliyochaguliwa" else "No active business workspace",
                            description = if (state.language == "sw") "Tengeneza au chagua biashara ili kusanidi wasifu, kodi, nembo, risiti na moduli." else "Create or select a business to configure its profile, tax, logo, receipts and modules."
                        )
                        Button(
                            onClick = { showCreateBusiness = true },
                            modifier = Modifier.fillMaxWidth().testTag("settings_empty_create_business")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (state.language == "sw") "Tengeneza biashara" else "Create business")
                        }
                    }
                }
            }
            2 -> {
                val canManageSettings = state.hasPermission(PosPermission.MANAGE_SETTINGS)
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(if (state.language == "sw") "Matawi na maghala" else "Branches & Warehouses", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(if (state.language == "sw") "${state.branches.size} matawi • ${state.warehouses.size} maghala" else "${state.branches.size} branches • ${state.warehouses.size} warehouses", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                        }
                        if (!canManageSettings) {
                            Text(if (state.language == "sw") "Kutazama pekee" else "View only", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                        }
                    }
                    if (canManageSettings) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { editingWarehouse = null; showWarehouseDialog = true },
                                modifier = Modifier.weight(1f).testTag("add_warehouse_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (state.language == "sw") "Ongeza Ghala" else "Add Warehouse")
                            }
                            Button(
                                onClick = { showAddBranch = true },
                                modifier = Modifier.weight(1f).testTag("add_branch_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (state.language == "sw") "Ongeza Tawi" else "Add Branch")
                            }
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            if (state.branches.isEmpty()) SettingsEmptyState(
                                title = if (state.language == "sw") "Hakuna tawi bado" else "No branches yet",
                                description = if (state.language == "sw") "Ongeza tawi la kwanza ili kupanga shughuli za biashara kwa maeneo." else "Create your first branch to organize business operations by location."
                            )
                        }
                        item { Text(if (state.language == "sw") "MTANDAO WA MATAWI" else "BRANCH NETWORK", style = MaterialTheme.typography.labelSmall, color = posColors.accentBlue, fontWeight = FontWeight.Bold) }
                    items(state.branches, key = { it.id }) { br ->
                        Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Row(
                                Modifier.fillMaxWidth().padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        "${br.name} (${br.code}) ${if (br.isMain) "• HQ" else ""}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        listOf(br.address, br.phone, br.managerName.takeIf { it.isNotBlank() }?.let { "Mgr: $it" })
                                            .filterNotNull().filter { it.isNotBlank() }.joinToString(" • ").ifBlank { "No contact details set" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = posColors.mutedText
                                    )
                                    if (br.latitude != null && br.longitude != null) {
                                        Text("GPS: ${"%.6f".format(Locale.US, br.latitude)} , ${"%.6f".format(Locale.US, br.longitude)}${br.locationAccuracyMeters?.let { " • ±${it.toInt()} m" }.orEmpty()}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                    }
                                }
                                if (br.latitude != null && br.longitude != null) {
                                    IconButton(onClick = {
                                        val uri = Uri.parse("geo:${br.latitude},${br.longitude}?q=${br.latitude},${br.longitude}(${Uri.encode(br.name)})")
                                        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                    }) {
                                        Icon(Icons.Filled.MyLocation, contentDescription = "Open branch location")
                                    }
                                }
                                if (canManageSettings) {
                                    IconButton(
                                        onClick = { editingBranch = br },
                                        modifier = Modifier.testTag("edit_branch_${br.id}")
                                    ) {
                                        Icon(Icons.Filled.Edit, contentDescription = if (br.isMain) "Edit main branch" else "Edit branch")
                                    }
                                }
                                UniversalActionMenuButton(record = br.toOmniaRef())
                            }
                        }
                    }
                    item {
                        if (state.warehouses.isEmpty()) SettingsEmptyState(
                            title = if (state.language == "sw") "Hakuna ghala bado" else "No warehouses yet",
                            description = if (state.language == "sw") "Tengeneza ghala na uliunganishe na tawi husika." else "Add a warehouse and assign it to the appropriate branch."
                        )
                    }
                    item { Text(if (state.language == "sw") "MAENEO YA MAGHALA" else "WAREHOUSE LOCATIONS", style = MaterialTheme.typography.labelSmall, color = posColors.accentBlue, fontWeight = FontWeight.Bold) }
                    items(state.warehouses, key = { it.id }) { warehouse ->
                        Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(warehouse.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text("${state.branches.firstOrNull { it.id == warehouse.branchId }?.name ?: "Branch unavailable"} • ${warehouse.location}", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                                    if (warehouse.latitude != null && warehouse.longitude != null) {
                                        Text("GPS: ${"%.6f".format(Locale.US, warehouse.latitude)} , ${"%.6f".format(Locale.US, warehouse.longitude)}${warehouse.locationAccuracyMeters?.let { " • ±${it.toInt()} m" }.orEmpty()}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                    }
                                    if (warehouse.isDefault) Text("DEFAULT WAREHOUSE", style = MaterialTheme.typography.labelSmall, color = posColors.accentBlue, fontWeight = FontWeight.Bold)
                                }
                                if (warehouse.latitude != null && warehouse.longitude != null) {
                                    IconButton(onClick = {
                                        val uri = Uri.parse("geo:${warehouse.latitude},${warehouse.longitude}?q=${warehouse.latitude},${warehouse.longitude}(${Uri.encode(warehouse.name)})")
                                        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                    }) {
                                        Icon(Icons.Filled.MyLocation, contentDescription = "Open warehouse location")
                                    }
                                }
                                if (canManageSettings) {
                                    IconButton(onClick = { editingWarehouse = warehouse; showWarehouseDialog = true }, modifier = Modifier.testTag("edit_warehouse_${warehouse.id}")) {
                                        Icon(Icons.Filled.Edit, contentDescription = "Edit warehouse")
                                    }
                                }
                                UniversalActionMenuButton(record = warehouse.toOmniaRef())
                            }
                        }
                    }
                }
                }
            }
            3 -> {
                val canManageStaff = state.hasPermission(PosPermission.MANAGE_EMPLOYEES)
                val ownerId = state.activeBusiness?.ownerId.orEmpty()
                val currentUid = state.userProfile?.userId.orEmpty()
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(if (state.language == "sw") "Wafanyakazi na ruhusa" else "People & Access", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (state.language == "sw") "${state.members.size} watumiaji • ${suiteState.businessInvitations.count { it.status == "PENDING" }} mialiko • ${suiteState.roleTemplates.size} violezo"
                                else "${state.members.size} team members • ${suiteState.businessInvitations.count { it.status == "PENDING" }} pending invites • ${suiteState.roleTemplates.size} templates",
                                style = MaterialTheme.typography.labelSmall,
                                color = posColors.mutedText
                            )
                        }
                        if (!canManageStaff) {
                            Text(if (state.language == "sw") "Kutazama pekee" else "View only", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                        }
                    }
                    if (canManageStaff) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { showInviteDialog = true },
                                modifier = Modifier.weight(1f).testTag("invite_staff_button")
                            ) {
                                Icon(Icons.Filled.MailOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (state.language == "sw") "Alika kwa Email" else "Send Invite")
                            }
                            OutlinedButton(
                                onClick = { editingStaff = null; showStaffDialog = true },
                                modifier = Modifier.weight(1f).testTag("add_staff_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (state.language == "sw") "Weka Jukumu" else "Assign Role")
                            }
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                    if (state.members.isEmpty()) {
                        item {
                            SettingsEmptyState(
                                title = if (state.language == "sw") "Hakuna mtumiaji aliyeongezwa" else "No team members yet",
                                description = if (state.language == "sw") "Ongeza wafanyakazi na uwape majukumu pamoja na ruhusa zinazohitajika." else "Invite staff by email or assign Admin, Manager, Cashier, or custom role templates."
                            )
                        }
                    }
                    items(state.members, key = { it.id }) { m ->
                        val parsedRole = RolePermissionMatrix.resolveRole(m.role)
                        val roleLabel = parsedRole?.label ?: m.role
                        val isOwner = m.userId == ownerId || parsedRole == PosRole.BUSINESS_OWNER
                        val branchLabel = state.branches.firstOrNull { it.id == m.branchId }?.name ?: "All Branches"
                        val permCount = RolePermissionMatrix.effectivePermissions(m).size
                        val (roleFg, roleBg) = when (parsedRole) {
                            PosRole.BUSINESS_OWNER, PosRole.ORGANIZATION_OWNER, PosRole.PLATFORM_SUPER_ADMIN, PosRole.ADMIN ->
                                posColors.accentBlue to posColors.accentBlueContainer
                            PosRole.MANAGER, PosRole.GENERAL_MANAGER, PosRole.BRANCH_MANAGER ->
                                posColors.success to posColors.successContainer
                            else ->
                                MaterialTheme.colorScheme.secondary to MaterialTheme.colorScheme.secondaryContainer
                        }
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.testTag("staff_member_card_${m.userId}")
                        ) {
                            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(m.displayName.ifBlank { m.userId }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        PosStatusBadge(label = roleLabel, foreground = roleFg, container = roleBg)
                                        if (!m.isActive) {
                                            PosStatusBadge(label = "DISABLED", foreground = posColors.danger, container = posColors.dangerContainer)
                                        }
                                    }
                                    Text(
                                        "${m.email.ifBlank { m.userId }} • $branchLabel • $permCount permissions",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = posColors.mutedText
                                    )
                                }
                                if (canManageStaff) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (!isOwner && m.userId != currentUid) {
                                            IconButton(
                                                onClick = { viewModel.toggleStaffMemberActive(m) },
                                                modifier = Modifier.testTag("toggle_staff_active_${m.userId}")
                                            ) {
                                                Icon(
                                                    imageVector = if (m.isActive) Icons.Filled.Block else Icons.Filled.CheckCircle,
                                                    contentDescription = if (m.isActive) "Suspend staff" else "Restore staff",
                                                    tint = if (m.isActive) posColors.warning else posColors.success
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = { editingStaff = m; showStaffDialog = true },
                                            modifier = Modifier.testTag("edit_staff_${m.userId}")
                                        ) {
                                            Icon(Icons.Filled.Edit, contentDescription = "Edit staff role")
                                        }
                                        if (!isOwner && m.userId != currentUid) {
                                            IconButton(
                                                onClick = { staffToDelete = m },
                                                modifier = Modifier.testTag("delete_staff_${m.userId}")
                                            ) {
                                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Remove staff member", tint = posColors.danger)
                                            }
                                        }
                                    }
                                }
                                UniversalActionMenuButton(record = m.toOmniaRef())
                            }
                        }
                    }

                    // Staff Email Invitations section
                    if (suiteState.businessInvitations.isNotEmpty() || canManageStaff) {
                        item {
                            Row(
                                Modifier.fillMaxWidth().padding(top = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    if (state.language == "sw") "Mialiko ya Barua Pepe (${suiteState.businessInvitations.size})"
                                    else "Staff Email Invitations (${suiteState.businessInvitations.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        items(suiteState.businessInvitations, key = { "inv_${it.id}" }) { inv ->
                            val (invFg, invBg) = when (inv.status) {
                                "ACCEPTED" -> posColors.success to posColors.successContainer
                                "REVOKED", "DECLINED" -> posColors.danger to posColors.dangerContainer
                                else -> posColors.warning to posColors.warningContainer
                            }
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, posColors.border),
                                modifier = Modifier.testTag("business_invite_card_${inv.id}")
                            ) {
                                Row(
                                    Modifier.fillMaxWidth().padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(inv.inviteeName.ifBlank { inv.inviteeEmail }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                            PosStatusBadge(label = inv.status, foreground = invFg, container = invBg)
                                        }
                                        Text(
                                            "${inv.inviteeEmail} • ${inv.role} • ${inv.permissions.size} permissions",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = posColors.mutedText
                                        )
                                    }
                                    if (canManageStaff && inv.status == "PENDING") {
                                        TextButton(
                                            onClick = { viewModel.revokeInvitation(inv) },
                                            modifier = Modifier.testTag("revoke_invite_${inv.id}")
                                        ) {
                                            Text(if (state.language == "sw") "Sitisha" else "Revoke", color = posColors.danger)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Custom Role Templates section
                    item {
                        Row(
                            Modifier.fillMaxWidth().padding(top = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    if (state.language == "sw") "Violezo vya Majukumu (${suiteState.roleTemplates.size})"
                                    else "Custom Role Templates (${suiteState.roleTemplates.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    if (state.language == "sw") "Tumia violezo kuweka ruhusa haraka" else "Reusable permission bundles for staff invites & assignment",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.mutedText
                                )
                            }
                            if (canManageStaff) {
                                OutlinedButton(
                                    onClick = { editingRoleTemplate = null; showRoleTemplateDialog = true },
                                    modifier = Modifier.testTag("add_role_template_button")
                                ) {
                                    Icon(Icons.Filled.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (state.language == "sw") "Kiolezo Kipya" else "New Template")
                                }
                            }
                        }
                    }
                    items(suiteState.roleTemplates, key = { "tpl_${it.id}" }) { tpl ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, posColors.border),
                            modifier = Modifier.testTag("role_template_card_${tpl.id}")
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(tpl.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        PosStatusBadge(
                                            label = tpl.baseRole,
                                            foreground = posColors.accentBlue,
                                            container = posColors.accentBlueContainer
                                        )
                                    }
                                    Text(
                                        "${tpl.permissions.size} permissions" + if (tpl.description.isNotBlank()) " • ${tpl.description}" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = posColors.mutedText
                                    )
                                }
                                if (canManageStaff) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = { editingRoleTemplate = tpl; showRoleTemplateDialog = true },
                                            modifier = Modifier.testTag("edit_role_template_${tpl.id}")
                                        ) {
                                            Icon(Icons.Filled.Edit, contentDescription = "Edit role template")
                                        }
                                        IconButton(
                                            onClick = { roleTemplateToDelete = tpl },
                                            modifier = Modifier.testTag("delete_role_template_${tpl.id}")
                                        ) {
                                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete role template", tint = posColors.danger)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            }
            4 -> {
                val parsedAuditBounds = remember(auditFromDate, auditToDate, state.activeBusiness?.timezone) {
                    parseAuditDateBounds(
                        auditFromDate,
                        auditToDate,
                        state.activeBusiness?.timezone ?: "Africa/Dar_es_Salaam"
                    )
                }
                val auditRecords = remember(
                    state.auditLogs, auditSearch, auditActionFilter, auditActorFilter,
                    parsedAuditBounds
                ) {
                    val bounds = parsedAuditBounds.getOrNull()
                    if (bounds == null && parsedAuditBounds.isFailure) {
                        emptyList()
                    } else {
                        filterAuditRecords(
                            state.auditLogs.map { AuditRecordView(it.id, it.action, it.entityType, it.details, it.actorName, it.actorRole, it.createdAt?.toDate()?.time ?: 0L, it.actorUid) },
                            AuditRecordFilter(
                                query = auditSearch,
                                action = auditActionFilter,
                                actor = auditActorFilter,
                                fromEpochMs = bounds?.fromEpochMs,
                                toEpochMs = bounds?.toEpochMs
                            )
                        )
                    }
                }
                Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (state.language == "sw") "Rekodi za ukaguzi" else "Audit activity", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(if (state.language == "sw") "Tafuta na chuja matukio ya watumiaji, mabadiliko na shughuli za mfumo." else "Search and filter user actions, changes and system activity.", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                    OutlinedTextField(
                        value = auditSearch,
                        onValueChange = { auditSearch = it },
                        label = { Text("Search actor, action, entity or details") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("audit_search")
                    )
                    OutlinedTextField(
                        value = auditActorFilter,
                        onValueChange = { auditActorFilter = it },
                        label = { Text("Filter by actor name or user ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("audit_actor_filter")
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = auditFromDate,
                            onValueChange = { auditFromDate = it },
                            label = { Text("From (YYYY-MM-DD)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("audit_from_date")
                        )
                        OutlinedTextField(
                            value = auditToDate,
                            onValueChange = { auditToDate = it },
                            label = { Text("To (YYYY-MM-DD)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("audit_to_date")
                        )
                    }
                    parsedAuditBounds.exceptionOrNull()?.let { error ->
                        Text(error.message ?: "Invalid audit date range", style = MaterialTheme.typography.labelSmall, color = posColors.danger)
                    }
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("ALL", "CREATE", "UPDATE", "DELETE", "LOGIN", "STOCK").forEach { action ->
                            FilterChip(selected = auditActionFilter == action, onClick = { auditActionFilter = action }, label = { Text(action) })
                        }
                    }
                    if (auditSearch.isNotBlank() || auditActorFilter.isNotBlank() || auditFromDate.isNotBlank() ||
                        auditToDate.isNotBlank() || auditActionFilter != "ALL"
                    ) {
                        TextButton(
                            onClick = {
                                auditSearch = ""
                                auditActorFilter = ""
                                auditFromDate = ""
                                auditToDate = ""
                                auditActionFilter = "ALL"
                            },
                            modifier = Modifier.align(Alignment.End).testTag("audit_clear_filters")
                        ) {
                            Text(if (state.language == "sw") "Futa vichujio" else "Clear filters")
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${auditRecords.size} of ${state.auditLogs.size} events", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                enabled = auditRecords.isNotEmpty() && parsedAuditBounds.isSuccess,
                                onClick = { auditExportLauncher.launch("universal_pos_audit_${System.currentTimeMillis()}.csv") },
                                modifier = Modifier.testTag("audit_export_csv")
                            ) { Text("CSV") }
                            OutlinedButton(
                                enabled = auditRecords.isNotEmpty() && parsedAuditBounds.isSuccess,
                                onClick = { auditExcelLauncher.launch("universal_pos_audit_${System.currentTimeMillis()}.xlsx") },
                                modifier = Modifier.testTag("audit_export_excel")
                            ) { Text("Excel (.xlsx)") }
                        }
                    }
                    if (auditRecords.isEmpty()) {
                        SettingsEmptyState(
                            title = if (state.language == "sw") "Hakuna rekodi zinazolingana" else "No matching audit events",
                            description = if (state.language == "sw") "Badilisha vichujio au futa utafutaji ili kuona rekodi nyingine." else "Adjust the filters or clear the search to see other activity."
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(auditRecords, key = { it.id }) { log ->
                                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("${log.action} • ${log.entityType}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                            Text(MoneyFormatter.formatEpochMillis(log.createdAtEpochMs, tz, state.activeBusiness?.dateFormat ?: "DD/MM/YYYY"), style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                        }
                                        Text(log.details, style = MaterialTheme.typography.bodySmall)
                                        Text("Actor: ${log.actorName} (${log.actorRole})", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            6 -> {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    state.activeBusiness?.let { biz ->
                        InvoiceTemplateStudioCard(
                            business = biz,
                            canManageSettings = state.hasPermission(PosPermission.MANAGE_SETTINGS),
                            isSw = state.language == "sw",
                            onOpenVisualStudio = onOpenInvoiceTemplates,
                            onSave = { updated -> viewModel.updateBusinessSettings(updated) }
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Printer Profile Presets", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Business-scoped layouts for thermal printers and A4 invoices.", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                        }
                        Button(
                            enabled = state.activeBusiness != null && state.hasPermission(PosPermission.MANAGE_SETTINGS),
                            onClick = { editingInvoiceTemplate = null; showInvoiceTemplateDialog = true },
                            modifier = Modifier.testTag("add_invoice_template")
                        ) { Text("New Template") }
                    }
                    if (state.invoiceTemplates.isEmpty()) {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(if (state.language == "sw") "Bado hakuna templeti za ankara" else "No invoice templates yet", fontWeight = FontWeight.SemiBold)
                                Text(if (state.language == "sw") "Tengeneza mpangilio wa 58mm, 80mm au A4. Templeti zitahifadhiwa kwenye biashara hii." else "Create a 58mm, 80mm or A4 layout. Templates are stored in this business workspace.", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                            }
                        }
                    }
                    state.invoiceTemplates.forEach { template ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(template.name, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            when (template.paperWidthMm) {
                                                58 -> "58mm thermal"
                                                80 -> "80mm thermal"
                                                else -> "A4 paper"
                                            } + if (template.isActive) " • Active" else " • Inactive",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = posColors.mutedText
                                        )
                                    }
                                    if (template.isDefault) {
                                        Text("DEFAULT", style = MaterialTheme.typography.labelSmall, color = posColors.accentBlue, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Text(
                                    "Logo: ${if (template.showLogo) "On" else "Off"} • Tax: ${if (template.showTaxBreakdown) "On" else "Off"} • Authority QR: ${if (template.showQrVerification) "Enabled when verified" else "Off"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.mutedText
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        enabled = state.hasPermission(PosPermission.MANAGE_SETTINGS),
                                        onClick = { editingInvoiceTemplate = template; showInvoiceTemplateDialog = true }
                                    ) { Icon(Icons.Filled.Edit, contentDescription = null); Text("Edit") }
                                    if (!template.isDefault) {
                                        OutlinedButton(
                                            enabled = state.hasPermission(PosPermission.MANAGE_SETTINGS),
                                            onClick = { templateToDelete = template }
                                        ) { Icon(Icons.Filled.DeleteForever, contentDescription = null); Text("Delete") }
                                    }
                                }
                            }
                        }
                    }
                    Text(
                        "A template can enable an authority QR slot, but the live renderer must only print it when a verified authority receipt/reference exists. Preview content is illustrative, not a fiscal receipt.",
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.mutedText
                    )
                }
            }
            7 -> {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Sms,
                                    contentDescription = "UPESI SMS",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        if (state.language == "sw") "UPESI SMS (upesisms.com)" else "UPESI SMS (upesisms.com)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        if (state.language == "sw") {
                                            "Unganisha API key yako ya UPESI moja kwa moja au kupitia Cloud Run kwa risiti, OTP na vikumbusho vya madeni."
                                        } else {
                                            "Connect your UPESI API key directly (Keystore-encrypted) or via Cloud Run for receipts, OTP and debt reminders."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = posColors.mutedText
                                    )
                                }
                            }
                            Button(
                                onClick = onOpenSmsCenter,
                                modifier = Modifier.fillMaxWidth().testTag("open_upesi_sms_setup_button")
                            ) {
                                Icon(Icons.Filled.Sms, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (state.language == "sw") "Fungua Kituo cha UPESI SMS" else "Open UPESI SMS Setup")
                            }
                        }
                    }
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                if (state.language == "sw") "FimiPay (Lango la Malipo)" else "FimiPay Payment Gateway",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                if (state.language == "sw") {
                                    "Malipo ya simu, checkout links, marejesho, na ulinganisho wa akaunti ya 1022 kupitia seva salama."
                                } else {
                                    "Mobile money push, hosted checkout, manual/API refunds, and clearing account (1022) reconciliation via backend proxy."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = posColors.mutedText
                            )
                            Button(
                                enabled = state.activeBusiness != null &&
                                    (state.hasPermission(PosPermission.FIMIPAY_VIEW) || state.hasPermission(PosPermission.FIMIPAY_MANAGE_SETTINGS)),
                                onClick = onOpenFimiPayHub,
                                modifier = Modifier.fillMaxWidth().testTag("open_fimipay_settings_button")
                            ) {
                                Text(if (state.language == "sw") "Fungua FimiPay Hub" else "Open FimiPay Settings")
                            }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Integration Registry", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Manage provider references without storing raw API secrets in Firestore.", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                        }
                        Button(
                            enabled = state.activeBusiness != null && state.hasPermission(PosPermission.MANAGE_SETTINGS),
                            onClick = { editingIntegration = null; showIntegrationDialog = true },
                            modifier = Modifier.testTag("add_integration")
                        ) { Text("Add Provider") }
                    }
                    if (state.integrationConnections.isEmpty()) {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(if (state.language == "sw") "Hakuna miunganisho iliyosanidiwa" else "No integrations configured", fontWeight = FontWeight.SemiBold)
                                Text(if (state.language == "sw") "Ongeza mtoa huduma na hifadhi rejea ya siri kwenye vault pekee. Uthibitishaji wa muunganisho unahitaji huduma salama ya upande wa seva." else "Add a provider and save only its vault reference. Connection verification requires a server-side provider adapter.", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                            }
                        }
                    }
                    state.integrationConnections.forEach { connection ->
                        val statusLabel = when (connection.status) {
                            IntegrationStatus.CONNECTED -> "Connected • provider evidence recorded"
                            IntegrationStatus.DEGRADED -> "Degraded • provider check failed"
                            IntegrationStatus.UNVERIFIED -> "Unverified • awaiting provider check"
                            IntegrationStatus.NEEDS_CONFIGURATION -> "Needs configuration"
                            IntegrationStatus.DISABLED -> "Disabled"
                        }
                        val statusColor = when (connection.status) {
                            IntegrationStatus.CONNECTED -> posColors.success
                            IntegrationStatus.DEGRADED, IntegrationStatus.NEEDS_CONFIGURATION -> posColors.warning
                            else -> posColors.mutedText
                        }
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(connection.providerCode.replace('_', ' '), fontWeight = FontWeight.SemiBold)
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = statusColor.copy(alpha = 0.12f)
                                        ) {
                                            Text(
                                                statusLabel,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = statusColor,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                    Text(if (connection.isActive) "ACTIVE" else "INACTIVE", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                }
                                Text(
                                    "Credential reference: ${connection.credentialReference.ifBlank { "Not configured" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFamily,
                                    color = posColors.mutedText
                                )
                                connection.lastVerifiedAtEpochMs?.let { verifiedAt ->
                                    Text(
                                        "Last provider check: ${MoneyFormatter.formatEpochMillis(verifiedAt, state.activeBusiness?.timezone ?: "Africa/Dar_es_Salaam", state.activeBusiness?.dateFormat ?: "DD/MM/YYYY")}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = posColors.mutedText
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        enabled = state.hasPermission(PosPermission.MANAGE_SETTINGS),
                                        onClick = { editingIntegration = connection; showIntegrationDialog = true }
                                    ) { Icon(Icons.Filled.Edit, contentDescription = null); Text("Edit") }
                                    OutlinedButton(
                                        enabled = state.hasPermission(PosPermission.MANAGE_SETTINGS),
                                        onClick = { integrationToDelete = connection }
                                    ) { Icon(Icons.Filled.DeleteForever, contentDescription = null); Text("Remove") }
                                }
                            }
                        }
                    }
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Verification security", fontWeight = FontWeight.SemiBold)
                            Text("The Android client cannot mark an integration CONNECTED. A trusted server-side adapter must test the provider using vault-held credentials and write a timestamp plus provider evidence reference. Until then, status stays UNVERIFIED or NEEDS_CONFIGURATION.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            8 -> {
                GeneralPreferencesTab(state, prefs, prefsStore, viewModel::switchLanguage)
            }
            9 -> {
                RecycleBinScreen(state = state, onRestore = viewModel::restoreProduct)
            }
            10 -> {
                FinancialYearClosingReviewScreen(state = state)
            }
            11 -> {
                DataVerificationScreen(state = state)
            }
            12 -> {
                TallyXmlExportScreen(state = state)
            }
            13 -> {
                SettingsDesignHub(
                    isSwahili = state.language == "sw",
                    onOpenInvoiceTemplates = onOpenInvoiceTemplates,
                    onOpenCreativeStudio = onOpenCreativeStudio,
                    onOpenCertificateStudio = onOpenCertificateStudio,
                    onOpenBusinessProfile = onOpenBusinessProfile,
                    business = state.activeBusiness,
                    canManageSettings = state.hasPermission(PosPermission.MANAGE_SETTINGS),
                    onUpdateBusiness = { updated -> viewModel.updateBusinessSettings(updated) }
                )
            }
            else -> {
                SecurityPrinterBackupTab(
                    state = state,
                    suiteState = suiteState,
                    viewModel = viewModel,
                    prefs = prefs,
                    prefsStore = prefsStore,
                    onOpenAbout = onOpenAbout
                )
            }
        }
        }
    }

    if (showAddBranch) {
        var name by remember { mutableStateOf("") }
        var code by remember { mutableStateOf("") }
        var address by remember { mutableStateOf("") }
        var latitudeText by remember { mutableStateOf("") }
        var longitudeText by remember { mutableStateOf("") }
        var locationAccuracyMeters by remember { mutableStateOf<Double?>(null) }
        var locationStatus by remember { mutableStateOf<String?>(null) }
        var phone by remember { mutableStateOf("") }
        var manager by remember { mutableStateOf("") }
        val locationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
            if (permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true || permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true) {
                requestCurrentBusinessLocation(context.applicationContext) { location ->
                    if (location == null) {
                        locationStatus = if (isSwahili) "Eneo halikupatikana. Washa GPS." else "Location unavailable. Turn on GPS."
                    } else {
                        latitudeText = String.format(Locale.US, "%.6f", location.latitude)
                        longitudeText = String.format(Locale.US, "%.6f", location.longitude)
                        locationAccuracyMeters = location.accuracy.toDouble().takeIf { it.isFinite() && it >= 0.0 }
                        val resolved = resolveBusinessLocation(context.applicationContext, location)
                        if (address.isBlank()) address = resolved.address
                        locationStatus = if (isSwahili) "Eneo limepatikana (usahihi: ${locationAccuracyMeters?.toInt() ?: 0} m)" else "Location captured (accuracy: ${locationAccuracyMeters?.toInt() ?: 0} m)"
                    }
                }
            } else {
                locationStatus = if (isSwahili) "Ruhusa ya eneo haijatolewa." else "Location permission was not granted."
            }
        }
        val coordinateResult = remember(latitudeText, longitudeText) {
            LocationAccuracyEngine.parseCoordinatePair(latitudeText, longitudeText)
        }
        AlertDialog(
            onDismissRequest = { showAddBranch = false },
            title = { Text("Create Branch & Warehouse") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Branch Name*") }, singleLine = true)
                    OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Code (e.g. ARU-02)") }, singleLine = true)
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Address") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = latitudeText, onValueChange = { latitudeText = it }, label = { Text("Latitude") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = longitudeText, onValueChange = { longitudeText = it }, label = { Text("Longitude") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedButton(onClick = { locationPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Use current location")
                    }
                    locationStatus?.let { Text(it, style = MaterialTheme.typography.labelSmall) }
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone") }, singleLine = true)
                    OutlinedTextField(value = manager, onValueChange = { manager = it }, label = { Text("Manager Name") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(enabled = name.isNotBlank() && coordinateResult.isSuccess, onClick = {
                    val coordinates = coordinateResult.getOrNull()
                    viewModel.createBranch(name.trim(), code.trim(), address.trim(), phone.trim(), manager.trim(), coordinates?.latitude, coordinates?.longitude, locationAccuracyMeters)
                    showAddBranch = false
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showAddBranch = false }) { Text("Cancel") } }
        )
    }

    editingBranch?.let { branch ->
        var name by remember(branch.id) { mutableStateOf(branch.name) }
        var code by remember(branch.id) { mutableStateOf(branch.code) }
        var address by remember(branch.id) { mutableStateOf(branch.address) }
        var latitudeText by remember(branch.id) { mutableStateOf(branch.latitude?.let { String.format(Locale.US, "%.6f", it) }.orEmpty()) }
        var longitudeText by remember(branch.id) { mutableStateOf(branch.longitude?.let { String.format(Locale.US, "%.6f", it) }.orEmpty()) }
        var locationAccuracyMeters by remember(branch.id) { mutableStateOf(branch.locationAccuracyMeters) }
        var locationStatus by remember(branch.id) { mutableStateOf<String?>(null) }
        var phone by remember(branch.id) { mutableStateOf(branch.phone) }
        val locationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
            if (permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true || permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true) {
                requestCurrentBusinessLocation(context.applicationContext) { location ->
                    if (location == null) {
                        locationStatus = if (isSwahili) "Eneo halikupatikana. Washa GPS." else "Location unavailable. Turn on GPS."
                    } else {
                        latitudeText = String.format(Locale.US, "%.6f", location.latitude)
                        longitudeText = String.format(Locale.US, "%.6f", location.longitude)
                        locationAccuracyMeters = location.accuracy.toDouble().takeIf { it.isFinite() && it >= 0.0 }
                        val resolved = resolveBusinessLocation(context.applicationContext, location)
                        if (address.isBlank()) address = resolved.address
                        locationStatus = if (isSwahili) "Eneo limepatikana (usahihi: ${locationAccuracyMeters?.toInt() ?: 0} m)" else "Location captured (accuracy: ${locationAccuracyMeters?.toInt() ?: 0} m)"
                    }
                }
            } else {
                locationStatus = if (isSwahili) "Ruhusa ya eneo haijatolewa." else "Location permission was not granted."
            }
        }
        val coordinateResult = remember(latitudeText, longitudeText) {
            LocationAccuracyEngine.parseCoordinatePair(latitudeText, longitudeText)
        }
        var manager by remember(branch.id) { mutableStateOf(branch.managerName) }
        AlertDialog(
            onDismissRequest = { editingBranch = null },
            title = { Text(if (branch.isMain) "Edit Main Branch" else "Edit Branch") },
            text = {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (branch.isMain) {
                        Text("These details appear on receipts and branch reports.", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                    }
                    OutlinedTextField(value = name, onValueChange = { name = it.take(100) }, label = { Text("Branch name*") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = code, onValueChange = { code = it.take(20) }, label = { Text("Branch code*") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = address, onValueChange = { address = it.take(240) }, label = { Text("Address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = latitudeText, onValueChange = { latitudeText = it }, label = { Text("Latitude") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = longitudeText, onValueChange = { longitudeText = it }, label = { Text("Longitude") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedButton(onClick = { locationPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(if (isSwahili) "Tumia eneo la sasa" else "Use current location")
                    }
                    locationStatus?.let { Text(it, style = MaterialTheme.typography.labelSmall) }
                    OutlinedTextField(value = phone, onValueChange = { phone = it.take(40) }, label = { Text("Phone") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = manager, onValueChange = { manager = it.take(100) }, label = { Text("Manager name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    enabled = name.trim().length in 2..100 && code.trim().length in 2..20 && coordinateResult.isSuccess && state.hasPermission(PosPermission.MANAGE_SETTINGS),
                    onClick = {
                        val coordinates = coordinateResult.getOrNull()
                        viewModel.updateBranch(branch.id, name.trim(), code.trim(), address.trim(), phone.trim(), manager.trim(), coordinates?.latitude, coordinates?.longitude, locationAccuracyMeters)
                        editingBranch = null
                    }
                ) { Text("Save changes") }
            },
            dismissButton = { TextButton(onClick = { editingBranch = null }) { Text("Cancel") } }
        )
    }

    if (showWarehouseDialog) {
        val existing = editingWarehouse
        var name by remember(existing?.id) { mutableStateOf(existing?.name.orEmpty()) }
        var location by remember(existing?.id) { mutableStateOf(existing?.location.orEmpty()) }
        var latitudeText by remember(existing?.id) { mutableStateOf(existing?.latitude?.let { String.format(Locale.US, "%.6f", it) }.orEmpty()) }
        var longitudeText by remember(existing?.id) { mutableStateOf(existing?.longitude?.let { String.format(Locale.US, "%.6f", it) }.orEmpty()) }
        var locationAccuracyMeters by remember(existing?.id) { mutableStateOf(existing?.locationAccuracyMeters) }
        var locationStatus by remember(existing?.id) { mutableStateOf<String?>(null) }
        var branchId by remember(existing?.id) { mutableStateOf(existing?.branchId ?: state.branches.firstOrNull()?.id.orEmpty()) }
        val locationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
            if (permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true || permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true) {
                requestCurrentBusinessLocation(context.applicationContext) { locationValue ->
                    if (locationValue == null) {
                        locationStatus = if (isSwahili) "Eneo halikupatikana. Washa GPS." else "Location unavailable. Turn on GPS."
                    } else {
                        latitudeText = String.format(Locale.US, "%.6f", locationValue.latitude)
                        longitudeText = String.format(Locale.US, "%.6f", locationValue.longitude)
                        locationAccuracyMeters = locationValue.accuracy.toDouble().takeIf { it.isFinite() && it >= 0.0 }
                        val resolved = resolveBusinessLocation(context.applicationContext, locationValue)
                        if (location.isBlank()) location = resolved.address
                        locationStatus = if (isSwahili) "Eneo limepatikana (usahihi: ${locationAccuracyMeters?.toInt() ?: 0} m)" else "Location captured (accuracy: ${locationAccuracyMeters?.toInt() ?: 0} m)"
                    }
                }
            } else {
                locationStatus = if (isSwahili) "Ruhusa ya eneo haijatolewa." else "Location permission was not granted."
            }
        }
        val coordinateResult = remember(latitudeText, longitudeText) {
            LocationAccuracyEngine.parseCoordinatePair(latitudeText, longitudeText)
        }
        var makeDefault by remember(existing?.id) { mutableStateOf(existing?.isDefault ?: false) }
        AlertDialog(
            onDismissRequest = { showWarehouseDialog = false; editingWarehouse = null },
            title = { Text(if (existing == null) "Create Warehouse" else "Edit Warehouse") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Warehouse name*") }, singleLine = true)
                    OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text("Location / zone") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = latitudeText, onValueChange = { latitudeText = it }, label = { Text("Latitude") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = longitudeText, onValueChange = { longitudeText = it }, label = { Text("Longitude") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedButton(onClick = { locationPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(if (isSwahili) "Tumia eneo la sasa" else "Use current location")
                    }
                    locationStatus?.let { Text(it, style = MaterialTheme.typography.labelSmall) }
                    Text("Branch", style = MaterialTheme.typography.labelMedium)
                    state.branches.forEach { branch ->
                        FilterChip(
                            selected = branchId == branch.id,
                            onClick = { branchId = branch.id },
                            label = { Text("${branch.name} (${branch.code})") }
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = makeDefault, onCheckedChange = { makeDefault = it })
                        Text("Default warehouse for this branch")
                    }
                    Text("Making this the default warehouse clears the previous default in the selected branch.", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                }
            },
            confirmButton = {
                Button(
                    enabled = name.trim().length >= 2 && branchId.isNotBlank() && coordinateResult.isSuccess && state.hasPermission(PosPermission.MANAGE_SETTINGS),
                    onClick = {
                        val coordinates = coordinateResult.getOrNull()
                        if (existing == null) viewModel.createWarehouse(branchId, name.trim(), location.trim(), makeDefault, coordinates?.latitude, coordinates?.longitude, locationAccuracyMeters)
                        else viewModel.updateWarehouse(existing.id, branchId, name.trim(), location.trim(), makeDefault, coordinates?.latitude, coordinates?.longitude, locationAccuracyMeters)
                        showWarehouseDialog = false
                        editingWarehouse = null
                    }
                ) { Text(if (existing == null) "Create warehouse" else "Save changes") }
            },
            dismissButton = { TextButton(onClick = { showWarehouseDialog = false; editingWarehouse = null }) { Text("Cancel") } }
        )
    }

    if (showInvoiceTemplateDialog) {
        val existing = editingInvoiceTemplate
        var name by remember(existing?.id) { mutableStateOf(existing?.name.orEmpty()) }
        var paperWidth by remember(existing?.id) { mutableIntStateOf(existing?.paperWidthMm ?: 80) }
        var showLogo by remember(existing?.id) { mutableStateOf(existing?.showLogo ?: true) }
        var showTaxBreakdown by remember(existing?.id) { mutableStateOf(existing?.showTaxBreakdown ?: true) }
        var showQrVerification by remember(existing?.id) { mutableStateOf(existing?.showQrVerification ?: false) }
        var footerText by remember(existing?.id) { mutableStateOf(existing?.footerText ?: "Thank you for shopping with us.") }
        var isDefault by remember(existing?.id) { mutableStateOf(existing?.isDefault ?: false) }
        var isActive by remember(existing?.id) { mutableStateOf(existing?.isActive ?: true) }
        AlertDialog(
            onDismissRequest = { showInvoiceTemplateDialog = false; editingInvoiceTemplate = null },
            title = { Text(if (existing == null) "Create Invoice Template" else "Edit Invoice Template") },
            text = {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Template name*") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Paper width", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(58, 80, 210).forEach { width ->
                            FilterChip(
                                selected = paperWidth == width,
                                onClick = { paperWidth = width },
                                label = { Text(if (width == 210) "A4" else "$width mm") }
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = showLogo, onCheckedChange = { showLogo = it })
                        Text("Show business logo")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = showTaxBreakdown, onCheckedChange = { showTaxBreakdown = it })
                        Text("Show tax breakdown")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = showQrVerification, onCheckedChange = { showQrVerification = it })
                        Text("Enable verified authority QR slot")
                    }
                    OutlinedTextField(
                        value = footerText,
                        onValueChange = { if (it.length <= 500) footerText = it },
                        label = { Text("Footer text (max 500)") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2,
                        maxLines = 4
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = isDefault, onCheckedChange = { isDefault = it })
                        Text("Make this the default template")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = isActive, onCheckedChange = { isActive = it })
                        Text("Template is active")
                    }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("LAYOUT PREVIEW • SAMPLE ONLY", style = MaterialTheme.typography.labelSmall, color = posColors.accentBlue, fontWeight = FontWeight.Bold)
                            if (showLogo) Text("[ Business logo ]", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                            Text(state.activeBusiness?.name ?: "Business name", fontWeight = FontWeight.Bold)
                            Text(if (paperWidth == 210) "INVOICE" else "SALES RECEIPT", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            HorizontalDivider()
                            Text("Item / Qty / Amount", style = MaterialTheme.typography.bodySmall)
                            Text("Sample item     1     0.00", style = MaterialTheme.typography.bodySmall)
                            if (showTaxBreakdown) Text("Tax breakdown: shown from verified sale totals", style = MaterialTheme.typography.labelSmall)
                            if (showQrVerification) Text("Authority QR: only rendered with verified receipt evidence", style = MaterialTheme.typography.labelSmall)
                            HorizontalDivider()
                            Text(footerText.ifBlank { " " }, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (isDefault && !isActive) {
                        Text("A default template must be active.", style = MaterialTheme.typography.labelSmall, color = posColors.danger)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = name.trim().isNotEmpty() && footerText.length <= 500 && (!isDefault || isActive) &&
                        state.activeBusiness != null && state.hasPermission(PosPermission.MANAGE_SETTINGS),
                    onClick = {
                        val businessId = state.activeBusiness?.id ?: return@Button
                        viewModel.saveInvoiceTemplate(
                            InvoiceTemplateDefinition(
                                id = existing?.id ?: java.util.UUID.randomUUID().toString(),
                                businessId = businessId,
                                name = name.trim(),
                                paperWidthMm = paperWidth,
                                showLogo = showLogo,
                                showTaxBreakdown = showTaxBreakdown,
                                showQrVerification = showQrVerification,
                                footerText = footerText.trim(),
                                isDefault = isDefault,
                                isActive = isActive
                            )
                        )
                        showInvoiceTemplateDialog = false
                        editingInvoiceTemplate = null
                    }
                ) { Text(if (existing == null) "Create template" else "Save template") }
            },
            dismissButton = {
                TextButton(onClick = { showInvoiceTemplateDialog = false; editingInvoiceTemplate = null }) { Text("Cancel") }
            }
        )
    }

    templateToDelete?.let { template ->
        AlertDialog(
            onDismissRequest = { templateToDelete = null },
            title = { Text("Delete invoice template?") },
            text = { Text("Delete \"${template.name}\" from this business? This cannot be undone.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteInvoiceTemplate(template.id)
                        templateToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { templateToDelete = null }) { Text("Cancel") } }
        )
    }

    if (showIntegrationDialog) {
        val existing = editingIntegration
        val providerCodes = listOf(
            "MPESA_DARAJA", "AIRTEL_MONEY", "MIXX_BY_YAS", "HALOPESA", "AZAMPESA",
            "N8N", "SMTP", "WHATSAPP", "FIREBASE"
        )
        var providerCode by remember(existing?.id) { mutableStateOf(existing?.providerCode ?: "MPESA_DARAJA") }
        var credentialReference by remember(existing?.id) { mutableStateOf(existing?.credentialReference.orEmpty()) }
        var isActive by remember(existing?.id) { mutableStateOf(existing?.isActive ?: true) }
        val validReference = credentialReference.isBlank() ||
            credentialReference.matches(Regex("^(vault|server-secret)://[A-Za-z0-9_./:-]{1,180}$"))
        AlertDialog(
            onDismissRequest = { showIntegrationDialog = false; editingIntegration = null },
            title = { Text(if (existing == null) "Add Integration" else "Edit Integration") },
            text = {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Provider", style = MaterialTheme.typography.labelMedium)
                    providerCodes.forEach { code ->
                        FilterChip(
                            selected = providerCode == code,
                            onClick = { providerCode = code },
                            label = { Text(code.replace('_', ' ')) }
                        )
                    }
                    OutlinedTextField(
                        value = credentialReference,
                        onValueChange = { if (it.length <= 180) credentialReference = it.trim() },
                        label = { Text("Vault reference (not the API secret)") },
                        placeholder = { Text("vault://payments/mpesa/main") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        isError = !validReference,
                        supportingText = {
                            if (!validReference) {
                                Text("Use a valid vault:// or server-secret:// reference. Do not paste an API key or password.")
                            }
                        }
                    )
                    Text(
                        "Raw API keys, passwords and certificates must never be pasted here or stored in Firestore. Save only a vault:// or server-secret:// reference.",
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.mutedText
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = isActive, onCheckedChange = { isActive = it })
                        Text("Integration is active")
                    }
                    Text(
                        "Current verification: ${existing?.status?.name ?: "NOT CONFIGURED"}. Saving a provider or credential change clears previous evidence and returns it to UNVERIFIED. Only a trusted server adapter may mark it CONNECTED.",
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = validReference && state.activeBusiness != null &&
                        state.hasPermission(PosPermission.MANAGE_SETTINGS),
                    onClick = {
                        val businessId = state.activeBusiness?.id ?: return@Button
                        val configurationChanged = existing == null ||
                            existing.providerCode != providerCode ||
                            existing.credentialReference != credentialReference ||
                            (!existing.isActive && isActive)
                        val nextStatus = resolveIntegrationStatusAfterEdit(
                            existing = existing,
                            providerCode = providerCode,
                            credentialReference = credentialReference,
                            isActive = isActive
                        )
                        viewModel.saveIntegrationConnection(
                            IntegrationConnection(
                                id = existing?.id ?: java.util.UUID.randomUUID().toString(),
                                businessId = businessId,
                                providerCode = providerCode,
                                credentialReference = credentialReference,
                                status = nextStatus,
                                lastVerifiedAtEpochMs = if (configurationChanged) null else existing?.lastVerifiedAtEpochMs,
                                verificationReference = if (configurationChanged) null else existing?.verificationReference,
                                isActive = isActive
                            )
                        )
                        showIntegrationDialog = false
                        editingIntegration = null
                    }
                ) { Text(if (existing == null) "Add integration" else "Save integration") }
            },
            dismissButton = {
                TextButton(onClick = { showIntegrationDialog = false; editingIntegration = null }) { Text("Cancel") }
            }
        )
    }

    integrationToDelete?.let { connection ->
        AlertDialog(
            onDismissRequest = { integrationToDelete = null },
            title = { Text("Remove integration?") },
            text = { Text("Remove ${connection.providerCode} from this business registry? The external vault secret is not deleted.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteIntegrationConnection(connection.id)
                        integrationToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { integrationToDelete = null }) { Text("Cancel") } }
        )
    }

    if (showStaffDialog) {
        StaffRoleDialog(
            existing = editingStaff,
            ownerId = state.activeBusiness?.ownerId.orEmpty(),
            branches = state.branches,
            roleTemplates = suiteState.roleTemplates,
            onLookupEmail = { emailQuery, callback ->
                viewModel.lookupUserByEmail(emailQuery, callback)
            },
            onDismiss = { showStaffDialog = false },
            onSave = { uid, name, email, role, branchId, perms, active ->
                viewModel.saveStaffMember(uid, name, email, role, branchId, perms, active)
                showStaffDialog = false
            }
        )
    }

    if (showInviteDialog) {
        val isOwner = state.activeBusiness?.ownerId == state.userProfile?.userId || state.isPlatformAdmin
        StaffInviteDialog(
            branches = state.branches,
            roleTemplates = suiteState.roleTemplates,
            isOwner = isOwner,
            language = state.language,
            onDismiss = { showInviteDialog = false },
            onSendInvite = { email, name, role, branchId, perms ->
                viewModel.sendStaffInvitation(email, name, role, branchId, perms)
                showInviteDialog = false
            }
        )
    }

    if (showRoleTemplateDialog) {
        val isOwner = state.activeBusiness?.ownerId == state.userProfile?.userId || state.isPlatformAdmin
        RoleTemplateEditorDialog(
            existing = editingRoleTemplate,
            isOwner = isOwner,
            language = state.language,
            onDismiss = { showRoleTemplateDialog = false },
            onSave = { tplId, name, desc, baseRole, perms ->
                viewModel.saveRoleTemplate(tplId, name, desc, baseRole, perms)
                showRoleTemplateDialog = false
            }
        )
    }

    roleTemplateToDelete?.let { tpl ->
        AlertDialog(
            onDismissRequest = { roleTemplateToDelete = null },
            title = { Text("Delete role template?") },
            text = { Text("Delete custom template \"${tpl.name}\"? Existing assigned staff keep their current permissions.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteRoleTemplate(tpl.id)
                        roleTemplateToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { roleTemplateToDelete = null }) { Text("Cancel") }
            }
        )
    }

    staffToDelete?.let { member ->
        AlertDialog(
            onDismissRequest = { staffToDelete = null },
            title = { Text("Remove staff member?") },
            text = {
                Text(
                    "Remove \"${member.displayName.ifBlank { member.userId }}\" (${member.role}) from ${state.activeBusiness?.name ?: "this workspace"}? They will immediately lose Firestore access to this business."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteStaffMember(member.userId)
                        staffToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_staff_button")
                ) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { staffToDelete = null }) { Text("Cancel") }
            }
        )
    }

    if (showCreateBusiness) {
        var newBizName by remember { mutableStateOf("") }
        var newBizCurrency by remember { mutableStateOf(state.activeBusiness?.currency ?: "TZS") }
        var newBizCountry by remember { mutableStateOf(state.activeBusiness?.country ?: "Tanzania") }
        var newProfile by remember { mutableStateOf(IndustryProfile.RETAIL) }
        var createTypeExpanded by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showCreateBusiness = false },
            title = { Text("Create Business Workspace") },
            text = {
                @OptIn(ExperimentalMaterial3Api::class)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = newBizName, onValueChange = { newBizName = it }, label = { Text("Business Name*") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("new_business_name_input"))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = newBizCountry, onValueChange = { newBizCountry = it }, label = { Text("Country") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = newBizCurrency, onValueChange = { newBizCurrency = it.uppercase() }, label = { Text("Currency") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    ExposedDropdownMenuBox(
                        expanded = createTypeExpanded,
                        onExpandedChange = { createTypeExpanded = it }
                    ) {
                        OutlinedTextField(
                            value = newProfile.displayName,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Business Type / Industry DNA") },
                            supportingText = { Text(newProfile.highlights) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = createTypeExpanded) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor()
                                .testTag("create_business_type_dropdown")
                        )
                        ExposedDropdownMenu(
                            expanded = createTypeExpanded,
                            onDismissRequest = { createTypeExpanded = false }
                        ) {
                            IndustryProfile.entries.forEach { prof ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(prof.displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                            Text(prof.categoryGroup, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    },
                                    onClick = {
                                        newProfile = prof
                                        createTypeExpanded = false
                                    },
                                    modifier = Modifier.testTag("create_business_type_option_${prof.name}")
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = newBizName.isNotBlank(),
                    modifier = Modifier.testTag("confirm_create_business_button"),
                    onClick = {
                        viewModel.createAdditionalBusiness(
                            name = newBizName.trim(),
                            businessType = newProfile.displayName,
                            industryProfiles = listOf(newProfile.name),
                            currency = newBizCurrency.trim().ifBlank { "TZS" },
                            country = newBizCountry.trim().ifBlank { "Tanzania" }
                        )
                        showCreateBusiness = false
                    }
                ) { Text("Create Workspace") }
            },
            dismissButton = { TextButton(onClick = { showCreateBusiness = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun SettingsEmptyState(
    title: String,
    description: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SettingsMetricCard(
    label: String,
    value: String,
    detail: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.68f))
    ) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                value,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Text(detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun BusinessSettingsEditor(
    biz: Business,
    allBusinesses: List<Business>,
    suiteState: BusinessSuiteUiState,
    canManageSettings: Boolean,
    isSw: Boolean,
    onSwitchBusiness: (String) -> Unit,
    onOpenCreateBusiness: () -> Unit,
    onSaveTaxRate: (TaxRate) -> Unit,
    onDeleteTaxRate: (String) -> Unit,
    onSaveTaxGroup: (TaxGroup) -> Unit,
    onDeleteTaxGroup: (String) -> Unit,
    onSave: (Business, (Result<Unit>) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember(biz.id) { mutableStateOf(biz.name) }
    var bizType by remember(biz.id) { mutableStateOf(biz.businessType) }
    var activeProfiles by remember(biz.id) { mutableStateOf(BusinessDnaEngine.activeProfiles(biz)) }
    var dnaProfileSearch by remember(biz.id) { mutableStateOf("") }
    var dnaProfileMenuExpanded by remember(biz.id) { mutableStateOf(false) }
    var country by remember(biz.id) { mutableStateOf(biz.country) }
    var currency by remember(biz.id) { mutableStateOf(biz.currency.ifBlank { "TZS" }.uppercase()) }
    var fxSummary by remember(biz.id) { mutableStateOf(biz.fxRatesSummary) }
    var fiscalPeriod by remember(biz.id) { mutableStateOf(biz.fiscalPeriodLabel) }
    var timezone by remember(biz.id) { mutableStateOf(biz.timezone) }
    var dateFormat by remember(biz.id) { mutableStateOf(biz.dateFormat.ifBlank { "DD/MM/YYYY" }) }
    var timeFormat by remember(biz.id) { mutableStateOf(biz.timeFormat.takeIf { it in setOf("12H", "24H") } ?: "24H") }
    var dateFormatMenuExpanded by remember(biz.id) { mutableStateOf(false) }
    var timeFormatMenuExpanded by remember(biz.id) { mutableStateOf(false) }
    var quantityPrecision by remember(biz.id) { mutableStateOf(biz.quantityDecimalPlaces.coerceIn(0L, 4L).toString()) }
    var decimalSeparator by remember(biz.id) { mutableStateOf(biz.decimalSeparator.ifBlank { "." }) }
    var groupingSeparator by remember(biz.id) { mutableStateOf(biz.groupingSeparator.ifBlank { "," }) }
    var taxPct by remember(biz.id) { mutableStateOf((biz.taxRateBps / 100.0).toString()) }
    var tin by remember(biz.id) { mutableStateOf(biz.tinNumber) }
    var vat by remember(biz.id) { mutableStateOf(biz.vatNumber) }
    var address by remember(biz.id) { mutableStateOf(biz.address) }
    var latitudeText by remember(biz.id) { mutableStateOf(biz.latitude?.let { String.format(Locale.US, "%.6f", it) }.orEmpty()) }
    var longitudeText by remember(biz.id) { mutableStateOf(biz.longitude?.let { String.format(Locale.US, "%.6f", it) }.orEmpty()) }
    var businessLocationAccuracyMeters by remember(biz.id) { mutableStateOf<Double?>(null) }
    var phone by remember(biz.id) { mutableStateOf(biz.phone) }
    var logoBase64 by remember(biz.id, biz.logoBase64) { mutableStateOf(biz.logoBase64) }
    var logoUrl by remember(biz.id, biz.logoUrl) { mutableStateOf(biz.logoUrl) }
    var logoError by remember(biz.id) { mutableStateOf<String?>(null) }
    var isProcessingLogo by remember(biz.id) { mutableStateOf(false) }
    var isSavingSettings by remember(biz.id) { mutableStateOf(false) }
    var saveError by remember(biz.id) { mutableStateOf<String?>(null) }
    var headerNote by remember(biz.id) { mutableStateOf(biz.receiptHeaderNote) }
    var footer by remember(biz.id) { mutableStateOf(biz.receiptFooter) }
    var showLogoOnReceipt by remember(biz.id) { mutableStateOf(biz.showLogoOnReceipt) }
    var showQrOnReceipt by remember(biz.id) { mutableStateOf(biz.showQrOnReceipt) }
    var showLogoOnQr by remember(biz.id) { mutableStateOf(biz.showLogoOnQr) }
    var receiptQrSize by remember(biz.id) { mutableStateOf(biz.receiptQrSize.ifBlank { "COMPACT" }) }
    var widthMm by remember(biz.id) { mutableStateOf(biz.printerWidthMm) }
    var enableRestaurant by remember(biz.id) { mutableStateOf(biz.enableRestaurantModule) }
    var enablePharmacy by remember(biz.id) { mutableStateOf(biz.enablePharmacyModule) }
    var taxInclusive by remember(biz.id) { mutableStateOf(biz.taxInclusivePricing) }
    var allowNegativeStock by remember(biz.id) { mutableStateOf(biz.allowNegativeStock) }
    var requireMobileMoneyRef by remember(biz.id) { mutableStateOf(biz.requireMobileMoneyRef) }
    var reserveStockForParkedBills by remember(biz.id) { mutableStateOf(biz.reserveStockForParkedBills) }
    var roundOffStepMinor by remember(biz.id) { mutableStateOf(biz.roundOffStepMinor) }
    var parkedBillStaleHoursInput by remember(biz.id) { mutableStateOf(biz.parkedBillStaleHours.coerceAtLeast(1L).toString()) }
    var managerOverridePinInput by remember(biz.id) { mutableStateOf("") }
    var cashierMaxDiscInput by remember(biz.id) { mutableStateOf(biz.cashierMaxDiscountPct.coerceIn(0L, 100L).toString()) }
    var managerMaxDiscInput by remember(biz.id) { mutableStateOf(biz.managerMaxDiscountPct.coerceIn(0L, 100L).toString()) }
    var repeatVisitEveryInput by remember(biz.id) { mutableStateOf(biz.repeatVisitCouponEveryN.coerceAtLeast(0L).toString()) }
    var repeatVisitPercentInput by remember(biz.id) { mutableStateOf(biz.repeatVisitCouponPercent.coerceIn(1L, 100L).toString()) }
    var couponValidityDaysInput by remember(biz.id) { mutableStateOf(biz.couponValidityDays.coerceIn(1L, 3650L).toString()) }
    var offlineConflictPolicy by remember(biz.id) { mutableStateOf(biz.offlineConflictPolicy.ifBlank { "RECONCILE" }) }
    var maxDiscPct by remember(biz.id) { mutableStateOf(biz.profitAlertMaxDiscountPct.toString()) }
    var minMarginPct by remember(biz.id) { mutableStateOf(biz.profitAlertMinMarginPct.toString()) }
    var cashVarLimit by remember(biz.id) { mutableStateOf(biz.profitAlertCashVarianceMinor.toString()) }
    var isResolvingBusinessLocation by remember(biz.id) { mutableStateOf(false) }
    var businessLocationStatus by remember(biz.id) { mutableStateOf<String?>(null) }
    val businessLocationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        ) {
            isResolvingBusinessLocation = true
            businessLocationStatus = null
            requestCurrentBusinessLocation(context.applicationContext) { location ->
                if (location == null) {
                    isResolvingBusinessLocation = false
                    businessLocationStatus = if (isSw) "Eneo halikupatikana. Washa GPS na ujaribu tena." else "Location unavailable. Turn on device location and try again."
                } else {
                    scope.launch {
                        val details = withContext(Dispatchers.IO) {
                            resolveBusinessLocation(context.applicationContext, location)
                        }
                        address = details.address
                        latitudeText = String.format(Locale.US, "%.6f", location.latitude)
                        longitudeText = String.format(Locale.US, "%.6f", location.longitude)
                        businessLocationAccuracyMeters = location.accuracy.toDouble().takeIf { it.isFinite() && it >= 0.0 }
                        if (details.country.isNotBlank()) country = details.country
                        timezone = TimeZone.getDefault().id
                        isResolvingBusinessLocation = false
                        businessLocationStatus = if (isSw) {
                            "Eneo limewekwa kutoka kifaa hiki. Hakuna ufuatiliaji wa nyuma unaofanyika."
                        } else {
                            "Location filled from this device. No background tracking is used."
                        }
                    }
                }
            }
        } else {
            businessLocationStatus = if (isSw) "Ruhusa ya eneo haijatolewa." else "Location permission was not granted."
        }
    }

    // Prefixes, Automated Reminders & Backup Cadence
    var prefixSale by remember(biz.id) { mutableStateOf(biz.prefixFor("SALE")) }
    var prefixPurchase by remember(biz.id) { mutableStateOf(biz.prefixFor("PURCHASE")) }
    var prefixExpense by remember(biz.id) { mutableStateOf(biz.prefixFor("EXPENSE")) }
    var prefixOrder by remember(biz.id) { mutableStateOf(biz.prefixFor("ORDER")) }
    var prefixProforma by remember(biz.id) { mutableStateOf(biz.prefixFor("PROFORMA")) }
    var prefixChallan by remember(biz.id) { mutableStateOf(biz.prefixFor("CHALLAN")) }
    var prefixPaymentIn by remember(biz.id) { mutableStateOf(biz.prefixFor("PAYMENT_IN")) }
    var prefixPaymentOut by remember(biz.id) { mutableStateOf(biz.prefixFor("PAYMENT_OUT")) }
    var reminderWhatsapp by remember(biz.id) { mutableStateOf(biz.reminderWhatsappEnabled) }
    var reminderSms by remember(biz.id) { mutableStateOf(biz.reminderSmsEnabled) }
    var reminderPush by remember(biz.id) { mutableStateOf(biz.reminderPushEnabled) }
    var debtLockScreenMasked by remember(biz.id) { mutableStateOf(biz.debtReminderLockScreenMasked) }
    var debtQuietStartInput by remember(biz.id) { mutableStateOf(biz.debtReminderQuietStartHour.coerceIn(0, 23).toString()) }
    var debtQuietEndInput by remember(biz.id) { mutableStateOf(biz.debtReminderQuietEndHour.coerceIn(0, 23).toString()) }
    var debtGraceDaysInput by remember(biz.id) { mutableStateOf(biz.debtOverdueGraceDays.coerceIn(0L, 90L).toString()) }
    var defaultCreditTermsInput by remember(biz.id) { mutableStateOf(biz.defaultCreditTermsDays.coerceIn(1L, 365L).toString()) }
    var debtTemplateEn by remember(biz.id) { mutableStateOf(biz.debtReminderTemplateEn) }
    var debtTemplateSw by remember(biz.id) { mutableStateOf(biz.debtReminderTemplateSw) }
    var autoBackupFrequency by remember(biz.id) { mutableStateOf(biz.autoBackupFrequency.ifBlank { "OFF" }) }

    var showTaxRateDialog by remember { mutableStateOf(false) }
    var editingTaxRate by remember { mutableStateOf<TaxRate?>(null) }
    var showTaxGroupDialog by remember { mutableStateOf(false) }
    var editingTaxGroup by remember { mutableStateOf<TaxGroup?>(null) }

    val taxRateResult = remember(taxPct) { parseTaxRateBasisPoints(taxPct) }
    val isTimezoneValid = remember(timezone) { isSupportedTimeZoneId(timezone) }
    val currencyValid = remember(currency) { isSupportedCurrencyCode(currency) }
    val quantityPrecisionResult = remember(quantityPrecision) { parseLongInRange(quantityPrecision, 0L, 4L) }
    val maxDiscountResult = remember(maxDiscPct) { parseLongInRange(maxDiscPct, 1L, 90L) }
    val minMarginResult = remember(minMarginPct) { parseLongInRange(minMarginPct, 0L, 80L) }
    val cashVarianceResult = remember(cashVarLimit) { parseLongInRange(cashVarLimit, 0L, Long.MAX_VALUE) }
    val separatorsValid = remember(decimalSeparator, groupingSeparator) {
        isSupportedSeparatorPair(decimalSeparator, groupingSeparator)
    }

    val logoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            // Image decoding/compression can be expensive for full-resolution gallery photos.
            // Keep it off the Compose/UI thread so the settings screen cannot freeze or appear blank.
            isProcessingLogo = true
            logoError = null
            scope.launch {
                try {
                    val result = withContext(Dispatchers.IO) {
                        BusinessLogoUtils.processPickedLogoBase64(context.applicationContext, uri)
                    }
                    result
                        .onSuccess { encoded ->
                            logoBase64 = encoded
                            logoError = null
                        }
                        .onFailure { err ->
                            logoError = err.localizedMessage ?: "Failed to process selected logo image"
                        }
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    logoError = error.localizedMessage ?: "Failed to process selected logo image"
                } finally {
                    isProcessingLogo = false
                }
            }
        }
    }

    val posColors = LocalPosColors.current

    val cardBorder = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

    Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!canManageSettings) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Text(
                    if (isSw) "Ufikiaji wa kutazama pekee • Unaweza kukagua wasifu huu, lakini ni mtumiaji mwenye MANAGE_SETTINGS pekee anayeweza kuubadilisha na kuuhifadhi."
                    else "View-only access • You can review this business profile, but only a user with MANAGE_SETTINGS can change and save it.",
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
        // Multi-Business Workspaces Card
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = cardBorder
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BusinessLogoBadge(
                            logoBase64 = logoBase64,
                            businessName = name.ifBlank { biz.name },
                            logoUrl = logoUrl,
                            sizeDp = 34.dp,
                            cornerRadius = 8.dp
                        )
                        Column {
                            Text("Business Workspaces (${allBusinesses.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("Active: ${biz.name}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                        }
                    }
                    OutlinedButton(enabled = canManageSettings, onClick = onOpenCreateBusiness, modifier = Modifier.testTag("settings_create_business_button")) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New")
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    allBusinesses.forEach { b ->
                        FilterChip(
                            selected = b.id == biz.id,
                            onClick = { onSwitchBusiness(b.id) },
                            label = { Text("${b.name} (${b.currency})") }
                        )
                    }
                }
            }
        }

        // Business Logo & Brand Identity Card (Zero-Permission Photo Picker + Auto-Scale)
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = cardBorder
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Business, contentDescription = null, tint = posColors.accentBlue)
                    Text("Business Logo & Brand Identity", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BusinessLogoBadge(
                        logoBase64 = logoBase64,
                        businessName = name.ifBlank { biz.name },
                        logoUrl = logoUrl,
                        sizeDp = 76.dp,
                        modifier = Modifier.testTag("settings_logo_preview")
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (logoBase64.isNotBlank() || logoUrl.isNotBlank()) "Circular business logo ready (up to 1 MB, cropped to fit header & receipts)" else "Upload a business logo (up to 1 MB, fitted in a circle)",
                            style = MaterialTheme.typography.bodySmall,
                            color = posColors.mutedText
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                enabled = canManageSettings && !isProcessingLogo,
                                onClick = {
                                    logoPickerLauncher.launch(arrayOf("image/*"))
                                },
                                modifier = Modifier.testTag("upload_business_logo_button")
                            ) {
                                if (isProcessingLogo) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    when {
                                        isProcessingLogo -> "Processing logo..."
                                        logoBase64.isBlank() && logoUrl.isBlank() -> "Upload Logo"
                                        else -> "Change Logo"
                                    }
                                )
                            }
                            if ((logoBase64.isNotBlank() || logoUrl.isNotBlank()) && canManageSettings) {
                                TextButton(
                                    onClick = {
                                        logoBase64 = ""
                                        logoUrl = ""
                                        logoError = null
                                    },
                                    modifier = Modifier.testTag("remove_business_logo_button")
                                ) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp), tint = posColors.danger)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Remove", color = posColors.danger)
                                }
                            }
                        }
                    }
                }
                logoError?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = posColors.danger)
                }
            }
        }

        // Core Business Profile Card
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = cardBorder
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Registered Business Profile", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    enabled = canManageSettings,value = name, onValueChange = { name = it }, label = { Text("Business Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                @OptIn(ExperimentalMaterial3Api::class)
                run {
                    var bizTypeExpanded by remember { mutableStateOf(false) }
                    ExposedDropdownMenuBox(
                        expanded = bizTypeExpanded && canManageSettings,
                        onExpandedChange = { if (canManageSettings) bizTypeExpanded = it }
                    ) {
                        OutlinedTextField(
                            enabled = canManageSettings,
                            value = bizType,
                            onValueChange = { typed ->
                                bizType = typed
                                BusinessDnaEngine.findMatchingProfile(typed)?.let { matched ->
                                    activeProfiles = activeProfiles + matched
                                }
                            },
                            label = { Text("Business Type / Category") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = bizTypeExpanded && canManageSettings) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor()
                                .testTag("settings_business_type_input")
                        )
                        ExposedDropdownMenu(
                            expanded = bizTypeExpanded && canManageSettings,
                            onDismissRequest = { bizTypeExpanded = false }
                        ) {
                            IndustryProfile.entries.forEach { prof ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(prof.displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                            Text(prof.highlights, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText, maxLines = 1)
                                        }
                                    },
                                    onClick = {
                                        bizType = prof.displayName
                                        activeProfiles = activeProfiles + prof
                                        if (prof == IndustryProfile.RESTAURANT || prof == IndustryProfile.HOSPITALITY) enableRestaurant = true
                                        if (prof == IndustryProfile.PHARMACY || prof == IndustryProfile.HEALTHCARE) enablePharmacy = true
                                        bizTypeExpanded = false
                                    },
                                    modifier = Modifier.testTag("settings_business_type_option_${prof.name}")
                                )
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                    enabled = canManageSettings,value = country, onValueChange = { country = it }, label = { Text("Country") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(
                        enabled = canManageSettings,
                        value = currency,
                        onValueChange = { currency = it.uppercase().filter(Char::isLetter).take(3) },
                        label = { Text("Base Currency (ISO 4217)") },
                        isError = !currencyValid,
                        supportingText = {
                            if (!currencyValid) Text("Enter a three-letter currency code, for example TZS or USD.")
                        },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("TZS", "KES", "UGX", "USD", "EUR", "GBP").forEach { code ->
                        FilterChip(
                            enabled = canManageSettings,
                            selected = currency == code,
                            onClick = { currency = code },
                            label = { Text(code) },
                            modifier = Modifier.testTag("currency_preset_$code")
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                    enabled = canManageSettings,value = fxSummary, onValueChange = { fxSummary = it }, label = { Text("FX Rates (e.g. USD=2650;KES=20.5)") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(
                    enabled = canManageSettings,value = fiscalPeriod, onValueChange = { fiscalPeriod = it }, label = { Text("Fiscal Period") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        enabled = canManageSettings,
                        value = timezone,
                        onValueChange = { timezone = it },
                        label = { Text("Timezone") },
                        isError = !isTimezoneValid,
                        supportingText = {
                            if (!isTimezoneValid) Text("Use a valid IANA timezone, for example Europe/London.")
                        },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        enabled = canManageSettings,
                        value = taxPct,
                        onValueChange = { value -> taxPct = value.filter { it.isDigit() || it == '.' } },
                        label = { Text("VAT / Tax %") },
                        isError = !taxRateResult.isSuccess,
                        supportingText = {
                            if (!taxRateResult.isSuccess) {
                                Text(taxRateResult.exceptionOrNull()?.message ?: "Enter a tax rate from 0% to 50%.")
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text("Regional display & quantity precision", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Date format", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                        Box {
                            OutlinedButton(
                                enabled = canManageSettings,
                                onClick = { dateFormatMenuExpanded = true },
                                modifier = Modifier.fillMaxWidth().testTag("settings_date_format_selector")
                            ) {
                                Text(dateFormat)
                            }
                            DropdownMenu(
                                expanded = dateFormatMenuExpanded,
                                onDismissRequest = { dateFormatMenuExpanded = false }
                            ) {
                                listOf("DD/MM/YYYY", "MM/DD/YYYY", "YYYY-MM-DD").forEach { format ->
                                    DropdownMenuItem(
                                        text = { Text(format) },
                                        onClick = {
                                            dateFormat = format
                                            dateFormatMenuExpanded = false
                                        },
                                        modifier = Modifier.testTag("settings_date_format_${format.lowercase().replace('/', '_').replace('-', '_')}")
                                    )
                                }
                            }
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Quantity decimal places", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            (0L..4L).forEach { precision ->
                                FilterChip(
                                    enabled = canManageSettings,
                                    selected = quantityPrecision == precision.toString(),
                                    onClick = { quantityPrecision = precision.toString() },
                                    label = { Text(precision.toString()) }
                                )
                            }
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Time format", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                    Box {
                        OutlinedButton(
                            enabled = canManageSettings,
                            onClick = { timeFormatMenuExpanded = true },
                            modifier = Modifier.testTag("settings_time_format_selector")
                        ) {
                            Text(if (timeFormat == "12H") "12-hour (AM/PM)" else "24-hour")
                        }
                        DropdownMenu(
                            expanded = timeFormatMenuExpanded,
                            onDismissRequest = { timeFormatMenuExpanded = false }
                        ) {
                            listOf("12H" to "12-hour (AM/PM)", "24H" to "24-hour").forEach { (value, label) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    onClick = {
                                        timeFormat = value
                                        timeFormatMenuExpanded = false
                                    },
                                    modifier = Modifier.testTag("settings_time_format_${value.lowercase()}")
                                )
                            }
                        }
                    }
                    Text(if (timeFormat == "12H") "Example: 08:30 PM" else "Example: 20:30", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("Decimal separator", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("." to "1.25", "," to "1,25").forEach { (value, label) ->
                                FilterChip(
                            enabled = canManageSettings,selected = decimalSeparator == value, onClick = { decimalSeparator = value }, label = { Text(label) })
                            }
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text("Grouping separator", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("," to "1,000", " " to "1 000", "'" to "1'000").forEach { (value, label) ->
                                FilterChip(
                            enabled = canManageSettings,selected = groupingSeparator == value, onClick = { groupingSeparator = value }, label = { Text(label) })
                            }
                        }
                    }
                }
                if (!separatorsValid) {
                    Text(
                        "Decimal and grouping separators must be different.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                    enabled = canManageSettings,value = tin, onValueChange = { tin = it }, label = { Text("TIN Number") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(
                    enabled = canManageSettings,value = vat, onValueChange = { vat = it }, label = { Text("VAT / VRN") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                    enabled = canManageSettings,value = address, onValueChange = { address = it }, label = { Text("Address") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(
                    enabled = canManageSettings,value = phone, onValueChange = { phone = it }, label = { Text("Phone") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        enabled = canManageSettings,
                        value = latitudeText,
                        onValueChange = { latitudeText = it },
                        label = { Text("Latitude") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        enabled = canManageSettings,
                        value = longitudeText,
                        onValueChange = { longitudeText = it },
                        label = { Text("Longitude") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedButton(
                    enabled = canManageSettings && !isResolvingBusinessLocation,
                    onClick = {
                        businessLocationPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth().testTag("business_use_current_location")
                ) {
                    if (isResolvingBusinessLocation) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        when {
                            isResolvingBusinessLocation && isSw -> "Inatafuta eneo..."
                            isResolvingBusinessLocation -> "Finding location..."
                            isSw -> "Tumia eneo langu la sasa"
                            else -> "Use current location"
                        }
                    )
                }
                Text(
                    businessLocationStatus ?: if (isSw) {
                        "Tumia GPS mara moja kujaza anwani na nchi. Saa za eneo zitatumia mpangilio wa kifaa."
                    } else {
                        "Use GPS once to fill the address and country. Time zone follows this device's setting."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (businessLocationStatus?.contains("not granted", ignoreCase = true) == true || businessLocationStatus?.contains("unavailable", ignoreCase = true) == true || businessLocationStatus?.contains("haijatolewa", ignoreCase = true) == true || businessLocationStatus?.contains("halikupatikana", ignoreCase = true) == true) MaterialTheme.colorScheme.error else posColors.mutedText
                )
            }
        }

        // Receipt Template & Compact QR Optimization Card
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = cardBorder
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, tint = posColors.accentBlue)
                    Text("Receipt Template & Compact QR Layout", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                OutlinedTextField(
                    enabled = canManageSettings,
                    value = headerNote,
                    onValueChange = { headerNote = it },
                    label = { Text("Receipt Header / Tagline (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("receipt_header_note_input")
                )
                OutlinedTextField(
                    enabled = canManageSettings,
                    value = footer,
                    onValueChange = { footer = it },
                    label = { Text("Receipt Footer Message") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("receipt_footer_input")
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Show small business logo on receipts", style = MaterialTheme.typography.bodySmall)
                    Switch(enabled = canManageSettings, checked = showLogoOnReceipt, onCheckedChange = { showLogoOnReceipt = it }, modifier = Modifier.testTag("toggle_logo_on_receipt"))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Include compact QR verification badge", style = MaterialTheme.typography.bodySmall)
                    Switch(enabled = canManageSettings, checked = showQrOnReceipt, onCheckedChange = { showQrOnReceipt = it }, modifier = Modifier.testTag("toggle_qr_on_receipt"))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Show uploaded business logo inside generated QR codes", style = MaterialTheme.typography.bodySmall)
                    Switch(
                        enabled = canManageSettings && logoBase64.isNotBlank(),
                        checked = showLogoOnQr,
                        onCheckedChange = { showLogoOnQr = it },
                        modifier = Modifier.testTag("toggle_logo_on_qr")
                    )
                }
                if (logoBase64.isBlank()) {
                    Text(
                        "Upload a business logo to enable QR branding.",
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.mutedText
                    )
                }
                if (showQrOnReceipt) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.QrCode2, contentDescription = null, tint = posColors.mutedText, modifier = Modifier.size(18.dp))
                        Text("QR Scale:", style = MaterialTheme.typography.labelMedium)
                        listOf("SMALL" to "Small", "COMPACT" to "Compact", "STANDARD" to "Standard").forEach { (code, label) ->
                            FilterChip(
                            enabled = canManageSettings,
                                selected = receiptQrSize.equals(code, ignoreCase = true),
                                onClick = { receiptQrSize = code },
                                label = { Text(label) },
                                modifier = Modifier.testTag("qr_size_chip_$code")
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Thermal Paper:", style = MaterialTheme.typography.labelMedium)
                    FilterChip(
                            enabled = canManageSettings,selected = widthMm == 58L, onClick = { widthMm = 58L }, label = { Text("58mm") })
                    FilterChip(
                            enabled = canManageSettings,selected = widthMm == 80L, onClick = { widthMm = 80L }, label = { Text("80mm") })
                }

                // Live compact receipt badge preview
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = cardBorder,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Live Receipt Proportion Preview", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (showLogoOnReceipt) {
                BusinessLogoBadge(
                    logoBase64 = logoBase64,
                    businessName = name.ifBlank { biz.name },
                    logoUrl = logoUrl,
                    sizeDp = 34.dp,
                                    cornerRadius = 7.dp
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Text(name.ifBlank { "Business Name" }, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                if (headerNote.isNotBlank()) {
                                    Text(headerNote, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                }
                                Text(footer.ifBlank { "Thank you for your business!" }, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText, maxLines = 1)
                            }
                            if (showQrOnReceipt) {
                                QrMatrixCanvas(
                                    content = "UPOS:PREVIEW:${biz.id.take(8)}",
                                    sizeDp = BusinessLogoUtils.resolveReceiptQrSizeDp(receiptQrSize),
                                    showBrandLogo = showLogoOnQr,
                                    logoBase64 = logoBase64
                                )
                            }
                        }
                    }
                }
            }
        }

        // Engine 04: Universal Business DNA (15 Simultaneous Industry Profiles)
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = cardBorder
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Universal Business DNA (${activeProfiles.size}/${IndustryProfile.entries.size} Active)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text("Activate any combination of industry profiles simultaneously without hard-coded silos.", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                val activeProfileSummary = activeProfiles
                    .sortedBy { it.displayName }
                    .take(3)
                    .joinToString(" · ") { it.displayName }
                Text(
                    text = if (activeProfiles.size > 3) "$activeProfileSummary +${activeProfiles.size - 3} more" else activeProfileSummary,
                    style = MaterialTheme.typography.labelSmall,
                    color = posColors.mutedText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                ExposedDropdownMenuBox(
                    expanded = dnaProfileMenuExpanded && canManageSettings,
                    onExpandedChange = { if (canManageSettings) dnaProfileMenuExpanded = it },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        enabled = canManageSettings,
                        value = dnaProfileSearch,
                        onValueChange = {
                            dnaProfileSearch = it
                            dnaProfileMenuExpanded = true
                        },
                        label = { Text("Search industry profiles (${IndustryProfile.entries.size})") },
                        placeholder = { Text("Try retail, stationery, healthcare...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = dnaProfileMenuExpanded && canManageSettings) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().menuAnchor().testTag("settings_dna_profile_search")
                    )
                    val query = dnaProfileSearch.trim()
                    val matchingProfiles = IndustryProfile.entries.filter { profile ->
                        query.isBlank() || profile.displayName.contains(query, ignoreCase = true) ||
                            profile.categoryGroup.contains(query, ignoreCase = true) ||
                            profile.highlights.contains(query, ignoreCase = true)
                    }
                    ExposedDropdownMenu(
                        expanded = dnaProfileMenuExpanded && canManageSettings,
                        onDismissRequest = { dnaProfileMenuExpanded = false }
                    ) {
                        if (matchingProfiles.isEmpty()) {
                            DropdownMenuItem(
                                text = { Text("No matching industry profiles") },
                                enabled = false,
                                onClick = {}
                            )
                        } else {
                            matchingProfiles.groupBy { it.categoryGroup }.toSortedMap().forEach { (group, profiles) ->
                                Text(
                                    group,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.accentBlue,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                                profiles.forEach { profile ->
                                    val selected = activeProfiles.contains(profile)
                                    DropdownMenuItem(
                                        text = {
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(profile.displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                                Text(profile.highlights, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        },
                                        leadingIcon = {
                                            Checkbox(checked = selected, onCheckedChange = null, enabled = canManageSettings)
                                        },
                                        onClick = {
                                            val next = if (selected && activeProfiles.size > 1) activeProfiles - profile else activeProfiles + profile
                                            activeProfiles = next
                                            if (next.contains(IndustryProfile.RESTAURANT) || next.contains(IndustryProfile.HOSPITALITY)) enableRestaurant = true
                                            if (next.contains(IndustryProfile.PHARMACY) || next.contains(IndustryProfile.HEALTHCARE)) enablePharmacy = true
                                        },
                                        modifier = Modifier.testTag("dna_profile_${profile.name}")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Engine 03: Profit Protection Thresholds
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = cardBorder
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Profit Protection Guardrail Thresholds", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        enabled = canManageSettings,
                        value = maxDiscPct,
                        onValueChange = { maxDiscPct = it.filter(Char::isDigit).take(2) },
                        label = { Text("Max Discount %") },
                        isError = !maxDiscountResult.isSuccess,
                        supportingText = { if (!maxDiscountResult.isSuccess) Text("1–90%") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        enabled = canManageSettings,
                        value = minMarginPct,
                        onValueChange = { minMarginPct = it.filter(Char::isDigit).take(2) },
                        label = { Text("Min Margin %") },
                        isError = !minMarginResult.isSuccess,
                        supportingText = { if (!minMarginResult.isSuccess) Text("0–80%") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        enabled = canManageSettings,
                        value = cashVarLimit,
                        onValueChange = { cashVarLimit = it.filter(Char::isDigit).take(19) },
                        label = { Text("Cash Var Limit (minor units)") },
                        isError = !cashVarianceResult.isSuccess,
                        supportingText = { if (!cashVarianceResult.isSuccess) Text("Enter a non-negative whole number.") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = cardBorder
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Configurable Industry Modules", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Restaurant & Hospitality (Tables & KDS)", style = MaterialTheme.typography.bodySmall)
                    Switch(enabled = canManageSettings, checked = enableRestaurant, onCheckedChange = { enableRestaurant = it }, modifier = Modifier.testTag("toggle_restaurant_module"))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Pharmacy & Medical (Rx, FEFO, Quarantine)", style = MaterialTheme.typography.bodySmall)
                    Switch(enabled = canManageSettings, checked = enablePharmacy, onCheckedChange = { enablePharmacy = it }, modifier = Modifier.testTag("toggle_pharmacy_module"))
                }
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            if (isSw) "Enterprise ERP (HR, Mali, Magari, Miradi & QC)" else "Enterprise ERP (HR, Assets, Fleet, Projects & QC)",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            if (isSw) "Moduli zote za ERP zimefunguliwa kwa biashara hii (bila viwango)." else "All ERP modules are unlocked for this workspace.",
                            style = MaterialTheme.typography.labelSmall,
                            color = posColors.mutedText
                        )
                    }
                    Box(modifier = Modifier.testTag("settings_erp_unlocked_badge")) {
                        PosStatusBadge(
                            label = if (isSw) "IMEFUNGULIWA" else "UNLOCKED",
                            foreground = posColors.success,
                            container = posColors.successContainer
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Tax-Inclusive Catalog Pricing", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            if (isSw) {
                                if (taxInclusive) "VAT hutolewa ndani ya bei; jumla haiongezeki." else "VAT huongezwa juu ya bei iliyowekwa."
                            } else {
                                if (taxInclusive) "VAT is extracted from the price; the total stays fixed." else "VAT is added on top of the listed price."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = posColors.mutedText
                        )
                    }
                    Switch(
                        enabled = canManageSettings,
                        checked = taxInclusive,
                        onCheckedChange = { taxInclusive = it },
                        modifier = Modifier.testTag("tax_inclusive_pricing_switch")
                    )
                }
            }
        }

        // POS Billing Terminal Policy Card
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = cardBorder
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("POS Terminal Policy", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text("Controls stock rules, Mobile Money refs, parked bills, role discount caps, and round-off.", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Allow selling without stock", style = MaterialTheme.typography.bodySmall)
                    Switch(enabled = canManageSettings, checked = allowNegativeStock, onCheckedChange = { allowNegativeStock = it }, modifier = Modifier.testTag("toggle_allow_negative_stock"))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Require Mobile Money transaction reference", style = MaterialTheme.typography.bodySmall)
                    Switch(enabled = canManageSettings, checked = requireMobileMoneyRef, onCheckedChange = { requireMobileMoneyRef = it }, modifier = Modifier.testTag("toggle_require_momo_ref"))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Reserve stock for parked/held bills", style = MaterialTheme.typography.bodySmall)
                    Switch(enabled = canManageSettings, checked = reserveStockForParkedBills, onCheckedChange = { reserveStockForParkedBills = it }, modifier = Modifier.testTag("toggle_reserve_parked_stock"))
                }
                Text("Default Round-Off Step ($currency)", style = MaterialTheme.typography.labelMedium)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0L to "Off", 1L to "1", 10L to "10", 50L to "50", 100L to "100").forEach { (step, lbl) ->
                        FilterChip(
                            enabled = canManageSettings,
                            selected = roundOffStepMinor == step,
                            onClick = { roundOffStepMinor = step },
                            label = { Text(lbl) },
                            modifier = Modifier.testTag("pos_round_step_$step")
                        )
                    }
                }
                Text("Offline Stock Conflict Rule", style = MaterialTheme.typography.labelMedium)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("RECONCILE" to "Flag & Reconcile", "ACCEPT_NEGATIVE" to "Accept & Negative Stock").forEach { (policy, lbl) ->
                        FilterChip(
                            enabled = canManageSettings,
                            selected = offlineConflictPolicy == policy,
                            onClick = { offlineConflictPolicy = policy },
                            label = { Text(lbl) },
                            modifier = Modifier.testTag("pos_conflict_${policy.lowercase()}")
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        enabled = canManageSettings,
                        value = parkedBillStaleHoursInput,
                        onValueChange = { parkedBillStaleHoursInput = it.filter(Char::isDigit).take(3) },
                        label = { Text("Stale Hold Hours") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("pos_stale_hours_input")
                    )
                    OutlinedTextField(
                        enabled = canManageSettings,
                        value = managerOverridePinInput,
                        onValueChange = { managerOverridePinInput = it.filter(Char::isDigit).take(8) },
                        label = { Text("Manager PIN") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("pos_manager_pin_input")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        enabled = canManageSettings,
                        value = cashierMaxDiscInput,
                        onValueChange = { cashierMaxDiscInput = it.filter(Char::isDigit).take(3) },
                        label = { Text("Cashier Max Disc %") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("pos_cashier_max_disc_input")
                    )
                    OutlinedTextField(
                        enabled = canManageSettings,
                        value = managerMaxDiscInput,
                        onValueChange = { managerMaxDiscInput = it.filter(Char::isDigit).take(3) },
                        label = { Text("Manager Max Disc %") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("pos_manager_max_disc_input")
                    )
                }
                Text(
                    if (isSw) "Kuponi za wateja wa kurudia" else "Repeat-visit coupons",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    if (isSw) "Ziweke 0 ili kuzima; kuponi hutolewa kwa kila ziara iliyowekwa." else "Set visits to 0 to disable. Coupons are issued at each configured visit milestone.",
                    style = MaterialTheme.typography.labelSmall,
                    color = posColors.mutedText
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        enabled = canManageSettings,
                        value = repeatVisitEveryInput,
                        onValueChange = { repeatVisitEveryInput = it.filter(Char::isDigit).take(5) },
                        label = { Text(if (isSw) "Kila ziara N (0 = zima)" else "Every N visits (0 = off)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("repeat_coupon_every_n_input")
                    )
                    OutlinedTextField(
                        enabled = canManageSettings,
                        value = repeatVisitPercentInput,
                        onValueChange = { repeatVisitPercentInput = it.filter(Char::isDigit).take(3) },
                        label = { Text(if (isSw) "Punguzo la kuponi %" else "Coupon discount %") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("repeat_coupon_percent_input")
                    )
                    OutlinedTextField(
                        enabled = canManageSettings,
                        value = couponValidityDaysInput,
                        onValueChange = { couponValidityDaysInput = it.filter(Char::isDigit).take(4) },
                        label = { Text(if (isSw) "Muda wa siku" else "Validity days") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("repeat_coupon_validity_days_input")
                    )
                }
            }
        }
        // Transaction Numbering Prefixes Card
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = cardBorder
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Transaction Numbering Prefixes", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text("Customize automatic prefixes for invoices, purchases, expenses, orders, and receipts.", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(enabled = canManageSettings, value = prefixSale, onValueChange = { prefixSale = it.uppercase().take(10) }, label = { Text("Sale Invoice") }, singleLine = true, modifier = Modifier.weight(1f).testTag("prefix_input_SALE"))
                    OutlinedTextField(enabled = canManageSettings, value = prefixPurchase, onValueChange = { prefixPurchase = it.uppercase().take(10) }, label = { Text("Purchase") }, singleLine = true, modifier = Modifier.weight(1f).testTag("prefix_input_PURCHASE"))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(enabled = canManageSettings, value = prefixExpense, onValueChange = { prefixExpense = it.uppercase().take(10) }, label = { Text("Expense") }, singleLine = true, modifier = Modifier.weight(1f).testTag("prefix_input_EXPENSE"))
                    OutlinedTextField(enabled = canManageSettings, value = prefixOrder, onValueChange = { prefixOrder = it.uppercase().take(10) }, label = { Text("Sale Order") }, singleLine = true, modifier = Modifier.weight(1f).testTag("prefix_input_ORDER"))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(enabled = canManageSettings, value = prefixProforma, onValueChange = { prefixProforma = it.uppercase().take(10) }, label = { Text("Proforma") }, singleLine = true, modifier = Modifier.weight(1f).testTag("prefix_input_PROFORMA"))
                    OutlinedTextField(enabled = canManageSettings, value = prefixChallan, onValueChange = { prefixChallan = it.uppercase().take(10) }, label = { Text("Delivery Challan") }, singleLine = true, modifier = Modifier.weight(1f).testTag("prefix_input_CHALLAN"))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(enabled = canManageSettings, value = prefixPaymentIn, onValueChange = { prefixPaymentIn = it.uppercase().take(10) }, label = { Text("Payment-In") }, singleLine = true, modifier = Modifier.weight(1f).testTag("prefix_input_PAYMENT_IN"))
                    OutlinedTextField(enabled = canManageSettings, value = prefixPaymentOut, onValueChange = { prefixPaymentOut = it.uppercase().take(10) }, label = { Text("Payment-Out") }, singleLine = true, modifier = Modifier.weight(1f).testTag("prefix_input_PAYMENT_OUT"))
                }
            }
        }

        // Custom Tax Rates & Composite Tax Groups Card
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = cardBorder
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Tax Rates (${suiteState.taxRates.size}) & Tax Groups (${suiteState.taxGroups.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("Configure VAT, GST, Excise, or composite regional tax groups.", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        enabled = canManageSettings,
                        onClick = { editingTaxRate = null; showTaxRateDialog = true },
                        modifier = Modifier.weight(1f).testTag("settings_add_tax_rate_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Tax Rate")
                    }
                    OutlinedButton(
                        enabled = canManageSettings,
                        onClick = { editingTaxGroup = null; showTaxGroupDialog = true },
                        modifier = Modifier.weight(1f).testTag("settings_add_tax_group_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Tax Group")
                    }
                }
                if (suiteState.taxRates.isEmpty() && suiteState.taxGroups.isEmpty()) {
                    Text(
                        "No custom tax rates defined yet — default workspace rate (${(biz.taxRateBps / 100.0)}%) applies.",
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.mutedText
                    )
                }
                suiteState.taxRates.forEach { rate ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "${rate.name} • ${"%.2f".format(rate.rateBps / 100.0)}% (${rate.taxType})" +
                                        if (rate.isDefault) " • Default" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    if (rate.isActive) "Active tax slab" else "Inactive",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.mutedText
                                )
                            }
                            if (canManageSettings) {
                                Row {
                                    IconButton(onClick = { editingTaxRate = rate; showTaxRateDialog = true }) {
                                        Icon(Icons.Filled.Edit, contentDescription = "Edit tax rate", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { onDeleteTaxRate(rate.id) }) {
                                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete tax rate", tint = posColors.danger, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
                suiteState.taxGroups.forEach { group ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Group: ${group.name} • ${"%.2f".format(group.combinedRateBps / 100.0)}%" +
                                        if (group.isDefault) " • Default" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    "${group.componentRateIds.size} tax rate(s) combined",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.mutedText
                                )
                            }
                            if (canManageSettings) {
                                Row {
                                    IconButton(onClick = { editingTaxGroup = group; showTaxGroupDialog = true }) {
                                        Icon(Icons.Filled.Edit, contentDescription = "Edit tax group", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { onDeleteTaxGroup(group.id) }) {
                                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete tax group", tint = posColors.danger, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Automated Reminders & Auto-Backup Schedule Card
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = cardBorder
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (isSw) "Vikumbusho vya Madeni na Hifadhi" else "Customer Credit, Smart Reminders & Auto-Backup", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("WhatsApp payment due reminders", style = MaterialTheme.typography.bodySmall)
                    Switch(enabled = canManageSettings, checked = reminderWhatsapp, onCheckedChange = { reminderWhatsapp = it }, modifier = Modifier.testTag("reminder_whatsapp_toggle"))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("SMS payment due reminders", style = MaterialTheme.typography.bodySmall)
                    Switch(enabled = canManageSettings, checked = reminderSms, onCheckedChange = { reminderSms = it }, modifier = Modifier.testTag("reminder_sms_toggle"))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("In-app low stock & overdue push alerts", style = MaterialTheme.typography.bodySmall)
                    Switch(enabled = canManageSettings, checked = reminderPush, onCheckedChange = { reminderPush = it }, modifier = Modifier.testTag("reminder_push_toggle"))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (isSw) "Ficha majina kwenye skrini iliyofungwa" else "Hide debt amounts on lock screen", style = MaterialTheme.typography.bodySmall)
                        Text(if (isSw) "Hutumia muhtasari wa faragha (VISIBILITY_PRIVATE)" else "Uses privacy-safe public fallback text", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                    }
                    Switch(enabled = canManageSettings, checked = debtLockScreenMasked, onCheckedChange = { debtLockScreenMasked = it }, modifier = Modifier.testTag("debt_reminder_lock_screen_switch"))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        enabled = canManageSettings,
                        value = defaultCreditTermsInput,
                        onValueChange = { defaultCreditTermsInput = it.filter(Char::isDigit).take(3) },
                        label = { Text("Default Terms (days)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("default_credit_terms_input")
                    )
                    OutlinedTextField(
                        enabled = canManageSettings,
                        value = debtGraceDaysInput,
                        onValueChange = { debtGraceDaysInput = it.filter(Char::isDigit).take(2) },
                        label = { Text("Overdue Grace (days)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("debt_grace_days_input")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        enabled = canManageSettings,
                        value = debtQuietStartInput,
                        onValueChange = { debtQuietStartInput = it.filter(Char::isDigit).take(2) },
                        label = { Text("Quiet Start Hr (0-23)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("debt_quiet_start_input")
                    )
                    OutlinedTextField(
                        enabled = canManageSettings,
                        value = debtQuietEndInput,
                        onValueChange = { debtQuietEndInput = it.filter(Char::isDigit).take(2) },
                        label = { Text("Quiet End Hr (0-23)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("debt_quiet_end_input")
                    )
                }
                OutlinedTextField(
                    enabled = canManageSettings,
                    value = debtTemplateEn,
                    onValueChange = { debtTemplateEn = it },
                    label = { Text("Reminder Template (English)") },
                    supportingText = { Text("Placeholders: {customerName}, {businessName}, {amount}, {invoiceRef}, {dueDate}") },
                    modifier = Modifier.fillMaxWidth().testTag("debt_template_en_input")
                )
                OutlinedTextField(
                    enabled = canManageSettings,
                    value = debtTemplateSw,
                    onValueChange = { debtTemplateSw = it },
                    label = { Text("Reminder Template (Kiswahili)") },
                    modifier = Modifier.fillMaxWidth().testTag("debt_template_sw_input")
                )
                OutlinedButton(
                    enabled = canManageSettings && (reminderPush || reminderSms),
                    onClick = {
                        space.altavox.nativebridge.services.DebtReminderScheduler(context.applicationContext).triggerImmediateCheck(
                            businessId = biz.id,
                            businessName = name.ifBlank { biz.name },
                            currency = currency.ifBlank { biz.currency },
                            lockScreenMasked = debtLockScreenMasked,
                            quietStartHour = (debtQuietStartInput.toIntOrNull() ?: 21).coerceIn(0, 23),
                            quietEndHour = (debtQuietEndInput.toIntOrNull() ?: 7).coerceIn(0, 23),
                            notificationsEnabled = reminderPush,
                            smsRemindersEnabled = reminderSms
                        )
                    },
                    modifier = Modifier.fillMaxWidth().testTag("test_debt_reminder_check_button")
                ) {
                    Text(if (isSw) "Kagua Vikumbusho vya Madeni Sasa" else "Run Debt Reminder Check Now")
                }
                Text("Scheduled Workspace Auto-Backup", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("OFF", "DAILY", "WEEKLY").forEach { freq ->
                        FilterChip(
                            enabled = canManageSettings,
                            selected = autoBackupFrequency == freq,
                            onClick = { autoBackupFrequency = freq },
                            label = { Text(freq) },
                            modifier = Modifier.testTag("auto_backup_chip_$freq")
                        )
                    }
                }
            }
        }

        Button(
            enabled = canManageSettings && !isSavingSettings && !isProcessingLogo &&
                name.isNotBlank() && taxRateResult.isSuccess &&
                isTimezoneValid && currencyValid && quantityPrecisionResult.isSuccess &&
                maxDiscountResult.isSuccess && minMarginResult.isSuccess &&
                cashVarianceResult.isSuccess && separatorsValid,
            onClick = {
                val bps = taxRateResult.getOrElse { return@Button }
                val precision = quantityPrecisionResult.getOrElse { return@Button }
                val maxDiscount = maxDiscountResult.getOrElse { return@Button }
                val minMargin = minMarginResult.getOrElse { return@Button }
                val cashVariance = cashVarianceResult.getOrElse { return@Button }
                val updatedPrefixes = biz.invoicePrefixes.toMutableMap().apply {
                    put("SALE", prefixSale.trim().ifBlank { BusinessDefaults.DEFAULT_INVOICE_PREFIXES["SALE"] ?: "INV" })
                    put("PURCHASE", prefixPurchase.trim().ifBlank { BusinessDefaults.DEFAULT_INVOICE_PREFIXES["PURCHASE"] ?: "PUR" })
                    put("EXPENSE", prefixExpense.trim().ifBlank { BusinessDefaults.DEFAULT_INVOICE_PREFIXES["EXPENSE"] ?: "EXP" })
                    put("ORDER", prefixOrder.trim().ifBlank { BusinessDefaults.DEFAULT_INVOICE_PREFIXES["ORDER"] ?: "SO" })
                    put("PROFORMA", prefixProforma.trim().ifBlank { BusinessDefaults.DEFAULT_INVOICE_PREFIXES["PROFORMA"] ?: "PF" })
                    put("CHALLAN", prefixChallan.trim().ifBlank { BusinessDefaults.DEFAULT_INVOICE_PREFIXES["CHALLAN"] ?: "DC" })
                    put("PAYMENT_IN", prefixPaymentIn.trim().ifBlank { BusinessDefaults.DEFAULT_INVOICE_PREFIXES["PAYMENT_IN"] ?: "PIN" })
                    put("PAYMENT_OUT", prefixPaymentOut.trim().ifBlank { BusinessDefaults.DEFAULT_INVOICE_PREFIXES["PAYMENT_OUT"] ?: "POUT" })
                }
                if (autoBackupFrequency == "DAILY") {
                    runCatching { DeviceOperationalBackupScheduler.schedule(context, retentionCount = 7) }
                } else if (autoBackupFrequency == "WEEKLY") {
                    runCatching { DeviceOperationalBackupScheduler.schedule(context, retentionCount = 14) }
                } else {
                    runCatching { DeviceOperationalBackupScheduler.cancel(context) }
                }
                isSavingSettings = true
                saveError = null
                onSave(
                    biz.copy(
                        name = name.trim(),
                        businessType = bizType,
                        industryProfiles = activeProfiles.map { it.name },
                        country = country.trim(),
                        currency = currency.trim().ifBlank { "TZS" },
                        baseCurrency = currency.trim().ifBlank { "TZS" },
                        fxRatesSummary = fxSummary.trim(),
                        fiscalPeriodLabel = fiscalPeriod.trim().ifBlank { "FY2026" },
                        timezone = timezone.trim().ifBlank { TimeZone.getDefault().id },
                        dateFormat = dateFormat,
                        timeFormat = timeFormat,
                        quantityDecimalPlaces = precision,
                        decimalSeparator = decimalSeparator,
                        groupingSeparator = groupingSeparator,
                        taxRateBps = bps,
                        tinNumber = tin.trim(),
                        vatNumber = vat.trim(),
                        address = address.trim(),
                        latitude = runCatching { latitudeText.toDouble() }.getOrNull()?.takeIf { it.isFinite() && it in -90.0..90.0 },
                        longitude = runCatching { longitudeText.toDouble() }.getOrNull()?.takeIf { it.isFinite() && it in -180.0..180.0 },
                        phone = phone.trim(),
                        logoBase64 = logoBase64,
                        logoUrl = logoUrl,
                        receiptHeaderNote = headerNote.trim(),
                        receiptFooter = footer.trim(),
                        showLogoOnReceipt = showLogoOnReceipt,
                        showQrOnReceipt = showQrOnReceipt,
                        showLogoOnQr = showLogoOnQr,
                        receiptQrSize = receiptQrSize,
                        printerWidthMm = widthMm,
                        enableRestaurantModule = enableRestaurant,
                        enablePharmacyModule = enablePharmacy,
                        taxInclusivePricing = taxInclusive,
                        allowNegativeStock = allowNegativeStock,
                        requireMobileMoneyRef = requireMobileMoneyRef,
                        reserveStockForParkedBills = reserveStockForParkedBills,
                        roundOffStepMinor = roundOffStepMinor,
                        parkedBillStaleHours = (parkedBillStaleHoursInput.toLongOrNull() ?: 4L).coerceIn(1L, 72L),
                        managerOverridePin = managerOverridePinInput.trim(),
                        cashierMaxDiscountPct = (cashierMaxDiscInput.toLongOrNull() ?: 5L).coerceIn(0L, 100L),
                        managerMaxDiscountPct = (managerMaxDiscInput.toLongOrNull() ?: 20L).coerceIn(0L, 100L),
                        repeatVisitCouponEveryN = (repeatVisitEveryInput.toLongOrNull() ?: 5L).coerceIn(0L, 10000L),
                        repeatVisitCouponPercent = (repeatVisitPercentInput.toLongOrNull() ?: 5L).coerceIn(1L, 100L),
                        couponValidityDays = (couponValidityDaysInput.toLongOrNull() ?: 30L).coerceIn(1L, 3650L),
                        offlineConflictPolicy = offlineConflictPolicy,
                        profitAlertMaxDiscountPct = maxDiscount,
                        profitAlertMinMarginPct = minMargin,
                        profitAlertCashVarianceMinor = cashVariance,
                        invoicePrefixes = updatedPrefixes,
                        reminderWhatsappEnabled = reminderWhatsapp,
                        reminderSmsEnabled = reminderSms,
                        reminderPushEnabled = reminderPush,
                        debtReminderLockScreenMasked = debtLockScreenMasked,
                        debtReminderQuietStartHour = (debtQuietStartInput.toIntOrNull() ?: 21).coerceIn(0, 23),
                        debtReminderQuietEndHour = (debtQuietEndInput.toIntOrNull() ?: 7).coerceIn(0, 23),
                        debtOverdueGraceDays = (debtGraceDaysInput.toLongOrNull() ?: 0L).coerceIn(0L, 90L),
                        defaultCreditTermsDays = (defaultCreditTermsInput.toLongOrNull() ?: 14L).coerceIn(1L, 365L),
                        debtReminderTemplateEn = debtTemplateEn.trim().ifBlank { biz.debtReminderTemplateEn },
                        debtReminderTemplateSw = debtTemplateSw.trim().ifBlank { biz.debtReminderTemplateSw },
                        autoBackupFrequency = autoBackupFrequency
                    )
                ) { result ->
                    isSavingSettings = false
                    saveError = result.exceptionOrNull()?.localizedMessage
                    if (result.isSuccess) {
                        space.altavox.nativebridge.services.DebtReminderScheduler(context.applicationContext)
                            .schedulePeriodicReminders(
                                businessId = biz.id,
                                businessName = name.trim().ifBlank { biz.name },
                                currency = currency.trim().ifBlank { biz.currency },
                                notificationsEnabled = reminderPush,
                                lockScreenMasked = debtLockScreenMasked,
                                quietStartHour = (debtQuietStartInput.toIntOrNull() ?: 21).coerceIn(0, 23),
                                quietEndHour = (debtQuietEndInput.toIntOrNull() ?: 7).coerceIn(0, 23),
                                intervalHours = 6L,
                                smsRemindersEnabled = reminderSms
                            )
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().testTag("save_business_settings_button")
        ) {
            if (isSavingSettings) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
            }
            Text(
                when {
                    isSavingSettings -> if (isSw) "Inahifadhi..." else "Saving..."
                    isProcessingLogo -> if (isSw) "Inachakata nembo..." else "Processing logo..."
                    canManageSettings -> "Save Business Configuration"
                    else -> "View-Only (MANAGE_SETTINGS Required)"
                }
            )
        }
        saveError?.let { message ->
            Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
    }

    if (showTaxRateDialog) {
        TaxRateEditorDialog(
            existing = editingTaxRate,
            onDismiss = { showTaxRateDialog = false },
            onSave = { rate ->
                onSaveTaxRate(rate)
                showTaxRateDialog = false
            }
        )
    }

    if (showTaxGroupDialog) {
        TaxGroupEditorDialog(
            existing = editingTaxGroup,
            availableRates = suiteState.taxRates,
            onDismiss = { showTaxGroupDialog = false },
            onSave = { group ->
                onSaveTaxGroup(group)
                showTaxGroupDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InvoiceTemplateStudioCard(
    business: Business,
    canManageSettings: Boolean,
    isSw: Boolean,
    onOpenVisualStudio: () -> Unit = {},
    onSave: (Business) -> Unit
) {
    val posColors = LocalPosColors.current
    var selectedStyle by remember(business.id, business.invoiceTemplateStyle) {
        mutableStateOf(UniversalInvoiceTemplateStyle.fromCode(business.invoiceTemplateStyle))
    }
    var accentHex by remember(business.id, business.invoiceAccentColorHex) {
        mutableStateOf(business.invoiceAccentColorHex.ifBlank { "#1D4ED8" })
    }
    var bankDetails by remember(business.id, business.invoiceBankDetails) {
        mutableStateOf(business.invoiceBankDetails)
    }
    var termsText by remember(business.id, business.invoiceTermsAndConditions) {
        mutableStateOf(business.invoiceTermsAndConditions)
    }
    var sigLabel by remember(business.id, business.invoiceSignatureLabel) {
        mutableStateOf(business.invoiceSignatureLabel.ifBlank { "Authorized Signatory" })
    }
    var showTaxTable by remember(business.id, business.invoiceShowTaxTable) {
        mutableStateOf(business.invoiceShowTaxTable)
    }
    var showWords by remember(business.id, business.invoiceShowAmountInWords) {
        mutableStateOf(business.invoiceShowAmountInWords)
    }
    var showPartyBal by remember(business.id, business.invoiceShowPartyBalance) {
        mutableStateOf(business.invoiceShowPartyBalance)
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (isSw) "Studio ya Template za Ankara" else "Invoice Template Studio",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (isSw) "Chagua muundo wa A4/A5/Thermal na rangi ya ankara zako zote" else "Choose invoice layout theme, accent color, bank footer & signature",
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                }
            }
            FilledTonalButton(
                onClick = onOpenVisualStudio,
                modifier = Modifier.fillMaxWidth().testTag("open_visual_template_studio_button")
            ) {
                Icon(Icons.Filled.Palette, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isSw) "Fungua Studio ya Muundo wa Ankara (Mitindo 8)" else "Open Visual Template Studio (8 Layouts)")
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                UniversalInvoiceTemplateStyle.entries.forEach { tpl ->
                    val isSelected = selectedStyle == tpl
                    val previewColor = runCatching {
                        androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(accentHex))
                    }.getOrDefault(posColors.accentBlue)
                    Surface(
                        onClick = { selectedStyle = tpl },
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) previewColor.copy(alpha = 0.09f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        border = BorderStroke(if (isSelected) 2.dp else 1.dp, if (isSelected) previewColor else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth().testTag("invoice_tpl_${tpl.code}")
                    ) {
                        Row(
                            Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = previewColor,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ReceiptLong,
                                    contentDescription = null,
                                    tint = androidx.compose.ui.graphics.Color.White,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        if (isSw) tpl.swahiliName else tpl.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        tpl.paperLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = previewColor,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(tpl.description, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                            }
                            if (isSelected) {
                                Text("ACTIVE", style = MaterialTheme.typography.labelSmall, color = previewColor, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            Text("Theme Accent Color", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                INVOICE_ACCENT_PRESETS.forEach { preset ->
                    FilterChip(
                        selected = accentHex.equals(preset.hex, ignoreCase = true),
                        onClick = { accentHex = preset.hex },
                        label = { Text(preset.label) }
                    )
                }
            }

            OutlinedTextField(
                value = bankDetails,
                onValueChange = { bankDetails = it },
                label = { Text("Invoice Bank / Payment Account Details (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = termsText,
                onValueChange = { termsText = it },
                label = { Text("Invoice Terms & Conditions") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = sigLabel,
                onValueChange = { sigLabel = it },
                label = { Text("Signatory Label (e.g. Authorized Signatory)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Show VAT / Tax Slab Breakdown Table", style = MaterialTheme.typography.bodySmall)
                Switch(checked = showTaxTable, onCheckedChange = { showTaxTable = it })
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Show Invoice Amount in Words", style = MaterialTheme.typography.bodySmall)
                Switch(checked = showWords, onCheckedChange = { showWords = it })
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Show Customer Party Due Balance on Invoice", style = MaterialTheme.typography.bodySmall)
                Switch(checked = showPartyBal, onCheckedChange = { showPartyBal = it })
            }

            Button(
                enabled = canManageSettings,
                onClick = {
                    onSave(
                        business.copy(
                            invoiceTemplateStyle = selectedStyle.code,
                            invoiceAccentColorHex = accentHex,
                            invoiceBankDetails = bankDetails.trim(),
                            invoiceTermsAndConditions = termsText.trim(),
                            invoiceSignatureLabel = sigLabel.trim().ifBlank { "Authorized Signatory" },
                            invoiceShowTaxTable = showTaxTable,
                            invoiceShowAmountInWords = showWords,
                            invoiceShowPartyBalance = showPartyBal
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth().testTag("save_invoice_template_button")
            ) {
                Text(if (isSw) "Hifadhi Muundo wa Ankara" else "Save Invoice Template")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SecurityPrinterBackupTab(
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
                statusText = "Validating backup integrity and database schema..."
                runCatching {
                    withContext(Dispatchers.IO) {
                        val envelope = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                            ?: error("Unable to read the selected backup.")
                        DeviceBackupRestoreManager.stageRestore(context, envelope, Firebase.auth.currentUser?.uid ?: error("Sign in to the account that created this backup.")).getOrThrow()
                    }
                }.onSuccess {
                    statusText = "Backup validated and staged. Close and reopen Universal POS to apply it. Current data remains untouched until the next app start."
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
                // Existing photoPath data and Storage files are intentionally retained; cleanup requires a separate migration.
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
                                btLauncher.launch(android.Manifest.permission.BLUETOOTH_CONNECT)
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
                                statusText = "Validating the latest scheduled device snapshot..."
                                withContext(Dispatchers.IO) {
                                    DeviceBackupRestoreManager.stageLatestScheduledBackup(context, Firebase.auth.currentUser?.uid ?: error("Sign in to the account that created this backup."))
                                }.onSuccess {
                                    statusText = "Latest scheduled snapshot validated and staged. Close and reopen the app to apply it."
                                }.onFailure { error ->
                                    statusText = "Scheduled restore failed: ${error.message}"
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

        // High-Security Danger Zone: Cascading Account & Workspace Deletion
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StaffRoleDialog(
    existing: BusinessMember?,
    ownerId: String,
    branches: List<space.altavox.domain.model.Branch>,
    roleTemplates: List<CustomRoleTemplate> = emptyList(),
    onLookupEmail: (String, (Result<UserDirectoryEntry?>) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onSave: (String, String, String, PosRole, String, List<String>, Boolean) -> Unit
) {
    val posColors = LocalPosColors.current
    val isEditingOwner = existing != null && existing.userId == ownerId
    var uid by remember { mutableStateOf(existing?.userId ?: "") }
    var name by remember { mutableStateOf(existing?.displayName ?: "") }
    var email by remember { mutableStateOf(existing?.email ?: "") }
    var isLookingUp by remember { mutableStateOf(false) }
    var lookupFeedback by remember { mutableStateOf<String?>(null) }
    var lookupFound by remember { mutableStateOf(false) }
    var role by remember { mutableStateOf(RolePermissionMatrix.resolveRole(existing?.role) ?: PosRole.CASHIER) }
    var branchId by remember { mutableStateOf(existing?.branchId ?: (branches.firstOrNull()?.id ?: "")) }
    var selectedPerms by remember {
        mutableStateOf(
            if (existing != null) {
                RolePermissionMatrix.effectivePermissions(existing).map { it.name }.toSet()
            } else {
                RolePermissionMatrix.defaultPermissionsFor(role).map { it.name }.toSet()
            }
        )
    }
    var isActive by remember { mutableStateOf(existing?.isActive ?: true) }
    val coreRoles = remember { listOf(PosRole.ADMIN, PosRole.MANAGER, PosRole.CASHIER) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Assign Staff Role" else "Edit Staff & Permissions") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it; lookupFeedback = null },
                        label = { Text("Account Email") },
                        placeholder = { Text("cashier@company.com") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("staff_email_input")
                    )
                    if (existing == null) {
                        FilledTonalButton(
                            enabled = email.contains("@") && !isLookingUp,
                            onClick = {
                                isLookingUp = true
                                lookupFeedback = null
                                onLookupEmail(email.trim()) { res ->
                                    isLookingUp = false
                                    res.onSuccess { entry ->
                                        if (entry != null && entry.userId.isNotBlank()) {
                                            uid = entry.userId
                                            if (name.isBlank()) name = entry.displayName
                                            if (email.isBlank()) email = entry.email
                                            lookupFound = true
                                            lookupFeedback = "Verified user ${entry.displayName} (${entry.userId.take(10)}...)"
                                        } else {
                                            lookupFound = false
                                            lookupFeedback = "No signed-in user directory record yet. Paste their Firebase UID below."
                                        }
                                    }.onFailure { err ->
                                        lookupFound = false
                                        lookupFeedback = err.message ?: "Lookup failed"
                                    }
                                }
                            },
                            modifier = Modifier.testTag("staff_email_lookup_button")
                        ) {
                            if (isLookingUp) {
                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Filled.Search, contentDescription = "Lookup account", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Find")
                            }
                        }
                    }
                }
                lookupFeedback?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (lookupFound) posColors.success else posColors.warning
                    )
                }
                OutlinedTextField(
                    value = uid,
                    onValueChange = { uid = it },
                    enabled = existing == null,
                    label = { Text("Firebase User UID*") },
                    placeholder = { Text("Auto-filled via Find or paste UID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("staff_uid_input")
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Full Name*") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("staff_name_input")
                )
                if (roleTemplates.isNotEmpty() && !isEditingOwner) {
                    Text("Custom Role Templates", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        roleTemplates.forEach { tpl ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    role = RolePermissionMatrix.resolveRole(tpl.baseRole) ?: PosRole.CASHIER
                                    selectedPerms = tpl.permissions.toSet()
                                },
                                label = { Text(tpl.name) }
                            )
                        }
                    }
                }
                Text("Core Role Presets (Quick Assign)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                val activePreset = CoreRolePreset.fromPosRole(role)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    CoreRolePreset.entries.forEach { preset ->
                        FilterChip(
                            selected = activePreset == preset,
                            enabled = !isEditingOwner,
                            onClick = {
                                role = preset.mappedRole
                                selectedPerms = RolePermissionMatrix.defaultPermissionsFor(preset.mappedRole).map { it.name }.toSet()
                            },
                            label = { Text(preset.label) },
                            modifier = Modifier.testTag("core_preset_${preset.name}")
                        )
                    }
                }
                Text(
                    activePreset.description,
                    style = MaterialTheme.typography.labelSmall,
                    color = posColors.mutedText
                )
                Text("All Workspace Roles (${PosRole.entries.size} Granular)", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PosRole.entries.filterNot { it == PosRole.PLATFORM_SUPER_ADMIN || it == PosRole.ORGANIZATION_OWNER }.forEach { r ->
                        FilterChip(
                            selected = role == r,
                            enabled = !isEditingOwner || r == PosRole.BUSINESS_OWNER,
                            onClick = {
                                role = r
                                selectedPerms = RolePermissionMatrix.defaultPermissionsFor(r).map { it.name }.toSet()
                            },
                            label = { Text(r.label) },
                            modifier = Modifier.testTag("all_role_chip_${r.name}")
                        )
                    }
                }
                if (branches.isNotEmpty()) {
                    Text("Assigned Branch", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = branchId.isBlank(),
                            onClick = { branchId = "" },
                            label = { Text("All Branches") }
                        )
                        branches.forEach { br ->
                            FilterChip(
                                selected = branchId == br.id,
                                onClick = { branchId = br.id },
                                label = { Text(br.name) }
                            )
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Account Active")
                        if (isEditingOwner) {
                            Text("Owner cannot be deactivated", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                        }
                    }
                    Switch(checked = isActive, enabled = !isEditingOwner, onCheckedChange = { isActive = it })
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Granular Permissions (${selectedPerms.size})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = {
                        selectedPerms = RolePermissionMatrix.defaultPermissionsFor(role).map { it.name }.toSet()
                    }) {
                        Text("Reset defaults")
                    }
                }
                PosPermission.entries.forEach { perm ->
                    val checked = selectedPerms.contains(perm.name)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = checked,
                            enabled = !isEditingOwner,
                            onCheckedChange = { c ->
                                selectedPerms = if (c) selectedPerms + perm.name else selectedPerms - perm.name
                            }
                        )
                        Text(perm.label, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = uid.isNotBlank() && name.isNotBlank(),
                onClick = {
                    onSave(uid.trim(), name.trim(), email.trim(), role, branchId, selectedPerms.toList(), isActive)
                },
                modifier = Modifier.testTag("save_staff_role_button")
            ) { Text("Save Role") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaxRateEditorDialog(
    existing: TaxRate?,
    onDismiss: () -> Unit,
    onSave: (TaxRate) -> Unit
) {
    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var ratePctText by remember(existing?.id) {
        mutableStateOf(if (existing != null) (existing.rateBps / 100.0).toString() else "18.0")
    }
    var taxType by remember(existing?.id) { mutableStateOf(existing?.taxType ?: "PERCENTAGE") }
    var isDefault by remember(existing?.id) { mutableStateOf(existing?.isDefault ?: false) }
    var isActive by remember(existing?.id) { mutableStateOf(existing?.isActive ?: true) }
    val parsedBps = remember(ratePctText) {
        val v = ratePctText.toDoubleOrNull()
        if (v == null || v < 0.0 || v > 50.0) null else (v * 100.0).toLong()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Tax Rate" else "Edit Tax Rate") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Tax Name (e.g. VAT 18%, Zero-Rated)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("tax_rate_name_input")
                )
                OutlinedTextField(
                    value = ratePctText,
                    onValueChange = { ratePctText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Rate % (0 - 50)") },
                    isError = parsedBps == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("tax_rate_pct_input")
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("PERCENTAGE", "FIXED").forEach { mode ->
                        FilterChip(
                            selected = taxType == mode,
                            onClick = { taxType = mode },
                            label = { Text(mode) }
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Set as default tax rate", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = isDefault, onCheckedChange = { isDefault = it })
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Active", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = isActive, onCheckedChange = { isActive = it })
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && parsedBps != null,
                onClick = {
                    val base = existing ?: TaxRate()
                    onSave(
                        base.copy(
                            name = name.trim(),
                            rateBps = parsedBps ?: 0L,
                            taxType = taxType,
                            isDefault = isDefault,
                            isActive = isActive
                        )
                    )
                },
                modifier = Modifier.testTag("save_tax_rate_button")
            ) { Text("Save Tax Rate") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun TaxGroupEditorDialog(
    existing: TaxGroup?,
    availableRates: List<TaxRate>,
    onDismiss: () -> Unit,
    onSave: (TaxGroup) -> Unit
) {
    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var selectedRateIds by remember(existing?.id) {
        mutableStateOf(existing?.componentRateIds?.toSet() ?: emptySet())
    }
    var isDefault by remember(existing?.id) { mutableStateOf(existing?.isDefault ?: false) }
    var isActive by remember(existing?.id) { mutableStateOf(existing?.isActive ?: true) }
    val combinedBps = remember(selectedRateIds, availableRates) {
        availableRates.filter { it.id in selectedRateIds }.sumOf { it.rateBps }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Tax Group" else "Edit Tax Group") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Group Name (e.g. VAT + Tourism Levy)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("tax_group_name_input")
                )
                Text(
                    "Combined Rate: ${"%.2f".format(combinedBps / 100.0)}%",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                if (availableRates.isEmpty()) {
                    Text(
                        "Create individual Tax Rates first before combining them into a group.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    availableRates.forEach { rate ->
                        val checked = rate.id in selectedRateIds
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable {
                                selectedRateIds = if (checked) selectedRateIds - rate.id else selectedRateIds + rate.id
                            },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { c ->
                                    selectedRateIds = if (c) selectedRateIds + rate.id else selectedRateIds - rate.id
                                }
                            )
                            Text("${rate.name} (${"%.2f".format(rate.rateBps / 100.0)}%)", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Set as default group", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = isDefault, onCheckedChange = { isDefault = it })
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Active", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = isActive, onCheckedChange = { isActive = it })
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && selectedRateIds.isNotEmpty(),
                onClick = {
                    val base = existing ?: TaxGroup()
                    onSave(
                        base.copy(
                            name = name.trim(),
                            componentRateIds = selectedRateIds.toList(),
                            combinedRateBps = combinedBps,
                            isDefault = isDefault,
                            isActive = isActive
                        )
                    )
                },
                modifier = Modifier.testTag("save_tax_group_button")
            ) { Text("Save Tax Group") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

private data class BusinessLocationDetails(
    val address: String,
    val country: String
)

@SuppressLint("MissingPermission")
private fun requestCurrentBusinessLocation(
    context: Context,
    onResult: (Location?) -> Unit
) {
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    if (manager == null) {
        onResult(null)
        return
    }

    val hasFineLocation = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    val providers = (if (hasFineLocation) {
        listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
    } else {
        listOf(LocationManager.NETWORK_PROVIDER)
    }).filter { provider ->
        runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)
    }
    if (providers.isEmpty()) {
        onResult(null)
        return
    }

    val now = System.currentTimeMillis()
    val recentLastKnownLocation = providers
        .mapNotNull { provider -> runCatching { manager.getLastKnownLocation(provider) }.getOrNull() }
        .filter { location -> now - location.time in 0L..120_000L }
        .maxByOrNull { it.time }
    if (recentLastKnownLocation != null) {
        onResult(recentLastKnownLocation)
        return
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val handler = Handler(Looper.getMainLooper())
        var completed = false
        var remainingProviders = providers.size
        lateinit var timeout: Runnable
        fun complete(location: Location?) {
            if (completed) return
            completed = true
            handler.removeCallbacks(timeout)
            onResult(location)
        }
        timeout = Runnable { complete(null) }
        handler.postDelayed(timeout, 25_000L)
        providers.forEach { provider ->
            runCatching {
                manager.getCurrentLocation(provider, null, context.mainExecutor) { location ->
                    if (location != null) {
                        complete(location)
                    } else {
                        remainingProviders -= 1
                        if (remainingProviders == 0) complete(null)
                    }
                }
            }.onFailure {
                remainingProviders -= 1
                if (remainingProviders == 0) complete(null)
            }
        }
        return
    }

    val handler = Handler(Looper.getMainLooper())
    var completed = false
    lateinit var listener: LocationListener
    lateinit var timeout: Runnable
    fun complete(location: Location?) {
        if (completed) return
        completed = true
        handler.removeCallbacks(timeout)
        runCatching { manager.removeUpdates(listener) }
        onResult(location)
    }
    listener = object : LocationListener {
        override fun onLocationChanged(location: Location) = complete(location)
    }
    timeout = Runnable { complete(null) }
    handler.postDelayed(timeout, 25_000L)
    var remainingProviders = providers.size
    providers.forEach { provider ->
        runCatching {
            manager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
        }.onFailure {
            remainingProviders -= 1
            if (remainingProviders == 0) complete(null)
        }
    }
}

@Suppress("DEPRECATION")
private fun resolveBusinessLocation(context: Context, location: Location): BusinessLocationDetails {
    val place = if (Geocoder.isPresent()) {
        runCatching {
            Geocoder(context, Locale.getDefault())
                .getFromLocation(location.latitude, location.longitude, 1)
                ?.firstOrNull()
        }.getOrNull()
    } else {
        null
    }
    val address = listOfNotNull(
        place?.subLocality,
        place?.locality,
        place?.subAdminArea,
        place?.adminArea,
        place?.countryName
    ).map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(3).joinToString(", ")
    val coordinateFallback = String.format(Locale.US, "%.5f, %.5f", location.latitude, location.longitude)
    return BusinessLocationDetails(
        address = address.ifBlank { coordinateFallback },
        country = place?.countryName.orEmpty()
    )
}

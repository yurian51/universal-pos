package space.altavox.ui.screens.engines

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Dataset
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.altavox.data.security.PosPreferencesStore
import space.altavox.domain.analyst.AnalysisChartSpec
import space.altavox.domain.analyst.AnalysisTableSpec
import space.altavox.domain.analyst.AnalystPdfExporter
import space.altavox.domain.analyst.CsvAndGcsLoader
import space.altavox.domain.model.BankAccount
import space.altavox.ui.EngineUiState
import space.altavox.ui.EngineViewModelDelegate
import space.altavox.ui.PosUiState
import space.altavox.ui.theme.LocalPosColors
import androidx.compose.material3.minimumInteractiveComponentSize
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CsvAnalystWorkspace(
    posState: PosUiState,
    engineState: EngineUiState,
    engineDelegate: EngineViewModelDelegate,
    bankAccounts: List<BankAccount>
) {
    val context = LocalContext.current
    val posColors = LocalPosColors.current
    val isSw = posState.language == "sw"
    val coroutineScope = rememberCoroutineScope()
    val preferencesStore = remember(context) { PosPreferencesStore(context) }
    val savedAnalystServiceUrl by preferencesStore.aiAnalystServiceUrlFlow.collectAsState(initial = "")

    var remoteUriInput by remember { mutableStateOf("") }
    var analystServiceUrl by remember(savedAnalystServiceUrl) { mutableStateOf(savedAnalystServiceUrl) }
    var showCloudConsent by remember { mutableStateOf(false) }
    var showRemoteBox by remember { mutableStateOf(false) }
    var showExternalAnalystBox by remember(savedAnalystServiceUrl) { mutableStateOf(savedAnalystServiceUrl.isNotBlank()) }
    var showProfileDetails by remember { mutableStateOf(false) }
    var showActivityLog by remember { mutableStateOf(false) }
    var questionInput by remember { mutableStateOf("") }
    var exportNotice by remember { mutableStateOf<String?>(null) }
    var pendingCsvTableTitle by remember { mutableStateOf<String?>(null) }
    var pendingCsvContent by remember { mutableStateOf<String?>(null) }

    val csvPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) engineDelegate.importCsvUrisForAnalyst(context, uris)
    }

    val exportReportJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val report = engineState.analystReport ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use {
                    it.write(report.toReportJson().toByteArray(StandardCharsets.UTF_8))
                }
            }.onSuccess { exportNotice = "Saved report.json" }
                .onFailure { exportNotice = "Export failed: ${it.message}" }
        }
    }

    val exportProfileJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val profile = engineState.analystProfile ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use {
                    it.write(profile.toProfileJson().toByteArray(StandardCharsets.UTF_8))
                }
            }.onSuccess { exportNotice = "Saved profile.json" }
                .onFailure { exportNotice = "Export failed: ${it.message}" }
        }
    }

    val exportHtmlLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/html")
    ) { uri ->
        val report = engineState.analystReport ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            runCatching {
                val html = CsvAndGcsLoader.buildHtmlReportDocument(
                    report = report,
                    profile = engineState.analystProfile,
                    businessName = posState.activeBusiness?.name ?: "Universal POS"
                )
                context.contentResolver.openOutputStream(uri)?.use {
                    it.write(html.toByteArray(StandardCharsets.UTF_8))
                }
            }.onSuccess { exportNotice = "Saved interactive HTML report" }
                .onFailure { exportNotice = "Export failed: ${it.message}" }
        }
    }

    val exportZipLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        val report = engineState.analystReport ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    CsvAndGcsLoader.writeReportBundleZip(
                        outputStream = out,
                        report = report,
                        profile = engineState.analystProfile,
                        businessName = posState.activeBusiness?.name ?: "Universal POS"
                    )
                }
            }.onSuccess { exportNotice = "Exported full analyst bundle (.zip)" }
                .onFailure { exportNotice = "ZIP export failed: ${it.message}" }
        }
    }

    val exportPdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val report = engineState.analystReport ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    AnalystPdfExporter.write(
                        outputStream = out,
                        report = report,
                        businessName = posState.activeBusiness?.name ?: "Universal POS"
                    )
                } ?: error("Unable to create PDF output stream.")
            }.onSuccess { exportNotice = "Saved analyst report as PDF." }
                .onFailure { exportNotice = "PDF export failed: ${it.message}" }
        }
    }

    val exportTableCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val csvContent = pendingCsvContent
        val tableTitle = pendingCsvTableTitle ?: "table"
        pendingCsvContent = null
        pendingCsvTableTitle = null
        if (uri != null && csvContent != null) {
            coroutineScope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(csvContent.toByteArray(StandardCharsets.UTF_8))
                        } ?: error("Unable to open CSV output stream.")
                    }
                }.onSuccess {
                    exportNotice = if (isSw) "Jedwali '$tableTitle' limehifadhiwa kama CSV." else "Exported '$tableTitle' to CSV."
                }.onFailure {
                    exportNotice = if (isSw) "Imeshindwa kuhifadhi CSV: ${it.message}" else "CSV export failed: ${it.message}"
                }
            }
        }
    }

    if (showCloudConsent) {
        AlertDialog(
            onDismissRequest = { showCloudConsent = false },
            title = { Text(if (isSw) "Tuma data kwa AI ya mtandaoni?" else "Send data to cloud AI?") },
            text = {
                Text(
                    if (isSw) "Majedwali yote yaliyopakiwa yataenda kwenye huduma ya AI uliyoingiza kwa uchambuzi. Usitume taarifa nyeti isipokuwa unaidhinisha matumizi ya huduma hiyo."
                    else "All loaded tables will be sent to the configured AI analyst service for processing. Do not send sensitive information unless you trust and are authorized to use that service."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showCloudConsent = false
                    coroutineScope.launch {
                        preferencesStore.setAiAnalystServiceUrl(analystServiceUrl)
                        engineDelegate.runRemoteCsvAnalyst(questionInput, analystServiceUrl)
                    }
                }) { Text(if (isSw) "Tuma na uchambue" else "Send and analyze") }
            },
            dismissButton = {
                TextButton(onClick = { showCloudConsent = false }) { Text(if (isSw) "Ghairi" else "Cancel") }
            }
        )
    }

    val presetQuestions = if (isSw) {
        listOf(
            "Onyesha mwenendo wa mauzo na utabiri wa miezi ijayo",
            "Bidhaa na wateja gani wanaongoza kwa mapato (Pareto)?",
            "Chunguza rekodi zisizo za kawaida au hatari (anomalies)",
            "Pima uhusiano kati ya bei, kiasi na faida (correlation)"
        )
    } else {
        listOf(
            "Analyze sales trends over time & forecast next periods",
            "Which categories or items drive top performance (Pareto)?",
            "Scan numeric metrics for statistical outliers & anomalies",
            "Compute numeric correlations & bivariate scatter insights"
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("csv_analyst_workspace"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Ingestion & Data Source Hub
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, posColors.border)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Dataset, contentDescription = null, tint = posColors.accentBlue)
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = if (isSw) "Vyanzo vya Data (POS + CSV + GCS)" else "Data Sources (Live POS + CSV + GCS)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isSw) "Pakia majedwali ya POS au faili za CSV kuchambua na Gemini AI"
                                else "Analyze live Universal POS records, local CSV files, or gs:// / HTTPS datasets",
                                style = MaterialTheme.typography.labelSmall,
                                color = posColors.mutedText
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            enabled = !engineState.isAnalystBusy,
                            onClick = { engineDelegate.loadLivePosTablesForAnalyst(bankAccounts) },
                            modifier = Modifier.testTag("analyst_load_live_pos_button")
                        ) {
                            Icon(Icons.Filled.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isSw) "Pakia Data za POS" else "Load Live POS Tables")
                        }
                        OutlinedButton(
                            enabled = !engineState.isAnalystBusy,
                            onClick = {
                                csvPickerLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*"))
                            },
                            modifier = Modifier.testTag("analyst_import_csv_button")
                        ) {
                            Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isSw) "Chagua CSV" else "Import CSV")
                        }
                        OutlinedButton(
                            enabled = !engineState.isAnalystBusy,
                            onClick = { showRemoteBox = !showRemoteBox },
                            modifier = Modifier.testTag("analyst_toggle_remote_uri")
                        ) {
                            Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("gs:// / HTTPS")
                        }
                        if (engineState.analystTables.isNotEmpty()) {
                            TextButton(onClick = { engineDelegate.clearAnalystWorkspace() }) {
                                Text("Clear", color = posColors.danger)
                            }
                        }
                    }

                    if (showRemoteBox) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = remoteUriInput,
                                onValueChange = { remoteUriInput = it },
                                label = { Text("gs://bucket/path.csv or https://...csv") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("analyst_remote_uri_input")
                            )
                            Button(
                                enabled = remoteUriInput.isNotBlank() && !engineState.isAnalystBusy,
                                onClick = { engineDelegate.downloadRemoteCsvForAnalyst(context, remoteUriInput) },
                                modifier = Modifier.testTag("analyst_fetch_remote_button")
                            ) {
                                Text("Fetch")
                            }
                        }
                    }

                    if (engineState.analystTables.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            engineState.analystTables.forEach { tbl ->
                                InputChip(
                                    selected = true,
                                    onClick = { showProfileDetails = true },
                                    label = { Text("${tbl.name} (${tbl.rows.size}×${tbl.headers.size})") },
                                    trailingIcon = {
                                        IconButton(
                                            onClick = { engineDelegate.removeAnalystTable(tbl.name) },
                                            modifier = Modifier.size(18.dp)
                                        ) {
                                            Icon(Icons.Filled.Close, contentDescription = "Remove ${tbl.name}", modifier = Modifier.size(14.dp))
                                        }
                                    }
                                )
                            }
                        }
                    }

                    engineState.analystStatusMessage?.let { msg ->
                        Text(msg, style = MaterialTheme.typography.labelSmall, color = posColors.success)
                    }
                    exportNotice?.let { msg ->
                        Text(msg, style = MaterialTheme.typography.labelSmall, color = posColors.accentBlue)
                    }
                    engineState.analystError?.let { err ->
                        Text(err, style = MaterialTheme.typography.labelSmall, color = posColors.warning)
                    }
                    if (engineState.analystActivityLog.isNotEmpty()) {
                        TextButton(onClick = { showActivityLog = !showActivityLog }) {
                            Text(
                                if (showActivityLog) {
                                    if (isSw) "Ficha shughuli" else "Hide activity"
                                } else {
                                    if (isSw) "Onyesha shughuli za uchambuzi (${engineState.analystActivityLog.size})"
                                    else "Show analysis activity (${engineState.analystActivityLog.size})"
                                }
                            )
                        }
                        if (showActivityLog) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                engineState.analystActivityLog.takeLast(12).forEach { entry ->
                                    Text(
                                        text = "${entry.timestamp.substringAfter('T').take(8)} · ${entry.name?.let { "$it: " }.orEmpty()}${entry.content}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (entry.type == "error") posColors.warning else posColors.mutedText,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (isSw) "Huduma ya Nje ya AI Analyst (Hiari)" else "External AI Analyst Service (Optional)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { showExternalAnalystBox = !showExternalAnalystBox }) {
                            Text(
                                if (showExternalAnalystBox) {
                                    if (isSw) "Ficha" else "Hide"
                                } else {
                                    if (isSw) "Weka URL" else "Configure"
                                }
                            )
                        }
                    }
                    if (showExternalAnalystBox) {
                        OutlinedTextField(
                            value = analystServiceUrl,
                            onValueChange = { analystServiceUrl = it },
                            label = { Text("AI Data Analyst HTTPS URL") },
                            placeholder = { Text("https://your-analyst-service.example") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("analyst_service_url_input")
                        )
                        Text(
                            if (isSw) "CSV na data ya POS vitatumwa kwenye seva hii. HTTPS pekee inakubaliwa."
                            else "Selected CSV and POS data will be sent to this server. HTTPS is required.",
                            style = MaterialTheme.typography.labelSmall,
                            color = posColors.mutedText
                        )
                        OutlinedButton(
                            onClick = { showCloudConsent = true },
                            enabled = !engineState.isAnalystBusy && engineState.analystTables.isNotEmpty() && analystServiceUrl.isNotBlank() && questionInput.isNotBlank(),
                            modifier = Modifier.fillMaxWidth().testTag("analyst_cloud_run_button")
                        ) {
                            if (engineState.isAnalystBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                            } else {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(if (isSw) "Tuma swali na uchambue mtandaoni" else "Send question for cloud analysis")
                        }
                    }
                }
            }
        }

        // 2. Collapsible Data Profile Summary (profile.json inspector)
        engineState.analystProfile?.let { profile ->
            item {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    "Dataset Profile: ${profile.tables.size} table(s), ${profile.totalRows()} rows",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (profile.joins.isNotEmpty()) {
                                    Text(
                                        "Join keys: ${profile.joins.joinToString { "${it.leftTable}↔${it.rightTable} (${it.columnName})" }}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = posColors.accentBlue
                                    )
                                }
                            }
                            Row {
                                TextButton(onClick = {
                                    exportProfileJsonLauncher.launch("profile_${System.currentTimeMillis()}.json")
                                }) {
                                    Text("profile.json")
                                }
                                IconButton(onClick = { showProfileDetails = !showProfileDetails }) {
                                    Icon(
                                        if (showProfileDetails) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                        contentDescription = "Toggle Data Profile"
                                    )
                                }
                            }
                        }
                        if (showProfileDetails) {
                            HorizontalDivider()
                            profile.tables.forEach { t ->
                                Text("${t.tableName} (${t.rowCount} rows × ${t.columnCount} cols)", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                                t.columns.take(12).forEach { col ->
                                    val stats = if (col.mean != null) {
                                        " | mean=${String.format(Locale.US, "%,.2f", col.mean)} min=${String.format(Locale.US, "%,.2f", col.minValue)} max=${String.format(Locale.US, "%,.2f", col.maxValue)}"
                                    } else {
                                        " | unique=${col.uniqueCount}"
                                    }
                                    Text(
                                        "• ${col.name} [${col.kind.name}] nulls=${col.nullCount}${stats}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = posColors.mutedText
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Dataset chat composer
        item {
            val tableCount = engineState.analystTables.size
            val rowCount = engineState.analystTables.sumOf { it.rows.size }
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            modifier = Modifier.size(46.dp),
                            shape = CircleShape,
                            color = posColors.accentBlueContainer
                        ) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    tint = posColors.accentBlue,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                if (isSw) "Ongea na CSV zako" else "Chat with your CSV",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                if (isSw) "Majibu na chati zinazotokana na data yako" else "Answers and charts grounded in your data",
                                style = MaterialTheme.typography.labelSmall,
                                color = posColors.mutedText
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                        ) {
                            Text(
                                text = if (tableCount > 0) {
                                    if (isSw) "$tableCount jedwali · $rowCount safu" else "$tableCount tables · $rowCount rows"
                                } else {
                                    if (isSw) "HAKUNA DATA" else "NO DATA YET"
                                },
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
                        border = BorderStroke(1.dp, posColors.border)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Filled.Dataset,
                                contentDescription = null,
                                tint = posColors.accentBlue,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                if (tableCount > 0) {
                                    if (isSw) "Uliza swali kuhusu jedwali ulizopakia. Mchambuzi atatafuta mifumo na ushahidi." else "Ask a question about your loaded tables. Your analyst will look for patterns and supporting evidence."
                                } else {
                                    if (isSw) "Pakia data za POS au chagua CSV hapo juu ili kuanza mazungumzo." else "Load POS data or import a CSV above to start your conversation."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = posColors.mutedText
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = questionInput,
                            onValueChange = { questionInput = it },
                            placeholder = {
                                Text(
                                    if (isSw) "Mfano: Bidhaa gani zinaongoza, au kuna matumizi yasiyo ya kawaida?"
                                    else "Ask about trends, forecasts, outliers, or top performers..."
                                )
                            },
                            maxLines = 3,
                            modifier = Modifier.weight(1f).testTag("analyst_question_input")
                        )
                        Button(
                            enabled = !engineState.isAnalystBusy,
                            onClick = { engineDelegate.runCsvAnalystQuery(questionInput, bankAccounts) },
                            shape = CircleShape,
                            modifier = Modifier.size(52.dp).testTag("analyst_run_button"),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
                        ) {
                            if (engineState.isAnalystBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = if (isSw) "Tuma swali" else "Send question", modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    Text(
                        if (isSw) "ANZA NA MOJA YA MASWALI HAYA" else "TRY A STARTER QUESTION",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = posColors.mutedText
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        presetQuestions.forEach { preset ->
                            FilterChip(
                                selected = false,
                                enabled = !engineState.isAnalystBusy,
                                onClick = {
                                    questionInput = preset
                                    engineDelegate.runCsvAnalystQuery(preset, bankAccounts)
                                },
                                label = { Text(preset, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }
                }
            }
        }

        // 4. Report History Chips
        if (engineState.analystHistory.size > 1) {
            item {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    engineState.analystHistory.forEach { hist ->
                        FilterChip(
                            selected = hist.generatedAt == engineState.analystReport?.generatedAt,
                            onClick = { engineDelegate.selectAnalystHistoryReport(hist) },
                            label = { Text(hist.question.ifBlank { hist.title }.take(28), maxLines = 1) }
                        )
                    }
                }
            }
        }

        // 5. Generated Analytical Report Canvas
        val report = engineState.analystReport
        if (report == null) {
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Analytics, contentDescription = null, modifier = Modifier.size(36.dp), tint = posColors.accentBlue)
                        Text(
                            if (isSw) "Tayari Kuchambua Data Zako" else "Ready to Analyze CSV & POS Data",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            if (isSw) "Bonyeza 'Pakia Data za POS' au chagua CSV/gs:// juu, kisha uliza swali lolote la biashara."
                            else "Tap 'Load Live POS Tables' or import any CSV/gs:// file above, then ask a question to render interactive charts, anomaly scans, and exportable reports.",
                            style = MaterialTheme.typography.bodySmall,
                            color = posColors.mutedText,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            // Executive Summary + Export Strip
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = posColors.accentBlueContainer.copy(alpha = 0.4f)),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (report.question.isNotBlank()) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                Surface(
                                    shape = RoundedCornerShape(
                                        topStart = 18.dp,
                                        topEnd = 18.dp,
                                        bottomEnd = 5.dp,
                                        bottomStart = 18.dp
                                    ),
                                    color = posColors.accentBlueContainer.copy(alpha = 0.68f)
                                ) {
                                    Text(
                                        report.question,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                modifier = Modifier.size(36.dp),
                                shape = CircleShape,
                                color = posColors.accentBlueContainer
                            ) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        tint = posColors.accentBlue,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    if (isSw) "Jibu la mchambuzi" else "Analyst response",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.mutedText
                                )
                                Text(
                                    report.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surface) {
                                Text(
                                    text = if (report.isAiGenerated) "Gemini grounded" else "Stats",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                )
                            }
                        }
                        if (report.fallbackNotice.isNotBlank()) {
                            Text(report.fallbackNotice, style = MaterialTheme.typography.labelSmall, color = posColors.warning)
                        }
                        Text(report.executiveSummary, style = MaterialTheme.typography.bodyMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(onClick = { exportReportJsonLauncher.launch("report_${System.currentTimeMillis()}.json") }) {
                                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("report.json")
                            }
                            OutlinedButton(onClick = { exportPdfLauncher.launch("analyst_report_${System.currentTimeMillis()}.pdf") }) {
                                Text(if (isSw) "Ripoti PDF" else "PDF Report")
                            }
                            OutlinedButton(onClick = { exportHtmlLauncher.launch("report_${System.currentTimeMillis()}.html") }) {
                                Text("HTML Report")
                            }
                            OutlinedButton(onClick = { exportZipLauncher.launch("analyst_bundle_${System.currentTimeMillis()}.zip") }) {
                                Text("ZIP Bundle")
                            }
                        }
                    }
                }
            }

            // Key Insights
            if (report.insights.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Key Findings", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        report.insights.forEach { ins ->
                            val container = when (ins.severity) {
                                "positive" -> posColors.successContainer.copy(alpha = 0.35f)
                                "warning" -> posColors.warningContainer.copy(alpha = 0.45f)
                                "critical" -> posColors.dangerContainer.copy(alpha = 0.45f)
                                else -> MaterialTheme.colorScheme.surface
                            }
                            Card(
                                shape = RoundedCornerShape(10.dp),
                                colors = CardDefaults.cardColors(containerColor = container),
                                border = BorderStroke(1.dp, posColors.border)
                            ) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(ins.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                        if (ins.metricBadge.isNotBlank()) {
                                            Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surface) {
                                                Text(ins.metricBadge, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                            }
                                        }
                                    }
                                    Text(ins.detail, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }

            // Charts
            report.charts.forEach { chart ->
                item(key = "chart_${chart.id}") {
                    AnalysisChartCard(chart = chart)
                }
            }

            // Summary Tables (<= 20 rows preview, full CSV export)
            report.tables.forEachIndexed { idx, tbl ->
                item(key = "tbl_${idx}_${tbl.title}") {
                    AnalysisTableCard(
                        table = tbl,
                        isSw = isSw,
                        onExportCsv = {
                            pendingCsvTableTitle = tbl.title
                            pendingCsvContent = CsvAndGcsLoader.buildCsvForAnalysisTable(tbl)
                            exportTableCsvLauncher.launch(CsvAndGcsLoader.buildSafeCsvFileName(tbl.title, "table_${idx + 1}"))
                        }
                    )
                }
            }

            // Methodology, Limitations & Recommendations
            item {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, posColors.border)
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.Info, contentDescription = null, tint = posColors.accentBlue, modifier = Modifier.size(17.dp))
                            Text("Methodology & Data Governance", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        Text(report.methodology, style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)

                        if (report.limitations.isNotEmpty()) {
                            HorizontalDivider()
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.Warning, contentDescription = null, tint = posColors.warning, modifier = Modifier.size(16.dp))
                                Text("Explicit Limitations & Caveats", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            }
                            report.limitations.forEach { lim ->
                                Text("• $lim", style = MaterialTheme.typography.bodySmall)
                            }
                        }

                        if (report.recommendations.isNotEmpty()) {
                            HorizontalDivider()
                            Text("Actionable Recommendations", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = posColors.success)
                            report.recommendations.forEachIndexed { idx, rec ->
                                Text("${idx + 1}. $rec", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnalysisChartCard(chart: AnalysisChartSpec) {
    val posColors = LocalPosColors.current
    val palette = listOf(
        MaterialTheme.colorScheme.primary,
        posColors.success,
        posColors.accentBlue,
        posColors.warning,
        MaterialTheme.colorScheme.tertiary,
        MaterialTheme.colorScheme.secondary
    )
    val chartImage = remember(chart.imageDataUrl) { decodeAnalystChartImage(chart.imageDataUrl) }
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, posColors.border)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(chart.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                    Text(
                        chart.type.uppercase(Locale.US),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            if (chartImage != null) {
                Image(
                    bitmap = chartImage,
                    contentDescription = chart.caption ?: chart.title,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp),
                    contentScale = ContentScale.Fit
                )
                chart.caption?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = posColors.mutedText) }
            } else {
                when (chart.type.lowercase(Locale.US)) {
                "pie" -> {
                    val total = chart.values.sumOf { abs(it) }.takeIf { it > 0.0 } ?: 1.0
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Canvas(modifier = Modifier.size(130.dp)) {
                            val strokeW = size.minDimension * 0.28f
                            val arcSize = Size(size.width - strokeW, size.height - strokeW)
                            val topLeft = Offset(strokeW / 2f, strokeW / 2f)
                            var startAngle = -90f
                            chart.values.forEachIndexed { idx, v ->
                                val sweep = ((abs(v) / total) * 360.0).toFloat()
                                drawArc(
                                    color = palette[idx % palette.size],
                                    startAngle = startAngle,
                                    sweepAngle = sweep.coerceAtLeast(1f),
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokeW)
                                )
                                startAngle += sweep
                            }
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            chart.labels.zip(chart.values).take(6).forEachIndexed { idx, (lbl, v) ->
                                val pct = (abs(v) * 100.0) / total
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Surface(color = palette[idx % palette.size], shape = RoundedCornerShape(3.dp), modifier = Modifier.size(10.dp)) {}
                                    Text("$lbl (${String.format(Locale.US, "%.1f", pct)}%)", style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }

                "line" -> {
                    val allVals = chart.values + chart.secondaryValues
                    val minV = allVals.minOrNull() ?: 0.0
                    val maxV = allVals.maxOrNull()?.takeIf { it > minV } ?: (minV + 1.0)
                    val primaryCol = MaterialTheme.colorScheme.primary
                    val trendCol = posColors.warning
                    val gridCol = posColors.border
                    Canvas(modifier = Modifier.fillMaxWidth().height(160.dp)) {
                        val n = chart.values.size.coerceAtLeast(2)
                        val pad = 16f
                        val w = size.width - pad * 2
                        val h = size.height - pad * 2
                        for (g in 0..3) {
                            val y = pad + (h * g / 3f)
                            drawLine(gridCol, Offset(pad, y), Offset(size.width - pad, y), strokeWidth = 1f)
                        }
                        val path = Path()
                        chart.values.forEachIndexed { i, v ->
                            val x = pad + (w * i / (n - 1).coerceAtLeast(1))
                            val y = pad + h - (((v - minV) / (maxV - minV)).toFloat() * h)
                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            drawCircle(primaryCol, radius = 5f, center = Offset(x, y))
                        }
                        drawPath(path, primaryCol, style = Stroke(width = 4f, cap = StrokeCap.Round))

                        if (chart.secondaryValues.size >= 2) {
                            val tPath = Path()
                            chart.secondaryValues.forEachIndexed { i, v ->
                                val x = pad + (w * i / (n - 1).coerceAtLeast(1))
                                val y = pad + h - (((v - minV) / (maxV - minV)).toFloat() * h)
                                if (i == 0) tPath.moveTo(x, y) else tPath.lineTo(x, y)
                            }
                            drawPath(
                                tPath,
                                trendCol,
                                style = Stroke(width = 3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(chart.labels.firstOrNull().orEmpty(), style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                        Text("Dashed = OLS trend", style = MaterialTheme.typography.labelSmall, color = posColors.warning)
                        Text(chart.labels.lastOrNull().orEmpty(), style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                    }
                }

                "scatter" -> {
                    val xs = chart.secondaryValues
                    val ys = chart.values
                    val minX = xs.minOrNull() ?: 0.0
                    val maxX = xs.maxOrNull()?.takeIf { it > minX } ?: (minX + 1.0)
                    val minY = ys.minOrNull() ?: 0.0
                    val maxY = ys.maxOrNull()?.takeIf { it > minY } ?: (minY + 1.0)
                    val dotColor = posColors.accentBlue
                    val axisColor = posColors.border
                    Canvas(modifier = Modifier.fillMaxWidth().height(155.dp)) {
                        val pad = 16f
                        val w = size.width - pad * 2
                        val h = size.height - pad * 2
                        drawLine(axisColor, Offset(pad, size.height - pad), Offset(size.width - pad, size.height - pad), 2f)
                        drawLine(axisColor, Offset(pad, pad), Offset(pad, size.height - pad), 2f)
                        xs.zip(ys).forEach { (xv, yv) ->
                            val px = pad + (((xv - minX) / (maxX - minX)).toFloat() * w)
                            val py = pad + h - (((yv - minY) / (maxY - minY)).toFloat() * h)
                            drawCircle(dotColor.copy(alpha = 0.78f), radius = 6f, center = Offset(px, py))
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("X: ${chart.xLabel}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                        Text("Y: ${chart.yLabel}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                    }
                }

                "heatmap" -> {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        chart.heatmapRowLabels.forEachIndexed { rIdx, rowLbl ->
                            val rowVals = chart.heatmapMatrix.getOrNull(rIdx).orEmpty()
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(rowLbl.take(10), style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(72.dp), maxLines = 1)
                                rowVals.forEach { r ->
                                    val cellColor: Color = when {
                                        r >= 0.5 -> posColors.success.copy(alpha = (0.25f + (abs(r).toFloat() * 0.65f)).coerceIn(0.2f, 0.9f))
                                        r <= -0.5 -> posColors.danger.copy(alpha = (0.25f + (abs(r).toFloat() * 0.65f)).coerceIn(0.2f, 0.9f))
                                        else -> MaterialTheme.colorScheme.primary.copy(alpha = (0.12f + abs(r).toFloat() * 0.45f))
                                    }
                                    Surface(
                                        color = cellColor,
                                        shape = RoundedCornerShape(4.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = String.format(Locale.US, "%.2f", r),
                                            style = MaterialTheme.typography.labelSmall,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    if (chart.values.isEmpty() || chart.labels.isEmpty()) {
                        Text(chart.caption ?: "Chart preview is unavailable.", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                    } else {
                        val maxVal = chart.values.maxOfOrNull { abs(it) }?.takeIf { it > 0.0 } ?: 1.0
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            chart.labels.zip(chart.values).take(10).forEachIndexed { idx, (lbl, v) ->
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(lbl, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(96.dp))
                                    Box(Modifier.weight(1f).height(14.dp)) {
                                        val barColor = palette[idx % palette.size]
                                        val trackColor = posColors.border.copy(alpha = 0.4f)
                                        Canvas(Modifier.fillMaxSize()) {
                                            drawRect(trackColor, size = size)
                                            val frac = (abs(v) / maxVal).toFloat().coerceIn(0.03f, 1f)
                                            drawRect(barColor, size = Size(size.width * frac, size.height))
                                        }
                                    }
                                    Text(String.format(Locale.US, "%,.2f", v), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
            }
        }
    }
}

private fun decodeAnalystChartImage(dataUrl: String?): ImageBitmap? {
    if (dataUrl == null || !dataUrl.startsWith("data:image/")) return null
    val encoded = dataUrl.substringAfter(',', "")
    if (encoded.isBlank() || encoded.length > 6_000_000) return null
    val bytes = runCatching { Base64.decode(encoded, Base64.DEFAULT) }.getOrNull() ?: return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sampleSize = 1
    while (bounds.outWidth / sampleSize > 1400 || bounds.outHeight / sampleSize > 1000) sampleSize *= 2
    return runCatching {
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sampleSize })?.asImageBitmap()
    }.getOrNull()
}

@Composable
private fun AnalysisTableCard(
    table: AnalysisTableSpec,
    isSw: Boolean = false,
    onExportCsv: () -> Unit = {}
) {
    val posColors = LocalPosColors.current
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, posColors.border)
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    table.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = onExportCsv,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("export_analysis_table_csv_button")
                ) {
                    Icon(
                        Icons.Filled.Download,
                        contentDescription = if (isSw) "Pakua CSV" else "Export CSV",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (isSw) "CSV" else "Export CSV")
                }
            }
            Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    table.headers.forEach { h ->
                        Text(h, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.width(108.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                HorizontalDivider()
                table.rows.take(20).forEach { r ->
                    Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        r.forEach { cell ->
                            Text(cell, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(108.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    HorizontalDivider(color = posColors.border.copy(alpha = 0.35f))
                }
            }
            if (table.note.isNotBlank()) {
                Text(table.note, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
            }
        }
    }
}

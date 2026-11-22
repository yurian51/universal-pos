package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.finance.TallyXmlExportEngine
import com.example.domain.finance.TallyXmlExportResult
import com.example.domain.model.PosPermission
import com.example.ui.PosUiState

@Composable
fun TallyXmlExportScreen(state: PosUiState) {
    val context = LocalContext.current
    var pendingXml by remember { mutableStateOf<String?>(null) }
    var exportResult by remember { mutableStateOf<TallyXmlExportResult?>(null) }
    var saveMessage by remember { mutableStateOf<String?>(null) }
    val canExport = state.hasPermission(PosPermission.ACCESS_FINANCIALS) ||
        state.hasPermission(PosPermission.MANAGE_ACCOUNTING)

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/xml")
    ) { uri ->
        if (uri != null) {
            val xml = pendingXml
            if (xml.isNullOrBlank()) {
                exportResult = null
            } else {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { output ->
                        output.write(xml.toByteArray(Charsets.UTF_8))
                    } ?: throw IllegalStateException("Could not open destination file")
                }.onSuccess {
                    saveMessage = "XML file saved successfully."
                }.onFailure { error ->
                    saveMessage = "Save failed: " + error.message
                }
            }
        }
        pendingXml = null
    }

    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).testTag("tally_xml_export_screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (state.language == "sw") "Tally XML Export" else "Tally XML Export", style = MaterialTheme.typography.titleLarge)
                Text(
                    if (state.language == "sw")
                        "Hamisha journal vouchers kwenda Tally kwa XML. Rekodi zisizo na tarehe au zenye salio lisilo sawa zitarukwa na kuorodheshwa."
                    else "Export journal vouchers for Tally using XML. Undated, incomplete or unbalanced entries are skipped and reported.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    if (state.language == "sw") "Sarafu: ${state.activeBusiness?.currency ?: "TZS"} • Journal zilizopo: ${state.journalEntries.size}"
                    else "Currency: ${state.activeBusiness?.currency ?: "TZS"} • Available journals: ${state.journalEntries.size}",
                    style = MaterialTheme.typography.bodySmall
                )
                Button(
                    enabled = canExport && state.journalEntries.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().testTag("generate_tally_xml"),
                    onClick = {
                        val result = TallyXmlExportEngine.exportJournalVouchers(
                            companyName = state.activeBusiness?.name ?: "Universal POS Business",
                            entries = state.journalEntries,
                            currency = state.activeBusiness?.currency ?: "TZS",
                            timeZoneId = state.activeBusiness?.timezone ?: "Africa/Dar_es_Salaam"
                        )
                        exportResult = result
                        saveMessage = null
                        pendingXml = result.xml
                        if (result.exportedCount > 0) {
                            saveLauncher.launch("universal_pos_tally_journals.xml")
                        }
                    }
                ) { Text(if (state.language == "sw") "Tengeneza na hifadhi XML" else "Generate and save XML") }
                if (!canExport) {
                    Text("ACCESS_FINANCIALS or MANAGE_ACCOUNTING permission is required.", color = MaterialTheme.colorScheme.error)
                }
                if (state.journalEntries.isEmpty()) {
                    Text(if (state.language == "sw") "Hakuna journal entries zilizopatikana kwa sasa." else "No journal entries are currently available.")
                }
            }
        }
        exportResult?.let { result ->
            Card {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (state.language == "sw") "Muhtasari wa export" else "Export summary", style = MaterialTheme.typography.titleMedium)
                    Text("Exported vouchers: ${result.exportedCount}")
                    Text("Skipped journals: ${result.skippedCount}")
                    saveMessage?.let { message ->
                        Text(message, color = if (message.startsWith("Save failed")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                    }
                    result.skippedReasons.forEach { reason ->
                        Text("• " + reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

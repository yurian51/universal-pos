package space.altavox.ui.screens.v4p1

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import space.altavox.data.local.BulkOperationBatchEntity
import space.altavox.data.local.BulkOperationTemplateEntity
import space.altavox.data.local.ImportCheckpointEntity
import space.altavox.data.local.ImportMigrationJobEntity
import space.altavox.domain.enterprise.v4.BulkConditionFilter
import space.altavox.domain.enterprise.v4.BulkFilterOperator
import space.altavox.domain.enterprise.v4.BulkOperationType
import space.altavox.domain.enterprise.v4.BulkOperationsStudioEngine
import space.altavox.domain.enterprise.v4.BulkPreviewResult
import space.altavox.domain.enterprise.v4.DataImportStudioEngine
import space.altavox.domain.enterprise.v4.ImportEntityType
import space.altavox.domain.enterprise.v4.ImportPreflightResult
import space.altavox.domain.model.BusinessMember
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Expense
import space.altavox.domain.model.Product
import space.altavox.domain.model.PurchaseOrder
import space.altavox.domain.model.Sale
import space.altavox.domain.model.Supplier
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

@Composable
fun BulkOpsStudioV4Tab(
    products: List<Product>,
    customers: List<Customer>,
    suppliers: List<Supplier>,
    expenses: List<Expense>,
    purchases: List<PurchaseOrder>,
    members: List<BusinessMember>,
    sales: List<Sale>,
    actorUid: String,
    batches: List<BulkOperationBatchEntity>,
    templates: List<BulkOperationTemplateEntity>,
    isSw: Boolean,
    canManage: Boolean,
    onSaveBatchPreview: (BulkPreviewResult, String) -> Unit,
    onRollbackBatch: (String) -> Unit,
    onSaveTemplate: (name: String, op: BulkOperationType, value: String, filter: BulkConditionFilter) -> Unit,
    onNotify: (String) -> Unit
) {
    val posColors = LocalPosColors.current
    val clipboard = LocalClipboardManager.current
    var selectedOp by remember { mutableStateOf(BulkOperationType.PRICE_PCT) }
    var rawValue by remember { mutableStateOf("5") }
    var filterField by remember { mutableStateOf("") }
    var filterOp by remember { mutableStateOf(BulkFilterOperator.ALL) }
    var filterVal by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf<BulkPreviewResult?>(null) }
    var confirmCommit by remember { mutableStateOf(false) }

    val activeFilter = remember(filterField, filterOp, filterVal) {
        BulkConditionFilter(filterField, filterOp, filterVal)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                if (isSw) "Bulk Operations Studio (Preview & Audit)" else "Bulk Operations Studio (Preview & Audit)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                if (isSw) "Hakiki tofauti kabla/baada, weka masharti IF/THEN, na hifadhi nakala ya kurejesha (rollback). Mauzo ya fedha hayafutwi."
                else "Preview before/after diffs with IF/THEN conditions, impact estimates, CSV export, and rollback snapshots. Finalized sales are never hard-deleted.",
                style = MaterialTheme.typography.bodySmall,
                color = posColors.mutedText
            )
        }
        if (templates.isNotEmpty()) {
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    templates.forEach { tpl ->
                        FilterChip(
                            selected = false,
                            onClick = {
                                runCatching { BulkOperationType.valueOf(tpl.operationType) }.getOrNull()?.let { selectedOp = it }
                                rawValue = tpl.defaultValue
                                filterField = tpl.filterField
                                filterOp = runCatching { BulkFilterOperator.valueOf(tpl.filterOperator) }.getOrDefault(BulkFilterOperator.ALL)
                                filterVal = tpl.filterValue
                                preview = null
                                onNotify("Loaded template: ${tpl.name}")
                            },
                            label = { Text(tpl.name) }
                        )
                    }
                }
            }
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BulkOperationType.entries.forEach { op ->
                    FilterChip(
                        selected = selectedOp == op,
                        onClick = { selectedOp = op; preview = null },
                        label = { Text("${op.targetEntity}: ${if (isSw) op.labelSw else op.labelEn}") }
                    )
                }
            }
        }
        item {
            OutlinedTextField(
                value = rawValue,
                onValueChange = { rawValue = it },
                label = { Text("${selectedOp.targetEntity} Value (${selectedOp.labelEn})") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("v4_bulk_value_input")
            )
        }
        item {
            Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))) {
                Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (isSw) "Sharti la IF/THEN (Hiari)" else "Conditional Filter IF/THEN (Optional)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        BulkFilterOperator.entries.forEach { fo ->
                            FilterChip(selected = filterOp == fo, onClick = { filterOp = fo }, label = { Text(fo.label) })
                        }
                    }
                    if (filterOp != BulkFilterOperator.ALL) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = filterField,
                                onValueChange = { filterField = it },
                                label = { Text("Field (category, stock, tier)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = filterVal,
                                onValueChange = { filterVal = it },
                                label = { Text("Match Value") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        val res = when (selectedOp.targetEntity) {
                            "PRODUCT" -> BulkOperationsStudioEngine.previewProductOperation(
                                products, products.map { it.id }.toSet(), selectedOp, rawValue, activeFilter
                            )
                            "CUSTOMER" -> BulkOperationsStudioEngine.previewCustomerOperation(
                                customers, customers.map { it.id }.toSet(), selectedOp, rawValue, activeFilter
                            )
                            "SUPPLIER" -> BulkOperationsStudioEngine.previewSupplierOperation(
                                suppliers, suppliers.map { it.id }.toSet(), rawValue
                            )
                            "EXPENSE" -> BulkOperationsStudioEngine.previewExpenseRecategorize(
                                expenses, expenses.map { it.id }.toSet(), rawValue
                            )
                            "PURCHASE" -> BulkOperationsStudioEngine.previewPurchaseQcUpdate(
                                purchases, purchases.map { it.id }.toSet(), rawValue
                            )
                            "EMPLOYEE" -> BulkOperationsStudioEngine.previewMemberOperation(
                                members, members.map { it.id }.toSet(), selectedOp, rawValue, actorUid
                            )
                            else -> BulkOperationsStudioEngine.previewSaleAnnotation(
                                sales, sales.map { it.id }.toSet(), rawValue
                            )
                        }
                        res.onSuccess { preview = it }
                            .onFailure { onNotify(it.message ?: "Preview failed.") }
                    },
                    enabled = canManage,
                    modifier = Modifier.weight(1f).testTag("v4_bulk_preview_button")
                ) {
                    Text(if (isSw) "Kagua Tofauti" else "Preview Diffs")
                }
                OutlinedButton(
                    onClick = {
                        val autoName = "${selectedOp.targetEntity}-${selectedOp.name.take(8)}"
                        onSaveTemplate(autoName, selectedOp, rawValue, activeFilter)
                    },
                    enabled = canManage
                ) {
                    Icon(Icons.Filled.Save, contentDescription = "Save template")
                    Spacer(Modifier.width(4.dp))
                    Text(if (isSw) "Templeti" else "Template")
                }
            }
        }

        preview?.let { p ->
            item {
                Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f))) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Preview: ${p.affectedCount} record(s) • Impact units: ${p.estimatedInventoryUnitsAffected}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        if (p.estimatedPriceDeltaMinor != 0L) {
                            Text("Net price delta (minor units): ${p.estimatedPriceDeltaMinor}", style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFamily)
                        }
                        if (p.warning.isNotBlank()) Text(p.warning, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        p.rows.take(8).forEach { r ->
                            Text("${r.label}: ${r.beforeValue} → ${r.afterValue}", style = MaterialTheme.typography.bodySmall, fontFamily = JetBrainsMonoFamily)
                        }
                        if (p.rows.size > 8) Text("+${p.rows.size - 8} more rows", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(BulkOperationsStudioEngine.encodeDiffCsv(p.rows)))
                                    onNotify(if (isSw) "CSV ya tofauti imenakiliwa." else "Diff CSV copied to clipboard.")
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = "Copy CSV")
                                Spacer(Modifier.width(4.dp))
                                Text("CSV")
                            }
                            Button(
                                onClick = {
                                    if (p.requiresConfirmation) confirmCommit = true else {
                                        onSaveBatchPreview(p, "${selectedOp.name} = $rawValue")
                                        preview = null
                                    }
                                },
                                enabled = canManage,
                                modifier = Modifier.weight(1f).testTag("v4_bulk_commit_batch_button")
                            ) {
                                Text(if (isSw) "Hifadhi (${p.affectedCount})" else "Log Batch (${p.affectedCount})")
                            }
                        }
                    }
                }
            }
        }

        if (batches.isNotEmpty()) {
            item {
                Text(if (isSw) "Historia ya Batches" else "Saved Batch History", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            items(batches, key = { it.id }) { batch ->
                Card(shape = RoundedCornerShape(10.dp)) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("${batch.operationType} • ${batch.affectedCount} row(s) • ${batch.status}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Text("${batch.parameterSummary} • by ${batch.executedByName}", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText, fontFamily = JetBrainsMonoFamily)
                        }
                        if (canManage && batch.status != "ROLLED_BACK") {
                            TextButton(onClick = { onRollbackBatch(batch.id) }) {
                                Icon(Icons.Filled.Restore, contentDescription = "Rollback batch")
                                Spacer(Modifier.width(2.dp))
                                Text(if (isSw) "Rejesha" else "Rollback")
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmCommit && preview != null) {
        val p = preview!!
        AlertDialog(
            onDismissRequest = { confirmCommit = false },
            title = { Text(if (isSw) "Thibitisha Operesheni Hii" else "Confirm High-Impact Batch") },
            text = { Text("You are about to log ${p.operationType.name} impacting ${p.affectedCount} ${p.operationType.targetEntity} record(s). A rollback snapshot will be persisted.") },
            confirmButton = {
                Button(onClick = {
                    onSaveBatchPreview(p, "${selectedOp.name} = $rawValue")
                    preview = null
                    confirmCommit = false
                }) { Text(if (isSw) "Thibitisha" else "Confirm") }
            },
            dismissButton = {
                TextButton(onClick = { confirmCommit = false }) { Text(if (isSw) "Ghairi" else "Cancel") }
            }
        )
    }
}

@Composable
fun ImportMigrationStudioV4Tab(
    products: List<Product>,
    customers: List<Customer>,
    suppliers: List<Supplier>,
    jobs: List<ImportMigrationJobEntity>,
    checkpoints: List<ImportCheckpointEntity>,
    branchId: String,
    isSw: Boolean,
    canManage: Boolean,
    onSaveJob: (fileName: String, preflight: ImportPreflightResult) -> Unit,
    onRollbackJob: (String) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val posColors = LocalPosColors.current
    val ckptByJob = remember(checkpoints) { checkpoints.associateBy { it.jobId } }
    var entityType by remember { mutableStateOf(ImportEntityType.PRODUCT) }
    var fileName by remember { mutableStateOf("sample_import.csv") }
    var csvText by remember(entityType) { mutableStateOf(entityType.sampleCsv) }
    var preflight by remember(entityType) { mutableStateOf<ImportPreflightResult?>(null) }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
            fileName = uri.lastPathSegment?.substringAfterLast('/') ?: "selected.csv"
            csvText = content
            preflight = null
            onNotify(if (isSw) "Faili limepakiwa kwa usalama (SAF)." else "File loaded via SAF picker (zero storage permission).")
        }.onFailure {
            onNotify(it.message ?: "Failed to read file.")
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                if (isSw) "Data Import & Migration Studio (CSV / JSON / XML)" else "Data Import & Migration Studio (CSV / JSON / XML)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                if (isSw) "Inakagua muundo, nakala, namba za Tanzania (+255), reconciliation, na rollback journal bila kufuta data halisi."
                else "Auto-detects CSV/JSON/XML, profiles missing/duplicate rows, normalizes +255 phones, builds idempotency keys & rollback journals.",
                style = MaterialTheme.typography.bodySmall,
                color = posColors.mutedText
            )
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ImportEntityType.entries.forEach { t ->
                    FilterChip(selected = entityType == t, onClick = { entityType = t }, label = { Text(t.name) })
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { filePicker.launch(arrayOf("text/csv", "text/comma-separated-values", "application/json", "text/xml", "application/xml", "text/plain")) },
                    enabled = canManage,
                    modifier = Modifier.weight(1f).testTag("v4_import_pick_csv_button")
                ) {
                    Icon(Icons.Filled.UploadFile, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(if (isSw) "Chagua Faili" else "Pick File (SAF)", maxLines = 1)
                }
                Button(
                    onClick = {
                        DataImportStudioEngine.preflightCsv(
                            entityType, csvText, products, customers, branchId, fileName, suppliers
                        )
                            .onSuccess { preflight = it }
                            .onFailure { onNotify(it.message ?: "Validation failed.") }
                    },
                    enabled = canManage,
                    modifier = Modifier.weight(1f).testTag("v4_import_validate_button")
                ) {
                    Text(if (isSw) "Kagua (Dry-Run)" else "Run Dry-Run", maxLines = 1)
                }
            }
        }
        item {
            OutlinedTextField(
                value = csvText,
                onValueChange = { csvText = it; preflight = null },
                label = { Text("Source Content ($fileName)") },
                minLines = 4,
                maxLines = 8,
                modifier = Modifier.fillMaxWidth()
            )
        }

        preflight?.let { pf ->
            item {
                Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "${pf.sourceFormat} Preflight: ${pf.acceptedCount} accepted • ${pf.rejectedCount} quarantined (of ${pf.totalRows})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        pf.profile?.let { prof ->
                            Text(
                                "Profile: ${prof.columnCount} cols • ${prof.missingValueCells} empty cells • ${prof.duplicateKeyCount} duplicates",
                                style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFamily, color = posColors.mutedText
                            )
                        }
                        pf.reconciliation?.let { rec ->
                            Text(
                                "Recon: ${rec.chunkCount} chunk(s) • Units: ${rec.sourceTotalUnits} • Value (minor): ${rec.acceptedTotalMinor}",
                                style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFamily, color = posColors.mutedText
                            )
                        }
                        Text("SHA-256: ${pf.contentSha256.take(20)}…", style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFamily, color = posColors.mutedText)
                        pf.rejections.take(5).forEach { rej ->
                            Text("Row ${rej.rowNumber} (${rej.label}): ${rej.reasons.joinToString()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                        if (canManage) {
                            Button(onClick = { onSaveJob(fileName, pf); preflight = null }, modifier = Modifier.fillMaxWidth()) {
                                Text(if (isSw) "Hifadhi Checkpoint & Ripoti" else "Save Checkpoint & Audit Job")
                            }
                        }
                    }
                }
            }
        }

        if (jobs.isNotEmpty()) {
            item { Text(if (isSw) "Historia ya Uhamisho & Checkpoints" else "Migration History & Checkpoints", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }
            items(jobs, key = { it.id }) { j ->
                val ck = ckptByJob[j.id]
                Card(shape = RoundedCornerShape(10.dp)) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("${j.entityType} • ${j.sourceFileName} • ${j.status}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Ok: ${j.acceptedRows} / Err: ${j.rejectedRows} • ${ck?.sourceFormat ?: "CSV"} (${ck?.completedChunks ?: 1}/${ck?.totalChunks ?: 1} chunks) • ${j.contentSha256.take(10)}",
                                style = MaterialTheme.typography.bodySmall, fontFamily = JetBrainsMonoFamily, color = posColors.mutedText
                            )
                        }
                        if (canManage && j.status != "ROLLED_BACK") {
                            TextButton(onClick = { onRollbackJob(j.id) }) {
                                Text(if (isSw) "Rejesha" else "Rollback")
                            }
                        }
                    }
                }
            }
        }
    }
}

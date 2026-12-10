package space.altavox.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.finance.ReceiptOcrParser
import space.altavox.domain.model.BusinessDefaults
import space.altavox.domain.model.PosStrings
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class ExpenseBilledRowDraft(
    val name: String,
    val qty: Long,
    val rateMinor: Long
) {
    val lineTotalMinor: Long get() = qty.coerceAtLeast(1L) * rateMinor.coerceAtLeast(0L)
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ExpenseEntryDialog(
    strings: PosStrings,
    currency: String,
    expensePrefix: String,
    categories: List<String>,
    existingCount: Int,
    onAddCategory: (String) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: (
        title: String,
        category: String,
        amountMinor: Long,
        method: String,
        notes: String,
        expenseNumber: String,
        expenseDateIso: String,
        expenseTimeLabel: String,
        firmName: String,
        taxEnabled: Boolean,
        taxMinor: Long,
        billedItems: List<Map<String, Any>>
    ) -> Unit
) {
    val context = LocalContext.current
    val safeCategories = categories.ifEmpty { BusinessDefaults.DEFAULT_EXPENSE_CATEGORIES }
    val defaultDate = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val defaultTime = remember { SimpleDateFormat("HH:mm", Locale.US).format(Date()) }
    var expenseNumber by remember { mutableStateOf("$expensePrefix-${1001 + existingCount}") }
    var dateIso by remember { mutableStateOf(defaultDate) }
    var timeLabel by remember { mutableStateOf(defaultTime) }
    var firmName by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var selectedCategory by remember(safeCategories) { mutableStateOf(safeCategories.first()) }
    var categoryExpanded by remember { mutableStateOf(false) }
    var newCategoryInput by remember { mutableStateOf("") }
    var showAddCategoryRow by remember { mutableStateOf(false) }
    var method by remember { mutableStateOf("CASH") }
    var amountInput by remember { mutableStateOf("") }
    var taxEnabled by remember { mutableStateOf(false) }
    var taxInput by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var ocrStatus by remember { mutableStateOf<String?>(null) }
    var recognizedText by remember { mutableStateOf("") }
    var isReadingReceipt by remember { mutableStateOf(false) }

    var itemNameInput by remember { mutableStateOf("") }
    var itemQtyInput by remember { mutableStateOf("1") }
    var itemRateInput by remember { mutableStateOf("") }
    val billedRows = remember { mutableStateListOf<ExpenseBilledRowDraft>() }

    val itemsSubtotalMinor = billedRows.sumOf { it.lineTotalMinor }
    val baseAmountMinor = if (billedRows.isNotEmpty()) {
        itemsSubtotalMinor
    } else {
        MoneyFormatter.parseInputToMinor(amountInput, currency)
    }
    val taxMinor = if (taxEnabled) MoneyFormatter.parseInputToMinor(taxInput, currency) else 0L
    val grandTotalMinor = (baseAmountMinor + taxMinor).coerceAtLeast(0L)

    val receiptImageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val image = try {
                InputImage.fromFilePath(context, uri)
            } catch (error: IOException) {
                ocrStatus = "${strings.receiptOcrFailure}: ${error.localizedMessage ?: "Unable to open image"}"
                null
            } catch (error: IllegalArgumentException) {
                ocrStatus = "${strings.receiptOcrFailure}: ${error.localizedMessage ?: "Unsupported image"}"
                null
            } catch (error: SecurityException) {
                ocrStatus = "${strings.receiptOcrFailure}: ${error.localizedMessage ?: "Image access was denied"}"
                null
            }

            if (image != null) {
                isReadingReceipt = true
                ocrStatus = strings.receiptOcrProcessing
                val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                recognizer.process(image)
                    .addOnSuccessListener { result ->
                        val parsed = ReceiptOcrParser.parse(result.text)
                        recognizedText = parsed.recognizedText
                        if (parsed.merchantName.isNotBlank() && firmName.isBlank()) {
                            firmName = parsed.merchantName
                            if (title.isBlank()) title = "${strings.receiptOcrExpenseTitle} ${parsed.merchantName}"
                        }
                        if (parsed.totalAmountInput.isNotBlank() && amountInput.isBlank() && billedRows.isEmpty()) {
                            amountInput = parsed.totalAmountInput
                        }
                        ocrStatus = if (parsed.recognizedText.isBlank()) {
                            strings.receiptOcrNoText
                        } else {
                            strings.receiptOcrSuccess
                        }
                    }
                    .addOnFailureListener { error ->
                        ocrStatus = "${strings.receiptOcrFailure}: ${error.localizedMessage ?: "Recognition failed"}"
                    }
                    .addOnCompleteListener {
                        isReadingReceipt = false
                        recognizer.close()
                    }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.expenseEntryTitle) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { receiptImageLauncher.launch("image/*") },
                    enabled = !isReadingReceipt,
                    modifier = Modifier.fillMaxWidth().testTag("expense_receipt_ocr_button")
                ) {
                    Icon(Icons.Filled.DocumentScanner, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (isReadingReceipt) strings.receiptOcrProcessing else strings.scanReceipt)
                }
                ocrStatus?.let { status ->
                    Text(
                        text = status,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("expense_receipt_ocr_status")
                    )
                }
                if (recognizedText.isNotBlank()) {
                    Text(
                        text = recognizedText,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 4,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("expense_receipt_ocr_preview")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = expenseNumber,
                        onValueChange = { expenseNumber = it },
                        label = { Text(strings.expenseNumber) },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("expense_number_input")
                    )
                    OutlinedTextField(
                        value = dateIso,
                        onValueChange = { dateIso = it },
                        label = { Text(strings.expenseDate) },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("expense_date_input")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = timeLabel,
                        onValueChange = { timeLabel = it },
                        label = { Text(strings.expenseTime) },
                        singleLine = true,
                        modifier = Modifier.weight(0.7f)
                    )
                    OutlinedTextField(
                        value = firmName,
                        onValueChange = { firmName = it },
                        label = { Text(strings.expenseVendor) },
                        singleLine = true,
                        modifier = Modifier.weight(1.3f).testTag("expense_firm_input")
                    )
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(strings.expenseDescription) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("expense_title_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.expenseCategory, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    TextButton(
                        onClick = { showAddCategoryRow = !showAddCategoryRow },
                        modifier = Modifier.testTag("expense_add_category_toggle")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text(strings.addExpenseCategory)
                    }
                }
                if (showAddCategoryRow) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newCategoryInput,
                            onValueChange = { newCategoryInput = it },
                            label = { Text(strings.newExpenseCategory) },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("expense_new_category_input")
                        )
                        OutlinedButton(
                            enabled = newCategoryInput.isNotBlank(),
                            onClick = {
                                val clean = newCategoryInput.trim()
                                onAddCategory(clean)
                                selectedCategory = clean
                                newCategoryInput = ""
                                showAddCategoryRow = false
                            }
                        ) { Text(strings.saveAction) }
                    }
                }
                ExposedDropdownMenuBox(
                    expanded = categoryExpanded,
                    onExpandedChange = { categoryExpanded = !categoryExpanded },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = selectedCategory,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(strings.expenseCategory) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                        singleLine = true,
                        modifier = Modifier
                            .menuAnchor()
                            .fillMaxWidth()
                            .testTag("expense_category_dropdown")
                    )
                    ExposedDropdownMenu(
                        expanded = categoryExpanded,
                        onDismissRequest = { categoryExpanded = false }
                    ) {
                        safeCategories.forEach { cat ->
                            DropdownMenuItem(
                                text = { Text(cat) },
                                onClick = {
                                    selectedCategory = cat
                                    categoryExpanded = false
                                }
                            )
                        }
                    }
                }

                HorizontalDivider()
                Text(strings.optionalBilledItems, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = itemNameInput,
                        onValueChange = { itemNameInput = it },
                        label = { Text(strings.expenseItem) },
                        singleLine = true,
                        modifier = Modifier.weight(1.3f)
                    )
                    OutlinedTextField(
                        value = itemQtyInput,
                        onValueChange = { itemQtyInput = it.filter { ch -> ch.isDigit() } },
                        label = { Text(strings.expenseQuantity) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(0.55f)
                    )
                    OutlinedTextField(
                        value = itemRateInput,
                        onValueChange = { itemRateInput = it },
                        label = { Text(strings.expenseRate) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(0.95f)
                    )
                    IconButton(
                        onClick = {
                            val name = itemNameInput.trim()
                            val qty = (itemQtyInput.toLongOrNull() ?: 1L).coerceAtLeast(1L)
                            val rate = MoneyFormatter.parseInputToMinor(itemRateInput, currency)
                            if (name.isNotBlank() && rate > 0L) {
                                billedRows.add(ExpenseBilledRowDraft(name, qty, rate))
                                itemNameInput = ""
                                itemQtyInput = "1"
                                itemRateInput = ""
                            }
                        }
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Add billed item")
                    }
                }
                billedRows.forEachIndexed { idx, row ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "${row.name} (${row.qty} × ${MoneyFormatter.format(row.rateMinor, currency)}) = ${MoneyFormatter.format(row.lineTotalMinor, currency)}",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { billedRows.removeAt(idx) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Remove billed item")
                            }
                        }
                    }
                }

                if (billedRows.isEmpty()) {
                    OutlinedTextField(
                        value = amountInput,
                        onValueChange = { amountInput = it },
                        label = { Text("${strings.expenseAmount} ($currency) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("expense_amount_input")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.includeExpenseTax, style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = taxEnabled,
                        onCheckedChange = { taxEnabled = it },
                        modifier = Modifier.testTag("expense_tax_switch")
                    )
                }
                if (taxEnabled) {
                    OutlinedTextField(
                        value = taxInput,
                        onValueChange = { taxInput = it },
                        label = { Text("${strings.expenseTaxAmount} ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("expense_tax_amount_input")
                    )
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("CASH", "BANK_TRANSFER", "MPESA").forEach { m ->
                        FilterChip(
                            selected = method == m,
                            onClick = { method = m },
                            label = { Text(m.replace('_', ' ')) }
                        )
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(strings.optionalNotes) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(strings.totalExpense, fontWeight = FontWeight.SemiBold)
                        Text(MoneyFormatter.format(grandTotalMinor, currency), fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = title.trim().isNotBlank() && grandTotalMinor > 0L,
                modifier = Modifier.testTag("confirm_save_expense_button"),
                onClick = {
                    val mappedItems = billedRows.map { r ->
                        mapOf(
                            "name" to r.name,
                            "qty" to r.qty,
                            "rateMinor" to r.rateMinor,
                            "amountMinor" to r.lineTotalMinor
                        )
                    }
                    onSubmit(
                        title.trim(),
                        selectedCategory,
                        grandTotalMinor,
                        method,
                        notes.trim(),
                        expenseNumber.trim(),
                        dateIso.trim(),
                        timeLabel.trim(),
                        firmName.trim(),
                        taxEnabled,
                        taxMinor,
                        mappedItems
                    )
                }
            ) { Text(strings.saveExpense) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancelAction) }
        }
    )
}

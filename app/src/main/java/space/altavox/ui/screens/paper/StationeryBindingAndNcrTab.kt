package space.altavox.ui.screens.paper

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import space.altavox.data.local.PaperProductEntity
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.PosPermission
import space.altavox.domain.paper.PaperConsumptionType
import space.altavox.domain.paper.PrintSides
import space.altavox.domain.paper.StationeryJobType
import space.altavox.domain.paper.StationeryStudioEngine
import space.altavox.ui.PosUiState
import space.altavox.ui.theme.LocalPosColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StationeryBindingAndNcrTab(
    posState: PosUiState,
    paperState: PaperWorkspaceUiState,
    paperViewModel: PaperViewModel,
    selectedPaperProduct: PaperProductEntity?,
    currency: String,
    isSwahili: Boolean,
    onCreateServiceOrder: (
        serviceProductId: String,
        serviceName: String,
        serviceCategory: String,
        customerName: String,
        customerPhone: String,
        quantity: Long,
        unit: String,
        paperSize: String,
        paperType: String,
        printSides: String,
        colourMode: String,
        pageCount: Long,
        copyCount: Long,
        finishing: String,
        designNotes: String,
        customerInstructions: String,
        quotedAmountMinor: Long
    ) -> Unit
) {
    val posColors = LocalPosColors.current
    val businessId = posState.activeBusiness?.id.orEmpty()
    val branchId = posState.activeBranch?.id?.ifBlank { "main" } ?: "main"
    val actorUid = posState.userProfile?.userId.orEmpty()
    val actorName = posState.userProfile?.displayName?.ifBlank { "Operator" } ?: "Operator"
    val canOperatePaper = posState.hasPermission(PosPermission.PAPER_CONSUMPTION_RECORD)

    // Section 1: Booklet 4-up Signature & Thesis Spine Estimator
    var docPagesInput by remember { mutableStateOf("84") }
    var docCopiesInput by remember { mutableStateOf("10") }
    var includeCardCover by remember { mutableStateOf(true) }
    var duplexBooklet by remember { mutableStateOf(true) }
    var selectedGsm by remember { mutableIntStateOf(80) }
    var thesisCustomerName by remember { mutableStateOf("") }
    var thesisQuoteInput by remember { mutableStateOf("") }

    val parsedDocPages = docPagesInput.toLongOrNull()?.coerceAtLeast(1L) ?: 1L
    val parsedDocCopies = docCopiesInput.toLongOrNull()?.coerceAtLeast(1L) ?: 1L
    val bookletSheetsNeeded = remember(parsedDocPages, parsedDocCopies, includeCardCover) {
        StationeryStudioEngine.calculateBookletSignatureSheets(
            contentPages = parsedDocPages,
            bookletCount = parsedDocCopies,
            includeSeparateCoverSheet = includeCardCover
        )
    }
    val spineEstimate = remember(parsedDocPages, duplexBooklet, selectedGsm) {
        StationeryStudioEngine.calculateThesisSpine(
            interiorPages = parsedDocPages,
            duplex = duplexBooklet,
            gsmWeight = selectedGsm
        )
    }

    // Section 2: NCR Serialized Book Run Generator
    var ncrCustomerName by remember { mutableStateOf("") }
    var ncrBookCountInput by remember { mutableStateOf("10") }
    var ncrSetsPerBookInput by remember { mutableStateOf("50") }
    var ncrPlyCount by remember { mutableIntStateOf(2) }
    var ncrStartNumInput by remember { mutableStateOf("1") }
    var ncrPrefix by remember { mutableStateOf("INV-") }
    var ncrQuoteInput by remember { mutableStateOf("") }

    val parsedNcrBooks = (ncrBookCountInput.toIntOrNull() ?: 1).coerceIn(1, 500)
    val parsedNcrSets = (ncrSetsPerBookInput.toIntOrNull() ?: 50).coerceIn(1, 500)
    val parsedNcrStart = (ncrStartNumInput.toLongOrNull() ?: 1L).coerceAtLeast(1L)
    val ncrRanges = remember(parsedNcrBooks, parsedNcrSets, parsedNcrStart, ncrPrefix) {
        StationeryStudioEngine.generateNcrSerialRanges(
            bookCount = parsedNcrBooks,
            setsPerBook = parsedNcrSets,
            startingNumber = parsedNcrStart,
            prefix = ncrPrefix,
            padDigits = 4
        )
    }
    val ncrTotalSheets = parsedNcrBooks.toLong() * parsedNcrSets.toLong() * ncrPlyCount.toLong()

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Booklet & Thesis Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, posColors.border)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (isSwahili) {
                        "Kikokotoo cha Kijitabu (4-Up) & Unene wa Tasnifu (Thesis)"
                    } else {
                        "Booklet Signature (4-Up) & Thesis Spine Estimator"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = docPagesInput,
                        onValueChange = { docPagesInput = it.filter(Char::isDigit).take(5) },
                        label = { Text(if (isSwahili) "Kurasa za Ndani" else "Interior Pages") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("stationery_booklet_pages_input")
                    )
                    OutlinedTextField(
                        value = docCopiesInput,
                        onValueChange = { docCopiesInput = it.filter(Char::isDigit).take(4) },
                        label = { Text(if (isSwahili) "Idadi ya Vitabu" else "Books / Copies") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("stationery_booklet_copies_input")
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(70, 80, 100, 120).forEach { gsm ->
                        FilterChip(
                            selected = selectedGsm == gsm,
                            onClick = { selectedGsm = gsm },
                            label = { Text("${gsm}gsm") }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (isSwahili) "Uchapaji pande 2 (Duplex)" else "Double-sided (Duplex)",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Switch(checked = duplexBooklet, onCheckedChange = { duplexBooklet = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (isSwahili) "Jalada la nje la kadi (Cover)" else "Separate Cardstock Cover",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Switch(checked = includeCardCover, onCheckedChange = { includeCardCover = it })
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(if (isSwahili) "Karatasi za Kijitabu (4-Up)" else "Booklet 4-Up Physical Sheets")
                            Text("$bookletSheetsNeeded sheets", fontWeight = FontWeight.Bold)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(if (isSwahili) "Unene wa Mgongo (Spine mm)" else "Estimated Spine Width")
                            Text(
                                "${spineEstimate.totalSpineMm} mm (${spineEstimate.interiorSheets} sh)",
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(if (isSwahili) "Ushauri wa Binding" else "Recommended Binding")
                            Text(
                                text = if (isSwahili) spineEstimate.recommendedBinding.titleSw else spineEstimate.recommendedBinding.titleEn,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = thesisCustomerName,
                        onValueChange = { thesisCustomerName = it },
                        label = { Text(if (isSwahili) "Jina la Mteja" else "Customer Name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = thesisQuoteInput,
                        onValueChange = { thesisQuoteInput = it },
                        label = { Text(if (isSwahili) "Bei ($currency)" else "Quote ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val thesisQuoteMinor = MoneyFormatter.parseInputToMinor(thesisQuoteInput, currency)
                    Button(
                        onClick = {
                            onCreateServiceOrder(
                                "STN-BIND-THESIS",
                                if (isSwahili) "Kujaladia / Kijitabu (${spineEstimate.totalSpineMm}mm)" else "Binding & Booklet (${spineEstimate.totalSpineMm}mm)",
                                StationeryJobType.THESIS_BINDING.category,
                                thesisCustomerName,
                                "",
                                parsedDocCopies,
                                "Book",
                                selectedPaperProduct?.paperSize ?: "A4",
                                "${selectedGsm}gsm",
                                if (duplexBooklet) "Double-sided" else "Single-sided",
                                "Black & White",
                                parsedDocPages,
                                parsedDocCopies,
                                spineEstimate.recommendedBinding.titleEn,
                                "Spine: ${spineEstimate.totalSpineMm}mm • ${spineEstimate.recommendedBinding.titleEn}",
                                "Booklet sheets: $bookletSheetsNeeded",
                                thesisQuoteMinor
                            )
                        },
                        enabled = thesisCustomerName.isNotBlank() && thesisQuoteMinor > 0L,
                        modifier = Modifier.weight(1f).testTag("stationery_save_binding_order_button")
                    ) {
                        Text(if (isSwahili) "Hifadhi Oda" else "Save Binding Order")
                    }
                    OutlinedButton(
                        onClick = {
                            val target = selectedPaperProduct ?: return@OutlinedButton
                            paperViewModel.recordConsumption(
                                businessId = businessId,
                                branchId = branchId,
                                productId = target.id,
                                consumptionType = PaperConsumptionType.CUSTOMER_PRINTING,
                                originalPages = parsedDocPages,
                                copyCount = parsedDocCopies,
                                printSides = if (duplexBooklet) PrintSides.DOUBLE else PrintSides.SINGLE,
                                pagesPerSheet = 2,
                                wastedSheets = 0L,
                                operatorConfirmedActualSheets = bookletSheetsNeeded,
                                revenueMinor = thesisQuoteMinor,
                                allocationStrategy = null,
                                specificLotId = "",
                                customerName = thesisCustomerName,
                                notes = "Booklet 4-up / Binding job ($bookletSheetsNeeded sh)",
                                actorUid = actorUid,
                                actorName = actorName
                            )
                        },
                        enabled = canOperatePaper && selectedPaperProduct != null && !paperState.isBusy,
                        modifier = Modifier.testTag("stationery_deduct_booklet_sheets_button")
                    ) {
                        Text(if (isSwahili) "Kata Karatasi" else "Deduct Sheets")
                    }
                }
            }
        }

        // NCR Serialized Numbering Generator Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, posColors.border)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (isSwahili) {
                        "Mfululizo wa Namba za Vitabu vya NCR (Duplicate / Triplicate)"
                    } else {
                        "NCR Serial Numbered Book Sequence Planner"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = ncrBookCountInput,
                        onValueChange = { ncrBookCountInput = it.filter(Char::isDigit).take(3) },
                        label = { Text(if (isSwahili) "Idadi ya Vitabu" else "Books") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("stationery_ncr_books_input")
                    )
                    OutlinedTextField(
                        value = ncrSetsPerBookInput,
                        onValueChange = { ncrSetsPerBookInput = it.filter(Char::isDigit).take(3) },
                        label = { Text(if (isSwahili) "Seti / Kitabu" else "Sets / Book") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("stationery_ncr_sets_input")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = ncrPrefix,
                        onValueChange = { ncrPrefix = it.take(10) },
                        label = { Text(if (isSwahili) "Kiambishi (Mf. INV-)" else "Prefix (e.g. INV-)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = ncrStartNumInput,
                        onValueChange = { ncrStartNumInput = it.filter(Char::isDigit).take(8) },
                        label = { Text(if (isSwahili) "Namba ya Kuanza" else "Start Serial #") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("stationery_ncr_start_input")
                    )
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = ncrPlyCount == 2,
                        onClick = { ncrPlyCount = 2 },
                        label = { Text(if (isSwahili) "2-Ply (Duplicate)" else "2-Ply Duplicate") }
                    )
                    FilterChip(
                        selected = ncrPlyCount == 3,
                        onClick = { ncrPlyCount = 3 },
                        label = { Text(if (isSwahili) "3-Ply (Triplicate)" else "3-Ply Triplicate") }
                    )
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val firstRange = ncrRanges.first()
                        val lastRange = ncrRanges.last()
                        Text(
                            text = if (isSwahili) {
                                "Mfululizo kamili: ${firstRange.formattedStart} → ${lastRange.formattedEnd} ($ncrTotalSheets karatasi za NCR)"
                            } else {
                                "Continuous Range: ${firstRange.formattedStart} → ${lastRange.formattedEnd} ($ncrTotalSheets NCR sheets)"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold
                        )
                        HorizontalDivider(color = posColors.border)
                        ncrRanges.take(6).forEach { range ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (isSwahili) "Kitabu #${range.bookIndex}" else "Book #${range.bookIndex}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    text = "${range.formattedStart} – ${range.formattedEnd}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        if (ncrRanges.size > 6) {
                            Text(
                                text = "+${ncrRanges.size - 6} more book(s)...",
                                style = MaterialTheme.typography.labelSmall,
                                color = posColors.mutedText
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = ncrCustomerName,
                        onValueChange = { ncrCustomerName = it },
                        label = { Text(if (isSwahili) "Jina la Mteja / Kampuni" else "Client / Company") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = ncrQuoteInput,
                        onValueChange = { ncrQuoteInput = it },
                        label = { Text(if (isSwahili) "Bei ($currency)" else "Quote ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                val ncrQuoteMinor = MoneyFormatter.parseInputToMinor(ncrQuoteInput, currency)
                Button(
                    onClick = {
                        val first = ncrRanges.first()
                        val last = ncrRanges.last()
                        onCreateServiceOrder(
                            "STN-NCR-SERIAL",
                            "NCR ${ncrPlyCount}-Ply Serial Books ($parsedNcrBooks books)",
                            "NCR & Business Forms",
                            ncrCustomerName,
                            "",
                            parsedNcrBooks.toLong(),
                            "Book",
                            "A4",
                            "${ncrPlyCount}-Ply Carbonless",
                            "Single-sided",
                            "Black & White",
                            parsedNcrSets.toLong(),
                            parsedNcrBooks.toLong(),
                            "Perforated & Numbered",
                            "Serials ${first.formattedStart} to ${last.formattedEnd}",
                            "${ncrRanges.size} books x $parsedNcrSets sets (${ncrPlyCount}-ply)",
                            ncrQuoteMinor
                        )
                    },
                    enabled = ncrCustomerName.isNotBlank() && ncrQuoteMinor > 0L,
                    modifier = Modifier.fillMaxWidth().testTag("stationery_save_ncr_order_button")
                ) {
                    Text(if (isSwahili) "Hifadhi Oda ya NCR Yenye Namba" else "Save Numbered NCR Order")
                }
            }
        }
        StationeryMachineMeterCard(
            businessId = businessId,
            branchId = branchId,
            actorUid = actorUid,
            actorName = actorName,
            currency = currency,
            isSwahili = isSwahili,
            isBusy = paperState.isBusy,
            canOperatePaper = canOperatePaper,
            paperViewModel = paperViewModel
        )
        Spacer(Modifier.height(12.dp))
    }
}

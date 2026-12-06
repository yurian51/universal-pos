package space.altavox.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.Business
import space.altavox.domain.model.PosPermission
import space.altavox.ui.PosUiState
import space.altavox.ui.BusinessSuiteUiState
import space.altavox.ui.components.BusinessLogoBadge
import space.altavox.ui.components.BusinessLogoUtils
import space.altavox.ui.components.PosStatusBadge
import space.altavox.ui.export.InvoiceTemplateCategory
import space.altavox.ui.export.NumberToWordsConverter
import space.altavox.ui.export.ReceiptAndExportHelper
import space.altavox.ui.export.INVOICE_ACCENT_PRESETS
import space.altavox.ui.export.UniversalInvoiceRenderPayload
import space.altavox.ui.export.UniversalInvoiceTemplateEngine
import space.altavox.ui.export.UniversalInvoiceTemplateStyle
import space.altavox.ui.screens.engines.QrMatrixCanvas
import space.altavox.ui.theme.LocalPosColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InvoiceTemplateSelectionScreen(
    state: PosUiState,
    suiteState: BusinessSuiteUiState = BusinessSuiteUiState(),
    onSaveBusiness: (Business) -> Unit,
    onBack: () -> Unit,
    isSw: Boolean = state.language == "sw"
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val posColors = LocalPosColors.current
    val baseBiz = state.activeBusiness ?: Business(name = "Universal POS")
    val canManageSettings = state.hasPermission(PosPermission.MANAGE_SETTINGS) || state.activeBusiness == null

    var selectedCategory by remember { mutableStateOf<InvoiceTemplateCategory?>(null) }
    var selectedStyle by remember(baseBiz.id, baseBiz.invoiceTemplateStyle) {
        mutableStateOf(UniversalInvoiceTemplateStyle.fromCode(baseBiz.invoiceTemplateStyle))
    }
    var accentHex by remember(baseBiz.id, baseBiz.invoiceAccentColorHex) {
        mutableStateOf(baseBiz.invoiceAccentColorHex.ifBlank { selectedStyle.defaultAccentHex })
    }
    var showLogo by remember(baseBiz.id, baseBiz.showLogoOnReceipt) {
        mutableStateOf(baseBiz.showLogoOnReceipt)
    }
    var showQr by remember(baseBiz.id, baseBiz.showQrOnReceipt) {
        mutableStateOf(baseBiz.showQrOnReceipt)
    }
    var qrSize by remember(baseBiz.id, baseBiz.receiptQrSize) {
        mutableStateOf(baseBiz.receiptQrSize.ifBlank { "COMPACT" })
    }
    var printerWidthMm by remember(baseBiz.id, baseBiz.printerWidthMm) {
        mutableStateOf(if (baseBiz.printerWidthMm == 58L) 58L else 80L)
    }
    var showTaxTable by remember(baseBiz.id, baseBiz.invoiceShowTaxTable) {
        mutableStateOf(baseBiz.invoiceShowTaxTable)
    }
    var showAmountInWords by remember(baseBiz.id, baseBiz.invoiceShowAmountInWords) {
        mutableStateOf(baseBiz.invoiceShowAmountInWords)
    }
    var showPartyBalance by remember(baseBiz.id, baseBiz.invoiceShowPartyBalance) {
        mutableStateOf(baseBiz.invoiceShowPartyBalance)
    }
    var bankDetails by remember(baseBiz.id, baseBiz.invoiceBankDetails) {
        mutableStateOf(baseBiz.invoiceBankDetails)
    }
    var termsText by remember(baseBiz.id, baseBiz.invoiceTermsAndConditions) {
        mutableStateOf(baseBiz.invoiceTermsAndConditions)
    }
    var signatureLabel by remember(baseBiz.id, baseBiz.invoiceSignatureLabel) {
        mutableStateOf(baseBiz.invoiceSignatureLabel.ifBlank { "Authorized Signatory" })
    }
    var headerNote by remember(baseBiz.id, baseBiz.receiptHeaderNote) {
        mutableStateOf(baseBiz.receiptHeaderNote)
    }
    var footerNote by remember(baseBiz.id, baseBiz.receiptFooter) {
        mutableStateOf(baseBiz.receiptFooter)
    }
    var printOptions by remember(baseBiz.id, baseBiz.invoicePrintSettingsJson) {
        mutableStateOf(parseInvoicePrintOptions(baseBiz.invoicePrintSettingsJson))
    }
    var actionFeedback by remember { mutableStateOf<String?>(null) }

    val draftBusiness = remember(
        baseBiz, selectedStyle, accentHex, showLogo, showQr, qrSize, printerWidthMm,
        showTaxTable, showAmountInWords, showPartyBalance, bankDetails, termsText, signatureLabel, headerNote, footerNote, printOptions
    ) {
        val cleanHex = accentHex.trim().let {
            if (Regex("^#[0-9A-Fa-f]{6}$").matches(it)) it else selectedStyle.defaultAccentHex
        }
        baseBiz.copy(
            invoiceTemplateStyle = selectedStyle.code,
            invoiceAccentColorHex = cleanHex,
            showLogoOnReceipt = showLogo,
            showQrOnReceipt = showQr,
            receiptQrSize = qrSize,
            printerWidthMm = printerWidthMm,
            invoiceShowTaxTable = showTaxTable,
            invoiceShowAmountInWords = showAmountInWords,
            invoiceShowPartyBalance = showPartyBalance,
            invoiceBankDetails = bankDetails.trim(),
            invoiceTermsAndConditions = termsText.trim(),
            invoiceSignatureLabel = signatureLabel.trim().ifBlank { "Authorized Signatory" },
            receiptHeaderNote = headerNote.trim().take(180),
            receiptFooter = footerNote.trim(),
            invoicePrintSettingsJson = JSONObject().apply { printOptions.forEach { (key, value) -> put(key, value) } }.toString()
        )
    }

    val realSale = state.sales.firstOrNull()
    val isSampleWireframe = realSale == null
    val previewPayload = remember(draftBusiness, realSale, state.customers) {
        if (realSale != null) {
            val party = state.customers.firstOrNull { it.id == realSale.customerId }
            UniversalInvoiceTemplateEngine.fromSale(draftBusiness, realSale, party)
        } else {
            UniversalInvoiceRenderPayload(
                docTitle = "TAX INVOICE",
                docNumber = "PREVIEW-LAYOUT",
                status = "SAMPLE",
                dateText = MoneyFormatter.formatEpochMillis(System.currentTimeMillis(), draftBusiness.timezone, draftBusiness.dateFormat),
                validUntilText = "",
                deliveryAddress = "",
                vehicleNumber = "",
                cashierOrActor = state.userProfile?.displayName ?: "Cashier",
                customerName = "Sample Layout Customer",
                customerPhone = "",
                customerOutstandingMinor = 0L,
                paymentSummary = "CASH",
                subtotalMinor = 0L,
                discountMinor = 0L,
                taxMinor = 0L,
                totalMinor = 0L,
                paidMinor = 0L,
                balanceMinor = 0L,
                items = listOf(
                    mapOf("name" to "Item Line Preview (A)", "sku" to "SKU-01", "qty" to 1L, "unitPriceMinor" to 0L, "netLineMinor" to 0L, "taxRateBps" to draftBusiness.taxRateBps),
                    mapOf("name" to "Item Line Preview (B)", "sku" to "SKU-02", "qty" to 1L, "unitPriceMinor" to 0L, "netLineMinor" to 0L, "taxRateBps" to draftBusiness.taxRateBps)
                ),
                notes = if (isSw) "Hakiki ya muundo wa ankara pekee (hakuna mauzo bado)" else "Layout preview wireframe only — actual invoice amounts populate from your sales.",
                qrPayload = "UPOS|PREVIEW|${draftBusiness.id.take(8)}|${selectedStyle.code}",
                upiCode = "UPOS-PREVIEW",
                idempotencyRef = "LAYOUT-PREVIEW"
            )
        }
    }

    val samplePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            UniversalInvoiceTemplateEngine.writeStyledInvoicePdfToUri(
                context = context,
                uri = uri,
                business = draftBusiness,
                branch = state.activeBranch,
                payload = previewPayload,
                bankAccounts = suiteState.bankAccounts,
                overrideStyle = selectedStyle
            ).onSuccess {
                actionFeedback = if (isSw) "PDF ya mfano imehifadhiwa" else "Sample PDF saved (${selectedStyle.displayName})"
            }.onFailure { err ->
                actionFeedback = err.message ?: "Failed to write sample PDF"
            }
        }
    }

    val accentColor = remember(accentHex, selectedStyle) {
        parseComposeColor(accentHex, parseComposeColor(selectedStyle.defaultAccentHex, posColors.accentBlue))
    }

    val filteredStyles = remember(selectedCategory) {
        if (selectedCategory == null) UniversalInvoiceTemplateStyle.entries
        else UniversalInvoiceTemplateStyle.entries.filter { it.category == selectedCategory }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Top Header & Action Bar (Responsive so compact phones never clip buttons)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.widthIn(min = 240.dp, max = 560.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("invoice_templates_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Column {
                    Text(
                        text = if (isSw) "Studio ya Muundo wa Ankara" else "Invoice Template Studio",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isSw) {
                            "Chagua kati ya miundo 18 ya Kitaalamu, Kodi, Bora Zaidi na Rahisi"
                        } else {
                            "Choose from 18 professional, tax, premium and compact invoice layouts"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TextButton(
                    onClick = {
                        selectedCategory = null
                        selectedStyle = UniversalInvoiceTemplateStyle.fromCode(baseBiz.invoiceTemplateStyle)
                        accentHex = baseBiz.invoiceAccentColorHex.ifBlank { selectedStyle.defaultAccentHex }
                        showLogo = baseBiz.showLogoOnReceipt
                        showQr = baseBiz.showQrOnReceipt
                        qrSize = baseBiz.receiptQrSize.ifBlank { "COMPACT" }
                        printerWidthMm = if (baseBiz.printerWidthMm == 58L) 58L else 80L
                        showTaxTable = baseBiz.invoiceShowTaxTable
                        showAmountInWords = baseBiz.invoiceShowAmountInWords
                        showPartyBalance = baseBiz.invoiceShowPartyBalance
                        bankDetails = baseBiz.invoiceBankDetails
                        termsText = baseBiz.invoiceTermsAndConditions
                        signatureLabel = baseBiz.invoiceSignatureLabel.ifBlank { "Authorized Signatory" }
                        headerNote = baseBiz.receiptHeaderNote
                        footerNote = baseBiz.receiptFooter
                        printOptions = defaultInvoicePrintOptions
                        actionFeedback = if (isSw) "Imerejeshwa kwenye mipangilio iliyohifadhiwa" else "Reset to saved configuration"
                    },
                    modifier = Modifier.testTag("invoice_templates_reset_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isSw) "Rejesha" else "Reset")
                }
                OutlinedButton(
                    onClick = {
                        val safeCode = selectedStyle.code.lowercase()
                        samplePdfLauncher.launch("invoice_template_${safeCode}.pdf")
                    },
                    modifier = Modifier.testTag("invoice_templates_export_pdf_button")
                ) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("PDF")
                }
                OutlinedButton(
                    onClick = {
                        val html = UniversalInvoiceTemplateEngine.buildStyledHtml(
                            business = draftBusiness,
                            branch = state.activeBranch,
                            payload = previewPayload,
                            overrideStyle = selectedStyle,
                            bankAccounts = suiteState.bankAccounts
                        )
                        ReceiptAndExportHelper.printHtmlDocument(
                            context = context,
                            jobName = "${draftBusiness.name} - ${selectedStyle.displayName}",
                            html = html,
                            isA4 = selectedStyle != UniversalInvoiceTemplateStyle.THERMAL_80MM && selectedStyle != UniversalInvoiceTemplateStyle.THERMAL_58MM
                        )
                    },
                    modifier = Modifier.testTag("invoice_templates_print_button")
                ) {
                    Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isSw) "Chapisha" else "Print")
                }
                Button(
                    enabled = canManageSettings,
                    onClick = {
                        onSaveBusiness(draftBusiness)
                        actionFeedback = if (isSw) {
                            "Muundo '${selectedStyle.swahiliName}' umehifadhiwa"
                        } else {
                            "Saved '${selectedStyle.displayName}' layout"
                        }
                    },
                    modifier = Modifier.testTag("invoice_templates_save_button")
                ) {
                    Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isSw) "Hifadhi" else "Save")
                }
            }
        }

        actionFeedback?.let { msg ->
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = posColors.accentBlueContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = posColors.accentBlue,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        // Adaptive Body: Side-by-Side (Wide) with pinned gallery, or unified Scrollable (Phone)
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val isWide = maxWidth >= 820.dp
            if (isWide) {
                Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Category Filter Chips (All / Professional / Minimal / Classic)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedCategory == null,
                            onClick = { selectedCategory = null },
                            label = {
                                Text(
                                    if (isSw) "Zote (${UniversalInvoiceTemplateStyle.entries.size})"
                                    else "All (${UniversalInvoiceTemplateStyle.entries.size})"
                                )
                            },
                            modifier = Modifier.testTag("tpl_cat_ALL")
                        )
                        InvoiceTemplateCategory.entries.forEach { cat ->
                            val count = UniversalInvoiceTemplateStyle.entries.count { it.category == cat }
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text("${if (isSw) cat.swLabel else cat.label} ($count)") },
                                modifier = Modifier.testTag("tpl_cat_${cat.name}")
                            )
                        }
                    }

                    // Gallery Strip of Visual Wireframe Template Cards
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        filteredStyles.forEach { style ->
                            TemplateWireframeCard(
                                style = style,
                                selected = selectedStyle == style,
                                accentColor = accentColor,
                                isSw = isSw,
                                onClick = {
                                    val usingStyleDefault = accentHex.isBlank() ||
                                        accentHex.equals(selectedStyle.defaultAccentHex, ignoreCase = true)
                                    selectedStyle = style
                                    if (usingStyleDefault) {
                                        accentHex = style.defaultAccentHex
                                    }
                                }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(0.45f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TemplateCustomizationPanel(
                                selectedStyle = selectedStyle,
                                accentHex = accentHex,
                                onAccentHexChange = { accentHex = it },
                                showLogo = showLogo,
                                onShowLogoChange = { showLogo = it },
                                showQr = showQr,
                                onShowQrChange = { showQr = it },
                                qrSize = qrSize,
                                onQrSizeChange = { qrSize = it },
                                printerWidthMm = printerWidthMm,
                                onPrinterWidthChange = { printerWidthMm = it },
                                showTaxTable = showTaxTable,
                                onShowTaxTableChange = { showTaxTable = it },
                                showAmountInWords = showAmountInWords,
                                onShowAmountInWordsChange = { showAmountInWords = it },
                                showPartyBalance = showPartyBalance,
                                onShowPartyBalanceChange = { showPartyBalance = it },
                                bankDetails = bankDetails,
                                onBankDetailsChange = { bankDetails = it },
                                termsText = termsText,
                                onTermsChange = { termsText = it },
                                signatureLabel = signatureLabel,
                                onSignatureLabelChange = { signatureLabel = it },
                                headerNote = headerNote,
                                onHeaderNoteChange = { headerNote = it },
                                footerNote = footerNote,
                                onFooterNoteChange = { footerNote = it },
                                printOptions = printOptions,
                                onPrintOptionsChange = { printOptions = it },
                                isSw = isSw
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(0.55f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            LiveInvoicePaperPreview(
                                business = draftBusiness,
                                style = selectedStyle,
                                accentColor = accentColor,
                                payload = previewPayload,
                                bankDetails = bankDetails.ifBlank {
                                    suiteState.bankAccounts.firstOrNull { it.isDefault }?.let { b ->
                                        "${b.bankName} • ${b.accountName} • A/C: ${b.accountNumber}"
                                    }.orEmpty()
                                },
                                isSampleWireframe = isSampleWireframe,
                                isSw = isSw
                            )
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedCategory == null,
                            onClick = { selectedCategory = null },
                            label = {
                                Text(
                                    if (isSw) "Zote (${UniversalInvoiceTemplateStyle.entries.size})"
                                    else "All (${UniversalInvoiceTemplateStyle.entries.size})"
                                )
                            },
                            modifier = Modifier.testTag("tpl_cat_ALL")
                        )
                        InvoiceTemplateCategory.entries.forEach { cat ->
                            val count = UniversalInvoiceTemplateStyle.entries.count { it.category == cat }
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text("${if (isSw) cat.swLabel else cat.label} ($count)") },
                                modifier = Modifier.testTag("tpl_cat_${cat.name}")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        filteredStyles.forEach { style ->
                            TemplateWireframeCard(
                                style = style,
                                selected = selectedStyle == style,
                                accentColor = accentColor,
                                isSw = isSw,
                                onClick = {
                                    val usingStyleDefault = accentHex.isBlank() ||
                                        accentHex.equals(selectedStyle.defaultAccentHex, ignoreCase = true)
                                    selectedStyle = style
                                    if (usingStyleDefault) {
                                        accentHex = style.defaultAccentHex
                                    }
                                }
                            )
                        }
                    }

                    LiveInvoicePaperPreview(
                        business = draftBusiness,
                        style = selectedStyle,
                        accentColor = accentColor,
                        payload = previewPayload,
                        bankDetails = bankDetails.ifBlank {
                            suiteState.bankAccounts.firstOrNull { it.isDefault }?.let { b ->
                                "${b.bankName} • ${b.accountName} • A/C: ${b.accountNumber}"
                            }.orEmpty()
                        },
                        isSampleWireframe = isSampleWireframe,
                        isSw = isSw
                    )
                    TemplateCustomizationPanel(
                        selectedStyle = selectedStyle,
                        accentHex = accentHex,
                        onAccentHexChange = { accentHex = it },
                        showLogo = showLogo,
                        onShowLogoChange = { showLogo = it },
                        showQr = showQr,
                        onShowQrChange = { showQr = it },
                        qrSize = qrSize,
                        onQrSizeChange = { qrSize = it },
                        printerWidthMm = printerWidthMm,
                        onPrinterWidthChange = { printerWidthMm = it },
                        showTaxTable = showTaxTable,
                        onShowTaxTableChange = { showTaxTable = it },
                        showAmountInWords = showAmountInWords,
                        onShowAmountInWordsChange = { showAmountInWords = it },
                        showPartyBalance = showPartyBalance,
                        onShowPartyBalanceChange = { showPartyBalance = it },
                        bankDetails = bankDetails,
                        onBankDetailsChange = { bankDetails = it },
                        termsText = termsText,
                        onTermsChange = { termsText = it },
                        signatureLabel = signatureLabel,
                        onSignatureLabelChange = { signatureLabel = it },
                        headerNote = headerNote,
                        onHeaderNoteChange = { headerNote = it },
                        footerNote = footerNote,
                        onFooterNoteChange = { footerNote = it },
                        printOptions = printOptions,
                        onPrintOptionsChange = { printOptions = it },
                        isSw = isSw
                    )
                }
            }
        }
    }
}

@Composable
internal fun TemplateWireframeCard(
    style: UniversalInvoiceTemplateStyle,
    selected: Boolean,
    accentColor: Color,
    isSw: Boolean,
    onClick: () -> Unit
) {
    val posColors = LocalPosColors.current
    val effectiveAccent = if (selected) accentColor else parseComposeColor(style.defaultAccentHex, accentColor)
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) effectiveAccent.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) effectiveAccent else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
        ),
        modifier = Modifier
            .width(146.dp)
            .testTag("tpl_card_${style.code}")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Miniature visual wireframe for all registered invoice layouts
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color.White,
                border = when (style) {
                    UniversalInvoiceTemplateStyle.TALLY_DOUBLE_BORDER -> BorderStroke(2.dp, effectiveAccent)
                    UniversalInvoiceTemplateStyle.CLASSIC_GST -> BorderStroke(1.2.dp, Color(0xFF334155))
                    else -> BorderStroke(0.8.dp, Color(0xFFCBD5E1))
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp)
            ) {
                when (style) {
                    UniversalInvoiceTemplateStyle.MODERN_ACCENT -> {
                        Column(Modifier.fillMaxSize()) {
                            Box(Modifier.fillMaxWidth().height(20.dp).background(effectiveAccent)) {
                                Box(Modifier.padding(4.dp).size(10.dp).background(Color.White.copy(alpha = 0.85f), RoundedCornerShape(2.dp)))
                            }
                            WireframeLines(accent = effectiveAccent, zebra = true)
                        }
                    }
                    UniversalInvoiceTemplateStyle.EXECUTIVE_SIDEBAR -> {
                        Row(Modifier.fillMaxSize()) {
                            Box(Modifier.width(9.dp).fillMaxHeight().background(effectiveAccent))
                            Column(Modifier.weight(1f).padding(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Box(Modifier.fillMaxWidth(0.7f).height(6.dp).background(effectiveAccent, RoundedCornerShape(2.dp)))
                                WireframeLines(accent = effectiveAccent, zebra = false)
                            }
                        }
                    }
                    UniversalInvoiceTemplateStyle.LANDSCAPE_PRO -> {
                        Column(Modifier.fillMaxSize()) {
                            Box(Modifier.fillMaxWidth().height(5.dp).background(effectiveAccent))
                            Row(Modifier.padding(5.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Box(Modifier.weight(1f).height(14.dp).background(Color(0xFFF1F5F9), RoundedCornerShape(2.dp)))
                                Box(Modifier.weight(1f).height(14.dp).background(Color(0xFFF1F5F9), RoundedCornerShape(2.dp)))
                            }
                            WireframeLines(accent = effectiveAccent, zebra = false)
                        }
                    }
                    UniversalInvoiceTemplateStyle.MINIMAL_ELEGANT -> {
                        Column(Modifier.fillMaxSize().padding(6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Box(Modifier.fillMaxWidth().height(2.dp).background(effectiveAccent))
                            Spacer(Modifier.height(2.dp))
                            Box(Modifier.fillMaxWidth(0.5f).height(5.dp).background(Color(0xFF334155), RoundedCornerShape(2.dp)))
                            WireframeLines(accent = Color(0xFF94A3B8), zebra = false)
                        }
                    }
                    UniversalInvoiceTemplateStyle.COMPACT_HALF_PAGE -> {
                        Column(Modifier.fillMaxSize().padding(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(Modifier.fillMaxWidth().height(12.dp).background(effectiveAccent.copy(alpha = 0.2f), RoundedCornerShape(3.dp)))
                            WireframeLines(accent = effectiveAccent, zebra = false)
                            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFCBD5E1)))
                        }
                    }
                    UniversalInvoiceTemplateStyle.THERMAL_80MM, UniversalInvoiceTemplateStyle.THERMAL_58MM -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Surface(
                                shape = RoundedCornerShape(3.dp),
                                color = Color(0xFFF8FAFC),
                                border = BorderStroke(0.8.dp, Color(0xFF94A3B8)),
                                modifier = Modifier.width(56.dp).fillMaxHeight().padding(vertical = 4.dp)
                            ) {
                                Column(
                                    Modifier.padding(4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Box(Modifier.size(8.dp).background(Color(0xFF0F172A), CircleShape))
                                    Box(Modifier.fillMaxWidth().height(3.dp).background(Color(0xFF334155)))
                                    Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFCBD5E1)))
                                    Box(Modifier.fillMaxWidth().height(3.dp).background(Color(0xFF94A3B8)))
                                    Box(Modifier.fillMaxWidth().height(3.dp).background(Color(0xFF94A3B8)))
                                    Box(Modifier.size(14.dp).background(Color(0xFF0F172A), RoundedCornerShape(2.dp)))
                                }
                            }
                        }
                    }
                    UniversalInvoiceTemplateStyle.CLASSIC_GST -> {
                        Column(Modifier.fillMaxSize().padding(4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Box(Modifier.fillMaxWidth().height(12.dp).background(Color(0xFFE2E8F0)))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                Box(Modifier.weight(1f).height(14.dp).background(Color(0xFFF8FAFC)))
                                Box(Modifier.weight(1f).height(14.dp).background(Color(0xFFF8FAFC)))
                            }
                            WireframeLines(accent = Color(0xFF334155), zebra = false)
                        }
                    }
                    UniversalInvoiceTemplateStyle.TALLY_DOUBLE_BORDER -> {
                        Surface(
                            color = Color.Transparent,
                            border = BorderStroke(0.8.dp, effectiveAccent.copy(alpha = 0.65f)),
                            modifier = Modifier.fillMaxSize().padding(3.dp)
                        ) {
                            Column(Modifier.padding(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Box(Modifier.fillMaxWidth().height(8.dp).background(effectiveAccent.copy(alpha = 0.2f)))
                                WireframeLines(accent = effectiveAccent, zebra = false)
                            }
                        }
                    }
                    else -> {
                        Column(Modifier.fillMaxSize().padding(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(
                                Modifier.fillMaxWidth().height(
                                    if (style == UniversalInvoiceTemplateStyle.PREMIUM_GRADIENT ||
                                        style == UniversalInvoiceTemplateStyle.EXECUTIVE_DARK ||
                                        style == UniversalInvoiceTemplateStyle.PREMIUM_ACK) 20.dp else 7.dp
                                ).background(effectiveAccent, RoundedCornerShape(3.dp))
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Box(Modifier.weight(1f).height(12.dp).background(effectiveAccent.copy(alpha = 0.08f), RoundedCornerShape(2.dp)))
                                Box(Modifier.weight(1f).height(12.dp).background(Color(0xFFF1F5F9), RoundedCornerShape(2.dp)))
                            }
                            WireframeLines(accent = effectiveAccent, zebra = style == UniversalInvoiceTemplateStyle.TEAL_WAVE)
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (style.category == InvoiceTemplateCategory.PREMIUM) "♛ PREMIUM" else style.category.label.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 9.sp,
                        color = effectiveAccent,
                        fontWeight = FontWeight.Bold
                    )
                    if (selected) {
                        Icon(Icons.Filled.Check, contentDescription = "Selected", tint = effectiveAccent, modifier = Modifier.size(14.dp))
                    } else {
                        Text(style.paperLabel, style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = posColors.mutedText)
                    }
                }
                Text(
                    text = if (isSw) style.swahiliName else style.displayName,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun WireframeLines(accent: Color, zebra: Boolean) {
    Column(Modifier.padding(5.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Box(Modifier.fillMaxWidth().height(5.dp).background(accent.copy(alpha = 0.16f), RoundedCornerShape(1.dp)))
        Box(Modifier.fillMaxWidth().height(4.dp).background(if (zebra) Color(0xFFF1F5F9) else Color(0xFFE2E8F0)))
        Box(Modifier.fillMaxWidth().height(4.dp).background(Color(0xFFE2E8F0)))
        Box(Modifier.fillMaxWidth(0.6f).align(Alignment.End).height(6.dp).background(accent.copy(alpha = 0.7f), RoundedCornerShape(1.dp)))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TemplateCustomizationPanel(
    selectedStyle: UniversalInvoiceTemplateStyle,
    accentHex: String,
    onAccentHexChange: (String) -> Unit,
    showLogo: Boolean,
    onShowLogoChange: (Boolean) -> Unit,
    showQr: Boolean,
    onShowQrChange: (Boolean) -> Unit,
    qrSize: String,
    onQrSizeChange: (String) -> Unit,
    printerWidthMm: Long,
    onPrinterWidthChange: (Long) -> Unit,
    showTaxTable: Boolean,
    onShowTaxTableChange: (Boolean) -> Unit,
    showAmountInWords: Boolean,
    onShowAmountInWordsChange: (Boolean) -> Unit,
    showPartyBalance: Boolean,
    onShowPartyBalanceChange: (Boolean) -> Unit,
    bankDetails: String,
    onBankDetailsChange: (String) -> Unit,
    termsText: String,
    onTermsChange: (String) -> Unit,
    signatureLabel: String,
    onSignatureLabelChange: (String) -> Unit,
    headerNote: String,
    onHeaderNoteChange: (String) -> Unit,
    footerNote: String,
    onFooterNoteChange: (String) -> Unit,
    printOptions: Map<String, Boolean>,
    onPrintOptionsChange: (Map<String, Boolean>) -> Unit,
    isSw: Boolean
) {
    val posColors = LocalPosColors.current
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, posColors.border)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = if (isSw) "Rangi na Ukubwa wa Karatasi" else "Theme Color & Paper Setup",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = selectedStyle.description,
                style = MaterialTheme.typography.bodySmall,
                color = posColors.mutedText
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                INVOICE_ACCENT_PRESETS.forEach { preset ->
                    val dotColor = parseComposeColor(preset.hex, posColors.accentBlue)
                    FilterChip(
                        selected = accentHex.equals(preset.hex, ignoreCase = true),
                        onClick = { onAccentHexChange(preset.hex) },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                        },
                        label = { Text(preset.label, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("tpl_accent_${preset.hex.removePrefix("#")}")
                    )
                }
            }
            OutlinedTextField(
                value = accentHex,
                onValueChange = { if (it.length <= 7) onAccentHexChange(it) },
                label = { Text("Accent Color Hex (#RRGGBB)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("tpl_accent_hex_input")
            )

            HorizontalDivider()
            Text(
                text = if (isSw) "Nembo, QR & Vipengele vya Ankara" else "Branding, Compact QR & Invoice Elements",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(if (isSw) "Onyesha nembo ndogo kwenye risiti/ankara" else "Show compact business logo", style = MaterialTheme.typography.bodySmall)
                Switch(checked = showLogo, onCheckedChange = onShowLogoChange, modifier = Modifier.testTag("tpl_toggle_logo"))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(if (isSw) "Onyesha QR ya uhakiki (ndogo safi)" else "Include compact verification QR", style = MaterialTheme.typography.bodySmall)
                Switch(checked = showQr, onCheckedChange = onShowQrChange, modifier = Modifier.testTag("tpl_toggle_qr"))
            }
            if (showQr) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (isSw) "Ukubwa wa QR:" else "QR Size:", style = MaterialTheme.typography.labelMedium)
                    listOf("SMALL" to "Small", "COMPACT" to "Compact", "STANDARD" to "Standard").forEach { (code, label) ->
                        FilterChip(
                            selected = qrSize.equals(code, ignoreCase = true),
                            onClick = { onQrSizeChange(code) },
                            label = { Text(label) },
                            modifier = Modifier.testTag("tpl_qr_size_$code")
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (isSw) "Upana wa Thermal:" else "Thermal Width:", style = MaterialTheme.typography.labelMedium)
                FilterChip(
                    selected = printerWidthMm == 58L,
                    onClick = { onPrinterWidthChange(58L) },
                    label = { Text("58mm") },
                    modifier = Modifier.testTag("tpl_width_58")
                )
                FilterChip(
                    selected = printerWidthMm == 80L,
                    onClick = { onPrinterWidthChange(80L) },
                    label = { Text("80mm") },
                    modifier = Modifier.testTag("tpl_width_80")
                )
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(if (isSw) "Onyesha jedwali la VAT/Kodi" else "Show VAT / Tax slab table", style = MaterialTheme.typography.bodySmall)
                Switch(checked = showTaxTable, onCheckedChange = onShowTaxTableChange, modifier = Modifier.testTag("tpl_toggle_tax"))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(if (isSw) "Andika kiasi kwa maneno" else "Show amount in words", style = MaterialTheme.typography.bodySmall)
                Switch(checked = showAmountInWords, onCheckedChange = onShowAmountInWordsChange, modifier = Modifier.testTag("tpl_toggle_words"))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(if (isSw) "Onyesha deni la mteja" else "Show customer due balance", style = MaterialTheme.typography.bodySmall)
                Switch(checked = showPartyBalance, onCheckedChange = onShowPartyBalanceChange, modifier = Modifier.testTag("tpl_toggle_party_bal"))
            }

            HorizontalDivider()
            OutlinedTextField(
                value = headerNote,
                onValueChange = onHeaderNoteChange,
                label = { Text("Receipt / Invoice Header Tagline") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = bankDetails,
                onValueChange = { onBankDetailsChange(it) },
                label = { Text("Bank / Payment Account Details") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = termsText,
                onValueChange = { onTermsChange(it) },
                label = { Text("Terms & Conditions") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = signatureLabel,
                onValueChange = { onSignatureLabelChange(it) },
                label = { Text("Signatory Label") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = footerNote,
                onValueChange = { onFooterNoteChange(it) },
                label = { Text("Receipt Footer Note") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            HorizontalDivider()
            Text(if (isSw) "Mipangilio ya Uchapishaji" else "Advanced Print Options", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            val optionLabels = if (isSw) mapOf("showAddress" to "Anwani", "showEmail" to "Barua pepe", "showPhone" to "Simu", "showTaxId" to "TIN / VRN", "showSerial" to "Namba za bidhaa", "showItemTax" to "Kodi kwa bidhaa", "showItemDiscount" to "Punguzo kwa bidhaa", "showReceived" to "Kiasi kilichopokelewa", "showBalance" to "Salio", "showPaymentMode" to "Njia ya malipo", "repeatHeader" to "Rudia kichwa cha jedwali", "pageNumbers" to "Namba za kurasa", "acknowledgement" to "Hati ya uthibitisho") else mapOf("showAddress" to "Business address", "showEmail" to "Email address", "showPhone" to "Phone number", "showTaxId" to "TIN / VRN", "showSerial" to "Item serial numbers", "showItemTax" to "Per-item tax column", "showItemDiscount" to "Per-item discount column", "showReceived" to "Received amount", "showBalance" to "Balance due", "showPaymentMode" to "Payment mode", "repeatHeader" to "Repeat table header", "pageNumbers" to "Page numbers", "acknowledgement" to "Acknowledgement slip")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                optionLabels.forEach { (key, label) ->
                    FilterChip(selected = printOptions[key] ?: true, onClick = { onPrintOptionsChange(printOptions + (key to !(printOptions[key] ?: true))) }, label = { Text(label, style = MaterialTheme.typography.labelSmall) }, modifier = Modifier.testTag("print_option_$key"))
                }
            }
        }
    }
}

@Composable
private fun LiveInvoicePaperPreview(
    business: Business,
    style: UniversalInvoiceTemplateStyle,
    accentColor: Color,
    payload: UniversalInvoiceRenderPayload,
    bankDetails: String,
    isSampleWireframe: Boolean,
    isSw: Boolean
) {
    val currency = business.currency.ifBlank { "TZS" }
    val printOptions = parseInvoicePrintOptions(business.invoicePrintSettingsJson)
    val posColors = LocalPosColors.current
    val isThermal = style == UniversalInvoiceTemplateStyle.THERMAL_80MM || style == UniversalInvoiceTemplateStyle.THERMAL_58MM
    val qrSizeDp = BusinessLogoUtils.resolveReceiptQrSizeDp(business.receiptQrSize)
        .let { if (isThermal) (it * 0.85f).coerceAtLeast(48.dp) else it }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isSw) "Hakiki ya Moja kwa Moja" else "Live Document Preview",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            PosStatusBadge(
                label = if (isSampleWireframe) "SAMPLE LAYOUT PREVIEW" else "LIVE SALE PREVIEW",
                foreground = if (isSampleWireframe) posColors.warning else posColors.success,
                container = if (isSampleWireframe) posColors.warningContainer else posColors.successContainer
            )
        }

        // Paper Container respecting template framing & paper width
        val paperWidthCap = when {
            style == UniversalInvoiceTemplateStyle.THERMAL_58MM -> 220.dp
            isThermal && business.printerWidthMm == 58L -> 250.dp
            isThermal -> 320.dp
            style == UniversalInvoiceTemplateStyle.COMPACT_HALF_PAGE -> 440.dp
            style == UniversalInvoiceTemplateStyle.LANDSCAPE_PRO -> 760.dp
            style == UniversalInvoiceTemplateStyle.LANDSCAPE_A5 -> 640.dp
            else -> 600.dp
        }
        val paperBorder = when (style) {
            UniversalInvoiceTemplateStyle.TALLY_DOUBLE_BORDER -> BorderStroke(3.dp, accentColor)
            UniversalInvoiceTemplateStyle.CLASSIC_GST -> BorderStroke(1.5.dp, Color(0xFF334155))
            else -> BorderStroke(1.dp, Color(0xFFCBD5E1))
        }

        Surface(
            shape = RoundedCornerShape(if (isThermal) 4.dp else 8.dp),
            color = Color.White,
            contentColor = Color(0xFF0F172A),
            border = paperBorder,
            tonalElevation = 0.dp,
            shadowElevation = 2.dp,
            modifier = Modifier
                .widthIn(max = paperWidthCap)
                .fillMaxWidth()
                .testTag("live_invoice_paper_preview")
        ) {
            val contentModifier = when (style) {
                UniversalInvoiceTemplateStyle.TALLY_DOUBLE_BORDER -> Modifier
                    .padding(4.dp)
                    .background(Color.White)
                else -> Modifier
            }

            Row(modifier = contentModifier.fillMaxWidth()) {
                if (style == UniversalInvoiceTemplateStyle.EXECUTIVE_SIDEBAR) {
                    Box(
                        modifier = Modifier
                            .width(10.dp)
                            .height(420.dp)
                            .background(accentColor)
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(if (isThermal) 12.dp else 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isThermal) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            if (business.showLogoOnReceipt) {
                                BusinessLogoBadge(
                                    logoBase64 = business.logoBase64,
                                    businessName = business.name.ifBlank { "Universal POS" },
                                    logoUrl = business.logoUrl,
                                    sizeDp = 32.dp,
                                    cornerRadius = 6.dp
                                )
                            }
                            val typeCategoryLabel = UniversalInvoiceTemplateEngine.buildBusinessTypeCategoryLabel(business)
                            Text(
                                text = business.name.ifBlank { "Universal POS" }.uppercase(),
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = Color(0xFF0F172A)
                            )
                            if (typeCategoryLabel.isNotBlank()) {
                                Text(
                                    text = typeCategoryLabel,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 9.5.sp,
                                    color = Color(0xFF475569)
                                )
                            }
                            if (business.receiptHeaderNote.isNotBlank()) {
                                Text(business.receiptHeaderNote, fontSize = 10.sp, color = Color(0xFF475569), fontFamily = FontFamily.Monospace)
                            }
                            Text("${if (style == UniversalInvoiceTemplateStyle.THERMAL_58MM) 58 else business.printerWidthMm}mm THERMAL • #${payload.docNumber}", fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = Color(0xFF475569))
                        }
                        HorizontalDivider(color = Color(0xFFCBD5E1))
                    } else {
                        // Styled Header by template family
                        when (style) {
                            UniversalInvoiceTemplateStyle.MODERN_ACCENT,
                            UniversalInvoiceTemplateStyle.PREMIUM_GRADIENT,
                            UniversalInvoiceTemplateStyle.PREMIUM_ACK,
                            UniversalInvoiceTemplateStyle.EXECUTIVE_DARK -> {
                                Surface(
                                    color = accentColor,
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    PreviewHeaderRow(business, payload, onDark = true, accentColor = Color.White)
                                }
                            }
                            UniversalInvoiceTemplateStyle.MINIMAL_ELEGANT -> {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box(Modifier.fillMaxWidth().height(3.dp).background(accentColor))
                                    PreviewHeaderRow(business, payload, onDark = false, accentColor = accentColor)
                                    HorizontalDivider(color = Color(0xFFE2E8F0))
                                }
                            }
                            UniversalInvoiceTemplateStyle.LANDSCAPE_PRO -> {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box(Modifier.fillMaxWidth().height(5.dp).background(accentColor))
                                    PreviewHeaderRow(business, payload, onDark = false, accentColor = accentColor)
                                }
                            }
                            UniversalInvoiceTemplateStyle.CORPORATE_CLASSIC -> {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box(Modifier.fillMaxWidth().height(4.dp).background(accentColor))
                                    PreviewHeaderRow(business, payload, onDark = false, accentColor = accentColor)
                                    HorizontalDivider(color = Color(0xFFD7DFEA))
                                }
                            }
                            UniversalInvoiceTemplateStyle.TEAL_WAVE -> {
                                Surface(
                                    color = accentColor.copy(alpha = 0.10f),
                                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    PreviewHeaderRow(business, payload, onDark = false, accentColor = accentColor)
                                }
                            }
                            UniversalInvoiceTemplateStyle.PREMIUM_GOLD -> {
                                Surface(
                                    color = Color(0xFFFFFBF2),
                                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
                                    shape = RoundedCornerShape(3.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    PreviewHeaderRow(business, payload, onDark = false, accentColor = accentColor)
                                }
                            }
                            else -> {
                                Surface(
                                    color = accentColor.copy(alpha = 0.08f),
                                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
                                    shape = RoundedCornerShape(4.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    PreviewHeaderRow(business, payload, onDark = false, accentColor = accentColor)
                                }
                            }
                        }
                    }

                    // Party & Doc Metadata
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            color = Color(0xFFF8FAFC),
                            shape = RoundedCornerShape(4.dp),
                            border = BorderStroke(0.8.dp, Color(0xFFE2E8F0)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("BILL TO", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = accentColor)
                                Text(payload.customerName, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                                if (business.invoiceShowPartyBalance && payload.customerOutstandingMinor != null && (printOptions["showBalance"] ?: true)) {
                                    Text(
                                        "Due: ${MoneyFormatter.format(payload.customerOutstandingMinor, currency)}",
                                        fontSize = 10.sp,
                                        color = Color(0xFFB45309)
                                    )
                                }
                            }
                        }
                        Surface(
                            color = Color(0xFFF8FAFC),
                            shape = RoundedCornerShape(4.dp),
                            border = BorderStroke(0.8.dp, Color(0xFFE2E8F0)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("INVOICE REF", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = accentColor)
                                Text("#${payload.docNumber}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                                Text(payload.dateText, fontSize = 10.sp, color = Color(0xFF475569))
                                if (printOptions["showPaymentMode"] ?: true) Text("Payment: ${payload.paymentSummary}", fontSize = 9.sp, color = Color(0xFF475569))
                            }
                        }
                    }

                    // Items Table Preview
                    Surface(
                        color = accentColor.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(3.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(Modifier.padding(horizontal = 8.dp, vertical = 5.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            if (printOptions["showSerial"] ?: true) Text("#", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = accentColor, modifier = Modifier.width(18.dp))
                            Text("Item / Description", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = accentColor, modifier = Modifier.weight(1f))
                            Text("Qty", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = accentColor, modifier = Modifier.width(34.dp))
                            Text("Amount", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = accentColor)
                        }
                    }
                    payload.items.take(4).forEachIndexed { idx, row ->
                        val itemName = row["name"] as? String ?: "Item"
                        val qty = (row["qty"] as? Number)?.toLong() ?: 1L
                        val net = (row["netLineMinor"] as? Number)?.toLong() ?: 0L
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (style == UniversalInvoiceTemplateStyle.MODERN_ACCENT && idx % 2 == 1) Color(0xFFF8FAFC) else Color.White)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            if (printOptions["showSerial"] ?: true) Text("${idx + 1}", fontSize = 9.sp, color = Color(0xFF64748B), modifier = Modifier.width(18.dp))
                            Column(Modifier.weight(1f)) {
                                Text(itemName, fontSize = 10.sp, color = Color(0xFF0F172A), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if ((printOptions["showItemDiscount"] ?: true) && ((row["lineDiscountMinor"] as? Number)?.toLong() ?: 0L) > 0L) Text("Discount: ${MoneyFormatter.format((row["lineDiscountMinor"] as? Number)?.toLong() ?: 0L, currency)}", fontSize = 8.sp, color = Color(0xFF64748B))
                                if (printOptions["showItemTax"] ?: true) Text("Tax: ${((row["taxRateBps"] as? Number)?.toLong() ?: business.taxRateBps) / 100.0}%", fontSize = 8.sp, color = Color(0xFF64748B))
                            }
                            Text("$qty", fontSize = 10.sp, color = Color(0xFF334155), modifier = Modifier.width(34.dp))
                            Text(MoneyFormatter.format(net, currency), fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF0F172A))
                        }
                        HorizontalDivider(color = Color(0xFFE2E8F0))
                    }

                    // Totals + Amount in Words + Tax Table
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (business.invoiceShowAmountInWords) {
                                Text(
                                    text = "In Words: ${NumberToWordsConverter.toCurrencyWords(payload.totalMinor, currency)}",
                                    fontSize = 9.5.sp,
                                    color = Color(0xFF334155)
                                )
                            }
                            if (business.invoiceShowTaxTable && !isThermal) {
                                Text(
                                    text = "Tax Summary (${String.format("%.1f%%", business.taxRateBps / 100.0)}): ${MoneyFormatter.format(payload.taxMinor, currency)}",
                                    fontSize = 9.5.sp,
                                    color = Color(0xFF475569)
                                )
                            }
                            if (bankDetails.isNotBlank() && !isThermal) {
                                Text(
                                    text = "Bank: $bankDetails",
                                    fontSize = 9.5.sp,
                                    color = Color(0xFF475569),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Surface(
                            color = accentColor,
                            shape = RoundedCornerShape(5.dp)
                        ) {
                            Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), horizontalAlignment = Alignment.End) {
                                Text("TOTAL", fontSize = 9.sp, color = Color.White.copy(alpha = 0.85f), fontWeight = FontWeight.Bold)
                                Text(
                                    text = MoneyFormatter.format(payload.totalMinor, currency),
                                    fontSize = 12.sp,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                if (printOptions["showReceived"] ?: true) Text("Received: ${MoneyFormatter.format(payload.paidMinor, currency)}", fontSize = 8.sp, color = Color.White)
                                if (printOptions["showBalance"] ?: true) Text("Balance: ${MoneyFormatter.format(payload.balanceMinor, currency)}", fontSize = 8.sp, color = Color.White)
                            }
                        }
                    }

                    // Footer: Terms, Compact Verification QR, Signatory
                    val sigBitmap = remember(business.signatureBase64) {
                        BusinessLogoUtils.decodeSignatureBitmap(business.signatureBase64, autoTrimWhitespace = true)
                    }
                    val trustedSigUrl = remember(business.signatureUrl) {
                        BusinessLogoUtils.trustedStorageImageUrl(business.signatureUrl)
                    }
                    val remoteSigPainter = rememberAsyncImagePainter(model = trustedSigUrl)
                    val remoteSigReady = sigBitmap == null &&
                        trustedSigUrl.isNotBlank() &&
                        remoteSigPainter.state is AsyncImagePainter.State.Success
                    val hasSignatureGraphic = sigBitmap != null || remoteSigReady

                    HorizontalDivider(color = Color(0xFFE2E8F0))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            if (!isThermal && business.invoiceTermsAndConditions.isNotBlank()) {
                                Text("Terms: ${business.invoiceTermsAndConditions}", fontSize = 9.sp, color = Color(0xFF475569), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            Text(
                                text = business.receiptFooter.ifBlank { "Thank you for your business!" },
                                fontSize = 9.5.sp,
                                color = Color(0xFF334155)
                            )
                            if (printOptions["acknowledgement"] == true) Text("ACKNOWLEDGEMENT · Received by: __________", fontSize = 8.sp, color = accentColor)
                            if (!isThermal || (business.showSignatureOnInvoice && hasSignatureGraphic)) {
                                if (business.showSignatureOnInvoice && hasSignatureGraphic) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 4.dp, bottom = 2.dp)
                                            .widthIn(max = 156.dp)
                                            .height(40.dp)
                                            .background(Color.White, RoundedCornerShape(4.dp))
                                            .border(0.6.dp, Color(0xFFE2E8F0), RoundedCornerShape(4.dp))
                                            .padding(horizontal = 6.dp, vertical = 3.dp)
                                            .testTag("invoice_preview_signature_box"),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        if (sigBitmap != null) {
                                            Image(
                                                bitmap = sigBitmap,
                                                contentDescription = "Business digital signature",
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Image(
                                                painter = remoteSigPainter,
                                                contentDescription = "Business digital signature",
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                    }
                                }
                                if (business.showSignatureOnInvoice) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .width(120.dp)
                                            .height(1.dp)
                                            .background(Color(0xFFCBD5E1))
                                    )
                                }
                                Text(
                                    text = business.invoiceSignatureLabel.ifBlank { "Authorized Signatory" },
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = accentColor
                                )
                            }
                        }
                        if (business.showQrOnReceipt) {
                            QrMatrixCanvas(
                                content = payload.qrPayload,
                                sizeDp = qrSizeDp,
                                showBrandLogo = business.showLogoOnQr,
                                logoBase64 = business.logoBase64
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewHeaderRow(
    business: Business,
    payload: UniversalInvoiceRenderPayload,
    onDark: Boolean,
    accentColor: Color
) {
    val fg = if (onDark) Color.White else Color(0xFF0F172A)
    val sub = if (onDark) Color.White.copy(alpha = 0.85f) else Color(0xFF475569)
    val printOptions = parseInvoicePrintOptions(business.invoicePrintSettingsJson)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            if (business.showLogoOnReceipt) {
                BusinessLogoBadge(
                    logoBase64 = business.logoBase64,
                    businessName = business.name.ifBlank { "Universal POS" },
                    logoUrl = business.logoUrl,
                    sizeDp = 32.dp,
                    cornerRadius = 6.dp
                )
            }
            Column {
                val typeCategoryLabel = UniversalInvoiceTemplateEngine.buildBusinessTypeCategoryLabel(business)
                Text(business.name.ifBlank { "Universal POS" }, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (typeCategoryLabel.isNotBlank()) {
                    Text(typeCategoryLabel, fontSize = 9.sp, color = sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (business.address.isNotBlank() && (printOptions["showAddress"] ?: true)) Text(business.address, fontSize = 9.sp, color = sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val contactLines = listOfNotNull(
                    business.phone.takeIf { it.isNotBlank() && (printOptions["showPhone"] ?: true) },
                    business.email.takeIf { it.isNotBlank() && (printOptions["showEmail"] ?: true) },
                    business.tinNumber.takeIf { it.isNotBlank() && (printOptions["showTaxId"] ?: true) }?.let { "TIN: $it" }
                )
                if (contactLines.isNotEmpty()) Text(contactLines.joinToString(" • "), fontSize = 9.sp, color = sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(payload.docTitle, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = accentColor)
            Text("#${payload.docNumber}", fontSize = 9.sp, color = sub)
        }
    }
}

private fun parseComposeColor(hex: String, fallback: Color): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)

private val defaultInvoicePrintOptions = mapOf("showAddress" to true, "showEmail" to true, "showPhone" to true, "showTaxId" to true, "showSerial" to true, "showItemTax" to true, "showItemDiscount" to true, "showReceived" to true, "showBalance" to true, "showPaymentMode" to true, "repeatHeader" to true, "pageNumbers" to true, "acknowledgement" to false)

private fun parseInvoicePrintOptions(raw: String): Map<String, Boolean> = runCatching {
    val json = JSONObject(raw)
    defaultInvoicePrintOptions.mapValues { (key, fallback) -> json.optBoolean(key, fallback) }
}.getOrDefault(defaultInvoicePrintOptions)

package space.altavox.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import space.altavox.R
import space.altavox.data.local.Product
import space.altavox.domain.engines.ScannedCodeParser
import space.altavox.ui.ProductFormDraft
import space.altavox.ui.ProductUiState
import space.altavox.ui.ProductViewModel
import space.altavox.ui.StockLevelFilter
import space.altavox.ui.hardware.BarcodeScannerDialog
import space.altavox.ui.hardware.rememberCameraPermissionForScanner
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors
import space.altavox.ui.theme.UniversalPosTheme
import java.text.NumberFormat
import java.util.Locale

@Composable
fun ProductListScreen(
    modifier: Modifier = Modifier,
    viewModel: ProductViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    ProductListContent(
        uiState = uiState,
        onSearchQueryChange = viewModel::onSearchQueryChange,
        onStockFilterChange = viewModel::onStockFilterChange,
        onOpenNewDraft = { viewModel.openNewProductDraft() },
        onOpenEditDraft = viewModel::openEditProductDraft,
        onUpdateFormDraft = viewModel::updateFormDraft,
        onSaveFormDraft = viewModel::saveFormDraft,
        onDismissFormDraft = viewModel::dismissFormDraft,
        onBarcodeScannedForAutoFill = viewModel::onBarcodeScannedForAutoFill,
        onDeleteProduct = viewModel::deleteProduct,
        onAdjustStock = viewModel::adjustStock,
        onClearFeedback = viewModel::clearFeedback,
        modifier = modifier
    )
}

@Composable
fun ProductListContent(
    uiState: ProductUiState,
    onSearchQueryChange: (String) -> Unit,
    onStockFilterChange: (StockLevelFilter) -> Unit = {},
    onOpenNewDraft: () -> Unit,
    onOpenEditDraft: (Product) -> Unit,
    onUpdateFormDraft: ((ProductFormDraft) -> ProductFormDraft) -> Unit,
    onSaveFormDraft: () -> Unit,
    onDismissFormDraft: () -> Unit,
    onBarcodeScannedForAutoFill: (String) -> Unit,
    onDeleteProduct: (Product) -> Unit,
    onAdjustStock: (productId: Int, delta: Int) -> Unit = { _, _ -> },
    onClearFeedback: () -> Unit,
    modifier: Modifier = Modifier
) {
    val posColors = LocalPosColors.current
    var showSearchScanner by remember { mutableStateOf(false) }
    var showAutoFillScanner by remember { mutableStateOf(false) }

    val launchSearchScanner = rememberCameraPermissionForScanner(
        onLaunchScanner = { showSearchScanner = true }
    )
    val launchAutoFillScanner = rememberCameraPermissionForScanner(
        onLaunchScanner = { showAutoFillScanner = true }
    )

    val totalUnits = remember(uiState.products) {
        uiState.products.sumOf { it.stockQuantity }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        floatingActionButton = {
            FloatingActionButton(
                onClick = onOpenNewDraft,
                modifier = Modifier.testTag("local_product_add_fab")
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.local_products_add)
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header summary card with quick Scan & Auto-Fill action
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, posColors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.local_products_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = posColors.accentBlueContainer
                                ) {
                                    Text(
                                        text = stringResource(R.string.local_products_room_badge),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = posColors.accentBlue,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = stringResource(
                                    R.string.local_products_summary,
                                    uiState.products.size,
                                    totalUnits
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = posColors.mutedText
                            )
                        }

                        Spacer(Modifier.width(8.dp))

                        FilledTonalButton(
                            onClick = launchAutoFillScanner,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("local_product_scan_autofill_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.QrCodeScanner,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.local_products_scan_autofill),
                                maxLines = 1
                            )
                        }
                    }
                }

                // Search bar with barcode scan filter trigger
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchQueryChange,
                    label = { Text(stringResource(R.string.local_products_search_sku_label)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null
                        )
                    },
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (uiState.searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { onSearchQueryChange("") },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("local_product_clear_search_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = stringResource(R.string.local_products_clear_search)
                                    )
                                }
                            }
                            IconButton(
                                onClick = launchSearchScanner,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("local_product_scan_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.QrCodeScanner,
                                    contentDescription = stringResource(R.string.local_products_scan_barcode)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("local_product_search_field")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = uiState.stockFilter == StockLevelFilter.ALL,
                        onClick = { onStockFilterChange(StockLevelFilter.ALL) },
                        label = { Text(stringResource(R.string.local_products_filter_all)) },
                        modifier = Modifier.testTag("local_product_filter_all")
                    )
                    FilterChip(
                        selected = uiState.stockFilter == StockLevelFilter.LOW_STOCK,
                        onClick = { onStockFilterChange(StockLevelFilter.LOW_STOCK) },
                        label = {
                            Text(
                                stringResource(
                                    R.string.local_products_filter_low_stock,
                                    uiState.lowStockCount + uiState.outOfStockCount
                                )
                            )
                        },
                        modifier = Modifier.testTag("local_product_filter_low_stock")
                    )
                    FilterChip(
                        selected = uiState.stockFilter == StockLevelFilter.OUT_OF_STOCK,
                        onClick = { onStockFilterChange(StockLevelFilter.OUT_OF_STOCK) },
                        label = {
                            Text(
                                stringResource(
                                    R.string.local_products_filter_out_of_stock,
                                    uiState.outOfStockCount
                                )
                            )
                        },
                        modifier = Modifier.testTag("local_product_filter_out_of_stock")
                    )
                }

                if (uiState.isProcessing) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                // Feedback banner
                val feedbackText = uiState.errorMessage ?: uiState.statusMessage
                val isError = uiState.errorMessage != null
                AnimatedVisibility(visible = !feedbackText.isNullOrBlank()) {
                    if (!feedbackText.isNullOrBlank()) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = if (isError) posColors.dangerContainer else posColors.successContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("local_product_feedback_banner")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = feedbackText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isError) posColors.danger else posColors.success,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = onClearFeedback,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = stringResource(R.string.local_products_dismiss_message),
                                        tint = if (isError) posColors.danger else posColors.success
                                    )
                                }
                            }
                        }
                    }
                }

                // Product list or empty state
                if (uiState.products.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("local_product_empty_state"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Inventory2,
                                contentDescription = null,
                                tint = posColors.mutedText,
                                modifier = Modifier.size(48.dp)
                            )
                            Text(
                                text = if (uiState.searchQuery.isBlank()) {
                                    stringResource(R.string.local_products_empty_title)
                                } else {
                                    stringResource(R.string.local_products_no_matches)
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (uiState.searchQuery.isBlank()) {
                                    stringResource(R.string.local_products_empty_subtitle)
                                } else {
                                    stringResource(R.string.local_products_no_matches_subtitle, uiState.searchQuery)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = posColors.mutedText
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 80.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("local_product_list")
                    ) {
                        items(uiState.products, key = { it.id }) { product ->
                            LocalProductCard(
                                product = product,
                                onEdit = { onOpenEditDraft(product) },
                                onIncrementStock = { onAdjustStock(product.id, 1) },
                                onDecrementStock = { onAdjustStock(product.id, -1) },
                                onDelete = { onDeleteProduct(product) }
                            )
                        }
                    }
                }
            }
        }
    }

    uiState.formDraft?.let { draft ->
        LocalProductEditorDialog(
            draft = draft,
            onUpdateDraft = onUpdateFormDraft,
            onScanBarcode = launchAutoFillScanner,
            onDismiss = onDismissFormDraft,
            onSave = onSaveFormDraft
        )
    }

    if (showSearchScanner) {
        BarcodeScannerDialog(
            localProducts = uiState.products,
            onBarcodeDetected = { scanned ->
                onSearchQueryChange(ScannedCodeParser.parse(scanned).primaryLookupCode)
                showSearchScanner = false
            },
            onScanResult = { result ->
                onSearchQueryChange(result.parsedCode.primaryLookupCode)
                showSearchScanner = false
            },
            onDismiss = { showSearchScanner = false }
        )
    }

    if (showAutoFillScanner) {
        BarcodeScannerDialog(
            title = stringResource(R.string.local_products_scan_autofill),
            localProducts = uiState.products,
            onBarcodeDetected = { scanned ->
                onBarcodeScannedForAutoFill(scanned)
                showAutoFillScanner = false
            },
            onScanResult = { result ->
                onBarcodeScannedForAutoFill(result.rawValue)
                showAutoFillScanner = false
            },
            onDismiss = { showAutoFillScanner = false }
        )
    }
}

@Composable
private fun LocalProductCard(
    product: Product,
    onEdit: () -> Unit,
    onIncrementStock: () -> Unit,
    onDecrementStock: () -> Unit,
    onDelete: () -> Unit
) {
    val posColors = LocalPosColors.current
    val priceFormatter = remember {
        NumberFormat.getNumberInstance(Locale.US).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
    }
    val stockColor = when {
        product.stockQuantity <= 0 -> posColors.danger
        product.stockQuantity <= product.minStockLevel -> posColors.warning
        else -> posColors.success
    }
    val stockBg = when {
        product.stockQuantity <= 0 -> posColors.dangerContainer
        product.stockQuantity <= product.minStockLevel -> posColors.warningContainer
        else -> posColors.successContainer
    }

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, posColors.border),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("local_product_card_${product.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = product.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (product.sku.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = posColors.accentBlueContainer
                        ) {
                            Text(
                                text = "SKU ${product.sku}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFamily,
                                color = posColors.accentBlue,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Filled.QrCode2,
                        contentDescription = null,
                        tint = posColors.mutedText,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = product.barcode,
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = JetBrainsMonoFamily,
                        color = posColors.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.height(2.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = priceFormatter.format(product.price),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = stockBg
                    ) {
                        Text(
                            text = stringResource(
                                R.string.local_products_stock_level_detail,
                                product.stockQuantity,
                                product.minStockLevel
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = stockColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onDecrementStock,
                    enabled = product.stockQuantity > 0,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("local_product_decrement_${product.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Remove,
                        contentDescription = stringResource(R.string.local_products_decrement_stock, product.name)
                    )
                }

                IconButton(
                    onClick = onIncrementStock,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("local_product_increment_${product.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = stringResource(R.string.local_products_increment_stock, product.name)
                    )
                }

                IconButton(
                    onClick = onEdit,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("local_product_edit_${product.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = stringResource(R.string.local_products_edit, product.name)
                    )
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("local_product_delete_${product.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = stringResource(R.string.local_products_delete, product.name),
                        tint = posColors.danger
                    )
                }
            }
        }
    }
}

@Composable
private fun LocalProductEditorDialog(
    draft: ProductFormDraft,
    onUpdateDraft: ((ProductFormDraft) -> ProductFormDraft) -> Unit,
    onScanBarcode: () -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit
) {
    val posColors = LocalPosColors.current
    val parsedPrice = draft.priceText.trim().toDoubleOrNull()
    val parsedStock = draft.stockQuantityText.trim().toIntOrNull()
    val parsedMinStock = draft.minStockLevelText.trim().toIntOrNull() ?: 5
    val isValid = draft.name.isNotBlank() &&
        draft.barcode.isNotBlank() &&
        parsedPrice != null &&
        parsedPrice >= 0.0 &&
        parsedStock != null &&
        parsedStock >= 0 &&
        parsedMinStock >= 0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (draft.existingProductId == null) {
                    stringResource(R.string.local_products_add)
                } else {
                    stringResource(R.string.local_products_edit_title)
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (draft.autoFilledFromRoom) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = posColors.successContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = posColors.success,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.local_products_autofilled_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = posColors.success,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = draft.name,
                    onValueChange = { value -> onUpdateDraft { it.copy(name = value) } },
                    label = { Text(stringResource(R.string.local_products_field_name)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("local_product_name_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draft.sku,
                        onValueChange = { value -> onUpdateDraft { it.copy(sku = value) } },
                        label = { Text(stringResource(R.string.local_products_field_sku)) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(0.9f)
                            .testTag("local_product_sku_input")
                    )
                    OutlinedTextField(
                        value = draft.barcode,
                        onValueChange = { value -> onUpdateDraft { it.copy(barcode = value) } },
                        label = { Text(stringResource(R.string.local_products_field_barcode)) },
                        trailingIcon = {
                            IconButton(
                                onClick = onScanBarcode,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("local_product_editor_scan_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.QrCodeScanner,
                                    contentDescription = stringResource(R.string.local_products_scan_barcode)
                                )
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1.3f)
                            .testTag("local_product_barcode_input")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draft.priceText,
                        onValueChange = { value -> onUpdateDraft { it.copy(priceText = value) } },
                        label = { Text(stringResource(R.string.local_products_field_price)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("local_product_price_input")
                    )
                    OutlinedTextField(
                        value = draft.stockQuantityText,
                        onValueChange = { value ->
                            val digitsOnly = value.filter { ch -> ch.isDigit() }
                            onUpdateDraft { it.copy(stockQuantityText = digitsOnly) }
                        },
                        label = { Text(stringResource(R.string.local_products_field_stock)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(0.85f)
                            .testTag("local_product_stock_input")
                    )
                    OutlinedTextField(
                        value = draft.minStockLevelText,
                        onValueChange = { value ->
                            val digitsOnly = value.filter { ch -> ch.isDigit() }
                            onUpdateDraft { it.copy(minStockLevelText = digitsOnly) }
                        },
                        label = { Text(stringResource(R.string.local_products_field_min_stock)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(0.85f)
                            .testTag("local_product_min_stock_input")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = isValid,
                onClick = onSave,
                modifier = Modifier.testTag("local_product_save_button")
            ) {
                Text(stringResource(R.string.local_products_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.local_products_cancel))
            }
        }
    )
}

@Preview(showBackground = true)
@Composable
private fun ProductListContentPreview() {
    UniversalPosTheme {
        ProductListContent(
            uiState = ProductUiState(
                products = listOf(
                    Product(
                        id = 1,
                        name = "Kilimanjaro Water 1L",
                        sku = "KIL-1L",
                        price = 1500.0,
                        barcode = "6201234567890",
                        stockQuantity = 24,
                        minStockLevel = 5
                    ),
                    Product(
                        id = 2,
                        name = "Azam Mango Juice 500ml",
                        sku = "AZM-500",
                        price = 2000.0,
                        barcode = "6209988776655",
                        stockQuantity = 4,
                        minStockLevel = 5
                    )
                ),
                lowStockCount = 1
            ),
            onSearchQueryChange = {},
            onStockFilterChange = {},
            onOpenNewDraft = {},
            onOpenEditDraft = {},
            onUpdateFormDraft = {},
            onSaveFormDraft = {},
            onDismissFormDraft = {},
            onBarcodeScannedForAutoFill = {},
            onDeleteProduct = {},
            onAdjustStock = { _, _ -> },
            onClearFeedback = {}
        )
    }
}

package com.example.ui.screens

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
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.Product
import com.example.ui.ProductUiState
import com.example.ui.ProductViewModel
import com.example.ui.hardware.BarcodeScannerDialog
import com.example.ui.hardware.rememberCameraPermissionForScanner
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalPosColors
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
        onCreateProduct = viewModel::createProduct,
        onUpdateProduct = viewModel::updateProduct,
        onDeleteProduct = viewModel::deleteProduct,
        onDecrementStock = viewModel::decrementStock,
        onClearFeedback = viewModel::clearFeedback,
        modifier = modifier
    )
}

@Composable
fun ProductListContent(
    uiState: ProductUiState,
    onSearchQueryChange: (String) -> Unit,
    onCreateProduct: (name: String, price: Double, barcode: String, stockQuantity: Int) -> Unit,
    onUpdateProduct: (Product) -> Unit,
    onDeleteProduct: (Product) -> Unit,
    onDecrementStock: (productId: Int, quantity: Int) -> Unit,
    onClearFeedback: () -> Unit,
    modifier: Modifier = Modifier
) {
    val posColors = LocalPosColors.current
    var showAddDialog by remember { mutableStateOf(false) }
    var editingProduct by remember { mutableStateOf<Product?>(null) }
    var showSearchScanner by remember { mutableStateOf(false) }
    var scannedBarcodeForEditor by remember { mutableStateOf<String?>(null) }
    var showEditorScanner by remember { mutableStateOf(false) }

    val launchSearchScanner = rememberCameraPermissionForScanner(
        onLaunchScanner = { showSearchScanner = true }
    )
    val launchEditorScanner = rememberCameraPermissionForScanner(
        onLaunchScanner = { showEditorScanner = true }
    )

    val totalUnits = remember(uiState.products) {
        uiState.products.sumOf { it.stockQuantity }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    scannedBarcodeForEditor = null
                    editingProduct = null
                    showAddDialog = true
                },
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
                // Header summary card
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
                            Text(
                                text = stringResource(R.string.local_products_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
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
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = posColors.accentBlueContainer
                        ) {
                            Text(
                                text = stringResource(R.string.local_products_room_badge),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = posColors.accentBlue,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                // Search bar with barcode scan trigger
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchQueryChange,
                    label = { Text(stringResource(R.string.local_products_search_label)) },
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
                                onEdit = {
                                    scannedBarcodeForEditor = null
                                    editingProduct = product
                                    showAddDialog = true
                                },
                                onDecrementStock = { onDecrementStock(product.id, 1) },
                                onDelete = { onDeleteProduct(product) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        LocalProductEditorDialog(
            initialProduct = editingProduct,
            scannedBarcodeOverride = scannedBarcodeForEditor,
            onScanBarcode = launchEditorScanner,
            onDismiss = {
                showAddDialog = false
                editingProduct = null
                scannedBarcodeForEditor = null
            },
            onSave = { name, price, barcode, stock ->
                val target = editingProduct
                if (target == null) {
                    onCreateProduct(name, price, barcode, stock)
                } else {
                    onUpdateProduct(
                        target.copy(
                            name = name,
                            price = price,
                            barcode = barcode,
                            stockQuantity = stock
                        )
                    )
                }
                showAddDialog = false
                editingProduct = null
                scannedBarcodeForEditor = null
            }
        )
    }

    if (showSearchScanner) {
        BarcodeScannerDialog(
            onBarcodeDetected = { scanned ->
                onSearchQueryChange(scanned)
                showSearchScanner = false
            },
            onDismiss = { showSearchScanner = false }
        )
    }

    if (showEditorScanner) {
        BarcodeScannerDialog(
            onBarcodeDetected = { scanned ->
                scannedBarcodeForEditor = scanned
                showEditorScanner = false
            },
            onDismiss = { showEditorScanner = false }
        )
    }
}

@Composable
private fun LocalProductCard(
    product: Product,
    onEdit: () -> Unit,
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
        product.stockQuantity <= 5 -> posColors.warning
        else -> posColors.success
    }
    val stockBg = when {
        product.stockQuantity <= 0 -> posColors.dangerContainer
        product.stockQuantity <= 5 -> posColors.warningContainer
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
                        color = posColors.mutedText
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
                            text = stringResource(R.string.local_products_stock_qty, product.stockQuantity),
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
    initialProduct: Product?,
    scannedBarcodeOverride: String?,
    onScanBarcode: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (name: String, price: Double, barcode: String, stockQuantity: Int) -> Unit
) {
    var name by remember(initialProduct) { mutableStateOf(initialProduct?.name.orEmpty()) }
    var priceText by remember(initialProduct) {
        mutableStateOf(initialProduct?.price?.toString().orEmpty())
    }
    var barcode by remember(initialProduct, scannedBarcodeOverride) {
        mutableStateOf(scannedBarcodeOverride ?: initialProduct?.barcode.orEmpty())
    }
    var stockText by remember(initialProduct) {
        mutableStateOf((initialProduct?.stockQuantity ?: 0).toString())
    }

    val parsedPrice = priceText.toDoubleOrNull()
    val parsedStock = stockText.toIntOrNull()
    val isValid = name.isNotBlank() &&
        barcode.isNotBlank() &&
        parsedPrice != null &&
        parsedPrice >= 0.0 &&
        parsedStock != null &&
        parsedStock >= 0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initialProduct == null) {
                    stringResource(R.string.local_products_add)
                } else {
                    stringResource(R.string.local_products_edit_title)
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.local_products_field_name)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("local_product_name_input")
                )
                OutlinedTextField(
                    value = barcode,
                    onValueChange = { barcode = it },
                    label = { Text(stringResource(R.string.local_products_field_barcode)) },
                    trailingIcon = {
                        IconButton(
                            onClick = onScanBarcode,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Filled.QrCodeScanner,
                                contentDescription = stringResource(R.string.local_products_scan_barcode)
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("local_product_barcode_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it },
                        label = { Text(stringResource(R.string.local_products_field_price)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("local_product_price_input")
                    )
                    Spacer(Modifier.width(4.dp))
                    OutlinedTextField(
                        value = stockText,
                        onValueChange = { stockText = it.filter { ch -> ch.isDigit() } },
                        label = { Text(stringResource(R.string.local_products_field_stock)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("local_product_stock_input")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = isValid,
                onClick = {
                    onSave(
                        name.trim(),
                        parsedPrice ?: 0.0,
                        barcode.trim(),
                        parsedStock ?: 0
                    )
                },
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

package space.altavox.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import space.altavox.data.local.Product
import space.altavox.data.local.ProductDao
import space.altavox.domain.engines.ScannedCodeParser
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class StockLevelFilter {
    ALL,
    LOW_STOCK,
    OUT_OF_STOCK
}

data class ProductFormDraft(
    val existingProductId: Int? = null,
    val name: String = "",
    val sku: String = "",
    val priceText: String = "",
    val barcode: String = "",
    val stockQuantityText: String = "0",
    val minStockLevelText: String = "5",
    val autoFilledFromRoom: Boolean = false
)

data class ProductUiState(
    val products: List<Product> = emptyList(),
    val searchQuery: String = "",
    val stockFilter: StockLevelFilter = StockLevelFilter.ALL,
    val lowStockCount: Int = 0,
    val outOfStockCount: Int = 0,
    val selectedProduct: Product? = null,
    val formDraft: ProductFormDraft? = null,
    val isProcessing: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

private data class ProductLocalMutationState(
    val searchQuery: String = "",
    val stockFilter: StockLevelFilter = StockLevelFilter.ALL,
    val selectedProduct: Product? = null,
    val formDraft: ProductFormDraft? = null,
    val isProcessing: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

/**
 * Hilt-managed [ViewModel] that uses the injected [ProductDao] to handle
 * CRUD operations and barcode/ID lookups for local Room [Product] records.
 */
@HiltViewModel
class ProductViewModel @Inject constructor(
    private val productDao: ProductDao
) : ViewModel() {

    private val localMutationState = MutableStateFlow(ProductLocalMutationState())

    val allProducts: StateFlow<List<Product>> = productDao.observeAll()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val uiState: StateFlow<ProductUiState> = combine(
        productDao.observeAll().onStart { emit(emptyList()) },
        localMutationState
    ) { products, local ->
        val trimmedQuery = local.searchQuery.trim()
        val lowCount = products.count { it.stockQuantity in 1..it.minStockLevel }
        val outCount = products.count { it.stockQuantity <= 0 }
        val filtered = products.filter { item ->
            val matchesQuery = trimmedQuery.isBlank() ||
                item.name.contains(trimmedQuery, ignoreCase = true) ||
                item.sku.contains(trimmedQuery, ignoreCase = true) ||
                item.barcode.contains(trimmedQuery, ignoreCase = true)
            val matchesStock = when (local.stockFilter) {
                StockLevelFilter.ALL -> true
                StockLevelFilter.LOW_STOCK -> item.stockQuantity <= item.minStockLevel
                StockLevelFilter.OUT_OF_STOCK -> item.stockQuantity <= 0
            }
            matchesQuery && matchesStock
        }
        ProductUiState(
            products = filtered,
            searchQuery = local.searchQuery,
            stockFilter = local.stockFilter,
            lowStockCount = lowCount,
            outOfStockCount = outCount,
            selectedProduct = local.selectedProduct,
            formDraft = local.formDraft,
            isProcessing = local.isProcessing,
            statusMessage = local.statusMessage,
            errorMessage = local.errorMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = ProductUiState()
    )

    fun createProduct(
        name: String,
        price: Double,
        barcode: String,
        stockQuantity: Int = 0,
        sku: String = "",
        minStockLevel: Int = 5
    ) {
        val cleanName = name.trim()
        val cleanBarcode = barcode.trim()
        val cleanSku = sku.trim().ifBlank { cleanBarcode.takeLast(8).uppercase() }
        if (cleanName.isBlank()) {
            reportError("Product name cannot be empty.")
            return
        }
        if (cleanBarcode.isBlank()) {
            reportError("Product barcode cannot be empty.")
            return
        }
        if (price < 0.0) {
            reportError("Product price cannot be negative.")
            return
        }
        if (stockQuantity < 0 || minStockLevel < 0) {
            reportError("Stock levels cannot be negative.")
            return
        }

        insertProduct(
            Product(
                name = cleanName,
                sku = cleanSku,
                price = price,
                barcode = cleanBarcode,
                stockQuantity = stockQuantity,
                minStockLevel = minStockLevel
            )
        )
    }

    fun insertProduct(product: Product) {
        runMutation(successMessage = "Saved ${product.name}.") {
            val insertedId = productDao.insert(product).toInt()
            val saved = productDao.getById(insertedId) ?: product.copy(id = insertedId)
            localMutationState.update { it.copy(selectedProduct = saved) }
        }
    }

    fun insertProducts(products: List<Product>) {
        if (products.isEmpty()) return
        runMutation(successMessage = "Saved ${products.size} product(s).") {
            productDao.insertAll(products)
        }
    }

    fun updateProduct(product: Product) {
        if (product.id <= 0) {
            reportError("Cannot update a product without a valid ID.")
            return
        }
        if (product.name.isBlank()) {
            reportError("Product name cannot be empty.")
            return
        }
        if (product.barcode.isBlank()) {
            reportError("Product barcode cannot be empty.")
            return
        }
        if (product.price < 0.0 || product.stockQuantity < 0 || product.minStockLevel < 0) {
            reportError("Price and stock levels must be zero or greater.")
            return
        }

        runMutation(successMessage = "Updated ${product.name}.") {
            productDao.update(product)
            localMutationState.update { cur ->
                if (cur.selectedProduct?.id == product.id) {
                    cur.copy(selectedProduct = product)
                } else {
                    cur
                }
            }
        }
    }

    fun upsertProduct(product: Product) {
        runMutation(successMessage = "Saved ${product.name}.") {
            val rowId = productDao.upsert(product).toInt()
            val resolvedId = if (product.id > 0) product.id else rowId
            val saved = productDao.getById(resolvedId) ?: product.copy(id = resolvedId)
            localMutationState.update { it.copy(selectedProduct = saved) }
        }
    }

    fun adjustStock(productId: Int, delta: Int) {
        if (delta == 0) return
        runMutation(successMessage = "Updated stock level.") {
            productDao.adjustStock(productId, delta)
            val refreshed = productDao.getById(productId)
            localMutationState.update { cur ->
                if (cur.selectedProduct?.id == productId) {
                    cur.copy(selectedProduct = refreshed)
                } else {
                    cur
                }
            }
        }
    }

    fun decrementStock(productId: Int, quantity: Int) {
        if (quantity <= 0) {
            reportError("Quantity to deduct must be greater than zero.")
            return
        }
        runMutation(successMessage = "Updated stock quantity.") {
            productDao.decrementStock(productId, quantity)
            val refreshed = productDao.getById(productId)
            localMutationState.update { cur ->
                if (cur.selectedProduct?.id == productId) {
                    cur.copy(selectedProduct = refreshed)
                } else {
                    cur
                }
            }
        }
    }

    fun deleteProduct(product: Product) {
        runMutation(successMessage = "Deleted ${product.name}.") {
            productDao.delete(product)
            localMutationState.update { cur ->
                if (cur.selectedProduct?.id == product.id) {
                    cur.copy(selectedProduct = null)
                } else {
                    cur
                }
            }
        }
    }

    fun deleteProductById(id: Int) {
        runMutation(successMessage = "Product removed.") {
            productDao.deleteById(id)
            localMutationState.update { cur ->
                if (cur.selectedProduct?.id == id) {
                    cur.copy(selectedProduct = null)
                } else {
                    cur
                }
            }
        }
    }

    fun loadProductById(id: Int) {
        viewModelScope.launch {
            localMutationState.update { it.copy(isProcessing = true, errorMessage = null) }
            try {
                val found = productDao.getById(id)
                localMutationState.update {
                    it.copy(
                        isProcessing = false,
                        selectedProduct = found,
                        errorMessage = if (found == null) "No product found for ID $id." else null
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                localMutationState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = t.localizedMessage ?: "Failed to load product."
                    )
                }
            }
        }
    }

    fun loadProductByBarcode(barcode: String) {
        val cleanBarcode = barcode.trim()
        if (cleanBarcode.isBlank()) {
            reportError("Enter or scan a barcode first.")
            return
        }
        viewModelScope.launch {
            localMutationState.update { it.copy(isProcessing = true, errorMessage = null) }
            try {
                val found = productDao.findByBarcode(cleanBarcode)
                localMutationState.update {
                    it.copy(
                        isProcessing = false,
                        selectedProduct = found,
                        errorMessage = if (found == null) "No product found for barcode $cleanBarcode." else null
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                localMutationState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = t.localizedMessage ?: "Failed to look up barcode."
                    )
                }
            }
        }
    }

    suspend fun getProductById(id: Int): Product? = productDao.getById(id)

    suspend fun findProductByBarcode(barcode: String): Product? = productDao.findByBarcode(barcode.trim())

    suspend fun findProductBySku(sku: String): Product? = productDao.findBySku(sku.trim())

    fun observeProductById(id: Int): Flow<Product?> = productDao.observeById(id)

    fun observeProductByBarcode(barcode: String): Flow<Product?> = productDao.observeByBarcode(barcode.trim())

    fun onSearchQueryChange(query: String) {
        localMutationState.update { it.copy(searchQuery = query) }
    }

    fun onStockFilterChange(filter: StockLevelFilter) {
        localMutationState.update { it.copy(stockFilter = filter) }
    }

    fun selectProduct(product: Product?) {
        localMutationState.update { it.copy(selectedProduct = product, errorMessage = null) }
    }

    fun openNewProductDraft(initialBarcode: String = "") {
        val clean = initialBarcode.trim()
        localMutationState.update {
            it.copy(
                formDraft = ProductFormDraft(
                    barcode = clean,
                    sku = clean.takeLast(8).uppercase()
                ),
                errorMessage = null
            )
        }
    }

    fun openEditProductDraft(product: Product) {
        localMutationState.update {
            it.copy(
                formDraft = ProductFormDraft(
                    existingProductId = product.id,
                    name = product.name,
                    sku = product.sku,
                    priceText = product.price.toString(),
                    barcode = product.barcode,
                    stockQuantityText = product.stockQuantity.toString(),
                    minStockLevelText = product.minStockLevel.toString(),
                    autoFilledFromRoom = true
                ),
                selectedProduct = product,
                errorMessage = null
            )
        }
    }

    fun updateFormDraft(transform: (ProductFormDraft) -> ProductFormDraft) {
        localMutationState.update { cur ->
            val base = cur.formDraft ?: ProductFormDraft()
            cur.copy(formDraft = transform(base), errorMessage = null)
        }
    }

    fun dismissFormDraft() {
        localMutationState.update { it.copy(formDraft = null) }
    }

    /**
     * Parses a scanned barcode or QR payload via [ScannedCodeParser], looks up a matching product
     * in Room via [ProductDao], and auto-fills [ProductFormDraft] with Room data when matched
     * or with any structured QR fields (barcode, name, price, stock) for a new item.
     */
    fun onBarcodeScannedForAutoFill(rawBarcode: String) {
        val cleanInput = rawBarcode.trim()
        if (cleanInput.isBlank()) {
            reportError("Scanned barcode was empty.")
            return
        }
        val parsed = ScannedCodeParser.parse(cleanInput)
        val cleanBarcode = parsed.barcode.ifBlank { parsed.sku }.ifBlank { cleanInput }
        viewModelScope.launch {
            localMutationState.update {
                it.copy(isProcessing = true, errorMessage = null, statusMessage = null)
            }
            try {
                val existing = productDao.findByBarcodeOrSku(cleanInput)
                    ?: if (cleanBarcode != cleanInput) productDao.findByBarcodeOrSku(cleanBarcode) else null
                localMutationState.update { cur ->
                    if (existing != null) {
                        cur.copy(
                            isProcessing = false,
                            selectedProduct = existing,
                            formDraft = ProductFormDraft(
                                existingProductId = existing.id,
                                name = existing.name,
                                sku = existing.sku,
                                priceText = existing.price.toString(),
                                barcode = existing.barcode,
                                stockQuantityText = existing.stockQuantity.toString(),
                                minStockLevelText = existing.minStockLevel.toString(),
                                autoFilledFromRoom = true
                            ),
                            statusMessage = "Auto-filled details for ${existing.name}."
                        )
                    } else {
                        val currentDraft = cur.formDraft ?: ProductFormDraft()
                        val resolvedName = parsed.name.ifBlank { currentDraft.name }
                        val resolvedSku = parsed.sku.ifBlank { currentDraft.sku }.ifBlank { cleanBarcode.takeLast(8).uppercase() }
                        val resolvedPrice = parsed.priceText.ifBlank { currentDraft.priceText }
                        val resolvedStock = parsed.stockQty?.takeIf { it >= 0L }?.toString()
                            ?: currentDraft.stockQuantityText
                        cur.copy(
                            isProcessing = false,
                            formDraft = currentDraft.copy(
                                existingProductId = null,
                                name = resolvedName,
                                sku = resolvedSku,
                                priceText = resolvedPrice,
                                barcode = cleanBarcode,
                                stockQuantityText = resolvedStock,
                                autoFilledFromRoom = false
                            ),
                            statusMessage = if (parsed.name.isNotBlank()) {
                                "Loaded QR data for $resolvedName ($cleanBarcode)."
                            } else {
                                "Barcode $cleanBarcode ready — enter product details to save."
                            }
                        )
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                localMutationState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = t.localizedMessage ?: "Failed to inspect scanned barcode."
                    )
                }
            }
        }
    }

    fun saveFormDraft() {
        val draft = localMutationState.value.formDraft ?: return
        val cleanName = draft.name.trim()
        val cleanBarcode = draft.barcode.trim()
        val cleanSku = draft.sku.trim().ifBlank { cleanBarcode.takeLast(8).uppercase() }
        val parsedPrice = draft.priceText.trim().toDoubleOrNull()
        val parsedStock = draft.stockQuantityText.trim().toIntOrNull()
        val parsedMinStock = draft.minStockLevelText.trim().toIntOrNull() ?: 5

        if (cleanName.isBlank()) {
            reportError("Product name cannot be empty.")
            return
        }
        if (cleanBarcode.isBlank()) {
            reportError("Product barcode cannot be empty.")
            return
        }
        if (parsedPrice == null || parsedPrice < 0.0) {
            reportError("Enter a valid non-negative price.")
            return
        }
        if (parsedStock == null || parsedStock < 0 || parsedMinStock < 0) {
            reportError("Enter valid non-negative stock levels.")
            return
        }

        val existingId = draft.existingProductId
        if (existingId != null && existingId > 0) {
            updateProduct(
                Product(
                    id = existingId,
                    name = cleanName,
                    sku = cleanSku,
                    price = parsedPrice,
                    barcode = cleanBarcode,
                    stockQuantity = parsedStock,
                    minStockLevel = parsedMinStock
                )
            )
        } else {
            createProduct(
                name = cleanName,
                price = parsedPrice,
                barcode = cleanBarcode,
                stockQuantity = parsedStock,
                sku = cleanSku,
                minStockLevel = parsedMinStock
            )
        }
        localMutationState.update { it.copy(formDraft = null) }
    }

    fun clearFeedback() {
        localMutationState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    private fun reportError(message: String) {
        localMutationState.update { it.copy(errorMessage = message, statusMessage = null) }
    }

    private fun runMutation(
        successMessage: String,
        block: suspend () -> Unit
    ) {
        viewModelScope.launch {
            localMutationState.update {
                it.copy(isProcessing = true, statusMessage = null, errorMessage = null)
            }
            try {
                block()
                localMutationState.update {
                    it.copy(isProcessing = false, statusMessage = successMessage)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                localMutationState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = t.localizedMessage ?: "Product operation failed."
                    )
                }
            }
        }
    }
}

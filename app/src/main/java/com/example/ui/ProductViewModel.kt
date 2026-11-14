package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.Product
import com.example.data.local.ProductDao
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

data class ProductFormDraft(
    val existingProductId: Int? = null,
    val name: String = "",
    val priceText: String = "",
    val barcode: String = "",
    val stockQuantityText: String = "0",
    val autoFilledFromRoom: Boolean = false
)

data class ProductUiState(
    val products: List<Product> = emptyList(),
    val searchQuery: String = "",
    val selectedProduct: Product? = null,
    val formDraft: ProductFormDraft? = null,
    val isProcessing: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

private data class ProductLocalMutationState(
    val searchQuery: String = "",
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
        val filtered = if (trimmedQuery.isBlank()) {
            products
        } else {
            products.filter { item ->
                item.name.contains(trimmedQuery, ignoreCase = true) ||
                    item.barcode.contains(trimmedQuery, ignoreCase = true)
            }
        }
        ProductUiState(
            products = filtered,
            searchQuery = local.searchQuery,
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
        stockQuantity: Int = 0
    ) {
        val cleanName = name.trim()
        val cleanBarcode = barcode.trim()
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
        if (stockQuantity < 0) {
            reportError("Stock quantity cannot be negative.")
            return
        }

        insertProduct(
            Product(
                name = cleanName,
                price = price,
                barcode = cleanBarcode,
                stockQuantity = stockQuantity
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
        if (product.price < 0.0 || product.stockQuantity < 0) {
            reportError("Price and stock quantity must be zero or greater.")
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

    fun observeProductById(id: Int): Flow<Product?> = productDao.observeById(id)

    fun observeProductByBarcode(barcode: String): Flow<Product?> = productDao.observeByBarcode(barcode.trim())

    fun onSearchQueryChange(query: String) {
        localMutationState.update { it.copy(searchQuery = query) }
    }

    fun selectProduct(product: Product?) {
        localMutationState.update { it.copy(selectedProduct = product, errorMessage = null) }
    }

    fun openNewProductDraft(initialBarcode: String = "") {
        localMutationState.update {
            it.copy(
                formDraft = ProductFormDraft(barcode = initialBarcode.trim()),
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
                    priceText = product.price.toString(),
                    barcode = product.barcode,
                    stockQuantityText = product.stockQuantity.toString(),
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
     * Looks up a scanned barcode in Room via [ProductDao] and auto-fills [ProductFormDraft]
     * with existing product details when matched, or pre-fills the scanned barcode for a new item.
     */
    fun onBarcodeScannedForAutoFill(rawBarcode: String) {
        val cleanBarcode = rawBarcode.trim()
        if (cleanBarcode.isBlank()) {
            reportError("Scanned barcode was empty.")
            return
        }
        viewModelScope.launch {
            localMutationState.update {
                it.copy(isProcessing = true, errorMessage = null, statusMessage = null)
            }
            try {
                val existing = productDao.findByBarcode(cleanBarcode)
                localMutationState.update { cur ->
                    if (existing != null) {
                        cur.copy(
                            isProcessing = false,
                            selectedProduct = existing,
                            formDraft = ProductFormDraft(
                                existingProductId = existing.id,
                                name = existing.name,
                                priceText = existing.price.toString(),
                                barcode = existing.barcode,
                                stockQuantityText = existing.stockQuantity.toString(),
                                autoFilledFromRoom = true
                            ),
                            statusMessage = "Auto-filled details for ${existing.name}."
                        )
                    } else {
                        val currentDraft = cur.formDraft ?: ProductFormDraft()
                        cur.copy(
                            isProcessing = false,
                            formDraft = currentDraft.copy(
                                existingProductId = null,
                                barcode = cleanBarcode,
                                autoFilledFromRoom = false
                            ),
                            statusMessage = "Barcode $cleanBarcode ready — enter product details to save."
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
        val parsedPrice = draft.priceText.trim().toDoubleOrNull()
        val parsedStock = draft.stockQuantityText.trim().toIntOrNull()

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
        if (parsedStock == null || parsedStock < 0) {
            reportError("Enter a valid non-negative stock quantity.")
            return
        }

        val existingId = draft.existingProductId
        if (existingId != null && existingId > 0) {
            updateProduct(
                Product(
                    id = existingId,
                    name = cleanName,
                    price = parsedPrice,
                    barcode = cleanBarcode,
                    stockQuantity = parsedStock
                )
            )
        } else {
            createProduct(
                name = cleanName,
                price = parsedPrice,
                barcode = cleanBarcode,
                stockQuantity = parsedStock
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

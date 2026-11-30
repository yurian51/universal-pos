package space.altavox.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import space.altavox.data.local.Product
import space.altavox.data.local.ProductDao
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Hilt-injected ViewModel for managing local Room [Product] catalog entries via [ProductDao].
 */
@HiltViewModel
class LocalProductsViewModel @Inject constructor(
    private val productDao: ProductDao
) : ViewModel() {

    val products: StateFlow<List<Product>> = productDao.observeAll()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    fun upsertProduct(product: Product) {
        viewModelScope.launch {
            if (product.id == 0) {
                productDao.insert(product)
            } else {
                productDao.update(product)
            }
        }
    }

    fun deleteProduct(product: Product) {
        viewModelScope.launch {
            productDao.delete(product)
        }
    }

    suspend fun findByBarcode(barcode: String): Product? = productDao.findByBarcode(barcode)

    suspend fun getById(id: Int): Product? = productDao.getById(id)
}

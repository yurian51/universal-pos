package space.altavox.data.local

import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Hilt-managed repository abstracting local Room [ProductDao] CRUD and inventory
 * operations so UI, ViewModels, and hybrid bridges never access DAOs directly.
 */
@Singleton
class ProductRepository @Inject constructor(
    private val productDao: ProductDao
) {
    val allProducts: Flow<List<Product>> = productDao.observeAll()

    val lowStockProducts: Flow<List<Product>> = productDao.observeLowStock()

    val outOfStockProducts: Flow<List<Product>> = productDao.observeOutOfStock()

    fun observeById(id: Int): Flow<Product?> = productDao.observeById(id)

    fun observeBySku(sku: String): Flow<Product?> = productDao.observeBySku(sku)

    fun observeByBarcode(barcode: String): Flow<Product?> = productDao.observeByBarcode(barcode)

    fun searchProducts(query: String): Flow<List<Product>> = productDao.searchProducts(query)

    suspend fun getById(id: Int): Product? = productDao.getById(id)

    suspend fun findBySku(sku: String): Product? = productDao.findBySku(sku)

    suspend fun findByBarcode(barcode: String): Product? = productDao.findByBarcode(barcode)

    suspend fun findByBarcodeOrSku(code: String): Product? = productDao.findByBarcodeOrSku(code)

    suspend fun insert(product: Product): Long = productDao.insert(product)

    suspend fun insertAll(products: List<Product>): List<Long> = productDao.insertAll(products)

    suspend fun update(product: Product) = productDao.update(product)

    suspend fun delete(product: Product) = productDao.delete(product)

    suspend fun deleteById(id: Int) = productDao.deleteById(id)

    suspend fun decrementStock(productId: Int, quantity: Int) =
        productDao.decrementStock(productId, quantity)

    suspend fun adjustStock(productId: Int, delta: Int) =
        productDao.adjustStock(productId, delta)

    suspend fun updateStockLevel(productId: Int, stockQuantity: Int, minStockLevel: Int) =
        productDao.updateStockLevel(productId, stockQuantity, minStockLevel)
}

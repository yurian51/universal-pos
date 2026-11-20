package space.altavox.universal_pos.data.repository

import kotlinx.coroutines.flow.Flow
import space.altavox.universal_pos.data.local.Product
import space.altavox.universal_pos.data.local.ProductDao
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Clean repository abstracting Room [ProductDao] operations for UI, ViewModels,
 * and Flutter Pigeon native method channels.
 */
@Singleton
class ProductRepository @Inject constructor(
    private val productDao: ProductDao
) {
    val allProducts: Flow<List<Product>> = productDao.getAllProducts()

    fun observeById(id: Int): Flow<Product?> = productDao.observeById(id)

    fun observeBySku(sku: String): Flow<Product?> = productDao.observeBySku(sku)

    fun searchProducts(query: String): Flow<List<Product>> = productDao.searchProducts(query)

    suspend fun getById(id: Int): Product? = productDao.getById(id)

    suspend fun findBySku(sku: String): Product? = productDao.findBySku(sku)

    suspend fun insert(product: Product): Long = productDao.insert(product)

    suspend fun insertAll(products: List<Product>): List<Long> = productDao.insertAll(products)

    suspend fun update(product: Product) = productDao.update(product)

    suspend fun delete(product: Product) = productDao.delete(product)

    suspend fun deleteById(id: Int) = productDao.deleteById(id)

    suspend fun adjustStockLevel(id: Int, delta: Int) = productDao.adjustStockLevel(id, delta)
}

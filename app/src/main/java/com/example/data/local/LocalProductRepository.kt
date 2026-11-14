package com.example.data.local

import kotlinx.coroutines.flow.Flow

/**
 * Repository abstracting local Room [ProductDao] persistence for UI/ViewModels.
 */
class LocalProductRepository(private val productDao: ProductDao) {
    val allProducts: Flow<List<Product>> = productDao.observeAll()

    fun observeById(id: Int): Flow<Product?> = productDao.observeById(id)

    fun observeByBarcode(barcode: String): Flow<Product?> = productDao.observeByBarcode(barcode)

    suspend fun getById(id: Int): Product? = productDao.getById(id)

    suspend fun findByBarcode(barcode: String): Product? = productDao.findByBarcode(barcode)

    suspend fun insert(product: Product): Long = productDao.insert(product)

    suspend fun insertAll(products: List<Product>): List<Long> = productDao.insertAll(products)

    suspend fun update(product: Product) = productDao.update(product)

    suspend fun delete(product: Product) = productDao.delete(product)

    suspend fun deleteById(id: Int) = productDao.deleteById(id)

    suspend fun decrementStock(productId: Int, quantity: Int) = productDao.decrementStock(productId, quantity)
}

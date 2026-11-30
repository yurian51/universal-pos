package space.altavox.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * Room Data Access Object for the [Product] entity.
 */
@Dao
interface ProductDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(product: Product): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(products: List<Product>): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(product: Product): Long

    @Update
    suspend fun update(product: Product)

    @Delete
    suspend fun delete(product: Product)

    @Query("DELETE FROM products WHERE id = :id")
    suspend fun deleteById(id: Int)

    @Query("SELECT * FROM products ORDER BY name ASC")
    fun observeAll(): Flow<List<Product>>

    @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
    suspend fun getById(id: Int): Product?

    @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
    fun observeById(id: Int): Flow<Product?>

    @Query("SELECT * FROM products WHERE barcode = :barcode LIMIT 1")
    suspend fun findByBarcode(barcode: String): Product?

    @Query("SELECT * FROM products WHERE barcode = :barcode LIMIT 1")
    fun observeByBarcode(barcode: String): Flow<Product?>

    @Query("SELECT * FROM products WHERE sku = :sku LIMIT 1")
    suspend fun findBySku(sku: String): Product?

    @Query("SELECT * FROM products WHERE sku = :sku LIMIT 1")
    fun observeBySku(sku: String): Flow<Product?>

    @Query("SELECT * FROM products WHERE barcode = :code OR sku = :code LIMIT 1")
    suspend fun findByBarcodeOrSku(code: String): Product?

    @Query(
        """
        SELECT * FROM products
        WHERE name LIKE '%' || :query || '%'
           OR sku LIKE '%' || :query || '%'
           OR barcode LIKE '%' || :query || '%'
        ORDER BY name ASC
        """
    )
    fun searchProducts(query: String): Flow<List<Product>>

    @Query("SELECT * FROM products WHERE stock_quantity <= min_stock_level ORDER BY stock_quantity ASC, name ASC")
    fun observeLowStock(): Flow<List<Product>>

    @Query("SELECT * FROM products WHERE stock_quantity <= 0 ORDER BY name ASC")
    fun observeOutOfStock(): Flow<List<Product>>

    @Query("UPDATE products SET stock_quantity = MAX(0, stock_quantity - :quantity) WHERE id = :productId")
    suspend fun decrementStock(productId: Int, quantity: Int)

    @Query("UPDATE products SET stock_quantity = MAX(0, stock_quantity + :delta) WHERE id = :productId")
    suspend fun adjustStock(productId: Int, delta: Int)

    @Query("UPDATE products SET stock_quantity = MAX(0, :stockQuantity), min_stock_level = MAX(0, :minStockLevel) WHERE id = :productId")
    suspend fun updateStockLevel(productId: Int, stockQuantity: Int, minStockLevel: Int)
}

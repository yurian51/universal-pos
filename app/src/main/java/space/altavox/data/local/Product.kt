package space.altavox.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room database entity representing a local inventory product with id, name,
 * SKU, price, barcode, and stock levels (current stock and minimum reorder level).
 */
@Entity(
    tableName = "products",
    indices = [
        Index(value = ["barcode"]),
        Index(value = ["sku"])
    ]
)
data class Product(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val name: String,
    val sku: String = "",
    val price: Double,
    val barcode: String,
    @ColumnInfo(name = "stock_quantity")
    val stockQuantity: Int = 0,
    @ColumnInfo(name = "min_stock_level")
    val minStockLevel: Int = 5
)

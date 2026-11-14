package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room database entity representing a product item with id, name, price,
 * barcode, and stock quantity.
 */
@Entity(
    tableName = "products",
    indices = [Index(value = ["barcode"])]
)
data class Product(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val name: String,
    val price: Double,
    val barcode: String,
    @ColumnInfo(name = "stock_quantity")
    val stockQuantity: Int = 0
)

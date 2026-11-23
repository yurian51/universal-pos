package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Offline-first, tenant-scoped catalogue for non-stock services sold by a stationery shop.
 * Prices are stored in minor currency units, matching the main accounting domain.
 */
@Entity(
    tableName = "billable_services",
    indices = [
        Index(value = ["businessId", "branchId", "active"]),
        Index(value = ["businessId", "name"])
    ]
)
data class BillableServiceEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String = "",
    val name: String,
    val category: String,
    val unit: String,
    val sellingRateMinor: Long,
    val estimatedCostMinor: Long = 0L,
    val active: Boolean = true,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    @androidx.room.ColumnInfo(defaultValue = "'PENDING'") val syncStatus: String = "PENDING"
) {
    init {
        require(id.isNotBlank() && businessId.isNotBlank()) { "Service and business IDs are required" }
        require(name.isNotBlank()) { "Service name is required" }
        require(sellingRateMinor > 0L && estimatedCostMinor >= 0L) { "Selling rate must be positive and costs cannot be negative" }
        require(category in CATEGORIES) { "Unsupported service category: $category" }
        require(unit in UNITS) { "Unsupported service unit: $unit" }
    }

    companion object {
        val CATEGORIES = setOf(
            "PHOTOCOPY", "PRINTING", "SCANNING", "TYPING", "LAMINATION",
            "BINDING", "PASSPORT_PHOTO", "INTERNET", "OTHER"
        )
        val UNITS = setOf("PAGE", "COPY", "SET", "PHOTO", "MINUTE", "HOUR", "JOB")
    }
}

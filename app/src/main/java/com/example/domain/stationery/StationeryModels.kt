package com.example.domain.stationery

/**
 * Domain primitives for the Stationery & Services business vertical.
 * All monetary values are whole TZS amounts (TZS has no commonly used sub-unit).
 * Keep calculations in Long to avoid floating-point rounding.
 */
enum class StationeryCategory {
    NOTEBOOKS, WRITING, PAPER, FILES_AND_FOLDERS, SCHOOL_SUPPLIES,
    OFFICE_EQUIPMENT, ART_AND_CRAFT, BOOKS, OTHER
}

enum class ServiceCategory {
    PHOTOCOPY, PRINTING, SCANNING, TYPING, LAMINATION, BINDING,
    PASSPORT_PHOTO, INTERNET, OTHER
}

enum class ServiceUnit { PAGE, COPY, SET, PHOTO, MINUTE, HOUR, JOB }

data class StationeryProduct(
    val id: String,
    val name: String,
    val category: StationeryCategory,
    val sku: String? = null,
    val barcode: String? = null,
    val sellingPriceTzs: Long,
    val costPriceTzs: Long,
    val reorderLevel: Int = 0,
    val trackStock: Boolean = true,
    val active: Boolean = true
) {
    init {
        require(id.isNotBlank()) { "Product id is required" }
        require(name.isNotBlank()) { "Product name is required" }
        require(sellingPriceTzs >= 0 && costPriceTzs >= 0) { "Prices cannot be negative" }
        require(reorderLevel >= 0) { "Reorder level cannot be negative" }
    }
}

data class StationeryService(
    val id: String,
    val name: String,
    val category: ServiceCategory,
    val unit: ServiceUnit,
    val sellingRateTzs: Long,
    val estimatedCostPerUnitTzs: Long = 0,
    val active: Boolean = true,
    val requiresCustomerFile: Boolean = false
) {
    init {
        require(id.isNotBlank()) { "Service id is required" }
        require(name.isNotBlank()) { "Service name is required" }
        require(sellingRateTzs >= 0 && estimatedCostPerUnitTzs >= 0) {
            "Service rates and costs cannot be negative"
        }
    }
}

sealed interface StationerySaleLine {
    val description: String
    val quantity: Int
    val unitPriceTzs: Long
    val unitCostTzs: Long

    data class Product(
        val productId: String,
        override val description: String,
        override val quantity: Int,
        override val unitPriceTzs: Long,
        override val unitCostTzs: Long
    ) : StationerySaleLine

    data class Service(
        val serviceId: String,
        val unit: ServiceUnit,
        override val description: String,
        override val quantity: Int,
        override val unitPriceTzs: Long,
        override val unitCostTzs: Long
    ) : StationerySaleLine
}

data class StationerySaleTotals(
    val subtotalTzs: Long,
    val discountTzs: Long,
    val totalTzs: Long,
    val estimatedCostTzs: Long,
    val estimatedGrossProfitTzs: Long
)

object StationerySaleCalculator {
    /**
     * Calculates a mixed basket of physical goods and services.
     * Discount is a fixed TZS amount and may never exceed the subtotal.
     */
    fun calculate(lines: List<StationerySaleLine>, discountTzs: Long = 0): StationerySaleTotals {
        require(lines.isNotEmpty()) { "Add at least one product or service" }
        require(discountTzs >= 0) { "Discount cannot be negative" }

        val subtotal = lines.fold(0L) { acc, line ->
            validateLine(line)
            Math.addExact(acc, Math.multiplyExact(line.unitPriceTzs, line.quantity.toLong()))
        }
        require(discountTzs <= subtotal) { "Discount cannot exceed subtotal" }

        val cost = lines.fold(0L) { acc, line ->
            Math.addExact(acc, Math.multiplyExact(line.unitCostTzs, line.quantity.toLong()))
        }
        val total = Math.subtractExact(subtotal, discountTzs)
        return StationerySaleTotals(
            subtotalTzs = subtotal,
            discountTzs = discountTzs,
            totalTzs = total,
            estimatedCostTzs = cost,
            estimatedGrossProfitTzs = Math.subtractExact(total, cost)
        )
    }

    private fun validateLine(line: StationerySaleLine) {
        require(line.description.isNotBlank()) { "Line description is required" }
        require(line.quantity > 0) { "Quantity must be greater than zero" }
        require(line.unitPriceTzs >= 0 && line.unitCostTzs >= 0) {
            "Unit price and cost cannot be negative"
        }
    }
}

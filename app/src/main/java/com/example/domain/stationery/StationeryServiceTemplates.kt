package com.example.domain.stationery

/**
 * Default editable catalogue suggestions for a stationery shop.
 * These are templates only: each business must confirm its own rates and costs.
 */
object StationeryServiceTemplates {
    fun defaults(): List<StationeryService> = listOf(
        StationeryService("svc-photocopy-bw", "Photocopy - Black & White", ServiceCategory.PHOTOCOPY, ServiceUnit.COPY, 0),
        StationeryService("svc-photocopy-colour", "Photocopy - Colour", ServiceCategory.PHOTOCOPY, ServiceUnit.COPY, 0),
        StationeryService("svc-print-bw", "Printing - Black & White", ServiceCategory.PRINTING, ServiceUnit.PAGE, 0),
        StationeryService("svc-print-colour", "Printing - Colour", ServiceCategory.PRINTING, ServiceUnit.PAGE, 0),
        StationeryService("svc-scan", "Document Scanning", ServiceCategory.SCANNING, ServiceUnit.PAGE, 0),
        StationeryService("svc-typing", "Typing", ServiceCategory.TYPING, ServiceUnit.PAGE, 0),
        StationeryService("svc-lamination", "Lamination", ServiceCategory.LAMINATION, ServiceUnit.SET, 0),
        StationeryService("svc-binding", "Binding", ServiceCategory.BINDING, ServiceUnit.SET, 0),
        StationeryService("svc-passport-photo", "Passport Photo", ServiceCategory.PASSPORT_PHOTO, ServiceUnit.PHOTO, 0),
        StationeryService("svc-internet", "Internet / Computer Use", ServiceCategory.INTERNET, ServiceUnit.MINUTE, 0)
    )
}

/** Stock threshold helper; stock quantities remain owned by the main inventory module. */
object StationeryStockRules {
    fun isLowStock(onHand: Int, reorderLevel: Int): Boolean {
        require(onHand >= 0) { "Stock on hand cannot be negative" }
        require(reorderLevel >= 0) { "Reorder level cannot be negative" }
        return onHand <= reorderLevel
    }
}

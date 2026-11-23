package com.example.domain.finance

/**
 * Stable expense category identifiers shared by the Finance UI, expense register and reports.
 * Categories classify operating expenses only; resale goods must be recorded through inventory
 * purchases so that stock and cost of goods sold are not double-counted.
 */
object ExpenseCategoryCatalog {
    const val OFFICE_SUPPLIES = "OFFICE_SUPPLIES"
    const val RENT = "RENT"
    const val UTILITIES = "UTILITIES"
    const val WAGES = "WAGES"
    const val TRANSPORT = "TRANSPORT"
    const val MAINTENANCE = "MAINTENANCE"
    const val MARKETING = "MARKETING"
    const val OPERATIONS = "OPERATIONS"
    const val OTHER = "OTHER"

    data class Option(
        val code: String,
        private val english: String,
        private val swahili: String
    ) {
        fun label(isSwahili: Boolean): String = if (isSwahili) swahili else english
    }

    val options = listOf(
        Option(OFFICE_SUPPLIES, "Office Supplies", "Vifaa vya Ofisi"),
        Option(RENT, "Rent", "Kodi ya Pango"),
        Option(UTILITIES, "Utilities", "Umeme na Maji"),
        Option(WAGES, "Wages", "Mishahara"),
        Option(TRANSPORT, "Transport", "Usafiri"),
        Option(MAINTENANCE, "Maintenance", "Matengenezo"),
        Option(MARKETING, "Marketing", "Masoko"),
        Option(OPERATIONS, "Operations", "Uendeshaji"),
        Option(OTHER, "Other", "Nyingine")
    )

    fun isKnown(code: String): Boolean = options.any { it.code == code }

    fun displayLabel(code: String, isSwahili: Boolean): String =
        options.firstOrNull { it.code == code }?.label(isSwahili)
            ?: code.replace('_', ' ').ifBlank { if (isSwahili) "Uendeshaji" else "Operations" }
}

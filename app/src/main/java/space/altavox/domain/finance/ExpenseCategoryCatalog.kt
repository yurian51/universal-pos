package space.altavox.domain.finance

/**
 * Shared expense categories for every Universal POS business profile.
 *
 * These are operating/direct-cost classifications, not product types. The catalogue is deliberately
 * business-agnostic so retail, hospitality, professional services, manufacturing and other tenants
 * use the same Finance workflow. Goods acquired for resale remain in Purchases/Inventory.
 */
object ExpenseCategoryCatalog {
    const val OFFICE_SUPPLIES = "OFFICE_SUPPLIES"
    const val RENT = "RENT"
    const val UTILITIES = "UTILITIES"
    const val WAGES = "WAGES"
    const val TRANSPORT = "TRANSPORT"
    const val FUEL = "FUEL"
    const val DELIVERY_DISTRIBUTION = "DELIVERY_DISTRIBUTION"
    const val MAINTENANCE_REPAIRS = "MAINTENANCE_REPAIRS"
    const val EQUIPMENT_TOOLS = "EQUIPMENT_TOOLS"
    const val RAW_MATERIALS = "RAW_MATERIALS"
    const val PACKAGING = "PACKAGING"
    const val DIRECT_SERVICE_COSTS = "DIRECT_SERVICE_COSTS"
    const val MARKETING = "MARKETING"
    const val INTERNET_COMMUNICATION = "INTERNET_COMMUNICATION"
    const val INSURANCE = "INSURANCE"
    const val LICENSES_PERMITS = "LICENSES_PERMITS"
    const val BANK_CHARGES = "BANK_CHARGES"
    const val PROFESSIONAL_FEES = "PROFESSIONAL_FEES"
    const val CLEANING_SECURITY = "CLEANING_SECURITY"
    const val TAXES_DUTIES = "TAXES_DUTIES"
    const val TRAINING = "TRAINING"
    const val STAFF_WELFARE = "STAFF_WELFARE"
    const val SOFTWARE_SUBSCRIPTIONS = "SOFTWARE_SUBSCRIPTIONS"
    const val DEPRECIATION = "DEPRECIATION"
    const val OPERATIONS = "OPERATIONS"
    const val OTHER = "OTHER"

    data class Option(
        val code: String,
        private val english: String,
        private val swahili: String
    ) {
        fun label(isSwahili: Boolean): String = if (isSwahili) swahili else english
    }

    /** Ordered, shared catalogue shown in Finance for every business type. */
    val options = listOf(
        Option(DIRECT_SERVICE_COSTS, "Direct Service Costs", "Gharama za Moja kwa Moja za Huduma"),
        Option(RAW_MATERIALS, "Raw Materials", "Malighafi"),
        Option(PACKAGING, "Packaging", "Vifungashio"),
        Option(OFFICE_SUPPLIES, "Office Supplies", "Vifaa vya Ofisi"),
        Option(RENT, "Rent", "Kodi ya Pango"),
        Option(UTILITIES, "Utilities", "Umeme na Maji"),
        Option(WAGES, "Wages & Salaries", "Mishahara"),
        Option(TRANSPORT, "Transport & Travel", "Usafiri na Safari"),
        Option(FUEL, "Fuel", "Mafuta"),
        Option(DELIVERY_DISTRIBUTION, "Delivery & Distribution", "Usafirishaji na Ugawaji"),
        Option(MAINTENANCE_REPAIRS, "Maintenance & Repairs", "Matengenezo na Marekebisho"),
        Option(EQUIPMENT_TOOLS, "Equipment & Tools", "Vifaa na Zana"),
        Option(MARKETING, "Marketing & Advertising", "Masoko na Matangazo"),
        Option(INTERNET_COMMUNICATION, "Internet & Communication", "Intaneti na Mawasiliano"),
        Option(INSURANCE, "Insurance", "Bima"),
        Option(LICENSES_PERMITS, "Licences & Permits", "Leseni na Vibali"),
        Option(BANK_CHARGES, "Bank & Payment Charges", "Ada za Benki na Malipo"),
        Option(PROFESSIONAL_FEES, "Professional Fees", "Ada za Huduma za Kitaalamu"),
        Option(CLEANING_SECURITY, "Cleaning & Security", "Usafi na Ulinzi"),
        Option(TAXES_DUTIES, "Taxes & Duties", "Kodi na Ushuru"),
        Option(TRAINING, "Training", "Mafunzo"),
        Option(STAFF_WELFARE, "Staff Welfare", "Ustawi wa Wafanyakazi"),
        Option(SOFTWARE_SUBSCRIPTIONS, "Software & Subscriptions", "Programu na Usajili"),
        Option(DEPRECIATION, "Depreciation", "Upungufu wa Thamani ya Mali"),
        Option(OPERATIONS, "General Operations", "Uendeshaji wa Jumla"),
        Option(OTHER, "Other", "Nyingine")
    )

    fun isKnown(code: String): Boolean = options.any { it.code == code }

    /**
     * Persist stable category codes even when a user edits a visible English/Swahili label.
     * Unknown values remain normalized custom categories for backward compatibility.
     */
    fun normalizeCodeOrCustom(value: String): String {
        val normalized = value.trim().replace(Regex("\\s+"), " ")
        val match = options.firstOrNull { option ->
            option.code.equals(normalized, ignoreCase = true) ||
                option.label(false).equals(normalized, ignoreCase = true) ||
                option.label(true).equals(normalized, ignoreCase = true)
        }
        return match?.code ?: normalized
    }

    fun displayLabel(code: String, isSwahili: Boolean): String =
        options.firstOrNull { it.code == code }?.label(isSwahili)
            ?: code.replace('_', ' ').ifBlank { if (isSwahili) "Uendeshaji" else "Operations" }
}

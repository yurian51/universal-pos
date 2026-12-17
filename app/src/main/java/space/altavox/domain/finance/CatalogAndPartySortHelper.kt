package space.altavox.domain.finance

import space.altavox.domain.model.Customer
import space.altavox.domain.model.Product
import java.math.BigInteger
import java.util.Locale

/**
 * Sorting options for the Inventory product catalog list.
 */
enum class InventorySortOption {
    NAME_ASC,
    LOW_STOCK_FIRST,
    HIGHEST_VALUE,
    PRICE_DESC,
    PRICE_ASC;

    fun label(isSw: Boolean): String = when (this) {
        NAME_ASC -> if (isSw) "Jina A–Z" else "Name A–Z"
        LOW_STOCK_FIRST -> if (isSw) "Stoo chache" else "Low stock"
        HIGHEST_VALUE -> if (isSw) "Thamani kubwa" else "Highest value"
        PRICE_DESC -> if (isSw) "Bei juu → chini" else "Price high–low"
        PRICE_ASC -> if (isSw) "Bei chini → juu" else "Price low–high"
    }
}

/**
 * Quick filter segments for the CRM customer directory.
 */
enum class CustomerFilterOption {
    ALL,
    WITH_DEBT,
    OVER_LIMIT,
    WHOLESALE;

    fun label(isSw: Boolean): String = when (this) {
        ALL -> if (isSw) "Wote" else "All"
        WITH_DEBT -> if (isSw) "Wenye deni" else "With debt"
        OVER_LIMIT -> if (isSw) "Zaidi ya kikomo" else "Over limit"
        WHOLESALE -> if (isSw) "Wa jumla" else "Wholesale"
    }
}

/**
 * Sorting options for the CRM customer directory.
 */
enum class CustomerSortOption {
    HIGHEST_DEBT,
    NAME_ASC,
    TOP_SPENT;

    fun label(isSw: Boolean): String = when (this) {
        HIGHEST_DEBT -> if (isSw) "Deni kubwa" else "Highest debt"
        NAME_ASC -> if (isSw) "Jina A–Z" else "Name A–Z"
        TOP_SPENT -> if (isSw) "Manunuzi makubwa" else "Top spent"
    }
}

/**
 * Pure, overflow-safe filtering and sorting helpers shared across Inventory and CRM.
 */
object CatalogAndPartySortHelper {

    fun stockValuationMinor(product: Product): BigInteger {
        val qty = BigInteger.valueOf(product.stockQty.coerceAtLeast(0L))
        val unitMinor = if (product.purchasePriceMinor > 0L) {
            product.purchasePriceMinor
        } else {
            product.sellingPriceMinor.coerceAtLeast(0L)
        }
        return qty.multiply(BigInteger.valueOf(unitMinor))
    }

    fun sortProducts(products: List<Product>, option: InventorySortOption): List<Product> {
        val comparator: Comparator<Product> = when (option) {
            InventorySortOption.NAME_ASC -> compareBy<Product> { it.name.lowercase(Locale.ROOT) }
                .thenBy { it.sku.lowercase(Locale.ROOT) }
            InventorySortOption.LOW_STOCK_FIRST -> compareBy<Product> { it.stockQty }
                .thenBy { it.name.lowercase(Locale.ROOT) }
            InventorySortOption.HIGHEST_VALUE -> compareByDescending<Product> { stockValuationMinor(it) }
                .thenBy { it.name.lowercase(Locale.ROOT) }
            InventorySortOption.PRICE_DESC -> compareByDescending<Product> { it.sellingPriceMinor }
                .thenBy { it.name.lowercase(Locale.ROOT) }
            InventorySortOption.PRICE_ASC -> compareBy<Product> { it.sellingPriceMinor }
                .thenBy { it.name.lowercase(Locale.ROOT) }
        }
        return products.sortedWith(comparator)
    }

    fun matchesCustomerFilter(customer: Customer, filter: CustomerFilterOption): Boolean = when (filter) {
        CustomerFilterOption.ALL -> true
        CustomerFilterOption.WITH_DEBT -> customer.outstandingBalanceMinor > 0L
        CustomerFilterOption.OVER_LIMIT ->
            customer.creditLimitMinor > 0L && customer.outstandingBalanceMinor > customer.creditLimitMinor
        CustomerFilterOption.WHOLESALE ->
            customer.customerType.equals("WHOLESALE", ignoreCase = true) ||
                customer.priceTier.equals("WHOLESALE", ignoreCase = true)
    }

    fun countCustomersByFilter(customers: List<Customer>): Map<CustomerFilterOption, Int> =
        CustomerFilterOption.entries.associateWith { option ->
            if (option == CustomerFilterOption.ALL) {
                customers.size
            } else {
                customers.count { matchesCustomerFilter(it, option) }
            }
        }

    fun filterAndSortCustomers(
        customers: List<Customer>,
        filter: CustomerFilterOption,
        sort: CustomerSortOption
    ): List<Customer> {
        val filtered = if (filter == CustomerFilterOption.ALL) {
            customers
        } else {
            customers.filter { matchesCustomerFilter(it, filter) }
        }
        val comparator: Comparator<Customer> = when (sort) {
            CustomerSortOption.HIGHEST_DEBT -> compareByDescending<Customer> { it.outstandingBalanceMinor }
                .thenBy { it.name.lowercase(Locale.ROOT) }
            CustomerSortOption.NAME_ASC -> compareBy<Customer> { it.name.lowercase(Locale.ROOT) }
            CustomerSortOption.TOP_SPENT -> compareByDescending<Customer> { it.totalSpentMinor }
                .thenBy { it.name.lowercase(Locale.ROOT) }
        }
        return filtered.sortedWith(comparator)
    }
}

/**
 * Bounded, sanitized FIFO list for recently opened Menu Hub destinations.
 */
object RecentRoutesHelper {
    const val MAX_RECENT_ROUTES = 6
    private const val DELIMITER = "|"
    private val allowedRouteRegex = Regex("^[A-Za-z0-9_:-]{1,64}$")

    fun normalize(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        if (!allowedRouteRegex.matches(trimmed)) return ""
        if (trimmed.equals("MENU", ignoreCase = true)) return ""
        return trimmed.uppercase(Locale.ROOT)
    }

    fun parse(serialized: String): List<String> {
        if (serialized.isBlank()) return emptyList()
        return serialized
            .split(DELIMITER)
            .map(::normalize)
            .filter { it.isNotEmpty() }
            .distinct()
            .take(MAX_RECENT_ROUTES)
    }

    fun record(current: List<String>, route: String): List<String> {
        val normalized = normalize(route)
        val cleanedCurrent = current.map(::normalize).filter { it.isNotEmpty() }.distinct()
        if (normalized.isEmpty()) return cleanedCurrent.take(MAX_RECENT_ROUTES)
        return (listOf(normalized) + cleanedCurrent.filterNot { it == normalized })
            .take(MAX_RECENT_ROUTES)
    }

    fun serialize(routes: List<String>): String =
        routes
            .map(::normalize)
            .filter { it.isNotEmpty() }
            .distinct()
            .take(MAX_RECENT_ROUTES)
            .joinToString(DELIMITER)
}

/**
 * Sanitizes raw customer telephone numbers before opening the system dialer via ACTION_DIAL.
 */
object PhoneDialHelper {
    fun sanitizeForDialer(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val hasLeadingPlus = trimmed.startsWith('+')
        val digits = buildString {
            for (ch in trimmed) {
                if (ch in '0'..'9') append(ch)
            }
        }
        if (digits.length < 3 || digits.length > 20) return ""
        return if (hasLeadingPlus) "+$digits" else digits
    }
}

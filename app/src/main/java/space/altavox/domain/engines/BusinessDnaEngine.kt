package space.altavox.domain.engines

import space.altavox.domain.model.Business
import space.altavox.domain.model.IndustryProfile
import space.altavox.domain.model.Product
import space.altavox.domain.model.ProductionBom

/**
 * Engine 04: Universal Business DNA.
 * Resolves multi-industry profiles simultaneously enabled on a tenant and drives
 * industry-specific workflows (Fashion attributes, Electronics serial/warranty,
 * Hardware UOMs, Restaurant KDS, Pharmacy Rx/FEFO, Manufacturing BOM costing).
 */
object BusinessDnaEngine {

    fun findMatchingProfile(businessType: String): IndustryProfile? {
        val trimmed = businessType.trim()
        if (trimmed.isBlank()) return null
        val lower = trimmed.lowercase()
        if (lower.contains("stationery") || lower.contains("stationary")) {
            return if (
                lower.contains("service") ||
                lower.contains("print") ||
                lower.contains("photocopy") ||
                lower.contains("binding") ||
                lower.contains("secretarial")
            ) {
                IndustryProfile.STATIONERY_AND_SERVICES
            } else {
                IndustryProfile.STATIONERY
            }
        }
        return IndustryProfile.entries.firstOrNull {
            trimmed.equals(it.displayName, ignoreCase = true) ||
                trimmed.equals(it.name, ignoreCase = true)
        } ?: IndustryProfile.entries
            .sortedByDescending { it.displayName.length }
            .firstOrNull {
                trimmed.contains(it.name.replace("_", " "), ignoreCase = true) ||
                    trimmed.contains(it.name, ignoreCase = true) ||
                    trimmed.contains(it.displayName.substringBefore(" "), ignoreCase = true)
            }
    }

    fun activeProfiles(business: Business?): Set<IndustryProfile> {
        if (business == null) return setOf(IndustryProfile.RETAIL)
        val parsed = business.industryProfiles.mapNotNull { key ->
            IndustryProfile.entries.firstOrNull { it.name.equals(key, ignoreCase = true) }
        }.toMutableSet()

        if (business.enableRestaurantModule) parsed.add(IndustryProfile.RESTAURANT)
        if (business.enablePharmacyModule) parsed.add(IndustryProfile.PHARMACY)
        findMatchingProfile(business.businessType)?.let { parsed.add(it) }

        if (parsed.isEmpty()) parsed.add(IndustryProfile.RETAIL)
        return parsed
    }

    fun supportsTablesAndKds(profiles: Set<IndustryProfile>): Boolean =
        profiles.contains(IndustryProfile.RESTAURANT) || profiles.contains(IndustryProfile.HOSPITALITY)

    fun supportsRxAndExpiry(profiles: Set<IndustryProfile>): Boolean =
        profiles.contains(IndustryProfile.PHARMACY) ||
            profiles.contains(IndustryProfile.HEALTHCARE) ||
            profiles.contains(IndustryProfile.SUPERMARKET)

    fun supportsFashionMatrix(profiles: Set<IndustryProfile>): Boolean =
        profiles.contains(IndustryProfile.FASHION)

    fun supportsSerialAndWarranty(profiles: Set<IndustryProfile>): Boolean =
        profiles.contains(IndustryProfile.ELECTRONICS) || profiles.contains(IndustryProfile.HARDWARE)

    fun supportsManufacturingBoms(profiles: Set<IndustryProfile>): Boolean =
        profiles.contains(IndustryProfile.MANUFACTURING) || profiles.contains(IndustryProfile.RESTAURANT)

    fun supportsStationeryAndServices(profiles: Set<IndustryProfile>): Boolean =
        profiles.contains(IndustryProfile.STATIONERY) ||
            profiles.contains(IndustryProfile.STATIONERY_AND_SERVICES) ||
            profiles.contains(IndustryProfile.SERVICES)

    fun supportsAgriculture(profiles: Set<IndustryProfile>): Boolean =
        profiles.contains(IndustryProfile.AGRICULTURE)

    fun computeBomBatchCostMinor(
        bom: ProductionBom,
        productsById: Map<String, Product>,
        batchCount: Long = 1L
    ): Long {
        val singleBatchCost = bom.components.sumOf { comp ->
            val pid = comp["productId"]?.toString().orEmpty()
            val qtyReq = (comp["qtyRequired"] as? Number)?.toLong() ?: 1L
            val catalogCost = productsById[pid]?.purchasePriceMinor
                ?: ((comp["unitCostMinor"] as? Number)?.toLong() ?: 0L)
            qtyReq * catalogCost
        }
        return singleBatchCost * batchCount.coerceAtLeast(1L)
    }
}

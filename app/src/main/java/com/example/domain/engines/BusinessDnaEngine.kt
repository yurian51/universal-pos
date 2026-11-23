package com.example.domain.engines

import com.example.domain.model.Business
import com.example.domain.model.IndustryProfile
import com.example.domain.model.Product
import com.example.domain.model.ProductionBom

/**
 * Engine 04: Universal Business DNA.
 * Resolves multi-industry profiles simultaneously enabled on a tenant and drives
 * industry-specific workflows (Fashion attributes, Electronics serial/warranty,
 * Hardware UOMs, Restaurant KDS, Pharmacy Rx/FEFO, Manufacturing BOM costing).
 */
object BusinessDnaEngine {

    fun activeProfiles(business: Business?): Set<IndustryProfile> {
        if (business == null) return setOf(IndustryProfile.RETAIL)
        val parsed = business.industryProfiles.mapNotNull { key ->
            IndustryProfile.entries.firstOrNull { it.name.equals(key, ignoreCase = true) }
        }.toMutableSet()

        if (business.enableRestaurantModule) parsed.add(IndustryProfile.RESTAURANT)
        if (business.enablePharmacyModule) parsed.add(IndustryProfile.PHARMACY)
        IndustryProfile.entries.firstOrNull {
            business.businessType.contains(it.name, ignoreCase = true) ||
                business.businessType.contains(it.displayName.substringBefore(" "), ignoreCase = true)
        }?.let { parsed.add(it) }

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

    fun supportsStationeryServices(profiles: Set<IndustryProfile>): Boolean =
        profiles.contains(IndustryProfile.STATIONERY_SERVICES)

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

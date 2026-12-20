package space.altavox.domain.model

/**
 * Stable feature keys for industry-aware UI/domain gating.
 * These describe capabilities, not staff permissions; RBAC must still authorize each action.
 */
enum class IndustryCapability {
    CORE_POS, INVENTORY, CUSTOMER_CREDIT, PURCHASES, SUPPLIERS, REPORTING,
    BARCODE_CHECKOUT, BULK_PRICING, WEIGHTED_ITEMS, EXPIRY_FEFO,
    TABLES_AND_KDS, ROOM_TABS, SERVICE_CHARGES, PRESCRIPTION_WORKFLOW,
    PATIENT_RECORDS, QUOTATIONS, CUT_LENGTH_UNITS, DELIVERY_DISPATCH,
    SIZE_COLOR_MATRIX, EXCHANGES, SERIAL_IMEI, WARRANTY,
    BOM_PRODUCTION, RAW_MATERIALS, VAN_STOCK, FIELD_SALES,
    WAREHOUSE_BINS, TRANSFER_MANIFESTS, PAPER_REAM_TRACKING,
    PRINT_COPY_JOBS, BINDING_FINISHING, SERVICE_ORDERS,
    APPOINTMENTS, TIME_BILLING, ONLINE_CATALOG, CHANNEL_SYNC,
    HARVEST_LOTS, SEASONAL_INPUTS, FARM_TRACEABILITY
}

/**
 * Resolves profile capabilities deterministically. Multi-industry businesses receive
 * the union of capabilities, while a missing profile falls back to General Retail.
 * Capability presence never grants permissions or bypasses licensing/security checks.
 */
object IndustryCapabilityResolver {
    private val core = setOf(
        IndustryCapability.CORE_POS,
        IndustryCapability.INVENTORY,
        IndustryCapability.CUSTOMER_CREDIT,
        IndustryCapability.PURCHASES,
        IndustryCapability.SUPPLIERS,
        IndustryCapability.REPORTING
    )

    private val byProfile: Map<IndustryProfile, Set<IndustryCapability>> = mapOf(
        IndustryProfile.RETAIL to setOf(IndustryCapability.BARCODE_CHECKOUT),
        IndustryProfile.SUPERMARKET to setOf(IndustryCapability.BARCODE_CHECKOUT, IndustryCapability.WEIGHTED_ITEMS, IndustryCapability.EXPIRY_FEFO),
        IndustryProfile.WHOLESALE to setOf(IndustryCapability.BULK_PRICING),
        IndustryProfile.RESTAURANT to setOf(IndustryCapability.TABLES_AND_KDS, IndustryCapability.BOM_PRODUCTION, IndustryCapability.RAW_MATERIALS),
        IndustryProfile.HOSPITALITY to setOf(IndustryCapability.TABLES_AND_KDS, IndustryCapability.ROOM_TABS, IndustryCapability.SERVICE_CHARGES),
        IndustryProfile.PHARMACY to setOf(IndustryCapability.PRESCRIPTION_WORKFLOW, IndustryCapability.EXPIRY_FEFO),
        IndustryProfile.HEALTHCARE to setOf(IndustryCapability.PATIENT_RECORDS, IndustryCapability.APPOINTMENTS, IndustryCapability.EXPIRY_FEFO),
        IndustryProfile.HARDWARE to setOf(IndustryCapability.CUT_LENGTH_UNITS, IndustryCapability.QUOTATIONS, IndustryCapability.DELIVERY_DISPATCH, IndustryCapability.SERIAL_IMEI, IndustryCapability.WARRANTY),
        IndustryProfile.FASHION to setOf(IndustryCapability.SIZE_COLOR_MATRIX, IndustryCapability.EXCHANGES),
        IndustryProfile.ELECTRONICS to setOf(IndustryCapability.SERIAL_IMEI, IndustryCapability.WARRANTY, IndustryCapability.SERVICE_ORDERS),
        IndustryProfile.MANUFACTURING to setOf(IndustryCapability.BOM_PRODUCTION, IndustryCapability.RAW_MATERIALS),
        IndustryProfile.DISTRIBUTION to setOf(IndustryCapability.VAN_STOCK, IndustryCapability.FIELD_SALES, IndustryCapability.BULK_PRICING, IndustryCapability.DELIVERY_DISPATCH),
        IndustryProfile.LOGISTICS to setOf(IndustryCapability.WAREHOUSE_BINS, IndustryCapability.TRANSFER_MANIFESTS, IndustryCapability.DELIVERY_DISPATCH),
        IndustryProfile.STATIONERY to setOf(IndustryCapability.PAPER_REAM_TRACKING, IndustryCapability.BULK_PRICING),
        IndustryProfile.STATIONERY_AND_SERVICES to setOf(IndustryCapability.PAPER_REAM_TRACKING, IndustryCapability.PRINT_COPY_JOBS, IndustryCapability.BINDING_FINISHING, IndustryCapability.SERVICE_ORDERS),
        IndustryProfile.SERVICES to setOf(IndustryCapability.SERVICE_ORDERS, IndustryCapability.APPOINTMENTS, IndustryCapability.TIME_BILLING, IndustryCapability.QUOTATIONS),
        IndustryProfile.ECOMMERCE to setOf(IndustryCapability.ONLINE_CATALOG, IndustryCapability.CHANNEL_SYNC, IndustryCapability.DELIVERY_DISPATCH),
        IndustryProfile.AGRICULTURE to setOf(IndustryCapability.HARVEST_LOTS, IndustryCapability.SEASONAL_INPUTS, IndustryCapability.FARM_TRACEABILITY, IndustryCapability.WEIGHTED_ITEMS, IndustryCapability.EXPIRY_FEFO)
    )

    fun resolve(profiles: Set<IndustryProfile>): Set<IndustryCapability> {
        val effectiveProfiles = profiles.ifEmpty { setOf(IndustryProfile.RETAIL) }
        return core + effectiveProfiles.flatMap { byProfile[it].orEmpty() }
    }

    fun supports(profiles: Set<IndustryProfile>, capability: IndustryCapability): Boolean =
        capability in resolve(profiles)

    fun capabilitiesFor(profile: IndustryProfile): Set<IndustryCapability> =
        core + byProfile[profile].orEmpty()

    fun resolveForBusiness(business: Business?): Set<IndustryCapability> =
        resolve(space.altavox.domain.engines.BusinessDnaEngine.activeProfiles(business))

    fun supports(business: Business?, capability: IndustryCapability): Boolean =
        capability in resolveForBusiness(business)
}

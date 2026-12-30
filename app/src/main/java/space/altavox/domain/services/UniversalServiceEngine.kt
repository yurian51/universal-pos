package space.altavox.domain.services

/** Canonical service definition. Master defaults are suggestions, never tenant prices. */
enum class ServiceRevenueType { SERVICE, PRODUCT, MIXED }
enum class ServiceBillingCycle { ONE_TIME, WEEKLY, MONTHLY, YEARLY }
enum class ServiceLifecycle { ACTIVE, INACTIVE, ARCHIVED }

data class UniversalServiceDefinition(
    val id: String,
    val sku: String,
    val name: String,
    val categoryId: String,
    val description: String,
    val unit: String,
    val revenueType: ServiceRevenueType = ServiceRevenueType.SERVICE,
    val requiresBooking: Boolean = false,
    val requiresJobCard: Boolean = true,
    val requiresContract: Boolean = false,
    val warrantyDays: Int = 0,
    val billingCycle: ServiceBillingCycle = ServiceBillingCycle.ONE_TIME,
    val lifecycle: ServiceLifecycle = ServiceLifecycle.ACTIVE,
    val masterSuggestedPriceMinor: Long? = null
) {
    init {
        require(id.isNotBlank() && sku.isNotBlank() && name.isNotBlank() && categoryId.isNotBlank())
        require(unit.isNotBlank() && description.isNotBlank())
        require(warrantyDays >= 0)
        require(masterSuggestedPriceMinor == null || masterSuggestedPriceMinor >= 0L)
    }
}

/** Tenant-owned service configuration; tenant price and lifecycle override master defaults. */
data class TenantService(
    val tenantId: String,
    val branchIds: Set<String>,
    val definition: UniversalServiceDefinition,
    val sellingPriceMinor: Long,
    val directCostMinor: Long = 0L,
    val enabled: Boolean = true,
    val custom: Boolean = false,
    val staffIds: Set<String> = emptySet(),
    val materialProductIds: Set<String> = emptySet()
) {
    init {
        require(tenantId.isNotBlank() && branchIds.none { it.isBlank() })
        require(sellingPriceMinor >= 0L && directCostMinor >= 0L)
        require(!custom || definition.id.startsWith("CUSTOM:")) {
            "Tenant-created services must use a CUSTOM: service ID."
        }
    }
}

data class ServiceBundleLine(val serviceId: String, val quantity: Long) {
    init { require(serviceId.isNotBlank() && quantity > 0L) }
}
data class ServiceBundle(
    val id: String,
    val tenantId: String,
    val name: String,
    val lines: List<ServiceBundleLine>,
    val bundlePriceMinor: Long,
    val active: Boolean = true
) {
    init {
        require(id.isNotBlank() && tenantId.isNotBlank() && name.isNotBlank())
        require(lines.isNotEmpty() && lines.map { it.serviceId }.distinct().size == lines.size)
        require(bundlePriceMinor >= 0L)
    }
}

data class ServiceCommissionRule(
    val serviceId: String,
    val businessBasisPoints: Int,
    val providerBasisPoints: Int,
    val platformBasisPoints: Int = 0
) {
    init {
        require(serviceId.isNotBlank())
        require(businessBasisPoints >= 0 && providerBasisPoints >= 0 && platformBasisPoints >= 0)
        require(businessBasisPoints + providerBasisPoints + platformBasisPoints == 10_000) {
            "Commission shares must total exactly 100%."
        }
    }
}
data class ServiceCommissionSplit(
    val businessAmountMinor: Long,
    val providerAmountMinor: Long,
    val platformAmountMinor: Long
)

object UniversalServiceEngine {
    fun enableForTenant(
        tenantId: String,
        branches: Set<String>,
        definition: UniversalServiceDefinition,
        tenantPriceMinor: Long,
        directCostMinor: Long = 0L,
        staffIds: Set<String> = emptySet(),
        materialProductIds: Set<String> = emptySet()
    ): TenantService = TenantService(tenantId, branches, definition, tenantPriceMinor,
        directCostMinor, enabled = true, custom = false, staffIds = staffIds,
        materialProductIds = materialProductIds)

    fun createCustomService(
        tenantId: String,
        branches: Set<String>,
        id: String,
        sku: String,
        name: String,
        categoryId: String,
        description: String,
        unit: String,
        sellingPriceMinor: Long,
        directCostMinor: Long = 0L,
        requiresBooking: Boolean = false,
        requiresJobCard: Boolean = true,
        requiresContract: Boolean = false,
        billingCycle: ServiceBillingCycle = ServiceBillingCycle.ONE_TIME
    ): TenantService {
        val definition = UniversalServiceDefinition(id = "CUSTOM:$id", sku = sku, name = name,
            categoryId = categoryId, description = description, unit = unit,
            requiresBooking = requiresBooking, requiresJobCard = requiresJobCard,
            requiresContract = requiresContract, billingCycle = billingCycle)
        return TenantService(tenantId, branches, definition, sellingPriceMinor,
            directCostMinor, custom = true)
    }

    fun validateSale(tenantService: TenantService, tenantId: String, branchId: String) {
        require(tenantService.tenantId == tenantId) { "Service belongs to another tenant." }
        require(tenantService.enabled && tenantService.definition.lifecycle == ServiceLifecycle.ACTIVE) {
            "Service is not available for sale."
        }
        require(branchId in tenantService.branchIds) { "Service is not enabled for this branch." }
    }

    fun calculateBundlePrice(bundle: ServiceBundle, tenantServices: List<TenantService>): Long {
        require(bundle.active)
        val byId = tenantServices.associateBy { it.definition.id }
        return bundle.lines.fold(0L) { total, line ->
            val service = byId[line.serviceId] ?: throw IllegalArgumentException("Bundle service is not configured.")
            require(service.tenantId == bundle.tenantId && service.enabled)
            Math.addExact(total, Math.multiplyExact(service.sellingPriceMinor, line.quantity))
        }.let { require(bundle.bundlePriceMinor <= it) { "Bundle price cannot exceed the sum of component prices." }; bundle.bundlePriceMinor }
    }

    fun splitCommission(amountMinor: Long, rule: ServiceCommissionRule): ServiceCommissionSplit {
        require(amountMinor >= 0L)
        val total = java.math.BigDecimal.valueOf(amountMinor)
        fun share(points: Int) = total.multiply(java.math.BigDecimal.valueOf(points.toLong()))
            .divide(java.math.BigDecimal.valueOf(10_000L), 0, java.math.RoundingMode.DOWN).longValueExact()
        val business = share(rule.businessBasisPoints)
        val provider = share(rule.providerBasisPoints)
        val platform = Math.subtractExact(amountMinor, Math.addExact(business, provider))
        require(platform >= 0L)
        return ServiceCommissionSplit(business, provider, platform)
    }
}

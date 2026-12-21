package space.altavox.domain.v2

import java.math.BigDecimal
import java.math.RoundingMode

enum class SellerOnboardingStatus {
    PENDING_KYC,
    PENDING_REVIEW,
    ACTIVE,
    SUSPENDED
}

data class MarketplaceVendorListing(
    val listingId: String,
    val sellerTenantId: String,
    val sellerStatus: SellerOnboardingStatus,
    val sku: String,
    val unitPriceMinor: Long,
    val availableQty: Long
)

data class MarketplaceCommissionBreakdown(
    val grossAmountMinor: Long,
    val commissionRateBps: Long,
    val commissionMinor: Long,
    val netSellerPayoutMinor: Long
)

data class B2bOrderAllocationResult(
    val buyerTenantId: String,
    val sellerTenantId: String,
    val listingId: String,
    val orderedQty: Long,
    val settlement: MarketplaceCommissionBreakdown
)

/**
 * Phase 9: Universal Commerce Marketplace (B2B ordering, multi-vendor commission math,
 * seller onboarding gate, and strict cross-tenant isolation enforcement).
 */
object CommerceMarketplaceEngine {

    fun assertTenantOwnership(requestTenantId: String, recordTenantId: String): Result<Unit> {
        if (requestTenantId.isBlank() || recordTenantId.isBlank() || requestTenantId != recordTenantId) {
            return Result.failure(SecurityException("Cross-tenant marketplace access denied."))
        }
        return Result.success(Unit)
    }

    fun calculateCommission(
        grossAmountMinor: Long,
        commissionRateBps: Long
    ): MarketplaceCommissionBreakdown {
        val safeGross = grossAmountMinor.coerceAtLeast(0L)
        val safeBps = commissionRateBps.coerceIn(0L, 5_000L) // cap at 50%
        val commission = BigDecimal.valueOf(safeGross)
            .multiply(BigDecimal.valueOf(safeBps))
            .divide(BigDecimal.valueOf(10_000L), 0, RoundingMode.HALF_UP)
            .toLong()
        return MarketplaceCommissionBreakdown(
            grossAmountMinor = safeGross,
            commissionRateBps = safeBps,
            commissionMinor = commission,
            netSellerPayoutMinor = (safeGross - commission).coerceAtLeast(0L)
        )
    }

    fun allocateB2bOrder(
        buyerTenantId: String,
        listing: MarketplaceVendorListing,
        requestedQty: Long,
        commissionRateBps: Long
    ): Result<B2bOrderAllocationResult> {
        if (buyerTenantId.isBlank()) {
            return Result.failure(IllegalArgumentException("Buyer tenant ID is required."))
        }
        if (listing.sellerStatus != SellerOnboardingStatus.ACTIVE) {
            return Result.failure(IllegalStateException("Seller ${listing.sellerTenantId} is not ACTIVE (${listing.sellerStatus})."))
        }
        if (requestedQty <= 0L) {
            return Result.failure(IllegalArgumentException("Order quantity must be positive."))
        }
        if (requestedQty > listing.availableQty) {
            return Result.failure(IllegalStateException("Insufficient vendor stock (${listing.availableQty} available)."))
        }
        val gross = Math.multiplyExact(requestedQty, listing.unitPriceMinor.coerceAtLeast(0L))
        return Result.success(
            B2bOrderAllocationResult(
                buyerTenantId = buyerTenantId,
                sellerTenantId = listing.sellerTenantId,
                listingId = listing.listingId,
                orderedQty = requestedQty,
                settlement = calculateCommission(gross, commissionRateBps)
            )
        )
    }
}

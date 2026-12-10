package space.altavox.domain.erp

import space.altavox.domain.finance.AccountingEngine
import space.altavox.domain.finance.BuiltJournalPayload
import space.altavox.domain.finance.JournalLineInput
import kotlin.math.min

data class AssetDepreciationComputation(
    val assetId: String,
    val assetName: String,
    val depreciationMinor: Long,
    val newAccumulatedMinor: Long,
    val newNetBookValueMinor: Long
)

object FixedAssetEngine {

    private fun safeSubtract(a: Long, b: Long): Long = try {
        Math.subtractExact(a, b)
    } catch (_: ArithmeticException) {
        throw IllegalArgumentException("Fixed asset amount exceeds the supported 64-bit range.")
    }

    private fun safeAdd(a: Long, b: Long): Long = try {
        Math.addExact(a, b)
    } catch (_: ArithmeticException) {
        throw IllegalArgumentException("Accumulated depreciation exceeds the supported 64-bit range.")
    }

    private fun divideRoundHalfUp(numerator: Long, denominator: Long): Long {
        require(denominator > 0L) { "Division denominator must be positive." }
        val sign = if (numerator >= 0L) 1L else -1L
        val quotient = kotlin.math.abs(numerator) / denominator
        val remainder = kotlin.math.abs(numerator) % denominator
        val rounded = if (remainder * 2L >= denominator) quotient + 1L else quotient
        return sign * rounded
    }

    fun computeMonthlyDepreciation(asset: FixedAssetRecord): AssetDepreciationComputation {
        val currentNbv = safeSubtract(asset.purchaseCostMinor.coerceAtLeast(0L), asset.accumulatedDepreciationMinor.coerceAtLeast(0L)).coerceAtLeast(0L)
        val depreciableRemaining = safeSubtract(currentNbv, asset.salvageValueMinor.coerceAtLeast(0L)).coerceAtLeast(0L)
        if (asset.status == "DISPOSED" || depreciableRemaining <= 0L) {
            return AssetDepreciationComputation(
                assetId = asset.id,
                assetName = asset.name,
                depreciationMinor = 0L,
                newAccumulatedMinor = asset.accumulatedDepreciationMinor,
                newNetBookValueMinor = currentNbv
            )
        }

        val rawMonthly = when (asset.method.uppercase()) {
            "REDUCING_BALANCE" -> {
                val rateBps = asset.annualRateBps.coerceIn(100L, 10_000L)
                divideRoundHalfUp(Math.multiplyExact(currentNbv, rateBps.coerceIn(100L, 10_000L)), 120_000L)
            }
            else -> {
                val totalDepreciable = safeSubtract(asset.purchaseCostMinor.coerceAtLeast(0L), asset.salvageValueMinor.coerceAtLeast(0L)).coerceAtLeast(0L)
                val months = asset.usefulLifeMonths.coerceAtLeast(1L)
                divideRoundHalfUp(totalDepreciable, months)
            }
        }.coerceAtLeast(1L)

        val applied = min(rawMonthly, depreciableRemaining)
        val nextAccum = safeAdd(asset.accumulatedDepreciationMinor.coerceAtLeast(0L), applied)
        val nextNbv = safeSubtract(asset.purchaseCostMinor.coerceAtLeast(0L), nextAccum).coerceAtLeast(0L)

        return AssetDepreciationComputation(
            assetId = asset.id,
            assetName = asset.name,
            depreciationMinor = applied,
            newAccumulatedMinor = nextAccum,
            newNetBookValueMinor = nextNbv
        )
    }

    fun buildDepreciationJournal(
        runRefId: String,
        periodLabel: String,
        assetCount: Int,
        totalDepreciationMinor: Long
    ): BuiltJournalPayload = AccountingEngine.buildValidatedJournal(
        entryNumber = "DEP-${runRefId.takeLast(8).uppercase()}",
        sourceType = "ADJUSTMENT",
        sourceId = runRefId,
        description = "Fixed asset depreciation $periodLabel ($assetCount assets)",
        rawLines = listOf(
            JournalLineInput("6300", "Depreciation Expense", debitMinor = totalDepreciationMinor),
            JournalLineInput("1590", "Accumulated Depreciation", creditMinor = totalDepreciationMinor)
        )
    )
}

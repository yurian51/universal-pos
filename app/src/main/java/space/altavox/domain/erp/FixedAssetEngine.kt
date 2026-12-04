package space.altavox.domain.erp

import space.altavox.domain.finance.AccountingEngine
import space.altavox.domain.finance.BuiltJournalPayload
import space.altavox.domain.finance.JournalLineInput
import kotlin.math.min
import kotlin.math.roundToLong

data class AssetDepreciationComputation(
    val assetId: String,
    val assetName: String,
    val depreciationMinor: Long,
    val newAccumulatedMinor: Long,
    val newNetBookValueMinor: Long
)

object FixedAssetEngine {

    fun computeMonthlyDepreciation(asset: FixedAssetRecord): AssetDepreciationComputation {
        val currentNbv = (asset.purchaseCostMinor - asset.accumulatedDepreciationMinor)
            .coerceAtLeast(0L)
        val depreciableRemaining = (currentNbv - asset.salvageValueMinor).coerceAtLeast(0L)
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
                ((currentNbv.toDouble() * (rateBps.toDouble() / 10_000.0)) / 12.0).roundToLong()
            }
            else -> {
                val totalDepreciable = (asset.purchaseCostMinor - asset.salvageValueMinor).coerceAtLeast(0L)
                val months = asset.usefulLifeMonths.coerceAtLeast(1L)
                (totalDepreciable.toDouble() / months.toDouble()).roundToLong()
            }
        }.coerceAtLeast(1L)

        val applied = min(rawMonthly, depreciableRemaining)
        val nextAccum = asset.accumulatedDepreciationMinor + applied
        val nextNbv = (asset.purchaseCostMinor - nextAccum).coerceAtLeast(0L)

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

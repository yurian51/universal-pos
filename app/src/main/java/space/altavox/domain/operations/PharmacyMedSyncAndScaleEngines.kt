package space.altavox.domain.operations

// ---------------------------------------------------------------------------
// UNQ-10: Pharmacy Medication Sync (Med Sync) & Bilingual Counseling Helper
// ---------------------------------------------------------------------------

data class PrescriptionSchedule(
    val rxId: String,
    val medicationName: String,
    val daysRemaining: Int,
    val cycleDays: Int = 30
)

data class MedSyncItemPlan(
    val rxId: String,
    val medicationName: String,
    val shortFillDaysNeeded: Int,
    val nextFullRefillEpochDay: Long
)

data class MedSyncPlan(
    val targetSyncEpochDay: Long,
    val items: List<MedSyncItemPlan>,
    val counselingChecklistEn: List<String>,
    val counselingChecklistSw: List<String>,
    val disclaimer: String
)

object MedSyncEngine {
    /**
     * Aligns multiple repeat prescriptions onto a single pickup day using deterministic day-offset
     * arithmetic. Operational scheduling helper only — never replaces pharmacist clinical review.
     */
    fun buildSyncPlan(
        prescriptions: List<PrescriptionSchedule>,
        todayEpochDay: Long,
        targetSyncOffsetDays: Int = 30
    ): MedSyncPlan {
        val safeOffset = targetSyncOffsetDays.coerceIn(7, 90)
        val anchorDay = todayEpochDay + safeOffset
        val plans = prescriptions.map { rx ->
            val rem = rx.daysRemaining.coerceAtLeast(0)
            val cycle = rx.cycleDays.coerceAtLeast(1)
            val gapToAnchor = (safeOffset - rem).coerceAtLeast(0)
            val shortFill = gapToAnchor % cycle
            MedSyncItemPlan(
                rxId = rx.rxId,
                medicationName = rx.medicationName,
                shortFillDaysNeeded = shortFill,
                nextFullRefillEpochDay = anchorDay
            )
        }
        return MedSyncPlan(
            targetSyncEpochDay = anchorDay,
            items = plans,
            counselingChecklistEn = listOf(
                "Confirm dosage frequency & duration with patient",
                "Review food/drink timing instructions",
                "Check patient allergies & concurrent medications (pharmacist review)",
                "Confirm next synchronized pickup date"
            ),
            counselingChecklistSw = listOf(
                "Thibitisha kipimo, muda na idadi ya siku za dawa",
                "Eleza kama inanywewa kabla au baada ya chakula",
                "Kagua mzio (allergy) na dawa nyingine anazotumia (ukaguzi wa mfamasia)",
                "Thibitisha tarehe moja ya kuchukua dawa zote pamoja"
            ),
            disclaimer = "Scheduling aid only. Requires licensed pharmacist clinical verification."
        )
    }
}

// ---------------------------------------------------------------------------
// UNQ-02 (TZ Scale Subset): Variable-Weight / Price-Embedded EAN-13 Parser
// ---------------------------------------------------------------------------

enum class ScaleBarcodeMode { WEIGHT_GRAMS, PRICE_MINOR, UNKNOWN }

data class ScaleBarcodeResult(
    val rawBarcode: String,
    val prefix: String,
    val pluCode: String,
    val mode: ScaleBarcodeMode,
    val embeddedValue: Long,
    val checksumValid: Boolean
)

object ScaleBarcodeParser {
    /**
     * Parses standard GS1 variable-measure EAN-13 barcodes (prefix 20..29) used by supermarket
     * weighing scales (meat, produce, bulk dry goods):
     *   [20-29][5-digit PLU][5-digit weight-in-grams or price][1-digit Mod-10 check]
     */
    fun parse(
        rawBarcode: String,
        pricePrefixes: Set<String> = setOf("20", "21", "22"),
        weightPrefixes: Set<String> = setOf("23", "24", "25", "26", "27", "28", "29")
    ): ScaleBarcodeResult? {
        val code = rawBarcode.trim()
        if (code.length != 13 || !code.all(Char::isDigit)) return null
        val prefix = code.substring(0, 2)
        if (prefix !in pricePrefixes && prefix !in weightPrefixes) return null

        val plu = code.substring(2, 7)
        val embedded = code.substring(7, 12).toLongOrNull() ?: return null
        val checksumOk = verifyEan13Checksum(code)
        val mode = when {
            prefix in weightPrefixes -> ScaleBarcodeMode.WEIGHT_GRAMS
            prefix in pricePrefixes -> ScaleBarcodeMode.PRICE_MINOR
            else -> ScaleBarcodeMode.UNKNOWN
        }
        return ScaleBarcodeResult(
            rawBarcode = code,
            prefix = prefix,
            pluCode = plu,
            mode = mode,
            embeddedValue = embedded,
            checksumValid = checksumOk
        )
    }

    /** Exact GS1 EAN-13 Mod-10 check-digit validation. */
    fun verifyEan13Checksum(code: String): Boolean {
        if (code.length != 13 || !code.all(Char::isDigit)) return false
        var sum = 0
        for (i in 0 until 12) {
            val digit = code[i] - '0'
            sum += if (i % 2 == 0) digit else digit * 3
        }
        val expected = (10 - (sum % 10)) % 10
        return expected == (code[12] - '0')
    }

    /** Helper to compute a valid EAN-13 check digit for 12-digit payloads. */
    fun computeCheckDigit(first12: String): Int {
        require(first12.length == 12 && first12.all(Char::isDigit)) { "Requires exactly 12 digits." }
        var sum = 0
        for (i in 0 until 12) {
            val digit = first12[i] - '0'
            sum += if (i % 2 == 0) digit else digit * 3
        }
        return (10 - (sum % 10)) % 10
    }
}

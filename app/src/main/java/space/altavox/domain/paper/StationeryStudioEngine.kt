package space.altavox.domain.paper

import space.altavox.data.local.PaperLotEntity
import space.altavox.data.local.PaperProductEntity
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.AppBrand
import space.altavox.domain.model.Product
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode

enum class StationeryJobType(
    val titleEn: String,
    val titleSw: String,
    val category: String,
    val defaultUnit: String,
    val isPrintConsuming: Boolean
) {
    PHOTOCOPY("Photocopy Batch", "Nakala (Photocopy)", "Photocopy", "Copy", true),
    BW_PRINT("Black & White Print", "Uchapaji Mweusi", "Printing", "Page", true),
    COLOUR_PRINT("Full Colour Print", "Uchapaji wa Rangi", "Printing", "Page", true),
    BOOKLET_IMPOSITION("Booklet Signature (4-up)", "Kijitabu (4-up)", "Binding & Finishing", "Book", true),
    THESIS_BINDING("Thesis & Dissertation Bind", "Kujaladia Tasnifu (Thesis)", "Binding & Finishing", "Book", true),
    LAMINATION_BATCH("Thermal Lamination", "Lamination", "Finishing", "Piece", false),
    NCR_SERIAL_BOOK("NCR Serial Book Run", "Vitabu vya NCR (Namba)", "NCR & Business Forms", "Book", true),
    ID_CARD_BATCH("PVC / Smart ID Batch", "Vitambulisho vya PVC", "Card & Stamp Services", "Card", false),
    LARGE_FORMAT_BANNER("Large Format / CAD Plot", "Ramani / Bango Kubwa", "Large Format Printing", "Piece", false)
}

enum class BindingStyleRecommendation(
    val titleEn: String,
    val titleSw: String
) {
    SADDLE_STITCH("Saddle-Stitch / Stapled Booklet", "Kushona kwa Pini (Saddle-Stitch)"),
    SPIRAL_COIL("Spiral / Wire-O Coil", "Spriali / Wire-O"),
    COMB_OR_VELO("Plastic Comb / Thermal Strip", "Comb ya Plastiki / Thermal"),
    HARDCOVER_GOLD_FOIL("Hardcover Gold-Embossed Thesis", "Jalada Gumu & Dhahabu (Thesis)")
}

data class StationeryQuoteInput(
    val jobType: StationeryJobType,
    val originalPages: Long,
    val copyCount: Long,
    val printSides: PrintSides,
    val pagesPerSheet: Int = 1,
    val wastedSheets: Long = 0L,
    val includeCoverSheet: Boolean = false,
    val finishingUnitCostMinor: Long = 0L,
    val chargePerImpressionOrUnitMinor: Long = 0L,
    /** Ink/toner and other consumables consumed per billable impression/unit. */
    val consumablesCostPerBillableUnitMinor: Long = 0L,
    /** Machine wear, maintenance and electricity allocation per billable unit. */
    val machineCostPerBillableUnitMinor: Long = 0L,
    /** Labour allocation for the whole production job, not per copy. */
    val labourCostPerJobMinor: Long = 0L,
    val applyVolumeDiscount: Boolean = true,
    val manualDiscountBps: Long? = null
)

data class StationeryVolumeTier(
    val labelEn: String,
    val labelSw: String,
    val discountBps: Long
)

data class StationeryJobQuote(
    val jobType: StationeryJobType,
    val billableUnits: Long,
    val theoreticalBaseSheets: Long,
    val coverSheets: Long,
    val wastedSheets: Long,
    val totalPhysicalSheets: Long,
    val grossChargeMinor: Long,
    val discountTier: StationeryVolumeTier,
    val discountMinor: Long,
    val netQuotedMinor: Long,
    val estimatedPaperCostMinor: Long,
    val totalFinishingCostMinor: Long,
    val estimatedConsumablesCostMinor: Long,
    val estimatedMachineCostMinor: Long,
    val estimatedLabourCostMinor: Long,
    /** Sum of modeled direct costs; excludes any costs not entered by the operator. */
    val totalCostMinor: Long,
    val estimatedProfitMinor: Long,
    /** Estimated contribution margin as percent of quote; may be negative for loss-making jobs. */
    val marginPct: Int,
    val hasLivePaperLotStock: Boolean,
    val insufficientStockWarning: Boolean,
    val availablePaperSheets: Long
)

data class ThesisSpineEstimate(
    val interiorSheets: Long,
    val gsmWeight: Int,
    val interiorThicknessMm: String,
    val totalSpineMm: String,
    val recommendedBinding: BindingStyleRecommendation
)

data class NcrBookSerialRange(
    val bookIndex: Int,
    val startNumber: Long,
    val endNumber: Long,
    val formattedStart: String,
    val formattedEnd: String
)

data class UniqueStationeryServicePreset(
    val id: String,
    val skuCode: String,
    val nameEn: String,
    val nameSw: String,
    val category: String,
    val unit: String,
    val descriptionEn: String,
    val descriptionSw: String,
    val usesPaperStock: Boolean,
    val requiresSpecs: Boolean
)

data class StationeryKitItemSpec(
    val labelEn: String,
    val labelSw: String,
    val defaultQty: Long,
    val matchKeywords: List<String>
)

data class StationeryKitTemplate(
    val id: String,
    val titleEn: String,
    val titleSw: String,
    val subtitleEn: String,
    val subtitleSw: String,
    val defaultBundleDiscountBps: Long,
    val items: List<StationeryKitItemSpec>
)

data class MatchedKitLine(
    val spec: StationeryKitItemSpec,
    val matchedProduct: Product?,
    val qty: Long,
    val availableQty: Long,
    val lineGrossMinor: Long,
    val isAvailableForCart: Boolean
)

data class StationeryKitEvaluation(
    val template: StationeryKitTemplate,
    val lines: List<MatchedKitLine>,
    val matchedCount: Int,
    val readyCartItemsCount: Int,
    val grossTotalMinor: Long,
    val discountMinor: Long,
    val bundleNetMinor: Long
)

enum class MeterReconciliationStatus(
    val labelEn: String,
    val labelSw: String
) {
    BALANCED("Balanced", "Sawa Kabisa"),
    UNRECORDED_COPIES_WARNING("Unrecorded Copies Detected", "Nakala Zisizorekodiwa"),
    OVER_RECORDED_INFO("Cashier Recorded Above Meter", "Rekodi Imezidi Mita")
}

data class MachineMeterReconciliation(
    val machineName: String,
    val startCounter: Long,
    val endCounter: Long,
    val grossMeteredImpressions: Long,
    val testOrJamSheets: Long,
    val netExpectedImpressions: Long,
    val cashierRecordedImpressions: Long,
    val varianceImpressions: Long,
    val chargePerImpressionMinor: Long,
    val estimatedLeakageMinor: Long,
    val status: MeterReconciliationStatus
)

object StationeryStudioEngine {

    val UNIQUE_STATIONERY_SERVICES: List<UniqueStationeryServicePreset> = listOf(
        UniqueStationeryServicePreset(
            id = "biometric_passport_pack",
            skuCode = "STN-PHOTO-BIO",
            nameEn = "Biometric Passport & Visa Photo Pack",
            nameSw = "Picha za Pasipoti & Visa (Biometric)",
            category = "Photography",
            unit = "Set",
            descriptionEn = "ICAO / embassy compliant background crop, instant print & softcopy",
            descriptionSw = "Picha za pasipoti na visa zenye vipimo sahihi vya ubalozi na softcopy",
            usesPaperStock = false,
            requiresSpecs = true
        ),
        UniqueStationeryServicePreset(
            id = "thesis_hardcover_emboss",
            skuCode = "STN-BIND-THESIS",
            nameEn = "Thesis Hardcover & Gold Embossing",
            nameSw = "Kujaladia Tasnifu (Hardcover & Gold)",
            category = "Binding & Finishing",
            unit = "Book",
            descriptionEn = "University dissertation hardcover binding with gold foil spine & front stamping",
            descriptionSw = "Kujaladia vitabu vya chuo kwa jalada gumu na maandishi ya dhahabu",
            usesPaperStock = true,
            requiresSpecs = true
        ),
        UniqueStationeryServicePreset(
            id = "gov_portal_filing",
            skuCode = "STN-PORTAL-GOV",
            nameEn = "TRA / BRELA / NIDA / HESLB Portal Filing",
            nameSw = "Huduma za Mifumo (TRA / BRELA / NIDA)",
            category = "Government Portal Services",
            unit = "Application",
            descriptionEn = "Assisted e-filing, TIN/business registration, loan applications & uploads",
            descriptionSw = "Usaidizi wa maombi ya mtandaoni TRA, BRELA, NIDA, HESLB na vyeti",
            usesPaperStock = false,
            requiresSpecs = false
        ),
        UniqueStationeryServicePreset(
            id = "official_translation_typeset",
            skuCode = "STN-TRANS-DOC",
            nameEn = "Official Document Translation & Typesetting",
            nameSw = "Tafsiri & Mpangilio Rasmi wa Nyaraka",
            category = "Typing & Documentation",
            unit = "Page",
            descriptionEn = "Swahili-English document translation, legal formatting & clean typesetting",
            descriptionSw = "Tafsiri ya Kiswahili/Kiingereza na mpangilio nadhifu wa nyaraka rasmi",
            usesPaperStock = true,
            requiresSpecs = true
        ),
        UniqueStationeryServicePreset(
            id = "bulk_exam_duplication",
            skuCode = "STN-SCH-EXAM",
            nameEn = "Bulk School Exam Typing & Duplication",
            nameSw = "Uchapaji & Usambazaji Mitihani ya Shule",
            category = "School Services",
            unit = "Set",
            descriptionEn = "Confidential exam typing, duplex duplication, stapling & sealed stream packs",
            descriptionSw = "Uchapaji wa mitihani, nakala pande mbili, pini na vifurushi vya madarasa",
            usesPaperStock = true,
            requiresSpecs = true
        ),
        UniqueStationeryServicePreset(
            id = "ncr_serial_books",
            skuCode = "STN-NCR-SERIAL",
            nameEn = "NCR Serial Numbered Book Printing",
            nameSw = "Vitabu vya NCR vyenye Namba Mfuatano",
            category = "NCR & Business Forms",
            unit = "Book",
            descriptionEn = "Custom duplicate/triplicate receipt, invoice, LPO & delivery books with sequential serials",
            descriptionSw = "Risiti, ankara, LPO na vitabu vya duplicate/triplicate vyenye namba mfululizo",
            usesPaperStock = true,
            requiresSpecs = true
        ),
        UniqueStationeryServicePreset(
            id = "booklet_imposition",
            skuCode = "STN-BOOKLET-4UP",
            nameEn = "Booklet & Pamphlet Signature Imposition",
            nameSw = "Kijitabu (4-Up Signature Imposition)",
            category = "Binding & Finishing",
            unit = "Book",
            descriptionEn = "4-page folded signature layout, duplex print & saddle-stitch finishing",
            descriptionSw = "Mpangilio wa vijitabu kurasa 4 kwa karatasi, uchapaji na ushonaji",
            usesPaperStock = true,
            requiresSpecs = true
        ),
        UniqueStationeryServicePreset(
            id = "cad_blueprint_plotting",
            skuCode = "STN-PLOT-CAD",
            nameEn = "Architectural & Engineering Plan Plotting",
            nameSw = "Uchapaji Ramani Kubwa (A0/A1/A2)",
            category = "Large Format Printing",
            unit = "Page",
            descriptionEn = "Scale-accurate A0, A1, and A2 CAD blueprints and engineering drawings",
            descriptionSw = "Uchapaji wa ramani za ujenzi na michoro ya kihandisi kwa vipimo halisi",
            usesPaperStock = false,
            requiresSpecs = true
        ),
        UniqueStationeryServicePreset(
            id = "pvc_smart_id_batch",
            skuCode = "STN-ID-PVC",
            nameEn = "PVC Student & Staff Smart ID Batch",
            nameSw = "Vitambulisho vya PVC (Wanafunzi & Wafanyakazi)",
            category = "Card & Stamp Services",
            unit = "Card",
            descriptionEn = "Dual-sided PVC ID printing with embedded QR verification code & lanyard hole",
            descriptionSw = "Vitambulisho imara vya PVC vyenye QR code ya uhakiki na kamba",
            usesPaperStock = false,
            requiresSpecs = true
        ),
        UniqueStationeryServicePreset(
            id = "ocr_digital_archive",
            skuCode = "STN-OCR-ARCHIVE",
            nameEn = "Document OCR & Digital Archiving",
            nameSw = "Scan, OCR & Kuhifadhi Nyaraka Kidijitali",
            category = "Digital Services",
            unit = "Document",
            descriptionEn = "High-DPI batch scanning into searchable PDFs ready for email or cloud backup",
            descriptionSw = "Kuscan nyaraka nyingi kuwa PDF zinazotafutika (OCR) na kuhifadhi",
            usesPaperStock = false,
            requiresSpecs = false
        ),
        UniqueStationeryServicePreset(
            id = "rubber_seal_engraving",
            skuCode = "STN-STAMP-SEAL",
            nameEn = "Custom Rubber Seal & Stamp Engraving",
            nameSw = "Utengenezaji wa Mihuri ya Biashara",
            category = "Card & Stamp Services",
            unit = "Piece",
            descriptionEn = "Round company seals, date stamps & self-inking signature stamps",
            descriptionSw = "Mihuri ya duara ya kampuni, tarehe na sahihi inayojiweka wino",
            usesPaperStock = false,
            requiresSpecs = false
        ),
        UniqueStationeryServicePreset(
            id = "lanyard_event_badge",
            skuCode = "STN-EVT-BADGE",
            nameEn = "Lanyard, Badge & Event Pass Finishing",
            nameSw = "Beji, Kamba & Pasi za Mikutano",
            category = "Event Printing",
            unit = "Set",
            descriptionEn = "VIP event passes, conference name badges & branded neck lanyards",
            descriptionSw = "Pasi za VIP, beji za mikutano na kamba zilizopigwa chapa",
            usesPaperStock = false,
            requiresSpecs = true
        ),
        UniqueStationeryServicePreset(
            id = "school_term_kit_assembly",
            skuCode = "STN-KIT-SCHOOL",
            nameEn = "School Term Supply Kit Assembly",
            nameSw = "Uandaaji wa Vifurushi vya Vifaa vya Shule",
            category = "School Services",
            unit = "Set",
            descriptionEn = "Pre-packed student term kits with labelled books, pens & mathematical sets",
            descriptionSw = "Kufunga na kuweka lebo vifaa kamili vya mwanafunzi kwa muhula",
            usesPaperStock = false,
            requiresSpecs = false
        ),
        UniqueStationeryServicePreset(
            id = "corporate_mug_merch",
            skuCode = "STN-MERCH-SUB",
            nameEn = "Thermal Mug & Corporate Merchandise Print",
            nameSw = "Chapa kwenye Vikombe, Kalamu & Daftyari",
            category = "Promotional Printing",
            unit = "Piece",
            descriptionEn = "Sublimation mug printing, engraved executive pens & branded notebooks",
            descriptionSw = "Uchapaji wa nembo kwenye vikombe, kalamu na madaftari ya ofisi",
            usesPaperStock = false,
            requiresSpecs = true
        ),
        UniqueStationeryServicePreset(
            id = "office_monthly_retainer",
            skuCode = "STN-RET-OFFICE",
            nameEn = "Corporate Monthly Stationery Retainer",
            nameSw = "Mkataba wa Vifaa vya Ofisi kila Mwezi",
            category = "Office Retainers",
            unit = "Month",
            descriptionEn = "Scheduled office paper reams, toners, folders & binded report delivery",
            descriptionSw = "Usambazaji wa rimu za karatasi, wino na vifaa vya ofisi kila mwezi",
            usesPaperStock = true,
            requiresSpecs = false
        ),
        UniqueStationeryServicePreset(
            id = "academic_project_makeover",
            skuCode = "STN-ACA-EDIT",
            nameEn = "Academic Project & Research Makeover",
            nameSw = "Mpangilio wa Ripoti za Utafiti & Chuo",
            category = "Typing & Documentation",
            unit = "Document",
            descriptionEn = "Automated Table of Contents, APA/Harvard references, tables & pagination",
            descriptionSw = "Mpangilio wa yaliyomo, marejeo ya kitaaluma, namba za kurasa na majedwali",
            usesPaperStock = true,
            requiresSpecs = true
        )
    )

    val PREBUILT_KIT_TEMPLATES: List<StationeryKitTemplate> = listOf(
        StationeryKitTemplate(
            id = "kit_primary_school",
            titleEn = "Primary School Starter Kit",
            titleSw = "Kifurushi cha Shule ya Msingi",
            subtitleEn = "Counter books, pens, pencils, ruler, sharpener & geometry set",
            subtitleSw = "Madaftari, kalamu, penseli, rula na seti ya hisabati",
            defaultBundleDiscountBps = 500L, // 5%
            items = listOf(
                StationeryKitItemSpec("Exercise / Counter Books", "Madaftari (Counter/Exercise)", 6L, listOf("book", "daftari", "counter", "exercise")),
                StationeryKitItemSpec("Ballpoint Pens", "Kalamu za Wino (Pen)", 4L, listOf("pen", "bic", "kalamu")),
                StationeryKitItemSpec("HB Pencils & Eraser", "Penseli & Ufutio", 2L, listOf("pencil", "penseli", "eraser")),
                StationeryKitItemSpec("Mathematical Set / Ruler", "Seti ya Hisabati / Rula", 1L, listOf("math", "geometry", "ruler", "rula"))
            )
        ),
        StationeryKitTemplate(
            id = "kit_college_exam",
            titleEn = "Secondary & College Exam Pack",
            titleSw = "Kifurushi cha Mitihani (Sekondari/Chuo)",
            subtitleEn = "A4 ruled paper / ream sheets, scientific calculator, folder & highlighter",
            subtitleSw = "Karatasi za A4, kikokotoo, faili na highlighter",
            defaultBundleDiscountBps = 750L, // 7.5%
            items = listOf(
                StationeryKitItemSpec("A4 Paper / Ream / Foolscap", "Karatasi za A4 / Rimu", 1L, listOf("a4", "ream", "rimu", "paper", "foolscap")),
                StationeryKitItemSpec("Spring / Box File Folder", "Faili la Karatasi (Folder)", 2L, listOf("file", "folder", "faili")),
                StationeryKitItemSpec("Gel / Ballpoint Pens", "Kalamu za Wino", 3L, listOf("pen", "kalamu")),
                StationeryKitItemSpec("Highlighter / Marker", "Highlighter / Marker", 1L, listOf("highlight", "marker"))
            )
        ),
        StationeryKitTemplate(
            id = "kit_office_secretarial",
            titleEn = "Office Secretarial Replenishment Pack",
            titleSw = "Kifurushi cha Ofisi & Katibu",
            subtitleEn = "Reams, box files, staples, envelopes & sticky notes",
            subtitleSw = "Rimu za karatasi, mafaili, pini za kubania & bahasha",
            defaultBundleDiscountBps = 1000L, // 10%
            items = listOf(
                StationeryKitItemSpec("A4 80gsm Ream", "Rimu ya A4 80gsm", 2L, listOf("ream", "rimu", "a4", "80gsm")),
                StationeryKitItemSpec("Lever Arch / Box Files", "Mafaili Makubwa (Box File)", 2L, listOf("box file", "lever", "file", "folder")),
                StationeryKitItemSpec("Envelopes Pack", "Bahasha", 1L, listOf("envelope", "bahasha")),
                StationeryKitItemSpec("Staples & Sticky Notes", "Pini za Kubania & Sticky Notes", 1L, listOf("staple", "sticky", "note", "pin"))
            )
        ),
        StationeryKitTemplate(
            id = "kit_teacher_prep",
            titleEn = "Teacher Lesson & Exam Prep Pack",
            titleSw = "Kifurushi cha Mwalimu (Maandalizi)",
            subtitleEn = "Whiteboard markers, red pens, lesson notebook & chalk/board supplies",
            subtitleSw = "Marker za ubao, kalamu nyekundu, daftari & chaki",
            defaultBundleDiscountBps = 500L,
            items = listOf(
                StationeryKitItemSpec("Whiteboard Markers", "Marker za Ubao", 3L, listOf("marker", "whiteboard")),
                StationeryKitItemSpec("Red Marking Pens", "Kalamu Nyekundu za Kusahihisha", 2L, listOf("pen", "red", "kalamu")),
                StationeryKitItemSpec("Lesson Plan / Counter Book", "Daftari la Maandalizi (Counter)", 1L, listOf("counter", "book", "lesson", "daftari"))
            )
        )
    )

    fun resolveVolumeDiscountTier(units: Long): StationeryVolumeTier = when {
        units >= 500L -> StationeryVolumeTier("500+ Bulk Contract (25% off)", "500+ Punguzo Kubwa (25%)", 2500L)
        units >= 200L -> StationeryVolumeTier("200–499 High Volume (18% off)", "200–499 Wingi wa Kati (18%)", 1800L)
        units >= 50L -> StationeryVolumeTier("50–199 Batch Tier (10% off)", "50–199 Fungu la Punguzo (10%)", 1000L)
        else -> StationeryVolumeTier("Standard Counter Rate (0% off)", "Bei ya Kawaida (0%)", 0L)
    }

    fun calculateBookletSignatureSheets(
        contentPages: Long,
        bookletCount: Long,
        includeSeparateCoverSheet: Boolean,
        wastedSheets: Long = 0L
    ): Long {
        if (contentPages <= 0L || bookletCount <= 0L) return wastedSheets.coerceAtLeast(0L)
        val signaturesPerBooklet = (contentPages + 3L) / 4L
        val interiorSheets = Math.multiplyExact(signaturesPerBooklet, bookletCount)
        val coverSheets = if (includeSeparateCoverSheet) bookletCount else 0L
        return Math.addExact(Math.addExact(interiorSheets, coverSheets), wastedSheets.coerceAtLeast(0L))
    }

    fun calculateThesisSpine(
        interiorPages: Long,
        duplex: Boolean,
        gsmWeight: Int = 80
    ): ThesisSpineEstimate {
        val safePages = interiorPages.coerceAtLeast(0L)
        val safeGsm = gsmWeight.coerceIn(50, 300)
        val interiorSheets = if (safePages == 0L) 0L else if (duplex) (safePages + 1L) / 2L else safePages

        // Calibrated caliper factor per sheet in mm based on GSM:
        // 70gsm ~ 0.092mm, 80gsm ~ 0.105mm, 100gsm ~ 0.125mm, 120gsm ~ 0.145mm
        val caliperMm = when {
            safeGsm <= 70 -> BigDecimal("0.092")
            safeGsm <= 80 -> BigDecimal("0.105")
            safeGsm <= 100 -> BigDecimal("0.125")
            safeGsm <= 120 -> BigDecimal("0.145")
            else -> BigDecimal.valueOf(safeGsm.toLong())
                .multiply(BigDecimal("0.105"))
                .divide(BigDecimal.valueOf(80L), 4, RoundingMode.HALF_UP)
        }

        val interiorMm = BigDecimal.valueOf(interiorSheets).multiply(caliperMm)
        val recommended = when {
            safePages <= 64L && interiorSheets <= 32L -> BindingStyleRecommendation.SADDLE_STITCH
            interiorSheets < 120L -> BindingStyleRecommendation.SPIRAL_COIL
            interiorSheets < 220L -> BindingStyleRecommendation.COMB_OR_VELO
            else -> BindingStyleRecommendation.HARDCOVER_GOLD_FOIL
        }
        val coverOverheadMm = when (recommended) {
            BindingStyleRecommendation.HARDCOVER_GOLD_FOIL -> BigDecimal("4.0")
            BindingStyleRecommendation.SADDLE_STITCH -> BigDecimal("0.4")
            else -> BigDecimal("1.0")
        }
        val totalSpineMm = interiorMm.add(coverOverheadMm)

        return ThesisSpineEstimate(
            interiorSheets = interiorSheets,
            gsmWeight = safeGsm,
            interiorThicknessMm = interiorMm.setScale(1, RoundingMode.HALF_UP).toPlainString(),
            totalSpineMm = totalSpineMm.setScale(1, RoundingMode.HALF_UP).toPlainString(),
            recommendedBinding = recommended
        )
    }

    fun generateNcrSerialRanges(
        bookCount: Int,
        setsPerBook: Int,
        startingNumber: Long,
        prefix: String = "",
        padDigits: Int = 4
    ): List<NcrBookSerialRange> {
        val safeBooks = bookCount.coerceIn(1, 500)
        val safeSets = setsPerBook.coerceIn(1, 500)
        val safeStart = startingNumber.coerceAtLeast(1L)
        val safeDigits = padDigits.coerceIn(1, 10)
        val cleanPrefix = prefix.trim()

        return (1..safeBooks).map { index ->
            val offset = (index - 1).toLong() * safeSets.toLong()
            val bookStart = safeStart + offset
            val bookEnd = bookStart + safeSets.toLong() - 1L
            NcrBookSerialRange(
                bookIndex = index,
                startNumber = bookStart,
                endNumber = bookEnd,
                formattedStart = "$cleanPrefix${bookStart.toString().padStart(safeDigits, '0')}",
                formattedEnd = "$cleanPrefix${bookEnd.toString().padStart(safeDigits, '0')}"
            )
        }
    }

    fun quoteStationeryJob(
        input: StationeryJobQuoteInputWrapper,
        paperLots: List<PaperLotEntity>
    ): StationeryJobQuote = quoteStationeryJob(input.raw, paperLots)

    data class StationeryJobQuoteInputWrapper(val raw: StationeryQuoteInput)

    fun quoteStationeryJob(
        input: StationeryQuoteInput,
        paperLots: List<PaperLotEntity>
    ): StationeryJobQuote {
        val safePages = input.originalPages.coerceAtLeast(0L)
        val safeCopies = input.copyCount.coerceAtLeast(1L)
        val safeWaste = input.wastedSheets.coerceAtLeast(0L)

        var baseSheets = 0L
        var coverSheets = 0L
        var billableUnits = 0L

        when (input.jobType) {
            StationeryJobType.PHOTOCOPY,
            StationeryJobType.BW_PRINT,
            StationeryJobType.COLOUR_PRINT -> {
                val calc = PaperCalculationEngine.calculatePhysicalSheets(
                    originalPages = safePages,
                    copyCount = safeCopies,
                    printSides = input.printSides,
                    pagesPerSheet = input.pagesPerSheet.coerceAtLeast(1),
                    wastedSheets = 0L
                )
                baseSheets = calc.theoreticalBaseSheets
                billableUnits = Math.multiplyExact(safePages, safeCopies)
            }
            StationeryJobType.BOOKLET_IMPOSITION -> {
                val totalWithWaste = calculateBookletSignatureSheets(
                    contentPages = safePages,
                    bookletCount = safeCopies,
                    includeSeparateCoverSheet = input.includeCoverSheet,
                    wastedSheets = 0L
                )
                coverSheets = if (input.includeCoverSheet) safeCopies else 0L
                baseSheets = (totalWithWaste - coverSheets).coerceAtLeast(0L)
                billableUnits = safeCopies
            }
            StationeryJobType.THESIS_BINDING -> {
                val calc = PaperCalculationEngine.calculatePhysicalSheets(
                    originalPages = safePages,
                    copyCount = safeCopies,
                    printSides = input.printSides,
                    pagesPerSheet = 1,
                    wastedSheets = 0L
                )
                baseSheets = calc.theoreticalBaseSheets
                coverSheets = if (input.includeCoverSheet) Math.multiplyExact(safeCopies, 2L) else 0L
                billableUnits = safeCopies
            }
            StationeryJobType.NCR_SERIAL_BOOK -> {
                // pages = sets per book, pagesPerSheet repurposed cleanly as ply count (2 = duplicate, 3 = triplicate)
                val plyCount = input.pagesPerSheet.coerceIn(1, 5).toLong()
                baseSheets = Math.multiplyExact(Math.multiplyExact(safePages, plyCount), safeCopies)
                billableUnits = safeCopies
            }
            StationeryJobType.LAMINATION_BATCH,
            StationeryJobType.ID_CARD_BATCH,
            StationeryJobType.LARGE_FORMAT_BANNER -> {
                baseSheets = 0L
                billableUnits = safeCopies
            }
        }

        val totalSheets = Math.addExact(Math.addExact(baseSheets, coverSheets), safeWaste)
        val unitRate = input.chargePerImpressionOrUnitMinor.coerceAtLeast(0L)
        val grossCharge = BigInteger.valueOf(billableUnits)
            .multiply(BigInteger.valueOf(unitRate))
            .toExactLong()

        val discountTier = if (input.manualDiscountBps != null) {
            val clamped = input.manualDiscountBps.coerceIn(0L, 5000L)
            StationeryVolumeTier("Custom Rate (${clamped / 100}% off)", "Punguzo Maalum (${clamped / 100}%)", clamped)
        } else if (input.applyVolumeDiscount) {
            resolveVolumeDiscountTier(billableUnits)
        } else {
            resolveVolumeDiscountTier(1L)
        }

        val discountMinor = BigInteger.valueOf(grossCharge)
            .multiply(BigInteger.valueOf(discountTier.discountBps))
            .divide(BigInteger.valueOf(10_000L))
            .toExactLong()
        val netQuoted = (grossCharge - discountMinor).coerceAtLeast(0L)

        val finishingCost = BigInteger.valueOf(
            if (input.jobType in setOf(
                    StationeryJobType.BOOKLET_IMPOSITION,
                    StationeryJobType.THESIS_BINDING,
                    StationeryJobType.LAMINATION_BATCH,
                    StationeryJobType.NCR_SERIAL_BOOK,
                    StationeryJobType.ID_CARD_BATCH,
                    StationeryJobType.LARGE_FORMAT_BANNER
                )
            ) safeCopies else safeCopies
        ).multiply(BigInteger.valueOf(input.finishingUnitCostMinor.coerceAtLeast(0L))).toExactLong()

        val snapshots = paperLots.map {
            PaperLotSnapshot(
                id = it.id,
                productId = it.productId,
                lotNumber = it.lotNumber,
                purchasedSheets = it.purchasedSheets,
                remainingSheets = it.remainingSheets,
                consumedSheets = it.consumedSheets,
                wastedSheets = it.wastedSheets,
                totalCostMinor = it.totalCostMinor,
                purchaseDateEpochMs = it.purchaseDateEpochMs,
                expiryOrReviewEpochMs = it.expiryOrReviewEpochMs,
                status = PaperLotStatus.fromRaw(it.status)
            )
        }
        val availableSheets = snapshots
            .filter { it.remainingSheets > 0L && (it.status == PaperLotStatus.AVAILABLE || it.status == PaperLotStatus.IN_USE) }
            .sumOf { it.remainingSheets }

        val allocationResult = if (totalSheets > 0L && snapshots.isNotEmpty()) {
            PaperCalculationEngine.planLotAllocation(
                lots = snapshots,
                sheetsNeeded = totalSheets,
                strategy = PaperAllocationStrategy.FIFO,
                preventNegativeStock = true
            )
        } else null

        val estimatedPaperCost = if (totalSheets <= 0L) {
            0L
        } else if (allocationResult != null && allocationResult.isSuccess) {
            allocationResult.getOrThrow().totalAllocatedCostMinor
        } else {
            // Fallback informational unit cost across recorded lots if current available stock < job sheets
            val totalCostSum = paperLots.sumOf { it.totalCostMinor }
            val totalPurchasedSum = paperLots.sumOf { it.purchasedSheets }
            if (totalPurchasedSum > 0L) {
                BigInteger.valueOf(totalSheets)
                    .multiply(BigInteger.valueOf(totalCostSum))
                    .divide(BigInteger.valueOf(totalPurchasedSum))
                    .toExactLong()
            } else 0L
        }

        fun unitCost(totalUnits: Long, perUnitMinor: Long): Long =
            BigInteger.valueOf(totalUnits)
                .multiply(BigInteger.valueOf(perUnitMinor.coerceAtLeast(0L)))
                .toExactLong()

        val estimatedConsumablesCost = unitCost(
            billableUnits,
            input.consumablesCostPerBillableUnitMinor
        )
        val estimatedMachineCost = unitCost(
            billableUnits,
            input.machineCostPerBillableUnitMinor
        )
        val estimatedLabourCost = input.labourCostPerJobMinor.coerceAtLeast(0L)
        val totalCost = listOf(
            estimatedPaperCost,
            finishingCost,
            estimatedConsumablesCost,
            estimatedMachineCost,
            estimatedLabourCost
        ).fold(0L) { runningTotal, component -> Math.addExact(runningTotal, component) }
        val estimatedProfit = netQuoted - totalCost
        val marginPct = if (netQuoted > 0L) {
            BigInteger.valueOf(estimatedProfit)
                .multiply(BigInteger.valueOf(100L))
                .divide(BigInteger.valueOf(netQuoted))
                .toLong()
                .coerceIn(-10_000L, 100L)
                .toInt()
        } else 0

        val insufficientStock = input.jobType.isPrintConsuming &&
            totalSheets > 0L &&
            availableSheets < totalSheets

        return StationeryJobQuote(
            jobType = input.jobType,
            billableUnits = billableUnits,
            theoreticalBaseSheets = baseSheets,
            coverSheets = coverSheets,
            wastedSheets = safeWaste,
            totalPhysicalSheets = totalSheets,
            grossChargeMinor = grossCharge,
            discountTier = discountTier,
            discountMinor = discountMinor,
            netQuotedMinor = netQuoted,
            estimatedPaperCostMinor = estimatedPaperCost,
            totalFinishingCostMinor = finishingCost,
            estimatedConsumablesCostMinor = estimatedConsumablesCost,
            estimatedMachineCostMinor = estimatedMachineCost,
            estimatedLabourCostMinor = estimatedLabourCost,
            totalCostMinor = totalCost,
            estimatedProfitMinor = estimatedProfit,
            marginPct = marginPct,
            hasLivePaperLotStock = availableSheets > 0L,
            insufficientStockWarning = insufficientStock,
            availablePaperSheets = availableSheets
        )
    }

    fun evaluateKitTemplate(
        template: StationeryKitTemplate,
        products: List<Product>,
        customDiscountBps: Long? = null,
        qtyOverrides: Map<Int, Long> = emptyMap()
    ): StationeryKitEvaluation {
        val activeNonServices = products.filter { it.isActive && !it.isService }
        val lines = template.items.mapIndexed { idx, spec ->
            val matched = findBestMatchingProduct(spec, activeNonServices)
            val qty = (qtyOverrides[idx] ?: spec.defaultQty).coerceAtLeast(1L)
            val unitPrice = matched?.sellingPriceMinor?.coerceAtLeast(0L) ?: 0L
            val gross = BigInteger.valueOf(qty).multiply(BigInteger.valueOf(unitPrice)).toExactLong()
            val canSell = matched != null && !matched.isQuarantined && matched.sellingPriceMinor > 0L && matched.stockQty >= qty
            MatchedKitLine(
                spec = spec,
                matchedProduct = matched,
                qty = qty,
                availableQty = matched?.stockQty ?: 0L,
                lineGrossMinor = gross,
                isAvailableForCart = canSell
            )
        }
        val grossTotal = lines.sumOf { it.lineGrossMinor }
        val discountBps = (customDiscountBps ?: template.defaultBundleDiscountBps).coerceIn(0L, 5000L)
        val discountMinor = BigInteger.valueOf(grossTotal)
            .multiply(BigInteger.valueOf(discountBps))
            .divide(BigInteger.valueOf(10_000L))
            .toExactLong()
        return StationeryKitEvaluation(
            template = template,
            lines = lines,
            matchedCount = lines.count { it.matchedProduct != null },
            readyCartItemsCount = lines.count { it.isAvailableForCart },
            grossTotalMinor = grossTotal,
            discountMinor = discountMinor,
            bundleNetMinor = (grossTotal - discountMinor).coerceAtLeast(0L)
        )
    }

    private fun findBestMatchingProduct(
        spec: StationeryKitItemSpec,
        candidates: List<Product>
    ): Product? {
        if (candidates.isEmpty()) return null
        return candidates
            .mapNotNull { product ->
                val haystack = "${product.name} ${product.sku} ${product.category} ${product.brand}".lowercase()
                val score = spec.matchKeywords.count { keyword -> haystack.contains(keyword.lowercase()) }
                if (score <= 0) null
                else {
                    val stockBonus = if (product.stockQty > 0L && product.sellingPriceMinor > 0L) 10 else 0
                    product to (score * 20 + stockBonus)
                }
            }
            .maxByOrNull { it.second }
            ?.first
    }

    fun selectDefaultPaperProduct(
        paperProducts: List<PaperProductEntity>,
        lots: List<PaperLotEntity>
    ): PaperProductEntity? {
        val active = paperProducts.filter { it.isActive }
        if (active.isEmpty()) return null
        return active.maxByOrNull { product ->
            lots.filter { it.productId == product.id && it.remainingSheets > 0L }.sumOf { it.remainingSheets }
        }
    }

    fun reconcileMachineMeter(
        machineName: String,
        startCounter: Long,
        endCounter: Long,
        testOrJamSheets: Long = 0L,
        cashierRecordedImpressions: Long,
        chargePerImpressionMinor: Long = 0L
    ): MachineMeterReconciliation {
        val cleanName = machineName.trim().ifBlank { "Photocopier / Printer" }
        require(startCounter >= 0L) { "Start meter counter cannot be negative." }
        require(endCounter >= startCounter) { "End meter counter cannot be lower than start counter." }
        require(testOrJamSheets >= 0L) { "Test or jam sheets cannot be negative." }
        require(cashierRecordedImpressions >= 0L) { "Cashier recorded impressions cannot be negative." }

        val grossMetered = endCounter - startCounter
        val netExpected = (grossMetered - testOrJamSheets).coerceAtLeast(0L)
        val variance = netExpected - cashierRecordedImpressions
        val safeRate = chargePerImpressionMinor.coerceAtLeast(0L)
        val leakageMinor = if (variance > 0L && safeRate > 0L) {
            BigInteger.valueOf(variance).multiply(BigInteger.valueOf(safeRate)).toExactLong()
        } else {
            0L
        }
        val status = when {
            variance > 0L -> MeterReconciliationStatus.UNRECORDED_COPIES_WARNING
            variance < 0L -> MeterReconciliationStatus.OVER_RECORDED_INFO
            else -> MeterReconciliationStatus.BALANCED
        }
        return MachineMeterReconciliation(
            machineName = cleanName,
            startCounter = startCounter,
            endCounter = endCounter,
            grossMeteredImpressions = grossMetered,
            testOrJamSheets = testOrJamSheets,
            netExpectedImpressions = netExpected,
            cashierRecordedImpressions = cashierRecordedImpressions,
            varianceImpressions = variance,
            chargePerImpressionMinor = safeRate,
            estimatedLeakageMinor = leakageMinor,
            status = status
        )
    }

    fun formatCustomerQuoteSlip(
        businessName: String,
        customerName: String,
        quote: StationeryJobQuote,
        currency: String,
        isSwahili: Boolean,
        extraSpecLine: String = ""
    ): String {
        val shop = businessName.trim().ifBlank { AppBrand.APP_NAME }
        val client = customerName.trim().ifBlank { if (isSwahili) "Mteja Mpendwa" else "Valued Customer" }
        val serviceTitle = if (isSwahili) quote.jobType.titleSw else quote.jobType.titleEn
        val tierLabel = if (isSwahili) quote.discountTier.labelSw else quote.discountTier.labelEn
        val netFormatted = MoneyFormatter.format(quote.netQuotedMinor, currency)
        val discountFormatted = MoneyFormatter.format(quote.discountMinor, currency)
        val cleanExtra = extraSpecLine.trim()
        return buildString {
            appendLine(if (isSwahili) "MAKADIRIO YA HUDUMA — $shop" else "PRO-FORMA QUOTE — $shop")
            appendLine(if (isSwahili) "Mteja: $client" else "Customer: $client")
            appendLine(if (isSwahili) "Huduma: $serviceTitle" else "Service: $serviceTitle")
            appendLine(
                if (isSwahili) {
                    "Kiasi kinachotozwa: ${quote.billableUnits} ${quote.jobType.defaultUnit} · Karatasi: ${quote.totalPhysicalSheets} sh"
                } else {
                    "Billable qty: ${quote.billableUnits} ${quote.jobType.defaultUnit} · Paper: ${quote.totalPhysicalSheets} sh"
                }
            )
            if (cleanExtra.isNotEmpty()) {
                appendLine(cleanExtra)
            }
            appendLine(if (isSwahili) "Daraja la bei: $tierLabel" else "Pricing tier: $tierLabel")
            if (quote.discountMinor > 0L) {
                appendLine(if (isSwahili) "Punguzo: -$discountFormatted" else "Discount: -$discountFormatted")
            }
            append(if (isSwahili) "JUMLA YA MALIPO: $netFormatted" else "TOTAL QUOTE: $netFormatted")
        }
    }

    private fun BigInteger.toExactLong(): Long {
        if (bitLength() > 63) {
            throw ArithmeticException("BigInteger out of long range")
        }
        return toLong()
    }
}

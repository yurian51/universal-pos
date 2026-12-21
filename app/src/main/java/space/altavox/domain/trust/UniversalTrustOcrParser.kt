package space.altavox.domain.trust

object UniversalTrustOcrParser {

    private val nidaRegex = Regex("""\b(\d{8}-\d{5}-\d{5}-\d{2})\b""")
    private val tinRegex = Regex("""\b(\d{3}-\d{3}-\d{3})\b""")
    private val passportDocRegex = Regex("""\b([A-Z]{1,2}\d{6,8})\b""")
    private val brelaRegex = Regex("""\b((?:BN|CO|REG|INC)[./-]?\d{4,10}|\d{5,8})\b""", RegexOption.IGNORE_CASE)
    private val businessLicenceRegex = Regex("""\b(BL[-/ ]?\d{4,12})\b""", RegexOption.IGNORE_CASE)
    private val isoDateRegex = Regex("""\b(20\d{2}-\d{2}-\d{2})\b""")
    private val dmyDateRegex = Regex("""\b(\d{2})[/-](\d{2})[/-](20\d{2})\b""")

    fun parseExtractedText(
        rawText: String,
        hintDocumentType: TrustDocumentType? = null,
        submittedFullName: String = "",
        submittedDocumentNumber: String = "",
        submittedTinNumber: String = "",
        submittedRegistrationNumber: String = ""
    ): TrustOcrExtractionResult {
        val clean = rawText.trim()
        if (clean.isEmpty()) {
            return TrustOcrExtractionResult(
                rawTextPreview = "",
                detectedDocumentType = hintDocumentType,
                qualityWarnings = listOf("No readable text detected. Try brighter lighting or manual entry."),
                confidenceScore = 0f
            )
        }

        val upper = clean.uppercase()
        val nida = nidaRegex.find(clean)?.groupValues?.getOrNull(1).orEmpty()
        val tin = tinRegex.find(clean)?.groupValues?.getOrNull(1).orEmpty()
        val bl = businessLicenceRegex.find(clean)?.groupValues?.getOrNull(1)?.uppercase().orEmpty()
        val brela = if ("BRELA" in upper || "INCORPORATION" in upper || "REGISTRATION" in upper) {
            brelaRegex.find(clean)?.groupValues?.getOrNull(1)?.uppercase().orEmpty()
        } else ""
        val passport = if ("PASSPORT" in upper || "P<" in upper || hintDocumentType == TrustDocumentType.PASSPORT) {
            passportDocRegex.find(upper)?.groupValues?.getOrNull(1).orEmpty()
        } else ""

        val detectedType = hintDocumentType ?: when {
            nida.isNotEmpty() || "NIDA" in upper || "NATIONAL IDENTIFICATION" in upper -> TrustDocumentType.NATIONAL_ID
            "PASSPORT" in upper || "P<" in upper -> TrustDocumentType.PASSPORT
            "DRIVING" in upper && "LICEN" in upper -> TrustDocumentType.DRIVING_LICENCE
            "BRELA" in upper || "INCORPORATION" in upper -> TrustDocumentType.BRELA_CERTIFICATE
            "TAX IDENTIFICATION" in upper || ("TRA" in upper && tin.isNotEmpty()) -> TrustDocumentType.TIN_CERTIFICATE
            "BUSINESS LICEN" in upper || bl.isNotEmpty() -> TrustDocumentType.BUSINESS_LICENCE
            else -> null
        }

        val expiryIso = isoDateRegex.findAll(clean).map { it.groupValues[1] }.lastOrNull()
            ?: dmyDateRegex.findAll(clean).map { m ->
                "${m.groupValues[3]}-${m.groupValues[2]}-${m.groupValues[1]}"
            }.lastOrNull().orEmpty()

        val extractedName = extractProbableName(clean)
        val primaryDocNumber = when (detectedType) {
            TrustDocumentType.NATIONAL_ID -> nida
            TrustDocumentType.TIN_CERTIFICATE -> tin
            TrustDocumentType.BRELA_CERTIFICATE -> brela
            TrustDocumentType.BUSINESS_LICENCE -> bl
            TrustDocumentType.PASSPORT -> passport
            else -> nida.ifBlank { passport.ifBlank { bl.ifBlank { tin } } }
        }

        val qualityWarnings = mutableListOf<String>()
        if (clean.length < 24) {
            qualityWarnings += "Low OCR text density; image may be blurry or cropped."
        }
        if (primaryDocNumber.isBlank() && tin.isBlank() && brela.isBlank()) {
            qualityWarnings += "Could not locate a formatted ID/registration number automatically."
        }

        val mismatches = compareWithSubmittedFields(
            extractedFullName = extractedName,
            extractedDocNumber = primaryDocNumber,
            extractedTin = tin,
            extractedReg = brela,
            rawText = clean,
            submittedFullName = submittedFullName,
            submittedDocumentNumber = submittedDocumentNumber,
            submittedTinNumber = submittedTinNumber,
            submittedRegistrationNumber = submittedRegistrationNumber
        )

        val confidence = listOf(
            if (clean.length >= 40) 0.35f else 0.15f,
            if (primaryDocNumber.isNotBlank() || tin.isNotBlank() || brela.isNotBlank()) 0.35f else 0f,
            if (extractedName.isNotBlank()) 0.15f else 0f,
            if (expiryIso.isNotBlank()) 0.15f else 0f
        ).sum().coerceIn(0f, 1f)

        return TrustOcrExtractionResult(
            rawTextPreview = clean.take(600),
            detectedDocumentType = detectedType,
            extractedFullName = extractedName,
            extractedNidaNumber = nida,
            extractedTinNumber = tin,
            extractedRegistrationNumber = brela,
            extractedDocumentNumber = primaryDocNumber,
            extractedExpiryDateIso = expiryIso,
            qualityWarnings = qualityWarnings,
            fieldMismatches = mismatches,
            confidenceScore = confidence
        )
    }

    private fun extractProbableName(rawText: String): String {
        val lines = rawText.lines().map { it.trim() }.filter { it.length in 4..60 }
        val labeled = lines.firstOrNull { line ->
            val u = line.uppercase()
            u.startsWith("NAME:") || u.startsWith("FULL NAME:") || u.startsWith("JINA:") || u.startsWith("BUSINESS NAME:")
        }
        if (labeled != null) {
            return labeled.substringAfter(":").trim()
        }
        return ""
    }

    fun compareWithSubmittedFields(
        extractedFullName: String,
        extractedDocNumber: String,
        extractedTin: String,
        extractedReg: String,
        rawText: String,
        submittedFullName: String,
        submittedDocumentNumber: String,
        submittedTinNumber: String,
        submittedRegistrationNumber: String
    ): List<String> {
        val mismatches = mutableListOf<String>()
        val normalizedText = rawText.replace(Regex("[\\s-]"), "").uppercase()

        if (submittedDocumentNumber.isNotBlank() && extractedDocNumber.isNotBlank()) {
            val normSub = submittedDocumentNumber.replace(Regex("[\\s-]"), "").uppercase()
            val normExt = extractedDocNumber.replace(Regex("[\\s-]"), "").uppercase()
            if (normSub != normExt && normSub !in normalizedText) {
                mismatches += "Document number mismatch: submitted '$submittedDocumentNumber' vs OCR '$extractedDocNumber'."
            }
        }
        if (submittedTinNumber.isNotBlank() && extractedTin.isNotBlank()) {
            val normSub = submittedTinNumber.replace("-", "").trim()
            val normExt = extractedTin.replace("-", "").trim()
            if (normSub != normExt) {
                mismatches += "TIN mismatch: submitted '$submittedTinNumber' vs OCR '$extractedTin'."
            }
        }
        if (submittedRegistrationNumber.isNotBlank() && extractedReg.isNotBlank()) {
            val normSub = submittedRegistrationNumber.replace(Regex("[\\s./-]"), "").uppercase()
            val normExt = extractedReg.replace(Regex("[\\s./-]"), "").uppercase()
            if (normSub != normExt && normSub !in normalizedText) {
                mismatches += "Registration number mismatch: submitted '$submittedRegistrationNumber' vs OCR '$extractedReg'."
            }
        }
        if (submittedFullName.isNotBlank() && extractedFullName.isNotBlank()) {
            val tokens = submittedFullName.uppercase().split(Regex("\\s+")).filter { it.length >= 3 }
            val extUpper = extractedFullName.uppercase()
            if (tokens.isNotEmpty() && tokens.none { it in extUpper } && tokens.none { it in normalizedText }) {
                mismatches += "Name mismatch: OCR name '$extractedFullName' did not match '$submittedFullName'."
            }
        }
        return mismatches
    }
}

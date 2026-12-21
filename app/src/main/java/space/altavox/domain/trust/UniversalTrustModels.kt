package space.altavox.domain.trust

enum class TrustVerificationStatus(
    val labelEn: String,
    val labelSw: String,
    val isFinalApproved: Boolean = false
) {
    DOCUMENT_UPLOADED("Document Uploaded", "Hati Imepakiwa"),
    OCR_PROCESSED("OCR Processed (Unverified)", "OCR Imesoma (Haijathibitishwa)"),
    PENDING_VERIFICATION("Pending Verification", "Inasubiri Uhakiki"),
    UNDER_REVIEW("Under Review", "Inakaguliwa"),
    VERIFIED("Verified", "Imethibitishwa", isFinalApproved = true),
    REJECTED("Rejected", "Imekataliwa"),
    EXPIRED("Expired", "Muda Umeisha"),
    REQUIRES_REVIEW("Requires Review", "Inahitaji Ukaguzi");

    fun label(isSwahili: Boolean): String = if (isSwahili) labelSw else labelEn

    companion object {
        fun fromCode(raw: String?): TrustVerificationStatus =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) }
                ?: DOCUMENT_UPLOADED
    }
}

enum class TrustCaseType(val labelEn: String, val labelSw: String) {
    KYC("Individual KYC", "KYC ya Mtu Binafsi"),
    KYB("Business KYB", "KYB ya Biashara")
}

enum class TrustSubjectScope(val labelEn: String, val labelSw: String) {
    BUSINESS_ONBOARDING("Business Onboarding", "Usajili wa Biashara"),
    STAFF_MEMBER("Staff / Agent", "Mfanyakazi / Wakala"),
    CUSTOMER_CREDIT("Customer Credit / Debt", "Mkopo wa Mteja"),
    HIGH_VALUE_FINANCE("Finance / Wallet / Credit", "Fedha / Mkoba / Mkopo"),
    MARKETPLACE_MERCHANT("Marketplace / Vendor", "Soko / Muuzaji")
}

enum class TrustDocumentCategory {
    IDENTITY,
    BUSINESS,
    SELFIE_LIVENESS
}

enum class TrustDocumentType(
    val category: TrustDocumentCategory,
    val labelEn: String,
    val labelSw: String,
    val supportsExpiry: Boolean = true
) {
    NATIONAL_ID(TrustDocumentCategory.IDENTITY, "National ID (NIDA)", "Kitambulisho cha Taifa (NIDA)", true),
    PASSPORT(TrustDocumentCategory.IDENTITY, "Passport", "Pasipoti", true),
    DRIVING_LICENCE(TrustDocumentCategory.IDENTITY, "Driving Licence", "Leseni ya Udereva", true),
    VOTER_OR_TAX_CARD(TrustDocumentCategory.IDENTITY, "Voter / Personal Tax ID", "Kadi ya Mpiga Kura / TIN Binafsi", false),
    OTHER_GOVERNMENT_ID(TrustDocumentCategory.IDENTITY, "Other Government ID", "Kitambulisho Kingine cha Serikali", true),

    BUSINESS_LICENCE(TrustDocumentCategory.BUSINESS, "Business Licence", "Leseni ya Biashara", true),
    BRELA_CERTIFICATE(TrustDocumentCategory.BUSINESS, "BRELA / Certificate of Incorporation", "Cheti cha Usajili (BRELA)", false),
    TIN_CERTIFICATE(TrustDocumentCategory.BUSINESS, "TRA TIN Certificate", "Cheti cha TIN (TRA)", false),
    MEMORANDUM_ARTICLES(TrustDocumentCategory.BUSINESS, "Memorandum & Articles (MemArt)", "Katiba ya Kampuni (MemArt)", false),
    BOARD_RESOLUTION(TrustDocumentCategory.BUSINESS, "Board Resolution / Mandate", "Azimio la Bodi / Mamlaka", false),
    TAX_CLEARANCE(TrustDocumentCategory.BUSINESS, "Tax Clearance Certificate", "Cheti cha Ulipaji Kodi", true),

    SELFIE_CONSENTED(TrustDocumentCategory.SELFIE_LIVENESS, "Consented Selfie", "Picha ya Uso (Kwa Ridhaa)", false),
    LIVENESS_FRAME(TrustDocumentCategory.SELFIE_LIVENESS, "Liveness Check Frame", "Uhakiki wa Uhai wa Uso", false);

    fun label(isSwahili: Boolean): String = if (isSwahili) labelSw else labelEn
}

enum class LegalEntityStructure(
    val labelEn: String,
    val labelSw: String,
    val requiresBeneficialOwnershipDeclaration: Boolean,
    val requiredBusinessDocTypes: Set<TrustDocumentType>
) {
    SOLE_PROPRIETORSHIP(
        labelEn = "Sole Proprietorship",
        labelSw = "Biashara ya Mtu Mmoja",
        requiresBeneficialOwnershipDeclaration = false,
        requiredBusinessDocTypes = setOf(TrustDocumentType.BUSINESS_LICENCE, TrustDocumentType.TIN_CERTIFICATE)
    ),
    PARTNERSHIP(
        labelEn = "Partnership",
        labelSw = "Ubia (Partnership)",
        requiresBeneficialOwnershipDeclaration = true,
        requiredBusinessDocTypes = setOf(
            TrustDocumentType.BRELA_CERTIFICATE,
            TrustDocumentType.BUSINESS_LICENCE,
            TrustDocumentType.TIN_CERTIFICATE
        )
    ),
    LIMITED_COMPANY(
        labelEn = "Limited Company",
        labelSw = "Kampuni (Ltd)",
        requiresBeneficialOwnershipDeclaration = true,
        requiredBusinessDocTypes = setOf(
            TrustDocumentType.BRELA_CERTIFICATE,
            TrustDocumentType.TIN_CERTIFICATE,
            TrustDocumentType.BUSINESS_LICENCE
        )
    ),
    NGO_TRUST(
        labelEn = "NGO / Trust",
        labelSw = "NGO / Taasisi",
        requiresBeneficialOwnershipDeclaration = true,
        requiredBusinessDocTypes = setOf(
            TrustDocumentType.BRELA_CERTIFICATE,
            TrustDocumentType.BOARD_RESOLUTION
        )
    ),
    COOPERATIVE(
        labelEn = "Cooperative / SACCOS",
        labelSw = "Ushirika / SACCOS",
        requiresBeneficialOwnershipDeclaration = true,
        requiredBusinessDocTypes = setOf(
            TrustDocumentType.BRELA_CERTIFICATE,
            TrustDocumentType.TIN_CERTIFICATE
        )
    ),
    CUSTOM(
        labelEn = "Custom Registered Entity",
        labelSw = "Muundo Maalum",
        requiresBeneficialOwnershipDeclaration = true,
        requiredBusinessDocTypes = setOf(TrustDocumentType.BUSINESS_LICENCE)
    )
}

enum class TrustRiskLevel(val labelEn: String, val labelSw: String, val severityRank: Int) {
    LOW("Low Risk", "Hatari Ndogo", 1),
    MEDIUM("Medium Risk", "Hatari ya Wastani", 2),
    HIGH("High Risk", "Hatari Kubwa", 3),
    CRITICAL("Critical Risk", "Hatari ya Juu Sana", 4);

    fun label(isSwahili: Boolean): String = if (isSwahili) labelSw else labelEn

    companion object {
        fun fromScore(score: Int): TrustRiskLevel = when {
            score >= 75 -> CRITICAL
            score >= 50 -> HIGH
            score >= 25 -> MEDIUM
            else -> LOW
        }
    }
}

enum class TrustVerificationMethod(val labelEn: String, val labelSw: String) {
    MANUAL_REVIEW("Manual Compliance Review", "Ukaguzi wa Afisa"),
    LOCAL_OCR_ASSISTED("OCR Assisted (Not Auto-Verified)", "Msaada wa OCR (Sio Uhakiki)"),
    AUTOMATED_PROVIDER("Automated KYC Provider", "Mtoa Huduma wa Kiotomatiki"),
    EXTERNAL_REGISTRY("External Registry Adapter", "Usajili wa Nje"),
    SANDBOX_SIMULATION("Sandbox / Non-Production Test", "Majaribio (Sandbox)")
}

enum class TrustProviderKind(val displayName: String, val isGovernmentRegistry: Boolean) {
    NIDA("NIDA (National Identification Authority)", true),
    BRELA("BRELA (Business Registrations & Licensing Agency)", true),
    TRA("TRA (Tanzania Revenue Authority TIN)", true),
    IDENTITY_PROVIDER("Approved Identity Verification Provider", false),
    DOCUMENT_PROVIDER("Approved Document Verification Provider", false),
    FACE_LIVENESS_PROVIDER("Optional Consented Biometric / Liveness Provider", false)
}

enum class TrustProviderMode(val labelEn: String) {
    DISABLED("Disabled"),
    MANUAL_VERIFICATION("Manual Verification Only"),
    SANDBOX("Sandbox Adapter (Non-Production)"),
    PRODUCTION("Configured Production Endpoint")
}

enum class TrustOwnerRole(val labelEn: String, val labelSw: String) {
    PROPRIETOR("Sole Proprietor", "Mmiliki Pekee"),
    BENEFICIAL_OWNER("Beneficial Owner (UBO)", "Mmiliki Mnufaika (UBO)"),
    DIRECTOR("Director / Board Member", "Mkurugenzi"),
    SHAREHOLDER("Shareholder", "Mwanahisa"),
    AUTHORIZED_REPRESENTATIVE("Authorized Representative", "Mwakilishi Aliyeidhinishwa")
}

enum class TrustDraftSyncState {
    LOCAL_ENCRYPTED_DRAFT,
    QUEUED_FOR_SYNC,
    SYNCING,
    SYNCED_SERVER_CONFIRMED,
    SYNC_CONFLICT_REVIEW,
    SYNC_FAILED
}

enum class TrustRetentionBasis(val labelEn: String, val minDays: Int) {
    PDPA_CONSENT("PDPA 2022 Consent-Based Processing", 365),
    AML_STATUTORY_5YR("AML/CFT Recordkeeping Readiness (5 Years)", 1825),
    CONTRACTUAL("Contractual Merchant Onboarding", 730),
    SELFIE_MINIMIZED("Biometric/Selfie Data Minimization (30 Days)", 30)
}

enum class DataSubjectRequestType(val labelEn: String, val labelSw: String) {
    ACCESS_EXPORT("Data Access & Export", "Ombi la Nakala ya Taarifa"),
    RECTIFICATION("Correction / Rectification", "Marekebisho ya Taarifa"),
    ERASURE_ANONYMIZATION("Erasure / Anonymization (Subject to AML Hold)", "Futa / Ficha Utambulisho"),
    CONSENT_WITHDRAWAL("Withdraw Optional Biometric/Marketing Consent", "Ondoa Ridhaa ya Hiari")
}

data class TrustRiskSignal(
    val code: String,
    val title: String,
    val detail: String,
    val weight: Int,
    val requiresHumanReview: Boolean = false,
    val isOverridden: Boolean = false,
    val overrideReason: String = ""
)

data class TrustRiskEvaluation(
    val score: Int,
    val level: TrustRiskLevel,
    val signals: List<TrustRiskSignal>,
    val requiresHumanReview: Boolean,
    val summary: String
)

data class TrustOcrExtractionResult(
    val rawTextPreview: String,
    val detectedDocumentType: TrustDocumentType?,
    val extractedFullName: String = "",
    val extractedNidaNumber: String = "",
    val extractedTinNumber: String = "",
    val extractedRegistrationNumber: String = "",
    val extractedDocumentNumber: String = "",
    val extractedExpiryDateIso: String = "",
    val qualityWarnings: List<String> = emptyList(),
    val fieldMismatches: List<String> = emptyList(),
    val confidenceScore: Float = 0f
) {
    /** Security invariant: OCR must NEVER auto-verify an identity or business. */
    val grantsVerification: Boolean get() = false
}

data class TrustVerificationPolicy(
    val requireMakerChecker: Boolean = true,
    val blockPosCashCheckoutIfUnverified: Boolean = false, // Always false by policy unless explicitly overridden in non-POS credit flows
    val gateCustomerCreditAboveMinor: Long = 0L,
    val expiryWarningDays: Int = 30,
    val requireConsentBeforeBiometricCapture: Boolean = true,
    val retainSelfieDays: Int = 30,
    val retainAmlAuditDays: Int = 1825
)

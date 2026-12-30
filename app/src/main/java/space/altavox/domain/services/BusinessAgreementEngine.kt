package space.altavox.domain.services

enum class AgreementType { RENTAL, LEASE, SALE, SERVICE_CONTRACT, EQUIPMENT_HIRE, LAND_OR_PROPERTY }
enum class AgreementStatus { DRAFT, PENDING_SIGNATURES, ACTIVE, SUSPENDED, EXPIRED, TERMINATED }

data class AgreementParty(val partyId: String, val displayName: String, val role: String) {
    init { require(partyId.isNotBlank() && displayName.isNotBlank() && role.isNotBlank()) }
}

data class BusinessAgreement(
    val id: String,
    val businessId: String,
    val type: AgreementType,
    val status: AgreementStatus,
    val reference: String,
    val parties: List<AgreementParty>,
    val startDateIso: String,
    val endDateIso: String?,
    val amountMinor: Long,
    val currencyCode: String,
    val signedPartyIds: Set<String> = emptySet(),
    val documentUri: String? = null,
    val updatedAtEpochMs: Long
)

object BusinessAgreementEngine {
    fun validate(agreement: BusinessAgreement) {
        require(agreement.id.isNotBlank() && agreement.businessId.isNotBlank() && agreement.reference.isNotBlank())
        require(agreement.parties.size >= 2) { "An agreement needs at least two parties." }
        require(agreement.parties.map { it.partyId }.distinct().size == agreement.parties.size) { "Agreement parties must be unique." }
        require(agreement.amountMinor >= 0L)
        require(agreement.currencyCode.matches(Regex("[A-Z]{3}"))) { "Currency must be an ISO 4217 code." }
        require(agreement.endDateIso == null || agreement.endDateIso >= agreement.startDateIso) { "End date cannot precede start date." }
        require(agreement.signedPartyIds.all { id -> agreement.parties.any { it.partyId == id } }) {
            "Only listed parties can sign this agreement."
        }
    }

    fun recordSignature(agreement: BusinessAgreement, partyId: String, nowEpochMs: Long): BusinessAgreement {
        validate(agreement)
        require(agreement.status == AgreementStatus.DRAFT || agreement.status == AgreementStatus.PENDING_SIGNATURES)
        require(agreement.parties.any { it.partyId == partyId }) { "Signer is not a party to this agreement." }
        require(nowEpochMs >= agreement.updatedAtEpochMs)
        val signatures = agreement.signedPartyIds + partyId
        val status = if (signatures.size == agreement.parties.size) AgreementStatus.ACTIVE else AgreementStatus.PENDING_SIGNATURES
        return agreement.copy(signedPartyIds = signatures, status = status, updatedAtEpochMs = nowEpochMs)
    }

    fun transition(agreement: BusinessAgreement, target: AgreementStatus, nowEpochMs: Long): BusinessAgreement {
        validate(agreement)
        require(nowEpochMs >= agreement.updatedAtEpochMs)
        val allowed = when (agreement.status) {
            AgreementStatus.DRAFT -> setOf(AgreementStatus.PENDING_SIGNATURES, AgreementStatus.TERMINATED)
            AgreementStatus.PENDING_SIGNATURES -> setOf(AgreementStatus.ACTIVE, AgreementStatus.TERMINATED)
            AgreementStatus.ACTIVE -> setOf(AgreementStatus.SUSPENDED, AgreementStatus.EXPIRED, AgreementStatus.TERMINATED)
            AgreementStatus.SUSPENDED -> setOf(AgreementStatus.ACTIVE, AgreementStatus.TERMINATED, AgreementStatus.EXPIRED)
            AgreementStatus.EXPIRED, AgreementStatus.TERMINATED -> emptySet()
        }
        require(target in allowed) { "Agreement transition is not allowed." }
        if (target == AgreementStatus.ACTIVE) require(agreement.signedPartyIds.size == agreement.parties.size) {
            "All parties must sign before activation."
        }
        return agreement.copy(status = target, updatedAtEpochMs = nowEpochMs)
    }
}

package space.altavox.domain.services

enum class BusinessDocumentType { CONTRACT, INVOICE, RECEIPT, IDENTITY, PROPERTY, VEHICLE, DELIVERY_NOTE, JOB_CARD, OTHER }
enum class BusinessDocumentStatus { DRAFT, PENDING_REVIEW, APPROVED, REJECTED, ARCHIVED }

data class BusinessDocument(
    val id: String,
    val businessId: String,
    val ownerRecordId: String,
    val type: BusinessDocumentType,
    val fileName: String,
    val contentUri: String,
    val checksumSha256: String,
    val status: BusinessDocumentStatus,
    val uploadedBy: String,
    val reviewedBy: String? = null,
    val reviewNote: String = "",
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

object BusinessDocumentEngine {
    fun validate(document: BusinessDocument) {
        require(document.id.isNotBlank() && document.businessId.isNotBlank() && document.ownerRecordId.isNotBlank())
        require(document.fileName.isNotBlank() && document.contentUri.isNotBlank() && document.uploadedBy.isNotBlank())
        require(document.checksumSha256.matches(Regex("[a-fA-F0-9]{64}"))) { "A SHA-256 checksum is required." }
        require(document.createdAtEpochMs >= 0L && document.updatedAtEpochMs >= document.createdAtEpochMs)
    }

    fun review(document: BusinessDocument, reviewerId: String, approve: Boolean, note: String, nowEpochMs: Long): BusinessDocument {
        validate(document)
        require(document.status == BusinessDocumentStatus.PENDING_REVIEW)
        require(reviewerId.isNotBlank() && reviewerId != document.uploadedBy) { "A different reviewer is required." }
        require(nowEpochMs >= document.updatedAtEpochMs)
        return document.copy(status = if (approve) BusinessDocumentStatus.APPROVED else BusinessDocumentStatus.REJECTED,
            reviewedBy = reviewerId, reviewNote = note, updatedAtEpochMs = nowEpochMs)
    }

    fun archive(document: BusinessDocument, actorId: String, nowEpochMs: Long): BusinessDocument {
        validate(document)
        require(actorId.isNotBlank() && nowEpochMs >= document.updatedAtEpochMs)
        require(document.status == BusinessDocumentStatus.APPROVED || document.status == BusinessDocumentStatus.REJECTED)
        return document.copy(status = BusinessDocumentStatus.ARCHIVED, updatedAtEpochMs = nowEpochMs)
    }
}

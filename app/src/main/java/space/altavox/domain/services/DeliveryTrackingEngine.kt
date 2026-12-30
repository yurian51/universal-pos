package space.altavox.domain.services

enum class DeliveryStatus { PENDING, ASSIGNED, PICKED_UP, IN_TRANSIT, DELIVERED, FAILED, RETURNED }

data class DeliveryProof(
    val recipientName: String,
    val confirmedBy: String,
    val note: String? = null,
    val evidenceReference: String? = null
) {
    init {
        require(recipientName.isNotBlank() && confirmedBy.isNotBlank())
    }
}

data class DeliveryJob(
    val id: String,
    val orderReference: String,
    val destination: String,
    val status: DeliveryStatus = DeliveryStatus.PENDING,
    val courierId: String? = null,
    val proof: DeliveryProof? = null,
    val failureReason: String? = null,
    val revision: Long = 0L
) {
    init {
        require(id.isNotBlank() && orderReference.isNotBlank() && destination.isNotBlank())
        require(revision >= 0L)
        require(status != DeliveryStatus.DELIVERED || proof != null)
        require(status != DeliveryStatus.FAILED || !failureReason.isNullOrBlank())
    }
}

data class DeliveryEvent(
    val deliveryId: String,
    val from: DeliveryStatus,
    val to: DeliveryStatus,
    val actorId: String,
    val note: String? = null
)

object DeliveryTrackingEngine {
    fun assign(job: DeliveryJob, courierId: String, actorId: String): Pair<DeliveryJob, DeliveryEvent> {
        require(job.status == DeliveryStatus.PENDING)
        require(courierId.isNotBlank() && actorId.isNotBlank())
        val updated = job.copy(status = DeliveryStatus.ASSIGNED, courierId = courierId,
            revision = Math.addExact(job.revision, 1L))
        return updated to DeliveryEvent(job.id, job.status, updated.status, actorId)
    }

    fun updateStatus(
        job: DeliveryJob, next: DeliveryStatus, actorId: String
    ): Pair<DeliveryJob, DeliveryEvent> {
        require(actorId.isNotBlank())
        val allowed = when (job.status) {
            DeliveryStatus.ASSIGNED -> setOf(DeliveryStatus.PICKED_UP, DeliveryStatus.FAILED)
            DeliveryStatus.PICKED_UP -> setOf(DeliveryStatus.IN_TRANSIT, DeliveryStatus.FAILED)
            DeliveryStatus.IN_TRANSIT -> setOf(DeliveryStatus.FAILED)
            DeliveryStatus.FAILED -> setOf(DeliveryStatus.RETURNED)
            else -> emptySet()
        }
        require(next in allowed) { "Invalid delivery status transition." }
        val updated = job.copy(status = next, revision = Math.addExact(job.revision, 1L))
        return updated to DeliveryEvent(job.id, job.status, next, actorId)
    }

    fun markDelivered(
        job: DeliveryJob, proof: DeliveryProof, actorId: String
    ): Pair<DeliveryJob, DeliveryEvent> {
        require(job.status == DeliveryStatus.IN_TRANSIT)
        require(actorId.isNotBlank())
        val updated = job.copy(status = DeliveryStatus.DELIVERED, proof = proof,
            revision = Math.addExact(job.revision, 1L))
        return updated to DeliveryEvent(job.id, job.status, updated.status, actorId)
    }

    fun markFailed(
        job: DeliveryJob, reason: String, actorId: String
    ): Pair<DeliveryJob, DeliveryEvent> {
        require(job.status == DeliveryStatus.ASSIGNED || job.status == DeliveryStatus.PICKED_UP ||
            job.status == DeliveryStatus.IN_TRANSIT)
        require(reason.isNotBlank() && actorId.isNotBlank())
        val updated = job.copy(status = DeliveryStatus.FAILED, failureReason = reason.trim(),
            revision = Math.addExact(job.revision, 1L))
        return updated to DeliveryEvent(job.id, job.status, updated.status, actorId, reason.trim())
    }
}

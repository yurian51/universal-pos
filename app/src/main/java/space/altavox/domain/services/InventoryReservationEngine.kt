package space.altavox.domain.services

data class InventoryPosition(
    val businessId: String,
    val productId: String,
    val onHandQuantity: Long,
    val reservedQuantity: Long = 0L
) {
    init {
        require(businessId.isNotBlank() && productId.isNotBlank())
        require(onHandQuantity >= 0L && reservedQuantity >= 0L)
        require(reservedQuantity <= onHandQuantity) { "Reserved stock cannot exceed on-hand stock." }
    }
    val availableQuantity: Long get() = onHandQuantity - reservedQuantity
}

enum class ReservationStatus { ACTIVE, PARTIALLY_FULFILLED, FULFILLED, RELEASED, EXPIRED }

data class InventoryReservation(
    val id: String,
    val businessId: String,
    val productId: String,
    val orderId: String,
    val quantity: Long,
    val fulfilledQuantity: Long = 0L,
    val status: ReservationStatus = ReservationStatus.ACTIVE,
    val expiresAtEpochMs: Long? = null
)

object InventoryReservationEngine {
    fun reserve(position: InventoryPosition, reservation: InventoryReservation): InventoryPosition {
        validate(reservation)
        require(position.businessId == reservation.businessId && position.productId == reservation.productId)
        require(reservation.status == ReservationStatus.ACTIVE && reservation.fulfilledQuantity == 0L)
        require(reservation.quantity <= position.availableQuantity) { "Insufficient available stock." }
        return position.copy(reservedQuantity = Math.addExact(position.reservedQuantity, reservation.quantity))
    }

    fun fulfil(position: InventoryPosition, reservation: InventoryReservation, quantity: Long): Pair<InventoryPosition, InventoryReservation> {
        validate(reservation)
        require(quantity > 0L && quantity <= reservation.quantity - reservation.fulfilledQuantity)
        require(reservation.status == ReservationStatus.ACTIVE || reservation.status == ReservationStatus.PARTIALLY_FULFILLED)
        val remainingReserved = reservation.quantity - reservation.fulfilledQuantity
        val nextPosition = position.copy(
            onHandQuantity = Math.subtractExact(position.onHandQuantity, quantity),
            reservedQuantity = Math.subtractExact(position.reservedQuantity, quantity)
        )
        val fulfilled = reservation.fulfilledQuantity + quantity
        val nextStatus = if (fulfilled == reservation.quantity) ReservationStatus.FULFILLED else ReservationStatus.PARTIALLY_FULFILLED
        require(quantity <= remainingReserved)
        return nextPosition to reservation.copy(fulfilledQuantity = fulfilled, status = nextStatus)
    }

    fun release(position: InventoryPosition, reservation: InventoryReservation): Pair<InventoryPosition, InventoryReservation> {
        validate(reservation)
        require(reservation.status == ReservationStatus.ACTIVE || reservation.status == ReservationStatus.PARTIALLY_FULFILLED)
        val outstanding = reservation.quantity - reservation.fulfilledQuantity
        require(position.reservedQuantity >= outstanding)
        return position.copy(reservedQuantity = position.reservedQuantity - outstanding) to
            reservation.copy(status = ReservationStatus.RELEASED)
    }

    private fun validate(r: InventoryReservation) {
        require(r.id.isNotBlank() && r.businessId.isNotBlank() && r.productId.isNotBlank() && r.orderId.isNotBlank())
        require(r.quantity > 0L && r.fulfilledQuantity in 0..r.quantity)
    }
}

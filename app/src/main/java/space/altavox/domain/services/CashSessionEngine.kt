package space.altavox.domain.services

enum class CashSessionStatus { OPEN, CLOSED }

data class CashMovement(
    val id: String,
    val amountMinor: Long,
    val direction: CashDirection,
    val reference: String,
    val actorId: String
) {
    init {
        require(id.isNotBlank() && reference.isNotBlank() && actorId.isNotBlank())
        require(amountMinor > 0L)
    }
}
enum class CashDirection { CASH_IN, CASH_OUT }

data class CashSession(
    val id: String,
    val cashierId: String,
    val openingFloatMinor: Long,
    val movements: List<CashMovement> = emptyList(),
    val status: CashSessionStatus = CashSessionStatus.OPEN,
    val countedClosingMinor: Long? = null,
    val closedBy: String? = null
) {
    init {
        require(id.isNotBlank() && cashierId.isNotBlank())
        require(openingFloatMinor >= 0L)
        require(movements.map { it.id }.distinct().size == movements.size)
        require(countedClosingMinor == null || countedClosingMinor >= 0L)
    }

    val expectedCashMinor: Long
        get() = movements.fold(openingFloatMinor) { balance, movement ->
            if (movement.direction == CashDirection.CASH_IN) Math.addExact(balance, movement.amountMinor)
            else Math.subtractExact(balance, movement.amountMinor).also {
                require(it >= 0L) { "Cash out exceeds available cash." }
            }
        }

    val varianceMinor: Long?
        get() = countedClosingMinor?.let { Math.subtractExact(it, expectedCashMinor) }
}

object CashSessionEngine {
    fun open(id: String, cashierId: String, openingFloatMinor: Long): CashSession =
        CashSession(id, cashierId, openingFloatMinor)

    fun record(session: CashSession, movement: CashMovement): CashSession {
        require(session.status == CashSessionStatus.OPEN) { "Cash session is closed." }
        require(session.movements.none { it.id == movement.id }) { "Duplicate movement ID." }
        val updated = session.copy(movements = session.movements + movement)
        updated.expectedCashMinor
        return updated
    }

    fun close(session: CashSession, countedClosingMinor: Long, actorId: String): CashSession {
        require(session.status == CashSessionStatus.OPEN)
        require(countedClosingMinor >= 0L && actorId.isNotBlank())
        require(session.cashierId != actorId) { "A different user must verify and close the cashier session." }
        return session.copy(status = CashSessionStatus.CLOSED,
            countedClosingMinor = countedClosingMinor, closedBy = actorId)
    }
}

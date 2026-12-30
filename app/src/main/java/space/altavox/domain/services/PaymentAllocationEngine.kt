package space.altavox.domain.services

data class PaymentAllocation(val invoiceId: String, val amountMinor: Long)
data class PaymentAllocationResult(
    val allocatedByInvoice: Map<String, Long>,
    val unallocatedAmountMinor: Long,
    val totalAllocatedMinor: Long
)

object PaymentAllocationEngine {
    /** Allocates a received payment across invoices without posting ledger entries. */
    fun allocate(receivedAmountMinor: Long, allocations: List<PaymentAllocation>): PaymentAllocationResult {
        require(receivedAmountMinor >= 0L) { "Received amount cannot be negative." }
        allocations.forEach {
            require(it.invoiceId.isNotBlank())
            require(it.amountMinor > 0L) { "Allocation amounts must be positive." }
        }
        require(allocations.map { it.invoiceId }.distinct().size == allocations.size) {
            "An invoice can appear only once per allocation request."
        }
        val total = allocations.fold(0L) { sum, item -> Math.addExact(sum, item.amountMinor) }
        require(total <= receivedAmountMinor) { "Allocations cannot exceed the received payment." }
        return PaymentAllocationResult(allocations.associate { it.invoiceId to it.amountMinor },
            receivedAmountMinor - total, total)
    }

    fun outstanding(invoiceTotalMinor: Long, paidMinor: Long, creditedMinor: Long = 0L): Long {
        require(invoiceTotalMinor >= 0L && paidMinor >= 0L && creditedMinor >= 0L)
        val settled = Math.addExact(paidMinor, creditedMinor)
        require(settled <= invoiceTotalMinor) { "Settlements exceed invoice total." }
        return invoiceTotalMinor - settled
    }
}

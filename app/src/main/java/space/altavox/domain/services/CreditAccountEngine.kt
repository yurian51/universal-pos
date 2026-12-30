package space.altavox.domain.services

data class CreditAccount(
    val id: String,
    val businessId: String,
    val customerId: String,
    val creditLimitMinor: Long,
    val principalOutstandingMinor: Long,
    val accruedChargesMinor: Long = 0L,
    val status: CreditStatus = CreditStatus.ACTIVE
)
enum class CreditStatus { ACTIVE, FROZEN, CLOSED }
data class CreditDrawdown(val accountId: String, val amountMinor: Long, val newPrincipalMinor: Long, val availableCreditMinor: Long)
data class CreditRepayment(val accountId: String, val receivedMinor: Long, val principalAppliedMinor: Long, val chargesAppliedMinor: Long, val unappliedMinor: Long)

object CreditAccountEngine {
    fun validate(account: CreditAccount) {
        require(account.id.isNotBlank() && account.businessId.isNotBlank() && account.customerId.isNotBlank())
        require(account.creditLimitMinor >= 0L && account.principalOutstandingMinor >= 0L && account.accruedChargesMinor >= 0L)
        require(account.principalOutstandingMinor <= account.creditLimitMinor) { "Principal exceeds credit limit." }
        require(account.status != CreditStatus.CLOSED || account.principalOutstandingMinor == 0L && account.accruedChargesMinor == 0L)
    }

    fun drawdown(account: CreditAccount, amountMinor: Long): CreditDrawdown {
        validate(account)
        require(account.status == CreditStatus.ACTIVE) { "Credit account is not active." }
        require(amountMinor > 0L)
        val principal = Math.addExact(account.principalOutstandingMinor, amountMinor)
        require(principal <= account.creditLimitMinor) { "Credit limit exceeded." }
        return CreditDrawdown(account.id, amountMinor, principal, account.creditLimitMinor - principal)
    }

    /** Repayment is applied to charges first, then principal; excess remains unapplied for review. */
    fun repay(account: CreditAccount, receivedMinor: Long): CreditRepayment {
        validate(account)
        require(account.status != CreditStatus.CLOSED)
        require(receivedMinor > 0L)
        val charges = minOf(receivedMinor, account.accruedChargesMinor)
        val afterCharges = receivedMinor - charges
        val principal = minOf(afterCharges, account.principalOutstandingMinor)
        return CreditRepayment(account.id, receivedMinor, principal, charges,
            afterCharges - principal)
    }
}

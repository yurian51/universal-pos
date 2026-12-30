package space.altavox.domain.services

enum class ServiceSubscriptionStatus { TRIAL, ACTIVE, PAST_DUE, PAUSED, CANCELLED, EXPIRED }

data class ServiceSubscription(
    val id: String,
    val tenantId: String,
    val customerId: String,
    val serviceId: String,
    val branchId: String,
    val cycle: ServiceBillingCycle,
    val amountPerCycleMinor: Long,
    val currencyCode: String,
    val nextDueEpochMs: Long,
    val status: ServiceSubscriptionStatus = ServiceSubscriptionStatus.ACTIVE,
    val lastBilledPeriodKey: String? = null,
    val revision: Long = 0L
) {
    init {
        require(id.isNotBlank() && tenantId.isNotBlank() && customerId.isNotBlank())
        require(serviceId.isNotBlank() && branchId.isNotBlank())
        require(cycle != ServiceBillingCycle.ONE_TIME)
        require(amountPerCycleMinor >= 0L)
        require(currencyCode.matches(Regex("[A-Z]{3}")))
        require(nextDueEpochMs >= 0L && revision >= 0L)
    }
}

data class SubscriptionBillingDecision(
    val subscription: ServiceSubscription,
    val shouldCreateInvoice: Boolean,
    val invoiceAmountMinor: Long?,
    val periodKey: String?
)

object ServiceSubscriptionEngine {
    fun evaluateDue(
        subscription: ServiceSubscription,
        nowEpochMs: Long,
        periodKey: String
    ): SubscriptionBillingDecision {
        require(nowEpochMs >= 0L) { "Evaluation time cannot be negative." }
        require(periodKey.isNotBlank())
        val eligible = subscription.status == ServiceSubscriptionStatus.ACTIVE ||
            subscription.status == ServiceSubscriptionStatus.PAST_DUE
        val due = eligible && nowEpochMs >= subscription.nextDueEpochMs &&
            subscription.lastBilledPeriodKey != periodKey
        return SubscriptionBillingDecision(subscription, due,
            if (due) subscription.amountPerCycleMinor else null,
            if (due) periodKey else null)
    }

    /** Call only after the invoice has been durably created using a unique subscription+period key. */
    fun markBilled(
        subscription: ServiceSubscription,
        periodKey: String,
        nextDueEpochMs: Long
    ): ServiceSubscription {
        require(subscription.status == ServiceSubscriptionStatus.ACTIVE ||
            subscription.status == ServiceSubscriptionStatus.PAST_DUE)
        require(periodKey.isNotBlank() && periodKey != subscription.lastBilledPeriodKey)
        require(nextDueEpochMs > subscription.nextDueEpochMs)
        return subscription.copy(nextDueEpochMs = nextDueEpochMs,
            status = ServiceSubscriptionStatus.ACTIVE,
            lastBilledPeriodKey = periodKey,
            revision = Math.addExact(subscription.revision, 1L))
    }

    fun transition(
        subscription: ServiceSubscription,
        target: ServiceSubscriptionStatus
    ): ServiceSubscription {
        val allowed = when (subscription.status) {
            ServiceSubscriptionStatus.TRIAL -> setOf(ServiceSubscriptionStatus.ACTIVE, ServiceSubscriptionStatus.CANCELLED)
            ServiceSubscriptionStatus.ACTIVE -> setOf(ServiceSubscriptionStatus.PAST_DUE, ServiceSubscriptionStatus.PAUSED,
                ServiceSubscriptionStatus.CANCELLED, ServiceSubscriptionStatus.EXPIRED)
            ServiceSubscriptionStatus.PAST_DUE -> setOf(ServiceSubscriptionStatus.ACTIVE, ServiceSubscriptionStatus.PAUSED,
                ServiceSubscriptionStatus.CANCELLED, ServiceSubscriptionStatus.EXPIRED)
            ServiceSubscriptionStatus.PAUSED -> setOf(ServiceSubscriptionStatus.ACTIVE, ServiceSubscriptionStatus.CANCELLED)
            ServiceSubscriptionStatus.CANCELLED, ServiceSubscriptionStatus.EXPIRED -> emptySet()
        }
        require(target in allowed) { "Subscription transition is not allowed." }
        return subscription.copy(status = target, revision = Math.addExact(subscription.revision, 1L))
    }
}

package space.altavox.domain.services

enum class ServiceMarketplaceCategory(val displayName: String) {
    STATIONERY_OFFICE("Stationery & Office Services"),
    COMPUTER_IT("Computer & IT Services"),
    DIGITAL_INTERNET("Internet & Digital Services"),
    PROPERTY_REAL_ESTATE("Land, Property & Real Estate"),
    VEHICLE_TRANSPORT("Vehicle & Transport Services"),
    LEGAL_DOCUMENTATION("Legal & Contract Documentation"),
    FINANCIAL_BUSINESS("Financial & Business Support"),
    GRAPHIC_CREATIVE("Graphic Design & Creative Services"),
    PHOTOGRAPHY_MEDIA("Photography & Media Services"),
    EDUCATION_ACADEMIC("Education & Academic Services"),
    MOBILE_PHONE("Mobile Phone Services"),
    NETWORKING_TELECOM("Networking & Telecommunications"),
    CONSTRUCTION_ENGINEERING("Construction & Engineering"),
    AGRICULTURE_LIVESTOCK("Agriculture & Livestock"),
    CLEANING_MAINTENANCE("Cleaning & Maintenance"),
    RENTAL_EQUIPMENT("Rental & Equipment Hire"),
    EVENTS_HOSPITALITY("Events & Hospitality"),
    HEALTH_WELLNESS("Health & Wellness Support"),
    LOGISTICS_DELIVERY("Logistics & Delivery"),
    GOVERNMENT_ADMIN("Government & Administrative Assistance"),
    INSURANCE_RISK("Insurance & Risk Management"),
    BEAUTY_PERSONAL_CARE("Beauty & Personal Care"),
    WATER_ENERGY_ENVIRONMENT("Water, Energy & Environmental"),
    SECURITY_SAFETY("Security & Safety"),
    PROFESSIONAL_OTHER("Other Professional Services")
}

enum class ServiceMarketplaceVisibility { PRIVATE, TENANT_CUSTOMERS, PUBLIC_MARKETPLACE }

data class MarketplaceServiceListing(
    val tenantId: String,
    val branchId: String,
    val serviceId: String,
    val category: ServiceMarketplaceCategory,
    val title: String,
    val description: String,
    val visibility: ServiceMarketplaceVisibility,
    val acceptingBookings: Boolean,
    val active: Boolean = true
) {
    init {
        require(tenantId.isNotBlank() && branchId.isNotBlank() && serviceId.isNotBlank())
        require(title.isNotBlank() && description.isNotBlank())
    }
}

object ServiceMarketplaceEngine {
    fun visibleListings(
        listings: List<MarketplaceServiceListing>,
        requestingTenantId: String?,
        includePublic: Boolean
    ): List<MarketplaceServiceListing> = listings.filter { listing ->
        listing.active && when (listing.visibility) {
            ServiceMarketplaceVisibility.PRIVATE -> requestingTenantId == listing.tenantId
            ServiceMarketplaceVisibility.TENANT_CUSTOMERS -> requestingTenantId == listing.tenantId
            ServiceMarketplaceVisibility.PUBLIC_MARKETPLACE -> includePublic
        }
    }

    fun validateBookingRequest(
        listing: MarketplaceServiceListing,
        requestedServiceId: String,
        requestingTenantId: String? = null
    ) {
        require(listing.active && listing.acceptingBookings) { "Service is not accepting bookings." }
        require(listing.serviceId == requestedServiceId) { "Requested service does not match listing." }
        require(listing.visibility != ServiceMarketplaceVisibility.PRIVATE) {
            "Private services cannot be booked from the marketplace."
        }
        if (listing.visibility == ServiceMarketplaceVisibility.TENANT_CUSTOMERS) {
            require(requestingTenantId == listing.tenantId) {
                "Service is only available within its tenant."
            }
        }
    }
}

enum class ServiceQueueStatus { WAITING, CALLED, IN_SERVICE, COMPLETED, CANCELLED, NO_SHOW }

data class ServiceQueueTicket(
    val id: String,
    val tenantId: String,
    val branchId: String,
    val serviceId: String,
    val customerId: String,
    val queueNumber: Long,
    val status: ServiceQueueStatus = ServiceQueueStatus.WAITING,
    val createdEpochMs: Long
) {
    init {
        require(id.isNotBlank() && tenantId.isNotBlank() && branchId.isNotBlank())
        require(serviceId.isNotBlank() && customerId.isNotBlank())
        require(queueNumber > 0L && createdEpochMs >= 0L)
    }
}

object ServiceQueueEngine {
    fun transition(ticket: ServiceQueueTicket, target: ServiceQueueStatus): ServiceQueueTicket {
        val allowed = when (ticket.status) {
            ServiceQueueStatus.WAITING -> setOf(ServiceQueueStatus.CALLED, ServiceQueueStatus.CANCELLED)
            ServiceQueueStatus.CALLED -> setOf(ServiceQueueStatus.IN_SERVICE, ServiceQueueStatus.CANCELLED, ServiceQueueStatus.NO_SHOW)
            ServiceQueueStatus.IN_SERVICE -> setOf(ServiceQueueStatus.COMPLETED)
            ServiceQueueStatus.COMPLETED, ServiceQueueStatus.CANCELLED, ServiceQueueStatus.NO_SHOW -> emptySet()
        }
        require(target in allowed) { "Queue transition is not allowed." }
        return ticket.copy(status = target)
    }

    /** Returns a 1-based position among waiting tickets for the same tenant, branch and service. */
    fun positionInQueue(ticket: ServiceQueueTicket, tickets: List<ServiceQueueTicket>): Int? {
        if (ticket.status != ServiceQueueStatus.WAITING) return null
        val ordered = tickets.asSequence()
            .filter {
                it.tenantId == ticket.tenantId && it.branchId == ticket.branchId &&
                    it.serviceId == ticket.serviceId && it.status == ServiceQueueStatus.WAITING
            }
            .sortedWith(compareBy<ServiceQueueTicket> { it.queueNumber }.thenBy { it.createdEpochMs })
            .toList()
        val index = ordered.indexOfFirst { it.id == ticket.id }
        return if (index < 0) null else index + 1
    }

    fun nextWaiting(tickets: List<ServiceQueueTicket>, tenantId: String, branchId: String): ServiceQueueTicket? =
        tickets.asSequence()
            .filter { it.tenantId == tenantId && it.branchId == branchId && it.status == ServiceQueueStatus.WAITING }
            .minWithOrNull(compareBy<ServiceQueueTicket> { it.queueNumber }.thenBy { it.createdEpochMs })
}

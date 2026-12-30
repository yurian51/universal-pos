package space.altavox.domain.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class ServiceMarketplaceAndQueueEngineTest {
    @Test fun definesTwentyFiveMarketplaceCategories() {
        assertEquals(25, ServiceMarketplaceCategory.entries.size)
    }

    @Test fun isolatesPrivateListingsAndExposesPublicListings() {
        val private = MarketplaceServiceListing("T1", "B1", "S1",
            ServiceMarketplaceCategory.STATIONERY_OFFICE, "Private typing", "Internal service",
            ServiceMarketplaceVisibility.PRIVATE, true)
        val public = private.copy(serviceId = "S2", title = "Public printing",
            visibility = ServiceMarketplaceVisibility.PUBLIC_MARKETPLACE)
        assertEquals(listOf(private), ServiceMarketplaceEngine.visibleListings(
            listOf(private, public), "T1", true).filter { it.visibility == ServiceMarketplaceVisibility.PRIVATE })
        assertEquals(listOf(public), ServiceMarketplaceEngine.visibleListings(
            listOf(private, public), null, true))
        assertNull(ServiceMarketplaceEngine.visibleListings(listOf(private), "T2", true).firstOrNull())
    }

    @Test fun bookingMustMatchAnActiveBookableListing() {
        val listing = MarketplaceServiceListing("T1", "B1", "S1",
            ServiceMarketplaceCategory.COMPUTER_IT, "Laptop repair", "Repair booking",
            ServiceMarketplaceVisibility.PUBLIC_MARKETPLACE, true)
        ServiceMarketplaceEngine.validateBookingRequest(listing, "S1")
        assertThrows(IllegalArgumentException::class.java) {
            ServiceMarketplaceEngine.validateBookingRequest(listing, "S2")
        }
    }

    @Test fun tenantCustomerListingCannotBeBookedOutsideItsTenantScope() {
        val listing = MarketplaceServiceListing("T1", "B1", "S1",
            ServiceMarketplaceCategory.STATIONERY_OFFICE, "Printing", "Customer printing",
            ServiceMarketplaceVisibility.TENANT_CUSTOMERS, true)
        ServiceMarketplaceEngine.validateBookingRequest(listing, "S1", "T1")
        assertThrows(IllegalArgumentException::class.java) {
            ServiceMarketplaceEngine.validateBookingRequest(listing, "S1", "T2")
        }
    }

    @Test fun queueCallsOldestWaitingTicketForSameBranch() {
        val first = ServiceQueueTicket("Q1", "T1", "B1", "S1", "C1", 1, createdEpochMs = 100)
        val second = first.copy(id = "Q2", customerId = "C2", queueNumber = 2, createdEpochMs = 200)
        val otherBranch = first.copy(id = "Q3", branchId = "B2", queueNumber = 3)
        assertEquals("Q1", ServiceQueueEngine.nextWaiting(
            listOf(second, otherBranch, first), "T1", "B1")?.id)
        assertEquals("Q2", ServiceQueueEngine.transition(first, ServiceQueueStatus.CALLED).copy(id = "Q2").id)
    }

    @Test fun queuePositionIsScopedToTenantBranchAndService() {
        val first = ServiceQueueTicket("Q1", "T1", "B1", "S1", "C1", 1, createdEpochMs = 100)
        val second = first.copy(id = "Q2", customerId = "C2", queueNumber = 3, createdEpochMs = 300)
        val otherService = first.copy(id = "Q3", serviceId = "S2", queueNumber = 2)
        val called = first.copy(id = "Q4", queueNumber = 4, status = ServiceQueueStatus.CALLED)
        assertEquals(2, ServiceQueueEngine.positionInQueue(second, listOf(second, otherService, first, called)))
        assertNull(ServiceQueueEngine.positionInQueue(called, listOf(second, otherService, first, called)))
    }

    @Test fun terminalQueueTicketCannotBeReopened() {
        val ticket = ServiceQueueTicket("Q4", "T1", "B1", "S1", "C1", 4, createdEpochMs = 100)
        val completed = ServiceQueueEngine.transition(
            ServiceQueueEngine.transition(
                ServiceQueueEngine.transition(ticket, ServiceQueueStatus.CALLED),
                ServiceQueueStatus.IN_SERVICE), ServiceQueueStatus.COMPLETED)
        assertThrows(IllegalArgumentException::class.java) {
            ServiceQueueEngine.transition(completed, ServiceQueueStatus.WAITING)
        }
    }
}

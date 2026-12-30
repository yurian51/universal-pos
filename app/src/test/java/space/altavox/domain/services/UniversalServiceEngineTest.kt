package space.altavox.domain.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class UniversalServiceEngineTest {
    private fun service(tenant: String = "TENANT-A", branch: String = "BR-1") =
        UniversalServiceEngine.enableForTenant(tenant, setOf(branch),
            UniversalServiceDefinition("SVC-PRINT", "PRINT-A4", "A4 Printing", "STATIONERY",
                "Print one A4 page", "Page"), 500, 150)

    @Test fun tenantPriceOverridesMasterSuggestionAndBranchIsEnforced() {
        val configured = service()
        assertEquals(500L, configured.sellingPriceMinor)
        UniversalServiceEngine.validateSale(configured, "TENANT-A", "BR-1")
        assertThrows(IllegalArgumentException::class.java) {
            UniversalServiceEngine.validateSale(configured, "TENANT-B", "BR-1")
        }
        assertThrows(IllegalArgumentException::class.java) {
            UniversalServiceEngine.validateSale(configured, "TENANT-A", "BR-2")
        }
    }

    @Test fun supportsTenantCustomAndRecurringServices() {
        val custom = UniversalServiceEngine.createCustomService("TENANT-A", setOf("BR-1"),
            "CLEAN-01", "CLEAN-01", "Office Cleaning", "CLEANING",
            "Scheduled office cleaning", "Visit", 25000,
            billingCycle = ServiceBillingCycle.MONTHLY, requiresBooking = true)
        assertEquals(true, custom.custom)
        assertEquals(ServiceBillingCycle.MONTHLY, custom.definition.billingCycle)
        assertEquals("CUSTOM:CLEAN-01", custom.definition.id)
    }

    @Test fun calculatesBundleAndCommissionWithoutLosingMoney() {
        val print = service()
        val scan = UniversalServiceEngine.enableForTenant("TENANT-A", setOf("BR-1"),
            UniversalServiceDefinition("SVC-SCAN", "SCAN-A4", "A4 Scanning", "DIGITAL",
                "Scan one A4 page", "Page"), 300)
        val bundle = ServiceBundle("B-1", "TENANT-A", "Print and Scan",
            listOf(ServiceBundleLine("SVC-PRINT", 2), ServiceBundleLine("SVC-SCAN", 1)), 1100)
        assertEquals(1100L, UniversalServiceEngine.calculateBundlePrice(bundle, listOf(print, scan)))
        val split = UniversalServiceEngine.splitCommission(10001,
            ServiceCommissionRule("SVC-PRINT", 6000, 3000, 1000))
        assertEquals(10001L, split.businessAmountMinor + split.providerAmountMinor + split.platformAmountMinor)
    }

    @Test fun commissionMustTotalOneHundredPercent() {
        assertThrows(IllegalArgumentException::class.java) {
            ServiceCommissionRule("SVC-1", 5000, 3000, 1000)
        }
    }
}

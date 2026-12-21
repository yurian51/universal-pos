package space.altavox.ui.screens.engines

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import space.altavox.domain.model.BusinessMember
import space.altavox.domain.model.PosRole
import space.altavox.ui.PosUiState

class GlobalCommandSearchPermissionTest {
    @Test
    fun routesRequireTheirBusinessPermissions() {
        val salesperson = PosUiState(activeMember = BusinessMember(role = PosRole.SALESPERSON.name))

        assertTrue(salesperson.canAccessCommandRoute("POS"))
        assertTrue(salesperson.canAccessCommandRoute("CRM_SUPPLY"))
        assertFalse(salesperson.canAccessCommandRoute("TREASURY"))
        assertFalse(salesperson.canAccessCommandRoute("REPORTS:PROFIT_AND_LOSS"))
        assertFalse(salesperson.canAccessCommandRoute("PROFIT_PROTECTION"))
        assertFalse(salesperson.canAccessCommandRoute("UNREGISTERED_DESTINATION"))
        assertTrue(salesperson.canSearchProducts())
        assertTrue(salesperson.canSearchSales())
        assertTrue(salesperson.canSearchCustomers())
        assertFalse(salesperson.canSearchSuppliers())
        assertFalse(salesperson.canSearchRiskAlerts())
    }

    @Test
    fun inventoryStaffCannotOpenSalesOrCheckoutFromSearch() {
        val inventoryManager = PosUiState(activeMember = BusinessMember(role = PosRole.INVENTORY_MANAGER.name))

        assertTrue(inventoryManager.canAccessCommandRoute("INVENTORY"))
        assertFalse(inventoryManager.canAccessCommandRoute("POS"))
        assertTrue(inventoryManager.canAccessCommandRoute("CRM_SUPPLY"))
        assertFalse(inventoryManager.canSearchProducts())
        assertFalse(inventoryManager.canSearchSales())
        assertFalse(inventoryManager.canSearchCustomers())
        assertTrue(inventoryManager.canSearchSuppliers())
        assertTrue(inventoryManager.canSearchRiskAlerts())
        assertTrue(inventoryManager.canAccessCommandRoute("OMNIA_ACTION_CENTER"))
        assertFalse(PosUiState().canAccessCommandRoute("OMNIA_ACTION_CENTER"))
    }
}

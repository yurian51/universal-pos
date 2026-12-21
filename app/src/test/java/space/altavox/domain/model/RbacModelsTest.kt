package space.altavox.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RbacModelsTest {

    @Test
    fun `tenant admin and business owner receive all granular permissions while legacy super admin fails closed`() {
        val tenantAdmin = BusinessMember(
            id = "m1",
            userId = "u1",
            role = PosRole.ADMIN.name,
            isActive = true
        )
        val owner = BusinessMember(
            id = "m2",
            userId = "u2",
            role = PosRole.BUSINESS_OWNER.name,
            isActive = true
        )
        val legacySuperAdmin = BusinessMember(
            id = "m3",
            userId = "u3",
            role = "Super Administrator",
            isActive = true
        )

        assertEquals(PosRole.PLATFORM_SUPER_ADMIN, RolePermissionMatrix.resolveRole(legacySuperAdmin.role))
        PosPermission.entries.forEach { perm ->
            if (perm == PosPermission.SMS_MANAGE_RESELLER) {
                assertFalse("Tenant Admin must NOT receive platform reseller permission", RolePermissionMatrix.hasPermission(tenantAdmin, perm))
                assertFalse("Business Owner must NOT receive platform reseller permission", RolePermissionMatrix.hasPermission(owner, perm))
            } else {
                assertTrue("Tenant Admin missing $perm", RolePermissionMatrix.hasPermission(tenantAdmin, perm))
                assertTrue("Business Owner missing $perm", RolePermissionMatrix.hasPermission(owner, perm))
            }
            assertFalse("Legacy Super Admin should fail closed for $perm", RolePermissionMatrix.hasPermission(legacySuperAdmin, perm))
        }
    }

    @Test
    fun `role matrix enforces distinct permissions for cashier, salesperson, accountant, inventory manager, branch manager, and auditor`() {
        val cashier = BusinessMember(userId = "c1", role = PosRole.CASHIER.name, isActive = true)
        assertTrue(RolePermissionMatrix.hasPermission(cashier, PosPermission.VIEW_SALES))
        assertTrue(RolePermissionMatrix.hasPermission(cashier, PosPermission.CREATE_SALES))
        assertTrue(RolePermissionMatrix.hasPermission(cashier, PosPermission.ACCESS_FINANCIALS))
        assertFalse(RolePermissionMatrix.hasPermission(cashier, PosPermission.APPLY_DISCOUNTS))
        assertFalse(RolePermissionMatrix.hasPermission(cashier, PosPermission.PROCESS_REFUNDS))
        assertFalse(RolePermissionMatrix.hasPermission(cashier, PosPermission.MANAGE_EMPLOYEES))
        assertTrue(RolePermissionMatrix.hasPermission(cashier, PosPermission.REPORT_QHSE))
        assertFalse(RolePermissionMatrix.hasPermission(cashier, PosPermission.VIEW_QHSE))
        assertFalse(RolePermissionMatrix.hasPermission(cashier, PosPermission.MANAGE_QHSE))

        val salesperson = BusinessMember(userId = "s1", role = PosRole.SALESPERSON.name, isActive = true)
        assertTrue(RolePermissionMatrix.hasPermission(salesperson, PosPermission.CREATE_SALES))
        assertTrue(RolePermissionMatrix.hasPermission(salesperson, PosPermission.APPLY_DISCOUNTS))
        assertFalse(RolePermissionMatrix.hasPermission(salesperson, PosPermission.MANAGE_INVENTORY))
        assertFalse(RolePermissionMatrix.hasPermission(salesperson, PosPermission.ACCESS_FINANCIALS))

        val accountant = BusinessMember(userId = "a1", role = PosRole.ACCOUNTANT.name, isActive = true)
        assertTrue(RolePermissionMatrix.hasPermission(accountant, PosPermission.VIEW_REPORTS))
        assertTrue(RolePermissionMatrix.hasPermission(accountant, PosPermission.ACCESS_FINANCIALS))
        assertTrue(RolePermissionMatrix.hasPermission(accountant, PosPermission.MANAGE_ACCOUNTING))
        assertFalse(RolePermissionMatrix.hasPermission(accountant, PosPermission.CREATE_SALES))
        assertFalse(RolePermissionMatrix.hasPermission(accountant, PosPermission.MANAGE_EMPLOYEES))

        val inventoryMgr = BusinessMember(userId = "i1", role = PosRole.INVENTORY_MANAGER.name, isActive = true)
        assertTrue(RolePermissionMatrix.hasPermission(inventoryMgr, PosPermission.MANAGE_INVENTORY))
        assertTrue(RolePermissionMatrix.hasPermission(inventoryMgr, PosPermission.VIEW_REPORTS))
        assertTrue(RolePermissionMatrix.hasPermission(inventoryMgr, PosPermission.REPORT_QHSE))
        assertTrue(RolePermissionMatrix.hasPermission(inventoryMgr, PosPermission.VIEW_QHSE))
        assertTrue(RolePermissionMatrix.hasPermission(inventoryMgr, PosPermission.MANAGE_QHSE))
        assertFalse(RolePermissionMatrix.hasPermission(inventoryMgr, PosPermission.CREATE_SALES))
        assertFalse(RolePermissionMatrix.hasPermission(inventoryMgr, PosPermission.PROCESS_REFUNDS))

        val branchMgr = BusinessMember(userId = "b1", role = PosRole.BRANCH_MANAGER.name, isActive = true)
        assertTrue(RolePermissionMatrix.hasPermission(branchMgr, PosPermission.PROCESS_REFUNDS))
        assertTrue(RolePermissionMatrix.hasPermission(branchMgr, PosPermission.EDIT_TRANSACTIONS))
        assertFalse(RolePermissionMatrix.hasPermission(branchMgr, PosPermission.MANAGE_EMPLOYEES))

        val auditor = BusinessMember(userId = "au1", role = PosRole.AUDITOR.name, isActive = true)
        assertTrue(RolePermissionMatrix.hasPermission(auditor, PosPermission.VIEW_SALES))
        assertTrue(RolePermissionMatrix.hasPermission(auditor, PosPermission.VIEW_REPORTS))
        assertTrue(RolePermissionMatrix.hasPermission(auditor, PosPermission.ACCESS_FINANCIALS))
        assertTrue(RolePermissionMatrix.hasPermission(auditor, PosPermission.VIEW_QHSE))
        assertFalse(RolePermissionMatrix.hasPermission(auditor, PosPermission.REPORT_QHSE))
        assertFalse(RolePermissionMatrix.hasPermission(auditor, PosPermission.MANAGE_QHSE))
        assertFalse(RolePermissionMatrix.hasPermission(auditor, PosPermission.CREATE_SALES))
        assertFalse(RolePermissionMatrix.hasPermission(auditor, PosPermission.MANAGE_INVENTORY))
    }

    @Test
    fun `explicit member permissions override role defaults and inactive users are denied`() {
        val restrictedSales = BusinessMember(
            userId = "s2",
            role = PosRole.SALESPERSON.name,
            permissions = listOf(PosPermission.VIEW_SALES.name, PosPermission.CREATE_SALES.name),
            isActive = true
        )
        assertTrue(RolePermissionMatrix.hasPermission(restrictedSales, PosPermission.CREATE_SALES))
        assertFalse(RolePermissionMatrix.hasPermission(restrictedSales, PosPermission.APPLY_DISCOUNTS))

        val deactivatedOwner = BusinessMember(
            userId = "o1",
            role = PosRole.BUSINESS_OWNER.name,
            isActive = false
        )
        assertFalse(RolePermissionMatrix.hasPermission(deactivatedOwner, PosPermission.VIEW_SALES))
        assertFalse(RolePermissionMatrix.hasPermission(null, PosPermission.VIEW_SALES))
    }
}

package com.example.domain.model

enum class PosRole(val label: String) {
    PLATFORM_SUPER_ADMIN("Platform Super Admin"),
    ORGANIZATION_OWNER("Organization Owner"),
    BUSINESS_OWNER("Business Owner"),
    GENERAL_MANAGER("General Manager"),
    BRANCH_MANAGER("Branch Manager"),
    ACCOUNTANT("Accountant"),
    FINANCE_MANAGER("Finance Manager"),
    INVENTORY_MANAGER("Inventory Manager"),
    WAREHOUSE_MANAGER("Warehouse Manager"),
    CASHIER("Cashier"),
    SALESPERSON("Salesperson"),
    PROCUREMENT_OFFICER("Procurement Officer"),
    AUDITOR("Auditor"),
    CUSTOMER_SUPPORT("Customer Support")
}

enum class PosPermission(val label: String) {
    VIEW_SALES("View Sales & Quotations"),
    CREATE_SALES("Create Sales & Checkout"),
    EDIT_TRANSACTIONS("Edit / Cancel Parked Transactions"),
    APPLY_DISCOUNTS("Apply Discounts"),
    PROCESS_REFUNDS("Process Refunds & Exchanges"),
    MANAGE_INVENTORY("Manage Products & Inventory"),
    VIEW_REPORTS("View Reports & Analytics"),
    MANAGE_EMPLOYEES("Manage Employees & Roles"),
    ACCESS_FINANCIALS("Access Finance & Cash Drawer"),
    MANAGE_ACCOUNTING("Manage Double-Entry Ledger"),
    MANAGE_SETTINGS("Manage Business & Industry Settings"),
    DISPENSE_PRESCRIPTION("Dispense Controlled Prescriptions")
}

object RolePermissionMatrix {
    fun defaultPermissionsFor(role: PosRole): Set<PosPermission> = when (role) {
        PosRole.PLATFORM_SUPER_ADMIN,
        PosRole.ORGANIZATION_OWNER,
        PosRole.BUSINESS_OWNER -> PosPermission.entries.toSet()

        PosRole.GENERAL_MANAGER -> PosPermission.entries.toSet() - PosPermission.MANAGE_SETTINGS

        PosRole.BRANCH_MANAGER -> setOf(
            PosPermission.VIEW_SALES,
            PosPermission.CREATE_SALES,
            PosPermission.EDIT_TRANSACTIONS,
            PosPermission.APPLY_DISCOUNTS,
            PosPermission.PROCESS_REFUNDS,
            PosPermission.MANAGE_INVENTORY,
            PosPermission.VIEW_REPORTS,
            PosPermission.ACCESS_FINANCIALS,
            PosPermission.DISPENSE_PRESCRIPTION
        )

        PosRole.FINANCE_MANAGER,
        PosRole.ACCOUNTANT -> setOf(
            PosPermission.VIEW_SALES,
            PosPermission.VIEW_REPORTS,
            PosPermission.ACCESS_FINANCIALS,
            PosPermission.MANAGE_ACCOUNTING
        )

        PosRole.INVENTORY_MANAGER,
        PosRole.WAREHOUSE_MANAGER -> setOf(
            PosPermission.MANAGE_INVENTORY,
            PosPermission.VIEW_REPORTS
        )

        PosRole.PROCUREMENT_OFFICER -> setOf(
            PosPermission.MANAGE_INVENTORY,
            PosPermission.VIEW_REPORTS,
            PosPermission.ACCESS_FINANCIALS
        )

        PosRole.CASHIER -> setOf(
            PosPermission.VIEW_SALES,
            PosPermission.CREATE_SALES,
            PosPermission.ACCESS_FINANCIALS
        )

        PosRole.SALESPERSON -> setOf(
            PosPermission.VIEW_SALES,
            PosPermission.CREATE_SALES,
            PosPermission.APPLY_DISCOUNTS
        )

        PosRole.AUDITOR -> setOf(
            PosPermission.VIEW_SALES,
            PosPermission.VIEW_REPORTS,
            PosPermission.ACCESS_FINANCIALS
        )

        PosRole.CUSTOMER_SUPPORT -> setOf(
            PosPermission.VIEW_SALES,
            PosPermission.PROCESS_REFUNDS
        )
    }

    fun hasPermission(member: BusinessMember?, permission: PosPermission): Boolean {
        if (member == null || !member.isActive) return false
        if (member.role == PosRole.PLATFORM_SUPER_ADMIN.name ||
            member.role == PosRole.ORGANIZATION_OWNER.name ||
            member.role == PosRole.BUSINESS_OWNER.name ||
            member.role == "SUPER_ADMIN"
        ) {
            return true
        }
        return member.permissions.contains(permission.name)
    }
}

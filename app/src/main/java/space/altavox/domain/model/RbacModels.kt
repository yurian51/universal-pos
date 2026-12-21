package space.altavox.domain.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class BusinessInvitation(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val businessName: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val inviteeEmail: String = "",
    val inviteeEmailHash: String = "",
    val inviteeName: String = "",
    val role: String = PosRole.CASHIER.name,
    val branchId: String = "",
    val permissions: List<String> = emptyList(),
    val status: String = "PENDING", // PENDING, ACCEPTED, DECLINED, REVOKED
    val invitedByUid: String = "",
    val invitedByName: String = "",
    val acceptedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CustomRoleTemplate(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val description: String = "",
    val baseRole: String = PosRole.CASHIER.name,
    val permissions: List<String> = emptyList(),
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RegisteredDevice(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val deviceId: String = "",
    val deviceName: String = "",
    val osVersion: String = "",
    val appVersion: String = "",
    val userId: String = "",
    val userName: String = "",
    val branchId: String = "",
    val status: String = "ACTIVE", // ACTIVE, REVOKED
    val isRevoked: Boolean = false,
    val revokedByUid: String = "",
    val revokedReason: String = "",
    val lastActiveEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

object PlatformAdminAccess {
    const val CLAIM_NAME = "platform_admin"

    val ALLOWED_ADMIN_EMAILS: Set<String> = setOf(
        "altavoxtechnologies@gmail.com",
        "yurianarshad@gmail.com"
    )

    fun isAllowedAdminEmail(email: String?): Boolean {
        val normalized = email?.trim()?.lowercase(java.util.Locale.ROOT).orEmpty()
        return normalized in ALLOWED_ADMIN_EMAILS
    }

    fun isVerifiedPlatformAdminUser(
        email: String?,
        isEmailVerified: Boolean,
        signInProvider: String? = "google.com"
    ): Boolean {
        if (!isEmailVerified) return false
        if (signInProvider != null && signInProvider != "google.com") return false
        return isAllowedAdminEmail(email)
    }

    fun isPlatformAdminClaim(claims: Map<String, Any?>): Boolean {
        val email = claims["email"] as? String
        val emailVerified = claims["email_verified"] == true
        val provider = ((claims["firebase"] as? Map<*, *>)?.get("sign_in_provider") as? String)
        return isVerifiedPlatformAdminUser(
            email = email,
            isEmailVerified = emailVerified,
            signInProvider = provider
        )
    }
}

enum class PosRole(val label: String) {
    /** Legacy serialized value only. Platform authority comes from trusted claims, never tenant RBAC. */
    @Deprecated("Platform admin is not a tenant role; legacy values fail closed.")
    PLATFORM_SUPER_ADMIN("Legacy Platform Admin"),
    ORGANIZATION_OWNER("Organization Owner"),
    BUSINESS_OWNER("Business Owner"),
    ADMIN("Admin"),
    MANAGER("Manager"),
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
    CUSTOMER_SUPPORT("Customer Support"),
    COMPLIANCE_OFFICER("Compliance Officer"),
    VERIFICATION_AGENT("Verification Agent")
}

/**
 * Simplified 4-preset role taxonomy layered directly over the 14+ granular enterprise roles.
 */
enum class CoreRolePreset(
    val label: String,
    val description: String,
    val mappedRole: PosRole
) {
    ADMIN(
        label = "Admin",
        description = "Full workspace, billing, inventory, finance, tax, users & backup control",
        mappedRole = PosRole.ADMIN
    ),
    CASHIER(
        label = "Cashier",
        description = "Fast billing, receipts, customer lookup, stock scanning & cash drawer shifts",
        mappedRole = PosRole.CASHIER
    ),
    ACCOUNTANT(
        label = "Accountant",
        description = "Reports, balance sheet, taxes, party statements, reconciliation, cheques & loans",
        mappedRole = PosRole.ACCOUNTANT
    ),
    VIEWER(
        label = "Viewer",
        description = "Read-only audit access to transactions, stock & reports with zero mutations",
        mappedRole = PosRole.AUDITOR
    );

    companion object {
        fun fromPosRole(role: PosRole?): CoreRolePreset = when (role) {
            PosRole.PLATFORM_SUPER_ADMIN -> VIEWER
            PosRole.ORGANIZATION_OWNER,
            PosRole.BUSINESS_OWNER,
            PosRole.ADMIN,
            PosRole.GENERAL_MANAGER,
            PosRole.MANAGER,
            PosRole.BRANCH_MANAGER -> ADMIN
            PosRole.ACCOUNTANT,
            PosRole.FINANCE_MANAGER,
            PosRole.COMPLIANCE_OFFICER -> ACCOUNTANT
            PosRole.CASHIER,
            PosRole.SALESPERSON,
            PosRole.INVENTORY_MANAGER,
            PosRole.WAREHOUSE_MANAGER,
            PosRole.PROCUREMENT_OFFICER,
            PosRole.CUSTOMER_SUPPORT,
            PosRole.VERIFICATION_AGENT -> CASHIER
            PosRole.AUDITOR, null -> VIEWER
        }
    }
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
    DISPENSE_PRESCRIPTION("Dispense Controlled Prescriptions"),
    VIEW_INTELLIGENCE("View BI Analytics & Health Score"),
    RUN_SIMULATIONS("Run Digital Twin Simulations"),
    MANAGE_RISK_ALERTS("Investigate & Resolve Profit Protection Alerts"),
    REPORT_QHSE("Report Workplace Safety Events"),
    VIEW_QHSE("View QHSE Events & Actions"),
    MANAGE_QHSE("Manage QHSE Corrective Actions"),
    USE_COMMAND_CENTER("Use Team Command Center & Channels"),
    MANAGE_MARKETPLACE("Configure Marketplace Integrations"),
    MANAGE_PRODUCTION("Manage BOMs & Production Orders"),
    APPROVE_REPLENISHMENT("Approve Auto-Replenishment Purchase Orders"),
    EDIT_POS_PRICE("Override Item Price at POS"),
    VOID_SALE("Void Completed Sales"),
    APPLY_CREDIT("Approve Customer Credit Sales"),
    REOPEN_HELD_BILL("Reopen / Resume Held Bills"),
    VIEW_CUSTOMER_DEBTS("View Customer Credit & Debt Ledgers"),
    RECORD_DEBT_PAYMENTS("Record Customer Debt Installment Payments"),
    MANAGE_CREDIT_LIMITS("Manage Customer Credit Limits & Hold Status"),
    REVERSE_PAYMENTS("Reverse Customer Debt Payments"),
    EXPORT_DEBT_STATEMENTS("Export Customer Debt Statements & Aging"),
    MANAGE_DEBT_RECOVERY("Manage Debt Escalation & Promises to Pay"),
    PAPER_INVENTORY_VIEW("View Paper Inventory & Lots"),
    PAPER_PURCHASE_CREATE("Record Paper Purchases & Reams"),
    PAPER_CONSUMPTION_VIEW("View Paper Consumption Logs"),
    PAPER_CONSUMPTION_RECORD("Record Photocopy & Print Paper Usage"),
    PAPER_OFFICE_USAGE_CREATE("Record Internal Office Paper Usage"),
    PAPER_ADJUSTMENT_CREATE("Create Paper Stock Adjustments & Wastage"),
    PAPER_ADJUSTMENT_APPROVE("Approve Paper Adjustments & Lot Exhaustion"),
    PAPER_COST_VIEW("View Paper Unit Cost & Margin Data"),
    PAPER_REPORTS_VIEW("View & Export Paper Cost Reports"),
    PAPER_AUDIT_VIEW("View Paper Movement Audit Trail"),
    PAPER_SETTINGS_MANAGE("Manage Paper Ream & Allocation Settings"),
    TRUST_VIEW("View Universal Trust KYC/KYB & Compliance Cases"),
    TRUST_SUBMIT_KYC("Submit & Edit Individual KYC Verification"),
    TRUST_SUBMIT_KYB("Submit & Edit Business KYB & Ownership"),
    TRUST_REVIEW_CASES("Inspect KYC/KYB Cases & Run Verification Checks"),
    TRUST_APPROVE_CASES("Approve, Reject or Escalate KYC/KYB Cases"),
    TRUST_MANAGE_RISK("Manage Risk Assessments & Sanctions Overrides"),
    TRUST_VIEW_DOCUMENTS("Decrypt & Inspect Sensitive Identity Documents"),
    TRUST_EXPORT_AUDIT("Export Compliance & Audit Trails"),
    TRUST_MANAGE_SETTINGS("Manage Trust Policies, Providers & Retention"),
    SMS_VIEW("View SMS Center, Logs & Delivery Status"),
    SMS_SEND("Send Individual SMS Messages & Reminders"),
    SMS_SEND_BULK("Send Bulk SMS Campaigns"),
    SMS_MANAGE_TEMPLATES("Manage SMS Templates & Automations"),
    SMS_MANAGE_SETTINGS("Manage SMS Gateway Settings & Sender IDs"),
    SMS_MANAGE_RESELLER("Manage SMS Reseller & Platform Keys"),
    FIMIPAY_VIEW("View FimiPay Transactions & Dashboard"),
    FIMIPAY_INITIATE_PAYMENT("Initiate FimiPay Payments & Links"),
    FIMIPAY_VERIFY_TRANSACTION("Verify FimiPay Transaction Status"),
    FIMIPAY_REQUEST_REFUND("Request FimiPay Refunds"),
    FIMIPAY_APPROVE_REFUND("Approve & Post FimiPay Refunds"),
    FIMIPAY_MANAGE_SETTLEMENTS("Manage FimiPay Settlements & Reconciliation"),
    FIMIPAY_EXPORT_AUDIT("Export FimiPay Audit Trail"),
    FIMIPAY_MANAGE_SETTINGS("Manage FimiPay Gateway Configuration")
}

object RolePermissionMatrix {
    fun defaultPermissionsFor(role: PosRole): Set<PosPermission> = when (role) {
        PosRole.PLATFORM_SUPER_ADMIN -> emptySet()
        PosRole.ORGANIZATION_OWNER,
        PosRole.BUSINESS_OWNER,
        PosRole.ADMIN -> PosPermission.entries.toSet() - PosPermission.SMS_MANAGE_RESELLER

        PosRole.GENERAL_MANAGER -> PosPermission.entries.toSet() -
            setOf(
                PosPermission.MANAGE_SETTINGS,
                PosPermission.SMS_MANAGE_RESELLER,
                PosPermission.FIMIPAY_MANAGE_SETTINGS,
                PosPermission.FIMIPAY_APPROVE_REFUND,
                PosPermission.FIMIPAY_MANAGE_SETTLEMENTS
            )

        PosRole.MANAGER -> PosPermission.entries.toSet() -
            setOf(
                PosPermission.MANAGE_SETTINGS,
                PosPermission.MANAGE_EMPLOYEES,
                PosPermission.TRUST_MANAGE_SETTINGS,
                PosPermission.SMS_MANAGE_SETTINGS,
                PosPermission.SMS_MANAGE_RESELLER,
                PosPermission.FIMIPAY_MANAGE_SETTINGS,
                PosPermission.FIMIPAY_APPROVE_REFUND,
                PosPermission.FIMIPAY_MANAGE_SETTLEMENTS
            )

        PosRole.BRANCH_MANAGER -> setOf(
            PosPermission.VIEW_SALES,
            PosPermission.CREATE_SALES,
            PosPermission.EDIT_TRANSACTIONS,
            PosPermission.APPLY_DISCOUNTS,
            PosPermission.PROCESS_REFUNDS,
            PosPermission.MANAGE_INVENTORY,
            PosPermission.VIEW_REPORTS,
            PosPermission.ACCESS_FINANCIALS,
            PosPermission.DISPENSE_PRESCRIPTION,
            PosPermission.VIEW_INTELLIGENCE,
            PosPermission.RUN_SIMULATIONS,
            PosPermission.MANAGE_RISK_ALERTS,
            PosPermission.REPORT_QHSE,
            PosPermission.VIEW_QHSE,
            PosPermission.MANAGE_QHSE,
            PosPermission.USE_COMMAND_CENTER,
            PosPermission.MANAGE_PRODUCTION,
            PosPermission.APPROVE_REPLENISHMENT,
            PosPermission.EDIT_POS_PRICE,
            PosPermission.VOID_SALE,
            PosPermission.APPLY_CREDIT,
            PosPermission.REOPEN_HELD_BILL,
            PosPermission.VIEW_CUSTOMER_DEBTS,
            PosPermission.RECORD_DEBT_PAYMENTS,
            PosPermission.MANAGE_CREDIT_LIMITS,
            PosPermission.REVERSE_PAYMENTS,
            PosPermission.EXPORT_DEBT_STATEMENTS,
            PosPermission.MANAGE_DEBT_RECOVERY,
            PosPermission.PAPER_INVENTORY_VIEW,
            PosPermission.PAPER_PURCHASE_CREATE,
            PosPermission.PAPER_CONSUMPTION_VIEW,
            PosPermission.PAPER_CONSUMPTION_RECORD,
            PosPermission.PAPER_OFFICE_USAGE_CREATE,
            PosPermission.PAPER_ADJUSTMENT_CREATE,
            PosPermission.PAPER_ADJUSTMENT_APPROVE,
            PosPermission.PAPER_COST_VIEW,
            PosPermission.PAPER_REPORTS_VIEW,
            PosPermission.PAPER_AUDIT_VIEW,
            PosPermission.TRUST_VIEW,
            PosPermission.TRUST_SUBMIT_KYC,
            PosPermission.TRUST_SUBMIT_KYB,
            PosPermission.TRUST_REVIEW_CASES,
            PosPermission.TRUST_VIEW_DOCUMENTS,
            PosPermission.SMS_VIEW,
            PosPermission.SMS_SEND,
            PosPermission.SMS_SEND_BULK,
            PosPermission.SMS_MANAGE_TEMPLATES,
            PosPermission.FIMIPAY_VIEW,
            PosPermission.FIMIPAY_INITIATE_PAYMENT,
            PosPermission.FIMIPAY_VERIFY_TRANSACTION,
            PosPermission.FIMIPAY_REQUEST_REFUND
        )

        PosRole.FINANCE_MANAGER,
        PosRole.ACCOUNTANT -> setOf(
            PosPermission.VIEW_SALES,
            PosPermission.VIEW_REPORTS,
            PosPermission.ACCESS_FINANCIALS,
            PosPermission.MANAGE_ACCOUNTING,
            PosPermission.VIEW_INTELLIGENCE,
            PosPermission.RUN_SIMULATIONS,
            PosPermission.MANAGE_RISK_ALERTS,
            PosPermission.VIEW_QHSE,
            PosPermission.USE_COMMAND_CENTER,
            PosPermission.VIEW_CUSTOMER_DEBTS,
            PosPermission.RECORD_DEBT_PAYMENTS,
            PosPermission.MANAGE_CREDIT_LIMITS,
            PosPermission.EXPORT_DEBT_STATEMENTS,
            PosPermission.MANAGE_DEBT_RECOVERY,
            PosPermission.PAPER_INVENTORY_VIEW,
            PosPermission.PAPER_CONSUMPTION_VIEW,
            PosPermission.PAPER_COST_VIEW,
            PosPermission.PAPER_REPORTS_VIEW,
            PosPermission.PAPER_AUDIT_VIEW,
            PosPermission.TRUST_VIEW,
            PosPermission.TRUST_EXPORT_AUDIT,
            PosPermission.SMS_VIEW,
            PosPermission.SMS_SEND,
            PosPermission.FIMIPAY_VIEW,
            PosPermission.FIMIPAY_VERIFY_TRANSACTION,
            PosPermission.FIMIPAY_REQUEST_REFUND,
            PosPermission.FIMIPAY_APPROVE_REFUND,
            PosPermission.FIMIPAY_MANAGE_SETTLEMENTS,
            PosPermission.FIMIPAY_EXPORT_AUDIT
        )

        PosRole.INVENTORY_MANAGER,
        PosRole.WAREHOUSE_MANAGER -> setOf(
            PosPermission.MANAGE_INVENTORY,
            PosPermission.VIEW_REPORTS,
            PosPermission.VIEW_INTELLIGENCE,
            PosPermission.REPORT_QHSE,
            PosPermission.VIEW_QHSE,
            PosPermission.MANAGE_QHSE,
            PosPermission.USE_COMMAND_CENTER,
            PosPermission.MANAGE_PRODUCTION,
            PosPermission.APPROVE_REPLENISHMENT,
            PosPermission.PAPER_INVENTORY_VIEW,
            PosPermission.PAPER_PURCHASE_CREATE,
            PosPermission.PAPER_CONSUMPTION_VIEW,
            PosPermission.PAPER_CONSUMPTION_RECORD,
            PosPermission.PAPER_OFFICE_USAGE_CREATE,
            PosPermission.PAPER_ADJUSTMENT_CREATE,
            PosPermission.PAPER_COST_VIEW,
            PosPermission.PAPER_REPORTS_VIEW,
            PosPermission.PAPER_AUDIT_VIEW
        )

        PosRole.PROCUREMENT_OFFICER -> setOf(
            PosPermission.MANAGE_INVENTORY,
            PosPermission.VIEW_REPORTS,
            PosPermission.ACCESS_FINANCIALS,
            PosPermission.VIEW_INTELLIGENCE,
            PosPermission.REPORT_QHSE,
            PosPermission.VIEW_QHSE,
            PosPermission.USE_COMMAND_CENTER,
            PosPermission.APPROVE_REPLENISHMENT,
            PosPermission.PAPER_INVENTORY_VIEW,
            PosPermission.PAPER_PURCHASE_CREATE,
            PosPermission.PAPER_COST_VIEW,
            PosPermission.PAPER_REPORTS_VIEW
        )

        PosRole.CASHIER -> setOf(
            PosPermission.VIEW_SALES,
            PosPermission.CREATE_SALES,
            PosPermission.REPORT_QHSE,
            PosPermission.ACCESS_FINANCIALS,
            PosPermission.USE_COMMAND_CENTER,
            PosPermission.APPLY_CREDIT,
            PosPermission.REOPEN_HELD_BILL,
            PosPermission.VIEW_CUSTOMER_DEBTS,
            PosPermission.RECORD_DEBT_PAYMENTS,
            PosPermission.PAPER_INVENTORY_VIEW,
            PosPermission.PAPER_CONSUMPTION_VIEW,
            PosPermission.PAPER_CONSUMPTION_RECORD,
            PosPermission.PAPER_OFFICE_USAGE_CREATE,
            PosPermission.TRUST_SUBMIT_KYC,
            PosPermission.SMS_VIEW,
            PosPermission.SMS_SEND,
            PosPermission.FIMIPAY_VIEW,
            PosPermission.FIMIPAY_INITIATE_PAYMENT
        )

        PosRole.SALESPERSON -> setOf(
            PosPermission.VIEW_SALES,
            PosPermission.CREATE_SALES,
            PosPermission.REPORT_QHSE,
            PosPermission.APPLY_DISCOUNTS,
            PosPermission.APPLY_CREDIT,
            PosPermission.REOPEN_HELD_BILL,
            PosPermission.VIEW_CUSTOMER_DEBTS,
            PosPermission.RECORD_DEBT_PAYMENTS,
            PosPermission.USE_COMMAND_CENTER,
            PosPermission.PAPER_INVENTORY_VIEW,
            PosPermission.PAPER_CONSUMPTION_VIEW,
            PosPermission.PAPER_CONSUMPTION_RECORD,
            PosPermission.TRUST_SUBMIT_KYC,
            PosPermission.SMS_VIEW,
            PosPermission.SMS_SEND,
            PosPermission.FIMIPAY_VIEW,
            PosPermission.FIMIPAY_INITIATE_PAYMENT
        )

        PosRole.AUDITOR -> setOf(
            PosPermission.VIEW_SALES,
            PosPermission.VIEW_QHSE,
            PosPermission.VIEW_REPORTS,
            PosPermission.ACCESS_FINANCIALS,
            PosPermission.VIEW_INTELLIGENCE,
            PosPermission.MANAGE_RISK_ALERTS,
            PosPermission.USE_COMMAND_CENTER,
            PosPermission.VIEW_CUSTOMER_DEBTS,
            PosPermission.EXPORT_DEBT_STATEMENTS,
            PosPermission.PAPER_INVENTORY_VIEW,
            PosPermission.PAPER_CONSUMPTION_VIEW,
            PosPermission.PAPER_COST_VIEW,
            PosPermission.PAPER_REPORTS_VIEW,
            PosPermission.PAPER_AUDIT_VIEW,
            PosPermission.TRUST_VIEW,
            PosPermission.TRUST_EXPORT_AUDIT,
            PosPermission.SMS_VIEW,
            PosPermission.FIMIPAY_VIEW,
            PosPermission.FIMIPAY_EXPORT_AUDIT
        )

        PosRole.CUSTOMER_SUPPORT -> setOf(
            PosPermission.VIEW_SALES,
            PosPermission.REPORT_QHSE,
            PosPermission.PROCESS_REFUNDS,
            PosPermission.USE_COMMAND_CENTER,
            PosPermission.VIEW_CUSTOMER_DEBTS,
            PosPermission.PAPER_INVENTORY_VIEW,
            PosPermission.PAPER_CONSUMPTION_VIEW,
            PosPermission.TRUST_VIEW,
            PosPermission.TRUST_SUBMIT_KYC,
            PosPermission.SMS_VIEW,
            PosPermission.SMS_SEND
        )

        PosRole.COMPLIANCE_OFFICER -> setOf(
            PosPermission.VIEW_REPORTS,
            PosPermission.USE_COMMAND_CENTER,
            PosPermission.MANAGE_RISK_ALERTS,
            PosPermission.TRUST_VIEW,
            PosPermission.TRUST_SUBMIT_KYC,
            PosPermission.TRUST_SUBMIT_KYB,
            PosPermission.TRUST_REVIEW_CASES,
            PosPermission.TRUST_APPROVE_CASES,
            PosPermission.TRUST_MANAGE_RISK,
            PosPermission.TRUST_VIEW_DOCUMENTS,
            PosPermission.TRUST_EXPORT_AUDIT,
            PosPermission.TRUST_MANAGE_SETTINGS
        )

        PosRole.VERIFICATION_AGENT -> setOf(
            PosPermission.USE_COMMAND_CENTER,
            PosPermission.TRUST_VIEW,
            PosPermission.TRUST_SUBMIT_KYC,
            PosPermission.TRUST_SUBMIT_KYB,
            PosPermission.TRUST_REVIEW_CASES,
            PosPermission.TRUST_VIEW_DOCUMENTS
        )
    }

    fun resolveRole(rawRole: String?): PosRole? {
        val clean = rawRole?.trim().orEmpty()
        if (clean.isEmpty()) return null
        PosRole.entries.firstOrNull { it.name.equals(clean, ignoreCase = true) }?.let { return it }
        PosRole.entries.firstOrNull { it.label.equals(clean, ignoreCase = true) }?.let { return it }
        return when (clean.uppercase().replace(' ', '_').replace('-', '_')) {
            "SUPER_ADMIN", "SUPER_ADMINISTRATOR", "ROOT_ADMIN" -> PosRole.PLATFORM_SUPER_ADMIN
            "OWNER" -> PosRole.BUSINESS_OWNER
            "ADMIN", "ADMINISTRATOR", "STORE_ADMIN" -> PosRole.ADMIN
            "MANAGER", "STORE_MANAGER" -> PosRole.MANAGER
            "VIEWER", "READ_ONLY" -> PosRole.AUDITOR
            "COMPLIANCE", "MLRO", "KYC_OFFICER" -> PosRole.COMPLIANCE_OFFICER
            "VERIFIER", "KYC_AGENT", "ONBOARDING_AGENT" -> PosRole.VERIFICATION_AGENT
            else -> null
        }
    }

    fun effectivePermissions(member: BusinessMember?): Set<PosPermission> {
        if (member == null || !member.isActive) return emptySet()
        val parsedRole = resolveRole(member.role)
        // Legacy serialized platform role must never become tenant authority.
        if (parsedRole == PosRole.PLATFORM_SUPER_ADMIN) return emptySet()
        if (parsedRole == PosRole.ORGANIZATION_OWNER ||
            parsedRole == PosRole.BUSINESS_OWNER ||
            parsedRole == PosRole.ADMIN
        ) {
            return PosPermission.entries.toSet() - PosPermission.SMS_MANAGE_RESELLER
        }
        if (member.permissions.isNotEmpty()) {
            return member.permissions.mapNotNull { name ->
                PosPermission.entries.firstOrNull { it.name == name }
            }.filter { it != PosPermission.SMS_MANAGE_RESELLER }.toSet()
        }
        return parsedRole?.let { defaultPermissionsFor(it) } ?: emptySet()
    }

    fun hasPermission(member: BusinessMember?, permission: PosPermission): Boolean {
        if (member == null || !member.isActive) return false
        val parsedRole = resolveRole(member.role)
        // Platform authority is claim/session scoped and cannot authorize tenant RBAC.
        if (parsedRole == PosRole.PLATFORM_SUPER_ADMIN) return false
        // Platform reseller SMS keys are exclusively gated on verified platform admin claims.
        if (permission == PosPermission.SMS_MANAGE_RESELLER) return false
        if (parsedRole == PosRole.ORGANIZATION_OWNER ||
            parsedRole == PosRole.BUSINESS_OWNER ||
            parsedRole == PosRole.ADMIN
        ) {
            return true
        }
        if (member.permissions.isNotEmpty()) {
            if (member.permissions.contains(permission.name)) return true
            // Backward compatibility: legacy member permission lists granted EDIT_TRANSACTIONS for held bills
            if (permission == PosPermission.REOPEN_HELD_BILL &&
                member.permissions.contains(PosPermission.EDIT_TRANSACTIONS.name)
            ) {
                return true
            }
            return false
        }
        return parsedRole != null && defaultPermissionsFor(parsedRole).contains(permission)
    }

    fun maxDiscountPctFor(member: BusinessMember?, business: Business?, actorUid: String = ""): Int {
        if (business != null && actorUid.isNotBlank() && business.ownerId == actorUid) return 100
        if (member == null || !member.isActive) return 0
        val parsedRole = resolveRole(member.role)
        val cashierCap = (business?.cashierMaxDiscountPct ?: 5L).toInt().coerceIn(0, 100)
        val managerCap = (business?.managerMaxDiscountPct ?: 20L).toInt().coerceIn(0, 100)
        return when (parsedRole) {
            PosRole.PLATFORM_SUPER_ADMIN -> 0
            PosRole.ORGANIZATION_OWNER,
            PosRole.BUSINESS_OWNER,
            PosRole.ADMIN -> 100
            PosRole.GENERAL_MANAGER,
            PosRole.MANAGER,
            PosRole.BRANCH_MANAGER -> managerCap
            PosRole.SALESPERSON -> if (hasPermission(member, PosPermission.APPLY_DISCOUNTS)) {
                managerCap.coerceAtMost(10).coerceAtLeast(cashierCap)
            } else 0
            PosRole.CASHIER -> if (hasPermission(member, PosPermission.APPLY_DISCOUNTS)) cashierCap else 0
            else -> if (hasPermission(member, PosPermission.APPLY_DISCOUNTS)) cashierCap else 0
        }
    }
}

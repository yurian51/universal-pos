package space.altavox.domain.catalog

import space.altavox.domain.catalog.FeatureClassification.BUSINESS_TYPE_CONFIGURABLE
import space.altavox.domain.catalog.FeatureClassification.CORE_REQUIRED
import space.altavox.domain.catalog.FeatureClassification.EXTERNAL_PROVIDER_REQUIRED
import space.altavox.domain.catalog.FeatureClassification.NEXT_PHASE
import space.altavox.domain.catalog.FeatureClassification.SUBSCRIPTION_TIER
import space.altavox.domain.catalog.FeatureRepoStatus.IMPLEMENTED
import space.altavox.domain.catalog.FeatureRepoStatus.PARTIAL
import space.altavox.domain.catalog.FeatureRepoStatus.PLANNED
import space.altavox.domain.catalog.FeatureRepoStatus.PROVIDER_REQUIRED
import space.altavox.domain.model.IndustryCapability

/**
 * Master Feature Specification v1.0 — Domains DOM-01 through DOM-11.
 * Every status reflects verified source files in this repository.
 */
internal object MasterFeatureSpecDomainsA {
    val entries: List<FeatureSpecEntry> = listOf(
        // DOM-01: Sales & POS Terminal
        FeatureSpecEntry("POS-001", SpecDomain.DOM_01_POS, "Checkout", "One-Tap Fast Cashier Terminal", "Skrini ya Mauzo ya Haraka", CORE_REQUIRED, IMPLEMENTED, true, "PosTerminalScreen.kt / POS", "CREATE_SALES", "FULL_OFFLINE", "Cashier role gated; totals computed in integer minor units", industryCapability = IndustryCapability.CORE_POS, testEvidence = "PosCalculator / UI modularization"),
        FeatureSpecEntry("POS-002", SpecDomain.DOM_01_POS, "Checkout", "Cash, Credit, Partial & Split Payments", "Malipo ya Taslimu, Mkopo & Mseto", CORE_REQUIRED, IMPLEMENTED, true, "PosTerminalDialogs.kt / POS", "CREATE_SALES, APPLY_CREDIT", "QUEUE_AND_SYNC", "Credit requires APPLY_CREDIT permission and customer record"),
        FeatureSpecEntry("POS-003", SpecDomain.DOM_01_POS, "Discounts", "Role-Capped Line & Cart Discounts", "Punguzo la Bidhaa & Bili kwa Kikomo", CORE_REQUIRED, IMPLEMENTED, true, "RbacModels.kt / PosTerminalScreen", "APPLY_DISCOUNTS", "FULL_OFFLINE", "Enforces cashier/manager maxDiscountPctFor + PIN override", testEvidence = "RbacModelsTest"),
        FeatureSpecEntry("POS-004", SpecDomain.DOM_01_POS, "Orders", "Hold, Park & Reopen Bills", "Hifadhi na Fungua Bili Tena", CORE_REQUIRED, IMPLEMENTED, true, "parked_carts (Room) / POS", "REOPEN_HELD_BILL", "FULL_OFFLINE", "Preserved locally in Room with branch scope"),
        FeatureSpecEntry("POS-005", SpecDomain.DOM_01_POS, "Returns", "Refunds, Exchanges & Void with Auth", "Marejesho & Kufuta Mauzo kwa Ruhusa", CORE_REQUIRED, IMPLEMENTED, true, "SaleDocumentsScreen.kt / Action Engine", "PROCESS_REFUNDS, VOID_SALE", "QUEUE_AND_SYNC", "Manager PIN + immutable audit trail"),
        FeatureSpecEntry("POS-006", SpecDomain.DOM_01_POS, "Quotes", "Quotations & Invoice Documents", "Nukuu za Bei & Ankara", CORE_REQUIRED, IMPLEMENTED, true, "SaleDocumentsScreen.kt / DOCUMENTS", "VIEW_SALES", "QUEUE_AND_SYNC", "Converted orders preserve sourceSaleDocId traceability"),
        FeatureSpecEntry("POS-007", SpecDomain.DOM_01_POS, "Shifts", "Cash Drawer Shifts & Z-Report", "Zamu za Droo ya Fedha & Z-Report", CORE_REQUIRED, IMPLEMENTED, true, "CashInHandPanel.kt / FinanceScreen", "ACCESS_FINANCIALS", "FULL_OFFLINE", "Variance logged per cashier and branch"),
        FeatureSpecEntry("POS-008", SpecDomain.DOM_01_POS, "Self-Checkout", "Customer-Facing Kiosk & Self-Checkout", "Kiosk ya Mteja Kujihudumia", NEXT_PHASE, PLANNED, false, "N/A — Planned", "CREATE_SALES", "NOT_YET", "Requires dedicated kiosk lock mode & payment terminal SDK"),

        // DOM-02: Product & Catalog
        FeatureSpecEntry("CAT-001", SpecDomain.DOM_02_CATALOG, "SKU", "Product Master, SKU, Barcode & Pricing Tiers", "Bidhaa, SKU, Barcode & Bei za Jumla/Rejareja", CORE_REQUIRED, IMPLEMENTED, true, "ProductListScreen.kt / cached_products", "MANAGE_INVENTORY", "FULL_OFFLINE", "Retail/wholesale/cost prices audited"),
        FeatureSpecEntry("CAT-002", SpecDomain.DOM_02_CATALOG, "Images", "Local Compressed Image Lifecycle & Sync", "Picha za Bidhaa & Usawazishaji", CORE_REQUIRED, IMPLEMENTED, true, "CatalogImageLifecycleRepository.kt", "MANAGE_INVENTORY", "QUEUE_AND_SYNC", "Zero broad storage permissions; Photo Picker flow"),
        FeatureSpecEntry("CAT-003", SpecDomain.DOM_02_CATALOG, "Bulk", "Bulk Operations Studio (IF/THEN + Rollback)", "Marekebisho ya Wingi & Rollback", SUBSCRIPTION_TIER, IMPLEMENTED, true, "BulkOperationsStudioEngine.kt / ENTERPRISE_V4_STUDIO", "MANAGE_INVENTORY", "FULL_OFFLINE", "Diff preview, rollback JSON, CSV export, owner guard", testEvidence = "EnterpriseV4P1EnginesTest"),
        FeatureSpecEntry("CAT-004", SpecDomain.DOM_02_CATALOG, "Import", "Data Import & Migration Studio (ETL)", "Uingizaji wa Data (CSV/JSON/XML)", SUBSCRIPTION_TIER, IMPLEMENTED, true, "DataImportStudioEngine.kt / ENTERPRISE_V4_STUDIO", "MANAGE_INVENTORY", "FULL_OFFLINE", "TZ +255 normalization, idempotency, checkpoints, rollback", testEvidence = "EnterpriseV4P1EnginesTest"),
        FeatureSpecEntry("CAT-005", SpecDomain.DOM_02_CATALOG, "Variants", "Size/Color Matrix & Serial/IMEI Tracking", "Rangi/Ukubwa & Namba za IMEI/Serial", BUSINESS_TYPE_CONFIGURABLE, PARTIAL, false, "IndustryCapabilityResolver.kt / Inventory", "MANAGE_INVENTORY", "FULL_OFFLINE", "Profile flags defined; dedicated matrix picker UI expanding", industryCapability = IndustryCapability.SIZE_COLOR_MATRIX),
        FeatureSpecEntry("CAT-006", SpecDomain.DOM_02_CATALOG, "Weights", "Weighted Scale Items & PLU Barcodes", "Bidhaa za Uzito & Mizani", BUSINESS_TYPE_CONFIGURABLE, PARTIAL, false, "IndustryCapability.WEIGHTED_ITEMS", "CREATE_SALES", "FULL_OFFLINE", "Decimal qty ready; direct hardware scale serial driver planned", industryCapability = IndustryCapability.WEIGHTED_ITEMS),

        // DOM-03: Inventory & Warehouse
        FeatureSpecEntry("INV-001", SpecDomain.DOM_03_INVENTORY, "Stock", "Real-Time Stock Movements & Reason Codes", "Harakati za Stoo & Sababu za Marekebisho", CORE_REQUIRED, IMPLEMENTED, true, "InventoryScreen.kt / stockMovements", "MANAGE_INVENTORY", "QUEUE_AND_SYNC", "Every delta stores actor, reason, and timestamp"),
        FeatureSpecEntry("INV-002", SpecDomain.DOM_03_INVENTORY, "Alerts", "Low-Stock, Expiry & FEFO Tracking", "Tahadhari ya Stoo Ndogo & Mwisho wa Matumizi", CORE_REQUIRED, IMPLEMENTED, true, "InventoryReportsPanel.kt / LocalAutomationEngine", "MANAGE_INVENTORY", "FULL_OFFLINE", "Evaluated locally offline without cloud dependency", industryCapability = IndustryCapability.EXPIRY_FEFO),
        FeatureSpecEntry("INV-003", SpecDomain.DOM_03_INVENTORY, "Multi-Branch", "Multi-Branch Stock Transfers & Manifests", "Uhamisho wa Stoo Kati ya Matawi", SUBSCRIPTION_TIER, IMPLEMENTED, true, "MultiBranchStockSyncPanel.kt", "MANAGE_INVENTORY", "QUEUE_AND_SYNC", "Isolated by businessId & branchId"),
        FeatureSpecEntry("INV-004", SpecDomain.DOM_03_INVENTORY, "Valuation", "Inventory Valuation & Stock-Take Audits", "Thamani ya Stoo & Kuhesabu Stoo", CORE_REQUIRED, IMPLEMENTED, true, "InventoryReportsPanel.kt", "VIEW_REPORTS", "FULL_OFFLINE", "Derived strictly from recorded cost prices and stock ledger"),
        FeatureSpecEntry("INV-005", SpecDomain.DOM_03_INVENTORY, "Bins", "Warehouse Bin/Rack Location & Pick Lists", "Maeneo ya Rafu za Ghala", BUSINESS_TYPE_CONFIGURABLE, PLANNED, false, "IndustryCapability.WAREHOUSE_BINS", "MANAGE_INVENTORY", "NOT_YET", "Capability key reserved in resolver", industryCapability = IndustryCapability.WAREHOUSE_BINS),
        FeatureSpecEntry("INV-006", SpecDomain.DOM_03_INVENTORY, "Manufacturing", "BOMs & Production Orders", "Uzalishaji & Orodha ya Malighafi (BOM)", BUSINESS_TYPE_CONFIGURABLE, PARTIAL, false, "IndustryCapability.BOM_PRODUCTION", "MANAGE_PRODUCTION", "FULL_OFFLINE", "Permission & capability exist; costing variance WIP", industryCapability = IndustryCapability.BOM_PRODUCTION),

        // DOM-04: Procurement & Suppliers
        FeatureSpecEntry("PRC-001", SpecDomain.DOM_04_PROCUREMENT, "Suppliers", "Supplier Directory & Payable Ledger", "Wasambazaji & Madeni ya Kununua", CORE_REQUIRED, IMPLEMENTED, true, "CrmSupplyScreen.kt / CRM_SUPPLY", "MANAGE_INVENTORY", "QUEUE_AND_SYNC", "Tracks balances separately from customer receivables"),
        FeatureSpecEntry("PRC-002", SpecDomain.DOM_04_PROCUREMENT, "PO", "Purchase Orders, Goods Received & QC", "Oda za Manunuzi & Kupokea Mzigo", CORE_REQUIRED, IMPLEMENTED, true, "CrmSupplyDialogs.kt / BulkOps QC", "APPROVE_REPLENISHMENT", "QUEUE_AND_SYNC", "Supports approval gate before stock posting"),
        FeatureSpecEntry("PRC-003", SpecDomain.DOM_04_PROCUREMENT, "Returns", "Returns to Suppliers & Debit Notes", "Kurejesha Bidhaa kwa Msambazaji", CORE_REQUIRED, PARTIAL, false, "CrmSupplyScreen.kt", "MANAGE_INVENTORY", "QUEUE_AND_SYNC", "Stock deduction wired; automated supplier debit note PDF planned"),
        FeatureSpecEntry("PRC-004", SpecDomain.DOM_04_PROCUREMENT, "Auto-PO", "AI/Threshold Auto-Replenishment Drafts", "Mapendekezo ya Oda ya Stoo Otomatiki", SUBSCRIPTION_TIER, PARTIAL, false, "LocalAutomationEngine.kt", "APPROVE_REPLENISHMENT", "FULL_OFFLINE", "Alerts trigger locally; never auto-sends funds or PO externally"),

        // DOM-05: Customers, Debt & CRM
        FeatureSpecEntry("CRM-001", SpecDomain.DOM_05_CRM, "Profiles", "Customer Registry with Contact & Mobile Money SIM", "Usajili wa Wateja & Namba ya Malipo", CORE_REQUIRED, IMPLEMENTED, true, "CrmSupplyScreen.kt / cached_customers", "VIEW_CUSTOMER_DEBTS", "FULL_OFFLINE", "Separates personal phone vs mobile money payment SIM"),
        FeatureSpecEntry("CRM-002", SpecDomain.DOM_05_CRM, "Debt Engine", "Debt Ledger, Partial Repayments & Aging", "Leja ya Madeni, Malipo ya Awamu & Aging", CORE_REQUIRED, IMPLEMENTED, true, "CustomerDebtCommandPanel.kt / CustomerDebtLedgerDialog", "RECORD_DEBT_PAYMENTS", "QUEUE_AND_SYNC", "Payments never marked settled on reminder send"),
        FeatureSpecEntry("CRM-003", SpecDomain.DOM_05_CRM, "Credit Control", "Credit Limits, Holds & Payment Reversals", "Vikomo vya Mkopo & Kufuta Malipo", CORE_REQUIRED, IMPLEMENTED, true, "CustomerDebtCommandPanel.kt", "MANAGE_CREDIT_LIMITS, REVERSE_PAYMENTS", "QUEUE_AND_SYNC", "Manager/accountant restricted; full audit log"),
        FeatureSpecEntry("CRM-004", SpecDomain.DOM_05_CRM, "Statements", "Customer Statements & Promise-to-Pay", "Taarifa za Akaunti & Ahadi ya Malipo", CORE_REQUIRED, IMPLEMENTED, true, "CustomerDebtLedgerDialog.kt", "EXPORT_DEBT_STATEMENTS", "FULL_OFFLINE", "Exported from actual transaction rows only"),
        FeatureSpecEntry("CRM-005", SpecDomain.DOM_05_CRM, "Loyalty", "Points, Rewards & Tiered Membership", "Pointi za Uaminifu & Zawadi", SUBSCRIPTION_TIER, PLANNED, false, "N/A — Planned", "MANAGE_SETTINGS", "NOT_YET", "Needs server-verified accrual rules to prevent point abuse"),

        // DOM-06: Accounting & Finance
        FeatureSpecEntry("FIN-001", SpecDomain.DOM_06_FINANCE, "Ledger", "Double-Entry Accounting & Cashbook", "Uhasibu wa Pande Mbili & Cashbook", CORE_REQUIRED, IMPLEMENTED, true, "FinanceScreen.kt / FinanceOperationsPanels.kt", "MANAGE_ACCOUNTING", "FULL_OFFLINE", "Distinguishes Revenue, COGS, Gross/Net Profit, Cash vs AR"),
        FeatureSpecEntry("FIN-002", SpecDomain.DOM_06_FINANCE, "Expenses", "Expense Register & Recurring Templates", "Daftari la Matumizi & Templeti", CORE_REQUIRED, IMPLEMENTED, true, "ExpenseEntryDialog.kt / ExpenseTemplateStudioScreen", "ACCESS_FINANCIALS", "QUEUE_AND_SYNC", "Uses offline_expense_queue for offline durability"),
        FeatureSpecEntry("FIN-003", SpecDomain.DOM_06_FINANCE, "Treasury", "Bank Accounts, Cheques, Loans & Other Income", "Benki, Hundi, Mikopo & Mapato Mengine", SUBSCRIPTION_TIER, IMPLEMENTED, true, "FinanceOperationsPanels.kt / TREASURY", "MANAGE_ACCOUNTING", "QUEUE_AND_SYNC", "No fabricated balances; reconciled manually or via import"),
        FeatureSpecEntry("FIN-004", SpecDomain.DOM_06_FINANCE, "Year Close", "Period Close & Financial Year Closing Review", "Kufunga Mwezi & Mwaka wa Fedha", SUBSCRIPTION_TIER, IMPLEMENTED, true, "FinancialYearClosingReviewScreen.kt / PeriodCloseEngine", "MANAGE_ACCOUNTING", "FULL_OFFLINE", "Locks period exceptions with audit record", testEvidence = "EnterpriseV4EnginesTest"),
        FeatureSpecEntry("FIN-005", SpecDomain.DOM_06_FINANCE, "Interoperability", "Tally XML Accounting Export", "Hamisha kwenda Tally XML", SUBSCRIPTION_TIER, IMPLEMENTED, true, "TallyXmlExportScreen.kt", "VIEW_REPORTS", "FULL_OFFLINE", "Exports structured local ledger XML"),
        FeatureSpecEntry("FIN-006", SpecDomain.DOM_06_FINANCE, "Tax", "VAT / Tax Rates, Groups & Exclusive/Inclusive Math", "Kodi ya VAT & Vikundi vya Kodi", CORE_REQUIRED, IMPLEMENTED, true, "SettingsStaffAndTaxDialogs.kt", "MANAGE_SETTINGS", "FULL_OFFLINE", "Integer/decimal safe tax calculation"),

        // DOM-07: Staff, RBAC & HR
        FeatureSpecEntry("HR-001", SpecDomain.DOM_07_HR_ADMIN, "RBAC", "17+ Enterprise Roles & Granular Permissions", "Vyeo & Ruhusa za Kina (RBAC)", CORE_REQUIRED, IMPLEMENTED, true, "RbacModels.kt / StaffGovernanceDialogs.kt", "MANAGE_EMPLOYEES", "FULL_OFFLINE", "Owner/self-demotion guards; legacy super admin fails closed", testEvidence = "RbacModelsTest"),
        FeatureSpecEntry("HR-002", SpecDomain.DOM_07_HR_ADMIN, "Devices", "Device Registration & Remote Revocation", "Usajili na Kufuta Vifaa", CORE_REQUIRED, IMPLEMENTED, true, "RegisteredDevice / RbacModels.kt", "MANAGE_SETTINGS", "QUEUE_AND_SYNC", "Revoked devices blocked from tenant actions"),
        FeatureSpecEntry("HR-003", SpecDomain.DOM_07_HR_ADMIN, "Invitations", "Email-Verified Staff Invitations", "Mialiko ya Wafanyakazi", CORE_REQUIRED, IMPLEMENTED, true, "BusinessInvitation / SettingsScreen", "MANAGE_EMPLOYEES", "ONLINE_ONLY", "Requires Firebase Auth + email hash verification"),
        FeatureSpecEntry("HR-004", SpecDomain.DOM_07_HR_ADMIN, "Payroll", "Attendance, Shifts, Leave & Statutory Payroll (NSSF/PAYE)", "Mahudhurio & Mishahara (NSSF/PAYE)", SUBSCRIPTION_TIER, PARTIAL, false, "HR_PAYROLL destination", "MANAGE_EMPLOYEES", "FULL_OFFLINE", "Screen present; statutory tax table auto-updates require review"),

        // DOM-08: Reports, BI & Analytics
        FeatureSpecEntry("BI-001", SpecDomain.DOM_08_REPORTS_BI, "Financial", "Sales, P&L, Cash Flow & Margin Reports", "Ripoti za Mauzo, Faida & Mtiririko wa Fedha", CORE_REQUIRED, IMPLEMENTED, true, "ReportsScreen.kt / UniversalReportBuilder.kt", "VIEW_REPORTS", "FULL_OFFLINE", "All numbers computed from live DB rows; zero fake KPIs"),
        FeatureSpecEntry("BI-002", SpecDomain.DOM_08_REPORTS_BI, "Dashboard", "Live Executive Dashboard & Sync/Backup Health", "Dashibodi & Afya ya Sync/Chelezo", CORE_REQUIRED, IMPLEMENTED, true, "DashboardScreen.kt / DashboardInsightsCards.kt", "VIEW_REPORTS", "FULL_OFFLINE", "Surfaces real 6-queue sync & backup health snapshot"),
        FeatureSpecEntry("BI-003", SpecDomain.DOM_08_REPORTS_BI, "Simulation", "Digital Twin What-If Scenarios", "Majaribio ya Biashara (Digital Twin)", SUBSCRIPTION_TIER, IMPLEMENTED, true, "simulation_scenarios / DIGITAL_TWIN", "RUN_SIMULATIONS", "FULL_OFFLINE", "Clearly marked scenario estimates, never live ledger"),
        FeatureSpecEntry("BI-004", SpecDomain.DOM_08_REPORTS_BI, "Risk", "Profit Protection & Anomaly Detection", "Ulinzi wa Faida & Tahadhari ya Hatari", SUBSCRIPTION_TIER, IMPLEMENTED, true, "PROFIT_PROTECTION / LocalAutomationEngine", "MANAGE_RISK_ALERTS", "FULL_OFFLINE", "Flags negative stock loss spikes & pricing anomalies"),

        // DOM-09: Multi-Tenant SaaS
        FeatureSpecEntry("SAAS-001", SpecDomain.DOM_09_SAAS, "Isolation", "Multi-Business Tenant Isolation (businessId)", "Kutenganisha Data za Biashara (Tenant)", CORE_REQUIRED, IMPLEMENTED, true, "firestore.rules / Room businessId scoping", "BUSINESS_OWNER", "FULL_OFFLINE", "Cross-tenant reads/writes denied in rules & DAOs"),
        FeatureSpecEntry("SAAS-002", SpecDomain.DOM_09_SAAS, "Profiles", "18 Industry Profiles & 33 Capability Keys", "Aina 18 za Biashara Zinazosanidiwa", CORE_REQUIRED, IMPLEMENTED, true, "IndustryCapabilityResolver.kt", "MANAGE_SETTINGS", "FULL_OFFLINE", "Activates relevant modules without forcing bloat"),
        FeatureSpecEntry("SAAS-003", SpecDomain.DOM_09_SAAS, "Billing", "Automated Subscription Billing & Plan Metering", "Malipo ya Vifurushi vya SaaS", SUBSCRIPTION_TIER, PLANNED, false, "N/A — Planned", "PLATFORM_ADMIN", "ONLINE_ONLY", "Requires live payment gateway & server-side webhooks"),

        // DOM-10: Super Admin Console
        FeatureSpecEntry("ADM-001", SpecDomain.DOM_10_PLATFORM_ADMIN, "Governance", "Platform Admin Console (Verified Claim Gate)", "Utawala Mkuu wa Jukwaa", CORE_REQUIRED, IMPLEMENTED, true, "PlatformAdminScreen.kt / PlatformAdminAccess", "platform_admin claim", "ONLINE_ONLY", "Verified Google sign-in + email whitelist; tenant role never elevates"),
        FeatureSpecEntry("ADM-002", SpecDomain.DOM_10_PLATFORM_ADMIN, "Copilot", "Platform Admin Operations Copilot", "Msaidizi wa Utawala Mkuu", SUBSCRIPTION_TIER, PARTIAL, false, "PlatformAdminCopilotPanel.kt", "platform_admin claim", "ONLINE_ONLY", "Requires Firebase AI Logic backend verification"),

        // DOM-11: Offline-First & Sync
        FeatureSpecEntry("SYN-001", SpecDomain.DOM_11_OFFLINE_SYNC, "Durability", "Room Offline Database v32 + Tested Migrations", "Hifadhi ya Room Offline v32 & Migrations", CORE_REQUIRED, IMPLEMENTED, true, "AppDatabase.kt / MIGRATION_2_3..31_32", "CORE", "FULL_OFFLINE", "Zero destructive migrations; schema 32.json exported", testEvidence = "AppDatabaseMigrationTest (23/23)"),
        FeatureSpecEntry("SYN-002", SpecDomain.DOM_11_OFFLINE_SYNC, "Queues", "6-Queue Idempotent Outbox & Retry Policy", "Foleni 6 za Sync & Kuzuia Marudio", CORE_REQUIRED, IMPLEMENTED, true, "SyncDiagnosticsEngine / offline_sale_queue", "CORE", "QUEUE_AND_SYNC", "Unique IDs prevent duplicate sales/payments", testEvidence = "OfflineSaleSyncPolicyTest (6/6)"),
        FeatureSpecEntry("SYN-003", SpecDomain.DOM_11_OFFLINE_SYNC, "Conflicts", "Conflict Tracking, DLQ & Reconciliation Review", "Utatuzi wa Migogoro & DLQ", CORE_REQUIRED, IMPLEMENTED, true, "DataVerificationScreen.kt / DashboardScreen", "MANAGE_SETTINGS", "FULL_OFFLINE", "Never silently discards failed records")
    )
}

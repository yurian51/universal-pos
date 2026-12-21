package space.altavox.domain.omnia

import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.StockTransferStatus

/**
 * Modular per-domain registrations for the Omnia Action Engine.
 * Every registered action corresponds to a real, implemented handler in OmniaActionDispatcher.
 */
object OmniaModuleRegistrars {

    private val ALL_ENTITIES = OmniaEntityType.entries.toSet()

    fun registerDefaults(registry: OmniaActionRegistry) {
        registerUniversalActions(registry)
        registerProductActions(registry)
        registerSaleActions(registry)
        registerExpenseActions(registry)
        registerCustomerDebtorActions(registry)
        registerSupplierPurchaseActions(registry)
        registerPaymentActions(registry)
        registerStockTransferWarehouseActions(registry)
        registerDocumentServiceActions(registry)
        registerEmployeeBackupActions(registry)
    }

    fun registerUniversalActions(registry: OmniaActionRegistry) = registry.registerModule("universal") {
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.INSPECT_RECORD,
                moduleId = "universal",
                entityTypes = ALL_ENTITIES,
                category = OmniaActionCategory.VIEW_INSPECT,
                labelEn = "Inspect Details",
                labelSw = "Kagua Maelezo",
                descriptionEn = "View fields, permissions, notes, and tags",
                descriptionSw = "Tazama taarifa, ruhusa, maelezo na lebo",
                icon = OmniaActionIcon.VISIBILITY,
                isProtectedInvariant = true,
                keywords = setOf("view", "details", "preview", "metadata", "inspect", "permissions")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.VIEW_HISTORY,
                moduleId = "universal",
                entityTypes = ALL_ENTITIES,
                category = OmniaActionCategory.HISTORY_AUDIT,
                labelEn = "Version History & Diff",
                labelSw = "Historia na Mabadiliko",
                descriptionEn = "Inspect recorded changes, audit log, and restore versions",
                descriptionSw = "Kagua mabadiliko, ukaguzi na urejeshe toleo",
                icon = OmniaActionIcon.HISTORY,
                isProtectedInvariant = true,
                keywords = setOf("history", "audit", "timeline", "versions", "diff", "restore")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.ADD_NOTE,
                moduleId = "universal",
                entityTypes = ALL_ENTITIES,
                category = OmniaActionCategory.EDIT_MODIFY,
                labelEn = "Add Note",
                labelSw = "Ongeza Maelezo",
                descriptionEn = "Attach an internal operational note",
                descriptionSw = "Ambatanisha maelezo ya ndani ya kazi",
                icon = OmniaActionIcon.NOTE_ADD,
                isMutating = false,
                keywords = setOf("note", "comment", "memo", "remark")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.MANAGE_TAGS,
                moduleId = "universal",
                entityTypes = ALL_ENTITIES,
                category = OmniaActionCategory.EDIT_MODIFY,
                labelEn = "Manage Tags",
                labelSw = "Dhibiti Lebo",
                descriptionEn = "Add or remove categorization tags",
                descriptionSw = "Ongeza au ondoa lebo za kupanga",
                icon = OmniaActionIcon.LABEL,
                isMutating = false,
                keywords = setOf("tag", "label", "category", "classify")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.COPY_REFERENCE,
                moduleId = "universal",
                entityTypes = ALL_ENTITIES,
                category = OmniaActionCategory.SHARE_EXPORT,
                labelEn = "Copy Reference",
                labelSw = "Nakili Rejea",
                descriptionEn = "Copy record ID or reference code to clipboard",
                descriptionSw = "Nakili namba ya rejea kwenye ubao",
                icon = OmniaActionIcon.COPY_ALL,
                keywords = setOf("copy", "id", "reference", "clipboard")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.SHARE_SUMMARY,
                moduleId = "universal",
                entityTypes = ALL_ENTITIES,
                category = OmniaActionCategory.SHARE_EXPORT,
                labelEn = "Share Summary",
                labelSw = "Shiriki Muhtasari",
                descriptionEn = "Send a formatted text summary via system share sheet",
                descriptionSw = "Tuma muhtasari kupitia programu nyingine",
                icon = OmniaActionIcon.SHARE,
                keywords = setOf("share", "send", "whatsapp", "email", "summary")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.EXPORT_CSV,
                moduleId = "universal",
                entityTypes = ALL_ENTITIES,
                category = OmniaActionCategory.SHARE_EXPORT,
                labelEn = "Export CSV",
                labelSw = "Hamisha CSV",
                descriptionEn = "Export sanitized spreadsheet CSV via share sheet",
                descriptionSw = "Hamisha faili la CSV salama",
                icon = OmniaActionIcon.TABLE_CHART,
                supportsBulk = true,
                keywords = setOf("export", "csv", "excel", "spreadsheet")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.EXPORT_JSON,
                moduleId = "universal",
                entityTypes = ALL_ENTITIES,
                category = OmniaActionCategory.SHARE_EXPORT,
                labelEn = "Export JSON",
                labelSw = "Hamisha JSON",
                descriptionEn = "Export structured JSON snapshot via share sheet",
                descriptionSw = "Hamisha nakala ya JSON",
                icon = OmniaActionIcon.CODE,
                supportsBulk = true,
                keywords = setOf("export", "json", "data", "raw")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.GENERATE_QR,
                moduleId = "universal",
                entityTypes = ALL_ENTITIES,
                category = OmniaActionCategory.SHARE_EXPORT,
                labelEn = "Show QR Code",
                labelSw = "Onyesha Msimbo wa QR",
                descriptionEn = "Generate a scannable reference QR code",
                descriptionSw = "Tengeneza QR ya rejea ya rekodi",
                icon = OmniaActionIcon.QR_CODE,
                keywords = setOf("qr", "barcode", "scan", "code")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.PIN_RECORD,
                moduleId = "universal",
                entityTypes = ALL_ENTITIES,
                category = OmniaActionCategory.SYSTEM_UTILITIES,
                labelEn = "Pin / Unpin",
                labelSw = "Bandika / Ondoa",
                descriptionEn = "Toggle pinned status in Action Center",
                descriptionSw = "Weka au ondoa kwenye orodha ya juu",
                icon = OmniaActionIcon.PUSH_PIN,
                rollbackStrategy = OmniaRollbackStrategy.STATE_TOGGLE,
                supportsBulk = true,
                keywords = setOf("pin", "unpin", "bookmark", "top")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.FAVORITE_RECORD,
                moduleId = "universal",
                entityTypes = ALL_ENTITIES,
                category = OmniaActionCategory.SYSTEM_UTILITIES,
                labelEn = "Favorite / Unfavorite",
                labelSw = "Pendwa / Ondoa",
                descriptionEn = "Save to favorites for quick access",
                descriptionSw = "Hifadhi kwenye vipendwa",
                icon = OmniaActionIcon.STAR,
                rollbackStrategy = OmniaRollbackStrategy.STATE_TOGGLE,
                supportsBulk = true,
                keywords = setOf("favorite", "star", "save", "bookmark")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.FLAG_RECORD,
                moduleId = "universal",
                entityTypes = ALL_ENTITIES,
                category = OmniaActionCategory.SECURITY_CONTROL,
                labelEn = "Flag / Unflag Review",
                labelSw = "Weka Alama ya Ukaguzi",
                descriptionEn = "Mark this record for supervisor review",
                descriptionSw = "Weka alama kwa ajili ya ukaguzi",
                icon = OmniaActionIcon.FLAG,
                riskLevel = OmniaRiskLevel.MEDIUM,
                rollbackStrategy = OmniaRollbackStrategy.STATE_TOGGLE,
                supportsBulk = true,
                keywords = setOf("flag", "report", "review", "alert", "suspicious")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.LOCK_RECORD,
                moduleId = "universal",
                entityTypes = ALL_ENTITIES,
                category = OmniaActionCategory.SECURITY_CONTROL,
                labelEn = "Lock Record",
                labelSw = "Funga Rekodi",
                descriptionEn = "Prevent accidental edits or lifecycle changes",
                descriptionSw = "Zuia mabadiliko ya bahati mbaya",
                icon = OmniaActionIcon.LOCK,
                riskLevel = OmniaRiskLevel.MEDIUM,
                confirmationPolicy = OmniaConfirmationPolicy.SIMPLE,
                rollbackStrategy = OmniaRollbackStrategy.STATE_TOGGLE,
                anyOfPermissions = setOf(
                    PosPermission.MANAGE_SETTINGS,
                    PosPermission.MANAGE_ACCOUNTING,
                    PosPermission.MANAGE_RISK_ALERTS,
                    PosPermission.MANAGE_INVENTORY
                ),
                isMutating = true,
                preconditions = listOf(OmniaActionPrecondition.RequiresUnlocked),
                keywords = setOf("lock", "freeze", "protect", "restrict")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.UNLOCK_RECORD,
                moduleId = "universal",
                entityTypes = ALL_ENTITIES,
                category = OmniaActionCategory.SECURITY_CONTROL,
                labelEn = "Unlock Record",
                labelSw = "Fungua Rekodi",
                descriptionEn = "Lift edit lock on this record",
                descriptionSw = "Ondoa kufuli la uhariri",
                icon = OmniaActionIcon.LOCK_OPEN,
                riskLevel = OmniaRiskLevel.MEDIUM,
                confirmationPolicy = OmniaConfirmationPolicy.SIMPLE,
                rollbackStrategy = OmniaRollbackStrategy.STATE_TOGGLE,
                isMutating = true,
                isProtectedInvariant = true,
                preconditions = listOf(OmniaActionPrecondition.RequiresLocked),
                keywords = setOf("unlock", "unfreeze", "release")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.OPEN_ACTION_CENTER,
                moduleId = "universal",
                entityTypes = ALL_ENTITIES,
                category = OmniaActionCategory.SYSTEM_UTILITIES,
                labelEn = "Open Action Center",
                labelSw = "Fungua Kituo cha Vitendo",
                descriptionEn = "View queue, approvals, recovery, and audit log",
                descriptionSw = "Tazama foleni, idhini, urejeshaji na ukaguzi",
                icon = OmniaActionIcon.DASHBOARD,
                keywords = setOf("omnia", "center", "queue", "approvals", "audit")
            )
        )
    }

    fun registerProductActions(registry: OmniaActionRegistry) = registry.registerModule("inventory") {
        val itemTypes = setOf(OmniaEntityType.PRODUCT, OmniaEntityType.SERVICE)
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.PRODUCT_ADD_TO_CART,
                moduleId = "inventory",
                entityTypes = itemTypes,
                category = OmniaActionCategory.WORKFLOW_OPERATIONS,
                labelEn = "Add to POS Cart",
                labelSw = "Ongeza Kwenye Kikapu",
                icon = OmniaActionIcon.ADD_SHOPPING_CART,
                requiredPermissions = setOf(PosPermission.CREATE_SALES),
                preconditions = listOf(OmniaActionPrecondition.RequiresActive),
                keywords = setOf("sell", "cart", "pos", "checkout")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.PRODUCT_QUICK_EDIT,
                moduleId = "inventory",
                entityTypes = itemTypes,
                category = OmniaActionCategory.EDIT_MODIFY,
                labelEn = "Quick Edit",
                labelSw = "Hariri Haraka",
                descriptionEn = "Edit name, category, selling price, cost, or min stock",
                descriptionSw = "Badili jina, kategoria, bei au kiwango cha chini",
                icon = OmniaActionIcon.EDIT,
                riskLevel = OmniaRiskLevel.MEDIUM,
                offlineCapability = OmniaOfflineCapability.ONLINE_PREFERRED,
                rollbackStrategy = OmniaRollbackStrategy.VERSION_SNAPSHOT,
                requiredPermissions = setOf(PosPermission.MANAGE_INVENTORY),
                isMutating = true,
                isOrdinaryEdit = true,
                keywords = setOf("edit", "price", "rename", "category", "sku", "update")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.PRODUCT_DUPLICATE,
                moduleId = "inventory",
                entityTypes = itemTypes,
                category = OmniaActionCategory.CREATE_DUPLICATE,
                labelEn = "Duplicate Item",
                labelSw = "Nakili Bidhaa",
                descriptionEn = "Create a copy with a fresh SKU suffix and zero opening stock",
                descriptionSw = "Unda nakala yenye SKU mpya na stoo sifuri",
                icon = OmniaActionIcon.CONTENT_COPY,
                offlineCapability = OmniaOfflineCapability.ONLINE_PREFERRED,
                requiredPermissions = setOf(PosPermission.MANAGE_INVENTORY),
                isMutating = true,
                keywords = setOf("duplicate", "clone", "copy", "variation")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.PRODUCT_ADJUST_STOCK,
                moduleId = "inventory",
                entityTypes = setOf(OmniaEntityType.PRODUCT),
                category = OmniaActionCategory.WORKFLOW_OPERATIONS,
                labelEn = "Adjust Stock",
                labelSw = "Rekebisha Stoo",
                descriptionEn = "Record an audited stock increase, decrease, or wastage",
                descriptionSw = "Rekodi ongezeko, punguzo au uharibifu wa stoo",
                icon = OmniaActionIcon.TUNE,
                riskLevel = OmniaRiskLevel.MEDIUM,
                offlineCapability = OmniaOfflineCapability.ONLINE_PREFERRED,
                requiredPermissions = setOf(PosPermission.MANAGE_INVENTORY),
                isMutating = true,
                preconditions = listOf(OmniaActionPrecondition.RequiresActive),
                keywords = setOf("stock", "adjust", "restock", "damage", "wastage", "count")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.PRODUCT_TRANSFER_STOCK,
                moduleId = "inventory",
                entityTypes = setOf(OmniaEntityType.PRODUCT),
                category = OmniaActionCategory.TRANSFER_MOVEMENT,
                labelEn = "Transfer to Branch",
                labelSw = "Hamisha Kwenda Tawi",
                descriptionEn = "Open a tracked branch stock transfer request",
                descriptionSw = "Fungua ombi la uhamisho wa stoo kwenda tawi lingine",
                icon = OmniaActionIcon.SWAP_HORIZ,
                riskLevel = OmniaRiskLevel.MEDIUM,
                offlineCapability = OmniaOfflineCapability.OFFLINE_QUEUED,
                requiredPermissions = setOf(PosPermission.MANAGE_INVENTORY),
                isMutating = true,
                preconditions = listOf(OmniaActionPrecondition.RequiresActive),
                keywords = setOf("transfer", "branch", "move", "warehouse", "relocate")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.PRODUCT_SYNC_BRANCHES,
                moduleId = "inventory",
                entityTypes = itemTypes,
                category = OmniaActionCategory.SYSTEM_UTILITIES,
                labelEn = "Sync Catalog to Branches",
                labelSw = "Sawazisha Kwenye Matawi",
                icon = OmniaActionIcon.CLOUD_SYNC,
                offlineCapability = OmniaOfflineCapability.ONLINE_REQUIRED,
                requiredPermissions = setOf(PosPermission.MANAGE_INVENTORY),
                isMutating = true,
                keywords = setOf("sync", "branches", "catalog", "propagate")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.PRODUCT_ARCHIVE,
                moduleId = "inventory",
                entityTypes = itemTypes,
                category = OmniaActionCategory.DELETE_LIFECYCLE,
                labelEn = "Archive (Recycle Bin)",
                labelSw = "Hifadhi (Tupio)",
                descriptionEn = "Soft-delete and hide from active sales; restorable anytime",
                descriptionSw = "Futa kwa muda; inaweza kurejeshwa wakati wowote",
                icon = OmniaActionIcon.ARCHIVE,
                riskLevel = OmniaRiskLevel.HIGH,
                confirmationPolicy = OmniaConfirmationPolicy.SIMPLE,
                rollbackStrategy = OmniaRollbackStrategy.STATE_TOGGLE,
                requiredPermissions = setOf(PosPermission.MANAGE_INVENTORY),
                isMutating = true,
                isDestructive = true,
                supportsBulk = true,
                preconditions = listOf(OmniaActionPrecondition.RequiresActive),
                keywords = setOf("archive", "delete", "soft delete", "hide", "recycle")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.PRODUCT_RESTORE,
                moduleId = "inventory",
                entityTypes = itemTypes,
                category = OmniaActionCategory.DELETE_LIFECYCLE,
                labelEn = "Restore Item",
                labelSw = "Rejesha Bidhaa",
                descriptionEn = "Return archived item to active catalog",
                descriptionSw = "Rudisha bidhaa kwenye orodha hai",
                icon = OmniaActionIcon.RESTORE,
                riskLevel = OmniaRiskLevel.MEDIUM,
                rollbackStrategy = OmniaRollbackStrategy.STATE_TOGGLE,
                requiredPermissions = setOf(PosPermission.MANAGE_INVENTORY),
                isMutating = true,
                supportsBulk = true,
                preconditions = listOf(OmniaActionPrecondition.RequiresInactive),
                keywords = setOf("restore", "unarchive", "recover", "reactivate")
            )
        )
    }

    fun registerSaleActions(registry: OmniaActionRegistry) = registry.registerModule("sales") {
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.SALE_VIEW_RECEIPT,
                moduleId = "sales",
                entityTypes = setOf(OmniaEntityType.SALE),
                category = OmniaActionCategory.VIEW_INSPECT,
                labelEn = "View Receipt",
                labelSw = "Tazama Risiti",
                icon = OmniaActionIcon.RECEIPT,
                keywords = setOf("receipt", "invoice", "bill", "view")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.SALE_SHARE_RECEIPT,
                moduleId = "sales",
                entityTypes = setOf(OmniaEntityType.SALE),
                category = OmniaActionCategory.SHARE_EXPORT,
                labelEn = "Share Receipt (PDF/Image)",
                labelSw = "Shiriki Risiti (PDF/Picha)",
                icon = OmniaActionIcon.SHARE,
                keywords = setOf("share", "receipt", "pdf", "whatsapp", "image")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.SALE_PRINT_RECEIPT,
                moduleId = "sales",
                entityTypes = setOf(OmniaEntityType.SALE),
                category = OmniaActionCategory.SHARE_EXPORT,
                labelEn = "Print Receipt",
                labelSw = "Chapisha Risiti",
                icon = OmniaActionIcon.PRINT,
                keywords = setOf("print", "thermal", "bluetooth", "receipt")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.SALE_COLLECT_PAYMENT,
                moduleId = "sales",
                entityTypes = setOf(OmniaEntityType.SALE),
                category = OmniaActionCategory.WORKFLOW_OPERATIONS,
                labelEn = "Collect Balance",
                labelSw = "Kusanya Salio",
                icon = OmniaActionIcon.PAYMENTS,
                anyOfPermissions = setOf(PosPermission.RECORD_DEBT_PAYMENTS, PosPermission.CREATE_SALES),
                preconditions = listOf(
                    OmniaActionPrecondition.NumericHintPositive("balanceDueMinor"),
                    OmniaActionPrecondition.StatusNotIn(setOf("VOIDED"))
                ),
                keywords = setOf("pay", "payment", "collect", "debt", "balance", "credit")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.SALE_REFUND,
                moduleId = "sales",
                entityTypes = setOf(OmniaEntityType.SALE),
                category = OmniaActionCategory.WORKFLOW_OPERATIONS,
                labelEn = "Return / Credit Note",
                labelSw = "Rejesha / Credit Note",
                descriptionEn = "Issue a full refund or credit note (preserves original sale)",
                descriptionSw = "Toa marejesho bila kufuta rekodi ya awali",
                icon = OmniaActionIcon.UNDO,
                riskLevel = OmniaRiskLevel.HIGH,
                confirmationPolicy = OmniaConfirmationPolicy.REASON_REQUIRED,
                offlineCapability = OmniaOfflineCapability.ONLINE_REQUIRED,
                rollbackStrategy = OmniaRollbackStrategy.COMPENSATING_ACTION,
                requiredPermissions = setOf(PosPermission.PROCESS_REFUNDS),
                isMutating = true,
                isDestructive = true,
                preconditions = listOf(
                    OmniaActionPrecondition.StatusNotIn(setOf("VOIDED", "REFUNDED", "CANCELLED"))
                ),
                keywords = setOf("refund", "return", "credit note", "exchange")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.SALE_VOID,
                moduleId = "sales",
                entityTypes = setOf(OmniaEntityType.SALE),
                category = OmniaActionCategory.DELETE_LIFECYCLE,
                labelEn = "Void Sale",
                labelSw = "Batilisha Mauzo",
                descriptionEn = "Mark sale voided with mandatory audit reason",
                descriptionSw = "Batilisha mauzo na sababu ya lazima",
                icon = OmniaActionIcon.BLOCK,
                riskLevel = OmniaRiskLevel.CRITICAL,
                confirmationPolicy = OmniaConfirmationPolicy.REASON_REQUIRED,
                offlineCapability = OmniaOfflineCapability.ONLINE_REQUIRED,
                requiredPermissions = setOf(PosPermission.VOID_SALE),
                isMutating = true,
                isDestructive = true,
                preconditions = listOf(
                    OmniaActionPrecondition.StatusNotIn(setOf("VOIDED", "CANCELLED"))
                ),
                keywords = setOf("void", "cancel", "reverse", "annul")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.OFFLINE_RETRY_SYNC,
                moduleId = "sales",
                entityTypes = setOf(OmniaEntityType.OFFLINE_SALE, OmniaEntityType.OFFLINE_EXPENSE),
                category = OmniaActionCategory.SYSTEM_UTILITIES,
                labelEn = "Retry Sync",
                labelSw = "Jaribu Tena Sync",
                icon = OmniaActionIcon.SYNC,
                offlineCapability = OmniaOfflineCapability.ONLINE_REQUIRED,
                isMutating = true,
                supportsBulk = true,
                keywords = setOf("retry", "sync", "upload", "queue", "offline")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.OFFLINE_DISMISS,
                moduleId = "sales",
                entityTypes = setOf(OmniaEntityType.OFFLINE_SALE),
                category = OmniaActionCategory.DELETE_LIFECYCLE,
                labelEn = "Dismiss Failed Queue Item",
                labelSw = "Ondoa Kwenye Foleni",
                icon = OmniaActionIcon.DELETE,
                riskLevel = OmniaRiskLevel.HIGH,
                confirmationPolicy = OmniaConfirmationPolicy.REASON_REQUIRED,
                requiredPermissions = setOf(PosPermission.MANAGE_SETTINGS),
                isMutating = true,
                isDestructive = true,
                keywords = setOf("dismiss", "remove", "queue", "dead letter")
            )
        )
    }

    fun registerExpenseActions(registry: OmniaActionRegistry) = registry.registerModule("expenses") {
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.EXPENSE_DUPLICATE,
                moduleId = "expenses",
                entityTypes = setOf(OmniaEntityType.EXPENSE),
                category = OmniaActionCategory.CREATE_DUPLICATE,
                labelEn = "Duplicate Expense",
                labelSw = "Nakili Matumizi",
                descriptionEn = "Record a new expense with the same title, category, and amount",
                descriptionSw = "Rekodi matumizi mapya yenye maelezo sawa",
                icon = OmniaActionIcon.CONTENT_COPY,
                riskLevel = OmniaRiskLevel.MEDIUM,
                confirmationPolicy = OmniaConfirmationPolicy.SIMPLE,
                offlineCapability = OmniaOfflineCapability.OFFLINE_QUEUED,
                anyOfPermissions = setOf(PosPermission.ACCESS_FINANCIALS, PosPermission.MANAGE_ACCOUNTING),
                isMutating = true,
                keywords = setOf("duplicate", "repeat", "recurring", "expense")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.EXPENSE_OPEN_FINANCE,
                moduleId = "expenses",
                entityTypes = setOf(OmniaEntityType.EXPENSE, OmniaEntityType.OFFLINE_EXPENSE),
                category = OmniaActionCategory.VIEW_INSPECT,
                labelEn = "Open Expenses Register",
                labelSw = "Fungua Rejista ya Matumizi",
                icon = OmniaActionIcon.ACCOUNT_BALANCE,
                anyOfPermissions = setOf(PosPermission.ACCESS_FINANCIALS, PosPermission.MANAGE_ACCOUNTING),
                keywords = setOf("finance", "expenses", "register", "ledger")
            )
        )
    }

    fun registerCustomerDebtorActions(registry: OmniaActionRegistry) = registry.registerModule("crm") {
        val partyTypes = setOf(OmniaEntityType.CUSTOMER, OmniaEntityType.DEBTOR)
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.CUSTOMER_QUICK_EDIT,
                moduleId = "crm",
                entityTypes = partyTypes,
                category = OmniaActionCategory.EDIT_MODIFY,
                labelEn = "Quick Edit Customer",
                labelSw = "Hariri Mteja Haraka",
                descriptionEn = "Update name, primary/payment phone, credit limit, or notes",
                descriptionSw = "Badili jina, simu ya malipo, kikomo au maelezo",
                icon = OmniaActionIcon.EDIT,
                rollbackStrategy = OmniaRollbackStrategy.VERSION_SNAPSHOT,
                anyOfPermissions = setOf(PosPermission.CREATE_SALES, PosPermission.MANAGE_CREDIT_LIMITS),
                isMutating = true,
                isOrdinaryEdit = true,
                keywords = setOf("edit", "customer", "phone", "credit limit", "update")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.CUSTOMER_CALL,
                moduleId = "crm",
                entityTypes = partyTypes,
                category = OmniaActionCategory.SHARE_EXPORT,
                labelEn = "Call Customer",
                labelSw = "Piga Simu",
                icon = OmniaActionIcon.CALL,
                preconditions = listOf(OmniaActionPrecondition.HasPhone(includeSecondary = true)),
                keywords = setOf("call", "phone", "dial", "contact")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.CUSTOMER_RECORD_PAYMENT,
                moduleId = "crm",
                entityTypes = partyTypes,
                category = OmniaActionCategory.WORKFLOW_OPERATIONS,
                labelEn = "Record Debt Payment",
                labelSw = "Rekodi Malipo ya Deni",
                icon = OmniaActionIcon.PAYMENTS,
                riskLevel = OmniaRiskLevel.MEDIUM,
                requiredPermissions = setOf(PosPermission.RECORD_DEBT_PAYMENTS),
                isMutating = true,
                preconditions = listOf(OmniaActionPrecondition.AmountPositive),
                keywords = setOf("payment", "debt", "repay", "collect", "settle")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.CUSTOMER_SCHEDULE_REMINDER,
                moduleId = "crm",
                entityTypes = partyTypes,
                category = OmniaActionCategory.WORKFLOW_OPERATIONS,
                labelEn = "Schedule Debt Reminder",
                labelSw = "Panga Ukumbusho wa Deni",
                descriptionEn = "Create a manual follow-up reminder (does not mark debt paid)",
                descriptionSw = "Weka ukumbusho wa ufuatiliaji",
                icon = OmniaActionIcon.NOTIFICATIONS,
                requiredPermissions = setOf(PosPermission.VIEW_CUSTOMER_DEBTS),
                isMutating = true,
                preconditions = listOf(OmniaActionPrecondition.AmountPositive),
                keywords = setOf("reminder", "debt", "overdue", "follow up", "notify")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.CUSTOMER_OPEN_LEDGER,
                moduleId = "crm",
                entityTypes = partyTypes,
                category = OmniaActionCategory.VIEW_INSPECT,
                labelEn = "Open CRM & Debts",
                labelSw = "Fungua Madeni na Wateja",
                icon = OmniaActionIcon.ACCOUNT_BALANCE,
                keywords = setOf("ledger", "statement", "crm", "debts")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.CUSTOMER_DELETE,
                moduleId = "crm",
                entityTypes = setOf(OmniaEntityType.CUSTOMER),
                category = OmniaActionCategory.DELETE_LIFECYCLE,
                labelEn = "Delete Customer",
                labelSw = "Futa Mteja",
                descriptionEn = "Blocked when customer has an unpaid balance",
                descriptionSw = "Inazuiwa ikiwa mteja bado ana deni",
                icon = OmniaActionIcon.DELETE,
                riskLevel = OmniaRiskLevel.HIGH,
                confirmationPolicy = OmniaConfirmationPolicy.REASON_REQUIRED,
                offlineCapability = OmniaOfflineCapability.ONLINE_REQUIRED,
                requiredPermissions = setOf(PosPermission.MANAGE_SETTINGS),
                isMutating = true,
                isDestructive = true,
                isHardDelete = true,
                preconditions = listOf(
                    OmniaActionPrecondition.AmountZero(
                        disabledEn = "Settle outstanding balance before deleting.",
                        disabledSw = "Lipia deni lililobaki kabla ya kufuta."
                    )
                ),
                keywords = setOf("delete", "remove", "customer")
            )
        )
    }

    fun registerSupplierPurchaseActions(registry: OmniaActionRegistry) = registry.registerModule("supply") {
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.SUPPLIER_QUICK_EDIT,
                moduleId = "supply",
                entityTypes = setOf(OmniaEntityType.SUPPLIER),
                category = OmniaActionCategory.EDIT_MODIFY,
                labelEn = "Quick Edit Supplier",
                labelSw = "Hariri Msambazaji",
                icon = OmniaActionIcon.EDIT,
                rollbackStrategy = OmniaRollbackStrategy.VERSION_SNAPSHOT,
                requiredPermissions = setOf(PosPermission.MANAGE_INVENTORY),
                isMutating = true,
                isOrdinaryEdit = true,
                keywords = setOf("edit", "supplier", "vendor", "phone")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.SUPPLIER_CALL,
                moduleId = "supply",
                entityTypes = setOf(OmniaEntityType.SUPPLIER),
                category = OmniaActionCategory.SHARE_EXPORT,
                labelEn = "Call Supplier",
                labelSw = "Piga Simu",
                icon = OmniaActionIcon.CALL,
                preconditions = listOf(OmniaActionPrecondition.HasPhone(includeSecondary = false)),
                keywords = setOf("call", "supplier", "phone")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.SUPPLIER_DELETE,
                moduleId = "supply",
                entityTypes = setOf(OmniaEntityType.SUPPLIER),
                category = OmniaActionCategory.DELETE_LIFECYCLE,
                labelEn = "Delete Supplier",
                labelSw = "Futa Msambazaji",
                icon = OmniaActionIcon.DELETE,
                riskLevel = OmniaRiskLevel.HIGH,
                confirmationPolicy = OmniaConfirmationPolicy.REASON_REQUIRED,
                offlineCapability = OmniaOfflineCapability.ONLINE_REQUIRED,
                requiredPermissions = setOf(PosPermission.MANAGE_SETTINGS),
                isMutating = true,
                isDestructive = true,
                isHardDelete = true,
                preconditions = listOf(
                    OmniaActionPrecondition.AmountZero(
                        disabledEn = "Settle payable balance before deleting.",
                        disabledSw = "Maliza salio la msambazaji kabla ya kufuta."
                    )
                ),
                keywords = setOf("delete", "remove", "supplier")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.PO_APPROVE,
                moduleId = "supply",
                entityTypes = setOf(OmniaEntityType.PURCHASE_ORDER),
                category = OmniaActionCategory.WORKFLOW_OPERATIONS,
                labelEn = "Approve Purchase Order",
                labelSw = "Idhinisha Oda ya Manunuzi",
                icon = OmniaActionIcon.CHECK_CIRCLE,
                riskLevel = OmniaRiskLevel.MEDIUM,
                confirmationPolicy = OmniaConfirmationPolicy.SIMPLE,
                requiredPermissions = setOf(PosPermission.APPROVE_REPLENISHMENT),
                isMutating = true,
                preconditions = listOf(
                    OmniaActionPrecondition.StatusIn(setOf("PENDING", "DRAFT", "ORDERED")),
                    OmniaActionPrecondition.FieldBlank("approvedBy")
                ),
                keywords = setOf("approve", "po", "purchase", "order")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.PO_RECEIVE_GOODS,
                moduleId = "supply",
                entityTypes = setOf(OmniaEntityType.PURCHASE_ORDER),
                category = OmniaActionCategory.WORKFLOW_OPERATIONS,
                labelEn = "Receive Stock",
                labelSw = "Pokea Bidhaa",
                icon = OmniaActionIcon.INVENTORY,
                riskLevel = OmniaRiskLevel.MEDIUM,
                confirmationPolicy = OmniaConfirmationPolicy.SIMPLE,
                requiredPermissions = setOf(PosPermission.MANAGE_INVENTORY),
                isMutating = true,
                preconditions = listOf(
                    OmniaActionPrecondition.StatusIn(setOf("ORDERED", "APPROVED", "PARTIALLY_RECEIVED"))
                ),
                keywords = setOf("receive", "grn", "stock", "purchase")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.PO_OPEN_PAYMENTS,
                moduleId = "supply",
                entityTypes = setOf(OmniaEntityType.PURCHASE_ORDER),
                category = OmniaActionCategory.WORKFLOW_OPERATIONS,
                labelEn = "Record Supplier Payment",
                labelSw = "Lipa Msambazaji",
                icon = OmniaActionIcon.PAYMENTS,
                anyOfPermissions = setOf(PosPermission.ACCESS_FINANCIALS, PosPermission.MANAGE_ACCOUNTING),
                keywords = setOf("pay", "supplier", "payment out")
            )
        )
    }

    fun registerPaymentActions(registry: OmniaActionRegistry) = registry.registerModule("payments") {
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.PAYMENT_OPEN_RECONCILE,
                moduleId = "payments",
                entityTypes = setOf(OmniaEntityType.PAYMENT, OmniaEntityType.PARTY_PAYMENT),
                category = OmniaActionCategory.WORKFLOW_OPERATIONS,
                labelEn = "Open Payment Reconciliation",
                labelSw = "Linganisha Malipo",
                descriptionEn = "Open manual reconciliation screen (no live gateway verification)",
                descriptionSw = "Fungua skrini ya ulinganisho wa mkono",
                icon = OmniaActionIcon.PAYMENTS,
                anyOfPermissions = setOf(PosPermission.ACCESS_FINANCIALS, PosPermission.MANAGE_ACCOUNTING),
                keywords = setOf("reconcile", "payment", "mpesa", "verify", "reference")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.FIMIPAY_VERIFY_STATUS,
                moduleId = "payments",
                entityTypes = setOf(OmniaEntityType.PAYMENT, OmniaEntityType.PARTY_PAYMENT),
                category = OmniaActionCategory.WORKFLOW_OPERATIONS,
                labelEn = "Verify FimiPay Status",
                labelSw = "Thibitisha Hali ya FimiPay",
                descriptionEn = "Run authoritative server-side status inquiry before settlement",
                descriptionSw = "Thibitisha hali halisi ya muamala kutoka kwa seva ya FimiPay",
                icon = OmniaActionIcon.PAYMENTS,
                requiredPermissions = setOf(PosPermission.FIMIPAY_VERIFY_TRANSACTION),
                keywords = setOf("fimipay", "verify", "status", "refresh", "reconcile")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.FIMIPAY_REQUEST_REFUND,
                moduleId = "payments",
                entityTypes = setOf(OmniaEntityType.PAYMENT),
                category = OmniaActionCategory.SECURITY_CONTROL,
                labelEn = "Request FimiPay Refund",
                labelSw = "Omba Rejesho la FimiPay",
                descriptionEn = "Submit refund request with approval & evidence checks",
                descriptionSw = "Tuma ombi la rejesho la malipo ya FimiPay",
                icon = OmniaActionIcon.PAYMENTS,
                riskLevel = OmniaRiskLevel.HIGH,
                confirmationPolicy = OmniaConfirmationPolicy.REASON_REQUIRED,
                requiredPermissions = setOf(PosPermission.FIMIPAY_REQUEST_REFUND),
                isMutating = true,
                keywords = setOf("fimipay", "refund", "reversal")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.FIMIPAY_EXPORT_AUDIT,
                moduleId = "payments",
                entityTypes = setOf(OmniaEntityType.PAYMENT),
                category = OmniaActionCategory.HISTORY_AUDIT,
                labelEn = "Export FimiPay Audit Trail",
                labelSw = "Hamisha Ukaguzi wa FimiPay",
                icon = OmniaActionIcon.PAYMENTS,
                requiredPermissions = setOf(PosPermission.FIMIPAY_EXPORT_AUDIT),
                keywords = setOf("fimipay", "audit", "export", "csv")
            )
        )
    }

    fun registerStockTransferWarehouseActions(registry: OmniaActionRegistry) = registry.registerModule("logistics") {
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.TRANSFER_APPROVE,
                moduleId = "logistics",
                entityTypes = setOf(OmniaEntityType.STOCK_TRANSFER),
                category = OmniaActionCategory.TRANSFER_MOVEMENT,
                labelEn = "Approve Transfer",
                labelSw = "Idhinisha Uhamisho",
                icon = OmniaActionIcon.CHECK_CIRCLE,
                riskLevel = OmniaRiskLevel.MEDIUM,
                confirmationPolicy = OmniaConfirmationPolicy.SIMPLE,
                requiredPermissions = setOf(PosPermission.MANAGE_INVENTORY),
                isMutating = true,
                preconditions = listOf(OmniaActionPrecondition.StatusIn(setOf(StockTransferStatus.REQUESTED))),
                keywords = setOf("approve", "transfer", "stock")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.TRANSFER_DISPATCH,
                moduleId = "logistics",
                entityTypes = setOf(OmniaEntityType.STOCK_TRANSFER),
                category = OmniaActionCategory.TRANSFER_MOVEMENT,
                labelEn = "Dispatch Stock",
                labelSw = "Tuma Stoo",
                icon = OmniaActionIcon.LOCAL_SHIPPING,
                riskLevel = OmniaRiskLevel.HIGH,
                confirmationPolicy = OmniaConfirmationPolicy.SIMPLE,
                requiredPermissions = setOf(PosPermission.MANAGE_INVENTORY),
                isMutating = true,
                preconditions = listOf(OmniaActionPrecondition.StatusIn(setOf(StockTransferStatus.APPROVED))),
                keywords = setOf("dispatch", "ship", "send", "transfer")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.TRANSFER_RECEIVE,
                moduleId = "logistics",
                entityTypes = setOf(OmniaEntityType.STOCK_TRANSFER),
                category = OmniaActionCategory.TRANSFER_MOVEMENT,
                labelEn = "Receive Transfer",
                labelSw = "Pokea Uhamisho",
                icon = OmniaActionIcon.INVENTORY,
                riskLevel = OmniaRiskLevel.MEDIUM,
                confirmationPolicy = OmniaConfirmationPolicy.SIMPLE,
                requiredPermissions = setOf(PosPermission.MANAGE_INVENTORY),
                isMutating = true,
                preconditions = listOf(OmniaActionPrecondition.StatusIn(setOf(StockTransferStatus.IN_TRANSIT))),
                keywords = setOf("receive", "confirm", "arrival", "transfer")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.TRANSFER_CANCEL,
                moduleId = "logistics",
                entityTypes = setOf(OmniaEntityType.STOCK_TRANSFER),
                category = OmniaActionCategory.DELETE_LIFECYCLE,
                labelEn = "Cancel Transfer",
                labelSw = "Ghairi Uhamisho",
                icon = OmniaActionIcon.CANCEL,
                riskLevel = OmniaRiskLevel.HIGH,
                confirmationPolicy = OmniaConfirmationPolicy.REASON_REQUIRED,
                requiredPermissions = setOf(PosPermission.MANAGE_INVENTORY),
                isMutating = true,
                isDestructive = true,
                preconditions = listOf(
                    OmniaActionPrecondition.StatusIn(StockTransferStatus.ACTIVE_WORKFLOW_STATUSES)
                ),
                keywords = setOf("cancel", "reject", "abort", "transfer")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.WAREHOUSE_QUICK_EDIT,
                moduleId = "logistics",
                entityTypes = setOf(OmniaEntityType.WAREHOUSE),
                category = OmniaActionCategory.EDIT_MODIFY,
                labelEn = "Quick Edit Warehouse",
                labelSw = "Hariri Ghala",
                icon = OmniaActionIcon.EDIT,
                rollbackStrategy = OmniaRollbackStrategy.VERSION_SNAPSHOT,
                requiredPermissions = setOf(PosPermission.MANAGE_SETTINGS),
                isMutating = true,
                isOrdinaryEdit = true,
                keywords = setOf("edit", "warehouse", "location")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.BRANCH_QUICK_EDIT,
                moduleId = "logistics",
                entityTypes = setOf(OmniaEntityType.BRANCH),
                category = OmniaActionCategory.EDIT_MODIFY,
                labelEn = "Quick Edit Branch",
                labelSw = "Hariri Tawi",
                icon = OmniaActionIcon.EDIT,
                rollbackStrategy = OmniaRollbackStrategy.VERSION_SNAPSHOT,
                requiredPermissions = setOf(PosPermission.MANAGE_SETTINGS),
                isMutating = true,
                isOrdinaryEdit = true,
                keywords = setOf("edit", "branch", "address", "phone")
            )
        )
    }

    fun registerDocumentServiceActions(registry: OmniaActionRegistry) = registry.registerModule("documents") {
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.DOC_DUPLICATE,
                moduleId = "documents",
                entityTypes = setOf(OmniaEntityType.SALE_DOCUMENT),
                category = OmniaActionCategory.CREATE_DUPLICATE,
                labelEn = "Duplicate Document",
                labelSw = "Nakili Hati",
                icon = OmniaActionIcon.CONTENT_COPY,
                requiredPermissions = setOf(PosPermission.CREATE_SALES),
                isMutating = true,
                keywords = setOf("duplicate", "invoice", "proforma", "order", "quote")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.DOC_MARK_DELIVERED,
                moduleId = "documents",
                entityTypes = setOf(OmniaEntityType.SALE_DOCUMENT),
                category = OmniaActionCategory.WORKFLOW_OPERATIONS,
                labelEn = "Mark Delivered",
                labelSw = "Weka Imewasilishwa",
                icon = OmniaActionIcon.LOCAL_SHIPPING,
                requiredPermissions = setOf(PosPermission.CREATE_SALES),
                isMutating = true,
                preconditions = listOf(OmniaActionPrecondition.StatusIn(setOf("OPEN"))),
                keywords = setOf("deliver", "delivered", "challan", "status")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.DOC_MARK_CANCELLED,
                moduleId = "documents",
                entityTypes = setOf(OmniaEntityType.SALE_DOCUMENT),
                category = OmniaActionCategory.DELETE_LIFECYCLE,
                labelEn = "Cancel Document",
                labelSw = "Ghairi Hati",
                icon = OmniaActionIcon.CANCEL,
                riskLevel = OmniaRiskLevel.HIGH,
                confirmationPolicy = OmniaConfirmationPolicy.REASON_REQUIRED,
                requiredPermissions = setOf(PosPermission.CREATE_SALES),
                isMutating = true,
                isDestructive = true,
                preconditions = listOf(OmniaActionPrecondition.StatusNotIn(setOf("CANCELLED", "CONVERTED"))),
                keywords = setOf("cancel", "document", "order", "quote")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.SERVICE_ORDER_ADD_TO_CART,
                moduleId = "documents",
                entityTypes = setOf(OmniaEntityType.SERVICE_ORDER),
                category = OmniaActionCategory.WORKFLOW_OPERATIONS,
                labelEn = "Send Balance to POS Cart",
                labelSw = "Tuma Salio Kwenye POS",
                icon = OmniaActionIcon.ADD_SHOPPING_CART,
                requiredPermissions = setOf(PosPermission.CREATE_SALES),
                preconditions = listOf(OmniaActionPrecondition.StatusNotIn(setOf("CANCELLED"))),
                keywords = setOf("pos", "cart", "bill", "checkout", "service")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.SERVICE_ORDER_MARK_READY,
                moduleId = "documents",
                entityTypes = setOf(OmniaEntityType.SERVICE_ORDER),
                category = OmniaActionCategory.WORKFLOW_OPERATIONS,
                labelEn = "Mark Ready",
                labelSw = "Weka Tayari",
                icon = OmniaActionIcon.CHECK_CIRCLE,
                requiredPermissions = setOf(PosPermission.CREATE_SALES),
                isMutating = true,
                preconditions = listOf(
                    OmniaActionPrecondition.StatusNotIn(setOf("READY", "COMPLETED", "DELIVERED", "CANCELLED"))
                ),
                keywords = setOf("ready", "pickup", "service", "status")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.SERVICE_ORDER_MARK_COMPLETED,
                moduleId = "documents",
                entityTypes = setOf(OmniaEntityType.SERVICE_ORDER),
                category = OmniaActionCategory.WORKFLOW_OPERATIONS,
                labelEn = "Mark Completed",
                labelSw = "Weka Imekamilika",
                icon = OmniaActionIcon.CHECK_CIRCLE,
                requiredPermissions = setOf(PosPermission.CREATE_SALES),
                isMutating = true,
                preconditions = listOf(OmniaActionPrecondition.StatusNotIn(setOf("COMPLETED", "CANCELLED"))),
                keywords = setOf("complete", "done", "finish", "service")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.SERVICE_ORDER_CANCEL,
                moduleId = "documents",
                entityTypes = setOf(OmniaEntityType.SERVICE_ORDER),
                category = OmniaActionCategory.DELETE_LIFECYCLE,
                labelEn = "Cancel Service Order",
                labelSw = "Ghairi Oda ya Huduma",
                icon = OmniaActionIcon.CANCEL,
                riskLevel = OmniaRiskLevel.HIGH,
                confirmationPolicy = OmniaConfirmationPolicy.REASON_REQUIRED,
                requiredPermissions = setOf(PosPermission.CREATE_SALES),
                isMutating = true,
                isDestructive = true,
                preconditions = listOf(OmniaActionPrecondition.StatusNotIn(setOf("CANCELLED", "COMPLETED"))),
                keywords = setOf("cancel", "service", "order")
            )
        )
    }

    fun registerEmployeeBackupActions(registry: OmniaActionRegistry) = registry.registerModule("admin") {
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.EMPLOYEE_TOGGLE_ACTIVE,
                moduleId = "admin",
                entityTypes = setOf(OmniaEntityType.EMPLOYEE),
                category = OmniaActionCategory.SECURITY_CONTROL,
                labelEn = "Activate / Suspend Staff",
                labelSw = "Washa / Simamisha Mfanyakazi",
                icon = OmniaActionIcon.PERSON_OFF,
                riskLevel = OmniaRiskLevel.HIGH,
                confirmationPolicy = OmniaConfirmationPolicy.SIMPLE,
                rollbackStrategy = OmniaRollbackStrategy.STATE_TOGGLE,
                requiredPermissions = setOf(PosPermission.MANAGE_EMPLOYEES),
                isMutating = true,
                preconditions = listOf(
                    OmniaActionPrecondition.NotSelf(
                        disabledEn = "You cannot suspend your own account.",
                        disabledSw = "Huwezi kusimamisha akaunti yako mwenyewe."
                    )
                ),
                keywords = setOf("suspend", "activate", "disable", "staff", "employee")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.EMPLOYEE_DELETE,
                moduleId = "admin",
                entityTypes = setOf(OmniaEntityType.EMPLOYEE),
                category = OmniaActionCategory.DELETE_LIFECYCLE,
                labelEn = "Remove Staff Member",
                labelSw = "Ondoa Mfanyakazi",
                icon = OmniaActionIcon.DELETE,
                riskLevel = OmniaRiskLevel.CRITICAL,
                confirmationPolicy = OmniaConfirmationPolicy.REASON_REQUIRED,
                offlineCapability = OmniaOfflineCapability.ONLINE_REQUIRED,
                requiredPermissions = setOf(PosPermission.MANAGE_EMPLOYEES),
                isMutating = true,
                isDestructive = true,
                isHardDelete = true,
                preconditions = listOf(
                    OmniaActionPrecondition.NotSelf(
                        disabledEn = "You cannot remove your own account.",
                        disabledSw = "Huwezi kujiondoa mwenyewe."
                    )
                ),
                keywords = setOf("remove", "delete", "staff", "employee")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.BACKUP_OPEN_SETTINGS,
                moduleId = "admin",
                entityTypes = setOf(OmniaEntityType.BACKUP),
                category = OmniaActionCategory.SYSTEM_UTILITIES,
                labelEn = "Open Backup & Recovery",
                labelSw = "Fungua Hifadhi Nakala",
                icon = OmniaActionIcon.BACKUP,
                requiredPermissions = setOf(PosPermission.MANAGE_SETTINGS),
                keywords = setOf("backup", "restore", "recovery")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.DEVICE_OPEN_SECURITY,
                moduleId = "admin",
                entityTypes = setOf(OmniaEntityType.DEVICE),
                category = OmniaActionCategory.SECURITY_CONTROL,
                labelEn = "Open Device Security",
                labelSw = "Fungua Usalama wa Vifaa",
                icon = OmniaActionIcon.SECURITY,
                requiredPermissions = setOf(PosPermission.MANAGE_SETTINGS),
                keywords = setOf("device", "revoke", "security", "session")
            )
        )
        register(
            OmniaActionDefinition(
                actionId = OmniaIds.STORE_ORDER_OPEN,
                moduleId = "admin",
                entityTypes = setOf(OmniaEntityType.STORE_ORDER),
                category = OmniaActionCategory.WORKFLOW_OPERATIONS,
                labelEn = "Open Online Store",
                labelSw = "Fungua Duka la Mtandaoni",
                icon = OmniaActionIcon.STOREFRONT,
                keywords = setOf("store", "order", "online")
            )
        )
    }
}

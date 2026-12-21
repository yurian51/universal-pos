package space.altavox.domain.search

import space.altavox.domain.model.BusinessMember
import space.altavox.domain.model.Expense
import space.altavox.domain.model.PartyPayment
import space.altavox.domain.model.PaymentRecord
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.Product
import space.altavox.domain.model.RolePermissionMatrix
import space.altavox.domain.model.Sale
import space.altavox.domain.model.SaleDocument
import space.altavox.data.local.SmsRecordEntity
import space.altavox.data.local.SmsTemplateEntity
import space.altavox.domain.model.Customer

enum class SearchCategory(val labelEn: String, val labelSw: String) {
    ALL("All", "Zote"),
    PRODUCTS("Products", "Bidhaa"),
    CUSTOMERS("Customers", "Wateja"),
    SALES("Sales", "Mauzo"),
    PAYMENTS("Payments", "Malipo"),
    EXPENSES("Expenses", "Matumizi"),
    DEBTS("Debts", "Madeni"),
    INVOICES_QUOTES("Invoices & Quotes", "Ankara & Nukuu"),
    MESSAGES("Messages", "Ujumbe (SMS)"),
    TEMPLATES("Templates", "Templeti"),
    REPORTS("Reports & Jump", "Ripoti & Njia")
}

data class GlobalReportJumpItem(
    val label: String,
    val route: String,
    val highlighted: Boolean = false
)

data class SearchPermissions(
    val canViewProducts: Boolean = false,
    val canViewCustomers: Boolean = false,
    val canViewSales: Boolean = false,
    val canViewPayments: Boolean = false,
    val canViewExpenses: Boolean = false,
    val canViewDebts: Boolean = false,
    val canViewInvoicesQuotes: Boolean = false,
    val canViewMessages: Boolean = false,
    val canViewTemplates: Boolean = false,
    val canViewReports: Boolean = false
) {
    companion object {
        fun fromMember(member: BusinessMember?, isPlatformAdmin: Boolean = false): SearchPermissions {
            if (isPlatformAdmin) {
                return SearchPermissions(
                    canViewProducts = true,
                    canViewCustomers = true,
                    canViewSales = true,
                    canViewPayments = true,
                    canViewExpenses = true,
                    canViewDebts = true,
                    canViewInvoicesQuotes = true,
                    canViewMessages = true,
                    canViewTemplates = true,
                    canViewReports = true
                )
            }
            val canSales = RolePermissionMatrix.hasPermission(member, PosPermission.VIEW_SALES)
            val canFin = RolePermissionMatrix.hasPermission(member, PosPermission.ACCESS_FINANCIALS)
            val canSms = RolePermissionMatrix.hasPermission(member, PosPermission.SMS_VIEW) ||
                RolePermissionMatrix.hasPermission(member, PosPermission.SMS_SEND)
            return SearchPermissions(
                canViewProducts = RolePermissionMatrix.hasPermission(member, PosPermission.CREATE_SALES) ||
                    RolePermissionMatrix.hasPermission(member, PosPermission.MANAGE_INVENTORY),
                canViewCustomers = canSales || canFin ||
                    RolePermissionMatrix.hasPermission(member, PosPermission.VIEW_CUSTOMER_DEBTS),
                canViewSales = canSales,
                canViewPayments = canFin || canSales,
                canViewExpenses = canFin,
                canViewDebts = canFin ||
                    RolePermissionMatrix.hasPermission(member, PosPermission.VIEW_CUSTOMER_DEBTS) ||
                    RolePermissionMatrix.hasPermission(member, PosPermission.RECORD_DEBT_PAYMENTS),
                canViewInvoicesQuotes = canSales,
                canViewMessages = canSms,
                canViewTemplates = canSms || RolePermissionMatrix.hasPermission(member, PosPermission.SMS_MANAGE_TEMPLATES),
                canViewReports = RolePermissionMatrix.hasPermission(member, PosPermission.VIEW_REPORTS) ||
                    RolePermissionMatrix.hasPermission(member, PosPermission.VIEW_INTELLIGENCE)
            )
        }
    }
}

data class GlobalSearchRequest(
    val query: String,
    val category: SearchCategory = SearchCategory.ALL,
    val activeBranchId: String = "",
    val permissions: SearchPermissions,
    val limit: Int = 20,
    val products: List<Product> = emptyList(),
    val customers: List<Customer> = emptyList(),
    val sales: List<Sale> = emptyList(),
    val payments: List<PaymentRecord> = emptyList(),
    val partyPayments: List<PartyPayment> = emptyList(),
    val expenses: List<Expense> = emptyList(),
    val saleDocuments: List<SaleDocument> = emptyList(),
    val smsRecords: List<SmsRecordEntity> = emptyList(),
    val smsTemplates: List<SmsTemplateEntity> = emptyList(),
    val reportCommands: List<GlobalReportJumpItem> = emptyList()
)

data class SearchResultItem(
    val id: String,
    val category: SearchCategory,
    val title: String,
    val subtitle: String,
    val amountMinor: Long? = null,
    val badge: String = "",
    val route: String = "",
    val productId: String? = null,
    val saleId: String? = null,
    val score: Int = 0
)

data class GlobalSearchResult(
    val items: List<SearchResultItem>,
    val totalMatches: Int,
    val hasMore: Boolean,
    val countsByCategory: Map<SearchCategory, Int>
)

/**
 * Global Search 2.0 — pure Kotlin, RBAC-enforced, branch-isolated, paginated search across
 * Products, Customers, Sales, Payments, Expenses, Debts, Invoices/Quotes, and Reports.
 */
object GlobalSearchEngine {

    fun search(request: GlobalSearchRequest): GlobalSearchResult {
        val q = request.query.trim()
        val ql = q.lowercase()
        val branch = request.activeBranchId.trim()
        val perms = request.permissions
        val limit = request.limit.coerceIn(1, 200)

        fun matchesBranch(entityBranchId: String): Boolean =
            branch.isBlank() || entityBranchId.isBlank() || entityBranchId == branch

        fun matchScore(vararg fields: String): Int {
            if (ql.isEmpty()) return 10
            var best = 0
            for (field in fields) {
                if (field.isBlank()) continue
                val fl = field.lowercase()
                when {
                    fl == ql -> best = maxOf(best, 100)
                    fl.startsWith(ql) -> best = maxOf(best, 60)
                    fl.contains(ql) -> best = maxOf(best, 30)
                }
            }
            return best
        }

        val allMatches = mutableListOf<SearchResultItem>()

        if (perms.canViewProducts) {
            for (p in request.products) {
                if (!p.isActive || !matchesBranch(p.branchId)) continue
                val score = matchScore(p.sku, p.barcode, p.name, p.category)
                if (score > 0) {
                    allMatches.add(
                        SearchResultItem(
                            id = "prod_${p.id}",
                            category = SearchCategory.PRODUCTS,
                            title = p.name,
                            subtitle = "SKU ${p.sku} • Stock ${p.stockQty} ${p.unit}",
                            amountMinor = p.sellingPriceMinor,
                            badge = if (p.stockQty <= p.minStockLevel) "LOW" else p.category.take(12),
                            route = "POS",
                            productId = p.id,
                            score = score
                        )
                    )
                }
            }
        }

        if (perms.canViewCustomers) {
            for (c in request.customers) {
                val score = matchScore(c.phone, c.name, c.email, c.gstinOrTin)
                if (score > 0) {
                    allMatches.add(
                        SearchResultItem(
                            id = "cust_${c.id}",
                            category = SearchCategory.CUSTOMERS,
                            title = c.name,
                            subtitle = listOfNotNull(
                                c.phone.takeIf { it.isNotBlank() },
                                c.customerType.takeIf { it.isNotBlank() }
                            ).joinToString(" • ").ifBlank { "Customer" },
                            amountMinor = if (perms.canViewDebts) c.outstandingBalanceMinor else null,
                            badge = if (c.outstandingBalanceMinor > 0L) "DEBT" else "OK",
                            route = if (perms.canViewDebts && c.outstandingBalanceMinor > 0L) "TREASURY" else "CRM_SUPPLY",
                            score = score
                        )
                    )
                }
            }
        }

        if (perms.canViewDebts) {
            for (c in request.customers) {
                if (c.outstandingBalanceMinor <= 0L) continue
                val score = matchScore(c.name, c.phone, "debt", "overdue", "credit")
                if (score > 0) {
                    allMatches.add(
                        SearchResultItem(
                            id = "debt_${c.id}",
                            category = SearchCategory.DEBTS,
                            title = "${c.name} — Receivable",
                            subtitle = c.phone.ifBlank { "Customer Credit Ledger" },
                            amountMinor = c.outstandingBalanceMinor,
                            badge = "DUE",
                            route = "TREASURY",
                            score = score
                        )
                    )
                }
            }
        }

        if (perms.canViewSales) {
            for (s in request.sales) {
                if (!matchesBranch(s.branchId)) continue
                val score = matchScore(s.receiptNumber, s.customerName, s.paymentSummary, s.status)
                if (score > 0) {
                    allMatches.add(
                        SearchResultItem(
                            id = "sale_${s.id}",
                            category = SearchCategory.SALES,
                            title = s.receiptNumber,
                            subtitle = "${s.customerName.ifBlank { "Walk-in" }} • ${s.paymentSummary}",
                            amountMinor = (s.totalMinor - s.refundedMinor).coerceAtLeast(0L),
                            badge = s.status,
                            route = "HOME",
                            saleId = s.id,
                            score = score
                        )
                    )
                }
            }
        }

        if (perms.canViewPayments) {
            for (pay in request.payments) {
                if (!matchesBranch(pay.branchId)) continue
                val score = matchScore(pay.receiptNumber, pay.providerRef, pay.providerTxId, pay.method)
                if (score > 0) {
                    allMatches.add(
                        SearchResultItem(
                            id = "pay_${pay.id}",
                            category = SearchCategory.PAYMENTS,
                            title = "${pay.method} • ${pay.receiptNumber.ifBlank { pay.id.take(8) }}",
                            subtitle = "${pay.status} • Ref: ${pay.providerRef.ifBlank { "Internal" }}",
                            amountMinor = pay.amountMinor,
                            badge = pay.status,
                            route = "FINANCE",
                            score = score
                        )
                    )
                }
            }
            for (pp in request.partyPayments) {
                if (!matchesBranch(pp.branchId)) continue
                val score = matchScore(pp.receiptNumber, pp.partyName, pp.referenceNo, pp.method)
                if (score > 0) {
                    allMatches.add(
                        SearchResultItem(
                            id = "pp_${pp.id}",
                            category = SearchCategory.PAYMENTS,
                            title = "${pp.partyName} (${pp.direction})",
                            subtitle = "${pp.method} • ${pp.receiptNumber.ifBlank { pp.referenceNo }}",
                            amountMinor = pp.amountMinor,
                            badge = pp.status,
                            route = "FINANCE",
                            score = score
                        )
                    )
                }
            }
        }

        if (perms.canViewExpenses) {
            for (exp in request.expenses) {
                if (!matchesBranch(exp.branchId)) continue
                val score = matchScore(exp.expenseNumber, exp.title, exp.category, exp.firmName)
                if (score > 0) {
                    allMatches.add(
                        SearchResultItem(
                            id = "exp_${exp.id}",
                            category = SearchCategory.EXPENSES,
                            title = exp.title.ifBlank { exp.category },
                            subtitle = "${exp.category} • ${exp.expenseDateIso}",
                            amountMinor = exp.amountMinor,
                            badge = exp.paymentMethod,
                            route = "FINANCE:EXPENSES",
                            score = score
                        )
                    )
                }
            }
        }

        if (perms.canViewInvoicesQuotes) {
            for (doc in request.saleDocuments) {
                if (!matchesBranch(doc.branchId)) continue
                val score = matchScore(doc.docNumber, doc.customerName, doc.docType, doc.status)
                if (score > 0) {
                    allMatches.add(
                        SearchResultItem(
                            id = "doc_${doc.id}",
                            category = SearchCategory.INVOICES_QUOTES,
                            title = "${doc.docType} #${doc.docNumber}",
                            subtitle = "${doc.customerName.ifBlank { "Customer" }} • ${doc.status}",
                            amountMinor = doc.totalMinor,
                            badge = doc.status,
                            route = "DOCUMENTS",
                            score = score
                        )
                    )
                }
            }
        }

        if (perms.canViewMessages) {
            for (msg in request.smsRecords) {
                if (!matchesBranch(msg.branchId)) continue
                val score = matchScore(msg.recipientPhone, msg.customerName, msg.reference, msg.messageBody, msg.status)
                if (score > 0) {
                    allMatches.add(
                        SearchResultItem(
                            id = "sms_${msg.localId}",
                            category = SearchCategory.MESSAGES,
                            title = msg.customerName.ifBlank { msg.recipientPhone },
                            subtitle = "${msg.recipientPhone} • ${msg.messageBody.take(60)}",
                            badge = msg.status,
                            route = "SMS_CENTER",
                            score = score
                        )
                    )
                }
            }
        }

        if (perms.canViewTemplates) {
            for (tpl in request.smsTemplates) {
                val score = matchScore(tpl.code, tpl.titleEn, tpl.titleSw, tpl.category, tpl.bodyEn, tpl.bodySw)
                if (score > 0) {
                    allMatches.add(
                        SearchResultItem(
                            id = "tpl_${tpl.id}",
                            category = SearchCategory.TEMPLATES,
                            title = "${tpl.code} — ${tpl.titleEn}",
                            subtitle = tpl.category,
                            badge = if (tpl.isActive) "ACTIVE" else "OFF",
                            route = "SMS_CENTER:TEMPLATES",
                            score = score
                        )
                    )
                }
            }
        }

        if (perms.canViewReports) {
            for (cmd in request.reportCommands) {
                val score = matchScore(cmd.label, cmd.route)
                if (score > 0) {
                    allMatches.add(
                        SearchResultItem(
                            id = "cmd_${cmd.route}",
                            category = SearchCategory.REPORTS,
                            title = cmd.label,
                            subtitle = cmd.route,
                            badge = if (cmd.highlighted) "PINNED" else "JUMP",
                            route = cmd.route,
                            score = score + if (cmd.highlighted && q.isBlank()) 20 else 0
                        )
                    )
                }
            }
        }

        val countsByCategory = allMatches.groupingBy { it.category }.eachCount()
        val filtered = if (request.category == SearchCategory.ALL) {
            allMatches
        } else {
            allMatches.filter { it.category == request.category }
        }
        val sorted = filtered.sortedWith(
            compareByDescending<SearchResultItem> { it.score }.thenBy { it.title }
        )
        val paged = sorted.take(limit)
        return GlobalSearchResult(
            items = paged,
            totalMatches = sorted.size,
            hasMore = sorted.size > paged.size,
            countsByCategory = countsByCategory
        )
    }
}

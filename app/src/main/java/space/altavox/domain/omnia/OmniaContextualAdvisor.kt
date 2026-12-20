package space.altavox.domain.omnia

import space.altavox.domain.model.StockTransferStatus

/**
 * Deterministic, rule-based contextual next-action advisor.
 * Never auto-executes actions and never fabricates AI responses.
 */
object OmniaContextualAdvisor {

    fun recommend(
        record: OmniaRecordRef,
        context: OmniaActionContext
    ): List<OmniaRecommendation> {
        val list = mutableListOf<OmniaRecommendation>()
        val status = record.status.uppercase()

        when (record.entityType) {
            OmniaEntityType.PRODUCT, OmniaEntityType.SERVICE -> {
                if (!record.isActive) {
                    list += OmniaRecommendation(
                        actionId = OmniaIds.PRODUCT_RESTORE,
                        badgeEn = "Archived",
                        badgeSw = "Imehifadhiwa",
                        reasonEn = "Restore item to sell or adjust stock again.",
                        reasonSw = "Rejesha bidhaa ili iuzwe au stoo irekebishwe.",
                        priority = 1
                    )
                } else if (record.entityType == OmniaEntityType.PRODUCT) {
                    val stockQty = record.numericHints["stockQty"]
                    val minStock = record.numericHints["minStockLevel"] ?: 5L
                    if (stockQty != null && stockQty <= 0L) {
                        list += OmniaRecommendation(
                            actionId = OmniaIds.PRODUCT_ADJUST_STOCK,
                            badgeEn = "Out of Stock",
                            badgeSw = "Imeisha Stoo",
                            reasonEn = "Stock is empty; restock or transfer from another branch.",
                            reasonSw = "Stoo imeisha; ongeza au hamisha kutoka tawi jingine.",
                            priority = 1
                        )
                        list += OmniaRecommendation(
                            actionId = OmniaIds.PRODUCT_TRANSFER_STOCK,
                            badgeEn = "Transfer",
                            badgeSw = "Hamisha",
                            reasonEn = "Request stock transfer from another branch.",
                            reasonSw = "Omba uhamisho wa stoo kutoka tawi jingine.",
                            priority = 2
                        )
                    } else if (stockQty != null && stockQty <= minStock) {
                        list += OmniaRecommendation(
                            actionId = OmniaIds.PRODUCT_ADJUST_STOCK,
                            badgeEn = "Low Stock",
                            badgeSw = "Stoo Ndogo",
                            reasonEn = "At or below minimum threshold ($stockQty / $minStock).",
                            reasonSw = "Imefika au iko chini ya kiwango cha chini ($stockQty / $minStock).",
                            priority = 2
                        )
                    }
                }
            }

            OmniaEntityType.CUSTOMER, OmniaEntityType.DEBTOR -> {
                if (record.amountMinor > 0L) {
                    list += OmniaRecommendation(
                        actionId = OmniaIds.CUSTOMER_RECORD_PAYMENT,
                        badgeEn = "Balance Due",
                        badgeSw = "Ana Deni",
                        reasonEn = "Record a full or partial debt repayment.",
                        reasonSw = "Rekodi malipo kamili au sehemu ya deni.",
                        priority = 1
                    )
                    list += OmniaRecommendation(
                        actionId = OmniaIds.CUSTOMER_SCHEDULE_REMINDER,
                        badgeEn = "Follow Up",
                        badgeSw = "Fuatilia",
                        reasonEn = "Schedule a payment reminder for this balance.",
                        reasonSw = "Panga ukumbusho wa malipo kwa salio hili.",
                        priority = 2
                    )
                }
                if (context.duplicateHintCount > 0) {
                    list += OmniaRecommendation(
                        actionId = OmniaIds.INSPECT_RECORD,
                        badgeEn = "Possible Duplicate",
                        badgeSw = "Inawezekana Nakala",
                        reasonEn = "${context.duplicateHintCount} other customer record(s) share this phone or name.",
                        reasonSw = "Rekodi ${context.duplicateHintCount} nyingine zinafanana jina au namba.",
                        priority = 3
                    )
                }
            }

            OmniaEntityType.SALE -> {
                val balanceDue = record.numericHints["balanceDueMinor"] ?: 0L
                if (status == "COMPLETED" && balanceDue > 0L) {
                    list += OmniaRecommendation(
                        actionId = OmniaIds.SALE_COLLECT_PAYMENT,
                        badgeEn = "Unpaid Balance",
                        badgeSw = "Salio Halijalipwa",
                        reasonEn = "Collect remaining balance on this invoice.",
                        reasonSw = "Kusanya salio lililobaki kwenye ankara hii.",
                        priority = 1
                    )
                } else {
                    list += OmniaRecommendation(
                        actionId = OmniaIds.SALE_VIEW_RECEIPT,
                        badgeEn = "Receipt",
                        badgeSw = "Risiti",
                        reasonEn = "Preview, print, or share this receipt.",
                        reasonSw = "Tazama, chapisha au shiriki risiti hii.",
                        priority = 3
                    )
                }
            }

            OmniaEntityType.OFFLINE_SALE, OmniaEntityType.OFFLINE_EXPENSE -> {
                if (status !in setOf("SYNCHRONIZED", "VERIFIED", "ACCEPTED")) {
                    list += OmniaRecommendation(
                        actionId = OmniaIds.OFFLINE_RETRY_SYNC,
                        badgeEn = "Pending Sync",
                        badgeSw = "Inasubiri Sync",
                        reasonEn = "Re-queue and sync this local record when online.",
                        reasonSw = "Panga upya na usawazishe rekodi hii ukiwa mtandaoni.",
                        priority = 1
                    )
                }
            }

            OmniaEntityType.PURCHASE_ORDER -> {
                when (status) {
                    "PENDING", "DRAFT" -> list += OmniaRecommendation(
                        actionId = OmniaIds.PO_APPROVE,
                        badgeEn = "Needs Approval",
                        badgeSw = "Inahitaji Idhini",
                        reasonEn = "Approve this purchase order before receiving goods.",
                        reasonSw = "Idhinisha oda hii ya manunuzi kabla ya kupokea bidhaa.",
                        priority = 1
                    )
                    "ORDERED", "APPROVED", "PARTIALLY_RECEIVED" -> list += OmniaRecommendation(
                        actionId = OmniaIds.PO_RECEIVE_GOODS,
                        badgeEn = "Awaiting Goods",
                        badgeSw = "Inasubiri Bidhaa",
                        reasonEn = "Receive stock into inventory for this PO.",
                        reasonSw = "Pokea bidhaa kwenye stoo kwa oda hii.",
                        priority = 1
                    )
                }
            }

            OmniaEntityType.STOCK_TRANSFER -> {
                when (status) {
                    StockTransferStatus.REQUESTED -> list += OmniaRecommendation(
                        actionId = OmniaIds.TRANSFER_APPROVE,
                        badgeEn = "Approve",
                        badgeSw = "Idhinisha",
                        reasonEn = "Approve transfer request so dispatch can proceed.",
                        reasonSw = "Idhinisha ombi la uhamisho ili kutuma bidhaa.",
                        priority = 1
                    )
                    StockTransferStatus.APPROVED -> list += OmniaRecommendation(
                        actionId = OmniaIds.TRANSFER_DISPATCH,
                        badgeEn = "Ready to Ship",
                        badgeSw = "Tayari Kutumwa",
                        reasonEn = "Dispatch stock from the source branch.",
                        reasonSw = "Tuma stoo kutoka tawi la chanzo.",
                        priority = 1
                    )
                    StockTransferStatus.IN_TRANSIT -> list += OmniaRecommendation(
                        actionId = OmniaIds.TRANSFER_RECEIVE,
                        badgeEn = "In Transit",
                        badgeSw = "Njiani",
                        reasonEn = "Confirm receipt at the destination branch.",
                        reasonSw = "Thibitisha upokeaji kwenye tawi lengwa.",
                        priority = 1
                    )
                }
            }

            OmniaEntityType.SERVICE_ORDER -> {
                val balance = record.numericHints["balanceAmountMinor"] ?: 0L
                when (status) {
                    "PENDING", "IN_PROGRESS", "DESIGNING" -> list += OmniaRecommendation(
                        actionId = OmniaIds.SERVICE_ORDER_MARK_READY,
                        badgeEn = "In Progress",
                        badgeSw = "Inaendelea",
                        reasonEn = "Mark this service job ready for pickup.",
                        reasonSw = "Weka alama kuwa oda hii iko tayari kuchukuliwa.",
                        priority = 2
                    )
                    "READY" -> list += OmniaRecommendation(
                        actionId = if (balance > 0L) OmniaIds.SERVICE_ORDER_ADD_TO_CART else OmniaIds.SERVICE_ORDER_MARK_COMPLETED,
                        badgeEn = if (balance > 0L) "Collect Balance" else "Ready",
                        badgeSw = if (balance > 0L) "Kusanya Salio" else "Tayari",
                        reasonEn = if (balance > 0L) "Send remaining balance to POS checkout." else "Complete and close this job.",
                        reasonSw = if (balance > 0L) "Tuma salio lililobaki kwenye kikapu cha POS." else "Kamilisha na funga oda hii.",
                        priority = 1
                    )
                }
            }

            OmniaEntityType.PAYMENT -> {
                if (status in setOf("PENDING", "UNVERIFIED", "RECONCILIATION_REQUIRED")) {
                    list += OmniaRecommendation(
                        actionId = OmniaIds.PAYMENT_OPEN_RECONCILE,
                        badgeEn = "Reconcile",
                        badgeSw = "Linganisha",
                        reasonEn = "Review provider reference and reconcile manually.",
                        reasonSw = "Kagua namba ya rejea na ulinganishe kwa mkono.",
                        priority = 1
                    )
                }
            }

            else -> Unit
        }

        return list.sortedBy { it.priority }.take(3)
    }
}

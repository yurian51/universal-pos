package space.altavox.domain.engines

import space.altavox.domain.model.ReplenishmentRecommendation
import space.altavox.domain.model.RiskAlert

enum class AutopilotActionKind {
    REVIEW_RISK,
    CREATE_PURCHASE_ORDER
}

data class AutopilotRecommendation(
    val id: String,
    val title: String,
    val titleSw: String,
    val explanation: String,
    val explanationSw: String,
    val evidence: String,
    val evidenceSw: String,
    val nextStep: String,
    val nextStepSw: String,
    val route: String,
    val priority: String,
    val valueMinor: Long,
    val valueLabel: String,
    val actionKind: AutopilotActionKind,
    val restock: ReplenishmentRecommendation? = null
)

object BusinessAutopilotEngine {
    fun buildRecommendations(
        riskAlerts: List<RiskAlert>,
        replenishment: List<ReplenishmentRecommendation>,
        limit: Int = 3
    ): List<AutopilotRecommendation> {
        if (limit <= 0) return emptyList()

        val risks = riskAlerts
            .distinctBy { it.id }
            .filter { it.status == "OPEN" || it.status == "INVESTIGATING" }
            .map { alert ->
                AutopilotRecommendation(
                    id = "risk:${alert.id}",
                    title = alert.title.ifBlank { alert.category },
                    titleSw = when (alert.category) {
                        "CASH_VARIANCE" -> "Tofauti ya droo ya fedha"
                        "UNRECONCILED_PAYMENT" -> "Malipo hayajalinganishwa"
                        "STOCK_SHRINKAGE" -> "Upungufu wa stoo unahitaji ukaguzi"
                        "EXCESSIVE_DISCOUNT" -> "Punguzo limevuka kiwango"
                        "NEGATIVE_MARGIN" -> "Mauzo chini ya gharama"
                        "MARGIN_EROSION" -> "Faida ya mauzo iko chini"
                        else -> alert.title.ifBlank { alert.category }
                    },
                    explanation = alert.explanation,
                    explanationSw = when (alert.category) {
                        "CASH_VARIANCE" -> "Fedha zilizotarajiwa na zilizohesabiwa zinatofautiana. Hakiki droo na rekodi hatua."
                        "UNRECONCILED_PAYMENT" -> "Malipo yanahitaji kulinganishwa na taarifa ya mtoa huduma."
                        "STOCK_SHRINKAGE" -> "Mabadiliko hasi ya stoo yamebainika. Hakiki rekodi na uchunguzi."
                        "EXCESSIVE_DISCOUNT" -> "Punguzo limevuka kiwango cha biashara. Kagua risiti na urekodi uamuzi."
                        "NEGATIVE_MARGIN" -> "Mauzo haya yanaonyesha hasara ya faida ghafi. Hakiki gharama na bei."
                        "MARGIN_EROSION" -> "Faida ghafi iko chini ya lengo lililowekwa. Kagua mauzo."
                        else -> "Tahadhari hii inahitaji ukaguzi wa biashara."
                    },
                    evidence = alert.evidenceSummary.ifBlank { "Recorded ${alert.category} alert" },
                    evidenceSw = alert.evidenceSummary.ifBlank { "Rekodi ya tahadhari: ${alert.category}" },
                    nextStep = when (alert.category) {
                        "CASH_VARIANCE" -> "Reconcile the cash drawer and record the review."
                        "UNRECONCILED_PAYMENT" -> "Match the payment against the provider settlement."
                        "STOCK_SHRINKAGE" -> "Check the stock movement and record the investigation."
                        "EXCESSIVE_DISCOUNT", "NEGATIVE_MARGIN", "MARGIN_EROSION" ->
                            "Review the sale and record the decision."
                        else -> "Review the alert and record the follow-up."
                    },
                    nextStepSw = when (alert.category) {
                        "CASH_VARIANCE" -> "Linganishia droo ya fedha na rekodi ukaguzi."
                        "UNRECONCILED_PAYMENT" -> "Linganisha malipo na taarifa ya mtoa huduma."
                        "STOCK_SHRINKAGE" -> "Kagua mabadiliko ya stoo na rekodi uchunguzi."
                        "EXCESSIVE_DISCOUNT", "NEGATIVE_MARGIN", "MARGIN_EROSION" ->
                            "Kagua mauzo haya na rekodi uamuzi."
                        else -> "Kagua tahadhari na rekodi hatua iliyochukuliwa."
                    },
                    route = "PROFIT_PROTECTION",
                    priority = alert.severity,
                    valueMinor = alert.estimatedImpactMinor.coerceAtLeast(0L),
                    valueLabel = "Potential exposure",
                    actionKind = AutopilotActionKind.REVIEW_RISK
                )
            }

        val restocks = replenishment
            .distinctBy { it.productId }
            .map { recommendation ->
                AutopilotRecommendation(
                    id = "restock:${recommendation.productId}",
                    title = "Restock ${recommendation.productName}",
                    titleSw = "Jaza stoo: ${recommendation.productName}",
                    explanation = if (recommendation.estimatedUnitCostMinor > 0L) {
                        recommendation.rationale
                    } else {
                        "No purchase unit cost is recorded. Verify the supplier cost before creating an order."
                    },
                    explanationSw = if (recommendation.estimatedUnitCostMinor <= 0L) {
                        "Gharama ya ununuzi haijawekwa. Hakiki gharama ya supplier kabla ya kuunda oda."
                    } else if (recommendation.observedSoldUnits30d > 0L) {
                        "Kiasi cha stoo na kasi ya mauzo ya siku 30 vinaonyesha hatari ya kuishiwa kabla ya kujaza tena."
                    } else {
                        "Kiasi kilichopo kimefikia kiwango cha chini au cha usalama; hakuna mauzo yaliyorekodiwa siku 30 zilizopita."
                    },
                    evidence = buildString {
                        append("${recommendation.currentStock} in stock")
                        if (recommendation.observedSoldUnits30d > 0L) {
                            append(" · ${recommendation.observedSoldUnits30d} sold in 30 days")
                        } else {
                            append(" · no recorded sales in the last 30 days")
                        }
                        if (recommendation.daysOfCover < 900.0) {
                            append(" · %.1f days of cover".format(java.util.Locale.ROOT, recommendation.daysOfCover))
                        }
                    },
                    evidenceSw = buildString {
                        append("Stoo: ${recommendation.currentStock}")
                        if (recommendation.observedSoldUnits30d > 0L) {
                            append(" · ${recommendation.observedSoldUnits30d} zimeuzwa siku 30")
                        } else {
                            append(" · hakuna mauzo yaliyorekodiwa siku 30")
                        }
                        if (recommendation.daysOfCover < 900.0) {
                            append(" · stoo ya %.1f siku".format(java.util.Locale.ROOT, recommendation.daysOfCover))
                        }
                    },
                    nextStep = if (recommendation.estimatedUnitCostMinor > 0L) {
                        "Create a purchase order for ${recommendation.suggestedOrderQty} units from ${recommendation.recommendedSupplierName}."
                    } else {
                        "Review the supplier and enter a verified purchase cost before ordering."
                    },
                    nextStepSw = if (recommendation.estimatedUnitCostMinor > 0L) {
                        "Unda oda ya ununuzi ya ${recommendation.suggestedOrderQty} kutoka ${recommendation.recommendedSupplierName}."
                    } else {
                        "Kagua supplier na uweke gharama sahihi ya ununuzi kabla ya kuagiza."
                    },
                    route = "OPERATIONS_HUB",
                    priority = when {
                        recommendation.urgency == "CRITICAL" -> "CRITICAL"
                        recommendation.urgency == "HIGH" -> "HIGH"
                        else -> "MEDIUM"
                    },
                    valueMinor = recommendation.estimatedTotalCostMinor.coerceAtLeast(0L),
                    valueLabel = "Estimated order value",
                    actionKind = AutopilotActionKind.CREATE_PURCHASE_ORDER,
                    restock = recommendation
                )
            }

        return (risks + restocks)
            .sortedWith(
                compareBy<AutopilotRecommendation> { priorityRank(it.priority) }
                    .thenBy { if (it.actionKind == AutopilotActionKind.REVIEW_RISK) 0 else 1 }
                    .thenByDescending { it.valueMinor }
                    .thenBy { it.id }
            )
            .take(limit)
    }

    private fun priorityRank(priority: String): Int = when (priority) {
        "CRITICAL" -> 0
        "WARNING", "HIGH" -> 1
        else -> 2
    }
}

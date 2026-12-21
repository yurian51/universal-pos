package space.altavox.domain.enterprise.v4

import org.json.JSONArray
import org.json.JSONObject
import space.altavox.data.local.BusinessRuleEntity

enum class RuleScope(val labelEn: String, val labelSw: String) {
    SALE("Sale", "Mauzo"),
    PRODUCT("Product", "Bidhaa"),
    EXPENSE("Expense", "Matumizi"),
    STOCK("Stock", "Stoo"),
    DEBT("Customer Debt", "Madeni")
}

enum class RuleOperator(val symbol: String) {
    EQ("=="),
    NEQ("!="),
    GT(">"),
    GTE(">="),
    LT("<"),
    LTE("<="),
    CONTAINS("contains");

    companion object {
        fun fromStored(raw: String): RuleOperator =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: EQ
    }
}

enum class RuleActionType(val labelEn: String, val labelSw: String) {
    FLAG_REVIEW("Flag for Review", "Weka Alama ya Ukaguzi"),
    REQUIRE_APPROVAL("Require Approval", "Hitaji Idhini"),
    BLOCK_ACTION("Block Operation", "Zuia Kitendo"),
    ADD_TAG("Attach Warning Tag", "Ongeza Lebo"),
    NOTIFY_MANAGER("Notify Manager", "Arifu Meneja");

    companion object {
        fun fromStored(raw: String): RuleActionType =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: FLAG_REVIEW
    }
}

data class RuleCondition(
    val field: String,
    val operator: RuleOperator,
    val value: String
)

data class RuleEvaluationOutcome(
    val ruleId: String,
    val ruleName: String,
    val ruleVersion: Int,
    val matched: Boolean,
    val actionType: RuleActionType,
    val summary: String,
    val skippedReason: String = ""
)

data class RuleConflictWarning(
    val ruleAId: String,
    val ruleAName: String,
    val ruleBId: String,
    val ruleBName: String,
    val reason: String
)

/**
 * Deterministic, structured JSON business rule engine (zero arbitrary scripts/eval).
 * Supports AND/OR logic, priority sorting, effective dates, dry-run evaluation, and conflict detection.
 */
object BusinessRulesEngine {

    fun encodeConditions(conditions: List<RuleCondition>): String {
        val arr = JSONArray()
        conditions.forEach { c ->
            arr.put(
                JSONObject()
                    .put("field", c.field.trim())
                    .put("operator", c.operator.name)
                    .put("value", c.value.trim())
            )
        }
        return arr.toString()
    }

    fun decodeConditions(json: String): List<RuleCondition> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val field = obj.optString("field").trim()
                    if (field.isNotEmpty()) {
                        add(
                            RuleCondition(
                                field = field,
                                operator = RuleOperator.fromStored(obj.optString("operator")),
                                value = obj.optString("value").trim()
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun evaluateRule(
        rule: BusinessRuleEntity,
        facts: Map<String, String>,
        nowEpochMs: Long = System.currentTimeMillis(),
        ignoreEnabledForDryRun: Boolean = false
    ): RuleEvaluationOutcome {
        val actionType = RuleActionType.fromStored(rule.actionType)
        if (!rule.enabled && !ignoreEnabledForDryRun) {
            return RuleEvaluationOutcome(
                rule.id, rule.name, rule.version, false, actionType,
                summary = "Skipped (rule disabled)",
                skippedReason = "DISABLED"
            )
        }
        if (rule.effectiveFromEpochMs > 0L && nowEpochMs < rule.effectiveFromEpochMs) {
            return RuleEvaluationOutcome(
                rule.id, rule.name, rule.version, false, actionType,
                summary = "Skipped (not yet effective)",
                skippedReason = "NOT_YET_EFFECTIVE"
            )
        }
        if (rule.effectiveUntilEpochMs > 0L && nowEpochMs > rule.effectiveUntilEpochMs) {
            return RuleEvaluationOutcome(
                rule.id, rule.name, rule.version, false, actionType,
                summary = "Skipped (expired effective window)",
                skippedReason = "EXPIRED"
            )
        }

        val conditions = decodeConditions(rule.conditionsJson)
        if (conditions.isEmpty()) {
            return RuleEvaluationOutcome(
                rule.id, rule.name, rule.version, false, actionType,
                summary = "No conditions defined",
                skippedReason = "NO_CONDITIONS"
            )
        }

        val normalizedFacts = facts.entries.associate { it.key.trim().lowercase() to it.value.trim() }
        val results = conditions.map { cond ->
            val actual = normalizedFacts[cond.field.trim().lowercase()]
            evaluateCondition(actual, cond.operator, cond.value)
        }

        val matched = if (rule.logicMode.equals("ANY", ignoreCase = true)) {
            results.any { it }
        } else {
            results.all { it }
        }

        val condSummary = conditions.joinToString(if (rule.logicMode.equals("ANY", true)) " OR " else " AND ") {
            "${it.field} ${it.operator.symbol} ${it.value}"
        }
        return RuleEvaluationOutcome(
            ruleId = rule.id,
            ruleName = rule.name,
            ruleVersion = rule.version,
            matched = matched,
            actionType = actionType,
            summary = if (matched) {
                "MATCHED [$condSummary] → ${actionType.labelEn}"
            } else {
                "Did not match [$condSummary]"
            }
        )
    }

    fun evaluateAllForScope(
        rules: List<BusinessRuleEntity>,
        scope: RuleScope,
        facts: Map<String, String>,
        nowEpochMs: Long = System.currentTimeMillis()
    ): List<RuleEvaluationOutcome> = rules
        .filter { it.scope.equals(scope.name, ignoreCase = true) }
        .sortedBy { it.priority }
        .map { evaluateRule(it, facts, nowEpochMs) }

    fun detectConflicts(rules: List<BusinessRuleEntity>): List<RuleConflictWarning> {
        val active = rules.filter { it.enabled }.sortedBy { it.priority }
        val warnings = mutableListOf<RuleConflictWarning>()
        for (i in active.indices) {
            for (j in i + 1 until active.size) {
                val a = active[i]
                val b = active[j]
                if (!a.scope.equals(b.scope, ignoreCase = true)) continue
                val condA = a.conditionsJson.trim()
                val condB = b.conditionsJson.trim()
                if (condA.isNotEmpty() && condA == condB && a.actionType != b.actionType) {
                    warnings += RuleConflictWarning(
                        ruleAId = a.id,
                        ruleAName = a.name,
                        ruleBId = b.id,
                        ruleBName = b.name,
                        reason = "Identical conditions on ${a.scope} trigger conflicting actions (${a.actionType} vs ${b.actionType}). Priority ${a.priority} wins first."
                    )
                }
            }
        }
        return warnings
    }

    private fun evaluateCondition(actual: String?, op: RuleOperator, expected: String): Boolean {
        if (actual == null) return false
        val actualNum = actual.toBigDecimalOrNull()
        val expectedNum = expected.toBigDecimalOrNull()
        return when (op) {
            RuleOperator.EQ -> {
                if (actualNum != null && expectedNum != null) actualNum.compareTo(expectedNum) == 0
                else actual.equals(expected, ignoreCase = true)
            }
            RuleOperator.NEQ -> {
                if (actualNum != null && expectedNum != null) actualNum.compareTo(expectedNum) != 0
                else !actual.equals(expected, ignoreCase = true)
            }
            RuleOperator.GT -> actualNum != null && expectedNum != null && actualNum.compareTo(expectedNum) > 0
            RuleOperator.GTE -> actualNum != null && expectedNum != null && actualNum.compareTo(expectedNum) >= 0
            RuleOperator.LT -> actualNum != null && expectedNum != null && actualNum.compareTo(expectedNum) < 0
            RuleOperator.LTE -> actualNum != null && expectedNum != null && actualNum.compareTo(expectedNum) <= 0
            RuleOperator.CONTAINS -> actual.contains(expected, ignoreCase = true)
        }
    }
}

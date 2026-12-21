package space.altavox.domain.enterprise.v4

import org.json.JSONArray
import org.json.JSONObject
import space.altavox.data.local.ApprovalRequestEntity

enum class ApprovalStatus(val labelEn: String, val labelSw: String) {
    PENDING("Pending", "Inasubiri"),
    APPROVED("Approved", "Imeidhinishwa"),
    REJECTED("Rejected", "Imekataliwa"),
    CANCELLED("Cancelled", "Imesitishwa");

    companion object {
        fun fromStored(raw: String): ApprovalStatus =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: PENDING
    }
}

enum class ApprovalDecision {
    APPROVE,
    REJECT,
    DELEGATE
}

/**
 * Multi-level Approval & Delegation Engine.
 * Enforces strict four-eyes separation of duties: requesters cannot approve their own requests.
 */
object ApprovalWorkflowEngine {

    /**
     * Computes required approval levels based on minor-unit amount thresholds (TZS default: 500k => 2 levels).
     */
    fun requiredLevelsForAmount(
        amountMinor: Long,
        singleLevelLimitMinor: Long = 50_000_000L // TZS 500,000.00 in minor units
    ): Int = when {
        amountMinor >= singleLevelLimitMinor * 4L -> 3
        amountMinor >= singleLevelLimitMinor -> 2
        else -> 1
    }

    fun validateDecision(
        request: ApprovalRequestEntity,
        decision: ApprovalDecision,
        actorUid: String,
        actorCanApprove: Boolean,
        reason: String,
        delegateTargetUid: String = "",
        delegateTargetName: String = ""
    ): String? {
        if (!actorCanApprove) return "You do not have approval permission for this request."
        if (actorUid.isBlank()) return "Authenticated operator identity is required."
        if (ApprovalStatus.fromStored(request.status) != ApprovalStatus.PENDING) {
            return "Request is already ${request.status} and cannot be modified."
        }

        return when (decision) {
            ApprovalDecision.APPROVE -> {
                // Four-eyes / separation-of-duties enforcement
                if (actorUid == request.requestedByUid) {
                    return "Separation of duties violation: requester cannot approve their own request."
                }
                if (request.delegatedFromUid.isNotBlank() &&
                    request.assignedApproverUid.isNotBlank() &&
                    actorUid != request.assignedApproverUid
                ) {
                    return "This approval was delegated to ${request.assignedApproverName}."
                }
                null
            }
            ApprovalDecision.REJECT -> {
                if (reason.trim().length < 4) "Rejection reason (min 4 chars) is required."
                else null
            }
            ApprovalDecision.DELEGATE -> {
                if (delegateTargetUid.isBlank() || delegateTargetName.isBlank()) {
                    "Select a delegate operator."
                } else if (delegateTargetUid == request.requestedByUid) {
                    "Cannot delegate approval back to the original requester."
                } else if (delegateTargetUid == actorUid) {
                    "Select a different operator for delegation."
                } else null
            }
        }
    }

    fun appendHistoryJson(
        existingJson: String,
        action: String,
        actorUid: String,
        actorName: String,
        note: String,
        level: Int,
        epochMs: Long = System.currentTimeMillis()
    ): String {
        val arr = runCatching { JSONArray(existingJson.ifBlank { "[]" }) }.getOrDefault(JSONArray())
        arr.put(
            JSONObject()
                .put("action", action)
                .put("actorUid", actorUid)
                .put("actorName", actorName)
                .put("note", note.trim())
                .put("level", level)
                .put("epochMs", epochMs)
        )
        return arr.toString()
    }
}

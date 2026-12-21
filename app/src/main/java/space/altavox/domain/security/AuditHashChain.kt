package space.altavox.domain.security

import java.nio.charset.StandardCharsets
import java.security.MessageDigest

data class HashChainedAuditEntry(
    val id: String,
    val businessId: String,
    val branchId: String,
    val action: String,
    val entityType: String,
    val entityId: String,
    val actorUid: String,
    val summary: String,
    val createdEpochMs: Long,
    val prevHash: String,
    val entryHash: String
)

data class HashChainVerificationResult(
    val isValid: Boolean,
    val totalChecked: Int,
    val brokenAtIndex: Int? = null,
    val brokenEntryId: String? = null,
    val summary: String
)

/**
 * Tamper-evident SHA-256 hash chain utility for security & sensitive-operation audit logs.
 */
object AuditHashChain {
    const val GENESIS_HASH = "0000000000000000000000000000000000000000000000000000000000000000"

    fun computeEntryHash(
        prevHash: String,
        businessId: String,
        branchId: String,
        action: String,
        entityType: String,
        entityId: String,
        actorUid: String,
        summary: String,
        createdEpochMs: Long
    ): String {
        val canonical = listOf(
            prevHash.ifBlank { GENESIS_HASH },
            businessId.trim(),
            branchId.trim(),
            action.trim(),
            entityType.trim(),
            entityId.trim(),
            actorUid.trim(),
            summary.trim(),
            createdEpochMs.toString()
        ).joinToString("|")
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(canonical.toByteArray(StandardCharsets.UTF_8))
        return digest.joinToString("") { byte -> "%02x".format(byte) }
    }

    fun verifyChain(entriesAscending: List<HashChainedAuditEntry>): HashChainVerificationResult {
        if (entriesAscending.isEmpty()) {
            return HashChainVerificationResult(
                isValid = true,
                totalChecked = 0,
                summary = "No local security audit entries recorded yet."
            )
        }
        var expectedPrev = GENESIS_HASH
        entriesAscending.forEachIndexed { index, entry ->
            if (entry.prevHash != expectedPrev) {
                return HashChainVerificationResult(
                    isValid = false,
                    totalChecked = index + 1,
                    brokenAtIndex = index,
                    brokenEntryId = entry.id,
                    summary = "Chain link mismatch at entry #${index + 1} (${entry.action})."
                )
            }
            val recomputed = computeEntryHash(
                prevHash = entry.prevHash,
                businessId = entry.businessId,
                branchId = entry.branchId,
                action = entry.action,
                entityType = entry.entityType,
                entityId = entry.entityId,
                actorUid = entry.actorUid,
                summary = entry.summary,
                createdEpochMs = entry.createdEpochMs
            )
            if (!recomputed.equals(entry.entryHash, ignoreCase = true)) {
                return HashChainVerificationResult(
                    isValid = false,
                    totalChecked = index + 1,
                    brokenAtIndex = index,
                    brokenEntryId = entry.id,
                    summary = "Payload hash tampered at entry #${index + 1} (${entry.action})."
                )
            }
            expectedPrev = entry.entryHash
        }
        return HashChainVerificationResult(
            isValid = true,
            totalChecked = entriesAscending.size,
            summary = "Verified ${entriesAscending.size} tamper-evident security audit entries."
        )
    }
}

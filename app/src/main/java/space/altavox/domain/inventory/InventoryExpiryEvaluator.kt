package space.altavox.domain.inventory

import java.time.LocalDate

enum class InventoryExpiryStatus {
    EXPIRED,
    EXPIRING_SOON,
    NOT_EXPIRING,
    INVALID
}

object InventoryExpiryEvaluator {
    fun status(
        expiryDateIso: String,
        today: LocalDate,
        warningDays: Long = 30L
    ): InventoryExpiryStatus? {
        if (expiryDateIso.isBlank()) return null
        val expiryDate = runCatching { LocalDate.parse(expiryDateIso.trim()) }.getOrNull()
            ?: return InventoryExpiryStatus.INVALID

        return when {
            expiryDate.isBefore(today) -> InventoryExpiryStatus.EXPIRED
            !expiryDate.isAfter(today.plusDays(warningDays.coerceAtLeast(0L))) -> InventoryExpiryStatus.EXPIRING_SOON
            else -> InventoryExpiryStatus.NOT_EXPIRING
        }
    }
}

package space.altavox.domain.finance

import space.altavox.domain.model.BusinessPromoCode
import java.time.LocalDate
import java.time.ZoneId

object PromoCodeValidation {
    fun isActiveToday(promo: BusinessPromoCode, timeZone: String, today: LocalDate? = null): Boolean {
        val currentDate = today ?: runCatching {
            LocalDate.now(ZoneId.of(timeZone.ifBlank { "UTC" }))
        }.getOrElse { LocalDate.now(ZoneId.of("UTC")) }
        val startsOn = promo.validFrom.takeIf { it.isNotBlank() }?.let(::parseDate)
            ?: if (promo.validFrom.isBlank()) null else return false
        val endsOn = promo.validTo.takeIf { it.isNotBlank() }?.let(::parseDate)
            ?: if (promo.validTo.isBlank()) null else return false
        return (startsOn == null || currentDate >= startsOn) &&
            (endsOn == null || currentDate <= endsOn)
    }

    private fun parseDate(value: String): LocalDate? {
        if (value.isBlank()) return null
        return runCatching { LocalDate.parse(value.trim()) }.getOrNull()
    }
}

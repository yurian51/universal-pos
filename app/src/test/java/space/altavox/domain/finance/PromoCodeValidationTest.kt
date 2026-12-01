package space.altavox.domain.finance

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import space.altavox.domain.model.BusinessPromoCode
import java.time.LocalDate

class PromoCodeValidationTest {
    @Test
    fun promoWindowIncludesStartAndEndDates() {
        val promo = BusinessPromoCode(validFrom = "2026-12-01", validTo = "2026-12-03")
        assertTrue(PromoCodeValidation.isActiveToday(promo, "UTC", LocalDate.parse("2026-12-01")))
        assertTrue(PromoCodeValidation.isActiveToday(promo, "UTC", LocalDate.parse("2026-12-03")))
        assertFalse(PromoCodeValidation.isActiveToday(promo, "UTC", LocalDate.parse("2026-11-30")))
        assertFalse(PromoCodeValidation.isActiveToday(promo, "UTC", LocalDate.parse("2026-12-04")))
    }

    @Test
    fun blankBoundsAreUnrestrictedAndMalformedBoundsFailClosed() {
        assertTrue(PromoCodeValidation.isActiveToday(BusinessPromoCode(), "UTC", LocalDate.parse("2026-12-01")))
        assertFalse(PromoCodeValidation.isActiveToday(BusinessPromoCode(validFrom = "not-a-date"), "UTC", LocalDate.parse("2026-12-01")))
    }
}

package space.altavox.domain.finance

import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.math.ceil

/**
 * Computes realistic, rounded-up cash tender amounts for one-tap checkout speed.
 *
 * Returned amounts are strictly greater than [targetMinor] (since "Exact" is shown
 * as its own dedicated action) and formatted cleanly for both zero-decimal currencies
 * (e.g. TZS, UGX, KES, RWF) and two-decimal currencies (e.g. USD, EUR, GBP).
 */
object QuickCashTenderCalculator {

    private val zeroDecimalStandardNotes = longArrayOf(
        1_000L, 2_000L, 5_000L, 10_000L, 20_000L, 50_000L, 100_000L
    )
    private val twoDecimalSteps = longArrayOf(
        100L, 500L, 1_000L, 2_000L, 5_000L, 10_000L
    )
    private val twoDecimalStandardNotes = longArrayOf(
        500L, 1_000L, 2_000L, 5_000L, 10_000L, 20_000L
    )

    fun suggestAdditionalTenders(
        targetMinor: Long,
        currency: String,
        maxSuggestions: Int = 4
    ): List<Long> {
        if (maxSuggestions <= 0) return emptyList()
        val twoDec = MoneyFormatter.isTwoDecimalCurrency(currency)
        if (targetMinor <= 0L) {
            val defaults = if (twoDec) {
                listOf(1_000L, 2_000L, 5_000L, 10_000L)
            } else {
                listOf(1_000L, 5_000L, 10_000L, 20_000L)
            }
            return defaults.take(maxSuggestions)
        }

        val steps = if (twoDec) {
            twoDecimalSteps
        } else {
            when {
                targetMinor < 10_000L -> longArrayOf(1_000L, 2_000L, 5_000L, 10_000L, 20_000L, 50_000L)
                targetMinor < 50_000L -> longArrayOf(5_000L, 10_000L, 20_000L, 30_000L, 50_000L, 100_000L)
                else -> longArrayOf(10_000L, 20_000L, 50_000L, 100_000L)
            }
        }
        val notes = if (twoDec) twoDecimalStandardNotes else zeroDecimalStandardNotes
        val candidates = sortedSetOf<Long>()

        for (note in notes) {
            if (note > targetMinor) candidates.add(note)
        }
        for (step in steps) {
            val rounded = roundUpToMultiple(targetMinor, step)
            if (rounded > targetMinor) candidates.add(rounded)
        }

        // For very large totals above the largest standard note, step cleanly upward.
        val largeStep = if (twoDec) 5_000L else 50_000L
        var extra = roundUpToMultiple(targetMinor + 1L, largeStep)
        var guard = 0
        while (candidates.size < maxSuggestions && guard < 16 && extra > targetMinor) {
            candidates.add(extra)
            if (Long.MAX_VALUE - extra < largeStep) break
            extra += largeStep
            guard++
        }

        return candidates.take(maxSuggestions)
    }

    fun formatCompactLabel(amountMinor: Long, currency: String): String {
        val twoDec = MoneyFormatter.isTwoDecimalCurrency(currency)
        return if (twoDec) {
            if (amountMinor % 100L == 0L) {
                String.format(Locale.US, "%,d", amountMinor / 100L)
            } else {
                String.format(Locale.US, "%,.2f", amountMinor / 100.0)
            }
        } else {
            String.format(Locale.US, "%,d", amountMinor)
        }
    }

    private fun roundUpToMultiple(value: Long, step: Long): Long {
        if (step <= 1L) return value
        val multiples = ceil(value.toDouble() / step.toDouble()).toLong()
        return multiples * step
    }
}

/**
 * Date-window presets used to slice the unified Home transaction feed.
 */
enum class HomeTxDateRange {
    ALL,
    TODAY,
    LAST_7_DAYS,
    LAST_30_DAYS;

    fun label(isSw: Boolean): String = when (this) {
        ALL -> if (isSw) "Wakati wote" else "All time"
        TODAY -> if (isSw) "Leo" else "Today"
        LAST_7_DAYS -> if (isSw) "Siku 7" else "7D"
        LAST_30_DAYS -> if (isSw) "Siku 30" else "30D"
    }

    fun matches(
        epochSeconds: Long,
        nowMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        if (this == ALL) return true
        if (epochSeconds <= 0L) return false
        val todayStart = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate().atStartOfDay(zoneId)
        val cutoffSeconds = when (this) {
            ALL -> Long.MIN_VALUE
            TODAY -> todayStart.toEpochSecond()
            LAST_7_DAYS -> todayStart.minusDays(6).toEpochSecond()
            LAST_30_DAYS -> todayStart.minusDays(29).toEpochSecond()
        }
        return epochSeconds >= cutoffSeconds
    }
}

/**
 * Localized greeting and privacy masking helpers for the modern dashboard hero.
 */
object DashboardDisplayHelper {
    const val MASKED_AMOUNT = "••••••"

    fun greetingForHour(hourOfDay: Int, isSw: Boolean): String {
        val normalized = ((hourOfDay % 24) + 24) % 24
        return when (normalized) {
            in 5..11 -> if (isSw) "Habari za asubuhi" else "Good morning"
            in 12..16 -> if (isSw) "Habari za mchana" else "Good afternoon"
            in 17..20 -> if (isSw) "Habari za jioni" else "Good evening"
            else -> if (isSw) "Habari za usiku" else "Good evening"
        }
    }

    fun formatGreetingWithName(hourOfDay: Int, rawDisplayName: String?, isSw: Boolean): String {
        val base = greetingForHour(hourOfDay, isSw)
        val firstName = rawDisplayName
            ?.trim()
            ?.substringBefore(' ')
            ?.substringBefore('@')
            ?.take(24)
            .orEmpty()
        return if (firstName.isNotBlank()) "$base, $firstName" else base
    }

    fun maskIfHidden(formattedAmount: String, hidden: Boolean): String =
        if (hidden) MASKED_AMOUNT else formattedAmount
}

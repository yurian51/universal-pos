package space.altavox.domain.finance

import com.google.firebase.Timestamp
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Formats stored integer minor units using ISO currency precision.
 * TZS and KES retain this app's legacy whole-unit storage scale for existing records.
 */
object MoneyFormatter {
    @Volatile
    private var activeLocaleTag: String = "en-US"
    private val legacyWholeUnitCurrencies = setOf("TZS", "KES")

    fun setLocaleTag(localeTag: String) {
        activeLocaleTag = localeFromTag(localeTag).toLanguageTag()
    }

    fun currencyFractionDigits(currency: String): Int {
        val code = currency.uppercase(Locale.US)
        if (code in legacyWholeUnitCurrencies) return 0
        return runCatching { java.util.Currency.getInstance(code).defaultFractionDigits }
            .getOrDefault(2)
            .takeIf { it >= 0 }
            ?.coerceAtMost(4) ?: 2
    }

    fun minorUnitScale(currency: String): Long = when (currencyFractionDigits(currency)) {
        0 -> 1L
        1 -> 10L
        2 -> 100L
        3 -> 1_000L
        else -> 10_000L
    }

    fun isTwoDecimalCurrency(currency: String): Boolean = currencyFractionDigits(currency) == 2

    fun formatAmountOnly(amountMinor: Long, currency: String = "TZS", localeTag: String = activeLocaleTag): String {
        val code = currency.uppercase(Locale.US)
        val fractionDigits = currencyFractionDigits(code)
        val amount = java.math.BigDecimal.valueOf(amountMinor, fractionDigits)
        val formatter = NumberFormat.getNumberInstance(localeFromTag(localeTag)).apply {
            minimumFractionDigits = fractionDigits
            maximumFractionDigits = fractionDigits
        }
        return formatter.format(amount)
    }

    fun format(amountMinor: Long, currency: String = "TZS", localeTag: String = activeLocaleTag): String {
        val code = currency.uppercase(Locale.US)
        return "$code ${formatAmountOnly(amountMinor, code, localeTag)}"
    }

    fun parseInputToMinor(rawInput: String, currency: String = "TZS", localeTag: String = activeLocaleTag): Long {
        val input = rawInput.trim()
        if (input.isEmpty()) return 0L
        val parser = NumberFormat.getNumberInstance(localeFromTag(localeTag)) as? java.text.DecimalFormat ?: return 0L
        parser.isParseBigDecimal = true
        val position = java.text.ParsePosition(0)
        val amount = parser.parse(input, position) as? java.math.BigDecimal ?: return 0L
        if (position.index != input.length) return 0L
        val fractionDigits = currencyFractionDigits(currency)
        return runCatching {
            amount.setScale(fractionDigits, java.math.RoundingMode.HALF_UP)
                .movePointRight(fractionDigits)
                .longValueExact()
        }.getOrDefault(0L)
    }

    fun minorToPlainInput(amountMinor: Long, currency: String = "TZS", localeTag: String = activeLocaleTag): String {
        val fractionDigits = currencyFractionDigits(currency)
        val amount = java.math.BigDecimal.valueOf(amountMinor, fractionDigits)
        val formatter = NumberFormat.getNumberInstance(localeFromTag(localeTag)).apply {
            isGroupingUsed = false
            minimumFractionDigits = fractionDigits
            maximumFractionDigits = fractionDigits
        }
        return formatter.format(amount)
    }

    fun formatLocalizedNumber(
        value: java.math.BigDecimal,
        localeTag: String,
        minimumFractionDigits: Int = 0,
        maximumFractionDigits: Int = 3
    ): String {
        require(minimumFractionDigits >= 0 && maximumFractionDigits >= minimumFractionDigits)
        val formatter = NumberFormat.getNumberInstance(localeFromTag(localeTag)).apply {
            this.minimumFractionDigits = minimumFractionDigits
            this.maximumFractionDigits = maximumFractionDigits
            roundingMode = java.math.RoundingMode.HALF_UP
        }
        return formatter.format(value)
    }

    fun formatQuantity(
        quantity: java.math.BigDecimal,
        decimalPlaces: Int = 0,
        decimalSeparator: Char = '.',
        groupingSeparator: Char = ','
    ): String {
        require(decimalPlaces in 0..4) { "Quantity precision must be between 0 and 4." }
        require(decimalSeparator != groupingSeparator) { "Quantity separators must differ." }
        require(decimalSeparator in setOf('.', ',')) { "Unsupported decimal separator." }
        require(groupingSeparator in setOf('.', ',', ' ', '\'')) { "Unsupported grouping separator." }
        val symbols = java.text.DecimalFormatSymbols(Locale.US).apply {
            this.decimalSeparator = decimalSeparator
            this.groupingSeparator = groupingSeparator
        }
        val pattern = "#,##0" + if (decimalPlaces == 0) "" else "." + "0".repeat(decimalPlaces)
        return java.text.DecimalFormat(pattern, symbols).apply {
            isGroupingUsed = true
            roundingMode = java.math.RoundingMode.HALF_UP
        }.format(quantity)
    }

    fun formatTimestamp(
        timestamp: Timestamp?,
        timezoneId: String = "Africa/Dar_es_Salaam",
        dateFormat: String = "DD MMM YYYY",
        timeFormat: String = "24H",
        localeTag: String = activeLocaleTag
    ): String {
        val date = timestamp?.toDate() ?: Date()
        return formatDate(date, timezoneId, dateFormat, timeFormat, localeFromTag(localeTag))
    }

    fun formatEpochMillis(
        epochMillis: Long,
        timezoneId: String = "Africa/Dar_es_Salaam",
        dateFormat: String = "DD MMM YYYY",
        timeFormat: String = "24H",
        localeTag: String = activeLocaleTag
    ): String {
        return formatDate(Date(epochMillis), timezoneId, dateFormat, timeFormat, localeFromTag(localeTag))
    }

    private fun formatDate(date: Date, timezoneId: String, dateFormat: String, timeFormat: String, locale: Locale): String {
        val datePattern = when (dateFormat.uppercase(Locale.US)) {
            "DD/MM/YYYY" -> "dd/MM/yyyy"
            "MM/DD/YYYY" -> "MM/dd/yyyy"
            "YYYY-MM-DD" -> "yyyy-MM-dd"
            else -> "dd MMM yyyy"
        }
        val timePattern = if (timeFormat == "12H") "hh:mm a" else "HH:mm"
        val sdf = SimpleDateFormat("$datePattern, $timePattern", locale)
        sdf.timeZone = TimeZone.getTimeZone(timezoneId.ifBlank { "Africa/Dar_es_Salaam" })
        return sdf.format(date)
    }

    private fun localeFromTag(localeTag: String): Locale =
        Locale.forLanguageTag(localeTag.trim().replace('_', '-')).takeIf { it.language.isNotBlank() } ?: Locale.US
}

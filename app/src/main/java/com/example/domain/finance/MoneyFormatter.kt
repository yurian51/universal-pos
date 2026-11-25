package com.example.domain.finance

import com.google.firebase.Timestamp
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Formats integer minor currency units deterministically.
 * For zero-decimal currencies like TZS and KES, 1 minor unit = 1 whole currency unit.
 * For two-decimal currencies like USD, EUR, GBP, 100 minor units = 1.00 unit.
 */
object MoneyFormatter {
    private val twoDecimalCurrencies = setOf("USD", "EUR", "GBP", "ZAR", "CAD", "AUD")

    fun isTwoDecimalCurrency(currency: String): Boolean =
        twoDecimalCurrencies.contains(currency.uppercase(Locale.US))

    fun format(amountMinor: Long, currency: String = "TZS"): String {
        val code = currency.uppercase(Locale.US)
        val nf = NumberFormat.getNumberInstance(Locale.US)
        return if (isTwoDecimalCurrency(code)) {
            nf.minimumFractionDigits = 2
            nf.maximumFractionDigits = 2
            "$code ${nf.format(amountMinor / 100.0)}"
        } else {
            nf.minimumFractionDigits = 0
            nf.maximumFractionDigits = 0
            "$code ${nf.format(amountMinor)}"
        }
    }

    fun parseInputToMinor(rawInput: String, currency: String = "TZS"): Long {
        val cleaned = rawInput.trim().replace(",", "")
        if (cleaned.isEmpty()) return 0L
        val bd = cleaned.toBigDecimalOrNull() ?: return 0L
        return if (isTwoDecimalCurrency(currency)) {
            bd.multiply(java.math.BigDecimal(100L))
                .setScale(0, java.math.RoundingMode.HALF_UP)
                .toLong()
        } else {
            bd.setScale(0, java.math.RoundingMode.HALF_UP).toLong()
        }
    }

    fun minorToPlainInput(amountMinor: Long, currency: String = "TZS"): String {
        return if (isTwoDecimalCurrency(currency)) {
            String.format(Locale.US, "%.2f", amountMinor / 100.0)
        } else {
            amountMinor.toString()
        }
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
        timeFormat: String = "24H"
    ): String {
        val date = timestamp?.toDate() ?: Date()
        return formatDate(date, timezoneId, dateFormat, timeFormat)
    }

    fun formatEpochMillis(
        epochMillis: Long,
        timezoneId: String = "Africa/Dar_es_Salaam",
        dateFormat: String = "DD MMM YYYY",
        timeFormat: String = "24H"
    ): String {
        return formatDate(Date(epochMillis), timezoneId, dateFormat, timeFormat)
    }

    private fun formatDate(date: Date, timezoneId: String, dateFormat: String, timeFormat: String): String {
        val datePattern = when (dateFormat.uppercase(Locale.US)) {
            "DD/MM/YYYY" -> "dd/MM/yyyy"
            "MM/DD/YYYY" -> "MM/dd/yyyy"
            "YYYY-MM-DD" -> "yyyy-MM-dd"
            else -> "dd MMM yyyy"
        }
        val timePattern = if (timeFormat == "12H") "hh:mm a" else "HH:mm"
        val sdf = SimpleDateFormat("$datePattern, $timePattern", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone(timezoneId.ifBlank { "Africa/Dar_es_Salaam" })
        return sdf.format(date)
    }
}

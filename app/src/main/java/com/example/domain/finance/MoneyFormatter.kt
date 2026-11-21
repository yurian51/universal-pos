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

    fun formatTimestamp(
        timestamp: Timestamp?,
        timezoneId: String = "Africa/Dar_es_Salaam",
        dateFormat: String = "DD MMM YYYY"
    ): String {
        val date = timestamp?.toDate() ?: Date()
        return formatDate(date, timezoneId, dateFormat)
    }

    fun formatEpochMillis(
        epochMillis: Long,
        timezoneId: String = "Africa/Dar_es_Salaam",
        dateFormat: String = "DD MMM YYYY"
    ): String {
        return formatDate(Date(epochMillis), timezoneId, dateFormat)
    }

    private fun formatDate(date: Date, timezoneId: String, dateFormat: String): String {
        val datePattern = when (dateFormat.uppercase(Locale.US)) {
            "DD/MM/YYYY" -> "dd/MM/yyyy"
            "MM/DD/YYYY" -> "MM/dd/yyyy"
            "YYYY-MM-DD" -> "yyyy-MM-dd"
            else -> "dd MMM yyyy"
        }
        val sdf = SimpleDateFormat("$datePattern, HH:mm", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone(timezoneId.ifBlank { "Africa/Dar_es_Salaam" })
        return sdf.format(date)
    }
}

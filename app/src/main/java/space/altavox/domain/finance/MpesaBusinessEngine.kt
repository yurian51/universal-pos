package space.altavox.domain.finance

import space.altavox.domain.model.BankAccount
import space.altavox.domain.model.Business
import space.altavox.domain.model.BusinessVaultGoal
import space.altavox.domain.model.PaymentRecord
import space.altavox.domain.model.Sale

data class ParsedMobileMoneySms(
    val rawText: String,
    val referenceCode: String,
    val amountMinor: Long,
    val senderInfo: String,
    val operator: TanzaniaTelecomOperator,
    val isMerchantLipaReceipt: Boolean
) {
    val isValid: Boolean get() = referenceCode.isNotBlank()
}

data class MobileMoneyMethodBreakdown(
    val methodCode: String,
    val label: String,
    val confirmedTotalMinor: Long,
    val confirmedCount: Int,
    val pendingCount: Int
)

data class MobileMoneyHubSummary(
    val totalConfirmedMinor: Long,
    val todayConfirmedMinor: Long,
    val pendingReconciliationCount: Int,
    val pendingReconciliationMinor: Long,
    val floatAccounts: List<BankAccount>,
    val totalFloatBalanceMinor: Long,
    val taxCollectedMinor: Long,
    val taxVaultSavedMinor: Long,
    val suggestedTaxTopUpMinor: Long,
    val methodBreakdowns: List<MobileMoneyMethodBreakdown>
)

data class UssdMerchantShortcut(
    val id: String,
    val networkName: String,
    val ussdCode: String,
    val descriptionEn: String,
    val descriptionSw: String
)

object MpesaBusinessEngine {

    val MOBILE_MONEY_METHODS = setOf(
        "MPESA",
        "AIRTEL_MONEY",
        "MIXX_BY_YAS",
        "HALOPESA",
        "AZAMPESA",
        "SELCOM",
        "MOBILE_MONEY"
    )

    val DEFAULT_USSD_SHORTCUTS = listOf(
        UssdMerchantShortcut(
            id = "mpesa",
            networkName = "Vodacom M-Pesa",
            ussdCode = "*150*00#",
            descriptionEn = "Lipa Namba, Float & M-Pesa menu",
            descriptionSw = "Menyu ya M-Pesa, Lipa Namba & Wakala"
        ),
        UssdMerchantShortcut(
            id = "mixx",
            networkName = "Mixx by Yas",
            ussdCode = "*150*01#",
            descriptionEn = "Lipa kwa Simu & Yas Pesa menu",
            descriptionSw = "Menyu ya Mixx by Yas & Lipa kwa Simu"
        ),
        UssdMerchantShortcut(
            id = "airtel",
            networkName = "Airtel Money",
            ussdCode = "*150*60#",
            descriptionEn = "Airtel Money & Merchant Lipa",
            descriptionSw = "Menyu ya Airtel Money & Lipa"
        ),
        UssdMerchantShortcut(
            id = "halopesa",
            networkName = "HaloPesa",
            ussdCode = "*150*88#",
            descriptionEn = "HaloPesa merchant services",
            descriptionSw = "Huduma za kibiashara za HaloPesa"
        )
    )

    private val REF_WITH_KEYWORD_REGEX = Regex(
        """(?i)(?:ref(?:erence)?|tid|txn\s*id|code|namba\s*ya\s*muamala|uthibitisho)[:\s#-]*([A-Z0-9][A-Z0-9.\-]{5,21}[A-Z0-9])"""
    )
    private val CONFIRMED_PREFIX_REGEX = Regex(
        """\b([A-Z0-9]{8,16})\s+(?:[Cc]onfirmed|[Ii]methibitishwa)\b"""
    )
    private val ALPHANUMERIC_TOKEN_REGEX = Regex("""\b([A-Z0-9][A-Z0-9.]{6,19}[A-Z0-9])\b""")
    private val AMOUNT_REGEX = Regex(
        """(?i)(?:TZS|TSH|KES|KSH|UGX|RWF|USD)\.?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""
    )
    private val SENDER_REGEX = Regex(
        """(?i)(?:from|kutoka\s*kwa)\s+([A-Za-z0-9\s+]{3,42}?)(?=\s+(?:on|tarehe|new|salio|balance|at|ref|$))"""
    )

    fun parseConfirmationSms(rawSms: String, currency: String = "TZS"): ParsedMobileMoneySms? {
        val cleaned = rawSms.trim().replace(Regex("""\s+"""), " ")
        if (cleaned.length < 10) return null

        val refFromConfirmed = CONFIRMED_PREFIX_REGEX.find(cleaned)?.groupValues?.getOrNull(1)
        val refFromKeyword = REF_WITH_KEYWORD_REGEX.find(cleaned)?.groupValues?.getOrNull(1)
        val fallbackRef = ALPHANUMERIC_TOKEN_REGEX.findAll(cleaned)
            .map { it.groupValues[1] }
            .firstOrNull { token ->
                token.any { it.isLetter() } &&
                    token.any { it.isDigit() } &&
                    !token.equals("TZS", ignoreCase = true)
            }
        val ref = (refFromConfirmed ?: refFromKeyword ?: fallbackRef).orEmpty()
            .uppercase()
            .trim('.')

        val amountStr = AMOUNT_REGEX.find(cleaned)?.groupValues?.getOrNull(1)?.replace(",", "").orEmpty()
        val amountDouble = amountStr.toDoubleOrNull() ?: 0.0
        val scale = MoneyFormatter.minorUnitScale(currency)
        val amountMinor = kotlin.math.round(amountDouble * scale).toLong().coerceAtLeast(0L)

        val operator = when {
            cleaned.contains("M-PESA", ignoreCase = true) ||
                cleaned.contains("M-Pesa", ignoreCase = true) ||
                cleaned.contains("Vodacom", ignoreCase = true) -> TanzaniaTelecomOperator.VODACOM_MPESA
            cleaned.contains("Mixx", ignoreCase = true) ||
                cleaned.contains("Tigo", ignoreCase = true) ||
                cleaned.contains("Yas", ignoreCase = true) -> TanzaniaTelecomOperator.MIXX_BY_YAS
            cleaned.contains("Airtel", ignoreCase = true) -> TanzaniaTelecomOperator.AIRTEL_MONEY
            cleaned.contains("HaloPesa", ignoreCase = true) ||
                cleaned.contains("Halotel", ignoreCase = true) -> TanzaniaTelecomOperator.HALOPESA
            else -> TanzaniaTelecomOperator.UNKNOWN
        }

        val sender = SENDER_REGEX.find(cleaned)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        val isLipa = cleaned.contains("Lipa", ignoreCase = true) ||
            cleaned.contains("Buy Goods", ignoreCase = true) ||
            cleaned.contains("Paybill", ignoreCase = true)

        if (ref.isBlank() && amountMinor <= 0L) return null
        return ParsedMobileMoneySms(
            rawText = cleaned,
            referenceCode = ref,
            amountMinor = amountMinor,
            senderInfo = sender,
            operator = operator,
            isMerchantLipaReceipt = isLipa
        )
    }

    fun matchPendingPayments(
        parsed: ParsedMobileMoneySms,
        payments: List<PaymentRecord>
    ): List<PaymentRecord> {
        val pending = payments.filter {
            it.status == "PENDING_VERIFICATION" || it.status == "RECONCILIATION_REQUIRED"
        }
        return pending.sortedByDescending { pay ->
            var score = 0
            if (parsed.referenceCode.isNotBlank() &&
                pay.providerTxId.equals(parsed.referenceCode, ignoreCase = true)
            ) {
                score += 100
            }
            if (parsed.amountMinor > 0L && pay.amountMinor == parsed.amountMinor) {
                score += 40
            }
            if (pay.method == parsed.operator.gatewayProvider?.name ||
                (parsed.operator == TanzaniaTelecomOperator.VODACOM_MPESA && pay.method == "MPESA")
            ) {
                score += 15
            }
            score
        }
    }

    fun buildLipaQrPayload(business: Business?, amountMinor: Long = 0L): String {
        val bizName = business?.lipaAccountName?.ifBlank { business.name } ?: (business?.name ?: "Merchant")
        val net = business?.lipaNetwork?.ifBlank { "MPESA" } ?: "MPESA"
        val lipa = business?.lipaNumber.orEmpty().trim()
        val paybill = business?.paybillNumber.orEmpty().trim()
        val paybillAcc = business?.paybillAccount.orEmpty().trim()
        val cur = business?.currency ?: "TZS"
        val parts = mutableListOf("LIPA_POS", "NET:$net", "NAME:$bizName")
        if (lipa.isNotBlank()) parts.add("LIPA:$lipa")
        if (paybill.isNotBlank()) parts.add("PAYBILL:$paybill")
        if (paybillAcc.isNotBlank()) parts.add("ACC:$paybillAcc")
        if (amountMinor > 0L) parts.add("AMT:${MoneyFormatter.format(amountMinor, cur)}")
        return parts.joinToString("|")
    }

    fun buildDialerUriString(ussdCode: String): String {
        val clean = ussdCode.trim().replace("#", "%23")
        return "tel:$clean"
    }

    fun summarizeHub(
        payments: List<PaymentRecord>,
        bankAccounts: List<BankAccount>,
        sales: List<Sale>,
        vaultGoals: List<BusinessVaultGoal>,
        todayStartEpochSec: Long
    ): MobileMoneyHubSummary {
        val mobilePayments = payments.filter { isMobileMoneyMethod(it.method) }
        val confirmed = mobilePayments.filter { it.status == "CONFIRMED" }
        val pending = mobilePayments.filter {
            it.status == "PENDING_VERIFICATION" || it.status == "RECONCILIATION_REQUIRED"
        }

        val floatAccounts = bankAccounts.filter { acc ->
            val joined = "${acc.bankName} ${acc.accountName} ${acc.branchName}".lowercase()
            listOf("mpesa", "m-pesa", "airtel", "tigo", "mixx", "halopesa", "azam", "lipa", "wakala", "float", "till", "mobile")
                .any { kw -> joined.contains(kw) }
        }

        val taxCollected = sales
            .filter { it.status in setOf("COMPLETED", "PARTIALLY_REFUNDED") }
            .sumOf { it.taxMinor.coerceAtLeast(0L) }
        val taxSaved = vaultGoals
            .filter { it.category == "TAX_RESERVE" }
            .sumOf { it.savedAmountMinor.coerceAtLeast(0L) }

        val methodLabels = linkedMapOf(
            "MPESA" to "Vodacom M-Pesa",
            "MIXX_BY_YAS" to "Mixx by Yas (Tigo)",
            "AIRTEL_MONEY" to "Airtel Money",
            "HALOPESA" to "HaloPesa",
            "AZAMPESA" to "AzamPesa",
            "SELCOM" to "Selcom / Lipa",
            "MOBILE_MONEY" to "Mobile Money"
        )

        val breakdowns = methodLabels.mapNotNull { (code, label) ->
            val rows = mobilePayments.filter { normalizeMethodCode(it.method) == code }
            if (rows.isEmpty()) null else {
                MobileMoneyMethodBreakdown(
                    methodCode = code,
                    label = label,
                    confirmedTotalMinor = rows.filter { it.status == "CONFIRMED" }.sumOf { it.amountMinor },
                    confirmedCount = rows.count { it.status == "CONFIRMED" },
                    pendingCount = rows.count {
                        it.status == "PENDING_VERIFICATION" || it.status == "RECONCILIATION_REQUIRED"
                    }
                )
            }
        }

        return MobileMoneyHubSummary(
            totalConfirmedMinor = confirmed.sumOf { it.amountMinor },
            todayConfirmedMinor = confirmed.filter { (it.createdAt?.seconds ?: 0L) >= todayStartEpochSec }
                .sumOf { it.amountMinor },
            pendingReconciliationCount = pending.size,
            pendingReconciliationMinor = pending.sumOf { it.amountMinor },
            floatAccounts = floatAccounts,
            totalFloatBalanceMinor = floatAccounts.sumOf { it.balanceMinor },
            taxCollectedMinor = taxCollected,
            taxVaultSavedMinor = taxSaved,
            suggestedTaxTopUpMinor = (taxCollected - taxSaved).coerceAtLeast(0L),
            methodBreakdowns = breakdowns
        )
    }

    private fun normalizeMethodCode(method: String): String {
        val up = method.trim().uppercase()
        return if (up in MOBILE_MONEY_METHODS) up else "MOBILE_MONEY"
    }

    private fun isMobileMoneyMethod(method: String): Boolean {
        val up = method.trim().uppercase()
        return up in MOBILE_MONEY_METHODS ||
            up.contains("PESA") ||
            up.contains("AIRTEL") ||
            up.contains("MIXX") ||
            up.contains("TIGO") ||
            up.contains("SELCOM") ||
            up.contains("MOBILE")
    }
}

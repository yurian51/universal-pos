package space.altavox.domain.sms

import space.altavox.data.local.SmsTemplateEntity

data class DefaultSmsTemplateSpec(
    val code: String,
    val titleEn: String,
    val titleSw: String,
    val category: SmsCategory,
    val bodyEn: String,
    val bodySw: String,
    val isSystemProtected: Boolean = false
)

object SmsTemplateEngine {
    val DEFAULT_TEMPLATES: List<DefaultSmsTemplateSpec> = listOf(
        DefaultSmsTemplateSpec(
            code = "WELCOME",
            titleEn = "Welcome Customer",
            titleSw = "Karibu Mteja",
            category = SmsCategory.WELCOME,
            bodyEn = "Welcome to {business_name}, {customer_name}! Thank you for choosing us.",
            bodySw = "Karibu {business_name}, {customer_name}! Asante kwa kutuchagua."
        ),
        DefaultSmsTemplateSpec(
            code = "DEBT_REMINDER",
            titleEn = "Debt Payment Reminder",
            titleSw = "Kumbusho la Deni",
            category = SmsCategory.DEBT_REMINDER,
            bodyEn = "Dear {customer_name}, reminder of balance {currency} {amount} at {business_name} due {due_date}. Ref: {reference}.",
            bodySw = "Ndugu {customer_name}, tunakukumbusha deni la {currency} {amount} kwa {business_name}, tarehe {due_date}. Kumb: {reference}."
        ),
        DefaultSmsTemplateSpec(
            code = "PAYMENT_CONFIRMATION",
            titleEn = "Payment Confirmation",
            titleSw = "Uthibitisho wa Malipo",
            category = SmsCategory.PAYMENT_CONFIRMATION,
            bodyEn = "Thank you {customer_name}! Received {currency} {amount} at {business_name}. Balance: {currency} {balance}. Ref: {reference}.",
            bodySw = "Asante {customer_name}! Tumepokea {currency} {amount} ({business_name}). Baki: {currency} {balance}. Kumb: {reference}."
        ),
        DefaultSmsTemplateSpec(
            code = "PARTIAL_PAYMENT",
            titleEn = "Partial Payment Receipt",
            titleSw = "Malipo ya Awamu",
            category = SmsCategory.PARTIAL_PAYMENT,
            bodyEn = "Partial payment of {currency} {amount} received by {business_name}. Remaining balance: {currency} {balance}.",
            bodySw = "Malipo ya awamu {currency} {amount} yamepokelewa na {business_name}. Deni lililobaki: {currency} {balance}."
        ),
        DefaultSmsTemplateSpec(
            code = "INVOICE_NOTIFICATION",
            titleEn = "Invoice Notification",
            titleSw = "Taarifa ya Ankara",
            category = SmsCategory.INVOICE_NOTIFICATION,
            bodyEn = "Invoice {invoice_number} for {currency} {amount} issued by {business_name}. Due {due_date}.",
            bodySw = "Ankara {invoice_number} ya {currency} {amount} imetolewa na {business_name}. Mwisho wa kulipa {due_date}."
        ),
        DefaultSmsTemplateSpec(
            code = "INVOICE_OVERDUE",
            titleEn = "Overdue Invoice Notice",
            titleSw = "Taarifa ya Ankara Iliyochelewa",
            category = SmsCategory.INVOICE_OVERDUE,
            bodyEn = "Invoice {invoice_number} ({currency} {amount}) at {business_name} is overdue since {due_date}. Please settle.",
            bodySw = "Ankara {invoice_number} ({currency} {amount}) ya {business_name} imepita tarehe {due_date}. Tafadhali lipa."
        ),
        DefaultSmsTemplateSpec(
            code = "SALES_RECEIPT",
            titleEn = "Sales Receipt Summary",
            titleSw = "Muhtasari wa Risiti",
            category = SmsCategory.SALES_RECEIPT,
            bodyEn = "Thank you for shopping at {business_name}! Receipt #{receipt_number}, Total: {currency} {amount}.",
            bodySw = "Asante kwa manunuzi {business_name}! Risiti #{receipt_number}, Jumla: {currency} {amount}."
        ),
        DefaultSmsTemplateSpec(
            code = "ACCOUNT_VERIFICATION",
            titleEn = "Account Verification",
            titleSw = "Uthibitisho wa Akaunti",
            category = SmsCategory.CUSTOM,
            bodyEn = "Hello {customer_name}, your {business_name} account is verified and ready.",
            bodySw = "Habari {customer_name}, akaunti yako ya {business_name} imethibitishwa."
        ),
        DefaultSmsTemplateSpec(
            code = "OTP",
            titleEn = "One-Time Password (Protected)",
            titleSw = "Namba ya Siri (Imelindwa)",
            category = SmsCategory.OTP,
            bodyEn = "Your {business_name} verification code is {otp_code}. Valid for 5 minutes. Do not share.",
            bodySw = "Namba yako ya uthibitisho ya {business_name} ni {otp_code}. Inadumu dakika 5. Usimpe mtu.",
            isSystemProtected = true
        ),
        DefaultSmsTemplateSpec(
            code = "LOW_STOCK_ALERT",
            titleEn = "Low Stock Alert",
            titleSw = "Tahadhari ya Bidhaa Kupungua",
            category = SmsCategory.LOW_STOCK_ALERT,
            bodyEn = "LOW STOCK at {business_name}: {product_name} has {qty} left (min {min_qty}).",
            bodySw = "BIDHAA INAISHA {business_name}: {product_name} imebaki {qty} (kiwango {min_qty})."
        ),
        DefaultSmsTemplateSpec(
            code = "SECURITY_ALERT",
            titleEn = "Security Alert",
            titleSw = "Tahadhari ya Usalama",
            category = SmsCategory.SECURITY_ALERT,
            bodyEn = "Security alert at {business_name}: {summary}. If unexpected, lock terminal immediately.",
            bodySw = "Tahadhari ya usalama {business_name}: {summary}. Kama hukutarajia, funga akaunti mara moja."
        )
    )

    private val PLACEHOLDER_REGEX = Regex("\\{([a-zA-Z0-9_]+)\\}")

    fun render(templateBody: String, variables: Map<String, String>): String {
        return PLACEHOLDER_REGEX.replace(templateBody) { match ->
            val key = match.groupValues[1]
            variables[key] ?: match.value
        }
    }

    fun extractUnresolvedPlaceholders(rendered: String): List<String> =
        PLACEHOLDER_REGEX.findAll(rendered).map { it.groupValues[1] }.distinct().toList()

    fun defaultEntitiesForBusiness(businessId: String, nowMs: Long = System.currentTimeMillis()): List<SmsTemplateEntity> =
        DEFAULT_TEMPLATES.map { spec ->
            SmsTemplateEntity(
                id = "${businessId}_${spec.code}",
                businessId = businessId,
                code = spec.code,
                titleEn = spec.titleEn,
                titleSw = spec.titleSw,
                category = spec.category.code,
                bodyEn = spec.bodyEn,
                bodySw = spec.bodySw,
                isSystemProtected = spec.isSystemProtected,
                isActive = true,
                updatedByUid = "SYSTEM",
                updatedEpochMs = nowMs
            )
        }
}

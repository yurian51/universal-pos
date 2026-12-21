package space.altavox.domain.sms

import java.time.LocalDate
import java.time.format.DateTimeFormatter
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

data class TemplateValidationResult(
    val isValid: Boolean,
    val errors: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
    val detectedVariables: List<String> = emptyList(),
    val blockedSensitiveVariables: List<String> = emptyList()
)

object SmsTemplateEngine {
    val DEFAULT_TEMPLATES: List<DefaultSmsTemplateSpec> = listOf(
        DefaultSmsTemplateSpec(
            code = "WELCOME",
            titleEn = "Welcome Customer",
            titleSw = "Karibu Mteja",
            category = SmsCategory.WELCOME,
            bodyEn = "Welcome to {business_name}, {customer_name}! Thank you for choosing us. Support: {support_contact}.",
            bodySw = "Habari {customer_name}, karibu katika {business_name}. Asante kwa kutuchagua. Kwa msaada zaidi: {support_contact}."
        ),
        DefaultSmsTemplateSpec(
            code = "DEBT_REMINDER",
            titleEn = "Debt Payment Reminder",
            titleSw = "Kumbusho la Deni",
            category = SmsCategory.DEBT_REMINDER,
            bodyEn = "Hello {customer_name}, your outstanding balance at {business_name} is {currency} {remaining_balance}. Debt age: {debt_age_days} days; overdue by {days_overdue} days. Due date: {due_date}. Ref: {reference}. Support: {support_contact}.",
            bodySw = "Habari {customer_name}, unakumbushwa kuwa salio la deni lako katika {business_name} ni {currency} {remaining_balance}. Deni limekaa siku {debt_age_days} na limechelewa kwa siku {days_overdue}. Tarehe ya mwisho ya malipo: {due_date}. Kumb: {reference}. Kwa msaada: {support_contact}."
        ),
        DefaultSmsTemplateSpec(
            code = "PAYMENT_CONFIRMATION",
            titleEn = "Payment Confirmation",
            titleSw = "Uthibitisho wa Malipo",
            category = SmsCategory.PAYMENT_CONFIRMATION,
            bodyEn = "Thank you {customer_name}! We received your payment of {currency} {paid_amount} at {business_name}. Remaining balance: {currency} {remaining_balance}. Ref: {reference}. Support: {support_contact}.",
            bodySw = "Asante {customer_name}! Tumepokea malipo ya {currency} {paid_amount} katika {business_name}. Salio lililobaki: {currency} {remaining_balance}. Kumb: {reference}. Kwa msaada: {support_contact}."
        ),
        DefaultSmsTemplateSpec(
            code = "PARTIAL_PAYMENT",
            titleEn = "Partial Payment Receipt",
            titleSw = "Malipo ya Awamu",
            category = SmsCategory.PARTIAL_PAYMENT,
            bodyEn = "Hello {customer_name}, your payment has been received. Remaining balance for reference {reference} is {currency} {remaining_balance}. Support: {support_contact}.",
            bodySw = "Habari {customer_name}, tumepokea malipo yako. Salio lililobaki kwa kumbukumbu {reference} ni {currency} {remaining_balance}. Kwa msaada: {support_contact}."
        ),
        DefaultSmsTemplateSpec(
            code = "PAYMENT_FAILED",
            titleEn = "Payment Failed Notice",
            titleSw = "Malipo Hayakukamilika",
            category = SmsCategory.PAYMENT_CONFIRMATION,
            bodyEn = "Hi {customer_name|Customer}, your payment of {currency} {amount} to {business_name} did not complete. Ref: {reference}. Please retry or contact support: {support_contact}.",
            bodySw = "Habari {customer_name|Mteja}, malipo yako ya {currency} {amount} kwenda {business_name} hayakukamilika. Kumb: {reference}. Tafadhali jaribu tena au wasiliana nasi: {support_contact}."
        ),
        DefaultSmsTemplateSpec(
            code = "REFUND_CONFIRMATION",
            titleEn = "Refund Confirmation",
            titleSw = "Uthibitisho wa Urejesho",
            category = SmsCategory.PAYMENT_CONFIRMATION,
            bodyEn = "Refund of {currency} {amount} from {business_name} has been processed. Ref: {reference}. Support: {support_contact}. Thank you for your patience.",
            bodySw = "Urejesho wa {currency} {amount} kutoka {business_name} umeshughulikiwa. Kumb: {reference}. Kwa msaada: {support_contact}. Asante kwa uvumilivu wako."
        ),
        DefaultSmsTemplateSpec(
            code = "ORDER_CONFIRMATION",
            titleEn = "Order Confirmation",
            titleSw = "Uthibitisho wa Oda",
            category = SmsCategory.SALES_RECEIPT,
            bodyEn = "Order {order_number} confirmed at {business_name}. Total: {currency} {amount}. We will notify you when ready. Support: {support_contact}.",
            bodySw = "Oda {order_number} imethibitishwa ({business_name}). Jumla: {currency} {amount}. Tutakujulisha ikikamilika. Msaada: {support_contact}."
        ),
        DefaultSmsTemplateSpec(
            code = "INVOICE_NOTIFICATION",
            titleEn = "Invoice Notification",
            titleSw = "Taarifa ya Ankara",
            category = SmsCategory.INVOICE_NOTIFICATION,
            bodyEn = "Invoice {invoice_number} for {currency} {amount} issued by {business_name}. Due {due_date}. Support: {support_contact}.",
            bodySw = "Habari {customer_name}, ankara {invoice_number} ya {currency} {amount} imetolewa na {business_name}. Tarehe ya mwisho ya malipo: {due_date}. Kwa msaada: {support_contact}."
        ),
        DefaultSmsTemplateSpec(
            code = "INVOICE_OVERDUE",
            titleEn = "Overdue Invoice Notice",
            titleSw = "Taarifa ya Ankara Iliyochelewa",
            category = SmsCategory.INVOICE_OVERDUE,
            bodyEn = "Hello {customer_name}, invoice {invoice_number} at {business_name} was due on {due_date} and is {days_overdue} days overdue. Outstanding balance: {currency} {remaining_balance}. Support: {support_contact}.",
            bodySw = "Habari {customer_name}, ankara {invoice_number} ya {currency} {remaining_balance} katika {business_name} ilipaswa kulipwa tarehe {due_date} na imechelewa kwa siku {days_overdue}. Tafadhali wasiliana nasi kwa msaada: {support_contact}."
        ),
        DefaultSmsTemplateSpec(
            code = "DEBT_SUMMARY",
            titleEn = "Combined Customer Debt Summary",
            titleSw = "Muhtasari wa Madeni ya Mteja",
            category = SmsCategory.DEBT_REMINDER,
            bodyEn = "Hello {customer_name}, you have {debt_count} outstanding debts at {business_name}. Total outstanding: {currency} {total_outstanding_balance}. Overdue debts: {overdue_debt_count}. Details: {debt_details}. Support: {support_contact}.",
            bodySw = "Habari {customer_name}, una madeni {debt_count} katika {business_name}. Jumla ya salio: {currency} {total_outstanding_balance}. Madeni yaliyochelewa: {overdue_debt_count}. Maelezo: {debt_details}. Kwa msaada: {support_contact}."
        ),
        DefaultSmsTemplateSpec(
            code = "SALES_RECEIPT",
            titleEn = "Sales Receipt Summary",
            titleSw = "Muhtasari wa Risiti",
            category = SmsCategory.SALES_RECEIPT,
            bodyEn = "Thank you for shopping at {business_name}! Receipt #{receipt_number}, Total: {currency} {amount}. Support: {support_contact}.",
            bodySw = "Asante kwa manunuzi {business_name}! Risiti #{receipt_number}, Jumla: {currency} {amount}. Msaada: {support_contact}."
        ),
        DefaultSmsTemplateSpec(
            code = "FEEDBACK_REQUEST",
            titleEn = "Customer Feedback Request",
            titleSw = "Ombi la Maoni ya Mteja",
            category = SmsCategory.CUSTOM,
            bodyEn = "Hi {customer_first_name|Customer}, thank you for visiting {business_name}! Reply with your feedback to help us serve you better. Support: {support_contact}.",
            bodySw = "Habari {customer_first_name|Mteja}, asante kwa kutembelea {business_name}! Tutumie maoni yako tuboreshe huduma. Msaada: {support_contact}."
        ),
        DefaultSmsTemplateSpec(
            code = "DAILY_SUMMARY",
            titleEn = "Daily Business Summary",
            titleSw = "Muhtasari wa Mauzo wa Siku",
            category = SmsCategory.INTERNAL_ALERT,
            bodyEn = "{business_name} Daily Summary ({transaction_date}): Sales {currency} {total_amount}, Balance Due {currency} {balance}.",
            bodySw = "Muhtasari wa {business_name} ({transaction_date}): Mauzo {currency} {total_amount}, Madeni {currency} {balance}."
        ),
        DefaultSmsTemplateSpec(
            code = "ACCOUNT_VERIFICATION",
            titleEn = "Account Verification",
            titleSw = "Uthibitisho wa Akaunti",
            category = SmsCategory.CUSTOM,
            bodyEn = "Hello {customer_name}, your {business_name} account is verified and ready. Support: {support_contact}.",
            bodySw = "Habari {customer_name}, akaunti yako ya {business_name} imethibitishwa. Kwa msaada: {support_contact}."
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
        ),
        DefaultSmsTemplateSpec(
            code = "DEBT_CLEARED",
            titleEn = "Debt Fully Paid",
            titleSw = "Deni Limelipwa Lote",
            category = SmsCategory.DEBT_REMINDER,
            bodyEn = "Hello {customer_name}, your debt of {currency} {amount} at {business_name} is fully paid. Thank you. Support: {support_contact}.",
            bodySw = "Habari {customer_name}, deni lako la {currency} {amount} katika {business_name} limelipwa lote. Asante. Msaada: {support_contact}."
        ),
        DefaultSmsTemplateSpec(
            code = "DEBT_STATEMENT",
            titleEn = "Debt Statement",
            titleSw = "Taarifa ya Madeni",
            category = SmsCategory.DEBT_REMINDER,
            bodyEn = "Hello {customer_name}, your open debts at {business_name}: {debt_details}. Total outstanding: {currency} {total_outstanding_balance}. Support: {support_contact}.",
            bodySw = "Habari {customer_name}, madeni yako yaliyo wazi katika {business_name}: {debt_details}. Jumla ya salio: {currency} {total_outstanding_balance}. Msaada: {support_contact}."
        ),
        DefaultSmsTemplateSpec(
            code = "PAYMENT_PENDING",
            titleEn = "Payment Pending",
            titleSw = "Malipo Yanasubiri",
            category = SmsCategory.PAYMENT_CONFIRMATION,
            bodyEn = "Hello {customer_name}, payment of {currency} {amount} at {business_name} is pending confirmation. Reference: {reference}. Support: {support_contact}.",
            bodySw = "Habari {customer_name}, malipo ya {currency} {amount} katika {business_name} yanasubiri uthibitisho. Kumbukumbu: {reference}. Msaada: {support_contact}."
        ),
        DefaultSmsTemplateSpec(
            code = "PAYMENT_REVERSAL",
            titleEn = "Payment Reversed",
            titleSw = "Malipo Yamerudishwa",
            category = SmsCategory.PAYMENT_CONFIRMATION,
            bodyEn = "Hello {customer_name}, payment {reference} of {currency} {amount} at {business_name} was reversed. Contact us for assistance: {support_contact}.",
            bodySw = "Habari {customer_name}, malipo {reference} ya {currency} {amount} katika {business_name} yamerudishwa. Kwa msaada wasiliana nasi: {support_contact}."
        ),
        DefaultSmsTemplateSpec(
            code = "STOCK_OUT",
            titleEn = "Product Out of Stock",
            titleSw = "Bidhaa Imeisha",
            category = SmsCategory.LOW_STOCK_ALERT,
            bodyEn = "OUT OF STOCK: {product_name} at {business_name}. Reorder is required.",
            bodySw = "BIDHAA IMEISHA: {product_name} katika {business_name}. Inahitajika kuagiza tena."
        ),
        DefaultSmsTemplateSpec(
            code = "STOCK_RECEIVED",
            titleEn = "Stock Received",
            titleSw = "Bidhaa Zimepokelewa",
            category = SmsCategory.INTERNAL_ALERT,
            bodyEn = "Stock received at {business_name}: {product_name}, quantity {qty}. Reference: {reference}.",
            bodySw = "Bidhaa zimepokelewa {business_name}: {product_name}, kiasi {qty}. Kumbukumbu: {reference}."
        ),
        DefaultSmsTemplateSpec(
            code = "PURCHASE_ORDER_SENT",
            titleEn = "Purchase Order Sent",
            titleSw = "Oda ya Manunuzi Imetumwa",
            category = SmsCategory.CUSTOM,
            bodyEn = "Hello {supplier_name}, purchase order {purchase_order_number} from {business_name} totals {currency} {amount}. Support: {support_contact}.",
            bodySw = "Habari {supplier_name}, oda ya manunuzi {purchase_order_number} kutoka {business_name} ina jumla ya {currency} {amount}. Msaada: {support_contact}."
        ),
        DefaultSmsTemplateSpec(
            code = "SUPPLIER_PAYMENT",
            titleEn = "Supplier Payment Confirmation",
            titleSw = "Uthibitisho wa Malipo kwa Muuzaji",
            category = SmsCategory.CUSTOM,
            bodyEn = "Hello {supplier_name}, {business_name} has paid {currency} {paid_amount}. Reference: {reference}. Support: {support_contact}.",
            bodySw = "Habari {supplier_name}, {business_name} imelipa {currency} {paid_amount}. Kumbukumbu: {reference}. Msaada: {support_contact}."
        ),
        DefaultSmsTemplateSpec(
            code = "LOYALTY_REWARD",
            titleEn = "Loyalty Reward",
            titleSw = "Zawadi ya Uaminifu",
            category = SmsCategory.CUSTOM,
            bodyEn = "Congratulations {customer_name}! You earned {loyalty_points} points at {business_name}. Your points balance is {loyalty_balance}. Support: {support_contact}.",
            bodySw = "Hongera {customer_name}! Umepata pointi {loyalty_points} katika {business_name}. Jumla ya pointi zako ni {loyalty_balance}. Msaada: {support_contact}."
        ),
        DefaultSmsTemplateSpec(
            code = "SUBSCRIPTION_RENEWAL",
            titleEn = "Subscription Renewal Reminder",
            titleSw = "Kumbusho la Kusasisha Usajili",
            category = SmsCategory.INTERNAL_ALERT,
            bodyEn = "{business_name} subscription {subscription_plan} renews on {renewal_date}. Review your plan before the renewal date.",
            bodySw = "Usajili wa {business_name} wa kifurushi {subscription_plan} unasasishwa tarehe {renewal_date}. Kagua kifurushi chako kabla ya tarehe hiyo."
        ),
        DefaultSmsTemplateSpec(
            code = "SUBSCRIPTION_EXPIRY",
            titleEn = "Subscription Expiry Notice",
            titleSw = "Taarifa ya Kuisha kwa Usajili",
            category = SmsCategory.INTERNAL_ALERT,
            bodyEn = "{business_name} subscription expires on {subscription_expiry}. Renew to avoid service interruption.",
            bodySw = "Usajili wa {business_name} unaisha tarehe {subscription_expiry}. Sasisha ili kuepuka kusimama kwa huduma."
        ),
        DefaultSmsTemplateSpec(
            code = "SMS_WALLET_LOW_BALANCE",
            titleEn = "Low SMS Wallet Balance",
            titleSw = "Salio la SMS Limekaribia Kuisha",
            category = SmsCategory.INTERNAL_ALERT,
            bodyEn = "Your {business_name} SMS wallet balance is {sms_balance}. Top up to continue sending messages.",
            bodySw = "Salio la SMS Wallet la {business_name} ni {sms_balance}. Ongeza salio ili kuendelea kutuma ujumbe."
        ),
        DefaultSmsTemplateSpec(
            code = "SMS_PURCHASE_CONFIRMATION",
            titleEn = "SMS Credits Purchased",
            titleSw = "Salio la SMS Limeongezwa",
            category = SmsCategory.INTERNAL_ALERT,
            bodyEn = "{business_name}: {sms_credits} SMS credits purchased for {currency} {amount}. New balance: {sms_balance}.",
            bodySw = "{business_name}: Umenunua SMS {sms_credits} kwa {currency} {amount}. Salio jipya: {sms_balance}."
        ),
        DefaultSmsTemplateSpec(
            code = "SMS_CAMPAIGN_COMPLETED",
            titleEn = "SMS Campaign Completed",
            titleSw = "Kampeni ya SMS Imekamilika",
            category = SmsCategory.INTERNAL_ALERT,
            bodyEn = "Campaign {campaign_name} completed. Sent: {sent_count}, delivered: {delivered_count}, failed: {failed_count}.",
            bodySw = "Kampeni {campaign_name} imekamilika. Zilizotumwa: {sent_count}, zilizofika: {delivered_count}, zilizoshindwa: {failed_count}."
        ),
        DefaultSmsTemplateSpec(
            code = "BACKUP_COMPLETED",
            titleEn = "Backup Completed",
            titleSw = "Hifadhi Nakala Imekamilika",
            category = SmsCategory.INTERNAL_ALERT,
            bodyEn = "{business_name} backup completed successfully on {backup_date}. Backup reference: {reference}.",
            bodySw = "Hifadhi nakala ya {business_name} imekamilika tarehe {backup_date}. Kumbukumbu: {reference}."
        ),
        DefaultSmsTemplateSpec(
            code = "BACKUP_FAILED",
            titleEn = "Backup Failed",
            titleSw = "Hifadhi Nakala Imeshindwa",
            category = SmsCategory.INTERNAL_ALERT,
            bodyEn = "Backup failed for {business_name} on {backup_date}. Error: {summary}. Check backup status.",
            bodySw = "Hifadhi nakala ya {business_name} imeshindwa tarehe {backup_date}. Hitilafu: {summary}. Kagua hali ya backup."
        ),
        DefaultSmsTemplateSpec(
            code = "STAFF_TASK_ASSIGNED",
            titleEn = "Staff Task Assigned",
            titleSw = "Kazi Mpya Uliyopewa",
            category = SmsCategory.INTERNAL_ALERT,
            bodyEn = "Hello {employee_name}, task {task_title} has been assigned to you at {business_name}. Due: {due_date}.",
            bodySw = "Habari {employee_name}, umepewa kazi {task_title} katika {business_name}. Mwisho: {due_date}."
        ),
        DefaultSmsTemplateSpec(
            code = "ATTENDANCE_REMINDER",
            titleEn = "Attendance Reminder",
            titleSw = "Kumbusho la Mahudhurio",
            category = SmsCategory.INTERNAL_ALERT,
            bodyEn = "Attendance reminder for {employee_name}: your shift at {business_name} starts at {shift_start}.",
            bodySw = "Kumbusho la mahudhurio {employee_name}: zamu yako {business_name} inaanza saa {shift_start}."
        ),
        DefaultSmsTemplateSpec(
            code = "PAYROLL_NOTIFICATION",
            titleEn = "Payroll Notification",
            titleSw = "Taarifa ya Malipo ya Mshahara",
            category = SmsCategory.INTERNAL_ALERT,
            bodyEn = "Hello {employee_name}, payroll for {payroll_period} at {business_name} has been processed. Net pay: {currency} {amount}.",
            bodySw = "Habari {employee_name}, malipo ya mshahara wa {payroll_period} katika {business_name} yamekamilika. Kiasi halisi: {currency} {amount}."
        ),
        DefaultSmsTemplateSpec(
            code = "SYSTEM_MAINTENANCE",
            titleEn = "System Maintenance Notice",
            titleSw = "Taarifa ya Matengenezo ya Mfumo",
            category = SmsCategory.INTERNAL_ALERT,
            bodyEn = "{business_name} system maintenance is scheduled for {maintenance_date} at {maintenance_time}.",
            bodySw = "Matengenezo ya mfumo wa {business_name} yamepangwa tarehe {maintenance_date} saa {maintenance_time}."
        ),
        DefaultSmsTemplateSpec(
            code = "ACCOUNT_RECOVERY",
            titleEn = "Account Recovery Notice",
            titleSw = "Taarifa ya Kurejesha Akaunti",
            category = SmsCategory.SECURITY_ALERT,
            bodyEn = "A recovery request was initiated for your {business_name} account. If this was not you, contact your administrator.",
            bodySw = "Ombi la kurejesha akaunti yako ya {business_name} limeanzishwa. Kama si wewe, wasiliana na msimamizi."
        )
    )

    val AVAILABLE_VARIABLES: List<String> = listOf(
        "customer_name",
        "customer_first_name",
        "business_name",
        "branch_name",
        "currency",
        "amount",
        "paid_amount",
        "balance",
        "due_date",
        "reference",
        "invoice_number",
        "receipt_number",
        "order_number",
        "payment_method",
        "payment_status",
        "product_name",
        "qty",
        "min_qty",
        "transaction_date",
        "cashier_name",
        "support_contact",
        "business_support_phone",
        "support_email",
        "remaining_balance",
        "debt_age_days",
        "days_overdue",
        "total_outstanding_balance",
        "supplier_name",
        "purchase_order_number",
        "loyalty_points",
        "loyalty_balance",
        "subscription_plan",
        "renewal_date",
        "subscription_expiry",
        "sms_balance",
        "sms_credits",
        "campaign_name",
        "sent_count",
        "delivered_count",
        "failed_count",
        "backup_date",
        "employee_name",
        "task_title",
        "shift_start",
        "payroll_period",
        "maintenance_date",
        "maintenance_time",
        "otp_code",
        "summary",
        "total_amount",
        "debt_count",
        "overdue_debt_count",
        "debt_details"
    )

    /** Variables strictly forbidden inside user-editable messaging templates. */
    private val SENSITIVE_VARIABLES: Set<String> = setOf(
        "api_key", "apikey", "secret_key", "secretkey", "password", "pin",
        "card_number", "cardnumber", "cvv", "cvc", "access_token", "webhook_secret",
        "private_key", "auth_token", "bearer_token", "session_token"
    )

    private val TEMPLATE_VAR_ALIASES: Map<String, List<String>> = mapOf(
        "business_name" to listOf("businessName"),
        "businessName" to listOf("business_name"),
        "branch_name" to listOf("branchName"),
        "branchName" to listOf("branch_name"),
        "customer_name" to listOf("customerName"),
        "customerName" to listOf("customer_name"),
        "customer_first_name" to listOf("customerFirstName", "customer_name", "customerName"),
        "customerFirstName" to listOf("customer_first_name", "customer_name", "customerName"),
        "customer_phone" to listOf("customerPhone", "phone"),
        "customer_email" to listOf("customerEmail", "email"),
        "business_phone" to listOf("businessPhone", "support_contact"),
        "business_address" to listOf("businessAddress"),
        "due_date" to listOf("dueDate"),
        "dueDate" to listOf("due_date"),
        "invoice_number" to listOf("invoiceRef", "invoiceNumber", "reference"),
        "invoiceRef" to listOf("invoice_number", "invoiceNumber", "reference"),
        "receipt_number" to listOf("receiptNumber", "reference"),
        "receiptNumber" to listOf("receipt_number", "reference"),
        "order_number" to listOf("orderNumber", "reference"),
        "orderNumber" to listOf("order_number", "reference"),
        "transaction_id" to listOf("transactionId", "reference"),
        "transactionId" to listOf("transaction_id", "reference"),
        "product_name" to listOf("productName"),
        "productName" to listOf("product_name"),
        "qty" to listOf("quantity", "remainingQty", "remaining_qty"),
        "quantity" to listOf("qty", "remainingQty", "remaining_qty"),
        "remainingQty" to listOf("qty", "quantity", "remaining_qty"),
        "min_qty" to listOf("threshold"),
        "threshold" to listOf("min_qty"),
        "otp_code" to listOf("code"),
        "code" to listOf("otp_code"),
        "amount" to listOf("payment_amount", "paymentAmount", "total_amount", "totalAmount"),
        "payment_amount" to listOf("amount", "paymentAmount", "total_amount"),
        "total_amount" to listOf("amount", "totalAmount", "payment_amount"),
        "paid_amount" to listOf("paidAmount"),
        "paidAmount" to listOf("paid_amount"),
        "payment_method" to listOf("paymentMethod"),
        "paymentMethod" to listOf("payment_method"),
        "payment_status" to listOf("paymentStatus"),
        "paymentStatus" to listOf("payment_status"),
        "expiry_minutes" to listOf("expiryMinutes"),
        "expiryMinutes" to listOf("expiry_minutes"),
        "cashier_name" to listOf("cashierName"),
        "transaction_date" to listOf("transactionDate", "date"),
        "transaction_time" to listOf("transactionTime", "time"),
        "support_contact" to listOf("supportContact", "business_phone", "business_support_phone"),
        "business_support_phone" to listOf("support_contact", "supportContact", "business_phone"),
        "paid_amount" to listOf("paidAmount", "amount"),
        "paidAmount" to listOf("paid_amount", "amount"),
        "remaining_balance" to listOf("remainingBalance"),
        "remainingBalance" to listOf("remaining_balance"),
        "debt_age_days" to listOf("debtAgeDays"),
        "debtAgeDays" to listOf("debt_age_days"),
        "days_overdue" to listOf("daysOverdue"),
        "daysOverdue" to listOf("days_overdue"),
        "total_outstanding_balance" to listOf("totalOutstandingBalance"),
        "totalOutstandingBalance" to listOf("total_outstanding_balance"),
        "debt_count" to listOf("debtCount"),
        "debtCount" to listOf("debt_count"),
        "overdue_debt_count" to listOf("overdueDebtCount"),
        "overdueDebtCount" to listOf("overdue_debt_count"),
        "debt_details" to listOf("debtDetails"),
        "debtDetails" to listOf("debt_details")
    )

    // Supports both {{variable}}, {{variable|fallback}}, {variable}, and {variable|fallback}
    private val PLACEHOLDER_REGEX = Regex("\\{\\{?([a-zA-Z0-9_]+)(?:\\|([^}]*))?\\}?\\}")

    fun render(templateBody: String, variables: Map<String, String>): String {
        return PLACEHOLDER_REGEX.replace(templateBody) { match ->
            val key = match.groupValues[1]
            val fallback = match.groupValues[2].takeIf { match.value.contains('|') }?.trim()
            if (key.lowercase() in SENSITIVE_VARIABLES) {
                return@replace "[REDACTED]"
            }
            val direct = variables[key]?.takeIf { it.isNotBlank() }
            val resolved = direct ?: TEMPLATE_VAR_ALIASES[key]?.firstNotNullOfOrNull { alias ->
                variables[alias]?.takeIf { it.isNotBlank() }
            }
            val finalValue = when {
                resolved == null -> fallback ?: match.value
                key == "customer_first_name" || key == "customerFirstName" -> {
                    resolved.trim().substringBefore(" ")
                }
                else -> resolved
            }
            finalValue
        }
    }

    fun validateTemplate(templateBody: String, isSystemProtected: Boolean = false): TemplateValidationResult {
        val body = templateBody.trim()
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (body.isEmpty()) {
            errors.add("Template body cannot be empty.")
        }

        val openCount = body.count { it == '{' }
        val closeCount = body.count { it == '}' }
        if (openCount != closeCount) {
            errors.add("Unbalanced variable braces detected ({ vs }).")
        }

        val detected = PLACEHOLDER_REGEX.findAll(body).map { it.groupValues[1] }.distinct().toList()
        val blocked = detected.filter { it.lowercase() in SENSITIVE_VARIABLES }
        if (blocked.isNotEmpty()) {
            errors.add("Sensitive variable(s) not allowed in templates: ${blocked.joinToString(", ")}")
        }
        if (!isSystemProtected && detected.any { it == "otp_code" || it == "code" }) {
            warnings.add("OTP variables should only be used in protected OTP templates.")
        }

        val preview = samplePreview(body)
        val parts = SmsPartsCalculator.calculate(preview)
        if (!parts.isValid) {
            warnings.add("Sample rendered preview exceeds 5-part SMS limit (${parts.partsCount} parts).")
        } else if (parts.encoding == SmsEncodingType.UNICODE) {
            warnings.add("Contains Unicode characters (70 chars/part instead of 160 GSM-7 chars/part).")
        }

        return TemplateValidationResult(
            isValid = errors.isEmpty(),
            errors = errors,
            warnings = warnings,
            detectedVariables = detected,
            blockedSensitiveVariables = blocked
        )
    }

    /**
     * Formats a valid due date as a complete localized date. Invalid or missing
     * values return an empty string so a caller can block the send; no date is invented.
     */
    fun isValidDateInput(rawDate: String?): Boolean = parseDate(rawDate) != null

    private fun parseDate(rawDate: String?): LocalDate? {
        val value = rawDate?.trim().orEmpty()
        if (value.isEmpty()) return null
        return runCatching { LocalDate.parse(value.take(10)) }.getOrNull()
            ?: runCatching { LocalDate.parse(value, DateTimeFormatter.ofPattern("d/M/uuuu")) }.getOrNull()
            ?: runCatching { LocalDate.parse(value, DateTimeFormatter.ofPattern("d-M-uuuu")) }.getOrNull()
    }

    fun formatFullDate(rawDate: String?, language: SmsMessageLanguage): String {
        val date = parseDate(rawDate) ?: return ""
        val monthsSw = listOf(
            "Januari", "Februari", "Machi", "Aprili", "Mei", "Juni",
            "Julai", "Agosti", "Septemba", "Oktoba", "Novemba", "Desemba"
        )
        val monthsEn = listOf(
            "January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December"
        )
        val month = if (language == SmsMessageLanguage.SWAHILI) monthsSw[date.monthValue - 1]
        else monthsEn[date.monthValue - 1]
        return "${date.dayOfMonth} $month ${date.year}"
    }

    fun samplePreview(
        templateBody: String,
        businessName: String = "Universal POS",
        currency: String = "TZS",
        isSwahili: Boolean = true
    ): String = render(
        templateBody,
        mapOf(
            "business_name" to businessName.ifBlank { "Universal POS" },
            "branch_name" to if (isSwahili) "Tawi Kuu" else "Main Branch",
            "customer_name" to if (isSwahili) "Asha Juma" else "Asha Mwita",
            "customer_first_name" to "Asha",
            "currency" to currency.ifBlank { "TZS" },
            "amount" to "50,000",
            "total_amount" to "50,000",
            "balance" to "25,000",
            "paid_amount" to "25,000",
            "discount" to "0",
            "due_date" to formatFullDate("2026-12-25", if (isSwahili) SmsMessageLanguage.SWAHILI else SmsMessageLanguage.ENGLISH),
            "remaining_balance" to "25,000",
            "debt_age_days" to "45",
            "days_overdue" to "15",
            "total_outstanding_balance" to "75,000",
            "debt_count" to "3",
            "overdue_debt_count" to "2",
            "debt_details" to if (isSwahili) "INV-001: TZS 25,000; mwisho 25 Desemba 2026" else "INV-001: TZS 25,000; due 25 December 2026",
            "reference" to "INV-1024",
            "invoice_number" to "INV-1024",
            "receipt_number" to "RCP-408",
            "order_number" to "ORD-305",
            "transaction_id" to "TX-90012",
            "payment_method" to "M-Pesa",
            "payment_status" to if (isSwahili) "YAMEKAMILIKA" else "CONFIRMED",
            "product_name" to if (isSwahili) "Karatasi A4" else "A4 Paper Ream",
            "qty" to "3",
            "min_qty" to "10",
            "otp_code" to "123456",
            "cashier_name" to "Baraka",
            "transaction_date" to "19/12/2026",
            "transaction_time" to "10:45",
            "support_contact" to "+255712000000",
            "business_support_phone" to "+255712000000",
            "support_email" to "msaada@example.com",
            "supplier_name" to if (isSwahili) "Muuzaji Mfano" else "Sample Supplier",
            "purchase_order_number" to "PO-1024",
            "loyalty_points" to "50",
            "loyalty_balance" to "250",
            "subscription_plan" to "Professional",
            "renewal_date" to if (isSwahili) "25 Desemba 2026" else "25 December 2026",
            "subscription_expiry" to if (isSwahili) "31 Desemba 2026" else "31 December 2026",
            "sms_balance" to "120",
            "sms_credits" to "500",
            "campaign_name" to if (isSwahili) "Kampeni ya Desemba" else "December campaign",
            "sent_count" to "500",
            "delivered_count" to "480",
            "failed_count" to "20",
            "backup_date" to if (isSwahili) "21 Desemba 2026" else "21 December 2026",
            "employee_name" to if (isSwahili) "Asha" else "Asha",
            "task_title" to if (isSwahili) "Kukagua bidhaa" else "Stock inspection",
            "shift_start" to "02:00",
            "payroll_period" to if (isSwahili) "Desemba 2026" else "December 2026",
            "maintenance_date" to if (isSwahili) "25 Desemba 2026" else "25 December 2026",
            "maintenance_time" to "22:00",
            "summary" to if (isSwahili) "Kuingia kwenye kifaa kipya" else "New device sign-in"
        )
    )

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

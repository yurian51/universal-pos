import { SmsCategory, SmsTemplateRecord } from './sms.types';

export interface DefaultSmsTemplateSeed {
  code: string;
  titleEn: string;
  titleSw: string;
  category: SmsCategory;
  bodyEn: string;
  bodySw: string;
  isSystemProtected: boolean;
}

/**
 * Canonical EN/SW default templates aligned with Android SmsTemplateEngine snake_case placeholders.
 */
export const DEFAULT_SMS_TEMPLATES: readonly DefaultSmsTemplateSeed[] = [
  {
    code: 'WELCOME',
    titleEn: 'Customer Welcome',
    titleSw: 'Karibu Mteja',
    category: 'TRANSACTIONAL',
    bodyEn: 'Welcome to {business_name}, {customer_name}! Thank you for registering with us. Support: {business_support_phone}.',
    bodySw: 'Karibu {business_name}, {customer_name}! Asante kwa kujiunga nasi. Kwa msaada: {business_support_phone}.',
    isSystemProtected: false,
  },
  {
    code: 'DEBT_REMINDER',
    titleEn: 'Customer Debt Reminder',
    titleSw: 'Ukumbusho wa Deni',
    category: 'DEBT_REMINDER',
    bodyEn: 'Hello {customer_name}, your outstanding balance at {business_name} is {currency} {remaining_balance}. Debt age: {debt_age_days} days; overdue by {days_overdue} days. Due date: {due_date}. Ref: {invoice_number}. Support: {business_support_phone}.',
    bodySw: 'Habari {customer_name}, unakumbushwa kuwa salio la deni lako katika {business_name} ni {currency} {remaining_balance}. Deni limekaa siku {debt_age_days} na limechelewa kwa siku {days_overdue}. Tarehe ya mwisho ya malipo: {due_date}. Kumb: {invoice_number}. Kwa msaada: {business_support_phone}.',
    isSystemProtected: false,
  },
  {
    code: 'PAYMENT_CONFIRMATION',
    titleEn: 'Payment Confirmation',
    titleSw: 'Uthibitisho wa Malipo',
    category: 'PAYMENT_CONFIRMATION',
    bodyEn: 'Thank you {customer_name}! Payment of {currency} {amount} received by {business_name} ({payment_method}). Receipt: {receipt_number}. Support: {business_support_phone}.',
    bodySw: 'Asante {customer_name}! Malipo ya {currency} {amount} yamepokelewa na {business_name} ({payment_method}). Risiti: {receipt_number}. Kwa msaada: {business_support_phone}.',
    isSystemProtected: false,
  },
  {
    code: 'PARTIAL_PAYMENT',
    titleEn: 'Partial Payment Confirmation',
    titleSw: 'Malipo ya Awamu',
    category: 'PAYMENT_CONFIRMATION',
    bodyEn: 'Hello {customer_name}, your payment has been received. Remaining balance for reference {invoice_number} is {currency} {remaining_balance}. Support: {business_support_phone}.',
    bodySw: 'Habari {customer_name}, tumepokea malipo yako. Salio lililobaki kwa kumbukumbu {invoice_number} ni {currency} {remaining_balance}. Kwa msaada: {business_support_phone}.',
    isSystemProtected: false,
  },
  {
    code: 'INVOICE_NOTIFICATION',
    titleEn: 'Invoice Notification',
    titleSw: 'Taarifa ya Ankara',
    category: 'INVOICE_NOTIFICATION',
    bodyEn: 'Invoice {invoice_number} of {currency} {amount} issued by {business_name}. Due date: {due_date}. Support: {business_support_phone}. Thank you.',
    bodySw: 'Ankara {invoice_number} ya {currency} {amount} imetolewa na {business_name}. Mwisho wa malipo: {due_date}. Kwa msaada: {business_support_phone}. Asante.',
    isSystemProtected: false,
  },
  {
    code: 'INVOICE_OVERDUE',
    titleEn: 'Overdue Invoice Alert',
    titleSw: 'Ankara Iliyochelewa',
    category: 'DEBT_REMINDER',
    bodyEn: 'Hello {customer_name}, invoice {invoice_number} at {business_name} was due on {due_date} and is {days_overdue} days overdue. Outstanding balance: {currency} {remaining_balance}. Support: {business_support_phone}.',
    bodySw: 'Habari {customer_name}, ankara {invoice_number} ya {currency} {remaining_balance} katika {business_name} ilipaswa kulipwa tarehe {due_date} na imechelewa kwa siku {days_overdue}. Tafadhali wasiliana nasi kwa msaada: {business_support_phone}.',
    isSystemProtected: false,
  },
  {
    code: 'DEBT_SUMMARY',
    titleEn: 'Combined Customer Debt Summary',
    titleSw: 'Muhtasari wa Madeni ya Mteja',
    category: 'DEBT_REMINDER',
    bodyEn: 'Hello {customer_name}, you have {debt_count} outstanding debts at {business_name}. Total outstanding: {currency} {total_outstanding_balance}. Overdue debts: {overdue_debt_count}. Details: {debt_details}. Support: {business_support_phone}.',
    bodySw: 'Habari {customer_name}, una madeni {debt_count} katika {business_name}. Jumla ya salio: {currency} {total_outstanding_balance}. Madeni yaliyochelewa: {overdue_debt_count}. Maelezo: {debt_details}. Kwa msaada: {business_support_phone}.',
    isSystemProtected: false,
  },
  {
    code: 'SALES_RECEIPT',
    titleEn: 'Sales Receipt SMS',
    titleSw: 'Risiti ya Mauzo',
    category: 'SALES_RECEIPT',
    bodyEn: '{business_name} Receipt {receipt_number}: Total {currency} {amount}, Paid {currency} {paid_amount}. Support: {business_support_phone}. Thank you for shopping with us!',
    bodySw: 'Risiti ya {business_name} {receipt_number}: Jumla {currency} {amount}, Imelipwa {currency} {paid_amount}. Kwa msaada: {business_support_phone}. Asante kwa kununua nasi!',
    isSystemProtected: false,
  },
  {
    code: 'ACCOUNT_VERIFICATION',
    titleEn: 'Account Verification',
    titleSw: 'Uthibitisho wa Akaunti',
    category: 'TRANSACTIONAL',
    bodyEn: 'Your {business_name} account verification request ({reference}) has been processed. Support: {business_support_phone}.',
    bodySw: 'Ombi lako la uthibitisho wa akaunti ya {business_name} ({reference}) limeshughulikiwa. Kwa msaada: {business_support_phone}.',
    isSystemProtected: false,
  },
  {
    code: 'OTP',
    titleEn: 'One-Time Password (Protected)',
    titleSw: 'Namba ya Siri ya Muda (OTP)',
    category: 'OTP',
    bodyEn: 'Your {brand} verification code is {otp_code}. Expires in {expiry_minutes} min. Do not share.',
    bodySw: 'Namba yako ya uthibitisho wa {brand} ni {otp_code}. Inaisha baada ya dakika {expiry_minutes}. Usimpe mtu.',
    isSystemProtected: true,
  },
  {
    code: 'LOW_STOCK_ALERT',
    titleEn: 'Low Stock Internal Alert',
    titleSw: 'Tahadhari ya Bidhaa Chache',
    category: 'LOW_STOCK_ALERT',
    bodyEn: '{business_name} Alert: {product_name} stock is low ({qty} left, threshold {min_qty}).',
    bodySw: 'Tahadhari {business_name}: {product_name} imebaki chache ({qty}, kiwango {min_qty}).',
    isSystemProtected: false,
  },
  {
    code: 'SECURITY_ALERT',
    titleEn: 'Security & Audit Alert',
    titleSw: 'Tahadhari ya Usalama',
    category: 'SECURITY_ALERT',
    bodyEn: '{business_name} Security Notice: {summary}. Review audit log if unexpected.',
    bodySw: 'Tahadhari ya Usalama {business_name}: {summary}. Kagua kumbukumbu za ukaguzi.',
    isSystemProtected: false,
  },
  {
    code: 'PAYMENT_FAILED',
    titleEn: 'Payment Failed Notice',
    titleSw: 'Malipo Hayakukamilika',
    category: 'PAYMENT_CONFIRMATION',
    bodyEn: 'Hi {customer_name|Customer}, your payment of {currency} {amount} to {business_name} did not complete. Ref: {reference}. Please retry.',
    bodySw: 'Habari {customer_name|Mteja}, malipo yako ya {currency} {amount} kwenda {business_name} hayakukamilika. Kumb: {reference}. Tafadhali jaribu tena.',
    isSystemProtected: false,
  },
  {
    code: 'REFUND_CONFIRMATION',
    titleEn: 'Refund Confirmation',
    titleSw: 'Uthibitisho wa Urejesho',
    category: 'PAYMENT_CONFIRMATION',
    bodyEn: 'Refund of {currency} {amount} from {business_name} has been processed. Ref: {reference}. Thank you for your patience.',
    bodySw: 'Urejesho wa {currency} {amount} kutoka {business_name} umeshughulikiwa. Kumb: {reference}. Asante kwa uvumilivu wako.',
    isSystemProtected: false,
  },
  {
    code: 'ORDER_CONFIRMATION',
    titleEn: 'Order Confirmation',
    titleSw: 'Uthibitisho wa Oda',
    category: 'SALES_RECEIPT',
    bodyEn: 'Order {order_number} confirmed at {business_name}. Total: {currency} {amount}. We will notify you when ready.',
    bodySw: 'Oda {order_number} imethibitishwa ({business_name}). Jumla: {currency} {amount}. Tutakujulisha ikikamilika.',
    isSystemProtected: false,
  },
  {
    code: 'FEEDBACK_REQUEST',
    titleEn: 'Customer Feedback Request',
    titleSw: 'Ombi la Maoni ya Mteja',
    category: 'TRANSACTIONAL',
    bodyEn: 'Hi {customer_first_name|Customer}, thank you for visiting {business_name}! Reply with your feedback to help us serve you better.',
    bodySw: 'Habari {customer_first_name|Mteja}, asante kwa kutembelea {business_name}! Tutumie maoni yako tuboreshe huduma.',
    isSystemProtected: false,
  },
  {
    code: 'DAILY_SUMMARY',
    titleEn: 'Daily Business Summary',
    titleSw: 'Muhtasari wa Mauzo wa Siku',
    category: 'TRANSACTIONAL',
    bodyEn: '{business_name} Daily Summary ({transaction_date}): Sales {currency} {total_amount}, Balance Due {currency} {balance}.',
    bodySw: 'Muhtasari wa {business_name} ({transaction_date}): Mauzo {currency} {total_amount}, Madeni {currency} {balance}.',
    isSystemProtected: false,
  },
];

export function buildDefaultTemplatesForBusiness(businessId: string, updatedByUid: string, nowMs = Date.now()): SmsTemplateRecord[] {
  return DEFAULT_SMS_TEMPLATES.map((seed) => ({
    id: `${businessId}_tpl_${seed.code.toLowerCase()}`,
    businessId,
    code: seed.code,
    titleEn: seed.titleEn,
    titleSw: seed.titleSw,
    category: seed.category,
    bodyEn: seed.bodyEn,
    bodySw: seed.bodySw,
    isSystemProtected: seed.isSystemProtected,
    isActive: true,
    updatedByUid,
    updatedAtMs: nowMs,
  }));
}

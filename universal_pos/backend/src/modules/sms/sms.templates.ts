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

export const DEFAULT_SMS_TEMPLATES: readonly DefaultSmsTemplateSeed[] = [
  {
    code: 'WELCOME',
    titleEn: 'Customer Welcome',
    titleSw: 'Karibu Mteja',
    category: 'TRANSACTIONAL',
    bodyEn: 'Welcome to {businessName}, {customerName}! Thank you for registering with us.',
    bodySw: 'Karibu {businessName}, {customerName}! Asante kwa kujiunga nasi.',
    isSystemProtected: false,
  },
  {
    code: 'DEBT_REMINDER',
    titleEn: 'Customer Debt Reminder',
    titleSw: 'Ukumbusho wa Deni',
    category: 'DEBT_REMINDER',
    bodyEn: 'Hello {customerName}, reminder from {businessName}: balance {amount} for {invoiceRef} is due {dueDate}. Thank you.',
    bodySw: 'Habari {customerName}, ukumbusho kutoka {businessName}: salio {amount} kwa {invoiceRef} linatakiwa {dueDate}. Asante.',
    isSystemProtected: false,
  },
  {
    code: 'PAYMENT_RECEIVED',
    titleEn: 'Payment Received',
    titleSw: 'Malipo Yamepokelewa',
    category: 'PAYMENT_CONFIRMATION',
    bodyEn: 'Thank you {customerName}! Payment of {amount} received by {businessName} ({paymentMethod}). Receipt: {receiptNumber}.',
    bodySw: 'Asante {customerName}! Malipo ya {amount} yamepokelewa na {businessName} ({paymentMethod}). Risiti: {receiptNumber}.',
    isSystemProtected: false,
  },
  {
    code: 'PARTIAL_PAYMENT',
    titleEn: 'Partial Payment Confirmation',
    titleSw: 'Malipo ya Sehemu',
    category: 'PAYMENT_CONFIRMATION',
    bodyEn: 'Hi {customerName}, we received {amount} for {invoiceRef} at {businessName}. Remaining balance: {balance}.',
    bodySw: 'Habari {customerName}, tumepokea {amount} kwa {invoiceRef} ({businessName}). Salio lililobaki: {balance}.',
    isSystemProtected: false,
  },
  {
    code: 'INVOICE_GENERATED',
    titleEn: 'Invoice Notification',
    titleSw: 'Taarifa ya Ankara',
    category: 'INVOICE_NOTIFICATION',
    bodyEn: 'Invoice {invoiceRef} of {amount} issued by {businessName}. Due date: {dueDate}. Thank you.',
    bodySw: 'Ankara {invoiceRef} ya {amount} imetolewa na {businessName}. Mwisho wa malipo: {dueDate}. Asante.',
    isSystemProtected: false,
  },
  {
    code: 'INVOICE_OVERDUE',
    titleEn: 'Overdue Invoice Alert',
    titleSw: 'Ankara Iliyochelewa',
    category: 'DEBT_REMINDER',
    bodyEn: 'Notice from {businessName}: Invoice {invoiceRef} ({amount}) is overdue since {dueDate}. Please settle promptly.',
    bodySw: 'Taarifa kutoka {businessName}: Ankara {invoiceRef} ({amount}) imepita muda tangu {dueDate}. Tafadhali lipa mapema.',
    isSystemProtected: false,
  },
  {
    code: 'SALES_RECEIPT',
    titleEn: 'Sales Receipt SMS',
    titleSw: 'Risiti ya Mauzo',
    category: 'SALES_RECEIPT',
    bodyEn: '{businessName} Receipt {receiptNumber}: Total {amount}, Paid {paidAmount}. Thank you for shopping with us!',
    bodySw: 'Risiti ya {businessName} {receiptNumber}: Jumla {amount}, Imelipwa {paidAmount}. Asante kwa kununua nasi!',
    isSystemProtected: false,
  },
  {
    code: 'ACCOUNT_VERIFICATION',
    titleEn: 'Account Verification',
    titleSw: 'Uthibitisho wa Akaunti',
    category: 'TRANSACTIONAL',
    bodyEn: 'Your {businessName} account verification request ({reference}) has been processed.',
    bodySw: 'Ombi lako la uthibitisho wa akaunti ya {businessName} ({reference}) limeshughulikiwa.',
    isSystemProtected: false,
  },
  {
    code: 'OTP',
    titleEn: 'One-Time Password (Protected)',
    titleSw: 'Namba ya Siri ya Muda (OTP)',
    category: 'OTP',
    bodyEn: 'Your {brand} verification code is {code}. Expires in {expiryMinutes} min. Do not share.',
    bodySw: 'Namba yako ya uthibitisho wa {brand} ni {code}. Inaisha baada ya dakika {expiryMinutes}. Usimpe mtu.',
    isSystemProtected: true,
  },
  {
    code: 'LOW_STOCK_ALERT',
    titleEn: 'Low Stock Internal Alert',
    titleSw: 'Tahadhari ya Bidhaa Chache',
    category: 'LOW_STOCK_ALERT',
    bodyEn: '{businessName} Alert: {productName} stock is low ({remainingQty} left, threshold {threshold}).',
    bodySw: 'Tahadhari {businessName}: {productName} imebaki chache ({remainingQty}, kiwango {threshold}).',
    isSystemProtected: false,
  },
  {
    code: 'SECURITY_ALERT',
    titleEn: 'Security & Audit Alert',
    titleSw: 'Tahadhari ya Usalama',
    category: 'SECURITY_ALERT',
    bodyEn: '{businessName} Security Notice: {summary}. Review audit log if unexpected.',
    bodySw: 'Tahadhari ya Usalama {businessName}: {summary}. Kagua kumbukumbu za ukaguzi.',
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

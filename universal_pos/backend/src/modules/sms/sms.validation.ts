import { SmsPartsMetrics, UpesiMessageType } from './sms.types';

const GSM7_BASIC_CHARS = new Set(
  Array.from(
    "@£$¥èéùìòÇ\nØø\rÅåΔ_ΦΓΛΩΠΨΣΘΞ\u001bÆæßÉ !\"#¤%&'()*+,-./0123456789:;<=>?¡ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÑÜ§¿abcdefghijklmnopqrstuvwxyzäöñüà",
  ),
);

const GSM7_EXTENDED_CHARS = new Set(Array.from('^{}\\[~]|€'));

export function normalizeTanzaniaPhone(raw: string): string | null {
  const input = (raw || '').trim();
  if (!input) return null;
  if (/[^0-9+\s\-()]/.test(input)) return null;
  const plusCount = (input.match(/\+/g) || []).length;
  if (plusCount > 1 || (plusCount === 1 && !input.startsWith('+'))) return null;

  const compact = input.replace(/[\s\-()]/g, '');
  let normalized: string;
  if (compact.startsWith('+255')) {
    normalized = compact.slice(1);
  } else if (compact.startsWith('0')) {
    normalized = `255${compact.slice(1)}`;
  } else if (compact.startsWith('255')) {
    normalized = compact;
  } else {
    return null;
  }

  if (!/^255[1-9]\d{8}$/.test(normalized)) {
    return null;
  }
  return normalized;
}

export function calculateSmsParts(message: string): SmsPartsMetrics {
  const chars = Array.from(message || '');
  let isGsm = true;
  let gsmSeptets = 0;

  for (const ch of chars) {
    if (GSM7_BASIC_CHARS.has(ch)) {
      gsmSeptets += 1;
    } else if (GSM7_EXTENDED_CHARS.has(ch)) {
      gsmSeptets += 2;
    } else {
      isGsm = false;
      break;
    }
  }

  if (chars.length === 0) {
    return {
      encoding: 'GSM',
      charCount: 0,
      effectiveLength: 0,
      parts: 0,
      maxAllowedParts: 5,
      maxCharsForCurrentEncoding: 765,
      withinLimit: false,
    };
  }

  if (isGsm) {
    const parts = gsmSeptets <= 160 ? 1 : Math.ceil(gsmSeptets / 153);
    return {
      encoding: 'GSM',
      charCount: chars.length,
      effectiveLength: gsmSeptets,
      parts,
      maxAllowedParts: 5,
      maxCharsForCurrentEncoding: 765,
      withinLimit: parts <= 5 && gsmSeptets <= 765,
    };
  }

  const utf16Units = message.length;
  const parts = utf16Units <= 70 ? 1 : Math.ceil(utf16Units / 67);
  return {
    encoding: 'UNICODE',
    charCount: chars.length,
    effectiveLength: utf16Units,
    parts,
    maxAllowedParts: 5,
    maxCharsForCurrentEncoding: 335,
    withinLimit: parts <= 5 && utf16Units <= 335,
  };
}

export function validateSenderId(senderId: string): string | null {
  const trimmed = (senderId || '').trim();
  if (!trimmed) return null;
  if (!/^[A-Za-z0-9 ]{1,11}$/.test(trimmed)) return null;
  return trimmed;
}

export function validateDateYyyyMmDd(dateStr: string): boolean {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(dateStr)) return false;
  const [y, m, d] = dateStr.split('-').map((n) => Number.parseInt(n, 10));
  const dt = new Date(Date.UTC(y, m - 1, d));
  return dt.getUTCFullYear() === y && dt.getUTCMonth() === m - 1 && dt.getUTCDate() === d;
}

export function validateMessageType(raw: unknown): UpesiMessageType {
  return raw === 'promotional' ? 'promotional' : 'transactional';
}

export function validateReference(raw: unknown): string {
  const clean = typeof raw === 'string' ? raw.trim() : '';
  if (!clean) return '';
  if (clean.length > 128 || !/^[A-Za-z0-9_\-:.]+$/.test(clean)) {
    throw new Error('reference must be 1..128 characters matching [A-Za-z0-9_\\-:.]');
  }
  return clean;
}

const SENSITIVE_TEMPLATE_VARS = new Set([
  'api_key', 'apikey', 'secret_key', 'secretkey', 'password', 'pin',
  'card_number', 'cardnumber', 'cvv', 'cvc', 'access_token', 'webhook_secret',
  'private_key', 'auth_token', 'bearer_token', 'session_token',
]);

const TEMPLATE_VAR_ALIASES: Record<string, readonly string[]> = {
  business_name: ['businessName'],
  businessName: ['business_name'],
  branch_name: ['branchName'],
  branchName: ['branch_name'],
  customer_name: ['customerName'],
  customerName: ['customer_name'],
  customer_first_name: ['customerFirstName', 'customer_name', 'customerName'],
  customerFirstName: ['customer_first_name', 'customer_name', 'customerName'],
  customer_phone: ['customerPhone', 'phone'],
  customer_email: ['customerEmail', 'email'],
  business_phone: ['businessPhone', 'support_contact'],
  business_address: ['businessAddress'],
  due_date: ['dueDate'],
  dueDate: ['due_date'],
  invoice_number: ['invoiceRef', 'invoiceNumber', 'reference'],
  invoiceRef: ['invoice_number', 'invoiceNumber', 'reference'],
  receipt_number: ['receiptNumber', 'reference'],
  receiptNumber: ['receipt_number', 'reference'],
  order_number: ['orderNumber', 'reference'],
  orderNumber: ['order_number', 'reference'],
  transaction_id: ['transactionId', 'reference'],
  transactionId: ['transaction_id', 'reference'],
  product_name: ['productName'],
  productName: ['product_name'],
  qty: ['quantity', 'remainingQty', 'remaining_qty'],
  quantity: ['qty', 'remainingQty', 'remaining_qty'],
  remainingQty: ['qty', 'quantity', 'remaining_qty'],
  min_qty: ['threshold'],
  threshold: ['min_qty'],
  otp_code: ['code'],
  code: ['otp_code'],
  amount: ['payment_amount', 'paymentAmount', 'total_amount', 'totalAmount'],
  payment_amount: ['amount', 'paymentAmount', 'total_amount'],
  total_amount: ['amount', 'totalAmount', 'payment_amount'],
  paid_amount: ['paidAmount'],
  paidAmount: ['paid_amount'],
  payment_method: ['paymentMethod'],
  paymentMethod: ['payment_method'],
  payment_status: ['paymentStatus'],
  paymentStatus: ['payment_status'],
  expiry_minutes: ['expiryMinutes'],
  expiryMinutes: ['expiry_minutes'],
  cashier_name: ['cashierName'],
  transaction_date: ['transactionDate', 'date'],
  transaction_time: ['transactionTime', 'time'],
  support_contact: ['supportContact', 'business_phone', 'business_support_phone'],
  business_support_phone: ['support_contact', 'supportContact', 'business_phone'],
  paid_amount: ['paidAmount', 'amount'],
  paidAmount: ['paid_amount', 'amount'],
  remaining_balance: ['remainingBalance'],
  remainingBalance: ['remaining_balance'],
  debt_age_days: ['debtAgeDays'],
  debtAgeDays: ['debt_age_days'],
  days_overdue: ['daysOverdue'],
  daysOverdue: ['days_overdue'],
  total_outstanding_balance: ['totalOutstandingBalance'],
  totalOutstandingBalance: ['total_outstanding_balance'],
  debt_count: ['debtCount'],
  debtCount: ['debt_count'],
  overdue_debt_count: ['overdueDebtCount'],
  overdueDebtCount: ['overdue_debt_count'],
  debt_details: ['debtDetails'],
  debtDetails: ['debt_details'],
};

export function renderSmsTemplate(template: string, vars: Record<string, string | number | undefined | null>): string {
  return template.replace(/\{\{?([A-Za-z0-9_]+)(?:\|([^}]*))?\}?\}/g, (match, key: string, rawFallback?: string) => {
    if (SENSITIVE_TEMPLATE_VARS.has(key.toLowerCase())) return '[REDACTED]';
    const hasFallback = match.includes('|');
    const fallback = hasFallback ? (rawFallback ?? '').trim() : undefined;

    let resolved: string | undefined;
    const direct = vars[key];
    if (direct !== undefined && direct !== null && String(direct).trim() !== '') {
      resolved = String(direct);
    } else {
      const aliases = TEMPLATE_VAR_ALIASES[key];
      if (aliases) {
        for (const alias of aliases) {
          const alt = vars[alias];
          if (alt !== undefined && alt !== null && String(alt).trim() !== '') {
            resolved = String(alt);
            break;
          }
        }
      }
    }

    if (resolved === undefined) {
      return fallback !== undefined ? fallback : match;
    }
    if (key === 'customer_first_name' || key === 'customerFirstName') {
      return resolved.trim().split(/\s+/)[0] || resolved;
    }
    return resolved;
  });
}

export function containsTanzaniaSupportContact(message: string): boolean {
  const digits = message.replace(/\\D/g, '');
  return /(?:255|0)[17]\\d{8}/.test(digits);
}

export function extractUnresolvedSmsTemplateVariables(renderedMessage: string): string[] {
  return Array.from(
    new Set(
      Array.from(
        renderedMessage.matchAll(/\{\{?([A-Za-z0-9_]+)(?:\|[^}]*)?\}?\}/g),
      ).map((match) => match[1]),
    ),
  );
}

export function validateTemplateVariables(template: string): {
  isValid: boolean;
  variables: string[];
  blockedSensitiveVariables: string[];
  errors: string[];
} {
  const errors: string[] = [];
  const openCount = (template.match(/\{/g) || []).length;
  const closeCount = (template.match(/\}/g) || []).length;
  if (openCount !== closeCount) {
    errors.push('Unbalanced variable braces detected');
  }
  const variables = Array.from(
    new Set(Array.from(template.matchAll(/\{\{?([A-Za-z0-9_]+)(?:\|[^}]*)?\}?\}/g)).map((m) => m[1])),
  );
  const blocked = variables.filter((v) => SENSITIVE_TEMPLATE_VARS.has(v.toLowerCase()));
  if (blocked.length > 0) {
    errors.push(`Sensitive variable(s) not allowed in templates: ${blocked.join(', ')}`);
  }
  return {
    isValid: errors.length === 0,
    variables,
    blockedSensitiveVariables: blocked,
    errors,
  };
}

export function isInsideQuietHoursEat(hourEat: number, quietStartHour: number, quietEndHour: number): boolean {
  const h = ((hourEat % 24) + 24) % 24;
  const start = ((quietStartHour % 24) + 24) % 24;
  const end = ((quietEndHour % 24) + 24) % 24;
  if (start === end) return false;
  return start < end ? h >= start && h < end : h >= start || h < end;
}

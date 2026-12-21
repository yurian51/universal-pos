export type DetectedMessageLanguage = 'ENGLISH' | 'SWAHILI' | 'MIXED' | 'UNKNOWN';

export interface SensitiveFinding {
  code: 'SECRET_TOKEN_LEAK' | 'PASSWORD_OR_CVV_LEAK' | 'CARD_PAN_LEAK';
  message: string;
  blocking: boolean;
}

export interface MessageIntelligenceReport {
  detectedLanguage: DetectedMessageLanguage;
  suggestedCategory: string;
  sensitiveFindings: SensitiveFinding[];
  hasBlockingRisk: boolean;
}

const SWAHILI_MARKERS = new Set([
  'habari', 'ndugu', 'asante', 'karibu', 'malipo', 'deni', 'salio', 'risiti',
  'ankara', 'tafadhali', 'mauzo', 'mteja', 'biashara', 'bidhaa', 'kumbukumbu',
  'tarehe', 'kiasi', 'imepokelewa', 'yamepokelewa', 'umelipa', 'tuma', 'ujumbe',
  'kwa', 'na', 'ya', 'wa', 'la', 'za', 'yako', 'wako', 'lako', 'sasa', 'leo',
  'muda', 'namba', 'siri', 'usalama', 'tahadhari', 'imekamilika', 'urejesho', 'oda',
]);

const ENGLISH_MARKERS = new Set([
  'hello', 'dear', 'thank', 'welcome', 'payment', 'balance', 'debt', 'receipt',
  'invoice', 'please', 'sale', 'customer', 'business', 'product', 'reference',
  'date', 'amount', 'received', 'confirmed', 'reminder', 'overdue', 'order',
  'refund', 'stock', 'low', 'security', 'alert', 'code', 'verification', 'your',
  'the', 'for', 'from', 'with', 'today', 'due', 'total', 'failed', 'retry',
]);

const SECRET_KEY_RE =
  /\b(sk_live_[A-Za-z0-9]{8,}|sk_test_[A-Za-z0-9]{8,}|pk_live_[A-Za-z0-9]{8,}|usms_live_[A-Za-z0-9]{8,}|eyJ[A-Za-z0-9_-]{12,}\.[A-Za-z0-9_-]{12,})\b/;
const BEARER_RE = /\bbearer\s+[A-Za-z0-9_\-.]{16,}/i;
const PASSWORD_HINT_RE = /\b(password|passcode|nywila|cvv|cvc)\s*[:=]\s*\S+/i;
const CARD_CANDIDATE_RE = /\b(?:\d[ -]*?){13,19}\b/g;

function passesLuhnCheck(digits: string): boolean {
  let sum = 0;
  let shouldDouble = false;
  for (let i = digits.length - 1; i >= 0; i -= 1) {
    let digit = Number(digits[i]);
    if (shouldDouble) {
      digit *= 2;
      if (digit > 9) digit -= 9;
    }
    sum += digit;
    shouldDouble = !shouldDouble;
  }
  return sum % 10 === 0;
}

export function detectMessageLanguage(message: string): DetectedMessageLanguage {
  const words = (message || '').toLowerCase().split(/[^a-z]+/).filter((w) => w.length >= 2);
  if (words.length === 0) return 'UNKNOWN';
  let swHits = 0;
  let enHits = 0;
  for (const w of words) {
    if (SWAHILI_MARKERS.has(w)) swHits += 1;
    if (ENGLISH_MARKERS.has(w)) enHits += 1;
  }
  if (swHits === 0 && enHits === 0) return 'UNKNOWN';
  if (swHits > 0 && enHits > 0) {
    const total = swHits + enHits;
    if (swHits / total >= 0.7) return 'SWAHILI';
    if (enHits / total >= 0.7) return 'ENGLISH';
    return 'MIXED';
  }
  return swHits > 0 ? 'SWAHILI' : 'ENGLISH';
}

export function suggestSmsCategory(message: string): string {
  const lower = (message || '').toLowerCase();
  if (lower.includes('overdue') || lower.includes('imepita tarehe') || lower.includes('imepita muda')) return 'INVOICE_OVERDUE';
  if (lower.includes('debt') || lower.includes('deni') || lower.includes('reminder') || lower.includes('kumbusho')) return 'DEBT_REMINDER';
  if (lower.includes('partial') || lower.includes('awamu')) return 'PARTIAL_PAYMENT';
  if (lower.includes('received') || lower.includes('imepokelewa') || lower.includes('payment') || lower.includes('malipo')) return 'PAYMENT_CONFIRMATION';
  if (lower.includes('invoice') || lower.includes('ankara')) return 'INVOICE_NOTIFICATION';
  if (lower.includes('receipt') || lower.includes('risiti')) return 'SALES_RECEIPT';
  if (lower.includes('low stock') || lower.includes('bidhaa inaisha') || lower.includes('chache')) return 'LOW_STOCK_ALERT';
  if (lower.includes('security') || lower.includes('usalama')) return 'SECURITY_ALERT';
  if (lower.includes('welcome') || lower.includes('karibu')) return 'WELCOME';
  return 'CUSTOM';
}

export function scanSensitiveMessageContent(message: string): SensitiveFinding[] {
  if (!message || !message.trim()) return [];
  const findings: SensitiveFinding[] = [];
  if (SECRET_KEY_RE.test(message) || BEARER_RE.test(message)) {
    findings.push({
      code: 'SECRET_TOKEN_LEAK',
      message: 'API key or token detected — blocked for security',
      blocking: true,
    });
  }
  if (PASSWORD_HINT_RE.test(message)) {
    findings.push({
      code: 'PASSWORD_OR_CVV_LEAK',
      message: 'Password or CVV pattern detected — do not send via SMS',
      blocking: true,
    });
  }
  const matches = message.match(CARD_CANDIDATE_RE) || [];
  const hasCard = matches.some((m) => {
    const digits = m.replace(/\D/g, '');
    return digits.length >= 13 && digits.length <= 19 && passesLuhnCheck(digits);
  });
  if (hasCard) {
    findings.push({
      code: 'CARD_PAN_LEAK',
      message: 'Possible bank card number detected — blocked for PCI safety',
      blocking: true,
    });
  }
  return findings;
}

export function analyzeMessageIntelligence(message: string): MessageIntelligenceReport {
  const sensitiveFindings = scanSensitiveMessageContent(message);
  return {
    detectedLanguage: detectMessageLanguage(message),
    suggestedCategory: suggestSmsCategory(message),
    sensitiveFindings,
    hasBlockingRisk: sensitiveFindings.some((f) => f.blocking),
  };
}

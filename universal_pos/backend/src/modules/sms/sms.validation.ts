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

export function renderSmsTemplate(template: string, vars: Record<string, string | number | undefined | null>): string {
  return template.replace(/\{([A-Za-z0-9_]+)\}/g, (match, key: string) => {
    const val = vars[key];
    return val !== undefined && val !== null ? String(val) : match;
  });
}

export function isInsideQuietHoursEat(hourEat: number, quietStartHour: number, quietEndHour: number): boolean {
  const h = ((hourEat % 24) + 24) % 24;
  const start = ((quietStartHour % 24) + 24) % 24;
  const end = ((quietEndHour % 24) + 24) % 24;
  if (start === end) return false;
  return start < end ? h >= start && h < end : h >= start || h < end;
}

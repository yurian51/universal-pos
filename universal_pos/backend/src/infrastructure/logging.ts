const SENSITIVE_KEY_PATTERN = /(api[_-]?key|secret|token|authorization|password|pin|otp|ciphertext|^code$)/i;

export function redactStringValue(input: string): string {
  return input
    .replace(/Bearer\s+[A-Za-z0-9._\-]+/gi, 'Bearer [REDACTED]')
    .replace(/usms_(?:live|test)_[A-Za-z0-9_\-]+/gi, 'usms_[REDACTED]')
    .replace(/sk_(?:live|test)_[A-Za-z0-9_\-]+/gi, 'sk_[REDACTED]')
    .replace(/pk_(?:live|test)_[A-Za-z0-9_\-]+/gi, 'pk_[REDACTED]')
    .replace(/whsec_[A-Za-z0-9_\-]+/gi, 'whsec_[REDACTED]');
}

export function sanitizeForLog(value: unknown, depth = 0): unknown {
  if (depth > 6) return '[MAX_DEPTH]';
  if (value === null || value === undefined) return value;
  if (typeof value === 'string') return redactStringValue(value);
  if (typeof value === 'number' || typeof value === 'boolean') return value;
  if (Array.isArray(value)) {
    return value.slice(0, 50).map((item) => sanitizeForLog(item, depth + 1));
  }
  if (typeof value === 'object') {
    const out: Record<string, unknown> = {};
    for (const [k, v] of Object.entries(value as Record<string, unknown>)) {
      if (SENSITIVE_KEY_PATTERN.test(k)) {
        out[k] = '[REDACTED]';
      } else {
        out[k] = sanitizeForLog(v, depth + 1);
      }
    }
    return out;
  }
  return String(value);
}

export interface StructuredLogger {
  info(message: string, meta?: Record<string, unknown>): void;
  warn(message: string, meta?: Record<string, unknown>): void;
  error(message: string, meta?: Record<string, unknown>): void;
}

function writeLog(severity: 'INFO' | 'WARNING' | 'ERROR', message: string, meta?: Record<string, unknown>): void {
  const payload = {
    severity,
    timestamp: new Date().toISOString(),
    message: redactStringValue(message),
    ...(meta ? (sanitizeForLog(meta) as Record<string, unknown>) : {}),
  };
  const line = JSON.stringify(payload);
  if (severity === 'ERROR') {
    console.error(line);
  } else {
    console.log(line);
  }
}

export const logger: StructuredLogger = {
  info: (message, meta) => writeLog('INFO', message, meta),
  warn: (message, meta) => writeLog('WARNING', message, meta),
  error: (message, meta) => writeLog('ERROR', message, meta),
};

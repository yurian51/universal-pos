import crypto from 'node:crypto';

export interface WebhookVerificationInput {
  rawBody: Buffer;
  signatureHeader: string | undefined;
  timestampHeader: string | undefined;
  webhookSecret: string;
  toleranceSeconds: number;
  nowEpochSeconds?: number;
}

export interface WebhookVerificationResult {
  valid: boolean;
  reason?: string;
  payloadHash: string;
}

function normalizeSignatureHex(headerValue: string): string {
  const trimmed = headerValue.trim();
  const prefixes = ['sha256=', 'hmac-sha256=', 'v1='];
  for (const prefix of prefixes) {
    if (trimmed.toLowerCase().startsWith(prefix)) {
      return trimmed.slice(prefix.length).trim();
    }
  }
  return trimmed;
}

export function verifyFimiPayWebhookSignature(
  input: WebhookVerificationInput,
): WebhookVerificationResult {
  const payloadHash = crypto.createHash('sha256').update(input.rawBody).digest('hex');

  if (!input.webhookSecret.trim()) {
    return { valid: false, reason: 'Webhook secret not configured.', payloadHash };
  }
  if (!input.signatureHeader || !input.signatureHeader.trim()) {
    return { valid: false, reason: 'Missing webhook signature header.', payloadHash };
  }

  // Optional replay-window enforcement when timestamp header is present.
  if (input.timestampHeader && input.timestampHeader.trim()) {
    const parsedTs = Number.parseInt(input.timestampHeader.trim(), 10);
    if (!Number.isFinite(parsedTs)) {
      return { valid: false, reason: 'Invalid webhook timestamp header.', payloadHash };
    }
    const tsSeconds = parsedTs > 1_000_000_000_000 ? Math.floor(parsedTs / 1000) : parsedTs;
    const nowSeconds = input.nowEpochSeconds ?? Math.floor(Date.now() / 1000);
    if (Math.abs(nowSeconds - tsSeconds) > input.toleranceSeconds) {
      return { valid: false, reason: 'Webhook timestamp outside replay tolerance window.', payloadHash };
    }
  }

  const receivedHex = normalizeSignatureHex(input.signatureHeader);
  if (!/^[a-fA-F0-9]{64}$/.test(receivedHex)) {
    return { valid: false, reason: 'Malformed webhook HMAC-SHA256 signature.', payloadHash };
  }

  const expectedHex = crypto
    .createHmac('sha256', input.webhookSecret.trim())
    .update(input.rawBody)
    .digest('hex');

  const receivedBuf = Buffer.from(receivedHex, 'hex');
  const expectedBuf = Buffer.from(expectedHex, 'hex');

  if (receivedBuf.length !== expectedBuf.length || !crypto.timingSafeEqual(receivedBuf, expectedBuf)) {
    return { valid: false, reason: 'Webhook signature mismatch.', payloadHash };
  }

  return { valid: true, payloadHash };
}

export function validateWebhookEconomicMatch(params: {
  expectedAmountMinor: number;
  expectedCurrency: string;
  webhookAmountMinor?: number | null;
  webhookCurrency?: string | null;
}): { ok: boolean; reason?: string } {
  if (
    params.webhookAmountMinor !== undefined &&
    params.webhookAmountMinor !== null &&
    params.webhookAmountMinor !== params.expectedAmountMinor
  ) {
    return {
      ok: false,
      reason: `Amount mismatch: expected ${params.expectedAmountMinor}, got ${params.webhookAmountMinor}.`,
    };
  }
  if (
    params.webhookCurrency &&
    params.webhookCurrency.trim().toUpperCase() !== params.expectedCurrency.trim().toUpperCase()
  ) {
    return {
      ok: false,
      reason: `Currency mismatch: expected ${params.expectedCurrency}, got ${params.webhookCurrency}.`,
    };
  }
  return { ok: true };
}

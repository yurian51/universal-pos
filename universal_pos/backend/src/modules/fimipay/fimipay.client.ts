import type {
  FimiPayAuthHeaderStyle,
  FimiPayEndpointPaths,
  FimiPayEnvironment,
} from '../../config/environment';
import { logger } from '../../infrastructure/logging';
import type { FimiPayChannel } from './fimipay.types';

export interface FimiPayClientOptions {
  baseUrl: string;
  authHeaderStyle: FimiPayAuthHeaderStyle;
  timeoutMs: number;
  paths: FimiPayEndpointPaths;
}

export interface FimiPayCreatePaymentRequest {
  secretKey: string;
  environment: FimiPayEnvironment;
  internalReference: string;
  idempotencyKey: string;
  amountMinor: number;
  currency: string;
  channel: FimiPayChannel;
  customerPhone?: string | null;
  customerName?: string | null;
  description: string;
  correlationId: string;
  /** Strictly rejected in production / live keys. */
  testOutcome?: 'pending' | 'success' | 'failed';
}

export interface FimiPayProviderResult {
  ok: boolean;
  httpStatus: number;
  providerReference: string | null;
  rawStatus: string | null;
  checkoutUrl: string | null;
  feeMinor: number | null;
  errorCode: string | null;
  errorMessage: string | null;
  retryable: boolean;
}

function assertKeyMatchesEnvironment(secretKey: string, environment: FimiPayEnvironment): void {
  const clean = secretKey.trim();
  if (!clean) {
    throw new Error('FimiPay secret key is not configured.');
  }
  if (environment === 'production' && !clean.startsWith('sk_live_')) {
    throw new Error('Production environment requires a live secret key (sk_live_...).');
  }
  if (environment === 'sandbox' && !clean.startsWith('sk_test_')) {
    throw new Error('Sandbox environment requires a test secret key (sk_test_...).');
  }
}

export class FimiPayClient {
  constructor(private readonly options: FimiPayClientOptions) {}

  private buildHeaders(secretKey: string, correlationId: string, idempotencyKey?: string): Record<string, string> {
    const headers: Record<string, string> = {
      'Content-Type': 'application/json',
      Accept: 'application/json',
      'X-Correlation-Id': correlationId,
    };
    if (this.options.authHeaderStyle === 'x-api-key') {
      headers['X-API-Key'] = secretKey.trim();
    } else {
      headers['Authorization'] = `Bearer ${secretKey.trim()}`;
    }
    if (idempotencyKey) {
      headers['Idempotency-Key'] = idempotencyKey;
    }
    return headers;
  }

  private resolvePath(template: string, reference?: string): string {
    if (!reference) return template;
    return template.replace('{reference}', encodeURIComponent(reference));
  }

  private async requestJson(
    method: 'GET' | 'POST',
    path: string,
    secretKey: string,
    correlationId: string,
    body?: Record<string, unknown>,
    idempotencyKey?: string,
  ): Promise<FimiPayProviderResult> {
    const url = `${this.options.baseUrl.replace(/\/+$/, '')}${path}`;
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), this.options.timeoutMs);

    try {
      const response = await fetch(url, {
        method,
        headers: this.buildHeaders(secretKey, correlationId, idempotencyKey),
        ...(body ? { body: JSON.stringify(body) } : {}),
        signal: controller.signal,
      });
      const text = await response.text();
      let parsed: Record<string, unknown> = {};
      if (text) {
        try {
          parsed = JSON.parse(text) as Record<string, unknown>;
        } catch {
          parsed = {};
        }
      }
      const dataObj =
        typeof parsed.data === 'object' && parsed.data !== null
          ? (parsed.data as Record<string, unknown>)
          : parsed;

      const providerRef = String(
        dataObj.reference ?? dataObj.order_id ?? dataObj.transaction_id ?? dataObj.id ?? '',
      ).trim() || null;
      const rawStatus = String(dataObj.status ?? dataObj.state ?? '').trim() || null;
      const checkoutUrl = String(dataObj.checkout_url ?? dataObj.payment_url ?? dataObj.url ?? '').trim() || null;
      const feeRaw = Number(dataObj.fee ?? dataObj.fee_minor ?? dataObj.processing_fee);
      const feeMinor = Number.isFinite(feeRaw) && feeRaw >= 0 ? Math.round(feeRaw) : null;

      if (!response.ok) {
        const errCode = String(parsed.code ?? parsed.error_code ?? `http_${response.status}`).slice(0, 64);
        const errMsg = String(parsed.message ?? parsed.error ?? `Provider returned HTTP ${response.status}`).slice(0, 240);
        return {
          ok: false,
          httpStatus: response.status,
          providerReference: providerRef,
          rawStatus,
          checkoutUrl: null,
          feeMinor: null,
          errorCode: errCode,
          errorMessage: errMsg,
          retryable: response.status === 429 || response.status >= 500,
        };
      }

      return {
        ok: true,
        httpStatus: response.status,
        providerReference: providerRef,
        rawStatus,
        checkoutUrl,
        feeMinor,
        errorCode: null,
        errorMessage: null,
        retryable: false,
      };
    } catch (err) {
      const msg = err instanceof Error ? err.message : String(err);
      logger.warn('FimiPay upstream request failed', { correlationId, method, path, error: msg });
      return {
        ok: false,
        httpStatus: 0,
        providerReference: null,
        rawStatus: null,
        checkoutUrl: null,
        feeMinor: null,
        errorCode: 'network_error',
        errorMessage: msg.slice(0, 200),
        retryable: true,
      };
    } finally {
      clearTimeout(timer);
    }
  }

  async createPayment(req: FimiPayCreatePaymentRequest): Promise<FimiPayProviderResult> {
    assertKeyMatchesEnvironment(req.secretKey, req.environment);
    if (req.testOutcome && (req.environment === 'production' || req.secretKey.trim().startsWith('sk_live_'))) {
      throw new Error('test_outcome is strictly prohibited in production.');
    }
    const targetPath =
      req.channel === 'HOSTED_CHECKOUT'
        ? this.options.paths.hostedCheckout
        : req.channel === 'PAYMENT_LINK'
          ? this.options.paths.paymentLink
          : this.options.paths.createPayment;

    const payload: Record<string, unknown> = {
      reference: req.internalReference,
      amount: req.amountMinor,
      currency: req.currency.toUpperCase(),
      channel: req.channel,
      description: req.description,
      ...(req.customerPhone ? { phone: req.customerPhone } : {}),
      ...(req.customerName ? { customer_name: req.customerName } : {}),
      ...(req.environment === 'sandbox' && req.testOutcome ? { test_outcome: req.testOutcome } : {}),
    };

    return this.requestJson('POST', targetPath, req.secretKey, req.correlationId, payload, req.idempotencyKey);
  }

  async checkPaymentStatus(params: {
    secretKey: string;
    environment: FimiPayEnvironment;
    reference: string;
    correlationId: string;
  }): Promise<FimiPayProviderResult> {
    assertKeyMatchesEnvironment(params.secretKey, params.environment);
    const path = this.resolvePath(this.options.paths.paymentStatus, params.reference);
    return this.requestJson('GET', path, params.secretKey, params.correlationId);
  }

  async requestRefund(params: {
    secretKey: string;
    environment: FimiPayEnvironment;
    reference: string;
    amountMinor: number;
    reason: string;
    idempotencyKey: string;
    correlationId: string;
  }): Promise<FimiPayProviderResult> {
    assertKeyMatchesEnvironment(params.secretKey, params.environment);
    const path = this.resolvePath(this.options.paths.refund, params.reference);
    return this.requestJson(
      'POST',
      path,
      params.secretKey,
      params.correlationId,
      { amount: params.amountMinor, reason: params.reason },
      params.idempotencyKey,
    );
  }

  async testConnection(params: {
    secretKey: string;
    environment: FimiPayEnvironment;
    correlationId: string;
  }): Promise<FimiPayProviderResult> {
    assertKeyMatchesEnvironment(params.secretKey, params.environment);
    // Uses settlements read path as a non-destructive connectivity probe.
    return this.requestJson('GET', this.options.paths.settlements, params.secretKey, params.correlationId);
  }
}

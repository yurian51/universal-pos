import { logger } from '../../../../infrastructure/logging';
import { UpesiApiError } from './upesi.errors';
import {
  UpesiBalanceResponse,
  UpesiBulkRequest,
  UpesiBulkResponse,
  UpesiMeResponse,
  UpesiOtpSendRequest,
  UpesiOtpSendResponse,
  UpesiOtpVerifyRequest,
  UpesiOtpVerifyResponse,
  UpesiSendRequest,
  UpesiSendResponse,
  UpesiSenderIdItem,
  UpesiStatusItem,
} from './upesi.types';

export type FetchLike = (input: string, init?: RequestInit) => Promise<Response>;

export interface UpesiClientOptions {
  baseUrl: string;
  timeoutMs?: number;
  fetchImpl?: FetchLike;
  maxRequestsPerSecond?: number;
}

class SlidingWindowRateLimiter {
  private timestamps: number[] = [];

  constructor(private readonly maxPerSecond: number) {}

  async waitTurn(): Promise<void> {
    if (this.maxPerSecond <= 0) return;
    while (true) {
      const now = Date.now();
      this.timestamps = this.timestamps.filter((t) => now - t < 1000);
      if (this.timestamps.length < this.maxPerSecond) {
        this.timestamps.push(now);
        return;
      }
      const oldest = this.timestamps[0];
      const waitMs = Math.max(25, 1000 - (now - oldest) + 10);
      await new Promise((resolve) => setTimeout(resolve, waitMs));
    }
  }
}

export class UpesiSmsClient {
  private readonly baseUrl: string;
  private readonly timeoutMs: number;
  private readonly fetchImpl: FetchLike;
  private readonly limiter: SlidingWindowRateLimiter;

  constructor(options: UpesiClientOptions) {
    this.baseUrl = options.baseUrl.replace(/\/+$/, '');
    this.timeoutMs = options.timeoutMs ?? 15000;
    this.fetchImpl = options.fetchImpl ?? ((input, init) => fetch(input, init));
    this.limiter = new SlidingWindowRateLimiter(options.maxRequestsPerSecond ?? 9);
  }

  private async request<T>(params: {
    method: 'GET' | 'POST' | 'PATCH' | 'DELETE';
    path: string;
    apiKey: string;
    accountId?: string;
    idempotencyKey?: string;
    body?: unknown;
  }): Promise<{ statusCode: number; requestId: string; payload: T }> {
    if (!params.apiKey || !params.apiKey.trim()) {
      throw new UpesiApiError({
        httpStatus: 401,
        providerCode: 'missing_token',
        message: 'UPESI SMS API key is not configured.',
      });
    }

    await this.limiter.waitTurn();

    const headers: Record<string, string> = {
      Authorization: `Bearer ${params.apiKey.trim()}`,
      Accept: 'application/json',
    };
    if (params.body !== undefined) {
      headers['Content-Type'] = 'application/json';
    }
    if (params.accountId?.trim()) {
      headers['X-Account-Id'] = params.accountId.trim();
    }
    if (params.idempotencyKey?.trim()) {
      headers['Idempotency-Key'] = params.idempotencyKey.trim();
    }

    const url = `${this.baseUrl}${params.path}`;
    let response: Response;
    try {
      response = await this.fetchImpl(url, {
        method: params.method,
        headers,
        body: params.body !== undefined ? JSON.stringify(params.body) : undefined,
        signal: AbortSignal.timeout(this.timeoutMs),
      });
    } catch (err) {
      const msg = err instanceof Error ? err.message : String(err);
      const isTimeout = err instanceof Error && (err.name === 'TimeoutError' || err.name === 'AbortError');
      throw new UpesiApiError({
        httpStatus: 0,
        providerCode: isTimeout ? 'timeout_error' : 'network_error',
        message: isTimeout ? 'UPESI SMS request timed out' : `UPESI SMS network failure: ${msg}`,
      });
    }

    const requestId = response.headers.get('X-Request-Id') || response.headers.get('x-request-id') || '';
    const rawText = await response.text();
    let parsed: Record<string, unknown> = {};
    if (rawText) {
      try {
        parsed = JSON.parse(rawText) as Record<string, unknown>;
      } catch {
        parsed = { raw: rawText.slice(0, 500) };
      }
    }

    if (!response.ok || parsed.success === false) {
      const errorObj = (typeof parsed.error === 'object' && parsed.error !== null
        ? parsed.error
        : parsed) as Record<string, unknown>;
      const providerCode = String(errorObj.code || errorObj.error_code || (response.status >= 500 ? 'server_error' : 'unknown_error'));
      const message = String(errorObj.message || parsed.message || `UPESI SMS HTTP ${response.status}`);
      logger.warn('UPESI SMS API returned error', {
        path: params.path,
        httpStatus: response.status,
        providerCode,
        requestId,
      });
      throw new UpesiApiError({
        httpStatus: response.status,
        providerCode,
        message,
        requestId,
        details: errorObj,
      });
    }

    return {
      statusCode: response.status,
      requestId,
      payload: parsed as T,
    };
  }

  async getMe(apiKey: string, accountId?: string): Promise<UpesiMeResponse> {
    const res = await this.request<{ success: boolean; data?: Record<string, unknown> }>({
      method: 'GET',
      path: '/v1/me',
      apiKey,
      accountId,
    });
    const d = (res.payload.data || res.payload) as Record<string, unknown>;
    const rawSenders = Array.isArray(d.sender_ids) ? d.sender_ids : [];
    const senderIds = rawSenders
      .map((s) => (typeof s === 'string' ? s : typeof s === 'object' && s !== null ? String((s as Record<string, unknown>).sender_id || '') : ''))
      .filter(Boolean);
    return {
      success: true,
      requestId: res.requestId,
      data: {
        id: d.account_id ? String(d.account_id) : d.id ? String(d.id) : undefined,
        name: d.account ? String(d.account) : d.name ? String(d.name) : undefined,
        email: d.email ? String(d.email) : undefined,
        credits: Number(d.credits ?? 0),
        sender_ids: senderIds,
        is_reseller: Boolean(d.is_reseller),
        status: d.status ? String(d.status) : undefined,
      },
    };
  }

  async getBalance(apiKey: string, accountId?: string): Promise<UpesiBalanceResponse> {
    try {
      const res = await this.request<{ success: boolean; data?: Record<string, unknown> }>({
        method: 'GET',
        path: '/v1/account/balance',
        apiKey,
        accountId,
      });
      const d = (res.payload.data || res.payload) as Record<string, unknown>;
      return {
        success: true,
        requestId: res.requestId,
        data: {
          credits: Number(d.credits ?? d.balance ?? 0),
          currency: d.currency ? String(d.currency) : undefined,
        },
      };
    } catch (err) {
      if (err instanceof UpesiApiError && err.httpStatus === 404) {
        const me = await this.getMe(apiKey, accountId);
        return {
          success: true,
          requestId: me.requestId,
          data: {
            credits: Number(me.data.credits ?? 0),
            currency: undefined,
          },
        };
      }
      throw err;
    }
  }

  async getSenderIds(apiKey: string, accountId?: string): Promise<{ requestId: string; senderIds: UpesiSenderIdItem[] }> {
    const res = await this.request<{ success: boolean; data?: unknown }>({
      method: 'GET',
      path: '/v1/sender-ids',
      apiKey,
      accountId,
    });
    const rawList = Array.isArray(res.payload.data)
      ? res.payload.data
      : Array.isArray((res.payload.data as Record<string, unknown> | undefined)?.sender_ids)
        ? ((res.payload.data as Record<string, unknown>).sender_ids as unknown[])
        : [];
    const senderIds: UpesiSenderIdItem[] = rawList
      .map((item) => {
        if (typeof item === 'string') {
          return { sender_id: item, status: 'approved' };
        }
        const obj = item as Record<string, unknown>;
        return {
          id: obj.id ? String(obj.id) : undefined,
          sender_id: String(obj.sender_id || obj.name || ''),
          status: String(obj.status || 'pending'),
          sample_message: obj.sample_message ? String(obj.sample_message) : undefined,
          rejection_reason: obj.rejection_reason ? String(obj.rejection_reason) : undefined,
        };
      })
      .filter((s) => s.sender_id.length > 0);
    return { requestId: res.requestId, senderIds };
  }

  async sendSms(apiKey: string, reqBody: UpesiSendRequest, accountId?: string): Promise<UpesiSendResponse> {
    const res = await this.request<{ success: boolean; duplicate?: boolean; data?: Record<string, unknown> }>({
      method: 'POST',
      path: '/v1/sms/send',
      apiKey,
      accountId,
      idempotencyKey: reqBody.reference,
      body: reqBody,
    });
    const d = (res.payload.data || res.payload) as Record<string, unknown>;
    const skipped = (d.skipped || {}) as Record<string, unknown>;
    const rawMessages = Array.isArray(d.messages) ? d.messages : [];
    return {
      success: true,
      requestId: res.requestId,
      statusCode: res.statusCode,
      duplicate: Boolean(res.payload.duplicate || d.duplicate || res.statusCode === 200),
      data: {
        batch_id: String(d.batch_id || ''),
        status: String(d.status || 'queued'),
        recipients: Number(d.recipients ?? rawMessages.length),
        credits_deducted: Number(d.credits_deducted ?? 0),
        balance: Number(d.balance ?? 0),
        skipped: {
          invalid: Array.isArray(skipped.invalid) ? skipped.invalid.map(String) : [],
          duplicates: Array.isArray(skipped.duplicates) ? skipped.duplicates.map(String) : [],
          opted_out: Array.isArray(skipped.opted_out) ? skipped.opted_out.map(String) : [],
        },
        messages: rawMessages.map((m) => {
          const item = m as Record<string, unknown>;
          return {
            message_id: String(item.message_id || item.id || ''),
            to: String(item.to || ''),
            status: String(item.status || 'queued'),
            parts: Number(item.parts ?? 1),
            credits: Number(item.credits ?? 1),
          };
        }),
      },
    };
  }

  async sendBulk(apiKey: string, reqBody: UpesiBulkRequest, accountId?: string): Promise<UpesiBulkResponse> {
    const res = await this.request<{ success: boolean; duplicate?: boolean; data?: Record<string, unknown> }>({
      method: 'POST',
      path: '/v1/sms/bulk',
      apiKey,
      accountId,
      idempotencyKey: reqBody.reference,
      body: reqBody,
    });
    const d = (res.payload.data || res.payload) as Record<string, unknown>;
    return {
      success: true,
      requestId: res.requestId,
      statusCode: res.statusCode,
      duplicate: Boolean(res.payload.duplicate || d.duplicate || res.statusCode === 200),
      data: {
        batch_id: d.batch_id ? String(d.batch_id) : undefined,
        status: d.status ? String(d.status) : undefined,
        recipients: d.recipients !== undefined ? Number(d.recipients) : undefined,
        credits_deducted: d.credits_deducted !== undefined ? Number(d.credits_deducted) : undefined,
        balance: d.balance !== undefined ? Number(d.balance) : undefined,
        results: Array.isArray(d.results) ? (d.results as UpesiBulkResponse['data']['results']) : undefined,
      },
    };
  }

  async getMessageStatus(apiKey: string, messageId: string, accountId?: string): Promise<{ requestId: string; status: UpesiStatusItem }> {
    const res = await this.request<{ success: boolean; data?: UpesiStatusItem }>({
      method: 'GET',
      path: `/v1/sms/${encodeURIComponent(messageId)}`,
      apiKey,
      accountId,
    });
    const d = (res.payload.data || res.payload) as UpesiStatusItem;
    return { requestId: res.requestId, status: d };
  }

  async getStatusQuery(
    apiKey: string,
    query: { ids?: string[]; reference?: string },
    accountId?: string,
  ): Promise<{ requestId: string; items: UpesiStatusItem[] }> {
    const search = new URLSearchParams();
    if (query.ids && query.ids.length > 0) {
      search.set('ids', query.ids.slice(0, 100).join(','));
    } else if (query.reference) {
      search.set('reference', query.reference);
    }
    const res = await this.request<{ success: boolean; data?: unknown }>({
      method: 'GET',
      path: `/v1/sms/status?${search.toString()}`,
      apiKey,
      accountId,
    });
    const raw = Array.isArray(res.payload.data)
      ? res.payload.data
      : Array.isArray((res.payload.data as Record<string, unknown> | undefined)?.messages)
        ? ((res.payload.data as Record<string, unknown>).messages as unknown[])
        : [];
    return { requestId: res.requestId, items: raw as UpesiStatusItem[] };
  }

  async getHistory(
    apiKey: string,
    query: { status?: string; from?: string; to?: string; page?: number; per_page?: number },
    accountId?: string,
  ): Promise<{ requestId: string; data: unknown }> {
    const search = new URLSearchParams();
    if (query.status) search.set('status', query.status);
    if (query.from) search.set('from', query.from);
    if (query.to) search.set('to', query.to);
    if (query.page) search.set('page', String(query.page));
    if (query.per_page) search.set('per_page', String(query.per_page));
    const qs = search.toString();
    const res = await this.request<{ success: boolean; data?: unknown }>({
      method: 'GET',
      path: `/v1/sms/history${qs ? `?${qs}` : ''}`,
      apiKey,
      accountId,
    });
    return { requestId: res.requestId, data: res.payload.data ?? res.payload };
  }

  async sendOtp(apiKey: string, reqBody: UpesiOtpSendRequest, accountId?: string): Promise<UpesiOtpSendResponse> {
    const res = await this.request<{ success: boolean; data?: Record<string, unknown> }>({
      method: 'POST',
      path: '/v1/otp/send',
      apiKey,
      accountId,
      body: reqBody,
    });
    const d = (res.payload.data || res.payload) as Record<string, unknown>;
    return {
      success: true,
      requestId: res.requestId,
      data: {
        otp_id: String(d.otp_id || ''),
        message_id: String(d.message_id || ''),
        expires_in: Number(d.expires_in ?? 300),
      },
    };
  }

  async verifyOtp(apiKey: string, reqBody: UpesiOtpVerifyRequest, accountId?: string): Promise<UpesiOtpVerifyResponse> {
    const res = await this.request<{ success: boolean; data?: Record<string, unknown> }>({
      method: 'POST',
      path: '/v1/otp/verify',
      apiKey,
      accountId,
      body: reqBody,
    });
    const d = (res.payload.data || res.payload) as Record<string, unknown>;
    return {
      success: true,
      requestId: res.requestId,
      data: {
        verified: Boolean(d.verified),
        reason: d.reason ? String(d.reason) : undefined,
      },
    };
  }

  async triggerEvent(
    apiKey: string,
    payload: { event: string; to: string; data?: Record<string, unknown> },
    accountId?: string,
  ): Promise<{ requestId: string; data: unknown }> {
    const res = await this.request<{ success: boolean; data?: unknown }>({
      method: 'POST',
      path: '/v1/events',
      apiKey,
      accountId,
      body: payload,
    });
    return { requestId: res.requestId, data: res.payload.data ?? res.payload };
  }

  async resellerProxy(
    apiKey: string,
    method: 'GET' | 'POST' | 'PATCH' | 'DELETE',
    subPath: string,
    body?: unknown,
  ): Promise<{ requestId: string; data: unknown }> {
    const safeSubPath = subPath.startsWith('/') ? subPath : `/${subPath}`;
    const res = await this.request<{ success: boolean; data?: unknown }>({
      method,
      path: `/v1/reseller${safeSubPath}`,
      apiKey,
      body,
    });
    return { requestId: res.requestId, data: res.payload.data ?? res.payload };
  }
}

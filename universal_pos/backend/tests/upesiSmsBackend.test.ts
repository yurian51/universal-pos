import assert from 'node:assert/strict';
import http from 'node:http';
import { after, before, beforeEach, describe, test } from 'node:test';
import { createApp } from '../src/app';
import type { BusinessAuthorizationProvider } from '../src/auth/businessAuthorization';
import type { TokenVerifier } from '../src/auth/firebaseAuthMiddleware';
import type { AppEnvironment } from '../src/config/environment';
import { validateUpesiBaseUrl } from '../src/config/environment';
import { decryptTenantSecret, encryptTenantSecret, maskApiKey } from '../src/infrastructure/cryptoVault';
import { redactStringValue, sanitizeForLog } from '../src/infrastructure/logging';
import { UpesiSmsClient } from '../src/modules/sms/providers/upesi/upesi.client';
import { canRetrySmsSubmission, MAX_SMS_TOTAL_ATTEMPTS, SmsService } from '../src/modules/sms/sms.service';
import { InMemorySmsStore } from '../src/modules/sms/sms.store';
import {
  calculateSmsParts,
  containsTanzaniaSupportContact,
  extractUnresolvedSmsTemplateVariables,
  isInsideQuietHoursEat,
  normalizeTanzaniaPhone,
  renderSmsTemplate,
  validateDateYyyyMmDd,
  validateSenderId,
  validateTemplateVariables,
} from '../src/modules/sms/sms.validation';

describe('SMS retry policy', () => {
  test('caps provider submissions at three total attempts even when configuration is higher', () => {
    assert.equal(MAX_SMS_TOTAL_ATTEMPTS, 3);
    assert.equal(canRetrySmsSubmission(1, 4), true);
    assert.equal(canRetrySmsSubmission(2, 4), true);
    assert.equal(canRetrySmsSubmission(3, 4), false);
    assert.equal(canRetrySmsSubmission(1, 1), true);
    assert.equal(canRetrySmsSubmission(2, 1), false);
    assert.equal(canRetrySmsSubmission(0, 4), false);
  });
});

describe('Business support contact validation', () => {
  test('accepts international and local Tanzanian support numbers', () => {
    assert.equal(containsTanzaniaSupportContact('For assistance: +255 712 345 678'), true);
    assert.equal(containsTanzaniaSupportContact('Kwa msaada: 0712-345-678'), true);
    assert.equal(containsTanzaniaSupportContact('For assistance: contact support'), false);
  });
});

describe('SMS template completeness', () => {
  test('detects unresolved placeholders but ignores resolved fallback values', () => {
    assert.deepEqual(extractUnresolvedSmsTemplateVariables('Hello Asha, due {{due_date}}.'), ['due_date']);
    assert.deepEqual(extractUnresolvedSmsTemplateVariables('Hello Customer, due date not provided.'), []);
    const fallbackRendered = renderSmsTemplate('Hello {{customer_name|Customer}}.', {});
    assert.deepEqual(extractUnresolvedSmsTemplateVariables(fallbackRendered), []);
  });
});

describe('Swahili-first debt messaging templates', () => {
  test('renders combined debt summary with tenant support contact aliases', () => {
    const rendered = renderSmsTemplate(
      'Habari {customer_name}, una madeni {debt_count}. Jumla: {total_outstanding_balance}. Msaada: {business_support_phone}.',
      {
        customer_name: 'Asha',
        debt_count: 2,
        total_outstanding_balance: '150,000',
        support_contact: '255712345678',
      },
    );
    assert.equal(rendered, 'Habari Asha, una madeni 2. Jumla: 150,000. Msaada: 255712345678.');
  });
});

describe('UPESI SMS Validation, Parts, Vault & Logging', () => {
  test('normalizes Tanzania numbers to 255XXXXXXXXX and rejects invalid formats', () => {
    assert.equal(normalizeTanzaniaPhone('0712345678'), '255712345678');
    assert.equal(normalizeTanzaniaPhone('+255 712 345 678'), '255712345678');
    assert.equal(normalizeTanzaniaPhone('255-754-112-233'), '255754112233');
    assert.equal(normalizeTanzaniaPhone('0655001122'), '255655001122');
    assert.equal(normalizeTanzaniaPhone('071234567'), null);
    assert.equal(normalizeTanzaniaPhone('+14155551234'), null);
    assert.equal(normalizeTanzaniaPhone('invalid'), null);
  });

  test('calculates GSM-7 vs Unicode SMS parts and enforces 5-part max', () => {
    const gsm1 = calculateSmsParts('A'.repeat(160));
    assert.equal(gsm1.encoding, 'GSM');
    assert.equal(gsm1.parts, 1);
    assert.equal(gsm1.withinLimit, true);

    const gsm2 = calculateSmsParts('A'.repeat(161));
    assert.equal(gsm2.encoding, 'GSM');
    assert.equal(gsm2.parts, 2);

    const gsmMax = calculateSmsParts('A'.repeat(765));
    assert.equal(gsmMax.parts, 5);
    assert.equal(gsmMax.withinLimit, true);

    const gsmOver = calculateSmsParts('A'.repeat(766));
    assert.equal(gsmOver.parts, 6);
    assert.equal(gsmOver.withinLimit, false);

    // Extended GSM chars count as 2 septets (e.g., € or {)
    const gsmExt = calculateSmsParts('{'.repeat(81));
    assert.equal(gsmExt.encoding, 'GSM');
    assert.equal(gsmExt.effectiveLength, 162);
    assert.equal(gsmExt.parts, 2);

    const unicode1 = calculateSmsParts('Asante 😊 ' + 'B'.repeat(60));
    assert.equal(unicode1.encoding, 'UNICODE');
    assert.equal(unicode1.parts, 1);

    const unicodeOver = calculateSmsParts('😊'.repeat(168));
    assert.equal(unicodeOver.encoding, 'UNICODE');
    assert.equal(unicodeOver.withinLimit, false);
  });

  test('validates Sender ID, dates, templates, and quiet hours', () => {
    assert.equal(validateSenderId('ALTA POS'), 'ALTA POS');
    assert.equal(validateSenderId('123456789012'), null);
    assert.equal(validateSenderId('BAD-ID!'), null);
    assert.equal(validateDateYyyyMmDd('2026-12-18'), true);
    assert.equal(validateDateYyyyMmDd('2026-02-30'), false);
    assert.equal(isInsideQuietHoursEat(22, 21, 7), true);
    assert.equal(isInsideQuietHoursEat(6, 21, 7), true);
    assert.equal(isInsideQuietHoursEat(14, 21, 7), false);
    assert.equal(
      renderSmsTemplate('Hello {customerName}, balance {amount}', { customerName: 'Juma', amount: 'TZS 5,000' }),
      'Hello Juma, balance TZS 5,000',
    );
    // Bi-directional snake_case <-> camelCase alias resolution
    assert.equal(
      renderSmsTemplate(
        'Habari {customer_name}, deni {currency} {amount} ({invoice_number}) - {business_name}, kabla {due_date}.',
        {
          customerName: 'Asha',
          currency: 'TZS',
          amount: '15,000',
          invoiceRef: 'INV-42',
          businessName: 'Altavox Shop',
          dueDate: '2026-12-31',
        },
      ),
      'Habari Asha, deni TZS 15,000 (INV-42) - Altavox Shop, kabla 2026-12-31.',
    );
    assert.equal(
      renderSmsTemplate(
        'Low stock: {productName} ({remainingQty} left, min {threshold})',
        { product_name: 'A4 Paper', qty: '3', min_qty: '10' },
      ),
      'Low stock: A4 Paper (3 left, min 10)',
    );
    // Double-brace, fallback syntax, customer_first_name extraction & sensitive redaction
    assert.equal(
      renderSmsTemplate(
        'Hello {{customer_first_name|Friend}}, order {{order_number}} confirmed at {{business_name}}. Key={{api_key}}',
        { customer_name: 'Asha Mwita', order_number: 'ORD-77', business_name: 'Altavox', api_key: 'sk_live_secret' },
      ),
      'Hello Asha, order ORD-77 confirmed at Altavox. Key=[REDACTED]',
    );
    assert.equal(
      renderSmsTemplate('Hi {{customer_first_name|Valued Customer}}, welcome!', {}),
      'Hi Valued Customer, welcome!',
    );
    const blockedCheck = validateTemplateVariables('Hello {{customer_name}}, secret {{secret_key}}');
    assert.equal(blockedCheck.isValid, false);
    assert.deepEqual(blockedCheck.blockedSensitiveVariables, ['secret_key']);
    const unbalancedCheck = validateTemplateVariables('Hello {{customer_name}');
    assert.equal(unbalancedCheck.isValid, false);
  });

  test('encrypts and decrypts tenant API key with AAD isolation and masks output', () => {
    const master = '0123456789abcdef0123456789abcdef';
    const rawKey = 'usms_live_secret_token_9876abcd';
    const envelope = encryptTenantSecret(rawKey, master, 'biz_alpha');
    assert.equal(envelope.maskedPreview, 'usms_live_••••abcd');
    assert.equal(maskApiKey(rawKey), 'usms_live_••••abcd');
    assert.equal(decryptTenantSecret(envelope, master, 'biz_alpha'), rawKey);
    assert.throws(() => decryptTenantSecret(envelope, master, 'biz_other'));
  });

  test('redacts tokens, API keys, and OTPs from logs', () => {
    const redacted = redactStringValue('Authorization: Bearer eyJhbGciOiJIUzI1NiJ9 key usms_live_abc12345');
    assert.equal(redacted.includes('eyJhbGciOiJIUzI1NiJ9'), false);
    assert.equal(redacted.includes('usms_live_abc12345'), false);

    const obj = sanitizeForLog({ apiKey: 'usms_live_1234', otpCode: '998877', reference: 'ref_1' }) as Record<string, unknown>;
    assert.equal(obj.apiKey, '[REDACTED]');
    assert.equal(obj.otpCode, '[REDACTED]');
    assert.equal(obj.reference, 'ref_1');
  });

  test('rejects non-HTTPS or untrusted SSRF UPESI URLs', () => {
    assert.equal(validateUpesiBaseUrl('https://upesisms.com/'), 'https://upesisms.com');
    assert.throws(() => validateUpesiBaseUrl('http://169.254.169.254/latest/meta-data', false));
    assert.throws(() => validateUpesiBaseUrl('https://evil.example.com', false));
  });
});

describe('UPESI SMS Express API, Auth, RBAC, Idempotency & Provider Failure Modes', () => {
  let server: http.Server;
  let baseUrl = '';
  let store: InMemorySmsStore;
  let providerCalls: Array<{ path: string; method: string; headers: Record<string, string>; body: unknown }> = [];
  let mockProviderMode: 'ok' | 'paused' | 'insufficient_credits' | 'rate_limited' | 'invalid_key' | 'unknown_status' = 'ok';
  let mockCredits = 250;

  const env: AppEnvironment = {
    port: 0,
    nodeEnv: 'test',
    isProduction: false,
    upesiBaseUrl: 'http://127.0.0.1:0',
    upesiApiKey: 'usms_live_platform_fallback_9999',
    upesiEnvironment: 'sandbox',
    upesiDefaultSender: 'ALTA POS',
    upesiTimeoutMs: 5000,
    appEncryptionKey: 'test-master-encryption-key-32bytes!!',
    databaseUrl: '',
    firestoreDatabaseId: 'test-db',
    firebaseProjectId: 'test-proj',
    corsAllowedOrigins: ['https://portal.altavox.space'],
    smsRetryBaseMs: 100,
    smsMaxRetries: 3,
    enableInProcessRetryWorker: false,
    internalJobSecret: 'test-internal-job-secret-xyz',
    trustProxyHops: 1,
    fimiPay: {
      baseUrl: 'http://127.0.0.1:0',
      environment: 'sandbox',
      publicId: '',
      secretKey: '',
      webhookSecret: '',
      encryptionMasterSecret: 'test-master-encryption-key-32bytes!!',
      authHeaderStyle: 'bearer',
      webhookSignatureHeader: 'x-fimipay-signature',
      webhookTimestampHeader: 'x-fimipay-timestamp',
      webhookToleranceSeconds: 300,
      requestTimeoutMs: 5000,
      paths: {
        createPayment: '/payments',
        hostedCheckout: '/checkout/sessions',
        paymentStatus: '/payments/{reference}',
        paymentLink: '/payment-links',
        refund: '/payments/{reference}/refunds',
        payout: '/payouts',
        payoutStatus: '/payouts/{reference}',
        settlements: '/settlements',
      },
    },
  };

  const mockFetch = async (input: string, init?: RequestInit): Promise<Response> => {
    const parsedUrl = new URL(input);
    const headers = Object.fromEntries(Object.entries((init?.headers || {}) as Record<string, string>));
    const body = init?.body ? JSON.parse(String(init.body)) : undefined;
    providerCalls.push({ path: parsedUrl.pathname + parsedUrl.search, method: init?.method || 'GET', headers, body });

    if (mockProviderMode === 'invalid_key') {
      return new Response(
        JSON.stringify({ success: false, error: { code: 'invalid_token', message: 'Invalid key' } }),
        { status: 401, headers: { 'Content-Type': 'application/json', 'X-Request-Id': 'req_unauth' } },
      );
    }

    if (parsedUrl.pathname === '/v1/me') {
      return new Response(
        JSON.stringify({
          success: true,
          data: { id: 'acc_1', name: 'Altavox Stationery', credits: mockCredits, sender_ids: ['ALTA POS', 'SHULE'] },
        }),
        { status: 200, headers: { 'Content-Type': 'application/json', 'X-Request-Id': 'req_me_1' } },
      );
    }

    if (parsedUrl.pathname === '/v1/account/balance') {
      return new Response(
        JSON.stringify({ success: true, data: { credits: mockCredits } }),
        { status: 200, headers: { 'Content-Type': 'application/json', 'X-Request-Id': 'req_bal_1' } },
      );
    }

    if (parsedUrl.pathname === '/v1/sender-ids') {
      return new Response(
        JSON.stringify({
          success: true,
          data: [
            { sender_id: 'ALTA POS', status: 'approved' },
            { sender_id: 'PENDING1', status: 'pending' },
          ],
        }),
        { status: 200, headers: { 'Content-Type': 'application/json', 'X-Request-Id': 'req_sid_1' } },
      );
    }

    if (parsedUrl.pathname === '/v1/sms/send') {
      if (mockProviderMode === 'paused') {
        return new Response(
          JSON.stringify({ success: false, error: { code: 'sending_paused', message: 'Maintenance pause' } }),
          { status: 503, headers: { 'Content-Type': 'application/json', 'X-Request-Id': 'req_paused' } },
        );
      }
      if (mockProviderMode === 'insufficient_credits') {
        return new Response(
          JSON.stringify({
            success: false,
            error: { code: 'insufficient_credits', message: 'Not enough credits', needed: 2, available: 0 },
          }),
          { status: 402, headers: { 'Content-Type': 'application/json', 'X-Request-Id': 'req_402' } },
        );
      }
      if (mockProviderMode === 'rate_limited') {
        return new Response(
          JSON.stringify({ success: false, error: { code: 'rate_limited', message: 'Slow down' } }),
          { status: 429, headers: { 'Content-Type': 'application/json', 'X-Request-Id': 'req_429' } },
        );
      }
      mockCredits -= 1;
      return new Response(
        JSON.stringify({
          success: true,
          data: {
            batch_id: 'bat_1',
            status: 'queued',
            recipients: 1,
            credits_deducted: 1,
            balance: mockCredits,
            skipped: { invalid: [], duplicates: [], opted_out: [] },
            messages: [{ message_id: 'msg_1001', to: body.to, status: 'queued', parts: 1, credits: 1 }],
          },
        }),
        { status: 201, headers: { 'Content-Type': 'application/json', 'X-Request-Id': 'req_send_1' } },
      );
    }

    if (parsedUrl.pathname.startsWith('/v1/sms/')) {
      return new Response(
        JSON.stringify({
          success: true,
          data: {
            message_id: 'msg_1001',
            status: mockProviderMode === 'unknown_status' ? 'unknown' : 'delivered',
          },
        }),
        { status: 200, headers: { 'Content-Type': 'application/json', 'X-Request-Id': 'req_stat_1' } },
      );
    }

    if (parsedUrl.pathname === '/v1/otp/send') {
      return new Response(
        JSON.stringify({ success: true, data: { otp_id: 'otp_abc', message_id: 'msg_otp_1', expires_in: 300 } }),
        { status: 201, headers: { 'Content-Type': 'application/json', 'X-Request-Id': 'req_otp_1' } },
      );
    }

    if (parsedUrl.pathname === '/v1/otp/verify') {
      return new Response(
        JSON.stringify({ success: true, data: { verified: body.code === '123456', reason: body.code === '123456' ? undefined : 'wrong_code' } }),
        { status: 200, headers: { 'Content-Type': 'application/json', 'X-Request-Id': 'req_otp_2' } },
      );
    }

    return new Response(JSON.stringify({ success: true, data: {} }), { status: 200 });
  };

  const tokenVerifier: TokenVerifier = async (token) => {
    if (token === 'token_owner_uid_12345678') {
      return { uid: 'owner_1', email: 'owner@biz.co.tz', emailVerified: true, signInProvider: 'google.com', isPlatformAdmin: false };
    }
    if (token === 'token_cashier_uid_12345678') {
      return { uid: 'cashier_1', email: 'cashier@biz.co.tz', emailVerified: true, signInProvider: 'password', isPlatformAdmin: false };
    }
    if (token === 'token_rival_uid_12345678') {
      return { uid: 'rival_1', email: 'rival@other.co.tz', emailVerified: true, signInProvider: 'google.com', isPlatformAdmin: false };
    }
    if (token === 'token_admin_uid_12345678') {
      return { uid: 'admin_1', email: 'yurianarshad@gmail.com', emailVerified: true, signInProvider: 'google.com', isPlatformAdmin: true };
    }
    throw new Error('Invalid test token');
  };

  const authz: BusinessAuthorizationProvider = {
    async authorize({ uid, businessId, requiredPermission, isPlatformAdmin }) {
      if (businessId !== 'biz_1') return { allowed: false, role: '', branchId: '', reason: 'Wrong tenant' };
      if (uid === 'owner_1') return { allowed: requiredPermission !== 'SMS_MANAGE_RESELLER', role: 'BUSINESS_OWNER', branchId: 'br_1' };
      if (uid === 'cashier_1') {
        const cashierAllowed = requiredPermission === 'SMS_VIEW' || requiredPermission === 'SMS_SEND';
        return { allowed: cashierAllowed, role: 'CASHIER', branchId: 'br_1', reason: cashierAllowed ? undefined : 'Cashier lacks permission' };
      }
      if (uid === 'admin_1' && isPlatformAdmin) return { allowed: true, role: 'PLATFORM_ADMIN', branchId: '' };
      return { allowed: false, role: '', branchId: '', reason: 'Not a member' };
    },
  };

  before(async () => {
    store = new InMemorySmsStore();
    const client = new UpesiSmsClient({ baseUrl: 'https://upesisms.com', fetchImpl: mockFetch, maxRequestsPerSecond: 100 });
    const service = new SmsService(env, store, client);
    const app = createApp({ env, tokenVerifier, authz, smsService: service });
    await new Promise<void>((resolve) => {
      server = app.listen(0, '127.0.0.1', () => {
        const addr = server.address() as { port: number };
        baseUrl = `http://127.0.0.1:${addr.port}`;
        resolve();
      });
    });
  });

  after(async () => {
    await new Promise<void>((resolve) => server.close(() => resolve()));
  });

  beforeEach(() => {
    providerCalls = [];
    mockProviderMode = 'ok';
    mockCredits = 250;
  });

  test('rejects unauthenticated and unauthorized cross-tenant or RBAC requests', async () => {
    const noAuth = await fetch(`${baseUrl}/api/v1/sms/settings`, { headers: { 'X-Business-Id': 'biz_1' } });
    assert.equal(noAuth.status, 401);

    const rival = await fetch(`${baseUrl}/api/v1/sms/settings`, {
      headers: { Authorization: 'Bearer token_rival_uid_12345678', 'X-Business-Id': 'biz_1' },
    });
    assert.equal(rival.status, 403);

    const cashierConnect = await fetch(`${baseUrl}/api/v1/sms/connect`, {
      method: 'POST',
      headers: {
        Authorization: 'Bearer token_cashier_uid_12345678',
        'X-Business-Id': 'biz_1',
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({ apiKey: 'usms_live_stolen_attempt_1234' }),
    });
    assert.equal(cashierConnect.status, 403);

    const ownerReseller = await fetch(`${baseUrl}/api/v1/admin/sms/reseller/accounts`, {
      headers: { Authorization: 'Bearer token_owner_uid_12345678', 'X-Business-Id': 'biz_1' },
    });
    assert.equal(ownerReseller.status, 403);
  });

  test('connects UPESI SMS, stores key encrypted, never exposes unmasked key, and sends idempotently', async () => {
    const connectRes = await fetch(`${baseUrl}/api/v1/sms/connect`, {
      method: 'POST',
      headers: {
        Authorization: 'Bearer token_owner_uid_12345678',
        'X-Business-Id': 'biz_1',
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({ apiKey: 'usms_live_merchant_key_8899', defaultSenderId: 'ALTA POS' }),
    });
    assert.equal(connectRes.status, 200);
    const connectBody = (await connectRes.json()) as { data: { settings: { maskedKeyPreview: string; isConnected: boolean } } };
    assert.equal(connectBody.data.settings.isConnected, true);
    assert.equal(connectBody.data.settings.maskedKeyPreview, 'usms_live_••••8899');
    assert.equal(JSON.stringify(connectBody).includes('usms_live_merchant_key_8899'), false);

    // Send SMS
    const send1 = await fetch(`${baseUrl}/api/v1/sms/send`, {
      method: 'POST',
      headers: {
        Authorization: 'Bearer token_owner_uid_12345678',
        'X-Business-Id': 'biz_1',
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({
        to: '0712345678',
        message: 'Asante kwa malipo yako ya TZS 15,000. Kwa msaada: +255712345678.',
        reference: 'pay_ref_unique_001',
        category: 'PAYMENT_CONFIRMATION',
      }),
    });
    assert.equal(send1.status, 201);
    const send1Json = (await send1.json()) as { duplicate: boolean; data: { record: { id: string; recipientNormalized: string; status: string } } };
    assert.equal(send1Json.duplicate, false);
    assert.equal(send1Json.data.record.recipientNormalized, '255712345678');
    assert.equal(send1Json.data.record.status, 'QUEUED');

    // Duplicate replay with same reference must NOT call UPESI again
    const callsBeforeReplay = providerCalls.length;
    const send2 = await fetch(`${baseUrl}/api/v1/sms/send`, {
      method: 'POST',
      headers: {
        Authorization: 'Bearer token_owner_uid_12345678',
        'X-Business-Id': 'biz_1',
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({
        to: '0712345678',
        message: 'Asante kwa malipo yako ya TZS 15,000.',
        reference: 'pay_ref_unique_001',
      }),
    });
    assert.equal(send2.status, 200);
    const send2Json = (await send2.json()) as { duplicate: boolean };
    assert.equal(send2Json.duplicate, true);
    assert.equal(providerCalls.length, callsBeforeReplay);

    // Refresh delivery status
    const refreshRes = await fetch(`${baseUrl}/api/v1/sms/history/${send1Json.data.record.id}/refresh-status`, {
      method: 'POST',
      headers: {
        Authorization: 'Bearer token_owner_uid_12345678',
        'X-Business-Id': 'biz_1',
      },
    });
    assert.equal(refreshRes.status, 200);
    const refreshJson = (await refreshRes.json()) as { data: { status: string } };
    assert.equal(refreshJson.data.status, 'DELIVERED');
  });

  test('handles 503 sending_paused and 402 insufficient_credits cleanly without charging or crashing', async () => {
    mockProviderMode = 'paused';
    const pausedRes = await fetch(`${baseUrl}/api/v1/sms/send`, {
      method: 'POST',
      headers: {
        Authorization: 'Bearer token_owner_uid_12345678',
        'X-Business-Id': 'biz_1',
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({
        to: '255712345678',
        message: 'Reminder during pause. For assistance: +255712345678.',
        reference: 'paused_ref_001',
      }),
    });
    assert.equal(pausedRes.status, 201);
    const pausedJson = (await pausedRes.json()) as { data: { record: { status: string; errorCode: string } } };
    assert.equal(pausedJson.data.record.status, 'AWAITING_RETRY');
    assert.equal(pausedJson.data.record.errorCode, 'sending_paused');

    // Clear pause on config & test 402 insufficient_credits
    const cfg = await store.getBusinessConfig('biz_1');
    if (cfg) {
      await store.saveBusinessConfig({ ...cfg, sendingPausedUntilMs: null });
    }
    mockProviderMode = 'insufficient_credits';
    const lowCreditRes = await fetch(`${baseUrl}/api/v1/sms/send`, {
      method: 'POST',
      headers: {
        Authorization: 'Bearer token_owner_uid_12345678',
        'X-Business-Id': 'biz_1',
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({
        to: '255712345678',
        message: 'Low credits check. For assistance: +255712345678.',
        reference: 'low_credit_ref_001',
      }),
    });
    assert.equal(lowCreditRes.status, 402);
    const lowJson = (await lowCreditRes.json()) as { error: { code: string; retryable: boolean } };
    assert.equal(lowJson.error.code, 'insufficient_credits');
    assert.equal(lowJson.error.retryable, false);
  });

  test('OTP send/verify stores only otp_id and never logs or stores OTP code', async () => {
    const sendOtpRes = await fetch(`${baseUrl}/api/v1/sms/otp/send`, {
      method: 'POST',
      headers: {
        Authorization: 'Bearer token_owner_uid_12345678',
        'X-Business-Id': 'biz_1',
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({ to: '0712345678', brand: 'Altavox', purpose: 'LOGIN' }),
    });
    assert.equal(sendOtpRes.status, 201);
    const otpJson = (await sendOtpRes.json()) as { data: { otpId: string } };
    assert.equal(otpJson.data.otpId, 'otp_abc');

    const audit = await store.getOtpAudit('biz_1', 'otp_abc');
    assert.ok(audit);
    assert.equal('code' in audit, false);

    const verifyRes = await fetch(`${baseUrl}/api/v1/sms/otp/verify`, {
      method: 'POST',
      headers: {
        Authorization: 'Bearer token_owner_uid_12345678',
        'X-Business-Id': 'biz_1',
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({ otpId: 'otp_abc', code: '123456' }),
    });
    assert.equal(verifyRes.status, 200);
    const verifyJson = (await verifyRes.json()) as { data: { verified: boolean } };
    assert.equal(verifyJson.data.verified, true);
  });

  test('Cloud Run root, health probes, JSON 404, malformed JSON 400, CORS 403, and scheduler job auth', async () => {
    const rootRes = await fetch(`${baseUrl}/`);
    assert.equal(rootRes.status, 200);
    const rootJson = (await rootRes.json()) as { service: string; apiBase: string };
    assert.equal(rootJson.service, 'universal-pos-backend');
    assert.equal(rootJson.apiBase, '/api/v1');

    const liveRes = await fetch(`${baseUrl}/health/live`);
    assert.equal(liveRes.status, 200);
    const readyRes = await fetch(`${baseUrl}/health/ready`);
    assert.equal(readyRes.status, 200);

    const notFoundRes = await fetch(`${baseUrl}/does-not-exist`);
    assert.equal(notFoundRes.status, 404);
    const notFoundJson = (await notFoundRes.json()) as { error: { code: string } };
    assert.equal(notFoundJson.error.code, 'not_found');

    const badJsonRes = await fetch(`${baseUrl}/internal/jobs/sms-retry`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: '{invalid-json',
    });
    assert.equal(badJsonRes.status, 400);

    const corsDeniedRes = await fetch(`${baseUrl}/health/live`, {
      headers: { Origin: 'https://evil.example.com' },
    });
    assert.equal(corsDeniedRes.status, 403);

    const jobDeniedRes = await fetch(`${baseUrl}/internal/jobs/sms-retry`, {
      method: 'POST',
      headers: { 'X-Internal-Job-Secret': 'wrong-secret' },
    });
    assert.equal(jobDeniedRes.status, 403);

    const jobOkRes = await fetch(`${baseUrl}/internal/jobs/sms-retry`, {
      method: 'POST',
      headers: { 'X-Internal-Job-Secret': 'test-internal-job-secret-xyz' },
    });
    assert.equal(jobOkRes.status, 200);
    const jobJson = (await jobOkRes.json()) as { success: boolean; data: { processed: number } };
    assert.equal(jobJson.success, true);
    assert.equal(typeof jobJson.data.processed, 'number');
  });
});

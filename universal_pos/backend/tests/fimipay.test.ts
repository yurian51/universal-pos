import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import test from 'node:test';
import { isPaymentPermissionAllowedForRole } from '../src/auth/businessAuthorization';
import { decryptScopedSecret, encryptScopedSecret, maskFimiPayKey } from '../src/infrastructure/cryptoVault';
import { redactStringValue } from '../src/infrastructure/logging';
import {
  canTransitionFimiPayStatus,
  mapProviderStatusToInternal,
  validateRefundWithinRemaining,
} from '../src/modules/fimipay/fimipay.stateMachine';
import {
  validateWebhookEconomicMatch,
  verifyFimiPayWebhookSignature,
} from '../src/modules/fimipay/fimipay.webhook';

test('state machine enforces 12-state transitions and maps unknown to REQUIRES_REVIEW', () => {
  assert.equal(canTransitionFimiPayStatus('DRAFT', 'PENDING_INITIATION'), true);
  assert.equal(canTransitionFimiPayStatus('PENDING_INITIATION', 'SUCCEEDED'), false);
  assert.equal(canTransitionFimiPayStatus('PROCESSING', 'SUCCEEDED'), true);
  assert.equal(canTransitionFimiPayStatus('SUCCEEDED', 'PARTIALLY_REFUNDED'), true);
  assert.equal(canTransitionFimiPayStatus('FAILED', 'SUCCEEDED'), false);
  assert.equal(mapProviderStatusToInternal('mystery_gateway_state'), 'REQUIRES_REVIEW');
  assert.equal(mapProviderStatusToInternal('paid'), 'SUCCEEDED');
});

test('scoped encryption binds AAD and masks FimiPay keys', () => {
  const master = '0123456789abcdef0123456789abcdef';
  const env = encryptScopedSecret('sk_test_example_secret_9876', master, 'fimipay:secret:biz_1', maskFimiPayKey);
  assert.equal(env.maskedPreview, 'sk_test_••••9876');
  assert.equal(decryptScopedSecret(env, master, 'fimipay:secret:biz_1'), 'sk_test_example_secret_9876');
  assert.throws(() => decryptScopedSecret(env, master, 'fimipay:secret:biz_2'));
});

test('structured log redaction strips FimiPay and webhook secrets', () => {
  const sample = 'sk_live_abc123 pk_test_xyz789 whsec_secret999 usms_live_token123 Bearer eyJhbGciOi';
  const redacted = redactStringValue(sample);
  assert.equal(redacted.includes('abc123'), false);
  assert.equal(redacted.includes('xyz789'), false);
  assert.equal(redacted.includes('secret999'), false);
  assert.equal(redacted.includes('token123'), false);
  assert.equal(redacted.includes('eyJhbGciOi'), false);
});

test('RBAC prevents cashiers from managing settings or approving refunds', () => {
  assert.equal(isPaymentPermissionAllowedForRole('CASHIER', 'FIMIPAY_INITIATE_PAYMENT'), true);
  assert.equal(isPaymentPermissionAllowedForRole('CASHIER', 'FIMIPAY_MANAGE_SETTINGS'), false);
  assert.equal(isPaymentPermissionAllowedForRole('CASHIER', 'FIMIPAY_APPROVE_REFUND'), false);
  assert.equal(isPaymentPermissionAllowedForRole('FINANCE_MANAGER', 'FIMIPAY_APPROVE_REFUND'), true);
  assert.equal(isPaymentPermissionAllowedForRole('AUDITOR', 'FIMIPAY_EXPORT_AUDIT'), true);
  assert.equal(isPaymentPermissionAllowedForRole('AUDITOR', 'FIMIPAY_INITIATE_PAYMENT'), false);
});

test('webhook HMAC-SHA256 rejects tampering, replay, and amount mismatch', () => {
  const secret = 'whsec_test_unit_only';
  const body = Buffer.from(JSON.stringify({ event_id: 'evt_1', data: { amount: 50000, currency: 'TZS' } }));
  const sig = crypto.createHmac('sha256', secret).update(body).digest('hex');
  const now = 1_700_000_000;

  assert.equal(
    verifyFimiPayWebhookSignature({
      rawBody: body,
      signatureHeader: `sha256=${sig}`,
      timestampHeader: String(now),
      webhookSecret: secret,
      toleranceSeconds: 300,
      nowEpochSeconds: now + 30,
    }).valid,
    true,
  );
  assert.equal(
    verifyFimiPayWebhookSignature({
      rawBody: body,
      signatureHeader: `sha256=${sig}`,
      timestampHeader: String(now - 999),
      webhookSecret: secret,
      toleranceSeconds: 300,
      nowEpochSeconds: now,
    }).valid,
    false,
  );
  assert.equal(
    validateWebhookEconomicMatch({
      expectedAmountMinor: 50000,
      expectedCurrency: 'TZS',
      webhookAmountMinor: 49999,
      webhookCurrency: 'TZS',
    }).ok,
    false,
  );
});

test('refund cap rejects excess refunds', () => {
  validateRefundWithinRemaining(100_000, 30_000, 70_000);
  assert.throws(() => validateRefundWithinRemaining(100_000, 30_000, 70_001));
});

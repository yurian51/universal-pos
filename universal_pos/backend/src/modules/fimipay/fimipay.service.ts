import crypto from 'node:crypto';
import type { AppEnvironment, FimiPayEnvironment } from '../../config/environment';
import {
  decryptScopedSecret,
  encryptScopedSecret,
  maskFimiPayKey,
} from '../../infrastructure/cryptoVault';
import { FimiPayClient } from './fimipay.client';
import {
  assertFimiPayTransition,
  canTransitionFimiPayStatus,
  mapProviderStatusToInternal,
  validatePositiveMinorAmount,
  validateRefundWithinRemaining,
} from './fimipay.stateMachine';
import type { FimiPayStore } from './fimipay.store';
import {
  DEFAULT_DISABLED_CAPABILITIES,
  type FimiPayCapabilityMatrix,
  type FimiPayChannel,
  type FimiPayPurpose,
  type FimiPayRefundRecord,
  type FimiPaySettlementRecord,
  type FimiPayTenantConfig,
  type FimiPayTransactionRecord,
} from './fimipay.types';
import {
  validateWebhookEconomicMatch,
  verifyFimiPayWebhookSignature,
} from './fimipay.webhook';

export class FimiPayService {
  constructor(
    private readonly env: AppEnvironment,
    private readonly store: FimiPayStore,
    private readonly client: FimiPayClient,
  ) {}

  private aad(businessId: string, kind: 'secret' | 'webhook'): string {
    return `fimipay:${kind}:${businessId}`;
  }

  private async logAudit(params: {
    businessId: string;
    actorUid: string;
    actorRole: string;
    action: string;
    entityType: 'CONFIG' | 'TRANSACTION' | 'WEBHOOK' | 'REFUND' | 'SETTLEMENT';
    entityId: string;
    summary: string;
    correlationId: string;
  }) {
    await this.store.appendAuditLog({
      id: `fpa_${crypto.randomUUID()}`,
      ...params,
      createdAtIso: new Date().toISOString(),
    });
  }

  private resolveSecretKey(businessId: string, config: FimiPayTenantConfig | null): string {
    if (config?.secretKeyEnvelope) {
      return decryptScopedSecret(
        config.secretKeyEnvelope,
        this.env.fimiPay.encryptionMasterSecret,
        this.aad(businessId, 'secret'),
      );
    }
    return this.env.fimiPay.secretKey;
  }

  private resolveWebhookSecret(businessId: string, config: FimiPayTenantConfig | null): string {
    if (config?.webhookSecretEnvelope) {
      return decryptScopedSecret(
        config.webhookSecretEnvelope,
        this.env.fimiPay.encryptionMasterSecret,
        this.aad(businessId, 'webhook'),
      );
    }
    return this.env.fimiPay.webhookSecret;
  }

  async getPublicConfig(businessId: string) {
    const cfg = await this.store.getConfig(businessId);
    const hasPlatformFallbackKey = Boolean(this.env.fimiPay.secretKey);
    return {
      businessId,
      enabled: cfg?.enabled ?? false,
      environment: cfg?.environment ?? this.env.fimiPay.environment,
      merchantDisplayName: cfg?.merchantDisplayName ?? '',
      defaultCurrency: cfg?.defaultCurrency ?? 'TZS',
      publicId: cfg?.publicId || this.env.fimiPay.publicId || '',
      hasSecretKey: Boolean(cfg?.secretKeyEnvelope) || hasPlatformFallbackKey,
      maskedSecretKey: cfg?.secretKeyEnvelope?.maskedPreview ?? (hasPlatformFallbackKey ? maskFimiPayKey(this.env.fimiPay.secretKey) : ''),
      hasWebhookSecret: Boolean(cfg?.webhookSecretEnvelope) || Boolean(this.env.fimiPay.webhookSecret),
      capabilities: cfg?.capabilities ?? DEFAULT_DISABLED_CAPABILITIES,
      lastConnectionTestIso: cfg?.lastConnectionTestIso ?? null,
      lastConnectionTestOk: cfg?.lastConnectionTestOk ?? null,
      updatedAtIso: cfg?.updatedAtIso ?? null,
      baseUrl: this.env.fimiPay.baseUrl,
    };
  }

  async saveConfig(params: {
    businessId: string;
    actorUid: string;
    actorRole: string;
    correlationId: string;
    enabled: boolean;
    environment: FimiPayEnvironment;
    merchantDisplayName: string;
    defaultCurrency: string;
    publicId?: string;
    secretKey?: string;
    webhookSecret?: string;
    capabilities?: Partial<FimiPayCapabilityMatrix>;
  }) {
    const existing = await this.store.getConfig(params.businessId);
    if (params.publicId && params.publicId.trim()) {
      const p = params.publicId.trim();
      if (params.environment === 'production' && !p.startsWith('pk_live_')) {
        throw new Error('Production environment requires a pk_live_ public ID.');
      }
      if (params.environment === 'sandbox' && !p.startsWith('pk_test_')) {
        throw new Error('Sandbox environment requires a pk_test_ public ID.');
      }
    }
    if (params.secretKey && params.secretKey.trim()) {
      const k = params.secretKey.trim();
      if (params.environment === 'production' && !k.startsWith('sk_live_')) {
        throw new Error('Production environment requires a sk_live_ secret key.');
      }
      if (params.environment === 'sandbox' && !k.startsWith('sk_test_')) {
        throw new Error('Sandbox environment requires a sk_test_ secret key.');
      }
    }

    const secretKeyEnvelope = params.secretKey?.trim()
      ? encryptScopedSecret(
          params.secretKey.trim(),
          this.env.fimiPay.encryptionMasterSecret,
          this.aad(params.businessId, 'secret'),
          maskFimiPayKey,
        )
      : existing?.secretKeyEnvelope ?? null;

    const webhookSecretEnvelope = params.webhookSecret?.trim()
      ? encryptScopedSecret(
          params.webhookSecret.trim(),
          this.env.fimiPay.encryptionMasterSecret,
          this.aad(params.businessId, 'webhook'),
          () => 'whsec_••••••••',
        )
      : existing?.webhookSecretEnvelope ?? null;

    const next: FimiPayTenantConfig = {
      businessId: params.businessId,
      enabled: params.enabled,
      environment: params.environment,
      merchantDisplayName: params.merchantDisplayName.trim(),
      defaultCurrency: (params.defaultCurrency || 'TZS').trim().toUpperCase(),
      publicId: params.publicId?.trim() || existing?.publicId || '',
      secretKeyEnvelope,
      webhookSecretEnvelope,
      capabilities: {
        ...(existing?.capabilities ?? DEFAULT_DISABLED_CAPABILITIES),
        ...(params.capabilities ?? {}),
      },
      updatedByUid: params.actorUid,
      updatedAtIso: new Date().toISOString(),
      lastConnectionTestIso: existing?.lastConnectionTestIso ?? null,
      lastConnectionTestOk: existing?.lastConnectionTestOk ?? null,
    };

    await this.store.saveConfig(next);
    await this.logAudit({
      businessId: params.businessId,
      actorUid: params.actorUid,
      actorRole: params.actorRole,
      action: 'CONFIG_UPDATED',
      entityType: 'CONFIG',
      entityId: params.businessId,
      summary: `Updated FimiPay config (enabled=${next.enabled}, env=${next.environment})`,
      correlationId: params.correlationId,
    });
    return this.getPublicConfig(params.businessId);
  }

  async testConnection(params: {
    businessId: string;
    actorUid: string;
    actorRole: string;
    correlationId: string;
  }) {
    const cfg = await this.store.getConfig(params.businessId);
    const environment = cfg?.environment ?? this.env.fimiPay.environment;
    const secretKey = this.resolveSecretKey(params.businessId, cfg);
    const result = await this.client.testConnection({
      secretKey,
      environment,
      correlationId: params.correlationId,
    });
    if (cfg) {
      await this.store.saveConfig({
        ...cfg,
        lastConnectionTestIso: new Date().toISOString(),
        lastConnectionTestOk: result.ok,
      });
    }
    await this.logAudit({
      businessId: params.businessId,
      actorUid: params.actorUid,
      actorRole: params.actorRole,
      action: 'CONNECTION_TEST',
      entityType: 'CONFIG',
      entityId: params.businessId,
      summary: `Connection test ${result.ok ? 'succeeded' : 'failed'} (HTTP ${result.httpStatus})`,
      correlationId: params.correlationId,
    });
    return result;
  }

  async initiatePayment(params: {
    businessId: string;
    branchId: string;
    actorUid: string;
    actorRole: string;
    correlationId: string;
    idempotencyKey: string;
    purpose: FimiPayPurpose;
    saleId?: string | null;
    customerId?: string | null;
    invoiceId?: string | null;
    channel: FimiPayChannel;
    amountMinor: number;
    currency: string;
    customerPhone?: string | null;
    customerName?: string | null;
    description: string;
    testOutcome?: 'pending' | 'success' | 'failed';
  }): Promise<FimiPayTransactionRecord> {
    if (!params.idempotencyKey.trim()) {
      throw new Error('Idempotency-Key header is required.');
    }
    validatePositiveMinorAmount(params.amountMinor);

    const existing = await this.store.findTransactionByIdempotencyKey(params.businessId, params.idempotencyKey.trim());
    if (existing) {
      return existing;
    }

    const cfg = await this.store.getConfig(params.businessId);
    if (!cfg || !cfg.enabled) {
      throw new Error('FimiPay is not enabled for this business.');
    }

    if (params.testOutcome && cfg.environment === 'production') {
      throw new Error('test_outcome is strictly prohibited in production.');
    }

    const secretKey = this.resolveSecretKey(params.businessId, cfg);
    const nowIso = new Date().toISOString();
    const txId = `fptx_${crypto.randomUUID()}`;
    const internalRef = `UPOS-FP-${Date.now().toString(36).toUpperCase()}-${crypto.randomBytes(3).toString('hex').toUpperCase()}`;

    const tx: FimiPayTransactionRecord = {
      id: txId,
      businessId: params.businessId,
      branchId: params.branchId,
      idempotencyKey: params.idempotencyKey.trim(),
      internalReference: internalRef,
      providerReference: null,
      purpose: params.purpose,
      saleId: params.saleId ?? null,
      customerId: params.customerId ?? null,
      invoiceId: params.invoiceId ?? null,
      channel: params.channel,
      amountMinor: params.amountMinor,
      feeMinor: 0,
      currency: params.currency.trim().toUpperCase(),
      customerPhone: params.customerPhone?.trim() || null,
      customerName: params.customerName?.trim() || null,
      checkoutUrl: null,
      status: 'PENDING_INITIATION',
      rawProviderStatus: null,
      environment: cfg.environment,
      verifiedAtIso: null,
      failureReason: null,
      refundedMinor: 0,
      createdByUid: params.actorUid,
      correlationId: params.correlationId,
      createdAtIso: nowIso,
      updatedAtIso: nowIso,
    };
    await this.store.saveTransaction(tx);

    const providerResult = await this.client.createPayment({
      secretKey,
      environment: cfg.environment,
      internalReference: internalRef,
      idempotencyKey: tx.idempotencyKey,
      amountMinor: tx.amountMinor,
      currency: tx.currency,
      channel: tx.channel,
      customerPhone: tx.customerPhone,
      customerName: tx.customerName,
      description: params.description,
      correlationId: params.correlationId,
      testOutcome: params.testOutcome,
    });

    await this.store.appendAttempt({
      id: `fpatt_${crypto.randomUUID()}`,
      businessId: params.businessId,
      transactionId: tx.id,
      action: 'INITIATE',
      requestId: params.correlationId,
      httpStatus: providerResult.httpStatus,
      outcome: providerResult.ok ? 'ACCEPTED' : providerResult.retryable ? 'RETRYABLE_ERROR' : 'FAILED',
      errorCode: providerResult.errorCode,
      errorMessage: providerResult.errorMessage,
      createdAtIso: new Date().toISOString(),
    });

    if (providerResult.ok) {
      // NEVER treat HTTP 200/201 initiation as SUCCEEDED. Require authoritative verification.
      const nextStatus =
        params.channel === 'HOSTED_CHECKOUT' || params.channel === 'PAYMENT_LINK'
          ? 'AWAITING_CUSTOMER_ACTION'
          : 'INITIATED';
      assertFimiPayTransition(tx.status, nextStatus);
      tx.status = nextStatus;
      tx.providerReference = providerResult.providerReference;
      tx.rawProviderStatus = providerResult.rawStatus;
      tx.checkoutUrl = providerResult.checkoutUrl;
      tx.feeMinor = providerResult.feeMinor ?? 0;
    } else if (!providerResult.retryable) {
      assertFimiPayTransition(tx.status, 'FAILED');
      tx.status = 'FAILED';
      tx.failureReason = providerResult.errorMessage || providerResult.errorCode || 'Initiation rejected';
    } else {
      tx.failureReason = providerResult.errorMessage || 'Temporary provider error; awaiting retry/verification';
    }

    tx.updatedAtIso = new Date().toISOString();
    await this.store.saveTransaction(tx);
    await this.logAudit({
      businessId: params.businessId,
      actorUid: params.actorUid,
      actorRole: params.actorRole,
      action: 'PAYMENT_INITIATED',
      entityType: 'TRANSACTION',
      entityId: tx.id,
      summary: `Initiated ${tx.channel} ${tx.currency} ${tx.amountMinor} -> status=${tx.status}`,
      correlationId: params.correlationId,
    });
    return tx;
  }

  async verifyTransactionStatus(params: {
    businessId: string;
    txId: string;
    actorUid: string;
    actorRole: string;
    correlationId: string;
  }): Promise<FimiPayTransactionRecord> {
    const tx = await this.store.getTransaction(params.businessId, params.txId);
    if (!tx) {
      throw new Error('Transaction not found.');
    }
    const cfg = await this.store.getConfig(params.businessId);
    const secretKey = this.resolveSecretKey(params.businessId, cfg);
    const referenceToQuery = tx.providerReference || tx.internalReference;

    const result = await this.client.checkPaymentStatus({
      secretKey,
      environment: tx.environment,
      reference: referenceToQuery,
      correlationId: params.correlationId,
    });

    await this.store.appendAttempt({
      id: `fpatt_${crypto.randomUUID()}`,
      businessId: params.businessId,
      transactionId: tx.id,
      action: 'VERIFY_STATUS',
      requestId: params.correlationId,
      httpStatus: result.httpStatus,
      outcome: result.ok ? 'SUCCEEDED' : result.retryable ? 'RETRYABLE_ERROR' : 'FAILED',
      errorCode: result.errorCode,
      errorMessage: result.errorMessage,
      createdAtIso: new Date().toISOString(),
    });

    if (result.ok) {
      const mapped = mapProviderStatusToInternal(result.rawStatus);
      tx.rawProviderStatus = result.rawStatus;
      tx.providerReference = result.providerReference || tx.providerReference;
      if (result.feeMinor !== null) {
        tx.feeMinor = result.feeMinor;
      }
      if (canTransitionFimiPayStatus(tx.status, mapped)) {
        tx.status = mapped;
        if (mapped === 'SUCCEEDED') {
          tx.verifiedAtIso = new Date().toISOString();
          tx.failureReason = null;
        }
      } else {
        tx.status = 'REQUIRES_REVIEW';
        tx.failureReason = `Unexpected transition ${tx.status} -> ${mapped} from provider status '${result.rawStatus ?? ''}'.`;
      }
      tx.updatedAtIso = new Date().toISOString();
      await this.store.saveTransaction(tx);
    }

    await this.logAudit({
      businessId: params.businessId,
      actorUid: params.actorUid,
      actorRole: params.actorRole,
      action: 'PAYMENT_VERIFIED',
      entityType: 'TRANSACTION',
      entityId: tx.id,
      summary: `Verified status=${tx.status} (raw=${result.rawStatus ?? 'none'})`,
      correlationId: params.correlationId,
    });
    return tx;
  }

  async processWebhook(params: {
    businessId: string;
    rawBody: Buffer;
    signatureHeader: string | undefined;
    timestampHeader: string | undefined;
    correlationId: string;
  }): Promise<{ accepted: boolean; status: string; reason?: string }> {
    const cfg = await this.store.getConfig(params.businessId);
    const webhookSecret = this.resolveWebhookSecret(params.businessId, cfg);

    const verification = verifyFimiPayWebhookSignature({
      rawBody: params.rawBody,
      signatureHeader: params.signatureHeader,
      timestampHeader: params.timestampHeader,
      webhookSecret,
      toleranceSeconds: this.env.fimiPay.webhookToleranceSeconds,
    });

    let payload: Record<string, unknown> = {};
    try {
      payload = JSON.parse(params.rawBody.toString('utf8')) as Record<string, unknown>;
    } catch {
      return { accepted: false, status: 'REJECTED_INVALID_JSON', reason: 'Malformed JSON body.' };
    }
    const eventId = String(payload.event_id ?? payload.id ?? verification.payloadHash.slice(0, 24)).trim();
    const eventType = String(payload.event ?? payload.type ?? 'payment.updated').trim();
    const dataObj =
      typeof payload.data === 'object' && payload.data !== null
        ? (payload.data as Record<string, unknown>)
        : payload;
    const providerRef = String(dataObj.reference ?? dataObj.order_id ?? dataObj.transaction_id ?? '').trim() || null;

    if (!verification.valid) {
      await this.store.saveWebhookEvent({
        id: `fpwh_${crypto.randomUUID()}`,
        businessId: params.businessId,
        providerEventId: `${eventId}:bad:${Date.now()}`,
        providerReference: providerRef,
        eventType,
        signatureValid: false,
        processedStatus: 'REJECTED_SIGNATURE',
        payloadHash: verification.payloadHash,
        receivedAtIso: new Date().toISOString(),
      });
      return { accepted: false, status: 'REJECTED_SIGNATURE', reason: verification.reason };
    }

    if (await this.store.hasWebhookEvent(params.businessId, eventId)) {
      return { accepted: true, status: 'DUPLICATE_IGNORED' };
    }

    const tx = providerRef
      ? await this.store.findTransactionByReference(params.businessId, providerRef)
      : null;

    if (!tx) {
      await this.store.saveWebhookEvent({
        id: `fpwh_${crypto.randomUUID()}`,
        businessId: params.businessId,
        providerEventId: eventId,
        providerReference: providerRef,
        eventType,
        signatureValid: true,
        processedStatus: 'REQUIRES_REVIEW',
        payloadHash: verification.payloadHash,
        receivedAtIso: new Date().toISOString(),
      });
      return { accepted: true, status: 'REQUIRES_REVIEW', reason: 'No matching transaction found.' };
    }

    const webhookAmount = typeof dataObj.amount === 'number' ? dataObj.amount : null;
    const webhookCurrency = typeof dataObj.currency === 'string' ? dataObj.currency : null;
    const match = validateWebhookEconomicMatch({
      expectedAmountMinor: tx.amountMinor,
      expectedCurrency: tx.currency,
      webhookAmountMinor: webhookAmount,
      webhookCurrency,
    });
    if (!match.ok) {
      tx.status = 'REQUIRES_REVIEW';
      tx.failureReason = match.reason ?? 'Webhook economic mismatch';
      tx.updatedAtIso = new Date().toISOString();
      await this.store.saveTransaction(tx);
      await this.store.saveWebhookEvent({
        id: `fpwh_${crypto.randomUUID()}`,
        businessId: params.businessId,
        providerEventId: eventId,
        providerReference: providerRef,
        eventType,
        signatureValid: true,
        processedStatus: 'REJECTED_MISMATCH',
        payloadHash: verification.payloadHash,
        receivedAtIso: new Date().toISOString(),
      });
      return { accepted: false, status: 'REJECTED_MISMATCH', reason: match.reason };
    }

    await this.store.saveWebhookEvent({
      id: `fpwh_${crypto.randomUUID()}`,
      businessId: params.businessId,
      providerEventId: eventId,
      providerReference: providerRef,
      eventType,
      signatureValid: true,
      processedStatus: 'PROCESSED',
      payloadHash: verification.payloadHash,
      receivedAtIso: new Date().toISOString(),
    });

    // Always verify authoritatively before trusting a webhook to mark SUCCEEDED.
    await this.verifyTransactionStatus({
      businessId: params.businessId,
      txId: tx.id,
      actorUid: 'system:webhook',
      actorRole: 'SYSTEM',
      correlationId: params.correlationId,
    });

    return { accepted: true, status: 'PROCESSED' };
  }

  async requestRefund(params: {
    businessId: string;
    txId: string;
    amountMinor: number;
    reason: string;
    actorUid: string;
    actorRole: string;
    correlationId: string;
  }): Promise<FimiPayRefundRecord> {
    const tx = await this.store.getTransaction(params.businessId, params.txId);
    if (!tx) throw new Error('Transaction not found.');
    if (tx.status !== 'SUCCEEDED' && tx.status !== 'PARTIALLY_REFUNDED') {
      throw new Error('Only SUCCEEDED or PARTIALLY_REFUNDED transactions can be refunded.');
    }
    validateRefundWithinRemaining(tx.amountMinor, tx.refundedMinor, params.amountMinor);

    const cfg = await this.store.getConfig(params.businessId);
    const mode = cfg?.capabilities.refundEnabled ? 'API' : 'MANUAL_EVIDENCE';
    const nowIso = new Date().toISOString();
    const refund: FimiPayRefundRecord = {
      id: `fpref_${crypto.randomUUID()}`,
      businessId: params.businessId,
      transactionId: tx.id,
      amountMinor: params.amountMinor,
      currency: tx.currency,
      reason: params.reason.trim(),
      mode,
      status: 'REQUESTED',
      evidenceReference: null,
      providerRefundReference: null,
      requestedByUid: params.actorUid,
      approvedByUid: null,
      createdAtIso: nowIso,
      updatedAtIso: nowIso,
    };
    await this.store.saveRefund(refund);
    await this.logAudit({
      businessId: params.businessId,
      actorUid: params.actorUid,
      actorRole: params.actorRole,
      action: 'REFUND_REQUESTED',
      entityType: 'REFUND',
      entityId: refund.id,
      summary: `Requested ${refund.mode} refund ${refund.currency} ${refund.amountMinor}`,
      correlationId: params.correlationId,
    });
    return refund;
  }

  async approveRefund(params: {
    businessId: string;
    refundId: string;
    evidenceReference?: string | null;
    actorUid: string;
    actorRole: string;
    correlationId: string;
  }): Promise<FimiPayRefundRecord> {
    const refund = await this.store.getRefund(params.businessId, params.refundId);
    if (!refund) throw new Error('Refund request not found.');
    if (refund.status !== 'REQUESTED') throw new Error(`Refund is already ${refund.status}.`);

    const tx = await this.store.getTransaction(params.businessId, refund.transactionId);
    if (!tx) throw new Error('Parent transaction not found.');
    validateRefundWithinRemaining(tx.amountMinor, tx.refundedMinor, refund.amountMinor);

    const cfg = await this.store.getConfig(params.businessId);
    if (refund.mode === 'API') {
      const secretKey = this.resolveSecretKey(params.businessId, cfg);
      const apiRes = await this.client.requestRefund({
        secretKey,
        environment: tx.environment,
        reference: tx.providerReference || tx.internalReference,
        amountMinor: refund.amountMinor,
        reason: refund.reason,
        idempotencyKey: `refund-${refund.id}`,
        correlationId: params.correlationId,
      });
      if (!apiRes.ok) {
        refund.status = 'FAILED';
        refund.updatedAtIso = new Date().toISOString();
        await this.store.saveRefund(refund);
        throw new Error(apiRes.errorMessage || 'Provider refund failed.');
      }
      refund.providerRefundReference = apiRes.providerReference;
    } else {
      if (!params.evidenceReference || !params.evidenceReference.trim()) {
        throw new Error('Evidence reference is required for manual refunds.');
      }
      refund.evidenceReference = params.evidenceReference.trim();
    }

    refund.status = 'COMPLETED';
    refund.approvedByUid = params.actorUid;
    refund.updatedAtIso = new Date().toISOString();
    await this.store.saveRefund(refund);

    tx.refundedMinor += refund.amountMinor;
    tx.status = tx.refundedMinor >= tx.amountMinor ? 'REFUNDED' : 'PARTIALLY_REFUNDED';
    tx.updatedAtIso = new Date().toISOString();
    await this.store.saveTransaction(tx);

    await this.logAudit({
      businessId: params.businessId,
      actorUid: params.actorUid,
      actorRole: params.actorRole,
      action: 'REFUND_APPROVED',
      entityType: 'REFUND',
      entityId: refund.id,
      summary: `Approved refund ${refund.currency} ${refund.amountMinor}; parent status=${tx.status}`,
      correlationId: params.correlationId,
    });
    return refund;
  }

  async recordSettlement(params: {
    businessId: string;
    settlementReference: string;
    grossAmountMinor: number;
    feesMinor: number;
    currency: string;
    bankAccountHint?: string | null;
    actorUid: string;
    actorRole: string;
    correlationId: string;
  }): Promise<FimiPaySettlementRecord> {
    validatePositiveMinorAmount(params.grossAmountMinor);
    if (params.feesMinor < 0 || params.feesMinor > params.grossAmountMinor) {
      throw new Error('Invalid settlement fees amount.');
    }
    const nowIso = new Date().toISOString();
    const record: FimiPaySettlementRecord = {
      id: `fpset_${crypto.randomUUID()}`,
      businessId: params.businessId,
      settlementReference: params.settlementReference.trim(),
      grossAmountMinor: params.grossAmountMinor,
      feesMinor: params.feesMinor,
      netAmountMinor: params.grossAmountMinor - params.feesMinor,
      currency: params.currency.trim().toUpperCase(),
      status: 'SETTLED',
      bankAccountHint: params.bankAccountHint?.trim() || null,
      settledAtIso: nowIso,
      recordedByUid: params.actorUid,
      createdAtIso: nowIso,
    };
    await this.store.saveSettlement(record);
    await this.logAudit({
      businessId: params.businessId,
      actorUid: params.actorUid,
      actorRole: params.actorRole,
      action: 'SETTLEMENT_RECORDED',
      entityType: 'SETTLEMENT',
      entityId: record.id,
      summary: `Recorded settlement ${record.settlementReference} net=${record.currency} ${record.netAmountMinor}`,
      correlationId: params.correlationId,
    });
    return record;
  }

  async getReconciliationSummary(businessId: string) {
    const [txs, settlements, refunds] = await Promise.all([
      this.store.listTransactions(businessId, 500),
      this.store.listSettlements(businessId, 200),
      this.store.listRefunds(businessId),
    ]);
    const collectedMinor = txs
      .filter((t) => t.status === 'SUCCEEDED' || t.status === 'PARTIALLY_REFUNDED' || t.status === 'REFUNDED')
      .reduce((acc, t) => acc + t.amountMinor, 0);
    const feesMinor = txs.reduce((acc, t) => acc + t.feeMinor, 0);
    const refundedMinor = refunds
      .filter((r) => r.status === 'COMPLETED')
      .reduce((acc, r) => acc + r.amountMinor, 0);
    const settledGrossMinor = settlements
      .filter((s) => s.status === 'SETTLED')
      .reduce((acc, s) => acc + s.grossAmountMinor, 0);
    const clearingBalanceMinor = collectedMinor - feesMinor - refundedMinor - settledGrossMinor;

    return {
      collectedMinor,
      feesMinor,
      refundedMinor,
      settledGrossMinor,
      clearingBalanceMinor,
      pendingCount: txs.filter((t) => t.status === 'PENDING_INITIATION' || t.status === 'INITIATED' || t.status === 'AWAITING_CUSTOMER_ACTION' || t.status === 'PROCESSING').length,
      reviewCount: txs.filter((t) => t.status === 'REQUIRES_REVIEW').length,
    };
  }

  listTransactions(businessId: string, limit = 100) {
    return this.store.listTransactions(businessId, limit);
  }

  listRefunds(businessId: string, txId?: string) {
    return this.store.listRefunds(businessId, txId);
  }

  listSettlements(businessId: string, limit = 100) {
    return this.store.listSettlements(businessId, limit);
  }

  listAuditLogs(businessId: string, limit = 100) {
    return this.store.listAuditLogs(businessId, limit);
  }
}

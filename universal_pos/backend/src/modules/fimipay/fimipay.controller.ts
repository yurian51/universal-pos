import crypto from 'node:crypto';
import type { Request, Response } from 'express';
import type { BusinessAuthorizationProvider, PaymentPermission } from '../../auth/businessAuthorization';
import type { AuthenticatedRequest } from '../../auth/firebaseAuthMiddleware';
import type { AppEnvironment } from '../../config/environment';
import { FimiPayService } from './fimipay.service';

interface RawBodyRequest extends Request {
  rawBody?: Buffer;
}

export class FimiPayController {
  constructor(
    private readonly env: AppEnvironment,
    private readonly service: FimiPayService,
    private readonly authz: BusinessAuthorizationProvider,
  ) {}

  private correlationId(req: Request): string {
    return String(req.header('X-Correlation-Id') || crypto.randomUUID()).slice(0, 96);
  }

  private async authorize(req: Request, res: Response, permission: PaymentPermission) {
    const authReq = req as AuthenticatedRequest;
    const businessId = String(req.header('X-Business-Id') || req.query.businessId || '').trim();
    if (!businessId) {
      res.status(400).json({ error: 'Missing X-Business-Id header.' });
      return null;
    }
    const decision = await this.authz.authorize({
      uid: authReq.principal?.uid || '',
      businessId,
      requiredPermission: permission,
      isPlatformAdmin: Boolean(authReq.principal?.isPlatformAdmin),
    });
    if (!decision.allowed) {
      res.status(403).json({ error: decision.reason || 'Forbidden.' });
      return null;
    }
    return {
      businessId,
      uid: authReq.principal?.uid || '',
      role: decision.role,
      branchId: decision.branchId,
      correlationId: this.correlationId(req),
    };
  }

  getConfig = async (req: Request, res: Response) => {
    const ctx = await this.authorize(req, res, 'FIMIPAY_VIEW');
    if (!ctx) return;
    res.json(await this.service.getPublicConfig(ctx.businessId));
  };

  saveConfig = async (req: Request, res: Response) => {
    const ctx = await this.authorize(req, res, 'FIMIPAY_MANAGE_SETTINGS');
    if (!ctx) return;
    const body = (req.body || {}) as Record<string, unknown>;
    const result = await this.service.saveConfig({
      businessId: ctx.businessId,
      actorUid: ctx.uid,
      actorRole: ctx.role,
      correlationId: ctx.correlationId,
      enabled: Boolean(body.enabled),
      environment: body.environment === 'production' ? 'production' : 'sandbox',
      merchantDisplayName: String(body.merchantDisplayName || ''),
      defaultCurrency: String(body.defaultCurrency || 'TZS'),
      publicId: typeof body.publicId === 'string' ? body.publicId : undefined,
      secretKey: typeof body.secretKey === 'string' ? body.secretKey : undefined,
      webhookSecret: typeof body.webhookSecret === 'string' ? body.webhookSecret : undefined,
      capabilities: typeof body.capabilities === 'object' && body.capabilities !== null
        ? (body.capabilities as Record<string, boolean>)
        : undefined,
    });
    res.json(result);
  };

  testConnection = async (req: Request, res: Response) => {
    const ctx = await this.authorize(req, res, 'FIMIPAY_MANAGE_SETTINGS');
    if (!ctx) return;
    res.json(await this.service.testConnection({
      businessId: ctx.businessId,
      actorUid: ctx.uid,
      actorRole: ctx.role,
      correlationId: ctx.correlationId,
    }));
  };

  initiatePayment = async (req: Request, res: Response) => {
    const ctx = await this.authorize(req, res, 'FIMIPAY_INITIATE_PAYMENT');
    if (!ctx) return;
    const body = (req.body || {}) as Record<string, unknown>;
    const idempotencyKey = String(req.header('Idempotency-Key') || body.idempotencyKey || '').trim();
    const tx = await this.service.initiatePayment({
      businessId: ctx.businessId,
      branchId: String(body.branchId || ctx.branchId || 'main'),
      actorUid: ctx.uid,
      actorRole: ctx.role,
      correlationId: ctx.correlationId,
      idempotencyKey,
      purpose: (body.purpose as 'SALE_PAYMENT') || 'SALE_PAYMENT',
      saleId: body.saleId ? String(body.saleId) : null,
      customerId: body.customerId ? String(body.customerId) : null,
      invoiceId: body.invoiceId ? String(body.invoiceId) : null,
      channel: (body.channel as 'MPESA') || 'HOSTED_CHECKOUT',
      amountMinor: Number(body.amountMinor),
      currency: String(body.currency || 'TZS'),
      customerPhone: body.customerPhone ? String(body.customerPhone) : null,
      customerName: body.customerName ? String(body.customerName) : null,
      description: String(body.description || 'Universal POS payment'),
      testOutcome: body.testOutcome === 'success' || body.testOutcome === 'failed' || body.testOutcome === 'pending'
        ? body.testOutcome
        : undefined,
    });
    res.status(201).json(tx);
  };

  verifyTransaction = async (req: Request, res: Response) => {
    const ctx = await this.authorize(req, res, 'FIMIPAY_VERIFY_TRANSACTION');
    if (!ctx) return;
    const txId = String(req.params.txId || '');
    res.json(await this.service.verifyTransactionStatus({
      businessId: ctx.businessId,
      txId,
      actorUid: ctx.uid,
      actorRole: ctx.role,
      correlationId: ctx.correlationId,
    }));
  };

  listTransactions = async (req: Request, res: Response) => {
    const ctx = await this.authorize(req, res, 'FIMIPAY_VIEW');
    if (!ctx) return;
    res.json({ items: await this.service.listTransactions(ctx.businessId) });
  };

  requestRefund = async (req: Request, res: Response) => {
    const ctx = await this.authorize(req, res, 'FIMIPAY_REQUEST_REFUND');
    if (!ctx) return;
    const body = (req.body || {}) as Record<string, unknown>;
    res.status(201).json(await this.service.requestRefund({
      businessId: ctx.businessId,
      txId: String(req.params.txId || ''),
      amountMinor: Number(body.amountMinor),
      reason: String(body.reason || 'Customer refund'),
      actorUid: ctx.uid,
      actorRole: ctx.role,
      correlationId: ctx.correlationId,
    }));
  };

  approveRefund = async (req: Request, res: Response) => {
    const ctx = await this.authorize(req, res, 'FIMIPAY_APPROVE_REFUND');
    if (!ctx) return;
    const body = (req.body || {}) as Record<string, unknown>;
    res.json(await this.service.approveRefund({
      businessId: ctx.businessId,
      refundId: String(req.params.refundId || ''),
      evidenceReference: body.evidenceReference ? String(body.evidenceReference) : null,
      actorUid: ctx.uid,
      actorRole: ctx.role,
      correlationId: ctx.correlationId,
    }));
  };

  recordSettlement = async (req: Request, res: Response) => {
    const ctx = await this.authorize(req, res, 'FIMIPAY_MANAGE_SETTLEMENTS');
    if (!ctx) return;
    const body = (req.body || {}) as Record<string, unknown>;
    res.status(201).json(await this.service.recordSettlement({
      businessId: ctx.businessId,
      settlementReference: String(body.settlementReference || ''),
      grossAmountMinor: Number(body.grossAmountMinor),
      feesMinor: Number(body.feesMinor || 0),
      currency: String(body.currency || 'TZS'),
      bankAccountHint: body.bankAccountHint ? String(body.bankAccountHint) : null,
      actorUid: ctx.uid,
      actorRole: ctx.role,
      correlationId: ctx.correlationId,
    }));
  };

  getReconciliation = async (req: Request, res: Response) => {
    const ctx = await this.authorize(req, res, 'FIMIPAY_VIEW');
    if (!ctx) return;
    res.json(await this.service.getReconciliationSummary(ctx.businessId));
  };

  listAuditLogs = async (req: Request, res: Response) => {
    const ctx = await this.authorize(req, res, 'FIMIPAY_EXPORT_AUDIT');
    if (!ctx) return;
    res.json({ items: await this.service.listAuditLogs(ctx.businessId) });
  };

  handleWebhook = async (req: RawBodyRequest, res: Response) => {
    const businessId = String(req.params.businessId || '').trim();
    if (!businessId || !/^[a-zA-Z0-9_\-]{1,128}$/.test(businessId)) {
      res.status(400).json({ error: 'Invalid businessId.' });
      return;
    }
    const rawBody = req.rawBody ?? Buffer.from(JSON.stringify(req.body || {}), 'utf8');
    const result = await this.service.processWebhook({
      businessId,
      rawBody,
      signatureHeader: req.header(this.env.fimiPay.webhookSignatureHeader),
      timestampHeader: req.header(this.env.fimiPay.webhookTimestampHeader),
      correlationId: this.correlationId(req),
    });
    res.status(result.accepted ? 200 : 401).json(result);
  };
}

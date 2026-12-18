import type { NextFunction, Response } from 'express';
import type { BusinessAuthorizationProvider, SmsPermission } from '../../auth/businessAuthorization';
import type { AuthenticatedRequest } from '../../auth/firebaseAuthMiddleware';
import { SmsService } from './sms.service';

export class SmsController {
  constructor(
    private readonly smsService: SmsService,
    private readonly authz: BusinessAuthorizationProvider,
  ) {}

  private extractBusinessId(req: AuthenticatedRequest): string {
    return String(req.headers['x-business-id'] || req.body?.businessId || req.query?.businessId || '').trim();
  }

  private async authorizeTenant(
    req: AuthenticatedRequest,
    res: Response,
    permission: SmsPermission,
  ): Promise<{ businessId: string; uid: string } | null> {
    const uid = req.principal?.uid || '';
    const businessId = this.extractBusinessId(req);
    if (!businessId) {
      res.status(400).json({
        success: false,
        error: { code: 'missing_business_id', message: 'X-Business-Id header or businessId parameter is required.' },
      });
      return null;
    }
    const decision = await this.authz.authorize({
      uid,
      businessId,
      requiredPermission: permission,
      isPlatformAdmin: Boolean(req.principal?.isPlatformAdmin),
    });
    if (!decision.allowed) {
      res.status(403).json({
        success: false,
        error: { code: 'forbidden', message: decision.reason || 'Insufficient SMS permissions for this business.' },
      });
      return null;
    }
    return { businessId, uid };
  }

  getSettings = async (req: AuthenticatedRequest, res: Response, next: NextFunction): Promise<void> => {
    try {
      const ctx = await this.authorizeTenant(req, res, 'SMS_VIEW');
      if (!ctx) return;
      const settings = await this.smsService.getSettings(ctx.businessId);
      res.json({ success: true, data: settings });
    } catch (err) {
      next(err);
    }
  };

  connect = async (req: AuthenticatedRequest, res: Response, next: NextFunction): Promise<void> => {
    try {
      const ctx = await this.authorizeTenant(req, res, 'SMS_MANAGE_SETTINGS');
      if (!ctx) return;
      const result = await this.smsService.connectBusiness({
        businessId: ctx.businessId,
        actorUid: ctx.uid,
        apiKey: typeof req.body?.apiKey === 'string' ? req.body.apiKey : undefined,
        usePlatformFallbackKey: typeof req.body?.usePlatformFallbackKey === 'boolean' ? req.body.usePlatformFallbackKey : undefined,
        defaultSenderId: typeof req.body?.defaultSenderId === 'string' ? req.body.defaultSenderId : undefined,
        lowCreditAlertThreshold: typeof req.body?.lowCreditAlertThreshold === 'number' ? req.body.lowCreditAlertThreshold : undefined,
        quietHoursEnabled: typeof req.body?.quietHoursEnabled === 'boolean' ? req.body.quietHoursEnabled : undefined,
        quietStartHour: typeof req.body?.quietStartHour === 'number' ? req.body.quietStartHour : undefined,
        quietEndHour: typeof req.body?.quietEndHour === 'number' ? req.body.quietEndHour : undefined,
      });
      res.json({ success: true, data: result });
    } catch (err) {
      next(err);
    }
  };

  updateSettings = async (req: AuthenticatedRequest, res: Response, next: NextFunction): Promise<void> => {
    try {
      const ctx = await this.authorizeTenant(req, res, 'SMS_MANAGE_SETTINGS');
      if (!ctx) return;
      const updated = await this.smsService.updateSettings({
        businessId: ctx.businessId,
        actorUid: ctx.uid,
        defaultSenderId: typeof req.body?.defaultSenderId === 'string' ? req.body.defaultSenderId : undefined,
        lowCreditAlertThreshold: typeof req.body?.lowCreditAlertThreshold === 'number' ? req.body.lowCreditAlertThreshold : undefined,
        quietHoursEnabled: typeof req.body?.quietHoursEnabled === 'boolean' ? req.body.quietHoursEnabled : undefined,
        quietStartHour: typeof req.body?.quietStartHour === 'number' ? req.body.quietStartHour : undefined,
        quietEndHour: typeof req.body?.quietEndHour === 'number' ? req.body.quietEndHour : undefined,
      });
      res.json({ success: true, data: updated });
    } catch (err) {
      next(err);
    }
  };

  disconnect = async (req: AuthenticatedRequest, res: Response, next: NextFunction): Promise<void> => {
    try {
      const ctx = await this.authorizeTenant(req, res, 'SMS_MANAGE_SETTINGS');
      if (!ctx) return;
      const settings = await this.smsService.disconnectBusiness(ctx.businessId, ctx.uid);
      res.json({ success: true, data: settings });
    } catch (err) {
      next(err);
    }
  };

  getBalance = async (req: AuthenticatedRequest, res: Response, next: NextFunction): Promise<void> => {
    try {
      const ctx = await this.authorizeTenant(req, res, 'SMS_VIEW');
      if (!ctx) return;
      const data = await this.smsService.getBalance(ctx.businessId);
      res.json({ success: true, data });
    } catch (err) {
      next(err);
    }
  };

  getSenderIds = async (req: AuthenticatedRequest, res: Response, next: NextFunction): Promise<void> => {
    try {
      const ctx = await this.authorizeTenant(req, res, 'SMS_VIEW');
      if (!ctx) return;
      const data = await this.smsService.getSenderIds(ctx.businessId);
      res.json({ success: true, data });
    } catch (err) {
      next(err);
    }
  };

  send = async (req: AuthenticatedRequest, res: Response, next: NextFunction): Promise<void> => {
    try {
      const ctx = await this.authorizeTenant(req, res, 'SMS_SEND');
      if (!ctx) return;
      const idempotencyHeader = String(req.headers['idempotency-key'] || '').trim();
      const result = await this.smsService.sendSingleSms({
        businessId: ctx.businessId,
        branchId: typeof req.body?.branchId === 'string' ? req.body.branchId : '',
        actorUid: ctx.uid,
        actorName: typeof req.body?.actorName === 'string' ? req.body.actorName : '',
        to: String(req.body?.to || ''),
        message: String(req.body?.message || ''),
        senderId: typeof req.body?.senderId === 'string' ? req.body.senderId : undefined,
        reference: typeof req.body?.reference === 'string' && req.body.reference.trim() ? req.body.reference : idempotencyHeader || undefined,
        category: req.body?.category,
        messageType: req.body?.messageType,
        vars: typeof req.body?.vars === 'object' && req.body.vars !== null ? req.body.vars : undefined,
        customerId: typeof req.body?.customerId === 'string' ? req.body.customerId : undefined,
        customerName: typeof req.body?.customerName === 'string' ? req.body.customerName : undefined,
        sourceEntityType: typeof req.body?.sourceEntityType === 'string' ? req.body.sourceEntityType : undefined,
        sourceEntityId: typeof req.body?.sourceEntityId === 'string' ? req.body.sourceEntityId : undefined,
      });
      res.status(result.duplicateReplay ? 200 : 201).json({ success: true, duplicate: result.duplicateReplay, data: result });
    } catch (err) {
      next(err);
    }
  };

  sendBulk = async (req: AuthenticatedRequest, res: Response, next: NextFunction): Promise<void> => {
    try {
      const ctx = await this.authorizeTenant(req, res, 'SMS_SEND_BULK');
      if (!ctx) return;
      const result = await this.smsService.sendBulkSms({
        businessId: ctx.businessId,
        branchId: typeof req.body?.branchId === 'string' ? req.body.branchId : '',
        actorUid: ctx.uid,
        actorName: typeof req.body?.actorName === 'string' ? req.body.actorName : '',
        senderId: typeof req.body?.senderId === 'string' ? req.body.senderId : undefined,
        reference: typeof req.body?.reference === 'string' ? req.body.reference : undefined,
        messageType: req.body?.messageType,
        sharedMessage: typeof req.body?.message === 'string' ? req.body.message : undefined,
        recipients: Array.isArray(req.body?.recipients) ? req.body.recipients : undefined,
        messages: Array.isArray(req.body?.messages) ? req.body.messages : undefined,
      });
      res.status(result.duplicate ? 200 : 201).json({ success: true, duplicate: result.duplicate, data: result });
    } catch (err) {
      next(err);
    }
  };

  getHistory = async (req: AuthenticatedRequest, res: Response, next: NextFunction): Promise<void> => {
    try {
      const ctx = await this.authorizeTenant(req, res, 'SMS_VIEW');
      if (!ctx) return;
      const records = await this.smsService.listHistory(ctx.businessId, {
        status: typeof req.query.status === 'string' ? req.query.status : undefined,
        category: typeof req.query.category === 'string' ? req.query.category : undefined,
        customerId: typeof req.query.customerId === 'string' ? req.query.customerId : undefined,
        branchId: typeof req.query.branchId === 'string' ? req.query.branchId : undefined,
        reference: typeof req.query.reference === 'string' ? req.query.reference : undefined,
        limit: req.query.limit ? Number(req.query.limit) : 100,
      });
      res.json({ success: true, data: records });
    } catch (err) {
      next(err);
    }
  };

  refreshStatus = async (req: AuthenticatedRequest, res: Response, next: NextFunction): Promise<void> => {
    try {
      const ctx = await this.authorizeTenant(req, res, 'SMS_VIEW');
      if (!ctx) return;
      const record = await this.smsService.refreshRecordStatus(ctx.businessId, String(req.params.id || ''));
      res.json({ success: true, data: record });
    } catch (err) {
      next(err);
    }
  };

  getUsage = async (req: AuthenticatedRequest, res: Response, next: NextFunction): Promise<void> => {
    try {
      const ctx = await this.authorizeTenant(req, res, 'SMS_VIEW_REPORTS');
      if (!ctx) return;
      const data = await this.smsService.getUsageAnalytics(ctx.businessId);
      res.json({ success: true, data });
    } catch (err) {
      next(err);
    }
  };

  listTemplates = async (req: AuthenticatedRequest, res: Response, next: NextFunction): Promise<void> => {
    try {
      const ctx = await this.authorizeTenant(req, res, 'SMS_VIEW');
      if (!ctx) return;
      const data = await this.smsService.listTemplates(ctx.businessId, ctx.uid);
      res.json({ success: true, data });
    } catch (err) {
      next(err);
    }
  };

  saveTemplate = async (req: AuthenticatedRequest, res: Response, next: NextFunction): Promise<void> => {
    try {
      const ctx = await this.authorizeTenant(req, res, 'SMS_MANAGE_TEMPLATES');
      if (!ctx) return;
      if (typeof req.body?.code !== 'string' || !req.body.code.trim()) {
        res.status(400).json({ success: false, error: { code: 'invalid_request', message: 'Template code is required.' } });
        return;
      }
      const data = await this.smsService.saveTemplate(ctx.businessId, ctx.uid, req.body);
      res.json({ success: true, data });
    } catch (err) {
      next(err);
    }
  };

  deleteTemplate = async (req: AuthenticatedRequest, res: Response, next: NextFunction): Promise<void> => {
    try {
      const ctx = await this.authorizeTenant(req, res, 'SMS_MANAGE_TEMPLATES');
      if (!ctx) return;
      await this.smsService.deleteTemplate(ctx.businessId, String(req.params.id || ''));
      res.json({ success: true });
    } catch (err) {
      next(err);
    }
  };

  sendOtp = async (req: AuthenticatedRequest, res: Response, next: NextFunction): Promise<void> => {
    try {
      const ctx = await this.authorizeTenant(req, res, 'SMS_SEND');
      if (!ctx) return;
      const data = await this.smsService.sendOtp({
        businessId: ctx.businessId,
        actorUid: ctx.uid,
        to: String(req.body?.to || ''),
        brand: String(req.body?.brand || 'UniversalPOS'),
        purpose: typeof req.body?.purpose === 'string' ? req.body.purpose : 'VERIFICATION',
        length: typeof req.body?.length === 'number' ? req.body.length : undefined,
        expiryMinutes: typeof req.body?.expiryMinutes === 'number' ? req.body.expiryMinutes : undefined,
      });
      res.status(201).json({ success: true, data });
    } catch (err) {
      next(err);
    }
  };

  verifyOtp = async (req: AuthenticatedRequest, res: Response, next: NextFunction): Promise<void> => {
    try {
      const ctx = await this.authorizeTenant(req, res, 'SMS_SEND');
      if (!ctx) return;
      const data = await this.smsService.verifyOtp({
        businessId: ctx.businessId,
        otpId: String(req.body?.otpId || ''),
        code: String(req.body?.code || ''),
      });
      res.json({ success: true, data });
    } catch (err) {
      next(err);
    }
  };

  resellerProxy = async (req: AuthenticatedRequest, res: Response, next: NextFunction): Promise<void> => {
    try {
      const subPath = req.path.replace(/^\/+/, '/');
      const method = req.method.toUpperCase() as 'GET' | 'POST' | 'PATCH' | 'DELETE';
      const result = await this.smsService.resellerProxy(method, subPath, method === 'GET' ? undefined : req.body);
      res.json({ success: true, requestId: result.requestId, data: result.data });
    } catch (err) {
      next(err);
    }
  };
}

import crypto from 'node:crypto';
import type { AppEnvironment } from '../../config/environment';
import { decryptTenantSecret, encryptTenantSecret, maskApiKey } from '../../infrastructure/cryptoVault';
import { logger } from '../../infrastructure/logging';
import { UpesiSmsClient } from './providers/upesi/upesi.client';
import {
  UpesiApiError,
  buildUserSafeProviderErrorMessage,
  mapUpesiProviderStatus,
} from './providers/upesi/upesi.errors';
import { SmsHistoryFilter, SmsStore } from './sms.store';
import { buildDefaultTemplatesForBusiness } from './sms.templates';
import {
  BusinessSmsConfigRecord,
  FINAL_TERMINAL_SMS_STATUSES,
  SmsCategory,
  SmsRecord,
  SmsTemplateRecord,
} from './sms.types';
import { analyzeMessageIntelligence } from './sms.intelligence';
import {
  containsTanzaniaSupportContact,
  extractUnresolvedSmsTemplateVariables,
  calculateSmsParts,
  normalizeTanzaniaPhone,
  renderSmsTemplate,
  validateDateYyyyMmDd,
  validateMessageType,
  validateReference,
  validateSenderId,
} from './sms.validation';

/**
 * retryCount is the number of failed provider submissions already observed.
 * A maximum of three total submissions allows retries after failures 1 and 2 only.
 * SMS_MAX_RETRIES may lower this limit but cannot raise the platform safety cap.
 */
export const MAX_SMS_TOTAL_ATTEMPTS = 3;

export function canRetrySmsSubmission(failedAttempts: number, configuredMaxRetries: number): boolean {
  if (!Number.isInteger(failedAttempts) || failedAttempts < 1) return false;
  const retryLimit = Math.max(0, Math.min(MAX_SMS_TOTAL_ATTEMPTS - 1, configuredMaxRetries));
  return failedAttempts < MAX_SMS_TOTAL_ATTEMPTS && failedAttempts <= retryLimit;
}

export interface SafeSmsSettingsView {
  businessId: string;
  isConnected: boolean;
  keySource: 'BUSINESS_KEY' | 'PLATFORM_FALLBACK' | 'NONE';
  maskedKeyPreview: string;
  usePlatformFallbackKey: boolean;
  platformFallbackAvailable: boolean;
  providerAccountName: string;
  defaultSenderId: string;
  approvedSenderIds: string[];
  lowCreditAlertThreshold: number;
  quietHoursEnabled: boolean;
  quietStartHour: number;
  quietEndHour: number;
  lastKnownCredits: number | null;
  lastBalanceCheckedAtMs: number | null;
  sendingPausedUntilMs: number | null;
  sendingPausedReason: string;
  environment: string;
}

export class SmsService {
  constructor(
    private readonly env: AppEnvironment,
    private readonly store: SmsStore,
    private readonly upesiClient: UpesiSmsClient,
  ) {}

  private toSafeSettingsView(config: BusinessSmsConfigRecord | null, businessId: string): SafeSmsSettingsView {
    const hasBusinessKey = Boolean(config?.encryptedApiKey?.ciphertextB64);
    const usesFallback = Boolean(config?.usePlatformFallbackKey && this.env.upesiApiKey);
    const keySource = hasBusinessKey
      ? 'BUSINESS_KEY'
      : usesFallback
        ? 'PLATFORM_FALLBACK'
        : 'NONE';

    return {
      businessId,
      isConnected: Boolean(config?.isConnected && keySource !== 'NONE'),
      keySource,
      maskedKeyPreview: hasBusinessKey
        ? config?.encryptedApiKey?.maskedPreview || ''
        : usesFallback
          ? maskApiKey(this.env.upesiApiKey)
          : '',
      usePlatformFallbackKey: Boolean(config?.usePlatformFallbackKey),
      platformFallbackAvailable: Boolean(this.env.upesiApiKey),
      providerAccountName: config?.providerAccountName || '',
      defaultSenderId: config?.defaultSenderId || this.env.upesiDefaultSender || '',
      approvedSenderIds: config?.approvedSenderIds || [],
      lowCreditAlertThreshold: config?.lowCreditAlertThreshold ?? 100,
      quietHoursEnabled: config?.quietHoursEnabled ?? true,
      quietStartHour: config?.quietStartHour ?? 21,
      quietEndHour: config?.quietEndHour ?? 7,
      lastKnownCredits: config?.lastKnownCredits ?? null,
      lastBalanceCheckedAtMs: config?.lastBalanceCheckedAtMs ?? null,
      sendingPausedUntilMs: config?.sendingPausedUntilMs ?? null,
      sendingPausedReason: config?.sendingPausedReason || '',
      environment: this.env.upesiEnvironment,
    };
  }

  private resolveApiKey(config: BusinessSmsConfigRecord | null, businessId: string): string | null {
    if (config?.encryptedApiKey?.ciphertextB64) {
      return decryptTenantSecret(config.encryptedApiKey, this.env.appEncryptionKey, businessId);
    }
    if (config?.usePlatformFallbackKey && this.env.upesiApiKey) {
      return this.env.upesiApiKey;
    }
    return null;
  }

  async getSettings(businessId: string): Promise<SafeSmsSettingsView> {
    const config = await this.store.getBusinessConfig(businessId);
    return this.toSafeSettingsView(config, businessId);
  }

  async connectBusiness(params: {
    businessId: string;
    actorUid: string;
    apiKey?: string;
    usePlatformFallbackKey?: boolean;
    defaultSenderId?: string;
    lowCreditAlertThreshold?: number;
    quietHoursEnabled?: boolean;
    quietStartHour?: number;
    quietEndHour?: number;
  }): Promise<{ settings: SafeSmsSettingsView; verifiedLive: boolean; requestId: string }> {
    const existing = await this.store.getBusinessConfig(params.businessId);
    const trimmedInputKey = (params.apiKey || '').trim();
    const useFallback = params.usePlatformFallbackKey ?? existing?.usePlatformFallbackKey ?? false;

    let encryptedEnvelope = existing?.encryptedApiKey ?? null;
    let keyToTest: string | null = null;

    if (trimmedInputKey.length > 0) {
      encryptedEnvelope = encryptTenantSecret(trimmedInputKey, this.env.appEncryptionKey, params.businessId);
      keyToTest = trimmedInputKey;
    } else if (!useFallback && existing?.encryptedApiKey) {
      keyToTest = decryptTenantSecret(existing.encryptedApiKey, this.env.appEncryptionKey, params.businessId);
    } else if (useFallback && this.env.upesiApiKey) {
      encryptedEnvelope = null;
      keyToTest = this.env.upesiApiKey;
    }

    if (!keyToTest) {
      throw new UpesiApiError({
        httpStatus: 422,
        providerCode: 'missing_token',
        message: 'Provide a valid UPESI SMS API key or enable platform-managed SMS.',
      });
    }

    const meRes = await this.upesiClient.getMe(keyToTest);
    const approvedSenders = Array.from(new Set(meRes.data.sender_ids));
    const requestedSender = (params.defaultSenderId || existing?.defaultSenderId || '').trim();
    const validSender = requestedSender ? validateSenderId(requestedSender) : null;
    if (requestedSender && !validSender) {
      throw new UpesiApiError({
        httpStatus: 422,
        providerCode: 'sender_not_approved',
        message: 'Sender ID must be 1..11 alphanumeric/space characters.',
      });
    }
    const resolvedSender =
      validSender && (approvedSenders.length === 0 || approvedSenders.includes(validSender))
        ? validSender
        : approvedSenders[0] || validSender || this.env.upesiDefaultSender || '';

    const nowMs = Date.now();
    const nextConfig: BusinessSmsConfigRecord = {
      businessId: params.businessId,
      isConnected: true,
      usePlatformFallbackKey: trimmedInputKey.length > 0 ? false : useFallback,
      encryptedApiKey: encryptedEnvelope,
      providerAccountId: meRes.data.id || existing?.providerAccountId || '',
      providerAccountName: meRes.data.name || existing?.providerAccountName || '',
      defaultSenderId: resolvedSender,
      approvedSenderIds: approvedSenders,
      lowCreditAlertThreshold: Math.max(0, params.lowCreditAlertThreshold ?? existing?.lowCreditAlertThreshold ?? 100),
      quietHoursEnabled: params.quietHoursEnabled ?? existing?.quietHoursEnabled ?? true,
      quietStartHour: params.quietStartHour ?? existing?.quietStartHour ?? 21,
      quietEndHour: params.quietEndHour ?? existing?.quietEndHour ?? 7,
      lastKnownCredits: meRes.data.credits,
      lastBalanceCheckedAtMs: nowMs,
      sendingPausedUntilMs: existing?.sendingPausedUntilMs ?? null,
      sendingPausedReason: existing?.sendingPausedReason ?? '',
      updatedByUid: params.actorUid,
      updatedAtMs: nowMs,
    };

    await this.store.saveBusinessConfig(nextConfig);
    await this.store.appendAuditLog(
      params.businessId,
      params.actorUid,
      'SMS_CONNECTED',
      `Connected UPESI SMS (${nextConfig.usePlatformFallbackKey ? 'platform fallback' : encryptedEnvelope?.maskedPreview || 'key'}); senders=${approvedSenders.join(',')}`,
    );

    return {
      settings: this.toSafeSettingsView(nextConfig, params.businessId),
      verifiedLive: true,
      requestId: meRes.requestId,
    };
  }

  async updateSettings(params: {
    businessId: string;
    actorUid: string;
    defaultSenderId?: string;
    lowCreditAlertThreshold?: number;
    quietHoursEnabled?: boolean;
    quietStartHour?: number;
    quietEndHour?: number;
  }): Promise<SafeSmsSettingsView> {
    const existing = await this.store.getBusinessConfig(params.businessId);
    const nowMs = Date.now();
    let nextDefaultSender = existing?.defaultSenderId || this.env.upesiDefaultSender || '';
    if (params.defaultSenderId !== undefined) {
      const clean = params.defaultSenderId.trim();
      if (clean && !validateSenderId(clean)) {
        throw new UpesiApiError({
          httpStatus: 422,
          providerCode: 'sender_not_approved',
          message: 'Sender ID must be 1..11 alphanumeric/space characters.',
        });
      }
      nextDefaultSender = clean;
    }

    const updated: BusinessSmsConfigRecord = {
      businessId: params.businessId,
      isConnected: existing?.isConnected ?? false,
      usePlatformFallbackKey: existing?.usePlatformFallbackKey ?? false,
      encryptedApiKey: existing?.encryptedApiKey ?? null,
      providerAccountId: existing?.providerAccountId || '',
      providerAccountName: existing?.providerAccountName || '',
      defaultSenderId: nextDefaultSender,
      approvedSenderIds: existing?.approvedSenderIds || [],
      lowCreditAlertThreshold: Math.max(0, params.lowCreditAlertThreshold ?? existing?.lowCreditAlertThreshold ?? 100),
      quietHoursEnabled: params.quietHoursEnabled ?? existing?.quietHoursEnabled ?? true,
      quietStartHour: Math.max(0, Math.min(23, params.quietStartHour ?? existing?.quietStartHour ?? 21)),
      quietEndHour: Math.max(0, Math.min(23, params.quietEndHour ?? existing?.quietEndHour ?? 7)),
      lastKnownCredits: existing?.lastKnownCredits ?? null,
      lastBalanceCheckedAtMs: existing?.lastBalanceCheckedAtMs ?? null,
      sendingPausedUntilMs: existing?.sendingPausedUntilMs ?? null,
      sendingPausedReason: existing?.sendingPausedReason ?? '',
      updatedByUid: params.actorUid,
      updatedAtMs: nowMs,
    };

    await this.store.saveBusinessConfig(updated);
    await this.store.appendAuditLog(params.businessId, params.actorUid, 'SMS_SETTINGS_UPDATED', `Updated defaultSender=${nextDefaultSender}`);
    return this.toSafeSettingsView(updated, params.businessId);
  }

  async disconnectBusiness(businessId: string, actorUid: string): Promise<SafeSmsSettingsView> {
    const existing = await this.store.getBusinessConfig(businessId);
    const updated: BusinessSmsConfigRecord = {
      businessId,
      isConnected: false,
      usePlatformFallbackKey: false,
      encryptedApiKey: null,
      providerAccountId: '',
      providerAccountName: '',
      defaultSenderId: '',
      approvedSenderIds: [],
      lowCreditAlertThreshold: existing?.lowCreditAlertThreshold ?? 100,
      quietHoursEnabled: existing?.quietHoursEnabled ?? true,
      quietStartHour: existing?.quietStartHour ?? 21,
      quietEndHour: existing?.quietEndHour ?? 7,
      lastKnownCredits: null,
      lastBalanceCheckedAtMs: null,
      sendingPausedUntilMs: null,
      sendingPausedReason: '',
      updatedByUid: actorUid,
      updatedAtMs: Date.now(),
    };
    await this.store.saveBusinessConfig(updated);
    await this.store.appendAuditLog(businessId, actorUid, 'SMS_DISCONNECTED', 'Disconnected UPESI SMS API key');
    return this.toSafeSettingsView(updated, businessId);
  }

  async getBalance(businessId: string): Promise<{ credits: number; requestId: string; checkedAtMs: number }> {
    const config = await this.store.getBusinessConfig(businessId);
    const apiKey = this.resolveApiKey(config, businessId);
    if (!apiKey) {
      throw new UpesiApiError({
        httpStatus: 422,
        providerCode: 'missing_token',
        message: 'UPESI SMS is not connected for this business.',
      });
    }
    const bal = await this.upesiClient.getBalance(apiKey);
    const nowMs = Date.now();
    if (config) {
      await this.store.saveBusinessConfig({
        ...config,
        lastKnownCredits: bal.data.credits,
        lastBalanceCheckedAtMs: nowMs,
        updatedAtMs: nowMs,
      });
    }
    return { credits: bal.data.credits, requestId: bal.requestId, checkedAtMs: nowMs };
  }

  async getSenderIds(businessId: string) {
    const config = await this.store.getBusinessConfig(businessId);
    const apiKey = this.resolveApiKey(config, businessId);
    if (!apiKey) {
      throw new UpesiApiError({
        httpStatus: 422,
        providerCode: 'missing_token',
        message: 'UPESI SMS is not connected for this business.',
      });
    }
    const [meRes, listRes] = await Promise.allSettled([
      this.upesiClient.getMe(apiKey),
      this.upesiClient.getSenderIds(apiKey),
    ]);
    const usable = meRes.status === 'fulfilled' ? meRes.value.data.sender_ids : config?.approvedSenderIds || [];
    const detailed = listRes.status === 'fulfilled' ? listRes.value.senderIds : usable.map((s) => ({ sender_id: s, status: 'approved' }));
    if (config && usable.length > 0) {
      await this.store.saveBusinessConfig({
        ...config,
        approvedSenderIds: usable,
        updatedAtMs: Date.now(),
      });
    }
    return {
      usableSenderIds: usable,
      senderIds: detailed,
      defaultSenderId: config?.defaultSenderId || usable[0] || this.env.upesiDefaultSender || '',
    };
  }

  async sendSingleSms(params: {
    businessId: string;
    branchId?: string;
    actorUid: string;
    actorName?: string;
    to: string;
    message: string;
    senderId?: string;
    reference?: string;
    category?: SmsCategory;
    messageType?: 'transactional' | 'promotional';
    vars?: Record<string, string | number>;
    customerId?: string;
    customerName?: string;
    sourceEntityType?: string;
    sourceEntityId?: string;
  }): Promise<{ record: SmsRecord; duplicateReplay: boolean; balanceAfter?: number }> {
    const reference = validateReference(params.reference) || `upos_${params.businessId}_${crypto.randomUUID()}`;
    const existing = await this.store.getRecordByReference(params.businessId, reference);
    if (existing && existing.status !== 'LOCALLY_QUEUED' && existing.status !== 'AWAITING_RETRY') {
      return { record: existing, duplicateReplay: true };
    }

    const normalizedPhone = normalizeTanzaniaPhone(params.to);
    if (!normalizedPhone) {
      throw new UpesiApiError({
        httpStatus: 422,
        providerCode: 'invalid_phone',
        message: 'Recipient phone number must be valid Tanzania format (255XXXXXXXXX or 07XXXXXXXX).',
      });
    }

    const renderedBody = params.vars ? renderSmsTemplate(params.message, params.vars) : params.message;
    const unresolvedVariables = extractUnresolvedSmsTemplateVariables(renderedBody);
    if (unresolvedVariables.length > 0) {
      throw new UpesiApiError({
        httpStatus: 422,
        providerCode: 'missing_template_variables',
        message: `Message contains unresolved template variables: ${unresolvedVariables.join(', ')}.`,
      });
    }
    const category = params.category || 'TRANSACTIONAL';
    const requiresSupportContact = !['LOW_STOCK_ALERT', 'SECURITY_ALERT', 'INTERNAL_ALERT', 'OTP', 'TEST'].includes(category);
    if (requiresSupportContact && !containsTanzaniaSupportContact(renderedBody)) {
      throw new UpesiApiError({
        httpStatus: 422,
        providerCode: 'missing_support_contact',
        message: 'Customer-facing SMS must include a Tanzanian business support contact number.',
      });
    }
    const metrics = calculateSmsParts(renderedBody);
    if (metrics.charCount === 0) {
      throw new UpesiApiError({
        httpStatus: 422,
        providerCode: 'empty_message',
        message: 'SMS message cannot be empty.',
      });
    }
    if (!metrics.withinLimit) {
      throw new UpesiApiError({
        httpStatus: 422,
        providerCode: 'too_long',
        message: `Message uses ${metrics.parts} ${metrics.encoding} parts; UPESI SMS max is 5 parts.`,
      });
    }
    const intelligence = analyzeMessageIntelligence(renderedBody);
    if (intelligence.hasBlockingRisk) {
      throw new UpesiApiError({
        httpStatus: 422,
        providerCode: 'sensitive_content_blocked',
        message: intelligence.sensitiveFindings.map((f) => f.message).join('; '),
      });
    }

    const config = await this.store.getBusinessConfig(params.businessId);
    const apiKey = this.resolveApiKey(config, params.businessId);
    if (!apiKey) {
      throw new UpesiApiError({
        httpStatus: 422,
        providerCode: 'missing_token',
        message: 'Connect UPESI SMS in Settings before sending SMS.',
      });
    }

    const senderCandidate = (params.senderId || config?.defaultSenderId || config?.approvedSenderIds?.[0] || this.env.upesiDefaultSender || '').trim();
    const validSender = validateSenderId(senderCandidate);
    if (!validSender) {
      throw new UpesiApiError({
        httpStatus: 422,
        providerCode: 'sender_not_approved',
        message: 'A valid approved Sender ID (1..11 alphanumeric chars) is required.',
      });
    }

    const nowMs = Date.now();
    const messageType = validateMessageType(params.messageType);
    const baseRecord: SmsRecord = existing ?? {
      id: `sms_${crypto.randomUUID()}`,
      businessId: params.businessId,
      branchId: params.branchId || '',
      reference,
      providerMessageId: '',
      providerBatchId: '',
      recipientRaw: params.to,
      recipientNormalized: normalizedPhone,
      customerId: params.customerId || '',
      customerName: params.customerName || '',
      senderId: validSender,
      category: params.category || 'TRANSACTIONAL',
      messageType,
      renderedBody,
      encoding: metrics.encoding,
      partsCount: metrics.parts,
      creditsUsed: 0,
      status: 'LOCALLY_QUEUED',
      errorCode: '',
      errorMessage: '',
      requestId: '',
      retryCount: 0,
      nextAttemptAtMs: nowMs,
      createdByUid: params.actorUid,
      createdByName: params.actorName || '',
      sourceEntityType: params.sourceEntityType || '',
      sourceEntityId: params.sourceEntityId || '',
      duplicateReplay: false,
      createdAtMs: nowMs,
      updatedAtMs: nowMs,
      sentAtMs: null,
    };

    if (config?.sendingPausedUntilMs && config.sendingPausedUntilMs > nowMs) {
      const pausedRecord: SmsRecord = {
        ...baseRecord,
        status: 'AWAITING_RETRY',
        errorCode: 'sending_paused',
        errorMessage: 'Provider sending is temporarily paused; queued for automatic retry.',
        nextAttemptAtMs: config.sendingPausedUntilMs,
        updatedAtMs: nowMs,
      };
      await this.store.saveRecord(pausedRecord);
      return { record: pausedRecord, duplicateReplay: false };
    }

    try {
      const res = await this.upesiClient.sendSms(apiKey, {
        to: normalizedPhone,
        message: renderedBody,
        sender_id: validSender,
        reference,
        type: messageType,
      });

      const firstMsg = res.data.messages[0];
      const mappedStatus = firstMsg ? mapUpesiProviderStatus(firstMsg.status) : mapUpesiProviderStatus(res.data.status);
      const updatedRecord: SmsRecord = {
        ...baseRecord,
        providerMessageId: firstMsg?.message_id || '',
        providerBatchId: res.data.batch_id,
        creditsUsed: firstMsg?.credits ?? res.data.credits_deducted,
        partsCount: firstMsg?.parts ?? metrics.parts,
        status: mappedStatus,
        errorCode: '',
        errorMessage: '',
        requestId: res.requestId,
        duplicateReplay: res.duplicate,
        updatedAtMs: Date.now(),
        sentAtMs: Date.now(),
      };
      await this.store.saveRecord(updatedRecord);
      if (config) {
        await this.store.saveBusinessConfig({
          ...config,
          lastKnownCredits: res.data.balance,
          lastBalanceCheckedAtMs: Date.now(),
          sendingPausedUntilMs: null,
          sendingPausedReason: '',
          updatedAtMs: Date.now(),
        });
      }
      return {
        record: updatedRecord,
        duplicateReplay: res.duplicate,
        balanceAfter: res.data.balance,
      };
    } catch (err) {
      if (err instanceof UpesiApiError) {
        const retryCount = baseRecord.retryCount + 1;
        const shouldRetry = err.retryable && canRetrySmsSubmission(retryCount, this.env.smsMaxRetries);
        const backoffMs = err.sendingPaused
          ? 5 * 60 * 1000
          : this.env.smsRetryBaseMs * Math.pow(2, retryCount - 1);

        const failedRecord: SmsRecord = {
          ...baseRecord,
          status: shouldRetry ? 'AWAITING_RETRY' : 'FAILED',
          errorCode: err.providerCode,
          errorMessage: buildUserSafeProviderErrorMessage(err),
          requestId: err.requestId,
          retryCount,
          nextAttemptAtMs: shouldRetry ? Date.now() + backoffMs : 0,
          updatedAtMs: Date.now(),
        };
        await this.store.saveRecord(failedRecord);

        if (err.sendingPaused && config) {
          await this.store.saveBusinessConfig({
            ...config,
            sendingPausedUntilMs: Date.now() + 5 * 60 * 1000,
            sendingPausedReason: err.message,
            updatedAtMs: Date.now(),
          });
        }
        if (err.sendingPaused || err.retryable) {
          return { record: failedRecord, duplicateReplay: false };
        }
      }
      throw err;
    }
  }

  async sendBulkSms(params: {
    businessId: string;
    branchId?: string;
    actorUid: string;
    actorName?: string;
    senderId?: string;
    reference?: string;
    messageType?: 'transactional' | 'promotional';
    sharedMessage?: string;
    recipients?: Array<{ to: string; vars?: Record<string, string | number>; customerId?: string; customerName?: string }>;
    messages?: Array<{ to: string; message: string; reference?: string; customerId?: string; customerName?: string }>;
  }) {
    const config = await this.store.getBusinessConfig(params.businessId);
    const apiKey = this.resolveApiKey(config, params.businessId);
    if (!apiKey) {
      throw new UpesiApiError({
        httpStatus: 422,
        providerCode: 'missing_token',
        message: 'Connect UPESI SMS in Settings before sending bulk SMS.',
      });
    }
    const senderCandidate = (params.senderId || config?.defaultSenderId || config?.approvedSenderIds?.[0] || this.env.upesiDefaultSender || '').trim();
    const validSender = validateSenderId(senderCandidate);
    if (!validSender) {
      throw new UpesiApiError({
        httpStatus: 422,
        providerCode: 'sender_not_approved',
        message: 'A valid approved Sender ID (1..11 alphanumeric chars) is required.',
      });
    }
    const batchReference = validateReference(params.reference) || `bulk_${params.businessId}_${crypto.randomUUID()}`;
    const messageType = validateMessageType(params.messageType);

    if (params.messages && params.messages.length > 0) {
      if (params.messages.length > 1000) {
        throw new UpesiApiError({
          httpStatus: 422,
          providerCode: 'too_many',
          message: 'Personalized bulk message array supports max 1,000 messages per call.',
        });
      }
      const normalizedMessages = params.messages.map((item, idx) => {
        const phone = normalizeTanzaniaPhone(item.to);
        if (!phone) {
          throw new UpesiApiError({
            httpStatus: 422,
            providerCode: 'invalid_phone',
            message: `Invalid Tanzanian phone at index ${idx}: ${item.to}`,
          });
        }
        if (!containsTanzaniaSupportContact(item.message)) {
          throw new UpesiApiError({
            httpStatus: 422,
            providerCode: 'missing_support_contact',
            message: `Bulk message at index ${idx} must include a Tanzanian business support contact number.`,
          });
        }
        const metrics = calculateSmsParts(item.message);
        if (!metrics.withinLimit) {
          throw new UpesiApiError({
            httpStatus: 422,
            providerCode: 'too_long',
            message: `Message at index ${idx} exceeds 5 SMS parts.`,
          });
        }
        return {
          to: phone,
          message: item.message,
          reference: validateReference(item.reference) || `${batchReference}_${idx}`,
          customerId: item.customerId || '',
          customerName: item.customerName || '',
          metrics,
        };
      });

      const providerRes = await this.upesiClient.sendBulk(apiKey, {
        sender_id: validSender,
        reference: batchReference,
        type: messageType,
        messages: normalizedMessages.map((m) => ({ to: m.to, message: m.message, reference: m.reference })),
      });

      const savedRecords: SmsRecord[] = [];
      const nowMs = Date.now();
      for (let i = 0; i < normalizedMessages.length; i++) {
        const item = normalizedMessages[i];
        const resItem = providerRes.data.results?.find((r) => r.index === i);
        const rec: SmsRecord = {
          id: `sms_${crypto.randomUUID()}`,
          businessId: params.businessId,
          branchId: params.branchId || '',
          reference: item.reference,
          providerMessageId: resItem?.message_id || '',
          providerBatchId: providerRes.data.batch_id || batchReference,
          recipientRaw: params.messages[i].to,
          recipientNormalized: item.to,
          customerId: item.customerId,
          customerName: item.customerName,
          senderId: validSender,
          category: 'BULK',
          messageType,
          renderedBody: item.message,
          encoding: item.metrics.encoding,
          partsCount: resItem?.parts ?? item.metrics.parts,
          creditsUsed: resItem?.credits ?? 0,
          status: resItem
            ? resItem.success
              ? mapUpesiProviderStatus(resItem.status || 'queued')
              : resItem.error?.code === 'sending_paused' ||
                  resItem.error?.code === 'rate_limited' ||
                  resItem.error?.code === 'server_error'
                ? 'AWAITING_RETRY'
                : 'FAILED'
            : mapUpesiProviderStatus(providerRes.data.status || 'queued'),
          errorCode: resItem?.error?.code || '',
          errorMessage: resItem?.error?.message || '',
          requestId: providerRes.requestId,
          retryCount: 0,
          nextAttemptAtMs:
            resItem && !resItem.success && resItem.error?.code === 'sending_paused'
              ? nowMs + 5 * 60 * 1000
              : 0,
          createdByUid: params.actorUid,
          createdByName: params.actorName || '',
          sourceEntityType: 'BULK_BATCH',
          sourceEntityId: batchReference,
          duplicateReplay: providerRes.duplicate,
          createdAtMs: nowMs,
          updatedAtMs: nowMs,
          sentAtMs: nowMs,
        };
        await this.store.saveRecord(rec);
        savedRecords.push(rec);
      }

      return {
        batchId: providerRes.data.batch_id || batchReference,
        status: providerRes.data.status || 'queued',
        duplicate: providerRes.duplicate,
        records: savedRecords,
      };
    }

    const templateMsg = (params.sharedMessage || '').trim();
    const recipients = params.recipients || [];
    if (!templateMsg || recipients.length === 0) {
      throw new UpesiApiError({
        httpStatus: 422,
        providerCode: 'no_recipients',
        message: 'Provide sharedMessage and recipients, or personalized messages array.',
      });
    }

    const validRecipients = recipients.map((r, idx) => {
      const phone = normalizeTanzaniaPhone(r.to);
      if (!phone) {
        throw new UpesiApiError({
          httpStatus: 422,
          providerCode: 'invalid_phone',
          message: `Invalid Tanzanian phone at index ${idx}: ${r.to}`,
        });
      }
      const rendered = r.vars ? renderSmsTemplate(templateMsg, r.vars) : templateMsg;
      if (!containsTanzaniaSupportContact(rendered)) {
        throw new UpesiApiError({
          httpStatus: 422,
          providerCode: 'missing_support_contact',
          message: `Rendered bulk message for ${phone} must include the business support contact number.`,
        });
      }
      const metrics = calculateSmsParts(rendered);
      if (!metrics.withinLimit) {
        throw new UpesiApiError({
          httpStatus: 422,
          providerCode: 'too_long',
          message: `Rendered message for ${phone} exceeds 5 parts.`,
        });
      }
      return { ...r, normalized: phone, rendered, metrics };
    });

    const providerRes = await this.upesiClient.sendBulk(apiKey, {
      sender_id: validSender,
      reference: batchReference,
      type: messageType,
      message: templateMsg,
      recipients: validRecipients.map((r) => ({ to: r.normalized, vars: r.vars })),
    });

    const nowMs = Date.now();
    const savedRecords: SmsRecord[] = [];
    for (let i = 0; i < validRecipients.length; i++) {
      const r = validRecipients[i];
      const rec: SmsRecord = {
        id: `sms_${crypto.randomUUID()}`,
        businessId: params.businessId,
        branchId: params.branchId || '',
        reference: `${batchReference}_${i}`,
        providerMessageId: '',
        providerBatchId: providerRes.data.batch_id || batchReference,
        recipientRaw: r.to,
        recipientNormalized: r.normalized,
        customerId: r.customerId || '',
        customerName: r.customerName || '',
        senderId: validSender,
        category: 'BULK',
        messageType,
        renderedBody: r.rendered,
        encoding: r.metrics.encoding,
        partsCount: r.metrics.parts,
        creditsUsed: 0,
        status: mapUpesiProviderStatus(providerRes.data.status || 'queued'),
        errorCode: '',
        errorMessage: '',
        requestId: providerRes.requestId,
        retryCount: 0,
        nextAttemptAtMs: 0,
        createdByUid: params.actorUid,
        createdByName: params.actorName || '',
        sourceEntityType: 'BULK_BATCH',
        sourceEntityId: batchReference,
        duplicateReplay: providerRes.duplicate,
        createdAtMs: nowMs,
        updatedAtMs: nowMs,
        sentAtMs: nowMs,
      };
      await this.store.saveRecord(rec);
      savedRecords.push(rec);
    }

    return {
      batchId: providerRes.data.batch_id || batchReference,
      status: providerRes.data.status || 'queued',
      duplicate: providerRes.duplicate,
      creditsDeducted: providerRes.data.credits_deducted,
      balanceAfter: providerRes.data.balance,
      records: savedRecords,
    };
  }

  async refreshRecordStatus(businessId: string, recordId: string): Promise<SmsRecord> {
    const record = await this.store.getRecordById(businessId, recordId);
    if (!record) {
      throw new UpesiApiError({
        httpStatus: 404,
        providerCode: 'not_found',
        message: 'SMS record not found.',
      });
    }
    if (FINAL_TERMINAL_SMS_STATUSES.has(record.status)) {
      return record;
    }
    const config = await this.store.getBusinessConfig(businessId);
    const apiKey = this.resolveApiKey(config, businessId);
    if (!apiKey) {
      return record;
    }

    let nextStatus = record.status;
    let providerMessageId = record.providerMessageId;
    let errorCode = record.errorCode;
    let errorMessage = record.errorMessage;
    let requestId = record.requestId;

    if (record.providerMessageId) {
      const res = await this.upesiClient.getMessageStatus(apiKey, record.providerMessageId);
      requestId = res.requestId || requestId;
      nextStatus = mapUpesiProviderStatus(res.status.status);
      errorCode = res.status.error_code || errorCode;
      errorMessage = res.status.error_message || errorMessage;
    } else {
      const res = await this.upesiClient.getStatusQuery(apiKey, { reference: record.reference });
      requestId = res.requestId || requestId;
      const item = res.items[0];
      if (item) {
        providerMessageId = item.message_id || providerMessageId;
        nextStatus = mapUpesiProviderStatus(item.status);
        errorCode = item.error_code || errorCode;
        errorMessage = item.error_message || errorMessage;
      }
    }

    const updated: SmsRecord = {
      ...record,
      providerMessageId,
      status: nextStatus,
      errorCode,
      errorMessage,
      requestId,
      updatedAtMs: Date.now(),
    };
    await this.store.saveRecord(updated);
    return updated;
  }

  async listHistory(businessId: string, filter: SmsHistoryFilter): Promise<SmsRecord[]> {
    return this.store.listRecords(businessId, filter);
  }

  async listProviderHistory(
    businessId: string,
    query: { status?: string; from?: string; to?: string; page?: number; per_page?: number },
  ) {
    if (query.from && !validateDateYyyyMmDd(query.from)) {
      throw new UpesiApiError({ httpStatus: 422, providerCode: 'invalid_date', message: 'from must be YYYY-MM-DD' });
    }
    if (query.to && !validateDateYyyyMmDd(query.to)) {
      throw new UpesiApiError({ httpStatus: 422, providerCode: 'invalid_date', message: 'to must be YYYY-MM-DD' });
    }
    const config = await this.store.getBusinessConfig(businessId);
    const apiKey = this.resolveApiKey(config, businessId);
    if (!apiKey) {
      throw new UpesiApiError({ httpStatus: 422, providerCode: 'missing_token', message: 'UPESI SMS is not connected.' });
    }
    return this.upesiClient.getHistory(apiKey, query);
  }

  async getUsageAnalytics(businessId: string) {
    const records = await this.store.listRecords(businessId, { limit: 200 });
    const config = await this.store.getBusinessConfig(businessId);
    const byStatus: Record<string, number> = {};
    const byCategory: Record<string, number> = {};
    let totalCreditsUsed = 0;
    for (const r of records) {
      byStatus[r.status] = (byStatus[r.status] || 0) + 1;
      byCategory[r.category] = (byCategory[r.category] || 0) + 1;
      totalCreditsUsed += r.creditsUsed;
    }
    return {
      totalMessages: records.length,
      totalCreditsUsed,
      lastKnownCredits: config?.lastKnownCredits ?? null,
      lastBalanceCheckedAtMs: config?.lastBalanceCheckedAtMs ?? null,
      byStatus,
      byCategory,
    };
  }

  async listTemplates(businessId: string, actorUid: string): Promise<SmsTemplateRecord[]> {
    const existing = await this.store.listTemplates(businessId);
    if (existing.length > 0) return existing;
    const defaults = buildDefaultTemplatesForBusiness(businessId, actorUid);
    for (const tpl of defaults) {
      await this.store.saveTemplate(tpl);
    }
    return defaults;
  }

  async saveTemplate(businessId: string, actorUid: string, template: Partial<SmsTemplateRecord> & { code: string }): Promise<SmsTemplateRecord> {
    const cleanCode = template.code.trim().toUpperCase().replace(/[^A-Z0-9_]/g, '_');
    const existingList = await this.store.listTemplates(businessId);
    const prior = existingList.find((t) => t.code === cleanCode || t.id === template.id);
    const isProtected = prior?.isSystemProtected || cleanCode === 'OTP';
    const next: SmsTemplateRecord = {
      id: prior?.id || `${businessId}_tpl_${cleanCode.toLowerCase()}`,
      businessId,
      code: cleanCode,
      titleEn: template.titleEn || prior?.titleEn || cleanCode,
      titleSw: template.titleSw || prior?.titleSw || cleanCode,
      category: template.category || prior?.category || 'TRANSACTIONAL',
      bodyEn: template.bodyEn || prior?.bodyEn || '',
      bodySw: template.bodySw || prior?.bodySw || '',
      isSystemProtected: isProtected,
      isActive: template.isActive ?? prior?.isActive ?? true,
      updatedByUid: actorUid,
      updatedAtMs: Date.now(),
    };
    await this.store.saveTemplate(next);
    return next;
  }

  async deleteTemplate(businessId: string, templateId: string): Promise<void> {
    const existing = (await this.store.listTemplates(businessId)).find((t) => t.id === templateId);
    if (existing?.isSystemProtected) {
      throw new UpesiApiError({
        httpStatus: 403,
        providerCode: 'permission_denied',
        message: 'System OTP template cannot be deleted.',
      });
    }
    await this.store.deleteTemplate(businessId, templateId);
  }

  async sendOtp(params: {
    businessId: string;
    actorUid: string;
    to: string;
    brand: string;
    purpose?: string;
    length?: number;
    expiryMinutes?: number;
  }) {
    const normalizedPhone = normalizeTanzaniaPhone(params.to);
    if (!normalizedPhone) {
      throw new UpesiApiError({
        httpStatus: 422,
        providerCode: 'invalid_phone',
        message: 'Invalid Tanzanian phone number for OTP.',
      });
    }
    const config = await this.store.getBusinessConfig(params.businessId);
    const apiKey = this.resolveApiKey(config, params.businessId);
    if (!apiKey) {
      throw new UpesiApiError({ httpStatus: 422, providerCode: 'missing_token', message: 'UPESI SMS is not connected.' });
    }
    const res = await this.upesiClient.sendOtp(apiKey, {
      to: normalizedPhone,
      brand: params.brand.trim().slice(0, 32) || 'UniversalPOS',
      length: Math.max(4, Math.min(8, params.length ?? 6)),
      expiry_minutes: Math.max(1, Math.min(30, params.expiryMinutes ?? 5)),
    });
    const nowMs = Date.now();
    await this.store.saveOtpAudit({
      otpId: res.data.otp_id,
      businessId: params.businessId,
      recipientNormalized: normalizedPhone,
      purpose: params.purpose || 'VERIFICATION',
      providerMessageId: res.data.message_id,
      expiresAtMs: nowMs + res.data.expires_in * 1000,
      verified: false,
      createdByUid: params.actorUid,
      createdAtMs: nowMs,
    });
    return {
      otpId: res.data.otp_id,
      messageId: res.data.message_id,
      expiresIn: res.data.expires_in,
      requestId: res.requestId,
    };
  }

  async verifyOtp(params: { businessId: string; otpId: string; code: string }) {
    const audit = await this.store.getOtpAudit(params.businessId, params.otpId);
    if (!audit) {
      throw new UpesiApiError({
        httpStatus: 404,
        providerCode: 'not_found',
        message: 'OTP session not found for this business.',
      });
    }
    const config = await this.store.getBusinessConfig(params.businessId);
    const apiKey = this.resolveApiKey(config, params.businessId);
    if (!apiKey) {
      throw new UpesiApiError({ httpStatus: 422, providerCode: 'missing_token', message: 'UPESI SMS is not connected.' });
    }
    const res = await this.upesiClient.verifyOtp(apiKey, {
      otp_id: params.otpId,
      code: params.code.trim(),
    });
    if (res.data.verified) {
      await this.store.markOtpVerified(params.businessId, params.otpId);
    }
    return res.data;
  }

  async triggerDashboardEvent(businessId: string, payload: { event: string; to: string; data?: Record<string, unknown> }) {
    const normalizedPhone = normalizeTanzaniaPhone(payload.to);
    if (!normalizedPhone) {
      throw new UpesiApiError({ httpStatus: 422, providerCode: 'invalid_phone', message: 'Invalid phone number.' });
    }
    const config = await this.store.getBusinessConfig(businessId);
    const apiKey = this.resolveApiKey(config, businessId);
    if (!apiKey) {
      throw new UpesiApiError({ httpStatus: 422, providerCode: 'missing_token', message: 'UPESI SMS is not connected.' });
    }
    return this.upesiClient.triggerEvent(apiKey, { event: payload.event, to: normalizedPhone, data: payload.data });
  }

  async resellerProxy(method: 'GET' | 'POST' | 'PATCH' | 'DELETE', subPath: string, body?: unknown) {
    if (!this.env.upesiApiKey) {
      throw new UpesiApiError({
        httpStatus: 422,
        providerCode: 'missing_token',
        message: 'Platform UPESI_SMS_API_KEY is required for reseller endpoints.',
      });
    }
    return this.upesiClient.resellerProxy(this.env.upesiApiKey, method, subPath, body);
  }

  async processRetryQueue(): Promise<{ processed: number; succeeded: number; failed: number }> {
    const due = await this.store.listDueRetryRecords(Date.now(), 25);
    let succeeded = 0;
    let failed = 0;
    for (const rec of due) {
      if (rec.category === 'OTP') {
        await this.store.saveRecord({
          ...rec,
          status: 'EXPIRED',
          errorMessage: 'Queued OTP expired before delivery; not resent.',
          updatedAtMs: Date.now(),
        });
        failed += 1;
        continue;
      }
      try {
        const res = await this.sendSingleSms({
          businessId: rec.businessId,
          branchId: rec.branchId,
          actorUid: rec.createdByUid,
          actorName: rec.createdByName,
          to: rec.recipientNormalized,
          message: rec.renderedBody,
          senderId: rec.senderId,
          reference: rec.reference,
          category: rec.category,
          messageType: rec.messageType,
          customerId: rec.customerId,
          customerName: rec.customerName,
          sourceEntityType: rec.sourceEntityType,
          sourceEntityId: rec.sourceEntityId,
        });
        if (res.record.status === 'FAILED') failed += 1;
        else succeeded += 1;
      } catch (err) {
        logger.warn('Retry queue item failed', { recordId: rec.id, error: err instanceof Error ? err.message : String(err) });
        failed += 1;
      }
    }
    return { processed: due.length, succeeded, failed };
  }
}

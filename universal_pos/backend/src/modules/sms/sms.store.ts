import crypto from 'node:crypto';
import type { Firestore } from 'firebase-admin/firestore';
import type { Pool } from 'pg';
import {
  BusinessSmsConfigRecord,
  OtpAuditRecord,
  SmsRecord,
  SmsTemplateRecord,
} from './sms.types';

export interface SmsHistoryFilter {
  status?: string;
  category?: string;
  customerId?: string;
  branchId?: string;
  reference?: string;
  limit?: number;
}

export interface SmsStore {
  getBusinessConfig(businessId: string): Promise<BusinessSmsConfigRecord | null>;
  saveBusinessConfig(config: BusinessSmsConfigRecord): Promise<void>;
  getRecordByReference(businessId: string, reference: string): Promise<SmsRecord | null>;
  getRecordById(businessId: string, id: string): Promise<SmsRecord | null>;
  saveRecord(record: SmsRecord): Promise<void>;
  listRecords(businessId: string, filter?: SmsHistoryFilter): Promise<SmsRecord[]>;
  listDueRetryRecords(nowMs: number, limit?: number): Promise<SmsRecord[]>;
  listTemplates(businessId: string): Promise<SmsTemplateRecord[]>;
  saveTemplate(template: SmsTemplateRecord): Promise<void>;
  deleteTemplate(businessId: string, templateId: string): Promise<void>;
  saveOtpAudit(record: OtpAuditRecord): Promise<void>;
  getOtpAudit(businessId: string, otpId: string): Promise<OtpAuditRecord | null>;
  markOtpVerified(businessId: string, otpId: string): Promise<void>;
  appendAuditLog(businessId: string, actorUid: string, action: string, detail: string): Promise<void>;
}

export class InMemorySmsStore implements SmsStore {
  private readonly configs = new Map<string, BusinessSmsConfigRecord>();
  private readonly records = new Map<string, SmsRecord>();
  private readonly templates = new Map<string, SmsTemplateRecord>();
  private readonly otps = new Map<string, OtpAuditRecord>();
  readonly auditLogs: Array<{ id: string; businessId: string; actorUid: string; action: string; detail: string; createdAtMs: number }> = [];

  async getBusinessConfig(businessId: string): Promise<BusinessSmsConfigRecord | null> {
    return this.configs.get(businessId) ?? null;
  }

  async saveBusinessConfig(config: BusinessSmsConfigRecord): Promise<void> {
    this.configs.set(config.businessId, structuredClone(config));
  }

  async getRecordByReference(businessId: string, reference: string): Promise<SmsRecord | null> {
    for (const r of this.records.values()) {
      if (r.businessId === businessId && r.reference === reference) return structuredClone(r);
    }
    return null;
  }

  async getRecordById(businessId: string, id: string): Promise<SmsRecord | null> {
    const r = this.records.get(`${businessId}:${id}`);
    return r ? structuredClone(r) : null;
  }

  async saveRecord(record: SmsRecord): Promise<void> {
    this.records.set(`${record.businessId}:${record.id}`, structuredClone(record));
  }

  async listRecords(businessId: string, filter: SmsHistoryFilter = {}): Promise<SmsRecord[]> {
    const limit = Math.min(200, Math.max(1, filter.limit ?? 100));
    return Array.from(this.records.values())
      .filter((r) => r.businessId === businessId)
      .filter((r) => !filter.status || r.status === filter.status)
      .filter((r) => !filter.category || r.category === filter.category)
      .filter((r) => !filter.customerId || r.customerId === filter.customerId)
      .filter((r) => !filter.branchId || r.branchId === filter.branchId)
      .filter((r) => !filter.reference || r.reference === filter.reference)
      .sort((a, b) => b.createdAtMs - a.createdAtMs)
      .slice(0, limit)
      .map((r) => structuredClone(r));
  }

  async listDueRetryRecords(nowMs: number, limit = 50): Promise<SmsRecord[]> {
    return Array.from(this.records.values())
      .filter((r) => (r.status === 'LOCALLY_QUEUED' || r.status === 'AWAITING_RETRY') && r.nextAttemptAtMs <= nowMs)
      .sort((a, b) => a.createdAtMs - b.createdAtMs)
      .slice(0, limit)
      .map((r) => structuredClone(r));
  }

  async listTemplates(businessId: string): Promise<SmsTemplateRecord[]> {
    return Array.from(this.templates.values())
      .filter((t) => t.businessId === businessId)
      .sort((a, b) => a.code.localeCompare(b.code))
      .map((t) => structuredClone(t));
  }

  async saveTemplate(template: SmsTemplateRecord): Promise<void> {
    this.templates.set(`${template.businessId}:${template.id}`, structuredClone(template));
  }

  async deleteTemplate(businessId: string, templateId: string): Promise<void> {
    this.templates.delete(`${businessId}:${templateId}`);
  }

  async saveOtpAudit(record: OtpAuditRecord): Promise<void> {
    this.otps.set(`${record.businessId}:${record.otpId}`, structuredClone(record));
  }

  async getOtpAudit(businessId: string, otpId: string): Promise<OtpAuditRecord | null> {
    const r = this.otps.get(`${businessId}:${otpId}`);
    return r ? structuredClone(r) : null;
  }

  async markOtpVerified(businessId: string, otpId: string): Promise<void> {
    const existing = this.otps.get(`${businessId}:${otpId}`);
    if (existing) {
      existing.verified = true;
    }
  }

  async appendAuditLog(businessId: string, actorUid: string, action: string, detail: string): Promise<void> {
    this.auditLogs.push({
      id: crypto.randomUUID(),
      businessId,
      actorUid,
      action,
      detail,
      createdAtMs: Date.now(),
    });
  }
}

export class PostgresSmsStore implements SmsStore {
  constructor(private readonly pool: Pool) {}

  async getBusinessConfig(businessId: string): Promise<BusinessSmsConfigRecord | null> {
    const res = await this.pool.query(
      'SELECT * FROM sms_business_configs WHERE business_id = $1 LIMIT 1',
      [businessId],
    );
    if (res.rows.length === 0) return null;
    const row = res.rows[0];
    return {
      businessId: row.business_id,
      isConnected: Boolean(row.is_connected),
      usePlatformFallbackKey: Boolean(row.use_platform_fallback_key),
      encryptedApiKey: row.encrypted_api_key_json ?? null,
      providerAccountId: row.provider_account_id || '',
      providerAccountName: row.provider_account_name || '',
      defaultSenderId: row.default_sender_id || '',
      approvedSenderIds: Array.isArray(row.approved_sender_ids) ? row.approved_sender_ids : [],
      lowCreditAlertThreshold: Number(row.low_credit_alert_threshold ?? 100),
      quietHoursEnabled: Boolean(row.quiet_hours_enabled),
      quietStartHour: Number(row.quiet_start_hour ?? 21),
      quietEndHour: Number(row.quiet_end_hour ?? 7),
      lastKnownCredits: row.last_known_credits !== null ? Number(row.last_known_credits) : null,
      lastBalanceCheckedAtMs: row.last_balance_checked_at_ms !== null ? Number(row.last_balance_checked_at_ms) : null,
      sendingPausedUntilMs: row.sending_paused_until_ms !== null ? Number(row.sending_paused_until_ms) : null,
      sendingPausedReason: row.sending_paused_reason || '',
      updatedByUid: row.updated_by_uid,
      updatedAtMs: Number(row.updated_at_ms),
    };
  }

  async saveBusinessConfig(config: BusinessSmsConfigRecord): Promise<void> {
    await this.pool.query(
      `INSERT INTO sms_business_configs (
        business_id, is_connected, use_platform_fallback_key, encrypted_api_key_json,
        provider_account_id, provider_account_name, default_sender_id, approved_sender_ids,
        low_credit_alert_threshold, quiet_hours_enabled, quiet_start_hour, quiet_end_hour,
        last_known_credits, last_balance_checked_at_ms, sending_paused_until_ms, sending_paused_reason,
        updated_by_uid, updated_at_ms
      ) VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,$12,$13,$14,$15,$16,$17,$18)
      ON CONFLICT (business_id) DO UPDATE SET
        is_connected = EXCLUDED.is_connected,
        use_platform_fallback_key = EXCLUDED.use_platform_fallback_key,
        encrypted_api_key_json = EXCLUDED.encrypted_api_key_json,
        provider_account_id = EXCLUDED.provider_account_id,
        provider_account_name = EXCLUDED.provider_account_name,
        default_sender_id = EXCLUDED.default_sender_id,
        approved_sender_ids = EXCLUDED.approved_sender_ids,
        low_credit_alert_threshold = EXCLUDED.low_credit_alert_threshold,
        quiet_hours_enabled = EXCLUDED.quiet_hours_enabled,
        quiet_start_hour = EXCLUDED.quiet_start_hour,
        quiet_end_hour = EXCLUDED.quiet_end_hour,
        last_known_credits = EXCLUDED.last_known_credits,
        last_balance_checked_at_ms = EXCLUDED.last_balance_checked_at_ms,
        sending_paused_until_ms = EXCLUDED.sending_paused_until_ms,
        sending_paused_reason = EXCLUDED.sending_paused_reason,
        updated_by_uid = EXCLUDED.updated_by_uid,
        updated_at_ms = EXCLUDED.updated_at_ms`,
      [
        config.businessId,
        config.isConnected,
        config.usePlatformFallbackKey,
        config.encryptedApiKey ? JSON.stringify(config.encryptedApiKey) : null,
        config.providerAccountId || '',
        config.providerAccountName || '',
        config.defaultSenderId,
        JSON.stringify(config.approvedSenderIds),
        config.lowCreditAlertThreshold,
        config.quietHoursEnabled,
        config.quietStartHour,
        config.quietEndHour,
        config.lastKnownCredits,
        config.lastBalanceCheckedAtMs,
        config.sendingPausedUntilMs,
        config.sendingPausedReason,
        config.updatedByUid,
        config.updatedAtMs,
      ],
    );
  }

  private mapRecord(row: Record<string, unknown>): SmsRecord {
    return {
      id: String(row.id),
      businessId: String(row.business_id),
      branchId: String(row.branch_id || ''),
      reference: String(row.reference),
      providerMessageId: String(row.provider_message_id || ''),
      providerBatchId: String(row.provider_batch_id || ''),
      recipientRaw: String(row.recipient_raw),
      recipientNormalized: String(row.recipient_normalized),
      customerId: String(row.customer_id || ''),
      customerName: String(row.customer_name || ''),
      senderId: String(row.sender_id),
      category: String(row.category) as SmsRecord['category'],
      messageType: String(row.message_type) as SmsRecord['messageType'],
      renderedBody: String(row.rendered_body),
      encoding: String(row.encoding) as SmsRecord['encoding'],
      partsCount: Number(row.parts_count),
      creditsUsed: Number(row.credits_used ?? 0),
      status: String(row.status) as SmsRecord['status'],
      errorCode: String(row.error_code || ''),
      errorMessage: String(row.error_message || ''),
      requestId: String(row.request_id || ''),
      retryCount: Number(row.retry_count ?? 0),
      nextAttemptAtMs: Number(row.next_attempt_at_ms ?? 0),
      createdByUid: String(row.created_by_uid),
      createdByName: String(row.created_by_name || ''),
      sourceEntityType: String(row.source_entity_type || ''),
      sourceEntityId: String(row.source_entity_id || ''),
      duplicateReplay: Boolean(row.duplicate_replay),
      createdAtMs: Number(row.created_at_ms),
      updatedAtMs: Number(row.updated_at_ms),
      sentAtMs: row.sent_at_ms !== null && row.sent_at_ms !== undefined ? Number(row.sent_at_ms) : null,
    };
  }

  async getRecordByReference(businessId: string, reference: string): Promise<SmsRecord | null> {
    const res = await this.pool.query(
      'SELECT * FROM sms_records WHERE business_id = $1 AND reference = $2 LIMIT 1',
      [businessId, reference],
    );
    return res.rows.length > 0 ? this.mapRecord(res.rows[0]) : null;
  }

  async getRecordById(businessId: string, id: string): Promise<SmsRecord | null> {
    const res = await this.pool.query(
      'SELECT * FROM sms_records WHERE business_id = $1 AND id = $2 LIMIT 1',
      [businessId, id],
    );
    return res.rows.length > 0 ? this.mapRecord(res.rows[0]) : null;
  }

  async saveRecord(record: SmsRecord): Promise<void> {
    await this.pool.query(
      `INSERT INTO sms_records (
        id, business_id, branch_id, reference, provider_message_id, provider_batch_id,
        recipient_raw, recipient_normalized, customer_id, customer_name, sender_id, category,
        message_type, rendered_body, encoding, parts_count, credits_used, status, error_code,
        error_message, request_id, retry_count, next_attempt_at_ms, created_by_uid,
        created_by_name, source_entity_type, source_entity_id, duplicate_replay,
        created_at_ms, updated_at_ms, sent_at_ms
      ) VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,$12,$13,$14,$15,$16,$17,$18,$19,$20,$21,$22,$23,$24,$25,$26,$27,$28,$29,$30,$31)
      ON CONFLICT (id) DO UPDATE SET
        provider_message_id = EXCLUDED.provider_message_id,
        provider_batch_id = EXCLUDED.provider_batch_id,
        credits_used = EXCLUDED.credits_used,
        status = EXCLUDED.status,
        error_code = EXCLUDED.error_code,
        error_message = EXCLUDED.error_message,
        request_id = EXCLUDED.request_id,
        retry_count = EXCLUDED.retry_count,
        next_attempt_at_ms = EXCLUDED.next_attempt_at_ms,
        duplicate_replay = EXCLUDED.duplicate_replay,
        updated_at_ms = EXCLUDED.updated_at_ms,
        sent_at_ms = EXCLUDED.sent_at_ms`,
      [
        record.id,
        record.businessId,
        record.branchId,
        record.reference,
        record.providerMessageId,
        record.providerBatchId,
        record.recipientRaw,
        record.recipientNormalized,
        record.customerId,
        record.customerName,
        record.senderId,
        record.category,
        record.messageType,
        record.renderedBody,
        record.encoding,
        record.partsCount,
        record.creditsUsed,
        record.status,
        record.errorCode,
        record.errorMessage,
        record.requestId,
        record.retryCount,
        record.nextAttemptAtMs,
        record.createdByUid,
        record.createdByName,
        record.sourceEntityType,
        record.sourceEntityId,
        record.duplicateReplay,
        record.createdAtMs,
        record.updatedAtMs,
        record.sentAtMs,
      ],
    );
  }

  async listRecords(businessId: string, filter: SmsHistoryFilter = {}): Promise<SmsRecord[]> {
    const clauses: string[] = ['business_id = $1'];
    const params: unknown[] = [businessId];
    if (filter.status) {
      params.push(filter.status);
      clauses.push(`status = $${params.length}`);
    }
    if (filter.category) {
      params.push(filter.category);
      clauses.push(`category = $${params.length}`);
    }
    if (filter.customerId) {
      params.push(filter.customerId);
      clauses.push(`customer_id = $${params.length}`);
    }
    if (filter.branchId) {
      params.push(filter.branchId);
      clauses.push(`branch_id = $${params.length}`);
    }
    if (filter.reference) {
      params.push(filter.reference);
      clauses.push(`reference = $${params.length}`);
    }
    const limit = Math.min(200, Math.max(1, filter.limit ?? 100));
    params.push(limit);
    const res = await this.pool.query(
      `SELECT * FROM sms_records WHERE ${clauses.join(' AND ')} ORDER BY created_at_ms DESC LIMIT $${params.length}`,
      params,
    );
    return res.rows.map((r) => this.mapRecord(r));
  }

  async listDueRetryRecords(nowMs: number, limit = 50): Promise<SmsRecord[]> {
    const res = await this.pool.query(
      `SELECT * FROM sms_records
       WHERE status IN ('LOCALLY_QUEUED', 'AWAITING_RETRY') AND next_attempt_at_ms <= $1
       ORDER BY created_at_ms ASC LIMIT $2`,
      [nowMs, limit],
    );
    return res.rows.map((r) => this.mapRecord(r));
  }

  async listTemplates(businessId: string): Promise<SmsTemplateRecord[]> {
    const res = await this.pool.query(
      'SELECT * FROM sms_templates WHERE business_id = $1 ORDER BY code ASC',
      [businessId],
    );
    return res.rows.map((r) => ({
      id: r.id,
      businessId: r.business_id,
      code: r.code,
      titleEn: r.title_en,
      titleSw: r.title_sw,
      category: r.category,
      bodyEn: r.body_en,
      bodySw: r.body_sw,
      isSystemProtected: Boolean(r.is_system_protected),
      isActive: Boolean(r.is_active),
      updatedByUid: r.updated_by_uid,
      updatedAtMs: Number(r.updated_at_ms),
    }));
  }

  async saveTemplate(template: SmsTemplateRecord): Promise<void> {
    await this.pool.query(
      `INSERT INTO sms_templates (
        id, business_id, code, title_en, title_sw, category, body_en, body_sw,
        is_system_protected, is_active, updated_by_uid, updated_at_ms
      ) VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,$12)
      ON CONFLICT (id) DO UPDATE SET
        title_en = EXCLUDED.title_en,
        title_sw = EXCLUDED.title_sw,
        category = EXCLUDED.category,
        body_en = EXCLUDED.body_en,
        body_sw = EXCLUDED.body_sw,
        is_active = EXCLUDED.is_active,
        updated_by_uid = EXCLUDED.updated_by_uid,
        updated_at_ms = EXCLUDED.updated_at_ms`,
      [
        template.id,
        template.businessId,
        template.code,
        template.titleEn,
        template.titleSw,
        template.category,
        template.bodyEn,
        template.bodySw,
        template.isSystemProtected,
        template.isActive,
        template.updatedByUid,
        template.updatedAtMs,
      ],
    );
  }

  async deleteTemplate(businessId: string, templateId: string): Promise<void> {
    await this.pool.query(
      'DELETE FROM sms_templates WHERE business_id = $1 AND id = $2 AND is_system_protected = FALSE',
      [businessId, templateId],
    );
  }

  async saveOtpAudit(record: OtpAuditRecord): Promise<void> {
    await this.pool.query(
      `INSERT INTO sms_otp_audits (
        otp_id, business_id, recipient_normalized, purpose, provider_message_id,
        expires_at_ms, verified, created_by_uid, created_at_ms
      ) VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9)`,
      [
        record.otpId,
        record.businessId,
        record.recipientNormalized,
        record.purpose,
        record.providerMessageId,
        record.expiresAtMs,
        record.verified,
        record.createdByUid,
        record.createdAtMs,
      ],
    );
  }

  async getOtpAudit(businessId: string, otpId: string): Promise<OtpAuditRecord | null> {
    const res = await this.pool.query(
      'SELECT * FROM sms_otp_audits WHERE business_id = $1 AND otp_id = $2 LIMIT 1',
      [businessId, otpId],
    );
    if (res.rows.length === 0) return null;
    const r = res.rows[0];
    return {
      otpId: r.otp_id,
      businessId: r.business_id,
      recipientNormalized: r.recipient_normalized,
      purpose: r.purpose,
      providerMessageId: r.provider_message_id,
      expiresAtMs: Number(r.expires_at_ms),
      verified: Boolean(r.verified),
      createdByUid: r.created_by_uid,
      createdAtMs: Number(r.created_at_ms),
    };
  }

  async markOtpVerified(businessId: string, otpId: string): Promise<void> {
    await this.pool.query(
      'UPDATE sms_otp_audits SET verified = TRUE WHERE business_id = $1 AND otp_id = $2',
      [businessId, otpId],
    );
  }

  async appendAuditLog(businessId: string, actorUid: string, action: string, detail: string): Promise<void> {
    await this.pool.query(
      'INSERT INTO sms_audit_logs (id, business_id, actor_uid, action, detail, created_at_ms) VALUES ($1,$2,$3,$4,$5,$6)',
      [crypto.randomUUID(), businessId, actorUid, action, detail, Date.now()],
    );
  }
}

/**
 * Firestore-backed store for Cloud Run deployments without a PostgreSQL instance.
 * Encrypted API keys live ONLY in `sms_server_secrets/{businessId}` which is client-denied by firestore.rules.
 */
export class FirestoreSmsStore implements SmsStore {
  constructor(private readonly db: Firestore) {}

  private secretRef(businessId: string) {
    return this.db.collection('sms_server_secrets').doc(businessId);
  }

  private bizRef(businessId: string) {
    return this.db.collection('businesses').doc(businessId);
  }

  async getBusinessConfig(businessId: string): Promise<BusinessSmsConfigRecord | null> {
    const snap = await this.secretRef(businessId).get();
    if (!snap.exists) return null;
    return snap.data() as BusinessSmsConfigRecord;
  }

  async saveBusinessConfig(config: BusinessSmsConfigRecord): Promise<void> {
    await this.secretRef(config.businessId).set(config, { merge: false });
  }

  async getRecordByReference(businessId: string, reference: string): Promise<SmsRecord | null> {
    const q = await this.bizRef(businessId).collection('sms_records').where('reference', '==', reference).limit(1).get();
    if (q.empty) return null;
    return q.docs[0].data() as SmsRecord;
  }

  async getRecordById(businessId: string, id: string): Promise<SmsRecord | null> {
    const snap = await this.bizRef(businessId).collection('sms_records').doc(id).get();
    return snap.exists ? (snap.data() as SmsRecord) : null;
  }

  async saveRecord(record: SmsRecord): Promise<void> {
    await this.bizRef(record.businessId).collection('sms_records').doc(record.id).set(record, { merge: true });
  }

  async listRecords(businessId: string, filter: SmsHistoryFilter = {}): Promise<SmsRecord[]> {
    const limit = Math.min(200, Math.max(1, filter.limit ?? 100));
    const snap = await this.bizRef(businessId)
      .collection('sms_records')
      .orderBy('createdAtMs', 'desc')
      .limit(200)
      .get();
    return snap.docs
      .map((d) => d.data() as SmsRecord)
      .filter((r) => !filter.status || r.status === filter.status)
      .filter((r) => !filter.category || r.category === filter.category)
      .filter((r) => !filter.customerId || r.customerId === filter.customerId)
      .filter((r) => !filter.branchId || r.branchId === filter.branchId)
      .filter((r) => !filter.reference || r.reference === filter.reference)
      .slice(0, limit);
  }

  async listDueRetryRecords(nowMs: number, limit = 50): Promise<SmsRecord[]> {
    const snap = await this.db
      .collectionGroup('sms_records')
      .where('status', 'in', ['LOCALLY_QUEUED', 'AWAITING_RETRY'])
      .limit(limit)
      .get();
    return snap.docs
      .map((d) => d.data() as SmsRecord)
      .filter((r) => r.nextAttemptAtMs <= nowMs)
      .slice(0, limit);
  }

  async listTemplates(businessId: string): Promise<SmsTemplateRecord[]> {
    const snap = await this.bizRef(businessId).collection('sms_templates').get();
    return snap.docs.map((d) => d.data() as SmsTemplateRecord).sort((a, b) => a.code.localeCompare(b.code));
  }

  async saveTemplate(template: SmsTemplateRecord): Promise<void> {
    await this.bizRef(template.businessId).collection('sms_templates').doc(template.id).set(template, { merge: true });
  }

  async deleteTemplate(businessId: string, templateId: string): Promise<void> {
    const ref = this.bizRef(businessId).collection('sms_templates').doc(templateId);
    const snap = await ref.get();
    if (snap.exists && (snap.data() as SmsTemplateRecord).isSystemProtected) return;
    await ref.delete();
  }

  async saveOtpAudit(record: OtpAuditRecord): Promise<void> {
    await this.bizRef(record.businessId).collection('sms_otp_audits').doc(record.otpId).set(record);
  }

  async getOtpAudit(businessId: string, otpId: string): Promise<OtpAuditRecord | null> {
    const snap = await this.bizRef(businessId).collection('sms_otp_audits').doc(otpId).get();
    return snap.exists ? (snap.data() as OtpAuditRecord) : null;
  }

  async markOtpVerified(businessId: string, otpId: string): Promise<void> {
    await this.bizRef(businessId).collection('sms_otp_audits').doc(otpId).set({ verified: true }, { merge: true });
  }

  async appendAuditLog(businessId: string, actorUid: string, action: string, detail: string): Promise<void> {
    await this.bizRef(businessId).collection('sms_audit_logs').doc(crypto.randomUUID()).set({
      businessId,
      actorUid,
      action,
      detail,
      createdAtMs: Date.now(),
    });
  }
}

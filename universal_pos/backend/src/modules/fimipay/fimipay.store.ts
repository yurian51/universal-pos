import type { Firestore } from 'firebase-admin/firestore';
import type { Pool } from 'pg';
import type {
  FimiPayAttemptRecord,
  FimiPayAuditLogRecord,
  FimiPayRefundRecord,
  FimiPaySettlementRecord,
  FimiPayTenantConfig,
  FimiPayTransactionRecord,
  FimiPayWebhookEventRecord,
} from './fimipay.types';

export interface FimiPayStore {
  getConfig(businessId: string): Promise<FimiPayTenantConfig | null>;
  saveConfig(config: FimiPayTenantConfig): Promise<void>;

  getTransaction(businessId: string, txId: string): Promise<FimiPayTransactionRecord | null>;
  findTransactionByIdempotencyKey(businessId: string, idempotencyKey: string): Promise<FimiPayTransactionRecord | null>;
  findTransactionByReference(businessId: string, reference: string): Promise<FimiPayTransactionRecord | null>;
  saveTransaction(tx: FimiPayTransactionRecord): Promise<void>;
  listTransactions(businessId: string, limit?: number): Promise<FimiPayTransactionRecord[]>;

  appendAttempt(attempt: FimiPayAttemptRecord): Promise<void>;

  hasWebhookEvent(businessId: string, providerEventId: string): Promise<boolean>;
  saveWebhookEvent(event: FimiPayWebhookEventRecord): Promise<void>;

  getRefund(businessId: string, refundId: string): Promise<FimiPayRefundRecord | null>;
  saveRefund(refund: FimiPayRefundRecord): Promise<void>;
  listRefunds(businessId: string, txId?: string): Promise<FimiPayRefundRecord[]>;

  saveSettlement(settlement: FimiPaySettlementRecord): Promise<void>;
  listSettlements(businessId: string, limit?: number): Promise<FimiPaySettlementRecord[]>;

  appendAuditLog(entry: FimiPayAuditLogRecord): Promise<void>;
  listAuditLogs(businessId: string, limit?: number): Promise<FimiPayAuditLogRecord[]>;
}

export class InMemoryFimiPayStore implements FimiPayStore {
  private readonly configs = new Map<string, FimiPayTenantConfig>();
  private readonly transactions = new Map<string, FimiPayTransactionRecord>();
  private readonly attempts: FimiPayAttemptRecord[] = [];
  private readonly webhookEvents = new Map<string, FimiPayWebhookEventRecord>();
  private readonly refunds = new Map<string, FimiPayRefundRecord>();
  private readonly settlements = new Map<string, FimiPaySettlementRecord>();
  private readonly audits: FimiPayAuditLogRecord[] = [];

  async getConfig(businessId: string): Promise<FimiPayTenantConfig | null> {
    return this.configs.get(businessId) ?? null;
  }

  async saveConfig(config: FimiPayTenantConfig): Promise<void> {
    this.configs.set(config.businessId, { ...config });
  }

  async getTransaction(businessId: string, txId: string): Promise<FimiPayTransactionRecord | null> {
    const rec = this.transactions.get(`${businessId}:${txId}`);
    return rec ? { ...rec } : null;
  }

  async findTransactionByIdempotencyKey(businessId: string, idempotencyKey: string): Promise<FimiPayTransactionRecord | null> {
    for (const rec of this.transactions.values()) {
      if (rec.businessId === businessId && rec.idempotencyKey === idempotencyKey) {
        return { ...rec };
      }
    }
    return null;
  }

  async findTransactionByReference(businessId: string, reference: string): Promise<FimiPayTransactionRecord | null> {
    for (const rec of this.transactions.values()) {
      if (
        rec.businessId === businessId &&
        (rec.internalReference === reference || rec.providerReference === reference)
      ) {
        return { ...rec };
      }
    }
    return null;
  }

  async saveTransaction(tx: FimiPayTransactionRecord): Promise<void> {
    this.transactions.set(`${tx.businessId}:${tx.id}`, { ...tx });
  }

  async listTransactions(businessId: string, limit = 100): Promise<FimiPayTransactionRecord[]> {
    return [...this.transactions.values()]
      .filter((t) => t.businessId === businessId)
      .sort((a, b) => b.createdAtIso.localeCompare(a.createdAtIso))
      .slice(0, limit);
  }

  async appendAttempt(attempt: FimiPayAttemptRecord): Promise<void> {
    this.attempts.push({ ...attempt });
  }

  async hasWebhookEvent(businessId: string, providerEventId: string): Promise<boolean> {
    return this.webhookEvents.has(`${businessId}:${providerEventId}`);
  }

  async saveWebhookEvent(event: FimiPayWebhookEventRecord): Promise<void> {
    this.webhookEvents.set(`${event.businessId}:${event.providerEventId}`, { ...event });
  }

  async getRefund(businessId: string, refundId: string): Promise<FimiPayRefundRecord | null> {
    const rec = this.refunds.get(`${businessId}:${refundId}`);
    return rec ? { ...rec } : null;
  }

  async saveRefund(refund: FimiPayRefundRecord): Promise<void> {
    this.refunds.set(`${refund.businessId}:${refund.id}`, { ...refund });
  }

  async listRefunds(businessId: string, txId?: string): Promise<FimiPayRefundRecord[]> {
    return [...this.refunds.values()]
      .filter((r) => r.businessId === businessId && (!txId || r.transactionId === txId))
      .sort((a, b) => b.createdAtIso.localeCompare(a.createdAtIso));
  }

  async saveSettlement(settlement: FimiPaySettlementRecord): Promise<void> {
    this.settlements.set(`${settlement.businessId}:${settlement.id}`, { ...settlement });
  }

  async listSettlements(businessId: string, limit = 100): Promise<FimiPaySettlementRecord[]> {
    return [...this.settlements.values()]
      .filter((s) => s.businessId === businessId)
      .sort((a, b) => b.createdAtIso.localeCompare(a.createdAtIso))
      .slice(0, limit);
  }

  async appendAuditLog(entry: FimiPayAuditLogRecord): Promise<void> {
    this.audits.push({ ...entry });
  }

  async listAuditLogs(businessId: string, limit = 100): Promise<FimiPayAuditLogRecord[]> {
    return this.audits
      .filter((a) => a.businessId === businessId)
      .sort((a, b) => b.createdAtIso.localeCompare(a.createdAtIso))
      .slice(0, limit);
  }
}

export class FirestoreFimiPayStore implements FimiPayStore {
  constructor(private readonly db: Firestore) {}

  private bizDoc(businessId: string) {
    return this.db.collection('businesses').doc(businessId);
  }

  async getConfig(businessId: string): Promise<FimiPayTenantConfig | null> {
    const snap = await this.bizDoc(businessId).collection('integrations').doc('fimipay').get();
    return snap.exists ? (snap.data() as FimiPayTenantConfig) : null;
  }

  async saveConfig(config: FimiPayTenantConfig): Promise<void> {
    await this.bizDoc(config.businessId).collection('integrations').doc('fimipay').set(config, { merge: false });
  }

  async getTransaction(businessId: string, txId: string): Promise<FimiPayTransactionRecord | null> {
    const snap = await this.bizDoc(businessId).collection('fimipay_transactions').doc(txId).get();
    return snap.exists ? (snap.data() as FimiPayTransactionRecord) : null;
  }

  async findTransactionByIdempotencyKey(businessId: string, idempotencyKey: string): Promise<FimiPayTransactionRecord | null> {
    const snap = await this.bizDoc(businessId)
      .collection('fimipay_transactions')
      .where('idempotencyKey', '==', idempotencyKey)
      .limit(1)
      .get();
    return snap.empty ? null : (snap.docs[0].data() as FimiPayTransactionRecord);
  }

  async findTransactionByReference(businessId: string, reference: string): Promise<FimiPayTransactionRecord | null> {
    const col = this.bizDoc(businessId).collection('fimipay_transactions');
    const byInternal = await col.where('internalReference', '==', reference).limit(1).get();
    if (!byInternal.empty) return byInternal.docs[0].data() as FimiPayTransactionRecord;
    const byProvider = await col.where('providerReference', '==', reference).limit(1).get();
    return byProvider.empty ? null : (byProvider.docs[0].data() as FimiPayTransactionRecord);
  }

  async saveTransaction(tx: FimiPayTransactionRecord): Promise<void> {
    await this.bizDoc(tx.businessId).collection('fimipay_transactions').doc(tx.id).set(tx, { merge: false });
  }

  async listTransactions(businessId: string, limit = 100): Promise<FimiPayTransactionRecord[]> {
    const snap = await this.bizDoc(businessId)
      .collection('fimipay_transactions')
      .orderBy('createdAtIso', 'desc')
      .limit(limit)
      .get();
    return snap.docs.map((d) => d.data() as FimiPayTransactionRecord);
  }

  async appendAttempt(attempt: FimiPayAttemptRecord): Promise<void> {
    await this.bizDoc(attempt.businessId).collection('fimipay_attempts').doc(attempt.id).set(attempt);
  }

  async hasWebhookEvent(businessId: string, providerEventId: string): Promise<boolean> {
    const snap = await this.bizDoc(businessId).collection('fimipay_webhook_events').doc(providerEventId).get();
    return snap.exists;
  }

  async saveWebhookEvent(event: FimiPayWebhookEventRecord): Promise<void> {
    await this.bizDoc(event.businessId).collection('fimipay_webhook_events').doc(event.providerEventId).set(event);
  }

  async getRefund(businessId: string, refundId: string): Promise<FimiPayRefundRecord | null> {
    const snap = await this.bizDoc(businessId).collection('fimipay_refunds').doc(refundId).get();
    return snap.exists ? (snap.data() as FimiPayRefundRecord) : null;
  }

  async saveRefund(refund: FimiPayRefundRecord): Promise<void> {
    await this.bizDoc(refund.businessId).collection('fimipay_refunds').doc(refund.id).set(refund, { merge: false });
  }

  async listRefunds(businessId: string, txId?: string): Promise<FimiPayRefundRecord[]> {
    const col = this.bizDoc(businessId).collection('fimipay_refunds');
    const q = txId ? col.where('transactionId', '==', txId) : col.orderBy('createdAtIso', 'desc').limit(100);
    const snap = await q.get();
    return snap.docs.map((d) => d.data() as FimiPayRefundRecord);
  }

  async saveSettlement(settlement: FimiPaySettlementRecord): Promise<void> {
    await this.bizDoc(settlement.businessId).collection('fimipay_settlements').doc(settlement.id).set(settlement, { merge: false });
  }

  async listSettlements(businessId: string, limit = 100): Promise<FimiPaySettlementRecord[]> {
    const snap = await this.bizDoc(businessId)
      .collection('fimipay_settlements')
      .orderBy('createdAtIso', 'desc')
      .limit(limit)
      .get();
    return snap.docs.map((d) => d.data() as FimiPaySettlementRecord);
  }

  async appendAuditLog(entry: FimiPayAuditLogRecord): Promise<void> {
    await this.bizDoc(entry.businessId).collection('fimipay_audit_logs').doc(entry.id).set(entry);
  }

  async listAuditLogs(businessId: string, limit = 100): Promise<FimiPayAuditLogRecord[]> {
    const snap = await this.bizDoc(businessId)
      .collection('fimipay_audit_logs')
      .orderBy('createdAtIso', 'desc')
      .limit(limit)
      .get();
    return snap.docs.map((d) => d.data() as FimiPayAuditLogRecord);
  }
}

export class PostgresFimiPayStore implements FimiPayStore {
  constructor(private readonly pool: Pool) {}

  async getConfig(businessId: string): Promise<FimiPayTenantConfig | null> {
    const res = await this.pool.query('SELECT payload FROM fimipay_configs WHERE business_id = $1', [businessId]);
    return res.rows[0]?.payload ?? null;
  }

  async saveConfig(config: FimiPayTenantConfig): Promise<void> {
    await this.pool.query(
      `INSERT INTO fimipay_configs (business_id, payload, updated_at)
       VALUES ($1, $2::jsonb, NOW())
       ON CONFLICT (business_id) DO UPDATE SET payload = EXCLUDED.payload, updated_at = NOW()`,
      [config.businessId, JSON.stringify(config)],
    );
  }

  async getTransaction(businessId: string, txId: string): Promise<FimiPayTransactionRecord | null> {
    const res = await this.pool.query(
      'SELECT payload FROM fimipay_transactions WHERE business_id = $1 AND id = $2',
      [businessId, txId],
    );
    return res.rows[0]?.payload ?? null;
  }

  async findTransactionByIdempotencyKey(businessId: string, idempotencyKey: string): Promise<FimiPayTransactionRecord | null> {
    const res = await this.pool.query(
      'SELECT payload FROM fimipay_transactions WHERE business_id = $1 AND idempotency_key = $2 LIMIT 1',
      [businessId, idempotencyKey],
    );
    return res.rows[0]?.payload ?? null;
  }

  async findTransactionByReference(businessId: string, reference: string): Promise<FimiPayTransactionRecord | null> {
    const res = await this.pool.query(
      `SELECT payload FROM fimipay_transactions
       WHERE business_id = $1 AND (internal_reference = $2 OR provider_reference = $2)
       LIMIT 1`,
      [businessId, reference],
    );
    return res.rows[0]?.payload ?? null;
  }

  async saveTransaction(tx: FimiPayTransactionRecord): Promise<void> {
    await this.pool.query(
      `INSERT INTO fimipay_transactions (business_id, id, idempotency_key, internal_reference, provider_reference, status, payload, created_at)
       VALUES ($1, $2, $3, $4, $5, $6, $7::jsonb, $8::timestamptz)
       ON CONFLICT (business_id, id) DO UPDATE
       SET provider_reference = EXCLUDED.provider_reference, status = EXCLUDED.status, payload = EXCLUDED.payload`,
      [tx.businessId, tx.id, tx.idempotencyKey, tx.internalReference, tx.providerReference, tx.status, JSON.stringify(tx), tx.createdAtIso],
    );
  }

  async listTransactions(businessId: string, limit = 100): Promise<FimiPayTransactionRecord[]> {
    const res = await this.pool.query(
      'SELECT payload FROM fimipay_transactions WHERE business_id = $1 ORDER BY created_at DESC LIMIT $2',
      [businessId, limit],
    );
    return res.rows.map((r) => r.payload as FimiPayTransactionRecord);
  }

  async appendAttempt(attempt: FimiPayAttemptRecord): Promise<void> {
    await this.pool.query(
      'INSERT INTO fimipay_attempts (business_id, id, transaction_id, payload, created_at) VALUES ($1, $2, $3, $4::jsonb, $5::timestamptz)',
      [attempt.businessId, attempt.id, attempt.transactionId, JSON.stringify(attempt), attempt.createdAtIso],
    );
  }

  async hasWebhookEvent(businessId: string, providerEventId: string): Promise<boolean> {
    const res = await this.pool.query(
      'SELECT 1 FROM fimipay_webhook_events WHERE business_id = $1 AND provider_event_id = $2 LIMIT 1',
      [businessId, providerEventId],
    );
    return (res.rowCount ?? 0) > 0;
  }

  async saveWebhookEvent(event: FimiPayWebhookEventRecord): Promise<void> {
    await this.pool.query(
      `INSERT INTO fimipay_webhook_events (business_id, provider_event_id, payload, received_at)
       VALUES ($1, $2, $3::jsonb, $4::timestamptz)
       ON CONFLICT (business_id, provider_event_id) DO NOTHING`,
      [event.businessId, event.providerEventId, JSON.stringify(event), event.receivedAtIso],
    );
  }

  async getRefund(businessId: string, refundId: string): Promise<FimiPayRefundRecord | null> {
    const res = await this.pool.query(
      'SELECT payload FROM fimipay_refunds WHERE business_id = $1 AND id = $2',
      [businessId, refundId],
    );
    return res.rows[0]?.payload ?? null;
  }

  async saveRefund(refund: FimiPayRefundRecord): Promise<void> {
    await this.pool.query(
      `INSERT INTO fimipay_refunds (business_id, id, transaction_id, payload, created_at)
       VALUES ($1, $2, $3, $4::jsonb, $5::timestamptz)
       ON CONFLICT (business_id, id) DO UPDATE SET payload = EXCLUDED.payload`,
      [refund.businessId, refund.id, refund.transactionId, JSON.stringify(refund), refund.createdAtIso],
    );
  }

  async listRefunds(businessId: string, txId?: string): Promise<FimiPayRefundRecord[]> {
    const res = txId
      ? await this.pool.query(
          'SELECT payload FROM fimipay_refunds WHERE business_id = $1 AND transaction_id = $2 ORDER BY created_at DESC',
          [businessId, txId],
        )
      : await this.pool.query(
          'SELECT payload FROM fimipay_refunds WHERE business_id = $1 ORDER BY created_at DESC LIMIT 100',
          [businessId],
        );
    return res.rows.map((r) => r.payload as FimiPayRefundRecord);
  }

  async saveSettlement(settlement: FimiPaySettlementRecord): Promise<void> {
    await this.pool.query(
      `INSERT INTO fimipay_settlements (business_id, id, payload, created_at)
       VALUES ($1, $2, $3::jsonb, $4::timestamptz)
       ON CONFLICT (business_id, id) DO UPDATE SET payload = EXCLUDED.payload`,
      [settlement.businessId, settlement.id, JSON.stringify(settlement), settlement.createdAtIso],
    );
  }

  async listSettlements(businessId: string, limit = 100): Promise<FimiPaySettlementRecord[]> {
    const res = await this.pool.query(
      'SELECT payload FROM fimipay_settlements WHERE business_id = $1 ORDER BY created_at DESC LIMIT $2',
      [businessId, limit],
    );
    return res.rows.map((r) => r.payload as FimiPaySettlementRecord);
  }

  async appendAuditLog(entry: FimiPayAuditLogRecord): Promise<void> {
    await this.pool.query(
      'INSERT INTO fimipay_audit_logs (business_id, id, payload, created_at) VALUES ($1, $2, $3::jsonb, $4::timestamptz)',
      [entry.businessId, entry.id, JSON.stringify(entry), entry.createdAtIso],
    );
  }

  async listAuditLogs(businessId: string, limit = 100): Promise<FimiPayAuditLogRecord[]> {
    const res = await this.pool.query(
      'SELECT payload FROM fimipay_audit_logs WHERE business_id = $1 ORDER BY created_at DESC LIMIT $2',
      [businessId, limit],
    );
    return res.rows.map((r) => r.payload as FimiPayAuditLogRecord);
  }
}

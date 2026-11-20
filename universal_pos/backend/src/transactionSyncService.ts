import type { PoolClient } from 'pg';

export interface SyncSalePayload {
  transactionId: string;
  idempotencyKey: string;
  businessId: string;
  branchId: string;
  shiftId: string;
  currency: string;
  totalMinor: number;
  taxMinor: number;
  lines: Array<{ productId: string; quantity: number; unitPriceMinor: number }>;
}

export interface SyncCommitResult {
  status: 'COMMITTED' | 'DUPLICATE_REPLAY' | 'CONFLICT_REJECTED';
  transactionId: string;
  reason?: string;
}

/**
 * Authoritative PostgreSQL ingestion handler enforcing strict tenant isolation,
 * idempotency replay protection, and atomic stock verification.
 */
export async function commitOfflineSaleToPostgres(
  client: PoolClient,
  payload: SyncSalePayload,
): Promise<SyncCommitResult> {
  await client.query('BEGIN');
  try {
    const existing = await client.query<{ id: string; total_minor: number }>(
      'SELECT id, total_minor FROM pos_transactions WHERE idempotency_key = $1 AND business_id = $2',
      [payload.idempotencyKey, payload.businessId],
    );

    if (existing.rows.length > 0) {
      const prior = existing.rows[0];
      await client.query('ROLLBACK');
      if (Number(prior.total_minor) !== payload.totalMinor) {
        return {
          status: 'CONFLICT_REJECTED',
          transactionId: prior.id,
          reason: 'Idempotency key mismatch against committed financial total',
        };
      }
      return { status: 'DUPLICATE_REPLAY', transactionId: prior.id };
    }

    for (const line of payload.lines) {
      const stockRes = await client.query(
        'UPDATE inventory_balances SET stock_qty = stock_qty - $1 ' +
          'WHERE business_id = $2 AND branch_id = $3 AND product_id = $4 AND stock_qty >= $1',
        [line.quantity, payload.businessId, payload.branchId, line.productId],
      );
      if (stockRes.rowCount !== 1) {
        await client.query('ROLLBACK');
        return {
          status: 'CONFLICT_REJECTED',
          transactionId: payload.transactionId,
          reason: `Insufficient server stock for product ${line.productId}`,
        };
      }
    }

    await client.query(
      'INSERT INTO pos_transactions (id, idempotency_key, business_id, branch_id, shift_id, currency, total_minor, tax_minor) ' +
        'VALUES ($1, $2, $3, $4, $5, $6, $7, $8)',
      [
        payload.transactionId,
        payload.idempotencyKey,
        payload.businessId,
        payload.branchId,
        payload.shiftId,
        payload.currency,
        payload.totalMinor,
        payload.taxMinor,
      ],
    );

    await client.query('COMMIT');
    return { status: 'COMMITTED', transactionId: payload.transactionId };
  } catch (err) {
    await client.query('ROLLBACK');
    throw err;
  }
}

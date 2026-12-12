import 'dart:convert';
import 'package:sqflite/sqflite.dart';
import '../../domain/models/pos_models.dart';
import '../../domain/engines/payment_operation_store.dart';

class ConflictRecord {
  const ConflictRecord({
    required this.id,
    required this.businessId,
    required this.outboxId,
    required this.reason,
    required this.localSnapshotJson,
    required this.serverSnapshotJson,
    required this.resolutionStatus,
  });

  final String id;
  final String businessId;
  final String outboxId;
  final String reason;
  final String localSnapshotJson;
  final String serverSnapshotJson;
  final String resolutionStatus;
}

/// Offline-first SQLite repository guaranteeing tenant isolation, atomic stock
/// deduction + sale persistence + outbox enqueue, and duplicate/conflict handling.
class OfflineSqliteRepository implements PaymentOperationStore {
  OfflineSqliteRepository(this._db);
  final Database _db;


/// Immutable payment intent persisted before a provider call. Reusing a tenant
/// idempotency key with different financial details is a hard conflict.
Future<void> preparePaymentOperation({
  required String operationId,
  required String businessId,
  required String branchId,
  required String saleId,
  required String idempotencyKey,
  required String methodCode,
  required int amountMinor,
  required String currency,
}) async {
  if (idempotencyKey.trim().isEmpty || amountMinor <= 0 || methodCode.trim().isEmpty) {
    throw ArgumentError('Payment intent requires key, method and positive amount');
  }
  await _db.transaction((txn) async {
    final now = DateTime.now().millisecondsSinceEpoch;
    final existing = await txn.query('payment_operations',
      where: 'business_id = ? AND idempotency_key = ?',
      whereArgs: [businessId, idempotencyKey], limit: 1);
    if (existing.isNotEmpty) {
      final row = existing.single;
      final same = row['id'] == operationId && row['branch_id'] == branchId &&
          row['sale_id'] == saleId && row['method_code'] == methodCode &&
          row['amount_minor'] == amountMinor && row['currency'] == currency;
      if (!same) {
        throw StateError('PAYMENT_IDEMPOTENCY_CONFLICT: intent key already binds different details');
      }
      return;
    }
    await txn.insert('payment_operations', {
      'id': operationId, 'business_id': businessId, 'branch_id': branchId,
      'sale_id': saleId, 'idempotency_key': idempotencyKey,
      'method_code': methodCode, 'amount_minor': amountMinor, 'currency': currency,
      'state': 'PREPARED', 'gateway_configured': 0, 'external_reference': '',
      'response_message': '', 'created_at_ms': now, 'updated_at_ms': now,
    });
  });
}

/// Record provider outcome. UNKNOWN is intentionally durable for timeouts or
/// ambiguous responses; do not treat it as declined or initiate a fresh key.
Future<int> recordPaymentOperationOutcome({
  required String businessId,
  required String idempotencyKey,
  required String state,
  required bool gatewayConfigured,
  required String externalReference,
  required String responseMessage,
}) {
  const allowed = {'CONFIRMED', 'DECLINED', 'UNKNOWN'};
  if (!allowed.contains(state)) throw ArgumentError.value(state, 'state');
  return _db.update('payment_operations', {
    'state': state,
    'gateway_configured': gatewayConfigured ? 1 : 0,
    'external_reference': externalReference,
    'response_message': responseMessage,
    'updated_at_ms': DateTime.now().millisecondsSinceEpoch,
  }, where: 'business_id = ? AND idempotency_key = ? AND state IN (?, ?, ?)',
     whereArgs: [businessId, idempotencyKey, 'PREPARED', 'UNKNOWN', state]);
}

/// Recovery queue for prepared/ambiguous operations, scoped to a tenant.
Future<List<Map<String, Object?>>> listRecoverablePaymentOperations(String businessId) {
  return _db.query('payment_operations',
    where: 'business_id = ? AND state IN (?, ?)',
    whereArgs: [businessId, 'PREPARED', 'UNKNOWN'],
    orderBy: 'created_at_ms ASC');
}

  @override
  Future<List<Map<String, Object?>>> listRecoverablePaymentOperations(String businessId) {
    return _db.query(
      'payment_operations',
      where: 'business_id = ? AND state IN (?, ?)',
      whereArgs: [businessId, 'PREPARED', 'UNKNOWN'],
      orderBy: 'created_at_ms ASC',
    );
  }

  Future<void> upsertProduct(ProductModel p) async {
    await _db.insert(
      'products',
      {
        'id': p.id,
        'business_id': p.businessId,
        'branch_id': p.branchId,
        'sku': p.sku,
        'barcode': p.barcode,
        'name': p.name,
        'category': p.category,
        'unit': p.unit,
        'cost_minor': p.costMinor,
        'price_minor': p.priceMinor,
        'tax_rate_bps': p.taxRateBps,
        'stock_qty': p.stockQty,
        'min_stock_level': p.minStockLevel,
        'is_active': p.isActive ? 1 : 0,
        'updated_at_ms': DateTime.now().millisecondsSinceEpoch,
      },
      conflictAlgorithm: ConflictAlgorithm.replace,
    );
  }

  Future<List<ProductModel>> listProductsForTenant({
    required String businessId,
    required String branchId,
  }) async {
    final rows = await _db.query(
      'products',
      where: 'business_id = ? AND branch_id = ? AND is_active = 1',
      whereArgs: [businessId, branchId],
      orderBy: 'name ASC',
    );
    return rows
        .map(
          (r) => ProductModel(
            id: r['id'] as String,
            businessId: r['business_id'] as String,
            branchId: r['branch_id'] as String,
            sku: r['sku'] as String,
            barcode: (r['barcode'] as String?) ?? '',
            name: r['name'] as String,
            category: (r['category'] as String?) ?? 'General',
            unit: (r['unit'] as String?) ?? 'pcs',
            costMinor: r['cost_minor'] as int,
            priceMinor: r['price_minor'] as int,
            taxRateBps: r['tax_rate_bps'] as int,
            stockQty: r['stock_qty'] as int,
            minStockLevel: r['min_stock_level'] as int,
            isActive: (r['is_active'] as int) == 1,
          ),
        )
        .toList();
  }

  Future<void> commitAtomicSaleAndQueue({
    required String businessId,
    required String branchId,
    required String shiftId,
    required String cashierId,
    required String currency,
    required List<CartLineItem> items,
    required CompletedSaleResult sale,
  }) async {
    await _db.transaction((txn) async {
      final nowMs = DateTime.now().millisecondsSinceEpoch;
      final existing = await txn.query(
        'pos_transactions',
        where: 'idempotency_key = ?',
        whereArgs: [sale.idempotencyKey],
      );
      if (existing.isNotEmpty) {
        final prior = existing.single;
        final sameHeader = prior['id'] == sale.transactionId &&
            prior['business_id'] == businessId &&
            prior['branch_id'] == branchId &&
            prior['shift_id'] == shiftId &&
            prior['cashier_id'] == cashierId &&
            prior['currency'] == currency &&
            prior['subtotal_minor'] == sale.subtotalMinor &&
            prior['discount_minor'] == sale.discountMinor &&
            prior['tax_minor'] == sale.taxMinor &&
            prior['total_minor'] == sale.totalMinor &&
            prior['paid_minor'] == sale.paidConfirmedMinor &&
            prior['balance_due_minor'] == sale.balanceDueMinor;

        final priorLines = await txn.query(
          'pos_transaction_lines',
          where: 'transaction_id = ?',
          whereArgs: [sale.transactionId],
        );
        final expectedLines = items.map((l) =>
          '${l.product.id}|${l.product.sku}|${l.quantity}|${l.product.priceMinor}|${l.taxMinor}|${l.lineTotalMinor}'
        ).toList()..sort();
        final storedLines = priorLines.map((l) =>
          '${l['product_id']}|${l['sku']}|${l['quantity']}|${l['unit_price_minor']}|${l['tax_minor']}|${l['line_total_minor']}'
        ).toList()..sort();

        final priorPayments = await txn.query(
          'payment_allocations',
          where: 'transaction_id = ?',
          whereArgs: [sale.transactionId],
        );
        final expectedPayments = sale.allocations.map((a) =>
          '${a.idempotencyKey}|${a.methodCode}|${a.amountMinor}|${a.externalReference}|${a.confirmed ? 1 : 0}|${a.status}'
        ).toList()..sort();
        final storedPayments = priorPayments.map((a) =>
          '${a['idempotency_key']}|${a['method_code']}|${a['amount_minor']}|${a['external_reference']}|${a['confirmed']}|${a['status']}'
        ).toList()..sort();

        if (!sameHeader ||
            expectedLines.length != storedLines.length ||
            expectedLines.join(';') != storedLines.join(';') ||
            expectedPayments.length != storedPayments.length ||
            expectedPayments.join(';') != storedPayments.join(';')) {
          throw StateError('IDEMPOTENCY_CONFLICT: key already belongs to a different tenant or sale payload');
        }
        return; // Exact durable replay: no second stock deduction or outbox event.
      }

      for (final line in items) {
        final updated = await txn.rawUpdate(
          'UPDATE products SET stock_qty = stock_qty - ?, updated_at_ms = ? '
          'WHERE id = ? AND business_id = ? AND branch_id = ? AND stock_qty >= ?',
          [line.quantity, nowMs, line.product.id, businessId, branchId, line.quantity],
        );
        if (updated != 1) {
          throw StateError('Atomic stock deduction failed for ${line.product.sku}');
        }
      }

      await txn.insert('pos_transactions', {
        'id': sale.transactionId,
        'idempotency_key': sale.idempotencyKey,
        'business_id': businessId,
        'branch_id': branchId,
        'shift_id': shiftId,
        'cashier_id': cashierId,
        'lifecycle_stage': sale.stageReached.name,
        'currency': currency,
        'subtotal_minor': sale.subtotalMinor,
        'discount_minor': sale.discountMinor,
        'tax_minor': sale.taxMinor,
        'total_minor': sale.totalMinor,
        'paid_minor': sale.paidConfirmedMinor,
        'balance_due_minor': sale.balanceDueMinor,
        'receipt_number': sale.receiptNumber,
        'sync_status': sale.syncState.name.toUpperCase(),
        'created_at_ms': nowMs,
      });

      for (var i = 0; i < items.length; i++) {
        final l = items[i];
        await txn.insert('pos_transaction_lines', {
          'id': '${sale.transactionId}_line_$i',
          'transaction_id': sale.transactionId,
          'product_id': l.product.id,
          'sku': l.product.sku,
          'product_name': l.product.name,
          'quantity': l.quantity,
          'unit_price_minor': l.product.priceMinor,
          'tax_minor': l.taxMinor,
          'line_total_minor': l.lineTotalMinor,
        });
      }

      for (var i = 0; i < sale.allocations.length; i++) {
        final a = sale.allocations[i];
        await txn.insert('payment_allocations', {
          'id': '${sale.transactionId}_pay_$i',
          'transaction_id': sale.transactionId,
          'idempotency_key': a.idempotencyKey,
          'method_code': a.methodCode,
          'amount_minor': a.amountMinor,
          'external_reference': a.externalReference,
          'confirmed': a.confirmed ? 1 : 0,
          'gateway_configured': a.gatewayConfigured ? 1 : 0,
          'status': a.status,
          'created_at_ms': nowMs,
        });
      }

      for (var i = 0; i < sale.journalPostings.length; i++) {
        final j = sale.journalPostings[i];
        await txn.insert('journal_entries', {
          'id': '${sale.transactionId}_jr_$i',
          'business_id': businessId,
          'transaction_id': sale.transactionId,
          'account_code': j.accountCode,
          'account_name': j.accountName,
          'debit_minor': j.debitMinor,
          'credit_minor': j.creditMinor,
          'currency': currency,
          'posted_at_ms': nowMs,
        });
      }

      await txn.insert('sync_outbox', {
        'id': 'outbox_${sale.transactionId}',
        'business_id': businessId,
        'entity_type': 'POS_SALE',
        'entity_id': sale.transactionId,
        'idempotency_key': sale.idempotencyKey,
        'payload_json': jsonEncode({
          'transactionId': sale.transactionId,
          'receiptNumber': sale.receiptNumber,
          'totalMinor': sale.totalMinor,
          'currency': currency,
        }),
        'retry_count': 0,
        'status': 'QUEUED',
        'last_error': '',
        'created_at_ms': nowMs,
      });
    });
  }

  Future<List<Map<String, Object?>>> listPendingOutbox(String businessId) {
    return _db.query(
      'sync_outbox',
      where: 'business_id = ? AND status IN (?, ?)',
      whereArgs: [businessId, 'QUEUED', 'FAILED_RETRYABLE'],
      orderBy: 'created_at_ms ASC',
    );
  }

  /// Marks a queued outbox row acknowledged only after the remote endpoint confirms it.
  /// Tenant-scoped predicates prevent a caller from acknowledging another business' row.
  Future<int> acknowledgeOutbox({
    required String outboxId,
    required String businessId,
  }) {
    return _db.update(
      'sync_outbox',
      {'status': 'SYNCED', 'last_error': ''},
      where: 'id = ? AND business_id = ? AND status IN (?, ?)',
      whereArgs: [outboxId, businessId, 'QUEUED', 'FAILED_RETRYABLE'],
    );
  }

  /// Preserves the event for retry when upload fails or the response is uncertain.
  Future<int> markOutboxRetryable({
    required String outboxId,
    required String businessId,
    required String error,
  }) {
    return _db.rawUpdate(
      'UPDATE sync_outbox SET status = ?, retry_count = retry_count + 1, last_error = ? '
      'WHERE id = ? AND business_id = ? AND status IN (?, ?)',
      ['FAILED_RETRYABLE', error, outboxId, businessId, 'QUEUED', 'FAILED_RETRYABLE'],
    );
  }

  Future<void> recordSyncConflict(ConflictRecord conflict) async {
    await _db.transaction((txn) async {
      await txn.update(
        'sync_outbox',
        {'status': 'CONFLICT', 'last_error': conflict.reason},
        where: 'id = ? AND business_id = ?',
        whereArgs: [conflict.outboxId, conflict.businessId],
      );
      await txn.insert('sync_conflict_log', {
        'id': conflict.id,
        'business_id': conflict.businessId,
        'outbox_id': conflict.outboxId,
        'conflict_reason': conflict.reason,
        'local_snapshot_json': conflict.localSnapshotJson,
        'server_snapshot_json': conflict.serverSnapshotJson,
        'resolution_status': conflict.resolutionStatus,
        'created_at_ms': DateTime.now().millisecondsSinceEpoch,
      });
    });
  }
}

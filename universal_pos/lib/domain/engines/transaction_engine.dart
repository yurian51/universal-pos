import 'dart:convert';
import 'package:crypto/crypto.dart';
import '../../core/security/rbac_guard.dart';
import '../../integrations/pigeon_generated/universal_pos_bridges.g.dart';
import '../models/pos_models.dart';
import 'document_numbering.dart';
import 'payment_operation_store.dart';

class PosTransactionException implements Exception {
  PosTransactionException(this.code, this.message);
  final String code;
  final String message;

  @override
  String toString() => 'PosTransactionException($code): $message';
}

/// Executes the 9-stage enterprise POS transaction pipeline:
/// 1. CART -> 2. PRICE_VALIDATION -> 3. TAX_CALCULATION -> 4. PAYMENT_INITIATION ->
/// 5. PAYMENT_CONFIRMATION -> 6. RECEIPT_GENERATION -> 7. INVENTORY_UPDATE ->
/// 8. ACCOUNTING_POSTING -> 9. RECONCILIATION
class PosTransactionEngine {
  PosTransactionEngine({this.documentNumbers, this.paymentOperationStore});

  /// When provided, receipts get sequential numbers; otherwise the legacy
  /// transaction-id based receipt number is used.
  final DocumentNumberService? documentNumbers;
  /// Inject the SQLite-backed store in production to enable crash recovery.
  final PaymentOperationStore? paymentOperationStore;

  final Map<String, CompletedSaleResult> _idempotencyCache = {};
  final Map<String, String> _idempotencyFingerprints = {};

  Future<CompletedSaleResult> executeSale({
    required String transactionId,
    required String idempotencyKey,
    required String businessId,
    required String branchId,
    required CashShiftModel? activeShift,
    required PosRole actorRole,
    required List<CartLineItem> items,
    required List<PaymentSplitRequest> payments,
    required String currency,
    required PaymentTerminalBridge paymentBridge,
    required bool isOnline,
  }) async {
    RbacGuard.assertPermission(actorRole, PosPermission.processSale);

    if (idempotencyKey.trim().isEmpty) {
      throw PosTransactionException('INVALID_IDEMPOTENCY', 'idempotencyKey must not be empty');
    }
    if (activeShift == null || activeShift.status != 'OPEN') {
      throw PosTransactionException('SHIFT_CLOSED', 'An open cash shift is required to finalize a sale');
    }

    if (activeShift.businessId != businessId || activeShift.branchId != branchId) {
      throw PosTransactionException(
        'SHIFT_TENANT_MISMATCH',
        'The active shift does not belong to the requested business and branch',
      );
    }

    // Idempotency keys are tenant-scoped. A replay must match the original
    // payload and the original transaction ID; otherwise reject as a conflict.
    final scopedIdempotencyKey = '$businessId|$idempotencyKey';
    final fingerprint = _computeFingerprint(businessId, branchId, activeShift.id, items, payments, currency);
    if (_idempotencyCache.containsKey(scopedIdempotencyKey)) {
      if (_idempotencyFingerprints[scopedIdempotencyKey] != fingerprint ||
          _idempotencyCache[scopedIdempotencyKey]!.transactionId != transactionId) {
        throw PosTransactionException(
          'IDEMPOTENCY_CONFLICT',
          'Idempotency key was already used for a different transaction or payload',
        );
      }
      return _idempotencyCache[scopedIdempotencyKey]!;
    }

    // Stage 1 & 2: CART + PRICE_VALIDATION
    if (items.isEmpty) {
      throw PosTransactionException('EMPTY_CART', 'Cannot checkout with an empty cart');
    }
    var stage = TransactionLifecycleStage.priceValidation;
    int subtotalMinor = 0;
    int totalDiscountMinor = 0;
    final requestedByProduct = <String, int>{};
    for (final line in items) {
      if (line.product.businessId != businessId || line.product.branchId != branchId) {
        throw PosTransactionException(
          'PRODUCT_TENANT_MISMATCH',
          'Product ${line.product.sku} does not belong to the sale business and branch',
        );
      }
      if (line.quantity <= 0) {
        throw PosTransactionException('INVALID_QTY', 'Quantity for ${line.product.name} must be > 0');
      }
      final aggregateQty = (requestedByProduct[line.product.id] ?? 0) + line.quantity;
      requestedByProduct[line.product.id] = aggregateQty;
      if (aggregateQty > line.product.stockQty) {
        throw PosTransactionException(
          'INSUFFICIENT_STOCK',
          'Insufficient stock for ${line.product.name}: available ${line.product.stockQty}, requested ${aggregateQty}',
        );
      }
      if (line.product.priceMinor < 0) {
        throw PosTransactionException('NEGATIVE_PRICE', 'Invalid unit price for ${line.product.name}');
      }
      if (line.discountMinor > 0) {
        RbacGuard.assertPermission(actorRole, PosPermission.applyDiscount);
      }
      subtotalMinor += line.grossMinor;
      totalDiscountMinor += line.discountMinor.clamp(0, line.grossMinor);
    }

    // Stage 3: TAX_CALCULATION
    stage = TransactionLifecycleStage.taxCalculation;
    final int totalTaxMinor = items.fold(0, (acc, line) => acc + line.taxMinor);
    final int totalMinor = (subtotalMinor - totalDiscountMinor) + totalTaxMinor;

    // Stage 4 & 5: PAYMENT_INITIATION + PAYMENT_CONFIRMATION
    stage = TransactionLifecycleStage.paymentInitiation;
    if (payments.isEmpty) {
      throw PosTransactionException('NO_PAYMENT', 'At least one payment split is required');
    }

    // Validate the complete tender before contacting any payment provider.
    // The current model has no explicit change/refund field, so over-tender
    // cannot be safely represented; credit must be entered as a split too.
    final paymentKeys = <String>{};
    for (final split in payments) {
      if (split.idempotencyKey.trim().isEmpty || !paymentKeys.add(split.idempotencyKey)) {
        throw PosTransactionException(
          'INVALID_PAYMENT_IDEMPOTENCY',
          'Each payment split must have a non-empty, unique idempotency key',
        );
      }
      if (split.methodCode.trim().isEmpty || split.amountMinor <= 0) {
        throw PosTransactionException(
          'INVALID_PAYMENT',
          'Payment method must be specified and each split amount must be positive',
        );
      }
      RbacGuard.assertNoRawCardSecrets(
        rawCardNumber: split.rawCardNumber,
        rawCvv: split.rawCvv,
      );
    }

    final tenderedTotal = payments.fold<int>(0, (sum, split) => sum + split.amountMinor);
    if (tenderedTotal < totalMinor) {
      throw PosTransactionException(
        'UNDERPAYMENT',
        'Tendered ${tenderedTotal} is less than total ${totalMinor}; no payment was initiated',
      );
    }
    if (tenderedTotal > totalMinor) {
      throw PosTransactionException(
        'OVERPAYMENT_UNSUPPORTED',
        'Tendered ${tenderedTotal} exceeds total ${totalMinor}; change handling is not modeled',
      );
    }

    final allocations = <RecordedPaymentAllocation>[];
    int confirmedPaid = 0;

    for (final split in payments) {
      final operationId = '${transactionId}_${split.idempotencyKey}';
      final operationStore = paymentOperationStore;
      if (operationStore != null) {
        await operationStore.preparePaymentOperation(
          operationId: operationId, businessId: businessId, branchId: branchId,
          saleId: transactionId, idempotencyKey: split.idempotencyKey,
          methodCode: split.methodCode, amountMinor: split.amountMinor, currency: currency,
        );
      }
      TerminalTransactionResponse res;
      try {
        res = await paymentBridge.initiateCharge(
          TerminalChargeRequest(
            operationId: operationId, idempotencyKey: split.idempotencyKey,
            saleId: transactionId, paymentMethodCode: split.methodCode,
            amountMinor: split.amountMinor, currency: currency, reference: split.reference,
            rawCardNumber: split.rawCardNumber, rawCvv: split.rawCvv,
          ),
        );
      } catch (error) {
        if (operationStore != null) {
          await operationStore.recordPaymentOperationOutcome(
            businessId: businessId, idempotencyKey: split.idempotencyKey,
            state: 'UNKNOWN', gatewayConfigured: true, externalReference: '',
            responseMessage: error.toString(),
          );
        }
        rethrow;
      }
      if (operationStore != null) {
        final status = res.confirmed ? 'CONFIRMED' :
          ((res.error?.retryable == true || res.status.toUpperCase().contains('PENDING') ||
            res.status.toUpperCase().contains('UNKNOWN')) ? 'UNKNOWN' : 'DECLINED');
        await operationStore.recordPaymentOperationOutcome(
          businessId: businessId, idempotencyKey: split.idempotencyKey, state: status,
          gatewayConfigured: res.gatewayConfigured, externalReference: res.externalReference,
          responseMessage: res.message,
        );
      }
      if (res.error?.code == BridgeErrorCode.securityViolation) {
        throw SecurityViolationException('PCI_BLOCKED', res.error!.message);
      }
      if (res.error?.code == BridgeErrorCode.idempotencyConflict) {
        throw PosTransactionException('IDEMPOTENCY_CONFLICT', res.error!.message);
      }
      if (res.confirmed) {
        confirmedPaid += split.amountMinor;
      }
      allocations.add(
        RecordedPaymentAllocation(
          idempotencyKey: split.idempotencyKey,
          methodCode: split.methodCode,
          amountMinor: split.amountMinor,
          confirmed: res.confirmed,
          gatewayConfigured: res.gatewayConfigured,
          status: res.status,
          externalReference: res.externalReference,
          message: res.message,
        ),
      );
    }

    stage = TransactionLifecycleStage.paymentConfirmation;

    // Stage 6: RECEIPT_GENERATION
    stage = TransactionLifecycleStage.receiptGeneration;
    final numbers = documentNumbers;
    final receiptNumber = numbers != null
        ? await numbers.next(
            businessId: businessId,
            branchId: branchId,
            type: isOnline ? DocumentType.receipt : DocumentType.offlineSale,
          )
        : 'RCP-${transactionId.toUpperCase().substring(0, transactionId.length.clamp(0, 8))}';
    final sigInput = '$businessId|$receiptNumber|$totalMinor|$currency|$idempotencyKey';
    final sigShort = sha256.convert(utf8.encode(sigInput)).toString().substring(0, 12).toUpperCase();
    final qrPayload = 'UPOS|REC|$businessId|$receiptNumber|$totalMinor|$currency|$sigShort';

    // Stage 7: INVENTORY_UPDATE (validated atomically before commit)
    stage = TransactionLifecycleStage.inventoryUpdate;

    // Stage 8: ACCOUNTING_POSTING (double-entry balanced ledger)
    stage = TransactionLifecycleStage.accountingPosting;
    final cogsMinor = items.fold(0, (sum, l) => sum + (l.product.costMinor * l.quantity));
    final netRevenueMinor = (subtotalMinor - totalDiscountMinor).clamp(0, subtotalMinor);
    final postings = <JournalPosting>[
      JournalPosting(
        accountCode: confirmedPaid >= totalMinor ? '1010' : '1120',
        accountName: confirmedPaid >= totalMinor ? 'Cash / Settlement Clearing' : 'Accounts Receivable / Pending Settlement',
        debitMinor: totalMinor,
      ),
      JournalPosting(
        accountCode: '4010',
        accountName: 'Sales Revenue',
        creditMinor: netRevenueMinor,
      ),
      if (totalTaxMinor > 0)
        JournalPosting(
          accountCode: '2150',
          accountName: 'Output VAT / Tax Payable',
          creditMinor: totalTaxMinor,
        ),
      if (cogsMinor > 0) ...[
        JournalPosting(
          accountCode: '5010',
          accountName: 'Cost of Goods Sold',
          debitMinor: cogsMinor,
        ),
        JournalPosting(
          accountCode: '1200',
          accountName: 'Inventory Asset',
          creditMinor: cogsMinor,
        ),
      ],
    ];

    // Stage 9: RECONCILIATION
    stage = TransactionLifecycleStage.reconciliation;
    final balanceDue = (totalMinor - confirmedPaid).clamp(0, totalMinor);
    final syncState = isOnline && balanceDue == 0 ? SyncState.queued : SyncState.localOnly;

    final result = CompletedSaleResult(
      transactionId: transactionId,
      idempotencyKey: idempotencyKey,
      receiptNumber: receiptNumber,
      qrVerificationPayload: qrPayload,
      stageReached: stage,
      subtotalMinor: subtotalMinor,
      discountMinor: totalDiscountMinor,
      taxMinor: totalTaxMinor,
      totalMinor: totalMinor,
      paidConfirmedMinor: confirmedPaid,
      balanceDueMinor: balanceDue,
      allocations: allocations,
      journalPostings: postings,
      syncState: syncState,
    );

    _idempotencyCache[scopedIdempotencyKey] = result;
    _idempotencyFingerprints[scopedIdempotencyKey] = fingerprint;
    return result;
  }

  Future<TerminalTransactionResponse> processRefund({
    required PosRole actorRole,
    required String operationId,
    required String idempotencyKey,
    required String originalTransactionRef,
    required int amountMinor,
    required String currency,
    required String reason,
    required PaymentTerminalBridge paymentBridge,
  }) async {
    RbacGuard.assertPermission(actorRole, PosPermission.voidOrRefund);
    if (reason.trim().isEmpty) {
      throw PosTransactionException('REASON_REQUIRED', 'Refund reason is mandatory for audit compliance');
    }
    return paymentBridge.initiateRefund(
      operationId,
      idempotencyKey,
      originalTransactionRef,
      amountMinor,
      currency,
      reason,
    );
  }

  String _computeFingerprint(
    String businessId,
    String branchId,
    String shiftId,
    List<CartLineItem> items,
    List<PaymentSplitRequest> payments,
    String currency,
  ) {
    // Include all material financial inputs; never include raw card secrets.
    final itemPart = items
        .map((e) =>
            '${e.product.id}:${e.quantity}:${e.discountMinor}:${e.product.priceMinor}:${e.product.costMinor}:${e.product.taxRateBps}')
        .toList()
      ..sort();
    final payPart = payments
        .map((p) => '${p.idempotencyKey}:${p.methodCode}:${p.amountMinor}:${p.reference}')
        .toList()
      ..sort();
    return '$businessId|$branchId|$shiftId|$currency|$itemPart|$payPart';
  }
}

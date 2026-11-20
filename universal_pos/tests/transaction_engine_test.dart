import 'package:flutter_test/flutter_test.dart';
import 'package:universal_pos/core/security/rbac_guard.dart';
import 'package:universal_pos/domain/engines/transaction_engine.dart';
import 'package:universal_pos/domain/models/pos_models.dart';
import 'package:universal_pos/integrations/pigeon_generated/universal_pos_bridges.g.dart';

class _FakePaymentBridge implements PaymentTerminalBridge {
  @override
  bool cancel(String operationId) => true;

  @override
  Future<TerminalTransactionResponse> getTerminalStatus(String operationId, String paymentMethodCode) async {
    return TerminalTransactionResponse(
      operationId: operationId,
      idempotencyKey: '',
      confirmed: false,
      status: paymentMethodCode == 'CASH' ? 'LOCAL_MANUAL' : 'NOT_CONFIGURED',
      gatewayConfigured: paymentMethodCode == 'CASH',
    );
  }

  @override
  Future<TerminalTransactionResponse> initiateCharge(TerminalChargeRequest request) async {
    RbacGuard.assertNoRawCardSecrets(rawCardNumber: request.rawCardNumber, rawCvv: request.rawCvv);
    if (request.paymentMethodCode == 'CASH') {
      return TerminalTransactionResponse(
        operationId: request.operationId,
        idempotencyKey: request.idempotencyKey,
        confirmed: true,
        status: 'CONFIRMED',
        gatewayConfigured: true,
        externalReference: 'CASH-${request.saleId}',
      );
    }
    return TerminalTransactionResponse(
      operationId: request.operationId,
      idempotencyKey: request.idempotencyKey,
      confirmed: false,
      status: 'PENDING_VERIFICATION',
      gatewayConfigured: false,
      externalReference: 'PENDING-${request.saleId}',
      message: 'Gateway not configured',
    );
  }

  @override
  Future<TerminalTransactionResponse> initiateRefund(
    String operationId,
    String idempotencyKey,
    String originalTransactionRef,
    int amountMinor,
    String currency,
    String reason,
  ) async {
    return TerminalTransactionResponse(
      operationId: operationId,
      idempotencyKey: idempotencyKey,
      confirmed: originalTransactionRef.startsWith('CASH-'),
      status: originalTransactionRef.startsWith('CASH-') ? 'REVERSED' : 'PENDING_VERIFICATION',
      gatewayConfigured: originalTransactionRef.startsWith('CASH-'),
    );
  }
}

void main() {
  const product = ProductModel(
    id: 'prd-1',
    businessId: 'biz-tz',
    branchId: 'br-dar',
    sku: 'SKU-1',
    name: 'Test Item',
    costMinor: 1000,
    priceMinor: 2000,
    taxRateBps: 1800,
    stockQty: 10,
  );
  const shift = CashShiftModel(
    id: 'shift-1',
    businessId: 'biz-tz',
    branchId: 'br-dar',
    cashierId: 'u-1',
    openingFloatMinor: 10000,
    status: 'OPEN',
  );

  test('executes 9-stage sale, balances journal entries, and enforces idempotency', () async {
    final engine = PosTransactionEngine();
    final bridge = _FakePaymentBridge();
    const lines = [CartLineItem(product: product, quantity: 2)];
    final totalWithTax = lines.first.lineTotalMinor; // 4000 + 720 = 4720

    final first = await engine.executeSale(
      transactionId: 'tx-100',
      idempotencyKey: 'idem-100',
      businessId: 'biz-tz',
      branchId: 'br-dar',
      activeShift: shift,
      actorRole: PosRole.cashier,
      items: lines,
      payments: [
        PaymentSplitRequest(
          idempotencyKey: 'pay-100',
          methodCode: 'CASH',
          amountMinor: totalWithTax,
        ),
      ],
      currency: 'TZS',
      paymentBridge: bridge,
      isOnline: true,
    );

    expect(first.stageReached, TransactionLifecycleStage.reconciliation);
    expect(first.totalMinor, 4720);
    expect(first.balanceDueMinor, 0);

    final debits = first.journalPostings.fold<int>(0, (s, p) => s + p.debitMinor);
    final credits = first.journalPostings.fold<int>(0, (s, p) => s + p.creditMinor);
    expect(debits, credits);

    final replay = await engine.executeSale(
      transactionId: 'tx-100-retry',
      idempotencyKey: 'idem-100',
      businessId: 'biz-tz',
      branchId: 'br-dar',
      activeShift: shift,
      actorRole: PosRole.cashier,
      items: lines,
      payments: [
        PaymentSplitRequest(
          idempotencyKey: 'pay-100',
          methodCode: 'CASH',
          amountMinor: totalWithTax,
        ),
      ],
      currency: 'TZS',
      paymentBridge: bridge,
      isOnline: true,
    );
    expect(replay.transactionId, first.transactionId);

    expect(
      () => engine.executeSale(
        transactionId: 'tx-100-tamper',
        idempotencyKey: 'idem-100',
        businessId: 'biz-tz',
        branchId: 'br-dar',
        activeShift: shift,
        actorRole: PosRole.cashier,
        items: const [CartLineItem(product: product, quantity: 3)],
        payments: const [
          PaymentSplitRequest(idempotencyKey: 'pay-t', methodCode: 'CASH', amountMinor: 7080),
        ],
        currency: 'TZS',
        paymentBridge: bridge,
        isOnline: true,
      ),
      throwsA(isA<PosTransactionException>()),
    );
  });

  test('blocks PCI raw card numbers and RBAC unauthorized refunds', () async {
    final engine = PosTransactionEngine();
    final bridge = _FakePaymentBridge();

    expect(
      () => RbacGuard.assertPermission(PosRole.cashier, PosPermission.voidOrRefund),
      throwsA(isA<SecurityViolationException>()),
    );

    expect(
      () => engine.executeSale(
        transactionId: 'tx-pci',
        idempotencyKey: 'idem-pci',
        businessId: 'biz-tz',
        branchId: 'br-dar',
        activeShift: shift,
        actorRole: PosRole.cashier,
        items: const [CartLineItem(product: product, quantity: 1)],
        payments: const [
          PaymentSplitRequest(
            idempotencyKey: 'pay-pci',
            methodCode: 'CARD',
            amountMinor: 2360,
            rawCardNumber: '4111111111111111',
          ),
        ],
        currency: 'TZS',
        paymentBridge: bridge,
        isOnline: true,
      ),
      throwsA(isA<SecurityViolationException>()),
    );
  });
}

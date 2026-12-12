import 'package:flutter_test/flutter_test.dart';
import 'package:universal_pos/domain/engines/transaction_engine.dart';
import 'package:universal_pos/domain/engines/payment_operation_store.dart';
import 'package:universal_pos/domain/models/pos_models.dart';
import 'package:universal_pos/core/security/rbac_guard.dart';
import 'package:universal_pos/integrations/pigeon_generated/universal_pos_bridges.g.dart';

class _ConfirmedPaymentBridge implements PaymentTerminalBridge {
  int chargeCalls = 0;
  @override
  Future<TerminalTransactionResponse> getTerminalStatus(
    String operationId,
    String paymentMethodCode,
  ) async =>
      TerminalTransactionResponse(
        operationId: operationId,
        idempotencyKey: '',
        confirmed: true,
        status: 'CONFIRMED',
        gatewayConfigured: true,
      );

  @override
  Future<TerminalTransactionResponse> initiateCharge(
    TerminalChargeRequest request,
  ) async {
    chargeCalls++;
    return TerminalTransactionResponse(
        operationId: request.operationId,
        idempotencyKey: request.idempotencyKey,
        confirmed: true,
        status: 'CONFIRMED',
        gatewayConfigured: true,
        externalReference: 'TEST-PAYMENT',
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
  ) async =>
      TerminalTransactionResponse(
        operationId: operationId,
        idempotencyKey: idempotencyKey,
        confirmed: true,
        status: 'CONFIRMED',
        gatewayConfigured: true,
      );

  @override
  bool cancel(String operationId) => true;
}

class _MemoryPaymentOperationStore implements PaymentOperationStore {
  final events = <String>[];
  @override
  Future<void> preparePaymentOperation({
    required String operationId, required String businessId, required String branchId,
    required String saleId, required String idempotencyKey, required String methodCode,
    required int amountMinor, required String currency,
  }) async { events.add('PREPARED:$idempotencyKey'); }
  @override
  Future<int> recordPaymentOperationOutcome({
    required String businessId, required String idempotencyKey, required String state,
    required bool gatewayConfigured, required String externalReference, required String responseMessage,
  }) async { events.add('$state:$idempotencyKey'); return 1; }
}

void main() {
  const shift = CashShiftModel(
    id: 'shift-1',
    businessId: 'business-1',
    branchId: 'branch-1',
    cashierId: 'cashier-1',
    openingFloatMinor: 50000,
    status: 'OPEN',
  );

  const product = ProductModel(
    id: 'product-1',
    businessId: 'business-1',
    branchId: 'branch-1',
    sku: 'SKU-1',
    name: 'Test product',
    costMinor: 400,
    priceMinor: 1000,
    taxRateBps: 1800,
    stockQty: 2,
  );

  test('journals durable payment intent before gateway and confirmed outcome after', () async {
    final store = _MemoryPaymentOperationStore();
    final bridge = _ConfirmedPaymentBridge();
    final engine = PosTransactionEngine(paymentOperationStore: store);
    await engine.executeSale(
      transactionId: 'tx-journal', idempotencyKey: 'idem-journal',
      businessId: 'business-1', branchId: 'branch-1', activeShift: shift,
      actorRole: PosRole.owner,
      items: const [CartLineItem(product: product, quantity: 1)],
      payments: const [PaymentSplitRequest(
        idempotencyKey: 'pay-journal', methodCode: 'CASH', amountMinor: 1180,
      )],
      currency: 'TZS', paymentBridge: bridge, isOnline: true,
    );
    expect(store.events, ['PREPARED:pay-journal', 'CONFIRMED:pay-journal']);
    expect(bridge.chargeCalls, 1);
  });

  test('rejects underpayment before calling payment bridge', () async {
    final engine = PosTransactionEngine();
    final bridge = _ConfirmedPaymentBridge();
    await expectLater(
      engine.executeSale(
        transactionId: 'tx-preflight-underpay',
        idempotencyKey: 'idem-preflight-underpay',
        businessId: 'business-1',
        branchId: 'branch-1',
        activeShift: shift,
        actorRole: PosRole.owner,
        items: const [CartLineItem(product: product, quantity: 1)],
        payments: const [
          PaymentSplitRequest(
            idempotencyKey: 'pay-preflight-underpay',
            methodCode: 'CASH',
            amountMinor: 1000,
          ),
        ],
        currency: 'TZS',
        paymentBridge: bridge,
        isOnline: true,
      ),
      throwsA(isA<PosTransactionException>().having(
        (error) => error.code, 'code', 'UNDERPAYMENT',
      )),
    );
    expect(bridge.chargeCalls, 0, reason: 'No gateway side effect before tender validation');
  });

  test('aggregates repeated cart lines before stock validation', () async {
    final engine = PosTransactionEngine();
    final bridge = _ConfirmedPaymentBridge();
    await expectLater(
      engine.executeSale(
        transactionId: 'tx-duplicate-lines-stock',
        idempotencyKey: 'idem-duplicate-lines-stock',
        businessId: 'business-1',
        branchId: 'branch-1',
        activeShift: shift,
        actorRole: PosRole.owner,
        items: const [
          CartLineItem(product: product, quantity: 2),
          CartLineItem(product: product, quantity: 1),
        ],
        payments: const [
          PaymentSplitRequest(
            idempotencyKey: 'pay-duplicate-lines-stock',
            methodCode: 'CASH',
            amountMinor: 3540,
          ),
        ],
        currency: 'TZS',
        paymentBridge: bridge,
        isOnline: true,
      ),
      throwsA(isA<PosTransactionException>().having(
        (error) => error.code, 'code', 'INSUFFICIENT_STOCK',
      )),
    );
    expect(bridge.chargeCalls, 0);
  });

  test('blocks checkout when requested quantity exceeds stock', () async {
    final engine = PosTransactionEngine();

    await expectLater(
      engine.executeSale(
        transactionId: 'tx-stock',
        idempotencyKey: 'idem-stock',
        businessId: 'business-1',
        branchId: 'branch-1',
        activeShift: shift,
        actorRole: PosRole.owner,
        items: const [CartLineItem(product: product, quantity: 3)],
        payments: const [
          PaymentSplitRequest(
            idempotencyKey: 'pay-stock',
            methodCode: 'CASH',
            amountMinor: 3540,
          ),
        ],
        currency: 'TZS',
        paymentBridge: _ConfirmedPaymentBridge(),
        isOnline: true,
      ),
      throwsA(
        isA<PosTransactionException>().having(
          (error) => error.code,
          'code',
          'INSUFFICIENT_STOCK',
        ),
      ),
    );
  });

  test('idempotency replay rejects a changed transaction ID', () async {
    final engine = PosTransactionEngine();
    final bridge = _ConfirmedPaymentBridge();
    const lines = [CartLineItem(product: product, quantity: 1)];
    const payments = [
      PaymentSplitRequest(
        idempotencyKey: 'pay-replay',
        methodCode: 'CASH',
        amountMinor: 1180,
      ),
    ];

    final first = await engine.executeSale(
      transactionId: 'tx-idem-original',
      idempotencyKey: 'idem-replay',
      businessId: 'business-1',
      branchId: 'branch-1',
      activeShift: shift,
      actorRole: PosRole.owner,
      items: lines,
      payments: payments,
      currency: 'TZS',
      paymentBridge: bridge,
      isOnline: true,
    );

    final replay = await engine.executeSale(
      transactionId: 'tx-idem-original',
      idempotencyKey: 'idem-replay',
      businessId: 'business-1',
      branchId: 'branch-1',
      activeShift: shift,
      actorRole: PosRole.owner,
      items: lines,
      payments: payments,
      currency: 'TZS',
      paymentBridge: bridge,
      isOnline: true,
    );
    expect(replay.transactionId, first.transactionId);

    await expectLater(
      engine.executeSale(
        transactionId: 'tx-idem-different',
        idempotencyKey: 'idem-replay',
        businessId: 'business-1',
        branchId: 'branch-1',
        activeShift: shift,
        actorRole: PosRole.owner,
        items: lines,
        payments: payments,
        currency: 'TZS',
        paymentBridge: bridge,
        isOnline: true,
      ),
      throwsA(isA<PosTransactionException>().having(
        (error) => error.code,
        'code',
        'IDEMPOTENCY_CONFLICT',
      )),
    );
  });

  test('same idempotency key can be used independently by another business', () async {
    final engine = PosTransactionEngine();
    final bridge = _ConfirmedPaymentBridge();
    const shiftB = CashShiftModel(
      id: 'shift-business-b',
      businessId: 'business-b',
      branchId: 'branch-1',
      cashierId: 'cashier-b',
      openingFloatMinor: 50000,
      status: 'OPEN',
    );
    const productB = ProductModel(
      id: 'product-business-b',
      businessId: 'business-b',
      branchId: 'branch-1',
      sku: 'SKU-B',
      name: 'Business B product',
      costMinor: 400,
      priceMinor: 1000,
      taxRateBps: 1800,
      stockQty: 2,
    );
    const lines = [CartLineItem(product: product, quantity: 1)];
    const linesB = [CartLineItem(product: productB, quantity: 1)];
    const payments = [
      PaymentSplitRequest(
        idempotencyKey: 'pay-tenant',
        methodCode: 'CASH',
        amountMinor: 1180,
      ),
    ];

    final first = await engine.executeSale(
      transactionId: 'tx-tenant-a',
      idempotencyKey: 'shared-key',
      businessId: 'business-1',
      branchId: 'branch-1',
      activeShift: shift,
      actorRole: PosRole.owner,
      items: lines,
      payments: payments,
      currency: 'TZS',
      paymentBridge: bridge,
      isOnline: true,
    );
    final second = await engine.executeSale(
      transactionId: 'tx-tenant-b',
      idempotencyKey: 'shared-key',
      businessId: 'business-b',
      branchId: 'branch-1',
      activeShift: shiftB,
      actorRole: PosRole.owner,
      items: linesB,
      payments: payments,
      currency: 'TZS',
      paymentBridge: bridge,
      isOnline: true,
    );
    expect(first.transactionId, 'tx-tenant-a');
    expect(second.transactionId, 'tx-tenant-b');
  });

  test('idempotency fingerprint rejects changed unit price for same key', () async {
    final engine = PosTransactionEngine();
    final bridge = _ConfirmedPaymentBridge();
    const baseProduct = product;
    const changedProduct = ProductModel(
      id: 'product-1',
      businessId: 'business-1',
      branchId: 'branch-1',
      sku: 'SKU-1',
      name: 'Test product',
      costMinor: 400,
      priceMinor: 1200,
      taxRateBps: 1800,
      stockQty: 2,
    );
    await engine.executeSale(
      transactionId: 'tx-fingerprint',
      idempotencyKey: 'idem-fingerprint',
      businessId: 'business-1',
      branchId: 'branch-1',
      activeShift: shift,
      actorRole: PosRole.owner,
      items: const [CartLineItem(product: baseProduct, quantity: 1)],
      payments: const [
        PaymentSplitRequest(idempotencyKey: 'pay-fingerprint', methodCode: 'CASH', amountMinor: 1180),
      ],
      currency: 'TZS',
      paymentBridge: bridge,
      isOnline: true,
    );
    await expectLater(
      engine.executeSale(
        transactionId: 'tx-fingerprint',
        idempotencyKey: 'idem-fingerprint',
        businessId: 'business-1',
        branchId: 'branch-1',
        activeShift: shift,
        actorRole: PosRole.owner,
        items: const [CartLineItem(product: changedProduct, quantity: 1)],
        payments: const [
          PaymentSplitRequest(idempotencyKey: 'pay-fingerprint', methodCode: 'CASH', amountMinor: 1416),
        ],
        currency: 'TZS',
        paymentBridge: bridge,
        isOnline: true,
      ),
      throwsA(isA<PosTransactionException>().having(
        (error) => error.code,
        'code',
        'IDEMPOTENCY_CONFLICT',
      )),
    );
  });

  test('rejects a shift from another business or branch', () async {
    final engine = PosTransactionEngine();
    await expectLater(
      engine.executeSale(
        transactionId: 'tx-wrong-shift',
        idempotencyKey: 'idem-wrong-shift',
        businessId: 'business-other',
        branchId: 'branch-1',
        activeShift: shift,
        actorRole: PosRole.owner,
        items: const [CartLineItem(product: product, quantity: 1)],
        payments: const [
          PaymentSplitRequest(idempotencyKey: 'pay-wrong-shift', methodCode: 'CASH', amountMinor: 1180),
        ],
        currency: 'TZS',
        paymentBridge: _ConfirmedPaymentBridge(),
        isOnline: true,
      ),
      throwsA(isA<PosTransactionException>().having(
        (error) => error.code, 'code', 'SHIFT_TENANT_MISMATCH',
      )),
    );
  });

  test('rejects products from another business or branch at checkout', () async {
    final engine = PosTransactionEngine();
    const foreignProduct = ProductModel(
      id: 'foreign-product',
      businessId: 'business-other',
      branchId: 'branch-1',
      sku: 'FOREIGN',
      name: 'Foreign product',
      costMinor: 400,
      priceMinor: 1000,
      taxRateBps: 1800,
      stockQty: 2,
    );
    await expectLater(
      engine.executeSale(
        transactionId: 'tx-foreign-product',
        idempotencyKey: 'idem-foreign-product',
        businessId: 'business-1',
        branchId: 'branch-1',
        activeShift: shift,
        actorRole: PosRole.owner,
        items: const [CartLineItem(product: foreignProduct, quantity: 1)],
        payments: const [
          PaymentSplitRequest(idempotencyKey: 'pay-foreign-product', methodCode: 'CASH', amountMinor: 1180),
        ],
        currency: 'TZS',
        paymentBridge: _ConfirmedPaymentBridge(),
        isOnline: true,
      ),
      throwsA(isA<PosTransactionException>().having(
        (error) => error.code, 'code', 'PRODUCT_TENANT_MISMATCH',
      )),
    );
  });

  test('calculates tax-inclusive line total and balanced sale', () async {
    final engine = PosTransactionEngine();
    final result = await engine.executeSale(
      transactionId: 'tx-balanced',
      idempotencyKey: 'idem-balanced',
      businessId: 'business-1',
      branchId: 'branch-1',
      activeShift: shift,
      actorRole: PosRole.owner,
      items: const [CartLineItem(product: product, quantity: 1)],
      payments: const [
        PaymentSplitRequest(
          idempotencyKey: 'pay-balanced',
          methodCode: 'CASH',
          amountMinor: 1180,
        ),
      ],
      currency: 'TZS',
      paymentBridge: _ConfirmedPaymentBridge(),
      isOnline: true,
    );

    expect(result.subtotalMinor, 1000);
    expect(result.taxMinor, 180);
    expect(result.totalMinor, 1180);
    expect(result.balanceDueMinor, 0);

    final debits = result.journalPostings.fold<int>(
      0,
      (sum, posting) => sum + posting.debitMinor,
    );
    final credits = result.journalPostings.fold<int>(
      0,
      (sum, posting) => sum + posting.creditMinor,
    );
    expect(debits, credits);
  });
}

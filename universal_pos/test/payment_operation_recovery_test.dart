import 'package:flutter_test/flutter_test.dart';
import 'package:universal_pos/domain/engines/payment_operation_store.dart';
import 'package:universal_pos/domain/engines/payment_operation_recovery.dart';
import 'package:universal_pos/integrations/pigeon_generated/universal_pos_bridges.g.dart';

class _Store implements PaymentOperationStore {
  final rows = <Map<String, Object?>>[
    {'id':'op-confirmed','idempotency_key':'key-confirmed','method_code':'CARD','state':'UNKNOWN'},
    {'id':'op-ambiguous','idempotency_key':'key-ambiguous','method_code':'MOBILE_MONEY','state':'PREPARED'},
  ];
  final outcomes = <String,String>{};
  @override
  Future<void> preparePaymentOperation({required String operationId, required String businessId, required String branchId, required String saleId, required String idempotencyKey, required String methodCode, required int amountMinor, required String currency}) async {}
  @override
  Future<List<Map<String,Object?>>> listRecoverablePaymentOperations(String businessId) async => rows;
  @override
  Future<int> recordPaymentOperationOutcome({required String businessId, required String idempotencyKey, required String state, required bool gatewayConfigured, required String externalReference, required String responseMessage}) async { outcomes[idempotencyKey]=state; return 1; }
}

class _Bridge implements PaymentTerminalBridge {
  int chargeCalls=0;
  @override
  Future<TerminalTransactionResponse> getTerminalStatus(String operationId,String paymentMethodCode) async => TerminalTransactionResponse(
    operationId: operationId,idempotencyKey:'',confirmed:operationId=='op-confirmed',
    status:operationId=='op-confirmed'?'CONFIRMED':'PENDING',gatewayConfigured:true,
    externalReference:operationId=='op-confirmed'?'provider-ref':'',
  );
  @override
  Future<TerminalTransactionResponse> initiateCharge(TerminalChargeRequest request) async {chargeCalls++; throw StateError('Recovery must never charge');}
  @override
  Future<TerminalTransactionResponse> initiateRefund(String operationId,String idempotencyKey,String originalTransactionRef,int amountMinor,String currency,String reason) async => throw UnimplementedError();
  @override
  bool cancel(String operationId)=>false;
}

void main(){
  test('reconciles provider status and never retries charge',() async {
    final store=_Store(); final bridge=_Bridge();
    final report=await PaymentOperationRecovery(store:store,bridge:bridge).reconcileBusiness('tenant-a');
    expect(report.inspected,2);
    expect(report.confirmed,1);
    expect(report.unresolved,1);
    expect(store.outcomes['key-confirmed'],'CONFIRMED');
    expect(store.outcomes['key-ambiguous'],'UNKNOWN');
    expect(bridge.chargeCalls,0);
  });
}

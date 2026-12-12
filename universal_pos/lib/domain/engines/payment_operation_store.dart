/// Persistence boundary for payment recovery. Implementations must commit
/// the intent before external gateway I/O and retain ambiguous outcomes.
abstract class PaymentOperationStore {
  Future<void> preparePaymentOperation({
    required String operationId,
    required String businessId,
    required String branchId,
    required String saleId,
    required String idempotencyKey,
    required String methodCode,
    required int amountMinor,
    required String currency,
  });
  Future<List<Map<String, Object?>>> listRecoverablePaymentOperations(String businessId);
  Future<int> recordPaymentOperationOutcome({
    required String businessId,
    required String idempotencyKey,
    required String state,
    required bool gatewayConfigured,
    required String externalReference,
    required String responseMessage,
  });
}

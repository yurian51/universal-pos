import '../../integrations/pigeon_generated/universal_pos_bridges.g.dart';
import 'payment_operation_store.dart';

/// Read-only provider reconciliation for durable PREPARED/UNKNOWN operations.
/// It deliberately never initiates a charge: recovery must not double-debit.
class PaymentOperationRecovery {
  const PaymentOperationRecovery({required this.store, required this.bridge});
  final PaymentOperationStore store;
  final PaymentTerminalBridge bridge;

  Future<PaymentRecoveryReport> reconcileBusiness(String businessId) async {
    final rows = await store.listRecoverablePaymentOperations(businessId);
    var confirmed = 0;
    var declined = 0;
    var unresolved = 0;
    for (final row in rows) {
      final operationId = row['id'] as String;
      final key = row['idempotency_key'] as String;
      final method = row['method_code'] as String;
      try {
        final response = await bridge.getTerminalStatus(operationId, method);
        final normalized = response.status.trim().toUpperCase();
        final terminalDecline = const {'DECLINED', 'FAILED', 'CANCELLED', 'CANCELED'}.contains(normalized);
        final state = response.confirmed
            ? 'CONFIRMED'
            : (terminalDecline ? 'DECLINED' : 'UNKNOWN');
        await store.recordPaymentOperationOutcome(
          businessId: businessId,
          idempotencyKey: key,
          state: state,
          gatewayConfigured: response.gatewayConfigured,
          externalReference: response.externalReference,
          responseMessage: response.message.isNotEmpty
              ? response.message
              : 'Provider status reconciliation: $normalized',
        );
        if (state == 'CONFIRMED') {
          confirmed++;
        } else if (state == 'DECLINED') {
          declined++;
        } else {
          unresolved++;
        }
      } catch (_) {
        // Preserve UNKNOWN/PREPARED for a later retry. Do not synthesize a
        // decline from network failure or an unsupported status lookup.
        unresolved++;
      }
    }
    return PaymentRecoveryReport(
      inspected: rows.length,
      confirmed: confirmed,
      declined: declined,
      unresolved: unresolved,
    );
  }
}

class PaymentRecoveryReport {
  const PaymentRecoveryReport({
    required this.inspected,
    required this.confirmed,
    required this.declined,
    required this.unresolved,
  });
  final int inspected;
  final int confirmed;
  final int declined;
  final int unresolved;
}

import 'dart:convert';

class PosDomainEventEnvelope {
  const PosDomainEventEnvelope({
    required this.eventId,
    required this.eventType,
    required this.organizationId,
    required this.branchId,
    required this.timestampIso,
    required this.schemaVersion,
    required this.correlationId,
    required this.idempotencyKey,
    required this.entityType,
    required this.entityId,
    required this.minimalPayload,
  });

  final String eventId;
  final String eventType;
  final String organizationId;
  final String branchId;
  final String timestampIso;
  final String schemaVersion;
  final String correlationId;
  final String idempotencyKey;
  final String entityType;
  final String entityId;
  final Map<String, String> minimalPayload;

  Map<String, dynamic> toJson() => {
        'eventId': eventId,
        'eventType': eventType,
        'organizationId': organizationId,
        'branchId': branchId,
        'timestamp': timestampIso,
        'schemaVersion': schemaVersion,
        'correlationId': correlationId,
        'idempotencyKey': idempotencyKey,
        'entityType': entityType,
        'entityId': entityId,
        'payload': redactSensitiveFields(minimalPayload),
      };

  static Map<String, String> redactSensitiveFields(Map<String, String> raw) {
    const blocked = {'password', 'pin', 'cvv', 'cardnumber', 'apikey', 'secret', 'token'};
    final out = <String, String>{};
    raw.forEach((key, value) {
      final lower = key.toLowerCase();
      if (blocked.any((s) => lower.contains(s))) {
        out[key] = '[REDACTED]';
      } else {
        out[key] = value;
      }
    });
    return out;
  }
}

/// Cross-platform Flutter automation bridge coordinating n8n webhook envelopes,
/// offline event queuing, and template metadata parity with Android Kotlin.
class N8nAutomationBridge {
  static const List<String> supportedEventTypes = [
    'sale.completed',
    'invoice.generated',
    'payment.initiated',
    'payment.confirmed',
    'payment.failed',
    'inventory.low_stock',
    'inventory.expired',
    'customer.registered',
    'refund.requested',
    'refund.approved',
    'language.translation_missing',
    'language.pack_published',
    'workflow.failed',
    'system.health_degraded',
  ];

  final List<PosDomainEventEnvelope> _offlineOutbox = [];
  final Set<String> _dedupCorrelations = {};

  List<PosDomainEventEnvelope> get queuedEvents => List.unmodifiable(_offlineOutbox);

  bool enqueueIdempotent(PosDomainEventEnvelope event) {
    if (event.organizationId.trim().isEmpty || event.correlationId.trim().isEmpty) {
      return false;
    }
    if (!_dedupCorrelations.add('${event.organizationId}:${event.correlationId}')) {
      return false;
    }
    _offlineOutbox.add(event);
    return true;
  }

  String serializeEnvelope(PosDomainEventEnvelope event) => jsonEncode(event.toJson());
}

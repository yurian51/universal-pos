import '../../data/local/offline_sqlite_repository.dart';
import '../../integrations/pigeon_generated/universal_pos_bridges.g.dart';

class SyncResultSummary {
  const SyncResultSummary({
    required this.syncedCount,
    required this.remainingCount,
    required this.conflictCount,
    required this.message,
  });

  final int syncedCount;
  final int remainingCount;
  final int conflictCount;
  final String message;
}

class SyncOrchestrator {
  SyncOrchestrator({
    required this.sqliteRepo,
    required this.backgroundBridge,
    required this.deviceBridge,
  });

  final OfflineSqliteRepository sqliteRepo;
  final BackgroundServiceBridge backgroundBridge;
  final DeviceManagementBridge deviceBridge;

  Future<SyncResultSummary> synchronizeBranch({
    required String businessId,
    required Future<bool> Function(Map<String, Object?> outboxRow) remoteUpload,
  }) async {
    final diag = await deviceBridge.getDiagnostics('sync-diag-${DateTime.now().millisecondsSinceEpoch}');
    if (!diag.online) {
      final pending = await sqliteRepo.listPendingOutbox(businessId);
      return SyncResultSummary(
        syncedCount: 0,
        remainingCount: pending.length,
        conflictCount: 0,
        message: 'Device offline (${diag.networkTransport}); ${pending.length} records queued safely in SQLite.',
      );
    }

    final pending = await sqliteRepo.listPendingOutbox(businessId);
    var synced = 0;
    const conflicts = 0;

    for (final row in pending) {
      final ok = await remoteUpload(row);
      if (ok) synced++;
    }

    final nativeSync = await backgroundBridge.triggerImmediateSync(
      'sync-now-${DateTime.now().millisecondsSinceEpoch}',
      businessId,
      true,
    );

    return SyncResultSummary(
      syncedCount: synced,
      remainingCount: (pending.length - synced).clamp(0, pending.length),
      conflictCount: conflicts,
      message: nativeSync.statusMessage.isNotEmpty
          ? nativeSync.statusMessage
          : 'Processed $synced/${pending.length} queued items',
    );
  }
}

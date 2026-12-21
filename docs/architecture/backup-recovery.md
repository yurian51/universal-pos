# Backup, Recovery & Portability Architecture

## Verified Implementation (`DeviceBackupRestoreManager.kt`)
- **Encryption:** AES-256-GCM envelope with per-backup DEK wrapped by `AndroidKeystoreVault` + owner-scoped AAD (`PortableBackupArchive.ownerScopeId(ownerUid)`).
- **Scheduled Same-Device Snapshots:** Stored under `noBackupFilesDir/device-operational-backups/*.upos.enc`.
- **Portable Backups:** Password-protected archives verifiable across devices for the same owner scope.
- **Pre-Restore Verification (`previewSameDeviceEnvelope` / `previewLatestScheduledBackup`):** Computes SHA-256 short digest, checks `PRAGMA integrity_check`, schema version range (`12..32`), `room_master_table` identity hash (for current version), required tables, and row counts before staging.
- **Staging & Atomic Rollback (`installPendingRestore`):** Runs on app startup **before** Room opens; checkpoints WAL (`PRAGMA wal_checkpoint(FULL)`), moves current DB to `universal_pos_offline.pre-restore.db` rollback file, installs replacement, re-validates, and restores rollback on failure.
- **Read-Only Health Snapshot (`getBackupHealthSnapshot`):** Powers `DashboardScreen` health card, `SettingsSecurityBackupSection`, and `LocalAutomationEngine` (`BACKUP_HEALTH_WARNING`).
- **Soft-Delete Recovery:** `RecycleBinScreen.kt` protects against accidental record deletion.

## Remaining Hardening
- Re-run automated restore-drill Robolectric test covering corrupt/truncated archive rollback & version `12 → 32` upgrade restore.
- Verify automated cross-region encrypted cloud backup retention policy (`BKP-006`).

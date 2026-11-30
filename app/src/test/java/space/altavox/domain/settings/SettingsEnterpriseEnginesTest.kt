package space.altavox.domain.settings

import java.math.BigDecimal
import org.junit.Assert.*
import org.junit.Test

class SettingsEnterpriseEnginesTest {
    @Test fun quantityFormattingUsesExactDecimalAndConfiguredSeparators() {
        val prefs = BusinessDisplayPreferences(quantityDecimalPlaces = 2, decimalSeparator = ',', groupingSeparator = '.')
        assertEquals("1.234,50", prefs.formatQuantity(BigDecimal("1234.5")))
    }

    @Test fun rejectsInvalidPrecisionAndDuplicateSeparators() {
        assertTrue(BusinessDisplayPreferences(quantityDecimalPlaces = 5).validate().isFailure)
        assertTrue(BusinessDisplayPreferences(decimalSeparator = '.', groupingSeparator = '.').validate().isFailure)
    }

    @Test fun backupRestoreRejectsOtherBusinessAndCorruptPayload() {
        val bytes = "snapshot".toByteArray()
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        val manifest = BackupManifest("UNIVERSAL_POS_BACKUP_V1", "biz-a", 1, 100L, digest)
        assertTrue(BackupRestorePolicy.validateRestore(manifest, "biz-a", bytes, 1).isSuccess)
        assertTrue(BackupRestorePolicy.validateRestore(manifest, "biz-b", bytes, 1).isFailure)
        assertTrue(BackupRestorePolicy.validateRestore(manifest, "biz-a", "tampered".toByteArray(), 1).isFailure)
    }

    @Test fun syncHealthNeverCallsPendingQueueSynchronized() {
        val snapshot = DeviceSyncSnapshot("device-1", 10_000L, 2, 0, true)
        assertEquals(SyncHealth.PENDING, snapshot.health(10_001L))
        assertEquals(SyncHealth.OFFLINE, snapshot.copy(isOnline = false).health(10_001L))
        assertEquals(SyncHealth.CONFLICT, snapshot.copy(unresolvedConflicts = 1).health(10_001L))
    }

    @Test fun warehouseTransferEnforcesStockAndLegalTransitions() {
        val transfer = WarehouseTransfer("t1", "biz", "wh-a", "wh-b", "sku-1", 5)
        assertTrue(transfer.validate(4).isFailure)
        assertTrue(transfer.validate(5).isSuccess)
        val approved = transfer.transitionTo(WarehouseTransferStatus.APPROVED).getOrThrow()
        val transit = approved.transitionTo(WarehouseTransferStatus.IN_TRANSIT).getOrThrow()
        assertTrue(transit.transitionTo(WarehouseTransferStatus.RECEIVED).isSuccess)
        assertTrue(transfer.transitionTo(WarehouseTransferStatus.RECEIVED).isFailure)
    }

    @Test fun invoiceTemplateRejectsUnsupportedPaperAndLongFooter() {
        val valid = InvoiceTemplateDefinition("t", "biz", "Default", 80, true, true, true, "Thanks")
        assertTrue(valid.validate().isSuccess)
        assertTrue(valid.copy(paperWidthMm = 90).validate().isFailure)
        assertTrue(valid.copy(footerText = "x".repeat(501)).validate().isFailure)
    }

    @Test fun integrationCannotBeConnectedWithoutProviderEvidence() {
        val connection = IntegrationConnection("i", "biz", "MPESA", "vault://mpesa/main", IntegrationStatus.UNVERIFIED)
        assertTrue(connection.recordVerification(true, 100L, null).isFailure)
        assertEquals(IntegrationStatus.CONNECTED, connection.recordVerification(true, 100L, "provider-check-1").getOrThrow().status)
        assertEquals(IntegrationStatus.DEGRADED, connection.recordVerification(false, 101L, "timeout").getOrThrow().status)
    }

    @Test fun integrationRegistryAcceptsVaultReferencesButRejectsRawSecretsAndFakeConnectedState() {
        val valid = IntegrationConnection(
            "integration-1", "biz", "MPESA_DARAJA",
            "vault://payments/mpesa/main", IntegrationStatus.UNVERIFIED
        )
        assertTrue(valid.validate().isSuccess)
        assertTrue(valid.copy(credentialReference = "sk_live_secret_value").validate().isFailure)
        assertTrue(valid.copy(status = IntegrationStatus.CONNECTED).validate().isFailure)
        assertTrue(valid.recordVerification(true, 100L, null).isFailure)
        assertEquals(
            IntegrationStatus.CONNECTED,
            valid.recordVerification(true, 100L, "provider-check-2026-01").getOrThrow().status
        )
    }

    @Test fun fiscalReceiptRequiresCertifiedProfileAndValidCredential() {
        val profile = TaxJurisdictionProfile("biz", "TZ", "TRA_EFDMS", FiscalProviderStatus.SANDBOX, "TIN-1", "cert-ref", 500L)
        assertFalse(profile.canIssueFiscalReceipt(100L))
        val accepted = profile.recordAuthorityAcceptance("TRA-RECEIPT-1", "cert-ref", 500L).getOrThrow()
        assertTrue(accepted.canIssueFiscalReceipt(100L))
        assertFalse(accepted.canIssueFiscalReceipt(501L))
    }

    @Test fun auditDateBoundsAreTimezoneAwareInclusiveAndRejectReversedRanges() {
        val bounds = parseAuditDateBounds("2026-11-21", "2026-11-21", "Africa/Dar_es_Salaam").getOrThrow()
        val start = java.time.Instant.parse("2026-11-20T21:00:00Z").toEpochMilli()
        val end = java.time.Instant.parse("2026-11-21T20:59:59.999Z").toEpochMilli()
        assertEquals(start, bounds.fromEpochMs)
        assertEquals(end, bounds.toEpochMs)
        assertTrue(parseAuditDateBounds("2026-11-22", "2026-11-21", "UTC").isFailure)
        assertTrue(parseAuditDateBounds("not-a-date", "", "UTC").isFailure)
    }

    @Test fun auditFilterCanTargetStableActorUidInsteadOfDisplayName() {
        val rows = listOf(
            AuditRecordView("1", "LOGIN", "SESSION", "Signed in", "Asha", "MANAGER", 100L, "uid-asha-01"),
            AuditRecordView("2", "LOGIN", "SESSION", "Signed in", "Asha", "CASHIER", 200L, "uid-asha-02")
        )
        val filtered = filterAuditRecords(rows, AuditRecordFilter(actor = "uid-asha-02"))
        assertEquals(listOf("2"), filtered.map { it.id })
        assertTrue(exportAuditRecordsCsv(filtered).contains("uid-asha-02"))
    }

    @Test fun auditCsvNeutralizesSpreadsheetFormulaPrefixes() {
        val row = AuditRecordView("=1+1", "LOGIN", "SESSION", "=HYPERLINK(\"https://bad.example\")", "@attacker", "USER", 100L)
        val csv = exportAuditRecordsCsv(listOf(row))
        assertTrue(csv.contains("\"'=1+1\""))
        assertTrue(csv.contains("\"'=HYPERLINK("))
        assertTrue(csv.contains("\"'@attacker\""))
    }

    @Test fun auditFilteringAndCsvEscapeQuotesAndCommas() {
        val rows = listOf(
            AuditRecordView("1", "STOCK_TRANSFER", "PRODUCT", "Moved, \"blue\" item", "Asha", "MANAGER", 100L),
            AuditRecordView("2", "LOGIN", "SESSION", "Signed in", "Juma", "CASHIER", 200L)
        )
        val filtered = filterAuditRecords(rows, AuditRecordFilter(query = "blue", action = "STOCK"))
        assertEquals(listOf("1"), filtered.map { it.id })
        val csv = exportAuditRecordsCsv(filtered)
        assertTrue(csv.contains("\"Moved, \"\"blue\"\" item\""))
    }
}

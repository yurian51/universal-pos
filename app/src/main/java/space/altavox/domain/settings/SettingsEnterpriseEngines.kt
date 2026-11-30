package space.altavox.domain.settings

import java.math.BigDecimal
import java.math.RoundingMode
import java.security.MessageDigest

enum class DateDisplayFormat(val pattern: String) {
    DAY_MONTH_YEAR("dd/MM/yyyy"),
    MONTH_DAY_YEAR("MM/dd/yyyy"),
    ISO_YEAR_MONTH_DAY("yyyy-MM-dd")
}

data class BusinessDisplayPreferences(
    val dateFormat: DateDisplayFormat = DateDisplayFormat.DAY_MONTH_YEAR,
    val quantityDecimalPlaces: Int = 2,
    val decimalSeparator: Char = '.',
    val groupingSeparator: Char = ',',
    val timezoneId: String = "Africa/Dar_es_Salaam"
) {
    fun validate(): Result<BusinessDisplayPreferences> = runCatching {
        require(quantityDecimalPlaces in 0..4) { "Quantity precision must be between 0 and 4." }
        require(decimalSeparator != groupingSeparator) { "Decimal and grouping separators must differ." }
        require(decimalSeparator in setOf('.', ',')) { "Unsupported decimal separator." }
        require(groupingSeparator in setOf('.', ',', ' ', '\'')) { "Unsupported grouping separator." }
        require(timezoneId.isNotBlank() && java.util.TimeZone.getTimeZone(timezoneId).id == timezoneId) {
            "A valid IANA timezone is required."
        }
        this
    }

    fun formatQuantity(value: BigDecimal): String {
        val rounded = value.setScale(quantityDecimalPlaces, RoundingMode.HALF_UP)
        val parts = rounded.abs().toPlainString().split('.')
        val integer = parts[0].reversed().chunked(3).joinToString(groupingSeparator.toString()).reversed()
        val fraction = parts.getOrNull(1).orEmpty()
        return buildString {
            if (rounded.signum() < 0) append('-')
            append(integer)
            if (quantityDecimalPlaces > 0) {
                append(decimalSeparator)
                append(fraction.padEnd(quantityDecimalPlaces, '0'))
            }
        }
    }
}

enum class BackupFrequency { DISABLED, DAILY, WEEKLY }

data class BackupSchedulePolicy(
    val frequency: BackupFrequency = BackupFrequency.DISABLED,
    val retentionCount: Int = 7,
    val includeDeviceDatabase: Boolean = true
) {
    fun validate(): Result<BackupSchedulePolicy> = runCatching {
        require(retentionCount in 1..30) { "Backup retention must be between 1 and 30 snapshots." }
        require(frequency == BackupFrequency.DISABLED || includeDeviceDatabase) {
            "A scheduled backup must include at least one backup source."
        }
        this
    }
}

data class BackupManifest(
    val format: String,
    val businessId: String,
    val schemaVersion: Int,
    val createdAtEpochMs: Long,
    val payloadSha256: String
)

object BackupRestorePolicy {
    fun validateRestore(
        manifest: BackupManifest,
        expectedBusinessId: String,
        actualPayload: ByteArray,
        supportedSchemaVersion: Int
    ): Result<Unit> = runCatching {
        require(manifest.format == "UNIVERSAL_POS_BACKUP_V1") { "Unsupported backup format." }
        require(manifest.businessId == expectedBusinessId) { "Backup belongs to a different business." }
        require(manifest.schemaVersion in 1..supportedSchemaVersion) { "Backup schema is not supported." }
        require(manifest.createdAtEpochMs > 0L) { "Backup timestamp is invalid." }
        val digest = MessageDigest.getInstance("SHA-256").digest(actualPayload)
            .joinToString("") { "%02x".format(it) }
        require(digest.equals(manifest.payloadSha256, ignoreCase = true)) { "Backup integrity check failed." }
    }
}

enum class SyncHealth { OFFLINE, SYNCHRONIZED, PENDING, CONFLICT, STALE }

data class DeviceSyncSnapshot(
    val deviceId: String,
    val lastSuccessfulSyncEpochMs: Long?,
    val pendingOperations: Int,
    val unresolvedConflicts: Int,
    val isOnline: Boolean
) {
    fun health(nowEpochMs: Long, staleAfterMs: Long = 15 * 60 * 1000L): SyncHealth = when {
        !isOnline -> SyncHealth.OFFLINE
        unresolvedConflicts > 0 -> SyncHealth.CONFLICT
        pendingOperations > 0 -> SyncHealth.PENDING
        lastSuccessfulSyncEpochMs == null || nowEpochMs - lastSuccessfulSyncEpochMs > staleAfterMs -> SyncHealth.STALE
        else -> SyncHealth.SYNCHRONIZED
    }
}

enum class WarehouseTransferStatus { DRAFT, APPROVED, IN_TRANSIT, RECEIVED, REJECTED, CANCELLED }

data class WarehouseTransfer(
    val id: String,
    val businessId: String,
    val sourceWarehouseId: String,
    val destinationWarehouseId: String,
    val productId: String,
    val quantity: Long,
    val status: WarehouseTransferStatus = WarehouseTransferStatus.DRAFT
) {
    fun validate(availableSourceQuantity: Long): Result<WarehouseTransfer> = runCatching {
        require(id.isNotBlank() && businessId.isNotBlank() && productId.isNotBlank()) { "Transfer identity is incomplete." }
        require(sourceWarehouseId.isNotBlank() && destinationWarehouseId.isNotBlank()) { "Both warehouses are required." }
        require(sourceWarehouseId != destinationWarehouseId) { "Source and destination warehouses must differ." }
        require(quantity > 0L) { "Transfer quantity must be positive." }
        require(availableSourceQuantity >= quantity) { "Insufficient source warehouse stock." }
        this
    }

    fun transitionTo(next: WarehouseTransferStatus): Result<WarehouseTransfer> = runCatching {
        val allowed = when (status) {
            WarehouseTransferStatus.DRAFT -> setOf(WarehouseTransferStatus.APPROVED, WarehouseTransferStatus.CANCELLED)
            WarehouseTransferStatus.APPROVED -> setOf(WarehouseTransferStatus.IN_TRANSIT, WarehouseTransferStatus.REJECTED, WarehouseTransferStatus.CANCELLED)
            WarehouseTransferStatus.IN_TRANSIT -> setOf(WarehouseTransferStatus.RECEIVED, WarehouseTransferStatus.REJECTED)
            WarehouseTransferStatus.RECEIVED, WarehouseTransferStatus.REJECTED, WarehouseTransferStatus.CANCELLED -> emptySet()
        }
        require(next in allowed) { "Illegal warehouse transfer transition: $status -> $next." }
        copy(status = next)
    }
}

data class InvoiceTemplateDefinition(
    val id: String,
    val businessId: String,
    val name: String,
    val paperWidthMm: Int,
    val showLogo: Boolean,
    val showTaxBreakdown: Boolean,
    val showQrVerification: Boolean,
    val footerText: String,
    val isDefault: Boolean = false,
    val isActive: Boolean = true
) {
    fun validate(): Result<InvoiceTemplateDefinition> = runCatching {
        require(id.isNotBlank() && businessId.isNotBlank()) { "Template identity is required." }
        require(name.isNotBlank() && name.length <= 80) { "Template name must be 1-80 characters." }
        require(paperWidthMm in setOf(58, 80, A4_WIDTH_MM)) { "Supported paper widths are 58mm, 80mm or A4." }
        require(footerText.length <= 500) { "Footer text is too long." }
        require(!isDefault || isActive) { "An inactive invoice template cannot be the default." }
        this
    }

    companion object { const val A4_WIDTH_MM = 210 }
}

internal fun isSupportedTimeZoneId(value: String): Boolean =
    value.isBlank() || java.util.TimeZone.getAvailableIDs().contains(value.trim())

internal fun parseLongInRange(value: String, minimum: Long, maximum: Long): Result<Long> = runCatching {
    require(minimum <= maximum) { "Invalid numeric range." }
    val normalized = value.trim()
    require(normalized.matches(Regex("\\d{1,19}"))) { "Enter a whole number." }
    val parsed = normalized.toLongOrNull() ?: error("Number is too large.")
    require(parsed in minimum..maximum) { "Value must be between $minimum and $maximum." }
    parsed
}

internal fun isSupportedCurrencyCode(value: String): Boolean =
    value.trim().matches(Regex("[A-Z]{3}"))

internal fun isSupportedSeparatorPair(decimal: String, grouping: String): Boolean =
    decimal in setOf(".", ",") && grouping in setOf(",", " ", "'") && decimal != grouping

internal fun parseTaxRateBasisPoints(value: String): Result<Long> = runCatching {
    val normalized = value.trim()
    require(normalized.matches(Regex("\\d{1,2}(?:\\.\\d{1,2})?"))) {
        "Enter a valid tax rate with up to two decimal places."
    }
    val percentage = normalized.toDouble()
    require(percentage.isFinite() && percentage in 0.0..50.0) {
        "Tax rate must be between 0% and 50%."
    }
    kotlin.math.round(percentage * 100.0).toLong()
}

enum class IntegrationStatus { DISABLED, NEEDS_CONFIGURATION, UNVERIFIED, CONNECTED, DEGRADED }

/**
 * Resolve the client-side status after an integration is edited.
 * Only a server-side provider adapter may establish CONNECTED evidence.
 */
internal fun resolveIntegrationStatusAfterEdit(
    existing: IntegrationConnection?,
    providerCode: String,
    credentialReference: String,
    isActive: Boolean
): IntegrationStatus {
    if (!isActive) return IntegrationStatus.DISABLED
    if (credentialReference.isBlank()) return IntegrationStatus.NEEDS_CONFIGURATION

    val current = existing ?: return IntegrationStatus.UNVERIFIED
    val configurationChanged =
        current.providerCode != providerCode ||
            current.credentialReference != credentialReference ||
            !current.isActive

    return if (configurationChanged) IntegrationStatus.UNVERIFIED
    else current.status
}

data class IntegrationConnection(
    val id: String,
    val businessId: String,
    val providerCode: String,
    val credentialReference: String,
    val status: IntegrationStatus,
    val lastVerifiedAtEpochMs: Long? = null,
    val verificationReference: String? = null,
    val isActive: Boolean = true
) {
    fun validate(): Result<IntegrationConnection> = runCatching {
        require(id.isNotBlank() && businessId.isNotBlank()) { "Integration identity is required." }
        require(providerCode.matches(Regex("[A-Z0-9_]{2,40}"))) { "Provider code must use 2-40 uppercase letters, numbers or underscores." }
        require(
            credentialReference.isBlank() ||
                credentialReference.length <= 180 &&
                credentialReference.matches(Regex("^(vault|server-secret)://[A-Za-z0-9_./:-]{1,180}$"))
        ) {
            "Store secrets in a vault and save only a valid vault:// or server-secret:// reference (max 180 characters)."
        }
        require(status != IntegrationStatus.CONNECTED ||
            (!verificationReference.isNullOrBlank() && (lastVerifiedAtEpochMs ?: 0L) > 0L)) {
            "CONNECTED requires provider evidence and a verification timestamp."
        }
        require(isActive || status == IntegrationStatus.DISABLED) {
            "An inactive integration must use DISABLED status."
        }
        require(!isActive || status != IntegrationStatus.DISABLED) {
            "An active integration cannot use DISABLED status."
        }
        this
    }

    fun recordVerification(success: Boolean, verifiedAtEpochMs: Long, evidenceReference: String?): Result<IntegrationConnection> = runCatching {
        require(isActive) { "Inactive integrations cannot be verified." }
        require(verifiedAtEpochMs > 0L) { "Verification timestamp is required." }
        if (success) {
            require(!evidenceReference.isNullOrBlank()) { "A successful connection check requires provider evidence." }
            copy(status = IntegrationStatus.CONNECTED, lastVerifiedAtEpochMs = verifiedAtEpochMs, verificationReference = evidenceReference)
        } else {
            copy(status = IntegrationStatus.DEGRADED, lastVerifiedAtEpochMs = verifiedAtEpochMs, verificationReference = evidenceReference)
        }
    }
}

enum class FiscalProviderStatus { NOT_CONFIGURED, PENDING_REVIEW, SANDBOX, CERTIFIED, SUSPENDED }

data class TaxJurisdictionProfile(
    val businessId: String,
    val countryCode: String,
    val authorityCode: String,
    val providerStatus: FiscalProviderStatus,
    val taxpayerTin: String,
    val certificateReference: String? = null,
    val certificateExpiresAtEpochMs: Long? = null,
    val lastAuthorityReceiptId: String? = null
) {
    fun canIssueFiscalReceipt(nowEpochMs: Long): Boolean =
        businessId.isNotBlank() &&
            countryCode.isNotBlank() &&
            taxpayerTin.isNotBlank() &&
            providerStatus == FiscalProviderStatus.CERTIFIED &&
            !certificateReference.isNullOrBlank() &&
            (certificateExpiresAtEpochMs == null || certificateExpiresAtEpochMs > nowEpochMs)

    fun recordAuthorityAcceptance(receiptId: String, certificateRef: String, expiresAtEpochMs: Long?): Result<TaxJurisdictionProfile> = runCatching {
        require(receiptId.isNotBlank() && certificateRef.isNotBlank()) { "Authority acceptance evidence and certificate reference are required." }
        copy(
            providerStatus = FiscalProviderStatus.CERTIFIED,
            certificateReference = certificateRef,
            certificateExpiresAtEpochMs = expiresAtEpochMs,
            lastAuthorityReceiptId = receiptId
        )
    }
}

data class AuditRecordView(
    val id: String,
    val action: String,
    val entityType: String,
    val details: String,
    val actorName: String,
    val actorRole: String,
    val createdAtEpochMs: Long,
    val actorUid: String = ""
)

data class AuditDateBounds(val fromEpochMs: Long?, val toEpochMs: Long?)

fun parseAuditDateBounds(
    fromDateIso: String,
    toDateIso: String,
    timezoneId: String
): Result<AuditDateBounds> = runCatching {
    val zone = java.time.ZoneId.of(timezoneId.ifBlank { "Africa/Dar_es_Salaam" })
    val from = fromDateIso.takeIf { it.isNotBlank() }?.let {
        java.time.LocalDate.parse(it).atStartOfDay(zone).toInstant().toEpochMilli()
    }
    val to = toDateIso.takeIf { it.isNotBlank() }?.let {
        java.time.LocalDate.parse(it).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L
    }
    require(from == null || to == null || from <= to) { "Audit start date must not be after the end date." }
    AuditDateBounds(from, to)
}

data class AuditRecordFilter(
    val query: String = "",
    val action: String = "ALL",
    val actor: String = "",
    val actorUid: String = "",
    val fromEpochMs: Long? = null,
    val toEpochMs: Long? = null
)

fun filterAuditRecords(records: List<AuditRecordView>, filter: AuditRecordFilter): List<AuditRecordView> =
    records.filter { record ->
        val queryMatch = filter.query.isBlank() ||
            listOf(record.action, record.entityType, record.details, record.actorName, record.actorRole)
                .any { it.contains(filter.query.trim(), ignoreCase = true) }
        val actionMatch = filter.action == "ALL" ||
            record.action.contains(filter.action, ignoreCase = true) ||
            record.entityType.contains(filter.action, ignoreCase = true)
        val actorMatch = filter.actor.isBlank() ||
            record.actorName.contains(filter.actor, ignoreCase = true) ||
            record.actorUid.contains(filter.actor, ignoreCase = true)
        val actorUidMatch = filter.actorUid.isBlank() || record.actorUid == filter.actorUid
        val fromMatch = filter.fromEpochMs == null || record.createdAtEpochMs >= filter.fromEpochMs
        val toMatch = filter.toEpochMs == null || record.createdAtEpochMs <= filter.toEpochMs
        queryMatch && actionMatch && actorMatch && actorUidMatch && fromMatch && toMatch
    }.sortedByDescending { it.createdAtEpochMs }

fun exportAuditRecordsCsv(records: List<AuditRecordView>): String {
    fun escape(value: String): String {
        val first = value.firstOrNull()
        val safe = if (first != null && first in setOf('=', '+', '-', '@', '\t', '\r')) "'$value" else value
        return "\"" + safe.replace("\"", "\"\"") + "\""
    }
    val header = listOf("id", "action", "entity_type", "details", "actor_name", "actor_role", "actor_uid", "created_at_epoch_ms")
    return buildString {
        appendLine(header.joinToString(","))
        records.forEach { record ->
            appendLine(listOf(
                record.id, record.action, record.entityType, record.details,
                record.actorName, record.actorRole, record.actorUid, record.createdAtEpochMs.toString()
            ).joinToString(",") { escape(it) })
        }
    }
}

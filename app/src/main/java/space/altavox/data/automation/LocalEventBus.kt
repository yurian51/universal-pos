package space.altavox.data.automation

import space.altavox.data.local.EventDao
import space.altavox.data.local.OfflineSyncStates
import space.altavox.data.local.OutboxEventEntity
import space.altavox.domain.automation.N8nConnectionConfig
import space.altavox.domain.automation.OutboxBackoff
import space.altavox.domain.automation.PosDomainEvent
import space.altavox.nativebridge.services.BackgroundSyncService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

private val outboxPublishMutex = Mutex()
private val outboxDrainMutex = Mutex()
private const val DRAIN_BATCH_SIZE = 200

/**
 * Local Event Bus implementing the Transactional Outbox pattern with Room ([EventDao])
 * and WorkManager ([BackgroundSyncService]).
 *
 * Events emitted locally are:
 * 1. Deduplicated idempotently by `(organizationId, correlationId)`.
 * 2. Persisted durably in Room `outbox_events` before any network call.
 * 3. Broadcast on [liveEvents] for immediate in-process reactive consumers.
 * 4. Scheduled via WorkManager for resilient retry & synchronization to n8n when online.
 */
@Singleton
class LocalEventBus @Inject constructor(
    private val eventDao: EventDao,
    private val backgroundSyncService: BackgroundSyncService,
    private val clientManager: N8nClientManager
) {
    private val _liveEvents = MutableSharedFlow<PosDomainEvent>(extraBufferCapacity = 64)
    val liveEvents: Flow<PosDomainEvent> = _liveEvents.asSharedFlow()

    suspend fun publish(
        event: PosDomainEvent,
        webhookSlug: String,
        triggerWorkManager: Boolean = true
    ): Result<OutboxEventEntity> {
        if (event.organizationId.isBlank() || event.correlationId.isBlank() || event.idempotencyKey.isBlank()) {
            return Result.failure(
                IllegalArgumentException("Event contract requires organizationId, correlationId, and idempotencyKey")
            )
        }
        val entity = outboxPublishMutex.withLock {
            val duplicates = eventDao.countDuplicateCorrelation(event.organizationId, event.correlationId)
            if (duplicates > 0) {
                return Result.failure(IllegalStateException("Duplicate correlationId ignored: ${event.correlationId}"))
            }
            val storedPayload = JSONObject().apply {
                put("webhookSlug", webhookSlug)
                put("envelope", JSONObject(event.toEnvelopeJson()))
            }.toString()
            val candidate = OutboxEventEntity(
                id = event.eventId,
                businessId = event.organizationId,
                branchId = event.branchId,
                eventType = event.eventType,
                correlationId = event.correlationId,
                payloadVersion = 1,
                payloadJson = storedPayload,
                status = OfflineSyncStates.QUEUED,
                createdEpochMs = event.epochMs
            )
            eventDao.insertEvent(candidate)
            candidate
        }
        _liveEvents.tryEmit(event)
        if (triggerWorkManager) {
            runCatching { backgroundSyncService.triggerImmediateSync(event.organizationId) }
        }
        return Result.success(entity)
    }

    fun observeTenantOutbox(businessId: String): Flow<List<OutboxEventEntity>> =
        eventDao.observeAllForTenant(businessId)

    suspend fun drainPendingToN8n(
        orgId: String,
        config: N8nConnectionConfig,
        webhookSecret: String,
        nowEpochMs: Long = System.currentTimeMillis()
    ): OutboxFlushResult {
        if (config.baseUrl.isBlank()) {
            val pending = eventDao.getRetryableAndQueued(orgId)
            return OutboxFlushResult(0, 0, 0, pending.size)
        }

        return outboxDrainMutex.withLock {
            eventDao.recoverInterruptedUploads(orgId)
            val pending = eventDao.getDueForDelivery(orgId, nowEpochMs, DRAIN_BATCH_SIZE)
            var delivered = 0
            var retried = 0
            var deadLettered = 0

            for (item in pending) {
                eventDao.markUploading(item.id, item.businessId)
                val parsed = runCatching { JSONObject(item.payloadJson) }.getOrNull()
                val slug = parsed?.optString("webhookSlug").orEmpty().ifBlank { "upos-sale-completed" }
                val envObj = parsed?.optJSONObject("envelope")
                val payloadObj = envObj?.optJSONObject("payload")
                val payloadMap = linkedMapOf<String, String>()
                payloadObj?.keys()?.forEach { k -> payloadMap[k] = payloadObj.optString(k) }

                val event = PosDomainEvent(
                    eventId = envObj?.optString("eventId", item.id) ?: item.id,
                    eventType = item.eventType,
                    organizationId = item.businessId,
                    branchId = item.branchId,
                    timestampIso = envObj?.optString("timestamp").orEmpty().ifBlank { PosDomainEvent.utcNowIso(item.createdEpochMs) },
                    epochMs = item.createdEpochMs,
                    schemaVersion = envObj?.optString("schemaVersion", "1.0.0") ?: "1.0.0",
                    correlationId = item.correlationId,
                    idempotencyKey = envObj?.optString("idempotencyKey", item.correlationId) ?: item.correlationId,
                    entityType = envObj?.optString("entityType", "POS_ENTITY") ?: "POS_ENTITY",
                    entityId = envObj?.optString("entityId", item.id) ?: item.id,
                    minimalPayload = payloadMap
                )

                val res = try {
                    clientManager.triggerSignedWebhook(
                        config = config,
                        webhookSecret = webhookSecret,
                        webhookSlug = slug,
                        event = event
                    )
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Result.failure(error)
                }
                if (res.isSuccess) {
                    eventDao.markAcked(item.id, item.businessId)
                    delivered++
                } else {
                    val nextRetries = item.retryCount + 1
                    val err = res.exceptionOrNull()?.message ?: "n8n delivery failed"
                    if (nextRetries >= config.maxRetries) {
                        eventDao.recordAttemptFailure(item.id, item.businessId, "DEAD_LETTER", nextRetries, err, 0L)
                        deadLettered++
                    } else {
                        eventDao.recordAttemptFailure(
                            item.id,
                            item.businessId,
                            OfflineSyncStates.FAILED_RETRYABLE,
                            nextRetries,
                            err,
                            OutboxBackoff.nextAttemptEpochMs(nextRetries, nowEpochMs)
                        )
                        retried++
                    }
                }
            }
            OutboxFlushResult(delivered, retried, deadLettered, 0)
        }
    }
}

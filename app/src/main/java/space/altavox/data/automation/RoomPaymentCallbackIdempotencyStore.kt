package space.altavox.data.automation

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import space.altavox.data.local.ProcessedPaymentCallbackDao
import space.altavox.data.local.ProcessedPaymentCallbackEntity
import space.altavox.domain.finance.PaymentCallbackDedupRecord
import space.altavox.domain.finance.PaymentCallbackIdempotencyStore

/**
 * Room-backed idempotency store that persists processed payment callback keys across process restarts.
 */
class RoomPaymentCallbackIdempotencyStore(
    private val dao: ProcessedPaymentCallbackDao
) : PaymentCallbackIdempotencyStore {

    override fun tryAcquire(record: PaymentCallbackDedupRecord): Boolean =
        runBlocking(Dispatchers.IO) {
            val insertedRowId = dao.insertIgnore(
                ProcessedPaymentCallbackEntity(
                    dedupKey = record.dedupKey,
                    organizationId = record.organizationId,
                    provider = record.provider,
                    providerTxId = record.providerTxId,
                    idempotencyKey = record.idempotencyKey,
                    paymentId = record.paymentId,
                    outcome = record.outcome,
                    processedEpochMs = record.processedEpochMs
                )
            )
            insertedRowId != -1L
        }
}

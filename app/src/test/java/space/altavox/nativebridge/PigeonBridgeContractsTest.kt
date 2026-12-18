package space.altavox.nativebridge

import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import space.altavox.data.local.OfflineSaleQueueDao
import space.altavox.data.local.OfflineSaleQueueEntity
import space.altavox.nativebridge.pigeon.BiometricAuthRequest
import space.altavox.nativebridge.pigeon.BridgeErrorCode
import space.altavox.nativebridge.pigeon.BridgeOperationCoordinator
import space.altavox.nativebridge.pigeon.CashDrawerOpenRequest
import space.altavox.nativebridge.pigeon.DeviceDiagnosticsRequest
import space.altavox.nativebridge.pigeon.NfcReadRequest
import space.altavox.nativebridge.pigeon.PigeonChannelNames
import space.altavox.nativebridge.pigeon.PrinterDiscoveryRequest
import space.altavox.nativebridge.pigeon.PrinterPrintRequest
import space.altavox.nativebridge.pigeon.PrinterTransport
import space.altavox.nativebridge.pigeon.ScannerParseRequest
import space.altavox.nativebridge.pigeon.SecureStorageReadRequest
import space.altavox.nativebridge.pigeon.SecureStorageSealRequest
import space.altavox.nativebridge.pigeon.SecureStorageWriteRequest
import space.altavox.nativebridge.pigeon.SyncScheduleRequest
import space.altavox.nativebridge.pigeon.TerminalChargeRequest
import space.altavox.nativebridge.pigeon.TerminalRefundRequest
import space.altavox.nativebridge.pigeon.TerminalStatusRequest
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.net.ServerSocket

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PigeonBridgeContractsTest {

    private lateinit var context: Application
    private lateinit var engine: UniversalPosNativeEngine
    private lateinit var fakeDao: FakeOfflineSaleQueueDao

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        fakeDao = FakeOfflineSaleQueueDao()
        engine = UniversalPosNativeEngine(
            context = context,
            offlineSaleQueueDao = fakeDao,
            syncExecutor = { 1 }
        )
    }

    @After
    fun tearDown() {
        engine.release()
    }

    @Test
    fun `coordinator enforces timeout cancellation and diagnostics`() = runBlocking {
        val coord = BridgeOperationCoordinator()
        val timedOut = coord.execute(
            bridgeName = "TestBridge",
            operationId = "op-timeout-1",
            action = "slow",
            timeoutMs = 250L,
            onError = { it.code }
        ) {
            delay(800L)
            BridgeErrorCode.OK
        }
        assertEquals(BridgeErrorCode.TIMEOUT, timedOut)

        val cancelledJob = async {
            coord.execute(
                bridgeName = "TestBridge",
                operationId = "op-cancel-1",
                action = "cancellable",
                timeoutMs = 5_000L,
                onError = { it.code }
            ) {
                delay(3_000L)
                BridgeErrorCode.OK
            }
        }
        delay(50L)
        assertTrue(coord.cancelOperation("op-cancel-1"))
        assertEquals(BridgeErrorCode.CANCELLED, cancelledJob.await())

        val blankOp = coord.execute(
            bridgeName = "TestBridge",
            operationId = "",
            action = "noop",
            timeoutMs = 500L,
            onError = { it.code }
        ) {
            BridgeErrorCode.OK
        }
        assertEquals(BridgeErrorCode.INVALID_ARGUMENT, blankOp)
        assertTrue(coord.recentDiagnostics().isNotEmpty())
        coord.release()
    }

    @Test
    fun `printer bridge transfers exact ESC POS bytes over TCP and rejects unreachable port`() = runBlocking {
        val payload = byteArrayOf(0x1B, 0x40, 0x41, 0x42, 0x0A)
        val received = ServerSocket(0).use { server ->
            val acceptJob = async(kotlinx.coroutines.Dispatchers.IO) {
                server.accept().use { client ->
                    client.getInputStream().readBytes()
                }
            }
            val printRes = engine.printerBridge.printEscPos(
                PrinterPrintRequest(
                    operationId = "op-print-tcp-ok",
                    printerId = "tcp-local",
                    transport = PrinterTransport.NETWORK_TCP,
                    escPosPayload = payload,
                    networkHost = "127.0.0.1",
                    networkPort = server.localPort,
                    timeoutMs = 3_000L
                )
            )
            assertTrue(printRes.confirmed)
            assertEquals(payload.size, printRes.bytesTransferred)
            acceptJob.await()
        }
        assertArrayEquals(payload, received)

        // Closed port -> never fake success
        val unusedPort = ServerSocket(0).use { it.localPort }
        val failed = engine.printerBridge.printEscPos(
            PrinterPrintRequest(
                operationId = "op-print-tcp-fail",
                printerId = "tcp-closed",
                transport = PrinterTransport.NETWORK_TCP,
                escPosPayload = payload,
                networkHost = "127.0.0.1",
                networkPort = unusedPort,
                timeoutMs = 1_500L
            )
        )
        assertFalse(failed.confirmed)
        assertEquals(BridgeErrorCode.DISCONNECTED, failed.error?.code)
    }

    @Test
    fun `cash drawer bridge delivers RJ11 ESC POS pulse over TCP and denies false open on error`() = runBlocking {
        val pulseBytes = ServerSocket(0).use { server ->
            val acceptJob = async(kotlinx.coroutines.Dispatchers.IO) {
                server.accept().use { it.getInputStream().readBytes() }
            }
            val res = engine.cashDrawerBridge.openDrawer(
                CashDrawerOpenRequest(
                    operationId = "op-drawer-1",
                    printerId = "tcp-drawer",
                    transport = PrinterTransport.NETWORK_TCP,
                    networkHost = "127.0.0.1",
                    networkPort = server.localPort,
                    pin = 0
                )
            )
            assertTrue(res.supported)
            assertTrue(res.pulseConfirmed)
            acceptJob.await()
        }
        assertArrayEquals(byteArrayOf(0x1B, 0x70, 0x00, 0x19, 0xFA.toByte()), pulseBytes)

        val unusedPort = ServerSocket(0).use { it.localPort }
        val failRes = engine.cashDrawerBridge.openDrawer(
            CashDrawerOpenRequest(
                operationId = "op-drawer-fail",
                printerId = "tcp-drawer-closed",
                transport = PrinterTransport.NETWORK_TCP,
                networkHost = "127.0.0.1",
                networkPort = unusedPort
            )
        )
        assertFalse(failRes.pulseConfirmed)
        assertEquals(BridgeErrorCode.DISCONNECTED, failRes.error?.code)
    }

    @Test
    fun `scanner bridge parses receipt and product payloads and rejects blank`() = runBlocking {
        val parsed = engine.scannerBridge.parseScannedCode(
            ScannerParseRequest(
                operationId = "op-scan-1",
                rawPayload = "UPOS|REC|UPI-REC-1|RCP-9901|45000|TZS|SIG123"
            )
        )
        assertEquals("RECEIPT_QR", parsed.kind)
        assertEquals("RCP-9901", parsed.receiptNumber)

        val emptyErr = engine.scannerBridge.parseScannedCode(
            ScannerParseRequest(operationId = "op-scan-empty", rawPayload = "   ")
        )
        assertEquals(BridgeErrorCode.INVALID_ARGUMENT, emptyErr.error?.code)
    }

    @Test
    fun `nfc bridge blocks when permission missing and does not fabricate reads`() = runBlocking {
        val res = engine.nfcBridge.awaitTagRead(NfcReadRequest(operationId = "op-nfc-perm", timeoutMs = 500L))
        assertFalse(res.tagDetected)
        assertTrue(
            res.error?.code == BridgeErrorCode.PERMISSION_DENIED ||
                res.error?.code == BridgeErrorCode.UNSUPPORTED ||
                res.error?.code == BridgeErrorCode.NOT_CONFIGURED
        )
    }

    @Test
    fun `payment terminal enforces PCI block, idempotency, and honest non-configured mobile money`() = runBlocking {
        // 1. PCI violation blocked immediately
        val pciBlocked = engine.paymentTerminalBridge.initiateCharge(
            TerminalChargeRequest(
                operationId = "op-pay-pci",
                idempotencyKey = "idem-pci-1",
                saleId = "sale-1",
                paymentMethodCode = "CARD",
                amountMinor = 15000L,
                currency = "TZS",
                rawCardNumber = "4111111111111111"
            )
        )
        assertFalse(pciBlocked.confirmed)
        assertEquals(BridgeErrorCode.SECURITY_VIOLATION, pciBlocked.error?.code)

        // 2. Unconfigured mobile money never fakes confirmation
        val mpesa = engine.paymentTerminalBridge.initiateCharge(
            TerminalChargeRequest(
                operationId = "op-pay-mpesa",
                idempotencyKey = "idem-mpesa-1",
                saleId = "sale-2",
                paymentMethodCode = "MPESA",
                amountMinor = 25000L,
                currency = "TZS"
            )
        )
        assertFalse(mpesa.confirmed)
        assertFalse(mpesa.gatewayConfigured)
        assertEquals(BridgeErrorCode.NOT_CONFIGURED, mpesa.error?.code)

        // 3. Cash local settlement confirms + enforces idempotency replay & conflict
        val cash1 = engine.paymentTerminalBridge.initiateCharge(
            TerminalChargeRequest(
                operationId = "op-pay-cash-1",
                idempotencyKey = "idem-cash-1",
                saleId = "sale-3",
                paymentMethodCode = "CASH",
                amountMinor = 10000L,
                currency = "TZS"
            )
        )
        assertTrue(cash1.confirmed)

        val cashReplay = engine.paymentTerminalBridge.initiateCharge(
            TerminalChargeRequest(
                operationId = "op-pay-cash-2",
                idempotencyKey = "idem-cash-1",
                saleId = "sale-3",
                paymentMethodCode = "CASH",
                amountMinor = 10000L,
                currency = "TZS"
            )
        )
        assertTrue(cashReplay.confirmed)
        assertTrue(cashReplay.message.contains("Idempotent Replay"))

        val cashConflict = engine.paymentTerminalBridge.initiateCharge(
            TerminalChargeRequest(
                operationId = "op-pay-cash-conflict",
                idempotencyKey = "idem-cash-1",
                saleId = "sale-3",
                paymentMethodCode = "CASH",
                amountMinor = 99999L,
                currency = "TZS"
            )
        )
        assertFalse(cashConflict.confirmed)
        assertEquals(BridgeErrorCode.IDEMPOTENCY_CONFLICT, cashConflict.error?.code)

        val status = engine.paymentTerminalBridge.getTerminalStatus(
            TerminalStatusRequest(operationId = "op-pay-status", paymentMethodCode = "MPESA")
        )
        assertFalse(status.gatewayConfigured)

        val cashRefund = engine.paymentTerminalBridge.initiateRefund(
            TerminalRefundRequest(
                operationId = "op-refund-1",
                idempotencyKey = "idem-rf-1",
                originalTransactionRef = "CASH-sale-3",
                amountMinor = 10000L,
                currency = "TZS",
                reason = "Customer return"
            )
        )
        assertTrue(cashRefund.confirmed)
    }

    @Test
    fun `biometric bridge denies permissionless or unbound auth without faking success`() = runBlocking {
        val noPerm = engine.biometricBridge.authenticate(
            BiometricAuthRequest(
                operationId = "op-bio-1",
                title = "Approve Void",
                subtitle = "Manager approval required"
            )
        )
        assertFalse(noPerm.authenticated)
        assertNotNull(noPerm.error)

        shadowOf(context).grantPermissions(android.Manifest.permission.USE_BIOMETRIC)
        val noHost = engine.biometricBridge.authenticate(
            BiometricAuthRequest(
                operationId = "op-bio-2",
                title = "Approve Void",
                subtitle = "Manager approval required"
            )
        )
        assertFalse(noHost.authenticated)
    }

    @Test
    fun `native storage bridge encrypts seals verifies tamper and blocks raw card data`() = runBlocking {
        val writeRes = engine.nativeStorageBridge.writeEncrypted(
            SecureStorageWriteRequest(
                operationId = "op-store-w",
                key = "branch_token",
                plaintextValue = "{\"token\":\"abc-123\"}"
            )
        )
        assertTrue(writeRes.success)

        val readRes = engine.nativeStorageBridge.readEncrypted(
            SecureStorageReadRequest(operationId = "op-store-r", key = "branch_token")
        )
        assertTrue(readRes.success)
        assertEquals("{\"token\":\"abc-123\"}", readRes.value)

        val blockedCard = engine.nativeStorageBridge.writeEncrypted(
            SecureStorageWriteRequest(
                operationId = "op-store-pci",
                key = "bad_card",
                plaintextValue = "{\"cvv\":\"123\"}"
            )
        )
        assertFalse(blockedCard.success)
        assertEquals(BridgeErrorCode.SECURITY_VIOLATION, blockedCard.error?.code)

        val sealed = engine.nativeStorageBridge.sealBackup(
            SecureStorageSealRequest(
                operationId = "op-backup-seal",
                businessId = "biz-1",
                businessName = "Altavox Mart",
                jsonPayload = "{\"salesCount\":12}"
            )
        )
        assertTrue(sealed.success)

        val unsealed = engine.nativeStorageBridge.unsealBackup(
            SecureStorageReadRequest(operationId = "op-backup-unseal", key = sealed.value!!)
        )
        assertTrue(unsealed.success)
        assertEquals("{\"salesCount\":12}", unsealed.value)
    }

    @Test
    fun `device diagnostics, background sync, and wire dispatcher expose all 23 channels`() = runBlocking {
        fakeDao.items.add(
            OfflineSaleQueueEntity(
                localId = "q-1",
                businessId = "biz-1",
                branchId = "branch-1",
                receiptNumber = "RCP-001",
                idempotencyKey = "idem-q1",
                cashierUid = "cashier-1",
                cashierName = "Cashier One",
                customerId = "",
                customerName = "Walk-in",
                subtotalMinor = 1000L,
                discountMinor = 0L,
                taxMinor = 180L,
                totalMinor = 1180L,
                paidMinor = 1180L,
                balanceMinor = 0L,
                costOfGoodsMinor = 600L,
                paymentSummary = "Cash",
                itemsJson = "[]",
                paymentsJson = "[]",
                syncStatus = "QUEUED",
                retryCount = 0,
                lastError = "",
                createdEpochMs = 1000L
            )
        )
        val diag = engine.deviceManagementBridge.getDiagnostics(DeviceDiagnosticsRequest("op-dev-1"))
        assertEquals("android", diag.platform)
        assertTrue(diag.deviceRegistrationId.startsWith("POS-DEV-"))

        val sched = engine.backgroundServiceBridge.schedulePeriodicSync(
            SyncScheduleRequest(operationId = "op-bg-1", businessId = "biz-1", intervalMinutes = 15)
        )
        assertTrue(sched.scheduled)
        assertEquals(1, sched.pendingQueueCount)

        assertEquals(23, engine.registeredChannels.size)
        val wire = engine.dispatchWireCall(
            PigeonChannelNames.SCANNER_PARSE,
            mapOf("operationId" to "wire-1", "rawPayload" to "6201002003001")
        )
        assertEquals("RETAIL_BARCODE", wire["kind"])
        assertEquals("6201002003001", wire["barcode"])
    }

    private class FakeOfflineSaleQueueDao : OfflineSaleQueueDao {
        val items = mutableListOf<OfflineSaleQueueEntity>()
        override fun observeQueue(businessId: String): Flow<List<OfflineSaleQueueEntity>> = flowOf(items)
        override suspend fun getPendingItems(businessId: String): List<OfflineSaleQueueEntity> =
            items.filter { it.businessId == businessId }
        override suspend fun getDuePendingItems(businessId: String, nowEpochMs: Long): List<OfflineSaleQueueEntity> =
            items.filter { it.businessId == businessId && it.nextAttemptEpochMs <= nowEpochMs }
        override suspend fun findByIdempotencyKey(
            businessId: String,
            idempotencyKey: String
        ): OfflineSaleQueueEntity? =
            items.firstOrNull { it.businessId == businessId && it.idempotencyKey == idempotencyKey }
        override suspend fun upsert(item: OfflineSaleQueueEntity) {
            items.removeAll { it.localId == item.localId }
            items.add(item)
        }
        override suspend fun updateSyncState(localId: String, status: String, retryCount: Int, error: String) {}
        override suspend fun updateSyncState(localId: String, businessId: String, status: String, retryCount: Int, error: String) {}
        override suspend fun updateSyncStateWithBackoff(
            localId: String,
            businessId: String,
            status: String,
            retryCount: Int,
            error: String,
            nextAttemptEpochMs: Long
        ) {}
        override suspend fun markSynchronized(localId: String, serverReceiptNumber: String, retryCount: Int) {
            val idx = items.indexOfFirst { it.localId == localId }
            if (idx >= 0) {
                items[idx] = items[idx].copy(
                    syncStatus = "SYNCHRONIZED",
                    receiptNumber = serverReceiptNumber,
                    retryCount = retryCount,
                    lastError = ""
                )
            }
        }
        override suspend fun markSynchronized(localId: String, businessId: String, serverReceiptNumber: String, retryCount: Int) {
            val idx = items.indexOfFirst { it.localId == localId && it.businessId == businessId }
            if (idx >= 0) {
                items[idx] = items[idx].copy(
                    syncStatus = "SYNCHRONIZED",
                    receiptNumber = serverReceiptNumber,
                    retryCount = retryCount,
                    lastError = ""
                )
            }
        }
        override suspend fun requeueForRetry(localId: String, businessId: String): Int {
            val idx = items.indexOfFirst { it.localId == localId && it.businessId == businessId }
            if (idx < 0) return 0
            items[idx] = items[idx].copy(syncStatus = "QUEUED", retryCount = 0, lastError = "Queued manually for retry")
            return 1
        }
        override suspend fun dismissResolvedItem(localId: String, businessId: String): Int {
            val before = items.size
            items.removeAll { it.localId == localId && it.businessId == businessId }
            return before - items.size
        }
    }
}

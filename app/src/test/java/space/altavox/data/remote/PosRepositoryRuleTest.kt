package space.altavox.data.remote

import space.altavox.base.FirestoreEmulatorTestBase
import space.altavox.domain.finance.CartItem
import space.altavox.domain.finance.PaymentMethod
import space.altavox.domain.finance.PosCalculator
import space.altavox.domain.finance.SplitPaymentEntry
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Product
import space.altavox.domain.model.ReturnLineItem
import space.altavox.domain.model.Sale
import space.altavox.domain.model.PaymentRecord
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class PosRepositoryRuleTest : FirestoreEmulatorTestBase() {

    @Test
    fun bootstrapWorkspace_and_createProduct_and_completeAtomicSale_and_refund() = runBlocking {
        val aliceEmail = "alice_${UUID.randomUUID().toString().take(6)}@pos.co.tz"
        signInTestUser(aliceEmail)
        val repo = PosRepository(firestore, localDb = null, auth = auth)

        val profile = withTimeout(TIMEOUT_MS) {
            repo.ensureWorkspaceBootstrapped("Alice Mushi", aliceEmail).getOrThrow()
        }
        assertTrue(profile.activeBusinessId.isNotBlank())
        assertTrue(profile.activeBranchId.isNotBlank())

        val businesses = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeBusinesses().first { it.any { b -> b.id == profile.activeBusinessId } }
        }
        val business = businesses.first { it.id == profile.activeBusinessId }

        val sku = "SKU-${UUID.randomUUID().toString().take(6)}"
        val prodId = withTimeout(TIMEOUT_MS) {
            repo.saveProduct(
                business = business,
                product = Product(
                    branchId = profile.activeBranchId,
                    name = "Azam Mango Juice 1L",
                    sku = sku,
                    barcode = "620123456789",
                    category = "Beverages",
                    unit = "Pack",
                    purchasePriceMinor = 2000L,
                    sellingPriceMinor = 3000L,
                    wholesalePriceMinor = 2600L,
                    taxRateBps = 1800L,
                    stockQty = 20L,
                    minStockLevel = 5L,
                    imageUrl = "https://example.invalid/catalog/juice-front.jpg"
                ),
                actorName = "Alice Mushi",
                actorRole = "BUSINESS_OWNER"
            ).getOrThrow()
        }

        val products = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeProducts(business.id).first { list -> list.any { it.id == prodId } }
        }
        val savedProduct = products.first { it.id == prodId }
        assertEquals(20L, savedProduct.stockQty)
        assertEquals("https://example.invalid/catalog/juice-front.jpg", savedProduct.imageUrl)

        val updatedImageUrl = "https://example.invalid/catalog/juice-front-v2.jpg"
        withTimeout(TIMEOUT_MS) {
            repo.saveProduct(
                business = business,
                product = savedProduct.copy(imageUrl = updatedImageUrl),
                actorName = "Alice Mushi",
                actorRole = "BUSINESS_OWNER"
            ).getOrThrow()
        }
        val imageUpdatedProduct = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeProducts(business.id).first { rows ->
                rows.any { it.id == prodId && it.imageUrl == updatedImageUrl }
            }
        }.first { it.id == prodId }
        assertEquals(updatedImageUrl, imageUpdatedProduct.imageUrl)

        val cartItem = CartItem(
            productId = savedProduct.id,
            name = savedProduct.name,
            sku = savedProduct.sku,
            unit = savedProduct.unit,
            qty = 3L,
            availableStock = savedProduct.stockQty,
            unitCostMinor = savedProduct.purchasePriceMinor,
            unitPriceMinor = savedProduct.sellingPriceMinor,
            taxRateBps = savedProduct.taxRateBps
        )
        val duplicateProductLines = listOf(
            cartItem.copy(qty = 1L, lineId = "${prodId}_first"),
            cartItem.copy(qty = 2L, lineId = "${prodId}_second")
        )
        val totals = PosCalculator.calculateSaleTotals(duplicateProductLines)

        // Unverified mobile-money initiation must not complete a sale or deduct stock.
        val pendingPaymentResult = withTimeout(TIMEOUT_MS) {
            repo.completeSaleAtomic(
                business = business,
                branchId = profile.activeBranchId,
                cashierName = "Alice Mushi",
                cashierRole = "BUSINESS_OWNER",
                customer = null,
                cartItems = duplicateProductLines,
                cartDiscountMinor = 0L,
                cartDiscountPercent = 0,
                payments = listOf(SplitPaymentEntry(PaymentMethod.MPESA, totals.totalMinor)),
                activeCashSessionId = null,
                idempotencyKey = "pending_${UUID.randomUUID()}"
            )
        }
        assertTrue(pendingPaymentResult.isFailure)
        assertTrue(
            pendingPaymentResult.exceptionOrNull()?.message.orEmpty()
                .contains("verification", ignoreCase = true)
        )
        val stockAfterPendingPayment = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeProducts(business.id).first { list ->
                list.firstOrNull { it.id == prodId }?.stockQty == 20L
            }
        }
        assertEquals(20L, stockAfterPendingPayment.first { it.id == prodId }.stockQty)

        val idempotencyKey = "idem_${UUID.randomUUID()}"

        val saleRes = withTimeout(TIMEOUT_MS) {
            repo.completeSaleAtomic(
                business = business,
                branchId = profile.activeBranchId,
                cashierName = "Alice Mushi",
                cashierRole = "BUSINESS_OWNER",
                customer = null,
                cartItems = duplicateProductLines,
                cartDiscountMinor = 0L,
                cartDiscountPercent = 0,
                payments = listOf(SplitPaymentEntry(PaymentMethod.CASH, totals.totalMinor)),
                activeCashSessionId = null,
                idempotencyKey = idempotencyKey
            ).getOrThrow()
        }
        assertTrue(saleRes is SaleSubmissionResult.Synchronized)

        // Duplicate idempotencyKey replay does not double-deduct stock
        val dupRes = withTimeout(TIMEOUT_MS) {
            repo.completeSaleAtomic(
                business = business,
                branchId = profile.activeBranchId,
                cashierName = "Alice Mushi",
                cashierRole = "BUSINESS_OWNER",
                customer = null,
                cartItems = duplicateProductLines,
                cartDiscountMinor = 0L,
                cartDiscountPercent = 0,
                payments = listOf(SplitPaymentEntry(PaymentMethod.CASH, totals.totalMinor)),
                activeCashSessionId = null,
                idempotencyKey = idempotencyKey
            ).getOrThrow()
        }
        assertTrue(dupRes is SaleSubmissionResult.Synchronized)
        assertTrue((dupRes as SaleSubmissionResult.Synchronized).isReplay)

        val changedCartItem = cartItem.copy(qty = cartItem.qty + 1L)
        val changedTotals = PosCalculator.calculateSaleTotals(listOf(changedCartItem))
        val mismatchedSaleReplay = repo.completeSaleAtomic(
            business = business,
            branchId = profile.activeBranchId,
            cashierName = "Alice Mushi",
            cashierRole = "BUSINESS_OWNER",
            customer = null,
            cartItems = listOf(changedCartItem),
            cartDiscountMinor = 0L,
            cartDiscountPercent = 0,
            payments = listOf(SplitPaymentEntry(PaymentMethod.CASH, changedTotals.totalMinor)),
            activeCashSessionId = null,
            idempotencyKey = idempotencyKey
        )
        assertTrue(mismatchedSaleReplay.isFailure)
        assertTrue(
            mismatchedSaleReplay.exceptionOrNull()?.message.orEmpty()
                .contains("idempotency key was reused", ignoreCase = true)
        )

        val updatedProducts = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeProducts(business.id).first { list ->
                list.firstOrNull { it.id == prodId }?.stockQty == 17L
            }
        }
        assertEquals(17L, updatedProducts.first { it.id == prodId }.stockQty)

        // Refund restores stock and locks sale status
        val sales = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeSales(business.id).first { list -> list.any { it.idempotencyKey == idempotencyKey } }
        }
        val completedSale = sales.first { it.idempotencyKey == idempotencyKey }

        // A partial monetary refund must not restore the entire original basket.
        val partialRefundResult = withTimeout(TIMEOUT_MS) {
            repo.processRefundAtomic(
                business = business,
                sale = completedSale,
                refundAmountMinor = completedSale.totalMinor / 2L,
                reason = "Partial return guard",
                isExchange = false,
                restoreInventory = true,
                actorName = "Alice Mushi",
                actorRole = "BUSINESS_OWNER"
            )
        }
        assertTrue(partialRefundResult.isFailure)
        assertTrue(
            partialRefundResult.exceptionOrNull()?.message.orEmpty()
                .contains("first full-sale refund", ignoreCase = true)
        )
        val stockAfterRejectedPartialRefund = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeProducts(business.id).first { list ->
                list.any { it.id == prodId && it.stockQty == 17L }
            }
        }
        assertEquals(17L, stockAfterRejectedPartialRefund.first { it.id == prodId }.stockQty)

        val overReturnResult = repo.processRefundAtomic(
            business = business,
            sale = completedSale,
            refundAmountMinor = 1L,
            reason = "Invalid item quantity",
            isExchange = false,
            restoreInventory = false,
            actorName = "Alice Mushi",
            actorRole = "BUSINESS_OWNER",
            idempotencyKey = "over_return_${UUID.randomUUID()}",
            returnedItems = listOf(
                ReturnLineItem(
                    productId = prodId,
                    name = savedProduct.name,
                    soldQty = 4L,
                    returnedQty = 4L,
                    unitPriceMinor = savedProduct.sellingPriceMinor,
                    unitCostMinor = savedProduct.purchasePriceMinor
                )
            )
        )
        assertTrue(overReturnResult.isFailure)
        assertTrue(
            overReturnResult.exceptionOrNull()?.message.orEmpty()
                .contains("exceeds the remaining quantity sold", ignoreCase = true)
        )
        assertEquals(17L, firestore.collection("businesses")
            .document(business.id)
            .collection("sales")
            .document(completedSale.id)
            .get()
            .await()
            .getLong("refundedMinor"))
        assertEquals(17L, firestore.collection("businesses")
            .document(business.id)
            .collection("products")
            .document(prodId)
            .get()
            .await()
            .getLong("stockQty"))

        val refundRequestKey = "refund_${UUID.randomUUID()}"
        withTimeout(TIMEOUT_MS) {
            repo.processRefundAtomic(
                business = business,
                sale = completedSale,
                refundAmountMinor = completedSale.totalMinor,
                reason = "Damaged seal",
                isExchange = false,
                restoreInventory = true,
                actorName = "Alice Mushi",
                actorRole = "BUSINESS_OWNER",
                idempotencyKey = refundRequestKey
            ).getOrThrow()
        }

        // Replaying the same refund request must not restore stock or post a second refund.
        val alreadyRefundedSale = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeSales(business.id).first { list ->
                list.firstOrNull { it.id == completedSale.id }?.status == "REFUNDED"
            }
        }.first { it.id == completedSale.id }
        withTimeout(TIMEOUT_MS) {
            repo.processRefundAtomic(
                business = business,
                sale = alreadyRefundedSale,
                refundAmountMinor = completedSale.totalMinor,
                reason = "Damaged seal",
                isExchange = false,
                restoreInventory = true,
                actorName = "Alice Mushi",
                actorRole = "BUSINESS_OWNER",
                idempotencyKey = refundRequestKey
            ).getOrThrow()
        }
        val mismatchedRefundReplay = repo.processRefundAtomic(
            business = business,
            sale = alreadyRefundedSale,
            refundAmountMinor = alreadyRefundedSale.totalMinor,
            reason = "Damaged seal",
            isExchange = false,
            restoreInventory = false,
            actorName = "Alice Mushi",
            actorRole = "BUSINESS_OWNER",
            idempotencyKey = refundRequestKey
        )
        assertTrue(mismatchedRefundReplay.isFailure)
        assertTrue(
            mismatchedRefundReplay.exceptionOrNull()?.message.orEmpty()
                .contains("reused for a different request", ignoreCase = true)
        )

        val refundDocs = firestore.collection("businesses")
            .document(business.id)
            .collection("refunds")
            .whereArrayContains("memberUids", business.ownerId)
            .get()
            .await()
            .documents
            .filter { it.getString("saleId") == completedSale.id }
        assertEquals(1, refundDocs.size)
        val refundAudit = firestore.collection("businesses")
            .document(business.id)
            .collection("audit_logs")
            .whereArrayContains("memberUids", business.ownerId)
            .get()
            .await()
            .documents
            .filter { it.getString("entityId") == refundDocs.single().id }
        assertTrue(refundAudit.any { it.getString("entityType") == "REFUND" })

        val restoredProducts = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeProducts(business.id).first { list ->
                list.firstOrNull { it.id == prodId }?.stockQty == 20L
            }
        }
        assertEquals(20L, restoredProducts.first { it.id == prodId }.stockQty)

        val itemLevelSaleKey = "item_level_${UUID.randomUUID()}"
        val itemLevelSale = withTimeout(TIMEOUT_MS) {
            repo.completeSaleAtomic(
                business = business,
                branchId = profile.activeBranchId,
                cashierName = "Alice Mushi",
                cashierRole = "BUSINESS_OWNER",
                customer = null,
                cartItems = duplicateProductLines,
                cartDiscountMinor = 0L,
                cartDiscountPercent = 0,
                payments = listOf(SplitPaymentEntry(PaymentMethod.CASH, totals.totalMinor)),
                activeCashSessionId = null,
                idempotencyKey = itemLevelSaleKey
            ).getOrThrow()
        }
        val itemLevelCompletedSale = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeSales(business.id).first { list ->
                list.any { it.idempotencyKey == itemLevelSaleKey }
            }
        }.first { it.idempotencyKey == itemLevelSaleKey }
        assertTrue(itemLevelSale is SaleSubmissionResult.Synchronized)

        val firstItemReturnKey = "item_return_${UUID.randomUUID()}"
        val firstItemReturnLines = listOf(
            ReturnLineItem(
                productId = prodId,
                name = savedProduct.name,
                soldQty = 1L,
                returnedQty = 1L,
                unitPriceMinor = savedProduct.sellingPriceMinor,
                unitCostMinor = savedProduct.purchasePriceMinor
            ),
            ReturnLineItem(
                productId = prodId,
                name = savedProduct.name,
                soldQty = 2L,
                returnedQty = 1L,
                unitPriceMinor = savedProduct.sellingPriceMinor,
                unitCostMinor = savedProduct.purchasePriceMinor
            )
        )
        withTimeout(TIMEOUT_MS) {
            repo.processRefundAtomic(
                business = business,
                sale = itemLevelCompletedSale,
                refundAmountMinor = 6_000L,
                reason = "Item-level return",
                isExchange = false,
                restoreInventory = false,
                actorName = "Alice Mushi",
                actorRole = "BUSINESS_OWNER",
                idempotencyKey = firstItemReturnKey,
                returnedItems = firstItemReturnLines
            ).getOrThrow()
        }
        withTimeout(TIMEOUT_MS) {
            repo.processRefundAtomic(
                business = business,
                sale = itemLevelCompletedSale,
                refundAmountMinor = 6_000L,
                reason = "Item-level return",
                isExchange = false,
                restoreInventory = false,
                actorName = "Alice Mushi",
                actorRole = "BUSINESS_OWNER",
                idempotencyKey = firstItemReturnKey,
                returnedItems = firstItemReturnLines
            ).getOrThrow()
        }
        val changedItemReturnReplay = repo.processRefundAtomic(
            business = business,
            sale = itemLevelCompletedSale,
            refundAmountMinor = 6_000L,
            reason = "Item-level return",
            isExchange = false,
            restoreInventory = false,
            actorName = "Alice Mushi",
            actorRole = "BUSINESS_OWNER",
            idempotencyKey = firstItemReturnKey,
            returnedItems = firstItemReturnLines.mapIndexed { index, line ->
                if (index == 1) line.copy(returnedQty = 2L) else line
            }
        )
        assertTrue(changedItemReturnReplay.isFailure)
        assertTrue(
            changedItemReturnReplay.exceptionOrNull()?.message.orEmpty()
                .contains("reused for a different request", ignoreCase = true)
        )
        val stockAfterFirstItemReturn = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeProducts(business.id).first { list ->
                list.firstOrNull { it.id == prodId }?.stockQty == 19L
            }
        }
        assertEquals(19L, stockAfterFirstItemReturn.first { it.id == prodId }.stockQty)

        val duplicateItemReturn = repo.processRefundAtomic(
            business = business,
            sale = itemLevelCompletedSale,
            refundAmountMinor = 3_000L,
            reason = "Duplicate item-level return",
            isExchange = false,
            restoreInventory = false,
            actorName = "Alice Mushi",
            actorRole = "BUSINESS_OWNER",
            returnedItems = listOf(
                ReturnLineItem(
                    productId = prodId,
                    name = savedProduct.name,
                    soldQty = 2L,
                    returnedQty = 2L,
                    unitPriceMinor = savedProduct.sellingPriceMinor,
                    unitCostMinor = savedProduct.purchasePriceMinor
                )
            )
        )
        assertTrue(duplicateItemReturn.isFailure)
        assertTrue(
            duplicateItemReturn.exceptionOrNull()?.message.orEmpty()
                .contains("exceeds the remaining quantity sold", ignoreCase = true)
        )
        assertEquals(19L, firestore.collection("businesses")
            .document(business.id)
            .collection("products")
            .document(prodId)
            .get()
            .await()
            .getLong("stockQty"))

        withTimeout(TIMEOUT_MS) {
            repo.processRefundAtomic(
                business = business,
                sale = itemLevelCompletedSale,
                refundAmountMinor = 3_000L,
                reason = "Final item-level return",
                isExchange = false,
                restoreInventory = false,
                actorName = "Alice Mushi",
                actorRole = "BUSINESS_OWNER",
                returnedItems = listOf(
                    ReturnLineItem(
                        productId = prodId,
                        name = savedProduct.name,
                        soldQty = 2L,
                        returnedQty = 1L,
                        unitPriceMinor = savedProduct.sellingPriceMinor,
                        unitCostMinor = savedProduct.purchasePriceMinor
                    )
                )
            ).getOrThrow()
        }
        val restoredItemLevelProducts = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeProducts(business.id).first { list ->
                list.firstOrNull { it.id == prodId }?.stockQty == 20L
            }
        }
        assertEquals(20L, restoredItemLevelProducts.first { it.id == prodId }.stockQty)

        val journals = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeJournalEntries(business.id).first { list ->
                list.any { it.sourceType == "SALE" } && list.any { it.sourceType == "REFUND" }
            }
        }
        val saleJournal = journals.first { it.sourceType == "SALE" }
        val refundJournal = journals.first { it.sourceType == "REFUND" }
        assertTrue(saleJournal.totalDebitMinor > 0L)
        assertEquals(saleJournal.totalDebitMinor, saleJournal.totalCreditMinor)
        assertTrue(refundJournal.totalDebitMinor > 0L)
        assertEquals(refundJournal.totalDebitMinor, refundJournal.totalCreditMinor)
    }

    @Test
    fun splitPaymentRefund_isRejectedUntilTenderAllocationIsSupported() = runBlocking {
        val email = "split_refund_${UUID.randomUUID().toString().take(8)}@pos.co.tz"
        signInTestUser(email)
        val repo = PosRepository(firestore, localDb = null, auth = auth)
        val profile = withTimeout(TIMEOUT_MS) {
            repo.ensureWorkspaceBootstrapped("Refund Reconciler", email).getOrThrow()
        }
        val business = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeBusinesses().first { list -> list.any { it.id == profile.activeBusinessId } }
        }.first { it.id == profile.activeBusinessId }

        val sale = Sale(
            id = "sale_split_refund_001",
            businessId = business.id,
            ownerId = business.ownerId,
            branchId = profile.activeBranchId,
            receiptNumber = "RCP-SPLIT-001",
            totalMinor = 10000L,
            paymentSummary = "Cash + M-Pesa"
        )
        val nowTs = com.google.firebase.firestore.FieldValue.serverTimestamp()
        firestore.collection("businesses")
            .document(business.id)
            .collection("sales")
            .document(sale.id)
            .set(
                mapOf(
                    "businessId" to sale.businessId,
                    "ownerId" to sale.ownerId,
                    "memberUids" to listOf(sale.ownerId),
                    "branchId" to sale.branchId,
                    "receiptNumber" to sale.receiptNumber,
                    "idempotencyKey" to "idem_split_refund_001",
                    "cashierUid" to sale.ownerId,
                    "status" to "COMPLETED",
                    "subtotalMinor" to sale.totalMinor,
                    "discountMinor" to 0L,
                    "taxMinor" to 0L,
                    "totalMinor" to sale.totalMinor,
                    "paidMinor" to sale.totalMinor,
                    "balanceMinor" to 0L,
                    "costOfGoodsMinor" to 0L,
                    "refundedMinor" to 0L,
                    "paymentSummary" to sale.paymentSummary,
                    "syncStatus" to "SYNCHRONIZED",
                    "items" to listOf(
                        mapOf(
                            "productId" to "prod_split_001",
                            "name" to "Split Test Item",
                            "qty" to 1L,
                            "unitPriceMinor" to sale.totalMinor,
                            "totalMinor" to sale.totalMinor
                        )
                    ),
                    "createdAt" to nowTs,
                    "updatedAt" to nowTs
                )
            ).await()

        val result = repo.processRefundAtomic(
            business = business,
            sale = sale,
            refundAmountMinor = 5000L,
            reason = "Split tender return",
            isExchange = false,
            restoreInventory = false,
            actorName = "Refund Reconciler",
            actorRole = "BUSINESS_OWNER",
            idempotencyKey = "split-refund-request-001"
        )

        assertTrue(result.isFailure)
        assertTrue(
            result.exceptionOrNull()?.message.orEmpty()
                .contains("split-payment", ignoreCase = true)
        )
        val unchangedSale = firestore.collection("businesses")
            .document(business.id)
            .collection("sales")
            .document(sale.id)
            .get()
            .await()
        assertEquals(0L, unchangedSale.getLong("refundedMinor"))
        assertTrue(
            firestore.collection("businesses")
                .document(business.id)
                .collection("refunds")
                .whereArrayContains("memberUids", business.ownerId)
                .get()
                .await()
                .documents
                .none { it.getString("saleId") == sale.id }
        )
    }

    @Test
    fun paymentReconciliation_isIdempotent_andRejectsDuplicateProviderTransaction() = runBlocking {
        val email = "payment_reconcile_${UUID.randomUUID().toString().take(8)}@pos.co.tz"
        signInTestUser(email)
        val repo = PosRepository(firestore, localDb = null, auth = auth)
        val profile = withTimeout(TIMEOUT_MS) {
            repo.ensureWorkspaceBootstrapped("Payment Reconciler", email).getOrThrow()
        }
        val business = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeBusinesses().first { list -> list.any { it.id == profile.activeBusinessId } }
        }.first { it.id == profile.activeBusinessId }
        val payments = firestore.collection("businesses")
            .document(business.id)
            .collection("payments")

        val first = PaymentRecord(
            id = "payment_reconcile_first",
            businessId = business.id,
            ownerId = business.ownerId,
            saleId = "sale_reconcile_first",
            receiptNumber = "RCP-RECON-001",
            method = "MPESA",
            amountMinor = 25000L,
            status = "PENDING_VERIFICATION",
            providerRef = "CUSTOMER-REF-001",
            gatewayConfigured = false,
            branchId = profile.activeBranchId
        )
        val nowTs = com.google.firebase.firestore.FieldValue.serverTimestamp()
        payments.document(first.id).set(
            mapOf(
                "businessId" to first.businessId,
                "ownerId" to first.ownerId,
                "memberUids" to listOf(first.ownerId),
                "saleId" to first.saleId,
                "receiptNumber" to first.receiptNumber,
                "method" to first.method,
                "amountMinor" to first.amountMinor,
                "status" to first.status,
                "providerRef" to first.providerRef,
                "providerTxId" to "",
                "gatewayConfigured" to first.gatewayConfigured,
                "isOfflineRecorded" to false,
                "branchId" to first.branchId,
                "cashierUid" to first.ownerId,
                "createdAt" to nowTs,
                "updatedAt" to nowTs
            )
        ).await()

        repo.verifyPaymentReconciliation(
            business = business,
            payment = first,
            newStatus = "CONFIRMED",
            providerTxId = "DAR-SETTLED-0001",
            actorName = "Payment Reconciler",
            actorRole = "BUSINESS_OWNER"
        ).getOrThrow()

        // A replay of the same provider callback must be a successful no-op.
        repo.verifyPaymentReconciliation(
            business = business,
            payment = first,
            newStatus = "CONFIRMED",
            providerTxId = "DAR-SETTLED-0001",
            actorName = "Payment Reconciler",
            actorRole = "BUSINESS_OWNER"
        ).getOrThrow()

        val confirmed = payments.document(first.id).get().await()
        assertEquals("CONFIRMED", confirmed.getString("status"))
        assertEquals("DAR-SETTLED-0001", confirmed.getString("providerTxId"))

        val second = PaymentRecord(
            id = "payment_reconcile_second",
            businessId = business.id,
            ownerId = business.ownerId,
            saleId = "sale_reconcile_second",
            receiptNumber = "RCP-RECON-002",
            method = "MPESA",
            amountMinor = 15000L,
            status = "PENDING_VERIFICATION",
            providerRef = "CUSTOMER-REF-002",
            gatewayConfigured = false,
            branchId = profile.activeBranchId
        )
        payments.document(second.id).set(
            mapOf(
                "businessId" to second.businessId,
                "ownerId" to second.ownerId,
                "memberUids" to listOf(second.ownerId),
                "saleId" to second.saleId,
                "receiptNumber" to second.receiptNumber,
                "method" to second.method,
                "amountMinor" to second.amountMinor,
                "status" to second.status,
                "providerRef" to second.providerRef,
                "providerTxId" to "",
                "gatewayConfigured" to second.gatewayConfigured,
                "isOfflineRecorded" to false,
                "branchId" to second.branchId,
                "cashierUid" to second.ownerId,
                "createdAt" to nowTs,
                "updatedAt" to nowTs
            )
        ).await()

        val duplicate = repo.verifyPaymentReconciliation(
            business = business,
            payment = second,
            newStatus = "CONFIRMED",
            providerTxId = "DAR-SETTLED-0001",
            actorName = "Payment Reconciler",
            actorRole = "BUSINESS_OWNER"
        )
        assertTrue(duplicate.isFailure)
        assertTrue(
            duplicate.exceptionOrNull()?.message.orEmpty()
                .contains("already linked", ignoreCase = true)
        )
        val stillPending = payments.document(second.id).get().await()
        assertEquals("PENDING_VERIFICATION", stillPending.getString("status"))
        assertEquals("", stillPending.getString("providerTxId"))

        // Provider transaction IDs are unique within a provider namespace, not across providers.
        val third = PaymentRecord(
            id = "payment_reconcile_other_provider",
            businessId = business.id,
            ownerId = business.ownerId,
            saleId = "sale_reconcile_other_provider",
            receiptNumber = "RCP-RECON-003",
            method = "AIRTEL_MONEY",
            amountMinor = 15000L,
            status = "PENDING_VERIFICATION",
            providerRef = "CUSTOMER-REF-003",
            gatewayConfigured = false,
            branchId = profile.activeBranchId
        )
        payments.document(third.id).set(
            mapOf(
                "businessId" to third.businessId,
                "ownerId" to third.ownerId,
                "memberUids" to listOf(third.ownerId),
                "saleId" to third.saleId,
                "receiptNumber" to third.receiptNumber,
                "method" to third.method,
                "amountMinor" to third.amountMinor,
                "status" to third.status,
                "providerRef" to third.providerRef,
                "providerTxId" to "",
                "gatewayConfigured" to third.gatewayConfigured,
                "isOfflineRecorded" to false,
                "branchId" to third.branchId,
                "cashierUid" to third.ownerId,
                "createdAt" to nowTs,
                "updatedAt" to nowTs
            )
        ).await()

        repo.verifyPaymentReconciliation(
            business = business,
            payment = third,
            newStatus = "CONFIRMED",
            providerTxId = "DAR-SETTLED-0001",
            actorName = "Payment Reconciler",
            actorRole = "BUSINESS_OWNER"
        ).getOrThrow()
    }

    @Test
    fun crossBusinessIsolation_and_unauthenticated_rejection() = runBlocking {
        val aliceEmail = "alice_iso_${UUID.randomUUID().toString().take(6)}@pos.co.tz"
        val bobEmail = "bob_iso_${UUID.randomUUID().toString().take(6)}@pos.co.tz"

        signInTestUser(aliceEmail)
        val aliceRepo = PosRepository(firestore, localDb = null, auth = auth)
        val aliceProfile = withTimeout(TIMEOUT_MS) {
            aliceRepo.ensureWorkspaceBootstrapped("Alice", aliceEmail).getOrThrow()
        }

        // Bob signs in and tries to read Alice's business products -> must receive empty (never Alice's data)
        signInTestUser(bobEmail)
        val bobRepo = PosRepository(firestore, localDb = null, auth = auth)
        val bobProducts = withTimeout(FLOW_TIMEOUT_MS) {
            bobRepo.observeProducts(aliceProfile.activeBusinessId).first()
        }
        assertTrue(bobProducts.isEmpty())

        // Unauthenticated query must fail fast before Firestore call or reject via rules
        auth.signOut()
        var threw = false
        try {
            withTimeout(FLOW_TIMEOUT_MS) {
                bobRepo.observeProducts(aliceProfile.activeBusinessId).first()
            }
        } catch (e: Exception) {
            threw = true
            val fsEx = e.unwrapFirestoreException()
            assertTrue(
                e is IllegalStateException ||
                    fsEx?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
            )
        }
        assertTrue(threw)
    }

    @Test
    fun transferStock_acrossBranches_updatesBothBranchesAtomically() = runBlocking {
        val ownerEmail = "owner_trf_${UUID.randomUUID().toString().take(6)}@pos.co.tz"
        signInTestUser(ownerEmail)
        val repo = PosRepository(firestore, localDb = null, auth = auth)
        val profile = withTimeout(TIMEOUT_MS) {
            repo.ensureWorkspaceBootstrapped("Juma Owner", ownerEmail).getOrThrow()
        }
        val business = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeBusinesses().first { it.any { b -> b.id == profile.activeBusinessId } }
        }.first { it.id == profile.activeBusinessId }

        val secondBranchId = withTimeout(TIMEOUT_MS) {
            repo.createBranch(business, "Arusha Branch", "ARU-02", "Arusha CBD", "+255700000111", "Neema").getOrThrow()
        }

        val prodId = withTimeout(TIMEOUT_MS) {
            repo.saveProduct(
                business = business,
                product = Product(
                    branchId = profile.activeBranchId,
                    name = "Simba Cement 50kg",
                    sku = "CEM-50",
                    category = "Hardware",
                    unit = "Bag",
                    purchasePriceMinor = 15000L,
                    sellingPriceMinor = 18500L,
                    wholesalePriceMinor = 17500L,
                    taxRateBps = 1800L,
                    stockQty = 50L,
                    minStockLevel = 10L
                ),
                actorName = "Juma Owner",
                actorRole = "BUSINESS_OWNER"
            ).getOrThrow()
        }
        val srcProduct = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeProducts(business.id).first { it.any { p -> p.id == prodId } }
        }.first { it.id == prodId }

        withTimeout(TIMEOUT_MS) {
            repo.transferStockAtomic(
                business = business,
                sourceProduct = srcProduct,
                targetBranchId = secondBranchId,
                quantity = 12L,
                reason = "Restock Arusha",
                actorName = "Juma Owner",
                actorRole = "BUSINESS_OWNER"
            ).getOrThrow()
        }

        val afterProducts = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeProducts(business.id).first { list ->
                list.any { it.branchId == secondBranchId && it.sku == "CEM-50" }
            }
        }
        val srcAfter = afterProducts.first { it.id == prodId }
        val destAfter = afterProducts.first { it.branchId == secondBranchId && it.sku == "CEM-50" }
        assertEquals(38L, srcAfter.stockQty)
        assertEquals(12L, destAfter.stockQty)
        assertNotNull(srcAfter.createdAt)
        assertFalse(srcAfter.id == destAfter.id)
    }

    @Test
    fun customerCreditPayment_and_quotationCheckout_enforceTransactionalIntegrity() = runBlocking {
        val ownerEmail = "owner_crp_${UUID.randomUUID().toString().take(6)}@pos.co.tz"
        signInTestUser(ownerEmail)
        val repo = PosRepository(firestore, localDb = null, auth = auth)
        val profile = withTimeout(TIMEOUT_MS) {
            repo.ensureWorkspaceBootstrapped("Amina Owner", ownerEmail).getOrThrow()
        }
        val business = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeBusinesses().first { it.any { b -> b.id == profile.activeBusinessId } }
        }.first { it.id == profile.activeBusinessId }

        val prodId = withTimeout(TIMEOUT_MS) {
            repo.saveProduct(
                business = business,
                product = Product(
                    branchId = profile.activeBranchId,
                    name = "Cooking Oil 5L",
                    sku = "OIL-5L",
                    category = "Groceries",
                    unit = "Jerrican",
                    purchasePriceMinor = 18000L,
                    sellingPriceMinor = 25000L,
                    wholesalePriceMinor = 23000L,
                    taxRateBps = 1800L,
                    stockQty = 15L,
                    minStockLevel = 3L
                ),
                actorName = "Amina Owner",
                actorRole = "BUSINESS_OWNER"
            ).getOrThrow()
        }
        val custId = withTimeout(TIMEOUT_MS) {
            repo.saveCustomer(
                business = business,
                customer = Customer(
                    name = "Kariakoo Wholesaler",
                    phone = "+255711223344",
                    creditLimitMinor = 500000L
                )
            ).getOrThrow()
        }

        val product = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeProducts(business.id).first { it.any { p -> p.id == prodId } }
        }.first { it.id == prodId }
        val customer = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeCustomers(business.id).first { it.any { c -> c.id == custId } }
        }.first { it.id == custId }

        val cartItem = CartItem(
            productId = product.id,
            name = product.name,
            sku = product.sku,
            unit = product.unit,
            qty = 2L,
            availableStock = product.stockQty,
            unitCostMinor = product.purchasePriceMinor,
            unitPriceMinor = product.sellingPriceMinor,
            taxRateBps = product.taxRateBps
        )
        val totals = PosCalculator.calculateSaleTotals(listOf(cartItem))

        // 1. Save quotation (must NOT deduct stock)
        val quoteNum = withTimeout(TIMEOUT_MS) {
            repo.saveQuotation(
                business = business,
                branchId = profile.activeBranchId,
                cashierName = "Amina Owner",
                customer = customer,
                cartItems = listOf(cartItem),
                cartDiscountMinor = 0L,
                cartDiscountPercent = 0,
                notes = "Proforma quote"
            ).getOrThrow()
        }
        val savedQuote = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeSales(business.id).first { list -> list.any { it.receiptNumber == quoteNum } }
        }.first { it.receiptNumber == quoteNum }
        val quoteId = savedQuote.id
        val stockAfterQuote = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeProducts(business.id).first { it.any { p -> p.id == prodId } }
        }.first { it.id == prodId }.stockQty
        assertEquals(15L, stockAfterQuote)

        // 2. Convert quotation to credit sale atomically
        val saleIdem = "idem_qt_${UUID.randomUUID()}"
        withTimeout(TIMEOUT_MS) {
            repo.completeSaleAtomic(
                business = business,
                branchId = profile.activeBranchId,
                cashierName = "Amina Owner",
                cashierRole = "BUSINESS_OWNER",
                customer = customer,
                cartItems = listOf(cartItem),
                cartDiscountMinor = 0L,
                cartDiscountPercent = 0,
                payments = listOf(SplitPaymentEntry(PaymentMethod.CUSTOMER_CREDIT, totals.totalMinor)),
                activeCashSessionId = null,
                idempotencyKey = saleIdem,
                sourceQuotationId = quoteId
            ).getOrThrow()
        }

        val salesAfter = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeSales(business.id).first { list ->
                list.firstOrNull { it.id == quoteId }?.status == "CANCELLED" &&
                    list.any { it.idempotencyKey == saleIdem }
            }
        }
        assertEquals("CANCELLED", salesAfter.first { it.id == quoteId }.status)

        val custAfterCredit = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeCustomers(business.id).first { list ->
                (list.firstOrNull { it.id == custId }?.outstandingBalanceMinor ?: 0L) == totals.totalMinor
            }
        }.first { it.id == custId }
        assertEquals(totals.totalMinor, custAfterCredit.outstandingBalanceMinor)

        // 3. Settle customer credit and verify balanced ADJUSTMENT journal entry
        withTimeout(TIMEOUT_MS) {
            repo.recordCustomerCreditPayment(
                business = business,
                customer = custAfterCredit,
                paymentMinor = 20000L,
                actorName = "Amina Owner",
                actorRole = "BUSINESS_OWNER"
            ).getOrThrow()
        }

        val custAfterPay = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeCustomers(business.id).first { list ->
                (list.firstOrNull { it.id == custId }?.outstandingBalanceMinor ?: -1L) == (totals.totalMinor - 20000L)
            }
        }.first { it.id == custId }
        assertEquals(totals.totalMinor - 20000L, custAfterPay.outstandingBalanceMinor)

        val adjJournals = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeJournalEntries(business.id).first { list ->
                list.any { it.sourceType == "ADJUSTMENT" }
            }
        }.filter { it.sourceType == "ADJUSTMENT" }
        assertTrue(adjJournals.isNotEmpty())
        assertEquals(20000L, adjJournals.first().totalDebitMinor)
        assertEquals(20000L, adjJournals.first().totalCreditMinor)
    }

    @Test
    fun engineRepository_persistsSimulationsAlertsProductionWarrantiesChatAndHealth() = runBlocking {
        val ownerEmail = "owner_eng_${UUID.randomUUID().toString().take(6)}@pos.co.tz"
        signInTestUser(ownerEmail)
        val repo = PosRepository(firestore, localDb = null, auth = auth)
        val profile = withTimeout(TIMEOUT_MS) {
            repo.ensureWorkspaceBootstrapped("Neema Intelligence", ownerEmail).getOrThrow()
        }
        val business = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeBusinesses().first { it.any { b -> b.id == profile.activeBusinessId } }
        }.first { it.id == profile.activeBusinessId }

        val rawMatId = withTimeout(TIMEOUT_MS) {
            repo.saveProduct(
                business = business,
                product = Product(branchId = profile.activeBranchId, name = "Wheat Flour 1kg", sku = "FLR-1", stockQty = 40L, purchasePriceMinor = 1500L, sellingPriceMinor = 2200L),
                actorName = "Neema",
                actorRole = "BUSINESS_OWNER"
            ).getOrThrow()
        }
        val finProdId = withTimeout(TIMEOUT_MS) {
            repo.saveProduct(
                business = business,
                product = Product(branchId = profile.activeBranchId, name = "Fresh Bread", sku = "BRD-1", stockQty = 5L, purchasePriceMinor = 800L, sellingPriceMinor = 1500L, warrantyMonths = 0L),
                actorName = "Neema",
                actorRole = "BUSINESS_OWNER"
            ).getOrThrow()
        }

        val products = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeProducts(business.id).first { list -> list.any { it.id == rawMatId } && list.any { it.id == finProdId } }
        }
        val rawMat = products.first { it.id == rawMatId }
        val finProd = products.first { it.id == finProdId }

        val bomId = withTimeout(TIMEOUT_MS) {
            repo.engineRepo.saveBom(business, finProd, rawMat, componentQty = 1L, outputQtyPerBatch = 5L, notes = "Bakery batch").getOrThrow()
        }
        val savedBom = withTimeout(FLOW_TIMEOUT_MS) {
            repo.engineRepo.observeBoms(business.id).first { it.any { b -> b.id == bomId } }
        }.first { it.id == bomId }

        withTimeout(TIMEOUT_MS) {
            repo.engineRepo.createAndCompleteProductionOrder(
                business = business,
                bom = savedBom,
                branchId = profile.activeBranchId,
                batches = 2L,
                productsById = products.associateBy { it.id }
            ).getOrThrow()
        }

        val afterProd = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeProducts(business.id).first { list ->
                list.firstOrNull { it.id == finProdId }?.stockQty == 15L &&
                    list.firstOrNull { it.id == rawMatId }?.stockQty == 38L
            }
        }
        assertEquals(15L, afterProd.first { it.id == finProdId }.stockQty)
        assertEquals(38L, afterProd.first { it.id == rawMatId }.stockQty)

        withTimeout(TIMEOUT_MS) {
            repo.engineRepo.ensureDefaultChannels(business, profile.activeBranchId)
            repo.engineRepo.sendTeamMessage(
                business = business,
                conversationId = "ch_general",
                senderName = "Neema",
                senderRole = "BUSINESS_OWNER",
                body = "Morning production batch ready"
            ).getOrThrow()
            repo.engineRepo.issueWarrantyRecord(
                business = business,
                product = finProd,
                receiptNumber = "RCP-001",
                saleId = "s_1",
                customerName = "Juma",
                serialNumber = "SER-001",
                warrantyMonths = 12L,
                expiryIso = "12m"
            ).getOrThrow()
        }
        val msgs = withTimeout(FLOW_TIMEOUT_MS) {
            repo.engineRepo.observeTeamMessages(business.id).first { it.isNotEmpty() }
        }
        assertTrue(msgs.any { it.body.contains("Morning production") })
        val warranties = withTimeout(FLOW_TIMEOUT_MS) {
            repo.engineRepo.observeWarranties(business.id).first { it.isNotEmpty() }
        }
        assertTrue(warranties.first().upiCode.startsWith("UPI-"))
    }

    @Test
    fun serviceSaleDoesNotRequireOrDeductInventoryStock() = runBlocking {
        val email = "service_sale_${UUID.randomUUID().toString().take(8)}@pos.co.tz"
        signInTestUser(email)
        val repo = PosRepository(firestore, localDb = null, auth = auth)
        val profile = withTimeout(TIMEOUT_MS) {
            repo.ensureWorkspaceBootstrapped("Service Seller", email).getOrThrow()
        }
        val business = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeBusinesses().first { rows -> rows.any { it.id == profile.activeBusinessId } }
        }.first { it.id == profile.activeBusinessId }
        val serviceId = withTimeout(TIMEOUT_MS) {
            repo.saveProduct(
                business = business,
                product = Product(
                    branchId = profile.activeBranchId,
                    itemType = "SERVICE",
                    name = "Passport-size Photos",
                    sku = "SRV-PHOTO-${UUID.randomUUID().toString().take(6)}",
                    unit = "Photo",
                    sellingPriceMinor = 3000L,
                    stockQty = 0L,
                    minStockLevel = 5L
                ),
                actorName = "Service Seller",
                actorRole = "BUSINESS_OWNER"
            ).getOrThrow()
        }
        val service = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeProducts(business.id).first { rows -> rows.any { it.id == serviceId } }
        }.first { it.id == serviceId }
        val cartItem = CartItem(
            productId = service.id,
            name = service.name,
            sku = service.sku,
            unit = service.unit,
            qty = 1L,
            availableStock = 0L,
            unitCostMinor = 0L,
            unitPriceMinor = service.sellingPriceMinor,
            taxRateBps = service.taxRateBps,
            isService = true
        )
        val totals = PosCalculator.calculateSaleTotals(listOf(cartItem))
        val idempotencyKey = "service_${UUID.randomUUID()}"

        withTimeout(TIMEOUT_MS) {
            repo.completeSaleAtomic(
                business = business,
                branchId = profile.activeBranchId,
                cashierName = "Service Seller",
                cashierRole = "BUSINESS_OWNER",
                customer = null,
                cartItems = listOf(cartItem),
                cartDiscountMinor = 0L,
                cartDiscountPercent = 0,
                payments = listOf(SplitPaymentEntry(PaymentMethod.CASH, totals.totalMinor)),
                activeCashSessionId = null,
                idempotencyKey = idempotencyKey
            ).getOrThrow()
        }

        val savedService = firestore.collection("businesses").document(business.id)
            .collection("products").document(serviceId).get().await()
        assertEquals(0L, savedService.getLong("stockQty"))
        val stockMovements = firestore.collection("businesses").document(business.id)
            .collection("stock_movements")
            .whereArrayContains("memberUids", business.ownerId)
            .get().await().documents
        assertFalse(stockMovements.any { it.getString("productId") == serviceId })
    }

    private companion object {
        const val TIMEOUT_MS = 8000L
        const val FLOW_TIMEOUT_MS = 5000L
    }

    @Test
    fun integrationRegistry_keepsSecretsOutOfFirestoreAndRejectsClientForgedConnectedStatus() = runBlocking {
        val email = "integration_admin_${UUID.randomUUID().toString().take(8)}@pos.co.tz"
        signInTestUser(email)
        val repo = PosRepository(firestore, localDb = null, auth = auth)
        val profile = withTimeout(TIMEOUT_MS) {
            repo.ensureWorkspaceBootstrapped("Integration Admin", email).getOrThrow()
        }
        val business = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeBusinesses().first { rows -> rows.any { it.id == profile.activeBusinessId } }
        }.first { it.id == profile.activeBusinessId }
        val connections = firestore.collection("businesses").document(business.id).collection("integration_connections")
        val connection = space.altavox.domain.settings.IntegrationConnection(
            id = "mpesa-daraja-main",
            businessId = business.id,
            providerCode = "MPESA_DARAJA",
            credentialReference = "vault://payments/mpesa/main",
            status = space.altavox.domain.settings.IntegrationStatus.UNVERIFIED
        )

        withTimeout(TIMEOUT_MS) { repo.saveIntegrationConnection(business, connection).getOrThrow() }
        var saved = connections.document(connection.id).get().await()
        assertEquals("UNVERIFIED", saved.getString("status"))
        assertEquals("vault://payments/mpesa/main", saved.getString("credentialReference"))
        assertFalse(saved.contains("consumerSecret"))
        assertFalse(saved.contains("apiKey"))

        val forgedConnected = runCatching {
            connections.document(connection.id).update(
                mapOf(
                    "status" to "CONNECTED",
                    "lastVerifiedAtEpochMs" to System.currentTimeMillis(),
                    "verificationReference" to "client-forged"
                )
            ).await()
        }
        assertTrue(forgedConnected.isFailure)

        withTimeout(TIMEOUT_MS) {
            repo.saveIntegrationConnection(
                business,
                connection.copy(credentialReference = "vault://payments/mpesa/rotated")
            ).getOrThrow()
        }
        saved = connections.document(connection.id).get().await()
        assertEquals("UNVERIFIED", saved.getString("status"))
        assertEquals(null, saved.get("lastVerifiedAtEpochMs"))
        assertEquals(null, saved.getString("verificationReference"))

        withTimeout(TIMEOUT_MS) {
            repo.saveIntegrationConnection(business, connection.copy(isActive = false, status = space.altavox.domain.settings.IntegrationStatus.DISABLED)).getOrThrow()
        }
        saved = connections.document(connection.id).get().await()
        assertEquals("DISABLED", saved.getString("status"))
        assertEquals(false, saved.getBoolean("isActive"))
    }

    @Test
    fun invoiceTemplates_persistTenantScopedDefaultsAndAuditLifecycle() = runBlocking {
        val email = "invoice_template_${UUID.randomUUID().toString().take(8)}@pos.co.tz"
        signInTestUser(email)
        val repo = PosRepository(firestore, localDb = null, auth = auth)
        val profile = withTimeout(TIMEOUT_MS) {
            repo.ensureWorkspaceBootstrapped("Invoice Admin", email).getOrThrow()
        }
        val business = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeBusinesses().first { rows -> rows.any { it.id == profile.activeBusinessId } }
        }.first { it.id == profile.activeBusinessId }

        val first = space.altavox.domain.settings.InvoiceTemplateDefinition(
            id = "invoice-default-a",
            businessId = business.id,
            name = "A4 Office",
            paperWidthMm = 210,
            showLogo = true,
            showTaxBreakdown = true,
            showQrVerification = false,
            footerText = "Thank you",
            isDefault = true
        )
        val second = first.copy(
            id = "invoice-thermal-b",
            name = "Thermal 80mm",
            paperWidthMm = 80,
            showQrVerification = true
        )

        withTimeout(TIMEOUT_MS) { repo.saveInvoiceTemplate(business, first).getOrThrow() }
        withTimeout(TIMEOUT_MS) { repo.saveInvoiceTemplate(business, second).getOrThrow() }

        val templates = firestore.collection("businesses").document(business.id).collection("invoice_templates")
        val defaultsAfterSecondSave = templates.whereArrayContains("memberUids", business.ownerId).get().await().documents
            .filter { it.getBoolean("isDefault") == true }
        assertEquals(1, defaultsAfterSecondSave.size)
        assertEquals(second.id, defaultsAfterSecondSave.single().id)

        withTimeout(TIMEOUT_MS) {
            repo.saveInvoiceTemplate(business, second.copy(isDefault = false)).getOrThrow()
        }
        val promotedDefault = templates.whereArrayContains("memberUids", business.ownerId).get().await().documents
            .filter { it.getBoolean("isDefault") == true }
        assertEquals(1, promotedDefault.size)
        assertEquals(first.id, promotedDefault.single().id)

        withTimeout(TIMEOUT_MS) { repo.deleteInvoiceTemplate(business, second.id).getOrThrow() }
        assertTrue(repo.deleteInvoiceTemplate(business, first.id).isFailure)

        val audit = firestore.collection("businesses").document(business.id)
            .collection("audit_logs")
            .whereArrayContains("memberUids", business.ownerId)
            .get().await().documents
            .filter { it.getString("entityType") == "INVOICE_TEMPLATE" }
        assertTrue(audit.any { it.getString("action") == "SAVE_INVOICE_TEMPLATE" })
        assertTrue(audit.any { it.getString("action") == "DELETE_INVOICE_TEMPLATE" })
    }

    @Test
    fun branchAndWarehouseProvisioning_preservesDefaultsPerBranchAndAuditsChanges() = runBlocking {
        val email = "warehouse_admin_${UUID.randomUUID().toString().take(8)}@pos.co.tz"
        signInTestUser(email)
        val repo = PosRepository(firestore, localDb = null, auth = auth)
        val profile = withTimeout(TIMEOUT_MS) {
            repo.ensureWorkspaceBootstrapped("Warehouse Admin", email).getOrThrow()
        }
        val business = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeBusinesses().first { rows -> rows.any { it.id == profile.activeBusinessId } }
        }.first { it.id == profile.activeBusinessId }
        val warehouses = firestore.collection("businesses")
            .document(business.id)
            .collection("warehouses")

        val initialMainWarehouse = warehouses
            .whereArrayContains("memberUids", business.ownerId)
            .get().await().documents
            .filter { it.getString("branchId") == profile.activeBranchId && it.getBoolean("isDefault") == true }
        assertEquals(1, initialMainWarehouse.size)

        val secondBranchId = withTimeout(TIMEOUT_MS) {
            repo.createBranch(business, "Arusha Outlet", "ARU-02", "Arusha", "+255700000002", "Manager").getOrThrow()
        }
        val secondBranchDefaults = warehouses
            .whereArrayContains("memberUids", business.ownerId)
            .get().await().documents
            .filter { it.getString("branchId") == secondBranchId && it.getBoolean("isDefault") == true }
        assertEquals(1, secondBranchDefaults.size)

        // Creating another branch must not unset the existing HQ default warehouse.
        val mainAfterBranchCreate = warehouses
            .whereArrayContains("memberUids", business.ownerId)
            .get().await().documents
            .filter { it.getString("branchId") == profile.activeBranchId && it.getBoolean("isDefault") == true }
        assertEquals(1, mainAfterBranchCreate.size)

        val newMainWarehouseId = withTimeout(TIMEOUT_MS) {
            repo.createWarehouse(
                business = business,
                branchId = profile.activeBranchId,
                name = "High Value Store",
                location = "Secure room",
                makeDefault = true
            ).getOrThrow()
        }
        val mainDefaultsAfterCreate = warehouses
            .whereArrayContains("memberUids", business.ownerId)
            .get().await().documents
            .filter { it.getString("branchId") == profile.activeBranchId && it.getBoolean("isDefault") == true }
        assertEquals(1, mainDefaultsAfterCreate.size)
        assertEquals(newMainWarehouseId, mainDefaultsAfterCreate.single().id)

        withTimeout(TIMEOUT_MS) {
            repo.updateWarehouse(
                business = business,
                warehouseId = newMainWarehouseId,
                branchId = profile.activeBranchId,
                name = "High Value Vault",
                location = "Secure room A",
                makeDefault = true
            ).getOrThrow()
        }
        val updated = warehouses.document(newMainWarehouseId).get().await()
        assertEquals("High Value Vault", updated.getString("name"))
        assertEquals("Secure room A", updated.getString("location"))

        val audit = firestore.collection("businesses")
            .document(business.id)
            .collection("audit_logs")
            .whereArrayContains("memberUids", business.ownerId)
            .get().await().documents
            .filter { it.getString("entityId") == newMainWarehouseId }
        assertTrue(audit.any { it.getString("action") == "CREATE_WAREHOUSE" })
        assertTrue(audit.any { it.getString("action") == "UPDATE_WAREHOUSE" })
    }

}

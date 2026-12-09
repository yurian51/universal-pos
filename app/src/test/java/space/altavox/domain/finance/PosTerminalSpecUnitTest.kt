package space.altavox.domain.finance

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import space.altavox.ui.components.BusinessLogoUtils
import java.io.File
import java.io.FileOutputStream
import space.altavox.data.local.AppDatabase
import space.altavox.data.local.CachedProductEntity
import space.altavox.data.local.OfflineSaleQueueEntity
import space.altavox.data.local.OfflineSyncStates
import space.altavox.data.local.ParkedCartEntity
import space.altavox.domain.model.Business
import space.altavox.domain.model.BusinessMember
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.PosRole
import space.altavox.domain.model.RolePermissionMatrix
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.math.BigDecimal

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PosTerminalSpecUnitTest {

    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun currencyFormatter_usesTzsWithThousandSeparatorsAndZeroDecimals_neverSh() {
        assertEquals("TZS 20,000", MoneyFormatter.format(20_000L, "TZS"))
        assertEquals("TZS 0", MoneyFormatter.format(0L, "TZS"))
        assertFalse(MoneyFormatter.format(1_500L, "TZS").contains("Sh"))
        assertFalse(MoneyFormatter.format(1_500L, "TZS").contains("TSh"))
        assertEquals("1.50", MoneyFormatter.formatQuantity(BigDecimal("1.5"), decimalPlaces = 2))
    }

    @Test
    fun fractionalQuantity_respectsDecimalPlacesAndCalculatesLineTotalAndCost() {
        val bottle = CartItem(
            productId = "p_oil",
            name = "Cooking Oil",
            sku = "OIL-1L",
            unit = "bottle",
            qty = 2L,
            fractionalQty = BigDecimal("1.50"),
            availableStock = 10L,
            unitCostMinor = 4_000L,
            unitPriceMinor = 6_000L,
            taxRateBps = 1800L
        )
        assertEquals(BigDecimal("1.50"), bottle.effectiveQty)
        assertEquals(2L, bottle.effectiveStockUnitsForDeduction)
        assertEquals(9_000L, bottle.grossLineMinor)
        assertEquals(6_000L, bottle.lineCostMinor)
        assertEquals(1_620L, bottle.lineTaxMinor)
    }

    @Test
    fun workedThreeItemExample_orderOfCalculationWithItemDiscountBillDiscount18VatAndRoundOff50() {
        // Item 1: 2 x 10,000 = 20,000, 10% line discount = 2,000 -> net 18,000
        // Item 2: 3 x 4,500 = 13,500, no line discount -> net 13,500
        // Item 3: 1.50 x 1,000 = 1,500, no line discount -> net 1,500
        // Subtotal = 35,000; Line discounts = 2,000 -> After line discounts = 33,000
        // Bill discount = 1,000 fixed -> Taxable = 32,000
        // 18% VAT exclusive = 32,000 * 0.18 = 5,760 -> Pre-round = 37,760
        // Round off to nearest 50 TZS: 37,760 -> 37,750 (roundOffMinor = -10)
        val items = listOf(
            CartItem(
                productId = "p1",
                name = "A4 Ream Box",
                sku = "STN-A4",
                unit = "Box",
                qty = 2L,
                availableStock = 20L,
                unitCostMinor = 7_500L,
                unitPriceMinor = 10_000L,
                lineDiscountPercent = 10,
                taxRateBps = 1800L
            ),
            CartItem(
                productId = "p2",
                name = "Gel Pen Pack",
                sku = "STN-PEN",
                unit = "Pack",
                qty = 3L,
                availableStock = 30L,
                unitCostMinor = 3_000L,
                unitPriceMinor = 4_500L,
                taxRateBps = 1800L
            ),
            CartItem(
                productId = "p3",
                name = "Bulk Syrup",
                sku = "SYR-15",
                unit = "bottle",
                qty = 2L,
                fractionalQty = BigDecimal("1.50"),
                availableStock = 12L,
                unitCostMinor = 600L,
                unitPriceMinor = 1_000L,
                taxRateBps = 1800L
            )
        )

        val totals = PosCalculator.calculateSaleTotals(
            items = items,
            cartDiscountMinor = 1_000L,
            cartDiscountPercent = 0,
            taxInclusivePricing = false,
            additionalChargeMinor = 0L,
            roundOffStep = 50L
        )

        assertEquals(35_000L, totals.subtotalMinor)
        assertEquals(2_000L, totals.lineDiscountsMinor)
        assertEquals(1_000L, totals.cartDiscountMinor)
        assertEquals(3_000L, totals.totalDiscountMinor)
        assertEquals(32_000L, totals.taxableAmountMinor)
        assertEquals(5_760L, totals.taxMinor)
        assertEquals(-10L, totals.roundOffMinor)
        assertEquals(37_750L, totals.totalMinor)
    }

    @Test
    fun taxInclusiveAndTaxExclusive_produceIdenticalTaxAndGrandTotalForSameEconomicPrice() {
        val exclusiveItem = CartItem(
            productId = "p_ex",
            name = "Notebook",
            sku = "NB-1",
            unit = "Pcs",
            qty = 2L,
            availableStock = 20L,
            unitCostMinor = 6_000L,
            unitPriceMinor = 10_000L,
            taxRateBps = 1800L
        )
        val inclusiveItem = exclusiveItem.copy(
            productId = "p_in",
            unitPriceMinor = 11_800L // 10,000 + 18% VAT
        )

        val exTotals = PosCalculator.calculateSaleTotals(
            items = listOf(exclusiveItem),
            cartDiscountPercent = 10,
            taxInclusivePricing = false
        )
        val inTotals = PosCalculator.calculateSaleTotals(
            items = listOf(inclusiveItem),
            cartDiscountPercent = 10,
            taxInclusivePricing = true
        )

        assertEquals(exTotals.taxableAmountMinor, inTotals.taxableAmountMinor)
        assertEquals(exTotals.taxMinor, inTotals.taxMinor)
        assertEquals(exTotals.totalMinor, inTotals.totalMinor)
        assertEquals(18_000L, inTotals.taxableAmountMinor)
        assertEquals(3_240L, inTotals.taxMinor)
        assertEquals(21_240L, inTotals.totalMinor)
    }

    @Test
    fun roundOffStep50_roundsHalfUpAndDownExplicitly() {
        val itemUp = CartItem(
            productId = "r1",
            name = "Item Up",
            sku = "R1",
            unit = "Pcs",
            qty = 1L,
            availableStock = 10L,
            unitCostMinor = 500L,
            unitPriceMinor = 1_025L,
            taxRateBps = 0L
        )
        val totalsUp = PosCalculator.calculateSaleTotals(items = listOf(itemUp), roundOffStep = 50L)
        assertEquals(25L, totalsUp.roundOffMinor)
        assertEquals(1_050L, totalsUp.totalMinor)

        val itemDown = itemUp.copy(unitPriceMinor = 1_024L)
        val totalsDown = PosCalculator.calculateSaleTotals(items = listOf(itemDown), roundOffStep = 50L)
        assertEquals(-24L, totalsDown.roundOffMinor)
        assertEquals(1_000L, totalsDown.totalMinor)
    }

    @Test
    fun splitPayments_allowsCashOverpaymentChange_andBlocksNonCashOverpayment() {
        val splitCashChange = PosCalculator.calculatePayments(
            totalDueMinor = 37_750L,
            payments = listOf(
                SplitPaymentEntry(PaymentMethod.MPESA, 20_000L, "MP-88912"),
                SplitPaymentEntry(PaymentMethod.CASH, 20_000L)
            )
        )
        assertTrue(splitCashChange.isFullyCovered)
        assertFalse(splitCashChange.isOverpaymentBlocked)
        assertEquals(0L, splitCashChange.balanceDueMinor)
        assertEquals(2_250L, splitCashChange.changeDueMinor)

        val mpesaOverpay = PosCalculator.calculatePayments(
            totalDueMinor = 15_000L,
            payments = listOf(SplitPaymentEntry(PaymentMethod.MPESA, 16_000L, "MP-99012"))
        )
        assertTrue(mpesaOverpay.isOverpaymentBlocked)
        assertEquals(1_000L, mpesaOverpay.nonCashOverpaymentMinor)
        assertFalse(mpesaOverpay.isFullyCovered)
    }

    @Test
    fun rbacDiscountCapsAndSensitivePermissions_matchApprovedPolicy() {
        val biz = Business(
            id = "b1",
            ownerId = "owner_1",
            cashierMaxDiscountPct = 5,
            managerMaxDiscountPct = 20
        )
        val defaultCashier = BusinessMember(
            userId = "u_cashier",
            role = PosRole.CASHIER.name,
            permissions = RolePermissionMatrix.defaultPermissionsFor(PosRole.CASHIER).map { it.name },
            isActive = true
        )
        val discountCashier = BusinessMember(
            userId = "u_cashier_disc",
            role = PosRole.CASHIER.name,
            permissions = listOf(
                PosPermission.VIEW_SALES.name,
                PosPermission.CREATE_SALES.name,
                PosPermission.APPLY_DISCOUNTS.name,
                PosPermission.REOPEN_HELD_BILL.name
            ),
            isActive = true
        )
        val manager = BusinessMember(
            userId = "u_mgr",
            role = PosRole.MANAGER.name,
            permissions = RolePermissionMatrix.defaultPermissionsFor(PosRole.MANAGER).map { it.name },
            isActive = true
        )
        assertEquals(0, RolePermissionMatrix.maxDiscountPctFor(defaultCashier, biz, "u_cashier"))
        assertEquals(5, RolePermissionMatrix.maxDiscountPctFor(discountCashier, biz, "u_cashier_disc"))
        assertEquals(20, RolePermissionMatrix.maxDiscountPctFor(manager, biz, "u_mgr"))
        assertEquals(100, RolePermissionMatrix.maxDiscountPctFor(null, biz, "owner_1"))

        assertFalse(RolePermissionMatrix.hasPermission(defaultCashier, PosPermission.VOID_SALE))
        assertFalse(RolePermissionMatrix.hasPermission(defaultCashier, PosPermission.EDIT_POS_PRICE))
        assertFalse(RolePermissionMatrix.hasPermission(discountCashier, PosPermission.APPLY_CREDIT))
        assertTrue(RolePermissionMatrix.hasPermission(defaultCashier, PosPermission.REOPEN_HELD_BILL))
        assertTrue(RolePermissionMatrix.hasPermission(manager, PosPermission.VOID_SALE))
        assertTrue(RolePermissionMatrix.hasPermission(manager, PosPermission.EDIT_POS_PRICE))
        assertTrue(RolePermissionMatrix.hasPermission(manager, PosPermission.APPLY_CREDIT))
        assertTrue(RolePermissionMatrix.hasPermission(manager, PosPermission.REOPEN_HELD_BILL))
    }

    @Test
    fun offlineQueueThreeSales_assignsLocalIds_deduplicatesByIdempotencyKey_andMapsServerInvoiceNumbers() = runBlocking {
        val dao = db.offlineSaleQueueDao()
        val entries = (1..3).map { i ->
            OfflineSaleQueueEntity(
                localId = "loc_off_$i",
                businessId = "biz_1",
                branchId = "br_1",
                receiptNumber = "OFF-00000$i",
                idempotencyKey = "idem_key_$i",
                cashierUid = "cashier_1",
                cashierName = "Carol",
                customerId = "",
                customerName = "Walk-in Customer",
                subtotalMinor = 10_000L * i,
                discountMinor = 0L,
                taxMinor = 1_800L * i,
                totalMinor = 11_800L * i,
                paidMinor = 11_800L * i,
                balanceMinor = 0L,
                costOfGoodsMinor = 6_000L * i,
                paymentSummary = "Cash",
                itemsJson = "[]",
                paymentsJson = "[]",
                syncStatus = OfflineSyncStates.QUEUED,
                requestFingerprint = "fp_$i"
            )
        }
        entries.forEach { dao.upsert(it) }

        val pending = dao.getPendingItems("biz_1")
        assertEquals(3, pending.size)
        assertNotNull(dao.findByIdempotencyKey("biz_1", "idem_key_2"))

        // Simulate reconnect sync replacing local OFF- IDs with sequential INV- numbers once
        pending.forEachIndexed { idx, entry ->
            val serverNo = "INV-${(idx + 1).toString().padStart(6, '0')}"
            dao.markSynchronized(entry.localId, "biz_1", serverNo, entry.retryCount + 1)
        }

        assertTrue(dao.getPendingItems("biz_1").isEmpty())
        val finalNo2 = dao.findByIdempotencyKey("biz_1", "idem_key_2")
        assertEquals(OfflineSyncStates.SYNCHRONIZED, finalNo2?.syncStatus)
        assertEquals("INV-000002", finalNo2?.receiptNumber)
    }

    @Test
    fun offlineStockConflictPolicy_reconcileBlocksNegative_acceptNegativePermits() = runBlocking {
        val productDao = db.productCacheDao()
        productDao.upsertAll(
            listOf(
                CachedProductEntity(
                    id = "p_last",
                    businessId = "biz_1",
                    branchId = "br_1",
                    name = "Thermal Paper",
                    sku = "TPR-1",
                    barcode = "620001",
                    category = "Stationery",
                    brand = "",
                    variantName = "",
                    unit = "Roll",
                    purchasePriceMinor = 1_500L,
                    sellingPriceMinor = 3_000L,
                    wholesalePriceMinor = 2_500L,
                    taxRateBps = 1800L,
                    stockQty = 1L,
                    minStockLevel = 2L,
                    batchNumber = "",
                    expiryDateIso = "",
                    isActive = true
                )
            )
        )

        // RECONCILE mode: first sale of 1 unit succeeds, second sale of 1 unit is blocked (0 rows updated)
        val firstRows = productDao.decrementLocalStock("biz_1", "br_1", "p_last", 1L)
        val conflictRows = productDao.decrementLocalStock("biz_1", "br_1", "p_last", 1L)
        assertEquals(1, firstRows)
        assertEquals(0, conflictRows)

        // ACCEPT_NEGATIVE mode: second device sale succeeds and flags negative stock (-1)
        val acceptedRows = productDao.decrementLocalStockAllowNegative("biz_1", "br_1", "p_last", 1L)
        assertEquals(1, acceptedRows)
    }

    @Test
    fun parkedCart_preservesMetadataAndRecalculatesCatalogPricesOnResume() = runBlocking {
        val parkedDao = db.parkedCartDao()
        val parked = ParkedCartEntity(
            localId = "park_1",
            businessId = "biz_1",
            branchId = "br_1",
            customerId = "cust_1",
            customerName = "Juma Stationery",
            discountMinor = 500L,
            discountPercent = 0,
            itemsJson = """[{"productId":"p1","name":"A4 Ream","sku":"A4-1","unit":"Box","qty":2,"unitPriceMinor":10000,"originalUnitPriceMinor":10000,"isPriceOverridden":false}]""",
            note = "Juma Hold",
            cashierUid = "cash_1",
            cashierName = "Carol Cashier",
            taxEnabled = true,
            additionalChargeLabel = "Delivery",
            additionalChargeMinor = 1_000L,
            roundOffStepMinor = 50L,
            totalMinor = 24_000L,
            itemCount = 1,
            stockReserved = false
        )
        parkedDao.upsert(parked)

        val arr = org.json.JSONArray(parked.itemsJson)
        val obj = arr.getJSONObject(0)
        val item = CartItem(
            productId = obj.getString("productId"),
            name = obj.getString("name"),
            sku = obj.getString("sku"),
            unit = obj.getString("unit"),
            qty = obj.getLong("qty"),
            availableStock = 10L,
            unitCostMinor = 7_000L,
            unitPriceMinor = obj.getLong("unitPriceMinor"),
            originalUnitPriceMinor = obj.getLong("originalUnitPriceMinor"),
            isPriceOverridden = obj.optBoolean("isPriceOverridden", false),
            taxEnabled = parked.taxEnabled
        )
        // Simulate catalog price increase from 10,000 to 12,000 before resume
        val updatedCatalogPrice = 12_000L
        val repricedItem = if (!item.isPriceOverridden) {
            item.copy(unitPriceMinor = updatedCatalogPrice, originalUnitPriceMinor = updatedCatalogPrice)
        } else item

        val resumedTotals = PosCalculator.calculateSaleTotals(
            items = listOf(repricedItem),
            cartDiscountMinor = parked.discountMinor,
            cartDiscountPercent = parked.discountPercent,
            additionalChargeMinor = parked.additionalChargeMinor,
            roundOffStep = parked.roundOffStepMinor
        )
        // 2 * 12,000 = 24,000 - 500 bill discount = 23,500; 18% VAT = 4,230 -> 27,730 + 1,000 delivery = 28,730
        // Round off to nearest 50 = +20 -> 28,750
        assertEquals(28_750L, resumedTotals.totalMinor)
        assertEquals(20L, resumedTotals.roundOffMinor)
        assertFalse(parked.stockReserved)
        assertEquals("Carol Cashier", parked.cashierName)
    }

    @Test
    fun businessLogoUtils_processPickedLogoBase64_readsAndEncodesImageWithin1MbLimit() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tmpFile = File(context.cacheDir, "test_logo.png")
        val bmp = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(android.graphics.Color.BLUE)
        FileOutputStream(tmpFile).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bmp.recycle()

        val result = BusinessLogoUtils.processPickedLogoBase64(context, Uri.fromFile(tmpFile))
        tmpFile.delete()

        assertTrue("Expected image read success but got: ${result.exceptionOrNull()?.message}", result.isSuccess)
        val encoded = result.getOrThrow()
        assertTrue(encoded.isNotBlank())
        assertTrue(encoded.length <= BusinessLogoUtils.MAX_LOGO_BASE64_LENGTH)
        assertNotNull(BusinessLogoUtils.decodeImageBitmap(encoded))
    }
}

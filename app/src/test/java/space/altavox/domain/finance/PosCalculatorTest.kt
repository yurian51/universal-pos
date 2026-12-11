package space.altavox.domain.finance

import space.altavox.domain.model.BusinessMember
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.PosRole
import space.altavox.domain.model.RolePermissionMatrix
import java.math.BigDecimal
import java.math.RoundingMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class PosCalculatorTest {

    @Test
    fun discountBreakdownApplyingSamePromoTwiceDoesNotStack() {
        val once = DiscountEngine.totalMinor(20_000L, DiscountBreakdown(promoCode = "SAVE5", promoPercent = 5))
        val repeated = DiscountEngine.totalMinor(20_000L, DiscountBreakdown(promoCode = "SAVE5", promoPercent = 5))
        assertEquals(once, repeated)
        assertEquals(1_000L, once)
    }

    @Test
    fun discountBreakdownPromoOrderIsIndependent() {
        val flatThenPercent = DiscountEngine.totalMinor(
            20_000L,
            DiscountBreakdown(promoCode = "SAVE5", promoPercent = 5, promoMinor = 1_000L)
        )
        val percentThenFlat = DiscountEngine.totalMinor(
            20_000L,
            DiscountBreakdown(promoCode = "FLAT1000+SAVE5", promoMinor = 1_000L, promoPercent = 5)
        )
        assertEquals(2_000L, flatThenPercent)
        assertEquals(flatThenPercent, percentThenFlat)
    }

    @Test
    fun clearingLoyaltyRetainsManualDiscountAndCapsAtSubtotal() {
        val manualAndLoyalty = DiscountBreakdown(manualMinor = 500L, loyaltyPointsUsed = 3L, loyaltyMinor = 300L)
        val withoutLoyalty = manualAndLoyalty.copy(loyaltyPointsUsed = 0L, loyaltyMinor = 0L)
        assertEquals(800L, DiscountEngine.totalMinor(10_000L, manualAndLoyalty))
        assertEquals(500L, DiscountEngine.totalMinor(10_000L, withoutLoyalty))
        assertEquals(10_000L, DiscountEngine.totalMinor(10_000L, DiscountBreakdown(manualMinor = 20_000L)))
    }

    @Test
    fun calculateSaleTotals_exclusiveTaxMatchesRoundedLineTaxesWithoutCartDiscount() {
        val items = (1L..80L).map { index ->
            CartItem(
                productId = "tax-$index",
                name = "Tax rounding item",
                sku = "TAX-$index",
                unit = "Each",
                qty = 1L,
                availableStock = 100L,
                unitCostMinor = 0L,
                unitPriceMinor = 17L * index + 3L,
                taxRateBps = listOf(750L, 1_800L, 2_500L)[(index % 3L).toInt()]
            )
        }

        val totals = PosCalculator.calculateSaleTotals(items = items)

        assertEquals(items.sumOf { it.lineTaxMinor }, totals.taxMinor)
    }

    @Test
    fun calculateSaleTotals_exclusiveTaxUsesPerLineHalfUpRoundingWithCartDiscount() {
        val items = (1L..80L).map { index ->
            CartItem(
                productId = "discount-tax-$index",
                name = "Discounted tax rounding item",
                sku = "DISC-TAX-$index",
                unit = "Each",
                qty = 1L,
                availableStock = 100L,
                unitCostMinor = 0L,
                unitPriceMinor = 23L * index + 7L,
                lineDiscountMinor = index % 5L,
                taxRateBps = listOf(750L, 1_800L, 2_500L)[(index % 3L).toInt()]
            )
        }
        val totals = PosCalculator.calculateSaleTotals(items = items, cartDiscountPercent = 13)
        val netBeforeCartDiscount = items.sumOf { it.netLineMinor }
        val expectedTax = items.sumOf { item ->
            if (netBeforeCartDiscount == 0L) return@sumOf 0L
            BigDecimal.valueOf(item.netLineMinor)
                .multiply(BigDecimal.valueOf(item.taxRateBps))
                .divide(BigDecimal.valueOf(10_000L), 12, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(totals.taxableAmountMinor))
                .divide(BigDecimal.valueOf(netBeforeCartDiscount), 0, RoundingMode.HALF_UP)
                .toLong()
        }

        assertEquals(expectedTax, totals.taxMinor)
    }

    @Test
    fun calculateSaleTotals_withLineAndCartDiscounts_andVat() {
        val items = listOf(
            CartItem(
                productId = "p1",
                name = "Coffee Beans 500g",
                sku = "COF-500",
                unit = "Bag",
                qty = 2L,
                availableStock = 10L,
                unitCostMinor = 8000L,
                unitPriceMinor = 12000L,
                lineDiscountMinor = 2000L,
                taxRateBps = 1800L
            )
        )
        // Gross = 24000, line discount = 2000 -> after line = 22000
        // Cart discount 10% = 2200 -> taxable = 19800
        // Tax 18% of 19800 = 3564 -> total = 23364
        val totals = PosCalculator.calculateSaleTotals(
            items = items,
            cartDiscountMinor = 0L,
            cartDiscountPercent = 10
        )
        assertEquals(24000L, totals.subtotalMinor)
        assertEquals(4200L, totals.totalDiscountMinor)
        assertEquals(19800L, totals.taxableAmountMinor)
        assertEquals(3564L, totals.taxMinor)
        assertEquals(23364L, totals.totalMinor)
        assertEquals(16000L, totals.costOfGoodsMinor)
    }

    @Test
    fun servicePricePerPage_multipliesByQuantityAndAcceptsExactPayment() {
        val service = CartItem(
            productId = "service_typing",
            name = "Typing",
            sku = "SRV-TYPING",
            unit = "Page",
            qty = 4L,
            availableStock = 0L,
            unitCostMinor = 0L,
            unitPriceMinor = 500L,
            taxRateBps = 1800L,
            taxEnabled = true,
            isService = true
        )

        val totals = PosCalculator.calculateSaleTotals(
            items = listOf(service),
            taxInclusivePricing = true
        )
        val payment = PosCalculator.calculatePayments(
            totalDueMinor = totals.totalMinor,
            payments = listOf(SplitPaymentEntry(PaymentMethod.CASH, 2000L))
        )

        assertEquals(2000L, totals.subtotalMinor)
        assertEquals(1695L, totals.taxableAmountMinor)
        assertEquals(305L, totals.taxMinor)
        assertEquals(2000L, totals.totalMinor)
        assertTrue(payment.isFullyCovered)
        assertEquals(0L, payment.balanceDueMinor)
    }

    @Test
    fun calculateSaleTotals_taxInclusivePricing_extractsTaxAndBalancesJournal() {
        val items = listOf(
            CartItem(
                productId = "p1",
                name = "Inclusive Item",
                sku = "INC-1",
                unit = "Pcs",
                qty = 1L,
                availableStock = 5L,
                unitCostMinor = 7000L,
                unitPriceMinor = 11800L,
                lineDiscountMinor = 0L,
                taxRateBps = 1800L
            )
        )
        val totals = PosCalculator.calculateSaleTotals(
            items = items,
            taxInclusivePricing = true
        )
        assertEquals(11800L, totals.totalMinor)
        assertEquals(1800L, totals.taxMinor)
        assertEquals(10000L, totals.taxableAmountMinor)

        val saleJournal = AccountingEngine.buildSaleJournal(
            saleId = "sale_inc",
            receiptNumber = "RCP-INC",
            totals = totals,
            payments = listOf(SplitPaymentEntry(PaymentMethod.CASH, 11800L))
        )
        assertEquals(saleJournal.totalDebitMinor, saleJournal.totalCreditMinor)

        val creditPayJournal = AccountingEngine.buildCustomerCreditPaymentJournal(
            paymentRefId = "crp_1",
            customerName = "Asha Traders",
            amountMinor = 5000L
        )
        assertEquals(5000L, creditPayJournal.totalDebitMinor)
        assertEquals(5000L, creditPayJournal.totalCreditMinor)
    }

    @Test
    fun calculateSaleTotals_fixedPerUnitTax_supportsInclusiveAndExclusivePricing() {
        val item = CartItem(
            productId = "p-fixed",
            name = "Fixed levy item",
            sku = "FIX-1",
            unit = "Bottle",
            qty = 2L,
            availableStock = 10L,
            unitCostMinor = 4000L,
            unitPriceMinor = 10000L,
            taxCalculationType = TaxCalculationType.FIXED_AMOUNT,
            fixedTaxMinorPerUnit = 500L
        )

        val exclusive = PosCalculator.calculateSaleTotals(
            items = listOf(item),
            taxInclusivePricing = false
        )
        assertEquals(20000L, exclusive.subtotalMinor)
        assertEquals(20000L, exclusive.taxableAmountMinor)
        assertEquals(1000L, exclusive.taxMinor)
        assertEquals(21000L, exclusive.totalMinor)

        val inclusive = PosCalculator.calculateSaleTotals(
            items = listOf(item),
            taxInclusivePricing = true
        )
        assertEquals(20000L, inclusive.totalMinor)
        assertEquals(1000L, inclusive.taxMinor)
        assertEquals(19000L, inclusive.taxableAmountMinor)
    }

    @Test
    fun calculateSaleTotals_fixedTax_scalesWithCartDiscountForBothPricingModes() {
        val item = CartItem(
            productId = "p-fixed-discount",
            name = "Fixed levy item",
            sku = "FIX-DISC",
            unit = "Piece",
            qty = 2L,
            availableStock = 10L,
            unitCostMinor = 4000L,
            unitPriceMinor = 10000L,
            taxCalculationType = TaxCalculationType.FIXED_AMOUNT,
            fixedTaxMinorPerUnit = 500L
        )

        val exclusive = PosCalculator.calculateSaleTotals(
            items = listOf(item),
            cartDiscountMinor = 2000L,
            taxInclusivePricing = false
        )
        assertEquals(900L, exclusive.taxMinor)
        assertEquals(18900L, exclusive.totalMinor)

        val inclusive = PosCalculator.calculateSaleTotals(
            items = listOf(item),
            cartDiscountMinor = 2000L,
            taxInclusivePricing = true
        )
        assertEquals(900L, inclusive.taxMinor)
        assertEquals(18000L, inclusive.totalMinor)
        assertEquals(17100L, inclusive.taxableAmountMinor)
    }

    @Test
    fun calculateSaleTotals_largeQuantities_saturateInsteadOfWrappingNegative() {
        val item = CartItem(
            productId = "p-overflow",
            name = "Large quantity",
            sku = "BIG-1",
            unit = "Unit",
            qty = Long.MAX_VALUE,
            availableStock = Long.MAX_VALUE,
            unitCostMinor = Long.MAX_VALUE,
            unitPriceMinor = Long.MAX_VALUE,
            taxRateBps = 0L
        )
        assertEquals(Long.MAX_VALUE, item.grossLineMinor)
        assertEquals(Long.MAX_VALUE, item.lineCostMinor)
        val totals = PosCalculator.calculateSaleTotals(items = listOf(item))
        assertEquals(Long.MAX_VALUE, totals.subtotalMinor)
        assertEquals(Long.MAX_VALUE, totals.totalMinor)
        assertEquals(Long.MAX_VALUE, totals.costOfGoodsMinor)
    }

    @Test
    fun splitPayments_calculatesChangeAndBalanceProperly() {
        val partial = PosCalculator.calculatePayments(
            totalDueMinor = 50000L,
            payments = listOf(SplitPaymentEntry(PaymentMethod.MPESA, 30000L, "MP-123"))
        )
        assertFalse(partial.isFullyCovered)
        assertEquals(20000L, partial.balanceDueMinor)
        assertEquals(0L, partial.changeDueMinor)

        val splitFull = PosCalculator.calculatePayments(
            totalDueMinor = 50000L,
            payments = listOf(
                SplitPaymentEntry(PaymentMethod.MPESA, 30000L, "MP-123"),
                SplitPaymentEntry(PaymentMethod.CASH, 25000L)
            )
        )
        assertTrue(splitFull.isFullyCovered)
        assertEquals(0L, splitFull.balanceDueMinor)
        assertEquals(5000L, splitFull.changeDueMinor)
    }

    @Test
    fun refundValidation_neverExceedsRefundableAmount() {
        assertTrue(PosCalculator.isRefundValid(5000L, 10000L, 4000L))
        assertTrue(PosCalculator.isRefundValid(6000L, 10000L, 4000L))
        assertFalse(PosCalculator.isRefundValid(6001L, 10000L, 4000L))
        assertFalse(PosCalculator.isRefundValid(0L, 10000L, 0L))
    }

    @Test
    fun cashVariance_andProfitCalculations_areExact() {
        val (expected, variance) = PosCalculator.calculateCashVariance(
            openingMinor = 50000L,
            cashSalesMinor = 120000L,
            cashInMinor = 10000L,
            cashOutMinor = 25000L,
            actualClosingMinor = 154000L
        )
        assertEquals(155000L, expected)
        assertEquals(-1000L, variance)

        val gross = PosCalculator.grossProfit(
            revenueMinor = 200000L,
            cogsMinor = 130000L,
            refundedMinor = 10000L,
            cogsReturnedMinor = 5000L
        )
        assertEquals(65000L, gross)
        assertEquals(100L, PosCalculator.grossProfit(100L, 20L, 0L, cogsReturnedMinor = 50L))
        assertEquals(0L, PosCalculator.grossProfit(0L, 20L, 0L, cogsReturnedMinor = 50L))
        val net = PosCalculator.netProfit(gross, expensesMinor = 22000L)
        assertEquals(43000L, net)
    }

    @Test
    fun mobileMoneyAdapter_neverClaimsConfirmedWithoutGateway_andPreventsDuplicateCallback() {
        PaymentGatewayRegistry.resetCallbacksForTest()
        val mpesa = PaymentGatewayRegistry.adapterFor(PaymentMethod.MPESA)
        val onlineRes = mpesa.initiatePayment("sale_1", 10000L, "REF1", isOffline = false)
        assertEquals("PENDING_VERIFICATION", onlineRes.status)
        assertFalse(onlineRes.gatewayConfigured)

        val offlineRes = mpesa.initiatePayment("sale_2", 10000L, "REF2", isOffline = true)
        assertEquals("RECONCILIATION_REQUIRED", offlineRes.status)

        assertTrue(PaymentGatewayRegistry.acceptCallbackOnce("TX-998877"))
        assertFalse(PaymentGatewayRegistry.acceptCallbackOnce("TX-998877"))
    }

    @Test
    fun rbacPermissions_enforcesGranularCashierVsOwnerBoundaries() {
        val cashier = BusinessMember(
            userId = "u_cashier",
            role = PosRole.CASHIER.name,
            permissions = RolePermissionMatrix.defaultPermissionsFor(PosRole.CASHIER).map { it.name },
            isActive = true
        )
        assertTrue(RolePermissionMatrix.hasPermission(cashier, PosPermission.CREATE_SALES))
        assertFalse(RolePermissionMatrix.hasPermission(cashier, PosPermission.PROCESS_REFUNDS))
        assertFalse(RolePermissionMatrix.hasPermission(cashier, PosPermission.MANAGE_EMPLOYEES))
        assertFalse(RolePermissionMatrix.hasPermission(cashier, PosPermission.APPLY_DISCOUNTS))

        val owner = BusinessMember(
            userId = "u_owner",
            role = PosRole.BUSINESS_OWNER.name,
            permissions = emptyList(),
            isActive = true
        )
        assertTrue(RolePermissionMatrix.hasPermission(owner, PosPermission.MANAGE_EMPLOYEES))
        assertTrue(RolePermissionMatrix.hasPermission(owner, PosPermission.PROCESS_REFUNDS))
        assertTrue(RolePermissionMatrix.hasPermission(owner, PosPermission.MANAGE_ACCOUNTING))
        assertTrue(RolePermissionMatrix.hasPermission(owner, PosPermission.DISPENSE_PRESCRIPTION))

        assertEquals(16, PosRole.entries.size)
        val manager = BusinessMember(
            userId = "u_mgr",
            role = PosRole.MANAGER.name,
            permissions = emptyList(),
            isActive = true
        )
        assertTrue(RolePermissionMatrix.hasPermission(manager, PosPermission.MANAGE_INVENTORY))
        assertFalse(RolePermissionMatrix.hasPermission(manager, PosPermission.MANAGE_EMPLOYEES))

        val admin = BusinessMember(
            userId = "u_admin",
            role = PosRole.ADMIN.name,
            permissions = emptyList(),
            isActive = true
        )
        assertTrue(RolePermissionMatrix.hasPermission(admin, PosPermission.MANAGE_EMPLOYEES))

        val financeMgr = BusinessMember(
            userId = "u_fin",
            role = PosRole.FINANCE_MANAGER.name,
            permissions = RolePermissionMatrix.defaultPermissionsFor(PosRole.FINANCE_MANAGER).map { it.name },
            isActive = true
        )
        assertTrue(RolePermissionMatrix.hasPermission(financeMgr, PosPermission.MANAGE_ACCOUNTING))
        assertFalse(RolePermissionMatrix.hasPermission(financeMgr, PosPermission.MANAGE_EMPLOYEES))
    }

    @Test
    fun accountingEngine_enforcesDoubleEntryBalance_andComputesBalancedTrialBalanceAndSheet() {
        val saleTotals = SaleTotals(
            subtotalMinor = 10000L,
            lineDiscountsMinor = 0L,
            cartDiscountMinor = 0L,
            totalDiscountMinor = 0L,
            taxableAmountMinor = 10000L,
            taxMinor = 1800L,
            totalMinor = 11800L,
            costOfGoodsMinor = 7000L
        )
        val saleJournal = AccountingEngine.buildSaleJournal(
            saleId = "sale_1",
            receiptNumber = "RCP-0001",
            totals = saleTotals,
            payments = listOf(
                SplitPaymentEntry(PaymentMethod.CASH, 10000L),
                SplitPaymentEntry(PaymentMethod.MPESA, 5000L, "MP-1")
            )
        )
        assertEquals(saleJournal.totalDebitMinor, saleJournal.totalCreditMinor)
        assertTrue(saleJournal.totalDebitMinor > 0L)

        val poJournal = AccountingEngine.buildPurchaseReceiveJournal(
            purchaseId = "po_1",
            poNumber = "PO-001",
            totalCostMinor = 50000L,
            paidMinor = 20000L
        )
        assertEquals(50000L, poJournal.totalDebitMinor)
        assertEquals(50000L, poJournal.totalCreditMinor)

        val expJournal = AccountingEngine.buildExpenseJournal(
            expenseId = "exp_1",
            title = "Electricity",
            amountMinor = 5000L,
            paymentMethod = "CASH"
        )
        assertEquals(5000L, expJournal.totalDebitMinor)
        assertEquals(5000L, expJournal.totalCreditMinor)

        val refundJournal = AccountingEngine.buildRefundJournal(
            refundId = "ref_1",
            receiptNumber = "RCP-0001",
            refundAmountMinor = 5900L,
            saleTotalMinor = 11800L,
            saleTaxMinor = 1800L,
            cogsRestoreMinor = 3500L
        )
        assertEquals(refundJournal.totalDebitMinor, refundJournal.totalCreditMinor)

        val entries = listOf(saleJournal, poJournal, expJournal, refundJournal).mapIndexed { idx, p ->
            space.altavox.domain.model.JournalEntry(
                id = "j_$idx",
                entryNumber = p.entryNumber,
                sourceType = p.sourceType,
                sourceId = p.sourceId,
                description = p.description,
                totalDebitMinor = p.totalDebitMinor,
                totalCreditMinor = p.totalCreditMinor,
                lines = p.lines
            )
        }
        val tb = AccountingEngine.computeTrialBalance(emptyList(), entries)
        assertEquals(tb.sumOf { it.debitTotalMinor }, tb.sumOf { it.creditTotalMinor })
        val bs = AccountingEngine.computeBalanceSheet(tb)
        assertTrue(bs.isBalanced)
        assertEquals(bs.totalAssetsMinor, bs.totalLiabilitiesAndEquityMinor)
    }

    @Test
    fun accountingEngine_rejectsJournalTotalsThatOverflow() {
        assertThrows(IllegalArgumentException::class.java) {
            AccountingEngine.buildValidatedJournal(
                entryNumber = "JRN-OVERFLOW",
                sourceType = "ADJUSTMENT",
                sourceId = "overflow_1",
                description = "Overflow test",
                rawLines = listOf(
                    JournalLineInput("1010", "Cash", debitMinor = Long.MAX_VALUE),
                    JournalLineInput("1010", "Cash", debitMinor = 1L),
                    JournalLineInput("4000", "Sales Revenue", creditMinor = Long.MAX_VALUE)
                )
            )
        }
    }

    @Test
    fun accountingEngine_rejectsUnderpaidSaleInsteadOfPostingUnreceivedClearingFunds() {
        val totals = SaleTotals(
            subtotalMinor = 10_000L,
            lineDiscountsMinor = 0L,
            cartDiscountMinor = 0L,
            totalDiscountMinor = 0L,
            taxableAmountMinor = 10_000L,
            taxMinor = 1_800L,
            totalMinor = 11_800L,
            costOfGoodsMinor = 7_000L
        )

        assertThrows(IllegalArgumentException::class.java) {
            AccountingEngine.buildSaleJournal(
                saleId = "sale-underpaid",
                receiptNumber = "RCP-UNDERPAID",
                totals = totals,
                payments = listOf(SplitPaymentEntry(PaymentMethod.CASH, 10_000L))
            )
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun accountingEngine_rejectsUnbalancedJournal() {
        AccountingEngine.buildValidatedJournal(
            entryNumber = "JRN-BAD",
            sourceType = "ADJUSTMENT",
            sourceId = "bad_1",
            description = "Unbalanced test",
            rawLines = listOf(
                JournalLineInput("1010", "Cash", debitMinor = 1000L),
                JournalLineInput("4000", "Sales Revenue", creditMinor = 900L)
            )
        )
    }
}

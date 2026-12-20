package space.altavox.ui.screens

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import space.altavox.domain.finance.CartItem
import space.altavox.domain.finance.PaymentMethod
import space.altavox.domain.finance.SplitPaymentEntry
import space.altavox.domain.model.Business
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Product
import space.altavox.domain.model.Sale
import space.altavox.ui.components.PosQuantityKeypadDialog
import space.altavox.ui.components.ZeroPriceQuickSetDialog
import space.altavox.ui.theme.UniversalPosTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.math.BigDecimal

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class PosTerminalScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun zeroPriceQuickSetDialog_showsSetPriceFirstAndInventoryLink() {
        val zeroProd = Product(
            id = "p0",
            name = "Custom Binding Service",
            sku = "SRV-001",
            sellingPriceMinor = 0L
        )
        var inventoryOpened = false
        composeRule.setContent {
            UniversalPosTheme {
                ZeroPriceQuickSetDialog(
                    product = zeroProd,
                    currency = "TZS",
                    canEditPriceDirectly = true,
                    onOpenInventory = { inventoryOpened = true },
                    onRequestManagerPin = {},
                    onSaveAndAdd = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Set selling price first").assertIsDisplayed()
        composeRule.onNodeWithTag("zero_price_save_and_add_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("zero_price_open_inventory_button").performScrollTo().performClick()
        assertTrue(inventoryOpened)
    }

    @Test
    fun quantityKeypadDialog_allowsDecimalInput_andBlocksAboveAvailableStock() {
        var appliedQty: BigDecimal? = null
        composeRule.setContent {
            UniversalPosTheme {
                PosQuantityKeypadDialog(
                    itemName = "Mineral Water 1.5L",
                    unitLabel = "bottle",
                    initialQty = BigDecimal.ONE,
                    decimalPlaces = 2,
                    availableStock = 5L,
                    isService = false,
                    allowNegativeStock = false,
                    onDismiss = {},
                    onConfirm = { appliedQty = it }
                )
            }
        }
        composeRule.waitForIdle()

        // Replace with 1.50 via keypad: clear -> 1 -> . -> 5 -> 0
        composeRule.onNodeWithTag("keypad_btn_clear").performScrollTo().performClick()
        composeRule.onNodeWithTag("keypad_btn_1").performScrollTo().performClick()
        composeRule.onNodeWithTag("keypad_btn_dot").performScrollTo().performClick()
        composeRule.onNodeWithTag("keypad_btn_5").performScrollTo().performClick()
        composeRule.onNodeWithTag("keypad_btn_0").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("qty_keypad_confirm_button").assertIsEnabled()

        // Enter 9 -> 150 -> exceeds stock of 5 -> blocked with clear reason & button disabled
        composeRule.onNodeWithTag("keypad_btn_clear").performScrollTo().performClick()
        composeRule.onNodeWithTag("keypad_btn_9").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("qty_keypad_stock_blocked_reason").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("qty_keypad_confirm_button").assertIsNotEnabled()

        // Back to valid 1.50 and confirm
        composeRule.onNodeWithTag("keypad_btn_clear").performScrollTo().performClick()
        composeRule.onNodeWithTag("keypad_btn_1").performScrollTo().performClick()
        composeRule.onNodeWithTag("keypad_btn_dot").performScrollTo().performClick()
        composeRule.onNodeWithTag("keypad_btn_5").performScrollTo().performClick()
        composeRule.onNodeWithTag("keypad_btn_0").performScrollTo().performClick()
        composeRule.onNodeWithTag("qty_keypad_confirm_button").performClick()
        assertEquals(BigDecimal("1.50"), appliedQty)
    }

    @Test
    fun checkoutDialog_showsAmountDuePaidBalance_quickCashChange_andBlocksNonCashOverpayment() {
        var submittedPayments: List<SplitPaymentEntry> = emptyList()
        composeRule.setContent {
            UniversalPosTheme {
                CheckoutDialog(
                    currency = "TZS",
                    totalMinor = 15_000L,
                    isOfflineMode = false,
                    hasCustomer = true,
                    selectedCustomer = Customer(
                        id = "c1",
                        name = "Juma Traders",
                        creditLimitMinor = 10_000L,
                        outstandingBalanceMinor = 2_000L
                    ),
                    requireMobileMoneyRef = true,
                    hasApplyCreditPermission = true,
                    onDismiss = {},
                    onConfirmSale = { payments, _, _, _ -> submittedPayments = payments }
                )
            }
        }
        composeRule.waitForIdle()

        // KPI bar shows Amount due = TZS 15,000
        composeRule.onNodeWithTag("checkout_kpi_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("checkout_amount_due").assertIsDisplayed()

        // Quick cash 20,000 -> Change Due = TZS 5,000, Pay enabled
        composeRule.onNodeWithTag("quick_cash_20000").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("TZS 5,000").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_complete_sale_button").assertIsEnabled()

        // Switch to M-Pesa (20,000 on 15,000 total) -> non-cash overpayment blocked + ref required
        composeRule.onNodeWithTag("pay_method_mpesa").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("checkout_overpayment_error").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_complete_sale_button").assertIsNotEnabled()

        // Set M-Pesa amount to 10,000 with ref "MP1234", Add Split, then remainder 5,000 Cash -> Pay succeeds
        composeRule.onNodeWithTag("keypad_btn_clear").performScrollTo().performClick()
        composeRule.onNodeWithTag("keypad_btn_1").performScrollTo().performClick()
        composeRule.onNodeWithTag("keypad_btn_0").performScrollTo().performClick()
        composeRule.onNodeWithTag("keypad_btn_0").performScrollTo().performClick()
        composeRule.onNodeWithTag("keypad_btn_00").performScrollTo().performClick()
        composeRule.onNodeWithTag("checkout_ref_input").performScrollTo().performTextReplacement("MP1234")
        composeRule.onNodeWithTag("checkout_add_split_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("pay_method_cash").performScrollTo().performClick()
        composeRule.onNodeWithTag("quick_cash_exact").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_complete_sale_button").assertIsEnabled().performClick()

        assertEquals(2, submittedPayments.size)
        assertEquals(PaymentMethod.MPESA, submittedPayments[0].method)
        assertEquals(PaymentMethod.CASH, submittedPayments[1].method)
    }

    @Test
    fun receiptPreviewDialog_offlineSaleShowsPendingBannerAndConfirmationSummary() {
        var newSaleClicked = false
        val offlineSale = Sale(
            id = "loc_1",
            businessId = "biz_1",
            receiptNumber = "OFF-000001",
            totalMinor = 15_000L,
            paidMinor = 20_000L,
            balanceMinor = 0L,
            syncStatus = "PENDING",
            status = "COMPLETED",
            items = listOf(mapOf("name" to "A4 Ream", "qty" to 1L, "netLineMinor" to 15_000L))
        )
        composeRule.setContent {
            UniversalPosTheme {
                ReceiptPreviewDialog(
                    business = Business(id = "biz_1", name = "Karibu Stationery", currency = "TZS"),
                    branch = null,
                    sale = offlineSale,
                    pendingSyncCount = 3,
                    onNewSale = { newSaleClicked = true },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("receipt_offline_pending_banner").assertIsDisplayed()
        composeRule.onNodeWithText("Saved offline, will sync when online (3 pending)").assertIsDisplayed()
        composeRule.onNodeWithTag("receipt_confirmation_summary").assertIsDisplayed()
        composeRule.onNodeWithTag("receipt_share_button").assertIsDisplayed()
        composeRule.onNodeWithTag("receipt_save_pdf_button").assertIsDisplayed()
        composeRule.onNodeWithTag("receipt_toggle_view_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("receipt_new_sale_button").performClick()
        assertTrue(newSaleClicked)
    }

    @Test
    fun checkoutValidationHelper_blocksRawCardNumbersAndEnforcesMobileMoneyRefAndCreditLimit() {
        assertTrue(CheckoutValidationHelper.containsRawCardNumber("4532 1234 5678 9010"))
        assertFalse(CheckoutValidationHelper.isCardRefSafe(PaymentMethod.CARD, "4532123456789010"))
        assertTrue(CheckoutValidationHelper.isCardRefSafe(PaymentMethod.CARD, "AUTH-88291"))

        assertFalse(CheckoutValidationHelper.isMobileMoneyRefValid(PaymentMethod.MPESA, "", requireRef = true))
        assertTrue(CheckoutValidationHelper.isMobileMoneyRefValid(PaymentMethod.MPESA, "QKJ8129A", requireRef = true))
        assertTrue(CheckoutValidationHelper.isMobileMoneyRefValid(PaymentMethod.MPESA, "", requireRef = false))

        val customer = Customer(id = "c1", name = "Amina", creditLimitMinor = 50_000L, outstandingBalanceMinor = 18_000L)
        assertEquals(32_000L, CheckoutValidationHelper.remainingCreditLimitMinor(customer))
    }

    @Test
    fun cartLineCard_compactSwahili_showsStockWarningUnitToggleCallbacksAndOverflowMenu() {
        var incCount = 0
        var decCount = 0
        var toggleUnitCount = 0
        var discountCount = 0
        var removeCount = 0
        var editQtyCount = 0
        val item = CartItem(
            productId = "p_ream",
            name = "Karatasi A4 Double A",
            sku = "A4-DA",
            unit = "rimu",
            qty = 5L,
            availableStock = 5L,
            unitCostMinor = 11_000L,
            unitPriceMinor = 14_000L,
            secondaryUnitName = "karatasi",
            unitConversionFactor = 500L,
            taxEnabled = false
        )
        composeRule.setContent {
            UniversalPosTheme {
                CartLineCard(
                    item = item,
                    currency = "TZS",
                    qtyDecimalPlaces = 0,
                    allowNegativeStock = false,
                    isSw = true,
                    onInc = { incCount++ },
                    onDec = { decCount++ },
                    onToggleUnit = { toggleUnitCount++ },
                    onEditQty = { editQtyCount++ },
                    onEditPrice = {},
                    onEditDiscount = { discountCount++ },
                    onDuplicate = {},
                    onRemove = { removeCount++ }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Karatasi A4 Double A").assertIsDisplayed()
        composeRule.onNodeWithTag("cart_line_total_p_ream", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Itamaliza stoo yote", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("cart_line_unit_toggle_p_ream").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("cart_qty_inc_p_ream").performClick()
        composeRule.onNodeWithTag("cart_qty_dec_p_ream").performClick()
        composeRule.onNodeWithTag("cart_line_quick_discount_p_ream").performClick()
        composeRule.onNodeWithTag("cart_line_remove_p_ream").performClick()

        assertEquals(1, toggleUnitCount)
        assertEquals(1, incCount)
        assertEquals(1, decCount)
        assertEquals(1, discountCount)
        assertEquals(1, removeCount)

        composeRule.onNodeWithTag("cart_line_menu_p_ream").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Ondoa Bidhaa").assertIsDisplayed()
        composeRule.onNodeWithText("Hariri Idadi").assertIsDisplayed().performClick()
        assertEquals(1, editQtyCount)
    }

    @Test
    fun cartSummaryFooter_compactSwahili_startsCollapsedAndExpandsOnTap() {
        var checkoutClicked = false
        composeRule.setContent {
            UniversalPosTheme {
                CartSummaryFooter(
                    isCompact = true,
                    isSw = true,
                    currency = "TZS",
                    itemCount = 2,
                    totalUnitsFormatted = "3",
                    subtotalLabel = "Jumla Ndogo",
                    totalLabel = "Jumla Kuu",
                    holdLabel = "Shikilia",
                    subtotalMinor = 20_000L,
                    lineDiscountsMinor = 1_000L,
                    cartDiscountMinor = 2_000L,
                    cartDiscountPercent = 10,
                    discountAppliedBy = "",
                    taxEnabled = true,
                    taxInclusivePricing = false,
                    taxMinor = 3_060L,
                    additionalChargeLabel = "",
                    additionalChargeMinor = 0L,
                    roundOffMinor = 0L,
                    activeRoundStep = 1L,
                    totalMinor = 20_060L,
                    showMarginGuard = true,
                    estimatedCostMinor = 12_000L,
                    canCreateSales = true,
                    hasItems = true,
                    onHold = {},
                    onCheckout = { checkoutClicked = true }
                )
            }
        }
        composeRule.waitForIdle()

        // Breakdown is collapsed by default on compact screens
        composeRule.onNodeWithText("Punguzo la Bili", substring = true).assertDoesNotExist()
        composeRule.onNodeWithTag("pos_grand_total").assertIsDisplayed()

        // Tapping subtotal bar expands discount & tax breakdown
        composeRule.onNodeWithTag("pos_sticky_subtotal_bar").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Punguzo la Bili (10%)").assertIsDisplayed()
        composeRule.onNodeWithText("Kodi / VAT").assertIsDisplayed()

        // Pay CTA displays Swahili label and triggers checkout
        composeRule.onNodeWithTag("pos_checkout_button").assertIsEnabled().performClick()
        composeRule.onNodeWithText("Lipa").assertIsDisplayed()
        assertTrue(checkoutClicked)
    }

    @Test
    fun catalogPane_compactSearchSwitchesScanActionAndAvoidsDuplicateStockText() {
        var query by mutableStateOf("")
        var scanSubmitted = 0
        var cameraOpened = 0
        var scanCheckoutOpened = 0
        val sampleProduct = Product(
            id = "p_pen",
            name = "Blue Pen",
            sku = "PEN-01",
            unit = "pcs",
            stockQty = 12L,
            minStockLevel = 3L,
            sellingPriceMinor = 500L
        )
        composeRule.setContent {
            UniversalPosTheme {
                CatalogPane(
                    modifier = Modifier.fillMaxSize(),
                    searchQuery = query,
                    onSearchChange = { query = it },
                    onScanSubmit = { scanSubmitted++ },
                    categories = listOf("All", "Stationery"),
                    selectedCategory = "All",
                    onCategorySelect = {},
                    onClearFilters = { query = "" },
                    products = listOf(sampleProduct),
                    basketSuggestions = emptyList(),
                    isSw = false,
                    warehouseNames = emptyMap(),
                    defaultWarehouseName = null,
                    currency = "TZS",
                    useWholesale = false,
                    pharmacyEnabled = false,
                    searchHint = "Search or scan",
                    searchFocus = FocusRequester(),
                    onOpenCameraScanner = { cameraOpened++ },
                    onOpenScanCheckout = { scanCheckoutOpened++ },
                    onProductTap = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Empty search shows camera scan button and hides redundant submit button; Scan & Sell is labeled "Sell"
        composeRule.onNodeWithTag("pos_camera_scan_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("pos_submit_scan_button").assertDoesNotExist()
        composeRule.onNodeWithTag("pos_open_scan_checkout_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Sell").assertIsDisplayed()
        assertEquals(1, cameraOpened)
        assertEquals(1, scanCheckoutOpened)

        // Grid card keeps single stock pill ("12 pcs") without duplicate "12 pcs available" line
        composeRule.onNodeWithText("12 pcs", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("12 pcs available", useUnmergedTree = true).assertDoesNotExist()

        // Typing switches trailing icon to submit button and shows clear button
        query = "PEN-01"
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pos_search_clear_button").assertIsDisplayed()
        composeRule.onNodeWithTag("pos_submit_scan_button").assertIsDisplayed().performClick()
        assertEquals(1, scanSubmitted)
    }

    @Test
    fun cartLineCard_singleUnit_keepsBothDecAndRemoveActionsResponsive() {
        var decCount = 0
        var removeCount = 0
        val singleItem = CartItem(
            productId = "p_single",
            name = "Notebook A5",
            sku = "NB-A5",
            unit = "pcs",
            qty = 1L,
            availableStock = 10L,
            unitCostMinor = 1_500L,
            unitPriceMinor = 2_500L,
            taxEnabled = false
        )
        composeRule.setContent {
            UniversalPosTheme {
                CartLineCard(
                    item = singleItem,
                    currency = "TZS",
                    qtyDecimalPlaces = 0,
                    allowNegativeStock = false,
                    isSw = false,
                    onInc = {},
                    onDec = { decCount++ },
                    onToggleUnit = {},
                    onEditQty = {},
                    onEditPrice = {},
                    onEditDiscount = {},
                    onDuplicate = {},
                    onRemove = { removeCount++ }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("cart_qty_dec_p_single").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("cart_line_remove_p_single").assertIsDisplayed().performClick()
        assertEquals(1, decCount)
        assertEquals(1, removeCount)
    }
}

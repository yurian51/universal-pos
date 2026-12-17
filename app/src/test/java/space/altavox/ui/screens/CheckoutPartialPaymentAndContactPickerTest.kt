package space.altavox.ui.screens

import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onChild
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import space.altavox.domain.finance.PaymentMethod
import space.altavox.domain.finance.SplitPaymentEntry
import space.altavox.domain.model.Customer
import space.altavox.ui.components.ContactPickerHelper
import space.altavox.ui.components.PickedContactPhone
import space.altavox.ui.theme.UniversalPosTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w412dp-h915dp")
class CheckoutPartialPaymentAndContactPickerTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun checkoutDialog_editAmountPaid2300To1900_shows400DebtAndAddsWalkInCustomer() {
        var confirmedSplits: List<SplitPaymentEntry> = emptyList()
        var confirmedName = ""
        var confirmedPhone = ""

        composeRule.setContent {
            UniversalPosTheme {
                CheckoutDialog(
                    currency = "TZS",
                    totalMinor = 2_300L,
                    isOfflineMode = false,
                    hasCustomer = false,
                    onDismiss = {},
                    onConfirmSale = { _, _, _, _ -> },
                    onConfirmSaleWithCreditMeta = { splits, _, _, _, name, phone, _, _, _, _ ->
                        confirmedSplits = splits
                        confirmedName = name
                        confirmedPhone = phone
                    }
                )
            }
        }
        composeRule.waitForIdle()

        // Directly edit Amount Paid from 2300 to 1900
        composeRule.onNodeWithTag("checkout_amount_paid_input").assertIsDisplayed().performTextReplacement("1900")
        composeRule.waitForIdle()

        // Live KPI bar shows paid 1,900, remaining 400, status PARTIALLY PAID, and Pay disabled until customer added
        composeRule.onNodeWithTag("checkout_paid_so_far").assertTextEquals("TZS 1,900")
        composeRule.onNodeWithTag("checkout_balance_due").assertTextEquals("TZS 400")
        composeRule.onNodeWithTag("checkout_payment_status_badge").assertIsDisplayed().onChild().assertTextEquals("PARTIALLY PAID")
        composeRule.onNodeWithTag("confirm_complete_sale_button").assertIsNotEnabled()

        // Tap Add Customer -> quick customer section opens with phone book button
        composeRule.onNodeWithTag("checkout_kpi_add_customer_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("checkout_quick_phone_book_button").performScrollTo().assertIsDisplayed()

        // Enter customer name & phone normally -> remaining 400 auto-marks as debt and Pay becomes enabled
        composeRule.onNodeWithTag("checkout_quick_customer_name").performScrollTo().performTextInput("Neema Ali")
        composeRule.onNodeWithTag("checkout_quick_customer_phone").performScrollTo().performTextInput("0712345678")
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("confirm_complete_sale_button").assertIsEnabled().performClick()
        composeRule.waitForIdle()

        assertEquals(2, confirmedSplits.size)
        assertEquals(1_900L, confirmedSplits.first { it.method == PaymentMethod.CASH }.amountMinor)
        assertEquals(400L, confirmedSplits.first { it.method == PaymentMethod.CUSTOMER_CREDIT }.amountMinor)
        assertEquals("Neema Ali", confirmedName)
        assertEquals("255712345678", confirmedPhone)
    }

    @Test
    fun checkoutDialog_editAmountPaidWithExistingCustomer_recordsDebtWithOneTap() {
        var confirmedSplits: List<SplitPaymentEntry> = emptyList()
        val customer = Customer(
            id = "c_neema",
            name = "Neema Ali",
            phone = "+255712345678",
            normalizedPhone = "255712345678",
            creditEligible = true,
            creditLimitMinor = 10_000L
        )

        composeRule.setContent {
            UniversalPosTheme {
                CheckoutDialog(
                    currency = "TZS",
                    totalMinor = 2_300L,
                    isOfflineMode = false,
                    hasCustomer = true,
                    selectedCustomer = customer,
                    customers = listOf(customer),
                    onDismiss = {},
                    onConfirmSale = { splits, _, _, _ -> confirmedSplits = splits }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("checkout_amount_paid_input").performTextReplacement("1900")
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("checkout_balance_due").assertTextEquals("TZS 400")
        composeRule.onNodeWithTag("checkout_kpi_record_debt_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("confirm_complete_sale_button").assertIsEnabled().performClick()
        composeRule.waitForIdle()

        assertEquals(1_900L, confirmedSplits.first { it.method == PaymentMethod.CASH }.amountMinor)
        assertEquals(400L, confirmedSplits.first { it.method == PaymentMethod.CUSTOMER_CREDIT }.amountMinor)
    }

    @Test
    fun sanitizePaymentAmountInput_normalizesDecimalsCommasAndLeadingZeros() {
        assertEquals("1900", CheckoutValidationHelper.sanitizePaymentAmountInput("01900", allowDecimal = false))
        assertEquals("1900", CheckoutValidationHelper.sanitizePaymentAmountInput("1,900", allowDecimal = false))
        assertEquals("0", CheckoutValidationHelper.sanitizePaymentAmountInput("0", allowDecimal = false))
        assertEquals("", CheckoutValidationHelper.sanitizePaymentAmountInput("", allowDecimal = false))
        assertEquals("", CheckoutValidationHelper.sanitizePaymentAmountInput("abc", allowDecimal = false))
        assertEquals("195", CheckoutValidationHelper.sanitizePaymentAmountInput("19.5", allowDecimal = false))

        assertEquals("0.5", CheckoutValidationHelper.sanitizePaymentAmountInput(".5", allowDecimal = true))
        assertEquals("12.34", CheckoutValidationHelper.sanitizePaymentAmountInput("12.345", allowDecimal = true))
        assertEquals("1900.50", CheckoutValidationHelper.sanitizePaymentAmountInput("1,900.50", allowDecimal = true))
        assertEquals("1.23", CheckoutValidationHelper.sanitizePaymentAmountInput("1.2.3", allowDecimal = true))
    }

    @Test
    fun contactPickerHelper_validatesAuthoritiesAndSanitizesContact() {
        assertTrue(ContactPickerHelper.isTrustedContactsUri(Uri.parse("content://com.android.contacts/data/42")))
        assertTrue(ContactPickerHelper.isTrustedContactsUri(Uri.parse("content://10@com.android.contacts/data/7")))
        assertFalse(ContactPickerHelper.isTrustedContactsUri(Uri.parse("content://evilcom.android.contacts/data/1")))
        assertFalse(ContactPickerHelper.isTrustedContactsUri(Uri.parse("content://com.example.app/secret")))
        assertFalse(ContactPickerHelper.isTrustedContactsUri(Uri.parse("file:///etc/passwd")))

        assertEquals(
            PickedContactPhone(phone = "+255712345678", displayName = "Amina Juma"),
            ContactPickerHelper.sanitizePickedContact("+255\u00A0712-345 678", "  Amina\u0000\nJuma  ")
        )
        assertNull(ContactPickerHelper.sanitizePickedContact("12", "Too Short"))
        assertNull(ContactPickerHelper.sanitizePickedContact("   ", "Blank"))
    }
}

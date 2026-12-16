package space.altavox.ui.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.google.firebase.Timestamp
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import space.altavox.data.local.OfflineDebtPaymentQueueEntity
import space.altavox.domain.finance.SplitPaymentEntry
import space.altavox.domain.model.Business
import space.altavox.domain.model.Customer
import space.altavox.domain.model.DebtFollowUpAction
import space.altavox.domain.model.DebtReminder
import space.altavox.domain.model.PartyPayment
import space.altavox.domain.model.PromiseToPay
import space.altavox.domain.model.Sale
import space.altavox.ui.theme.UniversalPosTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w412dp-h915dp")
class CustomerDebtWorkflowUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun checkoutDialogSupportsPartialPaymentWithCreditSplitAndDueDate() {
        var confirmedSplits: List<SplitPaymentEntry> = emptyList()
        var confirmedDueDate = ""
        var confirmedReminderAt = 0L
        val customer = Customer(
            id = "c_john",
            name = "John Mwangi",
            phone = "+255712345678",
            normalizedPhone = "255712345678",
            creditEligible = true,
            creditLimitMinor = 50_000L,
            outstandingBalanceMinor = 0L,
            status = "ACTIVE"
        )

        composeRule.setContent {
            UniversalPosTheme {
                CheckoutDialog(
                    currency = "TZS",
                    totalMinor = 2_000L,
                    isOfflineMode = false,
                    hasCustomer = true,
                    selectedCustomer = customer,
                    customers = listOf(customer),
                    onDismiss = {},
                    onConfirmSale = { _, _, _, _ -> },
                    onConfirmSaleWithCreditMeta = { splits, _, _, _, _, _, _, remAt, _, _ ->
                        confirmedSplits = splits
                        confirmedReminderAt = remAt
                    },
                    onDueDateChanged = { confirmedDueDate = it }
                )
            }
        }
        composeRule.waitForIdle()

        // Enter partial payment of 500 via POS keypad buttons ("C", "5", "00")
        composeRule.onNodeWithTag("keypad_btn_clear").performScrollTo().performClick()
        composeRule.onNodeWithTag("keypad_btn_5").performScrollTo().performClick()
        composeRule.onNodeWithTag("keypad_btn_00").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Toggle Balance as Credit so remaining 1,500 becomes CUSTOMER_CREDIT split
        composeRule.onNodeWithTag("checkout_mark_credit_chip").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("checkout_credit_panel").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("checkout_due_preset_7").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("confirm_complete_sale_button").performClick()
        composeRule.waitForIdle()

        assertTrue(confirmedDueDate.isNotBlank())
        assertTrue(confirmedReminderAt > 0L)
        assertEquals(2, confirmedSplits.size)
        assertEquals(500L, confirmedSplits.first { it.method.name == "CASH" }.amountMinor)
        assertEquals(1_500L, confirmedSplits.first { it.method.name == "CUSTOMER_CREDIT" }.amountMinor)
    }

    @Test
    fun checkoutDialogWarnsNonBlockinglyOnDuplicatePhoneAndAllowsSeparateProfile() {
        val existing = Customer(
            id = "c_exist",
            name = "Amina Juma",
            phone = "+255755112233",
            normalizedPhone = "255755112233"
        )
        var pickedCustomer: Customer? = null

        composeRule.setContent {
            UniversalPosTheme {
                CheckoutDialog(
                    currency = "TZS",
                    totalMinor = 5_000L,
                    isOfflineMode = false,
                    hasCustomer = false,
                    selectedCustomer = pickedCustomer,
                    customers = listOf(existing),
                    onRecognizedCustomer = { pickedCustomer = it },
                    onDismiss = {},
                    onConfirmSale = { _, _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("checkout_toggle_customer_picker").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("checkout_quick_customer_name").performScrollTo().performTextInput("Juma Family")
        composeRule.onNodeWithTag("checkout_quick_customer_phone").performScrollTo().performTextInput("0755112233")
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("checkout_shared_phone_warning").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("checkout_allow_shared_phone").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("checkout_allow_shared_phone").assertDoesNotExist()
    }

    @Test
    fun customerDebtCommandPanelDisplaysKpisFiltersAndTriggersActions() {
        val debtor = Customer(
            id = "c_debt_1",
            name = "Kariakoo Stationery Ltd",
            phone = "+255712000111",
            normalizedPhone = "255712000111",
            creditLimitMinor = 100_000L,
            outstandingBalanceMinor = 25_000L,
            status = "ACTIVE"
        )
        val overdueSale = Sale(
            id = "s_due_1",
            receiptNumber = "INV-301",
            customerId = "c_debt_1",
            status = "COMPLETED",
            totalMinor = 25_000L,
            paidMinor = 0L,
            dueAmountMinor = 25_000L,
            paymentStatus = "UNPAID",
            dueDateIso = "2020-01-10"
        )
        var collectClickedFor: String? = null
        var ledgerClickedFor: String? = null
        var syncClicked = false

        composeRule.setContent {
            UniversalPosTheme {
                CustomerDebtCommandPanel(
                    business = Business(id = "b1", name = "Altavox Shop", currency = "TZS"),
                    customers = listOf(debtor),
                    sales = listOf(overdueSale),
                    partyPayments = emptyList(),
                    promisesToPay = emptyList(),
                    offlineDebtPayments = listOf(
                        OfflineDebtPaymentQueueEntity(
                            localId = "off_1",
                            businessId = "b1",
                            branchId = "br1",
                            idempotencyKey = "idem_1",
                            partyId = "c_debt_1",
                            partyName = "Kariakoo Stationery Ltd",
                            amountMinor = 5_000L,
                            method = "CASH",
                            bankAccountId = "",
                            referenceNo = "",
                            notes = "",
                            invoiceAllocationsJson = "[]",
                            recordedByUid = "u1",
                            recordedByName = "Alice",
                            syncStatus = "QUEUED"
                        )
                    ),
                    searchQuery = "",
                    currency = "TZS",
                    tz = "Africa/Dar_es_Salaam",
                    isSwahili = false,
                    canRecordPayment = true,
                    onCollectPayment = { collectClickedFor = it.id },
                    onOpenLedger = { ledgerClickedFor = it.id },
                    onLogFollowUp = {},
                    onSyncOfflineQueue = { syncClicked = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("offline_debt_queue_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("sync_offline_debt_queue_button").performClick()
        assertTrue(syncClicked)

        composeRule.onNodeWithTag("kpi_total_receivable").assertIsDisplayed()
        composeRule.onNodeWithTag("kpi_overdue_receivable").assertIsDisplayed()
        composeRule.onNodeWithTag("debtor_card_c_debt_1").assertIsDisplayed()

        composeRule.onNodeWithTag("debt_filter_overdue").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("debtor_card_c_debt_1").assertIsDisplayed()

        composeRule.onNodeWithTag("debtor_collect_c_debt_1").performClick()
        assertEquals("c_debt_1", collectClickedFor)

        composeRule.onNodeWithTag("debtor_ledger_c_debt_1").performClick()
        assertEquals("c_debt_1", ledgerClickedFor)
    }

    @Test
    fun customerDebtLedgerDialogSwitchesTabsRecordsPromiseAndOpensReversalDialog() {
        val customer = Customer(
            id = "c_led_1",
            name = "Bongo Traders",
            phone = "+255713222333",
            normalizedPhone = "255713222333",
            creditLimitMinor = 80_000L,
            outstandingBalanceMinor = 15_000L
        )
        val openSale = Sale(
            id = "s_led_1",
            receiptNumber = "INV-501",
            customerId = "c_led_1",
            status = "COMPLETED",
            totalMinor = 20_000L,
            paidMinor = 5_000L,
            dueAmountMinor = 15_000L,
            paymentStatus = "PARTIALLY_PAID",
            dueDateIso = "2026-12-28",
            createdAt = Timestamp(Date())
        )
        val receipt = PartyPayment(
            id = "pp_led_1",
            direction = "IN",
            partyType = "CUSTOMER",
            partyId = "c_led_1",
            partyName = "Bongo Traders",
            receiptNumber = "PI-9001",
            method = "MPESA",
            amountMinor = 5_000L,
            status = "CONFIRMED",
            isReversalEntry = false,
            createdAt = Timestamp(Date())
        )
        var savedPromise: PromiseToPay? = null
        var reversedReason = ""

        composeRule.setContent {
            UniversalPosTheme {
                CustomerDebtLedgerDialog(
                    business = Business(id = "b1", name = "Altavox Shop", currency = "TZS"),
                    customer = customer,
                    sales = listOf(openSale),
                    partyPayments = listOf(receipt),
                    promisesToPay = emptyList(),
                    debtFollowUps = listOf(
                        DebtFollowUpAction(
                            id = "f1",
                            customerId = "c_led_1",
                            channel = "CALL",
                            outcome = "SPOKE_WITH_CUSTOMER",
                            note = "Will pay next week",
                            actionEpochMs = System.currentTimeMillis()
                        )
                    ),
                    debtReminders = listOf(
                        DebtReminder(
                            id = "r1",
                            customerId = "c_led_1",
                            title = "Reminder",
                            message = "Please settle INV-501",
                            status = "SCHEDULED"
                        )
                    ),
                    currency = "TZS",
                    tz = "Africa/Dar_es_Salaam",
                    isSwahili = false,
                    canRecordPayment = true,
                    canReversePayment = true,
                    canManageRecovery = true,
                    canExport = true,
                    onCollectPayment = {},
                    onReversePayment = { _, reason -> reversedReason = reason },
                    onSavePromise = { savedPromise = it },
                    onSaveReminder = {},
                    onUpdateRecovery = { _, _, _, _ -> },
                    onLogFollowUp = {},
                    onNotify = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Tab 0: Statement + Reversal trigger
        composeRule.onNodeWithTag("customer_debt_ledger_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("reverse_payment_pp_led_1").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reverse_payment_reason_input").performTextInput("Duplicate M-Pesa entry")
        composeRule.onNodeWithTag("confirm_reverse_payment_button").performClick()
        composeRule.waitForIdle()
        assertEquals("Duplicate M-Pesa entry", reversedReason)

        // Tab 1: Open Invoices
        composeRule.onNodeWithTag("ledger_tab_invoices").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("INV-501").assertIsDisplayed()

        // Tab 2: Promises & Recovery -> Save Promise-to-Pay
        composeRule.onNodeWithTag("ledger_tab_recovery").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("promise_amount_input").performScrollTo().performTextReplacement("15000")
        composeRule.onNodeWithTag("save_promise_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(15_000L, savedPromise?.promisedAmountMinor)
    }
}

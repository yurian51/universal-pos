package space.altavox.ui.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import space.altavox.domain.model.Branch
import space.altavox.domain.model.Business
import space.altavox.domain.model.BusinessMember
import space.altavox.domain.model.PosRole
import space.altavox.domain.model.Product
import space.altavox.domain.model.StockTransferLine
import space.altavox.domain.model.StockTransferRequest
import space.altavox.domain.model.StockTransferStatus
import space.altavox.ui.PosUiState
import space.altavox.ui.theme.UniversalPosTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w412dp-h915dp")
class MultiBranchStockSyncUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleBranches() = listOf(
        Branch(id = "br_hq", businessId = "biz1", name = "HQ Store", isMain = true, isActive = true),
        Branch(id = "br_west", businessId = "biz1", name = "West Branch", isActive = true)
    )

    private fun sampleProducts() = listOf(
        Product(
            id = "p_hq_a4",
            businessId = "biz1",
            branchId = "br_hq",
            name = "A4 Ream 80gsm",
            sku = "A4-80",
            sellingPriceMinor = 12000L,
            purchasePriceMinor = 9000L,
            stockQty = 50L,
            minStockLevel = 10L,
            unit = "Ream",
            isActive = true
        ),
        Product(
            id = "p_west_a4",
            businessId = "biz1",
            branchId = "br_west",
            name = "A4 Ream 80gsm",
            sku = "A4-80",
            sellingPriceMinor = 12500L, // price drift
            purchasePriceMinor = 9000L,
            stockQty = 2L,
            minStockLevel = 8L,
            unit = "Ream",
            isActive = true
        ),
        Product(
            id = "p_hq_toner",
            businessId = "biz1",
            branchId = "br_hq",
            name = "Laser Toner Black",
            sku = "TONER-BK",
            sellingPriceMinor = 65000L,
            purchasePriceMinor = 48000L,
            stockQty = 20L,
            minStockLevel = 4L,
            unit = "Pcs",
            isActive = true
        )
    )

    private fun managerState(
        transfers: List<StockTransferRequest>,
        pendingOffline: Int = 0
    ): PosUiState {
        val branches = sampleBranches()
        return PosUiState(
            activeBusiness = Business(id = "biz1", ownerId = "u1", currency = "TZS"),
            branches = branches,
            activeBranch = branches.first(),
            activeMember = BusinessMember(
                id = "m1",
                businessId = "biz1",
                userId = "u1",
                role = PosRole.BUSINESS_OWNER.name,
                isActive = true
            ),
            products = sampleProducts(),
            stockTransfers = transfers,
            pendingOfflineTransferCount = pendingOffline
        )
    }

    @Test
    fun approveAndDispatchDialogsSubmitPartialQuantitiesAndNotes() {
        val requested = StockTransferRequest(
            id = "tr_req_1",
            transferNumber = "TRF-2026-0001-111",
            sourceBranchId = "br_hq",
            sourceBranchName = "HQ Store",
            targetBranchId = "br_west",
            targetBranchName = "West Branch",
            status = StockTransferStatus.REQUESTED,
            items = listOf(
                StockTransferLine(
                    sourceProductId = "p_hq_a4",
                    targetProductId = "p_west_a4",
                    sku = "A4-80",
                    productName = "A4 Ream 80gsm",
                    unit = "Ream",
                    requestedQty = 10L
                )
            ),
            totalRequestedQty = 10L,
            reason = "Weekend replenishment"
        )

        var approvedId = ""
        var dispatchedQtyMap: Map<String, Long> = emptyMap()
        var offlineSyncTriggered = false

        composeRule.setContent {
            UniversalPosTheme {
                MultiBranchStockSyncPanel(
                    state = managerState(listOf(requested), pendingOffline = 2),
                    currency = "TZS",
                    formatQuantity = { it.toString() },
                    onCreateTransferRequest = { _, _, _, _, _ -> },
                    onInstantTransfer = { _, _, _, _ -> },
                    onApproveTransfer = { approvedId = it.id },
                    onDispatchTransfer = { _, qtyMap, _ -> dispatchedQtyMap = qtyMap },
                    onReceiveTransfer = { _, _, _ -> },
                    onRejectOrCancelTransfer = { _, _, _ -> },
                    onSyncCatalogToBranches = { _, _ -> },
                    onSyncQueuedNow = { offlineSyncTriggered = true }
                )
            }
        }

        composeRule.onNodeWithTag("branch_sync_offline_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("branch_sync_flush_offline_button").performClick()
        assertTrue(offlineSyncTriggered)

        composeRule.onNodeWithTag("transfer_approve_tr_req_1").performClick()
        assertEquals("tr_req_1", approvedId)

        composeRule.onNodeWithTag("transfer_dispatch_tr_req_1").performClick()
        composeRule.onNodeWithTag("dispatch_qty_A4-80").performTextReplacement("7")
        composeRule.onNodeWithTag("confirm_dispatch_button").performClick()
        assertEquals(7L, dispatchedQtyMap["p_hq_a4"])
    }

    @Test
    fun receiveDialogEnforcesDiscrepancyReasonWhenShortageOccurs() {
        val inTransit = StockTransferRequest(
            id = "tr_transit_1",
            transferNumber = "TRF-2026-0002-222",
            sourceBranchId = "br_hq",
            sourceBranchName = "HQ Store",
            targetBranchId = "br_west",
            targetBranchName = "West Branch",
            status = StockTransferStatus.IN_TRANSIT,
            items = listOf(
                StockTransferLine(
                    sourceProductId = "p_hq_a4",
                    targetProductId = "p_west_a4",
                    sku = "A4-80",
                    productName = "A4 Ream 80gsm",
                    unit = "Ream",
                    requestedQty = 10L,
                    dispatchedQty = 10L
                )
            ),
            totalRequestedQty = 10L,
            totalDispatchedQty = 10L,
            reason = "Branch rebalancing"
        )

        var receivedMap: Map<String, Long> = emptyMap()
        var recordedDiscrepancy = ""

        composeRule.setContent {
            UniversalPosTheme {
                MultiBranchStockSyncPanel(
                    state = managerState(listOf(inTransit)),
                    currency = "TZS",
                    formatQuantity = { it.toString() },
                    onCreateTransferRequest = { _, _, _, _, _ -> },
                    onInstantTransfer = { _, _, _, _ -> },
                    onApproveTransfer = {},
                    onDispatchTransfer = { _, _, _ -> },
                    onReceiveTransfer = { _, qtyMap, discrepancy ->
                        receivedMap = qtyMap
                        recordedDiscrepancy = discrepancy
                    },
                    onRejectOrCancelTransfer = { _, _, _ -> },
                    onSyncCatalogToBranches = { _, _ -> },
                    onSyncQueuedNow = {}
                )
            }
        }

        composeRule.onNodeWithTag("transfer_receive_tr_transit_1").performClick()
        composeRule.onNodeWithTag("receive_qty_A4-80").performTextReplacement("8")

        composeRule.onNodeWithTag("receive_discrepancy_input").assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_receive_button").assertIsNotEnabled()

        composeRule.onNodeWithTag("receive_discrepancy_input").performTextInput("2 damaged packs")
        composeRule.onNodeWithTag("confirm_receive_button").performClick()

        assertEquals(8L, receivedMap["p_hq_a4"])
        assertEquals("2 damaged packs", recordedDiscrepancy)
    }

    @Test
    fun branchStockMatrixShowsDriftAndMissingSkuAndTriggersCatalogSync() {
        var syncedSku = ""
        var syncedTargetIds: List<String> = emptyList()

        composeRule.setContent {
            UniversalPosTheme {
                MultiBranchStockSyncPanel(
                    state = managerState(emptyList()),
                    currency = "TZS",
                    formatQuantity = { it.toString() },
                    onCreateTransferRequest = { _, _, _, _, _ -> },
                    onInstantTransfer = { _, _, _, _ -> },
                    onApproveTransfer = {},
                    onDispatchTransfer = { _, _, _ -> },
                    onReceiveTransfer = { _, _, _ -> },
                    onRejectOrCancelTransfer = { _, _, _ -> },
                    onSyncCatalogToBranches = { prod, ids ->
                        syncedSku = prod.sku
                        syncedTargetIds = ids
                    },
                    onSyncQueuedNow = {}
                )
            }
        }

        composeRule.onNodeWithTag("branch_sync_subview_matrix").performClick()
        composeRule.onNodeWithTag("branch_matrix_card_A4-80").assertIsDisplayed()
        composeRule.onNodeWithText("PRICE / META DRIFT").assertIsDisplayed()

        composeRule.onNodeWithTag("sync_sku_branches_A4-80").performClick()
        assertEquals("A4-80", syncedSku)
        assertEquals(listOf("br_west"), syncedTargetIds)

        composeRule.onNodeWithTag("matrix_filter_missing").performClick()
        composeRule.onNodeWithTag("branch_matrix_card_TONER-BK").assertIsDisplayed()
        composeRule.onNodeWithText("UNLISTED IN 1 BRANCH(ES)").assertIsDisplayed()
    }
}

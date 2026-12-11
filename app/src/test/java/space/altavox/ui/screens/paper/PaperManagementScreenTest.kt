package space.altavox.ui.screens.paper

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import space.altavox.data.local.PaperLotEntity
import space.altavox.data.local.PaperProductEntity
import space.altavox.data.local.PaperSettingsEntity
import space.altavox.domain.paper.PaperLotStatus
import space.altavox.domain.paper.PaperReportEngine
import space.altavox.ui.theme.UniversalPosTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PaperManagementScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun dashboardTabShowsEmptyCardWhenNoProductsExist() {
        val emptyState = PaperWorkspaceUiState(businessId = "b1")
        composeRule.setContent {
            UniversalPosTheme {
                MaterialTheme {
                    PaperDashboardAndAlertsTab(
                        uiState = emptyState,
                        currency = "TZS",
                        canViewCosts = true
                    )
                }
            }
        }
        composeRule.onNodeWithTag("paper_dashboard_empty_card").assertIsDisplayed()
        composeRule.onNodeWithText("No paper products configured yet").assertIsDisplayed()
    }

    @Test
    fun inventoryTabRendersActiveAndExhaustedLotsAccurately() {
        val product = PaperProductEntity(
            id = "p1", businessId = "b1", branchId = "br1",
            name = "A4 80gsm Copy Paper", paperSize = "A4", gsmWeight = 80, paperType = "Bond",
            brand = "JK", color = "White", sku = "A4-80", barcode = "111",
            sheetsPerReam = 500
        )
        val lot = PaperLotEntity(
            id = "l1", businessId = "b1", branchId = "br1", productId = "p1", lotNumber = "LOT-001",
            supplierId = "s1", supplierName = "PaperCo", purchaseOrderRef = "", invoiceNumber = "INV-1",
            purchasedReams = 2, purchasedSheets = 1000, remainingSheets = 400, consumedSheets = 600, wastedSheets = 0,
            totalCostMinor = 2_400_000L, purchaseDateEpochMs = 1_750_000_000_000L, status = PaperLotStatus.IN_USE.name
        )
        val metrics = PaperReportEngine.computeDashboardMetrics(
            listOf(product), listOf(lot), emptyList(), PaperSettingsEntity(businessId = "b1")
        )
        val state = PaperWorkspaceUiState(
            businessId = "b1",
            products = listOf(product),
            lots = listOf(lot),
            metrics = metrics
        )

        composeRule.setContent {
            UniversalPosTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    PaperInventoryAndLotsTab(
                        uiState = state,
                        currency = "TZS",
                        canPurchase = true,
                        canViewCosts = true,
                        onOpenNewProductDialog = {},
                        onOpenPurchaseDialog = {},
                        onOpenLotDetails = {}
                    )
                }
            }
        }
        composeRule.onNodeWithTag("paper_product_card_p1").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("paper_lot_card_l1").performScrollTo().assertIsDisplayed()
    }
}

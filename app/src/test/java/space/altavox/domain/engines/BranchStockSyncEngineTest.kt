package space.altavox.domain.engines

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import space.altavox.domain.model.Branch
import space.altavox.domain.model.Business
import space.altavox.domain.model.Product
import space.altavox.domain.model.StockTransferLine
import space.altavox.domain.model.StockTransferRequest
import space.altavox.domain.model.StockTransferStatus

class BranchStockSyncEngineTest {

    @Test
    fun `validateCreateRequest rejects same branch empty items duplicates and non-positive qty`() {
        val validLine = StockTransferLine(
            sourceProductId = "p1",
            sku = "SKU-001",
            productName = "Bond Paper A4",
            requestedQty = 10L
        )
        assertNotNull(StockTransferEngine.validateCreateRequest("br1", "br1", listOf(validLine)))
        assertNotNull(StockTransferEngine.validateCreateRequest("br1", "br2", emptyList()))
        assertNotNull(StockTransferEngine.validateCreateRequest("br1", "br2", listOf(validLine.copy(requestedQty = 0L))))
        assertNotNull(
            StockTransferEngine.validateCreateRequest(
                "br1",
                "br2",
                listOf(validLine, validLine.copy(sku = "sku-001"))
            )
        )
        assertNull(StockTransferEngine.validateCreateRequest("br1", "br2", listOf(validLine)))
    }

    @Test
    fun `state machine permits lifecycle transitions and blocks terminal reversals`() {
        assertTrue(StockTransferEngine.canTransition(StockTransferStatus.REQUESTED, StockTransferStatus.APPROVED))
        assertTrue(StockTransferEngine.canTransition(StockTransferStatus.REQUESTED, StockTransferStatus.IN_TRANSIT))
        assertTrue(StockTransferEngine.canTransition(StockTransferStatus.APPROVED, StockTransferStatus.IN_TRANSIT))
        assertTrue(StockTransferEngine.canTransition(StockTransferStatus.IN_TRANSIT, StockTransferStatus.RECEIVED))
        assertTrue(StockTransferEngine.canTransition(StockTransferStatus.IN_TRANSIT, StockTransferStatus.CANCELLED))

        assertFalse(StockTransferEngine.canTransition(StockTransferStatus.REQUESTED, StockTransferStatus.RECEIVED))
        assertFalse(StockTransferEngine.canTransition(StockTransferStatus.RECEIVED, StockTransferStatus.CANCELLED))
        assertFalse(StockTransferEngine.canTransition(StockTransferStatus.REJECTED, StockTransferStatus.APPROVED))
        assertFalse(StockTransferEngine.canTransition(StockTransferStatus.CANCELLED, StockTransferStatus.IN_TRANSIT))
    }

    @Test
    fun `resolveDispatchLines supports partial dispatch and rejects over-dispatch or all-zero`() {
        val request = StockTransferRequest(
            id = "tr1",
            transferNumber = "TRF-2026-0001-101",
            status = StockTransferStatus.APPROVED,
            items = listOf(
                StockTransferLine(sourceProductId = "p1", sku = "SKU-1", productName = "Item 1", requestedQty = 10L),
                StockTransferLine(sourceProductId = "p2", sku = "SKU-2", productName = "Item 2", requestedQty = 5L)
            )
        )

        val partial = StockTransferEngine.resolveDispatchLines(
            request = request,
            dispatchedQuantitiesBySourceProductId = mapOf("p1" to 7L, "p2" to 5L)
        )
        assertTrue(partial.isSuccess)
        assertEquals(listOf(7L, 5L), partial.getOrThrow().map { it.dispatchedQty })

        val over = StockTransferEngine.resolveDispatchLines(
            request = request,
            dispatchedQuantitiesBySourceProductId = mapOf("p1" to 12L)
        )
        assertTrue(over.isFailure)

        val zeroAll = StockTransferEngine.resolveDispatchLines(
            request = request,
            dispatchedQuantitiesBySourceProductId = mapOf("p1" to 0L, "p2" to 0L)
        )
        assertTrue(zeroAll.isFailure)
    }

    @Test
    fun `resolveReceiveLines requires discrepancy reason on shortage and accepts exact receipt`() {
        val inTransit = StockTransferRequest(
            id = "tr2",
            transferNumber = "TRF-2026-0002-102",
            status = StockTransferStatus.IN_TRANSIT,
            items = listOf(
                StockTransferLine(
                    sourceProductId = "p1",
                    sku = "SKU-1",
                    productName = "Item 1",
                    requestedQty = 10L,
                    dispatchedQty = 10L
                )
            )
        )

        val exact = StockTransferEngine.resolveReceiveLines(inTransit, mapOf("p1" to 10L), "")
        assertTrue(exact.isSuccess)
        assertEquals(10L, exact.getOrThrow().first().receivedQty)

        val shortageMissingReason = StockTransferEngine.resolveReceiveLines(inTransit, mapOf("p1" to 8L), " ")
        assertTrue(shortageMissingReason.isFailure)

        val shortageWithReason = StockTransferEngine.resolveReceiveLines(
            inTransit,
            mapOf("p1" to 8L),
            "2 boxes damaged in transit"
        )
        assertTrue(shortageWithReason.isSuccess)
        assertEquals(8L, shortageWithReason.getOrThrow().first().receivedQty)
    }

    @Test
    fun `buildMatrix tracks in-transit incoming outgoing unlisted SKUs drift and rebalance suggestions`() {
        val brMain = Branch(id = "br_main", name = "HQ Store", isMain = true, isActive = true)
        val brNorth = Branch(id = "br_north", name = "North Branch", isActive = true)
        val brSouth = Branch(id = "br_south", name = "South Branch", isActive = true)

        val prodMain = Product(
            id = "p_main_1",
            branchId = "br_main",
            name = "A4 Gloss Paper",
            sku = "GLOSS-A4",
            sellingPriceMinor = 15000L,
            wholesalePriceMinor = 13000L,
            purchasePriceMinor = 10000L,
            stockQty = 60L,
            minStockLevel = 10L,
            isActive = true
        )
        val prodNorthDrift = prodMain.copy(
            id = "p_north_1",
            branchId = "br_north",
            sellingPriceMinor = 14000L, // price drift
            stockQty = 2L // low stock
        )
        // Missing completely in brSouth

        val transitReq = StockTransferRequest(
            id = "tr_transit",
            sourceBranchId = "br_main",
            targetBranchId = "br_north",
            status = StockTransferStatus.IN_TRANSIT,
            items = listOf(
                StockTransferLine(
                    sourceProductId = "p_main_1",
                    targetProductId = "p_north_1",
                    sku = "GLOSS-A4",
                    productName = "A4 Gloss Paper",
                    requestedQty = 12L,
                    dispatchedQty = 12L
                )
            )
        )
        val pendingReq = StockTransferRequest(
            id = "tr_req",
            sourceBranchId = "br_main",
            targetBranchId = "br_south",
            status = StockTransferStatus.REQUESTED,
            items = listOf(
                StockTransferLine(
                    sourceProductId = "p_main_1",
                    sku = "GLOSS-A4",
                    productName = "A4 Gloss Paper",
                    requestedQty = 5L
                )
            )
        )

        val matrix = BranchStockSyncEngine.buildMatrix(
            branches = listOf(brMain, brNorth, brSouth),
            products = listOf(prodMain, prodNorthDrift),
            transfers = listOf(transitReq, pendingReq),
            activeBranchId = "br_north"
        )

        assertEquals(1, matrix.totalUniqueSkus)
        assertEquals(1, matrix.skusWithPriceOrMetaDrift)
        assertEquals(1, matrix.skusMissingInSomeBranches)
        assertEquals(12L, matrix.totalInTransitUnits)
        assertEquals(1, matrix.inTransitCount)
        assertEquals(1, matrix.pendingApprovalCount)
        assertEquals(1, matrix.incomingToActiveBranchCount)

        val row = matrix.skuRows.single()
        assertTrue(row.hasMetadataDrift)
        assertEquals(listOf("br_south"), row.missingBranchIds)
        assertEquals(62L, row.totalOnHandAllBranches)
        assertEquals("br_main", row.suggestedDonorBranchId)
        assertEquals("br_south", row.suggestedRecipientBranchId)

        val northCell = row.branchCells.getValue("br_north")
        assertEquals(2L, northCell.onHandQty)
        assertEquals(12L, northCell.inTransitIncomingQty)
        assertEquals(BranchSkuHealth.LOW, northCell.healthStatus)

        val mainCell = row.branchCells.getValue("br_main")
        assertEquals(12L, mainCell.inTransitOutgoingQty)
        assertEquals(BranchSkuHealth.HEALTHY, mainCell.healthStatus)

        val southCell = row.branchCells.getValue("br_south")
        assertNull(southCell.product)
        assertEquals(5L, southCell.pendingRequestedIncomingQty)
        assertEquals(BranchSkuHealth.UNLISTED, southCell.healthStatus)
    }

    @Test
    fun `buildSyncedCatalogPatch and buildNewBranchProductMap copy pricing image and tenant fields`() {
        val biz = Business(id = "biz1", ownerId = "owner1", memberUids = listOf("owner1", "mgr1"))
        val src = Product(
            id = "p1",
            branchId = "br1",
            name = "Thermal Roll 80mm",
            sku = "TR-80",
            barcode = "1234567890",
            category = "Paper",
            unit = "Roll",
            purchasePriceMinor = 2000L,
            sellingPriceMinor = 3500L,
            wholesalePriceMinor = 3000L,
            taxRateBps = 1800L,
            stockQty = 50L,
            minStockLevel = 8L,
            imageUrl = "https://example.com/roll.jpg",
            imageStoragePath = "users/u1/businesses/biz1/catalog/p1/img.jpg",
            imageStatus = "SYNCED",
            imageUpdatedEpochMs = 9999L
        )

        val patch = BranchStockSyncEngine.buildSyncedCatalogPatch(src)
        assertEquals(3500L, patch["sellingPriceMinor"])
        assertEquals(3000L, patch["wholesalePriceMinor"])
        assertEquals("https://example.com/roll.jpg", patch["imageUrl"])

        val newMap = BranchStockSyncEngine.buildNewBranchProductMap(biz, src, "br2", 15L)
        assertEquals("br2", newMap["branchId"])
        assertEquals(15L, newMap["stockQty"])
        assertEquals(listOf("owner1", "mgr1"), newMap["memberUids"])
        assertEquals("TR-80", newMap["sku"])
    }
}

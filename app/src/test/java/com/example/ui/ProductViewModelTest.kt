package com.example.ui

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PosDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProductViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var db: PosDatabase
    private lateinit var viewModel: ProductViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, PosDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor(Runnable::run)
            .setTransactionExecutor(Runnable::run)
            .build()
        viewModel = ProductViewModel(db.productDao())
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    @Test
    fun crudOperations_createReadUpdateSearchAndDeleteWorkEndToEnd() = runTest(testDispatcher) {
        val collectorJob = launch { viewModel.uiState.collect {} }

        viewModel.createProduct(
            name = "Unga wa Ngano 2Kg",
            price = 3600.0,
            barcode = "6201112223334",
            stockQuantity = 18
        )

        val created = viewModel.findProductByBarcode("6201112223334")
        assertNotNull(created)
        assertEquals("Unga wa Ngano 2Kg", created!!.name)
        assertEquals(3600.0, created.price, 0.001)
        assertEquals(18, created.stockQuantity)

        val afterFirstCreate = withTimeout(5_000L) {
            viewModel.uiState.first { it.products.size == 1 }
        }
        assertEquals(1, afterFirstCreate.products.size)

        viewModel.updateProduct(created.copy(price = 3800.0, stockQuantity = 25))
        val updated = viewModel.getProductById(created.id)
        assertEquals(3800.0, updated?.price ?: 0.0, 0.001)
        assertEquals(25, updated?.stockQuantity)

        viewModel.decrementStock(created.id, 5)
        assertEquals(20, viewModel.getProductById(created.id)?.stockQuantity)

        viewModel.createProduct(
            name = "Mafuta ya Kupikia 1L",
            price = 6500.0,
            barcode = "6209998887776",
            stockQuantity = 10
        )
        withTimeout(5_000L) {
            viewModel.uiState.first { it.products.size == 2 }
        }

        viewModel.onSearchQueryChange("Mafuta")
        val filteredState = withTimeout(5_000L) {
            viewModel.uiState.first { it.searchQuery == "Mafuta" && it.products.size == 1 }
        }
        assertEquals("Mafuta ya Kupikia 1L", filteredState.products.first().name)

        viewModel.onSearchQueryChange("")
        withTimeout(5_000L) {
            viewModel.uiState.first { it.searchQuery.isEmpty() && it.products.size == 2 }
        }

        viewModel.loadProductByBarcode("6201112223334")
        val selectedState = withTimeout(5_000L) {
            viewModel.uiState.first { it.selectedProduct?.id == created.id }
        }
        assertEquals(created.id, selectedState.selectedProduct?.id)

        viewModel.deleteProduct(selectedState.selectedProduct!!)
        assertNull(viewModel.getProductById(created.id))
        val afterDeleteState = withTimeout(5_000L) {
            viewModel.uiState.first { it.selectedProduct == null && it.products.size == 1 }
        }
        assertNull(afterDeleteState.selectedProduct)

        val remaining = viewModel.allProducts.first { it.size == 1 }
        viewModel.deleteProductById(remaining.first().id)
        val finalAll = withTimeout(5_000L) {
            viewModel.allProducts.first { it.isEmpty() }
        }
        assertTrue(finalAll.isEmpty())

        collectorJob.cancel()
    }

    @Test
    fun validationErrors_rejectBlankNameOrNegativePrice() = runTest(testDispatcher) {
        val collectorJob = launch { viewModel.uiState.collect {} }

        viewModel.createProduct(name = "   ", price = 1000.0, barcode = "123456", stockQuantity = 5)
        val blankNameError = withTimeout(5_000L) {
            viewModel.uiState.first { it.errorMessage == "Product name cannot be empty." }
        }
        assertEquals("Product name cannot be empty.", blankNameError.errorMessage)
        assertTrue(blankNameError.products.isEmpty())

        viewModel.createProduct(name = "Soda", price = -50.0, barcode = "123456", stockQuantity = 5)
        val negativePriceError = withTimeout(5_000L) {
            viewModel.uiState.first { it.errorMessage == "Product price cannot be negative." }
        }
        assertEquals("Product price cannot be negative.", negativePriceError.errorMessage)
        assertTrue(negativePriceError.products.isEmpty())

        collectorJob.cancel()
    }

    @Test
    fun barcodeScanAutoFill_populatesExistingProductAndPreparesNewBarcodeDraft() = runTest(testDispatcher) {
        val collectorJob = launch { viewModel.uiState.collect {} }

        viewModel.createProduct(
            name = "Sukari 1Kg",
            price = 3200.0,
            barcode = "6205554443332",
            stockQuantity = 14
        )
        withTimeout(5_000L) {
            viewModel.uiState.first { it.products.size == 1 }
        }

        // Scanning an existing barcode auto-fills name, price, barcode, stockQuantity, and existing ID
        viewModel.onBarcodeScannedForAutoFill("6205554443332")
        val autoFilledState = withTimeout(5_000L) {
            viewModel.uiState.first { it.formDraft?.autoFilledFromRoom == true }
        }
        val draft = autoFilledState.formDraft!!
        assertEquals("Sukari 1Kg", draft.name)
        assertEquals("3200.0", draft.priceText)
        assertEquals("6205554443332", draft.barcode)
        assertEquals("14", draft.stockQuantityText)
        assertNotNull(draft.existingProductId)

        // Updating and saving via form draft updates Room record
        viewModel.updateFormDraft { it.copy(priceText = "3500.0", stockQuantityText = "20") }
        viewModel.saveFormDraft()
        val updated = viewModel.findProductByBarcode("6205554443332")
        assertEquals(3500.0, updated?.price ?: 0.0, 0.001)
        assertEquals(20, updated?.stockQuantity)

        // Scanning an unknown barcode pre-fills barcode in a new product draft
        viewModel.onBarcodeScannedForAutoFill("6200001112223")
        val newBarcodeState = withTimeout(5_000L) {
            viewModel.uiState.first {
                it.formDraft?.barcode == "6200001112223" && it.formDraft?.existingProductId == null
            }
        }
        assertEquals(false, newBarcodeState.formDraft?.autoFilledFromRoom)

        viewModel.updateFormDraft {
            it.copy(name = "Chumvi 500g", priceText = "700.0", stockQuantityText = "40")
        }
        viewModel.saveFormDraft()
        val newlySaved = withTimeout(5_000L) {
            viewModel.uiState.first { it.products.size == 2 }
        }
        assertTrue(newlySaved.products.any { it.barcode == "6200001112223" && it.name == "Chumvi 500g" })

        collectorJob.cancel()
    }
}

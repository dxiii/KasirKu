package com.example.ui.pos

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.KasirDatabase
import com.example.data.local.ProductEntity
import com.example.data.local.TransactionWithItems
import com.example.data.preferences.StoreSettings
import com.example.data.preferences.StoreSettingsRepository
import com.example.data.repository.CartEntry
import com.example.data.repository.PosRepository
import com.example.printer.BluetoothPrinterManager
import com.example.util.FormatUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PosUiState(
    val products: List<ProductEntity> = emptyList(),
    val categories: List<String> = emptyList(),
    val selectedCategory: String = "Semua",
    val searchQuery: String = "",
    val cartItems: List<CartEntry> = emptyList(),
    val subtotal: Long = 0L,
    val discountAmount: Long = 0L,
    val taxAmount: Long = 0L,
    val totalAmount: Long = 0L,
    val totalItemCount: Int = 0,
    val settings: StoreSettings = StoreSettings(),
    val pendingScannedProduct: ProductEntity? = null,
    val scannerFeedback: String? = null,
    val unrecognizedBarcode: String? = null,
    val completedTransaction: TransactionWithItems? = null,
    val statusMessage: String? = null
)

class PosViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = PosRepository(KasirDatabase.getInstance(application))
    private val settingsRepo = StoreSettingsRepository(application)

    private val searchQuery = MutableStateFlow("")
    private val selectedCategory = MutableStateFlow("Semua")
    private val cartMap = MutableStateFlow<Map<Long, CartEntry>>(emptyMap())
    private val discountAmount = MutableStateFlow(0L)
    private val pendingScannedProduct = MutableStateFlow<ProductEntity?>(null)
    private val scannerFeedback = MutableStateFlow<String?>(null)
    private val unrecognizedBarcode = MutableStateFlow<String?>(null)
    private val completedTransaction = MutableStateFlow<TransactionWithItems?>(null)
    private val statusMessage = MutableStateFlow<String?>(null)

    private var lastUnrecognizedCandidate: String = ""
    private var lastUnrecognizedTimeMs: Long = 0L
    private var unrecognizedStrikeCount: Int = 0

    private val filterFlow = combine(
        repository.allProducts,
        repository.allCategories,
        searchQuery,
        selectedCategory
    ) { products, categories, query, cat ->
        val filtered = products.filter { product ->
            val matchesCat = cat == "Semua" || product.category.equals(cat, ignoreCase = true)
            val q = query.trim()
            val matchesQuery = q.isEmpty() ||
                product.name.contains(q, ignoreCase = true) ||
                product.barcode.contains(q, ignoreCase = true)
            matchesCat && matchesQuery
        }
        Triple(filtered, listOf("Semua") + categories.distinct(), Pair(query, cat))
    }

    private val transientFlow = combine(
        pendingScannedProduct,
        scannerFeedback,
        unrecognizedBarcode,
        completedTransaction,
        statusMessage
    ) { pendingProd, feedback, missingCode, completedTx, msg ->
        TransientSnapshot(pendingProd, feedback, missingCode, completedTx, msg)
    }

    val uiState: StateFlow<PosUiState> = combine(
        filterFlow,
        cartMap,
        discountAmount,
        settingsRepo.settingsFlow,
        transientFlow
    ) { (filteredProducts, categories, queryAndCat), cart, discount, settings, transient ->
        val entries = cart.values.toList()
        val subtotal = entries.sumOf { it.subtotal }
        val safeDiscount = discount.coerceIn(0L, subtotal)
        val taxableBase = (subtotal - safeDiscount).coerceAtLeast(0L)
        val tax = if (settings.taxEnabled && settings.taxPercent > 0) {
            (taxableBase * settings.taxPercent) / 100L
        } else 0L
        val total = taxableBase + tax

        PosUiState(
            products = filteredProducts,
            categories = categories,
            selectedCategory = queryAndCat.second,
            searchQuery = queryAndCat.first,
            cartItems = entries,
            subtotal = subtotal,
            discountAmount = safeDiscount,
            taxAmount = tax,
            totalAmount = total,
            totalItemCount = entries.sumOf { it.quantity },
            settings = settings,
            pendingScannedProduct = transient.pendingProduct,
            scannerFeedback = transient.feedback,
            unrecognizedBarcode = transient.missingCode,
            completedTransaction = transient.completedTx,
            statusMessage = transient.msg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = PosUiState()
    )

    fun onSearchQueryChange(query: String) {
        searchQuery.value = query
    }

    fun onCategorySelected(category: String) {
        selectedCategory.value = category
    }

    fun addProductToCart(product: ProductEntity, quantityToAdd: Int = 1) {
        if (quantityToAdd <= 0) return
        cartMap.update { current ->
            val mutable = current.toMutableMap()
            val existing = mutable[product.id]
            val nextQty = (existing?.quantity ?: 0) + quantityToAdd
            mutable[product.id] = CartEntry(product = product, quantity = nextQty)
            mutable
        }
    }

    fun updateCartQuantity(productId: Long, newQuantity: Int) {
        cartMap.update { current ->
            val mutable = current.toMutableMap()
            if (newQuantity <= 0) {
                mutable.remove(productId)
            } else {
                val existing = mutable[productId]
                if (existing != null) {
                    mutable[productId] = existing.copy(quantity = newQuantity)
                }
            }
            mutable
        }
    }

    fun clearCart() {
        cartMap.value = emptyMap()
        discountAmount.value = 0L
    }

    fun setDiscount(amount: Long) {
        discountAmount.value = amount.coerceAtLeast(0L)
    }

    fun handleBarcodesDetected(codes: List<String>, fromManualInput: Boolean = false) {
        if (codes.isEmpty()) return
        if (pendingScannedProduct.value != null || unrecognizedBarcode.value != null) return

        viewModelScope.launch {
            if (pendingScannedProduct.value != null || unrecognizedBarcode.value != null) return@launch
            val found = repository.findProductByBarcodeCandidates(codes)
            if (found != null) {
                resetUnrecognizedStability()
                pendingScannedProduct.value = found
            } else {
                val primaryCode = codes.firstOrNull { it.isNotBlank() } ?: return@launch
                if (fromManualInput) {
                    resetUnrecognizedStability()
                    unrecognizedBarcode.value = primaryCode
                } else {
                    val now = System.currentTimeMillis()
                    if (primaryCode == lastUnrecognizedCandidate && (now - lastUnrecognizedTimeMs) <= 1200L) {
                        unrecognizedStrikeCount++
                    } else {
                        lastUnrecognizedCandidate = primaryCode
                        unrecognizedStrikeCount = 1
                    }
                    lastUnrecognizedTimeMs = now

                    if (unrecognizedStrikeCount >= 2) {
                        resetUnrecognizedStability()
                        unrecognizedBarcode.value = primaryCode
                    }
                }
            }
        }
    }

    fun confirmPendingScannedProduct(quantity: Int) {
        val product = pendingScannedProduct.value ?: return
        val safeQty = quantity.coerceAtLeast(1)
        addProductToCart(product, safeQty)
        scannerFeedback.value = "+$safeQty ${product.name} (${FormatUtils.formatRupiah(product.price * safeQty)})"
        pendingScannedProduct.value = null
        resetUnrecognizedStability()
    }

    fun cancelPendingScannedProduct() {
        pendingScannedProduct.value = null
        resetUnrecognizedStability()
    }

    fun dismissUnrecognizedBarcode() {
        unrecognizedBarcode.value = null
        resetUnrecognizedStability()
    }

    fun clearScannerFeedback() {
        scannerFeedback.value = null
        pendingScannedProduct.value = null
        unrecognizedBarcode.value = null
        resetUnrecognizedStability()
    }

    private fun resetUnrecognizedStability() {
        lastUnrecognizedCandidate = ""
        lastUnrecognizedTimeMs = 0L
        unrecognizedStrikeCount = 0
    }

    fun saveQuickProductAndAddToCart(product: ProductEntity) {
        viewModelScope.launch {
            val newId = repository.saveProduct(product)
            addProductToCart(product.copy(id = newId), 1)
            unrecognizedBarcode.value = null
            statusMessage.value = "${product.name} ditambahkan ke katalog & keranjang."
        }
    }

    fun checkout(
        paidAmount: Long,
        paymentMethod: String,
        note: String
    ) {
        val state = uiState.value
        if (state.cartItems.isEmpty()) return

        viewModelScope.launch {
            val resultTx = repository.completeCheckout(
                cartItems = state.cartItems,
                discount = state.discountAmount,
                taxAmount = state.taxAmount,
                paidAmount = paidAmount,
                paymentMethod = paymentMethod,
                note = note
            )
            clearCart()
            completedTransaction.value = resultTx

            if (state.settings.autoPrintReceipt && state.settings.printerAddress.isNotBlank()) {
                val printResult = BluetoothPrinterManager.printReceipt(
                    context = getApplication(),
                    printerAddress = state.settings.printerAddress,
                    transactionWithItems = resultTx,
                    settings = state.settings
                )
                printResult.onFailure { err ->
                    statusMessage.value = "Transaksi tersimpan, gagal cetak otomatis: ${err.localizedMessage}"
                }
            }
        }
    }

    fun dismissCompletedTransaction() {
        completedTransaction.value = null
    }

    fun clearStatusMessage() {
        statusMessage.value = null
    }

    private data class TransientSnapshot(
        val pendingProduct: ProductEntity?,
        val feedback: String?,
        val missingCode: String?,
        val completedTx: TransactionWithItems?,
        val msg: String?
    )
}

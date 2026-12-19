package com.example.ui.pos

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.HeldOrderEntity
import com.example.data.local.KasirDatabase
import com.example.data.local.ProductEntity
import com.example.data.local.TransactionWithItems
import com.example.data.preferences.StoreSettings
import com.example.data.preferences.StoreSettingsRepository
import com.example.data.repository.CartEntry
import com.example.data.repository.PosRepository
import com.example.printer.BluetoothPrinterManager
import com.example.ui.components.ProductListItem
import com.example.ui.components.toListItem
import com.example.util.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class PosUiState(
    val products: List<ProductListItem> = emptyList(),
    val categories: List<String> = emptyList(),
    val selectedCategory: String = "Semua",
    val cartItems: List<CartEntry> = emptyList(),
    val cartQtyByProductId: Map<Long, Int> = emptyMap(),
    val heldOrders: List<HeldOrderEntity> = emptyList(),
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

@OptIn(FlowPreview::class)
class PosViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = PosRepository(KasirDatabase.getInstance(application))
    private val settingsRepo = StoreSettingsRepository(application)

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery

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

    // Precompute formatted prices, stock labels, and lowercase search tokens once per DB emission.
    private val productListItemsFlow = repository.allProducts
        .map { products -> products.map { it.toListItem() } }
        .flowOn(Dispatchers.Default)

    private val debouncedQueryFlow = _searchQuery
        .map { it.trim().lowercase() }
        .debounce(90L)
        .distinctUntilChanged()

    private val filterFlow = combine(
        productListItemsFlow,
        repository.allCategories,
        debouncedQueryFlow,
        selectedCategory
    ) { items, categories, qLower, cat ->
        val catLower = cat.lowercase()
        val isAll = cat == "Semua"
        val filtered = if (isAll && qLower.isEmpty()) {
            items
        } else {
            items.filter { item ->
                val matchesCat = isAll || item.categoryLower == catLower
                val matchesQuery = qLower.isEmpty() ||
                    item.nameLower.contains(qLower) ||
                    item.barcodeLower.contains(qLower)
                matchesCat && matchesQuery
            }
        }
        Triple(filtered, listOf("Semua") + categories.distinct(), cat)
    }.flowOn(Dispatchers.Default)

    private val transientFlow = combine(
        pendingScannedProduct,
        scannerFeedback,
        unrecognizedBarcode,
        completedTransaction,
        statusMessage
    ) { pendingProd, feedback, missingCode, completedTx, msg ->
        TransientSnapshot(pendingProd, feedback, missingCode, completedTx, msg)
    }

    private val cartAndOrdersFlow = combine(
        cartMap,
        discountAmount,
        repository.allHeldOrders
    ) { cart, discount, heldOrders ->
        Triple(cart, discount, heldOrders)
    }

    val uiState: StateFlow<PosUiState> = combine(
        filterFlow,
        cartAndOrdersFlow,
        settingsRepo.settingsFlow,
        transientFlow
    ) { (filteredProducts, categories, cat), (cart, discount, heldOrders), settings, transient ->
        val entries = cart.values.toList()
        val qtyMap = entries.associate { it.product.id to it.quantity }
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
            selectedCategory = cat,
            cartItems = entries,
            cartQtyByProductId = qtyMap,
            heldOrders = heldOrders,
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
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = PosUiState()
        )

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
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
            mutable[product.id] = CartEntry(
                product = product,
                quantity = nextQty,
                itemDiscount = existing?.itemDiscount ?: 0L
            )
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

    fun updateCartItemDiscount(productId: Long, discountAmount: Long) {
        cartMap.update { current ->
            val mutable = current.toMutableMap()
            val existing = mutable[productId]
            if (existing != null) {
                mutable[productId] = existing.copy(itemDiscount = discountAmount.coerceAtLeast(0L))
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

    // Hold / Resume Pending Order
    fun holdCurrentCart(label: String) {
        val state = uiState.value
        if (state.cartItems.isEmpty()) return
        viewModelScope.launch {
            repository.holdCurrentCart(
                label = label,
                cartItems = state.cartItems,
                discountAmount = state.discountAmount,
                note = ""
            )
            clearCart()
            statusMessage.value = "Keranjang disimpan sementara (${label.ifBlank { "Antrean" }})."
        }
    }

    fun resumeHeldOrder(order: HeldOrderEntity) {
        viewModelScope.launch {
            val decoded = repository.decodeHeldOrderItems(order)
            if (decoded.isNotEmpty()) {
                cartMap.value = decoded.associateBy { it.product.id }
                discountAmount.value = order.discountAmount
                repository.deleteHeldOrder(order.id)
                statusMessage.value = "Antrean \"${order.label}\" dimuat kembali ke keranjang."
            } else {
                repository.deleteHeldOrder(order.id)
                statusMessage.value = "Data antrean tidak dapat dibaca."
            }
        }
    }

    fun deleteHeldOrder(orderId: Long) {
        viewModelScope.launch {
            repository.deleteHeldOrder(orderId)
            statusMessage.value = "Antrean tersimpan dihapus."
        }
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
        val effectiveUnit = if (product.wholesalePrice > 0 && product.wholesaleMinQty > 0 && safeQty >= product.wholesaleMinQty) {
            product.wholesalePrice
        } else product.price
        scannerFeedback.value = "+$safeQty ${product.name} (${FormatUtils.formatRupiah(effectiveUnit * safeQty)})"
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
        note: String,
        customerName: String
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
                note = note,
                customerName = customerName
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

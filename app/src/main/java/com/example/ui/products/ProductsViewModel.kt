package com.example.ui.products

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.importer.ColumnMapping
import com.example.data.importer.ParsedSpreadsheet
import com.example.data.importer.SpreadsheetExporter
import com.example.data.importer.SpreadsheetParser
import com.example.data.local.KasirDatabase
import com.example.data.local.ProductEntity
import com.example.data.local.StockMovementEntity
import com.example.data.preferences.StoreSettings
import com.example.data.preferences.StoreSettingsRepository
import com.example.data.repository.PosRepository
import com.example.printer.BluetoothPrinterManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class ProductsUiState(
    val products: List<ProductEntity> = emptyList(),
    val totalProductCount: Int = 0,
    val lowStockCount: Int = 0,
    val categories: List<String> = emptyList(),
    val stockMovements: List<StockMovementEntity> = emptyList(),
    val settings: StoreSettings = StoreSettings(),
    val searchQuery: String = "",
    val selectedCategory: String = "Semua",
    val lowStockOnly: Boolean = false,
    val pendingImportUri: Uri? = null,
    val parsedSpreadsheet: ParsedSpreadsheet? = null,
    val suggestedMapping: ColumnMapping = ColumnMapping(),
    val isBusy: Boolean = false,
    val statusMessage: String? = null
)

class ProductsViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = PosRepository(KasirDatabase.getInstance(application))
    private val settingsRepo = StoreSettingsRepository(application)

    private val searchQuery = MutableStateFlow("")
    private val selectedCategory = MutableStateFlow("Semua")
    private val lowStockOnly = MutableStateFlow(false)
    private val pendingImportUri = MutableStateFlow<Uri?>(null)
    private val parsedSpreadsheet = MutableStateFlow<ParsedSpreadsheet?>(null)
    private val suggestedMapping = MutableStateFlow(ColumnMapping())
    private val isBusy = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)

    private val filterFlow = combine(
        repository.allProducts,
        repository.allCategories,
        searchQuery,
        selectedCategory,
        lowStockOnly
    ) { allProducts, categories, query, cat, lowOnly ->
        val q = query.trim()
        val filtered = allProducts.filter { p ->
            val matchCat = cat == "Semua" || p.category.equals(cat, ignoreCase = true)
            val matchLow = !lowOnly || p.stock <= 5
            val matchQuery = q.isEmpty() ||
                p.name.contains(q, ignoreCase = true) ||
                p.barcode.contains(q, ignoreCase = true) ||
                p.category.contains(q, ignoreCase = true)
            matchCat && matchLow && matchQuery
        }
        ProductListSnapshot(
            filtered = filtered,
            totalCount = allProducts.size,
            lowStockCount = allProducts.count { it.stock <= 5 },
            categories = listOf("Semua") + categories.distinct(),
            query = query,
            selectedCat = cat,
            lowOnly = lowOnly
        )
    }.flowOn(Dispatchers.Default)

    private val importFlow = combine(
        pendingImportUri,
        parsedSpreadsheet,
        suggestedMapping,
        isBusy,
        statusMessage
    ) { uri, sheet, mapping, busy, msg ->
        ImportSnapshot(uri, sheet, mapping, busy, msg)
    }

    val uiState: StateFlow<ProductsUiState> = combine(
        filterFlow,
        importFlow,
        repository.recentStockMovements,
        settingsRepo.settingsFlow
    ) { listSnap, importSnap, movements, settings ->
        ProductsUiState(
            products = listSnap.filtered,
            totalProductCount = listSnap.totalCount,
            lowStockCount = listSnap.lowStockCount,
            categories = listSnap.categories,
            stockMovements = movements,
            settings = settings,
            searchQuery = listSnap.query,
            selectedCategory = listSnap.selectedCat,
            lowStockOnly = listSnap.lowOnly,
            pendingImportUri = importSnap.uri,
            parsedSpreadsheet = importSnap.sheet,
            suggestedMapping = importSnap.mapping,
            isBusy = importSnap.busy,
            statusMessage = importSnap.msg
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = ProductsUiState()
        )

    fun onSearchQueryChange(query: String) {
        searchQuery.value = query
    }

    fun onCategorySelected(category: String) {
        selectedCategory.value = category
    }

    fun toggleLowStockOnly() {
        lowStockOnly.value = !lowStockOnly.value
    }

    fun saveProduct(product: ProductEntity) {
        viewModelScope.launch {
            repository.saveProduct(product)
            statusMessage.value = "Barang \"${product.name}\" tersimpan."
        }
    }

    fun deleteProduct(product: ProductEntity) {
        viewModelScope.launch {
            repository.deleteProduct(product)
            statusMessage.value = "Barang \"${product.name}\" dihapus."
        }
    }

    fun adjustStock(product: ProductEntity, type: String, value: Int, note: String) {
        viewModelScope.launch {
            repository.adjustStock(product, type, value, note)
            statusMessage.value = "Stok \"${product.name}\" diperbarui."
        }
    }

    fun printBarcodeLabel(product: ProductEntity, copies: Int) {
        val currentSettings = uiState.value.settings
        if (currentSettings.printerAddress.isBlank()) {
            statusMessage.value = "Pilih printer Bluetooth di Pengaturan terlebih dahulu."
            return
        }
        viewModelScope.launch {
            val res = BluetoothPrinterManager.printBarcodeLabel(
                context = getApplication(),
                printerAddress = currentSettings.printerAddress,
                product = product,
                copies = copies,
                settings = currentSettings
            )
            res.onSuccess {
                statusMessage.value = "$copies label barcode \"${product.name}\" dicetak."
            }.onFailure { err ->
                statusMessage.value = err.localizedMessage ?: "Gagal mencetak label."
            }
        }
    }

    fun loadImportFile(uri: Uri, requestedTable: String? = null) {
        viewModelScope.launch {
            isBusy.value = true
            try {
                val parsed = withContext(Dispatchers.IO) {
                    SpreadsheetParser.parseUri(getApplication(), uri, requestedTable)
                }
                if (parsed.headers.isEmpty()) {
                    statusMessage.value = "File kosong atau tidak berisi data tabel."
                } else {
                    pendingImportUri.value = uri
                    parsedSpreadsheet.value = parsed
                    suggestedMapping.value = SpreadsheetParser.autoDetectMapping(parsed.headers)
                }
            } catch (e: Exception) {
                statusMessage.value = "Gagal membaca file: ${e.localizedMessage ?: "Format tidak dikenali"}"
            } finally {
                isBusy.value = false
            }
        }
    }

    fun switchSqliteTable(tableName: String) {
        val uri = pendingImportUri.value ?: return
        loadImportFile(uri, requestedTable = tableName)
    }

    fun confirmImport(mapping: ColumnMapping, updateExisting: Boolean) {
        val sheet = parsedSpreadsheet.value ?: return
        viewModelScope.launch {
            isBusy.value = true
            try {
                val products = withContext(Dispatchers.Default) {
                    SpreadsheetParser.convertToProducts(sheet, mapping)
                }
                val summary = repository.importProducts(products, updateExisting)
                parsedSpreadsheet.value = null
                pendingImportUri.value = null
                statusMessage.value =
                    "Impor selesai: ${summary.insertedCount} baru, ${summary.updatedCount} diperbarui, ${summary.skippedCount} dilewati."
            } catch (e: Exception) {
                statusMessage.value = "Gagal mengimpor data: ${e.localizedMessage}"
            } finally {
                isBusy.value = false
            }
        }
    }

    fun dismissImportDialog() {
        parsedSpreadsheet.value = null
        pendingImportUri.value = null
    }

    fun exportProductsToUri(uri: Uri) {
        viewModelScope.launch {
            isBusy.value = true
            try {
                val products = repository.getAllProductsOnce()
                withContext(Dispatchers.IO) {
                    SpreadsheetExporter.exportProductsToXlsx(getApplication(), uri, products)
                }
                statusMessage.value = if (products.isEmpty()) {
                    "Template Excel (.xlsx) berhasil diekspor."
                } else {
                    "${products.size} barang berhasil diekspor ke Excel (.xlsx)."
                }
            } catch (e: Exception) {
                statusMessage.value = "Gagal mengekspor Excel: ${e.localizedMessage}"
            } finally {
                isBusy.value = false
            }
        }
    }

    fun clearStatusMessage() {
        statusMessage.value = null
    }

    private data class ProductListSnapshot(
        val filtered: List<ProductEntity>,
        val totalCount: Int,
        val lowStockCount: Int,
        val categories: List<String>,
        val query: String,
        val selectedCat: String,
        val lowOnly: Boolean
    )

    private data class ImportSnapshot(
        val uri: Uri?,
        val sheet: ParsedSpreadsheet?,
        val mapping: ColumnMapping,
        val busy: Boolean,
        val msg: String?
    )
}

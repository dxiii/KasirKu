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
import com.example.ui.components.ProductListItem
import com.example.ui.components.toListItem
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class ProductsUiState(
    val products: List<ProductListItem> = emptyList(),
    val totalProductCount: Int = 0,
    val lowStockCount: Int = 0,
    val categories: List<String> = emptyList(),
    val stockMovements: List<StockMovementEntity> = emptyList(),
    val settings: StoreSettings = StoreSettings(),
    val selectedCategory: String = "Semua",
    val lowStockOnly: Boolean = false,
    val pendingImportUri: Uri? = null,
    val parsedSpreadsheet: ParsedSpreadsheet? = null,
    val suggestedMapping: ColumnMapping = ColumnMapping(),
    val isBusy: Boolean = false,
    val statusMessage: String? = null
)

@OptIn(FlowPreview::class)
class ProductsViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = PosRepository(KasirDatabase.getInstance(application))
    private val settingsRepo = StoreSettingsRepository(application)

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery

    private val selectedCategory = MutableStateFlow("Semua")
    private val lowStockOnly = MutableStateFlow(false)
    private val pendingImportUri = MutableStateFlow<Uri?>(null)
    private val parsedSpreadsheet = MutableStateFlow<ParsedSpreadsheet?>(null)
    private val suggestedMapping = MutableStateFlow(ColumnMapping())
    private val isBusy = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)

    private val productListItemsFlow = repository.allProducts
        .map { list ->
            val items = list.map { it.toListItem() }
            val lowCount = items.count { it.isLowStock }
            Triple(items, list.size, lowCount)
        }
        .flowOn(Dispatchers.Default)

    private val debouncedQueryFlow = _searchQuery
        .map { it.trim().lowercase() }
        .debounce(90L)
        .distinctUntilChanged()

    private val filterFlow = combine(
        productListItemsFlow,
        repository.allCategories,
        debouncedQueryFlow,
        selectedCategory,
        lowStockOnly
    ) { (allItems, totalCount, lowCount), categories, qLower, cat, lowOnly ->
        val catLower = cat.lowercase()
        val isAll = cat == "Semua"
        val filtered = if (isAll && !lowOnly && qLower.isEmpty()) {
            allItems
        } else {
            allItems.filter { p ->
                val matchCat = isAll || p.categoryLower == catLower
                val matchLow = !lowOnly || p.isLowStock
                val matchQuery = qLower.isEmpty() ||
                    p.nameLower.contains(qLower) ||
                    p.barcodeLower.contains(qLower) ||
                    p.categoryLower.contains(qLower)
                matchCat && matchLow && matchQuery
            }
        }
        ProductListSnapshot(
            filtered = filtered,
            totalCount = totalCount,
            lowStockCount = lowCount,
            categories = listOf("Semua") + categories.distinct(),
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
        _searchQuery.value = query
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
        val filtered: List<ProductListItem>,
        val totalCount: Int,
        val lowStockCount: Int,
        val categories: List<String>,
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

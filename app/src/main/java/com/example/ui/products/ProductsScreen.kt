package com.example.ui.products

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.data.local.ProductEntity
import com.example.printer.BluetoothPrinterManager
import com.example.ui.components.AdminPinVerifyDialog
import com.example.ui.components.ExcelImportDialog
import com.example.ui.components.ProductEditorDialog
import com.example.ui.components.ProductListItem
import com.example.ui.theme.JetBrainsMonoFontFamily

private val ProductCardShape = RoundedCornerShape(12.dp)
private val ProductBadgeShape = RoundedCornerShape(6.dp)

@Composable
fun ProductsScreen(
    viewModel: ProductsViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var editingProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var stockTargetProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showHistoryDialog by remember { mutableStateOf(false) }
    var productToDelete by remember { mutableStateOf<ProductEntity?>(null) }
    var pendingLabelPrint by remember { mutableStateOf<Pair<ProductEntity, Int>?>(null) }
    var pinProtectedAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    // Synchronous local state eliminates IME composing lag & scrambled characters on fast typing.
    var searchInput by rememberSaveable { mutableStateOf(viewModel.searchQuery.value) }

    LaunchedEffect(Unit) {
        if (searchInput != viewModel.searchQuery.value) {
            viewModel.onSearchQueryChange(searchInput)
        }
    }

    fun runWithOptionalPin(action: () -> Unit) {
        if (uiState.settings.adminPinEnabled && uiState.settings.adminPinHash.isNotBlank()) {
            pinProtectedAction = action
        } else {
            action()
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.loadImportFile(it) } }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        )
    ) { uri -> uri?.let { viewModel.exportProductsToUri(it) } }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val req = pendingLabelPrint
        pendingLabelPrint = null
        if (granted && req != null) {
            viewModel.printBarcodeLabel(req.first, req.second)
        }
    }

    LaunchedEffect(uiState.statusMessage) {
        uiState.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_product_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.add_product))
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Katalog Barang",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${uiState.totalProductCount} produk • ${uiState.lowStockCount} stok menipis",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { showHistoryDialog = true },
                    modifier = Modifier.testTag("stock_history_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.History,
                        contentDescription = "Riwayat stok",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = { importLauncher.launch(arrayOf("*/*")) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("import_excel_button")
                ) {
                    Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.import_excel), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                OutlinedButton(
                    onClick = {
                        val fileName = if (uiState.totalProductCount == 0) {
                            "Template_Barang_KasirKu.xlsx"
                        } else {
                            "Daftar_Barang_KasirKu.xlsx"
                        }
                        exportLauncher.launch(fileName)
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("export_excel_button")
                ) {
                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (uiState.totalProductCount == 0) "Template .xlsx" else "Ekspor .xlsx",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (uiState.isBusy) {
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = searchInput,
                onValueChange = { newText ->
                    searchInput = newText
                    viewModel.onSearchQueryChange(newText)
                },
                placeholder = { Text(stringResource(R.string.search_products_hint)) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchInput.isNotEmpty()) {
                        IconButton(onClick = {
                            searchInput = ""
                            viewModel.onSearchQueryChange("")
                        }) {
                            Icon(Icons.Filled.Clear, contentDescription = "Hapus")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("products_search_input")
            )

            Spacer(modifier = Modifier.height(8.dp))

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                item(key = "low_stock_chip") {
                    FilterChip(
                        selected = uiState.lowStockOnly,
                        onClick = viewModel::toggleLowStockOnly,
                        label = { Text("Stok Menipis (${uiState.lowStockCount})") }
                    )
                }
                items(items = uiState.categories, key = { it }) { cat ->
                    FilterChip(
                        selected = uiState.selectedCategory == cat,
                        onClick = { viewModel.onCategorySelected(cat) },
                        label = { Text(cat) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (uiState.products.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.size(68.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Outlined.Inventory2,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = if (uiState.totalProductCount == 0) {
                            "Database Barang Kosong"
                        } else {
                            "Tidak Ada Produk yang Cocok"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Anda dapat mengimpor file Excel (.xlsx / .xls / .csv) atau file database SQLite (.db) dari PC, atau tekan tombol + untuk menambah manual.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 84.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(
                        items = uiState.products,
                        key = { it.id },
                        contentType = { "product_card" }
                    ) { item ->
                        ProductManageCard(
                            item = item,
                            onAdjustStock = { stockTargetProduct = item.entity },
                            onEdit = { runWithOptionalPin { editingProduct = item.entity } },
                            onDelete = { runWithOptionalPin { productToDelete = item.entity } }
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        ProductEditorDialog(
            onSave = { product ->
                viewModel.saveProduct(product)
                showCreateDialog = false
            },
            onDismiss = { showCreateDialog = false }
        )
    }

    editingProduct?.let { prod ->
        ProductEditorDialog(
            initialProduct = prod,
            onSave = { updated ->
                viewModel.saveProduct(updated)
                editingProduct = null
            },
            onDismiss = { editingProduct = null }
        )
    }

    stockTargetProduct?.let { prod ->
        StockAdjustDialog(
            product = prod,
            onApply = { type, qty, note ->
                viewModel.adjustStock(prod, type, qty, note)
                stockTargetProduct = null
            },
            onPrintLabel = { copies ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    !BluetoothPrinterManager.hasBluetoothPermission(context)
                ) {
                    pendingLabelPrint = prod to copies
                    btPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                } else {
                    viewModel.printBarcodeLabel(prod, copies)
                }
            },
            onDismiss = { stockTargetProduct = null }
        )
    }

    if (showHistoryDialog) {
        StockMovementsHistoryDialog(
            movements = uiState.stockMovements,
            onDismiss = { showHistoryDialog = false }
        )
    }

    productToDelete?.let { prod ->
        AlertDialog(
            onDismissRequest = { productToDelete = null },
            title = { Text("Hapus Barang?") },
            text = { Text("Hapus \"${prod.name}\" dari katalog offline?") },
            confirmButton = {
                Button(onClick = {
                    viewModel.deleteProduct(prod)
                    productToDelete = null
                }) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { productToDelete = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    pinProtectedAction?.let { action ->
        AdminPinVerifyDialog(
            storedHash = uiState.settings.adminPinHash,
            onVerified = {
                pinProtectedAction = null
                action()
            },
            onDismiss = { pinProtectedAction = null }
        )
    }

    uiState.parsedSpreadsheet?.let { sheet ->
        ExcelImportDialog(
            spreadsheet = sheet,
            initialMapping = uiState.suggestedMapping,
            onSelectSqliteTable = viewModel::switchSqliteTable,
            onConfirmImport = viewModel::confirmImport,
            onDismiss = viewModel::dismissImportDialog
        )
    }
}

@Composable
private fun ProductManageCard(
    item: ProductListItem,
    onAdjustStock: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = MaterialTheme.colorScheme

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface, ProductCardShape)
            .border(1.dp, colors.outlineVariant, ProductCardShape)
            .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (item.hasWholesale) {
                    Box(
                        modifier = Modifier
                            .background(colors.tertiaryContainer, ProductBadgeShape)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = item.wholesaleBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onTertiaryContainer,
                            maxLines = 1
                        )
                    }
                }
            }

            if (item.barcode.isNotEmpty()) {
                Text(
                    text = item.barcode,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.priceText,
                    style = MaterialTheme.typography.titleSmall,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = colors.primary,
                    maxLines = 1
                )
                Text(
                    text = item.stockText,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (item.isLowStock) FontWeight.SemiBold else FontWeight.Normal,
                    color = when {
                        item.isOutOfStock -> colors.error
                        item.isLowStock -> colors.tertiary
                        else -> colors.onSurfaceVariant
                    },
                    maxLines = 1
                )
            }
        }

        IconButton(onClick = onAdjustStock) {
            Icon(
                imageVector = Icons.Filled.Inventory,
                contentDescription = "Atur stok & cetak label",
                tint = colors.primary,
                modifier = Modifier.size(20.dp)
            )
        }
        IconButton(onClick = onEdit) {
            Icon(
                imageVector = Icons.Filled.Edit,
                contentDescription = "Ubah ${item.name}",
                modifier = Modifier.size(20.dp)
            )
        }
        IconButton(onClick = onDelete) {
            Icon(
                imageVector = Icons.Filled.DeleteOutline,
                contentDescription = "Hapus ${item.name}",
                tint = colors.error,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

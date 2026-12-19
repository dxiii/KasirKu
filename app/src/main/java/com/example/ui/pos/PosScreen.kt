package com.example.ui.pos

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.PauseCircleOutline
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.components.ProductEditorDialog
import com.example.ui.components.ProductListItem
import com.example.ui.components.ReceiptPreviewDialog
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.util.FormatUtils

private val PosCardShape = RoundedCornerShape(12.dp)
private val PosBadgeShape = RoundedCornerShape(6.dp)
private val PosQtyBadgeShape = RoundedCornerShape(999.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PosScreen(
    onNavigateToProducts: () -> Unit,
    onNavigateToSettings: () -> Unit,
    viewModel: PosViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var showScanner by remember { mutableStateOf(false) }
    var showCompactCartSheet by remember { mutableStateOf(false) }
    var showPaymentDialog by remember { mutableStateOf(false) }
    var showHeldOrdersDialog by remember { mutableStateOf(false) }
    var quickCreateBarcode by remember { mutableStateOf<String?>(null) }
    // Synchronous local state ensures zero-latency IME composing spans and prevents scrambled text.
    var searchInput by rememberSaveable { mutableStateOf(viewModel.searchQuery.value) }

    LaunchedEffect(Unit) {
        if (searchInput != viewModel.searchQuery.value) {
            viewModel.onSearchQueryChange(searchInput)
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
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val isWideScreen = maxWidth >= 720.dp
            val gridColumns = if (maxWidth >= 1000.dp) 3 else 2

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(if (isWideScreen) 0.62f else 1f)
                        .fillMaxHeight()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = uiState.settings.storeName,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Kasir Offline v1.1.1 • 120Hz",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (uiState.heldOrders.isNotEmpty()) {
                            IconButton(
                                onClick = { showHeldOrdersDialog = true },
                                modifier = Modifier.testTag("open_held_orders_button")
                            ) {
                                BadgedBox(
                                    badge = {
                                        Badge { Text(uiState.heldOrders.size.toString()) }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PauseCircleOutline,
                                        contentDescription = "Antrean tersimpan",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                        }

                        Button(
                            onClick = {
                                viewModel.clearScannerFeedback()
                                showScanner = true
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("pos_scan_barcode_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.QrCodeScanner,
                                contentDescription = stringResource(R.string.scan_barcode),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Scan")
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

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
                                    Icon(Icons.Filled.Clear, contentDescription = "Hapus pencarian")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pos_search_input")
                    )

                    if (uiState.categories.size > 1) {
                        Spacer(modifier = Modifier.height(8.dp))
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(vertical = 2.dp)
                        ) {
                            items(
                                items = uiState.categories,
                                key = { it }
                            ) { cat ->
                                FilterChip(
                                    selected = uiState.selectedCategory == cat,
                                    onClick = { viewModel.onCategorySelected(cat) },
                                    label = { Text(cat) }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Box(modifier = Modifier.weight(1f)) {
                        if (uiState.products.isEmpty()) {
                            PosEmptyCatalogState(
                                hasSearchQuery = searchInput.isNotBlank() || uiState.selectedCategory != "Semua",
                                onClearFilter = {
                                    searchInput = ""
                                    viewModel.onSearchQueryChange("")
                                    viewModel.onCategorySelected("Semua")
                                },
                                onOpenProducts = onNavigateToProducts,
                                onOpenScanner = { showScanner = true }
                            )
                        } else {
                            val onAddProduct = remember(viewModel) {
                                { entity: ProductEntity -> viewModel.addProductToCart(entity) }
                            }
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(gridColumns),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(
                                    bottom = if (!isWideScreen && uiState.totalItemCount > 0) 88.dp else 16.dp
                                ),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                    items = uiState.products,
                                    key = { it.id },
                                    contentType = { "pos_product" }
                                ) { item ->
                                    val qtyInCart = uiState.cartQtyByProductId[item.id] ?: 0
                                    PosProductCard(
                                        item = item,
                                        qtyInCart = qtyInCart,
                                        onClick = { onAddProduct(item.entity) }
                                    )
                                }
                            }
                        }

                        if (!isWideScreen) {
                            this@Column.AnimatedVisibility(
                                visible = uiState.totalItemCount > 0,
                                enter = fadeIn(tween(150)) + slideInVertically(tween(180)) { it / 2 },
                                exit = fadeOut(tween(120)) + slideOutVertically(tween(150)) { it / 2 },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 8.dp)
                            ) {
                                Surface(
                                    onClick = { showCompactCartSheet = true },
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                    shadowElevation = 4.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("compact_cart_summary_bar")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 14.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.2f),
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Filled.ShoppingBag,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onPrimary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column {
                                                Text(
                                                    text = "${uiState.totalItemCount} barang di keranjang",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = MaterialTheme.colorScheme.onPrimary
                                                )
                                                Text(
                                                    text = "Tap untuk lihat & bayar",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                                                )
                                            }
                                        }
                                        Text(
                                            text = FormatUtils.formatRupiah(uiState.totalAmount),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (isWideScreen) {
                    CartPanelContent(
                        uiState = uiState,
                        onUpdateQty = viewModel::updateCartQuantity,
                        onUpdateItemDiscount = viewModel::updateCartItemDiscount,
                        onHoldCart = viewModel::holdCurrentCart,
                        onClearCart = viewModel::clearCart,
                        onOpenPayment = { showPaymentDialog = true },
                        modifier = Modifier
                            .weight(0.38f)
                            .fillMaxHeight()
                    )
                }
            }
        }
    }

    if (showCompactCartSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showCompactCartSheet = false },
            sheetState = sheetState
        ) {
            CartPanelContent(
                uiState = uiState,
                onUpdateQty = viewModel::updateCartQuantity,
                onUpdateItemDiscount = viewModel::updateCartItemDiscount,
                onHoldCart = { label ->
                    viewModel.holdCurrentCart(label)
                    showCompactCartSheet = false
                },
                onClearCart = {
                    viewModel.clearCart()
                    showCompactCartSheet = false
                },
                onOpenPayment = {
                    showCompactCartSheet = false
                    showPaymentDialog = true
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showHeldOrdersDialog) {
        HeldOrdersDialog(
            orders = uiState.heldOrders,
            onResume = { order ->
                viewModel.resumeHeldOrder(order)
                showHeldOrdersDialog = false
            },
            onDelete = viewModel::deleteHeldOrder,
            onDismiss = { showHeldOrdersDialog = false }
        )
    }

    if (showPaymentDialog) {
        PaymentCheckoutDialog(
            uiState = uiState,
            onDiscountChange = viewModel::setDiscount,
            onConfirmPayment = { paid, method, note, customer ->
                showPaymentDialog = false
                viewModel.checkout(paid, method, note, customer)
            },
            onDismiss = { showPaymentDialog = false }
        )
    }

    if (showScanner) {
        val existingQtyInCart = uiState.pendingScannedProduct?.let { pending ->
            uiState.cartQtyByProductId[pending.id] ?: 0
        } ?: 0

        BarcodeScannerDialog(
            allowContinuousMode = true,
            lastFeedbackMessage = uiState.scannerFeedback,
            pendingProduct = uiState.pendingScannedProduct,
            existingQtyInCart = existingQtyInCart,
            isScanningPaused = uiState.pendingScannedProduct != null ||
                uiState.unrecognizedBarcode != null ||
                quickCreateBarcode != null,
            onBarcodesDetected = { codes, fromManualInput ->
                viewModel.handleBarcodesDetected(codes, fromManualInput)
            },
            onConfirmPendingProduct = { qty ->
                viewModel.confirmPendingScannedProduct(qty)
            },
            onCancelPendingProduct = {
                viewModel.cancelPendingScannedProduct()
            },
            onDismiss = {
                showScanner = false
                viewModel.clearScannerFeedback()
            }
        )
    }

    uiState.unrecognizedBarcode?.let { missingCode ->
        AlertDialog(
            onDismissRequest = viewModel::dismissUnrecognizedBarcode,
            title = { Text("Barcode Belum Terdaftar") },
            text = {
                Text("Kode \"$missingCode\" belum ada di database barang. Ingin menambahkannya sekarang?")
            },
            confirmButton = {
                Button(onClick = {
                    showScanner = false
                    viewModel.dismissUnrecognizedBarcode()
                    quickCreateBarcode = missingCode
                }) {
                    Text("Tambah Barang")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissUnrecognizedBarcode) {
                    Text("Tutup")
                }
            }
        )
    }

    quickCreateBarcode?.let { code ->
        ProductEditorDialog(
            prefilledBarcode = code,
            onSave = { product ->
                viewModel.saveQuickProductAndAddToCart(product)
                quickCreateBarcode = null
            },
            onDismiss = { quickCreateBarcode = null }
        )
    }

    uiState.completedTransaction?.let { txWithItems ->
        ReceiptPreviewDialog(
            transactionWithItems = txWithItems,
            settings = uiState.settings,
            onOpenPrinterSettings = {
                viewModel.dismissCompletedTransaction()
                onNavigateToSettings()
            },
            onDismiss = viewModel::dismissCompletedTransaction
        )
    }
}

@Composable
private fun PosProductCard(
    item: ProductListItem,
    qtyInCart: Int,
    onClick: () -> Unit
) {
    val isSelected = qtyInCart > 0
    val colors = MaterialTheme.colorScheme
    val cardColor = if (isSelected) colors.primaryContainer.copy(alpha = 0.35f) else colors.surface
    val borderColor = if (isSelected) colors.primary else colors.outlineVariant
    val borderWidth = if (isSelected) 1.5.dp else 1.dp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(PosCardShape)
            .background(cardColor)
            .border(width = borderWidth, color = borderColor, shape = PosCardShape)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f, fill = false)
            ) {
                Box(
                    modifier = Modifier
                        .background(colors.surfaceVariant, PosBadgeShape)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = item.category,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (item.hasWholesale) {
                    Box(
                        modifier = Modifier
                            .background(colors.tertiaryContainer, PosBadgeShape)
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "Grosir",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onTertiaryContainer
                        )
                    }
                }
            }

            if (isSelected) {
                Box(
                    modifier = Modifier
                        .background(colors.primary, PosQtyBadgeShape)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "${qtyInCart}x",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onPrimary
                    )
                }
            }
        }

        Text(
            text = item.name,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            minLines = 2
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Column(modifier = Modifier.weight(1f)) {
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
                    color = if (item.isLowStock) colors.tertiary else colors.onSurfaceVariant,
                    maxLines = 1
                )
            }

            Box(
                modifier = Modifier
                    .size(28.dp)
                    .background(
                        color = colors.primary.copy(alpha = 0.12f),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun PosEmptyCatalogState(
    hasSearchQuery: Boolean,
    onClearFilter: () -> Unit,
    onOpenProducts: () -> Unit,
    onOpenScanner: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
            modifier = Modifier.size(72.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.Inventory2,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = if (hasSearchQuery) "Barang Tidak Ditemukan" else stringResource(R.string.pos_empty_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (hasSearchQuery) {
                "Coba kata kunci lain atau scan barcode langsung menggunakan kamera."
            } else {
                stringResource(R.string.pos_empty_subtitle)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))
        if (hasSearchQuery) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onClearFilter) {
                    Text("Reset Filter")
                }
                Button(onClick = onOpenScanner) {
                    Text("Scan Barcode")
                }
            }
        } else {
            FilledTonalButton(
                onClick = onOpenProducts,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("empty_go_to_products_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.UploadFile,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Impor Excel / Tambah Barang")
            }
        }
    }
}

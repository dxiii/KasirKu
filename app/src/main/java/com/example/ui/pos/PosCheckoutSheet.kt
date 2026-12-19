package com.example.ui.pos

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PauseCircleOutline
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.Discount
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.local.HeldOrderEntity
import com.example.data.repository.CartEntry
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.util.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun CartPanelContent(
    uiState: PosUiState,
    onUpdateQty: (Long, Int) -> Unit,
    onUpdateItemDiscount: (Long, Long) -> Unit,
    onHoldCart: (String) -> Unit,
    onClearCart: () -> Unit,
    onOpenPayment: () -> Unit,
    modifier: Modifier = Modifier
) {
    var discountTarget by remember { mutableStateOf<CartEntry?>(null) }
    var showHoldDialog by remember { mutableStateOf(false) }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.cart_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${uiState.totalItemCount} item",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (uiState.cartItems.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = { showHoldDialog = true },
                            modifier = Modifier.testTag("hold_cart_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PauseCircleOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Tahan")
                        }
                        IconButton(
                            onClick = onClearCart,
                            modifier = Modifier.testTag("clear_cart_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = stringResource(R.string.clear_cart),
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (uiState.cartItems.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .padding(vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = stringResource(R.string.cart_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        items = uiState.cartItems,
                        key = { it.product.id },
                        contentType = { "cart_item" }
                    ) { entry ->
                        CartItemRow(
                            entry = entry,
                            onIncrement = { onUpdateQty(entry.product.id, entry.quantity + 1) },
                            onDecrement = { onUpdateQty(entry.product.id, entry.quantity - 1) },
                            onOpenItemDiscount = { discountTarget = entry }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(10.dp))

            SummaryLine("Subtotal", FormatUtils.formatRupiah(uiState.subtotal))
            if (uiState.taxAmount > 0L) {
                SummaryLine(
                    "PPN (${uiState.settings.taxPercent}%)",
                    FormatUtils.formatRupiah(uiState.taxAmount)
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Total",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = FormatUtils.formatRupiah(uiState.totalAmount),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = onOpenPayment,
                enabled = uiState.cartItems.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("checkout_button")
            ) {
                Text(
                    text = "${stringResource(R.string.checkout_action)} • ${FormatUtils.formatRupiah(uiState.totalAmount)}",
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }

    discountTarget?.let { entry ->
        ItemDiscountDialog(
            entry = entry,
            onApply = { disc ->
                onUpdateItemDiscount(entry.product.id, disc)
                discountTarget = null
            },
            onDismiss = { discountTarget = null }
        )
    }

    if (showHoldDialog) {
        var labelText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showHoldDialog = false },
            title = { Text("Tahan Pesanan (Hold)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Simpan keranjang sementara supaya bisa melayani pelanggan berikutnya.")
                    OutlinedTextField(
                        value = labelText,
                        onValueChange = { labelText = it },
                        label = { Text("Nama Pelanggan / Catatan (Opsional)") },
                        placeholder = { Text("mis. Meja 2 / Pak Budi") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onHoldCart(labelText)
                    showHoldDialog = false
                }) {
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showHoldDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
fun CartItemRow(
    entry: CartEntry,
    onIncrement: () -> Unit,
    onDecrement: () -> Unit,
    onOpenItemDiscount: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = entry.product.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (entry.isWholesaleActive) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer
                        ) {
                            Text(
                                text = "Grosir",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${FormatUtils.formatRupiah(entry.effectiveUnitPrice)} / ${entry.product.unit}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (entry.safeItemDiscount > 0L) {
                        Text(
                            text = "Disc -${FormatUtils.formatRupiah(entry.safeItemDiscount)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
            }

            IconButton(onClick = onOpenItemDiscount) {
                Icon(
                    imageVector = Icons.Outlined.Discount,
                    contentDescription = "Diskon item",
                    tint = if (entry.safeItemDiscount > 0L) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDecrement) {
                    Icon(
                        imageVector = Icons.Filled.Remove,
                        contentDescription = "Kurangi jumlah",
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = entry.quantity.toString(),
                    style = MaterialTheme.typography.titleSmall,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onIncrement) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "Tambah jumlah",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Text(
                text = FormatUtils.formatRupiah(entry.subtotal),
                style = MaterialTheme.typography.labelLarge,
                fontFamily = JetBrainsMonoFontFamily,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun ItemDiscountDialog(
    entry: CartEntry,
    onApply: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    var modePercent by remember { mutableStateOf(false) }
    var valueText by remember {
        mutableStateOf(entry.itemDiscount.takeIf { it > 0L }?.toString().orEmpty())
    }

    val rawVal = valueText.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val computedDiscount = if (modePercent) {
        (entry.grossSubtotal * rawVal.coerceIn(0L, 100L)) / 100L
    } else {
        rawVal.coerceIn(0L, entry.grossSubtotal)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Diskon: ${entry.product.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Subtotal item: ${FormatUtils.formatRupiah(entry.grossSubtotal)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !modePercent,
                        onClick = {
                            modePercent = false
                            valueText = ""
                        },
                        label = { Text("Nominal (Rp)") }
                    )
                    FilterChip(
                        selected = modePercent,
                        onClick = {
                            modePercent = true
                            valueText = ""
                        },
                        label = { Text("Persen (%)") }
                    )
                }
                OutlinedTextField(
                    value = valueText,
                    onValueChange = { v -> valueText = v.filter { it.isDigit() } },
                    label = { Text(if (modePercent) "Persentase (%)" else "Potongan (Rp)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Total potongan: -${FormatUtils.formatRupiah(computedDiscount)}",
                    style = MaterialTheme.typography.labelLarge,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        confirmButton = {
            Button(onClick = { onApply(computedDiscount) }) {
                Text("Terapkan")
            }
        },
        dismissButton = {
            Row {
                if (entry.itemDiscount > 0L) {
                    TextButton(onClick = { onApply(0L) }) {
                        Text("Hapus")
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Batal")
                }
            }
        }
    )
}

@Composable
fun HeldOrdersDialog(
    orders: List<HeldOrderEntity>,
    onResume: (HeldOrderEntity) -> Unit,
    onDelete: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Antrean Tersimpan (${orders.size})",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                if (orders.isEmpty()) {
                    Text(
                        text = "Belum ada pesanan yang ditahan.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(orders, key = { it.id }) { order ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                color = MaterialTheme.colorScheme.background,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = order.label,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${FormatUtils.formatTimeOnly(order.createdAt)} • ${order.itemCount} item • ${FormatUtils.formatRupiah(order.totalAmount)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { onDelete(order.id) }) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = "Hapus antrean",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                    OutlinedButton(onClick = { onResume(order) }) {
                                        Text("Muat")
                                    }
                                }
                            }
                        }
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("Tutup")
                }
            }
        }
    }
}

@Composable
private fun SummaryLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = JetBrainsMonoFontFamily,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PaymentCheckoutDialog(
    uiState: PosUiState,
    onDiscountChange: (Long) -> Unit,
    onConfirmPayment: (paidAmount: Long, paymentMethod: String, note: String, customerName: String) -> Unit,
    onDismiss: () -> Unit
) {
    var paymentMethod by remember { mutableStateOf("TUNAI") }
    var discountText by remember {
        mutableStateOf(uiState.discountAmount.takeIf { it > 0 }?.toString().orEmpty())
    }
    var paidText by remember(uiState.totalAmount) {
        mutableStateOf(uiState.totalAmount.toString())
    }
    var noteText by remember { mutableStateOf("") }
    var customerName by remember { mutableStateOf("") }
    var zoomQris by remember { mutableStateOf(false) }

    val qrisBitmap by produceState<ImageBitmap?>(initialValue = null, uiState.settings.qrisImagePath) {
        val path = uiState.settings.qrisImagePath
        value = if (path.isNotBlank()) {
            withContext(Dispatchers.IO) {
                val file = File(path)
                if (file.exists()) {
                    BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
                } else null
            }
        } else null
    }

    val totalAmount = uiState.totalAmount
    val paidAmount = if (paymentMethod == "TUNAI") {
        paidText.filter { it.isDigit() }.toLongOrNull() ?: 0L
    } else if (paymentMethod == "KASBON") {
        0L
    } else {
        totalAmount
    }
    val changeAmount = (paidAmount - totalAmount).coerceAtLeast(0L)
    val canComplete = uiState.cartItems.isNotEmpty() && when (paymentMethod) {
        "TUNAI" -> paidAmount >= totalAmount
        "KASBON" -> customerName.isNotBlank()
        else -> true
    }

    val quickAmounts = remember(totalAmount) {
        listOf(totalAmount, 10000L, 20000L, 50000L, 100000L).distinct().sorted()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.payment_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SummaryLine("Subtotal (${uiState.totalItemCount} item)", FormatUtils.formatRupiah(uiState.subtotal))
                        if (uiState.discountAmount > 0L) {
                            SummaryLine("Diskon", "-${FormatUtils.formatRupiah(uiState.discountAmount)}")
                        }
                        if (uiState.taxAmount > 0L) {
                            SummaryLine("PPN (${uiState.settings.taxPercent}%)", FormatUtils.formatRupiah(uiState.taxAmount))
                        }
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 4.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Total Tagihan",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = FormatUtils.formatRupiah(totalAmount),
                                style = MaterialTheme.typography.headlineSmall,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.payment_method),
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("TUNAI", "QRIS", "TRANSFER", "DEBIT", "KASBON").forEach { method ->
                        FilterChip(
                            selected = paymentMethod == method,
                            onClick = { paymentMethod = method },
                            leadingIcon = if (paymentMethod == method) {
                                {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else null,
                            label = { Text(method) }
                        )
                    }
                }

                // Store QRIS Image Display
                if (paymentMethod == "QRIS") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        color = MaterialTheme.colorScheme.background,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (qrisBitmap != null) {
                                Text(
                                    text = "Scan QRIS Toko (Tap gambar untuk perbesar)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Image(
                                    bitmap = qrisBitmap!!,
                                    contentDescription = "Kode QRIS Toko",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(210.dp)
                                        .clickable { zoomQris = true }
                                )
                            } else {
                                Text(
                                    text = "Gambar QRIS belum diunggah. Tambahkan di tab Pengaturan → QRIS Toko agar pelanggan bisa langsung scan.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (paymentMethod == "KASBON") {
                    OutlinedTextField(
                        value = customerName,
                        onValueChange = { customerName = it },
                        label = { Text("Nama Pelanggan (Wajib untuk Kasbon) *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = discountText,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }
                        discountText = digits
                        onDiscountChange(digits.toLongOrNull() ?: 0L)
                    },
                    label = { Text("Diskon Transaksi (Rp)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )

                if (paymentMethod == "TUNAI") {
                    OutlinedTextField(
                        value = paidText,
                        onValueChange = { raw -> paidText = raw.filter { it.isDigit() } },
                        label = { Text(stringResource(R.string.cash_received) + " (Rp)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cash_received_input")
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        quickAmounts.forEach { amt ->
                            SuggestionChip(
                                onClick = { paidText = amt.toString() },
                                label = {
                                    Text(
                                        text = if (amt == totalAmount) "Uang Pas" else FormatUtils.formatRupiah(amt),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.change_due),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = if (paidAmount < totalAmount) {
                                    "Kurang ${FormatUtils.formatRupiah(totalAmount - paidAmount)}"
                                } else {
                                    FormatUtils.formatRupiah(changeAmount)
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = if (paidAmount < totalAmount) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Catatan Struk (Opsional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text(stringResource(R.string.cancel))
                    }
                    Button(
                        onClick = { onConfirmPayment(paidAmount, paymentMethod, noteText, customerName) },
                        enabled = canComplete,
                        modifier = Modifier
                            .weight(1.4f)
                            .height(48.dp)
                            .testTag("complete_sale_button")
                    ) {
                        Text(if (paymentMethod == "KASBON") "Simpan Kasbon" else stringResource(R.string.complete_sale))
                    }
                }
            }
        }
    }

    if (zoomQris && qrisBitmap != null) {
        Dialog(onDismissRequest = { zoomQris = false }) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = FormatUtils.formatRupiah(totalAmount),
                        style = MaterialTheme.typography.headlineSmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Image(
                        bitmap = qrisBitmap!!,
                        contentDescription = "QRIS Toko Diperbesar",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp)
                    )
                    TextButton(onClick = { zoomQris = false }) {
                        Text("Tutup")
                    }
                }
            }
        }
    }
}

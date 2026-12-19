package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.local.ProductEntity

@Composable
fun ProductEditorDialog(
    initialProduct: ProductEntity? = null,
    prefilledBarcode: String = "",
    onSave: (ProductEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var barcode by remember(initialProduct, prefilledBarcode) {
        mutableStateOf(initialProduct?.barcode ?: prefilledBarcode)
    }
    var name by remember(initialProduct) { mutableStateOf(initialProduct?.name.orEmpty()) }
    var category by remember(initialProduct) { mutableStateOf(initialProduct?.category ?: "Umum") }
    var priceText by remember(initialProduct) {
        mutableStateOf(initialProduct?.price?.takeIf { it > 0 }?.toString().orEmpty())
    }
    var costText by remember(initialProduct) {
        mutableStateOf(initialProduct?.costPrice?.takeIf { it > 0 }?.toString().orEmpty())
    }
    var wholesalePriceText by remember(initialProduct) {
        mutableStateOf(initialProduct?.wholesalePrice?.takeIf { it > 0 }?.toString().orEmpty())
    }
    var wholesaleMinText by remember(initialProduct) {
        mutableStateOf(initialProduct?.wholesaleMinQty?.takeIf { it > 0 }?.toString().orEmpty())
    }
    var stockText by remember(initialProduct) {
        mutableStateOf(initialProduct?.stock?.toString() ?: "10")
    }
    var unit by remember(initialProduct) { mutableStateOf(initialProduct?.unit ?: "pcs") }
    var showScanner by remember { mutableStateOf(false) }

    val parsedPrice = priceText.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val isValid = name.isNotBlank() && parsedPrice > 0L

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (initialProduct == null) "Tambah Barang" else "Ubah Barang",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                OutlinedTextField(
                    value = barcode,
                    onValueChange = { barcode = it },
                    label = { Text("Barcode / QR (Opsional)") },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(
                            onClick = { showScanner = true },
                            modifier = Modifier.testTag("product_form_scan_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.QrCodeScanner,
                                contentDescription = "Scan Barcode"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("product_barcode_input")
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Barang *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("product_name_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { v -> priceText = v.filter { it.isDigit() } },
                        label = { Text("Harga Jual (Rp) *") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("product_price_input")
                    )
                    OutlinedTextField(
                        value = costText,
                        onValueChange = { v -> costText = v.filter { it.isDigit() } },
                        label = { Text("Harga Modal") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = "Harga Grosir (Opsional)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = wholesalePriceText,
                        onValueChange = { v -> wholesalePriceText = v.filter { it.isDigit() } },
                        label = { Text("Harga Grosir") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = wholesaleMinText,
                        onValueChange = { v -> wholesaleMinText = v.filter { it.isDigit() } },
                        label = { Text("Min. Qty") },
                        placeholder = { Text("mis. 6") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = stockText,
                        onValueChange = { v -> stockText = v.filter { it.isDigit() } },
                        label = { Text("Stok") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = unit,
                        onValueChange = { unit = it },
                        label = { Text("Satuan") },
                        placeholder = { Text("pcs") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Kategori") },
                    placeholder = { Text("Makanan / Minuman / Umum") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(6.dp))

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
                        Text("Batal")
                    }
                    Button(
                        onClick = {
                            onSave(
                                ProductEntity(
                                    id = initialProduct?.id ?: 0L,
                                    barcode = barcode.trim(),
                                    name = name.trim(),
                                    category = category.trim().ifBlank { "Umum" },
                                    price = parsedPrice,
                                    costPrice = costText.filter { it.isDigit() }.toLongOrNull() ?: 0L,
                                    stock = stockText.filter { it.isDigit() }.toIntOrNull() ?: 0,
                                    unit = unit.trim().ifBlank { "pcs" },
                                    wholesalePrice = wholesalePriceText.filter { it.isDigit() }.toLongOrNull() ?: 0L,
                                    wholesaleMinQty = wholesaleMinText.filter { it.isDigit() }.toIntOrNull() ?: 0
                                )
                            )
                        },
                        enabled = isValid,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("save_product_button")
                    ) {
                        Text("Simpan")
                    }
                }
            }
        }
    }

    if (showScanner) {
        BarcodeScannerDialog(
            allowContinuousMode = false,
            onBarcodeScanned = { code, _ ->
                barcode = code
                showScanner = false
            },
            onDismiss = { showScanner = false }
        )
    }
}

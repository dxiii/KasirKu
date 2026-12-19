package com.example.ui.products

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.local.ProductEntity
import com.example.data.local.StockMovementEntity
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.util.FormatUtils

@Composable
fun StockAdjustDialog(
    product: ProductEntity,
    onApply: (type: String, value: Int, note: String) -> Unit,
    onPrintLabel: (copies: Int) -> Unit,
    onDismiss: () -> Unit
) {
    var mode by remember { mutableStateOf(StockMovementEntity.TYPE_IN) }
    var qtyText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }
    var labelCopies by remember { mutableIntStateOf(1) }

    val parsedQty = qtyText.filter { it.isDigit() }.toIntOrNull()
    val previewAfter = when (mode) {
        StockMovementEntity.TYPE_IN -> product.stock + (parsedQty ?: 0)
        StockMovementEntity.TYPE_OUT -> (product.stock - (parsedQty ?: 0)).coerceAtLeast(0)
        StockMovementEntity.TYPE_OPNAME -> parsedQty ?: product.stock
        else -> product.stock
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = "Atur Stok & Label",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${product.name} • Stok sekarang: ${product.stock} ${product.unit}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = mode == StockMovementEntity.TYPE_IN,
                        onClick = { mode = StockMovementEntity.TYPE_IN },
                        label = { Text("Masuk") }
                    )
                    FilterChip(
                        selected = mode == StockMovementEntity.TYPE_OUT,
                        onClick = { mode = StockMovementEntity.TYPE_OUT },
                        label = { Text("Keluar") }
                    )
                    FilterChip(
                        selected = mode == StockMovementEntity.TYPE_OPNAME,
                        onClick = { mode = StockMovementEntity.TYPE_OPNAME },
                        label = { Text("Opname") }
                    )
                }

                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { raw -> qtyText = raw.filter { it.isDigit() } },
                    label = {
                        Text(
                            when (mode) {
                                StockMovementEntity.TYPE_OPNAME -> "Stok Fisik Sebenarnya (${product.unit})"
                                StockMovementEntity.TYPE_OUT -> "Jumlah Keluar (${product.unit})"
                                else -> "Jumlah Masuk (${product.unit})"
                            }
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Stok setelah disimpan: $previewAfter ${product.unit}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )

                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Catatan (Opsional)") },
                    placeholder = { Text("mis. Restok supplier / rusak") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Quick thermal barcode label print section
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { if (labelCopies > 1) labelCopies-- },
                                enabled = labelCopies > 1
                            ) {
                                Icon(Icons.Filled.Remove, contentDescription = "Kurangi salinan")
                            }
                            Text(
                                text = "$labelCopies",
                                style = MaterialTheme.typography.titleSmall,
                                fontFamily = JetBrainsMonoFontFamily,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.width(24.dp)
                            )
                            IconButton(onClick = { if (labelCopies < 20) labelCopies++ }) {
                                Icon(Icons.Filled.Add, contentDescription = "Tambah salinan")
                            }
                        }
                        TextButton(onClick = { onPrintLabel(labelCopies) }) {
                            Icon(
                                imageVector = Icons.Filled.Print,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Cetak Label")
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onApply(mode, parsedQty ?: 0, noteText) },
                enabled = parsedQty != null && (mode == StockMovementEntity.TYPE_OPNAME || parsedQty > 0)
            ) {
                Text("Simpan Stok")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Tutup")
            }
        }
    )
}

@Composable
fun StockMovementsHistoryDialog(
    movements: List<StockMovementEntity>,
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
                    text = "Riwayat Pergerakan Stok",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                if (movements.isEmpty()) {
                    Text(
                        text = "Belum ada riwayat masuk/keluar stok.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 380.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(movements, key = { it.id }) { m ->
                            val isPositive = m.delta >= 0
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
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = m.productName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${m.type} • ${FormatUtils.formatDateTime(m.createdAt)}" +
                                                if (m.note.isNotBlank()) " • ${m.note}" else "",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = if (isPositive) "+${m.delta}" else "${m.delta}",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            color = if (isPositive) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.error
                                            }
                                        )
                                        Text(
                                            text = "${m.stockBefore} → ${m.stockAfter}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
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

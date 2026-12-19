package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.importer.ColumnMapping
import com.example.data.importer.ImportFileType
import com.example.data.importer.ParsedSpreadsheet
import com.example.data.importer.SpreadsheetParser
import com.example.util.FormatUtils

@Composable
fun ExcelImportDialog(
    spreadsheet: ParsedSpreadsheet,
    initialMapping: ColumnMapping,
    onSelectSqliteTable: (String) -> Unit,
    onConfirmImport: (mapping: ColumnMapping, updateExisting: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var mapping by remember(spreadsheet) { mutableStateOf(initialMapping) }
    var updateExisting by remember { mutableStateOf(true) }

    val columnOptions = remember(spreadsheet.headers) {
        spreadsheet.headers.mapIndexed { idx, h ->
            idx to (h.ifBlank { "Kolom ${idx + 1}" })
        }
    }

    val previewProducts = remember(spreadsheet, mapping) {
        SpreadsheetParser.convertToProducts(spreadsheet, mapping).take(4)
    }

    val totalCount = remember(spreadsheet, mapping) {
        SpreadsheetParser.convertToProducts(spreadsheet, mapping).size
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
                .padding(horizontal = 16.dp, vertical = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.TableChart,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Pemetaan Kolom Impor",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${spreadsheet.fileName} • ${spreadsheet.fileType.name}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (spreadsheet.fileType == ImportFileType.SQLITE && spreadsheet.availableTables.size > 1) {
                    Spacer(modifier = Modifier.height(12.dp))
                    TableDropdownSelector(
                        label = "Tabel Database PC",
                        tables = spreadsheet.availableTables,
                        selectedTable = spreadsheet.selectedTable,
                        onSelected = onSelectSqliteTable
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Cocokkan Kolom File ke Data Barang",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(8.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ColumnMappingRow(
                        label = "Nama Barang *",
                        selectedIndex = mapping.nameCol,
                        options = columnOptions,
                        onSelect = { mapping = mapping.copy(nameCol = it) }
                    )
                    ColumnMappingRow(
                        label = "Harga Jual *",
                        selectedIndex = mapping.priceCol,
                        options = columnOptions,
                        onSelect = { mapping = mapping.copy(priceCol = it) }
                    )
                    ColumnMappingRow(
                        label = "Barcode / Kode",
                        selectedIndex = mapping.barcodeCol,
                        options = columnOptions,
                        onSelect = { mapping = mapping.copy(barcodeCol = it) }
                    )
                    ColumnMappingRow(
                        label = "Harga Modal",
                        selectedIndex = mapping.costPriceCol,
                        options = columnOptions,
                        onSelect = { mapping = mapping.copy(costPriceCol = it) }
                    )
                    ColumnMappingRow(
                        label = "Stok",
                        selectedIndex = mapping.stockCol,
                        options = columnOptions,
                        onSelect = { mapping = mapping.copy(stockCol = it) }
                    )
                    ColumnMappingRow(
                        label = "Kategori",
                        selectedIndex = mapping.categoryCol,
                        options = columnOptions,
                        onSelect = { mapping = mapping.copy(categoryCol = it) }
                    )
                    ColumnMappingRow(
                        label = "Satuan",
                        selectedIndex = mapping.unitCol,
                        options = columnOptions,
                        onSelect = { mapping = mapping.copy(unitCol = it) }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (spreadsheet.fileType != ImportFileType.SQLITE) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Baris pertama adalah judul kolom",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = mapping.hasHeaderRow,
                            onCheckedChange = { mapping = mapping.copy(hasHeaderRow = it) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Perbarui barang jika barcode/nama sama",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = updateExisting,
                        onCheckedChange = { updateExisting = it }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Pratinjau Data ($totalCount barang siap diimpor)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(6.dp))

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (previewProducts.isEmpty()) {
                        Text(
                            text = "Pilih minimal kolom Nama Barang & Harga Jual.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(12.dp)
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            previewProducts.forEach { p ->
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(
                                        text = p.barcode.ifBlank { "-" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.width(105.dp),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = p.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.width(140.dp),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = FormatUtils.formatRupiah(p.price),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.width(90.dp)
                                    )
                                    Text(
                                        text = "Stok: ${p.stock}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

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
                        onClick = { onConfirmImport(mapping, updateExisting) },
                        enabled = totalCount > 0 && mapping.nameCol != null && mapping.priceCol != null,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("confirm_excel_import_button")
                    ) {
                        Text("Impor ($totalCount)")
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnMappingRow(
    label: String,
    selectedIndex: Int?,
    options: List<Pair<Int, String>>,
    onSelect: (Int?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedText = selectedIndex?.let { idx ->
        options.firstOrNull { it.first == idx }?.second
    } ?: "(Tidak dipakai)"

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(0.45f)
        )
        Box(modifier = Modifier.weight(0.55f)) {
            OutlinedButton(
                onClick = { expanded = true },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Text(
                    text = selectedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(imageVector = Icons.Filled.ArrowDropDown, contentDescription = null)
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("(Tidak dipakai)") },
                    onClick = {
                        onSelect(null)
                        expanded = false
                    }
                )
                options.forEach { (idx, title) ->
                    DropdownMenuItem(
                        text = { Text("${idx + 1}. $title") },
                        onClick = {
                            onSelect(idx)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun TableDropdownSelector(
    label: String,
    tables: List<String>,
    selectedTable: String,
    onSelected: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        Box {
            OutlinedButton(
                onClick = { expanded = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Text(text = selectedTable, modifier = Modifier.weight(1f))
                Icon(imageVector = Icons.Filled.ArrowDropDown, contentDescription = null)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                tables.forEach { table ->
                    DropdownMenuItem(
                        text = { Text(table) },
                        onClick = {
                            onSelected(table)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

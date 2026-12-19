package com.example.ui.settings

import android.Manifest
import android.graphics.BitmapFactory
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.printer.BluetoothPrinterManager
import com.example.ui.components.AdminPinSetupDialog
import com.example.ui.components.AdminPinVerifyDialog
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.util.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var storeName by remember(uiState.settings.storeName) { mutableStateOf(uiState.settings.storeName) }
    var storeAddress by remember(uiState.settings.storeAddress) { mutableStateOf(uiState.settings.storeAddress) }
    var storePhone by remember(uiState.settings.storePhone) { mutableStateOf(uiState.settings.storePhone) }
    var receiptFooter by remember(uiState.settings.receiptFooter) { mutableStateOf(uiState.settings.receiptFooter) }
    var taxPercentText by remember(uiState.settings.taxPercent) { mutableStateOf(uiState.settings.taxPercent.toString()) }
    var openingCashText by remember(uiState.settings.openingCash) {
        mutableStateOf(uiState.settings.openingCash.takeIf { it > 0L }?.toString().orEmpty())
    }

    var showPinSetupDialog by remember { mutableStateOf(false) }
    var showDisablePinVerify by remember { mutableStateOf(false) }

    val qrisBitmap by produceState<ImageBitmap?>(initialValue = null, uiState.settings.qrisImagePath) {
        val path = uiState.settings.qrisImagePath
        value = if (path.isNotBlank()) {
            withContext(Dispatchers.IO) {
                val f = File(path)
                if (f.exists()) BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() else null
            }
        } else null
    }

    // Zero-permission Android Photo Picker for QRIS image
    val qrisPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let { viewModel.saveQrisImage(it) } }

    val backupExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri -> uri?.let { viewModel.exportBackup(it) } }

    val backupRestoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.restoreBackup(it) } }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.refreshPairedPrinters()
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Izin Bluetooth Connect diperlukan untuk melihat daftar printer.")
            }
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
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "header") {
                Column {
                    Text("Pengaturan & Backup", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(
                        text = "Printer thermal, QRIS toko, PIN admin & backup offline",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Backup & Restore Card
            item(key = "backup_card") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Backup, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Backup & Restore Offline (.zip)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            text = "Simpan seluruh katalog barang, riwayat transaksi, stok, pengeluaran, pengaturan & gambar QRIS ke satu file backup.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (uiState.isBackupBusy) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { backupExportLauncher.launch("KasirKu_Backup_${FormatUtils.todayDateKey()}.zip") },
                                enabled = !uiState.isBackupBusy,
                                modifier = Modifier.weight(1f).height(48.dp).testTag("export_backup_button")
                            ) {
                                Icon(Icons.Filled.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Backup")
                            }
                            OutlinedButton(
                                onClick = { backupRestoreLauncher.launch(arrayOf("application/zip", "*/*")) },
                                enabled = !uiState.isBackupBusy,
                                modifier = Modifier.weight(1f).height(48.dp).testTag("restore_backup_button")
                            ) {
                                Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Restore")
                            }
                        }
                    }
                }
            }

            // Admin PIN Card
            item(key = "pin_card") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                                Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Column {
                                    Text("PIN Admin", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "Kunci laba, ubah/hapus barang & batal transaksi",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = uiState.settings.adminPinEnabled,
                                onCheckedChange = { enable ->
                                    if (enable) showPinSetupDialog = true
                                    else showDisablePinVerify = true
                                }
                            )
                        }
                        if (uiState.settings.adminPinEnabled) {
                            OutlinedButton(
                                onClick = { showPinSetupDialog = true },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Ganti PIN Admin")
                            }
                        }
                    }
                }
            }

            // QRIS Store Card
            item(key = "qris_card") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.QrCode2, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("QRIS Toko (Offline)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        if (qrisBitmap != null) {
                            Image(
                                bitmap = qrisBitmap!!,
                                contentDescription = "QRIS Toko",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxWidth().height(160.dp)
                            )
                        } else {
                            Text(
                                text = "Pilih foto kode QRIS toko Anda agar otomatis muncul saat pelanggan memilih metode pembayaran QRIS.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = {
                                    qrisPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("pick_qris_button")
                            ) {
                                Text(if (qrisBitmap == null) "Pilih Gambar QRIS" else "Ganti Gambar")
                            }
                            if (qrisBitmap != null) {
                                TextButton(
                                    onClick = viewModel::removeQrisImage,
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("Hapus", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }

            // Bluetooth Thermal Printer Card
            item(key = "printer_card") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Print, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(stringResource(R.string.printer_settings), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("Printer Terpilih", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = if (uiState.settings.printerAddress.isBlank()) "Belum ada printer dipilih"
                                    else "${uiState.settings.printerName} (${uiState.settings.printerAddress})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                                        !BluetoothPrinterManager.hasBluetoothPermission(context)
                                    ) {
                                        btPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                                    } else {
                                        viewModel.refreshPairedPrinters()
                                    }
                                },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("scan_bluetooth_printers_button")
                            ) {
                                Icon(Icons.Filled.BluetoothSearching, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Cari Printer")
                            }

                            Button(
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                                        !BluetoothPrinterManager.hasBluetoothPermission(context)
                                    ) {
                                        btPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                                    } else {
                                        viewModel.printTestPage()
                                    }
                                },
                                enabled = !uiState.isTestingPrint && uiState.settings.printerAddress.isNotBlank(),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("test_print_button")
                            ) {
                                if (uiState.isTestingPrint) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                                } else {
                                    Text(stringResource(R.string.test_print))
                                }
                            }
                        }

                        if (uiState.pairedPrinters.isNotEmpty()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text("Perangkat Bluetooth Terpasang (Paired):", style = MaterialTheme.typography.labelLarge)
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                uiState.pairedPrinters.forEach { device ->
                                    val selected = device.address == uiState.settings.printerAddress
                                    Surface(
                                        onClick = { viewModel.selectPrinter(device) },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.background,
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(device.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                                Text(device.address, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            if (selected) {
                                                Icon(Icons.Filled.CheckCircle, contentDescription = "Terpilih", tint = MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text("Lebar Kertas Thermal", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FilterChip(
                                selected = uiState.settings.paperWidthMm == 58,
                                onClick = { viewModel.updatePrinterOptions(58, uiState.settings.autoPrintReceipt) },
                                label = { Text("58 mm (32 karakter)") }
                            )
                            FilterChip(
                                selected = uiState.settings.paperWidthMm == 80,
                                onClick = { viewModel.updatePrinterOptions(80, uiState.settings.autoPrintReceipt) },
                                label = { Text("80 mm (48 karakter)") }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Cetak Struk Otomatis", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text("Langsung cetak ke printer setelah pembayaran selesai", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = uiState.settings.autoPrintReceipt,
                                onCheckedChange = { enabled -> viewModel.updatePrinterOptions(uiState.settings.paperWidthMm, enabled) }
                            )
                        }
                    }
                }
            }

            // Store Profile & Opening Cash Card
            item(key = "store_profile_card") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Storefront, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Profil Toko & Modal Kas Awal", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }

                        OutlinedTextField(value = storeName, onValueChange = { storeName = it }, label = { Text("Nama Toko") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = storeAddress, onValueChange = { storeAddress = it }, label = { Text("Alamat Toko") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(
                            value = storePhone,
                            onValueChange = { storePhone = it },
                            label = { Text("No. Telepon / WhatsApp") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(value = receiptFooter, onValueChange = { receiptFooter = it }, label = { Text("Catatan Bawah Struk") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                        Button(
                            onClick = { viewModel.saveStoreProfile(storeName, storeAddress, storePhone, receiptFooter) },
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_store_profile_button")
                        ) {
                            Text("Simpan Profil Toko")
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = openingCashText,
                                onValueChange = { v -> openingCashText = v.filter { it.isDigit() } },
                                label = { Text("Modal Kas Awal Laci (Rp)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = { viewModel.saveOpeningCash(openingCashText.toLongOrNull() ?: 0L) },
                                modifier = Modifier.height(52.dp)
                            ) {
                                Text("Simpan")
                            }
                        }
                    }
                }
            }

            // Tax Card
            item(key = "tax_card") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Aktifkan Pajak / PPN", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text("Tambahkan persentase pajak otomatis saat checkout", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = uiState.settings.taxEnabled,
                                onCheckedChange = { enabled ->
                                    val pct = taxPercentText.toIntOrNull() ?: 11
                                    viewModel.updateTaxSettings(enabled, pct)
                                }
                            )
                        }

                        if (uiState.settings.taxEnabled) {
                            OutlinedTextField(
                                value = taxPercentText,
                                onValueChange = { raw ->
                                    val digits = raw.filter { it.isDigit() }
                                    taxPercentText = digits
                                    digits.toIntOrNull()?.let { pct -> viewModel.updateTaxSettings(true, pct) }
                                },
                                label = { Text("Persentase Pajak (%)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }

    if (showPinSetupDialog) {
        AdminPinSetupDialog(
            onSavePin = { hash ->
                viewModel.setAdminPin(hash)
                showPinSetupDialog = false
            },
            onDismiss = { showPinSetupDialog = false }
        )
    }

    if (showDisablePinVerify) {
        AdminPinVerifyDialog(
            title = "Matikan PIN Admin",
            subtitle = "Masukkan PIN Admin saat ini untuk menonaktifkan proteksi.",
            storedHash = uiState.settings.adminPinHash,
            onVerified = {
                viewModel.disableAdminPin()
                showDisablePinVerify = false
            },
            onDismiss = { showDisablePinVerify = false }
        )
    }
}

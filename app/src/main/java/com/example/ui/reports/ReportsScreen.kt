package com.example.ui.reports

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import com.example.data.local.HourlySalesProjection
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionWithItems
import com.example.printer.BluetoothPrinterManager
import com.example.ui.components.AdminPinVerifyDialog
import com.example.ui.components.ReceiptPreviewDialog
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.util.FormatUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    onNavigateToSettings: () -> Unit,
    viewModel: ReportsViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var showDatePicker by remember { mutableStateOf(false) }
    var showAddExpenseDialog by remember { mutableStateOf(false) }
    var selectedTxForReceipt by remember { mutableStateOf<TransactionWithItems?>(null) }
    var kasbonToSettle by remember { mutableStateOf<TransactionWithItems?>(null) }
    var txToVoid by remember { mutableStateOf<TransactionWithItems?>(null) }
    var pinProtectedAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var profitUnlocked by remember { mutableStateOf(false) }
    var showExportMenu by remember { mutableStateOf(false) }
    var showPdfProfitDialog by remember { mutableStateOf(false) }
    var pendingPdfIncludeProfit by remember { mutableStateOf(true) }

    val pinRequired = uiState.settings.adminPinEnabled && uiState.settings.adminPinHash.isNotBlank()

    fun runWithOptionalPin(action: () -> Unit) {
        if (pinRequired) {
            pinProtectedAction = action
        } else {
            action()
        }
    }

    val exportReportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        )
    ) { uri -> uri?.let { viewModel.exportDailyReport(it) } }

    val exportPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri -> uri?.let { viewModel.exportPdfReport(it, includeProfit = pendingPdfIncludeProfit) } }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.printShiftReport()
    }

    LaunchedEffect(uiState.statusMessage) {
        uiState.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    val isToday = uiState.selectedDateKey == FormatUtils.todayDateKey()

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.reports_title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Rekap otomatis, kasbon & tutup kasir",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IconButton(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                                    !BluetoothPrinterManager.hasBluetoothPermission(context)
                                ) {
                                    btPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                                } else {
                                    viewModel.printShiftReport()
                                }
                            },
                            modifier = Modifier.testTag("print_shift_report_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Print,
                                contentDescription = "Cetak Tutup Kasir",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Box {
                            FilledTonalButton(
                                onClick = { showExportMenu = true },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("export_daily_report_button")
                            ) {
                                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Ekspor")
                            }
                            DropdownMenu(
                                expanded = showExportMenu,
                                onDismissRequest = { showExportMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Ekspor PDF (1 Lembar)") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.PictureAsPdf,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    },
                                    onClick = {
                                        showExportMenu = false
                                        if (pinRequired && !profitUnlocked) {
                                            showPdfProfitDialog = true
                                        } else {
                                            pendingPdfIncludeProfit = true
                                            exportPdfLauncher.launch(
                                                "Laporan_KasirKu_${uiState.selectedPeriod.name}_${uiState.selectedDateKey}.pdf"
                                            )
                                        }
                                    },
                                    modifier = Modifier.testTag("export_pdf_menu_item")
                                )
                                DropdownMenuItem(
                                    text = { Text("Ekspor Excel (.xlsx)") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.TableChart,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = {
                                        showExportMenu = false
                                        exportReportLauncher.launch("Laporan_KasirKu_${uiState.selectedDateKey}.xlsx")
                                    },
                                    modifier = Modifier.testTag("export_xlsx_menu_item")
                                )
                            }
                        }
                    }
                }
            }

            item(key = "period_tabs") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReportPeriod.entries.forEach { period ->
                        FilterChip(
                            selected = uiState.selectedPeriod == period,
                            onClick = { viewModel.setPeriod(period) },
                            label = { Text(period.label) }
                        )
                    }
                }
            }

            item(key = "date_nav") {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = { viewModel.shiftDate(-1) },
                            modifier = Modifier.testTag("prev_day_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Sebelumnya")
                        }

                        TextButton(
                            onClick = { showDatePicker = true },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (uiState.selectedPeriod == ReportPeriod.DAILY) {
                                    FormatUtils.formatDisplayDate(uiState.selectedDateKey)
                                } else {
                                    "${uiState.startDateKey} – ${uiState.selectedDateKey}"
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        IconButton(
                            onClick = { viewModel.shiftDate(1) },
                            modifier = Modifier.testTag("next_day_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Berikutnya")
                        }
                    }
                }
                if (!isToday) {
                    TextButton(onClick = viewModel::resetToToday) {
                        Text("Kembali ke Hari Ini")
                    }
                }
            }

            item(key = "kpi_grid") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        KpiMetricCard(
                            label = "Total Omzet",
                            value = FormatUtils.formatRupiah(uiState.summary.totalRevenue),
                            subValue = "Rata-rata ${FormatUtils.formatRupiah(uiState.averageOrderValue)}",
                            highlighted = true,
                            modifier = Modifier.weight(1f)
                        )
                        val showProfit = !pinRequired || profitUnlocked
                        Surface(
                            onClick = {
                                if (!showProfit) {
                                    runWithOptionalPin { profitUnlocked = true }
                                }
                            },
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("Laba Bersih", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = if (showProfit) FormatUtils.formatRupiah(uiState.netProfit) else "••••••",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (showProfit) "Setelah pengeluaran" else "Tap & masukkan PIN",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        KpiMetricCard(
                            label = "Transaksi / Item",
                            value = "${uiState.summary.transactionCount} trx • ${uiState.summary.totalItems} pcs",
                            subValue = "Pengeluaran ${FormatUtils.formatRupiah(uiState.totalExpenses)}",
                            highlighted = false,
                            modifier = Modifier.weight(1f)
                        )
                        KpiMetricCard(
                            label = "Kas Laci (Est.)",
                            value = FormatUtils.formatRupiah(uiState.expectedCashInDrawer),
                            subValue = "Modal ${FormatUtils.formatRupiah(uiState.settings.openingCash)}",
                            highlighted = false,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (uiState.unpaidKasbon.isNotEmpty()) {
                item(key = "kasbon_section") {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Piutang / Kasbon (${uiState.unpaidKasbon.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = FormatUtils.formatRupiah(uiState.unpaidKasbonTotal),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            }
                            uiState.unpaidKasbon.forEach { k ->
                                val tx = k.transaction
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = tx.customerName.ifBlank { "Pelanggan" },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${tx.dateKey} • ${FormatUtils.formatRupiah(tx.totalAmount)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { kasbonToSettle = k },
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text("Lunasi")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "expenses_card") {
                ExpensesListCard(
                    expenses = uiState.expenses,
                    totalExpenses = uiState.totalExpenses,
                    onAddExpense = { showAddExpenseDialog = true },
                    onDeleteExpense = { id -> runWithOptionalPin { viewModel.deleteExpense(id) } }
                )
            }

            item(key = "hourly_chart") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Grafik Penjualan Per Jam",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        if (uiState.hourlySales.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(100.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Belum ada penjualan tercatat pada periode ini.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            HourlySalesChart(
                                hourlySales = uiState.hourlySales,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(124.dp)
                            )
                        }
                    }
                }
            }

            if (uiState.paymentBreakdown.isNotEmpty()) {
                item(key = "payment_breakdown") {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Metode Pembayaran", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            val maxRev = uiState.summary.totalRevenue.coerceAtLeast(1L)
                            uiState.paymentBreakdown.forEach { pm ->
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("${pm.paymentMethod} (${pm.transactionCount}x)", style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            text = FormatUtils.formatRupiah(pm.totalRevenue),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontFamily = JetBrainsMonoFontFamily
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { (pm.totalRevenue.toFloat() / maxRev.toFloat()).coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth().height(6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (uiState.topProducts.isNotEmpty()) {
                item(key = "top_products") {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Produk Terlaris", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            uiState.topProducts.forEachIndexed { index, prod ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${index + 1}. ${prod.productName}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "${prod.totalQuantity} pcs • ${FormatUtils.formatRupiah(prod.totalRevenue)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "tx_header") {
                Text(
                    text = "Riwayat Transaksi (${uiState.transactions.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            if (uiState.transactions.isEmpty()) {
                item(key = "tx_empty") {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.size(56.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Outlined.Assessment,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text("Belum Ada Transaksi", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "Transaksi dari tab Kasir langsung direkap otomatis di sini.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(
                    items = uiState.transactions,
                    key = { it.transaction.id },
                    contentType = { "tx_card" }
                ) { txWithItems ->
                    TransactionHistoryCard(
                        txWithItems = txWithItems,
                        onOpenReceipt = { selectedTxForReceipt = txWithItems },
                        onVoid = { runWithOptionalPin { txToVoid = txWithItems } }
                    )
                }
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { viewModel.selectDateMillis(it) }
                    showDatePicker = false
                }) { Text("Pilih") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Batal") }
            }
        ) { DatePicker(state = datePickerState) }
    }

    if (showAddExpenseDialog) {
        AddExpenseDialog(
            onSave = { title, amount, note ->
                viewModel.addExpense(title, amount, note)
                showAddExpenseDialog = false
            },
            onDismiss = { showAddExpenseDialog = false }
        )
    }

    kasbonToSettle?.let { k ->
        SettleKasbonDialog(
            txWithItems = k,
            onConfirmSettle = { method ->
                viewModel.settleKasbon(k.transaction.id, method)
                kasbonToSettle = null
            },
            onDismiss = { kasbonToSettle = null }
        )
    }

    selectedTxForReceipt?.let { tx ->
        ReceiptPreviewDialog(
            transactionWithItems = tx,
            settings = uiState.settings,
            onOpenPrinterSettings = {
                selectedTxForReceipt = null
                onNavigateToSettings()
            },
            onDismiss = { selectedTxForReceipt = null }
        )
    }

    txToVoid?.let { tx ->
        AlertDialog(
            onDismissRequest = { txToVoid = null },
            title = { Text("Batalkan Transaksi?") },
            text = {
                Text("Struk ${tx.transaction.receiptNumber} senilai ${FormatUtils.formatRupiah(tx.transaction.totalAmount)} akan dibatalkan dan stok barang akan dikembalikan.")
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.voidTransaction(tx)
                    txToVoid = null
                }) { Text("Batalkan Transaksi") }
            },
            dismissButton = {
                TextButton(onClick = { txToVoid = null }) { Text("Tutup") }
            }
        )
    }

    if (showPdfProfitDialog) {
        AlertDialog(
            onDismissRequest = { showPdfProfitDialog = false },
            title = { Text("Ekspor Laporan PDF") },
            text = {
                Text("PIN Admin sedang aktif. Ingin menyertakan angka Laba Bersih & Laba Kotor pada laporan PDF 1 lembar ini?")
            },
            confirmButton = {
                Button(onClick = {
                    showPdfProfitDialog = false
                    runWithOptionalPin {
                        profitUnlocked = true
                        pendingPdfIncludeProfit = true
                        exportPdfLauncher.launch(
                            "Laporan_KasirKu_${uiState.selectedPeriod.name}_${uiState.selectedDateKey}.pdf"
                        )
                    }
                }) {
                    Text("Buka dengan PIN")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showPdfProfitDialog = false
                    pendingPdfIncludeProfit = false
                    exportPdfLauncher.launch(
                        "Laporan_KasirKu_${uiState.selectedPeriod.name}_${uiState.selectedDateKey}.pdf"
                    )
                }) {
                    Text("Tanpa Laba")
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
}

@Composable
private fun KpiMetricCard(
    label: String,
    value: String,
    subValue: String,
    highlighted: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (highlighted) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
        else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (highlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subValue,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HourlySalesChart(
    hourlySales: List<HourlySalesProjection>,
    modifier: Modifier = Modifier
) {
    val barColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val byHour = remember(hourlySales) { hourlySales.associateBy { it.hourOfDay } }
    val maxRevenue = remember(hourlySales) {
        (hourlySales.maxOfOrNull { it.totalRevenue } ?: 1L).coerceAtLeast(1L)
    }

    Column(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            val slotCount = 24
            val gap = 4.dp.toPx()
            val barWidth = ((size.width - gap * (slotCount - 1)) / slotCount).coerceAtLeast(2f)

            for (h in 0 until slotCount) {
                val x = h * (barWidth + gap)
                drawRoundRect(
                    color = trackColor.copy(alpha = 0.5f),
                    topLeft = Offset(x, 0f),
                    size = Size(barWidth, size.height),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
                val rev = byHour[h]?.totalRevenue ?: 0L
                if (rev > 0L) {
                    val ratio = (rev.toFloat() / maxRevenue.toFloat()).coerceIn(0.08f, 1f)
                    val barH = size.height * ratio
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(x, size.height - barH),
                        size = Size(barWidth, barH),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("00:00", "06:00", "12:00", "18:00", "23:00").forEach { label ->
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun TransactionHistoryCard(
    txWithItems: TransactionWithItems,
    onOpenReceipt: () -> Unit,
    onVoid: () -> Unit
) {
    val tx = txWithItems.transaction
    val isVoided = tx.status == TransactionEntity.STATUS_VOIDED
    val isUnpaid = !isVoided && tx.paymentStatus == TransactionEntity.PAYMENT_UNPAID

    Surface(
        onClick = onOpenReceipt,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ReceiptLong,
                        contentDescription = null,
                        tint = when {
                            isVoided -> MaterialTheme.colorScheme.error
                            isUnpaid -> MaterialTheme.colorScheme.tertiary
                            else -> MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(18.dp)
                    )
                    Text(tx.receiptNumber, style = MaterialTheme.typography.labelLarge, fontFamily = JetBrainsMonoFontFamily)
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = when {
                        isVoided -> MaterialTheme.colorScheme.errorContainer
                        isUnpaid -> MaterialTheme.colorScheme.tertiaryContainer
                        else -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                    }
                ) {
                    Text(
                        text = when {
                            isVoided -> "DIBATALKAN"
                            isUnpaid -> "KASBON"
                            else -> tx.paymentMethod
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            isVoided -> MaterialTheme.colorScheme.onErrorContainer
                            isUnpaid -> MaterialTheme.colorScheme.onTertiaryContainer
                            else -> MaterialTheme.colorScheme.onPrimaryContainer
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${FormatUtils.formatTimeOnly(tx.createdAt)} • ${tx.itemCount} item" +
                        if (tx.customerName.isNotBlank()) " • ${tx.customerName}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = FormatUtils.formatRupiah(tx.totalAmount),
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = if (isVoided) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                )
            }

            if (!isVoided) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    OutlinedButton(onClick = onVoid, modifier = Modifier.height(48.dp)) {
                        Text("Batalkan", color = MaterialTheme.colorScheme.error)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    FilledTonalButton(onClick = onOpenReceipt, modifier = Modifier.height(48.dp)) {
                        Text("Lihat / Cetak")
                    }
                }
            }
        }
    }
}

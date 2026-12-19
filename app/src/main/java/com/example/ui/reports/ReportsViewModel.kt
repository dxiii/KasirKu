package com.example.ui.reports

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.importer.ReportPdfExporter
import com.example.data.importer.SalesPdfReportData
import com.example.data.importer.SpreadsheetExporter
import com.example.data.local.DailySummaryProjection
import com.example.data.local.ExpenseEntity
import com.example.data.local.HourlySalesProjection
import com.example.data.local.KasirDatabase
import com.example.data.local.PaymentBreakdownProjection
import com.example.data.local.TopProductProjection
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionWithItems
import com.example.data.preferences.StoreSettings
import com.example.data.preferences.StoreSettingsRepository
import com.example.data.repository.PosRepository
import com.example.printer.BluetoothPrinterManager
import com.example.printer.ShiftReportPrintData
import com.example.util.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ReportPeriod(val label: String, val daysSpan: Int) {
    DAILY("Harian", 1),
    WEEKLY("7 Hari", 7),
    MONTHLY("30 Hari", 30)
}

@Immutable
data class ReportsUiState(
    val selectedDateKey: String = FormatUtils.todayDateKey(),
    val selectedPeriod: ReportPeriod = ReportPeriod.DAILY,
    val startDateKey: String = FormatUtils.todayDateKey(),
    val summary: DailySummaryProjection = DailySummaryProjection(0, 0, 0, 0),
    val grossProfit: Long = 0L,
    val netProfit: Long = 0L,
    val averageOrderValue: Long = 0L,
    val totalExpenses: Long = 0L,
    val cashSales: Long = 0L,
    val expectedCashInDrawer: Long = 0L,
    val expenses: List<ExpenseEntity> = emptyList(),
    val unpaidKasbon: List<TransactionWithItems> = emptyList(),
    val unpaidKasbonTotal: Long = 0L,
    val hourlySales: List<HourlySalesProjection> = emptyList(),
    val topProducts: List<TopProductProjection> = emptyList(),
    val paymentBreakdown: List<PaymentBreakdownProjection> = emptyList(),
    val transactions: List<TransactionWithItems> = emptyList(),
    val settings: StoreSettings = StoreSettings(),
    val statusMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class ReportsViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = PosRepository(KasirDatabase.getInstance(application))
    private val settingsRepo = StoreSettingsRepository(application)

    private val selectedDateKey = MutableStateFlow(FormatUtils.todayDateKey())
    private val selectedPeriod = MutableStateFlow(ReportPeriod.DAILY)
    private val statusMessage = MutableStateFlow<String?>(null)

    private val rangeFlow = combine(selectedDateKey, selectedPeriod) { endKey, period ->
        val startKey = if (period.daysSpan <= 1) endKey else FormatUtils.shiftDateKey(endKey, -(period.daysSpan - 1))
        Triple(startKey, endKey, period)
    }

    private val reportDataFlow = rangeFlow.flatMapLatest { (startKey, endKey, period) ->
        val baseFlow = combine(
            repository.getSummaryInRange(startKey, endKey),
            repository.getHourlySalesInRange(startKey, endKey),
            repository.getTopProductsInRange(startKey, endKey),
            repository.getPaymentBreakdownInRange(startKey, endKey),
            repository.getTransactionsInRange(startKey, endKey)
        ) { summary, hourly, topProducts, paymentBreakdown, transactions ->
            ReportCoreBundle(startKey, endKey, period, summary, hourly, topProducts, paymentBreakdown, transactions)
        }
        combine(
            baseFlow,
            repository.getExpensesInRange(startKey, endKey),
            repository.getTotalExpensesInRange(startKey, endKey),
            repository.unpaidKasbonTransactions
        ) { core, expenses, totalExpenses, kasbon ->
            ReportFullBundle(core, expenses, totalExpenses, kasbon)
        }
    }

    val uiState: StateFlow<ReportsUiState> = combine(
        reportDataFlow,
        settingsRepo.settingsFlow,
        statusMessage
    ) { full, settings, msg ->
        val core = full.core
        val completedTax = core.transactions
            .filter { it.transaction.status == TransactionEntity.STATUS_COMPLETED }
            .sumOf { it.transaction.taxAmount }
        val cashSales = core.transactions
            .filter {
                it.transaction.status == TransactionEntity.STATUS_COMPLETED &&
                    it.transaction.paymentStatus == TransactionEntity.PAYMENT_PAID &&
                    it.transaction.paymentMethod == "TUNAI"
            }
            .sumOf { it.transaction.totalAmount }

        val grossProfit = (core.summary.totalRevenue - completedTax - core.summary.totalCost).coerceAtLeast(0L)
        val netProfit = grossProfit - full.totalExpenses
        val avg = if (core.summary.transactionCount > 0) {
            core.summary.totalRevenue / core.summary.transactionCount
        } else 0L
        val expectedCash = (settings.openingCash + cashSales - full.totalExpenses).coerceAtLeast(0L)
        val unpaidTotal = full.unpaidKasbon.sumOf { it.transaction.totalAmount }

        ReportsUiState(
            selectedDateKey = core.endKey,
            selectedPeriod = core.period,
            startDateKey = core.startKey,
            summary = core.summary,
            grossProfit = grossProfit,
            netProfit = netProfit,
            averageOrderValue = avg,
            totalExpenses = full.totalExpenses,
            cashSales = cashSales,
            expectedCashInDrawer = expectedCash,
            expenses = full.expenses,
            unpaidKasbon = full.unpaidKasbon,
            unpaidKasbonTotal = unpaidTotal,
            hourlySales = core.hourly,
            topProducts = core.topProducts,
            paymentBreakdown = core.paymentBreakdown,
            transactions = core.transactions,
            settings = settings,
            statusMessage = msg
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = ReportsUiState()
        )

    fun setPeriod(period: ReportPeriod) {
        selectedPeriod.value = period
    }

    fun shiftDate(daysDelta: Int) {
        val step = daysDelta * selectedPeriod.value.daysSpan
        selectedDateKey.value = FormatUtils.shiftDateKey(selectedDateKey.value, step)
    }

    fun selectDateMillis(millis: Long) {
        selectedDateKey.value = FormatUtils.dateKeyFromMillis(millis)
    }

    fun resetToToday() {
        selectedDateKey.value = FormatUtils.todayDateKey()
    }

    fun addExpense(title: String, amount: Long, note: String) {
        viewModelScope.launch {
            repository.addExpense(selectedDateKey.value, title, amount, note)
            statusMessage.value = "Pengeluaran \"$title\" dicatat."
        }
    }

    fun deleteExpense(expenseId: Long) {
        viewModelScope.launch {
            repository.deleteExpense(expenseId)
            statusMessage.value = "Pengeluaran dihapus."
        }
    }

    fun settleKasbon(transactionId: Long, paymentMethod: String) {
        viewModelScope.launch {
            repository.settleKasbon(transactionId, paymentMethod)
            statusMessage.value = "Kasbon berhasil dilunasi ($paymentMethod)."
        }
    }

    fun voidTransaction(txWithItems: TransactionWithItems) {
        viewModelScope.launch {
            repository.voidTransaction(txWithItems)
            statusMessage.value = "Transaksi ${txWithItems.transaction.receiptNumber} dibatalkan & stok dikembalikan."
        }
    }

    fun printShiftReport() {
        val state = uiState.value
        if (state.settings.printerAddress.isBlank()) {
            statusMessage.value = "Pilih printer Bluetooth di Pengaturan terlebih dahulu."
            return
        }
        val periodLabel = if (state.selectedPeriod == ReportPeriod.DAILY) {
            state.selectedDateKey
        } else {
            "${state.startDateKey} s/d ${state.selectedDateKey}"
        }
        val data = ShiftReportPrintData(
            periodLabel = periodLabel,
            transactionCount = state.summary.transactionCount,
            totalItems = state.summary.totalItems,
            totalRevenue = state.summary.totalRevenue,
            grossProfit = state.grossProfit,
            totalExpenses = state.totalExpenses,
            openingCash = state.settings.openingCash,
            expectedCashInDrawer = state.expectedCashInDrawer,
            unpaidKasbonTotal = state.unpaidKasbonTotal,
            paymentLines = state.paymentBreakdown.map { it.paymentMethod to it.totalRevenue }
        )
        viewModelScope.launch {
            val res = BluetoothPrinterManager.printShiftReport(
                context = getApplication(),
                printerAddress = state.settings.printerAddress,
                report = data,
                settings = state.settings
            )
            res.onSuccess {
                statusMessage.value = "Struk Tutup Kasir berhasil dicetak."
            }.onFailure { err ->
                statusMessage.value = err.localizedMessage ?: "Gagal mencetak laporan."
            }
        }
    }

    fun exportDailyReport(uri: Uri) {
        val state = uiState.value
        val label = if (state.selectedPeriod == ReportPeriod.DAILY) {
            state.selectedDateKey
        } else {
            "${state.startDateKey}_${state.selectedDateKey}"
        }
        viewModelScope.launch {
            try {
                val transactions = repository.getTransactionsInRangeOnce(state.startDateKey, state.selectedDateKey)
                withContext(Dispatchers.IO) {
                    SpreadsheetExporter.exportDailyReportToXlsx(
                        context = getApplication(),
                        uri = uri,
                        dateKey = label,
                        transactions = transactions
                    )
                }
                statusMessage.value = "Laporan $label berhasil diekspor ke Excel (.xlsx)."
            } catch (e: Exception) {
                statusMessage.value = "Gagal mengekspor laporan: ${e.localizedMessage}"
            }
        }
    }

    fun exportPdfReport(uri: Uri, includeProfit: Boolean) {
        val state = uiState.value
        val periodTitle = when (state.selectedPeriod) {
            ReportPeriod.DAILY -> "Laporan Harian"
            ReportPeriod.WEEKLY -> "Laporan Mingguan (7 Hari)"
            ReportPeriod.MONTHLY -> "Laporan Bulanan (30 Hari)"
        }
        val dateRangeLabel = if (state.selectedPeriod == ReportPeriod.DAILY) {
            FormatUtils.formatDisplayDate(state.selectedDateKey)
        } else {
            "${state.startDateKey} s/d ${state.selectedDateKey}"
        }
        val reportData = SalesPdfReportData(
            periodTitle = periodTitle,
            dateRangeLabel = dateRangeLabel,
            settings = state.settings,
            summary = state.summary,
            grossProfit = state.grossProfit,
            netProfit = state.netProfit,
            averageOrderValue = state.averageOrderValue,
            totalExpenses = state.totalExpenses,
            cashSales = state.cashSales,
            expectedCashInDrawer = state.expectedCashInDrawer,
            unpaidKasbon = state.unpaidKasbon,
            unpaidKasbonTotal = state.unpaidKasbonTotal,
            expenses = state.expenses,
            hourlySales = state.hourlySales,
            paymentBreakdown = state.paymentBreakdown,
            topProducts = state.topProducts,
            transactions = state.transactions,
            includeProfit = includeProfit,
            appVersion = "1.1.1"
        )
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    ReportPdfExporter.exportSalesReportPdf(
                        context = getApplication(),
                        uri = uri,
                        data = reportData
                    )
                }
                statusMessage.value = "Laporan PDF 1 lembar berhasil diekspor."
            } catch (e: Exception) {
                statusMessage.value = "Gagal mengekspor PDF: ${e.localizedMessage}"
            }
        }
    }

    fun clearStatusMessage() {
        statusMessage.value = null
    }

    private data class ReportCoreBundle(
        val startKey: String,
        val endKey: String,
        val period: ReportPeriod,
        val summary: DailySummaryProjection,
        val hourly: List<HourlySalesProjection>,
        val topProducts: List<TopProductProjection>,
        val paymentBreakdown: List<PaymentBreakdownProjection>,
        val transactions: List<TransactionWithItems>
    )

    private data class ReportFullBundle(
        val core: ReportCoreBundle,
        val expenses: List<ExpenseEntity>,
        val totalExpenses: Long,
        val unpaidKasbon: List<TransactionWithItems>
    )
}

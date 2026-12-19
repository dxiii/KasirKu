package com.example.ui.reports

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.importer.SpreadsheetExporter
import com.example.data.local.DailySummaryProjection
import com.example.data.local.HourlySalesProjection
import com.example.data.local.KasirDatabase
import com.example.data.local.PaymentBreakdownProjection
import com.example.data.local.TopProductProjection
import com.example.data.local.TransactionWithItems
import com.example.data.preferences.StoreSettings
import com.example.data.preferences.StoreSettingsRepository
import com.example.data.repository.PosRepository
import com.example.util.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ReportsUiState(
    val selectedDateKey: String = FormatUtils.todayDateKey(),
    val summary: DailySummaryProjection = DailySummaryProjection(0, 0, 0, 0),
    val grossProfit: Long = 0L,
    val averageOrderValue: Long = 0L,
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
    private val statusMessage = MutableStateFlow<String?>(null)

    private val reportDataFlow = selectedDateKey.flatMapLatest { dateKey ->
        combine(
            repository.getDailySummary(dateKey),
            repository.getHourlySales(dateKey),
            repository.getTopProductsByDate(dateKey),
            repository.getPaymentBreakdownByDate(dateKey),
            repository.getTransactionsByDate(dateKey)
        ) { summary, hourly, topProducts, paymentBreakdown, transactions ->
            ReportBundle(dateKey, summary, hourly, topProducts, paymentBreakdown, transactions)
        }
    }

    val uiState: StateFlow<ReportsUiState> = combine(
        reportDataFlow,
        settingsRepo.settingsFlow,
        statusMessage
    ) { bundle, settings, msg ->
        val completedTax = bundle.transactions
            .filter { it.transaction.status == "COMPLETED" }
            .sumOf { it.transaction.taxAmount }
        val profit = (bundle.summary.totalRevenue - completedTax - bundle.summary.totalCost).coerceAtLeast(0L)
        val avg = if (bundle.summary.transactionCount > 0) {
            bundle.summary.totalRevenue / bundle.summary.transactionCount
        } else 0L

        ReportsUiState(
            selectedDateKey = bundle.dateKey,
            summary = bundle.summary,
            grossProfit = profit,
            averageOrderValue = avg,
            hourlySales = bundle.hourly,
            topProducts = bundle.topProducts,
            paymentBreakdown = bundle.paymentBreakdown,
            transactions = bundle.transactions,
            settings = settings,
            statusMessage = msg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ReportsUiState()
    )

    fun shiftDate(daysDelta: Int) {
        selectedDateKey.value = FormatUtils.shiftDateKey(selectedDateKey.value, daysDelta)
    }

    fun selectDateMillis(millis: Long) {
        selectedDateKey.value = FormatUtils.dateKeyFromMillis(millis)
    }

    fun resetToToday() {
        selectedDateKey.value = FormatUtils.todayDateKey()
    }

    fun voidTransaction(txWithItems: TransactionWithItems) {
        viewModelScope.launch {
            repository.voidTransaction(txWithItems)
            statusMessage.value = "Transaksi ${txWithItems.transaction.receiptNumber} dibatalkan & stok dikembalikan."
        }
    }

    fun exportDailyReport(uri: Uri) {
        val dateKey = selectedDateKey.value
        viewModelScope.launch {
            try {
                val transactions = repository.getTransactionsByDateOnce(dateKey)
                withContext(Dispatchers.IO) {
                    SpreadsheetExporter.exportDailyReportToXlsx(
                        context = getApplication(),
                        uri = uri,
                        dateKey = dateKey,
                        transactions = transactions
                    )
                }
                statusMessage.value = "Laporan $dateKey berhasil diekspor ke Excel (.xlsx)."
            } catch (e: Exception) {
                statusMessage.value = "Gagal mengekspor laporan: ${e.localizedMessage}"
            }
        }
    }

    fun clearStatusMessage() {
        statusMessage.value = null
    }

    private data class ReportBundle(
        val dateKey: String,
        val summary: DailySummaryProjection,
        val hourly: List<HourlySalesProjection>,
        val topProducts: List<TopProductProjection>,
        val paymentBreakdown: List<PaymentBreakdownProjection>,
        val transactions: List<TransactionWithItems>
    )
}

package com.example.ui.settings

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.backup.BackupManager
import com.example.data.local.KasirDatabase
import com.example.data.preferences.StoreSettings
import com.example.data.preferences.StoreSettingsRepository
import com.example.printer.BluetoothPrinterManager
import com.example.printer.PairedPrinterDevice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SettingsUiState(
    val settings: StoreSettings = StoreSettings(),
    val pairedPrinters: List<PairedPrinterDevice> = emptyList(),
    val isTestingPrint: Boolean = false,
    val isBackupBusy: Boolean = false,
    val statusMessage: String? = null
)

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val database = KasirDatabase.getInstance(application)
    private val settingsRepo = StoreSettingsRepository(application)

    private val pairedPrinters = MutableStateFlow<List<PairedPrinterDevice>>(emptyList())
    private val isTestingPrint = MutableStateFlow(false)
    private val isBackupBusy = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepo.settingsFlow,
        pairedPrinters,
        isTestingPrint,
        isBackupBusy,
        statusMessage
    ) { settings, devices, testing, backupBusy, msg ->
        SettingsUiState(
            settings = settings,
            pairedPrinters = devices,
            isTestingPrint = testing,
            isBackupBusy = backupBusy,
            statusMessage = msg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SettingsUiState()
    )

    fun saveStoreProfile(
        storeName: String,
        storeAddress: String,
        storePhone: String,
        receiptFooter: String
    ) {
        viewModelScope.launch {
            settingsRepo.updateStoreProfile(storeName, storeAddress, storePhone, receiptFooter)
            statusMessage.value = "Profil toko & info struk tersimpan."
        }
    }

    fun updateTaxSettings(enabled: Boolean, percent: Int) {
        viewModelScope.launch {
            settingsRepo.updateTaxSettings(enabled, percent)
        }
    }

    fun saveOpeningCash(amount: Long) {
        viewModelScope.launch {
            settingsRepo.updateOpeningCash(amount)
            statusMessage.value = "Modal kas awal diperbarui."
        }
    }

    fun saveQrisImage(sourceUri: Uri) {
        viewModelScope.launch {
            try {
                val path = withContext(Dispatchers.IO) {
                    BackupManager.saveQrisImageOffline(getApplication(), sourceUri)
                }
                settingsRepo.updateQrisImagePath(path)
                statusMessage.value = "Gambar QRIS toko tersimpan offline."
            } catch (e: Exception) {
                statusMessage.value = "Gagal menyimpan gambar QRIS: ${e.localizedMessage}"
            }
        }
    }

    fun removeQrisImage() {
        viewModelScope.launch {
            settingsRepo.updateQrisImagePath("")
            statusMessage.value = "Gambar QRIS dihapus."
        }
    }

    fun setAdminPin(pinHash: String) {
        viewModelScope.launch {
            settingsRepo.updateAdminPin(true, pinHash)
            statusMessage.value = "PIN Admin aktif."
        }
    }

    fun disableAdminPin() {
        viewModelScope.launch {
            settingsRepo.updateAdminPin(false, "")
            statusMessage.value = "PIN Admin dinonaktifkan."
        }
    }

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            isBackupBusy.value = true
            try {
                val summary = withContext(Dispatchers.IO) {
                    BackupManager.exportBackupToZip(getApplication(), uri, database, settingsRepo)
                }
                statusMessage.value = "Backup selesai: ${summary.productCount} barang, ${summary.transactionCount} transaksi."
            } catch (e: Exception) {
                statusMessage.value = "Gagal membuat backup: ${e.localizedMessage}"
            } finally {
                isBackupBusy.value = false
            }
        }
    }

    fun restoreBackup(uri: Uri) {
        viewModelScope.launch {
            isBackupBusy.value = true
            try {
                val summary = withContext(Dispatchers.IO) {
                    BackupManager.restoreBackupFromZip(getApplication(), uri, database, settingsRepo)
                }
                statusMessage.value = "Restore berhasil: ${summary.productCount} barang, ${summary.transactionCount} transaksi dipulihkan."
            } catch (e: Exception) {
                statusMessage.value = "Gagal memulihkan backup: ${e.localizedMessage}"
            } finally {
                isBackupBusy.value = false
            }
        }
    }

    fun refreshPairedPrinters() {
        val result = BluetoothPrinterManager.getPairedPrinters(getApplication())
        result.onSuccess { list ->
            pairedPrinters.value = list
            if (list.isEmpty()) {
                statusMessage.value = "Tidak ada perangkat Bluetooth yang terpasang. Pasangkan printer di Pengaturan Bluetooth HP."
            }
        }.onFailure { err ->
            statusMessage.value = err.localizedMessage ?: "Gagal memuat perangkat Bluetooth."
        }
    }

    fun selectPrinter(device: PairedPrinterDevice) {
        viewModelScope.launch {
            settingsRepo.updatePrinterSelection(device.name, device.address)
            statusMessage.value = "Printer aktif: ${device.name}"
        }
    }

    fun updatePrinterOptions(paperWidthMm: Int, autoPrint: Boolean) {
        viewModelScope.launch {
            settingsRepo.updatePrinterOptions(paperWidthMm, autoPrint)
        }
    }

    fun printTestPage() {
        val currentSettings = uiState.value.settings
        if (currentSettings.printerAddress.isBlank()) {
            statusMessage.value = "Pilih printer Bluetooth terlebih dahulu."
            return
        }
        viewModelScope.launch {
            isTestingPrint.value = true
            val res = BluetoothPrinterManager.printTestPage(
                context = getApplication(),
                printerAddress = currentSettings.printerAddress,
                settings = currentSettings
            )
            isTestingPrint.value = false
            res.onSuccess {
                statusMessage.value = "Tes cetak berhasil dikirim ke ${currentSettings.printerName}."
            }.onFailure { err ->
                statusMessage.value = err.localizedMessage ?: "Gagal mengirim tes cetak."
            }
        }
    }

    fun clearStatusMessage() {
        statusMessage.value = null
    }
}

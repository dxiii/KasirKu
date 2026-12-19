package com.example.data.preferences

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "kasirku_settings")

@Immutable
@Serializable
data class StoreSettings(
    val storeName: String = "Toko KasirKu",
    val storeAddress: String = "Jl. Merdeka No. 1",
    val storePhone: String = "",
    val receiptFooter: String = "Terima kasih telah berbelanja!",
    val taxEnabled: Boolean = false,
    val taxPercent: Int = 11,
    val printerName: String = "",
    val printerAddress: String = "",
    val paperWidthMm: Int = 58,
    val autoPrintReceipt: Boolean = false,
    val openingCash: Long = 0L,
    val qrisImagePath: String = "",
    val adminPinEnabled: Boolean = false,
    val adminPinHash: String = ""
)

class StoreSettingsRepository(private val context: Context) {
    private object Keys {
        val STORE_NAME = stringPreferencesKey("store_name")
        val STORE_ADDRESS = stringPreferencesKey("store_address")
        val STORE_PHONE = stringPreferencesKey("store_phone")
        val RECEIPT_FOOTER = stringPreferencesKey("receipt_footer")
        val TAX_ENABLED = booleanPreferencesKey("tax_enabled")
        val TAX_PERCENT = intPreferencesKey("tax_percent")
        val PRINTER_NAME = stringPreferencesKey("printer_name")
        val PRINTER_ADDRESS = stringPreferencesKey("printer_address")
        val PAPER_WIDTH_MM = intPreferencesKey("paper_width_mm")
        val AUTO_PRINT = booleanPreferencesKey("auto_print_receipt")
        val OPENING_CASH = longPreferencesKey("opening_cash")
        val QRIS_IMAGE_PATH = stringPreferencesKey("qris_image_path")
        val ADMIN_PIN_ENABLED = booleanPreferencesKey("admin_pin_enabled")
        val ADMIN_PIN_HASH = stringPreferencesKey("admin_pin_hash")
    }

    val settingsFlow: Flow<StoreSettings> = context.dataStore.data.map { prefs ->
        StoreSettings(
            storeName = prefs[Keys.STORE_NAME] ?: "Toko KasirKu",
            storeAddress = prefs[Keys.STORE_ADDRESS] ?: "Jl. Merdeka No. 1",
            storePhone = prefs[Keys.STORE_PHONE] ?: "",
            receiptFooter = prefs[Keys.RECEIPT_FOOTER] ?: "Terima kasih telah berbelanja!",
            taxEnabled = prefs[Keys.TAX_ENABLED] ?: false,
            taxPercent = prefs[Keys.TAX_PERCENT] ?: 11,
            printerName = prefs[Keys.PRINTER_NAME] ?: "",
            printerAddress = prefs[Keys.PRINTER_ADDRESS] ?: "",
            paperWidthMm = prefs[Keys.PAPER_WIDTH_MM] ?: 58,
            autoPrintReceipt = prefs[Keys.AUTO_PRINT] ?: false,
            openingCash = prefs[Keys.OPENING_CASH] ?: 0L,
            qrisImagePath = prefs[Keys.QRIS_IMAGE_PATH] ?: "",
            adminPinEnabled = prefs[Keys.ADMIN_PIN_ENABLED] ?: false,
            adminPinHash = prefs[Keys.ADMIN_PIN_HASH] ?: ""
        )
    }

    suspend fun getSettingsOnce(): StoreSettings = settingsFlow.first()

    suspend fun updateStoreProfile(
        storeName: String,
        storeAddress: String,
        storePhone: String,
        receiptFooter: String
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.STORE_NAME] = storeName.ifBlank { "Toko KasirKu" }
            prefs[Keys.STORE_ADDRESS] = storeAddress
            prefs[Keys.STORE_PHONE] = storePhone
            prefs[Keys.RECEIPT_FOOTER] = receiptFooter.ifBlank { "Terima kasih telah berbelanja!" }
        }
    }

    suspend fun updateTaxSettings(enabled: Boolean, percent: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.TAX_ENABLED] = enabled
            prefs[Keys.TAX_PERCENT] = percent.coerceIn(0, 100)
        }
    }

    suspend fun updatePrinterSelection(name: String, address: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PRINTER_NAME] = name
            prefs[Keys.PRINTER_ADDRESS] = address
        }
    }

    suspend fun updatePrinterOptions(paperWidthMm: Int, autoPrint: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PAPER_WIDTH_MM] = if (paperWidthMm == 80) 80 else 58
            prefs[Keys.AUTO_PRINT] = autoPrint
        }
    }

    suspend fun updateOpeningCash(amount: Long) {
        context.dataStore.edit { prefs ->
            prefs[Keys.OPENING_CASH] = amount.coerceAtLeast(0L)
        }
    }

    suspend fun updateQrisImagePath(path: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.QRIS_IMAGE_PATH] = path
        }
    }

    suspend fun updateAdminPin(enabled: Boolean, pinHash: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ADMIN_PIN_ENABLED] = enabled
            prefs[Keys.ADMIN_PIN_HASH] = if (enabled) pinHash else ""
        }
    }

    suspend fun restoreFromBackup(settings: StoreSettings, restoredQrisPath: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.STORE_NAME] = settings.storeName.ifBlank { "Toko KasirKu" }
            prefs[Keys.STORE_ADDRESS] = settings.storeAddress
            prefs[Keys.STORE_PHONE] = settings.storePhone
            prefs[Keys.RECEIPT_FOOTER] = settings.receiptFooter.ifBlank { "Terima kasih telah berbelanja!" }
            prefs[Keys.TAX_ENABLED] = settings.taxEnabled
            prefs[Keys.TAX_PERCENT] = settings.taxPercent
            prefs[Keys.PRINTER_NAME] = settings.printerName
            prefs[Keys.PRINTER_ADDRESS] = settings.printerAddress
            prefs[Keys.PAPER_WIDTH_MM] = if (settings.paperWidthMm == 80) 80 else 58
            prefs[Keys.AUTO_PRINT] = settings.autoPrintReceipt
            prefs[Keys.OPENING_CASH] = settings.openingCash
            prefs[Keys.QRIS_IMAGE_PATH] = restoredQrisPath
            prefs[Keys.ADMIN_PIN_ENABLED] = settings.adminPinEnabled
            prefs[Keys.ADMIN_PIN_HASH] = settings.adminPinHash
        }
    }
}

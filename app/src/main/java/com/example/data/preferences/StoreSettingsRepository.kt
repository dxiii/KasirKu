package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "kasirku_settings")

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
    val autoPrintReceipt: Boolean = false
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
            autoPrintReceipt = prefs[Keys.AUTO_PRINT] ?: false
        )
    }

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
}

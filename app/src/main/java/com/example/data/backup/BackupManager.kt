package com.example.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.example.data.local.ExpenseEntity
import com.example.data.local.HeldOrderEntity
import com.example.data.local.KasirDatabase
import com.example.data.local.ProductEntity
import com.example.data.local.StockMovementEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionItemEntity
import com.example.data.preferences.StoreSettings
import com.example.data.preferences.StoreSettingsRepository
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@Serializable
data class KasirBackupSnapshot(
    val version: Int = 2,
    val createdAt: Long = System.currentTimeMillis(),
    val settings: StoreSettings = StoreSettings(),
    val products: List<ProductEntity> = emptyList(),
    val transactions: List<TransactionEntity> = emptyList(),
    val transactionItems: List<TransactionItemEntity> = emptyList(),
    val heldOrders: List<HeldOrderEntity> = emptyList(),
    val stockMovements: List<StockMovementEntity> = emptyList(),
    val expenses: List<ExpenseEntity> = emptyList()
)

data class RestoreSummary(
    val productCount: Int,
    val transactionCount: Int,
    val expenseCount: Int
)

object BackupManager {
    private const val SNAPSHOT_ENTRY = "kasirku_backup.json"
    private const val QRIS_ENTRY = "qris_store.img"
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun exportBackupToZip(
        context: Context,
        uri: Uri,
        database: KasirDatabase,
        settingsRepo: StoreSettingsRepository
    ): RestoreSummary {
        val settings = settingsRepo.getSettingsOnce()
        val products = database.productDao().getAllProductsOnce()
        val transactions = database.transactionDao().getAllTransactionsOnce()
        val items = database.transactionDao().getAllTransactionItemsOnce()
        val heldOrders = database.operationsDao().getAllHeldOrdersOnce()
        val movements = database.operationsDao().getAllStockMovementsOnce()
        val expenses = database.operationsDao().getAllExpensesOnce()

        val snapshot = KasirBackupSnapshot(
            version = 2,
            createdAt = System.currentTimeMillis(),
            settings = settings,
            products = products,
            transactions = transactions,
            transactionItems = items,
            heldOrders = heldOrders,
            stockMovements = movements,
            expenses = expenses
        )

        val encoded = json.encodeToString(snapshot).toByteArray(Charsets.UTF_8)

        context.contentResolver.openOutputStream(uri)?.use { out ->
            ZipOutputStream(out).use { zos ->
                zos.putNextEntry(ZipEntry(SNAPSHOT_ENTRY))
                zos.write(encoded)
                zos.closeEntry()

                if (settings.qrisImagePath.isNotBlank()) {
                    val qrisFile = File(settings.qrisImagePath)
                    if (qrisFile.exists()) {
                        zos.putNextEntry(ZipEntry(QRIS_ENTRY))
                        qrisFile.inputStream().use { it.copyTo(zos) }
                        zos.closeEntry()
                    }
                }
            }
        } ?: throw IllegalStateException("Tidak dapat membuka file tujuan backup.")

        return RestoreSummary(
            productCount = products.size,
            transactionCount = transactions.size,
            expenseCount = expenses.size
        )
    }

    suspend fun restoreBackupFromZip(
        context: Context,
        uri: Uri,
        database: KasirDatabase,
        settingsRepo: StoreSettingsRepository
    ): RestoreSummary {
        var snapshotBytes: ByteArray? = null
        var qrisBytes: ByteArray? = null

        context.contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        when (entry.name) {
                            SNAPSHOT_ENTRY -> snapshotBytes = zis.readBytes()
                            QRIS_ENTRY -> qrisBytes = zis.readBytes()
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        } ?: throw IllegalStateException("Tidak dapat membuka file backup.")

        val rawJson = snapshotBytes?.toString(Charsets.UTF_8)
            ?: throw IllegalStateException("File backup tidak valid (kasirku_backup.json tidak ditemukan).")

        val snapshot = json.decodeFromString<KasirBackupSnapshot>(rawJson)

        val restoredQrisPath = qrisBytes?.let { bytes ->
            val dest = File(context.filesDir, "qris_store.jpg")
            FileOutputStream(dest).use { it.write(bytes) }
            dest.absolutePath
        } ?: ""

        database.withTransaction {
            val productDao = database.productDao()
            val txDao = database.transactionDao()
            val opsDao = database.operationsDao()

            txDao.deleteAllTransactions()
            productDao.deleteAllProducts()
            opsDao.deleteAllHeldOrders()
            opsDao.deleteAllStockMovements()
            opsDao.deleteAllExpenses()

            if (snapshot.products.isNotEmpty()) {
                productDao.insertProducts(snapshot.products)
            }
            if (snapshot.transactions.isNotEmpty()) {
                txDao.insertTransactions(snapshot.transactions)
            }
            if (snapshot.transactionItems.isNotEmpty()) {
                txDao.insertTransactionItems(snapshot.transactionItems)
            }
            if (snapshot.heldOrders.isNotEmpty()) {
                opsDao.insertHeldOrders(snapshot.heldOrders)
            }
            if (snapshot.stockMovements.isNotEmpty()) {
                opsDao.insertStockMovements(snapshot.stockMovements)
            }
            if (snapshot.expenses.isNotEmpty()) {
                opsDao.insertExpenses(snapshot.expenses)
            }
        }

        settingsRepo.restoreFromBackup(snapshot.settings, restoredQrisPath)

        return RestoreSummary(
            productCount = snapshot.products.size,
            transactionCount = snapshot.transactions.size,
            expenseCount = snapshot.expenses.size
        )
    }

    fun saveQrisImageOffline(context: Context, sourceUri: Uri): String {
        val destFile = File(context.filesDir, "qris_store.jpg")
        context.contentResolver.openInputStream(sourceUri)?.use { input ->
            FileOutputStream(destFile).use { output ->
                input.copyTo(output)
            }
        } ?: throw IllegalStateException("Tidak dapat membaca gambar QRIS yang dipilih.")
        return destFile.absolutePath
    }
}

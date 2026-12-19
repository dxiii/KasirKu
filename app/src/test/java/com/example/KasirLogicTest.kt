package com.example

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.importer.SpreadsheetExporter
import com.example.data.importer.SpreadsheetParser
import com.example.data.local.KasirDatabase
import com.example.data.local.ProductEntity
import com.example.data.preferences.StoreSettings
import com.example.data.repository.CartEntry
import com.example.data.repository.PosRepository
import com.example.printer.BluetoothPrinterManager
import com.example.util.FormatUtils
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class KasirLogicTest {

    private lateinit var context: Context
    private lateinit var database: KasirDatabase
    private lateinit var repository: PosRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, KasirDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = PosRepository(database)
    }

    @After
    fun teardown() {
        database.close()
    }

    @Test
    fun `xlsx export and import roundtrip preserves products and prices`() {
        val tempFile = File(context.cacheDir, "test_products.xlsx")
        val uri = Uri.fromFile(tempFile)

        val sourceProducts = listOf(
            ProductEntity(
                barcode = "8991234567890",
                name = "Kopi Susu Gula Aren",
                category = "Minuman",
                price = 18000L,
                costPrice = 9000L,
                stock = 24,
                unit = "cup"
            ),
            ProductEntity(
                barcode = "QR-SNACK-01",
                name = "Roti Bakar Coklat",
                category = "Makanan",
                price = 15000L,
                costPrice = 7500L,
                stock = 12,
                unit = "porsi"
            )
        )

        SpreadsheetExporter.exportProductsToXlsx(context, uri, sourceProducts)
        val parsed = SpreadsheetParser.parseUri(context, uri)
        val mapping = SpreadsheetParser.autoDetectMapping(parsed.headers)
        val imported = SpreadsheetParser.convertToProducts(parsed, mapping)

        assertEquals(2, imported.size)
        assertEquals("8991234567890", imported[0].barcode)
        assertEquals("Kopi Susu Gula Aren", imported[0].name)
        assertEquals(18000L, imported[0].price)
        assertEquals(9000L, imported[0].costPrice)
        assertEquals(24, imported[0].stock)
        assertEquals("QR-SNACK-01", imported[1].barcode)

        tempFile.delete()
    }

    @Test
    fun `parseRupiahAmount handles Indonesian and Excel decimal formats`() {
        assertEquals(15000L, SpreadsheetParser.parseRupiahAmount("Rp 15.000"))
        assertEquals(15000L, SpreadsheetParser.parseRupiahAmount("15.000,00"))
        assertEquals(15000L, SpreadsheetParser.parseRupiahAmount("15000.00"))
        assertEquals(2500L, SpreadsheetParser.parseRupiahAmount("2500"))
    }

    @Test
    fun `checkout decrements stock updates daily report and void restores stock`() = runTest {
        val importSummary = repository.importProducts(
            incoming = listOf(
                ProductEntity(
                    barcode = "1234567890128",
                    name = "Teh Botol",
                    category = "Minuman",
                    price = 5000L,
                    costPrice = 3000L,
                    stock = 10,
                    unit = "botol"
                )
            ),
            updateExisting = true
        )
        assertEquals(1, importSummary.insertedCount)

        val found = repository.findProductByBarcode("1234567890128")
        assertNotNull(found)

        val txWithItems = repository.completeCheckout(
            cartItems = listOf(CartEntry(found!!, 3)),
            discount = 1000L,
            taxAmount = 0L,
            paidAmount = 20000L,
            paymentMethod = "TUNAI",
            note = "Pelanggan tetap"
        )

        assertEquals(14000L, txWithItems.transaction.totalAmount)
        assertEquals(6000L, txWithItems.transaction.changeAmount)

        val afterCheckout = repository.findProductByBarcode("1234567890128")
        assertEquals(7, afterCheckout?.stock)

        val todayKey = FormatUtils.todayDateKey()
        val dailySummary = repository.getDailySummary(todayKey).first()
        assertEquals(1, dailySummary.transactionCount)
        assertEquals(14000L, dailySummary.totalRevenue)
        assertEquals(3, dailySummary.totalItems)

        val receiptText = BluetoothPrinterManager.buildPlainTextReceipt(
            txWithItems,
            StoreSettings(storeName = "Toko Maju", paperWidthMm = 58)
        )
        assertTrue(receiptText.contains("TOKO MAJU"))
        assertTrue(receiptText.contains("Teh Botol"))
        assertTrue(receiptText.contains("Kembalian"))

        repository.voidTransaction(txWithItems)
        val afterVoid = repository.findProductByBarcode("1234567890128")
        assertEquals(10, afterVoid?.stock)

        val summaryAfterVoid = repository.getDailySummary(todayKey).first()
        assertEquals(0, summaryAfterVoid.transactionCount)
        assertEquals(0L, summaryAfterVoid.totalRevenue)
    }

    @Test
    fun `findProductByBarcodeCandidates matches among multiple codes and leading zero variants`() = runTest {
        repository.importProducts(
            incoming = listOf(
                ProductEntity(
                    barcode = "0899123456789",
                    name = "Sabun Bayi",
                    category = "Perawatan",
                    price = 11000L,
                    stock = 5
                )
            ),
            updateExisting = true
        )

        // Frame has an unrelated QR code first and a 12-digit UPC-A variant second
        val matched = repository.findProductByBarcodeCandidates(
            listOf("https://promo.example.com/qr123", "899123456789")
        )
        assertNotNull(matched)
        assertEquals("Sabun Bayi", matched?.name)
    }

    @Test
    fun `wholesale pricing and item discount compute accurate subtotals`() = runTest {
        repository.importProducts(
            incoming = listOf(
                ProductEntity(
                    barcode = "8990001",
                    name = "Mie Instan",
                    category = "Makanan",
                    price = 3500L,
                    costPrice = 2500L,
                    stock = 50,
                    unit = "bks",
                    wholesalePrice = 3000L,
                    wholesaleMinQty = 5
                )
            ),
            updateExisting = true
        )
        val product = repository.findProductByBarcode("8990001")!!

        val retailEntry = CartEntry(product = product, quantity = 4, itemDiscount = 1000L)
        assertEquals(false, retailEntry.isWholesaleActive)
        assertEquals(3500L, retailEntry.effectiveUnitPrice)
        assertEquals(13000L, retailEntry.subtotal)

        val wholesaleEntry = CartEntry(product = product, quantity = 5, itemDiscount = 2000L)
        assertEquals(true, wholesaleEntry.isWholesaleActive)
        assertEquals(3000L, wholesaleEntry.effectiveUnitPrice)
        assertEquals(13000L, wholesaleEntry.subtotal)

        val tx = repository.completeCheckout(
            cartItems = listOf(wholesaleEntry),
            discount = 0L,
            taxAmount = 0L,
            paidAmount = 20000L,
            paymentMethod = "TUNAI",
            note = ""
        )
        assertEquals(13000L, tx.transaction.totalAmount)
        assertEquals(2000L, tx.items.first().itemDiscount)
        assertEquals(3000L, tx.items.first().unitPrice)
    }

    @Test
    fun `hold and resume order preserves cart entries and item discounts`() = runTest {
        val productId = repository.saveProduct(
            ProductEntity(
                barcode = "8990002",
                name = "Gula Pasir 1kg",
                category = "Sembako",
                price = 18000L,
                costPrice = 15000L,
                stock = 20
            )
        )
        val product = repository.findProductByBarcode("8990002")!!.copy(id = productId)
        val cart = listOf(CartEntry(product = product, quantity = 2, itemDiscount = 1500L))

        val heldId = repository.holdCurrentCart(
            label = "Meja 3",
            cartItems = cart,
            discountAmount = 500L,
            note = "Tunggu ambil dompet"
        )
        val heldList = repository.allHeldOrders.first()
        assertEquals(1, heldList.size)
        assertEquals(heldId, heldList.first().id)
        assertEquals(34000L, heldList.first().totalAmount)

        val decoded = repository.decodeHeldOrderItems(heldList.first())
        assertEquals(1, decoded.size)
        assertEquals(2, decoded.first().quantity)
        assertEquals(1500L, decoded.first().itemDiscount)

        repository.deleteHeldOrder(heldId)
        assertEquals(0, repository.allHeldOrders.first().size)
    }

    @Test
    fun `stock adjustments and sale void log movements accurately`() = runTest {
        val id = repository.saveProduct(
            ProductEntity(barcode = "8990003", name = "Beras 5kg", price = 72000L, stock = 10)
        )
        val p = repository.findProductByBarcode("8990003")!!.copy(id = id)

        repository.adjustStock(p, com.example.data.local.StockMovementEntity.TYPE_IN, 5, "Restok supplier")
        assertEquals(15, repository.findProductByBarcode("8990003")?.stock)

        repository.adjustStock(p, com.example.data.local.StockMovementEntity.TYPE_OUT, 2, "Rusak")
        assertEquals(13, repository.findProductByBarcode("8990003")?.stock)

        repository.adjustStock(p, com.example.data.local.StockMovementEntity.TYPE_OPNAME, 12, "Stok opname")
        assertEquals(12, repository.findProductByBarcode("8990003")?.stock)

        val movements = repository.recentStockMovements.first()
        assertEquals(3, movements.size)
        assertEquals(com.example.data.local.StockMovementEntity.TYPE_OPNAME, movements.first().type)
        assertEquals(-1, movements.first().delta)
    }

    @Test
    fun `kasbon checkout stays unpaid until settled and expenses track range`() = runTest {
        val id = repository.saveProduct(
            ProductEntity(barcode = "8990004", name = "Minyak Goreng 2L", price = 36000L, costPrice = 30000L, stock = 8)
        )
        val p = repository.findProductByBarcode("8990004")!!.copy(id = id)

        val tx = repository.completeCheckout(
            cartItems = listOf(CartEntry(p, 2)),
            discount = 0L,
            taxAmount = 0L,
            paidAmount = 0L,
            paymentMethod = "KASBON",
            note = "Bayar akhir pekan",
            customerName = "Budi Santoso"
        )
        assertEquals(com.example.data.local.TransactionEntity.PAYMENT_UNPAID, tx.transaction.paymentStatus)
        assertEquals(1, repository.unpaidKasbonTransactions.first().size)

        val receipt = BluetoothPrinterManager.buildPlainTextReceipt(tx, StoreSettings(storeName = "Warung Budi"))
        assertTrue(receipt.contains("Budi Santoso"))
        assertTrue(receipt.contains("KASBON"))

        repository.settleKasbon(tx.transaction.id, "TUNAI")
        assertEquals(0, repository.unpaidKasbonTransactions.first().size)

        val todayKey = FormatUtils.todayDateKey()
        repository.addExpense(todayKey, "Beli Kantong Plastik", 15000L, "")
        assertEquals(15000L, repository.getTotalExpensesInRange(todayKey, todayKey).first())
    }

    @Test
    fun `pin hasher validates matching pin and rejects wrong pin`() {
        val hash = com.example.util.PinHasher.hashPin("4826")
        assertTrue(com.example.util.PinHasher.verifyPin("4826", hash))
        assertEquals(false, com.example.util.PinHasher.verifyPin("1234", hash))
        assertTrue(hash.length == 64 && hash != "4826")
    }

    @Test
    fun `offline zip backup export and restore roundtrip preserves database and settings`() = runTest {
        val settingsRepo = com.example.data.preferences.StoreSettingsRepository(context)
        settingsRepo.updateStoreProfile("Toko Sejahtera", "Jl. Sudirman 10", "08123456", "Makasih!")
        settingsRepo.updateOpeningCash(250000L)

        repository.saveProduct(
            ProductEntity(
                barcode = "8990009",
                name = "Kopi Hitam",
                price = 12000L,
                costPrice = 7000L,
                stock = 30,
                wholesalePrice = 10000L,
                wholesaleMinQty = 10
            )
        )
        val todayKey = FormatUtils.todayDateKey()
        repository.addExpense(todayKey, "Bayar Listrik", 50000L, "Token")

        val backupFile = File(context.cacheDir, "kasirku_backup_test.zip")
        val uri = Uri.fromFile(backupFile)

        val exported = com.example.data.backup.BackupManager.exportBackupToZip(context, uri, database, settingsRepo)
        assertEquals(1, exported.productCount)
        assertEquals(1, exported.expenseCount)

        // Wipe in-memory DB & alter settings before restore
        database.productDao().deleteAllProducts()
        database.operationsDao().deleteAllExpenses()
        settingsRepo.updateStoreProfile("Toko Kosong", "", "", "")

        val restored = com.example.data.backup.BackupManager.restoreBackupFromZip(context, uri, database, settingsRepo)
        assertEquals(1, restored.productCount)
        assertEquals(1, restored.expenseCount)

        val restoredProduct = repository.findProductByBarcode("8990009")
        assertNotNull(restoredProduct)
        assertEquals(10000L, restoredProduct?.wholesalePrice)
        assertEquals(10, restoredProduct?.wholesaleMinQty)

        val restoredSettings = settingsRepo.getSettingsOnce()
        assertEquals("Toko Sejahtera", restoredSettings.storeName)
        assertEquals(250000L, restoredSettings.openingCash)
        backupFile.delete()
    }

    @Test
    fun `fast rupiah formatter handles zero, negative, and large amounts`() {
        assertEquals("Rp 0", FormatUtils.formatRupiah(0L))
        assertEquals("Rp 1.500", FormatUtils.formatRupiah(1500L))
        assertEquals("Rp 1.250.000", FormatUtils.formatRupiah(1250000L))
        assertEquals("-Rp 5.000", FormatUtils.formatRupiah(-5000L))
        assertEquals("1.500", FormatUtils.formatNumber(1500L))
        assertEquals("15rb", FormatUtils.formatRupiahShort(15000L))
    }

    @Test
    fun `pdf report exporter renders single page report and charts without error`() {
        val bitmap = android.graphics.Bitmap.createBitmap(595, 842, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)

        val reportData = com.example.data.importer.SalesPdfReportData(
            periodTitle = "Laporan Harian",
            dateRangeLabel = "Hari Ini • Sabtu, 19 Des 2026",
            settings = StoreSettings(storeName = "Warna Mart", storeAddress = "Desa Gucialit", openingCash = 100000L),
            summary = com.example.data.local.DailySummaryProjection(
                transactionCount = 2,
                totalItems = 5,
                totalRevenue = 85000L,
                totalCost = 50000L
            ),
            grossProfit = 35000L,
            netProfit = 25000L,
            averageOrderValue = 42500L,
            totalExpenses = 10000L,
            cashSales = 55000L,
            expectedCashInDrawer = 145000L,
            unpaidKasbon = emptyList(),
            unpaidKasbonTotal = 0L,
            expenses = listOf(
                com.example.data.local.ExpenseEntity(
                    dateKey = "2026-12-19",
                    title = "Beli Kantong",
                    amount = 10000L,
                    note = "",
                    createdAt = System.currentTimeMillis()
                )
            ),
            hourlySales = listOf(
                com.example.data.local.HourlySalesProjection(hourOfDay = 10, transactionCount = 1, totalRevenue = 55000L),
                com.example.data.local.HourlySalesProjection(hourOfDay = 14, transactionCount = 1, totalRevenue = 30000L)
            ),
            paymentBreakdown = listOf(
                com.example.data.local.PaymentBreakdownProjection("TUNAI", 1, 55000L),
                com.example.data.local.PaymentBreakdownProjection("QRIS", 1, 30000L)
            ),
            topProducts = listOf(
                com.example.data.local.TopProductProjection("Kopi Susu", 3, 55000L),
                com.example.data.local.TopProductProjection("Roti Bakar", 2, 30000L)
            ),
            transactions = emptyList(),
            includeProfit = true,
            appVersion = "1.1.1"
        )

        com.example.data.importer.ReportPdfExporter.drawSinglePageReport(canvas, reportData)
        assertEquals(595, bitmap.width)
        assertEquals(842, bitmap.height)
        bitmap.recycle()
    }
}



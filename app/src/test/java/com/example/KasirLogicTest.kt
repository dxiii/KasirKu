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
}

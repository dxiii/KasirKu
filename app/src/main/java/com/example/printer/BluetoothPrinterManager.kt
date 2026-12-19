package com.example.printer

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.local.ProductEntity
import com.example.data.local.TransactionWithItems
import com.example.data.preferences.StoreSettings
import com.example.util.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.UUID

data class PairedPrinterDevice(
    val name: String,
    val address: String
)

data class ShiftReportPrintData(
    val periodLabel: String,
    val transactionCount: Int,
    val totalItems: Int,
    val totalRevenue: Long,
    val grossProfit: Long,
    val totalExpenses: Long,
    val openingCash: Long,
    val expectedCashInDrawer: Long,
    val unpaidKasbonTotal: Long,
    val paymentLines: List<Pair<String, Long>>
)

object BluetoothPrinterManager {

    private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    fun hasBluetoothPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    @SuppressLint("MissingPermission")
    fun getPairedPrinters(context: Context): Result<List<PairedPrinterDevice>> {
        if (!hasBluetoothPermission(context)) {
            return Result.failure(SecurityException("Izin Bluetooth belum diberikan."))
        }
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter: BluetoothAdapter = manager?.adapter
            ?: return Result.failure(IllegalStateException("Perangkat tidak mendukung Bluetooth."))

        if (!adapter.isEnabled) {
            return Result.failure(IllegalStateException("Bluetooth nonaktif. Aktifkan Bluetooth terlebih dahulu."))
        }

        val devices = adapter.bondedDevices
            ?.map { device ->
                PairedPrinterDevice(
                    name = device.name?.takeIf { it.isNotBlank() } ?: "Printer (${device.address})",
                    address = device.address
                )
            }
            ?.sortedBy { it.name.lowercase() }
            ?: emptyList()

        return Result.success(devices)
    }

    suspend fun printReceipt(
        context: Context,
        printerAddress: String,
        transactionWithItems: TransactionWithItems,
        settings: StoreSettings
    ): Result<Unit> {
        val bytes = buildEscPosReceipt(transactionWithItems, settings)
        return sendBytesToPrinter(context, printerAddress, bytes)
    }

    suspend fun printTestPage(
        context: Context,
        printerAddress: String,
        settings: StoreSettings
    ): Result<Unit> {
        val bytes = buildEscPosTestPage(settings)
        return sendBytesToPrinter(context, printerAddress, bytes)
    }

    suspend fun printBarcodeLabel(
        context: Context,
        printerAddress: String,
        product: ProductEntity,
        copies: Int,
        settings: StoreSettings
    ): Result<Unit> {
        val bytes = buildEscPosBarcodeLabel(product, copies.coerceIn(1, 20), settings)
        return sendBytesToPrinter(context, printerAddress, bytes)
    }

    suspend fun printShiftReport(
        context: Context,
        printerAddress: String,
        report: ShiftReportPrintData,
        settings: StoreSettings
    ): Result<Unit> {
        val bytes = buildEscPosShiftReport(report, settings)
        return sendBytesToPrinter(context, printerAddress, bytes)
    }

    @SuppressLint("MissingPermission")
    private suspend fun sendBytesToPrinter(
        context: Context,
        printerAddress: String,
        payload: ByteArray
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (printerAddress.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Printer Bluetooth belum dipilih di Pengaturan."))
        }
        if (!hasBluetoothPermission(context)) {
            return@withContext Result.failure(SecurityException("Izin Bluetooth Connect diperlukan untuk mencetak."))
        }
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = manager?.adapter
            ?: return@withContext Result.failure(IllegalStateException("Bluetooth tidak tersedia di perangkat ini."))
        if (!adapter.isEnabled) {
            return@withContext Result.failure(IllegalStateException("Bluetooth sedang mati. Nyalakan Bluetooth lalu coba lagi."))
        }

        var socket: BluetoothSocket? = null
        try {
            val device = adapter.getRemoteDevice(printerAddress)
            try {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
                ) {
                    adapter.cancelDiscovery()
                }
            } catch (_: SecurityException) {
            }

            socket = device.createRfcommSocketToServiceRecord(SPP_UUID)
            socket.connect()

            val outputStream = socket.outputStream
            outputStream.write(payload)
            outputStream.flush()
            delay(300)
            Result.success(Unit)
        } catch (e: IOException) {
            Result.failure(
                IOException("Gagal terhubung ke printer. Pastikan printer menyala & berada dalam jangkauan (${e.localizedMessage ?: "IO Error"}).")
            )
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            try {
                socket?.close()
            } catch (_: IOException) {
            }
        }
    }

    fun buildPlainTextReceipt(
        txWithItems: TransactionWithItems,
        settings: StoreSettings
    ): String {
        val width = if (settings.paperWidthMm == 80) 48 else 32
        val tx = txWithItems.transaction
        val lineDash = "-".repeat(width)
        val lineEq = "=".repeat(width)

        return buildString {
            appendLine(centerText(settings.storeName.uppercase(), width))
            if (settings.storeAddress.isNotBlank()) {
                appendLine(centerText(settings.storeAddress, width))
            }
            if (settings.storePhone.isNotBlank()) {
                appendLine(centerText("Telp: ${settings.storePhone}", width))
            }
            appendLine(lineEq)
            appendLine(twoColumns("No:", tx.receiptNumber, width))
            appendLine(twoColumns("Tgl:", FormatUtils.formatDateTime(tx.createdAt), width))
            if (tx.customerName.isNotBlank()) {
                appendLine(twoColumns("Pelanggan:", tx.customerName, width))
            }
            val bayarLabel = if (tx.paymentStatus == "UNPAID") "${tx.paymentMethod} (BELUM LUNAS)" else tx.paymentMethod
            appendLine(twoColumns("Bayar:", bayarLabel, width))
            appendLine(lineDash)

            txWithItems.items.forEach { item ->
                appendLine(item.productName.take(width))
                val qtyPrice = "  ${item.quantity} x ${FormatUtils.formatNumber(item.unitPrice)}"
                val sub = FormatUtils.formatNumber(item.subtotal)
                appendLine(twoColumns(qtyPrice, sub, width))
                if (item.itemDiscount > 0L) {
                    appendLine(twoColumns("    Disc item", "-${FormatUtils.formatNumber(item.itemDiscount)}", width))
                }
            }

            appendLine(lineDash)
            appendLine(twoColumns("Subtotal", FormatUtils.formatRupiah(tx.subtotal), width))
            if (tx.discount > 0L) {
                appendLine(twoColumns("Diskon", "-${FormatUtils.formatRupiah(tx.discount)}", width))
            }
            if (tx.taxAmount > 0L) {
                appendLine(twoColumns("Pajak (${settings.taxPercent}%)", FormatUtils.formatRupiah(tx.taxAmount), width))
            }
            appendLine(lineEq)
            appendLine(twoColumns("TOTAL", FormatUtils.formatRupiah(tx.totalAmount), width))
            if (tx.paymentStatus == "UNPAID") {
                appendLine(twoColumns("Status", "KASBON / BELUM LUNAS", width))
            } else {
                appendLine(twoColumns(tx.paymentMethod, FormatUtils.formatRupiah(tx.paidAmount), width))
                if (tx.paymentMethod == "TUNAI") {
                    appendLine(twoColumns("Kembalian", FormatUtils.formatRupiah(tx.changeAmount), width))
                }
            }
            appendLine(lineDash)
            if (tx.note.isNotBlank()) {
                appendLine("Catatan: ${tx.note}")
                appendLine(lineDash)
            }
            appendLine(centerText(settings.receiptFooter, width))
        }
    }

    private fun buildEscPosReceipt(
        txWithItems: TransactionWithItems,
        settings: StoreSettings
    ): ByteArray {
        val width = if (settings.paperWidthMm == 80) 48 else 32
        val tx = txWithItems.transaction
        val dash = "-".repeat(width)
        val eq = "=".repeat(width)

        val out = ByteArrayOutputStream()
        fun writeRaw(vararg bytes: Int) = bytes.forEach { out.write(it) }
        fun writeText(text: String) = out.write((text + "\n").toByteArray(Charsets.ISO_8859_1))

        writeRaw(0x1B, 0x40)
        writeRaw(0x1B, 0x61, 0x01)
        writeRaw(0x1B, 0x45, 0x01)
        writeRaw(0x1D, 0x21, 0x01)
        writeText(sanitizeAscii(settings.storeName.uppercase()))
        writeRaw(0x1D, 0x21, 0x00)
        writeRaw(0x1B, 0x45, 0x00)

        if (settings.storeAddress.isNotBlank()) writeText(sanitizeAscii(settings.storeAddress))
        if (settings.storePhone.isNotBlank()) writeText("Telp: ${sanitizeAscii(settings.storePhone)}")

        writeRaw(0x1B, 0x61, 0x00)
        writeText(eq)
        writeText(twoColumns("No:", tx.receiptNumber, width))
        writeText(twoColumns("Tgl:", FormatUtils.formatDateTime(tx.createdAt), width))
        if (tx.customerName.isNotBlank()) {
            writeText(twoColumns("Pelanggan:", sanitizeAscii(tx.customerName), width))
        }
        val bayarLabel = if (tx.paymentStatus == "UNPAID") "KASBON" else tx.paymentMethod
        writeText(twoColumns("Bayar:", bayarLabel, width))
        writeText(dash)

        txWithItems.items.forEach { item ->
            writeText(sanitizeAscii(item.productName).take(width))
            val qtyPrice = "  ${item.quantity} x ${FormatUtils.formatNumber(item.unitPrice)}"
            writeText(twoColumns(qtyPrice, FormatUtils.formatNumber(item.subtotal), width))
            if (item.itemDiscount > 0L) {
                writeText(twoColumns("    Disc item", "-${FormatUtils.formatNumber(item.itemDiscount)}", width))
            }
        }

        writeText(dash)
        writeText(twoColumns("Subtotal", FormatUtils.formatRupiah(tx.subtotal), width))
        if (tx.discount > 0L) writeText(twoColumns("Diskon", "-${FormatUtils.formatRupiah(tx.discount)}", width))
        if (tx.taxAmount > 0L) writeText(twoColumns("Pajak (${settings.taxPercent}%)", FormatUtils.formatRupiah(tx.taxAmount), width))
        writeText(eq)

        writeRaw(0x1B, 0x45, 0x01)
        writeText(twoColumns("TOTAL", FormatUtils.formatRupiah(tx.totalAmount), width))
        writeRaw(0x1B, 0x45, 0x00)

        if (tx.paymentStatus == "UNPAID") {
            writeText(twoColumns("Status", "BELUM LUNAS", width))
        } else {
            writeText(twoColumns(tx.paymentMethod, FormatUtils.formatRupiah(tx.paidAmount), width))
            if (tx.paymentMethod == "TUNAI") {
                writeText(twoColumns("Kembalian", FormatUtils.formatRupiah(tx.changeAmount), width))
            }
        }

        writeText(dash)
        if (tx.note.isNotBlank()) {
            writeText("Catatan: ${sanitizeAscii(tx.note)}")
            writeText(dash)
        }

        writeRaw(0x1B, 0x61, 0x01)
        writeText(sanitizeAscii(settings.receiptFooter))
        writeText("\n\n")
        writeRaw(0x1D, 0x56, 0x42, 0x00)
        return out.toByteArray()
    }

    private fun buildEscPosBarcodeLabel(
        product: ProductEntity,
        copies: Int,
        settings: StoreSettings
    ): ByteArray {
        val width = if (settings.paperWidthMm == 80) 48 else 32
        val dash = "-".repeat(width)
        val out = ByteArrayOutputStream()
        fun writeRaw(vararg bytes: Int) = bytes.forEach { out.write(it) }
        fun writeText(text: String) = out.write((text + "\n").toByteArray(Charsets.ISO_8859_1))

        val code = sanitizeAscii(product.barcode.ifBlank { product.id.toString().padStart(6, '0') })
        // ESC/POS Code 128 Subset B prefix: {B
        val code128Payload = "{B$code".toByteArray(Charsets.ISO_8859_1)

        repeat(copies) {
            writeRaw(0x1B, 0x40)
            writeRaw(0x1B, 0x61, 0x01)
            writeRaw(0x1B, 0x45, 0x01)
            writeText(sanitizeAscii(product.name).take(width))
            writeRaw(0x1D, 0x21, 0x01)
            writeText(FormatUtils.formatRupiah(product.price))
            writeRaw(0x1D, 0x21, 0x00)
            writeRaw(0x1B, 0x45, 0x00)

            // Barcode height = 56 dots, module width = 2, HRI text below
            writeRaw(0x1D, 0x68, 56)
            writeRaw(0x1D, 0x77, 2)
            writeRaw(0x1D, 0x48, 2)
            // GS k 73 n <data>
            writeRaw(0x1D, 0x6B, 73, code128Payload.size)
            out.write(code128Payload)
            writeText("")
            writeText(dash)
            writeText("")
        }
        writeRaw(0x1D, 0x56, 0x42, 0x00)
        return out.toByteArray()
    }

    private fun buildEscPosShiftReport(
        report: ShiftReportPrintData,
        settings: StoreSettings
    ): ByteArray {
        val width = if (settings.paperWidthMm == 80) 48 else 32
        val dash = "-".repeat(width)
        val eq = "=".repeat(width)
        val out = ByteArrayOutputStream()
        fun writeRaw(vararg bytes: Int) = bytes.forEach { out.write(it) }
        fun writeText(text: String) = out.write((text + "\n").toByteArray(Charsets.ISO_8859_1))

        writeRaw(0x1B, 0x40)
        writeRaw(0x1B, 0x61, 0x01)
        writeRaw(0x1B, 0x45, 0x01)
        writeText("TUTUP KASIR / Z-REPORT")
        writeText(sanitizeAscii(settings.storeName.uppercase()))
        writeRaw(0x1B, 0x45, 0x00)
        writeText(sanitizeAscii(report.periodLabel))
        writeRaw(0x1B, 0x61, 0x00)
        writeText(eq)
        writeText(twoColumns("Dicetak:", FormatUtils.formatDateTime(System.currentTimeMillis()), width))
        writeText(twoColumns("Transaksi:", "${report.transactionCount}", width))
        writeText(twoColumns("Barang Terjual:", "${report.totalItems} qty", width))
        writeText(dash)
        writeText(twoColumns("Total Omzet", FormatUtils.formatRupiah(report.totalRevenue), width))
        writeText(twoColumns("Est. Laba Kotor", FormatUtils.formatRupiah(report.grossProfit), width))
        writeText(twoColumns("Pengeluaran", "-${FormatUtils.formatRupiah(report.totalExpenses)}", width))
        if (report.unpaidKasbonTotal > 0L) {
            writeText(twoColumns("Piutang Kasbon", FormatUtils.formatRupiah(report.unpaidKasbonTotal), width))
        }
        writeText(dash)
        report.paymentLines.forEach { (method, total) ->
            writeText(twoColumns(method, FormatUtils.formatRupiah(total), width))
        }
        writeText(eq)
        writeText(twoColumns("Modal Kas Awal", FormatUtils.formatRupiah(report.openingCash), width))
        writeRaw(0x1B, 0x45, 0x01)
        writeText(twoColumns("KAS HARUS ADA", FormatUtils.formatRupiah(report.expectedCashInDrawer), width))
        writeRaw(0x1B, 0x45, 0x00)
        writeText("\n\n")
        writeRaw(0x1D, 0x56, 0x42, 0x00)
        return out.toByteArray()
    }

    private fun buildEscPosTestPage(settings: StoreSettings): ByteArray {
        val width = if (settings.paperWidthMm == 80) 48 else 32
        val dash = "-".repeat(width)
        val out = ByteArrayOutputStream()
        fun writeRaw(vararg bytes: Int) = bytes.forEach { out.write(it) }
        fun writeText(text: String) = out.write((text + "\n").toByteArray(Charsets.ISO_8859_1))

        writeRaw(0x1B, 0x40)
        writeRaw(0x1B, 0x61, 0x01)
        writeRaw(0x1B, 0x45, 0x01)
        writeText("TES CETAK KASIRKU v2.0")
        writeRaw(0x1B, 0x45, 0x00)
        writeText(sanitizeAscii(settings.storeName))
        writeRaw(0x1B, 0x61, 0x00)
        writeText(dash)
        writeText(twoColumns("Kertas:", "${settings.paperWidthMm} mm", width))
        writeText(twoColumns("Karakter/baris:", "$width", width))
        writeText(twoColumns("Status:", "OK / SIAP", width))
        writeText(dash)
        writeRaw(0x1B, 0x61, 0x01)
        writeText("Printer thermal terhubung.")
        writeText("\n\n")
        writeRaw(0x1D, 0x56, 0x42, 0x00)
        return out.toByteArray()
    }

    private fun centerText(text: String, width: Int): String {
        val clean = text.trim()
        if (clean.length >= width) return clean.take(width)
        val pad = (width - clean.length) / 2
        return " ".repeat(pad) + clean
    }

    private fun twoColumns(left: String, right: String, width: Int): String {
        val cleanLeft = left.trimEnd()
        val cleanRight = right.trim()
        val spaces = (width - cleanLeft.length - cleanRight.length).coerceAtLeast(1)
        return if (cleanLeft.length + cleanRight.length + 1 > width) {
            val maxLeft = (width - cleanRight.length - 1).coerceAtLeast(1)
            "${cleanLeft.take(maxLeft)} $cleanRight"
        } else {
            "$cleanLeft${" ".repeat(spaces)}$cleanRight"
        }
    }

    private fun sanitizeAscii(input: String): String {
        return input.map { ch -> if (ch.code in 32..126) ch else ' ' }.joinToString("")
    }
}

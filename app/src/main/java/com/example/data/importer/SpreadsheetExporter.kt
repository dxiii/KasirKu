package com.example.data.importer

import android.content.Context
import android.net.Uri
import com.example.data.local.ProductEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionWithItems
import com.example.util.FormatUtils
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object SpreadsheetExporter {

    fun exportProductsToXlsx(context: Context, uri: Uri, products: List<ProductEntity>) {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            val rows = mutableListOf(
                listOf("Barcode", "Nama Barang", "Kategori", "Harga Jual", "Harga Modal", "Stok", "Satuan")
            )
            if (products.isEmpty()) {
                // Provide 1 clean example row in template
                rows.add(listOf("8991234567890", "Contoh Produk", "Makanan", "15000", "10000", "25", "pcs"))
            } else {
                products.forEach { p ->
                    rows.add(
                        listOf(
                            p.barcode,
                            p.name,
                            p.category,
                            p.price.toString(),
                            p.costPrice.toString(),
                            p.stock.toString(),
                            p.unit
                        )
                    )
                }
            }
            writeXlsx(out, "Produk", rows, numericCols = setOf(3, 4, 5))
        }
    }

    fun exportDailyReportToXlsx(
        context: Context,
        uri: Uri,
        dateKey: String,
        transactions: List<TransactionWithItems>
    ) {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            val rows = mutableListOf(
                listOf("No Struk", "Waktu", "Status", "Metode Bayar", "Jumlah Item", "Subtotal", "Diskon", "Pajak", "Total", "Laba Kotor", "Daftar Barang")
            )
            transactions.forEach { txWithItems ->
                val tx = txWithItems.transaction
                val itemsSummary = txWithItems.items.joinToString("; ") { "${it.productName} x${it.quantity}" }
                val profit = if (tx.status == TransactionEntity.STATUS_COMPLETED) {
                    (tx.totalAmount - tx.taxAmount - tx.totalCost).coerceAtLeast(0L)
                } else 0L

                rows.add(
                    listOf(
                        tx.receiptNumber,
                        FormatUtils.formatDateTime(tx.createdAt),
                        tx.status,
                        tx.paymentMethod,
                        tx.itemCount.toString(),
                        tx.subtotal.toString(),
                        tx.discount.toString(),
                        tx.taxAmount.toString(),
                        tx.totalAmount.toString(),
                        profit.toString(),
                        itemsSummary
                    )
                )
            }
            writeXlsx(out, "Laporan_$dateKey", rows, numericCols = setOf(4, 5, 6, 7, 8, 9))
        }
    }

    private fun writeXlsx(
        outputStream: OutputStream,
        sheetName: String,
        rows: List<List<String>>,
        numericCols: Set<Int>
    ) {
        val safeSheetName = escapeXml(sheetName.take(31))
        ZipOutputStream(outputStream).use { zos ->
            writeZipEntry(
                zos,
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
</Types>"""
            )
            writeZipEntry(
                zos,
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""
            )
            writeZipEntry(
                zos,
                "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="$safeSheetName" sheetId="1" r:id="rId1"/>
  </sheets>
</workbook>"""
            )
            writeZipEntry(
                zos,
                "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
</Relationships>"""
            )

            val sheetXml = buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
                rows.forEachIndexed { rowIdx, row ->
                    val rNum = rowIdx + 1
                    append("""<row r="$rNum">""")
                    row.forEachIndexed { colIdx, cellVal ->
                        val colRef = colIndexToLetters(colIdx) + rNum
                        val isNum = rowIdx > 0 && colIdx in numericCols && cellVal.toLongOrNull() != null
                        if (isNum) {
                            append("""<c r="$colRef"><v>${escapeXml(cellVal)}</v></c>""")
                        } else {
                            append("""<c r="$colRef" t="inlineStr"><is><t>${escapeXml(cellVal)}</t></is></c>""")
                        }
                    }
                    append("</row>")
                }
                append("</sheetData></worksheet>")
            }
            writeZipEntry(zos, "xl/worksheets/sheet1.xml", sheetXml)
        }
    }

    private fun writeZipEntry(zos: ZipOutputStream, name: String, content: String) {
        zos.putNextEntry(ZipEntry(name))
        zos.write(content.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
    }

    private fun colIndexToLetters(index: Int): String {
        var n = index + 1
        val sb = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % 26
            sb.append(('A'.code + rem).toChar())
            n = (n - 1) / 26
        }
        return sb.reverse().toString()
    }

    private fun escapeXml(input: String): String {
        return input
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }
}

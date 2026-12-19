package com.example.data.importer

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Xml
import com.example.data.local.ProductEntity
import jxl.Workbook
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.math.BigDecimal
import java.util.Locale
import java.util.zip.ZipInputStream

enum class ImportFileType {
    XLSX, XLS, CSV, SQLITE
}

data class ParsedSpreadsheet(
    val fileName: String,
    val fileType: ImportFileType,
    val availableTables: List<String> = emptyList(),
    val selectedTable: String = "",
    val headers: List<String>,
    val rows: List<List<String>>
)

data class ColumnMapping(
    val barcodeCol: Int? = null,
    val nameCol: Int? = null,
    val priceCol: Int? = null,
    val costPriceCol: Int? = null,
    val stockCol: Int? = null,
    val categoryCol: Int? = null,
    val unitCol: Int? = null,
    val hasHeaderRow: Boolean = true
)

object SpreadsheetParser {

    fun parseUri(context: Context, uri: Uri, requestedTable: String? = null): ParsedSpreadsheet {
        val fileName = resolveFileName(context, uri)
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val mime = context.contentResolver.getType(uri).orEmpty().lowercase(Locale.ROOT)

        val fileType = when {
            ext == "xlsx" || mime.contains("spreadsheetml") -> ImportFileType.XLSX
            ext == "xls" || mime.contains("ms-excel") -> ImportFileType.XLS
            ext == "db" || ext == "sqlite" || ext == "sqlite3" || mime.contains("sqlite") -> ImportFileType.SQLITE
            ext == "csv" || ext == "tsv" || ext == "txt" || mime.contains("csv") || mime.contains("text") -> ImportFileType.CSV
            else -> detectTypeByMagicBytes(context, uri)
        }

        return context.contentResolver.openInputStream(uri)?.use { stream ->
            when (fileType) {
                ImportFileType.XLSX -> parseXlsx(fileName, stream)
                ImportFileType.XLS -> parseXls(fileName, stream)
                ImportFileType.CSV -> parseCsv(fileName, stream)
                ImportFileType.SQLITE -> parseSqlite(context, fileName, stream, requestedTable)
            }
        } ?: throw IllegalStateException("Tidak dapat membuka file yang dipilih.")
    }

    private fun detectTypeByMagicBytes(context: Context, uri: Uri): ImportFileType {
        val header = ByteArray(16)
        val read = context.contentResolver.openInputStream(uri)?.use { it.read(header) } ?: 0
        if (read >= 15 && String(header, 0, 15, Charsets.US_ASCII) == "SQLite format 3") {
            return ImportFileType.SQLITE
        }
        if (read >= 4 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte()) {
            return ImportFileType.XLSX
        }
        if (read >= 4 && header[0] == 0xD0.toByte() && header[1] == 0xCF.toByte()) {
            return ImportFileType.XLS
        }
        return ImportFileType.CSV
    }

    private fun resolveFileName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val name = cursor.getString(idx)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "import_file"
    }

    private fun parseXlsx(fileName: String, inputStream: InputStream): ParsedSpreadsheet {
        val zipEntries = mutableMapOf<String, ByteArray>()
        ZipInputStream(inputStream).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val name = entry.name.trimStart('/')
                    if (name == "xl/sharedStrings.xml" ||
                        name == "xl/workbook.xml" ||
                        name == "xl/_rels/workbook.xml.rels" ||
                        name.startsWith("xl/worksheets/")
                    ) {
                        zipEntries[name] = zis.readBytes()
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val sharedStrings = zipEntries["xl/sharedStrings.xml"]?.let { parseSharedStrings(it) } ?: emptyList()
        val sheetPaths = resolveSheetPaths(zipEntries)
        val firstSheetPath = sheetPaths.firstOrNull()
            ?: zipEntries.keys.filter { it.startsWith("xl/worksheets/sheet") && it.endsWith(".xml") }.sorted().firstOrNull()
            ?: throw IllegalStateException("File Excel (.xlsx) tidak memiliki worksheet.")

        val sheetBytes = zipEntries[firstSheetPath]
            ?: throw IllegalStateException("Worksheet Excel tidak dapat dibaca.")

        val rawRows = parseSheetXml(sheetBytes, sharedStrings)
        if (rawRows.isEmpty()) {
            return ParsedSpreadsheet(fileName, ImportFileType.XLSX, headers = emptyList(), rows = emptyList())
        }

        val maxCols = rawRows.maxOfOrNull { it.size } ?: 0
        val normalized = rawRows.map { row ->
            if (row.size < maxCols) row + List(maxCols - row.size) { "" } else row
        }.filter { row -> row.any { it.isNotBlank() } }

        val headers = normalized.firstOrNull() ?: emptyList()
        val dataRows = if (normalized.size > 1) normalized.drop(1) else emptyList()
        return ParsedSpreadsheet(
            fileName = fileName,
            fileType = ImportFileType.XLSX,
            headers = headers,
            rows = dataRows
        )
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val result = mutableListOf<String>()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")

        var inSi = false
        var inT = false
        val currentText = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "si" -> {
                            inSi = true
                            currentText.clear()
                        }
                        "t" -> if (inSi) inT = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inSi && inT) {
                        currentText.append(parser.text.orEmpty())
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "t" -> inT = false
                        "si" -> {
                            result.add(currentText.toString())
                            inSi = false
                        }
                    }
                }
            }
            event = parser.next()
        }
        return result
    }

    private fun resolveSheetPaths(zipEntries: Map<String, ByteArray>): List<String> {
        val relsBytes = zipEntries["xl/_rels/workbook.xml.rels"] ?: return emptyList()
        val relMap = mutableMapOf<String, String>()
        val relParser = Xml.newPullParser()
        relParser.setInput(ByteArrayInputStream(relsBytes), "UTF-8")
        var event = relParser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && relParser.name == "Relationship") {
                val id = relParser.getAttributeValue(null, "Id")
                val target = relParser.getAttributeValue(null, "Target")
                if (!id.isNullOrBlank() && !target.isNullOrBlank()) {
                    val cleanTarget = target.trimStart('/')
                    relMap[id] = if (cleanTarget.startsWith("xl/")) cleanTarget else "xl/$cleanTarget"
                }
            }
            event = relParser.next()
        }

        val wbBytes = zipEntries["xl/workbook.xml"] ?: return relMap.values.toList()
        val orderedSheets = mutableListOf<String>()
        val wbParser = Xml.newPullParser()
        wbParser.setInput(ByteArrayInputStream(wbBytes), "UTF-8")
        var wbEvent = wbParser.eventType
        while (wbEvent != XmlPullParser.END_DOCUMENT) {
            if (wbEvent == XmlPullParser.START_TAG && wbParser.name == "sheet") {
                var rId: String? = null
                for (i in 0 until wbParser.attributeCount) {
                    if (wbParser.getAttributeName(i) == "id") {
                        rId = wbParser.getAttributeValue(i)
                    }
                }
                val path = rId?.let { relMap[it] }
                if (path != null && zipEntries.containsKey(path)) {
                    orderedSheets.add(path)
                }
            }
            wbEvent = wbParser.next()
        }
        return orderedSheets
    }

    private fun parseSheetXml(bytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")

        var currentRow = mutableMapOf<Int, String>()
        var currentColIdx = 0
        var currentType: String? = null
        var inCell = false
        var inValue = false
        var inInlineText = false
        val valueBuilder = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "row" -> {
                            currentRow = mutableMapOf()
                            currentColIdx = 0
                        }
                        "c" -> {
                            inCell = true
                            val ref = parser.getAttributeValue(null, "r")
                            currentColIdx = if (!ref.isNullOrBlank()) columnIndexFromRef(ref) else currentColIdx
                            currentType = parser.getAttributeValue(null, "t")
                            valueBuilder.clear()
                        }
                        "v" -> if (inCell) {
                            inValue = true
                            valueBuilder.clear()
                        }
                        "t" -> if (inCell) {
                            inInlineText = true
                            valueBuilder.clear()
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inCell && (inValue || inInlineText)) {
                        valueBuilder.append(parser.text.orEmpty())
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "v" -> inValue = false
                        "t" -> inInlineText = false
                        "c" -> {
                            val raw = valueBuilder.toString().trim()
                            val resolved = when (currentType) {
                                "s" -> raw.toIntOrNull()?.let { idx -> sharedStrings.getOrNull(idx) } ?: ""
                                "inlineStr", "str" -> raw
                                "b" -> if (raw == "1") "TRUE" else "FALSE"
                                else -> normalizeExcelNumericString(raw)
                            }
                            currentRow[currentColIdx] = resolved
                            currentColIdx++
                            inCell = false
                        }
                        "row" -> {
                            if (currentRow.isNotEmpty()) {
                                val maxIdx = currentRow.keys.maxOrNull() ?: 0
                                val rowList = (0..maxIdx).map { idx -> currentRow[idx].orEmpty() }
                                rows.add(rowList)
                            }
                        }
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun columnIndexFromRef(ref: String): Int {
        var col = 0
        for (ch in ref) {
            if (ch in 'A'..'Z') {
                col = col * 26 + (ch - 'A' + 1)
            } else if (ch in 'a'..'z') {
                col = col * 26 + (ch - 'a' + 1)
            } else {
                break
            }
        }
        return (col - 1).coerceAtLeast(0)
    }

    private fun normalizeExcelNumericString(raw: String): String {
        if (raw.isEmpty()) return ""
        return try {
            val bd = BigDecimal(raw)
            val stripped = bd.stripTrailingZeros()
            if (stripped.scale() <= 0) {
                stripped.toBigInteger().toString()
            } else {
                stripped.toPlainString()
            }
        } catch (_: Exception) {
            raw
        }
    }

    private fun parseXls(fileName: String, inputStream: InputStream): ParsedSpreadsheet {
        val workbook = Workbook.getWorkbook(inputStream)
        return try {
            if (workbook.numberOfSheets == 0) {
                return ParsedSpreadsheet(fileName, ImportFileType.XLS, headers = emptyList(), rows = emptyList())
            }
            val sheet = workbook.getSheet(0)
            val allRows = mutableListOf<List<String>>()
            for (r in 0 until sheet.rows) {
                val rowValues = (0 until sheet.columns).map { c ->
                    sheet.getCell(c, r).contents.orEmpty().trim()
                }
                if (rowValues.any { it.isNotBlank() }) {
                    allRows.add(rowValues)
                }
            }
            val headers = allRows.firstOrNull() ?: emptyList()
            val dataRows = if (allRows.size > 1) allRows.drop(1) else emptyList()
            ParsedSpreadsheet(
                fileName = fileName,
                fileType = ImportFileType.XLS,
                headers = headers,
                rows = dataRows
            )
        } finally {
            workbook.close()
        }
    }

    private fun parseCsv(fileName: String, inputStream: InputStream): ParsedSpreadsheet {
        val lines = BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8)).readLines()
            .mapIndexed { index, line ->
                if (index == 0) line.removePrefix("\uFEFF") else line
            }
            .filter { it.isNotBlank() }

        if (lines.isEmpty()) {
            return ParsedSpreadsheet(fileName, ImportFileType.CSV, headers = emptyList(), rows = emptyList())
        }

        val delimiter = detectDelimiter(lines.first())
        val parsedRows = lines.map { parseCsvLine(it, delimiter) }
        val maxCols = parsedRows.maxOfOrNull { it.size } ?: 0
        val normalized = parsedRows.map { row ->
            if (row.size < maxCols) row + List(maxCols - row.size) { "" } else row
        }

        val headers = normalized.firstOrNull() ?: emptyList()
        val dataRows = if (normalized.size > 1) normalized.drop(1) else emptyList()
        return ParsedSpreadsheet(
            fileName = fileName,
            fileType = ImportFileType.CSV,
            headers = headers,
            rows = dataRows
        )
    }

    private fun detectDelimiter(sampleLine: String): Char {
        val semicolons = sampleLine.count { it == ';' }
        val commas = sampleLine.count { it == ',' }
        val tabs = sampleLine.count { it == '\t' }
        return when {
            tabs >= semicolons && tabs >= commas && tabs > 0 -> '\t'
            semicolons >= commas && semicolons > 0 -> ';'
            else -> ','
        }
    }

    private fun parseCsvLine(line: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == delimiter && !inQuotes -> {
                    result.add(current.toString().trim())
                    current.clear()
                }
                else -> current.append(ch)
            }
            i++
        }
        result.add(current.toString().trim())
        return result
    }

    private fun parseSqlite(
        context: Context,
        fileName: String,
        inputStream: InputStream,
        requestedTable: String?
    ): ParsedSpreadsheet {
        val tempFile = File(context.cacheDir, "pc_db_import.sqlite")
        FileOutputStream(tempFile).use { output ->
            inputStream.copyTo(output)
        }

        return try {
            val db = SQLiteDatabase.openDatabase(
                tempFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY
            )
            db.use { sqlite ->
                val tables = mutableListOf<String>()
                sqlite.rawQuery(
                    "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' AND name NOT LIKE 'android_%' ORDER BY name",
                    null
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        tables.add(cursor.getString(0))
                    }
                }

                if (tables.isEmpty()) {
                    throw IllegalStateException("Database SQLite tidak memiliki tabel.")
                }

                val targetTable = requestedTable?.takeIf { tables.contains(it) }
                    ?: tables.firstOrNull {
                        val lower = it.lowercase(Locale.ROOT)
                        lower.contains("product") || lower.contains("barang") ||
                            lower.contains("item") || lower.contains("produk") || lower.contains("stok")
                    }
                    ?: tables.first()

                val safeTable = targetTable.replace("\"", "\"\"")
                val headers = mutableListOf<String>()
                val dataRows = mutableListOf<List<String>>()

                sqlite.rawQuery("SELECT * FROM \"$safeTable\" LIMIT 5000", null).use { cursor ->
                    for (i in 0 until cursor.columnCount) {
                        headers.add(cursor.getColumnName(i))
                    }
                    while (cursor.moveToNext()) {
                        val row = (0 until cursor.columnCount).map { col ->
                            when (cursor.getType(col)) {
                                android.database.Cursor.FIELD_TYPE_NULL -> ""
                                android.database.Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(col).toString()
                                android.database.Cursor.FIELD_TYPE_FLOAT -> normalizeExcelNumericString(cursor.getDouble(col).toString())
                                android.database.Cursor.FIELD_TYPE_STRING -> cursor.getString(col).orEmpty().trim()
                                else -> ""
                            }
                        }
                        dataRows.add(row)
                    }
                }

                ParsedSpreadsheet(
                    fileName = fileName,
                    fileType = ImportFileType.SQLITE,
                    availableTables = tables,
                    selectedTable = targetTable,
                    headers = headers,
                    rows = dataRows
                )
            }
        } finally {
            tempFile.delete()
        }
    }

    fun autoDetectMapping(headers: List<String>): ColumnMapping {
        var barcodeCol: Int? = null
        var nameCol: Int? = null
        var priceCol: Int? = null
        var costPriceCol: Int? = null
        var stockCol: Int? = null
        var categoryCol: Int? = null
        var unitCol: Int? = null

        headers.forEachIndexed { index, rawHeader ->
            val h = rawHeader.lowercase(Locale.ROOT).trim()
            when {
                barcodeCol == null && (h.contains("barcode") || h.contains("kode") || h.contains("sku") || h == "ean" || h == "qr") ->
                    barcodeCol = index
                nameCol == null && (h.contains("nama") || h.contains("name") || h.contains("produk") || h.contains("barang") || h.contains("item") || h.contains("deskripsi")) ->
                    nameCol = index
                costPriceCol == null && (h.contains("modal") || h.contains("beli") || h.contains("hpp") || h.contains("cost") || h.contains("pokok")) ->
                    costPriceCol = index
                priceCol == null && (h.contains("harga") || h.contains("price") || h.contains("jual") || h.contains("tarif")) ->
                    priceCol = index
                stockCol == null && (h.contains("stok") || h.contains("stock") || h.contains("qty") || h.contains("jumlah") || h.contains("sisa")) ->
                    stockCol = index
                categoryCol == null && (h.contains("kategori") || h.contains("category") || h.contains("jenis") || h.contains("grup")) ->
                    categoryCol = index
                unitCol == null && (h.contains("satuan") || h.contains("unit") || h == "uom") ->
                    unitCol = index
            }
        }

        // Fallback if headers look generic or missing: col 0 = barcode/name, col 1 = price
        if (nameCol == null && headers.isNotEmpty()) {
            nameCol = if (barcodeCol == 0 && headers.size > 1) 1 else 0
        }
        if (priceCol == null && headers.size > 1) {
            priceCol = headers.indices.firstOrNull { it != nameCol && it != barcodeCol }
        }

        return ColumnMapping(
            barcodeCol = barcodeCol,
            nameCol = nameCol,
            priceCol = priceCol,
            costPriceCol = costPriceCol,
            stockCol = stockCol,
            categoryCol = categoryCol,
            unitCol = unitCol,
            hasHeaderRow = true
        )
    }

    fun convertToProducts(
        spreadsheet: ParsedSpreadsheet,
        mapping: ColumnMapping
    ): List<ProductEntity> {
        val rowsToProcess = if (mapping.hasHeaderRow) {
            spreadsheet.rows
        } else {
            listOf(spreadsheet.headers) + spreadsheet.rows
        }

        val nameIdx = mapping.nameCol ?: return emptyList()
        val priceIdx = mapping.priceCol ?: return emptyList()

        return rowsToProcess.mapNotNull { row ->
            val name = row.getOrNull(nameIdx)?.trim().orEmpty()
            if (name.isBlank()) return@mapNotNull null

            val barcode = mapping.barcodeCol?.let { row.getOrNull(it)?.trim().orEmpty() }.orEmpty()
            val price = parseRupiahAmount(row.getOrNull(priceIdx).orEmpty())
            val costPrice = mapping.costPriceCol?.let { parseRupiahAmount(row.getOrNull(it).orEmpty()) } ?: 0L
            val stock = mapping.stockCol?.let { parseStockInt(row.getOrNull(it).orEmpty()) } ?: 0
            val category = mapping.categoryCol?.let { row.getOrNull(it)?.trim() }.orEmpty().ifBlank { "Umum" }
            val unit = mapping.unitCol?.let { row.getOrNull(it)?.trim() }.orEmpty().ifBlank { "pcs" }

            ProductEntity(
                barcode = barcode,
                name = name,
                category = category,
                price = price,
                costPrice = costPrice,
                stock = stock,
                unit = unit
            )
        }
    }

    fun parseRupiahAmount(raw: String): Long {
        val cleaned = raw.trim()
            .replace("Rp", "", ignoreCase = true)
            .replace("IDR", "", ignoreCase = true)
            .trim()
        if (cleaned.isEmpty()) return 0L

        // Strip trailing decimal fraction like .00 or ,00 (2 digits or .0)
        val withoutFraction = cleaned
            .replace(Regex("[.,]0{1,2}$"), "")
            .replace(".", "")
            .replace(",", "")
            .replace(Regex("[^0-9]"), "")

        return withoutFraction.toLongOrNull() ?: 0L
    }

    private fun parseStockInt(raw: String): Int {
        val cleaned = raw.trim().replace(Regex("[.,]0+$"), "")
        return cleaned.toIntOrNull() ?: cleaned.toDoubleOrNull()?.toInt() ?: 0
    }
}

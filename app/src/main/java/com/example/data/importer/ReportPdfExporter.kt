package com.example.data.importer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.example.data.local.DailySummaryProjection
import com.example.data.local.ExpenseEntity
import com.example.data.local.HourlySalesProjection
import com.example.data.local.PaymentBreakdownProjection
import com.example.data.local.TopProductProjection
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionWithItems
import com.example.data.preferences.StoreSettings
import com.example.util.FormatUtils

data class SalesPdfReportData(
    val periodTitle: String,
    val dateRangeLabel: String,
    val settings: StoreSettings,
    val summary: DailySummaryProjection,
    val grossProfit: Long,
    val netProfit: Long,
    val averageOrderValue: Long,
    val totalExpenses: Long,
    val cashSales: Long,
    val expectedCashInDrawer: Long,
    val unpaidKasbon: List<TransactionWithItems>,
    val unpaidKasbonTotal: Long,
    val expenses: List<ExpenseEntity>,
    val hourlySales: List<HourlySalesProjection>,
    val paymentBreakdown: List<PaymentBreakdownProjection>,
    val topProducts: List<TopProductProjection>,
    val transactions: List<TransactionWithItems>,
    val includeProfit: Boolean = true,
    val appVersion: String = "1.1.1"
)

/**
 * Generates a crisp, single-page A4 executive sales report PDF using Android's built-in
 * PdfDocument vector Canvas (zero third-party dependencies, razor-sharp charts at any zoom).
 */
object ReportPdfExporter {
    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 28f
    private const val CONTENT_W = PAGE_WIDTH - MARGIN * 2

    private val COLOR_PRIMARY = Color.parseColor("#0B6452")
    private val COLOR_PRIMARY_LIGHT = Color.parseColor("#149B7C")
    private val COLOR_MINT_BG = Color.parseColor("#EDF7F4")
    private val COLOR_MINT_BORDER = Color.parseColor("#B6E2D5")
    private val COLOR_AMBER = Color.parseColor("#D97706")
    private val COLOR_AMBER_BG = Color.parseColor("#FEF3C7")
    private val COLOR_ROSE = Color.parseColor("#DC2626")
    private val COLOR_ROSE_BG = Color.parseColor("#FEE2E2")
    private val COLOR_INK = Color.parseColor("#0F172A")
    private val COLOR_BODY = Color.parseColor("#334155")
    private val COLOR_MUTED = Color.parseColor("#64748B")
    private val COLOR_BORDER = Color.parseColor("#E2E8F0")
    private val COLOR_ZEBRA = Color.parseColor("#F8FAFC")
    private val COLOR_WHITE = Color.WHITE

    private val CHART_PALETTE = intArrayOf(
        Color.parseColor("#0B6452"), // Emerald
        Color.parseColor("#0EA5E9"), // Sky Blue
        Color.parseColor("#D97706"), // Amber
        Color.parseColor("#7C3AED"), // Violet
        Color.parseColor("#EC4899")  // Rose
    )

    fun exportSalesReportPdf(
        context: Context,
        uri: Uri,
        data: SalesPdfReportData
    ) {
        val document = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
        val page = document.startPage(pageInfo)

        try {
            drawSinglePageReport(page.canvas, data)
            document.finishPage(page)

            context.contentResolver.openOutputStream(uri)?.use { out ->
                document.writeTo(out)
            } ?: throw IllegalStateException("Tidak dapat membuka file PDF tujuan.")
        } finally {
            document.close()
        }
    }

    internal fun drawSinglePageReport(canvas: Canvas, data: SalesPdfReportData) {
        // Clean white sheet background
        canvas.drawColor(COLOR_WHITE)

        val voidedTx = data.transactions.filter { it.transaction.status == TransactionEntity.STATUS_VOIDED }
        val voidedTotal = voidedTx.sumOf { it.transaction.totalAmount }

        drawHeaderBanner(canvas, data, top = 24f, height = 74f)
        drawKpiRow(canvas, data, voidedTx.size, top = 110f, height = 64f)

        val chartGap = 10f
        val leftColW = 312f
        val rightColW = CONTENT_W - leftColW - chartGap
        val leftX = MARGIN
        val rightX = MARGIN + leftColW + chartGap

        // Row 2: Vector Bar Chart (Hourly) & Donut Chart (Payment Breakdown)
        drawHourlySalesCard(canvas, data.hourlySales, leftX, 186f, leftColW, 158f)
        drawPaymentDonutCard(canvas, data.paymentBreakdown, data.summary.totalRevenue, rightX, 186f, rightColW, 158f)

        // Row 3: Top Products Table & Cash Reconciliation Card
        drawTopProductsCard(canvas, data.topProducts, data.summary.totalRevenue, leftX, 356f, leftColW, 182f)
        drawCashReconciliationCard(
            canvas = canvas,
            data = data,
            voidedCount = voidedTx.size,
            voidedTotal = voidedTotal,
            x = rightX,
            y = 356f,
            w = rightColW,
            h = 182f
        )

        // Row 4: Expenses & Unpaid Kasbon side-by-side
        val halfGap = 10f
        val halfW = (CONTENT_W - halfGap) / 2f
        drawExpensesCard(canvas, data.expenses, data.totalExpenses, MARGIN, 550f, halfW, 98f)
        drawKasbonCard(canvas, data.unpaidKasbon, data.unpaidKasbonTotal, MARGIN + halfW + halfGap, 550f, halfW, 98f)

        // Row 5: Recent Transactions Summary Strip
        drawRecentTransactionsCard(canvas, data.transactions, MARGIN, 660f, CONTENT_W, 136f)

        // Footer
        drawFooter(canvas, data, y = 812f)
    }

    private fun drawHeaderBanner(canvas: Canvas, data: SalesPdfReportData, top: Float, height: Float) {
        val rect = RectF(MARGIN, top, MARGIN + CONTENT_W, top + height)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_PRIMARY }
        canvas.drawRoundRect(rect, 10f, 10f, bgPaint)

        // Decorative emerald strip on right edge
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_PRIMARY_LIGHT
            alpha = 90
        }
        canvas.drawCircle(rect.right - 22f, rect.top + 12f, 52f, accentPaint)

        val storePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_WHITE
            textSize = 17f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D1FAE5")
            textSize = 8.5f
        }

        val storeTitle = ellipsize(data.settings.storeName.ifBlank { "Toko KasirKu" }, storePaint, 300f)
        canvas.drawText(storeTitle, rect.left + 18f, rect.top + 30f, storePaint)

        val addressLine = listOf(data.settings.storeAddress, data.settings.storePhone)
            .filter { it.isNotBlank() }
            .joinToString("  •  ")
            .ifBlank { "Point of Sale Offline" }
        canvas.drawText(ellipsize(addressLine, subPaint, 310f), rect.left + 18f, rect.top + 46f, subPaint)

        val generatedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#A7F3D0")
            textSize = 7.5f
        }
        canvas.drawText(
            "Dibuat: ${FormatUtils.formatDateTime(System.currentTimeMillis())}",
            rect.left + 18f,
            rect.top + 60f,
            generatedPaint
        )

        // Right report badge
        val badgeText = "LAPORAN PENJUALAN"
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_PRIMARY
            textSize = 7.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val badgeW = badgePaint.measureText(badgeText) + 18f
        val badgeRect = RectF(rect.right - 18f - badgeW, rect.top + 14f, rect.right - 18f, rect.top + 31f)
        canvas.drawRoundRect(badgeRect, 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_WHITE })
        canvas.drawText(badgeText, badgeRect.left + 9f, badgeRect.top + 11.2f, badgePaint)

        val periodPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_WHITE
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(data.periodTitle, rect.right - 18f, rect.top + 48f, periodPaint)

        val rangePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D1FAE5")
            textSize = 8.2f
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(ellipsize(data.dateRangeLabel, rangePaint, 195f), rect.right - 18f, rect.top + 61f, rangePaint)
    }

    private fun drawKpiRow(canvas: Canvas, data: SalesPdfReportData, voidedCount: Int, top: Float, height: Float) {
        val gap = 8f
        val cardW = (CONTENT_W - gap * 3) / 4f
        val marginPct = if (data.summary.totalRevenue > 0L) {
            ((data.netProfit.toDouble() / data.summary.totalRevenue.toDouble()) * 100.0)
        } else 0.0

        drawSingleKpi(
            canvas = canvas,
            x = MARGIN,
            y = top,
            w = cardW,
            h = height,
            label = "TOTAL OMZET",
            value = FormatUtils.formatRupiah(data.summary.totalRevenue),
            sub = "Rata-rata ${FormatUtils.formatRupiah(data.averageOrderValue)}",
            highlighted = true,
            accentColor = COLOR_PRIMARY
        )
        drawSingleKpi(
            canvas = canvas,
            x = MARGIN + (cardW + gap),
            y = top,
            w = cardW,
            h = height,
            label = "LABA BERSIH",
            value = if (data.includeProfit) FormatUtils.formatRupiah(data.netProfit) else "Terkunci PIN",
            sub = if (data.includeProfit) {
                "Margin ${String.format("%.1f", marginPct)}% • Kotor ${FormatUtils.formatRupiahShort(data.grossProfit)}"
            } else {
                "Dilindungi PIN Admin"
            },
            highlighted = false,
            accentColor = COLOR_PRIMARY_LIGHT
        )
        drawSingleKpi(
            canvas = canvas,
            x = MARGIN + (cardW + gap) * 2,
            y = top,
            w = cardW,
            h = height,
            label = "TRANSAKSI & ITEM",
            value = "${data.summary.transactionCount} trx • ${data.summary.totalItems} pcs",
            sub = if (voidedCount > 0) "$voidedCount transaksi dibatalkan" else "Semua transaksi aktif",
            highlighted = false,
            accentColor = Color.parseColor("#0EA5E9")
        )
        drawSingleKpi(
            canvas = canvas,
            x = MARGIN + (cardW + gap) * 3,
            y = top,
            w = cardW,
            h = height,
            label = "EST. KAS DI LACI",
            value = FormatUtils.formatRupiah(data.expectedCashInDrawer),
            sub = "Modal ${FormatUtils.formatRupiahShort(data.settings.openingCash)} • Keluar ${FormatUtils.formatRupiahShort(data.totalExpenses)}",
            highlighted = false,
            accentColor = COLOR_AMBER
        )
    }

    private fun drawSingleKpi(
        canvas: Canvas,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        label: String,
        value: String,
        sub: String,
        highlighted: Boolean,
        accentColor: Int
    ) {
        val rect = RectF(x, y, x + w, y + h)
        canvas.drawRoundRect(
            rect,
            8f,
            8f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (highlighted) COLOR_MINT_BG else COLOR_WHITE }
        )
        canvas.drawRoundRect(
            rect,
            8f,
            8f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 0.8f
                color = if (highlighted) COLOR_MINT_BORDER else COLOR_BORDER
            }
        )
        // Top accent bar
        canvas.drawRoundRect(
            RectF(x + 10f, y, x + 38f, y + 3f),
            2f,
            2f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
        )

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 6.8f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.04f
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (highlighted) COLOR_PRIMARY else COLOR_INK
            textSize = 11.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 7f
        }

        canvas.drawText(label, x + 10f, y + 18f, labelPaint)
        canvas.drawText(ellipsize(value, valuePaint, w - 20f), x + 10f, y + 37f, valuePaint)
        canvas.drawText(ellipsize(sub, subPaint, w - 20f), x + 10f, y + 52f, subPaint)
    }

    private fun drawCardShell(canvas: Canvas, title: String, subtitle: String?, x: Float, y: Float, w: Float, h: Float) {
        val rect = RectF(x, y, x + w, y + h)
        canvas.drawRoundRect(rect, 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_WHITE })
        canvas.drawRoundRect(
            rect,
            8f,
            8f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 0.8f
                color = COLOR_BORDER
            }
        )
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 9.2f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(title, x + 12f, y + 18f, titlePaint)

        if (!subtitle.isNullOrBlank()) {
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_MUTED
                textSize = 7.2f
                textAlign = Paint.Align.RIGHT
            }
            canvas.drawText(subtitle, x + w - 12f, y + 18f, subPaint)
        }
        canvas.drawLine(
            x + 12f,
            y + 24f,
            x + w - 12f,
            y + 24f,
            Paint().apply { color = COLOR_BORDER; strokeWidth = 0.6f }
        )
    }

    private fun drawHourlySalesCard(
        canvas: Canvas,
        hourlySales: List<HourlySalesProjection>,
        x: Float,
        y: Float,
        w: Float,
        h: Float
    ) {
        val peak = hourlySales.maxByOrNull { it.totalRevenue }
        val peakSub = if (peak != null && peak.totalRevenue > 0L) {
            "Puncak ${String.format("%02d:00", peak.hourOfDay)} (${FormatUtils.formatRupiahShort(peak.totalRevenue)})"
        } else {
            "24 jam"
        }
        drawCardShell(canvas, "Grafik Penjualan Per Jam", peakSub, x, y, w, h)

        val plotLeft = x + 38f
        val plotRight = x + w - 12f
        val plotTop = y + 38f
        val plotBottom = y + h - 22f
        val plotW = plotRight - plotLeft
        val plotH = plotBottom - plotTop

        val maxRev = (peak?.totalRevenue ?: 0L).coerceAtLeast(1L)
        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BORDER
            strokeWidth = 0.6f
            pathEffect = DashPathEffect(floatArrayOf(3f, 3f), 0f)
        }
        val axisLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 6.5f
            textAlign = Paint.Align.RIGHT
        }

        // Horizontal gridlines (0%, 50%, 100%)
        listOf(0f, 0.5f, 1f).forEach { frac ->
            val gy = plotBottom - plotH * frac
            canvas.drawLine(plotLeft, gy, plotRight, gy, gridPaint)
            val tickVal = if (peak == null || peak.totalRevenue == 0L) 0L else (maxRev * frac).toLong()
            canvas.drawText(FormatUtils.formatRupiahShort(tickVal), plotLeft - 5f, gy + 2.2f, axisLabelPaint)
        }

        val byHour = hourlySales.associateBy { it.hourOfDay }
        val slots = 24
        val gap = 2.4f
        val barW = ((plotW - gap * (slots - 1)) / slots).coerceAtLeast(3f)
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F1F5F9") }
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_PRIMARY }
        val peakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_AMBER }
        val xLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 6.4f
            textAlign = Paint.Align.CENTER
        }

        for (hr in 0 until slots) {
            val bx = plotLeft + hr * (barW + gap)
            canvas.drawRoundRect(RectF(bx, plotTop, bx + barW, plotBottom), 2f, 2f, trackPaint)
            val rev = byHour[hr]?.totalRevenue ?: 0L
            if (rev > 0L) {
                val ratio = (rev.toFloat() / maxRev.toFloat()).coerceIn(0.05f, 1f)
                val barH = plotH * ratio
                val isPeak = peak != null && peak.hourOfDay == hr && peak.totalRevenue > 0L
                canvas.drawRoundRect(
                    RectF(bx, plotBottom - barH, bx + barW, plotBottom),
                    2f,
                    2f,
                    if (isPeak) peakPaint else barPaint
                )
            }
            if (hr in listOf(0, 4, 8, 12, 16, 20, 23)) {
                canvas.drawText(String.format("%02d", hr), bx + barW / 2f, plotBottom + 11f, xLabelPaint)
            }
        }

        if (hourlySales.isEmpty()) {
            val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_MUTED
                textSize = 8f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("Belum ada penjualan pada periode ini", plotLeft + plotW / 2f, plotTop + plotH / 2f, emptyPaint)
        }
    }

    private fun drawPaymentDonutCard(
        canvas: Canvas,
        breakdown: List<PaymentBreakdownProjection>,
        totalRevenue: Long,
        x: Float,
        y: Float,
        w: Float,
        h: Float
    ) {
        drawCardShell(canvas, "Metode Pembayaran", "${breakdown.size} metode", x, y, w, h)

        if (breakdown.isEmpty() || totalRevenue <= 0L) {
            val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_MUTED
                textSize = 8f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("Belum ada data", x + w / 2f, y + h / 2f + 10f, emptyPaint)
            return
        }

        val cx = x + 52f
        val cy = y + 84f
        val radius = 32f
        val oval = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
        val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 14f
        }

        val totalSum = breakdown.sumOf { it.totalRevenue }.coerceAtLeast(1L)
        var startAngle = -90f
        breakdown.forEachIndexed { idx, item ->
            val sweep = (item.totalRevenue.toFloat() / totalSum.toFloat()) * 360f
            arcPaint.color = CHART_PALETTE[idx % CHART_PALETTE.size]
            canvas.drawArc(oval, startAngle, sweep.coerceAtLeast(1.5f), false, arcPaint)
            startAngle += sweep
        }

        // Center donut label
        val centerTopPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 6f
            textAlign = Paint.Align.CENTER
        }
        val centerValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 8f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("TOTAL", cx, cy - 2f, centerTopPaint)
        canvas.drawText(FormatUtils.formatRupiahShort(totalSum), cx, cy + 8f, centerValPaint)

        // Right-side legend
        val legendX = x + 98f
        val maxLegendW = x + w - legendX - 10f
        var ly = y + 42f
        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 7.4f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val detailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 6.7f
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)

        breakdown.take(5).forEachIndexed { idx, item ->
            val pct = (item.totalRevenue * 100.0 / totalSum.toDouble())
            dotPaint.color = CHART_PALETTE[idx % CHART_PALETTE.size]
            canvas.drawCircle(legendX + 4f, ly - 2.5f, 3.2f, dotPaint)
            canvas.drawText(
                ellipsize("${item.paymentMethod} (${item.transactionCount}x)", namePaint, maxLegendW - 12f),
                legendX + 11f,
                ly,
                namePaint
            )
            canvas.drawText(
                ellipsize("${FormatUtils.formatRupiah(item.totalRevenue)} • ${String.format("%.0f", pct)}%", detailPaint, maxLegendW - 12f),
                legendX + 11f,
                ly + 9f,
                detailPaint
            )
            ly += 22f
        }
    }

    private fun drawTopProductsCard(
        canvas: Canvas,
        products: List<TopProductProjection>,
        totalRevenue: Long,
        x: Float,
        y: Float,
        w: Float,
        h: Float
    ) {
        val displayed = products.take(8)
        drawCardShell(canvas, "Produk Terlaris", "Top ${displayed.size}", x, y, w, h)

        val tableTop = y + 32f
        val rowH = 16.5f
        val thPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 6.6f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("#", x + 14f, tableTop + 7f, thPaint)
        canvas.drawText("NAMA BARANG", x + 29f, tableTop + 7f, thPaint)
        thPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("QTY", x + w - 98f, tableTop + 7f, thPaint)
        canvas.drawText("OMZET", x + w - 12f, tableTop + 7f, thPaint)

        if (displayed.isEmpty()) {
            val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_MUTED
                textSize = 8f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("Belum ada produk terjual", x + w / 2f, y + h / 2f + 12f, emptyPaint)
            return
        }

        val maxItemRev = displayed.maxOf { it.totalRevenue }.coerceAtLeast(1L)
        val zebraPaint = Paint().apply { color = COLOR_ZEBRA }
        val rankPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_PRIMARY
            textSize = 7.2f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 7.4f
        }
        val qtyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BODY
            textSize = 7.2f
            textAlign = Paint.Align.RIGHT
        }
        val revPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 7.2f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val barTrack = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_MINT_BG }
        val barFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_PRIMARY_LIGHT }

        var ry = tableTop + 12f
        displayed.forEachIndexed { idx, p ->
            if (idx % 2 == 0) {
                canvas.drawRoundRect(RectF(x + 8f, ry, x + w - 8f, ry + rowH), 3f, 3f, zebraPaint)
            }
            val textY = ry + 10.5f
            canvas.drawText("${idx + 1}", x + 14f, textY, rankPaint)
            canvas.drawText(ellipsize(p.productName, namePaint, 146f), x + 29f, textY, namePaint)
            canvas.drawText("${p.totalQuantity}", x + w - 98f, textY, qtyPaint)

            // Inline mini revenue bar
            val shareLeft = x + w - 92f
            val shareW = 30f
            val ratio = (p.totalRevenue.toFloat() / maxItemRev.toFloat()).coerceIn(0.08f, 1f)
            canvas.drawRoundRect(RectF(shareLeft, ry + 6.5f, shareLeft + shareW, ry + 10f), 2f, 2f, barTrack)
            canvas.drawRoundRect(RectF(shareLeft, ry + 6.5f, shareLeft + shareW * ratio, ry + 10f), 2f, 2f, barFill)

            canvas.drawText(FormatUtils.formatRupiah(p.totalRevenue), x + w - 12f, textY, revPaint)
            ry += rowH
        }
    }

    private fun drawCashReconciliationCard(
        canvas: Canvas,
        data: SalesPdfReportData,
        voidedCount: Int,
        voidedTotal: Long,
        x: Float,
        y: Float,
        w: Float,
        h: Float
    ) {
        drawCardShell(canvas, "Rekonsiliasi Kas & Status", null, x, y, w, h)

        var cy = y + 40f
        cy = drawKeyValueRow(canvas, "Modal Awal Laci", FormatUtils.formatRupiah(data.settings.openingCash), x, cy, w, COLOR_BODY)
        cy = drawKeyValueRow(canvas, "Penjualan Tunai Lunas", "+ ${FormatUtils.formatRupiah(data.cashSales)}", x, cy, w, COLOR_PRIMARY)
        cy = drawKeyValueRow(canvas, "Pengeluaran Operasional", "- ${FormatUtils.formatRupiah(data.totalExpenses)}", x, cy, w, COLOR_ROSE)

        // Highlighted drawer estimate row
        val boxRect = RectF(x + 10f, cy - 3f, x + w - 10f, cy + 17f)
        canvas.drawRoundRect(boxRect, 5f, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_MINT_BG })
        val boldLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_PRIMARY
            textSize = 7.6f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val boldVal = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_PRIMARY
            textSize = 8.2f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("Estimasi Kas Laci", x + 16f, cy + 10f, boldLabel)
        canvas.drawText(FormatUtils.formatRupiah(data.expectedCashInDrawer), x + w - 16f, cy + 10f, boldVal)

        cy += 28f
        canvas.drawLine(x + 12f, cy - 6f, x + w - 12f, cy - 6f, Paint().apply { color = COLOR_BORDER; strokeWidth = 0.6f })

        if (data.includeProfit) {
            cy = drawKeyValueRow(canvas, "Laba Kotor", FormatUtils.formatRupiah(data.grossProfit), x, cy + 4f, w, COLOR_BODY)
        }
        cy = drawKeyValueRow(
            canvas,
            "Kasbon Belum Lunas (${data.unpaidKasbon.size})",
            FormatUtils.formatRupiah(data.unpaidKasbonTotal),
            x,
            cy,
            w,
            if (data.unpaidKasbonTotal > 0L) COLOR_AMBER else COLOR_MUTED
        )
        drawKeyValueRow(
            canvas,
            "Dibatalkan / Void ($voidedCount)",
            FormatUtils.formatRupiah(voidedTotal),
            x,
            cy,
            w,
            if (voidedCount > 0) COLOR_ROSE else COLOR_MUTED
        )
    }

    private fun drawKeyValueRow(
        canvas: Canvas,
        label: String,
        value: String,
        x: Float,
        y: Float,
        w: Float,
        valueColor: Int
    ): Float {
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_MUTED; textSize = 7.2f }
        val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = valueColor
            textSize = 7.4f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(ellipsize(label, labelPaint, w * 0.56f), x + 12f, y + 6f, labelPaint)
        canvas.drawText(ellipsize(value, valPaint, w * 0.42f), x + w - 12f, y + 6f, valPaint)
        return y + 17.5f
    }

    private fun drawExpensesCard(
        canvas: Canvas,
        expenses: List<ExpenseEntity>,
        totalExpenses: Long,
        x: Float,
        y: Float,
        w: Float,
        h: Float
    ) {
        drawCardShell(canvas, "Pengeluaran Toko", FormatUtils.formatRupiah(totalExpenses), x, y, w, h)
        if (expenses.isEmpty()) {
            val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_MUTED
                textSize = 7.6f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("Tidak ada pengeluaran tercatat", x + w / 2f, y + 64f, emptyPaint)
            return
        }

        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_INK; textSize = 7.3f }
        val amtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_ROSE
            textSize = 7.3f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        var ry = y + 39f
        expenses.take(4).forEach { e ->
            canvas.drawText(ellipsize("${e.title} (${e.dateKey})", namePaint, w - 95f), x + 12f, ry, namePaint)
            canvas.drawText(FormatUtils.formatRupiah(e.amount), x + w - 12f, ry, amtPaint)
            ry += 15f
        }
    }

    private fun drawKasbonCard(
        canvas: Canvas,
        unpaidKasbon: List<TransactionWithItems>,
        totalKasbon: Long,
        x: Float,
        y: Float,
        w: Float,
        h: Float
    ) {
        drawCardShell(canvas, "Piutang / Kasbon Belum Lunas", FormatUtils.formatRupiah(totalKasbon), x, y, w, h)
        if (unpaidKasbon.isEmpty()) {
            val okPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_PRIMARY
                textSize = 7.8f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("Semua transaksi sudah lunas", x + w / 2f, y + 64f, okPaint)
            return
        }

        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_INK; textSize = 7.3f }
        val amtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_AMBER
            textSize = 7.3f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        var ry = y + 39f
        unpaidKasbon.take(4).forEach { k ->
            val tx = k.transaction
            val cust = tx.customerName.ifBlank { "Pelanggan" }
            canvas.drawText(ellipsize("$cust • ${tx.dateKey}", namePaint, w - 95f), x + 12f, ry, namePaint)
            canvas.drawText(FormatUtils.formatRupiah(tx.totalAmount), x + w - 12f, ry, amtPaint)
            ry += 15f
        }
    }

    private fun drawRecentTransactionsCard(
        canvas: Canvas,
        transactions: List<TransactionWithItems>,
        x: Float,
        y: Float,
        w: Float,
        h: Float
    ) {
        val shown = transactions.take(6)
        val sub = if (transactions.size > 6) {
            "Menampilkan 6 terbaru dari ${transactions.size} transaksi"
        } else {
            "${transactions.size} transaksi"
        }
        drawCardShell(canvas, "Ringkasan Transaksi", sub, x, y, w, h)

        val thY = y + 37f
        val thPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 6.6f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("NO. STRUK", x + 12f, thY, thPaint)
        canvas.drawText("WAKTU", x + 118f, thY, thPaint)
        canvas.drawText("PELANGGAN / ITEM", x + 188f, thY, thPaint)
        canvas.drawText("METODE", x + 336f, thY, thPaint)
        canvas.drawText("STATUS", x + 402f, thY, thPaint)
        thPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("TOTAL", x + w - 12f, thY, thPaint)

        if (shown.isEmpty()) {
            val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_MUTED
                textSize = 8f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("Belum ada riwayat transaksi pada periode ini", x + w / 2f, y + 86f, emptyPaint)
            return
        }

        val zebraPaint = Paint().apply { color = COLOR_ZEBRA }
        val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_BODY; textSize = 7f }
        val monoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 6.9f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val totalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 7.2f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 6.2f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }

        var ry = thY + 6f
        val rowH = 14.5f
        shown.forEachIndexed { idx, twi ->
            val tx = twi.transaction
            if (idx % 2 == 0) {
                canvas.drawRoundRect(RectF(x + 8f, ry, x + w - 8f, ry + rowH), 2f, 2f, zebraPaint)
            }
            val ty = ry + 9.8f
            canvas.drawText(ellipsize(tx.receiptNumber, monoPaint, 100f), x + 12f, ty, monoPaint)
            canvas.drawText(FormatUtils.formatTimeOnly(tx.createdAt), x + 118f, ty, cellPaint)
            val custInfo = if (tx.customerName.isNotBlank()) "${tx.customerName} (${tx.itemCount} item)" else "${tx.itemCount} item"
            canvas.drawText(ellipsize(custInfo, cellPaint, 140f), x + 188f, ty, cellPaint)
            canvas.drawText(tx.paymentMethod, x + 336f, ty, cellPaint)

            val isVoid = tx.status == TransactionEntity.STATUS_VOIDED
            val isUnpaid = !isVoid && tx.paymentStatus == TransactionEntity.PAYMENT_UNPAID
            val statusLabel = when {
                isVoid -> "BATAL"
                isUnpaid -> "KASBON"
                else -> "LUNAS"
            }
            pillPaint.color = when {
                isVoid -> COLOR_ROSE_BG
                isUnpaid -> COLOR_AMBER_BG
                else -> COLOR_MINT_BG
            }
            pillTextPaint.color = when {
                isVoid -> COLOR_ROSE
                isUnpaid -> COLOR_AMBER
                else -> COLOR_PRIMARY
            }
            val pillRect = RectF(x + 400f, ry + 2.3f, x + 448f, ry + rowH - 2.3f)
            canvas.drawRoundRect(pillRect, 4f, 4f, pillPaint)
            canvas.drawText(statusLabel, pillRect.centerX(), ty - 0.3f, pillTextPaint)

            totalPaint.color = if (isVoid) COLOR_MUTED else COLOR_INK
            canvas.drawText(FormatUtils.formatRupiah(tx.totalAmount), x + w - 12f, ty, totalPaint)
            ry += rowH
        }
    }

    private fun drawFooter(canvas: Canvas, data: SalesPdfReportData, y: Float) {
        canvas.drawLine(MARGIN, y - 8f, MARGIN + CONTENT_W, y - 8f, Paint().apply { color = COLOR_BORDER; strokeWidth = 0.6f })
        val leftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_MUTED; textSize = 7f }
        val rightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 7f
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(
            "KasirKu v${data.appVersion}  •  Laporan Penjualan Offline Otomatis  •  ${data.settings.storeName}",
            MARGIN,
            y + 2f,
            leftPaint
        )
        canvas.drawText("Halaman 1 / 1", MARGIN + CONTENT_W, y + 2f, rightPaint)
    }

    private fun ellipsize(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        val ellipsis = "…"
        var end = text.length
        while (end > 0 && paint.measureText(text.substring(0, end) + ellipsis) > maxWidth) {
            end--
        }
        return if (end <= 0) ellipsis else text.substring(0, end) + ellipsis
    }
}

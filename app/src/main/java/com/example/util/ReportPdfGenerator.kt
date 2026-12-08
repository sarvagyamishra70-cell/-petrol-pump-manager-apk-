package com.example.util

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.TextPaint
import android.text.TextUtils
import com.example.data.model.AppSettingsEntity
import com.example.data.model.PumpReportData
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import kotlin.math.max

object ReportPdfGenerator {
  private const val EXPORTS_DIR = "exports"
  private const val PAGE_WIDTH = 595 // A4 width in points (72 dpi)
  private const val PAGE_HEIGHT = 842 // A4 height in points (72 dpi)
  private const val MARGIN_H = 36f
  private const val MARGIN_TOP = 36f
  private const val MARGIN_BOTTOM = 46f
  private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN_H * 2)
  private const val MAX_CONTENT_Y = PAGE_HEIGHT - MARGIN_BOTTOM

  // Crisp print-friendly palette
  private val COLOR_NAVY = Color.rgb(15, 23, 42)
  private val COLOR_ORANGE = Color.rgb(234, 88, 12)
  private val COLOR_BLUE = Color.rgb(29, 78, 216)
  private val COLOR_EMERALD = Color.rgb(5, 150, 105)
  private val COLOR_CRIMSON = Color.rgb(220, 38, 38)
  private val COLOR_TEXT_PRIMARY = Color.rgb(15, 23, 42)
  private val COLOR_TEXT_MUTED = Color.rgb(71, 85, 105)
  private val COLOR_BORDER = Color.rgb(203, 213, 225)
  private val COLOR_BG_SUBTLE = Color.rgb(248, 250, 252)
  private val COLOR_BG_HEADER = Color.rgb(241, 245, 249)
  private val COLOR_BG_TOTAL = Color.rgb(255, 247, 237)
  private val COLOR_AMBER_BG = Color.rgb(255, 247, 237)
  private val COLOR_AMBER_BORDER = Color.rgb(253, 186, 116)

  fun buildPdfFileName(report: PumpReportData): String {
    val startKey = DateTimeUtils.dateKey(report.startMillis)
    val endKey = DateTimeUtils.dateKey(report.endMillis)
    val dateSuffix = if (startKey == endKey) startKey else "${startKey}_to_${endKey}"
    return "FuelDesk_${report.period.name.lowercase()}_$dateSuffix.pdf"
  }

  fun createShareablePdfFile(
    context: Context,
    report: PumpReportData,
    settings: AppSettingsEntity,
  ): File {
    val exportsDir = File(context.cacheDir, EXPORTS_DIR).apply { mkdirs() }
    cleanupOldExports(exportsDir)
    val file = File(exportsDir, buildPdfFileName(report))
    FileOutputStream(file).use { fos ->
      writeReportPdf(report = report, settings = settings, outputStream = fos)
      fos.flush()
    }
    return file
  }

  fun writeReportPdf(
    report: PumpReportData,
    settings: AppSettingsEntity,
    outputStream: OutputStream,
  ) {
    val document = PdfDocument()
    val renderer = PdfRenderer(document, report, settings)
    try {
      renderer.render()
      document.writeTo(outputStream)
    } finally {
      document.close()
    }
  }

  private fun cleanupOldExports(exportsDir: File) {
    runCatching {
      val cutoff = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
      exportsDir.listFiles()?.forEach { file ->
        if (file.isFile && file.name.endsWith(".pdf", ignoreCase = true) && file.lastModified() < cutoff) {
          file.delete()
        }
      }
    }
  }

  private class PdfRenderer(
    private val document: PdfDocument,
    private val report: PumpReportData,
    private val settings: AppSettingsEntity,
  ) {
    private val stationName = settings.stationName.trim().ifEmpty { "My Petrol Pump" }
    private val currency = FormatUtils.INR_SYMBOL
    private val generatedAtText = DateTimeUtils.formatDateTime(System.currentTimeMillis())
    private val dateRangeText =
      if (DateTimeUtils.dateKey(report.startMillis) == DateTimeUtils.dateKey(report.endMillis)) {
        DateTimeUtils.formatDate(report.startMillis)
      } else {
        "${DateTimeUtils.formatDate(report.startMillis)} – ${DateTimeUtils.formatDate(report.endMillis)}"
      }

    private var currentPage: PdfDocument.Page? = null
    private var canvas: Canvas = Canvas()
    private var pageNumber = 0
    private var cursorY = MARGIN_TOP

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 0.8f
      }
    private val titlePaint =
      TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_TEXT_PRIMARY
        textSize = 18f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
    private val subtitlePaint =
      TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_TEXT_MUTED
        textSize = 10f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
      }
    private val sectionHeaderPaint =
      TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_NAVY
        textSize = 12f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
    private val bodyPaint =
      TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_TEXT_PRIMARY
        textSize = 9.5f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
      }
    private val bodyBoldPaint =
      TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_TEXT_PRIMARY
        textSize = 9.5f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
    private val kpiLabelPaint =
      TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_TEXT_MUTED
        textSize = 8.5f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
    private val kpiValuePaint =
      TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_TEXT_PRIMARY
        textSize = 14f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
    private val footerPaint =
      TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_TEXT_MUTED
        textSize = 8f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
      }

    fun render() {
      startNewPage(isFirstPage = true)
      drawReportHeader()
      drawExecutiveSummaryKpis()
      drawEstimatedProfitSummarySection()
      drawFuelSalesTable()
      drawPaymentMethodTable()
      drawExpensesSection()
      drawDeliveriesSection()
      drawFuelStockSummarySection()
      drawTankStockSection()
      finishCurrentPage()
    }

    private fun startNewPage(isFirstPage: Boolean) {
      finishCurrentPage()
      pageNumber += 1
      val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
      currentPage = document.startPage(pageInfo).also { page ->
        canvas = page.canvas
        canvas.drawColor(Color.WHITE)
      }
      cursorY = MARGIN_TOP
      if (!isFirstPage) {
        drawContinuationHeader()
      }
    }

    private fun finishCurrentPage() {
      val page = currentPage ?: return
      val footerTopY = PAGE_HEIGHT - 28f
      strokePaint.color = COLOR_BORDER
      strokePaint.strokeWidth = 0.7f
      canvas.drawLine(MARGIN_H, footerTopY - 8f, PAGE_WIDTH - MARGIN_H, footerTopY - 8f, strokePaint)

      drawEllipsizedText(
        text = "$stationName • ${report.period.displayName} Report ($dateRangeText)",
        x = MARGIN_H,
        y = footerTopY + 4f,
        maxWidth = CONTENT_WIDTH * 0.62f,
        paint = footerPaint,
      )
      val rightFooter = "Generated $generatedAtText • Page $pageNumber"
      val rightWidth = footerPaint.measureText(rightFooter)
      canvas.drawText(rightFooter, PAGE_WIDTH - MARGIN_H - rightWidth, footerTopY + 4f, footerPaint)

      document.finishPage(page)
      currentPage = null
    }

    private fun ensureSpace(requiredHeight: Float, onNewPage: (() -> Unit)? = null) {
      if (cursorY + requiredHeight > MAX_CONTENT_Y) {
        startNewPage(isFirstPage = false)
        onNewPage?.invoke()
      }
    }

    private fun drawContinuationHeader() {
      fillPaint.color = COLOR_BG_SUBTLE
      val rect = RectF(MARGIN_H, cursorY, PAGE_WIDTH - MARGIN_H, cursorY + 24f)
      canvas.drawRoundRect(rect, 4f, 4f, fillPaint)
      fillPaint.color = COLOR_ORANGE
      canvas.drawRect(MARGIN_H, cursorY, MARGIN_H + 3f, cursorY + 24f, fillPaint)

      drawEllipsizedText(
        text = "$stationName — ${report.period.displayName} Report (Continued)",
        x = MARGIN_H + 10f,
        y = cursorY + 15.5f,
        maxWidth = CONTENT_WIDTH - 140f,
        paint = bodyBoldPaint,
      )
      val dateW = subtitlePaint.measureText(dateRangeText)
      canvas.drawText(dateRangeText, PAGE_WIDTH - MARGIN_H - 8f - dateW, cursorY + 15.5f, subtitlePaint)
      cursorY += 34f
    }

    private fun drawReportHeader() {
      val headerHeight = 76f
      val rect = RectF(MARGIN_H, cursorY, PAGE_WIDTH - MARGIN_H, cursorY + headerHeight)

      fillPaint.color = COLOR_BG_HEADER
      canvas.drawRoundRect(rect, 6f, 6f, fillPaint)
      strokePaint.color = COLOR_BORDER
      strokePaint.strokeWidth = 0.8f
      canvas.drawRoundRect(rect, 6f, 6f, strokePaint)

      // Accent stripe on left
      fillPaint.color = COLOR_ORANGE
      canvas.drawRect(MARGIN_H, cursorY + 4f, MARGIN_H + 4.5f, cursorY + headerHeight - 4f, fillPaint)

      // Business Name
      drawEllipsizedText(
        text = stationName,
        x = MARGIN_H + 14f,
        y = cursorY + 25f,
        maxWidth = CONTENT_WIDTH - 160f,
        paint = titlePaint,
      )

      // Period badge on top-right
      val badgeText = "${report.period.displayName.uppercase()} REPORT"
      val badgePaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
          color = Color.WHITE
          textSize = 8.5f
          typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
      val badgeTextW = badgePaint.measureText(badgeText)
      val badgeW = badgeTextW + 16f
      val badgeH = 19f
      val badgeX = PAGE_WIDTH - MARGIN_H - 12f - badgeW
      val badgeY = cursorY + 11f
      fillPaint.color = COLOR_NAVY
      canvas.drawRoundRect(RectF(badgeX, badgeY, badgeX + badgeW, badgeY + badgeH), 4f, 4f, fillPaint)
      canvas.drawText(badgeText, badgeX + 8f, badgeY + 12.5f, badgePaint)

      // Report subtitle & period date
      drawEllipsizedText(
        text = "Fuel Station Performance & Financial Summary",
        x = MARGIN_H + 14f,
        y = cursorY + 42f,
        maxWidth = CONTENT_WIDTH - 24f,
        paint = subtitlePaint,
      )

      drawEllipsizedText(
        text = "Reporting Period: ${report.period.displayName}  •  Date: $dateRangeText",
        x = MARGIN_H + 14f,
        y = cursorY + 60f,
        maxWidth = CONTENT_WIDTH - 24f,
        paint = bodyBoldPaint,
      )

      cursorY += headerHeight + 14f
    }

    private fun drawExecutiveSummaryKpis() {
      val cardGap = 10f
      val cardWidth = (CONTENT_WIDTH - cardGap) / 2f
      val cardHeight = 52f
      ensureSpace(22f + cardHeight * 2 + cardGap + 14f)

      drawSectionTitle("Executive Summary")

      val netBalance = report.totalSalesAmount - report.totalExpensesAmount
      val cards =
        listOf(
          Triple(
            "TOTAL SALES",
            FormatUtils.formatCurrency(report.totalSalesAmount, currency),
            "${report.salesCount} sale entries",
          ) to COLOR_ORANGE,
          Triple(
            "TOTAL FUEL SOLD",
            FormatUtils.formatLitres(report.totalLitresSold),
            "Petrol & Diesel combined",
          ) to COLOR_BLUE,
          Triple(
            "TOTAL EXPENSES",
            FormatUtils.formatCurrency(report.totalExpensesAmount, currency),
            "${report.expensesCount} expense entries",
          ) to COLOR_CRIMSON,
          Triple(
            "NET OPERATING BALANCE",
            FormatUtils.formatCurrency(netBalance, currency),
            "Total Sales minus Expenses",
          ) to if (netBalance >= 0.0) COLOR_EMERALD else COLOR_CRIMSON,
        )

      cards.forEachIndexed { index, (triple, accentColor) ->
        val col = index % 2
        val row = index / 2
        val left = MARGIN_H + col * (cardWidth + cardGap)
        val top = cursorY + row * (cardHeight + cardGap)
        val rect = RectF(left, top, left + cardWidth, top + cardHeight)

        fillPaint.color = COLOR_BG_SUBTLE
        canvas.drawRoundRect(rect, 5f, 5f, fillPaint)
        strokePaint.color = COLOR_BORDER
        strokePaint.strokeWidth = 0.7f
        canvas.drawRoundRect(rect, 5f, 5f, strokePaint)

        // Small top accent dot/bar
        fillPaint.color = accentColor
        canvas.drawRect(left + 10f, top + 9f, left + 13f, top + cardHeight - 9f, fillPaint)

        drawEllipsizedText(triple.first, left + 20f, top + 16f, cardWidth - 28f, kpiLabelPaint)
        val valPaint = TextPaint(kpiValuePaint).apply { color = COLOR_TEXT_PRIMARY }
        drawEllipsizedText(triple.second, left + 20f, top + 33f, cardWidth - 28f, valPaint)
        drawEllipsizedText(triple.third, left + 20f, top + 45f, cardWidth - 28f, footerPaint)
      }

      cursorY += cardHeight * 2 + cardGap + 14f
    }

    private fun drawEstimatedProfitSummarySection() {
      val profit = report.profitSummary
      val cardGap = 10f
      val cardWidth = (CONTENT_WIDTH - cardGap) / 2f
      val cardHeight = 48f
      val rowH = 21f
      // Ensure space for title + notice + 2 KPI highlight cards + summary table header & first rows
      ensureSpace(24f + 28f + cardHeight + 10f + rowH * 4 + 14f)

      drawSectionTitle("Estimated Profit Summary")

      val noteText =
        when {
          !profit.hasAnyConfiguredMargin ->
            "Note: No dealer margins configured yet (calculated at ₹0.00/L). Estimated Net Earnings = Fuel Earnings + Other Income − Expenses."
          profit.hasMultipleMarginRatesInPeriod ->
            "Note: Multiple dealer margins applied during this period; each day uses its active margin. Net = Fuel Earnings + Other Income − Expenses."
          else ->
            "Calculated from Fuel Litres Sold × Configured Dealer Margin + Other Income − Total Expenses."
        }
      val noteRect = RectF(MARGIN_H, cursorY, PAGE_WIDTH - MARGIN_H, cursorY + 24f)
      fillPaint.color = COLOR_AMBER_BG
      canvas.drawRoundRect(noteRect, 4f, 4f, fillPaint)
      strokePaint.color = COLOR_AMBER_BORDER
      strokePaint.strokeWidth = 0.6f
      canvas.drawRoundRect(noteRect, 4f, 4f, strokePaint)
      drawEllipsizedText(noteText, MARGIN_H + 8f, cursorY + 15f, CONTENT_WIDTH - 16f, footerPaint)
      cursorY += 30f

      val highlightCards =
        listOf(
          Triple(
            "ESTIMATED NET EARNINGS",
            FormatUtils.formatCurrency(profit.estimatedNetEarnings, currency),
            "Fuel Earnings + Other Income − Expenses",
          ) to if (profit.estimatedNetEarnings >= 0.0) COLOR_EMERALD else COLOR_CRIMSON,
          Triple(
            "TOTAL FUEL EARNINGS",
            FormatUtils.formatCurrency(profit.totalFuelEarnings, currency),
            "Petrol + Diesel margin earnings",
          ) to COLOR_ORANGE,
        )

      highlightCards.forEachIndexed { col, (triple, accentColor) ->
        val left = MARGIN_H + col * (cardWidth + cardGap)
        val top = cursorY
        val rect = RectF(left, top, left + cardWidth, top + cardHeight)

        fillPaint.color = COLOR_BG_SUBTLE
        canvas.drawRoundRect(rect, 5f, 5f, fillPaint)
        strokePaint.color = COLOR_BORDER
        strokePaint.strokeWidth = 0.7f
        canvas.drawRoundRect(rect, 5f, 5f, strokePaint)

        fillPaint.color = accentColor
        canvas.drawRect(left + 10f, top + 8f, left + 13f, top + cardHeight - 8f, fillPaint)

        drawEllipsizedText(triple.first, left + 20f, top + 15f, cardWidth - 28f, kpiLabelPaint)
        val valPaint = TextPaint(kpiValuePaint).apply { color = COLOR_TEXT_PRIMARY }
        drawEllipsizedText(triple.second, left + 20f, top + 31f, cardWidth - 28f, valPaint)
        drawEllipsizedText(triple.third, left + 20f, top + 42f, cardWidth - 28f, footerPaint)
      }
      cursorY += cardHeight + 10f

      // Structured Profit Breakdown Table
      val colWidths =
        floatArrayOf(CONTENT_WIDTH * 0.34f, CONTENT_WIDTH * 0.42f, CONTENT_WIDTH * 0.24f)
      val aligns = arrayOf(Paint.Align.LEFT, Paint.Align.LEFT, Paint.Align.RIGHT)

      fun drawProfitSummaryHeader() {
        drawTableRow(
          cells = listOf("Profit Component", "Calculation / Details", "Amount"),
          colWidths = colWidths,
          aligns = aligns,
          rowHeight = rowH,
          backgroundColor = COLOR_BG_HEADER,
          isHeader = true,
        )
      }

      drawProfitSummaryHeader()
      val summaryRows =
        listOf(
          Triple(
            "Petrol Earnings",
            "${FormatUtils.formatLitres(profit.petrolLitresSold)} × ${FormatUtils.formatMarginRate(profit.petrolEffectiveAverageMargin)}",
            FormatUtils.formatCurrency(profit.petrolEarnings, currency),
          ),
          Triple(
            "Diesel Earnings",
            "${FormatUtils.formatLitres(profit.dieselLitresSold)} × ${FormatUtils.formatMarginRate(profit.dieselEffectiveAverageMargin)}",
            FormatUtils.formatCurrency(profit.dieselEarnings, currency),
          ),
          Triple(
            "Total Fuel Earnings",
            "Petrol Earnings + Diesel Earnings",
            FormatUtils.formatCurrency(profit.totalFuelEarnings, currency),
          ),
          Triple(
            "Other Income",
            "${profit.otherIncomeEntries.size} recorded entries",
            FormatUtils.formatCurrency(profit.otherIncome, currency),
          ),
          Triple(
            "Total Expenses",
            "${report.expensesCount} recorded entries",
            FormatUtils.formatCurrency(profit.totalExpenses, currency),
          ),
        )

      summaryRows.forEachIndexed { idx, (label, detail, amount) ->
        ensureSpace(rowH) {
          drawSectionTitle("Estimated Profit Summary (cont.)")
          drawProfitSummaryHeader()
        }
        drawTableRow(
          cells = listOf(label, detail, amount),
          colWidths = colWidths,
          aligns = aligns,
          rowHeight = rowH,
          backgroundColor = if (idx % 2 == 0) Color.WHITE else COLOR_BG_SUBTLE,
          isBold = label == "Total Fuel Earnings",
        )
      }

      ensureSpace(rowH) {
        drawSectionTitle("Estimated Profit Summary (cont.)")
        drawProfitSummaryHeader()
      }
      drawTableRow(
        cells =
          listOf(
            "Estimated Net Earnings",
            "Total Fuel Earnings + Other Income − Total Expenses",
            FormatUtils.formatCurrency(profit.estimatedNetEarnings, currency),
          ),
        colWidths = colWidths,
        aligns = aligns,
        rowHeight = rowH + 2f,
        backgroundColor = COLOR_BG_TOTAL,
        isBold = true,
      )
      cursorY += 12f

      // Other Income Breakdown (when present)
      if (profit.otherIncomeEntries.isNotEmpty()) {
        val oiColWidths =
          floatArrayOf(
            CONTENT_WIDTH * 0.20f,
            CONTENT_WIDTH * 0.34f,
            CONTENT_WIDTH * 0.22f,
            CONTENT_WIDTH * 0.24f,
          )
        val oiAligns =
          arrayOf(Paint.Align.LEFT, Paint.Align.LEFT, Paint.Align.RIGHT, Paint.Align.LEFT)
        ensureSpace(24f + rowH * 2)
        drawSectionTitle("Other Income Breakdown")
        fun drawOiHeader() {
          drawTableRow(
            cells = listOf("Date", "Source", "Amount", "Note"),
            colWidths = oiColWidths,
            aligns = oiAligns,
            rowHeight = rowH,
            backgroundColor = COLOR_BG_HEADER,
            isHeader = true,
          )
        }
        drawOiHeader()
        profit.otherIncomeEntries.forEachIndexed { idx, entry ->
          ensureSpace(rowH) {
            drawSectionTitle("Other Income Breakdown (cont.)")
            drawOiHeader()
          }
          drawTableRow(
            cells =
              listOf(
                DateTimeUtils.formatDate(entry.dateMillis),
                entry.source,
                FormatUtils.formatCurrency(entry.amount, currency),
                entry.note.ifBlank { "—" },
              ),
            colWidths = oiColWidths,
            aligns = oiAligns,
            rowHeight = rowH,
            backgroundColor = if (idx % 2 == 0) Color.WHITE else COLOR_BG_SUBTLE,
          )
        }
        cursorY += 12f
      }

      // Daily Profit Breakdown (matching Profit Calculator screen)
      if (profit.dailyRows.isNotEmpty()) {
        val dailyRowH = 20f
        ensureSpace(24f + dailyRowH * 2)
        drawSectionTitle("Daily Profit Breakdown")
        val dailyColWidths =
          floatArrayOf(
            CONTENT_WIDTH * 0.13f,
            CONTENT_WIDTH * 0.10f,
            CONTENT_WIDTH * 0.11f,
            CONTENT_WIDTH * 0.10f,
            CONTENT_WIDTH * 0.11f,
            CONTENT_WIDTH * 0.11f,
            CONTENT_WIDTH * 0.11f,
            CONTENT_WIDTH * 0.11f,
            CONTENT_WIDTH * 0.12f,
          )
        val dailyAligns =
          arrayOf(
            Paint.Align.LEFT,
            Paint.Align.RIGHT,
            Paint.Align.RIGHT,
            Paint.Align.RIGHT,
            Paint.Align.RIGHT,
            Paint.Align.RIGHT,
            Paint.Align.RIGHT,
            Paint.Align.RIGHT,
            Paint.Align.RIGHT,
          )
        fun drawDailyHeader() {
          drawTableRow(
            cells =
              listOf(
                "Date",
                "Petrol L",
                "Petrol ₹",
                "Diesel L",
                "Diesel ₹",
                "Fuel Earn",
                "Other Inc",
                "Expenses",
                "Est. Net",
              ),
            colWidths = dailyColWidths,
            aligns = dailyAligns,
            rowHeight = dailyRowH + 2f,
            backgroundColor = COLOR_BG_HEADER,
            isHeader = true,
          )
        }
        drawDailyHeader()
        profit.dailyRows.forEachIndexed { idx, row ->
          ensureSpace(dailyRowH) {
            drawSectionTitle("Daily Profit Breakdown (cont.)")
            drawDailyHeader()
          }
          drawTableRow(
            cells =
              listOf(
                DateTimeUtils.formatShortDate(row.dateMillis),
                FormatUtils.formatLitresNumber(row.petrolLitresSold),
                FormatUtils.formatCurrency(row.petrolEarnings, currency),
                FormatUtils.formatLitresNumber(row.dieselLitresSold),
                FormatUtils.formatCurrency(row.dieselEarnings, currency),
                FormatUtils.formatCurrency(row.totalFuelEarnings, currency),
                FormatUtils.formatCurrency(row.otherIncome, currency),
                FormatUtils.formatCurrency(row.expenses, currency),
                FormatUtils.formatCurrency(row.estimatedNetEarnings, currency),
              ),
            colWidths = dailyColWidths,
            aligns = dailyAligns,
            rowHeight = dailyRowH,
            backgroundColor = if (idx % 2 == 0) Color.WHITE else COLOR_BG_SUBTLE,
          )
        }
        ensureSpace(dailyRowH + 2f) {
          drawSectionTitle("Daily Profit Breakdown (cont.)")
          drawDailyHeader()
        }
        drawTableRow(
          cells =
            listOf(
              "TOTAL",
              FormatUtils.formatLitresNumber(profit.petrolLitresSold),
              FormatUtils.formatCurrency(profit.petrolEarnings, currency),
              FormatUtils.formatLitresNumber(profit.dieselLitresSold),
              FormatUtils.formatCurrency(profit.dieselEarnings, currency),
              FormatUtils.formatCurrency(profit.totalFuelEarnings, currency),
              FormatUtils.formatCurrency(profit.otherIncome, currency),
              FormatUtils.formatCurrency(profit.totalExpenses, currency),
              FormatUtils.formatCurrency(profit.estimatedNetEarnings, currency),
            ),
          colWidths = dailyColWidths,
          aligns = dailyAligns,
          rowHeight = dailyRowH + 2f,
          backgroundColor = COLOR_BG_TOTAL,
          isBold = true,
        )
        cursorY += 12f
      }

      // Configured Dealer Margin Schedule (when configured)
      if (profit.marginHistory.isNotEmpty()) {
        val mColWidths =
          floatArrayOf(
            CONTENT_WIDTH * 0.24f,
            CONTENT_WIDTH * 0.22f,
            CONTENT_WIDTH * 0.22f,
            CONTENT_WIDTH * 0.32f,
          )
        val mAligns =
          arrayOf(Paint.Align.LEFT, Paint.Align.RIGHT, Paint.Align.RIGHT, Paint.Align.LEFT)
        ensureSpace(24f + rowH * 2)
        drawSectionTitle("Dealer Margin Schedule")
        fun drawMarginHeader() {
          drawTableRow(
            cells = listOf("Effective From", "Petrol Margin", "Diesel Margin", "Note"),
            colWidths = mColWidths,
            aligns = mAligns,
            rowHeight = rowH,
            backgroundColor = COLOR_BG_HEADER,
            isHeader = true,
          )
        }
        drawMarginHeader()
        profit.marginHistory.forEachIndexed { idx, cfg ->
          ensureSpace(rowH) {
            drawSectionTitle("Dealer Margin Schedule (cont.)")
            drawMarginHeader()
          }
          drawTableRow(
            cells =
              listOf(
                DateTimeUtils.formatDate(cfg.effectiveFromMillis),
                FormatUtils.formatMarginRate(cfg.petrolMarginPerLitre),
                FormatUtils.formatMarginRate(cfg.dieselMarginPerLitre),
                cfg.note.ifBlank { "—" },
              ),
            colWidths = mColWidths,
            aligns = mAligns,
            rowHeight = rowH,
            backgroundColor = if (idx % 2 == 0) Color.WHITE else COLOR_BG_SUBTLE,
          )
        }
        cursorY += 12f
      }
    }

    private fun drawFuelSalesTable() {
      val rowH = 22f
      ensureSpace(24f + rowH * 4 + 14f)
      drawSectionTitle("Fuel Sales Breakdown")

      val colWidths =
        floatArrayOf(
          CONTENT_WIDTH * 0.28f,
          CONTENT_WIDTH * 0.24f,
          CONTENT_WIDTH * 0.22f,
          CONTENT_WIDTH * 0.26f,
        )
      val aligns =
        arrayOf(Paint.Align.LEFT, Paint.Align.RIGHT, Paint.Align.RIGHT, Paint.Align.RIGHT)

      drawTableRow(
        cells = listOf("Fuel Type", "Volume Sold", "Avg Rate / L", "Sales Amount"),
        colWidths = colWidths,
        aligns = aligns,
        rowHeight = rowH,
        backgroundColor = COLOR_BG_HEADER,
        isHeader = true,
      )

      val petrolAvg =
        if (report.petrolLitresSold > 0.0) {
          FormatUtils.formatCurrency(report.petrolSalesAmount / report.petrolLitresSold, currency)
        } else {
          "—"
        }
      drawTableRow(
        cells =
          listOf(
            "Petrol",
            FormatUtils.formatLitres(report.petrolLitresSold),
            petrolAvg,
            FormatUtils.formatCurrency(report.petrolSalesAmount, currency),
          ),
        colWidths = colWidths,
        aligns = aligns,
        rowHeight = rowH,
        backgroundColor = Color.WHITE,
      )

      val dieselAvg =
        if (report.dieselLitresSold > 0.0) {
          FormatUtils.formatCurrency(report.dieselSalesAmount / report.dieselLitresSold, currency)
        } else {
          "—"
        }
      drawTableRow(
        cells =
          listOf(
            "Diesel",
            FormatUtils.formatLitres(report.dieselLitresSold),
            dieselAvg,
            FormatUtils.formatCurrency(report.dieselSalesAmount, currency),
          ),
        colWidths = colWidths,
        aligns = aligns,
        rowHeight = rowH,
        backgroundColor = COLOR_BG_SUBTLE,
      )

      drawTableRow(
        cells =
          listOf(
            "Total Fuel Sales",
            FormatUtils.formatLitres(report.totalLitresSold),
            "—",
            FormatUtils.formatCurrency(report.totalSalesAmount, currency),
          ),
        colWidths = colWidths,
        aligns = aligns,
        rowHeight = rowH,
        backgroundColor = COLOR_BG_TOTAL,
        isBold = true,
      )

      cursorY += 14f
    }

    private fun drawPaymentMethodTable() {
      val rowH = 21f
      ensureSpace(24f + rowH * 6 + 14f)
      drawSectionTitle("Payment Method Summary")

      val colWidths =
        floatArrayOf(CONTENT_WIDTH * 0.42f, CONTENT_WIDTH * 0.34f, CONTENT_WIDTH * 0.24f)
      val aligns = arrayOf(Paint.Align.LEFT, Paint.Align.RIGHT, Paint.Align.RIGHT)

      drawTableRow(
        cells = listOf("Payment Method", "Amount", "Share"),
        colWidths = colWidths,
        aligns = aligns,
        rowHeight = rowH,
        backgroundColor = COLOR_BG_HEADER,
        isHeader = true,
      )

      val totalPay = report.paymentSummary.totalAmount
      val rows =
        listOf(
          "Cash" to report.paymentSummary.cashAmount,
          "UPI" to report.paymentSummary.upiAmount,
          "Card" to report.paymentSummary.cardAmount,
          "Credit" to report.paymentSummary.creditAmount,
        )

      rows.forEachIndexed { idx, (label, amount) ->
        val share = if (totalPay > 0.0) FormatUtils.formatPercent((amount / totalPay).toFloat()) else "0%"
        drawTableRow(
          cells = listOf(label, FormatUtils.formatCurrency(amount, currency), share),
          colWidths = colWidths,
          aligns = aligns,
          rowHeight = rowH,
          backgroundColor = if (idx % 2 == 0) Color.WHITE else COLOR_BG_SUBTLE,
        )
      }

      drawTableRow(
        cells =
          listOf(
            "Total Sales by Payment",
            FormatUtils.formatCurrency(totalPay, currency),
            if (totalPay > 0.0) "100%" else "0%",
          ),
        colWidths = colWidths,
        aligns = aligns,
        rowHeight = rowH,
        backgroundColor = COLOR_BG_TOTAL,
        isBold = true,
      )

      cursorY += 14f
    }

    private fun drawExpensesSection() {
      val rowH = 21f
      ensureSpace(24f + rowH * 2 + 12f)
      drawSectionTitle("Expenses Summary")

      if (report.expensesByCategory.isEmpty()) {
        drawEmptyNote("No expenses recorded in this reporting period.")
        cursorY += 12f
        return
      }

      val colWidths =
        floatArrayOf(CONTENT_WIDTH * 0.52f, CONTENT_WIDTH * 0.18f, CONTENT_WIDTH * 0.30f)
      val aligns = arrayOf(Paint.Align.LEFT, Paint.Align.RIGHT, Paint.Align.RIGHT)

      fun drawExpenseHeader() {
        drawTableRow(
          cells = listOf("Expense Category", "Entries", "Amount"),
          colWidths = colWidths,
          aligns = aligns,
          rowHeight = rowH,
          backgroundColor = COLOR_BG_HEADER,
          isHeader = true,
        )
      }

      drawExpenseHeader()
      report.expensesByCategory.forEachIndexed { idx, cat ->
        ensureSpace(rowH) {
          drawSectionTitle("Expenses Summary (cont.)")
          drawExpenseHeader()
        }
        drawTableRow(
          cells =
            listOf(
              cat.category,
              cat.count.toString(),
              FormatUtils.formatCurrency(cat.amount, currency),
            ),
          colWidths = colWidths,
          aligns = aligns,
          rowHeight = rowH,
          backgroundColor = if (idx % 2 == 0) Color.WHITE else COLOR_BG_SUBTLE,
        )
      }

      ensureSpace(rowH) {
        drawSectionTitle("Expenses Summary (cont.)")
        drawExpenseHeader()
      }
      drawTableRow(
        cells =
          listOf(
            "Total Expenses",
            report.expensesCount.toString(),
            FormatUtils.formatCurrency(report.totalExpensesAmount, currency),
          ),
        colWidths = colWidths,
        aligns = aligns,
        rowHeight = rowH,
        backgroundColor = COLOR_BG_TOTAL,
        isBold = true,
      )

      cursorY += 14f
    }

    private fun drawDeliveriesSection() {
      val rowH = 21f
      ensureSpace(24f + rowH * 2 + 16f)
      drawSectionTitle("Fuel Delivery / Refill History")

      val summaryText =
        "Total Received: ${FormatUtils.formatLitres(report.totalDeliveriesLitres)}  •  " +
          "Total Purchase: ${FormatUtils.formatCurrency(report.totalDeliveriesPurchaseAmount, currency)}  •  " +
          "Deliveries: ${report.deliveries.size}"
      canvas.drawText(summaryText, MARGIN_H, cursorY + 10f, bodyBoldPaint)
      cursorY += 18f

      if (report.deliveries.isEmpty()) {
        drawEmptyNote("No fuel deliveries recorded in this reporting period.")
        cursorY += 12f
        return
      }

      val colWidths =
        floatArrayOf(
          CONTENT_WIDTH * 0.22f,
          CONTENT_WIDTH * 0.14f,
          CONTENT_WIDTH * 0.19f,
          CONTENT_WIDTH * 0.23f,
          CONTENT_WIDTH * 0.22f,
        )
      val aligns =
        arrayOf(
          Paint.Align.LEFT,
          Paint.Align.LEFT,
          Paint.Align.RIGHT,
          Paint.Align.RIGHT,
          Paint.Align.LEFT,
        )

      fun drawDeliveryHeader() {
        drawTableRow(
          cells = listOf("Date", "Fuel", "Litres", "Purchase", "Note"),
          colWidths = colWidths,
          aligns = aligns,
          rowHeight = rowH,
          backgroundColor = COLOR_BG_HEADER,
          isHeader = true,
        )
      }

      drawDeliveryHeader()
      report.deliveries.forEachIndexed { idx, delivery ->
        ensureSpace(rowH) {
          drawSectionTitle("Fuel Delivery / Refill History (cont.)")
          drawDeliveryHeader()
        }
        drawTableRow(
          cells =
            listOf(
              DateTimeUtils.formatDate(delivery.timestampMillis),
              delivery.fuelType.displayName,
              FormatUtils.formatLitres(delivery.litresReceived),
              FormatUtils.formatCurrency(delivery.purchaseAmount, currency),
              delivery.note.ifBlank { "—" },
            ),
          colWidths = colWidths,
          aligns = aligns,
          rowHeight = rowH,
          backgroundColor = if (idx % 2 == 0) Color.WHITE else COLOR_BG_SUBTLE,
        )
      }

      cursorY += 14f
    }

    private fun drawFuelStockSummarySection() {
      val stock = report.fuelStockSummary
      val petrol = stock.petrol
      val diesel = stock.diesel
      val hasAdjustments =
        kotlin.math.abs(petrol.adjustmentsLitres) > 0.001 ||
          kotlin.math.abs(diesel.adjustmentsLitres) > 0.001
      val rowH = 22f
      val rowCount = if (hasAdjustments) 6 else 5
      ensureSpace(24f + 28f + rowH * rowCount + 14f)

      drawSectionTitle("FUEL STOCK SUMMARY")

      val formulaNote =
        if (hasAdjustments) {
          "Closing Stock = Opening Stock + Total Received − Total Sold + Dip Adjustments."
        } else {
          "Closing Stock = Opening Stock + Total Received − Total Sold."
        }
      val noteRect = RectF(MARGIN_H, cursorY, PAGE_WIDTH - MARGIN_H, cursorY + 22f)
      fillPaint.color = COLOR_AMBER_BG
      canvas.drawRoundRect(noteRect, 4f, 4f, fillPaint)
      strokePaint.color = COLOR_AMBER_BORDER
      strokePaint.strokeWidth = 0.6f
      canvas.drawRoundRect(noteRect, 4f, 4f, strokePaint)
      drawEllipsizedText(formulaNote, MARGIN_H + 8f, cursorY + 14f, CONTENT_WIDTH - 16f, footerPaint)
      cursorY += 27f

      val colWidths =
        floatArrayOf(CONTENT_WIDTH * 0.40f, CONTENT_WIDTH * 0.30f, CONTENT_WIDTH * 0.30f)
      val aligns = arrayOf(Paint.Align.LEFT, Paint.Align.RIGHT, Paint.Align.RIGHT)

      fun drawStockHeader() {
        drawTableRow(
          cells = listOf("Stock Details", "Petrol (L)", "Diesel (L)"),
          colWidths = colWidths,
          aligns = aligns,
          rowHeight = rowH,
          backgroundColor = COLOR_BG_HEADER,
          isHeader = true,
        )
      }

      drawStockHeader()
      val detailRows = buildList {
        add(
          Triple(
            "Opening Stock",
            FormatUtils.formatLitres(petrol.openingStockLitres),
            FormatUtils.formatLitres(diesel.openingStockLitres),
          )
        )
        add(
          Triple(
            "Total Received",
            FormatUtils.formatLitres(petrol.totalReceivedLitres),
            FormatUtils.formatLitres(diesel.totalReceivedLitres),
          )
        )
        add(
          Triple(
            "Total Sold",
            FormatUtils.formatLitres(petrol.totalSoldLitres),
            FormatUtils.formatLitres(diesel.totalSoldLitres),
          )
        )
        if (hasAdjustments) {
          add(
            Triple(
              "Dip Adjustments",
              FormatUtils.formatLitres(petrol.adjustmentsLitres),
              FormatUtils.formatLitres(diesel.adjustmentsLitres),
            )
          )
        }
      }

      detailRows.forEachIndexed { idx, (label, petrolVal, dieselVal) ->
        ensureSpace(rowH) {
          drawSectionTitle("FUEL STOCK SUMMARY (cont.)")
          drawStockHeader()
        }
        drawTableRow(
          cells = listOf(label, petrolVal, dieselVal),
          colWidths = colWidths,
          aligns = aligns,
          rowHeight = rowH,
          backgroundColor = if (idx % 2 == 0) Color.WHITE else COLOR_BG_SUBTLE,
        )
      }

      ensureSpace(rowH + 2f) {
        drawSectionTitle("FUEL STOCK SUMMARY (cont.)")
        drawStockHeader()
      }
      drawTableRow(
        cells =
          listOf(
            "Closing Stock",
            FormatUtils.formatLitres(petrol.closingStockLitres),
            FormatUtils.formatLitres(diesel.closingStockLitres),
          ),
        colWidths = colWidths,
        aligns = aligns,
        rowHeight = rowH + 2f,
        backgroundColor = COLOR_BG_TOTAL,
        isBold = true,
      )
      cursorY += 14f
    }

    private fun drawTankStockSection() {
      val rowH = 22f
      ensureSpace(24f + rowH * 3 + 10f)
      drawSectionTitle("Current Remaining Tank Stock")

      val colWidths =
        floatArrayOf(
          CONTENT_WIDTH * 0.20f,
          CONTENT_WIDTH * 0.24f,
          CONTENT_WIDTH * 0.24f,
          CONTENT_WIDTH * 0.14f,
          CONTENT_WIDTH * 0.18f,
        )
      val aligns =
        arrayOf(
          Paint.Align.LEFT,
          Paint.Align.RIGHT,
          Paint.Align.RIGHT,
          Paint.Align.RIGHT,
          Paint.Align.RIGHT,
        )

      drawTableRow(
        cells = listOf("Tank", "Remaining", "Capacity", "Fill %", "Status"),
        colWidths = colWidths,
        aligns = aligns,
        rowHeight = rowH,
        backgroundColor = COLOR_BG_HEADER,
        isHeader = true,
      )

      listOf(report.petrolTank, report.dieselTank).forEachIndexed { idx, tank ->
        val statusText = if (tank.isLowStock) "Low Stock" else "Normal"
        drawTableRow(
          cells =
            listOf(
              tank.fuelType.displayName,
              FormatUtils.formatLitres(tank.currentStockLitres),
              FormatUtils.formatLitres(tank.capacityLitres),
              FormatUtils.formatPercent(tank.stockPercentage),
              statusText,
            ),
          colWidths = colWidths,
          aligns = aligns,
          rowHeight = rowH,
          backgroundColor = if (idx % 2 == 0) Color.WHITE else COLOR_BG_SUBTLE,
        )
      }

      cursorY += 10f
    }

    private fun drawSectionTitle(title: String) {
      canvas.drawText(title, MARGIN_H, cursorY + 12f, sectionHeaderPaint)
      fillPaint.color = COLOR_ORANGE
      canvas.drawRect(MARGIN_H, cursorY + 16f, MARGIN_H + 28f, cursorY + 18f, fillPaint)
      cursorY += 23f
    }

    private fun drawEmptyNote(message: String) {
      fillPaint.color = COLOR_BG_SUBTLE
      val rect = RectF(MARGIN_H, cursorY, PAGE_WIDTH - MARGIN_H, cursorY + 26f)
      canvas.drawRoundRect(rect, 4f, 4f, fillPaint)
      strokePaint.color = COLOR_BORDER
      strokePaint.strokeWidth = 0.6f
      canvas.drawRoundRect(rect, 4f, 4f, strokePaint)
      drawEllipsizedText(message, MARGIN_H + 10f, cursorY + 16.5f, CONTENT_WIDTH - 20f, subtitlePaint)
      cursorY += 30f
    }

    private fun drawTableRow(
      cells: List<String>,
      colWidths: FloatArray,
      aligns: Array<Paint.Align>,
      rowHeight: Float,
      backgroundColor: Int,
      isHeader: Boolean = false,
      isBold: Boolean = false,
    ) {
      val left = MARGIN_H
      val top = cursorY
      val right = PAGE_WIDTH - MARGIN_H
      val bottom = top + rowHeight

      fillPaint.color = backgroundColor
      canvas.drawRect(left, top, right, bottom, fillPaint)

      strokePaint.color = COLOR_BORDER
      strokePaint.strokeWidth = if (isHeader || isBold) 0.9f else 0.5f
      canvas.drawRect(left, top, right, bottom, strokePaint)

      val cellPaint =
        when {
          isHeader ->
            TextPaint(bodyBoldPaint).apply {
              color = COLOR_NAVY
              textSize = 9f
            }
          isBold -> bodyBoldPaint
          else -> bodyPaint
        }

      var colX = left
      val textBaseline = top + (rowHeight - (cellPaint.descent() + cellPaint.ascent())) / 2f
      val cellPad = 7f

      cells.forEachIndexed { i, rawText ->
        val w = colWidths.getOrElse(i) { 80f }
        val maxTextW = max(8f, w - cellPad * 2f)
        val clipped =
          TextUtils.ellipsize(rawText, cellPaint, maxTextW, TextUtils.TruncateAt.END).toString()
        val align = aligns.getOrElse(i) { Paint.Align.LEFT }
        val drawX =
          when (align) {
            Paint.Align.RIGHT -> colX + w - cellPad - cellPaint.measureText(clipped)
            Paint.Align.CENTER -> colX + (w - cellPaint.measureText(clipped)) / 2f
            Paint.Align.LEFT -> colX + cellPad
          }
        canvas.drawText(clipped, drawX, textBaseline, cellPaint)
        colX += w
      }

      cursorY = bottom
    }

    private fun drawEllipsizedText(
      text: String,
      x: Float,
      y: Float,
      maxWidth: Float,
      paint: TextPaint,
    ) {
      val clipped =
        TextUtils.ellipsize(text, paint, max(8f, maxWidth), TextUtils.TruncateAt.END).toString()
      canvas.drawText(clipped, x, y, paint)
    }
  }
}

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
import com.example.data.model.ProfitCalculatorSummary
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.max

object ProfitReportExporter {
  private const val EXPORTS_DIR = "exports"
  private const val PAGE_WIDTH = 595 // A4 points
  private const val PAGE_HEIGHT = 842 // A4 points
  private const val MARGIN_H = 32f
  private const val MARGIN_TOP = 34f
  private const val MARGIN_BOTTOM = 44f
  private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN_H * 2)
  private const val MAX_CONTENT_Y = PAGE_HEIGHT - MARGIN_BOTTOM

  private val COLOR_NAVY = Color.rgb(15, 23, 42)
  private val COLOR_ORANGE = Color.rgb(234, 88, 12)
  private val COLOR_BLUE = Color.rgb(29, 78, 216)
  private val COLOR_EMERALD = Color.rgb(5, 150, 105)
  private val COLOR_CRIMSON = Color.rgb(220, 38, 38)
  private val COLOR_AMBER_BG = Color.rgb(255, 247, 237)
  private val COLOR_AMBER_BORDER = Color.rgb(253, 186, 116)
  private val COLOR_TEXT_PRIMARY = Color.rgb(15, 23, 42)
  private val COLOR_TEXT_MUTED = Color.rgb(71, 85, 105)
  private val COLOR_BORDER = Color.rgb(203, 213, 225)
  private val COLOR_BG_SUBTLE = Color.rgb(248, 250, 252)
  private val COLOR_BG_HEADER = Color.rgb(241, 245, 249)
  private val COLOR_BG_TOTAL = Color.rgb(255, 247, 237)

  fun buildPdfFileName(summary: ProfitCalculatorSummary): String =
    "FuelDesk_profit_${summary.filter.name.lowercase()}_${dateRangeSuffix(summary)}.pdf"

  fun buildExcelFileName(summary: ProfitCalculatorSummary): String =
    "FuelDesk_profit_${summary.filter.name.lowercase()}_${dateRangeSuffix(summary)}.xlsx"

  private fun dateRangeSuffix(summary: ProfitCalculatorSummary): String {
    val startKey = DateTimeUtils.dateKey(summary.startMillis)
    val endKey = DateTimeUtils.dateKey(summary.endMillis)
    return if (startKey == endKey) startKey else "${startKey}_to_${endKey}"
  }

  fun createShareablePdfFile(
    context: Context,
    summary: ProfitCalculatorSummary,
    settings: AppSettingsEntity,
  ): File {
    val exportsDir = File(context.cacheDir, EXPORTS_DIR).apply { mkdirs() }
    cleanupOldExports(exportsDir)
    val file = File(exportsDir, buildPdfFileName(summary))
    FileOutputStream(file).use { fos ->
      writeProfitPdf(summary = summary, settings = settings, outputStream = fos)
      fos.flush()
    }
    return file
  }

  fun createShareableExcelFile(
    context: Context,
    summary: ProfitCalculatorSummary,
    settings: AppSettingsEntity,
  ): File {
    val exportsDir = File(context.cacheDir, EXPORTS_DIR).apply { mkdirs() }
    cleanupOldExports(exportsDir)
    val file = File(exportsDir, buildExcelFileName(summary))
    FileOutputStream(file).use { fos ->
      writeProfitExcel(summary = summary, settings = settings, outputStream = fos)
      fos.flush()
    }
    return file
  }

  private fun cleanupOldExports(exportsDir: File) {
    runCatching {
      val cutoff = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
      exportsDir.listFiles()?.forEach { file ->
        val name = file.name.lowercase()
        if (file.isFile && (name.endsWith(".pdf") || name.endsWith(".xlsx")) && file.lastModified() < cutoff) {
          file.delete()
        }
      }
    }
  }

  fun writeProfitExcel(
    summary: ProfitCalculatorSummary,
    settings: AppSettingsEntity,
    outputStream: OutputStream,
  ) {
    val stationName = settings.stationName.trim().ifEmpty { "My Petrol Pump" }
    val dateRangeText = formatRange(summary)
    val generatedText = DateTimeUtils.formatDateTime(System.currentTimeMillis())

    val rowsXml = buildString {
      var rowIdx = 1

      fun nextRow(): Int {
        val current = rowIdx
        rowIdx += 1
        return current
      }

      // Row 1: Title
      val r1 = nextRow()
      appendRow(r1) {
        appendInlineCell(col = 0, row = r1, text = "$stationName — Fuel Earnings & Profit Report", style = 1)
      }
      // Row 2: Metadata
      val r2 = nextRow()
      appendRow(r2) {
        appendInlineCell(
          col = 0,
          row = r2,
          text = "Period: ${summary.filter.displayName} ($dateRangeText)   |   Generated: $generatedText",
          style = 11,
        )
      }
      // Row 3: Estimated disclaimer
      val r3 = nextRow()
      appendRow(r3) {
        appendInlineCell(
          col = 0,
          row = r3,
          text =
            "Note: Values below are estimated dealer earnings based on configured margins per litre and recorded sales/expenses.",
          style = 11,
        )
      }
      nextRow() // blank spacer

      // Summary KPI section
      val rSumHdr = nextRow()
      appendRow(rSumHdr) {
        appendInlineCell(col = 0, row = rSumHdr, text = "ESTIMATED PROFIT SUMMARY", style = 2)
        appendInlineCell(col = 1, row = rSumHdr, text = "Metric Value", style = 2)
        appendInlineCell(col = 2, row = rSumHdr, text = "Details", style = 2)
      }

      val kpiRows =
        listOf(
          Triple("Petrol Litres Sold (L)", summary.petrolLitresSold, 5) to
            "Avg Margin ${FormatUtils.formatMarginRate(summary.petrolEffectiveAverageMargin)}",
          Triple("Petrol Earnings (INR)", summary.petrolEarnings, 4) to "Petrol Litres x Margin",
          Triple("Diesel Litres Sold (L)", summary.dieselLitresSold, 5) to
            "Avg Margin ${FormatUtils.formatMarginRate(summary.dieselEffectiveAverageMargin)}",
          Triple("Diesel Earnings (INR)", summary.dieselEarnings, 4) to "Diesel Litres x Margin",
          Triple("Total Fuel Earnings (INR)", summary.totalFuelEarnings, 7) to "Petrol + Diesel Earnings",
          Triple("Other Income (INR)", summary.otherIncome, 4) to "${summary.otherIncomeEntries.size} entries",
          Triple("Total Expenses (INR)", summary.totalExpenses, 4) to "All recorded pump expenses",
          Triple("Estimated Net Earnings (INR)", summary.estimatedNetEarnings, 7) to
            "Fuel Earnings + Other Income - Expenses",
        )
      kpiRows.forEach { (metricTriple, detail) ->
        val r = nextRow()
        val isTotal = metricTriple.third == 7
        appendRow(r) {
          appendInlineCell(col = 0, row = r, text = metricTriple.first, style = if (isTotal) 10 else 9)
          appendNumericCell(col = 1, row = r, value = metricTriple.second, style = metricTriple.third)
          appendInlineCell(col = 2, row = r, text = detail, style = if (isTotal) 10 else 9)
        }
      }

      nextRow() // blank spacer

      // Fuel Stock Summary section (Opening, Received, Sold, Closing for Petrol & Diesel)
      val stockSummary = summary.fuelStockSummary
      val petrolStock = stockSummary.petrol
      val dieselStock = stockSummary.diesel
      val hasStockAdjustments =
        kotlin.math.abs(petrolStock.adjustmentsLitres) > 0.001 ||
          kotlin.math.abs(dieselStock.adjustmentsLitres) > 0.001

      val rStockTitle = nextRow()
      appendRow(rStockTitle) {
        appendInlineCell(col = 0, row = rStockTitle, text = "FUEL STOCK SUMMARY", style = 2)
      }
      val rStockHdr = nextRow()
      appendRow(rStockHdr) {
        appendInlineCell(col = 0, row = rStockHdr, text = "Stock Details", style = 3)
        appendInlineCell(col = 1, row = rStockHdr, text = "Petrol (L)", style = 3)
        appendInlineCell(col = 2, row = rStockHdr, text = "Diesel (L)", style = 3)
        appendInlineCell(col = 3, row = rStockHdr, text = "Calculation / Details", style = 3)
      }
      val stockRows = buildList {
        add(
          Triple(
            "Opening Stock",
            petrolStock.openingStockLitres to dieselStock.openingStockLitres,
            "Balance at period start",
          )
        )
        add(
          Triple(
            "Total Received",
            petrolStock.totalReceivedLitres to dieselStock.totalReceivedLitres,
            "Deliveries in period",
          )
        )
        add(
          Triple(
            "Total Sold",
            petrolStock.totalSoldLitres to dieselStock.totalSoldLitres,
            "Fuel sold in period",
          )
        )
        if (hasStockAdjustments) {
          add(
            Triple(
              "Dip Adjustments",
              petrolStock.adjustmentsLitres to dieselStock.adjustmentsLitres,
              "Manual stock updates",
            )
          )
        }
      }
      stockRows.forEach { (label, values, note) ->
        val r = nextRow()
        appendRow(r) {
          appendInlineCell(col = 0, row = r, text = label, style = 9)
          appendNumericCell(col = 1, row = r, value = values.first, style = 5)
          appendNumericCell(col = 2, row = r, value = values.second, style = 5)
          appendInlineCell(col = 3, row = r, text = note, style = 9)
        }
      }
      val rStockClosing = nextRow()
      appendRow(rStockClosing) {
        appendInlineCell(col = 0, row = rStockClosing, text = "Closing Stock", style = 10)
        appendNumericCell(col = 1, row = rStockClosing, value = petrolStock.closingStockLitres, style = 8)
        appendNumericCell(col = 2, row = rStockClosing, value = dieselStock.closingStockLitres, style = 8)
        appendInlineCell(
          col = 3,
          row = rStockClosing,
          text = if (hasStockAdjustments) "Opening + Received - Sold + Adj" else "Opening + Received - Sold",
          style = 10,
        )
      }

      nextRow() // blank spacer

      // Daily Profit Report section
      val rDailyTitle = nextRow()
      appendRow(rDailyTitle) {
        appendInlineCell(col = 0, row = rDailyTitle, text = "DAILY PROFIT BREAKDOWN", style = 2)
      }

      val headers =
        listOf(
          "Date",
          "Petrol Litres (L)",
          "Petrol Margin (INR/L)",
          "Petrol Earnings (INR)",
          "Diesel Litres (L)",
          "Diesel Margin (INR/L)",
          "Diesel Earnings (INR)",
          "Total Fuel Earnings (INR)",
          "Expenses (INR)",
          "Other Income (INR)",
          "Estimated Net Earnings (INR)",
        )
      val rTableHdr = nextRow()
      appendRow(rTableHdr) {
        headers.forEachIndexed { colIdx, title ->
          appendInlineCell(col = colIdx, row = rTableHdr, text = title, style = 3)
        }
      }

      if (summary.dailyRows.isEmpty()) {
        val rEmpty = nextRow()
        appendRow(rEmpty) {
          appendInlineCell(
            col = 0,
            row = rEmpty,
            text = "No sales, expenses, or other income recorded in this period.",
            style = 9,
          )
        }
      } else {
        summary.dailyRows.forEach { row ->
          val r = nextRow()
          appendRow(r) {
            appendInlineCell(col = 0, row = r, text = DateTimeUtils.formatDate(row.dateMillis), style = 9)
            appendNumericCell(col = 1, row = r, value = row.petrolLitresSold, style = 5)
            appendNumericCell(col = 2, row = r, value = row.petrolMarginPerLitre, style = 6)
            appendNumericCell(col = 3, row = r, value = row.petrolEarnings, style = 4)
            appendNumericCell(col = 4, row = r, value = row.dieselLitresSold, style = 5)
            appendNumericCell(col = 5, row = r, value = row.dieselMarginPerLitre, style = 6)
            appendNumericCell(col = 6, row = r, value = row.dieselEarnings, style = 4)
            appendNumericCell(col = 7, row = r, value = row.totalFuelEarnings, style = 4)
            appendNumericCell(col = 8, row = r, value = row.expenses, style = 4)
            appendNumericCell(col = 9, row = r, value = row.otherIncome, style = 4)
            appendNumericCell(col = 10, row = r, value = row.estimatedNetEarnings, style = 4)
          }
        }

        val rTot = nextRow()
        appendRow(rTot) {
          appendInlineCell(col = 0, row = rTot, text = "TOTAL", style = 10)
          appendNumericCell(col = 1, row = rTot, value = summary.petrolLitresSold, style = 8)
          appendInlineCell(col = 2, row = rTot, text = "—", style = 10)
          appendNumericCell(col = 3, row = rTot, value = summary.petrolEarnings, style = 7)
          appendNumericCell(col = 4, row = rTot, value = summary.dieselLitresSold, style = 8)
          appendInlineCell(col = 5, row = rTot, text = "—", style = 10)
          appendNumericCell(col = 6, row = rTot, value = summary.dieselEarnings, style = 7)
          appendNumericCell(col = 7, row = rTot, value = summary.totalFuelEarnings, style = 7)
          appendNumericCell(col = 8, row = rTot, value = summary.totalExpenses, style = 7)
          appendNumericCell(col = 9, row = rTot, value = summary.otherIncome, style = 7)
          appendNumericCell(col = 10, row = rTot, value = summary.estimatedNetEarnings, style = 7)
        }
      }

      if (summary.otherIncomeEntries.isNotEmpty()) {
        nextRow()
        val rOtherTitle = nextRow()
        appendRow(rOtherTitle) {
          appendInlineCell(col = 0, row = rOtherTitle, text = "OTHER INCOME BREAKDOWN", style = 2)
        }
        val rOtherHdr = nextRow()
        appendRow(rOtherHdr) {
          appendInlineCell(col = 0, row = rOtherHdr, text = "Date", style = 3)
          appendInlineCell(col = 1, row = rOtherHdr, text = "Source", style = 3)
          appendInlineCell(col = 2, row = rOtherHdr, text = "Amount (INR)", style = 3)
          appendInlineCell(col = 3, row = rOtherHdr, text = "Note", style = 3)
        }
        summary.otherIncomeEntries.forEach { entry ->
          val r = nextRow()
          appendRow(r) {
            appendInlineCell(col = 0, row = r, text = DateTimeUtils.formatDate(entry.dateMillis), style = 9)
            appendInlineCell(col = 1, row = r, text = entry.source, style = 9)
            appendNumericCell(col = 2, row = r, value = entry.amount, style = 4)
            appendInlineCell(col = 3, row = r, text = entry.note.ifBlank { "—" }, style = 9)
          }
        }
      }

      if (summary.marginHistory.isNotEmpty()) {
        nextRow()
        val rMarginTitle = nextRow()
        appendRow(rMarginTitle) {
          appendInlineCell(col = 0, row = rMarginTitle, text = "MARGIN SCHEDULE HISTORY", style = 2)
        }
        val rMarginHdr = nextRow()
        appendRow(rMarginHdr) {
          appendInlineCell(col = 0, row = rMarginHdr, text = "Effective From", style = 3)
          appendInlineCell(col = 1, row = rMarginHdr, text = "Petrol Margin (INR/L)", style = 3)
          appendInlineCell(col = 2, row = rMarginHdr, text = "Diesel Margin (INR/L)", style = 3)
          appendInlineCell(col = 3, row = rMarginHdr, text = "Note", style = 3)
        }
        summary.marginHistory.forEach { cfg ->
          val r = nextRow()
          appendRow(r) {
            appendInlineCell(
              col = 0,
              row = r,
              text = DateTimeUtils.formatDate(cfg.effectiveFromMillis),
              style = 9,
            )
            appendNumericCell(col = 1, row = r, value = cfg.petrolMarginPerLitre, style = 6)
            appendNumericCell(col = 2, row = r, value = cfg.dieselMarginPerLitre, style = 6)
            appendInlineCell(col = 3, row = r, text = cfg.note.ifBlank { "—" }, style = 9)
          }
        }
      }
    }

    val sheetXml =
      """
      <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
      <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
        <cols>
          <col min="1" max="1" width="26" customWidth="1"/>
          <col min="2" max="2" width="18" customWidth="1"/>
          <col min="3" max="3" width="22" customWidth="1"/>
          <col min="4" max="4" width="28" customWidth="1"/>
          <col min="5" max="5" width="18" customWidth="1"/>
          <col min="6" max="6" width="22" customWidth="1"/>
          <col min="7" max="7" width="21" customWidth="1"/>
          <col min="8" max="8" width="24" customWidth="1"/>
          <col min="9" max="9" width="18" customWidth="1"/>
          <col min="10" max="10" width="18" customWidth="1"/>
          <col min="11" max="11" width="26" customWidth="1"/>
        </cols>
        <sheetData>
      $rowsXml
        </sheetData>
      </worksheet>
      """
        .trimIndent()

    ZipOutputStream(outputStream).use { zip ->
      writeZipEntry(zip, "[Content_Types].xml", CONTENT_TYPES_XML)
      writeZipEntry(zip, "_rels/.rels", ROOT_RELS_XML)
      writeZipEntry(zip, "xl/workbook.xml", WORKBOOK_XML)
      writeZipEntry(zip, "xl/_rels/workbook.xml.rels", WORKBOOK_RELS_XML)
      writeZipEntry(zip, "xl/styles.xml", STYLES_XML)
      writeZipEntry(zip, "xl/worksheets/sheet1.xml", sheetXml)
    }
  }

  private fun writeZipEntry(zip: ZipOutputStream, name: String, content: String) {
    zip.putNextEntry(ZipEntry(name))
    zip.write(content.toByteArray(Charsets.UTF_8))
    zip.closeEntry()
  }

  private fun StringBuilder.appendRow(rowNumber: Int, block: StringBuilder.() -> Unit) {
    append("    <row r=\"").append(rowNumber).append("\">")
    block()
    append("</row>\n")
  }

  private fun StringBuilder.appendInlineCell(col: Int, row: Int, text: String, style: Int) {
    val ref = "${columnLetters(col)}$row"
    append("<c r=\"").append(ref).append("\" s=\"").append(style).append("\" t=\"inlineStr\">")
    append("<is><t xml:space=\"preserve\">").append(xmlEscape(text)).append("</t></is></c>")
  }

  private fun StringBuilder.appendNumericCell(col: Int, row: Int, value: Double, style: Int) {
    val safe = if (value.isNaN() || value.isInfinite()) 0.0 else value
    val formattedNum =
      BigDecimal.valueOf(safe).setScale(4, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
    val ref = "${columnLetters(col)}$row"
    append("<c r=\"").append(ref).append("\" s=\"").append(style).append("\" t=\"n\">")
    append("<v>").append(formattedNum).append("</v></c>")
  }

  private fun columnLetters(index: Int): String {
    var n = index
    val sb = StringBuilder()
    while (n >= 0) {
      sb.append(('A'.code + (n % 26)).toChar())
      n = (n / 26) - 1
    }
    return sb.reverse().toString()
  }

  private fun xmlEscape(value: String): String {
    val sb = StringBuilder(value.length)
    value.forEach { ch ->
      when (ch) {
        '&' -> sb.append("&amp;")
        '<' -> sb.append("&lt;")
        '>' -> sb.append("&gt;")
        '"' -> sb.append("&quot;")
        '\'' -> sb.append("&apos;")
        '\t', '\n', '\r' -> sb.append(ch)
        else -> if (ch.code >= 0x20) sb.append(ch)
      }
    }
    return sb.toString()
  }

  fun writeProfitPdf(
    summary: ProfitCalculatorSummary,
    settings: AppSettingsEntity,
    outputStream: OutputStream,
  ) {
    val document = PdfDocument()
    val renderer = ProfitPdfRenderer(document, summary, settings)
    try {
      renderer.render()
      document.writeTo(outputStream)
    } finally {
      document.close()
    }
  }

  private fun formatRange(summary: ProfitCalculatorSummary): String {
    return if (DateTimeUtils.dateKey(summary.startMillis) == DateTimeUtils.dateKey(summary.endMillis)) {
      DateTimeUtils.formatDate(summary.startMillis)
    } else {
      "${DateTimeUtils.formatDate(summary.startMillis)} – ${DateTimeUtils.formatDate(summary.endMillis)}"
    }
  }

  private class ProfitPdfRenderer(
    private val document: PdfDocument,
    private val summary: ProfitCalculatorSummary,
    settings: AppSettingsEntity,
  ) {
    private val stationName = settings.stationName.trim().ifEmpty { "My Petrol Pump" }
    private val currency = FormatUtils.INR_SYMBOL
    private val dateRangeText = formatRange(summary)
    private val generatedAtText = DateTimeUtils.formatDateTime(System.currentTimeMillis())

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
        textSize = 17f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
    private val subtitlePaint =
      TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_TEXT_MUTED
        textSize = 9.5f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
      }
    private val sectionHeaderPaint =
      TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_NAVY
        textSize = 11.5f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
    private val bodyPaint =
      TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_TEXT_PRIMARY
        textSize = 8.4f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
      }
    private val bodyBoldPaint =
      TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_TEXT_PRIMARY
        textSize = 8.4f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
    private val kpiLabelPaint =
      TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_TEXT_MUTED
        textSize = 8f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
    private val kpiValuePaint =
      TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_TEXT_PRIMARY
        textSize = 13f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
    private val footerPaint =
      TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_TEXT_MUTED
        textSize = 7.8f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
      }

    fun render() {
      startNewPage(isFirstPage = true)
      drawHeader()
      drawEstimatedDisclaimer()
      drawKpiSummaryGrid()
      drawFuelStockSummarySection()
      drawDailyProfitTable()
      drawOtherIncomeSection()
      drawMarginScheduleSection()
      finishCurrentPage()
    }

    private fun startNewPage(isFirstPage: Boolean) {
      finishCurrentPage()
      pageNumber += 1
      val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
      currentPage =
        document.startPage(pageInfo).also { page ->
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
      val footerTopY = PAGE_HEIGHT - 26f
      strokePaint.color = COLOR_BORDER
      strokePaint.strokeWidth = 0.7f
      canvas.drawLine(MARGIN_H, footerTopY - 8f, PAGE_WIDTH - MARGIN_H, footerTopY - 8f, strokePaint)

      drawEllipsizedText(
        text = "$stationName • Estimated Profit Report ($dateRangeText)",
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
      val rect = RectF(MARGIN_H, cursorY, PAGE_WIDTH - MARGIN_H, cursorY + 22f)
      canvas.drawRoundRect(rect, 4f, 4f, fillPaint)
      fillPaint.color = COLOR_ORANGE
      canvas.drawRect(MARGIN_H, cursorY, MARGIN_H + 3f, cursorY + 22f, fillPaint)

      drawEllipsizedText(
        text = "$stationName — Estimated Profit Report (Continued)",
        x = MARGIN_H + 10f,
        y = cursorY + 14.5f,
        maxWidth = CONTENT_WIDTH - 140f,
        paint = bodyBoldPaint,
      )
      val dateW = subtitlePaint.measureText(dateRangeText)
      canvas.drawText(dateRangeText, PAGE_WIDTH - MARGIN_H - 8f - dateW, cursorY + 14.5f, subtitlePaint)
      cursorY += 30f
    }

    private fun drawHeader() {
      val headerHeight = 72f
      val rect = RectF(MARGIN_H, cursorY, PAGE_WIDTH - MARGIN_H, cursorY + headerHeight)

      fillPaint.color = COLOR_BG_HEADER
      canvas.drawRoundRect(rect, 6f, 6f, fillPaint)
      strokePaint.color = COLOR_BORDER
      strokePaint.strokeWidth = 0.8f
      canvas.drawRoundRect(rect, 6f, 6f, strokePaint)

      fillPaint.color = COLOR_ORANGE
      canvas.drawRect(MARGIN_H, cursorY + 4f, MARGIN_H + 4.5f, cursorY + headerHeight - 4f, fillPaint)

      drawEllipsizedText(
        text = stationName,
        x = MARGIN_H + 14f,
        y = cursorY + 24f,
        maxWidth = CONTENT_WIDTH - 175f,
        paint = titlePaint,
      )

      val badgeText = "ESTIMATED PROFIT REPORT"
      val badgePaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
          color = Color.WHITE
          textSize = 8f
          typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
      val badgeW = badgePaint.measureText(badgeText) + 16f
      val badgeH = 18f
      val badgeX = PAGE_WIDTH - MARGIN_H - 12f - badgeW
      val badgeY = cursorY + 10f
      fillPaint.color = COLOR_NAVY
      canvas.drawRoundRect(RectF(badgeX, badgeY, badgeX + badgeW, badgeY + badgeH), 4f, 4f, fillPaint)
      canvas.drawText(badgeText, badgeX + 8f, badgeY + 12f, badgePaint)

      drawEllipsizedText(
        text = "Fuel Earnings & Margin Calculator Summary",
        x = MARGIN_H + 14f,
        y = cursorY + 40f,
        maxWidth = CONTENT_WIDTH - 24f,
        paint = subtitlePaint,
      )
      drawEllipsizedText(
        text = "Period: ${summary.filter.displayName}  •  $dateRangeText",
        x = MARGIN_H + 14f,
        y = cursorY + 57f,
        maxWidth = CONTENT_WIDTH - 24f,
        paint = bodyBoldPaint,
      )

      cursorY += headerHeight + 10f
    }

    private fun drawEstimatedDisclaimer() {
      val boxH = 26f
      val rect = RectF(MARGIN_H, cursorY, PAGE_WIDTH - MARGIN_H, cursorY + boxH)
      fillPaint.color = COLOR_AMBER_BG
      canvas.drawRoundRect(rect, 5f, 5f, fillPaint)
      strokePaint.color = COLOR_AMBER_BORDER
      strokePaint.strokeWidth = 0.7f
      canvas.drawRoundRect(rect, 5f, 5f, strokePaint)
      drawEllipsizedText(
        text =
          "Estimated Earnings Only: Calculated from recorded fuel litres sold x configured dealer margins + other income - expenses.",
        x = MARGIN_H + 10f,
        y = cursorY + 16f,
        maxWidth = CONTENT_WIDTH - 20f,
        paint = footerPaint,
      )
      cursorY += boxH + 12f
    }

    private fun drawKpiSummaryGrid() {
      val cardGap = 9f
      val cardWidth = (CONTENT_WIDTH - cardGap) / 2f
      val cardHeight = 48f
      ensureSpace(24f + cardHeight * 3 + cardGap * 2 + 12f)

      drawSectionTitle("Estimated Profit Summary")

      val cards =
        listOf(
          Triple(
            "ESTIMATED NET EARNINGS",
            FormatUtils.formatCurrency(summary.estimatedNetEarnings, currency),
            "Fuel Earnings + Other Income - Expenses",
          ) to if (summary.estimatedNetEarnings >= 0.0) COLOR_EMERALD else COLOR_CRIMSON,
          Triple(
            "TOTAL FUEL EARNINGS",
            FormatUtils.formatCurrency(summary.totalFuelEarnings, currency),
            "Petrol + Diesel margin earnings",
          ) to COLOR_NAVY,
          Triple(
            "PETROL EARNINGS",
            FormatUtils.formatCurrency(summary.petrolEarnings, currency),
            "${FormatUtils.formatLitres(summary.petrolLitresSold)} @ ${FormatUtils.formatMarginRate(summary.petrolEffectiveAverageMargin)}",
          ) to COLOR_ORANGE,
          Triple(
            "DIESEL EARNINGS",
            FormatUtils.formatCurrency(summary.dieselEarnings, currency),
            "${FormatUtils.formatLitres(summary.dieselLitresSold)} @ ${FormatUtils.formatMarginRate(summary.dieselEffectiveAverageMargin)}",
          ) to COLOR_BLUE,
          Triple(
            "OTHER INCOME (OPTIONAL)",
            FormatUtils.formatCurrency(summary.otherIncome, currency),
            "${summary.otherIncomeEntries.size} recorded entries",
          ) to COLOR_EMERALD,
          Triple(
            "TOTAL EXPENSES",
            FormatUtils.formatCurrency(summary.totalExpenses, currency),
            "Deducted from net earnings",
          ) to COLOR_CRIMSON,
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

        fillPaint.color = accentColor
        canvas.drawRect(left + 9f, top + 8f, left + 12f, top + cardHeight - 8f, fillPaint)

        drawEllipsizedText(triple.first, left + 19f, top + 15f, cardWidth - 26f, kpiLabelPaint)
        drawEllipsizedText(triple.second, left + 19f, top + 31f, cardWidth - 26f, kpiValuePaint)
        drawEllipsizedText(triple.third, left + 19f, top + 42f, cardWidth - 26f, footerPaint)
      }

      cursorY += cardHeight * 3 + cardGap * 2 + 14f
    }

    private fun drawFuelStockSummarySection() {
      val stock = summary.fuelStockSummary
      val petrol = stock.petrol
      val diesel = stock.diesel
      val hasAdjustments =
        kotlin.math.abs(petrol.adjustmentsLitres) > 0.001 ||
          kotlin.math.abs(diesel.adjustmentsLitres) > 0.001
      val rowH = 21f
      val rowCount = if (hasAdjustments) 6 else 5
      ensureSpace(24f + 26f + rowH * rowCount + 14f)

      drawSectionTitle("FUEL STOCK SUMMARY")

      val formulaNote =
        if (hasAdjustments) {
          "Closing Stock = Opening Stock + Total Received - Total Sold + Dip Adjustments."
        } else {
          "Closing Stock = Opening Stock + Total Received - Total Sold."
        }
      val noteRect = RectF(MARGIN_H, cursorY, PAGE_WIDTH - MARGIN_H, cursorY + 21f)
      fillPaint.color = COLOR_AMBER_BG
      canvas.drawRoundRect(noteRect, 4f, 4f, fillPaint)
      strokePaint.color = COLOR_AMBER_BORDER
      strokePaint.strokeWidth = 0.6f
      canvas.drawRoundRect(noteRect, 4f, 4f, strokePaint)
      drawEllipsizedText(formulaNote, MARGIN_H + 8f, cursorY + 13.5f, CONTENT_WIDTH - 16f, footerPaint)
      cursorY += 26f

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

    private fun drawDailyProfitTable() {
      val rowH = 20f
      ensureSpace(26f + rowH * 2 + 12f)
      drawSectionTitle("Detailed Daily Profit Report")

      if (summary.dailyRows.isEmpty()) {
        drawEmptyNote("No sales, expenses, or other income recorded in this period.")
        cursorY += 10f
        return
      }

      // 9 columns spanning CONTENT_WIDTH (531f)
      val colWidths =
        floatArrayOf(
          CONTENT_WIDTH * 0.13f, // Date
          CONTENT_WIDTH * 0.10f, // Petrol L
          CONTENT_WIDTH * 0.11f, // Petrol ₹
          CONTENT_WIDTH * 0.10f, // Diesel L
          CONTENT_WIDTH * 0.11f, // Diesel ₹
          CONTENT_WIDTH * 0.11f, // Fuel ₹
          CONTENT_WIDTH * 0.11f, // Other ₹
          CONTENT_WIDTH * 0.11f, // Exp ₹
          CONTENT_WIDTH * 0.12f, // Est. Net ₹
        )
      val aligns =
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

      fun drawTableHeader() {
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
          colWidths = colWidths,
          aligns = aligns,
          rowHeight = rowH + 2f,
          backgroundColor = COLOR_BG_HEADER,
          isHeader = true,
        )
      }

      drawTableHeader()
      summary.dailyRows.forEachIndexed { idx, row ->
        ensureSpace(rowH) {
          drawSectionTitle("Detailed Daily Profit Report (cont.)")
          drawTableHeader()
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
          colWidths = colWidths,
          aligns = aligns,
          rowHeight = rowH,
          backgroundColor = if (idx % 2 == 0) Color.WHITE else COLOR_BG_SUBTLE,
        )
      }

      ensureSpace(rowH + 2f) {
        drawSectionTitle("Detailed Daily Profit Report (cont.)")
        drawTableHeader()
      }
      drawTableRow(
        cells =
          listOf(
            "TOTAL",
            FormatUtils.formatLitresNumber(summary.petrolLitresSold),
            FormatUtils.formatCurrency(summary.petrolEarnings, currency),
            FormatUtils.formatLitresNumber(summary.dieselLitresSold),
            FormatUtils.formatCurrency(summary.dieselEarnings, currency),
            FormatUtils.formatCurrency(summary.totalFuelEarnings, currency),
            FormatUtils.formatCurrency(summary.otherIncome, currency),
            FormatUtils.formatCurrency(summary.totalExpenses, currency),
            FormatUtils.formatCurrency(summary.estimatedNetEarnings, currency),
          ),
        colWidths = colWidths,
        aligns = aligns,
        rowHeight = rowH + 2f,
        backgroundColor = COLOR_BG_TOTAL,
        isBold = true,
      )

      cursorY += 14f
    }

    private fun drawOtherIncomeSection() {
      if (summary.otherIncomeEntries.isEmpty()) return
      val rowH = 20f
      ensureSpace(24f + rowH * 2 + 12f)
      drawSectionTitle("Other Income Breakdown")

      val colWidths =
        floatArrayOf(
          CONTENT_WIDTH * 0.18f,
          CONTENT_WIDTH * 0.34f,
          CONTENT_WIDTH * 0.22f,
          CONTENT_WIDTH * 0.26f,
        )
      val aligns =
        arrayOf(Paint.Align.LEFT, Paint.Align.LEFT, Paint.Align.RIGHT, Paint.Align.LEFT)

      fun drawHeader() {
        drawTableRow(
          cells = listOf("Date", "Source", "Amount", "Note"),
          colWidths = colWidths,
          aligns = aligns,
          rowHeight = rowH,
          backgroundColor = COLOR_BG_HEADER,
          isHeader = true,
        )
      }

      drawHeader()
      summary.otherIncomeEntries.forEachIndexed { idx, entry ->
        ensureSpace(rowH) {
          drawSectionTitle("Other Income Breakdown (cont.)")
          drawHeader()
        }
        drawTableRow(
          cells =
            listOf(
              DateTimeUtils.formatDate(entry.dateMillis),
              entry.source,
              FormatUtils.formatCurrency(entry.amount, currency),
              entry.note.ifBlank { "—" },
            ),
          colWidths = colWidths,
          aligns = aligns,
          rowHeight = rowH,
          backgroundColor = if (idx % 2 == 0) Color.WHITE else COLOR_BG_SUBTLE,
        )
      }
      cursorY += 14f
    }

    private fun drawMarginScheduleSection() {
      val rowH = 20f
      ensureSpace(24f + rowH * 2 + 12f)
      drawSectionTitle("Configured Dealer Margin History")

      if (summary.marginHistory.isEmpty()) {
        drawEmptyNote("No dealer margins configured yet (calculated with ₹0.00/L).")
        cursorY += 8f
        return
      }

      val colWidths =
        floatArrayOf(
          CONTENT_WIDTH * 0.24f,
          CONTENT_WIDTH * 0.22f,
          CONTENT_WIDTH * 0.22f,
          CONTENT_WIDTH * 0.32f,
        )
      val aligns =
        arrayOf(Paint.Align.LEFT, Paint.Align.RIGHT, Paint.Align.RIGHT, Paint.Align.LEFT)

      fun drawHeader() {
        drawTableRow(
          cells = listOf("Effective From", "Petrol Margin", "Diesel Margin", "Note"),
          colWidths = colWidths,
          aligns = aligns,
          rowHeight = rowH,
          backgroundColor = COLOR_BG_HEADER,
          isHeader = true,
        )
      }

      drawHeader()
      summary.marginHistory.forEachIndexed { idx, cfg ->
        ensureSpace(rowH) {
          drawSectionTitle("Configured Dealer Margin History (cont.)")
          drawHeader()
        }
        drawTableRow(
          cells =
            listOf(
              DateTimeUtils.formatDate(cfg.effectiveFromMillis),
              FormatUtils.formatMarginRate(cfg.petrolMarginPerLitre),
              FormatUtils.formatMarginRate(cfg.dieselMarginPerLitre),
              cfg.note.ifBlank { "—" },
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
      canvas.drawText(title, MARGIN_H, cursorY + 11f, sectionHeaderPaint)
      fillPaint.color = COLOR_ORANGE
      canvas.drawRect(MARGIN_H, cursorY + 15f, MARGIN_H + 26f, cursorY + 17f, fillPaint)
      cursorY += 22f
    }

    private fun drawEmptyNote(message: String) {
      fillPaint.color = COLOR_BG_SUBTLE
      val rect = RectF(MARGIN_H, cursorY, PAGE_WIDTH - MARGIN_H, cursorY + 24f)
      canvas.drawRoundRect(rect, 4f, 4f, fillPaint)
      strokePaint.color = COLOR_BORDER
      strokePaint.strokeWidth = 0.6f
      canvas.drawRoundRect(rect, 4f, 4f, strokePaint)
      drawEllipsizedText(message, MARGIN_H + 10f, cursorY + 15f, CONTENT_WIDTH - 20f, subtitlePaint)
      cursorY += 28f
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
              textSize = 7.8f
            }
          isBold -> bodyBoldPaint
          else -> bodyPaint
        }

      var colX = left
      val textBaseline = top + (rowHeight - (cellPaint.descent() + cellPaint.ascent())) / 2f
      val cellPad = 4.5f

      cells.forEachIndexed { i, rawText ->
        val w = colWidths.getOrElse(i) { 60f }
        val maxTextW = max(6f, w - cellPad * 2f)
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

  private val CONTENT_TYPES_XML =
    """
    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
    <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
      <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
      <Default Extension="xml" ContentType="application/xml"/>
      <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
      <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
      <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
    </Types>
    """
      .trimIndent()

  private val ROOT_RELS_XML =
    """
    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
    <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
      <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
    </Relationships>
    """
      .trimIndent()

  private val WORKBOOK_XML =
    """
    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
    <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
      <sheets>
        <sheet name="Profit Report" sheetId="1" r:id="rId1"/>
      </sheets>
    </workbook>
    """
      .trimIndent()

  private val WORKBOOK_RELS_XML =
    """
    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
    <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
      <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
      <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
    </Relationships>
    """
      .trimIndent()

  private val STYLES_XML =
    """
    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
    <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
      <numFmts count="3">
        <numFmt numFmtId="164" formatCode="&quot;₹&quot;#,##0.00;-&quot;₹&quot;#,##0.00;&quot;₹&quot;0.00"/>
        <numFmt numFmtId="165" formatCode="#,##0.0"/>
        <numFmt numFmtId="166" formatCode="&quot;₹&quot;#,##0.000"/>
      </numFmts>
      <fonts count="5">
        <font><sz val="11"/><color rgb="FF0F172A"/><name val="Calibri"/></font>
        <font><b/><sz val="14"/><color rgb="FF0F172A"/><name val="Calibri"/></font>
        <font><b/><sz val="11"/><color rgb="FF0F172A"/><name val="Calibri"/></font>
        <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
        <font><i/><sz val="10"/><color rgb="FF475569"/><name val="Calibri"/></font>
      </fonts>
      <fills count="5">
        <fill><patternFill patternType="none"/></fill>
        <fill><patternFill patternType="gray125"/></fill>
        <fill><patternFill patternType="solid"><fgColor rgb="FFF1F5F9"/></patternFill></fill>
        <fill><patternFill patternType="solid"><fgColor rgb="FF0F172A"/></patternFill></fill>
        <fill><patternFill patternType="solid"><fgColor rgb="FFFFF7ED"/></patternFill></fill>
      </fills>
      <borders count="2">
        <border><left/><right/><top/><bottom/><diagonal/></border>
        <border>
          <left style="thin"><color rgb="FFCBD5E1"/></left>
          <right style="thin"><color rgb="FFCBD5E1"/></right>
          <top style="thin"><color rgb="FFCBD5E1"/></top>
          <bottom style="thin"><color rgb="FFCBD5E1"/></bottom>
          <diagonal/>
        </border>
      </borders>
      <cellStyleXfs count="1">
        <xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
      </cellStyleXfs>
      <cellXfs count="12">
        <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
        <xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/>
        <xf numFmtId="0" fontId="2" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1"/>
        <xf numFmtId="0" fontId="3" fillId="3" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1"/>
        <xf numFmtId="164" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyBorder="1"/>
        <xf numFmtId="165" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyBorder="1"/>
        <xf numFmtId="166" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyBorder="1"/>
        <xf numFmtId="164" fontId="2" fillId="4" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1"/>
        <xf numFmtId="165" fontId="2" fillId="4" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1"/>
        <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1"/>
        <xf numFmtId="0" fontId="2" fillId="4" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1"/>
        <xf numFmtId="0" fontId="4" fillId="0" borderId="0" xfId="0" applyFont="1"/>
      </cellXfs>
    </styleSheet>
    """
      .trimIndent()
}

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
import com.example.data.model.CreditDashboardSummary
import com.example.data.model.CreditStatus
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.max

object CreditReportExporter {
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
  private val COLOR_AMBER = Color.rgb(217, 119, 6)
  private val COLOR_TEXT_PRIMARY = Color.rgb(15, 23, 42)
  private val COLOR_TEXT_MUTED = Color.rgb(71, 85, 105)
  private val COLOR_BORDER = Color.rgb(203, 213, 225)
  private val COLOR_BG_SUBTLE = Color.rgb(248, 250, 252)
  private val COLOR_BG_HEADER = Color.rgb(241, 245, 249)
  private val COLOR_BG_TOTAL = Color.rgb(255, 247, 237)

  fun buildPdfFileName(): String =
    "FuelDesk_credit_report_${DateTimeUtils.dateKey(System.currentTimeMillis())}.pdf"

  fun buildExcelFileName(): String =
    "FuelDesk_credit_report_${DateTimeUtils.dateKey(System.currentTimeMillis())}.xlsx"

  fun createShareablePdfFile(
    context: Context,
    summary: CreditDashboardSummary,
    settings: AppSettingsEntity,
  ): File {
    val exportsDir = File(context.cacheDir, EXPORTS_DIR).apply { mkdirs() }
    cleanupOldExports(exportsDir)
    val file = File(exportsDir, buildPdfFileName())
    FileOutputStream(file).use { fos ->
      writeCreditPdf(summary = summary, settings = settings, outputStream = fos)
      fos.flush()
    }
    return file
  }

  fun createShareableExcelFile(
    context: Context,
    summary: CreditDashboardSummary,
    settings: AppSettingsEntity,
  ): File {
    val exportsDir = File(context.cacheDir, EXPORTS_DIR).apply { mkdirs() }
    cleanupOldExports(exportsDir)
    val file = File(exportsDir, buildExcelFileName())
    FileOutputStream(file).use { fos ->
      writeCreditExcel(summary = summary, settings = settings, outputStream = fos)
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

  fun writeCreditExcel(
    summary: CreditDashboardSummary,
    settings: AppSettingsEntity,
    outputStream: OutputStream,
  ) {
    val stationName = settings.stationName.trim().ifEmpty { "My Petrol Pump" }
    val generatedText = DateTimeUtils.formatDateTime(System.currentTimeMillis())

    val sheet1Rows = buildString {
      var rowIdx = 1
      fun nextRow(): Int = rowIdx.also { rowIdx++ }

      val r1 = nextRow()
      appendRow(r1) {
        appendInlineCell(col = 0, row = r1, text = "$stationName — Credit Management Report", style = 1)
      }
      val r2 = nextRow()
      appendRow(r2) {
        appendInlineCell(
          col = 0,
          row = r2,
          text = "Generated: $generatedText   |   Total Credit Records: ${summary.totalRecordsCount}",
          style = 9,
        )
      }
      nextRow()

      val rDashHdr = nextRow()
      appendRow(rDashHdr) {
        appendInlineCell(col = 0, row = rDashHdr, text = "CREDIT DASHBOARD SUMMARY", style = 2)
        appendInlineCell(col = 1, row = rDashHdr, text = "Amount (INR)", style = 2)
        appendInlineCell(col = 2, row = rDashHdr, text = "Status Breakdown", style = 2)
      }
      val summaryRows =
        listOf(
          Triple("Total Credit Given", summary.totalCreditGiven, "${summary.totalRecordsCount} records"),
          Triple(
            "Total Payments Received",
            summary.totalPaymentsReceived,
            "${summary.allPaymentHistory.size} payment entries",
          ),
          Triple(
            "Total Remaining Pending Credit",
            summary.totalRemainingPending,
            "${summary.pendingCount} Pending, ${summary.partiallyPaidCount} Partial, ${summary.paidCount} Paid",
          ),
        )
      summaryRows.forEachIndexed { idx, (label, amount, details) ->
        val r = nextRow()
        val isTotal = idx == 2
        appendRow(r) {
          appendInlineCell(col = 0, row = r, text = label, style = if (isTotal) 8 else 7)
          appendNumericCell(col = 1, row = r, value = amount, style = if (isTotal) 6 else 4)
          appendInlineCell(col = 2, row = r, text = details, style = if (isTotal) 8 else 7)
        }
      }

      nextRow()

      val rLedgerTitle = nextRow()
      appendRow(rLedgerTitle) {
        appendInlineCell(col = 0, row = rLedgerTitle, text = "CREDIT RECORDS", style = 2)
      }
      val headers =
        listOf(
          "Person Name",
          "Mobile Number",
          "Credit Date",
          "Original Credit (INR)",
          "Amount Paid (INR)",
          "Remaining Balance (INR)",
          "Payment Status",
          "Description",
        )
      val rHdr = nextRow()
      appendRow(rHdr) {
        headers.forEachIndexed { colIdx, title ->
          appendInlineCell(col = colIdx, row = rHdr, text = title, style = 3)
        }
      }

      if (summary.records.isEmpty()) {
        val rEmpty = nextRow()
        appendRow(rEmpty) {
          appendInlineCell(col = 0, row = rEmpty, text = "No credit records saved yet.", style = 7)
        }
      } else {
        summary.records.forEach { item ->
          val r = nextRow()
          appendRow(r) {
            appendInlineCell(col = 0, row = r, text = item.record.personName, style = 7)
            appendInlineCell(
              col = 1,
              row = r,
              text = item.record.phoneNumber.ifBlank { "—" },
              style = 7,
            )
            appendInlineCell(
              col = 2,
              row = r,
              text = DateTimeUtils.formatDate(item.record.creditDateMillis),
              style = 7,
            )
            appendNumericCell(col = 3, row = r, value = item.record.creditAmount, style = 4)
            appendNumericCell(col = 4, row = r, value = item.amountPaid, style = 4)
            appendNumericCell(col = 5, row = r, value = item.remainingAmount, style = 4)
            appendInlineCell(col = 6, row = r, text = item.status.displayName, style = 7)
            val detailSummary =
              buildList {
                  add(item.record.displayBillId())
                  if (item.record.fuelType.isNotBlank()) {
                    val fuelLabel =
                      item.record.fuelType.lowercase().replaceFirstChar { it.uppercase() }
                    if (item.record.quantityLitres > 0.0) {
                      add("$fuelLabel ${FormatUtils.formatLitres(item.record.quantityLitres)}")
                    } else {
                      add(fuelLabel)
                    }
                  }
                  val veh = item.record.vehicleNumber.ifBlank { item.record.description }
                  if (veh.isNotBlank()) add(veh)
                  if (item.record.notes.isNotBlank()) add(item.record.notes)
                }
                .joinToString(" • ")
            appendInlineCell(
              col = 7,
              row = r,
              text = detailSummary.ifBlank { "—" },
              style = 7,
            )
          }
        }
        val rTot = nextRow()
        appendRow(rTot) {
          appendInlineCell(col = 0, row = rTot, text = "TOTAL", style = 8)
          appendInlineCell(col = 1, row = rTot, text = "${summary.totalRecordsCount} entries", style = 8)
          appendInlineCell(col = 2, row = rTot, text = "—", style = 8)
          appendNumericCell(col = 3, row = rTot, value = summary.totalCreditGiven, style = 6)
          appendNumericCell(col = 4, row = rTot, value = summary.totalPaymentsReceived, style = 6)
          appendNumericCell(col = 5, row = rTot, value = summary.totalRemainingPending, style = 6)
          appendInlineCell(
            col = 6,
            row = rTot,
            text = "${summary.pendingCount + summary.partiallyPaidCount} Open",
            style = 8,
          )
          appendInlineCell(col = 7, row = rTot, text = "", style = 8)
        }
      }
    }

    val sheet2Rows = buildString {
      var rowIdx = 1
      fun nextRow(): Int = rowIdx.also { rowIdx++ }

      val r1 = nextRow()
      appendRow(r1) {
        appendInlineCell(col = 0, row = r1, text = "$stationName — Credit Payment History", style = 1)
      }
      val r2 = nextRow()
      appendRow(r2) {
        appendInlineCell(
          col = 0,
          row = r2,
          text = "Generated: $generatedText   |   Total Payments: ${summary.allPaymentHistory.size}",
          style = 9,
        )
      }
      nextRow()

      val payHeaders =
        listOf(
          "Payment Date",
          "Person Name",
          "Mobile Number",
          "Amount Paid (INR)",
          "Original Credit (INR)",
          "Payment Note",
        )
      val rHdr = nextRow()
      appendRow(rHdr) {
        payHeaders.forEachIndexed { colIdx, title ->
          appendInlineCell(col = colIdx, row = rHdr, text = title, style = 3)
        }
      }

      if (summary.allPaymentHistory.isEmpty()) {
        val rEmpty = nextRow()
        appendRow(rEmpty) {
          appendInlineCell(col = 0, row = rEmpty, text = "No credit payments recorded yet.", style = 7)
        }
      } else {
        summary.allPaymentHistory.forEach { item ->
          val r = nextRow()
          appendRow(r) {
            appendInlineCell(
              col = 0,
              row = r,
              text = DateTimeUtils.formatDate(item.payment.paymentDateMillis),
              style = 7,
            )
            appendInlineCell(col = 1, row = r, text = item.personName, style = 7)
            appendInlineCell(col = 2, row = r, text = item.phoneNumber.ifBlank { "—" }, style = 7)
            appendNumericCell(col = 3, row = r, value = item.payment.amountPaid, style = 4)
            appendNumericCell(col = 4, row = r, value = item.originalCreditAmount, style = 4)
            appendInlineCell(col = 5, row = r, text = item.payment.note.ifBlank { "—" }, style = 7)
          }
        }
        val rTot = nextRow()
        appendRow(rTot) {
          appendInlineCell(col = 0, row = rTot, text = "TOTAL RECEIVED", style = 8)
          appendInlineCell(
            col = 1,
            row = rTot,
            text = "${summary.allPaymentHistory.size} payments",
            style = 8,
          )
          appendInlineCell(col = 2, row = rTot, text = "—", style = 8)
          appendNumericCell(
            col = 3,
            row = rTot,
            value = summary.allPaymentHistory.sumOf { it.payment.amountPaid },
            style = 6,
          )
          appendInlineCell(col = 4, row = rTot, text = "—", style = 8)
          appendInlineCell(col = 5, row = rTot, text = "", style = 8)
        }
      }
    }

    val sheet1Xml =
      """
      <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
      <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
        <cols>
          <col min="1" max="1" width="24" customWidth="1"/>
          <col min="2" max="2" width="18" customWidth="1"/>
          <col min="3" max="3" width="18" customWidth="1"/>
          <col min="4" max="4" width="22" customWidth="1"/>
          <col min="5" max="5" width="20" customWidth="1"/>
          <col min="6" max="6" width="22" customWidth="1"/>
          <col min="7" max="7" width="18" customWidth="1"/>
          <col min="8" max="8" width="28" customWidth="1"/>
        </cols>
        <sheetData>
      $sheet1Rows
        </sheetData>
      </worksheet>
      """
        .trimIndent()

    val sheet2Xml =
      """
      <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
      <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
        <cols>
          <col min="1" max="1" width="18" customWidth="1"/>
          <col min="2" max="2" width="24" customWidth="1"/>
          <col min="3" max="3" width="18" customWidth="1"/>
          <col min="4" max="4" width="20" customWidth="1"/>
          <col min="5" max="5" width="22" customWidth="1"/>
          <col min="6" max="6" width="28" customWidth="1"/>
        </cols>
        <sheetData>
      $sheet2Rows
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
      writeZipEntry(zip, "xl/worksheets/sheet1.xml", sheet1Xml)
      writeZipEntry(zip, "xl/worksheets/sheet2.xml", sheet2Xml)
    }
  }

  fun writeCreditPdf(
    summary: CreditDashboardSummary,
    settings: AppSettingsEntity,
    outputStream: OutputStream,
  ) {
    val document = PdfDocument()
    val renderer = CreditPdfRenderer(document, summary, settings)
    try {
      renderer.render()
      document.writeTo(outputStream)
    } finally {
      document.close()
    }
  }

  private class CreditPdfRenderer(
    private val document: PdfDocument,
    private val summary: CreditDashboardSummary,
    settings: AppSettingsEntity,
  ) {
    private val stationName = settings.stationName.trim().ifEmpty { "My Petrol Pump" }
    private val currency = FormatUtils.INR_SYMBOL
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
      drawCreditSummaryGrid()
      drawCreditRecordsTable()
      drawPaymentHistoryTable()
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
        text = "$stationName • Credit Management Report",
        x = MARGIN_H,
        y = footerTopY + 4f,
        maxWidth = CONTENT_WIDTH * 0.60f,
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
        text = "$stationName — Credit Management Report (Continued)",
        x = MARGIN_H + 10f,
        y = cursorY + 14.5f,
        maxWidth = CONTENT_WIDTH - 20f,
        paint = bodyBoldPaint,
      )
      cursorY += 30f
    }

    private fun drawHeader() {
      val headerHeight = 68f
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
        maxWidth = CONTENT_WIDTH - 180f,
        paint = titlePaint,
      )

      val badgeText = "CREDIT MANAGEMENT REPORT"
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
        text = "Customer Credit Ledger & Payment Recovery History",
        x = MARGIN_H + 14f,
        y = cursorY + 40f,
        maxWidth = CONTENT_WIDTH - 24f,
        paint = subtitlePaint,
      )
      drawEllipsizedText(
        text = "Generated: $generatedAtText  •  Total Records: ${summary.totalRecordsCount}",
        x = MARGIN_H + 14f,
        y = cursorY + 56f,
        maxWidth = CONTENT_WIDTH - 24f,
        paint = bodyBoldPaint,
      )
      cursorY += headerHeight + 14f
    }

    private fun drawCreditSummaryGrid() {
      val cardGap = 9f
      val cardWidth = (CONTENT_WIDTH - cardGap) / 2f
      val cardHeight = 48f
      ensureSpace(24f + cardHeight * 2 + cardGap + 12f)

      drawSectionTitle("Credit Dashboard Summary")

      val cards =
        listOf(
          Triple(
            "TOTAL CREDIT GIVEN",
            FormatUtils.formatCurrency(summary.totalCreditGiven, currency),
            "${summary.totalRecordsCount} total credit entries",
          ) to COLOR_BLUE,
          Triple(
            "PAYMENTS RECEIVED",
            FormatUtils.formatCurrency(summary.totalPaymentsReceived, currency),
            "${summary.allPaymentHistory.size} recorded payments",
          ) to COLOR_EMERALD,
          Triple(
            "REMAINING PENDING CREDIT",
            FormatUtils.formatCurrency(summary.totalRemainingPending, currency),
            "${summary.pendingCount + summary.partiallyPaidCount} unpaid / partial accounts",
          ) to if (summary.totalRemainingPending > 0.01) COLOR_CRIMSON else COLOR_EMERALD,
          Triple(
            "ACCOUNT STATUS",
            "${summary.paidCount} Paid / ${summary.totalRecordsCount} Total",
            "${summary.pendingCount} Pending • ${summary.partiallyPaidCount} Partially Paid",
          ) to COLOR_AMBER,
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

      cursorY += cardHeight * 2 + cardGap + 14f
    }

    private fun drawCreditRecordsTable() {
      val rowH = 21f
      ensureSpace(26f + rowH * 2 + 12f)
      drawSectionTitle("Credit Records & Status")

      if (summary.records.isEmpty()) {
        drawEmptyNote("No credit records saved yet.")
        cursorY += 10f
        return
      }

      val colWidths =
        floatArrayOf(
          CONTENT_WIDTH * 0.19f, // Name
          CONTENT_WIDTH * 0.14f, // Mobile
          CONTENT_WIDTH * 0.12f, // Date
          CONTENT_WIDTH * 0.13f, // Original
          CONTENT_WIDTH * 0.12f, // Paid
          CONTENT_WIDTH * 0.13f, // Remaining
          CONTENT_WIDTH * 0.17f, // Status
        )
      val aligns =
        arrayOf(
          Paint.Align.LEFT,
          Paint.Align.LEFT,
          Paint.Align.LEFT,
          Paint.Align.RIGHT,
          Paint.Align.RIGHT,
          Paint.Align.RIGHT,
          Paint.Align.CENTER,
        )

      fun drawTableHeader() {
        drawTableRow(
          cells = listOf("Name", "Mobile", "Date", "Original", "Paid", "Remaining", "Status"),
          colWidths = colWidths,
          aligns = aligns,
          rowHeight = rowH + 2f,
          backgroundColor = COLOR_BG_HEADER,
          isHeader = true,
        )
      }

      drawTableHeader()
      summary.records.forEachIndexed { idx, item ->
        ensureSpace(rowH) {
          drawSectionTitle("Credit Records & Status (cont.)")
          drawTableHeader()
        }
        val statusColor =
          when (item.status) {
            CreditStatus.PAID -> COLOR_EMERALD
            CreditStatus.PARTIALLY_PAID -> COLOR_AMBER
            CreditStatus.PENDING -> COLOR_CRIMSON
          }
        drawTableRow(
          cells =
            listOf(
              "${item.record.personName} (${item.record.displayBillId()})",
              item.record.phoneNumber.ifBlank { "—" },
              DateTimeUtils.formatShortDate(item.record.creditDateMillis),
              FormatUtils.formatCurrency(item.record.creditAmount, currency),
              FormatUtils.formatCurrency(item.amountPaid, currency),
              FormatUtils.formatCurrency(item.remainingAmount, currency),
              item.status.displayName,
            ),
          colWidths = colWidths,
          aligns = aligns,
          rowHeight = rowH,
          backgroundColor = if (idx % 2 == 0) Color.WHITE else COLOR_BG_SUBTLE,
          lastColColor = statusColor,
        )
      }

      ensureSpace(rowH + 2f) {
        drawSectionTitle("Credit Records & Status (cont.)")
        drawTableHeader()
      }
      drawTableRow(
        cells =
          listOf(
            "TOTAL",
            "${summary.totalRecordsCount} entries",
            "—",
            FormatUtils.formatCurrency(summary.totalCreditGiven, currency),
            FormatUtils.formatCurrency(summary.totalPaymentsReceived, currency),
            FormatUtils.formatCurrency(summary.totalRemainingPending, currency),
            "${summary.pendingCount + summary.partiallyPaidCount} Open",
          ),
        colWidths = colWidths,
        aligns = aligns,
        rowHeight = rowH + 2f,
        backgroundColor = COLOR_BG_TOTAL,
        isBold = true,
      )
      cursorY += 14f
    }

    private fun drawPaymentHistoryTable() {
      val rowH = 20f
      ensureSpace(26f + rowH * 2 + 12f)
      drawSectionTitle("Payment History")

      if (summary.allPaymentHistory.isEmpty()) {
        drawEmptyNote("No credit payments recorded yet.")
        cursorY += 10f
        return
      }

      val colWidths =
        floatArrayOf(
          CONTENT_WIDTH * 0.16f, // Payment Date
          CONTENT_WIDTH * 0.25f, // Person
          CONTENT_WIDTH * 0.16f, // Mobile
          CONTENT_WIDTH * 0.18f, // Paid
          CONTENT_WIDTH * 0.25f, // Note
        )
      val aligns =
        arrayOf(
          Paint.Align.LEFT,
          Paint.Align.LEFT,
          Paint.Align.LEFT,
          Paint.Align.RIGHT,
          Paint.Align.LEFT,
        )

      fun drawHeader() {
        drawTableRow(
          cells = listOf("Date", "Customer", "Mobile", "Amount Paid", "Note"),
          colWidths = colWidths,
          aligns = aligns,
          rowHeight = rowH + 2f,
          backgroundColor = COLOR_BG_HEADER,
          isHeader = true,
        )
      }

      drawHeader()
      summary.allPaymentHistory.forEachIndexed { idx, item ->
        ensureSpace(rowH) {
          drawSectionTitle("Payment History (cont.)")
          drawHeader()
        }
        drawTableRow(
          cells =
            listOf(
              DateTimeUtils.formatDate(item.payment.paymentDateMillis),
              item.personName,
              item.phoneNumber.ifBlank { "—" },
              FormatUtils.formatCurrency(item.payment.amountPaid, currency),
              item.payment.note.ifBlank { "—" },
            ),
          colWidths = colWidths,
          aligns = aligns,
          rowHeight = rowH,
          backgroundColor = if (idx % 2 == 0) Color.WHITE else COLOR_BG_SUBTLE,
        )
      }

      ensureSpace(rowH + 2f) {
        drawSectionTitle("Payment History (cont.)")
        drawHeader()
      }
      drawTableRow(
        cells =
          listOf(
            "TOTAL",
            "${summary.allPaymentHistory.size} payments",
            "—",
            FormatUtils.formatCurrency(summary.allPaymentHistory.sumOf { it.payment.amountPaid }, currency),
            "",
          ),
        colWidths = colWidths,
        aligns = aligns,
        rowHeight = rowH + 2f,
        backgroundColor = COLOR_BG_TOTAL,
        isBold = true,
      )
      cursorY += 12f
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
      lastColColor: Int? = null,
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

      val basePaint =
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
      val textBaseline = top + (rowHeight - (basePaint.descent() + basePaint.ascent())) / 2f
      val cellPad = 4.5f

      cells.forEachIndexed { i, rawText ->
        val paintForCell =
          if (lastColColor != null && i == cells.lastIndex && !isHeader && !isBold) {
            TextPaint(bodyBoldPaint).apply { color = lastColColor }
          } else {
            basePaint
          }
        val w = colWidths.getOrElse(i) { 60f }
        val maxTextW = max(6f, w - cellPad * 2f)
        val clipped =
          TextUtils.ellipsize(rawText, paintForCell, maxTextW, TextUtils.TruncateAt.END).toString()
        val align = aligns.getOrElse(i) { Paint.Align.LEFT }
        val drawX =
          when (align) {
            Paint.Align.RIGHT -> colX + w - cellPad - paintForCell.measureText(clipped)
            Paint.Align.CENTER -> colX + (w - paintForCell.measureText(clipped)) / 2f
            Paint.Align.LEFT -> colX + cellPad
          }
        canvas.drawText(clipped, drawX, textBaseline, paintForCell)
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

  private val CONTENT_TYPES_XML =
    """
    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
    <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
      <Default Extension="rels" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.relationships+xml"/>
      <Default Extension="xml" ContentType="application/xml"/>
      <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
      <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
      <Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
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
        <sheet name="Credit Records" sheetId="1" r:id="rId1"/>
        <sheet name="Payment History" sheetId="2" r:id="rId2"/>
      </sheets>
    </workbook>
    """
      .trimIndent()

  private val WORKBOOK_RELS_XML =
    """
    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
    <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
      <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
      <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/>
      <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
    </Relationships>
    """
      .trimIndent()

  private val STYLES_XML =
    """
    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
    <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
      <numFmts count="1">
        <numFmt numFmtId="164" formatCode="&quot;₹&quot;#,##0.00;-&quot;₹&quot;#,##0.00;&quot;₹&quot;0.00"/>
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
      <cellXfs count="10">
        <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
        <xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/>
        <xf numFmtId="0" fontId="2" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1"/>
        <xf numFmtId="0" fontId="3" fillId="3" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1"/>
        <xf numFmtId="164" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyBorder="1"/>
        <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
        <xf numFmtId="164" fontId="2" fillId="4" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1"/>
        <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1"/>
        <xf numFmtId="0" fontId="2" fillId="4" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1"/>
        <xf numFmtId="0" fontId="4" fillId="0" borderId="0" xfId="0" applyFont="1"/>
      </cellXfs>
    </styleSheet>
    """
      .trimIndent()
}

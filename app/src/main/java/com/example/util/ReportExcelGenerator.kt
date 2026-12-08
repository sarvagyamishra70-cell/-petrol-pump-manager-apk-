package com.example.util

import android.content.Context
import com.example.data.model.AppSettingsEntity
import com.example.data.model.PumpReportData
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Generates clean, well-formatted OOXML Excel (.xlsx) reports for Daily, Weekly, Monthly,
 * and Custom Date Ranges without requiring external spreadsheet libraries.
 */
object ReportExcelGenerator {
  private const val EXPORTS_DIR = "exports"

  fun buildExcelFileName(report: PumpReportData): String {
    val startKey = DateTimeUtils.dateKey(report.startMillis)
    val endKey = DateTimeUtils.dateKey(report.endMillis)
    val rangeSuffix = if (startKey == endKey) startKey else "${startKey}_to_${endKey}"
    return "FuelDesk_${report.period.name.lowercase()}_report_$rangeSuffix.xlsx"
  }

  fun createShareableExcelFile(
    context: Context,
    report: PumpReportData,
    settings: AppSettingsEntity,
  ): File {
    val exportsDir = File(context.cacheDir, EXPORTS_DIR).apply { mkdirs() }
    val file = File(exportsDir, buildExcelFileName(report))
    FileOutputStream(file).use { fos ->
      writeReportExcel(report = report, settings = settings, outputStream = fos)
      fos.flush()
    }
    return file
  }

  fun writeReportExcel(
    report: PumpReportData,
    settings: AppSettingsEntity,
    outputStream: OutputStream,
  ) {
    val stationName = settings.stationName.trim().ifEmpty { "My Petrol Pump" }
    val startKey = DateTimeUtils.dateKey(report.startMillis)
    val endKey = DateTimeUtils.dateKey(report.endMillis)
    val rangeLabel =
      if (startKey == endKey) {
        DateTimeUtils.formatDate(report.startMillis)
      } else {
        "${DateTimeUtils.formatDate(report.startMillis)} to ${DateTimeUtils.formatDate(report.endMillis)}"
      }
    val generatedText = DateTimeUtils.formatDateTime(System.currentTimeMillis())

    val rowsXml = buildString {
      var rowIdx = 1
      fun nextRow(): Int = rowIdx++

      // Title & metadata
      val r1 = nextRow()
      appendRow(r1) {
        appendInlineCell(col = 0, row = r1, text = "$stationName — ${report.period.displayName} Operations Report", style = 1)
      }
      val r2 = nextRow()
      appendRow(r2) {
        appendInlineCell(
          col = 0,
          row = r2,
          text = "Period: ${report.period.displayName} ($rangeLabel)   |   Generated: $generatedText",
          style = 11,
        )
      }
      nextRow()

      // Section 1: Overview KPIs
      val rKpiTitle = nextRow()
      appendRow(rKpiTitle) {
        appendInlineCell(col = 0, row = rKpiTitle, text = "OVERVIEW & SALES SUMMARY", style = 2)
        appendInlineCell(col = 1, row = rKpiTitle, text = "Value", style = 2)
        appendInlineCell(col = 2, row = rKpiTitle, text = "Details", style = 2)
      }
      val kpiRows =
        listOf(
          Triple("Total Sales Revenue (INR)", report.totalSalesAmount, 4) to "${report.salesCount} sale entries",
          Triple("Total Fuel Sold (L)", report.totalLitresSold, 5) to "Petrol + Diesel",
          Triple("Petrol Litres Sold (L)", report.petrolLitresSold, 5) to FormatUtils.formatCurrency(report.petrolSalesAmount, settings.currencySymbol),
          Triple("Petrol Sales Amount (INR)", report.petrolSalesAmount, 4) to "Period total",
          Triple("Diesel Litres Sold (L)", report.dieselLitresSold, 5) to FormatUtils.formatCurrency(report.dieselSalesAmount, settings.currencySymbol),
          Triple("Diesel Sales Amount (INR)", report.dieselSalesAmount, 4) to "Period total",
          Triple("Total Expenses (INR)", report.totalExpensesAmount, 4) to "${report.expensesCount} expense entries",
          Triple("Fuel Deliveries Received (L)", report.totalDeliveriesLitres, 5) to "${report.deliveries.size} deliveries",
          Triple("Fuel Purchase Amount (INR)", report.totalDeliveriesPurchaseAmount, 4) to "Period tanker purchases",
        )
      kpiRows.forEach { (metric, detail) ->
        val r = nextRow()
        appendRow(r) {
          appendInlineCell(col = 0, row = r, text = metric.first, style = 9)
          appendNumericCell(col = 1, row = r, value = metric.second, style = metric.third)
          appendInlineCell(col = 2, row = r, text = detail, style = 9)
        }
      }

      // Section 2: Estimated Profit Summary
      nextRow()
      val profit = report.profitSummary
      val rProfitHdr = nextRow()
      appendRow(rProfitHdr) {
        appendInlineCell(col = 0, row = rProfitHdr, text = "ESTIMATED PROFIT SUMMARY", style = 2)
        appendInlineCell(col = 1, row = rProfitHdr, text = "Amount / Litres", style = 2)
        appendInlineCell(col = 2, row = rProfitHdr, text = "Notes", style = 2)
      }
      val profitRows =
        listOf(
          Triple("Petrol Estimated Earnings (INR)", profit.petrolEarnings, 4) to "Avg Margin ${FormatUtils.formatMarginRate(profit.petrolEffectiveAverageMargin)}",
          Triple("Diesel Estimated Earnings (INR)", profit.dieselEarnings, 4) to "Avg Margin ${FormatUtils.formatMarginRate(profit.dieselEffectiveAverageMargin)}",
          Triple("Total Fuel Earnings (INR)", profit.totalFuelEarnings, 7) to "Based on configured margins",
          Triple("Other Income (INR)", profit.otherIncome, 4) to "${profit.otherIncomeEntries.size} entries",
          Triple("Operating Expenses (INR)", profit.totalExpenses, 4) to "Deducted in net earnings",
          Triple("Estimated Net Earnings (INR)", profit.estimatedNetEarnings, 7) to "Fuel Earnings + Other Income - Expenses",
        )
      profitRows.forEach { (metric, note) ->
        val r = nextRow()
        appendRow(r) {
          appendInlineCell(col = 0, row = r, text = metric.first, style = if (metric.third == 7) 10 else 9)
          appendNumericCell(col = 1, row = r, value = metric.second, style = metric.third)
          appendInlineCell(col = 2, row = r, text = note, style = 9)
        }
      }

      // Section 3: Fuel Stock Summary (Opening, Received, Sold, Adjustments, Closing)
      nextRow()
      val rStockTitle = nextRow()
      appendRow(rStockTitle) {
        appendInlineCell(col = 0, row = rStockTitle, text = "FUEL STOCK SUMMARY (LITRES)", style = 2)
      }
      val rStockHdr = nextRow()
      appendRow(rStockHdr) {
        appendInlineCell(col = 0, row = rStockHdr, text = "Stock Metric", style = 3)
        appendInlineCell(col = 1, row = rStockHdr, text = "Petrol (L)", style = 3)
        appendInlineCell(col = 2, row = rStockHdr, text = "Diesel (L)", style = 3)
      }
      val pStock = report.fuelStockSummary.petrol
      val dStock = report.fuelStockSummary.diesel
      val stockRows =
        listOf(
          Triple("Opening Stock", pStock.openingStockLitres, dStock.openingStockLitres) to false,
          Triple("Total Received", pStock.totalReceivedLitres, dStock.totalReceivedLitres) to false,
          Triple("Total Sold", pStock.totalSoldLitres, dStock.totalSoldLitres) to false,
          Triple("Dip Adjustments", pStock.adjustmentsLitres, dStock.adjustmentsLitres) to false,
          Triple("Closing Stock", pStock.closingStockLitres, dStock.closingStockLitres) to true,
        )
      stockRows.forEach { (vals, isBold) ->
        val r = nextRow()
        val labelStyle = if (isBold) 10 else 9
        val numStyle = if (isBold) 8 else 5
        appendRow(r) {
          appendInlineCell(col = 0, row = r, text = vals.first, style = labelStyle)
          appendNumericCell(col = 1, row = r, value = vals.second, style = numStyle)
          appendNumericCell(col = 2, row = r, value = vals.third, style = numStyle)
        }
      }

      // Section 4: Payment Breakdown
      nextRow()
      val pay = report.paymentSummary
      val rPayTitle = nextRow()
      appendRow(rPayTitle) {
        appendInlineCell(col = 0, row = rPayTitle, text = "PAYMENT BREAKDOWN", style = 2)
      }
      val rPayHdr = nextRow()
      appendRow(rPayHdr) {
        appendInlineCell(col = 0, row = rPayHdr, text = "Payment Mode", style = 3)
        appendInlineCell(col = 1, row = rPayHdr, text = "Amount (INR)", style = 3)
        appendInlineCell(col = 2, row = rPayHdr, text = "Share %", style = 3)
      }
      val totalPay = pay.totalAmount.takeIf { it > 0.0 } ?: 1.0
      val paymentRows =
        listOf(
          "Cash" to pay.cashAmount,
          "UPI" to pay.upiAmount,
          "Card" to pay.cardAmount,
          "Credit" to pay.creditAmount,
        )
      paymentRows.forEach { (label, amount) ->
        val pct = (amount / totalPay) * 100.0
        val r = nextRow()
        appendRow(r) {
          appendInlineCell(col = 0, row = r, text = label, style = 9)
          appendNumericCell(col = 1, row = r, value = amount, style = 4)
          appendInlineCell(col = 2, row = r, text = String.format(Locale.US, "%.1f%%", pct), style = 9)
        }
      }
      val rPayTotal = nextRow()
      appendRow(rPayTotal) {
        appendInlineCell(col = 0, row = rPayTotal, text = "Total Payments", style = 10)
        appendNumericCell(col = 1, row = rPayTotal, value = pay.totalAmount, style = 7)
        appendInlineCell(col = 2, row = rPayTotal, text = if (pay.totalAmount > 0.0) "100.0%" else "0.0%", style = 10)
      }

      // Section 5: Expenses by Category
      if (report.expensesByCategory.isNotEmpty()) {
        nextRow()
        val rExpTitle = nextRow()
        appendRow(rExpTitle) {
          appendInlineCell(col = 0, row = rExpTitle, text = "EXPENSES BY CATEGORY", style = 2)
        }
        val rExpHdr = nextRow()
        appendRow(rExpHdr) {
          appendInlineCell(col = 0, row = rExpHdr, text = "Category", style = 3)
          appendInlineCell(col = 1, row = rExpHdr, text = "Amount (INR)", style = 3)
          appendInlineCell(col = 2, row = rExpHdr, text = "Entries", style = 3)
        }
        report.expensesByCategory.forEach { cat ->
          val r = nextRow()
          appendRow(r) {
            appendInlineCell(col = 0, row = r, text = cat.category, style = 9)
            appendNumericCell(col = 1, row = r, value = cat.amount, style = 4)
            appendInlineCell(col = 2, row = r, text = "${cat.count} entries", style = 9)
          }
        }
      }

      // Section 6: Daily Profit Breakdown (for Weekly / Monthly / Custom ranges)
      if (profit.dailyRows.isNotEmpty()) {
        nextRow()
        val rDailyTitle = nextRow()
        appendRow(rDailyTitle) {
          appendInlineCell(col = 0, row = rDailyTitle, text = "DAILY BREAKDOWN", style = 2)
        }
        val rDailyHdr = nextRow()
        appendRow(rDailyHdr) {
          appendInlineCell(col = 0, row = rDailyHdr, text = "Date", style = 3)
          appendInlineCell(col = 1, row = rDailyHdr, text = "Petrol (L)", style = 3)
          appendInlineCell(col = 2, row = rDailyHdr, text = "Petrol Earnings", style = 3)
          appendInlineCell(col = 3, row = rDailyHdr, text = "Diesel (L)", style = 3)
          appendInlineCell(col = 4, row = rDailyHdr, text = "Diesel Earnings", style = 3)
          appendInlineCell(col = 5, row = rDailyHdr, text = "Expenses", style = 3)
          appendInlineCell(col = 6, row = rDailyHdr, text = "Net Earnings", style = 3)
        }
        profit.dailyRows.forEach { row ->
          val r = nextRow()
          appendRow(r) {
            appendInlineCell(col = 0, row = r, text = DateTimeUtils.formatDate(row.dateMillis), style = 9)
            appendNumericCell(col = 1, row = r, value = row.petrolLitresSold, style = 5)
            appendNumericCell(col = 2, row = r, value = row.petrolEarnings, style = 4)
            appendNumericCell(col = 3, row = r, value = row.dieselLitresSold, style = 5)
            appendNumericCell(col = 4, row = r, value = row.dieselEarnings, style = 4)
            appendNumericCell(col = 5, row = r, value = row.expenses, style = 4)
            appendNumericCell(col = 6, row = r, value = row.estimatedNetEarnings, style = 4)
          }
        }
      }

      // Section 7: Fuel Deliveries
      if (report.deliveries.isNotEmpty()) {
        nextRow()
        val rDelTitle = nextRow()
        appendRow(rDelTitle) {
          appendInlineCell(col = 0, row = rDelTitle, text = "FUEL DELIVERIES IN PERIOD", style = 2)
        }
        val rDelHdr = nextRow()
        appendRow(rDelHdr) {
          appendInlineCell(col = 0, row = rDelHdr, text = "Date & Time", style = 3)
          appendInlineCell(col = 1, row = rDelHdr, text = "Fuel", style = 3)
          appendInlineCell(col = 2, row = rDelHdr, text = "Received (L)", style = 3)
          appendInlineCell(col = 3, row = rDelHdr, text = "Purchase Amount (INR)", style = 3)
          appendInlineCell(col = 4, row = rDelHdr, text = "Note", style = 3)
        }
        report.deliveries.forEach { del ->
          val r = nextRow()
          appendRow(r) {
            appendInlineCell(col = 0, row = r, text = DateTimeUtils.formatDateTime(del.timestampMillis), style = 9)
            appendInlineCell(col = 1, row = r, text = del.fuelType.displayName, style = 9)
            appendNumericCell(col = 2, row = r, value = del.litresReceived, style = 5)
            appendNumericCell(col = 3, row = r, value = del.purchaseAmount, style = 4)
            appendInlineCell(col = 4, row = r, text = del.note.ifBlank { "—" }, style = 9)
          }
        }
      }

      // Section 8: Current Tank Status
      nextRow()
      val rTankTitle = nextRow()
      appendRow(rTankTitle) {
        appendInlineCell(col = 0, row = rTankTitle, text = "CURRENT TANK STATUS", style = 2)
      }
      val rTankHdr = nextRow()
      appendRow(rTankHdr) {
        appendInlineCell(col = 0, row = rTankHdr, text = "Fuel Tank", style = 3)
        appendInlineCell(col = 1, row = rTankHdr, text = "Current Stock (L)", style = 3)
        appendInlineCell(col = 2, row = rTankHdr, text = "Capacity (L)", style = 3)
        appendInlineCell(col = 3, row = rTankHdr, text = "Fill %", style = 3)
        appendInlineCell(col = 4, row = rTankHdr, text = "Status", style = 3)
      }
      listOf(report.petrolTank, report.dieselTank).forEach { tank ->
        val r = nextRow()
        appendRow(r) {
          appendInlineCell(col = 0, row = r, text = tank.fuelType.displayName, style = 9)
          appendNumericCell(col = 1, row = r, value = tank.currentStockLitres, style = 5)
          appendNumericCell(col = 2, row = r, value = tank.capacityLitres, style = 5)
          appendInlineCell(col = 3, row = r, text = "${(tank.stockPercentage * 100f).toInt()}%", style = 9)
          appendInlineCell(col = 4, row = r, text = if (tank.isLowStock) "LOW STOCK" else "OK", style = 9)
        }
      }
    }

    val sheetXml =
      """
      <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
      <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
        <cols>
          <col min="1" max="1" width="32" customWidth="1"/>
          <col min="2" max="2" width="22" customWidth="1"/>
          <col min="3" max="3" width="26" customWidth="1"/>
          <col min="4" max="4" width="22" customWidth="1"/>
          <col min="5" max="5" width="22" customWidth="1"/>
          <col min="6" max="6" width="18" customWidth="1"/>
          <col min="7" max="7" width="22" customWidth="1"/>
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
        <sheet name="Operations Report" sheetId="1" r:id="rId1"/>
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

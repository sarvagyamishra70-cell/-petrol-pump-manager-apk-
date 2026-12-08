package com.example.trial

import android.content.Context
import android.net.Uri
import com.example.data.model.AppSettingsEntity
import com.example.data.model.ProfitCalculatorSummary
import com.example.data.model.PumpReportData
import com.example.data.model.ReportPeriod
import com.example.data.repository.FuelDeskRepository
import com.example.util.DateTimeUtils
import com.example.util.ProfitReportExporter
import com.example.util.ReportPdfGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

data class TrialExportBundle(
  val settings: AppSettingsEntity,
  val report: PumpReportData,
  val profitSummary: ProfitCalculatorSummary,
)

/**
 * Bridges trial export actions directly to the existing Excel & PDF exporters
 * without duplicating report calculations or modifying existing export code.
 */
internal object TrialDataExportHelper {
  suspend fun loadFullExportBundle(
    repository: FuelDeskRepository,
    activationTimestampMs: Long,
  ): TrialExportBundle {
    val settings = repository.settingsFlow.first()
    val sales = repository.salesFlow.first()
    val deliveries = repository.deliveriesFlow.first()
    val adjustments = repository.adjustmentsFlow.first()
    val expenses = repository.expensesFlow.first()
    val otherIncomes = repository.otherIncomesFlow.first()

    val candidateTimestamps = buildList {
      if (activationTimestampMs > 0L) add(activationTimestampMs)
      sales.forEach { add(it.timestampMillis) }
      deliveries.forEach { add(it.timestampMillis) }
      adjustments.forEach { add(it.timestampMillis) }
      expenses.forEach { add(it.dateMillis) }
      otherIncomes.forEach { add(it.dateMillis) }
    }

    val now = System.currentTimeMillis()
    val rawStart = candidateTimestamps.minOrNull() ?: now
    val rawEnd = maxOf(candidateTimestamps.maxOrNull() ?: now, now)
    val startMillis = DateTimeUtils.startOfDayMillis(rawStart)
    val endMillis = DateTimeUtils.endOfDayMillis(rawEnd)

    val report = repository.observeReport(ReportPeriod.CUSTOM, startMillis, endMillis).first()
    return TrialExportBundle(
      settings = settings,
      report = report,
      profitSummary = report.profitSummary,
    )
  }

  fun buildExcelFileName(bundle: TrialExportBundle): String {
    val startKey = DateTimeUtils.dateKey(bundle.report.startMillis)
    val endKey = DateTimeUtils.dateKey(bundle.report.endMillis)
    return "PetrolPump_Trial_Data_${startKey}_to_${endKey}.xlsx"
  }

  fun buildPdfFileName(bundle: TrialExportBundle): String {
    val startKey = DateTimeUtils.dateKey(bundle.report.startMillis)
    val endKey = DateTimeUtils.dateKey(bundle.report.endMillis)
    return "PetrolPump_Trial_Report_${startKey}_to_${endKey}.pdf"
  }

  suspend fun writeExcelToUri(
    context: Context,
    uri: Uri,
    bundle: TrialExportBundle,
  ) {
    withContext(Dispatchers.IO) {
      val out =
        context.contentResolver.openOutputStream(uri)
          ?: error("Could not open destination file")
      out.use { stream ->
        ProfitReportExporter.writeProfitExcel(
          summary = bundle.profitSummary,
          settings = bundle.settings,
          outputStream = stream,
        )
        stream.flush()
      }
    }
  }

  suspend fun writePdfToUri(
    context: Context,
    uri: Uri,
    bundle: TrialExportBundle,
  ) {
    withContext(Dispatchers.IO) {
      val out =
        context.contentResolver.openOutputStream(uri)
          ?: error("Could not open destination file")
      out.use { stream ->
        ReportPdfGenerator.writeReportPdf(
          report = bundle.report,
          settings = bundle.settings,
          outputStream = stream,
        )
        stream.flush()
      }
    }
  }
}

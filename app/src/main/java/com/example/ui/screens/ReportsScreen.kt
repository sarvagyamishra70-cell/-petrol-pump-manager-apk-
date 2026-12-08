package com.example.ui.screens

import android.content.ClipData
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.OilBarrel
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.data.model.AppSettingsEntity
import com.example.data.model.PumpReportData
import com.example.data.model.ReportPeriod
import com.example.ui.components.DatePickerModal
import com.example.ui.components.FuelComparisonChartCard
import com.example.ui.components.FuelDeskBackdrop
import com.example.ui.components.GradientActionButton
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.ModernCard
import com.example.ui.components.ModernHeroCard
import com.example.ui.components.ModernSectionHeader
import com.example.ui.components.ModernTopAppBar
import com.example.ui.components.PaymentMixCard
import com.example.ui.components.TankGaugeCard
import com.example.ui.components.modernFilterChipBorder
import com.example.ui.components.modernFilterChipColors
import com.example.ui.theme.DieselBlue
import com.example.ui.theme.FuelDeskTheme
import com.example.ui.theme.NumericFigureStyle
import com.example.ui.theme.PetrolOrange
import com.example.ui.viewmodel.ReportFilterState
import com.example.util.DateTimeUtils
import com.example.util.FormatUtils
import com.example.util.ReportExcelGenerator
import com.example.util.ReportPdfGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReportsScreen(
  reportFilter: ReportFilterState,
  reportData: PumpReportData?,
  settings: AppSettingsEntity,
  onSelectPeriod: (ReportPeriod) -> Unit,
  onSetDailyDate: (Long) -> Unit,
  onSetCustomRange: (Long, Long) -> Unit,
  onBuildCsv: (PumpReportData) -> String,
  onBuildShareText: (PumpReportData) -> String,
  onNotify: (String) -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val themeColors = FuelDeskTheme.colors
  val currency = settings.currencySymbol
  var showDailyDatePicker by remember { mutableStateOf(false) }
  var showRangePicker by remember { mutableStateOf(false) }
  var showPdfOptionsDialog by remember { mutableStateOf(false) }
  var showExcelOptionsDialog by remember { mutableStateOf(false) }
  var isExportingPdf by remember { mutableStateOf(false) }
  var isExportingExcel by remember { mutableStateOf(false) }
  var isExportingCsv by remember { mutableStateOf(false) }

  val csvLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
      val currentReport = reportData
      if (uri != null && currentReport != null) {
        isExportingCsv = true
        scope.launch {
          runCatching {
              withContext(Dispatchers.IO) {
                val csv = onBuildCsv(currentReport)
                val out =
                  context.contentResolver.openOutputStream(uri)
                    ?: error("Could not open destination file")
                out.use { stream ->
                  stream.write(csv.toByteArray(Charsets.UTF_8))
                  stream.flush()
                }
              }
            }
            .onSuccess { onNotify("CSV report exported successfully") }
            .onFailure { onNotify("Export failed: ${it.message ?: "Unknown error"}") }
          isExportingCsv = false
        }
      }
    }

  val pdfSaveLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
      val currentReport = reportData
      if (uri != null && currentReport != null) {
        isExportingPdf = true
        scope.launch {
          runCatching {
              withContext(Dispatchers.IO) {
                val out =
                  context.contentResolver.openOutputStream(uri)
                    ?: error("Could not open destination file")
                out.use { stream ->
                  ReportPdfGenerator.writeReportPdf(
                    report = currentReport,
                    settings = settings,
                    outputStream = stream,
                  )
                  stream.flush()
                }
              }
            }
            .onSuccess {
              showPdfOptionsDialog = false
              onNotify("PDF report saved successfully")
            }
            .onFailure { onNotify("PDF export failed: ${it.message ?: "Unknown error"}") }
          isExportingPdf = false
        }
      }
    }

  val excelSaveLauncher =
    rememberLauncherForActivityResult(
      ActivityResultContracts.CreateDocument(
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
      )
    ) { uri ->
      val currentReport = reportData
      if (uri != null && currentReport != null) {
        isExportingExcel = true
        scope.launch {
          runCatching {
              withContext(Dispatchers.IO) {
                val out =
                  context.contentResolver.openOutputStream(uri)
                    ?: error("Could not open destination file")
                out.use { stream ->
                  ReportExcelGenerator.writeReportExcel(
                    report = currentReport,
                    settings = settings,
                    outputStream = stream,
                  )
                  stream.flush()
                }
              }
            }
            .onSuccess {
              showExcelOptionsDialog = false
              onNotify("Excel (.xlsx) report saved successfully")
            }
            .onFailure { onNotify("Excel export failed: ${it.message ?: "Unknown error"}") }
          isExportingExcel = false
        }
      }
    }

  FuelDeskBackdrop(modifier = modifier) {
    Scaffold(
      containerColor = Color.Transparent,
      topBar = {
        ModernTopAppBar(
          title = "Reports & Exports",
          onNavigateBack = onNavigateBack,
          actions = {
            if (reportData != null) {
              IconButton(
                onClick = {
                  val text = onBuildShareText(reportData)
                  val intent =
                    Intent(Intent.ACTION_SEND).apply {
                      type = "text/plain"
                      putExtra(Intent.EXTRA_SUBJECT, "${settings.stationName} Report")
                      putExtra(Intent.EXTRA_TEXT, text)
                    }
                  runCatching {
                      context.startActivity(Intent.createChooser(intent, "Share Report"))
                    }
                    .onFailure { onNotify("No app available to share report") }
                }
              ) {
                Icon(Icons.Default.Share, contentDescription = "Share Report")
              }
            }
          },
        )
      },
    ) { innerPadding ->
      if (reportData == null) {
        Box(
          modifier = Modifier.fillMaxSize().padding(innerPadding),
          contentAlignment = Alignment.Center,
        ) {
          CircularProgressIndicator(color = themeColors.petrolAccent)
        }
        return@Scaffold
      }

      Box(
        modifier = Modifier.fillMaxSize().padding(innerPadding),
        contentAlignment = Alignment.TopCenter,
      ) {
        LazyColumn(
          modifier = Modifier.fillMaxSize().widthIn(max = 780.dp),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          // Period Selector
          item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              items(ReportPeriod.entries) { period ->
                val selected = reportFilter.period == period
                FilterChip(
                  selected = selected,
                  onClick = {
                    if (period == ReportPeriod.CUSTOM) {
                      showRangePicker = true
                    } else {
                      onSelectPeriod(period)
                    }
                  },
                  label = { Text(period.displayName) },
                  colors = modernFilterChipColors(),
                  border = modernFilterChipBorder(selected),
                  modifier = Modifier.testTag("report_period_${period.name.lowercase()}"),
                )
              }
            }
          }

          // Date Range Banner + Export Buttons
          item {
            ModernHeroCard {
              Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                FlowRow(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Column(
                    modifier = Modifier.align(Alignment.CenterVertically).padding(end = 10.dp)
                  ) {
                    Text(
                      text = "${reportData.period.displayName} Summary",
                      style = MaterialTheme.typography.labelMedium,
                      color = themeColors.heroTextSecondary,
                    )
                    Text(
                      text =
                        if (DateTimeUtils.dateKey(reportData.startMillis) ==
                          DateTimeUtils.dateKey(reportData.endMillis)
                        ) {
                          DateTimeUtils.formatDate(reportData.startMillis)
                        } else {
                          "${DateTimeUtils.formatDate(reportData.startMillis)} – ${DateTimeUtils.formatDate(reportData.endMillis)}"
                        },
                      style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                      color = themeColors.heroTextPrimary,
                    )
                  }
                  OutlinedButton(
                    onClick = {
                      if (reportFilter.period == ReportPeriod.DAILY) showDailyDatePicker = true
                      else showRangePicker = true
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, themeColors.heroPillBorder),
                    colors =
                      ButtonDefaults.outlinedButtonColors(
                        containerColor = themeColors.heroPillFill,
                        contentColor = themeColors.dieselAccent,
                      ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.align(Alignment.CenterVertically).heightIn(min = 44.dp),
                  ) {
                    Icon(
                      Icons.Default.DateRange,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Change", maxLines = 1, overflow = TextOverflow.Ellipsis)
                  }
                }

                FlowRow(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Column(modifier = Modifier.padding(end = 12.dp)) {
                    Text(
                      text = "Total Sales",
                      style = MaterialTheme.typography.labelSmall,
                      color = themeColors.heroTextSecondary,
                    )
                    Text(
                      text = FormatUtils.formatCurrency(reportData.totalSalesAmount, currency),
                      style =
                        MaterialTheme.typography.headlineMedium.merge(NumericFigureStyle).copy(
                          fontWeight = FontWeight.Bold
                        ),
                      color = themeColors.heroTextPrimary,
                    )
                  }
                  Column(horizontalAlignment = Alignment.End) {
                    Text(
                      text = "Total Fuel Sold",
                      style = MaterialTheme.typography.labelSmall,
                      color = themeColors.heroTextSecondary,
                    )
                    Text(
                      text = FormatUtils.formatLitres(reportData.totalLitresSold),
                      style =
                        MaterialTheme.typography.titleLarge.merge(NumericFigureStyle).copy(
                          fontWeight = FontWeight.Bold
                        ),
                      color = themeColors.heroTextPrimary,
                    )
                  }
                }

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                  val stackExportButtons = maxWidth < 360.dp
                  val exportPdfButton: @Composable (Modifier) -> Unit = { btnModifier ->
                    GradientActionButton(
                      text = "Export PDF Report",
                      icon = Icons.Default.PictureAsPdf,
                      gradientColors = listOf(themeColors.petrolCtaStart, themeColors.petrolCtaEnd),
                      onClick = { showPdfOptionsDialog = true },
                      showTrailingChevron = false,
                      enabled = !isExportingPdf,
                      modifier = btnModifier.testTag("export_pdf_button"),
                    )
                  }
                  val exportExcelButton: @Composable (Modifier) -> Unit = { btnModifier ->
                    GradientActionButton(
                      text = "Export Excel (.xlsx)",
                      icon = Icons.Default.TableView,
                      gradientColors = listOf(themeColors.dieselCtaStart, themeColors.dieselCtaEnd),
                      borderColor = themeColors.heroBorder.copy(alpha = 0.7f),
                      onClick = { showExcelOptionsDialog = true },
                      showTrailingChevron = false,
                      enabled = !isExportingExcel,
                      modifier = btnModifier.testTag("export_excel_button"),
                    )
                  }
                  val exportCsvButton: @Composable (Modifier) -> Unit = { btnModifier ->
                    OutlinedButton(
                      onClick = {
                        val fileName =
                          "FuelDesk_${reportData.period.name.lowercase()}_${DateTimeUtils.dateKey(reportData.startMillis)}.csv"
                        csvLauncher.launch(fileName)
                      },
                      enabled = !isExportingCsv,
                      shape = RoundedCornerShape(14.dp),
                      border = BorderStroke(1.dp, themeColors.heroPillBorder),
                      colors =
                        ButtonDefaults.outlinedButtonColors(
                          containerColor = themeColors.heroPillFill,
                          contentColor = themeColors.heroTextPrimary,
                        ),
                      modifier = btnModifier.heightIn(min = 48.dp).testTag("export_csv_button"),
                    ) {
                      Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                      Spacer(modifier = Modifier.width(8.dp))
                      Text("Export CSV Report", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                  }

                  Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    if (stackExportButtons) {
                      exportPdfButton(Modifier.fillMaxWidth())
                      exportExcelButton(Modifier.fillMaxWidth())
                    } else {
                      Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                      ) {
                        exportPdfButton(Modifier.weight(1f))
                        exportExcelButton(Modifier.weight(1f))
                      }
                    }
                    exportCsvButton(Modifier.fillMaxWidth())
                  }
                }
              }
            }
          }

          // Petrol vs Diesel Sales
          item {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
              if (maxWidth < 300.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                  KpiMetricCard(
                    title = "Petrol Sales Report",
                    value = FormatUtils.formatCurrency(reportData.petrolSalesAmount, currency),
                    subtitle = FormatUtils.formatLitres(reportData.petrolLitresSold),
                    icon = Icons.Default.LocalGasStation,
                    accentColor = PetrolOrange,
                    modifier = Modifier.fillMaxWidth(),
                  )
                  KpiMetricCard(
                    title = "Diesel Sales Report",
                    value = FormatUtils.formatCurrency(reportData.dieselSalesAmount, currency),
                    subtitle = FormatUtils.formatLitres(reportData.dieselLitresSold),
                    icon = Icons.Default.LocalGasStation,
                    accentColor = DieselBlue,
                    modifier = Modifier.fillMaxWidth(),
                  )
                }
              } else {
                Row(
                  modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  KpiMetricCard(
                    title = "Petrol Sales Report",
                    value = FormatUtils.formatCurrency(reportData.petrolSalesAmount, currency),
                    subtitle = FormatUtils.formatLitres(reportData.petrolLitresSold),
                    icon = Icons.Default.LocalGasStation,
                    accentColor = PetrolOrange,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                  )
                  KpiMetricCard(
                    title = "Diesel Sales Report",
                    value = FormatUtils.formatCurrency(reportData.dieselSalesAmount, currency),
                    subtitle = FormatUtils.formatLitres(reportData.dieselLitresSold),
                    icon = Icons.Default.LocalGasStation,
                    accentColor = DieselBlue,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                  )
                }
              }
            }
          }

          item {
            FuelComparisonChartCard(
              petrolAmount = reportData.petrolSalesAmount,
              dieselAmount = reportData.dieselSalesAmount,
              expensesAmount = reportData.totalExpensesAmount,
              currencySymbol = currency,
            )
          }

          // Payment Method Summary
          item {
            PaymentMixCard(
              paymentSummary = reportData.paymentSummary,
              currencySymbol = currency,
              title = "Payment Method Summary",
            )
          }

          // Expenses Report
          item {
            ModernCard(cornerRadius = 20.dp) {
              Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text = "Expenses Report",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                  )
                  Text(
                    text = FormatUtils.formatCurrency(reportData.totalExpensesAmount, currency),
                    style =
                      MaterialTheme.typography.titleMedium.merge(NumericFigureStyle).copy(
                        fontWeight = FontWeight.Bold
                      ),
                    color = themeColors.errorAccent,
                  )
                }
                if (reportData.expensesByCategory.isEmpty()) {
                  Text(
                    text = "No expenses in selected period.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                } else {
                  HorizontalDivider(color = themeColors.divider)
                  reportData.expensesByCategory.forEach { cat ->
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                      Text(
                        text = "${cat.category} (${cat.count})",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                      )
                      Text(
                        text = FormatUtils.formatCurrency(cat.amount, currency),
                        style = MaterialTheme.typography.bodyMedium.merge(NumericFigureStyle),
                        color = MaterialTheme.colorScheme.onSurface,
                      )
                    }
                  }
                }
              }
            }
          }

          // Fuel Delivery History Summary
          item {
            ModernCard(cornerRadius = 20.dp) {
              Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text = "Fuel Delivery History",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                  )
                  Text(
                    text = FormatUtils.formatLitres(reportData.totalDeliveriesLitres),
                    style =
                      MaterialTheme.typography.titleSmall.merge(NumericFigureStyle).copy(
                        fontWeight = FontWeight.Bold
                      ),
                    color = themeColors.dieselAccent,
                  )
                }
                Text(
                  text =
                    "Total purchase: ${FormatUtils.formatCurrency(reportData.totalDeliveriesPurchaseAmount, currency)} (${reportData.deliveries.size} deliveries)",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (reportData.deliveries.isNotEmpty()) {
                  HorizontalDivider(color = themeColors.divider)
                  reportData.deliveries.take(10).forEach { del ->
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                      Text(
                        text =
                          "${del.fuelType.displayName} • ${DateTimeUtils.formatShortDate(del.timestampMillis)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                      )
                      Text(
                        text =
                          "+${FormatUtils.formatLitres(del.litresReceived)} (${FormatUtils.formatCurrency(del.purchaseAmount, currency)})",
                        style = MaterialTheme.typography.bodySmall.merge(NumericFigureStyle),
                        color = MaterialTheme.colorScheme.onSurface,
                      )
                    }
                  }
                }
              }
            }
          }

          // Period Fuel Stock Summary (Opening, Received, Sold, Closing)
          item {
            val stockSummary = reportData.fuelStockSummary
            val pStock = stockSummary.petrol
            val dStock = stockSummary.diesel
            val hasAdjustments =
              kotlin.math.abs(pStock.adjustmentsLitres) > 0.001 ||
                kotlin.math.abs(dStock.adjustmentsLitres) > 0.001
            ModernCard(
              modifier = Modifier.fillMaxWidth().testTag("report_fuel_stock_summary_card"),
              cornerRadius = 20.dp,
            ) {
              Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Text(
                  text = "Fuel Stock Summary",
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Text(
                    text = "Stock Details",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1.25f),
                  )
                  Text(
                    text = "Petrol (L)",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = PetrolOrange,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f),
                  )
                  Text(
                    text = "Diesel (L)",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = DieselBlue,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f),
                  )
                }
                HorizontalDivider(color = themeColors.divider)
                FuelStockSummaryRow(
                  label = "Opening Stock",
                  petrolValue = FormatUtils.formatLitres(pStock.openingStockLitres),
                  dieselValue = FormatUtils.formatLitres(dStock.openingStockLitres),
                )
                FuelStockSummaryRow(
                  label = "Total Received",
                  petrolValue = FormatUtils.formatLitres(pStock.totalReceivedLitres),
                  dieselValue = FormatUtils.formatLitres(dStock.totalReceivedLitres),
                )
                FuelStockSummaryRow(
                  label = "Total Sold",
                  petrolValue = FormatUtils.formatLitres(pStock.totalSoldLitres),
                  dieselValue = FormatUtils.formatLitres(dStock.totalSoldLitres),
                )
                if (hasAdjustments) {
                  FuelStockSummaryRow(
                    label = "Dip Adjustments",
                    petrolValue =
                      (if (pStock.adjustmentsLitres >= 0.0) "+" else "") +
                        FormatUtils.formatLitres(pStock.adjustmentsLitres),
                    dieselValue =
                      (if (dStock.adjustmentsLitres >= 0.0) "+" else "") +
                        FormatUtils.formatLitres(dStock.adjustmentsLitres),
                  )
                }
                HorizontalDivider(color = themeColors.divider)
                FuelStockSummaryRow(
                  label = "Closing Stock",
                  petrolValue = FormatUtils.formatLitres(pStock.closingStockLitres),
                  dieselValue = FormatUtils.formatLitres(dStock.closingStockLitres),
                  bold = true,
                )
                Text(
                  text = "Closing Stock = Opening Stock + Total Received − Total Sold",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }

          // Remaining Stock Summary
          item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
              ModernSectionHeader(
                title = "Remaining Stock Summary",
                icon = Icons.Default.OilBarrel,
                iconTint = themeColors.dieselAccent,
              )
              TankGaugeCard(tank = reportData.petrolTank)
              TankGaugeCard(tank = reportData.dieselTank)
            }
          }

          item { Spacer(modifier = Modifier.height(16.dp)) }
        }
      }
    }
  }

  if (showDailyDatePicker) {
    DatePickerModal(
      initialDateMillis = reportFilter.startMillis,
      onDateSelected = onSetDailyDate,
      onDismiss = { showDailyDatePicker = false },
    )
  }

  if (showPdfOptionsDialog && reportData != null) {
    val activeReport = reportData
    AlertDialog(
      onDismissRequest = { if (!isExportingPdf) showPdfOptionsDialog = false },
      containerColor = themeColors.cardContainer,
      titleContentColor = MaterialTheme.colorScheme.onSurface,
      textContentColor = MaterialTheme.colorScheme.onSurface,
      title = {
        Text(
          text = "Export PDF Report",
          style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        )
      },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(
            text =
              "${settings.stationName.ifBlank { "My Petrol Pump" }} • ${activeReport.period.displayName} Report",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (isExportingPdf) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.5.dp,
                color = themeColors.petrolAccent,
              )
              Text("Preparing PDF report...", style = MaterialTheme.typography.bodyMedium)
            }
          } else {
            GradientActionButton(
              text = "Save PDF to Device",
              icon = Icons.Default.Download,
              gradientColors = listOf(themeColors.petrolCtaStart, themeColors.petrolCtaEnd),
              onClick = {
                pdfSaveLauncher.launch(ReportPdfGenerator.buildPdfFileName(activeReport))
              },
              showTrailingChevron = false,
              modifier = Modifier.fillMaxWidth().testTag("save_pdf_button"),
            )
            OutlinedButton(
              onClick = {
                isExportingPdf = true
                scope.launch {
                  val result =
                    runCatching {
                      withContext(Dispatchers.IO) {
                        val file =
                          ReportPdfGenerator.createShareablePdfFile(
                            context = context,
                            report = activeReport,
                            settings = settings,
                          )
                        FileProvider.getUriForFile(
                          context,
                          "${context.packageName}.fileprovider",
                          file,
                        )
                      }
                    }
                  isExportingPdf = false
                  result
                    .onSuccess { pdfUri ->
                      showPdfOptionsDialog = false
                      val shareIntent =
                        Intent(Intent.ACTION_SEND).apply {
                          type = "application/pdf"
                          putExtra(Intent.EXTRA_STREAM, pdfUri)
                          putExtra(
                            Intent.EXTRA_SUBJECT,
                            "${settings.stationName} - ${activeReport.period.displayName} Report",
                          )
                          clipData = ClipData.newRawUri("FuelDesk PDF Report", pdfUri)
                          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                      runCatching {
                          context.startActivity(Intent.createChooser(shareIntent, "Share PDF Report"))
                        }
                        .onFailure { onNotify("No app available to share PDF") }
                    }
                    .onFailure {
                      onNotify("PDF share failed: ${it.message ?: "Unknown error"}")
                    }
                }
              },
              shape = RoundedCornerShape(14.dp),
              border = BorderStroke(1.dp, themeColors.cardBorder),
              colors =
                ButtonDefaults.outlinedButtonColors(
                  containerColor = themeColors.pillFill,
                  contentColor = themeColors.dieselAccent,
                ),
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("share_pdf_button"),
            ) {
              Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("Share PDF", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
        }
      },
      confirmButton = {},
      dismissButton = {
        TextButton(
          onClick = { if (!isExportingPdf) showPdfOptionsDialog = false },
          enabled = !isExportingPdf,
        ) {
          Text("Cancel")
        }
      },
    )
  }

  if (showExcelOptionsDialog && reportData != null) {
    val activeReport = reportData
    AlertDialog(
      onDismissRequest = { if (!isExportingExcel) showExcelOptionsDialog = false },
      containerColor = themeColors.cardContainer,
      titleContentColor = MaterialTheme.colorScheme.onSurface,
      textContentColor = MaterialTheme.colorScheme.onSurface,
      title = {
        Text(
          text = "Export Excel (.xlsx)",
          style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        )
      },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(
            text =
              "${settings.stationName.ifBlank { "My Petrol Pump" }} • ${activeReport.period.displayName} Spreadsheet",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (isExportingExcel) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.5.dp,
                color = themeColors.dieselAccent,
              )
              Text("Preparing Excel workbook...", style = MaterialTheme.typography.bodyMedium)
            }
          } else {
            GradientActionButton(
              text = "Save Excel to Device",
              icon = Icons.Default.Download,
              gradientColors = listOf(themeColors.dieselCtaStart, themeColors.dieselCtaEnd),
              onClick = {
                excelSaveLauncher.launch(ReportExcelGenerator.buildExcelFileName(activeReport))
              },
              showTrailingChevron = false,
              modifier = Modifier.fillMaxWidth().testTag("save_excel_button"),
            )
            OutlinedButton(
              onClick = {
                isExportingExcel = true
                scope.launch {
                  val result =
                    runCatching {
                      withContext(Dispatchers.IO) {
                        val file =
                          ReportExcelGenerator.createShareableExcelFile(
                            context = context,
                            report = activeReport,
                            settings = settings,
                          )
                        FileProvider.getUriForFile(
                          context,
                          "${context.packageName}.fileprovider",
                          file,
                        )
                      }
                    }
                  isExportingExcel = false
                  result
                    .onSuccess { xlsxUri ->
                      showExcelOptionsDialog = false
                      val shareIntent =
                        Intent(Intent.ACTION_SEND).apply {
                          type =
                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                          putExtra(Intent.EXTRA_STREAM, xlsxUri)
                          putExtra(
                            Intent.EXTRA_SUBJECT,
                            "${settings.stationName} - ${activeReport.period.displayName} Report (.xlsx)",
                          )
                          clipData = ClipData.newRawUri("FuelDesk Excel Report", xlsxUri)
                          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                      runCatching {
                          context.startActivity(
                            Intent.createChooser(shareIntent, "Share Excel Report")
                          )
                        }
                        .onFailure { onNotify("No app available to share Excel file") }
                    }
                    .onFailure {
                      onNotify("Excel share failed: ${it.message ?: "Unknown error"}")
                    }
                }
              },
              shape = RoundedCornerShape(14.dp),
              border = BorderStroke(1.dp, themeColors.cardBorder),
              colors =
                ButtonDefaults.outlinedButtonColors(
                  containerColor = themeColors.pillFill,
                  contentColor = themeColors.dieselAccent,
                ),
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("share_excel_button"),
            ) {
              Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("Share Excel (.xlsx)", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
        }
      },
      confirmButton = {},
      dismissButton = {
        TextButton(
          onClick = { if (!isExportingExcel) showExcelOptionsDialog = false },
          enabled = !isExportingExcel,
        ) {
          Text("Cancel")
        }
      },
    )
  }

  if (showRangePicker) {
    val rangeState =
      rememberDateRangePickerState(
        initialSelectedStartDateMillis =
          DateTimeUtils.localMillisToUtcPickerMillis(reportFilter.startMillis),
        initialSelectedEndDateMillis =
          DateTimeUtils.localMillisToUtcPickerMillis(reportFilter.endMillis),
      )
    DatePickerDialog(
      onDismissRequest = { showRangePicker = false },
      confirmButton = {
        TextButton(
          onClick = {
            val s = rangeState.selectedStartDateMillis
            val e = rangeState.selectedEndDateMillis ?: s
            if (s != null && e != null) {
              onSetCustomRange(
                DateTimeUtils.utcPickerMillisToLocalDayMillis(s),
                DateTimeUtils.utcPickerMillisToLocalDayMillis(e),
              )
            }
            showRangePicker = false
          }
        ) {
          Text("Apply")
        }
      },
      dismissButton = { TextButton(onClick = { showRangePicker = false }) { Text("Cancel") } },
    ) {
      DateRangePicker(
        state = rangeState,
        modifier = Modifier.weight(1f, fill = false).heightIn(max = 460.dp),
      )
    }
  }
}

@Composable
private fun FuelStockSummaryRow(
  label: String,
  petrolValue: String,
  dieselValue: String,
  bold: Boolean = false,
) {
  val textStyle =
    if (bold) {
      MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
    } else {
      MaterialTheme.typography.bodyMedium
    }
  val figureStyle = textStyle.merge(NumericFigureStyle)
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = textStyle,
      color = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.weight(1.25f),
    )
    Text(
      text = petrolValue,
      style = figureStyle,
      color = MaterialTheme.colorScheme.onSurface,
      textAlign = TextAlign.End,
      modifier = Modifier.weight(1f),
    )
    Text(
      text = dieselValue,
      style = figureStyle,
      color = MaterialTheme.colorScheme.onSurface,
      textAlign = TextAlign.End,
      modifier = Modifier.weight(1f),
    )
  }
}


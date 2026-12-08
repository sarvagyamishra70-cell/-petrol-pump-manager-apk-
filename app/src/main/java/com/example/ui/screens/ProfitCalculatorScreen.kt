package com.example.ui.screens

import android.content.ClipData
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.data.model.AppSettingsEntity
import com.example.data.model.DailyProfitRow
import com.example.data.model.FuelMarginEntity
import com.example.data.model.OtherIncomeEntity
import com.example.data.model.ProfitCalculatorSummary
import com.example.data.model.ProfitPeriodFilter
import com.example.ui.components.AddEditMarginSheet
import com.example.ui.components.AddEditOtherIncomeSheet
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.FuelDeskBackdrop
import com.example.ui.components.GradientActionButton
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.ModernCard
import com.example.ui.components.ModernHeroCard
import com.example.ui.components.ModernTopAppBar
import com.example.ui.components.modernFilterChipBorder
import com.example.ui.components.modernFilterChipColors
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.DieselBlue
import com.example.ui.theme.DieselBlueLight
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.FuelDeskTheme
import com.example.ui.theme.NumericFigureStyle
import com.example.ui.theme.PetrolOrange
import com.example.ui.theme.PetrolOrangeDeep
import com.example.ui.viewmodel.ProfitFilterState
import com.example.util.DateTimeUtils
import com.example.util.FormatUtils
import com.example.util.ProfitReportExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class ProfitExportFormat {
  EXCEL,
  PDF,
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProfitCalculatorScreen(
  profitFilter: ProfitFilterState,
  profitSummary: ProfitCalculatorSummary?,
  settings: AppSettingsEntity,
  onSelectFilter: (ProfitPeriodFilter) -> Unit,
  onSetCustomRange: (Long, Long) -> Unit,
  onSaveMarginConfig: (Long, Double, Double, String) -> Unit,
  onDeleteMarginConfig: (FuelMarginEntity) -> Unit,
  onSaveOtherIncome: (Long?, String, Double, Long, String) -> Unit,
  onDeleteOtherIncome: (OtherIncomeEntity) -> Unit,
  onNotify: (String) -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val themeColors = FuelDeskTheme.colors
  val currency = settings.currencySymbol

  var showRangePicker by remember { mutableStateOf(false) }
  var showMarginSheet by remember { mutableStateOf(false) }
  var editingMarginConfig by remember { mutableStateOf<FuelMarginEntity?>(null) }
  var marginToDelete by remember { mutableStateOf<FuelMarginEntity?>(null) }

  var showOtherIncomeSheet by remember { mutableStateOf(false) }
  var editingOtherIncome by remember { mutableStateOf<OtherIncomeEntity?>(null) }
  var otherIncomeToDelete by remember { mutableStateOf<OtherIncomeEntity?>(null) }

  var pendingExportFormat by remember { mutableStateOf<ProfitExportFormat?>(null) }
  var isExporting by remember { mutableStateOf(false) }

  val excelSaveLauncher =
    rememberLauncherForActivityResult(
      ActivityResultContracts.CreateDocument(
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
      )
    ) { uri ->
      val currentSummary = profitSummary
      if (uri != null && currentSummary != null) {
        isExporting = true
        scope.launch {
          runCatching {
              withContext(Dispatchers.IO) {
                val out =
                  context.contentResolver.openOutputStream(uri)
                    ?: error("Could not open destination file")
                out.use { stream ->
                  ProfitReportExporter.writeProfitExcel(currentSummary, settings, stream)
                  stream.flush()
                }
              }
            }
            .onSuccess {
              pendingExportFormat = null
              onNotify("Excel profit report (.xlsx) saved successfully")
            }
            .onFailure { onNotify("Excel export failed: ${it.message ?: "Unknown error"}") }
          isExporting = false
        }
      }
    }

  val pdfSaveLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
      val currentSummary = profitSummary
      if (uri != null && currentSummary != null) {
        isExporting = true
        scope.launch {
          runCatching {
              withContext(Dispatchers.IO) {
                val out =
                  context.contentResolver.openOutputStream(uri)
                    ?: error("Could not open destination file")
                out.use { stream ->
                  ProfitReportExporter.writeProfitPdf(currentSummary, settings, stream)
                  stream.flush()
                }
              }
            }
            .onSuccess {
              pendingExportFormat = null
              onNotify("PDF profit report saved successfully")
            }
            .onFailure { onNotify("PDF export failed: ${it.message ?: "Unknown error"}") }
          isExporting = false
        }
      }
    }

  FuelDeskBackdrop(modifier = modifier) {
    Scaffold(
      containerColor = Color.Transparent,
      topBar = {
        ModernTopAppBar(
          title = "Profit Calculator",
          onNavigateBack = onNavigateBack,
          actions = {
            TextButton(
              onClick = {
                editingMarginConfig = null
                showMarginSheet = true
              },
              modifier = Modifier.testTag("topbar_margins_button"),
            ) {
              Icon(
                Icons.Default.Tune,
                contentDescription = null,
                tint = themeColors.dieselAccent,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text("Margins", maxLines = 1, color = themeColors.dieselAccent)
            }
          },
        )
      },
    ) { innerPadding ->
      if (profitSummary == null) {
        Box(
          modifier = Modifier.fillMaxSize().padding(innerPadding),
          contentAlignment = Alignment.Center,
        ) {
          CircularProgressIndicator(color = themeColors.petrolAccent)
        }
        return@Scaffold
      }

      val summary = profitSummary

      Box(
        modifier = Modifier.fillMaxSize().padding(innerPadding),
        contentAlignment = Alignment.TopCenter,
      ) {
        LazyColumn(
          modifier = Modifier.fillMaxSize().widthIn(max = 780.dp),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          // Period Filter Chips
          item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              items(ProfitPeriodFilter.entries) { filter ->
                val selected = profitFilter.filter == filter
                FilterChip(
                  selected = selected,
                  onClick = {
                    if (filter == ProfitPeriodFilter.CUSTOM) {
                      showRangePicker = true
                    } else {
                      onSelectFilter(filter)
                    }
                  },
                  label = { Text(filter.displayName) },
                  colors = modernFilterChipColors(),
                  border = modernFilterChipBorder(selected),
                  modifier = Modifier.testTag("profit_filter_${filter.name.lowercase()}"),
                )
              }
            }
          }

          // Estimated Earnings Disclaimer Pill
          item {
            ModernCard(
              cornerRadius = 16.dp,
              containerColor = themeColors.petrolSoft,
              borderColor = themeColors.petrolAccent.copy(alpha = 0.35f),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  imageVector = Icons.Default.Info,
                  contentDescription = "Estimated calculation notice",
                  tint = themeColors.petrolAccent,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text =
                    "Estimated earnings based on your configured dealer margins per litre, recorded fuel sales, other income, and pump expenses.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
            }
          }

          // Prompt banner when no margins have been configured yet
          if (!summary.hasAnyConfiguredMargin) {
            item {
              ModernCard(
                cornerRadius = 18.dp,
                containerColor = themeColors.dieselSoft,
                borderColor = themeColors.dieselAccent.copy(alpha = 0.45f),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(14.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                      text = "Configure Dealer Margins",
                      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                      color = themeColors.dieselAccent,
                    )
                    Text(
                      text =
                        "Enter your Petrol and Diesel margin per litre (₹) to calculate estimated fuel earnings.",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Button(
                    onClick = {
                      editingMarginConfig = null
                      showMarginSheet = true
                    },
                    colors =
                      ButtonDefaults.buttonColors(
                        containerColor = PetrolOrangeDeep,
                        contentColor = Color.White,
                      ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.heightIn(min = 44.dp).testTag("prompt_set_margins_button"),
                  ) {
                    Text("Set Margins", maxLines = 1)
                  }
                }
              }
            }
          }

          // Profit Dashboard Hero Card
          item {
            ProfitHeroCard(
              summary = summary,
              currency = currency,
              onChangeCustomRange = { showRangePicker = true },
              onAddOtherIncome = {
                editingOtherIncome = null
                showOtherIncomeSheet = true
              },
            )
          }

          // Petrol & Diesel Earnings Breakdown Cards (with Litres sold & Margin rate)
          item {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
              val petrolSubtitle =
                "${FormatUtils.formatLitres(summary.petrolLitresSold)} • Margin ${FormatUtils.formatMarginRate(summary.petrolEffectiveAverageMargin)}"
              val dieselSubtitle =
                "${FormatUtils.formatLitres(summary.dieselLitresSold)} • Margin ${FormatUtils.formatMarginRate(summary.dieselEffectiveAverageMargin)}"

              if (maxWidth < 310.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                  KpiMetricCard(
                    title = "Petrol Earnings",
                    value = FormatUtils.formatCurrency(summary.petrolEarnings, currency),
                    subtitle = petrolSubtitle,
                    icon = Icons.Default.LocalGasStation,
                    accentColor = PetrolOrange,
                    modifier = Modifier.fillMaxWidth(),
                  )
                  KpiMetricCard(
                    title = "Diesel Earnings",
                    value = FormatUtils.formatCurrency(summary.dieselEarnings, currency),
                    subtitle = dieselSubtitle,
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
                    title = "Petrol Earnings",
                    value = FormatUtils.formatCurrency(summary.petrolEarnings, currency),
                    subtitle = petrolSubtitle,
                    icon = Icons.Default.LocalGasStation,
                    accentColor = PetrolOrange,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                  )
                  KpiMetricCard(
                    title = "Diesel Earnings",
                    value = FormatUtils.formatCurrency(summary.dieselEarnings, currency),
                    subtitle = dieselSubtitle,
                    icon = Icons.Default.LocalGasStation,
                    accentColor = DieselBlue,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                  )
                }
              }
            }
          }

          // Earnings vs Expenses Comparison Chart
          item {
            ProfitComparisonChartCard(summary = summary, currencySymbol = currency)
          }

          // Margin Settings Card + Historical Schedule
          item {
            MarginSettingsCard(
              summary = summary,
              onOpenNewMargin = {
                editingMarginConfig = null
                showMarginSheet = true
              },
              onEditMargin = { config ->
                editingMarginConfig = config
                showMarginSheet = true
              },
              onDeleteMargin = { config -> marginToDelete = config },
            )
          }

          // Optional Other Income Section
          item {
            OtherIncomeSectionCard(
              summary = summary,
              currency = currency,
              onAddOtherIncome = {
                editingOtherIncome = null
                showOtherIncomeSheet = true
              },
              onEditOtherIncome = { entry ->
                editingOtherIncome = entry
                showOtherIncomeSheet = true
              },
              onDeleteOtherIncome = { entry -> otherIncomeToDelete = entry },
            )
          }

          // Detailed Profit Report & Export Card (Excel .xlsx & PDF .pdf)
          item {
            ProfitReportExportHeaderCard(
              summary = summary,
              isExporting = isExporting,
              onExportExcel = { pendingExportFormat = ProfitExportFormat.EXCEL },
              onExportPdf = { pendingExportFormat = ProfitExportFormat.PDF },
            )
          }

          if (summary.dailyRows.isEmpty()) {
            item {
              ModernCard(cornerRadius = 18.dp) {
                Text(
                  text =
                    "No sales, expenses, or other income recorded for ${summary.filter.displayName.lowercase()}.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.padding(18.dp),
                )
              }
            }
          } else {
            items(summary.dailyRows, key = { it.dateKey }) { row ->
              DailyProfitBreakdownCard(row = row, currency = currency)
            }
          }

          item { Spacer(modifier = Modifier.height(16.dp)) }
        }
      }
    }
  }

  if (showRangePicker) {
    val rangeState =
      rememberDateRangePickerState(
        initialSelectedStartDateMillis =
          DateTimeUtils.localMillisToUtcPickerMillis(profitFilter.startMillis),
        initialSelectedEndDateMillis =
          DateTimeUtils.localMillisToUtcPickerMillis(profitFilter.endMillis),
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

  if (showMarginSheet && profitSummary != null) {
    AddEditMarginSheet(
      existingConfig = editingMarginConfig,
      initialPetrolMargin = profitSummary.activePetrolMarginPerLitre,
      initialDieselMargin = profitSummary.activeDieselMarginPerLitre,
      hasAnyConfiguredMargin = profitSummary.hasAnyConfiguredMargin,
      onSave = onSaveMarginConfig,
      onDismiss = {
        showMarginSheet = false
        editingMarginConfig = null
      },
    )
  }

  if (marginToDelete != null) {
    val target = marginToDelete!!
    ConfirmDeleteDialog(
      title = "Remove Margin Entry",
      message =
        "Delete the dealer margin effective ${DateTimeUtils.formatDate(target.effectiveFromMillis)}? Dates covered by it will fall back to earlier margin entries.",
      onConfirm = {
        onDeleteMarginConfig(target)
        marginToDelete = null
      },
      onDismiss = { marginToDelete = null },
    )
  }

  if (showOtherIncomeSheet) {
    AddEditOtherIncomeSheet(
      existingIncome = editingOtherIncome,
      onSave = { source, amount, dateMillis, note ->
        onSaveOtherIncome(editingOtherIncome?.id, source, amount, dateMillis, note)
      },
      onDismiss = {
        showOtherIncomeSheet = false
        editingOtherIncome = null
      },
    )
  }

  if (otherIncomeToDelete != null) {
    val target = otherIncomeToDelete!!
    ConfirmDeleteDialog(
      title = "Delete Other Income",
      message = "Remove '${target.source}' (${FormatUtils.formatCurrency(target.amount)})?",
      onConfirm = {
        onDeleteOtherIncome(target)
        otherIncomeToDelete = null
      },
      onDismiss = { otherIncomeToDelete = null },
    )
  }

  if (pendingExportFormat != null && profitSummary != null) {
    val format = pendingExportFormat!!
    val currentSummary = profitSummary
    val isExcel = format == ProfitExportFormat.EXCEL
    val titleText = if (isExcel) "Export Excel (.xlsx) Report" else "Export PDF Profit Report"
    val mimeType =
      if (isExcel) "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
      else "application/pdf"

    AlertDialog(
      onDismissRequest = { if (!isExporting) pendingExportFormat = null },
      containerColor = themeColors.cardContainer,
      titleContentColor = MaterialTheme.colorScheme.onSurface,
      textContentColor = MaterialTheme.colorScheme.onSurface,
      title = {
        Text(
          text = titleText,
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
              "${settings.stationName.ifBlank { "My Petrol Pump" }} • ${currentSummary.filter.displayName} Estimated Profit Report",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (isExporting) {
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
              Text(
                text = if (isExcel) "Generating Excel workbook..." else "Generating PDF report...",
                style = MaterialTheme.typography.bodyMedium,
              )
            }
          } else {
            GradientActionButton(
              text = if (isExcel) "Save .xlsx to Device" else "Save .pdf to Device",
              icon = Icons.Default.Download,
              gradientColors =
                if (isExcel) listOf(themeColors.dieselCtaStart, themeColors.dieselCtaEnd)
                else listOf(themeColors.petrolCtaStart, themeColors.petrolCtaEnd),
              onClick = {
                if (isExcel) {
                  excelSaveLauncher.launch(ProfitReportExporter.buildExcelFileName(currentSummary))
                } else {
                  pdfSaveLauncher.launch(ProfitReportExporter.buildPdfFileName(currentSummary))
                }
              },
              showTrailingChevron = false,
              modifier = Modifier.fillMaxWidth().testTag("profit_save_export_button"),
            )

            OutlinedButton(
              onClick = {
                isExporting = true
                scope.launch {
                  val result =
                    runCatching {
                      withContext(Dispatchers.IO) {
                        val file =
                          if (isExcel) {
                            ProfitReportExporter.createShareableExcelFile(
                              context = context,
                              summary = currentSummary,
                              settings = settings,
                            )
                          } else {
                            ProfitReportExporter.createShareablePdfFile(
                              context = context,
                              summary = currentSummary,
                              settings = settings,
                            )
                          }
                        FileProvider.getUriForFile(
                          context,
                          "${context.packageName}.fileprovider",
                          file,
                        )
                      }
                    }
                  isExporting = false
                  result
                    .onSuccess { uri ->
                      pendingExportFormat = null
                      val shareIntent =
                        Intent(Intent.ACTION_SEND).apply {
                          type = mimeType
                          putExtra(Intent.EXTRA_STREAM, uri)
                          putExtra(
                            Intent.EXTRA_SUBJECT,
                            "${settings.stationName} - ${currentSummary.filter.displayName} Profit Report",
                          )
                          clipData = ClipData.newRawUri("FuelDesk Profit Report", uri)
                          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                      runCatching {
                          context.startActivity(
                            Intent.createChooser(
                              shareIntent,
                              if (isExcel) "Share Excel Report" else "Share PDF Report",
                            )
                          )
                        }
                        .onFailure { onNotify("No app available to share this file") }
                    }
                    .onFailure { onNotify("Share failed: ${it.message ?: "Unknown error"}") }
                }
              },
              shape = RoundedCornerShape(14.dp),
              border = BorderStroke(1.dp, themeColors.cardBorder),
              colors =
                ButtonDefaults.outlinedButtonColors(
                  containerColor = themeColors.pillFill,
                  contentColor = themeColors.dieselAccent,
                ),
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("profit_share_export_button"),
            ) {
              Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = if (isExcel) "Share .xlsx" else "Share .pdf",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      },
      confirmButton = {},
      dismissButton = {
        TextButton(
          onClick = { if (!isExporting) pendingExportFormat = null },
          enabled = !isExporting,
        ) {
          Text("Cancel")
        }
      },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfitHeroCard(
  summary: ProfitCalculatorSummary,
  currency: String,
  onChangeCustomRange: () -> Unit,
  onAddOtherIncome: () -> Unit,
) {
  val themeColors = FuelDeskTheme.colors
  val dateText =
    if (DateTimeUtils.dateKey(summary.startMillis) == DateTimeUtils.dateKey(summary.endMillis)) {
      DateTimeUtils.formatDate(summary.startMillis)
    } else {
      "${DateTimeUtils.formatDate(summary.startMillis)} – ${DateTimeUtils.formatDate(summary.endMillis)}"
    }

  ModernHeroCard {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Column(modifier = Modifier.padding(end = 8.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.TrendingUp,
              contentDescription = null,
              tint = themeColors.petrolAccent,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = "${summary.filter.displayName} Estimated Profit",
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
              color = themeColors.heroTextPrimary,
            )
          }
          Text(
            text = dateText,
            style = MaterialTheme.typography.bodySmall,
            color = themeColors.heroTextSecondary,
          )
        }

        if (summary.filter == ProfitPeriodFilter.CUSTOM) {
          OutlinedButton(
            onClick = onChangeCustomRange,
            border = BorderStroke(1.dp, themeColors.heroPillBorder),
            colors =
              ButtonDefaults.outlinedButtonColors(
                containerColor = themeColors.heroPillFill,
                contentColor = themeColors.dieselAccent,
              ),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            modifier = Modifier.heightIn(min = 40.dp),
          ) {
            Icon(Icons.Default.DateRange, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Change Dates", maxLines = 1)
          }
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = "Estimated Net Earnings",
          style = MaterialTheme.typography.labelMedium,
          color = themeColors.heroTextSecondary,
        )
        Text(
          text = FormatUtils.formatCurrency(summary.estimatedNetEarnings, currency),
          style =
            MaterialTheme.typography.displaySmall.merge(NumericFigureStyle).copy(
              fontWeight = FontWeight.Bold
            ),
          color =
            if (summary.estimatedNetEarnings >= 0.0) themeColors.successAccent
            else themeColors.errorAccent,
        )
        Text(
          text = "Total Fuel Earnings + Other Income − Total Expenses",
          style = MaterialTheme.typography.labelSmall,
          color = themeColors.heroTextSecondary,
        )
      }

      BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val compact = maxWidth < 330.dp
        if (compact) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            HeroStatPill(
              label = "Total Fuel Earnings",
              value = FormatUtils.formatCurrency(summary.totalFuelEarnings, currency),
              accent = themeColors.petrolAccent,
              modifier = Modifier.fillMaxWidth(),
            )
            HeroStatPill(
              label = "Other Income (Optional)",
              value = FormatUtils.formatCurrency(summary.otherIncome, currency),
              accent = themeColors.successAccent,
              modifier = Modifier.fillMaxWidth(),
              onClick = onAddOtherIncome,
            )
            HeroStatPill(
              label = "Total Expenses",
              value = FormatUtils.formatCurrency(summary.totalExpenses, currency),
              accent = themeColors.errorAccent,
              modifier = Modifier.fillMaxWidth(),
            )
          }
        } else {
          Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            HeroStatPill(
              label = "Fuel Earnings",
              value = FormatUtils.formatCurrency(summary.totalFuelEarnings, currency),
              accent = themeColors.petrolAccent,
              modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            HeroStatPill(
              label = "Other Income",
              value = FormatUtils.formatCurrency(summary.otherIncome, currency),
              accent = themeColors.successAccent,
              modifier = Modifier.weight(1f).fillMaxHeight(),
              onClick = onAddOtherIncome,
            )
            HeroStatPill(
              label = "Expenses",
              value = FormatUtils.formatCurrency(summary.totalExpenses, currency),
              accent = themeColors.errorAccent,
              modifier = Modifier.weight(1f).fillMaxHeight(),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun HeroStatPill(
  label: String,
  value: String,
  accent: Color,
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null,
) {
  val themeColors = FuelDeskTheme.colors
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(14.dp),
    color = themeColors.heroPillFill,
    border = BorderStroke(1.dp, themeColors.heroPillBorder),
    onClick = onClick ?: {},
    enabled = onClick != null,
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = themeColors.heroTextSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = value,
        style =
          MaterialTheme.typography.titleMedium.merge(NumericFigureStyle).copy(
            fontWeight = FontWeight.Bold
          ),
        color = accent,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfitComparisonChartCard(
  summary: ProfitCalculatorSummary,
  currencySymbol: String,
) {
  val themeColors = FuelDeskTheme.colors
  val safePetrol = if (summary.petrolEarnings.isFinite() && summary.petrolEarnings > 0.0) summary.petrolEarnings else 0.0
  val safeDiesel = if (summary.dieselEarnings.isFinite() && summary.dieselEarnings > 0.0) summary.dieselEarnings else 0.0
  val safeOther = if (summary.otherIncome.isFinite() && summary.otherIncome > 0.0) summary.otherIncome else 0.0
  val safeExpenses = if (summary.totalExpenses.isFinite() && summary.totalExpenses > 0.0) summary.totalExpenses else 0.0
  val maxVal = maxOf(safePetrol, safeDiesel, safeOther, safeExpenses, 1.0)
  val petrolFrac by
    animateFloatAsState(
      targetValue = (safePetrol / maxVal).toFloat().coerceIn(0f, 1f),
      animationSpec = spring(stiffness = Spring.StiffnessLow),
      label = "profit_chart_petrol",
    )
  val dieselFrac by
    animateFloatAsState(
      targetValue = (safeDiesel / maxVal).toFloat().coerceIn(0f, 1f),
      animationSpec = spring(stiffness = Spring.StiffnessLow),
      label = "profit_chart_diesel",
    )
  val otherFrac by
    animateFloatAsState(
      targetValue = (safeOther / maxVal).toFloat().coerceIn(0f, 1f),
      animationSpec = spring(stiffness = Spring.StiffnessLow),
      label = "profit_chart_other",
    )
  val expenseFrac by
    animateFloatAsState(
      targetValue = (safeExpenses / maxVal).toFloat().coerceIn(0f, 1f),
      animationSpec = spring(stiffness = Spring.StiffnessLow),
      label = "profit_chart_expense",
    )
  val trackColor = themeColors.pillFill

  ModernCard(cornerRadius = 20.dp) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Earnings vs Expenses",
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = "Estimated",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Canvas(modifier = Modifier.fillMaxWidth().height(112.dp)) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas
        val barHeight = 17.dp.toPx()
        val gap = (size.height - barHeight * 4f) / 3f
        val corner = CornerRadius(8.dp.toPx(), 8.dp.toPx())
        val bars =
          listOf(
            petrolFrac to PetrolOrange,
            dieselFrac to DieselBlueLight,
            otherFrac to EmeraldSuccess,
            expenseFrac to CrimsonAlert,
          )
        bars.forEachIndexed { index, (fraction, color) ->
          val top = index * (barHeight + gap)
          drawRoundRect(
            color = trackColor,
            topLeft = Offset(0f, top),
            size = Size(size.width, barHeight),
            cornerRadius = corner,
          )
          if (fraction > 0f) {
            drawRoundRect(
              color = color,
              topLeft = Offset(0f, top),
              size = Size(size.width * fraction.coerceAtLeast(0.03f), barHeight),
              cornerRadius = corner,
            )
          }
        }
      }

      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        ProfitLegendItem(
          "Petrol",
          FormatUtils.formatCurrency(summary.petrolEarnings, currencySymbol),
          PetrolOrange,
        )
        ProfitLegendItem(
          "Diesel",
          FormatUtils.formatCurrency(summary.dieselEarnings, currencySymbol),
          DieselBlueLight,
        )
        ProfitLegendItem(
          "Other Income",
          FormatUtils.formatCurrency(summary.otherIncome, currencySymbol),
          themeColors.successAccent,
        )
        ProfitLegendItem(
          "Expenses",
          FormatUtils.formatCurrency(summary.totalExpenses, currencySymbol),
          themeColors.errorAccent,
        )
      }
    }
  }
}

@Composable
private fun ProfitLegendItem(label: String, value: String, color: Color) {
  Column {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Text(
      text = value,
      style = MaterialTheme.typography.labelLarge.merge(NumericFigureStyle),
      color = MaterialTheme.colorScheme.onSurface,
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MarginSettingsCard(
  summary: ProfitCalculatorSummary,
  onOpenNewMargin: () -> Unit,
  onEditMargin: (FuelMarginEntity) -> Unit,
  onDeleteMargin: (FuelMarginEntity) -> Unit,
) {
  val themeColors = FuelDeskTheme.colors
  ModernCard(cornerRadius = 20.dp) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Column(modifier = Modifier.padding(end = 8.dp)) {
          Text(
            text = "Dealer Margin Settings",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text =
              if (summary.activeMarginEffectiveDateKey != null) {
                "Active rates since ${summary.activeMarginEffectiveDateKey} • History preserved"
              } else {
                "No active margin set for today • Historical rates preserved"
              },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Button(
          onClick = onOpenNewMargin,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = themeColors.dieselAccent,
              contentColor = Color.White,
            ),
          shape = RoundedCornerShape(12.dp),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
          modifier = Modifier.heightIn(min = 44.dp).testTag("update_margins_button"),
        ) {
          Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Update Margins", maxLines = 1)
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Surface(
          modifier = Modifier.weight(1f),
          shape = RoundedCornerShape(14.dp),
          color = themeColors.petrolSoft,
          border = BorderStroke(1.dp, themeColors.petrolAccent.copy(alpha = 0.25f)),
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              "Petrol Margin",
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
              color = themeColors.petrolAccent,
            )
            Text(
              text = FormatUtils.formatMarginRate(summary.activePetrolMarginPerLitre),
              style =
                MaterialTheme.typography.titleMedium.merge(NumericFigureStyle).copy(
                  fontWeight = FontWeight.Bold
                ),
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
        Surface(
          modifier = Modifier.weight(1f),
          shape = RoundedCornerShape(14.dp),
          color = themeColors.dieselSoft,
          border = BorderStroke(1.dp, themeColors.dieselAccent.copy(alpha = 0.25f)),
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              "Diesel Margin",
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
              color = themeColors.dieselAccent,
            )
            Text(
              text = FormatUtils.formatMarginRate(summary.activeDieselMarginPerLitre),
              style =
                MaterialTheme.typography.titleMedium.merge(NumericFigureStyle).copy(
                  fontWeight = FontWeight.Bold
                ),
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }

      if (summary.hasMultipleMarginRatesInPeriod) {
        Text(
          text =
            "Multiple margin rates took effect during this date range; each day's earnings use the margin active on that date.",
          style = MaterialTheme.typography.labelSmall,
          color = themeColors.petrolAccent,
        )
      }

      if (summary.marginHistory.isNotEmpty()) {
        HorizontalDivider(color = themeColors.divider)
        Text(
          text = "Effective Date Margin History (${summary.marginHistory.size})",
          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
          color = MaterialTheme.colorScheme.onSurface,
        )
        summary.marginHistory.forEach { config ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                text = "From ${DateTimeUtils.formatDate(config.effectiveFromMillis)}",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text =
                  "Petrol ${FormatUtils.formatMarginRate(config.petrolMarginPerLitre)}  •  Diesel ${FormatUtils.formatMarginRate(config.dieselMarginPerLitre)}" +
                    if (config.note.isNotBlank()) "  •  ${config.note}" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            IconButton(
              onClick = { onEditMargin(config) },
              modifier = Modifier.size(40.dp),
            ) {
              Icon(
                Icons.Default.Edit,
                contentDescription = "Edit margin from ${config.effectiveDateKey}",
                tint = themeColors.dieselAccent,
                modifier = Modifier.size(18.dp),
              )
            }
            IconButton(
              onClick = { onDeleteMargin(config) },
              modifier = Modifier.size(40.dp),
            ) {
              Icon(
                Icons.Default.DeleteOutline,
                contentDescription = "Delete margin from ${config.effectiveDateKey}",
                tint = themeColors.errorAccent,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OtherIncomeSectionCard(
  summary: ProfitCalculatorSummary,
  currency: String,
  onAddOtherIncome: () -> Unit,
  onEditOtherIncome: (OtherIncomeEntity) -> Unit,
  onDeleteOtherIncome: (OtherIncomeEntity) -> Unit,
) {
  val themeColors = FuelDeskTheme.colors
  ModernCard(cornerRadius = 20.dp) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Column(modifier = Modifier.padding(end = 8.dp)) {
          Text(
            text = "Other Income (Optional)",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text =
              "Lubricants, air/nitrogen, service bay, or shop income (${FormatUtils.formatCurrency(summary.otherIncome, currency)})",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        OutlinedButton(
          onClick = onAddOtherIncome,
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, themeColors.dieselAccent.copy(alpha = 0.5f)),
          colors =
            ButtonDefaults.outlinedButtonColors(
              containerColor = themeColors.dieselSoft,
              contentColor = themeColors.dieselAccent,
            ),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
          modifier = Modifier.heightIn(min = 44.dp).testTag("add_other_income_button"),
        ) {
          Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Add Income", maxLines = 1)
        }
      }

      if (summary.otherIncomeEntries.isEmpty()) {
        Text(
          text = "No other income recorded in this date range.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        HorizontalDivider(color = themeColors.divider)
        summary.otherIncomeEntries.forEach { entry ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                text = entry.source,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text =
                  DateTimeUtils.formatDate(entry.dateMillis) +
                    if (entry.note.isNotBlank()) " • ${entry.note}" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            Text(
              text = FormatUtils.formatCurrency(entry.amount, currency),
              style = MaterialTheme.typography.titleSmall.merge(NumericFigureStyle),
              color = themeColors.successAccent,
            )
            IconButton(onClick = { onEditOtherIncome(entry) }, modifier = Modifier.size(38.dp)) {
              Icon(
                Icons.Default.Edit,
                contentDescription = "Edit ${entry.source}",
                tint = themeColors.dieselAccent,
                modifier = Modifier.size(18.dp),
              )
            }
            IconButton(onClick = { onDeleteOtherIncome(entry) }, modifier = Modifier.size(38.dp)) {
              Icon(
                Icons.Default.DeleteOutline,
                contentDescription = "Delete ${entry.source}",
                tint = themeColors.errorAccent,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ProfitReportExportHeaderCard(
  summary: ProfitCalculatorSummary,
  isExporting: Boolean,
  onExportExcel: () -> Unit,
  onExportPdf: () -> Unit,
) {
  val themeColors = FuelDeskTheme.colors
  ModernCard(cornerRadius = 20.dp) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Detailed Profit Report",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "${summary.dailyRows.size} active day(s) • Export offline to Excel or PDF",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Box(
          modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(themeColors.dieselSoft),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Default.Calculate,
            contentDescription = null,
            tint = themeColors.dieselAccent,
            modifier = Modifier.size(20.dp),
          )
        }
      }

      BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val stackButtons = maxWidth < 340.dp
        val excelBtn: @Composable (Modifier) -> Unit = { btnModifier ->
          GradientActionButton(
            text = "Export Excel (.xlsx)",
            icon = Icons.Default.TableView,
            gradientColors = listOf(themeColors.dieselCtaStart, themeColors.dieselCtaEnd),
            onClick = onExportExcel,
            showTrailingChevron = false,
            enabled = !isExporting,
            modifier = btnModifier.testTag("export_profit_excel_button"),
          )
        }
        val pdfBtn: @Composable (Modifier) -> Unit = { btnModifier ->
          GradientActionButton(
            text = "Export PDF (.pdf)",
            icon = Icons.Default.PictureAsPdf,
            gradientColors = listOf(themeColors.petrolCtaStart, themeColors.petrolCtaEnd),
            onClick = onExportPdf,
            showTrailingChevron = false,
            enabled = !isExporting,
            modifier = btnModifier.testTag("export_profit_pdf_button"),
          )
        }

        if (stackButtons) {
          Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            excelBtn(Modifier.fillMaxWidth())
            pdfBtn(Modifier.fillMaxWidth())
          }
        } else {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            excelBtn(Modifier.weight(1f))
            pdfBtn(Modifier.weight(1f))
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DailyProfitBreakdownCard(row: DailyProfitRow, currency: String) {
  val themeColors = FuelDeskTheme.colors
  val isNetPositive = row.estimatedNetEarnings >= 0.0
  ModernCard(cornerRadius = 18.dp) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = DateTimeUtils.formatDate(row.dateMillis),
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onSurface,
        )
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = if (isNetPositive) themeColors.successSoft else themeColors.errorSoft,
        ) {
          Text(
            text = "Net: ${FormatUtils.formatCurrency(row.estimatedNetEarnings, currency)}",
            style = MaterialTheme.typography.labelLarge.merge(NumericFigureStyle),
            color = if (isNetPositive) themeColors.successAccent else themeColors.errorAccent,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
      }

      HorizontalDivider(color = themeColors.divider)

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            "Petrol",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = themeColors.petrolAccent,
          )
          Text(
            text =
              "${FormatUtils.formatLitres(row.petrolLitresSold)} × ${FormatUtils.formatMarginRate(row.petrolMarginPerLitre)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Text(
          text = FormatUtils.formatCurrency(row.petrolEarnings, currency),
          style = MaterialTheme.typography.bodyMedium.merge(NumericFigureStyle),
          color = MaterialTheme.colorScheme.onSurface,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            "Diesel",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = themeColors.dieselAccent,
          )
          Text(
            text =
              "${FormatUtils.formatLitres(row.dieselLitresSold)} × ${FormatUtils.formatMarginRate(row.dieselMarginPerLitre)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Text(
          text = FormatUtils.formatCurrency(row.dieselEarnings, currency),
          style = MaterialTheme.typography.bodyMedium.merge(NumericFigureStyle),
          color = MaterialTheme.colorScheme.onSurface,
        )
      }

      HorizontalDivider(color = themeColors.divider)

      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Column(modifier = Modifier.padding(end = 8.dp)) {
          Text(
            "Fuel Earnings",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = FormatUtils.formatCurrency(row.totalFuelEarnings, currency),
            style = MaterialTheme.typography.labelLarge.merge(NumericFigureStyle),
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
        Column(modifier = Modifier.padding(end = 8.dp)) {
          Text(
            "Other Income",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = FormatUtils.formatCurrency(row.otherIncome, currency),
            style = MaterialTheme.typography.labelLarge.merge(NumericFigureStyle),
            color = themeColors.successAccent,
          )
        }
        Column {
          Text(
            "Expenses",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = FormatUtils.formatCurrency(row.expenses, currency),
            style = MaterialTheme.typography.labelLarge.merge(NumericFigureStyle),
            color = themeColors.errorAccent,
          )
        }
      }
    }
  }
}

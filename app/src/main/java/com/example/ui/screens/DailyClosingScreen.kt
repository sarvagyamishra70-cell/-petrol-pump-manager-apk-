package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AppSettingsEntity
import com.example.data.model.DailyClosingEntity
import com.example.data.model.DailyClosingSummary
import com.example.ui.components.DatePickerModal
import com.example.ui.components.FuelDeskBackdrop
import com.example.ui.components.GradientActionButton
import com.example.ui.components.ModernCard
import com.example.ui.components.ModernHeroCard
import com.example.ui.components.ModernSectionHeader
import com.example.ui.components.ModernTopAppBar
import com.example.ui.theme.FuelDeskTheme
import com.example.ui.theme.NumericFigureStyle
import com.example.util.DateTimeUtils
import com.example.util.FormatUtils

@Composable
fun DailyClosingScreen(
  summary: DailyClosingSummary?,
  history: List<DailyClosingEntity>,
  settings: AppSettingsEntity,
  onShiftDate: (Int) -> Unit,
  onSelectDate: (Long) -> Unit,
  onSaveClosing: (DailyClosingSummary, String) -> Unit,
  onBuildShareText: (DailyClosingSummary) -> String,
  onNotify: (String) -> Unit = {},
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val themeColors = FuelDeskTheme.colors
  val currency = settings.currencySymbol
  var showDatePicker by remember { mutableStateOf(false) }
  var closingNote by remember(summary?.dateKey) {
    mutableStateOf(summary?.savedClosing?.note ?: "")
  }

  FuelDeskBackdrop(modifier = modifier) {
    Scaffold(
      containerColor = Color.Transparent,
      topBar = {
        ModernTopAppBar(
          title = "Daily Closing",
          onNavigateBack = onNavigateBack,
          actions = {
            if (summary != null) {
              IconButton(
                onClick = {
                  val text = onBuildShareText(summary)
                  val intent =
                    Intent(Intent.ACTION_SEND).apply {
                      type = "text/plain"
                      putExtra(Intent.EXTRA_SUBJECT, "Daily Closing ${summary.dateKey}")
                      putExtra(Intent.EXTRA_TEXT, text)
                    }
                  runCatching {
                      context.startActivity(Intent.createChooser(intent, "Share Daily Closing"))
                    }
                    .onFailure { onNotify("No app available to share report") }
                }
              ) {
                Icon(Icons.Default.Share, contentDescription = "Share Daily Closing")
              }
            }
          },
        )
      },
    ) { innerPadding ->
      if (summary == null) {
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
          // Date Navigation Bar
          item {
            ModernCard(cornerRadius = 18.dp) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                IconButton(
                  onClick = { onShiftDate(-1) },
                  modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                ) {
                  Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "Previous Day",
                    tint = themeColors.dieselAccent,
                  )
                }
                TextButton(
                  onClick = { showDatePicker = true },
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) {
                  Icon(
                    Icons.Default.CalendarToday,
                    contentDescription = null,
                    tint = themeColors.petrolAccent,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(modifier = Modifier.width(8.dp))
                  Text(
                    text =
                      if (DateTimeUtils.isToday(summary.dateMillis))
                        "Today • ${DateTimeUtils.formatDate(summary.dateMillis)}"
                      else DateTimeUtils.formatDate(summary.dateMillis),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                IconButton(
                  onClick = { onShiftDate(1) },
                  modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                ) {
                  Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Next Day",
                    tint = themeColors.dieselAccent,
                  )
                }
              }
            }
          }

          // Fuel Stock Reconciliation (Petrol + Diesel)
          item {
            StockReconciliationCard(
              title = "Petrol Stock Reconciliation",
              accent = themeColors.petrolAccent,
              softBg = themeColors.petrolSoft,
              opening = summary.petrolOpening,
              received = summary.petrolReceived,
              sold = summary.petrolSold,
              adjusted = summary.petrolAdjusted,
              closing = summary.petrolClosing,
            )
          }

          item {
            StockReconciliationCard(
              title = "Diesel Stock Reconciliation",
              accent = themeColors.dieselAccent,
              softBg = themeColors.dieselSoft,
              opening = summary.dieselOpening,
              received = summary.dieselReceived,
              sold = summary.dieselSold,
              adjusted = summary.dieselAdjusted,
              closing = summary.dieselClosing,
            )
          }

          // Financial Summary Hero Card
          item {
            ModernHeroCard {
              Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = "Sales & Cash Summary",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = themeColors.heroTextPrimary,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                  )
                  if (summary.savedClosing != null) {
                    Surface(
                      color = themeColors.successSoft,
                      border = BorderStroke(1.dp, themeColors.successAccent.copy(alpha = 0.4f)),
                      shape = RoundedCornerShape(10.dp),
                    ) {
                      Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                      ) {
                        Icon(
                          Icons.Default.CheckCircle,
                          contentDescription = null,
                          tint = themeColors.successAccent,
                          modifier = Modifier.size(14.dp),
                        )
                        Text(
                          text = "Saved",
                          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                          color = themeColors.successAccent,
                        )
                      }
                    }
                  }
                }

                HeroClosingRow(
                  label = "Total Sales (${FormatUtils.formatLitres(summary.totalFuelSoldLitres)})",
                  value = FormatUtils.formatCurrency(summary.totalSalesAmount, currency),
                  bold = true,
                )
                HorizontalDivider(color = themeColors.divider)
                HeroClosingRow(
                  label = "Cash Sales",
                  value = FormatUtils.formatCurrency(summary.paymentSummary.cashAmount, currency),
                )
                HeroClosingRow(
                  label = "UPI Sales",
                  value = FormatUtils.formatCurrency(summary.paymentSummary.upiAmount, currency),
                )
                HeroClosingRow(
                  label = "Card Sales",
                  value = FormatUtils.formatCurrency(summary.paymentSummary.cardAmount, currency),
                )
                HeroClosingRow(
                  label = "Credit Sales",
                  value = FormatUtils.formatCurrency(summary.paymentSummary.creditAmount, currency),
                )
                HorizontalDivider(color = themeColors.divider)
                HeroClosingRow(
                  label = "Total Expenses",
                  value = FormatUtils.formatCurrency(summary.totalExpenses, currency),
                  valueColor = themeColors.errorAccent,
                )
                HeroClosingRow(
                  label = "Net Cash Balance (Cash Sales - Cash Expenses)",
                  value = FormatUtils.formatCurrency(summary.netCashBalance, currency),
                  bold = true,
                  valueColor = themeColors.successAccent,
                )
              }
            }
          }

          // Save Daily Closing Snapshot
          item {
            ModernCard(cornerRadius = 20.dp) {
              Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                OutlinedTextField(
                  value = closingNote,
                  onValueChange = { closingNote = it },
                  label = { Text("Shift / Closing Note (optional)") },
                  singleLine = true,
                  shape = RoundedCornerShape(14.dp),
                  modifier = Modifier.fillMaxWidth(),
                )
                GradientActionButton(
                  text =
                    if (summary.savedClosing == null) "Save Daily Closing"
                    else "Update Saved Closing",
                  icon = Icons.Default.Save,
                  gradientColors = listOf(themeColors.petrolCtaStart, themeColors.petrolCtaEnd),
                  onClick = { onSaveClosing(summary, closingNote) },
                  showTrailingChevron = false,
                  modifier = Modifier.fillMaxWidth().testTag("save_daily_closing_button"),
                )
              }
            }
          }

          if (history.isNotEmpty()) {
            item {
              ModernSectionHeader(
                title = "Saved Closing History",
                icon = Icons.Default.History,
                iconTint = themeColors.dieselAccent,
              )
            }
            items(history, key = { it.dateKey }) { item ->
              ModernCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 18.dp,
                onClick = { onSelectDate(item.dateMillis) },
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(14.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(
                      text = DateTimeUtils.formatDate(item.dateMillis),
                      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                      text =
                        "P: ${FormatUtils.formatLitres(item.petrolClosing)} • D: ${FormatUtils.formatLitres(item.dieselClosing)}",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Column(horizontalAlignment = Alignment.End) {
                    Text(
                      text = FormatUtils.formatCurrency(item.totalSalesAmount, currency),
                      style =
                        MaterialTheme.typography.titleSmall.merge(NumericFigureStyle).copy(
                          fontWeight = FontWeight.Bold
                        ),
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                      text = "Exp: ${FormatUtils.formatCurrency(item.totalExpenses, currency)}",
                      style = MaterialTheme.typography.bodySmall,
                      color = themeColors.errorAccent,
                    )
                  }
                }
              }
            }
          }

          item { Spacer(modifier = Modifier.height(16.dp)) }
        }
      }
    }
  }

  if (showDatePicker && summary != null) {
    DatePickerModal(
      initialDateMillis = summary.dateMillis,
      onDateSelected = onSelectDate,
      onDismiss = { showDatePicker = false },
    )
  }
}

@Composable
private fun StockReconciliationCard(
  title: String,
  accent: Color,
  softBg: Color,
  opening: Double,
  received: Double,
  sold: Double,
  adjusted: Double,
  closing: Double,
) {
  val themeColors = FuelDeskTheme.colors
  ModernCard(
    modifier = Modifier.fillMaxWidth(),
    cornerRadius = 20.dp,
    borderColor = accent.copy(alpha = 0.42f),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Box(
          modifier = Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(softBg),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Default.LocalGasStation,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(18.dp),
          )
        }
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          color = accent,
        )
      }
      ClosingRow("Opening Fuel Stock", FormatUtils.formatLitres(opening))
      ClosingRow("Fuel Received", "+${FormatUtils.formatLitres(received)}", themeColors.successAccent)
      ClosingRow("Fuel Sold", "-${FormatUtils.formatLitres(sold)}", themeColors.errorAccent)
      if (kotlin.math.abs(adjusted) > 0.01) {
        val sign = if (adjusted >= 0) "+" else ""
        ClosingRow("Manual Adjustments", "$sign${FormatUtils.formatLitres(adjusted)}")
      }
      HorizontalDivider(color = themeColors.divider)
      ClosingRow("Closing Fuel Stock", FormatUtils.formatLitres(closing), bold = true)
    }
  }
}

@Composable
private fun ClosingRow(
  label: String,
  value: String,
  valueColor: Color = MaterialTheme.colorScheme.onSurface,
  bold: Boolean = false,
) {
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    Text(
      text = label,
      style =
        if (bold) MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
        else MaterialTheme.typography.bodyMedium,
      color =
        if (bold) MaterialTheme.colorScheme.onSurface
        else MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.weight(1f).padding(end = 10.dp),
    )
    Text(
      text = value,
      style =
        (if (bold) MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
        else MaterialTheme.typography.bodyMedium)
          .merge(NumericFigureStyle),
      color = valueColor,
    )
  }
}

@Composable
private fun HeroClosingRow(
  label: String,
  value: String,
  bold: Boolean = false,
  valueColor: Color = FuelDeskTheme.colors.heroTextPrimary,
) {
  val themeColors = FuelDeskTheme.colors
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    Text(
      text = label,
      style =
        if (bold) MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
        else MaterialTheme.typography.bodyMedium,
      color = if (bold) themeColors.heroTextPrimary else themeColors.heroTextSecondary,
      modifier = Modifier.weight(1f).padding(end = 8.dp),
    )
    Text(
      text = value,
      style =
        (if (bold) MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
        else MaterialTheme.typography.bodyMedium)
          .merge(NumericFigureStyle),
      color = valueColor,
    )
  }
}

package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.OilBarrel
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.DashboardSummary
import com.example.data.model.FuelSaleEntity
import com.example.data.model.FuelType
import com.example.data.model.MemberPermissions
import com.example.data.model.PumpRole
import com.example.data.remote.SyncStatusUiState
import com.example.ui.components.BindBottomBarLazyListState
import com.example.ui.components.FuelComparisonChartCard
import com.example.ui.components.FuelDeskBackdrop
import com.example.ui.components.GradientActionButton
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.LocalDataMigrationBanner
import com.example.ui.components.ModernBrandedHeader
import com.example.ui.components.ModernCard
import com.example.ui.components.ModernHeroCard
import com.example.ui.components.ModernSectionHeader
import com.example.ui.components.PaymentMixCard
import com.example.ui.components.SyncStatusBadgePill
import com.example.ui.components.TankGaugeCard
import com.example.ui.theme.CreditAmber
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.DieselBlue
import com.example.ui.theme.DieselBlueLight
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.FuelDeskTheme
import com.example.ui.theme.NumericFigureStyle
import com.example.ui.theme.PetrolOrange
import com.example.ui.theme.PetrolOrangeDeep
import com.example.util.DateTimeUtils
import com.example.util.FormatUtils

@Composable
fun DashboardScreen(
  summary: DashboardSummary?,
  onRecordSaleClick: () -> Unit,
  onRecordDeliveryClick: () -> Unit,
  onOpenStock: () -> Unit,
  onOpenSales: () -> Unit,
  onOpenExpenses: () -> Unit,
  onOpenDailyClosing: () -> Unit,
  onOpenReports: () -> Unit,
  onOpenProfitCalculator: () -> Unit,
  onOpenEmployees: () -> Unit,
  onOpenSettings: () -> Unit,
  onOpenCreditManagement: () -> Unit = {},
  effectivePermissions: MemberPermissions = MemberPermissions.allEnabled(),
  workspacePumpName: String? = null,
  workspaceRole: PumpRole? = null,
  syncStatus: SyncStatusUiState = SyncStatusUiState(),
  onRetrySync: () -> Unit = {},
  onImportLocalData: () -> Unit = {},
  onKeepLocalSeparate: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  if (summary == null) {
    FuelDeskBackdrop(modifier = modifier) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = FuelDeskTheme.colors.petrolAccent)
      }
    }
    return
  }

  val themeColors = FuelDeskTheme.colors
  val currency = summary.settings.currencySymbol
  val formattedToday = remember { DateTimeUtils.formatDate(System.currentTimeMillis()) }
  val (primaryStationLine, accentStationLine) =
    remember(summary.settings.stationName) { splitStationTitle(summary.settings.stationName) }

  val listState = rememberLazyListState()
  BindBottomBarLazyListState(listState)

  FuelDeskBackdrop(modifier = modifier) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
      LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().widthIn(max = 780.dp).testTag("dashboard_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        // Branded Station Header + Offline/Cloud Sync Status Pill
        item {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ModernBrandedHeader(
              primaryTitle = primaryStationLine,
              accentTitle = accentStationLine,
              onSettingsClick = onOpenSettings,
              settingsTestTag = "dashboard_settings_button",
              subtitleContent = {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = themeColors.successAccent,
                    modifier = Modifier.size(16.dp),
                  )
                  val headerStatusText =
                    if (!workspacePumpName.isNullOrBlank() && workspaceRole != null) {
                      "$workspacePumpName • ${workspaceRole.displayName} • $formattedToday"
                    } else {
                      "Offline Local Mode • $formattedToday"
                    }
                  Text(
                    text = headerStatusText,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              },
            )
            if (syncStatus.isCloudWorkspace) {
              SyncStatusBadgePill(
                syncStatus = syncStatus,
                onClick = onRetrySync,
              )
            }
          }
        }

        if (syncStatus.isCloudWorkspace && syncStatus.showLocalMigrationPrompt && syncStatus.unlinkedLocalRecordCount > 0) {
          item {
            LocalDataMigrationBanner(
              syncStatus = syncStatus,
              onImportLocalData = onImportLocalData,
              onKeepSeparate = onKeepLocalSeparate,
            )
          }
        }

        // Hero KPI Card + Stacked/Responsive Action Buttons
        item {
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            HeroKpiSummaryCard(summary = summary, currency = currency)

            if (effectivePermissions.canRecordSales || effectivePermissions.canManageStock) {
              BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val sideBySide = maxWidth >= 520.dp
                val recordSaleBtn: @Composable (Modifier) -> Unit = { btnModifier ->
                  GradientActionButton(
                    text = "Record Sale",
                    icon = Icons.Default.Add,
                    gradientColors = listOf(themeColors.petrolCtaStart, themeColors.petrolCtaEnd),
                    onClick = onRecordSaleClick,
                    modifier = btnModifier.testTag("hero_record_sale_button"),
                  )
                }
                val addRefillBtn: @Composable (Modifier) -> Unit = { btnModifier ->
                  GradientActionButton(
                    text = "Add Refill",
                    icon = Icons.Default.OilBarrel,
                    gradientColors = listOf(themeColors.dieselCtaStart, themeColors.dieselCtaEnd),
                    borderColor = themeColors.heroBorder.copy(alpha = 0.7f),
                    onClick = onRecordDeliveryClick,
                    modifier = btnModifier.testTag("hero_refill_button"),
                  )
                }

                if (sideBySide && effectivePermissions.canRecordSales && effectivePermissions.canManageStock) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                  ) {
                    recordSaleBtn(Modifier.weight(1f))
                    addRefillBtn(Modifier.weight(1f))
                  }
                } else {
                  Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    if (effectivePermissions.canRecordSales) {
                      recordSaleBtn(Modifier.fillMaxWidth())
                    }
                    if (effectivePermissions.canManageStock) {
                      addRefillBtn(Modifier.fillMaxWidth())
                    }
                  }
                }
              }
            }
          }
        }

        // Low Stock Alert Banner
        item {
          AnimatedVisibility(visible = summary.lowStockAlerts.isNotEmpty()) {
            LowStockAlertBanner(
              alerts =
                summary.lowStockAlerts.map {
                  "${it.fuelType.displayName}: ${FormatUtils.formatLitres(it.currentStockLitres)}"
                },
              showRefillAction = effectivePermissions.canManageStock,
              onRefillClick = onRecordDeliveryClick,
            )
          }
        }

        // Quick Access Section
        item {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ModernSectionHeader(
              title = "Quick Access",
              icon = Icons.Default.Bolt,
              iconTint = themeColors.petrolAccent,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              if (effectivePermissions.canRecordSales) {
                item {
                  QuickAccessTile(
                    label = "Add Sale",
                    icon = Icons.Default.Add,
                    accent = themeColors.petrolAccent,
                    isFilledBadge = true,
                    onClick = onRecordSaleClick,
                    tag = "qa_add_sale",
                  )
                }
              }
              if (effectivePermissions.canManageStock) {
                item {
                  QuickAccessTile(
                    label = "Fuel Refill",
                    icon = Icons.Default.LocalShipping,
                    accent = themeColors.dieselAccent,
                    isFilledBadge = false,
                    onClick = onRecordDeliveryClick,
                    tag = "qa_fuel_refill",
                  )
                }
              }
              if (effectivePermissions.canManageCredit) {
                item {
                  QuickAccessTile(
                    label = "Credit",
                    icon = Icons.Default.Payments,
                    accent = CreditAmber,
                    isFilledBadge = false,
                    onClick = onOpenCreditManagement,
                    tag = "qa_credit",
                  )
                }
              }
              if (effectivePermissions.canViewReports) {
                item {
                  QuickAccessTile(
                    label = "Daily Closing",
                    icon = Icons.Default.FactCheck,
                    accent = themeColors.successAccent,
                    isFilledBadge = false,
                    onClick = onOpenDailyClosing,
                    tag = "qa_daily_closing",
                  )
                }
                item {
                  QuickAccessTile(
                    label = "Reports",
                    icon = Icons.Default.Assessment,
                    accent = themeColors.dieselAccent,
                    isFilledBadge = false,
                    onClick = onOpenReports,
                    tag = "qa_reports",
                  )
                }
              }
              if (effectivePermissions.canViewProfit) {
                item {
                  QuickAccessTile(
                    label = "Profit Calc",
                    icon = Icons.Default.Calculate,
                    accent = themeColors.petrolAccent,
                    isFilledBadge = false,
                    onClick = onOpenProfitCalculator,
                    tag = "qa_profit_calculator",
                  )
                }
              }
              if (effectivePermissions.canManageExpenses) {
                item {
                  QuickAccessTile(
                    label = "Expenses",
                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                    accent = themeColors.errorAccent,
                    isFilledBadge = false,
                    onClick = onOpenExpenses,
                    tag = "qa_expenses",
                  )
                }
              }
              if (effectivePermissions.canManageEmployees) {
                item {
                  QuickAccessTile(
                    label = "Staff",
                    icon = Icons.Default.Badge,
                    accent = DieselBlueLight,
                    isFilledBadge = false,
                    onClick = onOpenEmployees,
                    tag = "qa_employees",
                  )
                }
              }
              item {
                QuickAccessTile(
                  label = "Settings",
                  icon = Icons.Default.Settings,
                  accent = MaterialTheme.colorScheme.onSurfaceVariant,
                  isFilledBadge = false,
                  onClick = onOpenSettings,
                  tag = "qa_settings",
                )
              }
            }
          }
        }

        // Today's Overview 2x2 KPI Grid
        item {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ModernSectionHeader(
              title = "Today's Overview",
              icon = Icons.Default.BarChart,
              iconTint = themeColors.dieselAccent,
            )
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
              val singleColumn = maxWidth < 300.dp
              if (singleColumn) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                  KpiMetricCard(
                    title = "Petrol Sales",
                    value = FormatUtils.formatCurrency(summary.todayPetrolSalesAmount, currency),
                    subtitle = FormatUtils.formatLitres(summary.todayPetrolLitresSold),
                    icon = Icons.Default.LocalGasStation,
                    accentColor = PetrolOrange,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = if (effectivePermissions.canRecordSales) onOpenSales else null,
                  )
                  KpiMetricCard(
                    title = "Diesel Sales",
                    value = FormatUtils.formatCurrency(summary.todayDieselSalesAmount, currency),
                    subtitle = FormatUtils.formatLitres(summary.todayDieselLitresSold),
                    icon = Icons.Default.LocalGasStation,
                    accentColor = DieselBlue,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = if (effectivePermissions.canRecordSales) onOpenSales else null,
                  )
                  KpiMetricCard(
                    title = "Today's Expenses",
                    value = FormatUtils.formatCurrency(summary.todayExpensesAmount, currency),
                    subtitle =
                      "Cash out: ${FormatUtils.formatCurrency(summary.todayCashExpensesAmount, currency)}",
                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                    accentColor = CrimsonAlert,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = if (effectivePermissions.canManageExpenses) onOpenExpenses else null,
                  )
                  KpiMetricCard(
                    title = "Cash Balance",
                    value = FormatUtils.formatCurrency(summary.todayCashBalance, currency),
                    subtitle = "Cash sales - expenses",
                    icon = Icons.Default.AccountBalanceWallet,
                    accentColor = EmeraldSuccess,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = if (effectivePermissions.canViewReports) onOpenDailyClosing else null,
                  )
                }
              } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    KpiMetricCard(
                      title = "Petrol Sales",
                      value = FormatUtils.formatCurrency(summary.todayPetrolSalesAmount, currency),
                      subtitle = FormatUtils.formatLitres(summary.todayPetrolLitresSold),
                      icon = Icons.Default.LocalGasStation,
                      accentColor = PetrolOrange,
                      modifier = Modifier.weight(1f).fillMaxHeight(),
                      onClick = if (effectivePermissions.canRecordSales) onOpenSales else null,
                    )
                    KpiMetricCard(
                      title = "Diesel Sales",
                      value = FormatUtils.formatCurrency(summary.todayDieselSalesAmount, currency),
                      subtitle = FormatUtils.formatLitres(summary.todayDieselLitresSold),
                      icon = Icons.Default.LocalGasStation,
                      accentColor = DieselBlue,
                      modifier = Modifier.weight(1f).fillMaxHeight(),
                      onClick = if (effectivePermissions.canRecordSales) onOpenSales else null,
                    )
                  }

                  Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    KpiMetricCard(
                      title = "Today's Expenses",
                      value = FormatUtils.formatCurrency(summary.todayExpensesAmount, currency),
                      subtitle =
                        "Cash out: ${FormatUtils.formatCurrency(summary.todayCashExpensesAmount, currency)}",
                      icon = Icons.AutoMirrored.Filled.ReceiptLong,
                      accentColor = CrimsonAlert,
                      modifier = Modifier.weight(1f).fillMaxHeight(),
                      onClick = if (effectivePermissions.canManageExpenses) onOpenExpenses else null,
                    )
                    KpiMetricCard(
                      title = "Cash Balance",
                      value = FormatUtils.formatCurrency(summary.todayCashBalance, currency),
                      subtitle = "Cash sales - expenses",
                      icon = Icons.Default.AccountBalanceWallet,
                      accentColor = EmeraldSuccess,
                      modifier = Modifier.weight(1f).fillMaxHeight(),
                      onClick = if (effectivePermissions.canViewReports) onOpenDailyClosing else null,
                    )
                  }
                }
              }
            }
          }
        }

        // Tank Stock Levels
        item {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ModernSectionHeader(
              title = "Tank Stock Levels",
              icon = Icons.Default.OilBarrel,
              iconTint = themeColors.dieselAccent,
              actionLabel = if (effectivePermissions.canManageStock) "Manage Stock" else null,
              onActionClick = if (effectivePermissions.canManageStock) onOpenStock else null,
            )
            TankGaugeCard(
              tank = summary.petrolTank,
              onClick = if (effectivePermissions.canManageStock) onOpenStock else null,
            )
            TankGaugeCard(
              tank = summary.dieselTank,
              onClick = if (effectivePermissions.canManageStock) onOpenStock else null,
            )
          }
        }

        // Financial Chart & Payment Mix
        item {
          FuelComparisonChartCard(
            petrolAmount = summary.todayPetrolSalesAmount,
            dieselAmount = summary.todayDieselSalesAmount,
            expensesAmount = summary.todayExpensesAmount,
            currencySymbol = currency,
          )
        }

        item {
          PaymentMixCard(
            paymentSummary = summary.todayPaymentSummary,
            currencySymbol = currency,
            title = "Today's Payment Mix",
            onCreditClick =
              if (effectivePermissions.canManageCredit) onOpenCreditManagement else null,
          )
        }

        // Recent Sales Preview
        if (summary.recentSales.isNotEmpty()) {
          item {
            ModernSectionHeader(
              title = "Recent Sales",
              icon = Icons.Default.History,
              iconTint = themeColors.petrolAccent,
              actionLabel = if (effectivePermissions.canRecordSales) "View All" else null,
              onActionClick = if (effectivePermissions.canRecordSales) onOpenSales else null,
            )
          }
          items(summary.recentSales, key = { it.id }) { sale ->
            CompactSaleRow(
              sale = sale,
              currencySymbol = currency,
              onClick = if (effectivePermissions.canRecordSales) onOpenSales else null,
            )
          }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
      }
    }
  }
}

@Composable
private fun HeroKpiSummaryCard(
  summary: DashboardSummary,
  currency: String,
) {
  val themeColors = FuelDeskTheme.colors
  ModernHeroCard {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(18.dp)) {
      val stackColumns = maxWidth < 305.dp
      val totalSalesBlock: @Composable (Modifier) -> Unit = { colModifier ->
        Column(modifier = colModifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Box(
              modifier =
                Modifier.size(30.dp)
                  .clip(CircleShape)
                  .background(themeColors.petrolAccent.copy(alpha = 0.22f)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                contentDescription = null,
                tint = themeColors.petrolAccent,
                modifier = Modifier.size(16.dp),
              )
            }
            Text(
              text = "Today's Total Sales",
              style = MaterialTheme.typography.labelLarge,
              color = themeColors.heroTextSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Text(
            text = FormatUtils.formatCurrency(summary.todayTotalSalesAmount, currency),
            style =
              MaterialTheme.typography.displaySmall.merge(NumericFigureStyle).copy(
                fontWeight = FontWeight.Bold
              ),
            color = themeColors.heroTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      val fuelSoldBlock: @Composable (Modifier) -> Unit = { colModifier ->
        Column(modifier = colModifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
          ) {
            Box(
              modifier =
                Modifier.size(30.dp)
                  .clip(RoundedCornerShape(9.dp))
                  .background(themeColors.dieselAccent.copy(alpha = 0.22f)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Default.LocalGasStation,
                contentDescription = null,
                tint = themeColors.dieselAccent,
                modifier = Modifier.size(16.dp),
              )
            }
            Text(
              text = "Fuel Sold",
              style = MaterialTheme.typography.labelLarge,
              color = themeColors.heroTextSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Text(
            text = FormatUtils.formatLitres(summary.todayTotalLitresSold),
            style =
              MaterialTheme.typography.headlineSmall.merge(NumericFigureStyle).copy(
                fontWeight = FontWeight.Bold
              ),
            color = themeColors.heroTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      if (stackColumns) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
          totalSalesBlock(Modifier.fillMaxWidth())
          Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(themeColors.divider))
          fuelSoldBlock(Modifier.fillMaxWidth())
        }
      } else {
        Row(
          modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          totalSalesBlock(Modifier.weight(1.35f))
          Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(themeColors.divider))
          fuelSoldBlock(Modifier.weight(1f))
        }
      }
    }
  }
}

@Composable
private fun LowStockAlertBanner(
  alerts: List<String>,
  showRefillAction: Boolean = true,
  onRefillClick: () -> Unit,
) {
  val themeColors = FuelDeskTheme.colors
  ModernCard(
    cornerRadius = 18.dp,
    containerColor = themeColors.errorSoft,
    borderColor = themeColors.errorAccent.copy(alpha = 0.5f),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier =
          Modifier.size(40.dp)
            .clip(CircleShape)
            .background(themeColors.errorAccent.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Default.WarningAmber,
          contentDescription = "Low fuel stock alert",
          tint = themeColors.errorAccent,
        )
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = "Low Fuel Stock Alert",
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          color = themeColors.errorAccent,
        )
        Text(
          text = alerts.joinToString("  •  "),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
      if (showRefillAction) {
        Button(
          onClick = onRefillClick,
          shape = RoundedCornerShape(12.dp),
          colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert),
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
          modifier = Modifier.heightIn(min = 44.dp),
        ) {
          Text("Refill", style = MaterialTheme.typography.labelMedium, color = Color.White, maxLines = 1)
        }
      }
    }
  }
}

@Composable
private fun QuickAccessTile(
  label: String,
  icon: ImageVector,
  accent: Color,
  isFilledBadge: Boolean,
  onClick: () -> Unit,
  tag: String,
) {
  val themeColors = FuelDeskTheme.colors
  ModernCard(
    modifier = Modifier.widthIn(min = 98.dp, max = 132.dp).testTag(tag),
    cornerRadius = 18.dp,
    borderColor =
      if (isFilledBadge) accent.copy(alpha = 0.5f)
      else themeColors.cardBorder,
    onClick = onClick,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
      Box(
        modifier =
          Modifier.size(42.dp)
            .clip(CircleShape)
            .background(if (isFilledBadge) accent else accent.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = label,
          tint = if (isFilledBadge) Color.White else accent,
          modifier = Modifier.size(22.dp),
        )
      }
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun CompactSaleRow(
  sale: FuelSaleEntity,
  currencySymbol: String,
  onClick: (() -> Unit)?,
) {
  val themeColors = FuelDeskTheme.colors
  val isPetrol = sale.fuelType == FuelType.PETROL
  val accent = if (isPetrol) themeColors.petrolAccent else themeColors.dieselAccent
  val badgeBg = if (isPetrol) themeColors.petrolSoft else themeColors.dieselSoft

  ModernCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 16.dp, onClick = onClick) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(badgeBg),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Default.LocalGasStation,
          contentDescription = null,
          tint = accent,
          modifier = Modifier.size(20.dp),
        )
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = "${sale.fuelType.displayName} • ${FormatUtils.formatLitres(sale.litresSold)}",
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = "${sale.paymentMethod.displayName} • ${DateTimeUtils.formatDateTime(sale.timestampMillis)}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Text(
        text = FormatUtils.formatCurrency(sale.totalAmount, currencySymbol),
        style = MaterialTheme.typography.titleSmall.merge(NumericFigureStyle).copy(fontWeight = FontWeight.Bold),
        color = themeColors.petrolAccent,
      )
    }
  }
}

private fun splitStationTitle(rawName: String): Pair<String, String?> {
  val clean = rawName.trim().ifEmpty { "Petrol Pump Manager" }
  val words = clean.split(Regex("\\s+")).filter { it.isNotEmpty() }
  return when {
    words.size <= 1 -> clean to "Petrol Pump"
    words.size == 2 -> words[0] to words[1]
    else -> words.dropLast(2).joinToString(" ") to words.takeLast(2).joinToString(" ")
  }
}

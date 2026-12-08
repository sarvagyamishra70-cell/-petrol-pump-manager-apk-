package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AppSettingsEntity
import com.example.data.model.MemberPermissions
import com.example.data.model.PumpRole
import com.example.ui.components.BindBottomBarLazyListState
import com.example.ui.components.FuelDeskBackdrop
import com.example.ui.components.ModernBrandedHeader
import com.example.ui.components.ModernCard
import com.example.ui.theme.CreditAmber
import com.example.ui.theme.FuelDeskTheme
import com.example.util.FormatUtils

@Composable
fun MoreScreen(
  settings: AppSettingsEntity,
  activeEmployeeCount: Int,
  totalEmployeeCount: Int,
  savedClosingsCount: Int,
  onOpenDailyClosing: () -> Unit,
  onOpenReports: () -> Unit,
  onOpenProfitCalculator: () -> Unit,
  onOpenEmployees: () -> Unit,
  onOpenTankConfig: () -> Unit,
  onOpenSettings: () -> Unit,
  pendingCreditCount: Int = 0,
  pendingCreditAmount: Double = 0.0,
  onOpenCreditManagement: () -> Unit = {},
  effectivePermissions: MemberPermissions = MemberPermissions.allEnabled(),
  memberRole: PumpRole? = null,
  isWorkspaceLinked: Boolean = false,
  memberCount: Int = 0,
  pendingAccessRequestsCount: Int = 0,
  onOpenAccountManagement: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val themeColors = FuelDeskTheme.colors

  val listState = rememberLazyListState()
  BindBottomBarLazyListState(listState)

  FuelDeskBackdrop(modifier = modifier) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
      LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().widthIn(max = 780.dp).testTag("more_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        item {
          ModernBrandedHeader(
            primaryTitle = "Operations",
            accentTitle = "& Tools",
            subtitleContent = {
              val roleLabel = memberRole?.let { " • ${it.displayName}" }.orEmpty()
              Text(
                text = "${settings.stationName.ifBlank { "My Petrol Pump" }}$roleLabel • Theme: ${settings.themeMode.displayName}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            },
          )
        }

        if (isWorkspaceLinked && onOpenAccountManagement != null) {
          item {
            val subtitleText =
              if (memberRole == PumpRole.OWNER) {
                val requestPart =
                  if (pendingAccessRequestsCount > 0) {
                    " • $pendingAccessRequestsCount join request${if (pendingAccessRequestsCount == 1) "" else "s"}"
                  } else {
                    ""
                  }
                "Members ($memberCount), QR code joining & permissions$requestPart"
              } else {
                "View station members, pump ID, switch pump & your permissions"
              }
            MoreMenuCard(
              title = "Account Management",
              subtitle = subtitleText,
              icon = Icons.Default.ManageAccounts,
              accent = themeColors.petrolAccent,
              badgeBg = themeColors.petrolSoft,
              onClick = onOpenAccountManagement,
              tag = "more_account_management",
            )
          }
        }

        if (effectivePermissions.canManageCredit) {
          item {
            MoreMenuCard(
              title = "Credit Management",
              subtitle =
                if (pendingCreditCount > 0) {
                  "$pendingCreditCount pending accounts • ${FormatUtils.formatCurrency(pendingCreditAmount, settings.currencySymbol)} remaining"
                } else {
                  "Track customer credits, partial payments, WhatsApp reminders & reports"
                },
              icon = Icons.Default.AccountBalanceWallet,
              accent = CreditAmber,
              badgeBg = CreditAmber.copy(alpha = 0.14f),
              onClick = onOpenCreditManagement,
              tag = "more_credit_management",
            )
          }
        }

        if (effectivePermissions.canViewReports) {
          item {
            MoreMenuCard(
              title = "Daily Closing",
              subtitle =
                "Opening/closing stock, payment totals & shift reconciliation ($savedClosingsCount saved)",
              icon = Icons.Default.FactCheck,
              accent = themeColors.successAccent,
              badgeBg = themeColors.successSoft,
              onClick = onOpenDailyClosing,
              tag = "more_daily_closing",
            )
          }

          item {
            MoreMenuCard(
              title = "Reports & Exports",
              subtitle = "Daily, weekly, monthly & custom range reports with PDF & CSV export",
              icon = Icons.Default.Assessment,
              accent = themeColors.dieselAccent,
              badgeBg = themeColors.dieselSoft,
              onClick = onOpenReports,
              tag = "more_reports",
            )
          }
        }

        if (effectivePermissions.canViewProfit) {
          item {
            MoreMenuCard(
              title = "Fuel Earnings & Profit",
              subtitle = "Dealer margins per litre, estimated net earnings & Excel / PDF export",
              icon = Icons.Default.Calculate,
              accent = themeColors.petrolAccent,
              badgeBg = themeColors.petrolSoft,
              onClick = onOpenProfitCalculator,
              tag = "more_profit_calculator",
            )
          }
        }

        if (effectivePermissions.canManageEmployees) {
          item {
            MoreMenuCard(
              title = "Employees & Staff",
              subtitle = "$activeEmployeeCount active of $totalEmployeeCount total staff members",
              icon = Icons.Default.Badge,
              accent = themeColors.petrolAccent,
              badgeBg = themeColors.petrolSoft,
              onClick = onOpenEmployees,
              tag = "more_employees",
            )
          }
        }

        if (effectivePermissions.canManageSettings) {
          item {
            MoreMenuCard(
              title = "Tank & Stock Configuration",
              subtitle = "Opening tank stock, capacities, low-stock alerts & default fuel rates",
              icon = Icons.Default.Tune,
              accent = themeColors.petrolAccent,
              badgeBg = themeColors.petrolSoft,
              onClick = onOpenTankConfig,
              tag = "more_tank_config",
            )
          }
        }

        item {
          MoreMenuCard(
            title = "Settings & Backup",
            subtitle =
              if (effectivePermissions.canManageSettings) {
                "Station name, Light/Dark theme, local backup & data reset"
              } else {
                "Appearance theme, Google account & petrol pump workspace"
              },
            icon = Icons.Default.Settings,
            accent = themeColors.dieselAccent,
            badgeBg = themeColors.dieselSoft,
            onClick = onOpenSettings,
            tag = "more_settings",
          )
        }

        item {
          Spacer(modifier = Modifier.height(6.dp))
          ModernCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 18.dp,
            containerColor = themeColors.successSoft.copy(alpha = 0.72f),
            borderColor = themeColors.successAccent.copy(alpha = 0.35f),
          ) {
            Row(
              modifier = Modifier.padding(16.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Box(
                modifier =
                  Modifier.size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(themeColors.successAccent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Default.OfflinePin,
                  contentDescription = null,
                  tint = themeColors.successAccent,
                )
              }
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = "100% Offline Local System",
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text =
                    "All fuel stock, sales, expenses, staff records, and reports stay stored locally on this device with zero internet dependency.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun MoreMenuCard(
  title: String,
  subtitle: String,
  icon: ImageVector,
  accent: Color,
  badgeBg: Color,
  onClick: () -> Unit,
  tag: String,
) {
  ModernCard(
    modifier = Modifier.fillMaxWidth().testTag(tag),
    cornerRadius = 20.dp,
    onClick = onClick,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Box(
        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(badgeBg),
        contentAlignment = Alignment.Center,
      ) {
        Icon(imageVector = icon, contentDescription = null, tint = accent)
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Icon(
        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = "Open $title",
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

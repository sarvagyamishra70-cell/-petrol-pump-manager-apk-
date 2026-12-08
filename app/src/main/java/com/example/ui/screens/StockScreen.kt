package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.FuelDeliveryEntity
import com.example.data.model.FuelType
import com.example.data.model.StockAdjustmentEntity
import com.example.data.model.TankSummary
import com.example.ui.components.AddEditDeliverySheet
import com.example.ui.components.BindBottomBarLazyListState
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.FuelDeskBackdrop
import com.example.ui.components.GradientActionButton
import com.example.ui.components.ManualStockUpdateDialog
import com.example.ui.components.ModernBrandedHeader
import com.example.ui.components.ModernCard
import com.example.ui.components.ModernSectionHeader
import com.example.ui.components.TankGaugeCard
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.DieselBlue
import com.example.ui.theme.FuelDeskTheme
import com.example.ui.theme.NumericFigureStyle
import com.example.ui.theme.WarningAmber
import com.example.util.DateTimeUtils
import com.example.util.FormatUtils

@Composable
fun StockScreen(
  tankSummaries: Map<FuelType, TankSummary>,
  deliveries: List<FuelDeliveryEntity>,
  adjustments: List<StockAdjustmentEntity>,
  currencySymbol: String,
  onSaveDelivery: (Long?, FuelType, Double, Double, Long, String) -> Unit,
  onDeleteDelivery: (FuelDeliveryEntity) -> Unit,
  onUpdateManualStock: (FuelType, Double, String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val themeColors = FuelDeskTheme.colors
  var showDeliverySheet by remember { mutableStateOf(false) }
  var editingDelivery by remember { mutableStateOf<FuelDeliveryEntity?>(null) }
  var deletingDelivery by remember { mutableStateOf<FuelDeliveryEntity?>(null) }
  var adjustingTank by remember { mutableStateOf<TankSummary?>(null) }

  val petrolTank = tankSummaries[FuelType.PETROL]
  val dieselTank = tankSummaries[FuelType.DIESEL]

  val listState = rememberLazyListState()
  BindBottomBarLazyListState(listState)

  FuelDeskBackdrop(modifier = modifier) {
    Scaffold(
      containerColor = Color.Transparent,
      floatingActionButton = {
        FloatingActionButton(
          onClick = {
            editingDelivery = null
            showDeliverySheet = true
          },
          shape = CircleShape,
          containerColor = DieselBlue,
          contentColor = Color.White,
          modifier = Modifier.testTag("add_delivery_fab"),
        ) {
          Icon(Icons.Default.Add, contentDescription = "Record Fuel Delivery")
        }
      },
    ) { innerPadding ->
      Box(
        modifier = Modifier.fillMaxSize().padding(innerPadding),
        contentAlignment = Alignment.TopCenter,
      ) {
        LazyColumn(
          state = listState,
          modifier = Modifier.fillMaxSize().widthIn(max = 780.dp),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          // Branded Fuel Tank Management Header + Refill Stock CTA
          item {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
              ModernBrandedHeader(
                primaryTitle = "Fuel Tank",
                accentTitle = "Management",
              )
              GradientActionButton(
                text = "Refill Stock",
                icon = Icons.Default.LocalShipping,
                gradientColors = listOf(themeColors.dieselCtaStart, themeColors.dieselCtaEnd),
                borderColor = themeColors.heroBorder.copy(alpha = 0.7f),
                onClick = {
                  editingDelivery = null
                  showDeliverySheet = true
                },
                modifier = Modifier.fillMaxWidth(),
              )
            }
          }

          if (petrolTank != null) {
            item {
              DetailedTankCard(
                tank = petrolTank,
                onManualUpdate = { adjustingTank = petrolTank },
              )
            }
          }

          if (dieselTank != null) {
            item {
              DetailedTankCard(
                tank = dieselTank,
                onManualUpdate = { adjustingTank = dieselTank },
              )
            }
          }

          // Delivery History Header
          item {
            ModernSectionHeader(
              title = "Delivery / Refill History (${deliveries.size})",
              icon = Icons.Default.LocalShipping,
              iconTint = themeColors.dieselAccent,
            )
          }

          if (deliveries.isEmpty()) {
            item {
              EmptyStateView(
                icon = Icons.Default.LocalShipping,
                title = "No fuel deliveries recorded",
                subtitle =
                  "Log tanker refills to automatically increase Petrol or Diesel tank stock.",
                actionLabel = "Record Delivery",
                onAction = {
                  editingDelivery = null
                  showDeliverySheet = true
                },
              )
            }
          } else {
            items(deliveries, key = { it.id }) { delivery ->
              DeliveryHistoryCard(
                delivery = delivery,
                currencySymbol = currencySymbol,
                onEdit = {
                  editingDelivery = delivery
                  showDeliverySheet = true
                },
                onDelete = { deletingDelivery = delivery },
              )
            }
          }

          if (adjustments.isNotEmpty()) {
            item {
              ModernSectionHeader(
                title = "Manual Stock Readings",
                icon = Icons.Default.History,
                iconTint = themeColors.petrolAccent,
              )
            }
            items(adjustments.take(10), key = { "adj_${it.id}" }) { adj ->
              ModernCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 16.dp) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(14.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Box(
                    modifier =
                      Modifier.size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(themeColors.pillFill),
                    contentAlignment = Alignment.Center,
                  ) {
                    Icon(
                      imageVector = Icons.Default.History,
                      contentDescription = null,
                      tint = themeColors.dieselAccent,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                  Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                      text =
                        "${adj.fuelType.displayName}: ${FormatUtils.formatLitres(adj.previousStockLitres)} → ${FormatUtils.formatLitres(adj.newStockLitres)}",
                      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                      text = "${adj.reason} • ${DateTimeUtils.formatDateTime(adj.timestampMillis)}",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  val sign = if (adj.deltaLitres >= 0) "+" else ""
                  Text(
                    text = "$sign${FormatUtils.formatLitres(adj.deltaLitres)}",
                    style = MaterialTheme.typography.labelLarge.merge(NumericFigureStyle),
                    color = if (adj.deltaLitres >= 0) themeColors.successAccent else themeColors.errorAccent,
                  )
                }
              }
            }
          }

          item { Spacer(modifier = Modifier.height(76.dp)) }
        }
      }
    }
  }

  if (showDeliverySheet) {
    AddEditDeliverySheet(
      existingDelivery = editingDelivery,
      currencySymbol = currencySymbol,
      onSave = { fuel, litres, purchase, ts, note ->
        onSaveDelivery(editingDelivery?.id, fuel, litres, purchase, ts, note)
      },
      onDismiss = {
        showDeliverySheet = false
        editingDelivery = null
      },
    )
  }

  if (adjustingTank != null) {
    val targetTank = adjustingTank!!
    ManualStockUpdateDialog(
      tank = targetTank,
      onConfirm = { newStock, reason -> onUpdateManualStock(targetTank.fuelType, newStock, reason) },
      onDismiss = { adjustingTank = null },
    )
  }

  if (deletingDelivery != null) {
    val target = deletingDelivery!!
    ConfirmDeleteDialog(
      title = "Delete Fuel Delivery?",
      message =
        "Removing this delivery will deduct ${FormatUtils.formatLitres(target.litresReceived)} from ${target.fuelType.displayName} tank stock.",
      onConfirm = {
        onDeleteDelivery(target)
        deletingDelivery = null
      },
      onDismiss = { deletingDelivery = null },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailedTankCard(
  tank: TankSummary,
  onManualUpdate: () -> Unit,
) {
  val themeColors = FuelDeskTheme.colors
  val isPetrol = tank.fuelType == FuelType.PETROL
  val accent = if (isPetrol) themeColors.petrolAccent else themeColors.dieselAccent

  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    TankGaugeCard(tank = tank)

    ModernCard(
      modifier = Modifier.fillMaxWidth(),
      cornerRadius = 18.dp,
      borderColor = accent.copy(alpha = if (themeColors.isDark) 0.42f else 0.25f),
    ) {
      Column(
        modifier = Modifier.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          StockStatCell(
            icon = Icons.Default.LocalGasStation,
            iconTint = themeColors.dieselAccent,
            label = "Current Stock",
            value = FormatUtils.formatLitres(tank.currentStockLitres),
            modifier =
              Modifier.weight(1.15f).testTag("tank_current_stock_${tank.fuelType.name.lowercase()}"),
          )
          Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(themeColors.divider))
          StockStatCell(
            icon = Icons.Default.ArrowDownward,
            iconTint = themeColors.successAccent,
            label = "Received",
            value = "+${FormatUtils.formatLitres(tank.totalReceivedLitres)}",
            modifier =
              Modifier.weight(1f).testTag("tank_received_${tank.fuelType.name.lowercase()}"),
          )
          Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(themeColors.divider))
          StockStatCell(
            icon = Icons.Default.ArrowUpward,
            iconTint = themeColors.petrolAccent,
            label = "Sold",
            value = "-${FormatUtils.formatLitres(tank.totalSoldLitres)}",
            modifier = Modifier.weight(0.95f).testTag("tank_sold_${tank.fuelType.name.lowercase()}"),
          )
        }

        if (kotlin.math.abs(tank.totalAdjustedLitres) >= 0.05) {
          val adjSign = if (tank.totalAdjustedLitres >= 0.0) "+" else ""
          Text(
            text = "Reading Adjustments: $adjSign${FormatUtils.formatLitres(tank.totalAdjustedLitres)}",
            style = MaterialTheme.typography.bodySmall,
            color =
              if (tank.totalAdjustedLitres >= 0.0) themeColors.successAccent
              else themeColors.errorAccent,
            modifier = Modifier.testTag("tank_adjustments_${tank.fuelType.name.lowercase()}"),
          )
        }

        HorizontalDivider(color = themeColors.divider)

        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            modifier = Modifier.align(Alignment.CenterVertically).padding(end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Box(
              modifier =
                Modifier.size(34.dp)
                  .clip(RoundedCornerShape(10.dp))
                  .background(themeColors.warningSoft),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Default.WarningAmber,
                contentDescription = null,
                tint = WarningAmber,
                modifier = Modifier.size(18.dp),
              )
            }
            Column {
              Text(
                text = "Today's Opening: ${FormatUtils.formatLitres(tank.openingStockToday)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = "Alert Limit: ${FormatUtils.formatLitres(tank.lowStockLimitLitres)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = "Remaining: ${FormatUtils.formatLitres(tank.remainingLitres)}",
                style = MaterialTheme.typography.titleSmall.merge(NumericFigureStyle).copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }

          OutlinedButton(
            onClick = onManualUpdate,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.2.dp, themeColors.dieselAccent.copy(alpha = 0.7f)),
            colors =
              ButtonDefaults.outlinedButtonColors(
                containerColor = themeColors.dieselSoft.copy(alpha = 0.5f),
                contentColor = MaterialTheme.colorScheme.onSurface,
              ),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            modifier =
              Modifier.align(Alignment.CenterVertically)
                .heightIn(min = 48.dp)
                .testTag("manual_update_${tank.fuelType.name.lowercase()}"),
          ) {
            Icon(
              imageVector = Icons.Default.Tune,
              contentDescription = null,
              tint = themeColors.dieselAccent,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Update Reading", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
      }
    }
  }
}

@Composable
private fun StockStatCell(
  icon: ImageVector,
  iconTint: Color,
  label: String,
  value: String,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.semantics(mergeDescendants = true) {},
    verticalArrangement = Arrangement.spacedBy(3.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = iconTint,
        modifier = Modifier.size(13.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Text(
      text = value,
      style = MaterialTheme.typography.titleSmall.merge(NumericFigureStyle).copy(fontWeight = FontWeight.Bold),
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun DeliveryHistoryCard(
  delivery: FuelDeliveryEntity,
  currencySymbol: String,
  onEdit: () -> Unit,
  onDelete: () -> Unit,
) {
  val themeColors = FuelDeskTheme.colors
  val isPetrol = delivery.fuelType == FuelType.PETROL
  val accent = if (isPetrol) themeColors.petrolAccent else themeColors.dieselAccent
  val badgeBg = if (isPetrol) themeColors.petrolSoft else themeColors.dieselSoft

  ModernCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 18.dp) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(badgeBg),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Default.LocalShipping,
          contentDescription = null,
          tint = accent,
        )
      }

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
          text =
            "${delivery.fuelType.displayName} • +${FormatUtils.formatLitres(delivery.litresReceived)}",
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = DateTimeUtils.formatDateTime(delivery.timestampMillis),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (delivery.note.isNotBlank()) {
          Text(
            text = delivery.note,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Column(horizontalAlignment = Alignment.End) {
        Text(
          text = FormatUtils.formatCurrency(delivery.purchaseAmount, currencySymbol),
          style = MaterialTheme.typography.titleMedium.merge(NumericFigureStyle).copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onSurface,
        )
        Row {
          IconButton(onClick = onEdit, modifier = Modifier.size(44.dp)) {
            Icon(
              imageVector = Icons.Default.Edit,
              contentDescription = "Edit Delivery",
              modifier = Modifier.size(18.dp),
              tint = themeColors.dieselAccent,
            )
          }
          IconButton(onClick = onDelete, modifier = Modifier.size(44.dp)) {
            Icon(
              imageVector = Icons.Default.DeleteOutline,
              contentDescription = "Delete Delivery",
              modifier = Modifier.size(18.dp),
              tint = CrimsonAlert,
            )
          }
        }
      }
    }
  }
}

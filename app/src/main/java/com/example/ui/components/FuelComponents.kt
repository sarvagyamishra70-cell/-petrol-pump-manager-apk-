package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.FuelType
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentSummary
import com.example.data.model.TankSummary
import com.example.ui.theme.CardTeal
import com.example.ui.theme.CreditAmber
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.DieselBlue
import com.example.ui.theme.DieselBlueLight
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.FuelDeskTheme
import com.example.ui.theme.NumericFigureStyle
import com.example.ui.theme.PetrolOrange
import com.example.ui.theme.PetrolOrangeDeep
import com.example.ui.theme.UpiViolet
import com.example.util.DateTimeUtils
import com.example.util.FormatUtils

fun fuelAccentColor(fuelType: FuelType): Color =
  if (fuelType == FuelType.PETROL) PetrolOrange else DieselBlue

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TankGaugeCard(
  tank: TankSummary,
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null,
) {
  val themeColors = FuelDeskTheme.colors
  val isPetrol = tank.fuelType == FuelType.PETROL
  val accent = if (isPetrol) themeColors.petrolAccent else themeColors.dieselAccent
  val ctaStart = if (isPetrol) themeColors.petrolCtaStart else themeColors.dieselCtaStart
  val ctaEnd = if (isPetrol) themeColors.petrolCtaEnd else themeColors.dieselCtaEnd
  val tileBg = if (isPetrol) themeColors.petrolSoft else themeColors.dieselSoft

  val animatedFraction by
    animateFloatAsState(
      targetValue = tank.stockPercentage,
      animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
      label = "tank_level_${tank.fuelType.name}",
    )

  ModernCard(
    modifier = modifier.fillMaxWidth(),
    cornerRadius = 22.dp,
    borderColor =
      if (tank.isLowStock) CrimsonAlert.copy(alpha = 0.65f)
      else accent.copy(alpha = if (themeColors.isDark) 0.45f else 0.28f),
    borderWidth = if (tank.isLowStock) 1.5.dp else 1.dp,
    onClick = onClick,
  ) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .drawBehind {
            if (size.width <= 0f || size.height <= 0f) return@drawBehind
            // Subtle top-right diagonal highlight matching Fuel Tank Management mockup
            val cornerPath =
              Path().apply {
                moveTo(size.width * 0.68f, 0f)
                lineTo(size.width, 0f)
                lineTo(size.width, size.height * 0.62f)
                close()
              }
            drawPath(
              path = cornerPath,
              color = accent.copy(alpha = if (themeColors.isDark) 0.12f else 0.06f),
            )
          }
          .padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Visual Fuel Gauge Tile matching the reference nozzle + wave fill percentage
      val effectiveFill = animatedFraction.coerceIn(0.24f, 0.92f)
      Box(
        modifier =
          Modifier.width(86.dp)
            .height(98.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(tileBg)
            .drawBehind {
              if (size.width <= 0f || size.height <= 0f) return@drawBehind
              val waveTop = size.height * (1f - effectiveFill * 0.56f)
              val wavePath =
                Path().apply {
                  moveTo(0f, waveTop + 6.dp.toPx())
                  quadraticTo(
                    size.width * 0.45f,
                    waveTop - 10.dp.toPx(),
                    size.width,
                    waveTop + 2.dp.toPx(),
                  )
                  lineTo(size.width, size.height)
                  lineTo(0f, size.height)
                  close()
                }
              drawPath(
                path = wavePath,
                brush =
                  Brush.verticalGradient(
                    colors =
                      if (tank.isLowStock) listOf(CrimsonAlert, Color(0xFFB91C1C))
                      else listOf(ctaStart, ctaEnd)
                  ),
              )
            },
      ) {
        Icon(
          imageVector = Icons.Default.LocalGasStation,
          contentDescription = null,
          tint = if (tank.isLowStock) CrimsonAlert else accent,
          modifier = Modifier.align(Alignment.TopCenter).padding(top = 14.dp).size(34.dp),
        )
        Text(
          text = FormatUtils.formatPercent(tank.stockPercentage),
          style =
            MaterialTheme.typography.titleMedium.merge(NumericFigureStyle).copy(
              fontWeight = FontWeight.Bold
            ),
          color = Color.White,
          maxLines = 1,
          softWrap = false,
          modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
        )
      }

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
          ) {
            Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(accent))
            Text(
              text = tank.fuelType.displayName,
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onSurface,
            )
          }

          if (tank.isLowStock) {
            Surface(
              color = themeColors.errorSoft,
              shape = RoundedCornerShape(8.dp),
              border = BorderStroke(1.dp, themeColors.errorAccent.copy(alpha = 0.4f)),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(
                  imageVector = Icons.Default.WarningAmber,
                  contentDescription = "Low stock warning",
                  tint = themeColors.errorAccent,
                  modifier = Modifier.size(13.dp),
                )
                Text(
                  text = "Low Stock",
                  style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                  color = themeColors.errorAccent,
                  maxLines = 1,
                )
              }
            }
          }
        }

        Text(
          text = FormatUtils.formatLitres(tank.currentStockLitres),
          style =
            MaterialTheme.typography.headlineMedium.merge(NumericFigureStyle).copy(
              fontWeight = FontWeight.Bold,
              color =
                if (tank.isLowStock) themeColors.errorAccent
                else MaterialTheme.colorScheme.onSurface,
            ),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )

        // Smooth horizontal level bar
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .height(8.dp)
              .clip(RoundedCornerShape(4.dp))
              .background(themeColors.pillFill)
        ) {
          Box(
            modifier =
              Modifier.fillMaxWidth(animatedFraction.coerceIn(0f, 1f))
                .fillMaxHeight()
                .clip(RoundedCornerShape(4.dp))
                .background(
                  Brush.horizontalGradient(
                    colors =
                      if (tank.isLowStock) listOf(CrimsonAlert, Color(0xFFB91C1C))
                      else listOf(ctaStart, ctaEnd)
                  )
                )
          )
        }

        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(
              imageVector = Icons.Default.LocalGasStation,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(13.dp),
            )
            Text(
              text = "Cap: ${FormatUtils.formatLitres(tank.capacityLitres)}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(
              imageVector = Icons.Default.CalendarToday,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(12.dp),
            )
            Text(
              text = "Sold today: ${FormatUtils.formatLitres(tank.soldToday)}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

@Composable
fun KpiMetricCard(
  title: String,
  value: String,
  subtitle: String,
  icon: ImageVector,
  accentColor: Color,
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null,
) {
  val themeColors = FuelDeskTheme.colors
  ModernCard(
    modifier = modifier,
    cornerRadius = 18.dp,
    borderColor = accentColor.copy(alpha = if (themeColors.isDark) 0.35f else 0.22f),
    onClick = onClick,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .drawBehind {
            if (size.width <= 0f || size.height <= 0f) return@drawBehind
            // Subtle colored bottom curve accent matching Today's Overview reference cards
            val wavePath =
              Path().apply {
                moveTo(0f, size.height)
                lineTo(size.width * 0.22f, size.height)
                quadraticTo(
                  size.width * 0.65f,
                  size.height * 0.66f,
                  size.width,
                  size.height * 0.84f,
                )
                lineTo(size.width, size.height)
                close()
              }
            drawPath(
              path = wavePath,
              color = accentColor.copy(alpha = if (themeColors.isDark) 0.22f else 0.10f),
            )
          }
          .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f).padding(end = 6.dp),
        )
        Box(
          modifier =
            Modifier.size(34.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(accentColor.copy(alpha = if (themeColors.isDark) 0.18f else 0.12f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(18.dp),
          )
        }
      }

      Text(
        text = value,
        style = MaterialTheme.typography.titleLarge.merge(NumericFigureStyle).copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )

      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun PaymentMixCard(
  paymentSummary: PaymentSummary,
  currencySymbol: String,
  title: String = "Payment Methods",
  onCreditClick: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val themeColors = FuelDeskTheme.colors
  val total = paymentSummary.totalAmount
  val items =
    listOf(
      Triple("Cash", paymentSummary.cashAmount, EmeraldSuccess),
      Triple("UPI", paymentSummary.upiAmount, UpiViolet),
      Triple("Card", paymentSummary.cardAmount, CardTeal),
      Triple("Credit", paymentSummary.creditAmount, CreditAmber),
    )

  ModernCard(modifier = modifier.fillMaxWidth(), cornerRadius = 20.dp) {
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
          text = title,
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        Surface(
          color = themeColors.dieselSoft,
          shape = RoundedCornerShape(10.dp),
        ) {
          Text(
            text = FormatUtils.formatCurrency(total, currencySymbol),
            style = MaterialTheme.typography.titleSmall.merge(NumericFigureStyle),
            color = themeColors.dieselAccent,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }

      // Segmented visual bar
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .height(10.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(themeColors.pillFill)
      ) {
        if (total > 0.0 && total.isFinite()) {
          Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
            items.forEach { (_, amount, color) ->
              val weight = if (amount.isFinite() && amount > 0.0) (amount / total).toFloat() else 0f
              if (weight > 0.005f) {
                Box(modifier = Modifier.weight(weight).fillMaxHeight().background(color))
              }
            }
          }
        }
      }

      BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val columns = if (maxWidth < 460.dp) 2 else 4
        val rows = items.chunked(columns)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          rows.forEach { rowItems ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              rowItems.forEach { (label, amount, color) ->
                val isCreditTile = label == "Credit" && onCreditClick != null
                val tileModifier =
                  if (isCreditTile) {
                    Modifier.weight(1f)
                      .clip(RoundedCornerShape(12.dp))
                      .clickable(onClick = onCreditClick!!)
                      .testTag("payment_mix_credit_button")
                  } else {
                    Modifier.weight(1f)
                  }
                Surface(
                  modifier = tileModifier,
                  shape = RoundedCornerShape(12.dp),
                  color = themeColors.pillFill.copy(alpha = if (themeColors.isDark) 0.55f else 0.7f),
                ) {
                  Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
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
                      if (isCreditTile) {
                        Text(
                          text = "Manage ›",
                          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                          color = CreditAmber,
                          maxLines = 1,
                        )
                      }
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                      text = FormatUtils.formatCurrency(amount, currencySymbol),
                      style = MaterialTheme.typography.labelLarge.merge(NumericFigureStyle),
                      color = MaterialTheme.colorScheme.onSurface,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }
              repeat(columns - rowItems.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FuelComparisonChartCard(
  petrolAmount: Double,
  dieselAmount: Double,
  expensesAmount: Double,
  currencySymbol: String,
  modifier: Modifier = Modifier,
) {
  val themeColors = FuelDeskTheme.colors
  val safePetrol = if (petrolAmount.isFinite() && petrolAmount > 0.0) petrolAmount else 0.0
  val safeDiesel = if (dieselAmount.isFinite() && dieselAmount > 0.0) dieselAmount else 0.0
  val safeExpenses = if (expensesAmount.isFinite() && expensesAmount > 0.0) expensesAmount else 0.0
  val maxVal = maxOf(safePetrol, safeDiesel, safeExpenses, 1.0)
  val petrolFrac by
    animateFloatAsState(
      targetValue = (safePetrol / maxVal).toFloat().coerceIn(0f, 1f),
      animationSpec = spring(stiffness = Spring.StiffnessLow),
      label = "chart_petrol",
    )
  val dieselFrac by
    animateFloatAsState(
      targetValue = (safeDiesel / maxVal).toFloat().coerceIn(0f, 1f),
      animationSpec = spring(stiffness = Spring.StiffnessLow),
      label = "chart_diesel",
    )
  val expenseFrac by
    animateFloatAsState(
      targetValue = (safeExpenses / maxVal).toFloat().coerceIn(0f, 1f),
      animationSpec = spring(stiffness = Spring.StiffnessLow),
      label = "chart_expense",
    )
  val trackColor = themeColors.pillFill

  ModernCard(modifier = modifier.fillMaxWidth(), cornerRadius = 20.dp) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "Today's Financial Snapshot",
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurface,
      )

      Canvas(modifier = Modifier.fillMaxWidth().height(90.dp)) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas
        val barHeight = 18.dp.toPx()
        val gap = (size.height - barHeight * 3f) / 2f
        val corner = CornerRadius(9.dp.toPx(), 9.dp.toPx())

        val bars =
          listOf(
            petrolFrac to themeColors.petrolAccent,
            dieselFrac to themeColors.dieselAccent,
            expenseFrac to themeColors.errorAccent,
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
        ChartLegendItem(
          label = "Petrol",
          value = FormatUtils.formatCurrency(petrolAmount, currencySymbol),
          color = themeColors.petrolAccent,
        )
        ChartLegendItem(
          label = "Diesel",
          value = FormatUtils.formatCurrency(dieselAmount, currencySymbol),
          color = themeColors.dieselAccent,
        )
        ChartLegendItem(
          label = "Expenses",
          value = FormatUtils.formatCurrency(expensesAmount, currencySymbol),
          color = themeColors.errorAccent,
        )
      }
    }
  }
}

@Composable
private fun ChartLegendItem(label: String, value: String, color: Color) {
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

@Composable
fun FuelTypeSegmentedSelector(
  selected: FuelType,
  onSelect: (FuelType) -> Unit,
  modifier: Modifier = Modifier,
) {
  val themeColors = FuelDeskTheme.colors
  Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    FuelType.entries.forEach { fuelType ->
      val isSelected = selected == fuelType
      val gradient =
        if (fuelType == FuelType.PETROL) listOf(themeColors.petrolCtaStart, themeColors.petrolCtaEnd)
        else listOf(themeColors.dieselCtaStart, themeColors.dieselCtaEnd)
      Surface(
        modifier =
          Modifier.weight(1f)
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable { onSelect(fuelType) }
            .testTag("fuel_selector_${fuelType.name.lowercase()}"),
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) Color.Transparent else themeColors.pillFill,
        border = if (isSelected) null else BorderStroke(1.dp, themeColors.cardBorder),
      ) {
        Box(
          modifier =
            Modifier.then(
                if (isSelected) Modifier.background(Brush.horizontalGradient(gradient))
                else Modifier
              )
              .padding(horizontal = 10.dp, vertical = 12.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = fuelType.displayName,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PaymentMethodChips(
  selected: PaymentMethod,
  onSelect: (PaymentMethod) -> Unit,
  modifier: Modifier = Modifier,
) {
  FlowRow(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    PaymentMethod.entries.forEach { method ->
      val isSelected = selected == method
      FilterChip(
        selected = isSelected,
        onClick = { onSelect(method) },
        label = { Text(method.displayName) },
        colors = modernFilterChipColors(),
        border = modernFilterChipBorder(isSelected),
        modifier = Modifier.testTag("payment_chip_${method.name.lowercase()}"),
      )
    }
  }
}

@Composable
fun EmptyStateView(
  icon: ImageVector,
  title: String,
  subtitle: String,
  actionLabel: String? = null,
  onAction: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val themeColors = FuelDeskTheme.colors
  ModernCard(modifier = modifier.fillMaxWidth(), cornerRadius = 22.dp) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(28.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier =
          Modifier.size(58.dp)
            .clip(CircleShape)
            .background(themeColors.dieselSoft),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = themeColors.dieselAccent,
          modifier = Modifier.size(28.dp),
        )
      }
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
      if (actionLabel != null && onAction != null) {
        Spacer(modifier = Modifier.height(4.dp))
        Button(
          onClick = onAction,
          shape = RoundedCornerShape(14.dp),
          colors = ButtonDefaults.buttonColors(containerColor = PetrolOrangeDeep),
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text(actionLabel)
        }
      }
    }
  }
}

@Composable
fun ConfirmDeleteDialog(
  title: String,
  message: String,
  confirmLabel: String = "Delete",
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  val themeColors = FuelDeskTheme.colors
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = themeColors.cardContainer,
    title = {
      Text(
        title,
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurface,
      )
    },
    text = {
      Text(
        message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    },
    confirmButton = {
      Button(
        onClick = onConfirm,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert),
        modifier = Modifier.testTag("confirm_delete_button"),
      ) {
        Text(confirmLabel, color = Color.White)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancel", color = themeColors.dieselAccent)
      }
    },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePickerModal(
  initialDateMillis: Long,
  onDateSelected: (Long) -> Unit,
  onDismiss: () -> Unit,
) {
  val datePickerState =
    rememberDatePickerState(
      initialSelectedDateMillis = DateTimeUtils.localMillisToUtcPickerMillis(initialDateMillis)
    )
  DatePickerDialog(
    onDismissRequest = onDismiss,
    confirmButton = {
      TextButton(
        onClick = {
          datePickerState.selectedDateMillis?.let { selectedUtc ->
            onDateSelected(DateTimeUtils.utcPickerMillisToLocalDayMillis(selectedUtc))
          }
          onDismiss()
        }
      ) {
        Text("OK")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  ) {
    DatePicker(state = datePickerState)
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimePickerModal(
  initialHour: Int,
  initialMinute: Int,
  onTimeSelected: (Int, Int) -> Unit,
  onDismiss: () -> Unit,
) {
  val timePickerState =
    rememberTimePickerState(initialHour = initialHour, initialMinute = initialMinute)
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = FuelDeskTheme.colors.cardContainer,
    title = { Text("Select Time", style = MaterialTheme.typography.titleMedium) },
    text = { TimePicker(state = timePickerState) },
    confirmButton = {
      TextButton(
        onClick = {
          onTimeSelected(timePickerState.hour, timePickerState.minute)
          onDismiss()
        }
      ) {
        Text("OK")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

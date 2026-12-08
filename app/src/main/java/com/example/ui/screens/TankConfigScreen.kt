package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.FuelType
import com.example.data.model.TankSummary
import com.example.ui.components.FuelDeskBackdrop
import com.example.ui.components.GradientActionButton
import com.example.ui.components.ModernTopAppBar
import com.example.ui.components.bringIntoViewOnFocus
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.FuelDeskTheme
import com.example.util.FormatUtils

@Composable
fun TankConfigScreen(
  tankSummaries: Map<FuelType, TankSummary>,
  currencySymbol: String,
  onSaveTankConfig: (
    petrolOpeningStock: Double,
    dieselOpeningStock: Double,
    petrolCapacity: Double,
    dieselCapacity: Double,
    petrolLowLimit: Double,
    dieselLowLimit: Double,
    petrolPricePerLitre: Double,
    dieselPricePerLitre: Double,
  ) -> Unit,
  onNotify: (String) -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val themeColors = FuelDeskTheme.colors
  val focusManager = LocalFocusManager.current

  val petrolTank = tankSummaries[FuelType.PETROL]
  val dieselTank = tankSummaries[FuelType.DIESEL]

  var petrolOpeningStock by remember(petrolTank?.baseOpeningStockLitres) {
    mutableStateOf(formatTankNumericInput(petrolTank?.baseOpeningStockLitres ?: 0.0))
  }
  var dieselOpeningStock by remember(dieselTank?.baseOpeningStockLitres) {
    mutableStateOf(formatTankNumericInput(dieselTank?.baseOpeningStockLitres ?: 0.0))
  }
  var petrolOpeningError by remember { mutableStateOf<String?>(null) }
  var dieselOpeningError by remember { mutableStateOf<String?>(null) }

  var petrolCapacity by remember(petrolTank?.capacityLitres) {
    mutableStateOf(formatTankNumericInput(petrolTank?.capacityLitres ?: 20000.0))
  }
  var dieselCapacity by remember(dieselTank?.capacityLitres) {
    mutableStateOf(formatTankNumericInput(dieselTank?.capacityLitres ?: 30000.0))
  }
  var petrolLowLimit by remember(petrolTank?.lowStockLimitLitres) {
    mutableStateOf(formatTankNumericInput(petrolTank?.lowStockLimitLitres ?: 2000.0))
  }
  var dieselLowLimit by remember(dieselTank?.lowStockLimitLitres) {
    mutableStateOf(formatTankNumericInput(dieselTank?.lowStockLimitLitres ?: 3000.0))
  }
  var petrolPrice by remember(petrolTank?.defaultPricePerLitre) {
    val p = petrolTank?.defaultPricePerLitre ?: 0.0
    mutableStateOf(if (p > 0.0) p.toString() else "")
  }
  var dieselPrice by remember(dieselTank?.defaultPricePerLitre) {
    val d = dieselTank?.defaultPricePerLitre ?: 0.0
    mutableStateOf(if (d > 0.0) d.toString() else "")
  }

  FuelDeskBackdrop(modifier = modifier.testTag("tank_config_screen_root")) {
    Scaffold(
      containerColor = Color.Transparent,
      contentWindowInsets = WindowInsets(0, 0, 0, 0),
      topBar = {
        ModernTopAppBar(
          title = "Tank & Stock Configuration",
          onNavigateBack = onNavigateBack,
        )
      },
    ) { innerPadding ->
      Box(
        modifier = Modifier.fillMaxSize().padding(innerPadding).consumeWindowInsets(innerPadding),
        contentAlignment = Alignment.TopCenter,
      ) {
        LazyColumn(
          modifier = Modifier.fillMaxSize().widthIn(max = 780.dp).testTag("tank_config_list"),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          // Opening Stock Setup
          item {
            SettingsSectionCard(
              title = "Opening Stock",
              icon = Icons.Default.Opacity,
              iconTint = themeColors.petrolAccent,
            ) {
              Text(
                text =
                  "Starting fuel quantity before recorded deliveries and sales. Daily Closing Stock automatically carries forward as the next day's Opening Stock.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )

              val parsedPetrolOpening =
                petrolOpeningStock.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
              val previewPetrolCurrent =
                (parsedPetrolOpening ?: (petrolTank?.baseOpeningStockLitres ?: 0.0)) +
                  (petrolTank?.totalReceivedLitres ?: 0.0) -
                  (petrolTank?.totalSoldLitres ?: 0.0) +
                  (petrolTank?.totalAdjustedLitres ?: 0.0)

              OutlinedTextField(
                value = petrolOpeningStock,
                onValueChange = { raw ->
                  if (raw.contains('-')) {
                    petrolOpeningError = "Opening stock cannot be negative"
                  } else {
                    petrolOpeningError = null
                    petrolOpeningStock = sanitizeNonNegativeDecimalInput(raw)
                  }
                },
                label = { Text("Petrol Opening Stock (Litres)") },
                supportingText = {
                  if (petrolOpeningError != null) {
                    Text(petrolOpeningError!!, color = CrimsonAlert)
                  } else {
                    Text(
                      "Calculated Current Stock: ${FormatUtils.formatLitres(previewPetrolCurrent)}",
                      color = themeColors.petrolAccent,
                    )
                  }
                },
                isError = petrolOpeningError != null,
                keyboardOptions =
                  KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Next,
                  ),
                keyboardActions =
                  KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier =
                  Modifier.fillMaxWidth()
                    .bringIntoViewOnFocus()
                    .testTag("settings_petrol_opening_stock"),
              )

              val parsedDieselOpening =
                dieselOpeningStock.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
              val previewDieselCurrent =
                (parsedDieselOpening ?: (dieselTank?.baseOpeningStockLitres ?: 0.0)) +
                  (dieselTank?.totalReceivedLitres ?: 0.0) -
                  (dieselTank?.totalSoldLitres ?: 0.0) +
                  (dieselTank?.totalAdjustedLitres ?: 0.0)

              OutlinedTextField(
                value = dieselOpeningStock,
                onValueChange = { raw ->
                  if (raw.contains('-')) {
                    dieselOpeningError = "Opening stock cannot be negative"
                  } else {
                    dieselOpeningError = null
                    dieselOpeningStock = sanitizeNonNegativeDecimalInput(raw)
                  }
                },
                label = { Text("Diesel Opening Stock (Litres)") },
                supportingText = {
                  if (dieselOpeningError != null) {
                    Text(dieselOpeningError!!, color = CrimsonAlert)
                  } else {
                    Text(
                      "Calculated Current Stock: ${FormatUtils.formatLitres(previewDieselCurrent)}",
                      color = themeColors.dieselAccent,
                    )
                  }
                },
                isError = dieselOpeningError != null,
                keyboardOptions =
                  KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Next,
                  ),
                keyboardActions =
                  KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier =
                  Modifier.fillMaxWidth()
                    .bringIntoViewOnFocus()
                    .testTag("settings_diesel_opening_stock"),
              )
            }
          }

          // Tank Capacities, Low-Stock Alerts & Optional Default Rate
          item {
            SettingsSectionCard(
              title = "Tank Capacities & Low-Stock Alerts",
              icon = Icons.Default.Tune,
              iconTint = themeColors.dieselAccent,
            ) {
              ResponsivePairLayout { itemModifier ->
                OutlinedTextField(
                  value = petrolCapacity,
                  onValueChange = { petrolCapacity = it },
                  label = { Text("Petrol Cap (L)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                  keyboardOptions =
                    KeyboardOptions(
                      keyboardType = KeyboardType.Decimal,
                      imeAction = ImeAction.Next,
                    ),
                  keyboardActions =
                    KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                  singleLine = true,
                  shape = RoundedCornerShape(14.dp),
                  modifier = itemModifier.bringIntoViewOnFocus().testTag("settings_petrol_cap"),
                )
                OutlinedTextField(
                  value = petrolLowLimit,
                  onValueChange = { petrolLowLimit = it },
                  label = {
                    Text("Petrol Alert (L)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                  },
                  keyboardOptions =
                    KeyboardOptions(
                      keyboardType = KeyboardType.Decimal,
                      imeAction = ImeAction.Next,
                    ),
                  keyboardActions =
                    KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                  singleLine = true,
                  shape = RoundedCornerShape(14.dp),
                  modifier = itemModifier.bringIntoViewOnFocus().testTag("settings_petrol_alert"),
                )
              }

              ResponsivePairLayout { itemModifier ->
                OutlinedTextField(
                  value = dieselCapacity,
                  onValueChange = { dieselCapacity = it },
                  label = { Text("Diesel Cap (L)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                  keyboardOptions =
                    KeyboardOptions(
                      keyboardType = KeyboardType.Decimal,
                      imeAction = ImeAction.Next,
                    ),
                  keyboardActions =
                    KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                  singleLine = true,
                  shape = RoundedCornerShape(14.dp),
                  modifier = itemModifier.bringIntoViewOnFocus().testTag("settings_diesel_cap"),
                )
                OutlinedTextField(
                  value = dieselLowLimit,
                  onValueChange = { dieselLowLimit = it },
                  label = {
                    Text("Diesel Alert (L)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                  },
                  keyboardOptions =
                    KeyboardOptions(
                      keyboardType = KeyboardType.Decimal,
                      imeAction = ImeAction.Next,
                    ),
                  keyboardActions =
                    KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                  singleLine = true,
                  shape = RoundedCornerShape(14.dp),
                  modifier = itemModifier.bringIntoViewOnFocus().testTag("settings_diesel_alert"),
                )
              }

              Text(
                text = "Optional Default Rate / Litre (auto-fills sale amount)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              ResponsivePairLayout { itemModifier ->
                OutlinedTextField(
                  value = petrolPrice,
                  onValueChange = { petrolPrice = it },
                  label = {
                    Text(
                      "Petrol Rate ($currencySymbol/L)",
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  },
                  keyboardOptions =
                    KeyboardOptions(
                      keyboardType = KeyboardType.Decimal,
                      imeAction = ImeAction.Next,
                    ),
                  keyboardActions =
                    KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                  singleLine = true,
                  shape = RoundedCornerShape(14.dp),
                  modifier = itemModifier.bringIntoViewOnFocus().testTag("settings_petrol_rate"),
                )
                OutlinedTextField(
                  value = dieselPrice,
                  onValueChange = { dieselPrice = it },
                  label = {
                    Text(
                      "Diesel Rate ($currencySymbol/L)",
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  },
                  keyboardOptions =
                    KeyboardOptions(
                      keyboardType = KeyboardType.Decimal,
                      imeAction = ImeAction.Done,
                    ),
                  keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                  singleLine = true,
                  shape = RoundedCornerShape(14.dp),
                  modifier = itemModifier.bringIntoViewOnFocus().testTag("settings_diesel_rate"),
                )
              }
            }
          }

          item {
            GradientActionButton(
              text = "Save Configuration",
              icon = Icons.Default.Save,
              gradientColors = listOf(themeColors.petrolCtaStart, themeColors.petrolCtaEnd),
              onClick = {
                val pOpenTrimmed = petrolOpeningStock.trim()
                val dOpenTrimmed = dieselOpeningStock.trim()
                val pOpen = if (pOpenTrimmed.isEmpty()) 0.0 else pOpenTrimmed.toDoubleOrNull()
                val dOpen = if (dOpenTrimmed.isEmpty()) 0.0 else dOpenTrimmed.toDoubleOrNull()
                val pCap = petrolCapacity.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
                val dCap = dieselCapacity.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
                val pLow = petrolLowLimit.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
                val dLow = dieselLowLimit.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
                val pPriceTrimmed = petrolPrice.trim()
                val dPriceTrimmed = dieselPrice.trim()
                val pPrice = if (pPriceTrimmed.isEmpty()) 0.0 else pPriceTrimmed.toDoubleOrNull()
                val dPrice = if (dPriceTrimmed.isEmpty()) 0.0 else dPriceTrimmed.toDoubleOrNull()

                when {
                  pOpen == null || !pOpen.isFinite() || pOpen < 0.0 -> {
                    petrolOpeningError = "Enter a valid non-negative Petrol opening stock"
                    onNotify("Enter valid non-negative Petrol opening stock")
                  }
                  dOpen == null || !dOpen.isFinite() || dOpen < 0.0 -> {
                    dieselOpeningError = "Enter a valid non-negative Diesel opening stock"
                    onNotify("Enter valid non-negative Diesel opening stock")
                  }
                  pCap == null || dCap == null ->
                    onNotify("Enter valid tank capacities greater than 0")
                  pLow == null || dLow == null ->
                    onNotify("Enter valid non-negative low-stock alert limits")
                  pPrice == null ||
                    !pPrice.isFinite() ||
                    pPrice < 0.0 ||
                    dPrice == null ||
                    !dPrice.isFinite() ||
                    dPrice < 0.0 -> onNotify("Enter valid non-negative fuel rates")
                  else -> {
                    petrolOpeningError = null
                    dieselOpeningError = null
                    onSaveTankConfig(pOpen, dOpen, pCap, dCap, pLow, dLow, pPrice, dPrice)
                  }
                }
              },
              showTrailingChevron = false,
              modifier = Modifier.fillMaxWidth().testTag("save_tank_config_button"),
            )
          }

          item { Spacer(modifier = Modifier.height(16.dp)) }
        }
      }
    }
  }
}

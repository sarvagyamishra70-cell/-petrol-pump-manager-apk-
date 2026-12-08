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
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.ui.components.FuelDeskBackdrop
import com.example.ui.components.GradientActionButton
import com.example.ui.components.ModernBrandedHeader
import com.example.ui.components.bringIntoViewOnFocus
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.FuelDeskTheme
import com.example.util.FormatUtils
import kotlinx.coroutines.launch

@Composable
fun FirstTimeSetupScreen(
  onCompleteSetup: (
    stationName: String,
    petrolOpeningStock: Double,
    dieselOpeningStock: Double,
    petrolCapacity: Double,
    dieselCapacity: Double,
    petrolLowLimit: Double,
    dieselLowLimit: Double,
  ) -> Unit,
  modifier: Modifier = Modifier,
  initialStationName: String = "",
) {
  val themeColors = FuelDeskTheme.colors
  val focusManager = LocalFocusManager.current
  val listState = rememberLazyListState()
  val scope = rememberCoroutineScope()

  var stationName by rememberSaveable(initialStationName) { mutableStateOf(initialStationName) }
  var petrolOpeningStock by rememberSaveable { mutableStateOf("") }
  var dieselOpeningStock by rememberSaveable { mutableStateOf("") }
  var petrolCapacity by rememberSaveable { mutableStateOf("20000") }
  var petrolLowLimit by rememberSaveable { mutableStateOf("2000") }
  var dieselCapacity by rememberSaveable { mutableStateOf("30000") }
  var dieselLowLimit by rememberSaveable { mutableStateOf("3000") }

  var stationNameError by rememberSaveable { mutableStateOf<String?>(null) }
  var petrolOpeningError by rememberSaveable { mutableStateOf<String?>(null) }
  var dieselOpeningError by rememberSaveable { mutableStateOf<String?>(null) }
  var petrolCapacityError by rememberSaveable { mutableStateOf<String?>(null) }
  var petrolLowLimitError by rememberSaveable { mutableStateOf<String?>(null) }
  var dieselCapacityError by rememberSaveable { mutableStateOf<String?>(null) }
  var dieselLowLimitError by rememberSaveable { mutableStateOf<String?>(null) }

  FuelDeskBackdrop(modifier = modifier.fillMaxSize().testTag("setup_screen_root")) {
    Scaffold(
      containerColor = Color.Transparent,
      contentWindowInsets = WindowInsets.safeDrawing,
    ) { innerPadding ->
      Box(
        modifier = Modifier.fillMaxSize().padding(innerPadding).consumeWindowInsets(innerPadding),
        contentAlignment = Alignment.TopCenter,
      ) {
        LazyColumn(
          state = listState,
          modifier = Modifier.fillMaxSize().widthIn(max = 780.dp).testTag("setup_list"),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          item {
            ModernBrandedHeader(
              primaryTitle = "First-Time Tank",
              accentTitle = "Setup",
              subtitleContent = {
                Text(
                  text =
                    "Set up your station details and opening fuel stock once to get started offline.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              },
            )
          }

          // Station Details
          item {
            SettingsSectionCard(
              title = "Station Details",
              icon = Icons.Default.LocalGasStation,
              iconTint = themeColors.petrolAccent,
            ) {
              OutlinedTextField(
                value = stationName,
                onValueChange = {
                  stationName = it
                  stationNameError = null
                },
                label = { Text("Petrol Pump Name") },
                placeholder = { Text("e.g., Highway Fuel Station") },
                supportingText =
                  stationNameError?.let { err -> { Text(err, color = CrimsonAlert) } },
                isError = stationNameError != null,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                keyboardActions =
                  KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier =
                  Modifier.fillMaxWidth()
                    .bringIntoViewOnFocus()
                    .testTag("setup_station_name"),
              )
            }
          }

          // Opening Stock
          item {
            SettingsSectionCard(
              title = "Opening Stock",
              icon = Icons.Default.Opacity,
              iconTint = themeColors.petrolAccent,
            ) {
              Text(
                text =
                  "Enter the actual fuel quantity currently available in your tanks as your starting Opening Stock. Closing Stock = Opening Stock + Total Received − Total Sold.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )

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
                placeholder = { Text("e.g., 5000") },
                supportingText =
                  petrolOpeningError?.let { err -> { Text(err, color = CrimsonAlert) } },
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
                    .testTag("setup_petrol_opening_stock"),
              )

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
                placeholder = { Text("e.g., 8000") },
                supportingText =
                  dieselOpeningError?.let { err -> { Text(err, color = CrimsonAlert) } },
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
                    .testTag("setup_diesel_opening_stock"),
              )
            }
          }

          // Tank Capacities & Low-Stock Alerts
          item {
            SettingsSectionCard(
              title = "Tank Capacities & Low-Stock Alerts",
              icon = Icons.Default.Tune,
              iconTint = themeColors.dieselAccent,
            ) {
              OutlinedTextField(
                value = petrolCapacity,
                onValueChange = { raw ->
                  if (raw.contains('-')) {
                    petrolCapacityError = "Tank capacity must be greater than 0"
                  } else {
                    petrolCapacityError = null
                    petrolCapacity = sanitizeNonNegativeDecimalInput(raw)
                  }
                },
                label = { Text("Petrol Tank Capacity (Litres)") },
                supportingText =
                  petrolCapacityError?.let { err -> { Text(err, color = CrimsonAlert) } },
                isError = petrolCapacityError != null,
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
                    .testTag("setup_petrol_capacity"),
              )

              OutlinedTextField(
                value = petrolLowLimit,
                onValueChange = { raw ->
                  if (raw.contains('-')) {
                    petrolLowLimitError = "Low-stock alert cannot be negative"
                  } else {
                    petrolLowLimitError = null
                    petrolLowLimit = sanitizeNonNegativeDecimalInput(raw)
                  }
                },
                label = { Text("Petrol Low-Stock Alert (Litres)") },
                supportingText =
                  petrolLowLimitError?.let { err -> { Text(err, color = CrimsonAlert) } },
                isError = petrolLowLimitError != null,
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
                    .testTag("setup_petrol_low_limit"),
              )

              OutlinedTextField(
                value = dieselCapacity,
                onValueChange = { raw ->
                  if (raw.contains('-')) {
                    dieselCapacityError = "Tank capacity must be greater than 0"
                  } else {
                    dieselCapacityError = null
                    dieselCapacity = sanitizeNonNegativeDecimalInput(raw)
                  }
                },
                label = { Text("Diesel Tank Capacity (Litres)") },
                supportingText =
                  dieselCapacityError?.let { err -> { Text(err, color = CrimsonAlert) } },
                isError = dieselCapacityError != null,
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
                    .testTag("setup_diesel_capacity"),
              )

              OutlinedTextField(
                value = dieselLowLimit,
                onValueChange = { raw ->
                  if (raw.contains('-')) {
                    dieselLowLimitError = "Low-stock alert cannot be negative"
                  } else {
                    dieselLowLimitError = null
                    dieselLowLimit = sanitizeNonNegativeDecimalInput(raw)
                  }
                },
                label = { Text("Diesel Low-Stock Alert (Litres)") },
                supportingText =
                  dieselLowLimitError?.let { err -> { Text(err, color = CrimsonAlert) } },
                isError = dieselLowLimitError != null,
                keyboardOptions =
                  KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Done,
                  ),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier =
                  Modifier.fillMaxWidth()
                    .bringIntoViewOnFocus()
                    .testTag("setup_diesel_low_limit"),
              )
            }
          }

          // Completion CTA
          item {
            GradientActionButton(
              text = "Complete Setup & Start Using App",
              icon = Icons.Default.CheckCircle,
              gradientColors = listOf(themeColors.petrolCtaStart, themeColors.petrolCtaEnd),
              onClick = {
                val trimmedName = stationName.trim()
                val pCap = petrolCapacity.trim().toDoubleOrNull()?.takeIf { it.isFinite() }
                val dCap = dieselCapacity.trim().toDoubleOrNull()?.takeIf { it.isFinite() }
                val pOpen = petrolOpeningStock.trim().toDoubleOrNull()?.takeIf { it.isFinite() }
                val dOpen = dieselOpeningStock.trim().toDoubleOrNull()?.takeIf { it.isFinite() }
                val pLow = petrolLowLimit.trim().toDoubleOrNull()?.takeIf { it.isFinite() }
                val dLow = dieselLowLimit.trim().toDoubleOrNull()?.takeIf { it.isFinite() }

                val errStation =
                  if (trimmedName.isEmpty()) "Please enter your petrol pump name" else null

                val errPCap =
                  when {
                    pCap == null || pCap <= 0.0 -> "Enter a valid Petrol capacity greater than 0"
                    else -> null
                  }
                val errDCap =
                  when {
                    dCap == null || dCap <= 0.0 -> "Enter a valid Diesel capacity greater than 0"
                    else -> null
                  }

                val errPOpen =
                  when {
                    pOpen == null -> "Enter Petrol opening stock in litres"
                    pOpen < 0.0 -> "Opening stock cannot be negative"
                    pCap != null && pCap > 0.0 && pOpen > pCap ->
                      "Opening stock cannot exceed tank capacity (${FormatUtils.formatLitres(pCap)})"
                    else -> null
                  }
                val errDOpen =
                  when {
                    dOpen == null -> "Enter Diesel opening stock in litres"
                    dOpen < 0.0 -> "Opening stock cannot be negative"
                    dCap != null && dCap > 0.0 && dOpen > dCap ->
                      "Opening stock cannot exceed tank capacity (${FormatUtils.formatLitres(dCap)})"
                    else -> null
                  }

                val errPLow =
                  when {
                    pLow == null -> "Enter Petrol low-stock alert limit"
                    pLow < 0.0 -> "Low-stock alert cannot be negative"
                    pCap != null && pCap > 0.0 && pLow > pCap ->
                      "Alert limit cannot exceed tank capacity (${FormatUtils.formatLitres(pCap)})"
                    else -> null
                  }
                val errDLow =
                  when {
                    dLow == null -> "Enter Diesel low-stock alert limit"
                    dLow < 0.0 -> "Low-stock alert cannot be negative"
                    dCap != null && dCap > 0.0 && dLow > dCap ->
                      "Alert limit cannot exceed tank capacity (${FormatUtils.formatLitres(dCap)})"
                    else -> null
                  }

                stationNameError = errStation
                petrolOpeningError = errPOpen
                dieselOpeningError = errDOpen
                petrolCapacityError = errPCap
                petrolLowLimitError = errPLow
                dieselCapacityError = errDCap
                dieselLowLimitError = errDLow

                val firstErrorSection =
                  when {
                    errStation != null -> 1
                    errPOpen != null || errDOpen != null -> 2
                    errPCap != null || errPLow != null || errDCap != null || errDLow != null -> 3
                    else -> null
                  }

                if (firstErrorSection != null) {
                  scope.launch { listState.animateScrollToItem(firstErrorSection) }
                } else {
                  onCompleteSetup(
                    trimmedName,
                    pOpen!!,
                    dOpen!!,
                    pCap!!,
                    dCap!!,
                    pLow!!,
                    dLow!!,
                  )
                }
              },
              showTrailingChevron = false,
              modifier = Modifier.fillMaxWidth().testTag("complete_setup_button"),
            )
          }

          item { Spacer(modifier = Modifier.height(16.dp)) }
        }
      }
    }
  }
}

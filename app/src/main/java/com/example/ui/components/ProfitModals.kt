package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.FuelMarginEntity
import com.example.data.model.OtherIncomeEntity
import com.example.ui.theme.DieselBlue
import com.example.ui.theme.FuelDeskTheme
import com.example.ui.theme.PetrolOrangeDeep
import com.example.util.DateTimeUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditMarginSheet(
  existingConfig: FuelMarginEntity?,
  initialPetrolMargin: Double,
  initialDieselMargin: Double,
  hasAnyConfiguredMargin: Boolean,
  onSave: (effectiveDateMillis: Long, petrolMargin: Double, dieselMargin: Double, note: String) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  var petrolText by remember(existingConfig) {
    mutableStateOf(
      when {
        existingConfig != null -> existingConfig.petrolMarginPerLitre.toString()
        hasAnyConfiguredMargin -> initialPetrolMargin.toString()
        else -> ""
      }
    )
  }
  var dieselText by remember(existingConfig) {
    mutableStateOf(
      when {
        existingConfig != null -> existingConfig.dieselMarginPerLitre.toString()
        hasAnyConfiguredMargin -> initialDieselMargin.toString()
        else -> ""
      }
    )
  }
  var effectiveDateMillis by remember(existingConfig) {
    mutableLongStateOf(
      existingConfig?.effectiveFromMillis ?: DateTimeUtils.startOfDayMillis(System.currentTimeMillis())
    )
  }
  var note by remember(existingConfig) { mutableStateOf(existingConfig?.note ?: "") }
  var errorText by remember { mutableStateOf<String?>(null) }
  var showDatePicker by remember { mutableStateOf(false) }

  val themeColors = FuelDeskTheme.colors
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = themeColors.cardContainer,
    contentColor = MaterialTheme.colorScheme.onSurface,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp)
          .padding(bottom = 24.dp)
          .navigationBarsPadding()
          .imePadding(),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Text(
        text = if (existingConfig == null) "Set Dealer Margin (₹/Litre)" else "Edit Margin Entry",
        style = MaterialTheme.typography.titleLarge,
      )

      Surface(
        shape = RoundedCornerShape(12.dp),
        color = themeColors.dieselSoft,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(12.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.Top,
        ) {
          Icon(
            imageVector = Icons.Default.Info,
            contentDescription = null,
            tint = themeColors.dieselAccent,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text =
              "Margin applies from the selected date forward. Historical profit reports keep older margin values and are not overwritten.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      OutlinedTextField(
        value = petrolText,
        onValueChange = {
          petrolText = it
          errorText = null
        },
        label = { Text("Petrol Dealer Margin (₹ per Litre)") },
        placeholder = { Text("Enter ₹ per litre, e.g. 3.25") },
        prefix = { Text("₹ ") },
        suffix = { Text("/ L") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("margin_petrol_input"),
      )

      OutlinedTextField(
        value = dieselText,
        onValueChange = {
          dieselText = it
          errorText = null
        },
        label = { Text("Diesel Dealer Margin (₹ per Litre)") },
        placeholder = { Text("Enter ₹ per litre, e.g. 2.15") },
        prefix = { Text("₹ ") },
        suffix = { Text("/ L") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("margin_diesel_input"),
      )

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Effective From Date", style = MaterialTheme.typography.labelLarge)
        OutlinedButton(
          onClick = { showDatePicker = true },
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("margin_effective_date_button"),
          shape = RoundedCornerShape(12.dp),
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        ) {
          Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = DateTimeUtils.formatDate(effectiveDateMillis),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      OutlinedTextField(
        value = note,
        onValueChange = { note = it },
        label = { Text("Note (Optional)") },
        placeholder = { Text("e.g. Monthly margin revision") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )

      if (errorText != null) {
        Text(
          text = errorText!!,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
        )
      }

      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(
          onClick = onDismiss,
          modifier = Modifier.weight(1f).heightIn(min = 48.dp),
          shape = RoundedCornerShape(12.dp),
        ) {
          Text("Cancel")
        }
        Button(
          onClick = {
            val pMargin = petrolText.trim().toDoubleOrNull()
            val dMargin = dieselText.trim().toDoubleOrNull()
            when {
              pMargin == null || !pMargin.isFinite() || pMargin < 0.0 ->
                errorText = "Please enter a valid Petrol margin (0 or greater)."
              dMargin == null || !dMargin.isFinite() || dMargin < 0.0 ->
                errorText = "Please enter a valid Diesel margin (0 or greater)."
              else -> {
                onSave(DateTimeUtils.startOfDayMillis(effectiveDateMillis), pMargin, dMargin, note)
                onDismiss()
              }
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = PetrolOrangeDeep),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("save_margin_button"),
          shape = RoundedCornerShape(12.dp),
        ) {
          Text("Save Margins", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }
    }
  }

  if (showDatePicker) {
    DatePickerModal(
      initialDateMillis = effectiveDateMillis,
      onDateSelected = { selected -> effectiveDateMillis = DateTimeUtils.startOfDayMillis(selected) },
      onDismiss = { showDatePicker = false },
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditOtherIncomeSheet(
  existingIncome: OtherIncomeEntity?,
  onSave: (source: String, amount: Double, dateMillis: Long, note: String) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var sourceText by remember(existingIncome) { mutableStateOf(existingIncome?.source ?: "") }
  var amountText by remember(existingIncome) {
    mutableStateOf(existingIncome?.amount?.toString() ?: "")
  }
  var dateMillis by remember(existingIncome) {
    mutableLongStateOf(existingIncome?.dateMillis ?: System.currentTimeMillis())
  }
  var note by remember(existingIncome) { mutableStateOf(existingIncome?.note ?: "") }
  var errorText by remember { mutableStateOf<String?>(null) }
  var showDatePicker by remember { mutableStateOf(false) }

  val quickSources = listOf("Lubricants & Oil", "Air / Nitrogen", "Shop Rent", "Service Bay")

  val themeColors = FuelDeskTheme.colors
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = themeColors.cardContainer,
    contentColor = MaterialTheme.colorScheme.onSurface,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp)
          .padding(bottom = 24.dp)
          .navigationBarsPadding()
          .imePadding(),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Text(
        text = if (existingIncome == null) "Add Other Income" else "Edit Other Income",
        style = MaterialTheme.typography.titleLarge,
      )

      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        quickSources.forEach { preset ->
          val selected = sourceText.equals(preset, ignoreCase = true)
          FilterChip(
            selected = selected,
            onClick = {
              sourceText = preset
              errorText = null
            },
            label = { Text(preset) },
            colors = modernFilterChipColors(),
            border = modernFilterChipBorder(selected),
          )
        }
      }

      OutlinedTextField(
        value = sourceText,
        onValueChange = {
          sourceText = it
          errorText = null
        },
        label = { Text("Income Source") },
        placeholder = { Text("e.g. Engine Oil / Air Service") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("other_income_source_input"),
      )

      OutlinedTextField(
        value = amountText,
        onValueChange = {
          amountText = it
          errorText = null
        },
        label = { Text("Amount (₹)") },
        placeholder = { Text("0") },
        prefix = { Text("₹ ") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("other_income_amount_input"),
      )

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Date", style = MaterialTheme.typography.labelLarge)
        OutlinedButton(
          onClick = { showDatePicker = true },
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
          shape = RoundedCornerShape(12.dp),
        ) {
          Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text(DateTimeUtils.formatDate(dateMillis))
        }
      }

      OutlinedTextField(
        value = note,
        onValueChange = { note = it },
        label = { Text("Note (Optional)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )

      if (errorText != null) {
        Text(
          text = errorText!!,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
        )
      }

      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(
          onClick = onDismiss,
          modifier = Modifier.weight(1f).heightIn(min = 48.dp),
          shape = RoundedCornerShape(12.dp),
        ) {
          Text("Cancel")
        }
        Button(
          onClick = {
            val cleanSource = sourceText.trim()
            val amount = amountText.trim().toDoubleOrNull()
            when {
              cleanSource.isEmpty() -> errorText = "Please enter an income source."
              amount == null || !amount.isFinite() || amount <= 0.0 ->
                errorText = "Please enter an amount greater than 0."
              else -> {
                onSave(cleanSource, amount, dateMillis, note)
                onDismiss()
              }
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = DieselBlue),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("save_other_income_button"),
          shape = RoundedCornerShape(12.dp),
        ) {
          Text("Save Income", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }
    }
  }

  if (showDatePicker) {
    DatePickerModal(
      initialDateMillis = dateMillis,
      onDateSelected = { selected ->
        val (hr, min) = DateTimeUtils.getHourAndMinute(dateMillis)
        dateMillis = DateTimeUtils.combineDateAndTime(selected, hr, min)
      },
      onDismiss = { showDatePicker = false },
    )
  }
}

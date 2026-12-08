package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.util.WorkerPhotoUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.data.model.EmployeeEntity
import com.example.data.model.EmployeeStatus
import com.example.data.model.ExpenseEntity
import com.example.data.model.FuelDeliveryEntity
import com.example.data.model.FuelSaleEntity
import com.example.data.model.FuelType
import com.example.data.model.PaymentMethod
import com.example.data.model.TankSummary
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.DieselBlue
import com.example.ui.theme.FuelDeskTheme
import com.example.ui.theme.PetrolOrangeDeep
import com.example.util.DateTimeUtils
import com.example.util.FormatUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditSaleSheet(
  existingSale: FuelSaleEntity?,
  tankSummaries: Map<FuelType, TankSummary>,
  currencySymbol: String,
  onSave: (FuelType, Double, Double, PaymentMethod, Long, String) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var fuelType by remember(existingSale) {
    mutableStateOf(existingSale?.fuelType ?: FuelType.PETROL)
  }
  var litresText by remember(existingSale) {
    mutableStateOf(existingSale?.litresSold?.toString() ?: "")
  }
  var amountText by remember(existingSale) {
    mutableStateOf(existingSale?.totalAmount?.toString() ?: "")
  }
  var paymentMethod by remember(existingSale) {
    mutableStateOf(existingSale?.paymentMethod ?: PaymentMethod.CASH)
  }
  var timestampMillis by remember(existingSale) {
    mutableLongStateOf(existingSale?.timestampMillis ?: System.currentTimeMillis())
  }
  var note by remember(existingSale) { mutableStateOf(existingSale?.note ?: "") }
  var errorText by remember { mutableStateOf<String?>(null) }
  var showDatePicker by remember { mutableStateOf(false) }
  var showTimePicker by remember { mutableStateOf(false) }

  val selectedTank = tankSummaries[fuelType]
  val defaultPrice = selectedTank?.defaultPricePerLitre ?: 0.0
  val parsedLitres = litresText.trim().toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0
  val currentStock = selectedTank?.currentStockLitres ?: 0.0
  val effectiveAvailable =
    if (existingSale != null && existingSale.fuelType == fuelType) {
      currentStock + existingSale.litresSold
    } else {
      currentStock
    }
  val exceedsStock = parsedLitres > 0.0 && parsedLitres > effectiveAvailable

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
        text = if (existingSale == null) "Record Fuel Sale" else "Edit Fuel Sale",
        style = MaterialTheme.typography.headlineSmall,
      )

      FuelTypeSegmentedSelector(
        selected = fuelType,
        onSelect = { newType ->
          fuelType = newType
          val price = tankSummaries[newType]?.defaultPricePerLitre ?: 0.0
          val l = litresText.trim().toDoubleOrNull()
          if (existingSale == null && price > 0.0 && l != null && l.isFinite() && l > 0.0) {
            amountText = String.format(java.util.Locale.US, "%.2f", l * price)
          }
        },
      )

      if (selectedTank != null) {
        Text(
          text =
            "Available ${fuelType.displayName} stock: ${FormatUtils.formatLitres(selectedTank.currentStockLitres)}" +
              if (defaultPrice > 0.0) " • Rate: ${FormatUtils.formatCurrency(defaultPrice, currencySymbol)}/L"
              else "",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val stackFields = maxWidth < 310.dp
        val litresField: @Composable (Modifier) -> Unit = { fieldModifier ->
          OutlinedTextField(
            value = litresText,
            onValueChange = { input ->
              litresText = input
              errorText = null
              val l = input.trim().toDoubleOrNull()
              if (defaultPrice > 0.0 && l != null && l.isFinite() && l > 0.0) {
                amountText = String.format(java.util.Locale.US, "%.2f", l * defaultPrice)
              }
            },
            label = { Text("Litres Sold (L)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = fieldModifier.testTag("sale_litres_input"),
          )
        }
        val amountField: @Composable (Modifier) -> Unit = { fieldModifier ->
          OutlinedTextField(
            value = amountText,
            onValueChange = {
              amountText = it
              errorText = null
            },
            label = {
              Text("Total Amount ($currencySymbol)", maxLines = 1, overflow = TextOverflow.Ellipsis)
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = fieldModifier.testTag("sale_amount_input"),
          )
        }
        if (stackFields) {
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            litresField(Modifier.fillMaxWidth())
            amountField(Modifier.fillMaxWidth())
          }
        } else {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            litresField(Modifier.weight(1f))
            amountField(Modifier.weight(1f))
          }
        }
      }

      if (exceedsStock) {
        Surface(
          color = CrimsonAlert.copy(alpha = 0.1f),
          shape = RoundedCornerShape(12.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Default.WarningAmber,
              contentDescription = null,
              tint = CrimsonAlert,
            )
            Text(
              text =
                "Entered litres exceed current tank stock (${FormatUtils.formatLitres(effectiveAvailable)}).",
              style = MaterialTheme.typography.bodySmall,
              color = CrimsonAlert,
            )
          }
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Payment Method", style = MaterialTheme.typography.labelLarge)
        PaymentMethodChips(selected = paymentMethod, onSelect = { paymentMethod = it })
      }

      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(
          onClick = { showDatePicker = true },
          modifier = Modifier.weight(1f).heightIn(min = 48.dp),
          shape = RoundedCornerShape(12.dp),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
        ) {
          Icon(
            Icons.Default.CalendarToday,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.padding(start = 6.dp))
          Text(
            DateTimeUtils.formatDate(timestampMillis),
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
          )
        }
        OutlinedButton(
          onClick = { showTimePicker = true },
          modifier = Modifier.weight(1f).heightIn(min = 48.dp),
          shape = RoundedCornerShape(12.dp),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
        ) {
          Icon(
            Icons.Default.AccessTime,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.padding(start = 6.dp))
          Text(
            DateTimeUtils.formatTime(timestampMillis),
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
          )
        }
      }

      OutlinedTextField(
        value = note,
        onValueChange = { note = it },
        label = { Text("Note (optional)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )

      if (errorText != null) {
        Text(text = errorText!!, color = CrimsonAlert, style = MaterialTheme.typography.bodySmall)
      }

      Button(
        onClick = {
          val litres = litresText.trim().toDoubleOrNull()
          val amount = amountText.trim().toDoubleOrNull()
          if (litres == null || !litres.isFinite() || litres <= 0.0) {
            errorText = "Enter valid litres sold greater than 0"
          } else if (amount == null || !amount.isFinite() || amount <= 0.0) {
            errorText = "Enter valid total amount greater than 0"
          } else {
            onSave(fuelType, litres, amount, paymentMethod, timestampMillis, note)
            onDismiss()
          }
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("save_sale_button"),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = PetrolOrangeDeep),
      ) {
        Text(if (existingSale == null) "Save Sale" else "Update Sale")
      }
    }
  }

  if (showDatePicker) {
    DatePickerModal(
      initialDateMillis = timestampMillis,
      onDateSelected = { pickedDate ->
        val (h, m) = DateTimeUtils.getHourAndMinute(timestampMillis)
        timestampMillis = DateTimeUtils.combineDateAndTime(pickedDate, h, m)
      },
      onDismiss = { showDatePicker = false },
    )
  }

  if (showTimePicker) {
    val (h, m) = DateTimeUtils.getHourAndMinute(timestampMillis)
    TimePickerModal(
      initialHour = h,
      initialMinute = m,
      onTimeSelected = { hour, minute ->
        timestampMillis = DateTimeUtils.combineDateAndTime(timestampMillis, hour, minute)
      },
      onDismiss = { showTimePicker = false },
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditDeliverySheet(
  existingDelivery: FuelDeliveryEntity?,
  currencySymbol: String,
  onSave: (FuelType, Double, Double, Long, String) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var fuelType by remember(existingDelivery) {
    mutableStateOf(existingDelivery?.fuelType ?: FuelType.PETROL)
  }
  var litresText by remember(existingDelivery) {
    mutableStateOf(existingDelivery?.litresReceived?.toString() ?: "")
  }
  var purchaseText by remember(existingDelivery) {
    mutableStateOf(existingDelivery?.purchaseAmount?.toString() ?: "")
  }
  var timestampMillis by remember(existingDelivery) {
    mutableLongStateOf(existingDelivery?.timestampMillis ?: System.currentTimeMillis())
  }
  var note by remember(existingDelivery) { mutableStateOf(existingDelivery?.note ?: "") }
  var errorText by remember { mutableStateOf<String?>(null) }
  var showDatePicker by remember { mutableStateOf(false) }
  var showTimePicker by remember { mutableStateOf(false) }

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
        text = if (existingDelivery == null) "Record Fuel Delivery / Refill" else "Edit Fuel Delivery",
        style = MaterialTheme.typography.headlineSmall,
      )

      FuelTypeSegmentedSelector(selected = fuelType, onSelect = { fuelType = it })

      BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val stackFields = maxWidth < 310.dp
        val qtyField: @Composable (Modifier) -> Unit = { fieldModifier ->
          OutlinedTextField(
            value = litresText,
            onValueChange = {
              litresText = it
              errorText = null
            },
            label = { Text("Quantity (L)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = fieldModifier.testTag("delivery_litres_input"),
          )
        }
        val purchaseField: @Composable (Modifier) -> Unit = { fieldModifier ->
          OutlinedTextField(
            value = purchaseText,
            onValueChange = {
              purchaseText = it
              errorText = null
            },
            label = {
              Text("Purchase Amt ($currencySymbol)", maxLines = 1, overflow = TextOverflow.Ellipsis)
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = fieldModifier.testTag("delivery_amount_input"),
          )
        }
        if (stackFields) {
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            qtyField(Modifier.fillMaxWidth())
            purchaseField(Modifier.fillMaxWidth())
          }
        } else {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            qtyField(Modifier.weight(1f))
            purchaseField(Modifier.weight(1f))
          }
        }
      }

      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(
          onClick = { showDatePicker = true },
          modifier = Modifier.weight(1f).heightIn(min = 48.dp),
          shape = RoundedCornerShape(12.dp),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
        ) {
          Icon(
            Icons.Default.CalendarToday,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.padding(start = 6.dp))
          Text(
            DateTimeUtils.formatDate(timestampMillis),
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
          )
        }
        OutlinedButton(
          onClick = { showTimePicker = true },
          modifier = Modifier.weight(1f).heightIn(min = 48.dp),
          shape = RoundedCornerShape(12.dp),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
        ) {
          Icon(
            Icons.Default.AccessTime,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.padding(start = 6.dp))
          Text(
            DateTimeUtils.formatTime(timestampMillis),
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
          )
        }
      }

      OutlinedTextField(
        value = note,
        onValueChange = { note = it },
        label = { Text("Tanker / Invoice Note (optional)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )

      if (errorText != null) {
        Text(text = errorText!!, color = CrimsonAlert, style = MaterialTheme.typography.bodySmall)
      }

      Button(
        onClick = {
          val litres = litresText.trim().toDoubleOrNull()
          val trimmedPurchase = purchaseText.trim()
          val purchase = if (trimmedPurchase.isEmpty()) 0.0 else trimmedPurchase.toDoubleOrNull()
          if (litres == null || !litres.isFinite() || litres <= 0.0) {
            errorText = "Enter valid litres received greater than 0"
          } else if (purchase == null || !purchase.isFinite() || purchase < 0.0) {
            errorText = "Enter a valid non-negative purchase amount"
          } else {
            onSave(fuelType, litres, purchase, timestampMillis, note)
            onDismiss()
          }
        },
        colors = ButtonDefaults.buttonColors(containerColor = DieselBlue),
        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("save_delivery_button"),
        shape = RoundedCornerShape(14.dp),
      ) {
        Text(if (existingDelivery == null) "Add to Tank Stock" else "Update Delivery")
      }
    }
  }

  if (showDatePicker) {
    DatePickerModal(
      initialDateMillis = timestampMillis,
      onDateSelected = { pickedDate ->
        val (h, m) = DateTimeUtils.getHourAndMinute(timestampMillis)
        timestampMillis = DateTimeUtils.combineDateAndTime(pickedDate, h, m)
      },
      onDismiss = { showDatePicker = false },
    )
  }

  if (showTimePicker) {
    val (h, m) = DateTimeUtils.getHourAndMinute(timestampMillis)
    TimePickerModal(
      initialHour = h,
      initialMinute = m,
      onTimeSelected = { hour, minute ->
        timestampMillis = DateTimeUtils.combineDateAndTime(timestampMillis, hour, minute)
      },
      onDismiss = { showTimePicker = false },
    )
  }
}

@Composable
fun ManualStockUpdateDialog(
  tank: TankSummary,
  onConfirm: (Double, String) -> Unit,
  onDismiss: () -> Unit,
) {
  var stockText by remember(tank) { mutableStateOf(tank.currentStockLitres.toString()) }
  var reason by remember { mutableStateOf("") }
  var error by remember { mutableStateOf<String?>(null) }

  val themeColors = FuelDeskTheme.colors
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = themeColors.cardContainer,
    title = {
      Text("Update ${tank.fuelType.displayName} Stock", style = MaterialTheme.typography.titleLarge)
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text =
            "Tank capacity: ${FormatUtils.formatLitres(tank.capacityLitres)}. Enter actual dip/meter reading.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = stockText,
          onValueChange = {
            stockText = it
            error = null
          },
          label = { Text("Current Stock (Litres)") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("manual_stock_input"),
        )
        OutlinedTextField(
          value = reason,
          onValueChange = { reason = it },
          label = { Text("Reason (e.g., Morning Dip Reading)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        if (error != null) {
          Text(error!!, color = CrimsonAlert, style = MaterialTheme.typography.bodySmall)
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val parsed = stockText.trim().toDoubleOrNull()
          if (parsed == null || !parsed.isFinite() || parsed < 0.0) {
            error = "Enter a valid non-negative stock quantity"
          } else {
            onConfirm(parsed, reason)
            onDismiss()
          }
        },
        modifier = Modifier.testTag("save_manual_stock_button"),
      ) {
        Text("Update Stock")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditExpenseSheet(
  existingExpense: ExpenseEntity?,
  currencySymbol: String,
  onSave: (String, Double, PaymentMethod, Long, String) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val presets =
    listOf("Electricity", "Staff Food", "Maintenance", "Generator", "Cleaning", "Supplies", "Other")
  var category by remember(existingExpense) {
    mutableStateOf(existingExpense?.category ?: "Electricity")
  }
  var amountText by remember(existingExpense) {
    mutableStateOf(existingExpense?.amount?.toString() ?: "")
  }
  var paymentMethod by remember(existingExpense) {
    mutableStateOf(existingExpense?.paymentMethod ?: PaymentMethod.CASH)
  }
  var dateMillis by remember(existingExpense) {
    mutableLongStateOf(existingExpense?.dateMillis ?: System.currentTimeMillis())
  }
  var description by remember(existingExpense) {
    mutableStateOf(existingExpense?.description ?: "")
  }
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
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = if (existingExpense == null) "Add Expense" else "Edit Expense",
        style = MaterialTheme.typography.headlineSmall,
      )

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        presets.forEach { preset ->
          val selected = category.equals(preset, ignoreCase = true)
          FilterChip(
            selected = selected,
            onClick = { category = preset },
            label = { Text(preset) },
            colors = modernFilterChipColors(),
            border = modernFilterChipBorder(selected),
          )
        }
      }

      OutlinedTextField(
        value = category,
        onValueChange = {
          category = it
          errorText = null
        },
        label = { Text("Expense Name / Category") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("expense_category_input"),
      )

      OutlinedTextField(
        value = amountText,
        onValueChange = {
          amountText = it
          errorText = null
        },
        label = { Text("Amount ($currencySymbol)") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("expense_amount_input"),
      )

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Payment Method", style = MaterialTheme.typography.labelLarge)
        PaymentMethodChips(selected = paymentMethod, onSelect = { paymentMethod = it })
      }

      OutlinedButton(
        onClick = { showDatePicker = true },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = RoundedCornerShape(12.dp),
      ) {
        Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
        Text(
          text = "Date: ${DateTimeUtils.formatDate(dateMillis)}",
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      OutlinedTextField(
        value = description,
        onValueChange = { description = it },
        label = { Text("Description (optional)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )

      if (errorText != null) {
        Text(errorText!!, color = CrimsonAlert, style = MaterialTheme.typography.bodySmall)
      }

      Button(
        onClick = {
          val amount = amountText.trim().toDoubleOrNull()
          if (category.isBlank()) {
            errorText = "Enter an expense name or category"
          } else if (amount == null || !amount.isFinite() || amount <= 0.0) {
            errorText = "Enter a valid expense amount"
          } else {
            onSave(category, amount, paymentMethod, dateMillis, description)
            onDismiss()
          }
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("save_expense_button"),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = PetrolOrangeDeep),
      ) {
        Text(if (existingExpense == null) "Save Expense" else "Update Expense")
      }
    }
  }

  if (showDatePicker) {
    DatePickerModal(
      initialDateMillis = dateMillis,
      onDateSelected = { dateMillis = it },
      onDismiss = { showDatePicker = false },
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditEmployeeSheet(
  existingEmployee: EmployeeEntity?,
  currencySymbol: String,
  onSave: (String, String, String, Double, String, EmployeeStatus, String) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val rolePresets = listOf("Pump Attendant", "Cashier", "Shift Supervisor", "Manager", "Helper")
  val employeeKey = existingEmployee?.id
  var name by rememberSaveable(employeeKey) { mutableStateOf(existingEmployee?.name ?: "") }
  var phone by rememberSaveable(employeeKey) { mutableStateOf(existingEmployee?.phone ?: "") }
  var role by rememberSaveable(employeeKey) {
    mutableStateOf(existingEmployee?.role ?: "Pump Attendant")
  }
  var salaryText by rememberSaveable(employeeKey) {
    mutableStateOf(existingEmployee?.salaryAmount?.toString() ?: "")
  }
  var salaryCycle by rememberSaveable(employeeKey) {
    mutableStateOf(existingEmployee?.salaryCycle ?: "Monthly")
  }
  var status by rememberSaveable(employeeKey) {
    mutableStateOf(existingEmployee?.status ?: EmployeeStatus.ACTIVE)
  }
  var selectedPhotoPath by rememberSaveable(employeeKey) {
    mutableStateOf(existingEmployee?.photoPath ?: "")
  }
  var isSavingPhoto by remember { mutableStateOf(false) }
  var errorText by remember { mutableStateOf<String?>(null) }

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
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = if (existingEmployee == null) "Add Employee" else "Edit Employee",
        style = MaterialTheme.typography.headlineSmall,
      )

      WorkerProfilePhotoPicker(
        name = name,
        photoPath = selectedPhotoPath,
        onPhotoSelected = { croppedPath -> selectedPhotoPath = croppedPath },
        onPhotoRemoved = { selectedPhotoPath = "" },
      )

      OutlinedTextField(
        value = name,
        onValueChange = {
          name = it
          errorText = null
        },
        label = { Text("Employee Name") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("employee_name_input"),
      )

      OutlinedTextField(
        value = phone,
        onValueChange = { phone = it },
        label = { Text("Phone Number") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("employee_phone_input"),
      )

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        rolePresets.forEach { preset ->
          val selected = role.equals(preset, ignoreCase = true)
          FilterChip(
            selected = selected,
            onClick = { role = preset },
            label = { Text(preset) },
            colors = modernFilterChipColors(),
            border = modernFilterChipBorder(selected),
          )
        }
      }

      OutlinedTextField(
        value = role,
        onValueChange = {
          role = it
          errorText = null
        },
        label = { Text("Job / Role") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )

      OutlinedTextField(
        value = salaryText,
        onValueChange = {
          salaryText = it
          errorText = null
        },
        label = { Text("Salary ($currencySymbol)") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("employee_salary_input"),
      )

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Salary Cycle", style = MaterialTheme.typography.labelLarge)
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          listOf("Monthly", "Daily").forEach { cycle ->
            val selected = salaryCycle == cycle
            FilterChip(
              selected = selected,
              onClick = { salaryCycle = cycle },
              label = { Text(cycle) },
              colors = modernFilterChipColors(),
              border = modernFilterChipBorder(selected),
            )
          }
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Employee Status", style = MaterialTheme.typography.labelLarge)
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          EmployeeStatus.entries.forEach { s ->
            val selected = status == s
            FilterChip(
              selected = selected,
              onClick = { status = s },
              label = { Text(s.displayName) },
              colors = modernFilterChipColors(),
              border = modernFilterChipBorder(selected),
            )
          }
        }
      }

      if (errorText != null) {
        Text(errorText!!, color = CrimsonAlert, style = MaterialTheme.typography.bodySmall)
      }

      Spacer(modifier = Modifier.height(2.dp))

      Button(
        onClick = {
          if (isSavingPhoto) return@Button
          val trimmedSalary = salaryText.trim()
          val salary = if (trimmedSalary.isEmpty()) 0.0 else trimmedSalary.toDoubleOrNull()
          if (name.isBlank()) {
            errorText = "Enter employee name"
          } else if (role.isBlank()) {
            errorText = "Enter employee job/role"
          } else if (salary == null || !salary.isFinite() || salary < 0.0) {
            errorText = "Enter a valid non-negative salary"
          } else {
            isSavingPhoto = true
            scope.launch {
              val finalPhotoPath =
                withContext(Dispatchers.IO) {
                  WorkerPhotoUtils.persistWorkerPhoto(
                    context = context,
                    selectedPath = selectedPhotoPath,
                    previousSavedPath = existingEmployee?.photoPath ?: "",
                  )
                }
              isSavingPhoto = false
              onSave(name, phone, role, salary, salaryCycle, status, finalPhotoPath)
              onDismiss()
            }
          }
        },
        enabled = !isSavingPhoto,
        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("save_employee_button"),
        shape = RoundedCornerShape(14.dp),
      ) {
        Text(if (existingEmployee == null) "Save Employee" else "Update Employee")
      }
    }
  }
}

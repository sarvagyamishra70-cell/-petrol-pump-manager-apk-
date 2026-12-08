package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CreditPaymentEntity
import com.example.data.model.CreditRecordEntity
import com.example.data.model.CreditRecordWithHistory
import com.example.data.model.CreditStatus
import com.example.data.model.PersonCreditSummary
import com.example.data.model.resolveCreditCustomerKey
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldSuccessDeep
import com.example.ui.theme.FuelDeskTheme
import com.example.ui.theme.NumericFigureStyle
import com.example.ui.theme.PetrolOrangeDeep
import com.example.util.DateTimeUtils
import com.example.util.FormatUtils
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditCreditSheet(
  existingCredit: CreditRecordWithHistory?,
  repeatSourceCredit: CreditRecordWithHistory? = null,
  repeatPersonSummary: PersonCreditSummary? = null,
  currencySymbol: String,
  onSave: (
    existingRecord: CreditRecordEntity?,
    personName: String,
    phoneNumber: String,
    creditAmount: Double,
    creditDateMillis: Long,
    description: String,
    customerKey: String,
    fuelType: String,
    quantityLitres: Double,
    vehicleNumber: String,
    notes: String,
  ) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val record = existingCredit?.record
  val isEditMode = record != null
  val isRepeatMode = record == null && repeatSourceCredit != null
  val sourceRecord = repeatSourceCredit?.record
  val alreadyPaid = existingCredit?.amountPaid ?: 0.0

  val initialKey =
    when {
      record != null -> record.customerKey.ifBlank { resolveCreditCustomerKey(record) }
      sourceRecord != null -> resolveCreditCustomerKey(sourceRecord)
      else -> ""
    }

  var personName by
    remember(record, sourceRecord) {
      mutableStateOf(record?.personName ?: sourceRecord?.personName ?: "")
    }
  var phoneNumber by
    remember(record, sourceRecord) {
      mutableStateOf(record?.phoneNumber ?: sourceRecord?.phoneNumber ?: "")
    }
  var amountText by remember(record, sourceRecord) { mutableStateOf(record?.creditAmount?.toString() ?: "") }
  var creditDateMillis by
    remember(record, sourceRecord) {
      mutableLongStateOf(record?.creditDateMillis ?: System.currentTimeMillis())
    }
  var selectedFuelType by
    remember(record, sourceRecord) {
      mutableStateOf(record?.fuelType?.uppercase() ?: "")
    }
  var quantityText by
    remember(record, sourceRecord) {
      mutableStateOf(
        record?.quantityLitres?.takeIf { it > 0.0 }?.let {
          String.format(Locale.US, "%.2f", it).removeSuffix(".00")
        } ?: ""
      )
    }
  var vehicleOrDescription by
    remember(record, sourceRecord) {
      mutableStateOf(
        record?.vehicleNumber?.ifBlank { record.description }
          ?: sourceRecord?.vehicleNumber.orEmpty()
      )
    }
  var notesText by remember(record, sourceRecord) { mutableStateOf(record?.notes ?: "") }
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
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text =
          when {
            isEditMode -> "Edit Credit Record"
            isRepeatMode -> "Give Credit Again"
            else -> "Add New Credit"
          },
        style = MaterialTheme.typography.headlineSmall,
      )

      if (isRepeatMode && sourceRecord != null) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = themeColors.dieselSoft.copy(alpha = 0.55f),
          border = BorderStroke(1.dp, themeColors.dieselAccent.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth().testTag("repeat_customer_summary_card"),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Default.Person,
                contentDescription = null,
                tint = themeColors.dieselAccent,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = personName,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
            if (phoneNumber.isNotBlank()) {
              Text(
                text = "Mobile: $phoneNumber",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            if (repeatPersonSummary != null) {
              Text(
                text =
                  "Previous Bills: ${repeatPersonSummary.bills.size} • Total Credit: ${FormatUtils.formatCurrency(repeatPersonSummary.totalCreditAmount, currencySymbol)} • Pending: ${FormatUtils.formatCurrency(repeatPersonSummary.totalRemainingAmount, currencySymbol)}",
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = themeColors.dieselAccent,
              )
            }
          }
        }
      } else {
        OutlinedTextField(
          value = personName,
          onValueChange = {
            personName = it
            errorText = null
          },
          label = { Text("Person's Name *") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("credit_person_name_input"),
        )

        OutlinedTextField(
          value = phoneNumber,
          onValueChange = { phoneNumber = it },
          label = { Text("Mobile Number (optional)") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("credit_phone_input"),
        )
      }

      OutlinedTextField(
        value = amountText,
        onValueChange = {
          amountText = it
          errorText = null
        },
        label = {
          Text(if (isRepeatMode) "New Credit Amount ($currencySymbol) *" else "Credit Amount ($currencySymbol) *")
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("credit_amount_input"),
      )

      if (alreadyPaid > 0.009) {
        Text(
          text = "Already paid towards this credit: ${FormatUtils.formatCurrency(alreadyPaid, currencySymbol)}",
          style = MaterialTheme.typography.bodySmall,
          color = themeColors.successAccent,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = { showDatePicker = true },
          modifier = Modifier.weight(1.3f).heightIn(min = 48.dp).testTag("credit_date_button"),
          shape = RoundedCornerShape(12.dp),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
        ) {
          Icon(
            Icons.Default.CalendarToday,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = DateTimeUtils.formatDate(creditDateMillis),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        OutlinedButton(
          onClick = { showTimePicker = true },
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("credit_time_button"),
          shape = RoundedCornerShape(12.dp),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
        ) {
          Icon(
            Icons.Default.AccessTime,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = DateTimeUtils.formatTime(creditDateMillis),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = "Fuel Type (optional)",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val chipColors = modernFilterChipColors()
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          listOf("" to "General", "PETROL" to "Petrol", "DIESEL" to "Diesel").forEach { (key, label) ->
            val selected = selectedFuelType == key
            FilterChip(
              selected = selected,
              onClick = { selectedFuelType = key },
              label = { Text(label) },
              colors = chipColors,
              border = modernFilterChipBorder(selected),
              modifier =
                Modifier.testTag(
                  when (key) {
                    "PETROL" -> "credit_fuel_petrol"
                    "DIESEL" -> "credit_fuel_diesel"
                    else -> "credit_fuel_none"
                  }
                ),
            )
          }
        }
      }

      OutlinedTextField(
        value = quantityText,
        onValueChange = {
          quantityText = it
          errorText = null
        },
        label = { Text("Quantity in Litres (optional)") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("credit_quantity_input"),
      )

      OutlinedTextField(
        value = vehicleOrDescription,
        onValueChange = { vehicleOrDescription = it },
        label = { Text("Vehicle Number / Description (optional)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("credit_description_input"),
      )

      OutlinedTextField(
        value = notesText,
        onValueChange = { notesText = it },
        label = { Text("Notes (optional)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("credit_notes_input"),
      )

      if (errorText != null) {
        Text(text = errorText!!, color = CrimsonAlert, style = MaterialTheme.typography.bodySmall)
      }

      Button(
        onClick = {
          val parsedAmount = amountText.trim().toDoubleOrNull()
          val parsedQty =
            if (quantityText.isBlank()) 0.0
            else quantityText.trim().toDoubleOrNull()
          if (personName.isBlank()) {
            errorText = "Enter the person's name"
          } else if (parsedAmount == null || !parsedAmount.isFinite() || parsedAmount <= 0.0) {
            errorText = "Enter a valid credit amount greater than 0"
          } else if (parsedQty == null || !parsedQty.isFinite() || parsedQty < 0.0) {
            errorText = "Enter a valid quantity in litres"
          } else if (alreadyPaid > 0.009 && parsedAmount + 0.01 < alreadyPaid) {
            errorText =
              "Credit amount cannot be less than already paid (${FormatUtils.formatCurrency(alreadyPaid, currencySymbol)})"
          } else {
            val cleanDesc = vehicleOrDescription.trim()
            onSave(
              record,
              personName,
              phoneNumber,
              parsedAmount,
              creditDateMillis,
              cleanDesc,
              initialKey,
              selectedFuelType,
              parsedQty,
              cleanDesc,
              notesText.trim(),
            )
            onDismiss()
          }
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("save_credit_button"),
        shape = RoundedCornerShape(14.dp),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = if (isRepeatMode) themeColors.dieselAccent else PetrolOrangeDeep
          ),
      ) {
        Text(if (isEditMode) "Update Credit Record" else "Save Credit")
      }
    }
  }

  if (showDatePicker) {
    DatePickerModal(
      initialDateMillis = creditDateMillis,
      onDateSelected = { selectedDay ->
        val (hr, min) = DateTimeUtils.getHourAndMinute(creditDateMillis)
        creditDateMillis = DateTimeUtils.combineDateAndTime(selectedDay, hr, min)
      },
      onDismiss = { showDatePicker = false },
    )
  }

  if (showTimePicker) {
    val (hr, min) = DateTimeUtils.getHourAndMinute(creditDateMillis)
    TimePickerModal(
      initialHour = hr,
      initialMinute = min,
      onTimeSelected = { newHr, newMin ->
        creditDateMillis = DateTimeUtils.combineDateAndTime(creditDateMillis, newHr, newMin)
      },
      onDismiss = { showTimePicker = false },
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReceivePaymentSheet(
  initialCredit: CreditRecordWithHistory?,
  unpaidRecords: List<CreditRecordWithHistory>,
  currencySymbol: String,
  onRecordPayment: (Long, Double, Long, String) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val selectableRecords =
    remember(initialCredit, unpaidRecords) {
      if (initialCredit != null && unpaidRecords.none { it.record.id == initialCredit.record.id }) {
        listOf(initialCredit) + unpaidRecords
      } else {
        unpaidRecords
      }
    }
  var selectedId by remember(initialCredit, selectableRecords) {
    mutableLongStateOf(initialCredit?.record?.id ?: selectableRecords.firstOrNull()?.record?.id ?: 0L)
  }
  val selectedCredit = selectableRecords.find { it.record.id == selectedId } ?: initialCredit

  var amountText by remember(selectedId) { mutableStateOf("") }
  var paymentDateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
  var note by remember { mutableStateOf("") }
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
        text = "Receive Credit Payment",
        style = MaterialTheme.typography.headlineSmall,
      )

      if (initialCredit == null && selectableRecords.size > 1) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "Select Customer Bill",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            selectableRecords.forEach { item ->
              val isSelected = item.record.id == selectedId
              FilterChip(
                selected = isSelected,
                onClick = {
                  selectedId = item.record.id
                  errorText = null
                },
                label = {
                  Text(
                    "${item.record.personName} • ${item.record.displayBillId()} (${FormatUtils.formatCurrency(item.remainingAmount, currencySymbol)})",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                },
                colors = modernFilterChipColors(),
                border = modernFilterChipBorder(isSelected),
                modifier = Modifier.testTag("select_credit_chip_${item.record.id}"),
              )
            }
          }
        }
      }

      if (selectedCredit != null) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = themeColors.pillFill,
          border = BorderStroke(1.dp, themeColors.cardBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Default.Person,
                contentDescription = null,
                tint = themeColors.dieselAccent,
                modifier = Modifier.size(18.dp),
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = selectedCredit.record.personName,
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text =
                    "${selectedCredit.record.displayBillId()} • ${DateTimeUtils.formatDateTime(selectedCredit.record.creditDateMillis)}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column {
                Text(
                  "Original",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                  FormatUtils.formatCurrency(selectedCredit.record.creditAmount, currencySymbol),
                  style = MaterialTheme.typography.labelLarge.merge(NumericFigureStyle),
                )
              }
              Column {
                Text(
                  "Paid",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                  FormatUtils.formatCurrency(selectedCredit.amountPaid, currencySymbol),
                  style = MaterialTheme.typography.labelLarge.merge(NumericFigureStyle),
                  color = themeColors.successAccent,
                )
              }
              Column(horizontalAlignment = Alignment.End) {
                Text(
                  "Remaining",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                  FormatUtils.formatCurrency(selectedCredit.remainingAmount, currencySymbol),
                  style = MaterialTheme.typography.titleSmall.merge(NumericFigureStyle).copy(fontWeight = FontWeight.Bold),
                  color = themeColors.errorAccent,
                )
              }
            }
          }
        }

        val remaining = selectedCredit.remainingAmount
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          val fullFormatted = String.format(Locale.US, "%.2f", remaining).removeSuffix(".00")
          val halfAmount = (remaining / 2.0)
          val halfFormatted = String.format(Locale.US, "%.2f", halfAmount).removeSuffix(".00")
          FilterChip(
            selected = amountText.trim().toDoubleOrNull()?.let { kotlin.math.abs(it - remaining) < 0.01 } == true,
            onClick = {
              amountText = fullFormatted
              errorText = null
            },
            label = { Text("Full (${FormatUtils.formatCurrency(remaining, currencySymbol)})") },
            colors = modernFilterChipColors(),
            border = modernFilterChipBorder(false),
            modifier = Modifier.testTag("credit_payment_full_chip"),
          )
          if (remaining > 1.0) {
            FilterChip(
              selected = false,
              onClick = {
                amountText = halfFormatted
                errorText = null
              },
              label = { Text("Half (${FormatUtils.formatCurrency(halfAmount, currencySymbol)})") },
              colors = modernFilterChipColors(),
              border = modernFilterChipBorder(false),
              modifier = Modifier.testTag("credit_payment_half_chip"),
            )
          }
        }

        OutlinedTextField(
          value = amountText,
          onValueChange = {
            amountText = it
            errorText = null
          },
          label = { Text("Amount Received ($currencySymbol) *") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("credit_payment_amount_input"),
        )

        OutlinedButton(
          onClick = { showDatePicker = true },
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("credit_payment_date_button"),
          shape = RoundedCornerShape(12.dp),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        ) {
          Icon(
            Icons.Default.CalendarToday,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "Payment Date: ${DateTimeUtils.formatDate(paymentDateMillis)}",
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        OutlinedTextField(
          value = note,
          onValueChange = { note = it },
          label = { Text("Payment Note / Mode (optional, e.g. UPI / Cash)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("credit_payment_note_input"),
        )

        if (errorText != null) {
          Text(text = errorText!!, color = CrimsonAlert, style = MaterialTheme.typography.bodySmall)
        }

        Button(
          onClick = {
            val entered = amountText.trim().toDoubleOrNull()
            if (entered == null || !entered.isFinite() || entered <= 0.0) {
              errorText = "Enter a valid payment amount greater than 0"
            } else if (entered > remaining + 0.01) {
              errorText =
                "Amount exceeds remaining balance (${FormatUtils.formatCurrency(remaining, currencySymbol)})"
            } else {
              onRecordPayment(selectedCredit.record.id, entered, paymentDateMillis, note)
              onDismiss()
            }
          },
          modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("save_credit_payment_button"),
          shape = RoundedCornerShape(14.dp),
          colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccessDeep),
        ) {
          Text("Confirm Payment")
        }
      } else {
        Text(
          text = "No pending credit accounts available.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }

  if (showDatePicker) {
    DatePickerModal(
      initialDateMillis = paymentDateMillis,
      onDateSelected = { paymentDateMillis = it },
      onDismiss = { showDatePicker = false },
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreditPaymentHistorySheet(
  credit: CreditRecordWithHistory,
  personSummary: PersonCreditSummary? = null,
  currencySymbol: String,
  onReceivePaymentForBill: (CreditRecordWithHistory) -> Unit,
  onSendWhatsAppForBill: (CreditRecordWithHistory) -> Unit,
  onSendWhatsAppCombined: ((PersonCreditSummary) -> Unit)? = null,
  onGiveCreditAgain: ((CreditRecordWithHistory) -> Unit)? = null,
  onDeletePayment: (CreditPaymentEntity) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val themeColors = FuelDeskTheme.colors
  var paymentToDelete by remember { mutableStateOf<CreditPaymentEntity?>(null) }

  val personBills = personSummary?.bills?.takeIf { it.isNotEmpty() } ?: listOf(credit)
  var selectedBillId by remember(credit.record.id) { mutableLongStateOf(credit.record.id) }
  val selectedBill = personBills.find { it.record.id == selectedBillId } ?: credit

  val totalCredit = personSummary?.totalCreditAmount ?: credit.record.creditAmount
  val totalPaid = personSummary?.totalPaidAmount ?: credit.amountPaid
  val totalPending = personSummary?.totalRemainingAmount ?: credit.remainingAmount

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
          .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
          Text(
            text = personSummary?.personName ?: credit.record.personName,
            style = MaterialTheme.typography.headlineSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          val mobileText = (personSummary?.phoneNumber ?: credit.record.phoneNumber).ifBlank { "No mobile saved" }
          Text(
            text = "$mobileText • ${personBills.size} credit bill${if (personBills.size == 1) "" else "s"}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        if (onGiveCreditAgain != null) {
          OutlinedButton(
            onClick = {
              onDismiss()
              onGiveCreditAgain(selectedBill)
            },
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, themeColors.dieselAccent.copy(alpha = 0.55f)),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            modifier = Modifier.heightIn(min = 44.dp).testTag("history_give_again_btn"),
          ) {
            Icon(
              Icons.Default.Add,
              contentDescription = null,
              tint = themeColors.dieselAccent,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text("Give Again", color = themeColors.dieselAccent, maxLines = 1)
          }
        }
      }

      // Person Combined Totals Card
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = themeColors.pillFill,
        border = BorderStroke(1.dp, themeColors.cardBorder),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column {
            Text(
              "Total Credit",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              FormatUtils.formatCurrency(totalCredit, currencySymbol),
              style = MaterialTheme.typography.titleSmall.merge(NumericFigureStyle).copy(fontWeight = FontWeight.Bold),
              modifier = Modifier.testTag("history_person_total_credit"),
            )
          }
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
              "Total Paid",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              FormatUtils.formatCurrency(totalPaid, currencySymbol),
              style = MaterialTheme.typography.titleSmall.merge(NumericFigureStyle).copy(fontWeight = FontWeight.Bold),
              color = themeColors.successAccent,
              modifier = Modifier.testTag("history_person_total_paid"),
            )
          }
          Column(horizontalAlignment = Alignment.End) {
            Text(
              "Total Pending",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              FormatUtils.formatCurrency(totalPending, currencySymbol),
              style = MaterialTheme.typography.titleSmall.merge(NumericFigureStyle).copy(fontWeight = FontWeight.Bold),
              color = if (totalPending > 0.01) themeColors.errorAccent else themeColors.successAccent,
              modifier = Modifier.testTag("history_person_total_pending"),
            )
          }
        }
      }

      if (personSummary != null && totalPending > 0.01 && personBills.count { it.status != CreditStatus.PAID } > 1 && onSendWhatsAppCombined != null) {
        OutlinedButton(
          onClick = { onSendWhatsAppCombined(personSummary) },
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, EmeraldSuccessDeep.copy(alpha = 0.55f)),
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("history_whatsapp_combined_btn"),
        ) {
          Icon(
            Icons.AutoMirrored.Filled.Chat,
            contentDescription = null,
            tint = EmeraldSuccessDeep,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            "Send Combined WhatsApp Reminder (${FormatUtils.formatCurrency(totalPending, currencySymbol)})",
            color = EmeraldSuccessDeep,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      HorizontalDivider(color = themeColors.divider)

      Text(
        text = "Credit Transactions (${personBills.size})",
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
      )

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        personBills.forEach { bill ->
          val isSelected = bill.record.id == selectedBill.record.id
          Surface(
            shape = RoundedCornerShape(12.dp),
            color =
              if (isSelected) themeColors.dieselSoft.copy(alpha = 0.45f)
              else themeColors.cardContainerElevated,
            border =
              BorderStroke(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) themeColors.dieselAccent else themeColors.cardBorder,
              ),
            modifier =
              Modifier.fillMaxWidth()
                .clickable { selectedBillId = bill.record.id }
                .testTag("history_bill_item_${bill.record.id}"),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                  Text(
                    text = "${bill.record.displayBillId()} • ${DateTimeUtils.formatDate(bill.record.creditDateMillis)}",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  val extraLine = buildBillDetailSummary(bill.record)
                  if (extraLine.isNotBlank()) {
                    Text(
                      text = extraLine,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
                CreditStatusBadge(status = bill.status)
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = "Credit: ${FormatUtils.formatCurrency(bill.record.creditAmount, currencySymbol)}",
                  style = MaterialTheme.typography.bodySmall.merge(NumericFigureStyle),
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = "Paid: ${FormatUtils.formatCurrency(bill.amountPaid, currencySymbol)}",
                  style = MaterialTheme.typography.bodySmall.merge(NumericFigureStyle),
                  color = themeColors.successAccent,
                )
                Text(
                  text = "Rem: ${FormatUtils.formatCurrency(bill.remainingAmount, currencySymbol)}",
                  style = MaterialTheme.typography.bodySmall.merge(NumericFigureStyle).copy(fontWeight = FontWeight.Bold),
                  color = if (bill.remainingAmount > 0.01) themeColors.errorAccent else themeColors.successAccent,
                )
              }
            }
          }
        }
      }

      HorizontalDivider(color = themeColors.divider)

      Text(
        text = "Bill ${selectedBill.record.displayBillId()} • Payment History (${selectedBill.payments.size})",
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        modifier = Modifier.testTag("history_selected_bill_header"),
      )

      if (selectedBill.status != CreditStatus.PAID) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Button(
            onClick = {
              onDismiss()
              onReceivePaymentForBill(selectedBill)
            },
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccessDeep),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("history_receive_selected_btn"),
          ) {
            Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Receive", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
          OutlinedButton(
            onClick = { onSendWhatsAppForBill(selectedBill) },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("history_whatsapp_selected_btn"),
          ) {
            Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("WhatsApp", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
      }

      if (selectedBill.payments.isEmpty()) {
        Text(
          text = "No payments received yet for ${selectedBill.record.displayBillId()}.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          selectedBill.payments.forEach { payment ->
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = themeColors.cardContainerElevated,
              border = BorderStroke(1.dp, themeColors.cardBorder),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = FormatUtils.formatCurrency(payment.amountPaid, currencySymbol),
                    style = MaterialTheme.typography.titleSmall.merge(NumericFigureStyle).copy(fontWeight = FontWeight.Bold),
                    color = themeColors.successAccent,
                  )
                  Text(
                    text =
                      DateTimeUtils.formatDate(payment.paymentDateMillis) +
                        if (payment.note.isNotBlank()) " • ${payment.note}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                IconButton(
                  onClick = { paymentToDelete = payment },
                  modifier = Modifier.size(48.dp).testTag("delete_payment_${payment.id}"),
                ) {
                  Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Delete Payment",
                    tint = CrimsonAlert,
                  )
                }
              }
            }
          }
        }
      }
    }
  }

  if (paymentToDelete != null) {
    val target = paymentToDelete!!
    ConfirmDeleteDialog(
      title = "Delete Payment Entry?",
      message =
        "Removing this payment of ${FormatUtils.formatCurrency(target.amountPaid, currencySymbol)} will add it back to the customer's remaining balance.",
      onConfirm = {
        onDeletePayment(target)
        paymentToDelete = null
      },
      onDismiss = { paymentToDelete = null },
    )
  }
}

fun buildBillDetailSummary(record: CreditRecordEntity): String {
  return buildList {
      if (record.fuelType.isNotBlank()) {
        val label = record.fuelType.lowercase().replaceFirstChar { it.uppercase() }
        if (record.quantityLitres > 0.0) {
          add("$label (${FormatUtils.formatLitres(record.quantityLitres)})")
        } else {
          add(label)
        }
      } else if (record.quantityLitres > 0.0) {
        add(FormatUtils.formatLitres(record.quantityLitres))
      }
      val veh = record.vehicleNumber.ifBlank { record.description }
      if (veh.isNotBlank()) add(veh)
      if (record.notes.isNotBlank()) add(record.notes)
    }
    .joinToString(" • ")
}

@Composable
fun CreditStatusBadge(
  status: CreditStatus,
  modifier: Modifier = Modifier,
) {
  val themeColors = FuelDeskTheme.colors
  val (bg, fg) =
    when (status) {
      CreditStatus.PAID -> themeColors.successSoft to themeColors.successAccent
      CreditStatus.PARTIALLY_PAID -> themeColors.warningSoft to themeColors.warningAccent
      CreditStatus.PENDING -> themeColors.errorSoft to themeColors.errorAccent
    }
  Surface(
    modifier = modifier.semantics(mergeDescendants = true) {},
    shape = RoundedCornerShape(8.dp),
    color = bg,
    border = BorderStroke(1.dp, fg.copy(alpha = 0.4f)),
  ) {
    Text(
      text = status.displayName,
      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
      color = fg,
      maxLines = 1,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
    )
  }
}

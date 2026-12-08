package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ExpenseEntity
import com.example.data.model.PaymentMethod
import com.example.ui.components.AddEditExpenseSheet
import com.example.ui.components.BindBottomBarLazyListState
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.DatePickerModal
import com.example.ui.components.EmptyStateView
import com.example.ui.components.FuelDeskBackdrop
import com.example.ui.components.ModernBrandedHeader
import com.example.ui.components.ModernCard
import com.example.ui.components.modernFilterChipBorder
import com.example.ui.components.modernFilterChipColors
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.FuelDeskTheme
import com.example.ui.theme.NumericFigureStyle
import com.example.ui.theme.PetrolOrangeDeep
import com.example.util.DateTimeUtils
import com.example.util.FormatUtils

private enum class ExpenseDateFilter {
  TODAY,
  ALL,
  CUSTOM,
}

@Composable
fun ExpensesScreen(
  expenses: List<ExpenseEntity>,
  currencySymbol: String,
  onSaveExpense: (Long?, String, Double, PaymentMethod, Long, String) -> Unit,
  onDeleteExpense: (ExpenseEntity) -> Unit,
  modifier: Modifier = Modifier,
) {
  val themeColors = FuelDeskTheme.colors
  var dateFilter by remember { mutableStateOf(ExpenseDateFilter.TODAY) }
  var selectedDateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
  var showDatePicker by remember { mutableStateOf(false) }

  var showSheet by remember { mutableStateOf(false) }
  var editingExpense by remember { mutableStateOf<ExpenseEntity?>(null) }
  var deletingExpense by remember { mutableStateOf<ExpenseEntity?>(null) }

  val filteredExpenses =
    remember(expenses, dateFilter, selectedDateMillis) {
      val nowStart = DateTimeUtils.startOfDayMillis(System.currentTimeMillis())
      val nowEnd = DateTimeUtils.endOfDayMillis(System.currentTimeMillis())
      val customStart = DateTimeUtils.startOfDayMillis(selectedDateMillis)
      val customEnd = DateTimeUtils.endOfDayMillis(selectedDateMillis)
      expenses.filter { exp ->
        when (dateFilter) {
          ExpenseDateFilter.TODAY -> exp.dateMillis in nowStart..nowEnd
          ExpenseDateFilter.ALL -> true
          ExpenseDateFilter.CUSTOM -> exp.dateMillis in customStart..customEnd
        }
      }
    }

  val totalExpenses = remember(filteredExpenses) { filteredExpenses.sumOf { it.amount } }

  val listState = rememberLazyListState()
  BindBottomBarLazyListState(listState)

  FuelDeskBackdrop(modifier = modifier) {
    Scaffold(
      containerColor = Color.Transparent,
      floatingActionButton = {
        FloatingActionButton(
          onClick = {
            editingExpense = null
            showSheet = true
          },
          shape = CircleShape,
          containerColor = PetrolOrangeDeep,
          contentColor = Color.White,
          modifier = Modifier.testTag("add_expense_fab"),
        ) {
          Icon(Icons.Default.Add, contentDescription = "Add Expense")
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
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          item {
            ModernBrandedHeader(
              primaryTitle = "Station",
              accentTitle = "Expenses",
            )
          }

          item {
            ModernCard(
              modifier = Modifier.fillMaxWidth(),
              cornerRadius = 22.dp,
              containerColor = themeColors.errorSoft,
              borderColor = themeColors.errorAccent.copy(alpha = 0.45f),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(
                  modifier = Modifier.weight(1f).padding(end = 12.dp),
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Text(
                    text =
                      when (dateFilter) {
                        ExpenseDateFilter.TODAY -> "Today's Total Expenses"
                        ExpenseDateFilter.ALL -> "All Recorded Expenses"
                        ExpenseDateFilter.CUSTOM ->
                          "Expenses on ${DateTimeUtils.formatDate(selectedDateMillis)}"
                      },
                    style = MaterialTheme.typography.labelLarge,
                    color = themeColors.errorAccent,
                  )
                  Text(
                    text = FormatUtils.formatCurrency(totalExpenses, currencySymbol),
                    style =
                      MaterialTheme.typography.headlineMedium.merge(NumericFigureStyle).copy(
                        fontWeight = FontWeight.Bold
                      ),
                    color = themeColors.errorAccent,
                  )
                }
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = themeColors.cardContainer,
                ) {
                  Text(
                    text = "${filteredExpenses.size} items",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                  )
                }
              }
            }
          }

          item {
            val chipColors = modernFilterChipColors()
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              item {
                val selected = dateFilter == ExpenseDateFilter.TODAY
                FilterChip(
                  selected = selected,
                  onClick = { dateFilter = ExpenseDateFilter.TODAY },
                  label = { Text("Today") },
                  colors = chipColors,
                  border = modernFilterChipBorder(selected),
                )
              }
              item {
                val selected = dateFilter == ExpenseDateFilter.ALL
                FilterChip(
                  selected = selected,
                  onClick = { dateFilter = ExpenseDateFilter.ALL },
                  label = { Text("All Dates") },
                  colors = chipColors,
                  border = modernFilterChipBorder(selected),
                )
              }
              item {
                val selected = dateFilter == ExpenseDateFilter.CUSTOM
                FilterChip(
                  selected = selected,
                  onClick = { showDatePicker = true },
                  leadingIcon = {
                    Icon(
                      Icons.Default.CalendarToday,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                    )
                  },
                  label = {
                    Text(
                      if (selected) DateTimeUtils.formatShortDate(selectedDateMillis)
                      else "Pick Date"
                    )
                  },
                  colors = chipColors,
                  border = modernFilterChipBorder(selected),
                )
              }
            }
          }

          if (filteredExpenses.isEmpty()) {
            item {
              EmptyStateView(
                icon = Icons.AutoMirrored.Filled.ReceiptLong,
                title = "No expenses logged",
                subtitle =
                  "Track electricity, maintenance, staff tea, generator fuel, or other pump expenses offline.",
                actionLabel = "Add Expense",
                onAction = {
                  editingExpense = null
                  showSheet = true
                },
              )
            }
          } else {
            items(filteredExpenses, key = { it.id }) { expense ->
              ExpenseHistoryCard(
                expense = expense,
                currencySymbol = currencySymbol,
                onEdit = {
                  editingExpense = expense
                  showSheet = true
                },
                onDelete = { deletingExpense = expense },
              )
            }
          }

          item { Spacer(modifier = Modifier.height(76.dp)) }
        }
      }
    }
  }

  if (showSheet) {
    AddEditExpenseSheet(
      existingExpense = editingExpense,
      currencySymbol = currencySymbol,
      onSave = { category, amount, payment, date, desc ->
        onSaveExpense(editingExpense?.id, category, amount, payment, date, desc)
      },
      onDismiss = {
        showSheet = false
        editingExpense = null
      },
    )
  }

  if (deletingExpense != null) {
    val target = deletingExpense!!
    ConfirmDeleteDialog(
      title = "Delete Expense?",
      message =
        "Delete '${target.category}' (${FormatUtils.formatCurrency(target.amount, currencySymbol)})?",
      onConfirm = {
        onDeleteExpense(target)
        deletingExpense = null
      },
      onDismiss = { deletingExpense = null },
    )
  }

  if (showDatePicker) {
    DatePickerModal(
      initialDateMillis = selectedDateMillis,
      onDateSelected = {
        selectedDateMillis = it
        dateFilter = ExpenseDateFilter.CUSTOM
      },
      onDismiss = { showDatePicker = false },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExpenseHistoryCard(
  expense: ExpenseEntity,
  currencySymbol: String,
  onEdit: () -> Unit,
  onDelete: () -> Unit,
) {
  val themeColors = FuelDeskTheme.colors
  ModernCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 18.dp) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier =
          Modifier.size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(themeColors.errorSoft),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
          contentDescription = null,
          tint = themeColors.errorAccent,
        )
      }

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = expense.category,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.CenterVertically),
          )
          Surface(
            color = themeColors.pillFill,
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier.align(Alignment.CenterVertically),
          ) {
            Text(
              text = expense.paymentMethod.displayName,
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
              color = themeColors.dieselAccent,
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            )
          }
        }
        Text(
          text = DateTimeUtils.formatDate(expense.dateMillis),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (expense.description.isNotBlank()) {
          Text(
            text = expense.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Column(horizontalAlignment = Alignment.End) {
        Text(
          text = FormatUtils.formatCurrency(expense.amount, currencySymbol),
          style = MaterialTheme.typography.titleMedium.merge(NumericFigureStyle).copy(fontWeight = FontWeight.Bold),
          color = themeColors.errorAccent,
        )
        Row {
          IconButton(onClick = onEdit, modifier = Modifier.size(44.dp)) {
            Icon(
              imageVector = Icons.Default.Edit,
              contentDescription = "Edit Expense",
              modifier = Modifier.size(18.dp),
              tint = themeColors.dieselAccent,
            )
          }
          IconButton(onClick = onDelete, modifier = Modifier.size(44.dp)) {
            Icon(
              imageVector = Icons.Default.DeleteOutline,
              contentDescription = "Delete Expense",
              modifier = Modifier.size(18.dp),
              tint = CrimsonAlert,
            )
          }
        }
      }
    }
  }
}

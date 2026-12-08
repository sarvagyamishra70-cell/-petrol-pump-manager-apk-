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
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocalGasStation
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
import com.example.data.model.FuelSaleEntity
import com.example.data.model.FuelType
import com.example.data.model.PaymentMethod
import com.example.data.model.TankSummary
import com.example.ui.components.AddEditSaleSheet
import com.example.ui.components.BindBottomBarLazyListState
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.DatePickerModal
import com.example.ui.components.EmptyStateView
import com.example.ui.components.FuelDeskBackdrop
import com.example.ui.components.ModernBrandedHeader
import com.example.ui.components.ModernCard
import com.example.ui.components.ModernHeroCard
import com.example.ui.components.modernFilterChipBorder
import com.example.ui.components.modernFilterChipColors
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.FuelDeskTheme
import com.example.ui.theme.NumericFigureStyle
import com.example.ui.theme.PetrolOrangeDeep
import com.example.util.DateTimeUtils
import com.example.util.FormatUtils

private enum class DateScope {
  TODAY,
  ALL,
  CUSTOM_DAY,
}

@Composable
fun SalesScreen(
  sales: List<FuelSaleEntity>,
  tankSummaries: Map<FuelType, TankSummary>,
  currencySymbol: String,
  onSaveSale: (Long?, FuelType, Double, Double, PaymentMethod, Long, String) -> Unit,
  onDeleteSale: (FuelSaleEntity) -> Unit,
  modifier: Modifier = Modifier,
) {
  val themeColors = FuelDeskTheme.colors
  var dateScope by remember { mutableStateOf(DateScope.TODAY) }
  var selectedDateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
  var fuelFilter by remember { mutableStateOf<FuelType?>(null) }
  var paymentFilter by remember { mutableStateOf<PaymentMethod?>(null) }
  var showDatePicker by remember { mutableStateOf(false) }

  var showAddEditSheet by remember { mutableStateOf(false) }
  var editingSale by remember { mutableStateOf<FuelSaleEntity?>(null) }
  var deletingSale by remember { mutableStateOf<FuelSaleEntity?>(null) }

  val filteredSales =
    remember(sales, dateScope, selectedDateMillis, fuelFilter, paymentFilter) {
      val dayStart = DateTimeUtils.startOfDayMillis(selectedDateMillis)
      val dayEnd = DateTimeUtils.endOfDayMillis(selectedDateMillis)
      val nowStart = DateTimeUtils.startOfDayMillis(System.currentTimeMillis())
      val nowEnd = DateTimeUtils.endOfDayMillis(System.currentTimeMillis())

      sales.filter { sale ->
        val matchesDate =
          when (dateScope) {
            DateScope.TODAY -> sale.timestampMillis in nowStart..nowEnd
            DateScope.ALL -> true
            DateScope.CUSTOM_DAY -> sale.timestampMillis in dayStart..dayEnd
          }
        val matchesFuel = fuelFilter == null || sale.fuelType == fuelFilter
        val matchesPayment = paymentFilter == null || sale.paymentMethod == paymentFilter
        matchesDate && matchesFuel && matchesPayment
      }
    }

  val totalAmount = remember(filteredSales) { filteredSales.sumOf { it.totalAmount } }
  val totalLitres = remember(filteredSales) { filteredSales.sumOf { it.litresSold } }

  val listState = rememberLazyListState()
  BindBottomBarLazyListState(listState)

  FuelDeskBackdrop(modifier = modifier) {
    Scaffold(
      containerColor = Color.Transparent,
      floatingActionButton = {
        FloatingActionButton(
          onClick = {
            editingSale = null
            showAddEditSheet = true
          },
          shape = CircleShape,
          containerColor = PetrolOrangeDeep,
          contentColor = Color.White,
          modifier = Modifier.testTag("add_sale_fab"),
        ) {
          Icon(Icons.Default.Add, contentDescription = "Record Sale")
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
              primaryTitle = "Fuel Sales",
              accentTitle = "Ledger",
            )
          }

          // Hero Summary Banner
          item {
            ModernHeroCard(cornerRadius = 22.dp) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(
                  modifier = Modifier.weight(1f).padding(end = 12.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Icon(
                      imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                      contentDescription = null,
                      tint = themeColors.petrolAccent,
                      modifier = Modifier.size(16.dp),
                    )
                    Text(
                      text =
                        when (dateScope) {
                          DateScope.TODAY -> "Today's Sales"
                          DateScope.ALL -> "All Recorded Sales"
                          DateScope.CUSTOM_DAY ->
                            "Sales on ${DateTimeUtils.formatDate(selectedDateMillis)}"
                        },
                      style = MaterialTheme.typography.labelLarge,
                      color = themeColors.heroTextSecondary,
                    )
                  }
                  Text(
                    text = FormatUtils.formatCurrency(totalAmount, currencySymbol),
                    style =
                      MaterialTheme.typography.headlineMedium.merge(NumericFigureStyle).copy(
                        fontWeight = FontWeight.Bold
                      ),
                    color = themeColors.heroTextPrimary,
                  )
                }

                Surface(
                  shape = RoundedCornerShape(14.dp),
                  color = themeColors.heroPillFill,
                  border = androidx.compose.foundation.BorderStroke(1.dp, themeColors.heroPillBorder),
                ) {
                  Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.End,
                  ) {
                    Text(
                      text = FormatUtils.formatLitres(totalLitres),
                      style = MaterialTheme.typography.titleMedium.merge(NumericFigureStyle).copy(fontWeight = FontWeight.Bold),
                      color = themeColors.heroTextPrimary,
                    )
                    Text(
                      text = "${filteredSales.size} entries",
                      style = MaterialTheme.typography.bodySmall,
                      color = themeColors.heroTextSecondary,
                    )
                  }
                }
              }
            }
          }

          // Date, Fuel & Payment Filters
          item {
            val chipColors = modernFilterChipColors()
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              item {
                val selected = dateScope == DateScope.TODAY
                FilterChip(
                  selected = selected,
                  onClick = { dateScope = DateScope.TODAY },
                  label = { Text("Today") },
                  colors = chipColors,
                  border = modernFilterChipBorder(selected),
                )
              }
              item {
                val selected = dateScope == DateScope.ALL
                FilterChip(
                  selected = selected,
                  onClick = { dateScope = DateScope.ALL },
                  label = { Text("All Dates") },
                  colors = chipColors,
                  border = modernFilterChipBorder(selected),
                )
              }
              item {
                val selected = dateScope == DateScope.CUSTOM_DAY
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
              item {
                val selected = fuelFilter == FuelType.PETROL
                FilterChip(
                  selected = selected,
                  onClick = {
                    fuelFilter = if (selected) null else FuelType.PETROL
                  },
                  label = { Text("Petrol") },
                  colors = chipColors,
                  border = modernFilterChipBorder(selected),
                )
              }
              item {
                val selected = fuelFilter == FuelType.DIESEL
                FilterChip(
                  selected = selected,
                  onClick = {
                    fuelFilter = if (selected) null else FuelType.DIESEL
                  },
                  label = { Text("Diesel") },
                  colors = chipColors,
                  border = modernFilterChipBorder(selected),
                )
              }
              items(PaymentMethod.entries) { method ->
                val selected = paymentFilter == method
                FilterChip(
                  selected = selected,
                  onClick = { paymentFilter = if (selected) null else method },
                  label = { Text(method.displayName) },
                  colors = chipColors,
                  border = modernFilterChipBorder(selected),
                )
              }
            }
          }

          if (filteredSales.isEmpty()) {
            item {
              EmptyStateView(
                icon = Icons.Default.LocalGasStation,
                title = "No sales recorded",
                subtitle =
                  "Tap + to record a Petrol or Diesel sale. Tank stock deducts automatically.",
                actionLabel = "Record Sale",
                onAction = {
                  editingSale = null
                  showAddEditSheet = true
                },
              )
            }
          } else {
            items(filteredSales, key = { it.id }) { sale ->
              SaleHistoryCard(
                sale = sale,
                currencySymbol = currencySymbol,
                onEdit = {
                  editingSale = sale
                  showAddEditSheet = true
                },
                onDelete = { deletingSale = sale },
              )
            }
          }

          item { Spacer(modifier = Modifier.height(76.dp)) }
        }
      }
    }
  }

  if (showAddEditSheet) {
    AddEditSaleSheet(
      existingSale = editingSale,
      tankSummaries = tankSummaries,
      currencySymbol = currencySymbol,
      onSave = { fuel, litres, amount, payment, ts, note ->
        onSaveSale(editingSale?.id, fuel, litres, amount, payment, ts, note)
      },
      onDismiss = {
        showAddEditSheet = false
        editingSale = null
      },
    )
  }

  if (deletingSale != null) {
    val target = deletingSale!!
    ConfirmDeleteDialog(
      title = "Delete Sale Entry?",
      message =
        "Removing this ${target.fuelType.displayName} sale will restore ${FormatUtils.formatLitres(target.litresSold)} back to tank stock.",
      onConfirm = {
        onDeleteSale(target)
        deletingSale = null
      },
      onDismiss = { deletingSale = null },
    )
  }

  if (showDatePicker) {
    DatePickerModal(
      initialDateMillis = selectedDateMillis,
      onDateSelected = {
        selectedDateMillis = it
        dateScope = DateScope.CUSTOM_DAY
      },
      onDismiss = { showDatePicker = false },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SaleHistoryCard(
  sale: FuelSaleEntity,
  currencySymbol: String,
  onEdit: () -> Unit,
  onDelete: () -> Unit,
) {
  val themeColors = FuelDeskTheme.colors
  val isPetrol = sale.fuelType == FuelType.PETROL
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
          imageVector = Icons.Default.LocalGasStation,
          contentDescription = null,
          tint = accent,
        )
      }

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = "${sale.fuelType.displayName} • ${FormatUtils.formatLitres(sale.litresSold)}",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.align(Alignment.CenterVertically),
          )
          Surface(
            color = themeColors.pillFill,
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier.align(Alignment.CenterVertically),
          ) {
            Text(
              text = sale.paymentMethod.displayName,
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
              color = themeColors.dieselAccent,
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            )
          }
        }
        Text(
          text = DateTimeUtils.formatDateTime(sale.timestampMillis),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (sale.note.isNotBlank()) {
          Text(
            text = sale.note,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Column(horizontalAlignment = Alignment.End) {
        Text(
          text = FormatUtils.formatCurrency(sale.totalAmount, currencySymbol),
          style = MaterialTheme.typography.titleMedium.merge(NumericFigureStyle).copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onSurface,
        )
        Row {
          IconButton(onClick = onEdit, modifier = Modifier.size(44.dp)) {
            Icon(
              imageVector = Icons.Default.Edit,
              contentDescription = "Edit Sale",
              modifier = Modifier.size(18.dp),
              tint = themeColors.dieselAccent,
            )
          }
          IconButton(onClick = onDelete, modifier = Modifier.size(44.dp)) {
            Icon(
              imageVector = Icons.Default.DeleteOutline,
              contentDescription = "Delete Sale",
              modifier = Modifier.size(18.dp),
              tint = CrimsonAlert,
            )
          }
        }
      }
    }
  }
}

package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Call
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.EmployeeEntity
import com.example.data.model.EmployeeStatus
import com.example.ui.components.AddEditEmployeeSheet
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.FuelDeskBackdrop
import com.example.ui.components.ModernCard
import com.example.ui.components.ModernTopAppBar
import com.example.ui.components.WorkerAvatar
import com.example.ui.components.WorkerDetailsDialog
import com.example.ui.components.modernFilterChipBorder
import com.example.ui.components.modernFilterChipColors
import com.example.ui.theme.FuelDeskTheme
import com.example.ui.theme.NumericFigureStyle
import com.example.ui.theme.PetrolOrangeDeep
import com.example.util.FormatUtils
import com.example.util.WorkerPhotoUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun EmployeesScreen(
  employees: List<EmployeeEntity>,
  currencySymbol: String,
  onSaveEmployee: (Long?, String, String, String, Double, String, EmployeeStatus, String, Long?) -> Unit,
  onDeleteEmployee: (EmployeeEntity) -> Unit,
  onNotify: (String) -> Unit = {},
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var statusFilter by remember { mutableStateOf<EmployeeStatus?>(null) }
  var showSheet by rememberSaveable { mutableStateOf(false) }
  var editingEmployeeId by rememberSaveable { mutableStateOf<Long?>(null) }
  var viewingEmployee by remember { mutableStateOf<EmployeeEntity?>(null) }
  var deletingEmployee by remember { mutableStateOf<EmployeeEntity?>(null) }
  val editingEmployee =
    remember(employees, editingEmployeeId) {
      editingEmployeeId?.let { id -> employees.firstOrNull { it.id == id } }
    }

  val statusCounts =
    remember(employees) {
      EmployeeStatus.entries.associateWith { status -> employees.count { it.status == status } }
    }
  val filtered =
    remember(employees, statusFilter) {
      if (statusFilter == null) employees else employees.filter { it.status == statusFilter }
    }

  FuelDeskBackdrop(modifier = modifier) {
    Scaffold(
      containerColor = Color.Transparent,
      topBar = {
        ModernTopAppBar(
          title = "Employees & Staff",
          onNavigateBack = onNavigateBack,
        )
      },
      floatingActionButton = {
        FloatingActionButton(
          onClick = {
            editingEmployeeId = null
            showSheet = true
          },
          shape = CircleShape,
          containerColor = PetrolOrangeDeep,
          contentColor = Color.White,
          modifier = Modifier.testTag("add_employee_fab"),
        ) {
          Icon(Icons.Default.Add, contentDescription = "Add Employee")
        }
      },
    ) { innerPadding ->
      Box(
        modifier = Modifier.fillMaxSize().padding(innerPadding),
        contentAlignment = Alignment.TopCenter,
      ) {
        LazyColumn(
          modifier = Modifier.fillMaxSize().widthIn(max = 780.dp),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              item {
                val selected = statusFilter == null
                FilterChip(
                  selected = selected,
                  onClick = { statusFilter = null },
                  label = { Text("All (${employees.size})") },
                  colors = modernFilterChipColors(),
                  border = modernFilterChipBorder(selected),
                )
              }
              items(EmployeeStatus.entries) { status ->
                val count = statusCounts[status] ?: 0
                val selected = statusFilter == status
                FilterChip(
                  selected = selected,
                  onClick = { statusFilter = if (statusFilter == status) null else status },
                  label = { Text("${status.displayName} ($count)") },
                  colors = modernFilterChipColors(),
                  border = modernFilterChipBorder(selected),
                )
              }
            }
          }

          if (filtered.isEmpty()) {
            item {
              EmptyStateView(
                icon = Icons.Default.Badge,
                title = "No employees added",
                subtitle = "Store pump attendants, cashiers, and supervisor details locally on device.",
                actionLabel = "Add Employee",
                onAction = {
                  editingEmployeeId = null
                  showSheet = true
                },
              )
            }
          } else {
            items(filtered, key = { it.id }) { employee ->
              EmployeeCard(
                employee = employee,
                currencySymbol = currencySymbol,
                onClick = { viewingEmployee = employee },
                onEdit = {
                  editingEmployeeId = employee.id
                  showSheet = true
                },
                onDelete = { deletingEmployee = employee },
                onNotify = onNotify,
              )
            }
          }

          item { Spacer(modifier = Modifier.height(72.dp)) }
        }
      }
    }
  }

  if (viewingEmployee != null) {
    val target = viewingEmployee!!
    WorkerDetailsDialog(
      employee = target,
      currencySymbol = currencySymbol,
      onCall =
        if (target.phone.isNotBlank()) {
          {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${target.phone}"))
            runCatching { context.startActivity(intent) }
              .onFailure { onNotify("No dialer app available") }
          }
        } else null,
      onEdit = {
        viewingEmployee = null
        editingEmployeeId = target.id
        showSheet = true
      },
      onDismiss = { viewingEmployee = null },
    )
  }

  if (showSheet) {
    AddEditEmployeeSheet(
      existingEmployee = editingEmployee,
      currencySymbol = currencySymbol,
      onSave = { name, phone, role, salary, cycle, status, photoPath ->
        onSaveEmployee(
          editingEmployee?.id,
          name,
          phone,
          role,
          salary,
          cycle,
          status,
          photoPath,
          editingEmployee?.joinedDateMillis,
        )
      },
      onDismiss = {
        showSheet = false
        editingEmployeeId = null
      },
    )
  }

  if (deletingEmployee != null) {
    val target = deletingEmployee!!
    ConfirmDeleteDialog(
      title = "Remove Employee?",
      message = "Remove ${target.name} (${target.role}) from staff records?",
      onConfirm = {
        scope.launch {
          withContext(Dispatchers.IO) {
            WorkerPhotoUtils.deleteWorkerPhotoFile(context, target.photoPath)
          }
          onDeleteEmployee(target)
          deletingEmployee = null
        }
      },
      onDismiss = { deletingEmployee = null },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmployeeCard(
  employee: EmployeeEntity,
  currencySymbol: String,
  onClick: () -> Unit,
  onEdit: () -> Unit,
  onDelete: () -> Unit,
  onNotify: (String) -> Unit,
) {
  val context = LocalContext.current
  val themeColors = FuelDeskTheme.colors
  val (statusColor, statusBg) =
    when (employee.status) {
      EmployeeStatus.ACTIVE -> themeColors.successAccent to themeColors.successSoft
      EmployeeStatus.ON_LEAVE -> themeColors.warningAccent to themeColors.warningSoft
      EmployeeStatus.INACTIVE -> themeColors.errorAccent to themeColors.errorSoft
    }

  ModernCard(
    modifier = Modifier.fillMaxWidth(),
    cornerRadius = 18.dp,
    onClick = onClick,
  ) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
      val stackActions = maxWidth < 360.dp

      val avatar: @Composable () -> Unit = {
        WorkerAvatar(
          name = employee.name,
          photoPath = employee.photoPath,
          size = 46.dp,
          textStyle = MaterialTheme.typography.titleMedium,
        )
      }

      val infoColumn: @Composable (Modifier) -> Unit = { colModifier ->
        Column(modifier = colModifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = employee.name,
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.align(Alignment.CenterVertically),
            )
            Surface(
              color = statusBg,
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier.align(Alignment.CenterVertically),
            ) {
              Text(
                text = employee.status.displayName,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = statusColor,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
              )
            }
          }
          Text(
            text =
              "${employee.role} • ${FormatUtils.formatCurrency(employee.salaryAmount, currencySymbol)} / ${employee.salaryCycle}",
            style = MaterialTheme.typography.bodySmall.merge(NumericFigureStyle),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (employee.phone.isNotBlank()) {
            Text(
              text = employee.phone,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      val actionsRow: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
          if (employee.phone.isNotBlank()) {
            IconButton(
              onClick = {
                val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${employee.phone}"))
                runCatching { context.startActivity(intent) }
                  .onFailure { onNotify("No dialer app available") }
              },
              modifier = Modifier.size(44.dp),
            ) {
              Icon(
                imageVector = Icons.Default.Call,
                contentDescription = "Call ${employee.name}",
                modifier = Modifier.size(18.dp),
                tint = themeColors.successAccent,
              )
            }
          }
          IconButton(onClick = onEdit, modifier = Modifier.size(44.dp)) {
            Icon(
              imageVector = Icons.Default.Edit,
              contentDescription = "Edit Employee",
              modifier = Modifier.size(18.dp),
              tint = themeColors.dieselAccent,
            )
          }
          IconButton(onClick = onDelete, modifier = Modifier.size(44.dp)) {
            Icon(
              imageVector = Icons.Default.DeleteOutline,
              contentDescription = "Delete Employee",
              modifier = Modifier.size(18.dp),
              tint = themeColors.errorAccent,
            )
          }
        }
      }

      if (stackActions) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            avatar()
            infoColumn(Modifier.weight(1f))
          }
          Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            actionsRow()
          }
        }
      } else {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          avatar()
          infoColumn(Modifier.weight(1f))
          actionsRow()
        }
      }
    }
  }
}

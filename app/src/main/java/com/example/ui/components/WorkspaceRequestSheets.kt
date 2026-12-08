package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.AccessRequestSource
import com.example.data.model.MemberPermissions
import com.example.data.model.PumpAccessRequest
import com.example.data.model.PumpMembershipSummary
import com.example.data.model.PumpRole
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.FuelDeskTheme

@Composable
internal fun PermissionsSwitchList(
  permissions: MemberPermissions,
  onPermissionsChange: (MemberPermissions) -> Unit,
  tagPrefix: String,
) {
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    PermissionSwitchRow(
      label = "Record & Manage Sales",
      checked = permissions.canRecordSales,
      onCheckedChange = { onPermissionsChange(permissions.copy(canRecordSales = it)) },
      tag = "${tagPrefix}_perm_sales",
    )
    PermissionSwitchRow(
      label = "Manage Fuel Stock & Deliveries",
      checked = permissions.canManageStock,
      onCheckedChange = { onPermissionsChange(permissions.copy(canManageStock = it)) },
      tag = "${tagPrefix}_perm_stock",
    )
    PermissionSwitchRow(
      label = "Manage Expenses",
      checked = permissions.canManageExpenses,
      onCheckedChange = { onPermissionsChange(permissions.copy(canManageExpenses = it)) },
      tag = "${tagPrefix}_perm_expenses",
    )
    PermissionSwitchRow(
      label = "Manage Credit Accounts",
      checked = permissions.canManageCredit,
      onCheckedChange = { onPermissionsChange(permissions.copy(canManageCredit = it)) },
      tag = "${tagPrefix}_perm_credit",
    )
    PermissionSwitchRow(
      label = "View Reports & Daily Closing",
      checked = permissions.canViewReports,
      onCheckedChange = { onPermissionsChange(permissions.copy(canViewReports = it)) },
      tag = "${tagPrefix}_perm_reports",
    )
    PermissionSwitchRow(
      label = "View Fuel Earnings & Profit",
      checked = permissions.canViewProfit,
      onCheckedChange = { onPermissionsChange(permissions.copy(canViewProfit = it)) },
      tag = "${tagPrefix}_perm_profit",
    )
    PermissionSwitchRow(
      label = "Manage Staff & Employees",
      checked = permissions.canManageEmployees,
      onCheckedChange = { onPermissionsChange(permissions.copy(canManageEmployees = it)) },
      tag = "${tagPrefix}_perm_employees",
    )
    PermissionSwitchRow(
      label = "Manage Station Settings & Tank Config",
      checked = permissions.canManageSettings,
      onCheckedChange = { onPermissionsChange(permissions.copy(canManageSettings = it)) },
      tag = "${tagPrefix}_perm_settings",
    )
  }
}

@Composable
private fun PermissionSwitchRow(
  label: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  tag: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.weight(1f).padding(end = 8.dp),
    )
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(tag),
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewAccessRequestBottomSheet(
  request: PumpAccessRequest,
  isBusy: Boolean,
  isOnline: Boolean,
  onApprove: (role: PumpRole, permissions: MemberPermissions) -> Unit,
  onReject: () -> Unit,
  onDismiss: () -> Unit,
) {
  val themeColors = FuelDeskTheme.colors
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  var selectedRole by remember(request.requestId) {
    mutableStateOf(request.resolvedRequestedRole())
  }
  var permissions by remember(request.requestId) {
    mutableStateOf(MemberPermissions.defaultForRole(request.resolvedRequestedRole()))
  }

  ModalBottomSheet(
    onDismissRequest = { if (!isBusy) onDismiss() },
    sheetState = sheetState,
    containerColor = themeColors.cardContainer,
    modifier = Modifier.testTag("review_access_request_sheet"),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "Review Join Request",
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
      )

      Surface(
        shape = RoundedCornerShape(16.dp),
        color = themeColors.pillFill,
        border = BorderStroke(1.dp, themeColors.cardBorder),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Box(
            modifier =
              Modifier.size(44.dp).clip(CircleShape).background(themeColors.petrolSoft),
            contentAlignment = Alignment.Center,
          ) {
            if (!request.requesterPhotoUrl.isNullOrBlank()) {
              AsyncImage(
                model = request.requesterPhotoUrl,
                contentDescription = "${request.requesterName} photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape),
              )
            } else {
              Text(
                text = request.requesterName.firstOrNull()?.uppercaseChar()?.toString() ?: "U",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = themeColors.petrolAccent,
              )
            }
          }
          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Text(
              text = request.requesterName.ifBlank { "Google User" },
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = request.requesterEmail,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            val sourceLabel =
              if (request.resolvedSource() == AccessRequestSource.QR_CODE) {
                "Via QR Code"
              } else {
                "Via Petrol Pump ID"
              }
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                imageVector = Icons.Default.QrCode2,
                contentDescription = null,
                tint = themeColors.dieselAccent,
                modifier = Modifier.size(14.dp),
              )
              Text(
                text = sourceLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = themeColors.dieselAccent,
              )
            }
          }
        }
      }

      if (!request.note.isNullOrBlank()) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = themeColors.dieselSoft.copy(alpha = 0.65f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = "Message: \"${request.note}\"",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(10.dp),
          )
        }
      }

      Text(
        text = "Assign Role",
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        FilterChip(
          selected = selectedRole == PumpRole.WORKER,
          onClick = {
            selectedRole = PumpRole.WORKER
            permissions = MemberPermissions.workerDefaults()
          },
          label = { Text("Worker") },
          modifier = Modifier.weight(1f).testTag("review_role_worker"),
        )
        FilterChip(
          selected = selectedRole == PumpRole.MANAGER,
          onClick = {
            selectedRole = PumpRole.MANAGER
            permissions = MemberPermissions.managerDefaults()
          },
          label = { Text("Manager") },
          modifier = Modifier.weight(1f).testTag("review_role_manager"),
        )
      }

      HorizontalDivider(color = themeColors.divider)

      Text(
        text = "Module Permissions",
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
      )
      PermissionsSwitchList(
        permissions = permissions,
        onPermissionsChange = { permissions = it },
        tagPrefix = "review_request",
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
          onClick = onReject,
          enabled = !isBusy && isOnline,
          modifier =
            Modifier.weight(1f).heightIn(min = 48.dp).testTag("review_reject_button"),
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.5f)),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonAlert),
        ) {
          Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Reject")
        }
        Button(
          onClick = { onApprove(selectedRole, permissions) },
          enabled = !isBusy && isOnline,
          modifier =
            Modifier.weight(1.35f).heightIn(min = 48.dp).testTag("review_approve_button"),
          shape = RoundedCornerShape(14.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = themeColors.petrolAccent,
              contentColor = Color.White,
            ),
        ) {
          if (isBusy) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              color = Color.White,
              strokeWidth = 2.dp,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Processing...")
          } else {
            Icon(
              Icons.Default.CheckCircle,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Approve Access")
          }
        }
      }

      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwitchPumpBottomSheet(
  currentPumpId: String?,
  memberships: List<PumpMembershipSummary>,
  isSwitching: Boolean,
  isOnline: Boolean,
  onSelectPump: (String) -> Unit,
  onJoinAnotherPumpClick: () -> Unit,
  onDismiss: () -> Unit,
) {
  val themeColors = FuelDeskTheme.colors
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  ModalBottomSheet(
    onDismissRequest = { if (!isSwitching) onDismiss() },
    sheetState = sheetState,
    containerColor = themeColors.cardContainer,
    modifier = Modifier.testTag("switch_pump_sheet"),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Default.SwapHoriz,
          contentDescription = null,
          tint = themeColors.petrolAccent,
        )
        Text(
          text = "Your Petrol Pump Workspaces",
          style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        )
      }
      Text(
        text = "Switch between petrol pumps linked to your Google account or request access to another station.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      if (memberships.isEmpty()) {
        Text(
          text = "No additional linked petrol pumps yet.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        memberships.forEach { membership ->
          val isCurrent = membership.pumpId == currentPumpId
          val roleLabel = PumpRole.fromFirestore(membership.role)?.displayName ?: membership.role
          ModernCard(
            cornerRadius = 16.dp,
            borderColor =
              if (isCurrent) themeColors.petrolAccent else themeColors.cardBorder,
            containerColor =
              if (isCurrent) themeColors.petrolSoft.copy(alpha = 0.55f) else themeColors.pillFill,
            onClick = {
              if (!isCurrent && !isSwitching && isOnline) {
                onSelectPump(membership.pumpId)
              }
            },
            modifier =
              Modifier.fillMaxWidth().testTag("switch_pump_option_${membership.pumpId}"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(14.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Box(
                modifier =
                  Modifier.size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(themeColors.petrolSoft),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Default.LocalGasStation,
                  contentDescription = null,
                  tint = themeColors.petrolAccent,
                  modifier = Modifier.size(20.dp),
                )
              }
              Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
              ) {
                Text(
                  text = membership.pumpName.ifBlank { membership.pumpId },
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                  color = MaterialTheme.colorScheme.onSurface,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "${membership.pumpId} • $roleLabel",
                  style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              if (isCurrent) {
                Surface(
                  shape = RoundedCornerShape(999.dp),
                  color = themeColors.petrolAccent,
                ) {
                  Text(
                    text = "Active",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                  )
                }
              } else if (isSwitching) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
              }
            }
          }
        }
      }

      OutlinedButton(
        onClick = onJoinAnotherPumpClick,
        enabled = !isSwitching,
        modifier =
          Modifier.fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("switch_sheet_join_another_button"),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, themeColors.dieselAccent.copy(alpha = 0.5f)),
        colors =
          ButtonDefaults.outlinedButtonColors(
            containerColor = themeColors.dieselSoft,
            contentColor = themeColors.dieselAccent,
          ),
      ) {
        Icon(
          Icons.Default.AddCircleOutline,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text("Join Another Petrol Pump (QR / Pump ID)")
      }

      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}

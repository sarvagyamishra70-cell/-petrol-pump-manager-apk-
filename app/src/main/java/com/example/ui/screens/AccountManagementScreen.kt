package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.HowToReg
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AccessRequestSource
import com.example.data.model.AccessRequestStatus
import com.example.data.model.MemberPermissions
import com.example.data.model.PetrolPump
import com.example.data.model.PetrolPumpSanitizer
import com.example.data.model.PumpAccessRequest
import com.example.data.model.PumpMember
import com.example.data.model.PumpQrInvitation
import com.example.data.model.PumpRole
import com.example.data.remote.SyncStatusUiState
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.FuelDeskBackdrop
import com.example.ui.components.JoinPumpSheet
import com.example.ui.components.ModernCard
import com.example.ui.components.ModernSectionHeader
import com.example.ui.components.ModernTopAppBar
import com.example.ui.components.OwnerQrShareBottomSheet
import com.example.ui.components.PermissionsSwitchList
import com.example.ui.components.ReviewAccessRequestBottomSheet
import com.example.ui.components.SwitchPumpBottomSheet
import com.example.ui.components.SyncStatusDetailCard
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.FuelDeskTheme
import com.example.ui.viewmodel.PumpWorkspaceUiState
import com.example.util.DateTimeUtils

private enum class AccountSectionFilter(val label: String) {
  ALL("All"),
  REQUESTS("Requests"),
  MEMBERS("Members"),
  PERMISSIONS("Permissions"),
  PUMP_INFO("Pump Info"),
}

@Composable
fun AccountManagementScreen(
  uiState: PumpWorkspaceUiState,
  onUpdateMemberAccess: (
    targetUid: String,
    newRole: PumpRole,
    newPermissions: MemberPermissions,
    newStatus: String,
  ) -> Unit,
  onRemoveMember: (String) -> Unit,
  onUpdatePumpDetails: (pumpName: String, address: String?, contactNumber: String?) -> Unit,
  onCopyPumpId: (String) -> Unit,
  onDismissError: () -> Unit,
  onNavigateBack: () -> Unit,
  syncStatus: SyncStatusUiState = SyncStatusUiState(),
  onRetrySync: () -> Unit = {},
  onGenerateQrCode: (PumpRole, MemberPermissions, Long) -> Unit = { _, _, _ -> },
  onRegenerateQrCode: (PumpRole, MemberPermissions, Long) -> Unit = { _, _, _ -> },
  onRevokeQrCode: (String) -> Unit = {},
  onApproveAccessRequest: (PumpAccessRequest, PumpRole, MemberPermissions) -> Unit = { _, _, _ -> },
  onRejectAccessRequest: (String) -> Unit = {},
  onLookupJoinInput: (String) -> Unit = {},
  onClearJoinPreview: () -> Unit = {},
  onSubmitJoinRequest: (String?, () -> Unit) -> Unit = { _, _ -> },
  onSwitchActivePump: (String, () -> Unit) -> Unit = { _, _ -> },
  onCopyJoinLink: (String) -> Unit = {},
  onNotify: (String) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val themeColors = FuelDeskTheme.colors
  val pump = uiState.linkedPump
  val isOwner = uiState.isOwner

  var activeFilter by rememberSaveable { mutableStateOf(AccountSectionFilter.ALL) }
  var showQrShareSheet by remember { mutableStateOf(false) }
  var showSwitchPumpSheet by remember { mutableStateOf(false) }
  var showJoinPumpSheet by remember { mutableStateOf(false) }
  var reviewingRequest by remember { mutableStateOf<PumpAccessRequest?>(null) }
  var editingMember by remember { mutableStateOf<PumpMember?>(null) }
  var memberToRemove by remember { mutableStateOf<PumpMember?>(null) }
  var showEditPumpSheet by remember { mutableStateOf(false) }

  val activeMemberCount = uiState.members.count { it.memberIsActive() }
  val totalMemberCount = uiState.members.size.coerceAtLeast(if (pump != null) 1 else 0)
  val pendingRequests = uiState.ownerAccessRequests.filter { it.resolvedStatus() == AccessRequestStatus.PENDING }
  val reviewedRequests = uiState.ownerAccessRequests.filter { it.resolvedStatus() != AccessRequestStatus.PENDING }
  val pendingRequestCount = pendingRequests.size
  val ownerMember = uiState.members.firstOrNull { it.resolvedRole() == PumpRole.OWNER }
  val ownerSummary =
    when {
      ownerMember != null && ownerMember.email.isNotBlank() ->
        "${ownerMember.name} (${ownerMember.email})"
      ownerMember != null -> ownerMember.name
      isOwner && uiState.userName.isNotBlank() ->
        if (uiState.userEmail.isNotBlank()) "${uiState.userName} (${uiState.userEmail})"
        else uiState.userName
      else -> "Registered Petrol Pump Owner"
    }

  FuelDeskBackdrop(
    modifier = modifier.fillMaxSize().testTag("account_management_screen")
  ) {
    Scaffold(
      containerColor = Color.Transparent,
      contentWindowInsets = WindowInsets(0, 0, 0, 0),
      topBar = {
        ModernTopAppBar(
          title = "Account Management",
          onNavigateBack = onNavigateBack,
        )
      },
    ) { innerPadding ->
      Box(
        modifier = Modifier.fillMaxSize().padding(innerPadding).consumeWindowInsets(innerPadding),
        contentAlignment = Alignment.TopCenter,
      ) {
        if (pump == null) {
          ModernCard(
            cornerRadius = 20.dp,
            modifier = Modifier.padding(16.dp).fillMaxWidth().widthIn(max = 560.dp),
          ) {
            Column(
              modifier = Modifier.padding(20.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = "No Cloud Petrol Pump Linked",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              )
              Text(
                text = "Sign in with Google and register or join a petrol pump workspace to manage team members and permissions.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          return@Box
        }

        LazyColumn(
          modifier =
            Modifier.fillMaxSize()
              .widthIn(max = 780.dp)
              .testTag("account_management_list"),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          // Header / Summary Card
          item {
            AccountSummaryHeaderCard(
              pump = pump,
              ownerSummary = ownerSummary,
              totalMembers = totalMemberCount,
              activeMembers = activeMemberCount,
              pendingRequests = pendingRequestCount,
              membershipCount = uiState.availableMemberships.size,
              isOwner = isOwner,
              currentRole = uiState.memberRole,
              isOnline = uiState.isOnline,
              onCopyPumpId = { onCopyPumpId(pump.pumpId) },
              onShareQrClick = { showQrShareSheet = true },
              onSwitchPumpClick = { showSwitchPumpSheet = true },
              onJoinAnotherPumpClick = {
                onClearJoinPreview()
                showJoinPumpSheet = true
              },
            )
          }

          if (syncStatus.isCloudWorkspace) {
            item {
              SyncStatusDetailCard(
                syncStatus = syncStatus,
                onRetrySync = onRetrySync,
              )
            }
          }

          if (!isOwner) {
            item {
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = themeColors.dieselSoft,
                border = BorderStroke(1.dp, themeColors.dieselAccent.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth().testTag("acct_readonly_banner"),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "Read only notice",
                    tint = themeColors.dieselAccent,
                    modifier = Modifier.size(18.dp),
                  )
                  Text(
                    text =
                      "View-only access: Only the Petrol Pump Owner can approve join requests, change permissions, or edit pump details.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                }
              }
            }
          }

          if (!uiState.errorMessage.isNullOrBlank()) {
            item {
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = themeColors.errorSoft,
                border = BorderStroke(1.dp, themeColors.errorAccent.copy(alpha = 0.45f)),
                modifier =
                  Modifier.fillMaxWidth()
                    .semantics(mergeDescendants = true) {}
                    .testTag("acct_error_banner"),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    imageVector = Icons.Default.ErrorOutline,
                    contentDescription = "Account management error",
                    tint = themeColors.errorAccent,
                    modifier = Modifier.size(18.dp),
                  )
                  Text(
                    text = uiState.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = themeColors.errorAccent,
                    modifier = Modifier.weight(1f),
                  )
                  TextButton(onClick = onDismissError) { Text("Dismiss") }
                }
              }
            }
          }

          // Section Filter Row
          item {
            LazyRow(
              modifier = Modifier.fillMaxWidth().testTag("acct_section_filter_row"),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              items(AccountSectionFilter.entries) { filter ->
                FilterChip(
                  selected = activeFilter == filter,
                  onClick = { activeFilter = filter },
                  label = {
                    if (filter == AccountSectionFilter.REQUESTS && isOwner && pendingRequestCount > 0) {
                      Text("Requests ($pendingRequestCount)")
                    } else {
                      Text(filter.label)
                    }
                  },
                  modifier = Modifier.testTag("acct_filter_${filter.name.lowercase()}"),
                )
              }
            }
          }

          // SECTION 0: JOIN REQUESTS & QR PASS (OWNER)
          if (isOwner && (activeFilter == AccountSectionFilter.ALL || activeFilter == AccountSectionFilter.REQUESTS)) {
            item {
              ModernSectionHeader(
                title = "Join Requests & QR Pass",
                icon = Icons.Default.HowToReg,
                iconTint = themeColors.petrolAccent,
                modifier = Modifier.testTag("acct_section_requests"),
              )
            }
            item {
              OwnerQrPassStatusCard(
                activeQr = uiState.activeQrInvitation,
                onOpenQrSheet = { showQrShareSheet = true },
              )
            }
            if (pendingRequests.isEmpty() && reviewedRequests.isEmpty()) {
              item {
                ModernCard(cornerRadius = 18.dp) {
                  Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    Text(
                      text = "No Join Requests Yet",
                      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                      text =
                        "When staff scan your QR code or enter ${pump.pumpId}, their approval requests will appear here.",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            } else {
              items(pendingRequests, key = { "req_pending_${it.requestId}" }) { req ->
                OwnerAccessRequestCard(
                  request = req,
                  isBusy = uiState.processingRequestId == req.requestId,
                  isOnline = uiState.isOnline,
                  onReview = { reviewingRequest = req },
                  onReject = { onRejectAccessRequest(req.requestId) },
                )
              }
              items(reviewedRequests.take(5), key = { "req_hist_${it.requestId}" }) { req ->
                OwnerAccessRequestCard(
                  request = req,
                  isBusy = uiState.processingRequestId == req.requestId,
                  isOnline = uiState.isOnline,
                  onReview = {},
                  onReject = {},
                )
              }
            }
          }

          // SECTION 1: MEMBERS
          if (activeFilter == AccountSectionFilter.ALL || activeFilter == AccountSectionFilter.MEMBERS) {
            item {
              ModernSectionHeader(
                title = "Members ($totalMemberCount)",
                icon = Icons.Default.Group,
                iconTint = themeColors.petrolAccent,
                modifier = Modifier.testTag("acct_section_members"),
              )
            }
            if (uiState.members.isEmpty()) {
              item {
                ModernCard(cornerRadius = 16.dp) {
                  Text(
                    text = "Loading members list...",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                  )
                }
              }
            } else {
              items(uiState.members, key = { "member_${it.uid}" }) { member ->
                val isSelfOwner =
                  member.uid == uiState.userId || member.resolvedRole() == PumpRole.OWNER
                val canManageMember = isOwner && !isSelfOwner && uiState.isOnline
                MemberAccountCard(
                  member = member,
                  isCurrentUser = member.uid == uiState.userId,
                  canManage = isOwner && !isSelfOwner,
                  isEnabled = canManageMember && uiState.updatingMemberUid != member.uid,
                  isBusy = uiState.updatingMemberUid == member.uid,
                  onEditAccess = { editingMember = member },
                  onToggleActive = {
                    val nextStatus = if (member.memberIsActive()) "INACTIVE" else "ACTIVE"
                    onUpdateMemberAccess(
                      member.uid,
                      member.resolvedRole(),
                      member.resolvedPermissions(),
                      nextStatus,
                    )
                  },
                  onRemove = { memberToRemove = member },
                )
              }
            }
          }

          // SECTION 2: PERMISSIONS
          if (activeFilter == AccountSectionFilter.ALL || activeFilter == AccountSectionFilter.PERMISSIONS) {
            item {
              ModernSectionHeader(
                title = "Permissions",
                icon = Icons.Default.Security,
                iconTint = themeColors.successAccent,
                modifier = Modifier.testTag("acct_section_permissions"),
              )
            }
            item {
              PermissionsOverviewCard(
                currentRole = uiState.memberRole ?: PumpRole.WORKER,
                permissions = uiState.effectivePermissions,
                isOwner = isOwner,
                nonOwnerMembers = uiState.members.filter { it.resolvedRole() != PumpRole.OWNER },
                onSelectMemberToEdit = { editingMember = it },
              )
            }
          }

          // SECTION 4: PETROL PUMP INFORMATION
          if (activeFilter == AccountSectionFilter.ALL || activeFilter == AccountSectionFilter.PUMP_INFO) {
            item {
              ModernSectionHeader(
                title = "Petrol Pump Information",
                icon = Icons.Default.Storefront,
                iconTint = themeColors.petrolAccent,
                modifier = Modifier.testTag("acct_section_pump_info"),
              )
            }
            item {
              PumpInfoSummaryCard(
                pump = pump,
                ownerSummary = ownerSummary,
                isOwner = isOwner,
                isOnline = uiState.isOnline,
                onCopyPumpId = { onCopyPumpId(pump.pumpId) },
                onEditPumpClick = { showEditPumpSheet = true },
              )
            }
          }

          item { Spacer(modifier = Modifier.height(16.dp)) }
        }
      }
    }
  }

  val targetMember = editingMember
  if (targetMember != null && isOwner) {
    EditMemberAccessBottomSheet(
      member = targetMember,
      isBusy = uiState.updatingMemberUid == targetMember.uid,
      onSave = { role, perms, status ->
        onUpdateMemberAccess(targetMember.uid, role, perms, status)
        editingMember = null
      },
      onDismiss = { editingMember = null },
    )
  }

  val removeTarget = memberToRemove
  if (removeTarget != null && isOwner) {
    ConfirmDeleteDialog(
      title = "Remove ${removeTarget.name}?",
      message =
        "This member will immediately lose access to ${pump?.pumpName ?: "this petrol pump"}. They can submit a new join request via QR code or Pump ID later if needed.",
      confirmLabel = "Remove Member",
      onConfirm = {
        onRemoveMember(removeTarget.uid)
        memberToRemove = null
      },
      onDismiss = { memberToRemove = null },
    )
  }

  if (showEditPumpSheet && pump != null && isOwner) {
    EditPumpInfoBottomSheet(
      pump = pump,
      isUpdating = uiState.isUpdatingDetails,
      onSave = { name, addr, contact ->
        onUpdatePumpDetails(name, addr, contact)
        showEditPumpSheet = false
      },
      onDismiss = { if (!uiState.isUpdatingDetails) showEditPumpSheet = false },
    )
  }

  if (showQrShareSheet && pump != null && isOwner) {
    OwnerQrShareBottomSheet(
      pump = pump,
      activeQr = uiState.activeQrInvitation,
      isBusy = uiState.isGeneratingQr,
      isOnline = uiState.isOnline,
      onGenerateQr = onGenerateQrCode,
      onRegenerateQr = onRegenerateQrCode,
      onRevokeQr = onRevokeQrCode,
      onCopyPumpId = onCopyPumpId,
      onCopyJoinLink = onCopyJoinLink,
      onNotify = onNotify,
      onDismiss = { if (!uiState.isGeneratingQr) showQrShareSheet = false },
    )
  }

  val reqTarget = reviewingRequest
  if (reqTarget != null && isOwner) {
    ReviewAccessRequestBottomSheet(
      request = reqTarget,
      isBusy = uiState.processingRequestId == reqTarget.requestId,
      isOnline = uiState.isOnline,
      onApprove = { role, perms ->
        onApproveAccessRequest(reqTarget, role, perms)
        reviewingRequest = null
      },
      onReject = {
        onRejectAccessRequest(reqTarget.requestId)
        reviewingRequest = null
      },
      onDismiss = { reviewingRequest = null },
    )
  }

  if (showSwitchPumpSheet) {
    SwitchPumpBottomSheet(
      currentPumpId = pump?.pumpId,
      memberships = uiState.availableMemberships,
      isSwitching = uiState.isSwitchingPump,
      isOnline = uiState.isOnline,
      onSelectPump = { targetId ->
        onSwitchActivePump(targetId) {
          showSwitchPumpSheet = false
        }
      },
      onJoinAnotherPumpClick = {
        showSwitchPumpSheet = false
        onClearJoinPreview()
        showJoinPumpSheet = true
      },
      onDismiss = { if (!uiState.isSwitchingPump) showSwitchPumpSheet = false },
    )
  }

  if (showJoinPumpSheet) {
    JoinPumpSheet(
      initialOpenScanner = false,
      joinPreview = uiState.joinPreview,
      isSubmitting = uiState.isSubmittingAccessRequest,
      isOnline = uiState.isOnline,
      onLookupInput = onLookupJoinInput,
      onClearPreview = onClearJoinPreview,
      onSubmitRequest = { note ->
        onSubmitJoinRequest(note) {
          showJoinPumpSheet = false
        }
      },
      onNotify = onNotify,
      onDismiss = {
        if (!uiState.isSubmittingAccessRequest) {
          onClearJoinPreview()
          showJoinPumpSheet = false
        }
      },
    )
  }
}

@Composable
private fun AccountSummaryHeaderCard(
  pump: PetrolPump,
  ownerSummary: String,
  totalMembers: Int,
  activeMembers: Int,
  pendingRequests: Int,
  membershipCount: Int,
  isOwner: Boolean,
  currentRole: PumpRole?,
  isOnline: Boolean,
  onCopyPumpId: () -> Unit,
  onShareQrClick: () -> Unit,
  onSwitchPumpClick: () -> Unit,
  onJoinAnotherPumpClick: () -> Unit,
) {
  val themeColors = FuelDeskTheme.colors

  ModernCard(
    cornerRadius = 22.dp,
    modifier = Modifier.fillMaxWidth().testTag("acct_summary_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = pump.pumpName,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("acct_pump_name"),
          )
          Text(
            text = "Owner: $ownerSummary",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = if (isOwner) themeColors.petrolSoft else themeColors.dieselSoft,
          border =
            BorderStroke(
              1.dp,
              (if (isOwner) themeColors.petrolAccent else themeColors.dieselAccent).copy(alpha = 0.35f),
            ),
        ) {
          Text(
            text = currentRole?.displayName ?: "Member",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = if (isOwner) themeColors.petrolAccent else themeColors.dieselAccent,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }

      Surface(
        shape = RoundedCornerShape(14.dp),
        color = themeColors.pillFill,
        border = BorderStroke(1.dp, themeColors.cardBorder),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Petrol Pump ID",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = pump.pumpId,
              style =
                MaterialTheme.typography.titleSmall.copy(
                  fontWeight = FontWeight.ExtraBold,
                  fontFamily = FontFamily.Monospace,
                ),
              color = themeColors.dieselAccent,
              modifier = Modifier.testTag("acct_pump_id"),
            )
          }
          IconButton(
            onClick = onCopyPumpId,
            modifier = Modifier.size(48.dp).testTag("acct_copy_pump_id_button"),
          ) {
            Icon(
              imageVector = Icons.Default.ContentCopy,
              contentDescription = "Copy Petrol Pump ID",
              tint = themeColors.dieselAccent,
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        SummaryStatPill(
          label = "Total",
          value = totalMembers.toString(),
          accent = themeColors.dieselAccent,
          soft = themeColors.dieselSoft,
          modifier = Modifier.weight(1f).testTag("acct_total_members_count"),
        )
        SummaryStatPill(
          label = "Active",
          value = activeMembers.toString(),
          accent = themeColors.successAccent,
          soft = themeColors.successSoft,
          modifier = Modifier.weight(1f).testTag("acct_active_members_count"),
        )
        if (isOwner) {
          SummaryStatPill(
            label = "Requests",
            value = pendingRequests.toString(),
            accent = themeColors.dieselAccent,
            soft = themeColors.dieselSoft,
            modifier = Modifier.weight(1f).testTag("acct_pending_requests_count"),
          )
        }
      }

      if (isOwner) {
        OutlinedButton(
          onClick = onShareQrClick,
          modifier =
            Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("acct_share_qr_button"),
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, themeColors.dieselAccent.copy(alpha = 0.55f)),
          colors =
            ButtonDefaults.outlinedButtonColors(
              containerColor = themeColors.dieselSoft,
              contentColor = themeColors.dieselAccent,
            ),
        ) {
          Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Share Official QR Code", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (membershipCount > 1) {
          OutlinedButton(
            onClick = onSwitchPumpClick,
            modifier =
              Modifier.weight(1f).heightIn(min = 48.dp).testTag("acct_switch_pump_button"),
            shape = RoundedCornerShape(14.dp),
          ) {
            Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Switch Pump ($membershipCount)", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
        OutlinedButton(
          onClick = onJoinAnotherPumpClick,
          modifier =
            Modifier.weight(1f).heightIn(min = 48.dp).testTag("acct_join_another_pump_button"),
          shape = RoundedCornerShape(14.dp),
        ) {
          Icon(
            Icons.Default.AddCircleOutline,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("Join Pump", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }
    }
  }
}

@Composable
private fun OwnerQrPassStatusCard(
  activeQr: PumpQrInvitation?,
  onOpenQrSheet: () -> Unit,
) {
  val themeColors = FuelDeskTheme.colors
  ModernCard(
    cornerRadius = 18.dp,
    modifier = Modifier.fillMaxWidth().testTag("acct_qr_status_card"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier =
          Modifier.size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (activeQr != null) themeColors.petrolSoft else themeColors.pillFill),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Default.QrCode2,
          contentDescription = null,
          tint = if (activeQr != null) themeColors.petrolAccent else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(24.dp),
        )
      }
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text =
            if (activeQr != null) "Official QR Pass Active"
            else "No Active QR Join Code",
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        )
        Text(
          text =
            if (activeQr != null) {
              val exp =
                activeQr.expiresAt?.toDate()?.time?.let { DateTimeUtils.formatDate(it) } ?: "Active"
              "Default Role: ${activeQr.resolvedRole().displayName} • Expires $exp"
            } else {
              "Generate a QR code so staff can scan and request to join."
            },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      OutlinedButton(
        onClick = onOpenQrSheet,
        modifier = Modifier.heightIn(min = 48.dp).testTag("acct_manage_qr_button"),
        shape = RoundedCornerShape(12.dp),
      ) {
        Text(if (activeQr != null) "View QR" else "Create")
      }
    }
  }
}

@Composable
private fun OwnerAccessRequestCard(
  request: PumpAccessRequest,
  isBusy: Boolean,
  isOnline: Boolean,
  onReview: () -> Unit,
  onReject: () -> Unit,
) {
  val themeColors = FuelDeskTheme.colors
  val status = request.resolvedStatus()
  val (statusColor, statusBg) =
    when (status) {
      AccessRequestStatus.PENDING -> themeColors.dieselAccent to themeColors.dieselSoft
      AccessRequestStatus.APPROVED -> EmeraldSuccess to EmeraldSuccess.copy(alpha = 0.14f)
      AccessRequestStatus.REJECTED -> CrimsonAlert to CrimsonAlert.copy(alpha = 0.14f)
      AccessRequestStatus.CANCELLED ->
        MaterialTheme.colorScheme.onSurfaceVariant to themeColors.pillFill
    }

  ModernCard(
    cornerRadius = 18.dp,
    modifier = Modifier.fillMaxWidth().testTag("acct_access_request_${request.requestId}"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = request.requesterName.ifBlank { "Google User" },
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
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
        }
        Surface(shape = RoundedCornerShape(999.dp), color = statusBg) {
          Text(
            text = status.displayName,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = statusColor,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }
      Text(
        text =
          if (request.resolvedSource() == AccessRequestSource.QR_CODE) {
            "Requested via QR Code • Default Role: ${request.resolvedRequestedRole().displayName}"
          } else {
            "Requested via Petrol Pump ID"
          },
        style = MaterialTheme.typography.labelSmall,
        color = themeColors.dieselAccent,
      )
      if (!request.note.isNullOrBlank()) {
        Text(
          text = "Note: \"${request.note}\"",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      if (status == AccessRequestStatus.PENDING) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = onReject,
            enabled = !isBusy && isOnline,
            modifier =
              Modifier.weight(1f)
                .heightIn(min = 48.dp)
                .testTag("acct_reject_request_${request.requestId}"),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.5f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonAlert),
          ) {
            Text("Reject")
          }
          Button(
            onClick = onReview,
            enabled = !isBusy && isOnline,
            modifier =
              Modifier.weight(1.3f)
                .heightIn(min = 48.dp)
                .testTag("acct_review_request_${request.requestId}"),
            shape = RoundedCornerShape(12.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = themeColors.petrolAccent,
                contentColor = Color.White,
              ),
          ) {
            Text("Review & Approve")
          }
        }
      }
    }
  }
}

@Composable
private fun SummaryStatPill(
  label: String,
  value: String,
  accent: Color,
  soft: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = soft,
    border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
    modifier = modifier.semantics(mergeDescendants = true) {},
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = value,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
        color = accent,
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MemberAccountCard(
  member: PumpMember,
  isCurrentUser: Boolean,
  canManage: Boolean,
  isEnabled: Boolean,
  isBusy: Boolean,
  onEditAccess: () -> Unit,
  onToggleActive: () -> Unit,
  onRemove: () -> Unit,
) {
  val themeColors = FuelDeskTheme.colors
  val role = member.resolvedRole()
  val active = member.memberIsActive()
  val roleAccent =
    when (role) {
      PumpRole.OWNER -> themeColors.petrolAccent
      PumpRole.MANAGER -> themeColors.dieselAccent
      PumpRole.WORKER -> themeColors.successAccent
    }
  val roleSoft =
    when (role) {
      PumpRole.OWNER -> themeColors.petrolSoft
      PumpRole.MANAGER -> themeColors.dieselSoft
      PumpRole.WORKER -> themeColors.successSoft
    }

  ModernCard(
    cornerRadius = 18.dp,
    modifier = Modifier.fillMaxWidth().testTag("acct_member_card_${member.uid}"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Box(
          modifier = Modifier.size(42.dp).clip(CircleShape).background(roleSoft),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector =
              if (role == PumpRole.OWNER) Icons.Default.AdminPanelSettings else Icons.Default.Badge,
            contentDescription = null,
            tint = roleAccent,
            modifier = Modifier.size(22.dp),
          )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = member.name.ifBlank { "Member" },
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            if (isCurrentUser) {
              Text(
                text = "(You)",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = themeColors.petrolAccent,
              )
            }
          }
          if (member.email.isNotBlank()) {
            Text(
              text = member.email,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        Column(
          horizontalAlignment = Alignment.End,
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = roleSoft,
            border = BorderStroke(1.dp, roleAccent.copy(alpha = 0.3f)),
          ) {
            Text(
              text = role.firestoreValue,
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
              color = roleAccent,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
          }
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (active) themeColors.successSoft else themeColors.errorSoft,
          ) {
            Text(
              text = if (active) "ACTIVE" else "INACTIVE",
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
              color = if (active) themeColors.successAccent else themeColors.errorAccent,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
          }
        }
      }

      if (role != PumpRole.OWNER) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          member.resolvedPermissions().enabledLabels().forEach { label ->
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = themeColors.pillFill,
              border = BorderStroke(1.dp, themeColors.cardBorder),
            ) {
              Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              )
            }
          }
        }
      }

      if (canManage) {
        HorizontalDivider(color = themeColors.divider)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = onEditAccess,
            enabled = isEnabled,
            modifier =
              Modifier.weight(1.2f)
                .heightIn(min = 48.dp)
                .testTag("acct_edit_member_${member.uid}"),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 8.dp),
          ) {
            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Edit Role", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
          OutlinedButton(
            onClick = onToggleActive,
            enabled = isEnabled,
            modifier =
              Modifier.weight(1.1f)
                .heightIn(min = 48.dp)
                .testTag("acct_toggle_status_member_${member.uid}"),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 8.dp),
          ) {
            Icon(
              imageVector = if (active) Icons.Default.Block else Icons.Default.CheckCircle,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = if (active) "Disable" else "Enable",
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          IconButton(
            onClick = onRemove,
            enabled = isEnabled,
            modifier = Modifier.size(48.dp).testTag("acct_remove_member_${member.uid}"),
          ) {
            if (isBusy) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
              Icon(
                imageVector = Icons.Default.DeleteOutline,
                contentDescription = "Remove ${member.name}",
                tint = CrimsonAlert,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun PermissionsOverviewCard(
  currentRole: PumpRole,
  permissions: MemberPermissions,
  isOwner: Boolean,
  nonOwnerMembers: List<PumpMember>,
  onSelectMemberToEdit: (PumpMember) -> Unit,
) {
  val themeColors = FuelDeskTheme.colors
  val rows = permissionRows(permissions)

  ModernCard(cornerRadius = 18.dp, modifier = Modifier.fillMaxWidth()) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = "Your Current Access (${currentRole.displayName})",
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurface,
      )
      rows.forEach { (label, allowed) ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (allowed) themeColors.successSoft else themeColors.pillFill,
          ) {
            Text(
              text = if (allowed) "Allowed" else "Restricted",
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
              color =
                if (allowed) themeColors.successAccent
                else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
            )
          }
        }
      }

      if (isOwner && nonOwnerMembers.isNotEmpty()) {
        HorizontalDivider(color = themeColors.divider)
        Text(
          text = "Tap a team member to customize permissions:",
          style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        nonOwnerMembers.forEach { member ->
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = themeColors.pillFill,
            border = BorderStroke(1.dp, themeColors.cardBorder),
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { onSelectMemberToEdit(member) },
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = member.name,
                  style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                )
                Text(
                  text =
                    "${member.resolvedRole().displayName} • ${member.resolvedPermissions().enabledLabels().size}/8 permissions",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = "Edit ${member.name} permissions",
                tint = themeColors.dieselAccent,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun PumpInfoSummaryCard(
  pump: PetrolPump,
  ownerSummary: String,
  isOwner: Boolean,
  isOnline: Boolean,
  onCopyPumpId: () -> Unit,
  onEditPumpClick: () -> Unit,
) {
  val themeColors = FuelDeskTheme.colors
  ModernCard(cornerRadius = 18.dp, modifier = Modifier.fillMaxWidth()) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      InfoDetailLine("Petrol Pump Name", pump.pumpName)
      InfoDetailLine("Petrol Pump ID", pump.pumpId)
      InfoDetailLine("Owner", ownerSummary)
      InfoDetailLine("Status", pump.status)
      pump.address?.takeIf { it.isNotBlank() }?.let { InfoDetailLine("Address", it) }
      pump.contactNumber?.takeIf { it.isNotBlank() }?.let { InfoDetailLine("Contact", it) }
      pump.createdAt?.toDate()?.time?.let {
        InfoDetailLine("Registered", DateTimeUtils.formatDate(it))
      }

      Row(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = onCopyPumpId,
          modifier = Modifier.weight(1f).heightIn(min = 48.dp),
          shape = RoundedCornerShape(12.dp),
        ) {
          Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Copy ID")
        }
        if (isOwner) {
          OutlinedButton(
            onClick = onEditPumpClick,
            enabled = isOnline,
            modifier =
              Modifier.weight(1.2f)
                .heightIn(min = 48.dp)
                .testTag("acct_edit_pump_button"),
            shape = RoundedCornerShape(12.dp),
          ) {
            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Edit Info")
          }
        }
      }
    }
  }
}

@Composable
private fun InfoDetailLine(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.Top,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.weight(0.42f),
    )
    Text(
      text = value,
      style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
      color = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.weight(0.58f),
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditMemberAccessBottomSheet(
  member: PumpMember,
  isBusy: Boolean,
  onSave: (role: PumpRole, permissions: MemberPermissions, status: String) -> Unit,
  onDismiss: () -> Unit,
) {
  val themeColors = FuelDeskTheme.colors
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  var selectedRole by remember(member.uid) {
    mutableStateOf(
      member.resolvedRole().let { if (it == PumpRole.OWNER) PumpRole.MANAGER else it }
    )
  }
  var permissions by remember(member.uid) { mutableStateOf(member.resolvedPermissions()) }
  var isActive by remember(member.uid) { mutableStateOf(member.memberIsActive()) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = themeColors.cardContainer,
    modifier = Modifier.testTag("edit_member_sheet"),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "Edit Member Access",
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
      )
      Text(
        text = "${member.name} (${member.email})",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Text(
        text = "Role",
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        FilterChip(
          selected = selectedRole == PumpRole.MANAGER,
          onClick = {
            selectedRole = PumpRole.MANAGER
            permissions = MemberPermissions.managerDefaults()
          },
          label = { Text("Manager") },
          modifier = Modifier.weight(1f).testTag("edit_member_role_manager"),
        )
        FilterChip(
          selected = selectedRole == PumpRole.WORKER,
          onClick = {
            selectedRole = PumpRole.WORKER
            permissions = MemberPermissions.workerDefaults()
          },
          label = { Text("Worker") },
          modifier = Modifier.weight(1f).testTag("edit_member_role_worker"),
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Account Active",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
          )
          Text(
            text = "Disable to revoke workspace access without deleting history.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(
          checked = isActive,
          onCheckedChange = { isActive = it },
          modifier = Modifier.testTag("edit_member_active_switch"),
        )
      }

      HorizontalDivider(color = themeColors.divider)

      Text(
        text = "Permissions",
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
      )
      PermissionsSwitchList(
        permissions = permissions,
        onPermissionsChange = { permissions = it },
        tagPrefix = "edit_member",
      )

      Button(
        onClick = {
          onSave(selectedRole, permissions, if (isActive) "ACTIVE" else "INACTIVE")
        },
        enabled = !isBusy,
        modifier =
          Modifier.fillMaxWidth()
            .heightIn(min = 50.dp)
            .testTag("edit_member_save_button"),
        shape = RoundedCornerShape(14.dp),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = themeColors.petrolAccent,
            contentColor = Color.White,
          ),
      ) {
        Text("Save Member Permissions")
      }

      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditPumpInfoBottomSheet(
  pump: PetrolPump,
  isUpdating: Boolean,
  onSave: (pumpName: String, address: String?, contactNumber: String?) -> Unit,
  onDismiss: () -> Unit,
) {
  val themeColors = FuelDeskTheme.colors
  val focusManager = LocalFocusManager.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  var name by remember(pump.pumpId, pump.pumpName) { mutableStateOf(pump.pumpName) }
  var address by remember(pump.pumpId, pump.address) { mutableStateOf(pump.address.orEmpty()) }
  var contact by remember(pump.pumpId, pump.contactNumber) {
    mutableStateOf(pump.contactNumber.orEmpty())
  }
  var nameError by remember { mutableStateOf<String?>(null) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = themeColors.cardContainer,
    modifier = Modifier.testTag("acct_edit_pump_sheet"),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "Edit Petrol Pump Information",
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
      )
      Text(
        text = "Pump ID: ${pump.pumpId} (permanent)",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      OutlinedTextField(
        value = name,
        onValueChange = {
          name = it
          nameError = null
        },
        label = { Text("Petrol Pump Name *") },
        supportingText = nameError?.let { err -> { Text(err, color = CrimsonAlert) } },
        isError = nameError != null,
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
      )
      OutlinedTextField(
        value = address,
        onValueChange = { address = it },
        label = { Text("Address / Location (Optional)") },
        maxLines = 2,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
      )
      OutlinedTextField(
        value = contact,
        onValueChange = { contact = it },
        label = { Text("Contact Number (Optional)") },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
      )
      Button(
        onClick = {
          val err = PetrolPumpSanitizer.validatePumpName(name)
          if (err != null) {
            nameError = err
          } else {
            focusManager.clearFocus()
            onSave(name, address, contact)
          }
        },
        enabled = !isUpdating,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = RoundedCornerShape(14.dp),
      ) {
        Text("Save")
      }
      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}

private fun permissionRows(permissions: MemberPermissions): List<Pair<String, Boolean>> = listOf(
  "Record & Manage Sales" to permissions.canRecordSales,
  "Manage Fuel Stock & Deliveries" to permissions.canManageStock,
  "Manage Expenses" to permissions.canManageExpenses,
  "Manage Credit Accounts" to permissions.canManageCredit,
  "View Reports & Daily Closing" to permissions.canViewReports,
  "View Fuel Earnings & Profit" to permissions.canViewProfit,
  "Manage Staff & Employees" to permissions.canManageEmployees,
  "Manage Station Settings & Tank Config" to permissions.canManageSettings,
)

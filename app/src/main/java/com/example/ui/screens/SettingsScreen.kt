package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SettingsBrightness
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.CleanupPreview
import com.example.data.model.AppSettingsEntity
import com.example.data.model.MemberPermissions
import com.example.data.model.PetrolPump
import com.example.data.model.PetrolPumpSanitizer
import com.example.data.model.PumpRole
import com.example.data.model.ThemeMode
import com.example.data.remote.FirebaseUsageSnapshot
import com.example.data.remote.SyncStatusUiState
import com.example.ui.components.FuelDeskBackdrop
import com.example.ui.components.GradientActionButton
import com.example.ui.components.JoinPumpSheet
import com.example.ui.components.LocalDataMigrationBanner
import com.example.ui.components.ModernCard
import com.example.ui.components.ModernTopAppBar
import com.example.ui.components.OwnerQrShareBottomSheet
import com.example.ui.components.SwitchPumpBottomSheet
import com.example.ui.components.SyncStatusDetailCard
import com.example.ui.components.bringIntoViewOnFocus
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.FuelDeskTheme
import com.example.ui.theme.NumericFigureStyle
import com.example.ui.viewmodel.AccountUiState
import com.example.ui.viewmodel.PumpWorkspaceUiState
import com.example.util.DateTimeUtils
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(
  settings: AppSettingsEntity,
  onThemeSelected: (ThemeMode) -> Unit = {},
  onSaveSettings: (String, ThemeMode) -> Unit,
  onGenerateBackupJson: suspend () -> String,
  onRestoreBackupJson: (String) -> Unit,
  onResetAllData: () -> Unit,
  onNotify: (String) -> Unit,
  onNavigateBack: () -> Unit,
  accountUiState: AccountUiState = AccountUiState(),
  onGoogleSignIn: () -> Unit = {},
  onGoogleSignOut: () -> Unit = {},
  onRetryProfileSync: () -> Unit = {},
  onDismissAccountError: () -> Unit = {},
  pumpUiState: PumpWorkspaceUiState = PumpWorkspaceUiState(),
  onCopyPumpId: (String) -> Unit = {},
  onUpdatePumpDetails: (pumpName: String, address: String?, contactNumber: String?) -> Unit = { _, _, _ -> },
  onOpenWorkspaceSetup: (() -> Unit)? = null,
  onOpenAccountManagement: (() -> Unit)? = null,
  canManageSettings: Boolean = true,
  trialInfoContent: (@Composable () -> Unit)? = null,
  syncStatus: SyncStatusUiState = SyncStatusUiState(),
  onRetrySync: () -> Unit = {},
  onImportLocalData: () -> Unit = {},
  onKeepLocalSeparate: () -> Unit = {},
  usageSummary: FirebaseUsageSnapshot = FirebaseUsageSnapshot(),
  cleanupPreview: CleanupPreview? = null,
  isRunningCleanup: Boolean = false,
  onRefreshDiagnostics: () -> Unit = {},
  onResetUsageCounters: () -> Unit = {},
  onRequestCleanupPreview: (isOwner: Boolean, isOnline: Boolean) -> Unit = { _, _ -> },
  onConfirmCleanup: (ownerUid: String, isOwner: Boolean, isOnline: Boolean, includeCloudPurge: Boolean) -> Unit = { _, _, _, _ -> },
  onDismissCleanupPreview: () -> Unit = {},
  onGenerateQrCode: (PumpRole, MemberPermissions, Long) -> Unit = { _, _, _ -> },
  onRegenerateQrCode: (PumpRole, MemberPermissions, Long) -> Unit = { _, _, _ -> },
  onRevokeQrCode: (String) -> Unit = {},
  onCopyJoinLink: (String) -> Unit = {},
  onLookupJoinInput: (String) -> Unit = {},
  onClearJoinPreview: () -> Unit = {},
  onSubmitJoinRequest: (String?, () -> Unit) -> Unit = { _, _ -> },
  onSwitchActivePump: (String, () -> Unit) -> Unit = { _, _ -> },
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val focusManager = LocalFocusManager.current
  val themeColors = FuelDeskTheme.colors

  LaunchedEffect(Unit) { onRefreshDiagnostics() }

  val isOwnerAccount =
    pumpUiState.linkedPump != null &&
      (pumpUiState.memberRole == PumpRole.OWNER ||
        (pumpUiState.userId.isNotBlank() && pumpUiState.linkedPump.ownerUid == pumpUiState.userId))

  var stationName by remember(settings.stationName) { mutableStateOf(settings.stationName) }
  var themeMode by remember(settings.themeMode) { mutableStateOf(settings.themeMode) }

  var showResetDialog by remember { mutableStateOf(false) }
  var showEditPumpDialog by remember { mutableStateOf(false) }
  var showQrShareSheet by remember { mutableStateOf(false) }
  var showSwitchPumpSheet by remember { mutableStateOf(false) }
  var showJoinPumpSheet by remember { mutableStateOf(false) }
  var isBackupBusy by remember { mutableStateOf(false) }

  val backupLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
      if (uri != null) {
        isBackupBusy = true
        scope.launch {
          runCatching {
              val json = onGenerateBackupJson()
              withContext(Dispatchers.IO) {
                val out =
                  context.contentResolver.openOutputStream(uri)
                    ?: error("Could not open destination file")
                out.use { stream ->
                  stream.write(json.toByteArray(Charsets.UTF_8))
                  stream.flush()
                }
              }
            }
            .onSuccess { onNotify("Local backup saved successfully") }
            .onFailure { onNotify("Backup failed: ${it.message ?: "Unknown error"}") }
          isBackupBusy = false
        }
      }
    }

  val restoreLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        isBackupBusy = true
        scope.launch {
          runCatching {
              withContext(Dispatchers.IO) {
                val input =
                  context.contentResolver.openInputStream(uri)
                    ?: error("Could not open selected backup file")
                input.bufferedReader().use { it.readText() }
              }
            }
            .onSuccess { text ->
              if (text.isBlank()) {
                onNotify("Selected backup file is empty")
              } else {
                onRestoreBackupJson(text)
              }
            }
            .onFailure { onNotify("Could not read backup file: ${it.message ?: "Unknown error"}") }
          isBackupBusy = false
        }
      }
    }

  FuelDeskBackdrop(modifier = modifier) {
    Scaffold(
      containerColor = Color.Transparent,
      contentWindowInsets = WindowInsets(0, 0, 0, 0),
      topBar = {
        ModernTopAppBar(
          title = "Settings & Backup",
          onNavigateBack = onNavigateBack,
        )
      },
    ) { innerPadding ->
      Box(
        modifier = Modifier.fillMaxSize().padding(innerPadding).consumeWindowInsets(innerPadding),
        contentAlignment = Alignment.TopCenter,
      ) {
        LazyColumn(
          modifier = Modifier.fillMaxSize().widthIn(max = 780.dp).testTag("settings_list"),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          // App Theme Selector (Live instant switching)
          item {
            SettingsSectionCard(
              title = "Appearance & Theme",
              icon = Icons.Default.Palette,
              iconTint = themeColors.dieselAccent,
            ) {
              Text(
                text = "Switch between bright Light Mode, Midnight Dark Mode, or follow system setting.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val stackModes = maxWidth < 310.dp
                if (stackModes) {
                  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                      ThemeOptionTile(
                        mode = mode,
                        selected = themeMode == mode,
                        onClick = {
                          themeMode = mode
                          onThemeSelected(mode)
                        },
                        modifier = Modifier.fillMaxWidth().testTag("theme_${mode.name.lowercase()}"),
                      )
                    }
                  }
                } else {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    ThemeMode.entries.forEach { mode ->
                      ThemeOptionTile(
                        mode = mode,
                        selected = themeMode == mode,
                        onClick = {
                          themeMode = mode
                          onThemeSelected(mode)
                        },
                        modifier = Modifier.weight(1f).testTag("theme_${mode.name.lowercase()}"),
                      )
                    }
                  }
                }
              }
            }
          }

          // Station Details (editable only when permitted)
          if (canManageSettings) {
            item {
              SettingsSectionCard(
                title = "Station Details",
                icon = Icons.Default.LocalGasStation,
                iconTint = themeColors.petrolAccent,
              ) {
                OutlinedTextField(
                  value = stationName,
                  onValueChange = { stationName = it },
                  label = { Text("Petrol Pump Name") },
                  keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                  keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                  singleLine = true,
                  shape = RoundedCornerShape(14.dp),
                  modifier =
                    Modifier.fillMaxWidth()
                      .bringIntoViewOnFocus()
                      .testTag("settings_station_name"),
                )
              }
            }

            item {
              GradientActionButton(
                text = "Save Settings",
                icon = Icons.Default.Save,
                gradientColors = listOf(themeColors.petrolCtaStart, themeColors.petrolCtaEnd),
                onClick = { onSaveSettings(stationName, themeMode) },
                showTrailingChevron = false,
                modifier = Modifier.fillMaxWidth().testTag("save_settings_button"),
              )
            }
          }

          if (trialInfoContent != null) {
            item { trialInfoContent() }
          }

          // Google Account (Optional Cloud Sign-In)
          item {
            GoogleAccountSectionCard(
              accountUiState = accountUiState,
              onGoogleSignIn = onGoogleSignIn,
              onGoogleSignOut = onGoogleSignOut,
              onRetryProfileSync = onRetryProfileSync,
              onDismissError = onDismissAccountError,
            )
          }

          // Petrol Pump Workspace (Unique Pump ID & Details)
          if (pumpUiState.linkedPump != null || pumpUiState.isSignedIn || onOpenWorkspaceSetup != null) {
            item {
              PetrolPumpWorkspaceSectionCard(
                pumpUiState = pumpUiState,
                onCopyPumpId = onCopyPumpId,
                onShareQrClick = { showQrShareSheet = true },
                onSwitchPumpClick = { showSwitchPumpSheet = true },
                onJoinAnotherPumpClick = {
                  onClearJoinPreview()
                  showJoinPumpSheet = true
                },
                onEditPumpDetailsClick = { showEditPumpDialog = true },
                onOpenWorkspaceSetup = onOpenWorkspaceSetup,
                onOpenAccountManagement = onOpenAccountManagement,
              )
            }
          }

          if (syncStatus.isCloudWorkspace) {
            item {
              SyncStatusDetailCard(
                syncStatus = syncStatus,
                onRetrySync = onRetrySync,
              )
            }
          }

          if (syncStatus.isCloudWorkspace && syncStatus.showLocalMigrationPrompt && syncStatus.unlinkedLocalRecordCount > 0) {
            item {
              LocalDataMigrationBanner(
                syncStatus = syncStatus,
                onImportLocalData = onImportLocalData,
                onKeepSeparate = onKeepLocalSeparate,
              )
            }
          }

          // Offline Backup & Restore
          if (canManageSettings) {
          item {
            SettingsSectionCard(
              title = "Backup & Restore (Offline Local File)",
              icon = Icons.Default.Backup,
              iconTint = themeColors.dieselAccent,
            ) {
              Text(
                text =
                  "Export all sales, fuel stock, deliveries, expenses, employees, and settings to a JSON file on your device, or restore from an existing backup.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              ResponsivePairLayout { itemModifier ->
                OutlinedButton(
                  onClick = {
                    val name = "FuelDesk_Backup_${DateTimeUtils.dateKey(System.currentTimeMillis())}.json"
                    backupLauncher.launch(name)
                  },
                  enabled = !isBackupBusy,
                  modifier = itemModifier.heightIn(min = 48.dp).testTag("backup_data_button"),
                  shape = RoundedCornerShape(14.dp),
                  border = BorderStroke(1.dp, themeColors.dieselAccent.copy(alpha = 0.5f)),
                  colors =
                    ButtonDefaults.outlinedButtonColors(
                      containerColor = themeColors.dieselSoft,
                      contentColor = themeColors.dieselAccent,
                    ),
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                ) {
                  Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Backup", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                  onClick = { restoreLauncher.launch(arrayOf("application/json", "*/*")) },
                  enabled = !isBackupBusy,
                  modifier = itemModifier.heightIn(min = 48.dp).testTag("restore_data_button"),
                  shape = RoundedCornerShape(14.dp),
                  border = BorderStroke(1.dp, themeColors.cardBorder),
                  colors =
                    ButtonDefaults.outlinedButtonColors(
                      containerColor = themeColors.pillFill,
                      contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                ) {
                  Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Restore", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }
            }
          }
          }

          // Six-Month Data Retention & Safe Cleanup
          if (canManageSettings) {
            item {
              DataRetentionSettingsCard(
                isRunningCleanup = isRunningCleanup,
                onReviewCleanupClick = {
                  onRequestCleanupPreview(isOwnerAccount, accountUiState.isOnline)
                },
              )
            }
          }

          // Firebase Usage & Device Storage Overview (Real Observed Metrics)
          item {
            FirebaseUsageOverviewCard(
              usageSummary = usageSummary,
              isCloudWorkspace = syncStatus.isCloudWorkspace,
              onRefresh = onRefreshDiagnostics,
              onResetCounters = onResetUsageCounters,
            )
          }

          // Reset Data
          if (canManageSettings) {
          item {
            ModernCard(
              cornerRadius = 20.dp,
              containerColor = themeColors.errorSoft,
              borderColor = themeColors.errorAccent.copy(alpha = 0.45f),
            ) {
              Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Text(
                  text = "Danger Zone",
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                  color = themeColors.errorAccent,
                )
                Text(
                  text =
                    "Clear all recorded sales, deliveries, expenses, employees, closings, and reset tank stocks to 0 L.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                  onClick = { showResetDialog = true },
                  enabled = !isBackupBusy,
                  modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("reset_data_button"),
                  shape = RoundedCornerShape(14.dp),
                  colors =
                    ButtonDefaults.buttonColors(
                      containerColor = CrimsonAlert,
                      contentColor = Color.White,
                    ),
                ) {
                  Icon(
                    Icons.Default.DeleteForever,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Reset All Local Data", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }
            }
          }
          }

          item { Spacer(modifier = Modifier.height(16.dp)) }
        }
      }
    }
  }

  if (showResetDialog) {
    AlertDialog(
      onDismissRequest = { showResetDialog = false },
      containerColor = themeColors.cardContainer,
      modifier = Modifier.testTag("reset_data_confirm_dialog"),
      title = {
        Text(
          text = "Reset All Local Data?",
          style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        )
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text(
            text =
              "This will permanently erase all sales, deliveries, expenses, employees, credit entries, and daily closings stored in the active workspace on this device.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          OutlinedButton(
            onClick = {
              val name = "FuelDesk_Backup_${DateTimeUtils.dateKey(System.currentTimeMillis())}.json"
              backupLauncher.launch(name)
            },
            enabled = !isBackupBusy,
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("backup_before_reset_button"),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, themeColors.dieselAccent.copy(alpha = 0.55f)),
            colors =
              ButtonDefaults.outlinedButtonColors(
                containerColor = themeColors.dieselSoft,
                contentColor = themeColors.dieselAccent,
              ),
          ) {
            Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Export Backup JSON First", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            onResetAllData()
            showResetDialog = false
          },
          colors =
            ButtonDefaults.buttonColors(
              containerColor = CrimsonAlert,
              contentColor = Color.White,
            ),
          modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_delete_button"),
        ) {
          Text("Reset Everything")
        }
      },
      dismissButton = {
        TextButton(
          onClick = { showResetDialog = false },
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text("Cancel")
        }
      },
    )
  }

  val activePreview = cleanupPreview
  if (activePreview != null) {
    CleanupConfirmationDialog(
      preview = activePreview,
      isRunningCleanup = isRunningCleanup,
      isBackupBusy = isBackupBusy,
      onExportBackupFirst = {
        val name = "FuelDesk_Backup_${DateTimeUtils.dateKey(System.currentTimeMillis())}.json"
        backupLauncher.launch(name)
      },
      onConfirmCleanup = { includeCloud ->
        onConfirmCleanup(
          pumpUiState.userId,
          isOwnerAccount,
          accountUiState.isOnline,
          includeCloud,
        )
      },
      onDismiss = onDismissCleanupPreview,
    )
  }

  val linkedPump = pumpUiState.linkedPump
  if (showEditPumpDialog && linkedPump != null) {
    EditPumpDetailsDialog(
      pump = linkedPump,
      isUpdating = pumpUiState.isUpdatingDetails,
      onSave = { name, addr, contact ->
        onUpdatePumpDetails(name, addr, contact)
        showEditPumpDialog = false
      },
      onDismiss = { showEditPumpDialog = false },
    )
  }

  if (showQrShareSheet && linkedPump != null && isOwnerAccount) {
    OwnerQrShareBottomSheet(
      pump = linkedPump,
      activeQr = pumpUiState.activeQrInvitation,
      isBusy = pumpUiState.isGeneratingQr,
      isOnline = pumpUiState.isOnline,
      onGenerateQr = onGenerateQrCode,
      onRegenerateQr = onRegenerateQrCode,
      onRevokeQr = onRevokeQrCode,
      onCopyPumpId = onCopyPumpId,
      onCopyJoinLink = onCopyJoinLink,
      onNotify = onNotify,
      onDismiss = { if (!pumpUiState.isGeneratingQr) showQrShareSheet = false },
    )
  }

  if (showSwitchPumpSheet) {
    SwitchPumpBottomSheet(
      currentPumpId = linkedPump?.pumpId,
      memberships = pumpUiState.availableMemberships,
      isSwitching = pumpUiState.isSwitchingPump,
      isOnline = pumpUiState.isOnline,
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
      onDismiss = { if (!pumpUiState.isSwitchingPump) showSwitchPumpSheet = false },
    )
  }

  if (showJoinPumpSheet) {
    JoinPumpSheet(
      initialOpenScanner = false,
      joinPreview = pumpUiState.joinPreview,
      isSubmitting = pumpUiState.isSubmittingAccessRequest,
      isOnline = pumpUiState.isOnline,
      onLookupInput = onLookupJoinInput,
      onClearPreview = onClearJoinPreview,
      onSubmitRequest = { note ->
        onSubmitJoinRequest(note) {
          showJoinPumpSheet = false
        }
      },
      onNotify = onNotify,
      onDismiss = {
        if (!pumpUiState.isSubmittingAccessRequest) {
          onClearJoinPreview()
          showJoinPumpSheet = false
        }
      },
    )
  }
}

@Composable
private fun ThemeOptionTile(
  mode: ThemeMode,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val themeColors = FuelDeskTheme.colors
  val icon =
    when (mode) {
      ThemeMode.SYSTEM -> Icons.Default.SettingsBrightness
      ThemeMode.LIGHT -> Icons.Default.LightMode
      ThemeMode.DARK -> Icons.Default.DarkMode
    }
  val shortLabel =
    when (mode) {
      ThemeMode.SYSTEM -> "System"
      ThemeMode.LIGHT -> "Light"
      ThemeMode.DARK -> "Dark"
    }
  val caption =
    when (mode) {
      ThemeMode.SYSTEM -> "Auto device"
      ThemeMode.LIGHT -> "Bright crisp"
      ThemeMode.DARK -> "Midnight navy"
    }
  val activeAccent = if (mode == ThemeMode.LIGHT) themeColors.petrolAccent else themeColors.dieselAccent
  val containerColor =
    if (selected) {
      if (mode == ThemeMode.LIGHT) themeColors.petrolSoft else themeColors.dieselSoft
    } else {
      themeColors.pillFill
    }

  Surface(
    modifier = modifier.heightIn(min = 84.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick),
    shape = RoundedCornerShape(16.dp),
    color = containerColor,
    border =
      BorderStroke(
        width = if (selected) 1.5.dp else 1.dp,
        color = if (selected) activeAccent else themeColors.cardBorder,
      ),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Box(
        modifier =
          Modifier.size(32.dp)
            .clip(CircleShape)
            .background(if (selected) activeAccent else themeColors.cardContainer),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = mode.displayName,
          tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(18.dp),
        )
      }
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
      ) {
        Text(
          text = shortLabel,
          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
          color = if (selected) activeAccent else MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          textAlign = TextAlign.Center,
        )
        if (selected) {
          Icon(
            imageVector = Icons.Default.CheckCircle,
            contentDescription = "Selected",
            tint = activeAccent,
            modifier = Modifier.size(14.dp),
          )
        }
      }
      Text(
        text = caption,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
internal fun ResponsivePairLayout(
  content: @Composable (Modifier) -> Unit,
) {
  BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
    if (maxWidth < 290.dp) {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        content(Modifier.fillMaxWidth())
      }
    } else {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        content(Modifier.weight(1f))
      }
    }
  }
}

@Composable
internal fun SettingsSectionCard(
  title: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  iconTint: Color,
  content: @Composable () -> Unit,
) {
  val themeColors = FuelDeskTheme.colors
  ModernCard(cornerRadius = 20.dp) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Box(
          modifier =
            Modifier.size(32.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(themeColors.pillFill),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(18.dp),
          )
        }
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
      content()
    }
  }
}

internal fun sanitizeNonNegativeDecimalInput(input: String): String {
  val sb = StringBuilder()
  var hasDecimal = false
  for (ch in input) {
    if (ch in '0'..'9') {
      sb.append(ch)
    } else if (ch == '.' && !hasDecimal) {
      hasDecimal = true
      sb.append(ch)
    }
  }
  return sb.toString()
}

internal fun formatTankNumericInput(value: Double): String {
  if (!value.isFinite()) return "0"
  return if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()
}

@Composable
private fun GoogleAccountSectionCard(
  accountUiState: AccountUiState,
  onGoogleSignIn: () -> Unit,
  onGoogleSignOut: () -> Unit,
  onRetryProfileSync: () -> Unit,
  onDismissError: () -> Unit,
) {
  val themeColors = FuelDeskTheme.colors

  val statusLabel =
    when {
      !accountUiState.isFirebaseAvailable -> "Cloud Unavailable • Offline"
      accountUiState.isSignedIn && accountUiState.isSyncingProfile -> "Syncing profile..."
      accountUiState.isSignedIn && !accountUiState.isOnline ->
        stringResource(R.string.google_account_status_offline)
      accountUiState.isSignedIn -> stringResource(R.string.google_account_status_connected)
      else -> stringResource(R.string.google_account_status_not_signed_in)
    }

  val statusColor =
    when {
      accountUiState.isSignedIn && accountUiState.isOnline -> themeColors.petrolAccent
      accountUiState.isSignedIn && !accountUiState.isOnline -> themeColors.dieselAccent
      else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

  val statusBg =
    when {
      accountUiState.isSignedIn && accountUiState.isOnline -> themeColors.petrolSoft
      accountUiState.isSignedIn && !accountUiState.isOnline -> themeColors.dieselSoft
      else -> themeColors.pillFill
    }

  Box(modifier = Modifier.fillMaxWidth().testTag("google_account_section")) {
    SettingsSectionCard(
      title = stringResource(R.string.google_account_title),
      icon = if (accountUiState.isSignedIn && accountUiState.isOnline) Icons.Default.CloudDone else Icons.Default.AccountCircle,
      iconTint = if (accountUiState.isSignedIn) themeColors.petrolAccent else themeColors.dieselAccent,
    ) {
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = statusBg,
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.25f)),
        modifier = Modifier.semantics(mergeDescendants = true) {}.testTag("google_account_status_badge"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector =
              when {
                !accountUiState.isOnline -> Icons.Default.CloudOff
                accountUiState.isSignedIn -> Icons.Default.CheckCircle
                else -> Icons.Default.AccountCircle
              },
            contentDescription = statusLabel,
            tint = statusColor,
            modifier = Modifier.size(14.dp),
          )
          Text(
            text = statusLabel,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = statusColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      if (accountUiState.isSignedIn) {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = themeColors.pillFill,
          border = BorderStroke(1.dp, themeColors.cardBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Box(
              modifier =
                Modifier.size(48.dp)
                  .clip(CircleShape)
                  .background(themeColors.petrolSoft),
              contentAlignment = Alignment.Center,
            ) {
              val photo = accountUiState.photoUrl
              if (!photo.isNullOrBlank()) {
                AsyncImage(
                  model = photo,
                  contentDescription = "Google profile photo",
                  contentScale = ContentScale.Crop,
                  modifier =
                    Modifier.fillMaxSize()
                      .clip(CircleShape)
                      .testTag("account_user_photo"),
                )
              } else {
                Text(
                  text =
                    accountUiState.displayName.firstOrNull()?.uppercaseChar()?.toString() ?: "G",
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
                text = accountUiState.displayName.ifBlank { "Google User" },
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("account_user_name"),
              )
              if (accountUiState.email.isNotBlank()) {
                Text(
                  text = accountUiState.email,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.testTag("account_user_email"),
                )
              }
              val lastLoginMs = accountUiState.lastLoginAtMillis
              if (lastLoginMs != null) {
                Text(
                  text = "Last synced ${DateTimeUtils.formatDateTime(lastLoginMs)}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }

        if (!accountUiState.profileSynced && accountUiState.isOnline && !accountUiState.isSyncingProfile) {
          OutlinedButton(
            onClick = onRetryProfileSync,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("google_retry_sync_button"),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, themeColors.petrolAccent.copy(alpha = 0.5f)),
            colors =
              ButtonDefaults.outlinedButtonColors(
                containerColor = themeColors.petrolSoft,
                contentColor = themeColors.petrolAccent,
              ),
          ) {
            Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.google_account_retry_sync))
          }
        }

        OutlinedButton(
          onClick = onGoogleSignOut,
          enabled = !accountUiState.isSigningOut,
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("google_sign_out_button"),
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, themeColors.cardBorder),
          colors =
            ButtonDefaults.outlinedButtonColors(
              containerColor = themeColors.pillFill,
              contentColor = MaterialTheme.colorScheme.onSurface,
            ),
        ) {
          if (accountUiState.isSigningOut) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              strokeWidth = 2.dp,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Signing Out...")
          } else {
            Icon(
              Icons.AutoMirrored.Filled.Logout,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.google_sign_out_button))
          }
        }
      } else {
        Text(
          text = stringResource(R.string.google_account_subtitle_signed_out),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Button(
          onClick = onGoogleSignIn,
          enabled = accountUiState.isFirebaseAvailable && !accountUiState.isSigningIn,
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("google_sign_in_button"),
          shape = RoundedCornerShape(14.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = themeColors.petrolAccent,
              contentColor = Color.White,
            ),
        ) {
          if (accountUiState.isSigningIn) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              color = Color.White,
              strokeWidth = 2.dp,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Signing in...")
          } else {
            Icon(
              Icons.AutoMirrored.Filled.Login,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.google_sign_in_button))
          }
        }
      }

      if (!accountUiState.errorMessage.isNullOrBlank()) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = themeColors.errorSoft,
          border = BorderStroke(1.dp, themeColors.errorAccent.copy(alpha = 0.45f)),
          modifier =
            Modifier.fillMaxWidth()
              .semantics(mergeDescendants = true) {}
              .testTag("google_account_error_banner"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Default.ErrorOutline,
              contentDescription = "Account error",
              tint = themeColors.errorAccent,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = accountUiState.errorMessage,
              style = MaterialTheme.typography.bodySmall,
              color = themeColors.errorAccent,
              modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDismissError) {
              Text("Dismiss")
            }
          }
        }
      } else if (!accountUiState.statusMessage.isNullOrBlank()) {
        Text(
          text = accountUiState.statusMessage,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.testTag("google_account_status_message"),
        )
      }
    }
  }
}

@Composable
private fun PetrolPumpWorkspaceSectionCard(
  pumpUiState: PumpWorkspaceUiState,
  onCopyPumpId: (String) -> Unit,
  onShareQrClick: () -> Unit,
  onSwitchPumpClick: () -> Unit,
  onJoinAnotherPumpClick: () -> Unit,
  onEditPumpDetailsClick: () -> Unit,
  onOpenWorkspaceSetup: (() -> Unit)?,
  onOpenAccountManagement: (() -> Unit)?,
) {
  val themeColors = FuelDeskTheme.colors
  val pump = pumpUiState.linkedPump
  val isOwner =
    pump != null &&
      (pumpUiState.memberRole == PumpRole.OWNER ||
        (pumpUiState.userId.isNotBlank() && pump.ownerUid == pumpUiState.userId))

  Box(modifier = Modifier.fillMaxWidth().testTag("petrol_pump_workspace_card")) {
    SettingsSectionCard(
      title = "Petrol Pump Workspace",
      icon = Icons.Default.Storefront,
      iconTint = themeColors.petrolAccent,
    ) {
      if (pump != null) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = pump.pumpName,
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.testTag("settings_pump_name"),
            )
            if (pumpUiState.isFromOfflineCache) {
              Text(
                text = "Cached offline workspace",
                style = MaterialTheme.typography.labelSmall,
                color = themeColors.dieselAccent,
              )
            }
          }
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (isOwner) themeColors.petrolSoft else themeColors.dieselSoft,
            border =
              BorderStroke(
                1.dp,
                (if (isOwner) themeColors.petrolAccent else themeColors.dieselAccent).copy(alpha = 0.35f),
              ),
            modifier =
              Modifier.semantics(mergeDescendants = true) {}.testTag("settings_pump_role_badge"),
          ) {
            Text(
              text = pumpUiState.memberRole?.firestoreValue ?: "MEMBER",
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
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Unique Petrol Pump ID",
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
                modifier = Modifier.testTag("settings_pump_id"),
              )
            }
            IconButton(
              onClick = { onCopyPumpId(pump.pumpId) },
              modifier = Modifier.size(48.dp).testTag("settings_copy_pump_id_button"),
            ) {
              Icon(
                imageVector = Icons.Default.ContentCopy,
                contentDescription = "Copy Petrol Pump ID",
                tint = themeColors.dieselAccent,
              )
            }
          }
        }

        HorizontalDivider(color = themeColors.divider)

        val regDate =
          pump.createdAt?.toDate()?.time?.let { DateTimeUtils.formatDate(it) } ?: "Registered"
        PumpDetailRow(label = "Registered Date", value = regDate)
        if (!pump.address.isNullOrBlank()) {
          PumpDetailRow(label = "Address", value = pump.address, valueTag = "settings_pump_address")
        }
        if (!pump.contactNumber.isNullOrBlank()) {
          PumpDetailRow(
            label = "Contact",
            value = pump.contactNumber,
            valueTag = "settings_pump_contact",
          )
        }
        if (pumpUiState.userEmail.isNotBlank()) {
          PumpDetailRow(label = "Linked Google Account", value = pumpUiState.userEmail)
        }

        if (onOpenAccountManagement != null) {
          OutlinedButton(
            onClick = onOpenAccountManagement,
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("settings_manage_accounts_button"),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, themeColors.dieselAccent.copy(alpha = 0.45f)),
            colors =
              ButtonDefaults.outlinedButtonColors(
                containerColor = themeColors.dieselSoft,
                contentColor = themeColors.dieselAccent,
              ),
          ) {
            Icon(Icons.Default.Group, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              if (isOwner) "Manage Members & QR Access" else "View Team & Permissions"
            )
          }
        }

        if (isOwner) {
          OutlinedButton(
            onClick = onShareQrClick,
            modifier =
              Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_share_qr_button"),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, themeColors.petrolAccent.copy(alpha = 0.55f)),
            colors =
              ButtonDefaults.outlinedButtonColors(
                containerColor = themeColors.petrolSoft,
                contentColor = themeColors.petrolAccent,
              ),
          ) {
            Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Share Official QR Code")
          }

          OutlinedButton(
            onClick = onEditPumpDetailsClick,
            enabled = !pumpUiState.isUpdatingDetails,
            modifier =
              Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_edit_pump_button"),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, themeColors.cardBorder),
          ) {
            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Edit Pump Details")
          }
        }

        if (pumpUiState.availableMemberships.size > 1) {
          OutlinedButton(
            onClick = onSwitchPumpClick,
            modifier =
              Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_switch_pump_button"),
            shape = RoundedCornerShape(14.dp),
          ) {
            Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Switch Petrol Pump (${pumpUiState.availableMemberships.size})")
          }
        }

        OutlinedButton(
          onClick = onJoinAnotherPumpClick,
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("settings_join_another_pump_button"),
          shape = RoundedCornerShape(14.dp),
        ) {
          Icon(
            Icons.Default.AddCircleOutline,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text("Join Another Pump (QR / Pump ID)")
        }
      } else if (pumpUiState.isSignedIn) {
        Text(
          text = "Your Google account is not linked to a petrol pump yet.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (onOpenWorkspaceSetup != null) {
          OutlinedButton(
            onClick = onOpenWorkspaceSetup,
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("settings_open_workspace_setup_button"),
            shape = RoundedCornerShape(14.dp),
          ) {
            Text("Open Onboarding & Registration")
          }
        }
      } else {
        Text(
          text = "You are using Offline Local Mode. Sign in with Google to register a petrol pump or open a linked workspace.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (onOpenWorkspaceSetup != null) {
          OutlinedButton(
            onClick = onOpenWorkspaceSetup,
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("settings_open_workspace_setup_button"),
            shape = RoundedCornerShape(14.dp),
          ) {
            Text("Sign In & Set Up Workspace")
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditPumpDetailsDialog(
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
    onDismissRequest = { if (!isUpdating) onDismiss() },
    sheetState = sheetState,
    containerColor = themeColors.cardContainer,
    modifier = Modifier.testTag("edit_pump_details_dialog"),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "Edit Petrol Pump Details",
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
        keyboardOptions =
          KeyboardOptions(
            capitalization = KeyboardCapitalization.Words,
            imeAction = ImeAction.Next,
          ),
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("edit_pump_name_input"),
      )
      OutlinedTextField(
        value = address,
        onValueChange = { address = it },
        label = { Text("Address / Location (Optional)") },
        keyboardOptions =
          KeyboardOptions(
            capitalization = KeyboardCapitalization.Words,
            imeAction = ImeAction.Next,
          ),
        maxLines = 2,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("edit_pump_address_input"),
      )
      OutlinedTextField(
        value = contact,
        onValueChange = { contact = it },
        label = { Text("Contact Number (Optional)") },
        keyboardOptions =
          KeyboardOptions(
            keyboardType = KeyboardType.Phone,
            imeAction = ImeAction.Done,
          ),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("edit_pump_contact_input"),
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
          onClick = onDismiss,
          enabled = !isUpdating,
          modifier = Modifier.weight(1f).heightIn(min = 48.dp),
          shape = RoundedCornerShape(14.dp),
        ) {
          Text("Cancel")
        }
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
          modifier = Modifier.weight(1.3f).heightIn(min = 48.dp).testTag("edit_pump_save_button"),
          shape = RoundedCornerShape(14.dp),
        ) {
          Text("Save")
        }
      }
      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}

@Composable
private fun DataRetentionSettingsCard(
  isRunningCleanup: Boolean,
  onReviewCleanupClick: () -> Unit,
) {
  val themeColors = FuelDeskTheme.colors
  Box(modifier = Modifier.fillMaxWidth().testTag("data_retention_card")) {
    SettingsSectionCard(
      title = "Data Retention & Cleanup (6 Months)",
      icon = Icons.Default.CleaningServices,
      iconTint = themeColors.petrolAccent,
    ) {
      Text(
        text =
          "Safely inspect and purge only expired deleted tombstones and temporary export cache files older than 180 days. Active sales, fuel stock, credit history, and financial reports are never auto-deleted.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      OutlinedButton(
        onClick = onReviewCleanupClick,
        enabled = !isRunningCleanup,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("review_cleanup_button"),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, themeColors.petrolAccent.copy(alpha = 0.5f)),
        colors =
          ButtonDefaults.outlinedButtonColors(
            containerColor = themeColors.petrolSoft,
            contentColor = themeColors.petrolAccent,
          ),
      ) {
        if (isRunningCleanup) {
          CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
          Spacer(modifier = Modifier.width(8.dp))
          Text("Cleaning Up...")
        } else {
          Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Review 6-Month Cleanup", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }
    }
  }
}

@Composable
private fun CleanupConfirmationDialog(
  preview: CleanupPreview,
  isRunningCleanup: Boolean,
  isBackupBusy: Boolean,
  onExportBackupFirst: () -> Unit,
  onConfirmCleanup: (includeCloudPurge: Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  val themeColors = FuelDeskTheme.colors
  var includeCloudPurge by remember(preview.workspaceScope) {
    mutableStateOf(preview.cloudPurgeAvailableNow)
  }

  AlertDialog(
    onDismissRequest = { if (!isRunningCleanup) onDismiss() },
    containerColor = themeColors.cardContainer,
    modifier = Modifier.testTag("cleanup_confirm_dialog"),
    title = {
      Text(
        text = "6-Month Cleanup Summary",
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
      )
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "Cutoff: records deleted before ${DateTimeUtils.formatDate(preview.cutoffMillis)} (> ${preview.retentionDays} days)",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Surface(
          shape = RoundedCornerShape(12.dp),
          color = themeColors.pillFill,
          border = BorderStroke(1.dp, themeColors.cardBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            UsageMetricRow(
              label = "Synced deleted tombstones",
              value = preview.syncedTombstonesCount.toString(),
            )
            UsageMetricRow(
              label = "Old temp export files (.pdf/.xlsx)",
              value = preview.expiredExportFilesCount.toString(),
            )
            UsageMetricRow(
              label = "Estimated local space freed",
              value = formatStorageSize(preview.totalEstimatedBytesFreed),
            )
          }
        }

        Surface(
          shape = RoundedCornerShape(12.dp),
          color = EmeraldSuccess.copy(alpha = 0.1f),
          border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.35f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            Text(
              text = "Protected Business Data (Untouched)",
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
              color = EmeraldSuccess,
            )
            Text(
              text =
                "${preview.activeBusinessRecordsPreserved} active business records and ${preview.pendingSyncRecordsPreserved} pending sync items will NOT be deleted.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }

        if (preview.canPurgeCloudData) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
              Text(
                text = "Also purge >6-month cloud tombstones",
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
              )
              Text(
                text =
                  if (preview.cloudPurgeAvailableNow) "Owner cloud cleanup enabled"
                  else "Connect to internet to purge Firestore tombstones",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = includeCloudPurge && preview.cloudPurgeAvailableNow,
              onCheckedChange = { includeCloudPurge = it },
              enabled = preview.cloudPurgeAvailableNow && !isRunningCleanup,
              modifier = Modifier.testTag("cleanup_include_cloud_switch"),
            )
          }
        }

        OutlinedButton(
          onClick = onExportBackupFirst,
          enabled = !isBackupBusy && !isRunningCleanup,
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("cleanup_export_backup_button"),
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, themeColors.dieselAccent.copy(alpha = 0.5f)),
        ) {
          Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Export Backup JSON First", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirmCleanup(includeCloudPurge && preview.cloudPurgeAvailableNow) },
        enabled = !isRunningCleanup,
        modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_cleanup_button"),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = themeColors.petrolAccent,
            contentColor = Color.White,
          ),
      ) {
        Text(if (isRunningCleanup) "Cleaning..." else "Confirm Cleanup")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        enabled = !isRunningCleanup,
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Text("Cancel")
      }
    },
  )
}

@Composable
private fun FirebaseUsageOverviewCard(
  usageSummary: FirebaseUsageSnapshot,
  isCloudWorkspace: Boolean,
  onRefresh: () -> Unit,
  onResetCounters: () -> Unit,
) {
  val themeColors = FuelDeskTheme.colors
  Box(modifier = Modifier.fillMaxWidth().testTag("firebase_usage_card")) {
    SettingsSectionCard(
      title = "Firebase Usage & Storage Overview",
      icon = Icons.Default.Storage,
      iconTint = themeColors.dieselAccent,
    ) {
      Text(
        text =
          if (isCloudWorkspace) {
            "Real observed Firestore operations and on-disk Room SQLite footprint on this device."
          } else {
            "On-disk SQLite footprint for local mode and recorded Firebase session metrics."
          },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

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
          UsageMetricRow("Firestore Reads / Writes / Deletes", "${usageSummary.firestoreReads} / ${usageSummary.firestoreWrites} / ${usageSummary.firestoreDeletes}")
          UsageMetricRow("Realtime Listener Updates", "${usageSummary.listenerDeliveries} (${usageSummary.listenerDocsProcessed} docs)")
          UsageMetricRow("Sync Pulls (Full / Delta)", "${usageSummary.fullSyncPulls} / ${usageSummary.deltaSyncPulls}")
          UsageMetricRow("Auth & Profile Checks", usageSummary.authOperations.toString())
          UsageMetricRow(
            "Last Sync",
            if (usageSummary.lastSyncAtMillis > 0L) DateTimeUtils.formatDateTime(usageSummary.lastSyncAtMillis)
            else "Not synced yet",
          )
          HorizontalDivider(color = themeColors.divider)
          UsageMetricRow("Local Room DB Size", formatStorageSize(usageSummary.roomDbBytes))
          UsageMetricRow(
            "Export Cache",
            "${formatStorageSize(usageSummary.exportCacheBytes)} (${usageSummary.exportCacheFilesCount} files)",
          )
          UsageMetricRow("Active Workspace Records", usageSummary.activeLocalRecordsCount.toString())
          UsageMetricRow("Pending Sync / Tombstones", "${usageSummary.pendingSyncCount} / ${usageSummary.syncedTombstoneCount}")
        }
      }

      ResponsivePairLayout { itemModifier ->
        OutlinedButton(
          onClick = onRefresh,
          modifier = itemModifier.heightIn(min = 48.dp).testTag("refresh_usage_button"),
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, themeColors.dieselAccent.copy(alpha = 0.5f)),
        ) {
          Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Refresh", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        OutlinedButton(
          onClick = onResetCounters,
          modifier = itemModifier.heightIn(min = 48.dp).testTag("reset_usage_counters_button"),
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, themeColors.cardBorder),
        ) {
          Text("Reset Counters", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }
    }
  }
}

@Composable
private fun UsageMetricRow(
  label: String,
  value: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.weight(1f).padding(end = 8.dp),
    )
    Text(
      text = value,
      style = MaterialTheme.typography.bodySmall.merge(NumericFigureStyle).copy(fontWeight = FontWeight.SemiBold),
      color = MaterialTheme.colorScheme.onSurface,
      textAlign = TextAlign.End,
    )
  }
}

private fun formatStorageSize(bytes: Long): String {
  if (bytes < 1024L) return "$bytes B"
  val kb = bytes / 1024.0
  if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
  val mb = kb / 1024.0
  return String.format(Locale.US, "%.2f MB", mb)
}


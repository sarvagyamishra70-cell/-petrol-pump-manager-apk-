package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.AccessRequestSource
import com.example.data.model.AccessRequestStatus
import com.example.data.model.PetrolPumpSanitizer
import com.example.data.model.PumpAccessRequest
import com.example.ui.components.FuelDeskBackdrop
import com.example.ui.components.GradientActionButton
import com.example.ui.components.JoinPumpSheet
import com.example.ui.components.ModernBrandedHeader
import com.example.ui.components.ModernCard
import com.example.ui.components.ModernTopAppBar
import com.example.ui.components.bringIntoViewOnFocus
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.FuelDeskTheme
import com.example.ui.viewmodel.PumpWorkspaceUiState
import com.example.util.DateTimeUtils

@Composable
fun PumpWorkspaceCheckingScreen(
  uiState: PumpWorkspaceUiState,
  onRetryCheck: () -> Unit,
  onContinueOfflineMode: () -> Unit,
  onSignOut: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val themeColors = FuelDeskTheme.colors

  FuelDeskBackdrop(modifier = modifier.fillMaxSize().testTag("workspace_checking_screen")) {
    Scaffold(
      containerColor = Color.Transparent,
      contentWindowInsets = WindowInsets.safeDrawing,
    ) { innerPadding ->
      Box(
        modifier = Modifier.fillMaxSize().padding(innerPadding).consumeWindowInsets(innerPadding).padding(16.dp),
        contentAlignment = Alignment.Center,
      ) {
        ModernCard(
          cornerRadius = 24.dp,
          modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            if (uiState.isWorkspaceCheckError) {
              Icon(
                imageVector = if (uiState.isOfflineError) Icons.Default.CloudOff else Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = if (uiState.isOfflineError) themeColors.dieselAccent else themeColors.errorAccent,
                modifier = Modifier.size(44.dp),
              )
              Text(
                text =
                  if (uiState.isOfflineError) {
                    "Internet Connection Required"
                  } else {
                    "Could Not Load Workspace"
                  },
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text =
                  uiState.errorMessage
                    ?: "Unable to verify your petrol pump workspace right now. Please try again.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Button(
                onClick = onRetryCheck,
                modifier =
                  Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("workspace_retry_button"),
                shape = RoundedCornerShape(14.dp),
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = themeColors.petrolAccent,
                    contentColor = Color.White,
                  ),
              ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Retry")
              }
              OutlinedButton(
                onClick = onContinueOfflineMode,
                modifier =
                  Modifier.fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("workspace_offline_fallback_button"),
                shape = RoundedCornerShape(14.dp),
              ) {
                Text("Continue in Offline Local Mode")
              }
              TextButton(
                onClick = onSignOut,
                modifier = Modifier.testTag("workspace_sign_out_button"),
              ) {
                Text("Sign Out")
              }
            } else {
              CircularProgressIndicator(
                color = themeColors.petrolAccent,
                modifier = Modifier.size(40.dp),
              )
              Text(
                text = "Checking Petrol Pump Workspace...",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "Verifying whether ${uiState.userEmail.ifBlank { "your Google account" }} is already linked to a petrol pump.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
fun PumpOnboardingScreen(
  uiState: PumpWorkspaceUiState,
  onSelectOwnerRole: () -> Unit,
  onSelectWorkerRole: () -> Unit,
  onSignOut: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val themeColors = FuelDeskTheme.colors

  FuelDeskBackdrop(modifier = modifier.fillMaxSize().testTag("pump_onboarding_screen")) {
    Scaffold(
      containerColor = Color.Transparent,
      contentWindowInsets = WindowInsets.safeDrawing,
    ) { innerPadding ->
      Box(
        modifier = Modifier.fillMaxSize().padding(innerPadding).consumeWindowInsets(innerPadding),
        contentAlignment = Alignment.TopCenter,
      ) {
        LazyColumn(
          modifier = Modifier.fillMaxSize().widthIn(max = 680.dp).testTag("pump_onboarding_list"),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          item {
            ModernBrandedHeader(
              primaryTitle = "Account",
              accentTitle = "Onboarding",
              subtitleContent = {
                Text(
                  text = "Choose how you will use Petrol Pump Manager with this Google account.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              },
            )
          }

          item {
            SignedInAccountBanner(
              userName = uiState.userName,
              userEmail = uiState.userEmail,
              photoUrl = uiState.userPhotoUrl,
              onSignOut = onSignOut,
              signOutTestTag = "onboarding_sign_out_button",
            )
          }

          item {
            Text(
              text = "Select Your Role",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onBackground,
            )
          }

          item {
            RoleOptionCard(
              title = "Admin / Owner",
              badge = "Register Petrol Pump",
              description =
                "Register your petrol pump, receive an automatic unique Petrol Pump ID, and manage your station.",
              icon = Icons.Default.AdminPanelSettings,
              accentColor = themeColors.petrolAccent,
              softColor = themeColors.petrolSoft,
              onClick = onSelectOwnerRole,
              modifier = Modifier.testTag("role_owner_card"),
            )
          }

          item {
            RoleOptionCard(
              title = "Worker",
              badge = "Scan Owner QR Code",
              description =
                "For pump staff joining an existing station. Workers cannot create new petrol pumps.",
              icon = Icons.Default.Badge,
              accentColor = themeColors.dieselAccent,
              softColor = themeColors.dieselSoft,
              onClick = onSelectWorkerRole,
              modifier = Modifier.testTag("role_worker_card"),
            )
          }

          item { Spacer(modifier = Modifier.height(16.dp)) }
        }
      }
    }
  }
}

@Composable
fun PumpRegistrationScreen(
  uiState: PumpWorkspaceUiState,
  onRegisterPump: (pumpName: String, address: String?, contactNumber: String?) -> Unit,
  onBackToRoleSelection: () -> Unit,
  onDismissError: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val themeColors = FuelDeskTheme.colors
  val focusManager = LocalFocusManager.current

  BackHandler(enabled = !uiState.isRegistering) {
    onBackToRoleSelection()
  }

  var pumpName by rememberSaveable { mutableStateOf("") }
  var address by rememberSaveable { mutableStateOf("") }
  var contactNumber by rememberSaveable { mutableStateOf("") }
  var localNameError by rememberSaveable { mutableStateOf<String?>(null) }

  FuelDeskBackdrop(modifier = modifier.fillMaxSize().testTag("pump_registration_screen")) {
    Scaffold(
      containerColor = Color.Transparent,
      contentWindowInsets = WindowInsets.safeDrawing,
      topBar = {
        ModernTopAppBar(
          title = "Register Petrol Pump",
          onNavigateBack = {
            if (!uiState.isRegistering) onBackToRoleSelection()
          },
        )
      },
    ) { innerPadding ->
      Box(
        modifier = Modifier.fillMaxSize().padding(innerPadding).consumeWindowInsets(innerPadding),
        contentAlignment = Alignment.TopCenter,
      ) {
        LazyColumn(
          modifier = Modifier.fillMaxSize().widthIn(max = 680.dp).testTag("pump_registration_list"),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          item {
            SignedInAccountBanner(
              userName = uiState.userName,
              userEmail = uiState.userEmail,
              photoUrl = uiState.userPhotoUrl,
              onSignOut = null,
              signOutTestTag = null,
            )
          }

          item {
            SettingsSectionCard(
              title = "Petrol Pump Details",
              icon = Icons.Default.LocalGasStation,
              iconTint = themeColors.petrolAccent,
            ) {
              OutlinedTextField(
                value = pumpName,
                onValueChange = {
                  pumpName = it
                  localNameError = null
                  if (uiState.errorMessage != null) onDismissError()
                },
                enabled = !uiState.isRegistering,
                label = { Text("Petrol Pump Name *") },
                placeholder = { Text("e.g., Shree Ganesh Highway Fuels") },
                leadingIcon = {
                  Icon(Icons.Default.Business, contentDescription = null)
                },
                supportingText =
                  localNameError?.let { err -> { Text(err, color = CrimsonAlert) } },
                isError = localNameError != null,
                keyboardOptions =
                  KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next,
                  ),
                keyboardActions =
                  KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier =
                  Modifier.fillMaxWidth()
                    .bringIntoViewOnFocus()
                    .testTag("pump_reg_name_input"),
              )

              OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                enabled = !uiState.isRegistering,
                label = { Text("Address / Location (Optional)") },
                placeholder = { Text("e.g., NH-48, Near Bypass Chowk") },
                leadingIcon = {
                  Icon(Icons.Default.LocationOn, contentDescription = null)
                },
                keyboardOptions =
                  KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next,
                  ),
                keyboardActions =
                  KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                maxLines = 2,
                shape = RoundedCornerShape(14.dp),
                modifier =
                  Modifier.fillMaxWidth()
                    .bringIntoViewOnFocus()
                    .testTag("pump_reg_address_input"),
              )

              OutlinedTextField(
                value = contactNumber,
                onValueChange = { contactNumber = it },
                enabled = !uiState.isRegistering,
                label = { Text("Contact Number (Optional)") },
                placeholder = { Text("e.g., +91 9876543210") },
                leadingIcon = {
                  Icon(Icons.Default.Phone, contentDescription = null)
                },
                keyboardOptions =
                  KeyboardOptions(
                    keyboardType = KeyboardType.Phone,
                    imeAction = ImeAction.Done,
                  ),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier =
                  Modifier.fillMaxWidth()
                    .bringIntoViewOnFocus()
                    .testTag("pump_reg_contact_input"),
              )
            }
          }

          item {
            ModernCard(
              cornerRadius = 18.dp,
              containerColor = themeColors.dieselSoft,
              borderColor = themeColors.dieselAccent.copy(alpha = 0.35f),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Icon(
                  imageVector = Icons.Default.Fingerprint,
                  contentDescription = null,
                  tint = themeColors.dieselAccent,
                  modifier = Modifier.size(22.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(
                    text = "Automatic Unique Petrol Pump ID",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text =
                      "Your unique ID (such as PUMP-7K9A2M4X) will be generated and verified automatically upon registration.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }

          if (!uiState.isOnline) {
            item {
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = themeColors.errorSoft,
                border = BorderStroke(1.dp, themeColors.errorAccent.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth().testTag("pump_reg_offline_banner"),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Icon(
                    imageVector = Icons.Default.CloudOff,
                    contentDescription = "Offline warning",
                    tint = themeColors.errorAccent,
                    modifier = Modifier.size(18.dp),
                  )
                  Text(
                    text = "Internet connection is required to register your petrol pump and reserve a unique ID.",
                    style = MaterialTheme.typography.bodySmall,
                    color = themeColors.errorAccent,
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
                    .testTag("pump_reg_error_banner"),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    imageVector = Icons.Default.ErrorOutline,
                    contentDescription = "Registration error",
                    tint = themeColors.errorAccent,
                    modifier = Modifier.size(18.dp),
                  )
                  Text(
                    text = uiState.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = themeColors.errorAccent,
                    modifier = Modifier.weight(1f),
                  )
                  TextButton(onClick = onDismissError) {
                    Text("Dismiss")
                  }
                }
              }
            }
          }

          item {
            GradientActionButton(
              text =
                if (uiState.isRegistering) {
                  "Registering Petrol Pump..."
                } else {
                  "Register Petrol Pump"
                },
              icon = if (uiState.isRegistering) Icons.Default.Sync else Icons.Default.CheckCircle,
              gradientColors = listOf(themeColors.petrolCtaStart, themeColors.petrolCtaEnd),
              enabled = !uiState.isRegistering,
              showTrailingChevron = !uiState.isRegistering,
              onClick = {
                val err = PetrolPumpSanitizer.validatePumpName(pumpName)
                if (err != null) {
                  localNameError = err
                } else {
                  focusManager.clearFocus()
                  onRegisterPump(pumpName, address, contactNumber)
                }
              },
              modifier = Modifier.fillMaxWidth().testTag("pump_reg_submit_button"),
            )
          }

          item { Spacer(modifier = Modifier.height(16.dp)) }
        }
      }
    }
  }
}

@Composable
fun WorkerNotLinkedScreen(
  uiState: PumpWorkspaceUiState,
  onRefreshCheck: () -> Unit,
  onBackToRoleSelection: () -> Unit,
  onSignOut: () -> Unit,
  onLookupJoinInput: (String) -> Unit = {},
  onClearJoinPreview: () -> Unit = {},
  onSubmitJoinRequest: (note: String?, onSubmitted: () -> Unit) -> Unit = { _, _ -> },
  onCancelJoinRequest: (String) -> Unit = {},
  onNotify: (String) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val themeColors = FuelDeskTheme.colors
  var showJoinSheet by rememberSaveable { mutableStateOf(false) }
  var openWithScanner by rememberSaveable { mutableStateOf(false) }

  BackHandler {
    onBackToRoleSelection()
  }

  FuelDeskBackdrop(modifier = modifier.fillMaxSize().testTag("worker_not_linked_screen")) {
    Scaffold(
      containerColor = Color.Transparent,
      contentWindowInsets = WindowInsets.safeDrawing,
      topBar = {
        ModernTopAppBar(
          title = "Worker Account",
          onNavigateBack = onBackToRoleSelection,
        )
      },
    ) { innerPadding ->
      Box(
        modifier = Modifier.fillMaxSize().padding(innerPadding).consumeWindowInsets(innerPadding),
        contentAlignment = Alignment.TopCenter,
      ) {
        LazyColumn(
          modifier = Modifier.fillMaxSize().widthIn(max = 640.dp).testTag("worker_not_linked_list"),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          item {
            ModernCard(cornerRadius = 22.dp) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Box(
                  modifier =
                    Modifier.size(48.dp)
                      .clip(RoundedCornerShape(14.dp))
                      .background(themeColors.dieselSoft),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(
                    imageVector = Icons.Default.HourglassTop,
                    contentDescription = null,
                    tint = themeColors.dieselAccent,
                    modifier = Modifier.size(26.dp),
                  )
                }
                Text(
                  text = "No Petrol Pump Linked Yet",
                  style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text =
                    "Scan your Petrol Pump Owner's official QR code or enter your Petrol Pump ID below to request access.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Button(
                    onClick = {
                      onClearJoinPreview()
                      openWithScanner = true
                      showJoinSheet = true
                    },
                    modifier =
                      Modifier.weight(1f).heightIn(min = 48.dp).testTag("worker_scan_qr_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors =
                      ButtonDefaults.buttonColors(
                        containerColor = themeColors.petrolAccent,
                        contentColor = Color.White,
                      ),
                  ) {
                    Icon(
                      Icons.Default.QrCodeScanner,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Scan QR", maxLines = 1, overflow = TextOverflow.Ellipsis)
                  }
                  OutlinedButton(
                    onClick = {
                      onClearJoinPreview()
                      openWithScanner = false
                      showJoinSheet = true
                    },
                    modifier =
                      Modifier.weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("worker_enter_pump_id_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, themeColors.dieselAccent.copy(alpha = 0.5f)),
                    colors =
                      ButtonDefaults.outlinedButtonColors(
                        containerColor = themeColors.dieselSoft,
                        contentColor = themeColors.dieselAccent,
                      ),
                  ) {
                    Icon(
                      Icons.Default.Pin,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Pump ID", maxLines = 1, overflow = TextOverflow.Ellipsis)
                  }
                }

                Surface(
                  shape = RoundedCornerShape(14.dp),
                  color = themeColors.pillFill,
                  border = BorderStroke(1.dp, themeColors.cardBorder),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    Text(
                      text = "Signed-in Google Account",
                      style = MaterialTheme.typography.labelMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                      text = uiState.userName.ifBlank { "Google User" },
                      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (uiState.userEmail.isNotBlank()) {
                      Text(
                        text = uiState.userEmail,
                        style = MaterialTheme.typography.bodySmall,
                        color = themeColors.dieselAccent,
                        modifier = Modifier.testTag("worker_signed_in_email"),
                      )
                    }
                  }
                }

                if (!uiState.errorMessage.isNullOrBlank()) {
                  Text(
                    text = uiState.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = themeColors.errorAccent,
                  )
                }

                OutlinedButton(
                  onClick = onRefreshCheck,
                  enabled = !uiState.isCheckingWorkspace,
                  modifier =
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("worker_refresh_button"),
                  shape = RoundedCornerShape(14.dp),
                ) {
                  if (uiState.isCheckingWorkspace) {
                    CircularProgressIndicator(
                      modifier = Modifier.size(18.dp),
                      strokeWidth = 2.dp,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Checking...")
                  } else {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Check Link Status")
                  }
                }
                OutlinedButton(
                  onClick = onBackToRoleSelection,
                  modifier =
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("worker_back_role_button"),
                  shape = RoundedCornerShape(14.dp),
                ) {
                  Text("Back to Role Selection")
                }
                OutlinedButton(
                  onClick = onSignOut,
                  modifier =
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("worker_sign_out_button"),
                  shape = RoundedCornerShape(14.dp),
                ) {
                  Icon(
                    Icons.AutoMirrored.Filled.Logout,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(modifier = Modifier.width(8.dp))
                  Text("Sign Out")
                }
              }
            }
          }

          if (uiState.workerAccessRequests.isNotEmpty()) {
            item {
              Text(
                text = "My Join Requests",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
              )
            }
            uiState.workerAccessRequests.forEach { req ->
              item(key = "worker_req_${req.requestId}") {
                WorkerAccessRequestCard(
                  request = req,
                  isBusy = uiState.processingRequestId == req.requestId,
                  isOnline = uiState.isOnline,
                  onCancel = { onCancelJoinRequest(req.requestId) },
                )
              }
            }
          }
        }
      }
    }
  }

  if (showJoinSheet) {
    JoinPumpSheet(
      initialOpenScanner = openWithScanner,
      joinPreview = uiState.joinPreview,
      isSubmitting = uiState.isSubmittingAccessRequest,
      isOnline = uiState.isOnline,
      onLookupInput = onLookupJoinInput,
      onClearPreview = onClearJoinPreview,
      onSubmitRequest = { note ->
        onSubmitJoinRequest(note) {
          showJoinSheet = false
        }
      },
      onNotify = onNotify,
      onDismiss = {
        if (!uiState.isSubmittingAccessRequest) {
          onClearJoinPreview()
          showJoinSheet = false
        }
      },
    )
  }
}

@Composable
private fun WorkerAccessRequestCard(
  request: PumpAccessRequest,
  isBusy: Boolean,
  isOnline: Boolean,
  onCancel: () -> Unit,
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
    modifier = Modifier.fillMaxWidth().testTag("worker_request_card_${request.requestId}"),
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
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = request.pumpName.ifBlank { request.pumpId },
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text =
              "${request.pumpId} • ${
                if (request.resolvedSource() == AccessRequestSource.QR_CODE) "Via QR Code"
                else "Via Petrol Pump ID"
              }",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
      request.createdAt?.toDate()?.time?.let { createdMs ->
        Text(
          text = "Requested ${DateTimeUtils.formatDateTime(createdMs)}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      if (status == AccessRequestStatus.PENDING) {
        OutlinedButton(
          onClick = onCancel,
          enabled = !isBusy && isOnline,
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("worker_cancel_request_${request.requestId}"),
          shape = RoundedCornerShape(12.dp),
        ) {
          Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(if (isBusy) "Cancelling..." else "Cancel Request")
        }
      }
    }
  }
}

@Composable
private fun SignedInAccountBanner(
  userName: String,
  userEmail: String,
  photoUrl: String?,
  onSignOut: (() -> Unit)?,
  signOutTestTag: String?,
) {
  val themeColors = FuelDeskTheme.colors
  ModernCard(cornerRadius = 18.dp) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier =
          Modifier.size(44.dp)
            .clip(CircleShape)
            .background(themeColors.petrolSoft),
        contentAlignment = Alignment.Center,
      ) {
        if (!photoUrl.isNullOrBlank()) {
          AsyncImage(
            model = photoUrl,
            contentDescription = "Google account photo",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().clip(CircleShape),
          )
        } else {
          Icon(
            imageVector = Icons.Default.Person,
            contentDescription = null,
            tint = themeColors.petrolAccent,
            modifier = Modifier.size(22.dp),
          )
        }
      }
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = userName.ifBlank { "Google Account" },
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (userEmail.isNotBlank()) {
          Text(
            text = userEmail,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      if (onSignOut != null) {
        TextButton(
          onClick = onSignOut,
          modifier =
            Modifier.heightIn(min = 48.dp)
              .then(if (signOutTestTag != null) Modifier.testTag(signOutTestTag) else Modifier),
        ) {
          Text("Sign Out")
        }
      }
    }
  }
}

@Composable
private fun RoleOptionCard(
  title: String,
  badge: String,
  description: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  accentColor: Color,
  softColor: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val themeColors = FuelDeskTheme.colors
  ModernCard(
    cornerRadius = 20.dp,
    borderColor = accentColor.copy(alpha = 0.40f),
    onClick = onClick,
    modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Box(
        modifier =
          Modifier.size(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(softColor),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = accentColor,
          modifier = Modifier.size(26.dp),
        )
      }
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = softColor,
          border = BorderStroke(1.dp, accentColor.copy(alpha = 0.30f)),
        ) {
          Text(
            text = badge,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = accentColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
          )
        }
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = description,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Box(
        modifier =
          Modifier.size(36.dp)
            .clip(CircleShape)
            .background(themeColors.pillFill),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.ArrowForward,
          contentDescription = "Select $title",
          tint = accentColor,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

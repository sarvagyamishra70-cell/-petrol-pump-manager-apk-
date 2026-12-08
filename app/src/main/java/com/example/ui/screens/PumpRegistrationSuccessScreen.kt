package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.PetrolPump
import com.example.data.model.PumpRole
import com.example.ui.components.FuelDeskBackdrop
import com.example.ui.components.GradientActionButton
import com.example.ui.components.ModernBrandedHeader
import com.example.ui.components.ModernCard
import com.example.ui.components.ModernHeroCard
import com.example.ui.theme.FuelDeskTheme
import com.example.util.DateTimeUtils

@Composable
fun PumpRegistrationSuccessScreen(
  pump: PetrolPump,
  ownerName: String,
  ownerEmail: String,
  onCopyPumpId: (String) -> Unit,
  onContinueToDashboard: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val themeColors = FuelDeskTheme.colors
  var showDetailsDialog by remember { mutableStateOf(false) }

  val registrationDateText =
    remember(pump.createdAt) {
      val millis = pump.createdAt?.toDate()?.time ?: System.currentTimeMillis()
      DateTimeUtils.formatDate(millis)
    }

  FuelDeskBackdrop(modifier = modifier.fillMaxSize().testTag("pump_registration_success_screen")) {
    Scaffold(
      containerColor = Color.Transparent,
      contentWindowInsets = WindowInsets.safeDrawing,
    ) { innerPadding ->
      Box(
        modifier = Modifier.fillMaxSize().padding(innerPadding).consumeWindowInsets(innerPadding),
        contentAlignment = Alignment.TopCenter,
      ) {
        LazyColumn(
          modifier =
            Modifier.fillMaxSize().widthIn(max = 680.dp).testTag("pump_registration_success_list"),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          item {
            ModernBrandedHeader(
              primaryTitle = "Registration",
              accentTitle = "Complete",
              subtitleContent = {
                Text(
                  text = "Your petrol pump workspace has been created and linked to your Google account.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              },
            )
          }

          item {
            ModernHeroCard {
              Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Success",
                    tint = themeColors.petrolAccent,
                    modifier = Modifier.size(28.dp),
                  )
                  Text(
                    text = "Petrol Pump Registered!",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                }

                Text(
                  text = pump.pumpName,
                  style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                  color = MaterialTheme.colorScheme.onSurface,
                  modifier = Modifier.testTag("success_pump_name"),
                )

                Surface(
                  shape = RoundedCornerShape(16.dp),
                  color = themeColors.dieselSoft,
                  border = BorderStroke(1.dp, themeColors.dieselAccent.copy(alpha = 0.45f)),
                  modifier =
                    Modifier.fillMaxWidth()
                      .semantics(mergeDescendants = true) {}
                      .testTag("success_pump_id_card"),
                ) {
                  Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    Text(
                      text = "UNIQUE PETROL PUMP ID",
                      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                      color = themeColors.dieselAccent,
                    )
                    SelectionContainer {
                      Text(
                        text = pump.pumpId,
                        style =
                          MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                          ),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("success_pump_id"),
                      )
                    }
                    Text(
                      text = "Keep this ID handy when viewing pump details or inviting staff later.",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }

                OutlinedButton(
                  onClick = { onCopyPumpId(pump.pumpId) },
                  modifier =
                    Modifier.fillMaxWidth()
                      .heightIn(min = 48.dp)
                      .testTag("copy_pump_id_button"),
                  shape = RoundedCornerShape(14.dp),
                  border = BorderStroke(1.dp, themeColors.dieselAccent.copy(alpha = 0.5f)),
                  colors =
                    ButtonDefaults.outlinedButtonColors(
                      containerColor = themeColors.pillFill,
                      contentColor = themeColors.dieselAccent,
                    ),
                ) {
                  Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(modifier = Modifier.width(8.dp))
                  Text("Copy Petrol Pump ID")
                }
              }
            }
          }

          item {
            ModernCard(cornerRadius = 20.dp) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Text(
                  text = "Workspace Summary",
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                  color = MaterialTheme.colorScheme.onSurface,
                )
                HorizontalDivider(color = themeColors.divider)
                PumpDetailRow(
                  label = "Owner Name",
                  value = ownerName.ifBlank { "Owner" },
                  valueTag = "success_owner_name",
                )
                PumpDetailRow(
                  label = "Google Email",
                  value = ownerEmail.ifBlank { "Signed-in Google account" },
                  valueTag = "success_owner_email",
                )
                PumpDetailRow(
                  label = "Role",
                  value = "OWNER",
                )
                PumpDetailRow(
                  label = "Registration Date",
                  value = registrationDateText,
                  valueTag = "success_registration_date",
                )
                if (!pump.address.isNullOrBlank()) {
                  PumpDetailRow(label = "Address", value = pump.address)
                }
                if (!pump.contactNumber.isNullOrBlank()) {
                  PumpDetailRow(label = "Contact", value = pump.contactNumber)
                }
              }
            }
          }

          item {
            OutlinedButton(
              onClick = { showDetailsDialog = true },
              modifier =
                Modifier.fillMaxWidth()
                  .heightIn(min = 48.dp)
                  .testTag("view_pump_details_button"),
              shape = RoundedCornerShape(14.dp),
            ) {
              Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("View Petrol Pump Details")
            }
          }

          item {
            GradientActionButton(
              text = "Continue to Dashboard",
              icon = Icons.Default.Dashboard,
              gradientColors = listOf(themeColors.petrolCtaStart, themeColors.petrolCtaEnd),
              onClick = onContinueToDashboard,
              showTrailingChevron = true,
              modifier = Modifier.fillMaxWidth().testTag("continue_to_dashboard_button"),
            )
          }

          item { Spacer(modifier = Modifier.height(16.dp)) }
        }
      }
    }
  }

  if (showDetailsDialog) {
    PumpDetailsDialog(
      pump = pump,
      role = PumpRole.OWNER,
      ownerName = ownerName,
      ownerEmail = ownerEmail,
      onCopyPumpId = onCopyPumpId,
      onDismiss = { showDetailsDialog = false },
    )
  }
}

@Composable
fun PumpDetailsDialog(
  pump: PetrolPump,
  role: PumpRole?,
  ownerName: String,
  ownerEmail: String,
  onCopyPumpId: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val registrationDate =
    remember(pump.createdAt) {
      val ms = pump.createdAt?.toDate()?.time
      if (ms != null) DateTimeUtils.formatDate(ms) else "Registered"
    }

  AlertDialog(
    onDismissRequest = onDismiss,
    icon = {
      Icon(
        imageVector = Icons.Default.LocalGasStation,
        contentDescription = null,
        tint = FuelDeskTheme.colors.petrolAccent,
      )
    },
    title = {
      Text(
        text = "Petrol Pump Details",
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
      )
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        PumpDetailRow(label = "Petrol Pump Name", value = pump.pumpName)
        PumpDetailRow(label = "Petrol Pump ID", value = pump.pumpId)
        PumpDetailRow(label = "Role", value = role?.firestoreValue ?: "MEMBER")
        if (ownerName.isNotBlank()) {
          PumpDetailRow(label = "Account Name", value = ownerName)
        }
        if (ownerEmail.isNotBlank()) {
          PumpDetailRow(label = "Google Email", value = ownerEmail)
        }
        PumpDetailRow(label = "Registration Date", value = registrationDate)
        PumpDetailRow(label = "Status", value = pump.status.ifBlank { "ACTIVE" })
        if (!pump.address.isNullOrBlank()) {
          PumpDetailRow(label = "Address", value = pump.address)
        }
        if (!pump.contactNumber.isNullOrBlank()) {
          PumpDetailRow(label = "Contact", value = pump.contactNumber)
        }
      }
    },
    confirmButton = {
      Button(onClick = { onCopyPumpId(pump.pumpId) }) {
        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Copy ID")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Close")
      }
    },
  )
}

@Composable
internal fun PumpDetailRow(
  label: String,
  value: String,
  valueTag: String? = null,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.Top,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(end = 12.dp),
    )
    Text(
      text = value,
      style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
      modifier =
        if (valueTag != null) {
          Modifier.weight(1f, fill = false).testTag(valueTag)
        } else {
          Modifier.weight(1f, fill = false)
        },
    )
  }
}

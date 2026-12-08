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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.OfflineBolt
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.components.FuelDeskBackdrop
import com.example.ui.components.ModernBrandedHeader
import com.example.ui.components.ModernCard
import com.example.ui.components.ModernHeroCard
import com.example.ui.theme.FuelDeskTheme
import com.example.ui.viewmodel.AccountUiState

@Composable
fun GoogleSignInScreen(
  accountUiState: AccountUiState,
  onGoogleSignIn: () -> Unit,
  onContinueOfflineMode: () -> Unit,
  onDismissError: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val themeColors = FuelDeskTheme.colors

  FuelDeskBackdrop(modifier = modifier.fillMaxSize().testTag("google_sign_in_screen")) {
    Scaffold(
      containerColor = Color.Transparent,
      contentWindowInsets = WindowInsets.safeDrawing,
    ) { innerPadding ->
      Box(
        modifier = Modifier.fillMaxSize().padding(innerPadding).consumeWindowInsets(innerPadding),
        contentAlignment = Alignment.TopCenter,
      ) {
        LazyColumn(
          modifier = Modifier.fillMaxSize().widthIn(max = 640.dp).testTag("google_sign_in_list"),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          item {
            ModernBrandedHeader(
              primaryTitle = "Petrol Pump",
              accentTitle = "Manager",
              subtitleContent = {
                Text(
                  text = "Sign in with Google to open or register your petrol pump workspace.",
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
                Surface(
                  shape = RoundedCornerShape(999.dp),
                  color =
                    if (accountUiState.isOnline) {
                      themeColors.petrolSoft
                    } else {
                      themeColors.dieselSoft
                    },
                  border =
                    BorderStroke(
                      1.dp,
                      if (accountUiState.isOnline) {
                        themeColors.petrolAccent.copy(alpha = 0.35f)
                      } else {
                        themeColors.dieselAccent.copy(alpha = 0.35f)
                      },
                    ),
                  modifier =
                    Modifier.semantics(mergeDescendants = true) {}
                      .testTag("google_signin_network_badge"),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Icon(
                      imageVector =
                        if (accountUiState.isOnline) Icons.Default.CloudDone else Icons.Default.CloudOff,
                      contentDescription = null,
                      tint =
                        if (accountUiState.isOnline) {
                          themeColors.petrolAccent
                        } else {
                          themeColors.dieselAccent
                        },
                      modifier = Modifier.size(14.dp),
                    )
                    Text(
                      text =
                        if (accountUiState.isOnline) {
                          "Cloud Workspace Ready"
                        } else {
                          "Offline • Connect for Google Sign-In"
                        },
                      style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                      color =
                        if (accountUiState.isOnline) {
                          themeColors.petrolAccent
                        } else {
                          themeColors.dieselAccent
                        },
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }

                Text(
                  text = "Welcome to FuelDesk Cloud",
                  style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text =
                    "Use your Google account to create your official petrol pump workspace with an automatic unique Petrol Pump ID, or access the station linked to your account.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  SignInHighlightRow(
                    icon = Icons.Default.LocalGasStation,
                    tint = themeColors.petrolAccent,
                    text = "Register your petrol pump & receive a unique PUMP-XXXXXXXX ID",
                  )
                  SignInHighlightRow(
                    icon = Icons.Default.VerifiedUser,
                    tint = themeColors.dieselAccent,
                    text = "Secure Google Authentication tied strictly to your account",
                  )
                }

                Button(
                  onClick = onGoogleSignIn,
                  enabled = accountUiState.isFirebaseAvailable && !accountUiState.isSigningIn,
                  modifier =
                    Modifier.fillMaxWidth()
                      .heightIn(min = 52.dp)
                      .testTag("launch_google_sign_in_button"),
                  shape = RoundedCornerShape(16.dp),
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
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Signing in with Google...")
                  } else {
                    Icon(
                      imageVector = Icons.AutoMirrored.Filled.Login,
                      contentDescription = null,
                      modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                      text = "Sign in with Google",
                      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    )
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
                        .testTag("launch_google_signin_error_banner"),
                  ) {
                    Row(
                      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = "Sign-in error",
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
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    imageVector = Icons.Default.OfflineBolt,
                    contentDescription = null,
                    tint = themeColors.dieselAccent,
                    modifier = Modifier.size(18.dp),
                  )
                  Text(
                    text = "Offline Local Mode",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                }
                Text(
                  text =
                    "Prefer to record sales, stock, expenses, and reports strictly on this device without signing in? You can sign in later from Settings.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                  onClick = onContinueOfflineMode,
                  enabled = !accountUiState.isSigningIn,
                  modifier =
                    Modifier.fillMaxWidth()
                      .heightIn(min = 48.dp)
                      .testTag("continue_offline_mode_button"),
                  shape = RoundedCornerShape(14.dp),
                  border = BorderStroke(1.dp, themeColors.cardBorder),
                  colors =
                    ButtonDefaults.outlinedButtonColors(
                      containerColor = themeColors.pillFill,
                      contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                ) {
                  Text("Continue in Offline Local Mode")
                }
              }
            }
          }

          item { Spacer(modifier = Modifier.height(16.dp)) }
        }
      }
    }
  }
}

@Composable
private fun SignInHighlightRow(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  tint: Color,
  text: String,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = tint,
      modifier = Modifier.size(18.dp),
    )
    Text(
      text = text,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurface,
    )
  }
}

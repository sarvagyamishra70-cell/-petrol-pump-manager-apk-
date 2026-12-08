package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.remote.SyncHealth
import com.example.data.remote.SyncStatusUiState
import com.example.ui.theme.FuelDeskTheme
import com.example.util.DateTimeUtils

@Composable
fun SyncStatusBadgePill(
  syncStatus: SyncStatusUiState,
  onClick: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val themeColors = FuelDeskTheme.colors
  val (label, container, border, tint, icon) =
    when (syncStatus.health) {
      SyncHealth.OFFLINE_LOCAL ->
        SyncVisual(
          label = "Offline Local Mode",
          container = themeColors.pillFill,
          border = themeColors.cardBorder,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          icon = Icons.Default.CloudOff,
        )
      SyncHealth.SYNCED ->
        SyncVisual(
          label = "Synced",
          container = themeColors.successSoft,
          border = themeColors.successAccent.copy(alpha = 0.45f),
          tint = themeColors.successAccent,
          icon = Icons.Default.CloudDone,
        )
      SyncHealth.SYNCING ->
        SyncVisual(
          label = "Syncing…",
          container = themeColors.dieselSoft,
          border = themeColors.dieselAccent.copy(alpha = 0.45f),
          tint = themeColors.dieselAccent,
          icon = Icons.Default.CloudSync,
        )
      SyncHealth.PENDING ->
        SyncVisual(
          label =
            if (syncStatus.pendingCount > 0) "Pending Sync (${syncStatus.pendingCount})"
            else "Pending Sync",
          container = themeColors.warningSoft,
          border = themeColors.warningAccent.copy(alpha = 0.45f),
          tint = themeColors.warningAccent,
          icon = Icons.Default.CloudQueue,
        )
      SyncHealth.OFFLINE ->
        SyncVisual(
          label =
            if (syncStatus.pendingCount > 0) "Offline • ${syncStatus.pendingCount} queued"
            else "Offline",
          container = themeColors.warningSoft,
          border = themeColors.warningAccent.copy(alpha = 0.45f),
          tint = themeColors.warningAccent,
          icon = Icons.Default.CloudOff,
        )
      SyncHealth.ERROR ->
        SyncVisual(
          label = "Sync Attention Needed",
          container = themeColors.errorSoft,
          border = themeColors.errorAccent.copy(alpha = 0.45f),
          tint = themeColors.errorAccent,
          icon = Icons.Default.ErrorOutline,
        )
    }

  val clickableMod =
    if (onClick != null) {
      Modifier.clip(RoundedCornerShape(999.dp)).clickable(onClick = onClick)
    } else {
      Modifier
    }

  Surface(
    shape = RoundedCornerShape(999.dp),
    color = container,
    border = BorderStroke(1.dp, border),
    modifier =
      modifier
        .then(clickableMod)
        .semantics(mergeDescendants = true) {}
        .testTag("sync_status_badge"),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      if (syncStatus.health == SyncHealth.SYNCING) {
        CircularProgressIndicator(
          modifier = Modifier.size(13.dp),
          strokeWidth = 2.dp,
          color = tint,
        )
      } else {
        Icon(
          imageVector = icon,
          contentDescription = label,
          tint = tint,
          modifier = Modifier.size(14.dp),
        )
      }
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        color = tint,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun SyncStatusDetailCard(
  syncStatus: SyncStatusUiState,
  onRetrySync: () -> Unit,
  modifier: Modifier = Modifier,
) {
  if (!syncStatus.isCloudWorkspace) return

  val themeColors = FuelDeskTheme.colors
  val lastSyncLabel =
    if (syncStatus.lastSyncAtMillis > 0L) {
      DateTimeUtils.formatDateTime(syncStatus.lastSyncAtMillis)
    } else {
      "Waiting for first sync"
    }

  ModernCard(
    cornerRadius = 20.dp,
    modifier = modifier.fillMaxWidth().testTag("sync_status_detail_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = Icons.Default.CloudSync,
            contentDescription = null,
            tint = themeColors.dieselAccent,
            modifier = Modifier.size(20.dp),
          )
          Text(
            text = "Real-Time Cloud Sync",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
        SyncStatusBadgePill(syncStatus = syncStatus)
      }

      Text(
        text = "Last synced: $lastSyncLabel",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      if (syncStatus.pendingCount > 0) {
        Text(
          text =
            "${syncStatus.pendingCount} offline change(s) queued to sync automatically when online.",
          style = MaterialTheme.typography.bodySmall,
          color = themeColors.warningAccent,
        )
      }

      if (!syncStatus.lastErrorMessage.isNullOrBlank()) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = themeColors.errorSoft,
          border = BorderStroke(1.dp, themeColors.errorAccent.copy(alpha = 0.35f)),
          modifier = Modifier.fillMaxWidth().testTag("sync_error_message"),
        ) {
          Text(
            text = syncStatus.lastErrorMessage,
            style = MaterialTheme.typography.bodySmall,
            color = themeColors.errorAccent,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          )
        }
      }

      if (!syncStatus.statusMessage.isNullOrBlank() && syncStatus.lastErrorMessage.isNullOrBlank()) {
        Text(
          text = syncStatus.statusMessage,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      OutlinedButton(
        onClick = onRetrySync,
        enabled = syncStatus.health != SyncHealth.SYNCING,
        modifier =
          Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("sync_retry_button"),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, themeColors.dieselAccent.copy(alpha = 0.45f)),
        colors =
          ButtonDefaults.outlinedButtonColors(
            containerColor = themeColors.dieselSoft,
            contentColor = themeColors.dieselAccent,
          ),
      ) {
        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(if (syncStatus.health == SyncHealth.SYNCING) "Syncing…" else "Retry Sync Now")
      }
    }
  }
}

@Composable
fun LocalDataMigrationBanner(
  syncStatus: SyncStatusUiState,
  onImportLocalData: () -> Unit,
  onKeepSeparate: () -> Unit,
  modifier: Modifier = Modifier,
) {
  if (!syncStatus.isCloudWorkspace || !syncStatus.showLocalMigrationPrompt || syncStatus.unlinkedLocalRecordCount <= 0) {
    return
  }

  val themeColors = FuelDeskTheme.colors

  ModernCard(
    cornerRadius = 20.dp,
    containerColor = themeColors.dieselSoft,
    borderColor = themeColors.dieselAccent.copy(alpha = 0.45f),
    modifier = modifier.fillMaxWidth().testTag("local_migration_banner"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Default.UploadFile,
          contentDescription = null,
          tint = themeColors.dieselAccent,
          modifier = Modifier.size(20.dp),
        )
        Text(
          text = "Offline Local Records Found (${syncStatus.unlinkedLocalRecordCount})",
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
      Text(
        text =
          "You have existing local records on this device from Offline Local Mode. Keep them separate on this device, or import them into ${syncStatus.pumpName ?: "this pump workspace"}.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
          onClick = onKeepSeparate,
          enabled = !syncStatus.isMigratingLocalData,
          modifier =
            Modifier.weight(1f)
              .heightIn(min = 48.dp)
              .testTag("local_migration_keep_separate_button"),
          shape = RoundedCornerShape(14.dp),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
        ) {
          Text("Keep Separate", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Button(
          onClick = onImportLocalData,
          enabled = !syncStatus.isMigratingLocalData,
          modifier =
            Modifier.weight(1f)
              .heightIn(min = 48.dp)
              .testTag("local_migration_import_button"),
          shape = RoundedCornerShape(14.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = themeColors.dieselAccent,
              contentColor = Color.White,
            ),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
        ) {
          Text(
            if (syncStatus.isMigratingLocalData) "Importing…" else "Import to Pump",
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

private data class SyncVisual(
  val label: String,
  val container: Color,
  val border: Color,
  val tint: Color,
  val icon: androidx.compose.ui.graphics.vector.ImageVector,
)

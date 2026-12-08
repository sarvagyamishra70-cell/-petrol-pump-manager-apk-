package com.example.trial

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.LockClock
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.FuelDeskRepository
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.GradientActionButton
import com.example.ui.screens.SettingsSectionCard
import com.example.ui.theme.DieselBlue
import com.example.ui.theme.DieselBlueLight
import com.example.ui.theme.FuelDeskTheme
import com.example.ui.theme.NumericFigureStyle
import com.example.ui.theme.PetrolOrange
import com.example.ui.theme.PetrolOrangeDeep
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private val TrialNightBlack = Color(0xFF02050B)
private val TrialDeepNavy = Color(0xFF050E20)
private val TrialNavyGlow = Color(0xFF0A1D3D)
private val TrialMutedIce = Color(0xFFB8C7E0)

/**
 * Section rendered inside SettingsScreen preserving the exact SettingsSectionCard styling.
 */
@Composable
fun TrialInformationSettingsCard(
  snapshot: TrialSnapshot,
  modifier: Modifier = Modifier,
) {
  val themeColors = FuelDeskTheme.colors
  val isActive = snapshot.status == TrialStatus.ACTIVE
  val statusLabel = if (isActive) "Active" else "Expired"
  val statusBg = if (isActive) themeColors.successSoft else themeColors.errorSoft
  val statusFg = if (isActive) themeColors.successAccent else themeColors.errorAccent
  val progressColor =
    when {
      !isActive -> themeColors.errorAccent
      snapshot.isOneDayWarningWindow -> themeColors.petrolAccent
      else -> themeColors.dieselAccent
    }
  val percentUsed = (snapshot.progressFraction * 100f).roundToInt().coerceIn(0, 100)

  Box(modifier = modifier.testTag("trial_info_card")) {
    SettingsSectionCard(
      title = "Trial Information",
      icon = Icons.Default.Schedule,
      iconTint = themeColors.petrolAccent,
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Status",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = statusBg,
          border = BorderStroke(1.dp, statusFg.copy(alpha = 0.4f)),
        ) {
          Text(
            text = statusLabel,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = statusFg,
            modifier =
              Modifier.padding(horizontal = 12.dp, vertical = 4.dp).testTag("trial_status_value"),
          )
        }
      }

      Text(
        text = formatTrialRemainingTime(snapshot.remainingMs),
        style =
          MaterialTheme.typography.titleSmall.merge(NumericFigureStyle).copy(
            fontWeight = FontWeight.Bold
          ),
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.testTag("trial_remaining_value"),
      )

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        LinearProgressIndicator(
          progress = { snapshot.progressFraction },
          modifier =
            Modifier.fillMaxWidth()
              .height(8.dp)
              .clip(RoundedCornerShape(999.dp))
              .testTag("trial_progress_bar"),
          color = progressColor,
          trackColor = themeColors.pillFill,
          strokeCap = StrokeCap.Round,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "Trial usage",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = "$percentUsed% used",
            style = MaterialTheme.typography.labelSmall.merge(NumericFigureStyle),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      HorizontalDivider(color = themeColors.divider)

      TrialDetailRow(
        label = "Total Trial Duration",
        value = if (snapshot.isTestingMode) "10 Minutes (Testing)" else "7 Days",
      )
      TrialDetailRow(
        label = "Trial Started",
        value = formatTrialDate(snapshot.activationTimestampMs, includeTime = snapshot.isTestingMode),
      )
      TrialDetailRow(
        label = "Trial Expires",
        value = formatTrialDate(snapshot.expiresAtTimestampMs, includeTime = snapshot.isTestingMode),
      )
    }
  }
}

@Composable
private fun TrialDetailRow(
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
      modifier = Modifier.padding(end = 12.dp),
    )
    Text(
      text = value,
      style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
      color = MaterialTheme.colorScheme.onSurface,
      textAlign = TextAlign.End,
    )
  }
}

/**
 * One-Day Trial Expiry Warning popup shown when 1 day (or test threshold) remains.
 */
@Composable
fun TrialOneDayWarningDialog(
  onExportMyData: () -> Unit,
  onRemindMeLater: () -> Unit,
) {
  val themeColors = FuelDeskTheme.colors
  AlertDialog(
    onDismissRequest = onRemindMeLater,
    containerColor = themeColors.cardContainer,
    titleContentColor = MaterialTheme.colorScheme.onSurface,
    textContentColor = MaterialTheme.colorScheme.onSurface,
    icon = {
      Box(
        modifier =
          Modifier.size(48.dp)
            .clip(CircleShape)
            .background(themeColors.warningSoft),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Default.WarningAmber,
          contentDescription = null,
          tint = themeColors.warningAccent,
          modifier = Modifier.size(26.dp),
        )
      }
    },
    title = {
      Text(
        text = "Your Trial Ends Tomorrow!",
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().testTag("trial_warning_title"),
      )
    },
    text = {
      Text(
        text =
          "Your 7-day free trial will expire in 1 day.\n\n" +
            "Please export your important data before your trial ends.\n\n" +
            "After expiration, the app will be locked. You will need to export your data before the trial data is deleted.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    },
    confirmButton = {
      Button(
        onClick = onExportMyData,
        colors =
          ButtonDefaults.buttonColors(
            containerColor = PetrolOrange,
            contentColor = Color.White,
          ),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.heightIn(min = 48.dp).testTag("trial_warning_export_button"),
      ) {
        Text("Export My Data", fontWeight = FontWeight.SemiBold)
      }
    },
    dismissButton = {
      TextButton(
        onClick = onRemindMeLater,
        modifier = Modifier.heightIn(min = 48.dp).testTag("trial_warning_remind_later_button"),
      ) {
        Text("Remind Me Later")
      }
    },
  )
}

/**
 * Full-screen trial lock displayed once the 7-day trial has ended.
 * Uses the dark blue background, glowing icon, clean message, and orange Close App button
 * without any green saved-data box or extra clutter.
 */
@Composable
fun TrialExpirationScreen(
  snapshot: TrialSnapshot,
  repository: FuelDeskRepository,
  onDataPurged: suspend () -> Unit,
  onCloseApp: () -> Unit,
  onNotify: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(enabled = true) { onCloseApp() }

  val scope = rememberCoroutineScope()
  var showExportDialog by remember { mutableStateOf(false) }
  var showDeleteConfirmDialog by remember { mutableStateOf(false) }
  var isPurging by remember { mutableStateOf(false) }

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            colors = listOf(TrialDeepNavy, TrialNavyGlow, TrialDeepNavy, TrialNightBlack)
          )
        )
        .testTag("trial_expiration_screen")
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      if (size.minDimension <= 1f) return@Canvas
      val w = size.width
      val h = size.height
      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(DieselBlue.copy(alpha = 0.24f), Color.Transparent),
            center = Offset(w * 0.5f, h * 0.28f),
            radius = maxOf(w, h) * 0.45f,
          ),
        center = Offset(w * 0.5f, h * 0.28f),
        radius = maxOf(w, h) * 0.45f,
      )
      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(PetrolOrange.copy(alpha = 0.14f), Color.Transparent),
            center = Offset(w * 0.85f, h * 0.88f),
            radius = maxOf(w, h) * 0.35f,
          ),
        center = Offset(w * 0.85f, h * 0.88f),
        radius = maxOf(w, h) * 0.35f,
      )
    }

    Box(
      modifier =
        Modifier.fillMaxSize()
          .windowInsetsPadding(WindowInsets.safeDrawing)
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 24.dp, vertical = 32.dp),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().widthIn(max = 460.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
      ) {
        Box(
          modifier =
            Modifier.size(92.dp)
              .clip(CircleShape)
              .background(Color(0xFF0E2958))
              .border(2.dp, DieselBlueLight.copy(alpha = 0.65f), CircleShape),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Default.LockClock,
            contentDescription = "Free trial ended",
            tint = PetrolOrange,
            modifier = Modifier.size(44.dp),
          )
        }

        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(
            text = "Your Free Trial Has Ended",
            color = Color.White,
            fontSize = 26.sp,
            lineHeight = 32.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("trial_expired_title"),
          )
          Text(
            text = "Thank you for trying Petrol Pump App.",
            color = TrialMutedIce,
            fontSize = 16.sp,
            lineHeight = 22.sp,
            textAlign = TextAlign.Center,
          )
          Text(
            text = "Contact the app owner to get the full version.",
            color = TrialMutedIce.copy(alpha = 0.90f),
            fontSize = 15.sp,
            lineHeight = 22.sp,
            textAlign = TextAlign.Center,
          )
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (!snapshot.dataDeletedAfterExpiry) {
          OutlinedButton(
            onClick = { showExportDialog = true },
            enabled = !isPurging,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.2.dp, DieselBlueLight.copy(alpha = 0.7f)),
            colors =
              ButtonDefaults.outlinedButtonColors(
                containerColor = Color(0xFF0E2958).copy(alpha = 0.75f),
                contentColor = Color.White,
              ),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 50.dp)
                .testTag("trial_expired_export_button"),
          ) {
            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text = "Export My Data",
              fontSize = 15.sp,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        GradientActionButton(
          text = "Close App",
          icon = Icons.Default.LockClock,
          gradientColors = listOf(PetrolOrange, PetrolOrangeDeep),
          onClick = onCloseApp,
          showTrailingChevron = false,
          enabled = !isPurging,
          modifier = Modifier.fillMaxWidth().testTag("trial_close_app_button"),
        )

        if (!snapshot.dataDeletedAfterExpiry) {
          TextButton(
            onClick = { showDeleteConfirmDialog = true },
            enabled = !isPurging,
            modifier = Modifier.heightIn(min = 48.dp).testTag("trial_expired_delete_button"),
          ) {
            Icon(
              Icons.Default.DeleteOutline,
              contentDescription = null,
              tint = TrialMutedIce.copy(alpha = 0.85f),
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = "Delete Trial Data",
              color = TrialMutedIce.copy(alpha = 0.90f),
              fontWeight = FontWeight.Medium,
            )
          }
        }
      }
    }
  }

  if (showExportDialog) {
    TrialExportDialog(
      activationTimestampMs = snapshot.activationTimestampMs,
      repository = repository,
      isPostExpiry = true,
      onOpenReportsScreen = null,
      onPostExpiryExportSucceeded = {
        scope.launch {
          isPurging = true
          runCatching { onDataPurged() }
            .onSuccess {
              showExportDialog = false
              onNotify("Data exported and trial data cleared")
            }
            .onFailure { onNotify("Exported, but cleanup failed: ${it.message ?: "Unknown error"}") }
          isPurging = false
        }
      },
      onNotify = onNotify,
      onDismiss = { if (!isPurging) showExportDialog = false },
    )
  }

  if (showDeleteConfirmDialog) {
    ConfirmDeleteDialog(
      title = "Delete Trial Data?",
      message =
        "This will permanently erase all trial sales, fuel deliveries, expenses, employees, and settings from this device without exporting. The trial will remain expired.",
      confirmLabel = "Delete Trial Data",
      onConfirm = {
        showDeleteConfirmDialog = false
        scope.launch {
          isPurging = true
          runCatching { onDataPurged() }
            .onSuccess { onNotify("Trial data deleted") }
            .onFailure { onNotify("Delete failed: ${it.message ?: "Unknown error"}") }
          isPurging = false
        }
      },
      onDismiss = { showDeleteConfirmDialog = false },
    )
  }
}

/**
 * Shared Excel (.xlsx) & PDF (.pdf) export dialog used by both the 1-day warning popup
 * and the expired trial screen.
 *
 * When [isPostExpiry] is true, [onPostExpiryExportSucceeded] is invoked ONLY after the
 * destination file write and flush succeed completely; cancelling or failing never deletes data.
 */
@Composable
fun TrialExportDialog(
  activationTimestampMs: Long,
  repository: FuelDeskRepository,
  isPostExpiry: Boolean,
  onOpenReportsScreen: (() -> Unit)?,
  onPostExpiryExportSucceeded: () -> Unit,
  onNotify: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val themeColors = FuelDeskTheme.colors

  var isBusy by remember { mutableStateOf(false) }
  var pendingBundle by remember { mutableStateOf<TrialExportBundle?>(null) }
  var exportBothPendingPdf by remember { mutableStateOf(false) }

  val pdfSaveLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
      val bundle = pendingBundle
      if (uri == null || bundle == null) {
        exportBothPendingPdf = false
        pendingBundle = null
        return@rememberLauncherForActivityResult
      }
      isBusy = true
      scope.launch {
        val result = runCatching { TrialDataExportHelper.writePdfToUri(context, uri, bundle) }
        isBusy = false
        exportBothPendingPdf = false
        pendingBundle = null
        result
          .onSuccess {
            if (isPostExpiry) {
              onPostExpiryExportSucceeded()
            } else {
              onNotify("PDF report exported successfully")
              onDismiss()
            }
          }
          .onFailure { onNotify("PDF export failed: ${it.message ?: "Unknown error"}") }
      }
    }

  val excelSaveLauncher =
    rememberLauncherForActivityResult(
      ActivityResultContracts.CreateDocument(
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
      )
    ) { uri ->
      val bundle = pendingBundle
      if (uri == null || bundle == null) {
        exportBothPendingPdf = false
        pendingBundle = null
        return@rememberLauncherForActivityResult
      }
      isBusy = true
      scope.launch {
        val result = runCatching { TrialDataExportHelper.writeExcelToUri(context, uri, bundle) }
        isBusy = false
        result
          .onSuccess {
            if (exportBothPendingPdf) {
              exportBothPendingPdf = false
              pdfSaveLauncher.launch(TrialDataExportHelper.buildPdfFileName(bundle))
            } else {
              pendingBundle = null
              if (isPostExpiry) {
                onPostExpiryExportSucceeded()
              } else {
                onNotify("Excel workbook (.xlsx) exported successfully")
                onDismiss()
              }
            }
          }
          .onFailure {
            exportBothPendingPdf = false
            pendingBundle = null
            onNotify("Excel export failed: ${it.message ?: "Unknown error"}")
          }
      }
    }

  fun startExport(mode: TrialExportMode) {
    isBusy = true
    scope.launch {
      val bundleResult =
        runCatching {
          TrialDataExportHelper.loadFullExportBundle(
            repository = repository,
            activationTimestampMs = activationTimestampMs,
          )
        }
      isBusy = false
      bundleResult
        .onSuccess { bundle ->
          pendingBundle = bundle
          when (mode) {
            TrialExportMode.EXCEL -> {
              exportBothPendingPdf = false
              excelSaveLauncher.launch(TrialDataExportHelper.buildExcelFileName(bundle))
            }
            TrialExportMode.PDF -> {
              exportBothPendingPdf = false
              pdfSaveLauncher.launch(TrialDataExportHelper.buildPdfFileName(bundle))
            }
            TrialExportMode.BOTH -> {
              exportBothPendingPdf = true
              excelSaveLauncher.launch(TrialDataExportHelper.buildExcelFileName(bundle))
            }
          }
        }
        .onFailure { onNotify("Could not prepare export: ${it.message ?: "Unknown error"}") }
    }
  }

  AlertDialog(
    onDismissRequest = { if (!isBusy) onDismiss() },
    containerColor = themeColors.cardContainer,
    titleContentColor = MaterialTheme.colorScheme.onSurface,
    textContentColor = MaterialTheme.colorScheme.onSurface,
    title = {
      Text(
        text = "Export My Data",
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
      )
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text =
            if (isPostExpiry) {
              "Save your available reports and records in Excel (.xlsx) or PDF format. Trial data is automatically removed only after your export succeeds."
            } else {
              "Export your available reports and records in Excel (.xlsx) or PDF format."
            },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (isBusy) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            CircularProgressIndicator(
              modifier = Modifier.size(22.dp),
              strokeWidth = 2.5.dp,
              color = themeColors.petrolAccent,
            )
            Text("Preparing export...", style = MaterialTheme.typography.bodyMedium)
          }
        } else {
          GradientActionButton(
            text = "Export Excel (.xlsx)",
            icon = Icons.Default.TableView,
            gradientColors = listOf(themeColors.dieselCtaStart, themeColors.dieselCtaEnd),
            onClick = { startExport(TrialExportMode.EXCEL) },
            showTrailingChevron = false,
            modifier = Modifier.fillMaxWidth().testTag("trial_export_excel_button"),
          )
          GradientActionButton(
            text = "Export PDF (.pdf)",
            icon = Icons.Default.PictureAsPdf,
            gradientColors = listOf(themeColors.petrolCtaStart, themeColors.petrolCtaEnd),
            onClick = { startExport(TrialExportMode.PDF) },
            showTrailingChevron = false,
            modifier = Modifier.fillMaxWidth().testTag("trial_export_pdf_button"),
          )
          if (isPostExpiry) {
            OutlinedButton(
              onClick = { startExport(TrialExportMode.BOTH) },
              shape = RoundedCornerShape(14.dp),
              border = BorderStroke(1.dp, themeColors.cardBorder),
              modifier =
                Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("trial_export_both_button"),
            ) {
              Text("Export Both (Excel + PDF)")
            }
          }
          if (!isPostExpiry && onOpenReportsScreen != null) {
            OutlinedButton(
              onClick = {
                onDismiss()
                onOpenReportsScreen()
              },
              shape = RoundedCornerShape(14.dp),
              border = BorderStroke(1.dp, themeColors.cardBorder),
              modifier =
                Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("trial_open_reports_button"),
            ) {
              Text("Open Reports & Exports")
            }
          }
        }
      }
    },
    confirmButton = {},
    dismissButton = {
      TextButton(
        onClick = { if (!isBusy) onDismiss() },
        enabled = !isBusy,
      ) {
        Text("Cancel")
      }
    },
  )
}

private enum class TrialExportMode {
  EXCEL,
  PDF,
  BOTH,
}

internal fun formatTrialRemainingTime(remainingMs: Long): String {
  if (remainingMs <= 0L) return "0 Days, 0 Hours, 0 Minutes Remaining"
  val totalSeconds = remainingMs / 1000L
  val totalMinutes = remainingMs / 60_000L
  if (totalMinutes == 0L) {
    val secs = totalSeconds.coerceAtLeast(1L)
    val secUnit = if (secs == 1L) "Second" else "Seconds"
    return "0 Days, 0 Hours, $secs $secUnit Remaining"
  }
  val days = totalMinutes / (24L * 60L)
  val hours = (totalMinutes % (24L * 60L)) / 60L
  val minutes = totalMinutes % 60L
  val dayUnit = if (days == 1L) "Day" else "Days"
  val hourUnit = if (hours == 1L) "Hour" else "Hours"
  val minUnit = if (minutes == 1L) "Minute" else "Minutes"
  return "$days $dayUnit, $hours $hourUnit, $minutes $minUnit Remaining"
}

internal fun formatTrialDate(millis: Long, includeTime: Boolean): String {
  val pattern = if (includeTime) "d MMMM yyyy, hh:mm:ss a" else "d MMMM yyyy"
  return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(millis))
}

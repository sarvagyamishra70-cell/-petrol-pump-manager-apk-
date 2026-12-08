package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageAnalysis
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.MemberPermissions
import com.example.data.model.PetrolPump
import com.example.data.model.PetrolPumpSanitizer
import com.example.data.model.PumpQrInvitation
import com.example.data.model.PumpRole
import com.example.data.remote.PumpIdGenerator
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.FuelDeskTheme
import com.example.ui.viewmodel.JoinPumpPreview
import com.example.util.DateTimeUtils
import com.example.util.QrCodeHelper
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OwnerQrShareBottomSheet(
  pump: PetrolPump,
  activeQr: PumpQrInvitation?,
  isBusy: Boolean,
  isOnline: Boolean,
  onGenerateQr: (defaultRole: PumpRole, defaultPermissions: MemberPermissions, expiryMillis: Long) -> Unit,
  onRegenerateQr: (defaultRole: PumpRole, defaultPermissions: MemberPermissions, expiryMillis: Long) -> Unit,
  onRevokeQr: (qrId: String) -> Unit,
  onCopyPumpId: (String) -> Unit,
  onCopyJoinLink: (String) -> Unit,
  onNotify: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val themeColors = FuelDeskTheme.colors
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  var selectedRole by remember(activeQr?.qrId) {
    mutableStateOf(activeQr?.resolvedRole() ?: PumpRole.WORKER)
  }
  var selectedExpiryMs by rememberSaveable {
    mutableLongStateOf(PetrolPumpSanitizer.QR_EXPIRY_7D_MILLIS)
  }
  var pendingDownloadBitmap by remember { mutableStateOf<Bitmap?>(null) }

  val saveDocumentLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
      val bmp = pendingDownloadBitmap
      pendingDownloadBitmap = null
      if (uri != null && bmp != null) {
        scope.launch {
          val result = withContext(Dispatchers.IO) { QrCodeHelper.writeQrBitmapToUri(context, bmp, uri) }
          if (result.isSuccess) onNotify("QR code saved as PNG image.")
          else onNotify("Could not save QR PNG: ${result.exceptionOrNull()?.message ?: "Error"}")
        }
      }
    }

  val joinUri =
    remember(activeQr?.qrId, activeQr?.qrToken, pump.pumpId) {
      activeQr?.let {
        PumpIdGenerator.buildQrJoinUri(pump.pumpId, it.qrId, it.qrToken)
      }
    }
  val qrBitmap =
    remember(joinUri) {
      joinUri?.let { QrCodeHelper.generateQrBitmap(it, sizePx = 640) }
    }

  ModalBottomSheet(
    onDismissRequest = { if (!isBusy) onDismiss() },
    sheetState = sheetState,
    containerColor = themeColors.cardContainer,
    modifier = Modifier.testTag("owner_qr_share_sheet"),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "Share Petrol Pump QR Code",
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
      )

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
              text = pump.pumpName,
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = pump.pumpId,
              style =
                MaterialTheme.typography.labelLarge.copy(
                  fontWeight = FontWeight.ExtraBold,
                  fontFamily = FontFamily.Monospace,
                ),
              color = themeColors.dieselAccent,
            )
          }
          IconButton(
            onClick = { onCopyPumpId(pump.pumpId) },
            modifier = Modifier.size(48.dp).testTag("qr_sheet_copy_id_button"),
          ) {
            Icon(Icons.Default.ContentCopy, contentDescription = "Copy Petrol Pump ID")
          }
        }
      }

      Text(
        text = "Default Role for QR Requests",
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        FilterChip(
          selected = selectedRole == PumpRole.WORKER,
          onClick = { selectedRole = PumpRole.WORKER },
          label = { Text("Worker") },
          modifier = Modifier.weight(1f).testTag("qr_role_worker"),
        )
        FilterChip(
          selected = selectedRole == PumpRole.MANAGER,
          onClick = { selectedRole = PumpRole.MANAGER },
          label = { Text("Manager") },
          modifier = Modifier.weight(1f).testTag("qr_role_manager"),
        )
      }

      Text(
        text = "QR Validity Duration",
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        val options =
          listOf(
            "24h" to PetrolPumpSanitizer.QR_EXPIRY_24H_MILLIS,
            "7d" to PetrolPumpSanitizer.QR_EXPIRY_7D_MILLIS,
            "30d" to PetrolPumpSanitizer.QR_EXPIRY_30D_MILLIS,
            "90d" to PetrolPumpSanitizer.QR_EXPIRY_90D_MILLIS,
          )
        options.forEach { (label, durationMs) ->
          FilterChip(
            selected = selectedExpiryMs == durationMs,
            onClick = { selectedExpiryMs = durationMs },
            label = { Text(label) },
            modifier = Modifier.weight(1f).testTag("qr_expiry_$label"),
          )
        }
      }

      if (activeQr != null && qrBitmap != null && joinUri != null) {
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = Color.White,
          border = BorderStroke(1.dp, themeColors.cardBorder),
          modifier = Modifier.align(Alignment.CenterHorizontally),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Image(
              bitmap = qrBitmap.asImageBitmap(),
              contentDescription = "Official QR code for ${pump.pumpName}",
              modifier = Modifier.size(210.dp).testTag("owner_qr_bitmap_image"),
            )
            Text(
              text =
                "Active • ${activeQr.resolvedRole().displayName}" +
                  (activeQr.expiresAt?.toDate()?.time?.let {
                    " • Expires ${DateTimeUtils.formatDate(it)}"
                  }.orEmpty()),
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
              color = Color(0xFF0F172A),
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(
            onClick = {
              scope.launch {
                val poster =
                  withContext(Dispatchers.Default) {
                    QrCodeHelper.generateShareableQrCardBitmap(joinUri, pump.pumpName, pump.pumpId)
                  }
                if (poster == null) {
                  onNotify("Could not generate QR image.")
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                  val res =
                    withContext(Dispatchers.IO) {
                      QrCodeHelper.saveQrBitmapToMediaStore(
                        context = context,
                        bitmap = poster,
                        fileBaseName = "${pump.pumpId}_QR",
                      )
                    }
                  if (res.isSuccess) onNotify("Saved QR PNG to Pictures/PetrolPumpManager.")
                  else onNotify("Download failed: ${res.exceptionOrNull()?.message ?: "Error"}")
                } else {
                  pendingDownloadBitmap = poster
                  saveDocumentLauncher.launch("${pump.pumpId}_QR.png")
                }
              }
            },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("qr_download_button"),
            shape = RoundedCornerShape(14.dp),
          ) {
            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Save PNG")
          }

          Button(
            onClick = {
              scope.launch {
                val poster =
                  withContext(Dispatchers.Default) {
                    QrCodeHelper.generateShareableQrCardBitmap(joinUri, pump.pumpName, pump.pumpId)
                  }
                val uri =
                  poster?.let {
                    withContext(Dispatchers.IO) {
                      QrCodeHelper.createShareableQrImageUri(context, it, "${pump.pumpId}_Share")
                    }
                  }
                if (uri != null) {
                  QrCodeHelper.launchShareQrChooser(
                    context = context,
                    imageUri = uri,
                    pumpName = pump.pumpName,
                    pumpId = pump.pumpId,
                    joinUri = joinUri,
                  )
                } else {
                  onNotify("Could not prepare QR image for sharing.")
                }
              }
            },
            modifier =
              Modifier.weight(1f).heightIn(min = 48.dp).testTag("qr_share_intent_button"),
            shape = RoundedCornerShape(14.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = themeColors.petrolAccent,
                contentColor = Color.White,
              ),
          ) {
            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Share QR")
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = { onCopyJoinLink(joinUri) },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("qr_copy_link_button"),
            shape = RoundedCornerShape(12.dp),
          ) {
            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Copy Link")
          }
          OutlinedButton(
            onClick = {
              onRegenerateQr(
                selectedRole,
                MemberPermissions.defaultForRole(selectedRole),
                selectedExpiryMs,
              )
            },
            enabled = !isBusy && isOnline,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("qr_regenerate_button"),
            shape = RoundedCornerShape(12.dp),
          ) {
            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("New QR")
          }
          OutlinedButton(
            onClick = { onRevokeQr(activeQr.qrId) },
            enabled = !isBusy && isOnline,
            modifier = Modifier.weight(0.95f).heightIn(min = 48.dp).testTag("qr_revoke_button"),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.5f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonAlert),
          ) {
            Icon(Icons.Default.Block, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Revoke")
          }
        }
      } else {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = themeColors.pillFill,
          border = BorderStroke(1.dp, themeColors.cardBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Default.QrCode2,
              contentDescription = null,
              tint = themeColors.petrolAccent,
              modifier = Modifier.size(44.dp),
            )
            Text(
              text = "No Active QR Join Code",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            )
            Text(
              text =
                "Generate an official QR code for your staff to scan and request access. You still review and approve every request.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        Button(
          onClick = {
            onGenerateQr(
              selectedRole,
              MemberPermissions.defaultForRole(selectedRole),
              selectedExpiryMs,
            )
          },
          enabled = !isBusy && isOnline,
          modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("qr_generate_button"),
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
            Text("Generating...")
          } else {
            Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Generate Official QR Code")
          }
        }
      }

      Text(
        text = "Security notice: QR scans always create a pending request that requires your approval.",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QrScannerBottomSheet(
  onQrScanned: (String) -> Unit,
  onNotify: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val scope = rememberCoroutineScope()
  val focusManager = LocalFocusManager.current
  val themeColors = FuelDeskTheme.colors
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  var hasCameraPermission by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED
    )
  }
  var manualCode by rememberSaveable { mutableStateOf("") }
  val handledScan = remember { AtomicBoolean(false) }

  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      hasCameraPermission = granted
      if (!granted) {
        onNotify("Camera permission denied. You can still upload a QR image from your gallery or paste a link.")
      }
    }

  val galleryLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) {
        scope.launch {
          val decoded = withContext(Dispatchers.IO) { QrCodeHelper.decodeQrFromUri(context, uri) }
          if (!decoded.isNullOrBlank()) {
            onQrScanned(decoded)
          } else {
            onNotify("No valid QR code found in the selected image.")
          }
        }
      }
    }

  LaunchedEffect(Unit) {
    if (!hasCameraPermission) {
      permissionLauncher.launch(Manifest.permission.CAMERA)
    }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = themeColors.cardContainer,
    modifier = Modifier.testTag("qr_scanner_sheet"),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "Scan Petrol Pump QR Code",
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
      )

      if (hasCameraPermission) {
        val barcodeScanner = remember {
          val options =
            BarcodeScannerOptions.Builder()
              .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
              .build()
          BarcodeScanning.getClient(options)
        }
        val cameraController = remember {
          LifecycleCameraController(context).apply {
            setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
          }
        }
        DisposableEffect(lifecycleOwner, cameraController, barcodeScanner) {
          val mainExecutor = ContextCompat.getMainExecutor(context)
          val analyzer =
            MlKitAnalyzer(
              listOf(barcodeScanner),
              ImageAnalysis.COORDINATE_SYSTEM_VIEW_REFERENCED,
              mainExecutor,
            ) { result ->
              val barcodes = result?.getValue(barcodeScanner)
              val raw = barcodes?.firstOrNull()?.rawValue
              if (!raw.isNullOrBlank() && handledScan.compareAndSet(false, true)) {
                onQrScanned(raw)
              }
            }
          cameraController.setImageAnalysisAnalyzer(mainExecutor, analyzer)
          runCatching { cameraController.bindToLifecycle(lifecycleOwner) }
          onDispose {
            runCatching { cameraController.unbind() }
            runCatching { barcodeScanner.close() }
          }
        }

        Box(
          modifier =
            Modifier.fillMaxWidth()
              .height(240.dp)
              .clip(RoundedCornerShape(18.dp))
              .background(Color.Black),
          contentAlignment = Alignment.Center,
        ) {
          AndroidView(
            factory = { ctx ->
              PreviewView(ctx).apply {
                controller = cameraController
              }
            },
            modifier = Modifier.fillMaxSize().testTag("qr_camera_preview"),
          )
        }
      } else {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = themeColors.pillFill,
          border = BorderStroke(1.dp, themeColors.cardBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Default.CameraAlt,
              contentDescription = null,
              tint = themeColors.dieselAccent,
              modifier = Modifier.size(36.dp),
            )
            Text(
              text = "Camera Access Needed for Live Scanning",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            )
            Text(
              text = "Grant camera access or pick a saved QR screenshot from your photo gallery.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
              onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
              modifier =
                Modifier.fillMaxWidth()
                  .heightIn(min = 48.dp)
                  .testTag("qr_scanner_grant_camera_button"),
              shape = RoundedCornerShape(12.dp),
            ) {
              Text("Allow Camera")
            }
          }
        }
      }

      OutlinedButton(
        onClick = {
          galleryLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
          )
        },
        modifier =
          Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("qr_scanner_gallery_button"),
        shape = RoundedCornerShape(14.dp),
      ) {
        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text("Upload QR Image from Gallery")
      }

      HorizontalDivider(color = themeColors.divider)

      OutlinedTextField(
        value = manualCode,
        onValueChange = { manualCode = it },
        label = { Text("Or Paste QR Link / Pump ID") },
        placeholder = { Text("fueldesk://join?... or PUMP-7K9A2M4X") },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("qr_scanner_manual_input"),
      )

      Button(
        onClick = {
          val trimmed = manualCode.trim()
          if (trimmed.isBlank()) {
            onNotify("Paste a QR join link or Petrol Pump ID first.")
          } else {
            focusManager.clearFocus()
            onQrScanned(trimmed)
          }
        },
        modifier =
          Modifier.fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("qr_scanner_verify_manual_button"),
        shape = RoundedCornerShape(14.dp),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = themeColors.petrolAccent,
            contentColor = Color.White,
          ),
      ) {
        Text("Verify Code")
      }

      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JoinPumpSheet(
  initialOpenScanner: Boolean = false,
  joinPreview: JoinPumpPreview?,
  isSubmitting: Boolean,
  isOnline: Boolean,
  onLookupInput: (String) -> Unit,
  onClearPreview: () -> Unit,
  onSubmitRequest: (note: String?) -> Unit,
  onNotify: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val themeColors = FuelDeskTheme.colors
  val focusManager = LocalFocusManager.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  var pumpIdInput by rememberSaveable { mutableStateOf("") }
  var requestNote by rememberSaveable { mutableStateOf("") }
  var showScanner by rememberSaveable(initialOpenScanner) { mutableStateOf(initialOpenScanner) }

  ModalBottomSheet(
    onDismissRequest = { if (!isSubmitting) onDismiss() },
    sheetState = sheetState,
    containerColor = themeColors.cardContainer,
    modifier = Modifier.testTag("join_pump_sheet"),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "Join a Petrol Pump",
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
      )
      Text(
        text = "Scan your Owner's official QR code or enter their Petrol Pump ID to request access.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      OutlinedButton(
        onClick = { showScanner = true },
        enabled = !isSubmitting,
        modifier =
          Modifier.fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("join_open_qr_scanner_button"),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, themeColors.dieselAccent.copy(alpha = 0.55f)),
        colors =
          ButtonDefaults.outlinedButtonColors(
            containerColor = themeColors.dieselSoft,
            contentColor = themeColors.dieselAccent,
          ),
      ) {
        Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text("Scan QR Code / Gallery Image")
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedTextField(
          value = pumpIdInput,
          onValueChange = {
            pumpIdInput = it.uppercase()
            if (joinPreview != null) onClearPreview()
          },
          enabled = !isSubmitting,
          label = { Text("Petrol Pump ID") },
          placeholder = { Text("PUMP-7K9A2M4X") },
          keyboardOptions =
            KeyboardOptions(
              capitalization = KeyboardCapitalization.Characters,
              imeAction = ImeAction.Search,
            ),
          keyboardActions =
            KeyboardActions(
              onSearch = {
                focusManager.clearFocus()
                onLookupInput(pumpIdInput)
              }
            ),
          singleLine = true,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.weight(1f).testTag("join_pump_id_input"),
        )
        Button(
          onClick = {
            focusManager.clearFocus()
            onLookupInput(pumpIdInput)
          },
          enabled = !isSubmitting && isOnline && pumpIdInput.isNotBlank(),
          modifier = Modifier.heightIn(min = 52.dp).testTag("join_pump_lookup_button"),
          shape = RoundedCornerShape(12.dp),
        ) {
          Icon(Icons.Default.Search, contentDescription = "Lookup Petrol Pump")
        }
      }

      when (joinPreview) {
        JoinPumpPreview.Loading -> {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = themeColors.pillFill,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(14.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
              Text(
                text = "Verifying petrol pump details...",
                style = MaterialTheme.typography.bodySmall,
              )
            }
          }
        }
        is JoinPumpPreview.PumpIdFound -> {
          VerifiedPreviewCard(
            pumpName = joinPreview.entry.pumpName,
            pumpId = joinPreview.entry.pumpId,
            badgeText = "Found by Petrol Pump ID • Role assigned by Owner",
            note = requestNote,
            onNoteChange = { requestNote = it },
            isSubmitting = isSubmitting,
            isOnline = isOnline,
            onSubmit = { onSubmitRequest(requestNote) },
          )
        }
        is JoinPumpPreview.QrVerified -> {
          VerifiedPreviewCard(
            pumpName = joinPreview.qrInvitation.pumpName,
            pumpId = joinPreview.qrInvitation.pumpId,
            badgeText =
              "Verified QR Code • Default Role: ${joinPreview.qrInvitation.resolvedRole().displayName}",
            note = requestNote,
            onNoteChange = { requestNote = it },
            isSubmitting = isSubmitting,
            isOnline = isOnline,
            onSubmit = { onSubmitRequest(requestNote) },
          )
        }
        is JoinPumpPreview.Error -> {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = themeColors.errorSoft,
            border = BorderStroke(1.dp, themeColors.errorAccent.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth().testTag("join_preview_error"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                Icons.Default.ErrorOutline,
                contentDescription = "Lookup error",
                tint = themeColors.errorAccent,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = joinPreview.message,
                style = MaterialTheme.typography.bodySmall,
                color = themeColors.errorAccent,
              )
            }
          }
        }
        null -> Unit
      }

      Text(
        text = "Owner approval is always required before you can view or edit any station records.",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.height(16.dp))
    }
  }

  if (showScanner) {
    QrScannerBottomSheet(
      onQrScanned = { raw ->
        showScanner = false
        val parsedId = PumpIdGenerator.normalizePumpId(raw)
        if (parsedId != null) pumpIdInput = parsedId
        onLookupInput(raw)
      },
      onNotify = onNotify,
      onDismiss = { showScanner = false },
    )
  }
}

@Composable
private fun VerifiedPreviewCard(
  pumpName: String,
  pumpId: String,
  badgeText: String,
  note: String,
  onNoteChange: (String) -> Unit,
  isSubmitting: Boolean,
  isOnline: Boolean,
  onSubmit: () -> Unit,
) {
  val themeColors = FuelDeskTheme.colors
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = EmeraldSuccess.copy(alpha = 0.08f),
    border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.35f)),
    modifier = Modifier.fillMaxWidth().testTag("join_preview_verified_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          Icons.Default.CheckCircle,
          contentDescription = "Verified",
          tint = EmeraldSuccess,
          modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = pumpName,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = pumpId,
            style =
              MaterialTheme.typography.labelMedium.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
              ),
            color = themeColors.dieselAccent,
          )
        }
      }
      Text(
        text = badgeText,
        style = MaterialTheme.typography.labelMedium,
        color = EmeraldSuccess,
      )
      OutlinedTextField(
        value = note,
        onValueChange = onNoteChange,
        enabled = !isSubmitting,
        label = { Text("Note for Owner (Optional)") },
        placeholder = { Text("e.g., Day shift attendant") },
        maxLines = 2,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("join_request_note_input"),
      )
      Button(
        onClick = onSubmit,
        enabled = !isSubmitting && isOnline,
        modifier =
          Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("join_send_request_button"),
        shape = RoundedCornerShape(12.dp),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = themeColors.petrolAccent,
            contentColor = Color.White,
          ),
      ) {
        if (isSubmitting) {
          CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            color = Color.White,
            strokeWidth = 2.dp,
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text("Sending Request...")
        } else {
          Text("Send Join Request")
        }
      }
    }
  }
}

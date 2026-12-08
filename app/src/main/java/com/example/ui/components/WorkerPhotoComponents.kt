package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.RectF
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.model.EmployeeEntity
import com.example.data.model.EmployeeStatus
import com.example.ui.theme.CreditAmber
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.FuelDeskTheme
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NumericFigureStyle
import com.example.ui.theme.PetrolOrangeDeep
import com.example.util.DateTimeUtils
import com.example.util.FormatUtils
import com.example.util.WorkerPhotoUtils
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun WorkerAvatar(
  name: String,
  photoPath: String,
  size: Dp = 44.dp,
  textStyle: TextStyle = MaterialTheme.typography.titleMedium,
  modifier: Modifier = Modifier,
) {
  val themeColors = FuelDeskTheme.colors
  val context = LocalContext.current
  val photoFile = remember(photoPath) { WorkerPhotoUtils.existingPhotoFile(photoPath) }

  Box(
    modifier =
      modifier
        .size(size)
        .clip(CircleShape)
        .background(themeColors.dieselSoft),
    contentAlignment = Alignment.Center,
  ) {
    if (photoFile != null) {
      AsyncImage(
        model =
          ImageRequest.Builder(context)
            .data(photoFile)
            .crossfade(true)
            .build(),
        contentDescription = "${name.ifBlank { "Worker" }} profile photo",
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize().clip(CircleShape),
      )
    } else {
      val initial = name.trim().take(1).uppercase()
      if (initial.isNotEmpty()) {
        Text(
          text = initial,
          style = textStyle,
          color = themeColors.dieselAccent,
        )
      } else {
        Icon(
          imageVector = Icons.Default.Person,
          contentDescription = null,
          tint = themeColors.dieselAccent,
          modifier = Modifier.size(size * 0.52f),
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkerProfilePhotoPicker(
  name: String,
  photoPath: String,
  onPhotoSelected: (String) -> Unit,
  onPhotoRemoved: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  var pendingCameraUriString by rememberSaveable { mutableStateOf<String?>(null) }
  var pendingCameraFilePath by rememberSaveable { mutableStateOf<String?>(null) }
  var pendingCropUriString by rememberSaveable { mutableStateOf<String?>(null) }
  var lastTempCroppedPath by rememberSaveable { mutableStateOf<String?>(null) }
  var showSourceChooser by remember { mutableStateOf(false) }
  var statusMessage by remember { mutableStateOf<String?>(null) }

  fun handlePickedGalleryUri(uri: Uri?) {
    if (uri != null) {
      statusMessage = null
      pendingCropUriString = uri.toString()
    }
  }

  val galleryLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      handlePickedGalleryUri(uri)
    }

  val getContentLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
      handlePickedGalleryUri(uri)
    }

  val takePictureLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
      val capturedUriString = pendingCameraUriString
      val capturedFilePath = pendingCameraFilePath
      if (success && capturedUriString != null) {
        statusMessage = null
        pendingCropUriString = capturedUriString
      } else {
        capturedFilePath?.let { path -> runCatching { File(path).delete() } }
        pendingCameraUriString = null
        pendingCameraFilePath = null
      }
    }

  fun launchCameraCapture() {
    runCatching {
        val (uri, file) = WorkerPhotoUtils.createTempCameraPhotoUri(context)
        pendingCameraUriString = uri.toString()
        pendingCameraFilePath = file.absolutePath
        takePictureLauncher.launch(uri)
      }
      .onFailure {
        statusMessage = "Unable to open camera on this device."
      }
  }

  val cameraPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) {
        launchCameraCapture()
      } else {
        statusMessage = "Camera permission denied. You can pick a photo from Gallery."
      }
    }

  fun requestCameraOrLaunch() {
    val granted =
      ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED
    if (granted) {
      launchCameraCapture()
    } else {
      cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }
  }

  fun launchGalleryPicker() {
    runCatching {
        galleryLauncher.launch(
          PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
      }
      .onFailure {
        runCatching { getContentLauncher.launch("image/*") }
          .onFailure { statusMessage = "Unable to open gallery on this device." }
      }
  }

  val hasPhoto = remember(photoPath) { WorkerPhotoUtils.existingPhotoFile(photoPath) != null }

  BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
    val avatarSize = if (maxWidth < 310.dp) 76.dp else 88.dp

    Column(
      modifier = Modifier.fillMaxWidth(),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier =
          Modifier.size(avatarSize + 6.dp)
            .clip(CircleShape)
            .clickable { showSourceChooser = true }
            .testTag("worker_photo_preview"),
        contentAlignment = Alignment.Center,
      ) {
        WorkerAvatar(
          name = name,
          photoPath = photoPath,
          size = avatarSize,
          textStyle = MaterialTheme.typography.headlineMedium,
          modifier =
            Modifier.border(
              width = 2.dp,
              color =
                if (hasPhoto) PetrolOrangeDeep.copy(alpha = 0.65f)
                else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
              shape = CircleShape,
            ),
        )

        Surface(
          modifier = Modifier.align(Alignment.BottomEnd).size(28.dp),
          shape = CircleShape,
          color = PetrolOrangeDeep,
          shadowElevation = 2.dp,
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = if (hasPhoto) Icons.Default.Edit else Icons.Default.AddAPhoto,
              contentDescription = if (hasPhoto) "Change worker photo" else "Add worker photo",
              tint = Color.White,
              modifier = Modifier.size(15.dp),
            )
          }
        }
      }

      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        if (!hasPhoto) {
          OutlinedButton(
            onClick = { requestCameraOrLaunch() },
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            modifier = Modifier.heightIn(min = 44.dp).testTag("worker_photo_camera_button"),
          ) {
            Icon(
              imageVector = Icons.Default.CameraAlt,
              contentDescription = null,
              modifier = Modifier.size(17.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Camera", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }

          OutlinedButton(
            onClick = { launchGalleryPicker() },
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            modifier = Modifier.heightIn(min = 44.dp).testTag("worker_photo_gallery_button"),
          ) {
            Icon(
              imageVector = Icons.Default.PhotoLibrary,
              contentDescription = null,
              modifier = Modifier.size(17.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Gallery", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        } else {
          OutlinedButton(
            onClick = { showSourceChooser = true },
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            modifier = Modifier.heightIn(min = 44.dp).testTag("worker_photo_change_button"),
          ) {
            Icon(
              imageVector = Icons.Default.Edit,
              contentDescription = null,
              modifier = Modifier.size(17.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Change", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }

          OutlinedButton(
            onClick = {
              statusMessage = null
              lastTempCroppedPath?.let { WorkerPhotoUtils.deleteCachedTempPath(context, it) }
              lastTempCroppedPath = null
              onPhotoRemoved()
            },
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.5f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonAlert),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            modifier = Modifier.heightIn(min = 44.dp).testTag("worker_photo_remove_button"),
          ) {
            Icon(
              imageVector = Icons.Default.DeleteOutline,
              contentDescription = null,
              modifier = Modifier.size(17.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Remove", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
      }

      if (statusMessage != null) {
        Text(
          text = statusMessage!!,
          style = MaterialTheme.typography.bodySmall,
          color = CrimsonAlert,
          textAlign = TextAlign.Center,
        )
      }
    }
  }

  if (showSourceChooser) {
    AlertDialog(
      onDismissRequest = { showSourceChooser = false },
      containerColor = FuelDeskTheme.colors.cardContainer,
      title = {
        Text(
          text = if (hasPhoto) "Change Profile Photo" else "Add Profile Photo",
          style = MaterialTheme.typography.titleLarge,
        )
      },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = {
              showSourceChooser = false
              requestCameraOrLaunch()
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            shape = RoundedCornerShape(12.dp),
          ) {
            Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Take Photo with Camera", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
          OutlinedButton(
            onClick = {
              showSourceChooser = false
              launchGalleryPicker()
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            shape = RoundedCornerShape(12.dp),
          ) {
            Icon(
              Icons.Default.PhotoLibrary,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Choose from Gallery", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
          if (hasPhoto) {
            OutlinedButton(
              onClick = {
                showSourceChooser = false
                statusMessage = null
                lastTempCroppedPath?.let { WorkerPhotoUtils.deleteCachedTempPath(context, it) }
                lastTempCroppedPath = null
                onPhotoRemoved()
              },
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
              shape = RoundedCornerShape(12.dp),
              border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.5f)),
              colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonAlert),
            ) {
              Icon(
                Icons.Default.DeleteOutline,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text("Remove Photo", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
        }
      },
      confirmButton = {},
      dismissButton = {
        TextButton(onClick = { showSourceChooser = false }) { Text("Cancel") }
      },
    )
  }

  val cropUri = remember(pendingCropUriString) { pendingCropUriString?.let(Uri::parse) }
  if (cropUri != null) {
    ImageCropDialog(
      imageUri = cropUri,
      onCropped = { croppedPath ->
        pendingCameraFilePath?.let { path -> runCatching { File(path).delete() } }
        pendingCameraFilePath = null
        pendingCameraUriString = null
        pendingCropUriString = null
        lastTempCroppedPath?.let { prev ->
          if (prev != croppedPath) WorkerPhotoUtils.deleteCachedTempPath(context, prev)
        }
        lastTempCroppedPath = croppedPath
        onPhotoSelected(croppedPath)
      },
      onDismiss = {
        pendingCameraFilePath?.let { path -> runCatching { File(path).delete() } }
        pendingCameraFilePath = null
        pendingCameraUriString = null
        pendingCropUriString = null
      },
    )
  }
}

@Composable
fun ImageCropDialog(
  imageUri: Uri,
  onCropped: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val density = LocalDensity.current

  var loadedBitmap by remember(imageUri) { mutableStateOf<Bitmap?>(null) }
  var isLoading by remember(imageUri) { mutableStateOf(true) }
  var loadError by remember(imageUri) { mutableStateOf<String?>(null) }
  var isSaving by remember { mutableStateOf(false) }

  var scale by remember(imageUri) { mutableFloatStateOf(1f) }
  var offset by remember(imageUri) { mutableStateOf(Offset.Zero) }
  var measuredCropBoxPx by remember(imageUri) { mutableFloatStateOf(0f) }

  LaunchedEffect(imageUri) {
    isLoading = true
    loadError = null
    val bmp =
      withContext(Dispatchers.IO) {
        WorkerPhotoUtils.loadOrientedSampledBitmap(context, imageUri)
      }
    loadedBitmap = bmp
    isLoading = false
    if (bmp == null) {
      loadError = "Could not load selected image."
    }
  }

  Dialog(
    onDismissRequest = { if (!isSaving) onDismiss() },
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
      color = NavyDeep,
      contentColor = Color.White,
    ) {
      Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // Header bar
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Adjust & Crop Photo",
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          IconButton(
            onClick = { if (!isSaving) onDismiss() },
            modifier = Modifier.size(48.dp),
          ) {
            Icon(
              imageVector = Icons.Default.Close,
              contentDescription = "Cancel Crop",
              tint = Color.White,
            )
          }
        }

        // Responsive Crop Viewport
        BoxWithConstraints(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          contentAlignment = Alignment.Center,
        ) {
          val cropBoxDp = minOf(maxWidth, maxHeight).coerceIn(180.dp, 420.dp)
          val cropBoxPx = with(density) { cropBoxDp.toPx() }

          val bitmap = loadedBitmap
          when {
            isLoading -> {
              CircularProgressIndicator(color = Color.White)
            }
            loadError != null || bitmap == null -> {
              Text(
                text = loadError ?: "Unable to preview image",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.85f),
                textAlign = TextAlign.Center,
              )
            }
            else -> {
              val bmpW = bitmap.width.toFloat().coerceAtLeast(1f)
              val bmpH = bitmap.height.toFloat().coerceAtLeast(1f)
              val baseScale = max(cropBoxPx / bmpW, cropBoxPx / bmpH)
              val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }

              fun clampOffset(raw: Offset, targetScale: Float): Offset {
                val totalScale = baseScale * targetScale
                val displayedW = bmpW * totalScale
                val displayedH = bmpH * totalScale
                val maxOffsetX = max(0f, (displayedW - cropBoxPx) / 2f)
                val maxOffsetY = max(0f, (displayedH - cropBoxPx) / 2f)
                return Offset(
                  x = raw.x.coerceIn(-maxOffsetX, maxOffsetX),
                  y = raw.y.coerceIn(-maxOffsetY, maxOffsetY),
                )
              }

              Box(
                modifier =
                  Modifier.size(cropBoxDp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black)
                    .clipToBounds()
                    .pointerInput(bitmap, cropBoxPx) {
                      detectTransformGestures { _, pan, zoom, _ ->
                        val newScale = (scale * zoom).coerceIn(1f, 4f)
                        scale = newScale
                        offset = clampOffset(offset + pan, newScale)
                      }
                    }
                    .pointerInput(bitmap, cropBoxPx) {
                      detectTapGestures(
                        onDoubleTap = {
                          if (scale > 1.2f) {
                            scale = 1f
                            offset = Offset.Zero
                          } else {
                            scale = 2f
                            offset = clampOffset(offset, 2f)
                          }
                        }
                      )
                    }
              ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                  if (size.width <= 0f || size.height <= 0f) return@Canvas
                  val totalScale = baseScale * scale
                  val displayedW = bmpW * totalScale
                  val displayedH = bmpH * totalScale
                  val dstLeft = (size.width - displayedW) / 2f + offset.x
                  val dstTop = (size.height - displayedH) / 2f + offset.y

                  drawImage(
                    image = imageBitmap,
                    dstOffset = IntOffset(dstLeft.roundToInt(), dstTop.roundToInt()),
                    dstSize = IntSize(displayedW.roundToInt().coerceAtLeast(1), displayedH.roundToInt().coerceAtLeast(1)),
                  )

                  val radius = minOf(size.width, size.height) / 2f
                  val scrimPath =
                    Path().apply {
                      fillType = PathFillType.EvenOdd
                      addRect(Rect(0f, 0f, size.width, size.height))
                      addOval(
                        Rect(
                          center = Offset(size.width / 2f, size.height / 2f),
                          radius = radius,
                        )
                      )
                    }
                  drawPath(path = scrimPath, color = Color.Black.copy(alpha = 0.56f))

                  drawCircle(
                    color = Color.White.copy(alpha = 0.92f),
                    radius = radius - 1.dp.toPx(),
                    center = Offset(size.width / 2f, size.height / 2f),
                    style = Stroke(width = 2.dp.toPx()),
                  )
                }
              }

              // Keep latest cropBoxPx and offset bounds in sync
              LaunchedEffect(cropBoxPx, scale) {
                measuredCropBoxPx = cropBoxPx
                offset = clampOffset(offset, scale)
              }
            }
          }
        }

        // Zoom Slider + Action Controls
        if (loadedBitmap != null && !isLoading) {
          val bitmap = loadedBitmap!!
          Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
              Text(
                text = "Drag to move • Pinch or slide to zoom",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.78f),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
              )

              fun applyZoom(targetScale: Float) {
                val clampedScale = targetScale.coerceIn(1f, 4f)
                scale = clampedScale
                val boxPx = measuredCropBoxPx
                if (boxPx > 0f) {
                  val bmpW = bitmap.width.toFloat().coerceAtLeast(1f)
                  val bmpH = bitmap.height.toFloat().coerceAtLeast(1f)
                  val baseScale = max(boxPx / bmpW, boxPx / bmpH)
                  val totalScale = baseScale * clampedScale
                  val maxOffsetX = max(0f, (bmpW * totalScale - boxPx) / 2f)
                  val maxOffsetY = max(0f, (bmpH * totalScale - boxPx) / 2f)
                  offset =
                    Offset(
                      x = offset.x.coerceIn(-maxOffsetX, maxOffsetX),
                      y = offset.y.coerceIn(-maxOffsetY, maxOffsetY),
                    )
                }
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                IconButton(
                  onClick = { applyZoom(scale - 0.25f) },
                  modifier = Modifier.size(44.dp),
                ) {
                  Icon(Icons.Default.ZoomOut, contentDescription = "Zoom out", tint = Color.White)
                }
                Slider(
                  value = scale,
                  onValueChange = { applyZoom(it) },
                  valueRange = 1f..4f,
                  modifier = Modifier.weight(1f),
                  colors =
                    SliderDefaults.colors(
                      thumbColor = PetrolOrangeDeep,
                      activeTrackColor = PetrolOrangeDeep,
                      inactiveTrackColor = Color.White.copy(alpha = 0.3f),
                    ),
                )
                IconButton(
                  onClick = { applyZoom(scale + 0.25f) },
                  modifier = Modifier.size(44.dp),
                ) {
                  Icon(Icons.Default.ZoomIn, contentDescription = "Zoom in", tint = Color.White)
                }
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                OutlinedButton(
                  onClick = { if (!isSaving) onDismiss() },
                  enabled = !isSaving,
                  border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                  colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                  shape = RoundedCornerShape(14.dp),
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) {
                  Text("Cancel", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                Button(
                  onClick = {
                    if (isSaving) return@Button
                    isSaving = true
                    scope.launch {
                      val cropBoxPx =
                        if (measuredCropBoxPx > 0f) measuredCropBoxPx
                        else with(density) { 280.dp.toPx() }
                      val bmpW = bitmap.width.toFloat().coerceAtLeast(1f)
                      val bmpH = bitmap.height.toFloat().coerceAtLeast(1f)
                      val baseScale = max(cropBoxPx / bmpW, cropBoxPx / bmpH)
                      val totalScale = baseScale * scale
                      val maxOffsetX = max(0f, (bmpW * totalScale - cropBoxPx) / 2f)
                      val maxOffsetY = max(0f, (bmpH * totalScale - cropBoxPx) / 2f)
                      val clampedX = offset.x.coerceIn(-maxOffsetX, maxOffsetX)
                      val clampedY = offset.y.coerceIn(-maxOffsetY, maxOffsetY)

                      val left =
                        (bmpW / 2f + (-cropBoxPx / 2f - clampedX) / totalScale).coerceIn(0f, bmpW)
                      val top =
                        (bmpH / 2f + (-cropBoxPx / 2f - clampedY) / totalScale).coerceIn(0f, bmpH)
                      val cropSize = (cropBoxPx / totalScale).coerceAtLeast(1f)
                      val cropRect =
                        RectF(
                          left,
                          top,
                          (left + cropSize).coerceAtMost(bmpW),
                          (top + cropSize).coerceAtMost(bmpH),
                        )

                      val savedPath =
                        withContext(Dispatchers.IO) {
                          WorkerPhotoUtils.saveCroppedSquareBitmapToCache(
                            context = context,
                            source = bitmap,
                            cropRect = cropRect,
                          )
                        }
                      isSaving = false
                      if (savedPath != null) {
                        onCropped(savedPath)
                      } else {
                        loadError = "Failed to save cropped photo."
                      }
                    }
                  },
                  enabled = !isSaving,
                  shape = RoundedCornerShape(14.dp),
                  colors = ButtonDefaults.buttonColors(containerColor = PetrolOrangeDeep),
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("confirm_crop_button"),
                ) {
                  if (isSaving) {
                    CircularProgressIndicator(
                      modifier = Modifier.size(18.dp),
                      color = Color.White,
                      strokeWidth = 2.dp,
                    )
                  } else {
                    Icon(
                      imageVector = Icons.Default.Check,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Use Photo", maxLines = 1, overflow = TextOverflow.Ellipsis)
                  }
                }
              }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkerDetailsDialog(
  employee: EmployeeEntity,
  currencySymbol: String,
  onCall: (() -> Unit)?,
  onEdit: () -> Unit,
  onDismiss: () -> Unit,
) {
  val statusColor =
    when (employee.status) {
      EmployeeStatus.ACTIVE -> EmeraldSuccess
      EmployeeStatus.ON_LEAVE -> CreditAmber
      EmployeeStatus.INACTIVE -> CrimsonAlert
    }

  val themeColors = FuelDeskTheme.colors
  Dialog(onDismissRequest = onDismiss) {
    Surface(
      modifier = Modifier.fillMaxWidth().widthIn(max = 460.dp),
      shape = RoundedCornerShape(24.dp),
      color = themeColors.cardContainer,
      border = BorderStroke(1.dp, themeColors.cardBorder),
      tonalElevation = 4.dp,
    ) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        WorkerAvatar(
          name = employee.name,
          photoPath = employee.photoPath,
          size = 96.dp,
          textStyle = MaterialTheme.typography.headlineLarge,
          modifier =
            Modifier.border(
              width = 2.dp,
              color = PetrolOrangeDeep.copy(alpha = 0.5f),
              shape = CircleShape,
            ),
        )

        Text(
          text = employee.name,
          style = MaterialTheme.typography.titleLarge,
          textAlign = TextAlign.Center,
        )

        Surface(color = statusColor.copy(alpha = 0.14f), shape = RoundedCornerShape(8.dp)) {
          Text(
            text = employee.status.displayName,
            style = MaterialTheme.typography.labelMedium,
            color = statusColor,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          WorkerDetailRow(label = "Role", value = employee.role)
          WorkerDetailRow(
            label = "Salary",
            value =
              "${FormatUtils.formatCurrency(employee.salaryAmount, currencySymbol)} / ${employee.salaryCycle}",
          )
          if (employee.phone.isNotBlank()) {
            WorkerDetailRow(label = "Phone", value = employee.phone)
          }
          WorkerDetailRow(
            label = "Added",
            value = DateTimeUtils.formatDate(employee.joinedDateMillis),
          )
        }

        Spacer(modifier = Modifier.height(4.dp))

        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (onCall != null) {
            OutlinedButton(
              onClick = onCall,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.heightIn(min = 48.dp),
            ) {
              Icon(
                Icons.Default.Call,
                contentDescription = null,
                tint = EmeraldSuccess,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text("Call", maxLines = 1)
            }
          }

          OutlinedButton(
            onClick = onEdit,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.heightIn(min = 48.dp).testTag("worker_details_edit_button"),
          ) {
            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Edit", maxLines = 1)
          }

          Button(
            onClick = onDismiss,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = PetrolOrangeDeep),
            modifier = Modifier.heightIn(min = 48.dp),
          ) {
            Text("Close", maxLines = 1)
          }
        }
      }
    }
  }
}

@Composable
private fun WorkerDetailRow(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.Top,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(end = 12.dp),
    )
    Text(
      text = value,
      style = MaterialTheme.typography.titleSmall.merge(NumericFigureStyle),
      textAlign = TextAlign.End,
      modifier = Modifier.weight(1f),
    )
  }
}

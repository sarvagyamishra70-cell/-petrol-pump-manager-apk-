package com.example.util

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.RectF
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.max
import kotlin.math.roundToInt

object WorkerPhotoUtils {
  private const val TAG = "WorkerPhotoUtils"
  private const val CAMERA_CACHE_DIR = "camera_photos"
  private const val WORKER_PHOTOS_DIR = "worker_photos"
  private const val MAX_DECODE_DIMENSION_PX = 1440
  private const val OUTPUT_AVATAR_SIZE_PX = 512

  private const val CACHE_TTL_MS = 2 * 60 * 60 * 1000L

  fun createTempCameraPhotoUri(context: Context): Pair<Uri, File> {
    cleanupStaleCameraCache(context)
    val dir = File(context.cacheDir, CAMERA_CACHE_DIR).apply { mkdirs() }
    val file = File(dir, "cam_${UUID.randomUUID()}.jpg")
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    return uri to file
  }

  fun cleanupStaleCameraCache(context: Context) {
    val dir = File(context.cacheDir, CAMERA_CACHE_DIR)
    if (!dir.exists() || !dir.isDirectory) return
    val cutoff = System.currentTimeMillis() - CACHE_TTL_MS
    dir.listFiles()?.forEach { file ->
      if (file.isFile && file.lastModified() < cutoff) {
        runCatching { file.delete() }
      }
    }
  }

  fun deleteCachedTempPath(context: Context, path: String?) {
    if (path.isNullOrBlank()) return
    deleteCachedTempFile(context, File(path))
  }

  fun existingPhotoFile(photoPath: String): File? {
    if (photoPath.isBlank()) return null
    val file = File(photoPath)
    return if (file.exists() && file.isFile && file.length() > 0L) file else null
  }

  fun loadOrientedSampledBitmap(
    context: Context,
    uri: Uri,
    maxDimensionPx: Int = MAX_DECODE_DIMENSION_PX,
  ): Bitmap? {
    val resolver = context.contentResolver

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      val direct =
        try {
          decodeWithImageDecoder(
            source = ImageDecoder.createSource(resolver, uri),
            maxDimensionPx = maxDimensionPx,
          )
        } catch (ce: CancellationException) {
          throw ce
        } catch (t: Throwable) {
          Log.d(TAG, "Direct ImageDecoder decode failed for $uri, falling back to staged file", t)
          null
        }
      if (direct != null) {
        return ensureSoftwareBitmap(direct)
      }
    }

    val staged = stageUriToTempFile(context, uri)
    if (staged == null) {
      Log.w(TAG, "Could not open or stage image stream for $uri")
      return null
    }
    val (stagedFile, deleteStagedOnFinish) = staged

    return try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val decodedByImageDecoder =
          try {
            decodeWithImageDecoder(
              source = ImageDecoder.createSource(stagedFile),
              maxDimensionPx = maxDimensionPx,
            )
          } catch (ce: CancellationException) {
            throw ce
          } catch (t: Throwable) {
            Log.d(TAG, "Staged ImageDecoder decode failed for $uri, falling back to BitmapFactory", t)
            null
          }
        if (decodedByImageDecoder != null) {
          return ensureSoftwareBitmap(decodedByImageDecoder)
        }
      }

      decodeFileWithBitmapFactoryAndExif(stagedFile, maxDimensionPx)
        ?.let { ensureSoftwareBitmap(it) }
    } finally {
      if (deleteStagedOnFinish) {
        runCatching { stagedFile.delete() }
      }
    }
  }

  @RequiresApi(Build.VERSION_CODES.P)
  private fun decodeWithImageDecoder(
    source: ImageDecoder.Source,
    maxDimensionPx: Int,
  ): Bitmap {
    return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
      decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
      val width = info.size.width
      val height = info.size.height
      if (width > 0 && height > 0 && max(width, height) > maxDimensionPx) {
        val ratio = maxDimensionPx.toFloat() / max(width, height).toFloat()
        decoder.setTargetSize(
          (width * ratio).roundToInt().coerceAtLeast(1),
          (height * ratio).roundToInt().coerceAtLeast(1),
        )
      }
    }
  }

  private fun decodeFileWithBitmapFactoryAndExif(
    file: File,
    maxDimensionPx: Int,
  ): Bitmap? {
    val boundsOptions =
      BitmapFactory.Options().apply {
        inJustDecodeBounds = true
      }
    BitmapFactory.decodeFile(file.absolutePath, boundsOptions)
    if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) return null

    val sampleSize =
      calculateInSampleSize(boundsOptions.outWidth, boundsOptions.outHeight, maxDimensionPx)
    val decodeOptions =
      BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
      }
    val decoded = BitmapFactory.decodeFile(file.absolutePath, decodeOptions) ?: return null

    val orientation =
      runCatching {
          ExifInterface(file.absolutePath).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL,
          )
        }
        .getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    return applyExifOrientation(decoded, orientation)
  }

  private fun stageUriToTempFile(context: Context, uri: Uri): Pair<File, Boolean>? {
    if (uri.scheme.equals(ContentResolver.SCHEME_FILE, ignoreCase = true)) {
      val path = uri.path
      if (!path.isNullOrBlank()) {
        val localFile = File(path)
        if (localFile.exists() && localFile.isFile && localFile.canRead() && localFile.length() > 0L) {
          return localFile to false
        }
      }
    }

    val resolver = context.contentResolver
    val dir = File(context.cacheDir, CAMERA_CACHE_DIR).apply { mkdirs() }
    val tempFile = File(dir, "src_${UUID.randomUUID()}.tmp")

    try {
      resolver.openInputStream(uri)?.use { stream ->
        if (copyStreamToFile(stream, tempFile)) return tempFile to true
      }
    } catch (ce: CancellationException) {
      throw ce
    } catch (t: Throwable) {
      Log.d(TAG, "openInputStream failed for $uri", t)
    }

    try {
      resolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
        afd.createInputStream()?.use { stream ->
          if (copyStreamToFile(stream, tempFile)) return tempFile to true
        }
      }
    } catch (ce: CancellationException) {
      throw ce
    } catch (t: Throwable) {
      Log.d(TAG, "openAssetFileDescriptor failed for $uri", t)
    }

    try {
      resolver.openTypedAssetFileDescriptor(uri, "image/*", null)?.use { afd ->
        afd.createInputStream()?.use { stream ->
          if (copyStreamToFile(stream, tempFile)) return tempFile to true
        }
      }
    } catch (ce: CancellationException) {
      throw ce
    } catch (t: Throwable) {
      Log.d(TAG, "openTypedAssetFileDescriptor failed for $uri", t)
    }

    try {
      resolver.openFileDescriptor(uri, "r")?.use { pfd ->
        ParcelFileDescriptor.AutoCloseInputStream(pfd).use { stream ->
          if (copyStreamToFile(stream, tempFile)) return tempFile to true
        }
      }
    } catch (ce: CancellationException) {
      throw ce
    } catch (t: Throwable) {
      Log.d(TAG, "openFileDescriptor failed for $uri", t)
    }

    runCatching { tempFile.delete() }
    return null
  }

  private fun copyStreamToFile(input: InputStream, outFile: File): Boolean {
    return try {
      FileOutputStream(outFile).use { output ->
        input.copyTo(output, bufferSize = 16 * 1024)
        output.flush()
      }
      outFile.exists() && outFile.length() > 0L
    } catch (ce: CancellationException) {
      throw ce
    } catch (_: Throwable) {
      runCatching { outFile.delete() }
      false
    }
  }

  private fun ensureSoftwareBitmap(bitmap: Bitmap): Bitmap {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
      bitmap.config == Bitmap.Config.HARDWARE
    ) {
      val copy = bitmap.copy(Bitmap.Config.ARGB_8888, false)
      if (copy != null) {
        bitmap.recycle()
        return copy
      }
    }
    return bitmap
  }

  fun saveCroppedSquareBitmapToCache(
    context: Context,
    source: Bitmap,
    cropRect: RectF,
    outputSizePx: Int = OUTPUT_AVATAR_SIZE_PX,
  ): String? {
    if (source.isRecycled || source.width <= 0 || source.height <= 0) return null
    val left = cropRect.left.roundToInt().coerceIn(0, (source.width - 1).coerceAtLeast(0))
    val top = cropRect.top.roundToInt().coerceIn(0, (source.height - 1).coerceAtLeast(0))
    val maxW = (source.width - left).coerceAtLeast(1)
    val maxH = (source.height - top).coerceAtLeast(1)
    val rawSize = minOf(cropRect.width().roundToInt(), cropRect.height().roundToInt())
    val cropSize = rawSize.coerceIn(1, minOf(maxW, maxH))

    var cropped: Bitmap? = null
    var scaled: Bitmap? = null
    return try {
      cropped = Bitmap.createBitmap(source, left, top, cropSize, cropSize)
      scaled =
        if (cropped.width != outputSizePx || cropped.height != outputSizePx) {
          Bitmap.createScaledBitmap(cropped, outputSizePx, outputSizePx, true)
        } else {
          cropped
        }
      if (cropped !== scaled && cropped !== source && !cropped.isRecycled) {
        cropped.recycle()
      }

      cleanupStaleCameraCache(context)
      val dir = File(context.cacheDir, CAMERA_CACHE_DIR).apply { mkdirs() }
      val outFile = File(dir, "cropped_${UUID.randomUUID()}.jpg")
      FileOutputStream(outFile).use { fos ->
        scaled.compress(Bitmap.CompressFormat.JPEG, 90, fos)
      }
      outFile.absolutePath
    } catch (_: OutOfMemoryError) {
      Log.w(TAG, "OutOfMemoryError while cropping worker photo")
      null
    } catch (_: Exception) {
      null
    } finally {
      if (scaled != null && scaled !== source && !scaled.isRecycled) {
        scaled.recycle()
      }
      if (cropped != null && cropped !== scaled && cropped !== source && !cropped.isRecycled) {
        cropped.recycle()
      }
    }
  }

  fun persistWorkerPhoto(
    context: Context,
    selectedPath: String,
    previousSavedPath: String,
  ): String {
    val workerDir = File(context.filesDir, WORKER_PHOTOS_DIR).apply { mkdirs() }

    if (selectedPath.isBlank()) {
      deleteManagedPhoto(workerDir, previousSavedPath)
      return ""
    }

    if (selectedPath == previousSavedPath && existingPhotoFile(selectedPath) != null) {
      return selectedPath
    }

    val sourceFile = File(selectedPath)
    if (!sourceFile.exists() || !sourceFile.isFile) {
      return if (existingPhotoFile(previousSavedPath) != null) previousSavedPath else ""
    }

    val alreadyManaged =
      runCatching { sourceFile.canonicalPath.startsWith(workerDir.canonicalPath) }.getOrDefault(false)
    if (alreadyManaged) {
      if (previousSavedPath.isNotBlank() && previousSavedPath != selectedPath) {
        deleteManagedPhoto(workerDir, previousSavedPath)
      }
      return sourceFile.absolutePath
    }

    val targetFile =
      File(workerDir, "worker_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.jpg")
    return try {
      sourceFile.copyTo(targetFile, overwrite = true)
      if (previousSavedPath.isNotBlank() && previousSavedPath != targetFile.absolutePath) {
        deleteManagedPhoto(workerDir, previousSavedPath)
      }
      deleteCachedTempFile(context, sourceFile)
      targetFile.absolutePath
    } catch (_: Exception) {
      ""
    }
  }

  fun deleteWorkerPhotoFile(context: Context, photoPath: String) {
    if (photoPath.isBlank()) return
    val workerDir = File(context.filesDir, WORKER_PHOTOS_DIR)
    deleteManagedPhoto(workerDir, photoPath)
  }

  fun clearAllWorkerPhotos(context: Context) {
    runCatching {
      File(context.filesDir, WORKER_PHOTOS_DIR).deleteRecursively()
      File(context.cacheDir, CAMERA_CACHE_DIR).deleteRecursively()
    }
  }

  private fun deleteManagedPhoto(workerDir: File, path: String) {
    if (path.isBlank()) return
    runCatching {
      val file = File(path)
      if (file.exists() && file.canonicalPath.startsWith(workerDir.canonicalPath)) {
        file.delete()
      }
    }
  }

  private fun deleteCachedTempFile(context: Context, file: File) {
    runCatching {
      val cacheRoot = File(context.cacheDir, CAMERA_CACHE_DIR)
      if (file.exists() && file.canonicalPath.startsWith(cacheRoot.canonicalPath)) {
        file.delete()
      }
    }
  }

  private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
    var inSampleSize = 1
    var longest = max(width, height)
    while (longest / 2 >= maxDim) {
      longest /= 2
      inSampleSize *= 2
    }
    return inSampleSize.coerceAtLeast(1)
  }

  private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
    val matrix = Matrix()
    when (orientation) {
      ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
      ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
      ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
      ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
      ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
      ExifInterface.ORIENTATION_TRANSPOSE -> {
        matrix.postRotate(90f)
        matrix.postScale(-1f, 1f)
      }
      ExifInterface.ORIENTATION_TRANSVERSE -> {
        matrix.postRotate(270f)
        matrix.postScale(-1f, 1f)
      }
      else -> return bitmap
    }
    return try {
      val transformed = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
      if (transformed !== bitmap) bitmap.recycle()
      transformed
    } catch (_: Exception) {
      bitmap
    }
  }
}

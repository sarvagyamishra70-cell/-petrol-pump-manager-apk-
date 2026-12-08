package com.example.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.File
import java.io.FileOutputStream

object QrCodeHelper {

  fun generateQrBitmap(content: String, sizePx: Int = 720): Bitmap? {
    if (content.isBlank() || sizePx <= 0) return null
    return runCatching {
      val hints =
        mapOf(
          EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
          EncodeHintType.MARGIN to 2,
          EncodeHintType.CHARACTER_SET to "UTF-8",
        )
      val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
      val width = matrix.width
      val height = matrix.height
      val pixels = IntArray(width * height)
      for (y in 0 until height) {
        val offset = y * width
        for (x in 0 until width) {
          pixels[offset + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
        }
      }
      Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
        setPixels(pixels, 0, width, 0, 0, width, height)
      }
    }.getOrNull()
  }

  fun generateShareableQrCardBitmap(
    content: String,
    pumpName: String,
    pumpId: String,
  ): Bitmap? {
    val qrBitmap = generateQrBitmap(content, sizePx = 680) ?: return null
    val cardWidth = 840
    val cardHeight = 1020
    val card = Bitmap.createBitmap(cardWidth, cardHeight, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(card)
    canvas.drawColor(Color.WHITE)

    val titlePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0F172A")
        textSize = 40f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
      }
    val subtitlePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0D9488")
        textSize = 30f
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
      }
    val footerPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#475569")
        textSize = 24f
        textAlign = Paint.Align.CENTER
      }

    val safeName = pumpName.trim().ifEmpty { "Petrol Pump" }.take(34)
    canvas.drawText(safeName, cardWidth / 2f, 76f, titlePaint)
    canvas.drawText(pumpId, cardWidth / 2f, 124f, subtitlePaint)

    val qrLeft = (cardWidth - qrBitmap.width) / 2f
    val qrTop = 164f
    canvas.drawBitmap(qrBitmap, qrLeft, qrTop, null)

    canvas.drawText(
      "Scan in Petrol Pump Manager to request access",
      cardWidth / 2f,
      qrTop + qrBitmap.height + 64f,
      footerPaint,
    )
    canvas.drawText(
      "Owner approval required before access is granted",
      cardWidth / 2f,
      qrTop + qrBitmap.height + 102f,
      footerPaint,
    )
    return card
  }

  fun decodeQrFromBitmap(bitmap: Bitmap): String? {
    val scaled = downscaleIfNeeded(bitmap, maxDimension = 1600)
    val width = scaled.width
    val height = scaled.height
    if (width <= 0 || height <= 0) return null
    val pixels = IntArray(width * height)
    scaled.getPixels(pixels, 0, width, 0, 0, width, height)

    val source = RGBLuminanceSource(width, height, pixels)
    val hints =
      mapOf(
        DecodeHintType.TRY_HARDER to true,
        DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
        DecodeHintType.CHARACTER_SET to "UTF-8",
      )
    val reader = QRCodeReader()

    val hybridAttempt =
      runCatching { reader.decode(BinaryBitmap(HybridBinarizer(source)), hints).text }.getOrNull()
    if (!hybridAttempt.isNullOrBlank()) return hybridAttempt

    val globalAttempt =
      runCatching { reader.decode(BinaryBitmap(GlobalHistogramBinarizer(source)), hints).text }
        .getOrNull()
    return globalAttempt?.takeIf { it.isNotBlank() }
  }

  fun decodeQrFromUri(context: Context, uri: Uri): String? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { stream ->
      BitmapFactory.decodeStream(stream, null, bounds)
    }
    var sampleSize = 1
    while (
      bounds.outWidth / sampleSize > 1800 || bounds.outHeight / sampleSize > 1800
    ) {
      sampleSize *= 2
    }
    val decodeOpts =
      BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
      }
    val bitmap =
      context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, decodeOpts)
      } ?: return null
    return decodeQrFromBitmap(bitmap)
  }

  fun saveQrBitmapToMediaStore(
    context: Context,
    bitmap: Bitmap,
    fileBaseName: String,
  ): Result<Uri> {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
      return Result.failure(IllegalStateException("Use SAF document picker below Android 10."))
    }
    return runCatching {
      val cleanName = fileBaseName.replace(Regex("[^A-Za-z0-9._-]"), "_")
      val values =
        ContentValues().apply {
          put(MediaStore.Images.Media.DISPLAY_NAME, "$cleanName.png")
          put(MediaStore.Images.Media.MIME_TYPE, "image/png")
          put(
            MediaStore.Images.Media.RELATIVE_PATH,
            "${Environment.DIRECTORY_PICTURES}/PetrolPumpManager",
          )
          put(MediaStore.Images.Media.IS_PENDING, 1)
        }
      val resolver = context.contentResolver
      val uri =
        resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
          ?: error("Could not create MediaStore image entry.")
      try {
        resolver.openOutputStream(uri)?.use { out ->
          check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
            "Failed to write QR image."
          }
          out.flush()
        } ?: error("Could not open MediaStore output stream.")
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        uri
      } catch (t: Throwable) {
        resolver.delete(uri, null, null)
        throw t
      }
    }
  }

  fun writeQrBitmapToUri(
    context: Context,
    bitmap: Bitmap,
    destUri: Uri,
  ): Result<Unit> = runCatching {
    context.contentResolver.openOutputStream(destUri)?.use { out ->
      check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
        "Failed to encode QR PNG."
      }
      out.flush()
    } ?: error("Could not open destination file.")
    Unit
  }

  fun createShareableQrImageUri(
    context: Context,
    bitmap: Bitmap,
    fileBaseName: String,
  ): Uri? = runCatching {
    val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
    val cleanName = fileBaseName.replace(Regex("[^A-Za-z0-9._-]"), "_")
    val outFile = File(exportDir, "$cleanName.png")
    FileOutputStream(outFile).use { out ->
      check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out))
      out.flush()
    }
    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
  }.getOrNull()

  fun launchShareQrChooser(
    context: Context,
    imageUri: Uri,
    pumpName: String,
    pumpId: String,
    joinUri: String,
  ) {
    val shareText =
      "Join $pumpName on Petrol Pump Manager!\nPetrol Pump ID: $pumpId\nScan the attached QR code or open link:\n$joinUri"
    val intent =
      Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, imageUri)
        putExtra(Intent.EXTRA_TEXT, shareText)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    context.startActivity(Intent.createChooser(intent, "Share Petrol Pump QR Code"))
  }

  private fun downscaleIfNeeded(source: Bitmap, maxDimension: Int): Bitmap {
    val maxSide = maxOf(source.width, source.height)
    if (maxSide <= maxDimension) {
      return if (source.config == Bitmap.Config.ARGB_8888) {
        source
      } else {
        source.copy(Bitmap.Config.ARGB_8888, false)
      }
    }
    val scale = maxDimension.toFloat() / maxSide.toFloat()
    val targetW = (source.width * scale).toInt().coerceAtLeast(1)
    val targetH = (source.height * scale).toInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(source, targetW, targetH, true)
  }
}

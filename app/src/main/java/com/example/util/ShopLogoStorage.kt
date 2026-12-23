package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ShopLogoStorage {
  private const val LOGO_FILE_NAME = "shop_logo.png"
  private const val MAX_DIMENSION_PX = 512

  private fun logoFile(context: Context): File = File(context.filesDir, LOGO_FILE_NAME)

  fun hasLogo(context: Context): Boolean {
    val file = logoFile(context)
    return file.exists() && file.length() > 0L
  }

  suspend fun saveLogoFromUri(context: Context, uri: Uri): Result<Long> =
    withContext(Dispatchers.IO) {
      runCatching {
        val rawBitmap = decodeScaledBitmap(context, uri)
          ?: throw IllegalStateException("Could not read selected image.")
        val scaledBitmap = scaleDownIfNeeded(rawBitmap, MAX_DIMENSION_PX)
        val dest = logoFile(context)
        val tmp = File(context.filesDir, "$LOGO_FILE_NAME.tmp")
        FileOutputStream(tmp).use { out ->
          check(scaledBitmap.compress(Bitmap.CompressFormat.PNG, 95, out)) {
            "Failed to save shop logo."
          }
        }
        if (scaledBitmap !== rawBitmap) rawBitmap.recycle()
        scaledBitmap.recycle()
        if (dest.exists()) dest.delete()
        check(tmp.renameTo(dest)) { "Failed to finalize shop logo file." }
        System.currentTimeMillis()
      }
    }

  fun loadLogoBitmap(context: Context): Bitmap? {
    val file = logoFile(context)
    if (!file.exists() || file.length() <= 0L) return null
    return runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
  }

  suspend fun deleteLogo(context: Context) =
    withContext(Dispatchers.IO) {
      val file = logoFile(context)
      if (file.exists()) {
        file.delete()
      }
    }

  private fun decodeScaledBitmap(context: Context, uri: Uri): Bitmap? {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      val source = ImageDecoder.createSource(context.contentResolver, uri)
      ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        val largest = max(info.size.width, info.size.height)
        if (largest > MAX_DIMENSION_PX) {
          val ratio = largest.toFloat() / MAX_DIMENSION_PX.toFloat()
          decoder.setTargetSize(
            (info.size.width / ratio).roundToInt().coerceAtLeast(1),
            (info.size.height / ratio).roundToInt().coerceAtLeast(1),
          )
        }
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
      }
    } else {
      val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, boundsOptions)
      }
      val largest = max(boundsOptions.outWidth, boundsOptions.outHeight)
      var sampleSize = 1
      while (largest / (sampleSize * 2) >= MAX_DIMENSION_PX) {
        sampleSize *= 2
      }
      val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
      context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, decodeOptions)
      }
    }
  }

  private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
    val largest = max(bitmap.width, bitmap.height)
    if (largest <= maxDim) return bitmap
    val scale = maxDim.toFloat() / largest.toFloat()
    val w = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
    val h = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(bitmap, w, h, true)
  }
}

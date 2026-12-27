/*
 * ReShape — Copyright (c) 2026 Shishir (github.com/Shishir-ip). All rights reserved.
 */
package com.shishir.reshape.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface

object ImageOps {

    fun bounds(context: Context, uri: Uri): Pair<Int, Int> {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, opts) }
        return opts.outWidth to opts.outHeight
    }

    /** Decodes with downsampling so the longest side is <= maxDim. Applies EXIF rotation. */
    fun decodeSampled(context: Context, uri: Uri, maxDim: Int): Bitmap {
        val (w, h) = bounds(context, uri)
        var sample = 1
        while (maxOf(w, h) / (sample * 2) >= maxDim) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val bmp = context.contentResolver.openInputStream(uri)!!.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: throw IllegalStateException("Unsupported image")
        return applyExif(context, uri, bmp)
    }

    /** Full-resolution decode (capped at ~32 MP to stay safe on low-RAM phones). */
    fun decodeFull(context: Context, uri: Uri): Bitmap {
        val (w, h) = bounds(context, uri)
        if (w.toLong() * h.toLong() > 32_000_000L) {
            val maxDim = kotlin.math.sqrt(32_000_000.0).toInt()
            return decodeSampled(context, uri, maxDim)
        }
        val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val bmp = context.contentResolver.openInputStream(uri)!!.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: throw IllegalStateException("Unsupported image")
        return applyExif(context, uri, bmp)
    }

    private fun applyExif(context: Context, uri: Uri, bmp: Bitmap): Bitmap {
        val exif = runCatching {
            context.contentResolver.openInputStream(uri)!!.use { ExifInterface(it) }
        }.getOrNull() ?: return bmp
        val degrees = when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bmp
        val m = Matrix().apply { postRotate(degrees) }
        val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        if (rotated != bmp) bmp.recycle()
        return rotated
    }

    fun resize(src: Bitmap, width: Int, height: Int): Bitmap =
        Bitmap.createScaledBitmap(src, width.coerceAtLeast(1), height.coerceAtLeast(1), true)

    fun formatOf(name: String): Bitmap.CompressFormat = when (name.uppercase()) {
        "JPG", "JPEG" -> Bitmap.CompressFormat.JPEG
        "WEBP" -> if (android.os.Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
        else -> Bitmap.CompressFormat.PNG
    }

    fun mimeOf(name: String): String = when (name.uppercase()) {
        "JPG", "JPEG" -> "image/jpeg"
        "WEBP" -> "image/webp"
        else -> "image/png"
    }
}

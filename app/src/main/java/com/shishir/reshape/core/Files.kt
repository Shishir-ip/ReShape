/*
 * ReShape — Copyright (c) 2026 Shishir (github.com/Shishir-ip). All rights reserved.
 */
package com.shishir.reshape.core

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

object Files {

    fun displayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && c.moveToFirst()) return c.getString(idx)
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "file"
    }

    fun fileSize(context: Context, uri: Uri): Long =
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val idx = c.getColumnIndex(OpenableColumns.SIZE)
                if (idx >= 0 && c.moveToFirst()) return c.getLong(idx)
            }
            0L
        }.getOrDefault(0L)

    fun copyToCache(context: Context, uri: Uri, name: String = displayName(context, uri)): File {
        val safe = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val out = File(context.cacheDir, "in_${System.nanoTime()}_$safe")
        context.contentResolver.openInputStream(uri)!!.use { input ->
            FileOutputStream(out).use { input.copyTo(it) }
        }
        return out
    }

    fun formatSize(bytes: Long): String = when {
        bytes >= 1_048_576 -> String.format("%.1f MB", bytes / 1_048_576.0)
        bytes >= 1024 -> String.format("%.0f KB", bytes / 1024.0)
        else -> "$bytes B"
    }

    /** Temp camera target served through FileProvider (no camera permission needed). */
    fun newCameraUri(context: Context): Uri {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val f = File(dir, "capture_${System.nanoTime()}.jpg")
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
    }

    private fun insert(context: Context, values: ContentValues, collection: Uri): Uri? =
        context.contentResolver.insert(collection, values)

    /** Saves an image to Pictures/ReShape (MediaStore on Q+, public dir below). */
    fun saveImage(context: Context, bitmap: Bitmap, baseName: String, format: Bitmap.CompressFormat, quality: Int): Uri {
        val ext = when (format) {
            Bitmap.CompressFormat.JPEG -> "jpg"
            Bitmap.CompressFormat.WEBP, Bitmap.CompressFormat.WEBP_LOSSY, Bitmap.CompressFormat.WEBP_LOSSLESS -> "webp"
            else -> "png"
        }
        val mime = when (ext) { "jpg" -> "image/jpeg"; "webp" -> "image/webp"; else -> "image/png" }
        val fileName = "${baseName.substringBeforeLast('.')}_reshaped.$ext"
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, mime)
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/ReShape")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = insert(context, values, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
                ?: throw IllegalStateException("Could not create output file")
            context.contentResolver.openOutputStream(uri)!!.use { bitmap.compress(format, quality, it) }
            values.clear(); values.put(MediaStore.Images.Media.IS_PENDING, 0)
            context.contentResolver.update(uri, values, null, null)
            return uri
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "ReShape")
            dir.mkdirs()
            val f = File(dir, fileName)
            FileOutputStream(f).use { bitmap.compress(format, quality, it) }
            return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
        }
    }

    /** Saves a PDF to Downloads/ReShape. */
    fun savePdf(context: Context, source: File, baseName: String): Uri {
        val fileName = "${baseName.substringBeforeLast('.')}_reshaped.pdf"
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/ReShape")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = insert(context, values, MediaStore.Downloads.EXTERNAL_CONTENT_URI)
                ?: throw IllegalStateException("Could not create output file")
            context.contentResolver.openOutputStream(uri)!!.use { out -> source.inputStream().use { it.copyTo(out) } }
            values.clear(); values.put(MediaStore.Downloads.IS_PENDING, 0)
            context.contentResolver.update(uri, values, null, null)
            return uri
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "ReShape")
            dir.mkdirs()
            val f = File(dir, fileName)
            source.inputStream().use { input -> FileOutputStream(f).use { input.copyTo(it) } }
            return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
        }
    }

    fun share(context: Context, uri: Uri, mime: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share via").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun open(context: Context, uri: Uri, mime: String) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}

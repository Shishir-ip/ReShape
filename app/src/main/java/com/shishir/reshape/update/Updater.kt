/*
 * ReShape — Copyright (c) 2026 Shishir (github.com/Shishir-ip). All rights reserved.
 */
package com.shishir.reshape.update

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import com.shishir.reshape.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(
    val version: String,
    val notes: String,
    val apkUrl: String,
    val apkSize: Long,
)

sealed class DownloadState {
    data class Progress(val percent: Int, val downloaded: Long, val total: Long) : DownloadState()
    data class Done(val file: File) : DownloadState()
    data class Failed(val reason: String) : DownloadState()
}

object Updater {

    const val REPO = "Shishir-ip/ReShape"
    const val PROFILE_URL = "https://github.com/Shishir-ip"
    const val PROJECT_URL = "https://github.com/Shishir-ip/ReShape"

    /** Returns update info if a newer version exists, null otherwise. Throws on network error. */
    suspend fun check(): UpdateInfo? = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val conn = URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.connectTimeout = 12000
        conn.readTimeout = 12000
        try {
            if (conn.responseCode == 404) return@withContext null
            if (conn.responseCode == 403 || conn.responseCode == 429)
                throw IllegalStateException("GitHub is busy right now. Try again in a few minutes.")
            if (conn.responseCode != 200) throw IllegalStateException("Server returned ${conn.responseCode}")
            val json = JSONObject(conn.inputStream.bufferedReader().readText())
            if (json.optBoolean("draft") || json.optBoolean("prerelease")) return@withContext null
            val tag = json.optString("tag_name").removePrefix("v")
            if (!isNewer(tag, BuildConfig.VERSION_NAME)) return@withContext null
            val assets = json.optJSONArray("assets") ?: return@withContext null
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.optString("name").endsWith(".apk")) {
                    return@withContext UpdateInfo(
                        version = tag,
                        notes = json.optString("body").ifBlank { "Bug fixes and improvements." },
                        apkUrl = a.getString("browser_download_url"),
                        apkSize = a.optLong("size"),
                    )
                }
            }
            null
        } finally {
            conn.disconnect()
        }
    }

    fun isNewer(remote: String, local: String): Boolean {
        val r = remote.split(".").map { it.toIntOrNull() ?: 0 }
        val l = local.split(".").map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(r.size, l.size)) {
            val a = r.getOrElse(i) { 0 }; val b = l.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    fun download(context: Context, info: UpdateInfo): Flow<DownloadState> = flow {
        val fileName = "ReShape-${info.version}.apk"
        val dest = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), fileName)
        if (dest.exists()) dest.delete()
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val request = DownloadManager.Request(Uri.parse(info.apkUrl))
            .setTitle("ReShape ${info.version}")
            .setDescription("Downloading update…")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
            .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, fileName)
        val id = dm.enqueue(request)
        emit(DownloadState.Progress(0, 0, info.apkSize))
        while (true) {
            delay(400)
            val q = dm.query(DownloadManager.Query().setFilterById(id))
            if (q.moveToFirst()) {
                when (q.getInt(q.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))) {
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        q.close()
                        emit(DownloadState.Done(dest))
                        return@flow
                    }
                    DownloadManager.STATUS_FAILED -> {
                        val reason = q.getInt(q.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                        q.close()
                        dm.remove(id)
                        emit(DownloadState.Failed("Download failed (code $reason). Check your connection."))
                        return@flow
                    }
                    else -> {
                        val done = q.getLong(q.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                        val total = q.getLong(q.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                        q.close()
                        val pct = if (total > 0) (done * 100 / total).toInt() else 0
                        emit(DownloadState.Progress(pct, done, total))
                    }
                }
            } else {
                q.close()
                emit(DownloadState.Failed("Download was cancelled."))
                return@flow
            }
        }
    }.flowOn(Dispatchers.IO)

    fun cancel(context: Context, info: UpdateInfo) {
        // best-effort cleanup of partial file
        runCatching {
            File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "ReShape-${info.version}.apk").delete()
        }
    }

    /** Launches the system installer; routes to settings first if unknown-sources is not allowed. */
    fun install(context: Context, file: File) {
        if (Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            return
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}

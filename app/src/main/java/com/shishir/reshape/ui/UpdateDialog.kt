/*
 * ReShape — Copyright (c) 2026 Shishir (github.com/Shishir-ip). All rights reserved.
 */
package com.shishir.reshape.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.shishir.reshape.core.Files
import com.shishir.reshape.core.nav
import com.shishir.reshape.core.tap
import com.shishir.reshape.update.DownloadState
import com.shishir.reshape.update.UpdateInfo
import com.shishir.reshape.update.Updater
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun UpdateDialog(info: UpdateInfo, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var job by remember { mutableStateOf<Job?>(null) }
    var progress by remember { mutableStateOf<DownloadState.Progress?>(null) }
    var doneFile by remember { mutableStateOf<File?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val downloading = job != null && doneFile == null && error == null

    AlertDialog(
        onDismissRequest = { if (!downloading) onDismiss() },
        icon = { Icon(Icons.Rounded.SystemUpdateAlt, null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Update available", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("ReShape ${info.version}  ·  ${Files.formatSize(info.apkSize)}",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                if (doneFile == null && !downloading) {
                    Column(Modifier.heightIn(max = 180.dp).verticalScroll(rememberScrollState())) {
                        Text(info.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (downloading && progress != null) {
                    LinearProgressIndicator(
                        progress = { (progress!!.percent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "${progress!!.percent}%  ·  ${Files.formatSize(progress!!.downloaded)} of ${Files.formatSize(if (progress!!.total > 0) progress!!.total else info.apkSize)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (doneFile != null) {
                    Text("Download complete. Ready to install.", style = MaterialTheme.typography.bodyMedium)
                }
                if (error != null) {
                    Text(error!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            when {
                doneFile != null -> Button(onClick = { haptic.nav(); Updater.install(context, doneFile!!) }) { Text("Install now") }
                downloading -> {}
                else -> Button(onClick = {
                    haptic.nav()
                    error = null
                    job = scope.launch {
                        Updater.download(context, info).collect { state ->
                            when (state) {
                                is DownloadState.Progress -> progress = state
                                is DownloadState.Done -> { doneFile = state.file; job = null }
                                is DownloadState.Failed -> { error = state.reason; job = null }
                            }
                        }
                    }
                }) { Text("Download") }
            }
        },
        dismissButton = {
            if (downloading) {
                TextButton(onClick = {
                    haptic.tap()
                    job?.cancel(); job = null
                    Updater.cancel(context, info)
                    onDismiss()
                }) { Text("Cancel") }
            } else {
                TextButton(onClick = { haptic.tap(); onDismiss() }) {
                    Text(if (doneFile != null) "Later" else "Cancel")
                }
            }
        },
    )
}

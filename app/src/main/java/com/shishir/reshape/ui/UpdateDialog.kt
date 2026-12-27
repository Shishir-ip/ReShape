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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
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
                    Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                        ReleaseNotes(info.notes)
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

/** Renders GitHub release notes with lightweight Markdown (headings, bullets, bold, code). */
@Composable
private fun ReleaseNotes(notes: String) {
    val lines = notes.replace("\r", "").split("\n")
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        for (raw in lines) {
            val t = raw.trim()
            when {
                t.isEmpty() -> Spacer(Modifier.height(3.dp))
                t.startsWith("### ") -> Text(inline(t.removePrefix("### ")), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                t.startsWith("## ") -> Text(inline(t.removePrefix("## ")), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                t.startsWith("# ") -> Text(inline(t.removePrefix("# ")), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                t.startsWith("- ") || t.startsWith("* ") -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("•", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    Text(inline(t.drop(2)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                else -> Text(inline(t), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun inline(s: String): AnnotatedString {
    val codeBg = MaterialTheme.colorScheme.surfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    return buildAnnotatedString {
        var i = 0
        while (i < s.length) {
            when {
                s.startsWith("**", i) -> {
                    val end = s.indexOf("**", i + 2)
                    if (end > i) { withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = primary)) { append(s.substring(i + 2, end)) }; i = end + 2 }
                    else { append(s[i]); i++ }
                }
                s[i] == '`' -> {
                    val end = s.indexOf('`', i + 1)
                    if (end > i) { withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBg)) { append(s.substring(i + 1, end)) }; i = end + 1 }
                    else { append(s[i]); i++ }
                }
                s[i] == '[' -> {
                    val close = s.indexOf(']', i)
                    val open = if (close >= 0) s.indexOf('(', close) else -1
                    val closeParen = if (open >= 0) s.indexOf(')', open) else -1
                    if (close > i && open == close + 1 && closeParen > open) {
                        withStyle(SpanStyle(color = primary)) { append(s.substring(i + 1, close)) }
                        i = closeParen + 1
                    } else { append(s[i]); i++ }
                }
                else -> { append(s[i]); i++ }
            }
        }
    }
}

/*
 * ReShape — Copyright (c) 2026 Shishir (github.com/Shishir-ip). All rights reserved.
 */
package com.shishir.reshape.ui.tools

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.shishir.reshape.core.*
import com.shishir.reshape.ui.components.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun ImageResizeScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val defaults = Prefs.state.collectAsState().value

    var uri by remember { mutableStateOf<Uri?>(null) }
    var fileName by remember { mutableStateOf("") }
    var origW by remember { mutableStateOf(0) }
    var origH by remember { mutableStateOf(0) }
    var widthText by remember { mutableStateOf("") }
    var heightText by remember { mutableStateOf("") }
    var lockAspect by remember { mutableStateOf(true) }
    var percent by remember { mutableStateOf(100f) }
    var mode by remember { mutableStateOf("Dimensions") }
    var format by remember { mutableStateOf(defaults.defaultFormat) }
    var quality by remember { mutableStateOf(defaults.defaultQuality.toFloat()) }
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<Uri?>(null) }

    val preview = rememberImageThumb(uri, 700)

    var cameraUri by remember { mutableStateOf<Uri?>(null) }

    fun accept(picked: Uri) {
        runCatching { context.contentResolver.takePersistableUriPermission(picked, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        uri = picked; fileName = Files.displayName(context, picked)
        result = null; error = null
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { ImageOps.bounds(context, picked) } }
                .onSuccess { (w, h) -> origW = w; origH = h; widthText = w.toString(); heightText = h.toString(); percent = 100f }
                .onFailure { error = "Couldn't read this image."; uri = null }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { picked ->
        if (picked != null) accept(picked)
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) cameraUri?.let { accept(it) }
    }

    val outW: Int
    val outH: Int
    if (mode == "Percentage") {
        outW = (origW * percent / 100f).roundToInt().coerceAtLeast(1)
        outH = (origH * percent / 100f).roundToInt().coerceAtLeast(1)
    } else {
        outW = widthText.toIntOrNull()?.coerceIn(1, 16384) ?: origW
        outH = heightText.toIntOrNull()?.coerceIn(1, 16384) ?: origH
    }

    Scaffold(
        topBar = { ToolTopBar("Resize Image", onBack = onBack) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Box(Modifier.padding(padding)) {
            ToolBody {
                if (uri == null) {
                    PickDualCard(
                        "Choose an image", "Gallery or camera · resize by pixels or percentage",
                        onGallery = { picker.launch(arrayOf("image/*")) },
                        onCamera = { val u = Files.newCameraUri(context); cameraUri = u; camera.launch(u) },
                    )
                } else {
                    if (preview != null) {
                        Image(
                            preview.asImageBitmap(), null,
                            Modifier.fillMaxWidth().heightIn(max = 260.dp).clip(MaterialTheme.shapes.medium),
                            contentScale = ContentScale.Fit,
                        )
                    }
                    FileRow(fileName, "Original: $origW × $origH px", Icons.Rounded.Image) {
                        MiniIconButton(Icons.Rounded.SwapHoriz, "Change image") { picker.launch(arrayOf("image/*")) }
                    }

                    SectionCard("New size") {
                        Segmented(listOf("Dimensions", "Percentage"), mode) { mode = it }
                        if (mode == "Dimensions") {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = widthText,
                                    onValueChange = { v ->
                                        widthText = v.filter { it.isDigit() }.take(5)
                                        if (lockAspect && origW > 0) widthText.toIntOrNull()?.let {
                                            heightText = (it * origH.toFloat() / origW).roundToInt().toString()
                                        }
                                    },
                                    label = { Text("Width") }, singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f), shape = MaterialTheme.shapes.small,
                                )
                                OutlinedTextField(
                                    value = heightText,
                                    onValueChange = { v ->
                                        heightText = v.filter { it.isDigit() }.take(5)
                                        if (lockAspect && origH > 0) heightText.toIntOrNull()?.let {
                                            widthText = (it * origW.toFloat() / origH).roundToInt().toString()
                                        }
                                    },
                                    label = { Text("Height") }, singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f), shape = MaterialTheme.shapes.small,
                                )
                            }
                            SwitchRow("Lock aspect ratio", "Keep the image proportions", lockAspect) { lockAspect = it }
                        } else {
                            SliderRow("Scale", percent, 10f..200f, valueText = "${percent.toInt()}%") { percent = it }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(25, 50, 75, 150, 200).forEach { p ->
                                    FilterChip(
                                        selected = percent.toInt() == p,
                                        onClick = { haptic.tap(); percent = p.toFloat() },
                                        label = { Text("$p%") },
                                    )
                                }
                            }
                        }
                        Text("Output: $outW × $outH px", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
                    }

                    SectionCard("Output") {
                        Segmented(listOf("PNG", "JPG", "WebP"), format) { format = it }
                        if (format != "PNG") SliderRow("Quality", quality, 10f..100f, valueText = "${quality.toInt()}%") { quality = it }
                    }

                    ErrorNote(error)

                    PrimaryButton("Resize & save", loading = working, icon = Icons.Rounded.AspectRatio, onClick = {
                        working = true; error = null; result = null
                        scope.launch {
                            val res = runCatching {
                                withContext(Dispatchers.IO) {
                                    val src = ImageOps.decodeFull(context, uri!!)
                                    val scaled = ImageOps.resize(src, outW, outH)
                                    if (scaled != src) src.recycle()
                                    val saved = Files.saveImage(context, scaled, fileName, ImageOps.formatOf(format), quality.toInt())
                                    scaled.recycle()
                                    saved
                                }
                            }
                            working = false
                            res.fold(onSuccess = { result = it }, onFailure = { error = it.message ?: "Resize failed." })
                        }
                    })

                    result?.let { ResultCard("Image resized", "$outW × $outH px · Pictures/ReShape", it, ImageOps.mimeOf(format)) }
                }
                Spacer(Modifier.height(16.dp))
            }
            if (working) ProcessingOverlay("Resizing…", null)
        }
    }
}

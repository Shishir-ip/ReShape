/*
 * ReShape — Copyright (c) 2026 Shishir (github.com/Shishir-ip). All rights reserved.
 */
package com.shishir.reshape.ui.tools

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.shishir.reshape.core.*
import com.shishir.reshape.ui.components.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val inkColors = listOf(
    Color.parseColor("#D32F2F"), Color.BLACK, Color.parseColor("#1565C0"), Color.parseColor("#F9A825"),
)

@Composable
fun EditImageScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val defaults = Prefs.state.collectAsState().value

    var fileName by remember { mutableStateOf("") }
    var original by remember { mutableStateOf<Bitmap?>(null) }
    var base by remember { mutableStateOf<Bitmap?>(null) }
    var mode by remember { mutableStateOf("Crop") }
    var cropRect by remember { mutableStateOf(Rect(0.05f, 0.05f, 0.95f, 0.95f)) }
    var filter by remember { mutableStateOf(ScanFilter.ENHANCE) }
    var filterPreview by remember { mutableStateOf<Bitmap?>(null) }
    var paths by remember { mutableStateOf(listOf<InkPath>()) }
    var inkColor by remember { mutableStateOf(inkColors[0]) }
    var inkWidth by remember { mutableStateOf(0.008f) }
    var format by remember { mutableStateOf(defaults.defaultFormat) }
    var quality by remember { mutableStateOf(defaults.defaultQuality.toFloat()) }
    var working by remember { mutableStateOf(false) }
    var workingLabel by remember { mutableStateOf("Processing…") }
    var error by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<Uri?>(null) }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }

    fun load(u: Uri) {
        working = true; workingLabel = "Loading image…"
        scope.launch {
            val res = runCatching {
                withContext(Dispatchers.IO) { ImageOps.decodeSampled(context, u, 2400) }
            }
            working = false
            res.fold(
                onSuccess = { bmp ->
                    fileName = Files.displayName(context, u)
                    original = bmp; base = bmp
                    mode = "Crop"; cropRect = Rect(0.05f, 0.05f, 0.95f, 0.95f)
                    paths = emptyList(); filterPreview = null
                    error = null; result = null
                },
                onFailure = { error = "Couldn't read this image." },
            )
        }
    }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            load(u)
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) cameraUri?.let { load(it) }
    }

    /** Runs a bitmap transform off the main thread and commits it as the new base. */
    fun commit(label: String, transform: (Bitmap) -> Bitmap) {
        val src = base ?: return
        working = true; workingLabel = label
        scope.launch {
            val res = runCatching { withContext(Dispatchers.IO) { transform(src) } }
            working = false
            res.fold(
                onSuccess = { out ->
                    base = out; paths = emptyList(); filterPreview = null
                    cropRect = Rect(0.05f, 0.05f, 0.95f, 0.95f)
                    result = null; error = null
                },
                onFailure = { error = it.message ?: "Edit failed." },
            )
        }
    }

    fun selectFilter(f: ScanFilter) {
        filter = f
        val src = base ?: return
        scope.launch {
            filterPreview = runCatching { withContext(Dispatchers.IO) { ScanOps.applyFilter(src, f) } }.getOrNull()
        }
    }

    Scaffold(
        topBar = { ToolTopBar("Edit Image", onBack = onBack) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Box(Modifier.padding(padding)) {
            ToolBody {
                if (base == null) {
                    PickDualCard(
                        "Choose an image to edit",
                        "Crop, rotate, filters and drawing",
                        onGallery = { gallery.launch(arrayOf("image/*")) },
                        onCamera = { val u = Files.newCameraUri(context); cameraUri = u; camera.launch(u) },
                    )
                    ErrorNote(error)
                } else {
                    val bmp = base!!
                    Segmented(listOf("Crop", "Filters", "Draw"), mode) { m ->
                        mode = m; filterPreview = null
                        if (m == "Filters") selectFilter(filter)
                    }

                    Surface(shape = MaterialTheme.shapes.medium, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                        when (mode) {
                            "Crop" -> CropRectOverlay(bmp, cropRect) { cropRect = it }
                            "Draw" -> InkLayer(bmp, paths, inkColor, inkWidth) { paths = it }
                            else -> Image(
                                (filterPreview ?: bmp).asImageBitmap(), null,
                                Modifier.fillMaxWidth().heightIn(max = 440.dp),
                                contentScale = ContentScale.Fit,
                            )
                        }
                    }

                    when (mode) {
                        "Crop" -> {
                            Text("Drag the corners to frame the area you want to keep.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            PrimaryButton("Apply crop", icon = Icons.Rounded.Crop, onClick = {
                                val r = cropRect
                                commit("Cropping…") { ScanOps.cropRect(it, r.left, r.top, r.right, r.bottom) }
                            })
                        }
                        "Filters" -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ScanFilter.entries.forEach { f ->
                                    FilterChip(selected = filter == f, onClick = { haptic.tap(); selectFilter(f) }, label = { Text(f.label) })
                                }
                            }
                            PrimaryButton("Apply filter", icon = Icons.Rounded.AutoFixHigh, onClick = {
                                val f = filter
                                commit("Applying filter…") { ScanOps.applyFilter(it, f) }
                            })
                        }
                        "Draw" -> {
                            SectionCard("Pen") {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    inkColors.forEach { c ->
                                        Box(
                                            Modifier.size(34.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Color(c))
                                                .border(if (c == inkColor) 3.dp else 1.dp,
                                                    if (c == inkColor) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                                    CircleShape)
                                                .clickable { haptic.tap(); inkColor = c },
                                        )
                                    }
                                    Spacer(Modifier.weight(1f))
                                    MiniIconButton(Icons.Rounded.Undo, "Undo stroke", paths.isNotEmpty()) {
                                        if (paths.isNotEmpty()) paths = paths.dropLast(1)
                                    }
                                }
                                SliderRow("Stroke width", inkWidth, 0.002f..0.03f, valueText = "${(inkWidth * 1000).toInt()}") { inkWidth = it }
                            }
                            PrimaryButton("Apply drawing", icon = Icons.Rounded.Draw, onClick = {
                                val ink = paths
                                commit("Flattening drawing…") { ScanOps.flattenInk(it, ink) }
                            })
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { haptic.tap(); commit("Rotating…") { ScanOps.rotate90(it) } },
                            Modifier.weight(1f), shape = MaterialTheme.shapes.small) {
                            Icon(Icons.Rounded.Rotate90DegreesCw, null, Modifier.size(17.dp)); Spacer(Modifier.width(6.dp)); Text("Rotate")
                        }
                        OutlinedButton(onClick = {
                            haptic.tap()
                            original?.let { base = it; paths = emptyList(); filterPreview = null; result = null }
                        }, Modifier.weight(1f), shape = MaterialTheme.shapes.small) {
                            Icon(Icons.Rounded.RestartAlt, null, Modifier.size(17.dp)); Spacer(Modifier.width(6.dp)); Text("Reset")
                        }
                        OutlinedButton(onClick = { haptic.tap(); gallery.launch(arrayOf("image/*")) },
                            Modifier.weight(1f), shape = MaterialTheme.shapes.small) {
                            Icon(Icons.Rounded.SwapHoriz, null, Modifier.size(17.dp)); Spacer(Modifier.width(6.dp)); Text("Change")
                        }
                    }

                    SectionCard("Save") {
                        Text("$fileName · ${bmp.width} × ${bmp.height}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Segmented(listOf("PNG", "JPG", "WebP"), format) { format = it }
                        if (format != "PNG") SliderRow("Quality", quality, 10f..100f, valueText = "${quality.toInt()}%") { quality = it }
                    }

                    ErrorNote(error)

                    PrimaryButton("Save image", icon = Icons.Rounded.Save, onClick = {
                        working = true; workingLabel = "Saving…"
                        scope.launch {
                            val res = runCatching {
                                withContext(Dispatchers.IO) {
                                    Files.saveImage(context, bmp, fileName, ImageOps.formatOf(format), quality.toInt())
                                }
                            }
                            working = false
                            res.fold(onSuccess = { result = it }, onFailure = { error = it.message ?: "Couldn't save the image." })
                        }
                    })

                    result?.let { ResultCard("Image saved", "Pictures/ReShape", it, ImageOps.mimeOf(format)) }
                }
                Spacer(Modifier.height(16.dp))
            }
            if (working) ProcessingOverlay(workingLabel, null)
        }
    }
}
/*
 * ReShape — Copyright (c) 2026 Shishir (github.com/Shishir-ip). All rights reserved.
 */
package com.shishir.reshape.ui.tools

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shishir.reshape.core.*
import com.shishir.reshape.ui.components.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun PdfToImagesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val defaults = Prefs.state.collectAsState().value

    var uri by remember { mutableStateOf<Uri?>(null) }
    var fileName by remember { mutableStateOf("") }
    var pageCount by remember { mutableStateOf(0) }
    var selected by remember { mutableStateOf(setOf<Int>()) }
    var format by remember { mutableStateOf(defaults.defaultFormat) }
    var quality by remember { mutableStateOf(defaults.defaultQuality.toFloat()) }
    var scaleLabel by remember { mutableStateOf("High") }
    var working by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var error by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<Pair<Int, Uri>?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { picked ->
        if (picked != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(picked, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            uri = picked
            fileName = Files.displayName(context, picked)
            result = null; error = null
            scope.launch {
                val count = runCatching { withContext(Dispatchers.IO) { PdfOps.pageCount(context, picked) } }
                count.fold(
                    onSuccess = { pageCount = it; selected = (0 until it).toSet() },
                    onFailure = { error = "Couldn't read this PDF. It may be corrupted or protected."; uri = null },
                )
            }
        }
    }

    Scaffold(
        topBar = { ToolTopBar("PDF to Images", onBack = onBack) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Box(Modifier.padding(padding)) {
            ToolBody {
                if (uri == null) {
                    PickCard("Choose a PDF", "Preview pages, then export one, some or all", Icons.Rounded.PictureAsPdf) {
                        picker.launch(arrayOf("application/pdf"))
                    }
                } else {
                    FileRow(fileName, "$pageCount pages", Icons.Rounded.PictureAsPdf) {
                        MiniIconButton(Icons.Rounded.SwapHoriz, "Change file") { picker.launch(arrayOf("application/pdf")) }
                    }

                    SectionCard("Pages") {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("${selected.size} of $pageCount selected",
                                style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            TextButton(onClick = { haptic.tap(); selected = (0 until pageCount).toSet() }) { Text("All") }
                            TextButton(onClick = { haptic.tap(); selected = emptySet() }) { Text("None") }
                        }
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(104.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp, max = 420.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            itemsIndexed((0 until pageCount).toList()) { _, index ->
                                PageCell(uri!!, index, index in selected) {
                                    haptic.tap()
                                    selected = if (index in selected) selected - index else selected + index
                                }
                            }
                        }
                    }

                    SectionCard("Output") {
                        Segmented(listOf("PNG", "JPG", "WebP"), format) { format = it }
                        if (format != "PNG") {
                            SliderRow("Quality", quality, 10f..100f, valueText = "${quality.toInt()}%") { quality = it }
                        }
                        Text("Resolution", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Segmented(listOf("Standard", "High", "Ultra"), scaleLabel) { scaleLabel = it }
                        Text(
                            when (scaleLabel) { "Standard" -> "72 dpi · smallest files"; "High" -> "144 dpi · recommended"; else -> "216 dpi · sharpest" },
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    ErrorNote(error)

                    PrimaryButton(
                        text = "Export ${selected.size} ${if (selected.size == 1) "page" else "pages"}",
                        enabled = selected.isNotEmpty(),
                        loading = working,
                        icon = Icons.Rounded.PhotoLibrary,
                        onClick = {
                            working = true; error = null; result = null
                            scope.launch {
                                val res = runCatching {
                                    withContext(Dispatchers.IO) {
                                        val scale = when (scaleLabel) { "Standard" -> 1f; "Ultra" -> 3f; else -> 2f }
                                        val fmt = ImageOps.formatOf(format)
                                        var first: Uri? = null
                                        val pages = selected.sorted()
                                        pages.forEachIndexed { i, page ->
                                            val bmp = PdfOps.renderPage(context, uri!!, page, scale)
                                            val saved = Files.saveImage(context, bmp, "${fileName.substringBeforeLast('.')}_page_${page + 1}", fmt, quality.toInt())
                                            bmp.recycle()
                                            if (first == null) first = saved
                                            withContext(Dispatchers.Main) { progress = (i + 1f) / pages.size }
                                        }
                                        pages.size to first!!
                                    }
                                }
                                working = false
                                res.fold(
                                    onSuccess = { result = it },
                                    onFailure = { error = it.message ?: "Export failed." },
                                )
                            }
                        },
                    )

                    result?.let { (count, firstUri) ->
                        ResultCard(
                            title = "$count ${if (count == 1) "image" else "images"} saved",
                            subtitle = "Pictures/ReShape",
                            uri = firstUri,
                            mime = ImageOps.mimeOf(format),
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }

            if (working) ProcessingOverlay("Exporting pages…", progress)
        }
    }
}

@Composable
internal fun PageCell(uri: Uri, index: Int, isSelected: Boolean, onTap: () -> Unit) {
    val bmp = rememberPageThumb(uri, index, 220)
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(if (isSelected) 2.dp else 1.dp, if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onTap),
    ) {
        Column {
            Box(Modifier.fillMaxWidth().height(130.dp)) {
                if (bmp != null) {
                    Image(bmp.asImageBitmap(), "Page ${index + 1}", Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Fit)
                } else ThumbPlaceholder(Modifier.fillMaxSize())
                Icon(
                    if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    null,
                    Modifier.align(Alignment.TopEnd).padding(5.dp).size(20.dp),
                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                )
            }
            Text(
                "Page ${index + 1}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 5.dp),
            )
        }
    }
}

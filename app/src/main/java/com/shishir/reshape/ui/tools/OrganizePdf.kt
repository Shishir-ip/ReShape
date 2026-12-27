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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
import java.io.File

@Composable
fun OrganizePdfScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var uri by remember { mutableStateOf<Uri?>(null) }
    var fileName by remember { mutableStateOf("") }
    var order by remember { mutableStateOf(listOf<Int>()) }   // page indices in current order
    var kept by remember { mutableStateOf(setOf<Int>()) }     // pages to keep
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<Uri?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { picked ->
        if (picked != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(picked, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            uri = picked; fileName = Files.displayName(context, picked)
            result = null; error = null
            scope.launch {
                runCatching { withContext(Dispatchers.IO) { PdfOps.pageCount(context, picked) } }
                    .onSuccess { order = (0 until it).toList(); kept = order.toSet() }
                    .onFailure { error = "Couldn't read this PDF."; uri = null }
            }
        }
    }

    Scaffold(
        topBar = { ToolTopBar("Organize PDF", onBack = onBack) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Box(Modifier.padding(padding)) {
            ToolBody {
                if (uri == null) {
                    PickCard("Choose a PDF", "Tap pages to keep or drop · arrows reorder", Icons.Rounded.Layers) {
                        picker.launch(arrayOf("application/pdf"))
                    }
                } else {
                    FileRow(fileName, "${order.size} pages", Icons.Rounded.PictureAsPdf) {
                        MiniIconButton(Icons.Rounded.SwapHoriz, "Change file") { picker.launch(arrayOf("application/pdf")) }
                    }

                    SectionCard("Pages") {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("${kept.size} kept", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            TextButton(onClick = { haptic.tap(); kept = order.toSet() }) { Text("All") }
                            TextButton(onClick = { haptic.tap(); kept = emptySet() }) { Text("None") }
                            TextButton(onClick = { haptic.tap(); order = order.reversed() }) { Text("Reverse") }
                        }
                        Text("Unchecked pages are removed. Use the arrows to change page order.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(116.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 220.dp, max = 460.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            itemsIndexed(order, key = { _, page -> page }) { position, page ->
                                OrganizeCell(uri!!, page, position, order.size, page in kept,
                                    onTap = { haptic.tap(); kept = if (page in kept) kept - page else kept + page },
                                    onLeft = {
                                        if (position > 0) order = order.toMutableList().also { it.add(position - 1, it.removeAt(position)) }
                                    },
                                    onRight = {
                                        if (position < order.lastIndex) order = order.toMutableList().also { it.add(position + 1, it.removeAt(position)) }
                                    },
                                )
                            }
                        }
                    }

                    ErrorNote(error)

                    val outputPages = order.filter { it in kept }
                    PrimaryButton("Save as new PDF", enabled = outputPages.isNotEmpty(), loading = working, icon = Icons.Rounded.Save, onClick = {
                        working = true; error = null; result = null
                        scope.launch {
                            val res = runCatching {
                                withContext(Dispatchers.IO) {
                                    val tmp = File(context.cacheDir, "organize_${System.nanoTime()}.pdf")
                                    PdfOps.rebuild(context, uri!!, outputPages, tmp)
                                    val saved = Files.savePdf(context, tmp, fileName)
                                    tmp.delete()
                                    saved
                                }
                            }
                            working = false
                            res.fold(onSuccess = { result = it }, onFailure = { error = it.message ?: "Couldn't save the PDF." })
                        }
                    })

                    result?.let { ResultCard("New PDF saved", "${outputPages.size} pages · Downloads/ReShape", it, "application/pdf") }
                }
                Spacer(Modifier.height(16.dp))
            }
            if (working) ProcessingOverlay("Rebuilding PDF…", null)
        }
    }
}

@Composable
private fun OrganizeCell(uri: Uri, page: Int, position: Int, total: Int, isKept: Boolean, onTap: () -> Unit, onLeft: () -> Unit, onRight: () -> Unit) {
    val bmp = rememberPageThumb(uri, page, 220)
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(if (isKept) 2.dp else 1.dp, if (isKept) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onTap),
    ) {
        Column {
            Box(Modifier.fillMaxWidth().height(120.dp)) {
                if (bmp != null) {
                    Image(bmp.asImageBitmap(), "Page ${page + 1}", Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                        alpha = if (isKept) 1f else 0.35f)
                } else ThumbPlaceholder(Modifier.fillMaxSize())
                Icon(
                    if (isKept) Icons.Rounded.CheckCircle else Icons.Rounded.RemoveCircleOutline,
                    null,
                    Modifier.align(Alignment.TopEnd).padding(5.dp).size(20.dp),
                    tint = if (isKept) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                )
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                MiniIconButton(Icons.Rounded.ChevronLeft, "Move earlier", position > 0, onLeft)
                Text("${position + 1}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                MiniIconButton(Icons.Rounded.ChevronRight, "Move later", position < total - 1, onRight)
            }
        }
    }
}

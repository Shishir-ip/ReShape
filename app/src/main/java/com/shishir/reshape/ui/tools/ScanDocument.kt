/*
 * ReShape — Copyright (c) 2026 Shishir (github.com/Shishir-ip). All rights reserved.
 */
package com.shishir.reshape.ui.tools

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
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

private data class ScanPage(val file: File, val thumb: Bitmap)

@Composable
fun ScanDocumentScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var stage by remember { mutableStateOf(0) } // 0 pages, 1 adjust corners, 2 filter
    var source by remember { mutableStateOf<Bitmap?>(null) }
    var corners by remember { mutableStateOf(listOf(Offset(0.06f, 0.06f), Offset(0.94f, 0.06f), Offset(0.94f, 0.94f), Offset(0.06f, 0.94f))) }
    var cropped by remember { mutableStateOf<Bitmap?>(null) }
    var filter by remember { mutableStateOf(ScanFilter.ENHANCE) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var pages by remember { mutableStateOf(listOf<ScanPage>()) }
    var pageSize by remember { mutableStateOf("A4") }
    var working by remember { mutableStateOf(false) }
    var workingLabel by remember { mutableStateOf("Processing…") }
    var error by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<Pair<String, Uri>?>(null) }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }

    fun loadSource(uri: Uri) {
        working = true; workingLabel = "Detecting document…"
        scope.launch {
            val res = runCatching {
                withContext(Dispatchers.IO) {
                    val bmp = ImageOps.decodeSampled(context, uri, 2400)
                    val detected = ScanOps.detectCorners(bmp)
                    bmp to detected
                }
            }
            working = false
            res.fold(
                onSuccess = { (bmp, det) ->
                    source = bmp
                    corners = List(4) { Offset(det[it * 2], det[it * 2 + 1]) }
                    stage = 1; error = null; result = null
                },
                onFailure = { error = "Couldn't read this image." },
            )
        }
    }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            loadSource(u)
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) cameraUri?.let { loadSource(it) }
    }

    fun applyFilterPreview(f: ScanFilter) {
        filter = f
        val base = cropped ?: return
        scope.launch {
            preview = withContext(Dispatchers.IO) { ScanOps.applyFilter(base, f) }
        }
    }

    Scaffold(
        topBar = { ToolTopBar("Scan Document", onBack = onBack) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Box(Modifier.padding(padding)) {
            ToolBody {
                when (stage) {
                    0 -> {
                        PickDualCard(
                            if (pages.isEmpty()) "Scan a document" else "Scan another page",
                            "Camera or gallery · edges detected automatically",
                            onGallery = { gallery.launch(arrayOf("image/*")) },
                            onCamera = { val u = Files.newCameraUri(context); cameraUri = u; camera.launch(u) },
                        )

                        if (pages.isNotEmpty()) {
                            SectionCard("${pages.size} scanned ${if (pages.size == 1) "page" else "pages"}") {
                                pages.forEachIndexed { index, page ->
                                    Row(
                                        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)
                                            .background(MaterialTheme.colorScheme.surfaceVariant).padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Image(page.thumb.asImageBitmap(), null, Modifier.size(46.dp).clip(MaterialTheme.shapes.extraSmall), contentScale = ContentScale.Crop)
                                        Text("Page ${index + 1}", Modifier.weight(1f), fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodyMedium)
                                        MiniIconButton(Icons.Rounded.ArrowUpward, "Move up", index > 0) {
                                            pages = pages.toMutableList().also { it.add(index - 1, it.removeAt(index)) }
                                        }
                                        MiniIconButton(Icons.Rounded.ArrowDownward, "Move down", index < pages.lastIndex) {
                                            pages = pages.toMutableList().also { it.add(index + 1, it.removeAt(index)) }
                                        }
                                        MiniIconButton(Icons.Rounded.Close, "Remove") { pages = pages.filterIndexed { i, _ -> i != index } }
                                    }
                                }
                            }

                            SectionCard("Output") {
                                Segmented(listOf("A4", "Fit to page"), pageSize) { pageSize = it }
                            }

                            ErrorNote(error)

                            PrimaryButton("Create PDF (${pages.size} ${if (pages.size == 1) "page" else "pages"})", loading = working, icon = Icons.Rounded.PictureAsPdf, onClick = {
                                working = true; workingLabel = "Building PDF…"; error = null; result = null
                                scope.launch {
                                    val res = runCatching {
                                        withContext(Dispatchers.IO) {
                                            val pdf = PdfDocument()
                                            pages.forEachIndexed { i, p ->
                                                val bmp = BitmapFactory.decodeFile(p.file.absolutePath)
                                                val (pw, ph) = if (pageSize == "A4") 595 to 842 else bmp.width to bmp.height
                                                val page = pdf.startPage(PdfDocument.PageInfo.Builder(pw, ph, i + 1).create())
                                                if (pageSize == "A4") {
                                                    val margin = 20f
                                                    val scale = minOf((pw - 2 * margin) / bmp.width, (ph - 2 * margin) / bmp.height)
                                                    val w = bmp.width * scale; val h = bmp.height * scale
                                                    page.canvas.drawBitmap(bmp, null, android.graphics.RectF((pw - w) / 2, (ph - h) / 2, (pw + w) / 2, (ph + h) / 2), Paint(Paint.FILTER_BITMAP_FLAG))
                                                } else page.canvas.drawBitmap(bmp, 0f, 0f, null)
                                                pdf.finishPage(page)
                                                bmp.recycle()
                                            }
                                            val tmp = File(context.cacheDir, "scan_${System.nanoTime()}.pdf")
                                            tmp.outputStream().use { pdf.writeTo(it) }
                                            pdf.close()
                                            val saved = Files.savePdf(context, tmp, "scan_${pages.size}_pages")
                                            tmp.delete()
                                            saved
                                        }
                                    }
                                    working = false
                                    res.fold(
                                        onSuccess = { result = "PDF created · ${pages.size} pages" to it },
                                        onFailure = { error = it.message ?: "Couldn't create the PDF." },
                                    )
                                }
                            })

                            OutlinedButton(
                                onClick = {
                                    haptic.tap()
                                    working = true; workingLabel = "Saving images…"
                                    scope.launch {
                                        val res = runCatching {
                                            withContext(Dispatchers.IO) {
                                                var first: Uri? = null
                                                pages.forEachIndexed { i, p ->
                                                    val bmp = BitmapFactory.decodeFile(p.file.absolutePath)
                                                    val saved = Files.saveImage(context, bmp, "scan_page_${i + 1}", Bitmap.CompressFormat.JPEG, 92)
                                                    bmp.recycle()
                                                    if (first == null) first = saved
                                                }
                                                first!!
                                            }
                                        }
                                        working = false
                                        res.fold(
                                            onSuccess = { result = "${pages.size} images saved" to it },
                                            onFailure = { error = it.message ?: "Couldn't save images." },
                                        )
                                    }
                                },
                                Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
                                contentPadding = PaddingValues(vertical = 14.dp),
                            ) {
                                Icon(Icons.Rounded.PhotoLibrary, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Save as images instead")
                            }

                            result?.let { (title, uri) ->
                                ResultCard(title, if (title.startsWith("PDF")) "Downloads/ReShape" else "Pictures/ReShape", uri,
                                    if (title.startsWith("PDF")) "application/pdf" else "image/jpeg")
                            }
                        }
                    }

                    1 -> {
                        Text("Adjust the corners", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                        Text("Drag the points to match the document edges. The magnifier helps with precision.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        source?.let { bmp ->
                            Surface(shape = MaterialTheme.shapes.medium, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                                QuadOverlay(bmp, corners) { corners = it }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = {
                                haptic.tap()
                                source?.let { bmp ->
                                    scope.launch {
                                        val det = withContext(Dispatchers.IO) { ScanOps.detectCorners(bmp) }
                                        corners = List(4) { Offset(det[it * 2], det[it * 2 + 1]) }
                                    }
                                }
                            }, Modifier.weight(1f), shape = MaterialTheme.shapes.small) { Text("Re-detect") }
                            OutlinedButton(onClick = {
                                haptic.tap()
                                corners = listOf(Offset(0.02f, 0.02f), Offset(0.98f, 0.02f), Offset(0.98f, 0.98f), Offset(0.02f, 0.98f))
                            }, Modifier.weight(1f), shape = MaterialTheme.shapes.small) { Text("Full image") }
                        }
                        PrimaryButton("Crop & continue", icon = Icons.Rounded.Crop, onClick = {
                            val bmp = source ?: return@PrimaryButton
                            working = true; workingLabel = "Correcting perspective…"
                            scope.launch {
                                val res = runCatching {
                                    withContext(Dispatchers.IO) {
                                        val arr = FloatArray(8)
                                        corners.forEachIndexed { i, o -> arr[i * 2] = o.x; arr[i * 2 + 1] = o.y }
                                        val out = ScanOps.perspectiveCrop(bmp, arr)
                                        out to ScanOps.applyFilter(out, filter)
                                    }
                                }
                                working = false
                                res.fold(
                                    onSuccess = { (c, p) -> cropped = c; preview = p; stage = 2 },
                                    onFailure = { error = "Crop failed. Try adjusting the corners."; stage = 0 },
                                )
                            }
                        })
                        TextButton(onClick = { haptic.tap(); stage = 0 }, Modifier.align(Alignment.CenterHorizontally)) { Text("Cancel") }
                    }

                    2 -> {
                        Text("Choose a filter", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                        preview?.let { p ->
                            Surface(shape = MaterialTheme.shapes.medium, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                                Image(p.asImageBitmap(), null, Modifier.fillMaxWidth().heightIn(max = 420.dp), contentScale = ContentScale.Fit)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ScanFilter.entries.forEach { f ->
                                FilterChip(selected = filter == f, onClick = { haptic.tap(); applyFilterPreview(f) }, label = { Text(f.label) })
                            }
                        }
                        PrimaryButton("Add page", icon = Icons.Rounded.Add, onClick = {
                            val p = preview ?: return@PrimaryButton
                            working = true; workingLabel = "Adding page…"
                            scope.launch {
                                val res = runCatching {
                                    withContext(Dispatchers.IO) {
                                        val f = File(context.cacheDir, "scanpage_${System.nanoTime()}.jpg")
                                        f.outputStream().use { p.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                                        val thumb = Bitmap.createScaledBitmap(p, 240, (240f * p.height / p.width).toInt().coerceAtLeast(1), true)
                                        ScanPage(f, thumb)
                                    }
                                }
                                working = false
                                res.fold(
                                    onSuccess = { pages = pages + it; source = null; cropped = null; preview = null; stage = 0 },
                                    onFailure = { error = "Couldn't add the page." },
                                )
                            }
                        })
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = { haptic.tap(); stage = 1 }, Modifier.weight(1f), shape = MaterialTheme.shapes.small) { Text("Back to corners") }
                            OutlinedButton(onClick = { haptic.tap(); source = null; cropped = null; preview = null; stage = 0 }, Modifier.weight(1f), shape = MaterialTheme.shapes.small) { Text("Discard") }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
            if (working) ProcessingOverlay(workingLabel, null)
        }
    }
}

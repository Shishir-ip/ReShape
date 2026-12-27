/*
 * ReShape — Copyright (c) 2026 Shishir (github.com/Shishir-ip). All rights reserved.
 */
package com.shishir.reshape.ui.tools

import android.content.Intent
import android.graphics.Bitmap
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.shishir.reshape.core.*
import com.shishir.reshape.ui.components.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal data class PickedImage(val uri: Uri, val name: String, val width: Int, val height: Int)

@Composable
fun ImagesToPdfScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var images by remember { mutableStateOf(listOf<PickedImage>()) }
    var pageSize by remember { mutableStateOf("A4") }
    var working by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var error by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<Uri?>(null) }

    var cameraUri by remember { mutableStateOf<Uri?>(null) }

    fun addImages(picked: List<Uri>) {
        if (picked.isEmpty()) return
        scope.launch {
            val added = withContext(Dispatchers.IO) {
                picked.mapNotNull { u ->
                    runCatching {
                        runCatching { context.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                        val (w, h) = ImageOps.bounds(context, u)
                        PickedImage(u, Files.displayName(context, u), w, h)
                    }.getOrNull()
                }
            }
            images = images + added
            result = null; error = null
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { addImages(it) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) cameraUri?.let { addImages(listOf(it)) }
    }

    Scaffold(
        topBar = { ToolTopBar("Images to PDF", onBack = onBack) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Box(Modifier.padding(padding)) {
            ToolBody {
                PickDualCard(
                    if (images.isEmpty()) "Choose images" else "Add more images",
                    "Gallery or camera · reorder before creating",
                    onGallery = { picker.launch(arrayOf("image/*")) },
                    onCamera = { val u = Files.newCameraUri(context); cameraUri = u; camera.launch(u) },
                )

                if (images.isNotEmpty()) {
                    SectionCard("${images.size} ${if (images.size == 1) "image" else "images"}") {
                        images.forEachIndexed { index, img ->
                            ImageRow(img,
                                onUp = { if (index > 0) images = images.toMutableList().also { it.add(index - 1, it.removeAt(index)) } },
                                onDown = { if (index < images.lastIndex) images = images.toMutableList().also { it.add(index + 1, it.removeAt(index)) } },
                                onRemove = { images = images.filterIndexed { i, _ -> i != index } },
                                upEnabled = index > 0, downEnabled = index < images.lastIndex,
                            )
                        }
                    }

                    SectionCard("Page size") {
                        Segmented(listOf("A4", "Fit to image"), pageSize) { pageSize = it }
                        Text(
                            if (pageSize == "A4") "Each image centered on an A4 page" else "Each page matches its image exactly",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    ErrorNote(error)

                    PrimaryButton("Create PDF", loading = working, icon = Icons.Rounded.PictureAsPdf, onClick = {
                        working = true; error = null; result = null; progress = 0f
                        scope.launch {
                            val res = runCatching {
                                withContext(Dispatchers.IO) {
                                    val pdf = PdfDocument()
                                    images.forEachIndexed { i, img ->
                                        val bmp = ImageOps.decodeFull(context, img.uri)
                                        val (pw, ph) = if (pageSize == "A4") 595 to 842 else bmp.width to bmp.height
                                        val page = pdf.startPage(PdfDocument.PageInfo.Builder(pw, ph, i + 1).create())
                                        if (pageSize == "A4") {
                                            val margin = 24f
                                            val scale = minOf((pw - 2 * margin) / bmp.width, (ph - 2 * margin) / bmp.height)
                                            val w = bmp.width * scale; val h = bmp.height * scale
                                            val left = (pw - w) / 2f; val top = (ph - h) / 2f
                                            page.canvas.drawBitmap(bmp, null, android.graphics.RectF(left, top, left + w, top + h), Paint(Paint.FILTER_BITMAP_FLAG))
                                        } else {
                                            page.canvas.drawBitmap(bmp, 0f, 0f, null)
                                        }
                                        pdf.finishPage(page)
                                        bmp.recycle()
                                        withContext(Dispatchers.Main) { progress = (i + 1f) / images.size }
                                    }
                                    val tmp = File(context.cacheDir, "images_${System.nanoTime()}.pdf")
                                    tmp.outputStream().use { pdf.writeTo(it) }
                                    pdf.close()
                                    val saved = Files.savePdf(context, tmp, images.first().name.substringBeforeLast('.'))
                                    tmp.delete()
                                    saved
                                }
                            }
                            working = false
                            res.fold(onSuccess = { result = it }, onFailure = { error = it.message ?: "Couldn't create the PDF." })
                        }
                    })

                    result?.let { ResultCard("PDF created", "${images.size} pages · Downloads/ReShape", it, "application/pdf") }
                }
                Spacer(Modifier.height(16.dp))
            }
            if (working) ProcessingOverlay("Building PDF…", progress)
        }
    }
}

@Composable
internal fun ImageRow(img: PickedImage, onUp: () -> Unit, onDown: () -> Unit, onRemove: () -> Unit, upEnabled: Boolean, downEnabled: Boolean) {
    val thumb = rememberImageThumb(img.uri, 160)
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceVariant).padding(10.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (thumb != null) {
            Image(thumb.asImageBitmap(), null, Modifier.size(46.dp).clip(MaterialTheme.shapes.extraSmall), contentScale = ContentScale.Crop)
        } else ThumbPlaceholder(Modifier.size(46.dp).clip(MaterialTheme.shapes.extraSmall))
        Column(Modifier.weight(1f)) {
            Text(img.name, style = MaterialTheme.typography.bodyMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Text("${img.width} × ${img.height}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        MiniIconButton(Icons.Rounded.ArrowUpward, "Move up", upEnabled, onUp)
        MiniIconButton(Icons.Rounded.ArrowDownward, "Move down", downEnabled, onDown)
        MiniIconButton(Icons.Rounded.Close, "Remove", onClick = onRemove)
    }
}

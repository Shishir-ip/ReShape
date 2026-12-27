/*
 * ReShape — Copyright (c) 2026 Shishir (github.com/Shishir-ip). All rights reserved.
 */
package com.shishir.reshape.ui.tools

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.shishir.reshape.core.*
import com.shishir.reshape.ui.components.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ImageConvertScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val defaults = Prefs.state.collectAsState().value

    var images by remember { mutableStateOf(listOf<PickedImage>()) }
    var format by remember { mutableStateOf(if (defaults.defaultFormat == "PNG") "JPG" else defaults.defaultFormat) }
    var quality by remember { mutableStateOf(defaults.defaultQuality.toFloat()) }
    var working by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var error by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<Pair<Int, Uri>?>(null) }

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
        topBar = { ToolTopBar("Convert Image", onBack = onBack) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Box(Modifier.padding(padding)) {
            ToolBody {
                PickDualCard(
                    if (images.isEmpty()) "Choose images" else "Add more images",
                    "Gallery or camera · batch convert PNG, JPG, WebP",
                    onGallery = { picker.launch(arrayOf("image/*")) },
                    onCamera = { val u = Files.newCameraUri(context); cameraUri = u; camera.launch(u) },
                )

                if (images.isNotEmpty()) {
                    SectionCard("${images.size} ${if (images.size == 1) "image" else "images"}") {
                        images.forEachIndexed { index, img ->
                            FileRow(img.name, "${img.width} × ${img.height}") {
                                MiniIconButton(Icons.Rounded.Close, "Remove") { images = images.filterIndexed { i, _ -> i != index } }
                            }
                        }
                    }

                    SectionCard("Convert to") {
                        Segmented(listOf("PNG", "JPG", "WebP"), format) { format = it }
                        if (format != "PNG") {
                            SliderRow("Quality", quality, 10f..100f, valueText = "${quality.toInt()}%") { quality = it }
                            Text("Lower quality means smaller files.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            Text("PNG is lossless — best for graphics and text.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    ErrorNote(error)

                    PrimaryButton("Convert ${images.size} ${if (images.size == 1) "image" else "images"}", loading = working, icon = Icons.Rounded.SwapHoriz, onClick = {
                        working = true; error = null; result = null; progress = 0f
                        scope.launch {
                            val res = runCatching {
                                withContext(Dispatchers.IO) {
                                    var first: Uri? = null
                                    images.forEachIndexed { i, img ->
                                        val bmp = ImageOps.decodeFull(context, img.uri)
                                        val saved = Files.saveImage(context, bmp, img.name, ImageOps.formatOf(format), quality.toInt())
                                        bmp.recycle()
                                        if (first == null) first = saved
                                        withContext(Dispatchers.Main) { progress = (i + 1f) / images.size }
                                    }
                                    images.size to first!!
                                }
                            }
                            working = false
                            res.fold(onSuccess = { result = it }, onFailure = { error = it.message ?: "Conversion failed." })
                        }
                    })

                    result?.let { (count, firstUri) ->
                        ResultCard("$count ${if (count == 1) "image" else "images"} converted", "Pictures/ReShape", firstUri, ImageOps.mimeOf(format))
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
            if (working) ProcessingOverlay("Converting…", progress)
        }
    }
}

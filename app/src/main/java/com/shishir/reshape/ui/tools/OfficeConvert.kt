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
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Slideshow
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
import java.io.File

enum class OfficeKind(val title: String, val ext: String, val mime: String, val hint: String) {
    DOCX("DOCX to PDF", "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "Word documents converted on-device"),
    PPTX("PPTX to PDF", "pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation", "Each slide becomes a PDF page"),
}

@Composable
fun OfficeConvertScreen(kind: OfficeKind, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var uri by remember { mutableStateOf<Uri?>(null) }
    var fileName by remember { mutableStateOf("") }
    var fileSize by remember { mutableStateOf(0L) }
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<Uri?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { picked ->
        if (picked != null) {
            val name = Files.displayName(context, picked)
            if (!name.lowercase().endsWith(".${kind.ext}")) {
                error = "Please choose a .${kind.ext} file."
                return@rememberLauncherForActivityResult
            }
            runCatching { context.contentResolver.takePersistableUriPermission(picked, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            uri = picked; fileName = name; fileSize = Files.fileSize(context, picked)
            result = null; error = null
        }
    }

    Scaffold(
        topBar = { ToolTopBar(kind.title, onBack = onBack) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Box(Modifier.padding(padding)) {
            ToolBody {
                if (uri == null) {
                    PickCard("Choose a .${kind.ext} file", kind.hint, if (kind == OfficeKind.DOCX) Icons.Rounded.Description else Icons.Rounded.Slideshow) {
                        picker.launch(arrayOf(kind.mime, "application/octet-stream"))
                    }
                } else {
                    FileRow(fileName, Files.formatSize(fileSize), if (kind == OfficeKind.DOCX) Icons.Rounded.Description else Icons.Rounded.Slideshow) {
                        MiniIconButton(Icons.Rounded.SwapHoriz, "Change file") { picker.launch(arrayOf(kind.mime, "application/octet-stream")) }
                    }

                    SectionCard("How it works") {
                        Text(
                            if (kind == OfficeKind.DOCX)
                                "Text, headings and images are converted entirely on your device. Complex layouts (columns, tables, shapes) may look simpler in the PDF."
                            else
                                "Slide text and images are placed on PDF pages matching the slide size. Animations and advanced effects are not included.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    ErrorNote(error)

                    PrimaryButton("Convert to PDF", loading = working, icon = Icons.Rounded.PictureAsPdf, onClick = {
                        working = true; error = null; result = null
                        scope.launch {
                            val res = runCatching {
                                withContext(Dispatchers.IO) {
                                    val tmp = File(context.cacheDir, "office_${System.nanoTime()}.pdf")
                                    if (kind == OfficeKind.DOCX) OfficeOps.docxToPdf(context, uri!!, tmp)
                                    else OfficeOps.pptxToPdf(context, uri!!, tmp)
                                    val saved = Files.savePdf(context, tmp, fileName)
                                    tmp.delete()
                                    saved
                                }
                            }
                            working = false
                            res.fold(onSuccess = { result = it }, onFailure = { error = it.message ?: "Conversion failed." })
                        }
                    })

                    result?.let { ResultCard("PDF created", "Downloads/ReShape", it, "application/pdf") }
                }
                Spacer(Modifier.height(16.dp))
            }
            if (working) ProcessingOverlay("Converting…", null)
        }
    }
}

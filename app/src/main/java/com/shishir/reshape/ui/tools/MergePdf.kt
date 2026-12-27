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
import androidx.compose.material.icons.rounded.*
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

internal data class PickedPdf(val uri: Uri, val name: String, val pages: Int)

@Composable
fun MergePdfScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var pdfs by remember { mutableStateOf(listOf<PickedPdf>()) }
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<Uri?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { picked ->
        if (picked.isNotEmpty()) {
            scope.launch {
                val added = withContext(Dispatchers.IO) {
                    picked.mapNotNull { u ->
                        runCatching {
                            runCatching { context.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                            PickedPdf(u, Files.displayName(context, u), PdfOps.pageCount(context, u))
                        }.getOrNull()
                    }
                }
                if (added.isEmpty()) error = "Couldn't read the selected PDFs."
                pdfs = pdfs + added
                result = null
            }
        }
    }

    Scaffold(
        topBar = { ToolTopBar("Merge PDF", onBack = onBack) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Box(Modifier.padding(padding)) {
            ToolBody {
                PickCard(
                    if (pdfs.isEmpty()) "Choose PDFs" else "Add more PDFs",
                    "Pick two or more · they merge in the order shown",
                    Icons.Rounded.MergeType,
                ) { picker.launch(arrayOf("application/pdf")) }

                if (pdfs.isNotEmpty()) {
                    SectionCard("${pdfs.size} files · ${pdfs.sumOf { it.pages }} pages total") {
                        pdfs.forEachIndexed { index, pdf ->
                            FileRow(pdf.name, "${pdf.pages} pages", Icons.Rounded.PictureAsPdf) {
                                MiniIconButton(Icons.Rounded.ArrowUpward, "Move up", index > 0) {
                                    if (index > 0) pdfs = pdfs.toMutableList().also { it.add(index - 1, it.removeAt(index)) }
                                }
                                MiniIconButton(Icons.Rounded.ArrowDownward, "Move down", index < pdfs.lastIndex) {
                                    if (index < pdfs.lastIndex) pdfs = pdfs.toMutableList().also { it.add(index + 1, it.removeAt(index)) }
                                }
                                MiniIconButton(Icons.Rounded.Close, "Remove") { pdfs = pdfs.filterIndexed { i, _ -> i != index } }
                            }
                        }
                    }

                    ErrorNote(error)

                    PrimaryButton("Merge into one PDF", enabled = pdfs.size >= 2, loading = working, icon = Icons.Rounded.MergeType, onClick = {
                        working = true; error = null; result = null
                        scope.launch {
                            val res = runCatching {
                                withContext(Dispatchers.IO) {
                                    val tmp = File(context.cacheDir, "merge_${System.nanoTime()}.pdf")
                                    PdfOps.merge(context, pdfs.map { it.uri }, tmp)
                                    val saved = Files.savePdf(context, tmp, "merged_${pdfs.first().name}")
                                    tmp.delete()
                                    saved
                                }
                            }
                            working = false
                            res.fold(onSuccess = { result = it }, onFailure = { error = it.message ?: "Merge failed." })
                        }
                    })
                    if (pdfs.size < 2) Text("Add at least two PDFs to merge.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    result?.let { ResultCard("PDFs merged", "${pdfs.sumOf { p -> p.pages }} pages · Downloads/ReShape", it, "application/pdf") }
                }
                Spacer(Modifier.height(16.dp))
            }
            if (working) ProcessingOverlay("Merging…", null)
        }
    }
}

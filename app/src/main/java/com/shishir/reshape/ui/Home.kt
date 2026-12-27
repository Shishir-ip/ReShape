@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

/*
 * ReShape — Copyright (c) 2026 Shishir (github.com/Shishir-ip). All rights reserved.
 */
package com.shishir.reshape.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.shishir.reshape.R
import com.shishir.reshape.core.Prefs
import com.shishir.reshape.core.nav
import kotlinx.coroutines.delay

private data class Tool(val route: String, val icon: ImageVector, val title: String, val desc: String)

private val tools = listOf(
    Tool(Routes.SCAN, Icons.Rounded.DocumentScanner, "Scan Document", "Camera scan with auto edge detection"),
    Tool(Routes.EDIT, Icons.Rounded.Tune, "Edit Image", "Crop, filters, drawing and rotate"),
    Tool(Routes.PDF_IMAGES, Icons.Rounded.PhotoLibrary, "PDF to Images", "Export pages as PNG, JPG or WebP"),
    Tool(Routes.IMAGES_PDF, Icons.Rounded.PictureAsPdf, "Images to PDF", "Combine photos into one PDF"),
    Tool(Routes.RESIZE, Icons.Rounded.AspectRatio, "Resize Image", "Exact dimensions or percentage"),
    Tool(Routes.CONVERT, Icons.Rounded.SwapHoriz, "Convert Image", "PNG · JPG · WebP with compression"),
    Tool(Routes.DOCX_PDF, Icons.Rounded.Description, "DOCX to PDF", "Word documents to PDF"),
    Tool(Routes.PPTX_PDF, Icons.Rounded.Slideshow, "PPTX to PDF", "Slides to PDF pages"),
    Tool(Routes.MERGE, Icons.Rounded.MergeType, "Merge PDF", "Join several PDFs in order"),
    Tool(Routes.ORGANIZE, Icons.Rounded.Layers, "Organize PDF", "Reorder, extract or remove pages"),
)

@Composable
fun HomeScreen(nav: NavController) {
    val haptic = LocalHapticFeedback.current
    val animations = Prefs.state.collectAsState().value.animations

    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.ic_logo_full), null, Modifier.size(34.dp))
            Spacer(Modifier.width(10.dp))
            Text("ReShape", fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconButton(onClick = { haptic.nav(); nav.navigate(Routes.SETTINGS) }) {
                Icon(Icons.Rounded.Settings, "Settings", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(22.dp))
        Text("Your files, reshaped.", fontSize = 27.sp, fontWeight = FontWeight.Bold, lineHeight = 33.sp)
        Spacer(Modifier.height(6.dp))
        Text(
            "Convert, resize and organize — fast, private, right on your device.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))

        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val columns = (maxWidth / 175.dp).toInt().coerceIn(2, 4)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                tools.chunked(columns).forEachIndexed { rowIdx, rowTools ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        rowTools.forEachIndexed { colIdx, tool ->
                            val index = rowIdx * columns + colIdx
                            ToolCard(tool, index, animations, Modifier.weight(1f)) {
                                haptic.nav()
                                nav.navigate(tool.route)
                            }
                        }
                        repeat(columns - rowTools.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun ToolCard(tool: Tool, index: Int, animations: Boolean, modifier: Modifier, onClick: () -> Unit) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (animations) delay(60L * index) else delay(0)
        visible = true
    }
    val alpha by animateFloatAsState(if (visible) 1f else 0f, tween(if (animations) 320 else 0), label = "cardAlpha")
    val shift by animateFloatAsState(if (visible) 0f else 26f, tween(if (animations) 320 else 0), label = "cardShift")

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(if (pressed) 0.96f else 1f, label = "pressScale")

    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.scale(pressScale).graphicsLayer { this.alpha = alpha; translationY = shift },
    ) {
        Column(Modifier.padding(16.dp).heightIn(min = 118.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.primaryContainer) {
                Icon(tool.icon, null, Modifier.padding(9.dp).size(22.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(tool.title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text(tool.desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 16.sp)
            }
        }
    }
}

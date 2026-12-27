/*
 * ReShape — Copyright (c) 2026 Shishir (github.com/Shishir-ip). All rights reserved.
 */
package com.shishir.reshape.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.shishir.reshape.core.InkPath
import com.shishir.reshape.core.nav
import com.shishir.reshape.core.tap
import kotlin.math.hypot

/** Card offering both gallery pick and camera capture. */
@Composable
fun PickDualCard(title: String, hint: String, onGallery: () -> Unit, onCamera: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
            Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { haptic.tap(); onGallery() }, Modifier.weight(1f), shape = MaterialTheme.shapes.small) {
                    Icon(Icons.Rounded.PhotoLibrary, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Gallery")
                }
                OutlinedButton(onClick = { haptic.tap(); onCamera() }, Modifier.weight(1f), shape = MaterialTheme.shapes.small) {
                    Icon(Icons.Rounded.PhotoCamera, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Camera")
                }
            }
        }
    }
}

/** Draggable 4-corner document outline with a magnifier while adjusting. */
@Composable
fun QuadOverlay(bitmap: Bitmap, points: List<Offset>, onPointsChange: (List<Offset>) -> Unit) {
    val haptic = LocalHapticFeedback.current
    val primary = MaterialTheme.colorScheme.primary
    val density = LocalDensity.current
    val currentPoints by rememberUpdatedState(points)
    val currentChange by rememberUpdatedState(onPointsChange)
    var active by remember { mutableStateOf(-1) }
    val handleR = with(density) { 11.dp.toPx() }
    val grabR = with(density) { 44.dp.toPx() }
    val imgBitmap = remember(bitmap) { bitmap.asImageBitmap() }

    Box(Modifier.fillMaxWidth().aspectRatio(bitmap.width.toFloat() / bitmap.height)) {
        Image(imgBitmap, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        Canvas(Modifier.fillMaxSize().pointerInput(bitmap) {
            detectDragGestures(
                onDragStart = { pos ->
                    val w = size.width.toFloat(); val h = size.height.toFloat()
                    var best = -1; var bestD = grabR
                    currentPoints.forEachIndexed { i, p ->
                        val d = hypot(p.x * w - pos.x, p.y * h - pos.y)
                        if (d < bestD) { bestD = d; best = i }
                    }
                    active = best
                    if (best >= 0) haptic.tap()
                },
                onDragEnd = { active = -1 },
                onDragCancel = { active = -1 },
                onDrag = { change, _ ->
                    if (active >= 0) {
                        change.consume()
                        val w = size.width.toFloat(); val h = size.height.toFloat()
                        val np = currentPoints.toMutableList()
                        np[active] = Offset(
                            (change.position.x / w).coerceIn(0f, 1f),
                            (change.position.y / h).coerceIn(0f, 1f),
                        )
                        currentChange(np)
                    }
                },
            )
        }) {
            val w = size.width; val h = size.height
            val pts = points.map { Offset(it.x * w, it.y * h) }
            val path = Path().apply {
                moveTo(pts[0].x, pts[0].y)
                for (i in 1..3) lineTo(pts[i].x, pts[i].y)
                close()
            }
            drawPath(path, primary.copy(alpha = 0.10f))
            drawPath(path, primary, style = Stroke(width = 2.5.dp.toPx()))
            pts.forEachIndexed { i, p ->
                drawCircle(Color.White, if (i == active) handleR * 1.35f else handleR, p)
                drawCircle(primary, if (i == active) handleR * 1.35f else handleR, p, style = Stroke(3.dp.toPx()))
            }
            // magnifier while dragging
            if (active >= 0) {
                val p = currentPoints[active]
                val cx = (p.x * bitmap.width).toInt()
                val cy = (p.y * bitmap.height).toInt()
                val srcHalf = 48
                val sx = (cx - srcHalf).coerceIn(0, (bitmap.width - srcHalf * 2).coerceAtLeast(0))
                val sy = (cy - srcHalf).coerceIn(0, (bitmap.height - srcHalf * 2).coerceAtLeast(0))
                val sw = minOf(srcHalf * 2, bitmap.width)
                val sh = minOf(srcHalf * 2, bitmap.height)
                val magR = 52.dp.toPx()
                val center = Offset(w / 2f, magR + 12.dp.toPx())
                val clip = Path().apply { addOval(Rect(center.x - magR, center.y - magR, center.x + magR, center.y + magR)) }
                drawContext.canvas.save()
                drawContext.canvas.clipPath(clip)
                drawImage(
                    imgBitmap,
                    srcOffset = IntOffset(sx, sy), srcSize = IntSize(sw, sh),
                    dstOffset = IntOffset((center.x - magR).toInt(), (center.y - magR).toInt()),
                    dstSize = IntSize((magR * 2).toInt(), (magR * 2).toInt()),
                )
                drawContext.canvas.restore()
                drawCircle(Color.White, magR, center, style = Stroke(3.dp.toPx()))
                drawCircle(primary, magR, center, style = Stroke(1.5.dp.toPx()))
                drawLine(primary, Offset(center.x - 10.dp.toPx(), center.y), Offset(center.x + 10.dp.toPx(), center.y), 1.5.dp.toPx())
                drawLine(primary, Offset(center.x, center.y - 10.dp.toPx()), Offset(center.x, center.y + 10.dp.toPx()), 1.5.dp.toPx())
            }
        }
    }
}

/** Draggable rectangular crop overlay (normalized rect). */
@Composable
fun CropRectOverlay(bitmap: Bitmap, rect: Rect, onRectChange: (Rect) -> Unit) {
    val haptic = LocalHapticFeedback.current
    val primary = MaterialTheme.colorScheme.primary
    val currentRect by rememberUpdatedState(rect)
    val currentChange by rememberUpdatedState(onRectChange)
    var active by remember { mutableStateOf(-1) }
    val grabR = with(LocalDensity.current) { 44.dp.toPx() }

    Box(Modifier.fillMaxWidth().aspectRatio(bitmap.width.toFloat() / bitmap.height)) {
        Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        Canvas(Modifier.fillMaxSize().pointerInput(bitmap) {
            detectDragGestures(
                onDragStart = { pos ->
                    val w = size.width.toFloat(); val h = size.height.toFloat()
                    val r = currentRect
                    val corners = listOf(
                        Offset(r.left * w, r.top * h), Offset(r.right * w, r.top * h),
                        Offset(r.right * w, r.bottom * h), Offset(r.left * w, r.bottom * h),
                    )
                    var best = -1; var bestD = grabR
                    corners.forEachIndexed { i, p ->
                        val d = hypot(p.x - pos.x, p.y - pos.y)
                        if (d < bestD) { bestD = d; best = i }
                    }
                    active = best
                    if (best >= 0) haptic.tap()
                },
                onDragEnd = { active = -1 },
                onDragCancel = { active = -1 },
                onDrag = { change, _ ->
                    if (active >= 0) {
                        change.consume()
                        val w = size.width.toFloat(); val h = size.height.toFloat()
                        val nx = (change.position.x / w).coerceIn(0f, 1f)
                        val ny = (change.position.y / h).coerceIn(0f, 1f)
                        val r = currentRect
                        val minSize = 0.05f
                        val nr = when (active) {
                            0 -> Rect(nx.coerceAtMost(r.right - minSize), ny.coerceAtMost(r.bottom - minSize), r.right, r.bottom)
                            1 -> Rect(r.left, ny.coerceAtMost(r.bottom - minSize), nx.coerceAtLeast(r.left + minSize), r.bottom)
                            2 -> Rect(r.left, r.top, nx.coerceAtLeast(r.left + minSize), ny.coerceAtLeast(r.top + minSize))
                            else -> Rect(nx.coerceAtMost(r.right - minSize), r.top, r.right, ny.coerceAtLeast(r.top + minSize))
                        }
                        currentChange(nr)
                    }
                },
            )
        }) {
            val w = size.width; val h = size.height
            val l = rect.left * w; val t = rect.top * h; val r = rect.right * w; val b = rect.bottom * h
            val dim = Color.Black.copy(alpha = 0.5f)
            drawRect(dim, androidx.compose.ui.geometry.Offset.Zero, androidx.compose.ui.geometry.Size(w, t))
            drawRect(dim, Offset(0f, b), androidx.compose.ui.geometry.Size(w, h - b))
            drawRect(dim, Offset(0f, t), androidx.compose.ui.geometry.Size(l, b - t))
            drawRect(dim, Offset(r, t), androidx.compose.ui.geometry.Size(w - r, b - t))
            drawRect(primary, Offset(l, t), androidx.compose.ui.geometry.Size(r - l, b - t), style = Stroke(2.dp.toPx()))
            // rule-of-thirds guides
            val guide = Color.White.copy(alpha = 0.35f)
            for (i in 1..2) {
                drawLine(guide, Offset(l + (r - l) * i / 3, t), Offset(l + (r - l) * i / 3, b), 1.dp.toPx())
                drawLine(guide, Offset(l, t + (b - t) * i / 3), Offset(r, t + (b - t) * i / 3), 1.dp.toPx())
            }
            val corners = listOf(Offset(l, t), Offset(r, t), Offset(r, b), Offset(l, b))
            corners.forEachIndexed { i, p ->
                drawCircle(Color.White, if (i == active) 13.dp.toPx() else 10.dp.toPx(), p)
                drawCircle(primary, if (i == active) 13.dp.toPx() else 10.dp.toPx(), p, style = Stroke(3.dp.toPx()))
            }
        }
    }
}

/** Freehand drawing layer over an image. Paths are normalized. */
@Composable
fun InkLayer(
    bitmap: Bitmap,
    paths: List<InkPath>,
    color: Int,
    widthFraction: Float,
    onPathsChange: (List<InkPath>) -> Unit,
) {
    val currentPaths by rememberUpdatedState(paths)
    val currentChange by rememberUpdatedState(onPathsChange)
    val currentColor by rememberUpdatedState(color)
    val currentWidth by rememberUpdatedState(widthFraction)
    var drawing by remember { mutableStateOf<List<Pair<Float, Float>>?>(null) }

    Box(Modifier.fillMaxWidth().aspectRatio(bitmap.width.toFloat() / bitmap.height)) {
        Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        Canvas(Modifier.fillMaxSize().pointerInput(bitmap) {
            detectDragGestures(
                onDragStart = { pos ->
                    drawing = listOf((pos.x / size.width) to (pos.y / size.height))
                },
                onDragEnd = {
                    drawing?.let { if (it.size >= 2) currentChange(currentPaths + InkPath(it, currentColor, currentWidth)) }
                    drawing = null
                },
                onDragCancel = { drawing = null },
                onDrag = { change, _ ->
                    change.consume()
                    val d = drawing
                    if (d != null) drawing = d + ((change.position.x / size.width) to (change.position.y / size.height))
                },
            )
        }) {
            val w = size.width; val h = size.height
            fun drawInk(p: InkPath) {
                if (p.points.size < 2) return
                val path = Path().apply {
                    moveTo(p.points[0].first * w, p.points[0].second * h)
                    for (i in 1 until p.points.size) lineTo(p.points[i].first * w, p.points[i].second * h)
                }
                drawPath(path, Color(p.color), style = Stroke(width = (p.widthFraction * w).coerceAtLeast(1f), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            }
            paths.forEach(::drawInk)
            drawing?.let { drawInk(InkPath(it, color, widthFraction)) }
        }
    }
}

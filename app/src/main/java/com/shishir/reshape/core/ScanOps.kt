/*
 * ReShape — Copyright (c) 2026 Shishir (github.com/Shishir-ip). All rights reserved.
 *
 * On-device document scanning engine: edge detection, perspective crop and
 * scan filters. Scan flow inspired by mayuce/AndroidDocumentScanner (MIT),
 * implemented natively without OpenCV to keep the app small and fast.
 */
package com.shishir.reshape.core

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class ScanFilter(val label: String) {
    ORIGINAL("Original"), ENHANCE("Enhance"), BW("B & W"), GRAY("Grayscale")
}

/** Normalized (0..1) freehand stroke. Width is a fraction of image width. */
data class InkPath(val points: List<Pair<Float, Float>>, val color: Int, val widthFraction: Float)

object ScanOps {

    // ---------- document edge detection ----------

    /** Returns 8 floats: TL, TR, BR, BL in normalized coordinates. Falls back to an inset rectangle. */
    fun detectCorners(src: Bitmap): FloatArray {
        val fallback = floatArrayOf(0.06f, 0.06f, 0.94f, 0.06f, 0.94f, 0.94f, 0.06f, 0.94f)
        val scale = 420f / max(src.width, src.height)
        val small = if (scale < 1f)
            Bitmap.createScaledBitmap(src, max(1, (src.width * scale).toInt()), max(1, (src.height * scale).toInt()), true)
        else src
        val w = small.width; val h = small.height
        if (w < 40 || h < 40) return fallback
        val px = IntArray(w * h)
        small.getPixels(px, 0, w, 0, 0, w, h)
        if (small != src) small.recycle()

        val gray = IntArray(w * h) { i ->
            val c = px[i]
            (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000
        }
        // box blur (separable, radius 1)
        val tmp = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            var s = 0; var n = 0
            for (dx in -1..1) { val xx = x + dx; if (xx in 0 until w) { s += gray[y * w + xx]; n++ } }
            tmp[y * w + x] = s / n
        }
        val blur = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            var s = 0; var n = 0
            for (dy in -1..1) { val yy = y + dy; if (yy in 0 until h) { s += tmp[yy * w + x]; n++ } }
            blur[y * w + x] = s / n
        }
        // Sobel magnitude
        val mag = IntArray(w * h)
        var sum = 0L
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            val gx = -blur[i - w - 1] - 2 * blur[i - 1] - blur[i + w - 1] + blur[i - w + 1] + 2 * blur[i + 1] + blur[i + w + 1]
            val gy = -blur[i - w - 1] - 2 * blur[i - w] - blur[i - w + 1] + blur[i + w - 1] + 2 * blur[i + w] + blur[i + w + 1]
            val m = abs(gx) + abs(gy)
            mag[i] = m
            sum += m
        }
        val mean = sum.toDouble() / (w * h)
        var varSum = 0.0
        for (m in mag) { val d = m - mean; varSum += d * d }
        val std = sqrt(varSum / (w * h))
        val thr = mean + std * 1.2

        val pts = ArrayList<Pair<Int, Int>>(4096)
        for (y in 2 until h - 2) for (x in 2 until w - 2) {
            if (mag[y * w + x] > thr) pts.add(x to y)
        }
        if (pts.size < 60) return fallback

        val hull = convexHull(pts)
        if (hull.size < 4) return fallback
        var tl = hull[0]; var tr = hull[0]; var br = hull[0]; var bl = hull[0]
        for (p in hull) {
            if (p.first + p.second < tl.first + tl.second) tl = p
            if (p.first - p.second > tr.first - tr.second) tr = p
            if (p.first + p.second > br.first + br.second) br = p
            if (p.first - p.second < bl.first - bl.second) bl = p
        }
        val quad = listOf(tl, tr, br, bl)
        if (quad.distinct().size < 4) return fallback
        val area = polygonArea(quad)
        if (area < 0.12 * w * h || area > 0.985 * w * h) return fallback

        fun norm(p: Pair<Int, Int>) = Pair(
            (p.first.toFloat() / w).coerceIn(0.005f, 0.995f),
            (p.second.toFloat() / h).coerceIn(0.005f, 0.995f),
        )
        val n = quad.map(::norm)
        return floatArrayOf(n[0].first, n[0].second, n[1].first, n[1].second, n[2].first, n[2].second, n[3].first, n[3].second)
    }

    private fun convexHull(points: List<Pair<Int, Int>>): List<Pair<Int, Int>> {
        val sorted = points.sortedWith(compareBy({ it.first }, { it.second }))
        fun cross(o: Pair<Int, Int>, a: Pair<Int, Int>, b: Pair<Int, Int>): Long =
            (a.first - o.first).toLong() * (b.second - o.second) - (a.second - o.second).toLong() * (b.first - o.first)
        val lower = ArrayList<Pair<Int, Int>>()
        for (p in sorted) {
            while (lower.size >= 2 && cross(lower[lower.size - 2], lower[lower.size - 1], p) <= 0) lower.removeAt(lower.size - 1)
            lower.add(p)
        }
        val upper = ArrayList<Pair<Int, Int>>()
        for (p in sorted.asReversed()) {
            while (upper.size >= 2 && cross(upper[upper.size - 2], upper[upper.size - 1], p) <= 0) upper.removeAt(upper.size - 1)
            upper.add(p)
        }
        lower.removeAt(lower.size - 1)
        upper.removeAt(upper.size - 1)
        return lower + upper
    }

    private fun polygonArea(pts: List<Pair<Int, Int>>): Double {
        var s = 0L
        for (i in pts.indices) {
            val a = pts[i]; val b = pts[(i + 1) % pts.size]
            s += a.first.toLong() * b.second - b.first.toLong() * a.second
        }
        return abs(s) / 2.0
    }

    // ---------- perspective crop ----------

    /** Perspective-corrects the quad (normalized TL,TR,BR,BL) into a flat rectangle. */
    fun perspectiveCrop(src: Bitmap, corners: FloatArray): Bitmap {
        val sw = src.width; val sh = src.height
        val sx = FloatArray(4) { corners[it * 2] * sw }
        val sy = FloatArray(4) { corners[it * 2 + 1] * sh }
        fun dist(ax: Float, ay: Float, bx: Float, by: Float) = sqrt((ax - bx) * (ax - bx) + (ay - by) * (ay - by))
        var outW = max(dist(sx[0], sy[0], sx[1], sy[1]), dist(sx[3], sy[3], sx[2], sy[2])).roundToInt().coerceAtLeast(16)
        var outH = max(dist(sx[0], sy[0], sx[3], sy[3]), dist(sx[1], sy[1], sx[2], sy[2])).roundToInt().coerceAtLeast(16)
        val cap = 2000f
        if (max(outW, outH) > cap) {
            val k = cap / max(outW, outH)
            outW = (outW * k).toInt().coerceAtLeast(16); outH = (outH * k).toInt().coerceAtLeast(16)
        }
        // homography: destination rect -> source quad
        val dx = floatArrayOf(0f, outW.toFloat(), outW.toFloat(), 0f)
        val dy = floatArrayOf(0f, 0f, outH.toFloat(), outH.toFloat())
        val a = Array(8) { DoubleArray(9) }
        for (i in 0 until 4) {
            val x = dx[i].toDouble(); val y = dy[i].toDouble()
            val u = sx[i].toDouble(); val v = sy[i].toDouble()
            a[i * 2] = doubleArrayOf(x, y, 1.0, 0.0, 0.0, 0.0, -u * x, -u * y, u)
            a[i * 2 + 1] = doubleArrayOf(0.0, 0.0, 0.0, x, y, 1.0, -v * x, -v * y, v)
        }
        val hcoef = solveLinear(a) ?: return Bitmap.createBitmap(src, 0, 0, sw, sh)
        val srcPx = IntArray(sw * sh)
        src.getPixels(srcPx, 0, sw, 0, 0, sw, sh)
        val outPx = IntArray(outW * outH)
        val h0 = hcoef[0]; val h1 = hcoef[1]; val h2 = hcoef[2]
        val h3 = hcoef[3]; val h4 = hcoef[4]; val h5 = hcoef[5]
        val h6 = hcoef[6]; val h7 = hcoef[7]
        for (y in 0 until outH) {
            for (x in 0 until outW) {
                val denom = h6 * x + h7 * y + 1.0
                val fx = ((h0 * x + h1 * y + h2) / denom).toFloat().coerceIn(0f, sw - 1.001f)
                val fy = ((h3 * x + h4 * y + h5) / denom).toFloat().coerceIn(0f, sh - 1.001f)
                val x0 = fx.toInt(); val y0 = fy.toInt()
                val tx = fx - x0; val ty = fy - y0
                val i00 = srcPx[y0 * sw + x0]
                val i10 = srcPx[y0 * sw + min(x0 + 1, sw - 1)]
                val i01 = srcPx[min(y0 + 1, sh - 1) * sw + x0]
                val i11 = srcPx[min(y0 + 1, sh - 1) * sw + min(x0 + 1, sw - 1)]
                outPx[y * outW + x] = bilinear(i00, i10, i01, i11, tx, ty)
            }
        }
        return Bitmap.createBitmap(outPx, outW, outH, Bitmap.Config.ARGB_8888)
    }

    private fun bilinear(c00: Int, c10: Int, c01: Int, c11: Int, tx: Float, ty: Float): Int {
        fun ch(shift: Int): Int {
            val a = (c00 shr shift) and 0xFF; val b = (c10 shr shift) and 0xFF
            val c = (c01 shr shift) and 0xFF; val d = (c11 shr shift) and 0xFF
            val top = a + (b - a) * tx; val bot = c + (d - c) * tx
            return (top + (bot - top) * ty).roundToInt().coerceIn(0, 255)
        }
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    private fun solveLinear(a: Array<DoubleArray>): DoubleArray? {
        val n = 8
        for (col in 0 until n) {
            var pivot = col
            for (r in col + 1 until n) if (abs(a[r][col]) > abs(a[pivot][col])) pivot = r
            if (abs(a[pivot][col]) < 1e-9) return null
            val t = a[col]; a[col] = a[pivot]; a[pivot] = t
            for (r in col + 1 until n) {
                val f = a[r][col] / a[col][col]
                for (c in col..n) a[r][c] -= f * a[col][c]
            }
        }
        val x = DoubleArray(n)
        for (r in n - 1 downTo 0) {
            var s = a[r][n]
            for (c in r + 1 until n) s -= a[r][c] * x[c]
            x[r] = s / a[r][r]
        }
        return x
    }

    // ---------- filters ----------

    fun applyFilter(src: Bitmap, filter: ScanFilter): Bitmap {
        if (filter == ScanFilter.ORIGINAL) return src
        val w = src.width; val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        when (filter) {
            ScanFilter.GRAY -> for (i in px.indices) {
                val c = px[i]
                val g = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000
                px[i] = (0xFF shl 24) or (g shl 16) or (g shl 8) or g
            }
            ScanFilter.BW -> adaptiveThreshold(px, w, h)
            ScanFilter.ENHANCE -> enhance(px)
            else -> {}
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    /** Integral-image adaptive threshold — the classic clean document look. */
    private fun adaptiveThreshold(px: IntArray, w: Int, h: Int) {
        val integral = LongArray((w + 1) * (h + 1))
        val gray = IntArray(w * h)
        for (y in 0 until h) {
            var rowSum = 0L
            for (x in 0 until w) {
                val c = px[y * w + x]
                val g = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000
                gray[y * w + x] = g
                rowSum += g
                integral[(y + 1) * (w + 1) + (x + 1)] = integral[y * (w + 1) + (x + 1)] + rowSum
            }
        }
        val r = max(8, w / 24)
        val c = 10
        for (y in 0 until h) {
            val y0 = max(0, y - r); val y1 = min(h - 1, y + r)
            for (x in 0 until w) {
                val x0 = max(0, x - r); val x1 = min(w - 1, x + r)
                val count = (x1 - x0 + 1).toLong() * (y1 - y0 + 1)
                val sum = integral[(y1 + 1) * (w + 1) + (x1 + 1)] - integral[y0 * (w + 1) + (x1 + 1)] -
                    integral[(y1 + 1) * (w + 1) + x0] + integral[y0 * (w + 1) + x0]
                val mean = sum / count
                val v = if (gray[y * w + x] < mean - c) 0 else 255
                px[y * w + x] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
            }
        }
    }

    /** Auto contrast stretch + gentle saturation boost. */
    private fun enhance(px: IntArray) {
        val histR = IntArray(256); val histG = IntArray(256); val histB = IntArray(256)
        for (c in px) { histR[Color.red(c)]++; histG[Color.green(c)]++; histB[Color.blue(c)]++ }
        val total = px.size
        fun bounds(hist: IntArray): Pair<Int, Int> {
            var lo = 0; var hi = 255; var acc = 0
            val lowCut = total / 200; val highCut = total - total / 200
            for (i in 0..255) { acc += hist[i]; if (acc <= lowCut) lo = i }
            acc = 0
            for (i in 0..255) { acc += hist[i]; if (acc < highCut) hi = i }
            if (hi - lo < 24) { lo = 0; hi = 255 }
            return lo to hi
        }
        val (lr, hr) = bounds(histR); val (lg, hg) = bounds(histG); val (lb, hb) = bounds(histB)
        fun stretch(v: Int, lo: Int, hi: Int) = ((v - lo) * 255f / (hi - lo)).roundToInt().coerceIn(0, 255)
        for (i in px.indices) {
            val c = px[i]
            var r = stretch(Color.red(c), lr, hr)
            var g = stretch(Color.green(c), lg, hg)
            var b = stretch(Color.blue(c), lb, hb)
            val gray = (r * 299 + g * 587 + b * 114) / 1000
            r = (gray + (r - gray) * 1.15f).roundToInt().coerceIn(0, 255)
            g = (gray + (g - gray) * 1.15f).roundToInt().coerceIn(0, 255)
            b = (gray + (b - gray) * 1.15f).roundToInt().coerceIn(0, 255)
            px[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
    }

    // ---------- drawing / rotation ----------

    fun flattenInk(base: Bitmap, paths: List<InkPath>): Bitmap {
        if (paths.isEmpty()) return base
        val out = base.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        for (p in paths) {
            if (p.points.size < 2) continue
            paint.color = p.color
            paint.strokeWidth = (p.widthFraction * out.width).coerceAtLeast(1f)
            val path = android.graphics.Path()
            path.moveTo(p.points[0].first * out.width, p.points[0].second * out.height)
            for (i in 1 until p.points.size) path.lineTo(p.points[i].first * out.width, p.points[i].second * out.height)
            canvas.drawPath(path, paint)
        }
        return out
    }

    fun rotate90(src: Bitmap): Bitmap {
        val m = Matrix().apply { postRotate(90f) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    fun cropRect(src: Bitmap, l: Float, t: Float, r: Float, b: Float): Bitmap {
        val x = (l * src.width).toInt().coerceIn(0, src.width - 2)
        val y = (t * src.height).toInt().coerceIn(0, src.height - 2)
        val w = ((r - l) * src.width).toInt().coerceIn(2, src.width - x)
        val h = ((b - t) * src.height).toInt().coerceIn(2, src.height - y)
        return Bitmap.createBitmap(src, x, y, w, h)
    }
}

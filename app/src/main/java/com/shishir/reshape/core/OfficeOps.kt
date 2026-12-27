/*
 * ReShape — Copyright (c) 2026 Shishir (github.com/Shishir-ip). All rights reserved.
 * Lightweight on-device DOCX / PPTX to PDF conversion (text + images).
 */
package com.shishir.reshape.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.AbsoluteSizeSpan
import android.text.style.StyleSpan
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.File
import java.util.zip.ZipInputStream

object OfficeOps {

    private const val EMU_PER_PT = 12700f

    // ---------- shared helpers ----------

    private fun readZip(context: Context, uri: Uri, accept: (String) -> Boolean): Map<String, ByteArray> {
        val map = HashMap<String, ByteArray>()
        context.contentResolver.openInputStream(uri)!!.use { input ->
            ZipInputStream(input.buffered()).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory && accept(entry.name)) map[entry.name] = zip.readBytes()
                    entry = zip.nextEntry
                }
            }
        }
        return map
    }

    private fun parser(bytes: ByteArray): XmlPullParser =
        Xml.newPullParser().apply {
            // Match qualified tag/attribute names as written (w:p, a:t, w:val …),
            // which is how Word / PowerPoint / LibreOffice emit OOXML.
            runCatching { setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false) }
            setInput(ByteArrayInputStream(bytes), null)
        }

    private fun decodeImage(bytes: ByteArray, maxDim: Int = 2000): Bitmap? {
        val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, b)
        var sample = 1
        while (maxOf(b.outWidth, b.outHeight) / (sample * 2) >= maxDim) sample *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun parseRels(bytes: ByteArray?): Map<String, String> {
        if (bytes == null) return emptyMap()
        val map = HashMap<String, String>()
        val p = parser(bytes)
        while (p.eventType != XmlPullParser.END_DOCUMENT) {
            if (p.eventType == XmlPullParser.START_TAG && p.name == "Relationship") {
                val id = p.getAttributeValue(null, "Id")
                val target = p.getAttributeValue(null, "Target")
                if (id != null && target != null) map[id] = target
            }
            p.next()
        }
        return map
    }

    // ---------- DOCX ----------

    private sealed class DocBlock {
        class Text(val spans: SpannableStringBuilder, val align: Layout.Alignment) : DocBlock()
        class Image(val bytes: ByteArray, val widthPt: Float) : DocBlock()
    }

    private data class Run(val text: String, val bold: Boolean, val italic: Boolean, val sizePt: Float)

    fun docxToPdf(context: Context, uri: Uri, out: File) {
        val zip = readZip(context, uri) { it == "word/document.xml" || it == "word/_rels/document.xml.rels" || it.startsWith("word/media/") }
        val docXml = zip["word/document.xml"] ?: throw IllegalStateException("Not a valid .docx file")
        val rels = parseRels(zip["word/_rels/document.xml.rels"])
        val blocks = parseDocx(docXml, rels, zip)
        if (blocks.isEmpty()) throw IllegalStateException("No readable content found")

        val pdf = PdfDocument()
        val pageW = 595; val pageH = 842; val margin = 50f
        val contentW = (pageW - 2 * margin).toInt()
        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
        var y = margin
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f; color = Color.BLACK }

        fun newPage() {
            pdf.finishPage(page)
            pageNum++
            page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
            y = margin
        }

        for (block in blocks) {
            when (block) {
                is DocBlock.Text -> {
                    if (block.spans.isEmpty()) { y += 6f; continue }
                    val layout = StaticLayout.Builder.obtain(block.spans, 0, block.spans.length, paint, contentW)
                        .setAlignment(block.align).build()
                    if (y + layout.height > pageH - margin && y > margin) newPage()
                    val c = page.canvas
                    c.save(); c.translate(margin, y); layout.draw(c); c.restore()
                    y += layout.height + 6f
                    // A single paragraph taller than a page: split is rare; guard by continuing on fresh page
                    if (y > pageH - margin) newPage()
                }
                is DocBlock.Image -> {
                    val bmp = decodeImage(block.bytes) ?: continue
                    var w = minOf(block.widthPt, contentW.toFloat())
                    if (w <= 0) w = contentW.toFloat()
                    var h = w * bmp.height / bmp.width
                    if (h > pageH - 2 * margin) { h = pageH - 2 * margin; w = h * bmp.width / bmp.height }
                    if (y + h > pageH - margin && y > margin) newPage()
                    page.canvas.drawBitmap(bmp, null, RectF(margin, y, margin + w, y + h), Paint(Paint.FILTER_BITMAP_FLAG))
                    y += h + 8f
                    bmp.recycle()
                }
            }
        }
        pdf.finishPage(page)
        out.outputStream().use { pdf.writeTo(it) }
        pdf.close()
    }

    private fun parseDocx(xml: ByteArray, rels: Map<String, String>, zip: Map<String, ByteArray>): List<DocBlock> {
        val blocks = ArrayList<DocBlock>()
        val p = parser(xml)
        var align = Layout.Alignment.ALIGN_NORMAL
        var styleSize = 0f
        var runs = ArrayList<Run>()
        var bold = false; var italic = false; var size = 0f
        var inRun = false
        val text = StringBuilder()

        fun flushRun() {
            if (text.isNotEmpty()) {
                runs.add(Run(text.toString(), bold, italic, size))
                text.clear()
            }
        }
        fun flushParagraph() {
            flushRun()
            if (runs.isNotEmpty()) {
                val sb = SpannableStringBuilder()
                for (r in runs) {
                    val start = sb.length
                    sb.append(r.text)
                    val end = sb.length
                    val sz = if (r.sizePt > 0) r.sizePt else styleSize
                    if (sz > 0) sb.setSpan(AbsoluteSizeSpan(sz.toInt()), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    val isBold = r.bold || styleSize > 0
                    val style = when {
                        isBold && r.italic -> Typeface.BOLD_ITALIC
                        isBold -> Typeface.BOLD
                        r.italic -> Typeface.ITALIC
                        else -> Typeface.NORMAL
                    }
                    if (style != Typeface.NORMAL) sb.setSpan(StyleSpan(style), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                blocks.add(DocBlock.Text(sb, align))
            }
            runs = ArrayList(); align = Layout.Alignment.ALIGN_NORMAL; styleSize = 0f
        }

        while (p.eventType != XmlPullParser.END_DOCUMENT) {
            when (p.eventType) {
                XmlPullParser.START_TAG -> when (p.name) {
                    "w:p" -> { runs.clear(); align = Layout.Alignment.ALIGN_NORMAL; styleSize = 0f }
                    "w:jc" -> align = when (p.getAttributeValue(null, "w:val")) {
                        "center" -> Layout.Alignment.ALIGN_CENTER
                        "right", "end" -> Layout.Alignment.ALIGN_OPPOSITE
                        else -> Layout.Alignment.ALIGN_NORMAL
                    }
                    "w:pStyle" -> styleSize = when (p.getAttributeValue(null, "w:val")) {
                        "Title" -> 26f; "Heading1" -> 22f; "Heading2" -> 17f; "Heading3" -> 14f; else -> 0f
                    }
                    "w:r" -> { inRun = true; bold = false; italic = false; size = 0f }
                    "w:b" -> if (inRun && p.getAttributeValue(null, "w:val") != "0") bold = true
                    "w:i" -> if (inRun && p.getAttributeValue(null, "w:val") != "0") italic = true
                    "w:sz" -> if (inRun) size = (p.getAttributeValue(null, "w:val")?.toFloatOrNull() ?: 0f) / 2f
                    "w:t" -> text.append(p.nextText())
                    "w:br", "w:cr" -> text.append('\n')
                    "w:tab" -> text.append("    ")
                    "w:drawing", "w:pict" -> {
                        flushRun()
                        var embed: String? = null
                        var widthPt = 0f
                        val outer = p.name
                        var depth = 1
                        while (depth > 0) {
                            val ev = p.next()
                            if (ev == XmlPullParser.START_TAG) {
                                depth++
                                when (p.name) {
                                    "a:blip" -> embed = p.getAttributeValue(null, "r:embed")
                                    "v:imagedata" -> embed = p.getAttributeValue(null, "r:id")
                                    "wp:extent" -> widthPt = (p.getAttributeValue(null, "cx")?.toFloatOrNull() ?: 0f) / EMU_PER_PT
                                }
                            } else if (ev == XmlPullParser.END_TAG) depth--
                        }
                        val target = embed?.let { rels[it] }
                        val bytes = target?.let { zip["word/$it"] }
                        if (bytes != null) {
                            if (runs.isNotEmpty()) { blocks.add(DocBlock.Text(SpannableStringBuilder().apply {
                                for (r in runs) append(r.text)
                            }, align)); runs.clear() }
                            blocks.add(DocBlock.Image(bytes, widthPt))
                        }
                    }
                }
                XmlPullParser.END_TAG -> when (p.name) {
                    "w:r" -> { flushRun(); inRun = false }
                    "w:p" -> flushParagraph()
                }
            }
            p.next()
        }
        flushParagraph()
        return blocks
    }

    // ---------- PPTX ----------

    private data class SlideText(
        val x: Float, val y: Float, val w: Float, val h: Float,
        val spans: SpannableStringBuilder, val align: Layout.Alignment,
        val color: Int, val anchorCtr: Boolean, val baseSize: Float,
    )
    private data class SlideImage(val x: Float, val y: Float, val w: Float, val h: Float, val embed: String)

    fun pptxToPdf(context: Context, uri: Uri, out: File) {
        val zip = readZip(context, uri) {
            it == "ppt/presentation.xml" || it == "ppt/_rels/presentation.xml.rels" ||
                it.startsWith("ppt/slides/") || it.startsWith("ppt/media/")
        }
        val presXml = zip["ppt/presentation.xml"] ?: throw IllegalStateException("Not a valid .pptx file")
        val presRels = parseRels(zip["ppt/_rels/presentation.xml.rels"])

        var slideW = 960f; var slideH = 540f
        val slideOrder = ArrayList<String>()
        val p = parser(presXml)
        while (p.eventType != XmlPullParser.END_DOCUMENT) {
            if (p.eventType == XmlPullParser.START_TAG) when (p.name) {
                "p:sldSz" -> {
                    slideW = (p.getAttributeValue(null, "cx")?.toFloatOrNull() ?: 12192000f) / EMU_PER_PT
                    slideH = (p.getAttributeValue(null, "cy")?.toFloatOrNull() ?: 6858000f) / EMU_PER_PT
                }
                "p:sldId" -> p.getAttributeValue(null, "r:id")?.let { id ->
                    presRels[id]?.let { slideOrder.add("ppt/" + it.removePrefix("/ppt/").removePrefix("../")) }
                }
            }
            p.next()
        }
        if (slideOrder.isEmpty()) throw IllegalStateException("No slides found")

        val pdf = PdfDocument()
        val pw = slideW.toInt().coerceAtLeast(100); val ph = slideH.toInt().coerceAtLeast(100)
        slideOrder.forEachIndexed { idx, path ->
            val xml = zip[path] ?: return@forEachIndexed
            val relsPath = path.substringBeforeLast('/') + "/_rels/" + path.substringAfterLast('/') + ".rels"
            val rels = parseRels(zip[relsPath])
            val (texts, images) = parseSlide(xml)
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(pw, ph, idx + 1).create())
            val c = page.canvas
            c.drawColor(Color.WHITE)
            val baseDir = path.substringBeforeLast('/')
            for (img in images) {
                val target = rels[img.embed] ?: continue
                val mediaPath = normalizeMedia(baseDir, target)
                val bytes = zip[mediaPath] ?: continue
                val bmp = decodeImage(bytes) ?: continue
                c.drawBitmap(bmp, null, RectF(img.x, img.y, img.x + img.w, img.y + img.h), Paint(Paint.FILTER_BITMAP_FLAG))
                bmp.recycle()
            }
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
            for (t in texts) {
                if (t.spans.isEmpty() || t.w <= 4f) continue
                paint.textSize = t.baseSize
                paint.color = t.color
                val layout = StaticLayout.Builder.obtain(t.spans, 0, t.spans.length, paint, t.w.toInt().coerceAtLeast(1))
                    .setAlignment(t.align).build()
                var ty = t.y
                if (t.anchorCtr && layout.height < t.h) ty = t.y + (t.h - layout.height) / 2f
                c.save()
                c.clipRect(t.x - 2f, t.y - 2f, t.x + t.w + 4f, t.y + t.h + 4f)
                c.translate(t.x, ty)
                layout.draw(c)
                c.restore()
            }
            pdf.finishPage(page)
        }
        out.outputStream().use { pdf.writeTo(it) }
        pdf.close()
    }

    private fun normalizeMedia(baseDir: String, target: String): String {
        var t = target
        var base = baseDir
        while (t.startsWith("../")) { t = t.removePrefix("../"); base = base.substringBeforeLast('/', "") }
        return if (base.isEmpty()) t else "$base/$t"
    }

    private fun parseSlide(xml: ByteArray): Pair<List<SlideText>, List<SlideImage>> {
        val texts = ArrayList<SlideText>()
        val images = ArrayList<SlideImage>()
        val p = parser(xml)

        var x = 40f; var y = 40f; var w = 600f; var h = 100f; var hasXfrm = false
        var anchorCtr = false
        var inTxBody = false
        var spans = SpannableStringBuilder()
        var align = Layout.Alignment.ALIGN_NORMAL
        var bold = false; var size = 0; var color = Color.BLACK
        var paraStart = 0
        val runText = StringBuilder()
        var picEmbed: String? = null
        var fallbackY = 40f

        fun flushRun() {
            if (runText.isNotEmpty()) {
                val start = spans.length
                spans.append(runText)
                if (bold) spans.setSpan(StyleSpan(Typeface.BOLD), start, spans.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                if (size > 0) spans.setSpan(AbsoluteSizeSpan(size), start, spans.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                runText.clear()
            }
        }
        fun flushParagraph() {
            flushRun()
            if (spans.isNotEmpty() && spans.last() != '\n') spans.append('\n')
            paraStart = spans.length
        }
        fun emitText() {
            flushRun()
            val trimmed = if (spans.isNotEmpty() && spans.last() == '\n')
                SpannableStringBuilder(spans.subSequence(0, spans.length - 1)) else spans
            if (trimmed.isNotEmpty()) {
                val base = if (size > 0) size.toFloat() else 18f
                texts.add(SlideText(x, y, w, h, trimmed, align, color, anchorCtr, base))
            }
            spans = SpannableStringBuilder()
        }

        while (p.eventType != XmlPullParser.END_DOCUMENT) {
            when (p.eventType) {
                XmlPullParser.START_TAG -> when (p.name) {
                    "p:sp", "p:pic" -> {
                        x = 40f; y = fallbackY; w = 600f; h = 100f; hasXfrm = false
                        anchorCtr = false; align = Layout.Alignment.ALIGN_NORMAL
                        color = Color.BLACK; size = 0; bold = false
                        spans = SpannableStringBuilder(); picEmbed = null
                    }
                    "a:off" -> {
                        x = (p.getAttributeValue(null, "x")?.toFloatOrNull() ?: 0f) / EMU_PER_PT
                        y = (p.getAttributeValue(null, "y")?.toFloatOrNull() ?: 0f) / EMU_PER_PT
                        hasXfrm = true
                    }
                    "a:ext" -> {
                        val cx = p.getAttributeValue(null, "cx")?.toFloatOrNull()
                        val cy = p.getAttributeValue(null, "cy")?.toFloatOrNull()
                        if (cx != null && cy != null) { w = cx / EMU_PER_PT; h = cy / EMU_PER_PT }
                    }
                    "a:bodyPr" -> anchorCtr = p.getAttributeValue(null, "anchor") == "ctr"
                    "p:txBody" -> inTxBody = true
                    "a:pPr" -> align = when (p.getAttributeValue(null, "algn")) {
                        "ctr" -> Layout.Alignment.ALIGN_CENTER
                        "r" -> Layout.Alignment.ALIGN_OPPOSITE
                        else -> Layout.Alignment.ALIGN_NORMAL
                    }
                    "a:rPr", "a:defRPr" -> {
                        bold = p.getAttributeValue(null, "b") == "1"
                        size = (p.getAttributeValue(null, "sz")?.toIntOrNull() ?: 0) / 100
                    }
                    "a:solidFill" -> {
                        // read next srgbClr within this fill
                        var depth = 1
                        while (depth > 0) {
                            val ev = p.next()
                            if (ev == XmlPullParser.START_TAG) {
                                depth++
                                if (p.name == "a:srgbClr") {
                                    val hex = p.getAttributeValue(null, "val")
                                    if (hex != null && hex.length == 6) color = Color.parseColor("#$hex")
                                }
                            } else if (ev == XmlPullParser.END_TAG) depth--
                        }
                    }
                    "a:t" -> runText.append(p.nextText())
                    "a:br" -> { flushRun(); spans.append('\n') }
                    "a:blip" -> picEmbed = p.getAttributeValue(null, "r:embed")
                }
                XmlPullParser.END_TAG -> when (p.name) {
                    "a:p" -> if (inTxBody) flushParagraph()
                    "p:txBody" -> inTxBody = false
                    "p:sp" -> { emitText(); if (!hasXfrm) fallbackY = y + h + 12f else fallbackY = maxOf(fallbackY, y + h + 12f) }
                    "p:pic" -> {
                        val id = picEmbed
                        if (id != null) images.add(SlideImage(x, y, w, h, id))
                        fallbackY = maxOf(fallbackY, y + h + 12f)
                    }
                }
            }
            p.next()
        }
        return texts to images
    }
}

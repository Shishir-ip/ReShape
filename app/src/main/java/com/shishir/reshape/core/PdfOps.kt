/*
 * ReShape — Copyright (c) 2026 Shishir (github.com/Shishir-ip). All rights reserved.
 */
package com.shishir.reshape.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.File

object PdfOps {

    fun pageCount(context: Context, uri: Uri): Int =
        context.contentResolver.openFileDescriptor(uri, "r")!!.use { pfd ->
            PdfRenderer(pfd).use { it.pageCount }
        }

    /** Renders one page. scale 1 = 72 dpi, 2 = 144 dpi, 3 = 216 dpi. */
    fun renderPage(context: Context, uri: Uri, index: Int, scale: Float): Bitmap =
        context.contentResolver.openFileDescriptor(uri, "r")!!.use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                renderer.openPage(index).use { page ->
                    val w = (page.width * scale).toInt().coerceAtLeast(1)
                    val h = (page.height * scale).toInt().coerceAtLeast(1)
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(android.graphics.Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp
                }
            }
        }

    /** Renders a thumbnail whose width is ~targetWidth px. */
    fun renderThumb(context: Context, uri: Uri, index: Int, targetWidth: Int): Bitmap =
        context.contentResolver.openFileDescriptor(uri, "r")!!.use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                renderer.openPage(index).use { page ->
                    val scale = targetWidth.toFloat() / page.width
                    val bmp = Bitmap.createBitmap(
                        targetWidth.coerceAtLeast(1),
                        (page.height * scale).toInt().coerceAtLeast(1),
                        Bitmap.Config.ARGB_8888
                    )
                    bmp.eraseColor(android.graphics.Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp
                }
            }
        }

    /** Lossless merge of several PDFs into [out]. */
    fun merge(context: Context, uris: List<Uri>, out: File) {
        val merger = PDFMergerUtility()
        val streams = uris.map { context.contentResolver.openInputStream(it)!! }
        try {
            streams.forEach { merger.addSource(it) }
            merger.destinationFileName = out.absolutePath
            merger.mergeDocuments(null)
        } finally {
            streams.forEach { runCatching { it.close() } }
        }
    }

    /** Losslessly rebuilds a PDF keeping only [pages] in the given order. */
    fun rebuild(context: Context, uri: Uri, pages: List<Int>, out: File) {
        context.contentResolver.openInputStream(uri)!!.use { input ->
            PDDocument.load(input).use { src ->
                PDDocument().use { dst ->
                    pages.forEach { i -> dst.importPage(src.getPage(i)) }
                    dst.save(out)
                }
            }
        }
    }
}

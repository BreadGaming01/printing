package com.boardified.printing.pdf

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.os.ParcelFileDescriptor
import com.boardified.printing.domain.PaperSize
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min

/** Rendering, page manipulation and PDF creation. */
object PdfTools {

    // ---------------------------------------------------------------- rendering

    fun pageCount(file: File): Int = try {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { it.pageCount }
        }
    } catch (t: Throwable) {
        0
    }

    fun renderPage(file: File, index: Int, targetWidthPx: Int, forPrint: Boolean = true): Bitmap? {
        return try {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (index < 0 || index >= renderer.pageCount) return null
                    val page = renderer.openPage(index)
                    val scale = targetWidthPx.toFloat() / page.width
                    val width = max(64, targetWidthPx)
                    val height = max(64, (page.height * scale).toInt())
                    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(Color.WHITE)
                    val mode = if (forPrint) PdfRenderer.Page.RENDER_MODE_FOR_PRINT
                    else PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY
                    page.render(bitmap, null, null, mode)
                    page.close()
                    bitmap
                }
            }
        } catch (t: Throwable) {
            null
        }
    }

    fun targetWidthPx(paper: PaperSize, dpi: Int): Int {
        val inches = paper.widthMm / 25.4f
        return (inches * dpi).toInt().coerceIn(600, 2600)
    }

    fun loadImage(file: File, maxDimension: Int = 2400): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0) return null
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxDimension) sample *= 2
            val options = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            var bitmap = BitmapFactory.decodeFile(file.absolutePath, options) ?: return null
            val rotation = when (ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL
            )) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
            if (rotation != 0f) {
                val matrix = Matrix().apply { postRotate(rotation) }
                bitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            }
            if (max(bitmap.width, bitmap.height) > maxDimension) {
                val scale = maxDimension.toFloat() / max(bitmap.width, bitmap.height)
                bitmap = Bitmap.createScaledBitmap(
                    bitmap,
                    max(1, (bitmap.width * scale).toInt()),
                    max(1, (bitmap.height * scale).toInt()),
                    true
                )
            }
            bitmap
        } catch (t: Throwable) {
            null
        }
    }

    // ---------------------------------------------------------------- composition

    /**
     * Lays out one or more page bitmaps onto a single sheet bitmap using a grid, with
     * margins and optional page border. Used for 2-up/4-up/6-up/9-up and booklets.
     */
    fun composeSheet(
        pages: List<Bitmap>,
        sheetWidthPx: Int,
        sheetHeightPx: Int,
        marginPx: Int,
        border: Boolean
    ): Bitmap {
        val sheet = Bitmap.createBitmap(sheetWidthPx, sheetHeightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        canvas.drawColor(Color.WHITE)
        if (pages.isEmpty()) return sheet
        val count = pages.size
        val landscape = sheetWidthPx > sheetHeightPx
        val (cols, rows) = when (count) {
            1 -> 1 to 1
            2 -> if (landscape) 2 to 1 else 1 to 2
            3 -> if (landscape) 3 to 1 else 1 to 3
            4 -> 2 to 2
            6 -> if (landscape) 3 to 2 else 2 to 3
            9 -> 3 to 3
            else -> 1 to 1
        }
        val cellW = (sheetWidthPx - 2 * marginPx) / cols
        val cellH = (sheetHeightPx - 2 * marginPx) / rows
        val gap = (min(cellW, cellH) * 0.03f).toInt()
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(1f, marginPx * 0.06f)
            color = Color.argb(120, 0, 0, 0)
        }
        for (i in 0 until min(count, cols * rows)) {
            val page = pages[i]
            val col = i % cols
            val row = i / cols
            val cellLeft = marginPx + col * cellW
            val cellTop = marginPx + row * cellH
            val availW = cellW - gap * 2
            val availH = cellH - gap * 2
            val scale = min(availW.toFloat() / page.width, availH.toFloat() / page.height)
            val drawW = (page.width * scale).toInt()
            val drawH = (page.height * scale).toInt()
            val left = cellLeft + (cellW - drawW) / 2
            val top = cellTop + (cellH - drawH) / 2
            val dst = Rect(left, top, left + drawW, top + drawH)
            canvas.drawBitmap(page, null, dst, paint)
            if (border) canvas.drawRect(RectF(dst), borderPaint)
        }
        return sheet
    }

    fun scaleToSheet(page: Bitmap, sheetWidthPx: Int, sheetHeightPx: Int, marginPx: Int): Bitmap {
        val sheet = Bitmap.createBitmap(sheetWidthPx, sheetHeightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        canvas.drawColor(Color.WHITE)
        val availW = sheetWidthPx - 2 * marginPx
        val availH = sheetHeightPx - 2 * marginPx
        val scale = min(availW.toFloat() / page.width, availH.toFloat() / page.height)
        val drawW = (page.width * scale).toInt()
        val drawH = (page.height * scale).toInt()
        val left = (sheetWidthPx - drawW) / 2
        val top = (sheetHeightPx - drawH) / 2
        canvas.drawBitmap(page, null, Rect(left, top, left + drawW, top + drawH), Paint(Paint.FILTER_BITMAP_FLAG))
        return sheet
    }

    // ---------------------------------------------------------------- writing

    fun writePdfFromImages(
        images: List<File>,
        paper: PaperSize,
        landscape: Boolean,
        quality: Int,
        marginMm: Float,
        out: File,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ) {
        val dpi = 200
        val (wPt, hPt) = PdfWriter.pageSizePt(paper.widthMm, paper.heightMm, landscape)
        val sheetW = (wPt / 72f * dpi).toInt()
        val sheetH = (hPt / 72f * dpi).toInt()
        val marginPx = (marginMm / 25.4f * dpi).toInt()
        val sheets = ArrayList<PdfWriter.JpegSheet>(images.size)
        for ((index, image) in images.withIndex()) {
            val bitmap = loadImage(image) ?: continue
            val sheet = scaleToSheet(bitmap, sheetW, sheetH, marginPx)
            if (!bitmap.isRecycled) bitmap.recycle()
            sheets.add(
                PdfWriter.JpegSheet(
                    jpeg = PdfWriter.encodeJpeg(sheet, quality),
                    widthPx = sheet.width,
                    heightPx = sheet.height,
                    pageWidthPt = wPt,
                    pageHeightPt = hPt
                )
            )
            sheet.recycle()
            onProgress(index + 1, images.size)
        }
        require(sheets.isNotEmpty()) { "No images could be read" }
        FileOutputStream(out).use { stream -> PdfWriter.writeJpeg(sheets, stream) }
    }

    // ---------------------------------------------------------------- text to PDF

    fun textFileToPdf(source: File, out: File, title: String) {
        val text = source.readText()
        val document = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 42f
        val body = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 11f
            color = Color.BLACK
            typeface = android.graphics.Typeface.MONOSPACE
        }
        val heading = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 14f
            color = Color.BLACK
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        val lineHeight = body.textSize * 1.5f
        var pageNumber = 1
        var page = document.startPage(
            PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
        )
        var canvas = page.canvas
        canvas.drawColor(Color.WHITE)
        var y = margin + heading.textSize
        canvas.drawText(title.take(70), margin, y, heading)
        y += lineHeight * 1.2f

        fun newPage() {
            document.finishPage(page)
            pageNumber++
            page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
            canvas = page.canvas
            canvas.drawColor(Color.WHITE)
            y = margin + body.textSize
        }

        val maxWidth = pageWidth - margin * 2
        for (rawLine in text.split("\n")) {
            var line = rawLine.replace("\t", "    ")
            if (line.isBlank()) {
                y += lineHeight
                if (y > pageHeight - margin) newPage()
                continue
            }
            while (line.isNotEmpty()) {
                val fit = body.breakText(line, true, maxWidth, null)
                if (fit <= 0) break
                if (y > pageHeight - margin) newPage()
                canvas.drawText(line.substring(0, fit), margin, y, body)
                y += lineHeight
                line = line.substring(fit).trimStart()
            }
        }
        document.finishPage(page)
        FileOutputStream(out).use { document.writeTo(it) }
        document.close()
    }

    // ---------------------------------------------------------------- PDFBox page operations

    fun merge(files: List<File>, out: File) {
        val target = PDDocument()
        try {
            for (file in files) {
                PDDocument.load(file).use { source ->
                    for (i in 0 until source.numberOfPages) {
                        target.importPage(source.getPage(i))
                    }
                }
            }
            target.save(out)
        } finally {
            target.close()
        }
    }

    fun extractPages(file: File, indices: List<Int>, out: File) {
        PDDocument.load(file).use { source ->
            val target = PDDocument()
            try {
                for (index in indices) {
                    if (index in 0 until source.numberOfPages) target.importPage(source.getPage(index))
                }
                if (target.numberOfPages == 0) throw IllegalArgumentException("No pages selected")
                target.save(out)
            } finally {
                target.close()
            }
        }
    }

    fun deletePages(file: File, indices: Set<Int>, out: File) {
        PDDocument.load(file).use { source ->
            val target = PDDocument()
            try {
                for (i in 0 until source.numberOfPages) {
                    if (i !in indices) target.importPage(source.getPage(i))
                }
                if (target.numberOfPages == 0) throw IllegalArgumentException("A document needs at least one page")
                target.save(out)
            } finally {
                target.close()
            }
        }
    }

    fun rotatePages(file: File, indices: Set<Int>, degrees: Int, out: File) {
        PDDocument.load(file).use { doc ->
            for (i in 0 until doc.numberOfPages) {
                if (indices.isEmpty() || i in indices) {
                    val page = doc.getPage(i)
                    val next = ((page.rotation + degrees) % 360 + 360) % 360
                    page.rotation = next
                }
            }
            doc.save(out)
        }
    }

    fun reorderPages(file: File, order: List<Int>, out: File) {
        PDDocument.load(file).use { source ->
            val target = PDDocument()
            try {
                for (index in order) {
                    if (index in 0 until source.numberOfPages) target.importPage(source.getPage(index))
                }
                target.save(out)
            } finally {
                target.close()
            }
        }
    }

    fun splitIntoChunks(file: File, chunkSize: Int, outDir: File, baseName: String): List<File> {
        val produced = ArrayList<File>()
        PDDocument.load(file).use { source ->
            var start = 0
            var part = 1
            while (start < source.numberOfPages) {
                val target = PDDocument()
                try {
                    val end = min(source.numberOfPages, start + chunkSize)
                    for (i in start until end) target.importPage(source.getPage(i))
                    val out = File(outDir, "${baseName}_part$part.pdf")
                    target.save(out)
                    produced.add(out)
                } finally {
                    target.close()
                }
                start += chunkSize
                part++
            }
        }
        return produced
    }

    fun pageSizeOf(file: File, index: Int = 0): Pair<Float, Float>? = try {
        PDDocument.load(file).use { doc ->
            if (index in 0 until doc.numberOfPages) {
                val box = doc.getPage(index).cropBox ?: doc.getPage(index).mediaBox
                box.width to box.height
            } else null
        }
    } catch (t: Throwable) {
        null
    }
}

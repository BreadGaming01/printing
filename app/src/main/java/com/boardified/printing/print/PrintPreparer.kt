package com.boardified.printing.print

import android.content.Context
import android.graphics.Bitmap
import com.boardified.printing.domain.DocumentInfo
import com.boardified.printing.domain.Orientation
import com.boardified.printing.domain.PageSelection
import com.boardified.printing.domain.PrintQuality
import com.boardified.printing.domain.PrintSettings
import com.boardified.printing.enhance.EnhancementEngine
import com.boardified.printing.pdf.PdfTools
import com.boardified.printing.pdf.PdfWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.min

/**
 * Renders the selected pages, applies the enhancement pipeline and lays them out into a
 * print-ready PDF in the app cache. Pages are processed one at a time and immediately
 * encoded to JPEG, so memory stays flat no matter how long the document is. The job is
 * cancellable between pages.
 */
class PrintPreparer(private val context: Context) {

    data class Prepared(
        val file: File,
        val pageCount: Int,
        val sheetCount: Int,
        val enhanced: Boolean
    )

    suspend fun prepare(
        document: DocumentInfo,
        settings: PrintSettings,
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> }
    ): Prepared = withContext(Dispatchers.Default) {
        val source = File(document.path)
        require(source.exists()) { "Document file is missing" }
        val totalPages = if (document.isPdf) PdfTools.pageCount(source).coerceAtLeast(1) else 1
        val indices = selectPages(settings, totalPages)
        require(indices.isNotEmpty()) { "No pages selected" }

        val dpi = when (settings.quality) {
            PrintQuality.DRAFT -> 150
            PrintQuality.NORMAL -> 220
            PrintQuality.HIGH -> 300
            PrintQuality.BEST -> 360
        }
        val landscapeRequested = settings.orientation == Orientation.LANDSCAPE
        val perSheet = if (settings.booklet) 2 else settings.pagesPerSheet.count
        val sheetLandscape = landscapeRequested || settings.booklet || (perSheet == 2 && settings.orientation == Orientation.AUTO)
        val sheet = sheetSize(settings, dpi, sheetLandscape)
        val marginPx = (settings.marginMm / 25.4f * dpi).toInt().coerceAtMost(min(sheet.first, sheet.second) / 4)
        val columns = columnsFor(perSheet, sheetLandscape)
        val targetWidth = if (perSheet <= 1) {
            (sheet.first - marginPx * 2).coerceAtLeast(400)
        } else {
            ((sheet.first - marginPx * 2) / columns).coerceAtLeast(360)
        }
        val jpegQuality = qualityToJpeg(settings.quality)
        val order = if (settings.booklet) bookletOrder(indices.size) else indices.indices.toList()

        val sheets = ArrayList<PdfWriter.JpegSheet>(order.size)
        val buffer = ArrayList<Bitmap>(perSheet)
        try {
            for ((step, position) in order.withIndex()) {
                coroutineContext.ensureActive()
                val pageIndex = indices[position]
                val rendered = if (document.isPdf) {
                    PdfTools.renderPage(source, pageIndex, targetWidth, forPrint = true)
                } else {
                    PdfTools.loadImage(source, maxDimension = EnhancementEngine.PRINT_MAX_DIMENSION)
                } ?: continue
                val enhanced = if (settings.enhanceParams.isNeutral) rendered
                else EnhancementEngine.enhance(rendered, settings.enhanceParams)
                if (enhanced !== rendered && !rendered.isRecycled) rendered.recycle()
                buffer.add(enhanced)

                val isLast = step == order.lastIndex
                if (buffer.size == perSheet || isLast) {
                    val composed = if (perSheet <= 1) {
                        PdfTools.scaleToSheet(buffer.first(), sheet.first, sheet.second, marginPx)
                    } else {
                        PdfTools.composeSheet(buffer, sheet.first, sheet.second, marginPx, settings.pageBorder)
                    }
                    sheets.add(
                        PdfWriter.JpegSheet(
                            jpeg = PdfWriter.encodeJpeg(composed, jpegQuality),
                            widthPx = composed.width,
                            heightPx = composed.height,
                            pageWidthPt = PdfWriter.mmToPt(
                                if (sheetLandscape) settings.paperSize.heightMm else settings.paperSize.widthMm
                            ),
                            pageHeightPt = PdfWriter.mmToPt(
                                if (sheetLandscape) settings.paperSize.widthMm else settings.paperSize.heightMm
                            ),
                            border = settings.pageBorder
                        )
                    )
                    if (!composed.isRecycled) composed.recycle()
                    buffer.forEach { if (!it.isRecycled) it.recycle() }
                    buffer.clear()
                }
                onProgress(step + 1, order.size)
            }
            require(sheets.isNotEmpty()) { "No pages could be rendered" }

            val outputDir = File(context.cacheDir, "print").apply { mkdirs() }
            val output = File(outputDir, "boardified_${UUID.randomUUID()}.pdf")
            output.outputStream().use { stream -> PdfWriter.writeJpeg(sheets, stream) }
            Prepared(
                file = output,
                pageCount = indices.size,
                sheetCount = sheets.size,
                enhanced = !settings.enhanceParams.isNeutral
            )
        } finally {
            buffer.forEach { if (!it.isRecycled) it.recycle() }
        }
    }

    private fun sheetSize(settings: PrintSettings, dpi: Int, landscape: Boolean): Pair<Int, Int> {
        val shortSide = settings.paperSize.widthMm / 25.4f * dpi
        val longSide = settings.paperSize.heightMm / 25.4f * dpi
        var w = if (landscape) longSide else shortSide
        var h = if (landscape) shortSide else longSide
        val cap = 3400f
        val factor = min(1f, cap / max(w, h))
        w *= factor
        h *= factor
        return max(600, w.toInt()) to max(600, h.toInt())
    }

    private fun columnsFor(perSheet: Int, landscape: Boolean): Int = when (perSheet) {
        1 -> 1
        2 -> if (landscape) 2 else 1
        3 -> if (landscape) 3 else 1
        4 -> 2
        6 -> if (landscape) 3 else 2
        9 -> 3
        else -> 1
    }

    fun selectPages(settings: PrintSettings, totalPages: Int): List<Int> {
        val all = (0 until totalPages).toList()
        return when (settings.pageSelection) {
            PageSelection.ALL -> all
            PageSelection.CURRENT -> listOf(settings.currentPage.coerceIn(0, totalPages - 1))
            PageSelection.SELECTED -> settings.selectedPages.filter { it in all }.sorted().ifEmpty { all }
            PageSelection.RANGE -> {
                val start = (settings.rangeStart - 1).coerceIn(0, totalPages - 1)
                val end = (settings.rangeEnd - 1).coerceIn(start, totalPages - 1)
                (start..end).toList()
            }
        }
    }

    fun isLandscape(settings: PrintSettings): Boolean = when (settings.orientation) {
        Orientation.LANDSCAPE -> true
        Orientation.PORTRAIT -> false
        Orientation.AUTO -> false
    }

    private fun qualityToJpeg(quality: PrintQuality): Int = when (quality) {
        PrintQuality.DRAFT -> 62
        PrintQuality.NORMAL -> 78
        PrintQuality.HIGH -> 88
        PrintQuality.BEST -> 94
    }

    private fun bookletOrder(count: Int): List<Int> {
        val order = ArrayList<Int>(count)
        var low = 0
        var high = count - 1
        while (low <= high) {
            order.add(high)
            if (low != high) order.add(low)
            low++
            high--
        }
        return order
    }

    fun sheetCount(settings: PrintSettings, pages: Int): Int {
        val perSheet = if (settings.booklet) 2 else settings.pagesPerSheet.count
        return if (perSheet <= 1) pages else (pages + perSheet - 1) / perSheet
    }
}

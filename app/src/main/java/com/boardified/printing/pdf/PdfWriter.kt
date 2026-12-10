package com.boardified.printing.pdf

import android.graphics.Bitmap
import android.graphics.Color
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.util.Locale

/**
 * Minimal, dependency-free PDF writer for image pages (JPEG / DCTDecode).
 *
 * Writing image pages directly gives precise control over compression quality and keeps
 * files small, which matters when exporting 20+ enhanced pages. Vector page operations
 * (merge, split, rotate, extract) are handled by PDFBox instead.
 *
 * Pages are streamed to the output as they are written, and only one bitmap is held at a
 * time, so long documents do not exhaust the heap.
 */
object PdfWriter {

    private const val MM_TO_PT = 72f / 25.4f

    data class Sheet(
        val bitmap: Bitmap,
        val pageWidthPt: Float,
        val pageHeightPt: Float,
        val border: Boolean = false
    )

    /** A page that has already been encoded to JPEG. */
    data class JpegSheet(
        val jpeg: ByteArray,
        val widthPx: Int,
        val heightPx: Int,
        val pageWidthPt: Float,
        val pageHeightPt: Float,
        val border: Boolean = false
    )

    fun write(sheets: List<Sheet>, quality: Int, out: OutputStream) {
        val encoded = sheets.map { sheet ->
            JpegSheet(
                jpeg = compress(sheet.bitmap, quality),
                widthPx = sheet.bitmap.width,
                heightPx = sheet.bitmap.height,
                pageWidthPt = sheet.pageWidthPt,
                pageHeightPt = sheet.pageHeightPt,
                border = sheet.border
            )
        }
        writeJpeg(encoded, out)
    }

    /** Streams pre-compressed pages to [out]. */
    fun writeJpeg(sheets: List<JpegSheet>, out: OutputStream) {
        require(sheets.isNotEmpty()) { "A PDF needs at least one page" }
        val stream = CountingStream(out)
        val kids = buildString {
            sheets.indices.forEach { index -> append(3 + index * 3).append(" 0 R ") }
        }
        stream.write(ascii("%PDF-1.4\n%\u00E2\u00E3\u00CF\u00D3\n"))
        val objectCount = 2 + sheets.size * 3
        val offsets = LongArray(objectCount + 1)

        fun beginObject(number: Int) {
            offsets[number] = stream.count
            stream.write(ascii("$number 0 obj\n"))
        }

        beginObject(1)
        stream.write(ascii("<< /Type /Catalog /Pages 2 0 R >>\nendobj\n"))
        beginObject(2)
        stream.write(ascii("<< /Type /Pages /Kids [$kids] /Count ${sheets.size} >>\nendobj\n"))

        for ((index, sheet) in sheets.withIndex()) {
            val pageObj = 3 + index * 3
            val imageObj = pageObj + 1
            val contentObj = pageObj + 2
            val w = fmt(sheet.pageWidthPt)
            val h = fmt(sheet.pageHeightPt)

            beginObject(pageObj)
            stream.write(
                ascii(
                    "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $w $h] " +
                        "/Resources << /XObject << /Im0 $imageObj 0 R >> /ProcSet [/PDF /ImageC] >> " +
                        "/Contents $contentObj 0 R >>\nendobj\n"
                )
            )

            beginObject(imageObj)
            stream.write(
                ascii(
                    "<< /Type /XObject /Subtype /Image /Width ${sheet.widthPx} " +
                        "/Height ${sheet.heightPx} /ColorSpace /DeviceRGB /BitsPerComponent 8 " +
                        "/Filter /DCTDecode /Length ${sheet.jpeg.size} >>\nstream\n"
                )
            )
            stream.write(sheet.jpeg)
            stream.write(ascii("\nendstream\nendobj\n"))

            val content = buildString {
                append("q\n")
                if (sheet.border) {
                    append(
                        "0.4 w 0.55 0.55 0.55 RG 1 1 " +
                            "${fmt(sheet.pageWidthPt - 2)} ${fmt(sheet.pageHeightPt - 2)} re S\n"
                    )
                }
                append("$w 0 0 $h 0 0 cm /Im0 Do\nQ")
            }
            val contentBytes = ascii(content)
            beginObject(contentObj)
            stream.write(ascii("<< /Length ${contentBytes.size} >>\nstream\n"))
            stream.write(contentBytes)
            stream.write(ascii("\nendstream\nendobj\n"))
        }

        val xrefOffset = stream.count
        stream.write(ascii("xref\n0 ${objectCount + 1}\n"))
        stream.write(ascii("0000000000 65535 f \n"))
        for (i in 1..objectCount) {
            stream.write(ascii(String.format(Locale.US, "%010d 00000 n \n", offsets[i])))
        }
        stream.write(
            ascii("trailer\n<< /Size ${objectCount + 1} /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n")
        )
        stream.flush()
    }

    fun pageSizePt(widthMm: Float, heightMm: Float, landscape: Boolean): Pair<Float, Float> {
        val w = widthMm * MM_TO_PT
        val h = heightMm * MM_TO_PT
        return if (landscape) h to w else w to h
    }

    fun mmToPt(mm: Float): Float = mm * MM_TO_PT

    fun encodeJpeg(bitmap: Bitmap, quality: Int): ByteArray = compress(bitmap, quality)

    /** Prepares an opaque bitmap suitable for JPEG encoding. */
    fun flatten(bitmap: Bitmap, backgroundColor: Int = Color.WHITE): Bitmap {
        if (bitmap.config == Bitmap.Config.ARGB_8888 && !bitmap.hasAlpha()) return bitmap
        val out = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(out)
        canvas.drawColor(backgroundColor)
        canvas.drawBitmap(bitmap, 0f, 0f, null)
        return out
    }

    private fun compress(bitmap: Bitmap, quality: Int): ByteArray {
        val flat = flatten(bitmap)
        val bytes = ByteArrayOutputStream()
        flat.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(30, 98), bytes)
        if (flat !== bitmap) flat.recycle()
        return bytes.toByteArray()
    }

    private fun ascii(text: String): ByteArray = text.toByteArray(Charsets.ISO_8859_1)

    private fun fmt(value: Float): String = String.format(Locale.US, "%.2f", value)

    private class CountingStream(private val out: OutputStream) : OutputStream() {
        var count: Long = 0L
            private set

        override fun write(b: Int) {
            out.write(b)
            count++
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            out.write(b, off, len)
            count += len
        }

        override fun flush() {
            out.flush()
        }

        override fun close() {
            out.flush()
        }
    }
}

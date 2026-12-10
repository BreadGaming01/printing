package com.boardified.printing.print

import android.graphics.Bitmap
import com.boardified.printing.domain.DuplexMode
import com.boardified.printing.domain.PaperSize
import java.io.OutputStream

/**
 * Minimal PCL 5 raster encoder, the language most office laser printers understand over a
 * raw USB bulk endpoint. Pages are converted to 1-bit rows, PackBits-compressed (PCL
 * compression mode 2) and streamed, so a 300 dpi A4 page never needs more than one row of
 * ARGB pixels in memory.
 *
 * This is deliberately not a full PCL driver: it emits monochrome raster pages with paper
 * size, orientation, copies and simplex/duplex selection, which is what a print job needs.
 */
object PclRasterEncoder {

    private const val ESC = 0x1B.toByte()
    private const val FF = 0x0C.toByte()

    /** PCL paper-size codes for `ESC&l#A`. */
    private fun paperCode(paper: PaperSize): Int = when (paper) {
        PaperSize.LETTER -> 1
        PaperSize.LEGAL -> 2
        PaperSize.A5 -> 25
        PaperSize.A4 -> 26
        PaperSize.A3 -> 27
        PaperSize.A6 -> 26
        PaperSize.CUSTOM -> 26
    }

    fun jobHeader(
        paper: PaperSize,
        landscape: Boolean,
        copies: Int,
        duplex: DuplexMode,
        dpi: Int
    ): ByteArray {
        val duplexCode = when (duplex) {
            DuplexMode.SINGLE_SIDED -> 0
            DuplexMode.LONG_EDGE -> 1
            DuplexMode.SHORT_EDGE -> 2
        }
        return buildString {
            append("\u001BE")                       // reset
            append("\u001B&l${paperCode(paper)}A")  // paper size
            append("\u001B&l${if (landscape) 1 else 0}O") // orientation
            append("\u001B&l${copies.coerceIn(1, 99)}X")  // copies
            append("\u001B&l${duplexCode}S")        // simplex / duplex
            append("\u001B&l0E")                    // top margin 0
            append("\u001B*t${if (dpi >= 600) 600 else 300}R")
        }.toByteArray(Charsets.ISO_8859_1)
    }

    fun beginPage(widthPx: Int, heightPx: Int): ByteArray {
        val paddedWidth = ((widthPx + 7) / 8) * 8
        return buildString {
            append("\u001B*r${paddedWidth}S")
            append("\u001B*r${heightPx}T")
            append("\u001B*b2M")   // PackBits compression
            append("\u001B*r1A")   // start raster graphics
        }.toByteArray(Charsets.ISO_8859_1)
    }

    fun endPage(): ByteArray = "\u001BrB".toByteArray(Charsets.ISO_8859_1) + FF

    fun jobTrailer(): ByteArray = byteArrayOf(ESC, 'E'.code.toByte())

    /**
     * Packs one ARGB row into 1-bit pixels, MSB first. A pixel is black when its luma is
     * below [threshold]. Returns the number of bytes written into [target].
     */
    fun packRow(argb: IntArray, width: Int, threshold: Int, target: ByteArray): Int {
        val byteCount = (width + 7) / 8
        java.util.Arrays.fill(target, 0, byteCount, 0)
        for (x in 0 until width) {
            val color = argb[x]
            val r = (color shr 16) and 0xFF
            val g = (color shr 8) and 0xFF
            val b = color and 0xFF
            val luma = (r * 299 + g * 587 + b * 114) / 1000
            if (luma < threshold) {
                target[x shr 3] = (target[x shr 3].toInt() or (0x80 shr (x and 7))).toByte()
            }
        }
        return byteCount
    }

    /** TIFF/PackBits encoder used by PCL compression mode 2. Returns bytes written. */
    fun packBits(data: ByteArray, length: Int, out: OutputStream): Int {
        var index = 0
        var written = 0
        while (index < length) {
            var runEnd = index
            while (runEnd + 1 < length && data[runEnd + 1] == data[index] && runEnd - index < 127) runEnd++
            val runLength = runEnd - index + 1
            if (runLength >= 3) {
                out.write(257 - runLength)
                out.write(data[index].toInt() and 0xFF)
                written += 2
                index = runEnd + 1
            } else {
                var literalEnd = index
                while (literalEnd < length && literalEnd - index < 128) {
                    if (literalEnd + 2 < length &&
                        data[literalEnd] == data[literalEnd + 1] &&
                        data[literalEnd] == data[literalEnd + 2]
                    ) break
                    literalEnd++
                }
                val count = literalEnd - index
                if (count <= 0) break
                out.write(count - 1)
                out.write(data, index, count)
                written += count + 1
                index = literalEnd
            }
        }
        return written
    }

    /** Writes one raster row: `ESC*b<len>W` followed by PackBits data. */
    fun writeRow(packed: ByteArray, byteCount: Int, out: OutputStream): Long {
        val encoded = java.io.ByteArrayOutputStream(byteCount + 16)
        val payload = packBits(packed, byteCount, encoded)
        val header = "\u001B*b${payload}W".toByteArray(Charsets.ISO_8859_1)
        out.write(header)
        encoded.writeTo(out)
        return (header.size + payload).toLong()
    }

    /** Streams a bitmap as one PCL raster page and returns the bytes written. */
    fun encodePage(bitmap: Bitmap, threshold: Int, out: OutputStream): Long {
        val width = bitmap.width
        val height = bitmap.height
        var written = 0L
        val begin = beginPage(width, height)
        out.write(begin)
        written += begin.size
        val row = IntArray(width)
        val packed = ByteArray((width + 7) / 8)
        for (y in 0 until height) {
            bitmap.getPixels(row, 0, width, 0, y, width, 1)
            val bytes = packRow(row, width, threshold, packed)
            written += writeRow(packed, bytes, out)
        }
        val end = endPage()
        out.write(end)
        written += end.size
        return written
    }
}

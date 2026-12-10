package com.boardified.printing

import com.boardified.printing.domain.DuplexMode
import com.boardified.printing.domain.PaperSize
import com.boardified.printing.print.PclRasterEncoder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class PclRasterEncoderTest {

    @Test
    fun `job header selects paper orientation copies duplex and resolution`() {
        val header = String(
            PclRasterEncoder.jobHeader(PaperSize.A4, landscape = true, copies = 3, duplex = DuplexMode.LONG_EDGE, dpi = 300),
            Charsets.ISO_8859_1
        )
        assertTrue(header.startsWith("\u001BE"))
        assertTrue(header.contains("\u001B&l26A"))
        assertTrue(header.contains("\u001B&l1O"))
        assertTrue(header.contains("\u001B&l3X"))
        assertTrue(header.contains("\u001B&l1S"))
        assertTrue(header.contains("\u001B*t300R"))
    }

    @Test
    fun `page header rounds width to a byte boundary`() {
        val begin = String(PclRasterEncoder.beginPage(2480, 3508), Charsets.ISO_8859_1)
        assertTrue(begin.contains("\u001B*r2480S"))
        assertTrue(begin.contains("\u001B*r3508T"))
        assertTrue(begin.contains("\u001B*b2M"))
        assertTrue(begin.contains("\u001B*r1A"))

        val odd = String(PclRasterEncoder.beginPage(2482, 10), Charsets.ISO_8859_1)
        assertTrue(odd.contains("\u001B*r2488S"))
    }

    @Test
    fun `page end is raster end plus form feed`() {
        assertArrayEquals(
            byteArrayOf(0x1B, 'r'.code.toByte(), 'B'.code.toByte(), 0x0C),
            PclRasterEncoder.endPage()
        )
    }

    @Test
    fun `row packing sets the high bit for black pixels`() {
        val target = ByteArray(4)
        val white = 0xFFFFFFFF.toInt()
        val black = 0xFF000000.toInt()
        val row = intArrayOf(black, white, black, white, black, white, black, white, black, white)
        val count = PclRasterEncoder.packRow(row, row.size, threshold = 128, target = target)
        assertEquals(2, count)
        assertEquals(0xAA.toByte(), target[0])
        assertEquals(0x80.toByte(), target[1])
    }

    @Test
    fun `packbits encodes runs and literals`() {
        val out = ByteArrayOutputStream()
        val run = ByteArray(10) { 0x00 }
        PclRasterEncoder.packBits(run, run.size, out)
        assertArrayEquals(byteArrayOf((257 - 10).toByte(), 0x00), out.toByteArray())

        out.reset()
        val literal = byteArrayOf(1, 2, 3, 4)
        PclRasterEncoder.packBits(literal, literal.size, out)
        assertArrayEquals(byteArrayOf(3, 1, 2, 3, 4), out.toByteArray())
    }

    @Test
    fun `white row compresses to a couple of bytes`() {
        val out = ByteArrayOutputStream()
        val row = ByteArray(310) { 0x00 }
        val written = PclRasterEncoder.packBits(row, row.size, out)
        assertEquals(310 / 128 * 2 + 2, written)
        assertTrue(out.size() < 12)
    }
}

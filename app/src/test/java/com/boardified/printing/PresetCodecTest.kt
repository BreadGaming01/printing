package com.boardified.printing

import com.boardified.printing.domain.ColorMode
import com.boardified.printing.domain.DarknessPreset
import com.boardified.printing.domain.DuplexMode
import com.boardified.printing.domain.EnhanceParams
import com.boardified.printing.domain.EnhancementMode
import com.boardified.printing.domain.Orientation
import com.boardified.printing.domain.PaperSize
import com.boardified.printing.domain.PrintPreset
import com.boardified.printing.util.PresetCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetCodecTest {

    private fun sample() = PrintPreset(
        id = 7,
        name = "HP LaserJet 1005 MFP — Faint Print",
        builtIn = false,
        enhanceParams = EnhanceParams(
            darkness = 62f,
            brightness = -4f,
            contrast = 38f,
            blackPoint = 12f,
            whitePoint = 94f,
            gamma = 0.78f,
            exposure = 0.3f,
            threshold = 61f,
            adaptiveThreshold = 22f,
            localContrast = 28f,
            grayscale = true,
            blackAndWhite = true,
            backgroundRemoval = 68f,
            paperWhitening = 74f,
            textDarkening = 59f,
            edgeSharpening = 18f,
            noiseReduction = 11f,
            speckleRemoval = 3,
            shadowRemoval = 33f,
            deskew = true,
            borderRemoval = true,
            faintTextRecovery = 57f,
            thinLinePreservation = 66f,
            fineDetailPreservation = 44f
        ),
        mode = EnhancementMode.LOW_TONER,
        darknessPreset = DarknessPreset.FAINT_PRINTER,
        paperSize = PaperSize.LETTER,
        orientation = Orientation.LANDSCAPE,
        colorMode = ColorMode.GRAYSCALE,
        duplex = DuplexMode.LONG_EDGE,
        fitToPage = false
    )

    @Test
    fun `round trip preserves every field`() {
        val original = sample()
        val decoded = PresetCodec.decode(
            PresetCodec.encode(original), original.id, original.name, original.builtIn, 1234L
        )
        assertNotNull(decoded)
        val result = decoded!!
        assertEquals(original.name, result.name)
        assertEquals(original.id, result.id)
        assertEquals(original.builtIn, result.builtIn)
        assertEquals(1234L, result.createdAt)
        assertEquals(original.enhanceParams, result.enhanceParams)
        assertEquals(original.mode, result.mode)
        assertEquals(original.darknessPreset, result.darknessPreset)
        assertEquals(original.paperSize, result.paperSize)
        assertEquals(original.orientation, result.orientation)
        assertEquals(original.colorMode, result.colorMode)
        assertEquals(original.duplex, result.duplex)
        assertEquals(original.fitToPage, result.fitToPage)
    }

    @Test
    fun `broken payload returns null instead of crashing`() {
        assertNull(PresetCodec.decode("not json", 1, "x", false, 0))
    }

    @Test
    fun `unknown enum labels fall back to safe defaults`() {
        val decoded = PresetCodec.decode(
            """{"mode":"NOPE","darknessPreset":"NOPE","paper":"NOPE","colorMode":"NOPE","duplex":"NOPE"}""",
            1, "fallback", false, 0
        )
        assertNotNull(decoded)
        assertEquals(EnhancementMode.TEXT, decoded!!.mode)
        assertEquals(DarknessPreset.ORIGINAL, decoded.darknessPreset)
        assertEquals(PaperSize.A4, decoded.paperSize)
        assertTrue(decoded.fitToPage)
    }
}

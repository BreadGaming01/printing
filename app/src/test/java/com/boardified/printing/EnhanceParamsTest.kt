package com.boardified.printing

import com.boardified.printing.domain.DarknessPreset
import com.boardified.printing.domain.EnhanceParams
import com.boardified.printing.domain.EnhancementMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EnhanceParamsTest {

    @Test
    fun `default parameters are neutral`() {
        assertTrue(EnhanceParams().isNeutral)
        assertEquals("No enhancement", EnhanceParams().describe())
    }

    @Test
    fun `darkness presets increase monotonically`() {
        val ordered = listOf(
            DarknessPreset.ORIGINAL,
            DarknessPreset.SLIGHTLY_DARKER,
            DarknessPreset.DARKER,
            DarknessPreset.STRONG_DARK,
            DarknessPreset.EXTRA_DARK,
            DarknessPreset.MAX_READABILITY
        )
        val values = ordered.map { EnhanceParams.forPreset(it).darkness }
        assertEquals(values.sorted(), values)
        assertEquals(0f, values.first())
        assertTrue(values.last() >= 60f)
    }

    @Test
    fun `every enhancement mode produces a non neutral pipeline`() {
        EnhancementMode.entries.forEach { mode ->
            val params = EnhanceParams.forMode(mode)
            assertFalse("$mode should change the image", params.isNeutral)
            assertTrue(params.describe().contains("Darkness") || params.contrast > 0f)
        }
    }

    @Test
    fun `faint printer preset keeps thin lines while darkening text`() {
        val params = EnhanceParams.forPreset(DarknessPreset.FAINT_PRINTER)
        assertTrue(params.faintTextRecovery >= 50f)
        assertTrue(params.thinLinePreservation >= 50f)
        assertTrue(params.darkness in 40f..80f)
        assertFalse(params.blackAndWhite)
    }

    @Test
    fun `original preset resets to neutral`() {
        val params = EnhanceParams.forPreset(DarknessPreset.ORIGINAL, EnhanceParams(darkness = 50f))
        assertTrue(params.isNeutral)
    }

    @Test
    fun `describe lists the strongest adjustments`() {
        val params = EnhanceParams(
            darkness = 40f, blackAndWhite = true, backgroundRemoval = 50f,
            textDarkening = 30f, adaptiveThreshold = 20f, deskew = true, borderRemoval = true
        )
        val text = params.describe()
        assertTrue(text.contains("Darkness 40"))
        assertTrue(text.contains("B&W"))
        assertTrue(text.contains("BG 50%"))
        assertTrue(text.contains("Text 30%"))
        assertTrue(text.contains("Adaptive 20%"))
        assertTrue(text.contains("Deskew"))
        assertTrue(text.contains("Crop"))
    }
}

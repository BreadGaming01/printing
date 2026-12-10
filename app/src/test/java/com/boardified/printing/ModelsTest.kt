package com.boardified.printing

import com.boardified.printing.domain.JobStatus
import com.boardified.printing.domain.PaperSize
import com.boardified.printing.domain.PrintSettings
import com.boardified.printing.util.Format
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelsTest {

    @Test
    fun `paper dimensions match the ISO and North American standards`() {
        assertEquals(210f, PaperSize.A4.widthMm)
        assertEquals(297f, PaperSize.A4.heightMm)
        assertEquals(297f, PaperSize.A3.widthMm)
        assertEquals(148f, PaperSize.A5.widthMm)
        assertEquals(215.9f, PaperSize.LETTER.widthMm)
        assertEquals(355.6f, PaperSize.LEGAL.heightMm)
        assertTrue(PaperSize.A3.aspectRatio > PaperSize.A4.aspectRatio)
    }

    @Test
    fun `paper lookup ignores case and falls back to A4`() {
        assertEquals(PaperSize.LETTER, PaperSize.fromLabel("letter"))
        assertEquals(PaperSize.A4, PaperSize.fromLabel("nonsense"))
        assertEquals(PaperSize.A4, PaperSize.fromLabel(null))
    }

    @Test
    fun `settings summary describes the job`() {
        val summary = PrintSettings().summary()
        assertTrue(summary.contains("A4"))
        assertTrue(summary.contains("Portrait"))
        assertTrue(summary.contains("1 copy"))
    }

    @Test
    fun `only finished states are terminal`() {
        assertTrue(JobStatus.COMPLETED.isTerminal)
        assertTrue(JobStatus.FAILED.isTerminal)
        assertTrue(JobStatus.CANCELLED.isTerminal)
        assertFalse(JobStatus.SENT.isTerminal)
        assertFalse(JobStatus.PRINTING.isTerminal)
    }

    @Test
    fun `byte formatting is stable`() {
        assertEquals("512 B", Format.bytes(512))
        assertEquals("1.5 KB", Format.bytes(1536))
        assertEquals("2.0 MB", Format.bytes(2L * 1024 * 1024))
    }

    @Test
    fun `relative time uses readable buckets`() {
        val now = 1_000_000_000_000L
        assertEquals("just now", Format.relative(now - 10_000, now))
        assertEquals("5 min ago", Format.relative(now - 5 * 60_000, now))
        assertEquals("3 h ago", Format.relative(now - 3 * 3_600_000, now))
        assertEquals("2 d ago", Format.relative(now - 2 * 86_400_000, now))
    }
}

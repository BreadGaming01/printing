package com.boardified.printing

import com.boardified.printing.print.UsbDeviceId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UsbDeviceIdTest {

    @Test
    fun `parses a typical laser printer id`() {
        val id = UsbDeviceId.parse(
            "MFG:HP;MDL:HP LaserJet 1005;CMD:PCL5c,PJL,PDF;CLS:PRINTER;DES:HP LaserJet 1005;"
        )!!
        assertEquals("HP", id.manufacturer)
        assertEquals("HP LaserJet 1005", id.model)
        assertEquals(listOf("PCL5c", "PJL", "PDF"), id.commandSets)
        assertTrue(id.supportsPcl)
        assertTrue(id.supportsPdf)
        assertTrue(id.supportsPjl)
        assertFalse(id.isHostBasedOnly)
        assertEquals("HP HP LaserJet 1005", id.displayName)
    }

    @Test
    fun `parses host based printer with vendor raster language`() {
        val id = UsbDeviceId.parse("MFG:HP;MDL:LaserJet 1020;CMD:ZJS;CLS:PRINTER;")!!
        assertFalse(id.supportsPcl)
        assertFalse(id.supportsPdf)
        assertTrue(id.isHostBasedOnly)
        assertEquals("ZJS", id.summary())
    }

    @Test
    fun `parses postscript and case insensitive keys`() {
        val id = UsbDeviceId.parse("mfg:Brother;mdl:HL-2270DW;cmd:POSTSCRIPT,PJL;")!!
        assertEquals("Brother", id.manufacturer)
        assertTrue(id.supportsPostScript)
        assertTrue(id.supportsPcl.not())
    }

    @Test
    fun `rejects empty and meaningless payloads`() {
        assertNull(UsbDeviceId.parse(null))
        assertNull(UsbDeviceId.parse(""))
        assertNull(UsbDeviceId.parse("garbage without keys"))
    }

    @Test
    fun `descriptor fallback keeps printing disabled`() {
        val id = UsbDeviceId.fromDescriptors("Canon", "PIXMA TS3150")!!
        assertEquals("Canon PIXMA TS3150", id.displayName)
        assertTrue(id.commandSets.isEmpty())
        assertFalse(id.supportsPcl)
        assertFalse(id.supportsPdf)
    }

    @Test
    fun `summary lists known languages`() {
        assertEquals("PDF, PCL 5", UsbDeviceId.parse("CMD:PDF,PCL5c;")!!.summary())
        assertEquals("PDF", UsbDeviceId.parse("CMD:PDF;")!!.summary())
        assertEquals("PCL 5 raster", UsbDeviceId.parse("CMD:PCL5e;")!!.summary())
        assertEquals("Unknown language", UsbDeviceId.parse("MFG:Acme;")!!.summary())
    }
}

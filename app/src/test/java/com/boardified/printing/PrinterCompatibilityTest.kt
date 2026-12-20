package com.boardified.printing

import com.boardified.printing.print.HostLanguage
import com.boardified.printing.print.PrintLanguage
import com.boardified.printing.print.PrinterCompatibility
import com.boardified.printing.print.PrinterLanguages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrinterCompatibilityTest {

    @Test
    fun `acl is a host based language, not pcl`() {
        val language = PrinterLanguages.classify(listOf("ACL"))
        assertTrue(language is PrintLanguage.HostBased)
        assertEquals(HostLanguage.ACL, (language as PrintLanguage.HostBased).host)
        assertFalse(PrinterLanguages.isDirectlyPrintable(language))
        assertEquals("HP ACL · host-based", language.label)
    }

    @Test
    fun `pcl and pdf win over host based tokens`() {
        assertEquals(PrintLanguage.Pcl("PCL5c"), PrinterLanguages.classify(listOf("ACL", "PCL5c")))
        assertEquals(PrintLanguage.Pdf, PrinterLanguages.classify(listOf("ZJS", "PDF")))
    }

    @Test
    fun `unknown tokens stay unknown`() {
        assertEquals(PrintLanguage.Unknown, PrinterLanguages.classify(emptyList()))
        assertEquals(PrintLanguage.Unknown, PrinterLanguages.classify(listOf("FOO")))
    }

    @Test
    fun `m1005 profile matches the mfp but not the laser ns 1005`() {
        val m1005 = PrinterCompatibility.match("HP LaserJet M1005 MFP")
        assertNotNull(m1005)
        assertEquals("hp-laserjet-m1005", m1005!!.id)
        assertEquals(HostLanguage.ACL, m1005.hostLanguage)

        assertNull(PrinterCompatibility.match("HP Laser NS MFP 1005"))
        assertNull(PrinterCompatibility.match("HP LaserJet NS MFP 1005n"))
    }

    @Test
    fun `plain laserjet 1005 is zjs, not the mfp`() {
        val profile = PrinterCompatibility.match("HP LaserJet 1005")
        assertNotNull(profile)
        assertEquals("hp-laserjet-1005", profile!!.id)
        assertEquals(HostLanguage.ZJS, profile.hostLanguage)
    }

    @Test
    fun `host based printers never list a direct usb route`() {
        val profile = PrinterCompatibility.match("HP LaserJet M1005 MFP")!!
        assertTrue(profile.supportedRoutes.none { it.name.startsWith("DIRECT_USB") })
    }

    @Test
    fun `resolve builds a generic profile when the model is unknown`() {
        val language = PrinterLanguages.classify(listOf("CAPT"))
        val profile = PrinterCompatibility.resolve(
            model = "Canon MF3010",
            manufacturer = null,
            vendorId = 0x04A9,
            productId = 0x1234,
            language = language
        )
        assertNotNull(profile)
        assertEquals(HostLanguage.CAPT, profile!!.hostLanguage)
        assertEquals("Canon CAPT driver", profile.desktopDriver)
    }

    @Test
    fun `resolve prefers the database over the generic profile`() {
        val profile = PrinterCompatibility.resolve(
            model = "HP LaserJet M1005 MFP",
            manufacturer = "HP",
            vendorId = 0x03F0,
            productId = 0x1234,
            language = PrinterLanguages.classify(listOf("ACL"))
        )
        assertEquals("hp-laserjet-m1005", profile!!.id)
    }
}

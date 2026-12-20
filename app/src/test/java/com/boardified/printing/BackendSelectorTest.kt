package com.boardified.printing

import com.boardified.printing.print.BackendSelector
import com.boardified.printing.print.PrintBackend
import com.boardified.printing.print.PrintFailure
import com.boardified.printing.print.PrintFailureCode
import com.boardified.printing.print.PrintLanguage
import com.boardified.printing.print.PrinterCompatibility
import com.boardified.printing.print.PrinterLanguages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackendSelectorTest {

    private val acl = PrinterLanguages.classify(listOf("ACL"))
    private val m1005 = PrinterCompatibility.match("HP LaserJet M1005 MFP")

    private fun decide(
        language: PrintLanguage = acl,
        connected: Boolean = true,
        hasPermission: Boolean = true,
        hpInstalled: Boolean = false,
        hpEnabled: Boolean = false,
        hosts: Int = 0
    ) = BackendSelector.decide(
        language = language,
        profile = PrinterCompatibility.resolve("HP LaserJet M1005 MFP", "HP", 0x03F0, null, language),
        connected = connected,
        hasPermission = hasPermission,
        hpServiceInstalled = hpInstalled,
        hpServiceEnabled = hpEnabled,
        printHostCount = hosts
    )

    @Test
    fun `host based printer without driver is not printable and explains why`() {
        val decision = decide()
        assertEquals(PrintBackend.NONE, decision.backend)
        assertFalse(decision.supported)
        assertEquals("Compatible driver required", decision.headline)
        assertTrue(decision.detail.contains("ACL"))
        assertTrue(decision.detail.contains("foo2xqx"))
        assertEquals("Install HP Print Service Plugin", decision.action)
        assertNotNull(m1005)
    }

    @Test
    fun `installed and enabled hp service routes through the android framework`() {
        val decision = decide(hpInstalled = true, hpEnabled = true)
        assertEquals(PrintBackend.SYSTEM_SERVICE, decision.backend)
        assertTrue(decision.supported)
    }

    @Test
    fun `disabled hp service is reported instead of printing`() {
        val decision = decide(hpInstalled = true, hpEnabled = false)
        assertFalse(decision.supported)
        assertEquals("Print service is disabled", decision.headline)
    }

    @Test
    fun `configured print host is a supported route`() {
        val decision = decide(hosts = 1)
        assertEquals(PrintBackend.PRINT_HOST, decision.backend)
        assertTrue(decision.supported)
    }

    @Test
    fun `pcl printer prints directly over usb`() {
        val language = PrinterLanguages.classify(listOf("PCL5c"))
        val decision = BackendSelector.decide(
            language = language,
            profile = PrinterCompatibility.resolve("HP LaserJet P2015", "HP", 0x03F0, null, language),
            connected = true,
            hasPermission = true,
            hpServiceInstalled = false,
            hpServiceEnabled = false,
            printHostCount = 0
        )
        assertEquals(PrintBackend.DIRECT_PCL, decision.backend)
        assertTrue(decision.supported)
    }

    @Test
    fun `pdf printer prints directly over usb`() {
        val language = PrinterLanguages.classify(listOf("PDF"))
        val decision = BackendSelector.decide(
            language = language,
            profile = null,
            connected = true,
            hasPermission = true,
            hpServiceInstalled = false,
            hpServiceEnabled = false,
            printHostCount = 0
        )
        assertEquals(PrintBackend.DIRECT_PDF, decision.backend)
        assertTrue(decision.supported)
    }

    @Test
    fun `disconnected printer is not printable`() {
        val decision = decide(connected = false)
        assertFalse(decision.supported)
        assertEquals("Printer not connected", decision.headline)
    }

    @Test
    fun `missing permission is not printable`() {
        val decision = decide(hasPermission = false)
        assertFalse(decision.supported)
        assertEquals("USB access needed", decision.headline)
    }

    @Test
    fun `unknown language is not printable`() {
        val decision = decide(language = PrintLanguage.Unknown)
        assertFalse(decision.supported)
        assertEquals("Print language unknown", decision.headline)
    }

    @Test
    fun `print failure carries the user facing detail`() {
        val failure = PrintFailure(
            PrintFailureCode.DRIVER_MISSING,
            "Compatible driver required",
            "The printer reports ACL.",
            "Install HP Print Service Plugin"
        )
        assertTrue(failure.message!!.contains("Compatible driver required"))
        assertTrue(failure.message!!.contains("ACL"))
        assertEquals(PrintFailureCode.DRIVER_MISSING, failure.code)
    }
}

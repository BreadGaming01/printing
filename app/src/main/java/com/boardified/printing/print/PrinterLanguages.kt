package com.boardified.printing.print

/**
 * Classification of the page description language a printer advertises in its IEEE-1284
 * device ID. The distinction matters: host-based languages carry compressed raster data
 * that only a vendor (or ported desktop) driver can produce, so they must never be sent
 * PCL or PDF.
 */
sealed interface PrintLanguage {
    val label: String

    /** Real PCL 5/6 interpreters, printable with the raster encoder. */
    data class Pcl(val variant: String) : PrintLanguage {
        override val label: String get() = "PCL 5 ($variant)"
    }

    /** Printers that accept a PDF document directly. */
    data object Pdf : PrintLanguage {
        override val label: String get() = "PDF"
    }

    /**
     * Host-based printers: the printer has no page description language of its own and the
     * driver rasterises and compresses the page. Sending PCL/PDF to these produces nothing.
     */
    data class HostBased(val host: HostLanguage, val advertised: String) : PrintLanguage {
        override val label: String get() = "${host.label} · host-based"
    }

    data object Unknown : PrintLanguage {
        override val label: String get() = "Unknown language"
    }
}

/**
 * Known host-based command sets. The desktop driver column names the open-source or vendor
 * driver that can actually produce data for the printer; it is documentation, not code
 * shipped in BOARDIFIED.
 */
enum class HostLanguage(
    val token: String,
    val label: String,
    val desktopDriver: String
) {
    ACL("ACL", "HP ACL", "foo2xqx (foo2zjs project)"),
    XQX("XQX", "HP XQX", "foo2xqx (foo2zjs project)"),
    ZJS("ZJS", "HP ZjStream", "foo2zjs"),
    CAPT("CAPT", "Canon CAPT", "Canon CAPT driver"),
    GDI("GDI", "GDI", "vendor GDI driver"),
    ESCPR("ESC/P-R", "Epson ESC/P-R", "Epson ESC/P-R driver"),
    BJ("BJ", "Canon BJ raster", "vendor BJ driver"),
    LAVAFLOW("LAVAFLOW", "LavaFlow", "foo2lava"),
    QPDL("QPDL", "Samsung QPDL", "foo2qpdl"),
    SLX("SLX", "SLX", "foo2slx"),
    HIPERC("HIPERC", "Hiperc", "foo2hiperc"),
    HBPL("HBPL", "HBPL", "foo2hbpl2");

    companion object {
        fun fromToken(token: String): HostLanguage? {
            val cleaned = token.trim().uppercase()
            return entries.firstOrNull { cleaned == it.token } ?: when {
                cleaned.startsWith("ESC/P") -> ESCPR
                cleaned.startsWith("CAPT") -> CAPT
                cleaned.startsWith("ZJS") || cleaned.contains("ZJSTREAM") -> ZJS
                cleaned.startsWith("ACL") -> ACL
                cleaned.startsWith("XQX") -> XQX
                cleaned.startsWith("LAVA") -> LAVAFLOW
                cleaned.startsWith("QPDL") -> QPDL
                cleaned.startsWith("SLX") -> SLX
                cleaned.startsWith("HIPERC") -> HIPERC
                cleaned.startsWith("HBPL") -> HBPL
                cleaned.startsWith("BJ") -> BJ
                else -> null
            }
        }
    }
}

object PrinterLanguages {

    /**
     * Reads the command-set list in printer priority order. PDF and PCL win over host-based
     * tokens because a printer that offers both can be driven directly.
     */
    fun classify(commandSets: List<String>): PrintLanguage {
        val tokens = commandSets.map { it.trim() }.filter { it.isNotEmpty() }
        if (tokens.any { it.equals("PDF", true) }) return PrintLanguage.Pdf
        val pcl = tokens.firstOrNull { it.startsWith("PCL", true) || it.equals("PCLXL", true) }
        if (pcl != null) return PrintLanguage.Pcl(pcl)
        val host = tokens.firstNotNullOfOrNull { HostLanguage.fromToken(it) }
        if (host != null) {
            val advertised = tokens.first { HostLanguage.fromToken(it) == host }
            return PrintLanguage.HostBased(host, advertised)
        }
        return PrintLanguage.Unknown
    }

    /** Languages BOARDIFIED can send over a raw USB bulk endpoint. */
    fun isDirectlyPrintable(language: PrintLanguage): Boolean =
        language is PrintLanguage.Pcl || language === PrintLanguage.Pdf
}

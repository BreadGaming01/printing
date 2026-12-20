package com.boardified.printing.print

/** A printing route BOARDIFIED can offer for a specific printer. */
enum class PrintRoute(val label: String) {
    DIRECT_USB_PCL("Direct USB · PCL 5 raster"),
    DIRECT_USB_PDF("Direct USB · PDF"),
    SYSTEM_PRINT_SERVICE("Android print framework · vendor print service"),
    PRINT_HOST("Print host over IPP · CUPS with the vendor driver"),
    NONE("No supported route");
}

enum class PrinterArchitecture { PCL, PDF, HOST_BASED, UNKNOWN }

/**
 * A curated compatibility record. Model matching is done on the printer's reported model
 * string first and on USB IDs second, because HP reuses product IDs across revisions and
 * the descriptor strings are what the user can actually verify.
 */
data class CompatibilityProfile(
    val id: String,
    val manufacturer: String,
    val modelPattern: Regex,
    val usbVendorIds: Set<Int> = emptySet(),
    val usbProductIds: Set<Int> = emptySet(),
    val architecture: PrinterArchitecture,
    val hostLanguage: HostLanguage? = null,
    val desktopDriver: String? = null,
    val supportedRoutes: List<PrintRoute>,
    val notes: String
) {
    fun matches(model: String?, manufacturer: String?, vendorId: Int?, productId: Int?): Boolean {
        val modelMatch = model != null && modelPattern.containsMatchIn(model)
        if (modelMatch) return true
        val vendorMatch = vendorId != null && vendorId in usbVendorIds
        val productMatch = productId != null && productId in usbProductIds
        if (vendorMatch && productMatch && usbProductIds.isNotEmpty()) return true
        val manufacturerMatch = manufacturer != null &&
            manufacturer.contains(this.manufacturer, ignoreCase = true) &&
            this.manufacturer.isNotBlank() &&
            model == null
        return false
    }
}

/**
 * Compatibility database. The model lists come from the foo2zjs project documentation
 * (foo2zjs drives ZjStream models, foo2xqx drives XQX models such as the LaserJet M1005
 * MFP). BOARDIFIED uses them to explain what the printer needs, never to pretend it can
 * produce data it cannot.
 */
object PrinterCompatibility {

    const val HP_VENDOR_ID = 0x03F0

    private val hostBasedOnly = listOf(
        PrintRoute.SYSTEM_PRINT_SERVICE,
        PrintRoute.PRINT_HOST
    )

    /** HP LaserJet M1005 MFP — the model that advertises `CMD:ACL`. */
    val hpLaserJetM1005 = CompatibilityProfile(
        id = "hp-laserjet-m1005",
        manufacturer = "HP",
        modelPattern = Regex("""\bM1005\b""", RegexOption.IGNORE_CASE),
        usbVendorIds = setOf(HP_VENDOR_ID),
        architecture = PrinterArchitecture.HOST_BASED,
        hostLanguage = HostLanguage.ACL,
        desktopDriver = "foo2xqx",
        supportedRoutes = hostBasedOnly,
        notes = "Host-based MFP. It advertises ACL and accepts XQX raster from HP's host " +
            "driver; there is no PCL or PDF interpreter inside the printer."
    )

    /** HP LaserJet 1005 (the earlier, non-MFP model) is a ZjStream device. */
    val hpLaserJet1005 = CompatibilityProfile(
        id = "hp-laserjet-1005",
        manufacturer = "HP",
        modelPattern = Regex("""LaserJet\s*1005(?!\s*M)\b""", RegexOption.IGNORE_CASE),
        usbVendorIds = setOf(HP_VENDOR_ID),
        architecture = PrinterArchitecture.HOST_BASED,
        hostLanguage = HostLanguage.ZJS,
        desktopDriver = "foo2zjs",
        supportedRoutes = hostBasedOnly,
        notes = "ZjStream host-based printer; needs foo2zjs or the HP print service."
    )

    private fun xqx(model: String, regex: String) = CompatibilityProfile(
        id = "hp-$model",
        manufacturer = "HP",
        modelPattern = Regex(regex, RegexOption.IGNORE_CASE),
        usbVendorIds = setOf(HP_VENDOR_ID),
        architecture = PrinterArchitecture.HOST_BASED,
        hostLanguage = HostLanguage.XQX,
        desktopDriver = "foo2xqx",
        supportedRoutes = hostBasedOnly,
        notes = "XQX host-based printer; needs foo2xqx or the HP print service."
    )

    private fun zjs(model: String, regex: String) = CompatibilityProfile(
        id = "hp-$model",
        manufacturer = "HP",
        modelPattern = Regex(regex, RegexOption.IGNORE_CASE),
        usbVendorIds = setOf(HP_VENDOR_ID),
        architecture = PrinterArchitecture.HOST_BASED,
        hostLanguage = HostLanguage.ZJS,
        desktopDriver = "foo2zjs",
        supportedRoutes = hostBasedOnly,
        notes = "ZjStream host-based printer; needs foo2zjs or the HP print service."
    )

    val profiles: List<CompatibilityProfile> = listOf(
        hpLaserJetM1005,
        hpLaserJet1005,
        xqx("M1120", """\bM1120\b"""),
        xqx("P1005", """\bP1005\b"""),
        xqx("P1006", """\bP1006\b"""),
        xqx("P1007", """\bP1007\b"""),
        xqx("P1008", """\bP1008\b"""),
        xqx("P1505", """\bP1505\b"""),
        xqx("P2014", """\bP2014\b"""),
        xqx("M1212", """\bM1212\b"""),
        zjs("1018", """LaserJet\s*1018\b"""),
        zjs("1020", """LaserJet\s*1020\b"""),
        zjs("1022", """LaserJet\s*1022\b"""),
        zjs("1000", """LaserJet\s*1000\b"""),
        zjs("M1319", """\bM1319\b"""),
        zjs("P2035", """\bP2035\b"""),
        zjs("P1102", """\bP1102\b"""),
        zjs("P1566", """\bP1566\b"""),
        zjs("P1606", """\bP1606\b""")
    )

    /**
     * Finds a profile for a printer. Model text wins; when only USB IDs are available and
     * they are ambiguous, no profile is returned rather than guessing.
     */
    fun match(
        model: String?,
        manufacturer: String? = null,
        vendorId: Int? = null,
        productId: Int? = null
    ): CompatibilityProfile? =
        profiles.firstOrNull { it.matches(model, manufacturer, vendorId, productId) }

    /**
     * Profiles a printer from everything known about it: USB identity, advertised language
     * and the model string. The language is authoritative for the architecture.
     */
    fun resolve(
        model: String?,
        manufacturer: String?,
        vendorId: Int?,
        productId: Int?,
        language: PrintLanguage
    ): CompatibilityProfile? {
        val matched = match(model, manufacturer, vendorId, productId)
        if (matched != null) return matched
        return when (language) {
            is PrintLanguage.HostBased -> CompatibilityProfile(
                id = "host-${language.host.token.lowercase()}",
                manufacturer = manufacturer ?: "Unknown",
                modelPattern = Regex(".*"),
                architecture = PrinterArchitecture.HOST_BASED,
                hostLanguage = language.host,
                desktopDriver = language.host.desktopDriver,
                supportedRoutes = hostBasedOnly,
                notes = "Host-based printer advertising ${language.host.token}."
            )
            is PrintLanguage.Pcl -> CompatibilityProfile(
                id = "pcl",
                manufacturer = manufacturer ?: "Unknown",
                modelPattern = Regex(".*"),
                architecture = PrinterArchitecture.PCL,
                supportedRoutes = listOf(PrintRoute.DIRECT_USB_PCL),
                notes = "Printer advertises a PCL interpreter."
            )
            PrintLanguage.Pdf -> CompatibilityProfile(
                id = "pdf",
                manufacturer = manufacturer ?: "Unknown",
                modelPattern = Regex(".*"),
                architecture = PrinterArchitecture.PDF,
                supportedRoutes = listOf(PrintRoute.DIRECT_USB_PDF),
                notes = "Printer advertises PDF support."
            )
            PrintLanguage.Unknown -> null
        }
    }
}

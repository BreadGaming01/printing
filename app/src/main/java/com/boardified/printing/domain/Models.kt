package com.boardified.printing.domain

/** Paper sizes supported by BOARDIFIED. Dimensions are in millimetres, portrait. */
enum class PaperSize(val label: String, val widthMm: Float, val heightMm: Float) {
    A4("A4", 210f, 297f),
    A3("A3", 297f, 420f),
    A5("A5", 148f, 210f),
    LETTER("Letter", 215.9f, 279.4f),
    LEGAL("Legal", 215.9f, 355.6f),
    A6("A6", 105f, 148f),
    CUSTOM("Custom", 210f, 297f);

    val aspectRatio: Float get() = widthMm / heightMm

    companion object {
        fun fromLabel(label: String?): PaperSize = entries.firstOrNull { it.label.equals(label, true) } ?: A4
    }
}

enum class Orientation(val label: String) {
    PORTRAIT("Portrait"), LANDSCAPE("Landscape"), AUTO("Auto");

    companion object {
        fun fromLabel(label: String?): Orientation = entries.firstOrNull { it.name == label } ?: PORTRAIT
    }
}

enum class ColorMode(val label: String) {
    COLOUR("Colour"), GRAYSCALE("Grayscale"), BLACK_AND_WHITE("Black and white");

    companion object {
        fun fromLabel(label: String?): ColorMode = entries.firstOrNull { it.name == label } ?: GRAYSCALE
    }
}

enum class PrintQuality(val label: String) {
    DRAFT("Draft"), NORMAL("Normal"), HIGH("High"), BEST("Best available");

    companion object {
        fun fromLabel(label: String?): PrintQuality = entries.firstOrNull { it.name == label } ?: NORMAL
    }
}

enum class DuplexMode(val label: String) {
    SINGLE_SIDED("Single-sided"), LONG_EDGE("Duplex (long edge)"), SHORT_EDGE("Duplex (short edge)");

    companion object {
        fun fromLabel(label: String?): DuplexMode = entries.firstOrNull { it.name == label } ?: SINGLE_SIDED
    }
}

enum class PagesPerSheet(val label: String, val count: Int) {
    ONE("1", 1), TWO("2-up", 2), FOUR("4-up", 4), SIX("6-up", 6), NINE("9-up", 9);

    companion object {
        fun fromLabel(label: String?): PagesPerSheet = entries.firstOrNull { it.name == label } ?: ONE
    }
}

enum class PageSelection(val label: String) {
    ALL("All pages"), CURRENT("Current page"), SELECTED("Selected pages"), RANGE("Custom range");

    companion object {
        fun fromLabel(label: String?): PageSelection = entries.firstOrNull { it.name == label } ?: ALL
    }
}

enum class EnhancementMode(val label: String) {
    TEXT("Text document"),
    NOTES("Scanned notes"),
    SCHOOL("School notes"),
    PHOTOCOPY("Photocopy"),
    MAX_BLACK("Maximum black"),
    LOW_TONER("Low toner compensation");

    companion object {
        fun fromLabel(label: String?): EnhancementMode = entries.firstOrNull { it.name == label } ?: TEXT
    }
}

/** The ten darkness presets requested for the enhancement screen. */
enum class DarknessPreset(val label: String) {
    ORIGINAL("Original"),
    SLIGHTLY_DARKER("Slightly darker"),
    DARKER("Darker"),
    STRONG_DARK("Strong dark"),
    EXTRA_DARK("Extra dark"),
    MAX_READABILITY("Maximum readability"),
    FAINT_PRINTER("Faint printer compensation"),
    PHOTOCOPY("Photocopy enhancement"),
    TEXT_ONLY_BLACK("Text-only black"),
    CUSTOM("Custom");

    companion object {
        fun fromLabel(label: String?): DarknessPreset = entries.firstOrNull { it.name == label } ?: ORIGINAL
    }
}

enum class PrinterKind { NETWORK_IPP, NETWORK_RAW, USB, SYSTEM_SERVICE, MANUAL }

enum class PrinterState { ONLINE, IDLE, PROCESSING, STOPPED, OFFLINE, UNKNOWN }

enum class JobStatus(val label: String) {
    PENDING("Pending"),
    PROCESSING("Processing"),
    PRINTING("Printing"),
    SENT("Sent to print system"),
    COMPLETED("Completed"),
    FAILED("Failed"),
    CANCELLED("Cancelled");

    val isTerminal: Boolean get() = this == COMPLETED || this == FAILED || this == CANCELLED
}

/** How a job reaches the printer. Determines whether progress can be verified. */
enum class JobRoute(val label: String) {
    SYSTEM_PRINT("Android print framework"),
    DIRECT_IPP("Direct IPP"),
    RAW_SOCKET("Raw network (port 9100)"),
    USB("USB OTG")
}

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class MotionPreference { SYSTEM, FULL, REDUCED }

enum class AppLanguage(val code: String, val label: String) {
    SYSTEM("system", "System default"),
    ENGLISH("en", "English"),
    SPANISH("es", "Español"),
    HINDI("hi", "हिन्दी");

    companion object {
        fun fromCode(code: String?): AppLanguage = entries.firstOrNull { it.code == code } ?: SYSTEM
    }
}

/** User-visible print configuration. */
data class PrintSettings(
    val paperSize: PaperSize = PaperSize.A4,
    val orientation: Orientation = Orientation.PORTRAIT,
    val quality: PrintQuality = PrintQuality.NORMAL,
    val colorMode: ColorMode = ColorMode.GRAYSCALE,
    val copies: Int = 1,
    val collate: Boolean = true,
    val duplex: DuplexMode = DuplexMode.SINGLE_SIDED,
    val pagesPerSheet: PagesPerSheet = PagesPerSheet.ONE,
    val booklet: Boolean = false,
    val pageSelection: PageSelection = PageSelection.ALL,
    val currentPage: Int = 0,
    val rangeStart: Int = 1,
    val rangeEnd: Int = 1,
    val selectedPages: Set<Int> = emptySet(),
    val marginMm: Float = 8f,
    val fitToPage: Boolean = true,
    val scalePercent: Int = 100,
    val centre: Boolean = true,
    val rotate180: Boolean = false,
    val reverseOrder: Boolean = false,
    val pageBorder: Boolean = false,
    val printAnnotations: Boolean = false,
    val enhanceParams: EnhanceParams = EnhanceParams(),
    val enhancementMode: EnhancementMode = EnhancementMode.TEXT,
    val darknessPreset: DarknessPreset = DarknessPreset.ORIGINAL
) {
    fun summary(): String = buildString {
        append(paperSize.label)
        append(" · ")
        append(orientation.name.lowercase().replaceFirstChar { it.uppercase() })
        append(" · ")
        append(colorMode.label)
        append(" · ")
        append(if (copies == 1) "1 copy" else "$copies copies")
    }
}

data class DocumentInfo(
    val id: String,
    val name: String,
    val path: String,
    val mimeType: String,
    val sizeBytes: Long,
    val pageCount: Int,
    val addedAt: Long,
    val lastOpenedAt: Long,
    val sourceUri: String? = null
) {
    val isPdf: Boolean get() = mimeType.contains("pdf", true)
    val isImage: Boolean get() = mimeType.startsWith("image/")
}

data class PrinterCapabilities(
    val mediaSizes: List<String> = emptyList(),
    val colorSupported: Boolean? = null,
    val duplexSupported: Boolean? = null,
    val documentFormats: List<String> = emptyList(),
    val ippVersions: List<String> = emptyList(),
    val makeAndModel: String? = null,
    val stateReasons: List<String> = emptyList(),
    val tonerLevel: Int? = null,
    val paperStatus: String? = null,
    val raw: Map<String, String> = emptyMap()
) {
    val supportsPdf: Boolean get() = documentFormats.any { it.contains("pdf", true) }
    val supportsPcl: Boolean get() = documentFormats.any { it.contains("pcl", true) }
}

data class PrinterInfo(
    val id: String,
    val name: String,
    val model: String? = null,
    val host: String? = null,
    val port: Int = 631,
    val kind: PrinterKind = PrinterKind.NETWORK_IPP,
    val serviceName: String? = null,
    val servicePackage: String? = null,
    val capabilities: PrinterCapabilities = PrinterCapabilities(),
    val reachable: Boolean = false,
    val state: PrinterState = PrinterState.UNKNOWN,
    val statusText: String? = null,
    val ippPath: String = "/ipp/print",
    val secure: Boolean = false,
    val lastSeen: Long = System.currentTimeMillis(),
    val isSaved: Boolean = false,
    val isDefault: Boolean = false,
    val usbDeviceId: Int? = null,
    val usbVendorId: Int? = null,
    val usbProductId: Int? = null
) {
    val address: String? get() = host?.let { if (port == 631 || port == 80) it else "$it:$port" }
    val isUsb: Boolean get() = kind == PrinterKind.USB
    val usbKey: String? get() = if (usbVendorId != null && usbProductId != null) "usb:$usbVendorId:$usbProductId" else null
    val displayModel: String get() = model ?: capabilities.makeAndModel ?: kind.name.lowercase()
}

data class PrintJob(
    val id: Long = 0,
    val documentId: String?,
    val documentName: String,
    val printerId: String?,
    val printerName: String,
    val route: JobRoute,
    val status: JobStatus,
    val pages: Int,
    val copies: Int,
    val paperSize: PaperSize,
    val colorMode: ColorMode,
    val darknessPreset: DarknessPreset,
    val enhancementMode: EnhancementMode,
    val enhanceSummary: String,
    val settingsSummary: String,
    val progress: Float? = null,
    val message: String? = null,
    val error: String? = null,
    val ippJobUri: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class PrintPreset(
    val id: Long = 0,
    val name: String,
    val builtIn: Boolean = false,
    val enhanceParams: EnhanceParams,
    val mode: EnhancementMode,
    val darknessPreset: DarknessPreset,
    val paperSize: PaperSize,
    val orientation: Orientation,
    val colorMode: ColorMode,
    val duplex: DuplexMode,
    val fitToPage: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

data class UsbPrinter(
    val deviceId: String,
    val deviceName: String,
    val vendorId: Int,
    val productId: Int,
    val manufacturer: String?,
    val hasPermission: Boolean,
    val interfaceCount: Int,
    val model: String? = null,
    val serial: String? = null,
    val deviceIdString: String? = null,
    val commandSets: List<String> = emptyList(),
    val supportsPcl: Boolean = false,
    val supportsPdf: Boolean = false,
    val statusText: String? = null,
    val portStatusRaw: Int? = null,
    val twoWay: Boolean = false
) {
    val supportsDirectPrint: Boolean get() = supportsPcl || supportsPdf
    val usbKey: String get() = "usb:$vendorId:$productId"
    val displayName: String
        get() = listOfNotNull(manufacturer?.takeIf { it.isNotBlank() }, model?.takeIf { it.isNotBlank() })
            .joinToString(" ")
            .ifBlank { deviceName }
    val languageSummary: String
        get() = when {
            supportsPcl && supportsPdf -> "PDF, PCL 5"
            supportsPcl -> "PCL 5 raster"
            supportsPdf -> "PDF"
            commandSets.isNotEmpty() -> commandSets.joinToString(", ")
            else -> "Unknown language"
        }
}

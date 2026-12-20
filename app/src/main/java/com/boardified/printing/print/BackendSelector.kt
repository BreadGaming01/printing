package com.boardified.printing.print

/** Structured print failure so the UI can show a cause and a next step, not a generic toast. */
enum class PrintFailureCode {
    NOT_CONNECTED,
    NO_PERMISSION,
    UNSUPPORTED_LANGUAGE,
    DRIVER_MISSING,
    RENDER_FAILED,
    TRANSFER_FAILED,
    PRINTER_ERROR,
    PAPER_EMPTY,
    CANCELLED,
    INTERNAL
}

class PrintFailure(
    val code: PrintFailureCode,
    val headline: String,
    val detail: String,
    val action: String? = null,
    cause: Throwable? = null
) : Exception(if (detail.isBlank()) headline else "$headline $detail", cause)

enum class PrintBackend { DIRECT_PCL, DIRECT_PDF, SYSTEM_SERVICE, PRINT_HOST, NONE }

/**
 * Result of matching a printer against its capabilities, the installed print services and
 * the configured print hosts. Only `supported` decisions may be executed.
 */
data class BackendDecision(
    val backend: PrintBackend,
    val supported: Boolean,
    val headline: String,
    val detail: String,
    val action: String? = null,
    val profileId: String? = null,
    val languageLabel: String = "Unknown language"
) {
    val needsVendorService: Boolean
        get() = backend == PrintBackend.NONE && action != null
}

/**
 * Chooses a printing backend. This is the single place that decides whether BOARDIFIED may
 * write bytes to a printer, so an unsupported language can never reach the transport.
 */
object BackendSelector {

    fun decide(
        language: PrintLanguage,
        profile: CompatibilityProfile?,
        connected: Boolean,
        hasPermission: Boolean,
        hpServiceInstalled: Boolean,
        hpServiceEnabled: Boolean,
        printHostCount: Int
    ): BackendDecision {
        val base = BackendDecision(
            backend = PrintBackend.NONE,
            supported = false,
            headline = "",
            detail = "",
            profileId = profile?.id,
            languageLabel = language.label
        )
        if (!connected) {
            return base.copy(
                headline = "Printer not connected",
                detail = "The USB printer is not attached. Reconnect the cable and try again.",
                action = "Reconnect the printer"
            )
        }
        if (!hasPermission) {
            return base.copy(
                headline = "USB access needed",
                detail = "Android has not granted BOARDIFIED access to this printer yet.",
                action = "Grant USB access on the Printers screen"
            )
        }
        return when (language) {
            is PrintLanguage.Pcl -> base.copy(
                backend = PrintBackend.DIRECT_PCL,
                supported = true,
                headline = "Ready to print over USB",
                detail = "The printer reports ${language.variant}. Pages are enhanced, rendered at 300 dpi and sent as PCL 5 raster."
            )
            PrintLanguage.Pdf -> base.copy(
                backend = PrintBackend.DIRECT_PDF,
                supported = true,
                headline = "Ready to print over USB",
                detail = "The printer reports PDF support. The prepared PDF is streamed over the cable."
            )
            is PrintLanguage.HostBased -> hostBased(base, language, profile, hpServiceInstalled, hpServiceEnabled, printHostCount)
            PrintLanguage.Unknown -> base.copy(
                headline = "Print language unknown",
                detail = "The printer did not report a page description language BOARDIFIED can send, " +
                    "so nothing will be transmitted.",
                action = "Run diagnostics on the printer to see its device ID"
            )
        }
    }

    private fun hostBased(
        base: BackendDecision,
        language: PrintLanguage.HostBased,
        profile: CompatibilityProfile?,
        hpServiceInstalled: Boolean,
        hpServiceEnabled: Boolean,
        printHostCount: Int
    ): BackendDecision {
        val driver = profile?.desktopDriver ?: language.host.desktopDriver
        val model = profile?.id?.replace('-', ' ') ?: "This printer"
        val explanation = "$model is host-based: it reports ${language.host.token} and has no PCL or PDF " +
            "interpreter, so BOARDIFIED must not send it raw page data. The page has to be rasterised and " +
            "compressed by a driver such as $driver."
        return when {
            hpServiceInstalled && hpServiceEnabled -> base.copy(
                backend = PrintBackend.SYSTEM_SERVICE,
                supported = true,
                headline = "Print through the Android print service",
                detail = "$explanation The HP Print Service Plugin is installed, so the job will be handed to " +
                    "the Android print framework, which can render for this printer if it lists the model."
            )
            hpServiceInstalled && !hpServiceEnabled -> base.copy(
                headline = "Print service is disabled",
                detail = "$explanation The HP Print Service Plugin is installed but disabled.",
                action = "Enable it in Android print settings"
            )
            printHostCount > 0 -> base.copy(
                backend = PrintBackend.PRINT_HOST,
                supported = true,
                headline = "Print through a print host",
                detail = "$explanation A network print host is configured, so the enhanced PDF can be sent " +
                    "over IPP and rendered there with $driver."
            )
            else -> base.copy(
                headline = "Compatible driver required",
                detail = "$explanation Android has no open implementation of this language, so direct USB " +
                    "printing is not possible. Install the HP Print Service Plugin, or run a print host " +
                    "(CUPS with $driver) and print to it over the network.",
                action = "Install HP Print Service Plugin"
            )
        }
    }
}

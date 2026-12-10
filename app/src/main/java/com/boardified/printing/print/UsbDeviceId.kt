package com.boardified.printing.print

/**
 * Parsed IEEE-1284 device ID string reported by a USB printer, for example:
 *
 * `MFG:HP;MDL:LaserJet 1005;CMD:PCL5c,PJL,PDF;CLS:PRINTER;DES:HP LaserJet 1005;`
 *
 * The command-set list is the only reliable way to know which page description languages
 * a USB printer accepts, so printing is enabled strictly from it.
 */
data class UsbDeviceId(
    val raw: String,
    val manufacturer: String?,
    val model: String?,
    val description: String?,
    val commandSets: List<String>
) {
    val supportsPcl: Boolean
        get() = commandSets.any { it.startsWith("PCL", true) || it.equals("PCLXL", true) }

    val supportsPdf: Boolean
        get() = commandSets.any { it.equals("PDF", true) }

    val supportsPostScript: Boolean
        get() = commandSets.any { it.startsWith("POSTSCRIPT", true) || it.equals("PS", true) }

    val supportsPjl: Boolean
        get() = commandSets.any { it.equals("PJL", true) }

    /** A printer that only speaks a vendor raster language (host-based models). */
    val isHostBasedOnly: Boolean
        get() = !supportsPcl && !supportsPdf && !supportsPostScript

    val displayName: String
        get() = listOfNotNull(manufacturer?.takeIf { it.isNotBlank() }, model?.takeIf { it.isNotBlank() })
            .joinToString(" ")
            .ifBlank { "USB printer" }

    fun summary(): String = when {
        supportsPdf && supportsPcl -> "PDF, PCL 5"
        supportsPdf -> "PDF"
        supportsPcl -> "PCL 5 raster"
        supportsPostScript -> "PostScript"
        commandSets.isNotEmpty() -> commandSets.joinToString(", ")
        else -> "Unknown language"
    }

    companion object {
        private val KEYS = listOf("MFG", "MANUFACTURER", "MDL", "MODEL", "CMD", "COMMAND SET", "DES", "CLS", "CID", "SN")

        /**
         * Parses a device ID string. Keys are case-insensitive and separated by `;`; values
         * may contain spaces. Unknown keys are ignored rather than failing the parse.
         */
        fun parse(raw: String?): UsbDeviceId? {
            val text = raw?.trim()?.trim('\u0000')?.takeIf { it.isNotEmpty() } ?: return null
            val fields = LinkedHashMap<String, String>()
            var index = 0
            while (index < text.length) {
                val next = text.indexOf(';', index)
                val end = if (next < 0) text.length else next
                val chunk = text.substring(index, end)
                val colon = chunk.indexOf(':')
                if (colon > 0) {
                    val key = chunk.substring(0, colon).trim().uppercase()
                    val value = chunk.substring(colon + 1).trim()
                    if (key.isNotEmpty() && value.isNotEmpty() && key in KEYS) fields[key] = value
                }
                index = end + 1
            }
            if (fields.isEmpty()) return null
            val commands = (fields["CMD"] ?: fields["COMMAND SET"] ?: "")
                .split(',')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            return UsbDeviceId(
                raw = text,
                manufacturer = fields["MFG"] ?: fields["MANUFACTURER"],
                model = fields["MDL"] ?: fields["MODEL"],
                description = fields["DES"],
                commandSets = commands
            )
        }

        /**
         * Builds a fallback identity when the printer does not answer GET_DEVICE_ID, using
         * the USB descriptor strings. Command sets stay empty, so printing stays disabled.
         */
        fun fromDescriptors(manufacturer: String?, product: String?): UsbDeviceId? {
            if (manufacturer.isNullOrBlank() && product.isNullOrBlank()) return null
            return UsbDeviceId(
                raw = "MFG:$manufacturer;MDL:$product;",
                manufacturer = manufacturer,
                model = product,
                description = null,
                commandSets = emptyList()
            )
        }
    }
}

package com.boardified.printing.print

import android.content.Context
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** One-byte USB printer port status (GET_PORT_STATUS, class request 0x01). */
data class UsbPortStatus(
    val raw: Int,
    val paperEmpty: Boolean,
    val selected: Boolean,
    val error: Boolean
) {
    fun describe(): String = when {
        paperEmpty -> "Paper empty"
        error -> "Printer reports an error"
        selected -> "Ready"
        else -> "Offline"
    }

    companion object {
        fun from(raw: Int): UsbPortStatus = UsbPortStatus(
            raw = raw,
            paperEmpty = raw and 0x08 != 0,
            selected = raw and 0x10 != 0,
            error = raw and 0x20 == 0
        )
    }
}

/**
 * A claimed USB printer interface with bulk endpoints. All writes go through the printer
 * class bulk-OUT pipe in 16 KB transfers, which is the maximum Android guarantees.
 */
class UsbPrinterConnection private constructor(
    private val manager: UsbManager,
    private val connection: UsbDeviceConnection,
    val device: UsbDevice,
    val usbInterface: UsbInterface,
    private val outEndpoint: UsbEndpoint,
    private val inEndpoint: UsbEndpoint?
) : Closeable {

    val isTwoWay: Boolean get() = inEndpoint != null

    /** IEEE-1284 device ID via the printer class GET_DEVICE_ID request, if supported. */
    fun readDeviceId(timeoutMs: Int = 1500): UsbDeviceId? {
        val buffer = ByteArray(1024)
        val read = runCatching {
            connection.controlTransfer(0xA1, 0x00, 0, usbInterface.id, buffer, buffer.size, timeoutMs)
        }.getOrDefault(-1)
        if (read <= 0) return null
        val text = String(buffer, 0, read, Charsets.ISO_8859_1)
        return UsbDeviceId.parse(text)
            ?: UsbDeviceId.fromDescriptors(device.manufacturerName, device.productName)
    }

    fun readPortStatus(): UsbPortStatus? {
        val buffer = ByteArray(1)
        val read = runCatching {
            connection.controlTransfer(0xA1, 0x01, 0, 0, buffer, 1, 1000)
        }.getOrDefault(-1)
        if (read < 1) return null
        return UsbPortStatus.from(buffer[0].toInt() and 0xFF)
    }

    /**
     * Best-effort PJL status query. Printers that do not speak PJL simply do not answer;
     * the timeout keeps this from delaying a job.
     */
    fun readPjlStatus(timeoutMs: Int = 900): String? {
        val input = inEndpoint ?: return null
        val query = "\u001B%-12345X@PJL INFO STATUS\r\n\u001B%-12345X"
        runCatching { writeBytes(query.toByteArray(Charsets.ISO_8859_1)) }
        val buffer = ByteArray(512)
        val read = runCatching {
            connection.bulkTransfer(input, buffer, buffer.size, timeoutMs)
        }.getOrDefault(-1)
        if (read <= 0) return null
        val text = String(buffer, 0, read, Charsets.ISO_8859_1)
        val display = Regex("DISPLAY\\s*=\\s*\"?([^\"\\r\\n]+)", RegexOption.IGNORE_CASE)
            .find(text)?.groupValues?.get(1)?.trim()
        val code = Regex("CODE\\s*=\\s*(\\d+)", RegexOption.IGNORE_CASE)
            .find(text)?.groupValues?.get(1)
        return listOfNotNull(code?.let { "CODE=$it" }, display).joinToString(" · ").ifBlank { null }
    }

    fun writeBytes(bytes: ByteArray): Int {
        var offset = 0
        while (offset < bytes.size) {
            val length = minOf(MAX_PACKET, bytes.size - offset)
            val result = connection.bulkTransfer(outEndpoint, bytes, offset, length, WRITE_TIMEOUT_MS)
            if (result <= 0) throw IOException("The printer stopped accepting data (USB result $result)")
            offset += result
        }
        return offset
    }

    /** Chunked output stream so callers can stream a whole job without buffering it. */
    fun outputStream(): OutputStream = object : OutputStream() {
        private val buffer = ByteArray(MAX_PACKET)
        private var used = 0

        override fun write(b: Int) {
            if (used == buffer.size) flush()
            buffer[used++] = b.toByte()
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            var index = off
            var remaining = len
            while (remaining > 0) {
                val space = buffer.size - used
                val chunk = minOf(space, remaining)
                System.arraycopy(b, index, buffer, used, chunk)
                used += chunk
                index += chunk
                remaining -= chunk
                if (used == buffer.size) flush()
            }
        }

        override fun flush() {
            if (used == 0) return
            var offset = 0
            while (offset < used) {
                val result = connection.bulkTransfer(outEndpoint, buffer, offset, used - offset, WRITE_TIMEOUT_MS)
                if (result <= 0) throw IOException("The printer stopped accepting data (USB result $result)")
                offset += result
            }
            used = 0
        }

        override fun close() {
            flush()
        }
    }

    suspend fun writeStream(
        input: InputStream,
        totalBytes: Long,
        onProgress: suspend (written: Long, total: Long) -> Unit = { _, _ -> }
    ): Long {
        var written = 0L
        val buffer = ByteArray(MAX_PACKET)
        input.use { source ->
            while (true) {
                val read = source.read(buffer)
                if (read <= 0) break
                var offset = 0
                while (offset < read) {
                    val result = connection.bulkTransfer(outEndpoint, buffer, offset, read - offset, WRITE_TIMEOUT_MS)
                    if (result <= 0) throw IOException("The printer stopped accepting data (USB result $result)")
                    offset += result
                    written += result
                    onProgress(written, totalBytes)
                }
            }
        }
        return written
    }

    override fun close() {
        runCatching { connection.releaseInterface(usbInterface) }
        runCatching { connection.close() }
    }

    companion object {
        private const val MAX_PACKET = 16 * 1024
        private const val WRITE_TIMEOUT_MS = 15_000

        fun open(context: Context, device: UsbDevice): Result<UsbPrinterConnection> = runCatching {
            val manager = context.getSystemService(UsbManager::class.java)
                ?: error("USB host support is not available")
            if (!manager.hasPermission(device)) error("USB permission has not been granted")
            val intf = findPrinterInterface(device) ?: error("This USB device is not a printer")
            val connection = manager.openDevice(device) ?: error("Could not open the USB printer")
            if (!connection.claimInterface(intf, true)) {
                connection.close()
                error("The printer interface is busy")
            }
            var out: UsbEndpoint? = null
            var input: UsbEndpoint? = null
            for (i in 0 until intf.endpointCount) {
                val endpoint = intf.getEndpoint(i)
                when (endpoint.direction) {
                    UsbConstants.USB_DIR_OUT -> if (endpoint.type == UsbConstants.USB_ENDPOINT_XFER_BULK) out = endpoint
                    UsbConstants.USB_DIR_IN -> if (endpoint.type == UsbConstants.USB_ENDPOINT_XFER_BULK) input = endpoint
                }
            }
            if (out == null) {
                connection.releaseInterface(intf)
                connection.close()
                error("The printer has no bulk OUT endpoint")
            }
            UsbPrinterConnection(manager, connection, device, intf, out, input)
        }

        fun findPrinterInterface(device: UsbDevice): UsbInterface? {
            for (i in 0 until device.interfaceCount) {
                val intf = device.getInterface(i)
                if (intf.interfaceClass == UsbConstants.USB_CLASS_PRINTER) return intf
            }
            return null
        }
    }
}

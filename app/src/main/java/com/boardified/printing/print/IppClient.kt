package com.boardified.printing.print

import com.boardified.printing.domain.PrinterCapabilities
import com.boardified.printing.domain.PrinterState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/**
 * Minimal IPP/1.1 client: Get-Printer-Attributes for real capability detection and
 * Print-Job for direct printing on printers that accept PDF. Nothing is simulated — a
 * printer is only reported as reachable when it answers with a valid IPP response.
 */
object IppClient {

    private const val OP_PRINT_JOB = 0x0002
    private const val OP_GET_PRINTER_ATTRIBUTES = 0x000B
    private const val OP_GET_JOB_ATTRIBUTES = 0x0009

    data class Probe(
        val capabilities: PrinterCapabilities,
        val state: PrinterState,
        val stateReasons: List<String>,
        val printerName: String?,
        val statusMessage: String?
    )

    data class JobSubmission(val jobUri: String?, val jobId: Int?, val statusCode: Int, val message: String?)

    /** Optional IPP job attribute; [integer] selects the 4-byte integer encoding. */
    data class Option(val name: String, val value: String, val integer: Boolean = false)

    data class JobStatus(
        val jobState: Int,
        val state: PrinterState,
        val completedImpressions: Int?,
        val totalImpressions: Int?,
        val reasons: List<String>,
        val message: String?
    ) {
        val isCompleted: Boolean get() = jobState == 9
        val isStopped: Boolean get() = jobState == 7 || jobState == 8
    }

    suspend fun probe(host: String, port: Int, path: String, secure: Boolean, timeoutMs: Int = 3500): Result<Probe> =
        withContext(Dispatchers.IO) {
            runCatching {
                val uri = buildUri(secure, host, port, path)
                val body = encodeRequest(
                    operationId = OP_GET_PRINTER_ATTRIBUTES,
                    requestId = nextRequestId(),
                    operationAttributes = listOf(
                        Attr.string(0x47, "attributes-charset", "utf-8"),
                        Attr.string(0x48, "natural-language", "en"),
                        Attr.string(0x45, "printer-uri", uri),
                        Attr.string(0x44, "requested-attributes", "printer-name"),
                        Attr.string(0x44, "requested-attributes", "printer-info"),
                        Attr.string(0x44, "requested-attributes", "printer-make-and-model"),
                        Attr.string(0x44, "requested-attributes", "printer-state"),
                        Attr.string(0x44, "requested-attributes", "printer-state-reasons"),
                        Attr.string(0x44, "requested-attributes", "printer-state-message"),
                        Attr.string(0x44, "requested-attributes", "media-supported"),
                        Attr.string(0x44, "requested-attributes", "media-default"),
                        Attr.string(0x44, "requested-attributes", "color-supported"),
                        Attr.string(0x44, "requested-attributes", "sides-supported"),
                        Attr.string(0x44, "requested-attributes", "document-format-supported"),
                        Attr.string(0x44, "requested-attributes", "ipp-versions-supported"),
                        Attr.string(0x44, "requested-attributes", "printer-commands"),
                        Attr.string(0x44, "requested-attributes", "marker-levels"),
                        Attr.string(0x44, "requested-attributes", "printer-is-accepting-jobs")
                    )
                )
                val response = post(uri, body, timeoutMs)
                val parsed = parseResponse(response)
                if (parsed.statusCode !in 0x0000..0x00FF) {
                    throw IllegalStateException("IPP status ${"0x%04X".format(parsed.statusCode)}")
                }
                val values = parsed.attributes
                val state = when (values.firstInt("printer-state")) {
                    3 -> PrinterState.IDLE
                    4 -> PrinterState.PROCESSING
                    5 -> PrinterState.STOPPED
                    else -> PrinterState.ONLINE
                }
                val reasons = values.all("printer-state-reasons")
                    .filter { it != "none" && it.isNotBlank() }
                val media = values.all("media-supported").map { it.substringAfterLast("_").lowercase() }
                val formats = values.all("document-format-supported")
                val sides = values.all("sides-supported")
                val colour = values.firstBool("color-supported")
                val markers = values.all("marker-levels").mapNotNull { it.toIntOrNull() }
                Probe(
                    capabilities = PrinterCapabilities(
                        mediaSizes = media.distinct(),
                        colorSupported = colour,
                        duplexSupported = sides.any { it.contains("two-sided", true) },
                        documentFormats = formats,
                        ippVersions = values.all("ipp-versions-supported"),
                        makeAndModel = values.first("printer-make-and-model") ?: values.first("printer-info"),
                        stateReasons = reasons,
                        tonerLevel = markers.minOrNull(),
                        paperStatus = values.first("media-default"),
                        raw = values.flatten()
                    ),
                    state = state,
                    stateReasons = reasons,
                    printerName = values.first("printer-name"),
                    statusMessage = values.first("printer-state-message")
                )
            }
        }

    suspend fun printJob(
        host: String,
        port: Int,
        path: String,
        secure: Boolean,
        jobName: String,
        userName: String,
        documentFormat: String,
        bytes: ByteArray,
        options: List<Option> = emptyList(),
        timeoutMs: Int = 20000
    ): Result<JobSubmission> = withContext(Dispatchers.IO) {
        runCatching {
            val uri = buildUri(secure, host, port, path)
            val body = encodeRequest(
                operationId = OP_PRINT_JOB,
                requestId = nextRequestId(),
                operationAttributes = listOf(
                    Attr.string(0x47, "attributes-charset", "utf-8"),
                    Attr.string(0x48, "natural-language", "en"),
                    Attr.string(0x45, "printer-uri", uri),
                    Attr.string(0x42, "requesting-user-name", userName),
                    Attr.string(0x42, "job-name", jobName.take(80)),
                    Attr.string(0x49, "document-format", documentFormat)
                ),
                jobOptions = options,
                document = bytes
            )
            val response = post(uri, body, timeoutMs)
            val parsed = parseResponse(response)
            if (parsed.statusCode !in 0x0000..0x00FF) {
                throw IllegalStateException(parsed.statusMessage ?: "IPP job rejected (0x%04X)".format(parsed.statusCode))
            }
            JobSubmission(
                jobUri = parsed.attributes.first("job-uri"),
                jobId = parsed.attributes.firstInt("job-id"),
                statusCode = parsed.statusCode,
                message = parsed.statusMessage
            )
        }
    }

    suspend fun jobStatus(host: String, port: Int, path: String, secure: Boolean, jobUri: String): Result<JobStatus> =
        withContext(Dispatchers.IO) {
            runCatching {
                val uri = buildUri(secure, host, port, path)
                val body = encodeRequest(
                    operationId = OP_GET_JOB_ATTRIBUTES,
                    requestId = nextRequestId(),
                    operationAttributes = listOf(
                        Attr.string(0x47, "attributes-charset", "utf-8"),
                        Attr.string(0x48, "natural-language", "en"),
                        Attr.string(0x45, "job-uri", jobUri),
                        Attr.string(0x44, "requested-attributes", "job-state"),
                        Attr.string(0x44, "requested-attributes", "job-state-reasons"),
                        Attr.string(0x44, "requested-attributes", "job-impressions-completed"),
                        Attr.string(0x44, "requested-attributes", "job-media-sheets-completed"),
                        Attr.string(0x44, "requested-attributes", "job-state-message")
                    )
                )
                val parsed = parseResponse(post(uri, body, 3500))
                val values = parsed.attributes
                val state = when (values.firstInt("job-state")) {
                    3, 4 -> PrinterState.IDLE
                    5, 6 -> PrinterState.PROCESSING
                    7, 8 -> PrinterState.STOPPED
                    9 -> PrinterState.ONLINE
                    else -> PrinterState.UNKNOWN
                }
                JobStatus(
                    jobState = values.firstInt("job-state") ?: 0,
                    state = state,
                    completedImpressions = values.firstInt("job-impressions-completed"),
                    totalImpressions = values.firstInt("job-impressions"),
                    reasons = values.all("job-state-reasons"),
                    message = values.first("job-state-message")
                )
            }
        }

    // -------------------------------------------------------------- protocol helpers

    private fun buildUri(secure: Boolean, host: String, port: Int, path: String): String {
        val scheme = if (secure) "ipps" else "ipp"
        val cleanPath = if (path.startsWith("/")) path else "/$path"
        return "$scheme://$host:$port$cleanPath"
    }

    private val requestCounter = java.util.concurrent.atomic.AtomicInteger(1)
    private fun nextRequestId(): Int = requestCounter.getAndIncrement()

    private class Attr(val tag: Int, val name: String, val value: ByteArray) {
        companion object {
            fun string(tag: Int, name: String, value: String) = Attr(tag, name, value.toByteArray(Charsets.UTF_8))
        }
    }

    private fun encodeRequest(
        operationId: Int,
        requestId: Int,
        operationAttributes: List<Attr>,
        jobOptions: List<Option> = emptyList(),
        document: ByteArray? = null
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(0x02) // IPP 2.0 — printers negotiate down to 1.1
        out.write(0x00)
        out.write((operationId shr 8) and 0xFF)
        out.write(operationId and 0xFF)
        out.write((requestId shr 24) and 0xFF)
        out.write((requestId shr 16) and 0xFF)
        out.write((requestId shr 8) and 0xFF)
        out.write(requestId and 0xFF)
        out.write(0x01) // operation attributes group
        for (attr in operationAttributes) {
            out.write(attr.tag)
            writeShort(out, attr.name.toByteArray(Charsets.UTF_8).size)
            out.write(attr.name.toByteArray(Charsets.UTF_8))
            writeShort(out, attr.value.size)
            out.write(attr.value)
        }
        if (jobOptions.isNotEmpty()) {
            out.write(0x02) // job attributes group
            for (option in jobOptions) {
                if (option.integer) {
                    val value = option.value.toIntOrNull() ?: 1
                    out.write(0x21)
                    writeShort(out, option.name.toByteArray(Charsets.UTF_8).size)
                    out.write(option.name.toByteArray(Charsets.UTF_8))
                    out.write(0)
                    out.write(4)
                    out.write((value shr 24) and 0xFF)
                    out.write((value shr 16) and 0xFF)
                    out.write((value shr 8) and 0xFF)
                    out.write(value and 0xFF)
                } else {
                    val bytes = option.value.toByteArray(Charsets.UTF_8)
                    out.write(0x44)
                    writeShort(out, option.name.toByteArray(Charsets.UTF_8).size)
                    out.write(option.name.toByteArray(Charsets.UTF_8))
                    writeShort(out, bytes.size)
                    out.write(bytes)
                }
            }
        }
        out.write(0x03) // end of attributes
        if (document != null) out.write(document)
        return out.toByteArray()
    }

    private fun writeShort(out: ByteArrayOutputStream, value: Int) {
        out.write((value shr 8) and 0xFF)
        out.write(value and 0xFF)
    }

    private class AttributeSet {
        private val map = LinkedHashMap<String, MutableList<String>>()
        fun add(name: String, value: String) {
            if (name.isBlank()) return
            map.getOrPut(name) { mutableListOf() }.add(value)
        }

        fun first(name: String): String? = map[name]?.firstOrNull()
        fun all(name: String): List<String> = map[name] ?: emptyList()
        fun firstInt(name: String): Int? = first(name)?.toIntOrNull()
        fun firstBool(name: String): Boolean? = first(name)?.let { it == "true" || it == "1" }
        fun flatten(): Map<String, String> = map.mapValues { it.value.joinToString(", ") }
    }

    private class ParsedResponse(val statusCode: Int, val statusMessage: String?, val attributes: AttributeSet)

    private fun parseResponse(bytes: ByteArray): ParsedResponse {
        if (bytes.size < 8) throw IllegalStateException("Empty IPP response")
        val statusCode = ((bytes[2].toInt() and 0xFF) shl 8) or (bytes[3].toInt() and 0xFF)
        val attributes = AttributeSet()
        var statusMessage: String? = null
        var pos = 8
        var currentName = ""
        var depth = 0
        while (pos < bytes.size) {
            val tag = bytes[pos].toInt() and 0xFF
            pos++
            if (tag == 0x03) break
            if (tag in 0x01..0x05) { currentName = ""; continue }
            if (pos + 2 > bytes.size) break
            val nameLength = ((bytes[pos].toInt() and 0xFF) shl 8) or (bytes[pos + 1].toInt() and 0xFF)
            pos += 2
            val name = if (nameLength > 0 && pos + nameLength <= bytes.size) {
                String(bytes, pos, nameLength, Charsets.UTF_8).also { pos += nameLength }
            } else ""
            if (pos + 2 > bytes.size) break
            val valueLength = ((bytes[pos].toInt() and 0xFF) shl 8) or (bytes[pos + 1].toInt() and 0xFF)
            pos += 2
            if (pos + valueLength > bytes.size) break
            val valueBytes = bytes.copyOfRange(pos, pos + valueLength)
            pos += valueLength

            if (name.isNotEmpty()) currentName = name
            if (tag == 0x34) { depth++; continue }
            if (tag == 0x37) { depth--; continue }
            if (depth > 0) continue

            val value = when (tag) {
                0x21, 0x23 -> readInt(valueBytes).toString()
                0x22 -> if (valueBytes.isNotEmpty() && valueBytes[0].toInt() != 0) "true" else "false"
                0x33 -> if (valueBytes.size >= 8) {
                    "${readInt(valueBytes.copyOfRange(0, 4))}-${readInt(valueBytes.copyOfRange(4, 8))}"
                } else ""
                0x32 -> if (valueBytes.size >= 9) {
                    "${readInt(valueBytes.copyOfRange(0, 4))}dpi"
                } else ""
                0x31 -> valueBytes.size.toString()
                else -> String(valueBytes, Charsets.UTF_8)
            }
            if (tag != 0x7F) attributes.add(currentName, value)
            if (currentName == "status-message") statusMessage = value
        }
        return ParsedResponse(statusCode, statusMessage, attributes)
    }

    private fun readInt(bytes: ByteArray): Int {
        if (bytes.size < 4) return 0
        return ((bytes[0].toInt() and 0xFF) shl 24) or ((bytes[1].toInt() and 0xFF) shl 16) or
            ((bytes[2].toInt() and 0xFF) shl 8) or (bytes[3].toInt() and 0xFF)
    }

    private fun post(uri: String, body: ByteArray, timeoutMs: Int): ByteArray {
        val url = URL(uri)
        val connection = url.openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.connectTimeout = timeoutMs
            connection.readTimeout = timeoutMs
            connection.setRequestProperty("Content-Type", "application/ipp")
            connection.setRequestProperty("Accept", "application/ipp")
            connection.setFixedLengthStreamingMode(body.size)
            if (connection is HttpsURLConnection) {
                connection.sslSocketFactory = connection.sslSocketFactory
            }
            connection.outputStream.use { it.write(body) }
            val code = connection.responseCode
            val stream: InputStream = if (code in 200..299) connection.inputStream else connection.errorStream
                ?: throw IllegalStateException("HTTP $code")
            return stream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
    }
}

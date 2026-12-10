package com.boardified.printing.print

import android.os.ParcelFileDescriptor
import android.print.PrintAttributes
import android.print.PrinterCapabilitiesInfo
import android.print.PrinterId
import android.print.PrinterInfo
import android.printservice.PrintJob
import android.printservice.PrintService
import android.printservice.PrinterDiscoverySession
import com.boardified.printing.BoardifiedApp
import com.boardified.printing.data.db.JobEntity
import com.boardified.printing.domain.DuplexMode
import com.boardified.printing.domain.PaperSize
import com.boardified.printing.pdf.PdfTools
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File
import java.util.Collections

/**
 * Exposes USB OTG printers to the Android print framework so they show up in the system
 * print dialog of any app, like a manufacturer print service. Jobs arrive as PDF and are
 * sent to the printer as PCL 5 raster or PDF, chosen from the printer's own IEEE-1284
 * device ID. Progress is forwarded only when pages are actually written, and a job is
 * marked complete only after the transfer finished and the printer reported no error.
 */
class UsbPrintService : PrintService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cancelledJobs = Collections.synchronizedSet(mutableSetOf<String>())

    private val container get() = (application as BoardifiedApp).container

    override fun onCreatePrinterDiscoverySession(): PrinterDiscoverySession =
        object : PrinterDiscoverySession() {
            override fun onStartPrinterDiscovery(priorityList: MutableList<PrinterId>) {
                runCatching { addPrinters(discoverPrinters()) }
            }

            override fun onStopPrinterDiscovery() = Unit

            override fun onValidatePrinters(printerIds: MutableList<PrinterId>) {
                runCatching { addPrinters(discoverPrinters()) }
            }

            override fun onStartPrinterStateTracking(printerId: PrinterId) {
                runCatching { addPrinters(discoverPrinters()) }
            }

            override fun onStopPrinterStateTracking(printerId: PrinterId) = Unit

            override fun onDestroy() = Unit
        }

    override fun onRequestCancelPrintJob(printJob: PrintJob) {
        cancelledJobs.add(printJob.id.toString())
    }

    override fun onPrintJobQueued(printJob: PrintJob) {
        scope.launch { runJob(printJob) }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun discoverPrinters(): List<PrinterInfo> {
        val usbPrinters = runCatching { container.usb.printers() }.getOrDefault(emptyList())
        return usbPrinters.map { printer ->
            val localId = "usb:${printer.vendorId}:${printer.productId}"
            val id = generatePrinterId(localId)
            val hasLanguage = printer.supportsPcl || printer.supportsPdf
            val capabilities = PrinterCapabilitiesInfo.Builder(id)
                .addMediaSize(PrintAttributes.MediaSize.ISO_A4, true)
                .addMediaSize(PrintAttributes.MediaSize.NA_LETTER, false)
                .addMediaSize(PrintAttributes.MediaSize.ISO_A5, false)
                .addMediaSize(PrintAttributes.MediaSize.ISO_A3, false)
                .addResolution(PrintAttributes.Resolution("300", "300 dpi", 300, 300), true)
                .setColorModes(PrintAttributes.COLOR_MODE_MONOCHROME, PrintAttributes.COLOR_MODE_MONOCHROME)
                .build()
            PrinterInfo.Builder(
                id,
                printer.displayName,
                when {
                    !printer.hasPermission -> PrinterInfo.STATUS_UNAVAILABLE
                    !hasLanguage -> PrinterInfo.STATUS_UNAVAILABLE
                    printer.statusText == "Paper empty" -> PrinterInfo.STATUS_UNAVAILABLE
                    else -> PrinterInfo.STATUS_IDLE
                }
            )
                .setDescription(
                    when {
                        !printer.hasPermission -> "Grant USB access in BOARDIFIED"
                        printer.supportsPcl -> "USB · PCL 5 raster"
                        printer.supportsPdf -> "USB · PDF"
                        else -> "USB · ${printer.languageSummary}"
                    }
                )
                .setCapabilities(capabilities)
                .build()
        }
    }

    private suspend fun runJob(printJob: PrintJob) {
        val info = printJob.info
        val label = info.label?.toString() ?: "Document"
        val localId = info.printerId?.localId
        val parts = localId?.split(":")
        val vendorId = parts?.getOrNull(1)?.toIntOrNull()
        val productId = parts?.getOrNull(2)?.toIntOrNull()
        var jobRowId: Long? = null
        var pdf: File? = null

        try {
            printJob.start()
            val device = container.usb.resolveDevice(null, vendorId, productId)
            if (device == null) {
                fail(printJob, "USB printer is not connected")
                return
            }
            if (!container.usb.hasPermission(device)) {
                fail(printJob, "Grant USB access in BOARDIFIED, then print again")
                return
            }
            val identity = container.usb.identity(device)
            val language = when {
                identity?.supportsPcl == true -> "PCL"
                identity?.supportsPdf == true -> "PDF"
                else -> {
                    fail(
                        printJob,
                        "This printer reports " +
                            identity?.commandSets?.joinToString(", ").orEmpty().ifBlank { "no PCL or PDF" }
                    )
                    return
                }
            }
            val document = copyDocument(printJob)
            pdf = document
            val attributes = info.attributes
            val copies = info.copies.coerceIn(1, 99)
            val pageCount = PdfTools.pageCount(document)
            jobRowId = container.database.jobDao().insert(
                JobEntity(
                    documentId = null,
                    documentName = label,
                    printerId = localId,
                    printerName = info.printerId?.localId ?: "USB printer",
                    route = "USB",
                    status = "PRINTING",
                    pages = pageCount,
                    copies = copies,
                    paperSize = paperName(attributes.mediaSize),
                    colorMode = "MONOCHROME",
                    darknessPreset = "ORIGINAL",
                    enhancementMode = "TEXT",
                    enhanceSummary = "",
                    settingsSummary = "Android print dialog · USB",
                    progress = null,
                    message = "Sending over USB ($language)",
                    error = null,
                    ippJobUri = null,
                    createdAt = System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis()
                )
            )

            container.usb.open(device).getOrThrow().use { connection ->
                if (language == "PDF") {
                    val total = document.length().coerceAtLeast(1L)
                    repeat(copies) { copy ->
                        document.inputStream().use { stream ->
                            connection.writeStream(stream, total) { written, _ ->
                                if (isCancelled(printJob)) throw JobCancelled()
                                val progress = (copy + written.toFloat() / total) / copies
                                printJob.setProgress(progress)
                                updateJob(jobRowId, "PRINTING", "Sending over USB")
                            }
                        }
                    }
                } else {
                    val dpi = 300
                    val pages = pageCount.coerceAtLeast(1)
                    val targetWidth = (paperWidthMm(attributes.mediaSize) / 25.4f * dpi).toInt()
                    val output = connection.outputStream()
                    var first: android.graphics.Bitmap? = null
                    try {
                        first = PdfTools.renderPage(document, 0, targetWidth, forPrint = true)
                            ?: error("The document could not be rendered")
                        output.write(
                            PclRasterEncoder.jobHeader(
                                paper = paperSize(attributes.mediaSize),
                                landscape = first.width > first.height,
                                copies = copies,
                                duplex = duplexOf(attributes.duplexMode),
                                dpi = dpi
                            )
                        )
                        for (index in 0 until pages) {
                            if (isCancelled(printJob)) throw JobCancelled()
                            val bitmap = if (index == 0) first
                            else PdfTools.renderPage(document, index, targetWidth, forPrint = true)
                            if (bitmap == null) continue
                            PclRasterEncoder.encodePage(bitmap, threshold = 180, out = output)
                            if (bitmap !== first) bitmap.recycle()
                            printJob.setProgress((index + 1f) / pages)
                            updateJob(jobRowId, "PRINTING", "Sending page ${index + 1} of $pages over USB")
                        }
                        output.write(PclRasterEncoder.jobTrailer())
                        output.flush()
                    } finally {
                        first?.let { if (!it.isRecycled) it.recycle() }
                    }
                }
            }

            val status = container.usb.status(device)
            when {
                status?.paperEmpty == true -> {
                    updateJob(jobRowId, "FAILED", null, "The printer is out of paper")
                    printJob.fail("The printer is out of paper")
                }
                status?.error == true -> {
                    updateJob(jobRowId, "FAILED", null, "The printer reported an error")
                    printJob.fail("The printer reported an error")
                }
                else -> {
                    updateJob(jobRowId, "COMPLETED", "Transferred over USB ($language)")
                    printJob.complete()
                }
            }
        } catch (cancelled: JobCancelled) {
            updateJob(jobRowId, "CANCELLED", "Cancelled")
            runCatching { printJob.cancel() }
        } catch (t: Throwable) {
            updateJob(jobRowId, "FAILED", null, t.message ?: "USB printing failed")
            runCatching { printJob.fail(t.message ?: "USB printing failed") }
        } finally {
            runCatching { pdf?.delete() }
        }
    }

    private fun isCancelled(printJob: PrintJob): Boolean =
        printJob.isCancelled || cancelledJobs.contains(printJob.id.toString())

    private fun fail(printJob: PrintJob, message: String) {
        runCatching { printJob.fail(message) }
    }

    private fun updateJob(id: Long?, status: String, message: String?, error: String? = null) {
        val jobId = id ?: return
        scope.launch {
            runCatching {
                container.database.jobDao().updateStatus(
                    jobId, status, message, null, error, System.currentTimeMillis(), null
                )
            }
        }
    }

    private fun copyDocument(printJob: PrintJob): File {
        val directory = File(cacheDir, "usb-jobs").apply { mkdirs() }
        val file = File(directory, "job-${System.currentTimeMillis()}.pdf")
        ParcelFileDescriptor.AutoCloseInputStream(printJob.document.data).use { input ->
            file.outputStream().use { output -> input.copyTo(output, 64 * 1024) }
        }
        return file
    }

    private fun paperSize(media: PrintAttributes.MediaSize?): PaperSize {
        if (media == null) return PaperSize.A4
        val longSide = maxOf(media.widthMils, media.heightMils)
        val shortSide = minOf(media.widthMils, media.heightMils)
        fun matches(size: PrintAttributes.MediaSize): Boolean =
            maxOf(size.widthMils, size.heightMils) == longSide &&
                minOf(size.widthMils, size.heightMils) == shortSide
        return when {
            matches(PrintAttributes.MediaSize.ISO_A3) -> PaperSize.A3
            matches(PrintAttributes.MediaSize.ISO_A5) -> PaperSize.A5
            matches(PrintAttributes.MediaSize.NA_LETTER) -> PaperSize.LETTER
            matches(PrintAttributes.MediaSize.NA_LEGAL) -> PaperSize.LEGAL
            else -> PaperSize.A4
        }
    }

    private fun paperName(media: PrintAttributes.MediaSize?): String = paperSize(media).label

    private fun paperWidthMm(media: PrintAttributes.MediaSize?): Float =
        (media?.widthMils ?: PrintAttributes.MediaSize.ISO_A4.widthMils) / 1000f * 25.4f

    private fun duplexOf(mode: Int): DuplexMode = when (mode) {
        PrintAttributes.DUPLEX_MODE_LONG_EDGE -> DuplexMode.LONG_EDGE
        PrintAttributes.DUPLEX_MODE_SHORT_EDGE -> DuplexMode.SHORT_EDGE
        else -> DuplexMode.SINGLE_SIDED
    }

    private class JobCancelled : RuntimeException("Cancelled")
}

package com.boardified.printing.print

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import com.boardified.printing.data.db.JobDao
import com.boardified.printing.domain.ColorMode
import com.boardified.printing.domain.DocumentInfo
import com.boardified.printing.domain.DuplexMode
import com.boardified.printing.domain.JobRoute
import com.boardified.printing.domain.JobStatus
import com.boardified.printing.domain.PaperSize
import com.boardified.printing.domain.PrintQuality
import com.boardified.printing.domain.PrintSettings
import com.boardified.printing.domain.PrinterInfo
import com.boardified.printing.pdf.PdfTools
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Submits jobs either through the Android print framework (the reliable path for printers
 * that have a print service, including the HP LaserJet 1005 via HP Print Service Plugin)
 * or directly over IPP when the printer advertises PDF support. Job state is written to
 * Room as it changes; nothing is reported as complete unless the printer confirms it.
 */
class PrintCoordinator(
    private val context: Context,
    private val jobDao: JobDao,
    private val preparer: PrintPreparer,
    private val usb: UsbPrinterManager
) {

    data class Submission(val jobId: Long, val message: String)

    suspend fun submitSystemPrint(
        activity: Activity,
        document: DocumentInfo,
        settings: PrintSettings,
        printer: PrinterInfo?,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): Submission {
        val jobId = jobDao.insert(
            baseJob(
                document = document,
                settings = settings,
                printer = printer,
                route = JobRoute.SYSTEM_PRINT,
                status = JobStatus.PROCESSING,
                message = "Preparing pages"
            )
        )
        try {
            val prepared = preparer.prepare(document, settings) { done, total ->
                onProgress(done, total)
                CoroutineScope(Dispatchers.IO).launch {
                    jobDao.updateStatus(jobId, JobStatus.PROCESSING.name, "Enhancing page $done of $total", null, null, System.currentTimeMillis(), null)
                }
            }
            withContext(Dispatchers.Main) {
                val printManager = activity.getSystemService(PrintManager::class.java)
                    ?: error("Printing is not available on this device")
                val adapter = PdfFilePrintAdapter(
                    file = prepared.file,
                    pageCount = prepared.sheetCount,
                    onWritten = { written ->
                        CoroutineScope(Dispatchers.IO).launch {
                            if (written) {
                                jobDao.updateStatus(
                                    jobId, JobStatus.SENT.name,
                                    "Sent to the Android print system", null, null,
                                    System.currentTimeMillis(), null
                                )
                            } else {
                                jobDao.updateStatus(
                                    jobId, JobStatus.CANCELLED.name,
                                    "Print dialog closed before sending", null, null,
                                    System.currentTimeMillis(), null
                                )
                            }
                        }
                    }
                )
                printManager.print(
                    "BOARDIFIED · ${document.name.take(40)}",
                    adapter,
                    buildAttributes(settings)
                )
            }
            return Submission(jobId, "Print dialog opened")
        } catch (t: Throwable) {
            jobDao.updateStatus(
                jobId, JobStatus.FAILED.name, null, null,
                t.message ?: "Could not prepare the print job", System.currentTimeMillis(), null
            )
            throw t
        }
    }


    /**
     * Sends the prepared job straight to a USB OTG printer. The page description language
     * comes from the printer's own IEEE-1284 device ID: PCL 5 raster or PDF. Anything else
     * fails with an explanation instead of writing bytes the printer cannot interpret.
     */
    suspend fun submitUsb(
        document: DocumentInfo,
        settings: PrintSettings,
        printer: PrinterInfo,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): Submission {
        val device = usb.resolveDevice(printer.usbDeviceId, printer.usbVendorId, printer.usbProductId)
            ?: throw PrintFailure(
                PrintFailureCode.NOT_CONNECTED,
                "Printer not connected",
                "The USB printer is not attached.",
                "Reconnect the printer and try again"
            )
        if (!usb.hasPermission(device)) {
            throw PrintFailure(
                PrintFailureCode.NO_PERMISSION,
                "USB access needed",
                "Android has not granted BOARDIFIED access to this printer.",
                "Grant USB access on the Printers screen"
            )
        }
        val identity = usb.identity(device)
        val commandSets = identity?.commandSets?.takeIf { it.isNotEmpty() }
            ?: printer.capabilities.documentFormats
        val language = PrinterLanguages.classify(commandSets)
        val profile = PrinterCompatibility.resolve(
            model = identity?.model ?: printer.model,
            manufacturer = identity?.manufacturer ?: printer.name,
            vendorId = device.vendorId,
            productId = device.productId,
            language = language
        )
        val pdl = when (language) {
            is PrintLanguage.Pcl -> "PCL"
            PrintLanguage.Pdf -> "PDF"
            is PrintLanguage.HostBased -> throw PrintFailure(
                PrintFailureCode.DRIVER_MISSING,
                "Compatible driver required",
                "${profile?.id?.replace('-', ' ') ?: "This printer"} reports ${language.host.token}, a " +
                    "host-based language with no PCL or PDF interpreter. BOARDIFIED will not send it page " +
                    "data it cannot render. The page must be rasterised by ${profile?.desktopDriver ?: language.host.desktopDriver}.",
                "Use the Android print service or a print host"
            )
            PrintLanguage.Unknown -> throw PrintFailure(
                PrintFailureCode.UNSUPPORTED_LANGUAGE,
                "Unsupported printer language",
                "The printer did not report PCL or PDF support, so nothing was transmitted.",
                "Run diagnostics to read its device ID"
            )
        }
        val jobId = jobDao.insert(
            baseJob(
                document = document,
                settings = settings,
                printer = printer,
                route = JobRoute.USB,
                status = JobStatus.PROCESSING,
                message = "Preparing pages"
            )
        )
        try {
            val prepared = preparer.prepare(document, settings) { done, total ->
                onProgress(done, total)
                CoroutineScope(Dispatchers.IO).launch {
                    jobDao.updateStatus(
                        jobId, JobStatus.PROCESSING.name, "Enhancing page $done of $total",
                        null, null, System.currentTimeMillis(), null
                    )
                }
            }
            usb.open(device).getOrThrow().use { connection ->
                jobDao.updateStatus(
                    jobId, JobStatus.PRINTING.name, "Sending over USB", 0f, null,
                    System.currentTimeMillis(), null
                )
                var lastUpdate = 0L
                suspend fun reportProgress(progress: Float, message: String) {
                    val now = System.currentTimeMillis()
                    if (now - lastUpdate < 350 && progress < 1f) return
                    lastUpdate = now
                    jobDao.updateStatus(
                        jobId, JobStatus.PRINTING.name, message, progress, null, now, null
                    )
                }

                if (pdl == "PDF") {
                    val total = prepared.file.length().coerceAtLeast(1L)
                    val copies = settings.copies.coerceIn(1, 99)
                    repeat(copies) { copy ->
                        prepared.file.inputStream().use { stream ->
                            connection.writeStream(stream, total) { written, _ ->
                                val overall = (copy + written.toFloat() / total) / copies
                                reportProgress(overall, "Sending over USB (${(overall * 100).toInt()}%)")
                            }
                        }
                    }
                } else {
                    val pages = PdfTools.pageCount(prepared.file).coerceAtLeast(1)
                    val output = connection.outputStream()
                    var firstPage: android.graphics.Bitmap? = null
                    try {
                        val dpi = 300
                        val targetWidth = (settings.paperSize.widthMm / 25.4f * dpi).toInt()
                        firstPage = PdfTools.renderPage(prepared.file, 0, targetWidth, forPrint = true)
                            ?: error("The prepared document could not be rendered")
                        val landscape = firstPage.width > firstPage.height
                        output.write(
                            PclRasterEncoder.jobHeader(
                                paper = settings.paperSize,
                                landscape = landscape,
                                copies = settings.copies,
                                duplex = settings.duplex,
                                dpi = dpi
                            )
                        )
                        for (index in 0 until pages) {
                            val bitmap = if (index == 0) firstPage else
                                PdfTools.renderPage(prepared.file, index, targetWidth, forPrint = true)
                            if (bitmap == null) continue
                            PclRasterEncoder.encodePage(bitmap, threshold = 180, out = output)
                            if (bitmap !== firstPage) bitmap.recycle()
                            reportProgress(
                                (index + 1f) / pages,
                                "Sending page ${index + 1} of $pages over USB"
                            )
                        }
                        output.write(PclRasterEncoder.jobTrailer())
                        output.flush()
                    } finally {
                        firstPage?.let { if (!it.isRecycled) it.recycle() }
                    }
                }
            }
            val status = usb.status(device)
            when {
                status?.paperEmpty == true -> {
                    jobDao.updateStatus(
                        jobId, JobStatus.FAILED.name, null, null,
                        "The printer reports that it is out of paper", System.currentTimeMillis(), null
                    )
                    return Submission(jobId, "Sent, but the printer is out of paper")
                }
                status?.error == true -> {
                    jobDao.updateStatus(
                        jobId, JobStatus.FAILED.name, null, null,
                        "The printer reported an error after the job (status ${status.raw})",
                        System.currentTimeMillis(), null
                    )
                    return Submission(jobId, "The printer reported an error")
                }
                else -> {
                    val note = status?.let { " · ${it.describe()}" } ?: ""
                    jobDao.updateStatus(
                        jobId, JobStatus.COMPLETED.name,
                        "Transferred over USB ($pdl)$note", 1f, null,
                        System.currentTimeMillis(), null
                    )
                    return Submission(jobId, "Sent to ${printer.name} over USB")
                }
            }
        } catch (t: Throwable) {
            jobDao.updateStatus(
                jobId, JobStatus.FAILED.name, null, null,
                t.message ?: "USB printing failed", System.currentTimeMillis(), null
            )
            throw t
        }
    }

    suspend fun submitDirectIpp(
        document: DocumentInfo,
        settings: PrintSettings,
        printer: PrinterInfo,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): Submission {
        val host = printer.host ?: error("This printer has no network address")
        if (!printer.capabilities.supportsPdf) {
            error("This printer does not advertise PDF support. Use the Android print dialog with a print service instead.")
        }
        val jobId = jobDao.insert(
            baseJob(
                document = document,
                settings = settings,
                printer = printer,
                route = JobRoute.DIRECT_IPP,
                status = JobStatus.PROCESSING,
                message = "Preparing pages"
            )
        )
        try {
            val prepared = preparer.prepare(document, settings) { done, total -> onProgress(done, total) }
            jobDao.updateStatus(jobId, JobStatus.PRINTING.name, "Uploading to printer", null, null, System.currentTimeMillis(), null)
            val bytes = prepared.file.readBytes()
            val options = buildIppOptions(settings)
            val result = IppClient.printJob(
                host = host,
                port = printer.port,
                path = printer.ippPath,
                secure = printer.secure,
                jobName = document.name.take(60),
                userName = "boardified",
                documentFormat = "application/pdf",
                bytes = bytes,
                options = options
            )
            val submission = result.getOrThrow()
            jobDao.updateStatus(
                jobId, JobStatus.PRINTING.name, "Job accepted by printer", 0f, null,
                System.currentTimeMillis(), submission.jobUri
            )
            submission.jobUri?.let { uri ->
                startIppPolling(jobId, printer, uri, prepared.sheetCount)
            }
            return Submission(jobId, "Job accepted by ${printer.name}")
        } catch (t: Throwable) {
            jobDao.updateStatus(
                jobId, JobStatus.FAILED.name, null, null,
                t.message ?: "IPP job failed", System.currentTimeMillis(), null
            )
            throw t
        }
    }

    private fun startIppPolling(jobId: Long, printer: PrinterInfo, jobUri: String, pages: Int) {
        val host = printer.host ?: return
        CoroutineScope(Dispatchers.IO).launch {
            var attempts = 0
            while (attempts < 120) {
                delay(2500)
                attempts++
                val status = IppClient.jobStatus(host, printer.port, printer.ippPath, printer.secure, jobUri)
                    .getOrNull() ?: continue
                val progress = status.completedImpressions?.let { done ->
                    if (pages > 0) (done.toFloat() / pages).coerceIn(0f, 1f) else null
                }
                when {
                    status.isCompleted -> {
                        jobDao.updateStatus(
                            jobId, JobStatus.COMPLETED.name, "Printed by the printer", 1f, null,
                            System.currentTimeMillis(), null
                        )
                        return@launch
                    }
                    status.isStopped -> {
                        jobDao.updateStatus(
                            jobId, JobStatus.FAILED.name, null,
                            progress, status.message ?: status.reasons.joinToString(), System.currentTimeMillis(), null
                        )
                        return@launch
                    }
                    else -> jobDao.updateStatus(
                        jobId, JobStatus.PRINTING.name, status.message ?: "Printing", progress, null,
                        System.currentTimeMillis(), null
                    )
                }
            }
            jobDao.updateStatus(
                jobId, JobStatus.SENT.name,
                "Printer stopped reporting progress", null, null,
                System.currentTimeMillis(), null
            )
        }
    }

    fun buildAttributes(settings: PrintSettings): PrintAttributes {
        val media = when (settings.paperSize) {
            PaperSize.A4 -> PrintAttributes.MediaSize.ISO_A4
            PaperSize.A3 -> PrintAttributes.MediaSize.ISO_A3
            PaperSize.A5 -> PrintAttributes.MediaSize.ISO_A5
            PaperSize.LETTER -> PrintAttributes.MediaSize.NA_LETTER
            PaperSize.LEGAL -> PrintAttributes.MediaSize.NA_LEGAL
            PaperSize.A6 -> PrintAttributes.MediaSize.ISO_A6
            PaperSize.CUSTOM -> PrintAttributes.MediaSize(
                "custom", "Custom", settings.paperSize.widthMm.toInt(), settings.paperSize.heightMm.toInt()
            )
        }
        val dpi = when (settings.quality) {
            PrintQuality.DRAFT -> 300
            PrintQuality.NORMAL -> 600
            PrintQuality.HIGH -> 600
            PrintQuality.BEST -> 1200
        }
        val builder = PrintAttributes.Builder()
            .setMediaSize(
                if (settings.orientation == com.boardified.printing.domain.Orientation.LANDSCAPE) {
                    media.asLandscape()
                } else {
                    media.asPortrait()
                }
            )
            .setResolution(PrintAttributes.Resolution("boardified", "$dpi dpi", dpi, dpi))
            .setMinMargins(
                PrintAttributes.Margins(
                    (settings.marginMm * 1000 / 25.4).toInt(),
                    (settings.marginMm * 1000 / 25.4).toInt(),
                    (settings.marginMm * 1000 / 25.4).toInt(),
                    (settings.marginMm * 1000 / 25.4).toInt()
                )
            )
            .setColorMode(
                if (settings.colorMode == ColorMode.COLOUR) PrintAttributes.COLOR_MODE_COLOR
                else PrintAttributes.COLOR_MODE_MONOCHROME
            )
        val duplex = when (settings.duplex) {
            DuplexMode.SINGLE_SIDED -> PrintAttributes.DUPLEX_MODE_NONE
            DuplexMode.LONG_EDGE -> PrintAttributes.DUPLEX_MODE_LONG_EDGE
            DuplexMode.SHORT_EDGE -> PrintAttributes.DUPLEX_MODE_SHORT_EDGE
        }
        builder.setDuplexMode(duplex)
        return builder.build()
    }

    private fun buildIppOptions(settings: PrintSettings): List<IppClient.Option> {
        val media = when (settings.paperSize) {
            PaperSize.A4 -> "iso_a4_210x297mm"
            PaperSize.A3 -> "iso_a3_297x420mm"
            PaperSize.A5 -> "iso_a5_148x210mm"
            PaperSize.LETTER -> "na_letter_8.5x11in"
            PaperSize.LEGAL -> "na_legal_8.5x14in"
            PaperSize.A6 -> "iso_a6_105x148mm"
            PaperSize.CUSTOM -> "iso_a4_210x297mm"
        }
        val sides = when (settings.duplex) {
            DuplexMode.SINGLE_SIDED -> "one-sided"
            DuplexMode.LONG_EDGE -> "two-sided-long-edge"
            DuplexMode.SHORT_EDGE -> "two-sided-short-edge"
        }
        return listOf(
            IppClient.Option("copies", settings.copies.coerceIn(1, 99).toString(), integer = true),
            IppClient.Option("sides", sides),
            IppClient.Option("media", media),
            IppClient.Option(
                "print-color-mode",
                if (settings.colorMode == ColorMode.COLOUR) "color" else "monochrome"
            )
        )
    }

    private fun baseJob(
        document: DocumentInfo,
        settings: PrintSettings,
        printer: PrinterInfo?,
        route: JobRoute,
        status: JobStatus,
        message: String
    ) = com.boardified.printing.data.db.JobEntity(
        documentId = document.id,
        documentName = document.name,
        printerId = printer?.id,
        printerName = printer?.name ?: "Android print dialog",
        route = route.name,
        status = status.name,
        pages = preparer.sheetCount(settings, if (document.isPdf) document.pageCount else 1),
        copies = settings.copies,
        paperSize = settings.paperSize.label,
        colorMode = settings.colorMode.name,
        darknessPreset = settings.darknessPreset.name,
        enhancementMode = settings.enhancementMode.name,
        enhanceSummary = settings.enhanceParams.describe(),
        settingsSummary = settings.summary(),
        progress = null,
        message = message,
        error = null,
        ippJobUri = null,
        createdAt = System.currentTimeMillis(),
        updatedAt = System.currentTimeMillis()
    )

    /** Streams an already-prepared PDF into the Android print framework. */
    private class PdfFilePrintAdapter(
        private val file: File,
        private val pageCount: Int,
        private val onWritten: (Boolean) -> Unit
    ) : PrintDocumentAdapter() {

        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes?,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback,
            extras: Bundle?
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback.onLayoutCancelled()
                return
            }
            val info = PrintDocumentInfo.Builder(file.name)
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(pageCount)
                .build()
            callback.onLayoutFinished(info, true)
        }

        override fun onWrite(
            pages: Array<out PageRange>?,
            destination: ParcelFileDescriptor,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback
        ) {
            try {
                FileInputStream(file).use { input ->
                    FileOutputStream(destination.fileDescriptor).use { output ->
                        input.copyTo(output, 64 * 1024)
                    }
                }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                onWritten(true)
            } catch (t: Throwable) {
                callback.onWriteFailed(t.message)
                onWritten(false)
            }
        }

        override fun onFinish() {
            // The prepared file is kept until the user clears temporary files so that a
            // retry does not need to re-render every page.
        }
    }
}

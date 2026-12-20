package com.boardified.printing.ui

import android.app.Activity
import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.boardified.printing.BoardifiedApp
import com.boardified.printing.data.prefs.AppSettings
import com.boardified.printing.domain.AppLanguage
import com.boardified.printing.domain.DocumentInfo
import com.boardified.printing.domain.JobStatus
import com.boardified.printing.domain.PrintJob
import com.boardified.printing.domain.PrintPreset
import com.boardified.printing.domain.PrintSettings
import com.boardified.printing.domain.PrinterCapabilities
import com.boardified.printing.domain.PrinterInfo
import com.boardified.printing.domain.PrinterKind
import com.boardified.printing.domain.PrinterState
import com.boardified.printing.domain.UsbPrinter
import com.boardified.printing.print.BackendDecision
import com.boardified.printing.print.BackendSelector
import com.boardified.printing.print.PrintBackend
import com.boardified.printing.print.PrintFailure
import com.boardified.printing.print.PrintFailureCode
import com.boardified.printing.print.PrinterCompatibility
import com.boardified.printing.print.PrinterDiscovery
import com.boardified.printing.print.PrinterLanguages
import com.boardified.printing.print.UsbPortStatus
import com.boardified.printing.util.LocaleStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** App-wide state: settings, printers, documents, jobs and presets. */
class AppViewModel(private val app: BoardifiedApp) : ViewModel() {

    private val container = app.container

    val settings: StateFlow<AppSettings> = container.settings.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val documents: StateFlow<List<DocumentInfo>> = container.documents.documents
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedPrinters: StateFlow<List<PrinterInfo>> = container.printers.printers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val discoveredPrinters: StateFlow<List<PrinterInfo>> = container.discovery.printers
        .map { it.values.sortedBy { p -> p.name } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val scanning: StateFlow<Boolean> = container.discovery.scanning
    val discoveryLog: StateFlow<List<String>> = container.discovery.diagnosticsLog

    val jobs: StateFlow<List<PrintJob>> = container.jobs.jobs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeJobs: StateFlow<List<PrintJob>> = container.jobs.activeJobs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val presets: StateFlow<List<PrintPreset>> = container.presets.presets
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val liveStatus = MutableStateFlow<Map<String, PrinterInfo>>(emptyMap())

    /** Saved printers enriched with the latest verified status. */
    val printers: StateFlow<List<PrinterInfo>> = combine(savedPrinters, liveStatus) { saved, live ->
        saved.map { printer -> live[printer.id]?.copy(isSaved = true, isDefault = printer.isDefault) ?: printer }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val defaultPrinter: StateFlow<PrinterInfo?> = combine(printers, settings) { list, s ->
        list.firstOrNull { it.id == s.defaultPrinterId } ?: list.firstOrNull { it.isDefault }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _printServices = MutableStateFlow<List<PrinterDiscovery.AndroidPrintService>>(emptyList())
    val printServices: StateFlow<List<PrinterDiscovery.AndroidPrintService>> = _printServices.asStateFlow()

    private val _usbPrinters = MutableStateFlow<List<UsbPrinter>>(emptyList())
    val usbPrinters: StateFlow<List<UsbPrinter>> = _usbPrinters.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val _openDocument = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val openDocument: SharedFlow<String> = _openDocument.asSharedFlow()

    private val _importing = MutableStateFlow(false)
    val importing: StateFlow<Boolean> = _importing.asStateFlow()

    private val _printingProgress = MutableStateFlow<PrintProgress?>(null)
    val printingProgress: StateFlow<PrintProgress?> = _printingProgress.asStateFlow()

    data class PrintProgress(val documentName: String, val done: Int, val total: Int, val stage: String)

    init {
        refreshCatalogues()
        viewModelScope.launch {
            container.settings.settings.collect { s ->
                if (s.discoverUsb) refreshUsb() else _usbPrinters.value = emptyList()
            }
        }
    }

    // ---------------------------------------------------------------- discovery

    fun startDiscovery() {
        container.discovery.startScan()
        refreshCatalogues()
    }

    fun stopDiscovery() = container.discovery.stopScan()

    fun refreshCatalogues() {
        _printServices.value = container.discovery.printServices()
        refreshUsb()
    }

    fun refreshUsb() {
        _usbPrinters.value = runCatching { container.usb.printers() }.getOrDefault(emptyList())
    }

    fun requestUsbPermission(deviceId: Int, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val granted = container.usb.requestPermission(deviceId)
            refreshUsb()
            onResult(granted)
        }
    }

    /**
     * Grants USB access, reads the printer's own device ID and saves it as a printer.
     * A printer that reports no usable page description language is still saved, but it
     * is flagged so printing explains why it cannot be driven directly.
     */
    fun connectUsbPrinter(deviceId: Int, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val granted = container.usb.requestPermission(deviceId)
            refreshUsb()
            if (!granted) {
                _messages.emit("USB access was not granted")
                onResult(false)
                return@launch
            }
            val device = container.usb.findDevice(deviceId)
            if (device == null) {
                _messages.emit("The USB printer was unplugged")
                onResult(false)
                return@launch
            }
            val identity = runCatching { container.usb.identity(device) }.getOrNull()
            val status = runCatching { container.usb.status(device) }.getOrNull()
            val formats = identity?.commandSets.orEmpty()
            val language = PrinterLanguages.classify(formats)
            val printer = PrinterInfo(
                id = "usb:${device.vendorId}:${device.productId}",
                name = identity?.displayName ?: device.productName ?: "USB printer",
                model = identity?.model,
                kind = PrinterKind.USB,
                capabilities = PrinterCapabilities(
                    mediaSizes = listOf("A4", "Letter", "A5", "A3", "Legal"),
                    documentFormats = formats,
                    makeAndModel = identity?.model,
                    colorSupported = false,
                    paperStatus = status?.describe()
                ),
                reachable = true,
                state = if (status?.error == false) PrinterState.IDLE else PrinterState.UNKNOWN,
                statusText = buildString {
                    append(language.label)
                    status?.let { append(" · ").append(it.describe()) }
                },
                usbDeviceId = device.deviceId,
                usbVendorId = device.vendorId,
                usbProductId = device.productId
            )
            val isFirst = container.printers.all().isEmpty()
            container.printers.save(printer, makeDefault = isFirst)
            liveStatus.value = liveStatus.value + (printer.id to printer)
            _messages.emit(
                if (PrinterLanguages.isDirectlyPrintable(language)) {
                    "${printer.name} added over USB (${language.label})"
                } else {
                    "${printer.name} added — ${language.label}. Direct USB printing is not possible; " +
                        "open the printer for the supported routes."
                }
            )
            onResult(true)
        }
    }

    /** Re-reads port status for a saved USB printer and refreshes the live badge. */
    fun refreshUsbPrinter(printer: PrinterInfo) {
        viewModelScope.launch {
            val device = container.usb.resolveDevice(printer.usbDeviceId, printer.usbVendorId, printer.usbProductId)
            if (device == null) {
                liveStatus.value = liveStatus.value + (
                    printer.id to printer.copy(
                        reachable = false,
                        state = PrinterState.OFFLINE,
                        statusText = "Not connected"
                    )
                )
                return@launch
            }
            if (!container.usb.hasPermission(device)) {
                liveStatus.value = liveStatus.value + (
                    printer.id to printer.copy(reachable = false, statusText = "USB access needed")
                )
                return@launch
            }
            val status = runCatching { container.usb.status(device) }.getOrNull()
            liveStatus.value = liveStatus.value + (
                printer.id to printer.copy(
                    reachable = true,
                    usbDeviceId = device.deviceId,
                    state = if (status?.error == false) PrinterState.IDLE else PrinterState.UNKNOWN,
                    statusText = status?.describe() ?: printer.statusText
                )
            )
        }
    }

    fun usbPortStatus(printer: PrinterInfo): UsbPortStatus? {
        val device = container.usb.resolveDevice(printer.usbDeviceId, printer.usbVendorId, printer.usbProductId)
            ?: return null
        return runCatching { container.usb.status(device) }.getOrNull()
    }

    fun addPrinterByAddress(host: String, port: Int?, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val printer = container.discovery.addManual(host, port)
            if (printer != null) {
                container.printers.save(printer, makeDefault = container.printers.all().isEmpty())
                liveStatus.value = liveStatus.value + (printer.id to printer)
                _messages.emit(if (printer.reachable) "Printer saved and verified" else "Printer saved — not reachable yet")
                onResult(printer.reachable)
            } else {
                _messages.emit("No printer answered at that address")
                onResult(false)
            }
        }
    }

    fun saveDiscoveredPrinter(printer: PrinterInfo) {
        viewModelScope.launch {
            val isFirst = container.printers.all().isEmpty()
            container.printers.save(printer.copy(isSaved = true), makeDefault = isFirst)
            _messages.emit("${printer.name} saved")
        }
    }

    fun setDefaultPrinter(id: String) {
        viewModelScope.launch {
            container.printers.setDefault(id)
            container.settings.update { it.copy(defaultPrinterId = id) }
            _messages.emit("Default printer updated")
        }
    }

    fun deletePrinter(id: String) {
        viewModelScope.launch {
            container.printers.delete(id)
            if (settings.value.defaultPrinterId == id) {
                container.settings.update { it.copy(defaultPrinterId = null) }
            }
            liveStatus.value = liveStatus.value - id
            _messages.emit("Printer removed")
        }
    }

    fun refreshPrinter(printer: PrinterInfo) {
        if (printer.isUsb) {
            refreshUsbPrinter(printer)
            return
        }
        viewModelScope.launch {
            val updated = container.discovery.refresh(printer)
            liveStatus.value = liveStatus.value + (printer.id to updated)
        }
    }

    fun refreshAllPrinters() {
        viewModelScope.launch {
            container.printers.all().forEach { printer ->
                if (printer.isUsb) {
                    refreshUsbPrinter(printer)
                } else {
                    val updated = container.discovery.refresh(printer)
                    liveStatus.value = liveStatus.value + (printer.id to updated)
                }
            }
        }
    }

    // ---------------------------------------------------------------- documents

    /** A document arrived through ACTION_SEND/VIEW: skip onboarding and open it. */
    fun onSharedIntent(uris: List<Uri>) {
        if (!settings.value.onboardingDone) markOnboardingDone()
        importUris(uris)
    }

    fun importUris(uris: List<Uri>, openAfterImport: Boolean = true) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _importing.value = true
            var firstId: String? = null
            var failures = 0
            for (uri in uris) {
                runCatching { container.documents.importUri(uri) }
                    .onSuccess { doc -> if (firstId == null) firstId = doc.id }
                    .onFailure { failures++ }
            }
            _importing.value = false
            when {
                firstId != null && failures == 0 -> {
                    _messages.emit(if (uris.size > 1) "${uris.size} files imported" else "Document imported")
                    if (openAfterImport) _openDocument.emit(firstId!!)
                }
                firstId != null -> _messages.emit("Imported with $failures error(s)")
                else -> _messages.emit("Could not import the selected file")
            }
        }
    }

    fun importStream(name: String, mime: String, input: java.io.InputStream) {
        viewModelScope.launch {
            _importing.value = true
            runCatching { container.documents.importStream(input, name, mime) }
                .onSuccess { _openDocument.emit(it.id) }
                .onFailure { _messages.emit(it.message ?: "Import failed") }
            _importing.value = false
        }
    }

    fun deleteDocument(document: DocumentInfo) {
        viewModelScope.launch {
            container.documents.delete(document.id)
            _messages.emit("Document deleted")
        }
    }

    fun renameDocument(document: DocumentInfo, name: String) {
        viewModelScope.launch {
            container.documents.rename(document.id, name)
            _messages.emit("Document renamed")
        }
    }

    fun duplicateDocument(document: DocumentInfo) {
        viewModelScope.launch {
            runCatching { container.documents.duplicate(document.id) }
                .onSuccess { _messages.emit("Document duplicated") }
                .onFailure { _messages.emit("Could not duplicate the document") }
        }
    }

    suspend fun document(id: String): DocumentInfo? = container.documents.get(id)

    fun mergeDocuments(documents: List<DocumentInfo>, onDone: (String?) -> Unit = {}) {
        viewModelScope.launch {
            val pdfs = documents.filter { it.isPdf }
            if (pdfs.size < 2) {
                _messages.emit("Select at least two PDF documents")
                onDone(null)
                return@launch
            }
            runCatching {
                val out = java.io.File(app.cacheDir, "exports/merged_${System.currentTimeMillis()}.pdf")
                    .apply { parentFile?.mkdirs() }
                withContext(Dispatchers.IO) {
                    com.boardified.printing.pdf.PdfTools.merge(pdfs.map { java.io.File(it.path) }, out)
                }
                val merged = container.documents.saveNewFile(out, "Merged document.pdf")
                out.delete()
                merged
            }.onSuccess {
                _messages.emit("Documents merged")
                onDone(it.id)
            }.onFailure {
                _messages.emit(it.message ?: "Merge failed")
                onDone(null)
            }
        }
    }

    fun splitDocument(document: DocumentInfo, chunkSize: Int) {
        viewModelScope.launch {
            runCatching {
                val dir = java.io.File(app.cacheDir, "exports").apply { mkdirs() }
                val parts = withContext(Dispatchers.IO) {
                    com.boardified.printing.pdf.PdfTools.splitIntoChunks(
                        java.io.File(document.path), chunkSize, dir,
                        document.name.substringBeforeLast('.')
                    )
                }
                parts.forEach { part ->
                    container.documents.saveNewFile(part, part.name)
                    part.delete()
                }
                parts.size
            }.onSuccess { count -> _messages.emit("Created $count document(s)") }
                .onFailure { _messages.emit(it.message ?: "Split failed") }
        }
    }

    // ---------------------------------------------------------------- presets

    fun savePreset(preset: PrintPreset, onSaved: (Long) -> Unit = {}) {
        viewModelScope.launch {
            val id = container.presets.save(preset)
            _messages.emit("Preset saved")
            onSaved(id)
        }
    }

    fun deletePreset(preset: PrintPreset) {
        viewModelScope.launch {
            container.presets.delete(preset.id)
            _messages.emit("Preset deleted")
        }
    }

    fun duplicatePreset(preset: PrintPreset) {
        viewModelScope.launch {
            container.presets.save(preset.copy(id = 0, name = "${preset.name} (copy)", builtIn = false))
            _messages.emit("Preset duplicated")
        }
    }

    // ---------------------------------------------------------------- settings

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            container.settings.update(transform)
        }
    }

    fun setLanguage(language: AppLanguage) {
        LocaleStore.set(app, language.code)
        updateSettings { it.copy(language = language) }
    }

    fun markOnboardingDone() {
        updateSettings { it.copy(onboardingDone = true) }
    }

    fun resetPreferences() {
        viewModelScope.launch {
            container.settings.update { AppSettings(onboardingDone = true) }
            _messages.emit("Preferences reset")
        }
    }

    fun clearTemporaryFiles() {
        viewModelScope.launch {
            container.cleanupTemporaryFiles()
            _messages.emit("Temporary files cleared")
        }
    }

    fun temporaryFileSize(): Long = container.temporaryFileSize()

    // ---------------------------------------------------------------- jobs

    fun cancelJob(job: PrintJob) {
        viewModelScope.launch {
            container.jobs.cancel(job.id)
            _messages.emit("Job cancelled")
        }
    }

    fun removeJob(job: PrintJob) {
        viewModelScope.launch { container.jobs.remove(job.id) }
    }

    fun clearFinishedJobs() {
        viewModelScope.launch { container.jobs.clearFinished() }
    }

    fun deleteHistory() {
        viewModelScope.launch {
            container.jobs.deleteAll()
            _messages.emit("History deleted")
        }
    }

    fun exportHistory(context: Context, uri: Uri) {
        viewModelScope.launch {
            val rows = jobs.value
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write("BOARDIFIED print history\n\n".toByteArray())
                    out.write("document,date,printer,pages,copies,paper,colour,darkness,mode,status,error\n".toByteArray())
                    rows.forEach { job ->
                        val line = listOf(
                            job.documentName, job.createdAt.toString(), job.printerName,
                            job.pages.toString(), job.copies.toString(), job.paperSize.label,
                            job.colorMode.label, job.darknessPreset.label, job.enhancementMode.label,
                            job.status.label, job.error ?: ""
                        ).joinToString(",") { "\"" + it.replace("\"", "'") + "\"" }
                        out.write((line + "\n").toByteArray())
                    }
                } ?: error("Cannot write to the selected file")
            }.onSuccess { _messages.emit("History exported") }
                .onFailure { _messages.emit("Could not export history") }
        }
    }

    fun retryJob(job: PrintJob) {
        viewModelScope.launch {
            container.jobs.retry(job.id)
            _messages.emit("Job re-queued — open the document to print again")
        }
    }

    // ---------------------------------------------------------------- printing

    /**
     * The single source of truth for "can BOARDIFIED print this printer, and how".
     * Uses the languages stored when the printer was added so the UI never blocks on USB I/O.
     */
    fun backendDecision(printer: PrinterInfo): BackendDecision {
        val device = if (printer.isUsb) {
            container.usb.resolveDevice(printer.usbDeviceId, printer.usbVendorId, printer.usbProductId)
        } else null
        val languages = printer.capabilities.documentFormats
        val language = PrinterLanguages.classify(languages)
        val profile = PrinterCompatibility.resolve(
            model = printer.model ?: printer.capabilities.makeAndModel,
            manufacturer = null,
            vendorId = printer.usbVendorId,
            productId = printer.usbProductId,
            language = language
        )
        val hpService = _printServices.value.firstOrNull { it.packageName == HP_PRINT_SERVICE }
        val hosts = printers.value.count { !it.isUsb && it.reachable }
        return BackendSelector.decide(
            language = language,
            profile = profile,
            connected = !printer.isUsb || device != null,
            hasPermission = !printer.isUsb || (device != null && container.usb.hasPermission(device)),
            hpServiceInstalled = hpService != null,
            hpServiceEnabled = hpService?.enabled == true,
            printHostCount = hosts
        )
    }

    fun print(
        activity: Activity,
        document: DocumentInfo,
        settings: PrintSettings,
        printer: PrinterInfo?,
        directIpp: Boolean,
        preferSystem: Boolean = false,
        onFinished: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            val inFlight = setOf(JobStatus.PENDING, JobStatus.PROCESSING, JobStatus.PRINTING)
            val active = activeJobs.value.any {
                it.documentId == document.id && it.printerId == printer?.id && it.status in inFlight
            }
            if (active) {
                _messages.emit("This document is already queued for that printer")
                onFinished(Result.failure(IllegalStateException("Duplicate job")))
                return@launch
            }
            _printingProgress.value = PrintProgress(document.name, 0, document.pageCount, "Preparing")
            try {
                val onProgress: (Int, Int) -> Unit = { done, total ->
                    _printingProgress.value = PrintProgress(document.name, done, total, "Enhancing")
                }
                if (printer?.isUsb == true && !preferSystem) {
                    val decision = backendDecision(printer)
                    when (decision.backend) {
                        PrintBackend.DIRECT_PCL, PrintBackend.DIRECT_PDF -> {
                            container.coordinator.submitUsb(document, settings, printer, onProgress)
                            _messages.emit("Sent to ${printer.name} over USB")
                        }
                        PrintBackend.SYSTEM_SERVICE -> {
                            container.coordinator.submitSystemPrint(activity, document, settings, printer, onProgress)
                            _messages.emit(
                                "Handed to the Android print service. ${decision.headline}."
                            )
                        }
                        else -> {
                            _printingProgress.value = null
                            val failure = PrintFailure(
                                code = PrintFailureCode.DRIVER_MISSING,
                                headline = decision.headline,
                                detail = decision.detail,
                                action = decision.action
                            )
                            _messages.emit(
                                if (decision.backend == PrintBackend.PRINT_HOST) {
                                    "Print through your print host instead: ${decision.detail}"
                                } else {
                                    "${decision.headline} ${decision.detail}"
                                }
                            )
                            onFinished(Result.failure(failure))
                            return@launch
                        }
                    }
                } else if (directIpp && printer != null) {
                    container.coordinator.submitDirectIpp(document, settings, printer, onProgress)
                    _messages.emit("Job sent to ${printer.name}")
                } else {
                    container.coordinator.submitSystemPrint(activity, document, settings, printer, onProgress)
                    _messages.emit("Print dialog opened")
                }
                _printingProgress.value = null
                onFinished(Result.success(Unit))
            } catch (t: Throwable) {
                _printingProgress.value = null
                _messages.emit(t.message ?: "Printing failed")
                onFinished(Result.failure(t))
            }
        }
    }

    fun buildDefaultSettings(): PrintSettings {
        val s = settings.value
        return PrintSettings(
            paperSize = s.defaultPaper,
            orientation = s.defaultOrientation,
            quality = s.defaultQuality,
            colorMode = if (s.defaultGrayscale) com.boardified.printing.domain.ColorMode.GRAYSCALE
            else com.boardified.printing.domain.ColorMode.COLOUR,
            duplex = s.defaultDuplex,
            marginMm = s.defaultMarginMm,
            pagesPerSheet = s.defaultPagesPerSheet,
            enhanceParams = com.boardified.printing.domain.EnhanceParams.forPreset(s.defaultDarknessPreset)
                .let { base -> com.boardified.printing.domain.EnhanceParams.forMode(s.defaultMode) }
                .let { base ->
                    if (s.defaultDarknessPreset == com.boardified.printing.domain.DarknessPreset.ORIGINAL) base
                    else com.boardified.printing.domain.EnhanceParams.forPreset(s.defaultDarknessPreset)
                },
            enhancementMode = s.defaultMode,
            darknessPreset = s.defaultDarknessPreset
        )
    }

    data class Diagnostics(
        val printer: PrinterInfo,
        val reachable: Boolean,
        val ippResponded: Boolean,
        val openPorts: Map<Int, Boolean>,
        val state: com.boardified.printing.domain.PrinterState,
        val reasons: List<String>,
        val capabilities: com.boardified.printing.domain.PrinterCapabilities,
        val raw: Map<String, String>,
        val log: List<String>,
        val hpPluginInstalled: Boolean,
        val printServiceCount: Int
    )

    suspend fun diagnose(printer: PrinterInfo): Diagnostics {
        val host = printer.host
        val ports = if (host != null) {
            listOf(631, 9100, 515, 80).associateWith { port ->
                container.discovery.tcpProbe(host, port, 900)
            }
        } else emptyMap()
        var ippOk = false
        var state = com.boardified.printing.domain.PrinterState.OFFLINE
        var reasons: List<String> = emptyList()
        var caps = printer.capabilities
        var raw: Map<String, String> = emptyMap()
        if (host != null) {
            val probe = com.boardified.printing.print.IppClient.probe(
                host, printer.port, printer.ippPath.ifBlank { "/ipp/print" }, printer.secure
            )
            probe.onSuccess { result ->
                ippOk = true
                state = result.state
                reasons = result.stateReasons
                caps = result.capabilities
                raw = result.capabilities.raw
            }
        }
        val services = container.discovery.printServices()
        if (printer.isUsb) {
            val device = container.usb.resolveDevice(printer.usbDeviceId, printer.usbVendorId, printer.usbProductId)
            val identity = device?.let { runCatching { container.usb.identity(it) }.getOrNull() }
            val portStatus = device?.let { runCatching { container.usb.status(it) }.getOrNull() }
            val present = device != null
            val permitted = device?.let { container.usb.hasPermission(it) } == true
            return Diagnostics(
                printer = printer,
                reachable = present && permitted,
                ippResponded = false,
                openPorts = emptyMap(),
                state = when {
                    !present -> com.boardified.printing.domain.PrinterState.OFFLINE
                    portStatus?.error == true -> com.boardified.printing.domain.PrinterState.STOPPED
                    else -> com.boardified.printing.domain.PrinterState.IDLE
                },
                reasons = buildList {
                    if (!present) add("USB device not attached")
                    if (present && !permitted) add("USB access not granted")
                    identity?.commandSets?.forEach { add("Language: $it") }
                },
                capabilities = printer.capabilities.copy(
                    documentFormats = identity?.commandSets.orEmpty().ifEmpty { printer.capabilities.documentFormats },
                    makeAndModel = identity?.model ?: printer.model
                ),
                raw = mapOf(
                    "Device ID" to (identity?.raw ?: "not reported"),
                    "VID:PID" to "${printer.usbVendorId ?: 0}:${printer.usbProductId ?: 0}",
                    "Port status" to (portStatus?.let { "${it.raw} · ${it.describe()}" } ?: "not reported")
                ),
                log = container.discovery.diagnosticsLog.value,
                hpPluginInstalled = isPackageInstalled("com.hp.android.printservice"),
                printServiceCount = services.size
            )
        }
        return Diagnostics(
            printer = printer,
            reachable = ippOk || ports.values.any { it },
            ippResponded = ippOk,
            openPorts = ports,
            state = state,
            reasons = reasons,
            capabilities = caps,
            raw = raw,
            log = container.discovery.diagnosticsLog.value,
            hpPluginInstalled = isPackageInstalled("com.hp.android.printservice"),
            printServiceCount = services.size
        )
    }

    private fun isPackageInstalled(packageName: String): Boolean = runCatching {
        app.packageManager.getPackageInfo(packageName, 0)
        true
    }.getOrDefault(false)

    fun exportCombinedPdf(
        context: Context,
        documents: List<DocumentInfo>,
        settings: PrintSettings,
        quality: Int,
        uri: Uri,
        onDone: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            val temps = mutableListOf<java.io.File>()
            runCatching {
                require(documents.isNotEmpty()) { "Select at least one document" }
                val prepared = mutableListOf<java.io.File>()
                for ((index, doc) in documents.withIndex()) {
                    _printingProgress.value = PrintProgress(doc.name, index, documents.size, "Preparing")
                    val result = container.preparer.prepare(
                        doc,
                        settings.copy(
                            pageSelection = com.boardified.printing.domain.PageSelection.ALL,
                            pagesPerSheet = com.boardified.printing.domain.PagesPerSheet.ONE,
                            booklet = false
                        )
                    ) { done, total ->
                        _printingProgress.value = PrintProgress(doc.name, done, total, "Enhancing")
                    }
                    prepared.add(result.file)
                    temps.add(result.file)
                }
                val output = if (prepared.size == 1) prepared.first() else {
                    val merged = java.io.File(app.cacheDir, "exports/combined_" + System.currentTimeMillis() + ".pdf")
                        .apply { parentFile?.mkdirs() }
                    withContext(Dispatchers.IO) {
                        com.boardified.printing.pdf.PdfTools.merge(prepared, merged)
                    }
                    temps.add(merged)
                    merged
                }
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        output.inputStream().use { it.copyTo(out, 64 * 1024) }
                    } ?: error("Cannot write to the selected location")
                }
            }.onSuccess {
                _messages.emit("PDF saved")
                onDone(true)
            }.onFailure {
                _messages.emit(it.message ?: "Could not create the PDF")
                onDone(false)
            }
            _printingProgress.value = null
            temps.forEach { it.delete() }
        }
    }

    fun message(text: String) {
        viewModelScope.launch { _messages.emit(text) }
    }

    companion object {
        const val HP_PRINT_SERVICE = "com.hp.android.printservice"
        fun factory(app: BoardifiedApp): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = AppViewModel(app) as T
        }
    }
}

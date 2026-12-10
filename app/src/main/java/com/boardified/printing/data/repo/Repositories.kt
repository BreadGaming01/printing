package com.boardified.printing.data.repo

import com.boardified.printing.data.db.JobDao
import com.boardified.printing.data.db.JobEntity
import com.boardified.printing.data.db.PresetDao
import com.boardified.printing.data.db.PresetEntity
import com.boardified.printing.data.db.PrinterDao
import com.boardified.printing.data.db.PrinterEntity
import com.boardified.printing.domain.ColorMode
import com.boardified.printing.domain.DarknessPreset
import com.boardified.printing.domain.DuplexMode
import com.boardified.printing.domain.EnhanceParams
import com.boardified.printing.domain.EnhancementMode
import com.boardified.printing.domain.JobRoute
import com.boardified.printing.domain.JobStatus
import com.boardified.printing.domain.Orientation
import com.boardified.printing.domain.PaperSize
import com.boardified.printing.domain.PrintJob
import com.boardified.printing.domain.PrintPreset
import com.boardified.printing.domain.PrinterCapabilities
import com.boardified.printing.domain.PrinterInfo
import com.boardified.printing.domain.PrinterKind
import com.boardified.printing.domain.PrinterState
import com.boardified.printing.util.PresetCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class PrinterRepository(private val dao: PrinterDao) {

    val printers: Flow<List<PrinterInfo>> = dao.observeAll().map { list -> list.map(::toDomain) }

    suspend fun all(): List<PrinterInfo> = withContext(Dispatchers.IO) { dao.getAll().map(::toDomain) }

    suspend fun get(id: String): PrinterInfo? = withContext(Dispatchers.IO) { dao.get(id)?.let(::toDomain) }

    suspend fun defaultPrinter(): PrinterInfo? = withContext(Dispatchers.IO) { dao.getDefault()?.let(::toDomain) }

    suspend fun save(printer: PrinterInfo, makeDefault: Boolean = false) = withContext(Dispatchers.IO) {
        if (makeDefault) dao.clearDefaults()
        dao.upsert(toEntity(printer.copy(isDefault = makeDefault)))
    }

    suspend fun setDefault(id: String) = withContext(Dispatchers.IO) {
        dao.clearDefaults()
        dao.markDefault(id)
    }

    suspend fun updateLastSeen(id: String) = withContext(Dispatchers.IO) {
        dao.updateLastSeen(id, System.currentTimeMillis())
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) { dao.delete(id) }

    fun toDomain(entity: PrinterEntity) = PrinterInfo(
        id = entity.id,
        name = entity.name,
        model = entity.model,
        host = entity.host,
        port = entity.port,
        kind = runCatching { PrinterKind.valueOf(entity.kind) }.getOrDefault(PrinterKind.MANUAL),
        serviceName = entity.serviceName,
        servicePackage = entity.servicePackage,
        capabilities = PrinterCapabilities(
            mediaSizes = entity.mediaSizes.split("|").filter { it.isNotBlank() },
            documentFormats = entity.documentFormats.split("|").filter { it.isNotBlank() },
            colorSupported = entity.colorSupported,
            duplexSupported = entity.duplexSupported,
            makeAndModel = entity.model
        ),
        reachable = false,
        state = PrinterState.UNKNOWN,
        ippPath = entity.ippPath,
        secure = entity.secure,
        lastSeen = entity.lastSeen,
        isSaved = true,
        isDefault = entity.isDefault,
        usbDeviceId = entity.usbDeviceId,
        usbVendorId = entity.usbVendorId,
        usbProductId = entity.usbProductId
    )

    private fun toEntity(printer: PrinterInfo) = PrinterEntity(
        id = printer.id,
        name = printer.name,
        model = printer.model,
        host = printer.host,
        port = printer.port,
        kind = printer.kind.name,
        serviceName = printer.serviceName,
        servicePackage = printer.servicePackage,
        ippPath = printer.ippPath,
        secure = printer.secure,
        mediaSizes = printer.capabilities.mediaSizes.joinToString("|"),
        documentFormats = printer.capabilities.documentFormats.joinToString("|"),
        colorSupported = printer.capabilities.colorSupported,
        duplexSupported = printer.capabilities.duplexSupported,
        lastSeen = System.currentTimeMillis(),
        isDefault = printer.isDefault,
        usbDeviceId = printer.usbDeviceId,
        usbVendorId = printer.usbVendorId,
        usbProductId = printer.usbProductId
    )
}

class JobRepository(private val dao: JobDao) {

    val jobs: Flow<List<PrintJob>> = dao.observeAll().map { list -> list.map(::toDomain) }
    val activeJobs: Flow<List<PrintJob>> = dao.observeActive().map { list -> list.map(::toDomain) }
    val recentJobs: Flow<List<PrintJob>> = dao.observeRecent(6).map { list -> list.map(::toDomain) }

    suspend fun get(id: Long): PrintJob? = withContext(Dispatchers.IO) { dao.get(id)?.let(::toDomain) }

    suspend fun insert(job: PrintJob): Long = withContext(Dispatchers.IO) {
        dao.insert(
            JobEntity(
                documentId = job.documentId,
                documentName = job.documentName,
                printerId = job.printerId,
                printerName = job.printerName,
                route = job.route.name,
                status = job.status.name,
                pages = job.pages,
                copies = job.copies,
                paperSize = job.paperSize.label,
                colorMode = job.colorMode.name,
                darknessPreset = job.darknessPreset.name,
                enhancementMode = job.enhancementMode.name,
                enhanceSummary = job.enhanceSummary,
                settingsSummary = job.settingsSummary,
                progress = job.progress,
                message = job.message,
                error = job.error,
                ippJobUri = job.ippJobUri,
                createdAt = job.createdAt,
                updatedAt = job.updatedAt
            )
        )
    }

    suspend fun updateStatus(id: Long, status: JobStatus, message: String? = null, error: String? = null, progress: Float? = null) =
        withContext(Dispatchers.IO) {
            dao.updateStatus(id, status.name, message, progress, error, System.currentTimeMillis(), null)
        }

    suspend fun cancel(id: Long) = updateStatus(id, JobStatus.CANCELLED, "Cancelled by user")
    suspend fun retry(id: Long) = updateStatus(id, JobStatus.PENDING, "Queued for retry")
    suspend fun remove(id: Long) = withContext(Dispatchers.IO) { dao.delete(id) }
    suspend fun clearFinished() = withContext(Dispatchers.IO) { dao.clearFinished() }
    suspend fun deleteAll() = withContext(Dispatchers.IO) { dao.deleteAll() }
    suspend fun pruneOlderThan(days: Int) = withContext(Dispatchers.IO) {
        if (days <= 0) return@withContext
        val cutoff = System.currentTimeMillis() - days * 86_400_000L
        dao.deleteFinishedBefore(cutoff)
    }

    fun toDomain(entity: JobEntity) = PrintJob(
        id = entity.id,
        documentId = entity.documentId,
        documentName = entity.documentName,
        printerId = entity.printerId,
        printerName = entity.printerName,
        route = runCatching { JobRoute.valueOf(entity.route) }.getOrDefault(JobRoute.SYSTEM_PRINT),
        status = runCatching { JobStatus.valueOf(entity.status) }.getOrDefault(JobStatus.PENDING),
        pages = entity.pages,
        copies = entity.copies,
        paperSize = PaperSize.fromLabel(entity.paperSize),
        colorMode = ColorMode.fromLabel(entity.colorMode),
        darknessPreset = DarknessPreset.fromLabel(entity.darknessPreset),
        enhancementMode = EnhancementMode.fromLabel(entity.enhancementMode),
        enhanceSummary = entity.enhanceSummary,
        settingsSummary = entity.settingsSummary,
        progress = entity.progress,
        message = entity.message,
        error = entity.error,
        ippJobUri = entity.ippJobUri,
        createdAt = entity.createdAt,
        updatedAt = entity.updatedAt
    )
}

class PresetRepository(private val dao: PresetDao) {

    val presets: Flow<List<PrintPreset>> = dao.observeAll().map { list -> list.mapNotNull(::toDomain) }

    suspend fun all(): List<PrintPreset> = withContext(Dispatchers.IO) {
        dao.getAll().mapNotNull(::toDomain)
    }

    suspend fun get(id: Long): PrintPreset? = withContext(Dispatchers.IO) { dao.get(id)?.let(::toDomain) }

    suspend fun save(preset: PrintPreset): Long = withContext(Dispatchers.IO) {
        dao.upsert(
            PresetEntity(
                id = preset.id,
                name = preset.name,
                builtIn = preset.builtIn,
                payload = PresetCodec.encode(preset),
                createdAt = preset.createdAt
            )
        )
    }

    suspend fun delete(id: Long) = withContext(Dispatchers.IO) { dao.delete(id) }

    suspend fun seedBuiltIns() = withContext(Dispatchers.IO) {
        if (dao.count() > 0) return@withContext
        builtIns().forEach { preset ->
            dao.upsert(
                PresetEntity(
                    name = preset.name,
                    builtIn = true,
                    payload = PresetCodec.encode(preset),
                    createdAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun builtIns(): List<PrintPreset> = listOf(
        PrintPreset(
            name = "HP LaserJet 1005 MFP — Faint Print",
            builtIn = true,
            enhanceParams = EnhanceParams.forPreset(DarknessPreset.FAINT_PRINTER),
            mode = EnhancementMode.LOW_TONER,
            darknessPreset = DarknessPreset.FAINT_PRINTER,
            paperSize = PaperSize.A4,
            orientation = Orientation.PORTRAIT,
            colorMode = ColorMode.GRAYSCALE,
            duplex = DuplexMode.SINGLE_SIDED
        ),
        PrintPreset(
            name = "School Notes — Extra Dark",
            builtIn = true,
            enhanceParams = EnhanceParams.forPreset(DarknessPreset.EXTRA_DARK),
            mode = EnhancementMode.SCHOOL,
            darknessPreset = DarknessPreset.EXTRA_DARK,
            paperSize = PaperSize.A4,
            orientation = Orientation.PORTRAIT,
            colorMode = ColorMode.GRAYSCALE,
            duplex = DuplexMode.SINGLE_SIDED
        ),
        PrintPreset(
            name = "Normal Document",
            builtIn = true,
            enhanceParams = EnhanceParams.forMode(EnhancementMode.TEXT),
            mode = EnhancementMode.TEXT,
            darknessPreset = DarknessPreset.SLIGHTLY_DARKER,
            paperSize = PaperSize.A4,
            orientation = Orientation.PORTRAIT,
            colorMode = ColorMode.GRAYSCALE,
            duplex = DuplexMode.SINGLE_SIDED
        ),
        PrintPreset(
            name = "Photocopy",
            builtIn = true,
            enhanceParams = EnhanceParams.forPreset(DarknessPreset.PHOTOCOPY),
            mode = EnhancementMode.PHOTOCOPY,
            darknessPreset = DarknessPreset.PHOTOCOPY,
            paperSize = PaperSize.A4,
            orientation = Orientation.PORTRAIT,
            colorMode = ColorMode.GRAYSCALE,
            duplex = DuplexMode.SINGLE_SIDED
        ),
        PrintPreset(
            name = "Black-and-White Exam Paper",
            builtIn = true,
            enhanceParams = EnhanceParams.forPreset(DarknessPreset.TEXT_ONLY_BLACK),
            mode = EnhancementMode.MAX_BLACK,
            darknessPreset = DarknessPreset.TEXT_ONLY_BLACK,
            paperSize = PaperSize.A4,
            orientation = Orientation.PORTRAIT,
            colorMode = ColorMode.BLACK_AND_WHITE,
            duplex = DuplexMode.SINGLE_SIDED
        ),
        PrintPreset(
            name = "Image Printing",
            builtIn = true,
            enhanceParams = EnhanceParams(grayscale = false, contrast = 8f),
            mode = EnhancementMode.TEXT,
            darknessPreset = DarknessPreset.ORIGINAL,
            paperSize = PaperSize.A4,
            orientation = Orientation.PORTRAIT,
            colorMode = ColorMode.COLOUR,
            duplex = DuplexMode.SINGLE_SIDED
        )
    )

    private fun toDomain(entity: PresetEntity): PrintPreset? =
        PresetCodec.decode(entity.payload, entity.id, entity.name, entity.builtIn, entity.createdAt)
}

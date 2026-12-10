package com.boardified.printing

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.boardified.printing.data.db.AppDatabase
import com.boardified.printing.data.prefs.SettingsRepository
import com.boardified.printing.data.repo.DocumentRepository
import com.boardified.printing.data.repo.JobRepository
import com.boardified.printing.data.repo.PresetRepository
import com.boardified.printing.data.repo.PrinterRepository
import com.boardified.printing.print.PrintCoordinator
import com.boardified.printing.print.PrintPreparer
import com.boardified.printing.print.PrinterDiscovery
import com.boardified.printing.print.UsbPrinterManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

/** Manual dependency container. Keeps the app free of DI frameworks and reflection. */
class AppContainer(private val context: Context) {

    val database: AppDatabase = AppDatabase.get(context)
    val settings = SettingsRepository(context)
    val documents = DocumentRepository(context, database.documentDao())
    val printers = PrinterRepository(database.printerDao())
    val jobs = JobRepository(database.jobDao())
    val presets = PresetRepository(database.presetDao())
    val discovery = PrinterDiscovery(context)
    val usb = UsbPrinterManager(context)
    val preparer = PrintPreparer(context)
    val coordinator = PrintCoordinator(context, database.jobDao(), preparer, usb)

    suspend fun bootstrap() = withContext(Dispatchers.IO) {
        presets.seedBuiltIns()
        val retention = runCatching { settings.settings.first() }.getOrNull()?.historyRetentionDays ?: 90
        if (retention > 0) jobs.pruneOlderThan(retention)
        cleanupTemporaryFiles()
    }

    suspend fun cleanupTemporaryFiles(): Long = withContext(Dispatchers.IO) {
        val cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(2)
        var freed = 0L
        listOf(File(context.cacheDir, "print"), File(context.cacheDir, "shared"), File(context.cacheDir, "exports"))
            .forEach { dir ->
                dir.listFiles()?.forEach { file ->
                    if (file.lastModified() < cutoff) {
                        freed += file.length()
                        file.delete()
                    }
                }
            }
        freed
    }

    fun temporaryFileSize(): Long {
        return listOf(File(context.cacheDir, "print"), File(context.cacheDir, "shared"), File(context.cacheDir, "exports"))
            .sumOf { dir -> dir.listFiles()?.sumOf { it.length() } ?: 0L }
    }

    fun scheduleMaintenance() {
        val request = PeriodicWorkRequestBuilder<MaintenanceWorker>(1, TimeUnit.DAYS).build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork("boardified-maintenance", ExistingPeriodicWorkPolicy.KEEP, request)
    }
}

/**
 * Daily housekeeping: removes prepared print files, temporary imports and expired history.
 * Documents the user imported are never touched.
 */
class MaintenanceWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as BoardifiedApp).container
        return runCatching {
            container.cleanupTemporaryFiles()
            val retention = container.settings.settings.first().historyRetentionDays
            container.jobs.pruneOlderThan(retention)
            Result.success()
        }.getOrElse { Result.success() }
    }
}

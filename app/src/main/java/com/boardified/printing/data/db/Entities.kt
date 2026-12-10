package com.boardified.printing.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "documents")
data class DocumentEntity(
    @PrimaryKey val id: String,
    val name: String,
    val path: String,
    val mimeType: String,
    val sizeBytes: Long,
    val pageCount: Int,
    val addedAt: Long,
    val lastOpenedAt: Long,
    val sourceUri: String?
)

@Entity(tableName = "printers")
data class PrinterEntity(
    @PrimaryKey val id: String,
    val name: String,
    val model: String?,
    val host: String?,
    val port: Int,
    val kind: String,
    val serviceName: String?,
    val servicePackage: String?,
    val ippPath: String,
    val secure: Boolean,
    val mediaSizes: String,
    val documentFormats: String,
    val colorSupported: Boolean?,
    val duplexSupported: Boolean?,
    val lastSeen: Long,
    val isDefault: Boolean,
    val usbDeviceId: Int? = null,
    val usbVendorId: Int? = null,
    val usbProductId: Int? = null
)

@Entity(tableName = "jobs")
data class JobEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val documentId: String?,
    val documentName: String,
    val printerId: String?,
    val printerName: String,
    val route: String,
    val status: String,
    val pages: Int,
    val copies: Int,
    val paperSize: String,
    val colorMode: String,
    val darknessPreset: String,
    val enhancementMode: String,
    val enhanceSummary: String,
    val settingsSummary: String,
    val progress: Float?,
    val message: String?,
    val error: String?,
    val ippJobUri: String?,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(tableName = "presets")
data class PresetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val builtIn: Boolean,
    val payload: String,
    val createdAt: Long
)

package com.boardified.printing.data.repo

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.boardified.printing.data.db.DocumentDao
import com.boardified.printing.data.db.DocumentEntity
import com.boardified.printing.domain.DocumentInfo
import com.boardified.printing.pdf.PdfTools
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.util.UUID

/**
 * Owns the app's local document store. Files are copied into app-private storage on import
 * so that processing never depends on a temporary URI grant, and so that "recent documents"
 * keeps working after a reboot. Nothing leaves the device.
 */
class DocumentRepository(
    private val context: Context,
    private val dao: DocumentDao
) {

    val documents: Flow<List<DocumentInfo>> = dao.observeAll().map { list -> list.map(::toDomain) }

    private val documentsDir: File
        get() = File(context.filesDir, "documents").apply { mkdirs() }

    fun fileOf(document: DocumentInfo): File = File(document.path)

    suspend fun get(id: String): DocumentInfo? = withContext(Dispatchers.IO) {
        dao.get(id)?.let(::toDomain)
    }

    suspend fun recent(limit: Int = 8): List<DocumentInfo> = withContext(Dispatchers.IO) {
        dao.recent(limit).map(::toDomain)
    }

    suspend fun importUri(uri: Uri, preferredName: String? = null): DocumentInfo = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri) ?: guessMime(preferredName ?: uri.lastPathSegment.orEmpty())
        val displayName = preferredName ?: queryName(uri) ?: "Document"
        val input = resolver.openInputStream(uri)
            ?: throw IllegalStateException("Cannot open the selected file")
        input.use { importStream(it, displayName, mime) }
    }

    suspend fun importStream(input: InputStream, displayName: String, mimeType: String): DocumentInfo =
        withContext(Dispatchers.IO) {
            val safeName = displayName.ifBlank { "Document" }
            val extension = safeName.substringAfterLast('.', "").lowercase()
            val id = UUID.randomUUID().toString()
            val temp = File(documentsDir, "$id.${extension.ifEmpty { extensionFor(mimeType) }}")
            temp.outputStream().use { output -> input.copyTo(output, 64 * 1024) }
            if (temp.length() == 0L) {
                temp.delete()
                throw IllegalStateException("The file is empty")
            }
            finalizeImport(id, temp, safeName, mimeType)
        }

    private suspend fun finalizeImport(id: String, temp: File, safeName: String, mimeType: String): DocumentInfo {
        var file = temp
        var mime = mimeType
        if (mime.startsWith("text/") || mime == "application/octet-stream" && safeName.endsWith(".txt")) {
            val pdf = File(documentsDir, "$id.pdf")
            runCatching { PdfTools.textFileToPdf(temp, pdf, safeName) }
                .onSuccess {
                    temp.delete()
                    file = pdf
                    mime = "application/pdf"
                }
        }
        val pages = when {
            mime.contains("pdf", true) -> PdfTools.pageCount(file)
            mime.startsWith("image/") -> 1
            else -> 1
        }
        if (mime.contains("pdf", true) && pages == 0) {
            file.delete()
            throw IllegalStateException("This PDF cannot be read. It may be damaged or password protected.")
        }
        val now = System.currentTimeMillis()
        val entity = DocumentEntity(
            id = id,
            name = safeName,
            path = file.absolutePath,
            mimeType = mime,
            sizeBytes = file.length(),
            pageCount = pages,
            addedAt = now,
            lastOpenedAt = now,
            sourceUri = null
        )
        dao.upsert(entity)
        return toDomain(entity)
    }

    /** Saves edited page content as a new document revision. */
    suspend fun saveRevision(source: DocumentInfo, newFile: File, newName: String? = null): DocumentInfo =
        withContext(Dispatchers.IO) {
            val id = UUID.randomUUID().toString()
            val target = File(documentsDir, "$id.pdf")
            newFile.copyTo(target, overwrite = true)
            val now = System.currentTimeMillis()
            val entity = DocumentEntity(
                id = id,
                name = newName ?: source.name,
                path = target.absolutePath,
                mimeType = "application/pdf",
                sizeBytes = target.length(),
                pageCount = PdfTools.pageCount(target),
                addedAt = now,
                lastOpenedAt = now,
                sourceUri = null
            )
            dao.upsert(entity)
            toDomain(entity)
        }

    suspend fun saveNewFile(file: File, name: String, mime: String = "application/pdf"): DocumentInfo =
        withContext(Dispatchers.IO) {
            val id = UUID.randomUUID().toString()
            val target = File(documentsDir, "$id.pdf")
            file.copyTo(target, overwrite = true)
            val now = System.currentTimeMillis()
            val entity = DocumentEntity(
                id = id,
                name = name,
                path = target.absolutePath,
                mimeType = mime,
                sizeBytes = target.length(),
                pageCount = PdfTools.pageCount(target),
                addedAt = now,
                lastOpenedAt = now,
                sourceUri = null
            )
            dao.upsert(entity)
            toDomain(entity)
        }

    suspend fun rename(id: String, name: String) = withContext(Dispatchers.IO) {
        dao.rename(id, name)
    }

    suspend fun touch(id: String) = withContext(Dispatchers.IO) {
        dao.touch(id, System.currentTimeMillis())
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        val entity = dao.get(id)
        if (entity != null) {
            runCatching { File(entity.path).delete() }
            dao.delete(id)
        }
    }

    suspend fun duplicate(id: String): DocumentInfo? = withContext(Dispatchers.IO) {
        val entity = dao.get(id) ?: return@withContext null
        val source = File(entity.path)
        if (!source.exists()) return@withContext null
        val newId = UUID.randomUUID().toString()
        val target = File(documentsDir, "$newId.pdf")
        source.copyTo(target, overwrite = true)
        val now = System.currentTimeMillis()
        val copy = entity.copy(
            id = newId,
            name = uniqueCopyName(entity.name),
            path = target.absolutePath,
            sizeBytes = target.length(),
            addedAt = now,
            lastOpenedAt = now
        )
        dao.upsert(copy)
        toDomain(copy)
    }

    suspend fun cacheFile(name: String): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        File(dir, name)
    }

    suspend fun exportFile(directory: Uri, fileName: String, mime: String, writer: (java.io.OutputStream) -> Unit): Uri? =
        withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            val tree = androidx.documentfile.provider.DocumentFile.fromTreeUri(context, directory) ?: return@withContext null
            val file = tree.createFile(mime, fileName) ?: return@withContext null
            resolver.openOutputStream(file.uri)?.use { writer(it) } ?: return@withContext null
            file.uri
        }

    private fun uniqueCopyName(name: String): String {
        val base = name.substringBeforeLast('.', name)
        val ext = name.substringAfterLast('.', "")
        return if (ext.isEmpty()) "$base (copy)" else "$base (copy).$ext"
    }

    private fun queryName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) cursor.getString(index) else null
                } else null
            }
        }.getOrNull()
    }

    private fun guessMime(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "pdf" -> "application/pdf"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "txt" -> "text/plain"
        "doc" -> "application/msword"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        else -> "application/octet-stream"
    }

    private fun extensionFor(mime: String): String = when {
        mime.contains("pdf", true) -> "pdf"
        mime == "image/jpeg" -> "jpg"
        mime == "image/png" -> "png"
        mime == "image/webp" -> "webp"
        mime.startsWith("text/") -> "txt"
        else -> "bin"
    }

    fun toDomain(entity: DocumentEntity) = DocumentInfo(
        id = entity.id,
        name = entity.name,
        path = entity.path,
        mimeType = entity.mimeType,
        sizeBytes = entity.sizeBytes,
        pageCount = entity.pageCount,
        addedAt = entity.addedAt,
        lastOpenedAt = entity.lastOpenedAt,
        sourceUri = entity.sourceUri
    )
}

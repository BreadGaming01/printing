package com.boardified.printing.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DocumentDao {
    @Query("SELECT * FROM documents ORDER BY lastOpenedAt DESC")
    fun observeAll(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE id = :id")
    suspend fun get(id: String): DocumentEntity?

    @Query("SELECT * FROM documents ORDER BY lastOpenedAt DESC LIMIT :limit")
    suspend fun recent(limit: Int): List<DocumentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DocumentEntity)

    @Query("UPDATE documents SET name = :name WHERE id = :id")
    suspend fun rename(id: String, name: String)

    @Query("UPDATE documents SET lastOpenedAt = :time WHERE id = :id")
    suspend fun touch(id: String, time: Long)

    @Query("UPDATE documents SET pageCount = :pages WHERE id = :id")
    suspend fun updatePageCount(id: String, pages: Int)

    @Query("DELETE FROM documents WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT COUNT(*) FROM documents")
    suspend fun count(): Int
}

@Dao
interface PrinterDao {
    @Query("SELECT * FROM printers ORDER BY isDefault DESC, name ASC")
    fun observeAll(): Flow<List<PrinterEntity>>

    @Query("SELECT * FROM printers ORDER BY isDefault DESC, name ASC")
    suspend fun getAll(): List<PrinterEntity>

    @Query("SELECT * FROM printers WHERE id = :id")
    suspend fun get(id: String): PrinterEntity?

    @Query("SELECT * FROM printers WHERE isDefault = 1 LIMIT 1")
    suspend fun getDefault(): PrinterEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PrinterEntity)

    @Query("UPDATE printers SET isDefault = 0")
    suspend fun clearDefaults()

    @Query("UPDATE printers SET isDefault = 1 WHERE id = :id")
    suspend fun markDefault(id: String)

    @Query("UPDATE printers SET lastSeen = :time WHERE id = :id")
    suspend fun updateLastSeen(id: String, time: Long)

    @Query("DELETE FROM printers WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface JobDao {
    @Query("SELECT * FROM jobs ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<JobEntity>>

    @Query("SELECT * FROM jobs WHERE status IN ('PENDING','PROCESSING','PRINTING','SENT') ORDER BY createdAt ASC")
    fun observeActive(): Flow<List<JobEntity>>

    @Query("SELECT * FROM jobs ORDER BY createdAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<JobEntity>>

    @Query("SELECT * FROM jobs WHERE id = :id")
    suspend fun get(id: Long): JobEntity?

    @Query("SELECT * FROM jobs WHERE status IN ('PENDING','PROCESSING','PRINTING','SENT') AND documentId = :docId AND printerId = :printerId")
    suspend fun findActiveDuplicate(docId: String?, printerId: String?): List<JobEntity>

    @Insert
    suspend fun insert(entity: JobEntity): Long

    @Update
    suspend fun update(entity: JobEntity)

    @Query("UPDATE jobs SET status = :status, message = :message, progress = :progress, error = :error, updatedAt = :time, ippJobUri = COALESCE(:jobUri, ippJobUri) WHERE id = :id")
    suspend fun updateStatus(
        id: Long,
        status: String,
        message: String?,
        progress: Float?,
        error: String?,
        time: Long,
        jobUri: String?
    )

    @Query("DELETE FROM jobs WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM jobs WHERE status IN ('COMPLETED','FAILED','CANCELLED')")
    suspend fun clearFinished()

    @Query("DELETE FROM jobs WHERE status IN ('COMPLETED','FAILED','CANCELLED') AND createdAt < :cutoff")
    suspend fun deleteFinishedBefore(cutoff: Long)

    @Query("DELETE FROM jobs")
    suspend fun deleteAll()
}

@Dao
interface PresetDao {
    @Query("SELECT * FROM presets ORDER BY builtIn DESC, name ASC")
    fun observeAll(): Flow<List<PresetEntity>>

    @Query("SELECT * FROM presets ORDER BY builtIn DESC, name ASC")
    suspend fun getAll(): List<PresetEntity>

    @Query("SELECT * FROM presets WHERE id = :id")
    suspend fun get(id: Long): PresetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PresetEntity): Long

    @Query("DELETE FROM presets WHERE id = :id AND builtIn = 0")
    suspend fun delete(id: Long)

    @Query("SELECT COUNT(*) FROM presets")
    suspend fun count(): Int
}

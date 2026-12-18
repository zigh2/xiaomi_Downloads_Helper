package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {

    @Query("SELECT * FROM download_records ORDER BY lastModifiedMillis DESC, sourceId DESC")
    fun observeAllRecords(): Flow<List<DownloadRecordEntity>>

    @Query(
        """
        SELECT * FROM queue_tasks
        ORDER BY
            CASE status
                WHEN 'DOWNLOADING' THEN 0
                WHEN 'QUEUED' THEN 1
                WHEN 'PAUSED' THEN 2
                WHEN 'FAILED' THEN 3
                WHEN 'COMPLETED' THEN 4
            END,
            queueOrder ASC
        """
    )
    fun observeQueueTasks(): Flow<List<QueueTaskEntity>>

    @Query("SELECT * FROM download_records")
    suspend fun getAllRecordsOnce(): List<DownloadRecordEntity>

    @Query("SELECT * FROM download_records WHERE existenceStatus = 'MISSING_FROM_DISK' ORDER BY lastModifiedMillis DESC")
    suspend fun getMissingRecordsOnce(): List<DownloadRecordEntity>

    @Query("SELECT * FROM queue_tasks WHERE status = 'QUEUED' ORDER BY queueOrder ASC LIMIT :limit")
    suspend fun getNextQueuedTasks(limit: Int): List<QueueTaskEntity>

    @Query("SELECT COUNT(*) FROM queue_tasks WHERE status = 'DOWNLOADING'")
    suspend fun countDownloadingTasks(): Int

    @Query("SELECT COUNT(*) FROM queue_tasks WHERE status = 'QUEUED'")
    suspend fun countQueuedTasks(): Int

    @Query("SELECT * FROM queue_tasks WHERE recordId = :recordId LIMIT 1")
    suspend fun getTaskById(recordId: String): QueueTaskEntity?

    @Query("SELECT * FROM queue_tasks")
    suspend fun getAllTasksOnce(): List<QueueTaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecords(records: List<DownloadRecordEntity>)

    @Query("DELETE FROM download_records")
    suspend fun deleteAllRecords()

    @Transaction
    suspend fun replaceAllRecords(records: List<DownloadRecordEntity>) {
        deleteAllRecords()
        upsertRecords(records)
    }

    @Query(
        """
        UPDATE download_records
        SET existenceStatus = :status,
            localPath = :localPath,
            actualBytes = :actualBytes,
            lastCheckedMillis = :checkedAt
        WHERE id = :id
        """
    )
    suspend fun updateRecordExistence(
        id: String,
        status: ExistenceStatus,
        localPath: String,
        actualBytes: Long,
        checkedAt: Long,
    )

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTask(task: QueueTaskEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTasks(tasks: List<QueueTaskEntity>)

    @Query(
        """
        UPDATE queue_tasks
        SET status = :status,
            downloadedBytes = :downloadedBytes,
            totalBytes = :totalBytes,
            errorMessage = :errorMessage,
            updatedAtMillis = :updatedAt
        WHERE recordId = :recordId
        """
    )
    suspend fun updateTaskProgress(
        recordId: String,
        status: QueueStatus,
        downloadedBytes: Long,
        totalBytes: Long,
        errorMessage: String?,
        updatedAt: Long,
    )

    @Query("UPDATE queue_tasks SET status = :newStatus, updatedAtMillis = :updatedAt WHERE recordId = :recordId")
    suspend fun updateTaskStatus(recordId: String, newStatus: QueueStatus, updatedAt: Long)

    @Query("UPDATE queue_tasks SET status = 'PAUSED', updatedAtMillis = :updatedAt WHERE status IN ('DOWNLOADING', 'QUEUED')")
    suspend fun pauseAllActiveAndQueued(updatedAt: Long)

    @Query("UPDATE queue_tasks SET status = 'QUEUED', updatedAtMillis = :updatedAt WHERE status = 'PAUSED'")
    suspend fun resumeAllPaused(updatedAt: Long)

    @Query("UPDATE queue_tasks SET status = 'QUEUED', errorMessage = NULL, updatedAtMillis = :updatedAt WHERE status = 'FAILED'")
    suspend fun retryAllFailed(updatedAt: Long)

    @Query("UPDATE queue_tasks SET status = 'QUEUED', updatedAtMillis = :updatedAt WHERE status = 'DOWNLOADING'")
    suspend fun resetStaleDownloadingTasks(updatedAt: Long)

    @Query("DELETE FROM queue_tasks WHERE status IN ('COMPLETED', 'FAILED')")
    suspend fun clearFinishedTasks()

    @Query("DELETE FROM queue_tasks WHERE recordId = :recordId")
    suspend fun deleteTask(recordId: String)
}

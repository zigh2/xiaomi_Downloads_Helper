package com.example.data.repository

import android.content.Context
import android.net.Uri
import android.os.Environment
import com.example.data.local.AccessSource
import com.example.data.local.DownloadDao
import com.example.data.local.DownloadRecordEntity
import com.example.data.local.ExistenceStatus
import com.example.data.local.QueueStatus
import com.example.data.local.QueueTaskEntity
import com.example.domain.RawDownloadEntry
import com.example.domain.RootExtractor
import com.example.domain.ShizukuConnectionState
import com.example.domain.ShizukuManager
import com.example.domain.StorageIntegrityChecker
import com.example.domain.XiaomiDownloadsParser
import com.example.service.DownloadQueueService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File

data class ScanSummary(
    val source: AccessSource,
    val totalExtracted: Int,
    val existingCount: Int,
    val missingCount: Int,
)

class RecoveryRepository(
    private val context: Context,
    private val dao: DownloadDao,
    val shizukuManager: ShizukuManager,
    val rootExtractor: RootExtractor,
    val storageChecker: StorageIntegrityChecker,
) {
    val allRecords: Flow<List<DownloadRecordEntity>> = dao.observeAllRecords()
    val queueTasks: Flow<List<QueueTaskEntity>> = dao.observeQueueTasks()
    val shizukuState: StateFlow<ShizukuConnectionState> = shizukuManager.state

    suspend fun scanViaShizuku(): Result<ScanSummary> {
        val rawResult = shizukuManager.extractXiaomiDownloads()
        return rawResult.mapCatching { rawEntries ->
            if (rawEntries.isEmpty()) {
                error("لم يتم العثور على سجلات تنزيل عبر Shizuku. تأكد من وجود تنزيلات في تطبيق Downloads أو جرّب استيراد قاعدة البيانات.")
            }
            verifyAndPersist(rawEntries, AccessSource.SHIZUKU, useRootFallback = false)
        }
    }

    suspend fun scanViaRoot(): Result<ScanSummary> {
        val rawResult = rootExtractor.extractXiaomiDownloads()
        return rawResult.mapCatching { rawEntries ->
            if (rawEntries.isEmpty()) {
                error("لم يتم العثور على سجلات في قاعدة بيانات تنزيلات شاومي عبر صلاحية Root.")
            }
            verifyAndPersist(rawEntries, AccessSource.ROOT, useRootFallback = true)
        }
    }

    suspend fun importFromDocumentUri(uri: Uri): Result<ScanSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("تعذر قراءة الملف المحدد.")
            if (bytes.isEmpty()) error("الملف المحدد فارغ.")

            val rawEntries: List<RawDownloadEntry> = if (isSqliteHeader(bytes)) {
                val tempDb = File(context.cacheDir, "imported_downloads.db")
                tempDb.writeBytes(bytes)
                try {
                    XiaomiDownloadsParser.parseSqliteFile(tempDb)
                } finally {
                    tempDb.delete()
                }
            } else {
                val text = bytes.toString(Charsets.UTF_8)
                val trimmed = text.trimStart()
                if (trimmed.startsWith("[") || trimmed.startsWith("{")) {
                    XiaomiDownloadsParser.parseJson(text)
                } else {
                    XiaomiDownloadsParser.parseTextOrCsv(text)
                }
            }

            if (rawEntries.isEmpty()) {
                error("لم يتم العثور على روابط صالحة داخل الملف المستورد.")
            }

            verifyAndPersist(rawEntries, AccessSource.MANUAL_IMPORT, useRootFallback = false)
        }
    }

    suspend fun scanLocalDownloadFolderFallback(): Result<ScanSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val existing = dao.getAllRecordsOnce()
            if (existing.isEmpty()) {
                error("لا توجد سجلات محملة بعد. اختر Shizuku أو Root أو استورد ملف قاعدة بيانات downloads.db.")
            }
            recheckStorageIntegrity()
        }
    }

    suspend fun recheckStorageIntegrity(): ScanSummary = withContext(Dispatchers.IO) {
        val records = dao.getAllRecordsOnce()
        val now = System.currentTimeMillis()
        var existingCount = 0
        var missingCount = 0
        val updated = records.map { record ->
            val check = storageChecker.verifyEntry(
                rawPath = record.localPath,
                fallbackFileName = record.fileName,
                useRootFallback = record.accessSource == AccessSource.ROOT,
            )
            if (check.existenceStatus == ExistenceStatus.EXISTS_ON_DISK) {
                existingCount++
            } else {
                missingCount++
            }
            record.copy(
                existenceStatus = check.existenceStatus,
                localPath = check.resolvedPath,
                actualBytes = check.actualBytes,
                lastCheckedMillis = now,
            )
        }
        dao.upsertRecords(updated)
        ScanSummary(
            source = records.firstOrNull()?.accessSource ?: AccessSource.LOCAL_DOWNLOADS,
            totalExtracted = updated.size,
            existingCount = existingCount,
            missingCount = missingCount,
        )
    }

    private suspend fun verifyAndPersist(
        rawEntries: List<RawDownloadEntry>,
        source: AccessSource,
        useRootFallback: Boolean,
    ): ScanSummary = withContext(Dispatchers.IO) {
        val deduplicated = rawEntries.distinctBy { "${it.sourceId}|${it.url}|${it.localPath}" }
        val checkedAt = System.currentTimeMillis()
        var existingCount = 0
        var missingCount = 0
        val entities = deduplicated.map { entry ->
            val fileName = XiaomiDownloadsParser.deriveFileName(entry.localPath, entry.url)
            val check = storageChecker.verifyEntry(
                rawPath = entry.localPath,
                fallbackFileName = fileName,
                useRootFallback = useRootFallback,
            )
            if (check.existenceStatus == ExistenceStatus.EXISTS_ON_DISK) {
                existingCount++
            } else {
                missingCount++
            }
            XiaomiDownloadsParser.buildRecordEntity(
                raw = entry,
                existenceStatus = check.existenceStatus,
                resolvedPath = check.resolvedPath,
                actualBytes = check.actualBytes,
                accessSource = source,
                checkedAt = checkedAt,
            )
        }
        dao.replaceAllRecords(entities)
        ScanSummary(
            source = source,
            totalExtracted = entities.size,
            existingCount = existingCount,
            missingCount = missingCount,
        )
    }

    suspend fun enqueueSingleRecord(record: DownloadRecordEntity) {
        enqueueRecords(listOf(record))
    }

    suspend fun enqueueAllMissingRecords(): Int {
        val missing = dao.getMissingRecordsOnce()
        if (missing.isEmpty()) return 0
        return enqueueRecords(missing)
    }

    private suspend fun enqueueRecords(records: List<DownloadRecordEntity>): Int = withContext(Dispatchers.IO) {
        val existingTasks = dao.getAllTasksOnce().associateBy { it.recordId }
        val baseOrder = System.currentTimeMillis()
        val tasksToInsert = mutableListOf<QueueTaskEntity>()
        val downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).absolutePath

        records.forEachIndexed { idx, record ->
            val current = existingTasks[record.id]
            if (current != null && (current.status == QueueStatus.DOWNLOADING || current.status == QueueStatus.QUEUED)) {
                return@forEachIndexed
            }
            val safeTargetPath = record.localPath.takeIf { it.startsWith("/") }
                ?: "$downloadDir/${XiaomiDownloadsParser.sanitizeFileName(record.fileName)}"
            tasksToInsert.add(
                QueueTaskEntity(
                    recordId = record.id,
                    url = record.url,
                    fileName = XiaomiDownloadsParser.sanitizeFileName(record.fileName),
                    targetPath = safeTargetPath,
                    mimeType = record.mimeType,
                    status = QueueStatus.QUEUED,
                    downloadedBytes = 0L,
                    totalBytes = record.expectedBytes,
                    queueOrder = baseOrder + idx,
                    errorMessage = null,
                    updatedAtMillis = System.currentTimeMillis(),
                )
            )
        }

        if (tasksToInsert.isNotEmpty()) {
            dao.upsertTasks(tasksToInsert)
            DownloadQueueService.startQueue(context)
        }
        tasksToInsert.size
    }

    suspend fun pauseTask(recordId: String) {
        DownloadQueueService.pauseTask(context, recordId)
    }

    suspend fun resumeTask(recordId: String) {
        dao.updateTaskStatus(recordId, QueueStatus.QUEUED, System.currentTimeMillis())
        DownloadQueueService.startQueue(context)
    }

    suspend fun retryTask(recordId: String) {
        dao.updateTaskProgress(
            recordId = recordId,
            status = QueueStatus.QUEUED,
            downloadedBytes = 0L,
            totalBytes = dao.getTaskById(recordId)?.totalBytes ?: 0L,
            errorMessage = null,
            updatedAt = System.currentTimeMillis(),
        )
        DownloadQueueService.startQueue(context)
    }

    suspend fun cancelTask(recordId: String) {
        DownloadQueueService.cancelTask(context, recordId)
    }

    suspend fun pauseAllQueue() {
        DownloadQueueService.pauseAll(context)
    }

    suspend fun resumeAllQueue() {
        dao.resumeAllPaused(System.currentTimeMillis())
        DownloadQueueService.startQueue(context)
    }

    suspend fun retryAllFailed() {
        dao.retryAllFailed(System.currentTimeMillis())
        DownloadQueueService.startQueue(context)
    }

    suspend fun clearFinishedTasks() {
        dao.clearFinishedTasks()
    }

    suspend fun writeUrlsToUri(uri: Uri, targetStatus: ExistenceStatus): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val urls = dao.getAllRecordsOnce()
                .filter { it.existenceStatus == targetStatus }
                .map { it.url }
                .distinct()
            val content = urls.joinToString(separator = "\n")
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(content.toByteArray(Charsets.UTF_8))
                stream.flush()
            } ?: error("تعذر فتح ملف التصدير للكتابة.")
            urls.size
        }
    }

    private fun isSqliteHeader(bytes: ByteArray): Boolean {
        if (bytes.size < 16) return false
        val header = String(bytes, 0, 15, Charsets.US_ASCII)
        return header == "SQLite format 3"
    }
}

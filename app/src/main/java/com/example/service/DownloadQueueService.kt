package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.XiaomiRecoveryApp
import com.example.data.local.DownloadDao
import com.example.data.local.ExistenceStatus
import com.example.data.local.QueueStatus
import com.example.data.local.QueueTaskEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class DownloadQueueService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val scheduleMutex = Mutex()
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private lateinit var dao: DownloadDao
    private lateinit var notificationManager: NotificationManager

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    override fun onCreate() {
        super.onCreate()
        dao = (application as XiaomiRecoveryApp).container.database.downloadDao()
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureNotificationChannel()
        serviceScope.launch {
            dao.resetStaleDownloadingTasks(System.currentTimeMillis())
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundSafely(buildNotification(activeCount = activeJobs.size, queuedCount = 0, paused = false))

        when (intent?.action) {
            ACTION_PAUSE_TASK -> {
                val recordId = intent.getStringExtra(EXTRA_RECORD_ID)
                if (recordId != null) {
                    serviceScope.launch {
                        activeJobs.remove(recordId)?.cancel()
                        dao.updateTaskStatus(recordId, QueueStatus.PAUSED, System.currentTimeMillis())
                        dispatchNextBatch()
                    }
                }
            }

            ACTION_CANCEL_TASK -> {
                val recordId = intent.getStringExtra(EXTRA_RECORD_ID)
                if (recordId != null) {
                    serviceScope.launch {
                        activeJobs.remove(recordId)?.cancel()
                        dao.deleteTask(recordId)
                        dispatchNextBatch()
                    }
                }
            }

            ACTION_PAUSE_ALL -> {
                serviceScope.launch {
                    val keys = activeJobs.keys.toList()
                    keys.forEach { key -> activeJobs.remove(key)?.cancel() }
                    dao.pauseAllActiveAndQueued(System.currentTimeMillis())
                    updateNotification(activeCount = 0, queuedCount = 0, paused = true)
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }

            else -> {
                serviceScope.launch {
                    dispatchNextBatch()
                }
            }
        }
        return START_STICKY
    }

    private suspend fun dispatchNextBatch() {
        scheduleMutex.withLock {
            val runningCount = activeJobs.size
            val availableSlots = (MAX_CONCURRENT_DOWNLOADS - runningCount).coerceAtLeast(0)
            if (availableSlots > 0) {
                val nextTasks = dao.getNextQueuedTasks(availableSlots)
                for (task in nextTasks) {
                    if (!activeJobs.containsKey(task.recordId)) {
                        val job = serviceScope.launch {
                            executeSingleDownload(task)
                        }
                        activeJobs[task.recordId] = job
                    }
                }
            }

            val activeCount = activeJobs.size
            val queuedCount = dao.countQueuedTasks()
            if (activeCount == 0 && queuedCount == 0) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            } else {
                updateNotification(activeCount = activeCount, queuedCount = queuedCount, paused = false)
            }
        }
    }

    private suspend fun executeSingleDownload(task: QueueTaskEntity) {
        try {
            dao.updateTaskProgress(
                recordId = task.recordId,
                status = QueueStatus.DOWNLOADING,
                downloadedBytes = task.downloadedBytes,
                totalBytes = task.totalBytes,
                errorMessage = null,
                updatedAt = System.currentTimeMillis(),
            )

            val request = Request.Builder()
                .url(task.url)
                .header("User-Agent", "XiaomiDownloadsRecovery/1.0 (Android)")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("خطأ من الخادم: HTTP ${response.code}")
                }

                val body = response.body ?: throw IllegalStateException("استجابة فارغة من الخادم")
                val contentLength = body.contentLength().takeIf { it > 0L } ?: task.totalBytes
                val mime = response.header("Content-Type")?.substringBefore(';')?.trim()
                    ?.takeIf { it.isNotBlank() } ?: task.mimeType

                val savedResult = writeResponseBody(
                    task = task,
                    mimeType = mime,
                    contentLength = contentLength,
                    inputStream = body.byteStream(),
                )

                val completedAt = System.currentTimeMillis()
                dao.updateTaskProgress(
                    recordId = task.recordId,
                    status = QueueStatus.COMPLETED,
                    downloadedBytes = savedResult.writtenBytes,
                    totalBytes = savedResult.writtenBytes.coerceAtLeast(contentLength),
                    errorMessage = null,
                    updatedAt = completedAt,
                )
                dao.updateRecordExistence(
                    id = task.recordId,
                    status = ExistenceStatus.EXISTS_ON_DISK,
                    localPath = savedResult.displayPath,
                    actualBytes = savedResult.writtenBytes,
                    checkedAt = completedAt,
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            dao.updateTaskProgress(
                recordId = task.recordId,
                status = QueueStatus.FAILED,
                downloadedBytes = 0L,
                totalBytes = task.totalBytes,
                errorMessage = t.message ?: "فشل التنزيل",
                updatedAt = System.currentTimeMillis(),
            )
        } finally {
            activeJobs.remove(task.recordId)
            dispatchNextBatch()
        }
    }

    private data class SavedFileResult(
        val displayPath: String,
        val writtenBytes: Long,
    )

    private suspend fun writeResponseBody(
        task: QueueTaskEntity,
        mimeType: String,
        contentLength: Long,
        inputStream: java.io.InputStream,
    ): SavedFileResult {
        val targetFile = File(task.targetPath)
        val canWriteDirectly = runCatching {
            val parent = targetFile.parentFile ?: return@runCatching false
            if (!parent.exists()) parent.mkdirs()
            parent.exists() && parent.canWrite()
        }.getOrDefault(false)

        if (canWriteDirectly) {
            val partFile = File(targetFile.parentFile, "${targetFile.name}.part")
            val written = copyStreamWithProgress(
                recordId = task.recordId,
                contentLength = contentLength,
                inputStream = inputStream,
                outputStream = FileOutputStream(partFile),
            )
            if (targetFile.exists()) targetFile.delete()
            if (!partFile.renameTo(targetFile)) {
                partFile.copyTo(targetFile, overwrite = true)
                partFile.delete()
            }
            return SavedFileResult(targetFile.absolutePath, written)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, task.fileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/XiaomiRecovered")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val itemUri: Uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("تعذر إنشاء الملف في مجلد التنزيلات")
            return try {
                val out = resolver.openOutputStream(itemUri)
                    ?: throw IllegalStateException("تعذر فتح مسار الكتابة في MediaStore")
                val written = copyStreamWithProgress(
                    recordId = task.recordId,
                    contentLength = contentLength,
                    inputStream = inputStream,
                    outputStream = out,
                )
                val doneValues = ContentValues().apply {
                    put(MediaStore.Downloads.IS_PENDING, 0)
                }
                resolver.update(itemUri, doneValues, null, null)
                val publicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                SavedFileResult("${publicDir.absolutePath}/XiaomiRecovered/${task.fileName}", written)
            } catch (t: Throwable) {
                runCatching { resolver.delete(itemUri, null, null) }
                throw t
            }
        }

        val fallbackDir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "XiaomiRecovered",
        ).apply { mkdirs() }
        val fallbackFile = File(fallbackDir, task.fileName)
        val written = copyStreamWithProgress(
            recordId = task.recordId,
            contentLength = contentLength,
            inputStream = inputStream,
            outputStream = FileOutputStream(fallbackFile),
        )
        return SavedFileResult(fallbackFile.absolutePath, written)
    }

    private suspend fun copyStreamWithProgress(
        recordId: String,
        contentLength: Long,
        inputStream: java.io.InputStream,
        outputStream: OutputStream,
    ): Long {
        var totalRead = 0L
        var lastUpdateAt = 0L
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)

        inputStream.use { input ->
            outputStream.use { output ->
                while (serviceScope.isActive) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    output.write(buffer, 0, read)
                    totalRead += read
                    val now = System.currentTimeMillis()
                    if (now - lastUpdateAt >= 280L) {
                        lastUpdateAt = now
                        dao.updateTaskProgress(
                            recordId = recordId,
                            status = QueueStatus.DOWNLOADING,
                            downloadedBytes = totalRead,
                            totalBytes = contentLength.coerceAtLeast(totalRead),
                            errorMessage = null,
                            updatedAt = now,
                        )
                    }
                }
                output.flush()
            }
        }
        return totalRead
    }

    private fun startForegroundSafely(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(activeCount: Int, queuedCount: Int, paused: Boolean) {
        notificationManager.notify(
            NOTIFICATION_ID,
            buildNotification(activeCount, queuedCount, paused),
        )
    }

    private fun buildNotification(activeCount: Int, queuedCount: Int, paused: Boolean): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val title = if (paused) {
            getString(R.string.notification_title_paused)
        } else {
            getString(R.string.notification_title_running, activeCount, queuedCount)
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText("الحد الأقصى للتزامن: 3 تنزيلات متزامنة")
            .setOngoing(!paused && (activeCount > 0 || queuedCount > 0))
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .build()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notification_channel_desc)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val MAX_CONCURRENT_DOWNLOADS = 3
        private const val CHANNEL_ID = "xiaomi_recovery_queue_channel"
        private const val NOTIFICATION_ID = 3091

        private const val ACTION_START_QUEUE = "com.example.action.START_QUEUE"
        private const val ACTION_PAUSE_TASK = "com.example.action.PAUSE_TASK"
        private const val ACTION_CANCEL_TASK = "com.example.action.CANCEL_TASK"
        private const val ACTION_PAUSE_ALL = "com.example.action.PAUSE_ALL"
        private const val EXTRA_RECORD_ID = "extra_record_id"

        fun startQueue(context: Context) {
            val intent = Intent(context, DownloadQueueService::class.java).apply {
                action = ACTION_START_QUEUE
            }
            startForegroundServiceCompat(context, intent)
        }

        fun pauseTask(context: Context, recordId: String) {
            val intent = Intent(context, DownloadQueueService::class.java).apply {
                action = ACTION_PAUSE_TASK
                putExtra(EXTRA_RECORD_ID, recordId)
            }
            startForegroundServiceCompat(context, intent)
        }

        fun cancelTask(context: Context, recordId: String) {
            val intent = Intent(context, DownloadQueueService::class.java).apply {
                action = ACTION_CANCEL_TASK
                putExtra(EXTRA_RECORD_ID, recordId)
            }
            startForegroundServiceCompat(context, intent)
        }

        fun pauseAll(context: Context) {
            val intent = Intent(context, DownloadQueueService::class.java).apply {
                action = ACTION_PAUSE_ALL
            }
            startForegroundServiceCompat(context, intent)
        }

        private fun startForegroundServiceCompat(context: Context, intent: Intent) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}

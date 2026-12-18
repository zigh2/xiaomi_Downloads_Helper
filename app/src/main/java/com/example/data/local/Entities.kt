package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverter

enum class ExistenceStatus {
    EXISTS_ON_DISK,
    MISSING_FROM_DISK,
}

enum class AccessSource(val labelAr: String) {
    SHIZUKU("Shizuku"),
    ROOT("صلاحية Root"),
    MANUAL_IMPORT("ملف قاعدة بيانات مستورد"),
    LOCAL_DOWNLOADS("فحص محلي"),
}

enum class QueueStatus(val labelAr: String) {
    QUEUED("في الانتظار"),
    DOWNLOADING("جاري التنزيل"),
    PAUSED("متوقف مؤقتاً"),
    COMPLETED("مكتمل"),
    FAILED("فشل"),
}

@Entity(tableName = "download_records")
data class DownloadRecordEntity(
    @PrimaryKey val id: String,
    val sourceId: Long,
    val url: String,
    val title: String,
    val fileName: String,
    val localPath: String,
    val mimeType: String,
    val expectedBytes: Long,
    val actualBytes: Long,
    val providerStatus: Int,
    val existenceStatus: ExistenceStatus,
    val accessSource: AccessSource,
    val lastModifiedMillis: Long,
    val lastCheckedMillis: Long,
)

@Entity(tableName = "queue_tasks")
data class QueueTaskEntity(
    @PrimaryKey val recordId: String,
    val url: String,
    val fileName: String,
    val targetPath: String,
    val mimeType: String,
    val status: QueueStatus,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val queueOrder: Long,
    val errorMessage: String? = null,
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

class RoomConverters {
    @TypeConverter
    fun fromExistenceStatus(value: ExistenceStatus): String = value.name

    @TypeConverter
    fun toExistenceStatus(value: String): ExistenceStatus =
        runCatching { ExistenceStatus.valueOf(value) }.getOrDefault(ExistenceStatus.MISSING_FROM_DISK)

    @TypeConverter
    fun fromAccessSource(value: AccessSource): String = value.name

    @TypeConverter
    fun toAccessSource(value: String): AccessSource =
        runCatching { AccessSource.valueOf(value) }.getOrDefault(AccessSource.MANUAL_IMPORT)

    @TypeConverter
    fun fromQueueStatus(value: QueueStatus): String = value.name

    @TypeConverter
    fun toQueueStatus(value: String): QueueStatus =
        runCatching { QueueStatus.valueOf(value) }.getOrDefault(QueueStatus.QUEUED)
}

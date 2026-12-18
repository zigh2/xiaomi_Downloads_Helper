package com.example.domain

import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.data.local.ExistenceStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class StorageCheckResult(
    val existenceStatus: ExistenceStatus,
    val resolvedPath: String,
    val actualBytes: Long,
)

class StorageIntegrityChecker(
    private val context: Context,
    private val shizukuManager: ShizukuManager,
    private val rootExtractor: RootExtractor,
) {

    fun hasAllFilesAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true
        }
    }

    suspend fun verifyEntry(
        rawPath: String,
        fallbackFileName: String,
        useRootFallback: Boolean = false,
    ): StorageCheckResult = withContext(Dispatchers.IO) {
        val normalizedPath = rawPath.removePrefix("file://").trim()

        // 1. Direct filesystem check
        if (normalizedPath.isNotBlank()) {
            val file = File(normalizedPath)
            if (file.exists() && file.isFile && file.length() > 0L) {
                return@withContext StorageCheckResult(
                    existenceStatus = ExistenceStatus.EXISTS_ON_DISK,
                    resolvedPath = file.absolutePath,
                    actualBytes = file.length(),
                )
            }
        }

        // 2. Public Download folder fallback by filename
        val publicDownloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val cleanName = fallbackFileName.trim()
        if (cleanName.isNotBlank()) {
            val candidate = File(publicDownloadDir, cleanName)
            if (candidate.exists() && candidate.isFile && candidate.length() > 0L) {
                return@withContext StorageCheckResult(
                    existenceStatus = ExistenceStatus.EXISTS_ON_DISK,
                    resolvedPath = candidate.absolutePath,
                    actualBytes = candidate.length(),
                )
            }
        }

        // 3. MediaStore.Downloads fallback (Android 10+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && cleanName.isNotBlank()) {
            val mediaSize = queryMediaStoreSize(cleanName)
            if (mediaSize != null && mediaSize > 0L) {
                return@withContext StorageCheckResult(
                    existenceStatus = ExistenceStatus.EXISTS_ON_DISK,
                    resolvedPath = normalizedPath.ifBlank { File(publicDownloadDir, cleanName).absolutePath },
                    actualBytes = mediaSize,
                )
            }
        }

        // 4. Shizuku privileged stat check if connected
        if (normalizedPath.isNotBlank()) {
            val shizukuSize = shizukuManager.checkFileSizeViaShizuku(normalizedPath)
            if (shizukuSize != null && shizukuSize > 0L) {
                return@withContext StorageCheckResult(
                    existenceStatus = ExistenceStatus.EXISTS_ON_DISK,
                    resolvedPath = normalizedPath,
                    actualBytes = shizukuSize,
                )
            }
        }

        // 5. Optional Root check for protected directories
        if (useRootFallback && normalizedPath.isNotBlank()) {
            val rootSize = rootExtractor.checkFileSizeViaRoot(normalizedPath)
            if (rootSize != null && rootSize > 0L) {
                return@withContext StorageCheckResult(
                    existenceStatus = ExistenceStatus.EXISTS_ON_DISK,
                    resolvedPath = normalizedPath,
                    actualBytes = rootSize,
                )
            }
        }

        StorageCheckResult(
            existenceStatus = ExistenceStatus.MISSING_FROM_DISK,
            resolvedPath = normalizedPath.ifBlank { File(publicDownloadDir, cleanName.ifBlank { "file.bin" }).absolutePath },
            actualBytes = 0L,
        )
    }

    private fun queryMediaStoreSize(displayName: String): Long? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching {
            val projection = arrayOf(MediaStore.Downloads.SIZE)
            val selection = "${MediaStore.Downloads.DISPLAY_NAME} = ?"
            context.contentResolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                arrayOf(displayName),
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(MediaStore.Downloads.SIZE)
                    if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else null
                } else {
                    null
                }
            }
        }.getOrNull()
    }
}

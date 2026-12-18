package com.example.domain

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class RootExtractor(private val context: Context) {

    suspend fun isRootAvailable(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val process = ProcessBuilder("su", "-c", "id").redirectErrorStream(true).start()
            val out = process.inputStream.bufferedReader().readText()
            val exit = process.waitFor()
            exit == 0 && out.contains("uid=0")
        }.getOrDefault(false)
    }

    suspend fun extractXiaomiDownloads(): Result<List<RawDownloadEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val tempDir = File(context.cacheDir, "root_db_copy").apply { mkdirs() }
            val tempDb = File(tempDir, "downloads.db")
            val tempWal = File(tempDir, "downloads.db-wal")
            val tempShm = File(tempDir, "downloads.db-shm")
            tempDb.delete()
            tempWal.delete()
            tempShm.delete()

            val srcBase = "/data/data/com.android.providers.downloads/databases/downloads.db"
            val copyCmd = buildString {
                append("if [ -f '$srcBase' ]; then ")
                append("cp '$srcBase' '${tempDb.absolutePath}' && chmod 666 '${tempDb.absolutePath}'; ")
                append("if [ -f '${srcBase}-wal' ]; then cp '${srcBase}-wal' '${tempWal.absolutePath}' && chmod 666 '${tempWal.absolutePath}'; fi; ")
                append("if [ -f '${srcBase}-shm' ]; then cp '${srcBase}-shm' '${tempShm.absolutePath}' && chmod 666 '${tempShm.absolutePath}'; fi; ")
                append("fi")
            }

            val copyProcess = ProcessBuilder("su", "-c", copyCmd).redirectErrorStream(true).start()
            copyProcess.inputStream.bufferedReader().readText()
            copyProcess.waitFor()

            if (tempDb.exists() && tempDb.length() > 0L) {
                val parsed = XiaomiDownloadsParser.parseSqliteFile(tempDb)
                tempDb.delete()
                tempWal.delete()
                tempShm.delete()
                if (parsed.isNotEmpty()) {
                    return@runCatching parsed
                }
            }

            // Fallback via root `content query`
            val queryProcess = ProcessBuilder(
                "su",
                "-c",
                "content query --uri content://downloads/all_downloads",
            ).redirectErrorStream(true).start()
            val queryOut = queryProcess.inputStream.bufferedReader().readText()
            val queryExit = queryProcess.waitFor()
            if (queryExit != 0 && queryOut.contains("Permission", ignoreCase = true)) {
                error("تعذر الوصول بصلاحية Root إلى قاعدة بيانات تنزيلات شاومي.")
            }
            XiaomiDownloadsParser.parseContentQueryOutput(queryOut)
        }
    }

    suspend fun checkFileSizeViaRoot(path: String): Long? = withContext(Dispatchers.IO) {
        if (path.isBlank()) return@withContext null
        val escaped = path.replace("'", "'\\''")
        runCatching {
            val process = ProcessBuilder(
                "su",
                "-c",
                "if [ -f '$escaped' ]; then wc -c < '$escaped'; fi",
            ).redirectErrorStream(true).start()
            val out = process.inputStream.bufferedReader().readText().trim()
            val exit = process.waitFor()
            if (exit == 0) out.toLongOrNull() else null
        }.getOrNull()
    }
}

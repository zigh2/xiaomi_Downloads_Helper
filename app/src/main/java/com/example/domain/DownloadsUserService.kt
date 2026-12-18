package com.example.domain

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.util.Log
import com.example.shizuku.IDownloadsShellService
import java.io.File
import kotlin.system.exitProcess

class DownloadsUserService : IDownloadsShellService.Stub {

    private var context: Context? = null

    constructor(context: Context) {
        this.context = context
    }

    constructor() {
        this.context = null
    }

    override fun queryAllDownloadsJson(): String {
        val entries = mutableListOf<RawDownloadEntry>()

        // 1. Try direct SQLite access if running under root-backed Shizuku (UID 0)
        val dbFile = File("/data/data/com.android.providers.downloads/databases/downloads.db")
        if (dbFile.exists() && dbFile.canRead()) {
            runCatching {
                entries.addAll(XiaomiDownloadsParser.parseSqliteFile(dbFile))
            }.onFailure { Log.w(TAG, "Direct DB read failed", it) }
        }

        // 2. Try ContentResolver via privileged context
        if (entries.isEmpty()) {
            context?.let { ctx ->
                runCatching {
                    ctx.contentResolver.query(
                        Uri.parse("content://downloads/all_downloads"),
                        null,
                        null,
                        null,
                        null,
                    )?.use { cursor ->
                        val colNames = cursor.columnNames
                        val uriIdx = colNames.indexOfFirst { it == "uri" || it == "url" }
                        if (uriIdx >= 0) {
                            while (cursor.moveToNext()) {
                                val url = cursor.getString(uriIdx) ?: continue
                                if (!url.startsWith("http", ignoreCase = true)) continue
                                val idIdx = colNames.indexOf("_id")
                                val dataIdx = colNames.indexOfFirst { it == "_data" || it == "local_filename" }
                                val hintIdx = colNames.indexOf("hint")
                                val titleIdx = colNames.indexOf("title")
                                val mimeIdx = colNames.indexOf("mimetype")
                                val totalIdx = colNames.indexOf("total_bytes")
                                val curIdx = colNames.indexOf("current_bytes")
                                val statusIdx = colNames.indexOf("status")
                                val modIdx = colNames.indexOf("lastmod")

                                val rawPath = if (dataIdx >= 0 && !cursor.isNull(dataIdx)) cursor.getString(dataIdx) else ""
                                val hint = if (hintIdx >= 0 && !cursor.isNull(hintIdx)) cursor.getString(hintIdx) else ""
                                val resolvedPath = XiaomiDownloadsParser.resolvePath(rawPath, hint, url)
                                val title = if (titleIdx >= 0 && !cursor.isNull(titleIdx)) {
                                    cursor.getString(titleIdx).orEmpty()
                                } else ""

                                entries.add(
                                    RawDownloadEntry(
                                        sourceId = if (idIdx >= 0 && !cursor.isNull(idIdx)) cursor.getLong(idIdx) else 0L,
                                        url = url.trim(),
                                        title = title.ifBlank { XiaomiDownloadsParser.deriveFileName(resolvedPath, url) },
                                        localPath = resolvedPath,
                                        mimeType = if (mimeIdx >= 0 && !cursor.isNull(mimeIdx)) {
                                            cursor.getString(mimeIdx) ?: XiaomiDownloadsParser.guessMimeType(title, url)
                                        } else {
                                            XiaomiDownloadsParser.guessMimeType(title, url)
                                        },
                                        expectedBytes = when {
                                            totalIdx >= 0 && !cursor.isNull(totalIdx) && cursor.getLong(totalIdx) > 0L -> cursor.getLong(totalIdx)
                                            curIdx >= 0 && !cursor.isNull(curIdx) -> cursor.getLong(curIdx)
                                            else -> 0L
                                        },
                                        providerStatus = if (statusIdx >= 0 && !cursor.isNull(statusIdx)) cursor.getInt(statusIdx) else 200,
                                        lastModifiedMillis = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else System.currentTimeMillis(),
                                    )
                                )
                            }
                        }
                    }
                }.onFailure { Log.w(TAG, "Privileged ContentResolver query failed", it) }
            }
        }

        // 3. Fallback to `content query --uri content://downloads/all_downloads` in shell UID
        if (entries.isEmpty()) {
            runCatching {
                val process = ProcessBuilder(
                    "content",
                    "query",
                    "--uri",
                    "content://downloads/all_downloads",
                ).redirectErrorStream(true).start()
                val output = process.inputStream.bufferedReader().readText()
                process.waitFor()
                entries.addAll(XiaomiDownloadsParser.parseContentQueryOutput(output))
            }.onFailure { Log.w(TAG, "content query command failed", it) }
        }

        return XiaomiDownloadsParser.toJson(entries)
    }

    override fun checkFileSize(path: String): Long {
        if (path.isBlank()) return -1L
        val file = File(path)
        return if (file.exists() && file.isFile) file.length() else -1L
    }

    override fun destroy() {
        exitProcess(0)
    }

    companion object {
        private const val TAG = "DownloadsUserService"
    }
}

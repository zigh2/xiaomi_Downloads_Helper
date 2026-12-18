package com.example.domain

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.webkit.MimeTypeMap
import com.example.data.local.AccessSource
import com.example.data.local.DownloadRecordEntity
import com.example.data.local.ExistenceStatus
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

data class RawDownloadEntry(
    val sourceId: Long,
    val url: String,
    val title: String,
    val localPath: String,
    val mimeType: String,
    val expectedBytes: Long,
    val providerStatus: Int,
    val lastModifiedMillis: Long,
)

object XiaomiDownloadsParser {

    fun parseSqliteFile(dbFile: File): List<RawDownloadEntry> {
        if (!dbFile.exists() || dbFile.length() == 0L) return emptyList()
        val entries = mutableListOf<RawDownloadEntry>()
        val db = SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        db.use { database ->
            val tableName = findDownloadsTableName(database) ?: return emptyList()
            database.rawQuery("SELECT * FROM $tableName", null).use { cursor ->
                while (cursor.moveToNext()) {
                    parseCursorRow(cursor)?.let { entries.add(it) }
                }
            }
        }
        return entries
    }

    private fun findDownloadsTableName(db: SQLiteDatabase): String? {
        db.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { cursor ->
            val names = mutableListOf<String>()
            while (cursor.moveToNext()) {
                names.add(cursor.getString(0))
            }
            return names.firstOrNull { it.equals("downloads", ignoreCase = true) }
                ?: names.firstOrNull { it.contains("download", ignoreCase = true) }
        }
    }

    private fun parseCursorRow(cursor: Cursor): RawDownloadEntry? {
        val url = cursor.getStringOrNull("uri")
            ?: cursor.getStringOrNull("url")
            ?: return null
        if (!isSupportedUrl(url)) return null

        val sourceId = cursor.getLongOrDefault("_id", 0L)
        val rawData = cursor.getStringOrNull("_data")
            ?: cursor.getStringOrNull("local_filename")
            ?: cursor.getStringOrNull("path")
            ?: ""
        val hint = cursor.getStringOrNull("hint") ?: ""
        val resolvedPath = resolvePath(rawData, hint, url)
        val title = cursor.getStringOrNull("title")
            ?.takeIf { it.isNotBlank() }
            ?: deriveFileName(resolvedPath, url)
        val mimeType = cursor.getStringOrNull("mimetype") ?: guessMimeType(title, url)
        val totalBytes = cursor.getLongOrDefault("total_bytes", -1L).let { total ->
            if (total > 0L) total else cursor.getLongOrDefault("current_bytes", 0L)
        }
        val status = cursor.getIntOrDefault("status", 200)
        val lastMod = cursor.getLongOrDefault("lastmod", System.currentTimeMillis())

        return RawDownloadEntry(
            sourceId = sourceId,
            url = url.trim(),
            title = title.trim(),
            localPath = resolvedPath,
            mimeType = mimeType,
            expectedBytes = totalBytes.coerceAtLeast(0L),
            providerStatus = status,
            lastModifiedMillis = normalizeTimestamp(lastMod),
        )
    }

    fun parseContentQueryOutput(output: String): List<RawDownloadEntry> {
        if (output.isBlank()) return emptyList()
        val entries = mutableListOf<RawDownloadEntry>()
        val rowRegex = Regex("""Row:\s*\d+\s+(.*)""")
        for (line in output.lineSequence()) {
            val match = rowRegex.find(line.trim()) ?: continue
            val body = match.groupValues[1]
            val map = parseKeyValueRow(body)
            val url = map["uri"] ?: map["url"] ?: continue
            if (!isSupportedUrl(url)) continue
            val sourceId = map["_id"]?.toLongOrNull() ?: 0L
            val rawData = map["_data"] ?: map["local_filename"] ?: ""
            val hint = map["hint"] ?: ""
            val resolvedPath = resolvePath(rawData, hint, url)
            val title = map["title"]?.takeIf { it.isNotBlank() && it != "NULL" }
                ?: deriveFileName(resolvedPath, url)
            val mimeType = map["mimetype"]?.takeIf { it != "NULL" } ?: guessMimeType(title, url)
            val totalBytes = map["total_bytes"]?.toLongOrNull()?.takeIf { it > 0L }
                ?: map["current_bytes"]?.toLongOrNull()
                ?: 0L
            val status = map["status"]?.toIntOrNull() ?: 200
            val lastMod = map["lastmod"]?.toLongOrNull() ?: System.currentTimeMillis()
            entries.add(
                RawDownloadEntry(
                    sourceId = sourceId,
                    url = url,
                    title = title,
                    localPath = resolvedPath,
                    mimeType = mimeType,
                    expectedBytes = totalBytes.coerceAtLeast(0L),
                    providerStatus = status,
                    lastModifiedMillis = normalizeTimestamp(lastMod),
                )
            )
        }
        return entries
    }

    private fun parseKeyValueRow(rowBody: String): Map<String, String> {
        val result = mutableMapOf<String, String>()
        val knownKeys = listOf(
            "_id", "uri", "url", "_data", "local_filename", "hint",
            "title", "status", "total_bytes", "current_bytes", "lastmod",
            "mimetype", "notificationpackage", "mediaprovider_uri"
        )
        val keyPattern = Regex("""(?:^|,\s*)(${knownKeys.joinToString("|") { Regex.escape(it) }})=""")
        val matches = keyPattern.findAll(rowBody).toList()
        for (i in matches.indices) {
            val key = matches[i].groupValues[1]
            val valueStart = matches[i].range.last + 1
            val valueEnd = if (i + 1 < matches.size) matches[i + 1].range.first else rowBody.length
            val value = rowBody.substring(valueStart, valueEnd).trim().trimEnd(',')
            if (value != "NULL") {
                result[key] = value
            }
        }
        return result
    }

    fun toJson(entries: List<RawDownloadEntry>): String {
        val arr = JSONArray()
        for (entry in entries) {
            val obj = JSONObject()
            obj.put("sourceId", entry.sourceId)
            obj.put("url", entry.url)
            obj.put("title", entry.title)
            obj.put("localPath", entry.localPath)
            obj.put("mimeType", entry.mimeType)
            obj.put("expectedBytes", entry.expectedBytes)
            obj.put("providerStatus", entry.providerStatus)
            obj.put("lastModifiedMillis", entry.lastModifiedMillis)
            arr.put(obj)
        }
        return arr.toString()
    }

    fun parseJson(jsonText: String): List<RawDownloadEntry> {
        val trimmed = jsonText.trim()
        if (trimmed.isEmpty()) return emptyList()
        val arr = if (trimmed.startsWith("[")) {
            JSONArray(trimmed)
        } else {
            val root = JSONObject(trimmed)
            root.optJSONArray("downloads")
                ?: root.optJSONArray("items")
                ?: root.optJSONArray("records")
                ?: JSONArray()
        }
        val entries = mutableListOf<RawDownloadEntry>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val url = obj.optString("url").ifBlank { obj.optString("uri") }
            if (!isSupportedUrl(url)) continue
            val localPath = obj.optString("localPath")
                .ifBlank { obj.optString("_data") }
                .ifBlank { obj.optString("path") }
            val title = obj.optString("title")
                .ifBlank { obj.optString("fileName") }
                .ifBlank { deriveFileName(localPath, url) }
            val resolvedPath = resolvePath(localPath, "", url)
            entries.add(
                RawDownloadEntry(
                    sourceId = obj.optLong("sourceId", obj.optLong("_id", i.toLong() + 1L)),
                    url = url.trim(),
                    title = title.trim(),
                    localPath = resolvedPath,
                    mimeType = obj.optString("mimeType").ifBlank { guessMimeType(title, url) },
                    expectedBytes = obj.optLong("expectedBytes", obj.optLong("total_bytes", 0L)).coerceAtLeast(0L),
                    providerStatus = obj.optInt("providerStatus", obj.optInt("status", 200)),
                    lastModifiedMillis = normalizeTimestamp(obj.optLong("lastModifiedMillis", System.currentTimeMillis())),
                )
            )
        }
        return entries
    }

    fun parseTextOrCsv(text: String): List<RawDownloadEntry> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyList()
        if (trimmed.contains("Row:") && trimmed.contains("uri=")) {
            return parseContentQueryOutput(trimmed)
        }
        val entries = mutableListOf<RawDownloadEntry>()
        val urlRegex = Regex("""https?://[^\s,"'<>]+""")
        var index = 1L
        for (line in trimmed.lineSequence()) {
            val clean = line.trim()
            if (clean.isEmpty() || clean.startsWith("#")) continue
            val urlMatch = urlRegex.find(clean) ?: continue
            val url = urlMatch.value
            val parts = clean.split(',', '\t').map { it.trim().trim('"') }
            val pathCandidate = parts.firstOrNull { it.startsWith("/") || it.startsWith("file://") } ?: ""
            val titleCandidate = parts.firstOrNull {
                it.isNotBlank() && !it.startsWith("http") && !it.startsWith("/") && !it.all(Char::isDigit)
            }
            val resolvedPath = resolvePath(pathCandidate, "", url)
            val title = titleCandidate ?: deriveFileName(resolvedPath, url)
            entries.add(
                RawDownloadEntry(
                    sourceId = index++,
                    url = url,
                    title = title,
                    localPath = resolvedPath,
                    mimeType = guessMimeType(title, url),
                    expectedBytes = 0L,
                    providerStatus = 200,
                    lastModifiedMillis = System.currentTimeMillis(),
                )
            )
        }
        return entries
    }

    fun buildRecordEntity(
        raw: RawDownloadEntry,
        existenceStatus: ExistenceStatus,
        resolvedPath: String,
        actualBytes: Long,
        accessSource: AccessSource,
        checkedAt: Long,
    ): DownloadRecordEntity {
        val fileName = deriveFileName(resolvedPath, raw.url).ifBlank { raw.title }
        val deterministicId = sha256("${raw.sourceId}|${raw.url}|$resolvedPath")
        return DownloadRecordEntity(
            id = deterministicId,
            sourceId = raw.sourceId,
            url = raw.url,
            title = raw.title.ifBlank { fileName },
            fileName = fileName,
            localPath = resolvedPath,
            mimeType = raw.mimeType,
            expectedBytes = raw.expectedBytes,
            actualBytes = actualBytes,
            providerStatus = raw.providerStatus,
            existenceStatus = existenceStatus,
            accessSource = accessSource,
            lastModifiedMillis = raw.lastModifiedMillis,
            lastCheckedMillis = checkedAt,
        )
    }

    fun deriveFileName(path: String, url: String): String {
        val fromPath = path.substringAfterLast('/').takeIf { it.isNotBlank() && it != "NULL" }
        if (fromPath != null) return fromPath
        val uri = runCatching { Uri.parse(url) }.getOrNull()
        val lastSeg = uri?.lastPathSegment?.substringAfterLast('/')
            ?.substringBefore('?')
            ?.takeIf { it.isNotBlank() }
        if (lastSeg != null) return sanitizeFileName(lastSeg)
        return "download_${sha256(url).take(8)}.bin"
    }

    fun sanitizeFileName(name: String): String {
        return name.replace(Regex("""[\\/:*?"<>|]"""), "_").trim().ifBlank { "downloaded_file" }
    }

    fun resolvePath(rawData: String, hint: String, url: String): String {
        val cleanedData = rawData.trim().takeIf { it.isNotBlank() && it != "NULL" }
        if (cleanedData != null) {
            return if (cleanedData.startsWith("file://")) cleanedData.removePrefix("file://") else cleanedData
        }
        val cleanedHint = hint.trim().takeIf { it.isNotBlank() && it != "NULL" }
        if (cleanedHint != null) {
            val stripped = cleanedHint.removePrefix("file://")
            if (stripped.startsWith("/")) return stripped
        }
        val fallbackName = deriveFileName("", url)
        return "/storage/emulated/0/Download/$fallbackName"
    }

    fun guessMimeType(fileName: String, url: String): String {
        val ext = fileName.substringAfterLast('.', "")
            .ifBlank { url.substringBefore('?').substringAfterLast('.', "") }
            .lowercase()
        if (ext.isNotBlank()) {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)?.let { return it }
        }
        return "application/octet-stream"
    }

    private fun isSupportedUrl(url: String): Boolean {
        val trimmed = url.trim().lowercase()
        return trimmed.startsWith("http://") || trimmed.startsWith("https://")
    }

    private fun normalizeTimestamp(raw: Long): Long {
        if (raw <= 0L) return System.currentTimeMillis()
        // Android DownloadProvider sometimes stores seconds or milliseconds
        return if (raw < 10_000_000_000L) raw * 1000L else raw
    }

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun Cursor.getStringOrNull(column: String): String? {
        val idx = getColumnIndex(column)
        if (idx < 0 || isNull(idx)) return null
        return getString(idx)
    }

    private fun Cursor.getLongOrDefault(column: String, default: Long): Long {
        val idx = getColumnIndex(column)
        if (idx < 0 || isNull(idx)) return default
        return runCatching { getLong(idx) }.getOrDefault(default)
    }

    private fun Cursor.getIntOrDefault(column: String, default: Int): Int {
        val idx = getColumnIndex(column)
        if (idx < 0 || isNull(idx)) return default
        return runCatching { getInt(idx) }.getOrDefault(default)
    }
}

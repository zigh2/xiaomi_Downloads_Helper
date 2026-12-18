package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.ExistenceStatus
import com.example.data.local.QueueStatus
import com.example.data.local.QueueTaskEntity
import com.example.domain.XiaomiDownloadsParser
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class XiaomiDownloadsParserTest {

    @Test
    fun `parses Xiaomi content query output accurately`() {
        val sampleOutput = """
            Row: 0 _id=101, uri=https://cdn.example.com/files/archive.zip, title=archive.zip, _data=/storage/emulated/0/Download/archive.zip, status=200, total_bytes=5242880, lastmod=1700000000, mimetype=application/zip
            Row: 1 _id=102, uri=https://example.org/doc.pdf?token=abc, title=doc.pdf, _data=NULL, hint=file:///storage/emulated/0/Download/doc.pdf, status=200, total_bytes=102400, lastmod=1700000500000, mimetype=application/pdf
        """.trimIndent()

        val parsed = XiaomiDownloadsParser.parseContentQueryOutput(sampleOutput)
        assertEquals(2, parsed.size)
        assertEquals("https://cdn.example.com/files/archive.zip", parsed[0].url)
        assertEquals("/storage/emulated/0/Download/archive.zip", parsed[0].localPath)
        assertEquals(5242880L, parsed[0].expectedBytes)
        assertEquals("https://example.org/doc.pdf?token=abc", parsed[1].url)
        assertEquals("/storage/emulated/0/Download/doc.pdf", parsed[1].localPath)
    }

    @Test
    fun `parses real SQLite downloads db file`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(context.cacheDir, "test_xiaomi_downloads.db").apply { delete() }
        SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { db ->
            db.execSQL(
                "CREATE TABLE downloads (_id INTEGER PRIMARY KEY, uri TEXT, title TEXT, _data TEXT, status INTEGER, total_bytes INTEGER, lastmod INTEGER, mimetype TEXT)"
            )
            db.execSQL(
                "INSERT INTO downloads VALUES (1, 'https://example.com/a.mp4', 'Video A', '/storage/emulated/0/Download/a.mp4', 200, 9999, 1710000000000, 'video/mp4')"
            )
        }

        val entries = XiaomiDownloadsParser.parseSqliteFile(dbFile)
        dbFile.delete()

        assertEquals(1, entries.size)
        assertEquals("Video A", entries[0].title)
        assertEquals("https://example.com/a.mp4", entries[0].url)
        assertEquals(9999L, entries[0].expectedBytes)
    }

    @Test
    fun `room queue respects max 3 concurrent limit query`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = androidx.room.Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val dao = db.downloadDao()

        val tasks = (1..10).map { i ->
            QueueTaskEntity(
                recordId = "rec_$i",
                url = "https://example.com/file_$i.bin",
                fileName = "file_$i.bin",
                targetPath = "/storage/emulated/0/Download/file_$i.bin",
                mimeType = "application/octet-stream",
                status = QueueStatus.QUEUED,
                downloadedBytes = 0L,
                totalBytes = 1000L,
                queueOrder = i.toLong(),
            )
        }
        dao.upsertTasks(tasks)

        val nextThree = dao.getNextQueuedTasks(3)
        assertEquals(3, nextThree.size)
        assertEquals("rec_1", nextThree[0].recordId)
        assertEquals("rec_3", nextThree[2].recordId)
        assertTrue(dao.countQueuedTasks() == 10)
        db.close()
    }
}

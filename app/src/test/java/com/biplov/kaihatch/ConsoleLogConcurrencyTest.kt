package com.biplov.kaihatch

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.biplov.kaihatch.data.IoConsoleLogStore
import com.biplov.kaihatch.ui.HatchViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ConsoleLogConcurrencyTest {

    @Test
    fun simultaneousLogUpdatesNeverHideTheNewestLines() {
        val viewModel = HatchViewModel(ApplicationProvider.getApplicationContext<Application>())
        var roundsWithLostLines = 0
        repeat(1000) { round ->
            val start = CountDownLatch(1)
            val lines = (0..2).map { "round $round line $it" }
            val writers = lines.map { line ->
                thread {
                    start.await()
                    viewModel.appendConsoleLinesForTest(listOf(line))
                }
            }
            start.countDown()
            writers.forEach { it.join() }
            val visible = viewModel.consoleLogs.value
            if (lines.any { line -> visible.none { it.endsWith(line) } }) roundsWithLostLines++
        }
        assertEquals("Log lines missing from the screen after simultaneous updates", 0, roundsWithLostLines)
    }

    @Test
    fun overlappingSavesKeepTheNewestLinesOnDisk() {
        val file = File(ApplicationProvider.getApplicationContext<Application>().filesDir, "overlap/session.log")
        var roundsWithLostLines = 0
        repeat(200) { round ->
            file.delete()
            val store = IoConsoleLogStore(logFile = file, debounceFlushMs = 0L)
            store.loadPersistedSync()
            repeat(5) { store.appendLines(listOf("round $round line $it"), flushImmediately = true) }
            store.flushNowSync()
            Thread.sleep(5)
            if (IoConsoleLogStore(logFile = file).loadPersistedSync() != store.snapshot()) roundsWithLostLines++
        }
        assertEquals("Log lines missing after a restart", 0, roundsWithLostLines)
    }

    @Test
    fun savingBeforeHistoryIsLoadedKeepsEarlierSessions() {
        val file = File(ApplicationProvider.getApplicationContext<Application>().filesDir, "early/session.log")
        IoConsoleLogStore(logFile = file).apply {
            appendLines(listOf("earlier session"))
            flushNowSync()
        }
        val store = IoConsoleLogStore(logFile = file)
        store.appendLines(listOf("new session"))
        store.flushNowSync()
        assertEquals(
            listOf("earlier session", "new session"),
            IoConsoleLogStore(logFile = file).loadPersistedSync()
        )
    }

    /** A save that was waiting for the disk must not write its old lines after the log was cleared. */
    @Test
    fun aLateSaveDoesNotBringBackAClearedLog() {
        val folder = java.nio.file.Files.createTempDirectory("late_save").toFile()
        val file = java.io.File(folder, "session.log")
        val older = IoConsoleLogStore(logFile = file, debounceFlushMs = 0L)
        val disk = IoConsoleLogStore::class.java.getDeclaredField("diskLock").apply { isAccessible = true }.get(older)!!
        synchronized(disk) {
            older.appendLines(listOf("old line"), flushImmediately = true)
            Thread.sleep(300) // The background save has started and now waits for the disk
            older.flushNowSync()
            assertTrue(file.exists())
            val newer = IoConsoleLogStore(logFile = file)
            newer.loadPersistedSync()
            newer.clear()
            newer.flushNowSync()
        }
        Thread.sleep(500)
        assertFalse("The cleared log came back", file.exists())
        folder.deleteRecursively()
    }
}

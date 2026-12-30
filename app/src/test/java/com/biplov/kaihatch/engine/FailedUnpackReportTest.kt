package com.biplov.kaihatch.engine

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.biplov.kaihatch.data.ResumeJournalManager
import com.biplov.kaihatch.model.ExtractionProgress
import com.biplov.kaihatch.model.ExtractionStatus
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A job that fails while the screen is still busy with earlier progress must say why, not crash. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FailedUnpackReportTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val folder = File(context.cacheDir, "failed_${System.nanoTime()}").apply { mkdirs() }
    private val target = File(folder, "out")
    private val files = (1..FILES).associate { "file_%03d.bin".format(it) to Random(it).nextBytes(20_000) }

    @After
    fun tearDown() {
        KaiHatchEngine.faultInjector = TruncationFaultInjector.NoOp
        ResumeJournalManager.deleteState(ResumeJournalManager.getStateFileForArchive(context, ARCHIVE).absolutePath)
        folder.deleteRecursively()
    }

    private fun archive() = File(folder, ARCHIVE).apply {
        ZipOutputStream(outputStream()).use { zip ->
            files.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
    }

    /** Collects like a screen that is busy for a moment, so progress piles up. */
    private fun lastOf(flow: Flow<ExtractionProgress>): ExtractionProgress = runBlocking {
        var last: ExtractionProgress? = null
        var count = 0
        flow.collect {
            last = it
            if (++count == 3) delay(1_500)
        }
        last!!
    }

    private fun failAt(occurrence: Int) {
        KaiHatchEngine.faultInjector = RecordingFaultInjector(POINT, occurrence)
    }

    private fun assertReported(what: String, result: ExtractionProgress) {
        assertEquals(what, ExtractionStatus.ERROR, result.status)
        assertTrue("$what: ${result.errorMessage}", result.errorMessage.orEmpty().contains("Simulated fault at $POINT"))
    }

    @Test
    fun saysWhyItFailedAndGoesOnAfterwards() {
        repeat(2) { round ->
            target.deleteRecursively()
            val archive = archive()
            failAt(6)
            assertReported("unpacking, round $round", lastOf(KaiHatchEngine.extractArchive(archive, target, true, context = context)))

            val stateFile = ResumeJournalManager.getStateFileForArchive(context, ARCHIVE)
            failAt(3)
            assertReported(
                "going on, round $round",
                lastOf(KaiHatchEngine.resumeInterruptedExtraction(context, ResumeJournalManager.parseStateFile(stateFile)!!))
            )

            KaiHatchEngine.faultInjector = TruncationFaultInjector.NoOp
            val done = lastOf(KaiHatchEngine.resumeInterruptedExtraction(context, ResumeJournalManager.parseStateFile(stateFile)!!))
            assertEquals(done.errorMessage, ExtractionStatus.COMPLETED, done.status)
            files.forEach { (name, bytes) -> assertArrayEquals(name, bytes, File(target, name).readBytes()) }
        }
    }

    private companion object {
        const val ARCHIVE = "Busy.zip"
        const val FILES = 200
        val POINT = DestructivePoint.AFTER_WINDOW_TRUNCATE_BEFORE_JOURNAL
    }
}

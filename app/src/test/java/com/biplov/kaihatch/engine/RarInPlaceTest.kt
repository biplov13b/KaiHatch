package com.biplov.kaihatch.engine

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.biplov.kaihatch.data.ResumeJournalManager
import com.biplov.kaihatch.model.ExtractionProgress
import com.biplov.kaihatch.model.ExtractionStatus
import com.biplov.kaihatch.model.UnpackProblem
import java.io.File
import java.io.RandomAccessFile
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Whatever happens while a RAR shrinks, every file must be on the phone or still in the archive. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RarInPlaceTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var folder: File
    private lateinit var target: File
    private val stateFile get() = ResumeJournalManager.getStateFileForArchive(context, ARCHIVE)

    @Before
    fun setUp() {
        folder = File(context.cacheDir, "rar_${System.nanoTime()}").apply { mkdirs() }
        target = File(folder, "out")
        RarUnpacker.commitFiles = 1
    }

    @After
    fun tearDown() {
        KaiHatchEngine.faultInjector = TruncationFaultInjector.NoOp
        RarUnpacker.commitFiles = RarUnpacker.COMMIT_FILES
        ResumeJournalManager.deleteState(stateFile.absolutePath)
        folder.deleteRecursively()
    }

    private fun sample(name: String): File {
        ResumeJournalManager.deleteState(stateFile.absolutePath)
        target.deleteRecursively()
        return File(folder, ARCHIVE).apply { writeBytes(RarSamples.bytes(name)) }
    }

    private fun passwordOf(name: String) = RarSamples.PASSWORD.takeIf { "password" in name }

    private fun unpack(archive: File, password: String?, pause: ExtractionPauseController? = null): ExtractionProgress = runBlocking {
        KaiHatchEngine.extractArchive(archive, target, true, password, context = context, pauseController = pause).last()
    }

    private fun resume(password: String?): ExtractionProgress = runBlocking {
        val state = ResumeJournalManager.parseStateFile(stateFile)
        assertNotNull("The journal must be readable", state)
        KaiHatchEngine.resumeInterruptedExtraction(context, state!!, password).last()
    }

    private fun assertDone(what: String, result: ExtractionProgress) {
        assertEquals("$what: ${result.errorMessage}", ExtractionStatus.COMPLETED, result.status)
        RarSamples.assertUnpacked(target)
        assertFalse(what, File(folder, ARCHIVE).exists())
        assertNull(what, ResumeJournalManager.parseStateFile(stateFile))
    }

    /** Fails if a file is neither unpacked correctly nor readable from what is left of the archive. */
    private fun assertNothingLost(what: String, password: String?, untilOffset: Long = Long.MAX_VALUE) {
        val archive = File(folder, ARCHIVE)
        val inArchive = HashMap<String, ByteArray>()
        if (archive.exists() && archive.length() > 0) {
            RandomAccessFile(archive, "r").use { raf ->
                val rar = RarArchive.open(raf.channel, password, limit = untilOffset)
                RarEntries.of(rar.files).filter { !it.info.isDirectory }.forEach {
                    inArchive[it.info.path] = RarEntries.readStart(raf.channel, it.info.path, password, 1 shl 20)
                }
            }
        }
        RarSamples.files.forEach { (path, bytes) ->
            val unpacked = File(target, path).takeIf { it.isFile }?.readBytes()
            assertTrue("$what lost $path", bytes.contentEquals(unpacked) || bytes.contentEquals(inArchive[path]))
        }
    }

    @Test
    fun unpacksAndRemovesTheArchive() {
        for (name in IN_PLACE) {
            for (perCommit in listOf(1, 64)) {
                RarUnpacker.commitFiles = perCommit
                val result = unpack(sample(name), passwordOf(name))
                assertDone(name, result)
                assertEquals(result.originalArchiveBytes, result.bytesReclaimed)
            }
        }
    }

    @Test
    fun shrinksStepByStep() {
        val steps = RecordingFaultInjector()
        KaiHatchEngine.faultInjector = steps
        assertDone("rar5", unpack(sample("rar5.rar"), null))
        val sizes = steps.truncateRecords.map { it.newSize }
        assertTrue("Several steps: $sizes", sizes.size >= 4)
        assertEquals(sizes.sortedDescending(), sizes)
        assertEquals(0L, sizes.last())
    }

    @Test
    fun goesOnAfterBeingKilledAtEveryStep() {
        var kills = 0
        for (name in IN_PLACE) {
            val password = passwordOf(name)
            for (point in STEPS) {
                for (occurrence in 1..20) {
                    val archive = sample(name)
                    val fault = RecordingFaultInjector(point, occurrence)
                    KaiHatchEngine.faultInjector = fault
                    val killed = unpack(archive, password)
                    KaiHatchEngine.faultInjector = TruncationFaultInjector.NoOp
                    if (fault.getCount(point) < occurrence) {
                        assertDone("$name without $point $occurrence", killed)
                        break
                    }
                    kills++
                    val what = "$name killed at $point $occurrence"
                    assertEquals(what, ExtractionStatus.ERROR, killed.status)
                    assertNothingLost(what, password)
                    if (archive.length() > 0) {
                        assertDone(what, resume(password))
                    } else {
                        RarSamples.assertUnpacked(target)
                    }
                }
            }
        }
        assertTrue("$kills kills", kills >= 40)
    }

    @Test
    fun survivesBeingKilledAgainWhileGoingOn() {
        val archive = sample("rar4.rar")
        for (round in 1..3) {
            KaiHatchEngine.faultInjector = RecordingFaultInjector(DestructivePoint.AFTER_RAR_TRUNCATE, 1)
            val result = if (round == 1) unpack(archive, null) else resume(null)
            assertEquals(ExtractionStatus.ERROR, result.status)
            KaiHatchEngine.faultInjector = TruncationFaultInjector.NoOp
            assertNothingLost("round $round", null)
        }
        assertDone("last round", resume(null))
    }

    @Test
    fun stoppingLeavesACompleteArchive() {
        for (name in IN_PLACE) {
            val password = passwordOf(name)
            var wasShortened = false
            for (checkpoint in 1..60) {
                val archive = sample(name)
                val pause = ExtractionPauseController()
                var count = 0
                pause.onBeforeCheckpoint = { if (++count == checkpoint) pause.cancel() }
                val result = unpack(archive, password, pause)
                if (count < checkpoint) break
                val what = "$name stopped at $checkpoint"
                assertEquals("$what ${result.errorMessage}", ExtractionStatus.CANCELLED, result.status)
                assertNothingLost(what, password)
                assertNull(what, ResumeJournalManager.parseStateFile(stateFile))
                assertEquals(what, result.isArchiveRebuilt, archive.length() < RarSamples.bytes(name).size)
                if (!result.isArchiveRebuilt) {
                    assertArrayEquals(what, RarSamples.bytes(name), archive.readBytes())
                    continue
                }
                wasShortened = true
                // What is left can be unpacked like any other RAR, next to the files from before
                assertDone(what, unpack(archive, password))
            }
            assertTrue(name, wasShortened)
        }
    }

    @Test
    fun recoversWhenKilledWhileClosingTheRest() {
        for (name in IN_PLACE) {
            val archive = sample(name)
            val pause = ExtractionPauseController()
            pause.onBeforeCheckpoint = { if (archive.length() < RarSamples.bytes(name).size) pause.cancel() }
            KaiHatchEngine.faultInjector = RecordingFaultInjector(DestructivePoint.AFTER_RAR_END_WRITTEN)
            assertEquals(name, ExtractionStatus.ERROR, unpack(archive, passwordOf(name), pause).status)
            KaiHatchEngine.faultInjector = TruncationFaultInjector.NoOp
            // Only part of the end may have reached the storage
            RandomAccessFile(archive, "rw").use { it.setLength(it.length() - 3) }
            assertDone(name, resume(passwordOf(name)))
        }
    }

    @Test
    fun stopsAtADamagedFileAndKeepsTheRest() {
        for (name in listOf("rar5.rar", "rar4.rar", "rar5-password.rar", "rar5-stored.rar")) {
            val archive = sample(name)
            val entry = ZipParser.parseArchive(archive).first { it.path == "docs/deep/readme.md" }
            RandomAccessFile(archive, "rw").use {
                val at = entry.localHeaderOffset + entry.compressedSize / 2 + 60
                it.seek(at)
                val byte = it.read()
                it.seek(at)
                it.write(byte xor 0x55)
            }
            val result = unpack(archive, passwordOf(name))
            assertEquals(name, ExtractionStatus.ERROR, result.status)
            assertEquals(name, UnpackProblem.DAMAGED_FILE_IN_RAR, result.problem)
            assertEquals(listOf("readme.md"), result.damagedFiles)
            assertTrue(name, result.isArchiveRebuilt)
            RarSamples.assertUnpacked(target, RarSamples.files.filterKeys { it.startsWith("photos/") || it == "empty.txt" })
            // Standard gets everything else out of what is left
            val rest = runBlocking { KaiHatchEngine.extractArchive(archive, target, false, passwordOf(name), context = context).last() }
            assertEquals(name, UnpackProblem.DAMAGED_FILES_SKIPPED, rest.problem)
            RarSamples.assertUnpacked(target, RarSamples.files - "docs/deep/readme.md")
        }
    }

    @Test
    fun aWrongPasswordChangesNothing() {
        for (name in listOf("rar5-password.rar", "rar4-password.rar")) {
            for (password in listOf(null, "wrong")) {
                val archive = sample(name)
                val expected = if (password == null) UnpackProblem.PASSWORD_NEEDED else UnpackProblem.WRONG_PASSWORD
                assertEquals(expected, unpack(archive, password).problem)
                assertArrayEquals(RarSamples.bytes(name), archive.readBytes())
            }
        }
    }

    @Test
    fun refusesArchivesThatCannotShrinkSafely() {
        val cutShort = RarSamples.bytes("rar5.rar").let { it.copyOf(it.size - 8) }
        val samples = mapOf(
            "solid 5" to RarSamples.bytes("rar5-solid.rar"),
            "solid 4" to RarSamples.bytes("rar4-solid.rar"),
            "hidden names 5" to RarSamples.bytes("rar5-locked.rar"),
            "hidden names 4" to RarSamples.bytes("rar4-locked.rar"),
            "without an end" to cutShort
        )
        for ((what, bytes) in samples) {
            val archive = sample("rar5.rar").apply { writeBytes(bytes) }
            assertTrue(what, RarEntries.needStandard(ZipParser.parseArchive(archive)))
            assertEquals(what, ExtractionStatus.ERROR, unpack(archive, RarSamples.PASSWORD).status)
            assertArrayEquals(what, bytes, archive.readBytes())
        }
        assertFalse(RarEntries.needStandard(ZipParser.parseArchive(sample("rar5.rar"))))
    }

    @Test
    fun goesOnWithAnyNameAndIsNeverRestoredAsAZip() {
        val name = "comic.zip"
        val archive = File(folder, name).apply { writeBytes(RarSamples.bytes("rar4.rar")) }
        KaiHatchEngine.faultInjector = RecordingFaultInjector(DestructivePoint.AFTER_RAR_TRUNCATE, 2)
        unpack(archive, null)
        KaiHatchEngine.faultInjector = TruncationFaultInjector.NoOp
        val state = ResumeJournalManager.parseStateFile(ResumeJournalManager.getStateFileForArchive(context, name))!!
        val restore = ResumeJournalManager.assessRestoreEligibility(state, context)
        assertTrue("$restore", restore is ResumeJournalManager.RestoreEligibility.UnsupportedFormat)
        val result = runBlocking { KaiHatchEngine.resumeInterruptedExtraction(context, state).last() }
        assertEquals(result.errorMessage, ExtractionStatus.COMPLETED, result.status)
        RarSamples.assertUnpacked(target)
    }

    @Test
    fun neverTouchesAnotherArchiveWithTheSameName() {
        val archive = sample("rar5.rar")
        KaiHatchEngine.faultInjector = RecordingFaultInjector(DestructivePoint.AFTER_RAR_TRUNCATE, 2)
        unpack(archive, null)
        KaiHatchEngine.faultInjector = TruncationFaultInjector.NoOp
        for (other in listOf("rar4.rar", "rar5-password.rar", "rar5-stored.rar")) {
            archive.writeBytes(RarSamples.bytes(other))
            assertEquals(other, ExtractionStatus.ERROR, resume(null).status)
            assertArrayEquals(other, RarSamples.bytes(other), archive.readBytes())
        }
    }

    @Test
    fun unpacksAgainWhatWentMissingWhileItIsStillInTheArchive() {
        val archive = sample("rar5.rar")
        KaiHatchEngine.faultInjector = RecordingFaultInjector(DestructivePoint.BEFORE_WINDOW_TRUNCATE, 2)
        unpack(archive, null)
        KaiHatchEngine.faultInjector = TruncationFaultInjector.NoOp
        File(target, "photos/a.bin").delete()
        assertDone("missing file", resume(null))
    }

    private companion object {
        const val ARCHIVE = "Holiday.rar"
        val IN_PLACE = listOf("rar5.rar", "rar4.rar", "rar5-password.rar", "rar4-password.rar", "rar5-stored.rar")
        val STEPS = listOf(
            DestructivePoint.AFTER_JOURNAL_SAVE,
            DestructivePoint.BEFORE_WINDOW_TRUNCATE,
            DestructivePoint.AFTER_RAR_TRUNCATE,
            DestructivePoint.BEFORE_FINAL_ZERO_TRUNCATE
        )
    }
}

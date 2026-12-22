package com.biplov.kaihatch.engine

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.biplov.kaihatch.data.ResumeJournalManager
import com.biplov.kaihatch.model.ExtractionProgress
import com.biplov.kaihatch.model.ExtractionStatus
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.apache.commons.compress.archivers.sevenz.SevenZMethod
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.util.Random
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** What is left of the archive, and what the app reports, when storage fills up while unpacking. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OutOfSpaceExtractionTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val files = (1..4).associate { i ->
        "file_$i.bin" to ByteArray(700 * 1024).also { Random(i.toLong()).nextBytes(it) }
    }

    @Before
    @After
    fun reset() {
        freeSpace()
        ResumeJournalManager.loadPendingStates(app).forEach { ResumeJournalManager.deleteState(it.stateFilePath) }
    }

    private fun diskFull() = IOException("write failed: ENOSPC (No space left on device)")

    private fun zip(): File = temp.newFile("photos.zip").also { file ->
        ZipOutputStream(file.outputStream()).use { out ->
            files.forEach { (name, data) ->
                out.putNextEntry(ZipEntry(name))
                out.write(data)
                out.closeEntry()
            }
        }
    }

    private fun tar(): File = temp.newFile("photos.tar").also { file ->
        TarArchiveOutputStream(file.outputStream()).use { out ->
            files.forEach { (name, data) ->
                out.putArchiveEntry(TarArchiveEntry(name).apply { size = data.size.toLong() })
                out.write(data)
                out.closeArchiveEntry()
            }
        }
    }

    private fun sevenZ(): File = temp.newFile("photos.7z").also { file ->
        SevenZOutputFile(file).use { out ->
            out.setContentCompression(SevenZMethod.LZMA2)
            files.forEach { (name, data) ->
                val entry = out.createArchiveEntry(File(name), name)
                entry.size = data.size.toLong()
                out.putArchiveEntry(entry)
                out.write(data)
                out.closeArchiveEntry()
            }
        }
    }

    private fun fillDiskAt(target: DestructivePoint, occurrence: Int) {
        var seen = 0
        KaiHatchEngine.faultInjector = object : TruncationFaultInjector {
            override fun onPoint(point: DestructivePoint, currentArchiveBytes: Long, detail: String) {
                if (point == target && ++seen == occurrence) throw diskFull()
            }
        }
    }

    private suspend fun unpack(archive: File, out: File, inPlace: Boolean): ExtractionProgress =
        KaiHatchEngine.extractArchive(
            archiveFile = archive,
            targetDir = out,
            isHatchMode = inPlace,
            context = app
        ).toList().last()

    private suspend fun resume(archive: File): ExtractionProgress {
        val state = ResumeJournalManager.loadPendingStates(app).first { it.archiveName == archive.name }
        return KaiHatchEngine.resumeInterruptedExtraction(context = app, resumeState = state).toList().last()
    }

    private fun assertAllFilesIn(out: File) = files.forEach { (name, data) ->
        assertArrayEquals(name, data, File(out, name).readBytes())
    }

    @Test
    fun `ZIP in place reports out of space and resumes after space is freed`() = runBlocking {
        val archive = zip()
        val size = archive.length()
        val out = temp.newFolder("zip_out")
        fillDiskAt(DestructivePoint.BEFORE_WINDOW_TRUNCATE, 3)

        val failed = unpack(archive, out, inPlace = true)

        assertEquals(ExtractionStatus.ERROR, failed.status)
        assertTrue(failed.errorMessage.orEmpty(), failed.isOutOfSpace)
        assertFalse(failed.isArchiveUnchanged)
        assertTrue(archive.length() in 1 until size)

        freeSpace()
        assertEquals(ExtractionStatus.COMPLETED, resume(archive).status)
        assertAllFilesIn(out)
    }

    @Test
    fun `TAR in place reports out of space and resumes after space is freed`() = runBlocking {
        val archive = tar()
        val size = archive.length()
        val out = temp.newFolder("tar_out")
        fillDiskAt(DestructivePoint.BEFORE_WINDOW_TRUNCATE, 3)

        val failed = unpack(archive, out, inPlace = true)

        assertEquals(ExtractionStatus.ERROR, failed.status)
        assertTrue(failed.errorMessage.orEmpty(), failed.isOutOfSpace)
        assertFalse(failed.isArchiveUnchanged)
        assertTrue(archive.length() in 1 until size)

        freeSpace()
        assertEquals(ExtractionStatus.COMPLETED, resume(archive).status)
        assertAllFilesIn(out)
    }

    @Test
    fun `7Z in place reports out of space and says the archive changed`() = runBlocking {
        val archive = sevenZ()
        val size = archive.length()
        val out = temp.newFolder("7z_out")
        fillDiskAt(DestructivePoint.AFTER_7Z_SLOT_TRUNCATE, 1)

        val failed = unpack(archive, out, inPlace = true)

        assertEquals(ExtractionStatus.ERROR, failed.status)
        assertTrue(failed.errorMessage.orEmpty(), failed.isOutOfSpace)
        assertFalse(failed.isArchiveUnchanged)
        assertTrue(archive.exists() && archive.length() < size)
        assertTrue(ResumeJournalManager.loadPendingStates(app).none { it.archiveName == archive.name })
    }

    @Test
    fun `ZIP in place that fills up on the first file leaves nothing removed`() = runBlocking {
        val archive = zip()
        val out = temp.newFolder("zip_first_out")
        KaiHatchEngine.outputSyncFaultHookForTest = { throw diskFull() }

        val failed = unpack(archive, out, inPlace = true)

        assertEquals(ExtractionStatus.ERROR, failed.status)
        assertTrue(failed.errorMessage.orEmpty(), failed.isOutOfSpace)
        assertEquals(0, failed.completedEntries)

        freeSpace()
        assertEquals(ExtractionStatus.COMPLETED, resume(archive).status)
        assertAllFilesIn(out)
    }

    @Test
    fun `checkpoints that cannot be saved never cost a file`() = runBlocking {
        for (archive in listOf(zip(), tar())) {
            val out = temp.newFolder("${archive.name}_ckpt_out")
            var shrinks = 0
            KaiHatchEngine.faultInjector = object : TruncationFaultInjector {
                override fun onPoint(point: DestructivePoint, currentArchiveBytes: Long, detail: String) {
                    if (point != DestructivePoint.BEFORE_WINDOW_TRUNCATE) return
                    shrinks++
                    // The first checkpoint is saved. Every later one fails, then the disk is full for good.
                    if (shrinks == 1) ResumeJournalManager.persistenceFaultHook = { _, _, _ -> throw diskFull() }
                    if (shrinks == 4) throw diskFull()
                }
            }

            assertEquals(archive.name, ExtractionStatus.ERROR, unpack(archive, out, inPlace = true).status)

            freeSpace()
            val resumed = resume(archive)
            assertEquals("${archive.name}: ${resumed.errorMessage}", ExtractionStatus.COMPLETED, resumed.status)
            assertAllFilesIn(out)
        }
    }

    private fun freeSpace() {
        KaiHatchEngine.faultInjector = TruncationFaultInjector.NoOp
        KaiHatchEngine.outputSyncFaultHookForTest = null
        ResumeJournalManager.persistenceFaultHook = null
    }
}

package com.biplov.kaihatch.engine

import com.biplov.kaihatch.model.ArchiveFormat
import com.biplov.kaihatch.model.ArchiveOpenFailure
import com.biplov.kaihatch.model.ExtractionProgress
import com.biplov.kaihatch.model.ExtractionStatus
import com.biplov.kaihatch.model.UnpackProblem
import com.biplov.kaihatch.model.VerificationLevel
import com.biplov.kaihatch.model.VerificationStatus
import java.io.File
import java.io.RandomAccessFile
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RarStandardTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val target by lazy { temp.newFolder("out") }

    private fun unpack(
        archive: File,
        password: String? = null,
        only: Set<String>? = null,
        inPlace: Boolean = false,
        pause: ExtractionPauseController? = null
    ): ExtractionProgress = runBlocking {
        KaiHatchEngine.extractArchive(archive, target, inPlace, password, only, pauseController = pause).last()
    }

    private fun sample(name: String) = RarSamples.copyTo(temp.root, name)

    private fun damage(archive: File, path: String) {
        val entry = ZipParser.parseArchive(archive).first { it.path == path }
        RandomAccessFile(archive, "rw").use {
            // Well inside the packed data, which starts after a short header
            it.seek(entry.localHeaderOffset + entry.compressedSize / 2 + 60)
            val byte = it.read()
            it.seek(it.filePointer - 1)
            it.write(byte xor 0x55)
        }
    }

    @Test
    fun unpacksOldAndNewArchivesAndLeavesThemAlone() {
        for (name in listOf("rar5.rar", "rar4.rar", "rar5-solid.rar", "rar4-solid.rar", "rar5-stored.rar")) {
            val archive = sample(name)
            val result = unpack(archive)
            assertEquals("$name ${result.errorMessage}", ExtractionStatus.COMPLETED, result.status)
            RarSamples.assertUnpacked(target)
            assertTrue(File(target, "docs/deep").isDirectory)
            assertArrayEquals(name, RarSamples.bytes(name), archive.readBytes())
            assertEquals(name, result.totalEntries, result.completedEntries)
            assertEquals(RarSamples.files.size, result.totalEntries - result.totalFolders)
            target.deleteRecursively()
        }
    }

    @Test
    fun unpacksWithTheRightPassword() {
        for (name in listOf("rar5-password.rar", "rar4-password.rar", "rar5-locked.rar", "rar4-locked.rar")) {
            val result = unpack(sample(name), RarSamples.PASSWORD)
            assertEquals("$name ${result.errorMessage}", ExtractionStatus.COMPLETED, result.status)
            RarSamples.assertUnpacked(target)
            target.deleteRecursively()
        }
    }

    @Test
    fun saysWhenThePasswordIsMissingOrWrong() {
        for (name in listOf("rar5-password.rar", "rar4-password.rar", "rar5-locked.rar", "rar4-locked.rar")) {
            val archive = sample(name)
            assertEquals(name, UnpackProblem.PASSWORD_NEEDED, unpack(archive).problem)
            assertEquals(name, UnpackProblem.WRONG_PASSWORD, unpack(archive, "wrong").problem)
            assertEquals(name, 0, target.walkTopDown().count { it.isFile && it.length() > 0 })
            assertArrayEquals(name, RarSamples.bytes(name), archive.readBytes())
        }
    }

    @Test
    fun hidesTheListUntilThePasswordIsRight() {
        val archive = sample("rar5-locked.rar")
        val locked = ZipParser.parseArchive(archive).single()
        assertTrue(locked.isEncrypted)
        assertEquals(RarEntries.METHOD_LOCKED_LIST, locked.compressionMethod)
        val files = ZipParser.parseArchive(archive, RarSamples.PASSWORD).filter { !it.isDirectory }
        assertEquals(RarSamples.files.keys, files.map { it.path }.toSet())
    }

    @Test
    fun unpacksOnlyTheChosenFiles() {
        for (name in listOf("rar5.rar", "rar4-solid.rar")) {
            val result = unpack(sample(name), only = setOf("photos/b.bin", "docs"))
            assertEquals(ExtractionStatus.COMPLETED, result.status)
            RarSamples.assertUnpacked(target, RarSamples.files.filterKeys { it == "photos/b.bin" || it.startsWith("docs/") })
            target.deleteRecursively()
        }
    }

    @Test
    fun skipsADamagedFileAndKeepsTheRest() {
        for (name in listOf("rar5.rar", "rar4.rar", "rar5-stored.rar")) {
            val archive = sample(name)
            damage(archive, "photos/a.bin")
            val result = unpack(archive)
            assertEquals(name, ExtractionStatus.ERROR, result.status)
            assertEquals(name, UnpackProblem.DAMAGED_FILES_SKIPPED, result.problem)
            assertEquals(listOf("a.bin"), result.damagedFiles)
            RarSamples.assertUnpacked(target, RarSamples.files - "photos/a.bin")
            target.deleteRecursively()
        }
    }

    @Test
    fun previewsTheStartOfAFile() {
        val archive = sample("rar5-solid.rar")
        RandomAccessFile(archive, "r").use {
            val start = RarEntries.readStart(it.channel, "docs/deep/readme.md", null, 100)
            assertArrayEquals(RarSamples.files.getValue("docs/deep/readme.md").copyOf(100), start)
            assertArrayEquals(RarSamples.files.getValue("photos/a.bin"), RarEntries.readStart(it.channel, "photos/a.bin", null, 1 shl 20))
        }
    }

    @Test
    fun refusesInPlaceWithoutTouchingTheArchive() {
        val archive = sample("rar5-solid.rar")
        assertEquals(ExtractionStatus.ERROR, unpack(archive, inPlace = true).status)
        assertArrayEquals(RarSamples.bytes("rar5-solid.rar"), archive.readBytes())
        assertTrue(RarEntries.needStandard(ZipParser.parseArchive(archive)))
    }

    @Test
    fun recognizesPartsOfASet() {
        for (name in listOf("set.part01.rar", "set.part02.rar")) {
            val archive = sample(name)
            assertEquals(emptyList<Any>(), ZipParser.parseArchive(archive))
            val header = archive.inputStream().use(ArchiveOpenFailures::readHeader)
            assertEquals(name, ArchiveOpenFailure.MULTI_PART_RAR, ArchiveOpenFailures.classify(name, header))
        }
        for (name in listOf("rar5.rar", "rar4.rar", "rar5-solid.rar", "rar4-solid.rar", "rar5-locked.rar", "rar4-locked.rar")) {
            assertFalse(name, RarHeaderReader.isPartOfSet(RarSamples.bytes(name)))
        }
    }

    @Test
    fun goesByTheContentNotTheName() {
        fun formatOf(name: String, content: ByteArray): ArchiveFormat {
            val file = File(temp.root, name).apply { writeBytes(content) }
            return RandomAccessFile(file, "r").use { ZipParser.detectFormat(name, it.channel) }
        }
        assertEquals(ArchiveFormat.RAR, formatOf("comic.cbr", RarSamples.bytes("rar4.rar")))
        assertEquals(ArchiveFormat.RAR, formatOf("really.zip", RarSamples.bytes("rar5.rar")))
        assertEquals(ArchiveFormat.ZIP, formatOf("really.rar", byteArrayOf(0x50, 0x4B, 3, 4) + ByteArray(40)))
    }

    @Test
    fun checksEveryFile() = runBlocking {
        val good = sample("rar4.rar")
        assertEquals(VerificationStatus.PASSED_STRUCTURAL, KaiHatchEngine.verifyArchive(good, VerificationLevel.QUICK_CHECK).last().status)
        val full = KaiHatchEngine.verifyArchive(good, VerificationLevel.FULL_VERIFY).last()
        assertEquals(full.detailMessage, VerificationStatus.PASSED_FULL_INTEGRITY, full.status)

        damage(good, "photos/b.bin")
        val broken = KaiHatchEngine.verifyArchive(good, VerificationLevel.FULL_VERIFY).last()
        assertEquals(VerificationStatus.FAILED, broken.status)
        assertEquals("photos/b.bin", broken.corruptedEntryPath)

        val locked = sample("rar5-password.rar")
        assertEquals(VerificationStatus.UNSUPPORTED, KaiHatchEngine.verifyArchive(locked, VerificationLevel.FULL_VERIFY).last().status)
        assertEquals(
            VerificationStatus.PASSED_FULL_INTEGRITY,
            KaiHatchEngine.verifyArchive(locked, VerificationLevel.FULL_VERIFY, RarSamples.PASSWORD).last().status
        )
        assertEquals(
            VerificationStatus.FAILED,
            KaiHatchEngine.verifyArchive(locked, VerificationLevel.FULL_VERIFY, "wrong").last().status
        )
    }

    @Test
    fun pausesAndGoesOn() = runBlocking {
        val pause = ExtractionPauseController()
        var checkpoints = 0
        pause.onBeforeCheckpoint = { if (++checkpoints == 5) pause.requestPause() }
        val seen = KaiHatchEngine.extractArchive(sample("rar5.rar"), target, false, pauseController = pause)
            .toListResumingWhenPaused(pause)
        assertTrue(ExtractionStatus.PAUSED in seen.map { it.status })
        assertEquals(ExtractionStatus.COMPLETED, seen.last().status)
        RarSamples.assertUnpacked(target)
    }

    @Test
    fun stopsWithoutLeavingHalfAFile() {
        val pause = ExtractionPauseController()
        var checkpoints = 0
        pause.onBeforeCheckpoint = { if (++checkpoints == 5) pause.cancel() }
        val archive = sample("rar5.rar")
        assertEquals(ExtractionStatus.CANCELLED, unpack(archive, pause = pause).status)
        target.walkTopDown().filter { it.isFile }.forEach {
            assertArrayEquals(RarSamples.files.getValue(it.relativeTo(target).invariantSeparatorsPath), it.readBytes())
        }
        assertArrayEquals(RarSamples.bytes("rar5.rar"), archive.readBytes())
    }

    private suspend fun kotlinx.coroutines.flow.Flow<ExtractionProgress>.toListResumingWhenPaused(
        pause: ExtractionPauseController
    ): List<ExtractionProgress> {
        val seen = ArrayList<ExtractionProgress>()
        collect {
            seen += it
            if (it.status == ExtractionStatus.PAUSED) pause.resume()
        }
        return seen
    }
}

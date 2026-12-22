package com.biplov.kaihatch.engine

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.biplov.kaihatch.data.ResumeJournalManager
import com.biplov.kaihatch.data.problemText
import com.biplov.kaihatch.model.ArchiveFormat
import com.biplov.kaihatch.model.CompressionSettings
import com.biplov.kaihatch.model.CompressionStatus
import com.biplov.kaihatch.model.ExtractionProgress
import com.biplov.kaihatch.model.ExtractionStatus
import com.biplov.kaihatch.model.UnpackProblem
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Random
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** A wrong password must never change the archive, and one damaged file must not cost the others. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PasswordAndDamageTest {

    private lateinit var context: Context
    private lateinit var workDir: File
    private lateinit var outputDir: File
    private val contents = linkedMapOf(
        "a_first.bin" to random(1L, 300_000),
        "b_broken.bin" to random(2L, 300_000),
        "c_notes.txt" to "hello ".repeat(5000).toByteArray(),
        "d_last.bin" to random(3L, 300_000)
    )

    private fun random(seed: Long, size: Int) = ByteArray(size).also { Random(seed).nextBytes(it) }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        workDir = File(context.cacheDir, "password_tests_${System.nanoTime()}").apply { mkdirs() }
        outputDir = File(workDir, "out")
    }

    @After
    fun tearDown() {
        File(context.filesDir, "journals").deleteRecursively()
        workDir.deleteRecursively()
    }

    private fun unpack(archive: File, inPlace: Boolean, password: String? = null): ExtractionProgress = runBlocking {
        KaiHatchEngine.extractArchive(
            archiveFile = archive,
            targetDir = outputDir,
            isHatchMode = inPlace,
            password = password,
            context = context
        ).toList().last()
    }

    private fun protectedZip(files: Map<String, ByteArray> = contents): File = runBlocking {
        val source = File(workDir, "source").apply { mkdirs() }
        val archive = File(workDir, "protected.zip")
        val packed = HatchCompressEngine.compressFiles(
            itemsToCompress = files.map { (name, bytes) -> File(source, name).apply { writeBytes(bytes) } },
            targetArchiveFile = archive,
            settings = CompressionSettings(archiveName = archive.name, format = ArchiveFormat.ZIP, password = "right")
        ).toList().last()
        assertEquals(packed.errorMessage, CompressionStatus.COMPLETED, packed.status)
        archive
    }

    private fun assertUntouched(archive: File, before: ByteArray, result: ExtractionProgress, problem: UnpackProblem) {
        assertEquals(ExtractionStatus.ERROR, result.status)
        assertEquals(result.errorMessage, problem, result.problem)
        assertArrayEquals("The archive changed", before, archive.readBytes())
        assertTrue(result.isArchiveUnchanged)
        assertTrue(ResumeJournalManager.loadPendingStates(context).none { it.archivePath == archive.absolutePath })
        assertFalse("An empty folder was left behind", outputDir.exists())
    }

    @Test
    fun aWrongPasswordChangesNothing() {
        val archive = protectedZip()
        val before = archive.readBytes()
        for (inPlace in listOf(true, false)) {
            assertUntouched(archive, before, unpack(archive, inPlace, "wrong"), UnpackProblem.WRONG_PASSWORD)
        }
        val last = unpack(archive, inPlace = true, password = "right")
        assertEquals(last.errorMessage, ExtractionStatus.COMPLETED, last.status)
        contents.forEach { (name, bytes) -> assertArrayEquals(name, bytes, File(outputDir, name).readBytes()) }
    }

    /** With one file, one in 256 wrong passwords gets past the short check. */
    @Test
    fun noWrongPasswordSlipsThroughWithASingleFile() {
        val archive = protectedZip(mapOf("only.txt" to "hello ".repeat(200).toByteArray()))
        val before = archive.readBytes()
        repeat(1000) { attempt ->
            val result = unpack(archive, inPlace = true, password = "wrong$attempt")
            assertUntouched(archive, before, result, UnpackProblem.WRONG_PASSWORD)
        }
    }

    @Test
    fun aMissingPasswordChangesNothing() {
        val archive = protectedZip()
        assertUntouched(archive, archive.readBytes(), unpack(archive, true), UnpackProblem.PASSWORD_NEEDED)
    }

    @Test
    fun aesIsReportedAsUnsupported() {
        val archive = protectedZip()
        val bytes = archive.readBytes()
        patchHeaders(bytes, "a_first.bin") { buffer, header, central ->
            buffer.putShort(header + if (central) 10 else 8, 99)
        }
        archive.writeBytes(bytes)
        assertUntouched(archive, bytes, unpack(archive, true, "right"), UnpackProblem.UNSUPPORTED_ENCRYPTION)
    }

    /** `zip -e` and similar tools check the password against the file time instead of the CRC32. */
    @Test
    fun theRightPasswordWorksWhenTheZipChecksTheFileTime() {
        val name = "only.txt"
        val text = "hello ".repeat(200).toByteArray()
        val archive = protectedZip(mapOf(name to text))
        val bytes = archive.readBytes()
        var start = 0
        var size = 0
        patchHeaders(bytes, name) { buffer, header, central ->
            val flags = header + if (central) 8 else 6
            buffer.putShort(flags, (buffer.getShort(flags).toInt() or 0x08).toShort())
            buffer.putShort(header + if (central) 12 else 10, 0x5A00)
            if (central) {
                size = buffer.getInt(header + 20)
            } else {
                start = header + 30 + buffer.getShort(header + 26) + buffer.getShort(header + 28)
            }
        }
        // Lock the data again with the time in the check byte
        val data = bytes.copyOfRange(start, start + size)
        ZipCryptoCipher("right").decryptBytesInPlace(data, 0, size)
        data[11] = 0x5A
        ZipCryptoCipher("right").encryptBytesInPlace(data, 0, size)
        data.copyInto(bytes, start)
        archive.writeBytes(bytes)

        assertUntouched(archive, bytes, unpack(archive, true, "wrong"), UnpackProblem.WRONG_PASSWORD)
        val last = unpack(archive, inPlace = true, password = "right")
        assertEquals(last.errorMessage, ExtractionStatus.COMPLETED, last.status)
        assertArrayEquals(text, File(outputDir, name).readBytes())
    }

    private fun patchHeaders(bytes: ByteArray, name: String, patch: (ByteBuffer, Int, Boolean) -> Unit) {
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val path = name.toByteArray()
        var found = 0
        for (at in 0..bytes.size - 46) {
            val central = buffer.getInt(at) == 0x02014b50
            if (!central && buffer.getInt(at) != 0x04034b50) continue
            val nameAt = at + if (central) 46 else 30
            if (nameAt + path.size > bytes.size) continue
            if (!bytes.copyOfRange(nameAt, nameAt + path.size).contentEquals(path)) continue
            patch(buffer, at, central)
            found++
        }
        assertEquals(2, found)
    }

    private fun damagedZip(files: Map<String, ByteArray> = contents): File {
        val archive = File(workDir, "damaged.zip")
        ZipOutputStream(archive.outputStream()).use { zip ->
            files.forEach { (path, data) ->
                zip.putNextEntry(ZipEntry(path))
                zip.write(data)
                zip.closeEntry()
            }
        }
        val bytes = archive.readBytes()
        val broken = ZipParser.parseArchive(archive).single { it.path == "b_broken.bin" }
        val middle = (broken.localHeaderOffset + broken.compressedSize / 2).toInt()
        for (i in middle until middle + 64) bytes[i] = (bytes[i].toInt() xor 0x55).toByte()
        archive.writeBytes(bytes)
        return archive
    }

    private fun assertOnlyTheDamagedFileIsMissing() {
        contents.filterKeys { it != "b_broken.bin" }.forEach { (name, bytes) ->
            assertArrayEquals(name, bytes, File(outputDir, name).readBytes())
        }
        assertFalse(File(outputDir, "b_broken.bin").exists())
    }

    @Test
    fun standardSkipsADamagedFileAndUnpacksTheRest() {
        val archive = damagedZip()
        val before = archive.readBytes()
        val last = unpack(archive, inPlace = false)
        assertEquals(ExtractionStatus.ERROR, last.status)
        assertEquals(last.errorMessage, UnpackProblem.DAMAGED_FILES_SKIPPED, last.problem)
        assertEquals(listOf("b_broken.bin"), last.damagedFiles)
        assertEquals(3, last.completedFiles)
        assertOnlyTheDamagedFileIsMissing()
        assertArrayEquals(before, archive.readBytes())
        assertTrue(last.problemText(context, canRestore = false)!!.contains("b_broken.bin"))
    }

    @Test
    fun inPlaceStopsAtADamagedFileAndTheRestCanBeSaved() = restoreThenStandard(contents, 4)

    @Test
    fun theRestCanBeSavedWhenTheDamagedFileIsLarge() =
        restoreThenStandard(contents + ("b_broken.bin" to random(9L, 6_000_000)), 4)

    @Test
    fun theRestCanBeSavedWhenTheDamagedFileIsLargeAndPacksWell() {
        val words = Random(5L)
        val text = buildString { while (length < 30_000_000) append(words.nextInt(1_000_000)).append(' ') }
        restoreThenStandard(contents + ("b_broken.bin" to text.toByteArray()), 4)
    }

    private fun restoreThenStandard(files: Map<String, ByteArray>, total: Int) = runBlocking {
        val archive = damagedZip(files)
        val stopped = unpack(archive, inPlace = true)
        assertEquals(ExtractionStatus.ERROR, stopped.status)
        assertEquals(stopped.errorMessage, UnpackProblem.DAMAGED_FILE, stopped.problem)
        assertEquals(listOf("b_broken.bin"), stopped.damagedFiles)
        val saved = ResumeJournalManager.loadPendingStates(context).single { it.archivePath == archive.absolutePath }
        assertEquals(total, saved.totalFiles)

        val restored = KaiHatchEngine.restoreInterruptedZipArchive(context, saved).toList().last()
        assertFalse(restored.errorMessage, restored.status == ExtractionStatus.ERROR)
        val last = unpack(archive, inPlace = false)
        assertEquals(last.errorMessage, UnpackProblem.DAMAGED_FILES_SKIPPED, last.problem)
        assertOnlyTheDamagedFileIsMissing()
    }
}

package com.biplov.kaihatch.engine

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.biplov.kaihatch.data.ResumeJournalManager
import com.biplov.kaihatch.model.ArchiveFormat
import com.biplov.kaihatch.model.CompressionSettings
import com.biplov.kaihatch.model.CompressionStatus
import com.biplov.kaihatch.model.ExtractionStatus
import com.biplov.kaihatch.model.VerificationLevel
import com.biplov.kaihatch.model.VerificationStatus
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.apache.commons.compress.archivers.zip.ZipFile
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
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

/** An empty file takes 2 bytes once deflated. That must not be read as its real size. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EmptyFileInZipTest {

    private lateinit var context: Context
    private lateinit var workDir: File
    private val photo = ByteArray(700_000).also { Random(7L).nextBytes(it) }
    private val contents = linkedMapOf(
        "first_empty.txt" to ByteArray(0),
        "docs/notes.txt" to "hello ".repeat(5000).toByteArray(),
        "docs/empty_file.txt" to ByteArray(0),
        "photo.jpg" to photo,
        "last_empty.txt" to ByteArray(0)
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        KaiHatchEngine.faultInjector = TruncationFaultInjector.NoOp
        workDir = File(context.cacheDir, "empty_file_tests_${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        KaiHatchEngine.faultInjector = TruncationFaultInjector.NoOp
        File(context.filesDir, "journals").deleteRecursively()
        workDir.deleteRecursively()
    }

    private fun createZip(): File = File(workDir, "with_empty.zip").also { file ->
        ZipOutputStream(file.outputStream()).use { zip ->
            contents.forEach { (path, bytes) ->
                zip.putNextEntry(ZipEntry(path))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
    }

    @Test
    fun emptyFilesKeepTheirRealSize() {
        val entries = ZipParser.parseArchive(createZip())
        assertEquals(contents.keys.toList(), entries.map { it.path })
        val empty = entries.single { it.path == "docs/empty_file.txt" }
        assertTrue("The packed form of an empty file is not empty", empty.compressedSize > 0L)
        assertEquals(0L, empty.uncompressedSize)
    }

    @Test
    fun theBackupReaderAgrees() {
        val file = createZip()
        ZipFile(file).use { zip ->
            zip.entries.asSequence().forEach { entry ->
                val sizes = CommonsCompressBufferStrategy.resolveZipArchiveEntrySizes(entry, file.length())
                assertEquals(entry.name, contents.getValue(entry.name).size.toLong(), sizes.uncompressedSize)
            }
        }
    }

    @Test
    fun aMissingSizeStillFallsBackToThePackedSize() {
        val file = createZip()
        val bytes = file.readBytes()
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val name = "photo.jpg".toByteArray()
        val header = (0..bytes.size - 46 - name.size).last { at ->
            buffer.getInt(at) == 0x02014b50 && bytes.copyOfRange(at + 46, at + 46 + name.size).contentEquals(name)
        }
        buffer.putInt(header + 24, 0)
        file.writeBytes(bytes)

        val entry = ZipParser.parseArchive(file).single { it.path == "photo.jpg" }
        assertEquals(entry.compressedSize, entry.uncompressedSize)
    }

    @Test
    fun fullVerifyPasses() = runBlocking {
        val result = KaiHatchEngine.verifyArchive(createZip(), level = VerificationLevel.FULL_VERIFY).last()
        assertEquals(result.detailMessage, VerificationStatus.PASSED_FULL_INTEGRITY, result.status)
    }

    @Test
    fun standardUnpacksEveryFile() = unpackAndCompare(inPlace = false)

    @Test
    fun inPlaceUnpacksEveryFile() = unpackAndCompare(inPlace = true)

    @Test
    fun passwordProtectedEmptyFilesUnpackInStandard() = unpackProtected(inPlace = false)

    @Test
    fun passwordProtectedEmptyFilesUnpackInPlace() = unpackProtected(inPlace = true)

    private fun unpackProtected(inPlace: Boolean) = runBlocking {
        val source = File(workDir, "docs").apply { mkdirs() }
        File(source, "empty_file.txt").writeBytes(ByteArray(0))
        File(source, "photo.jpg").writeBytes(photo)
        val archive = File(workDir, "protected.zip")
        val packed = HatchCompressEngine.compressFiles(
            itemsToCompress = listOf(source),
            targetArchiveFile = archive,
            settings = CompressionSettings(archiveName = archive.name, format = ArchiveFormat.ZIP, password = "secret")
        ).toList().last()
        assertEquals(packed.errorMessage, CompressionStatus.COMPLETED, packed.status)

        val empty = ZipParser.parseArchive(archive).single { it.path.endsWith("empty_file.txt") }
        assertTrue(empty.isEncrypted)
        assertEquals(0L, empty.uncompressedSize)

        val outputDir = File(workDir, "out").apply { mkdirs() }
        val last = KaiHatchEngine.extractArchive(
            archiveFile = archive,
            targetDir = outputDir,
            isHatchMode = inPlace,
            password = "secret",
            context = context
        ).toList().last()
        assertEquals(last.errorMessage, ExtractionStatus.COMPLETED, last.status)
        val files = outputDir.walkTopDown().filter { it.isFile }.associateBy { it.name }
        assertEquals(0L, files.getValue("empty_file.txt").length())
        assertArrayEquals(photo, files.getValue("photo.jpg").readBytes())
    }

    @Test
    fun anInterruptedUnpackWithEmptyFilesResumes() = runBlocking {
        val large = ByteArray(7_500_000).also { bytes ->
            Random(11L).nextBytes(bytes)
            bytes.fill(1, 0, 2_000_000)
        }
        val files = linkedMapOf(
            "docs/" to null,
            "docs/empty_file.txt" to ByteArray(0),
            "docs/notes.txt" to contents.getValue("docs/notes.txt"),
            "large.bin" to large,
            "photos/" to null,
            "photos/last_empty.txt" to ByteArray(0)
        )
        val archive = File(workDir, "interrupted.zip")
        ZipOutputStream(archive.outputStream()).use { zip ->
            files.forEach { (path, bytes) ->
                zip.putNextEntry(ZipEntry(path))
                bytes?.let { zip.write(it) }
                zip.closeEntry()
            }
        }
        val outputDir = File(workDir, "out").apply { mkdirs() }
        var hit = false
        KaiHatchEngine.faultInjector = object : TruncationFaultInjector {
            override fun onPoint(point: DestructivePoint, currentArchiveBytes: Long, detail: String) {
                if (point == DestructivePoint.AFTER_TAILSWAP_TRUNCATE && !hit) {
                    hit = true
                    throw SimulatedFaultException(point, 1, currentArchiveBytes, "Interrupted at $point")
                }
            }
        }
        val interrupted = KaiHatchEngine.extractArchive(
            archiveFile = archive,
            targetDir = outputDir,
            isHatchMode = true,
            context = context
        ).toList().last()
        KaiHatchEngine.faultInjector = TruncationFaultInjector.NoOp
        assertEquals(ExtractionStatus.ERROR, interrupted.status)

        val saved = ResumeJournalManager.loadPendingStates(context).single { it.archivePath == archive.absolutePath }
        assertEquals(4, saved.totalFiles)
        assertEquals(6, saved.totalEntries)
        val updates = KaiHatchEngine.resumeInterruptedExtraction(context, saved).toList()
        val last = updates.last()
        assertEquals(last.errorMessage, ExtractionStatus.COMPLETED, last.status)
        assertEquals(4, last.totalFiles)
        assertEquals(4, last.completedFiles)
        updates.filter { it.totalEntries > 0 }.forEach { assertEquals(it.status.name, 4, it.totalFiles) }
        files.forEach { (path, bytes) ->
            if (bytes != null) assertArrayEquals(path, bytes, File(outputDir, path).readBytes())
        }
    }

    private fun unpackAndCompare(inPlace: Boolean) = runBlocking {
        val outputDir = File(workDir, "out").apply { mkdirs() }
        val last = KaiHatchEngine.extractArchive(
            archiveFile = createZip(),
            targetDir = outputDir,
            isHatchMode = inPlace,
            context = context
        ).toList().last()

        assertEquals(last.errorMessage, ExtractionStatus.COMPLETED, last.status)
        contents.forEach { (path, bytes) ->
            assertArrayEquals(path, bytes, File(outputDir, path).readBytes())
        }
    }
}

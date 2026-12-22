package com.biplov.kaihatch.engine

import android.content.Context
import androidx.test.core.app.ApplicationProvider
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

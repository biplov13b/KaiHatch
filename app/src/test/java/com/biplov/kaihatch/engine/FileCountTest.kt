package com.biplov.kaihatch.engine

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.biplov.kaihatch.model.ExtractionStatus
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** People see how many files there are, so folders stay out of every count that is shown. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FileCountTest {

    private lateinit var context: Context
    private lateinit var workDir: File
    private val body = "hello ".repeat(2000).toByteArray()
    private val folders = listOf("docs/", "docs/old/", "photos/")
    private val files = listOf("readme.txt", "docs/a.txt", "docs/old/b.txt", "photos/c.jpg", "photos/d.jpg")

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        KaiHatchEngine.faultInjector = TruncationFaultInjector.NoOp
        workDir = File(context.cacheDir, "file_count_tests_${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        workDir.deleteRecursively()
    }

    private fun zip() = File(workDir, "a.zip").also { file ->
        ZipOutputStream(file.outputStream()).use { out ->
            folders.forEach { out.putNextEntry(ZipEntry(it)); out.closeEntry() }
            files.forEach { out.putNextEntry(ZipEntry(it)); out.write(body); out.closeEntry() }
        }
    }

    private fun sevenZ() = File(workDir, "a.7z").also { file ->
        SevenZOutputFile(file).use { out ->
            (folders + files).forEach { path ->
                val folder = path.endsWith("/")
                out.putArchiveEntry(SevenZArchiveEntry().apply { name = path.trimEnd('/'); isDirectory = folder })
                if (!folder) out.write(body)
                out.closeArchiveEntry()
            }
        }
    }

    private fun tarGz() = File(workDir, "a.tar.gz").also { file ->
        TarArchiveOutputStream(GZIPOutputStream(file.outputStream())).use { out ->
            (folders + files).forEach { path ->
                val folder = path.endsWith("/")
                out.putArchiveEntry(TarArchiveEntry(path).apply { if (!folder) size = body.size.toLong() })
                if (!folder) out.write(body)
                out.closeArchiveEntry()
            }
        }
    }

    private fun check(archive: File, inPlace: Boolean) = runBlocking {
        val updates = KaiHatchEngine.extractArchive(
            archiveFile = archive,
            targetDir = File(workDir, "out").apply { mkdirs() },
            isHatchMode = inPlace,
            context = context
        ).toList()
        val last = updates.last()
        assertEquals(last.errorMessage, ExtractionStatus.COMPLETED, last.status)
        assertEquals(files.size, last.totalFiles)
        assertEquals(files.size, last.completedFiles)
        updates.filter { it.totalEntries > 0 }.forEach {
            assertTrue("${it.completedFiles} of ${it.totalFiles}", it.completedFiles <= it.totalFiles)
        }
    }

    @Test
    fun beforeUnpacking() {
        val summary = SpaceLabEngine.computeArchiveSummary(zip(), deviceFreeBytes = 1L shl 40)
        assertEquals(files.size, summary.fileCount)
        assertEquals(files.size + folders.size, summary.entryCount)
    }

    @Test
    fun standardZip() = check(zip(), inPlace = false)

    @Test
    fun inPlaceZip() = check(zip(), inPlace = true)

    @Test
    fun standardSevenZ() = check(sevenZ(), inPlace = false)

    @Test
    fun inPlaceSevenZ() = check(sevenZ(), inPlace = true)

    @Test
    fun standardTarGz() = check(tarGz(), inPlace = false)

    @Test
    fun inPlaceTarGz() = check(tarGz(), inPlace = true)
}

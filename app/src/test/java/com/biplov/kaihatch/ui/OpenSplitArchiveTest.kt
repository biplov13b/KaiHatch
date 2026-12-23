package com.biplov.kaihatch.ui

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.biplov.kaihatch.R
import com.biplov.kaihatch.engine.HatchCompressEngine
import com.biplov.kaihatch.model.CompressionSettings
import com.biplov.kaihatch.model.CompressionStatus
import com.biplov.kaihatch.model.ExtractionStatus
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.util.Random
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OpenSplitArchiveTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private lateinit var viewModel: HatchViewModel
    private lateinit var parts: List<File>

    @Before
    fun setUp() {
        viewModel = HatchViewModel(app)
        val whole = temp.newFile("whole")
        ZipOutputStream(whole.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("photo.jpg"))
            zip.write(ByteArray(90_000).also { Random(3).nextBytes(it) })
            zip.closeEntry()
        }
        val folder = temp.newFolder("downloads")
        parts = whole.readBytes().toList().chunked(40_000).mapIndexed { i, bytes ->
            File(folder, "Trip.zip.00${i + 1}").apply { writeBytes(bytes.toByteArray()) }
        }
    }

    private fun waitUntil(condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 15_000
        while (!condition() && System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        assertTrue("Timed out", condition())
    }

    @Test
    fun aCompleteSetOpens() {
        viewModel.selectArchive(parts[1])
        waitUntil { viewModel.archiveSummary.value != null }
        assertEquals("Trip.zip", viewModel.archiveSummary.value!!.fileName)
        assertEquals(1, viewModel.archiveSummary.value!!.entryCount)
        assertEquals(listOf("Trip.zip"), parts[0].parentFile!!.list()!!.toList())
    }

    @Test
    fun aMissingPartIsExplainedAndNothingChanges() {
        parts[1].delete()
        viewModel.selectArchive(parts[0])
        waitUntil { viewModel.extractionProgress.value.status == ExtractionStatus.ERROR }
        val message = viewModel.extractionProgress.value.errorMessage!!
        assertTrue(message, message.contains("Trip.zip.002"))
        assertNull(viewModel.archiveSummary.value)
        assertEquals(setOf("Trip.zip.001", "Trip.zip.003"), parts[0].parentFile!!.list()!!.toSet())
    }

    @Test
    fun anUnfinishedSetIsExplainedAndNothingChanges() {
        parts[2].delete()
        viewModel.selectArchive(parts[0])
        waitUntil { viewModel.extractionProgress.value.status == ExtractionStatus.ERROR }
        assertEquals(app.getString(R.string.split_incomplete), viewModel.extractionProgress.value.errorMessage)
        assertEquals(setOf("Trip.zip.001", "Trip.zip.002"), parts[0].parentFile!!.list()!!.toSet())
    }

    /** Cleaning up after a failed pack used to delete the user's own numbered files next to it. */
    @Test
    fun aFailedPackLeavesNumberedFilesAlone() = runBlocking {
        val folder = parts[0].parentFile!!
        val target = File(folder, "Trip.zip").apply { mkdir() }
        val source = temp.newFile("source.txt").apply { writeText("text") }
        val last = HatchCompressEngine.compressFiles(listOf(source), target, CompressionSettings(archiveName = "Trip")).toList().last()
        assertEquals(CompressionStatus.ERROR, last.status)
        assertTrue(parts.all { it.exists() })
    }
}

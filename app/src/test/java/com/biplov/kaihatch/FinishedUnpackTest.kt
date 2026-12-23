package com.biplov.kaihatch

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.biplov.kaihatch.data.StorageHelper
import com.biplov.kaihatch.data.ExtractedFolderEntry
import com.biplov.kaihatch.model.ExtractionProgress
import com.biplov.kaihatch.model.ExtractionStatus
import com.biplov.kaihatch.model.UnpackProblem
import com.biplov.kaihatch.ui.HatchViewModel
import com.biplov.kaihatch.ui.screens.resolveTargetExtractedFolder
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** What stays on screen once unpacking has finished. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FinishedUnpackTest {

    private lateinit var app: Application
    private lateinit var workDir: File
    private lateinit var viewModel: HatchViewModel

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        workDir = File(app.cacheDir, "finished_${System.nanoTime()}").apply { mkdirs() }
        viewModel = HatchViewModel(app)
        viewModel.setHatchMode(false)
    }

    @After
    fun tearDown() {
        workDir.deleteRecursively()
        StorageHelper.getExtractedDir(app).deleteRecursively()
    }

    private fun zipBytes(vararg names: String): ByteArray = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { zip ->
            names.forEach { name ->
                zip.putNextEntry(ZipEntry(name))
                zip.write("Text of $name".toByteArray())
                zip.closeEntry()
            }
        }
    }.toByteArray()

    private fun waitUntil(what: String, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 20_000L
        while (!condition()) {
            assertTrue("Timed out: $what, ${viewModel.extractionProgress.value}", System.currentTimeMillis() < end)
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
    }

    private fun open(file: File) {
        viewModel.selectArchive(file)
        waitUntil("open ${file.name}") { viewModel.archiveSummary.value != null }
    }

    private fun waitUntilUnpacked(): ExtractionProgress {
        waitUntil("unpack") { viewModel.extractionProgress.value.status == ExtractionStatus.COMPLETED }
        return viewModel.extractionProgress.value
    }

    private fun unpackedFolder(): ExtractedFolderEntry? = resolveTargetExtractedFolder(
        viewModel.extractedFolders.value,
        viewModel.lastCompletedTarget.value,
        viewModel.extractionProgress.value.outputDirectory
    )

    @Test
    fun theArchiveIsClosedAfterStandardButStaysOpenInExplorer() {
        val zip = File(workDir, "plain.zip").apply { writeBytes(zipBytes("a.txt", "b.txt")) }
        open(zip)
        viewModel.startExtraction(requirePersistentFolder = false)
        val done = waitUntilUnpacked()

        assertNull(viewModel.archiveSummary.value)
        assertNull(viewModel.selectedArchiveFile.value)
        assertNull(done.joinedArchiveName)
        assertTrue(zip.exists())
        assertEquals(zip, viewModel.exploringArchive.value)

        // Unpacking a selection from Explorer opens the archive again and leaves it open.
        viewModel.toggleExplorerSelection("a.txt")
        viewModel.setGrantedFolderForTest()
        viewModel.extractSelectedExplorerEntries()
        waitUntil("selection") {
            viewModel.extractionProgress.value.let { it.status == ExtractionStatus.COMPLETED && it.totalFiles == 1 }
        }
        assertNotNull(viewModel.archiveSummary.value)
    }

    @Test
    fun theArchiveIsAlsoClosedWhenOnlyDamagedFilesAreMissing() {
        val bytes = zipBytes("good.txt", "bad.txt")
        // Change the stored checksum of the second file, in its entry in the list at the end of the ZIP.
        val lastHeader = (bytes.size - 4 downTo 0).first {
            bytes[it] == 'P'.code.toByte() && bytes[it + 1] == 'K'.code.toByte() && bytes[it + 2].toInt() == 1 && bytes[it + 3].toInt() == 2
        }
        bytes[lastHeader + 16] = (bytes[lastHeader + 16].toInt() xor 0xFF).toByte()
        val zip = File(workDir, "damaged.zip").apply { writeBytes(bytes) }
        open(zip)
        viewModel.startExtraction(requirePersistentFolder = false)
        waitUntil("damaged unpack") { viewModel.extractionProgress.value.status == ExtractionStatus.ERROR }

        assertEquals(UnpackProblem.DAMAGED_FILES_SKIPPED, viewModel.extractionProgress.value.problem)
        assertNull(viewModel.archiveSummary.value)
        assertNull(viewModel.selectedArchiveFile.value)
        assertTrue(zip.exists())
    }

    @Test
    fun removingTheFolderTakesAwayItsButton() {
        open(File(workDir, "remove.zip").apply { writeBytes(zipBytes("a.txt")) })
        viewModel.startExtraction(requirePersistentFolder = false)
        waitUntilUnpacked()
        val folder = unpackedFolder()
        assertNotNull(folder)

        viewModel.deleteExtractedFolder(folder!!)
        waitUntil("remove") { viewModel.extractedFolders.value.none { it.id == folder.id } }
        assertNull(unpackedFolder())
    }

    @Test
    fun aJoinedSplitArchiveIsNamed() {
        val bytes = zipBytes("a.txt", "b.txt", "c.txt")
        val half = bytes.size / 2
        val first = File(workDir, "set.zip.001").apply { writeBytes(bytes.copyOfRange(0, half)) }
        File(workDir, "set.zip.002").writeBytes(bytes.copyOfRange(half, bytes.size))
        open(first)
        viewModel.startExtraction(requirePersistentFolder = false)
        assertEquals("set.zip", waitUntilUnpacked().joinedArchiveName)
        assertTrue(File(workDir, "set.zip").exists())
    }

    @Test
    fun clearingTheLogClearsTheNotesAboutIt() {
        val finished = ExtractionProgress(
            status = ExtractionStatus.COMPLETED,
            problem = UnpackProblem.DAMAGED_FILES_KEPT,
            damagedFiles = listOf("a.txt"),
            hasRenamedFiles = true,
            joinedArchiveName = "set.zip"
        )
        show(finished)
        viewModel.clearConsoleLogs()
        val cleared = viewModel.extractionProgress.value
        assertEquals(ExtractionStatus.COMPLETED, cleared.status)
        assertNull(cleared.problem)
        assertFalse(cleared.hasRenamedFiles)
        assertEquals("set.zip", cleared.joinedArchiveName)

        val failed = ExtractionProgress(status = ExtractionStatus.ERROR, errorMessage = "Damaged")
        show(failed.copy(problem = UnpackProblem.DAMAGED_FILES_SKIPPED))
        viewModel.clearConsoleLogs()
        assertEquals(ExtractionStatus.IDLE, viewModel.extractionProgress.value.status)

        // Other errors still need an answer from the user, and a running job is never touched.
        show(failed)
        viewModel.clearConsoleLogs()
        assertEquals(ExtractionStatus.ERROR, viewModel.extractionProgress.value.status)
        show(finished.copy(status = ExtractionStatus.EXTRACTING))
        viewModel.clearConsoleLogs()
        assertEquals(UnpackProblem.DAMAGED_FILES_KEPT, viewModel.extractionProgress.value.problem)
    }

    private fun show(progress: ExtractionProgress) = flow<ExtractionProgress>("_extractionProgress").let { it.value = progress }

    private fun HatchViewModel.setGrantedFolderForTest() {
        val folder = File(workDir, "chosen").apply { mkdirs() }
        onFolderPermissionGranted(android.net.Uri.fromFile(folder))
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> flow(name: String): MutableStateFlow<T> =
        HatchViewModel::class.java.getDeclaredField(name).apply { isAccessible = true }.get(viewModel) as MutableStateFlow<T>
}

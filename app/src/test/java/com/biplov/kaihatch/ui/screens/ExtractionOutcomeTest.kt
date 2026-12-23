package com.biplov.kaihatch.ui.screens

import com.biplov.kaihatch.model.ExtractionProgress
import com.biplov.kaihatch.model.ExtractionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExtractionOutcomeTest {

    private fun shortened(name: String) = ExtractionProgress(
        archiveName = name,
        isHatchMode = true,
        originalArchiveBytes = 100L,
        currentArchiveBytesOnDisk = 40L,
        bytesReclaimed = 60L
    )

    @Test
    fun `the stop question says what happens to each format`() {
        assertEquals(ArchiveOutcome.REBUILT, shortened("a.zip").outcomeIfStopped())
        assertEquals(ArchiveOutcome.REBUILT, shortened("a.APK").outcomeIfStopped())
        assertEquals(ArchiveOutcome.RESUMABLE, shortened("a.tar").outcomeIfStopped())
        assertEquals(ArchiveOutcome.INCOMPLETE, shortened("a.7z").outcomeIfStopped())
    }

    @Test
    fun `nothing removed yet means the archive is unchanged in every format`() {
        for (name in listOf("a.zip", "a.tar", "a.7z")) {
            val untouched = shortened(name).copy(currentArchiveBytesOnDisk = 100L, bytesReclaimed = 0L)
            assertEquals(name, ArchiveOutcome.UNCHANGED, untouched.outcomeIfStopped())
            assertEquals(name, ArchiveOutcome.UNCHANGED, untouched.outcomeAfterEnd())
            assertEquals(name, ArchiveOutcome.UNCHANGED, shortened(name).copy(isHatchMode = false).outcomeIfStopped())
        }
    }

    @Test
    fun `a zip only counts as rebuilt once that has really happened`() {
        assertEquals(ArchiveOutcome.RESUMABLE, shortened("a.zip").outcomeAfterEnd())
        assertEquals(ArchiveOutcome.REBUILT, shortened("a.zip").copy(isArchiveRebuilt = true).outcomeAfterEnd())
        assertEquals(ArchiveOutcome.INCOMPLETE, shortened("a.7z").outcomeAfterEnd())
    }

    @Test
    fun `out of space is only reported for a failed job`() {
        val full = ExtractionProgress(
            status = ExtractionStatus.ERROR,
            errorMessage = "Decompression failed for 'a': write failed: ENOSPC (No space left on device)"
        )
        assertTrue(full.isOutOfSpace)
        assertFalse(full.copy(status = ExtractionStatus.CANCELLED).isOutOfSpace)
        assertFalse(full.copy(errorMessage = "CRC mismatch").isOutOfSpace)
    }

    @Test
    fun `the folder name comes from a path or a folder address`() {
        fun folder(path: String?) = ExtractionProgress(outputDirectory = path).outputFolderName()
        assertEquals("Holiday 2026", folder("/storage/emulated/0/Download/Holiday 2026/"))
        assertEquals("Trip", folder("Internal Storage / Download/Trip"))
        assertEquals("Trip", folder("content://x/tree/primary%3ADownload%2FTrip"))
        assertNull(folder(null))
    }

    @Test
    fun `a final report without totals keeps the last known ones`() {
        val running = ExtractionProgress(archiveName = "a.zip", totalEntries = 10, outputDirectory = "/x/a")
        val ended = ExtractionProgress(archiveName = "a.zip", completedEntries = 6).withTotalsFrom(running)
        assertEquals(10, ended.totalEntries)
        assertEquals("/x/a", ended.outputDirectory)
        assertEquals(0, ExtractionProgress(archiveName = "b.zip").withTotalsFrom(running).totalEntries)
    }
}

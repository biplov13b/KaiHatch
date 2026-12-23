package com.biplov.kaihatch.engine

import android.net.Uri
import com.biplov.kaihatch.data.StorageHelper
import com.biplov.kaihatch.model.ArchiveFormat
import com.biplov.kaihatch.model.PlanModeVerdict
import com.biplov.kaihatch.model.PreExtractionStoragePlan
import com.biplov.kaihatch.model.StoragePlannerRecommendation
import com.biplov.kaihatch.model.ZipEntryInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StorageFitRulesTest {

    private val mb = 1024L * 1024L

    private fun plan(
        freeBytes: Long?,
        format: ArchiveFormat = ArchiveFormat.ZIP,
        sameVolume: Boolean = true,
        firstUncompressedSize: Long = 100L * mb
    ): PreExtractionStoragePlan = SpaceLabEngine.computePreExtractionStoragePlan(
        archiveSizeBytes = 400L * mb,
        entries = List(4) { i ->
            ZipEntryInfo(
                path = "photo$i.raw",
                name = "photo$i.raw",
                isDirectory = false,
                compressedSize = 100L * mb,
                uncompressedSize = if (i == 0) firstUncompressedSize else 100L * mb,
                crc32 = 1L + i,
                compressionMethod = 0,
                localHeaderOffset = i * 100L * mb
            )
        },
        format = format,
        destinationFreeBytes = freeBytes,
        isDestinationCapacityReliable = freeBytes != null,
        isSourceOnDestinationVolume = sameVolume
    )

    @Test
    fun `only says it will not fit when the files alone exceed the free space`() {
        val needed = plan(1L).standardPeakAdditionalBytes
        val reserve = plan(1L).safetyReserveBytes
        assertTrue(reserve > 0L)

        assertEquals(PlanModeVerdict.INSUFFICIENT_SPACE, plan(needed - 1L).standardVerdict)
        assertEquals(PlanModeVerdict.TIGHT, plan(needed).standardVerdict)
        assertEquals(PlanModeVerdict.TIGHT, plan(needed + reserve - 1L).standardVerdict)
        assertEquals(PlanModeVerdict.FITS_SAFELY, plan(needed + reserve).standardVerdict)
    }

    @Test
    fun `an approximate estimate never gives a firm no`() {
        val approximate = plan(10L * mb, firstUncompressedSize = -1L)

        assertFalse(approximate.isEstimateReliable)
        assertEquals(PlanModeVerdict.TIGHT, approximate.standardVerdict)
        assertEquals(StoragePlannerRecommendation.TIGHT_FIT, approximate.recommendation)
        assertFalse(approximate.canGuaranteeSufficientSpace)
    }

    @Test
    fun `a reliable zero means full and a missing value means unknown`() {
        val full = plan(0L)
        assertTrue(full.isDestinationCapacityReliable)
        assertEquals(0L, full.destinationFreeBytes)
        assertEquals(PlanModeVerdict.INSUFFICIENT_SPACE, full.standardVerdict)
        assertEquals(PlanModeVerdict.INSUFFICIENT_SPACE, full.hatchVerdict)
        assertEquals(StoragePlannerRecommendation.INSUFFICIENT_FOR_BOTH, full.recommendation)

        assertEquals(PlanModeVerdict.CAPACITY_UNKNOWN, plan(null).standardVerdict)
    }

    @Test
    fun `in place gets no credit for space freed on another volume`() {
        val same = plan(150L * mb)
        val other = plan(150L * mb, sameVolume = false)

        assertEquals(PlanModeVerdict.FITS_SAFELY, same.hatchVerdict)
        assertEquals(StoragePlannerRecommendation.HATCH_MODE_RECOMMENDED, same.recommendation)
        assertTrue(other.hatchPeakAdditionalBytes >= other.extractedSizeBytes)
        assertEquals(PlanModeVerdict.INSUFFICIENT_SPACE, other.hatchVerdict)
        assertEquals(StoragePlannerRecommendation.INSUFFICIENT_FOR_BOTH, other.recommendation)
    }

    @Test
    fun `a tight standard still points to in place when that fits`() {
        val needed = plan(1L).standardPeakAdditionalBytes
        assertEquals(StoragePlannerRecommendation.HATCH_MODE_RECOMMENDED, plan(needed).recommendation)
    }

    @Test
    fun `formats without in place keep a tight verdict`() {
        val needed = plan(1L, ArchiveFormat.TAR_GZ).standardPeakAdditionalBytes
        val tight = plan(needed, ArchiveFormat.TAR_GZ)
        assertEquals(PlanModeVerdict.UNSUPPORTED_MODE, tight.hatchVerdict)
        assertEquals(StoragePlannerRecommendation.TIGHT_FIT, tight.recommendation)
    }

    @Test
    fun `volumes are told apart by path and by picked folder`() {
        assertEquals("primary", StorageHelper.volumeIdForPath("/storage/emulated/0/Download/a.zip"))
        assertEquals("primary", StorageHelper.volumeIdForPath("/data/user/0/com.biplov.kaihatch/files/a.zip"))
        assertEquals("primary", StorageHelper.volumeIdForPath("/sdcard/a.zip"))
        assertEquals("primary", StorageHelper.volumeIdForPath("/storage/self/primary/a.zip"))
        assertEquals("1A2B-3C4D", StorageHelper.volumeIdForPath("/storage/1A2B-3C4D/a.zip"))
        assertEquals("1A2B-3C4D", StorageHelper.volumeIdForPath("/mnt/media_rw/1a2b-3c4d/a.zip"))

        val docs = "content://com.android.externalstorage.documents"
        assertEquals("primary", StorageHelper.volumeIdForUri(Uri.parse("$docs/tree/primary%3ADownload")))
        assertEquals("1A2B-3C4D", StorageHelper.volumeIdForUri(Uri.parse("$docs/tree/1A2B-3C4D%3A")))
        assertEquals(
            "1A2B-3C4D",
            StorageHelper.volumeIdForUri(Uri.parse("$docs/tree/primary%3A/document/1A2B-3C4D%3Aa.zip"))
        )
        assertNull(StorageHelper.volumeIdForUri(Uri.parse("content://com.example.cloud/document/12")))
    }

    @Test
    fun `volumes only count as different when both are known`() {
        val phoneFolder = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3ADownload")
        val cloudFile = Uri.parse("content://com.example.cloud/document/12")
        val appFolder = File("/storage/emulated/0/Android/data/com.biplov.kaihatch/files")

        assertFalse(StorageHelper.isSourceOnDestinationVolume("/storage/1A2B-3C4D/a.zip", null, appFolder, phoneFolder))
        assertFalse(StorageHelper.isSourceOnDestinationVolume("/storage/1A2B-3C4D/a.zip", null, appFolder, null))
        assertTrue(StorageHelper.isSourceOnDestinationVolume("/storage/emulated/0/a.zip", null, appFolder, phoneFolder))
        assertTrue(StorageHelper.isSourceOnDestinationVolume(null, cloudFile, appFolder, phoneFolder))
        assertTrue(StorageHelper.isSourceOnDestinationVolume("", cloudFile, appFolder, phoneFolder))
    }
}

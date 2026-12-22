package com.biplov.kaihatch.ui

import android.app.Application
import android.system.ErrnoException
import android.system.OsConstants
import androidx.test.core.app.ApplicationProvider
import com.biplov.kaihatch.data.StorageHelper
import com.biplov.kaihatch.engine.SpaceLabEngine
import com.biplov.kaihatch.ui.screens.HistoryDay
import com.biplov.kaihatch.ui.screens.formatDuration
import com.biplov.kaihatch.ui.screens.historyDayOf
import com.biplov.kaihatch.ui.screens.startOfDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.io.IOException
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HistoryAndSpaceLabTest {

    private fun time(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance().apply {
            clear()
            set(year, month, day, hour, minute)
        }.timeInMillis

    @Test
    fun historyDays_splitAtMidnight() {
        val today = startOfDay(time(2026, Calendar.DECEMBER, 22, 15, 30))
        assertEquals(HistoryDay.TODAY, historyDayOf(time(2026, Calendar.DECEMBER, 22, 0, 0), today))
        assertEquals(HistoryDay.YESTERDAY, historyDayOf(time(2026, Calendar.DECEMBER, 21, 23, 59), today))
        assertEquals(HistoryDay.YESTERDAY, historyDayOf(time(2026, Calendar.DECEMBER, 21, 0, 0), today))
        assertEquals(HistoryDay.EARLIER, historyDayOf(time(2026, Calendar.DECEMBER, 20, 23, 59), today))
    }

    @Test
    fun historyDays_followTheClockChange() {
        val original = TimeZone.getDefault()
        try {
            // 25 October 2026 is 25 hours long in Berlin.
            TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"))
            val today = startOfDay(time(2026, Calendar.OCTOBER, 26, 9, 0))
            assertEquals(HistoryDay.YESTERDAY, historyDayOf(time(2026, Calendar.OCTOBER, 25, 0, 30), today))
        } finally {
            TimeZone.setDefault(original)
        }
    }

    @Test
    fun durations_readAsSecondsMinutesAndHours() {
        fun text(ms: Long) = formatDuration(ms, Locale.US).replace('\u00A0', ' ')
        assertEquals("0.1 sec", text(20))
        assertEquals("1.2 sec", text(1_180 + 40))
        assertEquals("41 sec", text(41_260))
        assertEquals("1 min 28 sec", text(88_410))
        assertEquals("2 min", text(120_000))
        assertEquals("1 hr 5 min", text(3_930_000))
    }

    @Test
    fun outOfSpace_isFoundInNestedErrors() {
        assertTrue(SpaceLabEngine.isOutOfSpace(IOException("write failed", ErrnoException("write", OsConstants.ENOSPC))))
        assertTrue(SpaceLabEngine.isOutOfSpace(IOException("No space left on device")))
        assertFalse(SpaceLabEngine.isOutOfSpace(IOException("Permission denied")))
    }

    @Test
    fun failedSample_reportsErrorAndStopsSpinner() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        // A folder with the sample's name makes creating the file fail.
        val blocker = File(StorageHelper.getSampleArchivesDir(app), "kaihatch_sample_3mb.zip")
        assertTrue(File(blocker, "child").mkdirs())

        val viewModel = HatchViewModel(app)
        viewModel.generateTestPackage(3)
        assertTrue(viewModel.labGenerating.value)
        val deadline = System.currentTimeMillis() + 10_000
        while (viewModel.labGenerating.value && System.currentTimeMillis() < deadline) {
            Thread.sleep(20)
            ShadowLooper.idleMainLooper()
        }

        assertFalse(viewModel.labGenerating.value)
        assertNull(viewModel.labGeneratingSizeMb.value)
        assertEquals(LabSampleError(3, outOfSpace = false), viewModel.labError.value)
    }
}

package com.biplov.kaihatch.data

import android.app.Application
import android.app.Notification
import androidx.test.core.app.ApplicationProvider
import com.biplov.kaihatch.model.CompressionProgress
import com.biplov.kaihatch.model.CompressionStatus
import com.biplov.kaihatch.model.ExtractionProgress
import com.biplov.kaihatch.model.ExtractionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ArchiveNotificationTextTest {

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val mb = 1024L * 1024L
    private val name = "Holiday 2026.zip"

    private fun plain(text: String) = text.replace("\u2066", "").replace("\u2069", "")

    private fun unpacking(status: ExtractionStatus, speed: Long = 5 * mb) = ExtractionProgress(
        archiveName = name,
        status = status,
        totalEntries = 10,
        completedEntries = 5,
        currentFileName = "folder/medium.bin",
        totalUncompressedBytes = 1000 * mb,
        bytesExtracted = 400 * mb,
        bytesPerSecond = speed
    )

    @Test
    fun runningNotificationNamesTheArchiveAndRoundsTheTime() {
        val text = ArchiveNotificationTexts.unpacking(app, unpacking(ExtractionStatus.EXTRACTING), name)!!
        assertEquals("Unpacking $name", text.title)
        assertEquals("File 6 of 10 · about 2 min left", plain(text.line))
        assertTrue(plain(text.detail), plain(text.detail).startsWith("medium.bin · "))
        assertTrue(plain(text.detail), plain(text.detail).endsWith(" to go"))
    }

    @Test
    fun runningNotificationShowsTheSizeWhileTheSpeedIsUnknown() {
        val text = ArchiveNotificationTexts.unpacking(app, unpacking(ExtractionStatus.EXTRACTING, speed = 0L), name)!!
        assertTrue(plain(text.line), plain(text.line).matches(Regex("File 6 of 10 · 600.* MB to go")))
        assertEquals("medium.bin", plain(text.detail))
    }

    @Test
    fun theLastFileNeverCountsPastTheTotal() {
        val progress = unpacking(ExtractionStatus.TRUNCATING).copy(completedEntries = 10)
        assertTrue(ArchiveNotificationTexts.unpacking(app, progress, name)!!.line.startsWith("File 10 of 10"))
    }

    @Test
    fun foldersAreNotCountedAsFiles() {
        val progress = unpacking(ExtractionStatus.EXTRACTING)
            .copy(totalEntries = 14, completedEntries = 7, totalFolders = 4, completedFolders = 2)
        assertTrue(ArchiveNotificationTexts.unpacking(app, progress, name)!!.line.startsWith("File 6 of 10"))
    }

    @Test
    fun timeLeftIsRounded() {
        fun left(seconds: Long) = ArchiveNotificationTexts.formatTimeLeft(app, seconds * mb, mb)
        assertNull(ArchiveNotificationTexts.formatTimeLeft(app, mb, 0L))
        assertEquals("less than a minute left", left(59))
        assertEquals("about 1 min left", left(60))
        assertEquals("about 2 min left", left(134))
        assertEquals("about 1 h 0 min left", left(3599))
        assertEquals("about 2 h 5 min left", left(7500))
    }

    @Test
    fun pausedAndFinishedStatesSayWhatHappens() {
        val paused = ArchiveNotificationTexts.unpacking(app, unpacking(ExtractionStatus.PAUSED), name)!!
        assertEquals("Paused: $name", paused.title)
        assertTrue(plain(paused.line), plain(paused.line).endsWith("to go. Open KaiHatch to resume."))
        assertNull(ArchiveNotificationTexts.unpacking(app, unpacking(ExtractionStatus.CANCELLED), name))
        assertEquals("$name unpacked", ArchiveNotificationTexts.unpacked(app, unpacking(ExtractionStatus.COMPLETED), name).title)
        assertEquals("Couldn't unpack $name", ArchiveNotificationTexts.unpackFailed(app, name, null).title)
        assertFalse(ArchiveNotificationTexts.unpackFailed(app, name, "").line.isBlank())
    }

    @Test
    fun packingHasItsOwnProgressDoneAndFailedTexts() {
        val progress = CompressionProgress(
            status = CompressionStatus.COMPRESSING,
            totalFiles = 200,
            totalInputBytes = 100 * mb,
            processedInputBytes = 62 * mb,
            bytesPerSecond = 10 * mb
        )
        assertEquals("62% done · less than a minute left", plain(ArchiveNotificationTexts.packing(app, progress, name).line))
        assertTrue(plain(ArchiveNotificationTexts.packed(app, 200, 538 * mb, name).line).startsWith("200 files · 538"))
        assertEquals("disk error", ArchiveNotificationTexts.packFailed(app, name, "disk error").line)
        assertEquals("Couldn't create $name", ArchiveNotificationTexts.packFailed(app, name, "disk error").title)
    }

    @Test
    @Config(sdk = [34], qualifiers = "ru")
    fun fileCountsFollowTheLanguagesPluralRules() {
        fun count(files: Int) = plain(ArchiveNotificationTexts.packed(app, files, mb, name).line).substringBefore(" · ")
        assertEquals("1 файл", count(1))
        assertEquals("3 файла", count(3))
        assertEquals("200 файлов", count(200))
    }

    @Test
    fun aLockScreenThatHidesDetailsNeverShowsFileNames() {
        val text = ArchiveNotificationTexts.unpacking(app, unpacking(ExtractionStatus.EXTRACTING), name)!!
        val notification = HatchNotificationHelper.buildProgressNotification(app, text)
        assertEquals(Notification.VISIBILITY_PRIVATE, notification.visibility)
        val hidden = notification.publicVersion.extras
        assertEquals("KaiHatch is working", hidden.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertFalse(hidden.getCharSequence(Notification.EXTRA_TEXT).toString().contains("Holiday"))
    }

    @Test
    fun notificationsUseTheChosenAccent() {
        val prefs = app.getSharedPreferences("kaihatch_settings", 0)
        prefs.edit().putString("accent_palette", "OCEAN").commit()
        val ocean = HatchNotificationHelper.accentColor(app)
        prefs.edit().putString("accent_palette", "CORAL").commit()
        assertNotEquals(ocean, HatchNotificationHelper.accentColor(app))
    }

    /** Android 17 shows the home screen icon on notifications unless the app asks for its own. */
    @Test
    fun notificationsAskForTheAppIconInTheAccentColor() {
        val built = androidx.core.app.NotificationCompat.Builder(app, "any").setAppIcon().build()
        assertTrue(built.extras.getBoolean("android.app.preferSmallIcon"))
        assertEquals(com.biplov.kaihatch.R.drawable.ic_stat_notify, built.smallIcon.resId)
    }
}

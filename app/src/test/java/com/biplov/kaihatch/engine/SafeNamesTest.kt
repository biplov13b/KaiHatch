package com.biplov.kaihatch.engine

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import com.biplov.kaihatch.data.ResumeJournalManager
import com.biplov.kaihatch.data.StorageHelper
import com.biplov.kaihatch.data.shownReason
import com.biplov.kaihatch.model.ExtractionProgress
import com.biplov.kaihatch.model.ExtractionStatus
import com.biplov.kaihatch.ui.screens.breakAtSeparators
import com.biplov.kaihatch.ui.screens.mayOutlastBackgroundLimit
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.RandomAccessFile
import java.util.Locale
import java.util.Random
import java.util.zip.GZIPOutputStream

/** Names only change when Android can't store them or when a file would replace another one. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SafeNamesTest {

    private lateinit var context: Context
    private lateinit var workDir: File
    private lateinit var outputDir: File

    /** Listed name, name on disk. */
    private val names = listOf(
        "photo.jpg" to "photo.jpg",
        "photo.jpg" to "photo (2).jpg",
        "Setup/Data.bin" to "Setup/Data.bin",
        "setup/data.bin" to "Setup/data (2).bin",
        "game: part?.txt" to "game_ part_.txt",
        "plain name.v1..txt" to "plain name.v1..txt",
        "last.txt" to "last.txt"
    )
    private val contents = names.indices.map { i -> ByteArray(120_000 + i).also { Random(i.toLong()).nextBytes(it) } }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        workDir = File(context.cacheDir, "names_${System.nanoTime()}").apply { mkdirs() }
        outputDir = File(workDir, "out")
    }

    @After
    fun tearDown() {
        KaiHatchEngine.faultInjector = TruncationFaultInjector.NoOp
        File(context.filesDir, "journals").deleteRecursively()
        workDir.deleteRecursively()
    }

    private fun zip(files: List<Pair<String, ByteArray>>, encoding: String = "UTF-8"): File =
        File(workDir, "test.zip").also { file ->
            ZipArchiveOutputStream(file).use { out ->
                out.setEncoding(encoding)
                for ((name, bytes) in files) {
                    out.putArchiveEntry(ZipArchiveEntry(name))
                    out.write(bytes)
                    out.closeArchiveEntry()
                }
            }
        }

    private fun clashingZip() = zip(names.indices.map { names[it].first to contents[it] })

    private fun unpack(archive: File, inPlace: Boolean): ExtractionProgress = runBlocking {
        KaiHatchEngine.extractArchive(archive, outputDir, inPlace, context = context).toList().last()
    }

    private fun assertEverythingIsThere(label: String) {
        names.forEachIndexed { i, (_, saved) ->
            val file = File(outputDir, saved)
            assertTrue("$label: $saved is missing", file.isFile)
            assertArrayEquals("$label: $saved", contents[i], file.readBytes())
        }
        assertEquals(label, names.size, outputDir.walkTopDown().count { it.isFile })
    }

    private fun assertRenamesAreNoted(progress: ExtractionProgress) {
        assertTrue(progress.hasRenamedFiles)
        val lines = progress.journalLogs.filter { "RENAMED" in it }
        assertEquals(lines.toString(), 3, lines.size)
        assertTrue(lines.toString(), lines.any { "\"game: part?.txt\"" in it && "game_ part_.txt" in it })
    }

    @Test
    fun everyFileOfAClashingZipIsKept() {
        for (inPlace in listOf(false, true)) {
            val result = unpack(clashingZip(), inPlace)
            assertEquals(result.errorMessage, ExtractionStatus.COMPLETED, result.status)
            assertEverythingIsThere("in place $inPlace")
            assertRenamesAreNoted(result)
            outputDir.deleteRecursively()
        }
    }

    @Test
    fun ordinaryNamesStayExactlyAsTheyAre() {
        val ordinary = listOf(
            "a.txt", "A b, c (2).txt", ".nomedia", "trailing dot.", "trailing space ", "it's 100% #1 [x] {y}.exe",
            "\u6e38\u620f/\u8bbe\u7f6e.ini", "caf\u00e9/cafe.txt", "x".repeat(245) + ".txt", "deep/er/file"
        )
        val result = SafeNames()
        ordinary.forEach { assertEquals(it, result.next(it, isDirectory = false)) }
    }

    @Test
    fun onlyWhatAndroidRefusesIsReplaced() {
        val names = SafeNames()
        assertEquals("a_b_c.txt", names.next("a:b?c.txt", false))
        assertEquals("a_b_c (2).txt", names.next("a*b|c.txt", false))
        val long = names.next("\u6e38".repeat(120) + ".txt", false)!!
        assertTrue(long.toByteArray().size <= 255)
        assertTrue(long.endsWith(".txt"))
        assertEquals("item", names.next("item", false))
        assertNotEquals("item", names.next("item/inside.txt", false)!!.substringBefore('/'))
    }

    @Test
    fun oldChineseNamesAreReadable() {
        val before = Locale.getDefault()
        try {
            val listed = listOf("\u6e38\u620f\u8bbe\u7f6e.txt", "\u6211\u7684\u7167\u7247/\u65b0\u5e74.jpg")
            for (language in listOf(Locale.SIMPLIFIED_CHINESE, Locale.US)) {
                Locale.setDefault(language)
                val result = unpack(zip(listed.map { it to it.toByteArray() }, "GBK"), inPlace = false)
                assertEquals(ExtractionStatus.COMPLETED, result.status)
                listed.forEach { assertEquals(it, File(outputDir, it).readText()) }
                assertFalse("Reading old names correctly isn't a rename", result.hasRenamedFiles)
                outputDir.deleteRecursively()
            }
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test
    fun aClosedAppCanResumeOrRestoreWithoutLosingAFile() = runBlocking {
        for (restore in listOf(false, true)) for (occurrence in 1..names.size) {
            val label = "restore $restore, closed after save $occurrence"
            val archive = clashingZip()
            KaiHatchEngine.faultInjector = RecordingFaultInjector(DestructivePoint.AFTER_JOURNAL_SAVE, occurrence)
            runCatching { unpack(archive, inPlace = true) }
            KaiHatchEngine.faultInjector = TruncationFaultInjector.NoOp
            val saved = ResumeJournalManager.loadPendingStates(context).singleOrNull { it.archivePath == archive.absolutePath }
            if (saved != null) {
                val canRestore = ResumeJournalManager.assessRestoreEligibility(saved, context) is
                    ResumeJournalManager.RestoreEligibility.Restorable
                if (restore && canRestore) {
                    val restored = KaiHatchEngine.restoreInterruptedZipArchive(context, saved).toList().last()
                    assertNotEquals("$label: ${restored.errorMessage}", ExtractionStatus.ERROR, restored.status)
                    assertEquals(label, ExtractionStatus.COMPLETED, unpack(archive, inPlace = false).status)
                } else {
                    val last = KaiHatchEngine.resumeInterruptedExtraction(context, saved).toList().last()
                    assertEquals("$label: ${last.errorMessage}", ExtractionStatus.COMPLETED, last.status)
                }
            }
            assertEverythingIsThere(label)
            outputDir.deleteRecursively()
            File(context.filesDir, "journals").deleteRecursively()
            archive.delete()
        }
    }

    @Test
    fun sevenZipAndTarKeepEveryFileToo() {
        val sevenZ = File(workDir, "test.7z")
        SevenZOutputFile(sevenZ).use { out ->
            names.forEachIndexed { i, (name, _) ->
                out.putArchiveEntry(out.createArchiveEntry(sevenZ, name))
                out.write(contents[i])
                out.closeArchiveEntry()
            }
        }
        fun tar(file: File, gzip: Boolean) = file.also {
            val target = file.outputStream().let { stream -> if (gzip) GZIPOutputStream(stream) else stream }
            TarArchiveOutputStream(target).use { out ->
                names.forEachIndexed { i, (name, _) ->
                    out.putArchiveEntry(TarArchiveEntry(name).apply { size = contents[i].size.toLong() })
                    out.write(contents[i])
                    out.closeArchiveEntry()
                }
            }
        }
        for (archive in listOf(sevenZ, tar(File(workDir, "test.tar"), false), tar(File(workDir, "test.tar.gz"), true))) {
            val result = unpack(archive, inPlace = false)
            assertEquals("${archive.name}: ${result.errorMessage}", ExtractionStatus.COMPLETED, result.status)
            assertEverythingIsThere(archive.name)
            assertRenamesAreNoted(result)
            outputDir.deleteRecursively()
        }
    }

    @Test
    fun aPreviewShowsTheFileThatWasTapped() {
        val archive = zip(listOf("notes.txt" to "first".toByteArray(), "notes.txt" to "second".toByteArray()))
        val entries = RandomAccessFile(archive, "r").use { ZipParser.parseZipChannel(it.channel) }
        val app = ApplicationProvider.getApplicationContext<Application>()
        assertEquals(listOf("first", "second"), entries.map {
            StorageHelper.readArchiveEntryPreview(app, archive, null, it).contentPreview
        })
    }

    @Test
    fun rareErrorsAreExplainedInTheUsersLanguage() {
        fun inLanguage(tag: String) = context.createConfigurationContext(
            Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) }
        )
        val rare = ExtractionProgress(archiveName = "a.zip", status = ExtractionStatus.ERROR, errorMessage = "Rare reason")
        assertEquals("Rare reason", rare.shownReason(inLanguage("en"), canRestore = false))
        val german = rare.shownReason(inLanguage("de"), canRestore = false)!!
        assertTrue(german, german.startsWith("Das Entpacken"))
        assertNull(rare.copy(errorMessage = null).shownReason(inLanguage("de"), canRestore = false))
    }

    @Test
    fun longNamesAndLongJobs() {
        assertEquals("My_\u200BGame-\u200BPart.\u200Bzip", breakAtSeparators("My_Game-Part.zip"))
        assertEquals("ends_", breakAtSeparators("ends_"))
        val big = ExtractionProgress(archiveName = "a.zip", originalArchiveBytes = 60_000_000_000L)
        assertTrue(mayOutlastBackgroundLimit(big, sdk = 35))
        assertFalse(mayOutlastBackgroundLimit(big, sdk = 34))
        assertFalse(mayOutlastBackgroundLimit(big.copy(originalArchiveBytes = 1_000_000L), sdk = 36))
    }
}

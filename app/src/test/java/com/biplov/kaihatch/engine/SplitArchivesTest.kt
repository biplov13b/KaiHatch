package com.biplov.kaihatch.engine

import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Random
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class SplitArchivesTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var folder: File
    private val plenty: (File) -> Long = { Long.MAX_VALUE }
    private val payload = ByteArray(300_000).also { Random(7).nextBytes(it) }

    @Before
    fun setUp() {
        folder = temp.newFolder("downloads")
    }

    private fun zipBytes(): ByteArray = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { zip ->
            listOf("a.bin", "b.bin").forEach { name ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(payload)
                zip.closeEntry()
            }
        }
    }.toByteArray()

    private fun tarBytes(): ByteArray = ByteArrayOutputStream().also { out ->
        TarArchiveOutputStream(out).use { tar ->
            tar.putArchiveEntry(TarArchiveEntry("a.bin").also { it.size = payload.size.toLong() })
            tar.write(payload)
            tar.closeArchiveEntry()
        }
    }.toByteArray()

    private fun tarGzBytes(): ByteArray =
        ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(tarBytes()) } }.toByteArray()

    private fun sevenZBytes(): ByteArray {
        val file = File(temp.root, "whole.7z")
        SevenZOutputFile(file).use { out ->
            out.putArchiveEntry(out.createArchiveEntry(file, "a.bin"))
            out.write(payload)
            out.closeArchiveEntry()
        }
        return file.readBytes()
    }

    private fun split(base: String, bytes: ByteArray, count: Int = 5): List<File> {
        val size = (bytes.size + count - 1) / count
        return (0 until count).map { i ->
            File(folder, "$base." + "%03d".format(i + 1)).apply {
                writeBytes(bytes.copyOfRange(i * size, minOf(bytes.size, (i + 1) * size)))
            }
        }
    }

    private fun contents() = folder.listFiles()!!.associate { it.name to it.readBytes().contentHashCode() }

    private fun assertNothingChanged(before: Map<String, Int>) = assertEquals(before, contents())

    @Test
    fun everyKindIsJoinedUnderItsOwnName() {
        val kinds = mapOf(
            "a.zip" to zipBytes(), "b.7z" to sevenZBytes(), "c.tar" to tarBytes(),
            "d.tar.gz" to tarGzBytes(), "e.tgz" to tarGzBytes()
        )
        kinds.forEach { (name, bytes) ->
            val parts = split(name, bytes)
            val result = SplitArchives.join(parts[0], plenty)
            assertEquals(name, SplitArchives.Result.Ready(File(folder, name), joined = true), result)
            assertArrayEquals(name, bytes, File(folder, name).readBytes())
            assertTrue(name, parts.none { it.exists() })
        }
        assertEquals(kinds.keys, folder.list()!!.toSet())
    }

    @Test
    fun anyPartCanBePicked() {
        val parts = split("a.zip", zipBytes())
        assertEquals(SplitArchives.Result.Ready(File(folder, "a.zip"), joined = true), SplitArchives.join(parts[3], plenty))
        ZipFile(File(folder, "a.zip")).use { assertEquals(2, it.size()) }
    }

    @Test
    fun aMissingFirstOrMiddlePartIsNamed() {
        listOf(0, 1, 3).forEach { missing ->
            val parts = split("a.zip", zipBytes())
            parts[missing].delete()
            val before = contents()
            assertEquals(
                SplitArchives.Result.PartMissing(parts[missing].name),
                SplitArchives.join(parts[4], plenty)
            )
            assertNothingChanged(before)
        }
    }

    @Test
    fun aMissingLastPartIsNoticedForEveryKind() {
        mapOf("a.zip" to zipBytes(), "b.7z" to sevenZBytes(), "c.tar" to tarBytes(), "d.tar.gz" to tarGzBytes())
            .forEach { (name, bytes) ->
                val parts = split(name, bytes)
                parts.last().delete()
                val before = contents()
                assertEquals(name, SplitArchives.Result.Incomplete, SplitArchives.join(parts[0], plenty))
                assertNothingChanged(before)
            }
    }

    @Test
    fun aHalfDownloadedPartIsNoticed() {
        listOf(0, 2, 4).forEach { short ->
            val parts = split("a.zip", zipBytes())
            parts[short].writeBytes(parts[short].readBytes().let { it.copyOf(it.size / 2) })
            val before = contents()
            assertEquals(SplitArchives.Result.Incomplete, SplitArchives.join(parts[0], plenty))
            assertNothingChanged(before)
        }
    }

    @Test
    fun onlyTheFirstPartIsNotJoined() {
        val parts = split("a.zip", zipBytes())
        parts.drop(1).forEach { it.delete() }
        val before = contents()
        assertEquals(SplitArchives.Result.Incomplete, SplitArchives.join(parts[0], plenty))
        assertNothingChanged(before)
    }

    @Test
    fun fullStorageChangesNothing() {
        val parts = split("a.zip", zipBytes())
        val before = contents()
        val result = SplitArchives.join(parts[0], { 1_000L })
        assertTrue(result is SplitArchives.Result.NotEnoughSpace)
        assertEquals(1_000L, (result as SplitArchives.Result.NotEnoughSpace).freeBytes)
        assertNothingChanged(before)
    }

    @Test
    fun anExistingArchiveIsNeverReplaced() {
        File(folder, "a.zip").writeText("mine")
        File(folder, "a (1).zip").writeText("mine too")
        val bytes = zipBytes()
        val parts = split("a.zip", bytes)
        assertEquals(
            SplitArchives.Result.Ready(File(folder, "a (2).zip"), joined = true),
            SplitArchives.join(parts[0], plenty)
        )
        assertEquals("mine", File(folder, "a.zip").readText())
        assertEquals("mine too", File(folder, "a (1).zip").readText())
        assertArrayEquals(bytes, File(folder, "a (2).zip").readBytes())
    }

    @Test
    fun stoppingAtAnyMomentKeepsEveryPart() {
        val parts = split("a.tar.gz", tarGzBytes())
        val before = contents()
        var stopAt = 0
        while (true) {
            var calls = 0
            try {
                SplitArchives.join(parts[0], plenty, checkActive = {
                    if (calls++ == stopAt) throw IllegalStateException("stopped")
                })
                break
            } catch (_: IllegalStateException) {
                assertNothingChanged(before)
                stopAt++
            }
        }
        assertTrue("stopped $stopAt times", stopAt > 10)
        assertEquals(setOf("a.tar.gz"), folder.list()!!.toSet())
    }

    @Test
    fun aPartThatChangesWhileJoiningStopsIt() {
        val parts = split("a.zip", zipBytes())
        var calls = 0
        val result = SplitArchives.join(parts[0], plenty, checkActive = {
            if (++calls == 3) parts[4].appendBytes(ByteArray(10))
        })
        assertTrue("$result", result is SplitArchives.Result.Failed)
        assertTrue(parts.all { it.exists() })
        assertEquals(5, folder.list()!!.size)
    }

    @Test
    fun aLeftoverFromAnInterruptedJoinIsReplaced() {
        val bytes = zipBytes()
        val parts = split("a.zip", bytes)
        File(folder, ".a.zip.joining").writeBytes(ByteArray(5_000_000))
        SplitArchives.join(parts[0], plenty)
        assertEquals(setOf("a.zip"), folder.list()!!.toSet())
        assertArrayEquals(bytes, File(folder, "a.zip").readBytes())
    }

    @Test
    fun otherNumberedFilesAreLeftAlone() {
        val notes = File(folder, "notes.123").apply { writeText("not an archive") }
        val film = File(folder, "film.mkv.001").apply { writeText("a film") }
        File(folder, "film.mkv.002").writeText("more film")
        val before = contents()
        listOf(notes, film).forEach {
            assertEquals(SplitArchives.Result.Ready(it, joined = false), SplitArchives.join(it, plenty))
        }
        assertNothingChanged(before)
    }

    @Test
    fun aSetWithoutAnExtensionIsNamedByItsContent() {
        split("backup", sevenZBytes())
        SplitArchives.join(File(folder, "backup.001"), plenty)
        assertEquals(setOf("backup.7z"), folder.list()!!.toSet())
    }

    @Test
    fun aSinglePartThatIsWholeOnlyGetsItsName() {
        val bytes = zipBytes()
        val only = split("a.zip", bytes, count = 1).single()
        val result = SplitArchives.join(only, { 0L })
        assertEquals(SplitArchives.Result.Ready(File(folder, "a.zip"), joined = false), result)
        assertArrayEquals(bytes, File(folder, "a.zip").readBytes())
    }

    @Test
    fun aLonePartIsToldApartFromAWholeArchive() {
        fun isWhole(file: File) = file.inputStream().use { SplitArchives.isWholeArchive(it.channel, file.name) }
        assertFalse(isWhole(split("a.zip", zipBytes())[0]))
        assertFalse(isWhole(split("b.7z", sevenZBytes())[0]))
        assertTrue(isWhole(split("c.zip", zipBytes(), count = 1)[0]))
        assertTrue(isWhole(split("d.7z", sevenZBytes(), count = 1)[0]))
        assertTrue(SplitArchives.looksLikePart("a.zip.002"))
        assertFalse(SplitArchives.looksLikePart("notes.123"))
        assertFalse(SplitArchives.looksLikePart("a.zip"))
    }

    /** Large ZIPs keep their file list position in a second record. */
    @Test
    fun zip64ArchivesAreRecognized() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            repeat(66_000) { zip.putNextEntry(ZipEntry("$it")); zip.closeEntry() }
        }
        val bytes = out.toByteArray()
        val parts = split("many.zip", bytes)
        val last = parts.last().readBytes()
        parts.last().delete()
        assertEquals(SplitArchives.Result.Incomplete, SplitArchives.join(parts[0], plenty))
        parts.last().writeBytes(last)
        assertEquals(SplitArchives.Result.Ready(File(folder, "many.zip"), joined = true), SplitArchives.join(parts[0], plenty))
        assertArrayEquals(bytes, File(folder, "many.zip").readBytes())
    }
}

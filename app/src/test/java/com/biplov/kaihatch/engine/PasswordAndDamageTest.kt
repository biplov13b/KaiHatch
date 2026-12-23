package com.biplov.kaihatch.engine

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.biplov.kaihatch.data.ResumeJournalManager
import com.biplov.kaihatch.data.keptDamagedFilesText
import com.biplov.kaihatch.data.problemText
import com.biplov.kaihatch.model.ArchiveFormat
import com.biplov.kaihatch.model.CompressionSettings
import com.biplov.kaihatch.model.CompressionStatus
import com.biplov.kaihatch.model.ExtractionProgress
import com.biplov.kaihatch.model.ExtractionStatus
import com.biplov.kaihatch.model.UnpackProblem
import com.biplov.kaihatch.ui.resolveRecoveryCardState
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** A wrong password must never change the archive, and one damaged file must not cost the others. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PasswordAndDamageTest {

    private lateinit var context: Context
    private lateinit var workDir: File
    private lateinit var outputDir: File
    private val contents = linkedMapOf(
        "a_first.bin" to random(1L, 300_000),
        "b_broken.bin" to random(2L, 300_000),
        "c_notes.txt" to "hello ".repeat(5000).toByteArray(),
        "d_last.bin" to random(3L, 300_000)
    )

    private fun random(seed: Long, size: Int) = ByteArray(size).also { Random(seed).nextBytes(it) }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        workDir = File(context.cacheDir, "password_tests_${System.nanoTime()}").apply { mkdirs() }
        outputDir = File(workDir, "out")
    }

    @After
    fun tearDown() {
        File(context.filesDir, "journals").deleteRecursively()
        workDir.deleteRecursively()
    }

    private fun unpack(archive: File, inPlace: Boolean, password: String? = null): ExtractionProgress = runBlocking {
        KaiHatchEngine.extractArchive(
            archiveFile = archive,
            targetDir = outputDir,
            isHatchMode = inPlace,
            password = password,
            context = context
        ).toList().last()
    }

    private fun protectedZip(files: Map<String, ByteArray> = contents): File = runBlocking {
        val source = File(workDir, "source").apply { mkdirs() }
        val archive = File(workDir, "protected.zip")
        val packed = HatchCompressEngine.compressFiles(
            itemsToCompress = files.map { (name, bytes) -> File(source, name).apply { writeBytes(bytes) } },
            targetArchiveFile = archive,
            settings = CompressionSettings(archiveName = archive.name, format = ArchiveFormat.ZIP, password = "right")
        ).toList().last()
        assertEquals(packed.errorMessage, CompressionStatus.COMPLETED, packed.status)
        archive
    }

    private fun assertUntouched(archive: File, before: ByteArray, result: ExtractionProgress, problem: UnpackProblem) {
        assertEquals(ExtractionStatus.ERROR, result.status)
        assertEquals(result.errorMessage, problem, result.problem)
        assertArrayEquals("The archive changed", before, archive.readBytes())
        assertTrue(result.isArchiveUnchanged)
        assertTrue(ResumeJournalManager.loadPendingStates(context).none { it.archivePath == archive.absolutePath })
        assertFalse("An empty folder was left behind", outputDir.exists())
    }

    @Test
    fun aWrongPasswordChangesNothing() {
        val archive = protectedZip()
        val before = archive.readBytes()
        for (inPlace in listOf(true, false)) {
            assertUntouched(archive, before, unpack(archive, inPlace, "wrong"), UnpackProblem.WRONG_PASSWORD)
        }
        val last = unpack(archive, inPlace = true, password = "right")
        assertEquals(last.errorMessage, ExtractionStatus.COMPLETED, last.status)
        contents.forEach { (name, bytes) -> assertArrayEquals(name, bytes, File(outputDir, name).readBytes()) }
    }

    /** With one file, one in 256 wrong passwords gets past the short check. */
    @Test
    fun noWrongPasswordSlipsThroughWithASingleFile() {
        val archive = protectedZip(mapOf("only.txt" to "hello ".repeat(200).toByteArray()))
        val before = archive.readBytes()
        repeat(1000) { attempt ->
            val result = unpack(archive, inPlace = true, password = "wrong$attempt")
            assertUntouched(archive, before, result, UnpackProblem.WRONG_PASSWORD)
        }
    }

    @Test
    fun aMissingPasswordChangesNothing() {
        val archive = protectedZip()
        assertUntouched(archive, archive.readBytes(), unpack(archive, true), UnpackProblem.PASSWORD_NEEDED)
    }

    @Test
    fun aesIsReportedAsUnsupported() {
        val archive = protectedZip()
        val bytes = archive.readBytes()
        patchHeaders(bytes, "a_first.bin") { buffer, header, central ->
            buffer.putShort(header + if (central) 10 else 8, 99)
        }
        archive.writeBytes(bytes)
        assertUntouched(archive, bytes, unpack(archive, true, "right"), UnpackProblem.UNSUPPORTED_ENCRYPTION)
    }

    /** `zip -e` and similar tools check the password against the file time instead of the CRC32. */
    @Test
    fun theRightPasswordWorksWhenTheZipChecksTheFileTime() {
        val name = "only.txt"
        val text = "hello ".repeat(200).toByteArray()
        val archive = protectedZip(mapOf(name to text))
        val bytes = archive.readBytes()
        var start = 0
        var size = 0
        patchHeaders(bytes, name) { buffer, header, central ->
            val flags = header + if (central) 8 else 6
            buffer.putShort(flags, (buffer.getShort(flags).toInt() or 0x08).toShort())
            buffer.putShort(header + if (central) 12 else 10, 0x5A00)
            if (central) {
                size = buffer.getInt(header + 20)
            } else {
                start = header + 30 + buffer.getShort(header + 26) + buffer.getShort(header + 28)
            }
        }
        // Lock the data again with the time in the check byte
        val data = bytes.copyOfRange(start, start + size)
        ZipCryptoCipher("right").decryptBytesInPlace(data, 0, size)
        data[11] = 0x5A
        ZipCryptoCipher("right").encryptBytesInPlace(data, 0, size)
        data.copyInto(bytes, start)
        archive.writeBytes(bytes)

        assertUntouched(archive, bytes, unpack(archive, true, "wrong"), UnpackProblem.WRONG_PASSWORD)
        val last = unpack(archive, inPlace = true, password = "right")
        assertEquals(last.errorMessage, ExtractionStatus.COMPLETED, last.status)
        assertArrayEquals(text, File(outputDir, name).readBytes())
    }

    private fun patchHeaders(bytes: ByteArray, name: String, patch: (ByteBuffer, Int, Boolean) -> Unit) {
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val path = name.toByteArray()
        var found = 0
        for (at in 0..bytes.size - 46) {
            val central = buffer.getInt(at) == 0x02014b50
            if (!central && buffer.getInt(at) != 0x04034b50) continue
            val nameAt = at + if (central) 46 else 30
            if (nameAt + path.size > bytes.size) continue
            if (!bytes.copyOfRange(nameAt, nameAt + path.size).contentEquals(path)) continue
            patch(buffer, at, central)
            found++
        }
        assertEquals(2, found)
    }

    private fun damagedZip(
        files: Map<String, ByteArray> = contents,
        storedPath: String? = null,
        damaged: Set<String> = setOf("b_broken.bin")
    ): File {
        val archive = File(workDir, "damaged.zip")
        ZipOutputStream(archive.outputStream()).use { zip ->
            files.forEach { (path, data) ->
                zip.putNextEntry(ZipEntry(path).apply {
                    if (path == storedPath) {
                        method = ZipEntry.STORED
                        size = data.size.toLong()
                        crc = CRC32().apply { update(data) }.value
                    }
                })
                zip.write(data)
                zip.closeEntry()
            }
        }
        return damage(archive, damaged)
    }

    private fun damage(archive: File, damaged: Set<String>): File {
        val bytes = archive.readBytes()
        for (broken in ZipParser.parseArchive(archive).filter { it.path in damaged }) {
            val middle = (broken.localHeaderOffset + 30 + broken.path.length + broken.compressedSize / 2).toInt()
            for (i in middle until minOf(middle + 64, bytes.size)) bytes[i] = (bytes[i].toInt() xor 0x55).toByte()
        }
        archive.writeBytes(bytes)
        return archive
    }

    private fun assertOnlyTheDamagedFileIsMissing() {
        contents.filterKeys { it != "b_broken.bin" }.forEach { (name, bytes) ->
            assertArrayEquals(name, bytes, File(outputDir, name).readBytes())
        }
        assertFalse(File(outputDir, "b_broken.bin").exists())
    }

    @Test
    fun standardSkipsADamagedFileAndUnpacksTheRest() {
        val archive = damagedZip()
        val before = archive.readBytes()
        val last = unpack(archive, inPlace = false)
        assertEquals(ExtractionStatus.ERROR, last.status)
        assertEquals(last.errorMessage, UnpackProblem.DAMAGED_FILES_SKIPPED, last.problem)
        assertEquals(listOf("b_broken.bin"), last.damagedFiles)
        assertEquals(3, last.completedFiles)
        assertOnlyTheDamagedFileIsMissing()
        assertArrayEquals(before, archive.readBytes())
        assertTrue(last.problemText(context, canRestore = false)!!.contains("b_broken.bin"))
    }

    private val kept = "b_broken.bin"
    private val largeStored = random(9L, 9_000_000)
    private val largeDeflated by lazy {
        val words = Random(5L)
        buildString { while (length < 14_000_000) append(words.nextInt(1_000_000)).append(' ') }.toByteArray()
    }

    /** A small file, a large stored one and a large packed one, damaged in the data or in the packing itself. */
    private fun damagedArchives(): Map<String, () -> File> = linkedMapOf(
        "small" to { damagedZip() },
        "small stored" to { damagedZip(storedPath = kept) },
        "large stored" to { damagedZip(contents + (kept to largeStored), storedPath = kept) },
        "large deflated" to { damagedZip(contents + (kept to largeDeflated)) }
    )

    private fun pending(archive: File) =
        ResumeJournalManager.loadPendingStates(context).filter { it.archivePath == archive.absolutePath }

    private fun assertKept(name: String, result: ExtractionProgress) {
        assertEquals("$name: ${result.errorMessage}", UnpackProblem.DAMAGED_FILES_KEPT, result.problem)
        assertEquals(name, listOf(kept), result.damagedFiles)
        if (result.status == ExtractionStatus.COMPLETED) assertFalse(name, result.isCrcValid)
        assertTrue(name, result.problemText(context, canRestore = false)!!.contains(kept))
        assertTrue(name, File(outputDir, kept).exists())
    }

    private fun assertOthersUnpacked(name: String) = contents.filterKeys { it != kept }.forEach { (path, bytes) ->
        assertArrayEquals("$name $path", bytes, File(outputDir, path).readBytes())
    }

    private fun startOver() {
        outputDir.deleteRecursively()
        File(context.filesDir, "journals").deleteRecursively()
        workDir.listFiles()?.forEach { it.deleteRecursively() }
    }

    @Test
    fun inPlaceKeepsADamagedFileAndUnpacksTheRest() {
        for ((name, create) in damagedArchives()) {
            val archive = create()
            val last = unpack(archive, inPlace = true)
            assertEquals("$name: ${last.errorMessage}", ExtractionStatus.COMPLETED, last.status)
            assertKept(name, last)
            assertOthersUnpacked(name)
            assertEquals(name, 4, last.completedFiles)
            assertFalse(name, archive.exists() && archive.length() > 0L)
            assertTrue(name, pending(archive).isEmpty())
            startOver()
        }
    }

    @Test
    fun aStoredDamagedFileKeepsAllItsData() {
        val archive = damagedZip(contents + (kept to largeStored), storedPath = kept)
        val inArchive = largeStored.copyOf()
        val entry = ZipParser.parseArchive(archive).single { it.path == kept }
        val at = (entry.localHeaderOffset + 30 + kept.length + entry.compressedSize / 2).toInt()
        val payload = (entry.localHeaderOffset + 30 + kept.length).toInt()
        for (i in at - payload until at - payload + 64) inArchive[i] = (inArchive[i].toInt() xor 0x55).toByte()
        unpack(archive, inPlace = true)
        assertArrayEquals(inArchive, File(outputDir, kept).readBytes())
    }

    /** The app can be closed at any moment. Every moment must end with the same files, by resuming or by restoring. */
    private fun closeEverywhere(create: () -> File, name: String, restore: Boolean) = runBlocking {
        val points = listOf(
            DestructivePoint.AFTER_CD_TRUNCATE,
            DestructivePoint.BEFORE_STORED_SLICE_TRUNCATE,
            DestructivePoint.AFTER_STORED_SLICE_TRUNCATE,
            DestructivePoint.BEFORE_TAILSWAP_PWRITE,
            DestructivePoint.AFTER_TAILSWAP_PREPARED_CKPT,
            DestructivePoint.AFTER_TAILSWAP_RELOCATED_CKPT_BEFORE_TRUNCATE,
            DestructivePoint.AFTER_TAILSWAP_TRUNCATE,
            DestructivePoint.AFTER_TAILSWAP_COMMITTED_CKPT,
            DestructivePoint.BEFORE_WINDOW_TRUNCATE,
            DestructivePoint.AFTER_WINDOW_TRUNCATE_BEFORE_JOURNAL,
            DestructivePoint.AFTER_JOURNAL_SAVE,
            DestructivePoint.AFTER_DAMAGED_COPY_SAVED
        )
        val packed = create().readBytes()
        var closed = 0
        for (point in points) for (occurrence in 1..4) {
            val label = "$name closed at $point #$occurrence"
            val archive = File(workDir, "damaged.zip").apply { writeBytes(packed) }
            val injector = RecordingFaultInjector(triggerPoint = point, triggerOnOccurrence = occurrence)
            KaiHatchEngine.faultInjector = injector
            val last = try {
                runCatching { unpack(archive, inPlace = true) }.getOrNull()
            } finally {
                KaiHatchEngine.faultInjector = TruncationFaultInjector.NoOp
            }
            val saved = pending(archive).singleOrNull()
            if (last?.status == ExtractionStatus.COMPLETED || saved == null) {
                startOver()
                break
            }
            closed++
            val canRestore = ResumeJournalManager.assessRestoreEligibility(saved, context) is
                ResumeJournalManager.RestoreEligibility.Restorable
            if (restore && canRestore) {
                val restored = KaiHatchEngine.restoreInterruptedZipArchive(context, saved).toList().last()
                assertFalse("$label: ${restored.errorMessage}", restored.status == ExtractionStatus.ERROR)
                val left = ZipParser.parseArchive(archive).map { it.path }
                contents.filterKeys { it != kept && it !in left }.forEach { (path, bytes) ->
                    assertArrayEquals("$label $path", bytes, File(outputDir, path).readBytes())
                }
                if (kept in left) {
                    // Still in the ZIP, so it must still be found damaged there
                    assertEquals(label, UnpackProblem.DAMAGED_FILES_SKIPPED, unpack(archive, inPlace = false).problem)
                } else {
                    assertKept(label, restored)
                    val rest = unpack(archive, inPlace = false)
                    assertEquals("$label: ${rest.errorMessage}", ExtractionStatus.COMPLETED, rest.status)
                }
            } else {
                val everythingWasDone = archive.length() == 0L
                val resumed = KaiHatchEngine.resumeInterruptedExtraction(context, saved).toList().last()
                if (everythingWasDone) {
                    // Closed after the last cut: there is nothing to resume, and every file is already saved
                    assertTrue(label, resumed.errorMessage.orEmpty().contains("already verified on disk"))
                    assertTrue(label, File(outputDir, kept).exists())
                    // The notice that stays on screen still says so, and which file is damaged
                    val card = resolveRecoveryCardState(
                        saved,
                        ResumeJournalManager.assessResumeEligibility(saved, context),
                        ResumeJournalManager.assessRestoreEligibility(saved, context)
                    )
                    assertTrue(label, card.isEverythingUnpacked)
                    val damaged = ResumeJournalManager.loadDamagedCopies(saved.stateFilePath).keys
                    assertTrue("$label $damaged", keptDamagedFilesText(context, damaged).orEmpty().contains(kept))
                    assertOthersUnpacked(label)
                    startOver()
                    continue
                }
                assertEquals("$label: ${resumed.errorMessage}", ExtractionStatus.COMPLETED, resumed.status)
                assertKept(label, resumed)
            }
            assertOthersUnpacked(label)
            startOver()
        }
        println("CLOSED $name restore=$restore: $closed moments")
        assertTrue(name, closed > 0)
    }

    @Test
    fun closingTheAppThenResumingSmall() = closeEverywhere(damagedArchives().getValue("small"), "small", false)

    @Test
    fun closingTheAppThenResumingLargeStored() =
        closeEverywhere(damagedArchives().getValue("large stored"), "large stored", false)

    @Test
    fun closingTheAppThenResumingLargeDeflated() =
        closeEverywhere(damagedArchives().getValue("large deflated"), "large deflated", false)

    @Test
    fun closingTheAppThenRestoringSmall() = closeEverywhere(damagedArchives().getValue("small"), "small", true)

    @Test
    fun closingTheAppThenRestoringLargeStored() =
        closeEverywhere(damagedArchives().getValue("large stored"), "large stored", true)

    @Test
    fun closingTheAppThenRestoringLargeDeflated() =
        closeEverywhere(damagedArchives().getValue("large deflated"), "large deflated", true)

    @Test
    fun stoppingAfterADamagedFileSavesTheRest() = runBlocking {
        val before = (1..4).associate { "0_big_$it.bin" to random(20L + it, 6_000_000) }
        for ((name, content) in mapOf("small" to contents.getValue(kept), "large" to largeStored)) {
            val archive = damagedZip(before + contents + (kept to content))
            val controller = ExtractionPauseController()
            val last = KaiHatchEngine.extractArchive(
                archiveFile = archive,
                targetDir = outputDir,
                isHatchMode = true,
                context = context,
                pauseController = controller
            ).onEach { if (!it.isCrcValid && it.status == ExtractionStatus.EXTRACTING) controller.cancel() }.toList().last()
            assertEquals("$name: ${last.errorMessage}", ExtractionStatus.CANCELLED, last.status)
            assertKept(name, last)
            assertTrue(name, pending(archive).isEmpty())
            val left = ZipParser.parseArchive(archive).map { it.path }
            assertTrue("$name $left", left.isNotEmpty() && kept !in left)
            val rest = unpack(archive, inPlace = false)
            assertEquals("$name: ${rest.errorMessage}", ExtractionStatus.COMPLETED, rest.status)
            (before + contents).filterKeys { it != kept }.forEach { (path, bytes) ->
                assertArrayEquals("$name $path", bytes, File(outputDir, path).readBytes())
            }
            startOver()
        }
    }

    @Test
    fun aDamagedFileBehindTheRightPasswordIsKept() {
        val archive = damage(protectedZip(), setOf(kept))
        val last = unpack(archive, inPlace = true, password = "right")
        assertEquals(last.errorMessage, ExtractionStatus.COMPLETED, last.status)
        assertKept("password", last)
        assertOthersUnpacked("password")
    }

    /** With one or two locked files the password isn't proven, so nothing may be given up. */
    @Test
    fun aDamagedFileBehindAnUnprovenPasswordLosesNothing() {
        val archive = damage(protectedZip(mapOf("a.bin" to random(1L, 300_000), kept to random(2L, 300_000))), setOf("a.bin", kept))
        val before = archive.readBytes()
        val last = unpack(archive, inPlace = true, password = "right")
        assertEquals(ExtractionStatus.ERROR, last.status)
        val payload = ZipParser.parseArchive(File(workDir, "copy.zip").apply { writeBytes(before) })
            .maxOf { it.localHeaderOffset + 30 + it.path.length + it.compressedSize }.toInt()
        assertArrayEquals(before.copyOf(payload), archive.readBytes().copyOf(payload))
    }

    @Test
    fun everyFileCanBeDamaged() {
        val archive = damagedZip(damaged = contents.keys)
        val last = unpack(archive, inPlace = true)
        assertEquals(last.errorMessage, ExtractionStatus.COMPLETED, last.status)
        assertEquals(contents.keys, last.damagedFiles.toSet())
        assertEquals(4, last.damagedFiles.size)
    }

    @Test
    fun aHealthyArchiveReportsNoDamage() {
        val archive = damagedZip(contents + (kept to largeDeflated), damaged = emptySet())
        val last = unpack(archive, inPlace = true)
        assertEquals(last.errorMessage, ExtractionStatus.COMPLETED, last.status)
        assertEquals(null, last.problem)
        assertTrue(last.isCrcValid)
        assertArrayEquals(largeDeflated, File(outputDir, kept).readBytes())
    }

    /** An unknown compression method can't be read, but its data is fine, so it must stay in the archive. */
    @Test
    fun anUnknownCompressionMethodStopsWithoutLosingTheFile() {
        val archive = damagedZip()
        val bytes = archive.readBytes()
        patchHeaders(bytes, kept) { buffer, header, central -> buffer.putShort(header + if (central) 10 else 8, 12) }
        archive.writeBytes(bytes)
        val last = unpack(archive, inPlace = true)
        assertEquals(ExtractionStatus.ERROR, last.status)
        val saved = pending(archive).single()
        val restored = KaiHatchEngine.restoreInterruptedZipArchive(context, saved).let { runBlocking { it.toList().last() } }
        assertFalse(restored.errorMessage, restored.status == ExtractionStatus.ERROR)
        assertTrue(ZipParser.parseArchive(archive).any { it.path == kept })
    }
}

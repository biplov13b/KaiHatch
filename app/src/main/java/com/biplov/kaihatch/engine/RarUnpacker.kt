package com.biplov.kaihatch.engine

import android.content.Context
import android.net.Uri
import com.biplov.kaihatch.data.StorageHelper
import com.biplov.kaihatch.data.TargetOutput
import com.biplov.kaihatch.model.ArchiveOpenFailure
import com.biplov.kaihatch.model.ExtractionProgress
import com.biplov.kaihatch.model.ExtractionStatus
import com.biplov.kaihatch.model.UnpackProblem
import com.biplov.kaihatch.model.ZipEntryInfo
import java.io.File
import java.io.OutputStream
import java.nio.channels.FileChannel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.ContinuationInterceptor
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runBlocking

/** Unpacks one RAR archive and reports progress the same way as the other formats. */
internal class RarUnpacker(
    private val channel: FileChannel,
    private val archiveName: String,
    /** What to unpack. Everything, when the names were still locked. */
    private val wanted: List<ZipEntryInfo>,
    private val targetDir: File,
    private val isHatchMode: Boolean,
    private val isZeroCopySaf: Boolean,
    private val originalSize: Long,
    private val password: String?,
    private val context: Context?,
    private val targetTreeUri: Uri?,
    private val targetFolderDocUri: Uri?,
    private val pause: ExtractionPauseController?
) {
    private val startTime = System.currentTimeMillis()
    private val isDirectTarget = StorageHelper.isDirectPosixDestination(context, targetDir, targetTreeUri)
    private val displayDir = if (context != null && targetTreeUri != null) {
        StorageHelper.getGrantedFolderInfo(context)?.let { "${it.displayName}/${targetDir.name}" }
    } else {
        null
    } ?: targetDir.absolutePath

    private val logLines = ArrayDeque<String>()

    @Volatile
    private var logs: List<String> = emptyList()
    private val renames = RenameNotes()
    private val damaged = ArrayList<String>()

    @Volatile
    private var totalCount = wanted.size
    private var totalFolders = wanted.count { it.isDirectory }
    private var totalBytes = 0L
    private var doneCount = 0
    private var doneFolders = 0
    private var bytesDone = 0L
    private var fileName = ""
    private var fileBytes = 0L
    private var fileTotal = 0L

    private var speed = 0L
    private var speedSince = startTime
    private var speedBytes = 0L
    private var lastReport = 0L

    private var openOutput: TargetOutput? = null
    private var openStream: OutputStream? = null

    /** False while a broken file could also mean that the password is wrong. */
    private var isPasswordRight = false

    suspend fun run(scope: ProducerScope<ExtractionProgress>, onReadyToComplete: ((ExtractionProgress) -> Unit)?) {
        val checkStop = stopCheck(scope.coroutineContext)
        try {
            pause?.setActiveWorkerCount(1)
            pause?.bindCallbacks(
                onPauseRequested = { scope.trySend(progress(ExtractionStatus.PAUSING, 0L)) },
                onPauseAcknowledged = {
                    speed = 0L
                    log("PAUSED: RAR unpacking waits at a safe point")
                    scope.trySend(progress(ExtractionStatus.PAUSED, 0L))
                },
                onResumed = {
                    speedSince = System.currentTimeMillis()
                    speedBytes = 0L
                    log("RESUMED: RAR unpacking goes on")
                    scope.trySend(progress(ExtractionStatus.EXTRACTING, 0L))
                }
            )
            log("RAR ENGINE: opening $archiveName (${StorageHelper.formatBytes(originalSize)})")
            val result = unpack(scope, checkStop)
            if (result.status == ExtractionStatus.COMPLETED && onReadyToComplete != null) {
                onReadyToComplete(result)
            } else {
                scope.send(result)
            }
        } catch (_: CooperativeStopException) {
            discardOpenOutput()
            log("STOPPED: RAR unpacking stopped at a safe point")
            scope.send(
                progress(ExtractionStatus.CANCELLED, 0L)
                    .copy(currentFileName = "Stopped at safe boundary", isPauseSupported = false)
            )
        } catch (e: CancellationException) {
            discardOpenOutput()
            throw e
        } catch (t: Throwable) {
            discardOpenOutput()
            CommonsCompressBufferStrategy.onLowMemoryCleanup()
            scope.send(failure(t))
        } finally {
            pause?.onPauseRequested = null
            pause?.onPauseAcknowledged = null
            pause?.onResumed = null
        }
    }

    private fun unpack(scope: ProducerScope<ExtractionProgress>, checkStop: () -> Unit): ExtractionProgress {
        if (isHatchMode) throw RarUnsupportedException("This RAR can only be unpacked with Standard. It hasn't been changed.")
        if (isDirectTarget) targetDir.mkdirs()

        val archive = RarArchive.open(channel, password, checkStop)
        val listing = archive.listing
        val work = workFrom(archive)
        if (work.isEmpty()) throw RarUnsupportedException("There is nothing to unpack in this RAR")
        totalCount = work.size
        totalFolders = work.count { it.info.isDirectory }
        totalBytes = work.sumOf { it.info.uncompressedSize }
        log(
            "RAR${if (listing.isRar5) "5" else "4"}: ${work.size} entries, ${StorageHelper.formatBytes(totalBytes)} unpacked" +
                (if (listing.isSolid) ", solid" else "") + (if (work.any { it.info.isEncrypted }) ", encrypted" else "")
        )
        archive.files.filter { it.link == RarLink.SYMBOLIC }.take(MAX_LINK_LINES).forEach {
            log("SKIPPED LINK: \"${it.path}\" only points to \"${it.linkTarget.orEmpty()}\"")
        }
        archive.requireMemoryFor(work.map { it.file })
        checkPassword(archive, work)

        val originals = work.mapNotNullTo(HashSet()) { archive.originalOf(it.file)?.index }
        val unpackedOriginals = HashMap<Int, File>()
        for (entry in work) {
            checkStop()
            entry.info.originalPath?.let { renames.add(it, entry.info.path).forEach(::log) }
            if (entry.info.isDirectory) {
                createFolder(entry.info.path)
                doneFolders++
                doneCount++
                continue
            }
            try {
                val file = unpackFile(scope, archive, entry, unpackedOriginals)
                if (file != null && entry.file.index in originals) unpackedOriginals[entry.file.index] = file
                doneCount++
            } catch (e: RarDamagedException) {
                discardOpenOutput()
                if (mayBeWrongPassword(entry)) throw RarPasswordException(isWrong = true)
                damaged.add(entry.info.name)
                log("DAMAGED: ${entry.info.path} was skipped. ${e.message}")
            }
            scope.trySend(progress(if (pause?.isPausing == true) ExtractionStatus.PAUSING else ExtractionStatus.EXTRACTING))
        }

        if (damaged.isNotEmpty()) {
            log("RAR INCOMPLETE: ${damaged.size} damaged files were skipped")
            return progress(ExtractionStatus.ERROR, 0L).copy(
                isCrcValid = false,
                errorMessage = "${damaged.size} files are damaged in the archive and were skipped",
                problem = UnpackProblem.DAMAGED_FILES_SKIPPED
            )
        }
        log("RAR COMPLETE: ${doneCount - doneFolders} files, ${StorageHelper.formatBytes(bytesDone)}")
        return progress(ExtractionStatus.COMPLETED, 0L).copy(
            currentFileName = "Complete",
            currentFileBytesProcessed = 0L,
            currentFileTotalBytes = 0L,
            hasRenamedFiles = !renames.isEmpty
        )
    }

    private fun workFrom(archive: RarArchive): List<RarEntry> {
        val all = RarEntries.of(archive.files)
        if (wanted.any { it.compressionMethod == RarEntries.METHOD_LOCKED_LIST }) return all
        val paths = wanted.mapTo(HashSet()) { it.path }
        val work = all.filter { it.info.path in paths }
        if (work.size != paths.size) throw RarUnsupportedException("The RAR has changed since it was opened. Open it again.")
        return work
    }

    /** Returns the unpacked file when it can be read directly. */
    private fun unpackFile(
        scope: ProducerScope<ExtractionProgress>,
        archive: RarArchive,
        entry: RarEntry,
        unpackedOriginals: Map<Int, File>
    ): File? {
        val content = RarEntries.contentOf(archive, entry.file)
        fileName = entry.info.name
        fileBytes = 0L
        fileTotal = content.size.coerceAtLeast(0L)
        log("Unpacking: $fileName (${StorageHelper.formatBytes(fileTotal)})")

        val target = StorageHelper.openTargetOutput(
            context = context,
            targetDir = targetDir,
            targetTreeUri = targetTreeUri,
            targetFolderDocUri = targetFolderDocUri,
            relativePath = entry.info.path,
            expectedBytes = fileTotal
        )
        openOutput = target
        val stream = CommonsCompressBufferStrategy.wrapBufferedOutput(target.outputStream, fileTotal)
        openStream = stream
        val counted = CountedOutput(scope, stream)
        val copy = unpackedOriginals[content.index].takeIf { content !== entry.file }
        val isProven = if (copy != null) {
            copy.inputStream().use { it.copyTo(counted, COPY_BUFFER) }
            true
        } else {
            archive.unpack(content, counted)
        }
        stream.flush()
        target.closeStrict()
        openStream = null
        openOutput = null
        if (!isProven) log("NOT CHECKED: the archive has no checksum for $fileName")
        if (content.encryption != null && isProven) isPasswordRight = true
        return target.localFile
    }

    /** Old archives can't tell a wrong password from damage, so this tries it on a few small files first. */
    private fun checkPassword(archive: RarArchive, work: List<RarEntry>) {
        val locked = work.map { it.file }.filter { it.encryption != null }
        if (locked.isEmpty()) return
        if (password.isNullOrEmpty()) throw RarPasswordException(isWrong = false)
        if (archive.canProvePassword()) {
            isPasswordRight = true
            return
        }
        if (archive.listing.isSolid) return
        val samples = locked.filter { it.hasChecksum && it.size in 1..MAX_SAMPLE_BYTES }.sortedBy { it.packedSize }.take(3)
        if (samples.isEmpty()) return
        isPasswordRight = samples.any { sample ->
            try {
                archive.unpack(sample, NoOutput)
            } catch (_: RarDamagedException) {
                false
            } catch (_: RarMemoryException) {
                false
            }
        }
        if (!isPasswordRight) throw RarPasswordException(isWrong = true)
    }

    private fun mayBeWrongPassword(entry: RarEntry) = entry.file.encryption != null && !isPasswordRight

    private fun createFolder(path: String) {
        if (isDirectTarget) {
            File(targetDir, path).mkdirs()
        } else if (context != null && targetTreeUri != null) {
            StorageHelper.ensureSafDirectoryPath(
                context = context,
                treeUri = targetTreeUri,
                targetFolderDocUri = targetFolderDocUri,
                fallbackSubfolderName = targetDir.name,
                relativeDirPath = path
            )
        }
    }

    private fun discardOpenOutput() {
        openStream = null
        val output = openOutput ?: return
        openOutput = null
        output.close()
        KaiHatchEngine.quarantineOutputFile(output.localFile, context, output.documentUri)
    }

    /** Waits here while paused and throws when stopped. The decoder can't suspend, so its thread waits. */
    private fun stopCheck(context: CoroutineContext): () -> Unit = {
        context.ensureActive()
        if (pause != null && (pause.state.value != ExtractionPauseController.PauseState.RUNNING || pause.onBeforeCheckpoint != null)) {
            runBlocking(context.minusKey(ContinuationInterceptor)) {
                pause.checkpoint(flushBeforePause = { openStream?.flush() })
            }
        }
    }

    private inner class CountedOutput(
        private val scope: ProducerScope<ExtractionProgress>,
        private val out: OutputStream
    ) : OutputStream() {
        override fun write(value: Int) = write(byteArrayOf(value.toByte()), 0, 1)

        override fun write(data: ByteArray, offset: Int, length: Int) {
            out.write(data, offset, length)
            fileBytes += length
            bytesDone += length
            speedBytes += length
            val now = System.currentTimeMillis()
            if (now - speedSince >= 300L) {
                speed = speedBytes * 1000L / (now - speedSince)
                speedBytes = 0L
                speedSince = now
            }
            if (now - lastReport >= 160L) {
                lastReport = now
                val isPausing = pause?.isPausing == true
                scope.trySend(
                    progress(if (isPausing) ExtractionStatus.PAUSING else ExtractionStatus.EXTRACTING, if (isPausing) 0L else speed)
                )
            }
        }
    }

    private object NoOutput : OutputStream() {
        override fun write(value: Int) = Unit
        override fun write(data: ByteArray, offset: Int, length: Int) = Unit
    }

    @Synchronized
    private fun log(message: String) {
        val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        logLines.addLast("[$time] $message")
        if (logLines.size > 100) logLines.removeFirst()
        logs = logLines.toList()
    }

    private fun failure(cause: Throwable): ExtractionProgress {
        val reason = cause.localizedMessage ?: cause.javaClass.simpleName
        log("RAR ERROR [${cause.javaClass.simpleName}]: $reason")
        return progress(ExtractionStatus.ERROR, 0L).copy(
            isCrcValid = false,
            errorMessage = if (cause is RarUnsupportedException) reason else "Extraction error: $reason",
            problem = when (cause) {
                is RarPasswordException -> if (cause.isWrong) UnpackProblem.WRONG_PASSWORD else UnpackProblem.PASSWORD_NEEDED
                is RarMemoryException, is OutOfMemoryError -> UnpackProblem.NOT_ENOUGH_MEMORY
                else -> null
            },
            openFailure = when (cause) {
                is RarMultiPartException -> ArchiveOpenFailure.MULTI_PART_RAR
                is RarDamagedException -> ArchiveOpenFailure.DAMAGED
                else -> null
            }
        )
    }

    private fun progress(status: ExtractionStatus, speedNow: Long = speed): ExtractionProgress {
        val now = System.currentTimeMillis()
        return ExtractionProgress(
            archiveName = archiveName,
            isHatchMode = isHatchMode,
            isZeroCopySaf = isZeroCopySaf,
            isZip64 = originalSize >= 0xFFFFFFFFL,
            status = status,
            totalEntries = totalCount,
            totalFolders = totalFolders,
            completedEntries = doneCount,
            completedFolders = doneFolders,
            currentFileName = fileName,
            currentFileBytesProcessed = fileBytes,
            currentFileTotalBytes = fileTotal,
            totalUncompressedBytes = totalBytes,
            isCrcValid = damaged.isEmpty(),
            damagedFiles = damaged.toList(),
            originalArchiveBytes = originalSize,
            currentArchiveBytesOnDisk = originalSize,
            bytesExtracted = bytesDone,
            bytesPerSecond = speedNow,
            journalLogs = logs,
            outputDirectory = displayDir,
            startTime = startTime,
            elapsedTimeMs = (now - startTime - (pause?.totalPausedDurationMs(now) ?: 0L)).coerceAtLeast(0L),
            isPauseSupported = pause?.isPauseSupported ?: true
        )
    }

    private companion object {
        const val MAX_LINK_LINES = 20
        const val MAX_SAMPLE_BYTES = 16L * 1024 * 1024
        const val COPY_BUFFER = 256 * 1024
    }
}

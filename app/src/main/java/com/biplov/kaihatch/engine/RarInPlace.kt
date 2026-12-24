package com.biplov.kaihatch.engine

import com.biplov.kaihatch.data.ResumeJournalManager
import com.biplov.kaihatch.model.ResumeJournalState
import com.biplov.kaihatch.model.ZipEntryInfo
import java.io.FileDescriptor
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/** Everything a journal needs to know about where a job reads from and writes to. */
internal class RarJob(
    val archiveName: String,
    val archivePath: String,
    val sourceUri: String?,
    val stateFilePath: String,
    val targetDirPath: String,
    val targetTreeUri: String?,
    val targetFolderDocUri: String?,
    val originalSize: Long,
    val password: String?
)

/**
 * Shortens a RAR archive from its end while its files are unpacked from last to first.
 *
 * Nothing is cut off before the journal on the storage says that it is safely unpacked. The archive
 * always ends exactly where a file starts, so what is left of it stays readable.
 */
internal class RarInPlace private constructor(
    private val channel: FileChannel,
    private val fd: FileDescriptor?,
    private val job: RarJob,
    val archive: RarArchive,
    /** All files and folders the archive had at first. */
    val index: List<ZipEntryInfo>,
    completedBefore: Set<String>,
    checksumsBefore: Map<String, Long>,
    private var hasJournal: Boolean
) {
    private val completed = LinkedHashSet(completedBefore)
    private val checksums = HashMap(checksumsBefore)
    private var hasUncommitted = false

    /** Size of the archive now. */
    var length = channel.size()
        private set

    /** What is still to do, from the end of the archive to its start. */
    val work: List<RarEntry> = RarEntries.of(archive.files)
        .filter { it.info.path !in completed }
        .sortedByDescending { it.info.localHeaderOffset }

    fun markUnpacked(entry: ZipEntryInfo, crc32: Long?) {
        completed += entry.path
        if (crc32 != null) checksums[entry.path] = crc32
        hasUncommitted = true
    }

    /** Records the unpacked files, then removes them from the archive. They must be synced already. */
    fun commit() {
        if (!hasUncommitted) return
        val remaining = index.filter { it.path !in completed }
        val lastOffset = remaining.filter { !it.isDirectory }.maxOfOrNull { it.localHeaderOffset }
        // Cut where the first of the unpacked files at the end starts
        val newLength = if (lastOffset == null) {
            0L
        } else {
            index.filter { !it.isDirectory && it.localHeaderOffset > lastOffset }.minOfOrNull { it.localHeaderOffset } ?: length
        }
        save(remaining, newLength)
        hasUncommitted = false
        KaiHatchEngine.faultInjector.onPoint(DestructivePoint.AFTER_JOURNAL_SAVE, length, job.archiveName)
        shortenTo(newLength)
    }

    /** Records that everything is unpacked and empties the archive. */
    fun finish() {
        check(index.all { it.path in completed }) { "Some files weren't unpacked" }
        hasUncommitted = true
        commit()
    }

    private fun save(remaining: List<ZipEntryInfo>, newLength: Long) {
        if (!hasJournal) {
            // A journal of an earlier archive with the same name must not mix with this one
            ResumeJournalManager.deleteState(job.stateFilePath)
            if (!ResumeJournalManager.saveInitialIndex(job.stateFilePath, index)) throw IOException("The recovery data can't be saved")
        }
        val isSaved = ResumeJournalManager.saveState(
            ResumeJournalState(
                stateFilePath = job.stateFilePath,
                archivePath = job.archivePath,
                sourceUriString = job.sourceUri,
                archiveName = job.archiveName,
                targetDirPath = job.targetDirPath,
                originalArchiveBytes = job.originalSize,
                currentArchiveBytes = newLength,
                bytesReclaimedSoFar = (job.originalSize - newLength).coerceAtLeast(0L),
                totalEntries = index.size,
                completedPaths = completed.toSet(),
                remainingEntries = remaining,
                password = job.password,
                verifiedEntryCrcs = checksums.toMap(),
                targetTreeUriString = job.targetTreeUri,
                targetFolderDocUriString = job.targetFolderDocUri
            )
        )
        if (!isSaved) throw IOException("The recovery data can't be saved")
        hasJournal = true
    }

    private fun shortenTo(newLength: Long) {
        if (newLength >= length) return
        val isLast = newLength == 0L
        val injector = KaiHatchEngine.faultInjector
        val before = if (isLast) DestructivePoint.BEFORE_FINAL_ZERO_TRUNCATE else DestructivePoint.BEFORE_WINDOW_TRUNCATE
        injector.onPoint(before, length, job.archiveName)
        if (!KaiHatchEngine.truncateDescriptor(channel, fd, newLength) || channel.size() != newLength) {
            throw IOException("The archive can't be shortened")
        }
        injector.onPhysicalTruncate(before, length, newLength)
        length = newLength
        injector.onPoint(DestructivePoint.AFTER_RAR_TRUNCATE, length, job.archiveName)
        if (!KaiHatchEngine.checkSourceSyncForFinalization(channel, fd, job.archiveName)) {
            throw IOException("The shortened archive can't be saved safely")
        }
    }

    /**
     * Makes what is left a complete archive again, so it can be opened without this app's journal.
     * Returns false if nothing had been removed from it.
     */
    fun close(): Boolean {
        commit()
        if (!hasJournal) return false
        val end = archive.endMarker()
        if (length < job.originalSize) {
            val written = ZipInPlaceRestoreEngine.writeBufferFullyAt(channel, fd, ByteBuffer.wrap(end), length)
            KaiHatchEngine.faultInjector.onPoint(DestructivePoint.AFTER_RAR_END_WRITTEN, length + written, job.archiveName)
            if (written != end.size || !KaiHatchEngine.checkSourceSyncForFinalization(channel, fd, job.archiveName)) {
                throw IOException("The rest of the archive can't be finished")
            }
        }
        val left = RarArchive.open(channel, job.password)
        if (!left.listing.hasEndMarker || !matches(left, index.filter { it.path !in completed })) {
            throw IOException("The rest of the archive can't be read back")
        }
        length = channel.size()
        ResumeJournalManager.deleteState(job.stateFilePath)
        return length < job.originalSize
    }

    private fun matches(left: RarArchive, remaining: List<ZipEntryInfo>) = matches(left, index, remaining)

    companion object {
        /** Starts with an untouched archive. */
        fun start(channel: FileChannel, fd: FileDescriptor?, job: RarJob, checkStop: () -> Unit): RarInPlace {
            val archive = RarArchive.open(channel, job.password, checkStop)
            if (!RarEntries.canUnpackInPlace(archive)) {
                throw RarUnsupportedException("This RAR can only be unpacked with Standard. It hasn't been changed.")
            }
            val index = RarEntries.of(archive.files).map { it.info }.sortedByDescending { it.localHeaderOffset }
            return RarInPlace(channel, fd, job, archive, index, emptySet(), emptyMap(), hasJournal = false)
        }

        /**
         * Goes on after an interruption. [completed] must have been compared with the unpacked files.
         * The archive is only touched once every file in it matches the journal.
         */
        fun resume(
            channel: FileChannel,
            fd: FileDescriptor?,
            job: RarJob,
            completed: Set<String>,
            checksums: Map<String, Long>,
            checkStop: () -> Unit
        ): RarInPlace {
            val index = ResumeJournalManager.loadInitialIndex(job.stateFilePath)
                ?: throw RarUnsupportedException("The list of files is missing from the recovery data")
            val files = index.filter { !it.isDirectory }
            val remaining = files.filter { it.path !in completed }
            val lastOffset = remaining.maxOfOrNull { it.localHeaderOffset } ?: -1L
            // Behind this point is only what was unpacked, or a half-written end
            val cut = files.filter { it.localHeaderOffset > lastOffset }.minOfOrNull { it.localHeaderOffset } ?: Long.MAX_VALUE
            val archive = RarArchive.open(channel, job.password, checkStop, limit = cut)
            if (channel.size() > job.originalSize || !matches(archive, index, remaining)) {
                throw RarUnsupportedException("The archive isn't the one that was being unpacked. It hasn't been changed.")
            }
            return RarInPlace(channel, fd, job, archive, index, completed, checksums, hasJournal = true)
                .apply { shortenTo(cut) }
        }

        /** Whether [archive] holds all of [remaining] and nothing that isn't in [index]. */
        private fun matches(archive: RarArchive, index: List<ZipEntryInfo>, remaining: List<ZipEntryInfo>): Boolean {
            val known = index.associateBy { it.path }
            val found = RarEntries.of(archive.files).associate { it.info.path to it.info }
            return remaining.all { it.isDirectory || it.path in found } && found.values.all { entry ->
                val expected = known[entry.path]
                expected != null && expected.isDirectory == entry.isDirectory &&
                    expected.localHeaderOffset == entry.localHeaderOffset &&
                    expected.compressedSize == entry.compressedSize &&
                    expected.uncompressedSize == entry.uncompressedSize &&
                    expected.crc32 == entry.crc32
            }
        }
    }
}

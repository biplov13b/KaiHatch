package com.biplov.kaihatch.engine

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.util.Locale
import java.util.zip.GZIPInputStream

/**
 * Joins archives that were split into numbered parts (name.zip.001, name.zip.002, ...).
 * The parts are only removed once the joined file is saved and proven complete.
 */
internal object SplitArchives {

    sealed interface Result {
        /** [file] is ready to open. [joined] is false when the parts weren't a split archive, so nothing was done. */
        data class Ready(val file: File, val joined: Boolean) : Result
        data class PartMissing(val partName: String) : Result
        data object Incomplete : Result
        data class NotEnoughSpace(val neededBytes: Long, val freeBytes: Long) : Result
        data class Failed(val cause: IOException) : Result
    }

    private enum class Kind(val extension: String, val names: List<String>) {
        ZIP(".zip", listOf(".zip", ".apk", ".jar")),
        SEVEN_Z(".7z", listOf(".7z")),
        TAR_GZ(".tar.gz", listOf(".tar.gz", ".tgz")),
        TAR(".tar", listOf(".tar"))
    }

    private val partName = Regex("(.+)\\.(\\d{3,4})")
    private const val SPACE_RESERVE_BYTES = 32L * 1024L * 1024L
    private const val BUFFER_BYTES = 1024 * 1024
    private const val TAR_BLOCK_BYTES = 512L

    fun looksLikePart(fileName: String): Boolean {
        val base = partName.matchEntire(fileName)?.groupValues?.get(1) ?: return false
        return kindOfName(base) != null
    }

    /**
     * Joins the set that [picked] belongs to. Any part can be picked.
     * [checkActive] is called often and may throw to stop; the parts then stay as they were.
     */
    fun join(
        picked: File,
        freeBytes: (File) -> Long = { it.usableSpace },
        onJoinStarted: () -> Unit = {},
        checkActive: () -> Unit = {}
    ): Result {
        val untouched = Result.Ready(picked, joined = false)
        val base = partName.matchEntire(picked.name)?.groupValues?.get(1) ?: return untouched
        val folder = picked.parentFile ?: return untouched

        val parts = findParts(folder, base)
        val first = parts[1]
        val kind = kindOfName(base) ?: first?.let(::kindOfContent) ?: return untouched
        if (first == null) return Result.PartMissing(partFileName(base, 1))

        val last = parts.keys.max()
        (1..last).firstOrNull { it !in parts }?.let { return Result.PartMissing(partFileName(base, it)) }

        val targetName = if (kindOfName(base) != null) base else base + kind.extension
        if (last == 1) return openSinglePart(first, targetName, kind, checkActive)

        val ordered = parts.values.toList()
        val before = ordered.map { it.length() to it.lastModified() }
        val total = before.sumOf { it.first }
        // Left behind if the app was closed while joining. All the parts are still here.
        val working = File(folder, ".$targetName.joining")
        working.delete()
        val free = freeBytes(folder)
        if (free < total + SPACE_RESERVE_BYTES) {
            return Result.NotEnoughSpace(total + SPACE_RESERVE_BYTES, free.coerceAtLeast(0L))
        }

        return try {
            onJoinStarted()
            copyInOrder(ordered, working, checkActive)
            val unchanged = ordered.map { it.length() to it.lastModified() } == before
            if (!unchanged || working.length() != total) {
                throw IOException("The parts changed while they were being joined.")
            }
            if (!isComplete(working, kind, checkActive)) return Result.Incomplete

            val target = freeName(folder, targetName, kind)
            if (!working.renameTo(target) || target.length() != total) {
                throw IOException("The joined file couldn't be saved.")
            }
            ordered.forEach { it.delete() }
            Result.Ready(target, joined = true)
        } catch (e: IOException) {
            Result.Failed(e)
        } finally {
            working.delete()
        }
    }

    /** One part that is a whole archive only needs its real name. */
    private fun openSinglePart(part: File, name: String, kind: Kind, checkActive: () -> Unit): Result {
        if (!isComplete(part, kind, checkActive)) return Result.Incomplete
        val target = freeName(part.parentFile!!, name, kind)
        return if (part.renameTo(target)) Result.Ready(target, joined = false) else Result.Ready(part, joined = false)
    }

    /** True when a single part already holds the whole archive. */
    fun isWholeArchive(channel: FileChannel, fileName: String): Boolean {
        val base = partName.matchEntire(fileName)?.groupValues?.get(1) ?: fileName
        return try {
            when (kindOfName(base)) {
                Kind.ZIP -> isCompleteZip(channel)
                Kind.SEVEN_Z -> isCompleteSevenZ(channel)
                else -> false
            }
        } catch (_: IOException) {
            false
        }
    }

    private fun partFileName(base: String, number: Int) = "$base." + String.format(Locale.US, "%03d", number)

    private fun findParts(folder: File, base: String): Map<Int, File> =
        folder.listFiles().orEmpty()
            .mapNotNull { file ->
                val match = partName.matchEntire(file.name) ?: return@mapNotNull null
                val number = match.groupValues[2].toInt()
                val isOurs = match.groupValues[1] == base && file.name == partFileName(base, number)
                if (isOurs && number > 0 && file.isFile) number to file else null
            }
            .sortedBy { it.first }
            .toMap()

    private fun kindOfName(name: String): Kind? {
        val lower = name.lowercase(Locale.ROOT)
        return Kind.entries.firstOrNull { kind -> kind.names.any(lower::endsWith) }
    }

    private fun kindOfContent(first: File): Kind? {
        val header = try {
            first.inputStream().use(ArchiveOpenFailures::readHeader)
        } catch (_: IOException) {
            return null
        }
        fun has(offset: Int, vararg bytes: Int) =
            header.size >= offset + bytes.size && bytes.indices.all { header[offset + it] == bytes[it].toByte() }
        return when {
            has(0, 0x50, 0x4B, 0x03, 0x04) -> Kind.ZIP
            has(0, 0x37, 0x7A, 0xBC, 0xAF, 0x27, 0x1C) -> Kind.SEVEN_Z
            has(0, 0x1F, 0x8B) -> Kind.TAR_GZ
            has(257, 0x75, 0x73, 0x74, 0x61, 0x72) -> Kind.TAR
            else -> null
        }
    }

    private fun freeName(folder: File, name: String, kind: Kind): File {
        val plain = File(folder, name)
        if (!plain.exists()) return plain
        val extension = kind.names.first { name.lowercase(Locale.ROOT).endsWith(it) }
        val stem = name.dropLast(extension.length)
        val ending = name.takeLast(extension.length)
        return generateSequence(1) { it + 1 }.map { File(folder, "$stem ($it)$ending") }.first { !it.exists() }
    }

    private fun copyInOrder(parts: List<File>, target: File, checkActive: () -> Unit) {
        val buffer = ByteArray(BUFFER_BYTES)
        FileOutputStream(target).use { output ->
            parts.forEach { part ->
                FileInputStream(part).use { input ->
                    while (true) {
                        checkActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                    }
                }
            }
            output.fd.sync()
        }
    }

    private fun isComplete(file: File, kind: Kind, checkActive: () -> Unit): Boolean = try {
        when (kind) {
            Kind.TAR_GZ -> readsToTheEnd(file, checkActive)
            else -> RandomAccessFile(file, "r").use { raf ->
                when (kind) {
                    Kind.ZIP -> isCompleteZip(raf.channel)
                    Kind.SEVEN_Z -> isCompleteSevenZ(raf.channel)
                    else -> isCompleteTar(raf.channel)
                }
            }
        }
    } catch (_: IOException) {
        false
    }

    /** The file list must end exactly where the end record starts, so a missing or short part always shows. */
    private fun isCompleteZip(channel: FileChannel): Boolean {
        val size = channel.size()
        val tail = channel.bytesAt((size - 65_557L).coerceAtLeast(0L), minOf(size, 65_557L).toInt()) ?: return false
        val tailStart = size - tail.limit()
        for (i in tail.limit() - 22 downTo 0) {
            if (tail.getInt(i) != 0x06054B50 || i + 22 + tail.u16(i + 20) != tail.limit()) continue
            val end = tailStart + i
            val locator = if (end >= 20L) channel.bytesAt(end - 20L, 20) else null
            if (locator != null && locator.getInt(0) == 0x07064B50) {
                val recordAt = locator.getLong(8)
                val record = channel.bytesAt(recordAt, 56) ?: return false
                return record.getInt(0) == 0x06064B50 &&
                    recordAt + 12L + record.getLong(4) == end - 20L &&
                    record.getLong(48) + record.getLong(40) == recordAt
            }
            return tail.u32(i + 16) + tail.u32(i + 12) == end
        }
        return false
    }

    private fun isCompleteSevenZ(channel: FileChannel): Boolean {
        val header = channel.bytesAt(0L, 32) ?: return false
        val listOffset = header.getLong(12)
        val listSize = header.getLong(20)
        return header.getInt(0) == 0xAFBC7A37.toInt() && listOffset >= 0L && listSize > 0L &&
            32L + listOffset + listSize == channel.size()
    }

    /** A complete TAR ends with two empty blocks. */
    private fun isCompleteTar(channel: FileChannel): Boolean {
        val size = channel.size()
        if (size % TAR_BLOCK_BYTES != 0L) return false
        val end = channel.bytesAt(size - 2 * TAR_BLOCK_BYTES, (2 * TAR_BLOCK_BYTES).toInt()) ?: return false
        return end.array().all { it == 0.toByte() }
    }

    /** GZIP keeps its checksum at the very end, so reading all of it proves that nothing is missing. */
    private fun readsToTheEnd(file: File, checkActive: () -> Unit): Boolean {
        val buffer = ByteArray(BUFFER_BYTES)
        GZIPInputStream(FileInputStream(file), 64 * 1024).use { input ->
            while (input.read(buffer) >= 0) checkActive()
        }
        return true
    }

    private fun FileChannel.bytesAt(position: Long, count: Int): ByteBuffer? {
        if (position < 0L || position > size() - count) return null
        val buffer = ByteBuffer.allocate(count).order(ByteOrder.LITTLE_ENDIAN)
        while (buffer.hasRemaining()) {
            if (read(buffer, position + buffer.position()) < 0) return null
        }
        buffer.flip()
        return buffer
    }

    private fun ByteBuffer.u16(at: Int): Int = getShort(at).toInt() and 0xFFFF
    private fun ByteBuffer.u32(at: Int): Long = getInt(at).toLong() and 0xFFFFFFFFL
}

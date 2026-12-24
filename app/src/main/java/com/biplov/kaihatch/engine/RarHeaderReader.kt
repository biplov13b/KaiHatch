package com.biplov.kaihatch.engine

import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.zip.CRC32
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/** A reason in the archive or its password why it can't be read, never trouble with the storage. */
internal sealed class RarException(message: String, cause: Throwable? = null) : IOException(message, cause)

/** The archive itself is broken: a wrong checksum, a cut-short file or an impossible value. */
internal class RarDamagedException(message: String, cause: Throwable? = null) : RarException(message, cause)

internal class RarPasswordException(val isWrong: Boolean) :
    RarException(if (isWrong) "The password is wrong" else "This RAR needs a password")

/** One part of a set. Sets can't be opened yet. */
internal class RarMultiPartException : RarException("This is one part of a multi-part RAR, which isn't supported yet")

internal class RarUnsupportedException(message: String) : RarException(message)

internal class RarMemoryException(val neededBytes: Long) :
    RarException("This RAR needs ${neededBytes / (1024 * 1024)} MB of memory, more than the phone allows")

/** The packed data of a file, or of the piece of it that one part of a set holds. */
internal class RarPiece(val volume: Int, val headerStart: Long, val dataStart: Long, val dataSize: Long)

/** How a file is encrypted. RAR4 files only have a [salt]. */
internal class RarEncryption(
    val salt: ByteArray,
    val iv: ByteArray? = null,
    val iterationsLog2: Int = 0,
    val passwordCheck: ByteArray? = null,
    val hasKeyedChecksums: Boolean = false
)

internal enum class RarLink {
    /** Points to a place outside or inside the archive. Never followed. */
    SYMBOLIC,

    /** The same content as an earlier file in the archive, stored only once. */
    SAME_AS_OTHER_FILE
}

internal class RarFile(
    val index: Int,
    val path: String,
    val isDirectory: Boolean,
    /** Unpacked size, or -1 when the archive doesn't say. */
    val size: Long,
    val pieces: List<RarPiece>,
    /** 0 is stored, 1 to 5 are the compression levels. */
    val method: Int,
    /** The RAR version needed to unpack a RAR4 file. */
    val rar4Version: Int,
    val dictionarySize: Long,
    val usesRar7Codes: Boolean,
    /** Needs the unpacked data of the files before it. */
    val isSolid: Boolean,
    val encryption: RarEncryption?,
    val crc32: Long?,
    val blake2: ByteArray?,
    val lastModified: Long,
    val link: RarLink?,
    val linkTarget: String?
) {
    val packedSize: Long = pieces.sumOf { it.dataSize }
    val headerStart: Long get() = pieces.first().headerStart
    val hasChecksum: Boolean get() = crc32 != null || blake2 != null
}

internal class RarListing(
    val isRar5: Boolean,
    val files: List<RarFile>,
    val isSolid: Boolean,
    val hasEncryptedNames: Boolean,
    /** False when the archive ends without saying so. Files may be missing. */
    val hasEndMarker: Boolean,
    /** False when a part that isn't needed for unpacking, such as a comment, didn't match its checksum. */
    val areAllHeadersValid: Boolean
)

/**
 * Reads the headers of a RAR4 or RAR5 archive. Every header must match its checksum and all file
 * data must lie inside the archive. Takes all parts of a set in order, or a single archive.
 *
 * The quick-open copy of the list is never used, so there is only one list to trust.
 */
internal class RarHeaderReader(
    private val volumes: List<FileChannel>,
    private val password: String?,
    private val keys: RarKeys,
    /** Reads as if the archive ended here. */
    private val limit: Long = Long.MAX_VALUE
) {
    private val found = ArrayList<Found>()
    private var isRar5 = false
    private var isSolid = false
    private var hasEncryptedNames = false
    private var hasEndMarker = false
    private var expectsMoreParts = false
    private var isPart = false
    private var areAllHeadersValid = true

    /** A file while its pieces are being collected. */
    private class Found(val name: ByteArray, val unicodeName: String?, val file: (Int, String, List<RarPiece>, Found) -> RarFile) {
        val pieces = ArrayList<RarPiece>()
        var crc32: Long? = null
        var blake2: ByteArray? = null
        var hasKeyedChecksums = false
    }

    fun read(): RarListing {
        var open: Found? = null
        volumes.forEachIndexed { number, channel ->
            if (number > 0 && !expectsMoreParts) throw RarDamagedException("There is an extra part after the last one")
            expectsMoreParts = false
            hasEndMarker = false
            val window = HeaderWindow(channel, limit)
            val rar5 = isRar5(window)
            if (number > 0 && rar5 != isRar5) throw RarDamagedException("The parts belong to different sets")
            isRar5 = rar5
            open = if (rar5) readRar5(window, number, open) else readRar4(window, number, open)
            // Old sets have no end marker, but an unfinished file shows that another part follows
            if (!hasEndMarker && open != null) expectsMoreParts = true
        }
        if (open != null || expectsMoreParts) throw RarMultiPartException()

        val charset by lazy {
            SafeNames.guessCharset(found.filter { it.unicodeName == null && !isAscii(it.name) }.map { it.name })
        }
        val files = found.mapIndexed { index, item ->
            val name = item.unicodeName
                ?: SafeNames.decodeOrNull(item.name, Charsets.UTF_8)
                ?: String(item.name, charset)
            item.file(index, name.replace('\\', '/').trimStart('/'), item.pieces, item)
        }
        return RarListing(isRar5, files, isSolid, hasEncryptedNames, hasEndMarker, areAllHeadersValid)
    }

    private fun add(open: Found?, item: Found, piece: RarPiece, continuesBefore: Boolean, continuesAfter: Boolean): Found? {
        val file = if (continuesBefore) {
            // The first part has the start of every file, so this is a later part opened on its own
            if (open == null) throw if (piece.volume == 0) RarMultiPartException() else RarDamagedException("A part is missing its start")
            if (!open.name.contentEquals(item.name)) throw RarDamagedException("The parts don't belong together")
            open
        } else {
            if (open != null) throw RarDamagedException("A file is missing its end")
            item.also(found::add)
        }
        // Only the last piece has the checksum of the whole file
        file.crc32 = item.crc32
        file.blake2 = item.blake2
        file.hasKeyedChecksums = item.hasKeyedChecksums
        file.pieces.add(piece)
        return file.takeIf { continuesAfter }
    }

    // RAR5, described in https://www.rarlab.com/technote.htm

    private fun readRar5(window: HeaderWindow, volume: Int, openBefore: Found?): Found? {
        var open = openBefore
        var position = RAR5_SIGNATURE.size.toLong()
        var headerKey: SecretKeySpec? = null
        var hasMainHeader = false
        var isFirstEncrypted = true

        while (position < window.size) {
            val start = position
            val header: Fields
            val dataStart: Long
            val key = headerKey
            if (key == null) {
                val sizeField = Fields(window.read(start + 4, 3, allowLess = true))
                val headerSize = sizeField.number()
                if (headerSize !in 1..MAX_RAR5_HEADER) throw RarDamagedException("A header has an impossible size")
                val total = sizeField.position + headerSize.toInt()
                val bytes = window.read(start + 4, total)
                if (crcOf(bytes) != window.read(start, 4).u32(0)) throw RarDamagedException("A header doesn't match its checksum")
                header = Fields(bytes, sizeField.position)
                dataStart = start + 4 + total
            } else {
                val cipher = Cipher.getInstance("AES/CBC/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, key, IvParameterSpec(window.read(start, 16)))
                val first = cipher.update(window.read(start + 16, 16))
                val sizeField = Fields(first, 4, 7)
                val headerSize = try { sizeField.number() } catch (e: RarDamagedException) { if (isFirstEncrypted) -1L else throw e }
                if (headerSize !in 1..MAX_RAR5_HEADER) throw wrongPasswordOrDamage(isFirstEncrypted)
                val used = sizeField.position + headerSize.toInt()
                val padded = (used + 15) and 15.inv()
                if (start + 16 + padded > window.size) throw wrongPasswordOrDamage(isFirstEncrypted)
                val rest = if (padded > 16) cipher.update(window.read(start + 32, padded - 16)) else ByteArray(0)
                val bytes = first + rest
                if (crcOf(bytes, 4, used) != bytes.u32(0)) throw wrongPasswordOrDamage(isFirstEncrypted)
                isFirstEncrypted = false
                header = Fields(bytes, sizeField.position, used)
                dataStart = start + 16 + padded
            }

            val type = header.number().toInt()
            val flags = header.number()
            val extraSize = if (flags and 1L != 0L) header.number() else 0L
            val dataSize = if (flags and 2L != 0L) header.number() else 0L
            if (extraSize > header.left || dataSize < 0 || dataSize > window.size - dataStart) {
                throw RarDamagedException("The archive ends too early")
            }
            when (type) {
                1 -> {
                    hasMainHeader = true
                    val archiveFlags = header.number()
                    isPart = archiveFlags and 1L != 0L
                    val partNumber = if (archiveFlags and 2L != 0L) header.number() else 0L
                    if (isPart && partNumber != volume.toLong()) {
                        throw if (volumes.size == 1) RarMultiPartException() else RarDamagedException("The parts are in the wrong order")
                    }
                    if (!isPart && volumes.size > 1) throw RarDamagedException("The parts don't belong together")
                    if (archiveFlags and 4L != 0L) isSolid = true
                }
                2 -> {
                    if (!hasMainHeader) throw RarDamagedException("The main header is missing")
                    val piece = RarPiece(volume, start, dataStart, dataSize)
                    open = add(open, rar5File(header, extraSize.toInt()), piece, flags and 8L != 0L, flags and 16L != 0L)
                }
                3 -> Unit // Comments, Windows data and recovery data
                4 -> {
                    if (password.isNullOrEmpty()) throw RarPasswordException(isWrong = false)
                    hasEncryptedNames = true
                    if (header.number() != 0L) throw RarUnsupportedException("The RAR uses an unknown kind of encryption")
                    val hasCheck = header.number() and 1L != 0L
                    val log2 = header.byte()
                    val salt = header.bytes(16)
                    val encryption = RarEncryption(salt, null, log2, if (hasCheck) header.bytes(12) else null)
                    headerKey = SecretKeySpec(keys.rar5(password, encryption).aes, "AES")
                }
                5 -> {
                    if (!hasMainHeader) throw RarDamagedException("The main header is missing")
                    hasEndMarker = true
                    expectsMoreParts = header.number() and 1L != 0L
                    return open
                }
                else -> if (flags and 4L == 0L) throw RarUnsupportedException("The RAR has an unknown kind of header")
            }
            position = dataStart + dataSize
        }
        if (!hasMainHeader) throw RarDamagedException("The main header is missing")
        return open
    }

    private fun rar5File(header: Fields, extraSize: Int): Found {
        val fileFlags = header.number()
        val listedSize = header.number()
        header.number() // Attributes
        var modified = if (fileFlags and 2L != 0L) header.u32() * 1000 else 0L
        val crc = if (fileFlags and 4L != 0L) header.u32() else null
        val compression = header.number()
        header.number() // The system it was made on
        val nameSize = header.number()
        if (nameSize !in 1..header.left) throw RarDamagedException("A file name is cut short")
        val name = header.bytes(nameSize.toInt())

        val version = (compression and 0x3F).toInt()
        val method = (compression shr 7 and 7).toInt()
        val dictionary = when (version) {
            0 -> 0x20000L shl (compression shr 10 and 15).toInt()
            1 -> (0x20000L shl (compression shr 10 and 31).toInt()).let { it + it / 32 * (compression shr 15 and 31) }
            else -> -1L
        }

        var encryption: RarEncryption? = null
        var blake2: ByteArray? = null
        var link: RarLink? = null
        var linkTarget: String? = null
        val extra = header.tail(extraSize)
        while (extra.left > 0) {
            val size = extra.number()
            if (size !in 1..extra.left) throw RarDamagedException("A file header is cut short")
            val record = Fields(extra.bytes(size.toInt()))
            when (record.number().toInt()) {
                1 -> {
                    if (record.number() != 0L) throw RarUnsupportedException("The RAR uses an unknown kind of encryption")
                    val flags = record.number()
                    val log2 = record.byte()
                    encryption = RarEncryption(
                        salt = record.bytes(16),
                        iv = record.bytes(16),
                        iterationsLog2 = log2,
                        passwordCheck = if (flags and 1L != 0L) record.bytes(12) else null,
                        hasKeyedChecksums = flags and 2L != 0L
                    )
                }
                2 -> if (record.number() == 0L) blake2 = record.bytes(32)
                3 -> {
                    val flags = record.number()
                    if (flags and 2L != 0L) {
                        modified = if (flags and 1L != 0L) record.u32() * 1000 else (record.u64() - WINDOWS_EPOCH) / 10_000
                    }
                }
                5 -> {
                    val kind = record.number()
                    record.number()
                    val size5 = record.number()
                    if (size5 !in 0..record.left) throw RarDamagedException("A link is cut short")
                    linkTarget = String(record.bytes(size5.toInt()), Charsets.UTF_8)
                    link = if (kind == 4L || kind == 5L) RarLink.SAME_AS_OTHER_FILE else RarLink.SYMBOLIC
                }
            }
        }
        val isDirectory = fileFlags and 1L != 0L
        val size = if (fileFlags and 8L != 0L) -1L else listedSize
        if (listedSize < 0) throw RarDamagedException("A file has an impossible size")
        val isSolidFile = compression and 0x40 != 0L
        if (isSolidFile) isSolid = true

        return Found(name, String(name, Charsets.UTF_8)) { index, path, pieces, item ->
            RarFile(
                index, path, isDirectory, if (isDirectory) 0L else size, pieces, method, 0, dictionary,
                usesRar7Codes = version == 1 && compression and 0x100000 == 0L,
                isSolid = isSolidFile,
                encryption = encryption?.let {
                    RarEncryption(it.salt, it.iv, it.iterationsLog2, it.passwordCheck, item.hasKeyedChecksums)
                },
                crc32 = item.crc32, blake2 = item.blake2, lastModified = modified, link = link, linkTarget = linkTarget
            )
        }.also {
            it.crc32 = crc
            it.blake2 = blake2
            it.hasKeyedChecksums = encryption?.hasKeyedChecksums == true
        }
    }

    // RAR4, used by RAR 1.5 to 4

    private fun readRar4(window: HeaderWindow, volume: Int, openBefore: Found?): Found? {
        var open = openBefore
        var position = RAR4_SIGNATURE.size.toLong()
        var hasMainHeader = false
        var isEncrypted = false
        var isFirstEncrypted = true

        while (position < window.size) {
            val start = position
            val bytes: ByteArray
            val dataStart: Long
            if (!isEncrypted) {
                val size = window.read(start, 7).u16(5)
                if (size < 7) throw RarDamagedException("A header has an impossible size")
                bytes = window.read(start, size)
                dataStart = start + size
            } else {
                val cipher = keys.rar4Cipher(password.orEmpty(), window.read(start, 8))
                val first = cipher.update(window.read(start + 8, 16))
                val size = first.u16(5)
                val padded = (size + 15) and 15.inv()
                if (size < 7 || start + 8 + padded > window.size) throw wrongPasswordOrDamage(isFirstEncrypted)
                val rest = if (padded > 16) cipher.update(window.read(start + 24, padded - 16)) else ByteArray(0)
                bytes = (first + rest).copyOf(size)
                dataStart = start + 8 + padded
            }

            val type = bytes[2].toInt() and 0xFF
            val flags = bytes.u16(3)
            if (crcOf(bytes, 2) and 0xFFFF != bytes.u16(0).toLong()) {
                if (isEncrypted) throw wrongPasswordOrDamage(isFirstEncrypted)
                // Very old archives leave an attached comment out of the checksum
                val hasOldComment = type == 0x73 && flags and 2 != 0 || type == 0x74 && flags and 8 != 0
                val covered = if (hasOldComment) lengthBeforeComment(bytes, type, flags) else bytes.size
                if (type in listOf(0x73, 0x74, 0x7B) &&
                    (!hasOldComment || crcOf(bytes, 2, covered) and 0xFFFF != bytes.u16(0).toLong())
                ) {
                    throw RarDamagedException("A header doesn't match its checksum")
                }
                areAllHeadersValid = false
            }
            isFirstEncrypted = isFirstEncrypted && !isEncrypted

            val isFileLike = type == 0x74 || type == 0x7A
            var dataSize = if (flags and 0x8000 != 0 || isFileLike) bytes.u32(7) else 0L
            if (isFileLike && flags and 0x100 != 0) dataSize += bytes.u32(32) shl 32
            if (dataSize < 0 || dataSize > window.size - dataStart) throw RarDamagedException("The archive ends too early")

            when (type) {
                0x73 -> {
                    hasMainHeader = true
                    isPart = flags and 1 != 0
                    if (!isPart && volumes.size > 1) throw RarDamagedException("The parts don't belong together")
                    if (flags and 8 != 0) isSolid = true
                    if (flags and 0x80 != 0) {
                        if (password.isNullOrEmpty()) throw RarPasswordException(isWrong = false)
                        hasEncryptedNames = true
                        isEncrypted = true
                    }
                }
                0x74 -> {
                    if (!hasMainHeader) throw RarDamagedException("The main header is missing")
                    val piece = RarPiece(volume, start, dataStart, dataSize)
                    open = add(open, rar4File(bytes, flags), piece, flags and 1 != 0, flags and 2 != 0)
                }
                0x7B -> {
                    if (!hasMainHeader) throw RarDamagedException("The main header is missing")
                    hasEndMarker = true
                    expectsMoreParts = flags and 1 != 0
                    return open
                }
            }
            position = dataStart + dataSize
        }
        if (!hasMainHeader) throw RarDamagedException("The main header is missing")
        return open
    }

    private fun lengthBeforeComment(bytes: ByteArray, type: Int, flags: Int): Int {
        if (type == 0x73) return minOf(13, bytes.size)
        val large = if (flags and 0x100 != 0) 8 else 0
        val salt = if (flags and 0x400 != 0) 8 else 0
        return minOf(32 + large + bytes.u16(26) + salt, bytes.size)
    }

    private fun rar4File(bytes: ByteArray, flags: Int): Found {
        val fields = Fields(bytes, 11)
        val sizeLow = fields.u32()
        val system = fields.byte()
        val crc = fields.u32()
        val time = fields.u32()
        val version = fields.byte()
        val method = fields.byte() - 0x30
        val nameSize = fields.u16()
        val attributes = fields.u32()
        val isLarge = flags and 0x100 != 0
        if (isLarge) fields.u32()
        val size = if (isLarge) sizeLow + (fields.u32() shl 32) else if (sizeLow == 0xFFFFFFFFL) -1L else sizeLow
        if (isLarge && size < 0) throw RarDamagedException("A file has an impossible size")
        val nameField = fields.bytes(nameSize)
        val salt = if (flags and 0x400 != 0) fields.bytes(8) else null

        val zero = nameField.indexOf(0)
        val name = if (zero >= 0) nameField.copyOf(zero) else nameField
        val unicode = if (flags and 0x200 != 0 && zero >= 0) decodeRar4Name(name, nameField, zero + 1) else null
        val isDirectory = flags and 0xE0 == 0xE0
        val isUnixLink = system == 3 && attributes and 0xF000 == 0xA000L
        // A window of the smallest size is still 4 MB in the decoder for RAR 2.9 and newer
        val dictionary = 0x10000L shl ((flags and 0xE0) shr 5).coerceAtMost(6)
        val isSolidFile = flags and 0x10 != 0
        if (isSolidFile) isSolid = true

        return Found(nameField, unicode ?: SafeNames.decodeOrNull(name, Charsets.UTF_8)) { index, path, pieces, item ->
            RarFile(
                index, path, isDirectory, if (isDirectory) 0L else size, pieces, method, version, dictionary,
                usesRar7Codes = false,
                isSolid = isSolidFile,
                encryption = if (flags and 4 != 0) RarEncryption(salt ?: ByteArray(0)) else null,
                crc32 = item.crc32, blake2 = null, lastModified = dosTime(time),
                link = if (isUnixLink) RarLink.SYMBOLIC else null, linkTarget = null
            )
        }.also { it.crc32 = crc }
    }

    /** RAR4 stores a Unicode name as the differences from a plain copy of it. */
    private fun decodeRar4Name(plain: ByteArray, field: ByteArray, from: Int): String? {
        val input = Fields(field, from)
        return try {
            val high = input.byte() shl 8
            val text = StringBuilder()
            var flags = 0
            var flagBits = 0
            while (input.left > 0) {
                if (flagBits == 0) {
                    flags = input.byte()
                    flagBits = 8
                    if (input.left == 0L) break
                }
                when (flags shr 6 and 3) {
                    0 -> text.append(input.byte().toChar())
                    1 -> text.append((input.byte() + high).toChar())
                    2 -> text.append(input.u16().toChar())
                    else -> {
                        val length = input.byte()
                        val shift = if (length and 0x80 != 0) input.byte() else -1
                        repeat((length and 0x7F) + 2) {
                            val low = plain.getOrNull(text.length)?.toInt()?.and(0xFF) ?: return@repeat
                            text.append((if (shift >= 0) (low + shift and 0xFF) + high else low).toChar())
                        }
                    }
                }
                flags = flags shl 2 and 0xFF
                flagBits -= 2
            }
            text.toString().ifEmpty { null }
        } catch (_: RarDamagedException) {
            null
        }
    }

    private fun wrongPasswordOrDamage(isFirst: Boolean): IOException =
        if (isFirst) RarPasswordException(isWrong = true) else RarDamagedException("A header doesn't match its checksum")

    /** Reads headers through a small buffer, because they are short and often close together. */
    private class HeaderWindow(private val channel: FileChannel, limit: Long) {
        val size: Long = minOf(channel.size(), limit)
        private var start = 0L
        private var buffer = ByteArray(0)

        fun read(position: Long, count: Int, allowLess: Boolean = false): ByteArray {
            val length = if (allowLess) minOf(count.toLong(), size - position).toInt() else count
            if (length <= 0 || position + length > size) throw RarDamagedException("The archive ends too early")
            if (position < start || position + length > start + buffer.size) {
                buffer = ByteArray(minOf(maxOf(length, WINDOW_SIZE).toLong(), size - position).toInt())
                start = position
                val target = ByteBuffer.wrap(buffer)
                while (target.hasRemaining()) {
                    if (channel.read(target, start + target.position()) < 0) throw IOException("The archive became shorter while it was read")
                }
            }
            val offset = (position - start).toInt()
            return buffer.copyOfRange(offset, offset + length)
        }
    }

    /** Reads values one after another and never past the end. */
    private class Fields(private val data: ByteArray, var position: Int = 0, private var end: Int = data.size) {
        val left: Long get() = (end - position).toLong()

        fun tail(size: Int): Fields = Fields(data, end - size, end)

        private fun take(count: Int): Int {
            if (count > left) throw RarDamagedException("A header is cut short")
            return position.also { position += count }
        }

        fun byte(): Int = data[take(1)].toInt() and 0xFF
        fun u16(): Int = data.u16(take(2))
        fun u32(): Long = data.u32(take(4))
        fun u64(): Long = u32() or (u32() shl 32)
        fun bytes(count: Int): ByteArray = take(count).let { data.copyOfRange(it, it + count) }

        fun number(): Long {
            var value = 0L
            var shift = 0
            while (shift < 64) {
                val next = byte()
                value = value or ((next and 0x7F).toLong() shl shift)
                if (next and 0x80 == 0) return value
                shift += 7
            }
            throw RarDamagedException("A header has an impossible number")
        }
    }

    companion object {
        val RAR4_SIGNATURE = byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x00)
        val RAR5_SIGNATURE = byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x01, 0x00)

        private const val MAX_RAR5_HEADER = 2L * 1024 * 1024
        private const val WINDOW_SIZE = 8 * 1024

        /** 1970 in the 100-nanosecond steps that Windows counts from 1601. */
        private const val WINDOWS_EPOCH = 116_444_736_000_000_000L

        fun isRar(header: ByteArray): Boolean = startsWith(header, RAR4_SIGNATURE) || startsWith(header, RAR5_SIGNATURE)

        /** Whether the start of a file says that it is one part of a set. Unknown when the names are locked. */
        fun isPartOfSet(start: ByteArray): Boolean {
            if (startsWith(start, RAR4_SIGNATURE)) {
                return start.size >= 12 && start[9] == 0x73.toByte() && start[10].toInt() and 1 != 0
            }
            if (!startsWith(start, RAR5_SIGNATURE)) return false
            var at = 12
            fun number(): Long {
                var value = 0L
                var shift = 0
                while (at < start.size && shift < 63) {
                    val byte = start[at++].toInt()
                    value = value or ((byte and 0x7F).toLong() shl shift)
                    if (byte and 0x80 == 0) break
                    shift += 7
                }
                return value
            }
            number()
            if (number() != 1L) return false
            if (number() and 1L != 0L) number()
            return number() and 1L != 0L
        }

        private fun startsWith(data: ByteArray, signature: ByteArray): Boolean =
            data.size >= signature.size && signature.indices.all { data[it] == signature[it] }

        private fun isRar5(window: HeaderWindow): Boolean {
            val header = window.read(0, RAR5_SIGNATURE.size, allowLess = true)
            if (startsWith(header, RAR5_SIGNATURE)) return true
            if (startsWith(header, RAR4_SIGNATURE)) return false
            throw RarDamagedException("This isn't a RAR archive")
        }

        private fun isAscii(bytes: ByteArray) = bytes.all { it >= 0 }

        private fun ByteArray.u16(at: Int): Int {
            if (at + 2 > size) throw RarDamagedException("A header is cut short")
            return (this[at].toInt() and 0xFF) or ((this[at + 1].toInt() and 0xFF) shl 8)
        }

        private fun ByteArray.u32(at: Int): Long = u16(at).toLong() or (u16(at + 2).toLong() shl 16)

        private fun crcOf(bytes: ByteArray, from: Int = 0, until: Int = bytes.size): Long =
            CRC32().apply { update(bytes, from, until - from) }.value

        private fun dosTime(value: Long): Long {
            if (value == 0L) return 0L
            val time = value.toInt()
            return GregorianCalendar(
                (time ushr 25) + 1980, (time shr 21 and 15) - 1 + Calendar.JANUARY, time shr 16 and 31,
                time shr 11 and 31, time shr 5 and 63, (time and 31) * 2
            ).timeInMillis
        }
    }
}

package com.biplov.kaihatch.engine

import be.stef.rar.util.Blake2sp
import be.stef.rar4.blocks.Rar4FileBlock
import be.stef.rar4.decompress.Rar4DecompressorRegistry
import be.stef.rar5.decompress.Rar5Unpacker
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.zip.CRC32
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * An open RAR archive. The list comes from [RarHeaderReader]; this class unpacks and checks files.
 * It only reads from the archive and is meant for one thread.
 */
internal class RarArchive private constructor(
    private val volumes: List<FileChannel>,
    private val password: String?,
    private val keys: RarKeys,
    private val checkStop: () -> Unit,
    val listing: RarListing
) {
    val files: List<RarFile> get() = listing.files

    private var rar5: Rar5Unpacker? = null
    private var rar4: Rar4DecompressorRegistry? = null

    /** The last file the decoder went through, needed to continue a solid archive. */
    private var lastDecoded = -1
    private var isChainBroken = false

    /**
     * Unpacks [file] into [output] and checks its size and checksum. Returns false if the archive
     * has no checksum for it, so nothing can prove that the content is right.
     *
     * Files of a solid archive are fast in their own order. Any other order repeats earlier files.
     *
     * @throws RarDamagedException if the file is broken. [output] may have received part of it.
     */
    fun unpack(file: RarFile, output: OutputStream): Boolean {
        if (file.isDirectory || file.link == RarLink.SAME_AS_OTHER_FILE) return true
        if (file.isSolid && usesDecoder(file)) catchUpTo(file)
        return try {
            unpackOne(file, output)
        } catch (t: Throwable) {
            if (usesDecoder(file)) isChainBroken = true
            throw t
        }
    }

    /** The file whose content [file] shares, when the archive stores that content only once. */
    fun originalOf(file: RarFile): RarFile? {
        if (file.link != RarLink.SAME_AS_OTHER_FILE) return null
        val target = file.linkTarget ?: return null
        val original = files.subList(0, file.index).lastOrNull { it.path == target && !it.isDirectory } ?: return null
        return if (original.link == null) original else originalOf(original)
    }

    /** Whether the stored check value proves the password. RAR4 has none, and in RAR5 it is optional. */
    fun canProvePassword(): Boolean =
        files.all { it.encryption == null || RarKeys.canCheck(it.encryption.passwordCheck) }

    /** Memory for the dictionary of the file that needs the most. */
    fun memoryNeeded(): Long = files.maxOfOrNull(::memoryNeeded) ?: 0L

    private fun memoryNeeded(file: RarFile): Long = when {
        !usesDecoder(file) -> 0L
        listing.isRar5 -> Rar5Unpacker.requiredWindowSize(file.dictionarySize, file.size, file.isSolid)
        else -> RAR4_WINDOW
    }

    /** @throws RarMemoryException if one of [files] needs more memory than the app can get. */
    fun requireMemoryFor(files: List<RarFile>) = checkMemory(files.maxOfOrNull(::memoryNeeded) ?: 0L)

    /** Whether the compression of [file] is one this app knows and has the memory for. */
    fun canUnpack(file: RarFile): Boolean {
        if (!usesDecoder(file)) return true
        if (memoryNeeded(file) > Runtime.getRuntime().maxMemory() - MEMORY_RESERVE) return false
        if (listing.isRar5) return file.dictionarySize >= 0
        return try {
            Rar4DecompressorRegistry().resolve(file.method + 0x30, file.rar4Version)
            true
        } catch (_: IOException) {
            false
        }
    }

    /** What a complete archive of this kind ends with. Only for archives with readable names. */
    fun endMarker(): ByteArray = RarKeys.plainEndMarker(listing.isRar5)

    private fun usesDecoder(file: RarFile) =
        !file.isDirectory && file.method != 0 && file.link != RarLink.SAME_AS_OTHER_FILE

    /** Decodes the files that [file] builds on, unless that has just been done. */
    private fun catchUpTo(file: RarFile) {
        val before = files.subList(0, file.index).filter(::usesDecoder)
        val chain = before.drop(before.indexOfLast { !it.isSolid }.coerceAtLeast(0))
        val done = chain.indexOfFirst { it.index == lastDecoded }
        if (isChainBroken && done >= 0) throw RarDamagedException("An earlier file that this one needs is damaged")
        val missing = if (done >= 0) chain.drop(done + 1) else chain
        if (missing.size == chain.size) resetDecoder()
        for (earlier in missing) {
            try {
                unpackOne(earlier, NoOutput)
            } catch (e: RarDamagedException) {
                isChainBroken = true
                throw RarDamagedException("An earlier file that this one needs is damaged", e)
            }
        }
    }

    private fun resetDecoder() {
        rar5?.reset()
        rar4 = null
        lastDecoded = -1
        isChainBroken = false
    }

    private fun unpackOne(file: RarFile, output: OutputStream): Boolean {
        val encryption = file.encryption
        var fileKeys: RarKeys.Rar5Keys? = null
        var cipher: Cipher? = null
        if (encryption != null) {
            val secret = password?.ifEmpty { null } ?: throw RarPasswordException(isWrong = false)
            if (listing.isRar5) {
                fileKeys = keys.rar5(secret, encryption)
                cipher = Cipher.getInstance("AES/CBC/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(fileKeys.aes, "AES"), IvParameterSpec(encryption.iv))
            } else {
                cipher = keys.rar4Cipher(secret, encryption.salt)
            }
        }

        val input = PackedInput(file, cipher)
        val target = CheckedOutput(output, file.size, if (file.blake2 != null) Blake2sp.Digest() else null)
        try {
            if (usesDecoder(file)) {
                if (!file.isSolid) isChainBroken = false
                lastDecoded = file.index
                decode(file, input, target)
            } else {
                store(input, target, file)
            }
        } catch (t: Throwable) {
            // Trouble with the storage, or a stop, must never look like damage in the archive
            (input.failure ?: target.failure)?.let { throw it }
            throw when (t) {
                is OutOfMemoryError -> {
                    rar5 = null
                    rar4 = null
                    RarMemoryException(memoryNeeded(file))
                }
                is IOException, is RuntimeException ->
                    if (t is RarDamagedException || t is RarMemoryException || t is RarUnsupportedException) t
                    else RarDamagedException("The packed data is broken: ${t.message ?: t.javaClass.simpleName}", t)
                else -> t
            }
        }
        (input.failure ?: target.failure)?.let { throw it }

        if (file.size >= 0 && target.count != file.size) {
            throw RarDamagedException("The file has ${target.count} bytes instead of ${file.size}")
        }
        val checksumKey = if (encryption?.hasKeyedChecksums == true) fileKeys?.checksum else null
        file.crc32?.let { expected ->
            val actual = target.crc.value
            if ((if (checksumKey != null) RarKeys.keyedCrc(actual, checksumKey) else actual) != expected) {
                throw RarDamagedException("The content doesn't match its checksum")
            }
        }
        target.blake2?.let { digest ->
            val actual = digest.digest()
            if (!(if (checksumKey != null) RarKeys.hmac(checksumKey, actual) else actual).contentEquals(file.blake2)) {
                throw RarDamagedException("The content doesn't match its checksum")
            }
        }
        return file.hasChecksum
    }

    private fun decode(file: RarFile, input: InputStream, output: OutputStream) {
        checkMemory(memoryNeeded(file))
        if (listing.isRar5) {
            if (file.dictionarySize < 0) throw RarUnsupportedException("The RAR uses a newer kind of compression")
            // An empty file without data has nothing the next one could need
            if (file.size == 0L && file.packedSize == 0L) return
            val unpacker = rar5 ?: Rar5Unpacker().also { rar5 = it }
            unpacker.unpack(input, output, file.size, file.dictionarySize, file.isSolid, file.usesRar7Codes)
        } else {
            if (file.size < 0) throw RarUnsupportedException("The RAR doesn't say how large a file is")
            val registry = rar4 ?: Rar4DecompressorRegistry().also { rar4 = it }
            val decoder = try {
                registry.resolve(file.method + 0x30, file.rar4Version)
            } catch (_: IOException) {
                throw RarUnsupportedException("The RAR uses an unknown kind of compression")
            }
            decoder.resetState(file.isSolid)
            decoder.decompress(input, output, object : Rar4FileBlock() {
                override fun getUnpackedSize(): Long = file.size
            })
        }
    }

    private fun checkMemory(needed: Long) {
        val runtime = Runtime.getRuntime()
        // The dictionary of the file before is reused or freed
        val limit = runtime.maxMemory() - MEMORY_RESERVE
        if (needed > limit) throw RarMemoryException(needed)
    }

    private fun store(input: InputStream, output: OutputStream, file: RarFile) {
        val buffer = ByteArray(STORE_BUFFER)
        // Encryption pads the data, so the size decides where the file ends
        var left = if (file.size >= 0) file.size else Long.MAX_VALUE
        while (left > 0) {
            val count = input.read(buffer, 0, minOf(left, buffer.size.toLong()).toInt())
            if (count < 0) {
                if (file.size >= 0) throw EOFException("the file is cut short")
                return
            }
            output.write(buffer, 0, count)
            left -= count
        }
    }

    /** The packed data of one file, from all its pieces, already decrypted. */
    private inner class PackedInput(private val file: RarFile, private val cipher: Cipher?) : InputStream() {
        /** Set when reading or stopping failed, which says nothing about the archive's data. */
        var failure: Throwable? = null
        private val raw = ByteArray(PACKED_BUFFER)
        private var buffer = raw
        private var position = 0
        private var end = 0
        private var piece = 0
        private var pieceOffset = 0L

        override fun read(): Int = if (fill()) buffer[position++].toInt() and 0xFF else -1

        override fun read(target: ByteArray, offset: Int, length: Int): Int {
            if (length == 0) return 0
            if (!fill()) return -1
            val count = minOf(length, end - position)
            System.arraycopy(buffer, position, target, offset, count)
            position += count
            return count
        }

        private fun fill(): Boolean {
            if (position < end) return true
            failure?.let { throw it }
            val count = try {
                checkStop()
                readRaw()
            } catch (t: Throwable) {
                failure = t
                throw t
            }
            position = 0
            end = count
            if (cipher != null && count > 0) {
                if (buffer === raw) buffer = ByteArray(PACKED_BUFFER)
                end = cipher.update(raw, 0, count and 15.inv(), buffer, 0)
            }
            return end > 0
        }

        private fun readRaw(): Int {
            val target = ByteBuffer.wrap(raw)
            while (target.hasRemaining() && piece < file.pieces.size) {
                val current = file.pieces[piece]
                val left = current.dataSize - pieceOffset
                if (left == 0L) {
                    piece++
                    pieceOffset = 0L
                    continue
                }
                target.limit(minOf(raw.size.toLong(), target.position() + left).toInt())
                val count = volumes[current.volume].read(target, current.dataStart + pieceOffset)
                if (count < 0) throw IOException("The archive became shorter while it was read")
                pieceOffset += count
                target.limit(raw.size)
            }
            return target.position()
        }
    }

    private inner class CheckedOutput(
        private val out: OutputStream,
        private val limit: Long,
        val blake2: Blake2sp.Digest?
    ) : OutputStream() {
        var failure: Throwable? = null
        var count = 0L
        val crc = CRC32()

        override fun write(value: Int) = write(byteArrayOf(value.toByte()), 0, 1)

        override fun write(data: ByteArray, offset: Int, length: Int) {
            failure?.let { throw it }
            if (limit >= 0 && count + length > limit) throw RarDamagedException("The file is larger than the archive says")
            try {
                checkStop()
                out.write(data, offset, length)
            } catch (t: Throwable) {
                failure = t
                throw t
            }
            count += length
            crc.update(data, offset, length)
            blake2?.update(data, offset, length)
        }
    }

    private object NoOutput : OutputStream() {
        override fun write(value: Int) = Unit
        override fun write(data: ByteArray, offset: Int, length: Int) = Unit
    }

    companion object {
        private const val PACKED_BUFFER = 128 * 1024
        private const val STORE_BUFFER = 128 * 1024
        private const val RAR4_WINDOW = 4L * 1024 * 1024

        /** Left for the rest of the app. */
        private const val MEMORY_RESERVE = 48L * 1024 * 1024

        /**
         * Reads the list of files. Takes all parts of a set in order, or a single archive.
         *
         * @param checkStop called often. It may wait or throw to stop the work.
         * @param limit reads as if the archive ended here
         */
        fun open(
            channel: FileChannel,
            password: String?,
            checkStop: () -> Unit = {},
            limit: Long = Long.MAX_VALUE
        ): RarArchive = open(listOf(channel), password, checkStop, limit)

        fun open(
            volumes: List<FileChannel>,
            password: String?,
            checkStop: () -> Unit = {},
            limit: Long = Long.MAX_VALUE
        ): RarArchive {
            val keys = RarKeys(checkStop)
            return RarArchive(volumes, password, keys, checkStop, RarHeaderReader(volumes, password, keys, limit).read())
        }
    }
}

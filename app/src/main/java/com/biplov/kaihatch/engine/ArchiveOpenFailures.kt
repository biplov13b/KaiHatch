package com.biplov.kaihatch.engine

import com.biplov.kaihatch.model.ArchiveOpenFailure
import java.io.EOFException
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipException

/** Works out why an archive didn't open, so the message can say what to do about it. */
internal object ArchiveOpenFailures {

    private const val TAR_MAGIC_OFFSET = 257
    const val HEADER_BYTES = TAR_MAGIC_OFFSET + 5

    private val supportedExtensions = listOf(".zip", ".7z", ".apk", ".tar", ".tar.gz", ".tgz", ".001", ".rar")

    /** A file with a supported name or header is damaged. Anything else isn't an archive the app can read. */
    fun classify(fileName: String, header: ByteArray): ArchiveOpenFailure {
        if (RarHeaderReader.isPartOfSet(header)) return ArchiveOpenFailure.MULTI_PART_RAR
        val name = fileName.lowercase(Locale.ROOT)
        val looksSupported = supportedExtensions.any(name::endsWith) || hasSupportedHeader(header)
        return if (looksSupported) ArchiveOpenFailure.DAMAGED else ArchiveOpenFailure.NOT_AN_ARCHIVE
    }

    /** Only broken data counts as damage. Other causes, such as missing access, keep their own message. */
    fun isBrokenData(cause: Throwable): Boolean = cause is ZipException || cause is EOFException

    fun readHeader(input: InputStream): ByteArray {
        val buffer = ByteArray(HEADER_BYTES)
        var filled = 0
        while (filled < buffer.size) {
            val read = input.read(buffer, filled, buffer.size - filled)
            if (read < 0) break
            filled += read
        }
        return buffer.copyOf(filled)
    }

    private fun hasSupportedHeader(header: ByteArray): Boolean =
        header.hasAt(0, 0x50, 0x4B) ||
            header.hasAt(0, 0x37, 0x7A, 0xBC, 0xAF, 0x27, 0x1C) ||
            header.hasAt(0, 0x1F, 0x8B) ||
            RarHeaderReader.isRar(header) ||
            header.hasAt(TAR_MAGIC_OFFSET, 0x75, 0x73, 0x74, 0x61, 0x72)

    private fun ByteArray.hasAt(offset: Int, vararg bytes: Int): Boolean =
        size >= offset + bytes.size && bytes.indices.all { this[offset + it] == bytes[it].toByte() }
}

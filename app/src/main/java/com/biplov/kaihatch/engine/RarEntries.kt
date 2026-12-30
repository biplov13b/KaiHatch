package com.biplov.kaihatch.engine

import com.biplov.kaihatch.model.ZipEntryInfo
import java.io.IOException
import java.io.OutputStream
import java.nio.channels.FileChannel

/** A file or folder of a RAR archive, with the path it gets on the phone. */
internal class RarEntry(val file: RarFile, val info: ZipEntryInfo)

/** Lists RAR archives the way the rest of the app expects, and reads single files for previews. */
internal object RarEntries {

    /** Marks the entries of a RAR in [ZipEntryInfo.compressionMethod]. */
    const val METHOD = 90

    /** The same, for a RAR that can't be unpacked in place. */
    const val METHOD_STANDARD_ONLY = 91

    /** Stands for the whole archive while its file names are still locked. */
    const val METHOD_LOCKED_LIST = 92

    fun isRar(entry: ZipEntryInfo): Boolean = entry.compressionMethod in METHOD..METHOD_LOCKED_LIST

    /** Whether [entries] come from a RAR that only Standard can unpack. */
    fun needStandard(entries: List<ZipEntryInfo>): Boolean =
        entries.firstOrNull()?.let { isRar(it) && it.compressionMethod != METHOD } == true

    /** Reads the list, or a stand-in for it when the names need a password. */
    fun list(channel: FileChannel, fileName: String, password: String?): List<ZipEntryInfo> = try {
        val archive = RarArchive.open(channel, password)
        val method = if (canUnpackInPlace(archive)) METHOD else METHOD_STANDARD_ONLY
        of(archive.files).map { it.info.copy(compressionMethod = method) }
    } catch (_: RarPasswordException) {
        val base = fileName.substringBeforeLast('.').ifEmpty { "encrypted_rar_archive" }
        val size = channel.size()
        listOf(
            ZipEntryInfo(
                path = base,
                name = "$base (Encrypted RAR Archive)",
                isDirectory = false,
                compressedSize = size,
                uncompressedSize = size,
                crc32 = 0L,
                compressionMethod = METHOD_LOCKED_LIST,
                localHeaderOffset = 0L,
                isEncrypted = true
            )
        )
    }

    /**
     * Whether the archive can be shortened file by file. Every file must stand on its own, be complete
     * and have a checksum, because its packed data is gone once it has been unpacked. Archives with
     * hidden names are left out, because closing the rest would need an encrypted end.
     */
    fun canUnpackInPlace(archive: RarArchive): Boolean {
        val listing = archive.listing
        return listing.areAllHeadersValid && listing.hasEndMarker && !listing.isSolid &&
            !listing.hasEncryptedNames && listing.files.all { file ->
                file.isDirectory || (!file.isSolid && file.link == null && file.size >= 0 &&
                    (file.size == 0L || file.hasChecksum) && archive.canUnpack(file))
            }
    }

    /**
     * Gives every file its path on the phone. Leaves out symbolic links and repeated folders.
     * Earlier files keep their paths when later ones are cut off.
     */
    fun of(files: List<RarFile>): List<RarEntry> {
        val names = SafeNames()
        return files.mapNotNull { file ->
            if (file.link == RarLink.SYMBOLIC) return@mapNotNull null
            val path = names.next(file.path, file.isDirectory) ?: return@mapNotNull null
            val listed = if (file.isDirectory) file.path.trimEnd('/') + "/" else file.path
            RarEntry(
                file,
                ZipEntryInfo(
                    path = path,
                    name = path.trimEnd('/').substringAfterLast('/'),
                    isDirectory = file.isDirectory,
                    compressedSize = file.packedSize,
                    uncompressedSize = if (file.size >= 0) file.size else file.packedSize,
                    // A keyed checksum can't be compared with the unpacked file
                    crc32 = file.crc32?.takeUnless { file.encryption?.hasKeyedChecksums == true } ?: 0L,
                    compressionMethod = METHOD,
                    localHeaderOffset = file.headerStart,
                    lastModified = file.lastModified,
                    isEncrypted = file.encryption != null,
                    originalPath = listed.takeIf { it != path }
                )
            )
        }
    }

    /** Unpacks the file at [path] into [output]. */
    fun unpackOne(channel: FileChannel, path: String, password: String?, output: OutputStream) {
        val archive = RarArchive.open(channel, password)
        val file = of(archive.files).firstOrNull { it.info.path == path }?.file
            ?: throw java.io.FileNotFoundException("Entry not found in RAR archive: $path")
        archive.unpack(contentOf(archive, file), output)
    }

    /** The first [maxBytes] of the file at [path]. */
    fun readStart(channel: FileChannel, path: String, password: String?, maxBytes: Int): ByteArray {
        val start = Start(maxBytes)
        try {
            unpackOne(channel, path, password, start)
        } catch (_: EnoughRead) {
        }
        return start.bytes.toByteArray()
    }

    /** The file that holds the content of [file], which can be an earlier one. */
    fun contentOf(archive: RarArchive, file: RarFile): RarFile =
        if (file.link != RarLink.SAME_AS_OTHER_FILE) {
            file
        } else {
            archive.originalOf(file) ?: throw RarDamagedException("The file it shares its content with is missing")
        }

    private class EnoughRead : IOException()

    private class Start(private val limit: Int) : OutputStream() {
        val bytes = java.io.ByteArrayOutputStream(minOf(limit, 64 * 1024))

        override fun write(value: Int) = write(byteArrayOf(value.toByte()), 0, 1)

        override fun write(data: ByteArray, offset: Int, length: Int) {
            bytes.write(data, offset, minOf(length, limit - bytes.size()))
            if (length > 0 && bytes.size() >= limit) throw EnoughRead()
        }
    }
}

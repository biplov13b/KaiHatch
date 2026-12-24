package com.biplov.kaihatch.engine

import com.biplov.kaihatch.model.ZipEntryInfo
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.text.Normalizer
import java.util.Locale

/**
 * Gives every entry of one archive a path that Android can store and that no other entry uses.
 *
 * Phone storage ignores upper and lower case, so "Photo.jpg" and "photo.jpg" would overwrite each
 * other: the second becomes "photo (2).jpg". Every other name stays exactly as it is. Names depend
 * only on the order of the entries, so reading the same archive again gives the same names.
 */
internal class SafeNames {
    private val files = HashSet<String>()
    private val folders = HashMap<String, String>()
    private val listedFolders = HashSet<String>()
    private val nextNumber = HashMap<String, Int>()

    /** The path to use for the next entry, or null for a folder that was already listed. */
    fun next(rawPath: String, isDirectory: Boolean): String? {
        val parts = partsOf(rawPath)
            .map(::cleanSegment)
            .ifEmpty { if (isDirectory) return null else listOf("_") }

        val folderParts = if (isDirectory) parts else parts.dropLast(1)
        val folder = folderParts.fold("") { parent, name -> folderPath(parent + name) + "/" }
        if (isDirectory) return folder.takeIf { listedFolders.add(it) }

        val path = freePath(folder + parts.last())
        files.add(key(path))
        return path
    }

    private fun folderPath(wanted: String): String = folders.getOrPut(key(wanted)) {
        freePath(wanted).also { if (it != wanted) folders[key(it)] = it }
    }

    private fun freePath(wanted: String): String {
        val wantedKey = key(wanted)
        if (wantedKey !in files && wantedKey !in folders) return wanted
        val dot = wanted.lastIndexOf('.').takeIf { it > wanted.lastIndexOf('/') + 1 } ?: wanted.length
        while (true) {
            val number = nextNumber[wantedKey] ?: 2
            nextNumber[wantedKey] = number + 1
            val candidate = "${wanted.substring(0, dot)} ($number)${wanted.substring(dot)}"
            val candidateKey = key(candidate)
            if (candidateKey !in files && candidateKey !in folders) return candidate
        }
    }

    companion object {
        /** The names in a path, without empty parts and steps out of the folder. */
        fun partsOf(path: String): List<String> =
            path.replace('\\', '/').split('/').filter { it.isNotEmpty() && it != "." && it != ".." }

        private const val REFUSED = "\"*:<>?|"

        /** Android's limit is 255. This leaves room for a number such as " (2)". */
        private const val MAX_NAME_BYTES = 250

        private val NUMBER = Regex(""" \(\d+\)""")

        private fun cleanSegment(name: String): String {
            val hasRefused = name.any(::isRefused)
            if (!hasRefused && name.length <= MAX_NAME_BYTES / 3) return name
            return shorten(name.map { if (isRefused(it)) '_' else it }.joinToString(""))
        }

        private fun isRefused(c: Char) = c in REFUSED || c < ' ' || c == '\u007F'

        private fun shorten(name: String): String {
            if (name.toByteArray().size <= MAX_NAME_BYTES) return name
            val extension = name.substring(name.lastIndexOf('.').coerceAtLeast(0)).takeIf { it.length in 2..12 }.orEmpty()
            val room = MAX_NAME_BYTES - extension.toByteArray().size
            var end = 0
            var used = 0
            while (end < name.length) {
                val point = name.codePointAt(end)
                used += when {
                    point < 0x80 -> 1
                    point < 0x800 -> 2
                    point < 0x10000 -> 3
                    else -> 4
                }
                if (used > room) break
                end += Character.charCount(point)
            }
            return name.substring(0, end) + extension
        }

        /** Equal for paths that phone storage treats as the same. */
        private fun key(path: String): String =
            if (path.all { it.code < 0x80 }) {
                path.lowercase(Locale.ROOT)
            } else {
                Normalizer.normalize(path, Normalizer.Form.NFD).uppercase(Locale.ROOT).lowercase(Locale.ROOT)
            }

        /** The end of [entry] in its archive, or somewhat before it. The size of its header isn't in the list. */
        fun leastEndInArchive(entry: ZipEntryInfo): Long {
            val header = if (RarEntries.isRar(entry)) 0L else 30L + minBytesInZip(entry.path)
            return entry.localHeaderOffset + header + entry.compressedSize
        }

        /**
         * Fewest bytes this name can take in the ZIP itself, where it may be written in an older
         * encoding and without the added number.
         */
        fun minBytesInZip(path: String): Int {
            val added = if (path.contains(" (")) NUMBER.findAll(path).sumOf { it.value.length } else 0
            return (path.count { it.code < 0x80 } - added).coerceAtLeast(0)
        }

        fun decodeOrNull(bytes: ByteArray, charset: Charset): String? = try {
            charset.newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            null
        }

        /**
         * Older ZIPs don't say how their names are written. Picks the Asian encoding whose everyday
         * characters make up nearly all of [names], or the encoding the ZIP format started with.
         */
        fun guessCharset(names: List<ByteArray>, language: String = Locale.getDefault().language): Charset {
            val asian = listOf(
                "ja" to "Shift_JIS", "zh" to "GBK", "ko" to "EUC-KR", "zh" to "Big5"
            ).sortedByDescending { it.first == language }
            for ((_, name) in asian) {
                val charset = charsetOrNull(name) ?: continue
                val text = names.map { decodeOrNull(it, charset) ?: return@map null }
                if (null !in text && looksRight(name, names)) return charset
            }
            return charsetOrNull("IBM437") ?: Charsets.ISO_8859_1
        }

        private fun charsetOrNull(name: String): Charset? = runCatching { Charset.forName(name) }.getOrNull()

        private fun looksRight(charset: String, names: List<ByteArray>): Boolean {
            var pairs = 0
            var common = 0
            var kana = 0
            for (name in names) {
                var i = 0
                while (i < name.size) {
                    val lead = name[i].toInt() and 0xFF
                    val isSingle = lead < 0x80 || (charset == "Shift_JIS" && lead in 0xA0..0xDF)
                    if (isSingle || i + 1 >= name.size) {
                        i++
                        continue
                    }
                    val trail = name[i + 1].toInt() and 0xFF
                    pairs++
                    val isCommon = when (charset) {
                        "Shift_JIS" -> lead in 0x81..0x83 || lead in 0x88..0x97
                        "GBK" -> lead in 0xB0..0xD7 && trail >= 0xA1 || lead == 0xA3
                        "EUC-KR" -> lead in 0xB0..0xC8 && trail >= 0xA1
                        else -> lead in 0xA4..0xC6
                    }
                    if (isCommon) common++
                    if (lead == 0x82 && trail >= 0x9F || lead == 0x83 && trail <= 0x96) kana++
                    i += 2
                }
            }
            // Shift_JIS can read almost anything, so it also needs Japanese letters
            return pairs >= 2 && common * 10 >= pairs * 9 && (charset != "Shift_JIS" || kana > 0)
        }
    }
}

/** Lists what had to be renamed, so the exact old names can be found in the log. */
internal class RenameNotes {
    private val noted = HashSet<String>()

    val isEmpty: Boolean get() = noted.isEmpty()

    /** Log lines for the names in [path] that differ from [originalPath] and weren't listed before. */
    fun add(originalPath: String, path: String): List<String> {
        val original = SafeNames.partsOf(originalPath)
        val used = SafeNames.partsOf(path)
        if (original == used || original.size != used.size) return emptyList()
        // "setup" and "Setup" are the same folder to the phone
        return used.indices.filter { !original[it].equals(used[it], ignoreCase = true) }.mapNotNull { i ->
            val place = used.subList(0, i + 1).joinToString("/")
            if (!noted.add(place)) return@mapNotNull null
            when {
                noted.size <= MAX_LINES -> "RENAMED: \"${original[i]}\" is saved as \"$place\""
                noted.size == MAX_LINES + 1 -> "RENAMED: more files, not listed here"
                else -> null
            }
        }
    }

    private companion object {
        /** The log of one run keeps 100 lines. */
        const val MAX_LINES = 80
    }
}

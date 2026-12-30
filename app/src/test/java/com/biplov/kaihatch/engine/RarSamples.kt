package com.biplov.kaihatch.engine

import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals

/** The small RAR archives in the test resources all hold these files. The password is "secret". */
internal object RarSamples {
    const val PASSWORD = "secret"

    val files: Map<String, ByteArray> = mapOf(
        "notes.txt" to lines(2000),
        "docs/deep/readme.md" to lines(500),
        "empty.txt" to ByteArray(0),
        "photos/a.bin" to noise(1, 6000),
        "photos/b.bin" to noise(2, 5000)
    )

    fun copyTo(folder: File, name: String): File =
        File(folder, name).apply { writeBytes(bytes(name)) }

    fun bytes(name: String): ByteArray = javaClass.getResourceAsStream("/rar/$name")!!.use { it.readBytes() }

    fun assertUnpacked(folder: File, expected: Map<String, ByteArray> = files) {
        val found = folder.walkTopDown().filter { it.isFile }.associateBy { it.relativeTo(folder).invariantSeparatorsPath }
        assertEquals(expected.keys, found.keys)
        expected.forEach { (path, bytes) -> assertArrayEquals(path, bytes, found.getValue(path).readBytes()) }
    }

    private fun lines(count: Int) = (0 until count).joinToString("") { "KaiHatch line $it\n" }.toByteArray()

    private fun noise(seed: Long, size: Int): ByteArray {
        var x = seed
        return ByteArray(size) {
            x = (x * 1103515245 + 12345) and 0x7FFFFFFF
            (x shr 16).toByte()
        }
    }
}

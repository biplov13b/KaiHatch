package com.biplov.kaihatch.engine

import com.biplov.kaihatch.model.ArchiveOpenFailure
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.EOFException
import java.io.FileNotFoundException

class ArchiveOpenFailuresTest {

    private val nothing = ByteArray(0)

    @Test
    fun otherFilesAreNotArchives() {
        listOf("notes.pdf", "photo.jpg", "no extension").forEach {
            assertEquals(it, ArchiveOpenFailure.NOT_AN_ARCHIVE, ArchiveOpenFailures.classify(it, "%PDF-1.7".toByteArray()))
        }
    }

    @Test
    fun supportedNamesAreDamagedInAnyCase() {
        listOf("Holiday.ZIP", "a.7z", "old.rar", "app.apk", "b.tar", "b.tar.gz", "b.tgz", "split.zip.001").forEach {
            assertEquals(it, ArchiveOpenFailure.DAMAGED, ArchiveOpenFailures.classify(it, nothing))
        }
    }

    @Test
    fun supportedHeadersCountWithoutAKnownName() {
        assertEquals(ArchiveOpenFailure.DAMAGED, ArchiveOpenFailures.classify("download", byteArrayOf(0x50, 0x4B, 3, 4)))
        val tar = ByteArray(ArchiveOpenFailures.HEADER_BYTES).also { "ustar".toByteArray().copyInto(it, 257) }
        assertEquals(ArchiveOpenFailure.DAMAGED, ArchiveOpenFailures.classify("download", tar))
    }

    @Test
    fun headerReadingStopsAtTheEndOfShortFiles() {
        assertArrayEquals(byteArrayOf(1, 2), ArchiveOpenFailures.readHeader(ByteArrayInputStream(byteArrayOf(1, 2))))
        assertEquals(ArchiveOpenFailures.HEADER_BYTES, ArchiveOpenFailures.readHeader(ByteArrayInputStream(ByteArray(9000))).size)
    }

    @Test
    fun missingAccessIsNotDamage() {
        assertTrue(ArchiveOpenFailures.isBrokenData(EOFException()))
        assertFalse(ArchiveOpenFailures.isBrokenData(FileNotFoundException()))
    }
}

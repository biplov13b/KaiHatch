package com.biplov.kaihatch.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import com.biplov.kaihatch.data.StorageHelper
import com.biplov.kaihatch.model.ZipEntryInfo
import com.biplov.kaihatch.ui.components.countFilesPerFolder
import com.biplov.kaihatch.ui.components.decodePhoto
import com.biplov.kaihatch.ui.components.decodeWithBitmapFactory
import org.apache.commons.compress.archivers.sevenz.SevenZMethod
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class FilePreviewTest {
    @get:Rule
    val folder = TemporaryFolder()

    /** 400 x 300, red on the left half and blue on the right. */
    private fun jpeg(): ByteArray {
        val bitmap = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.RED)
        canvas.drawRect(200f, 0f, 400f, 300f, Paint().apply { color = Color.BLUE })
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }.toByteArray()
    }

    /** Adds the "turn right by 90 degrees" mark a phone camera saves for a portrait photo. */
    private fun turned(jpeg: ByteArray): ByteArray {
        val tiff = byteArrayOf(
            0x4D, 0x4D, 0, 0x2A, 0, 0, 0, 8, // big endian, first directory at 8
            0, 1, // one tag
            0x01, 0x12, 0, 3, 0, 0, 0, 1, 0, 6, 0, 0, // orientation, short, 1 value, 6
            0, 0, 0, 0
        )
        val body = "Exif".toByteArray() + byteArrayOf(0, 0) + tiff
        val length = body.size + 2
        val segment = byteArrayOf(0xFF.toByte(), 0xE1.toByte(), (length shr 8).toByte(), length.toByte()) + body
        return jpeg.copyOfRange(0, 2) + segment + jpeg.copyOfRange(2, jpeg.size)
    }

    private fun zip(vararg files: Pair<String, ByteArray>): File {
        val archive = folder.newFile("test_${System.nanoTime()}.zip")
        ZipOutputStream(archive.outputStream()).use { out ->
            files.forEach { (name, bytes) ->
                out.putNextEntry(ZipEntry(name))
                out.write(bytes)
                out.closeEntry()
            }
        }
        return archive
    }

    private fun assertIsRed(color: Int) = assertTrue(Color.red(color) > 200 && Color.blue(color) < 60)
    private fun assertIsBlue(color: Int) = assertTrue(Color.blue(color) > 200 && Color.red(color) < 60)

    @Test
    fun photo_isScaledDownButReportsItsOwnSize() {
        val photo = decodePhoto(jpeg(), maxWidth = 200, maxHeight = 1000)!!
        assertEquals(400, photo.width)
        assertEquals(300, photo.height)
        assertEquals(200, photo.bitmap.width)
        assertEquals(150, photo.bitmap.height)
    }

    @Test
    fun photo_isTurnedTheRightWayUp_onOldAndroidVersions() {
        val photo = decodeWithBitmapFactory(turned(jpeg()), maxWidth = 150, maxHeight = 1000)!!
        assertEquals(300, photo.width)
        assertEquals(400, photo.height)
        assertEquals(150, photo.bitmap.width)
        assertEquals(200, photo.bitmap.height)
        assertIsRed(photo.bitmap.getPixel(75, 20))
        assertIsBlue(photo.bitmap.getPixel(75, 180))
    }

    @Test
    fun photo_damagedOrUnsupported_isNull() {
        assertNull(decodePhoto(ByteArray(500) { 7 }, 200, 200))
        assertNull(decodeWithBitmapFactory(ByteArray(500) { 7 }, 200, 200))
    }

    @Test
    fun photoInZip_isLoadedWhole() {
        val bytes = jpeg()
        val preview = StorageHelper.readZipEntryPreview(zip("DCIM/a.jpg" to bytes), "DCIM/a.jpg")
        assertTrue(preview.isImage)
        assertArrayEquals(bytes, preview.imageBytes)
    }

    @Test
    fun photoIn7z_isLoadedPastEightMegabytes() {
        val bytes = Random(1).nextBytes(9 * 1024 * 1024)
        val archive = folder.newFile("photos.7z")
        SevenZOutputFile(archive).use { out ->
            out.setContentCompression(SevenZMethod.COPY)
            val entry = out.createArchiveEntry(archive, "a.jpg")
            out.putArchiveEntry(entry)
            out.write(bytes)
            out.closeArchiveEntry()
        }
        val entry = ZipEntryInfo("a.jpg", "a.jpg", false, bytes.size.toLong(), bytes.size.toLong(), 0L, 70, 0L)
        val app = ApplicationProvider.getApplicationContext<Application>()
        assertArrayEquals(bytes, StorageHelper.readArchiveEntryPreview(app, archive, null, entry).imageBytes)

        val missing = entry.copy(path = "b.jpg", name = "b.jpg")
        assertTrue(StorageHelper.readArchiveEntryPreview(app, archive, null, missing).isUnreadable)
    }

    @Test
    fun photoOverTheLimit_isNotLoaded() {
        val file = File(folder.root, "panorama.png")
        RandomAccessFile(file, "rw").use { it.setLength(StorageHelper.MAX_PHOTO_PREVIEW_BYTES + 1) }
        val preview = StorageHelper.readFilePreview(file)
        assertTrue(preview.isImage)
        assertNull(preview.imageBytes)
        assertFalse(preview.isUnreadable)
    }

    @Test
    fun longText_keepsOnlyTheFilesOwnWords() {
        // Every letter takes two bytes and the first byte shifts them, so the cut lands inside a letter
        val text = "a" + "\u00e9".repeat(10_000)
        val preview = StorageHelper.readZipEntryPreview(zip("notes.txt" to text.toByteArray()), "notes.txt")
        assertEquals(8192, preview.shownBytes)
        assertTrue(text.startsWith(preview.contentPreview))
        assertFalse(preview.isBinary)
    }

    @Test
    fun missingFile_isUnreadableAndEmptyFileIsNot() {
        val archive = zip("empty.txt" to ByteArray(0))
        assertTrue(StorageHelper.readZipEntryPreview(archive, "gone.txt").isUnreadable)
        assertTrue(StorageHelper.readFilePreview(File(folder.root, "gone.txt")).isUnreadable)
        val empty = StorageHelper.readZipEntryPreview(archive, "empty.txt")
        assertFalse(empty.isUnreadable)
        assertEquals("", empty.contentPreview)
    }

    @Test
    fun svg_isTextAndNotAPhoto() {
        val preview = StorageHelper.readZipEntryPreview(zip("logo.svg" to "<svg/>".toByteArray()), "logo.svg")
        assertFalse(preview.isImage)
        assertNotNull(preview.contentPreview)
        assertFalse(preview.isBinary)
    }

    @Test
    fun folderCounts_includeSubfolders() {
        fun file(path: String) = ZipEntryInfo(path, path.substringAfterLast('/'), false, 1L, 1L, 0L, 0, 0L)
        val counts = countFilesPerFolder(
            listOf(
                ZipEntryInfo("DCIM/", "DCIM", true, 0L, 0L, 0L, 0, 0L),
                file("DCIM/a.jpg"), file("DCIM/Beach/b.jpg"), file("top.txt")
            )
        )
        assertEquals(mapOf("DCIM" to 2, "DCIM/Beach" to 1), counts)
    }
}

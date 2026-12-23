package com.biplov.kaihatch.ui.screens

import com.biplov.kaihatch.model.ZipEntryInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExplorerListingTest {

    private fun entry(path: String) = ZipEntryInfo(
        path = path,
        name = path.trimEnd('/').substringAfterLast('/'),
        isDirectory = path.endsWith("/"),
        compressedSize = 1L,
        uncompressedSize = 1L,
        crc32 = 0L,
        compressionMethod = 0,
        localHeaderOffset = 0L
    )

    private val archive = listOf(
        "zebra.txt", "docs/", "docs/b.txt", "docs/old/a.txt", "docs/old/deep/c.txt",
        "Photos/beach.jpg", "docs2/notes.txt", "empty/", "/lead/x.txt", "apple.txt"
    ).map(::entry)

    private fun paths(listing: ExplorerListing) = listing.entries.map { it.path }

    @Test
    fun topLevelShowsFoldersFirst() {
        val listing = listExplorerEntries(archive, folderPath = "", query = "")
        assertEquals(
            listOf("docs/", "docs2/", "empty/", "lead/", "Photos/", "apple.txt", "zebra.txt"),
            paths(listing)
        )
        assertEquals(
            mapOf("docs/" to 3, "docs2/" to 1, "empty/" to 0, "lead/" to 1, "Photos/" to 1),
            listing.filesInside
        )
    }

    @Test
    fun aFolderShowsOnlyItsOwnFiles() {
        val listing = listExplorerEntries(archive, folderPath = "docs/", query = "")
        assertEquals(listOf("docs/old/", "docs/b.txt"), paths(listing))
        assertEquals(mapOf("docs/old/" to 2), listing.filesInside)
        assertTrue(listExplorerEntries(archive, folderPath = "empty/", query = "").entries.isEmpty())
    }

    @Test
    fun searchLooksEverywhereAndCountsFolders() {
        val listing = listExplorerEntries(archive, folderPath = "Photos/", query = "DOCS")
        assertEquals(
            listOf("docs/", "docs/b.txt", "docs/old/a.txt", "docs/old/deep/c.txt", "docs2/notes.txt"),
            paths(listing)
        )
        assertEquals(mapOf("docs/" to 3), listing.filesInside)
    }
}

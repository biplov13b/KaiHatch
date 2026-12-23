package com.biplov.kaihatch.ui.components

import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseNotesTest {

    private fun lines(markdown: String) = parseReleaseNotes(markdown).map { it.kind to it.text.text }

    @Test
    fun `release text loses its markdown and the repeated headings`() {
        val notes = """
            # KaiHatch v1.1.0 - A Major Update

            **Safer extraction. Better recovery.**

            ---
            ## ✨ What's New
            - **Crash-safe Resume** — Durable checkpoints in `Resume` help.
            * See the [full list](https://example.com/list) <br>
        """.trimIndent()

        assertEquals(
            listOf(
                ReleaseNoteKind.PARAGRAPH to "Safer extraction. Better recovery.",
                ReleaseNoteKind.BULLET to "Crash-safe Resume — Durable checkpoints in Resume help.",
                ReleaseNoteKind.BULLET to "See the full list"
            ),
            lines(notes)
        )
    }

    @Test
    fun `bold words stay bold`() {
        val text = parseReleaseNotes("- **Resume** works").single().text
        val bold = text.spanStyles.single()
        assertEquals(FontWeight.SemiBold, bold.item.fontWeight)
        assertEquals("Resume", text.text.substring(bold.start, bold.end))
    }

    @Test
    fun `only the first top heading is dropped`() {
        assertEquals(
            listOf(ReleaseNoteKind.PARAGRAPH to "Hello", ReleaseNoteKind.HEADING to "Fixes"),
            lines("Hello\r\n\r\n# Fixes")
        )
        assertEquals(listOf(ReleaseNoteKind.HEADING to "Fixes"), lines("## Fixes"))
    }

    @Test
    fun `names with underscores, stars and other scripts are untouched`() {
        assertEquals(
            listOf(ReleaseNoteKind.PARAGRAPH to "file_name_one.zip, 2 * 3 * 4, 展開 → فك الضغط"),
            lines("file_name_one.zip, 2 * 3 * 4, 展開 → فك الضغط")
        )
        assertEquals("quiet words", lines("*quiet* _words_").single().second)
    }

    @Test
    fun `empty notes give no lines`() {
        assertTrue(parseReleaseNotes("").isEmpty())
        assertTrue(parseReleaseNotes("\n---\n<!-- draft -->\n").isEmpty())
    }
}

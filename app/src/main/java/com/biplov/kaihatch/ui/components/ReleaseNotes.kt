package com.biplov.kaihatch.ui.components

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

internal enum class ReleaseNoteKind { HEADING, BULLET, PARAGRAPH }

internal data class ReleaseNoteLine(val kind: ReleaseNoteKind, val text: AnnotatedString)

private val HeadingPattern = Regex("^(#{1,6})\\s+(.*?)\\s*#*$")
private val BulletPattern = Regex("^[-*+]\\s+(?:\\[[ xX]]\\s+)?(.*)$")
private val WhatsNewPattern = Regex("what['\u2019]?s new[:!]?", RegexOption.IGNORE_CASE)
private val DividerPattern = Regex("^(?:-{3,}|\\*{3,}|_{3,})$")
private val ImagePattern = Regex("!\\[[^]]*]\\([^)]*\\)")
private val LinkPattern = Regex("\\[([^]]+)]\\([^)]*\\)")
private val HtmlCommentPattern = Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL)
private val HtmlTagPattern = Regex("</?[a-zA-Z][^>]*>")
private val ItalicPattern = Regex("(?<![\\w*])\\*(?=\\S)([^*]+?)(?<=\\S)\\*(?![\\w*])|(?<![\\w_])_(?=\\S)([^_]+?)(?<=\\S)_(?![\\w_])")
private val BoldPattern = Regex("\\*\\*(.+?)\\*\\*|__(.+?)__")
private val SpacesPattern = Regex("[ \\t]{2,}")

/** Turns the GitHub release text into lines that read well without its markdown symbols. */
internal fun parseReleaseNotes(markdown: String): List<ReleaseNoteLine> {
    val lines = mutableListOf<ReleaseNoteLine>()
    var isFirstLine = true
    markdown.replace(HtmlCommentPattern, "").lineSequence().forEach { raw ->
        val line = raw.trim().trimStart('>').trim()
        if (line.isEmpty() || line.startsWith("```") || DividerPattern.matches(line)) return@forEach

        val heading = HeadingPattern.matchEntire(line)
        // The first "# " line repeats the version that is already the dialog title.
        val repeatsTitle = isFirstLine && heading != null && heading.groupValues[1].length == 1
        isFirstLine = false
        if (repeatsTitle) return@forEach

        val bullet = if (heading == null) BulletPattern.matchEntire(line) else null
        val text = styleInline(heading?.groupValues?.get(2) ?: bullet?.groupValues?.get(1) ?: line)
        if (text.isBlank()) return@forEach
        // The dialog has its own translated "What's new" heading.
        if (heading != null && WhatsNewPattern.matches(text.text)) return@forEach
        lines += ReleaseNoteLine(
            kind = when {
                heading != null -> ReleaseNoteKind.HEADING
                bullet != null -> ReleaseNoteKind.BULLET
                else -> ReleaseNoteKind.PARAGRAPH
            },
            text = text
        )
    }
    return lines
}

private fun styleInline(source: String): AnnotatedString {
    val plain = removeEmoji(
        source.replace(ImagePattern, "")
            .replace(LinkPattern, "$1")
            .replace(HtmlTagPattern, "")
            .replace("`", "")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")
    ).replace(SpacesPattern, " ").trim()

    return buildAnnotatedString {
        var position = 0
        BoldPattern.findAll(plain).forEach { match ->
            append(removeItalicMarks(plain.substring(position, match.range.first)))
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                append(removeItalicMarks(match.groupValues[1].ifEmpty { match.groupValues[2] }))
            }
            position = match.range.last + 1
        }
        append(removeItalicMarks(plain.substring(position)))
    }
}

private fun removeItalicMarks(text: String): String =
    ItalicPattern.replace(text) { it.groupValues[1].ifEmpty { it.groupValues[2] } }

private fun removeEmoji(text: String): String = buildString(text.length) {
    var index = 0
    while (index < text.length) {
        val codePoint = text.codePointAt(index)
        val isEmoji = codePoint >= 0x1F000 && codePoint < 0x20000 ||
            codePoint in 0x2600..0x27BF ||
            codePoint in 0x2B00..0x2BFF ||
            codePoint == 0xFE0F || codePoint == 0x20E3 || codePoint == 0x200D
        if (!isEmoji) appendCodePoint(codePoint)
        index += Character.charCount(codePoint)
    }
}

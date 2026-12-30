package com.biplov.kaihatch.ui.components

import android.content.Intent
import android.text.TextDirectionHeuristics
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.biplov.kaihatch.R
import com.biplov.kaihatch.data.ExtractedFileEntry
import com.biplov.kaihatch.data.FilePreviewData
import com.biplov.kaihatch.data.StorageHelper
import com.biplov.kaihatch.engine.RarEntries
import com.biplov.kaihatch.model.ZipEntryInfo
import com.biplov.kaihatch.ui.screens.shortenMiddle
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val MAX_PREVIEW_HEIGHT_DP = 440

private class ViewerContent(val preview: FilePreviewData, val photo: DecodedPhoto?)

/**
 * Shows one file. The sheet opens at once and [loadPreview] runs in the background,
 * because reading a photo out of a large archive can take a moment.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileViewerDialog(
    fileName: String,
    sizeBytes: Long,
    loadPreview: () -> FilePreviewData,
    fileEntry: ExtractedFileEntry? = null,
    archiveEntry: ZipEntryInfo? = null,
    onResolveFileForAction: (suspend () -> File?)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val density = LocalDensity.current
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp

    var content by remember { mutableStateOf<ViewerContent?>(null) }
    var showRawBytes by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        content = withContext(Dispatchers.IO) {
            val preview = loadPreview()
            val photo = preview.imageBytes?.takeIf { it.isNotEmpty() }?.let { bytes ->
                with(density) { decodePhoto(bytes, screenWidth.roundToPx(), MAX_PREVIEW_HEIGHT_DP.dp.roundToPx()) }
            }
            // The scaled photo is all the sheet needs, so let go of the full file
            ViewerContent(preview.copy(imageBytes = null), photo)
        }
    }

    fun share() {
        scope.launch {
            val uri = withContext(Dispatchers.IO) {
                val file = onResolveFileForAction?.invoke() ?: fileEntry?.localFile
                StorageHelper.resolveOpenContentUri(context, file, fileEntry?.safUri)
            } ?: return@launch
            try {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "*/*"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(
                    Intent.createChooser(intent, context.getString(R.string.sheet_viewer_share_chooser, fileName))
                )
            } catch (_: Exception) {}
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = ExpressiveShapes.CardOuter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 28.dp)
                .testTag("file_viewer_sheet")
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = shortenMiddle(fileName, 26),
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val photo = content?.photo
                    val realSize = content?.preview?.takeIf { !it.isUnreadable }?.sizeBytes ?: sizeBytes
                    Text(
                        text = listOfNotNull(
                            StorageHelper.formatBytesForDisplay(realSize),
                            fileTypeLabel(fileName),
                            photo?.let { StorageHelper.isolateLtr("${it.width} × ${it.height}") }
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("file_viewer_meta")
                    )
                }
                if (onResolveFileForAction != null || fileEntry?.localFile != null || fileEntry?.safUri != null) {
                    IconButton(onClick = { share() }, modifier = Modifier.testTag("share_file_viewer_button")) {
                        Icon(Icons.Default.Share, contentDescription = stringResource(R.string.action_share))
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_file_viewer_button")
                ) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.sheet_viewer_close_cd))
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            val loaded = content
            if (loaded == null) {
                PreviewBox(modifier = Modifier.testTag("file_viewer_loading")) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                }
            } else {
                PreviewBody(
                    content = loaded,
                    formatName = formatName(fileName),
                    isInArchive = archiveEntry != null,
                    isEncrypted = archiveEntry?.isEncrypted == true,
                    showRawBytes = showRawBytes,
                    onToggleRawBytes = { showRawBytes = !showRawBytes }
                )
            }

            if (archiveEntry != null) {
                ArchiveEntryDetails(archiveEntry)
            }
        }
    }
}

@Composable
private fun PreviewBody(
    content: ViewerContent,
    formatName: String,
    isInArchive: Boolean,
    isEncrypted: Boolean,
    showRawBytes: Boolean,
    onToggleRawBytes: () -> Unit
) {
    val preview = content.preview
    val isEmpty = preview.contentPreview.isEmpty()
    val openElsewhere = stringResource(
        if (isInArchive) R.string.viewer_open_elsewhere_archive else R.string.viewer_open_elsewhere
    )
    when {
        preview.isUnreadable -> PreviewMessage(
            title = stringResource(R.string.viewer_unreadable_title),
            body = stringResource(
                if (isEncrypted) R.string.viewer_unreadable_password else R.string.viewer_unreadable_body
            )
        )

        isEmpty -> PreviewMessage(title = stringResource(R.string.sheet_viewer_empty_file))

        // Text, and SVG drawings, which are text
        !preview.isBinary && !preview.isImage -> {
            PreviewText(preview.contentPreview, isBytes = false)
            ShownPart(preview)
        }

        showRawBytes -> {
            PreviewText(preview.contentPreview, isBytes = preview.isBinary)
            ShownPart(preview)
            RawBytesSwitch(
                text = stringResource(
                    if (content.photo != null) R.string.viewer_show_photo else R.string.viewer_hide_raw_bytes
                ),
                onClick = onToggleRawBytes
            )
        }

        content.photo != null -> {
            PreviewPhoto(content.photo, preview.fileName)
            RawBytesSwitch(text = stringResource(R.string.viewer_show_raw_bytes), onClick = onToggleRawBytes)
        }

        else -> {
            val isTooLarge = preview.isImage && preview.sizeBytes > StorageHelper.MAX_PHOTO_PREVIEW_BYTES
            PreviewMessage(
                title = stringResource(
                    when {
                        isTooLarge -> R.string.viewer_photo_too_large
                        preview.isImage -> R.string.viewer_photo_failed_title
                        else -> R.string.viewer_no_preview_title
                    }
                ),
                body = when {
                    !preview.isImage || isTooLarge -> openElsewhere
                    // A wrong password can also turn a photo into noise
                    isEncrypted -> stringResource(R.string.viewer_unreadable_password)
                    else -> stringResource(R.string.viewer_photo_failed_body, formatName)
                },
                onShowRawBytes = onToggleRawBytes
            )
        }
    }
}

@Composable
private fun PreviewBox(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 180.dp)
            .clip(ExpressiveShapes.RowItem)
            .background(MaterialTheme.colorScheme.surfaceContainerLowest),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun PreviewMessage(title: String, body: String? = null, onShowRawBytes: (() -> Unit)? = null) {
    PreviewBox(modifier = Modifier.testTag("file_viewer_message")) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.InsertDriveFile,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            if (body != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
            if (onShowRawBytes != null) {
                TextButton(
                    onClick = onShowRawBytes,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("toggle_raw_bytes_button")
                ) {
                    Text(stringResource(R.string.viewer_show_raw_bytes), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun RawBytesSwitch(text: String, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 0.dp),
        modifier = Modifier.heightIn(min = 48.dp).testTag("toggle_raw_bytes_button")
    ) {
        Text(text, fontWeight = FontWeight.SemiBold)
    }
}

/** Fits the width; tall photos stop at [MAX_PREVIEW_HEIGHT_DP] and small icons are not blown up. */
@Composable
private fun PreviewPhoto(photo: DecodedPhoto, fileName: String) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ExpressiveShapes.RowItem)
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .testTag("file_viewer_photo"),
        contentAlignment = Alignment.Center
    ) {
        val scale = minOf(
            1f,
            maxWidth.value / photo.width,
            MAX_PREVIEW_HEIGHT_DP.toFloat() / photo.height
        )
        Box(modifier = Modifier.heightIn(min = 120.dp), contentAlignment = Alignment.Center) {
            Image(
                bitmap = remember(photo) { photo.bitmap.asImageBitmap() },
                contentDescription = fileName,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(
                    width = (photo.width * scale).coerceAtLeast(1f).dp,
                    height = (photo.height * scale).coerceAtLeast(1f).dp
                )
            )
        }
    }
}

@Composable
private fun PreviewText(text: String, isBytes: Boolean) {
    val lineChunks = remember(text) { text.split('\n').chunked(24).map { it.joinToString("\n") } }
    // The file decides the reading direction, not the app's language. Otherwise long lines open at their far end.
    val direction = remember(text, isBytes) {
        val isRtl = !isBytes && TextDirectionHeuristics.FIRSTSTRONG_LTR.isRtl(text, 0, text.length)
        if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    }
    CompositionLocalProvider(LocalLayoutDirection provides direction) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = MAX_PREVIEW_HEIGHT_DP.dp)
                .clip(ExpressiveShapes.RowItem)
                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                .horizontalScroll(rememberScrollState())
                .testTag("file_viewer_text"),
            contentPadding = PaddingValues(14.dp)
        ) {
            itemsIndexed(
                items = lineChunks,
                key = { index, _ -> "preview_chunk_$index" },
                contentType = { _, _ -> "preview_text_chunk" }
            ) { _, chunk ->
                Text(
                    text = chunk,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurface,
                    lineHeight = 18.sp
                )
            }
        }
    }
}

@Composable
private fun ShownPart(preview: FilePreviewData) {
    if (preview.sizeBytes <= preview.shownBytes) return
    Text(
        text = stringResource(
            R.string.viewer_shown_part,
            StorageHelper.formatBytesForDisplay(preview.shownBytes.toLong()),
            StorageHelper.formatBytesForDisplay(preview.sizeBytes)
        ),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 10.dp).testTag("file_viewer_shown_part")
    )
}

/** "JPEG" for photo.jpg, "PDF" for report.pdf, empty without an extension. */
private fun formatName(fileName: String): String {
    val extension = fileName.substringAfterLast('.', "").uppercase(Locale.US)
    return if (extension == "JPG") "JPEG" else extension.takeIf { it.length <= 8 }.orEmpty()
}

@Composable
private fun fileTypeLabel(fileName: String): String? {
    val format = formatName(fileName)
    val mimeType = StorageHelper.getMimeTypeFromExtension(format)
    return when {
        mimeType == "text/plain" -> stringResource(R.string.viewer_type_text)
        format.isEmpty() -> null
        mimeType.startsWith("image/") -> stringResource(R.string.viewer_type_image, format)
        mimeType.startsWith("video/") -> stringResource(R.string.viewer_type_video, format)
        mimeType.startsWith("audio/") -> stringResource(R.string.viewer_type_audio, format)
        else -> stringResource(R.string.viewer_type_file, format)
    }
}

/** How the file is stored in the archive: the facts that do not fit in the file list. */
@Composable
private fun ArchiveEntryDetails(entry: ZipEntryInfo) {
    val percent = entry.ratio.toInt()
    val folder = entry.path.trim('/').substringBeforeLast('/', "")
    val details = buildList {
        if (entry.compressedSize > 0L) {
            val size = StorageHelper.formatBytesForDisplay(entry.compressedSize)
            add(
                stringResource(R.string.viewer_in_archive) to if (percent > 0) {
                    size + " · " + stringResource(R.string.size_percent_smaller, percent)
                } else {
                    size
                }
            )
        }
        when (entry.compressionMethod) {
            0 -> add(stringResource(R.string.viewer_method) to "Store")
            8 -> add(stringResource(R.string.viewer_method) to "Deflate")
            70 -> add(stringResource(R.string.viewer_method) to "LZMA")
            in RarEntries.METHOD..RarEntries.METHOD_LOCKED_LIST -> add(stringResource(R.string.viewer_method) to "RAR")
        }
        if (entry.crc32 != 0L) add(stringResource(R.string.viewer_checksum) to entry.crcHex.removePrefix("0x"))
        if (folder.isNotEmpty()) add(stringResource(R.string.compress_add_folder_chip) to folder)
    }
    Column(modifier = Modifier.padding(top = 8.dp).testTag("file_viewer_archive_details")) {
        details.forEachIndexed { index, (label, value) ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

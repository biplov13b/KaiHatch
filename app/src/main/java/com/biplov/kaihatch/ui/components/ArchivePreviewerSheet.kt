package com.biplov.kaihatch.ui.components

import android.net.Uri
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.biplov.kaihatch.R
import com.biplov.kaihatch.data.StorageHelper
import com.biplov.kaihatch.model.ArchiveSummary
import com.biplov.kaihatch.model.ZipEntryInfo
import com.biplov.kaihatch.ui.screens.CardActionButton
import com.biplov.kaihatch.ui.screens.MIN_NOTABLE_SAVING_PERCENT
import com.biplov.kaihatch.ui.screens.shortenMiddle
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArchivePreviewerDialog(
    summary: ArchiveSummary,
    archiveFile: File? = null,
    safUri: Uri? = null,
    password: String? = null,
    onOpenInExplorer: (() -> Unit)? = null,
    onExtractArchive: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }
    var activeEntry by remember { mutableStateOf<ZipEntryInfo?>(null) }

    val filteredEntries = remember(summary.entries, searchQuery) {
        if (searchQuery.isBlank()) {
            summary.entries
        } else {
            summary.entries.filter { it.path.contains(searchQuery.trim(), ignoreCase = true) }
        }
    }
    val filesInFolder = remember(summary.entries) { countFilesPerFolder(summary.entries) }
    val fileCount = remember(summary) {
        if (summary.entries.isEmpty()) summary.entryCount else summary.entries.count { !it.isDirectory }
    }

    activeEntry?.let { target ->
        FileViewerDialog(
            fileName = target.path.trimEnd('/').substringAfterLast('/'),
            sizeBytes = target.uncompressedSize,
            loadPreview = {
                StorageHelper.readArchiveEntryPreview(
                    context = context,
                    archiveFile = archiveFile,
                    safUri = safUri,
                    entry = target,
                    password = password
                )
            },
            archiveEntry = target,
            onResolveFileForAction = {
                StorageHelper.extractSingleArchiveEntry(
                    context = context,
                    archiveFile = archiveFile,
                    safUri = safUri,
                    entry = target,
                    destDir = StorageHelper.getTempDir(context),
                    password = password
                )
            },
            onDismiss = { activeEntry = null }
        )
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
                .padding(bottom = 28.dp)
                .testTag("archive_preview_sheet")
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = shortenMiddle(summary.fileName, 32),
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = pluralStringResource(R.plurals.file_count, fileCount, fileCount) + " · " +
                            StorageHelper.formatBytesForDisplay(summary.fileSizeBytes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_preview_sheet_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.sheet_preview_close_cd)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(stringResource(R.string.explorer_search_placeholder)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = if (searchQuery.isEmpty()) null else {
                    {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = stringResource(R.string.explorer_clear_search_cd)
                            )
                        }
                    }
                },
                singleLine = true,
                shape = ExpressiveShapes.SubItem,
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("preview_search_input")
            )

            Spacer(modifier = Modifier.height(4.dp))

            if (filteredEntries.isEmpty() && searchQuery.isNotBlank()) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(200.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.explorer_search_none, searchQuery.trim()),
                        style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("preview_no_match")
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 200.dp, max = 380.dp)
                        .testTag("preview_entry_list")
                ) {
                    itemsIndexed(
                        items = filteredEntries,
                        key = { index, entry -> "$index:${entry.path}" },
                        contentType = { _, entry -> if (entry.isDirectory) "dir" else "file" }
                    ) { index, entry ->
                        if (index > 0) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                        }
                        ArchivePreviewRow(
                            entry = entry,
                            filesInside = filesInFolder[entry.path.trim('/')] ?: 0,
                            onOpen = { activeEntry = entry }
                        )
                    }
                }
            }

            if (onOpenInExplorer != null || onExtractArchive != null) {
                Spacer(modifier = Modifier.height(14.dp))
                PreviewActions(
                    onOpenInExplorer = onOpenInExplorer?.let { open -> { onDismiss(); open() } },
                    onExtractArchive = onExtractArchive?.let { extract -> { onDismiss(); extract() } }
                )
            }
        }
    }
}

/** Side by side when both labels fit, one under the other in languages with longer words. */
@Composable
private fun PreviewActions(onOpenInExplorer: (() -> Unit)?, onExtractArchive: (() -> Unit)?) {
    val openLabel = stringResource(R.string.sheet_preview_open_in_explorer)
    val extractLabel = stringResource(R.string.sheet_preview_unpack_now)
    val open: @Composable (Modifier) -> Unit = { modifier ->
        if (onOpenInExplorer != null) {
            CardActionButton(
                text = openLabel,
                onClick = onOpenInExplorer,
                filled = false,
                modifier = modifier.testTag("preview_open_in_explorer_button")
            )
        }
    }
    val extract: @Composable (Modifier) -> Unit = { modifier ->
        if (onExtractArchive != null) {
            CardActionButton(
                text = extractLabel,
                onClick = onExtractArchive,
                modifier = modifier.testTag("preview_unpack_button")
            )
        }
    }
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val roomForLabel = with(LocalDensity.current) { ((maxWidth - 10.dp) / 2 - BUTTON_SIDE_PADDING * 2).toPx() }
        val isStacked = onOpenInExplorer != null && onExtractArchive != null &&
            listOf(openLabel, extractLabel).any { measurer.measure(it, labelStyle, maxLines = 1).size.width > roomForLabel }
        if (isStacked) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                extract(Modifier)
                open(Modifier)
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (onOpenInExplorer != null) open(Modifier.weight(1f))
                if (onExtractArchive != null) extract(Modifier.weight(1f))
            }
        }
    }
}

private val BUTTON_SIDE_PADDING = 24.dp

@Composable
private fun ArchivePreviewRow(entry: ZipEntryInfo, filesInside: Int, onOpen: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val path = entry.path.trim('/')
    val folder = path.substringBeforeLast('/', "").substringAfterLast('/')
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !entry.isDirectory, onClick = onOpen)
            .heightIn(min = 60.dp)
            .padding(horizontal = 8.dp, vertical = 8.dp)
            .testTag("preview_entry_$path"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (entry.isDirectory) Icons.Default.Folder else Icons.AutoMirrored.Filled.InsertDriveFile,
            contentDescription = null,
            tint = muted,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = shortenMiddle(path.substringAfterLast('/'), 30),
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp),
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (entry.isEncrypted) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = muted,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            val percent = if (entry.compressedSize > 0L) entry.ratio.toInt() else 0
            Text(
                text = listOfNotNull(
                    if (entry.isDirectory) {
                        pluralStringResource(R.plurals.file_count, filesInside, filesInside)
                    } else {
                        StorageHelper.formatBytesForDisplay(entry.uncompressedSize)
                    },
                    // Photos and videos barely shrink, so only mention a saving worth reading.
                    if (!entry.isDirectory && percent >= MIN_NOTABLE_SAVING_PERCENT) {
                        stringResource(R.string.explorer_entry_smaller, percent)
                    } else {
                        null
                    },
                    folder.ifEmpty { null },
                    if (entry.isEncrypted) stringResource(R.string.explorer_entry_protected) else null
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, fontFeatureSettings = "tnum"),
                color = muted
            )
        }
    }
}

/** Files in each folder, subfolders included, keyed by the folder's path without outer slashes. */
internal fun countFilesPerFolder(entries: List<ZipEntryInfo>): Map<String, Int> {
    val counts = HashMap<String, Int>()
    for (entry in entries) {
        if (entry.isDirectory) continue
        var folder = entry.path.trim('/').substringBeforeLast('/', "")
        while (folder.isNotEmpty()) {
            counts[folder] = (counts[folder] ?: 0) + 1
            folder = folder.substringBeforeLast('/', "")
        }
    }
    return counts
}

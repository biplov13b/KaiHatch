package com.biplov.kaihatch.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.biplov.kaihatch.R
import com.biplov.kaihatch.data.FilePreviewData
import com.biplov.kaihatch.data.StorageHelper
import com.biplov.kaihatch.model.ExtractionProgress
import com.biplov.kaihatch.model.ExtractionStatus
import com.biplov.kaihatch.model.ZipEntryInfo
import com.biplov.kaihatch.ui.HatchViewModel
import com.biplov.kaihatch.ui.ScreenTab
import com.biplov.kaihatch.ui.components.ExpressiveCleanHeader
import com.biplov.kaihatch.ui.components.FileViewerDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ArchiveExplorerScreen(
    viewModel: HatchViewModel,
    topInsetPadding: androidx.compose.ui.unit.Dp = 0.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val exploringArchive by viewModel.exploringArchive.collectAsStateWithLifecycle()
    val exploringSafUri by viewModel.exploringSafUri.collectAsStateWithLifecycle()
    val exploringArchiveName by viewModel.exploringArchiveName.collectAsStateWithLifecycle()
    val allEntries by viewModel.explorerAllEntries.collectAsStateWithLifecycle()
    val currentFolderPath by viewModel.currentFolderPath.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedPaths by viewModel.selectedExplorerPaths.collectAsStateWithLifecycle()
    val archivePassword by viewModel.archivePassword.collectAsStateWithLifecycle()
    val extractionProgressState = viewModel.extractionProgress.collectAsStateWithLifecycle()
    val showPersistentFolderPrompt by viewModel.showPersistentFolderPrompt.collectAsStateWithLifecycle()

    var activeEntry by remember { mutableStateOf<ZipEntryInfo?>(null) }
    var activePreview by remember { mutableStateOf<FilePreviewData?>(null) }

    val destinationFolderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.onFolderPermissionGranted(uri)
        } else {
            viewModel.onFolderPickerCancelled()
        }
    }

    if (showPersistentFolderPrompt) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissPersistentFolderPrompt() },
            title = { Text(stringResource(R.string.dialog_persistent_folder_extract_title)) },
            text = { Text(stringResource(R.string.dialog_output_folder_explorer_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.onPersistentFolderPickerLaunched()
                        destinationFolderPickerLauncher.launch(null)
                    }
                ) {
                    Text(stringResource(R.string.dialog_persistent_folder_extract_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissPersistentFolderPrompt() }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    val hasOpenedArchive = exploringArchive != null || exploringSafUri != null
    val hasInternalBackState = activeEntry != null ||
        selectedPaths.isNotEmpty() ||
        searchQuery.isNotEmpty() ||
        currentFolderPath.isNotEmpty()

    BackHandler(enabled = hasInternalBackState) {
        when {
            activeEntry != null -> {
                activeEntry = null
                activePreview = null
            }
            selectedPaths.isNotEmpty() -> viewModel.clearExplorerSelection()
            searchQuery.isNotEmpty() -> viewModel.setSearchQuery("")
            currentFolderPath.isNotEmpty() -> viewModel.navigateUpFolder()
        }
    }

    if (activeEntry != null && activePreview != null && hasOpenedArchive) {
        val entryToExtract = activeEntry!!
        FileViewerDialog(
            previewData = activePreview!!,
            archiveEntry = entryToExtract,
            onResolveFileForAction = {
                StorageHelper.extractSingleArchiveEntry(
                    context = context,
                    archiveFile = exploringArchive,
                    safUri = exploringSafUri,
                    entry = entryToExtract,
                    destDir = StorageHelper.getTempDir(context),
                    password = archivePassword.ifEmpty { null }
                )
            },
            onDismiss = {
                activeEntry = null
                activePreview = null
            }
        )
    }

    // Filter entries based on folder or search (memoized to prevent redundant O(N) scans)
    val displayedEntries: List<ZipEntryInfo> = remember(allEntries, currentFolderPath, searchQuery) {
        if (searchQuery.isNotEmpty()) {
            allEntries.filter { it.name.contains(searchQuery, ignoreCase = true) || it.path.contains(searchQuery, ignoreCase = true) }
        } else {
            val normalizedFolder = currentFolderPath.trimStart('/')
            val itemsMap = mutableMapOf<String, ZipEntryInfo>()

            for (entry in allEntries) {
                val entryPath = entry.path.trimStart('/')
                if (normalizedFolder.isEmpty()) {
                    val topLevelName = entryPath.substringBefore('/')
                    val isDir = entryPath.contains('/') || entry.isDirectory
                    if (!itemsMap.containsKey(topLevelName)) {
                        itemsMap[topLevelName] = entry.copy(
                            name = topLevelName,
                            path = if (isDir) "$topLevelName/" else entry.path,
                            isDirectory = isDir
                        )
                    }
                } else if (entryPath.startsWith(normalizedFolder) && entryPath != normalizedFolder) {
                    val relative = entryPath.removePrefix(normalizedFolder).trimStart('/')
                    val directChild = relative.substringBefore('/')
                    val isDir = relative.contains('/') || entry.isDirectory
                    if (!itemsMap.containsKey(directChild)) {
                        itemsMap[directChild] = entry.copy(
                            name = directChild,
                            path = if (isDir) "$normalizedFolder$directChild/" else entry.path,
                            isDirectory = isDir
                        )
                    }
                }
            }
            itemsMap.values.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
        }
    }

    val totalFileCount = remember(allEntries) {
        allEntries.count { !it.isDirectory }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .padding(top = topInsetPadding + 8.dp)
    ) {
        Spacer(modifier = Modifier.height(4.dp))

        Row(verticalAlignment = Alignment.Top) {
            ExpressiveCleanHeader(
                title = stringResource(R.string.explorer_header_title),
                subtitle = if (hasOpenedArchive) {
                    StorageHelper.isolateLtr(shortenMiddle(exploringArchiveName)) + " · " +
                        pluralStringResource(R.plurals.file_count, totalFileCount, totalFileCount)
                } else {
                    stringResource(R.string.explorer_header_subtitle_default)
                },
                modifier = Modifier.weight(1f)
            )
            if (hasOpenedArchive) {
                RowIconButton(
                    icon = Icons.Default.Close,
                    contentDescription = stringResource(R.string.explorer_close_archive_cd),
                    onClick = { viewModel.closeExplorerArchive() },
                    modifier = Modifier.testTag("explorer_close_archive_button")
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (!hasOpenedArchive) {
            ExplorerMessage(
                icon = Icons.Outlined.Inventory2,
                title = stringResource(R.string.extract_empty_title),
                body = stringResource(R.string.explorer_empty_subtitle),
                modifier = Modifier.padding(top = 48.dp)
            )
        } else {
            TextField(
                value = searchQuery,
                onValueChange = { viewModel.setSearchQuery(it) },
                placeholder = { Text(stringResource(R.string.explorer_search_placeholder)) },
                leadingIcon = { Icon(imageVector = Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        RowIconButton(
                            icon = Icons.Default.Close,
                            contentDescription = stringResource(R.string.explorer_clear_search_cd),
                            onClick = { viewModel.setSearchQuery("") }
                        )
                    }
                },
                singleLine = true,
                shape = CircleShape,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unfocusedLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("explorer_search_input")
            )

            Spacer(modifier = Modifier.height(8.dp))

            ExplorerExtractionFeedbackBanner(
                extractionProgressState = extractionProgressState,
                onViewExtractedClick = { viewModel.switchTab(ScreenTab.EXTRACT) }
            )

            val isSearching = searchQuery.isNotEmpty()
            if (!isSearching && currentFolderPath.isNotEmpty()) {
                ExplorerPath(
                    folderPath = currentFolderPath,
                    onUp = { viewModel.navigateUpFolder() },
                    onOpenFolder = { viewModel.navigateToFolder(it) }
                )
            }

            val filesInView = remember(displayedEntries) { displayedEntries.filter { !it.isDirectory } }
            if (filesInView.isNotEmpty() || selectedPaths.isNotEmpty()) {
                val pathsInView = remember(filesInView) { filesInView.mapTo(HashSet()) { it.path } }
                val fileCount = pluralStringResource(R.plurals.file_count, filesInView.size, filesInView.size)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = when {
                            selectedPaths.isNotEmpty() -> stringResource(
                                R.string.explorer_selected_count,
                                selectedPaths.size,
                                // The selection can span folders, so then count it against the whole archive.
                                if (pathsInView.containsAll(selectedPaths)) filesInView.size else totalFileCount
                            )
                            isSearching -> stringResource(R.string.explorer_search_found, fileCount)
                            else -> fileCount
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (selectedPaths.isNotEmpty()) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selectedPaths.isNotEmpty()) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                    Row {
                        if (!selectedPaths.containsAll(pathsInView)) {
                            QuietTextButton(
                                text = stringResource(R.string.explorer_select_all),
                                onClick = { viewModel.selectAllInCurrentExplorerFolder(displayedEntries) },
                                modifier = Modifier.testTag("explorer_select_all_button")
                            )
                        }
                        if (selectedPaths.isNotEmpty()) {
                            QuietTextButton(
                                text = stringResource(R.string.explorer_invert_selection),
                                onClick = { viewModel.invertExplorerSelection(displayedEntries) },
                                modifier = Modifier.testTag("explorer_invert_selection_button")
                            )
                            QuietTextButton(
                                text = stringResource(R.string.explorer_clear_search_cd),
                                onClick = { viewModel.clearExplorerSelection() },
                                modifier = Modifier.testTag("explorer_clear_selection_button")
                            )
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 4.dp, bottom = 244.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (displayedEntries.isEmpty()) {
                    item(key = "explorer_empty_message") {
                        if (isSearching) {
                            ExplorerMessage(
                                title = stringResource(R.string.explorer_search_none, searchQuery),
                                body = stringResource(R.string.explorer_search_none_hint)
                            )
                        } else {
                            ExplorerMessage(title = stringResource(R.string.explorer_folder_empty))
                        }
                    }
                } else {
                    items(
                        count = displayedEntries.size,
                        key = { index -> displayedEntries[index].path },
                        contentType = { index -> if (displayedEntries[index].isDirectory) "dir" else "file" }
                    ) { index ->
                        val entry = displayedEntries[index]
                        ExplorerEntryRow(
                            entry = entry,
                            isChecked = entry.path in selectedPaths,
                            showFolder = isSearching,
                            filesInside = if (entry.isDirectory) {
                                remember(allEntries, entry.path) {
                                    val prefix = entry.path.trimStart('/').trimEnd('/') + "/"
                                    allEntries.count { !it.isDirectory && it.path.trimStart('/').startsWith(prefix) }
                                }
                            } else {
                                0
                            },
                            shape = RoundedCornerShape(
                                topStart = if (index == 0) 24.dp else 4.dp,
                                topEnd = if (index == 0) 24.dp else 4.dp,
                                bottomStart = if (index == displayedEntries.lastIndex) 24.dp else 4.dp,
                                bottomEnd = if (index == displayedEntries.lastIndex) 24.dp else 4.dp
                            ),
                            onToggle = { viewModel.toggleExplorerSelection(entry.path) },
                            onOpen = {
                                if (entry.isDirectory) {
                                    viewModel.navigateToFolder(entry.path)
                                } else {
                                    scope.launch {
                                        val preview = withContext(Dispatchers.IO) {
                                            StorageHelper.readArchiveEntryPreview(
                                                context = context,
                                                archiveFile = exploringArchive,
                                                safUri = exploringSafUri,
                                                entry = entry,
                                                password = archivePassword.ifEmpty { null }
                                            )
                                        }
                                        activeEntry = entry
                                        activePreview = preview
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

/** Centered note for an empty screen, folder or search. */
@Composable
private fun ExplorerMessage(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    body: String? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(40.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        if (body != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

/** Back button and tappable folder path, such as "All files › DCIM". */
@Composable
private fun ExplorerPath(folderPath: String, onUp: () -> Unit, onOpenFolder: (String) -> Unit) {
    val segments = remember(folderPath) { folderPath.split('/').filter { it.isNotEmpty() } }
    val pathState = rememberLazyListState()
    LaunchedEffect(folderPath) { pathState.scrollToItem(segments.size) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        RowIconButton(
            icon = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.action_back),
            onClick = onUp,
            modifier = Modifier.testTag("explorer_up_button")
        )
        LazyRow(
            state = pathState,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            item(key = "crumb_root") {
                ExplorerCrumb(stringResource(R.string.explorer_root_crumb), isCurrent = false) { onOpenFolder("") }
            }
            itemsIndexed(segments, key = { index, _ -> "crumb_$index" }) { index, name ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    ExplorerCrumb(name, isCurrent = index == segments.lastIndex) {
                        onOpenFolder(segments.take(index + 1).joinToString("/", postfix = "/"))
                    }
                }
            }
        }
    }
}

@Composable
private fun ExplorerCrumb(text: String, isCurrent: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = !isCurrent, onClick = onClick)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
            color = if (isCurrent) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1
        )
    }
}

@Composable
private fun ExplorerEntryRow(
    entry: ZipEntryInfo,
    isChecked: Boolean,
    showFolder: Boolean,
    filesInside: Int,
    shape: Shape,
    onToggle: () -> Unit,
    onOpen: () -> Unit
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        onClick = onOpen,
        shape = shape,
        color = if (isChecked) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                .compositeOver(MaterialTheme.colorScheme.surfaceContainer)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag("explorer_entry_${entry.name}")
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 64.dp)
                .padding(start = 4.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                if (entry.isDirectory) {
                    Icon(
                        imageVector = Icons.Default.Folder,
                        contentDescription = null,
                        tint = muted,
                        modifier = Modifier.size(24.dp)
                    )
                } else {
                    Checkbox(
                        checked = isChecked,
                        onCheckedChange = { onToggle() },
                        colors = CheckboxDefaults.colors(uncheckedColor = muted)
                    )
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = shortenMiddle(entry.name, 28),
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
                val facts = if (entry.isDirectory) {
                    pluralStringResource(R.plurals.file_count, filesInside, filesInside)
                } else {
                    val folder = entry.path.trim('/').substringBeforeLast('/', "").substringAfterLast('/')
                    val percent = if (entry.compressedSize > 0L) entry.ratio.toInt() else 0
                    listOfNotNull(
                        StorageHelper.formatBytesForDisplay(entry.uncompressedSize),
                        folder.takeIf { showFolder && it.isNotEmpty() },
                        when {
                            entry.isEncrypted -> stringResource(R.string.explorer_entry_protected)
                            // Photos and videos barely shrink, so only mention a saving worth reading.
                            !showFolder && percent >= MIN_NOTABLE_SAVING_PERCENT ->
                                stringResource(R.string.explorer_entry_smaller, percent)
                            else -> null
                        }
                    ).joinToString(" · ")
                }
                Text(
                    text = facts,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, fontFeatureSettings = "tnum"),
                    color = muted
                )
            }
            Icon(
                imageVector = if (entry.isDirectory) {
                    Icons.AutoMirrored.Filled.KeyboardArrowRight
                } else {
                    Icons.Outlined.Visibility
                },
                contentDescription = stringResource(
                    if (entry.isDirectory) R.string.explorer_open_directory_cd else R.string.explorer_preview_file_cd
                ),
                tint = muted,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

internal const val MIN_NOTABLE_SAVING_PERCENT = 5

@Composable
private fun ExplorerExtractionFeedbackBanner(
    extractionProgressState: State<ExtractionProgress>,
    onViewExtractedClick: () -> Unit
) {
    val status by remember {
        derivedStateOf { extractionProgressState.value.status }
    }
    val isExtracting = status == ExtractionStatus.ANALYZING ||
        status == ExtractionStatus.EXTRACTING ||
        status == ExtractionStatus.VERIFYING_CRC ||
        status == ExtractionStatus.TRUNCATING
    if (!isExtracting && status != ExtractionStatus.COMPLETED) return

    val progress = extractionProgressState.value
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .testTag("explorer_extraction_feedback_banner")
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 64.dp)
                .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isExtracting) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp)
            } else {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isExtracting) {
                        stringResource(
                            R.string.explorer_extracting_position,
                            (progress.completedEntries + 1).coerceAtMost(progress.totalEntries.coerceAtLeast(1)),
                            progress.totalEntries.coerceAtLeast(1)
                        )
                    } else {
                        stringResource(
                            R.string.explorer_extracted_files,
                            pluralStringResource(R.plurals.file_count, progress.totalEntries, progress.totalEntries)
                        )
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (isExtracting) {
                        val percent = "${(progress.overallProgressFraction * 100).toInt()}%"
                        if (progress.currentFileName.isEmpty()) {
                            percent
                        } else {
                            shortenMiddle(progress.currentFileName, 28) + " · " + percent
                        }
                    } else {
                        StorageHelper.formatBytesForDisplay(progress.bytesExtracted)
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            QuietTextButton(
                text = stringResource(R.string.explorer_view_files_button),
                onClick = onViewExtractedClick,
                modifier = Modifier.testTag("explorer_view_extracted_button")
            )
        }
    }
}

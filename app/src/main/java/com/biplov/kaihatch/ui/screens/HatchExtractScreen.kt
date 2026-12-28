package com.biplov.kaihatch.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.pluralStringResource
import com.biplov.kaihatch.engine.RarEntries
import com.biplov.kaihatch.model.PreExtractionStoragePlan
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import com.biplov.kaihatch.R
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.biplov.kaihatch.data.keptDamagedFilesText
import com.biplov.kaihatch.data.problemText
import com.biplov.kaihatch.data.readsEnglish
import com.biplov.kaihatch.data.shownReason
import com.biplov.kaihatch.model.UnpackProblem
import com.biplov.kaihatch.ui.components.PasswordVisibilityButton
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.biplov.kaihatch.data.ExtractedFileEntry
import com.biplov.kaihatch.data.ExtractedFolderEntry
import com.biplov.kaihatch.data.StorageHelper
import com.biplov.kaihatch.engine.ZipParser
import com.biplov.kaihatch.model.ArchiveSummary
import com.biplov.kaihatch.model.ExtractionProgress
import com.biplov.kaihatch.model.ExtractionStatus
import com.biplov.kaihatch.model.PlanModeVerdict
import com.biplov.kaihatch.model.VerificationLevel
import com.biplov.kaihatch.model.VerificationStatus
import com.biplov.kaihatch.ui.CompletedExtractionTarget
import com.biplov.kaihatch.ui.HatchViewModel
import com.biplov.kaihatch.ui.ScreenTab
import com.biplov.kaihatch.ui.components.ArchivePreviewerDialog
import com.biplov.kaihatch.ui.components.ExpressiveCleanHeader
import com.biplov.kaihatch.ui.components.ExpressiveGroupedCard
import com.biplov.kaihatch.ui.components.ExpressiveMotion
import com.biplov.kaihatch.ui.components.FileViewerDialog
import com.biplov.kaihatch.ui.components.HapticUtil
import com.biplov.kaihatch.ui.components.JournalTerminal
import com.biplov.kaihatch.ui.components.StorageGauge
import com.biplov.kaihatch.ui.components.groupPositionFor
import com.biplov.kaihatch.ui.theme.JetBrainsMonoFontFamily
import com.biplov.kaihatch.ui.theme.Spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val INLINE_ANIMATED_NODE_LIMIT = 30
private const val LARGE_FOLDER_HEAD_BATCH = 24
private const val MAX_CLOSING_VIEWPORT_NODES = 16

/** Scroll target that means the top of the list, where the result card is. */
private const val SCROLL_TO_RESULT = "result_card"

/**
 * Resolves the exact [ExtractedFolderEntry] associated with a completed extraction operation.
 *
 * Prioritizes canonical SAF document URIs / IDs and canonical local filesystem paths before
 * falling back to exact folder identity. Never falls back to `extractedFolders.firstOrNull()`,
 * returning `null` if the target output folder is not yet present in [extractedFolders].
 */
internal fun resolveTargetExtractedFolder(
    extractedFolders: List<ExtractedFolderEntry>,
    completedTarget: CompletedExtractionTarget?,
    fallbackOutputDirectory: String? = null
): ExtractedFolderEntry? {
    if (extractedFolders.isEmpty()) return null

    if (completedTarget != null) {
        if (!completedTarget.folderDocUriString.isNullOrEmpty() || !completedTarget.folderDocumentId.isNullOrEmpty()) {
            val bySaf = extractedFolders.firstOrNull { folder ->
                (!completedTarget.folderDocUriString.isNullOrEmpty() &&
                    folder.safUri?.toString() == completedTarget.folderDocUriString) ||
                    (!completedTarget.folderDocumentId.isNullOrEmpty() &&
                        folder.id == completedTarget.folderDocumentId)
            }
            if (bySaf != null) return bySaf
        }

        if (!completedTarget.canonicalDirPath.isNullOrEmpty() || !completedTarget.absoluteDirPath.isNullOrEmpty()) {
            val byPath = extractedFolders.firstOrNull { folder ->
                val localFile = folder.localFile
                val folderCanonical = folder.canonicalPath ?: localFile?.absolutePath
                (!completedTarget.canonicalDirPath.isNullOrEmpty() && (
                    folderCanonical == completedTarget.canonicalDirPath ||
                        folder.id == completedTarget.canonicalDirPath
                    )) ||
                    (!completedTarget.absoluteDirPath.isNullOrEmpty() && (
                        localFile?.absolutePath == completedTarget.absoluteDirPath ||
                            folder.id == completedTarget.absoluteDirPath
                        ))
            }
            if (byPath != null) return byPath
        }

        val outDir = completedTarget.outputDirectory
        if (!outDir.isNullOrEmpty()) {
            val byIdOrUri = extractedFolders.firstOrNull { folder ->
                folder.id == outDir || folder.safUri?.toString() == outDir
            }
            if (byIdOrUri != null) return byIdOrUri
        }

        val expectedName = completedTarget.folderName.ifEmpty { outDir?.substringAfterLast('/') ?: "" }
        if (expectedName.isNotEmpty()) {
            val byName = extractedFolders.firstOrNull { folder ->
                val folderCanonical = folder.canonicalPath ?: folder.localFile?.absolutePath
                val hasConflictingLocalPath = folder.localFile != null &&
                    !completedTarget.canonicalDirPath.isNullOrEmpty() &&
                    !folder.isSaf &&
                    folderCanonical != completedTarget.canonicalDirPath
                !hasConflictingLocalPath && folder.name == expectedName
            } ?: extractedFolders.firstOrNull { folder ->
                val folderCanonical = folder.canonicalPath ?: folder.localFile?.absolutePath
                val hasConflictingLocalPath = folder.localFile != null &&
                    !completedTarget.canonicalDirPath.isNullOrEmpty() &&
                    !folder.isSaf &&
                    folderCanonical != completedTarget.canonicalDirPath
                !hasConflictingLocalPath && folder.name.equals(expectedName, ignoreCase = true)
            }
            if (byName != null) return byName
        }

        return null
    }

    val outDir = fallbackOutputDirectory?.takeIf { it.isNotBlank() } ?: return null

    val byIdOrUri = extractedFolders.firstOrNull { folder ->
        folder.id == outDir || folder.safUri?.toString() == outDir
    }
    if (byIdOrUri != null) return byIdOrUri

    val byLocalPath = extractedFolders.firstOrNull { folder ->
        val localFile = folder.localFile ?: return@firstOrNull false
        val folderCanonical = folder.canonicalPath ?: localFile.absolutePath
        localFile.absolutePath == outDir || folderCanonical == outDir
    }
    if (byLocalPath != null) return byLocalPath

    val leafName = outDir.substringAfterLast('/')
    if (leafName.isNotEmpty()) {
        return extractedFolders.firstOrNull { it.name == leafName }
            ?: extractedFolders.firstOrNull { it.name.equals(leafName, ignoreCase = true) }
    }

    return null
}

/**
 * Determines whether [folder] is the single currently expanded folder.
 */
internal fun isExtractedFolderExpanded(
    folder: ExtractedFolderEntry,
    expandedFolderId: String?,
    allFolders: List<ExtractedFolderEntry>
): Boolean {
    if (expandedFolderId.isNullOrEmpty()) return false
    if (allFolders.any { it.id == expandedFolderId }) {
        return folder.id == expandedFolderId
    }
    val resolved = resolveTargetExtractedFolder(
        extractedFolders = allFolders,
        completedTarget = null,
        fallbackOutputDirectory = expandedFolderId
    )
    return resolved?.id == folder.id
}

internal enum class TreeNodeType {
    SUBFOLDER,
    FILE,
    EMPTY_SUBFOLDER_NOTICE
}

@androidx.compose.runtime.Immutable
internal data class VisibleExtractedTreeNode(
    val uniqueKey: String,
    val rootFolderId: String = "",
    val entry: ExtractedFileEntry?,
    val depth: Int,
    val nodeType: TreeNodeType,
    val isExpanded: Boolean = false,
    val isLoading: Boolean = false,
    val cachedChildCount: Int? = null,
    val parentSubfolderId: String = "",
    val parentFolderId: String = rootFolderId,
    val isClosing: Boolean = false
) {
    val contentType: String
        get() = nodeType.name
}

/**
 * Builds the flattened virtualized list of currently visible directory tree nodes for [rootFolder].
 * Only traverses into subfolders whose IDs are present in [expandedSubfolderIds] (plus a bounded
 * viewport slice for [closingSubfolderIds] during reverse collapse transitions), preserving
 * folders-first alphabetical ordering at every level without recursively loading unopened directories.
 */
internal fun buildVisibleExtractedTreeNodes(
    rootFolder: ExtractedFolderEntry,
    expandedSubfolderIds: Set<String>,
    subfolderCache: Map<String, List<ExtractedFileEntry>>,
    loadingSubfolderIds: Set<String> = emptySet(),
    closingSubfolderIds: Set<String> = emptySet(),
    isRootClosing: Boolean = false
): List<VisibleExtractedTreeNode> {
    if (rootFolder.children.isEmpty()) return emptyList()
    val result = ArrayList<VisibleExtractedTreeNode>(
        if (isRootClosing) minOf(rootFolder.children.size, MAX_CLOSING_VIEWPORT_NODES)
        else rootFolder.children.size + expandedSubfolderIds.size * 4
    )
    val visitedDirs = HashSet<String>()
    var totalClosingNodes = 0

    fun appendLevel(
        entries: List<ExtractedFileEntry>,
        depth: Int,
        parentId: String,
        parentClosing: Boolean
    ) {
        val sortedEntries = StorageHelper.sortExtractedEntries(entries)
        for (entry in sortedEntries) {
            if (parentClosing && totalClosingNodes >= MAX_CLOSING_VIEWPORT_NODES) break
            if (parentClosing) totalClosingNodes++

            if (entry.isDirectory) {
                val dirId = entry.id
                val isExpanded = !parentClosing && (dirId in expandedSubfolderIds)
                val isDirClosing = parentClosing || (!isExpanded && dirId in closingSubfolderIds)
                val isLoading = dirId in loadingSubfolderIds
                val cachedChildren = subfolderCache[dirId]
                result.add(
                    VisibleExtractedTreeNode(
                        uniqueKey = "node_${rootFolder.id}_$dirId",
                        rootFolderId = rootFolder.id,
                        entry = entry,
                        depth = depth,
                        nodeType = TreeNodeType.SUBFOLDER,
                        isExpanded = isExpanded,
                        isLoading = isLoading,
                        cachedChildCount = cachedChildren?.size,
                        parentFolderId = parentId,
                        isClosing = parentClosing
                    )
                )
                if ((isExpanded || isDirClosing) && visitedDirs.add(dirId)) {
                    if (cachedChildren != null) {
                        if (cachedChildren.isEmpty() && !isLoading) {
                            result.add(
                                VisibleExtractedTreeNode(
                                    uniqueKey = "empty_${rootFolder.id}_$dirId",
                                    rootFolderId = rootFolder.id,
                                    entry = null,
                                    depth = depth + 1,
                                    nodeType = TreeNodeType.EMPTY_SUBFOLDER_NOTICE,
                                    parentSubfolderId = dirId,
                                    parentFolderId = dirId,
                                    isClosing = isDirClosing
                                )
                            )
                        } else {
                            appendLevel(
                                entries = cachedChildren,
                                depth = depth + 1,
                                parentId = dirId,
                                parentClosing = isDirClosing
                            )
                        }
                    }
                }
            } else {
                result.add(
                    VisibleExtractedTreeNode(
                        uniqueKey = "node_${rootFolder.id}_${entry.id}",
                        rootFolderId = rootFolder.id,
                        entry = entry,
                        depth = depth,
                        nodeType = TreeNodeType.FILE,
                        parentFolderId = parentId,
                        isClosing = parentClosing
                    )
                )
            }
        }
    }

    appendLevel(
        entries = rootFolder.children,
        depth = 0,
        parentId = rootFolder.id,
        parentClosing = isRootClosing
    )
    return result
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HatchExtractScreen(
    viewModel: HatchViewModel,
    topInsetPadding: androidx.compose.ui.unit.Dp = 0.dp,
    modifier: Modifier = Modifier,
    isActive: Boolean = true
) {
    val context = LocalContext.current
    val view = LocalView.current

    val selectedFile by viewModel.selectedArchiveFile.collectAsStateWithLifecycle()
    val selectedSafUri by viewModel.selectedSafUri.collectAsStateWithLifecycle()
    val archiveSummary by viewModel.archiveSummary.collectAsStateWithLifecycle()
    val prefersHatchMode by viewModel.isHatchMode.collectAsStateWithLifecycle()
    val needsStandard = remember(archiveSummary) { archiveSummary?.let { RarEntries.needStandard(it.entries) } == true }
    val isHatchMode = prefersHatchMode && !needsStandard
    val archivePassword by viewModel.archivePassword.collectAsStateWithLifecycle()
    val progressState = viewModel.extractionProgress.collectAsStateWithLifecycle()
    val pendingResumeStates by viewModel.pendingResumeStates.collectAsStateWithLifecycle()
    val availableArchives by viewModel.availableArchives.collectAsStateWithLifecycle()
    val extractedFolders by viewModel.extractedFolders.collectAsStateWithLifecycle()
    val expandedSubfolderIds by viewModel.expandedSubfolderIds.collectAsStateWithLifecycle()
    val subfolderChildrenCache by viewModel.subfolderChildrenCache.collectAsStateWithLifecycle()
    val loadingSubfolderIds by viewModel.loadingSubfolderIds.collectAsStateWithLifecycle()
    val lastCompletedTarget by viewModel.lastCompletedTarget.collectAsStateWithLifecycle()
    val fileSizesCache by viewModel.fileSizesCache.collectAsStateWithLifecycle()
    val grantedFolder by viewModel.grantedFolder.collectAsStateWithLifecycle()
    val showPersistentFolderPrompt by viewModel.showPersistentFolderPrompt.collectAsStateWithLifecycle()
    val verificationState by viewModel.verificationState.collectAsStateWithLifecycle()
    val consoleLogsState = viewModel.consoleLogs.collectAsStateWithLifecycle()

    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val onPrimaryContainer = MaterialTheme.colorScheme.onPrimaryContainer
    val secondary = MaterialTheme.colorScheme.secondary
    val secondaryContainer = MaterialTheme.colorScheme.secondaryContainer
    val onSecondaryContainer = MaterialTheme.colorScheme.onSecondaryContainer

    val density = LocalDensity.current
    val scrollTopPaddingPx = remember(density) { with(density) { 12.dp.roundToPx() } }
    val lazyListState = rememberLazyListState()
    var showArchivePreviewer by remember { mutableStateOf(false) }
    var showPasswordField by remember(archiveSummary?.fileName, archiveSummary?.hasEncryptedEntries) {
        mutableStateOf(archiveSummary?.hasEncryptedEntries == true)
    }
    var showConsoleWhenIdle by remember(archiveSummary?.fileName) { mutableStateOf(false) }
    var archivePendingDelete by remember { mutableStateOf<java.io.File?>(null) }
    var showStorageComparison by remember(archiveSummary?.fileName) { mutableStateOf(false) }
    var showInPlaceConfirmDialog by remember { mutableStateOf(false) }
    var skipInPlaceConfirmSession by remember { mutableStateOf(false) }
    var expandedFolderPath by rememberSaveable { mutableStateOf<String?>(null) }
    var handledAutoExpandCompletionKey by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingScrollFolderId by rememberSaveable { mutableStateOf<String?>(null) }
    var viewingFileEntry by remember { mutableStateOf<ExtractedFileEntry?>(null) }
    var showDiagnosticLogDialog by remember { mutableStateOf(false) }
    var folderPendingDeletion by remember { mutableStateOf<ExtractedFolderEntry?>(null) }
    var filePendingDeletion by remember { mutableStateOf<ExtractedFileEntry?>(null) }

    // Unpacking in place consumes the archive, so every way to start it asks first
    val requestExtraction = {
        viewModel.refreshStorageWhenIdle()
        if (isHatchMode && !skipInPlaceConfirmSession && grantedFolder != null) {
            showInPlaceConfirmDialog = true
        } else {
            viewModel.startExtraction()
        }
    }

    val extractionStatus by remember {
        derivedStateOf { progressState.value.status }
    }
    val isExtractionRunning by remember {
        derivedStateOf { progressState.value.status.isActiveSession }
    }
    val completedOutputDirectory by remember {
        derivedStateOf { progressState.value.outputDirectory }
    }

    val resolvedExpandedFolderId: String? = remember(extractedFolders, expandedFolderPath) {
        val targetId = expandedFolderPath
        if (targetId.isNullOrEmpty()) {
            null
        } else if (extractedFolders.any { it.id == targetId }) {
            targetId
        } else {
            resolveTargetExtractedFolder(
                extractedFolders = extractedFolders,
                completedTarget = null,
                fallbackOutputDirectory = targetId
            )?.id
        }
    }

    val isScrollingExtractList by remember {
        derivedStateOf { lazyListState.isScrollInProgress }
    }
    LaunchedEffect(isScrollingExtractList) {
        com.biplov.kaihatch.ui.diagnostics.UiPerformanceMonitor.setInteractionActive(
            "scroll:extract",
            isScrollingExtractList
        )
    }
    LaunchedEffect(isExtractionRunning) {
        com.biplov.kaihatch.ui.diagnostics.UiPerformanceMonitor.setInteractionActive(
            "extract:active",
            isExtractionRunning
        )
    }

    // Pre-warm direct subfolders of the currently expanded root folder and any expanded subfolders
    // on Dispatchers.IO so tapping a subfolder starts its height transition immediately on frame 0.
    LaunchedEffect(resolvedExpandedFolderId, extractedFolders, expandedSubfolderIds, subfolderChildrenCache.keys) {
        val activeRoot = resolvedExpandedFolderId?.let { id ->
            extractedFolders.firstOrNull { it.id == id }
        }
        if (activeRoot != null) {
            viewModel.prefetchSubfolderChildren(activeRoot.children.filter { it.isDirectory })
        }
        expandedSubfolderIds.forEach { expandedSubId ->
            val cached = subfolderChildrenCache[expandedSubId]
            if (!cached.isNullOrEmpty()) {
                viewModel.prefetchSubfolderChildren(cached.filter { it.isDirectory })
            }
        }
    }

    val toggleRootFolderExpansion: (ExtractedFolderEntry, Boolean) -> Unit = { folder, currentlyExpanded ->
        com.biplov.kaihatch.ui.diagnostics.UiPerformanceMonitor.markEvent(
            "root_folder_toggle",
            "${folder.name}: ${if (currentlyExpanded) "collapse" else "expand"}"
        )
        if (currentlyExpanded) {
            expandedFolderPath = null
        } else {
            expandedFolderPath = folder.id
            viewModel.prefetchSubfolderChildren(folder.children.filter { it.isDirectory })
        }
    }

    val toggleSubfolderWithAnimation: (ExtractedFileEntry) -> Unit = { subfolderEntry ->
        com.biplov.kaihatch.ui.diagnostics.UiPerformanceMonitor.markEvent(
            "subfolder_toggle",
            subfolderEntry.name
        )
        viewModel.toggleSubfolderExpanded(subfolderEntry)
    }

    val completionKey by remember(lastCompletedTarget) {
        derivedStateOf {
            val p = progressState.value
            when {
                p.status != ExtractionStatus.COMPLETED -> null
                lastCompletedTarget != null -> {
                    val target = lastCompletedTarget!!
                    "target_${target.completionId}_${target.folderDocUriString.orEmpty()}_${target.canonicalDirPath.orEmpty()}_${target.outputDirectory.orEmpty()}"
                }
                !p.outputDirectory.isNullOrEmpty() -> {
                    "progress_${p.startTime}_${p.outputDirectory}"
                }
                else -> null
            }
        }
    }

    LaunchedEffect(completionKey, lastCompletedTarget, completedOutputDirectory, extractedFolders, extractionStatus) {
        if (extractionStatus == ExtractionStatus.COMPLETED &&
            completionKey != null &&
            handledAutoExpandCompletionKey != completionKey
        ) {
            val matched = resolveTargetExtractedFolder(
                extractedFolders = extractedFolders,
                completedTarget = lastCompletedTarget,
                fallbackOutputDirectory = completedOutputDirectory
            )
            if (matched != null) {
                viewModel.collapseAllSubfolders()
                expandedFolderPath = matched.id
                handledAutoExpandCompletionKey = completionKey
                // Without an open archive the result card is at the top, with the new folder right below it.
                pendingScrollFolderId = if (archiveSummary == null) SCROLL_TO_RESULT else matched.id
            }
        }
    }

    LaunchedEffect(pendingScrollFolderId, extractedFolders) {
        val targetId = pendingScrollFolderId ?: return@LaunchedEffect
        if (targetId == SCROLL_TO_RESULT) {
            lazyListState.animateScrollToItem(0)
            pendingScrollFolderId = null
            return@LaunchedEffect
        }
        val folderIdx = extractedFolders.indexOfFirst { it.id == targetId }
        if (folderIdx < 0) return@LaunchedEffect

        withFrameNanos { }
        val targetKey = "extracted_folder_header_$targetId"
        val existingInfo = lazyListState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == targetKey }
        val targetItemIndex = existingInfo?.index ?: (2 + folderIdx)
        runCatching {
            lazyListState.animateScrollToItem(
                index = targetItemIndex.coerceAtLeast(0),
                scrollOffset = -scrollTopPaddingPx
            )
        }
        pendingScrollFolderId = null
    }

    val changeArchivePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            StorageHelper.takePersistablePermission(context, uri)
            viewModel.selectSafUriZeroCopy(uri)
        }
    }

    val destinationFolderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.onFolderPermissionGranted(uri)
        } else {
            viewModel.onFolderPickerCancelled()
        }
    }

    if (showPersistentFolderPrompt && isActive) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissPersistentFolderPrompt() },
            title = {
                Text(
                    text = stringResource(R.string.dialog_persistent_folder_extract_title)
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.dialog_persistent_folder_extract_body)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.onPersistentFolderPickerLaunched()
                        destinationFolderPickerLauncher.launch(null)
                    },
                    modifier = Modifier.testTag("confirm_select_persistent_folder_button")
                ) {
                    Text(stringResource(R.string.dialog_persistent_folder_extract_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.dismissPersistentFolderPrompt() },
                    modifier = Modifier.testTag("cancel_persistent_folder_prompt_button")
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
            modifier = Modifier.testTag("persistent_folder_prompt_dialog")
        )
    }

    if (showDiagnosticLogDialog) {
        DiagnosticLogDialog(
            progress = progressState.value,
            archiveSummary = archiveSummary,
            consoleLogs = consoleLogsState.value,
            onClearLogs = { viewModel.clearConsoleLogs() },
            onDismiss = { showDiagnosticLogDialog = false }
        )
    }

    if (showArchivePreviewer && archiveSummary != null) {
        ArchivePreviewerDialog(
            summary = archiveSummary!!,
            archiveFile = selectedFile,
            safUri = selectedSafUri,
            password = archivePassword.ifEmpty { null },
            onOpenInExplorer = {
                if (selectedFile != null) {
                    viewModel.openArchiveInExplorer(selectedFile!!)
                } else if (selectedSafUri != null) {
                    viewModel.openSafUriInExplorer(selectedSafUri!!)
                }
            },
            onExtractArchive = requestExtraction,
            onDismiss = { showArchivePreviewer = false }
        )
    }

    if (viewingFileEntry != null) {
        val targetEntry = viewingFileEntry!!
        FileViewerDialog(
            fileName = targetEntry.name,
            sizeBytes = targetEntry.sizeBytes,
            loadPreview = {
                if (targetEntry.safUri != null) {
                    StorageHelper.readSafDocumentPreview(
                        context,
                        targetEntry.safUri,
                        targetEntry.name,
                        targetEntry.sizeBytes
                    )
                } else {
                    StorageHelper.readFilePreview(targetEntry.localFile ?: File(targetEntry.name))
                }
            },
            onResolveFileForAction = targetEntry.localFile?.let { file -> { file } },
            onDismiss = { viewingFileEntry = null }
        )
    }

    folderPendingDeletion?.let { folder ->
        DeleteConfirmDialog(
            name = folder.name,
            body = stringResource(
                R.string.dialog_delete_folder_count_body,
                folder.totalFileCount.coerceAtLeast(folder.children.size),
                StorageHelper.formatBytesForDisplay(folder.totalSizeBytes)
            ),
            onConfirm = {
                folderPendingDeletion = null
                if (expandedFolderPath == folder.id) {
                    expandedFolderPath = null
                }
                viewModel.deleteExtractedFolder(folder)
            },
            onDismiss = { folderPendingDeletion = null }
        )
    }

    filePendingDeletion?.let { entry ->
        DeleteConfirmDialog(
            name = entry.name,
            body = stringResource(
                if (entry.isDirectory) R.string.dialog_delete_folder_plain_body else R.string.dialog_delete_file_plain_body
            ),
            onConfirm = {
                filePendingDeletion = null
                viewModel.deleteExtractedFile(entry)
            },
            onDismiss = { filePendingDeletion = null }
        )
    }

    if (showInPlaceConfirmDialog && archiveSummary != null) {
        AlertDialog(
            onDismissRequest = { showInPlaceConfirmDialog = false },
            title = { Text(stringResource(R.string.dialog_inplace_confirm_title)) },
            text = {
                val plan = archiveSummary!!.storagePlan
                Text(
                    listOfNotNull(
                        stringResource(R.string.dialog_inplace_confirm_body, archiveSummary!!.fileName),
                        shortSpaceWarning(plan, archiveSummary!!.fileName)
                    ).joinToString("\n\n")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showInPlaceConfirmDialog = false
                        skipInPlaceConfirmSession = true
                        viewModel.startExtraction()
                    },
                    modifier = Modifier.testTag("confirm_in_place_extract_button")
                ) {
                    Text(stringResource(R.string.dialog_inplace_use_inplace))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showInPlaceConfirmDialog = false
                        viewModel.setHatchMode(false)
                    },
                    modifier = Modifier.testTag("switch_to_standard_from_dialog_button")
                ) {
                    Text(
                        text = stringResource(R.string.dialog_inplace_use_standard),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            },
            modifier = Modifier.testTag("in_place_destructive_confirm_dialog")
        )
    }

    // Prebuild level-0 preview nodes for small folders once when extractedFolders changes,
    // so subfolder toggles inside the active folder never rebuild non-expanded folders.
    val collapsedPreviewNodesByFolderId = remember(extractedFolders) {
        extractedFolders.associate { folder ->
            folder.id to if (folder.children.isNotEmpty() && folder.children.size <= INLINE_ANIMATED_NODE_LIMIT) {
                buildVisibleExtractedTreeNodes(
                    rootFolder = folder,
                    expandedSubfolderIds = emptySet(),
                    subfolderCache = emptyMap(),
                    loadingSubfolderIds = emptySet()
                )
            } else {
                emptyList()
            }
        }
    }

    val activeExpandedFolderNodes = remember(
        extractedFolders,
        resolvedExpandedFolderId,
        expandedSubfolderIds,
        subfolderChildrenCache,
        loadingSubfolderIds
    ) {
        val activeFolder = resolvedExpandedFolderId?.let { targetId ->
            extractedFolders.firstOrNull { it.id == targetId }
        }
        if (activeFolder != null && activeFolder.children.isNotEmpty()) {
            com.biplov.kaihatch.ui.diagnostics.UiPerformanceMonitor.traceSection("buildVisibleExtractedTreeNodes") {
                buildVisibleExtractedTreeNodes(
                    rootFolder = activeFolder,
                    expandedSubfolderIds = expandedSubfolderIds,
                    subfolderCache = subfolderChildrenCache,
                    loadingSubfolderIds = loadingSubfolderIds
                )
            }
        } else {
            emptyList()
        }
    }

    archivePendingDelete?.let { archive ->
        DeleteConfirmDialog(
            name = archive.name,
            body = stringResource(
                R.string.dialog_delete_archive_body,
                StorageHelper.formatBytesForDisplay(fileSizesCache[archive.absolutePath] ?: 0L)
            ),
            onConfirm = {
                archivePendingDelete = null
                viewModel.deleteArchive(archive)
            },
            onDismiss = { archivePendingDelete = null },
            modifier = Modifier.testTag("delete_archive_confirm_dialog")
        )
    }

    LazyColumn(
        state = lazyListState,
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = topInsetPadding + 8.dp, bottom = 244.dp)
    ) {
        item(key = "top_extraction_controls", contentType = "top_controls") {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
        Column {
            Spacer(modifier = Modifier.height(4.dp))
            ExpressiveCleanHeader(
                badgeText = "",
                title = stringResource(R.string.extract_header_title),
                subtitle = stringResource(R.string.extract_header_subtitle)
            )
        }

        // How the last run ended comes first, so it is never hidden below an open archive
        val endedArchiveName by remember { derivedStateOf { progressState.value.archiveName } }
        val hasResumeCard = pendingResumeStates.any { it.archiveName == endedArchiveName }

        if (extractionStatus == ExtractionStatus.CANCELLED) {
            ExtractionStoppedCard(
                progress = progressState.value,
                hasResumeCard = hasResumeCard,
                onDismiss = { viewModel.dismissExtractionStatusCard() }
            )
        }

        if (extractionStatus == ExtractionStatus.ERROR) {
            ExtractionErrorCard(
                progressState = progressState,
                consoleLogsState = consoleLogsState,
                archiveSummary = archiveSummary,
                hasResumeCard = hasResumeCard,
                onDismissError = { viewModel.dismissExtractionStatusCard() },
                onClearLogs = { viewModel.clearConsoleLogs() },
                onShowDiagnostics = { showDiagnosticLogDialog = true }
            )
        }

        // Crash-Safe Interrupted Extraction Resume Cards (.hatchstate.json)
        if (pendingResumeStates.isNotEmpty() && !isExtractionRunning) {
            pendingResumeStates.forEachIndexed { idx, resumeState ->
                val recoveryCard = remember(resumeState, context) {
                    val resumeElig = com.biplov.kaihatch.data.ResumeJournalManager.assessResumeEligibility(resumeState, context)
                    val restoreElig = com.biplov.kaihatch.data.ResumeJournalManager.assessRestoreEligibility(resumeState, context)
                    com.biplov.kaihatch.ui.resolveRecoveryCardState(
                        resumeState = resumeState,
                        resumeEligibility = resumeElig,
                        restoreEligibility = restoreElig
                    )
                }
                val isUnavailableCard = recoveryCard.kind == com.biplov.kaihatch.ui.RecoveryCardKind.UNAVAILABLE
                val cardBg = MaterialTheme.colorScheme.surfaceContainer
                val cardFg = MaterialTheme.colorScheme.onSurface
                val cardMuted = MaterialTheme.colorScheme.onSurfaceVariant
                val cardIcon = when {
                    recoveryCard.isEverythingUnpacked -> Icons.Default.CheckCircle
                    isUnavailableCard -> Icons.Default.ErrorOutline
                    else -> Icons.Default.Warning
                }
                val cardIconTint = when {
                    recoveryCard.isEverythingUnpacked -> MaterialTheme.colorScheme.primary
                    isUnavailableCard -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.tertiary
                }
                val cardTitle = if (recoveryCard.isEverythingUnpacked) {
                    stringResource(R.string.extract_completed_title)
                } else when (recoveryCard.kind) {
                    com.biplov.kaihatch.ui.RecoveryCardKind.BOTH_AVAILABLE ->
                        stringResource(R.string.extract_resume_ready_title)
                    com.biplov.kaihatch.ui.RecoveryCardKind.RESUME_ONLY ->
                        stringResource(R.string.extract_resume_ready_title)
                    com.biplov.kaihatch.ui.RecoveryCardKind.RESTORE_ONLY ->
                        stringResource(R.string.extract_resume_ready_title)
                    com.biplov.kaihatch.ui.RecoveryCardKind.RESTORE_PENDING ->
                        stringResource(R.string.extract_restore_pending_title)
                    com.biplov.kaihatch.ui.RecoveryCardKind.UNAVAILABLE ->
                        stringResource(R.string.extract_recovery_unavailable_title)
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("resume_journal_card_$idx"),
                    shape = RoundedCornerShape(24.dp),
                    color = cardBg
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        val restoreSubtitle = when {
                            recoveryCard.isPendingRestoreRetry ->
                                stringResource(R.string.extract_restore_retry_subtitle, recoveryCard.restoreFilesCount)
                            recoveryCard.pendingDeflateTailSwapEntryPath != null ->
                                stringResource(
                                    R.string.extract_restore_finish_entry_then_zip_subtitle,
                                    recoveryCard.restoreFilesCount
                                )
                            else ->
                                stringResource(R.string.extract_restore_remaining_zip_subtitle, recoveryCard.restoreFilesCount)
                        }
                        val remainingText = stringResource(
                            R.string.extract_resume_ready_subtitle,
                            resumeState.archiveName,
                            recoveryCard.remainingFilesCount,
                            resumeState.totalFiles
                        )
                        val cardSubtitle = when {
                            recoveryCard.isEverythingUnpacked -> resumeState.archiveName
                            recoveryCard.showResumeButton && resumeState.bytesReclaimedSoFar > 0L ->
                                remainingText + " · " + stringResource(
                                    R.string.extract_resume_button_subtitle,
                                    StorageHelper.formatBytesForDisplay(resumeState.bytesReclaimedSoFar)
                                )
                            !recoveryCard.showResumeButton && recoveryCard.showRestoreButton ->
                                "${resumeState.archiveName} · $restoreSubtitle"
                            else -> remainingText
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = cardIcon,
                                contentDescription = null,
                                tint = cardIconTint,
                                modifier = Modifier.size(24.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = cardTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = cardFg,
                                    modifier = Modifier.testTag("recovery_card_title_$idx")
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = cardSubtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cardMuted
                                )
                                // The app may have closed before it could name the damaged files
                                val damagedNote = remember(resumeState, isUnavailableCard, context) {
                                    if (!isUnavailableCard) return@remember null
                                    val kept = com.biplov.kaihatch.data.ResumeJournalManager
                                        .loadDamagedCopies(resumeState.stateFilePath).keys
                                    keptDamagedFilesText(context, kept)
                                }
                                if (damagedNote != null) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = damagedNote,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = cardFg,
                                        modifier = Modifier.testTag("recovery_damaged_note_$idx")
                                    )
                                }
                            }

                            IconButton(
                                onClick = { viewModel.dismissResumeState(resumeState) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("dismiss_resume_state_button_$idx")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.extract_resume_dismiss_cd),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        if (recoveryCard.showResumeButton) {
                            Spacer(modifier = Modifier.height(16.dp))
                            CardActionButton(
                                text = stringResource(R.string.extract_resume_button_title),
                                icon = Icons.Default.Restore,
                                onClick = { viewModel.resumeInterruptedTask(resumeState) },
                                modifier = Modifier.testTag("resume_interrupted_button_$idx")
                            )
                        }

                        if (recoveryCard.showRestoreButton) {
                            Spacer(modifier = Modifier.height(if (recoveryCard.showResumeButton) 8.dp else 16.dp))
                            CardActionButton(
                                text = stringResource(
                                    when {
                                        recoveryCard.isPendingRestoreRetry -> R.string.extract_restore_retry_title
                                        recoveryCard.showResumeButton -> R.string.extract_restore_instead
                                        else -> R.string.extract_restore_remaining_zip_title
                                    }
                                ),
                                onClick = { viewModel.restoreInterruptedZip(resumeState) },
                                filled = !recoveryCard.showResumeButton,
                                modifier = Modifier.testTag("restore_remaining_zip_button_$idx")
                            )
                            if (recoveryCard.isPendingRestoreRetry) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = stringResource(R.string.extract_restore_pending_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cardMuted,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("recovery_pending_restore_hint_$idx")
                                )
                            }
                        }

                        if (!recoveryCard.secondaryReason.isNullOrBlank() && context.readsEnglish()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = recoveryCard.secondaryReason,
                                style = MaterialTheme.typography.bodySmall,
                                color = cardMuted,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("recovery_secondary_reason_$idx")
                            )
                        }

                        if (isUnavailableCard && !recoveryCard.unavailableReason.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = when {
                                    recoveryCard.isEverythingUnpacked -> stringResource(R.string.extract_recovery_all_unpacked)
                                    context.readsEnglish() -> recoveryCard.unavailableReason
                                    else -> stringResource(R.string.extract_recovery_unavailable_body)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = cardFg,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("unrecoverable_resume_reason_$idx")
                            )
                        }

                        if (recoveryCard.isSafDirectPosixLimitation) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.extract_recovery_saf_limitation_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = cardMuted,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("recovery_saf_limitation_note_$idx")
                            )
                        }
                    }
                }
            }
        }

        // STATE 1: No file selected -> Show Live Log Console directly on Extract Tab
        if (archiveSummary == null && !isExtractionRunning && extractionStatus != ExtractionStatus.COMPLETED && extractionStatus != ExtractionStatus.ERROR) {
            if (pendingResumeStates.isEmpty()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("no_archive_open_message"),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp)) {
                        Icon(
                            imageVector = Icons.Default.Archive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.extract_empty_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.extract_empty_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            if (showConsoleWhenIdle) {
                StandbyJournalConsoleSection(
                    consoleLogsState = consoleLogsState,
                    onDismiss = { showConsoleWhenIdle = false },
                    onClearLogs = { viewModel.clearConsoleLogs() }
                )
            } else {
                IdleLogsTogglePill(
                    consoleLogsState = consoleLogsState,
                    onShowConsole = { showConsoleWhenIdle = true }
                )
            }
        }

        // STATE 2: File selected -> Clean Two-Layer Extraction Flow
        if (archiveSummary != null) {
            val summary = archiveSummary!!
            val standardPeakBytes = summary.storagePlan?.standardTotalPeakBytes ?: summary.standardPeakSpaceRequired
            val hatchPeakBytes = maxOf(
                summary.storagePlan?.hatchTotalPeakBytes ?: summary.hatchPeakSpaceRequired,
                summary.fileSizeBytes,
                summary.uncompressedSizeBytes
            )
            val consistentSavedText = remember(standardPeakBytes, hatchPeakBytes) {
                StorageHelper.formatConsistentSavedBytes(standardPeakBytes, hatchPeakBytes)
            }

            if (!isExtractionRunning) {
                // 1. Selected Archive Card
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("selected_archive_card"),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    // Header Row: Archive Icon + Name + Clean Metadata
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Archive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = shortenMiddle(summary.fileName),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(
                                    R.string.extract_selected_archive_meta,
                                    summary.fileCount,
                                    StorageHelper.formatBytesForDisplay(summary.fileSizeBytes),
                                    summary.format.extension.uppercase()
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // File Management Controls: "Change Archive" + Subtle Non-Destructive "Clear"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { changeArchivePickerLauncher.launch(arrayOf("*/*")) },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("change_selected_archive_button")
                        ) {
                            Text(
                                text = stringResource(R.string.extract_change_archive),
                                style = MaterialTheme.typography.titleSmall,
                                textAlign = TextAlign.Center
                            )
                        }

                        OutlinedButton(
                            onClick = { viewModel.deselectArchive() },
                            shape = CircleShape,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dismiss_selected_archive_pill")
                        ) {
                            Text(
                                text = stringResource(R.string.extract_clear_selection),
                                style = MaterialTheme.typography.titleSmall,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                    // "Browse archive contents" row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showArchivePreviewer = true }
                            .heightIn(min = 48.dp)
                            .testTag("open_archive_previewer_button"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.extract_browse_contents),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = stringResource(R.string.extract_browse_contents),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Verify first: Quick check and Full verify, side by side
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("verify_before_hatch_panel")
                    ) {
                        SectionLabel(
                            text = stringResource(R.string.verify_before_hatch_title),
                            modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            VerifyOptionTile(
                                title = stringResource(R.string.verify_quick_check_label),
                                subtitle = stringResource(R.string.verify_quick_check_subtitle),
                                status = verificationState.pillStatusFor(VerificationLevel.QUICK_CHECK),
                                enabled = !verificationState.isRunning,
                                statusTag = "verify_quick_check_status_indicator",
                                onClick = { viewModel.startArchiveVerification(VerificationLevel.QUICK_CHECK) },
                                onCancel = { viewModel.cancelArchiveVerification() },
                                onSeeLogs = { showConsoleWhenIdle = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .testTag("verify_quick_check_button")
                            )
                            VerifyOptionTile(
                                title = stringResource(R.string.verify_full_verify_label),
                                subtitle = stringResource(R.string.verify_full_verify_subtitle),
                                status = verificationState.pillStatusFor(VerificationLevel.FULL_VERIFY),
                                enabled = !verificationState.isRunning,
                                statusTag = "verify_full_verify_status_indicator",
                                onClick = { viewModel.startArchiveVerification(VerificationLevel.FULL_VERIFY) },
                                onCancel = { viewModel.cancelArchiveVerification() },
                                onSeeLogs = { showConsoleWhenIdle = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .testTag("verify_full_integrity_button")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // 5. Secondary Utility Chips: Password, Logs
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            QuietChip(
                                icon = Icons.Default.Lock,
                                text = if (archivePassword.isNotEmpty()) {
                                    stringResource(R.string.extract_password_set)
                                } else {
                                    stringResource(R.string.extract_password_label)
                                },
                                onClick = { showPasswordField = !showPasswordField },
                                modifier = Modifier.testTag("toggle_password_button")
                            )

                        }

                        if (!showConsoleWhenIdle && !isExtractionRunning && extractionStatus != ExtractionStatus.COMPLETED) {
                            IdleLogsTogglePill(
                                consoleLogsState = consoleLogsState,
                                onShowConsole = { showConsoleWhenIdle = true }
                            )
                        }
                    }

                    if (showPasswordField) {
                        val applyAndClosePassword = {
                            if (archivePassword.isEmpty()) {
                                viewModel.setArchivePassword("")
                            } else {
                                viewModel.setArchivePassword(archivePassword)
                            }
                            showPasswordField = false
                        }

                        var passwordVisible by remember { mutableStateOf(false) }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = archivePassword,
                            onValueChange = { viewModel.setArchivePassword(it) },
                            label = { Text(stringResource(R.string.extract_decryption_password_label)) },
                            leadingIcon = {
                                Icon(imageVector = Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            },
                            trailingIcon = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    PasswordVisibilityButton(passwordVisible) { passwordVisible = !passwordVisible }
                                    TextButton(
                                        onClick = applyAndClosePassword,
                                        modifier = Modifier
                                            .padding(end = Spacing.xs)
                                            .testTag("apply_password_button")
                                    ) {
                                        Text(
                                            text = stringResource(R.string.extract_password_ok),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            },
                            visualTransformation = if (passwordVisible) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(onDone = { applyAndClosePassword() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("extract_password_input"),
                            shape = RoundedCornerShape(18.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                focusedBorderColor = primary,
                                unfocusedBorderColor = Color.Transparent,
                                focusedLabelColor = primary,
                                unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                }
            }

            // Expandable Logs Console when user taps "Logs (N)" while IDLE
            IdleExpandedJournalConsole(
                consoleLogsState = consoleLogsState,
                visible = showConsoleWhenIdle && !isExtractionRunning && extractionStatus != ExtractionStatus.COMPLETED,
                onDismiss = { showConsoleWhenIdle = false },
                onClearLogs = { viewModel.clearConsoleLogs() }
            )

            // 2. Extraction Method Section ("In-Place Extraction" vs "Standard Extraction")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel(
                    text = stringResource(R.string.extract_method_header),
                    modifier = Modifier.padding(top = 4.dp)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .selectableGroup()
                        .testTag("hatch_mode_switch"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExtractionMethodCard(
                        icon = Icons.Default.Bolt,
                        title = stringResource(R.string.extract_method_inplace_title),
                        subtitle = stringResource(R.string.extract_method_inplace_subtitle),
                        selected = isHatchMode,
                        onClick = { viewModel.setHatchMode(true) },
                        enabled = !needsStandard,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    ExtractionMethodCard(
                        icon = Icons.Default.ContentCopy,
                        title = stringResource(R.string.extract_method_standard_title),
                        subtitle = stringResource(R.string.extract_method_standard_subtitle),
                        selected = !isHatchMode,
                        onClick = { viewModel.setHatchMode(false) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }

                if (needsStandard) {
                    Text(
                        text = stringResource(
                            R.string.extract_rar_standard_only,
                            stringResource(R.string.extract_method_standard_title)
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .testTag("rar_standard_only_note")
                    )
                }

                // Explicit P0 Destructive Behavior Notice when In-Place Extraction is selected
                if (isHatchMode) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f))
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("in_place_destructive_notice"),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.extract_inplace_destructive_notice),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Pre-Extraction Storage Planner Warnings & SAF Telemetry Notice
            val storagePlan = summary.storagePlan
            val planIsReliable = storagePlan?.isDestinationCapacityReliable == true
            val freeBytes = storagePlan?.destinationFreeBytes ?: 0L
            val hatchVerdict = storagePlan?.hatchVerdict
            val selectedVerdict = if (isHatchMode && hatchVerdict != PlanModeVerdict.UNSUPPORTED_MODE) {
                hatchVerdict
            } else {
                storagePlan?.standardVerdict
            }
            val selectedNeedBytes = if (isHatchMode && hatchVerdict != PlanModeVerdict.UNSUPPORTED_MODE) {
                storagePlan?.hatchPeakAdditionalBytes ?: 0L
            } else {
                storagePlan?.standardPeakAdditionalBytes ?: 0L
            }
            val canSwitchToInPlace = !isHatchMode && hatchVerdict == PlanModeVerdict.FITS_SAFELY

            if (storagePlan != null && !planIsReliable) {
                if (grantedFolder != null) {
                    StorageNotice(
                        icon = Icons.Default.ErrorOutline,
                        iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        title = stringResource(R.string.extract_unknown_saf_capacity_title),
                        body = stringResource(R.string.extract_unknown_saf_capacity_body),
                        modifier = Modifier.testTag("unknown_saf_capacity_banner")
                    )
                }
            } else if (selectedVerdict == PlanModeVerdict.INSUFFICIENT_SPACE && canSwitchToInPlace) {
                StorageNotice(
                    icon = Icons.Default.Warning,
                    iconTint = MaterialTheme.colorScheme.tertiary,
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
                    title = stringResource(R.string.extract_low_storage_warning_title),
                    body = stringResource(
                        R.string.extract_low_storage_warning_body,
                        StorageHelper.formatBytesForDisplay(selectedNeedBytes),
                        StorageHelper.formatBytesForDisplay(freeBytes)
                    ),
                    actionLabel = stringResource(R.string.extract_low_storage_use_inplace),
                    onAction = { viewModel.setHatchMode(true) },
                    modifier = Modifier.testTag("low_storage_warning_banner")
                )
            } else if (selectedVerdict == PlanModeVerdict.INSUFFICIENT_SPACE) {
                StorageNotice(
                    icon = Icons.Default.ErrorOutline,
                    iconTint = MaterialTheme.colorScheme.error,
                    containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                    title = stringResource(R.string.extract_insufficient_storage_both_title),
                    body = stringResource(
                        R.string.extract_insufficient_storage_both_body,
                        StorageHelper.formatBytesForDisplay(selectedNeedBytes),
                        StorageHelper.formatBytesForDisplay(storagePlan?.safetyReserveBytes ?: 0L),
                        StorageHelper.formatBytesForDisplay(freeBytes)
                    ),
                    modifier = Modifier.testTag("insufficient_storage_both_modes_banner")
                )
            } else if (selectedVerdict == PlanModeVerdict.TIGHT) {
                StorageNotice(
                    icon = Icons.Default.Warning,
                    iconTint = MaterialTheme.colorScheme.tertiary,
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
                    title = stringResource(R.string.extract_tight_title),
                    body = stringResource(
                        R.string.extract_tight_body,
                        StorageHelper.formatBytesForDisplay(selectedNeedBytes),
                        StorageHelper.formatBytesForDisplay(freeBytes)
                    ),
                    actionLabel = if (canSwitchToInPlace) {
                        stringResource(R.string.extract_low_storage_use_inplace)
                    } else {
                        null
                    },
                    onAction = { viewModel.setHatchMode(true) },
                    modifier = Modifier.testTag("tight_storage_banner")
                )
            }

            // 3. Destination & Estimated Storage Saved Card + Primary "Extract Archive" CTA (when idle)
            if (!isExtractionRunning) {
                val formattedDestinationPath = if (grantedFolder != null) {
                    val cleanBase = grantedFolder!!.readablePath
                        .removePrefix("Internal Storage / ")
                        .trim()
                        .ifEmpty { grantedFolder!!.displayName }
                    stringResource(R.string.extract_destination_path_format, cleanBase)
                } else {
                    stringResource(R.string.extract_destination_select_prompt)
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("extraction_destination_card"),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Folder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(
                                        if (grantedFolder != null) {
                                            R.string.extract_destination_label
                                        } else {
                                            R.string.extract_destination_unset_label
                                        }
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = formattedDestinationPath,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            TextButton(
                                onClick = { destinationFolderPickerLauncher.launch(null) },
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Text(
                                    text = if (grantedFolder != null) {
                                        stringResource(R.string.extract_destination_change)
                                    } else {
                                        stringResource(R.string.onboarding_destination_choose)
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = if (isHatchMode) {
                                    stringResource(R.string.extract_estimated_storage_saved)
                                } else {
                                    stringResource(R.string.extract_estimated_peak_storage)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = Spacing.sm)
                                    .alignByBaseline()
                            )
                            Text(
                                text = withSmallUnit(
                                    if (isHatchMode) consistentSavedText else StorageHelper.formatBytesForDisplay(standardPeakBytes)
                                ),
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontSize = 22.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.alignByBaseline()
                            )
                        }
                    }
                }

                // 4. Dominant Primary Action Button (replaces duplicate bottom button)
                CardActionButton(
                    text = if (isHatchMode) {
                        stringResource(R.string.extract_start_inplace_button)
                    } else {
                        stringResource(R.string.extract_start_standard_button)
                    },
                    icon = if (isHatchMode) Icons.Default.Bolt else Icons.Default.PlayArrow,
                    onClick = requestExtraction,
                    minHeight = 56.dp,
                    modifier = Modifier.testTag("start_extraction_button")
                )

                // 5. Layer 2: Collapsible "View detailed storage comparison" Toggle (hidden during active extraction)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { showStorageComparison = !showStorageComparison }
                        .heightIn(min = 48.dp)
                        .testTag("toggle_storage_comparison_button"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (showStorageComparison) {
                            stringResource(R.string.extract_hide_storage_comparison)
                        } else {
                            stringResource(R.string.extract_view_storage_comparison)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    val storageChevronRotationState = animateFloatAsState(
                        targetValue = if (showStorageComparison) 180f else 0f,
                        animationSpec = ExpressiveMotion.AccordionFloatSpring,
                        label = "storage_comparison_chevron"
                    )
                    Icon(
                        imageVector = Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(18.dp)
                            .graphicsLayer { rotationZ = storageChevronRotationState.value }
                    )
                }
                AnimatedVisibility(
                    visible = showStorageComparison,
                    enter = ExpressiveMotion.AccordionEnterTransition,
                    exit = ExpressiveMotion.AccordionExitTransition
                ) {
                    StorageGauge(
                        archiveBytes = summary.fileSizeBytes,
                        uncompressedBytes = summary.uncompressedSizeBytes,
                        isHatchMode = isHatchMode,
                        deviceFreeBytes = summary.deviceFreeSpace,
                        hatchPeakOverrideBytes = summary.hatchPeakSpaceRequired,
                        storagePlan = storagePlan
                    )
                }
            }
            }
        }

        // STATE 3: Once Extract is hit -> Full Live Extraction HUD + Live Log Console
        if (isExtractionRunning) {
            LiveExtractionHudCard(
                progressState = progressState,
                consoleLogsState = consoleLogsState,
                isHatchMode = isHatchMode,
                primary = primary,
                onClearLogs = { viewModel.clearConsoleLogs() }
            )
        }

        // Completed State Card + Console
        if (extractionStatus == ExtractionStatus.COMPLETED) {
            val isFolderStillThere = remember(extractedFolders, lastCompletedTarget, completedOutputDirectory) {
                resolveTargetExtractedFolder(extractedFolders, lastCompletedTarget, completedOutputDirectory) != null
            }
            ExtractionCompletedCard(
                progressState = progressState,
                consoleLogsState = consoleLogsState,
                showFilesButton = isFolderStillThere,
                primary = primary,
                onClearLogs = { viewModel.clearConsoleLogs() },
                onViewFilesClick = { outputDir ->
                    viewModel.refreshLocalFiles()
                    val matched = resolveTargetExtractedFolder(
                        extractedFolders = extractedFolders,
                        completedTarget = lastCompletedTarget,
                        fallbackOutputDirectory = outputDir
                    )
                    if (matched != null) {
                        HapticUtil.performUIHaptic(view)
                        viewModel.collapseAllSubfolders()
                        expandedFolderPath = matched.id
                        pendingScrollFolderId = matched.id
                    } else {
                        handledAutoExpandCompletionKey = null
                    }
                }
            )
        }
            }
        }

        // Extracted Output Folders (Virtualized Expandable Directory Tree)
        if (extractedFolders.isNotEmpty()) {
            item(
                key = "extracted_folders_section_header",
                contentType = "section_header"
            ) {
                SectionLabel(
                    text = stringResource(R.string.extract_section_output_folders),
                    modifier = Modifier.padding(top = 20.dp, bottom = 8.dp)
                )
            }

            extractedFolders.forEachIndexed { idx, folder ->
                val isExpanded = folder.id == resolvedExpandedFolderId
                val filesInside = folder.children
                val displayItemCount = folder.totalFileCount.coerceAtLeast(filesInside.size)

                val visibleTreeNodes = if (isExpanded) {
                    activeExpandedFolderNodes
                } else {
                    collapsedPreviewNodesByFolderId[folder.id].orEmpty()
                }
                val isLargeFolder = visibleTreeNodes.size > INLINE_ANIMATED_NODE_LIMIT
                val headNodes = if (isLargeFolder) {
                    visibleTreeNodes.take(LARGE_FOLDER_HEAD_BATCH)
                } else {
                    emptyList()
                }
                val tailNodes = if (isLargeFolder && isExpanded) {
                    visibleTreeNodes.drop(LARGE_FOLDER_HEAD_BATCH)
                } else {
                    emptyList()
                }

                item(
                    key = "extracted_folder_header_${folder.id}",
                    contentType = "extracted_folder_header"
                ) {
                    val headerChevronRotationState = animateFloatAsState(
                        targetValue = if (isExpanded) 180f else 0f,
                        animationSpec = ExpressiveMotion.AccordionFloatSpring,
                        label = "root_folder_chevron_rotation"
                    )
                    val headerColor by animateColorAsState(
                        targetValue = if (isExpanded) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        },
                        label = "root_folder_header_color"
                    )
                    val headerShape = if (isExpanded) {
                        RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                    } else {
                        RoundedCornerShape(24.dp)
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = if (isLargeFolder && isExpanded) 0.dp else 6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(headerShape)
                                .background(headerColor)
                                .clickable(
                                    role = Role.Button,
                                    onClick = {
                                        HapticUtil.performUIHaptic(view)
                                        toggleRootFolderExpansion(folder, isExpanded)
                                    }
                                )
                                .testTag("extracted_folder_$idx")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                val formattedFolderSize = remember(folder.totalSizeBytes) {
                                    StorageHelper.formatBytesForDisplay(folder.totalSizeBytes)
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = breakAtSeparators(folder.name),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = formattedFolderSize + " · " +
                                            pluralStringResource(R.plurals.file_count, displayItemCount, displayItemCount),
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (folder.localFile != null) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    QuietChip(
                                        text = stringResource(R.string.extract_folder_pack_button),
                                        onClick = {
                                            HapticUtil.performUIHaptic(view)
                                            viewModel.addItemToCompress(folder.localFile)
                                            viewModel.switchTab(ScreenTab.COMPRESS)
                                        },
                                        modifier = Modifier.testTag("pack_extracted_folder_$idx")
                                    )
                                }
                                RowIconButton(
                                    icon = Icons.Default.Delete,
                                    contentDescription = stringResource(R.string.extract_folder_delete_cd),
                                    onClick = {
                                        HapticUtil.performUIHaptic(view)
                                        folderPendingDeletion = folder
                                    }
                                )
                                RowIconButton(
                                    icon = Icons.Default.ExpandMore,
                                    contentDescription = stringResource(
                                        if (isExpanded) R.string.extract_folder_collapse else R.string.extract_folder_expand
                                    ),
                                    onClick = {
                                        HapticUtil.performUIHaptic(view)
                                        toggleRootFolderExpansion(folder, isExpanded)
                                    },
                                    iconModifier = Modifier.graphicsLayer { rotationZ = headerChevronRotationState.value },
                                    modifier = Modifier.testTag("toggle_extracted_folder_$idx")
                                )
                            }
                        }

                        // Coordinated Settings-style height transition for the expanded directory tree
                        AnimatedVisibility(
                            visible = isExpanded,
                            enter = ExpressiveMotion.AccordionEnterTransition,
                            exit = ExpressiveMotion.AccordionExitTransition
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(if (isLargeFolder) Modifier else Modifier.clip(ExtractedFolderBottomShape))
                            ) {
                                if (filesInside.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.extract_folder_empty),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(openFolderContentColor())
                                            .padding(start = 52.dp, end = 16.dp, top = 12.dp, bottom = 16.dp)
                                    )
                                } else if (!isLargeFolder) {
                                    ExtractedFolderAnimatedSubtree(
                                        entries = filesInside,
                                        depth = 0,
                                        expandedSubfolderIds = expandedSubfolderIds,
                                        subfolderCache = subfolderChildrenCache,
                                        loadingSubfolderIds = loadingSubfolderIds,
                                        onToggleSubfolder = { subfolderEntry ->
                                            HapticUtil.performUIHaptic(view)
                                            toggleSubfolderWithAnimation(subfolderEntry)
                                        },
                                        onPackSubfolder = { subfolderFile ->
                                            HapticUtil.performUIHaptic(view)
                                            viewModel.addItemToCompress(subfolderFile)
                                            viewModel.switchTab(ScreenTab.COMPRESS)
                                        },
                                        onPreviewFile = { childFile ->
                                            HapticUtil.performUIHaptic(view)
                                            viewingFileEntry = childFile
                                        },
                                        onOpenFile = { childFile ->
                                            HapticUtil.performUIHaptic(view)
                                            StorageHelper.openExtractedFileEntryWithSystem(context, childFile)
                                        },
                                        onDeleteEntry = { entry ->
                                            HapticUtil.performUIHaptic(view)
                                            filePendingDeletion = entry
                                        }
                                    )
                                } else {
                                    headNodes.forEach { node ->
                                        key(node.uniqueKey) {
                                            ExtractedDirectoryTreeNodeRow(
                                                node = node,
                                                onToggleSubfolder = { subfolderEntry ->
                                                    HapticUtil.performUIHaptic(view)
                                                    toggleSubfolderWithAnimation(subfolderEntry)
                                                },
                                                onPackSubfolder = { subfolderFile ->
                                                    HapticUtil.performUIHaptic(view)
                                                    viewModel.addItemToCompress(subfolderFile)
                                                    viewModel.switchTab(ScreenTab.COMPRESS)
                                                },
                                                onPreviewFile = { childFile ->
                                                    HapticUtil.performUIHaptic(view)
                                                    viewingFileEntry = childFile
                                                },
                                                onOpenFile = { childFile ->
                                                    HapticUtil.performUIHaptic(view)
                                                    StorageHelper.openExtractedFileEntryWithSystem(context, childFile)
                                                },
                                                onDeleteEntry = { entry ->
                                                    HapticUtil.performUIHaptic(view)
                                                    filePendingDeletion = entry
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Virtualized overflow items for huge folders (> 30 visible nodes)
                if (isLargeFolder && isExpanded) {
                    items(
                        items = tailNodes,
                        key = { it.uniqueKey },
                        contentType = { it.contentType }
                    ) { node ->
                        ExtractedDirectoryTreeNodeRow(
                            node = node,
                            onToggleSubfolder = { subfolderEntry ->
                                HapticUtil.performUIHaptic(view)
                                toggleSubfolderWithAnimation(subfolderEntry)
                            },
                            onPackSubfolder = { subfolderFile ->
                                HapticUtil.performUIHaptic(view)
                                viewModel.addItemToCompress(subfolderFile)
                                viewModel.switchTab(ScreenTab.COMPRESS)
                            },
                            onPreviewFile = { childFile ->
                                HapticUtil.performUIHaptic(view)
                                viewingFileEntry = childFile
                            },
                            onOpenFile = { childFile ->
                                HapticUtil.performUIHaptic(view)
                                StorageHelper.openExtractedFileEntryWithSystem(context, childFile)
                            },
                            onDeleteEntry = { entry ->
                                HapticUtil.performUIHaptic(view)
                                filePendingDeletion = entry
                            }
                        )
                    }

                    item(
                        key = "extracted_folder_footer_${folder.id}",
                        contentType = "extracted_folder_footer"
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(bottom = 6.dp)
                                .fillMaxWidth()
                                .height(16.dp)
                                .clip(ExtractedFolderBottomShape)
                                .background(openFolderContentColor())
                        )
                    }
                }
            }
        }

        // Available archives; hidden when empty because the message at the top covers that case
        if (availableArchives.isNotEmpty()) {
            item(
                key = "available_archives_section_header",
                contentType = "section_header"
            ) {
                SectionLabel(
                    text = stringResource(R.string.extract_section_available_archives),
                    modifier = Modifier.padding(top = 20.dp, bottom = 8.dp)
                )
            }
            itemsIndexed(
                items = availableArchives,
                key = { _, file -> "archive_${file.absolutePath}" },
                contentType = { _, _ -> "archive_item" }
            ) { index, file ->
                val isSelected = selectedFile?.absolutePath == file.absolutePath
                val pos = groupPositionFor(index, availableArchives.size)

                ExpressiveGroupedCard(
                    position = pos,
                    isSelected = isSelected,
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    selectedContainerColor = primaryContainer,
                    onClick = {
                        if (isSelected) {
                            viewModel.deselectArchive()
                        } else {
                            viewModel.selectArchive(file)
                        }
                    },
                    modifier = Modifier
                        .padding(bottom = 4.dp)
                        .testTag("archive_item_$index")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Archive,
                                contentDescription = null,
                                tint = if (isSelected) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = file.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isSelected) onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val archiveBytes = fileSizesCache[file.absolutePath] ?: 0L
                                val formattedArchiveBytes = remember(archiveBytes) {
                                    StorageHelper.formatBytesForDisplay(archiveBytes)
                                }
                                val detectedFormat = remember(file.name) {
                                    ZipParser.detectFormat(file.name)
                                }
                                Text(
                                    text = "$formattedArchiveBytes · ${detectedFormat.extension.uppercase()}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isSelected) onPrimaryContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Box {
                            var menuOpen by remember { mutableStateOf(false) }
                            IconButton(
                                onClick = { menuOpen = true },
                                modifier = Modifier.testTag("archive_menu_$index")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = stringResource(R.string.action_actions),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.extract_archive_preview_cd)) },
                                    onClick = {
                                        menuOpen = false
                                        viewModel.selectArchive(file)
                                        showArchivePreviewer = true
                                    },
                                    modifier = Modifier.testTag("preview_repo_archive_$index")
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.extract_archive_share_cd)) },
                                    onClick = {
                                        menuOpen = false
                                        StorageHelper.shareFile(context, file)
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = stringResource(R.string.extract_archive_delete_cd),
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    onClick = {
                                        menuOpen = false
                                        archivePendingDelete = file
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StandbyJournalConsoleSection(
    consoleLogsState: State<List<String>>,
    onDismiss: () -> Unit,
    onClearLogs: () -> Unit
) {
    JournalTerminal(
        logs = consoleLogsState.value,
        onExpandedChange = { expanded ->
            if (!expanded) onDismiss()
        },
        onClearLogs = onClearLogs,
        modifier = Modifier.testTag("standby_journal_terminal")
    )
}

@Composable
private fun IdleLogsTogglePill(
    consoleLogsState: State<List<String>>,
    onShowConsole: () -> Unit
) {
    val logCount by remember {
        derivedStateOf { consoleLogsState.value.size }
    }
    QuietChip(
        icon = Icons.Default.Terminal,
        text = if (logCount == 0) {
            stringResource(R.string.extract_logs_label)
        } else {
            stringResource(R.string.extract_logs_count, logCount)
        },
        onClick = onShowConsole,
        modifier = Modifier.testTag("toggle_console_button")
    )
}

/** Small outlined button: 32 dp tall with a 48 dp touch target. */
@Composable
internal fun QuietChip(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    OutlinedButton(
        onClick = onClick,
        shape = CircleShape,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        contentPadding = PaddingValues(horizontal = 14.dp),
        modifier = modifier.heightIn(min = 32.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(text = text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
    }
}

/** Quiet label above a group of cards or tiles. */
@Composable
internal fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
    )
}

/** Shows the unit of a size such as "816 MB" smaller and quieter than its number. */
@Composable
private fun withSmallUnit(size: String): AnnotatedString {
    val split = size.indexOfLast { it.isWhitespace() }
    if (split < 0) return AnnotatedString(size)
    return buildAnnotatedString {
        append(size.substring(0, split + 1))
        withStyle(
            SpanStyle(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
        ) {
            append(size.substring(split + 1))
        }
    }
}

/** Full-width pill button: filled for the main action of a card, outlined for the second choice. */
@Composable
internal fun CardActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    filled: Boolean = true,
    minHeight: Dp = 48.dp
) {
    val view = LocalView.current
    Button(
        onClick = {
            HapticUtil.performVirtualKeyHaptic(view)
            onClick()
        },
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (filled) MaterialTheme.colorScheme.primary else Color.Transparent,
            contentColor = if (filled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
        ),
        border = if (filled) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
    ) {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = if (filled) FontWeight.SemiBold else FontWeight.Medium,
            textAlign = TextAlign.Center
        )
    }
}

/** Said before unpacking in place when it does not look like it will fit, or null when it does. */
@Composable
private fun shortSpaceWarning(plan: PreExtractionStoragePlan?, archiveName: String): String? {
    if (plan?.hatchVerdict != PlanModeVerdict.INSUFFICIENT_SPACE) return null
    val shortage = stringResource(
        R.string.dialog_inplace_short_space,
        StorageHelper.formatBytesForDisplay(plan.hatchPeakAdditionalBytes),
        StorageHelper.formatBytesForDisplay(plan.destinationFreeBytes ?: 0L)
    )
    if (!archiveName.endsWith(".7z", ignoreCase = true)) return shortage
    return shortage + " " + stringResource(R.string.dialog_inplace_no_recovery)
}

/** Notice about free space, with an optional way to fix it. */
@Composable
private fun StorageNotice(
    icon: ImageVector,
    iconTint: Color,
    containerColor: Color,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: () -> Unit = {}
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(containerColor)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (actionLabel != null) {
                TextButton(onClick = onAction, contentPadding = PaddingValues(0.dp)) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        textDecoration = TextDecoration.Underline
                    )
                }
            }
        }
    }
}

/** Confirms a delete: the name is in the title and the body says what is lost. */
@Composable
private fun DeleteConfirmDialog(
    name: String,
    body: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.dialog_delete_named_title, name)) },
        text = { Text(body) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.testTag("confirm_delete_button")) {
                Text(
                    text = stringResource(R.string.action_delete),
                    color = MaterialTheme.colorScheme.error
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.action_cancel),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        },
        modifier = modifier
    )
}

@Composable
private fun ExtractionMethodCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.38f)
            .clip(shape)
            .background(if (selected) colors.primaryContainer else colors.surfaceContainer)
            .then(if (selected) Modifier.border(2.dp, colors.primary, shape) else Modifier)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) colors.primary else colors.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
            Icon(
                imageVector = if (selected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (selected) colors.primary else colors.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp),
            color = if (selected) colors.onPrimaryContainer else colors.onSurface
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant
        )
    }
}

/** Logs chip that opens the console below it. */
@Composable
private fun LogsDisclosure(
    logs: List<String>,
    onClearLogs: () -> Unit
) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    QuietChip(
        icon = Icons.Default.Terminal,
        text = stringResource(R.string.extract_logs_label),
        onClick = { isOpen = !isOpen },
        modifier = Modifier.testTag("toggle_console_button")
    )
    AnimatedVisibility(
        visible = isOpen,
        enter = ExpressiveMotion.AccordionEnterTransition,
        exit = ExpressiveMotion.AccordionExitTransition
    ) {
        JournalTerminal(
            logs = logs,
            defaultExpanded = true,
            onExpandedChange = { expanded -> if (!expanded) isOpen = false },
            onClearLogs = onClearLogs,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}

/** One verify action with its result as a visible word, not only an icon. */
@Composable
private fun VerifyOptionTile(
    title: String,
    subtitle: String,
    status: VerificationStatus,
    enabled: Boolean,
    statusTag: String,
    onClick: () -> Unit,
    onCancel: () -> Unit,
    onSeeLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val isRunning = status == VerificationStatus.RUNNING
    val isPassed = status == VerificationStatus.PASSED_STRUCTURAL || status == VerificationStatus.PASSED_FULL_INTEGRITY
    val isFailed = status == VerificationStatus.FAILED
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surfaceContainerLow)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = colors.onSurface
        )
        Spacer(modifier = Modifier.height(2.dp))
        Row(
            modifier = Modifier.testTag(statusTag),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (isRunning) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = colors.primary
                )
            } else if (isPassed || isFailed) {
                Icon(
                    imageVector = if (isPassed) Icons.Default.Check else Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = if (isPassed) colors.primary else colors.error,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = when {
                    isRunning -> stringResource(R.string.verify_checking)
                    isPassed -> stringResource(R.string.verify_badge_structural)
                    isFailed -> stringResource(R.string.verify_badge_failed)
                    status == VerificationStatus.UNSUPPORTED -> stringResource(R.string.verify_badge_unsupported)
                    else -> subtitle
                },
                style = MaterialTheme.typography.bodySmall,
                color = when {
                    isPassed -> colors.onSurface
                    isFailed -> colors.error
                    else -> colors.onSurfaceVariant
                }
            )
        }
        if (isRunning || isFailed) {
            TextButton(
                onClick = if (isRunning) onCancel else onSeeLogs,
                contentPadding = PaddingValues(0.dp),
                modifier = if (isRunning) Modifier.testTag("verify_cancel_button") else Modifier
            ) {
                Text(
                    text = stringResource(if (isRunning) R.string.verify_cancel_button else R.string.verify_see_logs),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onSurface
                )
            }
        }
    }
}

@Composable
private fun IdleExpandedJournalConsole(
    consoleLogsState: State<List<String>>,
    visible: Boolean,
    onDismiss: () -> Unit,
    onClearLogs: () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = ExpressiveMotion.AccordionEnterTransition,
        exit = ExpressiveMotion.AccordionExitTransition
    ) {
        JournalTerminal(
            logs = consoleLogsState.value,
            defaultExpanded = true,
            onExpandedChange = { expanded ->
                if (!expanded) onDismiss()
            },
            onClearLogs = onClearLogs,
            modifier = Modifier.testTag("idle_expanded_journal_terminal")
        )
    }
}

@Composable
private fun ExtractionStoppedCard(
    progress: ExtractionProgress,
    hasResumeCard: Boolean,
    onDismiss: () -> Unit
) {
    if (progress.archiveName.isEmpty()) return
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("extraction_stopped_card"),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Default.StopCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.extract_stopped_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = endedSummary(progress, hasResumeCard),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                DamagedFilesNote(progress, modifier = Modifier.padding(top = 8.dp))
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.action_close),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun ExtractionErrorCard(
    progressState: State<ExtractionProgress>,
    consoleLogsState: State<List<String>>,
    archiveSummary: ArchiveSummary?,
    hasResumeCard: Boolean,
    onDismissError: () -> Unit,
    onClearLogs: () -> Unit,
    onShowDiagnostics: () -> Unit
) {
    val context = LocalContext.current
    val progress = progressState.value
    val logs = consoleLogsState.value.ifEmpty { progress.journalLogs }
    if (progress.errorMessage.isNullOrEmpty()) return

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("extraction_error_card"),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(24.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            progress.openFailure != null ->
                                stringResource(R.string.open_failed_title, progress.archiveName)
                            progress.isOutOfSpace -> stringResource(R.string.extract_out_of_space_title)
                            progress.problem == UnpackProblem.DAMAGED_FILE ||
                                progress.problem == UnpackProblem.DAMAGED_FILES_SKIPPED ->
                                stringResource(R.string.unpack_damaged_title)
                            else -> stringResource(R.string.extract_error_title)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (progress.isOutOfSpace) {
                            endedSummary(progress, hasResumeCard = false) + " " + stringResource(
                                if (hasResumeCard) {
                                    R.string.extract_out_of_space_resume
                                } else {
                                    R.string.extract_out_of_space_retry
                                }
                            )
                        } else {
                            progress.openFailure?.messageRes?.let { stringResource(it) }
                                ?: progress.shownReason(context, canRestore = hasResumeCard)
                                ?: progress.errorMessage
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = if (progress.isOutOfSpace || progress.problem != null) Int.MAX_VALUE else 8,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDismissError,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.extract_error_dismiss_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onShowDiagnostics,
                    shape = CircleShape,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("view_diagnostic_logs_button")
                ) {
                    Text(
                        text = stringResource(R.string.extract_error_full_diagnostics),
                        style = MaterialTheme.typography.titleSmall,
                        textAlign = TextAlign.Center
                    )
                }

                OutlinedButton(
                    onClick = {
                        val report = buildDiagnosticReport(progress, archiveSummary, logs)
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(
                            ClipData.newPlainText(
                                context.getString(R.string.extract_error_clipboard_label),
                                report
                            )
                        )
                        Toast.makeText(
                            context,
                            context.getString(R.string.extract_error_copied_toast),
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("copy_diagnostic_logs_button")
                ) {
                    Text(
                        text = stringResource(R.string.extract_error_copy_cd),
                        style = MaterialTheme.typography.titleSmall,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // The archive has been closed here, and its card is where the logs would otherwise be.
            if (archiveSummary == null && progress.problem == UnpackProblem.DAMAGED_FILES_SKIPPED) {
                LogsDisclosure(logs = logs, onClearLogs = onClearLogs)
            }
        }
    }
}

/** Lets a long name continue on the next line after "_", "-" or "." instead of in the middle of a word. */
internal fun breakAtSeparators(name: String): String = name.replace(Regex("[_.-](?=.)"), "$0\u200B")

/** Cuts a long file name in the middle so its extension stays visible. */
internal fun shortenMiddle(name: String, maxLength: Int = 36): String {
    if (name.length <= maxLength) return name
    val tail = maxLength / 3
    return name.take(maxLength - tail - 1) + "\u2026" + name.takeLast(tail)
}

/** Android 15 and newer stop background work after about 6 hours. Pausing doesn't stop that clock. */
internal fun mayOutlastBackgroundLimit(progress: ExtractionProgress, sdk: Int = Build.VERSION.SDK_INT): Boolean =
    sdk >= 35 && (progress.status == ExtractionStatus.PAUSED || progress.originalArchiveBytes >= 50_000_000_000L)

@Composable
private fun LiveExtractionHudCard(
    progressState: State<ExtractionProgress>,
    consoleLogsState: State<List<String>>,
    isHatchMode: Boolean,
    primary: Color,
    onClearLogs: () -> Unit
) {
    val progress = progressState.value
    val isPausedOrPausing = progress.status == ExtractionStatus.PAUSED || progress.status == ExtractionStatus.PAUSING
    val animatedOverall by animateFloatAsState(
        targetValue = progress.overallProgressFraction,
        animationSpec = if (isPausedOrPausing) {
            SnapSpec()
        } else {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        },
        label = "overall_extract_progress"
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("extraction_hud_card"),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .alignByBaseline()
                ) {
                    Text(
                        text = when (progress.status) {
                            ExtractionStatus.PAUSED -> stringResource(R.string.extract_hud_paused_title)
                            ExtractionStatus.PAUSING -> stringResource(R.string.extract_hud_pausing_title)
                            ExtractionStatus.FINALIZING -> stringResource(R.string.extract_hud_finalizing_title)
                            else -> if (isHatchMode) {
                                stringResource(R.string.extract_hud_inplace_title)
                            } else {
                                stringResource(R.string.extract_hud_standard_title)
                            }
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = when (progress.status) {
                            ExtractionStatus.PAUSED -> stringResource(R.string.extract_hud_paused_subtitle)
                            ExtractionStatus.PAUSING -> stringResource(R.string.extract_hud_pausing_subtitle)
                            ExtractionStatus.FINALIZING -> stringResource(R.string.extract_hud_finalizing_subtitle)
                            else -> shortenMiddle(progress.archiveName)
                                .ifEmpty { stringResource(R.string.extract_hud_worker_notif_subtitle) }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = buildAnnotatedString {
                        append("${(animatedOverall * 100f).toInt()}")
                        withStyle(
                            SpanStyle(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Medium
                            )
                        ) {
                            append("%")
                        }
                    },
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = 32.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .padding(start = 12.dp)
                        .alignByBaseline()
                )
            }

            LinearProgressIndicator(
                progress = { animatedOverall },
                color = primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                strokeCap = StrokeCap.Round,
                gapSize = 0.dp,
                drawStopIndicator = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp)
                    .height(8.dp)
                    .testTag("in_app_overall_progress_bar")
            )

            val effectiveDiskBytes = if (progress.originalArchiveBytes > 0L && progress.bytesReclaimed > 0L) {
                minOf(
                    progress.currentArchiveBytesOnDisk,
                    (progress.originalArchiveBytes - progress.bytesReclaimed).coerceAtLeast(0L)
                )
            } else {
                progress.currentArchiveBytesOnDisk
            }
            val effectiveReclaimedBytes = if (progress.originalArchiveBytes > 0L) {
                maxOf(
                    progress.bytesReclaimed,
                    (progress.originalArchiveBytes - effectiveDiskBytes).coerceAtLeast(0L)
                )
            } else {
                progress.bytesReclaimed
            }

            val factStyle = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
            Row(modifier = Modifier.fillMaxWidth()) {
                if (progress.currentFileName.isEmpty()) {
                    Text(
                        text = stringResource(R.string.extract_hud_preparing),
                        style = factStyle,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                } else {
                    Row(modifier = Modifier.weight(1f)) {
                        Text(
                            text = shortenMiddle(progress.currentFileName, 26),
                            style = factStyle,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Text(
                            text = " · " + stringResource(
                                R.string.extract_hud_file_position,
                                (progress.completedFiles + 1).coerceAtMost(progress.totalFiles),
                                progress.totalFiles
                            ),
                            style = factStyle,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                    if (progress.status == ExtractionStatus.EXTRACTING) {
                        Text(
                            text = StorageHelper.isolateLtr("${StorageHelper.formatBytes(progress.bytesPerSecond)}/s"),
                            style = factStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.padding(start = 12.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            val transferred = if (isHatchMode) {
                stringResource(R.string.extract_hud_freed_so_far, StorageHelper.formatBytesForDisplay(effectiveReclaimedBytes))
            } else {
                stringResource(R.string.extract_hud_unpacked_so_far, StorageHelper.formatBytesForDisplay(progress.bytesExtracted))
            }
            // TAR stores no checksums, so only claim passing checks for the formats that have them.
            val hasChecksums = !progress.archiveName.contains(Regex("\\.(tar(\\.\\w+)?|tgz)$", RegexOption.IGNORE_CASE))
            Text(
                text = if (progress.isCrcValid && hasChecksums && progress.completedFiles > 0) {
                    transferred + " · " + stringResource(R.string.extract_hud_crc_passing)
                } else {
                    transferred
                },
                style = factStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!progress.isCrcValid) {
                Text(
                    text = stringResource(R.string.extract_hud_crc_err),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (mayOutlastBackgroundLimit(progress)) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.extract_hud_long_job_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("long_job_note")
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
            LogsDisclosure(
                logs = consoleLogsState.value.ifEmpty { progress.journalLogs },
                onClearLogs = onClearLogs
            )
        }
    }
}

@Composable
private fun ExtractionCompletedCard(
    progressState: State<ExtractionProgress>,
    consoleLogsState: State<List<String>>,
    showFilesButton: Boolean,
    primary: Color,
    onClearLogs: () -> Unit,
    onViewFilesClick: (String?) -> Unit
) {
    val progress = progressState.value
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("extraction_completed_card"),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.extract_completed_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (progress.isHatchMode) {
                                stringResource(
                                    R.string.extract_completed_summary_reclaimed,
                                    progress.totalFiles,
                                    StorageHelper.formatBytesForDisplay(progress.bytesExtracted),
                                    StorageHelper.formatBytesForDisplay(progress.bytesReclaimed)
                                )
                            } else {
                                stringResource(
                                    R.string.extract_completed_summary,
                                    progress.totalFiles,
                                    StorageHelper.formatBytesForDisplay(progress.bytesExtracted)
                                )
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (showFilesButton) {
                    TextButton(
                        onClick = { onViewFilesClick(progress.outputDirectory) },
                        modifier = Modifier.testTag("view_extracted_files_button")
                    ) {
                        Text(
                            text = stringResource(R.string.extract_completed_files_button),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            DamagedFilesNote(progress, modifier = Modifier.padding(top = 12.dp))
            progress.joinedArchiveName?.let { name ->
                Text(
                    text = stringResource(R.string.split_joined, StorageHelper.isolateLtr(name)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(top = 12.dp)
                        .testTag("joined_archive_note")
                )
            }
            if (progress.hasRenamedFiles) {
                Text(
                    text = stringResource(R.string.unpack_renamed_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(top = 12.dp)
                        .testTag("renamed_files_note")
                )
            }

            LogsDisclosure(
                logs = consoleLogsState.value.ifEmpty { progress.journalLogs },
                onClearLogs = onClearLogs
            )
        }
    }
}

/** Names the files that were damaged in the archive, when unpacking in place kept what it could read of them. */
@Composable
private fun DamagedFilesNote(progress: ExtractionProgress, modifier: Modifier = Modifier) {
    if (progress.problem != UnpackProblem.DAMAGED_FILES_KEPT) return
    val text = progress.problemText(LocalContext.current, canRestore = false) ?: return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag("damaged_files_note"),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = Icons.Default.Warning,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.size(24.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun ExtractedFolderAnimatedSubtree(
    entries: List<ExtractedFileEntry>,
    depth: Int,
    expandedSubfolderIds: Set<String>,
    subfolderCache: Map<String, List<ExtractedFileEntry>>,
    loadingSubfolderIds: Set<String>,
    onToggleSubfolder: (ExtractedFileEntry) -> Unit,
    onPackSubfolder: (File) -> Unit,
    onPreviewFile: (ExtractedFileEntry) -> Unit,
    onOpenFile: (ExtractedFileEntry) -> Unit,
    onDeleteEntry: (ExtractedFileEntry) -> Unit
) {
    val sortedEntries = remember(entries) { StorageHelper.sortExtractedEntries(entries) }
    Column(modifier = Modifier.fillMaxWidth()) {
        sortedEntries.forEach { entry ->
            key(entry.id) {
                if (entry.isDirectory) {
                    val isSubExpanded = entry.id in expandedSubfolderIds
                    val isLoading = entry.id in loadingSubfolderIds
                    val cachedChildren = subfolderCache[entry.id]
                    val node = VisibleExtractedTreeNode(
                        uniqueKey = "subfolder_${entry.id}",
                        nodeType = TreeNodeType.SUBFOLDER,
                        entry = entry,
                        depth = depth,
                        isExpanded = isSubExpanded,
                        isLoading = isLoading,
                        cachedChildCount = cachedChildren?.size
                    )
                    ExtractedDirectoryTreeNodeRow(
                        node = node,
                        onToggleSubfolder = onToggleSubfolder,
                        onPackSubfolder = onPackSubfolder,
                        onPreviewFile = onPreviewFile,
                        onOpenFile = onOpenFile,
                        onDeleteEntry = onDeleteEntry
                    )
                    AnimatedVisibility(
                        visible = isSubExpanded,
                        enter = ExpressiveMotion.AccordionEnterTransition,
                        exit = ExpressiveMotion.AccordionExitTransition
                    ) {
                        if (cachedChildren != null) {
                            if (cachedChildren.isEmpty()) {
                                ExtractedDirectoryTreeNodeRow(
                                    node = VisibleExtractedTreeNode(
                                        uniqueKey = "empty_subfolder_${entry.id}",
                                        nodeType = TreeNodeType.EMPTY_SUBFOLDER_NOTICE,
                                        entry = null,
                                        depth = depth + 1
                                    ),
                                    onToggleSubfolder = onToggleSubfolder,
                                    onPackSubfolder = onPackSubfolder,
                                    onPreviewFile = onPreviewFile,
                                    onOpenFile = onOpenFile,
                                    onDeleteEntry = onDeleteEntry
                                )
                            } else if (depth < 16) {
                                ExtractedFolderAnimatedSubtree(
                                    entries = cachedChildren,
                                    depth = depth + 1,
                                    expandedSubfolderIds = expandedSubfolderIds,
                                    subfolderCache = subfolderCache,
                                    loadingSubfolderIds = loadingSubfolderIds,
                                    onToggleSubfolder = onToggleSubfolder,
                                    onPackSubfolder = onPackSubfolder,
                                    onPreviewFile = onPreviewFile,
                                    onOpenFile = onOpenFile,
                                    onDeleteEntry = onDeleteEntry
                                )
                            }
                        }
                    }
                } else {
                    ExtractedDirectoryTreeNodeRow(
                        node = VisibleExtractedTreeNode(
                            uniqueKey = "file_${entry.id}",
                            nodeType = TreeNodeType.FILE,
                            entry = entry,
                            depth = depth
                        ),
                        onToggleSubfolder = onToggleSubfolder,
                        onPackSubfolder = onPackSubfolder,
                        onPreviewFile = onPreviewFile,
                        onOpenFile = onOpenFile,
                        onDeleteEntry = onDeleteEntry
                    )
                }
            }
        }
    }
}

private val ExtractedFolderBottomShape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)

/** A lighter mix of the open folder's header color, so its contents read as part of it. */
@Composable
private fun openFolderContentColor(): Color =
    lerp(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.colorScheme.secondaryContainer, 0.35f)

/** Icon, name and detail line shared by file and subfolder rows. */
@Composable
private fun RowScope.TreeRowText(icon: ImageVector, name: String, meta: String?) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(22.dp)
    )
    Spacer(modifier = Modifier.width(12.dp))
    Column(modifier = Modifier.weight(1f)) {
        Text(
            text = name,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (meta != null) {
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Muted icon button for list rows, with a 44 dp touch target. */
@Composable
internal fun RowIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconModifier: Modifier = Modifier
) {
    IconButton(onClick = onClick, modifier = modifier.size(44.dp)) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = iconModifier.size(22.dp)
        )
    }
}

@Composable
private fun ExtractedDirectoryTreeNodeRow(
    node: VisibleExtractedTreeNode,
    onToggleSubfolder: (ExtractedFileEntry) -> Unit,
    onPackSubfolder: (File) -> Unit,
    onPreviewFile: (ExtractedFileEntry) -> Unit,
    onOpenFile: (ExtractedFileEntry) -> Unit,
    onDeleteEntry: (ExtractedFileEntry) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val rowModifier = when (node.nodeType) {
        TreeNodeType.SUBFOLDER -> node.entry?.let { entry ->
            Modifier
                .clickable(role = Role.Button) { onToggleSubfolder(entry) }
                .testTag("extracted_subfolder_row_${entry.relativePath}")
        }
        TreeNodeType.FILE -> node.entry?.let { entry ->
            Modifier
                .clickable(role = Role.Button) { onPreviewFile(entry) }
                .testTag("extracted_file_row_${entry.name}")
        }
        TreeNodeType.EMPTY_SUBFOLDER_NOTICE -> Modifier
    } ?: Modifier

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(openFolderContentColor())
    ) {
        HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.45f))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(rowModifier)
                .heightIn(min = 56.dp)
                .padding(start = 18.dp + (node.depth.coerceAtMost(8) * 16).dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when (node.nodeType) {
                TreeNodeType.EMPTY_SUBFOLDER_NOTICE -> Text(
                    text = stringResource(R.string.extract_folder_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )

                TreeNodeType.SUBFOLDER -> {
                    val subfolder = node.entry ?: return@Row
                    val chevronRotationState = animateFloatAsState(
                        targetValue = if (node.isExpanded) 180f else 0f,
                        animationSpec = ExpressiveMotion.AccordionFloatSpring,
                        label = "subfolder_chevron_rotation"
                    )
                    // Measured off the main thread; folders without a local path show only a loaded count.
                    val totals by produceState<Pair<Long, Int>?>(null, subfolder.id, node.cachedChildCount) {
                        value = subfolder.localFile?.let { dir ->
                            withContext(Dispatchers.IO) {
                                var bytes = 0L
                                var count = 0
                                dir.walkTopDown().filter { it.isFile }.forEach {
                                    bytes += it.length()
                                    count++
                                }
                                bytes to count
                            }
                        }
                    }
                    val meta = when {
                        node.isLoading -> stringResource(R.string.extract_hud_preparing)
                        totals?.second == 0 -> stringResource(R.string.extract_folder_empty)
                        else -> totals?.let { (bytes, count) ->
                            StorageHelper.formatBytesForDisplay(bytes) + " · " +
                                pluralStringResource(R.plurals.file_count, count, count)
                        }
                    }
                    TreeRowText(icon = Icons.Default.Folder, name = subfolder.name, meta = meta)
                    if (subfolder.localFile != null) {
                        QuietChip(
                            text = stringResource(R.string.extract_folder_pack_button),
                            onClick = { onPackSubfolder(subfolder.localFile) }
                        )
                    }
                    RowIconButton(
                        icon = Icons.Default.Delete,
                        contentDescription = stringResource(R.string.extract_folder_delete_cd),
                        onClick = { onDeleteEntry(subfolder) }
                    )
                    if (node.isLoading) {
                        Box(modifier = Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = colors.primary
                            )
                        }
                    } else {
                        RowIconButton(
                            icon = Icons.Default.ExpandMore,
                            contentDescription = stringResource(
                                if (node.isExpanded) R.string.extract_folder_collapse else R.string.extract_folder_expand
                            ),
                            onClick = { onToggleSubfolder(subfolder) },
                            iconModifier = Modifier.graphicsLayer { rotationZ = chevronRotationState.value }
                        )
                    }
                }

                TreeNodeType.FILE -> {
                    val childFile = node.entry ?: return@Row
                    val (fileIcon, formattedSize) = remember(childFile.name, childFile.sizeBytes) {
                        val icon = when (childFile.name.substringAfterLast('.', "").lowercase()) {
                            "png", "jpg", "jpeg", "webp", "gif", "bmp", "svg" -> Icons.Default.Image
                            "mp4", "mkv", "webm", "avi", "mov" -> Icons.Default.VideoFile
                            "mp3", "wav", "ogg", "flac", "m4a" -> Icons.Default.AudioFile
                            "zip", "7z", "rar", "tar", "gz", "apk" -> Icons.Default.Archive
                            "iso", "img", "bin", "rom" -> Icons.Default.Album
                            "kt", "java", "py", "js", "ts", "json", "xml", "html", "css", "sh", "md" -> Icons.Default.Code
                            else -> Icons.Default.Description
                        }
                        icon to StorageHelper.formatBytesForDisplay(childFile.sizeBytes)
                    }
                    TreeRowText(icon = fileIcon, name = shortenMiddle(childFile.name, 30), meta = formattedSize)
                    RowIconButton(
                        icon = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = stringResource(R.string.extract_file_open_button),
                        onClick = { onOpenFile(childFile) },
                        modifier = Modifier.testTag("open_extracted_file_${childFile.name}")
                    )
                    RowIconButton(
                        icon = Icons.Default.Delete,
                        contentDescription = stringResource(R.string.extract_file_delete_cd),
                        onClick = { onDeleteEntry(childFile) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ExpressivePillBadge(text: String, container: Color, content: Color) {
    Surface(
        shape = RoundedCornerShape(50),
        color = container
    ) {
        Text(
            text = text,
            fontSize = 10.sp,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            color = content,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
        )
    }
}

private fun buildDiagnosticReport(
    progress: com.biplov.kaihatch.model.ExtractionProgress,
    summary: com.biplov.kaihatch.model.ArchiveSummary?,
    consoleLogs: List<String> = emptyList()
): String {
    val sb = StringBuilder()
    sb.appendLine("==========================================")
    sb.appendLine("KAIHATCH EXTRACTION DIAGNOSTIC REPORT")
    sb.appendLine("==========================================")
    sb.appendLine("Archive: ${progress.archiveName.ifEmpty { summary?.fileName ?: "Unknown" }}")
    sb.appendLine("Format: ${summary?.format?.label ?: "Auto-detected"}")
    sb.appendLine("Original Size: ${StorageHelper.formatBytesForDisplay(summary?.fileSizeBytes ?: progress.originalArchiveBytes)}")
    sb.appendLine("Uncompressed Target: ${StorageHelper.formatBytesForDisplay(summary?.uncompressedSizeBytes ?: progress.totalUncompressedBytes)}")
    sb.appendLine("Status: ${progress.status}")
    sb.appendLine("Hatch Mode: ${progress.isHatchMode} | Zero-Copy SAF: ${progress.isZeroCopySaf} | Zip64: ${progress.isZip64}")
    sb.appendLine("Progress: ${progress.completedEntries}/${progress.totalEntries} entries (${StorageHelper.formatBytesForDisplay(progress.bytesExtracted)})")
    if (!progress.errorMessage.isNullOrEmpty()) {
        sb.appendLine("Failure Reason: ${progress.errorMessage}")
    }
    val timeStr = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date())
    sb.appendLine("Timestamp: $timeStr")
    sb.appendLine("------------------------------------------")
    val effectiveLogs = consoleLogs.ifEmpty { progress.journalLogs }
    sb.appendLine("EVENT JOURNAL LOGS (${effectiveLogs.size} events):")
    if (effectiveLogs.isEmpty()) {
        sb.appendLine("(No journal logs recorded)")
    } else {
        effectiveLogs.forEach { sb.appendLine(it) }
    }
    sb.appendLine("==========================================")
    return sb.toString()
}

@Composable
fun DiagnosticLogDialog(
    progress: com.biplov.kaihatch.model.ExtractionProgress,
    archiveSummary: com.biplov.kaihatch.model.ArchiveSummary?,
    consoleLogs: List<String> = emptyList(),
    onClearLogs: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val effectiveLogs = consoleLogs.ifEmpty { progress.journalLogs }
    val archiveName = progress.archiveName.ifEmpty {
        archiveSummary?.fileName ?: stringResource(R.string.dialog_diagnostics_default_archive)
    }
    val statusLabel = when (progress.status) {
        ExtractionStatus.IDLE -> null
        ExtractionStatus.ERROR -> stringResource(R.string.verify_badge_failed)
        ExtractionStatus.CANCELLED -> stringResource(R.string.extract_stopped_title)
        ExtractionStatus.COMPLETED -> stringResource(R.string.extract_completed_title)
        ExtractionStatus.PAUSED -> stringResource(R.string.extract_hud_paused_title)
        ExtractionStatus.PAUSING -> stringResource(R.string.extract_hud_pausing_title)
        ExtractionStatus.FINALIZING -> stringResource(R.string.extract_hud_finalizing_title)
        else -> stringResource(R.string.extract_hud_standard_title)
    }
    val details = listOfNotNull(
        StorageHelper.isolateLtr(shortenMiddle(archiveName)),
        statusLabel,
        progress.totalUncompressedBytes.takeIf { it > 0L }?.let { StorageHelper.formatBytesForDisplay(it) },
        if (progress.status != ExtractionStatus.IDLE && progress.isHatchMode) {
            stringResource(R.string.extract_method_inplace_title)
        } else {
            null
        }
    ).joinToString(" · ")

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .testTag("diagnostic_logs_dialog"),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 12.dp)) {
                Text(
                    text = stringResource(R.string.dialog_diagnostics_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = details,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!progress.errorMessage.isNullOrEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = progress.errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 6,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.dialog_diagnostics_journal_header, effectiveLogs.size),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                JournalTerminal(
                    logs = effectiveLogs,
                    onClearLogs = onClearLogs,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .height(280.dp)
                )

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End)
                ) {
                    TextButton(
                        onClick = {
                            val dump = buildDiagnosticReport(progress, archiveSummary, effectiveLogs)
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(
                                ClipData.newPlainText(
                                    context.getString(R.string.dialog_diagnostics_clipboard_label),
                                    dump
                                )
                            )
                            Toast.makeText(
                                context,
                                context.getString(R.string.extract_error_copied_toast),
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        modifier = Modifier.testTag("copy_diagnostics_button")
                    ) {
                        Text(stringResource(R.string.extract_error_copy_cd))
                    }
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("dismiss_diagnostics_button")
                    ) {
                        Text(stringResource(R.string.action_close))
                    }
                }
            }
        }
    }
}

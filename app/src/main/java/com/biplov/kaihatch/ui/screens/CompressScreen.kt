package com.biplov.kaihatch.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.biplov.kaihatch.ui.components.PasswordVisibilityButton
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.biplov.kaihatch.R
import com.biplov.kaihatch.data.ExtractedFolderEntry
import com.biplov.kaihatch.data.GrantedFolderInfo
import com.biplov.kaihatch.data.StorageHelper
import com.biplov.kaihatch.data.readsEnglish
import com.biplov.kaihatch.model.ArchiveFormat
import com.biplov.kaihatch.model.CompressionProgress
import com.biplov.kaihatch.model.CompressionSettings
import com.biplov.kaihatch.model.CompressionStatus
import com.biplov.kaihatch.ui.HatchViewModel
import com.biplov.kaihatch.ui.ScreenTab
import com.biplov.kaihatch.ui.components.ExpressiveCleanHeader
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CompressScreen(
    viewModel: HatchViewModel,
    topInsetPadding: androidx.compose.ui.unit.Dp = 0.dp,
    modifier: Modifier = Modifier,
    isActive: Boolean = true
) {
    val context = LocalContext.current

    val itemsToCompress by viewModel.itemsToCompress.collectAsStateWithLifecycle()
    val settings by viewModel.compressionSettings.collectAsStateWithLifecycle()
    val progressState = viewModel.compressionProgress.collectAsStateWithLifecycle()
    val extractedFolders by viewModel.extractedFolders.collectAsStateWithLifecycle()
    val fileSizesCache by viewModel.fileSizesCache.collectAsStateWithLifecycle()
    val grantedFolder by viewModel.grantedFolder.collectAsStateWithLifecycle()
    val showPersistentFolderPrompt by viewModel.showPersistentFolderPrompt.collectAsStateWithLifecycle()

    val compressionStatus by remember {
        derivedStateOf { progressState.value.status }
    }

    var archiveNameInput by remember(settings.archiveName) { mutableStateOf(settings.archiveName) }
    var passwordInput by remember(settings.password) { mutableStateOf(settings.password) }
    var showPasswordField by remember { mutableStateOf(false) }

    val addFilesPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            viewModel.addExternalUrisToCompress(context, uris)
        }
    }

    val addFolderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.addExternalFolderToCompress(context, uri)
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
            title = { Text(stringResource(R.string.dialog_persistent_folder_extract_title)) },
            text = { Text(stringResource(R.string.dialog_output_folder_compress_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.onPersistentFolderPickerLaunched()
                        destinationFolderPickerLauncher.launch(null)
                    },
                    modifier = Modifier.testTag("confirm_select_persistent_folder_compress_button")
                ) {
                    Text(stringResource(R.string.extract_destination_select_folder))
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissPersistentFolderPrompt() }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    val isPacking = compressionStatus == CompressionStatus.COMPRESSING ||
        compressionStatus == CompressionStatus.PREPARING
    // Folders KaiHatch can only reach through the system picker cannot be packed from here.
    val packableFolders = remember(extractedFolders) { extractedFolders.filter { it.localFile != null } }
    val queuedFiles = remember(itemsToCompress) { itemsToCompress.toSet() }
    val addFiles = { addFilesPickerLauncher.launch(arrayOf("*/*")) }
    val addFolder = { addFolderPickerLauncher.launch(null) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("compress_list"),
        contentPadding = PaddingValues(top = topInsetPadding + 8.dp, bottom = 244.dp)
    ) {
        item(key = "compress_header", contentType = "compress_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ExpressiveCleanHeader(
                    title = stringResource(R.string.compress_header_title),
                    subtitle = stringResource(R.string.compress_header_subtitle)
                )
                when (compressionStatus) {
                    CompressionStatus.PREPARING, CompressionStatus.COMPRESSING ->
                        ActiveCompressionProgressCard(progressState = progressState, settings = settings)

                    CompressionStatus.COMPLETED -> CompletedCompressionCard(
                        progressState = progressState,
                        settings = settings,
                        grantedFolder = grantedFolder,
                        onOpenInExtractor = { localFile, safUri ->
                            if (localFile != null) {
                                viewModel.selectArchive(localFile)
                                viewModel.switchTab(ScreenTab.EXTRACT)
                            } else if (safUri != null) {
                                viewModel.selectSafUriZeroCopy(safUri)
                                viewModel.switchTab(ScreenTab.EXTRACT)
                            }
                        }
                    )

                    CompressionStatus.ERROR -> PackingResultCard(
                        icon = Icons.Default.ErrorOutline,
                        iconTint = MaterialTheme.colorScheme.error,
                        title = stringResource(R.string.compress_failed_title),
                        body = listOfNotNull(
                            progressState.value.errorMessage
                                ?.removePrefix("Compression failed: ")
                                ?.takeIf { it.isNotBlank() && it != "null" && context.readsEnglish() },
                            stringResource(R.string.compress_failed_body)
                        ).joinToString("\n"),
                        onDismiss = { viewModel.dismissCompressionResult() },
                        modifier = Modifier.testTag("compression_failed_card")
                    )

                    CompressionStatus.CANCELLED -> PackingResultCard(
                        icon = Icons.Default.StopCircle,
                        iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                        title = stringResource(R.string.compress_stopped_title),
                        body = stringResource(R.string.compress_stopped_body),
                        onDismiss = { viewModel.dismissCompressionResult() },
                        modifier = Modifier.testTag("compression_stopped_card")
                    )

                    CompressionStatus.IDLE -> Unit
                }
            }
        }

        if (itemsToCompress.isEmpty()) {
            item(key = "compress_empty_queue", contentType = "compress_empty_queue") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = PackCardShape,
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        SectionLabel(stringResource(R.string.compress_files_section_title))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.compress_empty_queue_title),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        val addFilesText = stringResource(R.string.compress_add_files_button)
                        val addFolderText = stringResource(R.string.compress_add_folder_button)
                        val addFilesButton = @Composable { buttonModifier: Modifier ->
                            CardActionButton(
                                text = addFilesText,
                                icon = Icons.Default.Add,
                                onClick = addFiles,
                                modifier = buttonModifier.testTag("add_files_to_compress_button")
                            )
                        }
                        val addFolderButton = @Composable { buttonModifier: Modifier ->
                            CardActionButton(
                                text = addFolderText,
                                icon = Icons.Default.CreateNewFolder,
                                filled = false,
                                onClick = addFolder,
                                modifier = buttonModifier.testTag("add_folder_to_compress_button")
                            )
                        }
                        // Longer translations do not fit side by side on small phones.
                        if (maxOf(addFilesText.length, addFolderText.length) <= 12) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                addFilesButton(Modifier.weight(1f))
                                addFolderButton(Modifier.weight(1f))
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                addFilesButton(Modifier)
                                addFolderButton(Modifier)
                            }
                        }
                    }
                }
            }
        } else {
            item(key = "compress_queue_header", contentType = "section_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionLabel(
                        text = stringResource(R.string.compress_files_section_title),
                        modifier = Modifier.weight(1f)
                    )
                    var showAddMenu by remember { mutableStateOf(false) }
                    Box {
                        QuietTextButton(
                            text = stringResource(R.string.compress_add_action),
                            onClick = { showAddMenu = true },
                            modifier = Modifier.testTag("add_to_compress_menu_button")
                        )
                        DropdownMenu(expanded = showAddMenu, onDismissRequest = { showAddMenu = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.compress_add_files_chip)) },
                                onClick = {
                                    showAddMenu = false
                                    addFiles()
                                },
                                modifier = Modifier.testTag("add_files_to_compress_button")
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.compress_add_folder_chip)) },
                                onClick = {
                                    showAddMenu = false
                                    addFolder()
                                },
                                modifier = Modifier.testTag("add_folder_to_compress_button")
                            )
                        }
                    }
                    QuietTextButton(
                        text = stringResource(R.string.compress_clear_chip),
                        onClick = { viewModel.clearItemsToCompress() },
                        modifier = Modifier.testTag("clear_compress_queue_button")
                    )
                }
            }

            itemsIndexed(
                items = itemsToCompress,
                key = { _, file -> "queue_${file.absolutePath}" },
                contentType = { _, _ -> "compress_queue_item" }
            ) { idx, file ->
                val isDir = remember(file.absolutePath) { file.isDirectory }
                val size = StorageHelper.formatBytesForDisplay(fileSizesCache[file.absolutePath] ?: 0L)
                PackListRow(
                    icon = if (isDir) Icons.Default.Folder else Icons.AutoMirrored.Filled.InsertDriveFile,
                    name = file.name,
                    meta = if (isDir) size + " · " + stringResource(R.string.compress_add_folder_chip) else size,
                    shape = packRowShape(idx, itemsToCompress.size),
                    modifier = Modifier.padding(bottom = 2.dp)
                ) {
                    RowIconButton(
                        icon = Icons.Default.Close,
                        contentDescription = stringResource(R.string.compress_remove_item_cd),
                        onClick = { viewModel.removeItemToCompress(file) }
                    )
                }
            }
        }

        item(key = "compress_options", contentType = "compress_options") {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .testTag("compression_settings_card"),
                shape = PackCardShape,
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    SectionLabel(stringResource(R.string.compress_container_format_label))
                    Spacer(modifier = Modifier.height(8.dp))
                    SegmentedChoice(
                        options = PackFormats,
                        selected = settings.format,
                        label = { it.second },
                        value = { it.first },
                        tag = { "format_chip_${it.first.name.lowercase()}" },
                        onSelect = { viewModel.updateCompressionSettings(settings.copy(format = it)) }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = when (settings.format) {
                            ArchiveFormat.SEVEN_Z -> stringResource(R.string.compress_format_desc_7z)
                            ArchiveFormat.TAR -> stringResource(R.string.compress_format_desc_tar)
                            ArchiveFormat.TAR_GZ -> stringResource(R.string.compress_format_desc_tar_gz)
                            else -> stringResource(R.string.compress_format_desc_zip)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    TextField(
                        value = archiveNameInput,
                        onValueChange = {
                            archiveNameInput = it
                            viewModel.updateCompressionSettings(
                                settings.copy(archiveName = it),
                                userEditedName = true
                            )
                        },
                        label = { Text(stringResource(R.string.compress_output_name_label)) },
                        singleLine = true,
                        colors = packFieldColors(),
                        shape = PackFieldShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("archive_name_input")
                    )

                    if (settings.format == ArchiveFormat.ZIP || settings.format == ArchiveFormat.SEVEN_Z) {
                        Spacer(modifier = Modifier.height(16.dp))
                        SectionLabel(stringResource(R.string.compress_level_label))
                        Spacer(modifier = Modifier.height(8.dp))
                        SegmentedChoice(
                            options = listOf(
                                0 to stringResource(R.string.compress_level_store),
                                1 to stringResource(R.string.compress_level_fast),
                                6 to stringResource(R.string.compress_level_balanced),
                                9 to stringResource(R.string.compress_level_ultra)
                            ),
                            selected = settings.compressionLevel,
                            label = { it.second },
                            value = { it.first },
                            tag = { "compression_level_${it.first}" },
                            onSelect = { viewModel.updateCompressionSettings(settings.copy(compressionLevel = it)) }
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    if (settings.format == ArchiveFormat.ZIP) {
                        val hasPassword = settings.password.isNotEmpty()
                        PackOptionRow(
                            icon = Icons.Default.Lock,
                            label = stringResource(R.string.extract_password_label),
                            value = if (hasPassword) "••••••" else stringResource(R.string.compress_password_none),
                            action = stringResource(
                                if (hasPassword) R.string.extract_destination_change else R.string.compress_password_set_action
                            ),
                            onAction = { showPasswordField = !showPasswordField },
                            actionTag = "toggle_compress_password_button"
                        )
                        if (showPasswordField) {
                            val applyAndClosePassword = {
                                viewModel.updateCompressionSettings(settings.copy(password = passwordInput))
                                showPasswordField = false
                            }
                            var passwordVisible by remember { mutableStateOf(false) }
                            TextField(
                                value = passwordInput,
                                onValueChange = {
                                    passwordInput = it
                                    viewModel.updateCompressionSettings(settings.copy(password = it))
                                },
                                label = { Text(stringResource(R.string.compress_password_optional_label)) },
                                trailingIcon = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        PasswordVisibilityButton(passwordVisible) { passwordVisible = !passwordVisible }
                                        QuietTextButton(
                                            text = stringResource(R.string.extract_password_ok),
                                            onClick = applyAndClosePassword,
                                            modifier = Modifier.testTag("apply_compress_password_button")
                                        )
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
                                colors = packFieldColors(),
                                shape = PackFieldShape,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 12.dp)
                                    .testTag("compress_password_input")
                            )
                        }
                    }

                    PackOptionRow(
                        icon = Icons.Default.Folder,
                        label = stringResource(R.string.compress_save_to_label),
                        value = grantedFolder?.displayName
                            ?: stringResource(R.string.extract_destination_select_prompt),
                        action = if (grantedFolder != null) {
                            stringResource(R.string.extract_destination_change)
                        } else {
                            stringResource(R.string.extract_destination_select_folder)
                        },
                        onAction = { destinationFolderPickerLauncher.launch(null) },
                        actionTag = "change_compress_destination_button",
                        modifier = Modifier.testTag("compression_destination_card")
                    )
                }
            }
        }

        if (itemsToCompress.isNotEmpty() && !isPacking) {
            item(key = "compress_start_action", contentType = "compress_start_action") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CardActionButton(
                        text = stringResource(
                            R.string.compress_create_archive_button,
                            PackFormats.firstOrNull { it.first == settings.format }?.second ?: "ZIP"
                        ),
                        onClick = { viewModel.startCompression() },
                        minHeight = 56.dp,
                        modifier = Modifier.testTag("start_compression_button")
                    )
                    val itemCount = pluralStringResource(
                        R.plurals.item_count,
                        itemsToCompress.size,
                        itemsToCompress.size
                    )
                    Text(
                        text = grantedFolder?.let {
                            itemCount + " · " + stringResource(R.string.compress_save_to_label) + ": " + it.displayName
                        } ?: itemCount,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }

        if (packableFolders.isNotEmpty()) {
            item(key = "compress_recompress_header", contentType = "section_header") {
                SectionLabel(
                    text = stringResource(R.string.compress_recompress_section_title),
                    modifier = Modifier.padding(top = 14.dp, bottom = 8.dp)
                )
            }
            itemsIndexed(
                items = packableFolders,
                key = { _, folder -> "recompress_${folder.id}" },
                contentType = { _, _ -> "recompress_folder_item" }
            ) { idx, folder ->
                Surface(
                    shape = packRowShape(idx, packableFolders.size),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.padding(bottom = 2.dp)
                ) {
                    ExtractedFolderPackRow(
                        folder = folder,
                        isAdded = folder.localFile in queuedFiles,
                        onAdd = { folder.localFile?.let { viewModel.addItemToCompress(it) } },
                        modifier = Modifier.padding(start = 16.dp, end = 8.dp)
                    )
                }
            }
        }
    }
}

private val PackCardShape = RoundedCornerShape(24.dp)
private val PackFieldShape = RoundedCornerShape(12.dp)

private val PackFormats = listOf(
    ArchiveFormat.ZIP to "ZIP",
    ArchiveFormat.SEVEN_Z to "7Z",
    ArchiveFormat.TAR to "TAR",
    ArchiveFormat.TAR_GZ to "TAR.GZ"
)

private fun packRowShape(index: Int, count: Int): RoundedCornerShape {
    val top = if (index == 0) 24.dp else 4.dp
    val bottom = if (index == count - 1) 24.dp else 4.dp
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

@Composable
private fun packFieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
)

/** Text-only action in the text color, for the second choice next to a filled button. */
@Composable
internal fun QuietTextButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 12.dp),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
    }
}

/** One choice out of a few, shown side by side. The chosen one has an outline. */
@Composable
internal fun <O, V> SegmentedChoice(
    options: List<O>,
    selected: V,
    label: (O) -> String,
    value: (O) -> V,
    tag: (O) -> String,
    onSelect: (V) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(3.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        options.forEach { option ->
            val isSelected = value(option) == selected
            Box(
                modifier = Modifier
                    // Longer words get more room, so translations fit on small phones.
                    .weight(label(option).length.coerceIn(5, 14).toFloat())
                    .heightIn(min = 42.dp)
                    .clip(CircleShape)
                    .then(
                        if (isSelected) {
                            Modifier
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .border(1.dp, MaterialTheme.colorScheme.primary, CircleShape)
                        } else {
                            Modifier
                        }
                    )
                    .selectable(
                        selected = isSelected,
                        role = Role.RadioButton,
                        onClick = { onSelect(value(option)) }
                    )
                    .testTag(tag(option)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label(option),
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, letterSpacing = 0.sp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }
    }
}

/** Option with its current value and a text action, such as "Save to · Content · Change". */
@Composable
private fun PackOptionRow(
    icon: ImageVector,
    label: String,
    value: String,
    action: String,
    onAction: () -> Unit,
    actionTag: String,
    modifier: Modifier = Modifier
) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        QuietTextButton(text = action, onClick = onAction, modifier = Modifier.testTag(actionTag))
    }
}

@Composable
private fun PackListRow(
    icon: ImageVector,
    name: String,
    meta: String,
    shape: Shape,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit
) {
    Surface(modifier = modifier, shape = shape, color = MaterialTheme.colorScheme.surfaceContainer) {
        PackRowContent(icon, name, meta, Modifier.padding(start = 16.dp, end = 8.dp), trailing)
    }
}

@Composable
private fun PackRowContent(
    icon: ImageVector,
    name: String,
    meta: String,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = shortenMiddle(name, 28),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        trailing()
    }
}

@Composable
private fun ExtractedFolderPackRow(
    folder: ExtractedFolderEntry,
    isAdded: Boolean,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier
) {
    PackRowContent(
        icon = Icons.Default.Folder,
        name = folder.name,
        meta = StorageHelper.formatBytesForDisplay(folder.totalSizeBytes),
        modifier = modifier
    ) {
        if (isAdded) {
            Text(
                text = stringResource(R.string.compress_added_label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
        } else {
            QuietTextButton(
                text = stringResource(R.string.compress_add_action),
                onClick = onAdd,
                modifier = Modifier.testTag("add_extracted_folder_${folder.name}")
            )
        }
    }
}

@Composable
private fun ActiveCompressionProgressCard(
    progressState: State<CompressionProgress>,
    settings: CompressionSettings
) {
    val progress = progressState.value
    val fraction = progress.overallProgressFraction

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("compression_progress_card"),
        shape = PackCardShape,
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
                        text = stringResource(
                            R.string.compress_packing_title,
                            PackFormats.firstOrNull { it.first == settings.format }?.second ?: "ZIP"
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = shortenMiddle(progress.currentFileName)
                            .ifEmpty { stringResource(R.string.compress_working) },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "${(fraction * 100).toInt()}%",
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
                progress = { fraction },
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                strokeCap = StrokeCap.Round,
                gapSize = 0.dp,
                drawStopIndicator = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp)
                    .height(8.dp)
                    .testTag("in_app_compression_progress_bar")
            )
            val facts = buildList {
                if (progress.totalFiles > 0) {
                    add(
                        stringResource(
                            R.string.extract_hud_file_position,
                            (progress.currentFileIndex + 1).coerceAtMost(progress.totalFiles),
                            progress.totalFiles
                        )
                    )
                }
                if (progress.bytesPerSecond > 0L) {
                    add(StorageHelper.isolateLtr("${StorageHelper.formatBytes(progress.bytesPerSecond)}/s"))
                }
                if (progress.currentOutputBytes > 0L) {
                    add(
                        stringResource(
                            R.string.compress_output_bytes_format,
                            StorageHelper.formatBytesForDisplay(progress.currentOutputBytes)
                        )
                    )
                }
            }
            if (facts.isNotEmpty()) {
                Text(
                    text = facts.joinToString(" · ").replaceFirstChar { it.uppercase() },
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompletedCompressionCard(
    progressState: State<CompressionProgress>,
    settings: CompressionSettings,
    grantedFolder: GrantedFolderInfo?,
    onOpenInExtractor: (File?, Uri?) -> Unit
) {
    val context = LocalContext.current
    val progress = progressState.value
    val localFile = { progress.outputFilePath?.let { File(it) }?.takeIf { it.exists() } }
    val safUri = { progress.outputUriString?.let { Uri.parse(it) } }
    val sizes = StorageHelper.isolateLtr(
        "${StorageHelper.formatBytes(progress.totalInputBytes)} → ${StorageHelper.formatBytes(progress.currentOutputBytes)}"
    )
    val percentSmaller = if (progress.totalInputBytes > 0L) {
        ((progress.totalInputBytes - progress.currentOutputBytes) * 100f / progress.totalInputBytes)
            .roundToInt()
            .coerceAtMost(99)
    } else {
        0
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("compression_completed_card"),
        shape = PackCardShape,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.compress_completed_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(
                        R.string.compress_completed_saved_to,
                        progress.savedLocationLabel ?: grantedFolder?.displayName
                            ?: stringResource(R.string.compress_completed_default_folder)
                    ) + "\n" + if (percentSmaller > 0) {
                        sizes + " · " + stringResource(R.string.size_percent_smaller, percentSmaller)
                    } else {
                        sizes
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    QuietChip(
                        text = stringResource(R.string.action_share),
                        onClick = {
                            val file = localFile()
                            StorageHelper.shareFileOrUri(
                                context = context,
                                file = file,
                                uri = safUri(),
                                fileName = file?.name ?: settings.archiveName
                            )
                        },
                        modifier = Modifier.testTag("share_created_zip_button")
                    )
                    QuietChip(
                        text = stringResource(R.string.compress_open_in_unpack, stringResource(R.string.nav_unpack)),
                        onClick = { onOpenInExtractor(localFile(), safUri()) },
                        modifier = Modifier.testTag("open_created_archive_button")
                    )
                }
            }
        }
    }
}

/** Says why packing ended without an archive. */
@Composable
private fun PackingResultCard(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    body: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = PackCardShape,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Row(modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 16.dp, end = 8.dp)) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            RowIconButton(
                icon = Icons.Default.Close,
                contentDescription = stringResource(R.string.action_close),
                onClick = onDismiss
            )
        }
    }
}

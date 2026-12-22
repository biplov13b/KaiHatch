package com.biplov.kaihatch.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.biplov.kaihatch.BuildConfig
import com.biplov.kaihatch.R
import com.biplov.kaihatch.data.StorageHelper
import com.biplov.kaihatch.updater.UpdateDialogState

@Composable
fun AppUpdateDialog(
    state: UpdateDialogState,
    onUpdateClick: () -> Unit,
    onSkipClick: () -> Unit,
    onCancelDownloadClick: () -> Unit,
    onRequestInstallPermissionClick: () -> Unit,
    onRetryClick: () -> Unit,
    onDismiss: () -> Unit
) {
    if (state is UpdateDialogState.Hidden) return

    val view = LocalView.current
    val dismissible = state !is UpdateDialogState.Downloading
    val confirm: (() -> Unit) -> Unit = { action ->
        HapticUtil.confirm(view)
        action()
    }
    val tap: (() -> Unit) -> Unit = { action ->
        HapticUtil.performUIHaptic(view)
        action()
    }

    Dialog(
        onDismissRequest = {
            if (dismissible) onDismiss()
        },
        properties = DialogProperties(
            dismissOnBackPress = dismissible,
            dismissOnClickOutside = dismissible,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .testTag("app_update_dialog"),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            AnimatedContent(
                targetState = state,
                contentKey = { it::class },
                label = "update_dialog_content"
            ) { currentState ->
                when (currentState) {
                    is UpdateDialogState.Hidden -> Unit

                    is UpdateDialogState.Available -> UpdateAvailableContent(
                        state = currentState,
                        onUpdateClick = { confirm(onUpdateClick) },
                        onSkipClick = { tap(onSkipClick) },
                        onLaterClick = { tap(onDismiss) }
                    )

                    is UpdateDialogState.Downloading -> UpdateDownloadingContent(
                        state = currentState,
                        onCancelClick = { tap(onCancelDownloadClick) }
                    )

                    is UpdateDialogState.PermissionRequired -> UpdateDialogLayout(
                        title = stringResource(R.string.update_dialog_permission_title),
                        buttons = {
                            DialogTextButton(
                                text = stringResource(R.string.action_cancel),
                                tag = "update_dialog_permission_cancel_button",
                                onClick = { tap(onDismiss) }
                            )
                            DialogFilledButton(
                                text = stringResource(R.string.update_action_open_settings),
                                tag = "update_dialog_allow_install_button",
                                onClick = { confirm(onRequestInstallPermissionClick) }
                            )
                        }
                    ) {
                        DialogBody(stringResource(R.string.update_dialog_permission_body))
                    }

                    is UpdateDialogState.Error -> UpdateDialogLayout(
                        title = stringResource(R.string.update_dialog_error_title),
                        buttons = {
                            if (currentState.release != null) {
                                DialogTextButton(
                                    text = stringResource(R.string.update_action_skip),
                                    tag = "update_dialog_skip_button",
                                    onClick = { tap(onSkipClick) }
                                )
                            }
                            DialogTextButton(
                                text = stringResource(R.string.action_close),
                                tag = "update_dialog_error_close_button",
                                onClick = { tap(onDismiss) }
                            )
                            if (currentState.release != null) {
                                DialogFilledButton(
                                    text = stringResource(R.string.update_action_retry),
                                    tag = "update_dialog_retry_button",
                                    onClick = { confirm(onRetryClick) }
                                )
                            }
                        }
                    ) {
                        DialogBody(currentState.message)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UpdateDialogLayout(
    title: String,
    buttons: @Composable () -> Unit,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.testTag("update_dialog_title")
        )
        Spacer(modifier = Modifier.height(12.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
        ) {
            content()
        }
        Spacer(modifier = Modifier.height(20.dp))
        // Long translations move to a second line instead of being cut off.
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End)
        ) {
            buttons()
        }
    }
}

@Composable
private fun DialogTextButton(text: String, tag: String, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag(tag)
    ) {
        Text(text)
    }
}

@Composable
private fun DialogFilledButton(text: String, tag: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        shape = CircleShape,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag(tag)
    ) {
        Text(text)
    }
}

@Composable
private fun DialogBody(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
    )
}

@Composable
private fun UpdateAvailableContent(
    state: UpdateDialogState.Available,
    onUpdateClick: () -> Unit,
    onSkipClick: () -> Unit,
    onLaterClick: () -> Unit
) {
    val release = state.release
    val size = if (release.apkSizeBytes > 0L) StorageHelper.formatBytesForDisplay(release.apkSizeBytes) else null
    val details = listOfNotNull(
        stringResource(R.string.update_dialog_you_have, StorageHelper.isolateLtr(BuildConfig.VERSION_NAME)),
        when {
            size == null -> null
            state.hasCachedApk -> size
            else -> stringResource(R.string.update_dialog_size_download, size)
        },
        if (state.hasCachedApk) stringResource(R.string.update_dialog_cached_badge) else null
    ).joinToString(" · ")

    UpdateDialogLayout(
        title = stringResource(R.string.update_dialog_title, StorageHelper.isolateLtr(release.versionName)),
        buttons = {
            DialogTextButton(
                text = stringResource(R.string.update_action_skip),
                tag = "update_dialog_skip_button",
                onClick = onSkipClick
            )
            DialogTextButton(
                text = stringResource(R.string.update_action_later),
                tag = "update_dialog_later_button",
                onClick = onLaterClick
            )
            DialogFilledButton(
                text = stringResource(
                    if (state.hasCachedApk) R.string.update_action_install else R.string.update_action_update
                ),
                tag = "update_dialog_update_button",
                onClick = onUpdateClick
            )
        }
    ) {
        DialogBody(details, modifier = Modifier.testTag("update_dialog_version_pill"))
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.update_dialog_whats_new),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(4.dp))
        ReleaseNotesText(release.releaseNotes)
    }
}

@Composable
private fun ReleaseNotesText(releaseNotes: String) {
    val lines = remember(releaseNotes) { parseReleaseNotes(releaseNotes) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 260.dp)
            .verticalScroll(rememberScrollState())
            .testTag("update_dialog_release_notes"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (lines.isEmpty()) {
            DialogBody(stringResource(R.string.update_dialog_no_notes))
        }
        lines.forEach { line ->
            when (line.kind) {
                ReleaseNoteKind.HEADING -> Text(
                    text = line.text,
                    style = MaterialTheme.typography.titleSmall.copy(textDirection = TextDirection.Content),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 6.dp)
                )

                ReleaseNoteKind.BULLET -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DialogBody("•")
                    Text(
                        text = line.text,
                        style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                ReleaseNoteKind.PARAGRAPH -> Text(
                    text = line.text,
                    style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun UpdateDownloadingContent(
    state: UpdateDialogState.Downloading,
    onCancelClick: () -> Unit
) {
    UpdateDialogLayout(
        title = stringResource(
            R.string.update_dialog_downloading_title,
            StorageHelper.isolateLtr(state.release.versionName)
        ),
        buttons = {
            DialogTextButton(
                text = stringResource(R.string.action_cancel),
                tag = "update_dialog_cancel_download_button",
                onClick = onCancelClick
            )
        }
    ) {
        val barModifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(CircleShape)
            .testTag("update_dialog_progress_bar")
        if (state.totalBytes > 0L) {
            LinearProgressIndicator(
                progress = { state.progressFraction.coerceIn(0f, 1f) },
                modifier = barModifier,
                strokeCap = StrokeCap.Round
            )
        } else {
            LinearProgressIndicator(modifier = barModifier, strokeCap = StrokeCap.Round)
        }
        Spacer(modifier = Modifier.height(10.dp))
        DialogBody(
            if (state.totalBytes > 0L) {
                stringResource(
                    R.string.update_dialog_downloading_progress,
                    StorageHelper.formatBytesForDisplay(state.downloadedBytes),
                    StorageHelper.formatBytesForDisplay(state.totalBytes)
                )
            } else {
                stringResource(R.string.update_downloading_preparing)
            }
        )
    }
}

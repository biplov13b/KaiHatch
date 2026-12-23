package com.biplov.kaihatch.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.biplov.kaihatch.R
import com.biplov.kaihatch.data.HatchNotificationHelper
import com.biplov.kaihatch.data.StorageHelper
import com.biplov.kaihatch.model.AppAccentPalette
import com.biplov.kaihatch.model.AppLanguage
import com.biplov.kaihatch.model.AppThemeMode
import com.biplov.kaihatch.ui.HatchViewModel
import com.biplov.kaihatch.ui.components.ExpressiveCleanHeader
import com.biplov.kaihatch.ui.components.HapticUtil
import com.biplov.kaihatch.ui.components.LanguagePickerDialog

private val PaletteRows = AppAccentPalette.entries.chunked(2)

@Composable
fun SettingsScreen(
    viewModel: HatchViewModel,
    topInsetPadding: Dp = 8.dp,
    onOpenLicenses: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current

    val accentPalette by viewModel.accentPalette.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val appLanguage by viewModel.appLanguage.collectAsStateWithLifecycle()
    val isSystemLanguageSupported by viewModel.isSystemLanguageSupported.collectAsStateWithLifecycle()
    val isBlurEnabled by viewModel.isBlurEnabled.collectAsStateWithLifecycle()
    val isSwipeTabsEnabled by viewModel.isSwipeTabsEnabled.collectAsStateWithLifecycle()
    val notificationsEnabled by viewModel.notificationsEnabled.collectAsStateWithLifecycle()
    val allFilesAccessEnabled by viewModel.allFilesAccessEnabled.collectAsStateWithLifecycle()
    val grantedFolder by viewModel.grantedFolder.collectAsStateWithLifecycle()
    val isCheckingForUpdates by viewModel.isCheckingForUpdates.collectAsStateWithLifecycle()
    val isAllFilesAccessSupported = StorageHelper.isAllFilesAccessSupportedOnDevice()

    val historyRecords by viewModel.historyRepo.records.collectAsStateWithLifecycle()
    val totalReclaimed by viewModel.historyRepo.totalReclaimedBytes.collectAsStateWithLifecycle()

    var showResetDialog by rememberSaveable { mutableStateOf(false) }
    var showRemoveFolderDialog by rememberSaveable { mutableStateOf(false) }
    var showLanguagePicker by rememberSaveable { mutableStateOf(false) }

    val systemDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> systemDark
    }

    val dynamicPrimarySwatch = remember(isDark, context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Color(
                context.getColor(
                    if (isDark) android.R.color.system_accent1_200 else android.R.color.system_accent1_600
                )
            )
        } else {
            if (isDark) Color(0xFF5EEAD4) else Color(0xFF115E59)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        viewModel.refreshPermissionsState()
        if (isGranted) {
            HatchNotificationHelper.ensureChannels(context)
            Toast.makeText(context, context.getString(R.string.settings_toast_notifications_enabled), Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, context.getString(R.string.settings_toast_notifications_declined), Toast.LENGTH_SHORT).show()
        }
    }

    val folderAccessLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        if (treeUri != null) {
            viewModel.onFolderPermissionGranted(treeUri)
            val savedInfo = StorageHelper.parseGrantedFolderUri(treeUri)
            Toast.makeText(context, context.getString(R.string.settings_toast_folder_selected, savedInfo.displayName), Toast.LENGTH_SHORT).show()
        }
    }

    val allFilesAccessLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshPermissionsState()
    }

    val openAllFilesAccessSettings = {
        HapticUtil.performUIHaptic(view)
        try {
            val intent = StorageHelper.createManageAllFilesAccessIntent(context)
            allFilesAccessLauncher.launch(intent)
        } catch (_: Exception) {
            try {
                val fallback = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                allFilesAccessLauncher.launch(fallback)
            } catch (_: Exception) {
                try {
                    val appDetails = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", context.packageName, null)
                    }
                    allFilesAccessLauncher.launch(appDetails)
                } catch (_: Exception) {
                }
            }
        }
    }

    val openSystemNotificationSettings = {
        HapticUtil.performUIHaptic(view)
        try {
            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            try {
                val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallback)
            } catch (_: Exception) {
                Toast.makeText(context, context.getString(R.string.settings_toast_notifications_open_error), Toast.LENGTH_SHORT).show()
            }
        }
    }

    val requestNotifications = {
        if (!notificationsEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            HapticUtil.performUIHaptic(view)
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            openSystemNotificationSettings()
        }
    }

    if (showResetDialog) {
        ClearHistoryDialog(
            title = stringResource(R.string.settings_reset_dialog_title),
            confirmLabel = stringResource(R.string.settings_reset_history_button),
            recordCount = historyRecords.size,
            totalBytes = totalReclaimed,
            onConfirm = {
                showResetDialog = false
                viewModel.historyRepo.clearHistory()
                Toast.makeText(context, context.getString(R.string.settings_toast_history_cleared), Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showResetDialog = false }
        )
    }

    val savedFolder = grantedFolder
    if (showRemoveFolderDialog && savedFolder != null) {
        ConfirmRemovalDialog(
            title = stringResource(R.string.settings_remove_folder_title),
            body = stringResource(R.string.settings_remove_folder_body, savedFolder.displayName),
            confirmLabel = stringResource(R.string.settings_folder_remove),
            confirmTag = "confirm_remove_saf_folder_button",
            onConfirm = {
                showRemoveFolderDialog = false
                viewModel.removeGrantedFolder()
                Toast.makeText(context, context.getString(R.string.settings_toast_folder_removed), Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showRemoveFolderDialog = false }
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("settings_screen"),
        contentPadding = PaddingValues(top = topInsetPadding + 12.dp, bottom = 140.dp)
    ) {
        item {
            ExpressiveCleanHeader(title = stringResource(R.string.settings_title))
        }

        item {
            SettingsGroup(title = stringResource(R.string.settings_section_appearance)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.settings_theme_mode_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    SegmentedChoice(
                        options = AppThemeMode.entries.map { it to stringResource(it.labelResId) },
                        selected = themeMode,
                        label = { it.second },
                        value = { it.first },
                        tag = { "theme_mode_${it.first.name.lowercase()}" },
                        onSelect = {
                            HapticUtil.performUIHaptic(view)
                            viewModel.setThemeMode(it)
                        }
                    )
                }

                SettingsDivider()
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.settings_accent_color_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    AccentGrid(
                        selected = accentPalette,
                        swatchFor = { swatchColorFor(it, isDark, dynamicPrimarySwatch) },
                        onSelect = {
                            HapticUtil.performUIHaptic(view)
                            viewModel.setAccentPalette(it)
                        }
                    )
                }

                SettingsDivider()
                val effectiveAppLanguage = if (appLanguage == AppLanguage.SYSTEM && !isSystemLanguageSupported) {
                    AppLanguage.ENGLISH
                } else {
                    appLanguage
                }
                SettingsRow(
                    icon = Icons.Default.Language,
                    title = stringResource(R.string.settings_language_title),
                    subtitle = when (effectiveAppLanguage) {
                        AppLanguage.SYSTEM -> stringResource(R.string.language_system_default)
                        else -> effectiveAppLanguage.nativeName
                    },
                    onClick = {
                        HapticUtil.performUIHaptic(view)
                        showLanguagePicker = true
                    },
                    modifier = Modifier.testTag("settings_language_selector")
                ) { RowChevron() }

                SettingsDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_blur_title),
                    subtitle = stringResource(R.string.settings_blur_subtitle),
                    checked = isBlurEnabled,
                    onCheckedChange = {
                        HapticUtil.performUIHaptic(view)
                        viewModel.setBlurEnabled(it)
                    },
                    switchTag = "settings_blur_switch"
                )

                SettingsDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_swipe_tabs_title),
                    subtitle = stringResource(R.string.settings_swipe_tabs_subtitle),
                    checked = isSwipeTabsEnabled,
                    onCheckedChange = {
                        HapticUtil.performUIHaptic(view)
                        viewModel.setSwipeTabsEnabled(it)
                    },
                    switchTag = "settings_swipe_tabs_switch"
                )
            }
        }

        item {
            SettingsGroup(title = stringResource(R.string.settings_section_permissions)) {
                SettingsRow(
                    icon = Icons.Default.Notifications,
                    title = stringResource(R.string.settings_notifications_title),
                    subtitle = stringResource(R.string.settings_notifications_disabled_subtitle),
                    onClick = requestNotifications,
                    modifier = Modifier.testTag("settings_notifications_row")
                ) {
                    PermissionState(
                        isOn = notificationsEnabled,
                        allowLabel = stringResource(R.string.settings_notifications_allow),
                        onAllow = requestNotifications,
                        allowTag = "settings_grant_notifications_button"
                    )
                }

                if (isAllFilesAccessSupported) {
                    SettingsDivider()
                    SettingsRow(
                        icon = Icons.Default.Security,
                        title = stringResource(R.string.settings_all_files_access_title),
                        subtitle = stringResource(R.string.settings_all_files_access_subtitle),
                        onClick = openAllFilesAccessSettings,
                        modifier = Modifier.testTag("settings_all_files_access_row")
                    ) {
                        PermissionState(
                            isOn = allFilesAccessEnabled,
                            allowLabel = stringResource(R.string.settings_all_files_access_allow),
                            onAllow = openAllFilesAccessSettings,
                            allowTag = "settings_grant_all_files_access_button"
                        )
                    }
                }

                SettingsDivider()
                SettingsRow(
                    icon = Icons.Default.Folder,
                    title = stringResource(R.string.settings_folder_access_title),
                    subtitle = savedFolder?.readablePath
                        ?: stringResource(R.string.settings_folder_access_inactive_subtitle),
                    modifier = Modifier.testTag("settings_granted_folder_card")
                ) {
                    RowTextAction(
                        text = stringResource(
                            if (savedFolder != null) R.string.extract_destination_change else R.string.extract_destination_select_folder
                        ),
                        onClick = {
                            HapticUtil.performUIHaptic(view)
                            folderAccessLauncher.launch(savedFolder?.uri)
                        },
                        modifier = Modifier.testTag("settings_grant_saf_folder_button")
                    )
                }
                if (savedFolder != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = RowTextInset, end = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.settings_folder_active_caption),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        RowTextAction(
                            text = stringResource(R.string.settings_folder_remove),
                            isDestructive = true,
                            onClick = {
                                HapticUtil.performUIHaptic(view)
                                showRemoveFolderDialog = true
                            },
                            modifier = Modifier.testTag("settings_remove_saf_folder_button")
                        )
                    }
                }
            }
        }

        item {
            SettingsGroup(title = stringResource(R.string.settings_section_other)) {
                SettingsRow(
                    title = stringResource(R.string.spacelab_header_title),
                    subtitle = stringResource(R.string.settings_spacelab_subtitle),
                    onClick = {
                        HapticUtil.performUIHaptic(view)
                        viewModel.openSpaceLabFromSettings()
                    },
                    modifier = Modifier.testTag("settings_open_space_lab_button")
                ) { RowChevron() }

                SettingsDivider()
                SettingsRow(
                    title = stringResource(R.string.settings_temp_cache_title),
                    subtitle = stringResource(R.string.settings_temp_cache_subtitle)
                ) {
                    RowTextAction(
                        text = stringResource(R.string.settings_temp_cache_clean_button),
                        onClick = {
                            HapticUtil.performUIHaptic(view)
                            viewModel.clearTempCache {
                                Toast.makeText(context, context.getString(R.string.settings_toast_temp_cache_cleared), Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.testTag("clear_temp_cache_button")
                    )
                }

                SettingsDivider()
                SettingsRow(
                    title = stringResource(R.string.settings_reset_history_title),
                    subtitle = stringResource(R.string.settings_reset_history_subtitle)
                ) {
                    RowTextAction(
                        text = stringResource(R.string.settings_reset_history_button),
                        isDestructive = true,
                        enabled = historyRecords.isNotEmpty(),
                        onClick = {
                            HapticUtil.performUIHaptic(view)
                            showResetDialog = true
                        },
                        modifier = Modifier.testTag("settings_clear_history_button")
                    )
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(20.dp))
            SettingsAboutCard(
                isDark = isDark,
                isCheckingForUpdates = isCheckingForUpdates,
                onCheckForUpdates = { viewModel.checkForUpdatesManually() },
                onOpenLicenses = onOpenLicenses
            )
        }
    }

    if (showLanguagePicker) {
        LanguagePickerDialog(
            selectedLanguage = appLanguage,
            onLanguageSelected = { language ->
                viewModel.setAppLanguage(language)
            },
            onDismiss = { showLanguagePicker = false },
            isSystemLanguageSupported = isSystemLanguageSupported
        )
    }
}

private fun swatchColorFor(
    palette: AppAccentPalette,
    isDark: Boolean,
    dynamicPrimary: Color
): Color = when (palette) {
    AppAccentPalette.DYNAMIC -> dynamicPrimary
    AppAccentPalette.EMERALD -> if (isDark) Color(0xFF47E695) else Color(0xFF065F46)
    AppAccentPalette.OCEAN -> if (isDark) Color(0xFF7DD3FC) else Color(0xFF075985)
    AppAccentPalette.VIOLET -> if (isDark) Color(0xFFD8B4FE) else Color(0xFF5B21B6)
    AppAccentPalette.CORAL -> if (isDark) Color(0xFFFDA4AF) else Color(0xFF9F1239)
    AppAccentPalette.AMBER -> if (isDark) Color(0xFFFDE047) else Color(0xFF92400E)
}

/** Lines up with the text of rows that have an icon. */
private val RowTextInset = 50.dp

@Composable
private fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    SectionLabel(text = title, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp))
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(content = content)
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        modifier = Modifier.padding(horizontal = 16.dp)
    )
}

@Composable
private fun SettingsRow(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 64.dp)
            .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        trailing()
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    switchTag: String
) {
    SettingsRow(title = title, subtitle = subtitle) {
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier
                .padding(end = 8.dp)
                .testTag(switchTag)
        )
    }
}

@Composable
private fun RowChevron() {
    Icon(
        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .padding(end = 8.dp)
            .size(22.dp)
    )
}

@Composable
private fun RowTextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isDestructive: Boolean = false,
    enabled: Boolean = true
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.textButtonColors(
            contentColor = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
        ),
        contentPadding = PaddingValues(horizontal = 12.dp),
        modifier = modifier
            .widthIn(max = 150.dp)
            .heightIn(min = 48.dp)
    ) {
        Text(text = text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}

/** "On" with an arrow to the system settings, or a button that asks for the permission. */
@Composable
private fun RowScope.PermissionState(isOn: Boolean, allowLabel: String, onAllow: () -> Unit, allowTag: String) {
    if (isOn) {
        Text(
            text = stringResource(R.string.settings_permission_on),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(4.dp))
        RowChevron()
    } else {
        RowTextAction(text = allowLabel, onClick = onAllow, modifier = Modifier.testTag(allowTag))
    }
}

/** Two columns, or one when a word of the app language would not fit in half the width. */
@Composable
private fun AccentGrid(
    selected: AppAccentPalette,
    swatchFor: (AppAccentPalette) -> Color,
    onSelect: (AppAccentPalette) -> Unit
) {
    val palettes = PaletteRows.flatten()
    val titleStyle = MaterialTheme.typography.titleSmall
    val subtitleStyle = MaterialTheme.typography.bodySmall
    // One word per line, so a single measurement per style finds the widest word
    val titleWords = palettes.map { stringResource(it.labelResId) }.joinToString("\n").replace(' ', '\n')
    val subtitleWords = palettes.map { stringResource(it.subtitleResId) }.joinToString("\n").replace(' ', '\n')
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val widestWord = remember(titleWords, subtitleWords, density) {
        val widest = maxOf(
            measurer.measure(titleWords, titleStyle).size.width,
            measurer.measure(subtitleWords, subtitleStyle).size.width
        )
        with(density) { widest.toDp() }
    }

    BoxWithConstraints {
        val textWidth = (maxWidth - 4.dp) / 2 - AccentTextInset
        val rows = if (widestWord > textWidth) palettes.map { listOf(it) } else PaletteRows
        Column(
            modifier = Modifier.selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            rows.forEach { rowPalettes ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    rowPalettes.forEach { palette ->
                        AccentOption(
                            palette = palette,
                            swatchColor = swatchFor(palette),
                            isSelected = selected == palette,
                            onSelect = { onSelect(palette) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

/** Space an accent option uses besides its text: padding, color dot and gap. */
private val AccentTextInset = 52.dp

@Composable
private fun AccentOption(
    palette: AppAccentPalette,
    swatchColor: Color,
    isSelected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .then(if (isSelected) Modifier.border(1.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = 56.dp)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag("accent_option_${palette.name.lowercase()}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .background(swatchColor, CircleShape)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Text(
                text = stringResource(palette.labelResId),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(palette.subtitleResId),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

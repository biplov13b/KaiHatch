package com.biplov.kaihatch.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SettingsBrightness
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.biplov.kaihatch.R
import com.biplov.kaihatch.data.GrantedFolderInfo
import com.biplov.kaihatch.data.StorageHelper
import com.biplov.kaihatch.model.AppLanguage
import com.biplov.kaihatch.model.AppThemeMode
import com.biplov.kaihatch.ui.HatchViewModel
import com.biplov.kaihatch.ui.components.ExpressiveCloverIcon
import com.biplov.kaihatch.ui.components.ExpressiveMotion
import com.biplov.kaihatch.ui.components.HapticUtil
import com.biplov.kaihatch.ui.components.LanguagePickerDialog
import com.biplov.kaihatch.ui.theme.Spacing

private const val TOTAL_ONBOARDING_STEPS = 4

@Composable
fun OnboardingScreen(
    viewModel: HatchViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val notificationsEnabled by viewModel.notificationsEnabled.collectAsStateWithLifecycle()
    val allFilesAccessEnabled by viewModel.allFilesAccessEnabled.collectAsStateWithLifecycle()
    val isAllFilesAccessSupported = remember { StorageHelper.isAllFilesAccessSupportedOnDevice() }
    val grantedFolder by viewModel.grantedFolder.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val appLanguage by viewModel.appLanguage.collectAsStateWithLifecycle()
    val isSystemLanguageSupported by viewModel.isSystemLanguageSupported.collectAsStateWithLifecycle()

    var currentStep by rememberSaveable { mutableIntStateOf(0) }
    var showLanguagePicker by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = currentStep > 0) {
        currentStep = (currentStep - 1).coerceAtLeast(0)
    }

    // Keep notification and folder permission state synced when returning from system dialogs/settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissionsState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.refreshPermissionsState()
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.onFolderPermissionGranted(uri)
        } else {
            viewModel.onFolderPickerCancelled()
        }
    }

    val allFilesAccessLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshPermissionsState()
    }

    val openAllFilesAccessSettings = {
        try {
            val intent = StorageHelper.createManageAllFilesAccessIntent(context)
            allFilesAccessLauncher.launch(intent)
        } catch (_: Exception) {
            try {
                allFilesAccessLauncher.launch(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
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

    val topBarInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag("onboarding_root"),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 560.dp)
                    .padding(
                        top = topBarInset + 12.dp,
                        bottom = bottomBarInset + 16.dp,
                        start = 20.dp,
                        end = 20.dp
                    ),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Bar: Step Indicator + Visible Corner Skip Option
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.testTag("onboarding_step_indicators")
                    ) {
                        for (index in 0 until TOTAL_ONBOARDING_STEPS) {
                            val isActive = index == currentStep
                            val isCompleted = index < currentStep
                            val pillWidth by animateDpAsState(
                                targetValue = if (isActive) 28.dp else 10.dp,
                                animationSpec = ExpressiveMotion.AccordionDpSpring,
                                label = "onboarding_step_pill_width_$index"
                            )
                            val pillColorState = animateColorAsState(
                                targetValue = when {
                                    isActive -> primary
                                    isCompleted -> primary.copy(alpha = 0.45f)
                                    else -> MaterialTheme.colorScheme.surfaceContainerHighest
                                },
                                animationSpec = ExpressiveMotion.AccordionColorSpring,
                                label = "onboarding_step_pill_color_$index"
                            )
                            Box(
                                modifier = Modifier
                                    .height(6.dp)
                                    .width(pillWidth)
                                    .clip(CircleShape)
                                    .drawBehind { drawRect(color = pillColorState.value) }
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.onboarding_step_count, currentStep + 1, TOTAL_ONBOARDING_STEPS),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    TextButton(
                        onClick = { viewModel.skipOnboarding() },
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("onboarding_skip_button")
                    ) {
                        Text(
                            text = stringResource(R.string.action_skip),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Main Scrollable Step Content
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    AnimatedContent(
                        targetState = currentStep,
                        transitionSpec = {
                            fadeIn(animationSpec = tween(180)) togetherWith fadeOut(animationSpec = tween(140))
                        },
                        label = "onboarding_step_transition"
                    ) { step ->
                        val stepScrollState = rememberScrollState()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(stepScrollState),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            when (step) {
                                0 -> OnboardingWelcomeStep(
                                    selectedLanguage = appLanguage,
                                    isSystemLanguageSupported = isSystemLanguageSupported,
                                    onOpenLanguagePicker = { showLanguagePicker = true }
                                )
                                1 -> OnboardingWhatIsKaiHatchStep()
                                2 -> OnboardingPermissionsAndDestinationStep(
                                    notificationsEnabled = notificationsEnabled,
                                    isAllFilesAccessSupported = isAllFilesAccessSupported,
                                    allFilesAccessEnabled = allFilesAccessEnabled,
                                    grantedFolder = grantedFolder,
                                    onRequestNotifications = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationsEnabled) {
                                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        } else {
                                            try {
                                                val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                                }
                                                context.startActivity(intent)
                                            } catch (_: Exception) {
                                                try {
                                                    val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                        data = Uri.fromParts("package", context.packageName, null)
                                                    }
                                                    context.startActivity(fallback)
                                                } catch (_: Exception) {}
                                            }
                                        }
                                    },
                                    onRequestAllFilesAccess = openAllFilesAccessSettings,
                                    onSelectFolder = {
                                        folderPickerLauncher.launch(null)
                                    }
                                )
                                3 -> OnboardingAppearanceStep(
                                    selectedThemeMode = themeMode,
                                    onSelectThemeMode = { mode ->
                                        viewModel.setThemeMode(mode)
                                    }
                                )
                            }
                        }
                    }
                }

                // Bottom Navigation Controls: Back + Next / Get Started
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (currentStep > 0) {
                        OutlinedButton(
                            onClick = { currentStep = (currentStep - 1).coerceAtLeast(0) },
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("onboarding_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_back),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.width(8.dp))
                    }

                    if (currentStep < TOTAL_ONBOARDING_STEPS - 1) {
                        Button(
                            onClick = { currentStep = (currentStep + 1).coerceAtMost(TOTAL_ONBOARDING_STEPS - 1) },
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = primary,
                                contentColor = onPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("onboarding_next_button")
                        ) {
                            Text(
                                text = stringResource(R.string.action_next),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else {
                        Button(
                            onClick = { viewModel.completeOnboarding() },
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = primary,
                                contentColor = onPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 28.dp, vertical = 12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("onboarding_get_started_button")
                        ) {
                            Text(
                                text = stringResource(R.string.action_get_started),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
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

@Composable
private fun OnboardingWelcomeStep(
    selectedLanguage: AppLanguage,
    isSystemLanguageSupported: Boolean,
    onOpenLanguagePicker: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("onboarding_step_welcome"),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        ExpressiveCloverIcon(
            icon = Icons.Default.Bolt,
            containerColor = primaryContainer,
            iconColor = primary,
            size = 64.dp
        )

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = stringResource(R.string.onboarding_welcome_title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = stringResource(R.string.onboarding_welcome_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 24.sp
            )
        }

        // Material 3 Expressive full-width tonal row for App Language
        val view = LocalView.current
        val effectiveSelectedLanguage = if (selectedLanguage == AppLanguage.SYSTEM && !isSystemLanguageSupported) {
            AppLanguage.ENGLISH
        } else {
            selectedLanguage
        }
        val selectedLanguageDisplayName = when (effectiveSelectedLanguage) {
            AppLanguage.SYSTEM -> stringResource(R.string.language_system_default)
            else -> effectiveSelectedLanguage.nativeName
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .clickable(role = Role.Button) {
                    HapticUtil.performUIHaptic(view)
                    onOpenLanguagePicker()
                }
                .testTag("onboarding_language_selector"),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Language,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_language_title),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = selectedLanguageDisplayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                OnboardingFeatureRow(
                    icon = Icons.Default.Bolt,
                    title = stringResource(R.string.onboarding_feature_inplace_title),
                    subtitle = stringResource(R.string.onboarding_feature_inplace_subtitle)
                )
                OnboardingFeatureRow(
                    icon = Icons.Default.Storage,
                    title = stringResource(R.string.onboarding_feature_local_title),
                    subtitle = stringResource(R.string.onboarding_feature_local_subtitle)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.lg)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = stringResource(R.string.onboarding_supported_formats),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingWhatIsKaiHatchStep() {
    val primary = MaterialTheme.colorScheme.primary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("onboarding_step_what_is_kaihatch"),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        ExpressiveCloverIcon(
            icon = Icons.Default.Storage,
            containerColor = primaryContainer,
            iconColor = primary,
            size = 56.dp
        )

        Text(
            text = stringResource(R.string.onboarding_what_is_title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface
        )

        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Text(
                text = stringResource(R.string.onboarding_what_is_p1),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.onboarding_what_is_p2),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(R.string.onboarding_what_is_p3),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(R.string.onboarding_what_is_p4),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Visible Destructive Operation Note
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("onboarding_hatch_mode_warning"),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.tertiaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = stringResource(R.string.onboarding_warning_cd),
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = stringResource(R.string.onboarding_warning_text),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    lineHeight = 20.sp
                )
            }
        }
    }
}

@Composable
private fun OnboardingPermissionsAndDestinationStep(
    notificationsEnabled: Boolean,
    isAllFilesAccessSupported: Boolean,
    allFilesAccessEnabled: Boolean,
    grantedFolder: GrantedFolderInfo?,
    onRequestNotifications: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onSelectFolder: () -> Unit
) {
    val view = LocalView.current
    val primary = MaterialTheme.colorScheme.primary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("onboarding_step_permissions"),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        ExpressiveCloverIcon(
            icon = Icons.Default.FolderSpecial,
            containerColor = primaryContainer,
            iconColor = primary,
            size = 56.dp
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.onboarding_permissions_title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.onboarding_permissions_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 20.sp
            )
        }

        OnboardingListGroup {
            OnboardingListRow(
                icon = Icons.Default.Notifications,
                title = stringResource(R.string.onboarding_notifications_title),
                subtitle = stringResource(R.string.onboarding_notifications_disabled_subtitle),
                modifier = Modifier.testTag("onboarding_notifications_card")
            ) {
                if (notificationsEnabled) {
                    OnboardingGrantedStatus(text = stringResource(R.string.onboarding_permission_granted))
                } else {
                    OnboardingRowButton(
                        text = stringResource(R.string.settings_notifications_allow),
                        onClick = onRequestNotifications,
                        modifier = Modifier.testTag("onboarding_request_notification_button")
                    )
                }
            }

            if (isAllFilesAccessSupported) {
                OnboardingListRow(
                    icon = Icons.Default.Security,
                    title = stringResource(R.string.settings_all_files_access_title),
                    subtitle = stringResource(R.string.onboarding_all_files_access_subtitle),
                    modifier = Modifier.testTag("onboarding_all_files_access_card")
                ) {
                    if (allFilesAccessEnabled) {
                        OnboardingGrantedStatus(
                            text = stringResource(R.string.onboarding_all_files_status_granted),
                            modifier = Modifier.testTag("onboarding_all_files_access_status")
                        )
                    } else {
                        OnboardingRowButton(
                            text = stringResource(R.string.settings_all_files_access_allow),
                            onClick = {
                                HapticUtil.performUIHaptic(view)
                                onRequestAllFilesAccess()
                            },
                            modifier = Modifier.testTag("onboarding_request_all_files_access_button")
                        )
                    }
                }
            }

            OnboardingListRow(
                icon = Icons.Default.FolderOpen,
                title = stringResource(R.string.onboarding_destination_title),
                subtitle = grantedFolder?.readablePath
                    ?: stringResource(R.string.onboarding_destination_default_subtitle),
                modifier = Modifier.testTag("onboarding_destination_card")
            ) {
                OnboardingRowButton(
                    text = if (grantedFolder != null) {
                        stringResource(R.string.extract_destination_change)
                    } else {
                        stringResource(R.string.onboarding_destination_choose)
                    },
                    onClick = onSelectFolder,
                    modifier = Modifier.testTag("onboarding_select_destination_button")
                )
            }
        }
    }
}

/** Rows that belong together: one rounded group with thin seams between rows. */
@Composable
private fun OnboardingListGroup(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp)),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        content = content
    )
}

@Composable
private fun OnboardingListRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.lg)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        trailing()
    }
}

@Composable
private fun OnboardingGrantedStatus(text: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        Icon(
            imageVector = Icons.Default.Check,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun OnboardingRowButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.sm),
        modifier = modifier
    ) {
        Text(text = text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun OnboardingAppearanceStep(
    selectedThemeMode: AppThemeMode,
    onSelectThemeMode: (AppThemeMode) -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer

    val themeOptions = listOf(
        Triple(
            AppThemeMode.LIGHT,
            stringResource(R.string.onboarding_theme_light_title),
            stringResource(R.string.onboarding_theme_light_subtitle) to Icons.Default.LightMode
        ),
        Triple(
            AppThemeMode.DARK,
            stringResource(R.string.onboarding_theme_dark_title),
            stringResource(R.string.onboarding_theme_dark_subtitle) to Icons.Default.DarkMode
        ),
        Triple(
            AppThemeMode.SYSTEM,
            stringResource(R.string.onboarding_theme_system_title),
            stringResource(R.string.onboarding_theme_system_subtitle) to Icons.Default.SettingsBrightness
        )
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("onboarding_step_appearance"),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        ExpressiveCloverIcon(
            icon = Icons.Default.Palette,
            containerColor = primaryContainer,
            iconColor = primary,
            size = 56.dp
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.onboarding_appearance_title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.onboarding_appearance_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 20.sp
            )
        }

        OnboardingListGroup(modifier = Modifier.selectableGroup()) {
            themeOptions.forEach { (mode, displayTitle, subtitleAndIcon) ->
                val (subtitle, icon) = subtitleAndIcon
                val isSelected = selectedThemeMode == mode
                OnboardingListRow(
                    icon = icon,
                    title = displayTitle,
                    subtitle = subtitle,
                    modifier = Modifier
                        .testTag("onboarding_theme_${mode.name.lowercase()}")
                        .selectable(
                            selected = isSelected,
                            role = Role.RadioButton,
                            onClick = { onSelectThemeMode(mode) }
                        )
                ) {
                    RadioButton(selected = isSelected, onClick = null)
                }
            }
        }
    }
}

@Composable
private fun OnboardingFeatureRow(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.lg)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

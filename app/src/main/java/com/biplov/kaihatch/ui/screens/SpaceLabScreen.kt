package com.biplov.kaihatch.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.biplov.kaihatch.R
import com.biplov.kaihatch.data.StorageHelper
import com.biplov.kaihatch.ui.HatchViewModel
import com.biplov.kaihatch.ui.LabSampleError
import com.biplov.kaihatch.ui.components.ExpressiveCleanHeader

private val SpaceLabSteps = listOf(
    R.string.spacelab_step1_title to R.string.spacelab_step1_desc,
    R.string.spacelab_step2_title to R.string.spacelab_step2_desc,
    R.string.spacelab_step3_title to R.string.spacelab_step3_desc,
    R.string.spacelab_step4_title to R.string.spacelab_step4_desc,
    R.string.spacelab_step5_title to R.string.spacelab_step5_desc
)

private val SampleSizesMb = listOf(3, 10, 25)

@Composable
fun SpaceLabScreen(
    viewModel: HatchViewModel,
    topInsetPadding: androidx.compose.ui.unit.Dp = 0.dp,
    modifier: Modifier = Modifier
) {
    val freeSpace by viewModel.deviceFreeSpace.collectAsStateWithLifecycle()
    val totalSpace by viewModel.deviceTotalSpace.collectAsStateWithLifecycle()
    val isGenerating by viewModel.labGenerating.collectAsStateWithLifecycle()
    val generatingSizeMb by viewModel.labGeneratingSizeMb.collectAsStateWithLifecycle()
    val sampleError by viewModel.labError.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = topInsetPadding + 12.dp, bottom = 140.dp)
    ) {
        ExpressiveCleanHeader(
            title = stringResource(R.string.spacelab_header_title),
            subtitle = stringResource(R.string.spacelab_header_subtitle)
        )

        StorageSummary(freeSpace = freeSpace, totalSpace = totalSpace)

        LabHeading(stringResource(R.string.spacelab_how_it_works_title))
        Column(
            modifier = Modifier.testTag("how_kaihatch_works_card"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SpaceLabSteps.forEachIndexed { idx, (titleRes, descRes) ->
                Row {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${idx + 1}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(titleRes),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(descRes),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        LabHeading(stringResource(R.string.spacelab_try_title))
        Text(
            text = stringResource(R.string.spacelab_try_help),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(12.dp))
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("generate_test_packages_card")
        ) {
            Column {
                SampleSizesMb.forEachIndexed { idx, sizeMb ->
                    if (idx > 0) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                    SampleRow(
                        sizeMb = sizeMb,
                        isCreating = generatingSizeMb == sizeMb,
                        canCreate = !isGenerating,
                        error = sampleError?.takeIf { it.sizeMb == sizeMb },
                        onCreate = { viewModel.generateTestPackage(sizeMb) }
                    )
                }
            }
        }
    }
}

@Composable
private fun LabHeading(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(top = 28.dp, bottom = 10.dp)
    )
}

@Composable
private fun StorageSummary(freeSpace: Long, totalSpace: Long) {
    val usedSpace = (totalSpace - freeSpace).coerceAtLeast(0L)
    val usedFraction = if (totalSpace > 0L) (usedSpace.toFloat() / totalSpace).coerceIn(0f, 1f) else 0f
    Column(
        modifier = Modifier
            .padding(top = 20.dp)
            .testTag("device_storage_card")
    ) {
        Row {
            Text(
                text = StorageHelper.formatBytesForDisplay(freeSpace),
                style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.alignByBaseline()
            )
            Text(
                text = stringResource(R.string.spacelab_free),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .alignByBaseline()
            )
        }
        LinearProgressIndicator(
            progress = { usedFraction },
            color = if (usedFraction > 0.85f) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            strokeCap = StrokeCap.Round,
            gapSize = 0.dp,
            drawStopIndicator = {},
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp)
                .height(8.dp)
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf(R.string.spacelab_used to usedSpace, R.string.spacelab_total to totalSpace).forEach { (labelRes, bytes) ->
                Text(
                    text = stringResource(labelRes, StorageHelper.formatBytesForDisplay(bytes)),
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SampleRow(
    sizeMb: Int,
    isCreating: Boolean,
    canCreate: Boolean,
    error: LabSampleError?,
    onCreate: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(
                    R.string.spacelab_sample_name,
                    StorageHelper.isolateLtr("$sizeMb MB")
                ),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (isCreating || error != null) {
                Text(
                    text = stringResource(
                        when {
                            isCreating -> R.string.spacelab_creating
                            error?.outOfSpace == true -> R.string.spacelab_error_space
                            else -> R.string.spacelab_error_other
                        }
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isCreating) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("sample_status_${sizeMb}mb")
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        if (isCreating) {
            CircularProgressIndicator(
                strokeWidth = 2.5.dp,
                modifier = Modifier
                    .padding(end = 12.dp)
                    .size(22.dp)
            )
        } else {
            OutlinedButton(
                onClick = onCreate,
                enabled = canCreate,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                contentPadding = PaddingValues(horizontal = 16.dp),
                modifier = Modifier.testTag("generate_${sizeMb}mb_button")
            ) {
                Text(stringResource(if (error != null) R.string.update_action_retry else R.string.spacelab_create_button))
            }
        }
    }
}

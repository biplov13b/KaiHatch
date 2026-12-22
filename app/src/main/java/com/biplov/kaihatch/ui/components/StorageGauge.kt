package com.biplov.kaihatch.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.biplov.kaihatch.R
import com.biplov.kaihatch.data.StorageHelper
import com.biplov.kaihatch.model.PreExtractionStoragePlan
import com.biplov.kaihatch.model.PlanModeVerdict

@Composable
fun StorageGauge(
    archiveBytes: Long,
    uncompressedBytes: Long,
    currentArchiveOnDisk: Long,
    extractedOnDisk: Long,
    isHatchMode: Boolean,
    deviceFreeBytes: Long = 0L,
    hatchPeakOverrideBytes: Long = 0L,
    storagePlan: PreExtractionStoragePlan? = null,
    modifier: Modifier = Modifier
) {
    val standardPeakBytes = (storagePlan?.standardTotalPeakBytes ?: (archiveBytes + uncompressedBytes)).coerceAtLeast(1L)
    val hatchPeakBytes = maxOf(
        storagePlan?.hatchTotalPeakBytes ?: hatchPeakOverrideBytes,
        maxOf(archiveBytes, uncompressedBytes)
    ).coerceAtLeast(1L)
    val savedBytes = (standardPeakBytes - hatchPeakBytes).coerceAtLeast(0L)
    val savingsPercent = ((savedBytes.toDouble() / standardPeakBytes.toDouble()) * 100.0).toInt()

    val isLiveExtracting = extractedOnDisk > 0L || currentArchiveOnDisk != archiveBytes
    val usedFraction = when {
        !isHatchMode -> 1f
        isLiveExtracting -> (currentArchiveOnDisk + extractedOnDisk).toFloat() / standardPeakBytes.toFloat()
        else -> hatchPeakBytes.toFloat() / standardPeakBytes.toFloat()
    }.coerceIn(0f, 1f)
    val animatedUsedFraction by animateFloatAsState(
        targetValue = usedFraction,
        animationSpec = ExpressiveMotion.ProgressSpring,
        label = "storage_peak_fraction"
    )

    val standardPeakFormatted = remember(standardPeakBytes) { StorageHelper.formatBytesForDisplay(standardPeakBytes) }
    val hatchPeakFormatted = remember(hatchPeakBytes) { StorageHelper.formatBytesForDisplay(hatchPeakBytes) }
    val savedBytesFormatted = remember(standardPeakBytes, hatchPeakBytes) {
        StorageHelper.formatConsistentSavedBytes(standardPeakBytes, hatchPeakBytes)
    }
    val archiveFormatted = remember(archiveBytes) { StorageHelper.formatBytesForDisplay(archiveBytes) }
    val unpackedFormatted = remember(uncompressedBytes) { StorageHelper.formatBytesForDisplay(uncompressedBytes) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.storage_gauge_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.alignByBaseline()
            )
            Text(
                text = stringResource(
                    if (isLiveExtracting) R.string.storage_gauge_badge_live else R.string.storage_gauge_badge_estimated
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.alignByBaseline()
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Side-by-Side Peak Comparison Boxes: "Standard peak" vs "In-place peak"
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PeakComparisonBox(
                label = stringResource(R.string.storage_gauge_standard_peak),
                value = standardPeakFormatted,
                isHighlighted = !isHatchMode,
                modifier = Modifier.weight(1f)
            )
            PeakComparisonBox(
                label = stringResource(R.string.storage_gauge_inplace_peak),
                value = hatchPeakFormatted,
                isHighlighted = isHatchMode,
                modifier = Modifier.weight(1f)
            )
        }

        val showHatchFitsNotice = if (storagePlan != null) {
            storagePlan.isDestinationCapacityReliable &&
                storagePlan.standardVerdict == PlanModeVerdict.INSUFFICIENT_SPACE &&
                storagePlan.hatchVerdict == PlanModeVerdict.FITS_SAFELY
        } else {
            deviceFreeBytes > 0L && standardPeakBytes > deviceFreeBytes && hatchPeakBytes <= deviceFreeBytes
        }

        if (showHatchFitsNotice) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.storage_gauge_fits_notice),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (isHatchMode) {
            StorageBreakdownRow(
                label = stringResource(
                    if (isLiveExtracting) R.string.storage_gauge_saved_live else R.string.storage_gauge_saved_estimated
                ),
                value = savedBytesFormatted + " · " +
                    stringResource(R.string.storage_gauge_percent_less, savingsPercent),
                emphasized = true
            )
        } else {
            Text(
                text = stringResource(R.string.storage_gauge_standard_intact_format, standardPeakFormatted),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedUsedFraction)
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        Spacer(modifier = Modifier.height(12.dp))

        // Breakdown Rows: Archive size & Extracted size
        StorageBreakdownRow(
            label = stringResource(R.string.storage_gauge_archive_size),
            value = archiveFormatted
        )
        Spacer(modifier = Modifier.height(8.dp))
        StorageBreakdownRow(
            label = stringResource(R.string.storage_gauge_extracted_size),
            value = unpackedFormatted
        )

        if (storagePlan != null) {
            val activeTempWorking = if (isHatchMode && storagePlan.isHatchModeSupported) {
                storagePlan.hatchTempWorkingBytes
            } else {
                storagePlan.standardTempWorkingBytes
            }
            val stdAdditionalFormatted = remember(storagePlan.standardPeakAdditionalBytes) {
                StorageHelper.formatBytesForDisplay(storagePlan.standardPeakAdditionalBytes)
            }
            val hatchAdditionalFormatted = remember(storagePlan.hatchPeakAdditionalBytes, storagePlan.isHatchModeSupported) {
                if (storagePlan.isHatchModeSupported) {
                    StorageHelper.formatBytesForDisplay(storagePlan.hatchPeakAdditionalBytes)
                } else null
            }
            val tempWorkingFormatted = remember(activeTempWorking) { StorageHelper.formatBytesForDisplay(activeTempWorking) }
            val reserveFormatted = remember(storagePlan.safetyReserveBytes) { StorageHelper.formatBytesForDisplay(storagePlan.safetyReserveBytes) }
            val destFreeFormatted = remember(storagePlan.destinationFreeBytes, storagePlan.isDestinationCapacityReliable) {
                if (storagePlan.isDestinationCapacityReliable && storagePlan.destinationFreeBytes != null) {
                    StorageHelper.formatBytesForDisplay(storagePlan.destinationFreeBytes)
                } else null
            }

            Spacer(modifier = Modifier.height(8.dp))
            StorageBreakdownRow(
                label = stringResource(R.string.storage_planner_standard_additional),
                value = stdAdditionalFormatted
            )
            Spacer(modifier = Modifier.height(8.dp))
            StorageBreakdownRow(
                label = stringResource(R.string.storage_planner_inplace_additional),
                value = hatchAdditionalFormatted ?: stringResource(R.string.storage_planner_unsupported)
            )
            Spacer(modifier = Modifier.height(8.dp))
            StorageBreakdownRow(
                label = stringResource(R.string.storage_planner_temp_working),
                value = tempWorkingFormatted
            )
            Spacer(modifier = Modifier.height(8.dp))
            StorageBreakdownRow(
                label = stringResource(R.string.storage_planner_safety_reserve),
                value = reserveFormatted
            )
            Spacer(modifier = Modifier.height(8.dp))
            StorageBreakdownRow(
                label = stringResource(R.string.storage_planner_destination_free),
                value = destFreeFormatted ?: stringResource(R.string.storage_planner_unknown_saf)
            )
        }

        if (isLiveExtracting) {
            Spacer(modifier = Modifier.height(8.dp))
            val archiveNowFormatted = remember(currentArchiveOnDisk) { StorageHelper.formatBytesForDisplay(currentArchiveOnDisk) }
            val extractedNowFormatted = remember(extractedOnDisk) { StorageHelper.formatBytesForDisplay(extractedOnDisk) }
            StorageBreakdownRow(
                label = stringResource(R.string.storage_gauge_live_disk_usage),
                value = stringResource(R.string.storage_gauge_live_disk_meta, archiveNowFormatted, extractedNowFormatted)
            )
        }
    }
}

@Composable
private fun PeakComparisonBox(
    label: String,
    value: String,
    isHighlighted: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(
                width = 1.dp,
                color = if (isHighlighted) MaterialTheme.colorScheme.primary else Color.Transparent,
                shape = RoundedCornerShape(16.dp)
            )
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun StorageBreakdownRow(
    label: String,
    value: String,
    emphasized: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (emphasized) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

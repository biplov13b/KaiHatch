package com.biplov.kaihatch.ui.screens

import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.biplov.kaihatch.R
import com.biplov.kaihatch.data.StorageHelper
import com.biplov.kaihatch.model.OperationRecord
import com.biplov.kaihatch.ui.HatchViewModel
import com.biplov.kaihatch.ui.components.ExpressiveCleanHeader
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    viewModel: HatchViewModel,
    topInsetPadding: androidx.compose.ui.unit.Dp = 0.dp,
    modifier: Modifier = Modifier
) {
    val records by viewModel.historyRepo.records.collectAsStateWithLifecycle()
    val totalReclaimed by viewModel.historyRepo.totalReclaimedBytes.collectAsStateWithLifecycle()
    val inPlaceCount = remember(records) { records.count { it.type == TYPE_IN_PLACE } }
    val today = rememberDayStart()
    val groups = remember(records, today) { records.groupBy { historyDayOf(it.timestamp, today) } }
    var showClearDialog by rememberSaveable { mutableStateOf(false) }

    if (showClearDialog) {
        ClearHistoryDialog(
            title = stringResource(R.string.history_clear_title),
            confirmLabel = stringResource(R.string.action_clear),
            recordCount = records.size,
            totalBytes = totalReclaimed,
            onConfirm = {
                viewModel.historyRepo.clearHistory()
                showClearDialog = false
            },
            onDismiss = { showClearDialog = false }
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = topInsetPadding + 8.dp, bottom = 244.dp)
    ) {
        item(key = "history_header", contentType = "history_header") {
            Row(
                modifier = Modifier.padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExpressiveCleanHeader(
                    title = stringResource(R.string.history_header_title),
                    modifier = Modifier.weight(1f)
                )
                if (records.isNotEmpty()) {
                    var showMenu by remember { mutableStateOf(false) }
                    Box {
                        RowIconButton(
                            icon = Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.action_actions),
                            onClick = { showMenu = true },
                            modifier = Modifier.testTag("history_menu_button")
                        )
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.history_clear_action)) },
                                onClick = {
                                    showMenu = false
                                    showClearDialog = true
                                },
                                modifier = Modifier.testTag("history_clear_menu_item")
                            )
                        }
                    }
                }
            }
        }

        if (records.isEmpty()) {
            item(key = "history_empty_state", contentType = "history_empty") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 72.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(40.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.history_empty_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.history_empty_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            // Packing does not count towards the total, so it only shows once something was unpacked in place.
            if (inPlaceCount > 0) {
                item(key = "history_total", contentType = "history_total") {
                    Column(
                        modifier = Modifier
                            .padding(top = 12.dp)
                            .testTag("cumulative_savings_hero_card")
                    ) {
                        Text(
                            text = StorageHelper.formatBytesForDisplay(totalReclaimed),
                            style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(
                                R.string.history_total_caption,
                                pluralStringResource(R.plurals.archive_count, inPlaceCount, inPlaceCount)
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            groups.forEach { (day, dayRecords) ->
                item(key = "history_day_${day.name}", contentType = "history_day") {
                    SectionLabel(
                        text = stringResource(day.labelRes),
                        modifier = Modifier.padding(top = 20.dp, bottom = 8.dp)
                    )
                }
                itemsIndexed(
                    items = dayRecords,
                    key = { _, rec -> rec.id },
                    contentType = { _, _ -> "history_record" }
                ) { idx, rec ->
                    val top = if (idx == 0) 24.dp else 0.dp
                    val bottom = if (idx == dayRecords.lastIndex) 24.dp else 0.dp
                    Surface(
                        shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("record_card_${rec.id}")
                    ) {
                        Column {
                            if (idx > 0) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                            HistoryRecordRow(rec, showDate = day == HistoryDay.EARLIER)
                        }
                    }
                }
            }
        }
    }
}

private const val TYPE_IN_PLACE = "HATCH_EXTRACT"
private const val TYPE_PACKED = "COMPRESS"

internal enum class HistoryDay(val labelRes: Int) {
    TODAY(R.string.history_today),
    YESTERDAY(R.string.history_yesterday),
    EARLIER(R.string.history_earlier)
}

/** Midnight today. Read again whenever the screen comes back, so the groups stay right overnight. */
@Composable
private fun rememberDayStart(): Long {
    var dayStart by remember { mutableStateOf(startOfDay(System.currentTimeMillis())) }
    LifecycleResumeEffect(Unit) {
        dayStart = startOfDay(System.currentTimeMillis())
        onPauseOrDispose { }
    }
    return dayStart
}

internal fun startOfDay(timeMillis: Long): Long = Calendar.getInstance().apply {
    timeInMillis = timeMillis
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

internal fun historyDayOf(timestamp: Long, todayStart: Long): HistoryDay {
    // Step back through the calendar, as days are not always 24 hours long.
    val yesterdayStart = Calendar.getInstance().apply {
        timeInMillis = todayStart
        add(Calendar.DAY_OF_YEAR, -1)
    }.timeInMillis
    return when {
        timestamp >= todayStart -> HistoryDay.TODAY
        timestamp >= yesterdayStart -> HistoryDay.YESTERDAY
        else -> HistoryDay.EARLIER
    }
}

/** "1.2 s", "41 s" or "1 min 28 s", in the words of the app language. */
internal fun formatDuration(durationMs: Long, locale: Locale): String {
    val format = MeasureFormat.getInstance(locale, MeasureFormat.FormatWidth.SHORT)
    if (durationMs < 10_000L) {
        val tenths = (durationMs / 100L).coerceAtLeast(1L) / 10.0
        return format.format(Measure(tenths, MeasureUnit.SECOND))
    }
    val totalSeconds = durationMs / 1000L
    val hours = totalSeconds / 3600L
    val minutes = totalSeconds % 3600L / 60L
    val seconds = totalSeconds % 60L
    val parts = buildList {
        if (hours > 0L) add(Measure(hours, MeasureUnit.HOUR))
        if (minutes > 0L) add(Measure(minutes, MeasureUnit.MINUTE))
        if (seconds > 0L && hours == 0L) add(Measure(seconds, MeasureUnit.SECOND))
    }
    return parts.joinToString(" ") { format.format(it) }
}

@Composable
private fun HistoryRecordRow(rec: OperationRecord, showDate: Boolean) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val isPacked = rec.type == TYPE_PACKED
    val whenText = remember(rec.timestamp, showDate, locale) {
        if (showDate) {
            val sameYear = Calendar.getInstance().get(Calendar.YEAR) ==
                Calendar.getInstance().apply { timeInMillis = rec.timestamp }.get(Calendar.YEAR)
            val pattern = DateFormat.getBestDateTimePattern(locale, if (sameYear) "MMMd" else "yMMMd")
            SimpleDateFormat(pattern, locale).format(Date(rec.timestamp))
        } else {
            val pattern = DateFormat.getBestDateTimePattern(
                locale,
                if (DateFormat.is24HourFormat(context)) "Hm" else "hm"
            )
            SimpleDateFormat(pattern, locale).format(Date(rec.timestamp))
        }
    }
    val what = stringResource(
        when (rec.type) {
            TYPE_IN_PLACE -> R.string.history_type_in_place
            TYPE_PACKED -> R.string.history_type_packed
            else -> R.string.history_type_extracted
        }
    )
    val size = if (isPacked && rec.reclaimedOrSavedSize > 0L) {
        StorageHelper.isolateLtr(
            StorageHelper.formatBytes(rec.originalSize) + " → " +
                StorageHelper.formatBytes((rec.originalSize - rec.reclaimedOrSavedSize).coerceAtLeast(0L))
        )
    } else {
        StorageHelper.formatBytesForDisplay(rec.originalSize)
    }
    // Packing counts what was put in the list, where a folder is one item.
    val count = pluralStringResource(
        if (isPacked) R.plurals.item_count else R.plurals.file_count,
        rec.entryCount,
        rec.entryCount
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = shortenMiddle(rec.sourceName),
                style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp),
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "$what · $whenText",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = listOf(size, count, formatDuration(rec.durationMs, locale)).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (rec.reclaimedOrSavedSize > 0L) {
            Text(
                text = stringResource(
                    if (isPacked) R.string.history_size_smaller else R.string.history_size_freed,
                    StorageHelper.formatBytesForDisplay(rec.reclaimedOrSavedSize)
                ),
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.End,
                modifier = Modifier
                    .padding(start = 12.dp)
                    .widthIn(max = 120.dp)
            )
        }
    }
}

/** Asks before deleting the history. Used here and by the reset in Settings. */
@Composable
internal fun ClearHistoryDialog(
    title: String,
    confirmLabel: String,
    recordCount: Int,
    totalBytes: Long,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    ConfirmRemovalDialog(
        title = title,
        body = stringResource(
            R.string.history_clear_body,
            recordCount,
            StorageHelper.formatBytesForDisplay(totalBytes)
        ),
        confirmLabel = confirmLabel,
        confirmTag = "confirm_clear_history_button",
        onConfirm = onConfirm,
        onDismiss = onDismiss
    )
}

@Composable
internal fun ConfirmRemovalDialog(
    title: String,
    body: String,
    confirmLabel: String,
    confirmTag: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.testTag(confirmTag)) {
                Text(confirmLabel, color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

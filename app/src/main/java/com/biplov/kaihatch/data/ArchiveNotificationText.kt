package com.biplov.kaihatch.data

import android.content.Context
import com.biplov.kaihatch.R
import com.biplov.kaihatch.model.CompressionProgress
import com.biplov.kaihatch.model.CompressionStatus
import com.biplov.kaihatch.model.ExtractionProgress
import com.biplov.kaihatch.model.ExtractionStatus
import java.text.NumberFormat

/** What a progress, finished or failed notification says. [detail] is the extra line shown when it is expanded. */
internal data class ArchiveNotificationText(
    val title: String,
    val line: String,
    val detail: String = "",
    val percent: String = "",
    val fraction: Float = 0f,
    val indeterminate: Boolean = false
)

/** Words every unpacking and packing notification in one place, so the app and the background worker agree. */
internal object ArchiveNotificationTexts {

    private const val SEPARATOR = " · "

    /** Returns null for states that show no progress notification. */
    fun unpacking(context: Context, progress: ExtractionProgress, archiveName: String): ArchiveNotificationText? {
        val fraction = progress.overallProgressFraction.coerceIn(0f, 1f)
        val percent = formatPercent(context, fraction)
        val remaining = (progress.totalUncompressedBytes - progress.bytesExtracted).coerceAtLeast(0L)
        return when (progress.status) {
            ExtractionStatus.ANALYZING -> preparing(context, R.string.notif_extracting_title, archiveName)

            ExtractionStatus.EXTRACTING, ExtractionStatus.TRUNCATING -> {
                val position = if (progress.totalFiles > 0) {
                    context.getString(
                        R.string.notif_file_position,
                        (progress.completedFiles + 1).coerceAtMost(progress.totalFiles),
                        progress.totalFiles
                    )
                } else ""
                running(
                    context = context,
                    title = context.getString(R.string.notif_extracting_title, archiveName),
                    leading = position,
                    currentFile = progress.currentFileName,
                    remainingBytes = remaining,
                    bytesPerSecond = progress.bytesPerSecond,
                    fraction = fraction,
                    percent = percent
                )
            }

            ExtractionStatus.PAUSING -> ArchiveNotificationText(
                title = context.getString(R.string.notif_pausing_title, archiveName),
                line = context.getString(R.string.notif_pausing_detail),
                percent = percent,
                fraction = fraction
            )

            ExtractionStatus.PAUSED -> ArchiveNotificationText(
                title = context.getString(R.string.notif_paused_title, archiveName),
                line = context.getString(
                    R.string.notif_paused_detail,
                    percent,
                    StorageHelper.formatBytesForDisplay(remaining)
                ),
                percent = percent,
                fraction = fraction
            )

            ExtractionStatus.FINALIZING -> ArchiveNotificationText(
                title = context.getString(R.string.extract_hud_finalizing_title),
                line = context.getString(R.string.notif_finishing_detail, archiveName),
                fraction = fraction,
                indeterminate = true
            )

            else -> null
        }
    }

    fun unpacked(context: Context, progress: ExtractionProgress, archiveName: String) = ArchiveNotificationText(
        title = context.getString(R.string.notif_extracted_title, archiveName),
        line = progress.problemText(context, canRestore = false)
            ?: countAndSize(context, progress.totalFiles, progress.bytesExtracted)
    )

    fun unpackFailed(context: Context, archiveName: String, progress: ExtractionProgress) =
        unpackFailed(context, archiveName, progress.shownReason(context, canRestore = false))

    fun unpackFailed(context: Context, archiveName: String, reason: String?) = ArchiveNotificationText(
        title = context.getString(R.string.notif_unpack_failed_title, archiveName),
        line = reason?.takeIf { it.isNotBlank() } ?: context.getString(R.string.update_failed_other)
    )

    fun packing(context: Context, progress: CompressionProgress, archiveName: String): ArchiveNotificationText {
        if (progress.status == CompressionStatus.PREPARING) {
            return preparing(context, R.string.notif_packing_title, archiveName)
        }
        val fraction = progress.overallProgressFraction.coerceIn(0f, 1f)
        val percent = formatPercent(context, fraction)
        return running(
            context = context,
            title = context.getString(R.string.notif_packing_title, archiveName),
            leading = context.getString(R.string.notif_percent_done, percent),
            currentFile = progress.currentFileName,
            remainingBytes = (progress.totalInputBytes - progress.processedInputBytes).coerceAtLeast(0L),
            bytesPerSecond = progress.bytesPerSecond,
            fraction = fraction,
            percent = percent
        )
    }

    fun packed(context: Context, fileCount: Int, archiveBytes: Long, archiveName: String) = ArchiveNotificationText(
        title = context.getString(R.string.notif_packed_title, archiveName),
        line = countAndSize(context, fileCount, archiveBytes)
    )

    fun packFailed(context: Context, archiveName: String, reason: String?) = ArchiveNotificationText(
        title = context.getString(R.string.notif_pack_failed_title, archiveName),
        line = reason?.takeIf { it.isNotBlank() && context.readsEnglish() } ?: context.getString(R.string.update_failed_other)
    )

    /** A rounded estimate, or null when the speed isn't known yet. */
    fun formatTimeLeft(context: Context, remainingBytes: Long, bytesPerSecond: Long): String? {
        if (bytesPerSecond <= 0L || remainingBytes <= 0L) return null
        val seconds = remainingBytes / bytesPerSecond
        if (seconds < 60L) return context.getString(R.string.notif_time_under_minute)
        val minutes = (seconds + 30L) / 60L
        return if (minutes < 60L) {
            context.getString(R.string.notif_time_minutes, minutes.toInt())
        } else {
            context.getString(R.string.notif_time_hours, (minutes / 60L).toInt(), (minutes % 60L).toInt())
        }
    }

    fun formatPercent(context: Context, fraction: Float): String {
        val whole = (fraction.coerceIn(0f, 1f) * 100f).toInt()
        return NumberFormat.getPercentInstance(context.resources.configuration.locales[0]).format(whole / 100.0)
    }

    private fun preparing(context: Context, titleRes: Int, archiveName: String) = ArchiveNotificationText(
        title = context.getString(titleRes, archiveName),
        line = context.getString(R.string.notif_preparing),
        indeterminate = true
    )

    private fun running(
        context: Context,
        title: String,
        leading: String,
        currentFile: String,
        remainingBytes: Long,
        bytesPerSecond: Long,
        fraction: Float,
        percent: String
    ): ArchiveNotificationText {
        val toGo = if (remainingBytes > 0L) {
            context.getString(R.string.notif_to_go, StorageHelper.formatBytesForDisplay(remainingBytes))
        } else ""
        val timeLeft = formatTimeLeft(context, remainingBytes, bytesPerSecond)
        val speed = if (bytesPerSecond > 0L) StorageHelper.isolateLtr("${StorageHelper.formatBytes(bytesPerSecond)}/s") else ""
        return ArchiveNotificationText(
            title = title,
            line = join(leading, timeLeft ?: toGo),
            detail = join(currentFile.trimEnd('/').substringAfterLast('/'), speed, if (timeLeft != null) toGo else ""),
            percent = percent,
            fraction = fraction
        )
    }

    private fun countAndSize(context: Context, fileCount: Int, bytes: Long): String {
        val count = if (fileCount > 0) {
            context.resources.getQuantityString(R.plurals.file_count, fileCount, fileCount)
        } else {
            ""
        }
        return join(count, StorageHelper.formatBytesForDisplay(bytes))
    }

    private fun join(vararg parts: String): String = parts.filter { it.isNotBlank() }.joinToString(SEPARATOR)
}

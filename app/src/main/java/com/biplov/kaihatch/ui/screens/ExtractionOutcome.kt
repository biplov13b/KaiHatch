package com.biplov.kaihatch.ui.screens

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.biplov.kaihatch.R
import com.biplov.kaihatch.data.StorageHelper
import com.biplov.kaihatch.model.ArchiveOpenFailure
import com.biplov.kaihatch.model.ExtractionProgress

/** What stopping, or running out of space, does to the archive. */
enum class ArchiveOutcome {
    /** Nothing was removed from it. */
    UNCHANGED,

    /** It still opens and holds the files that were not unpacked. */
    REBUILT,

    /** It was shortened, and Resume can unpack the rest. */
    RESUMABLE,

    /** It was shortened and cannot be resumed. */
    INCOMPLETE
}

private fun isSevenZip(archiveName: String): Boolean = archiveName.endsWith(".7z", ignoreCase = true)

private fun isZipBased(archiveName: String): Boolean =
    archiveName.endsWith(".zip", ignoreCase = true) || archiveName.endsWith(".apk", ignoreCase = true)

private fun isRar(archiveName: String): Boolean =
    archiveName.endsWith(".rar", ignoreCase = true) || archiveName.endsWith(".cbr", ignoreCase = true)

/** What will happen to the archive if unpacking is stopped now. */
internal fun ExtractionProgress.outcomeIfStopped(): ArchiveOutcome = when {
    isArchiveUnchanged -> ArchiveOutcome.UNCHANGED
    isSevenZip(archiveName) -> ArchiveOutcome.INCOMPLETE
    isZipBased(archiveName) || isRar(archiveName) -> ArchiveOutcome.REBUILT
    else -> ArchiveOutcome.RESUMABLE
}

/** What happened to the archive, once unpacking has stopped or failed. */
internal fun ExtractionProgress.outcomeAfterEnd(): ArchiveOutcome = when {
    isArchiveUnchanged -> ArchiveOutcome.UNCHANGED
    isArchiveRebuilt -> ArchiveOutcome.REBUILT
    isSevenZip(archiveName) -> ArchiveOutcome.INCOMPLETE
    else -> ArchiveOutcome.RESUMABLE
}

/** Name of the folder the files went to, or null if it is not known. */
internal fun ExtractionProgress.outputFolderName(): String? = outputDirectory
    ?.let { if (it.startsWith("content:")) Uri.decode(it) else it }
    ?.trimEnd('/')
    ?.substringAfterLast('/')
    ?.substringAfterLast(':')
    ?.trim()
    ?.takeIf { it.isNotEmpty() }

@Composable
internal fun stopQuestionBody(outcome: ArchiveOutcome, archiveName: String): String {
    val name = StorageHelper.isolateLtr(shortenMiddle(archiveName))
    return stringResource(
        when (outcome) {
            ArchiveOutcome.UNCHANGED -> R.string.stop_extraction_body_unchanged
            ArchiveOutcome.REBUILT -> R.string.stop_extraction_body_rebuild
            ArchiveOutcome.RESUMABLE -> R.string.stop_extraction_body_resume
            ArchiveOutcome.INCOMPLETE -> R.string.stop_extraction_body_lossy
        },
        name
    )
}

/** Where the unpacked files are and what is left of the archive. */
@Composable
internal fun endedSummary(progress: ExtractionProgress, hasResumeCard: Boolean): String {
    val name = StorageHelper.isolateLtr(shortenMiddle(progress.archiveName))
    val done = progress.completedFiles
    val total = progress.totalFiles
    val folder = progress.outputFolderName()?.let { StorageHelper.isolateLtr(shortenMiddle(it)) }

    val files = when {
        done <= 0 || folder == null -> null
        // TAR.GZ reports as many files in total as it has unpacked, because the real total is unknown.
        total > done -> stringResource(R.string.extract_stopped_files_of, done, total, folder)
        else -> stringResource(
            R.string.extract_stopped_files,
            pluralStringResource(R.plurals.file_count, done, done),
            folder
        )
    }
    val archive = when (progress.outcomeAfterEnd()) {
        ArchiveOutcome.UNCHANGED -> stringResource(R.string.extract_archive_unchanged)
        ArchiveOutcome.REBUILT ->
            if (total > done) stringResource(R.string.extract_archive_rebuilt, name, total - done) else null
        ArchiveOutcome.RESUMABLE ->
            if (hasResumeCard) stringResource(R.string.extract_archive_resumable, name) else null
        ArchiveOutcome.INCOMPLETE -> stringResource(R.string.extract_archive_incomplete, name)
    }
    return listOfNotNull(files, archive).joinToString(" ")
}

/** The plain explanation for an archive that didn't open, or null when the reported reason is the best one. */
internal val ArchiveOpenFailure.messageRes: Int?
    get() = when (this) {
        ArchiveOpenFailure.NOT_AN_ARCHIVE -> R.string.open_failed_not_archive
        ArchiveOpenFailure.DAMAGED -> R.string.open_failed_damaged
        ArchiveOpenFailure.MULTI_PART_RAR -> R.string.open_failed_multi_part_rar
        ArchiveOpenFailure.OTHER -> null
    }

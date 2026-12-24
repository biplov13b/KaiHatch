package com.biplov.kaihatch.data

import android.content.Context
import com.biplov.kaihatch.R
import com.biplov.kaihatch.model.ExtractionProgress
import com.biplov.kaihatch.model.UnpackProblem

private const val MAX_NAMES = 3

/** The plain explanation of what stopped unpacking, or null when the reported reason is the best one. */
internal fun ExtractionProgress.problemText(context: Context, canRestore: Boolean): String? = when (problem) {
    null -> null
    UnpackProblem.WRONG_PASSWORD -> context.getString(R.string.unpack_wrong_password)
    UnpackProblem.PASSWORD_NEEDED -> context.getString(R.string.unpack_password_needed)
    UnpackProblem.UNSUPPORTED_ENCRYPTION -> context.getString(R.string.unpack_encryption_unsupported)
    UnpackProblem.DAMAGED_FILE -> {
        val stopped = context.getString(R.string.unpack_damaged_stopped, damagedNames())
        if (canRestore) {
            val standard = context.getString(R.string.extract_method_standard_title)
            stopped + " " + context.getString(R.string.unpack_damaged_restore_hint, standard)
        } else {
            stopped
        }
    }
    UnpackProblem.DAMAGED_FILE_IN_RAR -> context.getString(R.string.unpack_damaged_stopped, damagedNames()) + " " +
        context.getString(R.string.unpack_rar_rest_hint, context.getString(R.string.extract_method_standard_title))
    UnpackProblem.DAMAGED_FILES_KEPT -> context.getString(R.string.unpack_damaged_kept, damagedNames())
    UnpackProblem.DAMAGED_FILES_SKIPPED -> context.getString(R.string.unpack_damaged_skipped, damagedNames())
    UnpackProblem.NOT_ENOUGH_MEMORY -> context.getString(R.string.unpack_needs_memory)
}

/**
 * Why unpacking stopped, for the screen and the notification. The engine only explains rare errors in
 * English, so other languages get a plain sentence and find the details in the diagnostics.
 */
internal fun ExtractionProgress.shownReason(context: Context, canRestore: Boolean): String? =
    problemText(context, canRestore) ?: when {
        errorMessage.isNullOrBlank() || openFailure != null -> errorMessage
        context.readsEnglish() -> errorMessage
        else -> context.getString(R.string.unpack_failed_other)
    }

/** Technical reasons only exist in English, so they are only shown to people who use the app in English. */
internal fun Context.readsEnglish(): Boolean = resources.configuration.locales[0].language == "en"

/** Names the damaged files that unpacking in place kept, for a job that ended before it could say so. */
internal fun keptDamagedFilesText(context: Context, paths: Collection<String>): String? {
    if (paths.isEmpty()) return null
    return context.getString(R.string.unpack_damaged_kept, shownNames(paths.map { it.substringAfterLast('/') }))
}

private fun ExtractionProgress.damagedNames(): String = shownNames(damagedFiles)

private fun shownNames(names: List<String>): String {
    val shown = names.take(MAX_NAMES).joinToString(", ") { StorageHelper.isolateLtr(it) }
    return if (names.size > MAX_NAMES) "$shown, …" else shown
}

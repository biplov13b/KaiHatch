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
    UnpackProblem.DAMAGED_FILES_KEPT -> context.getString(R.string.unpack_damaged_kept, damagedNames())
    UnpackProblem.DAMAGED_FILES_SKIPPED -> context.getString(R.string.unpack_damaged_skipped, damagedNames())
}

private fun ExtractionProgress.damagedNames(): String {
    val shown = damagedFiles.take(MAX_NAMES).joinToString(", ") { StorageHelper.isolateLtr(it) }
    return if (damagedFiles.size > MAX_NAMES) "$shown, …" else shown
}

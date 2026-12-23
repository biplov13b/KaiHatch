package com.biplov.kaihatch.ui.theme

import android.content.Context
import android.os.Build
import androidx.core.content.ContextCompat
import com.biplov.kaihatch.model.AppAccentPalette

/** The accent as Android uses it in notifications. Android lightens it by itself on dark backgrounds. */
internal fun AppAccentPalette.notificationColor(context: Context): Int = when (this) {
    AppAccentPalette.DYNAMIC -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ContextCompat.getColor(context, android.R.color.system_accent1_600)
    } else {
        0xFF115E59.toInt()
    }
    AppAccentPalette.EMERALD -> 0xFF065F46.toInt()
    AppAccentPalette.OCEAN -> 0xFF075985.toInt()
    AppAccentPalette.VIOLET -> 0xFF5B21B6.toInt()
    AppAccentPalette.CORAL -> 0xFF9F1239.toInt()
    AppAccentPalette.AMBER -> 0xFF92400E.toInt()
}

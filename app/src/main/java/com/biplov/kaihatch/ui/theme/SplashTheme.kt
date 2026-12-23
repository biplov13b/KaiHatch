package com.biplov.kaihatch.ui.theme

import android.app.Activity
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.annotation.StyleRes
import com.biplov.kaihatch.R
import com.biplov.kaihatch.model.AppAccentPalette
import com.biplov.kaihatch.model.AppThemeMode

/** Matches the next launch's splash screen to the chosen theme and accent. Older Android versions show no logo. */
internal fun Activity.updateSplashTheme(themeMode: AppThemeMode, accentPalette: AppAccentPalette) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        splashScreen.setSplashScreenTheme(splashThemeFor(themeMode, accentPalette))
    }
}

@StyleRes
@RequiresApi(Build.VERSION_CODES.S)
internal fun splashThemeFor(themeMode: AppThemeMode, accentPalette: AppAccentPalette): Int = when (accentPalette) {
    AppAccentPalette.DYNAMIC -> themeMode.pick(
        dark = R.style.Theme_App_Starting_Dynamic_Dark,
        light = R.style.Theme_App_Starting_Dynamic_Light,
        system = R.style.Theme_App_Starting_Dynamic_System
    )
    AppAccentPalette.EMERALD -> themeMode.pick(
        dark = R.style.Theme_App_Starting_Emerald_Dark,
        light = R.style.Theme_App_Starting_Emerald_Light,
        system = R.style.Theme_App_Starting_Emerald_System
    )
    AppAccentPalette.OCEAN -> themeMode.pick(
        dark = R.style.Theme_App_Starting_Ocean_Dark,
        light = R.style.Theme_App_Starting_Ocean_Light,
        system = R.style.Theme_App_Starting_Ocean_System
    )
    AppAccentPalette.VIOLET -> themeMode.pick(
        dark = R.style.Theme_App_Starting_Violet_Dark,
        light = R.style.Theme_App_Starting_Violet_Light,
        system = R.style.Theme_App_Starting_Violet_System
    )
    AppAccentPalette.CORAL -> themeMode.pick(
        dark = R.style.Theme_App_Starting_Coral_Dark,
        light = R.style.Theme_App_Starting_Coral_Light,
        system = R.style.Theme_App_Starting_Coral_System
    )
    AppAccentPalette.AMBER -> themeMode.pick(
        dark = R.style.Theme_App_Starting_Amber_Dark,
        light = R.style.Theme_App_Starting_Amber_Light,
        system = R.style.Theme_App_Starting_Amber_System
    )
}

private fun AppThemeMode.pick(dark: Int, light: Int, system: Int): Int = when (this) {
    AppThemeMode.DARK -> dark
    AppThemeMode.LIGHT -> light
    AppThemeMode.SYSTEM -> system
}

package com.biplov.kaihatch.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.biplov.kaihatch.model.AppAccentPalette
import com.biplov.kaihatch.model.AppThemeMode
import com.biplov.kaihatch.ui.theme.splashThemeFor
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SplashThemeTest {

    @Test
    fun everyThemeAndAccentHasItsOwnSplash() {
        val resources = ApplicationProvider.getApplicationContext<Application>().resources
        for (accent in AppAccentPalette.entries) {
            for (mode in AppThemeMode.entries) {
                val expected = "Theme.App.Starting.${accent.name.titleCase()}.${mode.name.titleCase()}"
                assertEquals(expected, resources.getResourceEntryName(splashThemeFor(mode, accent)).replace('_', '.'))
            }
        }
    }

    private fun String.titleCase() = lowercase().replaceFirstChar { it.uppercase() }
}

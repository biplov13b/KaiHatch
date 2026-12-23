package com.biplov.kaihatch.ui

import android.app.Application
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.biplov.kaihatch.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** All tabs stay built, so a hidden one must not react to Back. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TabBackNavigationTest {

    @get:Rule
    val rule = createEmptyComposeRule()

    @Test
    fun backLeavesTheFolderOpenInExplorerAlone() {
        ApplicationProvider.getApplicationContext<Application>()
            .getSharedPreferences("kaihatch_settings", 0)
            .edit().putBoolean("onboarding_completed", true).commit()

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            lateinit var viewModel: HatchViewModel
            fun back() {
                scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
                rule.waitForIdle()
            }
            scenario.onActivity { viewModel = ViewModelProvider(it)[HatchViewModel::class.java] }
            rule.waitForIdle()

            viewModel.navigateToFolder("photos/")
            viewModel.switchTab(ScreenTab.HISTORY)
            rule.waitForIdle()
            back()
            assertEquals(ScreenTab.EXTRACT, viewModel.activePageTab.value)
            assertEquals("photos/", viewModel.currentFolderPath.value)

            viewModel.switchTab(ScreenTab.EXPLORER)
            rule.waitForIdle()
            back()
            assertEquals(ScreenTab.EXPLORER, viewModel.activePageTab.value)
            assertEquals("", viewModel.currentFolderPath.value)
        }
    }
}

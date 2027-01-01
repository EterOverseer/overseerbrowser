package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import com.example.ui.components.BackupLockToggle
import com.example.ui.theme.TrueSeekrBrowserTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupLockToggleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `locked archive shows red closed lock status`() {
        composeRule.setContent {
            TrueSeekrBrowserTheme(darkTheme = true) {
                BackupLockToggle(isLocked = true, enabled = true, onToggle = {})
            }
        }

        composeRule.onNodeWithContentDescription("Locked — tap to unlock backup").assertIsDisplayed()
    }

    @Test
    fun `unlocked archive shows green open lock status`() {
        composeRule.setContent {
            TrueSeekrBrowserTheme(darkTheme = true) {
                BackupLockToggle(isLocked = false, enabled = true, onToggle = {})
            }
        }

        composeRule.onNodeWithContentDescription("Unlocked — tap to lock backup").assertIsDisplayed()
    }
}

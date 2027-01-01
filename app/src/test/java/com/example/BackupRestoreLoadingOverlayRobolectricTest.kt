package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.example.ui.components.BackupRestoreLoadingOverlay
import com.example.ui.theme.TrueSeekrBrowserTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupRestoreLoadingOverlayRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `restore confirmation shows a loading page instead of the screen melt animation`() {
        composeRule.setContent {
            TrueSeekrBrowserTheme(darkTheme = true) {
                BackupRestoreLoadingOverlay(
                    restoreResult = null,
                    onFinished = {},
                )
            }
        }

        composeRule.onNodeWithTag("backup_restore_loading_overlay").assertIsDisplayed()
        composeRule.onNodeWithText("กำลังกู้คืนข้อมูลสำรอง").assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithTag("restore_melt_animation_overlay")
                .fetchSemanticsNodes()
                .isEmpty(),
        )
        assertTrue(
            composeRule.onAllNodesWithTag("restore_cosmic_canvas")
                .fetchSemanticsNodes()
                .isEmpty(),
        )
    }
}

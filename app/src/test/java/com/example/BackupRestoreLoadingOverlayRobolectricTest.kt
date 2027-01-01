package com.example

import android.graphics.Bitmap
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.example.ui.components.BackupRestoreLoadingOverlay
import com.example.ui.components.BackupVaultAnimationOverlay
import com.example.ui.theme.TrueSeekrBrowserTheme
import org.junit.Assert.assertFalse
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

    @Test
    fun `restore overlay does not recycle captured bitmap when disposed`() {
        val bitmap = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888)
        val showOverlay = mutableStateOf(true)
        composeRule.setContent {
            TrueSeekrBrowserTheme(darkTheme = true, reducedMotion = true) {
                if (showOverlay.value) {
                    BackupRestoreLoadingOverlay(
                        restoreResult = null,
                        capturedBitmap = bitmap,
                        onFinished = {},
                    )
                }
            }
        }

        composeRule.runOnIdle { showOverlay.value = false }
        composeRule.waitForIdle()
        assertFalse("Overlay disposal must not recycle a Bitmap still owned by Compose", bitmap.isRecycled)
    }

    @Test
    fun `backup overlay does not recycle captured bitmap when disposed`() {
        val bitmap = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888)
        val showOverlay = mutableStateOf(true)
        composeRule.setContent {
            TrueSeekrBrowserTheme(darkTheme = true, reducedMotion = true) {
                if (showOverlay.value) {
                    BackupVaultAnimationOverlay(
                        capturedBitmap = bitmap,
                        backupDone = false,
                        backupFailed = false,
                        stageLabel = "Testing",
                        onFinished = {},
                    )
                }
            }
        }

        composeRule.runOnIdle { showOverlay.value = false }
        composeRule.waitForIdle()
        assertFalse("Overlay disposal must not recycle a Bitmap still owned by Compose", bitmap.isRecycled)
    }
}

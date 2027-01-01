package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import com.example.ui.components.BrowserTopBar
import com.example.ui.components.HeaderCapsuleContent
import com.example.ui.components.HeaderNotificationCapsuleSlot
import com.example.ui.theme.TrueSeekrBrowserTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HeaderNotificationRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `header capsule replaces address controls without a separate progress indicator`() {
        composeRule.setContent {
            TrueSeekrBrowserTheme(darkTheme = true) {
                BrowserTopBar(
                    currentUrl = "https://example.com",
                    pageTitle = "Example",
                    isLoading = false,
                    progress = 0,
                    isBookmarked = false,
                    isAdBlockActive = true,
                    isDesktopMode = false,
                    hasSslError = false,
                    isEditingAddress = false,
                    onAddressFocusChange = { _ -> },
                    onSubmitAddress = { _ -> },
                    onShieldClick = {},
                    onBookmarkToggle = {},
                    onReloadOrStop = {},
                    showHeaderNotification = true,
                    headerNotificationMessage = "Download 45%",
                )
            }
        }

        composeRule.onNodeWithTag("header_notification_capsule").assertIsDisplayed()
        composeRule.onNodeWithTag("header_notification_subtitle").assertTextContains("Download 45%")
        assertTrue(composeRule.onAllNodesWithTag("header_notification_progress").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("address_bar_container").fetchSemanticsNodes().isEmpty())
    }
    @Test
    fun `style D notification reveal stays on the capsule edge instead of striking through text`() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            TrueSeekrBrowserTheme(darkTheme = true) {
                HeaderNotificationCapsuleSlot(
                    capsule = HeaderCapsuleContent(
                        key = "edge-glow-test",
                        text = "กำลังดำเนินการ",
                        kind = "progress",
                    ),
                    unreadCount = 0,
                    onCapsuleClick = null,
                    notificationAnimationStyle = "D",
                )
            }
        }

        composeRule.mainClock.advanceTimeBy(900L)
        composeRule.onNodeWithTag("header_notification_capsule").assertIsDisplayed()
        composeRule.onNodeWithTag("header_notification_edge_glow").assertIsDisplayed()
    }

}

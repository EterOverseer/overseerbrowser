package com.example

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.example.manga.DirectoryAccessStatus
import com.example.manga.DirectoryHealthSnapshot
import com.example.manga.DefaultDirectoryKind
import com.example.manga.SystemDirectoryRoleStatus
import com.example.ui.components.InitialSetupScreen
import com.example.ui.theme.TrueSeekrBrowserTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class InitialSetupScreenRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun readyHealth(notificationGranted: Boolean) = DirectoryHealthSnapshot(
        mangaFolder = role(DefaultDirectoryKind.MANGA_LIBRARY, "Manga"),
        cbzConverterPath = role(DefaultDirectoryKind.DESTINATION, "CBZ"),
        excluderManga = role(DefaultDirectoryKind.EXCLUDER_MANGA, "Excluder"),
        notificationPermissionGranted = notificationGranted,
    )

    private fun role(kind: DefaultDirectoryKind, title: String) = SystemDirectoryRoleStatus(
        kind = kind,
        title = title,
        treeUri = "content://com.android.externalstorage.documents/tree/primary%3AOverseer",
        isConfigured = true,
        accessStatus = DirectoryAccessStatus.ACCESS_GRANTED,
        folderDisplayHint = title,
    )

    private fun render(
        health: DirectoryHealthSnapshot,
        canRestoreFromBackup: Boolean,
        autoStartPreparation: Boolean = false,
        onEnsureRuntimeStarted: () -> Unit = {},
        onAutoStartConsumed: () -> Unit = {},
    ) {
        composeRule.setContent {
            TrueSeekrBrowserTheme(darkTheme = true) {
                InitialSetupScreen(
                    health = health,
                    canDismissBack = false,
                    initialPreparingCompleted = false,
                    runtimeReady = false,
                    bridgeReady = false,
                    adBlockReady = false,
                    onEnsureRuntimeStarted = onEnsureRuntimeStarted,
                    onChooseRootFolder = {},
                    onChooseMangaFolder = {},
                    onChooseConverterPath = {},
                    onChooseExcluderManga = {},
                    onNotificationPermissionResult = {},
                    onContinueAllReady = {},
                    onContinueLimited = {},
                    onRestoreFromBackup = {},
                    canRestoreFromBackup = canRestoreFromBackup,
                    autoStartPreparation = autoStartPreparation,
                    onAutoStartPreparationConsumed = onAutoStartConsumed,
                )
            }
        }
    }

    @Test
    fun `restore button is disabled until notification permission is granted`() {
        render(
            health = readyHealth(notificationGranted = false),
            canRestoreFromBackup = true,
        )
        val node = composeRule.onNodeWithTag("setup_restore_backup_button")
        node.assertIsDisplayed()
        assertTrue(node.fetchSemanticsNode().config.contains(SemanticsProperties.Disabled))
    }

    @Test
    fun `restore button is disabled until backup storage folder is selected`() {
        render(
            health = readyHealth(notificationGranted = true),
            canRestoreFromBackup = false,
        )
        val node = composeRule.onNodeWithTag("setup_restore_backup_button")
        node.assertIsDisplayed()
        assertTrue(node.fetchSemanticsNode().config.contains(SemanticsProperties.Disabled))
    }

    @Test
    fun `restore button enables when folder and notification permissions are ready`() {
        render(
            health = readyHealth(notificationGranted = true),
            canRestoreFromBackup = true,
        )
        val node = composeRule.onNodeWithTag("setup_restore_backup_button")
        node.assertIsDisplayed()
        assertFalse(node.fetchSemanticsNode().config.contains(SemanticsProperties.Disabled))
    }

    @Test
    fun `successful first-run restore automatically opens initial preparation screen`() {
        val runtimeStartCount = AtomicInteger(0)
        val consumedCount = AtomicInteger(0)
        render(
            health = readyHealth(notificationGranted = true),
            canRestoreFromBackup = true,
            autoStartPreparation = true,
            onEnsureRuntimeStarted = { runtimeStartCount.incrementAndGet() },
            onAutoStartConsumed = { consumedCount.incrementAndGet() },
        )
        composeRule.onNodeWithTag("initial_preparing_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("initial_setup_progress_track").assertIsDisplayed()
        composeRule.onNodeWithTag("initial_setup_active_segment_shimmer").assertIsDisplayed()
        assertTrue(runtimeStartCount.get() > 0)
        assertTrue(consumedCount.get() > 0)
    }
}

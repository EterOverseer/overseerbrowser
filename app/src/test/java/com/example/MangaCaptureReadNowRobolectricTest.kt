package com.example

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.data.db.MangaTagEntity
import com.example.data.db.SeriesPresetEntity
import com.example.manga.ConflictResolution
import com.example.manga.DetectedImageType
import com.example.manga.MangaCaptureMode
import com.example.manga.MangaCaptureUiState
import com.example.manga.MangaFlowStage
import com.example.manga.MangaFormState
import com.example.manga.ScannedImageItem
import com.example.ui.components.MangaCaptureDialog
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MangaCaptureReadNowRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun readNowPreviewsSelectedPagesThenContinuesToMetadataWithoutSaving() {
        var currentState by mutableStateOf(
            MangaCaptureUiState(
                isSheetOpen = true,
                mode = MangaCaptureMode.WEB_CAPTURE,
                stage = MangaFlowStage.SCAN_AND_PICK,
                scannedItems = listOf(
                    ScannedImageItem(
                        id = "page-1",
                        url = "https://example.org/page-1.jpg",
                        selected = true,
                        probeDone = true,
                        detectedType = DetectedImageType.JPG,
                        width = 800,
                        height = 1200,
                        localProbeFile = null,
                    ),
                ),
            ),
        )
        var saveCalls = 0

        composeRule.setContent {
            MaterialTheme {
                MangaCaptureDialog(
                    state = currentState,
                    seriesPresets = emptyList<SeriesPresetEntity>(),
                    suggestedTags = emptyList<MangaTagEntity>(),
                    libraryUriString = "",
                    onDismiss = {},
                    onQuickScan = {},
                    onWholePageScan = {},
                    onStopWholePageScan = {},
                    onToggleTypeFilter = {},
                    onToggleOnlyNoExtension = {},
                    onToggleShowNarrow = {},
                    onToggleItemSelected = { id ->
                        currentState = currentState.copy(
                            scannedItems = currentState.scannedItems.map {
                                if (it.id == id) it.copy(selected = !it.selected) else it
                            },
                        )
                    },
                    onSelectAllVisible = {},
                    onMoveItem = { _, _ -> },
                    onRemoveDuplicates = {},
                    onProceedToForm = {
                        currentState = currentState.copy(stage = MangaFlowStage.FORM)
                    },
                    onBackToScanGrid = {
                        currentState = currentState.copy(stage = MangaFlowStage.SCAN_AND_PICK)
                    },
                    onUpdateForm = { transform ->
                        currentState = currentState.copy(form = transform(currentState.form))
                    },
                    onApplySeriesPreset = {},
                    onToggleSuggestedTag = {},
                    onChooseLibraryFolder = {},
                    onStartDownloadAndSave = { saveCalls++ },
                    onRetryFailed = {},
                    onRetrySingle = {},
                    onResolveConflict = { _: ConflictResolution -> },
                    onBackToForm = {},
                    onFinishAndClose = {},
                    onReadNow = {
                        currentState = currentState.copy(stage = MangaFlowStage.READ_NOW)
                    },
                )
            }
        }

        composeRule.onNodeWithTag("manga_read_now_button")
            .assertIsEnabled()
            .performClick()
        composeRule.onNodeWithTag("manga_read_now_preview").assertIsDisplayed()
        composeRule.onNodeWithTag("manga_read_now_continue")
            .assertIsEnabled()
            .performClick()

        composeRule.runOnIdle {
            assertEquals(MangaFlowStage.FORM, currentState.stage)
            assertEquals(0, saveCalls)
        }
    }
}

package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.dp
import com.example.browser.ProcessCometRingState
import com.example.ui.components.ProcessEnergyBar
import com.example.ui.theme.TrueSeekrBrowserTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProcessEnergyBarRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `unknown progress renders only a static track without a floating status label or fake percentage`() {
        composeRule.setContent {
            TrueSeekrBrowserTheme(darkTheme = true) {
                ProcessEnergyBar(
                    state = ProcessCometRingState.SingleRunning(
                        jobName = "Deep Scan",
                        progressFraction = null,
                        progressPercent = null,
                    ),
                    navbarHeightDp = 56.dp,
                    animationsEnabled = true,
                )
            }
        }

        composeRule.onNodeWithTag("process_energy_bar").assertIsDisplayed()
        val track = composeRule.onNodeWithTag("process_energy_track")
        track.assertIsDisplayed()
        assertEquals(
            "Progress indeterminate",
            track.fetchSemanticsNode().config[SemanticsProperties.StateDescription],
        )
        assertTrue(composeRule.onAllNodesWithText("Deep Scan").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `completed state fills the progress rail to one hundred percent without a floating chip`() {
        composeRule.setContent {
            TrueSeekrBrowserTheme(darkTheme = true) {
                ProcessEnergyBar(
                    state = ProcessCometRingState.Completed("Fast job"),
                    navbarHeightDp = 56.dp,
                    animationsEnabled = false,
                )
            }
        }

        composeRule.onNodeWithTag("process_energy_bar").assertIsDisplayed()
        val track = composeRule.onNodeWithTag("process_energy_track")
        track.assertIsDisplayed()
        assertEquals(
            "Progress 100%",
            track.fetchSemanticsNode().config[SemanticsProperties.StateDescription],
        )
        assertTrue(composeRule.onAllNodesWithText("เสร็จแล้ว ✓").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `running to idle preserves an already accepted full progress completion state`() {
        val state = androidx.compose.runtime.mutableStateOf<ProcessCometRingState>(
            ProcessCometRingState.Completed("Fast job"),
        )
        composeRule.setContent {
            TrueSeekrBrowserTheme(darkTheme = true) {
                ProcessEnergyBar(
                    state = state.value,
                    navbarHeightDp = 56.dp,
                    animationsEnabled = false,
                )
            }
        }

        val track = composeRule.onNodeWithTag("process_energy_track")
        assertEquals(
            "Progress 100%",
            track.fetchSemanticsNode().config[SemanticsProperties.StateDescription],
        )
        composeRule.runOnIdle { state.value = ProcessCometRingState.Idle }
        assertEquals(
            "Progress 100%",
            composeRule.onNodeWithTag("process_energy_track")
                .fetchSemanticsNode().config[SemanticsProperties.StateDescription],
        )
    }
}

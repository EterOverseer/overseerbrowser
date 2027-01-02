package com.example

import com.example.ui.components.MEDIA_WAVEFORM_BAR_COUNT
import com.example.ui.components.MEDIA_WAVEFORM_BAR_HEIGHTS_DP
import com.example.ui.components.MEDIA_WAVEFORM_PLAYED_COLOR_ARGB
import com.example.ui.components.MEDIA_WAVEFORM_UNPLAYED_COLOR_ARGB
import com.example.ui.components.isWaveformBarPlayed
import com.example.ui.components.waveformPlayedBarCount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaEqualizerWaveformTest {

    @Test
    fun waveformUsesFortyFourFixedBarsWithinRequestedHeightRange() {
        assertEquals(44, MEDIA_WAVEFORM_BAR_COUNT)
        assertEquals(44, MEDIA_WAVEFORM_BAR_HEIGHTS_DP.size)
        assertEquals(8f, MEDIA_WAVEFORM_BAR_HEIGHTS_DP.minOrNull() ?: 0f)
        assertEquals(38f, MEDIA_WAVEFORM_BAR_HEIGHTS_DP.maxOrNull() ?: 0f)
        assertTrue(MEDIA_WAVEFORM_BAR_HEIGHTS_DP.distinct().size > 10)
    }

    @Test
    fun waveformUsesRequestedPlayedAndUnplayedColors() {
        assertEquals(0xFF66D3E0L, MEDIA_WAVEFORM_PLAYED_COLOR_ARGB)
        assertEquals(0xFF46595DL, MEDIA_WAVEFORM_UNPLAYED_COLOR_ARGB)
    }

    @Test
    fun playedBarsFollowPlaybackProgressAndClampToTimeline() {
        assertEquals(0, waveformPlayedBarCount(0f))
        assertEquals(22, waveformPlayedBarCount(0.5f))
        assertEquals(44, waveformPlayedBarCount(1f))
        assertEquals(0, waveformPlayedBarCount(-0.5f))
        assertEquals(44, waveformPlayedBarCount(1.5f))

        assertTrue(isWaveformBarPlayed(21, 0.5f))
        assertFalse(isWaveformBarPlayed(22, 0.5f))
    }
}

package com.example

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.example.ui.components.DropDockBounds
import com.example.ui.components.DropDockZone
import com.example.ui.components.resolveDropDockZone
import org.junit.Assert.assertEquals
import org.junit.Test

class DropDockUnitTest {

    private val defaultBounds = DropDockBounds(
        stripBounds = Rect(left = 0f, top = 0f, right = 1080f, bottom = 120f),
        modePadBounds = Rect(left = 24f, top = 1850f, right = 528f, bottom = 2300f),
        mediaPadBounds = Rect(left = 552f, top = 1850f, right = 1056f, bottom = 2300f),
        leftDeleteBarBounds = Rect(left = 0f, top = 140f, right = 204f, bottom = 2300f),
        rightDeleteBarBounds = Rect(left = 876f, top = 140f, right = 1080f, bottom = 2300f),
        hitAboveExtensionPx = 108f, // ~36dp at 3x density
        isMediaAllowed = true,
    )

    @Test
    fun pointerInsideStrip_returnsStripCancel() {
        val zone = resolveDropDockZone(
            pointer = Offset(400f, 60f),
            bounds = defaultBounds,
            isMovableWeb = true,
            allowCloseZone = true,
        )
        assertEquals(DropDockZone.STRIP_CANCEL, zone)
    }

    @Test
    fun pointerInsideModePad_returnsModePad() {
        val zone = resolveDropDockZone(
            pointer = Offset(250f, 2000f),
            bounds = defaultBounds,
            isMovableWeb = false,
            allowCloseZone = true,
        )
        assertEquals(DropDockZone.MODE_PAD, zone)
    }

    @Test
    fun pointerWithinExtensionAboveModePad_returnsModePad() {
        val zone = resolveDropDockZone(
            pointer = Offset(250f, 1760f), // 90px above modePad.top (1850), inside 108px extension
            bounds = defaultBounds,
            isMovableWeb = true,
            allowCloseZone = true,
        )
        assertEquals(DropDockZone.MODE_PAD, zone)
    }

    @Test
    fun pointerAboveExtensionAboveModePad_outsideSideBars_returnsNone() {
        val pointer = Offset(250f, 1700f) // outside mode pad and outside side bars -> cancel
        assertEquals(
            DropDockZone.NONE,
            resolveDropDockZone(
                pointer = pointer,
                bounds = defaultBounds,
                isMovableWeb = true,
                allowCloseZone = true,
            ),
        )
        assertEquals(
            DropDockZone.NONE,
            resolveDropDockZone(
                pointer = pointer,
                bounds = defaultBounds,
                isMovableWeb = true,
                allowCloseZone = false,
            ),
        )
    }

    @Test
    fun pointerInsideMediaPad_withMovableWebAndAllowed_returnsMediaPad() {
        val zone = resolveDropDockZone(
            pointer = Offset(780f, 2000f),
            bounds = defaultBounds,
            isMovableWeb = true,
            allowCloseZone = true,
        )
        assertEquals(DropDockZone.MEDIA_PAD, zone)
    }

    @Test
    fun pointerInsideMediaPad_withExtensionAbove_returnsMediaPad() {
        val zone = resolveDropDockZone(
            pointer = Offset(780f, 1750f),
            bounds = defaultBounds,
            isMovableWeb = true,
            allowCloseZone = false,
        )
        assertEquals(DropDockZone.MEDIA_PAD, zone)
    }

    @Test
    fun pointerInsideMediaPad_withNonMovableUrl_returnsMediaPadInvalid() {
        val zone = resolveDropDockZone(
            pointer = Offset(780f, 2000f),
            bounds = defaultBounds,
            isMovableWeb = false,
            allowCloseZone = true,
        )
        assertEquals(DropDockZone.MEDIA_PAD_INVALID, zone)
    }

    @Test
    fun pointerInsideMediaPad_whenMediaDisallowed_returnsMediaPadInvalid() {
        val zone = resolveDropDockZone(
            pointer = Offset(780f, 2000f),
            bounds = defaultBounds.copy(isMediaAllowed = false),
            isMovableWeb = true,
            allowCloseZone = true,
        )
        assertEquals(DropDockZone.MEDIA_PAD_INVALID, zone)
    }

    @Test
    fun pointerInMidScreen_returnsNone() {
        val midScreen = Offset(540f, 960f)
        assertEquals(
            DropDockZone.NONE,
            resolveDropDockZone(
                pointer = midScreen,
                bounds = defaultBounds,
                isMovableWeb = true,
                allowCloseZone = true,
            ),
        )
        assertEquals(
            DropDockZone.NONE,
            resolveDropDockZone(
                pointer = midScreen,
                bounds = defaultBounds,
                isMovableWeb = true,
                allowCloseZone = false,
            ),
        )
    }

    @Test
    fun pointerInsideSideBars_returnsCloseOnlyWhenAllowed() {
        assertEquals(
            DropDockZone.CLOSE,
            resolveDropDockZone(
                pointer = Offset(80f, 960f),
                bounds = defaultBounds,
                isMovableWeb = true,
                allowCloseZone = true,
            ),
        )
        assertEquals(
            DropDockZone.CLOSE,
            resolveDropDockZone(
                pointer = Offset(980f, 960f),
                bounds = defaultBounds,
                isMovableWeb = true,
                allowCloseZone = true,
            ),
        )
        assertEquals(
            DropDockZone.NONE,
            resolveDropDockZone(
                pointer = Offset(80f, 960f),
                bounds = defaultBounds,
                isMovableWeb = true,
                allowCloseZone = false,
            ),
        )
    }

    @Test
    fun unmeasuredZeroBounds_fallsBackToNone() {
        val empty = DropDockBounds()
        assertEquals(
            DropDockZone.NONE,
            resolveDropDockZone(
                pointer = Offset(300f, 1200f),
                bounds = empty,
                isMovableWeb = true,
                allowCloseZone = true,
            ),
        )
        assertEquals(
            DropDockZone.NONE,
            resolveDropDockZone(
                pointer = Offset(300f, 1200f),
                bounds = empty,
                isMovableWeb = true,
                allowCloseZone = false,
            ),
        )
    }

    @Test
    fun circularGatesV2_72dpHitRadiusWinsOverSideDeleteBars() {
        val gateBounds = DropDockBounds(
            stripBounds = Rect(0f, 0f, 1080f, 162f),
            modePadBounds = Rect(140f, 282f, 416f, 558f), // center (278, 420)
            mediaPadBounds = Rect(664f, 282f, 940f, 558f), // center (802, 420)
            leftDeleteBarBounds = Rect(0f, 170f, 204f, 2300f),
            rightDeleteBarBounds = Rect(876f, 170f, 1080f, 2300f),
            gateHitRadiusPx = 216f, // 72dp at 3x density
            isMediaAllowed = true,
        )
        // Inside mode gate hit radius (even if overlapping left bar) -> MODE_PAD wins
        assertEquals(
            DropDockZone.MODE_PAD,
            resolveDropDockZone(Offset(150f, 420f), gateBounds, isMovableWeb = false, allowCloseZone = true),
        )
        // Outside mode gate hit radius & outside bars -> NONE (cancels)
        assertEquals(
            DropDockZone.NONE,
            resolveDropDockZone(Offset(278f, 650f), gateBounds, isMovableWeb = true, allowCloseZone = true),
        )
        // Outside gate radius & inside left bar -> CLOSE
        assertEquals(
            DropDockZone.CLOSE,
            resolveDropDockZone(Offset(100f, 1200f), gateBounds, isMovableWeb = true, allowCloseZone = true),
        )
        // Inside media gate with non-movable page -> MEDIA_PAD_INVALID
        assertEquals(
            DropDockZone.MEDIA_PAD_INVALID,
            resolveDropDockZone(Offset(802f, 420f), gateBounds, isMovableWeb = false, allowCloseZone = true),
        )
        // Inside strip -> cancel wins
        assertEquals(
            DropDockZone.STRIP_CANCEL,
            resolveDropDockZone(Offset(278f, 80f), gateBounds, isMovableWeb = true, allowCloseZone = true),
        )
        // Verify centralized Eye Dive duration total (~2.15s) and Drop Gates timings
        assertEquals(2150, com.example.ui.components.EyeDiveDurations.TOTAL_MS)
        assertEquals(340, com.example.ui.components.DROP_DOCK_SUCK_MS)
        assertEquals(700, com.example.ui.components.DROP_DOCK_CLOSE_FALL_MS)
        assertEquals(200, com.example.ui.components.DROP_MAX_DISSOLVE_PARTICLES)
    }
}

package com.example

import android.app.Application
import android.graphics.Bitmap
import com.example.ui.copyMediaTabSnapshotForUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MediaTabSnapshotOwnershipTest {

    @Test
    fun uiSnapshotRemainsValidWhenCaptureOwnerRecyclesOriginal() {
        val captured = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888)
        val uiSnapshot = copyMediaTabSnapshotForUi(captured)

        assertNotNull(uiSnapshot)
        assertNotSame(captured, uiSnapshot)

        captured.recycle()

        val retained = uiSnapshot ?: throw AssertionError("Expected an independent UI snapshot")
        assertFalse(retained.isRecycled)
        assertEquals(24, retained.width)
        assertEquals(24, retained.height)
        retained.recycle()
    }

    @Test
    fun recycledCaptureDoesNotCreateUiSnapshot() {
        val captured = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        captured.recycle()

        assertNull(copyMediaTabSnapshotForUi(captured))
    }
}

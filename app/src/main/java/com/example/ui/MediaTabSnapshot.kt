package com.example.ui

import android.graphics.Bitmap

/**
 * Returns a UI-owned copy of a captured Media Tab bitmap.
 *
 * Capture callbacks may hand their bitmap to animation code that recycles it
 * after a transition (or after a timeout). A StateFlow-backed Compose image
 * must not share that bitmap's lifetime.
 */
internal fun copyMediaTabSnapshotForUi(source: Bitmap?): Bitmap? {
    if (source == null || source.isRecycled) return null

    return try {
        source.copy(Bitmap.Config.ARGB_8888, false)
    } catch (_: RuntimeException) {
        // The source may have been recycled between the check and copy.
        null
    }
}

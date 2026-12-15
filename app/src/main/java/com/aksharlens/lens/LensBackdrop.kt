package com.aksharlens.lens

import android.graphics.Bitmap

/**
 * Implemented by lens engines that supply their own picture of the page instead of the live
 * camera (demo safe mode). The screen draws [backdrop] with the same image-to-view mapping as
 * the camera preview, so the overlay code is identical in both modes.
 * A null backdrop means "draw the page text on cream paper" (built-in demo page).
 */
interface LensBackdrop {
    val backdrop: Bitmap?
}

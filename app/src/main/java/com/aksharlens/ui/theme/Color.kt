package com.aksharlens.ui.theme

import androidx.compose.ui.graphics.Color

/** Tokens copied 1:1 from design.md / Stitch tailwind config. Never use pure white as a screen background. */
object AksharColors {
    val Background = Color(0xFFFAF7F0)      // Warm Cream
    val SplashCream = Color(0xFFFEF5E6)     // the sky of the splash scene; also the launch screen (res/values/colors.xml splash_cream)
    val Surface = Color(0xFFFFFFFF)         // cards only
    val SurfaceBorder = Color(0xFFEAE4D7)
    val Primary = Color(0xFF1D7A74)         // Calm Teal
    val OnPrimary = Color(0xFFFFFFFF)
    val PrimarySoft = Color(0xFFE6F4F1)
    val OnPrimarySoft = Color(0xFF003734)
    val Secondary = Color(0xFFF4A236)       // Warm Amber
    val OnSecondary = Color(0xFFFFFFFF)       // white on amber
    val SecondarySoft = Color(0xFFFFF8EC)
    val OnSecondarySoft = Color(0xFF482A00)
    val SoftCoral = Color(0xFFE87A5D)       // matra + gentle support tags, never "error red"
    val OnSoftCoral = Color(0xFF3C0800)
    val SageGreen = Color(0xFF4A9E6B)       // strengths, privacy
    val OnSageGreen = Color(0xFF00210F)
    val TextPrimary = Color(0xFF1F2933)
    val TextSecondary = Color(0xFF52606D)
    val CameraScrim = Color(0xFF141414)
    val OnCameraScrim = Color(0xFFFAF7F0)

    /** Live Lens page dimming mask: rgba(0,0,0,0.48). */
    val LensDim = Color(0x7A000000)
    /** Live Lens dark glass pill: rgba(20,20,20,0.65). */
    val LensGlass = Color(0xA6141414)

    val CardShadow = Color(0x0F1F2933) // rgba(31,41,51,0.06)
}

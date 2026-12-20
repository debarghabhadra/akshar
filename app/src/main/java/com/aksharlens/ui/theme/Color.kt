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
    // Dark brown on amber: 7:1 contrast. White on this amber was only 2.1:1 (audit CT-11).
    val OnSecondary = Color(0xFF3A2606)
    val SecondarySoft = Color(0xFFFFF8EC)
    val OnSecondarySoft = Color(0xFF482A00)
    val SoftCoral = Color(0xFFE87A5D)       // matra + gentle support tags, never "error red"
    val OnSoftCoral = Color(0xFF3C0800)
    val SageGreen = Color(0xFF4A9E6B)       // strengths, privacy
    // Parent report charts only (checked for colour-blind separation; always shown with a text label).
    val BandSupport = Color(0xFFD9684B)       // "May need some support" (a warm clay, never alarm red)
    val BandGettingThere = Color(0xFFE9A92E)  // "Getting there"
    val BandComfortable = Color(0xFF3E9466)   // "Comfortable"
    val ChartTrack = Color(0xFFEFEAE0)        // empty part of a bar, grid lines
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

    // The night sky on the stars page (dark teal, soft gold stars). Calm, never black.
    val SkyNight = Color(0xFF123F45)
    val SkyGold = Color(0xFFFFD27A)
    val SkyMoon = Color(0xFFFFF3C9)
    val OnSkyNight = Color(0xFFFFFFFF)
    val OnSkyNightSoft = Color(0xFFCFE3E1)
    val SkyGlass = Color(0x24FFFFFF)        // round buttons on the night sky
    val AmberText = Color(0xFF9A5600)       // amber words and icons: 5.7:1 on white, 5.3:1 on cream
}

package com.aksharlens.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

private val AksharColorScheme = lightColorScheme(
    primary = AksharColors.Primary,
    onPrimary = AksharColors.OnPrimary,
    primaryContainer = AksharColors.PrimarySoft,
    onPrimaryContainer = AksharColors.OnPrimarySoft,
    secondary = AksharColors.Secondary,
    onSecondary = AksharColors.OnSecondary,
    secondaryContainer = AksharColors.SecondarySoft,
    onSecondaryContainer = AksharColors.OnSecondarySoft,
    tertiary = AksharColors.SageGreen,
    background = AksharColors.Background,
    onBackground = AksharColors.TextPrimary,
    surface = AksharColors.Surface,
    onSurface = AksharColors.TextPrimary,
    onSurfaceVariant = AksharColors.TextSecondary,
    outline = AksharColors.SurfaceBorder,
    outlineVariant = AksharColors.SurfaceBorder,
    // Child-safe: "error" is soft coral, never harsh red.
    error = AksharColors.SoftCoral,
    onError = AksharColors.OnSoftCoral,
)

/** Light only. The Live Lens screen draws its own dark camera chrome. */
@Composable
fun AksharTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AksharColorScheme,
        typography = AksharMaterialTypography,
        content = content,
    )
}

/**
 * true when the phone's "Remove animations" setting is on (animator scale 0).
 * Every animation in the app must check this and jump straight to its end state.
 */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

/** Duration helper: 0 when reduced motion is on, else [ms] capped at 400 ms (child-safe rule 6). */
fun motionMs(ms: Int, reduced: Boolean): Int = if (reduced) 0 else ms.coerceAtMost(Motion.Max)

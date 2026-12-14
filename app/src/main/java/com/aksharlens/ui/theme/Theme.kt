package com.aksharlens.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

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

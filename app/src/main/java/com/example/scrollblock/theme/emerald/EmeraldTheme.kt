package com.example.scrollblock.theme.emerald

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val EmeraldColorScheme = lightColorScheme(
    primary = EmeraldThemeTokens.EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD1FAE5),
    onPrimaryContainer = EmeraldThemeTokens.DeepEmerald,
    secondary = EmeraldThemeTokens.EmeraldAccent,
    onSecondary = Color.White,
    background = EmeraldThemeTokens.Background,
    onBackground = EmeraldThemeTokens.TextTitle,
    surface = EmeraldThemeTokens.SurfaceCard,
    onSurface = EmeraldThemeTokens.TextTitle,
    surfaceVariant = EmeraldThemeTokens.SurfaceInner,
    onSurfaceVariant = EmeraldThemeTokens.TextBody,
    outline = EmeraldThemeTokens.BorderCard
)

@Composable
fun EmeraldTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = EmeraldColorScheme,
        content = content
    )
}

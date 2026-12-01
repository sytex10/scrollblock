package com.example.scrollblock.theme.emerald

import androidx.compose.ui.graphics.Color
import com.example.scrollblock.ui.main.ThemeColors

/**
 * ShortBan Zümrüt Tema Paletleri (Açık Zümrüt & Karanlık Zümrüt):
 * - Açık Tema (Önerilen): Ferah buz grisi zemin (#F8FAFC), beyaz kartlar (#FFFFFF), zümrüt yeşili (#059669)
 * - Karanlık Tema: Derin zümrüt-siyah zemin (#0B1110 / #111816), koyu zümrüt kartlar (#16201D),
 *   ince zümrüt kenarlıklar (#1E3A31) ve canlı zümrüt yeşili vurgular (#10B981 / #34D399)
 */
object EmeraldThemeTokens {
    val Background = Color(0xFFF8FAFC)
    val SurfaceCard = Color(0xFFFFFFFF)
    val SurfaceInner = Color(0xFFF1F5F9)
    val BorderCard = Color(0xFFE2E8F0)

    // Zümrüt Yeşili Güven Vurguları
    val EmeraldPrimary = Color(0xFF059669)
    val EmeraldAccent = Color(0xFF10B981)
    val EmeraldBright = Color(0xFF34D399)
    val DeepEmerald = Color(0xFF064E3B)

    // Açık Tema Tipografi Renkleri
    val TextTitle = Color(0xFF0F172A)
    val TextBody = Color(0xFF334155)
    val TextMuted = Color(0xFF64748B)
    val NavSurface = Color(0xFFFFFFFF)

    // Karanlık Zümrüt Tema Renkleri
    val DarkBackground = Color(0xFF0B1110)
    val DarkSurfaceCard = Color(0xFF16201D)
    val DarkSurfaceInner = Color(0xFF111816)
    val DarkBorderCard = Color(0xFF1E3A31)
    val DarkNavSurface = Color(0xFF111816)
    val DarkTextTitle = Color(0xFFF8FAFC)
    val DarkTextBody = Color(0xFFCBD5E1)
    val DarkTextMuted = Color(0xFF94A3B8)

    // Durum Renkleri
    val StatusActive = Color(0xFF10B981)
    val StatusDisabled = Color(0xFF94A3B8)
    val StatusWarning = Color(0xFFF59E0B)
    val StatusDanger = Color(0xFFEF4444)

    val LightEmeraldThemeColors = ThemeColors(
        bg = Background,
        surfaceCard = SurfaceCard,
        surfaceInner = SurfaceInner,
        borderCard = BorderCard,
        textTitle = TextTitle,
        textBody = TextBody,
        textMuted = TextMuted,
        navSurface = NavSurface,
        accentGold = EmeraldPrimary,
        statusActive = StatusActive,
        statusDanger = StatusDanger,
        statusDisabled = StatusDisabled
    )

    val DarkEmeraldThemeColors = ThemeColors(
        bg = DarkBackground,
        surfaceCard = DarkSurfaceCard,
        surfaceInner = DarkSurfaceInner,
        borderCard = DarkBorderCard,
        textTitle = DarkTextTitle,
        textBody = DarkTextBody,
        textMuted = DarkTextMuted,
        navSurface = DarkNavSurface,
        accentGold = EmeraldAccent,
        statusActive = EmeraldBright,
        statusDanger = StatusDanger,
        statusDisabled = Color(0xFF475569)
    )
}

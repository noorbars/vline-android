package com.vpnclient.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Glassmorphism Dark Palette (Default)
val GlassDarkBg = Color(0xFF10151D)
val GlassDarkCard = Color(0xFF1B2430)
val GlassDarkSurface = Color(0xFF232E3D)
val GlassDarkBorder = Color(0x24FFFFFF)
val GlassDarkPurpleCard = Color(0xFF1F2235)
val GlassDarkPurpleBorder = Color(0x338B5CF6)

// Light Palette (Optional in Settings)
val BackgroundLight = Color(0xFFF3F4F8)
val SurfaceCardLight = Color(0xFFFFFFFF)
val SurfaceCardBorder = Color(0xFFE2E8F0)
val SurfaceCardPurple = Color(0xFFF3F0FF)
val BorderPurple = Color(0xFFDDD6FE)

// Dark Hero Card
val HeroCardDark = Color(0xFF111319)
val HeroCardSurface = Color(0xFF1C1E28)
val HeroCardBorder = Color(0xFF2A2D3C)

// Brand & Accents (Purple & Coral Orange Palette)
val PrimaryIndigo = Color(0xFF6D28D9)
val PrimaryBlue = Color(0xFF8B5CF6)
val PrimaryBlueVariant = Color(0xFF6D28D9)

// Gauge & Ring Colors
val RingCoral = Color(0xFFFF5E3A)
val RingAmber = Color(0xFFFFAA00)
val RingCyan = Color(0xFF06B6D4)
val RingPurple = Color(0xFF8B5CF6)
val RingPurpleDeep = Color(0xFF6D28D9)

val AccentGreen = Color(0xFF13C99A)
val AccentGreenGlow = Color(0x4013C99A)

val AccentRed = Color(0xFFEF4444)
val AccentRedGlow = Color(0x33EF4444)

val AccentAmber = Color(0xFFF59E0B)

// Typography
val TextDarkPrimary = Color(0xFF111827)
val TextDarkSecondary = Color(0xFF4B5563)
val TextDarkMuted = Color(0xFF9CA3AF)

val TextLightPrimary = Color(0xFFF8FAFC)
val TextLightSecondary = Color(0xFF94A3B8)
val TextLightMuted = Color(0xFF64748B)

// Legacy aliases (mapped to Dark Glassmorphism by default)
val BackgroundDark = GlassDarkBg
val SurfaceDark = GlassDarkCard
val SurfaceLightDark = GlassDarkSurface
val TextPrimary = TextLightPrimary
val TextSecondary = TextLightSecondary
val TextMuted = TextLightMuted
val CardBorder = GlassDarkBorder

@Immutable
data class AppThemeColors(
    val isDark: Boolean,
    val background: Color,
    val card: Color,
    val cardBorder: Color,
    val purpleCard: Color,
    val purpleBorder: Color,
    val surfaceElevated: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val trackBg: Color
)

val DarkAppColors = AppThemeColors(
    isDark = true,
    background = GlassDarkBg,
    card = GlassDarkCard.copy(alpha = 0.88f),
    cardBorder = GlassDarkBorder,
    purpleCard = GlassDarkPurpleCard.copy(alpha = 0.90f),
    purpleBorder = GlassDarkPurpleBorder,
    surfaceElevated = GlassDarkSurface,
    textPrimary = TextLightPrimary,
    textSecondary = TextLightSecondary,
    textMuted = TextLightMuted,
    trackBg = Color(0xFF283344)
)

val LightAppColors = AppThemeColors(
    isDark = false,
    background = Color(0xFFE9EFF8),
    card = Color(0xB8FFFFFF),
    cardBorder = Color(0xE6FFFFFF),
    purpleCard = Color(0xC4F3F0FF),
    purpleBorder = Color(0xE6DDD6FE),
    surfaceElevated = Color(0xD9FFFFFF),
    textPrimary = TextDarkPrimary,
    textSecondary = TextDarkSecondary,
    textMuted = TextDarkMuted,
    trackBg = Color(0xFFE2E8F0)
)

val LocalAppColors = staticCompositionLocalOf { DarkAppColors }

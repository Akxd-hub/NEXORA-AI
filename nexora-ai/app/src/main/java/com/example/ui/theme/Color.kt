package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Brand & Accent Tokens matched to official NEXORA AI logo (Cyan -> Electric Blue -> Neon Purple)
val ElectricCyan = Color(0xFF00E5FF)
val IndigoPulse = Color(0xFF3B82F6)
val VioletGlow = Color(0xFFC026D3)
val DeepRoyalIndigo = Color(0xFF2563EB)
val DeepViolet = Color(0xFF9333EA)

// Dark Theme Palette (Obsidian Black-Navy + Electric Blue + Purple)
val DarkBgDeep = Color(0xFF02040D)
val DarkBgElevated = Color(0xFF080D1F)
val DarkSurfaceCard = Color(0xFF0E1630)
val DarkSurfaceVariant = Color(0xFF151F42)
val DarkSidebarBg = Color(0xFF040714)
val DarkBorderSubtle = Color(0xFF22305C)
val DarkTextPrimary = Color(0xFFF8FAFC)
val DarkTextSecondary = Color(0xFF94A3B8)
val DarkCodeBg = Color(0xFF050916)
val DarkCodeHeaderBg = Color(0xFF0F1836)

// Light Theme Palette (Crisp Ice Blue + Royal Indigo + Purple)
val LightBg = Color(0xFFF4F7FE)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFE8EFFD)
val LightSidebarBg = Color(0xFFECF2FC)
val LightBorderSubtle = Color(0xFFD0DCF5)
val LightTextPrimary = Color(0xFF0B1120)
val LightTextSecondary = Color(0xFF475569)
val LightCodeBg = Color(0xFF0B1120)
val LightCodeHeaderBg = Color(0xFF17213B)

val ErrorCrimson = Color(0xFFEF4444)
val ErrorContainerDark = Color(0xFF3B1219)
val ErrorContainerLight = Color(0xFFFEE2E2)
val SuccessEmerald = Color(0xFF10B981)

data class NexoraExtendedColors(
    val isDark: Boolean,
    val backgroundGradient: Brush,
    val brandGradient: Brush,
    val userBubbleGradient: Brush,
    val sidebarBackground: Color,
    val cardSurface: Color,
    val cardBorder: Color,
    val inputSurface: Color,
    val codeBackground: Color,
    val codeHeaderBackground: Color,
    val codeText: Color,
    val accentCyan: Color,
    val accentPurple: Color,
    val subtleText: Color,
)

val DarkNexoraExtended = NexoraExtendedColors(
    isDark = true,
    backgroundGradient = Brush.verticalGradient(
        colors = listOf(Color(0xFF010208), Color(0xFF060C22), Color(0xFF100829))
    ),
    brandGradient = Brush.linearGradient(
        colors = listOf(ElectricCyan, IndigoPulse, VioletGlow)
    ),
    userBubbleGradient = Brush.linearGradient(
        colors = listOf(DeepRoyalIndigo, DeepViolet)
    ),
    sidebarBackground = DarkSidebarBg,
    cardSurface = DarkSurfaceCard,
    cardBorder = DarkBorderSubtle,
    inputSurface = DarkSurfaceVariant,
    codeBackground = DarkCodeBg,
    codeHeaderBackground = DarkCodeHeaderBg,
    codeText = Color(0xFFE2E8F0),
    accentCyan = ElectricCyan,
    accentPurple = VioletGlow,
    subtleText = DarkTextSecondary,
)

val LightNexoraExtended = NexoraExtendedColors(
    isDark = false,
    backgroundGradient = Brush.verticalGradient(
        colors = listOf(Color(0xFFF4F7FE), Color(0xFFEDF2FE), Color(0xFFF5F0FF))
    ),
    brandGradient = Brush.linearGradient(
        colors = listOf(Color(0xFF00B4D8), DeepRoyalIndigo, DeepViolet)
    ),
    userBubbleGradient = Brush.linearGradient(
        colors = listOf(DeepRoyalIndigo, DeepViolet)
    ),
    sidebarBackground = LightSidebarBg,
    cardSurface = LightSurface,
    cardBorder = LightBorderSubtle,
    inputSurface = LightSurface,
    codeBackground = LightCodeBg,
    codeHeaderBackground = LightCodeHeaderBg,
    codeText = Color(0xFFE2E8F0),
    accentCyan = Color(0xFF0284C7),
    accentPurple = DeepViolet,
    subtleText = LightTextSecondary,
)

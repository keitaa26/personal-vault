package com.personalvault.app.app.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// 60% Dominant Canvas + 30% Secondary Surfaces (Dark & Light)
val ObsidianCanvas = Color(0xFF0B0D12)
val MidnightSlate = Color(0xFF11151E)
val DeepNavySurface = Color(0xFF161A24)
val ElevatedNavySurface = Color(0xFF212736)

val GlacialPorcelain = Color(0xFFF4F6FA)
val CrispFrost = Color(0xFFFFFFFF)
val SoftIceSurface = Color(0xFFE8EDF6)

// Hairline neutral borders (part of 30% surface framing)
private val DarkHairlineBorder = Color(0xFF2D3548)
private val LightHairlineBorder = Color(0xFFD5DDE9)

// 10% Locked Single Accent + Strict Semantic Accents
val ElectricSapphire = Color(0xFF2F81F7)
val BrightSapphire = Color(0xFF66A8FF)
val DeepSapphireAccent = Color(0xFF1D5CE0)

val SemanticEmerald = Color(0xFF34D399)
val SemanticEmeraldDark = Color(0xFF059669)
val SemanticCoral = Color(0xFFF87171)
val SemanticCoralDark = Color(0xFFDC2626)

// Text Hierarchy
val InkWhitePrimary = Color(0xFFF5F7FA)
val InkWhiteSecondary = Color(0xFF9FA8BC)
val InkWhiteMuted = Color(0xFF6E7890)

val InkDarkPrimary = Color(0xFF0F172A)
val InkDarkSecondary = Color(0xFF475569)
val InkDarkMuted = Color(0xFF64748B)

/**
 * Semantic design tokens for crisp neutral surfaces, hairline borders, and locked sapphire accent.
 */
@Immutable
data class VaultGlassColors(
    val isDark: Boolean,
    val canvasBase: Color,
    val atmosphereTop: Color,
    val atmosphereMid: Color,
    val atmosphereBottom: Color,
    val glassSurfaceTop: Color,
    val glassSurfaceBottom: Color,
    val heroGlassTop: Color,
    val heroGlassBottom: Color,
    val crystalRimTop: Color,
    val iconBadgeSurface: Color,
    val specularBorderTop: Color,
    val specularBorderBottom: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val emerald: Color,
    val coral: Color,
    val pillTrack: Color,
    val dockSurface: Color
)

val DarkVaultGlassColors = VaultGlassColors(
    isDark = true,
    canvasBase = ObsidianCanvas,
    atmosphereTop = ObsidianCanvas,
    atmosphereMid = ObsidianCanvas,
    atmosphereBottom = ObsidianCanvas,
    glassSurfaceTop = DeepNavySurface,
    glassSurfaceBottom = DeepNavySurface,
    heroGlassTop = DeepNavySurface,
    heroGlassBottom = DeepNavySurface,
    crystalRimTop = DarkHairlineBorder,
    iconBadgeSurface = ElevatedNavySurface,
    specularBorderTop = DarkHairlineBorder,
    specularBorderBottom = DarkHairlineBorder,
    textPrimary = InkWhitePrimary,
    textSecondary = InkWhiteSecondary,
    textMuted = InkWhiteMuted,
    accent = ElectricSapphire,
    emerald = SemanticEmerald,
    coral = SemanticCoral,
    pillTrack = ElevatedNavySurface,
    dockSurface = MidnightSlate
)

val LightVaultGlassColors = VaultGlassColors(
    isDark = false,
    canvasBase = GlacialPorcelain,
    atmosphereTop = GlacialPorcelain,
    atmosphereMid = GlacialPorcelain,
    atmosphereBottom = GlacialPorcelain,
    glassSurfaceTop = CrispFrost,
    glassSurfaceBottom = CrispFrost,
    heroGlassTop = CrispFrost,
    heroGlassBottom = CrispFrost,
    crystalRimTop = LightHairlineBorder,
    iconBadgeSurface = SoftIceSurface,
    specularBorderTop = LightHairlineBorder,
    specularBorderBottom = LightHairlineBorder,
    textPrimary = InkDarkPrimary,
    textSecondary = InkDarkSecondary,
    textMuted = InkDarkMuted,
    accent = DeepSapphireAccent,
    emerald = SemanticEmeraldDark,
    coral = SemanticCoralDark,
    pillTrack = SoftIceSurface,
    dockSurface = CrispFrost
)

val LocalVaultGlassColors = staticCompositionLocalOf { DarkVaultGlassColors }

package com.personalvault.app.app.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.dp
import com.personalvault.app.domain.model.AppThemeMode

private val DarkColors = darkColorScheme(
    primary = ElectricSapphire,
    onPrimary = InkWhitePrimary,
    primaryContainer = DeepNavySurface,
    onPrimaryContainer = InkWhitePrimary,
    secondary = SemanticEmerald,
    onSecondary = ObsidianCanvas,
    secondaryContainer = ElevatedNavySurface,
    onSecondaryContainer = InkWhitePrimary,
    tertiary = BrightSapphire,
    background = ObsidianCanvas,
    surface = DeepNavySurface,
    surfaceVariant = ElevatedNavySurface,
    onBackground = InkWhitePrimary,
    onSurface = InkWhitePrimary,
    onSurfaceVariant = InkWhiteSecondary,
    outline = InkWhiteMuted.copy(alpha = 0.35f),
    error = SemanticCoral,
    onError = ObsidianCanvas
)

private val LightColors = lightColorScheme(
    primary = DeepSapphireAccent,
    onPrimary = CrispFrost,
    primaryContainer = SoftIceSurface,
    onPrimaryContainer = InkDarkPrimary,
    secondary = SemanticEmeraldDark,
    onSecondary = CrispFrost,
    secondaryContainer = SoftIceSurface,
    onSecondaryContainer = InkDarkPrimary,
    tertiary = ElectricSapphire,
    background = GlacialPorcelain,
    surface = CrispFrost,
    surfaceVariant = SoftIceSurface,
    onBackground = InkDarkPrimary,
    onSurface = InkDarkPrimary,
    onSurfaceVariant = InkDarkSecondary,
    outline = InkDarkMuted.copy(alpha = 0.32f),
    error = SemanticCoralDark,
    onError = CrispFrost
)

/**
 * Locked shape scale (anti-slop):
 * - inputs & compact tiles: 12dp
 * - cards, dialogs & grouped containers: 16dp
 * - pills, badges & circular icon buttons: CircleShape
 */
val PersonalVaultShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(16.dp)
)

object VaultTheme {
    val glass: VaultGlassColors
        @Composable get() = LocalVaultGlassColors.current
}

@Composable
fun PersonalVaultTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val useDarkTheme = themeMode == AppThemeMode.DARK

    val glassColors = if (useDarkTheme) DarkVaultGlassColors else LightVaultGlassColors

    CompositionLocalProvider(LocalVaultGlassColors provides glassColors) {
        MaterialTheme(
            colorScheme = if (useDarkTheme) DarkColors else LightColors,
            typography = PersonalVaultTypography,
            shapes = PersonalVaultShapes,
            content = content
        )
    }
}

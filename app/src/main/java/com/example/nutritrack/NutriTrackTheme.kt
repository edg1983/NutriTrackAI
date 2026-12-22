package com.example.nutritrack

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

object BitePalColors {
    val BackgroundCream = Color(0xFFFAF6F0)
    val CardWhite = Color(0xFFFFFFFF)
    val SurfacePeach = Color(0xFFFFF2E5)
    val SurfaceMint = Color(0xFFEAFBF1)
    val SurfaceSky = Color(0xFFEAF5FF)
    val SurfaceBerry = Color(0xFFFFEEF2)
    val SurfaceLavender = Color(0xFFF3EEFF)
    val SurfaceWarmMuted = Color(0xFFF3EFE8)

    val PrimaryEmerald = Color(0xFF16A34A)
    val PrimaryEmeraldBright = Color(0xFF22C55E)
    val PrimaryEmeraldDark = Color(0xFF14532D)

    val AccentCoral = Color(0xFFFF6B35)
    val AccentCoralSoft = Color(0xFFFFE4D6)

    val StreakOrange = Color(0xFFFF7A00)
    val HeartPink = Color(0xFFF43F5E)
    val XpGold = Color(0xFFF59E0B)

    val MacroProtein = Color(0xFFF43F5E)
    val MacroCarbs = Color(0xFFF59E0B)
    val MacroFat = Color(0xFF8B5CF6)
    val MacroFiber = Color(0xFF10B981)
    val WaterCyan = Color(0xFF0EA5E9)

    val TextPrimary = Color(0xFF1C2434)
    val TextSecondary = Color(0xFF64748B)
    val BorderSoft = Color(0xFFEDE6DC)
}

fun healthScoreColor(score: Int): Color = when {
    score >= 80 -> BitePalColors.PrimaryEmerald
    score >= 60 -> BitePalColors.XpGold
    else -> BitePalColors.AccentCoral
}

private val BitePalColorScheme = lightColorScheme(
    primary = BitePalColors.PrimaryEmerald,
    onPrimary = Color.White,
    primaryContainer = BitePalColors.SurfaceMint,
    onPrimaryContainer = BitePalColors.PrimaryEmeraldDark,
    secondary = BitePalColors.AccentCoral,
    onSecondary = Color.White,
    secondaryContainer = BitePalColors.SurfacePeach,
    onSecondaryContainer = Color(0xFF7C2D12),
    tertiary = BitePalColors.WaterCyan,
    onTertiary = Color.White,
    tertiaryContainer = BitePalColors.SurfaceSky,
    onTertiaryContainer = Color(0xFF0C4A6E),
    background = BitePalColors.BackgroundCream,
    onBackground = BitePalColors.TextPrimary,
    surface = BitePalColors.CardWhite,
    onSurface = BitePalColors.TextPrimary,
    surfaceVariant = BitePalColors.SurfaceWarmMuted,
    onSurfaceVariant = BitePalColors.TextSecondary,
    outline = BitePalColors.BorderSoft,
    outlineVariant = BitePalColors.BorderSoft,
    error = Color(0xFFE11D48),
    onError = Color.White
)

private val BitePalShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun NutriTrackTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = BitePalColorScheme,
        shapes = BitePalShapes,
        content = content
    )
}

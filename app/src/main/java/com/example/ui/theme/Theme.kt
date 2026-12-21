package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class WorkspaceExtendedColors(
    val warning: Color = StatusWarning,
    val onWarning: Color = OnWarningDark,
    val success: Color = StatusSuccess,
    val sidebarSurface: Color = SurfaceSidebar,
    val controlSurface: Color = SurfaceControl,
    val composerSurface: Color = SurfaceComposer,
    val endpointText: Color = OnSurfaceEndpoint,
    val badgeGreen: Color = BadgeGreenBg,
    val badgeBlue: Color = BadgeBlueBg,
    val badgeDark: Color = BadgeDarkBg,
    val starBadge: Color = StarBadgeOrange,
    val botOrange: Color = BotOrange,
    val botBlue: Color = BotBlue,
    val botGreen: Color = BotGreen,
    val botPurple: Color = BotPurple,
    val botPink: Color = BotPink,
    val botSlate: Color = BotSlate
)

val LocalWorkspaceColors = staticCompositionLocalOf { WorkspaceExtendedColors() }

private val BinnyDarkColorScheme = darkColorScheme(
    primary = PrimaryCrimson,
    onPrimary = OnPrimaryDark,
    primaryContainer = PrimaryContainerDark,
    onPrimaryContainer = OnPrimaryContainerLight,
    secondary = SecondaryBlue,
    onSecondary = OnSecondaryDark,
    secondaryContainer = SecondaryContainerDark,
    onSecondaryContainer = OnSecondaryContainerLight,
    tertiary = TertiaryEmerald,
    onTertiary = OnTertiaryDark,
    background = SurfaceBase,
    onBackground = OnSurfacePrimary,
    surface = SurfaceBase,
    onSurface = OnSurfacePrimary,
    surfaceVariant = SurfaceContainer,
    onSurfaceVariant = OnSurfaceVariantMuted,
    surfaceContainerLowest = SurfaceContainerLowest,
    surfaceContainerLow = SurfaceContainerLow,
    surfaceContainer = SurfaceContainer,
    surfaceContainerHigh = SurfaceContainerHigh,
    surfaceContainerHighest = SurfaceContainerHighest,
    outline = OutlineStandard,
    outlineVariant = OutlineVariantSubtle,
    error = StatusError,
    onError = OnErrorDark
)

val BinnyShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun BinnyLabTheme(
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalWorkspaceColors provides WorkspaceExtendedColors()) {
        MaterialTheme(
            colorScheme = BinnyDarkColorScheme,
            typography = BinnyTypography,
            shapes = BinnyShapes,
            content = content
        )
    }
}

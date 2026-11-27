package com.sureapp.android.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Quiet Mineral Dark Palette
val MineralBg = Color(0xFF0E1110)
val MineralSurface = Color(0xFF151918)
val MineralContainerLowest = Color(0xFF0B0E0D)
val MineralContainerLow = Color(0xFF151918)
val MineralContainer = Color(0xFF1B201E)
val MineralContainerHigh = Color(0xFF232926)
val MineralContainerHighest = Color(0xFF2C3330)
val MineralOnSurface = Color(0xFFECEFEA)
val MineralOnSurfaceVariant = Color(0xFF9DA6A1)
val MineralOutline = Color(0xFF3D4541)
val MineralOutlineVariant = Color(0xFF2A302D)

val SagePrimary = Color(0xFF8FD4A4)
val SageOnPrimary = Color(0xFF0B2817)
val SageContainer = Color(0xFF1B3B27)
val SageOnContainer = Color(0xFFC7EED2)

val MineralSecondary = Color(0xFFA8B5AD)
val MineralOnSecondary = Color(0xFF16201B)
val MineralSecondaryContainer = Color(0xFF262D2A)
val MineralOnSecondaryContainer = Color(0xFFD7E0DA)

val OchreTertiary = Color(0xFFE4B363)
val OchreOnTertiary = Color(0xFF2E1F04)
val OchreContainer = Color(0xFF382A14)
val OchreOnContainer = Color(0xFFF7DAB0)

val MineralError = Color(0xFFE67C73)
val MineralOnError = Color(0xFF3B0E0B)
val MineralErrorContainer = Color(0xFF441B18)
val MineralOnErrorContainer = Color(0xFFFFDAD6)

// Authoritative Lock Phone hero tokens
val CompleteContainerDark = Color(0xFFECEFEA)
val OnCompleteContainerDark = Color(0xFF111513)
val CompleteContainerLight = Color(0xFF181C1A)
val OnCompleteContainerLight = Color(0xFFFFFFFF)

val TabularStyle = TextStyle(fontFeatureSettings = "tnum")

val SureDarkColorScheme = darkColorScheme(
    primary = SagePrimary,
    onPrimary = SageOnPrimary,
    primaryContainer = SageContainer,
    onPrimaryContainer = SageOnContainer,
    secondary = MineralSecondary,
    onSecondary = MineralOnSecondary,
    secondaryContainer = MineralSecondaryContainer,
    onSecondaryContainer = MineralOnSecondaryContainer,
    tertiary = OchreTertiary,
    onTertiary = OchreOnTertiary,
    tertiaryContainer = OchreContainer,
    onTertiaryContainer = OchreOnContainer,
    background = MineralBg,
    onBackground = MineralOnSurface,
    surface = MineralSurface,
    onSurface = MineralOnSurface,
    surfaceVariant = MineralContainerHigh,
    onSurfaceVariant = MineralOnSurfaceVariant,
    surfaceContainerLowest = MineralContainerLowest,
    surfaceContainerLow = MineralContainerLow,
    surfaceContainer = MineralContainer,
    surfaceContainerHigh = MineralContainerHigh,
    surfaceContainerHighest = MineralContainerHighest,
    outline = MineralOutline,
    outlineVariant = MineralOutlineVariant,
    error = MineralError,
    onError = MineralOnError,
    errorContainer = MineralErrorContainer,
    onErrorContainer = MineralOnErrorContainer,
)

val SureLightColorScheme = lightColorScheme(
    primary = Color(0xFF1E6B43),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCBEBD5),
    onPrimaryContainer = Color(0xFF0A331D),
    secondary = Color(0xFF4E5B53),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCE3DE),
    onSecondaryContainer = Color(0xFF1A221E),
    tertiary = Color(0xFF945D0E),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFBE7C6),
    onTertiaryContainer = Color(0xFF331D00),
    background = Color(0xFFF5F6F3),
    onBackground = Color(0xFF181C1A),
    surface = Color(0xFFEFF1ED),
    onSurface = Color(0xFF181C1A),
    surfaceVariant = Color(0xFFE1E5DF),
    onSurfaceVariant = Color(0xFF555E59),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFEFF1ED),
    surfaceContainer = Color(0xFFE9ECE7),
    surfaceContainerHigh = Color(0xFFE1E5DF),
    surfaceContainerHighest = Color(0xFFD7DCD5),
    outline = Color(0xFF8B948F),
    outlineVariant = Color(0xFFD5DBD6),
    error = Color(0xFFB83B32),
    onError = Color.White,
    errorContainer = Color(0xFFFBE2DF),
    onErrorContainer = Color(0xFF410E0B),
)

private val SureTypography = Typography(
    headlineLarge = TextStyle(
        fontSize = 28.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.5).sp,
    ),
    headlineSmall = TextStyle(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.3).sp,
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal,
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.1.sp,
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.2.sp,
    ),
)

@Composable
fun SureTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val scheme = if (darkTheme) SureDarkColorScheme else SureLightColorScheme
    MaterialTheme(
        colorScheme = scheme,
        typography = SureTypography,
        content = content,
    )
}

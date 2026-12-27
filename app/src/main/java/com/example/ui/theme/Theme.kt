@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.ui.theme

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.EffectsLevel

@Immutable
data class ClipFinderTokens(
    val isDark: Boolean,
    val bgTop: Color,
    val bgBottom: Color,
    val surface1: Color,
    val surface2: Color,
    val surface3: Color,
    val sheet: Color,
    val hairline: Color,
    val rimTop: Color,
    val rimBottom: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accentStart: Color,
    val accentEnd: Color,
    val accentSoft: Color,
    val indigoText: Color,
    val heatLow: Color,
    val heatMid: Color,
    val heatHigh: Color,
    val heatLowText: Color,
    val heatMidText: Color,
    val heatHighText: Color,
    val topPeakStart: Color,
    val topPeakEnd: Color,
    val onTopPeak: Color,
    val success: Color,
    val successText: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val warningText: Color,
    val error: Color,
    val errorText: Color,
    val errorContainer: Color,
    val onErrorContainer: Color,
    val badgeIndigo: Color,
    val badgeCoral: Color,
    val badgeAmber: Color,
    val badgeGreen: Color,
    val highContrastButton: Color,
    val onHighContrastButton: Color,
    val videoStageBlack: Color
)

@Immutable
data class ClipFinderExtendedColors(
    val isDark: Boolean,
    val primarySoft: Color,
    val successAccent: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val videoStageBlack: Color,
    val cardBorderWidth: Dp,
    val cardShadowElevation: Dp,
    val cardAmbientShadowColor: Color
)

private val LightTokens = ClipFinderTokens(
    isDark = false,
    bgTop = LightBg,
    bgBottom = LightBg,
    surface1 = LightSurface1,
    surface2 = LightSurface2,
    surface3 = LightSurface3,
    sheet = LightSheet,
    hairline = LightHairline,
    rimTop = LightRimTop,
    rimBottom = LightRimBottom,
    textPrimary = LightTextPrimary,
    textSecondary = LightTextSecondary,
    textTertiary = LightTextTertiary,
    accentStart = LightAccentStart,
    accentEnd = LightAccentEnd,
    accentSoft = LightAccentSoft,
    indigoText = LightIndigoText,
    heatLow = LightHeatLow,
    heatMid = LightHeatMid,
    heatHigh = LightHeatHigh,
    heatLowText = LightHeatLowText,
    heatMidText = LightHeatMidText,
    heatHighText = LightHeatHighText,
    topPeakStart = LightTopPeakStart,
    topPeakEnd = LightTopPeakEnd,
    onTopPeak = LightOnTopPeak,
    success = LightSuccess,
    successText = LightSuccessText,
    successContainer = LightSuccessContainer,
    onSuccessContainer = LightOnSuccessContainer,
    warning = LightWarning,
    warningText = LightWarningText,
    error = LightError,
    errorText = LightError,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer,
    badgeIndigo = LightAccentStart,
    badgeCoral = LightHeatHigh,
    badgeAmber = LightHeatMid,
    badgeGreen = LightSuccess,
    highContrastButton = LightPrimaryCta,
    onHighContrastButton = LightOnPrimaryCta,
    videoStageBlack = VideoStageBlack
)

private val DarkTokens = ClipFinderTokens(
    isDark = true,
    bgTop = DarkBgTop,
    bgBottom = DarkBgBottom,
    surface1 = DarkSurface1,
    surface2 = DarkSurface2,
    surface3 = DarkSurface3,
    sheet = DarkSurface2,
    hairline = DarkHairline,
    rimTop = DarkRimTop,
    rimBottom = DarkRimBottom,
    textPrimary = DarkTextPrimary,
    textSecondary = DarkTextSecondary,
    textTertiary = DarkTextTertiary,
    accentStart = DarkAccentStart,
    accentEnd = DarkAccentEnd,
    accentSoft = DarkAccentSoft,
    indigoText = DarkIndigoText,
    heatLow = DarkHeatLow,
    heatMid = DarkHeatMid,
    heatHigh = DarkHeatHigh,
    heatLowText = DarkHeatLow,
    heatMidText = DarkHeatMid,
    heatHighText = DarkHeatHigh,
    topPeakStart = DarkTopPeakStart,
    topPeakEnd = DarkTopPeakEnd,
    onTopPeak = DarkOnTopPeak,
    success = DarkSuccess,
    successText = DarkSuccess,
    successContainer = DarkSuccessContainer,
    onSuccessContainer = DarkOnSuccessContainer,
    warning = DarkWarning,
    warningText = DarkWarning,
    error = DarkError,
    errorText = DarkError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer,
    badgeIndigo = DarkAccentStart,
    badgeCoral = DarkHeatHigh,
    badgeAmber = DarkHeatMid,
    badgeGreen = DarkSuccess,
    highContrastButton = DarkPrimaryCta,
    onHighContrastButton = DarkOnPrimaryCta,
    videoStageBlack = VideoStageBlack
)

private val LightExtendedColors = ClipFinderExtendedColors(
    isDark = false,
    primarySoft = LightAccentSoft,
    successAccent = LightSuccess,
    successContainer = LightSuccessContainer,
    onSuccessContainer = LightOnSuccessContainer,
    videoStageBlack = VideoStageBlack,
    cardBorderWidth = 1.dp,
    cardShadowElevation = 4.dp,
    cardAmbientShadowColor = Color(0xFF3C46AA).copy(alpha = 0.16f)
)

private val DarkExtendedColors = ClipFinderExtendedColors(
    isDark = true,
    primarySoft = DarkAccentSoft,
    successAccent = DarkSuccess,
    successContainer = DarkSuccessContainer,
    onSuccessContainer = DarkOnSuccessContainer,
    videoStageBlack = VideoStageBlack,
    cardBorderWidth = 1.dp,
    cardShadowElevation = 0.dp,
    cardAmbientShadowColor = Color.Transparent
)

val LocalClipFinderTokens = staticCompositionLocalOf { LightTokens }
val LocalClipFinderColors = staticCompositionLocalOf { LightExtendedColors }

private val ClipFinderLightColorScheme = lightColorScheme(
    primary = LightAccentStart,
    onPrimary = Color.White,
    primaryContainer = LightAccentSoft,
    onPrimaryContainer = LightIndigoText,
    secondary = LightSuccess,
    onSecondary = Color.White,
    secondaryContainer = LightSuccessContainer,
    onSecondaryContainer = LightOnSuccessContainer,
    tertiary = LightAccentEnd,
    onTertiary = Color.White,
    background = LightBg,
    onBackground = LightTextPrimary,
    surface = LightSurface2,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurface3,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLowest = LightSurface1,
    surfaceContainerLow = LightSurface1,
    surfaceContainer = LightSurface2,
    surfaceContainerHigh = LightSurface3,
    surfaceContainerHighest = LightSurface3,
    surfaceTint = Color.Transparent,
    outline = LightHairline,
    outlineVariant = LightHairline,
    error = LightError,
    onError = Color.White,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer
)

private val ClipFinderDarkColorScheme = darkColorScheme(
    primary = DarkAccentEnd,
    onPrimary = DarkTextPrimary,
    primaryContainer = DarkAccentSoft,
    onPrimaryContainer = DarkIndigoText,
    secondary = DarkSuccess,
    onSecondary = DarkOnPrimaryCta,
    secondaryContainer = DarkSuccessContainer,
    onSecondaryContainer = DarkOnSuccessContainer,
    tertiary = DarkAccentStart,
    onTertiary = DarkTextPrimary,
    background = DarkBgBottom,
    onBackground = DarkTextPrimary,
    surface = DarkSurface2,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurface3,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainerLowest = DarkSurface1,
    surfaceContainerLow = DarkSurface1,
    surfaceContainer = DarkSurface2,
    surfaceContainerHigh = DarkSurface3,
    surfaceContainerHighest = DarkSurface3,
    surfaceTint = Color.Transparent,
    outline = DarkHairline,
    outlineVariant = DarkHairline,
    error = DarkError,
    onError = DarkOnPrimaryCta,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer
)

@Composable
fun ClipFinderTheme(
    darkTheme: Boolean,
    effectsLevel: EffectsLevel = EffectsLevel.RICH,
    content: @Composable () -> Unit
) {
    val tokens = if (darkTheme) DarkTokens else LightTokens
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors
    val colorScheme = if (darkTheme) ClipFinderDarkColorScheme else ClipFinderLightColorScheme
    val effectsConfig = rememberEffectsConfig(effectsLevel)
    val rippleConfig = RippleConfiguration(
        color = tokens.accentEnd
    )

    CompositionLocalProvider(
        LocalClipFinderTokens provides tokens,
        LocalClipFinderColors provides extendedColors,
        LocalEffects provides effectsConfig,
        LocalRippleConfiguration provides rippleConfig
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = AppShapes,
            typography = Typography,
            content = content
        )
    }
}

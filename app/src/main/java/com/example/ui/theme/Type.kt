package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import com.example.R

val InterFontFamily = FontFamily(
    Font(R.font.inter_400, FontWeight.Normal),
    Font(R.font.inter_500, FontWeight.Medium),
    Font(R.font.inter_600, FontWeight.SemiBold),
    Font(R.font.inter_700, FontWeight.Bold)
)

private val NoFontPadPlatformStyle = PlatformTextStyle(
    includeFontPadding = false
)

private val CenterLineHeightStyle = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.None
)

private fun interStyle(
    fontWeight: FontWeight,
    fontSizeSp: Int,
    lineHeightSp: Int,
    letterSpacingSp: Float = 0f,
    tnum: Boolean = false
): TextStyle = TextStyle(
    fontFamily = InterFontFamily,
    fontWeight = fontWeight,
    fontSize = fontSizeSp.sp,
    lineHeight = lineHeightSp.sp,
    letterSpacing = letterSpacingSp.sp,
    fontFeatureSettings = if (tnum) "tnum" else null,
    platformStyle = NoFontPadPlatformStyle,
    lineHeightStyle = CenterLineHeightStyle
)

/**
 * Type ramp:
 * Wordmark:       SemiBold 24/30 ls -0.3
 * Screen title:   SemiBold 28/34 ls -0.4
 * Section header: SemiBold 20/26 ls -0.2
 * Card/row title: SemiBold 17/24
 * Body:           Regular  15/22
 * Meta/caption:   Medium   13/18, 12/16 smallest
 */
val Typography = Typography(
    displaySmall = interStyle(
        fontWeight = FontWeight.SemiBold,
        fontSizeSp = 28,
        lineHeightSp = 34,
        letterSpacingSp = -0.4f
    ),
    headlineSmall = interStyle(
        fontWeight = FontWeight.SemiBold,
        fontSizeSp = 20,
        lineHeightSp = 26,
        letterSpacingSp = -0.2f
    ),
    titleLarge = interStyle(
        fontWeight = FontWeight.SemiBold,
        fontSizeSp = 20,
        lineHeightSp = 26,
        letterSpacingSp = -0.2f
    ),
    titleMedium = interStyle(
        fontWeight = FontWeight.SemiBold,
        fontSizeSp = 17,
        lineHeightSp = 24
    ),
    titleSmall = interStyle(
        fontWeight = FontWeight.SemiBold,
        fontSizeSp = 17,
        lineHeightSp = 24
    ),
    bodyLarge = interStyle(
        fontWeight = FontWeight.Normal,
        fontSizeSp = 15,
        lineHeightSp = 22
    ),
    bodyMedium = interStyle(
        fontWeight = FontWeight.Normal,
        fontSizeSp = 15,
        lineHeightSp = 22
    ),
    bodySmall = interStyle(
        fontWeight = FontWeight.Medium,
        fontSizeSp = 12,
        lineHeightSp = 16,
        tnum = true
    ),
    labelLarge = interStyle(
        fontWeight = FontWeight.Medium,
        fontSizeSp = 13,
        lineHeightSp = 18,
        tnum = true
    ),
    labelMedium = interStyle(
        fontWeight = FontWeight.Medium,
        fontSizeSp = 13,
        lineHeightSp = 18,
        tnum = true
    ),
    labelSmall = interStyle(
        fontWeight = FontWeight.Medium,
        fontSizeSp = 12,
        lineHeightSp = 16,
        tnum = true
    )
)

val WordmarkStyle = interStyle(
    fontWeight = FontWeight.SemiBold,
    fontSizeSp = 24,
    lineHeightSp = 30,
    letterSpacingSp = -0.3f
)

val HeroTimeStyle = interStyle(
    fontWeight = FontWeight.SemiBold,
    fontSizeSp = 24,
    lineHeightSp = 28,
    tnum = true
)

val TabularStatStyle = interStyle(
    fontWeight = FontWeight.Bold,
    fontSizeSp = 20,
    lineHeightSp = 24,
    letterSpacingSp = -0.3f,
    tnum = true
)

val MetricNumeralStyle = interStyle(
    fontWeight = FontWeight.Bold,
    fontSizeSp = 40,
    lineHeightSp = 44,
    letterSpacingSp = -0.5f,
    tnum = true
)

val MetricUnitStyle = interStyle(
    fontWeight = FontWeight.Medium,
    fontSizeSp = 18,
    lineHeightSp = 22,
    tnum = true
)

val TabularTimestampStyle = interStyle(
    fontWeight = FontWeight.SemiBold,
    fontSizeSp = 24,
    lineHeightSp = 28,
    tnum = true
)

val TimestampSmallStyle = interStyle(
    fontWeight = FontWeight.Medium,
    fontSizeSp = 12,
    lineHeightSp = 16,
    tnum = true
)

val SectionEyebrowStyle = interStyle(
    fontWeight = FontWeight.SemiBold,
    fontSizeSp = 11,
    lineHeightSp = 14,
    letterSpacingSp = 0.8f
)

val ButtonTextStyle = interStyle(
    fontWeight = FontWeight.SemiBold,
    fontSizeSp = 16,
    lineHeightSp = 20
)

val ChipTextStyle = interStyle(
    fontWeight = FontWeight.SemiBold,
    fontSizeSp = 13,
    lineHeightSp = 16,
    tnum = true
)

val ChartTickStyle = interStyle(
    fontWeight = FontWeight.Medium,
    fontSizeSp = 11,
    lineHeightSp = 14,
    tnum = true
)

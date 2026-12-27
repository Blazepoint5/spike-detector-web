package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.EffectsLevel
import com.example.ui.theme.ChipTextStyle
import com.example.ui.theme.ClipFinderShapes
import com.example.ui.theme.ClipFinderTheme
import com.example.ui.theme.ClipFinderTokens
import com.example.ui.theme.DepthLevel
import com.example.ui.theme.LocalClipFinderTokens
import com.example.ui.theme.LocalEffects
import com.example.ui.theme.raised
import java.util.Locale

/**
 * 3D glossy rounded-square badge following the Level 3 recipe:
 * light-top -> base -> dark-bottom gradient, specular highlight ellipse, colored shadow,
 * and white rounded vector icon with a subtle 1dp drop shadow.
 */
@Composable
fun GlossBadge(
    icon: ImageVector,
    color: Color,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = size * 0.52f,
    shape: Shape = ClipFinderShapes.GlossBadge
) {
    val effects = LocalEffects.current
    val endColor = lerp(color, Color.Black, 0.10f)

    Box(
        modifier = modifier
            .size(size)
            .raised(
                shape = shape,
                level = DepthLevel.LEVEL_3,
                baseColor = color,
                accentStart = color,
                accentEnd = endColor
            ),
        contentAlignment = Alignment.Center
    ) {
        if (!effects.isLite) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.Black.copy(alpha = 0.24f),
                modifier = Modifier
                    .size(iconSize)
                    .offset(y = 1.dp)
                    .alpha(0.75f)
            )
        }
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(iconSize)
        )
    }
}

fun heatScoreColor(score: Double, tokens: ClipFinderTokens): Color {
    return when {
        score >= 6.0 -> tokens.heatHigh
        score >= 3.0 -> tokens.heatMid
        else -> tokens.heatLow
    }
}

fun heatScoreOnTextColor(score: Double, tokens: ClipFinderTokens): Color {
    return when {
        score >= 6.0 -> tokens.heatHighText
        score >= 3.0 -> tokens.heatMidText
        else -> tokens.heatLowText
    }
}

/**
 * Heat score badge colored from the heat scale.
 * Top peak (isTopPeak=true) gets the Level-3 #FF9A7A -> #FF6F9A gradient badge;
 * secondary peaks render as quieter @14% tinted chips with accessible on-color text.
 */
@Composable
fun HeatBadge(
    score: Double,
    isTopPeak: Boolean = false,
    modifier: Modifier = Modifier
) {
    val tokens = LocalClipFinderTokens.current
    val scoreText = String.format(Locale.US, "%.1fx", score)

    if (isTopPeak) {
        Row(
            modifier = modifier
                .raised(
                    shape = RoundedCornerShape(12.dp),
                    level = DepthLevel.LEVEL_3,
                    baseColor = tokens.topPeakStart,
                    accentStart = tokens.topPeakStart,
                    accentEnd = tokens.topPeakEnd
                )
                .padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.LocalFireDepartment,
                contentDescription = null,
                tint = tokens.onTopPeak,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = scoreText,
                style = ChipTextStyle,
                color = tokens.onTopPeak,
                maxLines = 1
            )
        }
    } else {
        val fillBase = heatScoreColor(score, tokens)
        val onText = heatScoreOnTextColor(score, tokens)
        Row(
            modifier = modifier
                .clip(RoundedCornerShape(10.dp))
                .background(fillBase.copy(alpha = 0.14f))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.LocalFireDepartment,
                contentDescription = null,
                tint = onText,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = scoreText,
                style = ChipTextStyle,
                color = onText,
                maxLines = 1
            )
        }
    }
}

@Preview(name = "GlossBadge Light", showBackground = true, backgroundColor = 0xFFE6E9F4)
@Composable
private fun GlossBadgeLightPreview() {
    ClipFinderTheme(darkTheme = false, effectsLevel = EffectsLevel.RICH) {
        val tokens = LocalClipFinderTokens.current
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlossBadge(icon = Icons.Rounded.Check, color = tokens.badgeGreen)
            GlossBadge(icon = Icons.Rounded.WarningAmber, color = tokens.badgeAmber)
            GlossBadge(icon = Icons.Rounded.ErrorOutline, color = tokens.badgeCoral)
            GlossBadge(icon = Icons.Rounded.AutoAwesome, color = tokens.badgeIndigo)
            GlossBadge(icon = Icons.Rounded.PlayArrow, color = tokens.accentEnd, size = 48.dp)
            HeatBadge(score = 11.3, isTopPeak = true)
            HeatBadge(score = 4.6, isTopPeak = false)
        }
    }
}

@Preview(name = "GlossBadge Dark", showBackground = true, backgroundColor = 0xFF090B12)
@Composable
private fun GlossBadgeDarkPreview() {
    ClipFinderTheme(darkTheme = true, effectsLevel = EffectsLevel.RICH) {
        val tokens = LocalClipFinderTokens.current
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlossBadge(icon = Icons.Rounded.Check, color = tokens.badgeGreen)
            GlossBadge(icon = Icons.Rounded.WarningAmber, color = tokens.badgeAmber)
            GlossBadge(icon = Icons.Rounded.ErrorOutline, color = tokens.badgeCoral)
            GlossBadge(icon = Icons.Rounded.AutoAwesome, color = tokens.badgeIndigo)
            HeatBadge(score = 11.3, isTopPeak = true)
            HeatBadge(score = 4.6, isTopPeak = false)
        }
    }
}

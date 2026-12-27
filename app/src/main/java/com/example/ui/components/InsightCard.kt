package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.EffectsLevel
import com.example.R
import com.example.ui.theme.ClipFinderShapes
import com.example.ui.theme.ClipFinderTheme
import com.example.ui.theme.DepthLevel
import com.example.ui.theme.LocalClipFinderTokens
import com.example.ui.theme.LocalEffects
import com.example.ui.theme.raised

enum class InsightTone {
    ACCENT,
    SUCCESS
}

@Composable
fun InsightCard(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    tone: InsightTone = InsightTone.ACCENT,
    icon: ImageVector? = null,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null,
    stackedCount: Int = 1
) {
    val tokens = LocalClipFinderTokens.current
    val effects = LocalEffects.current
    val glowColor = when (tone) {
        InsightTone.ACCENT -> tokens.accentStart
        InsightTone.SUCCESS -> tokens.success
    }

    Box(modifier = modifier.fillMaxWidth()) {
        if (stackedCount > 1) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .padding(top = 12.dp)
                    .height(68.dp)
                    .align(Alignment.BottomCenter)
                    .raised(
                        shape = ClipFinderShapes.Card,
                        level = DepthLevel.LEVEL_1,
                        baseColor = tokens.surface1
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = if (stackedCount > 1) 8.dp else 0.dp)
                .raised(
                    shape = ClipFinderShapes.Card,
                    level = DepthLevel.LEVEL_1,
                    baseColor = tokens.surface2
                )
                .drawWithCache {
                    val glowBrush = if (!effects.isLite) {
                        Brush.radialGradient(
                            colors = listOf(
                                glowColor.copy(alpha = if (tokens.isDark) 0.24f else 0.16f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.92f, size.height * 0.12f),
                            radius = (size.width * 0.72f).coerceAtLeast(1f)
                        )
                    } else {
                        null
                    }
                    onDrawBehind {
                        if (glowBrush != null) {
                            drawRect(brush = glowBrush)
                        }
                    }
                }
                .padding(start = 16.dp, end = if (onDismiss != null) 6.dp else 16.dp, top = 14.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (icon != null) {
                    GlossBadge(
                        icon = icon,
                        color = glowColor,
                        size = 36.dp,
                        iconSize = 19.dp
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = body,
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (onDismiss != null) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cd_dismiss_insight),
                            tint = tokens.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (!actionLabel.isNullOrBlank() && onActionClick != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    PillButton(
                        text = actionLabel,
                        onClick = onActionClick,
                        variant = PillButtonVariant.TONAL_INDIGO,
                        size = PillButtonSize.COMPACT
                    )
                    if (onDismiss != null) {
                        Spacer(modifier = Modifier.size(10.dp))
                    }
                }
            }
        }
    }
}

@Preview(name = "InsightCard Light", showBackground = true, backgroundColor = 0xFFE6E9F4)
@Composable
private fun InsightCardLightPreview() {
    ClipFinderTheme(darkTheme = false, effectsLevel = EffectsLevel.RICH) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            InsightCard(
                title = "Auto window selected: 30s",
                body = "Chat averaged 7.4 msgs/min, so ClipFinder widened buckets for cleaner peak separation.",
                tone = InsightTone.ACCENT,
                icon = Icons.Rounded.AutoAwesome,
                actionLabel = "Adjust",
                onActionClick = {},
                onDismiss = {},
                stackedCount = 2
            )
            InsightCard(
                title = "Export finished cleanly",
                body = "Used fast trim-optimized path with zero full-video re-encode.",
                tone = InsightTone.SUCCESS,
                icon = Icons.Rounded.FlashOn,
                onDismiss = {}
            )
        }
    }
}

@Preview(name = "InsightCard Dark", showBackground = true, backgroundColor = 0xFF090B12)
@Composable
private fun InsightCardDarkPreview() {
    ClipFinderTheme(darkTheme = true, effectsLevel = EffectsLevel.RICH) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            InsightCard(
                title = "Auto window selected: 30s",
                body = "Chat averaged 7.4 msgs/min, so ClipFinder widened buckets for cleaner peak separation.",
                tone = InsightTone.ACCENT,
                icon = Icons.Rounded.AutoAwesome,
                actionLabel = "Adjust",
                onActionClick = {},
                onDismiss = {},
                stackedCount = 2
            )
        }
    }
}

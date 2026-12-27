package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.EffectsLevel
import com.example.ui.theme.ClipFinderShapes
import com.example.ui.theme.ClipFinderTheme
import com.example.ui.theme.DepthLevel
import com.example.ui.theme.LocalClipFinderTokens
import com.example.ui.theme.TabularStatStyle
import com.example.ui.theme.raised

@Composable
fun SkeletonBlock(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp)
) {
    val tokens = LocalClipFinderTokens.current
    Box(
        modifier = modifier
            .clip(shape)
            .background(tokens.surface3)
    )
}

@Composable
fun MetricSkeletonCard(
    label: String,
    modifier: Modifier = Modifier
) {
    val tokens = LocalClipFinderTokens.current
    Column(
        modifier = modifier
            .raised(
                shape = ClipFinderShapes.Card,
                level = DepthLevel.LEVEL_1,
                baseColor = tokens.surface2
            )
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "-",
            style = TabularStatStyle,
            color = tokens.textSecondary
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textSecondary
        )
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    ctaLabel: String? = null,
    ctaIcon: ImageVector? = null,
    ctaTestTag: String? = null,
    onCtaClick: (() -> Unit)? = null,
    badgeColor: Color? = null
) {
    val tokens = LocalClipFinderTokens.current
    val resolvedBadgeColor = badgeColor ?: tokens.accentStart

    Column(
        modifier = modifier
            .fillMaxWidth()
            .raised(
                shape = ClipFinderShapes.Card,
                level = DepthLevel.LEVEL_1,
                baseColor = tokens.surface2
            )
            .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        GlossBadge(
            icon = icon,
            color = resolvedBadgeColor,
            size = 64.dp,
            iconSize = 32.dp,
            shape = RoundedCornerShape(20.dp)
        )

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = tokens.textPrimary,
            textAlign = TextAlign.Center
        )

        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.textSecondary,
            textAlign = TextAlign.Center
        )

        if (!ctaLabel.isNullOrBlank() && onCtaClick != null) {
            Spacer(modifier = Modifier.height(4.dp))
            PillButton(
                text = ctaLabel,
                onClick = onCtaClick,
                variant = PillButtonVariant.TONAL_INDIGO,
                leadingIcon = ctaIcon,
                modifier = if (ctaTestTag != null) {
                    Modifier.testTag(ctaTestTag)
                } else {
                    Modifier
                }
            )
        }
    }
}

@Preview(name = "Skeleton & Empty Light", showBackground = true, backgroundColor = 0xFFF4F5F9)
@Composable
private fun SkeletonAndEmptyLightPreview() {
    ClipFinderTheme(darkTheme = false, effectsLevel = EffectsLevel.RICH) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricSkeletonCard(label = "Messages", modifier = Modifier.weight(1f))
                MetricSkeletonCard(label = "Top Peak", modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SkeletonBlock(modifier = Modifier.width(96.dp).height(54.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SkeletonBlock(modifier = Modifier.width(160.dp).height(16.dp))
                    SkeletonBlock(modifier = Modifier.width(110.dp).height(14.dp))
                }
            }
            EmptyState(
                icon = Icons.Rounded.AutoGraph,
                title = "Find peak stream moments",
                body = "Paste a Twitch VOD link above or import a TwitchDownloader .json chat file.",
                ctaLabel = "Import .json file",
                ctaIcon = Icons.Rounded.FileOpen,
                onCtaClick = {}
            )
        }
    }
}

@Preview(name = "Skeleton & Empty Dark", showBackground = true, backgroundColor = 0xFF090B10)
@Composable
private fun SkeletonAndEmptyDarkPreview() {
    ClipFinderTheme(darkTheme = true, effectsLevel = EffectsLevel.RICH) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricSkeletonCard(label = "Messages", modifier = Modifier.weight(1f))
                MetricSkeletonCard(label = "Top Peak", modifier = Modifier.weight(1f))
            }
            EmptyState(
                icon = Icons.Rounded.AutoGraph,
                title = "Find peak stream moments",
                body = "Paste a Twitch VOD link above or import a TwitchDownloader .json chat file.",
                ctaLabel = "Import .json file",
                ctaIcon = Icons.Rounded.FileOpen,
                onCtaClick = {}
            )
        }
    }
}

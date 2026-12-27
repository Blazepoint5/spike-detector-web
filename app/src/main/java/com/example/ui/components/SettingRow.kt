package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.EffectsLevel
import com.example.ui.theme.ClipFinderShapes
import com.example.ui.theme.ClipFinderTheme
import com.example.ui.theme.DepthLevel
import com.example.ui.theme.LocalClipFinderTokens
import com.example.ui.theme.SectionEyebrowStyle
import com.example.ui.theme.pressBounce
import com.example.ui.theme.raised
import com.example.ui.theme.rememberPressHapticTrigger
import com.example.ui.theme.rememberPressProgress

@Composable
fun SectionEyebrow(
    text: String,
    modifier: Modifier = Modifier
) {
    val tokens = LocalClipFinderTokens.current
    Text(
        text = text.uppercase(),
        style = SectionEyebrowStyle,
        color = tokens.textTertiary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.padding(horizontal = 4.dp)
    )
}

@Composable
fun SettingGroupCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val tokens = LocalClipFinderTokens.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .raised(
                shape = ClipFinderShapes.Card,
                level = DepthLevel.LEVEL_2,
                baseColor = tokens.surface2
            ),
        content = content
    )
}

@Composable
fun SettingGroupDivider(modifier: Modifier = Modifier) {
    val tokens = LocalClipFinderTokens.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 68.dp, end = 16.dp)
            .height(1.dp)
            .background(tokens.hairline)
    )
}

@Composable
fun SettingRow(
    title: String,
    icon: ImageVector,
    badgeColor: Color,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    subtitleExtra: (@Composable () -> Unit)? = null,
    subtitleMaxLines: Int = 3,
    standaloneCard: Boolean = false,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null
) {
    val tokens = LocalClipFinderTokens.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressProgress by rememberPressProgress(interactionSource, enabled = enabled && onClick != null)
    val handleClick = rememberPressHapticTrigger { onClick?.invoke() }

    val cardMod = if (standaloneCard) {
        Modifier.raised(
            shape = ClipFinderShapes.Card,
            level = DepthLevel.LEVEL_2,
            baseColor = tokens.surface2,
            pressProgress = pressProgress
        )
    } else {
        Modifier
    }

    val clickMod = if (onClick != null) {
        Modifier
            .pressBounce(interactionSource = interactionSource, enabled = enabled)
            .clip(if (standaloneCard) ClipFinderShapes.Card else MaterialTheme.shapes.small)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(color = tokens.accentEnd),
                enabled = enabled,
                onClick = handleClick
            )
    } else {
        Modifier
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .then(cardMod)
            .then(clickMod)
            .alpha(if (enabled) 1f else 0.5f)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        GlossBadge(
            icon = icon,
            color = badgeColor,
            size = 40.dp
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelLarge,
                    color = tokens.textSecondary,
                    maxLines = subtitleMaxLines,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (subtitleExtra != null) {
                subtitleExtra()
            }
        }

        if (trailing != null) {
            trailing()
        }
    }
}

@Preview(name = "SettingRow Light", showBackground = true, backgroundColor = 0xFFE6E9F4)
@Composable
private fun SettingRowLightPreview() {
    ClipFinderTheme(darkTheme = false, effectsLevel = EffectsLevel.RICH) {
        val tokens = LocalClipFinderTokens.current
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionEyebrow("EXPORT")
            SettingGroupCard {
                SettingRow(
                    title = "Fast landscape export",
                    subtitle = "Cuts 16:9 clips without re-encoding most video.",
                    icon = Icons.Rounded.FlashOn,
                    badgeColor = tokens.badgeGreen,
                    onClick = {},
                    trailing = {
                        RecessedSwitch(checked = true, onCheckedChange = {})
                    }
                )
                SettingGroupDivider()
                SettingRow(
                    title = "History limit",
                    subtitle = "Max analyzed VODs saved locally",
                    icon = Icons.Rounded.History,
                    badgeColor = tokens.badgeIndigo,
                    onClick = {},
                    trailing = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "10",
                                style = MaterialTheme.typography.labelLarge,
                                color = tokens.textSecondary
                            )
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = tokens.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                )
            }
            SettingRow(
                title = "Smart chat filter",
                subtitle = "Filters giveaways & bot spam automatically.",
                icon = Icons.Rounded.AutoAwesome,
                badgeColor = tokens.badgeCoral,
                standaloneCard = true,
                onClick = {}
            )
        }
    }
}

@Preview(name = "SettingRow Dark", showBackground = true, backgroundColor = 0xFF090B12)
@Composable
private fun SettingRowDarkPreview() {
    ClipFinderTheme(darkTheme = true, effectsLevel = EffectsLevel.RICH) {
        val tokens = LocalClipFinderTokens.current
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionEyebrow("EXPORT")
            SettingGroupCard {
                SettingRow(
                    title = "Fast landscape export",
                    subtitle = "Cuts 16:9 clips without re-encoding most video.",
                    icon = Icons.Rounded.FlashOn,
                    badgeColor = tokens.badgeGreen,
                    onClick = {},
                    trailing = {
                        RecessedSwitch(checked = true, onCheckedChange = {})
                    }
                )
                SettingGroupDivider()
                SettingRow(
                    title = "History limit",
                    subtitle = "10 VODs saved locally",
                    icon = Icons.Rounded.History,
                    badgeColor = tokens.badgeIndigo,
                    onClick = {},
                    trailing = {
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = tokens.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                )
            }
        }
    }
}

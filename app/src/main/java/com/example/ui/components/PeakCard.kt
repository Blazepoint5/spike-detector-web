package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.EmojiPeople
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.SentimentVerySatisfied
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.EffectsLevel
import com.example.Peak
import com.example.R
import com.example.formatTimestamp
import com.example.ui.theme.ChipTextStyle
import com.example.ui.theme.ClipFinderShapes
import com.example.ui.theme.ClipFinderTheme
import com.example.ui.theme.ClipFinderTokens
import com.example.ui.theme.DepthLevel
import com.example.ui.theme.HeroTimeStyle
import com.example.ui.theme.LocalClipFinderTokens
import com.example.ui.theme.LocalEffects
import com.example.ui.theme.pressBounce
import com.example.ui.theme.raised
import com.example.ui.theme.rememberPressHapticTrigger
import com.example.ui.theme.rememberPressProgress
import java.text.NumberFormat
import java.util.Locale

enum class PeakMoodTone {
    INDIGO,
    HEAT_LOW,
    HEAT_MID,
    HEAT_HIGH,
    SUCCESS
}

data class ParsedPeakTag(
    val label: String,
    val icon: ImageVector,
    val tone: PeakMoodTone,
    val isUserCount: Boolean
)

/**
 * Strips leading emoji prefixes emitted by SpikeDetector without modifying detector logic,
 * returning clean text + Material Rounded icon.
 */
fun parsePeakTag(rawTag: String): ParsedPeakTag? {
    val clean = buildString(rawTag.length) {
        var i = 0
        while (i < rawTag.length) {
            val cp = rawTag.codePointAt(i)
            val charCount = Character.charCount(cp)
            val type = Character.getType(cp)
            val isEmojiOrSymbol = cp in 0x1F000..0x1FAFF ||
                cp in 0x2600..0x27BF ||
                cp == 0xFE0F ||
                cp == 0x200D ||
                type == Character.OTHER_SYMBOL.toInt()
            if (!isEmojiOrSymbol) {
                appendCodePoint(cp)
            }
            i += charCount
        }
    }.trim()

    if (clean.isBlank()) return null
    val lower = clean.lowercase(Locale.US)
    return when {
        lower.endsWith("users") || lower.endsWith("user") -> ParsedPeakTag(
            label = clean,
            icon = Icons.Rounded.People,
            tone = PeakMoodTone.INDIGO,
            isUserCount = true
        )
        lower.contains("hype") -> ParsedPeakTag(
            label = clean,
            icon = Icons.Rounded.LocalFireDepartment,
            tone = PeakMoodTone.HEAT_HIGH,
            isUserCount = false
        )
        lower.contains("burst") -> ParsedPeakTag(
            label = clean,
            icon = Icons.Rounded.ChatBubble,
            tone = PeakMoodTone.HEAT_LOW,
            isUserCount = false
        )
        lower.contains("funny") -> ParsedPeakTag(
            label = clean,
            icon = Icons.Rounded.SentimentVerySatisfied,
            tone = PeakMoodTone.HEAT_MID,
            isUserCount = false
        )
        lower.contains("shock") -> ParsedPeakTag(
            label = clean,
            icon = Icons.Rounded.Bolt,
            tone = PeakMoodTone.HEAT_HIGH,
            isUserCount = false
        )
        lower.contains("clip it") -> ParsedPeakTag(
            label = clean,
            icon = Icons.Rounded.MovieCreation,
            tone = PeakMoodTone.SUCCESS,
            isUserCount = false
        )
        lower.contains("giveaway") -> ParsedPeakTag(
            label = clean,
            icon = Icons.Rounded.CardGiftcard,
            tone = PeakMoodTone.HEAT_LOW,
            isUserCount = false
        )
        lower.contains("greeting") -> ParsedPeakTag(
            label = clean,
            icon = Icons.Rounded.EmojiPeople,
            tone = PeakMoodTone.HEAT_LOW,
            isUserCount = false
        )
        else -> ParsedPeakTag(
            label = clean,
            icon = Icons.Rounded.ChatBubble,
            tone = PeakMoodTone.INDIGO,
            isUserCount = false
        )
    }
}

private fun peakMoodColors(tone: PeakMoodTone, tokens: ClipFinderTokens): Pair<Color, Color> {
    return when (tone) {
        PeakMoodTone.INDIGO -> tokens.accentStart to tokens.indigoText
        PeakMoodTone.HEAT_LOW -> tokens.heatLow to tokens.heatLowText
        PeakMoodTone.HEAT_MID -> tokens.heatMid to tokens.heatMidText
        PeakMoodTone.HEAT_HIGH -> tokens.heatHigh to tokens.heatHighText
        PeakMoodTone.SUCCESS -> tokens.success to tokens.successText
    }
}

@Composable
fun PeakCard(
    rank: Int,
    peak: Peak,
    onClick: () -> Unit,
    onClipClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
    isMultiSelectMode: Boolean = false,
    isChecked: Boolean = false,
    isSearchResult: Boolean = false,
    showTimeRange: Boolean = false,
    onPreviewClick: (() -> Unit)? = null,
    testTag: String? = null,
    checkboxTestTag: String? = null,
    previewTestTag: String? = null,
    clipTestTag: String? = null
) {
    val tokens = LocalClipFinderTokens.current
    val effects = LocalEffects.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressProgress by rememberPressProgress(interactionSource)
    val handleCardClick = rememberPressHapticTrigger(onClick)
    val countFormatted = remember(peak.msgs) {
        NumberFormat.getIntegerInstance(Locale.US).format(peak.msgs)
    }
    val parsedTag = remember(peak.tag) { parsePeakTag(peak.tag) }
    val isHighlighted = if (isMultiSelectMode) isChecked else isSelected
    val baseSurfaceColor = if (isHighlighted && tokens.isDark) tokens.surface3 else tokens.surface2

    val glowColor = tokens.accentEnd.copy(alpha = if (tokens.isDark) 0.16f else 0.12f)
    val selectionGlowMod = if (isHighlighted && !effects.isLite) {
        Modifier.drawBehind {
            val cr = 26.dp.toPx()
            drawRoundRect(
                color = glowColor,
                cornerRadius = CornerRadius(cr, cr)
            )
        }
    } else {
        Modifier
    }

    val borderMod = if (isHighlighted) {
        Modifier.border(
            BorderStroke(1.5.dp, tokens.accentEnd.copy(alpha = 0.60f)),
            ClipFinderShapes.Card
        )
    } else {
        Modifier
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .pressBounce(interactionSource = interactionSource)
            .then(selectionGlowMod)
            .raised(
                shape = ClipFinderShapes.Card,
                level = DepthLevel.LEVEL_1,
                baseColor = baseSurfaceColor,
                pressProgress = pressProgress
            )
            .then(borderMod)
            .clip(ClipFinderShapes.Card)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(color = tokens.accentEnd),
                onClick = handleCardClick
            )
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Row 1: Rank + Hero Time on left; Heat chip on right
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (isMultiSelectMode) {
                    Icon(
                        imageVector = if (isChecked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = if (isChecked) tokens.indigoText else tokens.textSecondary,
                        modifier = Modifier
                            .size(24.dp)
                            .then(
                                if (checkboxTestTag != null) Modifier.testTag(checkboxTestTag) else Modifier
                            )
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(tokens.accentSoft)
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "#$rank",
                        style = ChipTextStyle,
                        color = tokens.indigoText,
                        maxLines = 1
                    )
                }

                Text(
                    text = formatTimestamp(peak.t),
                    style = HeroTimeStyle,
                    color = tokens.textPrimary,
                    maxLines = 1
                )
            }

            if (!isSearchResult || peak.score > 0.0) {
                HeatBadge(
                    score = peak.score,
                    isTopPeak = rank == 1
                )
            }
        }

        // Row 2: Single caption line ("55 hits · [users icon] 38 users · 8:31:00 – 8:31:30") + emoji-free mood chip
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val countLabel = if (isSearchResult) {
                    if (peak.msgs == 1) {
                        stringResource(R.string.search_hit_singular)
                    } else {
                        stringResource(R.string.search_hits_fmt, peak.msgs)
                    }
                } else {
                    stringResource(R.string.peak_msgs_fmt, countFormatted)
                }

                Text(
                    text = countLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = tokens.textSecondary,
                    maxLines = 1
                )

                if (parsedTag != null && parsedTag.isUserCount) {
                    Text(
                        text = "·",
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.textSecondary
                    )
                    Icon(
                        imageVector = parsedTag.icon,
                        contentDescription = null,
                        tint = tokens.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = parsedTag.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.textSecondary,
                        maxLines = 1
                    )
                }

                if (showTimeRange && peak.end > peak.start) {
                    Text(
                        text = "· ${formatTimestamp(peak.start)} – ${formatTimestamp(peak.end)}",
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (parsedTag != null && !parsedTag.isUserCount) {
                val (fillCol, textCol) = peakMoodColors(parsedTag.tone, tokens)
                Row(
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(fillCol.copy(alpha = 0.14f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = parsedTag.icon,
                        contentDescription = null,
                        tint = textCol,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = parsedTag.label,
                        style = ChipTextStyle,
                        color = textCol,
                        maxLines = 1
                    )
                }
            }
        }

        // Row 3: Top words on left (up to 2 lines); Play (44dp) + Tonal Indigo Clip pill aligned bottom-right
        if (peak.topWords.isNotBlank() || !isMultiSelectMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (peak.topWords.isNotBlank()) {
                    Text(
                        text = peak.topWords,
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }

                if (!isMultiSelectMode) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (onPreviewClick != null) {
                            val previewInteraction = remember { MutableInteractionSource() }
                            val previewPressProgress by rememberPressProgress(previewInteraction)
                            val handlePreview = rememberPressHapticTrigger(onPreviewClick)
                            val cdPreview = stringResource(R.string.cd_preview_moment)
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(44.dp)
                                    .pressBounce(interactionSource = previewInteraction)
                                    .raised(
                                        shape = CircleShape,
                                        level = DepthLevel.LEVEL_1,
                                        baseColor = tokens.surface3,
                                        pressProgress = previewPressProgress
                                    )
                                    .clip(CircleShape)
                                    .clickable(
                                        interactionSource = previewInteraction,
                                        indication = androidx.compose.material3.ripple(color = tokens.accentEnd),
                                        role = Role.Button,
                                        onClick = handlePreview
                                    )
                                    .then(
                                        if (previewTestTag != null) Modifier.testTag(previewTestTag) else Modifier
                                    )
                                    .semantics { contentDescription = cdPreview },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = tokens.indigoText,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        PillButton(
                            text = stringResource(R.string.btn_clip_plain),
                            onClick = onClipClick,
                            variant = PillButtonVariant.TONAL_INDIGO,
                            size = PillButtonSize.COMPACT,
                            leadingIcon = Icons.Rounded.ContentCut,
                            modifier = if (clipTestTag != null) Modifier.testTag(clipTestTag) else Modifier
                        )
                    }
                }
            }
        }
    }
}

@Preview(name = "PeakCard Light", showBackground = true, backgroundColor = 0xFFE6E9F4)
@Composable
private fun PeakCardLightPreview() {
    ClipFinderTheme(darkTheme = false, effectsLevel = EffectsLevel.RICH) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PeakCard(
                rank = 1,
                peak = Peak(
                    t = 4932,
                    msgs = 1420,
                    score = 11.3,
                    start = 4912,
                    end = 4950,
                    tag = "🔥 Hype",
                    topWords = "no way, clutch, w, cinema, pog"
                ),
                onClick = {},
                onClipClick = {},
                onPreviewClick = {},
                showTimeRange = true,
                isSelected = true
            )
            PeakCard(
                rank = 2,
                peak = Peak(
                    t = 10410,
                    msgs = 55,
                    score = 4.3,
                    start = 10390,
                    end = 10420,
                    tag = "🔎 38 users",
                    topWords = "kekw, lul, icant, bruh"
                ),
                onClick = {},
                onClipClick = {},
                onPreviewClick = {},
                isSearchResult = true,
                showTimeRange = true
            )
        }
    }
}

@Preview(name = "PeakCard Dark", showBackground = true, backgroundColor = 0xFF090B12)
@Composable
private fun PeakCardDarkPreview() {
    ClipFinderTheme(darkTheme = true, effectsLevel = EffectsLevel.RICH) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PeakCard(
                rank = 1,
                peak = Peak(
                    t = 4932,
                    msgs = 1420,
                    score = 9.4,
                    start = 4912,
                    end = 4950,
                    tag = "🤯 Shock",
                    topWords = "monkas, noooo, scuffed, cooked"
                ),
                onClick = {},
                onClipClick = {},
                onPreviewClick = {},
                showTimeRange = true,
                isSelected = true
            )
        }
    }
}

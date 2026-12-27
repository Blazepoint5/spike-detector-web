package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.EffectsLevel
import com.example.ui.theme.ButtonTextStyle
import com.example.ui.theme.ChipTextStyle
import com.example.ui.theme.ClipFinderShapes
import com.example.ui.theme.ClipFinderTheme
import com.example.ui.theme.DepthLevel
import com.example.ui.theme.LocalClipFinderTokens
import com.example.ui.theme.pressBounce
import com.example.ui.theme.raised
import com.example.ui.theme.rememberPressHapticTrigger
import com.example.ui.theme.rememberPressProgress

enum class PillButtonVariant {
    PRIMARY,
    ACCENT,
    TONAL_INDIGO,
    SECONDARY,
    DESTRUCTIVE
}

enum class PillButtonSize {
    STANDARD,
    COMPACT
}

@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: PillButtonVariant = PillButtonVariant.PRIMARY,
    size: PillButtonSize = PillButtonSize.STANDARD,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true
) {
    val tokens = LocalClipFinderTokens.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressProgress by rememberPressProgress(interactionSource, enabled = enabled)
    val handleClick = rememberPressHapticTrigger(onClick)
    val minVisualHeight = when {
        size == PillButtonSize.STANDARD -> 56.dp
        variant == PillButtonVariant.TONAL_INDIGO -> 44.dp
        else -> 40.dp
    }
    val horizontalPad = if (size == PillButtonSize.STANDARD) 20.dp else 14.dp

    val containerColor: Color
    val contentColor: Color
    val surfaceMod: Modifier

    when (variant) {
        PillButtonVariant.PRIMARY -> {
            containerColor = tokens.highContrastButton
            contentColor = tokens.onHighContrastButton
            surfaceMod = Modifier.raised(
                shape = ClipFinderShapes.Pill,
                level = DepthLevel.LEVEL_1,
                baseColor = containerColor,
                pressProgress = pressProgress
            )
        }
        PillButtonVariant.ACCENT -> {
            containerColor = tokens.accentStart
            contentColor = Color.White
            surfaceMod = Modifier.raised(
                shape = ClipFinderShapes.Pill,
                level = DepthLevel.LEVEL_3,
                baseColor = tokens.accentStart,
                accentStart = tokens.accentStart,
                accentEnd = tokens.accentEnd,
                pressProgress = pressProgress
            )
        }
        PillButtonVariant.TONAL_INDIGO -> {
            containerColor = tokens.accentSoft
            contentColor = tokens.indigoText
            surfaceMod = Modifier
                .clip(ClipFinderShapes.Pill)
                .background(containerColor)
        }
        PillButtonVariant.SECONDARY -> {
            containerColor = tokens.surface3
            contentColor = tokens.textPrimary
            surfaceMod = Modifier.raised(
                shape = ClipFinderShapes.Pill,
                level = DepthLevel.LEVEL_1,
                baseColor = containerColor,
                pressProgress = pressProgress
            )
        }
        PillButtonVariant.DESTRUCTIVE -> {
            containerColor = tokens.errorContainer
            contentColor = tokens.errorText
            surfaceMod = Modifier
                .clip(ClipFinderShapes.Pill)
                .background(containerColor)
        }
    }

    val touchModifier = if (size == PillButtonSize.COMPACT) {
        Modifier.minimumInteractiveComponentSize()
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(touchModifier)
            .pressBounce(interactionSource = interactionSource, enabled = enabled)
            .heightIn(min = minVisualHeight)
            .then(surfaceMod)
            .clip(ClipFinderShapes.Pill)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(color = contentColor),
                enabled = enabled,
                role = Role.Button,
                onClick = handleClick
            )
            .alpha(if (enabled) 1f else 0.42f)
            .padding(horizontal = horizontalPad, vertical = if (size == PillButtonSize.STANDARD) 12.dp else 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(if (size == PillButtonSize.STANDARD) 18.dp else 16.dp)
                )
                Spacer(modifier = Modifier.width(if (size == PillButtonSize.STANDARD) 8.dp else 6.dp))
            }
            Text(
                text = text,
                style = if (size == PillButtonSize.STANDARD) ButtonTextStyle else ChipTextStyle,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Preview(name = "PillButton Light", showBackground = true, backgroundColor = 0xFFE6E9F4)
@Composable
private fun PillButtonLightPreview() {
    ClipFinderTheme(darkTheme = false, effectsLevel = EffectsLevel.RICH) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PillButton(
                text = "Create clip",
                onClick = {},
                variant = PillButtonVariant.PRIMARY,
                leadingIcon = Icons.Rounded.ContentCut,
                modifier = Modifier.fillMaxWidth()
            )
            PillButton(
                text = "Analyze VOD",
                onClick = {},
                variant = PillButtonVariant.ACCENT,
                leadingIcon = Icons.Rounded.AutoAwesome,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton(
                    text = "Clip",
                    onClick = {},
                    variant = PillButtonVariant.TONAL_INDIGO,
                    size = PillButtonSize.COMPACT,
                    leadingIcon = Icons.Rounded.ContentCut
                )
                PillButton(
                    text = "Refresh",
                    onClick = {},
                    variant = PillButtonVariant.SECONDARY,
                    size = PillButtonSize.COMPACT,
                    leadingIcon = Icons.Rounded.Refresh
                )
                PillButton(
                    text = "Remove",
                    onClick = {},
                    variant = PillButtonVariant.DESTRUCTIVE,
                    size = PillButtonSize.COMPACT,
                    leadingIcon = Icons.Rounded.DeleteOutline
                )
            }
        }
    }
}

@Preview(name = "PillButton Dark", showBackground = true, backgroundColor = 0xFF090B12)
@Composable
private fun PillButtonDarkPreview() {
    ClipFinderTheme(darkTheme = true, effectsLevel = EffectsLevel.RICH) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PillButton(
                text = "Create clip",
                onClick = {},
                variant = PillButtonVariant.PRIMARY,
                leadingIcon = Icons.Rounded.ContentCut,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton(
                    text = "Clip",
                    onClick = {},
                    variant = PillButtonVariant.TONAL_INDIGO,
                    size = PillButtonSize.COMPACT,
                    leadingIcon = Icons.Rounded.ContentCut
                )
                PillButton(
                    text = "Refresh",
                    onClick = {},
                    variant = PillButtonVariant.SECONDARY,
                    size = PillButtonSize.COMPACT,
                    leadingIcon = Icons.Rounded.Refresh
                )
                PillButton(
                    text = "Remove",
                    onClick = {},
                    variant = PillButtonVariant.DESTRUCTIVE,
                    size = PillButtonSize.COMPACT,
                    leadingIcon = Icons.Rounded.DeleteOutline
                )
            }
        }
    }
}

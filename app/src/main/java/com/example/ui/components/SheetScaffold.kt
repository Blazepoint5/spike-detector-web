@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.EffectsLevel
import com.example.ui.theme.ClipFinderShapes
import com.example.ui.theme.ClipFinderTheme
import com.example.ui.theme.DepthLevel
import com.example.ui.theme.LocalClipFinderTokens
import com.example.ui.theme.raised

/**
 * Unified modal bottom sheet shell:
 * 32dp top radius, centered 40x4dp handle, 50% black scrim, sheet/surface3 container,
 * level-1 row helpers, and a full-width 56dp high-contrast primary action PillButton.
 */
@Composable
fun SheetScaffold(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    primaryActionLabel: String? = null,
    primaryActionEnabled: Boolean = true,
    onPrimaryAction: (() -> Unit)? = null,
    primaryActionTestTag: String? = null,
    scrollable: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    val tokens = LocalClipFinderTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = ClipFinderShapes.SheetTop,
        containerColor = tokens.sheet,
        contentColor = tokens.textPrimary,
        scrimColor = Color.Black.copy(alpha = 0.50f),
        dragHandle = {
            SheetHandle()
        },
        modifier = modifier
    ) {
        SheetScaffoldBody(
            title = title,
            subtitle = subtitle,
            primaryActionLabel = primaryActionLabel,
            primaryActionEnabled = primaryActionEnabled,
            onPrimaryAction = onPrimaryAction,
            primaryActionTestTag = primaryActionTestTag,
            scrollable = scrollable,
            content = content
        )
    }
}

@Composable
fun SheetHandle(modifier: Modifier = Modifier) {
    val tokens = LocalClipFinderTokens.current
    val handleColor = if (tokens.isDark) {
        Color.White.copy(alpha = 0.24f)
    } else {
        Color.Black.copy(alpha = 0.16f)
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(40.dp)
                .height(4.dp)
                .clip(CircleShape)
                .background(handleColor)
        )
    }
}

@Composable
internal fun SheetScaffoldBody(
    title: String,
    subtitle: String? = null,
    primaryActionLabel: String? = null,
    primaryActionEnabled: Boolean = true,
    onPrimaryAction: (() -> Unit)? = null,
    primaryActionTestTag: String? = null,
    scrollable: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    val tokens = LocalClipFinderTokens.current
    val scrollModifier = if (scrollable) {
        Modifier.verticalScroll(rememberScrollState())
    } else {
        Modifier
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .then(scrollModifier)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = tokens.textPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(modifier = Modifier.height(2.dp))

        content()

        if (!primaryActionLabel.isNullOrBlank() && onPrimaryAction != null) {
            Spacer(modifier = Modifier.height(4.dp))
            PillButton(
                text = primaryActionLabel,
                onClick = onPrimaryAction,
                enabled = primaryActionEnabled,
                variant = PillButtonVariant.PRIMARY,
                size = PillButtonSize.STANDARD,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (primaryActionTestTag != null) {
                            Modifier.testTag(primaryActionTestTag)
                        } else {
                            Modifier
                        }
                    )
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
fun SheetRowCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val tokens = LocalClipFinderTokens.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .raised(
                shape = RoundedCornerShape(20.dp),
                level = DepthLevel.LEVEL_1,
                baseColor = tokens.surface3
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content
    )
}

@Preview(name = "SheetScaffold Light", showBackground = true, backgroundColor = 0xFFDADCE2)
@Composable
private fun SheetScaffoldLightPreview() {
    ClipFinderTheme(darkTheme = false, effectsLevel = EffectsLevel.RICH) {
        val tokens = LocalClipFinderTokens.current
        var tri by remember { mutableStateOf(TriStateValue.ON) }
        Column(
            modifier = Modifier
                .padding(top = 24.dp)
                .raised(
                    shape = ClipFinderShapes.SheetTop,
                    level = DepthLevel.LEVEL_2,
                    baseColor = tokens.sheet
                )
        ) {
            SheetHandle()
            SheetScaffoldBody(
                title = "Batch Clip Queue",
                subtitle = "Adjust aspect ratio, quality, and trim padding before queuing.",
                primaryActionLabel = "Done",
                onPrimaryAction = {},
                scrollable = false
            ) {
                SheetRowCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            GlossBadge(icon = Icons.Rounded.Movie, color = tokens.accentStart)
                            Text(
                                text = "Fast landscape",
                                style = MaterialTheme.typography.titleSmall,
                                color = tokens.textPrimary
                            )
                        }
                        TriStateToggle(value = tri, onValueChange = { tri = it })
                    }
                }
                SheetRowCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        GlossBadge(icon = Icons.Rounded.HighQuality, color = tokens.success)
                        Text(
                            text = "1080p60 Source (~42 MB)",
                            style = MaterialTheme.typography.titleSmall,
                            color = tokens.textPrimary
                        )
                    }
                }
            }
        }
    }
}

@Preview(name = "SheetScaffold Dark", showBackground = true, backgroundColor = 0xFF090B10)
@Composable
private fun SheetScaffoldDarkPreview() {
    ClipFinderTheme(darkTheme = true, effectsLevel = EffectsLevel.RICH) {
        val tokens = LocalClipFinderTokens.current
        var tri by remember { mutableStateOf(TriStateValue.ON) }
        Column(
            modifier = Modifier
                .padding(top = 24.dp)
                .raised(
                    shape = ClipFinderShapes.SheetTop,
                    level = DepthLevel.LEVEL_2,
                    baseColor = tokens.sheet
                )
        ) {
            SheetHandle()
            SheetScaffoldBody(
                title = "Batch Clip Queue",
                subtitle = "Adjust aspect ratio, quality, and trim padding before queuing.",
                primaryActionLabel = "Done",
                onPrimaryAction = {},
                scrollable = false
            ) {
                SheetRowCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            GlossBadge(icon = Icons.Rounded.Movie, color = tokens.accentStart)
                            Text(
                                text = "Fast landscape",
                                style = MaterialTheme.typography.titleSmall,
                                color = tokens.textPrimary
                            )
                        }
                        TriStateToggle(value = tri, onValueChange = { tri = it })
                    }
                }
            }
        }
    }
}

package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FilterAlt
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.Forward5
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.Replay5
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.EffectsLevel
import com.example.R
import com.example.TuneParams
import com.example.ui.components.PillButton
import com.example.ui.components.PillButtonSize
import com.example.ui.components.PillButtonVariant
import com.example.ui.components.RecessedSwitch
import com.example.ui.components.SectionEyebrow
import com.example.ui.components.SegmentedOption
import com.example.ui.components.SegmentedToggle
import com.example.ui.components.SettingGroupCard
import com.example.ui.components.SettingGroupDivider
import com.example.ui.components.SettingRow
import com.example.ui.theme.ChipTextStyle
import com.example.ui.theme.ClipFinderShapes
import com.example.ui.theme.ClipFinderTheme
import com.example.ui.theme.DepthLevel
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LocalClipFinderTokens
import com.example.ui.theme.appCanvasBackground
import com.example.ui.theme.glassSurface
import com.example.ui.theme.pressBounce
import com.example.ui.theme.raised
import com.example.ui.theme.recessed
import com.example.ui.theme.rememberPressHapticTrigger
import com.example.ui.theme.rememberPressProgress
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

private val HISTORY_LIMIT_OPTIONS = listOf(5, 10, 20, 50)

@Composable
fun SettingsScreen(
    isDarkTheme: Boolean,
    currentParams: TuneParams,
    currentSuggestedBucket: Int?,
    currentHistoryLimit: Int,
    currentFastLandscapeExport: Boolean,
    currentEffectsLevel: EffectsLevel,
    onToggleTheme: () -> Unit,
    onSelectEffectsLevel: (EffectsLevel) -> Unit,
    onBack: () -> Unit,
    onApply: (
        top: String,
        bucket: String,
        autoBucket: Boolean,
        gap: String,
        maxGap: String,
        before: String,
        after: String,
        smartFilter: Boolean,
        historyLimit: Int,
        fastLandscapeExport: Boolean,
        clampToTimeframe: Boolean,
        fetchOnlyTimeframe: Boolean
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalClipFinderTokens.current
    val settingsHazeState = rememberHazeState()

    var smartFilter by remember(currentParams) { mutableStateOf(currentParams.smartFilter) }
    var top by remember(currentParams) { mutableStateOf(currentParams.top.toString()) }
    var bucket by remember(currentParams) { mutableStateOf(currentParams.bucket.toString()) }
    var autoBucket by remember(currentParams) { mutableStateOf(currentParams.autoBucket) }
    var gap by remember(currentParams) { mutableStateOf(currentParams.gap.toString()) }
    var maxGap by remember(currentParams) { mutableStateOf(currentParams.maxGap.toString()) }
    var before by remember(currentParams) { mutableStateOf(currentParams.before.toString()) }
    var after by remember(currentParams) { mutableStateOf(currentParams.after.toString()) }
    var clampToTimeframe by remember(currentParams) { mutableStateOf(currentParams.clampToTimeframe) }
    var fetchOnlyTimeframe by remember(currentParams) { mutableStateOf(currentParams.fetchOnlyTimeframe) }
    var historyLimit by remember(currentHistoryLimit) { mutableIntStateOf(currentHistoryLimit) }
    var fastLandscapeExport by remember(currentFastLandscapeExport) { mutableStateOf(currentFastLandscapeExport) }

    val hasPendingApplyChanges = smartFilter != currentParams.smartFilter ||
        top.toIntOrNull() != currentParams.top ||
        autoBucket != currentParams.autoBucket ||
        (!autoBucket && bucket.toIntOrNull() != currentParams.bucket) ||
        gap.toIntOrNull() != currentParams.gap ||
        maxGap.toIntOrNull() != currentParams.maxGap ||
        before.toIntOrNull() != currentParams.before ||
        after.toIntOrNull() != currentParams.after ||
        clampToTimeframe != currentParams.clampToTimeframe ||
        fetchOnlyTimeframe != currentParams.fetchOnlyTimeframe ||
        historyLimit != currentHistoryLimit ||
        fastLandscapeExport != currentFastLandscapeExport

    val applyAction = {
        onApply(
            top,
            bucket,
            autoBucket,
            gap,
            maxGap,
            before,
            after,
            smartFilter,
            historyLimit,
            fastLandscapeExport,
            clampToTimeframe,
            fetchOnlyTimeframe
        )
    }

    val topContentPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 80.dp
    val bottomContentPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 28.dp

    Box(
        modifier = modifier
            .fillMaxSize()
            .appCanvasBackground(includeAmbientWash = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = settingsHazeState)
                .verticalScroll(rememberScrollState())
                .padding(
                    start = 20.dp,
                    end = 20.dp,
                    top = topContentPadding,
                    bottom = bottomContentPadding
                ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_apply_helper),
                style = MaterialTheme.typography.labelLarge,
                color = tokens.textSecondary,
                modifier = Modifier.padding(horizontal = 4.dp)
            )

            // Appearance & Visual Effects (indigo badges)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionEyebrow(text = stringResource(R.string.tune_section_visual_effects))

                SettingGroupCard {
                    SettingRow(
                        title = stringResource(R.string.settings_theme_title),
                        subtitle = stringResource(R.string.settings_theme_subtitle),
                        subtitleMaxLines = 3,
                        icon = if (isDarkTheme) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                        badgeColor = tokens.badgeIndigo,
                        onClick = onToggleTheme,
                        trailing = {
                            RecessedSwitch(
                                checked = isDarkTheme,
                                onCheckedChange = { onToggleTheme() },
                                modifier = Modifier.testTag("settings_theme_switch")
                            )
                        }
                    )

                    SettingGroupDivider()

                    SettingRow(
                        title = stringResource(R.string.tune_label_effects_level),
                        subtitle = stringResource(R.string.tune_desc_effects_level),
                        subtitleMaxLines = 3,
                        icon = Icons.Rounded.AutoAwesome,
                        badgeColor = tokens.badgeIndigo
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
                    ) {
                        SegmentedToggle(
                            options = listOf(
                                SegmentedOption(
                                    value = EffectsLevel.RICH,
                                    label = stringResource(R.string.effects_level_rich),
                                    testTag = "effects_level_rich"
                                ),
                                SegmentedOption(
                                    value = EffectsLevel.BALANCED,
                                    label = stringResource(R.string.effects_level_balanced),
                                    testTag = "effects_level_balanced"
                                ),
                                SegmentedOption(
                                    value = EffectsLevel.LITE,
                                    label = stringResource(R.string.effects_level_lite),
                                    testTag = "effects_level_lite"
                                )
                            ),
                            selected = currentEffectsLevel,
                            onSelect = onSelectEffectsLevel
                        )
                    }
                }
            }

            // Spike Detection Settings (coral for spike detection, amber for timing)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionEyebrow(text = stringResource(R.string.tune_section_detection))

                Text(
                    text = stringResource(R.string.tune_sheet_subtitle),
                    style = MaterialTheme.typography.labelLarge,
                    color = tokens.textSecondary,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )

                SettingGroupCard {
                    SettingRow(
                        title = stringResource(R.string.tune_label_smart_filter),
                        subtitle = stringResource(R.string.tune_desc_smart_filter),
                        subtitleMaxLines = 3,
                        icon = Icons.Rounded.FilterAlt,
                        badgeColor = tokens.badgeCoral,
                        onClick = { smartFilter = !smartFilter },
                        trailing = {
                            RecessedSwitch(
                                checked = smartFilter,
                                onCheckedChange = { smartFilter = it },
                                modifier = Modifier.testTag("tune_switch_smart_filter")
                            )
                        }
                    )

                    SettingGroupDivider()

                    SettingNumericRow(
                        title = stringResource(R.string.tune_label_top),
                        subtitle = stringResource(R.string.tune_desc_top),
                        icon = Icons.Rounded.FormatListNumbered,
                        badgeColor = tokens.badgeCoral,
                        value = top,
                        onValueChange = { top = it.filter(Char::isDigit) },
                        testTag = "tune_input_top"
                    )

                    SettingGroupDivider()

                    WindowSizeSettingBlock(
                        value = bucket,
                        autoBucket = autoBucket,
                        suggestedBucket = currentSuggestedBucket,
                        onValueChange = { bucket = it.filter(Char::isDigit) },
                        onAutoChanged = { autoBucket = it }
                    )

                    SettingGroupDivider()

                    SettingNumericRow(
                        title = stringResource(R.string.tune_label_gap),
                        subtitle = stringResource(R.string.tune_desc_gap),
                        icon = Icons.Rounded.UnfoldMore,
                        badgeColor = tokens.badgeAmber,
                        value = gap,
                        onValueChange = { gap = it.filter(Char::isDigit) },
                        testTag = "tune_input_gap"
                    )

                    SettingGroupDivider()

                    SettingNumericRow(
                        title = stringResource(R.string.tune_label_max_gap),
                        subtitle = stringResource(R.string.tune_desc_max_gap),
                        icon = Icons.Rounded.LinearScale,
                        badgeColor = tokens.badgeAmber,
                        value = maxGap,
                        onValueChange = { maxGap = it.filter(Char::isDigit) },
                        testTag = "tune_input_max_gap"
                    )

                    SettingGroupDivider()

                    SettingNumericRow(
                        title = stringResource(R.string.tune_label_before),
                        subtitle = stringResource(R.string.tune_desc_before),
                        icon = Icons.Rounded.Replay5,
                        badgeColor = tokens.badgeAmber,
                        value = before,
                        onValueChange = { before = it.filter(Char::isDigit) },
                        testTag = "tune_input_before"
                    )

                    SettingGroupDivider()

                    SettingNumericRow(
                        title = stringResource(R.string.tune_label_after),
                        subtitle = stringResource(R.string.tune_desc_after),
                        icon = Icons.Rounded.Forward5,
                        badgeColor = tokens.badgeAmber,
                        value = after,
                        onValueChange = { after = it.filter(Char::isDigit) },
                        testTag = "tune_input_after",
                        imeAction = ImeAction.Done
                    )

                    SettingGroupDivider()

                    SettingRow(
                        title = stringResource(R.string.timeframe_clamp_title),
                        subtitle = stringResource(R.string.timeframe_clamp_desc),
                        subtitleMaxLines = 3,
                        icon = Icons.Rounded.Tune,
                        badgeColor = tokens.badgeIndigo,
                        onClick = { clampToTimeframe = !clampToTimeframe },
                        trailing = {
                            RecessedSwitch(
                                checked = clampToTimeframe,
                                onCheckedChange = { clampToTimeframe = it },
                                modifier = Modifier.testTag("tune_switch_clamp_timeframe")
                            )
                        }
                    )

                    SettingGroupDivider()

                    SettingRow(
                        title = stringResource(R.string.timeframe_fetch_only_title),
                        subtitle = stringResource(R.string.timeframe_fetch_only_desc),
                        subtitleMaxLines = 3,
                        icon = Icons.Rounded.Schedule,
                        badgeColor = tokens.badgeIndigo,
                        onClick = { fetchOnlyTimeframe = !fetchOnlyTimeframe },
                        trailing = {
                            RecessedSwitch(
                                checked = fetchOnlyTimeframe,
                                onCheckedChange = { fetchOnlyTimeframe = it },
                                modifier = Modifier.testTag("tune_switch_fetch_only_timeframe")
                            )
                        }
                    )
                }
            }

            // History Limit (indigo badge)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionEyebrow(text = stringResource(R.string.tune_section_history))

                SettingGroupCard {
                    SettingRow(
                        title = stringResource(R.string.tune_label_history_limit),
                        subtitle = stringResource(R.string.tune_history_limit_desc),
                        icon = Icons.Rounded.History,
                        badgeColor = tokens.badgeIndigo
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HISTORY_LIMIT_OPTIONS.forEach { opt ->
                            val selected = historyLimit == opt
                            val bg by animateColorAsState(
                                targetValue = if (selected) tokens.accentSoft else tokens.surface3,
                                label = "settings_history_limit_bg"
                            )
                            val fg by animateColorAsState(
                                targetValue = if (selected) tokens.indigoText else tokens.textPrimary,
                                label = "settings_history_limit_fg"
                            )
                            val interaction = remember { MutableInteractionSource() }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .pressBounce(interactionSource = interaction)
                                    .then(
                                        if (selected) {
                                            Modifier
                                                .clip(CircleShape)
                                                .background(bg)
                                                .border(
                                                    BorderStroke(1.dp, tokens.accentEnd.copy(alpha = 0.55f)),
                                                    CircleShape
                                                )
                                        } else {
                                            Modifier.recessed(
                                                shape = CircleShape,
                                                baseColor = tokens.surface3
                                            )
                                        }
                                    )
                                    .clip(CircleShape)
                                    .clickable(
                                        interactionSource = interaction,
                                        indication = androidx.compose.material3.ripple(color = tokens.accentEnd),
                                        role = Role.RadioButton
                                    ) { historyLimit = opt }
                                    .testTag("history_limit_$opt"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = opt.toString(),
                                    style = ChipTextStyle.copy(
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                    ),
                                    color = fg
                                )
                            }
                        }
                    }
                }
            }

            // Export Options (green badge)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionEyebrow(text = stringResource(R.string.tune_section_export))

                SettingGroupCard {
                    SettingRow(
                        title = stringResource(R.string.tune_label_fast_landscape),
                        subtitle = stringResource(R.string.tune_desc_fast_landscape),
                        subtitleMaxLines = 5,
                        icon = Icons.Rounded.FlashOn,
                        badgeColor = tokens.badgeGreen,
                        onClick = { fastLandscapeExport = !fastLandscapeExport },
                        trailing = {
                            RecessedSwitch(
                                checked = fastLandscapeExport,
                                onCheckedChange = { fastLandscapeExport = it },
                                modifier = Modifier.testTag("tune_switch_fast_landscape_export")
                            )
                        }
                    )
                }
            }

            // About Section (indigo badges + version footer)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionEyebrow(text = stringResource(R.string.tune_section_about))

                SettingGroupCard {
                    SettingRow(
                        title = stringResource(R.string.settings_about_app_title),
                        subtitle = stringResource(R.string.settings_about_app_body),
                        subtitleMaxLines = 4,
                        icon = Icons.Rounded.Info,
                        badgeColor = tokens.badgeIndigo
                    )

                    SettingGroupDivider()

                    SettingRow(
                        title = stringResource(R.string.tune_about_fast_landscape_title),
                        subtitle = stringResource(R.string.tune_about_fast_landscape),
                        subtitleMaxLines = 6,
                        icon = Icons.Rounded.Tune,
                        badgeColor = tokens.badgeIndigo
                    )

                    SettingGroupDivider()

                    Text(
                        text = stringResource(R.string.tune_about_version_fmt, BuildConfig.VERSION_NAME),
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.textSecondary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 68.dp, end = 16.dp, top = 10.dp, bottom = 14.dp)
                    )
                }
            }
        }

        SettingsTopBar(
            hazeState = settingsHazeState,
            hasPendingChanges = hasPendingApplyChanges,
            onBack = onBack,
            onApply = applyAction,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }
}

@Composable
private fun SettingsTopBar(
    hazeState: HazeState,
    hasPendingChanges: Boolean,
    onBack: () -> Unit,
    onApply: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalClipFinderTokens.current
    val backInteraction = remember { MutableInteractionSource() }
    val backPressProgress by rememberPressProgress(backInteraction)
    val handleBack = rememberPressHapticTrigger(onBack)
    val cdBack = stringResource(R.string.cd_navigate_back)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .glassSurface(
                shape = RectangleShape,
                hazeState = hazeState,
                level = DepthLevel.LEVEL_1
            )
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .pressBounce(interactionSource = backInteraction)
                .raised(
                    shape = CircleShape,
                    level = DepthLevel.LEVEL_1,
                    baseColor = tokens.surface2,
                    pressProgress = backPressProgress
                )
                .clip(CircleShape)
                .clickable(
                    interactionSource = backInteraction,
                    indication = androidx.compose.material3.ripple(color = tokens.accentEnd),
                    role = Role.Button,
                    onClick = handleBack
                )
                .testTag("settings_back_button")
                .semantics { contentDescription = cdBack },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = null,
                tint = tokens.textPrimary,
                modifier = Modifier.size(22.dp)
            )
        }

        Text(
            text = stringResource(R.string.tune_sheet_title),
            style = MaterialTheme.typography.displaySmall,
            color = tokens.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .testTag("tune_sheet_title")
        )

        PillButton(
            text = stringResource(R.string.btn_apply),
            onClick = onApply,
            variant = PillButtonVariant.PRIMARY,
            size = PillButtonSize.COMPACT,
            enabled = hasPendingChanges,
            modifier = Modifier.testTag("tune_apply_button")
        )
    }
}

@Composable
private fun RecessedNumericField(
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean = true,
    imeAction: ImeAction = ImeAction.Next,
    testTag: String
) {
    val tokens = LocalClipFinderTokens.current
    val textColor = if (enabled) tokens.textPrimary else tokens.textSecondary
    Box(
        modifier = Modifier
            .width(88.dp)
            .height(44.dp)
            .recessed(
                shape = ClipFinderShapes.Input,
                baseColor = tokens.surface3
            )
            .alpha(if (enabled) 1f else 0.72f)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontFeatureSettings = "tnum",
                textAlign = TextAlign.Center,
                color = textColor
            ),
            cursorBrush = SolidColor(tokens.accentEnd),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = imeAction
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
        )
    }
}

@Composable
private fun SettingNumericRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    badgeColor: Color,
    value: String,
    onValueChange: (String) -> Unit,
    testTag: String,
    imeAction: ImeAction = ImeAction.Next
) {
    SettingRow(
        title = title,
        subtitle = subtitle,
        subtitleMaxLines = 3,
        icon = icon,
        badgeColor = badgeColor,
        trailing = {
            RecessedNumericField(
                value = value,
                onValueChange = onValueChange,
                imeAction = imeAction,
                testTag = testTag
            )
        }
    )
}

@Composable
private fun WindowSizeSettingBlock(
    value: String,
    autoBucket: Boolean,
    suggestedBucket: Int?,
    onValueChange: (String) -> Unit,
    onAutoChanged: (Boolean) -> Unit
) {
    val tokens = LocalClipFinderTokens.current
    Column(modifier = Modifier.fillMaxWidth()) {
        SettingRow(
            title = stringResource(R.string.tune_label_bucket),
            subtitle = stringResource(R.string.tune_desc_bucket),
            subtitleExtra = {
                AnimatedVisibility(visible = autoBucket) {
                    Text(
                        text = if (suggestedBucket != null) {
                            stringResource(R.string.tune_auto_bucket_value_fmt, suggestedBucket)
                        } else {
                            stringResource(R.string.tune_auto_bucket_pending)
                        },
                        style = ChipTextStyle,
                        color = tokens.indigoText,
                        modifier = Modifier
                            .padding(top = 3.dp)
                            .testTag("tune_auto_bucket_readout")
                    )
                }
            },
            subtitleMaxLines = 3,
            icon = Icons.Rounded.Schedule,
            badgeColor = tokens.badgeAmber,
            onClick = { onAutoChanged(!autoBucket) },
            trailing = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.tune_label_auto_bucket),
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.textSecondary
                    )
                    RecessedSwitch(
                        checked = autoBucket,
                        onCheckedChange = onAutoChanged,
                        modifier = Modifier.testTag("tune_switch_auto_bucket")
                    )
                }
            }
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 68.dp, end = 16.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End
        ) {
            RecessedNumericField(
                value = if (autoBucket && suggestedBucket != null) suggestedBucket.toString() else value,
                onValueChange = onValueChange,
                enabled = !autoBucket,
                imeAction = ImeAction.Next,
                testTag = "tune_input_bucket"
            )
        }
    }
}

@Preview(name = "SettingsScreen Light", showBackground = true, backgroundColor = 0xFFE6E9F4)
@Composable
private fun SettingsScreenLightPreview() {
    ClipFinderTheme(darkTheme = false, effectsLevel = EffectsLevel.RICH) {
        SettingsScreen(
            isDarkTheme = false,
            currentParams = TuneParams(),
            currentSuggestedBucket = 10,
            currentHistoryLimit = 10,
            currentFastLandscapeExport = true,
            currentEffectsLevel = EffectsLevel.RICH,
            onToggleTheme = {},
            onSelectEffectsLevel = {},
            onBack = {},
            onApply = { _, _, _, _, _, _, _, _, _, _, _, _ -> }
        )
    }
}

@Preview(name = "SettingsScreen Dark", showBackground = true, backgroundColor = 0xFF090B12)
@Composable
private fun SettingsScreenDarkPreview() {
    ClipFinderTheme(darkTheme = true, effectsLevel = EffectsLevel.RICH) {
        SettingsScreen(
            isDarkTheme = true,
            currentParams = TuneParams(autoBucket = false, bucket = 15),
            currentSuggestedBucket = null,
            currentHistoryLimit = 20,
            currentFastLandscapeExport = false,
            currentEffectsLevel = EffectsLevel.BALANCED,
            onToggleTheme = {},
            onSelectEffectsLevel = {},
            onBack = {},
            onApply = { _, _, _, _, _, _, _, _, _, _, _, _ -> }
        )
    }
}

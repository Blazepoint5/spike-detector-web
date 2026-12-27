package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.AppTab
import com.example.EffectsLevel
import com.example.R
import com.example.ui.theme.ChipTextStyle
import com.example.ui.theme.ClipFinderShapes
import com.example.ui.theme.ClipFinderTheme
import com.example.ui.theme.DepthLevel
import com.example.ui.theme.LocalClipFinderTokens
import com.example.ui.theme.LocalEffects
import com.example.ui.theme.MotionTokens
import com.example.ui.theme.glassSurface
import com.example.ui.theme.pressBounce
import com.example.ui.theme.raised
import com.example.ui.theme.rememberIdleBreathingGlowAlpha
import com.example.ui.theme.rememberOneShotSheenProgress
import com.example.ui.theme.rememberPressProgress
import dev.chrisbanes.haze.HazeState
import kotlin.math.roundToInt

/**
 * 64dp floating frosted glass pill navigation paired beside a 64dp level-3 primary action circle button.
 * Selected tab renders an accentSoft pill with filled 24dp icon + label; unselected tabs render outlined 24dp icons.
 */
@Composable
fun FloatingNavBar(
    activeTab: AppTab,
    onSelectTab: (AppTab) -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    hasActiveQueueJobs: Boolean = false,
    activeQueueProgress: Float? = null,
    clipsBadgeCount: Int = 0,
    showPrimaryActionButton: Boolean = activeTab == AppTab.CHAT,
    primaryActionIcon: ImageVector = Icons.Rounded.FileOpen,
    primaryActionContentDescription: String = stringResource(R.string.cd_import_json),
    onPrimaryActionClick: (() -> Unit)? = null,
    isVisible: Boolean = true,
    isIdleAndResumed: Boolean = true
) {
    val tokens = LocalClipFinderTokens.current
    val effects = LocalEffects.current
    val haptics = LocalHapticFeedback.current

    val hideOffsetProgress by animateFloatAsState(
        targetValue = if (isVisible) 0f else 1f,
        animationSpec = if (effects.isLite || effects.reduceMotion) {
            snap()
        } else {
            MotionTokens.NavSlideSpringFloat
        },
        label = "floating_nav_scroll_hide"
    )
    val breathingAlpha = rememberIdleBreathingGlowAlpha(
        isActive = showPrimaryActionButton && onPrimaryActionClick != null && isVisible && isIdleAndResumed
    )
    val selectionSheen = rememberOneShotSheenProgress(
        triggerKey = activeTab,
        durationMs = MotionTokens.OneShotSelectionSheenMs,
        initialDelayMs = 0L
    )

    Row(
        modifier = modifier.graphicsLayer {
            val slidePx = 112.dp.toPx()
            translationY = hideOffsetProgress * slidePx
            alpha = 1f - (hideOffsetProgress * 0.65f)
        },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .width(268.dp)
                .height(64.dp)
                .glassSurface(
                    shape = ClipFinderShapes.Pill,
                    hazeState = hazeState,
                    level = DepthLevel.LEVEL_2
                )
                .padding(6.dp)
        ) {
            val totalPx = constraints.maxWidth.toFloat()
            val selectedRatio = 1.48f
            val unselectedRatio = 0.76f
            val weightSum = selectedRatio + unselectedRatio * 2f

            val targetOffsetFraction = when (activeTab) {
                AppTab.CHAT -> 0f
                AppTab.VIDEO -> unselectedRatio / weightSum
                AppTab.CLIPS -> (unselectedRatio * 2f) / weightSum
            }
            val animatedOffsetFraction by animateFloatAsState(
                targetValue = targetOffsetFraction,
                animationSpec = if (effects.isLite || effects.reduceMotion) {
                    snap()
                } else {
                    MotionTokens.NavSlideSpringFloat
                },
                label = "nav_pill_slide"
            )
            val selectedWidthDp = maxWidth * (selectedRatio / weightSum)
            val sheenCol = Color.White.copy(alpha = if (tokens.isDark) 0.16f else 0.40f)

            // Sliding accentSoft active pill with Rich-only 400ms selection sheen
            Box(
                modifier = Modifier
                    .offset { IntOffset((animatedOffsetFraction * totalPx).roundToInt(), 0) }
                    .width(selectedWidthDp)
                    .fillMaxHeight()
                    .clip(ClipFinderShapes.Pill)
                    .background(tokens.accentSoft)
                    .drawWithContent {
                        drawContent()
                        val p = selectionSheen.value
                        if (effects.isRich && !effects.reduceMotion && p > 0.01f && p < 0.99f) {
                            val bandW = size.width * 0.45f
                            val startX = -bandW + (size.width + bandW * 2f) * p
                            drawRect(
                                brush = Brush.linearGradient(
                                    colors = listOf(Color.Transparent, sheenCol, Color.Transparent),
                                    start = Offset(startX, 0f),
                                    end = Offset(startX + bandW, size.height)
                                )
                            )
                        }
                    }
            )

            Row(modifier = Modifier.fillMaxSize()) {
                NavDestinationItem(
                    tab = AppTab.CHAT,
                    label = stringResource(R.string.tab_chat),
                    selectedIcon = Icons.Rounded.Forum,
                    unselectedIcon = Icons.Outlined.Forum,
                    selected = activeTab == AppTab.CHAT,
                    selectedWeight = selectedRatio,
                    unselectedWeight = unselectedRatio,
                    testTag = "nav_tab_chat",
                    onClick = {
                        if (activeTab != AppTab.CHAT) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectTab(AppTab.CHAT)
                        }
                    }
                )
                NavDestinationItem(
                    tab = AppTab.VIDEO,
                    label = stringResource(R.string.tab_video),
                    selectedIcon = Icons.Rounded.SmartDisplay,
                    unselectedIcon = Icons.Outlined.SmartDisplay,
                    selected = activeTab == AppTab.VIDEO,
                    selectedWeight = selectedRatio,
                    unselectedWeight = unselectedRatio,
                    testTag = "nav_tab_video",
                    onClick = {
                        if (activeTab != AppTab.VIDEO) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectTab(AppTab.VIDEO)
                        }
                    }
                )
                NavClipsDestinationItem(
                    label = stringResource(R.string.tab_clips),
                    selectedIcon = Icons.Rounded.VideoLibrary,
                    unselectedIcon = Icons.Outlined.VideoLibrary,
                    selected = activeTab == AppTab.CLIPS,
                    selectedWeight = selectedRatio,
                    unselectedWeight = unselectedRatio,
                    hasActiveJobs = hasActiveQueueJobs,
                    activeProgress = activeQueueProgress,
                    badgeCount = clipsBadgeCount,
                    testTag = "nav_tab_clips",
                    onClick = {
                        if (activeTab != AppTab.CLIPS) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectTab(AppTab.CLIPS)
                        }
                    }
                )
            }
        }

        AnimatedVisibility(
            visible = showPrimaryActionButton && onPrimaryActionClick != null,
            enter = expandHorizontally() + fadeIn(),
            exit = shrinkHorizontally() + fadeOut()
        ) {
            val actionInteraction = remember { MutableInteractionSource() }
            val actionPressProgress by rememberPressProgress(actionInteraction)
            val haloColor = tokens.accentEnd
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .drawBehind {
                        if (effects.ambientLoopsEnabled) {
                            drawCircle(
                                color = haloColor.copy(alpha = 0.24f * breathingAlpha.value),
                                radius = size.minDimension * 0.58f
                            )
                        }
                    }
                    .pressBounce(interactionSource = actionInteraction)
                    .raised(
                        shape = CircleShape,
                        level = DepthLevel.LEVEL_3,
                        baseColor = tokens.accentStart,
                        accentStart = tokens.accentStart,
                        accentEnd = tokens.accentEnd,
                        pressProgress = actionPressProgress
                    )
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = actionInteraction,
                        indication = androidx.compose.material3.ripple(color = Color.White),
                        role = Role.Button,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onPrimaryActionClick?.invoke()
                        }
                    )
                    .testTag("bottom_circle_action")
                    .semantics { contentDescription = primaryActionContentDescription },
                contentAlignment = Alignment.Center
            ) {
                if (!effects.isLite) {
                    Icon(
                        imageVector = primaryActionIcon,
                        contentDescription = null,
                        tint = Color.Black.copy(alpha = 0.22f),
                        modifier = Modifier
                            .size(24.dp)
                            .offset(y = 1.dp)
                    )
                }
                Icon(
                    imageVector = primaryActionIcon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.NavDestinationItem(
    tab: AppTab,
    label: String,
    selectedIcon: ImageVector,
    unselectedIcon: ImageVector,
    selected: Boolean,
    selectedWeight: Float,
    unselectedWeight: Float,
    testTag: String,
    onClick: () -> Unit
) {
    val tokens = LocalClipFinderTokens.current
    val effects = LocalEffects.current
    val contentColor by animateColorAsState(
        targetValue = if (selected) tokens.indigoText else tokens.textSecondary,
        label = "nav_item_color_${tab.name}"
    )

    val popScale = remember { Animatable(1f) }
    LaunchedEffect(selected, effects.entranceEnabled) {
        if (selected && effects.entranceEnabled) {
            popScale.snapTo(0.90f)
            popScale.animateTo(1.10f, tween(durationMillis = 120, easing = MotionTokens.EmphasizedEasing))
            popScale.animateTo(1f, MotionTokens.NavSlideSpringFloat)
        } else {
            popScale.snapTo(1f)
        }
    }

    Row(
        modifier = Modifier
            .weight(if (selected) selectedWeight else unselectedWeight)
            .fillMaxHeight()
            .heightIn(min = 48.dp)
            .clip(ClipFinderShapes.Pill)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .testTag(testTag)
            .semantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = if (selected) selectedIcon else unselectedIcon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier
                .size(24.dp)
                .graphicsLayer {
                    val s = popScale.value
                    scaleX = s
                    scaleY = s
                }
        )
        if (selected) {
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = ChipTextStyle,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.NavClipsDestinationItem(
    label: String,
    selectedIcon: ImageVector,
    unselectedIcon: ImageVector,
    selected: Boolean,
    selectedWeight: Float,
    unselectedWeight: Float,
    hasActiveJobs: Boolean,
    activeProgress: Float?,
    badgeCount: Int,
    testTag: String,
    onClick: () -> Unit
) {
    val tokens = LocalClipFinderTokens.current
    val effects = LocalEffects.current
    val contentColor by animateColorAsState(
        targetValue = if (selected) tokens.indigoText else tokens.textSecondary,
        label = "nav_clips_item_color"
    )

    val popScale = remember { Animatable(1f) }
    LaunchedEffect(selected, effects.entranceEnabled) {
        if (selected && effects.entranceEnabled) {
            popScale.snapTo(0.90f)
            popScale.animateTo(1.10f, tween(durationMillis = 120, easing = MotionTokens.EmphasizedEasing))
            popScale.animateTo(1f, MotionTokens.NavSlideSpringFloat)
        } else {
            popScale.snapTo(1f)
        }
    }

    Row(
        modifier = Modifier
            .weight(if (selected) selectedWeight else unselectedWeight)
            .fillMaxHeight()
            .heightIn(min = 48.dp)
            .clip(ClipFinderShapes.Pill)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .testTag(testTag)
            .semantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            if (hasActiveJobs) {
                if (activeProgress != null && activeProgress > 0f) {
                    CircularProgressIndicator(
                        progress = { activeProgress.coerceIn(0f, 1f) },
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = contentColor,
                        trackColor = contentColor.copy(alpha = 0.25f)
                    )
                } else {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = contentColor,
                        trackColor = contentColor.copy(alpha = 0.25f)
                    )
                }
            } else {
                Icon(
                    imageVector = if (selected) selectedIcon else unselectedIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier
                        .size(24.dp)
                        .graphicsLayer {
                            val s = popScale.value
                            scaleX = s
                            scaleY = s
                        }
                )
            }

            if (badgeCount > 0 && !selected) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(tokens.accentStart)
                        .testTag("clips_tab_badge")
                )
            }
        }

        if (selected) {
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = ChipTextStyle,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (badgeCount > 0) {
                Spacer(modifier = Modifier.width(4.dp))
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(tokens.accentSoft)
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                        .testTag("clips_tab_badge")
                ) {
                    Text(
                        text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = contentColor
                    )
                }
            }
        }
    }
}

@Preview(name = "FloatingNavBar Light", showBackground = true, backgroundColor = 0xFFE6E9F4)
@Composable
private fun FloatingNavBarLightPreview() {
    ClipFinderTheme(darkTheme = false, effectsLevel = EffectsLevel.RICH) {
        var tab by remember { mutableStateOf(AppTab.CHAT) }
        Box(modifier = Modifier.padding(20.dp)) {
            FloatingNavBar(
                activeTab = tab,
                onSelectTab = { tab = it },
                clipsBadgeCount = 3,
                onPrimaryActionClick = {}
            )
        }
    }
}

@Preview(name = "FloatingNavBar Dark", showBackground = true, backgroundColor = 0xFF090B12)
@Composable
private fun FloatingNavBarDarkPreview() {
    ClipFinderTheme(darkTheme = true, effectsLevel = EffectsLevel.RICH) {
        var tab by remember { mutableStateOf(AppTab.CLIPS) }
        Box(modifier = Modifier.padding(20.dp)) {
            FloatingNavBar(
                activeTab = tab,
                onSelectTab = { tab = it },
                hasActiveQueueJobs = true,
                activeQueueProgress = 0.65f,
                clipsBadgeCount = 2,
                showPrimaryActionButton = true,
                onPrimaryActionClick = {}
            )
        }
    }
}

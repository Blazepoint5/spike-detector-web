package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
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
import dev.chrisbanes.haze.HazeState

sealed interface StatusPillUiState {
    data object Hidden : StatusPillUiState
    data class Working(
        val text: String,
        val progress: Float? = null,
        val cancellable: Boolean = true
    ) : StatusPillUiState

    data class Success(val text: String) : StatusPillUiState

    data class Error(
        val title: String,
        val details: String? = null
    ) : StatusPillUiState
}

/**
 * Top-center morphing glass status pill (Working -> Success with animated checkmark -> Error expandable).
 */
@Composable
fun StatusPill(
    state: StatusPillUiState,
    onCancel: () -> Unit = {},
    onDismissError: () -> Unit = {},
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null
) {
    val tokens = LocalClipFinderTokens.current
    val effects = LocalEffects.current
    var errorExpanded by remember(state) { mutableStateOf(false) }

    AnimatedVisibility(
        visible = state !is StatusPillUiState.Hidden,
        enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
        exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
        modifier = modifier
    ) {
        val tintColor: Color? = when (state) {
            is StatusPillUiState.Success -> tokens.success.copy(alpha = if (tokens.isDark) 0.24f else 0.16f)
            is StatusPillUiState.Error -> tokens.error.copy(alpha = if (tokens.isDark) 0.24f else 0.16f)
            else -> null
        }
        val pillShape = if (errorExpanded && state is StatusPillUiState.Error) {
            RoundedCornerShape(20.dp)
        } else {
            ClipFinderShapes.Pill
        }

        Column(
            modifier = Modifier
                .animateContentSize(
                    animationSpec = if (effects.isLite || effects.reduceMotion) {
                        tween(0)
                    } else {
                        androidx.compose.animation.core.spring(
                            dampingRatio = 0.8f,
                            stiffness = 400f
                        )
                    }
                )
                .widthIn(min = 148.dp, max = 328.dp)
                .glassSurface(
                    shape = pillShape,
                    hazeState = hazeState,
                    tintColor = tintColor,
                    level = DepthLevel.LEVEL_2
                )
                .testTag("floating_status_pill"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AnimatedContent(
                targetState = state,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "status_pill_state_transition"
            ) { current ->
                when (current) {
                    is StatusPillUiState.Working -> {
                        Row(
                            modifier = Modifier.padding(
                                start = 14.dp,
                                end = if (current.cancellable) 6.dp else 14.dp,
                                top = 8.dp,
                                bottom = 8.dp
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (current.progress != null && current.progress > 0f) {
                                CircularProgressIndicator(
                                    progress = { current.progress.coerceIn(0f, 1f) },
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = tokens.accentStart,
                                    trackColor = tokens.surface3
                                )
                            } else {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = tokens.accentStart,
                                    trackColor = tokens.surface3
                                )
                            }

                            Text(
                                text = current.text,
                                style = MaterialTheme.typography.labelLarge,
                                color = tokens.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )

                            if (current.cancellable) {
                                val cancelCd = stringResource(R.string.cd_cancel_task)
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(tokens.surface3)
                                        .clickable(onClick = onCancel)
                                        .testTag("status_pill_cancel")
                                        .semantics { contentDescription = cancelCd },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = null,
                                        tint = tokens.textSecondary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }

                    is StatusPillUiState.Success -> {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AnimatedCheckMark(color = tokens.success)
                            Text(
                                text = current.text,
                                style = ChipTextStyle,
                                color = tokens.onSuccessContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    is StatusPillUiState.Error -> {
                        val expandCd = if (errorExpanded) {
                            stringResource(R.string.cd_collapse_status_error)
                        } else {
                            stringResource(R.string.cd_expand_status_error)
                        }
                        val canExpand = !current.details.isNullOrBlank() || current.title.length > 64
                        Column(
                            modifier = Modifier
                                .clip(pillShape)
                                .clickable(
                                    enabled = canExpand,
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { errorExpanded = !errorExpanded }
                                .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = if (errorExpanded) 12.dp else 6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = tokens.errorText,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = current.title,
                                    style = ChipTextStyle,
                                    color = tokens.onErrorContainer,
                                    maxLines = if (errorExpanded) Int.MAX_VALUE else 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .testTag("error_banner_text")
                                )
                                if (canExpand) {
                                    Icon(
                                        imageVector = if (errorExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                        contentDescription = expandCd,
                                        tint = tokens.onErrorContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = onDismissError,
                                    modifier = Modifier
                                        .size(32.dp)
                                        .testTag("dismiss_error_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.cd_dismiss_error),
                                        tint = tokens.onErrorContainer,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }

                            if (errorExpanded && !current.details.isNullOrBlank()) {
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(
                                    text = current.details,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.onErrorContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(end = 8.dp)
                                )
                            }
                        }
                    }

                    StatusPillUiState.Hidden -> Unit
                }
            }
        }
    }
}

@Composable
private fun AnimatedCheckMark(
    color: Color,
    modifier: Modifier = Modifier
) {
    val effects = LocalEffects.current
    val progress = remember { Animatable(if (effects.entranceEnabled) 0f else 1f) }
    LaunchedEffect(effects.entranceEnabled) {
        if (!effects.entranceEnabled) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = MotionTokens.CheckDrawMs,
                    easing = MotionTokens.EmphasizedEasing
                )
            )
        }
    }

    Box(
        modifier = modifier
            .size(18.dp)
            .clip(CircleShape)
            .background(color),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(11.dp)) {
            val t = progress.value.coerceIn(0f, 1f)
            val p1 = Offset(size.width * 0.14f, size.height * 0.54f)
            val p2 = Offset(size.width * 0.42f, size.height * 0.80f)
            val p3 = Offset(size.width * 0.88f, size.height * 0.24f)
            val stroke = 2.dp.toPx()

            if (t <= 0.45f) {
                val seg = t / 0.45f
                val end = Offset(
                    p1.x + (p2.x - p1.x) * seg,
                    p1.y + (p2.y - p1.y) * seg
                )
                drawLine(Color.White, p1, end, strokeWidth = stroke, cap = StrokeCap.Round)
            } else {
                drawLine(Color.White, p1, p2, strokeWidth = stroke, cap = StrokeCap.Round)
                val seg = ((t - 0.45f) / 0.55f).coerceIn(0f, 1f)
                val end = Offset(
                    p2.x + (p3.x - p2.x) * seg,
                    p2.y + (p3.y - p2.y) * seg
                )
                drawLine(Color.White, p2, end, strokeWidth = stroke, cap = StrokeCap.Round)
            }
        }
    }
}

@Preview(name = "StatusPill Light", showBackground = true, backgroundColor = 0xFFE6E9F4)
@Composable
private fun StatusPillLightPreview() {
    ClipFinderTheme(darkTheme = false, effectsLevel = EffectsLevel.RICH) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            StatusPill(state = StatusPillUiState.Working("Syncing chat… 83%", progress = 0.83f))
            StatusPill(state = StatusPillUiState.Success("Sync complete"))
            StatusPill(
                state = StatusPillUiState.Error(
                    title = "Export failed",
                    details = "That looks like two VOD IDs stuck together. Clear the box and paste one."
                )
            )
        }
    }
}

@Preview(name = "StatusPill Dark", showBackground = true, backgroundColor = 0xFF090B12)
@Composable
private fun StatusPillDarkPreview() {
    ClipFinderTheme(darkTheme = true, effectsLevel = EffectsLevel.RICH) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            StatusPill(state = StatusPillUiState.Working("Syncing chat… 83%", progress = 0.83f))
            StatusPill(state = StatusPillUiState.Success("Sync complete"))
            StatusPill(
                state = StatusPillUiState.Error(
                    title = "Export failed",
                    details = "ERROR_CODE_MUXING_FAILED after fallback re-encode attempt."
                )
            )
        }
    }
}

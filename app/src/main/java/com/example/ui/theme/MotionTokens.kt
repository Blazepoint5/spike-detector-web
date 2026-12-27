package com.example.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.delay

object MotionTokens {
    val EmphasizedEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    // Press feedback: scale 0.98 with spring(dampingRatio = 0.6f, stiffness = 800f)
    const val PressScaleDown = 0.98f
    val PressSpring = spring<Float>(
        dampingRatio = 0.6f,
        stiffness = 800f
    )

    // Nav: selected pill slides with spring(0.8, 500)
    val NavSlideSpringDp = spring<androidx.compose.ui.unit.Dp>(
        dampingRatio = 0.8f,
        stiffness = 500f
    )
    val NavSlideSpringFloat = spring<Float>(
        dampingRatio = 0.8f,
        stiffness = 500f
    )

    // Screen/tab shared-axis: fade-through 220ms + 24dp slide, emphasized ~350ms
    const val SharedAxisFadeMs = 220
    const val SharedAxisSlideMs = 350
    const val SharedAxisSlideDp = 24

    // List entrance: first 8 items, translationY 20dp -> 0 + alpha, 45ms stagger, spring(0.85, 300)
    const val ListEntranceMaxItems = 8
    const val ListEntranceStaggerMs = 45
    const val ListEntranceOffsetDp = 20f
    val ListEntranceSpring = spring<Float>(
        dampingRatio = 0.85f,
        stiffness = 300f
    )

    // Count-up for scores/counters
    const val CountUpMs = 700

    // Chart draw + peak dot pop stagger
    const val ChartDrawMs = 900
    const val ChartDotStaggerMs = 60

    // StatusPill morph + check draw + auto-dismiss hold
    val PillMorphSpring = spring<Float>(
        dampingRatio = 0.8f,
        stiffness = 400f
    )
    const val CheckDrawMs = 280
    const val StatusHoldMs = 2000L

    // Hero card & selection one-shot sheen sweeps
    const val SheenSweepMs = 900
    const val OneShotSelectionSheenMs = 400

    // Primary round button ambient glow cycle
    const val BreathingGlowMs = 2400
    const val BreathingGlowMin = 0.55f
    const val BreathingGlowMax = 0.9f
}

/**
 * Animated press factor in [0f..1f] (Rich-only sink depth) for paired scale + shadow reduction.
 */
@Composable
fun rememberPressProgress(
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true
): State<Float> {
    val effects = LocalEffects.current
    val isPressed by interactionSource.collectIsPressedAsState()
    val target = if (enabled && isPressed && effects.isRich && !effects.reduceMotion) 1f else 0f
    return animateFloatAsState(
        targetValue = target,
        animationSpec = if (!effects.isRich || effects.reduceMotion) snap() else MotionTokens.PressSpring,
        label = "press_depth_progress"
    )
}

/**
 * Press bounce modifier reading animated scale inside graphicsLayer lambda only.
 */
fun Modifier.pressBounce(
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true
): Modifier = composed {
    val effects = LocalEffects.current
    val isPressed by interactionSource.collectIsPressedAsState()
    val targetScale = if (enabled && isPressed && effects.entranceEnabled) {
        MotionTokens.PressScaleDown
    } else {
        1f
    }
    val scale = animateFloatAsState(
        targetValue = targetScale,
        animationSpec = if (effects.isLite || effects.reduceMotion) snap() else MotionTokens.PressSpring,
        label = "press_bounce_scale"
    )
    this.graphicsLayer {
        val s = scale.value
        scaleX = s
        scaleY = s
    }
}

@Composable
fun rememberPressHapticTrigger(onClick: () -> Unit): () -> Unit {
    val haptics = LocalHapticFeedback.current
    val latestOnClick by rememberUpdatedState(onClick)
    return remember(haptics) {
        {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            latestOnClick()
        }
    }
}

/**
 * Shared progress [0..1] for list entrance animations so items do not each spawn an Animatable.
 */
@Composable
fun rememberSharedListEntranceProgress(triggerKey: Any?): State<Float> {
    val effects = LocalEffects.current
    val progress = remember(triggerKey) {
        Animatable(if (effects.entranceEnabled) 0f else 1f)
    }
    LaunchedEffect(triggerKey, effects.entranceEnabled) {
        if (!effects.entranceEnabled) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = 520,
                    easing = MotionTokens.EmphasizedEasing
                )
            )
        }
    }
    return progress.asState()
}

fun Modifier.staggeredEntrance(
    index: Int,
    sharedProgress: State<Float>
): Modifier = composed {
    val effects = LocalEffects.current
    if (!effects.entranceEnabled || index >= MotionTokens.ListEntranceMaxItems) {
        this
    } else {
        this.graphicsLayer {
            val raw = sharedProgress.value
            val startFraction = (index * 0.08f).coerceAtMost(0.6f)
            val span = (1f - startFraction).coerceAtLeast(0.25f)
            val local = ((raw - startFraction) / span).coerceIn(0f, 1f)
            alpha = local
            translationY = (1f - local) * MotionTokens.ListEntranceOffsetDp * density
        }
    }
}

@Composable
fun rememberIdleBreathingGlowAlpha(isActive: Boolean): State<Float> {
    val effects = LocalEffects.current
    if (!effects.ambientLoopsEnabled || !isActive) {
        return remember { mutableFloatStateOf(1f) }
    }
    val transition = rememberInfiniteTransition(label = "breathing_glow")
    return transition.animateFloat(
        initialValue = MotionTokens.BreathingGlowMin,
        targetValue = MotionTokens.BreathingGlowMax,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = MotionTokens.BreathingGlowMs,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathing_glow_alpha"
    )
}

@Composable
fun rememberOneShotSheenProgress(
    triggerKey: Any?,
    durationMs: Int = MotionTokens.SheenSweepMs,
    initialDelayMs: Long = 80L
): State<Float> {
    val effects = LocalEffects.current
    val anim = remember(triggerKey) { Animatable(0f) }
    LaunchedEffect(triggerKey, effects.isRich, effects.reduceMotion) {
        if (!effects.isRich || effects.reduceMotion) {
            anim.snapTo(1f)
        } else {
            if (initialDelayMs > 0L) delay(initialDelayMs)
            anim.snapTo(0f)
            anim.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = durationMs,
                    easing = MotionTokens.EmphasizedEasing
                )
            )
        }
    }
    return anim.asState()
}

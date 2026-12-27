package com.example.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import com.example.EffectsLevel

@Immutable
data class EffectsConfig(
    val requestedLevel: EffectsLevel = EffectsLevel.RICH,
    val effectiveLevel: EffectsLevel = EffectsLevel.RICH,
    val reduceMotion: Boolean = false
) {
    val isRich: Boolean
        get() = effectiveLevel == EffectsLevel.RICH

    val isBalancedOrHigher: Boolean
        get() = effectiveLevel == EffectsLevel.RICH || effectiveLevel == EffectsLevel.BALANCED

    val isLite: Boolean
        get() = effectiveLevel == EffectsLevel.LITE

    val blurEnabled: Boolean
        get() = isRich && !reduceMotion

    val shadowsEnabled: Boolean
        get() = isBalancedOrHigher

    val ambientLoopsEnabled: Boolean
        get() = isRich && !reduceMotion

    val entranceEnabled: Boolean
        get() = isBalancedOrHigher && !reduceMotion

    val sharedTransitionsEnabled: Boolean
        get() = isRich && !reduceMotion

    fun scaleDurationMs(targetMs: Int): Int {
        return if (reduceMotion || isLite) 0 else targetMs
    }
}

val LocalEffects = staticCompositionLocalOf { EffectsConfig() }

@Composable
fun rememberEffectsConfig(requestedLevel: EffectsLevel): EffectsConfig {
    val isInspection = LocalInspectionMode.current
    val context = LocalContext.current
    val systemRemoveAnimations = remember(context, isInspection) {
        if (isInspection) {
            false
        } else {
            isSystemAnimatorDisabled(context)
        }
    }
    return remember(requestedLevel, systemRemoveAnimations) {
        if (systemRemoveAnimations) {
            EffectsConfig(
                requestedLevel = requestedLevel,
                effectiveLevel = EffectsLevel.LITE,
                reduceMotion = true
            )
        } else {
            EffectsConfig(
                requestedLevel = requestedLevel,
                effectiveLevel = requestedLevel,
                reduceMotion = requestedLevel == EffectsLevel.LITE
            )
        }
    }
}

private fun isSystemAnimatorDisabled(context: Context): Boolean {
    return runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
    }.getOrDefault(false)
}

package com.example.ui.theme

import android.os.Build
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import kotlin.math.min

enum class DepthLevel {
    LEVEL_1,
    LEVEL_2,
    LEVEL_3
}

private val LightContactIndigo = Color(0xFF283282)
private val LightMidIndigo = Color(0xFF3C46AA)
private val LightRichIndigo = Color(0xFF4646C8)
private val DarkDeepShadow = Color(0xFF050712)
private val InnerShadowColor = Color(0xFF14163C)

private fun Modifier.coloredIndigoShadow(
    elevation: Dp,
    shape: Shape,
    color: Color
): Modifier {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || elevation <= 0.dp || color.alpha <= 0.001f) {
        return this
    }
    return this.shadow(
        elevation = elevation,
        shape = shape,
        clip = false,
        ambientColor = color,
        spotColor = color
    )
}

/**
 * 3D depth surface modifier implemented with drawWithCache so brushes and outlines are cached
 * once per size rather than allocated per frame. Degrades cleanly across Rich -> Balanced -> Lite.
 */
fun Modifier.raised(
    shape: Shape,
    level: DepthLevel = DepthLevel.LEVEL_1,
    baseColor: Color? = null,
    accentStart: Color? = null,
    accentEnd: Color? = null,
    pressProgress: Float = 0f
): Modifier = composed {
    val tokens = LocalClipFinderTokens.current
    val effects = LocalEffects.current
    val isDark = tokens.isDark

    val resolvedBase = baseColor ?: tokens.surface2
    val resolvedAccentStart = accentStart ?: tokens.accentStart
    val resolvedAccentEnd = accentEnd ?: tokens.accentEnd
    val shadowFactor = if (effects.isRich && pressProgress > 0f) {
        (1f - 0.55f * pressProgress.coerceIn(0f, 1f)).coerceAtLeast(0.25f)
    } else {
        1f
    }

    val shadowMod: Modifier = when {
        !effects.shadowsEnabled -> Modifier
        level == DepthLevel.LEVEL_1 -> {
            val elev = (if (effects.isRich) 5.dp else 4.dp) * shadowFactor
            val col = if (isDark) {
                DarkDeepShadow.copy(alpha = (if (effects.isRich) 0.44f else 0.34f) * shadowFactor)
            } else {
                (if (effects.isRich) LightRichIndigo else LightMidIndigo).copy(
                    alpha = (if (effects.isRich) 0.22f else 0.16f) * shadowFactor
                )
            }
            Modifier.coloredIndigoShadow(elevation = elev, shape = shape, color = col)
        }
        level == DepthLevel.LEVEL_2 -> {
            if (effects.isRich) {
                val midColor = if (isDark) {
                    DarkDeepShadow.copy(alpha = 0.40f * shadowFactor)
                } else {
                    LightMidIndigo.copy(alpha = 0.10f * shadowFactor)
                }
                val ambientColor = if (isDark) {
                    DarkDeepShadow.copy(alpha = 0.62f * shadowFactor)
                } else {
                    LightRichIndigo.copy(alpha = 0.28f * shadowFactor)
                }
                Modifier
                    .coloredIndigoShadow(elevation = 28.dp * shadowFactor, shape = shape, color = ambientColor)
                    .coloredIndigoShadow(elevation = 6.dp * shadowFactor, shape = shape, color = midColor)
            } else {
                val contactColor = if (isDark) {
                    DarkDeepShadow.copy(alpha = 0.32f)
                } else {
                    LightContactIndigo.copy(alpha = 0.07f)
                }
                val ambientColor = if (isDark) {
                    DarkDeepShadow.copy(alpha = 0.48f)
                } else {
                    LightMidIndigo.copy(alpha = 0.20f)
                }
                Modifier
                    .coloredIndigoShadow(elevation = 24.dp, shape = shape, color = ambientColor)
                    .coloredIndigoShadow(elevation = 2.dp, shape = shape, color = contactColor)
            }
        }
        else -> {
            val elev = (if (effects.isRich) 14.dp else 12.dp) * shadowFactor
            val alpha = (if (effects.isRich) 0.45f else 0.38f) * shadowFactor
            Modifier.coloredIndigoShadow(
                elevation = elev,
                shape = shape,
                color = resolvedAccentEnd.copy(alpha = alpha)
            )
        }
    }

    shadowMod
        .clip(shape)
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            val clipShapePath = Path().apply {
                when (outline) {
                    is Outline.Rectangle -> addRect(outline.rect)
                    is Outline.Rounded -> addRoundRect(outline.roundRect)
                    is Outline.Generic -> addPath(outline.path)
                }
            }
            val strokePx = 1.dp.toPx()

            val fillBrush: Brush = when {
                effects.isLite -> Brush.verticalGradient(listOf(resolvedBase, resolvedBase))
                level == DepthLevel.LEVEL_3 -> {
                    val topLight = lerp(resolvedAccentStart, Color.White, 0.12f)
                    val bottomDark = lerp(resolvedAccentEnd, Color.Black, 0.08f)
                    Brush.verticalGradient(listOf(topLight, resolvedAccentStart, bottomDark))
                }
                !isDark && resolvedBase == LightSurface2 -> {
                    Brush.verticalGradient(listOf(LightSurface2, LightSurface2Bottom))
                }
                else -> {
                    val topFill = lerp(resolvedBase, Color.White, if (isDark) 0.03f else 0.02f)
                    Brush.verticalGradient(listOf(topFill, resolvedBase))
                }
            }

            val topHighlightColor: Color? = when {
                effects.isLite -> null
                level == DepthLevel.LEVEL_3 -> Color.White.copy(alpha = 0.45f)
                else -> tokens.rimTop
            }

            val specularBrush: Brush? = if (!effects.isLite && level == DepthLevel.LEVEL_3) {
                val r = (size.width * 0.6f).coerceAtLeast(1f)
                Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.30f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.28f, size.height * 0.18f),
                    radius = r
                )
            } else {
                null
            }

            onDrawBehind {
                drawOutline(outline = outline, brush = fillBrush)
                if (specularBrush != null) {
                    clipPath(clipShapePath) {
                        drawRect(brush = specularBrush)
                    }
                }
                val insetHalf = strokePx / 2f
                val rimWidth = (size.width - strokePx).coerceAtLeast(1f)
                val rimHeight = (size.height - strokePx).coerceAtLeast(1f)
                val innerOutline = shape.createOutline(Size(rimWidth, rimHeight), layoutDirection, this)
                if (topHighlightColor != null) {
                    val topBandPx = min(size.height * 0.48f, 20.dp.toPx())
                    clipPath(clipShapePath) {
                        clipRect(left = 0f, top = 0f, right = size.width, bottom = topBandPx) {
                            translate(left = insetHalf, top = insetHalf) {
                                drawOutline(
                                    outline = innerOutline,
                                    color = topHighlightColor,
                                    style = Stroke(width = strokePx)
                                )
                            }
                        }
                    }
                }
                translate(left = insetHalf, top = insetHalf) {
                    drawOutline(
                        outline = innerOutline,
                        color = tokens.hairline,
                        style = Stroke(width = strokePx)
                    )
                }
            }
        }
}

/**
 * Recessed control well (segmented tracks, numeric fields, switch OFF track, progress track).
 * Lite: flat well + hairline. Balanced/Rich: 3dp inner top shadow clipped to shape + hairline.
 */
fun Modifier.recessed(
    shape: Shape,
    baseColor: Color? = null
): Modifier = composed {
    val tokens = LocalClipFinderTokens.current
    val effects = LocalEffects.current
    val resolvedBase = baseColor ?: tokens.surface3
    val isDark = tokens.isDark

    this
        .clip(shape)
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            val clipShapePath = Path().apply {
                when (outline) {
                    is Outline.Rectangle -> addRect(outline.rect)
                    is Outline.Rounded -> addRoundRect(outline.roundRect)
                    is Outline.Generic -> addPath(outline.path)
                }
            }
            val strokePx = 1.dp.toPx()
            val innerShadowDepthPx = 3.dp.toPx().coerceAtLeast(1f)
            val innerShadowBrush: Brush? = if (!effects.isLite) {
                Brush.verticalGradient(
                    colors = listOf(
                        InnerShadowColor.copy(alpha = if (isDark) 0.34f else 0.16f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = innerShadowDepthPx
                )
            } else {
                null
            }

            onDrawBehind {
                drawOutline(outline = outline, color = resolvedBase)
                if (innerShadowBrush != null) {
                    clipPath(clipShapePath) {
                        drawRect(
                            brush = innerShadowBrush,
                            size = Size(size.width, innerShadowDepthPx)
                        )
                    }
                }
                val insetHalf = strokePx / 2f
                val rimWidth = (size.width - strokePx).coerceAtLeast(1f)
                val rimHeight = (size.height - strokePx).coerceAtLeast(1f)
                translate(left = insetHalf, top = insetHalf) {
                    drawOutline(
                        outline = shape.createOutline(Size(rimWidth, rimHeight), layoutDirection, this),
                        color = tokens.hairline,
                        style = Stroke(width = strokePx)
                    )
                }
            }
        }
}

/**
 * Frosted glass overlay surface (TopHeaderBar, FloatingNavBar, StatusPill).
 * - Rich: real 20dp Haze blur + deeper indigo shadows + top highlight + hairline.
 * - Balanced: ~88% opaque vertical gradient + indigo shadows + top highlight + hairline, NO blur.
 * - Lite: solid flat surface2 + hairline, NO shadow, NO highlight, NO blur.
 */
fun Modifier.glassSurface(
    shape: Shape,
    hazeState: HazeState?,
    tintColor: Color? = null,
    blurRadius: Dp = 20.dp,
    level: DepthLevel = DepthLevel.LEVEL_2
): Modifier = composed {
    val tokens = LocalClipFinderTokens.current
    val effects = LocalEffects.current
    val isDark = tokens.isDark

    val baseSurface = tokens.surface2
    val resolvedTint = tintColor ?: baseSurface.copy(alpha = if (isDark) 0.64f else 0.72f)

    val shadowMod: Modifier = when {
        !effects.shadowsEnabled -> Modifier
        level == DepthLevel.LEVEL_2 -> {
            if (effects.isRich) {
                val midColor = if (isDark) DarkDeepShadow.copy(alpha = 0.40f) else LightMidIndigo.copy(alpha = 0.10f)
                val ambientColor = if (isDark) DarkDeepShadow.copy(alpha = 0.62f) else LightRichIndigo.copy(alpha = 0.28f)
                Modifier
                    .coloredIndigoShadow(elevation = 28.dp, shape = shape, color = ambientColor)
                    .coloredIndigoShadow(elevation = 6.dp, shape = shape, color = midColor)
            } else {
                val contactColor = if (isDark) DarkDeepShadow.copy(alpha = 0.32f) else LightContactIndigo.copy(alpha = 0.07f)
                val ambientColor = if (isDark) DarkDeepShadow.copy(alpha = 0.48f) else LightMidIndigo.copy(alpha = 0.20f)
                Modifier
                    .coloredIndigoShadow(elevation = 24.dp, shape = shape, color = ambientColor)
                    .coloredIndigoShadow(elevation = 2.dp, shape = shape, color = contactColor)
            }
        }
        else -> {
            val elev = if (effects.isRich) 5.dp else 4.dp
            val col = if (isDark) {
                DarkDeepShadow.copy(alpha = if (effects.isRich) 0.44f else 0.34f)
            } else {
                (if (effects.isRich) LightRichIndigo else LightMidIndigo).copy(
                    alpha = if (effects.isRich) 0.22f else 0.16f
                )
            }
            Modifier.coloredIndigoShadow(elevation = elev, shape = shape, color = col)
        }
    }

    val clipped = shadowMod.clip(shape)

    val withBlur = if (effects.blurEnabled && hazeState != null) {
        clipped.hazeEffect(
            state = hazeState,
            style = HazeStyle(
                backgroundColor = baseSurface,
                tint = HazeTint(color = resolvedTint),
                blurRadius = blurRadius,
                noiseFactor = 0f
            )
        ) {
            blurEnabled = true
        }
    } else {
        clipped
    }

    withBlur.drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val clipShapePath = Path().apply {
            when (outline) {
                is Outline.Rectangle -> addRect(outline.rect)
                is Outline.Rounded -> addRoundRect(outline.roundRect)
                is Outline.Generic -> addPath(outline.path)
            }
        }
        val strokePx = 1.dp.toPx()

        val fallbackFillBrush: Brush? = when {
            effects.blurEnabled && hazeState != null -> null
            effects.isLite -> Brush.verticalGradient(listOf(baseSurface, baseSurface))
            else -> {
                val topTint = tintColor ?: baseSurface.copy(alpha = if (isDark) 0.88f else 0.90f)
                val bottomTint = tintColor ?: baseSurface.copy(alpha = if (isDark) 0.85f else 0.86f)
                Brush.verticalGradient(listOf(topTint, bottomTint))
            }
        }

        val topHighlightColor = if (!effects.isLite) tokens.rimTop else null

        onDrawWithContent {
            if (fallbackFillBrush != null) {
                drawOutline(outline = outline, brush = fallbackFillBrush)
            }
            drawContent()
            val insetHalf = strokePx / 2f
            val rimWidth = (size.width - strokePx).coerceAtLeast(1f)
            val rimHeight = (size.height - strokePx).coerceAtLeast(1f)
            val innerOutline = shape.createOutline(Size(rimWidth, rimHeight), layoutDirection, this)
            if (topHighlightColor != null) {
                val topBandPx = min(size.height * 0.48f, 20.dp.toPx())
                clipPath(clipShapePath) {
                    clipRect(left = 0f, top = 0f, right = size.width, bottom = topBandPx) {
                        translate(left = insetHalf, top = insetHalf) {
                            drawOutline(
                                outline = innerOutline,
                                color = topHighlightColor,
                                style = Stroke(width = strokePx)
                            )
                        }
                    }
                }
            }
            translate(left = insetHalf, top = insetHalf) {
                drawOutline(
                    outline = innerOutline,
                    color = tokens.hairline,
                    style = Stroke(width = strokePx)
                )
            }
        }
    }
}

/**
 * Full-bleed root canvas background:
 * - Dark: vertical gradient (#141A2E -> #090B12).
 * - Light: #E6E9F4.
 * - Rich ONLY when includeAmbientWash=true: static top-only ambient wash (40% screen height, max 360dp)
 *   with top-right indigo (#7C7BFF @30% light / @22% dark) and left-upper coral (#FF8CAA @20% light / @10% dark).
 */
fun Modifier.appCanvasBackground(includeAmbientWash: Boolean = true): Modifier = composed {
    val tokens = LocalClipFinderTokens.current
    val effects = LocalEffects.current
    this.drawWithCache {
        val baseBrush = if (tokens.isDark) {
            Brush.verticalGradient(listOf(tokens.bgTop, tokens.bgBottom))
        } else {
            Brush.verticalGradient(listOf(tokens.bgTop, tokens.bgTop))
        }

        val washEnabled = includeAmbientWash && effects.isRich
        val washHeight = min(size.height * 0.40f, 360.dp.toPx()).coerceAtLeast(1f)
        val indigoWash = if (washEnabled) {
            val alpha = if (tokens.isDark) 0.22f else 0.30f
            val center = Offset(size.width * 0.92f, washHeight * 0.08f)
            val radius = (washHeight * 0.92f).coerceAtLeast(1f)
            Brush.radialGradient(
                colors = listOf(AmbientWashIndigo.copy(alpha = alpha), Color.Transparent),
                center = center,
                radius = radius
            )
        } else {
            null
        }
        val coralWash = if (washEnabled) {
            val alpha = if (tokens.isDark) 0.10f else 0.20f
            val center = Offset(size.width * 0.04f, min(size.height * 0.18f, washHeight * 0.45f))
            val radius = (washHeight * 0.54f).coerceAtLeast(1f)
            Brush.radialGradient(
                colors = listOf(AmbientWashCoral.copy(alpha = alpha), Color.Transparent),
                center = center,
                radius = radius
            )
        } else {
            null
        }

        onDrawBehind {
            drawRect(brush = baseBrush)
            if (indigoWash != null || coralWash != null) {
                clipRect(left = 0f, top = 0f, right = size.width, bottom = washHeight) {
                    if (coralWash != null) {
                        drawRect(brush = coralWash, size = Size(size.width, washHeight))
                    }
                    if (indigoWash != null) {
                        drawRect(brush = indigoWash, size = Size(size.width, washHeight))
                    }
                }
            }
        }
    }
}

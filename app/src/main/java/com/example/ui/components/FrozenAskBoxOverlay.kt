package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private data class FrostDust(
    val xFrac: Float,
    val yOffset: Float,
    val speed: Float,
    val radiusDp: Float,
    val driftAmpDp: Float,
    val phase: Float,
    val alpha: Float
)

private data class IceCrack(
    val start: Offset,
    val end: Offset,
    val alpha: Float,
    val strokePx: Float
)

private val IceBaseDeep = Color(0xFF0A1D29)
private val IceBaseMid = Color(0xFF17384B)
private val IceBaseGlow = Color(0xFF336781)
private val FrostRim = Color(0xFFDFF4FB)
private val FrostBloom = Color(0xFFA5D9ED)
private val FrostEdgeLine = Color(0xFFBBE3F3)
private val IceCrackWhite = Color(0xFFF0FAFE)
private val CrystalFront = Color(0xFFE9F8FF)

/**
 * Full-box overhead frozen glass pond overlay matching a seasonal ask-box animation:
 * - Translucent navy-teal frozen pond sheet with thick cloudy perimeter frost & bokeh
 * - Crisp radiating spiderweb corner fractures & drifting snow specks
 * - Overhead skating (2 skaters exiting left) <-> ice fishing (4-angler scene)
 * - Auto-hides cleanly when typing / keyboard open, pauses briefly after close,
 *   then freezes back inward with an organic jagged crystalline frost contour
 * - Subtle top-right circular dismiss 'X' button (48.dp touch target)
 */
@Composable
fun FrozenAskBoxOverlay(
    active: Boolean,
    pausedForInput: Boolean = false,
    cornerRadius: Dp = 20.dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    var dismissed by remember { mutableStateOf(false) }
    val timeState = remember { mutableFloatStateOf(0f) }

    // Start frozen immediately on initial load so the skaters are visible right away
    val freezeProgress = remember { Animatable(1f) }
    val overlayAlpha = remember { Animatable(1f) }

    // React cleanly to keyboard/focus state and manual dismiss
    LaunchedEffect(pausedForInput, dismissed) {
        if (dismissed || pausedForInput) {
            overlayAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
            )
            freezeProgress.snapTo(0f)
        } else {
            if (freezeProgress.value < 0.99f) {
                // Calm pause after keyboard closes before creeping frost seals back over
                delay(2400L)
                overlayAlpha.snapTo(1f)
                freezeProgress.snapTo(0f)
                // Reset animation clock to start fresh with skaters right after sealing
                timeState.floatValue = 0f
                freezeProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 2400, easing = LinearEasing)
                )
            } else {
                overlayAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
                )
            }
        }
    }

    // Advance scene frame clock only while visible & not paused
    val running = !dismissed && !pausedForInput
    LaunchedEffect(running, active) {
        if (!running) return@LaunchedEffect
        delay(120L)
        var lastNanos = 0L
        val speedScale = if (active) 1.3f else 1.0f
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    timeState.floatValue += dt * speedScale
                }
                lastNanos = frameNanos
            }
        }
    }

    val dust = remember {
        List(20) { i ->
            val seed = (i * 59 + 23) % 100
            FrostDust(
                xFrac = ((i * 43 + 11) % 100) / 100f,
                yOffset = ((i * 61 + 17) % 100) / 100f,
                speed = 0.032f + (seed % 5) * 0.011f,
                radiusDp = 0.65f + (i % 3) * 0.42f,
                driftAmpDp = 2.4f + (i % 4) * 1.3f,
                phase = i * 1.15f,
                alpha = 0.16f + (i % 4) * 0.08f
            )
        }
    }

    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val sceneScratch = remember { FrozenSceneScratch() }
    val freezeMaskPath = remember { Path() }
    val freezeEdgePath = remember { Path() }
    val contourRadii = remember { buildOrganicFrostContour(steps = 72) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .drawWithCache {
                val w = size.width
                val h = size.height
                val cornerPx = cornerRadius.toPx()
                val cornerRadiusObj = CornerRadius(cornerPx, cornerPx)
                val strokePx = 1.1.dp.toPx()
                val halfStroke = strokePx * 0.5f
                val maxRadius = hypot(w * 0.54f, h * 0.62f)
                val outerRoundRect = RoundRect(
                    rect = Rect(0f, 0f, w, h),
                    cornerRadius = cornerRadiusObj
                )

                // Semi-translucent dark navy-teal pond surface so the hint & chips softly show beneath
                val pondBgBrush = Brush.radialGradient(
                    colors = listOf(
                        IceBaseMid.copy(alpha = 0.56f),
                        IceBaseDeep.copy(alpha = 0.66f),
                        Color(0xFF07151F).copy(alpha = 0.80f)
                    ),
                    center = Offset(w * 0.48f, h * 0.54f),
                    radius = maxOf(w, h) * 0.72f
                )

                // Thick cloudy frosted perimeter blooms hugging all four rounded corners
                val topLeftFrost = Brush.radialGradient(
                    colors = listOf(FrostRim.copy(alpha = 0.34f), FrostBloom.copy(alpha = 0.12f), Color.Transparent),
                    center = Offset(w * 0.06f, h * 0.12f),
                    radius = maxOf(w, h) * 0.32f
                )
                val bottomLeftFrost = Brush.radialGradient(
                    colors = listOf(FrostRim.copy(alpha = 0.32f), FrostBloom.copy(alpha = 0.12f), Color.Transparent),
                    center = Offset(w * 0.05f, h * 0.90f),
                    radius = maxOf(w, h) * 0.30f
                )
                val rightFrost = Brush.radialGradient(
                    colors = listOf(FrostRim.copy(alpha = 0.40f), IceBaseGlow.copy(alpha = 0.18f), Color.Transparent),
                    center = Offset(w * 0.94f, h * 0.58f),
                    radius = minOf(w, h) * 0.76f
                )
                val topMist = Brush.verticalGradient(
                    colors = listOf(FrostRim.copy(alpha = 0.24f), FrostBloom.copy(alpha = 0.09f), Color.Transparent),
                    startY = 0f,
                    endY = h * 0.30f
                )
                val bottomMist = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, FrostBloom.copy(alpha = 0.14f), FrostRim.copy(alpha = 0.24f)),
                    startY = h * 0.64f,
                    endY = h
                )

                // Soft circular glass bokeh glints near corners
                val bokeh1 = Offset(w * 0.87f, h * 0.25f)
                val bokeh2 = Offset(w * 0.90f, h * 0.68f)
                val bokeh3 = Offset(w * 0.10f, h * 0.20f)
                val bokeh4 = Offset(w * 0.14f, h * 0.84f)

                val cracks = buildIceCracks(w, h, density)
                val borderStroke = Stroke(width = strokePx)
                val crystalRimStroke = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
                val crystalGlowStroke = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round)

                onDrawWithContent {
                    val masterAlpha = overlayAlpha.value
                    val fp = freezeProgress.value
                    val t = timeState.floatValue

                    if (masterAlpha <= 0.005f || fp <= 0.001f) {
                        // Clean plain dark ask box while typing / keyboard open / dismissed
                        drawRoundRect(
                            color = Color(0xFF14171A),
                            topLeft = Offset.Zero,
                            size = Size(w, h),
                            cornerRadius = cornerRadiusObj
                        )
                        drawRoundRect(
                            color = Color(0xFF282E34),
                            topLeft = Offset(halfStroke, halfStroke),
                            size = Size(w - strokePx, h - strokePx),
                            cornerRadius = cornerRadiusObj,
                            style = borderStroke
                        )
                        drawContent()
                        return@onDrawWithContent
                    }

                    // Base ask-box dark backing under the translucent ice sheet
                    drawRoundRect(
                        color = Color(0xFF0A141B),
                        topLeft = Offset.Zero,
                        size = Size(w, h),
                        cornerRadius = cornerRadiusObj
                    )

                    // Render ask-box controls gently beneath the frosted pond glass layer?
                    // Drawing content first lets the faint hint & mode chips gleam under the ice
                    // while keeping strong contrast and full crispness.
                    drawContent()

                    // Organic inward-freezing cutout mask (1f = fully frozen sheet, 0f = open edges)
                    val easedFreeze = 1f - (1f - fp) * (1f - fp)
                    val fullySealed = easedFreeze >= 0.992f
                    val holeScale = (1f - easedFreeze).coerceIn(0f, 1f)

                    if (!fullySealed) {
                        buildFreezeHolePaths(
                            w = w,
                            h = h,
                            outerRoundRect = outerRoundRect,
                            holeBaseRadius = maxRadius * holeScale,
                            contourRadii = contourRadii,
                            maskOut = freezeMaskPath,
                            edgeOut = freezeEdgePath
                        )
                    }

                    val drawFrozenLayer: () -> Unit = {
                        // 1. Dark translucent navy-teal frozen pond sheet
                        drawRect(brush = pondBgBrush, alpha = masterAlpha)

                        // 2. Cloudy frosted perimeter blooms
                        drawRect(brush = topMist, alpha = masterAlpha)
                        drawRect(brush = bottomMist, alpha = masterAlpha)
                        drawRect(brush = topLeftFrost, alpha = masterAlpha)
                        drawRect(brush = bottomLeftFrost, alpha = masterAlpha)
                        drawRect(brush = rightFrost, alpha = masterAlpha)

                        // Corner frosted glass bokeh orbs
                        val bokehPulse = 0.86f + 0.14f * sin(t * 1.1f)
                        drawCircle(
                            color = FrostRim.copy(alpha = 0.14f * bokehPulse * masterAlpha),
                            radius = 12.dp.toPx(),
                            center = bokeh1
                        )
                        drawCircle(
                            color = FrostRim.copy(alpha = 0.22f * bokehPulse * masterAlpha),
                            radius = 20.dp.toPx(),
                            center = bokeh2
                        )
                        drawCircle(
                            color = FrostBloom.copy(alpha = 0.14f * bokehPulse * masterAlpha),
                            radius = 10.dp.toPx(),
                            center = bokeh3
                        )
                        drawCircle(
                            color = FrostBloom.copy(alpha = 0.11f * bokehPulse * masterAlpha),
                            radius = 12.dp.toPx(),
                            center = bokeh4
                        )

                        // 3. Overhead Skating (0..13s) <-> 4-Angler Ice Fishing (13..28s)
                        if (easedFreeze > 0.84f) {
                            val sceneGate = ((easedFreeze - 0.84f) / 0.16f).coerceIn(0f, 1f) * masterAlpha
                            val cycleLen = 28f
                            val cycle = t % cycleLen
                            val skateDur = 13f
                            val fade = 1.4f

                            val skatingAlpha = when {
                                cycle < skateDur - fade -> 1f
                                cycle < skateDur -> 1f - (cycle - (skateDur - fade)) / fade
                                cycle > cycleLen - fade -> (cycle - (cycleLen - fade)) / fade
                                else -> 0f
                            } * sceneGate
                            val skatingProgress = if (cycle <= skateDur) {
                                (cycle / skateDur).coerceIn(0f, 1f)
                            } else {
                                0f
                            }

                            val fishingAlpha = when {
                                cycle in (skateDur - fade)..skateDur -> (cycle - (skateDur - fade)) / fade
                                cycle in skateDur..(cycleLen - fade) -> 1f
                                cycle > cycleLen - fade -> 1f - (cycle - (cycleLen - fade)) / fade
                                else -> 0f
                            } * sceneGate
                            val fishingProgress = if (cycle >= skateDur - fade) {
                                ((cycle - (skateDur - fade)) / (cycleLen - skateDur + fade)).coerceIn(0f, 1f)
                            } else {
                                0f
                            }

                            drawOverheadSkatingScene(
                                width = w,
                                height = h,
                                density = density,
                                sceneProgress = skatingProgress,
                                t = t,
                                alpha = skatingAlpha,
                                scratch = sceneScratch
                            )
                            drawOverheadFishingScene(
                                width = w,
                                height = h,
                                density = density,
                                sceneProgress = fishingProgress,
                                t = t,
                                alpha = fishingAlpha,
                                scratch = sceneScratch
                            )
                        }

                        // 4. Crisp spiderweb ice fractures snap in as ice seals shut
                        val crackAlphaScale = ((easedFreeze - 0.72f) / 0.28f).coerceIn(0f, 1f) * masterAlpha
                        if (crackAlphaScale > 0.01f) {
                            for (crack in cracks) {
                                drawLine(
                                    color = IceCrackWhite.copy(alpha = crack.alpha * crackAlphaScale),
                                    start = crack.start,
                                    end = crack.end,
                                    strokeWidth = crack.strokePx,
                                    cap = StrokeCap.Round
                                )
                            }
                        }

                        // 5. Fine drifting snow specks
                        for (d in dust) {
                            val yFrac = (d.yOffset + t * d.speed) % 1f
                            val x = ((d.xFrac * w) + sin(t * 0.9f + d.phase) * d.driftAmpDp.dp.toPx()).coerceIn(2f, w - 2f)
                            val y = yFrac * h
                            val edgeFade = when {
                                yFrac < 0.1f -> yFrac / 0.1f
                                yFrac > 0.9f -> (1f - yFrac) / 0.1f
                                else -> 1f
                            }
                            drawCircle(
                                color = IceCrackWhite.copy(alpha = d.alpha * edgeFade * masterAlpha),
                                radius = d.radiusDp.dp.toPx(),
                                center = Offset(x, y)
                            )
                        }
                    }

                    if (fullySealed) {
                        drawFrozenLayer()
                    } else {
                        clipPath(path = freezeMaskPath) {
                            drawFrozenLayer()
                        }
                        // Jagged glowing crystalline freezing rim creeping inward across the glass
                        val rimIntensity = sin(fp * PI.toFloat()).coerceIn(0f, 1f) * masterAlpha
                        drawPath(
                            path = freezeEdgePath,
                            color = FrostBloom.copy(alpha = 0.34f * rimIntensity),
                            style = crystalGlowStroke
                        )
                        drawPath(
                            path = freezeEdgePath,
                            color = CrystalFront.copy(alpha = 0.88f * rimIntensity),
                            style = crystalRimStroke
                        )
                    }

                    // 6. Delicate sweeping cool icy border hairline
                    drawRoundRect(
                        color = FrostEdgeLine.copy(alpha = 0.36f * masterAlpha),
                        topLeft = Offset(halfStroke, halfStroke),
                        size = Size(w - strokePx, h - strokePx),
                        cornerRadius = cornerRadiusObj,
                        style = borderStroke
                    )
                    val sheenX = ((t * 0.20f) % 1.6f - 0.3f) * w
                    val spread = (w * 0.26f).coerceAtLeast(100f)
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                FrostRim.copy(alpha = (if (active) 0.94f else 0.72f) * masterAlpha),
                                Color.Transparent
                            ),
                            start = Offset(sheenX - spread, 0f),
                            end = Offset(sheenX + spread, h)
                        ),
                        topLeft = Offset(halfStroke, halfStroke),
                        size = Size(w - strokePx, h - strokePx),
                        cornerRadius = cornerRadiusObj,
                        style = borderStroke
                    )
                }
            }
    ) {
        content()

        // Subtle semi-transparent top-right circular 'X' dismiss button (48.dp touch target)
        val showDismiss = !dismissed && !pausedForInput && overlayAlpha.value > 0.2f
        if (showDismiss) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(48.dp)
                    .graphicsLayer { alpha = overlayAlpha.value }
                    .clickable(onClick = { dismissed = true })
                    .testTag("dismiss_frozen_overlay"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.18f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.28f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.frozen_overlay_dismiss),
                        tint = Color.White.copy(alpha = 0.92f),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

/**
 * Generates a normalized jagged multi-harmonic radial contour so the inward
 * freeze-over front creeps organically like crystalline frost across cold glass.
 */
private fun buildOrganicFrostContour(steps: Int): FloatArray {
    val radii = FloatArray(steps)
    for (i in 0 until steps) {
        val theta = (i.toFloat() / steps) * (2f * PI.toFloat())
        val wave = 1.0f +
            0.14f * sin(theta * 3f + 0.4f) +
            0.09f * cos(theta * 7f - 1.1f) +
            0.06f * sin(theta * 13f + 2.3f) +
            0.04f * cos(theta * 21f + 0.7f) +
            0.025f * sin(theta * 31f - 0.5f)
        radii[i] = wave.coerceIn(0.68f, 1.32f)
    }
    return radii
}

private fun buildFreezeHolePaths(
    w: Float,
    h: Float,
    outerRoundRect: RoundRect,
    holeBaseRadius: Float,
    contourRadii: FloatArray,
    maskOut: Path,
    edgeOut: Path
) {
    val cx = w * 0.50f
    val cy = h * 0.50f
    val aspectX = if (w > h) 1.08f else 1.0f
    val aspectY = if (w > h) (h / w).coerceAtLeast(0.55f) * 1.18f else 1.0f
    val n = contourRadii.size

    edgeOut.reset()
    for (i in 0 until n) {
        val theta = (i.toFloat() / n) * (2f * PI.toFloat())
        val r = holeBaseRadius * contourRadii[i]
        val x = cx + cos(theta) * r * aspectX
        val y = cy + sin(theta) * r * aspectY
        if (i == 0) edgeOut.moveTo(x, y) else edgeOut.lineTo(x, y)
    }
    edgeOut.close()

    maskOut.reset()
    maskOut.fillType = PathFillType.EvenOdd
    maskOut.addRoundRect(outerRoundRect)
    maskOut.addPath(edgeOut)
}

private fun buildIceCracks(w: Float, h: Float, density: Float): List<IceCrack> {
    fun dp(v: Float): Float = v * density
    val list = mutableListOf<IceCrack>()

    fun seg(x1: Float, y1: Float, x2: Float, y2: Float, alpha: Float, strokeDp: Float = 0.85f) {
        list.add(IceCrack(Offset(x1, y1), Offset(x2, y2), alpha, dp(strokeDp)))
    }

    // Crisp upper-right spiderweb fracture
    val rx = w * 0.88f
    val ry = h * 0.22f
    seg(rx, ry, w * 0.96f, h * 0.04f, 0.58f, 0.95f)
    seg(rx, ry, w * 0.77f, h * 0.03f, 0.46f, 0.80f)
    seg(rx, ry, w * 0.97f, h * 0.40f, 0.50f, 0.80f)
    seg(rx, ry, w * 0.79f, h * 0.44f, 0.36f, 0.70f)
    seg(w * 0.83f, h * 0.12f, w * 0.75f, h * 0.20f, 0.34f, 0.65f)
    seg(w * 0.92f, h * 0.30f, w * 0.88f, h * 0.42f, 0.28f, 0.60f)

    // Delicate lower-left spiderweb fracture
    val lx = w * 0.09f
    val ly = h * 0.80f
    seg(lx, ly, w * 0.01f, h * 0.95f, 0.46f, 0.85f)
    seg(lx, ly, w * 0.03f, h * 0.62f, 0.34f, 0.70f)
    seg(lx, ly, w * 0.20f, h * 0.94f, 0.32f, 0.65f)
    seg(w * 0.06f, h * 0.71f, w * 0.15f, h * 0.77f, 0.26f, 0.60f)

    // Subtle top-left hairline fracture
    seg(w * 0.07f, h * 0.14f, w * 0.02f, h * 0.02f, 0.38f, 0.75f)
    seg(w * 0.07f, h * 0.14f, w * 0.16f, h * 0.04f, 0.26f, 0.60f)

    return list
}

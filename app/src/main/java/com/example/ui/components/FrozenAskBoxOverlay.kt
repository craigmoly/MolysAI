package com.example.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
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
private val IceBaseMid = Color(0xFF163547)
private val IceBaseGlow = Color(0xFF2B5B73)
private val FrostRim = Color(0xFFD8F0FA)
private val FrostBloom = Color(0xFFA7D8EC)
private val FrostEdgeLine = Color(0xFFBBE3F3)
private val IceCrackWhite = Color(0xFFEAF7FC)

/**
 * Full-box overhead frozen glass pond overlay covering the entire ask box:
 * - Dark navy-teal translucent pond surface with cloudy frosted perimeter blooms
 * - Crisp fractured ice cracks radiating from the corners
 * - Looping overhead ice-skating and ice-fishing scenes with long soft shadows
 * - Fine drifting snow dust and subtle cool glacier border sheen
 *
 * Pure draw-phase overlay: zero touch interception, crisp text contrast.
 */
@Composable
fun FrozenAskBoxOverlay(
    active: Boolean,
    cornerRadius: Dp = 20.dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val timeState = remember { mutableFloatStateOf(0f) }

    LaunchedEffect(active) {
        // Yield briefly so the initial window surface frame commits promptly on cold start.
        delay(120L)
        var lastNanos = 0L
        val speedScale = if (active) 1.35f else 1.0f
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
        List(18) { i ->
            val seed = (i * 59 + 23) % 100
            FrostDust(
                xFrac = ((i * 43 + 11) % 100) / 100f,
                yOffset = ((i * 61 + 17) % 100) / 100f,
                speed = 0.035f + (seed % 5) * 0.012f,
                radiusDp = 0.7f + (i % 3) * 0.45f,
                driftAmpDp = 2.5f + (i % 4) * 1.4f,
                phase = i * 1.1f,
                alpha = 0.16f + (i % 4) * 0.07f
            )
        }
    }

    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val sceneScratch = remember { FrozenSceneScratch() }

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

                // Overhead frozen pond gradient (deep navy-teal center, slightly lighter misty edges)
                val pondBgBrush = Brush.radialGradient(
                    colors = listOf(
                        IceBaseMid.copy(alpha = 0.94f),
                        IceBaseDeep.copy(alpha = 0.96f),
                        Color(0xFF07151F).copy(alpha = 0.98f)
                    ),
                    center = Offset(w * 0.48f, h * 0.55f),
                    radius = maxOf(w, h) * 0.72f
                )

                // Soft cloudy frosted rim & bokeh blooms along edges (like frosted glass)
                val topLeftFrost = Brush.radialGradient(
                    colors = listOf(FrostRim.copy(alpha = 0.28f), FrostBloom.copy(alpha = 0.08f), Color.Transparent),
                    center = Offset(w * 0.08f, h * 0.10f),
                    radius = maxOf(w, h) * 0.34f
                )
                val rightFrost = Brush.radialGradient(
                    colors = listOf(FrostRim.copy(alpha = 0.34f), IceBaseGlow.copy(alpha = 0.16f), Color.Transparent),
                    center = Offset(w * 0.94f, h * 0.58f),
                    radius = minOf(w, h) * 0.72f
                )
                val bottomMist = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, FrostBloom.copy(alpha = 0.12f), FrostRim.copy(alpha = 0.20f)),
                    startY = h * 0.68f,
                    endY = h
                )
                val topMist = Brush.verticalGradient(
                    colors = listOf(FrostRim.copy(alpha = 0.22f), FrostBloom.copy(alpha = 0.08f), Color.Transparent),
                    startY = 0f,
                    endY = h * 0.28f
                )

                // Subtle cool frosted corner bokeh circles
                val bokeh1 = Offset(w * 0.87f, h * 0.24f)
                val bokeh2 = Offset(w * 0.91f, h * 0.68f)
                val bokeh3 = Offset(w * 0.12f, h * 0.18f)

                // Prebuilt crisp radiating ice fractures in the upper-right and lower-left corners
                val cracks = buildIceCracks(w, h, density)

                // Subtle center scrim so typed prompt text & controls stay razor-sharp
                val readabilityScrim = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF06131C).copy(alpha = 0.26f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.42f, h * 0.48f),
                    radius = w * 0.45f
                )

                val borderStroke = Stroke(width = strokePx)

                onDrawWithContent {
                    val t = timeState.floatValue

                    // 1. Dark navy-teal frozen pond background
                    drawRect(brush = pondBgBrush)

                    // 2. Soft cloudy frost blooms around perimeter
                    drawRect(brush = topMist)
                    drawRect(brush = bottomMist)
                    drawRect(brush = topLeftFrost)
                    drawRect(brush = rightFrost)

                    // Soft circular glass bokeh glints near corners
                    val bokehPulse = 0.85f + 0.15f * sin(t * 1.1f)
                    drawCircle(
                        color = FrostRim.copy(alpha = 0.11f * bokehPulse),
                        radius = 12.dp.toPx(),
                        center = bokeh1
                    )
                    drawCircle(
                        color = FrostRim.copy(alpha = 0.18f * bokehPulse),
                        radius = 18.dp.toPx(),
                        center = bokeh2
                    )
                    drawCircle(
                        color = FrostBloom.copy(alpha = 0.12f * bokehPulse),
                        radius = 10.dp.toPx(),
                        center = bokeh3
                    )

                    // 3. Looping overhead transition: Skating (0..9s) <-> Fishing (9..18s)
                    val cycle = t % 18f
                    val fade = 1.6f
                    val skatingAlpha = when {
                        cycle < 9f - fade -> 1f
                        cycle < 9f -> 1f - (cycle - (9f - fade)) / fade
                        cycle > 18f - fade -> (cycle - (18f - fade)) / fade
                        else -> 0f
                    }
                    val fishingAlpha = when {
                        cycle in (9f - fade)..9f -> (cycle - (9f - fade)) / fade
                        cycle in 9f..(18f - fade) -> 1f
                        cycle > 18f - fade -> 1f - (cycle - (18f - fade)) / fade
                        else -> 0f
                    }
                    val fishingProgress = if (cycle >= 9f - fade) {
                        ((cycle - (9f - fade)) / (9f + fade)).coerceIn(0f, 1f)
                    } else {
                        0f
                    }

                    drawOverheadSkatingScene(
                        width = w,
                        height = h,
                        density = density,
                        cycle = cycle,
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

                    // 4. Subtle readability scrim directly under text input region
                    drawRect(brush = readabilityScrim)

                    // 5. Render interactive ask box controls & text razor-sharp on top
                    drawContent()

                    // 6. Crisp translucent ice cracks around outer corners (non-blocking)
                    for (crack in cracks) {
                        drawLine(
                            color = IceCrackWhite.copy(alpha = crack.alpha),
                            start = crack.start,
                            end = crack.end,
                            strokeWidth = crack.strokePx,
                            cap = StrokeCap.Round
                        )
                    }

                    // 7. Gentle fine snow dust floating over the glass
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
                            color = IceCrackWhite.copy(alpha = d.alpha * edgeFade),
                            radius = d.radiusDp.dp.toPx(),
                            center = Offset(x, y)
                        )
                    }

                    // 8. Delicate sweeping icy border hairline (no heavy white blob)
                    drawRoundRect(
                        color = FrostEdgeLine.copy(alpha = 0.34f),
                        topLeft = Offset(halfStroke, halfStroke),
                        size = Size(w - strokePx, h - strokePx),
                        cornerRadius = cornerRadiusObj,
                        style = borderStroke
                    )
                    val sheenX = ((t * 0.22f) % 1.6f - 0.3f) * w
                    val spread = (w * 0.26f).coerceAtLeast(100f)
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                FrostRim.copy(alpha = if (active) 0.92f else 0.72f),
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
    }
}

private fun buildIceCracks(w: Float, h: Float, density: Float): List<IceCrack> {
    fun dp(v: Float): Float = v * density
    val list = mutableListOf<IceCrack>()

    fun seg(x1: Float, y1: Float, x2: Float, y2: Float, alpha: Float, strokeDp: Float = 0.85f) {
        list.add(IceCrack(Offset(x1, y1), Offset(x2, y2), alpha, dp(strokeDp)))
    }

    // Upper-right spiderweb fracture (matching the crisp fractured glass corner)
    val rx = w * 0.89f
    val ry = h * 0.16f
    seg(rx, ry, w * 0.96f, h * 0.04f, 0.56f, 0.95f)
    seg(rx, ry, w * 0.78f, h * 0.03f, 0.44f, 0.8f)
    seg(rx, ry, w * 0.97f, h * 0.34f, 0.48f, 0.8f)
    seg(rx, ry, w * 0.80f, h * 0.38f, 0.34f, 0.7f)
    seg(w * 0.84f, h * 0.09f, w * 0.76f, h * 0.16f, 0.32f, 0.65f)
    seg(w * 0.93f, h * 0.25f, w * 0.89f, h * 0.36f, 0.28f, 0.6f)

    // Delicate top-left hairline crack
    val lx = w * 0.08f
    val ly = h * 0.14f
    seg(lx, ly, w * 0.02f, h * 0.02f, 0.42f, 0.8f)
    seg(lx, ly, w * 0.18f, h * 0.04f, 0.28f, 0.65f)
    seg(lx, ly, w * 0.04f, h * 0.34f, 0.30f, 0.65f)

    // Subtle lower-left corner hairline
    seg(w * 0.02f, h * 0.90f, w * 0.10f, h * 0.78f, 0.26f, 0.65f)
    seg(w * 0.06f, h * 0.84f, w * 0.15f, h * 0.93f, 0.22f, 0.6f)

    return list
}

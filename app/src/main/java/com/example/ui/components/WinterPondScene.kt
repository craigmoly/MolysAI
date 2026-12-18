package com.example.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalMolysPalette
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private data class SnowflakeSpec(
    val xFrac: Float,
    val yOffset: Float,
    val speed: Float,
    val radiusDp: Float,
    val swayAmp: Float,
    val swayFreq: Float,
    val alpha: Float
)

private data class StarSpec(
    val xFrac: Float,
    val yFrac: Float,
    val radiusDp: Float,
    val phase: Float
)

private data class PineSpec(
    val xFrac: Float,
    val heightFrac: Float,
    val widthFrac: Float
)

private data class CachedPine(
    val trunkTopLeft: Offset,
    val trunkSize: Size,
    val tiers: List<Path>,
    val snowCaps: List<Path>
)

@Composable
fun WinterPondScene(
    active: Boolean = false,
    height: Dp = 74.dp,
    modifier: Modifier = Modifier
) {
    val palette = LocalMolysPalette.current
    val timeState = remember { mutableFloatStateOf(0f) }

    LaunchedEffect(active) {
        // Yield briefly so the initial window surface frame commits promptly on cold start.
        delay(120L)
        var lastNanos = 0L
        val speedScale = if (active) 1.55f else 1.0f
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

    val snowflakes = remember {
        List(28) { i ->
            val seed = (i * 73 + 17) % 100
            SnowflakeSpec(
                xFrac = ((i * 37 + 11) % 100) / 100f,
                yOffset = ((i * 53 + 29) % 100) / 100f,
                speed = 0.08f + (seed % 5) * 0.028f,
                radiusDp = 0.9f + (i % 3) * 0.55f,
                swayAmp = 4f + (i % 4) * 2.5f,
                swayFreq = 0.8f + (i % 5) * 0.25f,
                alpha = 0.35f + (i % 4) * 0.16f
            )
        }
    }

    val stars = remember {
        List(16) { i ->
            StarSpec(
                xFrac = ((i * 61 + 7) % 96 + 2) / 100f,
                yFrac = ((i * 29 + 5) % 34 + 5) / 100f,
                radiusDp = 0.7f + (i % 3) * 0.35f,
                phase = i * 1.15f
            )
        }
    }

    val pines = remember {
        listOf(
            PineSpec(0.05f, 0.32f, 0.040f),
            PineSpec(0.09f, 0.25f, 0.032f),
            PineSpec(0.14f, 0.36f, 0.044f),
            PineSpec(0.22f, 0.22f, 0.028f),
            PineSpec(0.30f, 0.28f, 0.035f),
            PineSpec(0.56f, 0.24f, 0.030f),
            PineSpec(0.62f, 0.30f, 0.038f),
            PineSpec(0.90f, 0.29f, 0.036f),
            PineSpec(0.95f, 0.35f, 0.042f)
        )
    }

    // Reusable paths to avoid per-frame allocations while animating.
    val trailPath = remember { Path() }
    val scratchPath = remember { Path() }
    val shape = RoundedCornerShape(12.dp)
    val limeGlow = palette.limeGlow

    Spacer(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .border(1.dp, palette.accent.copy(alpha = if (active) 0.55f else 0.28f), shape)
            .semantics {
                contentDescription = "Animated winter scene with ice skaters and ice fishing"
            }
            .drawWithCache {
                val w = size.width
                val h = size.height
                val u = 1.dp.toPx()
                val horizonY = h * 0.52f

                val skyBrush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF071312), Color(0xFF0F2625), Color(0xFF1D4340)),
                    startY = 0f,
                    endY = horizonY
                )
                val pondBrush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF3A6F72), Color(0xFF28555A), Color(0xFF183A3F)),
                    startY = horizonY,
                    endY = h
                )
                val moonCenter = Offset(w * 0.44f, h * 0.20f)
                val moonHaloBrush = Brush.radialGradient(
                    colors = listOf(limeGlow.copy(alpha = if (active) 0.28f else 0.16f), Color.Transparent),
                    center = moonCenter,
                    radius = 22f * u
                )
                val hillPath = Path().apply {
                    moveTo(0f, horizonY)
                    cubicTo(w * 0.18f, horizonY - h * 0.22f, w * 0.35f, horizonY - h * 0.08f, w * 0.52f, horizonY - h * 0.18f)
                    cubicTo(w * 0.70f, horizonY - h * 0.26f, w * 0.86f, horizonY - h * 0.10f, w, horizonY - h * 0.16f)
                    lineTo(w, horizonY + 2f)
                    lineTo(0f, horizonY + 2f)
                    close()
                }
                val snowRim = Path().apply {
                    moveTo(0f, horizonY)
                    quadraticTo(w * 0.28f, horizonY - 4f * u, w * 0.56f, horizonY + 1f * u)
                    quadraticTo(w * 0.80f, horizonY - 5f * u, w, horizonY + 1f * u)
                    lineTo(w, horizonY + 4f * u)
                    lineTo(0f, horizonY + 4f * u)
                    close()
                }
                val cachedPines = pines.map { pine ->
                    buildCachedPine(
                        baseX = w * pine.xFrac,
                        baseY = horizonY + u,
                        treeH = h * pine.heightFrac,
                        treeW = w * pine.widthFrac,
                        u = u
                    )
                }

                val hutW = 24f * u
                val hutH = 18f * u
                val hutX = w * 0.70f - hutW * 0.5f
                val hutY = horizonY - hutH + 3f * u
                val roofPath = Path().apply {
                    moveTo(hutX - 2.5f * u, hutY + 2f * u)
                    lineTo(hutX + hutW * 0.5f, hutY - 6f * u)
                    lineTo(hutX + hutW + 2.5f * u, hutY + 2f * u)
                    close()
                }
                val hutGlowBrush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFFC966).copy(alpha = 0.34f), Color.Transparent),
                    center = Offset(hutX + hutW * 0.5f, horizonY + 8f * u),
                    radius = 22f * u
                )
                val anglerX = w * 0.80f
                val iceY = horizonY + (h - horizonY) * 0.56f
                val parkaPath = Path().apply {
                    moveTo(anglerX - 3.2f * u, iceY - 12.5f * u)
                    lineTo(anglerX + 2.8f * u, iceY - 12.5f * u)
                    lineTo(anglerX + 4.2f * u, iceY - 4.5f * u)
                    lineTo(anglerX - 3.8f * u, iceY - 4.5f * u)
                    close()
                }
                val trailStroke = Stroke(width = u, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val rodStroke = Stroke(width = 1.4f * u, cap = StrokeCap.Round)
                val scarfStroke = Stroke(width = 1.6f * u, cap = StrokeCap.Round)
                val rippleStroke = Stroke(width = 0.9f * u)

                onDrawBehind {
                    val t = timeState.floatValue

                    // 1. Sky
                    drawRect(brush = skyBrush, size = Size(w, horizonY + 2f))

                    // 2. Twinkling stars
                    val starPeak = if (active) 0.95f else 0.72f
                    stars.forEach { star ->
                        val twinkle = 0.35f + 0.65f * ((sin(t * 2.1f + star.phase) + 1f) * 0.5f)
                        drawCircle(
                            color = Color(0xFFE6FFF5).copy(alpha = twinkle * starPeak),
                            radius = star.radiusDp * u,
                            center = Offset(w * star.xFrac, h * star.yFrac)
                        )
                    }

                    // 3. Crescent moon
                    drawCircle(brush = moonHaloBrush, radius = 22f * u, center = moonCenter)
                    drawCircle(color = Color(0xFFE8F6EA), radius = 5.5f * u, center = moonCenter)
                    drawCircle(
                        color = Color(0xFF0D2120),
                        radius = 4.6f * u,
                        center = Offset(moonCenter.x + 2.2f * u, moonCenter.y - 1.2f * u)
                    )

                    // 4. Distant snowy hills & bank
                    drawPath(path = hillPath, color = Color(0xFF1A3A3A))
                    drawPath(path = snowRim, color = Color(0xFFBBDCD8).copy(alpha = 0.78f))

                    // 5. Snow-dusted pine trees
                    cachedPines.forEach { pine ->
                        drawRect(color = Color(0xFF142423), topLeft = pine.trunkTopLeft, size = pine.trunkSize)
                        for (tier in 0..2) {
                            drawPath(pine.tiers[tier], color = if (tier == 2) Color(0xFF164336) else Color(0xFF103128))
                            drawPath(pine.snowCaps[tier], color = Color(0xFFCFE8E4).copy(alpha = 0.72f))
                        }
                    }

                    // 6. Frozen pond & sweeping sheen
                    drawRect(brush = pondBrush, topLeft = Offset(0f, horizonY), size = Size(w, h - horizonY))
                    val sheenProgress = (t * 0.22f) % 1.4f - 0.2f
                    val sheenX = w * sheenProgress
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color(0xFFB8FFF0).copy(alpha = if (active) 0.22f else 0.13f),
                                Color.Transparent
                            ),
                            start = Offset(sheenX - w * 0.14f, horizonY),
                            end = Offset(sheenX + w * 0.14f, h)
                        ),
                        topLeft = Offset(0f, horizonY),
                        size = Size(w, h - horizonY)
                    )

                    // 7. Cozy ice-fishing shanty
                    val windowGlow = 0.75f + 0.25f * sin(t * 3.1f)
                    drawOval(
                        brush = hutGlowBrush,
                        topLeft = Offset(hutX - 8f * u, horizonY - 2f * u),
                        size = Size(hutW + 16f * u, 18f * u),
                        alpha = windowGlow
                    )
                    drawRoundRect(
                        color = Color(0xFF2B3F3D),
                        topLeft = Offset(hutX, hutY),
                        size = Size(hutW, hutH),
                        cornerRadius = CornerRadius(2f * u, 2f * u)
                    )
                    drawPath(roofPath, color = Color(0xFFD5EBE8))
                    drawRoundRect(
                        color = Color(0xFFFFD173).copy(alpha = windowGlow),
                        topLeft = Offset(hutX + hutW * 0.30f, hutY + hutH * 0.30f),
                        size = Size(hutW * 0.40f, hutH * 0.34f),
                        cornerRadius = CornerRadius(u, u)
                    )

                    // 8. Skate carve trails
                    val skateCenterX = w * 0.32f
                    val skateCenterY = horizonY + (h - horizonY) * 0.54f
                    val skateRx = w * 0.21f
                    val skateRy = (h - horizonY) * 0.24f
                    drawSkateTrails(skateCenterX, skateCenterY, skateRx, skateRy, u, t, trailPath, trailStroke)

                    // 9. Two depth-sorted figure-eight ice skaters
                    val p1 = t * 0.95f
                    val s1x = skateCenterX + cos(p1) * skateRx
                    val s1y = skateCenterY + sin(p1 * 2f) * skateRy * 0.65f
                    val s1Dir = if (-sin(p1) >= 0f) 1f else -1f

                    val p2 = t * 0.95f + PI.toFloat() * 0.92f
                    val s2x = skateCenterX + cos(p2) * (skateRx * 0.88f)
                    val s2y = skateCenterY + sin(p2 * 2f) * (skateRy * 0.65f) + 2f * u
                    val s2Dir = if (-sin(p2) >= 0f) 1f else -1f

                    if (s1y < s2y) {
                        drawSkater(s1x, s1y, s1Dir, t, u, Color(0xFF28B568), Color(0xFFB5FF6E), Color(0xFFE7F5EE), scratchPath, scarfStroke)
                        drawSkater(s2x, s2y, s2Dir, t + 1.4f, u, Color(0xFFD95B66), Color(0xFFFFD173), Color(0xFFF6ECE8), scratchPath, scarfStroke)
                    } else {
                        drawSkater(s2x, s2y, s2Dir, t + 1.4f, u, Color(0xFFD95B66), Color(0xFFFFD173), Color(0xFFF6ECE8), scratchPath, scarfStroke)
                        drawSkater(s1x, s1y, s1Dir, t, u, Color(0xFF28B568), Color(0xFFB5FF6E), Color(0xFFE7F5EE), scratchPath, scarfStroke)
                    }

                    // 10. Ice-fishing angler, cut hole, bobber, ripples, jumping fish
                    drawIceFishingScene(
                        anglerX = anglerX,
                        iceY = iceY,
                        holeX = w * 0.89f,
                        t = t,
                        u = u,
                        accentColor = limeGlow,
                        parkaPath = parkaPath,
                        scratchPath = scratchPath,
                        rodStroke = rodStroke,
                        rippleStroke = rippleStroke
                    )

                    // 11. Drifting snowflakes
                    if (w > 0f) {
                        snowflakes.forEach { flake ->
                            val yFrac = (flake.yOffset + t * flake.speed) % 1f
                            val rawX = w * flake.xFrac + sin(t * flake.swayFreq + flake.yOffset * 10f) * flake.swayAmp
                            val x = ((rawX % w) + w) % w
                            drawCircle(
                                color = Color.White.copy(alpha = flake.alpha),
                                radius = flake.radiusDp * u,
                                center = Offset(x, yFrac * h)
                            )
                        }
                    }
                }
            }
    )
}

private fun buildCachedPine(
    baseX: Float,
    baseY: Float,
    treeH: Float,
    treeW: Float,
    u: Float
): CachedPine {
    val trunkW = (treeW * 0.16f).coerceAtLeast(1.5f * u)
    val tiers = ArrayList<Path>(3)
    val snowCaps = ArrayList<Path>(3)
    for (tier in 0..2) {
        val tierBottom = baseY - treeH * (0.14f + tier * 0.24f)
        val tierTop = baseY - treeH * (0.50f + tier * 0.24f)
        val halfW = treeW * (0.58f - tier * 0.12f)
        tiers.add(
            Path().apply {
                moveTo(baseX, tierTop)
                lineTo(baseX - halfW, tierBottom)
                lineTo(baseX + halfW, tierBottom)
                close()
            }
        )
        snowCaps.add(
            Path().apply {
                moveTo(baseX, tierTop)
                lineTo(baseX - halfW * 0.45f, tierTop + (tierBottom - tierTop) * 0.36f)
                lineTo(baseX, tierTop + (tierBottom - tierTop) * 0.26f)
                lineTo(baseX + halfW * 0.45f, tierTop + (tierBottom - tierTop) * 0.36f)
                close()
            }
        )
    }
    return CachedPine(
        trunkTopLeft = Offset(baseX - trunkW * 0.5f, baseY - treeH * 0.18f),
        trunkSize = Size(trunkW, treeH * 0.2f),
        tiers = tiers,
        snowCaps = snowCaps
    )
}

private fun DrawScope.drawSkateTrails(
    cx: Float,
    cy: Float,
    rx: Float,
    ry: Float,
    u: Float,
    t: Float,
    path: Path,
    stroke: Stroke
) {
    for (trailIdx in 0..1) {
        val offsetPhase = if (trailIdx == 0) 0f else PI.toFloat() * 0.92f
        val scaleX = if (trailIdx == 0) rx else rx * 0.88f
        val yShift = if (trailIdx == 0) 0f else 2f * u
        path.reset()
        val samples = 24
        for (i in 0..samples) {
            val ph = t * 0.95f + offsetPhase - (samples - i) * 0.08f
            val x = cx + cos(ph) * scaleX
            val y = cy + sin(ph * 2f) * ry * 0.65f + yShift
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path = path, color = Color(0xFFD6FFF6).copy(alpha = 0.28f), style = stroke)
    }
}

private fun DrawScope.drawSkater(
    x: Float,
    y: Float,
    dir: Float,
    t: Float,
    u: Float,
    coatColor: Color,
    scarfColor: Color,
    hatColor: Color,
    scratchPath: Path,
    scarfStroke: Stroke
) {
    val stride = sin(t * 5.2f)
    val bob = abs(cos(t * 5.2f)) * 0.9f * u
    val bodyY = y - bob

    drawOval(
        color = Color(0xFF0A1D21).copy(alpha = 0.42f),
        topLeft = Offset(x - 6f * u, y - 1.5f * u),
        size = Size(12f * u, 3f * u)
    )

    val legSwing = stride * 3.5f * u
    val hipY = bodyY - 5.5f * u
    drawLine(
        color = Color(0xFF122026),
        start = Offset(x - dir * 0.5f * u, hipY),
        end = Offset(x + legSwing, bodyY - 0.6f * u),
        strokeWidth = 1.7f * u,
        cap = StrokeCap.Round
    )
    drawLine(
        color = Color(0xFF122026),
        start = Offset(x + dir * 0.5f * u, hipY),
        end = Offset(x - legSwing, bodyY - 0.6f * u),
        strokeWidth = 1.7f * u,
        cap = StrokeCap.Round
    )
    drawLine(
        color = Color(0xFFE3F7F5),
        start = Offset(x + legSwing - 1.8f * u, bodyY),
        end = Offset(x + legSwing + 2.2f * u, bodyY),
        strokeWidth = 0.9f * u,
        cap = StrokeCap.Round
    )
    drawLine(
        color = Color(0xFFE3F7F5),
        start = Offset(x - legSwing - 1.8f * u, bodyY),
        end = Offset(x - legSwing + 2.2f * u, bodyY),
        strokeWidth = 0.9f * u,
        cap = StrokeCap.Round
    )

    val shoulderX = x + dir * 1.4f * u
    val shoulderY = bodyY - 11.5f * u
    scratchPath.reset()
    scratchPath.moveTo(shoulderX - 2.3f * u, shoulderY)
    scratchPath.lineTo(shoulderX + 2.3f * u, shoulderY)
    scratchPath.lineTo(x + 3.2f * u, hipY + 0.5f * u)
    scratchPath.lineTo(x - 3.2f * u, hipY + 0.5f * u)
    scratchPath.close()
    drawPath(scratchPath, color = coatColor)

    val wave = sin(t * 7.5f) * 1.8f * u
    scratchPath.reset()
    scratchPath.moveTo(shoulderX, shoulderY + 0.4f * u)
    scratchPath.quadraticTo(
        shoulderX - dir * 5f * u,
        shoulderY - 0.8f * u + wave * 0.5f,
        shoulderX - dir * 9.5f * u,
        shoulderY + 1.0f * u + wave
    )
    drawPath(path = scratchPath, color = scarfColor, style = scarfStroke)

    drawLine(
        color = coatColor,
        start = Offset(shoulderX, shoulderY + 1.2f * u),
        end = Offset(shoulderX + dir * 4.5f * u, shoulderY + 2.8f * u - stride * u),
        strokeWidth = 1.5f * u,
        cap = StrokeCap.Round
    )

    val headCenter = Offset(shoulderX + dir * 0.4f * u, shoulderY - 2.6f * u)
    drawCircle(color = Color(0xFFF3D5C1), radius = 2.5f * u, center = headCenter)
    drawArc(
        color = hatColor,
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = true,
        topLeft = Offset(headCenter.x - 2.6f * u, headCenter.y - 2.8f * u),
        size = Size(5.2f * u, 4.2f * u)
    )
    drawCircle(
        color = scarfColor,
        radius = 1.0f * u,
        center = Offset(headCenter.x - dir * 0.6f * u, headCenter.y - 3.3f * u)
    )
}

private fun DrawScope.drawIceFishingScene(
    anglerX: Float,
    iceY: Float,
    holeX: Float,
    t: Float,
    u: Float,
    accentColor: Color,
    parkaPath: Path,
    scratchPath: Path,
    rodStroke: Stroke,
    rippleStroke: Stroke
) {
    val cycle = t % 8f
    val biting = cycle in 5.2f..6.2f
    val jumping = cycle in 6.2f..7.2f
    val jumpT = if (jumping) (cycle - 6.2f) else 0f
    val jigOffset = when {
        biting -> sin(t * 24f) * 2.2f * u
        jumping -> -2.8f * u
        else -> sin(t * 2.6f) * 1.1f * u
    }

    drawOval(
        color = Color(0xFFD5EBE8).copy(alpha = 0.72f),
        topLeft = Offset(holeX - 8.5f * u, iceY - 3.2f * u),
        size = Size(17f * u, 6.4f * u)
    )
    drawOval(
        color = Color(0xFF0A242D),
        topLeft = Offset(holeX - 6.8f * u, iceY - 2.2f * u),
        size = Size(13.6f * u, 4.4f * u)
    )
    drawOval(
        color = Color(0xFF47C7BE).copy(alpha = 0.35f),
        topLeft = Offset(holeX - 4.8f * u, iceY - 1.3f * u),
        size = Size(9.6f * u, 2.6f * u)
    )

    if (biting || jumping) {
        val ripplePhase = if (biting) (cycle - 5.2f) else (cycle - 6.2f)
        val rScale = 1f + (ripplePhase % 0.6f) * 1.4f
        drawOval(
            color = Color(0xFFDFFCF7).copy(alpha = (0.7f - (ripplePhase % 0.6f)).coerceAtLeast(0f)),
            topLeft = Offset(holeX - 5.5f * u * rScale, iceY - 1.8f * u * rScale),
            size = Size(11f * u * rScale, 3.6f * u * rScale),
            style = rippleStroke
        )
    }

    // Wooden stool
    drawLine(
        color = Color(0xFF7B573A),
        start = Offset(anglerX - 3f * u, iceY - 4.2f * u),
        end = Offset(anglerX + 3f * u, iceY - 4.2f * u),
        strokeWidth = 1.6f * u,
        cap = StrokeCap.Round
    )
    drawLine(
        color = Color(0xFF5D4029),
        start = Offset(anglerX - 2.2f * u, iceY - 4.2f * u),
        end = Offset(anglerX - 3.2f * u, iceY),
        strokeWidth = 1.2f * u
    )
    drawLine(
        color = Color(0xFF5D4029),
        start = Offset(anglerX + 2.2f * u, iceY - 4.2f * u),
        end = Offset(anglerX + 3.2f * u, iceY),
        strokeWidth = 1.2f * u
    )

    // Seated angler
    drawLine(
        color = Color(0xFF1C2D33),
        start = Offset(anglerX + 1.5f * u, iceY - 5f * u),
        end = Offset(anglerX + 6f * u, iceY - 0.5f * u),
        strokeWidth = 2.0f * u,
        cap = StrokeCap.Round
    )
    drawPath(parkaPath, color = Color(0xFF427AA1))
    val headCenter = Offset(anglerX + 0.5f * u, iceY - 15.0f * u)
    drawCircle(color = Color(0xFFF3D5C1), radius = 2.5f * u, center = headCenter)
    drawArc(
        color = Color(0xFFD95B66),
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = true,
        topLeft = Offset(headCenter.x - 2.7f * u, headCenter.y - 2.7f * u),
        size = Size(5.4f * u, 4.2f * u)
    )
    drawCircle(
        color = Color.White,
        radius = 1.0f * u,
        center = Offset(headCenter.x - 0.5f * u, headCenter.y - 3.2f * u)
    )

    // Flexing fishing rod
    val handX = anglerX + 4.5f * u
    val handY = iceY - 9.5f * u
    val rodTipX = holeX - 0.5f * u
    val rodTipY = iceY - 17.5f * u + jigOffset + if (biting) 3.5f * u else 0f
    scratchPath.reset()
    scratchPath.moveTo(handX, handY)
    scratchPath.quadraticTo((handX + rodTipX) * 0.5f + 2f * u, rodTipY - 4f * u, rodTipX, rodTipY)
    drawPath(path = scratchPath, color = Color(0xFFCFA77B), style = rodStroke)

    val bobberY = iceY + (if (biting) 1.5f * u else 0f) + sin(t * 3.8f) * 0.6f * u
    drawLine(
        color = Color(0xFFD8F6F2).copy(alpha = 0.78f),
        start = Offset(rodTipX, rodTipY),
        end = Offset(holeX, if (jumping) iceY - sin(jumpT * PI.toFloat()) * 13f * u else bobberY),
        strokeWidth = 0.75f * u
    )

    if (!jumping) {
        drawCircle(color = Color(0xFFE85258), radius = 1.7f * u, center = Offset(holeX, bobberY - 0.6f * u))
        drawCircle(color = Color.White, radius = 1.1f * u, center = Offset(holeX, bobberY + 0.3f * u))
    } else {
        val arcY = iceY - sin(jumpT * PI.toFloat()) * 13.5f * u
        val fishX = holeX + cos(jumpT * PI.toFloat()) * 2.5f * u
        drawOval(
            color = Color(0xFFA9EFE0),
            topLeft = Offset(fishX - 3.6f * u, arcY - 1.9f * u),
            size = Size(7.2f * u, 3.8f * u)
        )
        scratchPath.reset()
        scratchPath.moveTo(fishX - 3.2f * u, arcY)
        scratchPath.lineTo(fishX - 5.6f * u, arcY - 2.0f * u)
        scratchPath.lineTo(fishX - 5.6f * u, arcY + 2.0f * u)
        scratchPath.close()
        drawPath(scratchPath, color = accentColor.copy(alpha = 0.9f))
        for (d in -1..1) {
            val dropX = holeX + d * (2.5f + jumpT * 5f) * u
            val dropY = iceY - (4f + (1f - jumpT) * 5f) * u
            drawCircle(
                color = Color(0xFFE6FFF9).copy(alpha = (1f - jumpT).coerceAtLeast(0f)),
                radius = 0.9f * u,
                center = Offset(dropX, dropY)
            )
        }
    }
}

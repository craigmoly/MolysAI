package com.example.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private val IceCarveBright = Color(0xFFE6F4FA)
private val IceCarveSoft = Color(0xFF9AC9DC)
private val IceShadowDeep = Color(0xFF040D14)
private val PondHoleDeep = Color(0xFF061621)
private val PondHoleRim = Color(0xFFCDE9F5)
private val WaterCyan = Color(0xFF67E8F9)
private val WarmLantern = Color(0xFFFBBF24)
private val TackleRed = Color(0xFFDC4C4C)
private val SkaterCoatA = Color(0xFF8B3A3A)
private val SkaterHatA = Color(0xFFE8C8A9)
private val SkaterCoatB = Color(0xFF2E4E5E)
private val SkaterHatB = Color(0xFFDCEBF2)
private val AnglerCoat = Color(0xFFB45309)
private val AnglerHat = Color(0xFFE05252)
private val FishSilver = Color(0xFFBAE6FD)
private val FishShade = Color(0xFF38BDF8)

internal class FrozenSceneScratch {
    val path = Path()
    val path2 = Path()
    val trail = Path()
}

/**
 * Overhead bird's-eye ice skating scene matching a frozen glass pond look:
 * - Two miniature top-down skaters gliding on intersecting curved arcs
 * - Long soft directional sunlight shadows angled toward the upper-left
 * - Faint persistent carved skate-blade tracks trailing across the ice
 */
internal fun DrawScope.drawOverheadSkatingScene(
    width: Float,
    height: Float,
    density: Float,
    cycle: Float,
    t: Float,
    alpha: Float,
    scratch: FrozenSceneScratch
) {
    if (alpha <= 0.01f) return
    fun dp(v: Float): Float = v * density

    // Faint ambient figure-8 etchings already scratched into the ice
    scratch.trail.reset()
    scratch.trail.moveTo(width * 0.14f, height * 0.34f)
    scratch.trail.cubicTo(
        width * 0.30f, height * 0.12f,
        width * 0.44f, height * 0.88f,
        width * 0.62f, height * 0.62f
    )
    scratch.trail.cubicTo(
        width * 0.72f, height * 0.46f,
        width * 0.80f, height * 0.78f,
        width * 0.90f, height * 0.40f
    )
    drawPath(
        path = scratch.trail,
        color = IceCarveSoft.copy(alpha = 0.22f * alpha),
        style = Stroke(width = dp(0.75f), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    scratch.trail.reset()
    scratch.trail.moveTo(width * 0.08f, height * 0.76f)
    scratch.trail.cubicTo(
        width * 0.26f, height * 0.56f,
        width * 0.46f, height * 0.22f,
        width * 0.66f, height * 0.42f
    )
    scratch.trail.cubicTo(
        width * 0.76f, height * 0.52f,
        width * 0.82f, height * 0.28f,
        width * 0.92f, height * 0.22f
    )
    drawPath(
        path = scratch.trail,
        color = IceCarveBright.copy(alpha = 0.18f * alpha),
        style = Stroke(width = dp(0.65f), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    // Smooth looping parametric paths for Skater A & Skater B
    val pA = (cycle * 0.13f) % 1f
    val (xA, yA, dxA, dyA) = skatePathA(width, height, pA)
    val (xB, yB, dxB, dyB) = skatePathB(width, height, (pA + 0.37f) % 1f)

    // Trailing double skate-blade carve marks behind Skater A
    drawTrailingBladeMarks(
        alpha = alpha,
        density = density,
        steps = 22,
        startP = pA,
        stepSize = 0.0085f,
        color = IceCarveBright,
        scratch = scratch
    ) { p ->
        val pt = skatePathA(width, height, p)
        Offset(pt.x, pt.y)
    }

    // Trailing double skate-blade carve marks behind Skater B
    drawTrailingBladeMarks(
        alpha = alpha * 0.9f,
        density = density,
        steps = 18,
        startP = (pA + 0.37f) % 1f,
        stepSize = 0.0085f,
        color = IceCarveSoft,
        scratch = scratch
    ) { p ->
        val pt = skatePathB(width, height, p)
        Offset(pt.x, pt.y)
    }

    val angleA = atan2(dyA, dxA) * (180f / PI.toFloat())
    val angleB = atan2(dyB, dxB) * (180f / PI.toFloat())

    // Draw both miniature overhead skaters with long low-angle shadows
    drawOverheadSkater(
        center = Offset(xA, yA),
        headingDeg = angleA,
        stridePhase = t * 4.4f,
        coat = SkaterCoatA,
        hat = SkaterHatA,
        alpha = alpha,
        density = density,
        scaleFactor = 1.0f
    )
    drawOverheadSkater(
        center = Offset(xB, yB),
        headingDeg = angleB,
        stridePhase = t * 4.0f + 1.8f,
        coat = SkaterCoatB,
        hat = SkaterHatB,
        alpha = alpha,
        density = density,
        scaleFactor = 0.94f
    )
}

private data class PathSample(val x: Float, val y: Float, val dx: Float, val dy: Float)

private fun skatePathA(w: Float, h: Float, pRaw: Float): PathSample {
    val p = ((pRaw % 1f) + 1f) % 1f
    val a = p * (2f * PI.toFloat())
    val cx = w * 0.42f
    val cy = h * 0.56f
    val rx = w * 0.25f
    val ry = h * 0.26f
    val x = cx + cos(a) * rx
    val y = cy + sin(2f * a) * ry * 0.55f + sin(a) * ry * 0.42f
    val dx = -sin(a) * rx
    val dy = 2f * cos(2f * a) * ry * 0.55f + cos(a) * ry * 0.42f
    return PathSample(x, y, dx, dy)
}

private fun skatePathB(w: Float, h: Float, pRaw: Float): PathSample {
    val p = ((pRaw % 1f) + 1f) % 1f
    val a = p * (2f * PI.toFloat())
    val cx = w * 0.62f
    val cy = h * 0.52f
    val rx = w * 0.22f
    val ry = h * 0.25f
    val x = cx + sin(a) * rx
    val y = cy + cos(a) * ry * 0.85f
    val dx = cos(a) * rx
    val dy = -sin(a) * ry * 0.85f
    return PathSample(x, y, dx, dy)
}

private fun DrawScope.drawTrailingBladeMarks(
    alpha: Float,
    density: Float,
    steps: Int,
    startP: Float,
    stepSize: Float,
    color: Color,
    scratch: FrozenSceneScratch,
    sampler: (Float) -> Offset
) {
    val dp = density
    scratch.trail.reset()
    val first = sampler(startP)
    scratch.trail.moveTo(first.x, first.y)
    for (i in 1..steps) {
        val pt = sampler(startP - i * stepSize)
        scratch.trail.lineTo(pt.x, pt.y)
    }
    drawPath(
        path = scratch.trail,
        color = color.copy(alpha = 0.52f * alpha),
        style = Stroke(width = 1.0f * dp, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    // Faint outer parallel skate etch
    scratch.path2.reset()
    val offset = 2.0f * dp
    scratch.path2.moveTo(first.x + offset, first.y - offset * 0.5f)
    for (i in 1..steps) {
        val pt = sampler(startP - i * stepSize)
        scratch.path2.lineTo(pt.x + offset, pt.y - offset * 0.5f)
    }
    drawPath(
        path = scratch.path2,
        color = color.copy(alpha = 0.28f * alpha),
        style = Stroke(width = 0.65f * dp, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

private fun DrawScope.drawOverheadSkater(
    center: Offset,
    headingDeg: Float,
    stridePhase: Float,
    coat: Color,
    hat: Color,
    alpha: Float,
    density: Float,
    scaleFactor: Float
) {
    fun dp(v: Float): Float = v * density * scaleFactor
    val swing = sin(stridePhase)

    // Long soft directional shadow cast toward top-left (sun from bottom-right)
    drawLine(
        brush = Brush.linearGradient(
            colors = listOf(
                IceShadowDeep.copy(alpha = 0.48f * alpha),
                IceShadowDeep.copy(alpha = 0.20f * alpha),
                Color.Transparent
            ),
            start = center,
            end = Offset(center.x - dp(26f), center.y - dp(30f))
        ),
        start = center,
        end = Offset(center.x - dp(24f), center.y - dp(28f)),
        strokeWidth = dp(5.8f),
        cap = StrokeCap.Round
    )

    // Subtle crisp dark contact ellipse beneath skates
    drawOval(
        color = IceShadowDeep.copy(alpha = 0.42f * alpha),
        topLeft = Offset(center.x - dp(4.2f), center.y - dp(2.4f)),
        size = Size(dp(8.4f), dp(4.8f))
    )

    rotate(degrees = headingDeg, pivot = center) {
        // Outstretched legs + silver blade glint
        drawLine(
            color = IceCarveBright.copy(alpha = 0.90f * alpha),
            start = Offset(center.x - dp(1.0f), center.y - dp(2.0f)),
            end = Offset(center.x - dp(5.0f) - swing * dp(1.8f), center.y - dp(3.0f)),
            strokeWidth = dp(1.0f),
            cap = StrokeCap.Round
        )
        drawLine(
            color = IceCarveBright.copy(alpha = 0.90f * alpha),
            start = Offset(center.x + dp(0.5f), center.y + dp(2.0f)),
            end = Offset(center.x + dp(4.2f) + swing * dp(1.8f), center.y + dp(2.8f)),
            strokeWidth = dp(1.0f),
            cap = StrokeCap.Round
        )

        // Arms extended for balance (seen from overhead)
        drawLine(
            color = coat.copy(alpha = 0.95f * alpha),
            start = Offset(center.x, center.y - dp(5.2f) - swing * dp(1.2f)),
            end = Offset(center.x + dp(1.4f), center.y + dp(5.2f) + swing * dp(1.2f)),
            strokeWidth = dp(2.4f),
            cap = StrokeCap.Round
        )
        // Tiny gloved hands
        drawCircle(
            color = hat.copy(alpha = 0.9f * alpha),
            radius = dp(1.2f),
            center = Offset(center.x, center.y - dp(5.5f) - swing * dp(1.2f))
        )
        drawCircle(
            color = hat.copy(alpha = 0.9f * alpha),
            radius = dp(1.2f),
            center = Offset(center.x + dp(1.4f), center.y + dp(5.5f) + swing * dp(1.2f))
        )

        // Coat shoulders viewed from directly above
        drawOval(
            color = coat.copy(alpha = alpha),
            topLeft = Offset(center.x - dp(3.6f), center.y - dp(4.4f)),
            size = Size(dp(7.2f), dp(8.8f))
        )

        // Knit beanie crown + soft highlight dot
        drawCircle(
            color = hat.copy(alpha = alpha),
            radius = dp(2.6f),
            center = Offset(center.x + dp(0.6f), center.y)
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.65f * alpha),
            radius = dp(1.0f),
            center = Offset(center.x + dp(1.3f), center.y - dp(0.7f))
        )
    }
}

/**
 * Overhead bird's-eye ice fishing scene matching the same frozen pond realism:
 * - Carved dark-teal circular ice hole surrounded by chipped frosty shavings
 * - Tiny seated angler with long directional shadow, tackle box, warm lantern
 * - Flexing rod over the hole, ripples, tug, and a gleaming leaping fish
 */
internal fun DrawScope.drawOverheadFishingScene(
    width: Float,
    height: Float,
    density: Float,
    sceneProgress: Float,
    t: Float,
    alpha: Float,
    scratch: FrozenSceneScratch
) {
    if (alpha <= 0.01f) return
    fun dp(v: Float): Float = v * density

    val holeCenter = Offset(width * 0.57f, height * 0.55f)
    val anglerCenter = Offset(width * 0.42f, height * 0.57f)
    val boxCenter = Offset(width * 0.34f, height * 0.44f)
    val lanternCenter = Offset(width * 0.47f, height * 0.36f)

    // Faint curved walking tracks leading to the fishing spot
    scratch.trail.reset()
    scratch.trail.moveTo(width * 0.14f, height * 0.80f)
    scratch.trail.quadraticTo(width * 0.28f, height * 0.68f, anglerCenter.x - dp(6f), anglerCenter.y + dp(2f))
    drawPath(
        path = scratch.trail,
        color = IceCarveSoft.copy(alpha = 0.22f * alpha),
        style = Stroke(width = dp(0.8f), cap = StrokeCap.Round)
    )

    // Soft warm lantern glow across the dark ice
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                WarmLantern.copy(alpha = (0.28f + 0.05f * sin(t * 5.2f)) * alpha),
                Color.Transparent
            ),
            center = lanternCenter,
            radius = dp(28f)
        ),
        radius = dp(28f),
        center = lanternCenter
    )
    drawCircle(
        color = Color(0xFFFFF7D6).copy(alpha = 0.92f * alpha),
        radius = dp(2.2f),
        center = lanternCenter
    )

    // Tiny red tackle box + soft shadow
    drawLine(
        color = IceShadowDeep.copy(alpha = 0.35f * alpha),
        start = boxCenter,
        end = Offset(boxCenter.x - dp(10f), boxCenter.y - dp(12f)),
        strokeWidth = dp(5.5f),
        cap = StrokeCap.Round
    )
    drawOval(
        color = TackleRed.copy(alpha = 0.88f * alpha),
        topLeft = Offset(boxCenter.x - dp(3.8f), boxCenter.y - dp(2.6f)),
        size = Size(dp(7.6f), dp(5.2f))
    )

    // Chipped bright ice shavings halo around the circular hole
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                PondHoleRim.copy(alpha = 0.52f * alpha),
                IceCarveSoft.copy(alpha = 0.22f * alpha),
                Color.Transparent
            ),
            center = holeCenter,
            radius = dp(17f)
        ),
        radius = dp(17f),
        center = holeCenter
    )
    // Carved dark ice hole opening
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                PondHoleDeep.copy(alpha = 0.95f * alpha),
                Color(0xFF0E3A53).copy(alpha = 0.88f * alpha)
            ),
            center = holeCenter,
            radius = dp(8.5f)
        ),
        radius = dp(8.5f),
        center = holeCenter
    )
    drawCircle(
        color = PondHoleRim.copy(alpha = 0.65f * alpha),
        radius = dp(8.8f),
        center = holeCenter,
        style = Stroke(width = dp(1.1f))
    )

    // Ripples spreading in the hole
    val biting = sceneProgress in 0.38f..0.54f
    val catching = sceneProgress in 0.54f..0.80f
    val ripplePhase = (t * (if (biting || catching) 2.2f else 0.9f)) % 1f
    drawCircle(
        color = WaterCyan.copy(alpha = 0.58f * (1f - ripplePhase) * alpha),
        radius = dp(2.0f + ripplePhase * 6.4f),
        center = holeCenter,
        style = Stroke(width = dp(0.85f))
    )

    // Long directional shadow for the seated angler
    drawLine(
        brush = Brush.linearGradient(
            colors = listOf(
                IceShadowDeep.copy(alpha = 0.50f * alpha),
                IceShadowDeep.copy(alpha = 0.22f * alpha),
                Color.Transparent
            ),
            start = anglerCenter,
            end = Offset(anglerCenter.x - dp(25f), anglerCenter.y - dp(28f))
        ),
        start = anglerCenter,
        end = Offset(anglerCenter.x - dp(23f), anglerCenter.y - dp(26f)),
        strokeWidth = dp(7.4f),
        cap = StrokeCap.Round
    )

    // Fishing rod reaching from angler right over the ice hole
    val flex = when {
        biting -> sin(t * 22f) * dp(2.4f) + dp(3.0f)
        catching -> -dp(3.5f)
        else -> sin(t * 2.1f) * dp(0.9f)
    }
    val rodStart = Offset(anglerCenter.x + dp(3.5f), anglerCenter.y - dp(0.5f))
    val rodTip = Offset(holeCenter.x - dp(1.5f), holeCenter.y - dp(1.0f) + flex)
    scratch.path.reset()
    scratch.path.moveTo(rodStart.x, rodStart.y)
    scratch.path.quadraticTo(
        (rodStart.x + rodTip.x) * 0.5f,
        rodStart.y - dp(4.5f) + flex * 0.4f,
        rodTip.x,
        rodTip.y
    )
    drawPath(
        path = scratch.path,
        color = IceCarveBright.copy(alpha = 0.85f * alpha),
        style = Stroke(width = dp(1.2f), cap = StrokeCap.Round)
    )

    // Overhead seated angler parka & knit hat
    drawOval(
        color = AnglerCoat.copy(alpha = alpha),
        topLeft = Offset(anglerCenter.x - dp(4.4f), anglerCenter.y - dp(4.9f)),
        size = Size(dp(8.8f), dp(9.8f))
    )
    drawCircle(
        color = AnglerHat.copy(alpha = alpha),
        radius = dp(2.9f),
        center = Offset(anglerCenter.x + dp(0.5f), anglerCenter.y - dp(0.2f))
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.72f * alpha),
        radius = dp(1.1f),
        center = Offset(anglerCenter.x + dp(0.8f), anglerCenter.y - dp(0.5f))
    )

    // Bobber or leaping silver fish rising out of the hole
    if (catching) {
        val jumpU = ((sceneProgress - 0.54f) / 0.26f).coerceIn(0f, 1f)
        val lift = sin(jumpU * PI.toFloat()) * dp(13f)
        val fx = holeCenter.x + (jumpU - 0.5f) * dp(10f)
        val fy = holeCenter.y - lift

        drawOval(
            color = FishSilver.copy(alpha = alpha),
            topLeft = Offset(fx - dp(4.5f), fy - dp(2.2f)),
            size = Size(dp(9.0f), dp(4.4f))
        )
        drawLine(
            color = FishShade.copy(alpha = 0.85f * alpha),
            start = Offset(fx - dp(4.0f), fy),
            end = Offset(fx - dp(7.2f), fy - dp(2.0f)),
            strokeWidth = dp(1.3f),
            cap = StrokeCap.Round
        )
        drawLine(
            color = FishShade.copy(alpha = 0.85f * alpha),
            start = Offset(fx - dp(4.0f), fy),
            end = Offset(fx - dp(7.2f), fy + dp(2.0f)),
            strokeWidth = dp(1.3f),
            cap = StrokeCap.Round
        )
        // Tiny water sparkle droplets
        for (i in 0..3) {
            val side = if (i % 2 == 0) -1f else 1f
            drawCircle(
                color = WaterCyan.copy(alpha = 0.75f * (1f - abs(jumpU - 0.5f) * 2f) * alpha),
                radius = dp(1.0f),
                center = Offset(
                    holeCenter.x + side * dp(5f + i * 2.2f),
                    holeCenter.y - sin(jumpU * PI.toFloat()) * dp(6f)
                )
            )
        }
    } else {
        val bobShift = if (biting) sin(t * 20f) * dp(1.8f) else sin(t * 3.0f) * dp(0.7f)
        drawCircle(
            color = TackleRed.copy(alpha = alpha),
            radius = dp(2.0f),
            center = Offset(holeCenter.x + bobShift * 0.4f, holeCenter.y + bobShift)
        )
        drawCircle(
            color = Color.White.copy(alpha = alpha),
            radius = dp(0.85f),
            center = Offset(holeCenter.x + bobShift * 0.4f - dp(0.4f), holeCenter.y + bobShift - dp(0.4f))
        )
    }
}

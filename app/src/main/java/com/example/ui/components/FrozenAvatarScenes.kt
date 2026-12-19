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

private val IceCarveBright = Color(0xFFEAF7FC)
private val IceCarveSoft = Color(0xFF9ACCE0)
private val IceShadowDeep = Color(0xFF030B12)
private val PondHoleDeep = Color(0xFF05131E)
private val PondHoleEdge = Color(0xFF103F59)
private val PondHoleRim = Color(0xFFCDEAF6)
private val WaterCyan = Color(0xFF7BE8F6)
private val WarmLantern = Color(0xFFFBBF24)
private val TackleRed = Color(0xFFD94F4F)

// Natural winter coat palette matching distant overhead pond photography
private val SkaterCoatTan = Color(0xFFB39171)
private val SkaterHatDark = Color(0xFF2B2624)
private val SkaterCoatBurgundy = Color(0xFF8C3B3B)
private val SkaterHatCream = Color(0xFFE9D2BC)
private val SkateScarf = Color(0xFFDFD5C8)

private val AnglerCoatSalmon = Color(0xFFD47B63)
private val AnglerCoatTeal = Color(0xFF2B5B6C)
private val AnglerCoatTan = Color(0xFF9B7D5F)
private val AnglerCoatSlate = Color(0xFF3A4D5E)
private val AnglerHatRed = Color(0xFFCC4B4B)
private val AnglerHatCream = Color(0xFFE8DCCB)
private val FishSilver = Color(0xFFBAE6FD)
private val FishShade = Color(0xFF38BDF8)

internal class FrozenSceneScratch {
    val path = Path()
    val path2 = Path()
    val trail = Path()
    val shadowPath = Path()
}

/**
 * Overhead bird's-eye ice skating scene:
 * - Two miniature top-down skaters (tan/beige coat & burgundy coat) gliding gracefully
 * - Long crisp tapering diagonal sunlight shadows angled sharply toward the upper-left
 * - Crisp curved intersecting white skate-blade tracks trailing across the pond
 * - Both skaters smoothly exit toward the left edge before the fishing scene appears
 */
internal fun DrawScope.drawOverheadSkatingScene(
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

    // Faint ambient figure-8 etchings already scratched into the pond surface
    drawAmbientEtchings(width, height, density, alpha, scratch)

    // Smooth entry -> looping arcs -> exit toward left edge (sceneProgress 0f..1f)
    val pA = sceneProgress
    val (xA, yA, dxA, dyA) = skateTrajectoryA(width, height, pA)
    val (xB, yB, dxB, dyB) = skateTrajectoryB(width, height, pA)

    // Trailing double skate-blade carve marks behind both skaters
    drawTrailingBladeMarks(
        alpha = alpha,
        density = density,
        steps = 30,
        startP = pA,
        stepSize = 0.0055f,
        color = IceCarveBright,
        scratch = scratch
    ) { p ->
        val pt = skateTrajectoryA(width, height, p.coerceIn(0f, 1f))
        Offset(pt.x, pt.y)
    }
    drawTrailingBladeMarks(
        alpha = alpha * 0.92f,
        density = density,
        steps = 28,
        startP = pA,
        stepSize = 0.0055f,
        color = IceCarveSoft,
        scratch = scratch
    ) { p ->
        val pt = skateTrajectoryB(width, height, p.coerceIn(0f, 1f))
        Offset(pt.x, pt.y)
    }

    val angleA = atan2(dyA, dxA) * (180f / PI.toFloat())
    val angleB = atan2(dyB, dxB) * (180f / PI.toFloat())

    // Fade gently only if a skater is outside the outer edge
    val visA = edgeFade(xA, width, dp(14f)) * alpha
    val visB = edgeFade(xB, width, dp(14f)) * alpha

    // Draw both miniature skaters with elongated diagonal upper-left shadows
    if (visA > 0.01f) {
        drawOverheadSkater(
            center = Offset(xA, yA),
            headingDeg = angleA,
            stridePhase = t * 4.2f,
            coat = SkaterCoatTan,
            hat = SkaterHatDark,
            scarf = SkateScarf,
            alpha = visA,
            density = density,
            scaleFactor = 0.95f,
            scratch = scratch
        )
    }
    if (visB > 0.01f) {
        drawOverheadSkater(
            center = Offset(xB, yB),
            headingDeg = angleB,
            stridePhase = t * 4.0f + 1.9f,
            coat = SkaterCoatBurgundy,
            hat = SkaterHatCream,
            scarf = SkaterCoatTan,
            alpha = visB,
            density = density,
            scaleFactor = 1.0f,
            scratch = scratch
        )
    }
}

private fun DrawScope.drawAmbientEtchings(
    width: Float,
    height: Float,
    density: Float,
    alpha: Float,
    scratch: FrozenSceneScratch
) {
    fun dp(v: Float): Float = v * density
    scratch.trail.reset()
    scratch.trail.moveTo(width * 0.08f, height * 0.36f)
    scratch.trail.cubicTo(
        width * 0.28f, height * 0.14f,
        width * 0.44f, height * 0.90f,
        width * 0.64f, height * 0.58f
    )
    scratch.trail.cubicTo(
        width * 0.74f, height * 0.44f,
        width * 0.82f, height * 0.76f,
        width * 0.92f, height * 0.38f
    )
    drawPath(
        path = scratch.trail,
        color = IceCarveSoft.copy(alpha = 0.20f * alpha),
        style = Stroke(width = dp(0.75f), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    scratch.trail.reset()
    scratch.trail.moveTo(width * 0.10f, height * 0.74f)
    scratch.trail.cubicTo(
        width * 0.30f, height * 0.52f,
        width * 0.48f, height * 0.20f,
        width * 0.68f, height * 0.40f
    )
    scratch.trail.cubicTo(
        width * 0.78f, height * 0.50f,
        width * 0.85f, height * 0.26f,
        width * 0.94f, height * 0.22f
    )
    drawPath(
        path = scratch.trail,
        color = IceCarveBright.copy(alpha = 0.16f * alpha),
        style = Stroke(width = dp(0.65f), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

private data class PathSample(val x: Float, val y: Float, val dx: Float, val dy: Float)

private fun skateTrajectoryA(w: Float, h: Float, pRaw: Float): PathSample {
    val p = pRaw.coerceIn(0f, 1f)
    // Glide gracefully around the center-left, curving back and exiting smoothly left
    val x: Float
    val y: Float
    val dx: Float
    val dy: Float
    when {
        p < 0.74f -> {
            val u = p / 0.74f
            val a = u * 1.45f * PI.toFloat()
            val baseX = w * (0.28f + 0.18f * sin(a * 0.7f) + 0.10f * sin(u * PI.toFloat()))
            val baseY = h * (0.52f + 0.19f * sin(a) - 0.08f * cos(a * 0.6f))
            x = baseX
            y = baseY
            val du = 0.01f
            val a2 = (u + du) * 1.45f * PI.toFloat()
            dx = w * (0.28f + 0.18f * sin(a2 * 0.7f) + 0.10f * sin((u + du) * PI.toFloat())) - baseX
            dy = h * (0.52f + 0.19f * sin(a2) - 0.08f * cos(a2 * 0.6f)) - baseY
        }
        else -> {
            val u = (p - 0.74f) / 0.26f
            val ease = u * u * (3f - 2f * u)
            val startX = w * (0.28f + 0.18f * sin(1.45f * PI.toFloat() * 0.7f))
            val startY = h * (0.52f + 0.19f * sin(1.45f * PI.toFloat()) - 0.08f * cos(1.45f * PI.toFloat() * 0.6f))
            x = startX - ease * (startX + w * 0.10f)
            y = startY + sin(u * PI.toFloat()) * h * 0.08f
            dx = -w * 0.2f
            dy = cos(u * PI.toFloat()) * h * 0.03f
        }
    }
    return PathSample(x, y, dx, dy)
}

private fun skateTrajectoryB(w: Float, h: Float, pRaw: Float): PathSample {
    val p = pRaw.coerceIn(0f, 1f)
    val x: Float
    val y: Float
    val dx: Float
    val dy: Float
    when {
        p < 0.78f -> {
            val u = p / 0.78f
            val a = u * 1.55f * PI.toFloat() + 0.6f
            val baseX = w * (0.48f + 0.16f * cos(a * 0.8f) - 0.10f * u)
            val baseY = h * (0.57f - 0.20f * sin(a * 0.9f))
            x = baseX
            y = baseY
            val du = 0.01f
            val a2 = (u + du) * 1.55f * PI.toFloat() + 0.6f
            dx = w * (0.48f + 0.16f * cos(a2 * 0.8f) - 0.10f * (u + du)) - baseX
            dy = h * (0.57f - 0.20f * sin(a2 * 0.9f)) - baseY
        }
        else -> {
            val u = (p - 0.78f) / 0.22f
            val ease = u * u * (3f - 2f * u)
            val aEnd = 1.55f * PI.toFloat() + 0.6f
            val startX = w * (0.48f + 0.16f * cos(aEnd * 0.8f) - 0.10f)
            val startY = h * (0.57f - 0.20f * sin(aEnd * 0.9f))
            x = startX - ease * (startX + w * 0.10f)
            y = startY - sin(u * PI.toFloat()) * h * 0.07f
            dx = -w * 0.22f
            dy = -cos(u * PI.toFloat()) * h * 0.025f
        }
    }
    return PathSample(x, y, dx, dy)
}

private fun edgeFade(x: Float, w: Float, margin: Float): Float {
    return when {
        x < -margin || x > w + margin -> 0f
        x < margin -> ((x + margin) / (2f * margin)).coerceIn(0f, 1f)
        x > w - margin -> ((w + margin - x) / (2f * margin)).coerceIn(0f, 1f)
        else -> 1f
    }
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
        color = color.copy(alpha = 0.56f * alpha),
        style = Stroke(width = 1.0f * dp, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    scratch.path2.reset()
    val shift = 1.8f * dp
    scratch.path2.moveTo(first.x + shift, first.y - shift * 0.45f)
    for (i in 1..steps) {
        val pt = sampler(startP - i * stepSize)
        scratch.path2.lineTo(pt.x + shift, pt.y - shift * 0.45f)
    }
    drawPath(
        path = scratch.path2,
        color = color.copy(alpha = 0.30f * alpha),
        style = Stroke(width = 0.65f * dp, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

/**
 * Draws a tapered, razor-clean low-angle winter sun shadow stretching sharply
 * toward the upper-left (~4.5x body length), matching overhead pond lighting.
 */
private fun DrawScope.drawElongatedUpperLeftShadow(
    center: Offset,
    lengthDp: Float,
    baseWidthDp: Float,
    alpha: Float,
    density: Float,
    scratch: FrozenSceneScratch
) {
    val len = lengthDp * density
    val halfBase = baseWidthDp * 0.5f * density
    val tipWidth = baseWidthDp * 0.28f * density
    val dirX = -0.68f
    val dirY = -0.73f
    val perpX = -dirY
    val perpY = dirX

    val tip = Offset(center.x + dirX * len, center.y + dirY * len)

    scratch.shadowPath.reset()
    scratch.shadowPath.moveTo(center.x - perpX * halfBase, center.y - perpY * halfBase)
    scratch.shadowPath.lineTo(tip.x - perpX * tipWidth, tip.y - perpY * tipWidth)
    scratch.shadowPath.lineTo(tip.x + perpX * tipWidth, tip.y + perpY * tipWidth)
    scratch.shadowPath.lineTo(center.x + perpX * halfBase, center.y + perpY * halfBase)
    scratch.shadowPath.close()

    drawPath(
        path = scratch.shadowPath,
        brush = Brush.linearGradient(
            colors = listOf(
                IceShadowDeep.copy(alpha = 0.52f * alpha),
                IceShadowDeep.copy(alpha = 0.26f * alpha),
                IceShadowDeep.copy(alpha = 0.08f * alpha),
                Color.Transparent
            ),
            start = center,
            end = tip
        )
    )
}

private fun DrawScope.drawOverheadSkater(
    center: Offset,
    headingDeg: Float,
    stridePhase: Float,
    coat: Color,
    hat: Color,
    scarf: Color,
    alpha: Float,
    density: Float,
    scaleFactor: Float,
    scratch: FrozenSceneScratch
) {
    fun dp(v: Float): Float = v * density * scaleFactor
    val swing = sin(stridePhase)

    // Long crisp diagonal winter shadow angled sharply toward the upper-left (~5x body size)
    drawElongatedUpperLeftShadow(
        center = center,
        lengthDp = 48f * scaleFactor,
        baseWidthDp = 5.4f * scaleFactor,
        alpha = alpha,
        density = density,
        scratch = scratch
    )

    // Subtle crisp dark contact oval beneath skate blades
    drawOval(
        color = IceShadowDeep.copy(alpha = 0.44f * alpha),
        topLeft = Offset(center.x - dp(3.8f), center.y - dp(2.0f)),
        size = Size(dp(7.6f), dp(4.0f))
    )

    rotate(degrees = headingDeg, pivot = center) {
        // Outstretched stride legs + silver skate blade glints
        drawLine(
            color = IceCarveBright.copy(alpha = 0.92f * alpha),
            start = Offset(center.x - dp(0.6f), center.y - dp(1.8f)),
            end = Offset(center.x - dp(4.8f) - swing * dp(1.7f), center.y - dp(2.6f)),
            strokeWidth = dp(0.95f),
            cap = StrokeCap.Round
        )
        drawLine(
            color = IceCarveBright.copy(alpha = 0.92f * alpha),
            start = Offset(center.x + dp(0.4f), center.y + dp(1.8f)),
            end = Offset(center.x + dp(4.0f) + swing * dp(1.7f), center.y + dp(2.6f)),
            strokeWidth = dp(0.95f),
            cap = StrokeCap.Round
        )

        // Arms extended lightly for gliding balance
        drawLine(
            color = coat.copy(alpha = 0.96f * alpha),
            start = Offset(center.x, center.y - dp(4.8f) - swing * dp(1.1f)),
            end = Offset(center.x + dp(1.2f), center.y + dp(4.8f) + swing * dp(1.1f)),
            strokeWidth = dp(2.2f),
            cap = StrokeCap.Round
        )
        drawCircle(
            color = hat.copy(alpha = 0.92f * alpha),
            radius = dp(1.05f),
            center = Offset(center.x, center.y - dp(5.1f) - swing * dp(1.1f))
        )
        drawCircle(
            color = hat.copy(alpha = 0.92f * alpha),
            radius = dp(1.05f),
            center = Offset(center.x + dp(1.2f), center.y + dp(5.1f) + swing * dp(1.1f))
        )

        // Trailing scarf flutter behind shoulders
        drawLine(
            color = scarf.copy(alpha = 0.85f * alpha),
            start = Offset(center.x - dp(1.6f), center.y),
            end = Offset(center.x - dp(5.2f), center.y + swing * dp(1.6f)),
            strokeWidth = dp(1.3f),
            cap = StrokeCap.Round
        )

        // Overhead parka shoulders
        drawOval(
            color = coat.copy(alpha = alpha),
            topLeft = Offset(center.x - dp(3.2f), center.y - dp(4.0f)),
            size = Size(dp(6.4f), dp(8.0f))
        )

        // Knit beanie crown + top specular dot
        drawCircle(
            color = hat.copy(alpha = alpha),
            radius = dp(2.35f),
            center = Offset(center.x + dp(0.5f), center.y)
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.62f * alpha),
            radius = dp(0.85f),
            center = Offset(center.x + dp(1.1f), center.y - dp(0.6f))
        )
    }
}

/**
 * Overhead bird's-eye multi-angler ice fishing scene:
 * - 4 miniature bundled-up anglers across the pond (far-left salmon parka,
 *   center-left teal parka, center-right tan parka with lantern/tackle & leaping fish,
 *   far-right slate parka entering from the right edge)
 * - Carved dark circular ice holes surrounded by bright chipped ice shavings
 * - Long diagonal upper-left shadows matching the skating scene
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

    // Faint ambient etched tracks across the ice
    drawAmbientEtchings(width, height, density, alpha * 0.72f, scratch)

    // Smooth staggered arrival of side anglers so the pond feels genuinely inhabited
    val leftEnter = ((sceneProgress) / 0.14f).coerceIn(0f, 1f)
    val rightEnter = ((sceneProgress - 0.18f) / 0.18f).coerceIn(0f, 1f)
    val rightSlide = rightEnter * rightEnter * (3f - 2f * rightEnter)

    // 1. Far-left seated angler (salmon/peach parka) & ice hole
    val hole1 = Offset(width * 0.21f, height * 0.64f)
    val angler1 = Offset(width * 0.12f, height * 0.60f)

    // 2. Center-left angler (deep teal/navy parka) & ice hole
    val hole2 = Offset(width * 0.44f, height * 0.43f)
    val angler2 = Offset(width * 0.36f, height * 0.48f)

    // 3. Center-right hero angler (warm tan parka) with lantern, tackle box & catching fish
    val hole3 = Offset(width * 0.62f, height * 0.61f)
    val angler3 = Offset(width * 0.51f, height * 0.61f)
    val lanternPos = Offset(width * 0.56f, height * 0.44f)
    val boxPos = Offset(width * 0.45f, height * 0.70f)

    // 4. Far-right angler entering from right edge to fish right-side hole
    val hole4 = Offset(width * 0.78f, height * 0.52f)
    val angler4Start = Offset(width * 0.96f, height * 0.49f)
    val angler4Target = Offset(width * 0.85f, height * 0.50f)
    val angler4 = Offset(
        angler4Start.x + (angler4Target.x - angler4Start.x) * rightSlide,
        angler4Start.y + (angler4Target.y - angler4Start.y) * rightSlide
    )

    // Soft carved approach trail leading to the main right angler & left angler
    scratch.trail.reset()
    scratch.trail.moveTo(width * 0.04f, height * 0.74f)
    scratch.trail.quadraticTo(width * 0.10f, height * 0.66f, angler1.x, angler1.y)
    drawPath(
        path = scratch.trail,
        color = IceCarveSoft.copy(alpha = 0.22f * alpha),
        style = Stroke(width = dp(0.75f), cap = StrokeCap.Round)
    )
    scratch.trail.reset()
    scratch.trail.moveTo(width * 0.97f, height * 0.48f)
    scratch.trail.lineTo(angler4.x + dp(4f), angler4.y)
    drawPath(
        path = scratch.trail,
        color = IceCarveSoft.copy(alpha = 0.24f * alpha * rightEnter),
        style = Stroke(width = dp(0.75f), cap = StrokeCap.Round)
    )

    // Draw carved ice holes with chipped shavings & ripples
    val biting3 = sceneProgress in 0.42f..0.57f
    val catching3 = sceneProgress in 0.57f..0.80f
    drawIceHole(hole1, 6.2f, t * 0.85f + 0.2f, alpha * leftEnter, density, false)
    drawIceHole(hole2, 6.0f, t * 0.75f + 1.1f, alpha * 0.92f, density, false)
    drawIceHole(hole3, 7.8f, t * (if (biting3 || catching3) 2.2f else 0.95f), alpha, density, biting3 || catching3)
    drawIceHole(hole4, 6.1f, t * 0.80f + 2.4f, alpha * (0.4f + 0.6f * rightEnter), density, false)

    // Warm subtle lantern glow on the pond near the center-right angler
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                WarmLantern.copy(alpha = (0.24f + 0.05f * sin(t * 4.8f)) * alpha),
                Color.Transparent
            ),
            center = lanternPos,
            radius = dp(24f)
        ),
        radius = dp(24f),
        center = lanternPos
    )
    drawCircle(
        color = Color(0xFFFFF6D1).copy(alpha = 0.88f * alpha),
        radius = dp(1.8f),
        center = lanternPos
    )

    // Tiny red tackle box near hero angler
    drawElongatedUpperLeftShadow(boxPos, 16f, 4.2f, alpha * 0.7f, density, scratch)
    drawOval(
        color = TackleRed.copy(alpha = 0.88f * alpha),
        topLeft = Offset(boxPos.x - dp(3.1f), boxPos.y - dp(2.1f)),
        size = Size(dp(6.2f), dp(4.2f))
    )

    // Draw all 4 overhead anglers with rods flexing over their holes
    drawSeatedAngler(
        angler = angler1,
        hole = hole1,
        coat = AnglerCoatSalmon,
        hat = AnglerHatCream,
        alpha = alpha * leftEnter,
        density = density,
        scaleFactor = 0.86f,
        rodFlex = sin(t * 1.9f + 0.6f) * dp(0.8f),
        scratch = scratch
    )
    drawSeatedAngler(
        angler = angler2,
        hole = hole2,
        coat = AnglerCoatTeal,
        hat = AnglerHatCream,
        alpha = alpha * 0.94f,
        density = density,
        scaleFactor = 0.82f,
        rodFlex = sin(t * 2.2f + 2.0f) * dp(0.9f),
        scratch = scratch
    )
    val heroFlex = when {
        biting3 -> sin(t * 22f) * dp(2.0f) + dp(2.6f)
        catching3 -> -dp(3.0f)
        else -> sin(t * 2.0f) * dp(0.8f)
    }
    drawSeatedAngler(
        angler = angler3,
        hole = hole3,
        coat = AnglerCoatTan,
        hat = AnglerHatRed,
        alpha = alpha,
        density = density,
        scaleFactor = 0.96f,
        rodFlex = heroFlex,
        scratch = scratch
    )
    drawSeatedAngler(
        angler = angler4,
        hole = hole4,
        coat = AnglerCoatSlate,
        hat = AnglerHatRed,
        alpha = alpha * (0.25f + 0.75f * rightEnter),
        density = density,
        scaleFactor = 0.84f,
        rodFlex = sin(t * 1.8f + 3.4f) * dp(0.8f),
        scratch = scratch
    )

    // Gentle bobbers on secondary holes
    drawBobber(hole1, t + 0.5f, false, alpha * leftEnter, density)
    drawBobber(hole2, t + 1.9f, false, alpha * 0.92f, density)
    drawBobber(hole4, t + 3.1f, false, alpha * rightEnter, density)

    // Bobber or leaping gleaming silver fish at the center-right hero hole
    if (catching3) {
        val jumpU = ((sceneProgress - 0.57f) / 0.23f).coerceIn(0f, 1f)
        val lift = sin(jumpU * PI.toFloat()) * dp(11.5f)
        val fx = hole3.x + (jumpU - 0.5f) * dp(9f)
        val fy = hole3.y - lift

        drawOval(
            color = FishSilver.copy(alpha = alpha),
            topLeft = Offset(fx - dp(4.0f), fy - dp(1.9f)),
            size = Size(dp(8.0f), dp(3.8f))
        )
        drawLine(
            color = FishShade.copy(alpha = 0.88f * alpha),
            start = Offset(fx - dp(3.6f), fy),
            end = Offset(fx - dp(6.4f), fy - dp(1.8f)),
            strokeWidth = dp(1.15f),
            cap = StrokeCap.Round
        )
        drawLine(
            color = FishShade.copy(alpha = 0.88f * alpha),
            start = Offset(fx - dp(3.6f), fy),
            end = Offset(fx - dp(6.4f), fy + dp(1.8f)),
            strokeWidth = dp(1.15f),
            cap = StrokeCap.Round
        )
        val splashAlpha = 0.78f * (1f - abs(jumpU - 0.5f) * 2f) * alpha
        for (i in 0..3) {
            val side = if (i % 2 == 0) -1f else 1f
            drawCircle(
                color = WaterCyan.copy(alpha = splashAlpha),
                radius = dp(0.95f),
                center = Offset(
                    hole3.x + side * dp(4.4f + i * 2.0f),
                    hole3.y - sin(jumpU * PI.toFloat()) * dp(5.5f)
                )
            )
        }
    } else {
        drawBobber(hole3, t, biting3, alpha, density)
    }
}

private fun DrawScope.drawIceHole(
    center: Offset,
    radiusDp: Float,
    rippleTime: Float,
    alpha: Float,
    density: Float,
    activeRipples: Boolean
) {
    if (alpha <= 0.01f) return
    fun dp(v: Float): Float = v * density
    val r = dp(radiusDp)

    // Chipped frosty shavings halo
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                PondHoleRim.copy(alpha = 0.48f * alpha),
                IceCarveSoft.copy(alpha = 0.18f * alpha),
                Color.Transparent
            ),
            center = center,
            radius = r * 1.9f
        ),
        radius = r * 1.9f,
        center = center
    )
    // Dark carved opening
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                PondHoleDeep.copy(alpha = 0.96f * alpha),
                PondHoleEdge.copy(alpha = 0.86f * alpha)
            ),
            center = center,
            radius = r
        ),
        radius = r,
        center = center
    )
    drawCircle(
        color = PondHoleRim.copy(alpha = 0.62f * alpha),
        radius = r + dp(0.35f),
        center = center,
        style = Stroke(width = dp(0.95f))
    )
    val ripplePhase = rippleTime % 1f
    drawCircle(
        color = WaterCyan.copy(alpha = (if (activeRipples) 0.65f else 0.42f) * (1f - ripplePhase) * alpha),
        radius = r * (0.22f + ripplePhase * 0.72f),
        center = center,
        style = Stroke(width = dp(0.75f))
    )
}

private fun DrawScope.drawBobber(
    holeCenter: Offset,
    t: Float,
    biting: Boolean,
    alpha: Float,
    density: Float
) {
    if (alpha <= 0.01f) return
    fun dp(v: Float): Float = v * density
    val bobShift = if (biting) sin(t * 20f) * dp(1.5f) else sin(t * 2.8f) * dp(0.55f)
    drawCircle(
        color = TackleRed.copy(alpha = alpha),
        radius = dp(1.6f),
        center = Offset(holeCenter.x + bobShift * 0.35f, holeCenter.y + bobShift)
    )
    drawCircle(
        color = Color.White.copy(alpha = alpha),
        radius = dp(0.7f),
        center = Offset(holeCenter.x + bobShift * 0.35f - dp(0.35f), holeCenter.y + bobShift - dp(0.35f))
    )
}

private fun DrawScope.drawSeatedAngler(
    angler: Offset,
    hole: Offset,
    coat: Color,
    hat: Color,
    alpha: Float,
    density: Float,
    scaleFactor: Float,
    rodFlex: Float,
    scratch: FrozenSceneScratch
) {
    if (alpha <= 0.01f) return
    fun dp(v: Float): Float = v * density * scaleFactor

    // Elongated upper-left winter shadow matching the skaters
    drawElongatedUpperLeftShadow(
        center = angler,
        lengthDp = 42f * scaleFactor,
        baseWidthDp = 6.2f * scaleFactor,
        alpha = alpha,
        density = density,
        scratch = scratch
    )

    // Fishing rod curving over the carved ice hole
    val dirX = hole.x - angler.x
    val dirY = hole.y - angler.y
    val rodStart = Offset(angler.x + dirX * 0.22f, angler.y + dirY * 0.22f)
    val rodTip = Offset(hole.x - dirX * 0.06f, hole.y - dp(1.0f) + rodFlex)
    scratch.path.reset()
    scratch.path.moveTo(rodStart.x, rodStart.y)
    scratch.path.quadraticTo(
        (rodStart.x + rodTip.x) * 0.5f,
        (rodStart.y + rodTip.y) * 0.5f - dp(4.0f) + rodFlex * 0.4f,
        rodTip.x,
        rodTip.y
    )
    drawPath(
        path = scratch.path,
        color = IceCarveBright.copy(alpha = 0.85f * alpha),
        style = Stroke(width = dp(1.05f), cap = StrokeCap.Round)
    )

    // Bucket/stool rim peeking beneath seated figure
    drawCircle(
        color = IceShadowDeep.copy(alpha = 0.45f * alpha),
        radius = dp(3.8f),
        center = angler
    )

    // Parka shoulders viewed from directly overhead
    drawOval(
        color = coat.copy(alpha = alpha),
        topLeft = Offset(angler.x - dp(3.8f), angler.y - dp(4.2f)),
        size = Size(dp(7.6f), dp(8.4f))
    )

    // Knit beanie crown + top specular dot
    drawCircle(
        color = hat.copy(alpha = alpha),
        radius = dp(2.45f),
        center = Offset(angler.x + dp(0.35f), angler.y - dp(0.2f))
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.65f * alpha),
        radius = dp(0.85f),
        center = Offset(angler.x + dp(0.85f), angler.y - dp(0.55f))
    )
}

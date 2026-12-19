package com.example.ui.components

import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalMolysPalette
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class FrostFlake(
    val xFrac: Float,
    val yOffset: Float,
    val speed: Float,
    val radiusDp: Float,
    val swayAmpDp: Float,
    val swayFreq: Float,
    val alpha: Float
)

private data class IceSparkle(
    val xFrac: Float,
    val yDp: Float,
    val radiusDp: Float,
    val phase: Float,
    val fromBottom: Boolean = false
)

private data class IcicleSpec(
    val xFrac: Float,
    val halfWidthDp: Float,
    val lengthDp: Float
)

private data class CachedIcicle(
    val body: Path,
    val highlight: Path
)

private data class FrostBranch(
    val start: Offset,
    val end: Offset,
    val alpha: Float,
    val strokePx: Float
)

private val IceWhite = Color(0xFFF4FBFF)
private val IceGlacier = Color(0xFFC8ECFF)
private val IceSky = Color(0xFF7DD3FC)
private val IceDeep = Color(0xFF38BDF8)
private val IceShadow = Color(0xFF0C2A3B)

/**
 * Full-box frozen frost overlay for the ask box:
 * - Snow-capped curved top edge with soft underside shadow
 * - Delicate translucent icicles hanging along the top rim
 * - Branching crystalline frost ferns in all four corners
 * - Rotating icy-white/glacier/mint border shimmer with subtle outer glow
 * - Gentle drifting snow and twinkling ice sparkles floating over the box
 *
 * Pure draw-phase overlay: never intercepts taps, focus, or text selection.
 */
@Composable
fun FrozenAskBoxOverlay(
    active: Boolean,
    cornerRadius: Dp = 18.dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val palette = LocalMolysPalette.current
    val timeState = remember { mutableFloatStateOf(0f) }

    LaunchedEffect(active) {
        // Yield briefly so the initial window surface frame commits promptly on cold start.
        delay(120L)
        var lastNanos = 0L
        val speedScale = if (active) 1.5f else 1.0f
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

    val flakes = remember {
        List(20) { i ->
            val seed = (i * 67 + 19) % 100
            FrostFlake(
                xFrac = ((i * 41 + 7) % 100) / 100f,
                yOffset = ((i * 59 + 13) % 100) / 100f,
                speed = 0.09f + (seed % 5) * 0.025f,
                radiusDp = 0.85f + (i % 3) * 0.45f,
                swayAmpDp = 3f + (i % 4) * 1.8f,
                swayFreq = 1.2f + (i % 4) * 0.42f,
                alpha = 0.22f + (i % 4) * 0.09f
            )
        }
    }

    val sparkles = remember {
        listOf(
            IceSparkle(0.05f, 5f, 4.2f, 0.2f),
            IceSparkle(0.14f, 4f, 3.1f, 1.5f),
            IceSparkle(0.28f, 3f, 2.8f, 2.7f),
            IceSparkle(0.51f, 3.5f, 3.0f, 0.9f),
            IceSparkle(0.73f, 3f, 2.9f, 3.8f),
            IceSparkle(0.86f, 4.5f, 3.3f, 2.1f),
            IceSparkle(0.95f, 6f, 4.5f, 4.6f),
            IceSparkle(0.04f, 10f, 3.5f, 5.2f, fromBottom = true),
            IceSparkle(0.96f, 11f, 3.6f, 1.1f, fromBottom = true)
        )
    }

    val icicleSpecs = remember {
        listOf(
            IcicleSpec(0.05f, 3.4f, 11.5f),
            IcicleSpec(0.09f, 2.3f, 7.5f),
            IcicleSpec(0.14f, 2.8f, 9.2f),
            IcicleSpec(0.22f, 2.1f, 6.2f),
            IcicleSpec(0.37f, 1.9f, 5.0f),
            IcicleSpec(0.52f, 2.2f, 5.8f),
            IcicleSpec(0.67f, 1.9f, 4.8f),
            IcicleSpec(0.80f, 2.3f, 6.6f),
            IcicleSpec(0.86f, 2.9f, 9.8f),
            IcicleSpec(0.91f, 2.2f, 7.2f),
            IcicleSpec(0.95f, 3.6f, 12.2f)
        )
    }

    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val sparklePath = remember { Path() }
    val activeAccent = if (active) palette.limeGlow else palette.accent

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.composerSurface)
            .drawWithCache {
                val w = size.width
                val h = size.height
                val cornerPx = cornerRadius.toPx()
                val strokePx = 1.3.dp.toPx()
                val halfStroke = strokePx * 0.5f

                // Soft snow cap resting along the top rim
                val snowCapPath = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(w, 0f)
                    lineTo(w, 12.dp.toPx())
                    cubicTo(
                        w * 0.94f, 7.5.dp.toPx(),
                        w * 0.86f, 9.2.dp.toPx(),
                        w * 0.78f, 5.6.dp.toPx()
                    )
                    cubicTo(
                        w * 0.69f, 2.4.dp.toPx(),
                        w * 0.61f, 5.2.dp.toPx(),
                        w * 0.52f, 4.2.dp.toPx()
                    )
                    cubicTo(
                        w * 0.42f, 3.0.dp.toPx(),
                        w * 0.34f, 5.8.dp.toPx(),
                        w * 0.24f, 4.8.dp.toPx()
                    )
                    cubicTo(
                        w * 0.14f, 3.8.dp.toPx(),
                        w * 0.08f, 9.0.dp.toPx(),
                        0f, 12.5.dp.toPx()
                    )
                    close()
                }
                val snowBrush = Brush.verticalGradient(
                    colors = listOf(
                        IceWhite.copy(alpha = 0.88f),
                        IceGlacier.copy(alpha = 0.58f),
                        IceSky.copy(alpha = 0.14f)
                    ),
                    startY = 0f,
                    endY = 13.dp.toPx()
                )
                val snowShadowBrush = Brush.verticalGradient(
                    colors = listOf(
                        IceShadow.copy(alpha = 0.30f),
                        Color.Transparent
                    ),
                    startY = 2.dp.toPx(),
                    endY = 18.dp.toPx()
                )

                // Subtle frost mist lining the bottom edge
                val bottomMistBrush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        IceSky.copy(alpha = 0.08f),
                        IceGlacier.copy(alpha = 0.18f)
                    ),
                    startY = (h - 22.dp.toPx()).coerceAtLeast(0f),
                    endY = h
                )

                // Prebuilt translucent icicles along the upper edge
                val icicleStartY = 3.2.dp.toPx()
                val cachedIcicles = icicleSpecs.map { spec ->
                    val cx = w * spec.xFrac
                    val hw = spec.halfWidthDp.dp.toPx()
                    val len = spec.lengthDp.dp.toPx()
                    val tipY = icicleStartY + len
                    val body = Path().apply {
                        moveTo(cx - hw, icicleStartY)
                        quadraticTo(cx - hw * 0.35f, icicleStartY + len * 0.55f, cx, tipY)
                        quadraticTo(cx + hw * 0.35f, icicleStartY + len * 0.55f, cx + hw, icicleStartY)
                        close()
                    }
                    val highlight = Path().apply {
                        moveTo(cx - hw * 0.35f, icicleStartY + 1.dp.toPx())
                        lineTo(cx - hw * 0.08f, tipY - len * 0.24f)
                    }
                    CachedIcicle(body = body, highlight = highlight)
                }
                val icicleBrush = Brush.verticalGradient(
                    colors = listOf(
                        IceWhite.copy(alpha = 0.72f),
                        IceGlacier.copy(alpha = 0.42f),
                        IceSky.copy(alpha = 0.12f)
                    ),
                    startY = icicleStartY,
                    endY = icicleStartY + 13.dp.toPx()
                )
                val icicleHighlightStroke = Stroke(width = 0.8.dp.toPx(), cap = StrokeCap.Round)

                // Delicate crystalline frost ferns in all four corners
                val frostBranches = buildCornerFrost(
                    width = w,
                    height = h,
                    density = density
                )

                val baseBorderStroke = Stroke(width = strokePx)
                val haloStroke = Stroke(width = 5.dp.toPx(), join = StrokeJoin.Round)
                val cornerRadiusObj = CornerRadius(cornerPx, cornerPx)

                onDrawWithContent {
                    // Draw normal interactive ask box content first
                    drawContent()

                    val t = timeState.floatValue
                    val angle = (t * 42f) % 360f
                    val sheenFrac = ((t * 0.24f) % 1.8f) - 0.4f

                    // Subtle diagonal ice sheen sweeping across the box
                    val sheenX = sheenFrac * w
                    val sheenSpread = (w * 0.36f).coerceAtLeast(120f)
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                IceSky.copy(alpha = if (active) 0.08f else 0.045f),
                                IceWhite.copy(alpha = if (active) 0.07f else 0.04f),
                                Color.Transparent
                            ),
                            start = Offset(sheenX - sheenSpread, 0f),
                            end = Offset(sheenX + sheenSpread, h)
                        )
                    )

                    // Faint bottom frost mist
                    drawRect(brush = bottomMistBrush)

                    // Soft shadow right under the snow edge
                    drawPath(path = snowCapPath, brush = snowShadowBrush)

                    // Branching frost crystals in corners
                    val frostPulse = 0.82f + 0.18f * sin(t * 1.4f)
                    for (branch in frostBranches) {
                        drawLine(
                            color = IceGlacier.copy(alpha = branch.alpha * frostPulse),
                            start = branch.start,
                            end = branch.end,
                            strokeWidth = branch.strokePx,
                            cap = StrokeCap.Round
                        )
                    }

                    // Translucent icicles hanging from the upper edge
                    for (icicle in cachedIcicles) {
                        drawPath(path = icicle.body, brush = icicleBrush)
                        drawPath(
                            path = icicle.highlight,
                            color = IceWhite.copy(alpha = 0.65f),
                            style = icicleHighlightStroke
                        )
                    }

                    // Snow cap along the top rim
                    drawPath(path = snowCapPath, brush = snowBrush)

                    // Gentle drifting snowflakes over the ask box
                    val padX = 6.dp.toPx()
                    val usableW = (w - padX * 2f).coerceAtLeast(1f)
                    for (flake in flakes) {
                        val yFrac = (flake.yOffset + t * flake.speed) % 1.0f
                        val sway = sin(t * flake.swayFreq + flake.yOffset * 12f) * flake.swayAmpDp.dp.toPx()
                        val fx = (padX + flake.xFrac * usableW + sway).coerceIn(2f, w - 2f)
                        val fy = yFrac * h
                        val fade = when {
                            yFrac < 0.08f -> yFrac / 0.08f
                            yFrac > 0.88f -> (1f - yFrac) / 0.12f
                            else -> 1f
                        }
                        drawCircle(
                            color = IceWhite.copy(alpha = flake.alpha * fade * (if (active) 1.25f else 1f)),
                            radius = flake.radiusDp.dp.toPx(),
                            center = Offset(fx, fy)
                        )
                    }

                    // Twinkling crystalline glints along snow rim & corners
                    for (sp in sparkles) {
                        val wave = 0.5f + 0.5f * sin(t * 2.1f + sp.phase)
                        val alpha = (0.18f + 0.72f * wave * wave).coerceIn(0f, 1f)
                        val cx = w * sp.xFrac
                        val cy = if (sp.fromBottom) h - sp.yDp.dp.toPx() else sp.yDp.dp.toPx()
                        drawIceSparkle(
                            path = sparklePath,
                            center = Offset(cx, cy),
                            radius = sp.radiusDp.dp.toPx() * (0.72f + 0.32f * wave),
                            color = IceWhite.copy(alpha = alpha)
                        )
                    }

                    // Soft inner frosted halo behind the border sweep
                    rotate(degrees = angle, pivot = center) {
                        drawRoundRect(
                            brush = Brush.sweepGradient(
                                0.00f to Color.Transparent,
                                0.16f to IceDeep.copy(alpha = 0.14f),
                                0.32f to IceGlacier.copy(alpha = 0.24f),
                                0.44f to activeAccent.copy(alpha = if (active) 0.26f else 0.14f),
                                0.58f to Color.Transparent,
                                1.00f to Color.Transparent,
                                center = center
                            ),
                            topLeft = Offset.Zero,
                            size = size,
                            cornerRadius = cornerRadiusObj,
                            style = haloStroke
                        )
                    }

                    // Quiet frosted base hairline border
                    drawRoundRect(
                        color = IceGlacier.copy(alpha = 0.40f),
                        topLeft = Offset(halfStroke, halfStroke),
                        size = Size(w - strokePx, h - strokePx),
                        cornerRadius = cornerRadiusObj,
                        style = baseBorderStroke
                    )

                    // Bright icy comet border sweeping around the ask box
                    rotate(degrees = angle, pivot = center) {
                        drawRoundRect(
                            brush = Brush.sweepGradient(
                                0.00f to Color.Transparent,
                                0.10f to IceSky.copy(alpha = 0.48f),
                                0.26f to IceWhite.copy(alpha = 0.92f),
                                0.38f to IceGlacier.copy(alpha = 0.85f),
                                0.48f to activeAccent.copy(alpha = if (active) 0.78f else 0.42f),
                                0.62f to Color.Transparent,
                                1.00f to Color.Transparent,
                                center = center
                            ),
                            topLeft = Offset(halfStroke, halfStroke),
                            size = Size(w - strokePx, h - strokePx),
                            cornerRadius = cornerRadiusObj,
                            style = baseBorderStroke
                        )
                    }
                }
            }
    ) {
        content()
    }
}

private fun buildCornerFrost(
    width: Float,
    height: Float,
    density: Float
): List<FrostBranch> {
    val branches = mutableListOf<FrostBranch>()
    fun dp(v: Float): Float = v * density

    fun addFern(origin: Offset, dirX: Float, dirY: Float, lengthPx: Float, baseAlpha: Float) {
        val baseAngle = kotlin.math.atan2(dirY, dirX)
        val mainEnd = Offset(
            origin.x + cos(baseAngle) * lengthPx,
            origin.y + sin(baseAngle) * lengthPx
        )
        branches.add(FrostBranch(origin, mainEnd, baseAlpha, dp(1.0f)))

        val spurSpecs = listOf(0.30f to 0.40f, 0.56f to 0.34f, 0.80f to 0.22f)
        for ((t, lenRatio) in spurSpecs) {
            val p = Offset(
                origin.x + (mainEnd.x - origin.x) * t,
                origin.y + (mainEnd.y - origin.y) * t
            )
            val spurLen = lengthPx * lenRatio
            for (side in listOf(-1f, 1f)) {
                val a = baseAngle + side * (PI.toFloat() * 0.29f)
                val end = Offset(p.x + cos(a) * spurLen, p.y + sin(a) * spurLen)
                branches.add(FrostBranch(p, end, baseAlpha * 0.82f, dp(0.75f)))
            }
        }
    }

    val topLen = minOf(width * 0.14f, dp(38f))
    val bottomLen = minOf(width * 0.11f, dp(28f))

    // Top-left corner frost
    addFern(Offset(dp(3f), dp(4f)), 1f, 0.72f, topLen, 0.48f)
    addFern(Offset(dp(10f), dp(2f)), 1f, 0.25f, topLen * 0.72f, 0.34f)
    addFern(Offset(dp(2f), dp(14f)), 0.32f, 1f, topLen * 0.65f, 0.30f)

    // Top-right corner frost
    addFern(Offset(width - dp(3f), dp(4f)), -1f, 0.72f, topLen, 0.48f)
    addFern(Offset(width - dp(10f), dp(2f)), -1f, 0.25f, topLen * 0.72f, 0.34f)
    addFern(Offset(width - dp(2f), dp(14f)), -0.32f, 1f, topLen * 0.65f, 0.30f)

    // Bottom corners (lighter so footer icons stay super clean)
    if (height > dp(64f)) {
        addFern(Offset(dp(3f), height - dp(3f)), 1f, -0.7f, bottomLen, 0.34f)
        addFern(Offset(width - dp(3f), height - dp(3f)), -1f, -0.7f, bottomLen, 0.34f)
    }

    return branches
}

private fun DrawScope.drawIceSparkle(
    path: Path,
    center: Offset,
    radius: Float,
    color: Color
) {
    val inner = radius * 0.22f
    path.reset()
    path.moveTo(center.x, center.y - radius)
    path.quadraticTo(center.x + inner, center.y - inner, center.x + radius, center.y)
    path.quadraticTo(center.x + inner, center.y + inner, center.x, center.y + radius)
    path.quadraticTo(center.x - inner, center.y + inner, center.x - radius, center.y)
    path.quadraticTo(center.x - inner, center.y - inner, center.x, center.y - radius)
    path.close()
    drawPath(path = path, color = color)
}

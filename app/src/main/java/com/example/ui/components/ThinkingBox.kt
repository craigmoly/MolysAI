package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalMolysPalette

/**
 * Animated thinking card modeled after Google AI Studio's thinking box:
 * - Smooth rotating conic-gradient glowing border + soft outer aura
 * - Breathing, gently turning 4-point sparkle mark
 * - Shimmering header label with collapsible body
 * - Staggered skeleton shimmer lines pulsing beneath the header
 */
@Composable
fun ThinkingBox(
    label: String = "Thinking…",
    detailText: String? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalMolysPalette.current
    var expanded by remember { mutableStateOf(true) }

    val transition = rememberInfiniteTransition(label = "ai_studio_thinking")

    val borderAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "border_rotation"
    )

    val shimmerProgress by transition.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1550, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_sweep"
    )

    val sparklePulse by transition.animateFloat(
        initialValue = 0.86f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1050, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "sparkle_pulse"
    )

    val sparkleSpin by transition.animateFloat(
        initialValue = -12f,
        targetValue = 12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "sparkle_spin"
    )

    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "chevron_rotation"
    )

    val shape = RoundedCornerShape(16.dp)
    val accent = palette.accent
    val limeGlow = palette.limeGlow
    val borderBase = palette.line
    val surfaceColor = palette.card
    val shimmerBase = palette.card2
    val shimmerPeak = palette.muted.copy(alpha = 0.42f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = label }
            .testTag("thinking_box")
            .drawWithContent {
                val cornerPx = 16.dp.toPx()
                val strokePx = 1.4.dp.toPx()
                val halfStroke = strokePx * 0.5f

                // Soft glowing aura around the rounded card
                rotate(degrees = borderAngle, pivot = center) {
                    val haloBrush = Brush.sweepGradient(
                        0.00f to Color.Transparent,
                        0.18f to accent.copy(alpha = 0.14f),
                        0.32f to limeGlow.copy(alpha = 0.24f),
                        0.46f to accent.copy(alpha = 0.14f),
                        0.68f to Color.Transparent,
                        1.00f to Color.Transparent,
                        center = center
                    )
                    drawRoundRect(
                        brush = haloBrush,
                        topLeft = Offset(-2.dp.toPx(), -2.dp.toPx()),
                        size = Size(size.width + 4.dp.toPx(), size.height + 4.dp.toPx()),
                        cornerRadius = CornerRadius(cornerPx + 2.dp.toPx(), cornerPx + 2.dp.toPx()),
                        style = Stroke(width = 4.dp.toPx())
                    )
                }

                // Draw inner card content first
                drawContent()

                // Crisp base outline + rotating bright sweep highlight
                drawRoundRect(
                    color = borderBase.copy(alpha = 0.7f),
                    topLeft = Offset(halfStroke, halfStroke),
                    size = Size(size.width - strokePx, size.height - strokePx),
                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                    style = Stroke(width = strokePx)
                )

                rotate(degrees = borderAngle, pivot = center) {
                    val borderBrush = Brush.sweepGradient(
                        0.00f to Color.Transparent,
                        0.15f to accent.copy(alpha = 0.55f),
                        0.28f to limeGlow,
                        0.36f to palette.foreground.copy(alpha = 0.85f),
                        0.44f to accent,
                        0.62f to Color.Transparent,
                        1.00f to Color.Transparent,
                        center = center
                    )
                    drawRoundRect(
                        brush = borderBrush,
                        topLeft = Offset(halfStroke, halfStroke),
                        size = Size(size.width - strokePx, size.height - strokePx),
                        cornerRadius = CornerRadius(cornerPx, cornerPx),
                        style = Stroke(width = strokePx)
                    )
                }
            }
            .clip(shape)
            .background(surfaceColor)
            .drawBehind {
                // Subtle diagonal internal shimmer wash gliding behind the thought lines
                val washX = shimmerProgress * size.width
                val spread = (size.width * 0.45f).coerceAtLeast(160f)
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            accent.copy(alpha = 0.08f),
                            limeGlow.copy(alpha = 0.06f),
                            Color.Transparent
                        ),
                        start = Offset(washX - spread, 0f),
                        end = Offset(washX + spread, size.height)
                    )
                )
            }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header row (48.dp minimum touch target to collapse/expand like AI Studio)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 14.dp)
                    .testTag("thinking_box_header"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ThinkingSparkleIcon(
                    size = 18.dp,
                    accent = accent,
                    glow = limeGlow,
                    modifier = Modifier.graphicsLayer {
                        scaleX = sparklePulse
                        scaleY = sparklePulse
                        rotationZ = sparkleSpin
                    }
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                palette.muted,
                                palette.foreground,
                                limeGlow.copy(alpha = 0.92f),
                                palette.foreground,
                                palette.muted
                            ),
                            start = Offset((shimmerProgress - 0.35f) * 420f, 0f),
                            end = Offset((shimmerProgress + 0.35f) * 420f, 0f)
                        )
                    ),
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse thinking" else "Expand thinking",
                    tint = palette.muted,
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer { rotationZ = chevronRotation }
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(tween(220, easing = FastOutSlowInEasing)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(180, easing = FastOutSlowInEasing)) + fadeOut(tween(140))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!detailText.isNullOrBlank()) {
                        Text(
                            text = detailText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.muted
                        )
                    }
                    ThoughtShimmerBar(
                        widthFraction = 0.92f,
                        progress = shimmerProgress,
                        phaseOffset = 0.0f,
                        baseColor = shimmerBase,
                        peakColor = shimmerPeak
                    )
                    ThoughtShimmerBar(
                        widthFraction = 0.76f,
                        progress = shimmerProgress,
                        phaseOffset = -0.14f,
                        baseColor = shimmerBase,
                        peakColor = shimmerPeak
                    )
                    ThoughtShimmerBar(
                        widthFraction = 0.54f,
                        progress = shimmerProgress,
                        phaseOffset = -0.28f,
                        baseColor = shimmerBase,
                        peakColor = shimmerPeak
                    )
                }
            }
        }
    }
}

@Composable
private fun ThinkingSparkleIcon(
    size: Dp,
    accent: Color,
    glow: Color,
    modifier: Modifier = Modifier
) {
    val starPath = remember { Path() }
    Spacer(
        modifier = modifier
            .size(size)
            .drawWithCache {
                val cx = this.size.width * 0.5f
                val cy = this.size.height * 0.5f
                val r = this.size.minDimension * 0.48f
                val inner = r * 0.24f
                starPath.reset()
                starPath.moveTo(cx, cy - r)
                starPath.quadraticTo(cx + inner * 0.45f, cy - inner * 0.45f, cx + r, cy)
                starPath.quadraticTo(cx + inner * 0.45f, cy + inner * 0.45f, cx, cy + r)
                starPath.quadraticTo(cx - inner * 0.45f, cy + inner * 0.45f, cx - r, cy)
                starPath.quadraticTo(cx - inner * 0.45f, cy - inner * 0.45f, cx, cy - r)
                starPath.close()
                val brush = Brush.linearGradient(
                    colors = listOf(glow, accent, glow),
                    start = Offset(0f, 0f),
                    end = Offset(this.size.width, this.size.height)
                )
                onDrawBehind {
                    drawPath(path = starPath, brush = brush)
                }
            }
    )
}

@Composable
private fun ThoughtShimmerBar(
    widthFraction: Float,
    progress: Float,
    phaseOffset: Float,
    baseColor: Color,
    peakColor: Color
) {
    val barShape = RoundedCornerShape(999.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth(widthFraction)
            .height(9.dp)
            .clip(barShape)
            .drawBehind {
                val shifted = progress + phaseOffset
                val centerX = shifted * size.width
                val spread = (size.width * 0.45f).coerceAtLeast(100f)
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(baseColor, peakColor, baseColor),
                        start = Offset(centerX - spread, 0f),
                        end = Offset(centerX + spread, 0f)
                    )
                )
            }
    )
}

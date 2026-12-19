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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.StrokeCap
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
import com.example.ui.theme.ThinkingBarBase
import com.example.ui.theme.ThinkingBorderBase
import com.example.ui.theme.ThinkingGreenAccent
import com.example.ui.theme.ThinkingGreenDeep
import com.example.ui.theme.ThinkingLimeGlow
import com.example.ui.theme.ThinkingMint
import com.example.ui.theme.ThinkingSurface
import com.example.ui.theme.ThinkingTextBright
import com.example.ui.theme.ThinkingTextMuted
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

/**
 * Animated thinking card with a Google AI Studio-style layout in MolysAI's green ask-box palette:
 * - Rotating emerald/lime/mint conic-gradient border comet with soft dual-layer glow
 * - Orbital spinning gradient arc surrounding a breathing 4-point sparkle
 * - Specular left-to-right shimmering header label with wave-pulsing dots and live elapsed timer
 * - Collapsible body with pulsing vertical green rail and staggered shimmering thought bars
 */
@Composable
fun ThinkingBox(
    label: String = "Thinking",
    detailText: String? = null,
    modifier: Modifier = Modifier
) {
    val cleanLabel = label.trimEnd('.', '…')
    var expanded by remember { mutableStateOf(true) }
    var elapsedSec by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            elapsedSec += 1
        }
    }

    val transition = rememberInfiniteTransition(label = "ai_studio_thinking")

    val borderAngleState = transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "border_rotation"
    )

    val arcAngleState = transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbital_arc"
    )

    val shimmerState = transition.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1650, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_sweep"
    )

    val dotWaveState = transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "dot_wave"
    )

    val sparklePulseState = transition.animateFloat(
        initialValue = 0.84f,
        targetValue = 1.10f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1150, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "sparkle_pulse"
    )

    val railGlowState = transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1350, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "rail_glow"
    )

    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "chevron_rotation"
    )

    val shape = RoundedCornerShape(16.dp)
    val shimmerProgress = shimmerState.value

    Box(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = "$cleanLabel…" }
            .testTag("thinking_box")
            .drawWithContent {
                val cornerPx = 16.dp.toPx()
                val strokePx = 1.25.dp.toPx()
                val halfStroke = strokePx * 0.5f
                val angle = borderAngleState.value

                // Outer soft aurora halo tracking the rotating border comet
                rotate(degrees = angle, pivot = center) {
                    val outerHalo = Brush.sweepGradient(
                        0.00f to Color.Transparent,
                        0.12f to ThinkingGreenDeep.copy(alpha = 0.08f),
                        0.26f to ThinkingGreenAccent.copy(alpha = 0.16f),
                        0.34f to ThinkingLimeGlow.copy(alpha = 0.20f),
                        0.42f to ThinkingMint.copy(alpha = 0.16f),
                        0.56f to Color.Transparent,
                        1.00f to Color.Transparent,
                        center = center
                    )
                    drawRoundRect(
                        brush = outerHalo,
                        topLeft = Offset(-3.dp.toPx(), -3.dp.toPx()),
                        size = Size(size.width + 6.dp.toPx(), size.height + 6.dp.toPx()),
                        cornerRadius = CornerRadius(cornerPx + 3.dp.toPx(), cornerPx + 3.dp.toPx()),
                        style = Stroke(width = 6.dp.toPx())
                    )
                }

                // Draw card background and content
                drawContent()

                // Quiet hairline base border
                drawRoundRect(
                    color = ThinkingBorderBase,
                    topLeft = Offset(halfStroke, halfStroke),
                    size = Size(size.width - strokePx, size.height - strokePx),
                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                    style = Stroke(width = strokePx)
                )

                // Crisp rotating Gemini aurora sweep border
                rotate(degrees = angle, pivot = center) {
                    val cometBrush = Brush.sweepGradient(
                        0.00f to Color.Transparent,
                        0.12f to ThinkingGreenDeep.copy(alpha = 0.55f),
                        0.24f to ThinkingGreenAccent.copy(alpha = 0.92f),
                        0.32f to ThinkingLimeGlow,
                        0.40f to ThinkingMint,
                        0.46f to ThinkingTextBright.copy(alpha = 0.92f),
                        0.56f to ThinkingGreenAccent.copy(alpha = 0.35f),
                        0.68f to Color.Transparent,
                        1.00f to Color.Transparent,
                        center = center
                    )
                    drawRoundRect(
                        brush = cometBrush,
                        topLeft = Offset(halfStroke, halfStroke),
                        size = Size(size.width - strokePx, size.height - strokePx),
                        cornerRadius = CornerRadius(cornerPx, cornerPx),
                        style = Stroke(width = strokePx)
                    )
                }
            }
            .clip(shape)
            .background(ThinkingSurface)
            .drawBehind {
                // Soft internal diagonal aurora sheen sweeping through the box
                val washX = shimmerState.value * size.width
                val spread = (size.width * 0.48f).coerceAtLeast(160f)
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            ThinkingGreenAccent.copy(alpha = 0.08f),
                            ThinkingLimeGlow.copy(alpha = 0.07f),
                            ThinkingMint.copy(alpha = 0.06f),
                            Color.Transparent
                        ),
                        start = Offset(washX - spread, 0f),
                        end = Offset(washX + spread, size.height)
                    )
                )
            }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header row (48.dp touch target for expand/collapse)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 14.dp)
                    .testTag("thinking_box_header"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OrbitalSparkleIndicator(
                    size = 20.dp,
                    arcAngle = arcAngleState.value,
                    sparkleScale = sparklePulseState.value
                )
                Spacer(modifier = Modifier.width(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = cleanLabel,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    ThinkingTextMuted,
                                    ThinkingTextBright,
                                    ThinkingMint,
                                    ThinkingLimeGlow,
                                    ThinkingTextBright,
                                    ThinkingTextMuted
                                ),
                                start = Offset((shimmerProgress - 0.35f) * 420f, 0f),
                                end = Offset((shimmerProgress + 0.35f) * 420f, 0f)
                            )
                        )
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    WaveDots(phase = dotWaveState.value)
                }
                if (elapsedSec > 0) {
                    Text(
                        text = "${elapsedSec}s",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 12.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = ThinkingTextMuted.copy(alpha = 0.78f),
                        modifier = Modifier.padding(end = 6.dp)
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse thinking" else "Expand thinking",
                    tint = ThinkingTextMuted,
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 23.dp, end = 14.dp, bottom = 14.dp)
                ) {
                    // Pulsing vertical aurora reasoning rail
                    Box(
                        modifier = Modifier
                            .width(2.dp)
                            .height(if (!detailText.isNullOrBlank()) 64.dp else 44.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .graphicsLayer { alpha = railGlowState.value }
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        ThinkingMint,
                                        ThinkingGreenAccent,
                                        ThinkingLimeGlow.copy(alpha = 0.25f)
                                    )
                                )
                            )
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!detailText.isNullOrBlank()) {
                            Text(
                                text = detailText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = ThinkingTextMuted
                            )
                        }
                        ThoughtShimmerBar(
                            widthFraction = 0.94f,
                            progress = shimmerProgress,
                            phaseOffset = 0.0f
                        )
                        ThoughtShimmerBar(
                            widthFraction = 0.78f,
                            progress = shimmerProgress,
                            phaseOffset = -0.16f
                        )
                        ThoughtShimmerBar(
                            widthFraction = 0.56f,
                            progress = shimmerProgress,
                            phaseOffset = -0.32f
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OrbitalSparkleIndicator(
    size: Dp,
    arcAngle: Float,
    sparkleScale: Float
) {
    val starPath = remember { Path() }
    Box(
        modifier = Modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        // Rotating thin Gemini orbital arc
        Spacer(
            modifier = Modifier
                .size(size)
                .graphicsLayer { rotationZ = arcAngle }
                .drawWithCache {
                    val strokeWidth = 1.6.dp.toPx()
                    val inset = strokeWidth * 0.5f
                    val arcBrush = Brush.sweepGradient(
                        0.0f to Color.Transparent,
                        0.28f to ThinkingGreenDeep.copy(alpha = 0.45f),
                        0.55f to ThinkingLimeGlow,
                        0.78f to ThinkingMint,
                        1.0f to Color.Transparent,
                        center = Offset(this.size.width * 0.5f, this.size.height * 0.5f)
                    )
                    val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    onDrawBehind {
                        drawArc(
                            brush = arcBrush,
                            startAngle = 0f,
                            sweepAngle = 250f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = Size(this.size.width - strokeWidth, this.size.height - strokeWidth),
                            style = stroke
                        )
                    }
                }
        )

        // Breathing 4-point Gemini sparkle
        Spacer(
            modifier = Modifier
                .size(size * 0.56f)
                .graphicsLayer {
                    scaleX = sparkleScale
                    scaleY = sparkleScale
                }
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
                    val starBrush = Brush.linearGradient(
                        colors = listOf(ThinkingMint, ThinkingGreenAccent, ThinkingLimeGlow),
                        start = Offset(0f, 0f),
                        end = Offset(this.size.width, this.size.height)
                    )
                    onDrawBehind {
                        drawPath(path = starPath, brush = starBrush)
                    }
                }
        )
    }
}

@Composable
private fun WaveDots(phase: Float) {
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        for (i in 0..2) {
            val wave = ((sin(phase - i * 0.9f) + 1f) * 0.5f)
            Text(
                text = ".",
                color = ThinkingMint.copy(alpha = 0.25f + 0.75f * wave),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            )
        }
    }
}

@Composable
private fun ThoughtShimmerBar(
    widthFraction: Float,
    progress: Float,
    phaseOffset: Float
) {
    val barShape = RoundedCornerShape(999.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth(widthFraction)
            .height(8.5.dp)
            .clip(barShape)
            .drawBehind {
                val shifted = progress + phaseOffset
                val centerX = shifted * size.width
                val spread = (size.width * 0.5f).coerceAtLeast(110f)
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            ThinkingBarBase,
                            ThinkingGreenAccent.copy(alpha = 0.34f),
                            ThinkingLimeGlow.copy(alpha = 0.32f),
                            ThinkingMint.copy(alpha = 0.34f),
                            ThinkingBarBase
                        ),
                        start = Offset(centerX - spread, 0f),
                        end = Offset(centerX + spread, 0f)
                    )
                )
            }
    )
}

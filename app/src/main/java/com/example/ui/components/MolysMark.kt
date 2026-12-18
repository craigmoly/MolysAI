package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.LocalMolysPalette

@Composable
fun MolysMark(
    modifier: Modifier = Modifier,
    size: Dp = 28.dp
) {
    val palette = LocalMolysPalette.current
    Canvas(modifier = modifier.size(size)) {
        val corner = this.size.width * 0.25f
        drawRoundRect(
            color = palette.accent,
            cornerRadius = CornerRadius(corner, corner)
        )
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(w * 0.25f, h * 0.72f)
            lineTo(w * 0.25f, h * 0.33f)
            lineTo(w * 0.50f, h * 0.56f)
            lineTo(w * 0.75f, h * 0.33f)
            lineTo(w * 0.75f, h * 0.72f)
        }
        drawPath(
            path = path,
            color = palette.accentForeground,
            style = Stroke(
                width = w * 0.08f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}

@Composable
fun rememberShimmerBrush(
    edgeColor: androidx.compose.ui.graphics.Color? = null,
    peakColor: androidx.compose.ui.graphics.Color? = null,
    spanPx: Float = 600f,
    highlightWidthPx: Float = 120f,
    durationMillis: Int = 1500
): Brush {
    val palette = LocalMolysPalette.current
    val edge = edgeColor ?: palette.faint
    val peak = peakColor ?: palette.foreground
    val transition = rememberInfiniteTransition(label = "working_shimmer")
    val shift by transition.animateFloat(
        initialValue = -highlightWidthPx,
        targetValue = spanPx + highlightWidthPx,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = durationMillis, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_x"
    )
    return Brush.linearGradient(
        colors = listOf(edge, peak, edge),
        start = Offset(shift - highlightWidthPx, 0f),
        end = Offset(shift + highlightWidthPx, 0f)
    )
}

@Composable
fun WorkingShimmerLabel(
    text: String = "Working",
    modifier: Modifier = Modifier
) {
    val brush = rememberShimmerBrush(spanPx = 450f, highlightWidthPx = 120f)
    Text(
        text = text,
        style = TextStyle(
            brush = brush,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = MaterialTheme.typography.labelLarge.fontFamily
        ),
        modifier = modifier
    )
}

@Composable
fun AnimatedMolysEmblem(
    active: Boolean = false,
    size: Dp = 36.dp,
    modifier: Modifier = Modifier
) {
    val palette = LocalMolysPalette.current
    val transition = rememberInfiniteTransition(label = "molys_emblem")
    val pulse by transition.animateFloat(
        initialValue = 1.0f,
        targetValue = if (active) 1.09f else 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (active) 900 else 2200,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "emblem_pulse"
    )
    val glowAlpha by transition.animateFloat(
        initialValue = if (active) 0.55f else 0.25f,
        targetValue = if (active) 0.95f else 0.65f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (active) 900 else 2200,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "emblem_glow"
    )
    val sheenX by transition.animateFloat(
        initialValue = -1.2f,
        targetValue = 2.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (active) 1200 else 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "emblem_sheen"
    )
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = pulse
                scaleY = pulse
            }
            .clip(shape)
            .background(palette.background)
            .border(
                width = 1.25.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        palette.accent.copy(alpha = glowAlpha),
                        palette.limeGlow.copy(alpha = glowAlpha),
                        palette.accent.copy(alpha = glowAlpha * 0.6f)
                    )
                ),
                shape = shape
            ),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_molysai_foreground_clean),
            contentDescription = "MolysAI",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    // Crop slightly closer so the centered M emblem fills the badge crisply.
                    scaleX = 1.38f
                    scaleY = 1.38f
                }
                .drawWithContent {
                    drawContent()
                    val startX = sheenX * this.size.width
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                palette.limeGlow.copy(alpha = if (active) 0.36f else 0.22f),
                                Color.Transparent
                            ),
                            start = Offset(startX - this.size.width * 0.45f, 0f),
                            end = Offset(startX + this.size.width * 0.45f, this.size.height)
                        ),
                        blendMode = BlendMode.SrcAtop
                    )
                }
        )
    }
}

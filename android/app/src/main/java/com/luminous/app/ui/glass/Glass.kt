package com.luminous.app.ui.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Glass surface: soft translucent fill, a subtle static edge highlight, and depth.
 * No moving shine — the reflection animation was removed because it looked noisy.
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    corner: Dp = 20.dp,
    intensity: Float = 0.65f,
    transparency: Float = 0.55f,
    border: Float = 0.5f,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val radiusPx = with(density) { corner.toPx() }

    Box(
        modifier
            .shadow(
                elevation = 7.dp * intensity,
                shape = RoundedCornerShape(corner),
                ambientColor = Color.Black.copy(alpha = 0.35f),
                spotColor = Color.Black.copy(alpha = 0.25f),
            )
            .clip(RoundedCornerShape(corner))
            .drawBehind {
                val w = size.width
                val h = size.height
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        0f to Color.White.copy(alpha = (0.02f + intensity * 0.08f) * transparency),
                        1f to Color.White.copy(alpha = (0.01f + intensity * 0.035f) * transparency),
                    ),
                    size = Size(w, h),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(radiusPx),
                )
                drawRoundRect(
                    brush = Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = (0.05f + border * 0.14f) * intensity),
                            Color.White.copy(alpha = 0.015f),
                            Color.White.copy(alpha = (0.02f + border * 0.06f) * intensity),
                        ),
                    ),
                    size = Size(w, h),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(radiusPx),
                    style = Stroke(width = 1.dp.toPx()),
                )
            },
    ) { content() }
}

/** Backdrop blur (Compose uses native RenderEffect on supported versions). */
fun Modifier.glassBlur(radius: Dp, enabled: Boolean): Modifier =
    if (enabled && radius > 0.dp) this.blur(radius) else this

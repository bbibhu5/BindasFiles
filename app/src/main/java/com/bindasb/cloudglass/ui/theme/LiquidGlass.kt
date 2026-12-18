package com.bindasb.cloudglass.ui.theme

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bindasb.cloudglass.data.ThemeMode

@Composable
fun LiquidGlassBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val settings = LocalAppearanceSettings.current
    val darkTheme = LocalIsDarkTheme.current
    val isAmoled = settings.themeMode == ThemeMode.AMOLED
    val glowScale = settings.glassIntensity

    val infinite = rememberInfiniteTransition(label = "ambient_mesh")
    val drift1 by infinite.animateFloat(
        initialValue = 0f,
        targetValue = if (settings.expressiveAnimations) 1f else 0.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(9500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "drift1"
    )
    val drift2 by infinite.animateFloat(
        initialValue = 1f,
        targetValue = if (settings.expressiveAnimations) 0f else 0.8f,
        animationSpec = infiniteRepeatable(
            animation = tween(12500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "drift2"
    )

    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val baseBg = MaterialTheme.colorScheme.background

    Box(modifier = modifier.fillMaxSize().background(baseBg)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val baseAlpha = when {
                isAmoled -> 0.14f * glowScale
                darkTheme -> 0.28f * glowScale
                else -> 0.20f * glowScale
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(primary.copy(alpha = baseAlpha), Color.Transparent),
                    center = Offset(w * (0.14f + 0.14f * drift1), h * (0.10f + 0.08f * drift2)),
                    radius = w * 0.88f
                ),
                radius = w * 0.88f,
                center = Offset(w * (0.14f + 0.14f * drift1), h * (0.10f + 0.08f * drift2))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(secondary.copy(alpha = baseAlpha * 0.80f), Color.Transparent),
                    center = Offset(w * (0.86f - 0.12f * drift2), h * (0.46f + 0.10f * drift1)),
                    radius = w * 0.78f
                ),
                radius = w * 0.78f,
                center = Offset(w * (0.86f - 0.12f * drift2), h * (0.46f + 0.10f * drift1))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(tertiary.copy(alpha = baseAlpha * 0.75f), Color.Transparent),
                    center = Offset(w * (0.34f + 0.20f * drift1), h * (0.88f - 0.08f * drift2)),
                    radius = w * 0.74f
                ),
                radius = w * 0.74f,
                center = Offset(w * (0.34f + 0.20f * drift1), h * (0.88f - 0.08f * drift2))
            )
        }
        content()
    }
}

@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape? = null,
    elevation: Dp = 0.dp,
    tint: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val settings = LocalAppearanceSettings.current
    val darkTheme = LocalIsDarkTheme.current
    val resolvedShape = shape ?: RoundedCornerShape(settings.cornerRadiusDp.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && settings.expressiveAnimations) 0.968f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "card_press_scale"
    )

    val frost = settings.glassIntensity
    val surfaceBase = if (darkTheme) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        Color.White
    }

    val topColor = if (tint != null) {
        tint.copy(alpha = if (darkTheme) 0.18f + 0.08f * frost else 0.14f + 0.06f * frost)
    } else {
        surfaceBase.copy(alpha = if (darkTheme) 0.56f + 0.18f * frost else 0.78f + 0.16f * frost)
    }

    val bottomColor = if (tint != null) {
        surfaceBase.copy(alpha = if (darkTheme) 0.58f + 0.16f * frost else 0.80f + 0.12f * frost)
    } else {
        surfaceBase.copy(alpha = if (darkTheme) 0.42f + 0.16f * frost else 0.64f + 0.18f * frost)
    }

    val rimBrush = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = if (darkTheme) 0.18f else 0.65f),
            Color.White.copy(alpha = if (darkTheme) 0.03f else 0.18f)
        )
    )

    val clickableModifier = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick
        )
    } else Modifier

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(resolvedShape)
            .background(
                brush = Brush.linearGradient(
                    colors = listOf(topColor, bottomColor),
                    start = Offset(0f, 0f),
                    end = Offset(500f, 500f)
                )
            )
            .border(width = 0.75.dp, brush = rimBrush, shape = resolvedShape)
            .then(clickableModifier)
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            content()
        }
    }
}

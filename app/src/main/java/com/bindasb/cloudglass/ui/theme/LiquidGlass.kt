package com.bindasb.cloudglass.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bindasb.cloudglass.data.ThemeMode

/**
 * Hardware-blurred ambient gradient backdrop (zero per-frame CPU overhead for silky 120Hz scrolling).
 */
@Composable
fun LiquidGlassBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val settings = LocalAppearanceSettings.current
    val darkTheme = LocalIsDarkTheme.current
    val isAmoled = settings.themeMode == ThemeMode.AMOLED
    val glowScale = settings.glassIntensity

    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val baseBg = MaterialTheme.colorScheme.background

    Box(modifier = modifier.fillMaxSize().background(baseBg)) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .blur(radius = (36f + 32f * glowScale).dp)
        ) {
            val w = size.width
            val h = size.height
            val baseAlpha = when {
                isAmoled -> 0.16f * glowScale
                darkTheme -> 0.30f * glowScale
                else -> 0.22f * glowScale
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(primary.copy(alpha = baseAlpha), Color.Transparent),
                    center = Offset(w * 0.18f, h * 0.12f),
                    radius = w * 0.85f
                ),
                radius = w * 0.85f,
                center = Offset(w * 0.18f, h * 0.12f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(secondary.copy(alpha = baseAlpha * 0.85f), Color.Transparent),
                    center = Offset(w * 0.85f, h * 0.45f),
                    radius = w * 0.78f
                ),
                radius = w * 0.78f,
                center = Offset(w * 0.85f, h * 0.45f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(tertiary.copy(alpha = baseAlpha * 0.80f), Color.Transparent),
                    center = Offset(w * 0.35f, h * 0.88f),
                    radius = w * 0.75f
                ),
                radius = w * 0.75f,
                center = Offset(w * 0.35f, h * 0.88f)
            )
        }
        content()
    }
}

/**
 * Zero-stroke frosted surface card with soft blurred sheen and expressive spring bounce.
 */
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
        targetValue = if (pressed && settings.expressiveAnimations) 0.965f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "card_press_scale"
    )

    val frost = settings.glassIntensity
    val surfaceBase = if (darkTheme) MaterialTheme.colorScheme.surfaceContainerHigh else Color.White

    val topColor = if (tint != null) {
        tint.copy(alpha = if (darkTheme) 0.22f + 0.08f * frost else 0.16f + 0.06f * frost)
    } else {
        surfaceBase.copy(alpha = if (darkTheme) 0.58f + 0.16f * frost else 0.82f + 0.12f * frost)
    }

    val bottomColor = if (tint != null) {
        surfaceBase.copy(alpha = if (darkTheme) 0.52f + 0.14f * frost else 0.76f + 0.12f * frost)
    } else {
        surfaceBase.copy(alpha = if (darkTheme) 0.42f + 0.16f * frost else 0.66f + 0.16f * frost)
    }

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
                    end = Offset(520f, 520f)
                )
            )
            .then(clickableModifier)
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            content()
        }
    }
}

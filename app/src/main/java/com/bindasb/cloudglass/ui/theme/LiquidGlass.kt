package com.bindasb.cloudglass.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bindasb.cloudglass.data.ThemeMode

/**
 * Zero-jank cached ambient backdrop: uses pre-softened radial gradients in drawWithCache
 * so scrolling stays locked at 120fps with zero GPU blur pass overhead.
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
    val baseBg = MaterialTheme.colorScheme.background

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(baseBg)
            .drawWithCache {
                val baseAlpha = when {
                    isAmoled -> 0.12f * glowScale
                    darkTheme -> 0.22f * glowScale
                    else -> 0.16f * glowScale
                }
                val topBrush = Brush.radialGradient(
                    colors = listOf(primary.copy(alpha = baseAlpha), Color.Transparent),
                    center = Offset(size.width * 0.15f, size.height * 0.10f),
                    radius = size.width * 0.95f
                )
                val bottomBrush = Brush.radialGradient(
                    colors = listOf(secondary.copy(alpha = baseAlpha * 0.8f), Color.Transparent),
                    center = Offset(size.width * 0.88f, size.height * 0.72f),
                    radius = size.width * 0.90f
                )
                onDrawBehind {
                    drawRect(brush = topBrush)
                    drawRect(brush = bottomBrush)
                }
            },
        content = content
    )
}

/**
 * Ultra-lightweight, zero-stroke frosted tonal card for 120Hz smooth scrolling.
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
    val frost = settings.glassIntensity

    val surfaceBase = if (darkTheme) MaterialTheme.colorScheme.surfaceContainerHigh else Color.White
    val fillColor = if (tint != null) {
        tint.copy(alpha = if (darkTheme) 0.16f + 0.08f * frost else 0.12f + 0.06f * frost)
    } else {
        surfaceBase.copy(alpha = if (darkTheme) 0.56f + 0.18f * frost else 0.80f + 0.14f * frost)
    }

    val clickableModifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier

    Box(
        modifier = modifier
            .clip(resolvedShape)
            .background(fillColor)
            .then(clickableModifier)
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            content()
        }
    }
}

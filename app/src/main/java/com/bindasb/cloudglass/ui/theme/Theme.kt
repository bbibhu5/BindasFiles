package com.bindasb.cloudglass.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.bindasb.cloudglass.data.AppearanceSettings
import com.bindasb.cloudglass.data.ThemeMode

val LocalAppearanceSettings = staticCompositionLocalOf { AppearanceSettings() }
val LocalIsDarkTheme = staticCompositionLocalOf { true }

@Composable
fun CloudGlassTheme(
    settings: AppearanceSettings = AppearanceSettings(),
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (settings.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
    }
    val isAmoled = settings.themeMode == ThemeMode.AMOLED
    val context = LocalContext.current

    val p = settings.palette
    val baseScheme = when {
        settings.useMonetDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        isDark -> darkColorScheme(
            primary = Color(p.primaryHex),
            onPrimary = Color(0xFF002033),
            primaryContainer = Color(p.primaryHex).copy(alpha = 0.24f),
            onPrimaryContainer = Color(0xFFE0F2FE),
            secondary = Color(p.secondaryHex),
            onSecondary = Color.White,
            secondaryContainer = Color(p.secondaryHex).copy(alpha = 0.24f),
            onSecondaryContainer = Color(0xFFFFD8EC),
            tertiary = Color(p.tertiaryHex),
            onTertiary = Color.White,
            background = DeepNight,
            onBackground = Color(0xFFF1F5F9),
            surface = DeepSpace,
            onSurface = Color(0xFFF8FAFC),
            surfaceVariant = GlassDarkSurface,
            onSurfaceVariant = Color(0xFFBAC8E0),
            surfaceContainerHigh = GlassDarkContainer
        )
        else -> lightColorScheme(
            primary = Color(p.primaryHex),
            onPrimary = Color.White,
            primaryContainer = Color(p.primaryHex).copy(alpha = 0.16f),
            onPrimaryContainer = Color(0xFF0F172A),
            secondary = Color(p.secondaryHex),
            onSecondary = Color.White,
            secondaryContainer = Color(p.secondaryHex).copy(alpha = 0.16f),
            onSecondaryContainer = Color(0xFF3B0764),
            tertiary = Color(p.tertiaryHex),
            onTertiary = Color.White,
            background = FrostedMist,
            onBackground = Color(0xFF0F172A),
            surface = GlassLightSurface,
            onSurface = Color(0xFF0F172A),
            surfaceVariant = GlassLightContainer,
            onSurfaceVariant = Color(0xFF475569),
            surfaceContainerHigh = Color(0xFFE6EEFF)
        )
    }

    val colorScheme = if (isAmoled) {
        baseScheme.copy(
            background = Color.Black,
            surface = Color(0xFF0A0C12),
            onBackground = Color(0xFFF8FAFC),
            onSurface = Color(0xFFF8FAFC),
            surfaceContainerHigh = Color(0xFF141824)
        )
    } else baseScheme

    val r = settings.cornerRadiusDp
    val dynamicShapes = Shapes(
        extraSmall = RoundedCornerShape((r * 0.45f).dp),
        small = RoundedCornerShape((r * 0.65f).dp),
        medium = RoundedCornerShape(r.dp),
        large = RoundedCornerShape((r + 4).dp),
        extraLarge = RoundedCornerShape((r + 8).dp)
    )

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            window.statusBarColor = Color.Transparent.toArgb()
            window.navigationBarColor = Color.Transparent.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !isDark
            WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !isDark
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = ExpressiveTypography,
        shapes = dynamicShapes
    ) {
        CompositionLocalProvider(
            LocalAppearanceSettings provides settings,
            LocalIsDarkTheme provides isDark,
            LocalContentColor provides colorScheme.onBackground,
            content = content
        )
    }
}

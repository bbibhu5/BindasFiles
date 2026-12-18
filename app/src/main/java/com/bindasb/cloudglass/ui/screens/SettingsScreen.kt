package com.bindasb.cloudglass.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.bindasb.cloudglass.data.AppearanceSettings
import com.bindasb.cloudglass.data.ExpressivePalette
import com.bindasb.cloudglass.data.ThemeMode
import com.bindasb.cloudglass.ui.theme.LiquidGlassCard

@Composable
fun SettingsScreen(
    settings: AppearanceSettings,
    onUpdateSettings: ((AppearanceSettings) -> AppearanceSettings) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 115.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text("Look & Feel", style = MaterialTheme.typography.headlineLarge)
                Text(
                    "Personalize Bindas Files with Light/Dark Monet & Liquid Glass",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Theme Mode Pill Selector (System / Light / Dark / AMOLED)
        item {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Theme Mode", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            val selected = settings.themeMode == mode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                        else Color.White.copy(alpha = 0.08f)
                                    )
                                    .clickable { onUpdateSettings { it.copy(themeMode = mode) } }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        // Material You / Monet Dynamic Color (Light & Dark Monet)
        item {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Monet Dynamic Color (Light & Dark)", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Extract expressive wallpaper tones automatically on Android 12+",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.useMonetDynamicColor,
                            onCheckedChange = { enabled -> onUpdateSettings { it.copy(useMonetDynamicColor = enabled) } }
                        )
                    }

                    if (!settings.useMonetDynamicColor) {
                        Text("Expressive Accent Palette", style = MaterialTheme.typography.labelLarge)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(ExpressivePalette.entries) { pal ->
                                val selected = settings.palette == pal
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.clickable { onUpdateSettings { it.copy(palette = pal) } }
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(CircleShape)
                                            .background(
                                                Brush.linearGradient(
                                                    listOf(Color(pal.primaryHex), Color(pal.secondaryHex))
                                                )
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (selected) {
                                            Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White)
                                        }
                                    }
                                    Text(pal.label.substringBefore(" "), style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Liquid Glass & Corner Shape Sliders
        item {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Liquid Glass Intensity · ${(settings.glassIntensity * 100).toInt()}%",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Slider(
                        value = settings.glassIntensity,
                        onValueChange = { v -> onUpdateSettings { it.copy(glassIntensity = v) } },
                        valueRange = 0.35f..1.0f
                    )
                    Text(
                        "Expressive Corner Roundness · ${settings.cornerRadiusDp}dp",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Slider(
                        value = settings.cornerRadiusDp.toFloat(),
                        onValueChange = { v -> onUpdateSettings { it.copy(cornerRadiusDp = v.toInt()) } },
                        valueRange = 16f..34f
                    )
                }
            }
        }

        // Explorer Behavior & Motion Toggles
        item {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SettingSwitchRow(
                        title = "Default Grid Layout",
                        subtitle = "Display folders and files in a 3-column expressive grid",
                        checked = settings.defaultGridView,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(defaultGridView = v) } }
                    )
                    SettingSwitchRow(
                        title = "Show Hidden Files",
                        subtitle = "Reveal dotfiles and system configuration files",
                        checked = settings.showHiddenFiles,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(showHiddenFiles = v) } }
                    )
                    SettingSwitchRow(
                        title = "Expressive Spring Animations",
                        subtitle = "Fluid liquid mesh drift and bouncy press physics",
                        checked = settings.expressiveAnimations,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(expressiveAnimations = v) } }
                    )
                }
            }
        }

        // About Card
        item {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Bindas Files v1.1.0", style = MaterialTheme.typography.titleLarge)
                    Text("Created by Bhupati Sahu (Bindas B)", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Text(
                        "All-in-one Android File Manager with Light/Dark Monet, Liquid Glass UI, Cloud Drives (Google Drive, OneDrive, Dropbox, MEGA, WebDAV), Photo/Video/PDF Viewers, ML Kit Scanner, Code Editor, ZIP/RAR/TGZ/7Z/BIN/IMG Extractor, and Native DOC/XLS/PPT Editor.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

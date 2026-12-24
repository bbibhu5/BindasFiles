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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.bindasb.cloudglass.data.AppearanceSettings
import com.bindasb.cloudglass.data.ExpressivePalette
import com.bindasb.cloudglass.data.RootFileEngine
import com.bindasb.cloudglass.data.ThemeMode
import com.bindasb.cloudglass.ui.theme.ExpressiveCyan
import com.bindasb.cloudglass.ui.theme.LiquidGlassCard

@Composable
fun SettingsScreen(
    settings: AppearanceSettings,
    onUpdateSettings: ((AppearanceSettings) -> AppearanceSettings) -> Unit
) {
    var rootAvailable by remember { mutableStateOf<Boolean?>(null) }

    LaunchedEffect(Unit) {
        rootAvailable = RootFileEngine.isRootAvailable()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 115.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text("Settings", style = MaterialTheme.typography.headlineLarge)
                Text(
                    "Explorer Engine, Root, Recycle Bin, Monet Theme & Layout",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Pro Explorer Features (Dual-Pane, Recycle Bin, Root Explorer, Folders First)
        item {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), tint = ExpressiveCyan) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Explorer & Power Tools", style = MaterialTheme.typography.titleMedium)
                    SettingSwitchRow(
                        title = "Start in Dual-Pane Split View",
                        subtitle = "Show Pane 1 and Pane 2 side-by-side in Files tab",
                        checked = settings.dualPaneSplitDefault,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(dualPaneSplitDefault = v) } }
                    )
                    SettingSwitchRow(
                        title = "Use Recycle Bin",
                        subtitle = "Move deleted items to .BindasTrash instead of permanent deletion",
                        checked = settings.useRecycleBin,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(useRecycleBin = v) } }
                    )
                    SettingSwitchRow(
                        title = "Root Explorer (su / Magisk / KernelSU / APatch)",
                        subtitle = when (rootAvailable) {
                            true -> "Root access detected — unlock / system browsing & chmod"
                            false -> "No su binary detected on this device"
                            null -> "Checking root availability..."
                        },
                        checked = settings.rootExplorerEnabled,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(rootExplorerEnabled = v) } }
                    )
                    SettingSwitchRow(
                        title = "Keep Folders First",
                        subtitle = "Always group directories above files when sorting",
                        checked = settings.foldersFirst,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(foldersFirst = v) } }
                    )
                }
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

        // Material You / Monet Dynamic Color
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

        // Frosted Glass & Corner Shape Sliders
        item {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Card Transparency & Glow · ${(settings.glassIntensity * 100).toInt()}%",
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
                    Text("Bindas Files v2.0.0", style = MaterialTheme.typography.titleLarge)
                    Text("Created by Bhupati Sahu (Bindas B)", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Text(
                        "Dual-Pane File Manager with AES-256 Encryption Vault, Storage Analyzer & Duplicate Finder, Root Explorer & chmod, Batch Rename, App Manager & APK Backup, Built-in Wi-Fi File Server, Recycle Bin, Checksums (MD5/SHA-1/SHA-256), plus Photo/Video/PDF/Office/Code/Archive Viewers & ML Kit Scanner.",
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

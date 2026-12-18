package com.bindasb.cloudglass.ui.screens

import android.os.Environment
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bindasb.cloudglass.data.LocalFileRepository
import com.bindasb.cloudglass.data.cloud.CloudManager
import com.bindasb.cloudglass.model.CloudAccountConfig
import com.bindasb.cloudglass.model.CloudProviderType
import com.bindasb.cloudglass.model.FileCategory
import com.bindasb.cloudglass.model.FileItem
import com.bindasb.cloudglass.ui.components.FileIconBadge
import com.bindasb.cloudglass.ui.theme.CatApkColor
import com.bindasb.cloudglass.ui.theme.CatArchiveColor
import com.bindasb.cloudglass.ui.theme.CatAudioColor
import com.bindasb.cloudglass.ui.theme.CatCodeColor
import com.bindasb.cloudglass.ui.theme.CatDocColor
import com.bindasb.cloudglass.ui.theme.CatImageColor
import com.bindasb.cloudglass.ui.theme.CatVideoColor
import com.bindasb.cloudglass.ui.theme.ExpressiveAmber
import com.bindasb.cloudglass.ui.theme.ExpressiveCyan
import com.bindasb.cloudglass.ui.theme.ExpressiveEmerald
import com.bindasb.cloudglass.ui.theme.ExpressivePink
import com.bindasb.cloudglass.ui.theme.ExpressiveViolet
import com.bindasb.cloudglass.ui.theme.LiquidGlassCard
import java.io.File

private data class QuickAccessItem(
    val title: String,
    val subtitle: String,
    val path: String,
    val icon: ImageVector,
    val color: Color
)

@Composable
fun HomeScreen(
    hasStoragePermission: Boolean,
    onRequestPermission: () -> Unit,
    onOpenPath: (String) -> Unit,
    onOpenCategory: (FileCategory) -> Unit,
    onOpenCloud: (CloudProviderType?) -> Unit,
    onOpenSettings: () -> Unit,
    onLaunchScanner: () -> Unit,
    onOpenFile: (FileItem) -> Unit
) {
    val context = LocalContext.current
    val volumes = remember { LocalFileRepository.getStorageVolumes(context) }
    var recentFiles by remember { mutableStateOf<List<FileItem>>(emptyList()) }
    var cloudStates by remember { mutableStateOf<Map<CloudProviderType, CloudAccountConfig>>(emptyMap()) }

    val quickAccessItems = remember {
        listOf(
            QuickAccessItem("Downloads", "Saved downloads & APKs", Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).absolutePath, Icons.Rounded.Download, ExpressiveCyan),
            QuickAccessItem("Documents", "PDFs, Word, Excel & notes", Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS).absolutePath, Icons.Rounded.Description, CatDocColor),
            QuickAccessItem("Camera", "Photos & videos", Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM).absolutePath, Icons.Rounded.CameraAlt, ExpressivePink),
            QuickAccessItem("Screenshots", "Screen captures", File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Screenshots").absolutePath, Icons.Rounded.Screenshot, ExpressiveViolet),
            QuickAccessItem("Movies", "Video library", Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES).absolutePath, Icons.Rounded.Movie, ExpressiveAmber),
            QuickAccessItem("Scans", "Bindas document scans", File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "BindasScans").absolutePath, Icons.Rounded.DocumentScanner, ExpressiveEmerald)
        )
    }

    LaunchedEffect(hasStoragePermission) {
        if (hasStoragePermission) {
            recentFiles = LocalFileRepository.getRecentFiles(12)
        }
        val map = mutableMapOf<CloudProviderType, CloudAccountConfig>()
        CloudProviderType.entries.forEach { map[it] = CloudManager.getAccount(context, it) }
        cloudStates = map
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 115.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Brand Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Bindas Files",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Local & Cloud File Manager",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LiquidGlassCard(
                        shape = CircleShape,
                        tint = MaterialTheme.colorScheme.primary,
                        onClick = onOpenSettings
                    ) {
                        Box(modifier = Modifier.padding(10.dp), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Tune, contentDescription = "Customize", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        }
                    }
                    LiquidGlassCard(
                        shape = CircleShape,
                        tint = ExpressivePink,
                        onClick = onLaunchScanner
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.DocumentScanner, contentDescription = "Scan", tint = ExpressivePink, modifier = Modifier.size(18.dp))
                            Text("Scan", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        if (!hasStoragePermission) {
            item {
                LiquidGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    tint = ExpressivePink,
                    onClick = onRequestPermission
                ) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Icon(Icons.Rounded.Storage, contentDescription = null, tint = ExpressivePink, modifier = Modifier.size(30.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Allow All-Files & Media Access", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Required to view files, photos, videos, archives, and documents in device storage.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Storages
        item {
            val ringColors = listOf(
                MaterialTheme.colorScheme.primary,
                MaterialTheme.colorScheme.tertiary,
                MaterialTheme.colorScheme.secondary
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Storages", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                volumes.forEach { vol ->
                    val animatedProgress by animateFloatAsState(
                        targetValue = vol.stats.usedFraction,
                        animationSpec = spring(dampingRatio = 0.7f, stiffness = 120f),
                        label = "vol_ring_${vol.name}"
                    )
                    LiquidGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onOpenPath(vol.path) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(76.dp)) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    drawArc(
                                        color = Color.White.copy(alpha = 0.14f),
                                        startAngle = 0f,
                                        sweepAngle = 360f,
                                        useCenter = false,
                                        style = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round)
                                    )
                                    drawArc(
                                        brush = Brush.sweepGradient(ringColors),
                                        startAngle = -90f,
                                        sweepAngle = animatedProgress * 360f,
                                        useCenter = false,
                                        style = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round)
                                    )
                                }
                                Text("${(animatedProgress * 100).toInt()}%", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(
                                        imageVector = if (vol.isRemovable) Icons.Rounded.SdStorage else Icons.Rounded.Smartphone,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(vol.name, style = MaterialTheme.typography.titleLarge)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "${FileItem.formatBytes(vol.stats.usedBytes)} used of ${FileItem.formatBytes(vol.stats.totalBytes)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(6.dp))
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
                                    Text(
                                        "${FileItem.formatBytes(vol.stats.freeBytes)} free · Tap to explore",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Quick Access — List Style
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Quick Access", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                quickAccessItems.forEach { qa ->
                    LiquidGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        tint = qa.color,
                        onClick = { onOpenPath(qa.path) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(qa.color.copy(alpha = 0.22f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(qa.icon, contentDescription = qa.title, tint = qa.color, modifier = Modifier.size(20.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(qa.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(qa.subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }

        // Cloud Drives — List Style
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Cloud Drives", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                CloudProviderType.entries.forEach { provider ->
                    val accent = Color(provider.accentHex)
                    val cfg = cloudStates[provider]
                    val connected = cfg?.isConnected == true
                    LiquidGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        tint = accent,
                        onClick = { onOpenCloud(provider) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(accent.copy(alpha = 0.22f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (connected) Icons.Rounded.CloudDone else Icons.Rounded.Cloud,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(provider.displayName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = if (connected) "Connected · Native Drive Browser" else "${provider.subtitle} · Tap to connect",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (connected) ExpressiveEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }

        // Categories
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Categories", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                val cats = listOf(
                    Triple(FileCategory.IMAGES, Icons.Rounded.Image, CatImageColor),
                    Triple(FileCategory.VIDEOS, Icons.Rounded.VideoFile, CatVideoColor),
                    Triple(FileCategory.AUDIO, Icons.Rounded.AudioFile, CatAudioColor),
                    Triple(FileCategory.DOCUMENTS, Icons.Rounded.Description, CatDocColor),
                    Triple(FileCategory.ARCHIVES, Icons.Rounded.FolderZip, CatArchiveColor),
                    Triple(FileCategory.CODE, Icons.Rounded.Code, CatCodeColor),
                    Triple(FileCategory.APKS, Icons.Rounded.Android, CatApkColor),
                    Triple(FileCategory.DOWNLOADS, Icons.Rounded.Download, ExpressiveCyan)
                )
                cats.chunked(4).forEach { rowItems ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        rowItems.forEach { (cat, icon, color) ->
                            LiquidGlassCard(
                                modifier = Modifier.weight(1f),
                                tint = color,
                                onClick = { onOpenCategory(cat) }
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(Brush.linearGradient(listOf(color.copy(alpha = 0.34f), color.copy(alpha = 0.14f)))),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(icon, contentDescription = cat.title, tint = color, modifier = Modifier.size(20.dp))
                                    }
                                    Text(cat.title, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Recent Files
        if (recentFiles.isNotEmpty()) {
            item { Text("Recent Files", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground) }
            items(recentFiles, key = { it.id }) { item ->
                LiquidGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onOpenFile(item) }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        FileIconBadge(item = item, size = 46.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${item.formattedSize} · ${item.kind.name}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

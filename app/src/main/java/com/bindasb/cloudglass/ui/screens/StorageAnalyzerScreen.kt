package com.bindasb.cloudglass.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bindasb.cloudglass.data.LocalFileRepository
import com.bindasb.cloudglass.data.RecycleBinManager
import com.bindasb.cloudglass.data.StorageAnalysisReport
import com.bindasb.cloudglass.data.StorageAnalyzerEngine
import com.bindasb.cloudglass.data.TrashEntry
import com.bindasb.cloudglass.model.FileItem
import com.bindasb.cloudglass.ui.components.FileIconBadge
import com.bindasb.cloudglass.ui.theme.ExpressiveAmber
import com.bindasb.cloudglass.ui.theme.ExpressiveCyan
import com.bindasb.cloudglass.ui.theme.ExpressiveEmerald
import com.bindasb.cloudglass.ui.theme.ExpressivePink
import com.bindasb.cloudglass.ui.theme.LiquidGlassCard
import kotlinx.coroutines.launch

enum class AnalyzerTab(val label: String) {
    FOLDERS("Folders"),
    LARGEST("Largest"),
    DUPLICATES("Duplicates"),
    EMPTY("Empty"),
    TRASH("Recycle Bin")
}

@Composable
fun StorageAnalyzerScreen(
    initialTab: AnalyzerTab = AnalyzerTab.FOLDERS,
    onBack: () -> Unit,
    onOpenFolder: (String) -> Unit,
    onOpenFile: (FileItem) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var selectedTab by remember(initialTab) { mutableStateOf(initialTab) }
    var isLoading by remember { mutableStateOf(true) }
    var report by remember { mutableStateOf<StorageAnalysisReport?>(null) }
    var trashItems by remember { mutableStateOf<List<TrashEntry>>(emptyList()) }

    fun refreshAll() {
        scope.launch {
            isLoading = true
            trashItems = RecycleBinManager.listTrash()
            report = StorageAnalyzerEngine.analyze()
            isLoading = false
        }
    }

    LaunchedEffect(Unit) { refreshAll() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Storage Analyzer", style = MaterialTheme.typography.titleLarge)
                    Text(
                        report?.let { "${FileItem.formatBytes(it.totalScannedBytes)} across ${it.totalFiles} files" }
                            ?: "Scanning device storage...",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = ::refreshAll) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Rescan")
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(AnalyzerTab.entries) { tab ->
                FilterChip(
                    selected = selectedTab == tab,
                    onClick = { selectedTab = tab },
                    label = {
                        val badge = when (tab) {
                            AnalyzerTab.DUPLICATES -> report?.duplicateGroups?.size?.let { if (it > 0) " ($it)" else "" } ?: ""
                            AnalyzerTab.EMPTY -> report?.emptyFolders?.size?.let { if (it > 0) " ($it)" else "" } ?: ""
                            AnalyzerTab.TRASH -> if (trashItems.isNotEmpty()) " (${trashItems.size})" else ""
                            else -> ""
                        }
                        Text("${tab.label}$badge")
                    }
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        if (isLoading && selectedTab != AnalyzerTab.TRASH) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator()
                    Text("Analyzing folders, largest files & duplicates...", style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else {
            val rep = report
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (selectedTab) {
                    AnalyzerTab.FOLDERS -> {
                        if (rep != null) {
                            items(rep.topFolders, key = { it.path }) { folder ->
                                LiquidGlassCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = { onOpenFolder(folder.path) }
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            Box(
                                                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(ExpressiveCyan.copy(alpha = 0.22f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(Icons.Rounded.Folder, contentDescription = null, tint = ExpressiveCyan)
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(folder.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text("${folder.fileCount} files", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            Text(FileItem.formatBytes(folder.sizeBytes), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                                        }
                                        LinearProgressIndicator(
                                            progress = { folder.fractionOfTotal },
                                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp))
                                        )
                                    }
                                }
                            }
                        }
                    }

                    AnalyzerTab.LARGEST -> {
                        if (rep != null) {
                            items(rep.largestFiles, key = { it.id }) { item ->
                                LiquidGlassCard(modifier = Modifier.fillMaxWidth(), onClick = { onOpenFile(item) }) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        FileIconBadge(item = item, size = 44.dp)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${item.formattedSize} · ${item.path}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        IconButton(onClick = {
                                            scope.launch {
                                                RecycleBinManager.moveToTrash(listOf(item.path))
                                                    .onSuccess { onShowMessage("Moved ${item.name} to Recycle Bin"); refreshAll() }
                                            }
                                        }) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Trash", tint = ExpressivePink)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    AnalyzerTab.DUPLICATES -> {
                        if (rep == null || rep.duplicateGroups.isEmpty()) {
                            item {
                                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                                    Text("No duplicate files (>64 KB) found.", modifier = Modifier.padding(18.dp), style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        } else {
                            items(rep.duplicateGroups, key = { it.hash }) { group ->
                                LiquidGlassCard(modifier = Modifier.fillMaxWidth(), tint = ExpressiveAmber) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("${group.files.size} Identical Copies · ${FileItem.formatBytes(group.sizeBytes)} each", style = MaterialTheme.typography.titleSmall)
                                                Text("Reclaimable: ${FileItem.formatBytes(group.wastedBytes)}", style = MaterialTheme.typography.labelSmall, color = ExpressiveAmber)
                                            }
                                            OutlinedButton(onClick = {
                                                val extras = group.files.drop(1).map { it.path }
                                                scope.launch {
                                                    RecycleBinManager.moveToTrash(extras)
                                                        .onSuccess { onShowMessage("Cleaned $it duplicate(s) to Recycle Bin"); refreshAll() }
                                                }
                                            }) {
                                                Text("Keep 1")
                                            }
                                        }
                                        group.files.forEach { f ->
                                            Text("• ${f.name} (${f.path})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    AnalyzerTab.EMPTY -> {
                        if (rep == null || rep.emptyFolders.isEmpty()) {
                            item {
                                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                                    Text("Storage is clean — no empty folders found.", modifier = Modifier.padding(18.dp), style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        } else {
                            item {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            LocalFileRepository.deleteFiles(rep.emptyFolders.map { it.path })
                                                .onSuccess { onShowMessage("Removed $it empty folder(s)"); refreshAll() }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text(" Clean All ${rep.emptyFolders.size} Empty Folders")
                                }
                            }
                            items(rep.emptyFolders, key = { it.id }) { folder ->
                                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(Icons.Rounded.Folder, contentDescription = null, tint = ExpressiveAmber)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(folder.name, style = MaterialTheme.typography.titleSmall)
                                            Text(folder.path, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    AnalyzerTab.TRASH -> {
                        if (trashItems.isEmpty()) {
                            item {
                                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                                    Text("Recycle Bin is empty.", modifier = Modifier.padding(18.dp), style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        } else {
                            item {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            RecycleBinManager.emptyTrash()
                                                .onSuccess { onShowMessage("Permanently deleted $it item(s)"); refreshAll() }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text(" Empty Recycle Bin (${trashItems.size})")
                                }
                            }
                            items(trashItems, key = { it.trashedFile.absolutePath }) { entry ->
                                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(entry.originalName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${FileItem.formatBytes(entry.sizeBytes)} · ${entry.originalPath}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        IconButton(onClick = {
                                            scope.launch {
                                                RecycleBinManager.restore(entry)
                                                    .onSuccess { onShowMessage("Restored ${entry.originalName}"); refreshAll() }
                                                    .onFailure { onShowMessage("Restore failed: ${it.message}") }
                                            }
                                        }) {
                                            Icon(Icons.Rounded.RestoreFromTrash, contentDescription = "Restore", tint = ExpressiveEmerald)
                                        }
                                        IconButton(onClick = {
                                            scope.launch {
                                                RecycleBinManager.deletePermanently(entry)
                                                    .onSuccess { onShowMessage("Deleted permanently"); refreshAll() }
                                            }
                                        }) {
                                            Icon(Icons.Rounded.DeleteForever, contentDescription = "Delete permanently", tint = ExpressivePink)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

package com.bindasb.cloudglass.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bindasb.cloudglass.data.LocalFileRepository
import com.bindasb.cloudglass.data.SortOrder
import com.bindasb.cloudglass.data.archive.ArchiveEngine
import com.bindasb.cloudglass.model.FileCategory
import com.bindasb.cloudglass.model.FileItem
import com.bindasb.cloudglass.ui.components.FileIconBadge
import com.bindasb.cloudglass.ui.theme.ExpressiveCyan
import com.bindasb.cloudglass.ui.theme.ExpressivePink
import com.bindasb.cloudglass.ui.theme.LiquidGlassCard
import com.bindasb.cloudglass.ui.theme.LocalAppearanceSettings
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileBrowserScreen(
    initialPath: String = LocalFileRepository.rootStoragePath,
    categoryFilter: FileCategory? = null,
    hasStoragePermission: Boolean = true,
    onRequestPermission: () -> Unit = {},
    onOpenFile: (FileItem) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val settings = LocalAppearanceSettings.current
    val scope = rememberCoroutineScope()
    var currentPath by remember(initialPath) { mutableStateOf(initialPath) }
    var files by remember { mutableStateOf<List<FileItem>>(emptyList()) }
    var sortOrder by remember { mutableStateOf(SortOrder.NAME_ASC) }
    var isGrid by remember(settings.defaultGridView) { mutableStateOf(settings.defaultGridView) }
    var searchQuery by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var clipboardPaths by remember { mutableStateOf<List<String>>(emptyList()) }
    var showNewDialog by remember { mutableStateOf(false) }
    var newItemName by remember { mutableStateOf("") }
    var creatingFolder by remember { mutableStateOf(true) }

    fun reload() {
        scope.launch {
            files = when {
                searchQuery.isNotBlank() -> LocalFileRepository.searchFiles(currentPath, searchQuery)
                categoryFilter != null -> LocalFileRepository.listByCategory(categoryFilter)
                else -> LocalFileRepository.listDirectory(currentPath, sortOrder, settings.showHiddenFiles)
            }
        }
    }

    BackHandler(enabled = categoryFilter == null && currentPath != LocalFileRepository.rootStoragePath) {
        File(currentPath).parentFile?.absolutePath?.let { currentPath = it }
    }

    LaunchedEffect(currentPath, sortOrder, categoryFilter, searchQuery, settings.showHiddenFiles, hasStoragePermission) {
        reload()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (categoryFilter == null && currentPath != LocalFileRepository.rootStoragePath) {
                        IconButton(onClick = {
                            File(currentPath).parentFile?.absolutePath?.let { currentPath = it }
                        }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Up")
                        }
                    }
                    Column(modifier = Modifier.weight(1f).padding(horizontal = 6.dp)) {
                        Text(
                            text = categoryFilter?.title ?: File(currentPath).name.ifBlank { "Internal Storage" },
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (categoryFilter != null) "${files.size} items" else currentPath,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { isGrid = !isGrid }) {
                        Icon(if (isGrid) Icons.Rounded.ViewList else Icons.Rounded.GridView, contentDescription = "Toggle Layout")
                    }
                    IconButton(onClick = { showSearch = !showSearch }) {
                        Icon(Icons.Rounded.Search, contentDescription = "Search")
                    }
                    Box {
                        IconButton(onClick = { showSortMenu = true }) {
                            Icon(Icons.Rounded.Sort, contentDescription = "Sort")
                        }
                        DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                            DropdownMenuItem(text = { Text("Name A–Z") }, onClick = { sortOrder = SortOrder.NAME_ASC; showSortMenu = false })
                            DropdownMenuItem(text = { Text("Name Z–A") }, onClick = { sortOrder = SortOrder.NAME_DESC; showSortMenu = false })
                            DropdownMenuItem(text = { Text("Largest First") }, onClick = { sortOrder = SortOrder.SIZE_DESC; showSortMenu = false })
                            DropdownMenuItem(text = { Text("Newest First") }, onClick = { sortOrder = SortOrder.DATE_DESC; showSortMenu = false })
                        }
                    }
                }
            }

            AnimatedVisibility(visible = showSearch) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search files & folders...") },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
                )
            }

            AnimatedVisibility(visible = selectedPaths.isNotEmpty() || clipboardPaths.isNotEmpty()) {
                LiquidGlassCard(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    tint = MaterialTheme.colorScheme.primary
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (selectedPaths.isNotEmpty()) {
                            IconButton(onClick = {
                                clipboardPaths = selectedPaths.toList()
                                selectedPaths = emptySet()
                                onShowMessage("Copied ${clipboardPaths.size} item(s)")
                            }) { Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy") }
                            IconButton(onClick = {
                                val targets = selectedPaths.map { File(it) }
                                val zipOut = File(currentPath, "archive_${System.currentTimeMillis()}.zip")
                                scope.launch {
                                    ArchiveEngine.createZip(targets, zipOut)
                                        .onSuccess { onShowMessage("Created ${it.name}"); selectedPaths = emptySet(); reload() }
                                        .onFailure { onShowMessage("ZIP error: ${it.message}") }
                                }
                            }) { Icon(Icons.Rounded.FolderZip, contentDescription = "ZIP") }
                            IconButton(onClick = {
                                scope.launch {
                                    LocalFileRepository.deleteFiles(selectedPaths.toList())
                                        .onSuccess { onShowMessage("Deleted $it item(s)"); selectedPaths = emptySet(); reload() }
                                }
                            }) { Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = ExpressivePink) }
                        }
                        if (clipboardPaths.isNotEmpty() && categoryFilter == null) {
                            IconButton(onClick = {
                                scope.launch {
                                    LocalFileRepository.copyFiles(clipboardPaths, currentPath)
                                        .onSuccess { onShowMessage("Pasted $it item(s)"); clipboardPaths = emptyList(); reload() }
                                }
                            }) { Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste") }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            val handleTap: (FileItem) -> Unit = { item ->
                val selected = selectedPaths.contains(item.path)
                when {
                    selectedPaths.isNotEmpty() -> selectedPaths = if (selected) selectedPaths - item.path else selectedPaths + item.path
                    item.isDirectory -> currentPath = item.path
                    else -> onOpenFile(item)
                }
            }
            val handleLongPress: (FileItem) -> Unit = { item ->
                selectedPaths = if (selectedPaths.contains(item.path)) selectedPaths - item.path else selectedPaths + item.path
            }

            if (isGrid) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(bottom = 115.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(files, key = { it.id }) { item ->
                        val selected = selectedPaths.contains(item.path)
                        LiquidGlassCard(
                            modifier = Modifier.combinedClickable(
                                onClick = { handleTap(item) },
                                onLongClick = { handleLongPress(item) }
                            ),
                            tint = if (selected) MaterialTheme.colorScheme.primary else null
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FileIconBadge(item = item, size = 54.dp, selected = selected)
                                Text(
                                    item.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 2,
                                    textAlign = TextAlign.Center,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    item.formattedSize,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 115.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(files, key = { it.id }) { item ->
                        val selected = selectedPaths.contains(item.path)
                        LiquidGlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = { handleTap(item) },
                                    onLongClick = { handleLongPress(item) }
                                ),
                            tint = if (selected) MaterialTheme.colorScheme.primary else null
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                FileIconBadge(item = item, size = 46.dp, selected = selected)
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

        if (categoryFilter == null) {
            FloatingActionButton(
                onClick = { showNewDialog = true },
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 104.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Create New")
            }
        }
    }

    if (showNewDialog) {
        AlertDialog(
            onDismissRequest = { showNewDialog = false },
            icon = { Icon(Icons.Rounded.CreateNewFolder, contentDescription = null) },
            title = { Text(if (creatingFolder) "New Folder" else "New File (.txt, .kt, .docx, .xlsx)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { creatingFolder = true }) { Text("Folder") }
                        TextButton(onClick = { creatingFolder = false }) { Text("File") }
                    }
                    OutlinedTextField(
                        value = newItemName,
                        onValueChange = { newItemName = it },
                        placeholder = { Text(if (creatingFolder) "Folder name" else "notes.txt or code.kt") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val clean = newItemName.trim()
                    if (clean.isNotEmpty()) {
                        scope.launch {
                            val res = if (creatingFolder) LocalFileRepository.createFolder(currentPath, clean)
                            else LocalFileRepository.createNewFile(currentPath, clean)
                            res.onSuccess { onShowMessage("Created $clean"); reload() }
                                .onFailure { onShowMessage("Error: ${it.message}") }
                        }
                    }
                    newItemName = ""
                    showNewDialog = false
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showNewDialog = false }) { Text("Cancel") } }
        )
    }
}

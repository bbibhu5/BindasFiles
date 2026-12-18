package com.bindasb.cloudglass.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.bindasb.cloudglass.data.LocalFileRepository
import com.bindasb.cloudglass.data.SortOrder
import com.bindasb.cloudglass.data.TransferClipboard
import com.bindasb.cloudglass.data.cloud.CloudManager
import com.bindasb.cloudglass.data.archive.ArchiveEngine
import com.bindasb.cloudglass.model.FileCategory
import com.bindasb.cloudglass.model.FileItem
import com.bindasb.cloudglass.ui.components.FileIconBadge
import com.bindasb.cloudglass.ui.theme.ExpressivePink
import com.bindasb.cloudglass.ui.theme.LiquidGlassCard
import com.bindasb.cloudglass.ui.theme.LocalAppearanceSettings
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    val context = LocalContext.current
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

    var showNewDialog by remember { mutableStateOf(false) }
    var newItemName by remember { mutableStateOf("") }
    var creatingFolder by remember { mutableStateOf(true) }

    var renameTarget by remember { mutableStateOf<FileItem?>(null) }
    var renameText by remember { mutableStateOf("") }
    var detailsTarget by remember { mutableStateOf<FileItem?>(null) }
    var pendingDeletePaths by remember { mutableStateOf<List<String>>(emptyList()) }

    fun reload() {
        scope.launch {
            files = when {
                searchQuery.isNotBlank() -> LocalFileRepository.searchFiles(currentPath, searchQuery)
                categoryFilter != null -> LocalFileRepository.listByCategory(categoryFilter)
                else -> LocalFileRepository.listDirectory(currentPath, sortOrder, settings.showHiddenFiles)
            }
        }
    }

    fun shareFile(item: FileItem) {
        if (item.isDirectory) {
            onShowMessage("Compress folder to ZIP first to share")
            return
        }
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(item.path))
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "*/*"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share ${item.name}"))
        }.onFailure { onShowMessage("Share failed: ${it.message}") }
    }

    BackHandler(enabled = selectedPaths.isNotEmpty() || (categoryFilter == null && currentPath != LocalFileRepository.rootStoragePath)) {
        when {
            selectedPaths.isNotEmpty() -> selectedPaths = emptySet()
            else -> File(currentPath).parentFile?.absolutePath?.let { currentPath = it }
        }
    }

    LaunchedEffect(currentPath, sortOrder, categoryFilter, searchQuery, settings.showHiddenFiles, hasStoragePermission) {
        reload()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .animateContentSize()
        ) {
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
                            text = if (selectedPaths.isNotEmpty()) "${selectedPaths.size} selected"
                            else if (categoryFilter != null) "${files.size} items"
                            else currentPath,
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

            // Full Action Toolbar (Select All, Copy, Move, Paste, ZIP, Delete, Close)
            AnimatedVisibility(visible = selectedPaths.isNotEmpty() || TransferClipboard.hasItems) {
                LiquidGlassCard(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    tint = MaterialTheme.colorScheme.primary
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (selectedPaths.isNotEmpty()) {
                            IconButton(onClick = {
                                selectedPaths = if (selectedPaths.size == files.size) emptySet()
                                else files.map { it.path }.toSet()
                            }) { Icon(Icons.Rounded.SelectAll, contentDescription = "Select All") }

                            IconButton(onClick = {
                                val chosen = files.filter { it.path in selectedPaths }
                                TransferClipboard.setLocal(chosen, move = false)
                                selectedPaths = emptySet()
                                onShowMessage("Copied ${chosen.size} item(s). Open any folder or Cloud Drive & tap Paste.")
                            }) { Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy") }

                            IconButton(onClick = {
                                val chosen = files.filter { it.path in selectedPaths }
                                TransferClipboard.setLocal(chosen, move = true)
                                selectedPaths = emptySet()
                                onShowMessage("Cut ${chosen.size} item(s). Open any folder or Cloud Drive & tap Move Here.")
                            }) { Icon(Icons.Rounded.ContentCut, contentDescription = "Move") }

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
                                pendingDeletePaths = selectedPaths.toList()
                            }) { Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = ExpressivePink) }

                            IconButton(onClick = { selectedPaths = emptySet() }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear")
                            }
                        }

                        if (TransferClipboard.hasItems && categoryFilter == null) {
                            TextButton(onClick = {
                                scope.launch {
                                    val moving = TransferClipboard.isMove
                                    onShowMessage(if (moving) "Moving items..." else "Copying items...")
                                    CloudManager.pasteEntriesToLocal(
                                        context = context,
                                        entries = TransferClipboard.entries,
                                        destDirPath = currentPath,
                                        isMove = moving
                                    ).onSuccess {
                                        onShowMessage("${if (moving) "Moved" else "Copied"} $it item(s)")
                                        TransferClipboard.clear()
                                        reload()
                                    }.onFailure { onShowMessage("Transfer failed: ${it.message}") }
                                }
                            }) {
                                Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste")
                                Text(" ${TransferClipboard.summaryLabel()}")
                            }
                            if (selectedPaths.isEmpty()) {
                                IconButton(onClick = { TransferClipboard.clear() }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear clipboard")
                                }
                            }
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
                            modifier = Modifier
                                .animateItem()
                                .combinedClickable(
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
                                Text(item.formattedSize, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                        var menuOpen by remember { mutableStateOf(false) }
                        LiquidGlassCard(
                            modifier = Modifier
                                .animateItem()
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = { handleTap(item) },
                                    onLongClick = { handleLongPress(item) }
                                ),
                            tint = if (selected) MaterialTheme.colorScheme.primary else null
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(start = 13.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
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
                                Box {
                                    IconButton(onClick = { menuOpen = true }) {
                                        Icon(Icons.Rounded.MoreVert, contentDescription = "More options")
                                    }
                                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                        DropdownMenuItem(
                                            text = { Text("Copy") },
                                            leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) },
                                            onClick = { TransferClipboard.setLocal(listOf(item), move = false); menuOpen = false; onShowMessage("Copied ${item.name}. Open any storage or Cloud Drive & tap Paste.") }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Move") },
                                            leadingIcon = { Icon(Icons.Rounded.ContentCut, null) },
                                            onClick = { TransferClipboard.setLocal(listOf(item), move = true); menuOpen = false; onShowMessage("Cut ${item.name}. Open any storage or Cloud Drive & tap Move Here.") }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Rename") },
                                            leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, null) },
                                            onClick = { renameTarget = item; renameText = item.name; menuOpen = false }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Compress ZIP") },
                                            leadingIcon = { Icon(Icons.Rounded.FolderZip, null) },
                                            onClick = {
                                                menuOpen = false
                                                scope.launch {
                                                    val out = File(File(item.path).parentFile, "${item.name}.zip")
                                                    ArchiveEngine.createZip(listOf(File(item.path)), out)
                                                        .onSuccess { onShowMessage("Created ${it.name}"); reload() }
                                                        .onFailure { onShowMessage("ZIP error: ${it.message}") }
                                                }
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Share") },
                                            leadingIcon = { Icon(Icons.Rounded.Share, null) },
                                            onClick = { menuOpen = false; shareFile(item) }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Properties") },
                                            leadingIcon = { Icon(Icons.Rounded.Info, null) },
                                            onClick = { menuOpen = false; detailsTarget = item }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Delete", color = ExpressivePink) },
                                            leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = ExpressivePink) },
                                            onClick = {
                                                menuOpen = false
                                                pendingDeletePaths = listOf(item.path)
                                            }
                                        )
                                    }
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

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename") },
            text = { OutlinedTextField(value = renameText, onValueChange = { renameText = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        LocalFileRepository.renameFile(target.path, renameText)
                            .onSuccess { onShowMessage("Renamed to ${it.name}"); reload() }
                            .onFailure { onShowMessage("Rename failed: ${it.message}") }
                        renameTarget = null
                    }
                }) { Text("Rename") }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Cancel") } }
        )
    }

    detailsTarget?.let { target ->
        val dateStr = remember(target) {
            SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(target.lastModified))
        }
        AlertDialog(
            onDismissRequest = { detailsTarget = null },
            title = { Text(target.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Type: ${target.kind.name}")
                    Text("Size: ${target.formattedSize}")
                    Text("Modified: $dateStr")
                    Text("Path: ${target.path}", style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = { TextButton(onClick = { detailsTarget = null }) { Text("Close") } }
        )
    }

    if (pendingDeletePaths.isNotEmpty()) {
        val label = if (pendingDeletePaths.size == 1) File(pendingDeletePaths.first()).name
        else "${pendingDeletePaths.size} selected items"
        AlertDialog(
            onDismissRequest = { pendingDeletePaths = emptyList() },
            icon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = ExpressivePink) },
            title = { Text("Delete permanently?") },
            text = { Text("Are you sure you want to delete \"$label\"? This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    val toDelete = pendingDeletePaths
                    pendingDeletePaths = emptyList()
                    scope.launch {
                        LocalFileRepository.deleteFiles(toDelete)
                            .onSuccess { onShowMessage("Deleted $it item(s)"); selectedPaths = emptySet(); reload() }
                            .onFailure { onShowMessage("Delete failed: ${it.message}") }
                    }
                }) { Text("Delete", color = ExpressivePink) }
            },
            dismissButton = { TextButton(onClick = { pendingDeletePaths = emptyList() }) { Text("Cancel") } }
        )
    }
}

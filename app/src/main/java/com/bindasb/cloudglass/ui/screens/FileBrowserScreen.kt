package com.bindasb.cloudglass.ui.screens

import android.content.Intent
import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.ChevronRight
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
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.ViewColumn
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.bindasb.cloudglass.data.BatchRenameEngine
import com.bindasb.cloudglass.data.BatchRenameRule
import com.bindasb.cloudglass.data.BookmarksStore
import com.bindasb.cloudglass.data.ChecksumEngine
import com.bindasb.cloudglass.data.FileChecksums
import com.bindasb.cloudglass.data.FileCryptoEngine
import com.bindasb.cloudglass.data.LocalFileRepository
import com.bindasb.cloudglass.data.RecycleBinManager
import com.bindasb.cloudglass.data.RenameCaseMode
import com.bindasb.cloudglass.data.RootFileEngine
import com.bindasb.cloudglass.data.SortOrder
import com.bindasb.cloudglass.data.TransferClipboard
import com.bindasb.cloudglass.data.archive.ArchiveEngine
import com.bindasb.cloudglass.model.FileCategory
import com.bindasb.cloudglass.model.FileItem
import com.bindasb.cloudglass.model.FileKind
import com.bindasb.cloudglass.ui.components.FileIconBadge
import com.bindasb.cloudglass.ui.theme.ExpressiveAmber
import com.bindasb.cloudglass.ui.theme.ExpressiveCyan
import com.bindasb.cloudglass.ui.theme.ExpressiveEmerald
import com.bindasb.cloudglass.ui.theme.ExpressivePink
import com.bindasb.cloudglass.ui.theme.LiquidGlassCard
import com.bindasb.cloudglass.ui.theme.LocalAppearanceSettings
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class BrowserViewMode { LIST, COMPACT, GRID }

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
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    val bookmarks by BookmarksStore.observe(context).collectAsState(initial = emptyList())
    val bookmarkedPaths = remember(bookmarks) { bookmarks.map { it.path }.toSet() }

    // Dual-pane state (Solid Explorer signature feature)
    var pane1Path by remember(initialPath) { mutableStateOf(initialPath) }
    var pane2Path by remember {
        mutableStateOf(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).absolutePath
        )
    }
    var activePane by remember { mutableIntStateOf(0) } // 0 = Pane 1, 1 = Pane 2
    var splitMode by remember(settings.dualPaneSplitDefault) { mutableStateOf(settings.dualPaneSplitDefault) }

    val currentPath = if (activePane == 0) pane1Path else pane2Path
    val otherPanePath = if (activePane == 0) pane2Path else pane1Path

    fun setActivePath(newPath: String) {
        if (activePane == 0) pane1Path = newPath else pane2Path = newPath
    }

    var pane1Files by remember { mutableStateOf<List<FileItem>>(emptyList()) }
    var pane2Files by remember { mutableStateOf<List<FileItem>>(emptyList()) }
    var sortOrder by remember { mutableStateOf(SortOrder.NAME_ASC) }
    var viewMode by remember(settings.defaultGridView) {
        mutableStateOf(if (settings.defaultGridView) BrowserViewMode.GRID else BrowserViewMode.LIST)
    }
    var searchQuery by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var reloadNonce by remember { mutableIntStateOf(0) }

    var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }

    // Dialog states
    var showNewDialog by remember { mutableStateOf(false) }
    var newItemName by remember { mutableStateOf("") }
    var creatingFolder by remember { mutableStateOf(true) }

    var renameTarget by remember { mutableStateOf<FileItem?>(null) }
    var renameText by remember { mutableStateOf("") }
    var showBatchRename by remember { mutableStateOf(false) }
    var batchRule by remember { mutableStateOf(BatchRenameRule()) }

    var cryptoTarget by remember { mutableStateOf<FileItem?>(null) }
    var cryptoDecryptMode by remember { mutableStateOf(false) }
    var cryptoPassword by remember { mutableStateOf("") }
    var cryptoDeleteSource by remember { mutableStateOf(false) }

    var detailsTarget by remember { mutableStateOf<FileItem?>(null) }
    var detailsChecksums by remember { mutableStateOf<FileChecksums?>(null) }
    var detailsFolderStats by remember { mutableStateOf<Pair<Long, Int>?>(null) }
    var chmodInput by remember { mutableStateOf("0644") }

    var pendingDeletePaths by remember { mutableStateOf<List<String>>(emptyList()) }

    val activeFiles = if (activePane == 0) pane1Files else pane2Files

    fun isRootPath(p: String): Boolean {
        val extRoot = LocalFileRepository.rootStoragePath
        return settings.rootExplorerEnabled && !p.startsWith(extRoot)
    }

    suspend fun loadForPath(path: String, applyCategory: Boolean): List<FileItem> {
        return when {
            searchQuery.isNotBlank() && applyCategory -> LocalFileRepository.searchFiles(path, searchQuery)
            categoryFilter != null && applyCategory -> LocalFileRepository.listByCategory(categoryFilter)
            isRootPath(path) -> {
                val raw = RootFileEngine.listRootDirectory(path, settings.showHiddenFiles)
                LocalFileRepository.sortFiles(raw, sortOrder, settings.foldersFirst)
            }
            else -> LocalFileRepository.listDirectory(path, sortOrder, settings.showHiddenFiles, settings.foldersFirst)
        }
    }

    fun triggerReload() { reloadNonce++ }

    LaunchedEffect(pane1Path, sortOrder, categoryFilter, searchQuery, settings.showHiddenFiles, settings.foldersFirst, settings.rootExplorerEnabled, hasStoragePermission, reloadNonce) {
        pane1Files = loadForPath(pane1Path, applyCategory = (activePane == 0 || !splitMode))
    }

    LaunchedEffect(pane2Path, sortOrder, settings.showHiddenFiles, settings.foldersFirst, settings.rootExplorerEnabled, hasStoragePermission, splitMode, activePane, reloadNonce) {
        if (splitMode || activePane == 1) {
            pane2Files = loadForPath(pane2Path, applyCategory = false)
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

    fun transferToOtherPane(paths: List<String>, move: Boolean) {
        if (paths.isEmpty()) return
        scope.launch {
            val dest = otherPanePath
            if (isRootPath(dest) || paths.any { isRootPath(it) }) {
                var ok = 0
                for (p in paths) {
                    val res = if (move) RootFileEngine.moveRoot(p, dest) else RootFileEngine.copyRoot(p, dest)
                    if (res.isSuccess) ok++
                }
                onShowMessage("${if (move) "Moved" else "Copied"} $ok item(s) to Pane ${if (activePane == 0) 2 else 1}")
                selectedPaths = emptySet()
                triggerReload()
                return@launch
            }
            val res = if (move) LocalFileRepository.moveFiles(paths, dest) else LocalFileRepository.copyFiles(paths, dest)
            res.onSuccess {
                onShowMessage("${if (move) "Moved" else "Copied"} $it item(s) to ${File(dest).name.ifBlank { "Other Pane" }}")
                selectedPaths = emptySet()
                triggerReload()
            }.onFailure { onShowMessage("Transfer failed: ${it.message}") }
        }
    }

    val canGoUp = categoryFilter == null && currentPath != LocalFileRepository.rootStoragePath && currentPath != "/"
    BackHandler(enabled = selectedPaths.isNotEmpty() || canGoUp) {
        when {
            selectedPaths.isNotEmpty() -> selectedPaths = emptySet()
            else -> File(currentPath).parentFile?.absolutePath?.let { setActivePath(it) }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .animateContentSize()
        ) {
            // Top Solid Explorer Header Bar
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (canGoUp) {
                            IconButton(onClick = {
                                File(currentPath).parentFile?.absolutePath?.let { setActivePath(it) }
                            }) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Up")
                            }
                        }
                        Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
                            Text(
                                text = categoryFilter?.title ?: File(currentPath).name.ifBlank { if (currentPath == "/") "Root (/)" else "Internal Storage" },
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (selectedPaths.isNotEmpty()) "${selectedPaths.size} selected"
                                else if (categoryFilter != null) "${activeFiles.size} items"
                                else "${activeFiles.size} items · Pane ${activePane + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (categoryFilter == null) {
                            IconButton(onClick = {
                                scope.launch {
                                    val added = BookmarksStore.toggle(context, currentPath)
                                    onShowMessage(if (added) "Bookmarked folder" else "Removed bookmark")
                                }
                            }) {
                                val starred = currentPath in bookmarkedPaths
                                Icon(
                                    imageVector = if (starred) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                    contentDescription = "Bookmark",
                                    tint = if (starred) ExpressiveAmber else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            IconButton(onClick = { splitMode = !splitMode }) {
                                Icon(
                                    imageVector = Icons.Rounded.ViewColumn,
                                    contentDescription = "Split Dual-Pane",
                                    tint = if (splitMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        IconButton(onClick = {
                            viewMode = when (viewMode) {
                                BrowserViewMode.LIST -> BrowserViewMode.COMPACT
                                BrowserViewMode.COMPACT -> BrowserViewMode.GRID
                                BrowserViewMode.GRID -> BrowserViewMode.LIST
                            }
                        }) {
                            Icon(
                                imageVector = when (viewMode) {
                                    BrowserViewMode.LIST -> Icons.Rounded.ViewList
                                    BrowserViewMode.COMPACT -> Icons.Rounded.ViewAgenda
                                    BrowserViewMode.GRID -> Icons.Rounded.GridView
                                },
                                contentDescription = "View Mode"
                            )
                        }
                        IconButton(onClick = { showSearch = !showSearch }) {
                            Icon(Icons.Rounded.Search, contentDescription = "Search")
                        }
                        Box {
                            IconButton(onClick = { showSortMenu = true }) {
                                Icon(Icons.Rounded.Sort, contentDescription = "Sort")
                            }
                            DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                                SortOrder.entries.forEach { order ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                order.label,
                                                fontWeight = if (sortOrder == order) FontWeight.Bold else FontWeight.Normal,
                                                color = if (sortOrder == order) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                            )
                                        },
                                        onClick = { sortOrder = order; showSortMenu = false }
                                    )
                                }
                            }
                        }
                    }

                    // Dual-Pane Tab Switcher + Interactive Breadcrumbs
                    if (categoryFilter == null) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = activePane == 0,
                                onClick = { activePane = 0; selectedPaths = emptySet() },
                                label = {
                                    Text(
                                        "1 · ${File(pane1Path).name.ifBlank { if (pane1Path == "/") "/" else "Internal" }}",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = activePane == 1,
                                onClick = { activePane = 1; selectedPaths = emptySet() },
                                label = {
                                    Text(
                                        "2 · ${File(pane2Path).name.ifBlank { if (pane2Path == "/") "/" else "Internal" }}",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                            if (settings.rootExplorerEnabled) {
                                FilterChip(
                                    selected = currentPath == "/",
                                    onClick = { setActivePath(if (currentPath == "/") LocalFileRepository.rootStoragePath else "/") },
                                    label = { Text("/") }
                                )
                            }
                        }

                        // Tappable Breadcrumb Trail
                        val crumbs = remember(currentPath) { buildBreadcrumbs(currentPath) }
                        LazyRow(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            items(crumbs) { (label, fullPath) ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { setActivePath(fullPath) }
                                        .padding(horizontal = 6.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (fullPath == currentPath) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (fullPath != currentPath) {
                                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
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
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                )
            }

            // Action Toolbar (Select All, Copy, Move, Send to Other Pane, Batch Rename, ZIP, Delete, Paste)
            AnimatedVisibility(visible = selectedPaths.isNotEmpty() || TransferClipboard.hasItems) {
                LiquidGlassCard(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    tint = MaterialTheme.colorScheme.primary
                ) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (selectedPaths.isNotEmpty()) {
                            item {
                                IconButton(onClick = {
                                    selectedPaths = if (selectedPaths.size == activeFiles.size) emptySet()
                                    else activeFiles.map { it.path }.toSet()
                                }) { Icon(Icons.Rounded.SelectAll, contentDescription = "Select All") }
                            }
                            item {
                                IconButton(onClick = {
                                    val chosen = activeFiles.filter { it.path in selectedPaths }
                                    TransferClipboard.setLocal(chosen, move = false)
                                    selectedPaths = emptySet()
                                    onShowMessage("Copied ${chosen.size} item(s). Open destination & tap Paste.")
                                }) { Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy") }
                            }
                            item {
                                IconButton(onClick = {
                                    val chosen = activeFiles.filter { it.path in selectedPaths }
                                    TransferClipboard.setLocal(chosen, move = true)
                                    selectedPaths = emptySet()
                                    onShowMessage("Cut ${chosen.size} item(s). Open destination & tap Move Here.")
                                }) { Icon(Icons.Rounded.ContentCut, contentDescription = "Move") }
                            }
                            if (categoryFilter == null) {
                                item {
                                    TextButton(onClick = { transferToOtherPane(selectedPaths.toList(), move = false) }) {
                                        Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Text(" Copy→P${if (activePane == 0) 2 else 1}")
                                    }
                                }
                                item {
                                    TextButton(onClick = { transferToOtherPane(selectedPaths.toList(), move = true) }) {
                                        Icon(Icons.AutoMirrored.Rounded.CompareArrows, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Text(" Move→P${if (activePane == 0) 2 else 1}")
                                    }
                                }
                            }
                            if (selectedPaths.size > 1) {
                                item {
                                    IconButton(onClick = {
                                        batchRule = BatchRenameRule()
                                        showBatchRename = true
                                    }) { Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = "Batch Rename") }
                                }
                            }
                            item {
                                IconButton(onClick = {
                                    val targets = selectedPaths.map { File(it) }
                                    val zipOut = File(currentPath, "archive_${System.currentTimeMillis()}.zip")
                                    scope.launch {
                                        ArchiveEngine.createZip(targets, zipOut)
                                            .onSuccess { onShowMessage("Created ${it.name}"); selectedPaths = emptySet(); triggerReload() }
                                            .onFailure { onShowMessage("ZIP error: ${it.message}") }
                                    }
                                }) { Icon(Icons.Rounded.FolderZip, contentDescription = "ZIP") }
                            }
                            item {
                                IconButton(onClick = {
                                    pendingDeletePaths = selectedPaths.toList()
                                }) { Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = ExpressivePink) }
                            }
                            item {
                                IconButton(onClick = { selectedPaths = emptySet() }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear")
                                }
                            }
                        }

                        if (TransferClipboard.hasItems && categoryFilter == null) {
                            item {
                                TextButton(onClick = {
                                    scope.launch {
                                        val moving = TransferClipboard.isMove
                                        if (isRootPath(currentPath)) {
                                            var ok = 0
                                            for (p in TransferClipboard.paths) {
                                                val r = if (moving) RootFileEngine.moveRoot(p, currentPath) else RootFileEngine.copyRoot(p, currentPath)
                                                if (r.isSuccess) ok++
                                            }
                                            onShowMessage("${if (moving) "Moved" else "Copied"} $ok item(s) via Root")
                                            TransferClipboard.clear()
                                            triggerReload()
                                            return@launch
                                        }
                                        val res = if (moving) LocalFileRepository.moveFiles(TransferClipboard.paths, currentPath)
                                        else LocalFileRepository.copyFiles(TransferClipboard.paths, currentPath)
                                        res.onSuccess {
                                            onShowMessage("${if (moving) "Moved" else "Copied"} $it item(s)")
                                            TransferClipboard.clear()
                                            triggerReload()
                                        }.onFailure { onShowMessage("Transfer failed: ${it.message}") }
                                    }
                                }) {
                                    Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste")
                                    Text(" ${TransferClipboard.summaryLabel()}")
                                }
                            }
                            if (selectedPaths.isEmpty()) {
                                item {
                                    IconButton(onClick = { TransferClipboard.clear() }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear clipboard")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            fun openOrDecrypt(item: FileItem) {
                if (item.kind == FileKind.ENCRYPTED) {
                    cryptoTarget = item
                    cryptoDecryptMode = true
                    cryptoPassword = ""
                    cryptoDeleteSource = false
                } else {
                    onOpenFile(item)
                }
            }

            if (splitMode && categoryFilter == null) {
                // Side-by-side Solid Explorer Dual-Pane Split View
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PaneListColumn(
                        title = "Pane 1 · ${File(pane1Path).name.ifBlank { "/" }}",
                        isActive = activePane == 0,
                        files = pane1Files,
                        selectedPaths = if (activePane == 0) selectedPaths else emptySet(),
                        compact = true,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        onFocusPane = { if (activePane != 0) { activePane = 0; selectedPaths = emptySet() } },
                        onTap = { item ->
                            activePane = 0
                            val sel = selectedPaths.contains(item.path)
                            when {
                                selectedPaths.isNotEmpty() -> selectedPaths = if (sel) selectedPaths - item.path else selectedPaths + item.path
                                item.isDirectory -> pane1Path = item.path
                                else -> openOrDecrypt(item)
                            }
                        },
                        onLongPress = { item ->
                            activePane = 0
                            selectedPaths = if (selectedPaths.contains(item.path)) selectedPaths - item.path else selectedPaths + item.path
                        }
                    )
                    PaneListColumn(
                        title = "Pane 2 · ${File(pane2Path).name.ifBlank { "/" }}",
                        isActive = activePane == 1,
                        files = pane2Files,
                        selectedPaths = if (activePane == 1) selectedPaths else emptySet(),
                        compact = true,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        onFocusPane = { if (activePane != 1) { activePane = 1; selectedPaths = emptySet() } },
                        onTap = { item ->
                            activePane = 1
                            val sel = selectedPaths.contains(item.path)
                            when {
                                selectedPaths.isNotEmpty() -> selectedPaths = if (sel) selectedPaths - item.path else selectedPaths + item.path
                                item.isDirectory -> pane2Path = item.path
                                else -> openOrDecrypt(item)
                            }
                        },
                        onLongPress = { item ->
                            activePane = 1
                            selectedPaths = if (selectedPaths.contains(item.path)) selectedPaths - item.path else selectedPaths + item.path
                        }
                    )
                }
            } else {
                val handleTap: (FileItem) -> Unit = { item ->
                    val selected = selectedPaths.contains(item.path)
                    when {
                        selectedPaths.isNotEmpty() -> selectedPaths = if (selected) selectedPaths - item.path else selectedPaths + item.path
                        item.isDirectory -> setActivePath(item.path)
                        else -> openOrDecrypt(item)
                    }
                }
                val handleLongPress: (FileItem) -> Unit = { item ->
                    selectedPaths = if (selectedPaths.contains(item.path)) selectedPaths - item.path else selectedPaths + item.path
                }

                if (viewMode == BrowserViewMode.GRID) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        contentPadding = PaddingValues(bottom = 115.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(activeFiles, key = { it.id }) { item ->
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
                    val compact = viewMode == BrowserViewMode.COMPACT
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 115.dp),
                        verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 10.dp)
                    ) {
                        items(activeFiles, key = { it.id }) { item ->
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
                                    modifier = Modifier.fillMaxWidth().padding(
                                        start = 12.dp,
                                        top = if (compact) 7.dp else 11.dp,
                                        bottom = if (compact) 7.dp else 11.dp,
                                        end = 4.dp
                                    ),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    FileIconBadge(item = item, size = if (compact) 36.dp else 46.dp, selected = selected)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            item.name,
                                            style = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val meta = if (item.permissions != null) {
                                            "${item.formattedSize} · ${item.permissions}"
                                        } else {
                                            "${item.formattedSize} · ${item.kind.name}"
                                        }
                                        Text(
                                            meta,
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
                                                onClick = { TransferClipboard.setLocal(listOf(item), move = false); menuOpen = false; onShowMessage("Copied ${item.name}") }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Move") },
                                                leadingIcon = { Icon(Icons.Rounded.ContentCut, null) },
                                                onClick = { TransferClipboard.setLocal(listOf(item), move = true); menuOpen = false; onShowMessage("Cut ${item.name}") }
                                            )
                                            if (categoryFilter == null) {
                                                DropdownMenuItem(
                                                    text = { Text("Copy to Pane ${if (activePane == 0) 2 else 1}") },
                                                    leadingIcon = { Icon(Icons.Rounded.SwapHoriz, null) },
                                                    onClick = { menuOpen = false; transferToOtherPane(listOf(item.path), move = false) }
                                                )
                                            }
                                            if (item.isDirectory) {
                                                DropdownMenuItem(
                                                    text = { Text(if (item.path in bookmarkedPaths) "Remove Bookmark" else "Bookmark Folder") },
                                                    leadingIcon = { Icon(Icons.Rounded.Bookmark, null) },
                                                    onClick = {
                                                        menuOpen = false
                                                        scope.launch {
                                                            val added = BookmarksStore.toggle(context, item.path)
                                                            onShowMessage(if (added) "Bookmarked ${item.name}" else "Removed bookmark")
                                                        }
                                                    }
                                                )
                                            }
                                            DropdownMenuItem(
                                                text = { Text("Rename") },
                                                leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, null) },
                                                onClick = { renameTarget = item; renameText = item.name; menuOpen = false }
                                            )
                                            if (!item.isDirectory) {
                                                val isEnc = item.kind == FileKind.ENCRYPTED
                                                DropdownMenuItem(
                                                    text = { Text(if (isEnc) "Decrypt (AES-256)" else "Encrypt (AES-256)") },
                                                    leadingIcon = { Icon(if (isEnc) Icons.Rounded.LockOpen else Icons.Rounded.Lock, null) },
                                                    onClick = {
                                                        menuOpen = false
                                                        cryptoTarget = item
                                                        cryptoDecryptMode = isEnc
                                                        cryptoPassword = ""
                                                        cryptoDeleteSource = false
                                                    }
                                                )
                                            }
                                            DropdownMenuItem(
                                                text = { Text("Compress ZIP") },
                                                leadingIcon = { Icon(Icons.Rounded.FolderZip, null) },
                                                onClick = {
                                                    menuOpen = false
                                                    scope.launch {
                                                        val out = File(File(item.path).parentFile, "${item.name}.zip")
                                                        ArchiveEngine.createZip(listOf(File(item.path)), out)
                                                            .onSuccess { onShowMessage("Created ${it.name}"); triggerReload() }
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
                                                text = { Text("Properties & Checksums") },
                                                leadingIcon = { Icon(Icons.Rounded.Info, null) },
                                                onClick = {
                                                    menuOpen = false
                                                    detailsTarget = item
                                                    detailsChecksums = null
                                                    detailsFolderStats = null
                                                    chmodInput = if (item.isDirectory) "0755" else "0644"
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Delete", color = ExpressivePink) },
                                                leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = ExpressivePink) },
                                                onClick = { menuOpen = false; pendingDeletePaths = listOf(item.path) }
                                            )
                                        }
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

    // New Folder / File Dialog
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
                            val res = if (creatingFolder && isRootPath(currentPath)) {
                                RootFileEngine.mkdirRoot(currentPath, clean).map { File(currentPath, clean) }
                            } else if (creatingFolder) {
                                LocalFileRepository.createFolder(currentPath, clean)
                            } else {
                                LocalFileRepository.createNewFile(currentPath, clean)
                            }
                            res.onSuccess { onShowMessage("Created $clean"); triggerReload() }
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

    // Single Rename Dialog
    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename") },
            text = { OutlinedTextField(value = renameText, onValueChange = { renameText = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        LocalFileRepository.renameFile(target.path, renameText)
                            .onSuccess { onShowMessage("Renamed to ${it.name}"); triggerReload() }
                            .onFailure { onShowMessage("Rename failed: ${it.message}") }
                        renameTarget = null
                    }
                }) { Text("Rename") }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Cancel") } }
        )
    }

    // Solid Explorer Batch Rename Dialog
    if (showBatchRename) {
        val selectedItems = remember(activeFiles, selectedPaths) { activeFiles.filter { it.path in selectedPaths } }
        val previews = remember(selectedItems, batchRule) { BatchRenameEngine.preview(selectedItems, batchRule) }
        AlertDialog(
            onDismissRequest = { showBatchRename = false },
            title = { Text("Batch Rename (${selectedItems.size} items)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = batchRule.prefix,
                            onValueChange = { batchRule = batchRule.copy(prefix = it) },
                            label = { Text("Prefix") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = batchRule.suffix,
                            onValueChange = { batchRule = batchRule.copy(suffix = it) },
                            label = { Text("Suffix") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = batchRule.findText,
                            onValueChange = { batchRule = batchRule.copy(findText = it) },
                            label = { Text("Find") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = batchRule.replaceText,
                            onValueChange = { batchRule = batchRule.copy(replaceText = it) },
                            label = { Text("Replace") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = batchRule.addNumbering, onCheckedChange = { batchRule = batchRule.copy(addNumbering = it) })
                        Text("Auto-number (_01, _02...)")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RenameCaseMode.entries.forEach { mode ->
                            FilterChip(
                                selected = batchRule.caseMode == mode,
                                onClick = { batchRule = batchRule.copy(caseMode = mode) },
                                label = { Text(mode.label) }
                            )
                        }
                    }
                    Text("Preview:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    previews.take(3).forEach { (oldItem, newName) ->
                        Text("${oldItem.name} → $newName", style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        BatchRenameEngine.apply(selectedItems, batchRule)
                            .onSuccess { onShowMessage("Batch renamed $it item(s)"); selectedPaths = emptySet(); triggerReload() }
                            .onFailure { onShowMessage("Batch rename error: ${it.message}") }
                        showBatchRename = false
                    }
                }) { Text("Apply") }
            },
            dismissButton = { TextButton(onClick = { showBatchRename = false }) { Text("Cancel") } }
        )
    }

    // AES-256 Encrypt / Decrypt Dialog
    cryptoTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { cryptoTarget = null },
            icon = { Icon(if (cryptoDecryptMode) Icons.Rounded.LockOpen else Icons.Rounded.Lock, contentDescription = null, tint = ExpressivePink) },
            title = { Text(if (cryptoDecryptMode) "Decrypt Vault File" else "Encrypt with AES-256") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(target.name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    OutlinedTextField(
                        value = cryptoPassword,
                        onValueChange = { cryptoPassword = it },
                        label = { Text("Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = cryptoDeleteSource, onCheckedChange = { cryptoDeleteSource = it })
                        Text(if (cryptoDecryptMode) "Delete encrypted file after unlock" else "Delete original after encrypting")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val pwd = cryptoPassword
                    val del = cryptoDeleteSource
                    val decrypt = cryptoDecryptMode
                    cryptoTarget = null
                    scope.launch {
                        val res = if (decrypt) FileCryptoEngine.decryptFile(File(target.path), pwd, del)
                        else FileCryptoEngine.encryptFile(File(target.path), pwd, del)
                        res.onSuccess {
                            onShowMessage(if (decrypt) "Decrypted ${it.name}" else "Encrypted ${it.name}")
                            triggerReload()
                        }.onFailure {
                            onShowMessage("Vault error: ${it.message}")
                        }
                    }
                }) { Text(if (cryptoDecryptMode) "Decrypt" else "Encrypt") }
            },
            dismissButton = { TextButton(onClick = { cryptoTarget = null }) { Text("Cancel") } }
        )
    }

    // Rich Properties + Checksums + Root chmod Dialog
    detailsTarget?.let { target ->
        val dateStr = remember(target) {
            SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(target.lastModified))
        }
        LaunchedEffect(target.path) {
            if (target.isDirectory && !target.isRootEntry) {
                detailsFolderStats = LocalFileRepository.computeFolderStats(target.path)
            }
        }
        AlertDialog(
            onDismissRequest = { detailsTarget = null },
            title = { Text(target.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Type: ${target.kind.name}")
                    if (target.isDirectory) {
                        val st = detailsFolderStats
                        Text("Contents: ${st?.let { "${it.second} files (${FileItem.formatBytes(it.first)})" } ?: "Calculating..."}")
                    } else {
                        Text("Size: ${target.formattedSize}")
                    }
                    Text("Modified: $dateStr")
                    if (target.permissions != null) {
                        Text("Permissions: ${target.permissions}")
                    }
                    Text("Path: ${target.path}", style = MaterialTheme.typography.bodySmall)

                    if (!target.isDirectory && !target.isRootEntry) {
                        if (detailsChecksums == null) {
                            OutlinedButton(onClick = {
                                scope.launch {
                                    ChecksumEngine.compute(File(target.path))
                                        .onSuccess { detailsChecksums = it }
                                        .onFailure { onShowMessage("Checksum error: ${it.message}") }
                                }
                            }) {
                                Text("Calculate MD5 / SHA-1 / SHA-256")
                            }
                        } else {
                            val cs = detailsChecksums!!
                            Text("MD5: ${cs.md5}", style = MaterialTheme.typography.labelSmall, modifier = Modifier.clickable {
                                clipboard.setText(AnnotatedString(cs.md5)); onShowMessage("Copied MD5")
                            })
                            Text("SHA-1: ${cs.sha1}", style = MaterialTheme.typography.labelSmall, modifier = Modifier.clickable {
                                clipboard.setText(AnnotatedString(cs.sha1)); onShowMessage("Copied SHA-1")
                            })
                            Text("SHA-256: ${cs.sha256}", style = MaterialTheme.typography.labelSmall, modifier = Modifier.clickable {
                                clipboard.setText(AnnotatedString(cs.sha256)); onShowMessage("Copied SHA-256")
                            })
                        }
                    }

                    if (settings.rootExplorerEnabled) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = chmodInput,
                                onValueChange = { chmodInput = it },
                                label = { Text("chmod") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(onClick = {
                                scope.launch {
                                    RootFileEngine.chmod(target.path, chmodInput)
                                        .onSuccess { onShowMessage("Applied chmod $chmodInput"); triggerReload() }
                                        .onFailure { onShowMessage("chmod failed: ${it.message}") }
                                }
                            }) {
                                Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text(" Set")
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { detailsTarget = null }) { Text("Close") } }
        )
    }

    // Delete Confirmation (supports Recycle Bin or Permanent Delete)
    if (pendingDeletePaths.isNotEmpty()) {
        val label = if (pendingDeletePaths.size == 1) File(pendingDeletePaths.first()).name
        else "${pendingDeletePaths.size} selected items"
        val useTrash = settings.useRecycleBin && !pendingDeletePaths.any { isRootPath(it) }
        AlertDialog(
            onDismissRequest = { pendingDeletePaths = emptyList() },
            icon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = ExpressivePink) },
            title = { Text(if (useTrash) "Move to Recycle Bin?" else "Delete permanently?") },
            text = {
                Text(
                    if (useTrash) "Move \"$label\" to Recycle Bin? You can restore it anytime from Storage Analyzer."
                    else "Are you sure you want to permanently delete \"$label\"? This cannot be undone."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val toDelete = pendingDeletePaths
                    pendingDeletePaths = emptyList()
                    scope.launch {
                        if (toDelete.any { isRootPath(it) }) {
                            var ok = 0
                            for (p in toDelete) if (RootFileEngine.deleteRoot(p).isSuccess) ok++
                            onShowMessage("Root deleted $ok item(s)")
                            selectedPaths = emptySet()
                            triggerReload()
                            return@launch
                        }
                        val res = if (useTrash) RecycleBinManager.moveToTrash(toDelete)
                        else LocalFileRepository.deleteFiles(toDelete)
                        res.onSuccess {
                            onShowMessage(if (useTrash) "Moved $it item(s) to Recycle Bin" else "Deleted $it item(s)")
                            selectedPaths = emptySet()
                            triggerReload()
                        }.onFailure { onShowMessage("Delete failed: ${it.message}") }
                    }
                }) { Text(if (useTrash) "Move to Bin" else "Delete", color = ExpressivePink) }
            },
            dismissButton = { TextButton(onClick = { pendingDeletePaths = emptyList() }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PaneListColumn(
    title: String,
    isActive: Boolean,
    files: List<FileItem>,
    selectedPaths: Set<String>,
    compact: Boolean,
    modifier: Modifier = Modifier,
    onFocusPane: () -> Unit,
    onTap: (FileItem) -> Unit,
    onLongPress: (FileItem) -> Unit
) {
    LiquidGlassCard(
        modifier = modifier.clickable { onFocusPane() },
        tint = if (isActive) MaterialTheme.colorScheme.primary else null
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(8.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                items(files, key = { it.id }) { item ->
                    val sel = item.path in selectedPaths
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (sel) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else Color.Transparent)
                            .combinedClickable(
                                onClick = { onTap(item) },
                                onLongClick = { onLongPress(item) }
                            )
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FileIconBadge(item = item, size = if (compact) 30.dp else 38.dp, selected = sel)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(item.formattedSize, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

private fun buildBreadcrumbs(path: String): List<Pair<String, String>> {
    val extRoot = LocalFileRepository.rootStoragePath
    if (path == "/") return listOf("/" to "/")
    if (path.startsWith(extRoot)) {
        val rel = path.removePrefix(extRoot).trim('/')
        val out = mutableListOf("Internal" to extRoot)
        if (rel.isNotEmpty()) {
            var acc = extRoot
            for (seg in rel.split('/')) {
                acc = "$acc/$seg"
                out.add(seg to acc)
            }
        }
        return out
    }
    val out = mutableListOf("/" to "/")
    var acc = ""
    for (seg in path.trim('/').split('/').filter { it.isNotEmpty() }) {
        acc = "$acc/$seg"
        out.add(seg to acc)
    }
    return out
}

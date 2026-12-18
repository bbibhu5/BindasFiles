package com.bindasb.cloudglass.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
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
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bindasb.cloudglass.data.TransferClipboard
import com.bindasb.cloudglass.data.cloud.CloudManager
import com.bindasb.cloudglass.model.CloudAccountConfig
import com.bindasb.cloudglass.model.CloudProviderType
import com.bindasb.cloudglass.model.FileItem
import com.bindasb.cloudglass.ui.components.FileIconBadge
import com.bindasb.cloudglass.ui.theme.ExpressiveCyan
import com.bindasb.cloudglass.ui.theme.ExpressiveEmerald
import com.bindasb.cloudglass.ui.theme.ExpressivePink
import com.bindasb.cloudglass.ui.theme.LiquidGlassCard
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CloudHubScreen(
    initialProvider: CloudProviderType? = null,
    onOpenDownloadedFile: (FileItem) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var accounts by remember { mutableStateOf<Map<CloudProviderType, CloudAccountConfig>>(emptyMap()) }
    var activeProvider by remember { mutableStateOf<CloudProviderType?>(null) }
    var connectDialogProvider by remember { mutableStateOf<CloudProviderType?>(null) }

    var folderStack by remember { mutableStateOf<List<Pair<String, String>>>(listOf("" to "Root")) }
    var files by remember { mutableStateOf<List<FileItem>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isGrid by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var pendingDeleteItems by remember { mutableStateOf<List<FileItem>>(emptyList()) }

    fun refreshAccounts(onReady: (Map<CloudProviderType, CloudAccountConfig>) -> Unit = {}) {
        scope.launch {
            val map = mutableMapOf<CloudProviderType, CloudAccountConfig>()
            CloudProviderType.entries.forEach { map[it] = CloudManager.getAccount(context, it) }
            accounts = map
            onReady(map)
        }
    }

    fun loadCloudFolder(provider: CloudProviderType, folderId: String) {
        scope.launch {
            loading = true
            errorMsg = null
            CloudManager.listFiles(context, provider, folderId)
                .onSuccess { files = it }
                .onFailure {
                    files = emptyList()
                    errorMsg = it.message ?: "Unable to load ${provider.displayName}"
                }
            loading = false
        }
    }

    fun openProvider(provider: CloudProviderType, map: Map<CloudProviderType, CloudAccountConfig> = accounts) {
        if (map[provider]?.isConnected == true) {
            activeProvider = provider
            folderStack = listOf("" to provider.displayName)
            selectedIds = emptySet()
            searchQuery = ""
            loadCloudFolder(provider, "")
        } else {
            connectDialogProvider = provider
        }
    }

    LaunchedEffect(initialProvider) {
        refreshAccounts { map ->
            if (initialProvider != null) {
                openProvider(initialProvider, map)
            }
        }
    }

    BackHandler(enabled = activeProvider != null) {
        when {
            selectedIds.isNotEmpty() -> selectedIds = emptySet()
            folderStack.size > 1 -> {
                val nextStack = folderStack.dropLast(1)
                folderStack = nextStack
                activeProvider?.let { loadCloudFolder(it, nextStack.last().first) }
            }
            else -> {
                activeProvider = null
                files = emptyList()
                errorMsg = null
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            if (activeProvider == null) {
                Text("Cloud Drives", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
                Text(
                    "100% Native Cloud File Browser · Copy & Move between Storages",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(14.dp))

                LazyColumn(
                    contentPadding = PaddingValues(bottom = 115.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(CloudProviderType.entries) { provider ->
                        val cfg = accounts[provider]
                        val connected = cfg?.isConnected == true
                        val accent = Color(provider.accentHex)
                        LiquidGlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            tint = accent,
                            onClick = { openProvider(provider) }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(accent.copy(alpha = 0.22f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (connected) Icons.Rounded.CloudDone else Icons.Rounded.Cloud,
                                        contentDescription = null,
                                        tint = accent
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(provider.displayName, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = if (connected) "Connected · Tap to browse natively" else provider.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (connected) ExpressiveEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (connected) {
                                    IconButton(onClick = {
                                        scope.launch {
                                            CloudManager.disconnectAccount(context, provider)
                                            refreshAccounts()
                                            onShowMessage("Disconnected ${provider.displayName}")
                                        }
                                    }) {
                                        Icon(Icons.Rounded.LinkOff, contentDescription = "Disconnect")
                                    }
                                } else {
                                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            } else {
                val provider = activeProvider!!
                val currentFolderId = folderStack.last().first
                val currentFolderName = folderStack.last().second
                val visibleFiles = remember(files, searchQuery) {
                    if (searchQuery.isBlank()) files
                    else files.filter { it.name.contains(searchQuery, ignoreCase = true) }
                }

                // Native Top Bar (matches FileBrowserScreen)
                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = {
                            if (folderStack.size > 1) {
                                val nextStack = folderStack.dropLast(1)
                                folderStack = nextStack
                                loadCloudFolder(provider, nextStack.last().first)
                            } else {
                                activeProvider = null
                                files = emptyList()
                            }
                        }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(currentFolderName, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = if (selectedIds.isNotEmpty()) "${selectedIds.size} selected" else "${visibleFiles.size} items · ${provider.displayName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { isGrid = !isGrid }) {
                            Icon(if (isGrid) Icons.Rounded.ViewList else Icons.Rounded.GridView, contentDescription = "Layout")
                        }
                        IconButton(onClick = { showSearch = !showSearch }) {
                            Icon(Icons.Rounded.Search, contentDescription = "Search")
                        }
                        IconButton(onClick = { loadCloudFolder(provider, currentFolderId) }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh")
                        }
                    }
                }

                AnimatedVisibility(visible = showSearch) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search in ${provider.displayName}...") },
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    )
                }

                // Native Selection & Cross-Storage Paste Toolbar
                AnimatedVisibility(visible = selectedIds.isNotEmpty() || TransferClipboard.hasItems) {
                    LiquidGlassCard(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        tint = MaterialTheme.colorScheme.primary
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (selectedIds.isNotEmpty()) {
                                IconButton(onClick = {
                                    selectedIds = if (selectedIds.size == visibleFiles.size) emptySet()
                                    else visibleFiles.map { it.id }.toSet()
                                }) { Icon(Icons.Rounded.SelectAll, contentDescription = "Select All") }

                                IconButton(onClick = {
                                    val chosen = visibleFiles.filter { it.id in selectedIds }
                                    TransferClipboard.setCloud(chosen, provider, move = false)
                                    selectedIds = emptySet()
                                    onShowMessage("Copied ${chosen.size} item(s). Open Local Storage or any Drive & tap Paste.")
                                }) { Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy") }

                                IconButton(onClick = {
                                    val chosen = visibleFiles.filter { it.id in selectedIds }
                                    TransferClipboard.setCloud(chosen, provider, move = true)
                                    selectedIds = emptySet()
                                    onShowMessage("Cut ${chosen.size} item(s). Open destination & tap Move Here.")
                                }) { Icon(Icons.Rounded.ContentCut, contentDescription = "Move") }

                                IconButton(onClick = {
                                    pendingDeleteItems = visibleFiles.filter { it.id in selectedIds }
                                }) { Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = ExpressivePink) }

                                IconButton(onClick = { selectedIds = emptySet() }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear")
                                }
                            }

                            if (TransferClipboard.hasItems) {
                                TextButton(onClick = {
                                    scope.launch {
                                        loading = true
                                        CloudManager.pasteEntriesToCloud(
                                            context = context,
                                            entries = TransferClipboard.entries,
                                            destProvider = provider,
                                            destFolderIdOrUrl = currentFolderId,
                                            isMove = TransferClipboard.isMove
                                        ).onSuccess { count ->
                                            val verb = if (TransferClipboard.isMove) "Moved" else "Copied"
                                            TransferClipboard.clear()
                                            onShowMessage("$verb $count file(s) to ${provider.displayName}")
                                            loadCloudFolder(provider, currentFolderId)
                                        }.onFailure {
                                            loading = false
                                            onShowMessage("Transfer failed: ${it.message}")
                                        }
                                    }
                                }) {
                                    Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste")
                                    Text(" ${TransferClipboard.summaryLabel()}")
                                }
                                if (selectedIds.isEmpty()) {
                                    IconButton(onClick = { TransferClipboard.clear() }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear clipboard")
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                if (loading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = ExpressiveCyan)
                    }
                } else if (errorMsg != null) {
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth(), tint = ExpressivePink) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Connection Needed", style = MaterialTheme.typography.titleMedium)
                            Text(errorMsg!!, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { connectDialogProvider = provider }) { Text("Update Credentials / Token") }
                                TextButton(onClick = { loadCloudFolder(provider, currentFolderId) }) { Text("Retry") }
                            }
                        }
                    }
                } else if (visibleFiles.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("This folder is empty", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    val handleTap: (FileItem) -> Unit = { item ->
                        val isSel = selectedIds.contains(item.id)
                        when {
                            selectedIds.isNotEmpty() -> selectedIds = if (isSel) selectedIds - item.id else selectedIds + item.id
                            item.isDirectory -> {
                                folderStack = folderStack + (item.path to item.name)
                                loadCloudFolder(provider, item.path)
                            }
                            else -> {
                                scope.launch {
                                    onShowMessage("Opening ${item.name}...")
                                    val cacheName = if (item.mimeType.startsWith("application/vnd.google-apps.") && !item.name.endsWith(".pdf")) "${item.name}.pdf" else item.name
                                    val dest = File(context.cacheDir, "cloud_cache/$cacheName")
                                    CloudManager.downloadFile(context, provider, item, dest)
                                        .onSuccess { onOpenDownloadedFile(FileItem.fromLocalFile(it)) }
                                        .onFailure { onShowMessage("Open failed: ${it.message}") }
                                }
                            }
                        }
                    }
                    val handleLongPress: (FileItem) -> Unit = { item ->
                        selectedIds = if (selectedIds.contains(item.id)) selectedIds - item.id else selectedIds + item.id
                    }

                    if (isGrid) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            contentPadding = PaddingValues(bottom = 115.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(visibleFiles, key = { it.id }) { item ->
                                val selected = selectedIds.contains(item.id)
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
                                        FileIconBadge(item = item, size = 52.dp, selected = selected)
                                        Text(item.name, style = MaterialTheme.typography.labelLarge, maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis)
                                        Text(item.formattedSize, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 115.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(visibleFiles, key = { it.id }) { item ->
                                val selected = selectedIds.contains(item.id)
                                var menuOpen by remember { mutableStateOf(false) }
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
                                                Icon(Icons.Rounded.MoreVert, contentDescription = "More")
                                            }
                                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                                DropdownMenuItem(
                                                    text = { Text("Copy to Storage / Drive") },
                                                    leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) },
                                                    onClick = {
                                                        menuOpen = false
                                                        TransferClipboard.setCloud(listOf(item), provider, move = false)
                                                        onShowMessage("Copied ${item.name}. Navigate to destination & tap Paste.")
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Move to Storage / Drive") },
                                                    leadingIcon = { Icon(Icons.Rounded.ContentCut, null) },
                                                    onClick = {
                                                        menuOpen = false
                                                        TransferClipboard.setCloud(listOf(item), provider, move = true)
                                                        onShowMessage("Cut ${item.name}. Navigate to destination & tap Move Here.")
                                                    }
                                                )
                                                if (!item.isDirectory) {
                                                    DropdownMenuItem(
                                                        text = { Text("Save to Downloads") },
                                                        leadingIcon = { Icon(Icons.Rounded.Download, null) },
                                                        onClick = {
                                                            menuOpen = false
                                                            scope.launch {
                                                                val dlDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                                                                CloudManager.downloadFile(context, provider, item, File(dlDir, item.name))
                                                                    .onSuccess { onShowMessage("Saved to Downloads/${it.name}") }
                                                                    .onFailure { onShowMessage("Download failed: ${it.message}") }
                                                            }
                                                        }
                                                    )
                                                }
                                                DropdownMenuItem(
                                                    text = { Text("Delete", color = ExpressivePink) },
                                                    leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = ExpressivePink) },
                                                    onClick = {
                                                        menuOpen = false
                                                        pendingDeleteItems = listOf(item)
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
            }
        }

        if (activeProvider != null) {
            FloatingActionButton(
                onClick = { showNewFolderDialog = true },
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 104.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "New Folder")
            }
        }
    }

    // Native Connect Dialog (OAuth Token or WebDAV credentials)
    connectDialogProvider?.let { provider ->
        val existing = accounts[provider]
        var tokenInput by remember(provider) { mutableStateOf(existing?.accessToken.orEmpty()) }
        var urlInput by remember(provider) { mutableStateOf(existing?.endpointUrl.orEmpty()) }
        var userInput by remember(provider) { mutableStateOf(existing?.email.orEmpty()) }
        var passInput by remember(provider) { mutableStateOf(existing?.password.orEmpty()) }

        AlertDialog(
            onDismissRequest = { connectDialogProvider = null },
            title = { Text("Connect ${provider.displayName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(provider.authHint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (provider == CloudProviderType.WEBDAV) {
                        OutlinedTextField(value = urlInput, onValueChange = { urlInput = it }, label = { Text("WebDAV Server URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = userInput, onValueChange = { userInput = it }, label = { Text("Username / Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = passInput, onValueChange = { passInput = it }, label = { Text("Password") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    } else {
                        if (provider.oauthUrl.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(provider.oauthUrl)))
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.OpenInBrowser, contentDescription = null)
                                Text("  Get Access Token in Browser")
                            }
                        }
                        OutlinedTextField(
                            value = tokenInput,
                            onValueChange = { tokenInput = it },
                            label = { Text("Access Token / Session ID") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        val cfg = if (provider == CloudProviderType.WEBDAV) {
                            CloudAccountConfig(provider, true, email = userInput, password = passInput, endpointUrl = urlInput)
                        } else {
                            CloudAccountConfig(provider, true, accessToken = tokenInput)
                        }
                        CloudManager.saveAccount(context, cfg)
                        connectDialogProvider = null
                        refreshAccounts { map -> openProvider(provider, map) }
                    }
                }) { Text("Connect") }
            },
            dismissButton = { TextButton(onClick = { connectDialogProvider = null }) { Text("Cancel") } }
        )
    }

    if (showNewFolderDialog && activeProvider != null) {
        val provider = activeProvider!!
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            icon = { Icon(Icons.Rounded.CreateNewFolder, contentDescription = null) },
            title = { Text("New Folder in ${provider.displayName}") },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    placeholder = { Text("Folder name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val clean = newFolderName.trim()
                    newFolderName = ""
                    showNewFolderDialog = false
                    if (clean.isNotEmpty()) {
                        scope.launch {
                            CloudManager.createFolder(context, provider, folderStack.last().first, clean)
                                .onSuccess {
                                    onShowMessage("Created folder $clean")
                                    loadCloudFolder(provider, folderStack.last().first)
                                }
                                .onFailure { onShowMessage("Error: ${it.message}") }
                        }
                    }
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showNewFolderDialog = false }) { Text("Cancel") } }
        )
    }

    if (pendingDeleteItems.isNotEmpty() && activeProvider != null) {
        val provider = activeProvider!!
        val label = if (pendingDeleteItems.size == 1) pendingDeleteItems.first().name
        else "${pendingDeleteItems.size} selected items"
        AlertDialog(
            onDismissRequest = { pendingDeleteItems = emptyList() },
            icon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = ExpressivePink) },
            title = { Text("Delete from ${provider.displayName}?") },
            text = { Text("Are you sure you want to delete \"$label\"? This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    val targets = pendingDeleteItems
                    pendingDeleteItems = emptyList()
                    scope.launch {
                        var deleted = 0
                        targets.forEach { item ->
                            CloudManager.deleteItem(context, provider, item).onSuccess { deleted++ }
                        }
                        selectedIds = emptySet()
                        onShowMessage("Deleted $deleted item(s)")
                        loadCloudFolder(provider, folderStack.last().first)
                    }
                }) { Text("Delete", color = ExpressivePink) }
            },
            dismissButton = { TextButton(onClick = { pendingDeleteItems = emptyList() }) { Text("Cancel") } }
        )
    }
}

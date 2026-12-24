package com.bindasb.cloudglass.ui.screens

import android.net.Uri
import android.os.Environment
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bindasb.cloudglass.data.cloud.CloudAccount
import com.bindasb.cloudglass.data.cloud.CloudConnectionStore
import com.bindasb.cloudglass.data.cloud.CloudFileEntry
import com.bindasb.cloudglass.data.cloud.CloudProtocolEngine
import com.bindasb.cloudglass.data.cloud.CloudProviderType
import com.bindasb.cloudglass.model.FileItem
import com.bindasb.cloudglass.ui.components.FileIconBadge
import com.bindasb.cloudglass.ui.theme.ExpressiveCyan
import com.bindasb.cloudglass.ui.theme.ExpressiveEmerald
import com.bindasb.cloudglass.ui.theme.ExpressivePink
import com.bindasb.cloudglass.ui.theme.LiquidGlassCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Solid Explorer-style "New Cloud Connection" Setup Wizard.
 */
@Composable
fun CloudWizardScreen(
    onBack: () -> Unit,
    onSaved: (CloudAccount) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedProvider by remember { mutableStateOf<CloudProviderType?>(null) }
    var displayName by remember { mutableStateOf("") }
    var hostOrUrl by remember { mutableStateOf("") }
    var portText by remember { mutableStateOf("443") }
    var username by remember { mutableStateOf("") }
    var passwordOrToken by remember { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }
    var testStatus by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = selectedProvider != null) {
        selectedProvider = null
        testStatus = null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    if (selectedProvider != null) {
                        selectedProvider = null
                        testStatus = null
                    } else onBack()
                }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        selectedProvider?.let { "Connect ${it.displayName}" } ?: "New Cloud Connection",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        selectedProvider?.protocolLabel ?: "Choose a cloud drive or network server",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        val provider = selectedProvider
        if (provider == null) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(bottom = 28.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(CloudProviderType.entries) { p ->
                    val accent = Color(p.accentHex)
                    LiquidGlassCard(
                        tint = accent,
                        onClick = {
                            selectedProvider = p
                            displayName = p.displayName
                            hostOrUrl = p.defaultUrl
                            portText = p.defaultPort.toString()
                            username = ""
                            passwordOrToken = ""
                            testStatus = null
                        }
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier.size(46.dp).clip(RoundedCornerShape(16.dp)).background(accent.copy(alpha = 0.24f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Cloud, contentDescription = null, tint = accent, modifier = Modifier.size(26.dp))
                            }
                            Text(p.displayName, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
                            Text(p.protocolLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth(), tint = Color(provider.accentHex)) {
                        Text(
                            provider.setupHint,
                            modifier = Modifier.padding(14.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                item {
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = displayName,
                                onValueChange = { displayName = it },
                                label = { Text("Connection Name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            if (!provider.usesOAuthToken) {
                                OutlinedTextField(
                                    value = hostOrUrl,
                                    onValueChange = { hostOrUrl = it },
                                    label = { Text(if (provider == CloudProviderType.FTP) "Server Host / IP" else "WebDAV Server URL") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (provider == CloudProviderType.FTP) {
                                    OutlinedTextField(
                                        value = portText,
                                        onValueChange = { portText = it },
                                        label = { Text("Port (default 21)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                OutlinedTextField(
                                    value = username,
                                    onValueChange = { username = it },
                                    label = { Text("Username / Email") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = passwordOrToken,
                                    onValueChange = { passwordOrToken = it },
                                    label = { Text("Password / App Password") },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else {
                                OutlinedTextField(
                                    value = passwordOrToken,
                                    onValueChange = { passwordOrToken = it },
                                    label = { Text("OAuth 2.0 Access Token") },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            testStatus?.let { status ->
                                Text(
                                    status,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (status.startsWith("Connected")) ExpressiveEmerald else ExpressivePink
                                )
                            }

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        val draft = CloudAccount(
                                            name = displayName.ifBlank { provider.displayName },
                                            provider = provider,
                                            hostOrUrl = hostOrUrl.trim(),
                                            port = portText.toIntOrNull() ?: provider.defaultPort,
                                            username = username.trim(),
                                            passwordOrToken = passwordOrToken.trim()
                                        )
                                        scope.launch {
                                            testing = true
                                            testStatus = "Testing connection..."
                                            CloudProtocolEngine.testConnection(draft)
                                                .onSuccess { count -> testStatus = "Connected! Found $count item(s) in root." }
                                                .onFailure { err -> testStatus = "Error: ${err.message}" }
                                            testing = false
                                        }
                                    },
                                    enabled = !testing,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(if (testing) "Testing..." else "Test")
                                }

                                Button(
                                    onClick = {
                                        val acc = CloudAccount(
                                            name = displayName.ifBlank { provider.displayName },
                                            provider = provider,
                                            hostOrUrl = hostOrUrl.trim(),
                                            port = portText.toIntOrNull() ?: provider.defaultPort,
                                            username = username.trim(),
                                            passwordOrToken = passwordOrToken.trim()
                                        )
                                        scope.launch {
                                            CloudConnectionStore.save(context, acc)
                                            onShowMessage("Saved ${acc.name}")
                                            onSaved(acc)
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text(" Connect")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Unified Cloud & Network File Browser for any connected Solid Explorer-style account.
 */
@Composable
fun CloudBrowserScreen(
    account: CloudAccount,
    onBack: () -> Unit,
    onOpenDownloadedFile: (FileItem) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val rootId = remember(account) {
        when (account.provider) {
            CloudProviderType.GOOGLE_DRIVE -> "root"
            CloudProviderType.DROPBOX -> ""
            else -> account.rootPath.ifBlank { "/" }
        }
    }

    var navStack by remember(account.id) { mutableStateOf(listOf(account.name to rootId)) }
    val currentTitle = navStack.last().first
    val currentFolderId = navStack.last().second

    var entries by remember { mutableStateOf<List<CloudFileEntry>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showNewFolder by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }

    fun reload() {
        scope.launch {
            isLoading = true
            errorMsg = null
            CloudProtocolEngine.listFolder(account, currentFolderId)
                .onSuccess { entries = it }
                .onFailure { errorMsg = it.message ?: "Connection failed" }
            isLoading = false
        }
    }

    LaunchedEffect(currentFolderId) { reload() }

    BackHandler(enabled = navStack.size > 1) {
        navStack = navStack.dropLast(1)
    }

    val uploadPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                onShowMessage("Uploading to ${account.name}...")
                val tempFile = withContext(Dispatchers.IO) {
                    var fileName = "upload_${System.currentTimeMillis()}"
                    context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0 && c.moveToFirst()) fileName = c.getString(idx) ?: fileName
                    }
                    val tmp = File(context.cacheDir, fileName)
                    context.contentResolver.openInputStream(uri)?.use { inp ->
                        FileOutputStream(tmp).use { out -> inp.copyTo(out, 32 * 1024) }
                    }
                    tmp
                }
                CloudProtocolEngine.uploadFile(account, currentFolderId, tempFile)
                    .onSuccess {
                        onShowMessage("Uploaded ${tempFile.name}")
                        tempFile.delete()
                        reload()
                    }
                    .onFailure { err ->
                        tempFile.delete()
                        onShowMessage("Upload failed: ${err.message}")
                    }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), tint = Color(account.provider.accentHex)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        if (navStack.size > 1) navStack = navStack.dropLast(1) else onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(currentTitle, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${account.provider.displayName} · ${entries.size} items", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { uploadPicker.launch(arrayOf("*/*")) }) {
                        Icon(Icons.Rounded.CloudUpload, contentDescription = "Upload", tint = ExpressiveCyan)
                    }
                    IconButton(onClick = ::reload) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh")
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            when {
                isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                errorMsg != null -> {
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth(), tint = ExpressivePink) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Connection Error", style = MaterialTheme.typography.titleMedium, color = ExpressivePink)
                            Text(errorMsg.orEmpty(), style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(onClick = ::reload) { Text("Retry") }
                        }
                    }
                }
                entries.isEmpty() -> {
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text("This cloud folder is empty.", modifier = Modifier.padding(18.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 90.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(entries, key = { it.id }) { entry ->
                            val pseudoItem = FileItem(
                                id = entry.id,
                                name = entry.name,
                                path = entry.remotePath,
                                isDirectory = entry.isDirectory,
                                sizeBytes = entry.sizeBytes,
                                lastModified = entry.lastModified,
                                kind = entry.kind,
                                cloudProviderId = account.id
                            )
                            LiquidGlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    if (entry.isDirectory) {
                                        navStack = navStack + (entry.name to entry.remotePath)
                                    } else {
                                        scope.launch {
                                            onShowMessage("Opening ${entry.name}...")
                                            val cacheOut = File(context.cacheDir, "cloud_preview_${entry.name}")
                                            CloudProtocolEngine.downloadFile(account, entry, cacheOut)
                                                .onSuccess { f -> onOpenDownloadedFile(FileItem.fromLocalFile(f)) }
                                                .onFailure { err -> onShowMessage("Open failed: ${err.message}") }
                                        }
                                    }
                                }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    FileIconBadge(item = pseudoItem, size = 44.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(entry.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(entry.formattedSize, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (!entry.isDirectory) {
                                        IconButton(onClick = {
                                            scope.launch {
                                                onShowMessage("Downloading ${entry.name}...")
                                                val dlDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "BindasCloud")
                                                val out = File(dlDir, entry.name)
                                                CloudProtocolEngine.downloadFile(account, entry, out)
                                                    .onSuccess { onShowMessage("Saved to Downloads/BindasCloud/${it.name}") }
                                                    .onFailure { onShowMessage("Download failed: ${it.message}") }
                                            }
                                        }) {
                                            Icon(Icons.Rounded.CloudDownload, contentDescription = "Download", tint = ExpressiveCyan)
                                        }
                                    }
                                    IconButton(onClick = {
                                        scope.launch {
                                            CloudProtocolEngine.deleteEntry(account, entry)
                                                .onSuccess { onShowMessage("Deleted ${entry.name}"); reload() }
                                                .onFailure { onShowMessage("Delete failed: ${it.message}") }
                                        }
                                    }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = ExpressivePink)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showNewFolder = true },
            shape = CircleShape,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp)
        ) {
            Icon(Icons.Rounded.CreateNewFolder, contentDescription = "New Cloud Folder")
        }
    }

    if (showNewFolder) {
        AlertDialog(
            onDismissRequest = { showNewFolder = false },
            title = { Text("New Cloud Folder") },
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
                    showNewFolder = false
                    if (clean.isNotEmpty()) {
                        scope.launch {
                            CloudProtocolEngine.createFolder(account, currentFolderId, clean)
                                .onSuccess { onShowMessage("Created folder $clean"); reload() }
                                .onFailure { onShowMessage("Create failed: ${it.message}") }
                        }
                    }
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showNewFolder = false }) { Text("Cancel") } }
        )
    }
}

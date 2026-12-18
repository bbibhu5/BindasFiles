package com.bindasb.cloudglass.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bindasb.cloudglass.data.cloud.CloudManager
import com.bindasb.cloudglass.model.CloudAccountConfig
import com.bindasb.cloudglass.model.CloudProviderType
import com.bindasb.cloudglass.model.FileItem
import com.bindasb.cloudglass.ui.components.FileIconBadge
import com.bindasb.cloudglass.ui.theme.ExpressiveCyan
import com.bindasb.cloudglass.ui.theme.ExpressiveEmerald
import com.bindasb.cloudglass.ui.theme.LiquidGlassCard
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun CloudHubScreen(
    onOpenDownloadedFile: (FileItem) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var accounts by remember { mutableStateOf<Map<CloudProviderType, CloudAccountConfig>>(emptyMap()) }
    var activeProvider by remember { mutableStateOf<CloudProviderType?>(null) }
    var folderStack by remember { mutableStateOf<List<String>>(emptyList()) }
    var cloudFiles by remember { mutableStateOf<List<FileItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var loginDialogProvider by remember { mutableStateOf<CloudProviderType?>(null) }

    fun refreshAccounts() {
        scope.launch {
            val map = mutableMapOf<CloudProviderType, CloudAccountConfig>()
            CloudProviderType.entries.forEach { map[it] = CloudManager.getAccount(context, it) }
            accounts = map
        }
    }

    fun loadCloudFolder(provider: CloudProviderType, folderId: String = "") {
        scope.launch {
            isLoading = true
            CloudManager.listFiles(context, provider, folderId)
                .onSuccess { cloudFiles = it }
                .onFailure { onShowMessage(it.message ?: "Failed to load ${provider.displayName}") }
            isLoading = false
        }
    }

    BackHandler(enabled = activeProvider != null) {
        if (folderStack.size > 1) {
            val prev = folderStack.dropLast(1)
            folderStack = prev
            loadCloudFolder(activeProvider!!, prev.last())
        } else {
            activeProvider = null
            folderStack = emptyList()
            cloudFiles = emptyList()
        }
    }

    LaunchedEffect(Unit) { refreshAccounts() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        if (activeProvider == null) {
            Text("Cloud Drives", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
            Text(
                "Sign in to Google Drive, OneDrive, Dropbox, MEGA & WebDAV",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))

            LazyColumn(
                contentPadding = PaddingValues(bottom = 115.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(CloudProviderType.entries) { provider ->
                    val cfg = accounts[provider]
                    val connected = cfg?.isConnected == true
                    val accent = Color(provider.accentHex)
                    LiquidGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        tint = accent,
                        onClick = {
                            if (connected) {
                                activeProvider = provider
                                folderStack = listOf("")
                                loadCloudFolder(provider, "")
                            } else {
                                loginDialogProvider = provider
                            }
                        }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = 0.24f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (connected) Icons.Rounded.CloudDone else Icons.Rounded.Cloud,
                                    contentDescription = null,
                                    tint = accent
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(provider.displayName, style = MaterialTheme.typography.titleLarge)
                                Text(
                                    text = if (connected) {
                                        "Signed in · ${cfg?.email?.ifBlank { "Connected" }}"
                                    } else provider.subtitle,
                                    style = MaterialTheme.typography.bodyMedium,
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
                                        onShowMessage("Signed out of ${provider.displayName}")
                                    }
                                }) {
                                    Icon(Icons.Rounded.LinkOff, contentDescription = "Sign out")
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val provider = activeProvider!!
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        if (folderStack.size > 1) {
                            val prev = folderStack.dropLast(1)
                            folderStack = prev
                            loadCloudFolder(provider, prev.last())
                        } else {
                            activeProvider = null
                            folderStack = emptyList()
                            cloudFiles = emptyList()
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Text(provider.displayName, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(12.dp))
            if (isLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 115.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(cloudFiles, key = { it.id }) { item ->
                        LiquidGlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                if (item.isDirectory) {
                                    folderStack = folderStack + item.path
                                    loadCloudFolder(provider, item.path)
                                } else {
                                    scope.launch {
                                        val cacheOut = File(context.cacheDir, "cloud_cache/${item.name}")
                                        onShowMessage("Downloading ${item.name}...")
                                        CloudManager.downloadFile(context, provider, item, cacheOut)
                                            .onSuccess { localFile -> onOpenDownloadedFile(FileItem.fromLocalFile(localFile)) }
                                            .onFailure { onShowMessage("Download failed: ${it.message}") }
                                    }
                                }
                            }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                FileIconBadge(item = item, size = 44.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(item.formattedSize, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (!item.isDirectory) {
                                    Icon(Icons.Rounded.Download, contentDescription = "Open", tint = ExpressiveCyan)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    loginDialogProvider?.let { provider ->
        var email by remember(provider) { mutableStateOf(accounts[provider]?.email.orEmpty()) }
        var password by remember(provider) { mutableStateOf(accounts[provider]?.password.orEmpty()) }
        var serverUrl by remember(provider) { mutableStateOf(accounts[provider]?.endpointUrl.orEmpty()) }
        var showPassword by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { loginDialogProvider = null },
            title = { Text("Sign in to ${provider.displayName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(provider.authHint, style = MaterialTheme.typography.bodyMedium)
                    if (provider == CloudProviderType.WEBDAV) {
                        OutlinedTextField(
                            value = serverUrl,
                            onValueChange = { serverUrl = it },
                            label = { Text("Server URL (https://...)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("Email ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "Toggle password visibility"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (provider.oauthUrl.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(provider.oauthUrl)))
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Open ${provider.displayName} Web Sign-In")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (email.isBlank() || password.isBlank()) {
                        onShowMessage("Please enter both Email ID and Password")
                        return@TextButton
                    }
                    scope.launch {
                        CloudManager.saveAccount(
                            context,
                            CloudAccountConfig(
                                type = provider,
                                isConnected = true,
                                email = email,
                                password = password,
                                endpointUrl = serverUrl
                            )
                        )
                        refreshAccounts()
                        loginDialogProvider = null
                        onShowMessage("Signed in to ${provider.displayName} as $email")
                    }
                }) { Text("Sign In") }
            },
            dismissButton = { TextButton(onClick = { loginDialogProvider = null }) { Text("Cancel") } }
        )
    }
}

package com.bindasb.cloudglass.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bindasb.cloudglass.data.cloud.CloudAccount
import com.bindasb.cloudglass.data.cloud.CloudCategory
import com.bindasb.cloudglass.data.cloud.CloudConnectionStore
import com.bindasb.cloudglass.data.cloud.CloudFileEntry
import com.bindasb.cloudglass.data.cloud.CloudOAuthEngine
import com.bindasb.cloudglass.data.cloud.CloudProtocolEngine
import com.bindasb.cloudglass.data.cloud.CloudProviderType
import com.bindasb.cloudglass.model.FileItem
import com.bindasb.cloudglass.ui.components.FileIconBadge
import com.bindasb.cloudglass.ui.theme.ExpressiveCyan
import com.bindasb.cloudglass.ui.theme.ExpressiveEmerald
import com.bindasb.cloudglass.ui.theme.ExpressivePink
import com.bindasb.cloudglass.ui.theme.LiquidGlassCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Solid Explorer-style 3-Step Cloud Connection & Interactive Login Wizard:
 * Step 1: Select Cloud or Network Service
 * Step 2: Interactive Browser Sign-In (OAuth 2.0 PKCE / Nextcloud Login v2 / SAF / WebDAV / FTP)
 * Step 3: Verify & Confirm Connection
 */
@Composable
fun CloudWizardScreen(
    onBack: () -> Unit,
    onSaved: (CloudAccount) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var step by remember { mutableIntStateOf(1) }
    var selectedProvider by remember { mutableStateOf<CloudProviderType?>(null) }

    // Connection fields
    var displayName by remember { mutableStateOf("") }
    var hostOrUrl by remember { mutableStateOf("") }
    var portText by remember { mutableStateOf("443") }
    var username by remember { mutableStateOf("") }
    var passwordOrToken by remember { mutableStateOf("") }
    var refreshToken by remember { mutableStateOf("") }
    var expiresAtMs by remember { mutableStateOf(0L) }
    var accountEmail by remember { mutableStateOf("") }
    var clientId by remember { mutableStateOf("") }
    var safTreeUri by remember { mutableStateOf("") }

    // UI states
    var showPassword by remember { mutableStateOf(false) }
    var anonymousFtp by remember { mutableStateOf(false) }
    var manualTokenMode by remember { mutableStateOf(false) }
    var manualNextcloudMode by remember { mutableStateOf(false) }
    var waitingForBrowser by remember { mutableStateOf(false) }
    var authStatus by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    var testStatus by remember { mutableStateOf<String?>(null) }

    // Observe OAuth deep link callback from MainActivity
    val oauthCallbackUri by CloudOAuthEngine.callbackUri.collectAsState()

    LaunchedEffect(oauthCallbackUri) {
        val uri = oauthCallbackUri ?: return@LaunchedEffect
        CloudOAuthEngine.clearCallback()
        waitingForBrowser = false
        authStatus = "Completing sign-in..."
        CloudOAuthEngine.handleOAuthCallback(uri)
            .onSuccess { (prov, result) ->
                selectedProvider = prov
                passwordOrToken = result.accessToken
                refreshToken = result.refreshToken
                expiresAtMs = result.expiresAtMs
                accountEmail = result.accountEmail
                displayName = if (result.accountEmail.isNotBlank()) "${prov.displayName} (${result.accountEmail})" else prov.displayName
                authStatus = "Signed in as ${result.accountEmail.ifBlank { result.displayName }}"
                step = 3
            }
            .onFailure { err ->
                authStatus = "Sign-in failed: ${err.message}"
            }
    }

    // SAF System Cloud / Network Drive picker
    val safTreeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, flags)
            }
            safTreeUri = uri.toString()
            val label = runCatching {
                val docId = DocumentsContract.getTreeDocumentId(uri)
                docId.substringAfterLast(':').substringAfterLast('/').ifBlank { uri.authority ?: "Cloud Drive" }
            }.getOrDefault("Cloud Drive")
            displayName = label
            accountEmail = uri.authority ?: "Android Storage Provider"
            step = 3
        }
    }

    fun goBackStep() {
        when {
            step > 1 -> {
                waitingForBrowser = false
                step -= 1
                if (step == 1) selectedProvider = null
            }
            else -> onBack()
        }
    }

    BackHandler(enabled = step > 1) { goBackStep() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Solid Explorer-style Wizard Top Bar with Step Indicator
        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = ::goBackStep) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    val title = when (step) {
                        1 -> "New Cloud Connection"
                        2 -> selectedProvider?.let { "Sign in to ${it.displayName}" } ?: "Sign In"
                        else -> "Confirm Connection"
                    }
                    val subtitle = when (step) {
                        1 -> "Step 1 of 3 · Select cloud or network service"
                        2 -> "Step 2 of 3 · ${selectedProvider?.protocolLabel ?: "Authentication"}"
                        else -> "Step 3 of 3 · Verify & save connection"
                    }
                    Text(title, style = MaterialTheme.typography.titleLarge)
                    Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // STEP 1: Solid Explorer Grouped Service Selector
        if (step == 1) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CloudCategory.entries.forEach { category ->
                    item {
                        Text(
                            category.title,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 6.dp, start = 4.dp)
                        )
                    }
                    val providers = CloudProviderType.entries.filter { it.category == category }
                    items(providers, key = { it.name }) { p ->
                        val accent = Color(p.accentHex)
                        LiquidGlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            tint = accent,
                            onClick = {
                                selectedProvider = p
                                displayName = p.displayName
                                hostOrUrl = p.defaultUrl
                                portText = p.defaultPort.toString()
                                username = ""
                                passwordOrToken = ""
                                refreshToken = ""
                                expiresAtMs = 0L
                                accountEmail = ""
                                safTreeUri = ""
                                showPassword = false
                                anonymousFtp = false
                                manualTokenMode = false
                                manualNextcloudMode = false
                                waitingForBrowser = false
                                authStatus = null
                                testStatus = null
                                scope.launch {
                                    clientId = if (p.usesOAuthLogin) {
                                        CloudConnectionStore.getSavedClientId(context, p)
                                    } else ""
                                }
                                step = 2
                            }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(
                                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(accent.copy(alpha = 0.24f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Cloud, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(p.displayName, style = MaterialTheme.typography.titleMedium)
                                    Text(p.protocolLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        // STEP 2: Provider-Specific Solid Explorer Login Flow
        if (step == 2 && selectedProvider != null) {
            val provider = selectedProvider!!
            val accent = Color(provider.accentHex)

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth(), tint = accent) {
                        Text(
                            provider.setupHint,
                            modifier = Modifier.padding(14.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                when {
                    // 1-Tap Android System Cloud / SAF Drive
                    provider.isSafProvider -> {
                        item {
                            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text("Mount System Cloud or Network Folder", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Tap below to choose any cloud or network storage registered on your phone (e.g. Nextcloud app, Round Sync, SMB/CIFS provider, USB/SD).",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Button(
                                        onClick = { safTreeLauncher.launch(null) },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Text(" Pick Cloud or Network Drive")
                                    }
                                }
                            }
                        }
                    }

                    // Solid Explorer Interactive Browser Sign-In (Google Drive, OneDrive, Dropbox)
                    provider.usesOAuthLogin -> {
                        item {
                            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    if (!manualTokenMode) {
                                        Text("Browser Sign-In (Recommended)", style = MaterialTheme.typography.titleMedium)
                                        OutlinedTextField(
                                            value = clientId,
                                            onValueChange = { clientId = it },
                                            label = { Text("${provider.displayName} OAuth Client ID (saved once)") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )

                                        val redirectUri = CloudOAuthEngine.redirectUriFor(provider)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = {
                                                    clipboard.setText(AnnotatedString(redirectUri))
                                                    onShowMessage("Copied Redirect URI: $redirectUri")
                                                },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Text(" Copy Redirect")
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    val url = CloudOAuthEngine.developerConsoleUrlFor(provider)
                                                    if (url.isNotBlank()) {
                                                        runCatching {
                                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                                        }
                                                    }
                                                },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Text(" Get Client ID")
                                            }
                                        }

                                        Text(
                                            "Redirect URI: $redirectUri",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )

                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    if (clientId.isNotBlank()) {
                                                        CloudConnectionStore.saveClientId(context, provider, clientId)
                                                    }
                                                    waitingForBrowser = true
                                                    authStatus = "Opening ${provider.displayName} sign-in in browser..."
                                                    CloudOAuthEngine.launchBrowserOAuth(context, provider, clientId)
                                                        .onFailure { err ->
                                                            waitingForBrowser = false
                                                            authStatus = err.message
                                                        }
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Icon(Icons.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Text(" Sign in with ${provider.displayName}")
                                        }

                                        if (waitingForBrowser) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                                Text(
                                                    "Waiting for browser sign-in to return to Bindas Files...",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = ExpressiveCyan
                                                )
                                            }
                                        }
                                    } else {
                                        Text("Direct Access Token Login", style = MaterialTheme.typography.titleMedium)
                                        OutlinedTextField(
                                            value = passwordOrToken,
                                            onValueChange = { passwordOrToken = it },
                                            label = { Text("${provider.displayName} Access Token") },
                                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                            trailingIcon = {
                                                IconButton(onClick = { showPassword = !showPassword }) {
                                                    Icon(if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = "Toggle")
                                                }
                                            },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Button(
                                            onClick = {
                                                if (passwordOrToken.isBlank()) {
                                                    authStatus = "Please enter an access token"
                                                } else {
                                                    step = 3
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("Continue")
                                        }
                                    }

                                    authStatus?.let { st ->
                                        Text(
                                            st,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (st.startsWith("Signed in")) ExpressiveEmerald else ExpressivePink
                                        )
                                    }

                                    TextButton(
                                        onClick = {
                                            manualTokenMode = !manualTokenMode
                                            authStatus = null
                                        },
                                        modifier = Modifier.align(Alignment.End)
                                    ) {
                                        Text(if (manualTokenMode) "Use Browser Sign-In instead" else "Or sign in with Access Token")
                                    }
                                }
                            }
                        }
                    }

                    // Nextcloud Login Flow v2 (Zero Client ID, 1-Tap Browser Approval!)
                    provider.supportsNextcloudLoginV2 && !manualNextcloudMode -> {
                        item {
                            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text("Nextcloud Browser Login", style = MaterialTheme.typography.titleMedium)
                                    OutlinedTextField(
                                        value = hostOrUrl,
                                        onValueChange = { hostOrUrl = it },
                                        label = { Text("Nextcloud Server URL (e.g. https://cloud.example.com)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    Button(
                                        onClick = {
                                            scope.launch {
                                                waitingForBrowser = true
                                                authStatus = "Contacting Nextcloud server..."
                                                CloudOAuthEngine.startNextcloudLoginV2(hostOrUrl)
                                                    .onSuccess { init ->
                                                        authStatus = "Approve Bindas Files in your browser..."
                                                        runCatching {
                                                            context.startActivity(
                                                                Intent(Intent.ACTION_VIEW, Uri.parse(init.loginUrl))
                                                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                            )
                                                        }
                                                        // Poll up to 90 seconds for browser approval
                                                        var credsFound = false
                                                        for (attempt in 0 until 45) {
                                                            if (!waitingForBrowser) break
                                                            delay(2000)
                                                            val creds = CloudOAuthEngine.pollNextcloudLoginV2(init.pollEndpoint, init.pollToken)
                                                            if (creds != null) {
                                                                val encUser = Uri.encode(creds.loginName)
                                                                hostOrUrl = "${creds.server}/remote.php/dav/files/$encUser/"
                                                                username = creds.loginName
                                                                passwordOrToken = creds.appPassword
                                                                accountEmail = creds.loginName
                                                                displayName = "Nextcloud (${creds.loginName})"
                                                                waitingForBrowser = false
                                                                authStatus = "Authorized as ${creds.loginName}"
                                                                credsFound = true
                                                                step = 3
                                                                break
                                                            }
                                                        }
                                                        if (!credsFound && waitingForBrowser) {
                                                            waitingForBrowser = false
                                                            authStatus = "Login timed out. Tap again or use manual login."
                                                        }
                                                    }
                                                    .onFailure { err ->
                                                        waitingForBrowser = false
                                                        authStatus = "Error: ${err.message}"
                                                    }
                                            }
                                        },
                                        enabled = !waitingForBrowser,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Text(if (waitingForBrowser) " Waiting for Browser Approval..." else " Log in with Browser")
                                    }

                                    authStatus?.let { st ->
                                        Text(
                                            st,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (st.startsWith("Authorized")) ExpressiveEmerald else ExpressiveCyan
                                        )
                                    }

                                    TextButton(
                                        onClick = {
                                            waitingForBrowser = false
                                            manualNextcloudMode = true
                                            if (hostOrUrl == "https://") {
                                                hostOrUrl = "https://your-server.com/remote.php/dav/files/USERNAME/"
                                            }
                                        },
                                        modifier = Modifier.align(Alignment.End)
                                    ) {
                                        Text("Use Manual WebDAV Credentials")
                                    }
                                }
                            }
                        }
                    }

                    // WebDAV / ownCloud / Koofr / Yandex / pCloud / FTP / Manual Nextcloud
                    else -> {
                        item {
                            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("Anonymous Login", style = MaterialTheme.typography.bodyMedium)
                                            Switch(checked = anonymousFtp, onCheckedChange = { anonymousFtp = it })
                                        }
                                    }
                                    if (!anonymousFtp) {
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
                                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                            trailingIcon = {
                                                IconButton(onClick = { showPassword = !showPassword }) {
                                                    Icon(if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = "Toggle password")
                                                }
                                            },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    Button(
                                        onClick = {
                                            if (username.isNotBlank()) accountEmail = username.trim()
                                            step = 3
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Next")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // STEP 3: Solid Explorer Confirmation & Test Screen
        if (step == 3 && selectedProvider != null) {
            val provider = selectedProvider!!
            val accent = Color(provider.accentHex)

            fun buildAccount(): CloudAccount = CloudAccount(
                name = displayName.ifBlank { provider.displayName },
                provider = provider,
                hostOrUrl = hostOrUrl.trim(),
                port = portText.toIntOrNull() ?: provider.defaultPort,
                username = if (anonymousFtp) "" else username.trim(),
                passwordOrToken = if (anonymousFtp) "" else passwordOrToken.trim(),
                refreshToken = refreshToken,
                clientId = clientId.trim(),
                expiresAtMs = expiresAtMs,
                accountEmail = accountEmail.trim(),
                safTreeUri = safTreeUri
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth(), tint = accent) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Ready to Connect", style = MaterialTheme.typography.titleMedium)
                            OutlinedTextField(
                                value = displayName,
                                onValueChange = { displayName = it },
                                label = { Text("Display Name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text("Service: ${provider.displayName}", style = MaterialTheme.typography.bodySmall)
                            if (accountEmail.isNotBlank()) {
                                Text("Account: $accountEmail", style = MaterialTheme.typography.bodySmall, color = ExpressiveEmerald)
                            }
                            if (!provider.usesOAuthLogin && !provider.isSafProvider) {
                                Text("Server: $hostOrUrl", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (refreshToken.isNotBlank()) {
                                Text("Auto-Refresh OAuth 2.0 Token Active", style = MaterialTheme.typography.labelSmall, color = ExpressiveCyan)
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
                                        val draft = buildAccount()
                                        scope.launch {
                                            testing = true
                                            testStatus = "Testing connection..."
                                            CloudProtocolEngine.testConnection(draft, context)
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
                                        val acc = buildAccount()
                                        scope.launch {
                                            CloudConnectionStore.save(context, acc)
                                            onShowMessage("Connected ${acc.name}")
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
            CloudProviderType.SAF_CLOUD -> ""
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
            CloudProtocolEngine.listFolder(account, currentFolderId, context)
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
                CloudProtocolEngine.uploadFile(account, currentFolderId, tempFile, context)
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
                                            CloudProtocolEngine.downloadFile(account, entry, cacheOut, context)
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
                                                CloudProtocolEngine.downloadFile(account, entry, out, context)
                                                    .onSuccess { onShowMessage("Saved to Downloads/BindasCloud/${it.name}") }
                                                    .onFailure { onShowMessage("Download failed: ${it.message}") }
                                            }
                                        }) {
                                            Icon(Icons.Rounded.CloudDownload, contentDescription = "Download", tint = ExpressiveCyan)
                                        }
                                    }
                                    IconButton(onClick = {
                                        scope.launch {
                                            CloudProtocolEngine.deleteEntry(account, entry, context)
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
                            CloudProtocolEngine.createFolder(account, currentFolderId, clean, context)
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

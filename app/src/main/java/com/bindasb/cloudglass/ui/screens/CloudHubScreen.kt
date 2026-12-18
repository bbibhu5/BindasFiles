package com.bindasb.cloudglass.ui.screens

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.bindasb.cloudglass.data.cloud.CloudManager
import com.bindasb.cloudglass.model.CloudAccountConfig
import com.bindasb.cloudglass.model.CloudProviderType
import com.bindasb.cloudglass.model.FileItem
import com.bindasb.cloudglass.ui.components.FileIconBadge
import com.bindasb.cloudglass.ui.theme.ExpressiveEmerald
import com.bindasb.cloudglass.ui.theme.LiquidGlassCard
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

private fun cloudWebPortalUrl(provider: CloudProviderType): String = when (provider) {
    CloudProviderType.GOOGLE_DRIVE -> "https://drive.google.com/drive/my-drive"
    CloudProviderType.ONEDRIVE -> "https://onedrive.live.com"
    CloudProviderType.DROPBOX -> "https://www.dropbox.com/home"
    CloudProviderType.MEGA -> "https://mega.nz/fm"
    CloudProviderType.WEBDAV -> ""
}

private const val CLOUD_DOM_BRIDGE_JS = """
(function() {
  function scanAndSend() {
    var items = [];
    var seen = {};
    var nodes = document.querySelectorAll('[data-id], [role="row"], [role="gridcell"], .Q5txwe, a[href*="/file/d/"], a[href*="/folders/"]');
    nodes.forEach(function(el, idx) {
      var label = (el.getAttribute('aria-label') || el.getAttribute('data-tooltip') || el.innerText || '').trim();
      if (!label || label.length > 140) return;
      var firstLine = label.split('\n')[0].trim();
      if (!firstLine || firstLine.length < 2 || seen[firstLine]) return;
      if (/^(My Drive|Folders|Files|Name|Owner|Last modified|File size|Search|New|Home|Shared|Recent|Starred|Trash|Storage)$/i.test(firstLine)) return;
      seen[firstLine] = true;
      var dataId = el.getAttribute('data-id') || ('idx_' + idx);
      var lower = (label + ' ' + (el.getAttribute('href') || '')).toLowerCase();
      var isDir = lower.indexOf('folder') !== -1 || (firstLine.indexOf('.') === -1 && lower.indexOf('pdf') === -1 && lower.indexOf('image') === -1 && lower.indexOf('video') === -1);
      el.setAttribute('data-bindas-key', dataId);
      items.push({ id: dataId, name: firstLine, isDir: isDir });
    });
    if (window.BindasCloudBridge && items.length > 0) {
      window.BindasCloudBridge.onItemsExtracted(JSON.stringify(items.slice(0, 120)));
    }
  }
  scanAndSend();
  if (!window.__bindasObs) {
    window.__bindasObs = new MutationObserver(function() {
      clearTimeout(window.__bindasT);
      window.__bindasT = setTimeout(scanAndSend, 650);
    });
    window.__bindasObs.observe(document.body, { childList: true, subtree: true });
  }
})();
"""

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CloudHubScreen(
    onOpenDownloadedFile: (FileItem) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var accounts by remember { mutableStateOf<Map<CloudProviderType, CloudAccountConfig>>(emptyMap()) }
    var activeProvider by remember { mutableStateOf<CloudProviderType?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var nativeItems by remember { mutableStateOf<List<FileItem>>(emptyList()) }
    var forceWebMode by remember { mutableStateOf(false) }
    var isGrid by remember { mutableStateOf(false) }
    var showWebDavDialog by remember { mutableStateOf(false) }

    fun refreshAccounts() {
        scope.launch {
            val map = mutableMapOf<CloudProviderType, CloudAccountConfig>()
            CloudProviderType.entries.forEach { map[it] = CloudManager.getAccount(context, it) }
            accounts = map
        }
    }

    val showingNativeList = activeProvider != null && !forceWebMode && nativeItems.isNotEmpty()

    BackHandler(enabled = activeProvider != null) {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            nativeItems = emptyList()
            wv.goBack()
        } else {
            activeProvider = null
            nativeItems = emptyList()
            forceWebMode = false
            webViewRef = null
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
                "Browse Google Drive, OneDrive, Dropbox, MEGA & WebDAV natively",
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
                            if (provider == CloudProviderType.WEBDAV) {
                                showWebDavDialog = true
                            } else {
                                activeProvider = provider
                                nativeItems = emptyList()
                                forceWebMode = false
                                scope.launch {
                                    CloudManager.saveAccount(
                                        context,
                                        CloudAccountConfig(provider, true, "Connected")
                                    )
                                    refreshAccounts()
                                }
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
                                    text = if (connected) "Connected · Tap to open natively"
                                    else if (provider == CloudProviderType.WEBDAV) "Connect Nextcloud, Koofr, pCloud"
                                    else "Sign in & browse natively",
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
                                        CookieManager.getInstance().removeAllCookies(null)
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
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        val wv = webViewRef
                        if (wv != null && wv.canGoBack()) {
                            nativeItems = emptyList()
                            wv.goBack()
                        } else {
                            activeProvider = null
                            nativeItems = emptyList()
                            forceWebMode = false
                            webViewRef = null
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(provider.displayName, style = MaterialTheme.typography.titleLarge)
                        Text(
                            if (showingNativeList) "${nativeItems.size} items · Native View" else "Sign-in / Web View",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (showingNativeList) {
                        IconButton(onClick = { isGrid = !isGrid }) {
                            Icon(if (isGrid) Icons.Rounded.ViewList else Icons.Rounded.GridView, contentDescription = "Layout")
                        }
                    }
                    IconButton(onClick = { forceWebMode = !forceWebMode }) {
                        Icon(
                            Icons.Rounded.Language,
                            contentDescription = "Toggle Web/Native",
                            tint = if (forceWebMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(onClick = { webViewRef?.reload() }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Reload")
                    }
                }
            }
            if (loadProgress in 1..99) {
                LinearProgressIndicator(
                    progress = { loadProgress / 100f },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                )
            }
            Spacer(Modifier.height(8.dp))

            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                // Background / Sign-in WebView engine
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.databaseEnabled = true
                            settings.userAgentString = settings.userAgentString.replace("; wv", "")
                            addJavascriptInterface(object {
                                @JavascriptInterface
                                fun onItemsExtracted(json: String) {
                                    runCatching {
                                        val arr = JsonParser.parseString(json).asJsonArray
                                        val parsed = arr.map { el ->
                                            val o = el.asJsonObject
                                            val id = o.get("id").asString
                                            val name = o.get("name").asString
                                            val isDir = o.get("isDir").asBoolean
                                            FileItem(
                                                id = id,
                                                name = name,
                                                path = id,
                                                isDirectory = isDir,
                                                sizeBytes = 0L,
                                                lastModified = System.currentTimeMillis(),
                                                cloudProviderId = provider.id
                                            )
                                        }.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
                                        post { nativeItems = parsed }
                                    }
                                }
                            }, "BindasCloudBridge")

                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    val isAuth = url?.contains("accounts.google") == true ||
                                        url?.contains("login.live") == true ||
                                        url?.contains("login.microsoftonline") == true
                                    if (!isAuth) {
                                        view?.evaluateJavascript(CLOUD_DOM_BRIDGE_JS, null)
                                    }
                                }
                            }
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    loadProgress = newProgress
                                }
                            }
                            setDownloadListener { url, userAgent, contentDisposition, _, _ ->
                                val guessedName = android.webkit.URLUtil.guessFileName(url, contentDisposition, null)
                                val cookie = CookieManager.getInstance().getCookie(url)
                                scope.launch {
                                    onShowMessage("Opening $guessedName in Bindas Files...")
                                    val downloaded = withContext(Dispatchers.IO) {
                                        runCatching {
                                            val req = Request.Builder().url(url).apply {
                                                if (!cookie.isNullOrBlank()) header("Cookie", cookie)
                                                if (!userAgent.isNullOrBlank()) header("User-Agent", userAgent)
                                            }.build()
                                            val outFile = File(ctx.cacheDir, "cloud_cache/$guessedName").apply { parentFile?.mkdirs() }
                                            OkHttpClient().newCall(req).execute().use { resp ->
                                                resp.body?.byteStream()?.use { input ->
                                                    outFile.outputStream().use { output -> input.copyTo(output) }
                                                }
                                            }
                                            outFile
                                        }.getOrNull()
                                    }
                                    if (downloaded != null && downloaded.exists()) {
                                        onOpenDownloadedFile(FileItem.fromLocalFile(downloaded))
                                    } else {
                                        onShowMessage("Could not download $guessedName")
                                    }
                                }
                            }
                            loadUrl(cloudWebPortalUrl(provider))
                            webViewRef = this
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 86.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .alpha(if (showingNativeList) 0f else 1f)
                )

                // Native Bindas Files UI overlay when Drive items are loaded!
                if (showingNativeList) {
                    val onClickNativeItem: (FileItem) -> Unit = { item ->
                        val escaped = item.id.replace("'", "\\'")
                        val clickJs = """
                            (function() {
                                var el = document.querySelector("[data-bindas-key='$escaped']");
                                if (el) {
                                    el.click();
                                    el.dispatchEvent(new MouseEvent('dblclick', { bubbles: true }));
                                }
                            })();
                        """.trimIndent()
                        if (item.isDirectory) {
                            nativeItems = emptyList()
                            webViewRef?.evaluateJavascript(clickJs, null)
                        } else {
                            // Open item in Drive preview / trigger download
                            forceWebMode = true
                            webViewRef?.evaluateJavascript(clickJs, null)
                        }
                    }

                    if (isGrid) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            contentPadding = PaddingValues(bottom = 115.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(nativeItems, key = { it.id }) { item ->
                                LiquidGlassCard(onClick = { onClickNativeItem(item) }) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        FileIconBadge(item = item, size = 52.dp)
                                        Text(item.name, style = MaterialTheme.typography.labelLarge, maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis)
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
                            items(nativeItems, key = { it.id }) { item ->
                                LiquidGlassCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = { onClickNativeItem(item) }
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(13.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        FileIconBadge(item = item, size = 46.dp)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                if (item.isDirectory) "Cloud Folder" else item.kind.name,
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
            }
        }
    }

    if (showWebDavDialog) {
        var url by remember { mutableStateOf(accounts[CloudProviderType.WEBDAV]?.endpointUrl.orEmpty()) }
        var user by remember { mutableStateOf(accounts[CloudProviderType.WEBDAV]?.email.orEmpty()) }
        var pass by remember { mutableStateOf(accounts[CloudProviderType.WEBDAV]?.password.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showWebDavDialog = false },
            title = { Text("Connect WebDAV / Nextcloud") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("Server URL") }, singleLine = true)
                    OutlinedTextField(value = user, onValueChange = { user = it }, label = { Text("Username / Email") }, singleLine = true)
                    OutlinedTextField(value = pass, onValueChange = { pass = it }, label = { Text("Password") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        CloudManager.saveAccount(
                            context,
                            CloudAccountConfig(CloudProviderType.WEBDAV, true, user, pass, endpointUrl = url)
                        )
                        refreshAccounts()
                        showWebDavDialog = false
                        onShowMessage("Saved WebDAV server")
                    }
                }) { Text("Connect") }
            },
            dismissButton = { TextButton(onClick = { showWebDavDialog = false }) { Text("Cancel") } }
        )
    }
}

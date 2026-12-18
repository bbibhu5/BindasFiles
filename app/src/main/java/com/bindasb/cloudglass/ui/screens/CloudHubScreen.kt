package com.bindasb.cloudglass.ui.screens

import android.annotation.SuppressLint
import android.webkit.CookieManager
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.bindasb.cloudglass.data.cloud.CloudManager
import com.bindasb.cloudglass.model.CloudAccountConfig
import com.bindasb.cloudglass.model.CloudProviderType
import com.bindasb.cloudglass.model.FileItem
import com.bindasb.cloudglass.ui.theme.ExpressiveEmerald
import com.bindasb.cloudglass.ui.theme.LiquidGlassCard
import com.bindasb.cloudglass.ui.theme.LocalIsDarkTheme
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

private fun Color.toHexRgb(): String = String.format("#%06X", 0xFFFFFF and this.toArgb())

private fun buildNativeThemeCssJs(bgHex: String, surfaceHex: String, textHex: String, accentHex: String, isDark: Boolean): String {
    val css = """
        html, body, #drive_main_page, [role="main"], .a-s-tb-sc-Ja-Q, .a-da-ji, .a-qc-La {
            background-color: $bgHex !important;
            color: $textHex !important;
            font-family: system-ui, -apple-system, Roboto, sans-serif !important;
        }
        header, [role="banner"], .gb_Id, .gb_za, .a-D-B-x {
            display: none !important;
        }
        [role="gridcell"], [role="row"], .Q5txwe, .WYuW0e, .l-u-Ab-zb {
            background-color: $surfaceHex !important;
            color: $textHex !important;
            border-radius: 18px !important;
            border: none !important;
            box-shadow: none !important;
        }
        span, div, p, h1, h2, h3, a {
            color: $textHex !important;
        }
        ::-webkit-scrollbar { display: none !important; }
    """.trimIndent().replace("\n", " ").replace("'", "\\'")
    return """
        (function() {
            var id = 'bindas-native-theme';
            var el = document.getElementById(id);
            if (!el) {
                el = document.createElement('style');
                el.id = id;
                document.head.appendChild(el);
            }
            el.textContent = '$css';
            document.documentElement.style.colorScheme = '${if (isDark) "dark" else "light"}';
        })();
    """.trimIndent()
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CloudHubScreen(
    onOpenDownloadedFile: (FileItem) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = LocalIsDarkTheme.current
    val bgHex = MaterialTheme.colorScheme.background.toHexRgb()
    val surfaceHex = MaterialTheme.colorScheme.surfaceContainerHigh.toHexRgb()
    val textHex = MaterialTheme.colorScheme.onBackground.toHexRgb()
    val accentHex = MaterialTheme.colorScheme.primary.toHexRgb()

    var accounts by remember { mutableStateOf<Map<CloudProviderType, CloudAccountConfig>>(emptyMap()) }
    var activeWebProvider by remember { mutableStateOf<CloudProviderType?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var showWebDavDialog by remember { mutableStateOf(false) }

    fun refreshAccounts() {
        scope.launch {
            val map = mutableMapOf<CloudProviderType, CloudAccountConfig>()
            CloudProviderType.entries.forEach { map[it] = CloudManager.getAccount(context, it) }
            accounts = map
        }
    }

    BackHandler(enabled = activeWebProvider != null) {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            activeWebProvider = null
            webViewRef = null
        }
    }

    LaunchedEffect(Unit) { refreshAccounts() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        if (activeWebProvider == null) {
            Text("Cloud Drives", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
            Text(
                "Sign in & browse Google Drive, OneDrive, Dropbox, MEGA & WebDAV",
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
                                activeWebProvider = provider
                                scope.launch {
                                    CloudManager.saveAccount(
                                        context,
                                        CloudAccountConfig(
                                            type = provider,
                                            isConnected = true,
                                            email = "Connected"
                                        )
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
                                    text = if (connected) "Connected · Tap to browse"
                                    else if (provider == CloudProviderType.WEBDAV) "Connect Nextcloud, Koofr, pCloud"
                                    else "Sign in inside Bindas Files",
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
            val provider = activeWebProvider!!
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        val wv = webViewRef
                        if (wv != null && wv.canGoBack()) wv.goBack()
                        else { activeWebProvider = null; webViewRef = null }
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Text(provider.displayName, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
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
            Spacer(Modifier.height(6.dp))
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        setBackgroundColor(android.graphics.Color.parseColor(bgHex))
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = true
                        settings.userAgentString = settings.userAgentString.replace("; wv", "")
                        val themeJs = buildNativeThemeCssJs(bgHex, surfaceHex, textHex, accentHex, isDark)
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                // Apply native Bindas theme on drive browsing pages (keep login pages untouched for smooth auth)
                                val isAuthPage = url?.contains("accounts.google") == true ||
                                    url?.contains("login.live") == true ||
                                    url?.contains("login.microsoftonline") == true
                                if (!isAuthPage) {
                                    view?.evaluateJavascript(themeJs, null)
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
                                        val req = Request.Builder().url(url)
                                            .apply {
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
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(bottom = 86.dp)
                    .clip(RoundedCornerShape(24.dp))
            )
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

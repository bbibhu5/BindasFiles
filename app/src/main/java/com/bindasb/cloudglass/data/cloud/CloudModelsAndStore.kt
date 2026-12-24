package com.bindasb.cloudglass.data.cloud

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.bindasb.cloudglass.model.FileItem
import com.bindasb.cloudglass.model.FileKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val Context.cloudDataStore by preferencesDataStore(name = "bindas_cloud_connections")

enum class CloudCategory(val title: String) {
    CLOUD_DRIVES("Cloud Drives"),
    WEBDAV_SELF_HOSTED("WebDAV & Self-Hosted"),
    NETWORK("Network & Local Shares")
}

enum class CloudProviderType(
    val displayName: String,
    val protocolLabel: String,
    val category: CloudCategory,
    val defaultUrl: String,
    val defaultPort: Int,
    val usesOAuthLogin: Boolean,
    val supportsNextcloudLoginV2: Boolean,
    val isSafProvider: Boolean,
    val accentHex: Long,
    val setupHint: String
) {
    GOOGLE_DRIVE(
        displayName = "Google Drive",
        protocolLabel = "Google Sign-In (OAuth 2.0)",
        category = CloudCategory.CLOUD_DRIVES,
        defaultUrl = "https://www.googleapis.com/drive/v3",
        defaultPort = 443,
        usesOAuthLogin = true,
        supportsNextcloudLoginV2 = false,
        isSafProvider = false,
        accentHex = 0xFF34A853,
        setupHint = "Sign in with your Google account via browser (OAuth 2.0 PKCE with automatic token refresh)."
    ),
    ONEDRIVE(
        displayName = "OneDrive",
        protocolLabel = "Microsoft Sign-In (OAuth 2.0)",
        category = CloudCategory.CLOUD_DRIVES,
        defaultUrl = "https://graph.microsoft.com/v1.0",
        defaultPort = 443,
        usesOAuthLogin = true,
        supportsNextcloudLoginV2 = false,
        isSafProvider = false,
        accentHex = 0xFF0078D4,
        setupHint = "Sign in with your Microsoft account via browser (OAuth 2.0 PKCE with automatic token refresh)."
    ),
    DROPBOX(
        displayName = "Dropbox",
        protocolLabel = "Dropbox Sign-In (OAuth 2.0)",
        category = CloudCategory.CLOUD_DRIVES,
        defaultUrl = "https://api.dropboxapi.com/2",
        defaultPort = 443,
        usesOAuthLogin = true,
        supportsNextcloudLoginV2 = false,
        isSafProvider = false,
        accentHex = 0xFF0061FF,
        setupHint = "Sign in with your Dropbox account via browser (OAuth 2.0 PKCE with automatic token refresh)."
    ),
    SAF_CLOUD(
        displayName = "System Cloud / Drive",
        protocolLabel = "One-Tap Android Storage Provider",
        category = CloudCategory.CLOUD_DRIVES,
        defaultUrl = "",
        defaultPort = 0,
        usesOAuthLogin = false,
        supportsNextcloudLoginV2 = false,
        isSafProvider = true,
        accentHex = 0xFF8B5CF6,
        setupHint = "Instantly mount any installed cloud or network drive provider (Nextcloud app, Round Sync, SMB/CIFS, USB) with zero tokens."
    ),
    NEXTCLOUD(
        displayName = "Nextcloud",
        protocolLabel = "Browser Login v2 / WebDAV",
        category = CloudCategory.WEBDAV_SELF_HOSTED,
        defaultUrl = "https://",
        defaultPort = 443,
        usesOAuthLogin = false,
        supportsNextcloudLoginV2 = true,
        isSafProvider = false,
        accentHex = 0xFF0082C9,
        setupHint = "Enter your Nextcloud server URL and tap 'Log in with Browser' — no manual password or Client ID needed."
    ),
    OWNCLOUD(
        displayName = "ownCloud",
        protocolLabel = "WebDAV",
        category = CloudCategory.WEBDAV_SELF_HOSTED,
        defaultUrl = "https://your-server.com/remote.php/dav/files/USERNAME/",
        defaultPort = 443,
        usesOAuthLogin = false,
        supportsNextcloudLoginV2 = false,
        isSafProvider = false,
        accentHex = 0xFF1D2D44,
        setupHint = "Connect with your ownCloud WebDAV URL, username, and password."
    ),
    KOOFR(
        displayName = "Koofr",
        protocolLabel = "WebDAV",
        category = CloudCategory.WEBDAV_SELF_HOSTED,
        defaultUrl = "https://app.koofr.net/dav/Koofr/",
        defaultPort = 443,
        usesOAuthLogin = false,
        supportsNextcloudLoginV2 = false,
        isSafProvider = false,
        accentHex = 0xFF10B981,
        setupHint = "Sign in with your Koofr email and an App Password from Koofr Account Settings."
    ),
    YANDEX(
        displayName = "Yandex Disk",
        protocolLabel = "WebDAV",
        category = CloudCategory.WEBDAV_SELF_HOSTED,
        defaultUrl = "https://webdav.yandex.com/",
        defaultPort = 443,
        usesOAuthLogin = false,
        supportsNextcloudLoginV2 = false,
        isSafProvider = false,
        accentHex = 0xFFEF4444,
        setupHint = "Sign in with your Yandex username and an App Password from Yandex ID."
    ),
    PCLOUD(
        displayName = "pCloud",
        protocolLabel = "WebDAV",
        category = CloudCategory.WEBDAV_SELF_HOSTED,
        defaultUrl = "https://webdav.pcloud.com/",
        defaultPort = 443,
        usesOAuthLogin = false,
        supportsNextcloudLoginV2 = false,
        isSafProvider = false,
        accentHex = 0xFF14B8A6,
        setupHint = "Use https://webdav.pcloud.com/ (US) or https://ewebdav.pcloud.com/ (EU) with your pCloud login."
    ),
    WEBDAV(
        displayName = "WebDAV Server",
        protocolLabel = "HTTPS / HTTP WebDAV",
        category = CloudCategory.WEBDAV_SELF_HOSTED,
        defaultUrl = "https://",
        defaultPort = 443,
        usesOAuthLogin = false,
        supportsNextcloudLoginV2 = false,
        isSafProvider = false,
        accentHex = 0xFF38BDF8,
        setupHint = "Connect to any custom WebDAV server, Synology/QNAP NAS, or cloud drive."
    ),
    FTP(
        displayName = "FTP Server",
        protocolLabel = "FTP (Passive Mode)",
        category = CloudCategory.NETWORK,
        defaultUrl = "192.168.1.100",
        defaultPort = 21,
        usesOAuthLogin = false,
        supportsNextcloudLoginV2 = false,
        isSafProvider = false,
        accentHex = 0xFFF59E0B,
        setupHint = "Connect to any FTP server, PC, or router USB share (toggle Anonymous if no login is needed)."
    )
}

data class CloudAccount(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val provider: CloudProviderType,
    val hostOrUrl: String,
    val port: Int = 443,
    val username: String = "",
    val passwordOrToken: String = "",
    val rootPath: String = "/",
    val refreshToken: String = "",
    val clientId: String = "",
    val expiresAtMs: Long = 0L,
    val accountEmail: String = "",
    val safTreeUri: String = ""
)

data class CloudFileEntry(
    val id: String,
    val name: String,
    val remotePath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long = 0L,
    val lastModified: Long = 0L,
    val mimeType: String = "*/*"
) {
    val kind: FileKind
        get() = if (isDirectory) FileKind.FOLDER else FileItem.detectKind(name)

    val formattedSize: String
        get() = if (isDirectory) "Folder" else FileItem.formatBytes(sizeBytes)
}

object CloudConnectionStore {
    private val KEY_ACCOUNTS = stringPreferencesKey("cloud_accounts_json")
    private val KEY_OAUTH_CLIENTS = stringPreferencesKey("cloud_oauth_client_ids_json")

    fun observe(context: Context): Flow<List<CloudAccount>> =
        context.cloudDataStore.data.map { prefs ->
            parseJson(prefs[KEY_ACCOUNTS] ?: "[]")
        }

    suspend fun save(context: Context, account: CloudAccount) {
        context.cloudDataStore.edit { prefs ->
            val list = parseJson(prefs[KEY_ACCOUNTS] ?: "[]").toMutableList()
            val idx = list.indexOfFirst { it.id == account.id }
            if (idx >= 0) list[idx] = account else list.add(0, account)
            prefs[KEY_ACCOUNTS] = toJson(list)
        }
    }

    suspend fun delete(context: Context, accountId: String) {
        context.cloudDataStore.edit { prefs ->
            val list = parseJson(prefs[KEY_ACCOUNTS] ?: "[]").filterNot { it.id == accountId }
            prefs[KEY_ACCOUNTS] = toJson(list)
        }
    }

    suspend fun getSavedClientId(context: Context, provider: CloudProviderType): String {
        val raw = context.cloudDataStore.data.first()[KEY_OAUTH_CLIENTS] ?: "{}"
        return runCatching { JSONObject(raw).optString(provider.name, "") }.getOrDefault("")
    }

    suspend fun saveClientId(context: Context, provider: CloudProviderType, clientId: String) {
        context.cloudDataStore.edit { prefs ->
            val obj = runCatching { JSONObject(prefs[KEY_OAUTH_CLIENTS] ?: "{}") }.getOrDefault(JSONObject())
            obj.put(provider.name, clientId.trim())
            prefs[KEY_OAUTH_CLIENTS] = obj.toString()
        }
    }

    private fun parseJson(raw: String): List<CloudAccount> = runCatching {
        val arr = JSONArray(raw)
        val out = mutableListOf<CloudAccount>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val provider = runCatching {
                CloudProviderType.valueOf(o.optString("provider", CloudProviderType.WEBDAV.name))
            }.getOrDefault(CloudProviderType.WEBDAV)
            out.add(
                CloudAccount(
                    id = o.optString("id", UUID.randomUUID().toString()),
                    name = o.optString("name", provider.displayName),
                    provider = provider,
                    hostOrUrl = o.optString("hostOrUrl", provider.defaultUrl),
                    port = o.optInt("port", provider.defaultPort),
                    username = o.optString("username", ""),
                    passwordOrToken = o.optString("passwordOrToken", ""),
                    rootPath = o.optString("rootPath", "/"),
                    refreshToken = o.optString("refreshToken", ""),
                    clientId = o.optString("clientId", ""),
                    expiresAtMs = o.optLong("expiresAtMs", 0L),
                    accountEmail = o.optString("accountEmail", ""),
                    safTreeUri = o.optString("safTreeUri", "")
                )
            )
        }
        out
    }.getOrDefault(emptyList())

    private fun toJson(list: List<CloudAccount>): String {
        val arr = JSONArray()
        list.forEach { acc ->
            val o = JSONObject()
            o.put("id", acc.id)
            o.put("name", acc.name)
            o.put("provider", acc.provider.name)
            o.put("hostOrUrl", acc.hostOrUrl)
            o.put("port", acc.port)
            o.put("username", acc.username)
            o.put("passwordOrToken", acc.passwordOrToken)
            o.put("rootPath", acc.rootPath)
            o.put("refreshToken", acc.refreshToken)
            o.put("clientId", acc.clientId)
            o.put("expiresAtMs", acc.expiresAtMs)
            o.put("accountEmail", acc.accountEmail)
            o.put("safTreeUri", acc.safTreeUri)
            arr.put(o)
        }
        return arr.toString()
    }
}

package com.bindasb.cloudglass.data.cloud

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.bindasb.cloudglass.model.FileItem
import com.bindasb.cloudglass.model.FileKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val Context.cloudDataStore by preferencesDataStore(name = "bindas_cloud_connections")

enum class CloudProviderType(
    val displayName: String,
    val protocolLabel: String,
    val defaultUrl: String,
    val defaultPort: Int,
    val usesOAuthToken: Boolean,
    val accentHex: Long,
    val setupHint: String
) {
    GOOGLE_DRIVE(
        displayName = "Google Drive",
        protocolLabel = "Google Drive API v3",
        defaultUrl = "https://www.googleapis.com/drive/v3",
        defaultPort = 443,
        usesOAuthToken = true,
        accentHex = 0xFF34A853,
        setupHint = "Enter your Google OAuth 2.0 Access Token (drive scope) to browse, download & upload."
    ),
    ONEDRIVE(
        displayName = "OneDrive",
        protocolLabel = "Microsoft Graph",
        defaultUrl = "https://graph.microsoft.com/v1.0",
        defaultPort = 443,
        usesOAuthToken = true,
        accentHex = 0xFF0078D4,
        setupHint = "Enter your Microsoft Graph OAuth Access Token (Files.ReadWrite) to access OneDrive."
    ),
    DROPBOX(
        displayName = "Dropbox",
        protocolLabel = "Dropbox API v2",
        defaultUrl = "https://api.dropboxapi.com/2",
        defaultPort = 443,
        usesOAuthToken = true,
        accentHex = 0xFF0061FF,
        setupHint = "Enter your Dropbox OAuth Access Token from Dropbox App Console."
    ),
    WEBDAV(
        displayName = "WebDAV",
        protocolLabel = "HTTPS WebDAV",
        defaultUrl = "https://",
        defaultPort = 443,
        usesOAuthToken = false,
        accentHex = 0xFF38BDF8,
        setupHint = "Works with any WebDAV server, NAS, or cloud drive supporting WebDAV."
    ),
    NEXTCLOUD(
        displayName = "Nextcloud",
        protocolLabel = "WebDAV",
        defaultUrl = "https://your-server.com/remote.php/dav/files/USERNAME/",
        defaultPort = 443,
        usesOAuthToken = false,
        accentHex = 0xFF0082C9,
        setupHint = "Use your Nextcloud WebDAV URL + username and App Password."
    ),
    OWNCLOUD(
        displayName = "ownCloud",
        protocolLabel = "WebDAV",
        defaultUrl = "https://your-server.com/remote.php/dav/files/USERNAME/",
        defaultPort = 443,
        usesOAuthToken = false,
        accentHex = 0xFF1D2D44,
        setupHint = "Use your ownCloud WebDAV URL + username and password."
    ),
    KOOFR(
        displayName = "Koofr",
        protocolLabel = "WebDAV",
        defaultUrl = "https://app.koofr.net/dav/Koofr/",
        defaultPort = 443,
        usesOAuthToken = false,
        accentHex = 0xFF10B981,
        setupHint = "Use your Koofr email and an App Password from Koofr Account Settings."
    ),
    YANDEX(
        displayName = "Yandex Disk",
        protocolLabel = "WebDAV",
        defaultUrl = "https://webdav.yandex.com/",
        defaultPort = 443,
        usesOAuthToken = false,
        accentHex = 0xFFEF4444,
        setupHint = "Use your Yandex username and an App Password from Yandex ID."
    ),
    PCLOUD(
        displayName = "pCloud",
        protocolLabel = "WebDAV",
        defaultUrl = "https://webdav.pcloud.com/",
        defaultPort = 443,
        usesOAuthToken = false,
        accentHex = 0xFF14B8A6,
        setupHint = "Use https://webdav.pcloud.com/ (US) or https://ewebdav.pcloud.com/ (EU)."
    ),
    FTP(
        displayName = "FTP Server",
        protocolLabel = "FTP (Passive)",
        defaultUrl = "192.168.1.100",
        defaultPort = 21,
        usesOAuthToken = false,
        accentHex = 0xFFF59E0B,
        setupHint = "Connect to any FTP server, PC, or router USB share (leave user blank for anonymous)."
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
    val rootPath: String = "/"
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
                    rootPath = o.optString("rootPath", "/")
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
            arr.put(o)
        }
        return arr.toString()
    }
}

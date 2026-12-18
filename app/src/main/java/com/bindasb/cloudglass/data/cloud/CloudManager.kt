package com.bindasb.cloudglass.data.cloud

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.bindasb.cloudglass.model.CloudAccountConfig
import com.bindasb.cloudglass.model.CloudProviderType
import com.bindasb.cloudglass.model.FileItem
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

private val Context.cloudDataStore by preferencesDataStore(name = "cloud_accounts_v2")

object CloudManager {
    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun getAccount(context: Context, type: CloudProviderType): CloudAccountConfig {
        val prefs = context.cloudDataStore.data.first()
        val email = prefs[stringPreferencesKey("${type.id}_email")].orEmpty()
        val pass = prefs[stringPreferencesKey("${type.id}_pass")].orEmpty()
        val token = prefs[stringPreferencesKey("${type.id}_token")].orEmpty()
        val url = prefs[stringPreferencesKey("${type.id}_url")].orEmpty()
        val connected = email.isNotBlank() || token.isNotBlank() || (type == CloudProviderType.WEBDAV && url.isNotBlank())
        return CloudAccountConfig(type, connected, email, pass, token, url)
    }

    suspend fun saveAccount(context: Context, config: CloudAccountConfig) {
        context.cloudDataStore.edit { prefs ->
            prefs[stringPreferencesKey("${config.type.id}_email")] = config.email.trim()
            prefs[stringPreferencesKey("${config.type.id}_pass")] = config.password
            prefs[stringPreferencesKey("${config.type.id}_token")] = config.accessToken.trim()
            prefs[stringPreferencesKey("${config.type.id}_url")] = config.endpointUrl.trim()
        }
    }

    suspend fun disconnectAccount(context: Context, type: CloudProviderType) {
        saveAccount(context, CloudAccountConfig(type = type))
    }

    suspend fun listFiles(
        context: Context,
        type: CloudProviderType,
        folderPathOrId: String = ""
    ): Result<List<FileItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val cfg = getAccount(context, type)
            if (!cfg.isConnected) error("${type.displayName} is not connected.")
            val authToken = cfg.accessToken.ifBlank { cfg.password }
            when (type) {
                CloudProviderType.GOOGLE_DRIVE -> listGoogleDrive(authToken, folderPathOrId.ifBlank { "root" })
                CloudProviderType.ONEDRIVE -> listOneDrive(authToken, folderPathOrId)
                CloudProviderType.DROPBOX -> listDropbox(authToken, folderPathOrId)
                CloudProviderType.MEGA -> listMega(authToken)
                CloudProviderType.WEBDAV -> listWebDav(cfg, folderPathOrId)
            }
        }
    }

    suspend fun downloadFile(
        context: Context,
        type: CloudProviderType,
        item: FileItem,
        destFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val cfg = getAccount(context, type)
            val authToken = cfg.accessToken.ifBlank { cfg.password }
            val request = when (type) {
                CloudProviderType.GOOGLE_DRIVE -> Request.Builder()
                    .url("https://www.googleapis.com/drive/v3/files/${item.id}?alt=media")
                    .header("Authorization", "Bearer $authToken")
                    .get().build()
                CloudProviderType.ONEDRIVE -> Request.Builder()
                    .url("https://graph.microsoft.com/v1.0/me/drive/items/${item.id}/content")
                    .header("Authorization", "Bearer $authToken")
                    .get().build()
                CloudProviderType.DROPBOX -> Request.Builder()
                    .url("https://content.dropboxapi.com/2/files/download")
                    .header("Authorization", "Bearer $authToken")
                    .header("Dropbox-API-Arg", "{\"path\":\"${item.path}\"}")
                    .post("".toRequestBody(null)).build()
                CloudProviderType.WEBDAV -> {
                    val b = Request.Builder().url(item.path).get()
                    if (cfg.email.isNotBlank()) b.header("Authorization", Credentials.basic(cfg.email, cfg.password))
                    b.build()
                }
                CloudProviderType.MEGA -> error("Use MEGA WebDAV or Gateway link for encrypted file downloads.")
            }
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) error("Download failed (HTTP ${resp.code})")
                destFile.parentFile?.mkdirs()
                resp.body?.byteStream()?.use { input ->
                    destFile.outputStream().use { output -> input.copyTo(output) }
                } ?: error("Empty response body")
            }
            destFile
        }
    }

    private fun listGoogleDrive(token: String, parentId: String): List<FileItem> {
        val q = URLEncoder.encode("'$parentId' in parents and trashed = false", "UTF-8")
        val url = "https://www.googleapis.com/drive/v3/files?q=$q&fields=files(id,name,mimeType,size,modifiedTime)&pageSize=100"
        val req = Request.Builder().url(url).header("Authorization", "Bearer $token").get().build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("Google Drive requires an active OAuth session (HTTP ${resp.code}). Tap 'Sign in via Browser' or add your OAuth token under Advanced.")
            val files = JsonParser.parseString(body).asJsonObject.getAsJsonArray("files") ?: return emptyList()
            return files.map { el ->
                val o = el.asJsonObject
                val mime = o.get("mimeType")?.asString.orEmpty()
                val isDir = mime == "application/vnd.google-apps.folder"
                val name = o.get("name")?.asString.orEmpty()
                FileItem(
                    id = o.get("id").asString,
                    name = name,
                    path = o.get("id").asString,
                    isDirectory = isDir,
                    sizeBytes = o.get("size")?.asLong ?: 0L,
                    lastModified = System.currentTimeMillis(),
                    mimeType = mime,
                    cloudProviderId = CloudProviderType.GOOGLE_DRIVE.id
                )
            }.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
        }
    }

    private fun listOneDrive(token: String, itemId: String): List<FileItem> {
        val url = if (itemId.isBlank()) "https://graph.microsoft.com/v1.0/me/drive/root/children"
        else "https://graph.microsoft.com/v1.0/me/drive/items/$itemId/children"
        val req = Request.Builder().url(url).header("Authorization", "Bearer $token").get().build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("OneDrive requires an active Microsoft OAuth session (HTTP ${resp.code}).")
            val values = JsonParser.parseString(body).asJsonObject.getAsJsonArray("value") ?: return emptyList()
            return values.map { el ->
                val o = el.asJsonObject
                val isDir = o.has("folder")
                FileItem(
                    id = o.get("id").asString,
                    name = o.get("name")?.asString.orEmpty(),
                    path = o.get("id").asString,
                    isDirectory = isDir,
                    sizeBytes = o.get("size")?.asLong ?: 0L,
                    lastModified = System.currentTimeMillis(),
                    cloudProviderId = CloudProviderType.ONEDRIVE.id
                )
            }.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
        }
    }

    private fun listDropbox(token: String, path: String): List<FileItem> {
        val json = """{"path":"$path","recursive":false,"include_deleted":false}"""
        val req = Request.Builder()
            .url("https://api.dropboxapi.com/2/files/list_folder")
            .header("Authorization", "Bearer $token")
            .post(json.toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("Dropbox sign-in required (HTTP ${resp.code}).")
            val entries = JsonParser.parseString(body).asJsonObject.getAsJsonArray("entries") ?: return emptyList()
            return entries.map { el ->
                val o = el.asJsonObject
                val isDir = o.get(".tag")?.asString == "folder"
                val pathLower = o.get("path_lower")?.asString.orEmpty()
                FileItem(
                    id = o.get("id")?.asString ?: pathLower,
                    name = o.get("name")?.asString.orEmpty(),
                    path = pathLower,
                    isDirectory = isDir,
                    sizeBytes = o.get("size")?.asLong ?: 0L,
                    lastModified = System.currentTimeMillis(),
                    cloudProviderId = CloudProviderType.DROPBOX.id
                )
            }.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
        }
    }

    private fun listMega(sid: String): List<FileItem> {
        val payload = """[{"a":"f","c":1}]"""
        val req = Request.Builder()
            .url("https://g.api.mega.co.nz/cs?id=1&sid=$sid")
            .post(payload.toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("MEGA connection error (${resp.code})")
            val arr = JsonParser.parseString(body)
            if (!arr.isJsonArray || arr.asJsonArray.size() == 0 || !arr.asJsonArray[0].isJsonObject) {
                error("MEGA session could not be verified. Check your credentials or sign in via browser.")
            }
            val nodes = arr.asJsonArray[0].asJsonObject.getAsJsonArray("f") ?: return emptyList()
            return nodes.mapNotNull { el ->
                val o = el.asJsonObject
                val h = o.get("h")?.asString ?: return@mapNotNull null
                val t = o.get("t")?.asInt ?: 0
                FileItem(
                    id = h,
                    name = if (t == 1) "MEGA Folder ($h)" else "MEGA File ($h)",
                    path = h,
                    isDirectory = t == 1 || t == 2,
                    sizeBytes = o.get("s")?.asLong ?: 0L,
                    lastModified = (o.get("ts")?.asLong ?: 0L) * 1000L,
                    cloudProviderId = CloudProviderType.MEGA.id
                )
            }
        }
    }

    private fun listWebDav(cfg: CloudAccountConfig, subUrl: String): List<FileItem> {
        val targetUrl = (subUrl.ifBlank { cfg.endpointUrl }).trimEnd('/') + "/"
        val b = Request.Builder()
            .url(targetUrl)
            .header("Depth", "1")
            .method("PROPFIND", "".toRequestBody("application/xml".toMediaType()))
        if (cfg.email.isNotBlank()) {
            b.header("Authorization", Credentials.basic(cfg.email, cfg.password))
        }
        client.newCall(b.build()).execute().use { resp ->
            val xml = resp.body?.string().orEmpty()
            if (!resp.isSuccessful && resp.code != 207) error("WebDAV error ${resp.code}")
            val hrefRegex = Regex("<(?:[a-zA-Z0-9]+:)?href>([^<]+)</(?:[a-zA-Z0-9]+:)?href>")
            val baseOrigin = Regex("^(https?://[^/]+)").find(targetUrl)?.value.orEmpty()
            val results = mutableListOf<FileItem>()
            hrefRegex.findAll(xml).forEachIndexed { idx, match ->
                if (idx == 0) return@forEachIndexed
                val rawHref = match.groupValues[1]
                val fullUrl = if (rawHref.startsWith("http")) rawHref else baseOrigin + rawHref
                val isDir = rawHref.endsWith("/")
                val cleanName = rawHref.trimEnd('/').substringAfterLast('/')
                if (cleanName.isNotBlank()) {
                    results.add(
                        FileItem(
                            id = fullUrl,
                            name = java.net.URLDecoder.decode(cleanName, "UTF-8"),
                            path = fullUrl,
                            isDirectory = isDir,
                            sizeBytes = 0L,
                            lastModified = System.currentTimeMillis(),
                            cloudProviderId = CloudProviderType.WEBDAV.id
                        )
                    )
                }
            }
            return results.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
        }
    }
}

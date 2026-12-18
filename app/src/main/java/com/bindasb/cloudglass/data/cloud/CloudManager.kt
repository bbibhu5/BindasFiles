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

private val Context.cloudDataStore by preferencesDataStore(name = "cloud_accounts")

object CloudManager {
    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun getAccount(context: Context, type: CloudProviderType): CloudAccountConfig {
        val prefs = context.cloudDataStore.data.first()
        val token = prefs[stringPreferencesKey("${type.id}_token")].orEmpty()
        val url = prefs[stringPreferencesKey("${type.id}_url")].orEmpty()
        val user = prefs[stringPreferencesKey("${type.id}_user")].orEmpty()
        val pass = prefs[stringPreferencesKey("${type.id}_pass")].orEmpty()
        val connected = token.isNotBlank() || (type == CloudProviderType.WEBDAV && url.isNotBlank())
        return CloudAccountConfig(type, connected, token, url, user, pass)
    }

    suspend fun saveAccount(context: Context, config: CloudAccountConfig) {
        context.cloudDataStore.edit { prefs ->
            prefs[stringPreferencesKey("${config.type.id}_token")] = config.accessToken.trim()
            prefs[stringPreferencesKey("${config.type.id}_url")] = config.endpointUrl.trim()
            prefs[stringPreferencesKey("${config.type.id}_user")] = config.username.trim()
            prefs[stringPreferencesKey("${config.type.id}_pass")] = config.password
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
            if (!cfg.isConnected) error("${type.displayName} is not connected yet.")
            when (type) {
                CloudProviderType.GOOGLE_DRIVE -> listGoogleDrive(cfg.accessToken, folderPathOrId.ifBlank { "root" })
                CloudProviderType.ONEDRIVE -> listOneDrive(cfg.accessToken, folderPathOrId)
                CloudProviderType.DROPBOX -> listDropbox(cfg.accessToken, folderPathOrId)
                CloudProviderType.MEGA -> listMega(cfg.accessToken)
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
            val request = when (type) {
                CloudProviderType.GOOGLE_DRIVE -> Request.Builder()
                    .url("https://www.googleapis.com/drive/v3/files/${item.id}?alt=media")
                    .header("Authorization", "Bearer ${cfg.accessToken}")
                    .get().build()
                CloudProviderType.ONEDRIVE -> Request.Builder()
                    .url("https://graph.microsoft.com/v1.0/me/drive/items/${item.id}/content")
                    .header("Authorization", "Bearer ${cfg.accessToken}")
                    .get().build()
                CloudProviderType.DROPBOX -> Request.Builder()
                    .url("https://content.dropboxapi.com/2/files/download")
                    .header("Authorization", "Bearer ${cfg.accessToken}")
                    .header("Dropbox-API-Arg", "{\"path\":\"${item.path}\"}")
                    .post("".toRequestBody(null)).build()
                CloudProviderType.WEBDAV -> {
                    val b = Request.Builder().url(item.path).get()
                    if (cfg.username.isNotBlank()) b.header("Authorization", Credentials.basic(cfg.username, cfg.password))
                    b.build()
                }
                CloudProviderType.MEGA -> error("Use MEGA Gateway direct download URL for encrypted nodes.")
            }
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) error("Download failed: HTTP ${resp.code}")
                destFile.parentFile?.mkdirs()
                resp.body?.byteStream()?.use { input ->
                    destFile.outputStream().use { output -> input.copyTo(output) }
                } ?: error("Empty response body")
            }
            destFile
        }
    }

    suspend fun uploadFile(
        context: Context,
        type: CloudProviderType,
        localFile: File,
        remoteFolder: String = ""
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cfg = getAccount(context, type)
            val mediaType = "application/octet-stream".toMediaType()
            when (type) {
                CloudProviderType.GOOGLE_DRIVE -> {
                    val req = Request.Builder()
                        .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=media")
                        .header("Authorization", "Bearer ${cfg.accessToken}")
                        .post(localFile.asRequestBody(mediaType))
                        .build()
                    client.newCall(req).execute().use { r ->
                        if (!r.isSuccessful) error("Drive upload failed (${r.code})")
                        "Uploaded ${localFile.name} to Google Drive"
                    }
                }
                CloudProviderType.ONEDRIVE -> {
                    val target = if (remoteFolder.isBlank()) localFile.name else "$remoteFolder/${localFile.name}"
                    val req = Request.Builder()
                        .url("https://graph.microsoft.com/v1.0/me/drive/root:/$target:/content")
                        .header("Authorization", "Bearer ${cfg.accessToken}")
                        .put(localFile.asRequestBody(mediaType))
                        .build()
                    client.newCall(req).execute().use { r ->
                        if (!r.isSuccessful) error("OneDrive upload failed (${r.code})")
                        "Uploaded ${localFile.name} to OneDrive"
                    }
                }
                CloudProviderType.DROPBOX -> {
                    val remotePath = "${remoteFolder.trimEnd('/')}/${localFile.name}"
                    val req = Request.Builder()
                        .url("https://content.dropboxapi.com/2/files/upload")
                        .header("Authorization", "Bearer ${cfg.accessToken}")
                        .header("Dropbox-API-Arg", "{\"path\":\"$remotePath\",\"mode\":\"overwrite\"}")
                        .post(localFile.asRequestBody(mediaType))
                        .build()
                    client.newCall(req).execute().use { r ->
                        if (!r.isSuccessful) error("Dropbox upload failed (${r.code})")
                        "Uploaded ${localFile.name} to Dropbox"
                    }
                }
                CloudProviderType.WEBDAV -> {
                    val baseUrl = (remoteFolder.ifBlank { cfg.endpointUrl }).trimEnd('/')
                    val b = Request.Builder()
                        .url("$baseUrl/${URLEncoder.encode(localFile.name, "UTF-8")}")
                        .put(localFile.asRequestBody(mediaType))
                    if (cfg.username.isNotBlank()) b.header("Authorization", Credentials.basic(cfg.username, cfg.password))
                    client.newCall(b.build()).execute().use { r ->
                        if (!r.isSuccessful) error("WebDAV upload failed (${r.code})")
                        "Uploaded ${localFile.name} via WebDAV"
                    }
                }
                CloudProviderType.MEGA -> error("MEGA E2E upload requires a MEGA gateway endpoint.")
            }
        }
    }

    private fun listGoogleDrive(token: String, parentId: String): List<FileItem> {
        val q = URLEncoder.encode("'$parentId' in parents and trashed = false", "UTF-8")
        val url = "https://www.googleapis.com/drive/v3/files?q=$q&fields=files(id,name,mimeType,size,modifiedTime)&pageSize=100"
        val req = Request.Builder().url(url).header("Authorization", "Bearer $token").get().build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("Google Drive error ${resp.code}: ${body.take(160)}")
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
        val url = if (itemId.isBlank()) {
            "https://graph.microsoft.com/v1.0/me/drive/root/children"
        } else {
            "https://graph.microsoft.com/v1.0/me/drive/items/$itemId/children"
        }
        val req = Request.Builder().url(url).header("Authorization", "Bearer $token").get().build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("OneDrive error ${resp.code}: ${body.take(160)}")
            val values = JsonParser.parseString(body).asJsonObject.getAsJsonArray("value") ?: return emptyList()
            return values.map { el ->
                val o = el.asJsonObject
                val isDir = o.has("folder")
                val name = o.get("name")?.asString.orEmpty()
                FileItem(
                    id = o.get("id").asString,
                    name = name,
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
            if (!resp.isSuccessful) error("Dropbox error ${resp.code}: ${body.take(160)}")
            val entries = JsonParser.parseString(body).asJsonObject.getAsJsonArray("entries") ?: return emptyList()
            return entries.map { el ->
                val o = el.asJsonObject
                val isDir = o.get(".tag")?.asString == "folder"
                val name = o.get("name")?.asString.orEmpty()
                val pathLower = o.get("path_lower")?.asString.orEmpty()
                FileItem(
                    id = o.get("id")?.asString ?: pathLower,
                    name = name,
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
            if (!resp.isSuccessful) error("MEGA API error ${resp.code}")
            val arr = JsonParser.parseString(body)
            if (!arr.isJsonArray || arr.asJsonArray.isEmpty || !arr.asJsonArray[0].isJsonObject) {
                error("Invalid MEGA session ID (sid). Please refresh your MEGA session.")
            }
            val nodes = arr.asJsonArray[0].asJsonObject.getAsJsonArray("f") ?: return emptyList()
            return nodes.mapNotNull { el ->
                val o = el.asJsonObject
                val h = o.get("h")?.asString ?: return@mapNotNull null
                val t = o.get("t")?.asInt ?: 0
                FileItem(
                    id = h,
                    name = if (t == 1) "MEGA Folder ($h)" else "MEGA Node ($h)",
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
        if (cfg.username.isNotBlank()) {
            b.header("Authorization", Credentials.basic(cfg.username, cfg.password))
        }
        client.newCall(b.build()).execute().use { resp ->
            val xml = resp.body?.string().orEmpty()
            if (!resp.isSuccessful && resp.code != 207) error("WebDAV error ${resp.code}")
            val hrefRegex = Regex("<(?:[a-zA-Z0-9]+:)?href>([^<]+)</(?:[a-zA-Z0-9]+:)?href>")
            val baseOrigin = Regex("^(https?://[^/]+)").find(targetUrl)?.value.orEmpty()
            val results = mutableListOf<FileItem>()
            hrefRegex.findAll(xml).forEachIndexed { idx, match ->
                if (idx == 0) return@forEachIndexed // skip self folder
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

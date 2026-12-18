package com.bindasb.cloudglass.data.cloud

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.bindasb.cloudglass.data.ClipboardEntry
import com.bindasb.cloudglass.data.LocalFileRepository
import com.bindasb.cloudglass.model.CloudAccountConfig
import com.bindasb.cloudglass.model.CloudProviderType
import com.bindasb.cloudglass.model.FileItem
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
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
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS)
        .build()

    suspend fun getAccount(context: Context, type: CloudProviderType): CloudAccountConfig {
        val prefs = context.cloudDataStore.data.first()
        val email = prefs[stringPreferencesKey("${type.id}_email")].orEmpty()
        val pass = prefs[stringPreferencesKey("${type.id}_pass")].orEmpty()
        val token = prefs[stringPreferencesKey("${type.id}_token")].orEmpty()
        val url = prefs[stringPreferencesKey("${type.id}_url")].orEmpty()
        val connected = token.isNotBlank() || (type == CloudProviderType.WEBDAV && url.isNotBlank())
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
                CloudProviderType.GOOGLE_DRIVE -> {
                    val isGoogleDoc = item.mimeType.startsWith("application/vnd.google-apps.")
                    val url = if (isGoogleDoc) {
                        "https://www.googleapis.com/drive/v3/files/${item.id}/export?mimeType=application/pdf"
                    } else {
                        "https://www.googleapis.com/drive/v3/files/${item.id}?alt=media"
                    }
                    Request.Builder().url(url).header("Authorization", "Bearer $authToken").get().build()
                }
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
                CloudProviderType.MEGA -> error("Use WebDAV (rclone) for MEGA file transfers.")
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

    suspend fun uploadFile(
        context: Context,
        type: CloudProviderType,
        localFile: File,
        targetFolderIdOrUrl: String = ""
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (!localFile.exists() || localFile.isDirectory) error("Only files can be uploaded directly: ${localFile.name}")
            val cfg = getAccount(context, type)
            if (!cfg.isConnected) error("${type.displayName} is not connected.")
            val authToken = cfg.accessToken.ifBlank { cfg.password }
            val safeName = localFile.name.replace("\"", "_")
            val encodedName = URLEncoder.encode(safeName, "UTF-8").replace("+", "%20")

            val request = when (type) {
                CloudProviderType.GOOGLE_DRIVE -> {
                    val parent = targetFolderIdOrUrl.ifBlank { "root" }
                    val metaJson = """{"name":"$safeName","parents":["$parent"]}"""
                    val body = MultipartBody.Builder()
                        .setType("multipart/related".toMediaType())
                        .addPart(metaJson.toRequestBody("application/json; charset=UTF-8".toMediaType()))
                        .addPart(localFile.asRequestBody("application/octet-stream".toMediaType()))
                        .build()
                    Request.Builder()
                        .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart")
                        .header("Authorization", "Bearer $authToken")
                        .post(body)
                        .build()
                }
                CloudProviderType.ONEDRIVE -> {
                    val url = if (targetFolderIdOrUrl.isBlank()) {
                        "https://graph.microsoft.com/v1.0/me/drive/root:/$encodedName:/content"
                    } else {
                        "https://graph.microsoft.com/v1.0/me/drive/items/$targetFolderIdOrUrl:/$encodedName:/content"
                    }
                    Request.Builder()
                        .url(url)
                        .header("Authorization", "Bearer $authToken")
                        .put(localFile.asRequestBody("application/octet-stream".toMediaType()))
                        .build()
                }
                CloudProviderType.DROPBOX -> {
                    val destPath = "${targetFolderIdOrUrl.trimEnd('/')}/$safeName"
                    Request.Builder()
                        .url("https://content.dropboxapi.com/2/files/upload")
                        .header("Authorization", "Bearer $authToken")
                        .header("Dropbox-API-Arg", """{"path":"$destPath","mode":"overwrite","autorename":true}""")
                        .post(localFile.asRequestBody("application/octet-stream".toMediaType()))
                        .build()
                }
                CloudProviderType.WEBDAV -> {
                    val baseUrl = (targetFolderIdOrUrl.ifBlank { cfg.endpointUrl }).trimEnd('/')
                    val b = Request.Builder()
                        .url("$baseUrl/$encodedName")
                        .put(localFile.asRequestBody("application/octet-stream".toMediaType()))
                    if (cfg.email.isNotBlank()) b.header("Authorization", Credentials.basic(cfg.email, cfg.password))
                    b.build()
                }
                CloudProviderType.MEGA -> error("Use WebDAV (rclone) to upload to MEGA.")
            }

            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) error("Upload failed (HTTP ${resp.code})")
            }
        }
    }

    suspend fun createFolder(
        context: Context,
        type: CloudProviderType,
        parentIdOrUrl: String,
        folderName: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cfg = getAccount(context, type)
            val authToken = cfg.accessToken.ifBlank { cfg.password }
            val clean = folderName.trim().replace("\"", "_")
            if (clean.isEmpty()) error("Folder name cannot be empty")
            val encoded = URLEncoder.encode(clean, "UTF-8").replace("+", "%20")

            val req = when (type) {
                CloudProviderType.GOOGLE_DRIVE -> {
                    val parent = parentIdOrUrl.ifBlank { "root" }
                    val json = """{"name":"$clean","mimeType":"application/vnd.google-apps.folder","parents":["$parent"]}"""
                    Request.Builder()
                        .url("https://www.googleapis.com/drive/v3/files")
                        .header("Authorization", "Bearer $authToken")
                        .post(json.toRequestBody("application/json".toMediaType()))
                        .build()
                }
                CloudProviderType.ONEDRIVE -> {
                    val url = if (parentIdOrUrl.isBlank()) "https://graph.microsoft.com/v1.0/me/drive/root/children"
                    else "https://graph.microsoft.com/v1.0/me/drive/items/$parentIdOrUrl/children"
                    val json = """{"name":"$clean","folder":{},"@microsoft.graph.conflictBehavior":"rename"}"""
                    Request.Builder()
                        .url(url)
                        .header("Authorization", "Bearer $authToken")
                        .post(json.toRequestBody("application/json".toMediaType()))
                        .build()
                }
                CloudProviderType.DROPBOX -> {
                    val destPath = "${parentIdOrUrl.trimEnd('/')}/$clean"
                    val json = """{"path":"$destPath","autorename":true}"""
                    Request.Builder()
                        .url("https://api.dropboxapi.com/2/files/create_folder_v2")
                        .header("Authorization", "Bearer $authToken")
                        .post(json.toRequestBody("application/json".toMediaType()))
                        .build()
                }
                CloudProviderType.WEBDAV -> {
                    val baseUrl = (parentIdOrUrl.ifBlank { cfg.endpointUrl }).trimEnd('/')
                    val b = Request.Builder().url("$baseUrl/$encoded/").method("MKCOL", null)
                    if (cfg.email.isNotBlank()) b.header("Authorization", Credentials.basic(cfg.email, cfg.password))
                    b.build()
                }
                CloudProviderType.MEGA -> error("Use WebDAV (rclone) to create folders in MEGA.")
            }

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Create folder failed (HTTP ${resp.code})")
            }
        }
    }

    suspend fun deleteItem(
        context: Context,
        type: CloudProviderType,
        item: FileItem
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cfg = getAccount(context, type)
            val authToken = cfg.accessToken.ifBlank { cfg.password }
            val req = when (type) {
                CloudProviderType.GOOGLE_DRIVE -> Request.Builder()
                    .url("https://www.googleapis.com/drive/v3/files/${item.id}")
                    .header("Authorization", "Bearer $authToken")
                    .delete().build()
                CloudProviderType.ONEDRIVE -> Request.Builder()
                    .url("https://graph.microsoft.com/v1.0/me/drive/items/${item.id}")
                    .header("Authorization", "Bearer $authToken")
                    .delete().build()
                CloudProviderType.DROPBOX -> Request.Builder()
                    .url("https://api.dropboxapi.com/2/files/delete_v2")
                    .header("Authorization", "Bearer $authToken")
                    .post("""{"path":"${item.path}"}""".toRequestBody("application/json".toMediaType()))
                    .build()
                CloudProviderType.WEBDAV -> {
                    val b = Request.Builder().url(item.path).delete()
                    if (cfg.email.isNotBlank()) b.header("Authorization", Credentials.basic(cfg.email, cfg.password))
                    b.build()
                }
                CloudProviderType.MEGA -> error("Use WebDAV (rclone) to delete MEGA files.")
            }
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 204) error("Delete failed (HTTP ${resp.code})")
            }
        }
    }

    suspend fun pasteEntriesToLocal(
        context: Context,
        entries: List<ClipboardEntry>,
        destDirPath: String,
        isMove: Boolean
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            var count = 0
            val localPaths = entries.filter { !it.isCloud }.map { it.item.path }
            if (localPaths.isNotEmpty()) {
                val res = if (isMove) LocalFileRepository.moveFiles(localPaths, destDirPath)
                else LocalFileRepository.copyFiles(localPaths, destDirPath)
                count += res.getOrThrow()
            }
            entries.filter { it.isCloud }.forEach { entry ->
                val srcProvider = entry.sourceProvider ?: return@forEach
                if (!entry.item.isDirectory) {
                    val outName = if (entry.item.mimeType.startsWith("application/vnd.google-apps.") && !entry.item.name.endsWith(".pdf")) {
                        "${entry.item.name}.pdf"
                    } else entry.item.name
                    val destFile = File(destDirPath, outName)
                    downloadFile(context, srcProvider, entry.item, destFile).getOrThrow()
                    if (isMove) deleteItem(context, srcProvider, entry.item)
                    count++
                }
            }
            count
        }
    }

    suspend fun pasteEntriesToCloud(
        context: Context,
        entries: List<ClipboardEntry>,
        destProvider: CloudProviderType,
        destFolderIdOrUrl: String,
        isMove: Boolean
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            var count = 0
            entries.forEach { entry ->
                if (!entry.isCloud) {
                    val localFile = File(entry.item.path)
                    if (localFile.isFile) {
                        uploadFile(context, destProvider, localFile, destFolderIdOrUrl).getOrThrow()
                        if (isMove) localFile.delete()
                        count++
                    }
                } else {
                    val srcProvider = entry.sourceProvider ?: return@forEach
                    if (!entry.item.isDirectory) {
                        val tmp = File(context.cacheDir, "cloud_xfer/${entry.item.name}")
                        downloadFile(context, srcProvider, entry.item, tmp).getOrThrow()
                        uploadFile(context, destProvider, tmp, destFolderIdOrUrl).getOrThrow()
                        tmp.delete()
                        if (isMove) deleteItem(context, srcProvider, entry.item)
                        count++
                    }
                }
            }
            count
        }
    }

    private fun listGoogleDrive(token: String, parentId: String): List<FileItem> {
        val q = URLEncoder.encode("'$parentId' in parents and trashed = false", "UTF-8")
        val url = "https://www.googleapis.com/drive/v3/files?q=$q&fields=files(id,name,mimeType,size,modifiedTime)&pageSize=100"
        val req = Request.Builder().url(url).header("Authorization", "Bearer $token").get().build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("Google Drive token expired or invalid (HTTP ${resp.code}). Tap Reconnect to update token.")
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
            if (!resp.isSuccessful) error("OneDrive token expired or invalid (HTTP ${resp.code}).")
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
            if (!resp.isSuccessful) error("Dropbox token expired or invalid (HTTP ${resp.code}).")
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
                error("MEGA session could not be verified. Use WebDAV with rclone for full MEGA support.")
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

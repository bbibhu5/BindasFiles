package com.bindasb.cloudglass.data.cloud

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.Socket
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Unified Cloud & Network Storage Engine supporting:
 * - WebDAV (Nextcloud, ownCloud, Koofr, Yandex Disk, pCloud, Custom WebDAV)
 * - FTP (Passive RFC 959 client)
 * - Google Drive REST API v3
 * - Dropbox API v2
 * - Microsoft OneDrive Graph API
 */
object CloudProtocolEngine {

    suspend fun testConnection(account: CloudAccount, context: Context? = null): Result<Int> = withContext(Dispatchers.IO) {
        val startPath = when (account.provider) {
            CloudProviderType.GOOGLE_DRIVE -> "root"
            CloudProviderType.DROPBOX -> ""
            CloudProviderType.SAF_CLOUD -> ""
            else -> account.rootPath.ifBlank { "/" }
        }
        listFolder(account, startPath, context).map { it.size }
    }

    suspend fun listFolder(account: CloudAccount, folderIdOrPath: String, context: Context? = null): Result<List<CloudFileEntry>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val fresh = CloudOAuthEngine.refreshTokenIfNeeded(context, account)
                when (fresh.provider) {
                    CloudProviderType.GOOGLE_DRIVE -> listGoogleDrive(fresh, folderIdOrPath.ifBlank { "root" })
                    CloudProviderType.DROPBOX -> listDropbox(fresh, if (folderIdOrPath == "/") "" else folderIdOrPath)
                    CloudProviderType.ONEDRIVE -> listOneDrive(fresh, folderIdOrPath)
                    CloudProviderType.FTP -> listFtp(fresh, folderIdOrPath.ifBlank { "/" })
                    CloudProviderType.SAF_CLOUD -> listSaf(requireNotNull(context) { "Context required for System Drive" }, fresh, folderIdOrPath)
                    else -> listWebDav(fresh, folderIdOrPath.ifBlank { "/" })
                }.sortedWith(compareBy<CloudFileEntry>({ !it.isDirectory }, { it.name.lowercase() }))
            }
        }

    suspend fun downloadFile(account: CloudAccount, entry: CloudFileEntry, destFile: File, context: Context? = null): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val fresh = CloudOAuthEngine.refreshTokenIfNeeded(context, account)
                destFile.parentFile?.mkdirs()
                when (fresh.provider) {
                    CloudProviderType.GOOGLE_DRIVE -> downloadGoogleDrive(fresh, entry, destFile)
                    CloudProviderType.DROPBOX -> downloadDropbox(fresh, entry, destFile)
                    CloudProviderType.ONEDRIVE -> downloadOneDrive(fresh, entry, destFile)
                    CloudProviderType.FTP -> downloadFtp(fresh, entry, destFile)
                    CloudProviderType.SAF_CLOUD -> downloadSaf(requireNotNull(context) { "Context required" }, entry, destFile)
                    else -> downloadWebDav(fresh, entry, destFile)
                }
                destFile
            }
        }

    suspend fun uploadFile(account: CloudAccount, parentIdOrPath: String, localFile: File, context: Context? = null): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val fresh = CloudOAuthEngine.refreshTokenIfNeeded(context, account)
                when (fresh.provider) {
                    CloudProviderType.GOOGLE_DRIVE -> uploadGoogleDrive(fresh, parentIdOrPath.ifBlank { "root" }, localFile)
                    CloudProviderType.DROPBOX -> uploadDropbox(fresh, if (parentIdOrPath == "/") "" else parentIdOrPath, localFile)
                    CloudProviderType.ONEDRIVE -> uploadOneDrive(fresh, parentIdOrPath, localFile)
                    CloudProviderType.FTP -> uploadFtp(fresh, parentIdOrPath.ifBlank { "/" }, localFile)
                    CloudProviderType.SAF_CLOUD -> uploadSaf(requireNotNull(context) { "Context required" }, fresh, parentIdOrPath, localFile)
                    else -> uploadWebDav(fresh, parentIdOrPath.ifBlank { "/" }, localFile)
                }
                Unit
            }
        }

    suspend fun createFolder(account: CloudAccount, parentIdOrPath: String, name: String, context: Context? = null): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val fresh = CloudOAuthEngine.refreshTokenIfNeeded(context, account)
                when (fresh.provider) {
                    CloudProviderType.GOOGLE_DRIVE -> createFolderGoogleDrive(fresh, parentIdOrPath.ifBlank { "root" }, name)
                    CloudProviderType.DROPBOX -> createFolderDropbox(fresh, if (parentIdOrPath == "/") "" else parentIdOrPath, name)
                    CloudProviderType.ONEDRIVE -> createFolderOneDrive(fresh, parentIdOrPath, name)
                    CloudProviderType.FTP -> createFolderFtp(fresh, parentIdOrPath.ifBlank { "/" }, name)
                    CloudProviderType.SAF_CLOUD -> createFolderSaf(requireNotNull(context) { "Context required" }, fresh, parentIdOrPath, name)
                    else -> createFolderWebDav(fresh, parentIdOrPath.ifBlank { "/" }, name)
                }
                Unit
            }
        }

    suspend fun deleteEntry(account: CloudAccount, entry: CloudFileEntry, context: Context? = null): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val fresh = CloudOAuthEngine.refreshTokenIfNeeded(context, account)
                when (fresh.provider) {
                    CloudProviderType.GOOGLE_DRIVE -> deleteGoogleDrive(fresh, entry)
                    CloudProviderType.DROPBOX -> deleteDropbox(fresh, entry)
                    CloudProviderType.ONEDRIVE -> deleteOneDrive(fresh, entry)
                    CloudProviderType.FTP -> deleteFtp(fresh, entry)
                    CloudProviderType.SAF_CLOUD -> deleteSaf(requireNotNull(context) { "Context required" }, entry)
                    else -> deleteWebDav(fresh, entry)
                }
                Unit
            }
        }

    // -------------------------------------------------------------------------
    // WebDAV (Nextcloud, ownCloud, Koofr, Yandex Disk, pCloud, Custom)
    // -------------------------------------------------------------------------

    private fun webDavAuthHeader(account: CloudAccount): String? {
        if (account.username.isBlank() && account.passwordOrToken.isBlank()) return null
        val creds = "${account.username}:${account.passwordOrToken}".toByteArray(Charsets.UTF_8)
        return "Basic " + Base64.encodeToString(creds, Base64.NO_WRAP)
    }

    private fun webDavUrlFor(account: CloudAccount, relPath: String): String {
        val base = account.hostOrUrl.trim().trimEnd('/')
        val cleanRel = relPath.trim().trimStart('/')
        if (cleanRel.isEmpty()) return "$base/"
        val encoded = cleanRel.split("/").joinToString("/") {
            URLEncoder.encode(it, "UTF-8").replace("+", "%20")
        }
        return "$base/$encoded"
    }

    private fun listWebDav(account: CloudAccount, relPath: String): List<CloudFileEntry> {
        val targetUrl = webDavUrlFor(account, relPath)
        val conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "PROPFIND"
            setRequestProperty("Depth", "1")
            setRequestProperty("Content-Type", "application/xml; charset=utf-8")
            webDavAuthHeader(account)?.let { setRequestProperty("Authorization", it) }
            connectTimeout = 15_000
            readTimeout = 20_000
            doOutput = true
        }
        try {
            val body = """<?xml version="1.0" encoding="utf-8"?><d:propfind xmlns:d="DAV:"><d:prop><d:displayname/><d:getcontentlength/><d:resourcetype/></d:prop></d:propfind>"""
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code !in 200..299) error("WebDAV HTTP $code: ${conn.responseMessage}")
            val xml = conn.inputStream.bufferedReader().readText()
            return parseWebDavXml(xml, account, relPath)
        } finally {
            conn.disconnect()
        }
    }

    private fun parseWebDavXml(xml: String, account: CloudAccount, currentRel: String): List<CloudFileEntry> {
        val results = mutableListOf<CloudFileEntry>()
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xml))

        var inResponse = false
        var href = ""
        var displayName = ""
        var contentLength = 0L
        var isCollection = false
        var currentTag = ""

        val basePathNorm = URL(webDavUrlFor(account, "")).path.trimEnd('/')
        val currentFullPathNorm = URL(webDavUrlFor(account, currentRel)).path.trimEnd('/')

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val name = parser.name.lowercase()
                    currentTag = name
                    if (name == "response") {
                        inResponse = true
                        href = ""
                        displayName = ""
                        contentLength = 0L
                        isCollection = false
                    } else if (inResponse && name == "collection") {
                        isCollection = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inResponse) {
                        val txt = parser.text?.trim().orEmpty()
                        when (currentTag) {
                            "href" -> if (txt.isNotEmpty()) href += txt
                            "displayname" -> if (txt.isNotEmpty()) displayName += txt
                            "getcontentlength" -> contentLength = txt.toLongOrNull() ?: contentLength
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val name = parser.name.lowercase()
                    if (name == "response" && inResponse) {
                        inResponse = false
                        val decodedHref = runCatching {
                            val p = if (href.startsWith("http")) URL(href).path else href
                            URLDecoder.decode(p, "UTF-8")
                        }.getOrDefault(href).trimEnd('/')

                        if (decodedHref.isNotEmpty() && decodedHref != currentFullPathNorm) {
                            val rel = decodedHref.removePrefix(basePathNorm).trimStart('/')
                            val itemName = displayName.ifBlank { decodedHref.substringAfterLast('/') }
                            if (itemName.isNotBlank()) {
                                results.add(
                                    CloudFileEntry(
                                        id = rel,
                                        name = itemName,
                                        remotePath = "/$rel",
                                        isDirectory = isCollection || href.endsWith("/"),
                                        sizeBytes = contentLength
                                    )
                                )
                            }
                        }
                    }
                    currentTag = ""
                }
            }
            event = parser.next()
        }
        return results
    }

    private fun downloadWebDav(account: CloudAccount, entry: CloudFileEntry, destFile: File) {
        val conn = (URL(webDavUrlFor(account, entry.remotePath)).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            webDavAuthHeader(account)?.let { setRequestProperty("Authorization", it) }
            connectTimeout = 15_000
            readTimeout = 30_000
        }
        try {
            if (conn.responseCode !in 200..299) error("Download failed (HTTP ${conn.responseCode})")
            conn.inputStream.use { inp -> FileOutputStream(destFile).use { out -> inp.copyTo(out, 32 * 1024) } }
        } finally {
            conn.disconnect()
        }
    }

    private fun uploadWebDav(account: CloudAccount, parentRel: String, localFile: File) {
        val childRel = if (parentRel == "/" || parentRel.isBlank()) localFile.name else "${parentRel.trimEnd('/')}/${localFile.name}"
        val conn = (URL(webDavUrlFor(account, childRel)).openConnection() as HttpURLConnection).apply {
            requestMethod = "PUT"
            webDavAuthHeader(account)?.let { setRequestProperty("Authorization", it) }
            setFixedLengthStreamingMode(localFile.length())
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 30_000
        }
        try {
            conn.outputStream.use { out -> FileInputStream(localFile).use { inp -> inp.copyTo(out, 32 * 1024) } }
            if (conn.responseCode !in 200..299) error("Upload failed (HTTP ${conn.responseCode})")
        } finally {
            conn.disconnect()
        }
    }

    private fun createFolderWebDav(account: CloudAccount, parentRel: String, name: String) {
        val childRel = if (parentRel == "/" || parentRel.isBlank()) name else "${parentRel.trimEnd('/')}/$name"
        val conn = (URL(webDavUrlFor(account, childRel)).openConnection() as HttpURLConnection).apply {
            requestMethod = "MKCOL"
            webDavAuthHeader(account)?.let { setRequestProperty("Authorization", it) }
            connectTimeout = 15_000
        }
        try {
            if (conn.responseCode !in 200..299) error("Create folder failed (HTTP ${conn.responseCode})")
        } finally {
            conn.disconnect()
        }
    }

    private fun deleteWebDav(account: CloudAccount, entry: CloudFileEntry) {
        val conn = (URL(webDavUrlFor(account, entry.remotePath)).openConnection() as HttpURLConnection).apply {
            requestMethod = "DELETE"
            webDavAuthHeader(account)?.let { setRequestProperty("Authorization", it) }
            connectTimeout = 15_000
        }
        try {
            if (conn.responseCode !in 200..299) error("Delete failed (HTTP ${conn.responseCode})")
        } finally {
            conn.disconnect()
        }
    }

    // -------------------------------------------------------------------------
    // Google Drive REST API v3
    // -------------------------------------------------------------------------

    private fun listGoogleDrive(account: CloudAccount, folderId: String): List<CloudFileEntry> {
        val q = URLEncoder.encode("'$folderId' in parents and trashed = false", "UTF-8")
        val fields = URLEncoder.encode("files(id,name,mimeType,size)", "UTF-8")
        val url = "https://www.googleapis.com/drive/v3/files?q=$q&fields=$fields&pageSize=200"
        val json = httpJson(url, "GET", account.passwordOrToken)
        val arr = json.optJSONArray("files") ?: return emptyList()
        val out = mutableListOf<CloudFileEntry>()
        for (i in 0 until arr.length()) {
            val f = arr.getJSONObject(i)
            val mime = f.optString("mimeType", "*/*")
            val isDir = mime == "application/vnd.google-apps.folder"
            out.add(
                CloudFileEntry(
                    id = f.optString("id"),
                    name = f.optString("name"),
                    remotePath = f.optString("id"),
                    isDirectory = isDir,
                    sizeBytes = f.optString("size", "0").toLongOrNull() ?: 0L,
                    mimeType = mime
                )
            )
        }
        return out
    }

    private fun downloadGoogleDrive(account: CloudAccount, entry: CloudFileEntry, destFile: File) {
        val url = "https://www.googleapis.com/drive/v3/files/${entry.id}?alt=media"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            setRequestProperty("Authorization", "Bearer ${account.passwordOrToken.trim()}")
            connectTimeout = 15_000
            readTimeout = 30_000
        }
        try {
            if (conn.responseCode !in 200..299) error("Drive download HTTP ${conn.responseCode}")
            conn.inputStream.use { inp -> FileOutputStream(destFile).use { out -> inp.copyTo(out, 32 * 1024) } }
        } finally {
            conn.disconnect()
        }
    }

    private fun uploadGoogleDrive(account: CloudAccount, parentId: String, localFile: File) {
        val boundary = "BindasFilesBoundary${System.currentTimeMillis()}"
        val meta = JSONObject().apply {
            put("name", localFile.name)
            put("parents", org.json.JSONArray().put(parentId))
        }.toString()
        val conn = (URL("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Authorization", "Bearer ${account.passwordOrToken.trim()}")
            setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 30_000
        }
        try {
            conn.outputStream.use { out ->
                out.write("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$meta\r\n--$boundary\r\nContent-Type: application/octet-stream\r\n\r\n".toByteArray(Charsets.UTF_8))
                FileInputStream(localFile).use { inp -> inp.copyTo(out, 32 * 1024) }
                out.write("\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8))
            }
            if (conn.responseCode !in 200..299) error("Drive upload HTTP ${conn.responseCode}")
        } finally {
            conn.disconnect()
        }
    }

    private fun createFolderGoogleDrive(account: CloudAccount, parentId: String, name: String) {
        val body = JSONObject().apply {
            put("name", name)
            put("mimeType", "application/vnd.google-apps.folder")
            put("parents", org.json.JSONArray().put(parentId))
        }.toString()
        httpJson("https://www.googleapis.com/drive/v3/files", "POST", account.passwordOrToken, body)
    }

    private fun deleteGoogleDrive(account: CloudAccount, entry: CloudFileEntry) {
        val conn = (URL("https://www.googleapis.com/drive/v3/files/${entry.id}").openConnection() as HttpURLConnection).apply {
            requestMethod = "DELETE"
            setRequestProperty("Authorization", "Bearer ${account.passwordOrToken.trim()}")
            connectTimeout = 15_000
        }
        try {
            if (conn.responseCode !in 200..299) error("Drive delete HTTP ${conn.responseCode}")
        } finally {
            conn.disconnect()
        }
    }

    // -------------------------------------------------------------------------
    // Dropbox API v2
    // -------------------------------------------------------------------------

    private fun listDropbox(account: CloudAccount, path: String): List<CloudFileEntry> {
        val body = JSONObject().put("path", path).toString()
        val json = httpJson("https://api.dropboxapi.com/2/files/list_folder", "POST", account.passwordOrToken, body)
        val arr = json.optJSONArray("entries") ?: return emptyList()
        val out = mutableListOf<CloudFileEntry>()
        for (i in 0 until arr.length()) {
            val e = arr.getJSONObject(i)
            val isDir = e.optString(".tag") == "folder"
            val p = e.optString("path_display")
            out.add(
                CloudFileEntry(
                    id = e.optString("id", p),
                    name = e.optString("name"),
                    remotePath = p,
                    isDirectory = isDir,
                    sizeBytes = e.optLong("size", 0L)
                )
            )
        }
        return out
    }

    private fun downloadDropbox(account: CloudAccount, entry: CloudFileEntry, destFile: File) {
        val arg = JSONObject().put("path", entry.remotePath).toString()
        val conn = (URL("https://content.dropboxapi.com/2/files/download").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Authorization", "Bearer ${account.passwordOrToken.trim()}")
            setRequestProperty("Dropbox-API-Arg", arg)
            connectTimeout = 15_000
            readTimeout = 30_000
        }
        try {
            if (conn.responseCode !in 200..299) error("Dropbox download HTTP ${conn.responseCode}")
            conn.inputStream.use { inp -> FileOutputStream(destFile).use { out -> inp.copyTo(out, 32 * 1024) } }
        } finally {
            conn.disconnect()
        }
    }

    private fun uploadDropbox(account: CloudAccount, parentPath: String, localFile: File) {
        val targetPath = "${parentPath.trimEnd('/')}/${localFile.name}"
        val arg = JSONObject().put("path", targetPath).put("mode", "overwrite").toString()
        val conn = (URL("https://content.dropboxapi.com/2/files/upload").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Authorization", "Bearer ${account.passwordOrToken.trim()}")
            setRequestProperty("Dropbox-API-Arg", arg)
            setRequestProperty("Content-Type", "application/octet-stream")
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 30_000
        }
        try {
            conn.outputStream.use { out -> FileInputStream(localFile).use { inp -> inp.copyTo(out, 32 * 1024) } }
            if (conn.responseCode !in 200..299) error("Dropbox upload HTTP ${conn.responseCode}")
        } finally {
            conn.disconnect()
        }
    }

    private fun createFolderDropbox(account: CloudAccount, parentPath: String, name: String) {
        val targetPath = "${parentPath.trimEnd('/')}/$name"
        val body = JSONObject().put("path", targetPath).toString()
        httpJson("https://api.dropboxapi.com/2/files/create_folder_v2", "POST", account.passwordOrToken, body)
    }

    private fun deleteDropbox(account: CloudAccount, entry: CloudFileEntry) {
        val body = JSONObject().put("path", entry.remotePath).toString()
        httpJson("https://api.dropboxapi.com/2/files/delete_v2", "POST", account.passwordOrToken, body)
    }

    // -------------------------------------------------------------------------
    // Microsoft OneDrive (Graph API)
    // -------------------------------------------------------------------------

    private fun listOneDrive(account: CloudAccount, pathOrId: String): List<CloudFileEntry> {
        val endpoint = if (pathOrId.isBlank() || pathOrId == "/" || pathOrId == "root") {
            "https://graph.microsoft.com/v1.0/me/drive/root/children"
        } else {
            "https://graph.microsoft.com/v1.0/me/drive/items/$pathOrId/children"
        }
        val json = httpJson(endpoint, "GET", account.passwordOrToken)
        val arr = json.optJSONArray("value") ?: return emptyList()
        val out = mutableListOf<CloudFileEntry>()
        for (i in 0 until arr.length()) {
            val item = arr.getJSONObject(i)
            out.add(
                CloudFileEntry(
                    id = item.optString("id"),
                    name = item.optString("name"),
                    remotePath = item.optString("id"),
                    isDirectory = item.has("folder"),
                    sizeBytes = item.optLong("size", 0L)
                )
            )
        }
        return out
    }

    private fun downloadOneDrive(account: CloudAccount, entry: CloudFileEntry, destFile: File) {
        val conn = (URL("https://graph.microsoft.com/v1.0/me/drive/items/${entry.id}/content").openConnection() as HttpURLConnection).apply {
            setRequestProperty("Authorization", "Bearer ${account.passwordOrToken.trim()}")
            instanceFollowRedirects = true
            connectTimeout = 15_000
            readTimeout = 30_000
        }
        try {
            if (conn.responseCode !in 200..299) error("OneDrive download HTTP ${conn.responseCode}")
            conn.inputStream.use { inp -> FileOutputStream(destFile).use { out -> inp.copyTo(out, 32 * 1024) } }
        } finally {
            conn.disconnect()
        }
    }

    private fun uploadOneDrive(account: CloudAccount, parentId: String, localFile: File) {
        val encName = URLEncoder.encode(localFile.name, "UTF-8").replace("+", "%20")
        val endpoint = if (parentId.isBlank() || parentId == "/" || parentId == "root") {
            "https://graph.microsoft.com/v1.0/me/drive/root:/$encName:/content"
        } else {
            "https://graph.microsoft.com/v1.0/me/drive/items/$parentId:/$encName:/content"
        }
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "PUT"
            setRequestProperty("Authorization", "Bearer ${account.passwordOrToken.trim()}")
            setRequestProperty("Content-Type", "application/octet-stream")
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 30_000
        }
        try {
            conn.outputStream.use { out -> FileInputStream(localFile).use { inp -> inp.copyTo(out, 32 * 1024) } }
            if (conn.responseCode !in 200..299) error("OneDrive upload HTTP ${conn.responseCode}")
        } finally {
            conn.disconnect()
        }
    }

    private fun createFolderOneDrive(account: CloudAccount, parentId: String, name: String) {
        val endpoint = if (parentId.isBlank() || parentId == "/" || parentId == "root") {
            "https://graph.microsoft.com/v1.0/me/drive/root/children"
        } else {
            "https://graph.microsoft.com/v1.0/me/drive/items/$parentId/children"
        }
        val body = JSONObject().apply {
            put("name", name)
            put("folder", JSONObject())
        }.toString()
        httpJson(endpoint, "POST", account.passwordOrToken, body)
    }

    private fun deleteOneDrive(account: CloudAccount, entry: CloudFileEntry) {
        val conn = (URL("https://graph.microsoft.com/v1.0/me/drive/items/${entry.id}").openConnection() as HttpURLConnection).apply {
            requestMethod = "DELETE"
            setRequestProperty("Authorization", "Bearer ${account.passwordOrToken.trim()}")
            connectTimeout = 15_000
        }
        try {
            if (conn.responseCode !in 200..299) error("OneDrive delete HTTP ${conn.responseCode}")
        } finally {
            conn.disconnect()
        }
    }

    // -------------------------------------------------------------------------
    // Pure Kotlin RFC 959 FTP Client (Passive Mode)
    // -------------------------------------------------------------------------

    private fun <T> withFtpSession(account: CloudAccount, block: (BufferedReader, BufferedWriter) -> T): T {
        val host = account.hostOrUrl.trim().removePrefix("ftp://").substringBefore("/")
        val port = account.port.takeIf { it > 0 } ?: 21
        Socket(host, port).use { ctrl ->
            ctrl.soTimeout = 15_000
            val reader = BufferedReader(InputStreamReader(ctrl.getInputStream()))
            val writer = BufferedWriter(OutputStreamWriter(ctrl.getOutputStream()))
            readFtpResponse(reader) // greeting
            val user = account.username.ifBlank { "anonymous" }
            val pass = account.passwordOrToken.ifBlank { "bindas@local" }
            sendFtp(writer, reader, "USER $user")
            val passResp = sendFtp(writer, reader, "PASS $pass")
            if (!passResp.startsWith("230")) error("FTP login failed: $passResp")
            sendFtp(writer, reader, "TYPE I")
            return try {
                block(reader, writer)
            } finally {
                runCatching {
                    writer.write("QUIT\r\n")
                    writer.flush()
                }
            }
        }
    }

    private fun openPasvDataSocket(reader: BufferedReader, writer: BufferedWriter): Socket {
        val resp = sendFtp(writer, reader, "PASV")
        val inside = resp.substringAfter("(").substringBefore(")")
        val nums = inside.split(",").mapNotNull { it.trim().toIntOrNull() }
        if (nums.size < 6) error("Invalid FTP PASV response: $resp")
        val ip = "${nums[0]}.${nums[1]}.${nums[2]}.${nums[3]}"
        val port = nums[4] * 256 + nums[5]
        return Socket(ip, port).apply { soTimeout = 20_000 }
    }

    private fun listFtp(account: CloudAccount, path: String): List<CloudFileEntry> = withFtpSession(account) { r, w ->
        val clean = if (path.isBlank()) "/" else path
        sendFtp(w, r, "CWD $clean")
        val out = mutableListOf<CloudFileEntry>()
        openPasvDataSocket(r, w).use { dataSock ->
            w.write("LIST\r\n"); w.flush()
            readFtpResponse(r) // 150
            BufferedReader(InputStreamReader(dataSock.getInputStream())).use { dr ->
                dr.lineSequence().forEach { line ->
                    val parts = line.trim().split(Regex("\\s+"), limit = 9)
                    if (parts.size >= 9) {
                        val perms = parts[0]
                        val isDir = perms.startsWith("d")
                        val size = parts[4].toLongOrNull() ?: 0L
                        val name = parts[8].trim()
                        if (name != "." && name != "..") {
                            val full = if (clean == "/") "/$name" else "${clean.trimEnd('/')}/$name"
                            out.add(CloudFileEntry(id = full, name = name, remotePath = full, isDirectory = isDir, sizeBytes = size))
                        }
                    }
                }
            }
            readFtpResponse(r) // 226
        }
        out
    }

    private fun downloadFtp(account: CloudAccount, entry: CloudFileEntry, destFile: File) {
        withFtpSession(account) { r, w ->
            openPasvDataSocket(r, w).use { dataSock ->
                w.write("RETR ${entry.remotePath}\r\n"); w.flush()
                val resp = readFtpResponse(r)
                if (!resp.startsWith("1")) error("FTP RETR failed: $resp")
                BufferedInputStream(dataSock.getInputStream()).use { inp ->
                    FileOutputStream(destFile).use { out -> inp.copyTo(out, 32 * 1024) }
                }
                readFtpResponse(r)
            }
        }
    }

    private fun uploadFtp(account: CloudAccount, parentPath: String, localFile: File) {
        withFtpSession(account) { r, w ->
            val remote = if (parentPath == "/" || parentPath.isBlank()) "/${localFile.name}" else "${parentPath.trimEnd('/')}/${localFile.name}"
            openPasvDataSocket(r, w).use { dataSock ->
                w.write("STOR $remote\r\n"); w.flush()
                val resp = readFtpResponse(r)
                if (!resp.startsWith("1")) error("FTP STOR failed: $resp")
                FileInputStream(localFile).use { inp -> dataSock.getOutputStream().use { out -> inp.copyTo(out, 32 * 1024) } }
                readFtpResponse(r)
            }
        }
    }

    private fun createFolderFtp(account: CloudAccount, parentPath: String, name: String) {
        withFtpSession(account) { r, w ->
            val target = if (parentPath == "/" || parentPath.isBlank()) "/$name" else "${parentPath.trimEnd('/')}/$name"
            val resp = sendFtp(w, r, "MKD $target")
            if (!resp.startsWith("257")) error("FTP MKD failed: $resp")
        }
    }

    private fun deleteFtp(account: CloudAccount, entry: CloudFileEntry) {
        withFtpSession(account) { r, w ->
            val cmd = if (entry.isDirectory) "RMD ${entry.remotePath}" else "DELE ${entry.remotePath}"
            val resp = sendFtp(w, r, cmd)
            if (!resp.startsWith("250")) error("FTP delete failed: $resp")
        }
    }

    private fun sendFtp(writer: BufferedWriter, reader: BufferedReader, cmd: String): String {
        writer.write("$cmd\r\n")
        writer.flush()
        return readFtpResponse(reader)
    }

    private fun readFtpResponse(reader: BufferedReader): String {
        val sb = StringBuilder()
        while (true) {
            val line = reader.readLine() ?: break
            sb.append(line).append('\n')
            if (line.length >= 4 && line[0].isDigit() && line[1].isDigit() && line[2].isDigit() && line[3] == ' ') {
                break
            }
        }
        return sb.toString().trim()
    }

    // -------------------------------------------------------------------------
    // Shared JSON HTTP Helper
    // -------------------------------------------------------------------------

    private fun httpJson(url: String, method: String, bearerToken: String, jsonBody: String? = null): JSONObject {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            setRequestProperty("Authorization", "Bearer ${bearerToken.trim()}")
            if (jsonBody != null) {
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                doOutput = true
            }
            connectTimeout = 15_000
            readTimeout = 20_000
        }
        try {
            if (jsonBody != null) {
                conn.outputStream.use { it.write(jsonBody.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.readText().orEmpty()
            if (code !in 200..299) error("HTTP $code: ${text.take(140)}")
            return if (text.isBlank()) JSONObject() else JSONObject(text)
        } finally {
            conn.disconnect()
        }
    }

    // -------------------------------------------------------------------------
    // Android System Cloud / Storage Access Framework (DocumentsContract)
    // -------------------------------------------------------------------------

    private fun listSaf(context: Context, account: CloudAccount, parentDocId: String): List<CloudFileEntry> {
        val treeUri = Uri.parse(account.safTreeUri)
        val docId = parentDocId.ifBlank { DocumentsContract.getTreeDocumentId(treeUri) }
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )
        val out = mutableListOf<CloudFileEntry>()
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { c ->
            val idIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            val modIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
            while (c.moveToNext()) {
                val cid = if (idIdx >= 0) c.getString(idIdx) ?: "" else ""
                val cname = if (nameIdx >= 0) c.getString(nameIdx) ?: "" else ""
                val mime = if (mimeIdx >= 0) c.getString(mimeIdx) ?: "*/*" else "*/*"
                val size = if (sizeIdx >= 0 && !c.isNull(sizeIdx)) c.getLong(sizeIdx) else 0L
                val mod = if (modIdx >= 0 && !c.isNull(modIdx)) c.getLong(modIdx) else 0L
                val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, cid).toString()
                if (cname.isNotBlank()) {
                    out.add(
                        CloudFileEntry(
                            id = docUri,
                            name = cname,
                            remotePath = cid,
                            isDirectory = isDir,
                            sizeBytes = size,
                            lastModified = mod,
                            mimeType = mime
                        )
                    )
                }
            }
        }
        return out
    }

    private fun downloadSaf(context: Context, entry: CloudFileEntry, destFile: File) {
        val docUri = Uri.parse(entry.id)
        context.contentResolver.openInputStream(docUri)?.use { inp ->
            FileOutputStream(destFile).use { out -> inp.copyTo(out, 32 * 1024) }
        } ?: error("Cannot open stream for ${entry.name}")
    }

    private fun uploadSaf(context: Context, account: CloudAccount, parentDocId: String, localFile: File) {
        val treeUri = Uri.parse(account.safTreeUri)
        val pid = parentDocId.ifBlank { DocumentsContract.getTreeDocumentId(treeUri) }
        val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, pid)
        val created = DocumentsContract.createDocument(context.contentResolver, parentUri, "application/octet-stream", localFile.name)
            ?: error("Could not create document ${localFile.name}")
        context.contentResolver.openOutputStream(created)?.use { out ->
            FileInputStream(localFile).use { inp -> inp.copyTo(out, 32 * 1024) }
        } ?: error("Could not write to ${localFile.name}")
    }

    private fun createFolderSaf(context: Context, account: CloudAccount, parentDocId: String, name: String) {
        val treeUri = Uri.parse(account.safTreeUri)
        val pid = parentDocId.ifBlank { DocumentsContract.getTreeDocumentId(treeUri) }
        val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, pid)
        DocumentsContract.createDocument(context.contentResolver, parentUri, DocumentsContract.Document.MIME_TYPE_DIR, name)
            ?: error("Could not create folder $name")
    }

    private fun deleteSaf(context: Context, entry: CloudFileEntry) {
        val docUri = Uri.parse(entry.id)
        if (!DocumentsContract.deleteDocument(context.contentResolver, docUri)) {
            error("Could not delete ${entry.name}")
        }
    }
}

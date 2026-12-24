package com.bindasb.cloudglass.data

import com.bindasb.cloudglass.model.FileItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Built-in Wireless Wi-Fi HTTP File Server (Solid Explorer FTP/Wi-Fi Server equivalent).
 * Lets any browser on the same Wi-Fi browse, download, and upload files to Bindas Files.
 */
object WirelessFileServer {
    const val DEFAULT_PORT = 8888

    @Volatile
    var isRunning: Boolean = false
        private set

    @Volatile
    var activePort: Int = DEFAULT_PORT
        private set

    @Volatile
    var recentLogs: List<String> = emptyList()
        private set

    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null
    private var rootDir: File = File(LocalFileRepository.rootStoragePath)
    private var onLogUpdate: ((List<String>) -> Unit)? = null

    fun setLogListener(listener: ((List<String>) -> Unit)?) {
        onLogUpdate = listener
    }

    private fun log(msg: String) {
        val next = (listOf(msg) + recentLogs).take(25)
        recentLogs = next
        onLogUpdate?.invoke(next)
    }

    fun getLocalIpAddress(): String {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        return@runCatching addr.hostAddress ?: "127.0.0.1"
                    }
                }
            }
            "127.0.0.1"
        }.getOrDefault("127.0.0.1")
    }

    fun start(scope: CoroutineScope, port: Int = DEFAULT_PORT, rootPath: String = LocalFileRepository.rootStoragePath) {
        if (isRunning) return
        rootDir = File(rootPath)
        activePort = port
        serverJob = scope.launch(Dispatchers.IO) {
            runCatching {
                val ss = ServerSocket(port)
                serverSocket = ss
                isRunning = true
                log("Server started on http://${getLocalIpAddress()}:$port")
                while (isActive && !ss.isClosed) {
                    val client = ss.accept()
                    launch(Dispatchers.IO) { handleClient(client) }
                }
            }.onFailure { err ->
                if (isRunning) log("Server stopped: ${err.message}")
            }
            isRunning = false
        }
    }

    fun stop() {
        isRunning = false
        runCatching { serverSocket?.close() }
        serverSocket = null
        serverJob?.cancel()
        serverJob = null
        log("Server stopped")
    }

    private fun handleClient(socket: Socket) {
        socket.use { s ->
            s.soTimeout = 15_000
            val input = BufferedInputStream(s.getInputStream())
            val output = s.getOutputStream()

            val headerLine = readLineAscii(input) ?: return
            val parts = headerLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0]
            val rawTarget = parts[1]

            val headers = mutableMapOf<String, String>()
            while (true) {
                val line = readLineAscii(input) ?: break
                if (line.isEmpty()) break
                val colon = line.indexOf(':')
                if (colon > 0) {
                    headers[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
                }
            }

            val pathPart = rawTarget.substringBefore("?")
            val queryPart = rawTarget.substringAfter("?", "")
            val relPath = URLDecoder.decode(pathPart.removePrefix("/"), "UTF-8")

            if (method == "POST" && pathPart == "/upload") {
                handleRawUpload(input, output, headers, queryPart)
                return
            }

            val target = resolveSafeFile(relPath)
            if (target == null || !target.exists()) {
                sendHtml(output, 404, "<h2>404 — Not Found</h2>")
                return
            }

            if (target.isDirectory) {
                log("Browse /${relPath}")
                sendHtml(output, 200, renderDirectoryHtml(relPath, target))
            } else {
                log("Download ${target.name} (${FileItem.formatBytes(target.length())})")
                sendFile(output, target)
            }
        }
    }

    private fun handleRawUpload(
        input: BufferedInputStream,
        output: OutputStream,
        headers: Map<String, String>,
        query: String
    ) {
        val params = query.split("&").mapNotNull {
            val kv = it.split("=", limit = 2)
            if (kv.size == 2) kv[0] to URLDecoder.decode(kv[1], "UTF-8") else null
        }.toMap()
        val dirRel = params["dir"].orEmpty()
        val fileName = params["name"].orEmpty().ifBlank { "upload_${System.currentTimeMillis()}.bin" }
        val targetDir = resolveSafeFile(dirRel) ?: rootDir
        val contentLen = headers["content-length"]?.toLongOrNull() ?: 0L
        if (contentLen <= 0L) {
            sendText(output, 400, "Empty upload")
            return
        }
        val outFile = File(targetDir, File(fileName).name)
        FileOutputStream(outFile).use { fos ->
            val buf = ByteArray(16 * 1024)
            var remaining = contentLen
            while (remaining > 0L) {
                val toRead = minOf(buf.size.toLong(), remaining).toInt()
                val read = input.read(buf, 0, toRead)
                if (read <= 0) break
                fos.write(buf, 0, read)
                remaining -= read
            }
        }
        log("Uploaded ${outFile.name} (${FileItem.formatBytes(outFile.length())})")
        sendText(output, 200, "Uploaded ${outFile.name}")
    }

    private fun resolveSafeFile(relPath: String): File? {
        val canonicalRoot = rootDir.canonicalPath
        val candidate = if (relPath.isBlank()) rootDir else File(rootDir, relPath)
        val canonicalCandidate = candidate.canonicalPath
        return if (canonicalCandidate.startsWith(canonicalRoot)) candidate else null
    }

    private fun renderDirectoryHtml(relPath: String, dir: File): String {
        val items = dir.listFiles()?.toList().orEmpty()
            .sortedWith(compareBy<File>({ !it.isDirectory }, { it.name.lowercase() }))
        val encodedDir = URLEncoder.encode(relPath, "UTF-8")
        val parentLink = if (relPath.isNotBlank()) {
            val parentRel = relPath.substringBeforeLast("/", "")
            """<a class="row" href="/$parentRel">⬆️ .. (Parent Folder)</a>"""
        } else ""

        val rows = items.joinToString("\n") { f ->
            val childRel = if (relPath.isBlank()) f.name else "$relPath/${f.name}"
            val encodedPath = childRel.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
            val icon = if (f.isDirectory) "📁" else "📄"
            val size = if (f.isDirectory) "Folder" else FileItem.formatBytes(f.length())
            """<a class="row" href="/$encodedPath"><span>$icon ${escapeHtml(f.name)}</span><span class="meta">$size</span></a>"""
        }

        return """
            <!doctype html>
            <html>
            <head>
              <meta charset="utf-8"/>
              <meta name="viewport" content="width=device-width,initial-scale=1"/>
              <title>Bindas Files — Wi-Fi Server</title>
              <style>
                body{font-family:system-ui,-apple-system,sans-serif;background:#0b1220;color:#f1f5f9;margin:0;padding:20px;max-width:860px;margin-inline:auto}
                h1{font-size:22px;margin:0 0 6px} .sub{color:#94a3b8;font-size:13px;margin-bottom:16px}
                .card{background:#162033;border-radius:18px;padding:14px;margin-bottom:16px}
                .row{display:flex;justify-content:space-between;padding:11px 12px;color:#e2e8f0;text-decoration:none;border-radius:12px}
                .row:hover{background:#1e293b} .meta{color:#38bdf8;font-size:12px}
                input,button{padding:10px 14px;border-radius:12px;border:none;font-size:14px}
                button{background:#38bdf8;color:#082f49;font-weight:700;cursor:pointer}
              </style>
            </head>
            <body>
              <h1>Bindas Files · Wi-Fi Server</h1>
              <div class="sub">/${escapeHtml(relPath)}</div>
              <div class="card">
                <input type="file" id="f"/> <button onclick="upload()">Upload to this folder</button>
                <span id="st" style="margin-left:10px;color:#38bdf8;font-size:13px"></span>
              </div>
              <div class="card">$parentLink$rows</div>
              <script>
                async function upload(){
                  const el=document.getElementById('f'); if(!el.files.length) return;
                  const file=el.files[0]; document.getElementById('st').textContent='Uploading...';
                  const res=await fetch('/upload?dir=$encodedDir&name='+encodeURIComponent(file.name),{method:'POST',body:file});
                  document.getElementById('st').textContent=await res.text();
                  setTimeout(()=>location.reload(),600);
                }
              </script>
            </body>
            </html>
        """.trimIndent()
    }

    private fun sendHtml(out: OutputStream, status: Int, html: String) {
        val bytes = html.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 $status OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.UTF_8))
        out.write(bytes)
        out.flush()
    }

    private fun sendText(out: OutputStream, status: Int, text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 $status OK\r\nContent-Type: text/plain; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.UTF_8))
        out.write(bytes)
        out.flush()
    }

    private fun sendFile(out: OutputStream, file: File) {
        val header = "HTTP/1.1 200 OK\r\n" +
            "Content-Type: application/octet-stream\r\n" +
            "Content-Disposition: attachment; filename=\"${file.name.replace("\"", "")}\"\r\n" +
            "Content-Length: ${file.length()}\r\n" +
            "Connection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.UTF_8))
        FileInputStream(file).use { fis -> fis.copyTo(out, 32 * 1024) }
        out.flush()
    }

    private fun readLineAscii(input: BufferedInputStream): String? {
        val baos = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b == -1) return if (baos.size() == 0) null else baos.toString("UTF-8")
            if (b == '\n'.code) break
            if (b != '\r'.code) baos.write(b)
        }
        return baos.toString("UTF-8")
    }

    private fun escapeHtml(s: String): String =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}

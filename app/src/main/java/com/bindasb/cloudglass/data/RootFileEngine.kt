package com.bindasb.cloudglass.data

import com.bindasb.cloudglass.model.FileItem
import com.bindasb.cloudglass.model.FileKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * Root Explorer Engine (Magisk / KernelSU / APatch su shell support).
 */
object RootFileEngine {

    private fun quote(path: String): String = "'${path.replace("'", "'\\''")}'"

    suspend fun isRootAvailable(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val proc = ProcessBuilder("su", "-c", "id").redirectErrorStream(true).start()
            val out = BufferedReader(InputStreamReader(proc.inputStream)).readText()
            proc.waitFor() == 0 && out.contains("uid=0")
        }.getOrDefault(false)
    }

    suspend fun runSu(command: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val proc = ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
            val output = BufferedReader(InputStreamReader(proc.inputStream)).readText()
            val code = proc.waitFor()
            if (code != 0) error(output.ifBlank { "Root command failed (exit $code)" })
            output
        }
    }

    suspend fun listRootDirectory(
        path: String,
        showHidden: Boolean = true
    ): List<FileItem> = withContext(Dispatchers.IO) {
        val cleanPath = if (path.isBlank()) "/" else path
        val cmd = "ls -la ${quote(cleanPath)} 2>/dev/null"
        val out = runSu(cmd).getOrNull() ?: return@withContext emptyList()
        val items = mutableListOf<FileItem>()
        for (line in out.lines()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("total ")) continue
            val parts = trimmed.split(Regex("\\s+"), limit = 8)
            if (parts.size < 8) continue
            val perms = parts[0]
            val isDir = perms.startsWith("d") || perms.startsWith("l")
            val size = parts[4].toLongOrNull() ?: 0L
            val rawName = parts[7]
            val name = rawName.substringBefore(" -> ").trim()
            if (name == "." || name == "..") continue
            if (!showHidden && name.startsWith(".")) continue
            val fullPath = if (cleanPath == "/") "/$name" else "$cleanPath/$name"
            items.add(
                FileItem(
                    id = "root:$fullPath",
                    name = name,
                    path = fullPath,
                    isDirectory = isDir,
                    sizeBytes = if (isDir) 0L else size,
                    lastModified = System.currentTimeMillis(),
                    kind = if (isDir) FileKind.FOLDER else FileItem.detectKind(name),
                    permissions = perms,
                    isRootEntry = true
                )
            )
        }
        items.sortedWith(compareBy<FileItem>({ !it.isDirectory }, { it.name.lowercase() }))
    }

    suspend fun chmod(path: String, octalMode: String): Result<Unit> {
        val clean = octalMode.trim()
        if (!clean.matches(Regex("^[0-7]{3,4}$"))) {
            return Result.failure(IllegalArgumentException("Use 3 or 4 octal digits (e.g. 0644 or 0755)"))
        }
        return runSu("chmod $clean ${quote(path)}").map { }
    }

    suspend fun copyRoot(srcPath: String, destDirPath: String): Result<Unit> =
        runSu("cp -rf ${quote(srcPath)} ${quote(destDirPath)}").map { }

    suspend fun moveRoot(srcPath: String, destDirPath: String): Result<Unit> =
        runSu("mv -f ${quote(srcPath)} ${quote(destDirPath)}").map { }

    suspend fun deleteRoot(path: String): Result<Unit> =
        runSu("rm -rf ${quote(path)}").map { }

    suspend fun mkdirRoot(parentPath: String, name: String): Result<Unit> {
        val target = if (parentPath == "/") "/$name" else "$parentPath/$name"
        return runSu("mkdir -p ${quote(target)}").map { }
    }
}

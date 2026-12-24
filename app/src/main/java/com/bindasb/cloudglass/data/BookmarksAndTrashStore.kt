package com.bindasb.cloudglass.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.bindasb.cloudglass.model.FileItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

private val Context.bookmarksDataStore by preferencesDataStore(name = "bindas_bookmarks_store")

data class BookmarkEntry(
    val title: String,
    val path: String
)

object BookmarksStore {
    private val KEY_BOOKMARKS = stringSetPreferencesKey("folder_bookmarks")

    fun observe(context: Context): Flow<List<BookmarkEntry>> =
        context.bookmarksDataStore.data.map { prefs ->
            (prefs[KEY_BOOKMARKS] ?: emptySet())
                .mapNotNull { raw ->
                    val path = raw.trim()
                    if (path.isEmpty()) null
                    else BookmarkEntry(File(path).name.ifBlank { path }, path)
                }
                .sortedBy { it.title.lowercase() }
        }

    suspend fun toggle(context: Context, path: String): Boolean {
        var added = false
        context.bookmarksDataStore.edit { prefs ->
            val current = (prefs[KEY_BOOKMARKS] ?: emptySet()).toMutableSet()
            if (current.contains(path)) {
                current.remove(path)
                added = false
            } else {
                current.add(path)
                added = true
            }
            prefs[KEY_BOOKMARKS] = current
        }
        return added
    }

    suspend fun remove(context: Context, path: String) {
        context.bookmarksDataStore.edit { prefs ->
            val current = (prefs[KEY_BOOKMARKS] ?: emptySet()).toMutableSet()
            current.remove(path)
            prefs[KEY_BOOKMARKS] = current
        }
    }
}

data class TrashEntry(
    val trashedFile: File,
    val originalPath: String,
    val originalName: String,
    val deletedAtMs: Long,
    val sizeBytes: Long
)

/**
 * Local Recycle Bin (.BindasTrash) so deleted files can be restored anytime.
 */
object RecycleBinManager {
    private fun trashDir(): File {
        val dir = File(LocalFileRepository.rootStoragePath, ".BindasTrash")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun metaFileFor(trashed: File): File = File(trashDir(), "${trashed.name}.meta")

    suspend fun moveToTrash(paths: List<String>): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = trashDir()
            var count = 0
            for (p in paths) {
                val src = File(p)
                if (!src.exists()) continue
                val stamp = System.currentTimeMillis()
                val dest = File(dir, "${stamp}_${src.name}")
                val moved = src.renameTo(dest) || run {
                    if (src.isDirectory) src.copyRecursively(dest, overwrite = true)
                    else src.copyTo(dest, overwrite = true)
                    src.deleteRecursively()
                }
                if (moved) {
                    metaFileFor(dest).writeText("${src.absolutePath}\n${src.name}\n$stamp")
                    count++
                }
            }
            count
        }
    }

    suspend fun listTrash(): List<TrashEntry> = withContext(Dispatchers.IO) {
        val dir = trashDir()
        val files = dir.listFiles()?.filter { !it.name.endsWith(".meta") }.orEmpty()
        files.map { f ->
            val meta = metaFileFor(f)
            val lines = if (meta.exists()) runCatching { meta.readLines() }.getOrDefault(emptyList()) else emptyList()
            val origPath = lines.getOrNull(0) ?: File(LocalFileRepository.rootStoragePath, f.name.substringAfter("_")).absolutePath
            val origName = lines.getOrNull(1) ?: f.name.substringAfter("_")
            val deletedAt = lines.getOrNull(2)?.toLongOrNull() ?: f.lastModified()
            val size = if (f.isDirectory) calculateDirSize(f) else f.length()
            TrashEntry(f, origPath, origName, deletedAt, size)
        }.sortedByDescending { it.deletedAtMs }
    }

    suspend fun restore(entry: TrashEntry): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dest = File(entry.originalPath)
            dest.parentFile?.mkdirs()
            val target = if (dest.exists()) {
                File(dest.parentFile, "restored_${System.currentTimeMillis()}_${dest.name}")
            } else dest
            val ok = entry.trashedFile.renameTo(target) || run {
                if (entry.trashedFile.isDirectory) entry.trashedFile.copyRecursively(target, overwrite = true)
                else entry.trashedFile.copyTo(target, overwrite = true)
                entry.trashedFile.deleteRecursively()
            }
            if (!ok) error("Could not restore ${entry.originalName}")
            metaFileFor(entry.trashedFile).delete()
            target
        }
    }

    suspend fun deletePermanently(entry: TrashEntry): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            entry.trashedFile.deleteRecursively()
            metaFileFor(entry.trashedFile).delete()
            Unit
        }
    }

    suspend fun emptyTrash(): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val entries = listTrash()
            entries.forEach {
                it.trashedFile.deleteRecursively()
                metaFileFor(it.trashedFile).delete()
            }
            entries.size
        }
    }

    fun calculateDirSize(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        var total = 0L
        file.walkTopDown().maxDepth(6).forEach { if (it.isFile) total += it.length() }
        return total
    }
}

data class FileChecksums(
    val md5: String,
    val sha1: String,
    val sha256: String
)

object ChecksumEngine {
    suspend fun compute(file: File): Result<FileChecksums> = withContext(Dispatchers.IO) {
        runCatching {
            require(file.exists() && file.isFile) { "Checksums require a file" }
            val md5 = MessageDigest.getInstance("MD5")
            val sha1 = MessageDigest.getInstance("SHA-1")
            val sha256 = MessageDigest.getInstance("SHA-256")
            val buf = ByteArray(32 * 1024)
            FileInputStream(file).use { fis ->
                while (true) {
                    val read = fis.read(buf)
                    if (read <= 0) break
                    md5.update(buf, 0, read)
                    sha1.update(buf, 0, read)
                    sha256.update(buf, 0, read)
                }
            }
            FileChecksums(
                md5 = md5.digest().toHex(),
                sha1 = sha1.digest().toHex(),
                sha256 = sha256.digest().toHex()
            )
        }
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}

enum class RenameCaseMode(val label: String) {
    KEEP("Keep"),
    LOWER("lowercase"),
    UPPER("UPPERCASE")
}

data class BatchRenameRule(
    val prefix: String = "",
    val suffix: String = "",
    val findText: String = "",
    val replaceText: String = "",
    val addNumbering: Boolean = false,
    val startNumber: Int = 1,
    val caseMode: RenameCaseMode = RenameCaseMode.KEEP
)

object BatchRenameEngine {
    fun preview(items: List<FileItem>, rule: BatchRenameRule): List<Pair<FileItem, String>> {
        return items.mapIndexed { idx, item ->
            val dotIdx = if (item.isDirectory) -1 else item.name.lastIndexOf('.')
            val base = if (dotIdx > 0) item.name.substring(0, dotIdx) else item.name
            val ext = if (dotIdx > 0) item.name.substring(dotIdx) else ""

            var transformed = base
            if (rule.findText.isNotEmpty()) {
                transformed = transformed.replace(rule.findText, rule.replaceText, ignoreCase = false)
            }
            transformed = "${rule.prefix}$transformed${rule.suffix}"
            if (rule.addNumbering) {
                val num = (rule.startNumber + idx).toString().padStart(2, '0')
                transformed = "${transformed}_$num"
            }
            transformed = when (rule.caseMode) {
                RenameCaseMode.KEEP -> transformed
                RenameCaseMode.LOWER -> transformed.lowercase()
                RenameCaseMode.UPPER -> transformed.uppercase()
            }
            item to "$transformed$ext"
        }
    }

    suspend fun apply(items: List<FileItem>, rule: BatchRenameRule): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val plan = preview(items, rule)
            var count = 0
            for ((item, newName) in plan) {
                if (newName.isBlank() || newName == item.name) continue
                val src = File(item.path)
                val dest = File(src.parentFile, newName)
                if (!dest.exists() && src.renameTo(dest)) {
                    count++
                }
            }
            count
        }
    }
}

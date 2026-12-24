package com.bindasb.cloudglass.data

import android.os.Environment
import android.os.StatFs
import com.bindasb.cloudglass.model.FileCategory
import com.bindasb.cloudglass.model.FileItem
import com.bindasb.cloudglass.model.FileKind
import com.bindasb.cloudglass.model.StorageStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

enum class SortOrder(val label: String) {
    NAME_ASC("Name A–Z"),
    NAME_DESC("Name Z–A"),
    SIZE_DESC("Largest First"),
    SIZE_ASC("Smallest First"),
    DATE_DESC("Newest First"),
    DATE_ASC("Oldest First"),
    TYPE_ASC("File Type")
}

object LocalFileRepository {

    val rootStoragePath: String
        get() = Environment.getExternalStorageDirectory().absolutePath

    fun getInternalStorageStats(): StorageStats {
        return try {
            val stat = StatFs(Environment.getExternalStorageDirectory().path)
            val total = stat.blockCountLong * stat.blockSizeLong
            val free = stat.availableBlocksLong * stat.blockSizeLong
            StorageStats(totalBytes = total, usedBytes = total - free, freeBytes = free)
        } catch (_: Exception) {
            StorageStats(1L, 0L, 1L)
        }
    }

    suspend fun listDirectory(
        path: String,
        sortOrder: SortOrder = SortOrder.NAME_ASC,
        showHidden: Boolean = false,
        foldersFirst: Boolean = true
    ): List<FileItem> = withContext(Dispatchers.IO) {
        val dir = File(path)
        val raw = dir.listFiles()?.toList().orEmpty()
            .filter { showHidden || !it.name.startsWith(".") }
            .map { FileItem.fromLocalFile(it) }
        sortFiles(raw, sortOrder, foldersFirst)
    }

    suspend fun searchFiles(
        rootPath: String = rootStoragePath,
        query: String,
        maxResults: Int = 200
    ): List<FileItem> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val q = query.trim().lowercase()
        val results = mutableListOf<FileItem>()
        val root = File(rootPath)
        root.walkTopDown()
            .onEnter { !it.name.startsWith(".") && it.name != "Android" }
            .forEach { file ->
                if (results.size >= maxResults) return@forEach
                if (file.name.lowercase().contains(q)) {
                    results.add(FileItem.fromLocalFile(file))
                }
            }
        results
    }

    suspend fun listByCategory(category: FileCategory, maxResults: Int = 250): List<FileItem> =
        withContext(Dispatchers.IO) {
            if (category == FileCategory.DOWNLOADS) {
                val dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                return@withContext listDirectory(dl.absolutePath, SortOrder.DATE_DESC)
            }
            val matches = mutableListOf<FileItem>()
            val root = File(rootStoragePath)
            root.walkTopDown()
                .maxDepth(5)
                .onEnter { !it.name.startsWith(".") && it.name != "Android" }
                .forEach { file ->
                    if (matches.size >= maxResults || file.isDirectory) return@forEach
                    val kind = FileItem.detectKind(file.name)
                    val ok = when (category) {
                        FileCategory.IMAGES -> kind == FileKind.IMAGE
                        FileCategory.VIDEOS -> kind == FileKind.VIDEO
                        FileCategory.AUDIO -> kind == FileKind.AUDIO
                        FileCategory.DOCUMENTS -> kind in setOf(
                            FileKind.PDF, FileKind.WORD, FileKind.EXCEL, FileKind.POWERPOINT, FileKind.TEXT
                        )
                        FileCategory.ARCHIVES -> kind == FileKind.ARCHIVE || kind == FileKind.DISK_IMAGE
                        FileCategory.CODE -> kind == FileKind.CODE
                        FileCategory.APKS -> kind == FileKind.APK
                        FileCategory.DOWNLOADS -> true
                    }
                    if (ok) matches.add(FileItem.fromLocalFile(file))
                }
            matches.sortedByDescending { it.lastModified }
        }

    suspend fun getRecentFiles(limit: Int = 18): List<FileItem> = withContext(Dispatchers.IO) {
        val list = mutableListOf<FileItem>()
        val root = File(rootStoragePath)
        root.walkTopDown()
            .maxDepth(4)
            .onEnter { !it.name.startsWith(".") && it.name != "Android" }
            .forEach { file ->
                if (!file.isDirectory && file.length() > 0) {
                    list.add(FileItem.fromLocalFile(file))
                }
            }
        list.sortedByDescending { it.lastModified }.take(limit)
    }

    suspend fun computeFolderStats(path: String): Pair<Long, Int> = withContext(Dispatchers.IO) {
        val dir = File(path)
        if (!dir.exists()) return@withContext (0L to 0)
        if (dir.isFile) return@withContext (dir.length() to 1)
        var bytes = 0L
        var count = 0
        dir.walkTopDown().maxDepth(6).forEach { f ->
            if (f.isFile) {
                bytes += f.length()
                count++
            }
        }
        bytes to count
    }

    suspend fun createFolder(parentPath: String, name: String): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val target = File(parentPath, name.trim())
            if (!target.exists() && !target.mkdirs()) {
                error("Could not create folder $name")
            }
            target
        }
    }

    suspend fun createNewFile(parentPath: String, name: String, initialContent: String = ""): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val target = File(parentPath, name.trim())
                target.writeText(initialContent)
                target
            }
        }

    suspend fun renameFile(path: String, newName: String): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val src = File(path)
            val dest = File(src.parentFile, newName.trim())
            if (!src.renameTo(dest)) error("Rename failed")
            dest
        }
    }

    suspend fun deleteFiles(paths: List<String>): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            var count = 0
            paths.forEach { p ->
                val f = File(p)
                if (f.exists() && f.deleteRecursively()) count++
            }
            count
        }
    }

    suspend fun copyFiles(sourcePaths: List<String>, targetDirPath: String): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val targetDir = File(targetDirPath)
                var count = 0
                sourcePaths.forEach { p ->
                    val src = File(p)
                    val dest = File(targetDir, src.name)
                    if (src.isDirectory) {
                        src.copyRecursively(dest, overwrite = true)
                    } else {
                        src.copyTo(dest, overwrite = true)
                    }
                    count++
                }
                count
            }
        }

    suspend fun moveFiles(sourcePaths: List<String>, targetDirPath: String): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val targetDir = File(targetDirPath)
                var count = 0
                sourcePaths.forEach { p ->
                    val src = File(p)
                    val dest = File(targetDir, src.name)
                    if (!src.renameTo(dest)) {
                        if (src.isDirectory) src.copyRecursively(dest, overwrite = true)
                        else src.copyTo(dest, overwrite = true)
                        src.deleteRecursively()
                    }
                    count++
                }
                count
            }
        }

    fun sortFiles(files: List<FileItem>, order: SortOrder, foldersFirst: Boolean = true): List<FileItem> {
        val base: Comparator<FileItem> = when (order) {
            SortOrder.NAME_ASC -> compareBy { it.name.lowercase() }
            SortOrder.NAME_DESC -> compareByDescending { it.name.lowercase() }
            SortOrder.SIZE_DESC -> compareByDescending { it.sizeBytes }
            SortOrder.SIZE_ASC -> compareBy { it.sizeBytes }
            SortOrder.DATE_DESC -> compareByDescending { it.lastModified }
            SortOrder.DATE_ASC -> compareBy { it.lastModified }
            SortOrder.TYPE_ASC -> compareBy<FileItem> { it.extension }.thenBy { it.name.lowercase() }
        }
        val finalComparator = if (foldersFirst) compareBy<FileItem> { !it.isDirectory }.then(base) else base
        return files.sortedWith(finalComparator)
    }

    data class StorageVolumeInfo(
        val name: String,
        val path: String,
        val stats: StorageStats,
        val isRemovable: Boolean
    )

    fun getStorageVolumes(context: android.content.Context): List<StorageVolumeInfo> {
        val volumes = mutableListOf(
            StorageVolumeInfo(
                name = "Internal Storage",
                path = rootStoragePath,
                stats = getInternalStorageStats(),
                isRemovable = false
            )
        )
        runCatching {
            val dirs = androidx.core.content.ContextCompat.getExternalFilesDirs(context, null)
            dirs.drop(1).filterNotNull().forEachIndexed { idx, appDir ->
                val rootPath = appDir.absolutePath.substringBefore("/Android/data")
                val f = File(rootPath)
                if (f.exists() && f.canRead() && rootPath != rootStoragePath) {
                    val stat = StatFs(f.path)
                    val total = stat.blockCountLong * stat.blockSizeLong
                    val free = stat.availableBlocksLong * stat.blockSizeLong
                    volumes.add(
                        StorageVolumeInfo(
                            name = "SD / USB Storage ${idx + 1}",
                            path = rootPath,
                            stats = StorageStats(total, total - free, free),
                            isRemovable = true
                        )
                    )
                }
            }
        }
        return volumes
    }
}

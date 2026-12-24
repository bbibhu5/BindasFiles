package com.bindasb.cloudglass.data

import com.bindasb.cloudglass.model.FileItem
import com.bindasb.cloudglass.model.FileKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

data class FolderSizeEntry(
    val name: String,
    val path: String,
    val sizeBytes: Long,
    val fileCount: Int,
    val fractionOfTotal: Float
)

data class DuplicateGroup(
    val hash: String,
    val sizeBytes: Long,
    val files: List<FileItem>
) {
    val wastedBytes: Long get() = sizeBytes * (files.size - 1).coerceAtLeast(0)
}

data class StorageAnalysisReport(
    val totalScannedBytes: Long,
    val totalFiles: Int,
    val topFolders: List<FolderSizeEntry>,
    val largestFiles: List<FileItem>,
    val duplicateGroups: List<DuplicateGroup>,
    val emptyFolders: List<FileItem>,
    val breakdownByKind: Map<FileKind, Long>
)

object StorageAnalyzerEngine {

    suspend fun analyze(rootPath: String = LocalFileRepository.rootStoragePath): StorageAnalysisReport =
        withContext(Dispatchers.IO) {
            val root = File(rootPath)
            val topChildren = root.listFiles()?.toList().orEmpty()
                .filter { it.name != ".BindasTrash" && it.name != "Android" }

            val folderMap = mutableMapOf<String, Pair<Long, Int>>() // path -> (bytes, count)
            val allFiles = mutableListOf<File>()
            val emptyFolders = mutableListOf<FileItem>()
            val kindBytes = mutableMapOf<FileKind, Long>()
            var totalBytes = 0L

            for (child in topChildren) {
                if (child.isFile) {
                    val len = child.length()
                    totalBytes += len
                    allFiles.add(child)
                    val k = FileItem.detectKind(child.name)
                    kindBytes[k] = (kindBytes[k] ?: 0L) + len
                } else if (child.isDirectory) {
                    var dirBytes = 0L
                    var dirCount = 0
                    child.walkTopDown()
                        .maxDepth(6)
                        .onEnter { it.name != ".BindasTrash" }
                        .forEach { f ->
                            if (f.isFile) {
                                val len = f.length()
                                dirBytes += len
                                dirCount++
                                totalBytes += len
                                allFiles.add(f)
                                val k = FileItem.detectKind(f.name)
                                kindBytes[k] = (kindBytes[k] ?: 0L) + len
                            } else if (f.isDirectory && f != child) {
                                val kids = f.listFiles()
                                if (kids != null && kids.isEmpty() && emptyFolders.size < 120) {
                                    emptyFolders.add(FileItem.fromLocalFile(f))
                                }
                            }
                        }
                    if (dirCount == 0 && (child.listFiles()?.isEmpty() == true) && emptyFolders.size < 120) {
                        emptyFolders.add(FileItem.fromLocalFile(child))
                    }
                    folderMap[child.absolutePath] = dirBytes to dirCount
                }
            }

            val denom = totalBytes.coerceAtLeast(1L).toFloat()
            val topFolders = folderMap.entries
                .map { (path, pair) ->
                    FolderSizeEntry(
                        name = File(path).name.ifBlank { path },
                        path = path,
                        sizeBytes = pair.first,
                        fileCount = pair.second,
                        fractionOfTotal = (pair.first / denom).coerceIn(0f, 1f)
                    )
                }
                .sortedByDescending { it.sizeBytes }
                .take(25)

            val largestFiles = allFiles
                .sortedByDescending { it.length() }
                .take(40)
                .map { FileItem.fromLocalFile(it) }

            // Duplicate finder: group by exact size (> 64KB), then verify quick head+tail SHA-256
            val sizeBuckets = allFiles
                .filter { it.length() >= 64 * 1024L }
                .groupBy { it.length() }
                .filter { it.value.size > 1 }

            val duplicates = mutableListOf<DuplicateGroup>()
            for ((size, candidates) in sizeBuckets) {
                val byHash = mutableMapOf<String, MutableList<FileItem>>()
                for (f in candidates) {
                    val hash = quickSignatureHash(f) ?: continue
                    byHash.getOrPut(hash) { mutableListOf() }.add(FileItem.fromLocalFile(f))
                }
                for ((hash, group) in byHash) {
                    if (group.size > 1) {
                        duplicates.add(DuplicateGroup(hash, size, group))
                    }
                }
            }

            StorageAnalysisReport(
                totalScannedBytes = totalBytes,
                totalFiles = allFiles.size,
                topFolders = topFolders,
                largestFiles = largestFiles,
                duplicateGroups = duplicates.sortedByDescending { it.wastedBytes }.take(30),
                emptyFolders = emptyFolders,
                breakdownByKind = kindBytes.toMap()
            )
        }

    private fun quickSignatureHash(file: File): String? = runCatching {
        val md = MessageDigest.getInstance("SHA-256")
        val len = file.length()
        val buf = ByteArray(16 * 1024)
        FileInputStream(file).use { fis ->
            val first = fis.read(buf)
            if (first > 0) md.update(buf, 0, first)
            if (len > 32 * 1024L) {
                fis.skip(len - 32 * 1024L)
                val tail = fis.read(buf)
                if (tail > 0) md.update(buf, 0, tail)
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()
}

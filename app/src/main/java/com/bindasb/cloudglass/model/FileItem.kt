package com.bindasb.cloudglass.model

import java.io.File
import java.util.Locale

enum class FileKind {
    FOLDER, IMAGE, VIDEO, AUDIO, PDF, WORD, EXCEL, POWERPOINT,
    CODE, TEXT, ARCHIVE, DISK_IMAGE, APK, ENCRYPTED, OTHER
}

enum class FileCategory(val title: String) {
    IMAGES("Images"),
    VIDEOS("Videos"),
    AUDIO("Audio"),
    DOCUMENTS("Docs"),
    ARCHIVES("Archives"),
    CODE("Code"),
    APKS("APKs"),
    DOWNLOADS("Downloads")
}

data class FileItem(
    val id: String,
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModified: Long,
    val mimeType: String = "*/*",
    val kind: FileKind = if (isDirectory) FileKind.FOLDER else detectKind(name),
    val cloudProviderId: String? = null,
    val downloadUrl: String? = null,
    val permissions: String? = null,
    val isRootEntry: Boolean = false
) {
    val extension: String
        get() = name.substringAfterLast('.', "").lowercase(Locale.ROOT)

    val formattedSize: String
        get() = if (isDirectory) "Folder" else formatBytes(sizeBytes)

    companion object {
        fun fromLocalFile(file: File): FileItem = FileItem(
            id = file.absolutePath,
            name = file.name.ifEmpty { "/" },
            path = file.absolutePath,
            isDirectory = file.isDirectory,
            sizeBytes = if (file.isDirectory) 0L else file.length(),
            lastModified = file.lastModified(),
            kind = if (file.isDirectory) FileKind.FOLDER else detectKind(file.name)
        )

        fun detectKind(fileName: String): FileKind {
            val lower = fileName.lowercase(Locale.ROOT)
            if (lower.endsWith(".bindasenc") || lower.endsWith(".sec") || lower.endsWith(".enc")) {
                return FileKind.ENCRYPTED
            }
            if (lower.endsWith(".tar.gz") || lower.endsWith(".tar.bz2") || lower.endsWith(".tar.xz")) {
                return FileKind.ARCHIVE
            }
            return when (lower.substringAfterLast('.', "")) {
                "jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "svg" -> FileKind.IMAGE
                "mp4", "mkv", "mov", "avi", "webm", "flv", "m4v", "3gp" -> FileKind.VIDEO
                "mp3", "wav", "flac", "aac", "ogg", "m4a", "opus" -> FileKind.AUDIO
                "pdf" -> FileKind.PDF
                "doc", "docx" -> FileKind.WORD
                "xls", "xlsx", "csv" -> FileKind.EXCEL
                "ppt", "pptx" -> FileKind.POWERPOINT
                "kt", "kts", "java", "py", "js", "ts", "jsx", "tsx", "html", "htm", "css",
                "xml", "json", "yaml", "yml", "c", "cpp", "h", "hpp", "cs", "go", "rs",
                "sh", "bash", "sql", "php", "rb", "swift", "dart", "gradle" -> FileKind.CODE
                "txt", "md", "log", "ini", "cfg", "properties", "env", "conf" -> FileKind.TEXT
                "zip", "rar", "tar", "tgz", "gz", "7z", "bz2", "xz", "jar" -> FileKind.ARCHIVE
                "img", "bin", "iso" -> FileKind.DISK_IMAGE
                "apk", "apks", "apkm", "xapk" -> FileKind.APK
                else -> FileKind.OTHER
            }
        }

        fun formatBytes(bytes: Long): String {
            if (bytes < 1024L) return "$bytes B"
            val kb = bytes / 1024.0
            if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
            val mb = kb / 1024.0
            if (mb < 1024.0) return String.format(Locale.US, "%.2f MB", mb)
            val gb = mb / 1024.0
            return String.format(Locale.US, "%.2f GB", gb)
        }
    }
}

data class StorageStats(
    val totalBytes: Long,
    val usedBytes: Long,
    val freeBytes: Long
) {
    val usedFraction: Float
        get() = if (totalBytes > 0) (usedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

package com.bindasb.cloudglass.data.archive

import com.github.junrar.Archive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

data class ArchiveEntryInfo(
    val name: String,
    val size: Long,
    val isDirectory: Boolean
)

object ArchiveEngine {

    suspend fun listEntries(archiveFile: File): Result<List<ArchiveEntryInfo>> = withContext(Dispatchers.IO) {
        runCatching {
            val lower = archiveFile.name.lowercase(Locale.ROOT)
            when {
                lower.endsWith(".zip") || lower.endsWith(".jar") || lower.endsWith(".apk") -> listZip(archiveFile)
                lower.endsWith(".rar") -> listRar(archiveFile)
                lower.endsWith(".tar.gz") || lower.endsWith(".tgz") -> listTarGz(archiveFile)
                lower.endsWith(".tar.bz2") -> listTarBz2(archiveFile)
                lower.endsWith(".tar") -> listTar(archiveFile)
                lower.endsWith(".7z") -> list7z(archiveFile)
                lower.endsWith(".gz") -> listOf(
                    ArchiveEntryInfo(archiveFile.name.removeSuffix(".gz"), archiveFile.length(), false)
                )
                lower.endsWith(".img") -> inspectDiskImage(archiveFile)
                lower.endsWith(".bin") -> inspectBinImage(archiveFile)
                else -> error("Unsupported archive format: ${archiveFile.extension}")
            }
        }
    }

    suspend fun extractAll(archiveFile: File, destDir: File): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            destDir.mkdirs()
            val lower = archiveFile.name.lowercase(Locale.ROOT)
            when {
                lower.endsWith(".zip") || lower.endsWith(".jar") || lower.endsWith(".apk") -> extractZip(archiveFile, destDir)
                lower.endsWith(".rar") -> extractRar(archiveFile, destDir)
                lower.endsWith(".tar.gz") || lower.endsWith(".tgz") -> extractTarGz(archiveFile, destDir)
                lower.endsWith(".tar.bz2") -> extractTarBz2(archiveFile, destDir)
                lower.endsWith(".tar") -> extractTar(archiveFile, destDir)
                lower.endsWith(".7z") -> extract7z(archiveFile, destDir)
                lower.endsWith(".gz") -> extractSingleGz(archiveFile, destDir)
                lower.endsWith(".img") -> extractDiskImage(archiveFile, destDir)
                lower.endsWith(".bin") -> extractBinImage(archiveFile, destDir)
                else -> error("Unsupported format for extraction: ${archiveFile.extension}")
            }
        }
    }

    suspend fun createZip(sourceFiles: List<File>, outputZip: File): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            outputZip.parentFile?.mkdirs()
            ZipOutputStream(FileOutputStream(outputZip)).use { zos ->
                sourceFiles.forEach { file ->
                    addToZip(zos, file, file.name)
                }
            }
            outputZip
        }
    }

    private fun addToZip(zos: ZipOutputStream, file: File, entryName: String) {
        if (file.isDirectory) {
            val dirEntry = if (entryName.endsWith("/")) entryName else "$entryName/"
            zos.putNextEntry(ZipEntry(dirEntry))
            zos.closeEntry()
            file.listFiles()?.forEach { child ->
                addToZip(zos, child, "$dirEntry${child.name}")
            }
        } else {
            zos.putNextEntry(ZipEntry(entryName))
            file.inputStream().use { it.copyTo(zos) }
            zos.closeEntry()
        }
    }

    private fun safeTarget(destDir: File, entryName: String): File {
        val clean = entryName.replace('\\', '/').trimStart('/')
        val out = File(destDir, clean)
        val canonicalDest = destDir.canonicalPath
        val canonicalOut = out.canonicalPath
        if (!canonicalOut.startsWith(canonicalDest)) {
            error("Blocked unsafe path traversal entry: $entryName")
        }
        return out
    }

    private fun listZip(file: File): List<ArchiveEntryInfo> = ZipFile(file).use { zf ->
        zf.entries().asSequence().map { e ->
            ArchiveEntryInfo(e.name, e.size.coerceAtLeast(0L), e.isDirectory)
        }.toList()
    }

    private fun extractZip(file: File, destDir: File): Int {
        var count = 0
        ZipFile(file).use { zf ->
            zf.entries().asSequence().forEach { e ->
                val out = safeTarget(destDir, e.name)
                if (e.isDirectory) {
                    out.mkdirs()
                } else {
                    out.parentFile?.mkdirs()
                    zf.getInputStream(e).use { input ->
                        out.outputStream().use { input.copyTo(it) }
                    }
                    count++
                }
            }
        }
        return count
    }

    private fun listRar(file: File): List<ArchiveEntryInfo> {
        val list = mutableListOf<ArchiveEntryInfo>()
        Archive(file).use { arch ->
            var fh = arch.nextFileHeader()
            while (fh != null) {
                list.add(ArchiveEntryInfo(fh.fileName, fh.fullUnpackSize, fh.isDirectory))
                fh = arch.nextFileHeader()
            }
        }
        return list
    }

    private fun extractRar(file: File, destDir: File): Int {
        var count = 0
        Archive(file).use { arch ->
            var fh = arch.nextFileHeader()
            while (fh != null) {
                val out = safeTarget(destDir, fh.fileName)
                if (fh.isDirectory) {
                    out.mkdirs()
                } else {
                    out.parentFile?.mkdirs()
                    FileOutputStream(out).use { os -> arch.extractFile(fh, os) }
                    count++
                }
                fh = arch.nextFileHeader()
            }
        }
        return count
    }

    private fun listTarStream(tis: TarArchiveInputStream): List<ArchiveEntryInfo> {
        val items = mutableListOf<ArchiveEntryInfo>()
        var entry = tis.nextEntry
        while (entry != null) {
            items.add(ArchiveEntryInfo(entry.name, entry.size, entry.isDirectory))
            entry = tis.nextEntry
        }
        return items
    }

    private fun extractTarStream(tis: TarArchiveInputStream, destDir: File): Int {
        var count = 0
        var entry = tis.nextEntry
        while (entry != null) {
            val out = safeTarget(destDir, entry.name)
            if (entry.isDirectory) {
                out.mkdirs()
            } else {
                out.parentFile?.mkdirs()
                out.outputStream().use { tis.copyTo(it) }
                count++
            }
            entry = tis.nextEntry
        }
        return count
    }

    private fun listTar(file: File) = TarArchiveInputStream(BufferedInputStream(FileInputStream(file))).use { listTarStream(it) }
    private fun extractTar(file: File, destDir: File) = TarArchiveInputStream(BufferedInputStream(FileInputStream(file))).use { extractTarStream(it, destDir) }

    private fun listTarGz(file: File) = TarArchiveInputStream(GzipCompressorInputStream(BufferedInputStream(FileInputStream(file)))).use { listTarStream(it) }
    private fun extractTarGz(file: File, destDir: File) = TarArchiveInputStream(GzipCompressorInputStream(BufferedInputStream(FileInputStream(file)))).use { extractTarStream(it, destDir) }

    private fun listTarBz2(file: File) = TarArchiveInputStream(BZip2CompressorInputStream(BufferedInputStream(FileInputStream(file)))).use { listTarStream(it) }
    private fun extractTarBz2(file: File, destDir: File) = TarArchiveInputStream(BZip2CompressorInputStream(BufferedInputStream(FileInputStream(file)))).use { extractTarStream(it, destDir) }

    private fun extractSingleGz(file: File, destDir: File): Int {
        val outName = file.name.removeSuffix(".gz").ifBlank { "${file.name}.out" }
        val out = safeTarget(destDir, outName)
        GzipCompressorInputStream(BufferedInputStream(FileInputStream(file))).use { gis ->
            out.outputStream().use { gis.copyTo(it) }
        }
        return 1
    }

    private fun list7z(file: File): List<ArchiveEntryInfo> {
        val list = mutableListOf<ArchiveEntryInfo>()
        SevenZFile.builder().setFile(file).get().use { sz ->
            var entry = sz.nextEntry
            while (entry != null) {
                list.add(ArchiveEntryInfo(entry.name, entry.size, entry.isDirectory))
                entry = sz.nextEntry
            }
        }
        return list
    }

    private fun extract7z(file: File, destDir: File): Int {
        var count = 0
        SevenZFile.builder().setFile(file).get().use { sz ->
            val buf = ByteArray(8192)
            var entry = sz.nextEntry
            while (entry != null) {
                val out = safeTarget(destDir, entry.name)
                if (entry.isDirectory) {
                    out.mkdirs()
                } else {
                    out.parentFile?.mkdirs()
                    out.outputStream().use { os ->
                        var read = sz.read(buf)
                        while (read > 0) {
                            os.write(buf, 0, read)
                            read = sz.read(buf)
                        }
                    }
                    count++
                }
                entry = sz.nextEntry
            }
        }
        return count
    }

    private fun inspectDiskImage(file: File): List<ArchiveEntryInfo> {
        val entries = mutableListOf<ArchiveEntryInfo>()
        RandomAccessFile(file, "r").use { raf ->
            val header = ByteArray(minOf(4096L, raf.length()).toInt())
            raf.readFully(header)
            val magic = String(header.copyOfRange(0, minOf(8, header.size)), Charsets.ISO_8859_1)
            when {
                magic.startsWith("ANDROID!") -> {
                    entries.add(ArchiveEntryInfo("boot_header.bin (Android Boot Image)", 4096L, false))
                    entries.add(ArchiveEntryInfo("kernel_ramdisk_payload.bin", (raf.length() - 4096L).coerceAtLeast(0L), false))
                }
                header.size >= 4 && header[0] == 0x3A.toByte() && header[1] == 0xFF.toByte() -> {
                    entries.add(ArchiveEntryInfo("sparse_image.raw (Android Sparse IMG)", raf.length(), false))
                }
                else -> {
                    entries.add(ArchiveEntryInfo("raw_image_dump.bin (Sector Image)", raf.length(), false))
                }
            }
        }
        return entries
    }

    private fun extractDiskImage(file: File, destDir: File): Int {
        val out = File(destDir, "${file.nameWithoutExtension}_extracted.bin")
        file.inputStream().use { input ->
            out.outputStream().use { output -> input.copyTo(output) }
        }
        return 1
    }

    private fun inspectBinImage(file: File): List<ArchiveEntryInfo> {
        val isRawCd = file.length() % 2352L == 0L && file.length() > 0L
        return if (isRawCd) {
            val sectors = file.length() / 2352L
            listOf(
                ArchiveEntryInfo("${file.nameWithoutExtension}.iso (Converted ISO9660 · $sectors sectors)", sectors * 2048L, false)
            )
        } else {
            listOf(ArchiveEntryInfo("${file.nameWithoutExtension}_payload.raw", file.length(), false))
        }
    }

    private fun extractBinImage(file: File, destDir: File): Int {
        val isRawCd = file.length() % 2352L == 0L && file.length() > 0L
        return if (isRawCd) {
            val isoOut = File(destDir, "${file.nameWithoutExtension}.iso")
            val sectorBuf = ByteArray(2352)
            file.inputStream().use { input ->
                isoOut.outputStream().use { output ->
                    while (true) {
                        val read = input.read(sectorBuf)
                        if (read < 2352) break
                        // Extract 2048-byte Mode1/Mode2 user data payload from 2352-byte raw CD sector
                        output.write(sectorBuf, 16, 2048)
                    }
                }
            }
            1
        } else {
            val rawOut = File(destDir, "${file.nameWithoutExtension}_payload.raw")
            file.inputStream().use { input ->
                rawOut.outputStream().use { output -> input.copyTo(output) }
            }
            1
        }
    }
}

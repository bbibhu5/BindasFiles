package com.bindasb.cloudglass.data.office

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.File
import java.io.FileOutputStream
import java.io.StringReader
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

data class WordDocumentModel(
    val paragraphs: List<String>,
    val isLegacyFormat: Boolean = false
)

data class SheetData(
    val name: String,
    val rows: List<List<String>>
)

data class ExcelWorkbookModel(
    val sheets: List<SheetData>,
    val isLegacyFormat: Boolean = false
)

data class SlideItem(
    val index: Int,
    val title: String,
    val bodyLines: List<String>
)

data class PowerPointModel(
    val slides: List<SlideItem>,
    val isLegacyFormat: Boolean = false
)

object OfficeEngine {

    suspend fun readWord(file: File): Result<WordDocumentModel> = withContext(Dispatchers.IO) {
        runCatching {
            val ext = file.extension.lowercase(Locale.ROOT)
            if (ext == "docx") {
                ZipFile(file).use { zf ->
                    val entry = zf.getEntry("word/document.xml") ?: error("Invalid DOCX file")
                    val xml = zf.getInputStream(entry).bufferedReader().use { it.readText() }
                    WordDocumentModel(parseDocxParagraphs(xml), isLegacyFormat = false)
                }
            } else {
                // Legacy .doc binary text stream extraction
                val extracted = extractReadableStringsFromBinary(file)
                WordDocumentModel(extracted.ifEmpty { listOf("Legacy DOC file loaded. Edit and save as DOCX.") }, isLegacyFormat = true)
            }
        }
    }

    suspend fun saveWord(file: File, paragraphs: List<String>): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val outFile = if (file.extension.lowercase(Locale.ROOT) == "doc") {
                File(file.parentFile, "${file.nameWithoutExtension}.docx")
            } else file

            val docXml = buildDocxXml(paragraphs)
            if (outFile.exists() && outFile.extension.equals("docx", true)) {
                rewriteZipReplacing(outFile, mapOf("word/document.xml" to docXml.toByteArray(Charsets.UTF_8)))
            } else {
                writeMinimalDocx(outFile, docXml)
            }
            outFile
        }
    }

    suspend fun readExcel(file: File): Result<ExcelWorkbookModel> = withContext(Dispatchers.IO) {
        runCatching {
            val ext = file.extension.lowercase(Locale.ROOT)
            if (ext == "csv") {
                val rows = file.readLines().map { line -> line.split(",") }
                return@runCatching ExcelWorkbookModel(listOf(SheetData("Sheet1", rows)))
            }
            if (ext != "xlsx") {
                val lines = extractReadableStringsFromBinary(file).map { listOf(it) }
                return@runCatching ExcelWorkbookModel(listOf(SheetData("LegacySheet", lines)), isLegacyFormat = true)
            }

            ZipFile(file).use { zf ->
                val sharedStrings = zf.getEntry("xl/sharedStrings.xml")?.let { e ->
                    parseSharedStrings(zf.getInputStream(e).bufferedReader().use { it.readText() })
                }.orEmpty()

                val sheetEntries = zf.entries().asSequence()
                    .filter { it.name.startsWith("xl/worksheets/sheet") && it.name.endsWith(".xml") }
                    .sortedBy { it.name }
                    .toList()

                val sheets = sheetEntries.mapIndexed { idx, entry ->
                    val xml = zf.getInputStream(entry).bufferedReader().use { it.readText() }
                    SheetData("Sheet ${idx + 1}", parseWorksheet(xml, sharedStrings))
                }
                ExcelWorkbookModel(sheets.ifEmpty { listOf(SheetData("Sheet 1", listOf(listOf("")))) })
            }
        }
    }

    suspend fun saveExcel(file: File, sheets: List<SheetData>): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val ext = file.extension.lowercase(Locale.ROOT)
            if (ext == "csv") {
                val csv = sheets.firstOrNull()?.rows.orEmpty().joinToString("\n") { it.joinToString(",") }
                file.writeText(csv)
                return@runCatching file
            }
            val outFile = if (ext == "xls") File(file.parentFile, "${file.nameWithoutExtension}.xlsx") else file
            writeMinimalXlsx(outFile, sheets)
            outFile
        }
    }

    suspend fun readPowerPoint(file: File): Result<PowerPointModel> = withContext(Dispatchers.IO) {
        runCatching {
            if (!file.extension.equals("pptx", true)) {
                val lines = extractReadableStringsFromBinary(file)
                return@runCatching PowerPointModel(
                    listOf(SlideItem(1, file.nameWithoutExtension, lines)),
                    isLegacyFormat = true
                )
            }
            ZipFile(file).use { zf ->
                val slideEntries = zf.entries().asSequence()
                    .filter { it.name.matches(Regex("ppt/slides/slide\\d+\\.xml")) }
                    .sortedBy { Regex("\\d+").find(it.name)?.value?.toIntOrNull() ?: 0 }
                    .toList()

                val slides = slideEntries.mapIndexed { idx, entry ->
                    val xml = zf.getInputStream(entry).bufferedReader().use { it.readText() }
                    val texts = parseSlideTexts(xml)
                    SlideItem(
                        index = idx + 1,
                        title = texts.firstOrNull() ?: "Slide ${idx + 1}",
                        bodyLines = if (texts.size > 1) texts.drop(1) else emptyList()
                    )
                }
                PowerPointModel(slides.ifEmpty { listOf(SlideItem(1, "New Slide", listOf("Tap to edit content"))) })
            }
        }
    }

    suspend fun savePowerPoint(file: File, slides: List<SlideItem>): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val outFile = if (file.extension.equals("ppt", true)) {
                File(file.parentFile, "${file.nameWithoutExtension}.pptx")
            } else file
            writeMinimalPptx(outFile, slides)
            outFile
        }
    }

    fun evaluateCellFormula(raw: String, rows: List<List<String>>): String {
        if (!raw.startsWith("=")) return raw
        val expr = raw.drop(1).trim().uppercase(Locale.ROOT)
        return try {
            when {
                expr.startsWith("SUM(") && expr.endsWith(")") -> {
                    val vals = resolveRangeValues(expr.substring(4, expr.length - 1), rows)
                    formatNum(vals.sum())
                }
                expr.startsWith("AVG(") && expr.endsWith(")") -> {
                    val vals = resolveRangeValues(expr.substring(4, expr.length - 1), rows)
                    formatNum(if (vals.isEmpty()) 0.0 else vals.average())
                }
                expr.startsWith("MIN(") && expr.endsWith(")") -> {
                    val vals = resolveRangeValues(expr.substring(4, expr.length - 1), rows)
                    formatNum(vals.minOrNull() ?: 0.0)
                }
                expr.startsWith("MAX(") && expr.endsWith(")") -> {
                    val vals = resolveRangeValues(expr.substring(4, expr.length - 1), rows)
                    formatNum(vals.maxOrNull() ?: 0.0)
                }
                else -> raw
            }
        } catch (_: Exception) {
            raw
        }
    }

    private fun resolveRangeValues(range: String, rows: List<List<String>>): List<Double> {
        val parts = range.split(":")
        if (parts.size != 2) return emptyList()
        val (c1, r1) = parseCellRef(parts[0]) ?: return emptyList()
        val (c2, r2) = parseCellRef(parts[1]) ?: return emptyList()
        val nums = mutableListOf<Double>()
        for (r in minOf(r1, r2)..maxOf(r1, r2)) {
            val row = rows.getOrNull(r) ?: continue
            for (c in minOf(c1, c2)..maxOf(c1, c2)) {
                row.getOrNull(c)?.toDoubleOrNull()?.let { nums.add(it) }
            }
        }
        return nums
    }

    private fun parseCellRef(ref: String): Pair<Int, Int>? {
        val m = Regex("^([A-Z]+)(\\d+)$").matchEntire(ref.trim()) ?: return null
        val colStr = m.groupValues[1]
        val rowNum = m.groupValues[2].toInt() - 1
        var col = 0
        colStr.forEach { ch -> col = col * 26 + (ch - 'A' + 1) }
        return Pair(col - 1, rowNum)
    }

    private fun formatNum(v: Double): String =
        if (v == v.toLong().toDouble()) v.toLong().toString() else String.format(Locale.US, "%.2f", v)

    private fun parseDocxParagraphs(xml: String): List<String> {
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(StringReader(xml))
        val paragraphs = mutableListOf<String>()
        val current = StringBuilder()
        var inText = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    if (parser.name == "t" || parser.name.endsWith(":t")) inText = true
                }
                XmlPullParser.TEXT -> if (inText) current.append(parser.text)
                XmlPullParser.END_TAG -> {
                    if (parser.name == "t" || parser.name.endsWith(":t")) inText = false
                    if (parser.name == "p" || parser.name.endsWith(":p")) {
                        paragraphs.add(current.toString())
                        current.clear()
                    }
                }
            }
            event = parser.next()
        }
        return paragraphs.ifEmpty { listOf("") }
    }

    private fun parseSharedStrings(xml: String): List<String> {
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(StringReader(xml))
        val strings = mutableListOf<String>()
        val buf = StringBuilder()
        var inT = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> if (parser.name == "t") inT = true
                XmlPullParser.TEXT -> if (inT) buf.append(parser.text)
                XmlPullParser.END_TAG -> {
                    if (parser.name == "t") inT = false
                    if (parser.name == "si") {
                        strings.add(buf.toString())
                        buf.clear()
                    }
                }
            }
            event = parser.next()
        }
        return strings
    }

    private fun parseWorksheet(xml: String, sharedStrings: List<String>): List<List<String>> {
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(StringReader(xml))
        val rows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        var cellType = ""
        var inVal = false
        val valBuf = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "row" -> currentRow = mutableListOf()
                        "c" -> cellType = parser.getAttributeValue(null, "t").orEmpty()
                        "v", "t" -> {
                            inVal = true
                            valBuf.clear()
                        }
                    }
                }
                XmlPullParser.TEXT -> if (inVal) valBuf.append(parser.text)
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "v", "t" -> {
                            if (inVal) {
                                val raw = valBuf.toString()
                                val resolved = if (cellType == "s") {
                                    sharedStrings.getOrNull(raw.toIntOrNull() ?: -1) ?: raw
                                } else raw
                                currentRow.add(resolved)
                                inVal = false
                            }
                        }
                        "row" -> if (currentRow.isNotEmpty()) rows.add(currentRow)
                    }
                }
            }
            event = parser.next()
        }
        return rows.ifEmpty { listOf(listOf("", "", "")) }
    }

    private fun parseSlideTexts(xml: String): List<String> {
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(StringReader(xml))
        val lines = mutableListOf<String>()
        val buf = StringBuilder()
        var inText = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> if (parser.name == "t" || parser.name.endsWith(":t")) inText = true
                XmlPullParser.TEXT -> if (inText) buf.append(parser.text)
                XmlPullParser.END_TAG -> {
                    if (parser.name == "t" || parser.name.endsWith(":t")) inText = false
                    if (parser.name == "p" || parser.name.endsWith(":p")) {
                        val s = buf.toString().trim()
                        if (s.isNotEmpty()) lines.add(s)
                        buf.clear()
                    }
                }
            }
            event = parser.next()
        }
        return lines
    }

    private fun extractReadableStringsFromBinary(file: File): List<String> {
        val bytes = file.readBytes().take(512 * 1024).toByteArray()
        val text = String(bytes, Charsets.ISO_8859_1)
        return Regex("[\\x20-\\x7E]{6,}")
            .findAll(text)
            .map { it.value.trim() }
            .filter { it.any { ch -> ch.isLetter() } }
            .distinct()
            .take(120)
            .toList()
    }

    private fun escapeXml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    private fun buildDocxXml(paragraphs: List<String>): String {
        val body = paragraphs.joinToString("") { p ->
            "<w:p><w:r><w:t xml:space=\"preserve\">${escapeXml(p)}</w:t></w:r></w:p>"
        }
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">" +
            "<w:body>$body</w:body></w:document>"
    }

    private fun rewriteZipReplacing(target: File, replacements: Map<String, ByteArray>) {
        val temp = File(target.parentFile, "${target.name}.tmp")
        ZipFile(target).use { zf ->
            ZipOutputStream(FileOutputStream(temp)).use { zos ->
                zf.entries().asSequence().forEach { entry ->
                    zos.putNextEntry(ZipEntry(entry.name))
                    val rep = replacements[entry.name]
                    if (rep != null) zos.write(rep)
                    else zf.getInputStream(entry).use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
        }
        target.delete()
        temp.renameTo(target)
    }

    private fun writeMinimalDocx(outFile: File, docXml: String) {
        ZipOutputStream(FileOutputStream(outFile)).use { zos ->
            putZipText(zos, "[Content_Types].xml",
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
                "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
                "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
                "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
                "<Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>" +
                "</Types>")
            putZipText(zos, "_rels/.rels",
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
                "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
                "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/>" +
                "</Relationships>")
            putZipText(zos, "word/document.xml", docXml)
        }
    }

    private fun writeMinimalXlsx(outFile: File, sheets: List<SheetData>) {
        val activeSheet = sheets.firstOrNull() ?: SheetData("Sheet1", emptyList())
        val rowsXml = activeSheet.rows.mapIndexed { rIdx, row ->
            val cells = row.mapIndexed { cIdx, cell ->
                val colLetter = ('A' + (cIdx % 26))
                val ref = "$colLetter${rIdx + 1}"
                val num = cell.toDoubleOrNull()
                if (num != null) "<c r=\"$ref\"><v>$cell</v></c>"
                else "<c r=\"$ref\" t=\"inlineStr\"><is><t>${escapeXml(cell)}</t></is></c>"
            }.joinToString("")
            "<row r=\"${rIdx + 1}\">$cells</row>"
        }.joinToString("")

        ZipOutputStream(FileOutputStream(outFile)).use { zos ->
            putZipText(zos, "[Content_Types].xml",
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
                "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
                "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
                "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
                "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>" +
                "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>" +
                "</Types>")
            putZipText(zos, "_rels/.rels",
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
                "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
                "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>" +
                "</Relationships>")
            putZipText(zos, "xl/workbook.xml",
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
                "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">" +
                "<sheets><sheet name=\"${escapeXml(activeSheet.name)}\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>")
            putZipText(zos, "xl/_rels/workbook.xml.rels",
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
                "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
                "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>" +
                "</Relationships>")
            putZipText(zos, "xl/worksheets/sheet1.xml",
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
                "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>$rowsXml</sheetData></worksheet>")
        }
    }

    private fun writeMinimalPptx(outFile: File, slides: List<SlideItem>) {
        ZipOutputStream(FileOutputStream(outFile)).use { zos ->
            val slideOverrides = slides.mapIndexed { i, _ ->
                "<Override PartName=\"/ppt/slides/slide${i + 1}.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slide+xml\"/>"
            }.joinToString("")
            val sldIds = slides.mapIndexed { i, _ ->
                "<p:sldId id=\"${256 + i}\" r:id=\"rId${i + 1}\"/>"
            }.joinToString("")
            val rels = slides.mapIndexed { i, _ ->
                "<Relationship Id=\"rId${i + 1}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide\" Target=\"slides/slide${i + 1}.xml\"/>"
            }.joinToString("")

            putZipText(zos, "[Content_Types].xml",
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
                "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
                "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
                "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
                "<Override PartName=\"/ppt/presentation.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml\"/>" +
                "$slideOverrides</Types>")
            putZipText(zos, "_rels/.rels",
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
                "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
                "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"ppt/presentation.xml\"/>" +
                "</Relationships>")
            putZipText(zos, "ppt/presentation.xml",
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
                "<p:presentation xmlns:p=\"http://schemas.openxmlformats.org/presentationml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">" +
                "<p:sldIdLst>$sldIds</p:sldIdLst></p:presentation>")
            putZipText(zos, "ppt/_rels/presentation.xml.rels",
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
                "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">$rels</Relationships>")

            slides.forEachIndexed { i, slide ->
                val allLines = listOf(slide.title) + slide.bodyLines
                val paras = allLines.joinToString("") { line ->
                    "<a:p><a:r><a:t>${escapeXml(line)}</a:t></a:r></a:p>"
                }
                val slideXml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
                    "<p:sld xmlns:p=\"http://schemas.openxmlformats.org/presentationml/2006/main\" xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\">" +
                    "<p:cSld><p:spTree><p:sp><p:txBody><a:bodyPr/>$paras</p:txBody></p:sp></p:spTree></p:cSld></p:sld>"
                putZipText(zos, "ppt/slides/slide${i + 1}.xml", slideXml)
            }
        }
    }

    private fun putZipText(zos: ZipOutputStream, name: String, content: String) {
        zos.putNextEntry(ZipEntry(name))
        zos.write(content.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
    }
}

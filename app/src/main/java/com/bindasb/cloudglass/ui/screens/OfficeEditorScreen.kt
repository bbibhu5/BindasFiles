package com.bindasb.cloudglass.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bindasb.cloudglass.data.office.OfficeEngine
import com.bindasb.cloudglass.data.office.SheetData
import com.bindasb.cloudglass.data.office.SlideItem
import com.bindasb.cloudglass.model.FileItem
import com.bindasb.cloudglass.model.FileKind
import com.bindasb.cloudglass.ui.theme.ExpressiveCyan
import com.bindasb.cloudglass.ui.theme.ExpressiveEmerald
import com.bindasb.cloudglass.ui.theme.ExpressivePink
import com.bindasb.cloudglass.ui.theme.LiquidGlassCard
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun OfficeEditorScreen(
    filePath: String,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val file = remember(filePath) { File(filePath) }
    val kind = remember(filePath) { FileItem.detectKind(file.name) }
    val scope = rememberCoroutineScope()

    var loading by remember { mutableStateOf(true) }
    var wordText by remember { mutableStateOf("") }
    var sheetRows by remember { mutableStateOf<List<List<String>>>(emptyList()) }
    var slides by remember { mutableStateOf<List<SlideItem>>(emptyList()) }

    LaunchedEffect(filePath) {
        loading = true
        when (kind) {
            FileKind.WORD -> OfficeEngine.readWord(file)
                .onSuccess { wordText = it.paragraphs.joinToString("\n\n") }
                .onFailure { onShowMessage("Word error: ${it.message}") }
            FileKind.EXCEL -> OfficeEngine.readExcel(file)
                .onSuccess { sheetRows = it.sheets.firstOrNull()?.rows ?: listOf(listOf("", "", "")) }
                .onFailure { onShowMessage("Excel error: ${it.message}") }
            FileKind.POWERPOINT -> OfficeEngine.readPowerPoint(file)
                .onSuccess { slides = it.slides }
                .onFailure { onShowMessage("PPT error: ${it.message}") }
            else -> Unit
        }
        loading = false
    }

    Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(file.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val sub = when (kind) {
                        FileKind.WORD -> "${wordText.split(Regex("\\s+")).count { it.isNotBlank() }} words · Native DOC/DOCX"
                        FileKind.EXCEL -> "${sheetRows.size} rows · Native XLS/XLSX"
                        FileKind.POWERPOINT -> "${slides.size} slides · Native PPT/PPTX"
                        else -> "Document Editor"
                    }
                    Text(sub, style = MaterialTheme.typography.labelSmall, color = ExpressiveEmerald)
                }
                IconButton(onClick = {
                    scope.launch {
                        val result = when (kind) {
                            FileKind.WORD -> OfficeEngine.saveWord(file, wordText.split("\n"))
                            FileKind.EXCEL -> OfficeEngine.saveExcel(file, listOf(SheetData("Sheet1", sheetRows)))
                            FileKind.POWERPOINT -> OfficeEngine.savePowerPoint(file, slides)
                            else -> Result.failure(IllegalStateException("Unsupported"))
                        }
                        result.onSuccess { saved -> onShowMessage("Saved ${saved.name}") }
                            .onFailure { onShowMessage("Save failed: ${it.message}") }
                    }
                }) {
                    Icon(Icons.Rounded.Save, contentDescription = "Save", tint = ExpressiveCyan)
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        if (loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = ExpressiveCyan)
            }
        } else {
            when (kind) {
                FileKind.WORD -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { wordText += "\n• " }) { Text("+ Bullet") }
                        TextButton(onClick = { wordText += "\n\nSECTION TITLE\n" }) { Text("+ Heading") }
                    }
                    LiquidGlassCard(modifier = Modifier.fillMaxSize()) {
                        OutlinedTextField(
                            value = wordText,
                            onValueChange = { wordText = it },
                            label = { Text("Document Content") },
                            modifier = Modifier.fillMaxSize().padding(12.dp)
                        )
                    }
                }

                FileKind.EXCEL -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(onClick = {
                                val cols = sheetRows.maxOfOrNull { it.size } ?: 3
                                sheetRows = sheetRows + listOf(List(cols) { "" })
                            }) { Icon(Icons.Rounded.Add, null); Text("Row") }
                            TextButton(onClick = {
                                sheetRows = sheetRows.map { it + "" }
                            }) { Icon(Icons.Rounded.Add, null); Text("Column") }
                            Text(
                                "=SUM / =AVG / =MIN / =MAX",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.align(Alignment.CenterVertically)
                            )
                        }
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 40.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            itemsIndexed(sheetRows) { rIdx, row ->
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    row.forEachIndexed { cIdx, cellVal ->
                                        val evaluated = OfficeEngine.evaluateCellFormula(cellVal, sheetRows)
                                        OutlinedTextField(
                                            value = cellVal,
                                            onValueChange = { newVal ->
                                                sheetRows = sheetRows.mapIndexed { ri, r ->
                                                    if (ri != rIdx) r else r.mapIndexed { ci, c -> if (ci == cIdx) newVal else c }
                                                }
                                            },
                                            label = { Text("${'A' + (cIdx % 26)}${rIdx + 1}" + if (cellVal.startsWith("=")) " = $evaluated" else "") },
                                            singleLine = true,
                                            modifier = Modifier.width(136.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                FileKind.POWERPOINT -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        TextButton(onClick = {
                            slides = slides + SlideItem(slides.size + 1, "Slide ${slides.size + 1}", listOf("Key point"))
                        }) {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                            Text("Add Slide")
                        }
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 40.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            itemsIndexed(slides) { idx, slide ->
                                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("Slide ${idx + 1}", style = MaterialTheme.typography.labelLarge, color = ExpressiveCyan)
                                            if (slides.size > 1) {
                                                IconButton(onClick = { slides = slides.filterIndexed { i, _ -> i != idx } }) {
                                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete slide", tint = ExpressivePink)
                                                }
                                            }
                                        }
                                        OutlinedTextField(
                                            value = slide.title,
                                            onValueChange = { newTitle ->
                                                slides = slides.mapIndexed { i, s -> if (i == idx) s.copy(title = newTitle) else s }
                                            },
                                            label = { Text("Slide Title") },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        OutlinedTextField(
                                            value = slide.bodyLines.joinToString("\n"),
                                            onValueChange = { newBody ->
                                                slides = slides.mapIndexed { i, s -> if (i == idx) s.copy(bodyLines = newBody.split("\n")) else s }
                                            },
                                            label = { Text("Slide Bullets / Notes") },
                                            modifier = Modifier.fillMaxWidth(),
                                            minLines = 3
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                else -> Unit
            }
        }
    }
}

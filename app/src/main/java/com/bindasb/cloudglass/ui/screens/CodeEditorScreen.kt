package com.bindasb.cloudglass.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.TextDecrease
import androidx.compose.material.icons.rounded.TextIncrease
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bindasb.cloudglass.ui.theme.ExpressiveAmber
import com.bindasb.cloudglass.ui.theme.ExpressiveCyan
import com.bindasb.cloudglass.ui.theme.ExpressiveEmerald
import com.bindasb.cloudglass.ui.theme.ExpressivePink
import com.bindasb.cloudglass.ui.theme.LiquidGlassCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private class CodeSyntaxTransformation : VisualTransformation {
    private val keywordRegex = Regex(
        "\\b(fun|val|var|class|object|interface|if|else|when|for|while|return|import|package|public|private|def|const|let|function|async|await|try|catch|true|false|null)\\b"
    )
    private val stringRegex = Regex("\"([^\"\\\\]|\\\\.)*\"|'([^'\\\\]|\\\\.)*'")
    private val commentRegex = Regex("//.*|/\\*[\\s\\S]*?\\*/|#.*")

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val highlighted = buildAnnotatedString {
            append(raw)
            keywordRegex.findAll(raw).forEach {
                addStyle(SpanStyle(color = ExpressivePink), it.range.first, it.range.last + 1)
            }
            stringRegex.findAll(raw).forEach {
                addStyle(SpanStyle(color = ExpressiveEmerald), it.range.first, it.range.last + 1)
            }
            commentRegex.findAll(raw).forEach {
                addStyle(SpanStyle(color = Color(0xFF64748B)), it.range.first, it.range.last + 1)
            }
        }
        return TransformedText(highlighted, OffsetMapping.Identity)
    }
}

@Composable
fun CodeEditorScreen(
    filePath: String,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val file = remember(filePath) { File(filePath) }
    val scope = rememberCoroutineScope()
    var content by remember { mutableStateOf("") }
    var undoStack by remember { mutableStateOf<List<String>>(emptyList()) }
    var redoStack by remember { mutableStateOf<List<String>>(emptyList()) }
    var isDirty by remember { mutableStateOf(false) }
    var fontSizeSp by remember { mutableFloatStateOf(14f) }
    var showFindReplace by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    val syntax = remember { CodeSyntaxTransformation() }

    LaunchedEffect(filePath) {
        content = withContext(Dispatchers.IO) {
            runCatching { if (file.length() > 1_500_000L) "// File is too large for text editor (${file.length() / 1024} KB)" else file.readText() }.getOrElse { "// Unable to read file: ${it.message}" }
        }
        isDirty = false
    }

    fun updateText(next: String) {
        if (next != content) {
            undoStack = (undoStack + content).takeLast(30)
            redoStack = emptyList()
            content = next
            isDirty = true
        }
    }

    val lineCount = remember(content) { content.count { it == '\n' } + 1 }

    Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isDirty) "${file.name} •" else file.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text("$lineCount lines · ${file.extension.uppercase().ifBlank { "TXT" }}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(
                    enabled = undoStack.isNotEmpty(),
                    onClick = {
                        val prev = undoStack.lastOrNull() ?: return@IconButton
                        redoStack = redoStack + content
                        undoStack = undoStack.dropLast(1)
                        content = prev
                    }
                ) { Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo") }
                IconButton(
                    enabled = redoStack.isNotEmpty(),
                    onClick = {
                        val next = redoStack.lastOrNull() ?: return@IconButton
                        undoStack = undoStack + content
                        redoStack = redoStack.dropLast(1)
                        content = next
                    }
                ) { Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Redo") }
                IconButton(onClick = { showFindReplace = !showFindReplace }) {
                    Icon(Icons.Rounded.FindReplace, contentDescription = "Find & Replace")
                }
                IconButton(onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) { runCatching { file.writeText(content) } }
                            .onSuccess { isDirty = false; onShowMessage("Saved ${file.name}") }
                            .onFailure { onShowMessage("Save failed: ${it.message}") }
                    }
                }) {
                    Icon(Icons.Rounded.Save, contentDescription = "Save", tint = ExpressiveCyan)
                }
            }
        }

        AnimatedVisibility(visible = showFindReplace) {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = findQuery, onValueChange = { findQuery = it }, label = { Text("Find") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = replaceQuery, onValueChange = { replaceQuery = it }, label = { Text("Replace") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                        TextButton(onClick = { fontSizeSp = (fontSizeSp - 1f).coerceAtLeast(10f) }) { Icon(Icons.Rounded.TextDecrease, null) }
                        TextButton(onClick = { fontSizeSp = (fontSizeSp + 1f).coerceAtMost(24f) }) { Icon(Icons.Rounded.TextIncrease, null) }
                        TextButton(onClick = {
                            if (findQuery.isNotEmpty()) {
                                updateText(content.replace(findQuery, replaceQuery))
                                onShowMessage("Replaced occurrences of '$findQuery'")
                            }
                        }) { Text("Replace All") }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        LiquidGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                listOf("{", "}", "(", ")", "[", "]", "=", ";", "\"", "<", ">", "    ").forEach { sym ->
                    TextButton(onClick = { updateText(content + sym) }) {
                        Text(if (sym == "    ") "TAB" else sym, fontFamily = FontFamily.Monospace, color = ExpressiveAmber)
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        LiquidGlassCard(modifier = Modifier.fillMaxWidth().weight(1f)) {
            Row(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    for (i in 1..lineCount) {
                        Text(
                            text = i.toString(),
                            style = TextStyle(
                                fontFamily = FontFamily.Monospace,
                                fontSize = fontSizeSp.sp,
                                lineHeight = (fontSizeSp * 1.45f).sp,
                                color = Color(0xFF64748B)
                            )
                        )
                    }
                }
                BasicTextField(
                    value = content,
                    onValueChange = { updateText(it) },
                    textStyle = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = fontSizeSp.sp,
                        lineHeight = (fontSizeSp * 1.45f).sp,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(ExpressiveCyan),
                    visualTransformation = syntax,
                    modifier = Modifier.weight(1f).padding(start = 10.dp, top = 4.dp)
                )
            }
        }
    }
}

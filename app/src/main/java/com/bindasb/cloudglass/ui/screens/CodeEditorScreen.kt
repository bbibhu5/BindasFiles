package com.bindasb.cloudglass.ui.screens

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
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.TextDecrease
import androidx.compose.material.icons.rounded.TextIncrease
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
    var fontSizeSp by remember { mutableFloatStateOf(14f) }
    val syntax = remember { CodeSyntaxTransformation() }

    LaunchedEffect(filePath) {
        content = withContext(Dispatchers.IO) {
            runCatching { file.readText() }.getOrElse { "// Unable to read file: ${it.message}" }
        }
    }

    val lineCount = remember(content) { content.count { it == '\n' } + 1 }

    Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
        LiquidGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(file.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("$lineCount lines · UTF-8", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { fontSizeSp = (fontSizeSp - 1f).coerceAtLeast(10f) }) {
                    Icon(Icons.Rounded.TextDecrease, contentDescription = "Smaller")
                }
                IconButton(onClick = { fontSizeSp = (fontSizeSp + 1f).coerceAtMost(24f) }) {
                    Icon(Icons.Rounded.TextIncrease, contentDescription = "Larger")
                }
                IconButton(onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) { runCatching { file.writeText(content) } }
                            .onSuccess { onShowMessage("Saved ${file.name}") }
                            .onFailure { onShowMessage("Save failed: ${it.message}") }
                    }
                }) {
                    Icon(Icons.Rounded.Save, contentDescription = "Save", tint = ExpressiveCyan)
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Quick Coding Symbols Toolbar
        LiquidGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                listOf("{", "}", "(", ")", "[", "]", "=", ";", "\"", "<", ">", "    ").forEach { sym ->
                    TextButton(onClick = { content += sym }) {
                        Text(if (sym == "    ") "TAB" else sym, fontFamily = FontFamily.Monospace, color = ExpressiveAmber)
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        LiquidGlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(24.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp)
            ) {
                // Line numbers gutter
                Column(
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.18f), RoundedCornerShape(10.dp))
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
                    onValueChange = { content = it },
                    textStyle = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = fontSizeSp.sp,
                        lineHeight = (fontSizeSp * 1.45f).sp,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(ExpressiveCyan),
                    visualTransformation = syntax,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 10.dp, top = 4.dp)
                )
            }
        }
    }
}

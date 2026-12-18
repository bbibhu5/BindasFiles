package com.bindasb.cloudglass.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.bindasb.cloudglass.data.archive.ArchiveEngine
import com.bindasb.cloudglass.data.archive.ArchiveEntryInfo
import com.bindasb.cloudglass.model.FileItem
import com.bindasb.cloudglass.ui.theme.ExpressiveAmber
import com.bindasb.cloudglass.ui.theme.ExpressiveCyan
import com.bindasb.cloudglass.ui.theme.LiquidGlassCard
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun ArchiveViewerScreen(
    filePath: String,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val file = remember(filePath) { File(filePath) }
    val scope = rememberCoroutineScope()
    var entries by remember { mutableStateOf<List<ArchiveEntryInfo>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var extracting by remember { mutableStateOf(false) }

    LaunchedEffect(filePath) {
        loading = true
        ArchiveEngine.listEntries(file)
            .onSuccess { entries = it }
            .onFailure { onShowMessage("Archive error: ${it.message}") }
        loading = false
    }

    Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
        LiquidGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(file.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${entries.size} entry(ies) · ZIP/RAR/TGZ/7Z/BIN/IMG", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button(
                    enabled = !extracting,
                    onClick = {
                        scope.launch {
                            extracting = true
                            val outDir = File(file.parentFile, "${file.nameWithoutExtension}_extracted")
                            ArchiveEngine.extractAll(file, outDir)
                                .onSuccess { count -> onShowMessage("Extracted $count file(s) to ${outDir.name}") }
                                .onFailure { onShowMessage("Extract failed: ${it.message}") }
                            extracting = false
                        }
                    }
                ) {
                    Icon(Icons.Rounded.Unarchive, contentDescription = null)
                    Text(if (extracting) " Extracting..." else " Extract All")
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        if (loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = ExpressiveCyan)
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(entries) { entry ->
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = if (entry.isDirectory) Icons.Rounded.Folder else Icons.Rounded.InsertDriveFile,
                                contentDescription = null,
                                tint = if (entry.isDirectory) ExpressiveAmber else ExpressiveCyan
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(
                                    if (entry.isDirectory) "Directory" else FileItem.formatBytes(entry.size),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

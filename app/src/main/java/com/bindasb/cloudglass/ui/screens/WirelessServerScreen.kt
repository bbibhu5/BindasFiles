package com.bindasb.cloudglass.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.bindasb.cloudglass.data.WirelessFileServer
import com.bindasb.cloudglass.ui.theme.ExpressiveCyan
import com.bindasb.cloudglass.ui.theme.ExpressiveEmerald
import com.bindasb.cloudglass.ui.theme.ExpressivePink
import com.bindasb.cloudglass.ui.theme.LiquidGlassCard

@Composable
fun WirelessServerScreen(
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var running by remember { mutableStateOf(WirelessFileServer.isRunning) }
    var ip by remember { mutableStateOf(WirelessFileServer.getLocalIpAddress()) }
    var logs by remember { mutableStateOf(WirelessFileServer.recentLogs) }

    DisposableEffect(Unit) {
        WirelessFileServer.setLogListener { updated -> logs = updated }
        onDispose { WirelessFileServer.setLogListener(null) }
    }

    val serverUrl = "http://$ip:${WirelessFileServer.DEFAULT_PORT}"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Wi-Fi File Server", style = MaterialTheme.typography.titleLarge)
                    Text("Transfer files wirelessly from any browser", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        LiquidGlassCard(
            modifier = Modifier.fillMaxWidth(),
            tint = if (running) ExpressiveEmerald else ExpressiveCyan
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(
                        Icons.Rounded.Wifi,
                        contentDescription = null,
                        tint = if (running) ExpressiveEmerald else ExpressiveCyan,
                        modifier = Modifier.size(30.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(if (running) "Server Running" else "Server Stopped", style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (running) serverUrl else "Connect to Wi-Fi and start to browse & upload files",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (running) ExpressiveEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            if (running) {
                                WirelessFileServer.stop()
                                running = false
                            } else {
                                ip = WirelessFileServer.getLocalIpAddress()
                                WirelessFileServer.start(scope)
                                running = true
                                onShowMessage("Wi-Fi Server active at $serverUrl")
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(if (running) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(if (running) " Stop Server" else " Start Server")
                    }
                    if (running) {
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(serverUrl))
                                onShowMessage("Copied $serverUrl")
                            }
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(" Copy URL")
                        }
                    }
                }
            }
        }

        Text("Transfer Activity", style = MaterialTheme.typography.titleMedium)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (logs.isEmpty()) {
                item {
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "Open $serverUrl on your PC, tablet, or another phone on the same Wi-Fi to browse, download, and upload files.",
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(logs) { line ->
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(line, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

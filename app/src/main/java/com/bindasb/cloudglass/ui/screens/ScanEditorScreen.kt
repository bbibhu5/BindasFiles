package com.bindasb.cloudglass.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Environment
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.bindasb.cloudglass.data.cloud.CloudManager
import com.bindasb.cloudglass.model.CloudProviderType
import com.bindasb.cloudglass.ui.theme.ExpressiveCyan
import com.bindasb.cloudglass.ui.theme.LiquidGlassCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

enum class ScanFilter(val label: String) {
    ORIGINAL("Original"),
    MAGIC("Magic Color"),
    BW("B&W Doc"),
    GRAYSCALE("Grayscale"),
    HIGH_CONTRAST("Vivid")
}

private fun processScanBitmap(src: Bitmap, filter: ScanFilter, rotationDeg: Float, cropInsetFraction: Float): Bitmap {
    // 1. Crop
    val insetX = (src.width * cropInsetFraction).toInt().coerceIn(0, src.width / 4)
    val insetY = (src.height * cropInsetFraction).toInt().coerceIn(0, src.height / 4)
    val cropped = Bitmap.createBitmap(
        src,
        insetX,
        insetY,
        (src.width - insetX * 2).coerceAtLeast(1),
        (src.height - insetY * 2).coerceAtLeast(1)
    )
    // 2. Rotate
    val rotated = if (rotationDeg % 360f != 0f) {
        val m = Matrix().apply { postRotate(rotationDeg) }
        Bitmap.createBitmap(cropped, 0, 0, cropped.width, cropped.height, m, true)
    } else cropped

    // 3. Filter
    val out = Bitmap.createBitmap(rotated.width, rotated.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val cm = ColorMatrix()
    when (filter) {
        ScanFilter.ORIGINAL -> Unit
        ScanFilter.GRAYSCALE -> cm.setSaturation(0f)
        ScanFilter.BW -> {
            cm.setSaturation(0f)
            val contrast = ColorMatrix(floatArrayOf(
                2.2f, 0f, 0f, 0f, -140f,
                0f, 2.2f, 0f, 0f, -140f,
                0f, 0f, 2.2f, 0f, -140f,
                0f, 0f, 0f, 1f, 0f
            ))
            cm.postConcat(contrast)
        }
        ScanFilter.MAGIC -> {
            val boost = ColorMatrix(floatArrayOf(
                1.35f, 0f, 0f, 0f, -20f,
                0f, 1.35f, 0f, 0f, -20f,
                0f, 0f, 1.35f, 0f, -20f,
                0f, 0f, 0f, 1f, 0f
            ))
            cm.postConcat(boost)
        }
        ScanFilter.HIGH_CONTRAST -> {
            cm.setSaturation(1.4f)
            val boost = ColorMatrix(floatArrayOf(
                1.5f, 0f, 0f, 0f, -40f,
                0f, 1.5f, 0f, 0f, -40f,
                0f, 0f, 1.5f, 0f, -40f,
                0f, 0f, 0f, 1f, 0f
            ))
            cm.postConcat(boost)
        }
    }
    paint.colorFilter = ColorMatrixColorFilter(cm)
    canvas.drawBitmap(rotated, 0f, 0f, paint)
    return out
}

@Composable
fun ScanEditorScreen(
    pageUris: List<Uri>,
    onBack: () -> Unit,
    onSavedPdf: (String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var rawBitmaps by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var currentPage by remember { mutableIntStateOf(0) }
    var selectedFilter by remember { mutableStateOf(ScanFilter.MAGIC) }
    var rotationDeg by remember { mutableFloatStateOf(0f) }
    var cropFraction by remember { mutableFloatStateOf(0f) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var fileName by remember { mutableStateOf("BindasScan_${System.currentTimeMillis()}.pdf") }
    var connectedClouds by remember { mutableStateOf<List<CloudProviderType>>(emptyList()) }

    LaunchedEffect(pageUris) {
        withContext(Dispatchers.IO) {
            rawBitmaps = pageUris.mapNotNull { uri ->
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                }.getOrNull()
            }
        }
        val active = mutableListOf<CloudProviderType>()
        CloudProviderType.entries.forEach { p ->
            if (CloudManager.getAccount(context, p).isConnected) active.add(p)
        }
        connectedClouds = active
    }

    val previewBitmap = remember(rawBitmaps, currentPage, selectedFilter, rotationDeg, cropFraction) {
        rawBitmaps.getOrNull(currentPage)?.let { bmp ->
            processScanBitmap(bmp, selectedFilter, rotationDeg, cropFraction)
        }
    }

    fun exportPdfTo(targetDir: File, alsoUploadCloud: CloudProviderType? = null) {
        scope.launch {
            withContext(Dispatchers.IO) {
                runCatching {
                    targetDir.mkdirs()
                    val cleanName = if (fileName.endsWith(".pdf", true)) fileName else "$fileName.pdf"
                    val outFile = File(targetDir, cleanName)
                    val pdf = PdfDocument()
                    rawBitmaps.forEachIndexed { idx, raw ->
                        val processed = processScanBitmap(raw, selectedFilter, rotationDeg, cropFraction)
                        val pageInfo = PdfDocument.PageInfo.Builder(processed.width, processed.height, idx + 1).create()
                        val page = pdf.startPage(pageInfo)
                        page.canvas.drawBitmap(processed, 0f, 0f, null)
                        pdf.finishPage(page)
                    }
                    FileOutputStream(outFile).use { pdf.writeTo(it) }
                    pdf.close()
                    outFile
                }
            }.onSuccess { outFile ->
                if (alsoUploadCloud != null) {
                    onShowMessage("Saved locally to ${outFile.name}. Opening ${alsoUploadCloud.displayName} for upload.")
                } else {
                    onShowMessage("Saved scan to ${outFile.parentFile?.name}/${outFile.name}")
                }
                onSavedPdf(outFile.absolutePath)
            }.onFailure {
                onShowMessage("Save failed: ${it.message}")
            }
        }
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
                    Text("Document Scan Studio", style = MaterialTheme.typography.titleMedium)
                    Text("Page ${currentPage + 1} of ${rawBitmaps.size.coerceAtLeast(1)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { rotationDeg = (rotationDeg + 90f) % 360f }) {
                    Icon(Icons.Rounded.RotateRight, contentDescription = "Rotate")
                }
                IconButton(onClick = { cropFraction = if (cropFraction >= 0.12f) 0f else cropFraction + 0.04f }) {
                    Icon(Icons.Rounded.Crop, contentDescription = "Crop Margin")
                }
                IconButton(onClick = { showSaveDialog = true }) {
                    Icon(Icons.Rounded.Save, contentDescription = "Save Scan", tint = ExpressiveCyan)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(24.dp))
                .background(Color.Black.copy(alpha = 0.35f)),
            contentAlignment = Alignment.Center
        ) {
            previewBitmap?.let { bmp ->
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Scanned Page",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(10.dp)
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // Filter Pills
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(ScanFilter.entries) { f ->
                val active = selectedFilter == f
                LiquidGlassCard(
                    shape = RoundedCornerShape(20.dp),
                    tint = if (active) MaterialTheme.colorScheme.primary else null,
                    onClick = { selectedFilter = f }
                ) {
                    Text(
                        text = f.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Where to save scan?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = fileName,
                        onValueChange = { fileName = it },
                        label = { Text("PDF File Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Local Folders", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    listOf(
                        "Documents / BindasScans" to File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "BindasScans"),
                        "Downloads" to Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                        "Documents" to Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
                    ).forEach { (label, dir) ->
                        LiquidGlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            onClick = { showSaveDialog = false; exportPdfTo(dir) }
                        ) {
                            Text(label, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyLarge)
                        }
                    }

                    if (connectedClouds.isNotEmpty()) {
                        Text("Connected Cloud Drives", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        connectedClouds.forEach { cloud ->
                            LiquidGlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                onClick = {
                                    showSaveDialog = false
                                    val localDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "BindasScans")
                                    exportPdfTo(localDir, alsoUploadCloud = cloud)
                                }
                            ) {
                                Text("Save & Upload to ${cloud.displayName}", modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSaveDialog = false }) { Text("Close") } }
        )
    }
}

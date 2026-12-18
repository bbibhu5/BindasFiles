package com.bindasb.cloudglass

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.bindasb.cloudglass.data.AppearanceSettings
import com.bindasb.cloudglass.data.LocalFileRepository
import com.bindasb.cloudglass.data.ThemePreferences
import com.bindasb.cloudglass.model.FileCategory
import com.bindasb.cloudglass.model.FileItem
import com.bindasb.cloudglass.model.FileKind
import com.bindasb.cloudglass.ui.screens.ArchiveViewerScreen
import com.bindasb.cloudglass.ui.screens.CloudHubScreen
import com.bindasb.cloudglass.ui.screens.CodeEditorScreen
import com.bindasb.cloudglass.ui.screens.FileBrowserScreen
import com.bindasb.cloudglass.ui.screens.HomeScreen
import com.bindasb.cloudglass.ui.screens.OfficeEditorScreen
import com.bindasb.cloudglass.ui.screens.PdfViewerScreen
import com.bindasb.cloudglass.ui.screens.PhotoViewerScreen
import com.bindasb.cloudglass.ui.screens.SettingsScreen
import com.bindasb.cloudglass.ui.screens.VideoViewerScreen
import com.bindasb.cloudglass.ui.theme.CloudGlassTheme
import com.bindasb.cloudglass.ui.theme.LiquidGlassBackdrop
import com.bindasb.cloudglass.ui.theme.LiquidGlassCard
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import kotlinx.coroutines.launch
import java.io.File

private enum class MainTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    FILES("Files", Icons.Rounded.Folder),
    CLOUD("Cloud", Icons.Rounded.Cloud),
    SETTINGS("Settings", Icons.Rounded.Settings)
}

private sealed class ActiveViewer {
    data class Photo(val path: String) : ActiveViewer()
    data class Video(val path: String) : ActiveViewer()
    data class Pdf(val path: String) : ActiveViewer()
    data class Code(val path: String) : ActiveViewer()
    data class Archive(val path: String) : ActiveViewer()
    data class Office(val path: String) : ActiveViewer()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            val settings by ThemePreferences.observe(context).collectAsState(initial = AppearanceSettings())

            CloudGlassTheme(settings = settings) {
                BindasFilesRoot(
                    settings = settings,
                    onUpdateSettings = { transform ->
                        scope.launch { ThemePreferences.update(context, transform) }
                    }
                )
            }
        }
    }
}

@Composable
private fun BindasFilesRoot(
    settings: AppearanceSettings,
    onUpdateSettings: ((AppearanceSettings) -> AppearanceSettings) -> Unit
) {
    val context = LocalContext.current
    val activity = context as? ComponentActivity
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedTab by remember { mutableStateOf(MainTab.HOME) }
    var activeCategory by remember { mutableStateOf<FileCategory?>(null) }
    var activeBrowserPath by remember { mutableStateOf(LocalFileRepository.rootStoragePath) }
    var activeViewer by remember { mutableStateOf<ActiveViewer?>(null) }

    fun checkPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    var hasPermission by remember { mutableStateOf(checkPermission()) }

    val legacyPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { hasPermission = checkPermission() }

    val manageStorageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { hasPermission = checkPermission() }

    fun requestStoragePermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                data = Uri.parse("package:${context.packageName}")
            }
            manageStorageLauncher.launch(intent)
        } else {
            legacyPermLauncher.launch(
                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
            )
        }
    }

    val scannerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val scanResult = GmsDocumentScanningResult.fromActivityResultIntent(result.data)
            val pdfUri = scanResult?.pdf?.uri
            if (pdfUri != null) {
                val outDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
                    "BindasScans"
                ).apply { mkdirs() }
                val dest = File(outDir, "BindasScan_${System.currentTimeMillis()}.pdf")
                runCatching {
                    context.contentResolver.openInputStream(pdfUri)?.use { input ->
                        dest.outputStream().use { output -> input.copyTo(output) }
                    }
                }.onSuccess {
                    scope.launch { snackbarHostState.showSnackbar("Saved scan to ${dest.name}") }
                    activeViewer = ActiveViewer.Pdf(dest.absolutePath)
                }.onFailure {
                    scope.launch { snackbarHostState.showSnackbar("Scan save error: ${it.message}") }
                }
            }
        }
    }

    fun launchDocumentScanner() {
        val act = activity ?: return
        val options = GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setPageLimit(25)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_PDF)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()
        GmsDocumentScanning.getClient(options)
            .getStartScanIntent(act)
            .addOnSuccessListener { intentSender ->
                scannerLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
            }
            .addOnFailureListener {
                scope.launch { snackbarHostState.showSnackbar("Scanner unavailable: ${it.message}") }
            }
    }

    fun openFileInBuiltInViewer(item: FileItem) {
        when (item.kind) {
            FileKind.IMAGE -> activeViewer = ActiveViewer.Photo(item.path)
            FileKind.VIDEO -> activeViewer = ActiveViewer.Video(item.path)
            FileKind.PDF -> activeViewer = ActiveViewer.Pdf(item.path)
            FileKind.WORD, FileKind.EXCEL, FileKind.POWERPOINT -> activeViewer = ActiveViewer.Office(item.path)
            FileKind.ARCHIVE, FileKind.DISK_IMAGE -> activeViewer = ActiveViewer.Archive(item.path)
            FileKind.CODE, FileKind.TEXT -> activeViewer = ActiveViewer.Code(item.path)
            else -> activeViewer = ActiveViewer.Code(item.path)
        }
    }

    fun showMsg(msg: String) {
        scope.launch { snackbarHostState.showSnackbar(msg) }
    }

    LiquidGlassBackdrop {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            AnimatedContent(
                targetState = activeViewer,
                transitionSpec = {
                    (fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) + scaleIn(initialScale = 0.96f)) togetherWith
                        fadeOut(spring(stiffness = Spring.StiffnessMedium))
                },
                label = "viewer_transition"
            ) { viewer ->
                if (viewer != null) {
                    when (viewer) {
                        is ActiveViewer.Photo -> PhotoViewerScreen(viewer.path, onBack = { activeViewer = null })
                        is ActiveViewer.Video -> VideoViewerScreen(viewer.path, onBack = { activeViewer = null })
                        is ActiveViewer.Pdf -> PdfViewerScreen(viewer.path, onBack = { activeViewer = null })
                        is ActiveViewer.Code -> CodeEditorScreen(viewer.path, onBack = { activeViewer = null }, onShowMessage = ::showMsg)
                        is ActiveViewer.Archive -> ArchiveViewerScreen(viewer.path, onBack = { activeViewer = null }, onShowMessage = ::showMsg)
                        is ActiveViewer.Office -> OfficeEditorScreen(viewer.path, onBack = { activeViewer = null }, onShowMessage = ::showMsg)
                    }
                } else {
                    AnimatedContent(
                        targetState = Triple(selectedTab, activeCategory, activeBrowserPath),
                        transitionSpec = {
                            fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) togetherWith
                                fadeOut(spring(stiffness = Spring.StiffnessMedium))
                        },
                        label = "tab_transition"
                    ) { (tab, category, path) ->
                        when (tab) {
                            MainTab.HOME -> HomeScreen(
                                hasStoragePermission = hasPermission,
                                onRequestPermission = ::requestStoragePermission,
                                onOpenPath = { targetPath ->
                                    activeCategory = null
                                    activeBrowserPath = targetPath
                                    selectedTab = MainTab.FILES
                                },
                                onOpenCategory = { cat ->
                                    activeCategory = cat
                                    selectedTab = MainTab.FILES
                                },
                                onOpenCloud = { selectedTab = MainTab.CLOUD },
                                onOpenSettings = { selectedTab = MainTab.SETTINGS },
                                onLaunchScanner = ::launchDocumentScanner,
                                onOpenFile = ::openFileInBuiltInViewer
                            )
                            MainTab.FILES -> FileBrowserScreen(
                                initialPath = path,
                                categoryFilter = category,
                                onOpenFile = ::openFileInBuiltInViewer,
                                onShowMessage = ::showMsg
                            )
                            MainTab.CLOUD -> CloudHubScreen(
                                onOpenDownloadedFile = ::openFileInBuiltInViewer,
                                onShowMessage = ::showMsg
                            )
                            MainTab.SETTINGS -> SettingsScreen(
                                settings = settings,
                                onUpdateSettings = onUpdateSettings
                            )
                        }
                    }

                    // Floating Liquid Glass Pill Bottom Bar
                    LiquidGlassCard(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp, vertical = 14.dp),
                        shape = RoundedCornerShape(36.dp),
                        elevation = 20.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MainTab.entries.forEach { tab ->
                                val active = selectedTab == tab
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else Color.Transparent)
                                        .clickable {
                                            if (tab == MainTab.FILES) {
                                                activeCategory = null
                                                activeBrowserPath = LocalFileRepository.rootStoragePath
                                            }
                                            selectedTab = tab
                                        }
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = tab.label,
                                        tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    if (active) {
                                        Text(
                                            text = tab.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 92.dp)
            )
        }
    }
}

package com.bindasb.cloudglass

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.webkit.MimeTypeMap
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.bindasb.cloudglass.data.AppearanceSettings
import com.bindasb.cloudglass.data.LocalFileRepository
import com.bindasb.cloudglass.data.ThemePreferences
import com.bindasb.cloudglass.data.cloud.CloudAccount
import com.bindasb.cloudglass.data.cloud.CloudOAuthEngine
import com.bindasb.cloudglass.model.FileCategory
import com.bindasb.cloudglass.model.FileItem
import com.bindasb.cloudglass.model.FileKind
import com.bindasb.cloudglass.ui.screens.AnalyzerTab
import com.bindasb.cloudglass.ui.screens.AppManagerScreen
import com.bindasb.cloudglass.ui.screens.ArchiveViewerScreen
import com.bindasb.cloudglass.ui.screens.CloudBrowserScreen
import com.bindasb.cloudglass.ui.screens.CloudWizardScreen
import com.bindasb.cloudglass.ui.screens.CodeEditorScreen
import com.bindasb.cloudglass.ui.screens.FileBrowserScreen
import com.bindasb.cloudglass.ui.screens.HomeScreen
import com.bindasb.cloudglass.ui.screens.OfficeEditorScreen
import com.bindasb.cloudglass.ui.screens.PdfViewerScreen
import com.bindasb.cloudglass.ui.screens.PhotoViewerScreen
import com.bindasb.cloudglass.ui.screens.ScanEditorScreen
import com.bindasb.cloudglass.ui.screens.SettingsScreen
import com.bindasb.cloudglass.ui.screens.StorageAnalyzerScreen
import com.bindasb.cloudglass.ui.screens.VideoViewerScreen
import com.bindasb.cloudglass.ui.screens.WirelessServerScreen
import com.bindasb.cloudglass.ui.theme.CloudGlassTheme
import com.bindasb.cloudglass.ui.theme.LiquidGlassBackdrop
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import kotlinx.coroutines.launch
import java.io.File

private enum class MainTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    FILES("Files", Icons.Rounded.Folder),
    SETTINGS("Settings", Icons.Rounded.Settings)
}

private sealed class ActiveViewer {
    data class Photo(val path: String) : ActiveViewer()
    data class Video(val path: String) : ActiveViewer()
    data class Pdf(val path: String) : ActiveViewer()
    data class Code(val path: String) : ActiveViewer()
    data class Archive(val path: String) : ActiveViewer()
    data class Office(val path: String) : ActiveViewer()
    data class ScanStudio(val uris: List<Uri>) : ActiveViewer()
    data class StorageAnalyzer(val tab: AnalyzerTab) : ActiveViewer()
    data object AppManager : ActiveViewer()
    data object WifiServer : ActiveViewer()
    data object CloudWizard : ActiveViewer()
    data class CloudBrowser(val account: CloudAccount) : ActiveViewer()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CloudOAuthEngine.onOAuthRedirect(intent?.data)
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        CloudOAuthEngine.onOAuthRedirect(intent.data)
    }
}

@Composable
private fun BindasFilesRoot(
    settings: AppearanceSettings,
    onUpdateSettings: ((AppearanceSettings) -> AppearanceSettings) -> Unit
) {
    val context = LocalContext.current
    val activity = context as? ComponentActivity
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedTab by remember { mutableStateOf(MainTab.HOME) }
    var activeCategory by remember { mutableStateOf<FileCategory?>(null) }
    var activeBrowserPath by remember { mutableStateOf(LocalFileRepository.rootStoragePath) }
    var activeViewer by remember { mutableStateOf<ActiveViewer?>(null) }
    var showAllFilesPrompt by remember { mutableStateOf(false) }

    fun checkAllFilesPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    var hasPermission by remember { mutableStateOf(checkAllFilesPermission()) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasPermission = checkAllFilesPermission()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val mediaPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasPermission = checkAllFilesPermission()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
            showAllFilesPrompt = true
        }
    }

    val manageStorageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        hasPermission = checkAllFilesPermission()
    }

    fun openAllFilesSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
                manageStorageLauncher.launch(intent)
            }.onFailure {
                manageStorageLauncher.launch(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
        }
    }

    fun requestPermissionsFlow() {
        val runtimePerms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_AUDIO
            )
        } else {
            arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            )
        }
        mediaPermLauncher.launch(runtimePerms)
    }

    LaunchedEffect(Unit) {
        if (!checkAllFilesPermission()) {
            requestPermissionsFlow()
        }
    }

    BackHandler(enabled = activeViewer != null || activeCategory != null || selectedTab != MainTab.HOME) {
        when {
            activeViewer != null -> activeViewer = null
            activeCategory != null -> {
                activeCategory = null
                selectedTab = MainTab.HOME
            }
            selectedTab != MainTab.HOME -> selectedTab = MainTab.HOME
        }
    }

    val scannerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val scanResult = GmsDocumentScanningResult.fromActivityResultIntent(result.data)
            val pageUris = scanResult?.pages?.mapNotNull { it.imageUri }.orEmpty()
            if (pageUris.isNotEmpty()) {
                activeViewer = ActiveViewer.ScanStudio(pageUris)
            }
        }
    }

    fun launchDocumentScanner() {
        val act = activity ?: return
        val options = GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setPageLimit(25)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG, GmsDocumentScannerOptions.RESULT_FORMAT_PDF)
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

    fun showMsg(msg: String) {
        scope.launch { snackbarHostState.showSnackbar(msg) }
    }

    fun installApkFile(file: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            showMsg("Allow 'Install unknown apps' for Bindas Files, then tap the APK again")
            runCatching {
                val permIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                )
                context.startActivity(permIntent)
            }
            return
        }
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
        }.onFailure {
            showMsg("Unable to launch APK installer: ${it.message}")
        }
    }

    fun openWithSystemApp(file: File) {
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val mime = MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(file.extension.lowercase())
                ?: "*/*"
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "Open ${file.name}"))
        }.onFailure {
            showMsg("No app found to open ${file.name}")
        }
    }

    fun openFileInBuiltInViewer(item: FileItem) {
        val file = File(item.path)
        when (item.kind) {
            FileKind.APK -> installApkFile(file)
            FileKind.IMAGE -> activeViewer = ActiveViewer.Photo(item.path)
            FileKind.VIDEO, FileKind.AUDIO -> activeViewer = ActiveViewer.Video(item.path)
            FileKind.PDF -> activeViewer = ActiveViewer.Pdf(item.path)
            FileKind.WORD, FileKind.EXCEL, FileKind.POWERPOINT -> activeViewer = ActiveViewer.Office(item.path)
            FileKind.ARCHIVE, FileKind.DISK_IMAGE -> activeViewer = ActiveViewer.Archive(item.path)
            FileKind.CODE, FileKind.TEXT -> activeViewer = ActiveViewer.Code(item.path)
            FileKind.ENCRYPTED -> {
                activeCategory = null
                activeBrowserPath = file.parentFile?.absolutePath ?: LocalFileRepository.rootStoragePath
                activeViewer = null
                selectedTab = MainTab.FILES
                showMsg("Tap the encrypted file in Files to decrypt with your password")
            }
            else -> openWithSystemApp(file)
        }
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
                modifier = Modifier.fillMaxSize(),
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
                        is ActiveViewer.ScanStudio -> ScanEditorScreen(
                            pageUris = viewer.uris,
                            onBack = { activeViewer = null },
                            onSavedPdf = { pdfPath -> activeViewer = ActiveViewer.Pdf(pdfPath) },
                            onShowMessage = ::showMsg
                        )
                        is ActiveViewer.StorageAnalyzer -> StorageAnalyzerScreen(
                            initialTab = viewer.tab,
                            onBack = { activeViewer = null },
                            onOpenFolder = { folderPath ->
                                activeViewer = null
                                activeCategory = null
                                activeBrowserPath = folderPath
                                selectedTab = MainTab.FILES
                            },
                            onOpenFile = ::openFileInBuiltInViewer,
                            onShowMessage = ::showMsg
                        )
                        ActiveViewer.AppManager -> AppManagerScreen(
                            onBack = { activeViewer = null },
                            onShowMessage = ::showMsg
                        )
                        ActiveViewer.WifiServer -> WirelessServerScreen(
                            onBack = { activeViewer = null },
                            onShowMessage = ::showMsg
                        )
                        ActiveViewer.CloudWizard -> CloudWizardScreen(
                            onBack = { activeViewer = null },
                            onSaved = { acc -> activeViewer = ActiveViewer.CloudBrowser(acc) },
                            onShowMessage = ::showMsg
                        )
                        is ActiveViewer.CloudBrowser -> CloudBrowserScreen(
                            account = viewer.account,
                            onBack = { activeViewer = null },
                            onOpenDownloadedFile = ::openFileInBuiltInViewer,
                            onShowMessage = ::showMsg
                        )
                    }
                } else {
                    AnimatedContent(
                        targetState = Triple(selectedTab, activeCategory, activeBrowserPath),
                        modifier = Modifier.fillMaxSize(),
                        transitionSpec = {
                            fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) togetherWith
                                fadeOut(spring(stiffness = Spring.StiffnessMedium))
                        },
                        label = "tab_transition"
                    ) { (tab, category, path) ->
                        when (tab) {
                            MainTab.HOME -> HomeScreen(
                                hasStoragePermission = hasPermission,
                                onRequestPermission = ::openAllFilesSettings,
                                onOpenPath = { targetPath ->
                                    activeCategory = null
                                    activeBrowserPath = targetPath
                                    selectedTab = MainTab.FILES
                                },
                                onOpenCategory = { cat ->
                                    activeCategory = cat
                                    selectedTab = MainTab.FILES
                                },
                                onOpenAnalyzer = { tabArg ->
                                    activeViewer = ActiveViewer.StorageAnalyzer(tabArg)
                                },
                                onOpenAppManager = {
                                    activeViewer = ActiveViewer.AppManager
                                },
                                onOpenWifiServer = {
                                    activeViewer = ActiveViewer.WifiServer
                                },
                                onAddCloud = {
                                    activeViewer = ActiveViewer.CloudWizard
                                },
                                onOpenCloud = { account ->
                                    activeViewer = ActiveViewer.CloudBrowser(account)
                                },
                                onOpenSettings = { selectedTab = MainTab.SETTINGS },
                                onLaunchScanner = ::launchDocumentScanner,
                                onOpenFile = ::openFileInBuiltInViewer
                            )
                            MainTab.FILES -> FileBrowserScreen(
                                initialPath = path,
                                categoryFilter = category,
                                hasStoragePermission = hasPermission,
                                onRequestPermission = ::openAllFilesSettings,
                                onOpenFile = ::openFileInBuiltInViewer,
                                onShowMessage = ::showMsg
                            )
                            MainTab.SETTINGS -> SettingsScreen(
                                settings = settings,
                                onUpdateSettings = onUpdateSettings
                            )
                        }
                    }
                }
            }

            // Bigger Frosted Blurred Floating Bottom Dock
            if (activeViewer == null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Transparent,
                                    MaterialTheme.colorScheme.background.copy(alpha = 0.78f)
                                )
                            )
                        )
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    val dockShape = RoundedCornerShape(36.dp)
                    val dockTint = MaterialTheme.colorScheme.surfaceContainerHigh
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(74.dp)
                            .clip(dockShape)
                    ) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            dockTint.copy(alpha = 0.88f),
                                            MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                                        )
                                    )
                                )
                                .blur(28.dp)
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.09f),
                                            Color.Transparent
                                        )
                                    )
                                )
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MainTab.entries.forEach { tab ->
                                val active = selectedTab == tab
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.24f) else Color.Transparent)
                                        .clickable {
                                            if (tab == MainTab.FILES) {
                                                activeCategory = null
                                                activeBrowserPath = LocalFileRepository.rootStoragePath
                                            }
                                            selectedTab = tab
                                        }
                                        .padding(horizontal = 18.dp, vertical = 13.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = tab.label,
                                        tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(26.dp)
                                    )
                                    if (active) {
                                        Text(
                                            text = tab.label,
                                            style = MaterialTheme.typography.titleSmall,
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
                    .padding(bottom = 104.dp)
            )
        }
    }

    if (showAllFilesPrompt) {
        AlertDialog(
            onDismissRequest = { showAllFilesPrompt = false },
            title = { Text("Allow All-Files Access") },
            text = {
                Text("Android requires 'All files access' so Bindas Files can display files (not just folders), photos, videos, archives, and documents in your storage.")
            },
            confirmButton = {
                TextButton(onClick = {
                    showAllFilesPrompt = false
                    openAllFilesSettings()
                }) { Text("Open Settings") }
            },
            dismissButton = {
                TextButton(onClick = { showAllFilesPrompt = false }) { Text("Later") }
            }
        )
    }
}

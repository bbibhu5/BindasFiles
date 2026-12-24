package com.bindasb.cloudglass.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DiscFull
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bindasb.cloudglass.model.FileItem
import com.bindasb.cloudglass.model.FileKind
import com.bindasb.cloudglass.ui.theme.CatApkColor
import com.bindasb.cloudglass.ui.theme.CatArchiveColor
import com.bindasb.cloudglass.ui.theme.CatAudioColor
import com.bindasb.cloudglass.ui.theme.CatCodeColor
import com.bindasb.cloudglass.ui.theme.CatDocColor
import com.bindasb.cloudglass.ui.theme.CatImageColor
import com.bindasb.cloudglass.ui.theme.CatVideoColor
import com.bindasb.cloudglass.ui.theme.ExpressiveAmber
import com.bindasb.cloudglass.ui.theme.ExpressiveCoral
import com.bindasb.cloudglass.ui.theme.ExpressiveCyan
import com.bindasb.cloudglass.ui.theme.ExpressiveEmerald
import com.bindasb.cloudglass.ui.theme.ExpressiveIndigo
import com.bindasb.cloudglass.ui.theme.ExpressivePink
import com.bindasb.cloudglass.ui.theme.ExpressiveViolet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun fileKindIcon(kind: FileKind): ImageVector = when (kind) {
    FileKind.FOLDER -> Icons.Rounded.Folder
    FileKind.IMAGE -> Icons.Rounded.Image
    FileKind.VIDEO -> Icons.Rounded.VideoFile
    FileKind.AUDIO -> Icons.Rounded.AudioFile
    FileKind.PDF -> Icons.Rounded.PictureAsPdf
    FileKind.WORD -> Icons.Rounded.Description
    FileKind.EXCEL -> Icons.Rounded.TableChart
    FileKind.POWERPOINT -> Icons.Rounded.Slideshow
    FileKind.CODE -> Icons.Rounded.Code
    FileKind.TEXT -> Icons.Rounded.Description
    FileKind.ARCHIVE -> Icons.Rounded.FolderZip
    FileKind.DISK_IMAGE -> Icons.Rounded.DiscFull
    FileKind.APK -> Icons.Rounded.Android
    FileKind.ENCRYPTED -> Icons.Rounded.Lock
    FileKind.OTHER -> Icons.Rounded.InsertDriveFile
}

fun fileKindColor(kind: FileKind): Color = when (kind) {
    FileKind.FOLDER -> ExpressiveCyan
    FileKind.IMAGE -> CatImageColor
    FileKind.VIDEO -> CatVideoColor
    FileKind.AUDIO -> CatAudioColor
    FileKind.PDF -> ExpressiveCoral
    FileKind.WORD -> CatDocColor
    FileKind.EXCEL -> ExpressiveEmerald
    FileKind.POWERPOINT -> ExpressiveAmber
    FileKind.CODE -> CatCodeColor
    FileKind.TEXT -> ExpressiveIndigo
    FileKind.ARCHIVE -> CatArchiveColor
    FileKind.DISK_IMAGE -> ExpressiveViolet
    FileKind.APK -> CatApkColor
    FileKind.ENCRYPTED -> ExpressivePink
    FileKind.OTHER -> Color(0xFF94A3B8)
}

fun fileKindGradient(kind: FileKind): List<Color> = when (kind) {
    FileKind.FOLDER -> listOf(ExpressiveCyan, ExpressiveIndigo)
    FileKind.IMAGE -> listOf(ExpressivePink, ExpressiveViolet)
    FileKind.VIDEO -> listOf(ExpressiveViolet, ExpressiveIndigo)
    FileKind.AUDIO -> listOf(Color(0xFF06B6D4), ExpressiveEmerald)
    FileKind.PDF -> listOf(ExpressiveCoral, ExpressivePink)
    FileKind.WORD -> listOf(Color(0xFF3B82F6), ExpressiveIndigo)
    FileKind.EXCEL -> listOf(ExpressiveEmerald, Color(0xFF14B8A6))
    FileKind.POWERPOINT -> listOf(ExpressiveAmber, ExpressiveCoral)
    FileKind.CODE -> listOf(Color(0xFF14B8A6), ExpressiveCyan)
    FileKind.TEXT -> listOf(ExpressiveIndigo, ExpressiveViolet)
    FileKind.ARCHIVE -> listOf(ExpressiveAmber, Color(0xFFD97706))
    FileKind.DISK_IMAGE -> listOf(ExpressiveViolet, ExpressivePink)
    FileKind.APK -> listOf(ExpressiveEmerald, Color(0xFF22C55E))
    FileKind.ENCRYPTED -> listOf(ExpressivePink, ExpressiveAmber)
    FileKind.OTHER -> listOf(Color(0xFF64748B), Color(0xFF94A3B8))
}

private object ApkIconCache {
    private val cache = android.util.LruCache<String, Bitmap>(64)
    fun get(path: String): Bitmap? = cache.get(path)
    fun put(path: String, bmp: Bitmap) { cache.put(path, bmp) }
}

private fun drawableToBitmap(drawable: Drawable): Bitmap {
    if (drawable is BitmapDrawable && drawable.bitmap != null) return drawable.bitmap
    val w = drawable.intrinsicWidth.coerceAtLeast(96)
    val h = drawable.intrinsicHeight.coerceAtLeast(96)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    drawable.setBounds(0, 0, canvas.width, canvas.height)
    drawable.draw(canvas)
    return bmp
}

@Composable
fun FileIconBadge(
    item: FileItem,
    size: Dp = 48.dp,
    selected: Boolean = false
) {
    val context = LocalContext.current
    val apkBitmap = produceState<Bitmap?>(initialValue = null, key1 = item.path, key2 = item.kind) {
        if (item.kind == FileKind.APK && item.cloudProviderId == null && item.extension == "apk") {
            val cached = ApkIconCache.get(item.path)
            if (cached != null) {
                value = cached
            } else {
                value = withContext(Dispatchers.IO) {
                    runCatching {
                        val pm = context.packageManager
                        @Suppress("DEPRECATION")
                        val info = pm.getPackageArchiveInfo(item.path, 0)
                        val appInfo = info?.applicationInfo ?: return@runCatching null
                        appInfo.sourceDir = item.path
                        appInfo.publicSourceDir = item.path
                        drawableToBitmap(appInfo.loadIcon(pm)).also { ApkIconCache.put(item.path, it) }
                    }.getOrNull()
                }
            }
        }
    }.value

    val grad = if (selected) listOf(ExpressiveCyan, ExpressiveIndigo) else fileKindGradient(item.kind)
    val extLabel = if (!item.isDirectory && item.extension.isNotBlank()) {
        item.extension.uppercase().take(4)
    } else null

    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.linearGradient(grad.map { it.copy(alpha = 0.28f) })),
        contentAlignment = Alignment.Center
    ) {
        if (apkBitmap != null && !selected) {
            Image(
                bitmap = apkBitmap.asImageBitmap(),
                contentDescription = item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp))
            )
        } else {
            Icon(
                imageVector = if (selected) Icons.Rounded.CheckCircle else fileKindIcon(item.kind),
                contentDescription = item.kind.name,
                tint = grad.first(),
                modifier = Modifier.size(size * 0.54f)
            )
            if (extLabel != null && !selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(3.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(grad.first().copy(alpha = 0.92f))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = extLabel,
                        fontSize = 7.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}

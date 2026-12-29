package app.telecloud.cloud

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

object ResumeStore {
    fun save(context: Context, key: String, positionMs: Long) {
        if (positionMs < 3000) return
        context.getSharedPreferences("telecloud_resume", Context.MODE_PRIVATE)
            .edit().putLong(key, positionMs).apply()
    }
    fun load(context: Context, key: String): Long =
        context.getSharedPreferences("telecloud_resume", Context.MODE_PRIVATE)
            .getLong(key, 0L)
    fun all(context: Context): List<Pair<String, Long>> =
        context.getSharedPreferences("telecloud_resume", Context.MODE_PRIVATE)
            .all.mapNotNull { (k, v) -> (v as? Long)?.let { k to it } }
            .sortedByDescending { it.second }
}

@Composable
private fun Extra4Title(title: String, subtitle: String) {
    Text(title, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = TcInkNow)
    Text(subtitle, color = TcMutedNow, fontSize = 13.sp)
    Spacer(Modifier.height(TcSpacing.md))
}

@Composable
fun MemoriesSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var items by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        items = withContext(Dispatchers.IO) {
            val today = Calendar.getInstance()
            val out = mutableListOf<Pair<String, String>>()
            context.contentResolver.query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Images.Media.DISPLAY_NAME,
                    MediaStore.Images.Media.DATE_TAKEN),
                null, null, MediaStore.Images.Media.DATE_TAKEN + " DESC")?.use { c ->
                while (c.moveToNext() && out.size < 80) {
                    val date = c.getLong(1); if (date <= 0) continue
                    val cal = Calendar.getInstance().apply { timeInMillis = date }
                    if (cal.get(Calendar.DAY_OF_MONTH) == today.get(Calendar.DAY_OF_MONTH) &&
                        cal.get(Calendar.MONTH) == today.get(Calendar.MONTH) &&
                        cal.get(Calendar.YEAR) < today.get(Calendar.YEAR)) {
                        val years = today.get(Calendar.YEAR) - cal.get(Calendar.YEAR)
                        out.add((c.getString(0) ?: "Photo") to
                            "$years year${if (years == 1) "" else "s"} ago today")
                    }
                }
            }
            out
        }
    }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra4Title("Memories", "On this day in previous years.")
        if (items.isEmpty()) Text("No memories for today yet. Photos from this date in past years will appear here.",
            color = TcMutedNow)
        Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
            items.forEach { (name, label) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Favorite, null, tint = TcBlue)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(name, color = TcInkNow, maxLines = 1)
                        Text(label, color = TcMutedNow, fontSize = 12.5.sp)
                    }
                }
            }
        }
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun ScreenshotsSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var items by remember { mutableStateOf<List<String>>(emptyList()) }
    var status by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        items = withContext(Dispatchers.IO) {
            val out = mutableListOf<String>()
            context.contentResolver.query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Images.Media.DISPLAY_NAME),
                MediaStore.Images.Media.BUCKET_DISPLAY_NAME + " LIKE ? OR " +
                    MediaStore.Images.Media.DISPLAY_NAME + " LIKE ?",
                arrayOf("%Screenshot%", "%screenshot%"),
                MediaStore.Images.Media.DATE_TAKEN + " DESC")?.use { c ->
                while (c.moveToNext() && out.size < 100) out.add(c.getString(0) ?: "Screenshot")
            }
            out
        }
    }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra4Title("Screenshots", "Auto folder: every screenshot in one place.")
        Text("${items.size} screenshots found", color = TcMutedNow, fontSize = 13.sp)
        Spacer(Modifier.height(TcSpacing.sm))
        TcBlackPill("Copy to TeleCloud Screenshots folder", {
            scope.launch {
                val count = withContext(Dispatchers.IO) {
                    val dest = File(android.os.Environment.getExternalStoragePublicDirectory(
                        android.os.Environment.DIRECTORY_PICTURES), "TeleCloud/Screenshots")
                        .apply { mkdirs() }
                    var done = 0
                    context.contentResolver.query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        arrayOf(MediaStore.Images.Media._ID,
                            MediaStore.Images.Media.DISPLAY_NAME),
                        MediaStore.Images.Media.BUCKET_DISPLAY_NAME + " LIKE ?",
                        arrayOf("%Screenshot%"), null)?.use { c ->
                        while (c.moveToNext()) {
                            val uri = Uri.withAppendedPath(
                                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                                c.getLong(0).toString())
                            try {
                                context.contentResolver.openInputStream(uri)?.use { input ->
                                    File(dest, c.getString(1) ?: "screenshot.png")
                                        .outputStream().use { input.copyTo(it) }
                                }
                                done++
                            } catch (e: Exception) { TcLog.w("screenshots_copy", e) }
                        }
                    }
                    done
                }
                status = "$count screenshots copied. Originals kept."
                TcToaster.show(status)
            }
        }, Modifier.fillMaxWidth())
        if (status.isNotBlank()) {
            Spacer(Modifier.height(TcSpacing.sm))
            Text(status, color = TcGreen, fontSize = 13.sp)
        }
        Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
            items.forEach {
                Text(it, color = TcInkNow, fontSize = 13.5.sp, maxLines = 1,
                    modifier = Modifier.padding(vertical = 5.dp))
            }
        }
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun SmallerVideoSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var quality by remember { mutableStateOf("720p") }
    var status by remember {
        mutableStateOf("Original always kept. Smaller copy saves space for sharing/backup.")
    }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            status = "Creating smaller copy ($quality)…"
            status = withContext(Dispatchers.IO) {
                try {
                    val name = context.contentResolver.query(uri,
                        arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                        if (it.moveToFirst()) it.getString(0) else null
                    } ?: "video.mp4"
                    val input = File(context.cacheDir, "smaller-input.mp4")
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        input.outputStream().use { stream.copyTo(it) }
                    }
                    val destDir = File(android.os.Environment
                        .getExternalStoragePublicDirectory(
                            android.os.Environment.DIRECTORY_MOVIES), "TeleCloud")
                        .apply { mkdirs() }
                    val output = File(destDir,
                        name.substringBeforeLast('.') + "-$quality.mp4")
                    val height = when (quality) { "480p" -> 480; "360p" -> 360; else -> 720 }
                    val ok = VideoTranscoder.transcode(input, output, height)
                    input.delete()
                    if (ok) "Smaller copy saved: Movies/TeleCloud/${output.name} " +
                        "(${tcFormatSize(output.length())}). Original kept."
                    else "This video format could not be re-encoded on-device. Original kept, nothing changed."
                } catch (e: Exception) {
                    TcLog.w("smaller_video", e)
                    "Could not create smaller copy. Original kept."
                }
            }
            TcToaster.show(status)
        }
    }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra4Title("Large video smaller copy", status)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("720p", "480p", "360p").forEach { option ->
                FilterChip(selected = quality == option, onClick = { quality = option },
                    label = { Text(option) })
            }
        }
        Spacer(Modifier.height(TcSpacing.md))
        TcBlackPill("Pick large video", { picker.launch("video/*") }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(TcSpacing.sm))
        Text(status, color = TcMutedNow, fontSize = 13.sp)
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun ResumeSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra4Title("Resume last position",
            "Videos reopen where you left off, automatically.")
        val items = remember(refresh, visible) { ResumeStore.all(context) }
        if (items.isEmpty()) Text("No saved positions yet. Watch a video and come back.",
            color = TcMutedNow)
        Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
            items.forEach { (key, position) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.PlayCircle, null, tint = TcBlue)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(key.substringAfterLast('/').substringAfterLast(':'),
                            color = TcInkNow, maxLines = 1)
                        val sec = position / 1000
                        Text("Resume at %d:%02d".format(sec / 60, sec % 60),
                            color = TcMutedNow, fontSize = 12.5.sp)
                    }
                }
            }
        }
        Spacer(Modifier.height(TcSpacing.md))
        TcActionPill("Clear saved positions", {
            context.getSharedPreferences("telecloud_resume", Context.MODE_PRIVATE)
                .edit().clear().apply()
            refresh++
            TcToaster.show("Saved positions cleared")
        }, Modifier.fillMaxWidth(), badgeIcon = Icons.Default.DeleteSweep)
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

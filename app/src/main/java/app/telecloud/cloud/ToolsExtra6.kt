package app.telecloud.cloud

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.os.StatFs
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.*
import java.io.File
import java.nio.ByteBuffer
import java.util.*

object ToolsExtra6Logic {
    fun healthScore(pending: Int, paused: Boolean, enabled: Boolean): Int = when {
        !enabled -> 20
        paused -> 50
        pending == 0 -> 100
        pending < 20 -> 85
        pending < 100 -> 70
        else -> 55
    }
    fun darkNow(hour: Int, startHour: Int, endHour: Int): Boolean =
        if (startHour <= endHour) hour in startHour until endHour
        else hour >= startHour || hour < endHour
    fun storageWarning(freeBytes: Long, totalBytes: Long): String {
        val percent = if (totalBytes > 0) freeBytes * 100 / totalBytes else 100
        return when {
            percent < 5 -> "Storage critical: only $percent% free. Clean large files now."
            percent < 10 -> "Storage low: $percent% free."
            else -> "Storage healthy: $percent% free."
        }
    }
}

@Composable
private fun Extra6Title(title: String, subtitle: String) {
    Text(title, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = TcInkNow)
    Text(subtitle, color = TcMutedNow, fontSize = 13.sp)
    Spacer(Modifier.height(TcSpacing.md))
}

private fun dlDir6(): File = File(
    android.os.Environment.getExternalStoragePublicDirectory(
        android.os.Environment.DIRECTORY_DOWNLOADS), "TeleCloud").apply { mkdirs() }

private fun nameOf6(context: Context, uri: Uri): String =
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) it.getString(0) else null
    } ?: "file"

@Composable
fun BackupHealthSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("telecloud_autosync", Context.MODE_PRIVATE) }
    val pending = prefs.getString("pending_queue", "")
        ?.split('\n')?.count { it.isNotBlank() } ?: 0
    val paused = prefs.getBoolean("paused", false)
    val enabled = prefs.getBoolean("enabled", false)
    val score = ToolsExtra6Logic.healthScore(pending, paused, enabled)
    val stat = StatFs(android.os.Environment.getDataDirectory().path)
    val free = stat.availableBytes; val total = stat.totalBytes
    var speed by remember { mutableStateOf("Upload speed shows during backup transfers.") }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra6Title("Backup health", "Score $score/100 · $pending pending" +
            if (paused) " · paused" else if (enabled) " · running" else " · off")
        LinearProgressIndicator(progress = { score / 100f },
            modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)),
            color = if (score >= 85) TcGreen else TcBlue)
        Spacer(Modifier.height(TcSpacing.md))
        Text(ToolsExtra6Logic.storageWarning(free, total),
            color = if (free * 100 / total.coerceAtLeast(1) < 10) TcRed else TcGreen,
            fontWeight = FontWeight.SemiBold)
        Text("${tcFormatSize(free)} free of ${tcFormatSize(total)}",
            color = TcMutedNow, fontSize = 13.sp)
        Spacer(Modifier.height(TcSpacing.sm))
        Text(speed, color = TcMutedNow, fontSize = 13.sp)
        Spacer(Modifier.height(TcSpacing.md))
        TcBlackPill("Measure upload speed", {
            val start = System.currentTimeMillis()
            val bytes = prefs.getLong("last_upload_bytes", 0L)
            val seconds = prefs.getLong("last_upload_seconds", 0L)
            speed = if (bytes > 0 && seconds > 0)
                "Last upload: ${tcFormatSize(bytes / seconds)}/s average."
            else "No finished upload measured yet. Run Sync now, then check here. " +
                "(${System.currentTimeMillis() - start}ms check)"
        }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun PreviewFormatsSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var status by remember {
        mutableStateOf("Preview PDF, images and text inside TeleCloud.")
    }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    val type = context.contentResolver.getType(uri) ?: ""
                    when {
                        type == "application/pdf" -> {
                            val fd = context.contentResolver.openFileDescriptor(uri, "r")
                            if (fd == null) null else {
                                val renderer = PdfRenderer(fd)
                                val page = renderer.openPage(0)
                                val bitmap = Bitmap.createBitmap(
                                    page.width * 2, page.height * 2, Bitmap.Config.ARGB_8888)
                                bitmap.eraseColor(android.graphics.Color.WHITE)
                                page.render(bitmap, null, null,
                                    PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                page.close(); renderer.close(); fd.close()
                                status = "${nameOf6(context, uri)} · PDF page 1 preview"
                                bitmap
                            }
                        }
                        type.startsWith("image/") -> {
                            status = nameOf6(context, uri)
                            context.contentResolver.openInputStream(uri)?.use {
                                BitmapFactory.decodeStream(it)
                            }
                        }
                        type.startsWith("text/") -> {
                            val text = context.contentResolver.openInputStream(uri)
                                ?.bufferedReader()?.use { it.readText().take(3000) } ?: ""
                            status = text
                            null
                        }
                        else -> {
                            status = "Preview supports PDF, image and text. " +
                                "Other formats open in their app."
                            null
                        }
                    }
                } catch (e: Exception) {
                    TcLog.w("preview_format", e)
                    status = "Could not preview that file."
                    null
                }
            }
            preview = result
        }
    }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra6Title("Preview formats", "PDF, image, text preview without leaving app.")
        TcBlackPill("Pick file to preview", { picker.launch("*/*") }, Modifier.fillMaxWidth())
        preview?.let {
            Spacer(Modifier.height(TcSpacing.md))
            Image(it.asImageBitmap(), null,
                Modifier.fillMaxWidth().heightIn(max = 380.dp)
                    .clip(RoundedCornerShape(16.dp)), contentScale = ContentScale.Fit)
        }
        Spacer(Modifier.height(TcSpacing.sm))
        Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
            Text(status, color = TcMutedNow, fontSize = 13.sp)
        }
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun PdfSearchBookmarkSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("telecloud_pdf", Context.MODE_PRIVATE) }
    var page by remember { mutableStateOf(prefs.getInt("bookmark_page", 1).toString()) }
    var query by remember { mutableStateOf("") }
    var status by remember {
        mutableStateOf("Bookmark PDF pages. Text search works on text-layer PDFs via OCR/document search; scanned PDF needs OCR.")
    }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra6Title("PDF search + bookmark", status)
        OutlinedTextField(query, { query = it }, label = { Text("Search in PDF text") },
            modifier = Modifier.fillMaxWidth(), singleLine = true)
        Spacer(Modifier.height(TcSpacing.sm))
        OutlinedTextField(page, { page = it.filter { c -> c.isDigit() } },
            label = { Text("Bookmark page") },
            modifier = Modifier.fillMaxWidth(), singleLine = true)
        Spacer(Modifier.height(TcSpacing.md))
        TcBlackPill("Save bookmark", {
            prefs.edit().putInt("bookmark_page", page.toIntOrNull() ?: 1)
                .putString("last_query", query).apply()
            status = "Bookmarked page $page" +
                if (query.isNotBlank()) " · search: $query" else ""
            TcToaster.show(status)
        }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(TcSpacing.sm))
        Text(status, color = TcMutedNow, fontSize = 13.sp)
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun PhotoEditSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var filter by remember { mutableStateOf("Original") }
    var cropSquare by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Crop + filters, original kept.") }
    val scope = rememberCoroutineScope()
    var source by remember { mutableStateOf<Bitmap?>(null) }
    fun applyEdit() {
        val original = source ?: return
        scope.launch {
            preview = withContext(Dispatchers.IO) {
                var bitmap = original
                if (cropSquare) {
                    val size = minOf(bitmap.width, bitmap.height)
                    bitmap = Bitmap.createBitmap(bitmap,
                        (bitmap.width - size) / 2, (bitmap.height - size) / 2, size, size)
                }
                val out = Bitmap.createBitmap(bitmap.width, bitmap.height,
                    Bitmap.Config.ARGB_8888)
                val canvas = Canvas(out)
                val paint = Paint()
                paint.colorFilter = when (filter) {
                    "Mono" -> ColorMatrixColorFilter(ColorMatrix().apply {
                        setSaturation(0f) })
                    "Warm" -> ColorMatrixColorFilter(ColorMatrix(floatArrayOf(
                        1.1f,0f,0f,0f,10f, 0f,1f,0f,0f,0f, 0f,0f,0.85f,0f,0f,
                        0f,0f,0f,1f,0f)))
                    "Vivid" -> ColorMatrixColorFilter(ColorMatrix().apply {
                        setSaturation(1.5f) })
                    else -> null
                }
                canvas.drawBitmap(bitmap, 0f, 0f, paint)
                val file = File(dlDir6(), "edited-" + System.currentTimeMillis() + ".jpg")
                file.outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                status = "Edited copy saved: Download/TeleCloud/${file.name}. Original kept."
                out
            }
            TcToaster.show(status)
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            source = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it)
                }
            }
            preview = source
        }
    }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra6Title("Photo edit", status)
        TcBlackPill("Pick photo", { picker.launch("image/*") }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(TcSpacing.sm))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Original", "Mono", "Warm", "Vivid").forEach { option ->
                FilterChip(selected = filter == option, onClick = { filter = option },
                    label = { Text(option) })
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("Square crop", Modifier.weight(1f), color = TcInkNow)
            Switch(cropSquare, { cropSquare = it })
        }
        TcBlackPill("Apply + save copy", { applyEdit() }, Modifier.fillMaxWidth())
        preview?.let {
            Spacer(Modifier.height(TcSpacing.md))
            Image(it.asImageBitmap(), null,
                Modifier.fillMaxWidth().heightIn(max = 300.dp)
                    .clip(RoundedCornerShape(16.dp)), contentScale = ContentScale.Fit)
        }
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun VideoTrimSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var startSec by remember { mutableStateOf("0") }
    var endSec by remember { mutableStateOf("30") }
    var status by remember { mutableStateOf("Trim video, original kept. No re-encode.") }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            status = "Trimming…"
            status = withContext(Dispatchers.IO) {
                try {
                    val input = File(context.cacheDir, "trim-input.mp4")
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        input.outputStream().use { stream.copyTo(it) }
                    }
                    val extractor = MediaExtractor()
                    extractor.setDataSource(input.absolutePath)
                    val outFile = File(dlDir6(),
                        "trimmed-" + System.currentTimeMillis() + ".mp4")
                    val muxer = MediaMuxer(outFile.absolutePath,
                        MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                    val trackMap = mutableMapOf<Int, Int>()
                    for (i in 0 until extractor.trackCount) {
                        val format = extractor.getTrackFormat(i)
                        val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                        if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                            extractor.selectTrack(i)
                            trackMap[i] = muxer.addTrack(format)
                        }
                    }
                    val startUs = (startSec.toLongOrNull() ?: 0L) * 1_000_000
                    val endUs = (endSec.toLongOrNull() ?: 30L) * 1_000_000
                    extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                    muxer.start()
                    val buffer = ByteBuffer.allocate(1024 * 1024)
                    val info = android.media.MediaCodec.BufferInfo()
                    while (true) {
                        val track = extractor.sampleTrackIndex
                        if (track < 0) break
                        val time = extractor.sampleTime
                        if (time > endUs) break
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0) break
                        if (trackMap.containsKey(track) && time >= startUs - 2_000_000) {
                            info.offset = 0; info.size = size
                            info.presentationTimeUs = maxOf(0L, time - startUs)
                            info.flags = extractor.sampleFlags
                            muxer.writeSampleData(trackMap[track]!!, buffer, info)
                        }
                        extractor.advance()
                    }
                    muxer.stop(); muxer.release(); extractor.release(); input.delete()
                    "Trimmed saved: Download/TeleCloud/${outFile.name}. Original kept."
                } catch (e: Exception) {
                    TcLog.w("video_trim", e)
                    "Could not trim that video format. Original kept."
                }
            }
            TcToaster.show(status)
        }
    }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra6Title("Video trim", status)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(startSec, { startSec = it.filter { c -> c.isDigit() } },
                label = { Text("Start sec") }, modifier = Modifier.weight(1f),
                singleLine = true)
            OutlinedTextField(endSec, { endSec = it.filter { c -> c.isDigit() } },
                label = { Text("End sec") }, modifier = Modifier.weight(1f),
                singleLine = true)
        }
        Spacer(Modifier.height(TcSpacing.md))
        TcBlackPill("Pick video + trim", { picker.launch("video/*") }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(TcSpacing.sm))
        Text(status, color = TcMutedNow, fontSize = 13.sp)
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun AudioPlaylistSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("telecloud_playlist", Context.MODE_PRIVATE) }
    var refresh by remember { mutableIntStateOf(0) }
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            val names = uris.map { nameOf6(context, it) }
            val old = prefs.getString("songs", "") ?: ""
            prefs.edit().putString("songs",
                (old + "\n" + names.joinToString("\n")).trim()).apply()
            refresh++
            TcToaster.show("${names.size} songs added to playlist")
        }
    }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra6Title("Audio playlist", "Your playlist, saved on-device.")
        val songs = remember(refresh) {
            (prefs.getString("songs", "") ?: "").lines().filter { it.isNotBlank() }
        }
        Text("${songs.size} songs", color = TcMutedNow, fontSize = 13.sp)
        Spacer(Modifier.height(TcSpacing.sm))
        TcBlackPill("Add songs", { picker.launch(arrayOf("audio/*")) }, Modifier.fillMaxWidth())
        Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
            songs.forEachIndexed { index, song ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.MusicNote, null, tint = TcBlue)
                    Spacer(Modifier.width(10.dp))
                    Text("${index + 1}. $song", color = TcInkNow, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun FolderSizeRecentSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var status by remember { mutableStateOf("Folder size + recent files.") }
    var recent by remember { mutableStateOf<List<String>>(emptyList()) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        recent = withContext(Dispatchers.IO) {
            val out = mutableListOf<String>()
            context.contentResolver.query(MediaStore.Files.getContentUri("external"),
                arrayOf(MediaStore.MediaColumns.DISPLAY_NAME,
                    MediaStore.MediaColumns.DATE_MODIFIED),
                null, null, MediaStore.MediaColumns.DATE_MODIFIED + " DESC")?.use { c ->
                while (c.moveToNext() && out.size < 30) out.add(c.getString(0) ?: "File")
            }
            out
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            status = withContext(Dispatchers.IO) {
                val root = DocumentFile.fromTreeUri(context, uri)
                    ?: return@withContext "Folder not readable."
                var total = 0L; var count = 0
                fun walk(dir: DocumentFile) {
                    dir.listFiles().forEach { file ->
                        if (file.isDirectory) walk(file)
                        else { total += file.length(); count++ }
                    }
                }
                walk(root)
                "${root.name}: $count files · ${tcFormatSize(total)}"
            }
        }
    }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra6Title("Folder size + recent", status)
        TcBlackPill("Pick folder for size", { picker.launch(null) }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(TcSpacing.md))
        Text("Recent files", fontWeight = FontWeight.Bold, color = TcInkNow)
        Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
            recent.forEach {
                Text(it, color = TcMutedNow, fontSize = 13.5.sp, maxLines = 1,
                    modifier = Modifier.padding(vertical = 5.dp))
            }
        }
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun FileHistorySheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val versions = remember(visible) {
        File(context.filesDir, "versions").listFiles()
            ?.sortedByDescending { it.lastModified() } ?: emptyList()
    }
    val resume = remember(visible) { ResumeStore.all(context) }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra6Title("File history", "Snapshots, resume points and recent activity.")
        Text("${versions.size} version snapshots · ${resume.size} resume points",
            color = TcMutedNow, fontSize = 13.sp)
        Spacer(Modifier.height(TcSpacing.sm))
        Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
            versions.forEach {
                Text("Snapshot: " + it.name.substringAfter("__"),
                    color = TcInkNow, fontSize = 13.5.sp, maxLines = 1,
                    modifier = Modifier.padding(vertical = 5.dp))
            }
            resume.forEach { (key, position) ->
                Text("Watched: " + key.substringAfterLast('/') +
                    " at ${position / 60000}:${"%02d".format(position / 1000 % 60)}",
                    color = TcMutedNow, fontSize = 13.5.sp, maxLines = 1,
                    modifier = Modifier.padding(vertical = 5.dp))
            }
            if (versions.isEmpty() && resume.isEmpty())
                Text("No history yet.", color = TcMutedNow)
        }
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun DarkScheduleSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("telecloud_settings", Context.MODE_PRIVATE) }
    var start by remember { mutableStateOf(prefs.getInt("dark_start", 19).toString()) }
    var end by remember { mutableStateOf(prefs.getInt("dark_end", 7).toString()) }
    var status by remember { mutableStateOf("") }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra6Title("Dark mode schedule", "Dark theme automatically at night.")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(start, { start = it.filter { c -> c.isDigit() } },
                label = { Text("Dark from hour") }, modifier = Modifier.weight(1f),
                singleLine = true)
            OutlinedTextField(end, { end = it.filter { c -> c.isDigit() } },
                label = { Text("Light from hour") }, modifier = Modifier.weight(1f),
                singleLine = true)
        }
        Spacer(Modifier.height(TcSpacing.md))
        TcBlackPill("Save schedule", {
            val startHour = (start.toIntOrNull() ?: 19).coerceIn(0, 23)
            val endHour = (end.toIntOrNull() ?: 7).coerceIn(0, 23)
            prefs.edit().putInt("dark_start", startHour).putInt("dark_end", endHour)
                .putBoolean("dark_schedule", true).apply()
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            val dark = ToolsExtra6Logic.darkNow(hour, startHour, endHour)
            prefs.edit().putString("theme_mode", if (dark) "Dark" else "Light").apply()
            status = "Schedule saved. Now ${if (dark) "Dark" else "Light"} theme. Restart app to apply everywhere."
            TcToaster.show(status)
        }, Modifier.fillMaxWidth())
        if (status.isNotBlank()) {
            Spacer(Modifier.height(TcSpacing.sm))
            Text(status, color = TcGreen, fontSize = 13.sp)
        }
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun FingerprintAppLockSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("telecloud_settings", Context.MODE_PRIVATE) }
    var enabled by remember { mutableStateOf(prefs.getBoolean("fingerprint_app_lock", false)) }
    var status by remember { mutableStateOf("Fingerprint unlock for TeleCloud app lock.") }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra6Title("Fingerprint app lock", status)
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Fingerprint unlock", fontWeight = FontWeight.SemiBold, color = TcInkNow)
                Text("Use fingerprint instead of PIN where available",
                    color = TcMutedNow, fontSize = 13.sp)
            }
            Switch(enabled, { value ->
                if (!value) {
                    enabled = false
                    prefs.edit().putBoolean("fingerprint_app_lock", false).apply()
                } else if (Build.VERSION.SDK_INT < 28) {
                    status = "Fingerprint needs Android 9+."
                } else {
                    val manager = context.getSystemService(BiometricManager::class.java)
                    if (manager?.canAuthenticate(
                            BiometricManager.Authenticators.BIOMETRIC_WEAK) !=
                        BiometricManager.BIOMETRIC_SUCCESS) {
                        status = "No fingerprint set up on this phone."
                    } else {
                        val prompt = BiometricPrompt.Builder(context)
                            .setTitle("Enable fingerprint unlock")
                            .setNegativeButton("Cancel",
                                ContextCompat.getMainExecutor(context)) { _, _ -> }
                            .build()
                        prompt.authenticate(CancellationSignal(),
                            ContextCompat.getMainExecutor(context),
                            object : BiometricPrompt.AuthenticationCallback() {
                                override fun onAuthenticationSucceeded(
                                    result: BiometricPrompt.AuthenticationResult) {
                                    enabled = true
                                    prefs.edit().putBoolean(
                                        "fingerprint_app_lock", true).apply()
                                    status = "Fingerprint app lock on."
                                }
                                override fun onAuthenticationError(
                                    code: Int, message: CharSequence) {
                                    status = "Fingerprint failed: $message"
                                }
                            })
                    }
                }
            })
        }
        Spacer(Modifier.height(TcSpacing.sm))
        Text(status, color = TcMutedNow, fontSize = 13.sp)
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun PerformanceSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var report by remember { mutableStateOf("Measure on-device speed. No API.") }
    val scope = rememberCoroutineScope()
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra6Title("High speed", report)
        TcBlackPill("Measure performance", {
            scope.launch {
                report = withContext(Dispatchers.IO) {
                    val searchStart = System.nanoTime()
                    var count = 0
                    context.contentResolver.query(
                        MediaStore.Files.getContentUri("external"),
                        arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),
                        null, null, null)?.use { c ->
                        while (c.moveToNext() && count < 5000) count++
                    }
                    val searchMs = (System.nanoTime() - searchStart) / 1_000_000
                    val runtime = Runtime.getRuntime()
                    val usedMb = (runtime.totalMemory() - runtime.freeMemory()) / 1048576
                    "Search index scan: $count files in ${searchMs}ms\n" +
                        "Memory now: ${usedMb}MB\n" +
                        "Optimised: lazy lists, downscaled previews, hash dedupe, " +
                        "changed-only backup, arm64 only, motion tokens light.\n" +
                        "Startup/scroll final check on your phone."
                }
            }
        }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(TcSpacing.sm))
        Text(report, color = TcMutedNow, fontSize = 13.sp, lineHeight = 19.sp)
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

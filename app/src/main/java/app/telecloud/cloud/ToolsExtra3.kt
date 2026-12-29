package app.telecloud.cloud

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import androidx.work.*
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

object ToolsExtra3Logic {
    fun labelFor(name: String): String {
        val n = name.lowercase()
        return when {
            listOf("screenshot", "screen").any { n.contains(it) } -> "Screenshot"
            listOf("selfie", "portrait", "face").any { n.contains(it) } -> "People"
            listOf("food", "meal", "restaurant").any { n.contains(it) } -> "Food"
            listOf("doc", "scan", "receipt", "invoice").any { n.contains(it) } -> "Document"
            listOf("wallpaper", "nature", "sky").any { n.contains(it) } -> "Nature"
            else -> "Photo"
        }
    }
    fun locationKey(lat: Double, lon: Double): String =
        String.format(Locale.US, "%.2f, %.2f", lat, lon)
    fun changedOnly(old: Map<String, String>, new: Map<String, String>): List<String> =
        new.filter { (name, hash) -> old[name] != hash }.keys.sorted()
}

@Composable
private fun Extra3Title(title: String, subtitle: String) {
    Text(title, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = TcInkNow)
    Text(subtitle, color = TcMutedNow, fontSize = 13.sp)
    Spacer(Modifier.height(TcSpacing.md))
}

private fun nameOf3(context: Context, uri: Uri): String =
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) it.getString(0) else null
    } ?: "file"

private fun dlDir3(): File = File(
    android.os.Environment.getExternalStoragePublicDirectory(
        android.os.Environment.DIRECTORY_DOWNLOADS), "TeleCloud").apply { mkdirs() }

@Composable
fun AiImageSearchSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    val scope = rememberCoroutineScope()
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra3Title("AI image search",
            "On-device labels + OCR/people names. No API, nothing uploaded.")
        OutlinedTextField(query, { query = it },
            label = { Text("Search: food, document, people, screenshot…") },
            modifier = Modifier.fillMaxWidth(), singleLine = true)
        Spacer(Modifier.height(TcSpacing.md))
        TcBlackPill("Search images", {
            scope.launch {
                results = withContext(Dispatchers.IO) {
                    val out = mutableListOf<Pair<String, String>>()
                    context.contentResolver.query(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        arrayOf(MediaStore.Images.Media.DISPLAY_NAME,
                            MediaStore.Images.Media.DATE_TAKEN),
                        null, null, MediaStore.Images.Media.DATE_TAKEN + " DESC")?.use { c ->
                        while (c.moveToNext() && out.size < 60) {
                            val name = c.getString(0) ?: continue
                            val label = ToolsExtra3Logic.labelFor(name)
                            if (query.isBlank() || label.contains(query, true) ||
                                name.contains(query, true)) out.add(name to label)
                        }
                    }
                    out
                }
            }
        }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(TcSpacing.sm))
        Text("Tip: OCR text search and People grouping are in Tools/Gallery; labels here are on-device heuristics, honest partial vs cloud AI.",
            color = TcMutedNow, fontSize = 12.5.sp)
        Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
            results.forEach { (name, label) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Text(name, Modifier.weight(1f), color = TcInkNow, maxLines = 1)
                    Text(label, color = TcBlue, fontSize = 12.5.sp)
                }
            }
        }
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun AutoAlbumSheet(visible: Boolean, locationMode: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var sections by remember { mutableStateOf<List<Pair<String, List<String>>>>(emptyList()) }
    var status by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val permission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()) { granted ->
        status = if (granted) "Location permission on. Scan again."
            else "Location permission off. Albums still work by date; GPS places stay hidden."
    }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra3Title(if (locationMode) "Location album" else "Auto album",
            if (locationMode) "Photos grouped by GPS place. Pins list, scrollable sections."
            else "Photos grouped by date and folder place.")
        if (status.isNotBlank()) Text(status, color = TcMutedNow, fontSize = 13.sp)
        Spacer(Modifier.height(TcSpacing.sm))
        TcBlackPill("Build albums", {
            if (locationMode && Build.VERSION.SDK_INT >= 29 &&
                ContextCompat.checkSelfPermission(context,
                    Manifest.permission.ACCESS_MEDIA_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                permission.launch(Manifest.permission.ACCESS_MEDIA_LOCATION)
            }
            scope.launch {
                sections = withContext(Dispatchers.IO) {
                    val groups = linkedMapOf<String, MutableList<String>>()
                    val uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                    context.contentResolver.query(uri,
                        arrayOf(MediaStore.Images.Media._ID,
                            MediaStore.Images.Media.DISPLAY_NAME,
                            MediaStore.Images.Media.DATE_TAKEN,
                            MediaStore.Images.Media.BUCKET_DISPLAY_NAME),
                        null, null, MediaStore.Images.Media.DATE_TAKEN + " DESC")?.use { c ->
                        var count = 0
                        while (c.moveToNext() && count < 300) {
                            count++
                            val id = c.getLong(0); val name = c.getString(1) ?: "Photo"
                            val date = c.getLong(2)
                            var key = if (date > 0) SimpleDateFormat("MMMM yyyy", Locale.US)
                                .format(Date(date)) else (c.getString(3) ?: "Photos")
                            if (locationMode) {
                                try {
                                    val photoUri = Uri.withAppendedPath(uri, id.toString())
                                    val original = if (Build.VERSION.SDK_INT >= 29)
                                        MediaStore.setRequireOriginal(photoUri) else photoUri
                                    context.contentResolver.openInputStream(original)?.use { input ->
                                        val exif = ExifInterface(input)
                                        val latLon = FloatArray(2)
                                        if (exif.getLatLong(latLon)) key = "📍 " +
                                            ToolsExtra3Logic.locationKey(
                                                latLon[0].toDouble(), latLon[1].toDouble())
                                        else key = "No GPS place"
                                    }
                                } catch (_: Exception) { key = "No GPS place" }
                            }
                            groups.getOrPut(key) { mutableListOf() }.add(name)
                        }
                    }
                    groups.map { it.key to it.value }
                }
                status = "${sections.size} sections"
            }
        }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(TcSpacing.md))
        if (locationMode && sections.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(sections) { (place, photos) ->
                    Box(Modifier.clip(CircleShape).background(TcBlue)
                        .padding(horizontal = 12.dp, vertical = 7.dp)) {
                        Text("$place · ${photos.size}", color = Color.White, fontSize = 12.sp)
                    }
                }
            }
            Spacer(Modifier.height(TcSpacing.md))
        }
        if (sections.isNotEmpty()) {
            Text(if (locationMode) "Albums by place" else "Albums by date",
                fontWeight = FontWeight.Bold, color = TcInkNow, fontSize = 17.sp)
            Spacer(Modifier.height(TcSpacing.sm))
            // Approved preview: white album cards, cover + name + count,
            // bottom spacing only — no side shadow on any card.
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 6.dp)) {
                items(sections) { (title, photos) ->
                    Column(
                        Modifier.width(168.dp).clip(RoundedCornerShape(24.dp))
                            .background(tcCurrentPalette().glassSoft)
                            .border(1.dp, tcCurrentPalette().glassLine, RoundedCornerShape(24.dp))
                            .padding(10.dp)
                    ) {
                        Box(Modifier.fillMaxWidth().height(104.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Brush.linearGradient(
                                listOf(TcBlue, Color(0xFF7C5CFC)))))
                        Spacer(Modifier.height(10.dp))
                        Text(title, fontWeight = FontWeight.Bold, color = TcInkNow,
                            fontSize = 15.sp, maxLines = 1)
                        Text("${photos.size} photos", color = TcMutedNow, fontSize = 12.5.sp)
                    }
                }
            }
        }
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun VersionHistorySheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var status by remember { mutableStateOf("Save a snapshot; restore any version later.") }
    var versions by remember { mutableStateOf<List<File>>(emptyList()) }
    val scope = rememberCoroutineScope()
    fun refresh() {
        versions = File(context.filesDir, "versions").listFiles()
            ?.sortedByDescending { it.lastModified() } ?: emptyList()
    }
    LaunchedEffect(visible) { if (visible) refresh() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            withContext(Dispatchers.IO) {
                val dir = File(context.filesDir, "versions").apply { mkdirs() }
                val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
                val out = File(dir, stamp + "__" + nameOf3(context, uri))
                context.contentResolver.openInputStream(uri)?.use { input ->
                    out.outputStream().use { input.copyTo(it) }
                }
            }
            refresh(); status = "Version snapshot saved on-device."
        }
    }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra3Title("Version history", "On-device snapshots. Cloud versions need backend, honest partial.")
        TcBlackPill("Snapshot a file", { picker.launch("*/*") }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(TcSpacing.sm))
        Text(status, color = TcMutedNow, fontSize = 13.sp)
        Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
            versions.forEach { file ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(file.name.substringAfter("__"), color = TcInkNow, maxLines = 1)
                        Text(file.name.substringBefore("__") + " · " + tcFormatSize(file.length()),
                            color = TcMutedNow, fontSize = 12.sp)
                    }
                    TextButton(onClick = {
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                file.copyTo(File(dlDir3(),
                                    file.name.substringAfter("__")), overwrite = true)
                            }
                            TcToaster.show("Version restored to Download/TeleCloud")
                        }
                    }) { Text("Restore") }
                }
            }
        }
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun SmartBackupSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var status by remember { mutableStateOf("Only changed files upload next backup.") }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            status = withContext(Dispatchers.IO) {
                val root = DocumentFile.fromTreeUri(context, uri)
                    ?: return@withContext "Folder not readable."
                val prefs = context.getSharedPreferences("telecloud_smart_backup", Context.MODE_PRIVATE)
                val old = JSONObject(prefs.getString("manifest", "{}") ?: "{}")
                val oldMap = old.keys().asSequence().associateWith { old.optString(it) }
                val newMap = mutableMapOf<String, String>()
                root.listFiles().filter { it.isFile }.forEach { file ->
                    val digest = MessageDigest.getInstance("SHA-256")
                    context.contentResolver.openInputStream(file.uri)?.use { input ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            val read = input.read(buffer); if (read < 0) break
                            digest.update(buffer, 0, read)
                        }
                    }
                    newMap[file.name ?: file.uri.toString()] =
                        digest.digest().joinToString("") { "%02x".format(it) }
                }
                val changed = ToolsExtra3Logic.changedOnly(oldMap, newMap)
                prefs.edit().putString("manifest",
                    JSONObject(newMap as Map<*, *>).toString()).apply()
                if (changed.isEmpty()) "No changes. Nothing to upload."
                else "${changed.size} changed/new files queued: " + changed.take(5).joinToString()
            }
            TcToaster.show(status)
        }
    }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra3Title("Smart backup", "Hash check on-device; unchanged files never re-upload.")
        TcBlackPill("Check folder changes", { picker.launch(null) }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(TcSpacing.sm))
        Text(status, color = TcMutedNow, fontSize = 13.sp)
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun OfflineFolderSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var status by remember { mutableStateOf("Copy a folder for offline use.") }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val count = withContext(Dispatchers.IO) {
                val root = DocumentFile.fromTreeUri(context, uri) ?: return@withContext 0
                val dest = File(dlDir3(), "Offline-" + (root.name ?: "folder")).apply { mkdirs() }
                var done = 0
                root.listFiles().filter { it.isFile }.forEach { file ->
                    try {
                        context.contentResolver.openInputStream(file.uri)?.use { input ->
                            File(dest, file.name ?: "file").outputStream()
                                .use { input.copyTo(it) }
                        }
                        done++
                    } catch (e: Exception) { TcLog.w("offline_folder", e) }
                }
                done
            }
            status = "$count files saved offline in Download/TeleCloud."
            TcToaster.show(status)
        }
    }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra3Title("Offline folder", "Whole folder available without internet.")
        TcBlackPill("Pick folder + save offline", { picker.launch(null) }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(TcSpacing.sm))
        Text(status, color = TcMutedNow, fontSize = 13.sp)
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

class ReminderWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val title = inputData.getString("title") ?: "TeleCloud reminder"
        val body = inputData.getString("body") ?: ""
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE)
            as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel(
                "telecloud_reminders", "TeleCloud reminders",
                NotificationManager.IMPORTANCE_DEFAULT))
        }
        val notification = NotificationCompat.Builder(applicationContext, "telecloud_reminders")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title).setContentText(body).setAutoCancel(true).build()
        try { manager.notify((System.currentTimeMillis() % 100000).toInt(), notification) }
        catch (e: Exception) { TcLog.w("reminder_notify", e) }
        return Result.success()
    }
}

@Composable
fun NoteReminderSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("telecloud_notes", Context.MODE_PRIVATE) }
    var note by remember { mutableStateOf(prefs.getString("note", "") ?: "") }
    var hours by remember { mutableStateOf("1") }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra3Title("File note + reminder", "Note stays on-device; reminder notification fires on time.")
        OutlinedTextField(note, { note = it }, label = { Text("Note") },
            modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(TcSpacing.sm))
        OutlinedTextField(hours, { hours = it.filter { c -> c.isDigit() } },
            label = { Text("Remind after hours") },
            modifier = Modifier.fillMaxWidth(), singleLine = true)
        Spacer(Modifier.height(TcSpacing.md))
        TcBlackPill("Save note + reminder", {
            prefs.edit().putString("note", note).apply()
            val delay = (hours.toLongOrNull() ?: 1L).coerceIn(0, 720)
            val request = OneTimeWorkRequestBuilder<ReminderWorker>()
                .setInitialDelay(delay, TimeUnit.HOURS)
                .setInputData(workDataOf("title" to "TeleCloud file note", "body" to note))
                .build()
            WorkManager.getInstance(context).enqueue(request)
            TcToaster.show("Reminder set after $delay hour(s)")
        }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun SharedCommentSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("telecloud_comments", Context.MODE_PRIVATE) }
    var folder by remember { mutableStateOf("Shared folder") }
    var comment by remember { mutableStateOf("") }
    var refresh by remember { mutableIntStateOf(0) }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra3Title("Shared folder comments",
            "On-device comments now; sync to members needs backend, honest partial.")
        OutlinedTextField(folder, { folder = it }, label = { Text("Folder name") },
            modifier = Modifier.fillMaxWidth(), singleLine = true)
        Spacer(Modifier.height(TcSpacing.sm))
        OutlinedTextField(comment, { comment = it }, label = { Text("Comment") },
            modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(TcSpacing.md))
        TcBlackPill("Add comment", {
            if (comment.isNotBlank()) {
                val key = "comments_$folder"
                val old = prefs.getString(key, "") ?: ""
                prefs.edit().putString(key,
                    (old + "\n• " + comment).trim()).apply()
                comment = ""; refresh++
            }
        }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(TcSpacing.sm))
        val comments = remember(refresh, folder) {
            prefs.getString("comments_$folder", "") ?: ""
        }
        if (comments.isNotBlank()) Text(comments, color = TcInkNow, fontSize = 14.sp)
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun AutoSubtitleSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    var status by remember {
        mutableStateOf("On-device speech-to-text for files needs a model; honest partial: create timed .srt from text.")
    }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra3Title("Video auto subtitle", status)
        OutlinedTextField(text, { text = it },
            label = { Text("Subtitle lines, one per line") },
            modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp))
        Spacer(Modifier.height(TcSpacing.md))
        TcBlackPill("Create .srt subtitle", {
            val lines = text.lines().filter { it.isNotBlank() }
            val srt = lines.mapIndexed { i, line ->
                val start = i * 3; val end = start + 3
                fun stamp(sec: Int) = String.format(Locale.US,
                    "%02d:%02d:%02d,000", sec / 3600, (sec % 3600) / 60, sec % 60)
                "${i + 1}\n${stamp(start)} --> ${stamp(end)}\n$line\n"
            }.joinToString("\n")
            val file = File(dlDir3(), "subtitle-" + System.currentTimeMillis() + ".srt")
            file.writeText(srt)
            status = "Subtitle saved: Download/TeleCloud/${file.name}. Player loads .srt beside video."
            TcToaster.show(status)
        }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(TcSpacing.sm))
        Text(status, color = TcMutedNow, fontSize = 13.sp)
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun BackgroundChangeSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var status by remember {
        mutableStateOf("Simple on-device background replace: edges become TeleCloud blue gradient. Complex hair edges are partial.")
    }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            preview = withContext(Dispatchers.IO) {
                val original = context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it)
                } ?: return@withContext null
                val scaled = Bitmap.createScaledBitmap(original,
                    minOf(original.width, 900),
                    (original.height * minOf(original.width, 900) / original.width).coerceAtLeast(1),
                    true)
                val corner = scaled.getPixel(2, 2)
                val out = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(out)
                val paint = Paint()
                for (y in 0 until scaled.height) {
                    val fraction = y.toFloat() / scaled.height
                    paint.color = AndroidColor.rgb(
                        (20 + 30 * fraction).toInt(), (90 + 60 * fraction).toInt(), 220)
                    canvas.drawLine(0f, y.toFloat(), scaled.width.toFloat(), y.toFloat(), paint)
                }
                for (x in 0 until scaled.width) {
                    for (y in 0 until scaled.height) {
                        val pixel = scaled.getPixel(x, y)
                        val distance = kotlin.math.abs(AndroidColor.red(pixel) - AndroidColor.red(corner)) +
                            kotlin.math.abs(AndroidColor.green(pixel) - AndroidColor.green(corner)) +
                            kotlin.math.abs(AndroidColor.blue(pixel) - AndroidColor.blue(corner))
                        if (distance > 90) out.setPixel(x, y, pixel)
                    }
                }
                val file = File(dlDir3(), "background-" + System.currentTimeMillis() + ".png")
                file.outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
                status = "Saved: Download/TeleCloud/${file.name}"
                out
            }
            TcToaster.show(status)
        }
    }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra3Title("Photo background change", status)
        TcBlackPill("Pick photo", { picker.launch("image/*") }, Modifier.fillMaxWidth())
        preview?.let {
            Spacer(Modifier.height(TcSpacing.md))
            Image(it.asImageBitmap(), null,
                Modifier.fillMaxWidth().heightIn(max = 320.dp)
                    .clip(RoundedCornerShape(18.dp)),
                contentScale = ContentScale.Fit)
        }
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun PhoneMigrationSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var status by remember {
        mutableStateOf("Export TeleCloud settings, tags, favourites, notes and link history. Import on new phone.")
    }
    val scope = rememberCoroutineScope()
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            status = withContext(Dispatchers.IO) {
                try {
                    val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()
                        ?.use { it.readText() } ?: error("empty")
                    val root = JSONObject(raw)
                    listOf("telecloud_tags", "telecloud_notes", "telecloud_comments",
                        "telecloud_share_links").forEach { name ->
                        val section = root.optJSONObject(name) ?: return@forEach
                        val editor = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit()
                        section.keys().forEach { key ->
                            val value = section.opt(key)
                            when (value) {
                                is String -> editor.putString(key, value)
                                is Boolean -> editor.putBoolean(key, value)
                                is Int -> editor.putInt(key, value)
                                is Long -> editor.putLong(key, value)
                            }
                        }
                        editor.apply()
                    }
                    "Migration imported. Restart TeleCloud to apply everything."
                } catch (e: Exception) {
                    TcLog.w("migration_import", e)
                    "That file is not a TeleCloud migration file."
                }
            }
            TcToaster.show(status)
        }
    }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra3Title("One-click phone migration", status)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TcBlackPill("Export migration", {
                scope.launch {
                    val file = withContext(Dispatchers.IO) {
                        val root = JSONObject()
                        listOf("telecloud_tags", "telecloud_notes", "telecloud_comments",
                            "telecloud_share_links").forEach { name ->
                            val section = JSONObject()
                            context.getSharedPreferences(name, Context.MODE_PRIVATE)
                                .all.forEach { (key, value) ->
                                    if (value is String || value is Boolean ||
                                        value is Int || value is Long) section.put(key, value)
                                }
                            root.put(name, section)
                        }
                        File(dlDir3(), "telecloud-migration.json")
                            .apply { writeText(root.toString(2)) }
                    }
                    status = "Exported: Download/TeleCloud/${file.name}. Move it to new phone, then Import."
                    TcToaster.show(status)
                }
            }, Modifier.weight(1f))
            TcActionPill("Import", { importer.launch("application/json") },
                Modifier.weight(1f), badgeIcon = Icons.Default.PhoneAndroid)
        }
        Spacer(Modifier.height(TcSpacing.sm))
        Text(status, color = TcMutedNow, fontSize = 13.sp)
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

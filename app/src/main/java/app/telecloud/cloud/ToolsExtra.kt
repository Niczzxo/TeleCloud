package app.telecloud.cloud

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.documentfile.provider.DocumentFile
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom

object ToolsExtraLogic {
    fun categoryFor(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "jpg","jpeg","png","gif","webp","heic","bmp" -> "Images"
        "mp4","mkv","mov","avi","webm","3gp" -> "Videos"
        "mp3","wav","flac","ogg","m4a","aac" -> "Audio"
        "pdf","doc","docx","txt","md","xls","xlsx","ppt","pptx","csv" -> "Documents"
        "zip","7z","rar","tar","gz","xz","bz2" -> "Archives"
        "apk" -> "Apps"
        else -> "Others"
    }
    fun snippet(text: String, query: String): String? {
        val i = text.lowercase().indexOf(query.lowercase())
        if (i < 0) return null
        val start = maxOf(0, i - 60); val end = minOf(text.length, i + query.length + 90)
        return (if (start > 0) "…" else "") + text.substring(start, end).replace('\n', ' ') +
            (if (end < text.length) "…" else "")
    }
    fun localIp(): String? = try {
        NetworkInterface.getNetworkInterfaces().toList()
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { it is Inet4Address && !it.isLoopbackAddress }?.hostAddress
    } catch (_: Exception) { null }
}

@Composable
private fun ExtraTitle(title: String, subtitle: String) {
    Text(title, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = TcInkNow)
    Text(subtitle, color = TcMutedNow, fontSize = 13.sp)
    Spacer(Modifier.height(TcSpacing.md))
}

@Composable
fun SpaceCleanerSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var status by remember { mutableStateOf("Scan large media and app cache.") }
    var large by remember { mutableStateOf<List<Pair<String, Long>>>(emptyList()) }
    val scope = rememberCoroutineScope()
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        ExtraTitle("Space cleaner", "Large files first. Nothing deletes without you.")
        Text(status, color = TcMutedNow, fontSize = 13.sp)
        Spacer(Modifier.height(TcSpacing.md))
        large.take(12).forEach { (name, size) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text(name, Modifier.weight(1f), color = TcInkNow, maxLines = 1)
                Text(tcFormatSize(size), color = TcMutedNow)
            }
        }
        Spacer(Modifier.height(TcSpacing.md))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TcBlackPill("Scan large files", {
                scope.launch {
                    status = "Scanning…"
                    large = withContext(Dispatchers.IO) {
                        val out = mutableListOf<Pair<String, Long>>()
                        val uri = MediaStore.Files.getContentUri("external")
                        context.contentResolver.query(uri,
                            arrayOf(MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE),
                            MediaStore.MediaColumns.SIZE + " > ?", arrayOf((50L*1024*1024).toString()),
                            MediaStore.MediaColumns.SIZE + " DESC")?.use { c ->
                            while (c.moveToNext() && out.size < 100)
                                out.add((c.getString(0) ?: "File") to c.getLong(1))
                        }
                        out
                    }
                    status = "${large.size} large files · ${tcFormatSize(large.sumOf { it.second })} total. Use Large files / Duplicates to clean safely."
                }
            }, Modifier.weight(1f))
            TcActionPill("Clear cache", {
                scope.launch {
                    val bytes = withContext(Dispatchers.IO) {
                        val size = context.cacheDir.walkTopDown().sumOf { if (it.isFile) it.length() else 0L }
                        context.cacheDir.deleteRecursively(); size
                    }
                    status = "Cache cleared: ${tcFormatSize(bytes)} freed."
                    TcToaster.show(status)
                }
            }, Modifier.weight(1f), badgeIcon = Icons.Default.CleaningServices)
        }
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun OfflineSavedSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var files by remember { mutableStateOf<List<File>>(emptyList()) }
    LaunchedEffect(visible) {
        if (visible) files = withContext(Dispatchers.IO) {
            listOf(
                File(android.os.Environment.getExternalStoragePublicDirectory(
                    android.os.Environment.DIRECTORY_DOWNLOADS), "TeleCloud"),
                File(android.os.Environment.getExternalStoragePublicDirectory(
                    android.os.Environment.DIRECTORY_PICTURES), "TeleCloud"),
                context.getExternalFilesDir(null)
            ).filterNotNull().flatMap { dir ->
                if (dir.exists()) dir.walkTopDown().filter { it.isFile }.toList() else emptyList()
            }.sortedByDescending { it.lastModified() }.take(100)
        }
    }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        ExtraTitle("Offline saved", "Downloaded TeleCloud files available without internet.")
        if (files.isEmpty()) Text("No offline files yet. Download a cloud file or save a QR image.",
            color = TcMutedNow)
        Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
            files.forEach { file ->
                Row(Modifier.fillMaxWidth().padding(vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.OfflinePin, null, tint = TcBlue)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(file.name, color = TcInkNow, maxLines = 1)
                        Text(tcFormatSize(file.length()), color = TcMutedNow, fontSize = 12.sp)
                    }
                }
            }
        }
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun OcrSheet(visible: Boolean, documentScanner: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun recognize(image: InputImage) {
        busy = true
        val recognizer = try {
            if (!ensureMlKit(context)) throw IllegalStateException("mlkit"); TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        } catch (e: Exception) {
            busy = false; TcLog.w("ocr_client", e)
            text = "Text recognition is not available on this phone."; return
        }
        recognizer
            .process(image)
            .addOnSuccessListener { busy = false; text = it.text.ifBlank { "No text found." } }
            .addOnFailureListener { busy = false; TcLog.w("ocr", it)
                text = "Text recognition failed. Try a clearer image." }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) try { recognize(InputImage.fromFilePath(context, uri)) }
            catch (e: Exception) { TcLog.w("ocr_image", e); TcToaster.show("Could not open that image.") }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap: Bitmap? ->
        if (bitmap != null) recognize(InputImage.fromBitmap(bitmap, 0))
    }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        ExtraTitle(if (documentScanner) "Document scanner" else "Image text search",
            "OCR runs on this phone. Search or copy the extracted text.")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TcBlackPill(if (documentScanner) "Scan document" else "Pick image",
                { if (documentScanner) camera.launch(null) else picker.launch("image/*") },
                Modifier.weight(1f), loading = busy)
            TcActionPill("Gallery", { picker.launch("image/*") },
                Modifier.weight(1f), badgeIcon = Icons.Default.PhotoLibrary)
        }
        Spacer(Modifier.height(TcSpacing.md))
        OutlinedTextField(query, { query = it }, label = { Text("Search in text") },
            modifier = Modifier.fillMaxWidth(), singleLine = true)
        if (query.isNotBlank() && text.isNotBlank()) {
            Spacer(Modifier.height(TcSpacing.sm))
            Text(ToolsExtraLogic.snippet(text, query) ?: "Not found in this image.",
                color = TcBlue, fontSize = 13.sp)
        }
        if (text.isNotBlank()) {
            Spacer(Modifier.height(TcSpacing.md))
            Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())
                .clip(RoundedCornerShape(16.dp)).background(TcSkeletonNow)
                .padding(TcSpacing.md)) {
                Text(text, color = TcInkNow, fontSize = 14.sp)
            }
            Spacer(Modifier.height(TcSpacing.md))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TcActionPill("Copy text", {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE)
                        as android.content.ClipboardManager
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("OCR text", text))
                    TcToaster.show("Text copied")
                }, Modifier.weight(1f), badgeIcon = Icons.Default.ContentCopy)
                TcActionPill("Save .txt", {
                    try {
                        val dir = File(android.os.Environment.getExternalStoragePublicDirectory(
                            android.os.Environment.DIRECTORY_DOWNLOADS), "TeleCloud")
                        dir.mkdirs()
                        File(dir, "scan-" + System.currentTimeMillis() + ".txt").writeText(text)
                        TcToaster.show("Saved to Download/TeleCloud")
                    } catch (e: Exception) { TcLog.w("ocr_save", e); TcToaster.show("Could not save text.") }
                }, Modifier.weight(1f), badgeIcon = Icons.Default.Save)
            }
        }
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun DocumentSearchSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var status by remember { mutableStateOf("Pick text documents, then search inside them.") }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        if (query.isBlank()) { status = "Type a search word first, then pick documents."; return@rememberLauncherForActivityResult }
        scope.launch {
            status = "Searching ${uris.size} documents…"
            results = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    val name = context.contentResolver.query(uri,
                        arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                        if (it.moveToFirst()) it.getString(0) else null
                    } ?: "Document"
                    val content = try {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()
                            ?.use { it.readText().take(2_000_000) } ?: ""
                    } catch (_: Exception) { "" }
                    ToolsExtraLogic.snippet(content, query)?.let { name to it }
                }
            }
            status = if (results.isEmpty()) "No matches. Binary PDF/Office content needs OCR scanner."
                else "${results.size} documents match."
        }
    }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        ExtraTitle("Document content search", "Search inside TXT, MD, CSV, JSON and log files.")
        OutlinedTextField(query, { query = it }, label = { Text("Search word") },
            modifier = Modifier.fillMaxWidth(), singleLine = true)
        Spacer(Modifier.height(TcSpacing.md))
        TcBlackPill("Pick documents", { picker.launch(arrayOf("text/*", "application/json")) },
            Modifier.fillMaxWidth())
        Spacer(Modifier.height(TcSpacing.sm))
        Text(status, color = TcMutedNow, fontSize = 13.sp)
        Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
            results.forEach { (name, snippet) ->
                Column(Modifier.padding(vertical = 8.dp)) {
                    Text(name, fontWeight = FontWeight.SemiBold, color = TcInkNow)
                    Text(snippet, color = TcMutedNow, fontSize = 13.sp)
                }
            }
        }
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun OrganiseSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var status by remember { mutableStateOf("Pick a folder. Files move into type folders; undo anytime.") }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            status = "Organising…"
            val moved = withContext(Dispatchers.IO) {
                val root = DocumentFile.fromTreeUri(context, uri) ?: return@withContext 0
                val record = JSONArray()
                var count = 0
                root.listFiles().filter { it.isFile }.forEach { file ->
                    val name = file.name ?: return@forEach
                    val category = ToolsExtraLogic.categoryFor(name)
                    val destDir = root.findFile(category)?.takeIf { it.isDirectory }
                        ?: root.createDirectory(category) ?: return@forEach
                    val dest = destDir.createFile(file.type ?: "application/octet-stream", name)
                        ?: return@forEach
                    try {
                        context.contentResolver.openInputStream(file.uri)?.use { input ->
                            context.contentResolver.openOutputStream(dest.uri)?.use { input.copyTo(it) }
                        } ?: error("read")
                        record.put(JSONObject().put("from", file.uri.toString())
                            .put("to", dest.uri.toString()).put("name", name)
                            .put("root", uri.toString()))
                        file.delete(); count++
                    } catch (e: Exception) { TcLog.w("organise_move", e); dest.delete() }
                }
                context.getSharedPreferences("telecloud_organise", Context.MODE_PRIVATE)
                    .edit().putString("last", record.toString()).apply()
                count
            }
            status = "$moved files organised. Undo is ready."
            TcToaster.show(status)
        }
    }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        ExtraTitle("One-tap organise", "Images, Videos, Audio, Documents, Archives, Apps, Others.")
        Text(status, color = TcMutedNow, fontSize = 13.sp)
        Spacer(Modifier.height(TcSpacing.md))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TcBlackPill("Pick folder + organise", { picker.launch(null) }, Modifier.weight(1f))
            TcActionPill("Undo", {
                scope.launch {
                    val restored = withContext(Dispatchers.IO) {
                        val raw = context.getSharedPreferences("telecloud_organise", Context.MODE_PRIVATE)
                            .getString("last", "[]") ?: "[]"
                        val array = JSONArray(raw); var count = 0
                        for (i in 0 until array.length()) {
                            val item = array.optJSONObject(i) ?: continue
                            val root = DocumentFile.fromTreeUri(context, Uri.parse(item.optString("root")))
                                ?: continue
                            val moved = DocumentFile.fromSingleUri(context, Uri.parse(item.optString("to")))
                                ?: continue
                            val back = root.createFile(moved.type ?: "application/octet-stream",
                                item.optString("name")) ?: continue
                            try {
                                context.contentResolver.openInputStream(moved.uri)?.use { input ->
                                    context.contentResolver.openOutputStream(back.uri)?.use { input.copyTo(it) }
                                }
                                moved.delete(); count++
                            } catch (e: Exception) { TcLog.w("organise_undo", e); back.delete() }
                        }
                        context.getSharedPreferences("telecloud_organise", Context.MODE_PRIVATE)
                            .edit().remove("last").apply()
                        count
                    }
                    status = "$restored files moved back."
                    TcToaster.show(status)
                }
            }, Modifier.weight(1f), badgeIcon = Icons.Default.Undo)
        }
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun WifiTransferSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var running by remember { mutableStateOf(false) }
    var url by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Same WiFi only. Link has a secret token; stop when done.") }
    var picked by remember { mutableStateOf<List<Uri>>(emptyList()) }
    val scope = rememberCoroutineScope()
    var serverJob by remember { mutableStateOf<Job?>(null) }
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()) { picked = it }
    DisposableEffect(visible) {
        onDispose { serverJob?.cancel(); running = false }
    }
    TcBottomSheet(visible = visible, onDismiss = { serverJob?.cancel(); running = false; onDismiss() }) {
        ExtraTitle("WiFi phone ↔ PC transfer", "Open the link on PC browser to download picked files.")
        Text(status, color = TcMutedNow, fontSize = 13.sp)
        if (url.isNotBlank()) {
            Spacer(Modifier.height(TcSpacing.md))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TcQrCode(url, Modifier.size(200.dp))
            }
            Spacer(Modifier.height(TcSpacing.sm))
            Text(url, color = TcBlue, fontSize = 13.sp)
        }
        Spacer(Modifier.height(TcSpacing.md))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TcActionPill("Pick files (${picked.size})", { picker.launch(arrayOf("*/*")) },
                Modifier.weight(1f), badgeIcon = Icons.Default.FileOpen)
            TcBlackPill(if (running) "Stop server" else "Start server", {
                if (running) {
                    serverJob?.cancel(); running = false; url = ""; status = "Server stopped."
                } else {
                    val ip = ToolsExtraLogic.localIp()
                    if (ip == null) { status = "Connect to WiFi first."; return@TcBlackPill }
                    val token = ByteArray(9).also { SecureRandom().nextBytes(it) }
                        .joinToString("") { "%02x".format(it) }
                    url = "http://$ip:8765/$token/"
                    running = true; status = "Server running on same WiFi."
                    serverJob = scope.launch(Dispatchers.IO) {
                        try { serveWifi(context, token, picked) }
                        catch (e: Exception) { if (e !is CancellationException) TcLog.w("wifi_transfer", e) }
                    }
                }
            }, Modifier.weight(1f))
        }
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

private suspend fun serveWifi(context: Context, token: String, files: List<Uri>) {
    val server = ServerSocket(8765)
    try {
        while (currentCoroutineContext().isActive) {
            val socket = try { server.accept() } catch (_: Exception) { break }
            try { handleWifiClient(context, token, files, socket) }
            catch (e: Exception) { TcLog.w("wifi_client", e) }
            finally { try { socket.close() } catch (_: Exception) {} }
        }
    } finally { try { server.close() } catch (_: Exception) {} }
}

private fun handleWifiClient(context: Context, token: String, files: List<Uri>, socket: Socket) {
    val reader = socket.getInputStream().bufferedReader()
    val request = reader.readLine() ?: return
    val path = request.split(" ").getOrNull(1) ?: return
    val out = socket.getOutputStream()
    fun send(status: String, type: String, body: ByteArray) {
        out.write(("HTTP/1.1 $status\r\nContent-Type: $type\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n")
            .toByteArray()); out.write(body); out.flush()
    }
    if (!path.startsWith("/$token")) { send("403 Forbidden", "text/plain", "Forbidden".toByteArray()); return }
    val index = path.substringAfterLast('/').toIntOrNull()
    if (index != null && files.getOrNull(index) != null) {
        val uri = files[index]
        val name = context.contentResolver.query(uri,
            arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: "file-$index"
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: ByteArray(0)
        out.write(("HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\n" +
            "Content-Disposition: attachment; filename=\"$name\"\r\n" +
            "Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n").toByteArray())
        out.write(bytes); out.flush(); return
    }
    val links = files.mapIndexed { i, uri ->
        val name = context.contentResolver.query(uri,
            arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: "File ${i + 1}"
        "<li><a href=\"/$token/$i\">$name</a></li>"
    }.joinToString("")
    send("200 OK", "text/html; charset=utf-8",
        ("<html><body style='font-family:sans-serif'><h2>TeleCloud WiFi transfer</h2>" +
            "<p>Tap a file to download.</p><ul>$links</ul></body></html>").toByteArray())
}

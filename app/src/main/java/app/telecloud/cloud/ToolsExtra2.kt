package app.telecloud.cloud

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfDocument
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.*
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.EncryptionMethod
import java.io.File
import java.nio.ByteBuffer

object ToolsExtra2Logic {
    fun batchName(prefix: String, index: Int, original: String): String {
        val ext = original.substringAfterLast('.', "")
        val base = prefix.ifBlank { "file" } + "-" + (index + 1).toString().padStart(3, '0')
        return if (ext.isBlank() || ext == original) base else "$base.$ext"
    }
    fun chartFractions(values: List<Long>): List<Float> {
        val total = values.sum().coerceAtLeast(1L).toFloat()
        return values.map { it / total }
    }
}

@Composable
private fun Extra2Title(title: String, subtitle: String) {
    Text(title, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = TcInkNow)
    Text(subtitle, color = TcMutedNow, fontSize = 13.sp)
    Spacer(Modifier.height(TcSpacing.md))
}

private fun displayName(context: Context, uri: Uri): String =
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) it.getString(0) else null
    } ?: "file"

private fun downloadDir(): File = File(
    android.os.Environment.getExternalStoragePublicDirectory(
        android.os.Environment.DIRECTORY_DOWNLOADS), "TeleCloud").apply { mkdirs() }

@Composable
fun BatchRenameSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var prefix by remember { mutableStateOf("TeleCloud") }
    var status by remember { mutableStateOf("Pick a folder; files become prefix-001, prefix-002…") }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val count = withContext(Dispatchers.IO) {
                val root = DocumentFile.fromTreeUri(context, uri) ?: return@withContext 0
                var done = 0
                root.listFiles().filter { it.isFile }.sortedBy { it.name }.forEachIndexed { i, file ->
                    val target = ToolsExtra2Logic.batchName(prefix, i, file.name ?: "file")
                    if (file.renameTo(target)) done++
                }
                done
            }
            status = "$count files renamed."
            TcToaster.show(status)
        }
    }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra2Title("Batch rename", "Rename every file in a folder with one pattern.")
        OutlinedTextField(prefix, { prefix = it }, label = { Text("Prefix") },
            modifier = Modifier.fillMaxWidth(), singleLine = true)
        Spacer(Modifier.height(TcSpacing.md))
        TcBlackPill("Pick folder + rename", { picker.launch(null) }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(TcSpacing.sm))
        Text(status, color = TcMutedNow, fontSize = 13.sp)
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun TagsFavouriteSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("telecloud_tags", Context.MODE_PRIVATE) }
    var refresh by remember { mutableIntStateOf(0) }
    var tagInput by remember { mutableStateOf("") }
    var pickedName by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            val name = DocumentFile.fromTreeUri(context, uri)?.name ?: uri.lastPathSegment ?: "Folder"
            pickedName = name
            val favs = prefs.getStringSet("favourite_folders", emptySet())!!.toMutableSet()
            favs.add("$name|$uri")
            prefs.edit().putStringSet("favourite_folders", favs).apply()
            refresh++
            TcToaster.show("$name added to favourite folders")
        }
    }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra2Title("Tags + favourite folders", "Pin folders and tag them for quick finding.")
        val favs = remember(refresh) {
            prefs.getStringSet("favourite_folders", emptySet())!!.toList().sorted()
        }
        if (favs.isEmpty()) Text("No favourite folders yet.", color = TcMutedNow)
        favs.forEach { item ->
            val name = item.substringBefore('|')
            val tags = prefs.getString("tags_$name", "") ?: ""
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Favorite, null, tint = Color(0xFFFF4D6D))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(name, color = TcInkNow, fontWeight = FontWeight.SemiBold)
                    if (tags.isNotBlank()) Text(tags, color = TcBlue, fontSize = 12.5.sp)
                }
                IconButton(onClick = {
                    val set = prefs.getStringSet("favourite_folders", emptySet())!!.toMutableSet()
                    set.remove(item)
                    prefs.edit().putStringSet("favourite_folders", set).apply()
                    refresh++
                }) { Icon(Icons.Default.Close, "Remove", tint = TcMutedNow) }
            }
        }
        Spacer(Modifier.height(TcSpacing.md))
        OutlinedTextField(tagInput, { tagInput = it },
            label = { Text("Tags for ${pickedName.ifBlank { "last picked folder" }}") },
            modifier = Modifier.fillMaxWidth(), singleLine = true)
        Spacer(Modifier.height(TcSpacing.md))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TcBlackPill("Add favourite folder", { picker.launch(null) }, Modifier.weight(1f))
            TcActionPill("Save tags", {
                if (pickedName.isNotBlank()) {
                    prefs.edit().putString("tags_$pickedName", tagInput).apply()
                    refresh++; TcToaster.show("Tags saved")
                } else TcToaster.show("Pick a folder first")
            }, Modifier.weight(1f), badgeIcon = Icons.Default.LocalOffer)
        }
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun TransferQueueSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("telecloud_autosync", Context.MODE_PRIVATE) }
    var paused by remember { mutableStateOf(prefs.getBoolean("paused", false)) }
    var refresh by remember { mutableIntStateOf(0) }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra2Title("Transfer queue", "Backup uploads: pause keeps every pending file.")
        val pending = remember(refresh) {
            prefs.getString("pending_queue", "")?.split('\n')?.count { it.isNotBlank() } ?: 0
        }
        Text(if (paused) "Paused · $pending pending kept" else "Running · $pending pending",
            color = if (paused) Color(0xFFF59E0B) else TcGreen, fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(TcSpacing.md))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TcBlackPill(if (paused) "Resume queue" else "Pause queue", {
                paused = !paused
                prefs.edit().putBoolean("paused", paused).commit()
                if (!paused) {
                    try {
                        val work = androidx.work.OneTimeWorkRequestBuilder<AutoSyncWorker>().build()
                        androidx.work.WorkManager.getInstance(context).enqueue(work)
                    } catch (e: Exception) { TcLog.w("queue_resume", e) }
                }
                refresh++
                TcToaster.show(if (paused) "Queue paused, pending kept" else "Queue resumed")
            }, Modifier.weight(1f))
            TcActionPill("Refresh", { refresh++ }, Modifier.weight(1f),
                badgeIcon = Icons.Default.Refresh)
        }
        Spacer(Modifier.height(TcSpacing.sm))
        Text("Pause never deletes pending files. Resume continues the same queue.",
            color = TcMutedNow, fontSize = 13.sp)
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun StorageChartSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var values by remember { mutableStateOf<List<Pair<String, Long>>>(emptyList()) }
    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        values = withContext(Dispatchers.IO) {
            fun sum(uri: Uri): Long {
                var total = 0L
                context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.SIZE),
                    null, null, null)?.use { c -> while (c.moveToNext()) total += c.getLong(0) }
                return total
            }
            listOf(
                "Images" to sum(MediaStore.Images.Media.EXTERNAL_CONTENT_URI),
                "Videos" to sum(MediaStore.Video.Media.EXTERNAL_CONTENT_URI),
                "Audio" to sum(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI),
                "Documents" to sum(MediaStore.Files.getContentUri("external"))
            )
        }
    }
    val colours = listOf(TcBlue, Color(0xFFFF4D6D), Color(0xFF22C55E), Color(0xFFF59E0B))
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra2Title("Storage chart", "What is using space on this phone.")
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(190.dp)) {
                var start = -90f
                val fractions = ToolsExtra2Logic.chartFractions(values.map { it.second })
                fractions.forEachIndexed { i, fraction ->
                    drawArc(colours[i % colours.size], start, fraction * 360f, false,
                        size = Size(size.width, size.height),
                        style = Stroke(width = 42f))
                    start += fraction * 360f
                }
            }
        }
        Spacer(Modifier.height(TcSpacing.md))
        values.forEachIndexed { i, (name, size) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(colours[i % colours.size]))
                Spacer(Modifier.width(10.dp))
                Text(name, Modifier.weight(1f), color = TcInkNow)
                Text(tcFormatSize(size), color = TcMutedNow)
            }
        }
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun ImageToPdfSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var status by remember { mutableStateOf("Pick images; one PDF page each.") }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            status = "Creating PDF…"
            val file = withContext(Dispatchers.IO) {
                val doc = PdfDocument()
                uris.forEachIndexed { i, uri ->
                    val bitmap = context.contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it)
                    } ?: return@forEachIndexed
                    val page = doc.startPage(
                        PdfDocument.PageInfo.Builder(595, 842, i + 1).create())
                    val scale = minOf(555f / bitmap.width, 802f / bitmap.height)
                    val w = bitmap.width * scale; val h = bitmap.height * scale
                    page.canvas.drawBitmap(bitmap, null,
                        android.graphics.RectF((595 - w) / 2, (842 - h) / 2,
                            (595 + w) / 2, (842 + h) / 2), null)
                    doc.finishPage(page)
                }
                val out = File(downloadDir(), "TeleCloud-" + System.currentTimeMillis() + ".pdf")
                out.outputStream().use { doc.writeTo(it) }
                doc.close(); out
            }
            status = "PDF saved: Download/TeleCloud/${file.name}"
            TcToaster.show(status)
        }
    }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra2Title("Image to PDF", "Combine images into one PDF, saved offline.")
        TcBlackPill("Pick images", { picker.launch(arrayOf("image/*")) }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(TcSpacing.sm))
        Text(status, color = TcMutedNow, fontSize = 13.sp)
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun VideoToAudioSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var status by remember { mutableStateOf("Pick a video; its audio track is extracted as .m4a.") }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            status = "Extracting audio…"
            status = withContext(Dispatchers.IO) {
                try {
                    val extractor = MediaExtractor()
                    extractor.setDataSource(context, uri, null)
                    var track = -1; var format: MediaFormat? = null
                    for (i in 0 until extractor.trackCount) {
                        val f = extractor.getTrackFormat(i)
                        if ((f.getString(MediaFormat.KEY_MIME) ?: "").startsWith("audio/")) {
                            track = i; format = f; break
                        }
                    }
                    if (track < 0 || format == null) return@withContext "No audio track in that video."
                    extractor.selectTrack(track)
                    val out = File(downloadDir(),
                        displayName(context, uri).substringBeforeLast('.') + ".m4a")
                    val muxer = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                    val muxTrack = muxer.addTrack(format)
                    muxer.start()
                    val buffer = ByteBuffer.allocate(1024 * 1024)
                    val info = android.media.MediaCodec.BufferInfo()
                    while (true) {
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0) break
                        info.offset = 0; info.size = size
                        info.presentationTimeUs = extractor.sampleTime
                        info.flags = extractor.sampleFlags
                        muxer.writeSampleData(muxTrack, buffer, info)
                        extractor.advance()
                    }
                    muxer.stop(); muxer.release(); extractor.release()
                    "Audio saved: Download/TeleCloud/${out.name}"
                } catch (e: Exception) {
                    TcLog.w("video_to_audio", e)
                    "Could not extract audio from that video format."
                }
            }
            TcToaster.show(status)
        }
    }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra2Title("Video to audio", "Extract sound from a video, no re-encode where possible.")
        TcBlackPill("Pick video", { picker.launch("video/*") }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(TcSpacing.sm))
        Text(status, color = TcMutedNow, fontSize = 13.sp)
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun PasswordZipSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var password by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("AES-256 password ZIP. Keep the password safe.") }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        if (password.isBlank()) { status = "Type a password first."; return@rememberLauncherForActivityResult }
        scope.launch {
            status = "Creating password ZIP…"
            status = withContext(Dispatchers.IO) {
                try {
                    val tempDir = File(context.cacheDir, "pwzip").apply { mkdirs() }
                    val files = uris.map { uri ->
                        val file = File(tempDir, displayName(context, uri))
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            file.outputStream().use { input.copyTo(it) }
                        }
                        file
                    }
                    val out = File(downloadDir(),
                        "TeleCloud-locked-" + System.currentTimeMillis() + ".zip")
                    val params = ZipParameters().apply {
                        isEncryptFiles = true
                        encryptionMethod = EncryptionMethod.AES
                        aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
                    }
                    ZipFile(out, password.toCharArray()).addFiles(files, params)
                    files.forEach { it.delete() }
                    "Password ZIP saved: Download/TeleCloud/${out.name}"
                } catch (e: Exception) {
                    TcLog.w("password_zip", e)
                    "Could not create password ZIP."
                }
            }
            password = ""
            TcToaster.show(status)
        }
    }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra2Title("Password ZIP", "Lock files with AES-256 encryption.")
        OutlinedTextField(password, { password = it }, label = { Text("ZIP password") },
            modifier = Modifier.fillMaxWidth(), singleLine = true,
            visualTransformation = PasswordVisualTransformation())
        Spacer(Modifier.height(TcSpacing.md))
        TcBlackPill("Pick files + lock", { picker.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(TcSpacing.sm))
        Text(status, color = TcMutedNow, fontSize = 13.sp)
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

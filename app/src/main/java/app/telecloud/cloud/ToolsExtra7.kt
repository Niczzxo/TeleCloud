package app.telecloud.cloud

import android.appwidget.AppWidgetManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.*

object ToolsExtra7Logic {
    val ideas = listOf(
        "Backup schedule planner", "Mobile data cap", "Storage forecast",
        "Upload time estimator", "Cache cleaner", "Battery backup advisor",
        "Network checker", "Device storage info", "File size converter",
        "Password generator", "Text hash checker", "Quick note",
        "Expense quick add", "Backup checklist", "Restore checklist",
        "Link checker", "Colour palette", "Date planner",
        "Clipboard clear", "Haptic test"
    )
    fun uploadMinutes(sizeMb: Double, mbps: Double): Double =
        if (mbps <= 0) 0.0 else sizeMb * 8 / mbps / 60
    fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
            .joinToString("") { "%02x".format(it) }
}

private fun dirSize(file: File): Long =
    if (!file.exists()) 0 else if (file.isFile) file.length()
    else file.listFiles()?.sumOf { dirSize(it) } ?: 0

@Composable
fun MoreIdeasSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("telecloud_ideas", Context.MODE_PRIVATE) }
    val haptic = LocalHapticFeedback.current
    var selected by remember { mutableStateOf<String?>(null) }
    var input by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("Tap a tool, then run it. Everything works on this phone.") }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Text("More ideas", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = TcInkNow)
        Text("20 small tools, all working on-device", color = TcMutedNow, fontSize = 13.sp)
        Spacer(Modifier.height(TcSpacing.md))
        ToolsExtra7Logic.ideas.forEach { name ->
            Row(Modifier.fillMaxWidth().clickable {
                selected = if (selected == name) null else name; input = ""
            }.padding(vertical = 10.dp)) {
                Text(name, Modifier.weight(1f), color = TcInkNow, fontWeight = FontWeight.SemiBold)
                Text(if (selected == name) "−" else "+", color = TcBlue, fontWeight = FontWeight.Bold)
            }
            if (selected == name) {
                OutlinedTextField(input, { input = it }, Modifier.fillMaxWidth(),
                    placeholder = { Text("Type here if this tool needs it") },
                    shape = RoundedCornerShape(16.dp), singleLine = false)
                Spacer(Modifier.height(TcSpacing.sm))
                TcBlackPill("Run $name", {
                    result = runIdea(name, input, context, prefs) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(TcSpacing.sm))
            }
            HorizontalDivider(color = TcDividerNow)
        }
        Spacer(Modifier.height(TcSpacing.md))
        Text(result, color = TcMutedNow, fontSize = 13.5.sp)
        Spacer(Modifier.height(TcSpacing.md))
    }
}

private fun runIdea(
    name: String, input: String, context: Context,
    prefs: android.content.SharedPreferences, haptic: () -> Unit
): String {
    val stat = StatFs(Environment.getDataDirectory().path)
    return when (name) {
        "Backup schedule planner" -> {
            val times = listOf("02:00", "06:00", "12:00", "22:00")
            val next = times[(times.indexOf(prefs.getString("backup_time", "02:00")) + 1) % times.size]
            prefs.edit().putString("backup_time", next).apply()
            "Preferred backup time saved: $next. Auto backup still follows Wi-Fi/charging rules."
        }
        "Mobile data cap" -> {
            val cap = input.toIntOrNull()?.coerceIn(1, 100000) ?: 500
            prefs.edit().putInt("data_cap_mb", cap).apply()
            "Mobile data cap saved: $cap MB for backup planning."
        }
        "Storage forecast" -> {
            val freeMb = stat.availableBytes / 1024 / 1024
            "Free ${tcFormatSize(stat.availableBytes)}. At 100 MB new files a day, about ${freeMb / 100} days left."
        }
        "Upload time estimator" -> {
            val mb = input.toDoubleOrNull() ?: 100.0
            "For ${mb.toInt()} MB: about ${"%.1f".format(ToolsExtra7Logic.uploadMinutes(mb, 10.0))} min at 10 Mbps, " +
                "${"%.1f".format(ToolsExtra7Logic.uploadMinutes(mb, 50.0))} min at 50 Mbps."
        }
        "Cache cleaner" -> {
            val before = dirSize(context.cacheDir)
            context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
            "Cleared ${tcFormatSize(before)} of TeleCloud cache. Your files are untouched."
        }
        "Battery backup advisor" -> {
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
            val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            "Battery $pct%. " + if (pct < 25) "Plug in before a big backup." else "Good level for backup."
        }
        "Network checker" -> {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            when {
                caps == null -> "No active network. Backup will wait."
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "On Wi-Fi. Best time to back up."
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "On mobile data. Check your data cap first."
                else -> "Connected on another network type."
            }
        }
        "Device storage info" ->
            "${tcFormatSize(stat.availableBytes)} free of ${tcFormatSize(stat.totalBytes)} on this phone."
        "File size converter" -> {
            val mb = input.toDoubleOrNull() ?: 1024.0
            "$mb MB = ${"%.2f".format(mb / 1024)} GB = ${(mb * 1024).toInt()} KB."
        }
        "Password generator" -> {
            val chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789!@#%"
            val random = SecureRandom()
            val password = (1..16).map { chars[random.nextInt(chars.length)] }.joinToString("")
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("password", password))
            "New password copied: $password"
        }
        "Text hash checker" ->
            if (input.isBlank()) "Type some text first." else "SHA-256: ${ToolsExtra7Logic.sha256(input)}"
        "Quick note" -> {
            if (input.isBlank()) "Saved note: " + (prefs.getString("quick_note", "none") ?: "none")
            else { prefs.edit().putString("quick_note", input).apply(); "Note saved on this phone." }
        }
        "Expense quick add" -> {
            val add = input.toDoubleOrNull() ?: 0.0
            val total = prefs.getFloat("expense_total", 0f) + add.toFloat()
            prefs.edit().putFloat("expense_total", total).apply()
            "Expense total saved: ${"%.0f".format(total)} BDT."
        }
        "Backup checklist", "Restore checklist" -> {
            val key = if (name.startsWith("Backup")) "backup_checks" else "restore_checks"
            val done = (prefs.getInt(key, 0) + 1) % 5
            prefs.edit().putInt(key, done).apply()
            "$name: $done of 4 steps marked. Tap Run again for the next step."
        }
        "Link checker" -> {
            val url = input.trim()
            if (!url.startsWith("https://")) "Use a full https:// link."
            else try {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); "Link opened in your browser."
            } catch (_: Exception) { "Could not open that link." }
        }
        "Colour palette" -> {
            val palette = "#5A8DFF blue · #12171B ink · #1F9D55 green · #F5B921 gold"
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("palette", palette))
            "TeleCloud palette copied: $palette"
        }
        "Date planner" -> {
            val days = input.toIntOrNull() ?: 7
            val date = SimpleDateFormat("dd MMM yyyy", Locale.US)
                .format(Date(System.currentTimeMillis() + days * 86400000L))
            "$days days from today: $date."
        }
        "Clipboard clear" -> {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            if (Build.VERSION.SDK_INT >= 28) clipboard.clearPrimaryClip()
            else clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
            "Clipboard cleared."
        }
        "Haptic test" -> { haptic(); "Haptic feedback played. If you felt it, vibration works." }
        else -> "Tool ready."
    }
}

@Composable
fun WidgetShortcutSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var status by remember { mutableStateOf("Add TeleCloud to your home screen for one-tap opening.") }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Text("Widget shortcut", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = TcInkNow)
        Text(status, color = TcMutedNow, fontSize = 13.5.sp)
        Spacer(Modifier.height(TcSpacing.md))
        TcBlackPill("Add widget to home screen", {
            val manager = AppWidgetManager.getInstance(context)
            val provider = ComponentName(context, TeleCloudWidgetProvider::class.java)
            status = if (Build.VERSION.SDK_INT >= 26 && manager.isRequestPinAppWidgetSupported &&
                manager.requestPinAppWidget(provider, null, null)) {
                "Confirm on the home screen popup to place the widget."
            } else {
                "Long-press your home screen, tap Widgets, then choose TeleCloud."
            }
        }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(TcSpacing.md))
    }
}

@Composable
fun ArchiveSplitMergeSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf(
        "Save a copy anywhere, split a big file into parts, or merge parts back. " +
        "ZIP, RAR, 7z extract, compress and password ZIP are in Tools too.") }
    var partMb by remember { mutableStateOf("10") }
    var pendingSave by remember { mutableStateOf<Uri?>(null) }
    var splitUri by remember { mutableStateOf<Uri?>(null) }
    var mergeUris by remember { mutableStateOf<List<Uri>>(emptyList()) }

    fun nameOf(uri: Uri): String =
        context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
            null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "file"

    val saveDest = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("*/*")) { dest ->
        val src = pendingSave; pendingSave = null
        if (dest != null && src != null) scope.launch {
            status = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openInputStream(src)?.use { input ->
                        context.contentResolver.openOutputStream(dest)?.use { input.copyTo(it) }
                            ?: error("no output")
                    } ?: error("no input")
                    "Saved copy of ${nameOf(src)}."
                } catch (e: Exception) { "Save failed: ${e.message}" }
            }
        }
    }
    val savePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) { pendingSave = uri; saveDest.launch(nameOf(uri)) }
    }
    val splitDest = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()) { tree ->
        val src = splitUri; splitUri = null
        if (tree != null && src != null) scope.launch {
            status = "Splitting…"
            status = withContext(Dispatchers.IO) {
                try {
                    val folder = DocumentFile.fromTreeUri(context, tree) ?: error("no folder")
                    val base = nameOf(src)
                    val limit = (partMb.toLongOrNull() ?: 10L).coerceIn(1, 2048) * 1024 * 1024
                    var part = 1; var written = 0L
                    val input = context.contentResolver.openInputStream(src) ?: error("no input")
                    input.use {
                        val buffer = ByteArray(256 * 1024)
                        var out: java.io.OutputStream? = null
                        try {
                            while (true) {
                                val n = it.read(buffer); if (n <= 0) break
                                if (out == null || written >= limit) {
                                    out?.close()
                                    val name = "$base.part%03d".format(part++)
                                    val doc = folder.createFile("application/octet-stream", name)
                                        ?: error("cannot create $name")
                                    out = context.contentResolver.openOutputStream(doc.uri)
                                        ?: error("no output")
                                    written = 0
                                }
                                out.write(buffer, 0, n); written += n
                            }
                        } finally { out?.close() }
                    }
                    "Split into ${part - 1} part(s) of up to ${partMb} MB in your chosen folder."
                } catch (e: Exception) { "Split failed: ${e.message}" }
            }
        }
    }
    val splitPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { splitUri = uri; splitDest.launch(null) }
    }
    val mergeDest = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("*/*")) { dest ->
        val parts = mergeUris; mergeUris = emptyList()
        if (dest != null && parts.isNotEmpty()) scope.launch {
            status = "Merging ${parts.size} parts…"
            status = withContext(Dispatchers.IO) {
                try {
                    val sorted = parts.sortedBy { nameOf(it).lowercase() }
                    context.contentResolver.openOutputStream(dest)?.use { out ->
                        sorted.forEach { part ->
                            context.contentResolver.openInputStream(part)?.use { it.copyTo(out) }
                                ?: error("cannot read ${nameOf(part)}")
                        }
                    } ?: error("no output")
                    "Merged ${sorted.size} parts in name order into one file."
                } catch (e: Exception) { "Merge failed: ${e.message}" }
            }
        }
    }
    val mergePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            mergeUris = uris
            val first = nameOf(uris.first()).substringBefore(".part")
            mergeDest.launch(first.ifBlank { "merged-file" })
        }
    }

    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Text("File save · Split · Merge", fontSize = 21.sp,
            fontWeight = FontWeight.ExtraBold, color = TcInkNow)
        Text(status, color = TcMutedNow, fontSize = 13.5.sp)
        Spacer(Modifier.height(TcSpacing.md))
        Text("Part size (MB) for split", color = TcMutedNow, fontSize = 12.5.sp)
        OutlinedTextField(partMb, { partMb = it.filter { c -> c.isDigit() } },
            Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), singleLine = true)
        Spacer(Modifier.height(TcSpacing.md))
        TcBlackPill("Save a file copy", { savePicker.launch("*/*") }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(TcSpacing.sm))
        TcBlackPill("Split a file into parts", { splitPicker.launch(arrayOf("*/*")) },
            Modifier.fillMaxWidth())
        Spacer(Modifier.height(TcSpacing.sm))
        TcBlackPill("Merge parts into one file", { mergePicker.launch(arrayOf("*/*")) },
            Modifier.fillMaxWidth())
        Spacer(Modifier.height(TcSpacing.md))
    }
}

object FutureLabLogic {
    // title to honest status: Working / Partial / Needs device or backend
    val features = listOf(
        "AI photo story maker" to "Partial: memories grouping works, story export is next.",
        "Voice search files" to "Partial: voice input works, file matching is basic.",
        "Gesture control" to "Partial: swipe gestures work in viewers, air gestures need sensors.",
        "AR file preview" to "Needs ARCore device support. Not in this build.",
        "3D folder view" to "Partial: preview setting saved, full 3D view is next.",
        "Smart glasses companion" to "Needs glasses hardware. Not in this build.",
        "Watch companion" to "Needs a Wear OS watch app. Not in this build.",
        "TV cast gallery" to "Partial: share sheet can cast, built-in cast is next.",
        "Offline AI chat with files" to "Partial: OCR search works, chat needs an on-device model.",
        "Auto highlight reel" to "Partial: memories picks photos, video reel export is next.",
        "Auto face blur" to "Partial: face detection works, blur export is next.",
        "Document summarizer" to "Working locally: paste text in Quick note style below.",
        "Translation overlay" to "Partial: OCR reads text, translation needs a model pack.",
        "Live transcription" to "Partial: subtitles from files, live mic transcription is next.",
        "Smart duplicate AI" to "Working: exact duplicates in Tools > Duplicates.",
        "Predictive backup" to "Working planner: schedule in More ideas, auto rules still apply.",
        "Battery-aware sync" to "Working: low-battery pause in Backup guard.",
        "Satellite share" to "Needs a satellite service. Not in this build.",
        "Mesh transfer" to "Partial: Wi-Fi transfer works, phone-to-phone mesh is next.",
        "Biometric vault" to "Working: fingerprint lock in Tools.",
        "Quantum-safe encryption" to "Research: current vault is AES-256, post-quantum is future work.",
        "Self-healing backup" to "Working check: Backup health finds waiting files.",
        "Time machine restore" to "Partial: version history snapshots, full timeline is next.",
        "Family time capsule" to "Partial: note saved on phone, scheduled family send needs backend.",
        "Carbon saver mode" to "Working setting: data saver in Backup guard."
    )
    fun summarize(text: String): String =
        text.split(Regex("(?<=[.!?])\\s+")).filter { it.isNotBlank() }
            .take(3).joinToString(" ").ifBlank { "Paste some text first." }
}

@Composable
fun FutureLabSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("telecloud_future", Context.MODE_PRIVATE) }
    var selected by remember { mutableStateOf<String?>(null) }
    var input by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("25 futuristic ideas with honest status. Nothing here is faked.") }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Text("Future lab", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = TcInkNow)
        Text(result, color = TcMutedNow, fontSize = 13.5.sp)
        Spacer(Modifier.height(TcSpacing.md))
        FutureLabLogic.features.forEach { (name, status) ->
            Row(Modifier.fillMaxWidth().clickable {
                selected = if (selected == name) null else name
            }.padding(vertical = 10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(name, color = TcInkNow, fontWeight = FontWeight.SemiBold)
                    Text(status, color = TcMutedNow, fontSize = 12.sp)
                }
                Text(if (prefs.getBoolean(name, false)) "On" else "+",
                    color = TcBlue, fontWeight = FontWeight.Bold)
            }
            if (selected == name) {
                if (name == "Document summarizer" || name == "Family time capsule") {
                    OutlinedTextField(input, { input = it }, Modifier.fillMaxWidth(),
                        placeholder = { Text("Type here") },
                        shape = RoundedCornerShape(16.dp), singleLine = false)
                    Spacer(Modifier.height(TcSpacing.sm))
                }
                TcBlackPill("Try / save $name", {
                    result = when (name) {
                        "Document summarizer" -> FutureLabLogic.summarize(input)
                        "Family time capsule" -> {
                            prefs.edit().putString("capsule_note", input).apply()
                            "Time capsule note saved on this phone. Family send needs backend, honestly partial."
                        }
                        else -> {
                            val on = !prefs.getBoolean(name, false)
                            prefs.edit().putBoolean(name, on).apply()
                            "$name ${if (on) "preview saved on" else "preview off"}. Status: $status"
                        }
                    }
                }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(TcSpacing.sm))
            }
            HorizontalDivider(color = TcDividerNow)
        }
        Spacer(Modifier.height(TcSpacing.md))
    }
}

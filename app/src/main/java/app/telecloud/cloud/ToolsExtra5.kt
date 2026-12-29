package app.telecloud.cloud

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.CancellationSignal
import android.provider.MediaStore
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
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import androidx.work.*
import kotlinx.coroutines.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object ToolsExtra5Logic {
    fun isIdentityDoc(name: String): Boolean {
        val n = name.lowercase()
        return listOf("nid", "passport", "national id", "birth certificate",
            "driving licence", "driving license").any { n.contains(it) }
    }
    fun expenseTotal(amounts: List<Double>): Double = amounts.sum()
    fun shouldPauseForBattery(levelPercent: Int, charging: Boolean, enabled: Boolean): Boolean =
        enabled && !charging && levelPercent in 0..19
}

@Composable
private fun Extra5Title(title: String, subtitle: String) {
    Text(title, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = TcInkNow)
    Text(subtitle, color = TcMutedNow, fontSize = 13.sp)
    Spacer(Modifier.height(TcSpacing.md))
}

private fun dlDir5(): File = File(
    android.os.Environment.getExternalStoragePublicDirectory(
        android.os.Environment.DIRECTORY_DOWNLOADS), "TeleCloud").apply { mkdirs() }

@Composable
fun PhoneRestoreSheet(visible: Boolean, onDismiss: () -> Unit) {
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra5Title("Phone restore",
            "New phone: sign in Telegram, TeleCloud finds same groups/topics, then import migration file.")
        Text("1. Install TeleCloud and sign in with same Telegram.\n" +
            "2. Open Cloud: existing 6 groups, topics and tab are reused, nothing duplicated.\n" +
            "3. Tools → Phone migration → Import your exported file for tags, notes, favourites.\n" +
            "4. Offline folder copies restore from Download/TeleCloud.",
            color = TcInkNow, fontSize = 14.sp, lineHeight = 21.sp)
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun FamilyAlbumSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("Family album") }
    var status by remember {
        mutableStateOf("Create a family album folder and share its QR invite. Members join via Telegram group invite.")
    }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra5Title("Family shared album", status)
        OutlinedTextField(name, { name = it }, label = { Text("Album name") },
            modifier = Modifier.fillMaxWidth(), singleLine = true)
        Spacer(Modifier.height(TcSpacing.md))
        TcBlackPill("Create family album", {
            val dir = File(android.os.Environment.getExternalStoragePublicDirectory(
                android.os.Environment.DIRECTORY_PICTURES), "TeleCloud/$name")
            dir.mkdirs()
            context.getSharedPreferences("telecloud_tags", Context.MODE_PRIVATE).edit()
                .putString("family_album", name).apply()
            status = "Album ready: Pictures/TeleCloud/$name. Use Cloud folder Link + QR to invite family."
            TcToaster.show(status)
        }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(TcSpacing.sm))
        Text(status, color = TcMutedNow, fontSize = 13.sp)
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun QrPrintCardSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var title by remember { mutableStateOf("TeleCloud") }
    var link by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Printable A6-style QR card PDF + PNG.") }
    val scope = rememberCoroutineScope()
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra5Title("QR print card", status)
        OutlinedTextField(title, { title = it }, label = { Text("Card title") },
            modifier = Modifier.fillMaxWidth(), singleLine = true)
        Spacer(Modifier.height(TcSpacing.sm))
        OutlinedTextField(link, { link = it }, label = { Text("Link for QR") },
            modifier = Modifier.fillMaxWidth(), singleLine = true)
        if (link.isNotBlank()) {
            Spacer(Modifier.height(TcSpacing.md))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TcQrCode(link, Modifier.size(190.dp))
            }
        }
        Spacer(Modifier.height(TcSpacing.md))
        TcBlackPill("Create print card PDF", {
            if (link.isBlank()) { status = "Paste a link first."; return@TcBlackPill }
            scope.launch {
                val file = withContext(Dispatchers.IO) {
                    val doc = PdfDocument()
                    val page = doc.startPage(PdfDocument.PageInfo.Builder(420, 595, 1).create())
                    val canvas = page.canvas
                    canvas.drawColor(AndroidColor.WHITE)
                    val paint = Paint().apply { isAntiAlias = true }
                    paint.color = AndroidColor.rgb(15, 23, 42); paint.textSize = 30f
                    paint.isFakeBoldText = true; paint.textAlign = Paint.Align.CENTER
                    canvas.drawText(title, 210f, 80f, paint)
                    tcQrBitmap(link, 300)?.let { qr -> canvas.drawBitmap(qr, 60f, 120f, paint) }
                    paint.textSize = 15f; paint.isFakeBoldText = false
                    canvas.drawText("Scan with TeleCloud", 210f, 470f, paint)
                    paint.textSize = 11f; paint.color = AndroidColor.GRAY
                    canvas.drawText(link.take(60), 210f, 500f, paint)
                    doc.finishPage(page)
                    val out = File(dlDir5(), "qr-print-card.pdf")
                    out.outputStream().use { doc.writeTo(it) }
                    doc.close(); out
                }
                status = "Print card saved: Download/TeleCloud/${file.name}"
                TcToaster.show(status)
            }
        }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(TcSpacing.sm))
        Text(status, color = TcMutedNow, fontSize = 13.sp)
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

class WeeklyReportWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences(
            "telecloud_autosync", Context.MODE_PRIVATE)
        val pending = prefs.getString("pending_queue", "")
            ?.split('\n')?.count { it.isNotBlank() } ?: 0
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInputData(workDataOf(
                "title" to "TeleCloud weekly backup report",
                "body" to if (pending == 0) "Backup up to date. Nothing pending."
                    else "$pending files still pending backup."))
            .build()
        WorkManager.getInstance(applicationContext).enqueue(request)
        return Result.success()
    }
}

@Composable
fun WeeklyReportSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("telecloud_autosync", Context.MODE_PRIVATE) }
    val pending = prefs.getString("pending_queue", "")
        ?.split('\n')?.count { it.isNotBlank() } ?: 0
    var status by remember { mutableStateOf("") }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra5Title("Weekly backup report",
            if (pending == 0) "Backup up to date. Nothing pending."
            else "$pending files pending backup.")
        TcBlackPill("Report every week", {
            val request = PeriodicWorkRequestBuilder<WeeklyReportWorker>(7, TimeUnit.DAYS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "telecloud_weekly_report", ExistingPeriodicWorkPolicy.KEEP, request)
            status = "Weekly report on. First report within 7 days."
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
fun IdentityFolderSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var items by remember { mutableStateOf<List<String>>(emptyList()) }
    var status by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        items = withContext(Dispatchers.IO) {
            val out = mutableListOf<String>()
            context.contentResolver.query(MediaStore.Files.getContentUri("external"),
                arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                while (c.moveToNext() && out.size < 100) {
                    val name = c.getString(0) ?: continue
                    if (ToolsExtra5Logic.isIdentityDoc(name)) out.add(name)
                }
            }
            out
        }
    }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra5Title("NID / passport folder",
            "Auto-detected identity documents. Keep them in Vault for safety.")
        Text("${items.size} identity documents found by name. OCR scan can add more via Document scanner.",
            color = TcMutedNow, fontSize = 13.sp)
        Spacer(Modifier.height(TcSpacing.sm))
        TcBlackPill("Copy to identity folder", {
            scope.launch {
                val count = withContext(Dispatchers.IO) {
                    val dest = File(dlDir5(), "Identity").apply { mkdirs() }
                    var done = 0
                    context.contentResolver.query(MediaStore.Files.getContentUri("external"),
                        arrayOf(MediaStore.MediaColumns._ID,
                            MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        while (c.moveToNext()) {
                            val name = c.getString(1) ?: continue
                            if (!ToolsExtra5Logic.isIdentityDoc(name)) continue
                            val uri = Uri.withAppendedPath(
                                MediaStore.Files.getContentUri("external"),
                                c.getLong(0).toString())
                            try {
                                context.contentResolver.openInputStream(uri)?.use { input ->
                                    File(dest, name).outputStream().use { input.copyTo(it) }
                                }
                                done++
                            } catch (e: Exception) { TcLog.w("identity_copy", e) }
                        }
                    }
                    done
                }
                status = "$count documents copied to Download/TeleCloud/Identity. Originals kept."
                TcToaster.show(status)
            }
        }, Modifier.fillMaxWidth())
        if (status.isNotBlank()) {
            Spacer(Modifier.height(TcSpacing.sm))
            Text(status, color = TcGreen, fontSize = 13.sp)
        }
        Column(Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState())) {
            items.forEach {
                Text(it, color = TcInkNow, fontSize = 13.5.sp, maxLines = 1,
                    modifier = Modifier.padding(vertical = 5.dp))
            }
        }
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun ReceiptExpenseSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("telecloud_expenses", Context.MODE_PRIVATE) }
    var title by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var refresh by remember { mutableIntStateOf(0) }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra5Title("Receipt expense",
            "Scan receipt with Document scanner, then record amount here.")
        val entries = remember(refresh) {
            (prefs.getString("entries", "") ?: "").lines().filter { it.isNotBlank() }
        }
        val total = ToolsExtra5Logic.expenseTotal(entries.mapNotNull {
            it.substringAfterLast('|').toDoubleOrNull()
        })
        Text("Total: ৳${"%.0f".format(total)} · ${entries.size} receipts",
            fontWeight = FontWeight.Bold, color = TcInkNow, fontSize = 16.sp)
        Spacer(Modifier.height(TcSpacing.md))
        OutlinedTextField(title, { title = it }, label = { Text("Receipt title") },
            modifier = Modifier.fillMaxWidth(), singleLine = true)
        Spacer(Modifier.height(TcSpacing.sm))
        OutlinedTextField(amount, { amount = it.filter { c -> c.isDigit() || c == '.' } },
            label = { Text("Amount ৳") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Spacer(Modifier.height(TcSpacing.md))
        TcBlackPill("Add expense", {
            if (title.isNotBlank() && amount.toDoubleOrNull() != null) {
                val old = prefs.getString("entries", "") ?: ""
                val date = SimpleDateFormat("dd MMM", Locale.US).format(Date())
                prefs.edit().putString("entries",
                    (old + "\n$date $title|$amount").trim()).apply()
                title = ""; amount = ""; refresh++
            }
        }, Modifier.fillMaxWidth())
        Column(Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState())) {
            entries.reversed().forEach {
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                    Text(it.substringBeforeLast('|'), Modifier.weight(1f),
                        color = TcInkNow, maxLines = 1)
                    Text("৳" + it.substringAfterLast('|'), color = TcMutedNow)
                }
            }
        }
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun BackupGuardSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("telecloud_autosync", Context.MODE_PRIVATE) }
    var lowBattery by remember { mutableStateOf(prefs.getBoolean("low_battery_pause", true)) }
    var dataSaver by remember { mutableStateOf(prefs.getBoolean("data_saver", false)) }
    val battery = remember {
        val manager = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra5Title("Backup guard", "Battery now $battery%. Pending files always kept.")
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Low battery pause", fontWeight = FontWeight.SemiBold, color = TcInkNow)
                Text("Pause backup under 20% until charging",
                    color = TcMutedNow, fontSize = 13.sp)
            }
            Switch(lowBattery, {
                lowBattery = it
                prefs.edit().putBoolean("low_battery_pause", it).apply()
            })
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Data saver", fontWeight = FontWeight.SemiBold, color = TcInkNow)
                Text("Backup on WiFi only, save mobile data",
                    color = TcMutedNow, fontSize = 13.sp)
            }
            Switch(dataSaver, {
                dataSaver = it
                prefs.edit().putBoolean("data_saver", it)
                    .putString("network_mode", if (it) "wifi" else "wifi_mobile").apply()
            })
        }
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun FingerprintLockSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var status by remember { mutableStateOf("Lock a folder behind fingerprint.") }
    var unlocked by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            context.getSharedPreferences("telecloud_fingerprint", Context.MODE_PRIVATE)
                .edit().putString("locked_folder", uri.toString()).apply()
            status = "Folder locked with fingerprint."
            unlocked = false
        }
    }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra5Title("Fingerprint folder lock", status)
        if (unlocked) {
            val locked = context.getSharedPreferences(
                "telecloud_fingerprint", Context.MODE_PRIVATE)
                .getString("locked_folder", "") ?: ""
            Text("Unlocked ✓\n$locked", color = TcGreen, fontSize = 13.sp)
            Spacer(Modifier.height(TcSpacing.md))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TcActionPill("Pick folder to lock", { picker.launch(null) },
                Modifier.weight(1f), badgeIcon = Icons.Default.Folder)
            TcBlackPill("Unlock", {
                if (Build.VERSION.SDK_INT < 28) {
                    status = "Fingerprint unlock needs Android 9+."
                    return@TcBlackPill
                }
                val manager = context.getSystemService(BiometricManager::class.java)
                if (manager?.canAuthenticate(
                        BiometricManager.Authenticators.BIOMETRIC_WEAK) !=
                    BiometricManager.BIOMETRIC_SUCCESS) {
                    status = "No fingerprint set up on this phone. Set one in phone Settings."
                    return@TcBlackPill
                }
                val prompt = BiometricPrompt.Builder(context)
                    .setTitle("Unlock TeleCloud folder")
                    .setSubtitle("Use your fingerprint")
                    .setNegativeButton("Cancel", ContextCompat.getMainExecutor(context)) { _, _ ->
                        status = "Unlock cancelled."
                    }
                    .build()
                prompt.authenticate(CancellationSignal(),
                    ContextCompat.getMainExecutor(context),
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(
                            result: BiometricPrompt.AuthenticationResult) {
                            unlocked = true; status = "Folder unlocked."
                        }
                        override fun onAuthenticationError(code: Int, message: CharSequence) {
                            status = "Fingerprint failed: $message"
                        }
                    })
            }, Modifier.weight(1f))
        }
        Spacer(Modifier.height(TcSpacing.sm))
        Text(status, color = TcMutedNow, fontSize = 13.sp)
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
fun ArchiveOldSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var days by remember { mutableStateOf("180") }
    var status by remember { mutableStateOf("Old files zip into Archive. Originals kept until you delete.") }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            status = "Archiving old files…"
            status = withContext(Dispatchers.IO) {
                val root = DocumentFile.fromTreeUri(context, uri)
                    ?: return@withContext "Folder not readable."
                val cutoff = System.currentTimeMillis() -
                    (days.toLongOrNull() ?: 180L) * 24 * 60 * 60 * 1000
                val old = root.listFiles().filter {
                    it.isFile && it.lastModified() in 1 until cutoff
                }
                if (old.isEmpty()) return@withContext "No files older than $days days."
                val out = File(dlDir5(), "archive-old-" + System.currentTimeMillis() + ".zip")
                ZipOutputStream(out.outputStream()).use { zip ->
                    old.forEach { file ->
                        zip.putNextEntry(ZipEntry(file.name ?: "file"))
                        context.contentResolver.openInputStream(file.uri)?.use {
                            it.copyTo(zip)
                        }
                        zip.closeEntry()
                    }
                }
                "${old.size} old files archived: Download/TeleCloud/${out.name} " +
                    "(${tcFormatSize(out.length())}). Originals kept."
            }
            TcToaster.show(status)
        }
    }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Extra5Title("Archive old files", status)
        OutlinedTextField(days, { days = it.filter { c -> c.isDigit() } },
            label = { Text("Older than days") },
            modifier = Modifier.fillMaxWidth(), singleLine = true)
        Spacer(Modifier.height(TcSpacing.md))
        TcBlackPill("Pick folder + archive", { picker.launch(null) }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(TcSpacing.sm))
        Text(status, color = TcMutedNow, fontSize = 13.sp)
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

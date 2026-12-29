package app.telecloud.cloud

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Environment
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import java.io.File
import java.io.FileOutputStream
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID

// TeleCloud app-to-app Nearby Share (v0.5.7): NSD discovery on the
// same Wi-Fi, receiver must Accept, then the file streams over a TCP
// socket in 64 KB chunks (big files never load into memory). A cut
// transfer keeps a .part file; sending the same file again resumes
// from the byte offset the receiver already has. Bluetooth, Wi-Fi
// and Location are prompted because Android discovery needs them on.
object NearbyLogic {
    const val SERVICE_TYPE = "_telecloud._tcp."
    fun sanitize(name: String): String =
        name.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "file" }
    fun partName(name: String, size: Long): String = ".${sanitize(name)}.$size.part"
    fun resumeOffset(partLength: Long, size: Long): Long =
        if (partLength in 1 until size) partLength else 0L
    fun encode(text: String): String =
        java.util.Base64.getEncoder().encodeToString(text.toByteArray(Charsets.UTF_8))
    fun decode(text: String): String =
        String(java.util.Base64.getDecoder().decode(text), Charsets.UTF_8)
    fun offerLine(name: String, size: Long, sender: String): String =
        "OFFER\t${encode(name)}\t$size\t${encode(sender)}\n"
    fun parseOffer(line: String): Triple<String, Long, String>? {
        val p = line.trim().split("\t")
        if (p.size != 4 || p[0] != "OFFER") return null
        val size = p[2].toLongOrNull() ?: return null
        if (size < 0) return null
        return try { Triple(decode(p[1]), size, decode(p[3])) } catch (_: Exception) { null }
    }
    fun percent(done: Long, total: Long): Float =
        if (total <= 0) 1f else (done.toFloat() / total).coerceIn(0f, 1f)
    fun humanBytes(bytes: Long): String = when {
        bytes >= 1_073_741_824L -> "%.2f GB".format(bytes / 1073741824.0)
        bytes >= 1_048_576L -> "%.1f MB".format(bytes / 1048576.0)
        bytes >= 1024L -> "%.1f KB".format(bytes / 1024.0)
        else -> "$bytes B"
    }
}

private data class NearbyDevice(val name: String, val host: String, val port: Int)
private data class IncomingOffer(val name: String, val size: Long, val sender: String)

private fun nearbyPermissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= 33 -> arrayOf(
        Manifest.permission.NEARBY_WIFI_DEVICES,
        Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
    Build.VERSION.SDK_INT >= 31 -> arrayOf(
        Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN,
        Manifest.permission.ACCESS_FINE_LOCATION)
    else -> arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
}

@Composable
fun NearbyShareSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("দুই ফোনেই TeleCloud খুলে Nearby Share চালু করো।") }
    var devices by remember { mutableStateOf<List<NearbyDevice>>(emptyList()) }
    var picked by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var receiving by remember { mutableStateOf(false) }
    var discovering by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var progressText by remember { mutableStateOf("") }
    var offer by remember { mutableStateOf<IncomingOffer?>(null) }
    var offerDecision by remember { mutableStateOf<CompletableDeferred<Boolean>?>(null) }
    var transferJob by remember { mutableStateOf<Job?>(null) }
    var activeSocket by remember { mutableStateOf<Socket?>(null) }
    val ownSuffix = remember { UUID.randomUUID().toString().take(6) }
    val deviceLabel = remember { "${Build.MANUFACTURER} ${Build.MODEL} · $ownSuffix" }

    val btOn = remember {
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)
            ?.adapter?.isEnabled == true
    }
    val wifiOn = remember {
        (context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager)
            ?.isWifiEnabled == true
    }
    val locationOn = remember {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        lm?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true ||
            lm?.isProviderEnabled(LocationManager.NETWORK_PROVIDER) == true
    }
    var permsGranted by remember {
        mutableStateOf(nearbyPermissions().all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        })
    }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()) { result ->
        permsGranted = result.values.all { it }
        status = if (permsGranted) "Permission দেওয়া হয়েছে। এখন Send বা Receive বেছে নাও।"
            else "Permission ছাড়া কাছের ফোন খোঁজা যাবে না।"
    }
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()) { picked = it }

    fun stopAll() {
        transferJob?.cancel(); transferJob = null
        try { activeSocket?.close() } catch (_: Exception) {}
        activeSocket = null; busy = false
    }
    DisposableEffect(visible) { onDispose { stopAll() } }

    fun startReceiving() {
        if (receiving) return
        receiving = true
        status = "Receive চালু: $deviceLabel — অন্য ফোন থেকে পাঠালে Accept চাইবে।"
        transferJob = scope.launch(Dispatchers.IO) {
            var server: ServerSocket? = null
            var nsd: NsdManager? = null
            var listener: NsdManager.RegistrationListener? = null
            try {
                server = ServerSocket(0)
                nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
                val info = NsdServiceInfo().apply {
                    serviceName = "TeleCloud $deviceLabel"
                    serviceType = NearbyLogic.SERVICE_TYPE
                    port = server.localPort
                }
                listener = object : NsdManager.RegistrationListener {
                    override fun onServiceRegistered(s: NsdServiceInfo) {}
                    override fun onRegistrationFailed(s: NsdServiceInfo, e: Int) {
                        scope.launch { status = "Discovery চালু হয়নি (code $e)। Wi-Fi চেক করো।" }
                    }
                    override fun onServiceUnregistered(s: NsdServiceInfo) {}
                    override fun onUnregistrationFailed(s: NsdServiceInfo, e: Int) {}
                }
                nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
                while (isActive) {
                    val socket = try { server.accept() } catch (_: Exception) { break }
                    activeSocket = socket
                    try {
                        handleIncoming(context, socket,
                            askAccept = { incoming ->
                                val deferred = CompletableDeferred<Boolean>()
                                withContext(Dispatchers.Main) {
                                    offer = incoming; offerDecision = deferred
                                }
                                deferred.await()
                            },
                            onProgress = { done, total, speed ->
                                scope.launch {
                                    progress = NearbyLogic.percent(done, total)
                                    progressText = "${NearbyLogic.humanBytes(done)} / " +
                                        "${NearbyLogic.humanBytes(total)} · ${NearbyLogic.humanBytes(speed)}/s"
                                }
                            },
                            onStatus = { msg -> scope.launch { status = msg } })
                    } catch (e: Exception) {
                        if (e !is CancellationException)
                            scope.launch { status = "Transfer থেমেছে — আবার পাঠালে resume হবে।" }
                    } finally {
                        try { socket.close() } catch (_: Exception) {}
                        withContext(Dispatchers.Main) { offer = null; busy = false }
                    }
                }
            } catch (e: Exception) {
                if (e !is CancellationException)
                    withContext(Dispatchers.Main) { status = "Receive চালু হয়নি: ${e.message}" }
            } finally {
                try { listener?.let { nsd?.unregisterService(it) } } catch (_: Exception) {}
                try { server?.close() } catch (_: Exception) {}
                withContext(Dispatchers.Main) { receiving = false }
            }
        }
    }

    fun startDiscovery() {
        if (discovering) return
        discovering = true; devices = emptyList()
        status = "কাছের TeleCloud ফোন খুঁজছি… দুই ফোন একই Wi-Fi-তে রাখো।"
        val nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(t: String) {}
            override fun onDiscoveryStopped(t: String) {}
            override fun onStartDiscoveryFailed(t: String, e: Int) {
                scope.launch { discovering = false; status = "Discovery চালু হয়নি (code $e)।" }
            }
            override fun onStopDiscoveryFailed(t: String, e: Int) {}
            override fun onServiceLost(s: NsdServiceInfo) {
                scope.launch { devices = devices.filterNot { it.name == s.serviceName } }
            }
            @Suppress("DEPRECATION")
            override fun onServiceFound(s: NsdServiceInfo) {
                if (s.serviceName.contains(ownSuffix)) return
                nsd.resolveService(s, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(si: NsdServiceInfo, e: Int) {}
                    override fun onServiceResolved(si: NsdServiceInfo) {
                        val host = si.host?.hostAddress ?: return
                        scope.launch {
                            val device = NearbyDevice(si.serviceName, host, si.port)
                            if (devices.none { it.host == host && it.port == si.port })
                                devices = devices + device
                            status = "ফোন পাওয়া গেছে — পাঠাতে নামে চাপ দাও।"
                        }
                    }
                })
            }
        }
        try {
            nsd.discoverServices(NearbyLogic.SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
            scope.launch {
                delay(30_000)
                try { nsd.stopServiceDiscovery(listener) } catch (_: Exception) {}
                discovering = false
                if (devices.isEmpty()) status =
                    "কোনো ফোন পাওয়া যায়নি। অন্য ফোনে Receive চালু আছে তো?"
            }
        } catch (e: Exception) {
            discovering = false; status = "Discovery হয়নি: ${e.message}"
        }
    }

    fun sendTo(device: NearbyDevice) {
        if (picked.isEmpty()) { status = "আগে ফাইল বেছে নাও।"; return }
        busy = true; progress = 0f
        transferJob = scope.launch(Dispatchers.IO) {
            try {
                for (uri in picked) {
                    val (name, size) = queryNameSize(context, uri)
                    withContext(Dispatchers.Main) {
                        status = "${device.name}-এ $name পাঠাচ্ছি… Accept-এর অপেক্ষা।"
                    }
                    Socket(device.host, device.port).use { socket ->
                        activeSocket = socket
                        socket.soTimeout = 120_000
                        val out = socket.getOutputStream()
                        val reader = socket.getInputStream().bufferedReader()
                        out.write(NearbyLogic.offerLine(name, size, deviceLabel)
                            .toByteArray(Charsets.UTF_8)); out.flush()
                        val reply = reader.readLine()
                            ?: throw IllegalStateException("অন্য ফোন সাড়া দেয়নি")
                        if (reply.startsWith("DECLINE")) {
                            withContext(Dispatchers.Main) { status = "অন্য ফোন Decline করেছে।" }
                            return@launch
                        }
                        val offset = reply.removePrefix("ACCEPT\t").toLongOrNull() ?: 0L
                        val input = context.contentResolver.openInputStream(uri)
                            ?: throw IllegalStateException("ফাইল খোলা যায়নি")
                        input.use { stream ->
                            var skipped = 0L
                            while (skipped < offset) {
                                val s = stream.skip(offset - skipped)
                                if (s <= 0) break; skipped += s
                            }
                            val buffer = ByteArray(64 * 1024)
                            var sent = offset
                            var lastTime = System.currentTimeMillis(); var lastBytes = sent
                            while (true) {
                                val read = stream.read(buffer)
                                if (read < 0) break
                                out.write(buffer, 0, read); sent += read
                                val now = System.currentTimeMillis()
                                if (now - lastTime >= 500) {
                                    val speed = (sent - lastBytes) * 1000 / (now - lastTime)
                                    lastTime = now; lastBytes = sent
                                    withContext(Dispatchers.Main) {
                                        progress = NearbyLogic.percent(sent, size)
                                        progressText = "${NearbyLogic.humanBytes(sent)} / " +
                                            "${NearbyLogic.humanBytes(size)} · " +
                                            "${NearbyLogic.humanBytes(speed)}/s"
                                    }
                                }
                            }
                            out.flush()
                        }
                        socket.shutdownOutput()
                        val done = reader.readLine()
                        withContext(Dispatchers.Main) {
                            progress = 1f
                            status = if (done == "DONE") "পাঠানো শেষ: $name ✅"
                                else "পাঠানো হয়েছে, অন্য ফোনে চেক করো: $name"
                        }
                    }
                }
            } catch (e: Exception) {
                if (e !is CancellationException) withContext(Dispatchers.Main) {
                    status = "Transfer থেমেছে — আবার পাঠালে যেখান থেকে থেমেছে সেখান থেকে resume হবে।"
                }
            } finally {
                withContext(Dispatchers.Main) { busy = false; activeSocket = null }
            }
        }
    }

    TcBottomSheet(visible = visible, onDismiss = { stopAll(); onDismiss() }) {
        Text("Nearby Share", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = TcInkNow)
        Text("TeleCloud থেকে TeleCloud — বড় ফাইলও Wi-Fi গতিতে, মাঝখানে থামলে resume।",
            color = TcMutedNow, fontSize = 13.sp)
        Spacer(Modifier.height(TcSpacing.md))
        if (!btOn || !wifiOn || !locationOn || !permsGranted) {
            Text("আগে এগুলো on করো:", fontWeight = FontWeight.Bold, color = TcInkNow)
            Spacer(Modifier.height(6.dp))
            if (!btOn) TcActionPill("Bluetooth on করো", {
                try { context.startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
                catch (_: Exception) {
                    context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                }
            }, Modifier.fillMaxWidth(), badgeIcon = Icons.Default.Bluetooth)
            if (!wifiOn) TcActionPill("Wi-Fi on করো", {
                try { context.startActivity(Intent(Settings.Panel.ACTION_WIFI)) }
                catch (_: Exception) {
                    context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
                }
            }, Modifier.fillMaxWidth(), badgeIcon = Icons.Default.Wifi)
            if (!locationOn) TcActionPill("Location on করো", {
                context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            }, Modifier.fillMaxWidth(), badgeIcon = Icons.Default.LocationOn)
            if (!permsGranted) TcActionPill("Permission দাও", {
                permLauncher.launch(nearbyPermissions())
            }, Modifier.fillMaxWidth(), badgeIcon = Icons.Default.Lock)
            Spacer(Modifier.height(TcSpacing.md))
        }
        Text(status, color = TcMutedNow, fontSize = 13.sp)
        if (busy || progress > 0f) {
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(progress = { progress },
                modifier = Modifier.fillMaxWidth(), color = TcBlue)
            if (progressText.isNotBlank())
                Text(progressText, color = TcMutedNow, fontSize = 12.sp)
        }
        Spacer(Modifier.height(TcSpacing.md))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TcActionPill("ফাইল বাছো (${picked.size})", { picker.launch(arrayOf("*/*")) },
                Modifier.weight(1f), badgeIcon = Icons.Default.FileOpen)
            TcBlackPill(if (discovering) "খুঁজছি…" else "ফোন খোঁজো",
                { if (!permsGranted) permLauncher.launch(nearbyPermissions()) else startDiscovery() },
                Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        TcActionPill(if (receiving) "Receive চালু আছে" else "Receive চালু করো",
            { if (!permsGranted) permLauncher.launch(nearbyPermissions()) else startReceiving() },
            Modifier.fillMaxWidth(), badgeIcon = Icons.Default.Download)
        devices.forEach { device ->
            Spacer(Modifier.height(8.dp))
            TcActionPill("📱 ${device.name} — পাঠাও", { if (!busy) sendTo(device) },
                Modifier.fillMaxWidth(), badgeIcon = Icons.Default.Send)
        }
        if (busy) {
            Spacer(Modifier.height(10.dp))
            TcActionPill("Cancel", { stopAll(); status = "বাতিল — আবার পাঠালে resume হবে।" },
                Modifier.fillMaxWidth(), badgeIcon = Icons.Default.Close)
        }
        Spacer(Modifier.height(TcSpacing.sm))
    }

    offer?.let { incoming ->
        AlertDialog(
            onDismissRequest = { offerDecision?.complete(false); offer = null },
            title = { Text("ফাইল আসছে") },
            text = { Text("${incoming.sender} পাঠাচ্ছে:\n${incoming.name}\n" +
                NearbyLogic.humanBytes(incoming.size)) },
            confirmButton = {
                TextButton(onClick = { offerDecision?.complete(true); offer = null }) {
                    Text("Accept")
                }
            },
            dismissButton = {
                TextButton(onClick = { offerDecision?.complete(false); offer = null }) {
                    Text("Decline")
                }
            })
    }
}

private fun queryNameSize(context: Context, uri: Uri): Pair<String, Long> {
    var name = "file"; var size = -1L
    context.contentResolver.query(uri,
        arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use {
        if (it.moveToFirst()) {
            name = it.getString(0) ?: name
            if (!it.isNull(1)) size = it.getLong(1)
        }
    }
    if (size < 0) size = context.contentResolver.openAssetFileDescriptor(uri, "r")
        ?.use { it.length } ?: 0L
    return NearbyLogic.sanitize(name) to size
}

private suspend fun handleIncoming(
    context: Context, socket: Socket,
    askAccept: suspend (IncomingOffer) -> Boolean,
    onProgress: (Long, Long, Long) -> Unit,
    onStatus: (String) -> Unit
) {
    val input = socket.getInputStream()
    val header = StringBuilder()
    while (true) {
        val b = input.read()
        if (b < 0) return
        if (b == '\n'.code) break
        header.append(b.toChar())
        if (header.length > 4096) return
    }
    val (name, size, sender) = NearbyLogic.parseOffer(header.toString()) ?: return
    val out = socket.getOutputStream()
    if (!askAccept(IncomingOffer(name, size, sender))) {
        out.write("DECLINE\n".toByteArray()); out.flush()
        onStatus("Decline করা হয়েছে: $name")
        return
    }
    val dir = File(Environment.getExternalStoragePublicDirectory(
        Environment.DIRECTORY_DOWNLOADS), "TeleCloudNearby").apply { mkdirs() }
    val part = File(dir, NearbyLogic.partName(name, size))
    val offset = NearbyLogic.resumeOffset(if (part.exists()) part.length() else 0L, size)
    out.write("ACCEPT\t$offset\n".toByteArray()); out.flush()
    onStatus(if (offset > 0) "Resume হচ্ছে: $name" else "আসছে: $name")
    var received = offset
    var lastTime = System.currentTimeMillis(); var lastBytes = received
    FileOutputStream(part, offset > 0).use { fileOut ->
        val buffer = ByteArray(64 * 1024)
        while (received < size) {
            val read = input.read(buffer, 0,
                minOf(buffer.size.toLong(), size - received).toInt())
            if (read < 0) break
            fileOut.write(buffer, 0, read); received += read
            val now = System.currentTimeMillis()
            if (now - lastTime >= 500) {
                onProgress(received, size, (received - lastBytes) * 1000 / (now - lastTime))
                lastTime = now; lastBytes = received
            }
        }
        fileOut.flush()
    }
    onProgress(received, size, 0)
    if (received == size) {
        var target = File(dir, name)
        var n = 1
        while (target.exists()) {
            val dot = name.lastIndexOf('.')
            target = File(dir, if (dot > 0)
                "${name.substring(0, dot)} ($n)${name.substring(dot)}" else "$name ($n)")
            n++
        }
        if (part.renameTo(target)) {
            out.write("DONE\n".toByteArray()); out.flush()
            onStatus("পাওয়া গেছে: Download/TeleCloudNearby/${target.name} ✅")
        } else onStatus("ফাইল সেভ হয়নি — আবার চেষ্টা করো।")
    } else {
        onStatus("মাঝখানে থেমেছে (${NearbyLogic.humanBytes(received)}) — আবার পাঠালে resume হবে।")
    }
}

package app.telecloud.cloud

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.roundToInt

data class DocViewerState(val uri: Uri, val name: String, val size: Long, val cloud: Boolean)
data class StarredEntry(val key: String, val name: String, val meta: String, val uri: String = "", val cloud: Boolean = false)

object StarredStore {
    private fun prefs(c: Context) = c.getSharedPreferences("telecloud_starred_entries", Context.MODE_PRIVATE)
    fun load(c: Context): List<StarredEntry> = try {
        val a = JSONArray(prefs(c).getString("entries", "[]"))
        (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { StarredEntry(it.optString("key"), it.optString("name"), it.optString("meta"), it.optString("uri"), it.optBoolean("cloud")) } }
            .filter { it.key.isNotBlank() && it.name.isNotBlank() }
    } catch (_: Exception) { emptyList() }
    fun put(c: Context, e: StarredEntry) { save(c, load(c).filterNot { it.key == e.key } + e) }
    fun remove(c: Context, key: String) { save(c, load(c).filterNot { it.key == key }) }
    private fun save(c: Context, list: List<StarredEntry>) {
        val a = JSONArray(); list.forEach { a.put(JSONObject().put("key", it.key).put("name", it.name).put("meta", it.meta).put("uri", it.uri).put("cloud", it.cloud)) }
        prefs(c).edit().putString("entries", a.toString()).apply()
    }
}

fun isDocPreviewable(name: String): Boolean =
    name.substringAfterLast('.', "").lowercase() in setOf("pdf","txt","md","log","csv","tsv","json","xml","html","htm","kt","java","py","js","ts","css","ini","yaml","yml")

private data class DocContent(val pages: List<Bitmap?>, val texts: List<String>, val label: String) {
    val count get() = maxOf(pages.size, texts.size, 1)
}

private suspend fun loadDoc(c: Context, doc: DocViewerState): DocContent = withContext(Dispatchers.IO) {
    val ext = doc.name.substringAfterLast('.', "").lowercase()
    if (ext == "pdf") {
        var fd: ParcelFileDescriptor? = null; var renderer: PdfRenderer? = null
        try {
            fd = if (doc.uri.scheme == "file") ParcelFileDescriptor.open(File(doc.uri.path ?: ""), ParcelFileDescriptor.MODE_READ_ONLY)
                 else c.contentResolver.openFileDescriptor(doc.uri, "r")
            renderer = PdfRenderer(fd!!)
            val pages = (0 until minOf(renderer.pageCount, 100)).map { i ->
                renderer.openPage(i).use { page ->
                    val w = 900; val h = (w * page.height / page.width.coerceAtLeast(1)).coerceIn(600, 1600)
                    Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { bmp ->
                        bmp.eraseColor(android.graphics.Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    }
                }
            }
            return@withContext DocContent(pages, emptyList(), "PDF")
        } finally { try { renderer?.close() } catch (_: Exception) {}; try { fd?.close() } catch (_: Exception) {} }
    }
    val text = c.contentResolver.openInputStream(doc.uri)?.bufferedReader()?.use { it.readText().take(2_000_000) }
        ?: throw IllegalStateException("Could not read document")
    val lines = text.lines()
    val chunks = if (lines.isEmpty()) listOf("") else lines.chunked(42).map { it.joinToString("\n") }
    DocContent(emptyList(), chunks, ext.uppercase())
}

@Composable
fun DocViewerScreen(doc: DocViewerState, onClose: () -> Unit, onTransfer: () -> Unit) {
    val context = LocalContext.current
    var content by remember(doc.uri) { mutableStateOf<DocContent?>(null) }
    var error by remember(doc.uri) { mutableStateOf<String?>(null) }
    var page by remember(doc.uri) { mutableIntStateOf(1) }
    var zoom by remember(doc.uri) { mutableFloatStateOf(1f) }
    var more by remember { mutableStateOf(false) }
    var starred by remember(doc.uri) { mutableStateOf(StarredStore.load(context).any { it.key == doc.uri.toString() }) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(doc.uri) {
        try { content = loadDoc(context, doc) } catch (e: Exception) { error = e.message ?: "Could not open document" }
    }
    val total = content?.count ?: 1
    fun share() {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = context.contentResolver.getType(doc.uri) ?: "*/*"
            putExtra(Intent.EXTRA_STREAM, doc.uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { context.startActivity(Intent.createChooser(intent, "Share")) }
    }
    fun go(n: Int) { page = n.coerceIn(1, total); scope.launch { listState.animateScrollToItem(page - 1) } }
    // UI file .screen.active: screen-in .34s cubic-bezier(.22,1,.36,1), translateX(34px)->0.
    val enter = remember { Animatable(34f) }
    LaunchedEffect(Unit) { enter.animateTo(0f, tween(340, easing = TcEase)) }
    val density = LocalDensity.current
    Column(Modifier.fillMaxSize().graphicsLayer { translationX = with(density) { enter.value.dp.toPx() } }.background(Color(0xFF2B2F36))) {
        Row(Modifier.fillMaxWidth().background(Color(0xFF1D2026)).padding(start = 12.dp, end = 12.dp, top = 52.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose, modifier = Modifier.size(44.dp)) { Icon(Icons.Default.ArrowBack, "Back", tint = Color.White, modifier = Modifier.size(26.dp)) }
            Column(Modifier.weight(1f)) {
                Text(doc.name, color = Color.White, fontSize = 16.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${content?.label ?: doc.name.substringAfterLast('.', "Document").uppercase()} · $total ${if (content?.label == "CSV" || content?.label == "TSV") "sheets" else if (total == 1) "page" else "pages"}${if (doc.size > 0) " · " + tcFormatSize(doc.size) else ""}",
                    color = Color(0xFFB9C0CB), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = { share() }, modifier = Modifier.size(44.dp)) { Icon(Icons.Default.Share, "Share document", tint = Color.White, modifier = Modifier.size(26.dp)) }
            Box {
                IconButton(onClick = { more = true }, modifier = Modifier.size(44.dp)) { Icon(Icons.Default.MoreVert, "More actions", tint = Color.White, modifier = Modifier.size(26.dp)) }
                DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                    DropdownMenuItem(text = { Text("File info") }, leadingIcon = { Icon(Icons.Default.Description, null) }, onClick = { more = false; TcToaster.show("${doc.name} · ${tcFormatSize(doc.size)}") })
                    DropdownMenuItem(text = { Text(if (starred) "Remove star" else "Star") }, leadingIcon = { Icon(if (starred) Icons.Default.Star else Icons.Default.StarBorder, null) }, onClick = {
                        more = false
                        if (starred) StarredStore.remove(context, doc.uri.toString()) else StarredStore.put(context, StarredEntry(doc.uri.toString(), doc.name, "${if (doc.cloud) "Cloud" else "Device"} · ${tcFormatSize(doc.size)}", doc.uri.toString(), doc.cloud))
                        starred = !starred; TcToaster.show(if (starred) "Starred" else "Star removed")
                    })
                    DropdownMenuItem(text = { Text(if (doc.cloud) "Download" else "Upload to Telegram") }, leadingIcon = { Icon(if (doc.cloud) Icons.Default.Download else Icons.Default.Upload, null) }, onClick = { more = false; onTransfer() })
                    DropdownMenuItem(text = { Text("Share") }, leadingIcon = { Icon(Icons.Default.Share, null) }, onClick = { more = false; share() })
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                error != null -> Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.Description, null, tint = Color.White, modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(12.dp)); Text(error!!, color = Color.White, fontSize = 15.sp)
                }
                content == null -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
                else -> LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 26.dp), verticalArrangement = Arrangement.spacedBy(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    itemsIndexed((0 until total).toList()) { i, _ ->
                        val width = (340f * zoom).dp
                        Box(Modifier.width(width).clip(RoundedCornerShape(6.dp)).background(Color.White).padding((24f * zoom).dp)) {
                            val bmp = content!!.pages.getOrNull(i)
                            if (bmp != null) Image(bmp.asImageBitmap(), "Page ${i + 1}", Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
                            else Text(content!!.texts.getOrNull(i).orEmpty(), color = Color(0xFF20242B), fontSize = (13.5f * zoom).sp, lineHeight = (21f * zoom).sp,
                                fontFamily = if (doc.name.substringAfterLast('.', "").lowercase() in setOf("kt","java","py","js","ts","css","json","xml")) FontFamily.Monospace else FontFamily.Default)
                            Text("${i + 1}", color = Color(0xFF9AA3AF), fontSize = 11.5.sp, modifier = Modifier.align(Alignment.BottomCenter))
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().background(Color(0xFF1D2026)).padding(horizontal = 14.dp, vertical = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { zoom = (zoom - 0.2f).coerceAtLeast(0.7f); TcToaster.show("Zoom ${(zoom * 100).roundToInt()}%") }, modifier = Modifier.size(42.dp)) { Icon(Icons.Default.Remove, "Zoom out", tint = Color.White) }
            IconButton(onClick = { go(page - 1) }, modifier = Modifier.size(42.dp)) { Icon(Icons.Default.ChevronLeft, "Previous page", tint = Color.White) }
            Text("$page / $total", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.widthIn(min = 86.dp).clip(RoundedCornerShape(999.dp)).background(Color.White.copy(alpha = 0.1f)).padding(horizontal = 14.dp, vertical = 8.dp))
            IconButton(onClick = { go(page + 1) }, modifier = Modifier.size(42.dp)) { Icon(Icons.Default.ChevronRight, "Next page", tint = Color.White) }
            IconButton(onClick = { zoom = (zoom + 0.2f).coerceAtMost(1.8f); TcToaster.show("Zoom ${(zoom * 100).roundToInt()}%") }, modifier = Modifier.size(42.dp)) { Icon(Icons.Default.Add, "Zoom in", tint = Color.White) }
        }
        Row(Modifier.fillMaxWidth().background(Color(0xFF1D2026)).padding(start = 34.dp, end = 34.dp, top = 6.dp, bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Triple(if (doc.cloud) Icons.Default.CloudDownload else Icons.Default.CloudUpload, if (doc.cloud) "Download" else "Upload", onTransfer),
                   Triple(Icons.Default.Share, "Share", { share() })).forEach { (icon, label, action) ->
                Column(Modifier.weight(1f).heightIn(min = 60.dp).clip(RoundedCornerShape(18.dp)).clickable { action() }.padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Icon(icon, label, tint = Color.White, modifier = Modifier.size(27.dp)); Spacer(Modifier.height(5.dp))
                    Text(label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

fun copyText(context: Context, label: String, text: String) {
    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText(label, text))
}

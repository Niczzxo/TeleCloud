package app.telecloud.cloud

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.content.ContentValues
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import org.drinkless.tdlib.TdApi
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.net.URLEncoder

/** Pure link rules, unit-tested. No fake public download link is invented:
 * file links are Telegram message links (members/public chats only) and
 * folder links are Telegram invite links with real expiry/revoke. */
object ShareLinkLogic {
    fun expiryEpochSeconds(days: Int, nowMs: Long = System.currentTimeMillis()): Int =
        if (days <= 0) 0 else ((nowMs / 1000L) + days * 86400L).toInt()
    fun isSafeTelegramLink(url: String): Boolean {
        val u = url.trim()
        return (u.startsWith("https://t.me/") || u.startsWith("https://telegram.me/")) &&
            !u.contains(' ') && u.length > 14
    }
    /** Members-only private supergroup/channel message link
     * (https://t.me/c/<internal id>/<message id>). TDLib message ids
     * are server id shifted left 20 bits. Null when the chat is not a
     * supergroup/channel or the message has no server id yet. */
    fun privateMessageLink(chatId: Long, messageId: Long): String? {
        if (chatId >= -1_000_000_000_000L) return null
        val internalId = -chatId - 1_000_000_000_000L
        val serverMessageId = messageId shr 20
        if (internalId <= 0L || serverMessageId <= 0L) return null
        return "https://t.me/c/$internalId/$serverMessageId"
    }
    fun teleCloudDeepLink(url: String): String =
        "telecloud://share?url=" + URLEncoder.encode(url, "UTF-8")
    fun parseDeepLink(uriText: String?): String? {
        if (uriText.isNullOrBlank()) return null
        val marker = "url="
        val i = uriText.indexOf(marker)
        if (!uriText.startsWith("telecloud://share") || i < 0) return null
        val decoded = try { URLDecoder.decode(uriText.substring(i + marker.length), "UTF-8") }
            catch (_: Exception) { return null }
        return decoded.takeIf { isSafeTelegramLink(it) }
    }
    fun wifiPayload(ssid: String, password: String, security: String = "WPA"): String {
        fun esc(v: String) = v.replace("\\", "\\\\").replace(";", "\\;")
            .replace(",", "\\,").replace(":", "\\:")
        return "WIFI:T:$security;S:${esc(ssid)};P:${esc(password)};;"
    }
    fun contactPayload(name: String, phone: String, email: String = ""): String =
        "BEGIN:VCARD\nVERSION:3.0\nFN:$name\nTEL:$phone" +
            (if (email.isBlank()) "" else "\nEMAIL:$email") + "\nEND:VCARD"
    fun expiryLabel(epochSeconds: Int): String = when {
        epochSeconds <= 0 -> "No expiry"
        epochSeconds * 1000L < System.currentTimeMillis() -> "Expired"
        else -> "Expires " + java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.ENGLISH)
            .format(java.util.Date(epochSeconds * 1000L))
    }
}

data class StoredShareLink(
    val title: String, val url: String, val chatId: Long,
    val kind: String, val expiryEpochSeconds: Int, val createdMs: Long
)

object ShareLinkStore {
    private fun prefs(c: Context) = c.getSharedPreferences("telecloud_share_links", Context.MODE_PRIVATE)
    fun list(c: Context): List<StoredShareLink> = try {
        val a = JSONArray(prefs(c).getString("links", "[]"))
        (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val url = o.optString("url")
            if (!ShareLinkLogic.isSafeTelegramLink(url)) null else StoredShareLink(
                o.optString("title"), url, o.optLong("chatId"), o.optString("kind"),
                o.optInt("expiry"), o.optLong("created"))
        }
    } catch (_: Exception) { emptyList() }
    fun add(c: Context, link: StoredShareLink) {
        val next = (listOf(link) + list(c).filterNot { it.url == link.url }).take(100)
        save(c, next)
    }
    fun remove(c: Context, url: String) = save(c, list(c).filterNot { it.url == url })
    private fun save(c: Context, links: List<StoredShareLink>) {
        val a = JSONArray()
        links.forEach { a.put(JSONObject().put("title", it.title).put("url", it.url)
            .put("chatId", it.chatId).put("kind", it.kind).put("expiry", it.expiryEpochSeconds)
            .put("created", it.createdMs)) }
        prefs(c).edit().putString("links", a.toString()).apply()
    }
}

/** Real Telegram links through TDLib. Callbacks on TDLib thread. */
object TelegramShareLinks {
    fun messageLink(context: Context, chatId: Long, messageId: Long, cb: (String?, String?) -> Unit) {
        if (chatId == 0L || messageId == 0L) { cb(null, "Open the file from its Telegram folder first."); return }
        val sent = TelegramClientHub.get(context).sendRaw(
            TdApi.GetMessageLink(chatId, messageId, 0, 0, "", false, false)) { r ->
            // Private folders often get no public message link from
            // TDLib; fall back to the members-only t.me/c link so the
            // QR code always shows instead of an error with no QR.
            val fallback = ShareLinkLogic.privateMessageLink(chatId, messageId)
            when (r) {
                is TdApi.MessageLink -> if (ShareLinkLogic.isSafeTelegramLink(r.link)) cb(r.link, null)
                    else if (fallback != null) cb(fallback, null)
                    else cb(null, "Telegram did not return a shareable link for this file.")
                is TdApi.Error -> if (fallback != null) cb(fallback, null)
                    else cb(null, r.message.ifBlank { "Could not create link." })
                else -> if (fallback != null) cb(fallback, null)
                    else cb(null, "Could not create link.")
            }
        }
        if (!sent) cb(null, "Connect Telegram first.")
    }
    fun inviteLink(context: Context, chatId: Long, title: String, expiryDays: Int,
                   cb: (StoredShareLink?, String?) -> Unit) {
        if (chatId == 0L) { cb(null, "Folder is not ready yet."); return }
        val expiry = ShareLinkLogic.expiryEpochSeconds(expiryDays)
        val sent = TelegramClientHub.get(context).sendRaw(
            TdApi.CreateChatInviteLink(chatId, "TeleCloud", expiry, 0, false)) { r ->
            when (r) {
                is TdApi.ChatInviteLink -> {
                    val link = StoredShareLink(title, r.inviteLink, chatId, "Folder invite",
                        r.expirationDate, System.currentTimeMillis())
                    if (ShareLinkLogic.isSafeTelegramLink(r.inviteLink)) {
                        ShareLinkStore.add(context, link); cb(link, null)
                    } else cb(null, "Telegram did not return a valid invite link.")
                }
                is TdApi.Error -> cb(null, r.message.ifBlank { "Could not create invite link." })
                else -> cb(null, "Could not create invite link.")
            }
        }
        if (!sent) cb(null, "Connect Telegram first.")
    }
    fun revoke(context: Context, link: StoredShareLink, cb: (Boolean, String?) -> Unit) {
        if (link.kind != "Folder invite") { ShareLinkStore.remove(context, link.url); cb(true, null); return }
        val sent = TelegramClientHub.get(context).sendRaw(
            TdApi.RevokeChatInviteLink(link.chatId, link.url)) { r ->
            if (r is TdApi.Error) cb(false, r.message) else {
                ShareLinkStore.remove(context, link.url); cb(true, null)
            }
        }
        if (!sent) cb(false, "Connect Telegram first.")
    }
}

fun tcQrBitmap(text: String, sizePx: Int = 720): Bitmap? = try {
    val hints = mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
        EncodeHintType.MARGIN to 2, EncodeHintType.CHARACTER_SET to "UTF-8")
    val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
    Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.RGB_565).apply {
        for (y in 0 until sizePx) for (x in 0 until sizePx)
            setPixel(x, y, if (matrix[x, y]) android.graphics.Color.rgb(16,24,40)
                else android.graphics.Color.WHITE)
    }
} catch (e: Exception) { TcLog.w("qr_encode", e); null }

@Composable
fun TcQrCode(link: String, modifier: Modifier = Modifier, darkStyle: Boolean = false) {
    val animations = LocalTcAnimationsEnabled.current
    var shown by remember(link) { mutableStateOf(false) }
    LaunchedEffect(link) { shown = true }
    val scale by animateFloatAsState(if (shown) 1f else 0.92f,
        tween(if (animations) 380 else 0, easing = TcSpringEasing), label = "qrIn")
    val bitmap = remember(link) { tcQrBitmap(link) }
    Box(modifier.graphicsLayer { scaleX = scale; scaleY = scale }
        .clip(RoundedCornerShape(24.dp))
        .background(if (darkStyle) Color(0xFF101828) else Color.White)
        .border(1.dp, TcBlue.copy(alpha = 0.35f), RoundedCornerShape(24.dp))
        .padding(14.dp), contentAlignment = Alignment.Center) {
        if (bitmap != null) {
            Image(bitmap.asImageBitmap(), "QR code for share link", Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center).size(46.dp).clip(CircleShape)
                .background(Color.White).padding(5.dp),
                contentAlignment = Alignment.Center) {
                TeleCloudLogo(modifier = Modifier.size(36.dp))
            }
        }
        else Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.QrCode2, "QR unavailable", tint = TcMutedNow,
                modifier = Modifier.size(44.dp))
            Spacer(Modifier.height(TcSpacing.sm))
            Text("QR unavailable", color = TcMutedNow, fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Link + QR sheet: skeleton handoff while creating, button-to-progress,
 * magnetic copy button, hold-to-confirm revoke, liquid heart favourite. */
@Composable
fun ShareLinkSheet(
    visible: Boolean, title: String, link: String?, loading: Boolean,
    error: String?, note: String, expiryDays: Int? = null,
    onExpiryDays: ((Int) -> Unit)? = null, onCreate: (() -> Unit)? = null,
    onRevoke: (() -> Unit)? = null, onDismiss: () -> Unit,
    album: List<StoredShareLink> = emptyList(),
    sourceChatId: Long = 0L, sourceMessageId: Long = 0L
) {
    var albumIndex by remember(album) { mutableIntStateOf(0) }
    val albumItem = album.getOrNull(albumIndex)
    val effectiveLink = albumItem?.url ?: link
    val effectiveTitle = albumItem?.title ?: title
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var favourite by remember(title, link) { mutableStateOf(
        link != null && context.getSharedPreferences("telecloud_qr", Context.MODE_PRIVATE)
            .getStringSet("favourites", emptySet())?.contains(link) == true) }
    var darkQr by remember { mutableStateOf(false) }
    var scannerOpen by remember { mutableStateOf(false) }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Link + QR", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = TcInkNow)
                Text(effectiveTitle, fontSize = 13.sp, color = TcMutedNow, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = { scannerOpen = true }) {
                Icon(Icons.Default.QrCodeScanner, "Scan QR", tint = TcBlue)
            }
            IconButton(onClick = {
                favourite = !favourite
                if (link != null) {
                    val prefs = context.getSharedPreferences("telecloud_qr", Context.MODE_PRIVATE)
                    val set = (prefs.getStringSet("favourites", emptySet()) ?: emptySet()).toMutableSet()
                    if (favourite) set.add(link) else set.remove(link)
                    prefs.edit().putStringSet("favourites", set).apply()
                }
                haptics.performHapticFeedback(HapticFeedbackType.LongPress) }) {
                Icon(if (favourite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    "Favourite link", tint = if (favourite) Color(0xFFE5484D) else TcMutedNow)
            }
        }
        Spacer(Modifier.height(TcSpacing.md))
        if (false && expiryDays != null && onExpiryDays != null) {
            Text("Link expiry", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TcInkNow)
            Spacer(Modifier.height(TcSpacing.sm))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to "Never", 1 to "1 day", 7 to "7 days", 30 to "30 days").forEach { (d, label) ->
                    val selected = expiryDays == d
                    Box(Modifier.clip(CircleShape)
                        .background(if (selected) TcSelectedNow else TcSkeletonNow)
                        .clickable { onExpiryDays(d) }
                        .padding(horizontal = 13.dp, vertical = 8.dp)) {
                        Text(label, fontSize = 12.5.sp,
                            color = if (selected) TcSelectedFgNow else TcInkNow)
                    }
                }
            }
            Spacer(Modifier.height(TcSpacing.md))
        }
        AnimatedVisibility(visible = loading, enter = fadeIn(), exit = fadeOut(tween(0))) {
            Box(Modifier.fillMaxWidth().height(210.dp).clip(RoundedCornerShape(24.dp))
                .background(TcSkeletonNow), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = TcBlue)
            }
        }
        if (!loading && effectiveLink != null) {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
                .background(if (darkQr) Color(0xFF101828) else TcSkeletonNow)
                .padding(TcSpacing.lg), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    TcQrCode(effectiveLink, Modifier.size(218.dp), darkStyle = darkQr)
                    Spacer(Modifier.height(TcSpacing.sm))
                    Text(effectiveTitle, color = if (darkQr) Color.White else TcInkNow,
                        fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text("TeleCloud Link + QR", color = TcBlue, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(TcSpacing.sm))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TcActionPill(if (darkQr) "Light QR" else "Dark QR", { darkQr = !darkQr },
                    Modifier.weight(1f), badgeIcon = Icons.Default.DarkMode)
                TcActionPill("Save QR", { saveQrImage(context, effectiveLink, effectiveTitle) },
                    Modifier.weight(1f), badgeIcon = Icons.Default.Download)
                TcActionPill("QR card", { shareQrCard(context, effectiveLink, effectiveTitle) },
                    Modifier.weight(1f), badgeIcon = Icons.Default.Share)
            }
            if (album.size > 1) {
                Spacer(Modifier.height(TcSpacing.sm))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { albumIndex = (albumIndex - 1 + album.size) % album.size }) {
                        Text("‹ Prev") }
                    Text("QR album ${albumIndex + 1} / ${album.size}",
                        color = TcMutedNow, fontSize = 12.5.sp)
                    TextButton(onClick = { albumIndex = (albumIndex + 1) % album.size }) {
                        Text("Next ›") }
                }
            }
            Spacer(Modifier.height(TcSpacing.md))
            Text(effectiveLink, fontSize = 13.sp, color = TcBlue, maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(TcSkeletonNow).padding(TcSpacing.md))
            Spacer(Modifier.height(TcSpacing.md))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TcBlackPill("Copy link", {

                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("TeleCloud link", effectiveLink))
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    TcToaster.show("Link copied")
                }, Modifier.weight(1f).tcMagneticPress())
                TcActionPill("Share", {
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"; putExtra(Intent.EXTRA_TEXT, effectiveLink)
                    }, "Share link"))
                }, Modifier.weight(1f), badgeIcon = Icons.Default.Share)
                TcActionPill("Open", {
                    try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(effectiveLink))) }
                    catch (_: Exception) { TcToaster.show("No app can open this link.") }
                }, Modifier.weight(1f), badgeIcon = Icons.Default.OpenInNew)
            }
        }
        if (!loading && effectiveLink == null && onCreate != null) {
            TcBlackPill(when {
                    loading -> "Creating…"
                    error != null -> "Try again"
                    else -> "Create link + QR"
                },
                { onCreate() }, Modifier.fillMaxWidth().tcMagneticPress(), loading = loading)
        }
        if (error != null) {
            Spacer(Modifier.height(TcSpacing.sm))
            Text(error, color = Color(0xFFB3261E), fontSize = 13.sp)
        }

        if (sourceChatId != 0L && sourceMessageId != 0L) {
            var botUsername by remember { mutableStateOf(BotDownloadLinks.savedUsername(context)) }
            var botLink by remember { mutableStateOf<String?>(null) }
            var botBusy by remember { mutableStateOf(false) }
            var botError by remember { mutableStateOf<String?>(null) }
            Spacer(Modifier.height(TcSpacing.md))
            Text("Bot download link", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TcInkNow)
            Text("Anyone with this link downloads from your own bot. " +
                "Create the bot with @BotFather and run server/telecloud_bot.py; " +
                "the token never enters this app.",
                color = TcMutedNow, fontSize = 12.5.sp)
            Spacer(Modifier.height(TcSpacing.sm))
            OutlinedTextField(botUsername, { botUsername = it },
                label = { Text("Your bot username") }, singleLine = true,
                modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(TcSpacing.sm))
            TcBlackPill(if (botBusy) "Creating bot link…" else "Create bot download link", {
                botBusy = true; botError = null
                BotDownloadLinks.createBotLink(context, botUsername, sourceChatId, sourceMessageId) { link, err ->
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        botBusy = false; botLink = link; botError = err
                        if (link != null) ShareLinkStore.add(context, StoredShareLink(
                            effectiveTitle, link, sourceChatId, "Bot download", 0,
                            System.currentTimeMillis()))
                    }
                }
            }, Modifier.fillMaxWidth(), loading = botBusy)
            if (botError != null) {
                Spacer(Modifier.height(TcSpacing.sm))
                Text(botError!!, color = Color(0xFFB3261E), fontSize = 13.sp)
            }
            if (botLink != null) {
                Spacer(Modifier.height(TcSpacing.sm))
                Text(botLink!!, fontSize = 13.sp, color = TcBlue, maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(TcSkeletonNow).padding(TcSpacing.md))
                Spacer(Modifier.height(TcSpacing.sm))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TcBlackPill("Copy bot link", {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("TeleCloud bot link", botLink))
                        TcToaster.show("Bot link copied")
                    }, Modifier.weight(1f))
                    TcActionPill("Share", {
                        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"; putExtra(Intent.EXTRA_TEXT, botLink)
                        }, "Share bot link"))
                    }, Modifier.weight(1f), badgeIcon = Icons.Default.Share)
                }
            }
        }
        Spacer(Modifier.height(TcSpacing.sm))
        Text(note, color = TcMutedNow, fontSize = 12.5.sp)
        if (effectiveLink != null && onRevoke != null) {
            Spacer(Modifier.height(TcSpacing.md))
            TcHoldToConfirmButton("Hold to revoke link", onConfirm = onRevoke)
        }
        Spacer(Modifier.height(TcSpacing.sm))
    }
    QrScannerSheet(visible = scannerOpen, onDismiss = { scannerOpen = false })
}

fun saveQrImage(context: Context, link: String, title: String) {
    val bitmap = tcQrBitmap(link, 1024) ?: run { TcToaster.show("Could not create QR image."); return }
    try {
        val name = "TeleCloud-QR-" + System.currentTimeMillis() + ".png"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= 29)
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/TeleCloud")
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("no uri")
        context.contentResolver.openOutputStream(uri)?.use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        } ?: error("no stream")
        TcToaster.show("QR image saved to Pictures/TeleCloud")
    } catch (e: Exception) { TcLog.w("qr_save", e); TcToaster.show("Could not save QR image.") }
}

fun shareQrCard(context: Context, link: String, title: String) {
    try {
        val qr = tcQrBitmap(link, 760) ?: error("qr")
        val card = Bitmap.createBitmap(900, 1150, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(card)
        canvas.drawColor(android.graphics.Color.rgb(16, 24, 40))
        canvas.drawBitmap(qr, 70f, 90f, null)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE; textSize = 44f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        canvas.drawText(title.take(28), 70f, 950f, paint)
        paint.textSize = 34f; paint.color = android.graphics.Color.rgb(90, 141, 255)
        canvas.drawText("TeleCloud Link + QR", 70f, 1010f, paint)
        paint.textSize = 27f; paint.color = android.graphics.Color.LTGRAY
        canvas.drawText(link.take(52), 70f, 1070f, paint)
        val file = File(context.cacheDir, "telecloud-qr-card.png")
        FileOutputStream(file).use { card.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type = "image/png"; putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }, "Share QR card"))
    } catch (e: Exception) { TcLog.w("qr_card_share", e); TcToaster.show("Could not share QR card.") }
}

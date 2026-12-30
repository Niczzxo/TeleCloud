package app.telecloud.cloud

import android.content.Context
import android.graphics.BitmapFactory
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.Calendar
import java.util.UUID

/**
 * TeleCloud Home dashboard + cloud-folder organisation layer.
 * Folders, colours, subfolders and stars are stored on this device;
 * files themselves live in the user's Telegram account.
 */
data class TeleCloudFolder(
    val id: String,
    val name: String,
    val colorArgb: Long,
    val parentId: String? = null,
    val starred: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val lastOpenedAt: Long = 0L,
    val telegramChatId: Long? = null,
    // Category picked in the New Folder dialog ("photos", "videos",
    // "audio", "documents" or "others"), pre-selected from the screen
    // the folder was created on. It decides which category group the
    // folder topic is created in. Subfolders inherit the parent value.
    // "mixed" only remains on folders made before the picker returned:
    // their group is decided by the first upload, then fixed.
    val category: String = "mixed",
    val chatKind: String = "topic"
)

/** The one folder colour palette, shared by create, edit, the
 * long-press colour picker and every screen that shows a folder. */
internal val TeleCloudFolderPalette = listOf(
    0xFF12171BL, 0xFF5A8DFFL, 0xFF34A853L, 0xFFF3B539L,
    0xFFEA4335L, 0xFF9C27B0L, 0xFF00ACC1L, 0xFFFF7043L
)

private val FolderPalette: List<Long> get() = TeleCloudFolderPalette

class CloudFolderStore(context: Context) {
    private val prefs = context.getSharedPreferences("telecloud_cloud_folders", Context.MODE_PRIVATE)

    fun load(): List<TeleCloudFolder> {
        val raw = prefs.getString("folders", "[]") ?: "[]"
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                val id = item.optString("id", "")
                val name = item.optString("name", "").trim()
                if (id.isBlank() || name.isBlank()) null else TeleCloudFolder(
                    id = id,
                    name = name,
                    colorArgb = item.optLong("color", FolderPalette[0]),
                    parentId = item.optString("parentId", "").ifBlank { null },
                    starred = item.optBoolean("starred", false),
                    createdAt = item.optLong("createdAt", 0L),
                    lastOpenedAt = item.optLong("lastOpenedAt", 0L),
                    telegramChatId = item.optLong("telegramChatId", 0L).takeIf { it != 0L },
                    category = item.optString("category", "mixed"),
                    chatKind = item.optString("chatKind", "topic")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun save(folders: List<TeleCloudFolder>) {
        val array = JSONArray()
        folders.forEach { folder ->
            array.put(
                JSONObject()
                    .put("id", folder.id)
                    .put("name", folder.name)
                    .put("color", folder.colorArgb)
                    .put("parentId", folder.parentId ?: "")
                    .put("starred", folder.starred)
                    .put("createdAt", folder.createdAt)
                    .put("lastOpenedAt", folder.lastOpenedAt)
                    .put("telegramChatId", folder.telegramChatId ?: 0L)
                    .put("category", folder.category)
                    .put("chatKind", folder.chatKind)
            )
        }
        prefs.edit().putString("folders", array.toString()).apply()
    }
}

@Composable
fun CloudFoldersScreen(
    telegramConnected: Boolean,
    accountName: String,
    cloudFileCount: Int,
    rootUri: Uri?,
    onConnectTelegram: () -> Unit,
    onChooseLocalFolder: () -> Unit,
    onOpenLibrary: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onSearch: () -> Unit,
    onUpload: (TeleCloudFolder?) -> Unit,
    onOpenOverview: () -> Unit,
    onRefresh: () -> Unit = {},
    vaultOpenSignal: Int = 0,
    onVaultClosed: () -> Unit = {},
    // Screen the folder creation was started from, when known (for
    // example "Gallery", "Videos", "Music", "Documents"). It only
    // pre-selects the category in the New Folder dialog; the user can
    // change it before creating. Null pre-selects Photos.
    creationContext: String? = null,
    // Opens a file from inside a cloud folder (viewer/download in
    // MainActivity). Optional so existing callers keep compiling.
    onOpenCloudFile: (TelegramCloudFile) -> Unit = {},
    // Vault settings destination for the sliders button. Null keeps
    // the lock button there instead of a dead sliders button.
    onOpenVaultSettings: (() -> Unit)? = null,
    // True when cloudFileCount is only the loaded page, so the dark
    // card labels it loaded instead of claiming a total.
    cloudFileCountIsLoadedOnly: Boolean = false,
    accountUsername: String = "",
    accountPhotoPath: String = "",
    accountBio: String = "",
    telegramFolders: List<TelegramCloudFolder> = emptyList(),
    onOpenTelegramChat: (TelegramCloudFolder) -> Unit = {}
) {
    val context = LocalContext.current
    val store = remember { CloudFolderStore(context) }
    var folders by remember { mutableStateOf(store.load()) }
    var currentParentId by remember { mutableStateOf<String?>(null) }
    var showCreate by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<TeleCloudFolder?>(null) }
    var deleting by remember { mutableStateOf<TeleCloudFolder?>(null) }
    var moving by remember { mutableStateOf<TeleCloudFolder?>(null) }
    var colourEditing by remember { mutableStateOf<TeleCloudFolder?>(null) }
    var profileOpen by remember { mutableStateOf(false) }
    // 0 closed, 1 first-opening intro, 2 PIN pad, 3 open. One stage at a
    // time, so repeat taps cannot double-open or flicker the vault.
    var vaultStage by remember { mutableIntStateOf(0) }
    // Unwrapped vault key, held in memory only while the vault is open.
    var vaultKey by remember { mutableStateOf<ByteArray?>(null) }
    val vaultScope = rememberCoroutineScope()
    val animationsEnabled = LocalTcAnimationsEnabled.current
    fun closeVault() {
        // Lock: wipe the key and any decrypted cache, then return to
        // wherever the vault was opened from (Home or Settings).
        vaultKey?.let { VaultCrypto.wipe(it) }
        vaultKey = null
        val appContext = context.applicationContext
        vaultScope.launch(Dispatchers.IO) { wipeVaultOpenCache(appContext) }
        val wasOpen = vaultStage == 3
        vaultStage = 0
        if (wasOpen) {
            TcToaster.show("Vault locked")
        }
        onVaultClosed()
    }
    fun openVault() {
        if (vaultStage != 0) return
        val introSeen = context.getSharedPreferences("telecloud_vault", Context.MODE_PRIVATE)
            .getBoolean("intro_seen", false)
        vaultStage = if (!introSeen && animationsEnabled) 1 else 2
    }

    // Auto-lock from Vault settings: lock after the chosen minutes
    // with the vault open. 0 means never.
    LaunchedEffect(vaultStage) {
        if (vaultStage == 3) {
            val minutes = vaultPrefs(context).getInt("auto_lock_minutes", 1)
            if (minutes > 0) {
                delay(minutes * 60_000L)
                if (vaultStage == 3) closeVault()
            }
        }
    }

    TcOverlayBack(enabled = vaultStage != 0, hideNav = true) { closeVault() }
    TcOverlayBack(enabled = vaultStage == 0 && currentParentId != null) { currentParentId = folders.firstOrNull { it.id == currentParentId }?.parentId }

    LaunchedEffect(vaultOpenSignal) {
        if (vaultOpenSignal > 0) openVault()
    }

    fun update(next: List<TeleCloudFolder>) {
        folders = next
        store.save(next)
    }

    // One folder, one colour: stored on the folder, shown on its
    // card and icon everywhere, and synced to its Telegram topic
    // name. Telegram cannot recolour a topic icon after creation
    // (see TelegramStorage.updateFolderTopicAppearance), so that
    // limit is toasted honestly instead of faked.
    fun applyFolderColour(folder: TeleCloudFolder, color: Long) {
        update(folders.map {
            if (it.id == folder.id) it.copy(colorArgb = color) else it
        })
        if (telegramConnected) {
            TelegramStorage.get(context)
                .updateFolderTopicAppearance(folder.id, folder.name) { result ->
                    if (result is StorageResult.Failure) {
                        TcToaster.show(result.message)
                    }
                }
        }
    }

    fun descendantsOf(id: String): Set<String> {
        val result = mutableSetOf<String>()
        var frontier = listOf(id)
        while (frontier.isNotEmpty()) {
            val children = folders.filter { val parent = it.parentId; parent != null && frontier.contains(parent) }.map { it.id }
            result.addAll(children)
            frontier = children
        }
        return result
    }

    // Cloud folder detail: files load from the folder topic in
    // Telegram, grid by default, name sort toggles A-Z / Z-A.
    var folderGridView by remember { mutableStateOf(true) }
    var filesSortAscending by remember { mutableStateOf(true) }
    var folderFiles by remember { mutableStateOf<List<TelegramCloudFile>>(emptyList()) }
    var folderFilesLoading by remember { mutableStateOf(false) }
    var folderFilesError by remember { mutableStateOf("") }
    var folderFilesNextFrom by remember { mutableLongStateOf(0L) }
    var folderFilesCanLoadMore by remember { mutableStateOf(false) }
    var folderMoreOpen by remember { mutableStateOf(false) }
    val starPrefs = remember {
        context.getSharedPreferences("telecloud_folder_file_stars", Context.MODE_PRIVATE)
    }
    var starredFileIds by remember {
        mutableStateOf(
            starPrefs.getStringSet("starred", emptySet())
                ?.mapNotNull { it.toLongOrNull() }?.toSet() ?: emptySet()
        )
    }
    fun toggleFileStar(messageId: Long) {
        starredFileIds = if (messageId in starredFileIds) {
            starredFileIds - messageId
        } else starredFileIds + messageId
        starPrefs.edit()
            .putStringSet("starred", starredFileIds.map { it.toString() }.toSet())
            .apply()
    }
    var folderLoadGeneration by remember { mutableIntStateOf(0) }
    fun loadFolderFiles(folderId: String, fromMessageId: Long) {
        // A first-page load always runs, even if the previous folder
        // is still loading. A generation counter makes stale
        // callbacks (previous folder, or an older refresh of this
        // folder) unable to blank the files or clear the spinner.
        if (folderFilesLoading && fromMessageId != 0L) return
        val generation = ++folderLoadGeneration
        folderFilesLoading = true
        if (fromMessageId == 0L) folderFilesError = ""
        TelegramStorage.get(context).listFolderFiles(folderId, fromMessageId, 100) { result ->
            if (currentParentId != folderId ||
                generation != folderLoadGeneration
            ) return@listFolderFiles
            folderFilesLoading = false
            when (result) {
                is StorageResult.Success -> {
                    folderFiles = if (fromMessageId == 0L) {
                        result.value.files
                    } else {
                        val known = folderFiles.map { it.messageId }.toSet()
                        folderFiles + result.value.files.filter { it.messageId !in known }
                    }
                    folderFilesNextFrom = result.value.nextFromMessageId
                    folderFilesCanLoadMore = result.value.canLoadMore
                    folderFilesError = ""
                }
                is StorageResult.Failure -> {
                    if (fromMessageId == 0L) folderFiles = emptyList()
                    folderFilesError = result.message
                    folderFilesCanLoadMore = false
                }
            }
        }
    }
    LaunchedEffect(currentParentId, telegramConnected) {
        folderFiles = emptyList()
        folderFilesError = ""
        folderFilesCanLoadMore = false
        val folderId = currentParentId
        if (folderId != null && telegramConnected) loadFolderFiles(folderId, 0L)
    }

    val currentFolder = folders.firstOrNull { it.id == currentParentId }
    val visible = folders.filter { it.parentId == currentParentId }
        .sortedWith(compareByDescending<TeleCloudFolder> { it.starred }.thenBy { it.name.lowercase() })

    fun openFolder(folder: TeleCloudFolder) {
        update(folders.map {
            if (it.id == folder.id) it.copy(lastOpenedAt = System.currentTimeMillis()) else it
        })
        currentParentId = folder.id
    }

    if (vaultStage == 3 && vaultKey != null) {
        VaultScreen(
            vaultKey!!, onClose = { closeVault() },
            onOpenVaultSettings = onOpenVaultSettings
        )
        return
    }

    if (profileOpen) {
        Dialog(onDismissRequest = { profileOpen = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        TcBottomSheet(visible = true, onDismiss = { profileOpen = false }) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    Modifier.size(92.dp).clip(CircleShape)
                        .background(tcCurrentPalette().darkGlass.first()),
                    contentAlignment = Alignment.Center
                ) {
                    TelegramPhotoOrInitial(
                        accountPhotoPath, 0, accountName, Modifier.fillMaxSize()
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    accountName.ifBlank { "TeleCloud" },
                    fontSize = 22.sp, fontWeight = FontWeight.Bold, color = TcInkNow
                )
                if (accountUsername.isNotBlank()) {
                    Text("@$accountUsername", color = TcMutedNow, fontSize = 15.sp)
                }
                if (accountBio.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(accountBio, color = TcMutedNow, fontSize = 14.sp)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    if (telegramConnected) "Connected to Telegram" else "Not connected",
                    color = TcMutedNow, fontSize = 13.sp
                )
                Spacer(Modifier.height(16.dp))
                Box(
                    Modifier.fillMaxWidth().height(52.dp).clip(CircleShape)
                        .background(TcSelectedNow)
                        .pressScaleClick(onClick = {
                            profileOpen = false; onOpenSettings()
                        }),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Settings", color = TcSelectedFgNow, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(10.dp))
            }
        }
        }
        }
    }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(bottom = tcScreenBottomPadding())
    ) {
        if (currentFolder == null) {
            item {
                val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                val greeting = when {
                    hour < 12 -> "Good morning"
                    hour < 17 -> "Good afternoon"
                    else -> "Good evening"
                }
                // Connected pulse: avatar green dot and the dark
                // card status dot breathe together, slow and subtle
                // (1.6s reverse, TcEase); static when reduced motion
                // is on or Telegram is not connected.
                val connectedPulse: Float =
                    if (telegramConnected && animationsEnabled) {
                        val transition = rememberInfiniteTransition(
                            label = "connectedPulse"
                        )
                        val pulse by transition.animateFloat(
                            initialValue = 1f, targetValue = 1.16f,
                            animationSpec = infiniteRepeatable(
                                tween(1600, easing = TcEase),
                                RepeatMode.Reverse
                            ),
                            label = "connectedPulseScale"
                        )
                        pulse
                    } else 1f
                HomeRise("homeGreeting", 0) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(greeting, color = TcMutedNow, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                        HandHeading(
                            if (telegramConnected && accountName.isNotBlank()) accountName else "TeleCloud",
                            size = 27
                        )
                    }
                    Box(contentAlignment = Alignment.BottomEnd) {
                        Box(
                            // HTML .circlebtn avatar: 50 circle, dark-glass
                            // gradient, 2.5 white .9 ring, neu-dark shadow.
                            Modifier.size(50.dp).clip(CircleShape)
                                .tcGlassSurface(
                                    CircleShape, darkSurface = true,
                                    fillColors = tcCurrentPalette().darkGlass,
                                    borderColor = Color.White.copy(alpha = 0.9f),
                                    gradientAngleDeg = 155f
                                )
                                .pressScaleClick(onClick = { profileOpen = true }),
                            contentAlignment = Alignment.Center
                        ) {
                            TelegramPhotoOrInitial(
                                accountPhotoPath, 0, accountName,
                                Modifier.fillMaxSize()
                            )
                        }
                        if (telegramConnected) {
                            Box(
                                // HTML .gdot: 12 total, 2.5 #e8edf2 border,
                                // right 1 / bottom 1 inside the ring.
                                Modifier.padding(end = 1.dp, bottom = 1.dp)
                                    .size(12.dp)
                                    .graphicsLayer {
                                        scaleX = connectedPulse
                                        scaleY = connectedPulse
                                    }
                                    .clip(CircleShape).background(TcGreen)
                                    .border(2.5.dp, Color(0xFFE8EDF2), CircleShape)
                            )
                        }
                    }
                }
                }
                Spacer(Modifier.height(13.dp))
                HomeRise("homeSearch", 1) {
                // Search expand: on press the pill grows from its
                // own anchor (scale only, layout size unchanged)
                // and the icon nudges toward the text, settling
                // back on release; instant when reduced motion is
                // on. Same size, colours and copy as the HTML pill.
                val searchInteraction = remember { MutableInteractionSource() }
                val searchPressed by searchInteraction.collectIsPressedAsState()
                val searchExpand by animateFloatAsState(
                    if (searchPressed && animationsEnabled) 1f else 0f,
                    tween(
                        if (animationsEnabled) 220 else 0,
                        easing = TcSpringEasing
                    ),
                    label = "homeSearchExpand"
                )
                Row(
                    Modifier.fillMaxWidth().height(52.dp)
                        .graphicsLayer {
                            scaleX = 1f + 0.008f * searchExpand
                            scaleY = 1f + 0.06f * searchExpand
                        }
                        .clip(CircleShape).background(TcCardNow)
                        .clickable(
                            interactionSource = searchInteraction,
                            indication = null, onClick = onSearch
                        ).padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Search, null, tint = TcInkNow,
                        modifier = Modifier.size(21.dp).graphicsLayer {
                            translationX = searchExpand * 3.dp.toPx()
                        }
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Search files, photos, people", color = TcMutedNow, fontSize = 15.sp)
                }
                }
                Spacer(Modifier.height(16.dp))
                // Dark connected / not-connected card, as in the HTML
                // home dark card: logo tile, title and status, right
                // counts when connected, note when not, then actions.
                var homeRefreshTurns by remember { mutableIntStateOf(0) }
                val homeRefreshRotation by animateFloatAsState(
                    homeRefreshTurns * 360f,
                    tween(
                        if (animationsEnabled) 800 else 0,
                        easing = androidx.compose.animation.core.LinearEasing
                    ),
                    label = "homeRefreshSpin"
                )
                // Counts tick smoothly to the real value on refresh
                // (450ms TcEase); no tick from zero on first entry,
                // instant when reduced motion is on.
                val shownCloudFileCount by animateIntAsState(
                    cloudFileCount,
                    tween(if (animationsEnabled) 450 else 0, easing = TcEase),
                    label = "homeFileCount"
                )
                val shownFolderCount by animateIntAsState(
                    folders.count { it.parentId == null } + telegramFolders.size,
                    tween(if (animationsEnabled) 450 else 0, easing = TcEase),
                    label = "homeFolderCount"
                )
                HomeRise("homeCloudCard", 2) {
                Column(
                    Modifier.fillMaxWidth()
                        // HTML final cascade (1000023256): grey gradient,
                        // radius 28, padding 18, TeleCloud logo/title.
                        .clip(RoundedCornerShape(28.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF3D4652), Color(0xFF2C333C), Color(0xFF232A31))
                            )
                        )
                        .pressScaleClick(onClick = {
                            if (telegramConnected) onOpenOverview()
                            else onConnectTelegram()
                        })
                        .padding(18.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TeleCloudLogo(Modifier.size(54.dp), cornerRadius = 16.dp)
                        Spacer(Modifier.width(13.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "TeleCloud", color = Color(0xFFF4F6F8),
                                fontWeight = FontWeight.Medium, fontSize = 17.sp
                            )
                            Row(
                                Modifier.padding(top = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    Modifier.size(8.dp).clip(CircleShape)
                                        .background(
                                            if (telegramConnected) Color(0xFF35C759)
                                            else Color(0xFF8494A7)
                                        )
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (telegramConnected) "Connected to Telegram" else "Not connected",
                                    color = if (telegramConnected) Color(0xFF35C759) else Color(0xFF8494A7),
                                    fontSize = 13.5.sp, maxLines = 1
                                )
                            }
                        }
                        if (telegramConnected) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    "%,d".format(shownCloudFileCount), color = Color.White,
                                    fontSize = 17.sp, lineHeight = 20.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    if (cloudFileCount == 1) "file" else "files",
                                    color = Color(0xFFC3CCD5), fontSize = 14.sp,
                                    lineHeight = 18.sp
                                )
                                Text(
                                    "$shownFolderCount folders",
                                    color = Color(0xFFC3CCD5), fontSize = 14.sp,
                                    lineHeight = 18.sp
                                )
                            }
                        }
                    }
                    if (!telegramConnected) {
                        Spacer(Modifier.height(14.dp))
                        Text(
                            "Use your Telegram as a private cloud drive. " +
                                "Files stay in your own account.",
                            color = Color(0xFFC3CCD5), fontSize = 13.5.sp,
                            lineHeight = 20.sp
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    if (telegramConnected) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier.weight(1.12f).height(52.dp).clip(CircleShape)
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color.White, Color(0xFFE8EBEE))
                                        )
                                    )
                                    .pressScaleClick(onClick = { onUpload(currentFolder) }),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.FileUpload, null,
                                        tint = Color(0xFF15181C), modifier = Modifier.size(21.dp)
                                    )
                                    Spacer(Modifier.width(9.dp))
                                    Text(
                                        "Upload", color = Color(0xFF15181C),
                                        fontSize = 15.5.sp, fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                            Box(
                                Modifier.weight(1f).height(52.dp).clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.13f))
                                    .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                                    .pressScaleClick(onClick = { showCreate = true }),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.Folder, null, tint = Color(0xFFF2F4F6),
                                        modifier = Modifier.size(21.dp)
                                    )
                                    Spacer(Modifier.width(9.dp))
                                    Text(
                                        "Folder", color = Color(0xFFF2F4F6),
                                        fontSize = 15.5.sp, fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                            Box(
                                Modifier.size(52.dp).clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.13f))
                                    .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                                    .pressScaleClick(onClick = {
                                        homeRefreshTurns++
                                        onRefresh()
                                        TcToaster.show("Syncing cloud")
                                    }),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Refresh, "Sync", tint = Color.White,
                                    modifier = Modifier.size(23.dp).graphicsLayer {
                                        rotationZ = homeRefreshRotation
                                    }
                                )
                            }
                        }
                    } else {
                        Box(
                            Modifier.fillMaxWidth().height(52.dp).clip(CircleShape)
                                .background(TcCardNow)
                                .pressScaleClick(onClick = onConnectTelegram)
                                .padding(start = 20.dp, end = 8.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "Connect Telegram", color = TcInkNow,
                                    fontWeight = FontWeight.SemiBold, fontSize = 15.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                Box(
                                    Modifier.size(36.dp).clip(CircleShape)
                                        .background(TcDarkCard),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.ArrowForward, null,
                                        tint = Color.White, modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                }
            }
        } else {
            item {
                // Actrow, as in the HTML cloud folder: back, spacer,
                // then search / gallery / music / sort / view / more.
                Row(
                    Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BlackCircleButton(Icons.Default.ArrowBack, "Back", {
                        currentParentId = currentFolder.parentId
                    }, size = 38)
                    Spacer(Modifier.weight(1f))
                    BlackCircleButton(Icons.Default.Search, "Search cloud", onSearch, size = 38)
                    BlackCircleButton(
                        Icons.Default.PhotoLibrary, "Cloud gallery",
                        { onOpenLibrary("Photos & videos") }, size = 38
                    )
                    BlackCircleButton(
                        Icons.Default.MusicNote, "Music",
                        { onOpenLibrary("Music") }, size = 38
                    )
                    BlackCircleButton(Icons.Default.Sort, "Sort files", {
                        filesSortAscending = !filesSortAscending
                        TcToaster.show(if (filesSortAscending) "Files sorted A-Z" else "Files sorted Z-A")
                    }, size = 38)
                    BlackCircleButton(
                        if (folderGridView) Icons.Default.ViewList else Icons.Default.GridView,
                        if (folderGridView) "List view" else "Grid view",
                        {
                            folderGridView = !folderGridView
                            TcToaster.show(if (folderGridView) "Grid view" else "List view")
                        }, size = 38
                    )
                    Box {
                        BlackCircleButton(
                            Icons.Default.MoreVert, "Cloud folder options",
                            { folderMoreOpen = true }, size = 38
                        )
                        TcOriginMenu(
                            expanded = folderMoreOpen,
                            onDismissRequest = { folderMoreOpen = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Upload here") },
                                onClick = {
                                    folderMoreOpen = false
                                    onUpload(currentFolder)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("New subfolder") },
                                onClick = { folderMoreOpen = false; showCreate = true }
                            )
                            DropdownMenuItem(
                                text = { Text("Rename / colour") },
                                onClick = { folderMoreOpen = false; editing = currentFolder }
                            )
                            DropdownMenuItem(
                                text = { Text("Change colour") },
                                onClick = {
                                    folderMoreOpen = false
                                    colourEditing = currentFolder
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Refresh files") },
                                onClick = {
                                    folderMoreOpen = false
                                    if (telegramConnected) {
                                        loadFolderFiles(currentFolder.id, 0L)
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Delete folder") },
                                onClick = { folderMoreOpen = false; deleting = currentFolder }
                            )
                        }
                    }
                }
                HandHeading(currentFolder.name, size = 27)
                Row(
                    Modifier.padding(top = 3.dp, bottom = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (telegramConnected) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(TcGreen))
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        if (telegramConnected) "TeleCloud account"
                        else "Saved on this device",
                        color = TcMutedNow, fontSize = 16.sp
                    )
                }
                // Upload / New folder pills, as in the HTML folder.
                Row(
                    Modifier.padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    Box(
                        Modifier.weight(1f).height(52.dp).clip(CircleShape)
                            .background(TcSelectedNow)
                            .tcMagneticPress()
                            .pressScaleClick(onClick = { onUpload(currentFolder) })
                            .padding(start = 20.dp, end = 8.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Upload", color = TcSelectedFgNow,
                                fontWeight = FontWeight.SemiBold, fontSize = 16.sp,
                                modifier = Modifier.weight(1f)
                            )
                            Box(
                                Modifier.size(34.dp).clip(CircleShape).background(TcCardNow),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.CloudUpload, null, tint = TcInkNow,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                    Box(
                        Modifier.weight(1f).height(52.dp).clip(CircleShape)
                            .background(TcCardNow)
                            .border(1.5.dp, if (LocalTcDarkTheme.current) Color.White.copy(alpha = 0.18f) else Color(0xFFD5DDE6), CircleShape)
                            .pressScaleClick(onClick = { showCreate = true }),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Folder, null, tint = TcInkNow,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "New folder", color = TcInkNow,
                                fontWeight = FontWeight.SemiBold, fontSize = 16.sp
                            )
                        }
                    }
                }
                // Breadcrumb chips: Telegram Cloud, then current folder.
                TcEqualPillGroup(
                    labels = listOf("Telegram Cloud", currentFolder.name),
                    selectedIndex = 1,
                    onSelect = { if (it == 0) currentParentId = null },
                    modifier = Modifier.padding(bottom = 16.dp),
                    height = 40.dp, gap = 8.dp, fontSizeSp = 14.5f
                )
            }
        }

        if (currentFolder != null) {
            // Files inside this folder, from its Telegram topic.
            item {
                Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Files", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "${folderFiles.size}", color = TcFaintNow, fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                val sortedFiles = if (filesSortAscending) {
                    folderFiles.sortedBy { it.name.lowercase() }
                } else {
                    folderFiles.sortedByDescending { it.name.lowercase() }
                }
                when {
                    folderFilesLoading && sortedFiles.isEmpty() -> {
                        Text("Syncing\u2026", color = TcMutedNow, fontSize = 15.sp)
                        Spacer(Modifier.height(12.dp))
                        if (folderGridView) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                repeat(2) {
                                    Row(
                                        horizontalArrangement =
                                            Arrangement.spacedBy(12.dp)
                                    ) {
                                        repeat(3) {
                                            Box(
                                                Modifier.weight(1f)
                                                    .height(178.dp)
                                                    .clip(
                                                        RoundedCornerShape(22.dp)
                                                    ).tcShimmer()
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                repeat(4) {
                                    Box(
                                        Modifier.fillMaxWidth().height(72.dp)
                                            .clip(RoundedCornerShape(24.dp))
                                            .tcShimmer()
                                    )
                                }
                            }
                        }
                    }
                    sortedFiles.isEmpty() && folderFilesError.isNotBlank() -> {
                        // Exact Telegram error with Retry: an error is
                        // never dressed up as an empty folder.
                        EmptyState(
                            Icons.Default.CloudOff, "Could not load folder files",
                            folderFilesError
                        )
                        Box(
                            Modifier.fillMaxWidth(), contentAlignment = Alignment.Center
                        ) {
                            OutlinedButton(
                                onClick = { loadFolderFiles(currentFolder.id, 0L) },
                                enabled = !folderFilesLoading,
                                shape = CircleShape
                            ) {
                                Text("Retry", color = TcInkNow)
                            }
                        }
                    }
                    sortedFiles.isEmpty() && visible.isEmpty() -> {
                        EmptyState(
                            Icons.Default.FolderOpen, "Empty folder",
                            "Upload a file to this cloud folder."
                        )
                    }
                    sortedFiles.isEmpty() -> {
                        Text(
                            "Upload a file to this cloud folder.",
                            color = TcMutedNow, fontSize = 14.sp
                        )
                    }
                    folderGridView -> {
                        val rows = (sortedFiles.size + 2) / 3
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            modifier = Modifier.fillMaxWidth()
                                .height((rows * 190 - 12).dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            userScrollEnabled = false
                        ) {
                            items(sortedFiles, key = { it.messageId }) { file ->
                                CloudFileTile(
                                    file = file,
                                    starred = file.messageId in starredFileIds,
                                    onToggleStar = { toggleFileStar(file.messageId) },
                                    onOpen = { onOpenCloudFile(file) }
                                )
                            }
                        }
                    }
                    else -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            sortedFiles.forEach { file ->
                                WhiteCard(
                                    Modifier.fillMaxWidth(),
                                    onClick = { onOpenCloudFile(file) },
                                    radius = 24.dp
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(
                                            start = 12.dp, end = 14.dp,
                                            top = 12.dp, bottom = 12.dp
                                        ),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        CloudFileThumb(
                                            file,
                                            Modifier.size(48.dp)
                                                .clip(RoundedCornerShape(16.dp)),
                                            iconSize = 22.dp
                                        )
                                        Spacer(Modifier.width(13.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                file.name, maxLines = 1,
                                                fontWeight = FontWeight.SemiBold, fontSize = 16.5.sp
                                            )
                                            Text(
                                                tcFormatSize(file.size),
                                                color = TcMutedNow, fontSize = 13.sp
                                            )
                                        }
                                        IconButton(onClick = { toggleFileStar(file.messageId) }) {
                                            TcLiquidStar(
                                                starred = file.messageId in starredFileIds,
                                                size = 24.dp,
                                                filledColor = Color(0xFFFFC53D),
                                                emptyColor = TcMutedNow
                                            )
                                        }
                                        IconButton(onClick = { onOpenCloudFile(file) }) {
                                            Icon(
                                                Icons.Default.MoreVert, "File options",
                                                tint = TcMutedNow,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (folderFilesCanLoadMore) {
                    Spacer(Modifier.height(12.dp))
                    Box(
                        Modifier.fillMaxWidth().height(48.dp).clip(CircleShape)
                            .background(TcCardNow)
                            .border(1.5.dp, if (LocalTcDarkTheme.current) Color.White.copy(alpha = 0.18f) else Color(0xFFD5DDE6), CircleShape)
                            .graphicsLayer {
                                alpha = if (folderFilesLoading) 0.75f else 1f
                            }
                            .pressScaleClick(
                                enabled = !folderFilesLoading,
                                onClick = {
                                    loadFolderFiles(currentFolder.id, folderFilesNextFrom)
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (folderFilesLoading) {
                                CircularProgressIndicator(
                                    color = TcInkNow,
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.5.dp
                                )
                                Spacer(Modifier.width(10.dp))
                            }
                            Text(
                                if (folderFilesLoading) "Loading older files" else "Load older files",
                                fontWeight = FontWeight.SemiBold, color = TcInkNow
                            )
                        }
                    }
                }
            }
            if (visible.isNotEmpty()) {
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Subfolders", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "${visible.size}", color = TcFaintNow, fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    val sortedVisible = if (filesSortAscending) {
                        visible.sortedBy { it.name.lowercase() }
                    } else visible.sortedByDescending { it.name.lowercase() }
                    val rows = (sortedVisible.size + 1) / 2
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.fillMaxWidth().height((rows * 167 - 13).dp),
                        horizontalArrangement = Arrangement.spacedBy(13.dp),
                        verticalArrangement = Arrangement.spacedBy(13.dp),
                        userScrollEnabled = false
                    ) {
                        items(sortedVisible, key = { it.id }) { folder ->
                            FolderCard(
                                folder = folder,
                                childCount = folders.count { it.parentId == folder.id },
                                onOpen = { openFolder(folder) },
                                onToggleStar = {
                                    update(folders.map { f -> if (f.id == folder.id) f.copy(starred = !f.starred) else f })
                                },
                                onEdit = { editing = folder },
                                onChangeColour = { colourEditing = folder },
                                onMove = { moving = folder },
                                onDelete = { deleting = folder }
                            )
                        }
                    }
                }
            }
        } else if (telegramConnected) {
            // Home folders, as in the HTML home: label and count,
            // then a horizontal row of folder cards with real file
            // counts from Telegram. Hidden until connected.
            item {
                val homeFolderStats = rememberFolderStats(
                    visible.map { it.id }, enabled = telegramConnected
                )
                HomeRise("homeFolders", 3) {
                Column {
                Row(
                    // HTML .seclabel: margin 20 2 10, baseline, gap 8.
                    Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 10.dp, start = 2.dp)
                ) {
                    Text(
                        "Folders", fontWeight = FontWeight.Normal, fontSize = 18.sp,
                        color = TcInkNow, letterSpacing = 0.18.sp,
                        modifier = Modifier.alignByBaseline()
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "${visible.size + telegramFolders.size}", color = TcFaintNow, fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold, letterSpacing = (-0.15).sp,
                        modifier = Modifier.alignByBaseline()
                    )
                }
                if (visible.isEmpty() && telegramFolders.isEmpty()) {
                    EmptyState(
                        Icons.Default.FolderOpen, "No folders yet",
                        "Create a folder, or upload a file and TeleCloud will start one for you."
                    )
                } else {
                    Row(
                        // HTML row: gap 11, bleed -16, padding 2 16 8.
                        Modifier.layout { measurable, constraints ->
                            val widened = constraints.copy(
                                maxWidth = constraints.maxWidth + 32.dp.roundToPx()
                            )
                            val placeable = measurable.measure(widened)
                            layout(constraints.maxWidth, placeable.height) {
                                placeable.placeRelative(
                                    IntOffset(-16.dp.roundToPx(), 0)
                                )
                            }
                        }.horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 2.dp)
                            .padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(11.dp)
                    ) {
                        visible.forEachIndexed { index, folder ->
                            val stats = homeFolderStats[folder.id]
                            // Card entrance stagger after the section
                            // rise; keyed by folder id so starring or
                            // reordering never replays it.
                            HomeRise("homeFolder-${folder.id}", 3 + index) {
                            FolderCard(
                                folder = folder,
                                childCount = folders.count { it.parentId == folder.id },
                                modifier = Modifier.width(142.dp),
                                subtitle = when {
                                    stats == null -> "Syncing\u2026"
                                    stats.complete && stats.fileCount == 1 -> "1 file"
                                    stats.complete -> "${stats.fileCount} files"
                                    else -> "${stats.fileCount}+ files"
                                },
                                showMenu = false,
                                onOpen = { openFolder(folder) },
                                onToggleStar = {
                                    update(folders.map { f -> if (f.id == folder.id) f.copy(starred = !f.starred) else f })
                                },
                                onEdit = { editing = folder },
                                onChangeColour = { colourEditing = folder },
                                onMove = { moving = folder },
                                onDelete = { deleting = folder }
                            )
                            }
                        }
                        telegramFolders.forEachIndexed { index, chat ->
                            HomeRise("homeChat-${chat.chatId}", 3 + visible.size + index) {
                                TelegramChatFolderCard(
                                    chat, Modifier.width(142.dp)
                                ) { onOpenTelegramChat(chat) }
                            }
                        }
                        HomeRise("homeNewFolder", 3 + visible.size + telegramFolders.size) {
                            Column(
                                Modifier.width(142.dp).height(154.dp)
                                    .tcGlassSurface(RoundedCornerShape(24.dp), strong = true)
                                    .pressScaleClick(onClick = { showCreate = true })
                                    .padding(15.dp)
                            ) {
                                Box(
                                    Modifier.size(44.dp).clip(CircleShape)
                                        .background(TcSegmentTrackNow),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Add, "New folder", tint = TcInkNow)
                                }
                                Spacer(Modifier.height(18.dp))
                                Text(
                                    "New folder", fontSize = 17.5.sp,
                                    color = TcInkNow, minLines = 2,
                                    lineHeight = 20.65.sp
                                )
                                Text("Group or channel", color = TcMutedNow, fontSize = 14.sp)
                            }
                        }
                    }
                }
                }
                }
            }
        }

        if (currentFolder == null) {
            item {
                Spacer(Modifier.height(16.dp))
                HomeRise("homeVault", 4) {
                // Private Vault card
                WhiteCard(Modifier.fillMaxWidth(), onClick = { openVault() }, radius = 27.dp) {
                    Row(
                        Modifier.fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.size(46.dp).clip(RoundedCornerShape(15.dp)).background(TcDarkCard),
                            contentAlignment = Alignment.Center
                        ) { Icon(Icons.Default.Lock, null, tint = Color.White, modifier = Modifier.size(23.dp)) }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Private Vault", fontWeight = FontWeight.SemiBold, fontSize = 16.5.sp)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(9.dp).clip(CircleShape).background(TcGreen))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "End-to-end encrypted · PIN protected",
                                    color = TcMutedNow, fontSize = 11.sp,
                                    maxLines = 1, softWrap = false
                                )
                            }
                        }
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).background(TcSegmentTrackNow),
                            contentAlignment = Alignment.Center
                        ) { Icon(Icons.Default.ArrowForward, null, tint = TcInkNow, modifier = Modifier.size(19.dp)) }
                    }
                }
                }
                HomeRise("homeLibrary", 5) {
                Column {
                HomeSectionLabel("Library")
                WhiteCard(Modifier.fillMaxWidth()) {
                    Column {
                        val libraryRows = listOf(
                            Triple(Icons.Default.PhotoLibrary, "Photos & videos", "On this phone"),
                            Triple(Icons.Default.MusicNote, "Music", "Songs, albums, playlists"),
                            Triple(Icons.Default.People, "People", "Grouped by face"),
                            Triple(
                                Icons.Default.Star, "Starred",
                                if (telegramConnected) "Cloud and device"
                                else "On this device"
                            )
                        )
                        libraryRows.forEachIndexed { index, (icon, title, subtitle) ->
                            Box(Modifier.pressScaleClick(onClick = { onOpenLibrary(title) })) {
                                ToolRowContent(icon, title, subtitle) {
                                    Icon(Icons.Default.ChevronRight, null, tint = TcMutedNow.copy(alpha = 0.55f))
                                }
                            }
                            if (index != libraryRows.lastIndex) {
                                HorizontalDivider(color = TcDividerNow, modifier = Modifier.padding(start = 82.dp))
                            }
                        }
                    }
                }
                }
                }
                HomeRise("homeDevice", 6) {
                Column {
                HomeSectionLabel("On this device")
                DeviceCountChips(rootUri = rootUri, onChooseFolder = onChooseLocalFolder)
                Spacer(Modifier.height(16.dp))
                PhoneStorageCard()
                Spacer(Modifier.height(16.dp))
                OutlinedButton(
                    onClick = onChooseLocalFolder,
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = CircleShape
                ) {
                    Icon(Icons.Default.FolderOpen, null, tint = TcInkNow)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (rootUri == null) "Choose a folder on this device" else "Change device folder",
                        color = TcInkNow
                    )
                }
                }
                }
                HomeRise("homeAutoSync", 6) {
                Column {
                HomeSectionLabel("Image auto-sync", "extra")
                AutoSyncCard(telegramConnected = telegramConnected, onConnectTelegram = onConnectTelegram)
                }
                }
            }
        }
    }

    if (vaultStage == 1 || vaultStage == 2) {
        // One dialog for intro and PIN: switching content inside it avoids
        // the close-and-reopen flicker of two separate dialogs.
        Dialog(
            onDismissRequest = { vaultStage = 0; onVaultClosed() },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            if (vaultStage == 1) {
                VaultIntro(onDone = {
                    context.getSharedPreferences("telecloud_vault", Context.MODE_PRIVATE)
                        .edit().putBoolean("intro_seen", true).apply()
                    vaultStage = 2
                })
            } else {
                VaultPinPad(
                    onCancel = { vaultStage = 0; onVaultClosed() },
                    onUnlocked = { key ->
                        vaultKey = key
                        vaultStage = 3
                        TcToaster.show("Vault unlocked")
                    }
                )
            }
        }
    }

    if (showCreate) {
        // A subfolder inherits its parent category, so no selector is
        // shown for it. A new top-level folder (or a subfolder of an
        // old "mixed" folder with no category to inherit) asks what
        // will be kept in it, pre-selected from the creation context.
        val parentCategory = currentFolder?.let {
            StorageRouting.categoryForFolderContext(it.category)
        }
        val preselectedCategory = parentCategory
            ?: StorageRouting.categoryForFolderContext(creationContext ?: "")
            ?: StorageCategory.PHOTOS
        FolderEditDialog(
            title = if (currentFolder == null) "New folder" else "New subfolder",
            initialName = "",
            initialColor = FolderPalette[folders.size % FolderPalette.size],
            confirmLabel = "Create",
            initialCategory = preselectedCategory.name.lowercase(),
            onDismiss = { showCreate = false },
            onConfirm = { name, color, pickedCategory, chatKind ->
                // The picked (or inherited) category is stored on the
                // folder. TelegramStorage reads it back and creates
                // the folder topic inside that category group, so the
                // folder becomes a topic in the selected group.
                val chosenCategory = pickedCategory
                    ?: parentCategory?.name?.lowercase()
                    ?: preselectedCategory.name.lowercase()
                val folder = TeleCloudFolder(
                    id = UUID.randomUUID().toString(),
                    name = name,
                    colorArgb = color,
                    parentId = currentParentId,
                    category = chosenCategory,
                    chatKind = chatKind
                )
                update(folders + folder)
                showCreate = false
                val category = StorageRouting
                    .categoryForFolderContext(chosenCategory)
                val groupTitle = category?.roomTitle
                if (telegramConnected && chatKind != "topic") {
                    TelegramStorage.get(context).createUserGroupOrChannel(
                        folder.name, chatKind == "channel", category
                    ) { result ->
                        when (result) {
                            is StorageResult.Success -> {
                                val latest = CloudFolderStore(context).load()
                                update(latest.map {
                                    if (it.id == folder.id) it.copy(
                                        telegramChatId = result.value
                                    ) else it
                                })
                                TcToaster.show(
                                    if (chatKind == "channel")
                                        "Channel created with TeleCloud logo."
                                    else "Group created with TeleCloud logo."
                                )
                            }
                            is StorageResult.Failure ->
                                TcToaster.show(result.message)
                        }
                    }
                } else if (telegramConnected && category != null) {
                    // Create (or adopt) the topic now, with this
                    // folder's colour, instead of leaving the folder
                    // topic-less until setup or first upload. Setup is
                    // idempotent, so this never duplicates a topic.
                    TelegramStorage.get(context).ensureFolderTopic(
                        folder.id, folder.name, category
                    ) { result ->
                        TcToaster.show(when (result) {
is StorageResult.Success ->
"Folder created in the $groupTitle group."
is StorageResult.Failure ->
"Folder created, but its topic could " +
"not be created yet: ${result.message}"
})
                    }
                } else {
                    TcToaster.show(if (groupTitle != null)
"Folder created. Its topic will be created in the " +
"$groupTitle group."
else
"Folder created. Its topic will be created in the group " +
"matching the first file you upload into it.")
                }
            }
        )
    }

    editing?.let { folder ->
        FolderEditDialog(
            title = "Edit folder",
            initialName = folder.name,
            initialColor = folder.colorArgb,
            confirmLabel = "Save",
            onDismiss = { editing = null },
            onConfirm = { name, color, _, _ ->
                update(folders.map { if (it.id == folder.id) it.copy(name = name, colorArgb = color) else it })
                editing = null
                if (telegramConnected) {
                    TelegramStorage.get(context)
                        .updateFolderTopicAppearance(folder.id, name) { result ->
                            if (result is StorageResult.Failure) {
                                TcToaster.show(result.message)
                            }
                        }
                }
            }
        )
    }

    colourEditing?.let { folder ->
        FolderColourPickerDialog(
            folderName = folder.name,
            initialColor = folder.colorArgb,
            onDismiss = { colourEditing = null },
            onPick = { color ->
                applyFolderColour(folder, color)
                colourEditing = null
            }
        )
    }

    deleting?.let { folder ->
        val childCount = descendantsOf(folder.id).size
        TcAlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete folder?") },
            text = {
                Text(
                    if (childCount > 0)
                        "\"${folder.name}\" and its $childCount subfolder(s) will be removed from TeleCloud on this device. Files in Telegram are not deleted."
                    else
                        "\"${folder.name}\" will be removed from TeleCloud on this device. Files in Telegram are not deleted."
                )
            },
            confirmButton = {
                // Hold to confirm: releasing early cancels, so a
                // stray tap cannot delete the folder.
                TcHoldToConfirmButton(
                    label = "Hold to delete",
                    onConfirm = {
                        val removeIds = descendantsOf(folder.id) + folder.id
                        update(folders.filterNot { it.id in removeIds })
                        val openId = currentParentId
                        if (openId != null && removeIds.contains(openId)) currentParentId = folder.parentId
                        deleting = null
                    }
                )
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } }
        )
    }

    moving?.let { folder ->
        val blocked = descendantsOf(folder.id) + folder.id
        val destinations = folders.filter { it.id !in blocked }
        TcAlertDialog(
            onDismissRequest = { moving = null },
            title = { Text("Move \"${folder.name}\"") },
            text = {
                Column(Modifier.heightIn(max = 380.dp)) {
                    LazyColumn {
                        item {
                            TextButton(onClick = {
                                update(folders.map { if (it.id == folder.id) it.copy(parentId = null) else it })
                                moving = null
                            }) { Text("Top level") }
                        }
                        items(destinations, key = { it.id }) { destination ->
                            TextButton(onClick = {
                                update(folders.map { if (it.id == folder.id) it.copy(parentId = destination.id) else it })
                                moving = null
                            }) { Text(destination.name) }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { moving = null }) { Text("Cancel") } }
        )
    }
}

/**
 * Home entrance motion (HTML rise: 450ms, TcEase, staggered delays).
 * Fade + 12dp rise only: same structure, order and layout, no extra
 * assets or dependencies, so APK size impact is a few KB of code at
 * most. rememberSaveable keeps a section from replaying its entrance
 * every time the LazyColumn recycles it on scroll. Reduced motion
 * (LocalTcAnimationsEnabled off) renders the final state instantly.
 */
@Composable
private fun HomeRise(
    key: String,
    step: Int,
    content: @Composable () -> Unit
) {
    val animationsEnabled = LocalTcAnimationsEnabled.current
    var shown by rememberSaveable(key) { mutableStateOf(!animationsEnabled) }
    LaunchedEffect(key) {
        if (animationsEnabled && !shown) {
            delay((step.coerceIn(0, 6) * 70).toLong())
            shown = true
        }
    }
    val progress by animateFloatAsState(
        if (shown) 1f else 0f,
        tween(if (animationsEnabled) 450 else 0, easing = TcEase),
        label = "homeRise"
    )
    val risePx = with(androidx.compose.ui.platform.LocalDensity.current) {
        12.dp.toPx()
    }
    Box(Modifier.graphicsLayer {
        alpha = progress
        translationY = (1f - progress) * risePx
    }) {
        content()
    }
}

/** HTML home section label: 18px extra-bold, optional faint right text. */
@Composable
private fun HomeSectionLabel(text: String, right: String? = null) {
    Row(
        Modifier.fillMaxWidth().padding(start = 2.dp, top = 20.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text, fontWeight = FontWeight.Normal, fontSize = 18.sp,
            modifier = Modifier.weight(1f)
        )
        if (right != null) {
            Text(right, color = TcMutedNow, fontSize = 16.sp)
        }
    }
}

@Composable
private fun DeviceCountChips(rootUri: Uri?, onChooseFolder: () -> Unit) {
    val context = LocalContext.current
    var counts by remember { mutableStateOf<Map<FileKind, Int>?>(null) }
    LaunchedEffect(rootUri) {
        counts = if (rootUri == null) null else withContext(Dispatchers.IO) {
            val result = mutableMapOf<FileKind, Int>()
            val root = DocumentFile.fromTreeUri(context, rootUri)
            fun walk(dir: DocumentFile, depth: Int) {
                if (depth > 10) return
                dir.listFiles().forEach { child ->
                    if (child.isDirectory) walk(child, depth + 1)
                    else {
                        val kind = fileKindOf(child.name, false)
                        result[kind] = (result[kind] ?: 0) + 1
                    }
                }
            }
            if (root != null) walk(root, 0)
            result
        }
    }
    val kinds = listOf(
        FileKind.Images, FileKind.Videos, FileKind.Audio,
        FileKind.Docs, FileKind.Apps, FileKind.Archives
    )
    Column {
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            kinds.forEachIndexed { index, kind ->
                HomeRise("homeChip-${kind.label}", index) {
                Row(
                    Modifier.clip(CircleShape).background(TcCardNow)
                        .padding(horizontal = 15.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(fileKindColor(kind)))
                    Spacer(Modifier.width(7.dp))
                    Text(kind.label, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        counts?.get(kind)?.toString() ?: "-",
                        fontSize = 13.sp, color = TcMutedNow, fontWeight = FontWeight.SemiBold
                    )
                }
                }
            }
        }
        if (rootUri == null) {
            Spacer(Modifier.height(8.dp))
            Text(
                "Choose a device folder below to count files by type.",
                color = TcMutedNow, fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun PhoneStorageCard() {
    val storage = remember { phoneStorage() }
    WhiteCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    "Phone storage", fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp, modifier = Modifier.weight(1f)
                )
                Text(
                    "${storage.percent}%", fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp
                )
            }
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { storage.percent / 100f },
                modifier = Modifier.fillMaxWidth().height(9.dp).clip(CircleShape),
                color = TcInkNow, trackColor = TcSegmentTrackNow
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "${tcFormatSize(storage.used)} of ${tcFormatSize(storage.total)} used",
                color = TcMutedNow, fontSize = 13.5.sp
            )
        }
    }
}

// HTML i-folder glyph: M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z
private val TcFolderGlyph: ImageVector = ImageVector.Builder(
    name = "TcFolder", defaultWidth = 24.dp, defaultHeight = 24.dp,
    viewportWidth = 24f, viewportHeight = 24f
).apply {
    path(fill = androidx.compose.ui.graphics.SolidColor(Color.Black)) {
        moveTo(3f, 7f)
        arcTo(2f, 2f, 0f, false, true, 5f, 5f)
        horizontalLineTo(9f)
        lineTo(11f, 7f)
        horizontalLineTo(19f)
        arcTo(2f, 2f, 0f, false, true, 21f, 9f)
        verticalLineTo(18f)
        arcTo(2f, 2f, 0f, false, true, 19f, 20f)
        horizontalLineTo(5f)
        arcTo(2f, 2f, 0f, false, true, 3f, 18f)
        close()
    }
}.build()

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderCard(
    folder: TeleCloudFolder,
    childCount: Int,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    showMenu: Boolean = true,
    photoPath: String = "",
    photoFileId: Int = 0,
    onOpen: () -> Unit,
    onToggleStar: () -> Unit,
    onEdit: () -> Unit,
    onChangeColour: () -> Unit = {},
    onMove: () -> Unit,
    onDelete: () -> Unit,
    onShare: (() -> Unit)? = null
) {
    var menuOpen by remember { mutableStateOf(false) }
    // HTML .fcard:active scale .965, transform .16s ease.
    val cardInteraction = remember { MutableInteractionSource() }
    val cardPressed by cardInteraction.collectIsPressedAsState()
    val animationsEnabled = LocalTcAnimationsEnabled.current
    val cardScale by animateFloatAsState(
        if (cardPressed && animationsEnabled) 0.965f else 1f,
        tween(if (animationsEnabled) 160 else 0, easing = TcEase),
        label = "folderCardPress"
    )
    Column(
        // HTML .fcard is one fixed size (142 wide, padding 15,
        // glyph 44, margin 18, 2-line name, 14px count): every
        // folder card is the same height, 1-line or 2-line name.
        modifier.height(154.dp)
            .tcVelocityTilt()
            .graphicsLayer { scaleX = cardScale; scaleY = cardScale }
            .tcGlassSurface(RoundedCornerShape(24.dp), strong = true, pressed = cardPressed)
            // Glass signature: light catches the top edge, logo blue
            // tint settles at the bottom (structure unchanged).
            .border(
                1.dp,
                Brush.linearGradient(
                    if (LocalTcDarkTheme.current) {
                        listOf(Color.White.copy(alpha = 0.22f), TcBlue.copy(alpha = 0.14f))
                    } else {
                        listOf(Color.White.copy(alpha = 0.65f), TcBlue.copy(alpha = 0.16f))
                    }
                ),
                RoundedCornerShape(24.dp)
            )
            // Tap opens the folder; long press opens its menu, where
            // Change colour picks this folder's own colour.
            .combinedClickable(
                interactionSource = cardInteraction,
                indication = null,
                onClick = onOpen,
                onLongClick = { menuOpen = true }
            ).padding(15.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (photoPath.isNotBlank() || photoFileId != 0) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape)
                        .background(folderDisplayColor(folder.colorArgb)),
                    contentAlignment = Alignment.Center
                ) {
                    TelegramPhotoOrInitial(
                        photoPath, photoFileId, folder.name, Modifier.fillMaxSize()
                    )
                }
            } else {
                Icon(
                    TcFolderGlyph, null, tint = if (folder.colorArgb == TeleCloudFolderPalette[0]) Color(0xFF4A8DFF) else folderDisplayColor(folder.colorArgb),
                    modifier = Modifier.size(44.dp)
                )
            }
            Spacer(Modifier.weight(1f))
            if (folder.starred && showMenu) {
                // Liquid star: floods in with a soft pop when the
                // folder is starred (toggle lives in the menu).
                TcLiquidStar(
                    starred = true, size = 19.dp,
                    filledColor = TcFolderYellow,
                    emptyColor = Color.Transparent,
                    animateIn = true
                )
            }
            if (showMenu) Box {
                IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.MoreVert, "Folder options", modifier = Modifier.size(19.dp))
                }
                TcOriginMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    if (onShare != null) {
                        DropdownMenuItem(text = { Text("Link + QR") },
                            onClick = { menuOpen = false; onShare() })
                    } else {
                    DropdownMenuItem(
                        text = { Text(if (folder.starred) "Unstar" else "Star") },
                        onClick = { menuOpen = false; onToggleStar() }
                    )
                    DropdownMenuItem(text = { Text("Rename / colour") }, onClick = { menuOpen = false; onEdit() })
                    DropdownMenuItem(text = { Text("Change colour") }, onClick = { menuOpen = false; onChangeColour() })
                    DropdownMenuItem(text = { Text("Move") }, onClick = { menuOpen = false; onMove() })
                    DropdownMenuItem(text = { Text("Delete") }, onClick = { menuOpen = false; onDelete() })
                    }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(
            folder.name, fontWeight = FontWeight.Normal, fontSize = 17.5.sp,
            color = TcInkNow, letterSpacing = (-0.19).sp,
            minLines = 2, maxLines = 2, lineHeight = 20.65.sp
        )
        Text(
            subtitle
                ?: if (childCount == 1) "1 subfolder" else "$childCount subfolders",
            color = TcMutedNow, fontSize = 14.sp, maxLines = 1,
            fontWeight = FontWeight.Medium, lineHeight = 19.88.sp,
            letterSpacing = (-0.15).sp
        )
    }
}

@Composable
internal fun TelegramPhotoOrInitial(
    photoPath: String, photoFileId: Int, name: String, modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var path by remember(photoPath, photoFileId) { mutableStateOf(photoPath) }
    LaunchedEffect(photoFileId) {
        if (path.isBlank() && photoFileId != 0) {
            TelegramClientHub.get(context).downloadThumbnail(photoFileId) {
                if (it.isNotBlank()) path = it
            }
        }
    }
    val bitmap = remember(path) {
        if (path.isBlank()) null else try {
            BitmapFactory.decodeFile(path)?.asImageBitmap()
        } catch (_: Exception) { null }
    }
    if (bitmap != null) {
        Image(bitmap, name, modifier, contentScale = ContentScale.Crop)
    } else {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text(
                name.trim().firstOrNull()?.uppercase() ?: "T",
                color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 17.sp
            )
        }
    }
}

@Composable
internal fun TelegramChatFolderCard(
    chat: TelegramCloudFolder, modifier: Modifier = Modifier,
    onOpen: () -> Unit
) {
    val color = TeleCloudFolderPalette[
        (chat.chatId.hashCode() and Int.MAX_VALUE) % TeleCloudFolderPalette.size
    ]
    val context = LocalContext.current
    var shareOpen by remember { mutableStateOf(false) }
    var expiryDays by remember { mutableIntStateOf(0) }
    var shareLink by remember { mutableStateOf<StoredShareLink?>(null) }
    var shareLoading by remember { mutableStateOf(false) }
    var shareError by remember { mutableStateOf<String?>(null) }
    var shareAutoTried by remember { mutableStateOf(false) }
    // Link + QR must show the QR right away, not only after a second
    // button tap: create the invite link as soon as the sheet opens
    // (once per open; revoke does not silently recreate it).
    LaunchedEffect(shareOpen) {
        if (shareOpen && !shareAutoTried && shareLink == null && !shareLoading) {
            shareAutoTried = true
            shareLoading = true; shareError = null
            TelegramShareLinks.inviteLink(context, chat.chatId, chat.title, expiryDays) { link, err ->
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    shareLoading = false; shareLink = link; shareError = err
                }
            }
        }
        if (!shareOpen) shareAutoTried = false
    }
    FolderCard(
        folder = TeleCloudFolder("chat-${chat.chatId}", chat.title, color),
        childCount = 0, modifier = modifier,
        subtitle = when {
            chat.fileCount < 0 -> "${chat.kind} · Syncing\u2026"
            chat.fileCount == 1 -> "${chat.kind} · 1 file"
            else -> "${chat.kind} · ${chat.fileCount} files"
        },
        showMenu = true, photoPath = chat.photoPath,
        photoFileId = chat.photoFileId, onOpen = onOpen,
        onToggleStar = {}, onEdit = {}, onMove = {}, onDelete = {},
        onShare = { shareOpen = true }
    )
    if (shareOpen) {
        ShareLinkSheet(
            visible = true, title = chat.title, link = shareLink?.url,
            loading = shareLoading, error = shareError,
            note = "Invite link joins this " + chat.kind.lowercase() +
                ". No expiry, password or one-time limit. Revoke anytime.",
            expiryDays = expiryDays, onExpiryDays = { expiryDays = it; shareLink = null },
            onCreate = {
                shareLoading = true; shareError = null
                TelegramShareLinks.inviteLink(context, chat.chatId, chat.title, expiryDays) { link, err ->
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        shareLoading = false; shareLink = link; shareError = err
                    }
                }
            },
            onRevoke = shareLink?.let { stored -> {
                TelegramShareLinks.revoke(context, stored) { ok, err ->
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        if (ok) { shareLink = null; TcToaster.show("Link revoked") }
                        else shareError = err
                    }
                }
            } },
            onDismiss = { shareOpen = false }
        )
    }
}

/**
 * Real Telegram thumbnail for photo/video/document/animation/
 * audio messages: the thumbnail file id from history is
 * downloaded on demand (small, low priority) and shown; a
 * downloaded image file itself is used when present. Only when
 * Telegram has no thumbnail does the type icon on its gradient
 * show, so pre-existing linked-chat media renders as media, not
 * as generic icons.
 */
@Composable
internal fun CloudFileThumb(
    file: TelegramCloudFile,
    modifier: Modifier = Modifier,
    iconSize: androidx.compose.ui.unit.Dp = 32.dp
) {
    val kind = fileKindOf(file.name, false)
    val gradient = when (kind) {
        FileKind.Images -> listOf(Color(0xFFF7A8C4), Color(0xFFC44FD6))
        FileKind.Videos -> listOf(Color(0xFF9A7BFF), Color(0xFF4A3AFF))
        FileKind.Audio -> listOf(Color(0xFF2FD4C4), Color(0xFF1A7FD4))
        FileKind.Archives -> listOf(Color(0xFF8FA3BA), Color(0xFF4C5F78))
        FileKind.Apps -> listOf(Color(0xFF6DB3FF), Color(0xFF2F6FE0))
        FileKind.Folders -> listOf(Color(0xFFFFD166), Color(0xFFF59A1B))
        else -> listOf(Color(0xFFFFB84D), Color(0xFFEE7A3D))
    }
    val context = LocalContext.current
    var thumbnailPath by remember(file.thumbnailFileId, file.messageId) {
        mutableStateOf(file.thumbnailPath)
    }
    LaunchedEffect(file.thumbnailFileId, file.messageId) {
        if (thumbnailPath.isBlank() && file.thumbnailFileId != 0) {
            TelegramClientHub.get(context)
                .downloadThumbnail(file.thumbnailFileId) { path ->
                    if (path.isNotBlank()) thumbnailPath = path
                }
        }
    }
    val bitmap = remember(
        file.downloadedPath, thumbnailPath, file.messageId
    ) {
        val path = when {
            thumbnailPath.isNotBlank() -> thumbnailPath
            kind == FileKind.Images -> file.downloadedPath
            else -> ""
        }
        if (path.isBlank()) null else try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            if (bounds.outWidth <= 0) null else {
                var sample = 1
                while (bounds.outWidth / sample > 512 ||
                    bounds.outHeight / sample > 512
                ) sample *= 2
                BitmapFactory.decodeFile(
                    path,
                    BitmapFactory.Options().apply { inSampleSize = sample }
                )?.asImageBitmap()
            }
        } catch (_: Exception) { null }
    }
    Box(
        modifier.background(Brush.linearGradient(gradient)),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap, file.name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Icon(
                fileKindIcon(kind, file.name), null, tint = Color.White,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

/** File tile inside a cloud folder, as in the HTML cfgrid: gradient
 *  thumb by type, star badge top right, name and size below. */
@Composable
private fun CloudFileTile(
    file: TelegramCloudFile,
    starred: Boolean,
    onToggleStar: () -> Unit,
    onOpen: () -> Unit
) {
    Column(
        Modifier.height(178.dp)
            .tcSkeletonHandoffIn(file.messageId)
            .tcGlassSurface(RoundedCornerShape(22.dp), strong = true)
            .border(
                1.dp,
                Brush.linearGradient(
                    if (LocalTcDarkTheme.current) {
                        listOf(Color.White.copy(alpha = 0.22f), TcBlue.copy(alpha = 0.14f))
                    } else {
                        listOf(Color.White.copy(alpha = 0.65f), TcBlue.copy(alpha = 0.16f))
                    }
                ),
                RoundedCornerShape(22.dp)
            )
            .pressScaleClick(pressedScale = 0.97f, onClick = onOpen)
            .padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 12.dp)
    ) {
        Box(
            Modifier.fillMaxWidth().height(92.dp).clip(RoundedCornerShape(16.dp))
                .border(
                    1.dp, Color.White.copy(alpha = 0.45f),
                    RoundedCornerShape(16.dp)
                )
        ) {
            CloudFileThumb(file, Modifier.fillMaxSize(), iconSize = 36.dp)
            Box(
                Modifier.align(Alignment.TopEnd).padding(7.dp).size(30.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.85f))
                    .border(
                        1.dp, Color.White.copy(alpha = 0.9f), CircleShape
                    )
                    .clickable { onToggleStar() },
                contentAlignment = Alignment.Center
            ) {
                TcLiquidStar(
                    starred = starred, size = 16.dp,
                    filledColor = Color(0xFFE79A00),
                    emptyColor = Color(0xFF5B6672)
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            file.name, maxLines = 2, fontWeight = FontWeight.Normal,
            fontSize = 14.5.sp, lineHeight = 17.5.sp,
            modifier = Modifier.padding(horizontal = 2.dp).heightIn(min = 35.dp)
        )
        Text(
            tcFormatSize(file.size), color = TcMutedNow, fontSize = 12.5.sp,
            modifier = Modifier.padding(start = 2.dp, end = 2.dp, top = 3.dp)
        )
    }
}

/**
 * Folder categories offered in the New Folder dialog, as stored value
 * to label. The value is what TeleCloudFolder.category keeps, and
 * StorageRouting maps it to the matching category group.
 */
private val FolderCategoryOptions = listOf(
    "photos" to "Photos",
    "videos" to "Videos",
    "audio" to "Audio",
    "documents" to "Documents",
    "others" to "Others"
)

/**
 * Equal category pills, three over two with the last cell left empty
 * so every pill keeps the same width and height. Glass when off,
 * black pill when selected in the light theme and white pill in the
 * dark theme, matching the UI file dialog and pill styles.
 */
@Composable
private fun FolderCategoryPills(selected: String?, onSelect: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FolderCategoryOptions.chunked(3).forEach { rowOptions ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowOptions.forEach { (value, label) ->
                    val isSelected = value == selected
                    Box(
                        Modifier.weight(1f).height(40.dp)
                            .tcPressableGlass(
                                CircleShape, { onSelect(value) },
                                darkSurface = isSelected, small = true,
                                pressedScale = 0.94f
                            )
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            label,
                            color = if (isSelected) TcSelectedFgNow else TcInkNow,
                            fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
                repeat(3 - rowOptions.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
internal fun FolderEditDialog(
    title: String,
    initialName: String,
    initialColor: Long,
    confirmLabel: String,
    onDismiss: () -> Unit,
    // Pre-selected category for a new folder. Null hides the selector
    // (editing a folder, or a subfolder inheriting its parent one).
    initialCategory: String? = null,
    onConfirm: (String, Long, String?, String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var color by remember { mutableStateOf(initialColor) }
    var chatKind by remember { mutableStateOf("topic") }
    var category by remember {
        mutableStateOf(
            initialCategory ?: if (confirmLabel == "Create") "photos" else null
        )
    }
    TcAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                if (confirmLabel == "Create") {
                    Text(
                        "Create a folder in your Telegram cloud. All colours are free.",
                        color = TcMutedNow, fontSize = 14.sp
                    )
                    Spacer(Modifier.height(14.dp))
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(80) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Folder name") },
                    placeholder = { Text("Folder name") }
                )
                if (confirmLabel == "Create") {
                    Spacer(Modifier.height(16.dp))
                    Text("Create as", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "topic" to "Folder topic",
                            "group" to "Create group",
                            "channel" to "Create channel"
                        ).forEach { (kind, label) ->
                            val selected = chatKind == kind
                            Box(
                                Modifier.clip(CircleShape)
                                    .background(if (selected) TcSelectedNow else TcSegmentTrackNow)
                                    .clickable { chatKind = kind }
                                    .padding(horizontal = 12.dp, vertical = 9.dp)
                            ) {
                                Text(
                                    label, fontSize = 12.sp,
                                    color = if (selected) TcSelectedFgNow else TcInkNow,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
                if (category != null) {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "What will you keep in this folder?",
                        fontWeight = FontWeight.SemiBold, fontSize = 14.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    FolderCategoryPills(selected = category) { category = it }
                }
                Spacer(Modifier.height(16.dp))
                Text("Colour", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FolderPalette.forEach { option ->
                        Box(
                            Modifier.size(34.dp).clip(CircleShape).background(Color(option))
                                .then(
                                    if (option == color) Modifier.border(3.dp, TcInkNow, CircleShape)
                                    else Modifier
                                )
                                .clickable { color = option },
                            contentAlignment = Alignment.Center
                        ) {
                            if (option == color) {
                                Icon(Icons.Default.Check, "Selected colour", tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name.trim(), color, category, chatKind) },
                enabled = name.isNotBlank()
            ) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/**
 * Colour-only picker for one folder, opened from the card overflow
 * menu, a long press on the card, or the folder detail menu. The
 * picked colour is stored on that folder alone and shown on its
 * card and icon everywhere in TeleCloud.
 */
@Composable
internal fun FolderColourPickerDialog(
    folderName: String,
    initialColor: Long,
    onDismiss: () -> Unit,
    onPick: (Long) -> Unit
) {
    TcAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Colour for \"$folderName\"") },
        text = {
            Column {
                Text(
                    "Pick a colour for this folder. It changes this " +
                        "folder only, everywhere in TeleCloud.",
                    color = TcMutedNow, fontSize = 14.sp
                )
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TeleCloudFolderPalette.forEach { option ->
                        Box(
                            Modifier.size(34.dp).clip(CircleShape)
                                .background(Color(option))
                                .then(
                                    if (option == initialColor) {
                                        Modifier.border(3.dp, TcInkNow, CircleShape)
                                    } else Modifier
                                )
                                .clickable { onPick(option) },
                            contentAlignment = Alignment.Center
                        ) {
                            if (option == initialColor) {
                                Icon(
                                    Icons.Default.Check, "Current colour",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

// ---------- Private Vault (PIN-encrypted, app-private storage) ----------
// Files are AES-256-GCM encrypted at rest under a random vault key; the PIN
// only unwraps that key (see VaultCrypto). The wrapped key, its KDF salt and
// iteration count live in the telecloud_vault preferences. Decrypted copies
// exist only in cacheDir/vault_open while viewing, and are wiped on lock.

private fun vaultPrefs(context: Context) =
    context.getSharedPreferences("telecloud_vault", Context.MODE_PRIVATE)

/** Legacy pre-encryption PIN check, used once to migrate an old vault. */
private fun vaultPinHash(pin: String, salt: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
    return digest.digest("$salt:$pin".toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
}

/**
 * Creates a fresh vault key wrapped under [pin] and stores the wrap.
 * Legacy PIN hash keys are kept when [keepLegacyHash] is set, until the
 * plaintext-file migration has finished. Returns the unwrapped vault key.
 * Call off the main thread: the KDF is deliberately slow.
 */
private fun createWrappedVault(
    context: Context,
    pin: CharArray,
    pinLength: Int,
    keepLegacyHash: Boolean
): ByteArray {
    val salt = VaultCrypto.newSalt()
    val vaultKey = VaultCrypto.newVaultKey()
    try {
        val wrapped = VaultCrypto.wrapVaultKey(vaultKey, pin, salt)
        val editor = vaultPrefs(context).edit()
            .putString("kdf_salt", VaultCrypto.encodeBase64(salt))
            .putInt("kdf_iterations", VaultCrypto.PBKDF2_ITERATIONS)
            .putString("wrapped_vmk", VaultCrypto.encodeBase64(wrapped))
            .putInt("pin_length", pinLength)
        if (!keepLegacyHash) editor.remove("pin_hash").remove("pin_salt")
        check(editor.commit()) { "Could not save the vault key" }
        return vaultKey
    } catch (e: Exception) {
        VaultCrypto.wipe(vaultKey)
        throw e
    }
}

/**
 * Tries to unlock with [pin]. Returns the vault key, or null when the PIN is
 * wrong (GCM authentication failure on unwrap) or the stored wrap is
 * unreadable. A legacy vault with only a PIN hash is verified against the
 * hash once and upgraded to a wrapped key; its plaintext files are then
 * migrated by the vault screen. Call off the main thread.
 */
private fun tryUnlockVault(context: Context, pin: String): ByteArray? {
    val prefs = vaultPrefs(context)
    val pinChars = pin.toCharArray()
    try {
        val wrappedText = prefs.getString("wrapped_vmk", null)
        if (wrappedText != null) {
            val salt = VaultCrypto.decodeBase64(prefs.getString("kdf_salt", "") ?: "")
            val iterations = prefs.getInt("kdf_iterations", VaultCrypto.PBKDF2_ITERATIONS)
            return VaultCrypto.unwrapVaultKey(
                VaultCrypto.decodeBase64(wrappedText), pinChars, salt, iterations
            )
        }
        val legacyHash = prefs.getString("pin_hash", null) ?: return null
        val legacySalt = prefs.getString("pin_salt", "").orEmpty()
        val matches = MessageDigest.isEqual(
            vaultPinHash(pin, legacySalt).toByteArray(Charsets.UTF_8),
            legacyHash.toByteArray(Charsets.UTF_8)
        )
        if (!matches) return null
        return createWrappedVault(context, pinChars, pin.length, keepLegacyHash = true)
    } catch (_: Exception) {
        return null
    } finally {
        pinChars.fill('\u0000')
    }
}

private fun normalizeRecoveryKey(key: String) = key.uppercase().filter { it.isLetterOrDigit() }
private fun formatRecoveryKey(raw: String) = raw.chunked(4).joinToString("-")
/** Creates/regenerates recovery key: verifies PIN, wraps same VMK under random 128-bit key. Shown once. */
private fun createRecoveryKey(context: Context, pin: String): String? {
    val vaultKey = tryUnlockVault(context, pin) ?: return null
    try {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val random = java.security.SecureRandom()
        val raw = (1..32).map { alphabet[random.nextInt(alphabet.length)] }.joinToString("")
        val salt = VaultCrypto.newSalt(); val chars = raw.toCharArray()
        try {
            val wrapped = VaultCrypto.wrapVaultKey(vaultKey, chars, salt)
            val ok = vaultPrefs(context).edit()
                .putString("recovery_salt", VaultCrypto.encodeBase64(salt))
                .putInt("recovery_iterations", VaultCrypto.PBKDF2_ITERATIONS)
                .putString("recovery_wrapped_vmk", VaultCrypto.encodeBase64(wrapped)).commit()
            return if (ok) formatRecoveryKey(raw) else null
        } finally { chars.fill('\u0000') }
    } catch (_: Exception) { return null } finally { VaultCrypto.wipe(vaultKey) }
}
/** Recovery: unwrap with recovery key, rewrap under new PIN. */
private fun recoverVaultWithKey(context: Context, recoveryKey: String, newPin: String): Boolean {
    val prefs = vaultPrefs(context)
    val wrappedText = prefs.getString("recovery_wrapped_vmk", null) ?: return false
    val chars = normalizeRecoveryKey(recoveryKey).toCharArray()
    var vaultKey: ByteArray? = null
    try {
        vaultKey = VaultCrypto.unwrapVaultKey(
            VaultCrypto.decodeBase64(wrappedText), chars,
            VaultCrypto.decodeBase64(prefs.getString("recovery_salt", "") ?: ""),
            prefs.getInt("recovery_iterations", VaultCrypto.PBKDF2_ITERATIONS))
        val salt = VaultCrypto.newSalt(); val pinChars = newPin.toCharArray()
        try {
            val wrapped = VaultCrypto.wrapVaultKey(vaultKey, pinChars, salt)
            return prefs.edit().putString("kdf_salt", VaultCrypto.encodeBase64(salt))
                .putInt("kdf_iterations", VaultCrypto.PBKDF2_ITERATIONS)
                .putString("wrapped_vmk", VaultCrypto.encodeBase64(wrapped))
                .putInt("pin_length", newPin.length).commit()
        } finally { pinChars.fill('\u0000') }
    } catch (_: Exception) { return false } finally { chars.fill('\u0000'); VaultCrypto.wipe(vaultKey) }
}

private data class VaultEntry(
    val file: File,
    val displayName: String,
    val sizeBytes: Long,
    val encrypted: Boolean
)

/**
 * Encrypts any plaintext files left in the vault (legacy vault or an
 * interrupted migration), then lists the vault entries with display names
 * read from the encrypted headers. Returns the entries and how many files
 * could not be encrypted yet; those stay listed so nothing is hidden.
 * Call on an IO dispatcher.
 */
private fun loadVaultEntries(context: Context, vaultDir: File, vaultKey: ByteArray): Pair<List<VaultEntry>, Int> {
    vaultDir.mkdirs()
    var failures = 0
    vaultDir.listFiles()?.filter { it.isFile }?.forEach { file ->
        when {
            file.name.endsWith(".${VaultCrypto.ENCRYPTED_EXTENSION}.tmp") -> {
                // Only stale temps from an interrupted session; a fresh one
                // may belong to an add still in progress.
                if (System.currentTimeMillis() - file.lastModified() > 3_600_000L) file.delete()
            }
            file.name.endsWith(".${VaultCrypto.ENCRYPTED_EXTENSION}") -> Unit
            VaultCrypto.isEncryptedFile(file) -> {
                // Encrypted content under a plain name (interrupted rename):
                // move it to a random vault name.
                val renamed = File(vaultDir, "${UUID.randomUUID()}.${VaultCrypto.ENCRYPTED_EXTENSION}")
                if (!file.renameTo(renamed)) failures++
            }
            else -> try {
                VaultCrypto.encryptFileInPlace(file, vaultDir, vaultKey)
            } catch (_: Exception) {
                failures++
            }
        }
    }
    if (failures == 0) {
        // Migration complete: the legacy PIN hash is no longer needed.
        vaultPrefs(context).edit().remove("pin_hash").remove("pin_salt").apply()
    }
    val entries = vaultDir.listFiles()
        ?.filter { it.isFile && !it.name.endsWith(".${VaultCrypto.ENCRYPTED_EXTENSION}.tmp") }
        ?.map { file ->
        if (file.name.endsWith(".${VaultCrypto.ENCRYPTED_EXTENSION}")) {
            try {
                val info = file.inputStream().buffered().use { input ->
                    VaultCrypto.readHeaderInfo(input, vaultKey)
                }
                VaultEntry(file, info.displayName, VaultCrypto.plainSize(file, info.headerPlainBytes), true)
            } catch (_: Exception) {
                VaultEntry(file, "Encrypted file", file.length(), true)
            }
        } else {
            VaultEntry(file, file.name, file.length(), false)
        }
    }.orEmpty().sortedBy { it.displayName.lowercase() }
    return entries to failures
}

/** Deletes decrypted viewing copies, overwriting them first. Call on IO. */
private fun wipeVaultOpenCache(context: Context) {
    val dir = File(context.cacheDir, "vault_open")
    val snapshot = dir.listFiles()?.toList().orEmpty()
    snapshot.forEach { child -> wipeAndDelete(child) }
    dir.delete()
}

private fun wipeAndDelete(file: File) {
    if (file.isDirectory) {
        file.listFiles()?.forEach { wipeAndDelete(it) }
    } else if (file.isFile) {
        try {
            val length = file.length()
            file.outputStream().use { output ->
                val zeros = ByteArray(64 * 1024)
                var remaining = length
                while (remaining > 0) {
                    val write = minOf(remaining, zeros.size.toLong()).toInt()
                    output.write(zeros, 0, write)
                    remaining -= write
                }
            }
        } catch (_: Exception) { }
    }
    file.delete()
}

private fun vaultCacheFileName(displayName: String): String {
    val clean = displayName.substringAfterLast('/').substringAfterLast('\\')
        .filter { it.code >= 32 }.trim()
    return clean.ifBlank { "vault_file" }
}

/** First-opening vault intro on a solid background, as in the UI file:
 *  shield stage with pulse rings, staggered pills, title, tap to continue.
 *  Copy is honest now that files are truly encrypted on this device. */
@Composable
private fun VaultIntro(onDone: () -> Unit) {
    var step by remember { mutableIntStateOf(0) }
    var leaving by remember { mutableStateOf(false) }
    val introScope = rememberCoroutineScope()
    fun finish() {
        if (leaving) return
        leaving = true
        introScope.launch {
            // HTML leaving: inner rises 18px, scales .98, fades .45s.
            delay(480)
            onDone()
        }
    }
    LaunchedEffect(Unit) {
        // UI file timing: pills at 1.08/1.22/1.36s, title 1.52s, sub 1.64s,
        // hint 2.05s, auto-continue at 2.9s.
        delay(1080); step = 1
        delay(140); step = 2
        delay(140); step = 3
        delay(160); step = 4
        delay(120); step = 5
        delay(410); step = 6
        delay(850); finish()
    }
    val introDark = LocalTcDarkTheme.current
    val introBackground = Brush.verticalGradient(
        if (introDark) {
            listOf(Color(0xFF131C2A), Color(0xFF0A111E))
        } else {
            listOf(Color(0xFFEEF2F6), Color(0xFFDDE6EE), Color(0xFFB9C7D6))
        }
    )
    // HTML fadeup rise is translateY(14px).
    val risePx = with(androidx.compose.ui.platform.LocalDensity.current) {
        14.dp.roundToPx()
    }
    val leaveAlpha by animateFloatAsState(
        if (leaving) 0f else 1f, tween(450, easing = TcEase),
        label = "vaultIntroLeaveAlpha"
    )
    val leaveRisePx = with(androidx.compose.ui.platform.LocalDensity.current) {
        18.dp.toPx()
    }
    Column(
        Modifier.fillMaxSize().background(introBackground)
            .clickable { finish() }
            .padding(start = 28.dp, end = 28.dp, top = 60.dp, bottom = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
      Column(
        Modifier.widthIn(max = 300.dp).graphicsLayer {
            alpha = leaveAlpha
            translationY = -(1f - leaveAlpha) * leaveRisePx
            val sc = 0.98f + leaveAlpha * 0.02f
            scaleX = sc; scaleY = sc
        },
        horizontalAlignment = Alignment.CenterHorizontally
      ) {
        Box(Modifier.size(136.dp), contentAlignment = Alignment.Center) {
            // HTML vi-pulse: two rings, 1.5s ease-out, delays
            // 1.02s (ink .34) and 1.38s (green .4), scale .94 -> 1.3,
            // opacity .6 -> 0 by 70%.
            var ringStep by remember { mutableIntStateOf(0) }
            LaunchedEffect(Unit) {
                delay(1020); ringStep = 1
                delay(360); ringStep = 2
            }
            val ring1 by animateFloatAsState(
                if (ringStep >= 1) 1.3f else 0.94f,
                tween(1500, easing = TcEase), label = "vaultRing1"
            )
            val ring2 by animateFloatAsState(
                if (ringStep >= 2) 1.3f else 0.94f,
                tween(1500, easing = TcEase), label = "vaultRing2"
            )
            Box(
                Modifier.size(122.dp).graphicsLayer {
                    scaleX = ring1; scaleY = ring1
                    alpha = if (ringStep >= 1) {
                        (1f - (ring1 - 0.94f) / 0.36f).coerceIn(0f, 1f) * 0.6f
                    } else 0f
                }.border(2.dp, TcInkNow.copy(alpha = 0.34f), CircleShape)
            )
            Box(
                Modifier.size(122.dp).graphicsLayer {
                    scaleX = ring2; scaleY = ring2
                    alpha = if (ringStep >= 2) {
                        (1f - (ring2 - 0.94f) / 0.36f).coerceIn(0f, 1f) * 0.6f
                    } else 0f
                }.border(2.dp, TcGreen.copy(alpha = 0.4f), CircleShape)
            )
            Box(
                Modifier.size(122.dp)
                    .tcGlassSurface(CircleShape, strong = true)
                    .border(
                        2.dp,
                        if (introDark) Color.White.copy(alpha = 0.28f)
                        else Color(0xFFB9C4D0),
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Shield, null, tint = TcInkNow, modifier = Modifier.size(94.dp))
            }
            // HTML vi-badge: .45s spring, delay 1.12s, scale .4 rotate -18.
            var badgeShown by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) { delay(1120); badgeShown = true }
            androidx.compose.animation.AnimatedVisibility(
                visible = badgeShown,
                modifier = Modifier.align(Alignment.BottomEnd)
                    .padding(end = 4.dp, bottom = 9.dp),
                enter = fadeIn(tween(450, easing = TcSpringEasing)) +
                    scaleIn(tween(450, easing = TcSpringEasing), initialScale = 0.4f)
            ) {
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(TcGreen),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Default.Lock, null, tint = Color.White, modifier = Modifier.size(17.dp)) }
            }
        }
        Spacer(Modifier.height(26.dp))
        Column(Modifier.width(IntrinsicSize.Max)) {
        listOf("AES-256 encrypted", "PIN protected", "Only you can open it")
            .forEachIndexed { index, label ->
                // Layout stays reserved like the HTML fadeup, so the
                // centred column does not jump as each pill appears.
                val pillAlpha by animateFloatAsState(
                    if (step > index) 1f else 0f,
                    tween(420, easing = TcSpringEasing),
                    label = "vaultIntroPill"
                )
                Row(
                        Modifier.fillMaxWidth().height(40.dp)
                            .graphicsLayer {
                                alpha = pillAlpha
                                translationY = (1f - pillAlpha) * risePx
                            }
                            .tcGlassSurface(CircleShape, strong = true)
                            .border(
                                1.dp,
                                if (introDark) {
                                    Color.White.copy(alpha = 0.24f)
                                } else Color(0xFF12171B).copy(alpha = 0.16f),
                                CircleShape
                            )
                            .padding(start = 10.dp, end = 18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.size(22.dp).clip(CircleShape).background(TcGreen),
                            contentAlignment = Alignment.Center
                        ) { Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(13.dp)) }
                        Spacer(Modifier.width(9.dp))
                        Text(label, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(10.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
        val titleAlpha by animateFloatAsState(
            if (step >= 4) 1f else 0f, tween(420, easing = TcEase),
            label = "vaultIntroTitle"
        )
        Text(
            "Private Vault", fontSize = 34.sp,
            fontWeight = FontWeight.ExtraBold, color = TcInkNow,
            modifier = Modifier.align(Alignment.Start).graphicsLayer {
                alpha = titleAlpha
                translationY = (1f - titleAlpha) * risePx
            }
        )
        Spacer(Modifier.height(8.dp))
        val subAlpha by animateFloatAsState(
            if (step >= 5) 1f else 0f, tween(420, easing = TcEase),
            label = "vaultIntroSub"
        )
        Text(
            "Encrypted on this phone, only your PIN opens it. Never stored on our servers.",
            color = TcMutedNow, fontSize = 14.5.sp, lineHeight = 21.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Start,
            modifier = Modifier.align(Alignment.Start).graphicsLayer {
                alpha = subAlpha
                translationY = (1f - subAlpha) * risePx
            }
        )
        Spacer(Modifier.height(22.dp))
        val hintAlpha by animateFloatAsState(
            if (step >= 6) 1f else 0f, tween(400, easing = TcEase),
            label = "vaultIntroHint"
        )
        Text(
            "Tap to continue",
            color = if (introDark) Color(0xFFC7D3E2) else Color(0xFF4C5966),
            fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.graphicsLayer {
                alpha = hintAlpha
                translationY = (1f - hintAlpha) * risePx
            }
        )
      }
    }
}

/** PIN pad as in the UI file: perfect 66dp circles, 0 in the middle column,
 *  dots, then a green open-lock ring for 580ms before the vault opens. */
@Composable
private fun VaultPinPad(onCancel: () -> Unit, onUnlocked: (ByteArray) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { vaultPrefs(context) }
    val hasPin = remember { prefs.contains("wrapped_vmk") || prefs.contains("pin_hash") }
    val knownLength = remember { prefs.getInt("pin_length", 0) }
    val animationsEnabled = LocalTcAnimationsEnabled.current
    var pin by remember { mutableStateOf("") }
    var firstPin by remember { mutableStateOf<String?>(null) }
    var status by remember {
        mutableStateOf(
            if (hasPin) "Enter your PIN to open the vault"
            else "Choose a 4-digit PIN for your vault"
        )
    }
    var unlocking by remember { mutableStateOf(false) }
    // True while the PIN is being checked off the main thread (the KDF is
    // deliberately slow); the pad look and flow stay exactly as they were.
    var verifying by remember { mutableStateOf(false) }
    var showRecoveryUnlock by remember { mutableStateOf(false) }

    fun finishUnlock(vaultKey: ByteArray) {
        unlocking = true
        status = "Unlocked"
        scope.launch {
            try {
                delay(if (animationsEnabled) 640 else 60)
                onUnlocked(vaultKey)
            } catch (e: CancellationException) {
                VaultCrypto.wipe(vaultKey)
                throw e
            }
        }
    }

    fun checkPin(value: String) {
        if (unlocking || verifying) return
        val pinGuard = PinAttemptStore(context, "vault")
        if (hasPin && pinGuard.lockedRemainingMs() > 0) {
            pin = ""; status = "Too many wrong PINs. " + PinLockout.label(pinGuard.lockedRemainingMs())
            return
        }
        if (!hasPin) {
            val first = firstPin
            if (first == null) {
                firstPin = value; pin = ""
                status = "Enter the PIN again to confirm"
            } else if (first == value) {
                verifying = true
                scope.launch {
                    val vaultKey = try {
                        withContext(Dispatchers.Default) {
                            val pinChars = value.toCharArray()
                            try {
                                createWrappedVault(context, pinChars, value.length, keepLegacyHash = false)
                            } finally {
                                pinChars.fill('\u0000')
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                    verifying = false
                    if (vaultKey != null) {
                        finishUnlock(vaultKey)
                    } else {
                        firstPin = null; pin = ""
                        status = "Could not set up the vault. Choose a 4-digit PIN"
                    }
                }
            } else {
                firstPin = null; pin = ""
                status = "PINs do not match. Choose a 4-digit PIN"
            }
            return
        }
        verifying = true
        scope.launch {
            val vaultKey = withContext(Dispatchers.Default) { tryUnlockVault(context, value) }
            verifying = false
            if (vaultKey != null) {
                pinGuard.recordSuccess()
                finishUnlock(vaultKey)
            } else {
                pinGuard.recordFailure()
                pin = ""
                status = "Wrong PIN. Try again"
            }
        }
    }

    fun press(digit: String) {
        if (unlocking || verifying) return
        if (digit == "back") {
            pin = pin.dropLast(1)
            return
        }
        val maxLength = when {
            !hasPin -> 4
            knownLength > 0 -> knownLength
            else -> 8
        }
        if (pin.length >= maxLength) return
        pin += digit
        // Auto-check at the known length (4 for new PINs, as in the UI file);
        // legacy longer PINs check on each digit from 4 up. That per-digit
        // check only works for a legacy hash vault; a wrapped vault uses the
        // known length or the Unlock button below.
        if (pin.length == maxLength || (hasPin && knownLength == 0 && pin.length >= 4 &&
                !prefs.contains("wrapped_vmk") &&
                vaultPinHash(pin, prefs.getString("pin_salt", "").orEmpty()) ==
                prefs.getString("pin_hash", ""))
        ) {
            checkPin(pin)
        }
    }

    val lockBgTop by animateColorAsState(
        if (unlocking) Color(0xFF27B463) else Color(0xFF303D4E),
        tween(if (animationsEnabled) 380 else 0, easing = TcEase),
        label = "vaultLockBgTop"
    )
    val lockBgBottom by animateColorAsState(
        if (unlocking) Color(0xFF0D7A4B) else Color(0xFF111720),
        tween(if (animationsEnabled) 380 else 0, easing = TcEase),
        label = "vaultLockBgBottom"
    )
    val padAlpha by animateFloatAsState(
        if (unlocking) 0.32f else 1f,
        tween(if (animationsEnabled) 300 else 0, easing = TcEase),
        label = "vaultPinPadAlpha"
    )
    val ringScale by animateFloatAsState(
        if (unlocking) 1.22f else 0.92f,
        tween(if (animationsEnabled) 580 else 0, easing = TcEase), label = "vaultLockRing"
    )

    AnimatedVisibility(
        visible = true,
        enter = if (animationsEnabled) {
            slideInVertically(tween(520, easing = TcSpringEasing)) { it / 3 } +
                fadeIn(tween(520, easing = TcSpringEasing))
        } else fadeIn(tween(0))
    ) {
        Box(
            Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 40.dp),
            contentAlignment = Alignment.Center
        ) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(27.dp))
                .background(
                    Brush.linearGradient(
                        if (LocalTcDarkTheme.current) {
                            listOf(Color(0xFF2B384C), Color(0xFF141E2D))
                        } else {
                            listOf(Color(0xFFFBFDFF), Color(0xFFE7EEF5))
                        }
                    )
                )
                .border(
                    1.dp,
                    if (LocalTcDarkTheme.current) {
                        Color.White.copy(alpha = 0.24f)
                    } else Color(0xFF12171B).copy(alpha = 0.12f),
                    RoundedCornerShape(27.dp)
                )
                .verticalScroll(rememberScrollState())
                .padding(21.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(70.dp)
                        .graphicsLayer { scaleX = ringScale; scaleY = ringScale }
                        .border(
                            2.dp,
                            TcGreen.copy(alpha = if (unlocking) 0.55f else 0f),
                            RoundedCornerShape(24.dp)
                        )
                )
                Box(
                    Modifier.size(56.dp).clip(RoundedCornerShape(19.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(lockBgTop, lockBgBottom)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    val unlockAlpha by animateFloatAsState(
                        if (unlocking) 1f else 0f,
                        tween(if (animationsEnabled) 380 else 0, easing = TcSpringEasing),
                        label = "vaultLockIcon"
                    )
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Lock, null, tint = Color.White,
                            modifier = Modifier.size(27.dp).graphicsLayer {
                                alpha = 1f - unlockAlpha
                                rotationZ = unlockAlpha * 14f
                                val sc = 1f - unlockAlpha * 0.28f
                                scaleX = sc; scaleY = sc
                            }
                        )
                        Icon(
                            Icons.Default.LockOpen, null, tint = Color.White,
                            modifier = Modifier.size(27.dp).graphicsLayer {
                                alpha = unlockAlpha
                                rotationZ = (1f - unlockAlpha) * -16f
                                val sc = 0.72f + unlockAlpha * 0.28f
                                scaleX = sc; scaleY = sc
                            }
                        )
                    }
                }
            }
            Spacer(Modifier.height(11.dp))
            Text("Private Vault", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = TcInkNow)
            Spacer(Modifier.height(12.dp))
            Text(
                status,
                color = when {
                    unlocking && LocalTcDarkTheme.current -> Color(0xFF3DDC84)
                    unlocking -> Color(0xFF0D7A4B)
                    else -> TcMutedNow
                },
                fontSize = 15.5.sp, lineHeight = 22.sp,
                fontWeight = if (unlocking) FontWeight.Bold else FontWeight.Normal,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val dots = maxOf(4, pin.length)
                repeat(dots) { index ->
                    val full = index < pin.length
                    val dotScale by animateFloatAsState(
                        if (full) 1.12f else 1f,
                        tween(if (animationsEnabled) 180 else 0, easing = TcEase),
                        label = "vaultPinDot"
                    )
                    Box(
                        Modifier.size(13.dp)
                            .graphicsLayer { scaleX = dotScale; scaleY = dotScale }
                            .clip(CircleShape)
                            .background(
                                when {
                                    full && unlocking -> Brush.linearGradient(
                                        listOf(TcGreen, TcGreen)
                                    )
                                    // Logo-accent signature: filled dots
                                    // carry the TeleCloud blue gradient.
                                    full -> Brush.linearGradient(
                                        listOf(Color(0xFF4A86E8), Color(0xFF2F6FE0))
                                    )
                                    else -> Brush.linearGradient(
                                        listOf(Color.Transparent, Color.Transparent)
                                    )
                                }
                            )
                            .border(
                                2.dp,
                                if (full) Color.Transparent else if (LocalTcDarkTheme.current) Color(0xFFAEBFD2) else Color(0xFF667585),
                                CircleShape
                            )
                    )
                }
            }
            Spacer(Modifier.height(17.dp))
            val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "", "0", "back")
            keys.chunked(3).forEachIndexed { rowIndex, row ->
                Row(
                    Modifier.graphicsLayer { alpha = padAlpha },
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    row.forEach { key ->
                        if (key.isEmpty()) {
                            Spacer(Modifier.size(60.dp))
                        } else {
                            Box(
                                Modifier.size(60.dp).clip(CircleShape)
                                    .background(
                                        Brush.linearGradient(
                                            if (LocalTcDarkTheme.current) {
                                                listOf(
                                                    Color.White.copy(alpha = 0.26f),
                                                    Color.White.copy(alpha = 0.12f)
                                                )
                                            } else {
                                                listOf(
                                                    Color.White,
                                                    Color(0xFFDFE8F1)
                                                )
                                            }
                                        )
                                    )
                                    .border(
                                        1.5.dp,
                                        if (LocalTcDarkTheme.current) {
                                            Color.White.copy(alpha = 0.42f)
                                        } else {
                                            Color(0xFF12171B).copy(alpha = 0.24f)
                                        },
                                        CircleShape
                                    )
                                    .pressScaleClick(
                                        enabled = !unlocking,
                                        pressedScale = 0.92f,
                                        onClick = { press(key) }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (key == "back") {
                                    Icon(
                                        Icons.Default.Backspace, "Delete digit",
                                        tint = TcInkNow, modifier = Modifier.size(24.dp)
                                    )
                                } else {
                                    Text(key, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = TcInkNow)
                                }
                            }
                        }
                    }
                }
                if (rowIndex < 3) Spacer(Modifier.height(12.dp))
            }
            if (hasPin && knownLength == 0 && pin.length >= 4 && !unlocking && !verifying) {
                TextButton(onClick = { checkPin(pin) }) { Text("Unlock") }
            }
            // HTML .cancel margin-top 16; TextButton carries its own
            // top padding, so 6dp lands the label on that line.
            if (hasPin && prefs.contains("recovery_wrapped_vmk")) {
                TextButton(onClick = { showRecoveryUnlock = true }, enabled = !unlocking) { Text("Forgot PIN? Use recovery key") }
            }
            Spacer(Modifier.height(6.dp))
            TextButton(
                onClick = onCancel, enabled = !unlocking,
                modifier = Modifier.graphicsLayer { alpha = padAlpha }
            ) { Text("Cancel") }
        }
        }
    }
    if (showRecoveryUnlock) {
        var recoveryInput by remember { mutableStateOf("") }
        var recoveryNewPin by remember { mutableStateOf("") }
        var recoveryError by remember { mutableStateOf("") }
        var recovering by remember { mutableStateOf(false) }
        TcAlertDialog(
            onDismissRequest = { if (!recovering) showRecoveryUnlock = false },
            title = { Text("Recovery key") },
            text = { Column {
                Text("Enter your recovery key and choose a new 4-digit PIN.", color = TcMutedNow, fontSize = 14.sp)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(value = recoveryInput, onValueChange = { recoveryInput = it.uppercase().take(48) }, label = { Text("Recovery key") }, singleLine = false, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(value = recoveryNewPin, onValueChange = { recoveryNewPin = it.filter { c -> c.isDigit() }.take(4) }, label = { Text("New PIN") }, singleLine = true,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth())
                if (recoveryError.isNotBlank()) { Spacer(Modifier.height(10.dp)); Text(recoveryError, color = Color(0xFFB3261E), fontSize = 13.sp) }
            } },
            confirmButton = { TextButton(enabled = !recovering && recoveryInput.isNotBlank() && recoveryNewPin.length == 4, onClick = {
                recovering = true; recoveryError = ""
                scope.launch {
                    val ok = withContext(Dispatchers.Default) { recoverVaultWithKey(context, recoveryInput, recoveryNewPin) }
                    recovering = false
                    if (ok) { showRecoveryUnlock = false; status = "PIN reset. Enter your new PIN"; pin = "" }
                    else recoveryError = "Recovery key is wrong."
                }
            }) { Text(if (recovering) "Checking" else "Reset PIN") } },
            dismissButton = { TextButton(onClick = { showRecoveryUnlock = false }, enabled = !recovering) { Text("Cancel") } }
        )
    }
}

/** Fade-up stagger after unlock (UI file: 420ms, delays 170/240/310/360ms). */
@Composable
private fun VaultStagger(
    index: Int, delayMs: Long? = null, content: @Composable () -> Unit
) {
    val animationsEnabled = LocalTcAnimationsEnabled.current
    var shown by remember { mutableStateOf(!animationsEnabled) }
    LaunchedEffect(Unit) {
        if (animationsEnabled) {
            delay(
                delayMs ?: when (index) {
                    0 -> 170L; 1 -> 240L; 2 -> 310L; else -> 360L
                }
            )
            shown = true
        }
    }
    val alpha by animateFloatAsState(
        if (shown) 1f else 0f,
        tween(if (animationsEnabled) 420 else 0, easing = TcEase),
        label = "vaultStagger"
    )
    val risePx = with(androidx.compose.ui.platform.LocalDensity.current) { 14.dp.toPx() }
    Box(Modifier.graphicsLayer {
        this.alpha = alpha; translationY = (1f - alpha) * risePx
    }) {
        content()
    }
}
@Composable
private fun VaultScreen(
    vaultKey: ByteArray, onClose: () -> Unit,
    onOpenVaultSettings: (() -> Unit)? = null
) {
    // System Back locks the vault and returns to where it was opened
    // from (Home or Settings), as in the HTML lock flow.
    BackHandler { onClose() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val vaultDir = remember { File(context.filesDir, "vault").apply { mkdirs() } }
    var entries by remember { mutableStateOf<List<VaultEntry>>(emptyList()) }
    var pendingDelete by remember { mutableStateOf<VaultEntry?>(null) }
    var disposed by remember { mutableStateOf(false) }

    // Each operation uses its own copy of the key, wiped when it finishes,
    // so locking (which wipes the held key) mid-operation cannot corrupt a
    // file being encrypted or decrypted.
    suspend fun <T> withKeyCopy(block: suspend (ByteArray) -> T): T {
        val keyCopy = vaultKey.copyOf()
        try {
            return block(keyCopy)
        } finally {
            VaultCrypto.wipe(keyCopy)
        }
    }

    // On entry: wipe any decrypted cache left by an earlier session, migrate
    // plaintext files to encrypted ones, then list. On exit (lock, back or
    // leaving the screen): wipe the decrypted viewing cache.
    LaunchedEffect(Unit) {
        val (loaded, failures) = withKeyCopy { key ->
            withContext(Dispatchers.IO) {
                wipeVaultOpenCache(context)
                loadVaultEntries(context, vaultDir, key)
            }
        }
        entries = loaded
        if (failures > 0) {
            TcToaster.show("Some vault files could not be encrypted yet.")
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            disposed = true
            val appContext = context.applicationContext
            Thread { wipeVaultOpenCache(appContext) }.start()
        }
    }

    fun openEntry(entry: VaultEntry) {
        scope.launch {
            val opened = withKeyCopy { key ->
                withContext(Dispatchers.IO) {
                try {
                    val dir = File(
                        File(context.cacheDir, "vault_open"), UUID.randomUUID().toString()
                    ).apply { mkdirs() }
                    val destination = File(dir, vaultCacheFileName(entry.displayName))
                    if (entry.encrypted) {
                        VaultCrypto.decryptToFile(entry.file, destination, key)
                    } else {
                        // Plaintext leftover that could not be migrated yet:
                        // view it from cache the same way, never in place.
                        entry.file.inputStream().buffered().use { input ->
                            destination.outputStream().buffered().use { output ->
                                input.copyTo(output)
                            }
                        }
                    }
                    destination
                } catch (_: Exception) {
                    null
                }
                }
            }
            if (disposed) {
                // Locked while decrypting: do not open the viewer, and make
                // sure the decrypted copy is wiped.
                withContext(Dispatchers.IO) { wipeVaultOpenCache(context) }
                return@launch
            }
            if (opened == null) {
                TcToaster.show("Could not open this file.")
                return@launch
            }
            try {
                val uri = FileProvider.getUriForFile(
                    context, context.packageName + ".fileprovider", opened
                )
                val extension = entry.displayName.substringAfterLast('.', "").lowercase()
                val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: "*/*"
                context.startActivity(
                    Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                )
            } catch (_: Exception) {
                TcToaster.show("No app found to open this file.")
            }
        }
    }

    val addPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                var added = 0
                val knownNames = entries.map { it.displayName }.toMutableSet()
                withKeyCopy { key ->
                withContext(Dispatchers.IO) {
                    uris.forEach { uri ->
                        var temp: File? = null
                        try {
                            val name = context.contentResolver.query(
                                uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null
                            )?.use { cursor ->
                                if (cursor.moveToFirst()) cursor.getString(0) else null
                            }?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
                                ?: "vault_file_${System.currentTimeMillis()}"
                            var uniqueName = name
                            var counter = 1
                            while (uniqueName in knownNames) {
                                val base = name.substringBeforeLast('.', name)
                                val ext = name.substringAfterLast('.', "")
                                uniqueName =
                                    if (ext.isBlank()) "${base}_$counter" else "${base}_$counter.$ext"
                                counter++
                            }
                            knownNames.add(uniqueName)
                            val id = UUID.randomUUID().toString()
                            val tempFile =
                                File(vaultDir, "$id.${VaultCrypto.ENCRYPTED_EXTENSION}.tmp")
                            temp = tempFile
                            val destination =
                                File(vaultDir, "$id.${VaultCrypto.ENCRYPTED_EXTENSION}")
                            context.contentResolver.openInputStream(uri)?.use { input ->
                                tempFile.outputStream().buffered().use { output ->
                                    VaultCrypto.encryptStream(input, output, key, uniqueName)
                                }
                            } ?: error("Could not read file")
                            check(tempFile.renameTo(destination)) { "Could not save vault file" }
                            added++
                        } catch (_: Exception) {
                            temp?.delete()
                        }
                    }
                }
                entries = withContext(Dispatchers.IO) {
                    loadVaultEntries(context, vaultDir, key).first
                }
                }
                TcToaster.show(if (added > 0) "Added to Private Vault"
else "No files could be added to the vault")
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(bottom = tcScreenBottomPadding())) {
        VaultStagger(0, 0L) {
        Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            BlackCircleButton(Icons.Default.ArrowBack, "Lock vault", onClose)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                HandHeading("Private Vault", size = 27)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(TcGreen))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Unlocked · end-to-end encrypted",
                        color = TcMutedNow, fontSize = 15.sp
                    )
                }
            }
            if (onOpenVaultSettings != null) {
                BlackCircleButton(Icons.Default.Tune, "Vault settings", onOpenVaultSettings)
            } else {
                BlackCircleButton(Icons.Default.Lock, "Lock now", onClose)
            }
        }
        }
        // Equal Add / Lock now pills, as in the UI file
        VaultStagger(0, 70L) {
        Row(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            Box(
                Modifier.weight(1f).height(48.dp).clip(CircleShape).background(TcSelectedNow)
                    .pressScaleClick(onClick = { addPicker.launch(arrayOf("*/*")) }),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.PlaylistAdd, null, tint = TcSelectedFgNow, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Add to vault", color = TcSelectedFgNow, fontWeight = FontWeight.SemiBold)
                }
            }
            Box(
                Modifier.weight(1f).height(48.dp).clip(CircleShape).background(TcCardNow)
                    .border(1.5.dp, if (LocalTcDarkTheme.current) Color.White.copy(alpha = 0.18f) else Color(0xFFD5DDE6), CircleShape)
                    .pressScaleClick(onClick = onClose),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Lock, null, tint = TcInkNow, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Lock now", color = TcInkNow, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        }
        VaultStagger(0, 130L) {
        Row(
            Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Vault files", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "${entries.size}", color = TcFaintNow, fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        }
        if (entries.isEmpty()) {
            EmptyState(
                Icons.Default.Lock, "Vault is empty",
                "Add files and only your PIN opens them."
            )
            Row(Modifier.padding(top = 14.dp)) {
                Icon(Icons.Default.Shield, null, tint = TcMutedNow, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    "Vault files are encrypted on this phone before they reach Telegram. Only your PIN opens them.",
                    color = TcMutedNow, fontSize = 15.5.sp, lineHeight = 22.5.sp
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxSize()) {
                itemsIndexed(
                    entries,
                    key = { _, entry -> entry.file.absolutePath }
                ) { position, entry ->
                    VaultStagger(position) {
                    WhiteCard(
                        Modifier.fillMaxWidth(), onClick = { openEntry(entry) },
                        radius = 22.dp
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(
                                horizontal = 14.dp, vertical = 11.dp
                            ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FileTypeBadge(entry.displayName, false)
                            Spacer(Modifier.width(13.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    entry.displayName, maxLines = 1,
                                    fontWeight = FontWeight.SemiBold, fontSize = 17.sp
                                )
                                val ext = entry.displayName
                                    .substringAfterLast('.', "").uppercase()
                                Text(
                                    (if (ext.isNotBlank()) "$ext · " else "") +
                                        tcFormatSize(entry.sizeBytes) +
                                        if (entry.encrypted) " · encrypted" else "",
                                    color = TcMutedNow, fontSize = 13.5.sp
                                )
                            }
                            Icon(
                                Icons.Default.Lock, null, tint = TcMutedNow,
                                modifier = Modifier.size(19.dp)
                            )
                            Box {
                                var rowMenuOpen by remember { mutableStateOf(false) }
                                IconButton(onClick = { rowMenuOpen = true }) {
                                    Icon(Icons.Default.MoreVert, "Vault file options", tint = TcMutedNow)
                                }
                                DropdownMenu(
                                    expanded = rowMenuOpen,
                                    onDismissRequest = { rowMenuOpen = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Open preview") },
                                        onClick = { rowMenuOpen = false; openEntry(entry) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Remove from vault") },
                                        onClick = {
                                            rowMenuOpen = false
                                            pendingDelete = entry
                                        }
                                    )
                                }
                            }
                        }
                    }
                    }
                }
                item {
                    Row(Modifier.padding(top = 14.dp)) {
                        Icon(Icons.Default.Shield, null, tint = TcMutedNow, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "Vault files are encrypted on this phone before they reach Telegram. Only your PIN opens them.",
                            color = TcMutedNow, fontSize = 15.5.sp, lineHeight = 22.5.sp
                        )
                    }
                }
            }
        }
    }
    pendingDelete?.let { entry ->
        TcAlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Remove from vault?") },
            text = { Text("\"${entry.displayName}\" will be deleted from the vault on this device.") },
            confirmButton = {
                TextButton(onClick = {
                    if (entry.file.delete()) entries = entries - entry
                    pendingDelete = null
                }) { Text("Remove", color = Color(0xFFB3261E)) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } }
        )
    }
}

/**
 * Vault settings screen, as in the HTML vaultsettings screen: back,
 * Private Vault title with "PIN, recovery key and auto-lock", one
 * card with Open vault / Change PIN / Recovery key / Auto-lock /
 * Opening animation rows, and the recovery footer.
 *
 * Change PIN is real: the current PIN unwraps the vault key and the
 * same key is re-wrapped under the new PIN (files untouched).
 * Auto-lock is real: the chosen minutes are stored and enforced
 * while the vault is open. Recovery key wraps the same VMK under a random key shown once;
 * forgot-PIN on the PIN pad resets the PIN with it.
 *
 * MainActivity integration: add a "VaultSettings" route; back goes
 * to Settings (HTML behaviour even when entered from the vault),
 * onOpenVault opens the vault intro/PIN flow, and the vault sliders
 * button (onOpenVaultSettings) routes here.
 */
@Composable
fun VaultSettingsScreen(
    onBack: () -> Unit,
    onOpenVault: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showChangePin by remember { mutableStateOf(false) }
    var showRecovery by remember { mutableStateOf(false) }
    var showAutoLock by remember { mutableStateOf(false) }
    var autoLockMinutes by remember {
        mutableIntStateOf(vaultPrefs(context).getInt("auto_lock_minutes", 1))
    }
    val autoLockLabel = when (autoLockMinutes) {
        0 -> "Never"
        1 -> "After 1 minute"
        else -> "After $autoLockMinutes minutes"
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp).padding(bottom = tcScreenBottomPadding())
    ) {
        Row(
            Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BlackCircleButton(Icons.Default.ArrowBack, "Back", onBack)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                HandHeading("Private Vault", size = 27)
                Text(
                    "PIN, recovery key and auto-lock",
                    color = TcMutedNow, fontSize = 13.5.sp
                )
            }
        }
        WhiteCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 17.dp, vertical = 6.dp)) {
                VaultSettingsRow(
                    Icons.Default.Lock, "Open vault",
                    "Enter your PIN to see vault files", onOpenVault
                )
                HorizontalDivider(color = TcDividerNow)
                VaultSettingsRow(
                    Icons.Default.Tune, "Change PIN",
                    "4-digit vault PIN", { showChangePin = true }
                )
                HorizontalDivider(color = TcDividerNow)
                VaultSettingsRow(
                    Icons.Default.Key, "Recovery key",
                    "Use it if you forget your PIN", { showRecovery = true }
                )
                HorizontalDivider(color = TcDividerNow)
                VaultSettingsRow(
                    Icons.Default.DarkMode, "Auto-lock",
                    autoLockLabel, { showAutoLock = true }
                )
                HorizontalDivider(color = TcDividerNow)
                VaultSettingsRow(
                    Icons.Default.AutoAwesome, "Opening animation",
                    "Replay the first-open vault intro",
                    {
                        vaultPrefs(context).edit()
                            .putBoolean("intro_seen", false).apply()
                        onOpenVault()
                    }
                )
            }
        }
        Text(
            "If both the PIN and recovery key are lost, vault files " +
                "cannot be recovered, not even by TeleCloud.",
            color = TcMutedNow, fontSize = 15.5.sp, lineHeight = 22.5.sp,
            modifier = Modifier.padding(start = 2.dp, end = 2.dp, top = 16.dp)
        )
    }

    if (showRecovery) {
        var recoveryPin by remember { mutableStateOf("") }
        var generatedKey by remember { mutableStateOf<String?>(null) }
        var recoveryError by remember { mutableStateOf("") }
        var generating by remember { mutableStateOf(false) }
        val hasRecovery = remember { vaultPrefs(context).contains("recovery_wrapped_vmk") }
        TcAlertDialog(
            onDismissRequest = { if (!generating) showRecovery = false },
            title = { Text("Recovery key") },
            text = { Column {
                if (generatedKey != null) {
                    Text("Save this key somewhere safe. It is shown only once and can reset your PIN.", color = TcMutedNow, fontSize = 14.sp)
                    Spacer(Modifier.height(12.dp))
                    Text(generatedKey!!, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Spacer(Modifier.height(10.dp))
                    TextButton(onClick = { copyText(context, "TeleCloud recovery key", generatedKey!!); TcToaster.show("Recovery key copied") }) { Text("Copy key") }
                } else {
                    Text(if (hasRecovery) "A recovery key is set up. Enter your PIN to create a new one; the old key will stop working." else "Enter your PIN to create a recovery key. Use it if you forget your PIN.", color = TcMutedNow, fontSize = 14.sp)
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(value = recoveryPin, onValueChange = { recoveryPin = it.filter { c -> c.isDigit() }.take(8) }, label = { Text("Vault PIN") }, singleLine = true,
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth())
                    if (recoveryError.isNotBlank()) { Spacer(Modifier.height(10.dp)); Text(recoveryError, color = Color(0xFFB3261E), fontSize = 13.sp) }
                }
            } },
            confirmButton = {
                if (generatedKey != null) TextButton(onClick = { showRecovery = false }) { Text("Done") }
                else TextButton(enabled = !generating && recoveryPin.isNotBlank(), onClick = {
                    generating = true; recoveryError = ""
                    scope.launch {
                        val key = withContext(Dispatchers.Default) { createRecoveryKey(context, recoveryPin) }
                        generating = false
                        if (key != null) generatedKey = key else recoveryError = "PIN is wrong, or the vault is not set up yet."
                    }
                }) { Text(if (generating) "Creating" else if (hasRecovery) "Create new key" else "Create key") }
            },
            dismissButton = { TextButton(onClick = { showRecovery = false }, enabled = !generating) { Text("Cancel") } }
        )
    }

    if (showAutoLock) {
        TcAlertDialog(
            onDismissRequest = { showAutoLock = false },
            title = { Text("Auto-lock") },
            text = {
                Column {
                    listOf(1, 5, 15, 0).forEach { minutes ->
                        Row(
                            Modifier.fillMaxWidth()
                                .pressScaleClick(onClick = {
                                    autoLockMinutes = minutes
                                    vaultPrefs(context).edit()
                                        .putInt("auto_lock_minutes", minutes)
                                        .apply()
                                    showAutoLock = false
                                })
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = autoLockMinutes == minutes,
                                onClick = null
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                when (minutes) {
                                    0 -> "Never"
                                    1 -> "After 1 minute"
                                    else -> "After $minutes minutes"
                                },
                                fontSize = 16.sp
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showAutoLock = false }) { Text("Cancel") }
            }
        )
    }

    if (showChangePin) {
        var currentPin by remember { mutableStateOf("") }
        var newPin by remember { mutableStateOf("") }
        var confirmPin by remember { mutableStateOf("") }
        var changeError by remember { mutableStateOf("") }
        var changing by remember { mutableStateOf(false) }
        TcAlertDialog(
            onDismissRequest = { if (!changing) showChangePin = false },
            title = { Text("Change PIN") },
            text = {
                Column {
                    Text(
                        "Enter your current PIN, then choose a new 4-digit PIN.",
                        color = TcMutedNow, fontSize = 14.sp
                    )
                    Spacer(Modifier.height(14.dp))
                    OutlinedTextField(
                        value = currentPin,
                        onValueChange = { currentPin = it.filter { c -> c.isDigit() }.take(8) },
                        label = { Text("Current PIN") },
                        singleLine = true,
                        visualTransformation =
                            androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { newPin = it.filter { c -> c.isDigit() }.take(4) },
                        label = { Text("New PIN") },
                        singleLine = true,
                        visualTransformation =
                            androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { confirmPin = it.filter { c -> c.isDigit() }.take(4) },
                        label = { Text("Confirm new PIN") },
                        singleLine = true,
                        visualTransformation =
                            androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (changeError.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Text(changeError, color = Color(0xFFB3261E), fontSize = 13.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !changing && currentPin.isNotBlank() &&
                        newPin.length == 4 && confirmPin.length == 4,
                    onClick = {
                        if (newPin != confirmPin) {
                            changeError = "New PINs do not match."
                            return@TextButton
                        }
                        changing = true
                        changeError = ""
                        scope.launch {
                            val changed = withContext(Dispatchers.Default) {
                                changeVaultPin(context, currentPin, newPin)
                            }
                            changing = false
                            if (changed) {
                                showChangePin = false
                                TcToaster.show("Vault PIN changed")
                            } else {
                                changeError =
                                    "Current PIN is wrong, or the vault is not set up yet."
                            }
                        }
                    }
                ) { Text(if (changing) "Changing" else "Change PIN") }
            },
            dismissButton = {
                TextButton(
                    onClick = { showChangePin = false }, enabled = !changing
                ) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun VaultSettingsRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().pressScaleClick(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(42.dp).clip(CircleShape).background(TcPaleNow)
                .border(
                    1.dp,
                    if (LocalTcDarkTheme.current) {
                        Color.White.copy(alpha = 0.16f)
                    } else Color(0xFF12171B).copy(alpha = 0.13f),
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = TcInkNow, modifier = Modifier.size(21.dp))
        }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 16.5.sp)
            Text(subtitle, color = TcMutedNow, fontSize = 13.5.sp)
        }
        Icon(Icons.Default.ChevronRight, null, tint = TcMutedNow)
    }
}

/**
 * Changes the vault PIN: verifies the current PIN by unwrapping the
 * vault key, then re-wraps the same key under the new PIN with a
 * fresh salt. Vault files are untouched. A legacy hash-only vault is
 * upgraded to a wrapped key first. Call off the main thread.
 */
private fun changeVaultPin(context: Context, currentPin: String, newPin: String): Boolean {
    val prefs = vaultPrefs(context)
    val vaultKey = tryUnlockVault(context, currentPin) ?: return false
    try {
        val salt = VaultCrypto.newSalt()
        val newPinChars = newPin.toCharArray()
        try {
            val wrapped = VaultCrypto.wrapVaultKey(vaultKey, newPinChars, salt)
            return prefs.edit()
                .putString("kdf_salt", VaultCrypto.encodeBase64(salt))
                .putInt("kdf_iterations", VaultCrypto.PBKDF2_ITERATIONS)
                .putString("wrapped_vmk", VaultCrypto.encodeBase64(wrapped))
                .putInt("pin_length", newPin.length)
                .commit()
        } finally {
            newPinChars.fill('\u0000')
        }
    } catch (_: Exception) {
        return false
    } finally {
        VaultCrypto.wipe(vaultKey)
    }
}

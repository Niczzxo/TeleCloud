package app.telecloud.cloud

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/** App-wide appearance / behaviour settings, persisted on device. */
class AppSettings(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("telecloud_app_settings", Context.MODE_PRIVATE)

    // Finish: Paper or Silver Glass. Silver Glass is the UI file default.
    var themeName: String
        get() = prefs.getString("theme", "Silver Glass") ?: "Silver Glass"
        set(value) = prefs.edit().putString("theme", value).apply()
    // Mode: Light, Dark or System default (Theme sheet in Settings).
    var themeMode: String
        get() = prefs.getString("theme_mode", "Light") ?: "Light"
        set(value) = prefs.edit().putString("theme_mode", value).apply()
    var dynamicColours: Boolean
        get() = prefs.getBoolean("dynamic_colours", false)
        set(value) = prefs.edit().putBoolean("dynamic_colours", value).apply()
    var animations: Boolean
        get() = prefs.getBoolean("animations", true)
        set(value) = prefs.edit().putBoolean("animations", value).apply()
    var appLock: Boolean
        get() = prefs.getBoolean("app_lock", false)
        set(value) = prefs.edit().putBoolean("app_lock", value).apply()
    var faceDetection: Boolean
        get() = prefs.getBoolean("face_detection", true)
        set(value) = prefs.edit().putBoolean("face_detection", value).apply()
    var originalQuality: Boolean
        get() = prefs.getBoolean("original_quality", true)
        set(value) = prefs.edit().putBoolean("original_quality", value).apply()
    var responsibilityShown: Boolean
        get() = prefs.getBoolean("responsibility_shown", false)
        set(value) = prefs.edit().putBoolean("responsibility_shown", value).apply()

    /** App lock PIN: PBKDF2 record (PinSecurity), legacy migrates. */
    fun setAppLockPin(pin: String?) {
        if (pin == null) prefs.edit().remove("app_lock_pin_hash").apply()
        else prefs.edit().putString("app_lock_pin_hash", PinSecurity.newRecord(pin)).apply()
    }
    fun checkAppLockPin(pin: String): Boolean {
        val stored = prefs.getString("app_lock_pin_hash", null) ?: return false
        val ok = PinSecurity.verify(pin, stored)
        if (ok && PinSecurity.isLegacy(stored)) setAppLockPin(pin)
        return ok
    }

    fun backgroundBrush(dark: Boolean = false): Brush = if (dark) {
        TcDarkGradient
    } else if (themeName == "Silver Glass") {
        Brush.verticalGradient(
            listOf(Color(0xFFF7F9FC), Color(0xFFE1E6EA), Color(0xFFA9B5C1))
        )
    } else {
        TcGradient
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    telegramConnected: Boolean,
    accountName: String,
    onBack: () -> Unit,
    onConnectTelegram: () -> Unit,
    onSignOut: () -> Unit,
    onOpenVault: () -> Unit,
    onChooseSyncFolder: () -> Unit,
    onAppearanceChanged: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val palette = tcCurrentPalette()
    val settings = remember { AppSettings(context) }
    val toolPrefs = remember { context.getSharedPreferences("telecloud_tool_settings", Context.MODE_PRIVATE) }
    val appVersion = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        } catch (_: Exception) { null } ?: "0.4.3"
    }

    var themeName by remember { mutableStateOf(settings.themeName) }
    var themeMode by remember { mutableStateOf(settings.themeMode) }
    var dynamicColours by remember { mutableStateOf(settings.dynamicColours) }
    var animations by remember { mutableStateOf(settings.animations) }
    var appLock by remember { mutableStateOf(settings.appLock) }
    var showHidden by remember { mutableStateOf(toolPrefs.getBoolean("show_hidden_browser", false)) }
    var showExtensions by remember { mutableStateOf(toolPrefs.getBoolean("show_extensions", true)) }
    var useRecycleBin by remember { mutableStateOf(toolPrefs.getBoolean("use_recycle_bin", true)) }
    var confirmDeleting by remember { mutableStateOf(toolPrefs.getBoolean("confirm_before_deleting", true)) }
    var wifiOnly by remember { mutableStateOf(toolPrefs.getBoolean("upload_wifi_only", true)) }
    var originalQuality by remember { mutableStateOf(settings.originalQuality) }
    var responsibilityOpen by remember { mutableStateOf(false) }
    var themeSheetOpen by remember { mutableStateOf(false) }
    var infoPage by remember { mutableStateOf<String?>(null) }
    var cacheSize by remember { mutableLongStateOf(-1L) }
    // App lock PIN flow: null, "set", "confirm" or "off".
    var appLockSheetOpen by remember { mutableStateOf(false) }
    val autoSyncStore = remember { AutoSyncStore(context) }
    var imageAutoSync by remember { mutableStateOf(autoSyncStore.enabled) }
    var backupMode by remember { mutableStateOf(autoSyncStore.mode) }
    // Exact one-line backup status (pending reason), refreshed so a
    // flood pause / Wi-Fi wait is visible here, not only in the card.
    var backupStatusLine by remember {
        mutableStateOf(autoSyncWaitingReason(context, telegramConnected))
    }
    LaunchedEffect(telegramConnected) {
        while (true) {
            backupStatusLine =
                autoSyncWaitingReason(context, telegramConnected)
            imageAutoSync = autoSyncStore.enabled
            backupMode = autoSyncStore.mode
            delay(5000)
        }
    }
    var pinStep by remember { mutableStateOf<String?>(null) }
    var pinEntry by remember { mutableStateOf("") }
    var firstPin by remember { mutableStateOf("") }

    fun toast(message: String) =
        TcToaster.show(message)

    LaunchedEffect(Unit) {
        cacheSize = withContext(Dispatchers.IO) { directorySize(context.cacheDir) }
    }

    // Info screens (Privacy, About, Support, File links) sit one level
    // above Settings; back returns here, not Home.
    BackHandler(enabled = infoPage != null) { infoPage = null }
    if (infoPage != null) {
        SettingsInfoPage(
            page = infoPage!!,
            appVersion = appVersion,
            telegramConnected = telegramConnected,
            onBack = { infoPage = null },
            onConnectTelegram = onConnectTelegram
        )
        return
    }

    // Bottom padding stays 184, not the UI file settings 116
    // (HTML 1774): the nav overlay is 12 + 64 = 76 tall and the
    // miniplayer adds 10 + 63 above it (149 total), so at 116 the
    // last row would sit under the miniplayer with no scroll room
    // to clear it. 184 leaves ~35 clear above the miniplayer.
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp).padding(bottom = tcScreenBottomPadding())
    ) {
        // Back alone on its row, title 42 below it (UI file settings).
        Box(Modifier.padding(top = 18.dp)) {
            BlackCircleButton(Icons.Default.ArrowBack, "Back", onBack, size = 46)
        }
        Text(
            "Settings",
            fontWeight = FontWeight.ExtraBold, fontSize = 34.sp,
            lineHeight = 36.sp, letterSpacing = (-0.68).sp, color = palette.ink,
            modifier = Modifier.padding(start = 2.dp, top = 17.dp, bottom = 19.dp)
        )

        // Responsibility banner: outlined glass card, tap opens dialog.
        Box(
            Modifier.fillMaxWidth()
                .border(
                    1.5.dp,
                    if (palette.dark) Color.White.copy(alpha = 0.28f)
                    else Color(0xFF5A697A).copy(alpha = 0.55f),
                    RoundedCornerShape(23.dp)
                )
                .tcPressableGlass(
                    RoundedCornerShape(23.dp),
                    { responsibilityOpen = true },
                    fillColors = if (palette.dark) listOf(
                        Color(0xFF604214).copy(alpha = 0.88f),
                        Color(0xFF3A2810).copy(alpha = 0.92f)
                    ) else listOf(
                        Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.34f)
                    ),
                    pressedScale = 0.982f
                )
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(46.dp).clip(RoundedCornerShape(15.dp))
                        .background(Color(0xFFFBE8CD)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Shield, null,
                        tint = if (palette.dark) Color(0xFFE07F13)
                        else Color(0xFFB45F06),
                        modifier = Modifier.size(27.dp)
                    )
                }
                Spacer(Modifier.width(13.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "Your Telegram account, your responsibility",
                        fontSize = 17.sp, lineHeight = 20.sp, color = palette.ink
                    )
                    Text(
                        "4 things to know · 1 min read",
                        fontSize = 14.sp,
                        color = if (palette.dark) Color(0xFFE8D9BD) else palette.muted
                    )
                }
                Icon(
                    Icons.Default.KeyboardArrowDown, null,
                    tint = if (palette.dark) palette.faint else Color(0xFF2C3642),
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        SettingsLabel("Appearance")
        SettingsGlassRow(
            icon = Icons.Default.DarkMode, title = "Theme", subtitle = themeMode,
            onClick = { themeSheetOpen = true }
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(13.dp),
            modifier = Modifier.padding(bottom = 12.dp)
        ) {
            ThemePreviewCard(
                name = "Paper", subtitle = "TeleCloud default",
                selected = themeName == "Paper",
                preview = listOf(Color(0xFFF4F1EA), Color(0xFFE9E4D8)),
                bar = Color(0xFF171D24), tile = Color.White,
                modifier = Modifier.weight(1f)
            ) {
                themeName = "Paper"; settings.themeName = "Paper"; onAppearanceChanged()
            }
            ThemePreviewCard(
                name = "Silver Glass", subtitle = "Frosted glass finish",
                selected = themeName == "Silver Glass",
                preview = listOf(Color(0xFFDFE8F1), Color(0xFF9DB2C6), Color(0xFF7E97AE)),
                bar = Color(0xFF14202D).copy(alpha = 0.82f),
                tile = Color.White.copy(alpha = 0.52f),
                modifier = Modifier.weight(1f)
            ) {
                themeName = "Silver Glass"; settings.themeName = "Silver Glass"; onAppearanceChanged()
            }
        }
        SettingsToggleRow(
            Icons.Default.Palette, "Dynamic colours",
            "Use colours from your wallpaper (Android 12+)",
            dynamicColours
        ) {
            dynamicColours = it; settings.dynamicColours = it; onAppearanceChanged()
            toast(if (it) "Dynamic colours on, wallpaper palette applied" else "Dynamic colours off")
        }
        SettingsToggleRow(
            Icons.Default.AutoAwesome, "Animations",
            "Motion and transitions",
            animations
        ) {
            animations = it; settings.animations = it; onAppearanceChanged()
            toast(if (it) "Animations on" else "Animations off, motion stopped")
        }

        SettingsLabel("File management")
        SettingsToggleRow(
            Icons.Default.Visibility, "Show hidden files",
            "Files and folders starting with a dot", showHidden
        ) {
            showHidden = it
            toolPrefs.edit().putBoolean("show_hidden_browser", it).apply()
            toast(if (it) "Hidden files now show in Files" else "Hidden files hidden in Files")
        }
        SettingsToggleRow(
            Icons.Default.SortByAlpha, "Show file extensions",
            "Display .pdf, .jpg and so on", showExtensions
        ) {
            showExtensions = it
            toolPrefs.edit().putBoolean("show_extensions", it).apply()
            toast(if (it) "File extensions shown" else "File extensions hidden")
        }
        SettingsToggleRow(
            Icons.Default.Shield, "Use recycle bin",
            "Deleted files are kept for 30 days", useRecycleBin
        ) {
            useRecycleBin = it
            toolPrefs.edit().putBoolean("use_recycle_bin", it).apply()
            toast(
                if (it) "Deleted files go to the recycle bin"
                else "Recycle bin off, deletes are permanent"
            )
        }
        SettingsToggleRow(
            Icons.Default.Shield, "Confirm before deleting",
            "Ask before removing files", confirmDeleting
        ) {
            confirmDeleting = it
            toolPrefs.edit().putBoolean("confirm_before_deleting", it).apply()
            toast(if (it) "TeleCloud will ask before deleting" else "Delete confirmation off")
        }

        SettingsLabel("Security")
        SettingsToggleRow(
            Icons.Default.Lock, "App lock",
            "Ask for fingerprint, face or screen lock to open TeleCloud",
            appLock
        ) { turningOn ->
            if (turningOn) {
                pinEntry = ""; firstPin = ""; pinStep = "set"
            } else {
                // Turning app lock off asks for the PIN first (UI file).
                pinEntry = ""; firstPin = ""; pinStep = "off"
            }
        }
        SettingsGlassRow(
            icon = Icons.Default.Shield, title = "Private Vault",
            subtitle = "End-to-end encrypted files · enter PIN to open",
            onClick = onOpenVault
        )

        SettingsLabel("Sharing")
        SettingsGlassRow(
            icon = Icons.Default.Link, title = "File links",
            subtitle = if (telegramConnected) "Links you created: copy, see downloads, or turn them off"
            else "Connect Telegram to create file links",
            onClick = { infoPage = "filelinks" }
        )

        SettingsLabel("Transfers")
        SettingsToggleRow(
            Icons.Default.CloudUpload, "Upload on Wi-Fi only",
            "Avoid using mobile data for uploads", wifiOnly
        ) {
            wifiOnly = it
            toolPrefs.edit().putBoolean("upload_wifi_only", it).apply()
            toast(if (it) "Uploads on Wi-Fi only" else "Uploads allowed on mobile data")
        }
        SettingsToggleRow(
            Icons.Default.Image, "Original quality",
            "Upload photos & videos with no compression",
            originalQuality
        ) {
            originalQuality = it; settings.originalQuality = it
            toast(if (it) "Original quality on, no compression" else "Original quality off, uploads compressed")
        }

        SettingsLabel("Folder sync")
        SettingsGlassRow(
            icon = Icons.Default.Lock, title = "Assign a folder to sync",
            subtitle = if (telegramConnected) "Keep a device folder backed up automatically."
            else "Connect Telegram to back up a folder automatically.",
            onClick = onChooseSyncFolder
        )
        SettingsToggleRow(
            Icons.Default.Image, "Image auto-sync",
            backupStatusLine
                ?: "All photos and videos back up to All Backup",
            imageAutoSync
        ) { on ->
            imageAutoSync = on
            // One shared toggle path: ON clears any legacy pause and
            // immediately enqueues a forced catch-up (the old code
            // enqueued unforced and only when connected, so Wi-Fi-only
            // or a stale pause silently ate the toggle-on run).
            setAutoBackupEnabled(context, on)
            backupStatusLine =
                autoSyncWaitingReason(context, telegramConnected)
            toast(
                if (on) "Backup on. Checking pending photos and videos."
                else "Backup off. Pending files are kept."
            )
        }
        // Backup using: exactly the three backup options, same chips
        // as the Home auto-backup card, in a Settings glass row.
        Box(
            Modifier.fillMaxWidth().padding(bottom = 10.dp)
                .tcGlassSurface(RoundedCornerShape(23.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Column {
                Text(
                    "Backup using", fontSize = 14.sp,
                    fontWeight = FontWeight.Medium, color = palette.ink
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BackupMode.entries.forEach { option ->
                        val selected = backupMode == option
                        Box(
                            Modifier.weight(1f).height(52.dp).clip(CircleShape)
                                .background(
                                    if (selected) TcSelectedNow else TcSegmentTrackNow
                                )
                                .pressScaleClick(pressedScale = 0.97f, onClick = {
                                    if (backupMode != option) {
                                        backupMode = option
                                        autoSyncStore.mode = option
                                        AutoSyncScheduler.schedule(context)
                                        if (imageAutoSync && telegramConnected) {
                                            AutoSyncScheduler.syncNow(
                                                context, force = false
                                            )
                                        }
                                        toast("Backup option: ${option.label}")
                                    }
                                })
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                option.label,
                                color = if (selected) TcSelectedFgNow else palette.ink,
                                fontSize = 12.sp, lineHeight = 15.sp,
                                fontWeight = if (selected) {
                                    FontWeight.SemiBold
                                } else FontWeight.Medium,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }

        SettingsLabel("TeleCloud storage in Telegram")
        // Extra section (not in the UI file): function unchanged,
        // presented as a UI file .setrow glass row (radius 23,
        // padding 12 by 16, 10 below, 42dp icon tile radius 14,
        // title 17.5 / subtitle 14) so it sits with the other
        // Settings rows instead of as a foreign card. The setup
        // card itself lives in CloudScreens.kt; only its frame
        // here is restyled. Baki for that sector: the card's own
        // WhiteCard + 88dp bottom padding (CloudScreens.kt) should
        // drop so this reads as one row, not a card in a card.
        Box(
            Modifier.fillMaxWidth().padding(bottom = 10.dp)
                .tcGlassSurface(RoundedCornerShape(23.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(42.dp).clip(RoundedCornerShape(14.dp))
                            .background(
                                if (palette.dark) Color.White.copy(alpha = 0.12f)
                                else Color.White.copy(alpha = 0.55f)
                            )
                            .border(
                                1.dp,
                                if (palette.dark) Color.White.copy(alpha = 0.16f)
                                else Color.White.copy(alpha = 0.75f),
                                RoundedCornerShape(14.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Send, null, tint = palette.ink,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "TeleCloud storage in Telegram",
                            fontSize = 17.5.sp, lineHeight = 21.sp,
                            fontWeight = FontWeight.Bold, color = palette.ink
                        )
                        Text(
                            "Groups, topics and the TeleCloud tab",
                            fontSize = 14.sp, lineHeight = 18.sp,
                            color = palette.muted
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                TeleCloudStorageSetupCard(
                    telegramConnected = telegramConnected,
                    onConnectTelegram = onConnectTelegram
                )
            }
        }

        SettingsLabel("Storage")
        SettingsGlassRow(
            icon = Icons.Default.Description, title = "Clear download cache",
            subtitle = when {
                cacheSize < 0 -> "Measuring…"
                cacheSize == 0L -> "No downloaded cloud files on this phone yet."
                else -> "Using ${tcFormatSize(cacheSize)} · Opened cloud files kept on this phone. Your files stay safe in Telegram."
            },
            onClick = {
                if (cacheSize == 0L) {
                    toast("Download cache is already empty")
                    return@SettingsGlassRow
                }
                scope.launch {
                    val freed = withContext(Dispatchers.IO) {
                        val before = directorySize(context.cacheDir)
                        context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
                        before
                    }
                    cacheSize = 0L
                    toast("Cleared ${tcFormatSize(freed)} of download cache")
                }
            }
        )

        SettingsLabel("Advanced")
        SettingsGlassRow(
            icon = Icons.Default.Refresh, title = "Rebuild file index",
            subtitle = "Rescan your device to refresh search results",
            onClick = {
                context.getSharedPreferences("telecloud_people", Context.MODE_PRIVATE)
                    .edit().clear().apply()
                TcToaster.show("File index will rebuild next time you open Gallery, People or Search.")
            }
        )
        SettingsGlassRow(
            icon = Icons.Default.Shield, title = "Privacy policy",
            subtitle = "How TeleCloud handles your data",
            onClick = { infoPage = "privacy" }
        )
        SettingsGlassRow(
            icon = Icons.Default.Info, title = "Contact support",
            subtitle = "Message the developer · replies appear in the app",
            onClick = { infoPage = "support" }
        )
        SettingsGlassRow(
            icon = null, title = "About TeleCloud",
            subtitle = "Version $appVersion",
            onClick = { infoPage = "about" },
            tileContent = { TeleCloudLogo(Modifier.size(42.dp)) }
        )
        Spacer(Modifier.height(10.dp))
        if (telegramConnected) {
            Box(
                Modifier.fillMaxWidth().heightIn(min = 52.dp)
                    .border(1.5.dp, TcRed.copy(alpha = 0.42f), CircleShape)
                    .tcPressableGlass(
                        CircleShape, onSignOut,
                        fillColors = if (palette.dark) listOf(
                            Color.White.copy(alpha = 0.08f),
                            Color.White.copy(alpha = 0.08f)
                        ) else listOf(
                            Color.White.copy(alpha = 0.86f),
                            Color.White.copy(alpha = 0.66f)
                        ),
                        borderColor = TcRed, pressedScale = 0.97f
                    )
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "Sign out of Telegram",
                    color = if (palette.dark) Color(0xFFFFA3A3) else TcRed,
                    fontSize = 18.sp, fontWeight = FontWeight.Bold
                )
            }
        } else {
            TcActionPill(
                text = "Connect Telegram",
                onClick = onConnectTelegram,
                badgeIcon = Icons.Default.Send,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (responsibilityOpen) {
        // UI file respDialog: pale amber icon 58, title 21, green
        // check bullets, black pill 18 below; copy unchanged.
        TcDialog(onDismissRequest = { responsibilityOpen = false }) {
            Box(
                Modifier.size(58.dp).clip(RoundedCornerShape(17.dp))
                    .background(Color(0xFFFDF3E3)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Shield, null,
                    tint = Color(0xFFA86A08), modifier = Modifier.size(30.dp)
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                "Your Telegram account, your responsibility",
                fontSize = 21.sp, lineHeight = 26.sp,
                fontWeight = FontWeight.ExtraBold, color = palette.ink,
                modifier = Modifier.padding(bottom = 12.dp)
            )
            ResponsibilityBullets()
            Spacer(Modifier.height(18.dp))
            TcBlackPill(
                text = "I understand",
                onClick = {
                    responsibilityOpen = false
                    settings.responsibilityShown = true
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (themeSheetOpen) {
        TcBottomSheetDialog(
            onDismiss = { themeSheetOpen = false }
        ) {
            Text(
                "Theme", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold,
                color = palette.ink
            )
            Text(
                "Paper / Silver Glass is the finish; this is light or dark",
                fontSize = 15.5.sp, lineHeight = 22.sp, color = palette.muted,
                modifier = Modifier.padding(bottom = 14.dp)
            )
            listOf(
                "Light" to null,
                "Dark" to null,
                "System default" to "Follows your phone (demo: light)"
            ).forEach { (mode, sub) ->
                SettingsGlassRow(
                    icon = when (mode) {
                        "Light" -> Icons.Default.AutoAwesome
                        "Dark" -> Icons.Default.DarkMode
                        else -> Icons.Default.PhoneAndroid
                    },
                    title = mode,
                    subtitle = sub ?: "",
                    onClick = {
                        themeMode = mode; settings.themeMode = mode
                        themeSheetOpen = false
                        onAppearanceChanged()
                        toast("Theme: $mode")
                    },
                    trailing = {
                        if (themeMode == mode) {
                            Box(
                                Modifier.size(30.dp).clip(CircleShape)
                                    .background(TcSelectedNow),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Check, null,
                                    tint = TcSelectedFgNow,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                )
            }
        }
    }

    if (pinStep != null) {
        val confirming = pinStep == "confirm"
        fun submitPin() {
            val pinGuard = PinAttemptStore(context, "app_lock")
            if ((pinStep == "locknow" || pinStep == "off") && pinGuard.lockedRemainingMs() > 0) {
                toast("Too many wrong PINs. " + PinLockout.label(pinGuard.lockedRemainingMs()))
                pinEntry = ""; return
            }
            when {
                pinStep == "locknow" -> {
                    if (settings.checkAppLockPin(pinEntry)) {
                        pinGuard.recordSuccess()
                        pinStep = null; pinEntry = ""; firstPin = ""
                        toast("Unlocked")
                    } else {
                        pinGuard.recordFailure()
                        toast("Wrong PIN, try again")
                        pinEntry = ""
                    }
                }
                pinStep == "off" -> {
                    if (settings.checkAppLockPin(pinEntry)) {
                        pinGuard.recordSuccess()
                        appLock = false; settings.appLock = false
                        settings.setAppLockPin(null)
                        pinStep = null; pinEntry = ""; firstPin = ""
                        toast("App lock off")
                    } else {
                        pinGuard.recordFailure()
                        toast("Wrong PIN, try again")
                        pinEntry = ""
                    }
                }
                pinEntry.length < 4 -> toast("PIN must be at least 4 digits")
                !confirming -> {
                    firstPin = pinEntry; pinEntry = ""; pinStep = "confirm"
                }
                pinEntry != firstPin -> {
                    toast("PINs do not match, try again")
                    pinEntry = ""; firstPin = ""; pinStep = "set"
                }
                else -> {
                    settings.setAppLockPin(pinEntry)
                    appLock = true; settings.appLock = true
                    pinStep = null; pinEntry = ""; firstPin = ""
                    appLockSheetOpen = true
                }
            }
        }
        // UI file pinwrap: lock tile 56 radius 19, title 21,
        // dlg-sub, pindots, pinpad 60dp keys gap 12, Cancel below.
        // Existing PINs may be 4-8 digits, so the dots grow past
        // the UI file's 4 and an explicit confirm pill stays;
        // the pad itself is the HTML one (TcPinPad/TcPinDots).
        TcDialog(
            onDismissRequest = { pinStep = null; pinEntry = ""; firstPin = "" },
            opaquePinSurface = true
        ) {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    Modifier.size(56.dp).clip(RoundedCornerShape(19.dp))
                        .background(Brush.linearGradient(palette.darkGlass)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Lock, null, tint = Color.White,
                        modifier = Modifier.size(27.dp)
                    )
                }
                Spacer(Modifier.height(11.dp))
                Text(
                    when {
                        pinStep == "locknow" -> "TeleCloud locked"
                        pinStep == "off" -> "Turn off app lock"
                        confirming -> "Confirm your PIN"
                        else -> "Set app lock PIN"
                    },
                    fontSize = 21.sp, lineHeight = 26.sp,
                    fontWeight = FontWeight.ExtraBold, color = palette.ink
                )
                Text(
                    when {
                        pinStep == "locknow" -> "Enter your PIN to unlock"
                        pinStep == "off" -> "Enter your PIN to confirm."
                        confirming -> "Enter the same PIN again to turn app lock on."
                        else -> "Choose a PIN to open TeleCloud. Use at least 4 digits."
                    },
                    fontSize = 15.5.sp, lineHeight = 22.sp,
                    color = palette.muted,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                TcPinDots(
                    filled = pinEntry.length,
                    total = maxOf(4, pinEntry.length),
                    modifier = Modifier.padding(top = 14.dp, bottom = 17.dp)
                )
                TcPinPad(
                    onDigit = { digit ->
                        if (pinEntry.length < 8) pinEntry += digit.toString()
                    },
                    onBackspace = { pinEntry = pinEntry.dropLast(1) }
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(11.dp),
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
                ) {
                    Box(
                        Modifier.weight(1f).height(50.dp)
                            .tcPressableGlass(
                                CircleShape,
                                { pinStep = null; pinEntry = ""; firstPin = "" },
                                small = true,
                                fillColors = listOf(
                                    Color.White.copy(
                                        alpha = if (palette.dark) 0.10f else 0.55f
                                    ),
                                    Color.White.copy(
                                        alpha = if (palette.dark) 0.10f else 0.55f
                                    )
                                ),
                                pressedScale = 0.97f
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "Cancel", color = palette.ink, fontSize = 16.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    TcBlackPill(
                        text = when {
                            pinStep == "locknow" -> "Unlock"
                            pinStep == "off" -> "Turn off"
                            confirming -> "Turn on"
                            else -> "Continue"
                        },
                        onClick = { submitPin() },
                        enabled = pinEntry.length >= 4,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    if (appLockSheetOpen) {
        TcBottomSheetDialog(
            onDismiss = { appLockSheetOpen = false }
        ) {
            Text(
                "App lock is on", fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold, color = palette.ink
            )
            Text(
                "TeleCloud will ask for your PIN when it opens",
                fontSize = 15.5.sp, lineHeight = 22.sp, color = palette.muted,
                modifier = Modifier.padding(bottom = 14.dp)
            )
            SettingsActRow(Icons.Default.Lock, "Lock now", "Try the lock screen") {
                appLockSheetOpen = false
                pinEntry = ""; firstPin = ""; pinStep = "locknow"
            }
            SettingsActRow(Icons.Default.Check, "Done", "") {
                appLockSheetOpen = false
            }
        }
    }
}

/** Full info screen for Privacy, About, Support and File links. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsInfoPage(
    page: String,
    appVersion: String,
    telegramConnected: Boolean,
    onBack: () -> Unit,
    onConnectTelegram: () -> Unit
) {
    val context = LocalContext.current
    val palette = tcCurrentPalette()
    var supportText by remember { mutableStateOf("") }
    var fileLinkSheetOpen by remember { mutableStateOf(false) }
    var selectedShareLink by remember { mutableStateOf<StoredShareLink?>(null) }
    var qrToolsOpen by remember { mutableStateOf(false) }
    // Real alternative while file links need a backend: share the
    // picked file itself through Android, no fake link is created.
    val shareFilePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = context.contentResolver.getType(uri) ?: "*/*"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(send, "Share file"))
            } catch (_: Exception) {
                TcToaster.show("This file cannot be shared.")
            }
        }
    }
    val title = when (page) {
        "privacy" -> "Privacy policy"
        "about" -> "About TeleCloud"
        "support" -> "Contact support"
        else -> "File links"
    }
    val subtitle = when (page) {
        "privacy" -> "How TeleCloud handles your data"
        "about" -> "Version $appVersion"
        "support" -> "Replies appear in the app"
        else -> "Anyone with the link can download"
    }
    // Bottom padding stays 184, not the UI file settings 116
    // (HTML 1774): the nav overlay is 12 + 64 = 76 tall and the
    // miniplayer adds 10 + 63 above it (149 total), so at 116 the
    // last row would sit under the miniplayer with no scroll room
    // to clear it. 184 leaves ~35 clear above the miniplayer.
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp).padding(bottom = tcScreenBottomPadding())
    ) {
        Row(
            Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BlackCircleButton(Icons.Default.ArrowBack, "Back", onBack)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                HandHeading(title, size = 27)
                Text(subtitle, color = palette.muted, fontSize = 17.sp)
            }
        }
        when (page) {
            "privacy" -> Text(
                "Your files stay in your Telegram account. TeleCloud organises " +
                    "them into folders, but does not keep copies on its own servers.\n\n" +
                    "Face grouping happens on this phone. Face data never leaves " +
                    "the device and is not uploaded.\n\n" +
                    "Private Vault files are encrypted on-device before upload. " +
                    "Only your PIN or recovery key can open them.\n\n" +
                    "File links only work while you keep them turned on. Turn one " +
                    "off and downloads stop immediately.",
                fontSize = 16.5.sp, lineHeight = 26.sp,
                    color = if (palette.dark) Color(0xFFDBE7F5) else Color(0xFF333D49)
            )
            "about" -> {
                TeleCloudLogo(Modifier.size(72.dp), cornerRadius = 21.dp)
                Spacer(Modifier.height(16.dp))
                Text(
                    "Version $appVersion", fontSize = 17.sp,
                    fontWeight = FontWeight.Bold, color = palette.ink
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "TeleCloud turns your Telegram account into a cloud drive: " +
                        "folders, search, gallery, music and automatic photo backup, " +
                        "free, with no storage cap from us.",
                    fontSize = 16.5.sp, lineHeight = 26.sp,
                    color = if (palette.dark) Color(0xFFDBE7F5) else Color(0xFF333D49)
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Version: $appVersion\nPlatforms: Android, iOS, Windows, macOS\n" +
                        "Storage: your own Telegram account",
                    fontSize = 16.5.sp, lineHeight = 26.sp,
                    color = if (palette.dark) Color(0xFFDBE7F5) else Color(0xFF333D49)
                )
                Spacer(Modifier.height(8.dp))
                TcBlackPill(
                    text = "Check for updates",
                    onClick = { UpdateUiState.manualCheckRequest++ },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            "support" -> {
                Text(
                    "Message the developer. Include what you tapped and what happened, screenshots help.",
                    fontSize = 16.5.sp, lineHeight = 26.sp,
                    color = if (palette.dark) Color(0xFFDBE7F5) else Color(0xFF333D49)
                )
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = supportText,
                    onValueChange = { supportText = it },
                    placeholder = { Text("How can we help?") },
                    minLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(14.dp))
                TcBlackPill(
                    text = "Send message",
                    onClick = {
                        if (supportText.isBlank()) {
                            TcToaster.show("Write a message first")
                        } else {
                            try {
                                context.startActivity(
                                    Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
                                        putExtra(Intent.EXTRA_SUBJECT, "TeleCloud support")
                                        putExtra(Intent.EXTRA_TEXT, supportText)
                                    }
                                )
                            } catch (_: Exception) {
                                TcToaster.show("No email app found on this device.")
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            else -> {
                // UI file sharelinks: black wide pill, then the link
                // list. No link is listed because none can exist yet:
                // a working anyone-with-the-link download needs a
                // TeleCloud server or bot, which this build does not
                // have. The pill says that honestly and offers real
                // file sharing instead of a fake t.me link.
                Box(
                    Modifier.fillMaxWidth().height(52.dp)
                        .tcPressableGlass(
                            CircleShape,
                            {
                                if (!telegramConnected) {
                                    TcToaster.show("Connect Telegram first")
                                    onConnectTelegram()
                                } else {
                                    fileLinkSheetOpen = true
                                }
                            },
                            darkSurface = true, small = true, pressedScale = 0.97f
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Link, null,
                            tint = palette.selectedFg,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "Create file link", color = palette.selectedFg,
                            fontSize = 16.sp
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                val storedLinks = remember(fileLinkSheetOpen) { ShareLinkStore.list(context) }
                if (storedLinks.isEmpty()) {
                    EmptyState(Icons.Default.Link, "No share links",
                        "Open a cloud file or folder and tap Link + QR.")
                } else {
                    storedLinks.forEach { stored ->
                        SettingsActRow(Icons.Default.QrCode2, stored.title,
                            stored.kind + " · " + ShareLinkLogic.expiryLabel(stored.expiryEpochSeconds)) {
                            selectedShareLink = stored
                        }
                    }
                }
            }
        }
    }

    if (fileLinkSheetOpen) {
        TcBottomSheetDialog(
            onDismiss = { fileLinkSheetOpen = false }
        ) {
            Text(
                "Create file link", fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold, color = palette.ink
            )
            Text(
                "Open a cloud file and tap Link + QR for its Telegram " +
                    "message link, or a folder menu for an invite link " +
                    "with expiry and revoke. Private file links only " +
                    "open for Telegram members of that folder.",
                fontSize = 15.5.sp, lineHeight = 22.sp, color = palette.muted,
                modifier = Modifier.padding(bottom = 14.dp)
            )
            SettingsActRow(
                Icons.Default.QrCode2, "QR tools",
                "WiFi QR, contact QR, read QR from gallery"
            ) {
                fileLinkSheetOpen = false
                qrToolsOpen = true
            }
            SettingsActRow(
                Icons.Default.Share, "Share a file",
                "Send the file with any app"
            ) {
                fileLinkSheetOpen = false
                shareFilePicker.launch(arrayOf("*/*"))
            }
            SettingsActRow(Icons.Default.Check, "Done", "") {
                fileLinkSheetOpen = false
            }
        }
    }
    QrToolsSheet(visible = qrToolsOpen, onDismiss = { qrToolsOpen = false })
    selectedShareLink?.let { stored ->
        ShareLinkSheet(
            visible = true, title = stored.title, link = stored.url,
            loading = false, error = null,
            note = stored.kind + " · " + ShareLinkLogic.expiryLabel(stored.expiryEpochSeconds),
            onRevoke = {
                TelegramShareLinks.revoke(context, stored) { ok, err ->
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        if (ok) { selectedShareLink = null; TcToaster.show("Link revoked") }
                        else TcToaster.show(err ?: "Could not revoke link")
                    }
                }
            },
            onDismiss = { selectedShareLink = null },
            album = ShareLinkStore.list(context)
        )
    }
}

@Composable
fun ResponsibilityBullets() {
    val palette = tcCurrentPalette()
    val bullets = listOf(
        "Keep your Telegram account secure and turn on Two-Step Verification.",
        "Follow Telegram's Terms of Service when storing files.",
        "Stay active: Telegram may delete accounts that are inactive for a long time.",
        "If you lose your Telegram account, files stored only there are lost too."
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        bullets.forEach { bullet ->
            Row {
                Box(
                    Modifier.size(22.dp).clip(CircleShape).background(TcGreen),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Check, null, tint = Color.White,
                        modifier = Modifier.size(12.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    bullet, fontSize = 14.5.sp, lineHeight = 20.sp,
                    color = palette.ink, modifier = Modifier.weight(1f)
                )
            }
        }
    }
}


/** Bottom sheet action row, UI file .actrow geometry. */
@Composable
private fun SettingsActRow(
    icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit
) {
    val palette = tcCurrentPalette()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .pressScaleClick(pressedScale = 0.985f, onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(42.dp).clip(RoundedCornerShape(15.dp))
                .background(
                    if (palette.dark) Color.White.copy(alpha = 0.08f)
                    else Color(0xFFEEF1F5)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = palette.ink, modifier = Modifier.size(21.dp))
        }
        Spacer(Modifier.width(15.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title, fontSize = 17.sp, lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold, color = palette.ink
            )
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle, fontSize = 14.sp, lineHeight = 18.sp,
                    color = palette.muted, modifier = Modifier.padding(top = 1.dp)
                )
            }
        }
    }
    HorizontalDivider(color = palette.ink.copy(alpha = 0.09f))
}

/** Settings section label (.setlabel): 11.5sp, weight 700,
 *  letter spacing .14em, uppercase, margin 25/4/11. Signature
 *  touch: tiny logo-blue dot before the label. */
@Composable
private fun SettingsLabel(text: String) {
    val palette = tcCurrentPalette()
    Row(
        Modifier.padding(start = 4.dp, top = 25.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(5.dp).clip(CircleShape).background(TcBlue))
        Spacer(Modifier.width(7.dp))
        Text(
            text.uppercase(),
            color = if (palette.dark) palette.muted else Color(0xFF75828F),
            fontSize = 11.5.sp, fontWeight = FontWeight.Bold,
            letterSpacing = 1.61.sp
        )
    }
}

/**
 * One setting, its own glass row: radius 23, padding 12 by 16,
 * min height 66, 10 gap below, press scale .985, icon tile 42
 * radius 14, title 17.5, subtitle 14, chevron 18.
 */
@Composable
private fun SettingsGlassRow(
    icon: ImageVector?,
    title: String,
    subtitle: String,
    onClick: (() -> Unit)?,
    tileContent: (@Composable () -> Unit)? = null,
    trailing: @Composable () -> Unit = {
        Icon(
            Icons.Default.ChevronRight, null,
            tint = if (tcCurrentPalette().dark) tcCurrentPalette().faint
            else Color(0xFF2C3642),
            modifier = Modifier.size(18.dp)
        )
    }
) {
    val palette = tcCurrentPalette()
    val shape = RoundedCornerShape(23.dp)
    Box(
        Modifier.fillMaxWidth().padding(bottom = 10.dp)
            .then(
                if (onClick != null) {
                    Modifier.tcPressableGlass(shape, onClick, pressedScale = 0.985f)
                } else {
                    Modifier.tcGlassSurface(shape)
                }
            )
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 66.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (tileContent != null) {
                tileContent()
            } else if (icon != null) {
                Box(
                    Modifier.size(42.dp).clip(RoundedCornerShape(14.dp))
                        .background(
                            if (palette.dark) Color.White.copy(alpha = 0.12f)
                            else Color.White.copy(alpha = 0.55f)
                        )
                        .border(
                            1.dp,
                            if (palette.dark) TcBlue.copy(alpha = 0.35f)
                            else TcBlue.copy(alpha = 0.22f),
                            RoundedCornerShape(14.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, null, tint = palette.ink, modifier = Modifier.size(21.dp))
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title, fontSize = 17.5.sp, lineHeight = 21.sp,
                    fontWeight = FontWeight.Bold, color = palette.ink
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        subtitle, fontSize = 14.sp, lineHeight = 18.sp,
                        color = palette.muted
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            trailing()
        }
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit
) {
    SettingsGlassRow(
        icon = icon, title = title, subtitle = subtitle,
        onClick = { onChange(!checked) },
        trailing = { SettingsSwitch(checked) { onChange(it) } }
    )
}

/** Switch 54 by 32, knob 26, dark glass when on. */
@Composable
private fun SettingsSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    val palette = tcCurrentPalette()
    val animationsEnabled = LocalTcAnimationsEnabled.current
    val knobOffset by animateDpAsState(
        if (checked) 25.dp else 3.dp,
        tween(
            if (animationsEnabled) 300 else 0,
            easing = CubicBezierEasing(0.34f, 1.45f, 0.4f, 1f)
        ),
        label = "settingsSwitchKnob"
    )
    // Toggle squash: knob stretches/squashes while sliding (incl.
    // the photo auto-sync backup toggle), settles with a spring.
    val squash = remember { Animatable(0f) }
    var firstChecked by remember { mutableStateOf(true) }
    LaunchedEffect(checked) {
        if (firstChecked) {
            firstChecked = false
            return@LaunchedEffect
        }
        if (animationsEnabled) {
            squash.snapTo(0f)
            squash.animateTo(1f, tween(130, easing = TcEase))
            squash.animateTo(
                0f, spring(dampingRatio = 0.45f, stiffness = 320f)
            )
        }
    }
    Box(
        Modifier.size(width = 54.dp, height = 32.dp).clip(CircleShape)
            .background(
                if (checked) {
                    Brush.linearGradient(palette.selected)
                } else {
                    Brush.linearGradient(
                        listOf(
                            Color(0xFFA0AFC2).copy(alpha = 0.75f),
                            Color(0xFFA0AFC2).copy(alpha = 0.75f)
                        )
                    )
                }
            )
            .border(
                1.dp,
                if (checked) Color.Transparent else Color.White.copy(alpha = 0.7f),
                CircleShape
            )
            .pressScaleClick(pressedScale = 0.96f) { onChange(!checked) }
    ) {
        Box(
            Modifier.align(Alignment.CenterStart).offset(x = knobOffset)
                .size(26.dp)
                .graphicsLayer {
                    scaleX = 1f + 0.24f * squash.value
                    scaleY = 1f - 0.16f * squash.value
                    transformOrigin = TransformOrigin(
                        if (checked) 1f else 0f, 0.5f
                    )
                }
                .shadow(2.dp, CircleShape).clip(CircleShape)
                .background(if (checked) palette.selectedBadge else Color.White),
            contentAlignment = Alignment.Center
        ) {
            // Signature: logo-blue dot fades/scales in on the knob when on.
            val dotScale by animateFloatAsState(
                if (checked) 1f else 0f,
                tween(250, easing = CubicBezierEasing(0.34f, 1.45f, 0.4f, 1f)),
                label = "settingsSwitchDot"
            )
            Box(
                Modifier.size(7.dp)
                    .graphicsLayer { scaleX = dotScale; scaleY = dotScale; alpha = dotScale }
                    .clip(CircleShape).background(TcBlue)
            )
        }
    }
}

@Composable
private fun ThemePreviewCard(
    name: String, subtitle: String, selected: Boolean,
    preview: List<Color>, bar: Color, tile: Color,
    modifier: Modifier = Modifier, onClick: () -> Unit
) {
    val palette = tcCurrentPalette()
    Box(modifier) {
        Column(
            Modifier.fillMaxWidth()
                .border(
                    if (selected) 2.5.dp else 1.5.dp,
                    if (selected) {
                        if (palette.dark) Color.White else palette.ink
                    } else if (palette.dark) {
                        Color.White.copy(alpha = 0.18f)
                    } else {
                        Color.White.copy(alpha = 0.72f)
                    },
                    RoundedCornerShape(23.dp)
                )
                .tcPressableGlass(
                    RoundedCornerShape(23.dp), onClick, pressedScale = 0.965f
                )
                .padding(
                    start = 11.dp, end = 11.dp, top = 11.dp,
                    bottom = if (selected) 13.dp else 12.dp
                )
        ) {
            Column(
                Modifier.fillMaxWidth().height(78.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(Brush.verticalGradient(preview))
                    .padding(start = 13.dp, end = 13.dp, top = 13.dp, bottom = 11.dp)
            ) {
                Box(
                    Modifier.fillMaxWidth(0.78f).height(15.dp)
                        .clip(RoundedCornerShape(6.dp)).background(bar)
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Box(
                        Modifier.weight(1f).height(40.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(tile)
                    )
                    Box(
                        Modifier.weight(1f).height(40.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(tile)
                    )
                }
            }
            Spacer(Modifier.height(9.dp))
            Text(
                name, fontSize = 17.5.sp, color = palette.ink,
                modifier = Modifier.padding(horizontal = 3.dp)
            )
            Text(
                subtitle, color = palette.muted, fontSize = 13.5.sp,
                modifier = Modifier.padding(start = 3.dp, end = 3.dp, top = 1.dp)
            )
        }
        if (selected) {
            Box(
                Modifier.align(Alignment.TopEnd)
                    .padding(top = 17.dp, end = 17.dp)
                    .size(27.dp).clip(CircleShape).background(TcBlue),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Check, null, tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

private fun directorySize(dir: File?): Long {
    if (dir == null || !dir.exists()) return 0L
    return try {
        dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    } catch (_: Exception) { 0L }
}

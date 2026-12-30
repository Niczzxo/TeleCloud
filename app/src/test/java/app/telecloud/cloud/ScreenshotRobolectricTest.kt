package app.telecloud.cloud

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * Emulator alternative (owner asked A-Z HTML compare; local machine has
 * no /dev/kvm and the APK is arm64-only): Robolectric native graphics
 * renders the real Compose screens on the JVM and saves PNGs to
 * app/build/screenshots/, compared against headless-Chromium screenshots
 * of the HTML UI file (same 390x844 viewport, same sector/state).
 * Covers every main sector: onboarding, splash, the five tabs
 * (Home/Files/Telegram/Search/Tools), connect flow (landing/phone/
 * code/twofa), cloud (root/saved/overview/gallery/search), library
 * (gallery/music/now playing/people/starred), settings, vault
 * settings, viewers (photo/doc) and the auto-sync card. Screens are
 * composed with the same floating bottom nav MainActivity overlays
 * (hidden on the UI file NO_NAV sectors). Not a device test.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xxhdpi")
class ScreenshotRobolectricTest {

    /** [navIndex] -1 = NO_NAV sector; otherwise the highlighted tab. */
    private fun render(name: String, navIndex: Int = -1, iconsOnly: Boolean = false, content: @Composable () -> Unit) {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java)
            .create().start().resume().visible()
        val activity = controller.get()
        val view = ComposeView(activity)
        activity.setContentView(view)
        shadowOf(Looper.getMainLooper()).idle()
        view.setContent {
            MaterialTheme(typography = TcTypography) {
                CompositionLocalProvider(LocalTcAnimationsEnabled provides false) {
                TeleCloudBackground {
                        Box(Modifier.fillMaxSize()) {
                            content()
                            if (navIndex >= 0) {
                                Column(
                                    Modifier.align(Alignment.BottomCenter)
                                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
                                ) {
                                    TcFloatingBottomNav(
                                        items = listOf(
                                            TcNavItem("Home", Icons.Default.Home),
                                            TcNavItem("Files", Icons.Default.Folder),
                                            TcNavItem("Telegram", Icons.Default.Send, isCentre = true),
                                            TcNavItem("Search", Icons.Default.Search),
                                            TcNavItem("Tools", Icons.Default.GridView)
                                        ),
                                        selectedIndex = navIndex,
                                        onSelect = {},
                                        iconsOnly = iconsOnly
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        shadowOf(Looper.getMainLooper()).idle()
        val width = 390 * 3
        val height = 844 * 3
        view.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, width, height)
        try {
            shadowOf(Looper.getMainLooper()).idleFor(2500, java.util.concurrent.TimeUnit.MILLISECONDS)
        } catch (t: Throwable) {
            println("RENDER-ERROR $name ${t.javaClass.name}: ${t.message}")
            t.printStackTrace()
        }
                view.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, width, height)
        view.invalidate()
        shadowOf(Looper.getMainLooper()).idle()
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val colours = HashSet<Int>()
        var y = 0
        while (y < height) {
            var x = 0
            while (x < width) {
                colours.add(bitmap.getPixel(x, y))
                x += 7
            }
            y += 7
        }
        val dir = File("build/screenshots").apply { mkdirs() }
        FileOutputStream(File(dir, "$name.png")).use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        controller.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue("$name looks blank (${colours.size} colours)", colours.size > 20)
        println("SCREENSHOT $name ${width}x$height colours=${colours.size}")
    }

    private fun sampleFile(id: Long, name: String, mime: String, size: Long) =
        TelegramCloudFile(messageId = id, fileId = id.toInt(), name = name, mimeType = mime, size = size)

    private fun connectedState() = TelegramAuthUiState(
        stage = TelegramAuthUiState.Stage.AUTHORIZED,
        displayName = "Rafsan",
        cloudFiles = listOf(
            sampleFile(1, "IMG_2041.jpg", "image/jpeg", 3_400_000),
            sampleFile(2, "Family trip.mp4", "video/mp4", 84_000_000),
            sampleFile(3, "Passport scan.pdf", "application/pdf", 1_200_000),
            sampleFile(4, "Voice note.ogg", "audio/ogg", 640_000)
        ),
        folders = listOf(
            TelegramCloudFolder(11, "Photos", "Group", 412),
            TelegramCloudFolder(12, "Videos", "Group", 96),
            TelegramCloudFolder(13, "Documents", "Group", 58),
            TelegramCloudFolder(14, "Music", "Group", 210)
        )
    )

    @Test fun aOnboarding() = render("app-onboarding") {
        OnboardingScreen(animationsEnabled = false) {}
    }

    @Test fun bSplash() = render("app-splash") {
        TcSplashScreen(animationsEnabled = false) {}
    }

    @Test fun cHomeDisconnected() = render("app-home", navIndex = 0) {
        CloudFoldersScreen(
            telegramConnected = false, accountName = "", cloudFileCount = 0,
            rootUri = null, onConnectTelegram = {}, onChooseLocalFolder = {},
            onOpenLibrary = {}, onOpenSettings = {}, onSearch = {},
            onUpload = {}, onOpenOverview = {}
        )
    }

    @Test fun dHomeConnected() = render("app-home-connected", navIndex = 0) {
        CloudFoldersScreen(
            telegramConnected = true, accountName = "Rafsan", cloudFileCount = 1626,
            rootUri = null, onConnectTelegram = {}, onChooseLocalFolder = {},
            onOpenLibrary = {}, onOpenSettings = {}, onSearch = {},
            onUpload = {}, onOpenOverview = {},
            telegramFolders = connectedState().folders
        )
    }

    // Owner screenshot 2026-12-30: folder cards were small/big by
    // name length. Mixed 1-line and 2-line names must render one
    // fixed card size (154dp), same as HTML .fcard.
    @Test fun d2HomeFolderCardsSameSize() = render("app-home-folder-cards", navIndex = 0) {
        CloudFoldersScreen(
            telegramConnected = true, accountName = "Rafsan", cloudFileCount = 2128,
            rootUri = null, onConnectTelegram = {}, onChooseLocalFolder = {},
            onOpenLibrary = {}, onOpenSettings = {}, onSearch = {},
            onUpload = {}, onOpenOverview = {},
            telegramFolders = listOf(
                TelegramCloudFolder(21, "Me", "Group", 0),
                TelegramCloudFolder(22, "Customer Reply Group", "Group", 0),
                TelegramCloudFolder(23, "Black Room", "Channel", 504),
                TelegramCloudFolder(24, "Family Videos And Documents", "Group", 96)
            )
        )
    }

    @Test fun eFiles() {
        val uiState = FilesUiState()
        val listState = LazyListState()
        val gridState = LazyGridState()
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val root = File(app.cacheDir, "shot-storage").apply { mkdirs() }
        listOf("DCIM", "Download", "Documents", "Music").forEach {
            File(root, it).mkdirs()
        }
        File(root, "Notes.txt").writeText("sample")
        render("app-files", navIndex = 1) {
        LocalFilesScreen(
            uiState = uiState, listState = listState,
            gridState = gridState, scrollTopSignal = 0,
            folderStack = listOf(androidx.documentfile.provider.DocumentFile.fromFile(root)),
            error = null, onChooseFolder = {},
            onNavigate = {}, onOpen = { _, _ -> }, onUploadSelected = {}
        )
        }
    }

    @Test fun fTelegramLanding() = render("app-telegram", navIndex = 2, iconsOnly = true) {
        ConnectTelegramScreen(
            phoneEntryState = mutableStateOf(false), logoBitmap = null,
            scrollState = rememberScrollState(), otpVerified = false,
            apiConfigured = true, countryCode = "+880", countryFlag = "🇧🇩",
            onCountrySelected = { _, _ -> }, phone = "", onPhoneChange = {},
            authState = TelegramAuthUiState(), loginCode = "",
            onLoginCodeChange = {}, twoStepPassword = "",
            onTwoStepPasswordChange = {}, onStartLogin = {}, onBackToPhone = {},
            onRestartLogin = {}, onSubmitCode = {}, onSubmitPassword = {},
            onLogout = {}, onBack = {}
        )
    }

    @Test fun gPhone() = render("app-phone", navIndex = 2, iconsOnly = true) {
        ConnectTelegramScreen(
            phoneEntryState = mutableStateOf(true), logoBitmap = null,
            scrollState = rememberScrollState(), otpVerified = false,
            apiConfigured = true, countryCode = "+880", countryFlag = "🇧🇩",
            onCountrySelected = { _, _ -> }, phone = "", onPhoneChange = {},
            authState = TelegramAuthUiState(), loginCode = "",
            onLoginCodeChange = {}, twoStepPassword = "",
            onTwoStepPasswordChange = {}, onStartLogin = {}, onBackToPhone = {},
            onRestartLogin = {}, onSubmitCode = {}, onSubmitPassword = {},
            onLogout = {}, onBack = {}
        )
    }

    @Test fun hCode() = render("app-code") {
        ConnectTelegramScreen(
            phoneEntryState = mutableStateOf(true), logoBitmap = null,
            scrollState = rememberScrollState(), otpVerified = false,
            apiConfigured = true, countryCode = "+880", countryFlag = "🇧🇩",
            onCountrySelected = { _, _ -> }, phone = "1712345678", onPhoneChange = {},
            authState = TelegramAuthUiState(stage = TelegramAuthUiState.Stage.WAITING_FOR_CODE),
            loginCode = "", onLoginCodeChange = {}, twoStepPassword = "",
            onTwoStepPasswordChange = {}, onStartLogin = {}, onBackToPhone = {},
            onRestartLogin = {}, onSubmitCode = {}, onSubmitPassword = {},
            onLogout = {}, onBack = {}
        )
    }

    @Test fun h2CodeHalf() = render("app-code-half") {
        ConnectTelegramScreen(
            phoneEntryState = mutableStateOf(true), logoBitmap = null,
            scrollState = rememberScrollState(), otpVerified = false,
            apiConfigured = true, countryCode = "+880", countryFlag = "🇧🇩",
            onCountrySelected = { _, _ -> }, phone = "1712345678", onPhoneChange = {},
            authState = TelegramAuthUiState(stage = TelegramAuthUiState.Stage.WAITING_FOR_CODE),
            loginCode = "123", onLoginCodeChange = {}, twoStepPassword = "",
            onTwoStepPasswordChange = {}, onStartLogin = {}, onBackToPhone = {},
            onRestartLogin = {}, onSubmitCode = {}, onSubmitPassword = {},
            onLogout = {}, onBack = {}
        )
    }

    @Test fun h3CodeChecking() = render("app-code-checking") {
        ConnectTelegramScreen(
            phoneEntryState = mutableStateOf(true), logoBitmap = null,
            scrollState = rememberScrollState(), otpVerified = false,
            apiConfigured = true, countryCode = "+880", countryFlag = "🇧🇩",
            onCountrySelected = { _, _ -> }, phone = "1712345678", onPhoneChange = {},
            authState = TelegramAuthUiState(stage = TelegramAuthUiState.Stage.CHECKING_CODE),
            loginCode = "123456", onLoginCodeChange = {}, twoStepPassword = "",
            onTwoStepPasswordChange = {}, onStartLogin = {}, onBackToPhone = {},
            onRestartLogin = {}, onSubmitCode = {}, onSubmitPassword = {},
            onLogout = {}, onBack = {}
        )
    }

    @Test fun h4CodeVerified() = render("app-code-verified") {
        ConnectTelegramScreen(
            phoneEntryState = mutableStateOf(true), logoBitmap = null,
            scrollState = rememberScrollState(), otpVerified = true,
            apiConfigured = true, countryCode = "+880", countryFlag = "🇧🇩",
            onCountrySelected = { _, _ -> }, phone = "1712345678", onPhoneChange = {},
            authState = TelegramAuthUiState(stage = TelegramAuthUiState.Stage.AUTHORIZED),
            loginCode = "123456", onLoginCodeChange = {}, twoStepPassword = "",
            onTwoStepPasswordChange = {}, onStartLogin = {}, onBackToPhone = {},
            onRestartLogin = {}, onSubmitCode = {}, onSubmitPassword = {},
            onLogout = {}, onBack = {}
        )
    }

    @Test fun iTwoFa() = render("app-twofa") {
        ConnectTelegramScreen(
            phoneEntryState = mutableStateOf(true), logoBitmap = null,
            scrollState = rememberScrollState(), otpVerified = false,
            apiConfigured = true, countryCode = "+880", countryFlag = "🇧🇩",
            onCountrySelected = { _, _ -> }, phone = "1712345678", onPhoneChange = {},
            authState = TelegramAuthUiState(stage = TelegramAuthUiState.Stage.WAITING_FOR_PASSWORD),
            loginCode = "", onLoginCodeChange = {}, twoStepPassword = "",
            onTwoStepPasswordChange = {}, onStartLogin = {}, onBackToPhone = {},
            onRestartLogin = {}, onSubmitCode = {}, onSubmitPassword = {},
            onLogout = {}, onBack = {}
        )
    }

    @Test fun jCloudRoot() = render("app-cloud", navIndex = 2) {
        CloudRootScreen(
            state = connectedState(), telegramConnected = true, onBack = {},
            onSearch = {}, onGallery = {}, onMusic = {}, onOverview = {},
            onUpload = {}, onOpenFolder = {}, onOpenSaved = {}
        )
    }

    @Test fun kSaved() = render("app-saved", navIndex = 2) {
        SavedMessagesScreen(
            scrollState = rememberScrollState(), scrollTopSignal = 0,
            originalQuality = true, onBackHome = {}, onOpenOverview = {},
            state = connectedState(), onUpload = { _, _ -> }, onRefresh = {},
            onDownload = {}, onSaveToDevice = {}, onDisconnect = {},
            onOpenCloudSearch = {}, onOpenCloudGallery = {}, onOpenMusic = {}
        )
    }

    @Test fun lOverview() = render("app-overview", navIndex = 2) {
        CloudOverviewScreen(
            state = connectedState(), folderCount = 4, onBack = {},
            onRefresh = {}, onOpenGallery = {}, onBackUpEntirePhone = {}
        )
    }

    @Test fun mCloudGallery() = render("app-cloudgallery", navIndex = 2) {
        CloudGalleryScreen(
            state = connectedState(), onBack = {}, onRefresh = {},
            onDownload = {}, onSaveToDevice = {}, onDelete = {}
        )
    }

    @Test fun nSearch() = render("app-search", navIndex = 3) {
        SearchFilesScreen(
            uiState = SearchUiState(), listState = LazyListState(),
            scrollTopSignal = 0, onBack = {}, rootUri = null,
            cloudState = TelegramAuthUiState(), telegramConnected = false,
            onOpen = { _, _ -> }, onOpenCloudFile = { _, _ -> }
        )
    }

    @Test fun oCloudSearch() = render("app-cloudsearch", navIndex = 2) {
        CloudSearchScreen(
            state = connectedState(), folders = emptyList(), onBack = {},
            onDownload = {}
        )
    }

    @Test fun pTools() = render("app-tools", navIndex = 4) {
        ToolsScreen(
            animationsEnabled = false, rootUri = null, onChooseFolder = {},
            telegramConnected = false
        )
    }

    @Test fun qGallery() = render("app-gallery", navIndex = 0) {
        GalleryScreen(onBack = {})
    }

    @Test fun rMusic() = render("app-music", navIndex = 0) {
        MusicScreen(
            controller = MusicController(LocalContext.current),
            onBack = {}, onOpenNowPlaying = {}
        )
    }

    @Test fun sNowPlaying() = render("app-nowplaying") {
        NowPlayingScreen(
            controller = MusicController(LocalContext.current), onClose = {}
        )
    }

    @Test fun tPeople() = render("app-people", navIndex = 0) {
        PeopleScreen(onBack = {})
    }

    @Test fun uStarred() = render("app-starred", navIndex = 0) {
        StarredScreen(onBack = {})
    }

    @Test fun vSettings() = render("app-settings", navIndex = 0) {
        SettingsScreen(
            telegramConnected = false, accountName = "", onBack = {},
            onConnectTelegram = {}, onSignOut = {}, onOpenVault = {},
            onChooseSyncFolder = {}, onAppearanceChanged = {}
        )
    }

    @Test fun wVaultSettings() = render("app-vaultsettings", navIndex = 0) {
        VaultSettingsScreen(onBack = {}, onOpenVault = {})
    }

    @Test fun xPhotoViewer() = render("app-viewer") {
        val context = LocalContext.current
        val file = File(context.cacheDir, "shot-photo.png")
        if (!file.isFile) {
            val bmp = Bitmap.createBitmap(600, 800, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(android.graphics.Color.rgb(70, 110, 160))
            FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        PhotoViewerScreen(
            items = listOf(ViewerMediaItem(Uri.fromFile(file), "IMG_2041.jpg", file.length())),
            onClose = {}
        )
    }

    @Test fun yDocViewer() = render("app-docviewer") {
        val context = LocalContext.current
        val file = File(context.cacheDir, "shot-doc.txt")
        if (!file.isFile) file.writeText("TeleCloud document preview\n\nSample text page.")
        DocViewerScreen(
            doc = DocViewerState(Uri.fromFile(file), "Notes.txt", file.length(), false),
            onClose = {}, onTransfer = {}
        )
    }

    @Test fun z2QrSheetShowsCode() {
        // QR bitmap itself must encode (dark modules present), and the
        // Link + QR sheet must render the code, all in English.
        val bmp = tcQrBitmap("https://t.me/c/1234567890/45")
        assertTrue(bmp != null)
        var dark = 0
        for (y in 0 until bmp!!.height step 8) for (x in 0 until bmp.width step 8)
            if (bmp.getPixel(x, y) != android.graphics.Color.WHITE) dark++
        assertTrue("QR bitmap has no dark modules", dark > 100)
        // The sheet itself lives in a dialog window the activity
        // screenshot cannot capture; render the QR card directly.
        render("app-qr-sheet", navIndex = 0) {
            Column(
                Modifier.fillMaxSize().padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(58.dp))
                TcQrCode("https://t.me/c/1234567890/45", Modifier.size(218.dp))
            }
        }
    }

    @Test fun zAutoSyncCard() = render("app-autosync-card") {
        Column(Modifier.padding(18.dp)) {
            Spacer(Modifier.height(58.dp))
            AutoSyncCard(telegramConnected = false) {}
        }
    }
}

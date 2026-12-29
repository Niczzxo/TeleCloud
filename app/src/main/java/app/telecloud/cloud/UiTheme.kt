package app.telecloud.cloud

import android.graphics.BlurMaskFilter
import android.os.Build
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.min

/**
 * TeleCloud design system: Glass + Neumorphism, matched to the TeleCloud
 * UI file (final cascade values). Frosted translucent surfaces over a
 * colour-glow gradient, soft dual shadows (light top-left, dark
 * bottom-right), pressed states sink into an inset well.
 *
 * Light theme: black pill / white text. Dark theme: white pill / black
 * text. Provide [LocalTcDarkTheme] at the app root to switch every
 * component in this file; the default is light, so existing screens are
 * unchanged until the coordinator wires a dark flag.
 *
 * Blur: only floating layers blur, like the UI file (repeated rows and
 * cards keep the translucent fill only, for scroll performance). Dialogs
 * and bottom sheets live in their own window, so [TcWindowBackdropBlur]
 * uses the platform blur-behind (API 31+, UI file glass-strong blur 14px saturate 1.5).
 * The floating bottom nav is in the main window, so it uses the true
 * backdrop blur in BackdropBlur.kt: the recorded screen content under
 * the nav, blurred 14px with saturate 1.5 on a background-only layer;
 * nav text and icons sit above it, unblurred. Below API 31, or before
 * the coordinator wires the backdrop source, both fall back to the
 * near-opaque glass fill from the UI file no-blur fallback.
 */

// ---------------------------------------------------------------- tokens

val TcInk = Color(0xFF12171B)            // black pill / selected chip / icon circle
val TcMuted = Color(0xFF3F4A57)          // secondary text (UI file --muted, light final)
val TcFaint = Color(0xFF4E5A68)          // placeholder / faint text (UI file --faint, light final)
val TcBlue = Color(0xFF5A8DFF)           // single accent blue everywhere
val TcSky = Color(0xFF2F9BE8)
val TcGreen = Color(0xFF1F9D55)          // checks / connected dot
val TcRed = Color(0xFFD64545)
val TcCard = Color(0xFFFCFEFB)           // card / pill white
val TcDarkCard = Color(0xFF20252B)       // dark connect / summary cards
val TcDarkPill = Color(0xFF3D4248)       // secondary pill on a dark card
val TcSkeleton = Color(0xFFE7ECF0)       // skeleton bars / placeholder tiles
val TcPale = Color(0xFFF3F7FA)           // pale inset tiles
val TcSegmentTrack = Color(0xFFECF0F3)   // segmented-control track
val TcFolderYellow = Color(0xFFF3B539)   // permission-primer folder
val TcStarGold = Color(0xFFF5B921)       // star badges
val TcNowPlaying = Color(0xFF090F1B)     // now-playing background
val TcMiniPlayer = Color(0xFF00124D)     // mini-player navy
val TcPauseBlue = TcBlue                 // now-playing pause circle
val TcDivider = Color(0xFFE9EEF2)
val TcSplashBlack = Color(0xFF05070A)    // opening splash background

/** Base vertical gradient under the colour glows (UI file --phone-bg). */
val TcGradient = Brush.verticalGradient(
    0f to Color(0xFFEEF2F6),
    0.42f to Color(0xFFDDE6EE),
    1f to Color(0xFFB9C7D6)
)
val TcDarkGradient = Brush.verticalGradient(
    0f to Color(0xFF131C2A),
    1f to Color(0xFF0A111E)
)

/**
 * Top padding below the system status bar for a screen header.
 *
 * Inset model (do not re-derive per screen): the app is NOT
 * edge-to-edge: MainActivity never calls enableEdgeToEdge and the
 * theme is not translucent, so the system already places all content
 * below the status bar and above the navigation bar, and Compose
 * WindowInsets.statusBars / navigationBars report 0 inside the
 * activity. The UI file's 54px screen top padding is measured from
 * the phone's top edge and includes its 46px mock status bar
 * (HTML:59,1619), so adding 54dp, or 54dp minus a statusBars inset
 * that reads 0, on top of the system inset double-counts it and
 * leaves a ~54dp blank band under the real status bar (onboarding
 * device bug, v0.4.5). Screens therefore use this flat 18dp below
 * the status bar, matching every existing header (Home, Files,
 * Gallery, Settings, Tools all sit at 18-20dp). If edge-to-edge is
 * ever enabled, every screen must gain statusBarsPadding() in the
 * same change; until then no screen may add it or a 54dp top pad.
 */
val TcScreenTopPadding = 18.dp

/** Card corner radii from the UI file. */
val TcCardRadius = 27.dp     // .card (computed 27px, v0.4.9 audit)
val TcMockRadius = 24.dp     // .mockcard / file rows
val TcTileRadius = 22.dp     // .devices .dev / result rows
val TcDarkCardRadius = 27.dp // home dark card
val TcPillRadius = 999.dp

/** Motion curves from the UI file: --ease and --spring. */
val TcEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
val TcSpringEasing = CubicBezierEasing(0.34f, 1.45f, 0.4f, 1f)

/** Animations setting, provided at the app root so press scale, shimmer and
 *  chip colour changes honour the Tools/Settings toggle everywhere. */
val LocalTcAnimationsEnabled = compositionLocalOf { true }

/** Safe-startup glass switch: false in safe mode removes every backdrop/
 *  window/frosted blur (and the full-screen backdrop recording) so the
 *  first screens cannot die in RenderEffect work on low-end phones. */
object TcGlassBlur { var enabled by mutableStateOf(true) }
/** Motion tokens: smooth HTML timings, never fast/snappy. */
object TcMotion {
    const val PRESS_MS = 160; const val MICRO_MS = 250; const val SHEET_MS = 440
    const val NAV_MS = 460; const val PAGE_MS = 340; const val QR_MS = 380
}

/** Dark theme flag. Provide at the app root (coordinator) once a dark
 *  setting exists; every component here reads it. Default light. */
val LocalTcDarkTheme = compositionLocalOf { false }

/**
 * Opener-section back stack. The UI file rule: opening an item never
 * switches bottom-nav section, and Back pops exactly one level back to
 * the screen/folder/scroll spot that opened it; Home is reached only
 * from the root of the Home tab. Screens that keep their own internal
 * sub-state (Tools sub-pages such as Downloads, gallery/person/cloud
 * viewers, vault/PIN stages, cloud folder, music groups) register that
 * state here with [TcOverlayBack]; MainActivity's single BackHandler
 * asks this stack first, before any tab/overlay history, so system
 * Back and the back gesture close the innermost open level only.
 * [navHiddenCount] counts open NO_NAV levels (viewer/docviewer/PIN/
 * vault/OTP in the UI file) so the bottom nav hides while they show.
 */
class TcBackStack {
    private val handlers = mutableStateListOf<Pair<Any, () -> Unit>>()
    var navHiddenCount by mutableIntStateOf(0)
        private set
    val hasHandlers: Boolean get() = handlers.isNotEmpty()

    internal fun push(key: Any, handler: () -> Unit) {
        handlers.removeAll { it.first === key }
        handlers.add(key to handler)
    }

    internal fun remove(key: Any) {
        handlers.removeAll { it.first === key }
    }

    internal fun setNavHidden(hidden: Boolean) {
        navHiddenCount = (navHiddenCount + if (hidden) 1 else -1).coerceAtLeast(0)
    }

    /** Pops the innermost registered level. True when one was open. */
    fun pop(): Boolean {
        val last = handlers.lastOrNull() ?: return false
        handlers.removeAt(handlers.lastIndex)
        last.second()
        return true
    }
}

val LocalTcBackStack = compositionLocalOf<TcBackStack?> { null }

/**
 * Registers one internal screen level for system Back. While [enabled]
 * (the level is open), Back calls [onBack] once instead of leaving the
 * section: for example a Tools sub-page registers
 * `TcOverlayBack(enabled = page != null) { page = null }` so Back from
 * Downloads returns to the Tools list, and a photo viewer registers
 * with `hideNav = true` so Back closes the viewer onto the exact list
 * and scroll position that opened it. Dialogs and bottom sheets do
 * not need this; their window already consumes Back.
 */
@Composable
fun TcOverlayBack(enabled: Boolean = true, hideNav: Boolean = false, onBack: () -> Unit) {
    val stack = LocalTcBackStack.current ?: return
    val current by rememberUpdatedState(onBack)
    val key = remember { Any() }
    DisposableEffect(stack, enabled, hideNav) {
        if (!enabled) {
            onDispose { }
        } else {
            stack.push(key) { current() }
            if (hideNav) stack.setNavHidden(true)
            onDispose {
                stack.remove(key)
                if (hideNav) stack.setNavHidden(false)
            }
        }
    }
}

/**
 * Manrope, the UI file typeface, bundled from Google Fonts (v23 static
 * instances, weights 400 to 800). Licence: SIL Open Font License 1.1,
 * shipped at assets/licenses/MANROPE-OFL.txt. Headings in the UI file
 * are weight 800, greeting 600, body 400; [TcTypography] mirrors that.
 */
val TcFontFamily = FontFamily(
    Font(R.font.manrope_regular, FontWeight.Normal),
    Font(R.font.manrope_medium, FontWeight.Medium),
    Font(R.font.manrope_semibold, FontWeight.SemiBold),
    Font(R.font.manrope_bold, FontWeight.Bold),
    Font(R.font.manrope_extrabold, FontWeight.ExtraBold)
)

/** Material typography in Manrope, default sizes kept for parity. */
val TcTypography: Typography = Typography().let { base ->
    Typography(
        displayLarge = base.displayLarge.copy(fontFamily = TcFontFamily, fontWeight = FontWeight.ExtraBold),
        displayMedium = base.displayMedium.copy(fontFamily = TcFontFamily, fontWeight = FontWeight.ExtraBold),
        displaySmall = base.displaySmall.copy(fontFamily = TcFontFamily, fontWeight = FontWeight.ExtraBold),
        headlineLarge = base.headlineLarge.copy(fontFamily = TcFontFamily, fontWeight = FontWeight.ExtraBold),
        headlineMedium = base.headlineMedium.copy(fontFamily = TcFontFamily, fontWeight = FontWeight.ExtraBold),
        headlineSmall = base.headlineSmall.copy(fontFamily = TcFontFamily, fontWeight = FontWeight.ExtraBold),
        titleLarge = base.titleLarge.copy(fontFamily = TcFontFamily, fontWeight = FontWeight.Bold),
        titleMedium = base.titleMedium.copy(fontFamily = TcFontFamily, fontWeight = FontWeight.SemiBold),
        titleSmall = base.titleSmall.copy(fontFamily = TcFontFamily, fontWeight = FontWeight.SemiBold),
        bodyLarge = base.bodyLarge.copy(fontFamily = TcFontFamily),
        bodyMedium = base.bodyMedium.copy(fontFamily = TcFontFamily),
        bodySmall = base.bodySmall.copy(fontFamily = TcFontFamily),
        labelLarge = base.labelLarge.copy(fontFamily = TcFontFamily, fontWeight = FontWeight.SemiBold),
        labelMedium = base.labelMedium.copy(fontFamily = TcFontFamily, fontWeight = FontWeight.SemiBold),
        labelSmall = base.labelSmall.copy(fontFamily = TcFontFamily, fontWeight = FontWeight.SemiBold)
    )
}

/** Theme-switching tokens for surfaces that used the light constants.
 *  In light theme each value equals the constant it replaces, so light
 *  rendering is unchanged; in dark theme it follows the palette. */
val TcFaintNow: Color @Composable get() = tcCurrentPalette().faint
val TcDividerNow: Color @Composable get() =
    if (LocalTcDarkTheme.current) Color.White.copy(alpha = 0.12f) else TcDivider
val TcSegmentTrackNow: Color @Composable get() =
    if (LocalTcDarkTheme.current) Color.White.copy(alpha = 0.10f) else TcSegmentTrack
val TcSkeletonNow: Color @Composable get() =
    if (LocalTcDarkTheme.current) Color(0xFF24344A) else TcSkeleton
val TcPaleNow: Color @Composable get() =
    if (LocalTcDarkTheme.current) Color.White.copy(alpha = 0.08f) else TcPale

/** Translucent sheet/dialog container (UI file glass-strong). With
 *  [TcWindowBackdropBlur] the blurred backdrop shows through; without
 *  blur support it still reads as frosted glass over the scrim. */
val TcSheetNow: Color @Composable get() =
    if (LocalTcDarkTheme.current) Color(0xFF141C2A).copy(alpha = 0.86f)
    else Color.White.copy(alpha = 0.86f)

/** Full light/dark palette. Use [tcCurrentPalette] inside composables, or
 *  [tcPalette] with an explicit flag outside composition. */
data class TcPalette(
    val dark: Boolean,
    val ink: Color,
    val muted: Color,
    val faint: Color,
    val onInk: Color,
    val glass: List<Color>,
    val glassStrong: List<Color>,
    val glassSoft: Color,
    val glassLine: Color,
    val darkGlass: List<Color>,
    val darkLine: Color,
    val selected: List<Color>,
    val selectedFg: Color,
    val selectedBadge: Color,
    val selectedBadgeFg: Color,
    val navGlass: List<Color>,
    val navUnselected: Color,
    val dot: Color,
    val dotOn: Color,
    val neuLight: Color,
    val neuDark: Color,
    val pressedDark: Color,
    val pressedLight: Color
)

fun tcPalette(dark: Boolean): TcPalette = if (!dark) TcPalette(
    dark = false,
    ink = TcInk,
    muted = TcMuted,
    faint = TcFaint,
    onInk = Color.White,
    glass = listOf(Color.White.copy(alpha = 0.70f), Color.White.copy(alpha = 0.40f)),
    glassStrong = listOf(Color.White.copy(alpha = 0.86f), Color.White.copy(alpha = 0.66f)),
    glassSoft = Color.White.copy(alpha = 0.46f),
    glassLine = Color.White.copy(alpha = 0.72f),
    darkGlass = listOf(Color(0xFF303D4E).copy(alpha = 0.80f), Color(0xFF111720).copy(alpha = 0.86f)),
    darkLine = Color.White.copy(alpha = 0.20f),
    selected = listOf(Color(0xFF303D4E).copy(alpha = 0.80f), Color(0xFF111720).copy(alpha = 0.86f)),
    selectedFg = Color.White,
    selectedBadge = Color.White,
    selectedBadgeFg = TcInk,
    navGlass = listOf(Color.White.copy(alpha = 0.96f), Color.White.copy(alpha = 0.88f)),
    navUnselected = Color(0xFF333E4B),
    dot = Color(0xFF667585),
    dotOn = Color(0xFF2B333D),
    neuLight = Color.White.copy(alpha = 0.90f),
    neuDark = Color(0xFF6E84A5).copy(alpha = 0.34f),
    pressedDark = Color(0xFF6E84A5).copy(alpha = 0.38f),
    pressedLight = Color.White.copy(alpha = 0.85f)
) else TcPalette(
    dark = true,
    ink = Color(0xFFEEF3FA),
    muted = Color(0xFFC7D3E2),
    faint = Color(0xFFAEBFD2),
    onInk = TcInk,
    glass = listOf(Color(0xFF344256).copy(alpha = 0.82f), Color(0xFF182130).copy(alpha = 0.88f)),
    glassStrong = listOf(Color(0xFF344256).copy(alpha = 0.85f), Color(0xFF182130).copy(alpha = 0.90f)),
    glassSoft = Color.White.copy(alpha = 0.10f),
    glassLine = Color.White.copy(alpha = 0.18f),
    darkGlass = listOf(Color(0xFF344256).copy(alpha = 0.80f), Color(0xFF111720).copy(alpha = 0.86f)),
    darkLine = Color.White.copy(alpha = 0.20f),
    selected = listOf(Color.White, Color(0xFFE9EEF4)),
    selectedFg = TcInk,
    selectedBadge = TcInk,
    selectedBadgeFg = Color.White,
    navGlass = listOf(Color(0xFF344256).copy(alpha = 0.78f), Color(0xFF141C2A).copy(alpha = 0.84f)),
    navUnselected = Color(0xFFD3DEEB),
    dot = Color.White.copy(alpha = 0.45f),
    dotOn = Color.White,
    neuLight = Color.White.copy(alpha = 0.08f),
    neuDark = Color.Black.copy(alpha = 0.60f),
    pressedDark = Color.Black.copy(alpha = 0.60f),
    pressedLight = Color.White.copy(alpha = 0.07f)
)

@Composable
fun tcCurrentPalette(): TcPalette = tcPalette(LocalTcDarkTheme.current)

// ------------------------------------------------------------ background

@Composable
fun TeleCloudBackground(content: @Composable () -> Unit) {
    TeleCloudBackground(dark = LocalTcDarkTheme.current, content = content)
}

/** Glow gradient background: blue top-left, teal right, violet left,
 *  warm orange bottom-right over the base gradient (UI file --phone-bg). */
@Composable
fun TeleCloudBackground(dark: Boolean, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            drawTcGlowBackdrop(dark, Offset.Zero, size)
        }
        content()
    }
}

/**
 * Draws the glow background for a full-screen area of [screenSize] whose
 * top-left sits at [origin] relative to this canvas. The floating nav
 * passes a negative origin so its blurred copy lines up with the real
 * background behind it.
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawTcGlowBackdrop(
    dark: Boolean, origin: Offset, screenSize: Size
) {
    val w = screenSize.width
    val h = screenSize.height
    drawRect(
        brush = Brush.verticalGradient(
            colors = if (dark) listOf(Color(0xFF131C2A), Color(0xFF0A111E))
            else listOf(Color(0xFFEEF2F6), Color(0xFFDDE6EE), Color(0xFFB9C7D6)),
            startY = origin.y, endY = origin.y + h
        ),
        topLeft = origin, size = screenSize
    )
    fun glow(
        cx: Float, cy: Float, radiusXDp: Float, radiusYDp: Float,
        color: Color, alpha: Float
    ) {
        val rx = radiusXDp.dp.toPx()
        val ry = radiusYDp.dp.toPx()
        val center = Offset(origin.x + cx, origin.y + cy)
        // UI file radial-gradient(Rx Ry at x y, colour, transparent
        // 68%): an ellipse fading out at 68% of its radius.
        withTransform({
            scale(1f, ry / rx, center)
        }) {
            drawCircle(
                brush = Brush.radialGradient(
                    0f to color.copy(alpha = alpha),
                    0.68f to Color.Transparent,
                    1f to Color.Transparent,
                    center = center, radius = rx
                ),
                radius = rx, center = center
            )
        }
    }
    if (dark) {
        glow(0.06f * w, -0.04f * h, 340f, 300f, TcBlue, 0.34f)
        glow(1.04f * w, 0.30f * h, 320f, 300f, Color(0xFF967CFF), 0.28f)
    } else {
        glow(0.06f * w, -0.04f * h, 340f, 300f, TcBlue, 0.50f)
        glow(1.04f * w, 0.22f * h, 320f, 300f, Color(0xFF2DC4B2), 0.42f)
        glow(-0.12f * w, 0.68f * h, 360f, 340f, Color(0xFF967CFF), 0.40f)
        glow(1.02f * w, 0.96f * h, 320f, 300f, Color(0xFFFFB266), 0.38f)
    }
}

// -------------------------------------------------------- backdrop blur

/**
 * True backdrop blur for a dialog or bottom sheet. Call it inside the
 * dialog/sheet content: on API 31+ it sets the platform blur-behind on
 * that window (UI file glass-strong final is blur 14px), so everything behind
 * the window is blurred by the system and shows through a translucent
 * container such as [TcSheetNow]. The platform blur-behind has no
 * saturation control, so the UI file saturate 1.5 cannot be matched
 * here. Below API 31, or when the device has cross-window blur
 * disabled (for example battery saver), it is a no-op and the
 * translucent container over the scrim is the fallback. With
 * animations off the radius is halved as a performance guard.
 * Content itself is never blurred.
 */
@Composable
fun TcWindowBackdropBlur(blurRadius: Dp = 8.dp) {
    val view = LocalView.current
    val density = LocalDensity.current
    val animationsEnabled = LocalTcAnimationsEnabled.current
    val effectiveRadius = if (!TcGlassBlur.enabled) 0.dp else if (animationsEnabled) blurRadius else blurRadius / 2
    DisposableEffect(view, effectiveRadius) {
        val window = (view.parent as? DialogWindowProvider)?.window
        val blurSupported = Build.VERSION.SDK_INT >= 31 &&
            (view.context.getSystemService(android.view.WindowManager::class.java)
                ?.isCrossWindowBlurEnabled ?: false)
        if (window != null && blurSupported) {
            val radiusPx = with(density) { effectiveRadius.roundToPx() }
            val attrs = window.attributes
            attrs.flags = attrs.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
            attrs.blurBehindRadius = radiusPx
            window.attributes = attrs
        }
        onDispose {
            if (window != null && Build.VERSION.SDK_INT >= 31) {
                val attrs = window.attributes
                attrs.flags = attrs.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
                attrs.blurBehindRadius = 0
                window.attributes = attrs
            }
        }
    }
}

/**
 * Fallback frosted layer for floating in-window surfaces when the true
 * backdrop blur in BackdropBlur.kt is unavailable. It draws an aligned
 * copy of the glow background plus the glass [fillColors], clipped to
 * [shape], and blurs only that layer via a RenderEffect blur on
 * API 31+. Put it as the first child of the surface box, sized with
 * matchParentSize, and draw text/icons as later siblings so they stay
 * sharp. Below API 31 the same fill is drawn unblurred. Callers pass a
 * near-opaque fill here, matching the UI file no-blur fallback, so
 * scrolling content under the surface stays covered and readable.
 */
@Composable
fun TcFrostedBackdropLayer(
    shape: Shape,
    fillColors: List<Color>,
    modifier: Modifier = Modifier,
    blurRadius: Dp = 8.dp,
    dark: Boolean? = null
) {
    val isDark = dark ?: LocalTcDarkTheme.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    var rootPosition by remember { mutableStateOf(Offset.Zero) }
    val screenSize = with(density) {
        Size(configuration.screenWidthDp.dp.toPx(), configuration.screenHeightDp.dp.toPx())
    }
    val blurPx = with(density) { blurRadius.toPx() }
    Box(
        modifier
            .onGloballyPositioned { rootPosition = it.positionInRoot() }
            .clip(shape)
            .graphicsLayer {
                if (TcGlassBlur.enabled && Build.VERSION.SDK_INT >= 31) {
                    renderEffect = BlurEffect(blurPx, blurPx, TileMode.Clamp)
                }
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawTcGlowBackdrop(isDark, Offset(-rootPosition.x, -rootPosition.y), screenSize)
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.linearGradient(fillColors)
            )
        )
    }
}

/** Soft bright glow in the upper centre of the background gradient. Kept
 *  for hosts that paint their own base gradient (MainActivity). */
@Composable
fun TcTopGlow() {
    Box(
        Modifier.fillMaxWidth().height(440.dp).background(
            Brush.radialGradient(
                listOf(Color.White.copy(alpha = 0.55f), Color.Transparent)
            )
        )
    )
}

// ------------------------------------------------------- glass surfaces

private fun Shape.cornerRadiusPx(size: Size, density: androidx.compose.ui.unit.Density): Float {
    val rounded = this as? RoundedCornerShape ?: return 0f
    return min(rounded.topStart.toPx(size, density), min(size.width, size.height) / 2f)
}

/**
 * Frosted glass surface with neumorphic dual shadows, drawn in one pass:
 * light shadow top-left, dark shadow bottom-right, translucent gradient
 * fill, hairline border, and (when [pressed]) an inset well. Use it
 * instead of background+shadow+border. Do not clip a parent tightly
 * around it or the outer shadows are cut.
 *
 * [darkSurface] fills with the dark-glass / selected gradient (black pill
 * in light theme, white pill in dark theme). [strong] uses the more
 * opaque glass. [small] uses the small raised shadow. [fillColors] and
 * [borderColor] override the fill/border for special surfaces (PIN keys,
 * bottom nav). [shadowScale] 0 removes the outer shadows.
 */
@Composable
fun Modifier.tcGlassSurface(
    shape: Shape = RoundedCornerShape(TcCardRadius),
    dark: Boolean? = null,
    strong: Boolean = false,
    small: Boolean = false,
    pressed: Boolean = false,
    darkSurface: Boolean = false,
    fillColors: List<Color>? = null,
    borderColor: Color? = null,
    shadowScale: Float = 1f,
    gradientAngleDeg: Float? = null
): Modifier {
    val palette = tcPalette(dark ?: LocalTcDarkTheme.current)
    return this.drawBehind {
        val radius = shape.cornerRadiusPx(size, this)
        val corner = CornerRadius(radius, radius)
        if (shadowScale > 0f && !pressed) {
            val lightColor: Color
            val darkColor: Color
            val lightOffset: Offset
            val darkOffset: Offset
            val lightBlur: Float
            val darkBlur: Float
            when {
                darkSurface && !palette.dark -> {
                    lightColor = Color.White.copy(alpha = 0.35f)
                    darkColor = Color(0xFF0A1220).copy(alpha = 0.38f)
                    lightOffset = Offset(-5.dp.toPx(), -5.dp.toPx())
                    darkOffset = Offset(7.dp.toPx(), 9.dp.toPx())
                    lightBlur = 12.dp.toPx(); darkBlur = 20.dp.toPx()
                }
                darkSurface && palette.dark -> {
                    lightColor = Color.White.copy(alpha = 0.10f)
                    darkColor = Color.Black.copy(alpha = 0.45f)
                    lightOffset = Offset(-3.dp.toPx(), -3.dp.toPx())
                    darkOffset = Offset(4.dp.toPx(), 6.dp.toPx())
                    lightBlur = 8.dp.toPx(); darkBlur = 14.dp.toPx()
                }
                small -> {
                    lightColor = palette.neuLight; darkColor = palette.neuDark
                    lightOffset = Offset(-3.dp.toPx(), -3.dp.toPx())
                    darkOffset = Offset(4.dp.toPx(), 5.dp.toPx())
                    lightBlur = 8.dp.toPx(); darkBlur = 10.dp.toPx()
                }
                else -> {
                    lightColor = palette.neuLight; darkColor = palette.neuDark
                    lightOffset = Offset(-6.dp.toPx(), -6.dp.toPx())
                    darkOffset = Offset(7.dp.toPx(), 8.dp.toPx())
                    lightBlur = 14.dp.toPx(); darkBlur = 18.dp.toPx()
                }
            }
            drawIntoCanvasCompat { canvas ->
                fun shadow(offset: Offset, blur: Float, color: Color) {
                    val c = color.copy(alpha = color.alpha * shadowScale)
                    val paint = android.graphics.Paint().apply {
                        this.color = android.graphics.Color.argb(
                            (c.alpha * 255).toInt(), (c.red * 255).toInt(),
                            (c.green * 255).toInt(), (c.blue * 255).toInt()
                        )
                        maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
                    }
                    canvas.nativeCanvas.drawRoundRect(
                        android.graphics.RectF(
                            offset.x, offset.y,
                            size.width + offset.x, size.height + offset.y
                        ),
                        radius, radius, paint
                    )
                }
                shadow(lightOffset, lightBlur, lightColor)
                shadow(darkOffset, darkBlur, darkColor)
            }
        }
        val fill = fillColors ?: when {
            darkSurface -> palette.selected
            strong -> palette.glassStrong
            else -> palette.glass
        }
        // CSS gradient angles: glass 145deg, glass-strong 150deg,
        // dark-glass/selected 155deg (dark selected 165deg).
        val angleDeg = gradientAngleDeg ?: when {
            darkSurface && palette.dark -> 165f
            darkSurface -> 155f
            strong -> 150f
            fillColors != null -> 150f
            else -> 145f
        }
        val rad = Math.toRadians(angleDeg.toDouble())
        val dir = Offset(
            kotlin.math.sin(rad).toFloat(), -kotlin.math.cos(rad).toFloat()
        )
        val len = kotlin.math.abs(size.width * dir.x) +
            kotlin.math.abs(size.height * dir.y)
        val centre = Offset(size.width / 2f, size.height / 2f)
        drawRoundRect(
            brush = Brush.linearGradient(
                fill,
                start = Offset(centre.x - dir.x * len / 2f, centre.y - dir.y * len / 2f),
                end = Offset(centre.x + dir.x * len / 2f, centre.y + dir.y * len / 2f)
            ),
            cornerRadius = corner
        )
        if (pressed) {
            // Inset well: dark inner edge top/left, light inner edge
            // bottom/right (UI file --neu-pressed).
            val insetDark = when {
                darkSurface && !palette.dark -> Color.Black.copy(alpha = 0.45f)
                darkSurface && palette.dark -> Color.Black.copy(alpha = 0.25f)
                else -> palette.pressedDark
            }
            val insetLight = when {
                darkSurface && !palette.dark -> Color.White.copy(alpha = 0.18f)
                darkSurface && palette.dark -> Color.White.copy(alpha = 0.60f)
                else -> palette.pressedLight
            }
            val depth = if (small) 7.dp.toPx() else 9.dp.toPx()
            val clip = Path().apply {
                addRoundRect(
                    androidx.compose.ui.geometry.RoundRect(
                        0f, 0f, size.width, size.height, corner
                    )
                )
            }
            clipPath(clip) {
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(insetDark, Color.Transparent), 0f, depth
                    ),
                    size = Size(size.width, depth)
                )
                drawRect(
                    brush = Brush.horizontalGradient(
                        listOf(insetDark, Color.Transparent), 0f, depth
                    ),
                    size = Size(depth, size.height)
                )
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(Color.Transparent, insetLight),
                        size.height - depth, size.height
                    ),
                    topLeft = Offset(0f, size.height - depth),
                    size = Size(size.width, depth)
                )
                drawRect(
                    brush = Brush.horizontalGradient(
                        listOf(Color.Transparent, insetLight),
                        size.width - depth, size.width
                    ),
                    topLeft = Offset(size.width - depth, 0f),
                    size = Size(depth, size.height)
                )
            }
        } else {
            // Top inner highlight, like inset 0 1px 0 white in the UI file.
            // TeleCloud signature: the glass top highlight carries a
            // whisper of logo blue (TcSky) fading to white, instead of
            // a flat white line. Same 1dp geometry as the UI file
            // inset highlight; only the tint is ours.
            val highlightAlpha = if (palette.dark) {
                if (small) 0.12f else 0.14f
            } else if (small) 0.80f else 0.85f
            drawLine(
                brush = Brush.horizontalGradient(
                    listOf(
                        TcSky.copy(alpha = highlightAlpha * 0.55f),
                        Color.White.copy(alpha = highlightAlpha),
                        Color.White.copy(alpha = highlightAlpha * 0.35f)
                    ),
                    startX = radius * 0.7f,
                    endX = size.width - radius * 0.7f
                ),
                start = Offset(radius * 0.7f, 0.5.dp.toPx()),
                end = Offset(size.width - radius * 0.7f, 0.5.dp.toPx()),
                strokeWidth = 1.dp.toPx()
            )
        }
        drawRoundRect(
            color = borderColor ?: if (darkSurface) {
                if (palette.dark) Color.White.copy(alpha = 0.95f) else palette.darkLine
            } else palette.glassLine,
            cornerRadius = corner,
            style = Stroke(width = 1.dp.toPx())
        )
    }
}

private inline fun androidx.compose.ui.graphics.drawscope.DrawScope.drawIntoCanvasCompat(
    block: (androidx.compose.ui.graphics.Canvas) -> Unit
) {
    with(drawContext.canvas) { block(this) }
}

/** Pressable glass surface: press scale + inset well while pressed. */
@Composable
fun Modifier.tcPressableGlass(
    shape: Shape,
    onClick: () -> Unit,
    enabled: Boolean = true,
    dark: Boolean? = null,
    strong: Boolean = false,
    small: Boolean = false,
    darkSurface: Boolean = false,
    fillColors: List<Color>? = null,
    borderColor: Color? = null,
    pressedScale: Float = 0.965f,
    interactionSource: MutableInteractionSource? = null,
    shadowScale: Float = 1f,
    pressDurationMs: Int = 160
): Modifier {
    val ownInteraction = remember { MutableInteractionSource() }
    val interaction = interactionSource ?: ownInteraction
    val pressed by interaction.collectIsPressedAsState()
    val animationsEnabled = LocalTcAnimationsEnabled.current
    val haptics = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        if (pressed && animationsEnabled && enabled) pressedScale else 1f,
        tween(
            if (animationsEnabled) pressDurationMs else 0, easing = TcEase
        ),
        label = "tcPressScale"
    )
    return this
        .tcGlassSurface(
            shape = shape, dark = dark, strong = strong, small = small,
            pressed = pressed && enabled, darkSurface = darkSurface,
            fillColors = fillColors, borderColor = borderColor,
            shadowScale = shadowScale
        )
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(
            interactionSource = interaction, indication = null, enabled = enabled
        ) {
            if (animationsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onClick()
        }
}

/** Card press scale animation, matching the reference motion. */
@Composable
fun Modifier.pressScaleClick(
    enabled: Boolean = true,
    pressedScale: Float = 0.96f,
    onClick: () -> Unit
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val animationsEnabled = LocalTcAnimationsEnabled.current
    val scale by animateFloatAsState(
        if (pressed && animationsEnabled) pressedScale else 1f,
        tween(if (animationsEnabled) 160 else 0, easing = TcEase), label = "pressScale"
    )
    return this.graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(interactionSource = interaction, indication = null, enabled = enabled) { onClick() }
}

/** Skeleton shimmer sweep (UI file .skel: shimmer 1.3s linear
 *  infinite); static when animations are off. */
@Composable
fun Modifier.tcShimmer(): Modifier {
    if (!LocalTcAnimationsEnabled.current) return this.background(TcSkeletonNow)
    val transition = rememberInfiniteTransition(label = "tcShimmer")
    val progress by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Restart),
        label = "tcShimmerProgress"
    )
    return this.drawBehind {
        val w = size.width.coerceAtLeast(1f)
        val x = -w + progress * 2f * w
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.42f),
                    Color.White.copy(alpha = 0.78f),
                    Color.White.copy(alpha = 0.42f)
                ),
                startX = x, endX = x + w
            )
        )
        drawRect(color = Color(0xFFE3EAF1).copy(alpha = 0.35f))
    }
}


// ------------------------------------------------------- microinteractions
// Rafsan 2026-12-29 fold-in (Inara Rahman UI/UX, Nabhan Rahman
// frontend): search expand, skeleton handoff, tab pill glide
// (bottom nav above), toggle squash, origin-aware menu, magnetic
// button, button to progress, velocity tilt, hold to confirm and
// liquid heart/star. Open UI two-example check: Arc Search expands
// from a compact button into a full input anchored at its trigger,
// and Airbnb/Netflix pill tabs glide a spring pill to the selected
// tab; both keep one anchor and settle without layout jump, which
// is the pattern adapted here to TeleCloud tokens. All helpers are
// code-only (no deps/assets), keep the HTML structure and sizes,
// and render the final state instantly when animations are off
// (LocalTcAnimationsEnabled, the reduced-motion setting).

/**
 * Magnetic button, touch form: while pressed the button is pulled a
 * few px toward the finger and springs back on release. Observation
 * only (Initial pass, nothing consumed), so click/scroll behaviour
 * and layout are unchanged.
 */
@Composable
fun Modifier.tcMagneticPress(enabled: Boolean = true): Modifier {
    val animationsEnabled = LocalTcAnimationsEnabled.current
    var pullX by remember { mutableFloatStateOf(0f) }
    var pullY by remember { mutableFloatStateOf(0f) }
    val tx by animateFloatAsState(
        pullX, spring(dampingRatio = 0.55f, stiffness = 380f),
        label = "magneticX"
    )
    val ty by animateFloatAsState(
        pullY, spring(dampingRatio = 0.55f, stiffness = 380f),
        label = "magneticY"
    )
    return this.graphicsLayer { translationX = tx; translationY = ty }
        .pointerInput(enabled, animationsEnabled) {
            if (!enabled || !animationsEnabled) return@pointerInput
            awaitPointerEventScope {
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial)
                        .changes.firstOrNull() ?: continue
                    if (change.pressed) {
                        pullX = ((change.position.x - size.width / 2f) /
                            size.width.coerceAtLeast(1) * 10f)
                            .coerceIn(-5f, 5f)
                        pullY = ((change.position.y - size.height / 2f) /
                            size.height.coerceAtLeast(1) * 8f)
                            .coerceIn(-4f, 4f)
                    } else {
                        pullX = 0f
                        pullY = 0f
                    }
                }
            }
        }
}

/**
 * Velocity tilt: a card tilts a couple of degrees with drag/scroll
 * velocity under the finger and eases back to flat when movement
 * stops or the finger lifts. Observation only, nothing consumed.
 */
@Composable
fun Modifier.tcVelocityTilt(maxDegrees: Float = 2.2f): Modifier {
    val animationsEnabled = LocalTcAnimationsEnabled.current
    var tiltX by remember { mutableFloatStateOf(0f) }
    var tiltY by remember { mutableFloatStateOf(0f) }
    val rx by animateFloatAsState(
        tiltX, spring(dampingRatio = 0.5f, stiffness = 300f),
        label = "velocityTiltX"
    )
    val ry by animateFloatAsState(
        tiltY, spring(dampingRatio = 0.5f, stiffness = 300f),
        label = "velocityTiltY"
    )
    // Movement stopped (no new move for 120ms): ease back to flat.
    // Each move restarts this effect, cancelling the pending reset.
    var moves by remember { mutableIntStateOf(0) }
    LaunchedEffect(moves) {
        if (moves > 0) {
            delay(120L)
            tiltX = 0f
            tiltY = 0f
        }
    }
    return this.graphicsLayer {
        rotationX = rx
        rotationY = ry
        cameraDistance = 16f * density
    }.pointerInput(animationsEnabled, maxDegrees) {
        if (!animationsEnabled) return@pointerInput
        awaitPointerEventScope {
            var lastPos: Offset? = null
            var lastTime = 0L
            while (true) {
                val change = awaitPointerEvent(PointerEventPass.Initial)
                    .changes.firstOrNull() ?: continue
                if (!change.pressed) {
                    tiltX = 0f
                    tiltY = 0f
                    lastPos = null
                    continue
                }
                val prev = lastPos
                val dt = (change.uptimeMillis - lastTime).coerceAtLeast(1L)
                if (prev != null) {
                    val vx = (change.position.x - prev.x) / dt
                    val vy = (change.position.y - prev.y) / dt
                    tiltY = (vx * 1.4f).coerceIn(-maxDegrees, maxDegrees)
                    tiltX = (-vy * 1.4f).coerceIn(-maxDegrees, maxDegrees)
                    moves++
                }
                lastPos = change.position
                lastTime = change.uptimeMillis
            }
        }
    }
}

/**
 * Skeleton handoff entrance: real content fades/rises into the exact
 * box its skeleton held (same size/position, no layout jump), once
 * per [key]; scroll recycling does not replay it.
 */
@Composable
fun Modifier.tcSkeletonHandoffIn(key: Any): Modifier {
    val animationsEnabled = LocalTcAnimationsEnabled.current
    var shown by rememberSaveable(key) { mutableStateOf(false) }
    LaunchedEffect(key) { shown = true }
    val progress by animateFloatAsState(
        if (shown || !animationsEnabled) 1f else 0f,
        tween(if (animationsEnabled) 300 else 0, easing = TcEase),
        label = "skeletonHandoff"
    )
    return this.graphicsLayer {
        alpha = progress
        val scale = 0.985f + 0.015f * progress
        scaleX = scale
        scaleY = scale
        translationY = (1f - progress) * 6.dp.toPx()
    }
}

/**
 * Origin-aware menu: the menu scales/fades in from its trigger
 * (top-end, where TeleCloud puts the MoreVert button) instead of
 * appearing from nowhere. Material removes the popup on dismiss,
 * so the close has no reverse morph; that limit is not faked.
 */
@Composable
fun TcOriginMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val animationsEnabled = LocalTcAnimationsEnabled.current
    val progress = remember { Animatable(0f) }
    LaunchedEffect(expanded, animationsEnabled) {
        if (expanded) {
            if (animationsEnabled) {
                progress.snapTo(0f)
                progress.animateTo(
                    1f, spring(dampingRatio = 0.72f, stiffness = 420f)
                )
            } else {
                progress.snapTo(1f)
            }
        }
    }
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier.graphicsLayer {
            val p = progress.value
            alpha = p.coerceIn(0f, 1f)
            val scale = 0.92f + 0.08f * p
            scaleX = scale
            scaleY = scale
            transformOrigin = TransformOrigin(0.92f, 0f)
        },
        content = content
    )
}

/**
 * Liquid star (favourite): the filled star floods upward with a
 * wavy liquid edge and a soft pop when starred, and drains when
 * unstarred. Decorative; the caller keeps the button semantics and
 * the persisted starred state.
 */
@Composable
fun TcLiquidStar(
    starred: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 19.dp,
    filledColor: Color = TcStarGold,
    emptyColor: Color = Color(0xFF5B6672),
    animateIn: Boolean = false
) {
    val animationsEnabled = LocalTcAnimationsEnabled.current
    var fillTarget by remember {
        mutableStateOf(if (animateIn && animationsEnabled) false else starred)
    }
    LaunchedEffect(starred) { fillTarget = starred }
    val fill by animateFloatAsState(
        if (fillTarget) 1f else 0f,
        tween(if (animationsEnabled) 420 else 0, easing = TcEase),
        label = "liquidStarFill"
    )
    val pop = remember { Animatable(1f) }
    var firstStar by remember { mutableStateOf(true) }
    LaunchedEffect(starred) {
        if (firstStar) {
            firstStar = false
            return@LaunchedEffect
        }
        if (animationsEnabled && starred) {
            pop.snapTo(0.72f)
            pop.animateTo(
                1f, spring(dampingRatio = 0.45f, stiffness = 380f)
            )
        }
    }
    Box(
        modifier.size(size).graphicsLayer {
            scaleX = pop.value
            scaleY = pop.value
        }
    ) {
        Icon(
            Icons.Default.StarBorder, null, tint = emptyColor,
            modifier = Modifier.fillMaxSize()
        )
        if (fill > 0.01f) {
            Icon(
                Icons.Default.Star, null, tint = filledColor,
                modifier = Modifier.fillMaxSize().drawWithContent {
                    val level = this.size.height * (1f - fill)
                    val amp = this.size.height * 0.10f *
                        (fill * (1f - fill) * 4f).coerceIn(0f, 1f)
                    val wave = Path().apply {
                        moveTo(0f, level)
                        cubicTo(
                            this@drawWithContent.size.width * 0.3f, level - amp,
                            this@drawWithContent.size.width * 0.7f, level + amp,
                            this@drawWithContent.size.width, level
                        )
                        lineTo(
                            this@drawWithContent.size.width,
                            this@drawWithContent.size.height
                        )
                        lineTo(0f, this@drawWithContent.size.height)
                        close()
                    }
                    clipPath(wave) { this@drawWithContent.drawContent() }
                }
            )
        }
    }
}

/**
 * Hold to confirm: press-and-hold fills the pill before the
 * destructive action fires; releasing early cancels and the fill
 * drains. The fill is functional feedback, so it runs even with
 * animations off. Long-press is exposed as the accessible action.
 */
@Composable
fun TcHoldToConfirmButton(
    label: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    holdMillis: Int = 900
) {
    var progress by remember { mutableFloatStateOf(0f) }
    var fired by remember { mutableStateOf(false) }
    var job by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val currentConfirm by rememberUpdatedState(onConfirm)
    Box(
        modifier.height(44.dp).widthIn(min = 164.dp).clip(CircleShape)
            .background(TcRed.copy(alpha = 0.12f))
            .drawBehind {
                drawRect(
                    color = TcRed.copy(alpha = 0.24f),
                    size = Size(size.width * progress, size.height)
                )
            }
            .pointerInput(holdMillis) {
                detectTapGestures(onPress = {
                    fired = false
                    job?.cancel()
                    job = scope.launch {
                        animate(
                            initialValue = 0f, targetValue = 1f,
                            animationSpec = tween(
                                holdMillis, easing = LinearEasing
                            )
                        ) { value, _ -> progress = value }
                        fired = true
                        currentConfirm()
                    }
                    tryAwaitRelease()
                    if (!fired) {
                        job?.cancel()
                        scope.launch {
                            animate(
                                initialValue = progress, targetValue = 0f,
                                animationSpec = tween(180, easing = TcEase)
                            ) { value, _ -> progress = value }
                        }
                    }
                })
            }
            .semantics {
                contentDescription = "$label. Press and hold to confirm."
                role = Role.Button
                onLongClick(label) { currentConfirm(); true }
            }
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            if (progress > 0.02f && progress < 1f) {
                "Keep holding\u2026"
            } else label,
            color = Color(0xFFB3261E), fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp, maxLines = 1
        )
    }
}

// ------------------------------------------------------------------ logo

/**
 * TeleCloud logo tile: Rafsan's exact artwork
 * (res/drawable-nodpi/telecloud_logo.webp, lossless WebP regenerated
 * from his 1600x1600 master, decoded pixels identical). Every call
 * site renders the asset; there is no drawn approximation. Corner
 * radius is 24% of the tile, like the UI file img.logoic. Pass
 * [bitmap] only when the caller already decoded the same asset.
 */
@Composable
fun TeleCloudLogo(
    modifier: Modifier = Modifier.size(48.dp),
    bitmap: ImageBitmap? = null,
    cornerPercent: Int = 24,
    cornerRadius: Dp? = null
) {
    val shape = if (cornerRadius != null) {
        RoundedCornerShape(cornerRadius)
    } else {
        RoundedCornerShape(percent = cornerPercent)
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap, contentDescription = "TeleCloud logo",
            modifier = modifier.clip(shape), contentScale = ContentScale.Crop
        )
    } else {
        Image(
            painter = painterResource(R.drawable.telecloud_logo),
            contentDescription = "TeleCloud logo",
            modifier = modifier.clip(shape), contentScale = ContentScale.Crop
        )
    }
}

/**
 * Opening splash: black background, small centred 80dp logo, scale and
 * fade in over 450ms, hold (total about 1.25s), fade out over 500ms,
 * then [onFinished]. Animations off / reduced motion: short 150ms hold,
 * no scale, 150ms hold then the same 500ms fade. Splash lives in MainActivity's flow, so
 * the coordinator wires this in front of onboarding/home, for example:
 * `var showSplash by remember { mutableStateOf(true) }` and
 * `if (showSplash) TcSplashScreen { showSplash = false }`.
 */
@Composable
fun TcSplashScreen(
    modifier: Modifier = Modifier,
    logoBitmap: ImageBitmap? = null,
    animationsEnabled: Boolean? = null,
    onFinished: () -> Unit
) {
    val animations = animationsEnabled ?: LocalTcAnimationsEnabled.current
    var entered by remember(animations) { mutableStateOf(!animations) }
    var leaving by remember { mutableStateOf(false) }
    LaunchedEffect(animations) {
        if (!animations) {
            delay(150)
            leaving = true
            delay(500)
            onFinished()
            return@LaunchedEffect
        }
        entered = true
        delay(1250)
        leaving = true
        delay(500)
        onFinished()
    }
    val logoScale by animateFloatAsState(
        if (entered) 1f else 0.92f,
        tween(if (animations) 450 else 0, easing = TcEase), label = "splashScale"
    )
    val logoAlpha by animateFloatAsState(
        if (entered) 1f else 0f,
        tween(if (animations) 450 else 0, easing = TcEase), label = "splashAlpha"
    )
    val screenAlpha by animateFloatAsState(
        if (leaving) 0f else 1f,
        tween(500, easing = TcEase), label = "splashFadeOut"
    )
    Box(
        modifier.fillMaxSize()
            .graphicsLayer { alpha = screenAlpha }
            .background(TcSplashBlack),
        contentAlignment = Alignment.Center
    ) {
        TeleCloudLogo(
            modifier = Modifier.size(80.dp).graphicsLayer {
                scaleX = logoScale; scaleY = logoScale; alpha = logoAlpha
            }.shadow(
                // UI file splash: drop-shadow(0 14px 30px rgba(47,155,232,.32)),
                // radius 22px on the 80px logo.
                elevation = 18.dp, shape = RoundedCornerShape(22.dp),
                ambientColor = TcSky.copy(alpha = 0.32f),
                spotColor = TcSky.copy(alpha = 0.32f)
            ),
            bitmap = logoBitmap,
            cornerRadius = 22.dp
        )
    }
}

// -------------------------------------------------------------- headings

@Composable
fun HandHeading(text: String, modifier: Modifier = Modifier, size: Int = 30) {
    val palette = tcCurrentPalette()
    Text(
        text, modifier = modifier, fontFamily = TcFontFamily,
        fontWeight = FontWeight.ExtraBold, fontSize = size.sp, color = palette.ink,
        lineHeight = (size * 1.14f).sp, letterSpacing = (-size * 0.02f).sp
    )
}

@Composable
fun SectionLabel(text: String) {
    val palette = tcCurrentPalette()
    Text(
        text, color = palette.ink, fontSize = 18.sp,
        fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.36).sp,
        modifier = Modifier.padding(start = 2.dp, top = 18.dp, bottom = 10.dp)
    )
}

// ----------------------------------------------------------------- cards

/**
 * Frosted glass card, 27dp radius, neumorphic dual shadow. Pressable
 * when [onClick] is given (scale 0.965, inset well).
 *
 * [backdropBlur] opts this one card into the true backdrop blur of
 * BackdropBlur.kt (API 31+, translucent fallback below). The UI file
 * FINAL cascade (HTML 2580-2591) keeps blur on floating layers only
 * (nav, dialog, sheet, mini, toast) and in-flow cards/rows on the
 * glass fill with no blur layer, so the default false is the HTML
 * look. Turn it on only for a static hero card that floats over
 * colour; never for scrolling list items (each blurred card records
 * its own crop layer, and an in-flow card sits inside the backdrop
 * source, so its blur feeds on the previous frame). Sectors that
 * want the floating treatment should prefer [TcFloatingGlassBox].
 */
@Composable
fun TcGlassCard(
    modifier: Modifier = Modifier,
    radius: Dp = TcCardRadius,
    strong: Boolean = false,
    dark: Boolean? = null,
    onClick: (() -> Unit)? = null,
    backdropBlur: Boolean = false,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(radius)
    val palette = tcPalette(dark ?: LocalTcDarkTheme.current)
    val clearFill = if (backdropBlur) {
        listOf(Color.Transparent, Color.Transparent)
    } else null
    val m = if (onClick != null) {
        modifier.tcPressableGlass(
            shape, onClick, dark = dark, strong = strong,
            pressedScale = 0.965f, fillColors = clearFill
        )
    } else {
        modifier.tcGlassSurface(shape, dark = dark, strong = strong, fillColors = clearFill)
    }
    Box(m) {
        if (backdropBlur) {
            TcBackdropBlurLayer(
                shape = shape,
                fillColors = if (strong) palette.glassStrong else palette.glass,
                fallbackFillColors = if (palette.dark) {
                    listOf(
                        Color(0xFF344256).copy(alpha = 0.94f),
                        Color(0xFF182130).copy(alpha = 0.96f)
                    )
                } else {
                    listOf(
                        Color.White.copy(alpha = 0.94f),
                        Color.White.copy(alpha = 0.90f)
                    )
                },
                modifier = Modifier.matchParentSize(),
                blurRadius = if (strong) 14.dp else 10.dp,
                saturation = if (strong) 1.5f else 1.4f,
                dark = dark
            )
        }
        content()
    }
}

/**
 * Shared floating glass surface for sectors: true backdrop blur
 * (API 31+, near-opaque translucent fallback below) plus the glass
 * fill, border and neumorphic shadow, with [content] drawn sharp on
 * top. Use for floating layers the UI file blurs (toast, mini
 * player, floating bars/sheets in-window); in-flow cards stay on
 * [TcGlassCard] without blur, exactly like the HTML final cascade.
 * The host must sit outside the tcBackdropSource container (like the
 * bottom nav) for a clean one-pass blur.
 */
@Composable
fun TcFloatingGlassBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(TcCardRadius),
    strong: Boolean = false,
    darkSurface: Boolean = false,
    dark: Boolean? = null,
    content: @Composable () -> Unit
) {
    val palette = tcPalette(dark ?: LocalTcDarkTheme.current)
    Box(
        modifier.tcGlassSurface(
            shape, dark = dark, strong = strong, darkSurface = darkSurface,
            fillColors = listOf(Color.Transparent, Color.Transparent)
        )
    ) {
        TcBackdropBlurLayer(
            shape = shape,
            fillColors = when {
                darkSurface -> palette.darkGlass
                strong -> palette.glassStrong
                else -> palette.glass
            },
            fallbackFillColors = when {
                darkSurface -> listOf(
                    Color(0xFF181F29).copy(alpha = 0.97f),
                    Color(0xFF181F29).copy(alpha = 0.97f)
                )
                palette.dark -> listOf(
                    Color(0xFF344256).copy(alpha = 0.94f),
                    Color(0xFF182130).copy(alpha = 0.96f)
                )
                else -> listOf(
                    Color.White.copy(alpha = 0.94f),
                    Color.White.copy(alpha = 0.90f)
                )
            },
            modifier = Modifier.matchParentSize(),
            blurRadius = if (strong || darkSurface) 14.dp else 10.dp,
            saturation = if (strong || darkSurface) 1.5f else 1.4f,
            dark = dark
        )
        content()
    }
}

/** Dark glass card (storage / connected / summary), 27dp radius. */
@Composable
fun TcDarkGlassCard(
    modifier: Modifier = Modifier,
    radius: Dp = TcDarkCardRadius,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val palette = tcCurrentPalette()
    val shape = RoundedCornerShape(radius)
    val m = if (onClick != null) {
        modifier.tcPressableGlass(
            shape, onClick, fillColors = palette.darkGlass,
            borderColor = palette.darkLine, pressedScale = 0.982f
        )
    } else {
        modifier.tcGlassSurface(
            shape, fillColors = palette.darkGlass, borderColor = palette.darkLine
        )
    }
    Box(m) { content() }
}

@Composable
fun WhiteCard(
    modifier: Modifier = Modifier, onClick: (() -> Unit)? = null,
    radius: Dp = TcCardRadius, content: @Composable () -> Unit
) {
    TcGlassCard(modifier = modifier, radius = radius, onClick = onClick, content = content)
}

@Composable
fun LoadingState(label: String) {
    val palette = tcCurrentPalette()
    Column(
        Modifier.fillMaxWidth().padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator(
            color = if (palette.dark) Color.White else TcInk,
            trackColor = if (palette.dark) {
                Color.White.copy(alpha = 0.22f)
            } else Color(0xFFDBE2EA),
            modifier = Modifier.size(54.dp), strokeWidth = 5.dp
        )
        Spacer(Modifier.height(20.dp))
        Text(label, color = palette.muted, fontSize = 15.sp)
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, subtitle: String) {
    val palette = tcCurrentPalette()
    Column(
        Modifier.fillMaxWidth().padding(vertical = 42.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(80.dp).tcGlassSurface(
                CircleShape,
                borderColor = if (palette.dark) null
                else Color(0xFF12171B).copy(alpha = 0.13f)
            ),
            contentAlignment = Alignment.Center
        ) { Icon(icon, null, tint = palette.ink, modifier = Modifier.size(30.dp)) }
        Spacer(Modifier.height(16.dp))
        HandHeading(title, size = 20)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, color = palette.muted, fontSize = 15.sp, lineHeight = 21.sp, textAlign = TextAlign.Center)
    }
}

// ----------------------------------------------------------------- pills

/** Black circle button (white circle in dark theme), press scale 0.90. */
@Composable
fun BlackCircleButton(
    icon: ImageVector, description: String, onClick: () -> Unit,
    modifier: Modifier = Modifier, size: Int = 42, enabled: Boolean = true,
    iconSize: Int? = null, iconShiftOnPress: Boolean = false,
    pressDurationMs: Int = 160
) {
    val palette = tcCurrentPalette()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val animationsEnabled = LocalTcAnimationsEnabled.current
    val iconShift by animateDpAsState(
        if (pressed && animationsEnabled && iconShiftOnPress) 3.dp else 0.dp,
        tween(if (animationsEnabled) 180 else 0, easing = TcEase), label = "circleIconShift"
    )
    Box(
        modifier.size(size.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.35f }
            .tcPressableGlass(
                CircleShape, onClick, enabled = enabled,
                darkSurface = true, small = true, pressedScale = 0.90f,
                interactionSource = interaction,
                pressDurationMs = pressDurationMs
            )
            .semantics { contentDescription = description; role = Role.Button },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon, null, tint = palette.selectedFg,
            modifier = Modifier.offset(x = iconShift)
                .size((iconSize ?: (size / 2)).dp)
        )
    }
}

/** White glass circle button with ink icon (back / close on light glass). */
@Composable
fun TcWhiteCircleButton(
    icon: ImageVector, description: String, onClick: () -> Unit,
    modifier: Modifier = Modifier, size: Int = 42, enabled: Boolean = true
) {
    val palette = tcCurrentPalette()
    Box(
        modifier.size(size.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.35f }
            .tcPressableGlass(
                CircleShape, onClick, enabled = enabled,
                strong = true, small = true, pressedScale = 0.90f
            )
            .semantics { contentDescription = description; role = Role.Button },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, null, tint = palette.ink, modifier = Modifier.size((size / 2).dp))
    }
}

/**
 * Primary action pill with arrow badge. The UI file centres the
 * text+badge group (gap 16) instead of pushing the badge to the edge:
 * the Telegram landing pill final is 52dp high with a 36dp badge and
 * 18dp icon at 16.5px; the home Connect pill is the 52dp / 36dp /
 * 18dp / 15px variant (see [TcConnectPill]). Black with white badge
 * in light theme, white with black badge in dark theme. Badge nudges
 * right while pressed; press scale 0.965.
 */
@Composable
fun TcActionPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    badgeIcon: ImageVector = Icons.Default.ArrowForward,
    showBadge: Boolean = true,
    fontSize: Float = 16.5f,
    height: Dp = 52.dp,
    badgeSize: Dp = 36.dp,
    badgeIconSize: Dp = 18.dp,
    gap: Dp = 16.dp,
    spaceBetween: Boolean = false
) {
    val palette = tcCurrentPalette()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val animationsEnabled = LocalTcAnimationsEnabled.current
    val scale by animateFloatAsState(
        if (pressed && animationsEnabled && enabled) 0.965f else 1f,
        tween(if (animationsEnabled) 160 else 0, easing = TcEase), label = "actionPillScale"
    )
    val badgeShift by animateDpAsState(
        if (pressed && animationsEnabled) 3.dp else 0.dp,
        tween(if (animationsEnabled) 180 else 0, easing = TcEase), label = "actionBadgeShift"
    )
    Box(
        modifier.height(height)
            .then(
                if (enabled) Modifier.tcGlassSurface(
                    CircleShape, pressed = pressed, darkSurface = true, small = true
                ) else Modifier.tcGlassSurface(
                    CircleShape,
                    fillColors = if (palette.dark) {
                        listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.10f))
                    } else {
                        listOf(Color.White.copy(alpha = 0.42f), Color.White.copy(alpha = 0.42f))
                    },
                    shadowScale = 0f
                )
            )
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clickable(
                interactionSource = interaction, indication = null, enabled = enabled
            ) { onClick() }
            .padding(start = if (spaceBetween) 20.dp else 12.dp, end = if (spaceBetween) 8.dp else 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = if (spaceBetween) Modifier.fillMaxWidth() else Modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (spaceBetween) Arrangement.SpaceBetween else Arrangement.Center
        ) {
            Text(
                text,
                color = if (enabled) palette.selectedFg else palette.faint,
                fontSize = fontSize.sp, fontWeight = FontWeight.SemiBold,
                letterSpacing = (-fontSize * 0.01f).sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            if (showBadge) {
                if (!spaceBetween) Spacer(Modifier.width(gap))
                Box(
                    Modifier.offset(x = badgeShift).size(badgeSize).clip(CircleShape)
                        .background(if (enabled) palette.selectedBadge else Color.White.copy(alpha = 0.6f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        badgeIcon, null,
                        tint = if (enabled) palette.selectedBadgeFg else palette.faint,
                        modifier = Modifier.size(badgeIconSize)
                    )
                }
            }
        }
    }
}

/** Home Connect pill: 52dp, space-between, 36dp badge (UI file final). */
@Composable
fun TcConnectPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) = TcActionPill(
    text, onClick, modifier, enabled, fontSize = 15.5f,
    height = 52.dp, badgeSize = 36.dp, badgeIconSize = 18.dp,
    spaceBetween = true
)

/** Plain primary pill (no badge), UI file .blackpill 18px, press
 *  scale 0.965 (HTML .blackpill:active). [white] is the glass-white variant used on dark cards.
 *  [cornerRadius] 18dp + height 56dp + fontSize 16.5f is the phone
 *  Send code button, whose disabled fill is #ccd4de / #7c8794.
 *  Button to progress (micro_button_to_progress): [loading] morphs
 *  the label into an in-place spinner at the same height/shape and
 *  blocks clicks, driven only by real async state at the call site;
 *  it never shows success by itself. */
@Composable
fun TcBlackPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    white: Boolean = false,
    fontSize: Float = 16f,
    height: Dp = 52.dp,
    cornerRadius: Dp = 999.dp,
    loading: Boolean = false
) {
    val palette = tcCurrentPalette()
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier.height(height)
            .then(
                if (loading) Modifier.tcGlassSurface(
                    shape, darkSurface = !white, strong = white, small = true
                ) else if (enabled) Modifier.tcPressableGlass(
                    shape, onClick, enabled = true,
                    darkSurface = !white, strong = white, small = true, pressedScale = 0.965f
                ) else Modifier.tcGlassSurface(
                    shape, small = true, shadowScale = 0f,
                    fillColors = if (cornerRadius < 999.dp) {
                        listOf(Color(0xFFCCD4DE), Color(0xFFCCD4DE))
                    } else {
                        listOf(
                            Color.White.copy(alpha = 0.42f),
                            Color.White.copy(alpha = 0.42f)
                        )
                    },
                    borderColor = if (cornerRadius < 999.dp) {
                        Color.Transparent
                    } else palette.glassLine
                )
            )
            .padding(horizontal = 22.dp),
        contentAlignment = Alignment.Center
    ) {
        val fg = when {
            loading && white -> palette.ink
            loading -> palette.selectedFg
            !enabled && cornerRadius < 999.dp -> Color(0xFF7C8794)
            !enabled -> Color(0xFF5D6B7A)
            white -> palette.ink
            else -> palette.selectedFg
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (loading) {
                CircularProgressIndicator(
                    color = fg,
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    trackColor = fg.copy(alpha = 0.35f)
                )
                Spacer(Modifier.width(10.dp))
            }
            Text(
                text,
                color = fg,
                fontSize = fontSize.sp, fontWeight = FontWeight.SemiBold,
                letterSpacing = (-fontSize * 0.01f).sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Filter chip: glass when off, black pill when on (white in dark). */
@Composable
fun PillChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val palette = tcCurrentPalette()
    val animationsEnabled = LocalTcAnimationsEnabled.current
    // UI file chip/button: background-color, color and border all
    // transition .2s --ease; nothing snaps on select.
    val chipTween = tween<Color>(if (animationsEnabled) 200 else 0, easing = TcEase)
    val fg by animateColorAsState(
        if (selected) palette.selectedFg else palette.ink, chipTween, label = "chipFg"
    )
    val fillTop by animateColorAsState(
        if (selected) palette.selected[0] else palette.glass[0], chipTween, label = "chipFillTop"
    )
    val fillBottom by animateColorAsState(
        if (selected) palette.selected[1] else palette.glass[1], chipTween, label = "chipFillBottom"
    )
    val chipBorder by animateColorAsState(
        if (selected) {
            if (palette.dark) Color.White.copy(alpha = 0.95f) else palette.darkLine
        } else palette.glassLine,
        chipTween, label = "chipBorder"
    )
    Box(
        Modifier.height(37.dp)
            .tcPressableGlass(
                CircleShape, onClick, darkSurface = selected, small = true,
                pressedScale = 0.94f,
                fillColors = listOf(fillTop, fillBottom), borderColor = chipBorder
            )
            .padding(horizontal = 15.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = fg, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/**
 * Equal-size pill group: every pill gets the same width and height,
 * even gaps, labels centred. Use for onboarding chips (36dp), filter
 * rows and option groups instead of hand-sized chips.
 */
@Composable
fun TcEqualPillGroup(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 36.dp,
    gap: Dp = 6.dp,
    fontSize: Int = 13,
    enabled: Boolean = true,
    fontSizeSp: Float? = null
) {
    val palette = tcCurrentPalette()
    Row(
        modifier, horizontalArrangement = Arrangement.spacedBy(gap),
        verticalAlignment = Alignment.CenterVertically
    ) {
        labels.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            // UI file .ob-chips .chip: background-color/color .28s
            // --ease, press transform .16s (tcPressableGlass).
            val animationsEnabled = LocalTcAnimationsEnabled.current
            val pillTween = tween<Color>(
                if (animationsEnabled) 280 else 0, easing = TcEase
            )
            val pillFg by animateColorAsState(
                if (selected) palette.selectedFg else palette.ink,
                pillTween, label = "equalPillFg"
            )
            val pillFillTop by animateColorAsState(
                if (selected) palette.selected[0] else palette.glass[0],
                pillTween, label = "equalPillFillTop"
            )
            val pillFillBottom by animateColorAsState(
                if (selected) palette.selected[1] else palette.glass[1],
                pillTween, label = "equalPillFillBottom"
            )
            val pillBorder by animateColorAsState(
                if (selected) {
                    if (palette.dark) Color.White.copy(alpha = 0.95f) else palette.darkLine
                } else palette.glassLine,
                pillTween, label = "equalPillBorder"
            )
            Box(
                Modifier.weight(1f).height(height)
                    .tcPressableGlass(
                        CircleShape, { onSelect(index) }, enabled = enabled,
                        darkSurface = selected, small = true, pressedScale = 0.94f,
                        fillColors = listOf(pillFillTop, pillFillBottom),
                        borderColor = pillBorder
                    )
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    color = pillFg,
                    fontSize = (fontSizeSp ?: fontSize.toFloat()).sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

/** Segmented tabs: inset glass track, equal buttons, black selected. */
@Composable
fun TcSegmentedTabs(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = tcCurrentPalette()
    Row(
        modifier.height(48.dp)
            .tcGlassSurface(CircleShape, pressed = true, small = true)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        labels.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            // UI file .segtabs button: transition .25s; the selected
            // surface fades in/out instead of snapping.
            val animationsEnabled = LocalTcAnimationsEnabled.current
            val segTween = tween<Color>(
                if (animationsEnabled) 250 else 0, easing = TcEase
            )
            val segFg by animateColorAsState(
                if (selected) palette.selectedFg else palette.navUnselected,
                segTween, label = "segFg"
            )
            val segFillTop by animateColorAsState(
                if (selected) palette.selected[0] else Color.Transparent,
                segTween, label = "segFillTop"
            )
            val segFillBottom by animateColorAsState(
                if (selected) palette.selected[1] else Color.Transparent,
                segTween, label = "segFillBottom"
            )
            Box(
                Modifier.weight(1f).fillMaxHeight()
                    .tcPressableGlass(
                        CircleShape, { onSelect(index) },
                        darkSurface = selected, small = true, pressedScale = 1f,
                        fillColors = listOf(segFillTop, segFillBottom),
                        borderColor = Color.Transparent,
                        shadowScale = if (selected) 1f else 0f
                    )
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    color = segFg,
                    fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** Search pill: 52dp glass-strong (UI file .searchpill computed
 *  height 52, padding 14 18, font 15 weight 500), dark slate icon. */
@Composable
fun TcSearchPill(
    text: String,
    modifier: Modifier = Modifier,
    placeholder: Boolean = true,
    onClick: (() -> Unit)? = null
) {
    val palette = tcCurrentPalette()
    // Search expand: on press the pill grows from its own anchor
    // (scale only, layout size unchanged) and the icon nudges in,
    // settling back on release; instant with animations off.
    val animationsEnabled = LocalTcAnimationsEnabled.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val expand by animateFloatAsState(
        if (pressed && animationsEnabled && onClick != null) 1f else 0f,
        tween(if (animationsEnabled) 220 else 0, easing = TcSpringEasing),
        label = "searchExpand"
    )
    var m = modifier.height(52.dp)
        .graphicsLayer {
            scaleX = 1f + 0.008f * expand
            scaleY = 1f + 0.06f * expand
        }
        .tcGlassSurface(CircleShape, strong = true, small = true)
    if (onClick != null) {
        m = m.clickable(
            interactionSource = interaction,
            indication = null
        ) { onClick() }
    }
    Row(
        m.padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Default.Search, null,
            tint = if (palette.dark) Color(0xFFEEF3FA) else Color(0xFF2C3642),
            modifier = Modifier.size(22.dp).graphicsLayer {
                translationX = expand * 3.dp.toPx()
            }
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text,
            color = if (placeholder) palette.muted else palette.ink,
            fontSize = 15.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

/** Toggle switch: 50x30 inset track, 24dp knob, black on (white in dark). */
@Composable
fun TcSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    width: Dp = 50.dp,
    height: Dp = 30.dp,
    knobSize: Dp = 24.dp
) {
    val palette = tcCurrentPalette()
    val animationsEnabled = LocalTcAnimationsEnabled.current
    val knobX by animateDpAsState(
        if (checked) width - knobSize - 3.dp else 2.dp,
        tween(if (animationsEnabled) 300 else 0, easing = TcSpringEasing),
        label = "switchKnob"
    )
    // Toggle squash: the knob stretches along its travel and
    // squashes vertically as it slides, then settles with a soft
    // spring. State still reads from position/track, not colour
    // alone; no squash with animations off.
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
    // UI file .switch: background-color .25s --ease, knob left .3s
    // --spring (above). Track colour fades, never snaps.
    val switchTween = tween<Color>(if (animationsEnabled) 250 else 0, easing = TcEase)
    val offTrack = Color(0xFF94A3B6).copy(alpha = if (palette.dark) 0.35f else 0.60f)
    val trackTop by animateColorAsState(
        if (checked) palette.selected[0] else offTrack, switchTween, label = "switchTrackTop"
    )
    val trackBottom by animateColorAsState(
        if (checked) palette.selected[1] else offTrack, switchTween, label = "switchTrackBottom"
    )
    Box(
        modifier.size(width = width, height = height)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .tcGlassSurface(
                CircleShape, darkSurface = checked, pressed = true, small = true,
                fillColors = listOf(trackTop, trackBottom),
                // UI file switch off: border rgba(18,23,27,.16) light.
                borderColor = if (!checked && !palette.dark) {
                    Color(0xFF12171B).copy(alpha = 0.16f)
                } else null
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null, enabled = enabled
            ) { onCheckedChange(!checked) }
    ) {
        Box(
            Modifier.offset(x = knobX, y = 2.dp).size(knobSize)
                .graphicsLayer {
                    scaleX = 1f + 0.24f * squash.value
                    scaleY = 1f - 0.16f * squash.value
                    // Stretch inward so the knob never leaves the track.
                    transformOrigin = TransformOrigin(
                        if (checked) 1f else 0f, 0.5f
                    )
                }
                .shadow(3.dp, CircleShape)
                .clip(CircleShape)
                .background(
                    if (checked && palette.dark) TcInk else Color.White
                )
                .border(1.dp, Color(0xFF12171B).copy(alpha = 0.14f), CircleShape)
        )
    }
}

// ------------------------------------------------------------ bottom nav

/**
 * Bottom-nav geometry, UI file FINAL cascade (later overrides win):
 * height 64, padding 6, gap 3, side/bottom margin 12, pill height 52
 * (HTML 1610-1615 "reference height", 2108 navpill top 6 h52). The
 * early h74/padding8/flex1.85 rule (HTML 419-433) is superseded; do
 * not "restore" it. MainActivity must place the nav with
 * [margin] on start/end/bottom and overlay it on the content.
 */
object TcBottomNavGeometry {
    val height = 64.dp
    val padding = 6.dp
    val gap = 3.dp
    val margin = 12.dp
    val pillHeight = 52.dp
    val iconSize = 22.dp
    val planeIconSize = 25.dp
    const val selectedFlex = 1.75f
    const val labelMaxWidthDp = 92f
}

data class TcNavItem(
    val label: String,
    val icon: ImageVector,
    val showDot: Boolean = false,
    val isCentre: Boolean = false
)

/**
 * Floating glass bottom navigation, UI file #bottomNav FINAL
 * cascade: 64dp high, padding 6, gap 3, white glass blur 14
 * saturate 1.5, border rgba(255,255,255,.9) (see
 * [TcBottomNavGeometry]; early h74 rule is superseded). Buttons
 * flex 1, selected flex 1.75 (460ms cubic-bezier(.32,.9,.26,1.05))
 * with the ink pill and its 14.5px label revealed by animated
 * max-width (400ms) and opacity (300ms). Icon 22dp, centre plane
 * 25dp and never a label; its selected state is the 52dp sliding
 * pill as a circle, with the green 9dp dot on the plane only when
 * connected. Press scale 0.93. Place overlaying content with 12dp
 * side/bottom margins.
 * [iconsOnly] is the UI file tg-icons mode on the telegram/phone
 * screens: no label ever expands. Place over the content; hide it on NO_NAV screens (onboarding,
 * primer, code, twofa, nowplaying, viewer, docviewer) at the call
 * site, see [TcOverlayBack].
 */
@Composable
fun TcFloatingBottomNav(
    items: List<TcNavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    iconsOnly: Boolean = false
) {
    val palette = tcCurrentPalette()
    val animationsEnabled = LocalTcAnimationsEnabled.current
    val weights = items.mapIndexed { index, item ->
        val target = if (index == selectedIndex && !item.isCentre && !iconsOnly) TcBottomNavGeometry.selectedFlex else 1f
        val animated by animateFloatAsState(
            target,
            tween(
                if (animationsEnabled) 460 else 0,
                easing = CubicBezierEasing(0.32f, 0.9f, 0.26f, 1.05f)
            ),
            label = "navWeight"
        )
        animated
    }
    // UI file final nav: flex .46s cubic-bezier(.32,.9,.26,1.05)
    // (weights above), label max-width .4s cubic-bezier(.32,.9,.26,1)
    // with opacity .3s --ease, button colour .28s --ease.
    val labelProgress = items.mapIndexed { index, item ->
        val target = if (index == selectedIndex && !item.isCentre && !iconsOnly) 1f else 0f
        val animated by animateFloatAsState(
            target,
            tween(
                if (animationsEnabled) 400 else 0,
                easing = CubicBezierEasing(0.32f, 0.9f, 0.26f, 1f)
            ),
            label = "navLabel"
        )
        animated
    }
    val labelAlpha = items.mapIndexed { index, item ->
        val target = if (index == selectedIndex && !item.isCentre && !iconsOnly) 1f else 0f
        val animated by animateFloatAsState(
            target,
            tween(if (animationsEnabled) 300 else 0, easing = TcEase),
            label = "navLabelAlpha"
        )
        animated
    }
    val iconTints = items.mapIndexed { index, item ->
        val selected = index == selectedIndex
        val animated by animateColorAsState(
            when {
                selected -> palette.selectedFg
                item.isCentre && !palette.dark -> TcInk
                else -> palette.navUnselected
            },
            tween(if (animationsEnabled) 280 else 0, easing = TcEase),
            label = "navIconTint"
        )
        animated
    }
    val navBorder = if (palette.dark) {
        Color.White.copy(alpha = 0.22f)
    } else Color.White.copy(alpha = 0.90f)
    Box(
        modifier.fillMaxWidth().height(TcBottomNavGeometry.height)
            .tcGlassSurface(
                CircleShape,
                fillColors = listOf(Color.Transparent, Color.Transparent),
                borderColor = navBorder
            )
    ) {
        // True backdrop blur of the content scrolling underneath plus
        // the glass fill, background layer only. Falls back to the
        // near-opaque fill below API 31 or before the backdrop source
        // is wired in MainActivity.
        TcBackdropBlurLayer(
            shape = CircleShape,
            fillColors = palette.navGlass,
            fallbackFillColors = if (palette.dark) {
                listOf(
                    Color(0xFF344256).copy(alpha = 0.92f),
                    Color(0xFF141C2A).copy(alpha = 0.96f)
                )
            } else {
                listOf(
                    Color(0xFFFCFEFB).copy(alpha = 0.94f),
                    Color(0xFFFCFEFB).copy(alpha = 0.94f)
                )
            },
            modifier = Modifier.matchParentSize(),
            blurRadius = 14.dp,
            saturation = 1.5f
        )
        Box(Modifier.matchParentSize().border(1.dp, navBorder, CircleShape))
        BoxWithConstraints(Modifier.fillMaxSize().padding(TcBottomNavGeometry.padding)) {
            val gap = TcBottomNavGeometry.gap
            val slotsWidth = maxWidth - gap * (items.size - 1).coerceAtLeast(0)
            val totalWeight = weights.sum().coerceAtLeast(0.01f)
            var pillX = 0.dp
            var pillWidth = TcBottomNavGeometry.pillHeight
            items.forEachIndexed { index, item ->
                val slot = slotsWidth * (weights[index] / totalWeight)
                if (index == selectedIndex) {
                    if (item.isCentre) {
                        pillWidth = TcBottomNavGeometry.pillHeight
                        pillX += (slot - pillWidth) / 2
                    } else {
                        pillWidth = slot
                    }
                }
                if (index < selectedIndex) pillX += slot + gap
            }
            // Nav pill gradient, HTML final .navpill: light
            // linear-gradient(165deg,#1d242c,var(--ink)) = #1d242c ->
            // #12171b; dark linear-gradient(165deg,#ffffff,#e9eef4)
            // (palette.selected). Angle was 155deg via darkSurface;
            // 165deg is the HTML value.
            Box(
                Modifier.offset(x = pillX).width(pillWidth).height(TcBottomNavGeometry.pillHeight)
                    .tcGlassSurface(
                        CircleShape, darkSurface = true, small = true,
                        fillColors = if (palette.dark) palette.selected else listOf(
                            Color(0xFF1D242C), TcInk
                        ),
                        gradientAngleDeg = 165f
                    )
            )
            // TeleCloud signature microinteraction: on every tab
            // change a logo-blue ring (TcSky -> TcBlue) flashes around
            // the sliding pill and fades out. No layout change, no
            // extra element in flow; animations off = no ring.
            val ringAlpha = remember { androidx.compose.animation.core.Animatable(0f) }
            LaunchedEffect(selectedIndex, animationsEnabled) {
                if (animationsEnabled) {
                    ringAlpha.snapTo(0.65f)
                    ringAlpha.animateTo(
                        0f, tween(620, easing = TcEase)
                    )
                } else {
                    ringAlpha.snapTo(0f)
                }
            }
            if (ringAlpha.value > 0.01f) {
                Box(
                    Modifier.offset(x = pillX).width(pillWidth)
                        .height(TcBottomNavGeometry.pillHeight)
                        .border(
                            1.5.dp,
                            Brush.horizontalGradient(
                                listOf(
                                    TcSky.copy(alpha = ringAlpha.value),
                                    TcBlue.copy(alpha = ringAlpha.value * 0.25f)
                                )
                            ),
                            CircleShape
                        )
                )
            }
            Row(
                Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEachIndexed { index, item ->
                    val selected = index == selectedIndex
                    Box(
                        Modifier.weight(weights[index]).fillMaxHeight()
                            .pressScaleClick(pressedScale = 0.93f) { onSelect(index) }
                            .semantics {
                                contentDescription = item.label; role = Role.Tab
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Box(contentAlignment = Alignment.TopEnd) {
                                Icon(
                                    item.icon, null,
                                    tint = iconTints[index],
                                    modifier = Modifier.size(
                                        if (item.isCentre) TcBottomNavGeometry.planeIconSize else TcBottomNavGeometry.iconSize
                                    )
                                )
                                if (item.isCentre && item.showDot) {
                                    // UI file final .gdot (HTML
                                    // 2122-2126): shown ONLY when
                                    // connected, green 9px, border
                                    // 2px white; top calc(50%-17px)
                                    // right calc(50%-19px), selected
                                    // top 50%-18 / right 50%-20 with
                                    // transparent border. Offsets are
                                    // from the 25dp plane icon box.
                                    Box(
                                        Modifier.offset(
                                            x = if (selected) 7.5.dp else 6.5.dp,
                                            y = if (selected) (-5.5).dp else (-4.5).dp
                                        )
                                            .size(9.dp).clip(CircleShape)
                                            .background(TcGreen)
                                            .border(
                                                2.dp,
                                                when {
                                                    selected -> Color.Transparent
                                                    palette.dark -> Color(0xFF1C2939)
                                                    else -> Color.White
                                                },
                                                CircleShape
                                            )
                                    )
                                }
                            }
                            if (!item.isCentre && labelProgress[index] > 0.01f) {
                                Spacer(Modifier.width((7f * labelProgress[index]).dp))
                                Box(
                                    Modifier.widthIn(max = (TcBottomNavGeometry.labelMaxWidthDp * labelProgress[index]).dp)
                                        .clip(androidx.compose.ui.graphics.RectangleShape)
                                        .graphicsLayer { alpha = labelAlpha[index] }
                                ) {
                                    Text(
                                        item.label, color = palette.selectedFg,
                                        fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold,
                                        maxLines = 1, overflow = TextOverflow.Clip
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------- PIN

/** PIN dots: 13dp circles gap 12, hollow border 2dp #667585 light /
 *  #aebfd2 dark, filled ink (white in dark) scaled 1.12, .18s. */
@Composable
fun TcPinDots(
    filled: Int,
    modifier: Modifier = Modifier,
    total: Int = 4
) {
    val palette = tcCurrentPalette()
    Row(
        modifier, horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(total) { index ->
            val dotScale by animateFloatAsState(
                if (index < filled) 1.12f else 1f,
                tween(180, easing = TcEase), label = "pinDotScale"
            )
            Box(
                Modifier.size(13.dp)
                    .graphicsLayer { scaleX = dotScale; scaleY = dotScale }
                    .clip(CircleShape)
                    .then(
                        if (index < filled) Modifier.background(palette.ink)
                        else Modifier.border(
                            2.dp,
                            if (palette.dark) Color(0xFFAEBFD2) else Color(0xFF667585),
                            CircleShape
                        )
                    )
            )
        }
    }
}

/**
 * PIN pad: perfect 60dp circles, 12dp gaps, raised slate glass keys
 * with dark digits in light theme, translucent white keys in dark
 * theme; pressed keys sink into the inset well. Layout is 1-9, then
 * empty / 0 / backspace.
 */
@Composable
fun TcPinPad(
    onDigit: (Int) -> Unit,
    onBackspace: () -> Unit,
    modifier: Modifier = Modifier,
    keySize: Dp = 60.dp
) {
    val palette = tcCurrentPalette()
    val keyFill = if (palette.dark) {
        listOf(Color.White.copy(alpha = 0.26f), Color.White.copy(alpha = 0.12f))
    } else {
        listOf(Color.White, Color(0xFFDFE8F1))
    }
    val keyBorder = if (palette.dark) {
        Color.White.copy(alpha = 0.42f)
    } else Color(0xFF12171B).copy(alpha = 0.24f)
    Column(
        modifier, verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val rows = listOf(
            listOf(1, 2, 3), listOf(4, 5, 6), listOf(7, 8, 9), listOf(-2, 0, -1)
        )
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { key ->
                    when {
                        key == -2 -> Spacer(Modifier.size(keySize))
                        key == -1 -> Box(
                            Modifier.size(keySize)
                                .tcPressableGlass(
                                    CircleShape, onBackspace, small = true,
                                    fillColors = keyFill, borderColor = keyBorder,
                                    pressedScale = 0.92f
                                )
                                .semantics {
                                    contentDescription = "Backspace"; role = Role.Button
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Backspace, null,
                                tint = palette.ink, modifier = Modifier.size(22.dp)
                            )
                        }
                        else -> Box(
                            Modifier.size(keySize)
                                .tcPressableGlass(
                                    CircleShape, { onDigit(key) }, small = true,
                                    fillColors = keyFill, borderColor = keyBorder,
                                    pressedScale = 0.92f
                                )
                                .semantics {
                                    contentDescription = key.toString(); role = Role.Button
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                key.toString(), color = palette.ink,
                                fontSize = 22.sp, fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------- file kinds

enum class FileKind(val label: String) {
    Images("Images"), Videos("Videos"), Audio("Audio"), Docs("Docs"),
    Apps("Apps"), Archives("Archives"), Folders("Folders"), Other("Other")
}

fun fileKindOf(name: String?, isDirectory: Boolean): FileKind {
    if (isDirectory) return FileKind.Folders
    return when (name?.substringAfterLast('.', "")?.lowercase()) {
        "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "svg" -> FileKind.Images
        "mp4", "mkv", "mov", "avi", "webm", "3gp" -> FileKind.Videos
        "mp3", "wav", "ogg", "m4a", "flac", "aac" -> FileKind.Audio
        "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "csv", "rtf" -> FileKind.Docs
        "apk", "aab", "xapk" -> FileKind.Apps
        "zip", "rar", "7z", "tar", "gz", "bz2", "xz" -> FileKind.Archives
        else -> FileKind.Other
    }
}

fun fileKindIcon(kind: FileKind, name: String?): ImageVector = when (kind) {
    FileKind.Images -> Icons.Default.Image
    FileKind.Videos -> Icons.Default.Videocam
    FileKind.Audio -> Icons.Default.MusicNote
    FileKind.Docs -> if (name?.endsWith(".pdf", true) == true) Icons.Default.PictureAsPdf else Icons.Default.Description
    FileKind.Apps -> Icons.Default.Android
    FileKind.Archives -> Icons.Default.Archive
    FileKind.Folders -> Icons.Default.Folder
    FileKind.Other -> Icons.Default.InsertDriveFile
}

fun fileKindColor(kind: FileKind): Color = when (kind) {
    FileKind.Images -> Color(0xFF178A4C)
    FileKind.Videos -> Color(0xFF5B3ED6)
    FileKind.Audio -> Color(0xFF0B8577)
    FileKind.Docs -> Color(0xFFD63A36)
    FileKind.Apps -> Color(0xFF2E8B3E)
    FileKind.Archives -> Color(0xFF96690F)
    FileKind.Folders -> Color(0xFFB7791F)
    FileKind.Other -> TcMuted
}

@Composable
fun FileTypeBadge(name: String?, isDirectory: Boolean, size: Int = 42) {
    val kind = fileKindOf(name, isDirectory)
    val palette = tcCurrentPalette()
    Box(
        Modifier.size(size.dp)
            .tcGlassSurface(
                RoundedCornerShape((size * 0.33f).dp), small = true,
                fillColors = listOf(
                    fileKindColor(kind).copy(alpha = if (palette.dark) 0.30f else 0.16f),
                    fileKindColor(kind).copy(alpha = if (palette.dark) 0.20f else 0.10f)
                ),
                borderColor = Color.White.copy(alpha = 0.42f)
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            fileKindIcon(kind, name), null,
            tint = if (palette.dark) Color.White else fileKindColor(kind),
            modifier = Modifier.size((size / 2).dp)
        )
    }
}

fun tcFormatSize(bytes: Long): String = when {
    bytes < 0 -> "Unknown size"
    bytes < 1024 -> "$bytes B"
    bytes < 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f KB", bytes / 1024.0)
    bytes < 1024L * 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    else -> String.format(java.util.Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
}

/** Pastel icon-tile pairs (background, glyph) for tool/library rows. */
private val TcPastelTiles = listOf(
    Color(0xFFE3ECFF) to Color(0xFF2F6FE0),
    Color(0xFFE2F4E9) to Color(0xFF178A4C),
    Color(0xFFFFF1D6) to Color(0xFF96690F),
    Color(0xFFFBE7E2) to Color(0xFFC2432B),
    Color(0xFFECE7FB) to Color(0xFF5B3ED6),
    Color(0xFFDFF3F5) to Color(0xFF14707E),
    Color(0xFFFBEAF2) to Color(0xFFA93A68),
    Color(0xFFEAF3E2) to Color(0xFF4A752E)
)

@Composable
fun ToolRowContent(icon: ImageVector, title: String, subtitle: String, trailing: @Composable () -> Unit = {}) {
    val palette = tcCurrentPalette()
    val (tileBg, tileFg) = TcPastelTiles[(title.hashCode() and Int.MAX_VALUE) % TcPastelTiles.size]
    Row(
        Modifier.fillMaxWidth().heightIn(min = 62.dp)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(42.dp)
                .tcGlassSurface(
                    RoundedCornerShape(14.dp), small = true,
                    fillColors = listOf(
                        tileBg.copy(alpha = if (palette.dark) 0.35f else 0.85f),
                        tileBg.copy(alpha = if (palette.dark) 0.22f else 0.60f)
                    ),
                    borderColor = if (palette.dark) {
                        Color.White.copy(alpha = 0.16f)
                    } else Color(0xFF12171B).copy(alpha = 0.13f)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon, null,
                tint = if (palette.dark) Color.White else tileFg,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = palette.ink)
            Text(subtitle, fontSize = 12.5.sp, color = palette.muted, lineHeight = 17.8.sp)
        }
        trailing()
    }
}

// ----------------------------------------------------------- bottom sheet

/** CSS `ease` keyword curve, used by the UI file scrim fadein. */
val TcCssEase = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)

/**
 * Custom bottom sheet, UI file `.sheet` + `.scrim` final cascade,
 * replacing Material ModalBottomSheet (whose slide/scrim timing and
 * drag physics do not match the UI file):
 * - sheet slides translateY(105%) -> 0 in 440ms `--ease`
 *   (sheet-in, HTML 454-455, duration overridden HTML 577); the sheet
 *   itself does not fade, the scrim fades in 280ms CSS ease
 *   (HTML 438-439). Closing is instant, exactly like the UI file
 *   closeOverlays removing `.show` (no exit animation in HTML).
 * - scrim rgba(18,24,34,.54), no backdrop blur (HTML 716, 2588);
 *   tap scrim dismisses.
 * - sheet: top radius 29, padding 12/20/23+safe-area, max-height
 *   82%, glass-strong fill with true backdrop blur 14 saturate 1.5
 *   behind it (HTML 717, 1837, 2582), border glass-line, grab
 *   46x5 radius 99 rgba(18,23,27,.22) with 16 below it (HTML 456,
 *   719). Dark theme uses the dark glass-strong palette.
 * - swipe down on the grab header follows the finger; release past
 *   72dp dismisses, otherwise it snaps back (HTML 5117-5132; HTML
 *   grab zone is the top 58px, here the 21dp grab header (grab 5 + margin 16) so sheet
 *   content stays tappable).
 * Place it LAST in the root Box so it overlays content and the
 * bottom nav, like the UI file z-index 70/71. [scrollable] wraps
 * content in a vertical scroll (HTML overflow-y:auto); pass false
 * when content scrolls itself (lazy lists). Player sheets are the
 * HTML `.player-sheet` variant: pass showGrab=false there.
 */
@Composable
fun TcBottomSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    showGrab: Boolean = true,
    scrollable: Boolean = true,
    content: @Composable () -> Unit
) {
    // v0.5.5 crash fix: a hidden sheet must compose nothing. Dozens of
    // full-screen hidden sheets could OOM/crash lower-RAM phones.
    if (!visible) return
    val palette = tcCurrentPalette()
    val animationsEnabled = LocalTcAnimationsEnabled.current
    val density = LocalDensity.current
    var dragY by remember { mutableStateOf(0f) }
    LaunchedEffect(visible) { if (!visible) dragY = 0f }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val maxSheetHeight = maxHeight * 0.82f
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(if (animationsEnabled) 280 else 0, easing = TcCssEase)),
            exit = androidx.compose.animation.fadeOut(tween(0)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                Modifier.fillMaxSize()
                    .background(Color(0xFF121822).copy(alpha = 0.54f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onDismiss() }
            )
        }
        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically(
                tween(if (animationsEnabled) 440 else 0, easing = TcEase)
            ) { (it * 1.05f).toInt() },
            exit = androidx.compose.animation.slideOutVertically(tween(0)) { it },
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
        ) {
            val shape = RoundedCornerShape(topStart = 29.dp, topEnd = 29.dp)
            Box(
                Modifier.fillMaxWidth()
                    .heightIn(max = maxSheetHeight)
                    .offset { androidx.compose.ui.unit.IntOffset(0, dragY.toInt()) }
                    .clip(shape)
            ) {
                // True backdrop blur of the screen behind the sheet,
                // background layer only; content stays sharp.
                TcBackdropBlurLayer(
                    shape = shape,
                    fillColors = palette.glassStrong,
                    fallbackFillColors = if (palette.dark) {
                        listOf(
                            Color(0xFF182130).copy(alpha = 0.97f),
                            Color(0xFF182130).copy(alpha = 0.97f)
                        )
                    } else {
                        listOf(
                            Color(0xFFFCFEFB).copy(alpha = 0.97f),
                            Color(0xFFFCFEFB).copy(alpha = 0.97f)
                        )
                    },
                    modifier = Modifier.matchParentSize(),
                    blurRadius = 14.dp,
                    saturation = 1.5f
                )
                Column(
                    Modifier.fillMaxWidth()
                        .border(1.dp, palette.glassLine, shape)
                        .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 23.dp)
                        .navigationBarsPadding()
                ) {
                    if (showGrab) {
                        Box(
                            Modifier.fillMaxWidth().height(21.dp)
                                .pointerInput(Unit) {
                                    detectVerticalDragGestures(
                                        onDragEnd = {
                                            val threshold = with(density) { 72.dp.toPx() }
                                            if (dragY > threshold) onDismiss()
                                            dragY = 0f
                                        },
                                        onDragCancel = { dragY = 0f }
                                    ) { _, dragAmount ->
                                        dragY = (dragY + dragAmount).coerceAtLeast(0f)
                                    }
                                },
                            contentAlignment = Alignment.TopCenter
                        ) {
                            Box(
                                Modifier.size(width = 46.dp, height = 5.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF12171B).copy(alpha = 0.22f))
                            )
                        }
                    }
                    if (scrollable) {
                        Column(
                            Modifier.verticalScroll(
                                androidx.compose.foundation.rememberScrollState()
                            )
                        ) { content() }
                    } else {
                        content()
                    }
                }
            }
        }
    }
}

/**
 * Hosts [TcBottomSheet] in its own full-screen dialog window, for
 * call sites that cannot place it last in the root Box (Settings,
 * Tools): the sheet overlays the whole screen and the bottom nav
 * exactly like the UI file z-index 70/71, instead of taking layout
 * space in its parent or sliding under the nav. [TcBottomSheet]'s
 * visible starts false and flips on first composition so the HTML
 * sheet-in .44s slide actually runs; closing stays instant, like
 * closeOverlays removing `.show`. The platform dim is zeroed so it
 * does not stack on the HTML scrim TcBottomSheet draws itself.
 * Call it only while the sheet is open, like ModalBottomSheet.
 */
@Composable
fun TcBottomSheetDialog(
    onDismiss: () -> Unit,
    showGrab: Boolean = true,
    scrollable: Boolean = true,
    content: @Composable () -> Unit
) {
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val view = LocalView.current
        DisposableEffect(view) {
            val window = (view.parent as? DialogWindowProvider)?.window
            val previousDim = window?.attributes?.dimAmount
            if (window != null) {
                val attrs = window.attributes
                attrs.dimAmount = 0f
                window.attributes = attrs
            }
            onDispose {
                if (window != null && previousDim != null) {
                    val attrs = window.attributes
                    attrs.dimAmount = previousDim
                    window.attributes = attrs
                }
            }
        }
        TcBottomSheet(
            visible = appeared,
            onDismiss = onDismiss,
            showGrab = showGrab,
            scrollable = scrollable
        ) { content() }
    }
}

// ---------------------------------------------------------------- dialog

/**
 * Custom dialog, UI file `.dialog` + `.scrim` final cascade,
 * replacing Material AlertDialog (whose radius, padding, scrim and
 * enter motion do not match the UI file):
 * - card left/right 20, radius 27, padding 21, max-height 78%,
 *   glass-strong fill with platform blur-behind (HTML 717, 1833);
 *   border glass-line. [opaquePinSurface] is the HTML
 *   `.dialog:has(.pinwrap)` opaque gradient (HTML 2686-2693) so PIN
 *   keys sit on a known surface.
 * - enter dialog-in .36s --spring (HTML 442-443, duration/curve
 *   overridden HTML 576): opacity 0 -> 1, scale .92 -> 1,
 *   translateY(-46%) -> -50%, i.e. it starts 4% of its own height
 *   below centre. The scrim fades in .28s CSS ease (HTML 438) at
 *   rgba(18,24,34,.54) (HTML 716); tap scrim dismisses. Closing is
 *   instant, exactly like the UI file closeOverlays removing
 *   `.show` (no exit animation in HTML).
 * - the platform dim is zeroed so it does not stack on the scrim.
 * Content is the caller's; title style in the UI file is 21sp with
 * 12 below it (HTML 1834), body `.dlg-sub` 15.5/1.45 muted with 14
 * below (HTML 1045), actions `.dlg-actions` gap 11, top 20
 * (HTML 1046).
 */
@Composable
fun TcDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    opaquePinSurface: Boolean = false,
    content: @Composable () -> Unit
) {
    val palette = tcCurrentPalette()
    val animationsEnabled = LocalTcAnimationsEnabled.current
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        TcWindowBackdropBlur()
        // The scrim below is the HTML one; stop the platform dim
        // from darkening behind it a second time.
        val view = LocalView.current
        DisposableEffect(view) {
            val window = (view.parent as? DialogWindowProvider)?.window
            val previousDim = window?.attributes?.dimAmount
            if (window != null) {
                val attrs = window.attributes
                attrs.dimAmount = 0f
                window.attributes = attrs
            }
            onDispose {
                if (window != null && previousDim != null) {
                    val attrs = window.attributes
                    attrs.dimAmount = previousDim
                    window.attributes = attrs
                }
            }
        }
        BoxWithConstraints(modifier.fillMaxSize()) {
            val maxDialogHeight = maxHeight * 0.78f
            AnimatedVisibility(
                visible = appeared,
                enter = fadeIn(
                    tween(if (animationsEnabled) 280 else 0, easing = TcCssEase)
                ),
                exit = androidx.compose.animation.fadeOut(tween(0)),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    Modifier.fillMaxSize()
                        .background(Color(0xFF121822).copy(alpha = 0.54f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onDismissRequest() }
                )
            }
            AnimatedVisibility(
                visible = appeared,
                enter = fadeIn(
                    tween(
                        if (animationsEnabled) 360 else 0,
                        easing = TcSpringEasing
                    )
                ) + androidx.compose.animation.scaleIn(
                    tween(
                        if (animationsEnabled) 360 else 0,
                        easing = TcSpringEasing
                    ),
                    initialScale = 0.92f
                ) + slideInVertically(
                    tween(
                        if (animationsEnabled) 360 else 0,
                        easing = TcSpringEasing
                    )
                ) { (it * 0.04f).toInt() },
                exit = androidx.compose.animation.fadeOut(tween(0)),
                modifier = Modifier.align(Alignment.Center)
            ) {
                val shape = RoundedCornerShape(27.dp)
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp)
                        .heightIn(max = maxDialogHeight)
                        .clip(shape)
                        .then(
                            if (opaquePinSurface) {
                                Modifier.background(
                                    Brush.linearGradient(
                                        if (palette.dark) {
                                            listOf(Color(0xFF2B384C), Color(0xFF141E2D))
                                        } else {
                                            listOf(Color(0xFFFBFDFF), Color(0xFFE7EEF5))
                                        }
                                    )
                                )
                            } else {
                                Modifier.background(TcSheetNow)
                            }
                        )
                        .border(
                            1.dp,
                            if (opaquePinSurface) {
                                if (palette.dark) {
                                    Color.White.copy(alpha = 0.24f)
                                } else Color(0xFF12171B).copy(alpha = 0.12f)
                            } else palette.glassLine,
                            shape
                        )
                        .verticalScroll(
                            androidx.compose.foundation.rememberScrollState()
                        )
                        .padding(21.dp)
                ) { content() }
            }
        }
    }
}

/**
 * Confirm dialog on [TcDialog]: UI file `.dialog h3` 21sp / 12 below,
 * `.dlg-sub` 15.5sp muted / 14 below, `.dlg-actions` gap 11 with a
 * ghost Cancel and a black-pill confirm, both flex 1, height 50
 * (HTML 1045-1048, 1833-1834, 2261). Destructive confirms keep the
 * black pill, exactly like the UI file confirmAction.
 */
@Composable
fun TcConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val palette = tcCurrentPalette()
    TcDialog(onDismissRequest = onDismiss) {
        Text(
            title, fontSize = 21.sp, lineHeight = 26.sp,
            fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.42).sp,
            color = palette.ink,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        Text(
            message, fontSize = 15.5.sp, lineHeight = 22.sp,
            color = palette.muted,
            modifier = Modifier.padding(bottom = 14.dp)
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(top = 6.dp)
        ) {
            Box(
                Modifier.weight(1f).height(50.dp)
                    .tcPressableGlass(
                        CircleShape, onDismiss, small = true,
                        fillColors = listOf(
                            Color.White.copy(alpha = if (palette.dark) 0.12f else 0.55f),
                            Color.White.copy(alpha = if (palette.dark) 0.12f else 0.55f)
                        ),
                        borderColor = if (palette.dark) {
                            Color.White.copy(alpha = 0.28f)
                        } else palette.glassLine,
                        pressedScale = 0.97f
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "Cancel", color = palette.ink, fontSize = 16.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Box(
                Modifier.weight(1f).height(50.dp)
                    .tcPressableGlass(
                        CircleShape, onConfirm, small = true,
                        darkSurface = true, pressedScale = 0.97f
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    confirmLabel,
                    color = palette.selectedFg,
                    fontSize = 16.5.sp, fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

// ------------------------------------------------------------------ toast

/** Toast flavour. Only the signature dot colour and the stay time
 *  change; the pill itself is the UI file dark-glass toast in every
 *  case (errors stay longer so they can actually be read). */
enum class TcToastKind { Info, Success, Error }

/** One queued toast. [id] changes on every show, even for a repeat of
 *  the same text, so the host restarts its dismiss timer. */
data class TcToastMessage(
    val id: Long,
    val text: String,
    val kind: TcToastKind,
    val durationMs: Long
)

/**
 * TeleCloud toast, replacing android.widget.Toast everywhere.
 *
 * Call from anywhere, composable or not, with no Context:
 * ```
 * TcToaster.show("Cloud synced")            // info, 2600ms (UI file)
 * TcToaster.success("Saved to Library")     // green dot, 2600ms
 * TcToaster.error("Upload failed, try again") // red dot, 4200ms
 * TcToaster.show(msg, TcToastKind.Error)    // explicit kind
 * TcToaster.show(msg, durationMs = 5000)    // explicit stay time
 * TcToaster.dismiss()                       // hide current, show next
 * ```
 * That is the whole migration for a call site:
 * `Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()` becomes
 * `TcToaster.show(msg)` (drop the now-unused Toast import; keep ctx
 * only if something else uses it).
 *
 * One toast is visible at a time, like the UI file single .toast
 * element. A different message while one is showing queues FIFO
 * (max 3 waiting, oldest waiting dropped past that; errors jump to
 * the front of the queue). Re-showing the exact text already visible
 * replaces it in place and restarts its timer instead of queueing a
 * duplicate. Long text stays a little longer (past 70 chars, up to
 * 4000ms; errors start at 4200ms). Thread-safe: show() may be called
 * from any thread.
 *
 * The host, [TcToastHost], must be composed once at the app root,
 * overlaying the content and outside the tcBackdropSource container
 * (next to TcFloatingBottomNav), inside TcBackdropProvider and the
 * LocalTcDarkTheme / LocalTcAnimationsEnabled providers. Without the
 * host nothing renders and the queue simply waits.
 */
object TcToaster {
    private val lock = Any()
    private val queue = ArrayDeque<TcToastMessage>()
    private var nextId = 1L

    private val _current = MutableStateFlow<TcToastMessage?>(null)

    /** The toast on screen right now, null when none. Read by
     *  [TcToastHost]; sectors should not need it. */
    val current: StateFlow<TcToastMessage?> = _current.asStateFlow()

    fun show(
        message: String,
        kind: TcToastKind = TcToastKind.Info,
        durationMs: Long? = null
    ) {
        val text = message.trim()
        if (text.isEmpty()) return
        val base = durationMs ?: when (kind) {
            TcToastKind.Error -> 4200L
            else -> 2600L
        }
        // Longer text, longer stay, capped so it never blocks the flow.
        val stay = if (durationMs == null && text.length > 70) {
            (base + (text.length - 70) * 18L).coerceAtMost(maxOf(base, 4000L))
        } else base
        synchronized(lock) {
            val msg = TcToastMessage(nextId++, text, kind, stay)
            val showing = _current.value
            when {
                showing == null -> _current.value = msg
                showing.text == text && showing.kind == kind -> _current.value = msg
                else -> {
                    if (kind == TcToastKind.Error) queue.addFirst(msg)
                    else queue.addLast(msg)
                    while (queue.size > 3) queue.removeLast()
                }
            }
        }
    }

    fun success(message: String) = show(message, TcToastKind.Success)

    fun error(message: String) = show(message, TcToastKind.Error)

    /** Hides the visible toast now and shows the next queued one. */
    fun dismiss() {
        synchronized(lock) {
            _current.value = if (queue.isEmpty()) null else queue.removeFirst()
        }
    }

    /** Host callback: [id] finished its stay; advance the queue.
     *  A stale id (already replaced/dismissed) is ignored. */
    internal fun finish(id: Long) {
        synchronized(lock) {
            if (_current.value?.id != id) return
            _current.value = if (queue.isEmpty()) null else queue.removeFirst()
        }
    }
}

/**
 * Toast overlay host. Compose once at the app root, overlaying the
 * screens (sibling of the bottom nav, outside tcBackdropSource).
 *
 * Look, UI file .toast final cascade: dark-glass pill
 * (linear-gradient 155deg rgba(48,61,78,.8) -> rgba(17,23,32,.86),
 * backdrop blur 14 saturate 1.5, border dark-line, dark theme border
 * rgba(255,255,255,.25)), 15px/600 white text, padding 11/19,
 * radius 999, max-width 87%, centred, bottom 92dp, shadow
 * 0 16px 38px rgba(8,14,24,.42), toast-in .36s --spring from
 * translateY 14 + fade, auto-dismiss 2600ms (see [TcToaster]).
 * TeleCloud signature: a small logo-blue dot (green success, red
 * error) springs in before the text. The host never consumes
 * touches; content under it stays tappable.
 */
@Composable
fun TcToastHost(modifier: Modifier = Modifier) {
    val palette = tcCurrentPalette()
    val animationsEnabled = LocalTcAnimationsEnabled.current
    val message by TcToaster.current.collectAsState()
    // Keep the last message composed through the exit animation.
    var last by remember { mutableStateOf<TcToastMessage?>(null) }
    LaunchedEffect(message) {
        val msg = message
        if (msg != null) {
            last = msg
            delay(msg.durationMs)
            TcToaster.finish(msg.id)
        }
    }
    val enterMs = if (animationsEnabled) 360 else 0
    val toastDensity = androidx.compose.ui.platform.LocalDensity.current
    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        val toastMaxWidth = maxWidth * 0.87f
        AnimatedVisibility(
            visible = message != null,
            enter = fadeIn(tween(enterMs, easing = TcSpringEasing)) +
                slideInVertically(tween(enterMs, easing = TcSpringEasing)) { with(toastDensity) { 14.dp.roundToPx() } },
            exit = fadeOut(tween(if (animationsEnabled) 220 else 0, easing = TcEase)) +
                slideOutVertically(tween(if (animationsEnabled) 220 else 0, easing = TcEase)) {
                    with(toastDensity) { 8.dp.roundToPx() }
                }
        ) {
            val msg = last
            if (msg != null) {
                val dotColors = when (msg.kind) {
                    TcToastKind.Error -> listOf(Color(0xFFFF8A7A), TcRed)
                    TcToastKind.Success -> listOf(Color(0xFF5FD68B), TcGreen)
                    TcToastKind.Info -> listOf(TcSky, TcBlue)
                }
                val dotScale by animateFloatAsState(
                    if (message != null) 1f else 0.4f,
                    tween(enterMs, easing = TcSpringEasing), label = "toastDot"
                )
                Box(
                    Modifier
                        .padding(bottom = 92.dp)
                        .widthIn(max = toastMaxWidth)
                        .shadow(
                            elevation = 16.dp, shape = CircleShape,
                            ambientColor = Color(0xFF080E18).copy(alpha = 0.42f),
                            spotColor = Color(0xFF080E18).copy(alpha = 0.42f)
                        )
                        .tcGlassSurface(
                            CircleShape, darkSurface = true, small = true,
                            fillColors = listOf(Color.Transparent, Color.Transparent),
                            borderColor = if (palette.dark) {
                                Color.White.copy(alpha = 0.25f)
                            } else palette.darkLine,
                            shadowScale = 0f
                        )
                        .semantics {
                            liveRegion = LiveRegionMode.Polite
                            contentDescription = msg.text
                        }
                ) {
                    // True backdrop blur of what is under the pill,
                    // background layer only; text stays sharp.
                    // Below API 31 / no provider: near-opaque dark
                    // fill, the UI file low-end toast look.
                    TcBackdropBlurLayer(
                        shape = CircleShape,
                        fillColors = palette.darkGlass,
                        fallbackFillColors = listOf(
                            Color(0xFF181F29).copy(alpha = 0.97f),
                            Color(0xFF181F29).copy(alpha = 0.97f)
                        ),
                        modifier = Modifier.matchParentSize(),
                        blurRadius = 14.dp,
                        saturation = 1.5f
                    )
                    Row(
                        Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 19.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Box(
                            Modifier.size(7.dp)
                                .graphicsLayer {
                                    scaleX = dotScale; scaleY = dotScale
                                }
                                .clip(CircleShape)
                                .background(Brush.linearGradient(dotColors))
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            msg.text, color = Color.White, fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = TcFontFamily,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

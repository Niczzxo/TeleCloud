package app.telecloud.cloud

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.hardware.camera2.*
import android.media.ImageReader
import android.net.Uri
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.zxing.*
import com.google.zxing.common.HybridBinarizer
import java.util.concurrent.atomic.AtomicBoolean

/** In-app QR scanner: Camera2 + ZXing decode, no extra camera library.
 * Permission denied is graceful (message + retry), never a crash. */
@Composable
fun QrScannerSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED)
    }
    var denied by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok; denied = !ok
    }
    LaunchedEffect(visible) {
        if (visible && !granted) launcher.launch(Manifest.permission.CAMERA)
        if (visible) result = null
    }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Scan QR", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = TcInkNow)
                Text("Point the camera at a TeleCloud or Telegram QR code",
                    fontSize = 13.sp, color = TcMutedNow)
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, "Close scanner", tint = TcMutedNow)
            }
        }
        Spacer(Modifier.height(TcSpacing.md))
        when {
            result != null -> {
                val link = result!!
                Text(link, color = TcBlue, fontSize = 14.sp,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(TcSkeletonNow).padding(TcSpacing.md))
                Spacer(Modifier.height(TcSpacing.md))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TcBlackPill("Open link", {
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
                            onDismiss()
                        } catch (_: Exception) { TcToaster.show("No app can open this link.") }
                    }, Modifier.weight(1f).tcMagneticPress())
                    TcActionPill("Scan again", { result = null },
                        Modifier.weight(1f), badgeIcon = Icons.Default.QrCodeScanner)
                }
            }
            granted -> {
                Box(Modifier.fillMaxWidth().height(340.dp)
                    .clip(RoundedCornerShape(24.dp)).background(Color.Black)) {
                    QrCameraPreview(onDecoded = { text ->
                        val link = ShareLinkLogic.parseDeepLink(text)
                            ?: text.takeIf { ShareLinkLogic.isSafeTelegramLink(it) }
                        if (link != null) {
                            result = link
                            ShareLinkStore.add(context, StoredShareLink(
                                "Scanned QR", link, 0, "Scanned", 0, System.currentTimeMillis()))
                        }
                        else TcToaster.show("That QR is not a TeleCloud or Telegram link.")
                    })
                    Box(Modifier.align(Alignment.Center).size(210.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color.Transparent)
                        .padding(2.dp))
                }
                Spacer(Modifier.height(TcSpacing.sm))
                Text("Scanning… keep the QR inside the frame.",
                    color = TcMutedNow, fontSize = 12.5.sp)
            }
            else -> {
                Text(if (denied) "Camera permission was denied. Allow it to scan QR codes, or paste a link instead."
                    else "Camera permission is needed to scan QR codes.",
                    color = TcMutedNow, fontSize = 14.sp)
                Spacer(Modifier.height(TcSpacing.md))
                TcBlackPill("Allow camera", { launcher.launch(Manifest.permission.CAMERA) },
                    Modifier.fillMaxWidth())
            }
        }
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
private fun QrCameraPreview(onDecoded: (String) -> Unit) {
    val context = LocalContext.current
    val decoded = remember { AtomicBoolean(false) }
    AndroidView(factory = { ctx ->
        SurfaceView(ctx).also { view ->
            view.holder.addCallback(object : SurfaceHolder.Callback {
                private var camera: CameraDevice? = null
                private var reader: ImageReader? = null
                private var thread: HandlerThread? = null
                override fun surfaceCreated(holder: SurfaceHolder) {
                    try { start(holder.surface) } catch (e: Exception) { TcLog.w("qr_camera", e) }
                }
                override fun surfaceChanged(h: SurfaceHolder, f: Int, w: Int, ht: Int) {}
                override fun surfaceDestroyed(h: SurfaceHolder) { stop() }
                private fun stop() {
                    try { camera?.close() } catch (_: Exception) {}
                    try { reader?.close() } catch (_: Exception) {}
                    thread?.quitSafely(); camera = null; reader = null; thread = null
                }
                private fun start(surface: Surface) {
                    val manager = ctx.getSystemService(Context.CAMERA_SERVICE) as CameraManager
                    val id = manager.cameraIdList.firstOrNull { camId ->
                        manager.getCameraCharacteristics(camId)
                            .get(CameraCharacteristics.LENS_FACING) ==
                            CameraCharacteristics.LENS_FACING_BACK
                    } ?: manager.cameraIdList.firstOrNull() ?: return
                    thread = HandlerThread("telecloud-qr").apply { start() }
                    val handler = Handler(thread!!.looper)
                    reader = ImageReader.newInstance(1280, 720, ImageFormat.YUV_420_888, 2)
                    reader!!.setOnImageAvailableListener({ r ->
                        val image = try { r.acquireLatestImage() } catch (_: Exception) { null }
                            ?: return@setOnImageAvailableListener
                        try {
                            if (!decoded.get()) decode(image)?.let { text ->
                                if (decoded.compareAndSet(false, true)) {
                                    view.post { onDecoded(text); decoded.set(false) }
                                }
                            }
                        } catch (_: Exception) { } finally { image.close() }
                    }, handler)
                    if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) !=
                        PackageManager.PERMISSION_GRANTED) return
                    manager.openCamera(id, object : CameraDevice.StateCallback() {
                        override fun onOpened(device: CameraDevice) {
                            camera = device
                            val surfaces = listOf(surface, reader!!.surface)
                            device.createCaptureSession(surfaces,
                                object : CameraCaptureSession.StateCallback() {
                                    override fun onConfigured(session: CameraCaptureSession) {
                                        val req = device.createCaptureRequest(
                                            CameraDevice.TEMPLATE_PREVIEW).apply {
                                            addTarget(surface); addTarget(reader!!.surface)
                                            set(CaptureRequest.CONTROL_AF_MODE,
                                                CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                                        }.build()
                                        try { session.setRepeatingRequest(req, null, handler) }
                                        catch (_: Exception) {}
                                    }
                                    override fun onConfigureFailed(s: CameraCaptureSession) {}
                                }, handler)
                        }
                        override fun onDisconnected(device: CameraDevice) { device.close() }
                        override fun onError(device: CameraDevice, error: Int) { device.close() }
                    }, handler)
                }
                private fun decode(image: android.media.Image): String? {
                    val plane = image.planes[0]
                    val buffer = plane.buffer
                    val data = ByteArray(buffer.remaining()).also { buffer.get(it) }
                    val source = PlanarYUVLuminanceSource(
                        data, plane.rowStride, image.height, 0, 0,
                        image.width, image.height, false)
                    val bitmap = BinaryBitmap(HybridBinarizer(source))
                    return try {
                        MultiFormatReader().apply {
                            setHints(mapOf(DecodeHintType.POSSIBLE_FORMATS to
                                listOf(BarcodeFormat.QR_CODE), DecodeHintType.TRY_HARDER to true))
                        }.decode(bitmap).text
                    } catch (_: NotFoundException) { null }
                }
            })
        }
    }, modifier = Modifier.fillMaxSize())
}

/** WiFi / contact QR maker + read QR from a gallery image. */
@Composable
fun QrToolsSheet(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var mode by remember { mutableStateOf("WiFi") }
    var ssid by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var galleryResult by remember { mutableStateOf<String?>(null) }
    val galleryPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            galleryResult = try {
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use {
                    android.graphics.BitmapFactory.decodeStream(it, null, bounds)
                }
                var sample = 1
                while (bounds.outWidth / sample > 1600 || bounds.outHeight / sample > 1600) sample *= 2
                val bitmap = context.contentResolver.openInputStream(uri)?.use {
                    android.graphics.BitmapFactory.decodeStream(it, null,
                        android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
                } ?: error("image")
                val pixels = IntArray(bitmap.width * bitmap.height)
                bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                val source = com.google.zxing.RGBLuminanceSource(bitmap.width, bitmap.height, pixels)
                MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(source))).text
            } catch (e: Exception) { TcLog.w("qr_gallery", e); null }
            if (galleryResult == null) TcToaster.show("No QR code found in that image.")
            else ShareLinkLogic.parseDeepLink(galleryResult!!)
                ?.let { link -> ShareLinkStore.add(context, StoredShareLink(
                    "Gallery QR", link, 0, "Scanned", 0, System.currentTimeMillis())) }
        }
    }
    val payload = when (mode) {
        "WiFi" -> if (ssid.isBlank()) "" else ShareLinkLogic.wifiPayload(ssid, password)
        "Contact" -> if (name.isBlank() && phone.isBlank()) ""
            else ShareLinkLogic.contactPayload(name, phone, email)
        else -> galleryResult ?: ""
    }
    TcBottomSheet(visible = visible, onDismiss = onDismiss) {
        Text("QR tools", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = TcInkNow)
        Text("Folder QR is in each folder menu. Make WiFi/contact QR, or read one from gallery.",
            color = TcMutedNow, fontSize = 13.sp)
        Spacer(Modifier.height(TcSpacing.md))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("WiFi", "Contact", "Gallery").forEach { tab ->
                val selected = mode == tab
                Box(Modifier.clip(CircleShape)
                    .background(if (selected) TcSelectedNow else TcSkeletonNow)
                    .clickableNoRipple { mode = tab }
                    .padding(horizontal = 15.dp, vertical = 9.dp)) {
                    Text(tab, color = if (selected) TcSelectedFgNow else TcInkNow,
                        fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
            }
        }
        Spacer(Modifier.height(TcSpacing.md))
        when (mode) {
            "WiFi" -> {
                OutlinedTextField(ssid, { ssid = it }, label = { Text("WiFi name (SSID)") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true)
                Spacer(Modifier.height(TcSpacing.sm))
                OutlinedTextField(password, { password = it }, label = { Text("WiFi password") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true)
            }
            "Contact" -> {
                OutlinedTextField(name, { name = it }, label = { Text("Name") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true)
                Spacer(Modifier.height(TcSpacing.sm))
                OutlinedTextField(phone, { phone = it }, label = { Text("Phone") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true)
                Spacer(Modifier.height(TcSpacing.sm))
                OutlinedTextField(email, { email = it }, label = { Text("Email (optional)") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true)
            }
            else -> {
                TcBlackPill("Read QR from gallery", { galleryPicker.launch("image/*") },
                    Modifier.fillMaxWidth())
                galleryResult?.let {
                    Spacer(Modifier.height(TcSpacing.md))
                    Text(it, color = TcBlue, fontSize = 14.sp)
                }
            }
        }
        if (payload.isBlank() && mode != "Gallery") {
            Spacer(Modifier.height(TcSpacing.md))
            Text(
                if (mode == "WiFi") "Type the WiFi name above and the QR code will show here."
                else "Type a name or phone above and the QR code will show here.",
                color = TcMutedNow, fontSize = 13.sp
            )
        }
        if (payload.isNotBlank()) {
            Spacer(Modifier.height(TcSpacing.md))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TcQrCode(payload, Modifier.size(218.dp))
            }
            Spacer(Modifier.height(TcSpacing.md))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TcActionPill("Save QR", { saveQrImage(context, payload, mode + " QR") },
                    Modifier.weight(1f), badgeIcon = Icons.Default.Download)
                TcActionPill("Share card", { shareQrCard(context, payload, mode + " QR") },
                    Modifier.weight(1f), badgeIcon = Icons.Default.Share)
            }
        }
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

@Composable
private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier =
    this.clickable(
        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
        indication = null, onClick = onClick)

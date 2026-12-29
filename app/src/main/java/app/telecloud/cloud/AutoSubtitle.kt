package app.telecloud.cloud

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.util.Locale

/**
 * Auto subtitle (v0.6.0), on-device only, no API and no bundled model
 * (keeps APK MB low):
 * 1. Pick a video: if it carries an embedded text/subtitle track, the
 *    track is extracted to a real timed .srt.
 * 2. Otherwise the phone's own speech recognizer is used. On Android 12+
 *    the on-device recognizer is requested explicitly; language packs are
 *    managed by the device (Bangla depends on the device pack), accuracy
 *    varies, and it listens through the microphone, so it suits narration
 *    or a clearly playing video in a quiet room. Manual lines remain as
 *    a fallback. Nothing is faked: no speech heard = no subtitle lines.
 */
object AutoSubtitleLogic {
    data class Cue(val startMs: Long, val endMs: Long, val text: String)

    fun stamp(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        return String.format(Locale.US, "%02d:%02d:%02d,%03d",
            s / 3600, (s % 3600) / 60, s % 60, ms % 1000)
    }

    fun toSrt(cues: List<Cue>): String =
        cues.filter { it.text.isNotBlank() }
            .sortedBy { it.startMs }
            .mapIndexed { i, cue ->
                val end = if (cue.endMs > cue.startMs) cue.endMs else cue.startMs + 2500
                "${i + 1}\n${stamp(cue.startMs)} --> ${stamp(end)}\n${cue.text.trim()}\n"
            }.joinToString("\n")

    /** tx3g samples start with a 2-byte length; plain text samples do not. */
    fun decodeSample(bytes: ByteArray): String {
        if (bytes.size > 2) {
            val len = ((bytes[0].toInt() and 0xFF) shl 8) or (bytes[1].toInt() and 0xFF)
            if (len == bytes.size - 2) {
                return String(bytes, 2, len, Charsets.UTF_8).trim()
            }
        }
        return String(bytes, Charsets.UTF_8).trim()
            .replace(Regex("<[^>]+>"), "").trim()
    }

    fun manualCues(lines: List<String>): List<Cue> =
        lines.filter { it.isNotBlank() }
            .mapIndexed { i, line -> Cue(i * 3000L, i * 3000L + 3000L, line) }
}

object EmbeddedSubtitleExtractor {
    /** Returns cues from the first text track, or null when none exists. */
    fun extract(context: Context, uri: Uri): List<AutoSubtitleLogic.Cue>? {
        val extractor = MediaExtractor()
        try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { fd ->
                extractor.setDataSource(fd.fileDescriptor)
            } ?: return null
            var track = -1
            for (i in 0 until extractor.trackCount) {
                val mime = extractor.getTrackFormat(i)
                    .getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("text/") || mime.contains("subtitle") ||
                    mime.contains("tx3g") || mime.contains("vtt")
                ) { track = i; break }
            }
            if (track < 0) return null
            extractor.selectTrack(track)
            val cues = mutableListOf<AutoSubtitleLogic.Cue>()
            val buffer = ByteBuffer.allocate(64 * 1024)
            while (true) {
                buffer.clear()
                val size = extractor.readSampleData(buffer, 0)
                if (size < 0) break
                val startUs = extractor.sampleTime
                val bytes = ByteArray(size)
                buffer.rewind(); buffer.get(bytes)
                val text = AutoSubtitleLogic.decodeSample(bytes)
                if (text.isNotBlank() && startUs >= 0) {
                    cues.add(AutoSubtitleLogic.Cue(startUs / 1000, startUs / 1000 + 3000, text))
                }
                if (!extractor.advance()) break
                if (cues.size > 5000) break
            }
            // End each cue where the next begins when that is sooner.
            return cues.mapIndexed { i, cue ->
                val next = cues.getOrNull(i + 1)
                if (next != null && next.startMs > cue.startMs && next.startMs < cue.endMs)
                    cue.copy(endMs = next.startMs) else cue
            }.ifEmpty { null }
        } catch (e: Exception) {
            TcLog.w("embedded_subtitle", e); return null
        } finally {
            try { extractor.release() } catch (_: Exception) {}
        }
    }
}

@Composable
fun AutoSubtitleSheetV2(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember {
        mutableStateOf(
            "Pick a video: embedded subtitles are extracted automatically. " +
            "No embedded track? Use the phone's on-device speech model with the microphone."
        )
    }
    var manualText by remember { mutableStateOf("") }
    var language by remember { mutableStateOf("bn-BD") }
    var listening by remember { mutableStateOf(false) }
    val cues = remember { mutableStateListOf<AutoSubtitleLogic.Cue>() }
    var recognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }
    var listenStartMs by remember { mutableLongStateOf(0L) }

    fun saveSrt(all: List<AutoSubtitleLogic.Cue>, source: String) {
        if (all.isEmpty()) { status = "No subtitle lines yet."; return }
        val dir = File(
            android.os.Environment.getExternalStoragePublicDirectory(
                android.os.Environment.DIRECTORY_DOWNLOADS), "TeleCloud"
        ).apply { mkdirs() }
        val file = File(dir, "subtitle-" + System.currentTimeMillis() + ".srt")
        file.writeText(AutoSubtitleLogic.toSrt(all))
        status = "$source saved: Download/TeleCloud/${file.name} (${all.size} lines). " +
            "Player loads .srt beside the video."
        TcToaster.show(status)
    }

    val videoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        status = "Checking the video for an embedded subtitle track…"
        scope.launch {
            val found = withContext(Dispatchers.IO) {
                EmbeddedSubtitleExtractor.extract(context, uri)
            }
            if (found != null) saveSrt(found, "Embedded subtitle")
            else status = "No embedded subtitle track in this video. " +
                "Play it clearly and tap Start listening, or type lines below."
        }
    }

    fun stopListening(save: Boolean) {
        try { recognizer?.stopListening() } catch (_: Exception) {}
        try { recognizer?.destroy() } catch (_: Exception) {}
        recognizer = null
        listening = false
        if (save) saveSrt(cues.toList(), "Auto subtitle")
    }

    fun startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            status = "This phone has no speech recognition service."; return
        }
        val onDevice = Build.VERSION.SDK_INT >= 31 &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        val rec = if (onDevice) SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            else SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = rec
        cues.clear()
        listenStartMs = System.currentTimeMillis()
        rec.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                val heard = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()?.trim().orEmpty()
                val now = System.currentTimeMillis() - listenStartMs
                if (heard.isNotBlank()) {
                    cues.add(AutoSubtitleLogic.Cue(
                        (now - 2500).coerceAtLeast(0), now, heard))
                    status = "Heard ${cues.size} line(s). Keep speaking, then tap Stop and save."
                }
                if (listening) {
                    // Restart for the next sentence until the user stops.
                    try { rec.startListening(recognitionIntent(language)) }
                    catch (_: Exception) { stopListening(true) }
                }
            }
            override fun onError(error: Int) {
                if (listening && error == SpeechRecognizer.ERROR_NO_MATCH) {
                    try { rec.startListening(recognitionIntent(language)) }
                    catch (_: Exception) { stopListening(true) }
                } else if (listening) {
                    status = "Speech model stopped (error $error). " +
                        "Check the language pack for $language on this phone."
                    stopListening(cues.isNotEmpty())
                }
            }
            override fun onReadyForSpeech(params: Bundle?) {
                status = if (onDevice) "Listening with the on-device model ($language)…"
                    else "Listening ($language). This phone has no on-device pack, " +
                        "so its speech service may use the network."
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        listening = true
        try { rec.startListening(recognitionIntent(language)) }
        catch (e: Exception) {
            TcLog.w("auto_subtitle", e); listening = false
            status = "Could not start the speech model on this phone."
        }
    }

    val micPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startListening()
        else status = "Microphone permission is needed for auto subtitle."
    }

    DisposableEffect(Unit) { onDispose { try { recognizer?.destroy() } catch (_: Exception) {} } }

    TcBottomSheet(visible = visible, onDismiss = { if (listening) stopListening(false); onDismiss() }) {
        Text("Video auto subtitle", fontSize = 21.sp,
            fontWeight = FontWeight.ExtraBold, color = TcInkNow)
        Text(status, color = TcMutedNow, fontSize = 13.sp)
        Spacer(Modifier.height(TcSpacing.md))
        TcBlackPill("Pick video, extract subtitles", {
            videoPicker.launch("video/*")
        }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(TcSpacing.md))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("bn-BD" to "Bangla", "en-US" to "English").forEach { (code, label) ->
                val selected = language == code
                FilterChip(selected = selected, onClick = { language = code },
                    label = { Text(label) })
            }
        }
        Spacer(Modifier.height(TcSpacing.sm))
        if (!listening) {
            TcActionPill("Start listening (on-device model)", {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
                    == PackageManager.PERMISSION_GRANTED
                ) startListening()
                else micPermission.launch(Manifest.permission.RECORD_AUDIO)
            }, Modifier.fillMaxWidth())
        } else {
            TcBlackPill("Stop and save .srt", { stopListening(true) }, Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(TcSpacing.md))
        OutlinedTextField(manualText, { manualText = it },
            label = { Text("Or type subtitle lines, one per line") },
            modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp))
        Spacer(Modifier.height(TcSpacing.sm))
        TcActionPill("Create .srt from typed lines", {
            saveSrt(AutoSubtitleLogic.manualCues(manualText.lines()), "Subtitle")
        }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(TcSpacing.sm))
    }
}

private fun recognitionIntent(language: String): Intent =
    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        if (Build.VERSION.SDK_INT >= 31) {
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        }
    }

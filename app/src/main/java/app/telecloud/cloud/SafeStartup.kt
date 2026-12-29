package app.telecloud.cloud

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

/**
 * Safe startup gate (v0.6.2).
 *
 * The full app (TDLib, WorkManager auto-sync, MediaStore observer, ML Kit,
 * Tools sheets) is NOT composed at process start. This lightweight screen
 * opens first; heavy initialization only runs after the user taps Open.
 * If the previous run crashed, its log is shown here instead of the app
 * silently dying again, and the user can open in safe mode (heavy init
 * stays off until they explicitly use Telegram/backup features).
 */
@Composable
fun SafeStartupGate(content: @Composable (heavyInitEnabled: Boolean) -> Unit) {
    val context = LocalContext.current
    val crashLog = remember {
        runCatching {
            File(context.filesDir, "last_crash.txt")
                .takeIf { it.isFile && it.length() > 0 }
                ?.readText()?.take(6000)
        }.getOrNull()
    }
    var opened by remember { mutableStateOf<Boolean?>(if (crashLog == null) true else null) }

    when (opened) {
        true -> content(true)
        false -> content(false)
        null -> Box(
            Modifier.fillMaxSize().background(Color(0xFF0B1220)).padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("TeleCloud", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text(
                    if (crashLog == null) "Safe startup"
                    else "The app crashed last time. The log is below.",
                    color = Color(0xFFB8C4D8), fontSize = 15.sp, textAlign = TextAlign.Center
                )
                if (crashLog != null) {
                    Spacer(Modifier.height(16.dp))
                    Box(
                        Modifier.fillMaxWidth().heightIn(max = 260.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF16213A)).padding(14.dp)
                    ) {
                        Text(
                            crashLog, color = Color(0xFFE8EEF8), fontSize = 11.sp,
                            modifier = Modifier.verticalScroll(rememberScrollState())
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
                SafeStartupButton("Open TeleCloud") {
                    runCatching { File(context.filesDir, "last_crash.txt").delete() }
                    opened = true
                }
                Spacer(Modifier.height(12.dp))
                SafeStartupButton("Open in safe mode", secondary = true) { opened = false }
                Spacer(Modifier.height(12.dp))
                Text(
                    "Safe mode keeps Telegram, backup and scanning off until you use them.",
                    color = Color(0xFF8FA0B8), fontSize = 12.sp, textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun SafeStartupButton(label: String, secondary: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(27.dp))
            .background(if (secondary) Color(0xFF1D2A44) else Color(0xFF2F7CF6))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

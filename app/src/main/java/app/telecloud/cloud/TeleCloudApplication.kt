package app.telecloud.cloud
import android.app.Application
import android.content.Context
import com.google.mlkit.common.MlKit
import java.io.File
import androidx.work.Configuration
import androidx.work.WorkManager
/** v0.6.1 crash hardening: no heavy init at process start. ML Kit
 *  provider auto-init is removed in the manifest; OCR/face call
 *  [ensureMlKit] lazily, guarded, only when the user opens them. */
class TeleCloudApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                File(filesDir, "last_crash.txt").writeText(
                    error.javaClass.name + ": " + (error.message ?: "") + "\n" +
                    error.stackTrace.take(25).joinToString("\n") { it.toString() })
            }
            previous?.uncaughtException(thread, error)
        }
    }
}
@Volatile private var mlKitReady = false
fun ensureMlKit(context: Context): Boolean {
    if (mlKitReady) return true
    return try { MlKit.initialize(context.applicationContext); mlKitReady = true; true }
    catch (e: Throwable) { TcLog.w("mlkit_init", e); false }
}

@Volatile private var workManagerReady = false
/** WorkManager startup initializer is removed from the manifest so it
 *  cannot crash process start; initialize lazily on first real use. */
fun tcWorkManager(context: Context): WorkManager {
    if (!workManagerReady) synchronized(TeleCloudApplication::class.java) {
        if (!workManagerReady) {
            runCatching { WorkManager.initialize(context.applicationContext, Configuration.Builder().build()) }
            workManagerReady = true
        }
    }
    return WorkManager.getInstance(context.applicationContext)
}

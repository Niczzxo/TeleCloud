package app.telecloud.cloud

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Regression guard for the v0.6.2 device crash log:
 * AutoSyncWorker requests FOREGROUND_SERVICE_TYPE_DATA_SYNC (0x1), but
 * WorkManager's SystemForegroundService declared no type (0x0), so
 * Android threw IllegalArgumentException and killed the app. */
class ForegroundServiceManifestTest {
    @Test
    fun workManagerForegroundServiceDeclaresDataSync() {
        var dir: File? = File("").absoluteFile
        var manifest: File? = null
        while (dir != null && manifest == null) {
            listOf(
                File(dir, "app/src/main/AndroidManifest.xml"),
                File(dir, "src/main/AndroidManifest.xml")
            ).firstOrNull { it.isFile }?.let { manifest = it }
            dir = dir.parentFile
        }
        val text = requireNotNull(manifest) { "AndroidManifest.xml not found" }.readText()
        assertTrue(text.contains("androidx.work.impl.foreground.SystemForegroundService"))
        assertTrue(text.contains("android:foregroundServiceType=\"dataSync\""))
        assertTrue(text.contains("android.permission.FOREGROUND_SERVICE_DATA_SYNC"))
    }
}

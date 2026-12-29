package app.telecloud.cloud

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Owner removed (v0.6.7): backup folder toggles (item 1) and the safe
 * startup gate (item 5). Backup stays on for all folders. */
class RemovedExtrasTest {
    private fun source(name: String): String {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            listOf(
                File(dir, "app/src/main/java/app/telecloud/cloud/$name"),
                File(dir, "src/main/java/app/telecloud/cloud/$name")
            ).firstOrNull { it.isFile }?.let { return it.readText() }
            dir = dir.parentFile
        }
        error("$name not found")
    }

    @Test
    fun safeStartupGateRemoved() {
        val main = source("MainActivity.kt")
        assertFalse(main.contains("SafeStartupGate"))
        assertFalse(main.contains("heavyInitEnabled"))
        assertFalse(main.contains("Open in safe mode"))
    }

    @Test
    fun backupFolderTogglesRemovedBackupStaysOn() {
        val sync = source("AutoSync.kt")
        assertFalse(sync.contains("Choose folders"))
        assertFalse(sync.contains("selectedFolders"))
        assertTrue(sync.contains("getBoolean(\"enabled\", true)"))
    }
}

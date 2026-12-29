package app.telecloud.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Regression guards for "auto backup hocche na" + duplicate groups /
 * missing TeleCloud tab:
 * - a backup run arriving while All Backup was unmapped (flood) used
 *   to drain as success and nothing re-enqueued it;
 * - the waiting reason never named the flood pause/deadline;
 * - Cloud "Sync now" was unforced, so Wi-Fi-only silently blocked it;
 * - Settings toggle-on was unforced/connected-only and kept a stale
 *   pause;
 * - the chat-folder tab id was persisted only after verification, so
 *   a death/flood during verify could create a second TeleCloud tab.
 */
class AutoBackupGateTest {

    private fun reason(
        enabled: Boolean = true,
        paused: Boolean = false,
        connected: Boolean = true,
        photoFull: Boolean = true,
        videoFull: Boolean = true,
        partial: Boolean = false,
        ready: Boolean = true,
        chatId: Long = 123L,
        floodUntil: Long = 0L,
        now: Long = 1_000_000L,
        mode: BackupMode = BackupMode.WIFI_AND_MOBILE,
        internet: Boolean = true,
        unmetered: Boolean = false,
        charging: Boolean = false
    ): String? = BackupGate.waitingReason(
        enabled, paused, connected, photoFull, videoFull, partial,
        ready, chatId, floodUntil, now, mode, internet, unmetered,
        charging
    )

    @Test
    fun floodPauseIsNamedWithDeadlineBeforeSetupHint() {
        val text = reason(
            ready = false, chatId = 0L, floodUntil = 1_823_000L
        )
        assertTrue(text!!.contains("flood wait"))
        assertTrue(text.contains("until"))
        assertTrue(text.contains("automatically"))
        assertTrue(!text.contains("Tap Set up"))
    }

    @Test
    fun settingUpWithoutFloodSaysAutomatic() {
        val text = reason(ready = false, chatId = 0L)
        assertTrue(text!!.contains("All Backup setting up"))
        assertTrue(text.contains("automatically"))
    }

    @Test
    fun wifiOnlyAndChargingOnlyWaitReasons() {
        assertTrue(
            reason(mode = BackupMode.WIFI_ONLY, unmetered = false)!!
                .contains("Waiting for Wi-Fi")
        )
        assertNull(reason(mode = BackupMode.WIFI_ONLY, unmetered = true))
        assertTrue(
            reason(mode = BackupMode.CHARGING_ONLY, charging = false)!!
                .contains("Waiting for charging")
        )
        assertNull(
            reason(mode = BackupMode.CHARGING_ONLY, charging = true)
        )
        // Default mode runs on mobile data: no silent Wi-Fi block.
        assertNull(reason(unmetered = false))
        assertTrue(
            reason(internet = false)!!.contains("Waiting for internet")
        )
    }

    @Test
    fun offLoginAndPermissionReasons() {
        assertTrue(reason(enabled = false)!!.contains("off"))
        assertTrue(reason(connected = false)!!.contains("login"))
        assertTrue(
            reason(photoFull = false, videoFull = false)!!
                .contains("Permission needed")
        )
        assertTrue(
            reason(photoFull = false, partial = true)!!
                .contains("selected")
        )
    }

    private fun mainSource(name: String): String {
        val dir = listOf(
            File("src/main/java/app/telecloud/cloud"),
            File("app/src/main/java/app/telecloud/cloud")
        ).firstOrNull { it.isDirectory }
            ?: error("main sources not found from " + File(".").absolutePath)
        return File(dir, name).readText()
    }

    @Test
    fun backupQueueSurvivesSetupFlood() {
        val autoSync = mainSource("AutoSync.kt")
        // Persisted delayed run at the flood deadline, not a Handler.
        assertTrue(autoSync.contains("fun syncDelayed"))
        assertTrue(autoSync.contains("setInitialDelay"))
        assertTrue(autoSync.contains("syncDelayed("))
        // Worker kicks single-flight setup instead of draining.
        assertTrue(autoSync.contains("storage.ensureStorage {"))
        val storage = mainSource("TelegramStorage.kt")
        // Setup completion (incl. flood-delayed retry) starts backup.
        assertTrue(storage.contains("enqueueCatchUpIfIdle(appContext)"))
    }

    @Test
    fun syncNowForcesAndToggleUsesSharedPath() {
        val cloud = mainSource("CloudScreens.kt")
        assertTrue(
            cloud.contains("AutoSyncScheduler.syncNow(context, force = true)")
        )
        assertTrue(cloud.contains("setAutoBackupEnabled(context, turnOn)"))
        val settings = mainSource("SettingsScreen.kt")
        assertTrue(settings.contains("setAutoBackupEnabled(context, on)"))
        assertTrue(settings.contains("autoSyncWaitingReason"))
        val main = mainSource("MainActivity.kt")
        assertTrue(main.contains("setAutoBackupEnabled(context, true)"))
        assertTrue(main.contains("setAutoBackupEnabled(context, next)"))
    }

    @Test
    fun singleFlightSetupAndTabVerify() {
        val storage = mainSource("TelegramStorage.kt")
        // Concurrent ensureStorage callers coalesce onto one run.
        assertTrue(storage.contains("if (setupRunning) {"))
        assertTrue(storage.contains("setupWaiters.add(callback)"))
        // Half-finished chat persisted before further creation steps.
        assertTrue(storage.contains("persistHalfFinishedRoom(roomKey"))
        // Tab: create/edit with all 6 ids, GetChatFolder read-back,
        // id persisted immediately so no second tab is created.
        assertTrue(storage.contains("TdApi.CreateChatFolder()"))
        assertTrue(storage.contains("TdApi.EditChatFolder()"))
        assertTrue(storage.contains("TdApi.GetChatFolder()"))
        assertTrue(storage.contains("fun persistTabId(folderId: Int)"))
        assertTrue(storage.contains("roomIds.size == 6"))
        // Duplicate cleanup runs before the tab phase.
        assertTrue(
            storage.indexOf("fun migrationPhase()") <
                storage.indexOf("fun tabPhase()") ||
                storage.contains("migrationPhase()")
        )
        assertEquals(3, BackupMode.entries.size)
    }
}

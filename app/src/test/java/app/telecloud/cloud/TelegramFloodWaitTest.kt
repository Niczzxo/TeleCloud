package app.telecloud.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Regression guard for the All Backup flood bug: setup hit
 * "Too Many Requests: retry after 823", retried on a 1.5/3/6s
 * backoff, and every attempt created a NEW basic group because the
 * half-finished chat id was never persisted, leaving dozens of
 * duplicate "TeleCloud All Backup" supergroups and a red error
 * wall. These tests pin flood parsing, the persisted pause, the
 * half-finished resume order, duplicate-cleanup eligibility, and
 * the one calm status line.
 */
class TelegramFloodWaitTest {

    @Test
    fun parsesRetryAfterSeconds() {
        assertEquals(
            823L,
            TelegramFloodWait.retryAfterSeconds(
                "Too Many Requests: retry after 823"
            )
        )
        assertEquals(
            45L,
            TelegramFloodWait.retryAfterSeconds("FLOOD_WAIT_45")
        )
        assertTrue(
            TelegramFloodWait.isFlood(
                "Too Many Requests: retry after 823"
            )
        )
        assertFalse(TelegramFloodWait.isFlood("CHAT_NOT_FOUND"))
        assertEquals(
            null, TelegramFloodWait.retryAfterSeconds("CHAT_NOT_FOUND")
        )
    }

    @Test
    fun floodPauseCoversFullRetryAfter() {
        val now = 1_000_000L
        val next = TelegramFloodWait.nextRetryAtMs(
            now, "Too Many Requests: retry after 823"
        )
        assertTrue(next >= now + 823_000L)
        assertTrue(TelegramFloodWait.isPaused(now, next))
        assertTrue(TelegramFloodWait.isPaused(now + 800_000L, next))
        assertFalse(TelegramFloodWait.isPaused(next, next))
        // The retry delay is the whole pause, never the short backoff.
        val delay = AutoSetupRetry.retryDelayMs(1, now, next)
        assertTrue(delay >= 823_000L)
    }

    @Test
    fun nonFloodBackoffIsExponentialAndNotHammering() {
        assertTrue(AutoSetupRetry.delayMs(1) >= 10_000L)
        assertEquals(
            AutoSetupRetry.delayMs(1) * 2, AutoSetupRetry.delayMs(2)
        )
        assertEquals(
            AutoSetupRetry.delayMs(2) * 2, AutoSetupRetry.delayMs(3)
        )
        assertEquals(emptyList<String>(), AutoSetupRetry.selfCheck())
    }

    @Test
    fun calmStatusIsOneShortLine() {
        assertEquals(
            "All Backup setup paused by Telegram. " +
                "Retrying in about 14 min.",
            TelegramFloodWait.calmMessage("TeleCloud All Backup", 823L)
        )
        // The raw flood wall, repeated per room, collapses to it.
        val wall = listOf(
            "TeleCloud Photos", "TeleCloud All Backup"
        ).joinToString(" ") {
            "Could not set up the \"$it\" group: Too Many Requests: " +
                "retry after 823. TeleCloud will retry automatically."
        }
        val short = SetupErrorText.short(wall)
        assertTrue(short.length <= 80)
        assertFalse(short.contains("Too Many Requests"))
        assertEquals(1, short.split("paused by Telegram").size - 1)
    }

    @Test
    fun halfFinishedChatResumesBeforeAnyCreation() {
        // Mapped first, then the persisted half-finished chat, then
        // pending old ids; duplicates and zeroes removed.
        assertEquals(
            listOf(10L, 20L, 30L),
            HalfFinishedRoom.resumeOrder(10L, 20L, listOf(20L, 30L, 0L))
        )
        assertEquals(
            listOf(20L),
            HalfFinishedRoom.resumeOrder(0L, 20L, emptyList())
        )
        // A half-finished chat blocks creating a new group.
        assertFalse(
            HalfFinishedRoom.shouldCreateNew(
                resumeCandidates = listOf(20L),
                provenExistingByTitle = 0,
                chatIndexComplete = true
            )
        )
        // A proven existing group by title also blocks creation.
        assertFalse(
            HalfFinishedRoom.shouldCreateNew(
                resumeCandidates = emptyList(),
                provenExistingByTitle = 1,
                chatIndexComplete = true
            )
        )
        // Creation only when nothing exists and the check is complete.
        assertTrue(
            HalfFinishedRoom.shouldCreateNew(
                resumeCandidates = emptyList(),
                provenExistingByTitle = 0,
                chatIndexComplete = true
            )
        )
        assertFalse(
            HalfFinishedRoom.shouldCreateNew(
                resumeCandidates = emptyList(),
                provenExistingByTitle = 0,
                chatIndexComplete = false
            )
        )
    }

    @Test
    fun duplicateCleanupOnlyForProvenEmptyNonKeeper() {
        fun eligible(
            exactTitle: Boolean = true,
            marker: Boolean = true,
            creator: Boolean = true,
            keeper: Boolean = false,
            complete: Boolean = true,
            userMessages: Int = 0
        ) = DuplicateGroupCleanup.isEligible(
            exactTitle, marker, creator, keeper, complete, userMessages
        )
        assertTrue(eligible())
        assertFalse("keeper is never deleted", eligible(keeper = true))
        assertFalse(
            "a group with files is never deleted outright",
            eligible(userMessages = 1)
        )
        assertFalse("marker required", eligible(marker = false))
        assertFalse("creator proof required", eligible(creator = false))
        assertFalse("exact title required", eligible(exactTitle = false))
        assertFalse(
            "history must be fully checked", eligible(complete = false)
        )
        assertTrue(DuplicateGroupCleanup.MAX_DELETES_PER_RUN in 1..10)
        assertTrue(DuplicateGroupCleanup.DELETE_DELAY_MS >= 1000L)
    }

    @Test
    fun sourcePersistsHalfFinishedAndFloodPause() {
        val roots = listOf(
            File("src/main/java/app/telecloud/cloud"),
            File("app/src/main/java/app/telecloud/cloud")
        )
        val dir = roots.firstOrNull { it.isDirectory }
            ?: throw AssertionError(
                "main sources not found from " + File(".").absolutePath
            )
        val storage = File(dir, "TelegramStorage.kt").readText()

        // Persisted immediately after basic-group creation, before
        // the chat is even read back.
        val createdHook = storage.indexOf("onChatIdKnown(created.chatId)")
        val getChat = storage.indexOf(
            "send(TdApi.GetChat(created.chatId))"
        )
        assertTrue(createdHook >= 0 && getChat > createdHook)
        // Persisted again with the upgraded id, before verification
        // (which contains the forum toggle).
        val upgradedHook = storage.indexOf("onChatIdKnown(upgraded.id)")
        val verifyAfterUpgrade = storage.indexOf(
            "verifySupergroup(\n                            upgraded"
        )
        assertTrue(upgradedHook >= 0)
        assertTrue(
            verifyAfterUpgrade < 0 || verifyAfterUpgrade > upgradedHook
        )
        // The hook writes per-room SharedPreferences synchronously.
        assertTrue(storage.contains("half_finished_room_chat_ids"))
        assertTrue(storage.contains("persistHalfFinishedRoom(roomKey, chatId)"))
        // Flood deadline persisted and gated in ensureStorage.
        assertTrue(storage.contains("setup_next_retry_at_ms"))
        assertTrue(storage.contains("recordFloodWait(result.message)"))
        assertTrue(storage.contains("if (isFloodPaused())"))
        // No short hammering backoff remains.
        assertFalse(storage.contains("1 -> 1500L"))
        assertFalse(storage.contains("2 -> 3000L"))
    }
}

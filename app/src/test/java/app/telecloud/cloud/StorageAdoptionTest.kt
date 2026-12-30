package app.telecloud.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v0.5.1 regression guards for Rafsan's three storage issues:
 * 1. reinstall/login recreated everything instead of adopting the
 *    existing TeleCloud groups/topics/tab from Telegram;
 * 2. a group-logo flood wait (retry after 759) showed as a red
 *    error wall on an unrelated linked-group screen and blocked
 *    setup/tab;
 * 3. pre-existing linked groups/channels opened as "Files 0"
 *    while their data existed older in history.
 */
class StorageAdoptionTest {

    // ---------- 1. adoption decision logic ----------

    @Test
    fun roomAdoptionNeedsExactTitleMarkerCreatorForum() {
        fun verdict(
            exactTitle: Boolean = true,
            marker: Boolean = true,
            creator: Boolean = true,
            channel: Boolean = false,
            forum: Boolean = true,
            basic: Boolean = false
        ) = TeleCloudAdoption.roomVerdict(
            exactTitle, marker, creator, channel, forum, basic
        )
        assertEquals(
            TeleCloudAdoption.RoomVerdict.ADOPT_FORUM_GROUP, verdict()
        )
        assertEquals(
            TeleCloudAdoption.RoomVerdict.LEAVE_ALONE,
            verdict(exactTitle = false)
        )
        // Markerless exact-title group created by this account:
        // reuse the one group, never create a duplicate.
        assertEquals(
            TeleCloudAdoption.RoomVerdict.ADOPT_FORUM_GROUP,
            verdict(marker = false)
        )
        assertEquals(
            TeleCloudAdoption.RoomVerdict.RESUME_AND_UPGRADE,
            verdict(marker = false, basic = true, forum = false)
        )
        assertEquals(
            TeleCloudAdoption.RoomVerdict.LEAVE_ALONE,
            verdict(marker = false, channel = true)
        )
        assertEquals(
            TeleCloudAdoption.RoomVerdict.LEAVE_ALONE,
            verdict(creator = false)
        )
        assertEquals(
            TeleCloudAdoption.RoomVerdict.MIGRATE_CHANNEL,
            verdict(channel = true)
        )
        assertEquals(
            TeleCloudAdoption.RoomVerdict.RESUME_AND_UPGRADE,
            verdict(forum = false)
        )
        assertEquals(
            TeleCloudAdoption.RoomVerdict.RESUME_AND_UPGRADE,
            verdict(basic = true, forum = false)
        )
    }

    @Test
    fun descriptionMarkerIsExactPhraseNotAnyMention() {
        assertTrue(
            TeleCloudAdoption.hasDescriptionMarker(
                "Private TeleCloud storage room. " +
                    "Files here belong to your account."
            )
        )
        assertTrue(
            TeleCloudAdoption.hasDescriptionMarker(
                "Private file storage created by TeleCloud"
            )
        )
        assertFalse(
            TeleCloudAdoption.hasDescriptionMarker(
                "My TeleCloud fan group"
            )
        )
        assertFalse(TeleCloudAdoption.hasDescriptionMarker(""))
        assertFalse(TeleCloudAdoption.hasDescriptionMarker(null))
    }

    @Test
    fun createRoomOnlyWhenSearchProvablyFoundNothing() {
        // Index complete, nothing proven, nothing unknown: create.
        assertTrue(
            TeleCloudAdoption.shouldCreateRoom(0, 0, indexComplete = true)
        )
        // Existing proven group: adopt, never create.
        assertFalse(
            TeleCloudAdoption.shouldCreateRoom(1, 0, indexComplete = true)
        )
        // A candidate whose proof could not be checked blocks
        // creation (it may be the real group).
        assertFalse(
            TeleCloudAdoption.shouldCreateRoom(0, 1, indexComplete = true)
        )
        // Incomplete index (lists not fully loaded / truncated)
        // blocks creation: absence was not proven.
        assertFalse(
            TeleCloudAdoption.shouldCreateRoom(0, 0, indexComplete = false)
        )
        assertTrue(
            TeleCloudAdoption.chatIndexComplete(
                mainFullyLoaded = true,
                archiveFullyLoaded = true,
                readTruncated = false
            )
        )
        assertFalse(
            TeleCloudAdoption.chatIndexComplete(
                mainFullyLoaded = true,
                archiveFullyLoaded = false,
                readTruncated = false
            )
        )
        assertFalse(
            TeleCloudAdoption.chatIndexComplete(
                mainFullyLoaded = true,
                archiveFullyLoaded = true,
                readTruncated = true
            )
        )
    }

    private fun topic(
        id: Int,
        name: String,
        general: Boolean = false,
        closed: Boolean = false,
        creator: Boolean = true,
        file: Boolean = false,
        date: Int = 0
    ) = TeleCloudAdoption.TopicCandidate(
        id, name, general, closed, creator, file, date
    )

    @Test
    fun defaultTopicAdoptionIsExactNameAndSkipsFolderTopics() {
        val topics = listOf(
            topic(1, "General", general = true),
            topic(2, "photos", file = true, date = 100),
            topic(3, "Photos", date = 10),
            topic(4, "Photos", file = true, date = 5),
            topic(5, "Photos", file = true, date = 50)
        )
        // Exact name only; the one holding files and newest wins.
        assertEquals(
            5,
            TeleCloudAdoption.chooseDefaultTopic(
                topics, "Photos", emptySet(), mappedTopicId = 0
            )?.topicId
        )
        // A known folder topic is never adopted as the default.
        assertEquals(
            4,
            TeleCloudAdoption.chooseDefaultTopic(
                topics, "Photos", setOf(5), mappedTopicId = 0
            )?.topicId
        )
        // No exact-name topic: create only the missing default.
        assertNull(
            TeleCloudAdoption.chooseDefaultTopic(
                listOf(topic(2, "photos")), "Photos", emptySet(), 0
            )
        )
    }

    @Test
    fun folderTopicRediscoveryOnlyOnFreshInstallSignature() {
        assertTrue(
            TeleCloudAdoption.shouldRediscoverFolderTopics(0, 0)
        )
        // Folders exist on this device: a deleted folder must not
        // be resurrected from its leftover topic.
        assertFalse(
            TeleCloudAdoption.shouldRediscoverFolderTopics(3, 0)
        )
        assertFalse(
            TeleCloudAdoption.shouldRediscoverFolderTopics(0, 2)
        )
        val legacy = setOf("Camera", "Screenshots")
        assertTrue(
            TeleCloudAdoption.isRediscoverableFolderTopic(
                topic(9, "Family"), defaultTopicId = 3,
                defaultTopicName = "Photos", legacyTopicNames = legacy
            )
        )
        assertFalse(
            TeleCloudAdoption.isRediscoverableFolderTopic(
                topic(3, "Photos"), 3, "Photos", legacy
            )
        )
        assertFalse(
            TeleCloudAdoption.isRediscoverableFolderTopic(
                topic(9, "Camera"), 3, "Photos", legacy
            )
        )
        assertFalse(
            TeleCloudAdoption.isRediscoverableFolderTopic(
                topic(9, "Family", closed = true), 3, "Photos", legacy
            )
        )
        assertFalse(
            TeleCloudAdoption.isRediscoverableFolderTopic(
                topic(9, "Family", creator = false), 3, "Photos", legacy
            )
        )
        assertFalse(
            TeleCloudAdoption.isRediscoverableFolderTopic(
                topic(9, "General", general = true), 3, "Photos", legacy
            )
        )
        // Deterministic id: rediscovery twice makes one folder.
        assertEquals(
            TeleCloudAdoption.rediscoveredFolderId(-100L, 9),
            TeleCloudAdoption.rediscoveredFolderId(-100L, 9)
        )
    }

    @Test
    fun tabAdoptionByExactNamePlusGroupIdsInside() {
        val rooms = setOf(11L, 12L, 13L, 14L, 15L, 16L)
        fun tab(
            id: Int,
            name: String,
            included: Set<Long>,
            persisted: Boolean = false
        ) = TeleCloudAdoption.TabCandidate(id, name, included, persisted)

        // The tab holding the 6 groups wins over an empty namesake.
        assertEquals(
            2,
            TeleCloudAdoption.chooseTab(
                listOf(
                    tab(1, "TeleCloud", emptySet()),
                    tab(2, "TeleCloud", rooms)
                ),
                rooms, emptySet()
            )?.folderId
        )
        // A single exact-name tab is adopted even with stale ids
        // (groups recreated), never a second TeleCloud tab.
        assertEquals(
            1,
            TeleCloudAdoption.chooseTab(
                listOf(tab(1, "TeleCloud", setOf(99L))),
                rooms, setOf(99L)
            )?.folderId
        )
        // Case-different user tab is not ours.
        assertNull(
            TeleCloudAdoption.chooseTab(
                listOf(tab(1, "telecloud", rooms)), rooms, emptySet()
            )
        )
        // Persisted tab renamed by the user but holding the groups
        // is still the TeleCloud tab.
        assertEquals(
            7,
            TeleCloudAdoption.chooseTab(
                listOf(tab(7, "My cloud", rooms, persisted = true)),
                rooms, emptySet()
            )?.folderId
        )
        // Persisted id holding none of the groups and not named
        // TeleCloud does not qualify.
        assertNull(
            TeleCloudAdoption.chooseTab(
                listOf(tab(7, "Other", setOf(1L), persisted = true)),
                rooms, emptySet()
            )
        )
        assertNull(
            TeleCloudAdoption.chooseTab(emptyList(), rooms, emptySet())
        )
    }

    // ---------- 2. logo flood: calm, separate, non-blocking ----------

    @Test
    fun logoFlood759IsAbout13MinutesOneCalmLine() {
        assertEquals(
            "Group logo paused by Telegram. Retrying in about 13 min.",
            TelegramFloodWait.logoCalmMessage(759L)
        )
        val wall = "TeleCloud storage setup: Group logo failed for " +
            "TeleCloud All Backup: Telegram asked to slow down " +
            "(flood wait): Too Many Requests: retry after 759. " +
            "TeleCloud will retry automatically."
        val short = SetupErrorText.short(wall)
        assertEquals(
            "Group logo paused by Telegram. Retrying in about 13 min.",
            short
        )
        assertFalse(short.contains("Too Many Requests"))
        assertFalse(short.contains("759"))
    }

    // ---------- 3. history paging: short page is not the end ----------

    @Test
    fun shortHistoryPageNeverMeansEmptyChat() {
        // Newest slice after reinstall: 12 text messages, files
        // older on the server. History has NOT ended.
        val short = HistoryPaging.decide(
            rawCount = 12, oldestMessageId = 500L, fromMessageId = 0L
        )
        assertTrue(short.canLoadMore)
        assertFalse(short.historyEnded)
        assertEquals(500L, short.nextFromMessageId)
        assertTrue(
            HistoryPaging.shouldFetchAnotherPage(
                collectedFiles = 0, pageLimit = 100,
                pagesScanned = 1, maxPages = 50, decision = short
            )
        )
        // Empty page ends history.
        val empty = HistoryPaging.decide(0, 0L, 500L)
        assertTrue(empty.historyEnded)
        assertFalse(empty.canLoadMore)
        // Page holding only the from-message ends history.
        val onlyFrom = HistoryPaging.decide(1, 500L, 500L)
        assertTrue(onlyFrom.historyEnded)
        // Full file page stops fetching more for this listing.
        assertFalse(
            HistoryPaging.shouldFetchAnotherPage(
                collectedFiles = 100, pageLimit = 100,
                pagesScanned = 1, maxPages = 50, decision = short
            )
        )
        // Safety cap stops the call but canLoadMore stays honest.
        assertFalse(
            HistoryPaging.shouldFetchAnotherPage(
                collectedFiles = 0, pageLimit = 100,
                pagesScanned = 50, maxPages = 50, decision = short
            )
        )
        assertTrue(short.canLoadMore)
    }

    // ---------- source guards ----------

    private fun mainDir(): File {
        val roots = listOf(
            File("src/main/java/app/telecloud/cloud"),
            File("app/src/main/java/app/telecloud/cloud")
        )
        return roots.firstOrNull { it.isDirectory }
            ?: throw AssertionError(
                "main sources not found from " + File(".").absolutePath
            )
    }

    @Test
    fun setupStatusNeverLeaksOntoOtherScreens() {
        val dir = mainDir()
        val main = File(dir, "MainActivity.kt").readText()
        // No global-message setup status, no detail banner.
        assertFalse(main.contains("detailSetupMessage"))
        assertFalse(main.contains("val failureMessage = state.message"))
        assertFalse(
            main.contains(
                "message = SetupErrorText.short(progress.message)"
            )
        )
        // Exact file-history error is shown, not shortened.
        assertFalse(main.contains("SetupErrorText.short(error)"))
        val storage = File(dir, "TelegramStorage.kt").readText()
        // Logo flood has its own deadline and never enters the
        // setup failures that block the tab.
        assertTrue(storage.contains("logo_next_retry_at_ms"))
        assertTrue(storage.contains("recordSetupFlood = false"))
        assertFalse(storage.contains("failures.add(message)\n                                    completedSteps++\n                                    persistLayout(snapshot())\n                                    progress(message, warning = true)\n                                    logoStep(index + 1)"))
    }

    @Test
    fun adoptionSearchCoversAllListsAndTopicPages() {
        val dir = mainDir()
        val storage = File(dir, "TelegramStorage.kt").readText()
        // Main + archive + folder lists, per-title server search.
        assertTrue(storage.contains("TdApi.ChatListArchive()"))
        assertTrue(storage.contains("TdApi.ChatListFolder()"))
        assertTrue(storage.contains("SearchChatsOnServer"))
        assertTrue(storage.contains("ALL_BACKUP_TITLE, CHAT_FOLDER_NAME"))
        // Topic listing pages with the offset triple.
        assertTrue(storage.contains("offsetForumTopicId = last.info.forumTopicId"))
        assertTrue(storage.contains("topics.totalCount"))
        // No short-page-equals-end history rule remains.
        assertFalse(storage.contains("canLoadMore = raw.size >= 100"))
        assertFalse(storage.contains("historyComplete = messages.size < 100"))
        assertFalse(storage.contains("page.size < 100 -> callback"))
        val manager = File(dir, "TelegramClientManager.kt").readText()
        assertTrue(manager.contains("knownChatFolderInfos"))
        assertTrue(manager.contains("TdApi.LoadChats()"))
        assertFalse(manager.contains("page.size >= 100"))
        // Thumbnails come from history content types.
        assertTrue(manager.contains("content.video.thumbnail"))
        assertTrue(manager.contains("content.document.thumbnail"))
        assertTrue(manager.contains("content.photo.sizes"))
        assertTrue(storage.contains("content.videoNote.thumbnail"))
    }
}

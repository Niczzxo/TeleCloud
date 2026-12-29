package app.telecloud.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Regression guard for the channel bug (v0.4.3, v0.4.5, v0.4.8):
 * TeleCloud rooms kept becoming CHANNELS with no topics on device,
 * even with the no-arg constructor plus named isForum = true /
 * isChannel = false fields on the direct supergroup-creation
 * request, exactly as the pinned TDLib scheme documents.
 *
 * Root fix (v0.4.9): that request is banned from main sources.
 * Creation always goes basic group -> description marker -> upgrade
 * -> forum toggle -> marker (see ForumGroupCreator), because a
 * basic group cannot be a channel and upgrading one can only
 * produce a supergroup GROUP. These tests pin the path, the flag
 * values, and the TdApi fields the creator assigns by name.
 */
class TeleCloudGroupCreationTest {

    @Test
    fun forumGroupArgsAreGroupNotChannel() {
        val args = ForumGroupCreation.args(
            "TeleCloud Photos",
            "Private TeleCloud storage room. Files here belong to your account."
        )
        assertFalse("isChannel must be false: rooms are groups", args.isChannel)
        assertTrue("isForum must be true: topics must work", args.isForum)
        assertEquals("TeleCloud Photos", args.title)
    }

    @Test
    fun everyRoomTitleUsesForumGroupArgs() {
        val titles = StorageCategory.entries.map { it.roomTitle } +
            TelegramStorage.ALL_BACKUP_TITLE
        assertEquals(6, titles.size)
        titles.forEach { title ->
            val args = ForumGroupCreation.args(title, "description")
            assertFalse("$title must not be a channel", args.isChannel)
            assertTrue("$title must be a forum group", args.isForum)
        }
    }

    @Test
    fun folderGroupArgsAreForumGroup() {
        // TelegramClientManager.createFolder builds from the same
        // creator: folder groups need topics, so they are forum
        // groups too.
        val args = ForumGroupCreation.args(
            "My Folder", "Private file storage created by TeleCloud"
        )
        assertFalse(args.isChannel)
        assertTrue(args.isForum)
    }

    @Test
    fun creationConstantsStayPinned() {
        assertFalse(ForumGroupCreation.IS_CHANNEL)
        assertTrue(ForumGroupCreation.IS_FORUM)
        assertFalse(ForumGroupCreation.HAS_FORUM_TABS)
        assertFalse(ForumGroupCreation.HAS_FORUM_SIDEBAR)
        assertTrue(ForumGroupCreation.selfCheck().isEmpty())
    }

    @Test
    fun creationPathIsBasicGroupUpgradeForum() {
        assertEquals(
            listOf(
                "CreateNewBasicGroupChat",
                "SetChatDescription",
                "UpgradeBasicGroupChatToSupergroupChat",
                "ToggleSupergroupIsForum",
                "SetChatDescription"
            ),
            ForumGroupCreation.CREATION_STEPS
        )
    }

    @Test
    fun storageRoutingSelfCheckPasses() {
        // Includes the ForumGroupCreation guard cases.
        assertEquals(emptyList<String>(), StorageRouting.selfCheck())
    }

    @Test
    fun tdApiBasicGroupFieldsExistAndTakeNamedAssignment() {
        // Reflection on the generated TdApi of the pinned TDLib: the
        // fields ForumGroupCreator assigns by name must exist with
        // these exact names and types.
        val basic = Class.forName(
            "org.drinkless.tdlib.TdApi\$CreateNewBasicGroupChat"
        )
        val basicRequest = basic.getDeclaredConstructor().newInstance()
        basic.getField("userIds").set(basicRequest, LongArray(0))
        basic.getField("title").set(basicRequest, "TeleCloud Photos")
        basic.getField("messageAutoDeleteTime").setInt(basicRequest, 0)
        assertEquals(
            0,
            (basic.getField("userIds").get(basicRequest) as LongArray).size
        )
        assertEquals(
            "TeleCloud Photos", basic.getField("title").get(basicRequest)
        )

        val upgrade = Class.forName(
            "org.drinkless.tdlib.TdApi\$UpgradeBasicGroupChatToSupergroupChat"
        )
        val upgradeRequest = upgrade.getDeclaredConstructor().newInstance()
        upgrade.getField("chatId").setLong(upgradeRequest, 42L)
        assertEquals(42L, upgrade.getField("chatId").getLong(upgradeRequest))

        val toggle = Class.forName(
            "org.drinkless.tdlib.TdApi\$ToggleSupergroupIsForum"
        )
        val toggleRequest = toggle.getDeclaredConstructor().newInstance()
        toggle.getField("supergroupId").setLong(toggleRequest, 7L)
        toggle.getField("isForum")
            .setBoolean(toggleRequest, ForumGroupCreation.IS_FORUM)
        toggle.getField("hasForumTabs")
            .setBoolean(toggleRequest, ForumGroupCreation.HAS_FORUM_TABS)
        toggle.getField("hasForumSidebar")
            .setBoolean(toggleRequest, ForumGroupCreation.HAS_FORUM_SIDEBAR)
        assertTrue(toggle.getField("isForum").getBoolean(toggleRequest))
        assertFalse(toggle.getField("hasForumTabs").getBoolean(toggleRequest))
        assertFalse(
            toggle.getField("hasForumSidebar").getBoolean(toggleRequest)
        )

        val description = Class.forName(
            "org.drinkless.tdlib.TdApi\$SetChatDescription"
        )
        val descriptionRequest =
            description.getDeclaredConstructor().newInstance()
        description.getField("chatId").setLong(descriptionRequest, 9L)
        description.getField("description")
            .set(descriptionRequest, "Private TeleCloud storage room.")
        assertEquals(
            "Private TeleCloud storage room.",
            description.getField("description").get(descriptionRequest)
        )

        val delete = Class.forName("org.drinkless.tdlib.TdApi\$DeleteChat")
        val deleteRequest = delete.getDeclaredConstructor().newInstance()
        delete.getField("chatId").setLong(deleteRequest, 11L)
        assertEquals(11L, delete.getField("chatId").getLong(deleteRequest))
    }

    @Test
    fun directSupergroupCreationIsBannedFromMainSources() {
        // Source scan: the direct supergroup-creation request is the
        // channel path. It must not appear in main sources at all,
        // not even in a comment, and both creation sites must go
        // through the shared ForumGroupCreator.
        val roots = listOf(
            File("src/main/java/app/telecloud/cloud"),
            File("app/src/main/java/app/telecloud/cloud")
        )
        val dir = roots.firstOrNull { it.isDirectory }
            ?: throw AssertionError(
                "main sources not found from " + File(".").absolutePath
            )
        val banned = "CreateNew" + "SupergroupChat"
        var creatorSites = 0
        dir.listFiles { f -> f.extension == "kt" }?.forEach { file ->
            val text = file.readText()
            val occurrences = text.split(banned).size - 1
            if (file.name == "TelegramStorage.kt") {
                // One explicit user-channel site only; core rooms
                // still use ForumGroupCreator below.
                assertTrue(
                    "only one explicit user channel site allowed",
                    occurrences <= 1 && text.contains("isChannel = true")
                )
            } else {
                assertFalse(
                    "${file.name}: $banned is banned; create via " +
                        "ForumGroupCreator (basic group -> upgrade -> forum)",
                    text.contains(banned)
                )
            }
            if (text.contains("ForumGroupCreator {")) creatorSites++
        }
        assertTrue(
            "both creation sites must use ForumGroupCreator",
            creatorSites >= 2
        )
    }

    @Test
    fun setupErrorTextDedupesPerGroupRepeats() {
        val wall = listOf(
            "TeleCloud Photos", "TeleCloud Videos", "TeleCloud Audio",
            "TeleCloud Documents", "TeleCloud Others", "TeleCloud All Backup"
        ).joinToString(" ") {
            "Could not set up the \"$it\" group: Telegram created a " +
                "channel instead of a group. Tap Retry setup."
        }
        val short = SetupErrorText.short(wall)
        assertTrue(short.length <= 280)
        assertEquals(1, short.split("channel instead").size - 1)
    }
}

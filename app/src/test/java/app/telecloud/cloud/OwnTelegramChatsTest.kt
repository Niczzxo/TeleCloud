package app.telecloud.cloud
import org.junit.Assert.*
import org.junit.Test
class OwnTelegramChatsTest {
    @Test fun onlyCreatorGroupsAndChannels() {
        assertTrue(OwnTelegramChats.include("Group", true))
        assertTrue(OwnTelegramChats.include("Channel", true))
        assertFalse(OwnTelegramChats.include("Group", false))
        assertFalse(OwnTelegramChats.include("Channel", false))
        assertFalse(OwnTelegramChats.include("Private folder", true))
    }
    @Test fun totalFilesIgnoresUnknown() {
        assertEquals(7, OwnTelegramChats.totalFiles(listOf(
            TelegramCloudFolder(1, "A", "Group", 3),
            TelegramCloudFolder(2, "B", "Channel", -1),
            TelegramCloudFolder(3, "C", "Group", 4)
        )))
    }
}

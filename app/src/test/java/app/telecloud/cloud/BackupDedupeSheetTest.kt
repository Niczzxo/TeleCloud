package app.telecloud.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Owner 2026-12-30: same file never backs up again; Link + QR click
 * crash; sheets overlapped the bottom nav.
 * - Dedupe: local hash, cloud caption hash (reinstall/login), and
 *   legacy cloud name+size all block a second upload.
 * - Sheets: TcBottomSheet hosts its own dialog window, so it can
 *   never slide under the nav or crash inside a lazy list item.
 */
class BackupDedupeSheetTest {

    private val hash = "a".repeat(64)

    @Test
    fun captionHashRoundTrips() {
        val caption = BackupDedupe.caption("IMG_1.jpg", hash)
        assertEquals(hash, BackupDedupe.parseCaptionHash(caption))
        assertEquals("IMG_1.jpg", BackupDedupe.caption("IMG_1.jpg", ""))
        assertNull(BackupDedupe.parseCaptionHash("IMG_1.jpg"))
        assertNull(BackupDedupe.parseCaptionHash(null))
    }

    @Test
    fun duplicateByLocalHashCloudHashOrLegacyNameSize() {
        assertTrue(
            BackupDedupe.isDuplicate(
                hash, "IMG_1.jpg", 100, setOf(hash), emptySet(), emptySet()
            )
        )
        // Reinstall/login: local sets wiped, cloud hash still blocks.
        assertTrue(
            BackupDedupe.isDuplicate(
                hash, "IMG_1.jpg", 100, emptySet(), setOf(hash), emptySet()
            )
        )
        // Legacy upload before hash captions: name+size blocks.
        assertTrue(
            BackupDedupe.isDuplicate(
                hash, "IMG_1.jpg", 100, emptySet(), emptySet(),
                setOf(BackupDedupe.nameSizeKey("IMG_1.jpg", 100))
            )
        )
        // Genuinely new file uploads.
        assertFalse(
            BackupDedupe.isDuplicate(
                hash, "IMG_2.jpg", 200, emptySet(), emptySet(),
                setOf(BackupDedupe.nameSizeKey("IMG_1.jpg", 100))
            )
        )
    }

    @Test
    fun sheetHostsOwnDialogWindowAndFolderCardsFixedHeight() {
        val ui = mainSource("UiTheme.kt")
        val sheet = ui.substringAfter("fun TcBottomSheet(")
            .substringBefore("private fun TcBottomSheetContent(")
        assertTrue(sheet.contains("Dialog("))
        assertTrue(sheet.contains("decorFitsSystemWindows = false"))
        val folders = mainSource("CloudFolders.kt")
        assertTrue(folders.contains("modifier.height(154.dp)"))
        assertTrue(folders.contains("Modifier.width(142.dp).height(154.dp)"))
        assertTrue(!folders.contains("heightIn(min = 132.dp)"))
        val cloud = mainSource("CloudScreens.kt")
        assertTrue(cloud.contains("modifier.height(154.dp)"))
        val tools = mainSource("ToolsScreen.kt")
        assertTrue(tools.contains("page = \"section:\""))
        assertTrue(!tools.contains("expandedSmartGroup"))
        val autoSync = mainSource("AutoSync.kt")
        assertTrue(autoSync.contains("backupCloudIndex"))
        assertTrue(autoSync.contains("BackupDedupe.isDuplicate"))
    }

    private fun mainSource(name: String): String {
        val dir = listOf(
            File("src/main/java/app/telecloud/cloud"),
            File("app/src/main/java/app/telecloud/cloud")
        ).firstOrNull { it.isDirectory }
            ?: error("main sources not found from " + File(".").absolutePath)
        return File(dir, name).readText()
    }
}

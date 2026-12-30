package app.telecloud.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Tools header counts must match the HTML UI file: Clean up 3,
 * Files 5 (Downloads/Hidden/Compress/Extract/Apps), More tools 3,
 * Smart tools 7. Feature rows beyond the Files card live in the
 * Smart tools groups, so no selected feature becomes unreachable. */
class ToolsCountsTest {
    private fun toolsSource(): String {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            listOf(
                File(dir, "app/src/main/java/app/telecloud/cloud/ToolsScreen.kt"),
                File(dir, "src/main/java/app/telecloud/cloud/ToolsScreen.kt")
            ).firstOrNull { it.isFile }?.let { return it.readText() }
            dir = dir.parentFile
        }
        error("ToolsScreen.kt not found")
    }

    @Test
    fun filesSectionIsHtmlFiveRows() {
        val s = toolsSource()
        val section = s.substringAfter("val filesSectionRows = listOf(")
            .substringBefore(").mapNotNull")
        val actions = Regex("\"([^\"]+)\"").findAll(section).map { it.groupValues[1] }.toList()
        assertEquals(
            listOf("Downloads", "Hidden files", "Compress", "Extract", "Apps"),
            actions
        )
        assertTrue(s.contains("ToolCard(filesSectionRows, ::openTool)"))
    }

    @Test
    fun toolsSectionsExpandedExactHtml() {
        val s = toolsSource()
        assertTrue(!s.contains("ToolsCollapsibleLabel"))
        assertTrue(!s.contains("expandedToolsSection"))
        val order = listOf(
            "ToolsSectionLabel(\"Clean up\")",
            "ToolsSectionLabel(\"Files\")",
            "ToolsSectionLabel(\"More tools\"",
            "ToolsSectionLabel(\"Smart tools\""
        ).map { s.indexOf(it) }
        assertTrue(order.all { it >= 0 } && order == order.sorted())
        assertTrue(s.contains("AI \\u00b7 QR \\u00b7 backup"))
    }

    @Test
    fun everyFeatureRowReachableFromGroups() {
        val s = toolsSource()
        val fileRowsBlock = s.substringAfter("val fileRows = listOf(")
            .substringBefore("// Smart tools")
        val rows = Regex("ToolRow\\(\"[^\"]+\",.*?\"([^\"]+)\"\\)")
            .findAll(fileRowsBlock).map { it.groupValues[1] }.toList()
        val groupsBlock = s.substringAfter("val smartToolGroups")
            .substringBefore(").map { (label")
        val groupActions = Regex("\"([^\"]+)\"").findAll(groupsBlock)
            .map { it.groupValues[1] }.toSet()
        val reachable = groupActions + setOf(
            "Downloads", "Hidden files", "Compress", "Extract", "Apps",
            "Backup health", "WiFi transfer", "Document scanner",
            "More ideas", "Future lab", "Widget shortcut"
        )
        assertEquals(emptyList<String>(), rows.filter { it !in reachable })
    }
}

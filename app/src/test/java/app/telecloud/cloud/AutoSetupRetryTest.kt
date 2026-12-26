package app.telecloud.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v0.4.8 regression guard: after update/reinstall/relogin the group
 * screen showed "This group is not set up yet. Run TeleCloud storage
 * setup from Cloud overview, then tap Retry" and Retry looped on the
 * same dead error. Setup must be automatic: retry itself while a
 * group is missing, and no screen may instruct a manual setup run.
 */
class AutoSetupRetryTest {

    @Test
    fun missingGroupAutoRetriesWithBackoff() {
        assertTrue(AutoSetupRetry.shouldRetry(1, layoutIsSetUp = false))
        assertTrue(AutoSetupRetry.shouldRetry(2, layoutIsSetUp = false))
        assertTrue(AutoSetupRetry.delayMs(1) < AutoSetupRetry.delayMs(2))
        assertTrue(AutoSetupRetry.delayMs(2) < AutoSetupRetry.delayMs(3))
    }

    @Test
    fun retryIsCappedAndSetUpLayoutDoesNotLoop() {
        assertFalse(
            AutoSetupRetry.shouldRetry(
                AutoSetupRetry.MAX_ATTEMPTS, layoutIsSetUp = false
            )
        )
        assertFalse(AutoSetupRetry.shouldRetry(1, layoutIsSetUp = true))
        assertEquals(emptyList<String>(), AutoSetupRetry.selfCheck())
    }

    @Test
    fun noManualSetupInstructionInMainSources() {
        val roots = listOf(
            File("src/main/java/app/telecloud/cloud"),
            File("app/src/main/java/app/telecloud/cloud")
        )
        val dir = roots.firstOrNull { it.isDirectory }
            ?: throw AssertionError(
                "main sources not found from " + File(".").absolutePath
            )
        val banned = listOf(
            "Run TeleCloud storage setup",
            "storage setup from Cloud overview",
            "tap Set up TeleCloud storage",
            "Tap Retry setup",
            "tap Retry setup",
            "Run setup"
        )
        dir.listFiles { f -> f.extension == "kt" }?.forEach { file ->
            val text = file.readText()
            banned.forEach { phrase ->
                assertFalse(
                    "${file.name} must not instruct manual setup: $phrase",
                    text.contains(phrase)
                )
            }
        }
    }
}

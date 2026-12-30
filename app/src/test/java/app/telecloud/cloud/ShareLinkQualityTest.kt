package app.telecloud.cloud

import org.junit.Assert.*
import org.junit.Test

class ShareLinkQualityTest {
    @Test fun expiryNeverAndDays() {
        assertEquals(0, ShareLinkLogic.expiryEpochSeconds(0, 1_700_000_000_000L))
        assertEquals(1_700_000_000 + 7 * 86400,
            ShareLinkLogic.expiryEpochSeconds(7, 1_700_000_000_000L))
    }
    @Test fun safeTelegramLinksOnly() {
        assertTrue(ShareLinkLogic.isSafeTelegramLink("https://t.me/+abc123"))
        assertTrue(ShareLinkLogic.isSafeTelegramLink("https://t.me/c/123/45"))
        assertFalse(ShareLinkLogic.isSafeTelegramLink("https://evil.example/t.me/x"))
        assertFalse(ShareLinkLogic.isSafeTelegramLink("javascript:alert(1)"))
    }
    @Test fun privateMessageLinkFallback() {
        // Supergroup -1001234567890, TDLib message id = 45 shl 20.
        assertEquals("https://t.me/c/1234567890/45",
            ShareLinkLogic.privateMessageLink(-1001234567890L, 45L shl 20))
        assertTrue(ShareLinkLogic.isSafeTelegramLink(
            ShareLinkLogic.privateMessageLink(-1001234567890L, 45L shl 20)!!))
        // Basic group / user chat / unsent message: no private link.
        assertNull(ShareLinkLogic.privateMessageLink(-123456789L, 45L shl 20))
        assertNull(ShareLinkLogic.privateMessageLink(123456789L, 45L shl 20))
        assertNull(ShareLinkLogic.privateMessageLink(-1001234567890L, 0L))
        assertNull(ShareLinkLogic.privateMessageLink(-1001234567890L, 7L))
    }
    @Test fun deepLinkRoundTrip() {
        val url = "https://t.me/+abc123"
        assertEquals(url, ShareLinkLogic.parseDeepLink(ShareLinkLogic.teleCloudDeepLink(url)))
        assertNull(ShareLinkLogic.parseDeepLink("telecloud://share?url=https%3A%2F%2Fevil.example"))
        assertNull(ShareLinkLogic.parseDeepLink(null))
    }
    @Test fun pinRecordVerifyAndLegacy() {
        val record = PinSecurity.newRecord("1234")
        assertTrue(record.startsWith("pbkdf2:"))
        assertTrue(PinSecurity.verify("1234", record))
        assertFalse(PinSecurity.verify("9999", record))
        val legacy = java.security.MessageDigest.getInstance("SHA-256")
            .digest("telecloud_app_lock:1234".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        assertTrue(PinSecurity.isLegacy(legacy))
        assertTrue(PinSecurity.verify("1234", legacy))
    }
    @Test fun lockoutEscalatesAndCaps() {
        assertEquals(0L, PinLockout.lockMillis(4))
        assertEquals(30_000L, PinLockout.lockMillis(5))
        assertEquals(60_000L, PinLockout.lockMillis(6))
        assertEquals(30 * 60_000L, PinLockout.lockMillis(50))
        assertEquals(0L, PinLockout.remainingMs(1000, 2000))
    }
    @Test fun archiveDetectAllFormats() {
        assertEquals("ZIP", ArchiveLogic.detect("a.zip"))
        assertEquals("7Z", ArchiveLogic.detect("a.7z"))
        assertEquals("RAR", ArchiveLogic.detect("a.rar"))
        assertEquals("TAR.GZ", ArchiveLogic.detect("a.tar.gz"))
        assertEquals("TAR.XZ", ArchiveLogic.detect("a.txz"))
        assertEquals("TAR.BZ2", ArchiveLogic.detect("a.tar.bz2"))
        assertEquals("XZ", ArchiveLogic.detect("a.xz"))
        assertEquals("BZ2", ArchiveLogic.detect("a.bz2"))
        assertEquals("UNKNOWN", ArchiveLogic.detect("a.bin"))
        assertTrue(ArchiveFormat.XZ.singleFileOnly)
        assertFalse(ArchiveFormat.SEVEN_Z.singleFileOnly)
    }
    @Test fun logRedaction() {
        val out = TcLog.redact("pin=1234 phone +8801712345678 ok")
        assertFalse(out.contains("1234"))
        assertFalse(out.contains("1712345678"))
    }
    @Test fun wifiAndContactPayloads() {
        assertEquals("WIFI:T:WPA;S:Home\\;Net;P:p\\:w;;",
            ShareLinkLogic.wifiPayload("Home;Net", "p:w"))
        assertTrue(ShareLinkLogic.contactPayload("Rafsan", "+8801", "a@b.c")
            .contains("FN:Rafsan"))
    }
    @Test fun toolsExtraLogic() {
        assertEquals("Images", ToolsExtraLogic.categoryFor("a.JPG"))
        assertEquals("Archives", ToolsExtraLogic.categoryFor("a.zip"))
        assertTrue(ToolsExtraLogic.snippet("hello TeleCloud world", "telecloud")!!.contains("TeleCloud"))
        assertEquals("Trip-001.jpg", ToolsExtra2Logic.batchName("Trip", 0, "x.jpg"))
        assertEquals(1f, ToolsExtra2Logic.chartFractions(listOf(1, 3)).sum(), 0.001f)
    }
    @Test fun extraLogic56() {
        assertTrue(ToolsExtra5Logic.isIdentityDoc("my-passport.jpg"))
        assertTrue(ToolsExtra5Logic.shouldPauseForBattery(15, false, true))
        assertEquals(100, ToolsExtra6Logic.healthScore(0, false, true))
        assertTrue(ToolsExtra6Logic.darkNow(22, 19, 7))
        assertTrue(ToolsExtra6Logic.storageWarning(1, 100).contains("critical"))
    }
    @Test fun spacingAndMotionTokens() {
        assertEquals(16f, TcSpacing.screen.value)
        assertTrue(TcMotion.SHEET_MS >= 400)
        assertTrue(TcMotion.NAV_MS >= 400)
    }
}
// QR extras payloads are covered in ShareLinkLogicTest below via same file run.

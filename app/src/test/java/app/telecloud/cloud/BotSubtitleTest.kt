package app.telecloud.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BotSubtitleTest {
    @Test fun botUsernameRules() {
        assertTrue(BotDownloadLogic.isValidBotUsername("@TeleCloudFilesBot"))
        assertTrue(BotDownloadLogic.isValidBotUsername("https://t.me/TeleCloudFilesBot"))
        assertFalse(BotDownloadLogic.isValidBotUsername("TeleCloudFiles"))
        assertFalse(BotDownloadLogic.isValidBotUsername("bad name bot"))
        assertFalse(BotDownloadLogic.isValidBotUsername(""))
    }

    @Test fun botCodeAndLink() {
        val code = BotDownloadLogic.newCode()
        assertTrue(BotDownloadLogic.isValidCode(code))
        assertEquals(
            "https://t.me/TeleCloudFilesBot?start=$code",
            BotDownloadLogic.botLink("@TeleCloudFilesBot", code)
        )
        assertEquals("TCREG $code", BotDownloadLogic.registerCommand(code))
    }

    @Test fun srtBuilding() {
        val srt = AutoSubtitleLogic.toSrt(listOf(
            AutoSubtitleLogic.Cue(1000, 3500, "Hello"),
            AutoSubtitleLogic.Cue(4000, 4000, "World")
        ))
        assertTrue(srt.contains("00:00:01,000 --> 00:00:03,500"))
        assertTrue(srt.contains("00:00:04,000 --> 00:00:06,500"))
        assertTrue(srt.contains("Hello"))
    }

    @Test fun tx3gDecode() {
        val payload = byteArrayOf(0, 5) + "Hello".toByteArray()
        assertEquals("Hello", AutoSubtitleLogic.decodeSample(payload))
        assertEquals("Plain", AutoSubtitleLogic.decodeSample("<b>Plain</b>".toByteArray()))
    }
}

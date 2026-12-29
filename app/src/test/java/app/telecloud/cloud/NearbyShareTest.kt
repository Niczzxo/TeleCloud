package app.telecloud.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NearbyShareTest {
    @Test fun offerRoundTrip() {
        val line = NearbyLogic.offerLine("বড় ফাইল (1).mp4", 5_000_000_000L, "Xiaomi Mi 11 Lite")
        val parsed = NearbyLogic.parseOffer(line.trim())!!
        assertEquals("বড় ফাইল (1).mp4", parsed.first)
        assertEquals(5_000_000_000L, parsed.second)
        assertEquals("Xiaomi Mi 11 Lite", parsed.third)
    }
    @Test fun badOfferRejected() {
        assertNull(NearbyLogic.parseOffer("HELLO"))
        assertNull(NearbyLogic.parseOffer("OFFER\tx\t-5\ty"))
    }
    @Test fun resumeOffsetRules() {
        assertEquals(0L, NearbyLogic.resumeOffset(0, 100))
        assertEquals(40L, NearbyLogic.resumeOffset(40, 100))
        assertEquals(0L, NearbyLogic.resumeOffset(100, 100))
        assertEquals(0L, NearbyLogic.resumeOffset(150, 100))
    }
    @Test fun sanitizeAndPartName() {
        assertEquals("a_b_c.mp4", NearbyLogic.sanitize("a/b:c.mp4"))
        assertEquals(".a.mp4.100.part", NearbyLogic.partName("a.mp4", 100))
    }
}

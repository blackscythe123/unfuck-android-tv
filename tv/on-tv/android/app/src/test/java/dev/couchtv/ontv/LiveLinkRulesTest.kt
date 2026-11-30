package dev.couchtv.ontv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveLinkRulesTest {
    @Test fun aQuietPhoneKeepsItsLiveChannel() {
        assertTrue(LiveLinkRules.keepsOpen())
        assertFalse(LiveLinkRules.keepsOpen(pingMs = 15_000))   // the phone's own 15 s ping alone was too slow
        assertEquals(fi.iki.elonen.NanoHTTPD.SOCKET_READ_TIMEOUT, LiveLinkRules.READ_TIMEOUT_MS)
    }

    @Test fun theServerPingsEveryLiveChannel() {
        val src = java.io.File("src/main/java/dev/couchtv/ontv/Server.kt").readText()
        assertTrue(src.contains("LiveLinkRules.PING_MS"))
        assertTrue(src.contains("ping(PING_PAYLOAD)"))
    }
}

package dev.couchtv.ontv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Phones find the TV by name on the Wi-Fi (Announce.kt). */
class AnnounceRulesTest {
    @Test fun theTvIsAnnouncedByItsBestName() {
        assertEquals("Bedroom", AnnounceRules.serviceName("Bedroom", "Living Room TV", "BRAVIA 4K GB ATV3"))
        // Couch TV's default name says nothing: the TV's own name instead
        assertEquals("Living Room TV", AnnounceRules.serviceName("This TV", "Living Room TV", "BRAVIA 4K GB ATV3"))
        assertEquals("BRAVIA 4K GB ATV3", AnnounceRules.serviceName(null, "  ", "BRAVIA 4K GB ATV3"))
        assertEquals("Couch TV", AnnounceRules.serviceName(null, null, null))
    }

    @Test fun theNameIsAValidMdnsName() {
        assertEquals("Mum s TV", AnnounceRules.serviceName("Mum.s\nTV", null, null))
        val long = AnnounceRules.serviceName("Ü".repeat(60), null, null)
        assertTrue(long.toByteArray(Charsets.UTF_8).size <= 63)
    }

    @Test fun theAppAnnouncesWhenItsServerStarts() {
        val app = java.io.File("src/main/java/dev/couchtv/ontv/App.kt").readText()
        val start = app.substring(app.indexOf("private fun startServer("))
        assertTrue(start.substringBefore("\n    }").contains("Announce.start("))
        assertEquals("_couchtv._tcp.", AnnounceRules.SERVICE_TYPE)
    }

    @Test fun theTvKeepsOneIdSoAPhoneKnowsItAtANewAddress() {
        val a = AnnounceRules.newId(java.util.Random(1)); val b = AnnounceRules.newId(java.util.Random(2))
        assertTrue(AnnounceRules.isId(a) && AnnounceRules.isId(b) && a != b)
        assertFalse(AnnounceRules.isId("Living Room TV")); assertFalse(AnnounceRules.isId(null))
        val announce = java.io.File("src/main/java/dev/couchtv/ontv/Announce.kt").readText()
        val server = java.io.File("src/main/java/dev/couchtv/ontv/Server.kt").readText()
        assertTrue(announce.contains("Store.putStr(\"tv_id\", it)") && announce.contains("setAttribute(\"id\", id())"))
        assertTrue(server.contains(".put(\"id\", Announce.id())"))
    }
}

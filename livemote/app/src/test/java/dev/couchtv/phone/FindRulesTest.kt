package dev.couchtv.phone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FindRulesTest {
    @Test fun searchesOnlyThePhonesOwnHomeNetwork() {
        val n = FindRules.neighbours("192.168.0.21")
        assertEquals(253, n.size)
        assertTrue("192.168.0.20" in n)
        assertTrue("192.168.0.21" !in n)
        assertTrue(n.all { it.startsWith("192.168.0.") })
        assertTrue(FindRules.neighbours("100.64.0.5").isEmpty())   // mobile data, not home Wi-Fi
        assertTrue(FindRules.neighbours(null).isEmpty())
    }

    @Test fun knowsACouchTvByItsHealthAnswer() {
        val tv = """{"ok":true,"mode":"on-tv","version":"0.13.19","auth":"required","phone_page":true,"name":"Living Room TV"}"""
        assertEquals("Living Room TV", FindRules.nameFromHealth(tv, "TV at 192.168.0.20"))
        // an older Couch TV without a name: the address stands in
        assertEquals("TV at 192.168.0.20", FindRules.nameFromHealth("""{"ok":true,"mode":"on-tv"}""", "TV at 192.168.0.20"))
        assertNull(FindRules.nameFromHealth("""{"ok":true,"mode":"router"}""", "x"))
        assertNull(FindRules.nameFromHealth("<html>a printer</html>", "x"))
        assertNull(FindRules.nameFromHealth(null, "x"))
    }

    @Test fun oneEntryPerTvAndTheRealNameWins() {
        val a = FindRules.Tv("TV at 192.168.0.20", "http://192.168.0.20:5400/")
        val b = FindRules.Tv("Living Room TV", "http://192.168.0.20:5400/")
        val c = FindRules.Tv("Bedroom", "http://192.168.0.30:5400/")
        assertEquals(listOf(c, b), FindRules.merge(listOf(a, c, b)))
    }

    @Test fun opensTheRememberedTvOrTheOnlyOne() {
        val a = FindRules.Tv("Bedroom", "http://192.168.0.30:5400/")
        val b = FindRules.Tv("Living Room TV", "http://192.168.0.20:5400/")
        assertEquals(b, FindRules.choose(listOf(a, b), "http://192.168.0.20:5400/"))
        assertEquals(a, FindRules.choose(listOf(a), null))
        assertNull(FindRules.choose(listOf(a, b), null))            // two TVs: the person picks
        assertNull(FindRules.choose(emptyList(), "http://x/"))
    }
}

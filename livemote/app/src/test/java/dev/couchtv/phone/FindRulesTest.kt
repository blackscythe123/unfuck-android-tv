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

    @Test fun theSameTvAtANewAddressIsListedOnceStillPaired() {
        val id = "0123456789abcdef"
        val saved = listOf(FindRules.Saved("http://192.168.0.20:5400/", "Living Room TV", id), FindRules.Saved("http://192.168.0.30:5400/", "Bedroom", null))
        assertEquals(listOf("http://192.168.0.20:5400/"), FindRules.sameTv(FindRules.Tv("Living Room TV", "http://192.168.0.21:5400/", id), saved, emptySet(), false))
        assertEquals(emptyList<String>(), FindRules.sameTv(FindRules.Tv("Living Room TV", "http://192.168.0.20:5400/", id), saved, emptySet(), false))
        // another TV with the same name but its own id: nothing goes
        assertEquals(emptyList<String>(), FindRules.sameTv(FindRules.Tv("Living Room TV", "http://192.168.0.22:5400/", "fedcba9876543210"), saved, emptySet(), true))
    }

    @Test fun anOldCopyGoesEvenWhenTheTvIsAlreadySavedAtItsNewAddress() {
        // the real case: paired again at .33, the old .35 entry (no id) left behind, .35 now the phone itself
        val saved = listOf(FindRules.Saved("http://192.168.0.33:5400/", "Living Room TV", "0123456789abcdef"),
            FindRules.Saved("http://192.168.0.35:5400/", "Living Room TV", null))
        val tv = FindRules.Tv("Living Room TV", "http://192.168.0.33:5400/", "0123456789abcdef")
        assertEquals(emptyList<String>(), FindRules.sameTv(tv, saved, setOf(tv.url), searchDone = false))   // not before the search is over
        assertEquals(listOf("http://192.168.0.35:5400/"), FindRules.sameTv(tv, saved, setOf(tv.url), searchDone = true))
    }

    @Test fun aSecondRealTvWithTheSameNameStays() {
        val saved = listOf(FindRules.Saved("http://192.168.0.35:5400/", "Living Room TV", null))
        val tv = FindRules.Tv("Living Room TV", "http://192.168.0.33:5400/", "0123456789abcdef")
        assertEquals(emptyList<String>(), FindRules.sameTv(tv, saved, setOf(tv.url, "http://192.168.0.35:5400/"), true))   // it answered
    }

    @Test fun theTvsIdComesFromItsHealthAnswer() {
        assertEquals("0123456789abcdef", FindRules.idFromHealth("""{"ok":true,"mode":"on-tv","name":"TV","id":"0123456789abcdef"}"""))
        assertNull(FindRules.idFromHealth("""{"ok":true,"mode":"on-tv"}"""))
        assertNull(FindRules.idFromHealth("""{"id":"not-hex"}"""))
    }
}

package dev.couchtv.ontv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** "Allow on the TV" pairing (AllowRules.kt), and the server and volume changes for Couch Remote 2.0. */
class AllowRulesTest {
    private val t0 = 1_000_000L
    private fun ask(addr: String = "192.168.0.21", at: Long = t0) = AllowRules.Ask("id-$addr-$at", "Pixel", addr, at)

    @Test fun thePhonesNameIsShownCleanly() {
        assertEquals("Kitchen phone", AllowRules.cleanName("  Kitchen\n phone "))
        assertEquals("A phone", AllowRules.cleanName(null))
        assertEquals("A phone", AllowRules.cleanName("\u0000\t"))
        assertEquals(40, AllowRules.cleanName("x".repeat(90)).length)
    }

    @Test fun theTokenComesOnlyAfterAllowAndOnlyOnce() {
        val a = ask()
        assertEquals(AllowRules.State.WAITING to null, AllowRules.collect(a, t0 + 1000))
        a.state = AllowRules.State.ALLOWED; a.token = "secret"
        assertEquals(AllowRules.State.ALLOWED to "secret", AllowRules.collect(a, t0 + 2000))
        // asking again never hands it out a second time
        assertEquals(AllowRules.State.TAKEN to null, AllowRules.collect(a, t0 + 3000))
        assertNull(a.token)
    }

    @Test fun dontAllowAndNoAnswerPairNothing() {
        val d = ask(); d.state = AllowRules.State.DENIED
        assertEquals(AllowRules.State.DENIED to null, AllowRules.collect(d, t0 + 1000))
        val e = ask()
        assertEquals(AllowRules.State.EXPIRED to null, AllowRules.collect(e, t0 + AllowRules.WAIT_MS + 1))
        // a late Allow after it expired cannot pair: PhoneAllow.answer only acts on a waiting question
        val src = java.io.File("src/main/java/dev/couchtv/ontv/PhoneAllow.kt").readText()
        assertTrue(src.contains("if (AllowRules.stateAt(ask, now()) != AllowRules.State.WAITING) return"))
    }

    @Test fun oneQuestionAtATimeAndNoSpamming() {
        assertNull(AllowRules.refuse(emptyList(), "a", t0))
        assertEquals("busy", AllowRules.refuse(listOf(ask("b")), "a", t0 + 1000))
        // once the other question is over, a new one may go up
        val over = ask("b").apply { state = AllowRules.State.DENIED }
        assertNull(AllowRules.refuse(listOf(over), "a", t0 + 1000))
        val mine = (0 until AllowRules.PER_ADDRESS).map { ask("a", t0 + it).apply { state = AllowRules.State.DENIED } }
        assertEquals("too_many", AllowRules.refuse(mine, "a", t0 + 5000))
        assertNull(AllowRules.refuse(mine, "a", t0 + AllowRules.WINDOW_MS + 10))
        assertNull(AllowRules.refuse(mine, "c", t0 + 5000), "another phone is not held back by them")
    }

    @Test fun theServerAndVolumeAreWiredIn() {
        val server = java.io.File("src/main/java/dev/couchtv/ontv/Server.kt").readText()
        assertTrue(server.contains("\"/api/pair/ask\" ->"))
        // the Allow calls come before the paired-only part, and are held back by the same lock as codes
        assertTrue(server.indexOf("\"/api/pair/ask\" ->") < server.indexOf("pair this phone first: open this page on your phone"))
        assertTrue(server.contains("PhoneAllow.request(") && server.contains("PhoneAllow.collect("))
        assertTrue(server.contains("\"GET /api/tv-apps\" ->") && server.contains("\"GET /api/running\" ->") && server.contains("\"POST /api/running/close\" ->"))
        // no 300 ms wait before a volume answer (it made volume feel slow)
        val vol = server.substring(server.indexOf("private fun volume("), server.indexOf("private fun appOrder("))
        assertFalse(vol.contains("Thread.sleep(300)\n        Now.push()"))
        // volume keys through the fast key injector first
        val tv = java.io.File("src/main/java/dev/couchtv/ontv/Tv.kt").readText()
        val vk = tv.substring(tv.indexOf("fun volumeKey("), tv.indexOf("fun setLevel("))
        assertTrue(vk.contains("Adb.pumpKey(KeyPumpRules.line(n, false))"))
        // the token for an allowed phone is made the same way as for a code
        val auth = java.io.File("src/main/java/dev/couchtv/ontv/Auth.kt").readText()
        assertTrue(auth.contains("return issue(name)") && auth.contains("@Synchronized fun issue(name: String?): String"))
    }

    private fun assertNull(v: Any?, msg: String) = org.junit.Assert.assertNull(msg, v)
}

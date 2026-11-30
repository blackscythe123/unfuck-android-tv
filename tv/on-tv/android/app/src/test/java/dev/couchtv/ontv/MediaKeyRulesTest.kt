package dev.couchtv.ontv

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaKeyRulesTest {
    @Test fun anAppWithNoMediaSessionGetsTheKeyOnTheScreen() {
        assertFalse(MediaKeyRules.viaSession("app.netmirror.newtv", false, adb = true))
    }

    @Test fun playersWithASessionKeepTheSessionWay() {
        assertTrue(MediaKeyRules.viaSession("org.smarttube.stable", true, adb = true))
        assertTrue(MediaKeyRules.viaSession("x", null, adb = true))      // cannot tell: as before
        assertTrue(MediaKeyRules.viaSession("x", false, adb = false))    // no way to press keys: the session is all there is
        assertTrue(MediaKeyRules.viaSession(null, false, adb = true))
    }

    @Test fun theKeyPathAsksTheRule() {
        val tv = java.io.File("src/main/java/dev/couchtv/ontv/Tv.kt").readText()
        assertTrue(tv.contains("MediaKeyRules.viaSession(front, front?.let { MediaArt.hasSession(ctx, it) }, Adb.connected)"))
    }
}
